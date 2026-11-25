package com.example

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.core.auth.GoogleAccountInfo
import com.example.core.i18n.AppLanguage
import com.example.core.i18n.stringsForLanguage
import com.example.core.network.SupabaseBridge
import com.example.core.security.UrlSafetyValidator
import com.example.data.local.AnimeEntity
import com.example.data.local.AnimoraDatabase
import com.example.data.local.AnimoraThemeMode
import com.example.data.local.SessionPreferences
import com.example.data.local.SourceStatus
import com.example.data.local.SourceType
import com.example.data.local.UserRole
import com.example.data.local.WatchlistStatus
import com.example.data.repository.AdminRepository
import com.example.data.repository.CommunityRepository
import com.example.data.repository.PersonalizedRecommendationEngine
import com.example.data.repository.StreamingSourceRepository
import com.example.data.repository.UserRepository
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class AnimoraCoreTest {

  private lateinit var db: AnimoraDatabase
  private lateinit var prefs: SessionPreferences
  private lateinit var userRepo: UserRepository
  private lateinit var sourceRepo: StreamingSourceRepository
  private lateinit var communityRepo: CommunityRepository
  private lateinit var adminRepo: AdminRepository
  private lateinit var recommendationEngine: PersonalizedRecommendationEngine
  private lateinit var bridge: SupabaseBridge
  private var simulateNetworkOffline = false
  private var logoutCallCount = 0
  private var refreshCallCount = 0
  private val remoteProfiles = mutableMapOf<String, org.json.JSONObject>()

  @Before
  fun setup() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    db =
      Room.inMemoryDatabaseBuilder(context, AnimoraDatabase::class.java)
        .allowMainThreadQueries()
        .build()
    prefs = SessionPreferences(context)
    val fakeClient =
      OkHttpClient.Builder()
        .addInterceptor { chain ->
          if (simulateNetworkOffline) {
            throw java.io.IOException("Simulated offline network")
          }
          val req = chain.request()
          val path = req.url.encodedPath
          val grantType = req.url.queryParameter("grant_type")
          val mediaJson = "application/json; charset=utf-8".toMediaType()
          fun jsonRes(code: Int, body: String): okhttp3.Response =
            okhttp3.Response.Builder()
              .request(req)
              .protocol(okhttp3.Protocol.HTTP_1_1)
              .code(code)
              .message(if (code in 200..299) "OK" else "Error")
              .body(body.toResponseBody(mediaJson))
              .build()

          when {
            path.endsWith("/auth/v1/token") && grantType == "id_token" -> {
              val bodyStr =
                okio.Buffer().also { req.body?.writeTo(it) }.readUtf8()
              val json = org.json.JSONObject(bodyStr)
              val idToken = json.optString("id_token")
              val email = if (idToken.contains("admin")) "founder@gmail.com" else "viewer@animora.app"
              val uid = if (idToken.contains("admin")) "sb-uid-admin" else "sb-uid-user"
              val sub = if (idToken.contains("admin")) "google-sub-1" else "sub-user"
              val name = if (idToken.contains("admin")) "Founder Otaku" else "Viewer"
              val avatar =
                if (idToken.contains("admin")) "https://lh3.googleusercontent.com/a/avatar1"
                else ""
              jsonRes(
                200,
                """
                {
                  "access_token": "sb-access-$uid",
                  "refresh_token": "sb-refresh-$uid",
                  "expires_in": 3600,
                  "user": {
                    "id": "$uid",
                    "email": "$email",
                    "user_metadata": {
                      "full_name": "$name",
                      "avatar_url": "$avatar",
                      "provider_id": "$sub"
                    }
                  }
                }
                """.trimIndent(),
              )
            }
            path.endsWith("/auth/v1/token") && grantType == "pkce" -> {
              jsonRes(
                200,
                """
                {
                  "access_token": "sb-access-pkce",
                  "refresh_token": "sb-refresh-pkce",
                  "expires_in": 3600,
                  "user": {
                    "id": "sb-uid-pkce",
                    "email": "yasser@gmail.com",
                    "user_metadata": {
                      "full_name": "Yasser Animora",
                      "picture": "https://lh3.googleusercontent.com/a/yasser-avatar",
                      "sub": "google-sub-pkce"
                    }
                  }
                }
                """.trimIndent(),
              )
            }
            path.endsWith("/auth/v1/token") && grantType == "refresh_token" -> {
              refreshCallCount++
              jsonRes(
                200,
                """
                {
                  "access_token": "sb-access-refreshed",
                  "refresh_token": "sb-refresh-new",
                  "expires_in": 3600,
                  "user": {
                    "id": "sb-uid-pkce",
                    "email": "yasser@gmail.com",
                    "user_metadata": {
                      "full_name": "Yasser Animora",
                      "picture": "https://lh3.googleusercontent.com/a/yasser-avatar",
                      "sub": "google-sub-pkce"
                    }
                  }
                }
                """.trimIndent(),
              )
            }
            path.endsWith("/auth/v1/user") -> {
              jsonRes(
                200,
                """
                {
                  "id": "sb-uid-pkce",
                  "email": "yasser@gmail.com",
                  "user_metadata": {
                    "full_name": "Yasser Animora",
                    "avatar_url": "https://lh3.googleusercontent.com/a/yasser-avatar",
                    "sub": "google-sub-pkce"
                  }
                }
                """.trimIndent(),
              )
            }
            path.endsWith("/auth/v1/logout") -> {
              logoutCallCount++
              jsonRes(204, "")
            }
            path.endsWith("/rest/v1/profiles") && req.method == "GET" -> {
              val eqId = req.url.queryParameter("id")?.removePrefix("eq.")
              val row = eqId?.let { remoteProfiles[it] }
              jsonRes(200, if (row != null) "[$row]" else "[]")
            }
            path.endsWith("/rest/v1/profiles") && req.method == "POST" -> {
              val bodyStr = okio.Buffer().also { req.body?.writeTo(it) }.readUtf8()
              val arr = org.json.JSONArray(bodyStr)
              val row = arr.getJSONObject(0)
              remoteProfiles[row.getString("id")] = row
              jsonRes(201, "[$row]")
            }
            path.endsWith("/rest/v1/profiles") && req.method == "PATCH" -> {
              val eqId = req.url.queryParameter("id")?.removePrefix("eq.")
              val bodyStr = okio.Buffer().also { req.body?.writeTo(it) }.readUtf8()
              val patch = org.json.JSONObject(bodyStr)
              if (eqId != null) {
                val existing = remoteProfiles[eqId] ?: org.json.JSONObject().put("id", eqId).put("role", "USER")
                patch.keys().forEach { k -> existing.put(k, patch.get(k)) }
                remoteProfiles[eqId] = existing
              }
              jsonRes(204, "")
            }
            else -> jsonRes(200, "[]")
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
        db.profileDao(),
        db.animeDao(),
        db.userActivityDao(),
        db.notificationDao(),
        prefs,
        bridge,
      )
    sourceRepo = StreamingSourceRepository(db.videoSourceDao(), db.profileDao(), bridge)
    communityRepo = CommunityRepository(db.communityDao(), db.profileDao())
    adminRepo =
      AdminRepository(
        db.profileDao(),
        db.animeDao(),
        db.seasonAndEpisodeDao(),
        db.videoSourceDao(),
        db.communityDao(),
        db.appSettingsDao(),
      )
    recommendationEngine = PersonalizedRecommendationEngine(db.animeDao(), db.userActivityDao())
  }

  @After
  fun tearDown() {
    db.close()
  }

  @Test
  fun `url safety validation rejects insecure schemes and local addresses`() {
    assertTrue(UrlSafetyValidator.isSafeHttpsUrl("https://cdn.example.com/stream/master.m3u8"))
    assertFalse(UrlSafetyValidator.isSafeHttpsUrl("http://cdn.example.com/stream.mp4"))
    assertFalse(UrlSafetyValidator.isSafeHttpsUrl("javascript:alert(1)"))
    assertFalse(UrlSafetyValidator.isSafeHttpsUrl("https://127.0.0.1/internal"))
    assertFalse(UrlSafetyValidator.isSafeHttpsUrl("https://192.168.1.5/video.mp4"))
  }

  @Test
  fun `localization supports Arabic RTL, French, and English across new navigation and drawer`() {
    assertTrue(AppLanguage.AR.isRtl)
    assertFalse(AppLanguage.EN.isRtl)
    assertFalse(AppLanguage.FR.isRtl)
    assertEquals("الرئيسية", stringsForLanguage(AppLanguage.AR).navHome)
    assertEquals("المتابعة باستخدام Google", stringsForLanguage(AppLanguage.AR).continueWithGoogle)
    assertEquals("Accueil", stringsForLanguage(AppLanguage.FR).navHome)
    assertEquals("Home", stringsForLanguage(AppLanguage.EN).navHome)
    assertEquals("Community", stringsForLanguage(AppLanguage.EN).navCommunity)
  }

  @Test
  fun `google sign-in creates profile on first login and preserves returning user`() = runTest {
    remoteProfiles["sb-uid-admin"] =
      org.json.JSONObject()
        .put("id", "sb-uid-admin")
        .put("username", "Founder Otaku")
        .put("bio", "")
        .put("avatar_url", "https://lh3.googleusercontent.com/a/avatar1")
        .put("role", UserRole.ADMIN.name)

    val firstLogin =
      userRepo
        .signInWithGoogleAccount(
          GoogleAccountInfo(
            googleSub = "google-sub-1",
            email = "founder@gmail.com",
            displayName = "Founder Otaku",
            avatarUrl = "https://lh3.googleusercontent.com/a/avatar1",
            idToken = "mock-google-id-token-admin",
            nonce = "raw-nonce",
          )
        )
        .getOrThrow()

    assertEquals(UserRole.ADMIN.name, firstLogin.role)
    assertEquals("google-sub-1", firstLogin.googleId)
    assertEquals("https://lh3.googleusercontent.com/a/avatar1", firstLogin.avatarUrl)
    assertEquals("sb-uid-admin", prefs.currentUserId.first())
    assertEquals("sb-refresh-sb-uid-admin", prefs.getSupabaseRefreshToken())

    // Returning Google user should reuse same profile ID without creating a duplicate
    val returningLogin =
      userRepo
        .signInWithGoogleAccount(
          GoogleAccountInfo(
            googleSub = "google-sub-1",
            email = "founder@gmail.com",
            displayName = "Founder Otaku Updated",
            avatarUrl = "https://lh3.googleusercontent.com/a/avatar2",
            idToken = "mock-google-id-token-admin",
            nonce = "raw-nonce",
          )
        )
        .getOrThrow()

    assertEquals(firstLogin.id, returningLogin.id)
    assertEquals(1, db.profileDao().countUsers())

    // Welcome notification created for first-time user
    val notifs = userRepo.observeNotifications(firstLogin.id).first()
    assertEquals(1, notifs.size)
    assertEquals(1, userRepo.observeUnreadNotificationsCount(firstLogin.id).first())
    userRepo.markNotificationsRead(firstLogin.id)
    assertEquals(0, userRepo.observeUnreadNotificationsCount(firstLogin.id).first())
  }

  @Test
  fun `rbac prevents non-admin from managing video sources and admin features`() = runTest {
    remoteProfiles["sb-uid-admin"] =
      org.json.JSONObject()
        .put("id", "sb-uid-admin")
        .put("username", "Founder")
        .put("bio", "")
        .put("role", UserRole.ADMIN.name)

    val admin =
      userRepo
        .signInWithGoogleAccount(
          GoogleAccountInfo("sub-admin", "founder@animora.app", "Founder", null, "mock-id-admin", "n1")
        )
        .getOrThrow()
    val normalUser =
      userRepo
        .signInWithGoogleAccount(
          GoogleAccountInfo("sub-user", "viewer@animora.app", "Viewer", null, "mock-id-user", "n2")
        )
        .getOrThrow()

    assertEquals(UserRole.ADMIN.name, admin.role)
    assertEquals(UserRole.USER.name, normalUser.role)

    val forbiddenResult =
      sourceRepo.upsertSource(
        adminUserId = normalUser.id,
        animeId = 1L,
        seasonNumber = 1,
        episodeNumber = 1,
        sourceName = "Illegal",
        sourceType = SourceType.HLS_M3U8,
        url = "https://cdn.example.com/ep1.m3u8",
        language = "JA",
        subtitleLanguage = "AR",
        quality = "1080p",
        status = SourceStatus.ACTIVE,
        isPrimary = true,
        priorityOrder = 0,
      )
    assertTrue(forbiddenResult.isFailure)
    assertTrue(forbiddenResult.exceptionOrNull() is SecurityException)

    val allowedResult =
      sourceRepo.upsertSource(
        adminUserId = admin.id,
        animeId = 1L,
        seasonNumber = 1,
        episodeNumber = 1,
        sourceName = "Official CDN",
        sourceType = SourceType.HLS_M3U8,
        url = "https://cdn.example.com/ep1.m3u8",
        language = "JA",
        subtitleLanguage = "AR",
        quality = "1080p",
        status = SourceStatus.ACTIVE,
        isPrimary = true,
        priorityOrder = 0,
      )
    assertTrue(allowedResult.isSuccess)
    val sources = sourceRepo.observePlayableSources(1L, 1, 1).first()
    assertEquals(1, sources.size)

    assertTrue(adminRepo.loadStats(normalUser.id).isFailure)
    assertTrue(adminRepo.loadStats(admin.id).isSuccess)
  }

  @Test
  fun `watch progress, history deletion, community replies, and settings persist properly`() = runTest {
    val user =
      userRepo
        .signInWithGoogleAccount(
          GoogleAccountInfo("sub-otaku", "otaku@animora.app", "Otaku", null, "mock-id-otaku", "n3")
        )
        .getOrThrow()

    db.animeDao().upsertAnimeList(
      listOf(
        AnimeEntity(id = 10L, titleRomaji = "Cyber Blade", genresCsv = "Action,Sci-Fi", averageScore = 88, popularity = 50000),
        AnimeEntity(id = 11L, titleRomaji = "Star Odyssey", genresCsv = "Action,Sci-Fi", averageScore = 90, popularity = 40000),
        AnimeEntity(id = 12L, titleRomaji = "Cafe Calm", genresCsv = "Slice of Life", averageScore = 70, popularity = 10000),
      )
    )

    userRepo.toggleFavorite(user.id, 10L, currentlyFavorite = false)
    userRepo.setWatchlistStatus(user.id, 10L, WatchlistStatus.WATCHING)
    userRepo.saveWatchProgress(user.id, 10L, 1, 1, positionMs = 950_000L, durationMs = 1_000_000L)

    val progress = userRepo.observeAnimeProgress(user.id, 10L).first()
    assertTrue(progress.first().completed)

    assertEquals(1, userRepo.observeWatchHistoryWithAnime(user.id).first().size)
    userRepo.removeWatchHistoryItem(user.id, 10L, 1, 1)
    assertEquals(0, userRepo.observeWatchHistoryWithAnime(user.id).first().size)

    val recs = recommendationEngine.observeRecommendations(user.id).first()
    assertEquals(11L, recs.first().id)

    val parentComment =
      communityRepo.addComment(user.id, 10L, 1, "Amazing episode!", isSpoiler = true).getOrThrow()
    val replyComment =
      communityRepo
        .addComment(
          userId = user.id,
          animeId = 10L,
          episodeNumber = 1,
          content = "Totally agree!",
          isSpoiler = false,
          parentCommentId = parentComment.id,
        )
        .getOrThrow()
    assertEquals(parentComment.id, replyComment.parentCommentId)

    communityRepo.toggleLike(user.id, parentComment.id).getOrThrow()
    val comments = communityRepo.observeComments(10L, 1).first()
    assertEquals(2, comments.size)

    // Deleting parent deletes replies cleanly
    communityRepo.deleteComment(user.id, parentComment.id).getOrThrow()
    assertEquals(0, communityRepo.observeComments(10L, 1).first().size)

    // Settings persistence
    prefs.setThemeMode(AnimoraThemeMode.AMOLED_BLACK)
    prefs.setDefaultPlaybackSpeed(1.5f)
    prefs.setPreferredSubtitleLang("FR")
    assertEquals(AnimoraThemeMode.AMOLED_BLACK, prefs.themeMode.first())
    assertEquals(1.5f, prefs.defaultPlaybackSpeed.first(), 0.01f)
    assertEquals("FR", prefs.preferredSubtitleLang.first())
  }

  @Test
  fun `oauth pkce flow, supabase url normalization, session refresh, and logout work end to end`() = runTest {
    // 1. Bare project ref normalizes cleanly
    assertEquals(
      "https://projref1234.supabase.co",
      SupabaseBridge.normalizeSupabaseUrl("projref1234"),
    )
    assertEquals(
      "https://projref1234.supabase.co",
      SupabaseBridge.normalizeSupabaseUrl("https://projref1234.supabase.co/"),
    )

    val app = ApplicationProvider.getApplicationContext<android.app.Application>()
    val container = AppContainer(app)
    val pkce = container.googleSignInHelper.createPkcePair()
    assertTrue(pkce.codeVerifier.length >= 43)
    assertTrue(pkce.codeChallenge.isNotBlank())
    assertFalse(pkce.codeChallenge.contains("="))

    val expectedBase = "https://projref1234.supabase.co"
    val authorizeUrl =
      bridge.buildGoogleOAuthAuthorizeUrl(codeChallenge = pkce.codeChallenge)!!
    assertTrue(authorizeUrl.startsWith("$expectedBase/auth/v1/authorize"))
    assertTrue(authorizeUrl.contains("provider=google"))
    assertTrue(authorizeUrl.contains("code_challenge=${pkce.codeChallenge}"))
    assertTrue(authorizeUrl.contains("code_challenge_method=s256"))

    prefs.saveOAuthPkceVerifier(pkce.codeVerifier)
    val pkceIntent =
      android.content.Intent(
        android.content.Intent.ACTION_VIEW,
        android.net.Uri.parse("${SupabaseBridge.REDIRECT_URI}?code=pkce-auth-code-123"),
      )
    container.handleOAuthRedirectIntent(pkceIntent)
    val payload = container.oauthCallbackPayload.value as AppContainer.OAuthCallbackPayload.PkceCode
    assertEquals("pkce-auth-code-123", payload.code)
    container.consumeOAuthCallback()

    // 2. Complete PKCE session & persist real Google user info
    val verifier = prefs.consumeOAuthPkceVerifier()!!
    val profile = userRepo.completeSupabasePkceSession(payload.code, verifier).getOrThrow()
    assertEquals("sb-uid-pkce", profile.id)
    assertEquals("Yasser Animora", profile.username)
    assertEquals("yasser@gmail.com", profile.email)
    assertEquals("https://lh3.googleusercontent.com/a/yasser-avatar", profile.avatarUrl)
    assertEquals("sb-uid-pkce", prefs.currentUserId.first())
    assertEquals("sb-refresh-pkce", prefs.getSupabaseRefreshToken())
    assertTrue(remoteProfiles.containsKey("sb-uid-pkce"))

    // 3. Force near-expiry and verify restoreAndRefreshSessionIfNeeded refreshes token seamlessly
    prefs.saveSupabaseTokens("sb-refresh-pkce", (System.currentTimeMillis() / 1000L) - 10L)
    userRepo.restoreAndRefreshSessionIfNeeded().getOrThrow()
    assertEquals(1, refreshCallCount)
    assertEquals("sb-refresh-new", prefs.getSupabaseRefreshToken())
    assertEquals("sb-access-refreshed", db.profileDao().getProfileById("sb-uid-pkce")?.supabaseToken)

    // 4. Offline startup keeps cached user session intact without forcing logout
    simulateNetworkOffline = true
    prefs.saveSupabaseTokens("sb-refresh-new", 0L)
    userRepo.restoreAndRefreshSessionIfNeeded()
    assertEquals("sb-uid-pkce", prefs.currentUserId.first())
    simulateNetworkOffline = false

    // 5. Logout clears DataStore session, clears Room token, and invokes Supabase /auth/v1/logout
    userRepo.logout()
    assertEquals(null, prefs.currentUserId.first())
    assertEquals(null, prefs.getSupabaseRefreshToken())
    assertEquals(null, db.profileDao().getProfileById("sb-uid-pkce")?.supabaseToken)
    assertEquals(1, logoutCallCount)

    // 6. Error callback parsing
    val errorIntent =
      android.content.Intent(
        android.content.Intent.ACTION_VIEW,
        android.net.Uri.parse("${SupabaseBridge.REDIRECT_URI}?error_description=access_denied"),
      )
    container.handleOAuthRedirectIntent(errorIntent)
    assertEquals(
      AppContainer.OAuthCallbackPayload.Failure("access_denied"),
      container.oauthCallbackPayload.value,
    )
  }
}
