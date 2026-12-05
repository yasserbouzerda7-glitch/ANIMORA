package com.example

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.unit.LayoutDirection
import androidx.room.Room
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import androidx.test.core.app.ApplicationProvider
import com.example.core.health.SourceHealthChecker
import com.example.core.network.AniListApi
import com.example.core.network.AniListDetailData
import com.example.core.network.AniListDetailResponse
import com.example.core.network.AniListMedia
import com.example.core.network.AniListPageResponse
import com.example.core.network.AniListTitle
import com.example.core.network.GraphQlRequest
import com.example.core.network.JikanApi
import com.example.core.network.JikanEpisodeVideosResponse
import com.example.core.network.JikanEpisodesResponse
import com.example.core.network.SupabaseBridge
import com.example.data.local.AnimeEntity
import com.example.data.local.AnimoraDatabase
import com.example.data.local.EpisodeIssueReportEntity
import com.example.data.local.EpisodeIssueReportStatus
import com.example.data.local.HealthCheckOrigin
import com.example.data.local.HealthFailureCategory
import com.example.data.local.ProfileEntity
import com.example.data.local.SessionPreferences
import com.example.data.local.SourceHealthState
import com.example.data.local.SourceHealthStatusEntity
import com.example.data.local.SourceStatus
import com.example.data.local.SourceType
import com.example.data.local.UserRole
import com.example.data.local.VideoSourceEntity
import com.example.data.model.AnimeSummary
import com.example.data.repository.AnimeCatalogRepository
import com.example.data.repository.CommunityRepository
import com.example.data.repository.CooldownActiveException
import com.example.data.repository.EpisodeReportReasons
import com.example.data.repository.SourceHealthRepository
import com.example.data.repository.StreamingSourceRepository
import com.example.data.repository.UserRepository
import com.example.ui.screens.admin.AdminHealthReportsTab
import com.example.ui.screens.detail.AnimeDetailScreen
import com.example.ui.screens.detail.AnimeDetailViewModel
import com.example.ui.screens.detail.EpisodeAudioFilter
import com.example.ui.screens.detail.EpisodeAvailabilityFilter
import com.example.ui.theme.AnimoraTheme
import java.io.File
import java.net.SocketTimeoutException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class HealthReportsAndQualityTest {

  @get:Rule val composeTestRule = createComposeRule()

  private lateinit var context: Context
  private lateinit var db: AnimoraDatabase

  @Before
  fun setup() {
    context = ApplicationProvider.getApplicationContext()
    db =
      Room.inMemoryDatabaseBuilder(context, AnimoraDatabase::class.java)
        .allowMainThreadQueries()
        .build()
  }

  @After
  fun tearDown() {
    db.close()
  }

  @Test
  fun `migration 4 to 5 creates source_health_statuses and episode_issue_reports cleanly`() {
    val dbFile = File(context.cacheDir, "test_migration_4_5.db")
    if (dbFile.exists()) dbFile.delete()

    val rawDb = SQLiteDatabase.openOrCreateDatabase(dbFile, null)
    rawDb.execSQL(
      """
      CREATE TABLE IF NOT EXISTS profiles (
        id TEXT NOT NULL PRIMARY KEY,
        username TEXT NOT NULL,
        email TEXT NOT NULL,
        passwordHash TEXT NOT NULL,
        avatarUrl TEXT,
        bio TEXT NOT NULL,
        role TEXT NOT NULL,
        accountStatus TEXT NOT NULL,
        preferredLanguage TEXT NOT NULL,
        supabaseToken TEXT,
        createdAt INTEGER NOT NULL,
        updatedAt INTEGER NOT NULL,
        googleId TEXT
      )
      """.trimIndent()
    )
    rawDb.execSQL(
      "INSERT INTO profiles VALUES ('p1','admin','a@b.c','','','','ADMIN','ACTIVE','ar',null,1,1,null)"
    )
    rawDb.version = 4
    rawDb.close()

    val supportDb =
      FrameworkSQLiteOpenHelperFactory()
        .create(
          androidx.sqlite.db.SupportSQLiteOpenHelper.Configuration.builder(context)
            .name(dbFile.absolutePath)
            .callback(
              object : androidx.sqlite.db.SupportSQLiteOpenHelper.Callback(5) {
                override fun onCreate(db: androidx.sqlite.db.SupportSQLiteDatabase) {}

                override fun onUpgrade(
                  db: androidx.sqlite.db.SupportSQLiteDatabase,
                  oldVersion: Int,
                  newVersion: Int,
                ) {
                  AnimoraDatabase.MIGRATION_4_5.migrate(db)
                }
              }
            )
            .build()
        )
        .writableDatabase

    supportDb.query("SELECT id, username FROM profiles WHERE id='p1'").use { c ->
      assertTrue(c.moveToFirst())
      assertEquals("admin", c.getString(1))
    }

    supportDb.query(
      "SELECT name FROM sqlite_master WHERE type='table' AND name IN ('source_health_statuses','episode_issue_reports')"
    ).use { c ->
      val tables = mutableSetOf<String>()
      while (c.moveToNext()) tables.add(c.getString(0))
      assertTrue("source_health_statuses" in tables)
      assertTrue("episode_issue_reports" in tables)
    }

    supportDb.close()
    dbFile.delete()
  }

  @Test
  fun `source health checker classifies mp4, hls, embed, errors, and timeouts accurately`() =
    runTest {
      val okClient =
        OkHttpClient.Builder()
          .addInterceptor { chain ->
            val url = chain.request().url.toString()
            when {
              url.contains("mp4-ok") ->
                Response.Builder()
                  .request(chain.request())
                  .protocol(Protocol.HTTP_2)
                  .code(200)
                  .header("Content-Type", "video/mp4")
                  .message("OK")
                  .body(ByteArray(0).toResponseBody("video/mp4".toMediaType()))
                  .build()
              url.contains("mp4-html") ->
                Response.Builder()
                  .request(chain.request())
                  .protocol(Protocol.HTTP_2)
                  .code(200)
                  .header("Content-Type", "text/html; charset=utf-8")
                  .message("OK")
                  .body("<html>not video</html>".toResponseBody("text/html".toMediaType()))
                  .build()
              url.contains("not-found") ->
                Response.Builder()
                  .request(chain.request())
                  .protocol(Protocol.HTTP_2)
                  .code(404)
                  .message("Not Found")
                  .body("missing".toResponseBody("text/plain".toMediaType()))
                  .build()
              url.contains("busy-503") ->
                Response.Builder()
                  .request(chain.request())
                  .protocol(Protocol.HTTP_2)
                  .code(503)
                  .message("Service Unavailable")
                  .body("busy".toResponseBody("text/plain".toMediaType()))
                  .build()
              url.contains("timeout") -> throw SocketTimeoutException("Read timed out")
              url.contains("hls-ok") ->
                Response.Builder()
                  .request(chain.request())
                  .protocol(Protocol.HTTP_2)
                  .code(200)
                  .header("Content-Type", "application/vnd.apple.mpegurl")
                  .message("OK")
                  .body("#EXTM3U\n#EXT-X-VERSION:3\n".toResponseBody("application/vnd.apple.mpegurl".toMediaType()))
                  .build()
              url.contains("hls-bad") ->
                Response.Builder()
                  .request(chain.request())
                  .protocol(Protocol.HTTP_2)
                  .code(200)
                  .header("Content-Type", "text/plain")
                  .message("OK")
                  .body("plain error text".toResponseBody("text/plain".toMediaType()))
                  .build()
              url.contains("embed-ok") ->
                Response.Builder()
                  .request(chain.request())
                  .protocol(Protocol.HTTP_2)
                  .code(200)
                  .header("Content-Type", "text/html")
                  .message("OK")
                  .body("<html><iframe></iframe></html>".toResponseBody("text/html".toMediaType()))
                  .build()
              else ->
                Response.Builder()
                  .request(chain.request())
                  .protocol(Protocol.HTTP_2)
                  .code(500)
                  .message("Error")
                  .body("err".toResponseBody("text/plain".toMediaType()))
                  .build()
            }
          }
          .build()

      val checker = SourceHealthChecker(okClient)

      fun mk(id: String, type: SourceType, url: String) =
        VideoSourceEntity(
          id = id,
          animeId = 10L,
          seasonNumber = 1,
          episodeNumber = 1,
          sourceName = id,
          sourceType = type.name,
          url = url,
        )

      assertEquals(
        SourceHealthState.ACCESSIBLE_VERIFIED,
        checker.checkSource(mk("1", SourceType.DIRECT_MP4, "https://cdn.example.com/mp4-ok.mp4")).healthState,
      )
      assertEquals(
        SourceHealthState.UNSUPPORTED,
        checker.checkSource(mk("2", SourceType.DIRECT_MP4, "https://cdn.example.com/mp4-html.mp4")).healthState,
      )
      assertEquals(
        SourceHealthState.FAILED,
        checker.checkSource(mk("3", SourceType.DIRECT_MP4, "https://cdn.example.com/not-found.mp4")).healthState,
      )
      assertEquals(
        SourceHealthState.TEMPORARILY_UNAVAILABLE,
        checker.checkSource(mk("4", SourceType.DIRECT_MP4, "https://cdn.example.com/busy-503.mp4")).healthState,
      )
      assertEquals(
        SourceHealthState.TIMED_OUT,
        checker.checkSource(mk("5", SourceType.DIRECT_MP4, "https://cdn.example.com/timeout.mp4")).healthState,
      )
      assertEquals(
        SourceHealthState.ACCESSIBLE_VERIFIED,
        checker.checkSource(mk("6", SourceType.HLS_M3U8, "https://cdn.example.com/hls-ok.m3u8")).healthState,
      )
      assertEquals(
        SourceHealthState.UNSUPPORTED,
        checker.checkSource(mk("7", SourceType.HLS_M3U8, "https://cdn.example.com/hls-bad.m3u8")).healthState,
      )

      // Embed HTTP 200 MUST be EMBED_REACHABLE (distinct from ACCESSIBLE_VERIFIED)
      val embedOk = checker.checkSource(mk("8", SourceType.OFFICIAL_EMBED, "https://embed.example.com/embed-ok"))
      assertEquals(SourceHealthState.EMBED_REACHABLE, embedOk.healthState)
      assertEquals(
        SourceHealthState.FAILED,
        checker.checkSource(mk("9", SourceType.OFFICIAL_EMBED, "https://embed.example.com/not-found")).healthState,
      )
    }

  @Test
  fun `source health repository enforces cooldowns, cautious multi-report rules, RBAC, and PII-free export`() =
    runTest {
      val admin = ProfileEntity(id = "adm-1", username = "Admin", email = "admin-secret@example.com", role = UserRole.ADMIN.name)
      val user1 = ProfileEntity(id = "u-1", username = "U1", email = "u1-secret@example.com", role = UserRole.USER.name)
      val user2 = ProfileEntity(id = "u-2", username = "U2", email = "u2-secret@example.com", role = UserRole.USER.name)
      val user3 = ProfileEntity(id = "u-3", username = "U3", email = "u3-secret@example.com", role = UserRole.USER.name)
      db.profileDao().upsertProfile(admin)
      db.profileDao().upsertProfile(user1)
      db.profileDao().upsertProfile(user2)
      db.profileDao().upsertProfile(user3)

      db.animeDao().upsertAnime(
        AnimeEntity(id = 77L, titleRomaji = "Test Anime", titleEnglish = "Test Anime")
      )

      val srcOk =
        VideoSourceEntity(
          id = "src-hls",
          animeId = 77L,
          seasonNumber = 1,
          episodeNumber = 1,
          sourceName = "HLS Server",
          sourceType = SourceType.HLS_M3U8.name,
          url = "https://cdn.example.com/ok.m3u8",
          status = SourceStatus.ACTIVE.name,
        )
      val srcBroken =
        VideoSourceEntity(
          id = "src-404",
          animeId = 77L,
          seasonNumber = 1,
          episodeNumber = 2,
          sourceName = "Broken Server",
          sourceType = SourceType.DIRECT_MP4.name,
          url = "https://cdn.example.com/404.mp4",
          status = SourceStatus.ACTIVE.name,
        )
      db.videoSourceDao().upsertSource(srcOk)
      db.videoSourceDao().upsertSource(srcBroken)

      val stubOkHttp =
        OkHttpClient.Builder()
          .addInterceptor { chain ->
            val url = chain.request().url.toString()
            if (url.contains("ok.m3u8")) {
              Response.Builder()
                .request(chain.request())
                .protocol(Protocol.HTTP_2)
                .code(200)
                .header("Content-Type", "application/vnd.apple.mpegurl")
                .message("OK")
                .body("#EXTM3U\n".toResponseBody("application/vnd.apple.mpegurl".toMediaType()))
                .build()
            } else {
              Response.Builder()
                .request(chain.request())
                .protocol(Protocol.HTTP_2)
                .code(404)
                .message("Not Found")
                .body("missing".toResponseBody("text/plain".toMediaType()))
                .build()
            }
          }
          .build()

      val repo =
        SourceHealthRepository(
          sourceHealthDao = db.sourceHealthDao(),
          episodeIssueReportDao = db.episodeIssueReportDao(),
          videoSourceDao = db.videoSourceDao(),
          animeDao = db.animeDao(),
          profileDao = db.profileDao(),
          healthChecker = SourceHealthChecker(stubOkHttp),
          appSettingsDao = db.appSettingsDao(),
          auditLogDao = db.auditLogDao(),
          perSourceCooldownMs = 60_000L,
          userReportDuplicateWindowMs = 600_000L,
        )

      // Non-admin blocked
      assertTrue(repo.testSource(user1.id, srcOk.id).exceptionOrNull() is SecurityException)

      // 1. Cautious reporting: single report never disables or marks UNTESTED source broken
      repo.submitUserEpisodeReport(user1.id, 77L, 1, 2, srcBroken.id, EpisodeReportReasons.PLAYBACK_FAILED, "لا يعمل").getOrThrow()
      assertEquals(
        SourceHealthState.UNTESTED.name,
        db.sourceHealthDao().getStatusBySourceId(srcBroken.id)?.healthState,
      )

      // Duplicate report from same reporter within window rejected
      assertTrue(
        repo.submitUserEpisodeReport(user1.id, 77L, 1, 2, srcBroken.id, EpisodeReportReasons.PLAYBACK_FAILED).isFailure
      )

      // Reaching 3 distinct open reporters flags source TEMPORARILY_UNAVAILABLE
      repo.submitUserEpisodeReport(user2.id, 77L, 1, 2, srcBroken.id, EpisodeReportReasons.PLAYBACK_FAILED).getOrThrow()
      repo.submitUserEpisodeReport(user3.id, 77L, 1, 2, srcBroken.id, EpisodeReportReasons.PLAYBACK_FAILED).getOrThrow()
      val aggregated = db.sourceHealthDao().getStatusBySourceId(srcBroken.id)
      assertEquals(SourceHealthState.TEMPORARILY_UNAVAILABLE.name, aggregated?.healthState)
      assertEquals(3, aggregated?.openUserReportsCount)

      // 2. Automated check runs and sets cooldown
      val okResult = repo.testSource(admin.id, srcOk.id).getOrThrow()
      assertEquals(SourceHealthState.ACCESSIBLE_VERIFIED.name, okResult.healthState)

      // Immediate re-check blocked by cooldown
      val cooldownFail = repo.testSource(admin.id, srcOk.id)
      assertTrue(cooldownFail.exceptionOrNull() is CooldownActiveException)

      // Batch check tests srcBroken and skips srcOk (on cooldown)
      val batch = repo.testBatchSources(admin.id, listOf(srcOk.id, srcBroken.id)).getOrThrow()
      assertEquals(1, batch.skippedCooldownCount)
      assertEquals(1, batch.testedCount)
      assertEquals(1, batch.failingCount)
      assertEquals(SourceStatus.BROKEN.name, db.videoSourceDao().getSourceById(srcBroken.id)?.status)

      // 3. Admin reviews an open report
      val openReport = db.episodeIssueReportDao().observeAllReports().first().first()
      repo.reviewEpisodeReport(admin.id, openReport.id, EpisodeIssueReportStatus.REVIEWED, SourceStatus.DISABLED).getOrThrow()
      assertEquals(
        EpisodeIssueReportStatus.REVIEWED.name,
        db.episodeIssueReportDao().getReportById(openReport.id)?.status,
      )
      assertEquals(SourceStatus.DISABLED.name, db.videoSourceDao().getSourceById(srcBroken.id)?.status)

      // 4. Exports contain no reporter PII (no email/reporterId)
      val csv = repo.buildHealthExportCsv(admin.id).getOrThrow()
      val json = repo.buildHealthExportJson(admin.id).getOrThrow()
      assertTrue(csv.contains("src-hls"))
      assertTrue(json.contains("src-404"))
      assertFalse(csv.contains("u1-secret@example.com"))
      assertFalse(json.contains("u1-secret@example.com"))
      assertFalse(json.contains("\"reporterId\""))
    }

  @Test
  fun `anime detail viewModel supports episode search, availability filter, and scroll state`() =
    runTest {
      val testDispatcher = StandardTestDispatcher(testScheduler)
      Dispatchers.setMain(testDispatcher)
      try {
        db.animeDao().upsertAnime(AnimeEntity(id = 555L, titleRomaji = "Filter Show", titleEnglish = "Filter Show"))
        val stubAniList =
          object : AniListApi {
            override suspend fun queryPage(request: GraphQlRequest) = AniListPageResponse()

            override suspend fun queryDetail(request: GraphQlRequest) =
              AniListDetailResponse(
                data = AniListDetailData(Media = AniListMedia(id = 555L, title = AniListTitle(english = "Filter Show")))
              )
          }
        val stubJikan =
          object : JikanApi {
            override suspend fun getAnimeEpisodes(malId: Long, page: Int) = JikanEpisodesResponse(emptyList())

            override suspend fun getEpisodeThumbnails(malId: Long, page: Int) = JikanEpisodeVideosResponse(emptyList())
          }

        val catalogRepo =
          AnimeCatalogRepository(
            aniListApi = stubAniList,
            jikanApi = stubJikan,
            animeDao = db.animeDao(),
            seasonAndEpisodeDao = db.seasonAndEpisodeDao(),
            animeDetailCacheDao = db.animeDetailCacheDao(),
            database = db,
          )
        val bridge = SupabaseBridge(OkHttpClient(), "", "")
        val sourceRepo = StreamingSourceRepository(db.videoSourceDao(), db.profileDao(), bridge)
        val userRepo =
          UserRepository(
            profileDao = db.profileDao(),
            animeDao = db.animeDao(),
            userActivityDao = db.userActivityDao(),
            notificationDao = db.notificationDao(),
            sessionPreferences = SessionPreferences(context),
            supabaseBridge = bridge,
            followedAnimeDao = db.followedAnimeDao(),
          )
        val communityRepo = CommunityRepository(db.communityDao(), db.profileDao())

        val vm = AnimeDetailViewModel(555L, catalogRepo, sourceRepo, userRepo, communityRepo)
        val deadline = System.currentTimeMillis() + 5_000L
        while ((vm.uiState.value.isLoading || vm.uiState.value.isRefreshing) &&
          System.currentTimeMillis() < deadline
        ) {
          advanceUntilIdle()
          Thread.sleep(20)
        }
        advanceUntilIdle()

        vm.setEpisodeSearchQuery("12")
        vm.setEpisodeAvailabilityFilter(EpisodeAvailabilityFilter.WITH_SOURCES)
        vm.setEpisodeAudioFilter(EpisodeAudioFilter.DUB)
        vm.saveScrollPosition(4, 120)

        val st = vm.uiState.value
        assertEquals("12", st.episodeSearchQuery)
        assertEquals(EpisodeAvailabilityFilter.WITH_SOURCES, st.episodeAvailabilityFilter)
        assertEquals(EpisodeAudioFilter.DUB, st.episodeAudioFilter)
        assertEquals(4, st.savedScrollIndex)
        assertEquals(120, st.savedScrollOffset)
      } finally {
        Dispatchers.resetMain()
      }
    }

  @Test
  fun `compose UI renders Arabic RTL admin health reports tab and honest detail empty state`() {
    var batchClicked = false
    var jsonClicked = false

    val sampleAnime =
      AnimeSummary(
        id = 101L,
        malId = null,
        title = "Frieren",
        titleNative = "葬送のフリーレン",
        coverImageUrl = null,
        bannerImageUrl = null,
        synopsis = "",
        format = "TV",
        genres = listOf("Fantasy"),
        season = "FALL",
        seasonYear = 2023,
        episodesCount = 28,
        status = "FINISHED",
        averageScore = 93,
        popularity = 1000,
        studio = "Madhouse",
      )
    val sampleSource =
      VideoSourceEntity(
        id = "src-101",
        animeId = 101L,
        seasonNumber = 1,
        episodeNumber = 1,
        sourceName = "السيرفر الأساسي",
        sourceType = SourceType.HLS_M3U8.name,
        url = "https://cdn.example.com/101.m3u8",
        status = SourceStatus.ACTIVE.name,
      )
    val sampleStatus =
      SourceHealthStatusEntity(
        sourceId = "src-101",
        animeId = 101L,
        animeTitle = "Frieren",
        seasonNumber = 1,
        episodeNumber = 1,
        sourceName = "السيرفر الأساسي",
        sourceType = SourceType.HLS_M3U8.name,
        healthState = SourceHealthState.FAILED.name,
        checkOrigin = HealthCheckOrigin.AUTOMATED_CHECK.name,
        failureCategory = HealthFailureCategory.HTTP_ERROR.name,
        httpStatusCode = 404,
        safeErrorDetails = "فشل جلب قائمة HLS (HTTP 404)",
        openUserReportsCount = 1,
      )
    val sampleReport =
      EpisodeIssueReportEntity(
        id = "rep-101",
        animeId = 101L,
        seasonNumber = 1,
        episodeNumber = 1,
        sourceId = "src-101",
        providerId = "supabase",
        reporterId = "user-hidden",
        reasonCode = EpisodeReportReasons.PLAYBACK_FAILED,
        note = "الصوت لا يعمل بعد الدقيقة الثانية",
        status = EpisodeIssueReportStatus.OPEN.name,
      )

    composeTestRule.setContent {
      AnimoraTheme {
        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
          AdminHealthReportsTab(
            cachedAnime = listOf(sampleAnime),
            allSources = listOf(sampleSource),
            healthStatuses = listOf(sampleStatus),
            episodeIssueReports = listOf(sampleReport),
            selectedAnimeId = null,
            timeoutSeconds = 8,
            testingSourceIds = emptySet(),
            isBatchTesting = false,
            onSelectAnimeFilter = {},
            onTestSingleSource = { _, _ -> },
            onTestBatchSources = { batchClicked = true },
            onToggleSourceStatus = {},
            onReviewEpisodeReport = { _, _, _ -> },
            onUpdateTimeoutSeconds = {},
            onExportJson = { jsonClicked = true },
            onExportCsv = {},
          )
        }
      }
    }

    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("admin_health_reports_tab").assertIsDisplayed()
    composeTestRule.onNodeWithText("تقارير الحلقات والمصادر").assertIsDisplayed()
    composeTestRule
      .onNodeWithTag("admin_health_reports_tab")
      .performScrollToNode(hasTestTag("admin_issue_report_rep-101"))
    composeTestRule.onNodeWithTag("admin_issue_report_rep-101").assertIsDisplayed()
    composeTestRule
      .onNodeWithTag("admin_health_reports_tab")
      .performScrollToNode(hasTestTag("source_health_card_src-101"))
    composeTestRule.onNodeWithTag("source_health_card_src-101").assertIsDisplayed()
    composeTestRule
      .onNodeWithTag("admin_health_reports_tab")
      .performScrollToNode(hasTestTag("health_batch_test_button"))
    composeTestRule.onNodeWithTag("health_batch_test_button").performClick()
    composeTestRule.onNodeWithTag("health_export_json_button").performClick()
    composeTestRule.waitForIdle()

    assertTrue(batchClicked)
    assertTrue(jsonClicked)
  }

  @Test
  fun `anime detail screen shows honest empty episode state instead of fake episode card`() =
    runTest {
      val testDispatcher = StandardTestDispatcher(testScheduler)
      Dispatchers.setMain(testDispatcher)
      try {
        db.animeDao().upsertAnime(
          AnimeEntity(id = 909L, titleRomaji = "Empty Ep Show", titleEnglish = "Empty Ep Show")
        )
        val stubAniList =
          object : AniListApi {
            override suspend fun queryPage(request: GraphQlRequest) = AniListPageResponse()

            override suspend fun queryDetail(request: GraphQlRequest) =
              AniListDetailResponse(
                data = AniListDetailData(Media = AniListMedia(id = 909L, title = AniListTitle(english = "Empty Ep Show")))
              )
          }
        val stubJikan =
          object : JikanApi {
            override suspend fun getAnimeEpisodes(malId: Long, page: Int) = JikanEpisodesResponse(emptyList())

            override suspend fun getEpisodeThumbnails(malId: Long, page: Int) = JikanEpisodeVideosResponse(emptyList())
          }

        val catalogRepo =
          AnimeCatalogRepository(
            aniListApi = stubAniList,
            jikanApi = stubJikan,
            animeDao = db.animeDao(),
            seasonAndEpisodeDao = db.seasonAndEpisodeDao(),
            animeDetailCacheDao = db.animeDetailCacheDao(),
            database = db,
          )
        val bridge = SupabaseBridge(OkHttpClient(), "", "")
        val vm =
          AnimeDetailViewModel(
            animeId = 909L,
            catalogRepository = catalogRepo,
            streamingSourceRepository = StreamingSourceRepository(db.videoSourceDao(), db.profileDao(), bridge),
            userRepository =
              UserRepository(
                profileDao = db.profileDao(),
                animeDao = db.animeDao(),
                userActivityDao = db.userActivityDao(),
                notificationDao = db.notificationDao(),
                sessionPreferences = SessionPreferences(context),
                supabaseBridge = bridge,
                followedAnimeDao = db.followedAnimeDao(),
              ),
            communityRepository = CommunityRepository(db.communityDao(), db.profileDao()),
          )

        composeTestRule.setContent {
          AnimoraTheme {
            AnimeDetailScreen(
              viewModel = vm,
              currentUserId = null,
              isAdmin = false,
              onBack = {},
              onWatchEpisode = { _, _, _ -> },
              onOpenRelatedAnime = {},
              onOpenUserProfile = {},
              onRequireAuth = {},
            )
          }
        }

        val deadline = System.currentTimeMillis() + 5_000L
        while ((vm.uiState.value.detail == null || vm.uiState.value.isRefreshing) &&
          System.currentTimeMillis() < deadline
        ) {
          advanceUntilIdle()
          Thread.sleep(20)
        }
        advanceUntilIdle()
        composeTestRule.waitForIdle()

        composeTestRule
          .onNodeWithTag("anime_detail_lazy_column")
          .performScrollToNode(hasTestTag("episodes_empty_state"))
        composeTestRule.onNodeWithTag("episodes_empty_state").assertIsDisplayed()
      } finally {
        Dispatchers.resetMain()
      }
    }
}
