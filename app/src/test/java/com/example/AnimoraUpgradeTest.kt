package com.example

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.core.network.AniListApi
import com.example.core.network.AniListDetailResponse
import com.example.core.network.AniListMedia
import com.example.core.network.AniListPage
import com.example.core.network.AniListPageData
import com.example.core.network.AniListPageInfo
import com.example.core.network.AniListPageResponse
import com.example.core.network.AniListTitle
import com.example.core.network.GraphQlRequest
import com.example.core.network.JikanApi
import com.example.core.network.JikanEpisodeVideosResponse
import com.example.core.network.JikanEpisodesResponse
import com.example.core.network.SupabaseBridge
import com.example.core.player.LocalDownloadVideoProvider
import com.example.core.player.OfficialEmbedVideoProvider
import com.example.core.player.PlaybackPreferenceContext
import com.example.core.player.SupabaseCatalogVideoProvider
import com.example.core.player.VideoProviderRegistry
import com.example.data.download.AnimeDownloadManager
import com.example.data.local.AccountStatus
import com.example.data.local.AnimeEntity
import com.example.data.local.AnimoraDatabase
import com.example.data.local.DownloadEntity
import com.example.data.local.DownloadStatus
import com.example.data.local.ProfileEntity
import com.example.data.local.SessionPreferences
import com.example.data.local.SourceStatus
import com.example.data.local.SourceType
import com.example.data.local.UserRole
import com.example.data.local.VideoSourceEntity
import com.example.data.model.AnimeSort
import com.example.data.model.SearchFilter
import com.example.data.repository.AccountSuspendedException
import com.example.data.repository.AdminRepository
import com.example.data.repository.AnimeCatalogRepository
import com.example.data.repository.CommunityRepository
import com.example.data.repository.EmailAuthSignUpResult
import com.example.data.repository.StreamingSourceRepository
import com.example.data.repository.UserRepository
import java.io.File
import java.io.IOException
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.ResponseBody.Companion.toResponseBody
import org.json.JSONArray
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class AnimoraUpgradeTest {

  private lateinit var context: Context
  private lateinit var db: AnimoraDatabase
  private lateinit var prefs: SessionPreferences
  private lateinit var bridge: SupabaseBridge
  private lateinit var userRepo: UserRepository
  private lateinit var adminRepo: AdminRepository
  private lateinit var sourceRepo: StreamingSourceRepository

  private var signupRequireConfirm = false
  private var recoverCalled = false
  private var updatePasswordCalled = false
  private val remoteProfiles = mutableMapOf<String, JSONObject>()

  @Before
  fun setup() {
    context = ApplicationProvider.getApplicationContext()
    db =
      Room.inMemoryDatabaseBuilder(context, AnimoraDatabase::class.java)
        .allowMainThreadQueries()
        .build()
    prefs = SessionPreferences(context)

    val fakeClient =
      OkHttpClient.Builder()
        .addInterceptor { chain ->
          val req = chain.request()
          val path = req.url.encodedPath
          val grantType = req.url.queryParameter("grant_type")
          val mediaJson = "application/json; charset=utf-8".toMediaType()
          fun res(code: Int, body: String): okhttp3.Response =
            okhttp3.Response.Builder()
              .request(req)
              .protocol(Protocol.HTTP_1_1)
              .code(code)
              .message(if (code in 200..299) "OK" else "Error")
              .body(body.toResponseBody(mediaJson))
              .build()

          when {
            path.endsWith("/auth/v1/signup") -> {
              val bodyStr = okio.Buffer().also { req.body?.writeTo(it) }.readUtf8()
              val email = JSONObject(bodyStr).optString("email")
              if (signupRequireConfirm) {
                res(200, """{"id":"uid-pending","email":"$email"}""")
              } else {
                res(
                  200,
                  """
                  {
                    "access_token":"sb-email-access",
                    "refresh_token":"sb-email-refresh",
                    "expires_in":3600,
                    "user":{"id":"uid-email-1","email":"$email","user_metadata":{"full_name":"OtakuEmail"}}
                  }
                  """.trimIndent(),
                )
              }
            }
            path.endsWith("/auth/v1/token") && grantType == "password" -> {
              val bodyStr = okio.Buffer().also { req.body?.writeTo(it) }.readUtf8()
              val email = JSONObject(bodyStr).optString("email")
              val uid = if (email.startsWith("admin")) "uid-admin-1" else "uid-email-1"
              res(
                200,
                """
                {
                  "access_token":"sb-pw-access-$uid",
                  "refresh_token":"sb-pw-refresh-$uid",
                  "expires_in":3600,
                  "user":{"id":"$uid","email":"$email","user_metadata":{"full_name":"User $uid"}}
                }
                """.trimIndent(),
              )
            }
            path.endsWith("/auth/v1/recover") -> {
              recoverCalled = true
              res(200, "{}")
            }
            path.endsWith("/auth/v1/user") && req.method == "PUT" -> {
              updatePasswordCalled = true
              res(200, "{}")
            }
            path.endsWith("/rest/v1/profiles") && req.method == "GET" -> {
              val eqId = req.url.queryParameter("id")?.removePrefix("eq.")
              val row = eqId?.let { remoteProfiles[it] }
              res(200, if (row != null) "[$row]" else "[]")
            }
            path.endsWith("/rest/v1/profiles") && req.method == "POST" -> {
              val bodyStr = okio.Buffer().also { req.body?.writeTo(it) }.readUtf8()
              val row = JSONArray(bodyStr).getJSONObject(0)
              remoteProfiles[row.getString("id")] = row
              res(201, "[$row]")
            }
            path.endsWith("/rest/v1/profiles") && req.method == "PATCH" -> {
              val eqId = req.url.queryParameter("id")?.removePrefix("eq.")
              val bodyStr = okio.Buffer().also { req.body?.writeTo(it) }.readUtf8()
              val patch = JSONObject(bodyStr)
              if (eqId != null) {
                val existing = remoteProfiles[eqId] ?: JSONObject().put("id", eqId).put("role", "USER")
                patch.keys().forEach { k -> existing.put(k, patch.get(k)) }
                remoteProfiles[eqId] = existing
              }
              res(204, "")
            }
            else -> res(200, "[]")
          }
        }
        .build()

    bridge =
      SupabaseBridge(
        client = fakeClient,
        rawSupabaseUrl = "projref1234",
        rawSupabaseAnonKey = "sb_publishable_test_key_1234567890",
      )
    userRepo =
      UserRepository(
        profileDao = db.profileDao(),
        animeDao = db.animeDao(),
        userActivityDao = db.userActivityDao(),
        notificationDao = db.notificationDao(),
        sessionPreferences = prefs,
        supabaseBridge = bridge,
        followedAnimeDao = db.followedAnimeDao(),
      )
    sourceRepo = StreamingSourceRepository(db.videoSourceDao(), db.profileDao(), bridge)
    adminRepo =
      AdminRepository(
        profileDao = db.profileDao(),
        animeDao = db.animeDao(),
        seasonAndEpisodeDao = db.seasonAndEpisodeDao(),
        videoSourceDao = db.videoSourceDao(),
        communityDao = db.communityDao(),
        appSettingsDao = db.appSettingsDao(),
        auditLogDao = db.auditLogDao(),
        syncLogDao = db.syncLogDao(),
        supabaseBridge = bridge,
      )
  }

  @After
  fun tearDown() {
    db.close()
  }

  @Test
  fun `email sign-up, confirmation pending, sign-in, password recovery, and suspension block work cleanly`() =
    runTest {
      // Weak password rejected
      val weakAttempt = userRepo.signUpWithEmail("a@b.com", "123", "Tester")
      assertTrue(weakAttempt.isFailure)

      // Confirmation required flow
      signupRequireConfirm = true
      val pendingRes = userRepo.signUpWithEmail("confirm@animora.app", "StrongPass9!", "ConfirmUser").getOrThrow()
      assertTrue(pendingRes is EmailAuthSignUpResult.EmailVerificationPending)

      // Immediate sign-in flow
      signupRequireConfirm = false
      val signedInRes = userRepo.signUpWithEmail("fan@animora.app", "StrongPass9!", "FanOtaku").getOrThrow()
      assertTrue(signedInRes is EmailAuthSignUpResult.SignedIn)
      val profile = (signedInRes as EmailAuthSignUpResult.SignedIn).profile
      assertEquals("uid-email-1", profile.id)
      assertEquals("uid-email-1", prefs.currentUserId.first())

      // Password recovery
      userRepo.requestPasswordReset("fan@animora.app").getOrThrow()
      assertTrue(recoverCalled)
      userRepo.completePasswordRecoveryWithToken("recovery-token", "NewStrongPass9!").getOrThrow()
      assertTrue(updatePasswordCalled)

      // Server-side suspension blocks subsequent login & comments
      remoteProfiles["uid-email-1"] =
        JSONObject()
          .put("id", "uid-email-1")
          .put("username", "FanOtaku")
          .put("bio", "")
          .put("role", UserRole.USER.name)
          .put("account_status", AccountStatus.SUSPENDED.name)

      val suspendedLogin = userRepo.signInWithEmail("fan@animora.app", "NewStrongPass9!")
      assertTrue(suspendedLogin.exceptionOrNull() is AccountSuspendedException)
    }

  @Test
  fun `video provider registry ranks offline downloaded copies and performs failover`() = runTest {
    val downloadedFile = File(context.filesDir, "animora_test_offline.mp4").apply {
      parentFile?.mkdirs()
      writeBytes(ByteArray(128) { 1 })
    }
    try {
      db.downloadDao().upsertDownload(
        DownloadEntity(
          id = "77_1_1",
          animeId = 77L,
          animeTitle = "Test Anime",
          animeCoverUrl = null,
          seasonNumber = 1,
          episodeNumber = 1,
          episodeTitle = "Ep 1",
          sourceId = "src-mp4",
          sourceUrl = "https://cdn.example.com/ep1.mp4",
          localFilePath = downloadedFile.absolutePath,
          totalBytes = 128L,
          downloadedBytes = 128L,
          status = DownloadStatus.COMPLETED.name,
        )
      )
      db.videoSourceDao().upsertSource(
        VideoSourceEntity(
          id = "src-hls",
          animeId = 77L,
          seasonNumber = 1,
          episodeNumber = 1,
          sourceName = "Primary HLS",
          sourceType = SourceType.HLS_M3U8.name,
          url = "https://cdn.example.com/ep1.m3u8",
          language = "JA",
          subtitleLanguage = "AR",
          quality = "1080p",
          status = SourceStatus.ACTIVE.name,
          isPrimary = true,
          priorityOrder = 0,
        )
      )
      db.videoSourceDao().upsertSource(
        VideoSourceEntity(
          id = "src-embed",
          animeId = 77L,
          seasonNumber = 1,
          episodeNumber = 1,
          sourceName = "Official Embed",
          sourceType = SourceType.OFFICIAL_EMBED.name,
          url = "https://official.example.com/embed/77",
          language = "JA",
          subtitleLanguage = "EN",
          quality = "720p",
          status = SourceStatus.ACTIVE.name,
          isPrimary = false,
          priorityOrder = 1,
        )
      )

      val registry =
        VideoProviderRegistry(
          listOf(
            LocalDownloadVideoProvider(db.downloadDao()),
            SupabaseCatalogVideoProvider(db.videoSourceDao()),
            OfficialEmbedVideoProvider(db.videoSourceDao()),
          )
        )

      // When offline, local downloaded copy must rank first
      val offlineRanked =
        registry.resolveRankedSources(77L, 1, 1, PlaybackPreferenceContext(isOnline = false))
      assertEquals(3, offlineRanked.size)
      assertTrue(offlineRanked.first().isLocalOffline)

      // When online and primary fails, failover picks next working candidate
      val onlineRanked =
        registry.resolveRankedSources(77L, 1, 1, PlaybackPreferenceContext(isOnline = true))
      assertEquals("src-hls", onlineRanked.first().source.id)
      val backup = registry.pickFailoverCandidate(onlineRanked, failedSourceIds = setOf("src-hls"))
      assertNotNull(backup)
      assertFalse(backup!!.source.id == "src-hls")
    } finally {
      downloadedFile.delete()
    }
  }

  @Test
  fun `catalog repository retries transient errors, syncs logs, caches offline, and manages search history`() =
    runTest {
      var attempts = 0
      val flakyAniListApi =
        object : AniListApi {
          override suspend fun queryPage(request: GraphQlRequest): AniListPageResponse {
            attempts++
            if (attempts == 1) {
              throw IOException("Transient network reset")
            }
            return AniListPageResponse(
              data =
                AniListPageData(
                  Page =
                    AniListPage(
                      pageInfo = AniListPageInfo(currentPage = 1, hasNextPage = false),
                      media =
                        listOf(
                          AniListMedia(
                            id = 555L,
                            title = AniListTitle(romaji = "Sky Chronicle", english = "Sky Chronicle"),
                            averageScore = 89,
                            popularity = 9000,
                            genres = listOf("Action", "Adventure"),
                          )
                        ),
                    )
                )
            )
          }

          override suspend fun queryDetail(request: GraphQlRequest): AniListDetailResponse =
            AniListDetailResponse(null)
        }

      val stubJikan =
        object : JikanApi {
          override suspend fun getAnimeEpisodes(malId: Long, page: Int) =
            JikanEpisodesResponse(emptyList())

          override suspend fun getEpisodeThumbnails(malId: Long, page: Int) =
            JikanEpisodeVideosResponse(emptyList())
        }

      val repo =
        AnimeCatalogRepository(
          aniListApi = flakyAniListApi,
          jikanApi = stubJikan,
          animeDao = db.animeDao(),
          seasonAndEpisodeDao = db.seasonAndEpisodeDao(),
          searchHistoryDao = db.searchHistoryDao(),
          syncLogDao = db.syncLogDao(),
        )

      val page =
        repo.fetchSection("popular", SearchFilter(sort = AnimeSort.POPULARITY)).getOrThrow()
      assertEquals(2, attempts)
      assertEquals(555L, page.items.first().id)

      // Search history persistence
      repo.recordSearchQuery("Sky Chronicle")
      repo.recordSearchQuery("Frieren")
      assertEquals(2, repo.observeSearchHistory().first().size)
      repo.deleteSearchQuery("Frieren")
      assertEquals(listOf("Sky Chronicle"), repo.observeSearchHistory().first())
      repo.clearSearchHistory()
      assertTrue(repo.observeSearchHistory().first().isEmpty())

      // Catalog sync creates SyncLogEntry
      val syncedCount = repo.triggerCatalogSync().getOrThrow()
      assertTrue(syncedCount >= 1)
      val logs = repo.observeSyncLogs().first()
      assertEquals("SUCCESS", logs.first().status)
    }

  @Test
  fun `download manager enforces MP4 validation, deletes completed files, and reports storage stats`() =
    runTest {
      val manager =
        AnimeDownloadManager(
          context = context,
          okHttpClient = OkHttpClient(),
          downloadDao = db.downloadDao(),
          sessionPreferences = prefs,
        )

      // HLS embed cannot be downloaded offline directly
      val hlsSource =
        VideoSourceEntity(
          id = "hls-1",
          animeId = 10L,
          seasonNumber = 1,
          episodeNumber = 1,
          sourceName = "HLS",
          sourceType = SourceType.HLS_M3U8.name,
          url = "https://cdn.example.com/10.m3u8",
          language = "JA",
          subtitleLanguage = "AR",
          quality = "1080p",
          status = SourceStatus.ACTIVE.name,
          isPrimary = true,
          priorityOrder = 0,
        )
      assertTrue(
        manager.enqueueDownload(10L, "Anime", null, 1, 1, "Ep 1", hlsSource).isFailure
      )

      // Completed record cleanup deletes file + Room entry
      val dlDir = File(context.filesDir, "animora_downloads").apply { mkdirs() }
      val fakeMp4 = File(dlDir, "ep_10_s1_e2.mp4").apply { writeBytes(ByteArray(2048) { 7 }) }
      db.downloadDao().upsertDownload(
        DownloadEntity(
          id = "10_1_2",
          animeId = 10L,
          animeTitle = "Anime",
          animeCoverUrl = null,
          seasonNumber = 1,
          episodeNumber = 2,
          episodeTitle = "Ep 2",
          sourceId = "mp4-2",
          sourceUrl = "https://cdn.example.com/10_2.mp4",
          localFilePath = fakeMp4.absolutePath,
          totalBytes = 2048L,
          downloadedBytes = 2048L,
          status = DownloadStatus.COMPLETED.name,
        )
      )

      val statsBefore = manager.getStorageStats()
      assertEquals(1, statsBefore.completedCount)
      assertTrue(statsBefore.usedByDownloadsBytes >= 2048L)

      manager.clearCompletedRecordsAndFiles()
      val deadline = System.currentTimeMillis() + 3_000L
      while (
        (fakeMp4.exists() || db.downloadDao().getDownloadById("10_1_2") != null) &&
          System.currentTimeMillis() < deadline
      ) {
        Thread.sleep(20)
      }
      assertFalse(fakeMp4.exists())
      assertNull(db.downloadDao().getDownloadById("10_1_2"))
    }

  @Test
  fun `community rate limiting, anime follow reminders, watch time, and admin audit logs work end to end`() =
    runTest {
      val admin =
        ProfileEntity(
          id = "uid-admin-1",
          email = "admin@animora.app",
          username = "FounderAdmin",
          role = UserRole.ADMIN.name,
          supabaseToken = "sb-token-admin",
        )
      val viewer =
        ProfileEntity(
          id = "uid-viewer-1",
          email = "viewer@animora.app",
          username = "OtakuViewer",
          role = UserRole.USER.name,
          supabaseToken = "sb-token-viewer",
        )
      db.profileDao().upsertProfile(admin)
      db.profileDao().upsertProfile(viewer)
      remoteProfiles["uid-admin-1"] =
        JSONObject().put("id", "uid-admin-1").put("role", UserRole.ADMIN.name)

      db.animeDao().upsertAnime(
        AnimeEntity(id = 42L, titleRomaji = "Violet Horizon", genresCsv = "Drama", averageScore = 92)
      )

      // Watch time tracking
      userRepo.saveWatchProgress(viewer.id, 42L, 1, 1, positionMs = 300_000L, durationMs = 1_400_000L)
      assertEquals(300_000L, userRepo.observeTotalWatchTimeMs(viewer.id).first())

      // Follow anime reminders toggle
      val followed = userRepo.toggleFollowAnime(viewer.id, 42L)
      assertTrue(followed)
      assertTrue(userRepo.observeIsFollowedAnime(viewer.id, 42L).first())

      // Anti-spam rate limiter blocks rapid duplicate posts
      val guardedCommunity = CommunityRepository(db.communityDao(), db.profileDao(), minPostIntervalMs = 5_000L)
      assertTrue(guardedCommunity.addComment(viewer.id, 42L, 1, "First message!", isSpoiler = false).isSuccess)
      val tooFast = guardedCommunity.addComment(viewer.id, 42L, 1, "Second spam message!", isSpoiler = false)
      assertTrue(tooFast.isFailure)

      // Admin suspends viewer and emits audit log
      adminRepo.updateUserAccountStatus(admin.id, viewer.id, AccountStatus.SUSPENDED).getOrThrow()
      assertEquals(AccountStatus.SUSPENDED.name, db.profileDao().getProfileById(viewer.id)?.accountStatus)
      val audit = adminRepo.observeAuditLogs().first()
      assertTrue(audit.any { it.action == "UPDATE_ACCOUNT_STATUS" && it.targetId == viewer.id })
    }
}
