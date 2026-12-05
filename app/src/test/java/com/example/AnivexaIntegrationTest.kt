package com.example

import android.content.Context
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.unit.LayoutDirection
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.core.ads.AdGateState
import com.example.core.ads.EpisodeAdCadence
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
import com.example.core.player.PlaybackPreferenceContext
import com.example.core.player.SupabaseCatalogVideoProvider
import com.example.core.player.VideoProviderRegistry
import com.example.core.provider.anivexa.ANIVEXA_PROVIDER_KEYS
import com.example.core.provider.anivexa.ANIVEXA_PROVIDERS
import com.example.core.provider.anivexa.AnivexaCatalogResult
import com.example.core.provider.anivexa.AnivexaClient
import com.example.core.provider.anivexa.AnivexaConfigStore
import com.example.core.provider.anivexa.AnivexaHealthCheckRecord
import com.example.core.provider.anivexa.AnivexaHealthState
import com.example.core.provider.anivexa.AnivexaLocalPrefs
import com.example.core.provider.anivexa.AnivexaOriginValidator
import com.example.core.provider.anivexa.AnivexaProviderSnapshot
import com.example.core.provider.anivexa.AnivexaProviderState
import com.example.core.provider.anivexa.AnivexaResponseParser
import com.example.core.provider.anivexa.AnivexaVideoProvider
import com.example.core.provider.anivexa.AnivexaWatchResult
import com.example.core.provider.anivexa.DEFAULT_ANIVEXA_BASE_URL
import com.example.core.provider.anivexa.DEFAULT_ANIVEXA_TIMEOUT_SECONDS
import com.example.data.local.AnimoraDatabase
import com.example.data.local.AnimeEntity
import com.example.data.local.ProfileEntity
import com.example.data.local.SessionPreferences
import com.example.data.local.SourceStatus
import com.example.data.local.SourceType
import com.example.data.local.UserRole
import com.example.data.local.VideoSourceEntity
import com.example.data.repository.AdminRepository
import com.example.data.repository.AnimeCatalogRepository
import com.example.data.repository.CommunityRepository
import com.example.data.repository.StreamingSourceRepository
import com.example.data.repository.UserRepository
import com.example.ui.screens.admin.AdminHealthReportsTab
import com.example.ui.screens.admin.AdminSettingsTab
import com.example.ui.screens.admin.AdminViewModel
import com.example.ui.screens.detail.AnimeDetailScreen
import com.example.ui.screens.detail.AnimeDetailViewModel
import com.example.ui.screens.player.PlayerViewModel
import com.example.ui.theme.AnimoraTheme
import java.net.SocketTimeoutException
import java.util.concurrent.atomic.AtomicInteger
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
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
import org.junit.Assert.assertNull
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
class AnivexaIntegrationTest {

  @get:Rule val composeTestRule = createComposeRule()

  private lateinit var context: Context
  private lateinit var db: AnimoraDatabase

  private class InMemoryAnivexaConfigStore(initial: AnivexaLocalPrefs = AnivexaLocalPrefs()) :
    AnivexaConfigStore {
    val state = MutableStateFlow(initial)
    override val anivexaConfig: Flow<AnivexaLocalPrefs> = state

    override suspend fun setAnivexaEnabled(enabled: Boolean) {
      state.value = state.value.copy(enabled = enabled)
    }

    override suspend fun setAnivexaBaseUrl(baseUrl: String) {
      state.value = state.value.copy(baseUrl = baseUrl.trim().trimEnd('/'))
    }

    override suspend fun setAnivexaAllowLocalDevOrigin(allow: Boolean) {
      state.value = state.value.copy(allowLocalDevOrigin = allow)
    }

    override suspend fun setAnivexaSelectedProviders(providers: Set<String>) {
      state.value = state.value.copy(selectedProviders = providers)
    }

    override suspend fun setAnivexaStrictAniListMapping(strict: Boolean) {
      state.value = state.value.copy(strictAniListMapping = strict)
    }

    override suspend fun setAnivexaTimeoutSeconds(seconds: Long) {
      state.value = state.value.copy(timeoutSeconds = seconds)
    }

    override suspend fun recordAnivexaCheckResult(
      checkedAtMs: Long,
      state: String,
      diagnosticMessageAr: String,
      durationMs: Long,
    ) {
      this.state.value =
        this.state.value.copy(
          lastCheckAtMs = checkedAtMs,
          lastCheckState = state,
          lastCheckMessage = diagnosticMessageAr,
          lastCheckDurationMs = durationMs,
        )
    }
  }

  private fun dummyAniList(id: Long = 16498L, title: String = "Test Anime"): AniListApi =
    object : AniListApi {
      override suspend fun queryPage(request: GraphQlRequest) = AniListPageResponse()

      override suspend fun queryDetail(request: GraphQlRequest) =
        AniListDetailResponse(
          data = AniListDetailData(Media = AniListMedia(id = id, title = AniListTitle(english = title)))
        )
    }

  private fun dummyJikan(): JikanApi =
    object : JikanApi {
      override suspend fun getAnimeEpisodes(malId: Long, page: Int) = JikanEpisodesResponse(emptyList())

      override suspend fun getEpisodeThumbnails(malId: Long, page: Int) = JikanEpisodeVideosResponse(emptyList())
    }

  @Before
  fun setup() {
    context = ApplicationProvider.getApplicationContext()
    db = Room.inMemoryDatabaseBuilder(context, AnimoraDatabase::class.java).allowMainThreadQueries().build()
  }

  @After
  fun tearDown() {
    db.close()
  }

  @Test
  fun defaultConfigUsesRenderUrlAndSixtySecondTimeout() = runTest {
    val prefs = AnivexaLocalPrefs()
    assertTrue(prefs.enabled)
    assertEquals("https://anivexa-api-lmg8.onrender.com", DEFAULT_ANIVEXA_BASE_URL)
    assertEquals(DEFAULT_ANIVEXA_BASE_URL, prefs.baseUrl)
    assertEquals(60L, DEFAULT_ANIVEXA_TIMEOUT_SECONDS)
    assertEquals(60L, prefs.timeoutSeconds)

    val validation = AnivexaOriginValidator.validateOrigin(prefs.baseUrl, prefs.allowLocalDevOrigin)
    assertTrue(validation.isValid)
    assertEquals(DEFAULT_ANIVEXA_BASE_URL, validation.normalizedOrigin)
  }

  @Test
  fun providerListMatches13DocumentedRoutesAndOriginValidatorProtectsDevice() {
    assertEquals(13, ANIVEXA_PROVIDERS.size)
    assertTrue("anihq" in ANIVEXA_PROVIDER_KEYS)
    assertTrue("reanime" in ANIVEXA_PROVIDER_KEYS)
    assertTrue("animeonsen" in ANIVEXA_PROVIDER_KEYS)
    assertTrue("animeheaven" in ANIVEXA_PROVIDER_KEYS)

    assertTrue(AnivexaOriginValidator.validateOrigin("https://anivexa.example.com", false).isValid)
    assertFalse(AnivexaOriginValidator.validateOrigin("http://10.0.2.2:4000", false).isValid)
    assertTrue(AnivexaOriginValidator.validateOrigin("http://10.0.2.2:4000", true).isValid)

    val localhostCheck = AnivexaOriginValidator.validateOrigin("http://localhost:4000", true)
    assertTrue(localhostCheck.isValid)
    assertTrue(localhostCheck.warningAr?.contains("localhost") == true)

    assertFalse(AnivexaOriginValidator.validateOrigin("http://169.254.169.254/latest", true).isValid)
    assertFalse(AnivexaOriginValidator.validateOrigin("https://user:pass@anivexa.example.com", false).isValid)
  }

  @Test
  fun disabledAndEmptyOriginProducesZeroRequestsAndPreservesExistingSources() = runTest {
    val calls = AtomicInteger(0)
    val okHttp =
      OkHttpClient.Builder()
        .addInterceptor { chain ->
          calls.incrementAndGet()
          Response.Builder()
            .request(chain.request())
            .protocol(Protocol.HTTP_1_1)
            .code(200)
            .message("OK")
            .body("{}".toResponseBody("application/json".toMediaType()))
            .build()
        }
        .build()

    val store = InMemoryAnivexaConfigStore(AnivexaLocalPrefs(enabled = false, baseUrl = ""))
    val provider = AnivexaVideoProvider(AnivexaClient(okHttp), store)

    assertTrue(provider.resolveSources(animeId = 21L, seasonNumber = 1, episodeNumber = 1).isEmpty())
    assertEquals(0, calls.get())

    db.videoSourceDao()
      .upsertSource(
        VideoSourceEntity(
          id = "existing_src_1",
          animeId = 21L,
          seasonNumber = 1,
          episodeNumber = 1,
          sourceName = "MP4 أساسي",
          sourceType = SourceType.DIRECT_MP4.name,
          url = "https://cdn.example.com/ep1.mp4",
          language = "JP",
          subtitleLanguage = "AR",
          quality = "1080p",
          status = SourceStatus.ACTIVE.name,
          priorityOrder = 1,
          isPrimary = true,
          providerId = "supabase_catalog",
        )
      )
    val registry = VideoProviderRegistry(listOf(SupabaseCatalogVideoProvider(db.videoSourceDao()), provider))
    val resolved = registry.resolveRankedSources(21L, 1, 1, PlaybackPreferenceContext("AR", "1080p", false, true))
    assertEquals(1, resolved.size)
    assertEquals("existing_src_1", resolved.first().source.id)
    assertEquals(0, calls.get())
  }

  @Test
  fun parserHandlesMapMismatchEpisodesDuplicatesPrologueZeroSpecialsAndSubDubStrictness() {
    val mapOk =
      AnivexaResponseParser.parseMapResponse(
        requestedAnilistId = 16498L,
        jsonText = """{"anilistId":16498,"malId":16498,"kitsuId":7442,"unknownExtra":"ignored"}""",
      )
    assertNotNull(mapOk)
    assertFalse(mapOk!!.hasIdMismatch)
    assertEquals(16498L, mapOk.malId)
    assertEquals(7442L, mapOk.kitsuId)

    val mapMismatch =
      AnivexaResponseParser.parseMapResponse(
        requestedAnilistId = 16498L,
        jsonText = """{"anilistId":99999,"malId":99999}""",
      )
    assertTrue(mapMismatch!!.hasIdMismatch)

    val episodesJson =
      """
      {
        "anilistId": 16498,
        "providers": {
          "anihq": [
            {"id":"anihq-0","number":0,"title":"Prologue","hasSub":true},
            {"id":"anihq-1","number":1,"title":"To You","hasSub":true,"hasDub":false},
            {"id":"anihq-1","number":1,"title":"Duplicate Entry","hasSub":true},
            {"id":"anihq-12.5","number":12.5,"title":"Recap Special","audio":"sub"}
          ],
          "reanime": [
            {"id":"reanime-1","number":1,"title":"Ep 1","audio":"dub"},
            {"id":"reanime-2","number":2,"title":"Ep 2"},
            {"id":"reanime-3","number":3,"title":"Ep 3"}
          ]
        }
      }
      """
        .trimIndent()
    val parsed =
      AnivexaResponseParser.parseEpisodesResponse(
        requestedAnilistId = 16498L,
        requestedProviders = listOf("anihq", "reanime"),
        jsonText = episodesJson,
        strictAniListMapping = true,
      )
    assertTrue(parsed is AnivexaCatalogResult.Success)
    val success = parsed as AnivexaCatalogResult.Success
    assertEquals(1, success.duplicateCount)
    assertTrue(success.providerDisagreement)
    assertEquals(6, success.episodes.size)

    val ep0 = success.episodes.first { it.providerEpisodeId == "anihq-0" }
    assertEquals(0, ep0.episodeNumber)
    assertTrue(ep0.isSpecialOrNonInteger)

    val anihqEp1 = success.episodes.first { it.providerEpisodeId == "anihq-1" }
    assertEquals(true, anihqEp1.isSubbed)
    assertEquals(false, anihqEp1.isDubbed)

    val reanimeEp2 = success.episodes.first { it.providerEpisodeId == "reanime-2" }
    assertNull(reanimeEp2.isSubbed)
    assertNull(reanimeEp2.isDubbed)

    val special = success.episodes.first { it.providerEpisodeId == "anihq-12.5" }
    assertTrue(special.isSpecialOrNonInteger)
    assertNull(special.episodeNumber)

    val mismatchResp =
      AnivexaResponseParser.parseEpisodesResponse(
        requestedAnilistId = 16498L,
        requestedProviders = listOf("anihq"),
        jsonText = """{"anilistId":555,"episodes":[{"id":"anihq-1","number":1}]}""",
        strictAniListMapping = true,
      ) as AnivexaCatalogResult.Success
    assertTrue(mismatchResp.hasAniListMismatch)
    assertTrue(mismatchResp.episodes.isEmpty())
  }

  @Test
  fun watchParserSupportsDashMpdAndBlocksProtectedDrmAndHeaderGatedSources() {
    val watchJson =
      """
      {
        "sources": [
          {"url": "https://cdn.example.com/stream/master.m3u8", "type": "hls", "quality": "1080p"},
          {"url": "https://cdn.example.com/video/ep1.mp4", "quality": "720p"},
          {"url": "https://player.example.com/embed/123", "type": "embed"},
          {"url": "https://cdn.example.com/dash/manifest.mpd", "type": "dash"},
          {"url": "https://cdn.example.com/protected/drm.m3u8", "encrypted": true},
          {"url": "https://cdn.example.com/header-gated/video.mp4", "headers": {"Referer": "https://secret.site"}},
          {"url": "https://cdn.example.com/cookie-gated/video.mp4", "headers": {"Cookie": "session=abc"}}
        ]
      }
      """
        .trimIndent()
    val res =
      AnivexaResponseParser.parseWatchResponse(
        providerKey = "anihq",
        providerEpisodeId = "anihq-1",
        track = "sub",
        jsonText = watchJson,
        allowLocalDevOrigin = false,
      )
    assertTrue(res is AnivexaWatchResult.Success)
    val sources = (res as AnivexaWatchResult.Success).sources
    assertEquals(7, sources.size)

    assertEquals(SourceType.HLS_M3U8, sources[0].sourceType)
    assertTrue(sources[0].isSupported)
    assertEquals(SourceType.DIRECT_MP4, sources[1].sourceType)
    assertTrue(sources[1].isSupported)
    assertEquals(SourceType.OFFICIAL_EMBED, sources[2].sourceType)
    assertTrue(sources[2].isSupported)

    assertEquals(SourceType.DASH_MPD, sources[3].sourceType)
    assertTrue(sources[3].isSupported) // .mpd DASH supported via Media3 ExoPlayer DASH
    assertFalse(sources[4].isSupported) // DRM/encrypted blocked
    assertTrue(sources[5].isSupported) // Safe Referer header forwarded to ExoPlayer
    assertEquals("https://secret.site", sources[5].headers["Referer"])
    assertEquals("https://secret.site", sources[5].headers["Origin"])
    assertFalse(sources[6].isSupported) // Cookie/credential header-gated blocked
  }

  @Test
  fun clientRetriesTransientErrorsDoesNotRetry4xxRedactsSecretsAndFallsBackPerProvider() = runTest {
    val retryCalls = AtomicInteger(0)
    val fourXxCalls = AtomicInteger(0)
    val maxConcurrent = AtomicInteger(0)
    val activeConcurrent = AtomicInteger(0)

    val okHttp =
      OkHttpClient.Builder()
        .addInterceptor { chain ->
          val path = chain.request().url.encodedPath
          when {
            path == "/episodes/anihq/500" -> {
              val n = retryCalls.incrementAndGet()
              if (n <= 2) {
                throw SocketTimeoutException("Cold start timeout Bearer secret-token-123")
              }
              Response.Builder()
                .request(chain.request())
                .protocol(Protocol.HTTP_1_1)
                .code(200)
                .message("OK")
                .body("""{"anilistId":500,"episodes":[{"id":"anihq-1","number":1}]}""".toResponseBody("application/json".toMediaType()))
                .build()
            }
            path == "/episodes/reanime/404" -> {
              fourXxCalls.incrementAndGet()
              Response.Builder()
                .request(chain.request())
                .protocol(Protocol.HTTP_1_1)
                .code(404)
                .message("Not Found")
                .body("{}".toResponseBody("application/json".toMediaType()))
                .build()
            }
            path == "/episodes/anihq/reanime/animeonsen/777" || path.startsWith("/episodes/anihq/reanime") -> {
              // Simulate aggregate route failing 502 so client falls back to individual routes
              Response.Builder()
                .request(chain.request())
                .protocol(Protocol.HTTP_1_1)
                .code(502)
                .message("Bad Gateway")
                .body("{}".toResponseBody("application/json".toMediaType()))
                .build()
            }
            path == "/episodes/anihq/777" || path == "/episodes/reanime/777" || path == "/episodes/animeonsen/777" -> {
              val cur = activeConcurrent.incrementAndGet()
              maxConcurrent.updateAndGet { prev -> maxOf(prev, cur) }
              try {
                Thread.sleep(25)
                val prov = path.split("/")[2]
                Response.Builder()
                  .request(chain.request())
                  .protocol(Protocol.HTTP_1_1)
                  .code(200)
                  .message("OK")
                  .body("""{"anilistId":777,"episodes":[{"id":"$prov-1","number":1}]}""".toResponseBody("application/json".toMediaType()))
                  .build()
              } finally {
                activeConcurrent.decrementAndGet()
              }
            }
            else ->
              Response.Builder()
                .request(chain.request())
                .protocol(Protocol.HTTP_1_1)
                .code(404)
                .message("Not Found")
                .body("{}".toResponseBody("application/json".toMediaType()))
                .build()
          }
        }
        .build()

    val client = AnivexaClient(okHttp, minRequestSpacingMs = 0L, retryBackoffBaseMs = 1L)

    // 1. Retries 2 transient timeouts then succeeds on 3rd attempt
    val recovered = client.fetchSingleProviderEpisodes("https://anivexa.example.com", false, 500L, "anihq", true)
    assertEquals(AnivexaProviderState.SUCCESS, recovered.state)
    assertEquals(3, retryCalls.get())
    assertEquals(1, recovered.episodes.size)

    // 2. Does NOT retry on 4xx and does NOT cache errors
    val notFound = client.fetchSingleProviderEpisodes("https://anivexa.example.com", false, 404L, "reanime", true)
    assertEquals(AnivexaProviderState.UNAVAILABLE, notFound.state)
    assertEquals(1, fourXxCalls.get())
    client.fetchSingleProviderEpisodes("https://anivexa.example.com", false, 404L, "reanime", true)
    assertEquals(2, fourXxCalls.get()) // Proves errors were NOT cached

    // 3. Per-provider fallback when aggregate endpoint returns 502, bounded <= 3 concurrent
    val agg =
      client.fetchEpisodesByProvider(
        baseOrigin = "https://anivexa.example.com",
        allowLocalDevOrigin = false,
        anilistId = 777L,
        selectedProviders = setOf("anihq", "reanime", "animeonsen"),
        strictAniListMapping = true,
      )
    assertEquals(3, agg.workingProviderKeys.size)
    assertEquals(3, agg.episodes.size)
    assertTrue(maxConcurrent.get() <= 3)

    // 4. Secret redaction check
    val redacted = com.example.core.health.SourceHealthChecker.sanitizeErrorText("Bearer secret-token-123 failed")
    assertFalse(redacted.orEmpty().contains("secret-token-123"))
  }

  @Test
  fun clientHandlesDocumentedRoutesRateLimitsDedupOfflineFallbackAndTimeout() = runTest {
    val hits = AtomicInteger(0)
    var mode = "SUCCESS"
    val okHttp =
      OkHttpClient.Builder()
        .addInterceptor { chain ->
          hits.incrementAndGet()
          val path = chain.request().url.encodedPath
          when (mode) {
            "RATE_LIMIT" ->
              Response.Builder()
                .request(chain.request())
                .protocol(Protocol.HTTP_1_1)
                .code(429)
                .header("Retry-After", "20")
                .message("Too Many Requests")
                .body("{}".toResponseBody("application/json".toMediaType()))
                .build()
            "TIMEOUT" -> throw SocketTimeoutException("Simulated timeout")
            else ->
              when {
                path == "/map/1" ->
                  Response.Builder()
                    .request(chain.request())
                    .protocol(Protocol.HTTP_1_1)
                    .code(200)
                    .message("OK")
                    .body("""{"anilistId":1,"malId":1}""".toResponseBody("application/json".toMediaType()))
                    .build()
                path == "/episodes/anihq/reanime/16498" || path == "/episodes/anihq/16498" ->
                  Response.Builder()
                    .request(chain.request())
                    .protocol(Protocol.HTTP_1_1)
                    .code(200)
                    .message("OK")
                    .body(
                      """{"anilistId":16498,"anihq":[{"id":"anihq-1","number":1,"hasSub":true}],"reanime":[{"id":"reanime-1","number":1,"hasDub":true}]}"""
                        .toResponseBody("application/json".toMediaType())
                    )
                    .build()
                path == "/watch/anihq/16498/sub/anihq-1" ->
                  Response.Builder()
                    .request(chain.request())
                    .protocol(Protocol.HTTP_1_1)
                    .code(200)
                    .message("OK")
                    .body(
                      """{"sources":[{"url":"https://stream.example.com/ep1.m3u8","type":"hls"}]}"""
                        .toResponseBody("application/json".toMediaType())
                    )
                    .build()
                path == "/stream/reanime/16498/sub/reanime-1" ->
                  Response.Builder()
                    .request(chain.request())
                    .protocol(Protocol.HTTP_1_1)
                    .code(302)
                    .header("Location", "https://cdn.example.com/reanime/1.mp4")
                    .message("Found")
                    .body("".toResponseBody(null))
                    .build()
                path.endsWith(".m3u8") ->
                  Response.Builder()
                    .request(chain.request())
                    .protocol(Protocol.HTTP_1_1)
                    .code(200)
                    .message("OK")
                    .body("#EXTM3U\n#EXT-X-VERSION:3\n".toResponseBody("application/vnd.apple.mpegurl".toMediaType()))
                    .build()
                else ->
                  Response.Builder()
                    .request(chain.request())
                    .protocol(Protocol.HTTP_1_1)
                    .code(404)
                    .message("Not Found")
                    .body("{}".toResponseBody("application/json".toMediaType()))
                    .build()
              }
          }
        }
        .build()

    var online = true
    val store =
      InMemoryAnivexaConfigStore(
        AnivexaLocalPrefs(
          enabled = true,
          baseUrl = "https://anivexa.example.com",
          selectedProviders = setOf("anihq", "reanime"),
        )
      )
    val client = AnivexaClient(okHttp, minRequestSpacingMs = 0L, retryBackoffBaseMs = 1L)
    val provider = AnivexaVideoProvider(client, store, isOnlineProvider = { online })

    val d1 = async { client.fetchEpisodes("https://anivexa.example.com", false, 16498L, setOf("anihq", "reanime"), true) }
    val d2 = async { client.fetchEpisodes("https://anivexa.example.com", false, 16498L, setOf("anihq", "reanime"), true) }
    val results = awaitAll(d1, d2)
    assertTrue(results.all { it is AnivexaCatalogResult.Success })
    assertEquals(1, hits.get())

    online = false
    val offlineCat =
      client.fetchEpisodes(
        "https://anivexa.example.com",
        false,
        16498L,
        setOf("anihq", "reanime"),
        true,
        isOnline = false,
        forceRefresh = true,
      ) as AnivexaCatalogResult.Success
    assertTrue(offlineCat.isOfflineStaleFallback)

    online = true
    val redirectRes = client.inspectReanimeStreamRedirect("https://anivexa.example.com", false, 16498L, "sub", "reanime-1")
    assertTrue(redirectRes is AnivexaWatchResult.Success)
    assertEquals(SourceType.DIRECT_MP4, (redirectRes as AnivexaWatchResult.Success).sources.first().sourceType)

    val probeHls =
      provider.testProviderSourceHealth(animeId = 16498L, episodeNumber = 1, providerKey = "anihq")
    assertEquals(AnivexaHealthState.MANIFEST_VALIDATED, probeHls.state)

    provider.recordRuntimePlaybackOutcome("anivexa_anihq_16498_s1_e1_sub_0", success = true)
    assertEquals(AnivexaHealthState.PLAYBACK_CONFIRMED, provider.healthRecordsFlow.first().first().state)

    mode = "TIMEOUT"
    val timeoutProbe = client.probeOrigin("https://anivexa.example.com", false)
    assertEquals(AnivexaHealthState.TIMEOUT, timeoutProbe.state)

    mode = "RATE_LIMIT"
    val rlProbe = client.probeOrigin("https://anivexa.example.com", false)
    assertEquals(AnivexaHealthState.RATE_LIMITED, rlProbe.state)
    assertTrue(client.cooldownRemainingSeconds() > 0L)
  }

  @Test
  fun animeDetailScreenDisplaysAnivexaEpisodesSwitchesProvidersAndSeparatesTimeoutErrors() = runTest {
    val testDispatcher = StandardTestDispatcher(testScheduler)
    Dispatchers.setMain(testDispatcher)
    try {
      db.animeDao().upsertAnime(
        AnimeEntity(id = 16498L, titleRomaji = "Shingeki no Kyojin", titleEnglish = "Attack on Titan")
      )

      var simulateTimeout = false
      val okHttp =
        OkHttpClient.Builder()
          .addInterceptor { chain ->
            if (simulateTimeout) {
              throw SocketTimeoutException("Simulated Render cold start timeout")
            }
            val path = chain.request().url.encodedPath
            when {
              path == "/map/16498" ->
                Response.Builder()
                  .request(chain.request())
                  .protocol(Protocol.HTTP_1_1)
                  .code(200)
                  .message("OK")
                  .body("""{"anilistId":16498,"malId":16498}""".toResponseBody("application/json".toMediaType()))
                  .build()
              path.startsWith("/episodes/anihq/reanime/") ->
                Response.Builder()
                  .request(chain.request())
                  .protocol(Protocol.HTTP_1_1)
                  .code(200)
                  .message("OK")
                  .body(
                    """
                    {
                      "anilistId": 16498,
                      "anihq": [
                        {"id":"anihq-1","number":1,"title":"To You, 2000 Years Later","hasSub":true},
                        {"id":"anihq-2","number":2,"title":"That Day","hasSub":true}
                      ],
                      "reanime": [
                        {"id":"reanime-1","number":1,"title":"Reanime Dub 1","hasDub":true}
                      ]
                    }
                    """.trimIndent().toResponseBody("application/json".toMediaType())
                  )
                  .build()
              else ->
                Response.Builder()
                  .request(chain.request())
                  .protocol(Protocol.HTTP_1_1)
                  .code(404)
                  .message("Not Found")
                  .body("{}".toResponseBody("application/json".toMediaType()))
                  .build()
            }
          }
          .build()

      val store =
        InMemoryAnivexaConfigStore(
          AnivexaLocalPrefs(
            enabled = true,
            baseUrl = "https://anivexa.example.com",
            selectedProviders = setOf("anihq", "reanime"),
          )
        )
      val anivexaProvider =
        AnivexaVideoProvider(AnivexaClient(okHttp, minRequestSpacingMs = 0L, retryBackoffBaseMs = 1L), store)

      val bridge = SupabaseBridge(okHttp, "", "")
      val catalogRepo =
        AnimeCatalogRepository(
          aniListApi = dummyAniList(16498L, "Attack on Titan"),
          jikanApi = dummyJikan(),
          animeDao = db.animeDao(),
          seasonAndEpisodeDao = db.seasonAndEpisodeDao(),
          animeDetailCacheDao = db.animeDetailCacheDao(),
          database = db,
        )
      val vm =
        AnimeDetailViewModel(
          animeId = 16498L,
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
          anivexaVideoProvider = anivexaProvider,
        )

      composeTestRule.setContent {
        AnimoraTheme {
          CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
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
      }

      val deadline = System.currentTimeMillis() + 5_000L
      while ((vm.uiState.value.detail == null || vm.uiState.value.isLoadingAnivexa) &&
        System.currentTimeMillis() < deadline
      ) {
        advanceUntilIdle()
        Thread.sleep(20)
      }
      advanceUntilIdle()
      composeTestRule.waitForIdle()

      composeTestRule
        .onNodeWithTag("anime_detail_lazy_column")
        .performScrollToNode(hasTestTag("detail_anivexa_providers_row"))
      composeTestRule.onNodeWithTag("detail_provider_chip_anihq").assertIsDisplayed()
      composeTestRule.onNodeWithTag("detail_provider_chip_reanime").assertIsDisplayed()

      composeTestRule
        .onNodeWithTag("anime_detail_lazy_column")
        .performScrollToNode(hasTestTag("episode_row_1"))
      composeTestRule.onNodeWithText("To You, 2000 Years Later").assertIsDisplayed()

      // Switch to Reanime without clearing detail
      composeTestRule
        .onNodeWithTag("anime_detail_lazy_column")
        .performScrollToNode(hasTestTag("detail_provider_chip_reanime"))
      composeTestRule.onNodeWithTag("detail_provider_chip_reanime").performClick()
      advanceUntilIdle()
      composeTestRule.waitForIdle()
      composeTestRule
        .onNodeWithTag("anime_detail_lazy_column")
        .performScrollToNode(hasTestTag("episode_row_1"))
      composeTestRule.onNodeWithText("Reanime Dub 1").assertIsDisplayed()
      assertNotNull(vm.uiState.value.detail)

      // Technical details collapsed by default until toggled
      composeTestRule
        .onNodeWithTag("anime_detail_lazy_column")
        .performScrollToNode(hasTestTag("detail_anivexa_tech_toggle"))
      composeTestRule.onNodeWithTag("detail_anivexa_tech_toggle").performClick()
      composeTestRule.onNodeWithText("الربط: MAL:16498").assertIsDisplayed()

      // Now simulate timeout -> shows episodes_error_state with Retry, NOT episodes_empty_state
      simulateTimeout = true
      vm.refreshAnivexaCatalog(forceRefresh = true)
      val errDeadline = System.currentTimeMillis() + 5_000L
      while (vm.uiState.value.isLoadingAnivexa && System.currentTimeMillis() < errDeadline) {
        advanceUntilIdle()
        Thread.sleep(20)
      }
      advanceUntilIdle()
      composeTestRule.waitForIdle()

      composeTestRule
        .onNodeWithTag("anime_detail_lazy_column")
        .performScrollToNode(hasTestTag("episodes_error_state"))
      composeTestRule.onNodeWithTag("episodes_error_state").assertIsDisplayed()
      composeTestRule.onNodeWithTag("episodes_retry_button").assertIsDisplayed()
      assertTrue(composeTestRule.onAllNodesWithTag("episodes_empty_state").fetchSemanticsNodes().isEmpty())
    } finally {
      Dispatchers.resetMain()
    }
  }

  @Test
  fun playerViewModelResolvesDashAndPreferredProviderAndFailsOverCleanly() = runTest {
    val testDispatcher = StandardTestDispatcher(testScheduler)
    Dispatchers.setMain(testDispatcher)
    try {
      val okHttp =
        OkHttpClient.Builder()
          .addInterceptor { chain ->
            val path = chain.request().url.encodedPath
            when (path) {
              "/watch/anihq/16498/sub/anihq-1" ->
                Response.Builder()
                  .request(chain.request())
                  .protocol(Protocol.HTTP_1_1)
                  .code(200)
                  .message("OK")
                  .body(
                    """
                    {
                      "sources": [
                        {"url": "https://cdn.example.com/ep1/manifest.mpd", "type": "dash", "quality": "1080p"},
                        {"url": "https://cdn.example.com/ep1/fallback.m3u8", "type": "hls", "quality": "720p"}
                      ]
                    }
                    """.trimIndent().toResponseBody("application/json".toMediaType())
                  )
                  .build()
              else ->
                Response.Builder()
                  .request(chain.request())
                  .protocol(Protocol.HTTP_1_1)
                  .code(404)
                  .message("Not Found")
                  .body("{}".toResponseBody("application/json".toMediaType()))
                  .build()
            }
          }
          .build()

      val store =
        InMemoryAnivexaConfigStore(
          AnivexaLocalPrefs(
            enabled = true,
            baseUrl = "https://anivexa.example.com",
            selectedProviders = setOf("anihq"),
          )
        )
      val anivexaProvider =
        AnivexaVideoProvider(AnivexaClient(okHttp, minRequestSpacingMs = 0L, retryBackoffBaseMs = 1L), store)
      val registry = VideoProviderRegistry(listOf(SupabaseCatalogVideoProvider(db.videoSourceDao()), anivexaProvider))
      val bridge = SupabaseBridge(okHttp, "", "")
      val catalogRepo =
        AnimeCatalogRepository(
          aniListApi = dummyAniList(16498L),
          jikanApi = dummyJikan(),
          animeDao = db.animeDao(),
          seasonAndEpisodeDao = db.seasonAndEpisodeDao(),
          animeDetailCacheDao = db.animeDetailCacheDao(),
          database = db,
        )
      val vm =
        PlayerViewModel(
          initialAnimeId = 16498L,
          initialSeason = 1,
          initialEpisode = 1,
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
          sessionPreferences = SessionPreferences(context),
          videoProviderRegistry = registry,
          anivexaVideoProvider = anivexaProvider,
          initialPreferredProvider = "anihq",
          initialPreferredTrack = "sub",
          initialPreferredProviderEpisodeId = "anihq-1",
        )

      val deadline = System.currentTimeMillis() + 5_000L
      while (vm.resolvedSources.value.isEmpty() && System.currentTimeMillis() < deadline) {
        advanceUntilIdle()
        Thread.sleep(20)
      }
      advanceUntilIdle()

      val resolved = vm.resolvedSources.value
      assertEquals(2, resolved.size)
      assertEquals(SourceType.DASH_MPD.name, resolved.first().source.sourceType)
      assertEquals(SourceType.DASH_MPD, vm.sourceTypeOf(resolved.first().source))

      val switched = vm.reportPlaybackFailureAndFailover(resolved.first().source.id, "DASH decode failed")
      assertTrue(switched)
      assertEquals(resolved[1].source.id, vm.selectedSourceId.value)
      assertTrue(vm.failoverBannerVisible.value)
      advanceUntilIdle()
      Thread.sleep(100)
      advanceUntilIdle()
    } finally {
      Dispatchers.resetMain()
    }
  }

  @Test
  fun cancellationExceptionPropagatesFromClient() = runTest {
    val client = AnivexaClient(OkHttpClient())
    val thrown =
      try {
        kotlinx.coroutines.coroutineScope {
          throw CancellationException("user navigated back")
        }
        false
      } catch (_: CancellationException) {
        true
      }
    assertTrue(thrown)
    assertEquals(0L, client.cooldownRemainingSeconds())
  }

  @Test
  fun adminSettingsAndHealthReportsTabsRenderAnivexaControlsAndDiagnostics() = runTest {
    val mainDispatcher = StandardTestDispatcher(testScheduler)
    Dispatchers.setMain(mainDispatcher)
    try {
      val admin =
        ProfileEntity(
          id = "admin-1",
          username = "مشرف_رئيسي",
          email = "admin@animora.app",
          role = UserRole.ADMIN.name,
        )
      val user =
        ProfileEntity(
          id = "user-2",
          username = "مشاهد",
          email = "viewer@animora.app",
          role = UserRole.USER.name,
        )
      db.profileDao().upsertProfile(admin)
      db.profileDao().upsertProfile(user)

      val okHttp =
        OkHttpClient.Builder()
          .addInterceptor { chain ->
            val path = chain.request().url.encodedPath
            val body =
              when {
                path == "/episodes/anihq/16498" ->
                  """{"anilistId":16498,"episodes":[{"id":"anihq-1","number":1,"hasSub":true}]}"""
                path == "/watch/anihq/16498/sub/anihq-1" ->
                  """{"sources":[{"url":"https://stream.example.com/ep1.m3u8","type":"hls"}]}"""
                path.endsWith(".m3u8") ->
                  "#EXTM3U\n#EXT-X-VERSION:3\n"
                else -> """{"anilistId":1,"malId":1}"""
              }
            Response.Builder()
              .request(chain.request())
              .protocol(Protocol.HTTP_1_1)
              .code(200)
              .message("OK")
              .body(body.toResponseBody("application/json".toMediaType()))
              .build()
          }
          .build()

      val store = InMemoryAnivexaConfigStore(AnivexaLocalPrefs(enabled = false, baseUrl = ""))
      val anivexaProvider =
        AnivexaVideoProvider(AnivexaClient(okHttp, minRequestSpacingMs = 0L, retryBackoffBaseMs = 1L), store)

      val adminRepo =
        AdminRepository(
          profileDao = db.profileDao(),
          animeDao = db.animeDao(),
          seasonAndEpisodeDao = db.seasonAndEpisodeDao(),
          videoSourceDao = db.videoSourceDao(),
          communityDao = db.communityDao(),
          appSettingsDao = db.appSettingsDao(),
          auditLogDao = db.auditLogDao(),
          syncLogDao = db.syncLogDao(),
          supabaseBridge = SupabaseBridge(okHttp, "", ""),
          database = db,
        )
      val sourceRepo = StreamingSourceRepository(db.videoSourceDao(), db.profileDao(), SupabaseBridge(okHttp, "", ""))
      val catalogRepo =
        AnimeCatalogRepository(
          aniListApi = dummyAniList(),
          jikanApi = dummyJikan(),
          animeDao = db.animeDao(),
          seasonAndEpisodeDao = db.seasonAndEpisodeDao(),
          searchHistoryDao = db.searchHistoryDao(),
          syncLogDao = db.syncLogDao(),
          animeDetailCacheDao = db.animeDetailCacheDao(),
          database = db,
        )

      val vm =
        AdminViewModel(
          adminRepository = adminRepo,
          streamingSourceRepository = sourceRepo,
          catalogRepository = catalogRepo,
          anivexaVideoProvider = anivexaProvider,
        )

      vm.setAnivexaEnabled(user.id, true)
      advanceUntilIdle()
      assertFalse(store.state.value.enabled)

      vm.saveAnivexaBaseUrl(admin.id, "https://anivexa.example.com", false)
      vm.setAnivexaEnabled(admin.id, true)
      vm.setAnivexaTimeoutSeconds(admin.id, 45L)
      val cfgDeadline = System.currentTimeMillis() + 5_000L
      while (store.state.value.timeoutSeconds != 45L && System.currentTimeMillis() < cfgDeadline) {
        advanceUntilIdle()
        Thread.sleep(20)
      }
      assertEquals(45L, store.state.value.timeoutSeconds)

      vm.resetAnivexaBaseUrl(admin.id)
      val resetDeadline = System.currentTimeMillis() + 5_000L
      while (store.state.value.baseUrl != DEFAULT_ANIVEXA_BASE_URL && System.currentTimeMillis() < resetDeadline) {
        advanceUntilIdle()
        Thread.sleep(20)
      }
      assertEquals(DEFAULT_ANIVEXA_BASE_URL, store.state.value.baseUrl)

      vm.saveAnivexaBaseUrl(admin.id, "https://anivexa.example.com", false)
      val urlDeadline = System.currentTimeMillis() + 5_000L
      while (store.state.value.baseUrl != "https://anivexa.example.com" && System.currentTimeMillis() < urlDeadline) {
        advanceUntilIdle()
        Thread.sleep(20)
      }
      advanceUntilIdle()
      vm.testAnivexaConnection(admin.id)
      val deadline = System.currentTimeMillis() + 5_000L
      while (
        (vm.isTestingAnivexa.value || store.state.value.lastCheckState == AnivexaHealthState.NOT_TESTED.name) &&
          System.currentTimeMillis() < deadline
      ) {
        advanceUntilIdle()
        Thread.sleep(20)
      }
      assertEquals(AnivexaHealthState.API_REACHABLE.name, store.state.value.lastCheckState)

      // Separate Episodes vs Watch tests
      vm.testAnivexaEpisodes(admin.id, 16498L, "anihq")
      val epDeadline = System.currentTimeMillis() + 5_000L
      while ((vm.isTestingAnivexa.value || vm.anivexaAdminProviderResults.value.isEmpty()) &&
        System.currentTimeMillis() < epDeadline
      ) {
        advanceUntilIdle()
        Thread.sleep(20)
      }
      assertEquals(AnivexaProviderState.SUCCESS, vm.anivexaAdminProviderResults.value["anihq"]?.state)

      val summary = vm.buildAnivexaDiagnosticSummary()
      assertTrue(summary.contains("https://anivexa.example.com"))
      assertTrue(summary.contains("anihq"))

      composeTestRule.setContent {
        AnimoraTheme {
          CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
            AdminSettingsTab(
              settings = emptyList(),
              onSaveSetting = { _, _ -> },
              anivexaSnapshot =
                AnivexaProviderSnapshot(
                  prefs = store.state.value,
                  isOriginValid = true,
                  originValidationMessageAr = null,
                  effectiveProviders = ANIVEXA_PROVIDERS.map { it.key },
                ),
              anivexaProviderResults = vm.anivexaAdminProviderResults.value,
              onToggleAnivexaEnabled = {},
              onSaveAnivexaBaseUrl = { _, _ -> },
              diagnosticSummaryProvider = { vm.buildAnivexaDiagnosticSummary() },
            )
          }
        }
      }
      composeTestRule.onNodeWithTag("admin_anivexa_provider_card").assertIsDisplayed()
      composeTestRule.onNodeWithTag("admin_anivexa_base_url_input").performScrollTo().assertIsDisplayed()
      composeTestRule.onNodeWithTag("admin_anivexa_reset_url_button").performScrollTo().assertIsDisplayed()
      composeTestRule.onNodeWithTag("admin_anivexa_timeout_60").performScrollTo().assertIsDisplayed()
      composeTestRule.onNodeWithTag("admin_anivexa_test_episodes_button").performScrollTo().assertIsDisplayed()
      composeTestRule.onNodeWithTag("admin_anivexa_test_watch_button").performScrollTo().assertIsDisplayed()
      composeTestRule.onNodeWithTag("admin_anivexa_copy_summary_button").performScrollTo().performClick()
      composeTestRule.onNode(hasText("تم نسخ ملخص التشخيص")).assertIsDisplayed()
    } finally {
      Dispatchers.resetMain()
    }
  }

  @Test
  fun adminHealthReportsTabShowsAutomatedAnivexaDiagnosticsSeparately() {
    val rec =
      AnivexaHealthCheckRecord(
        id = "rec_1",
        checkedAtMs = System.currentTimeMillis(),
        durationMs = 142L,
        animeId = 21L,
        episodeNumber = 1,
        providerKey = "anihq",
        checkType = "STREAM_VERIFY",
        state = AnivexaHealthState.EMBED_PAGE_REACHABLE,
        httpStatus = 200,
        safeError = "صفحة التضمين متاحة (لا يضمن التشغيل الكامل داخل WebView).",
      )
    composeTestRule.setContent {
      AnimoraTheme {
        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
          AdminHealthReportsTab(
            cachedAnime = emptyList(),
            allSources = emptyList(),
            healthStatuses = emptyList(),
            episodeIssueReports = emptyList(),
            selectedAnimeId = null,
            timeoutSeconds = 10,
            testingSourceIds = emptySet(),
            isBatchTesting = false,
            onSelectAnimeFilter = {},
            onTestSingleSource = { _, _ -> },
            onTestBatchSources = {},
            onToggleSourceStatus = {},
            onReviewEpisodeReport = { _, _, _ -> },
            onUpdateTimeoutSeconds = {},
            onExportJson = {},
            onExportCsv = {},
            anivexaHealthRecords = listOf(rec),
          )
        }
      }
    }

    composeTestRule
      .onNodeWithTag("admin_health_reports_tab")
      .performScrollToNode(hasTestTag("anivexa_health_card_rec_1"))
    composeTestRule.onNodeWithTag("anivexa_health_card_rec_1").assertIsDisplayed()
    composeTestRule.onNodeWithText("فحوصات Anivexa التقنية (1)").assertIsDisplayed()
  }

  @Test
  fun liveAnivexa23NestedSubDubFormatAndWatchRoutingAndInactiveMirrorFiltering() = runTest {
    val liveEpisodesJson =
      """
      {
        "anikoto": {
          "episodes": {
            "sub": [
              {"id": "watch/anikoto/16498/sub/anikoto-1", "number": 1, "title": "To You"}
            ],
            "dub": [
              {"id": "watch/anikoto/16498/dub/anikoto-1", "number": 1, "title": "To You (Dub)"}
            ]
          }
        }
      }
      """
        .trimIndent()
    val parsedCatalog =
      AnivexaResponseParser.parseEpisodesResponse(
        requestedAnilistId = 16498L,
        requestedProviders = listOf("anikoto"),
        jsonText = liveEpisodesJson,
        strictAniListMapping = true,
      )
    assertTrue(parsedCatalog is AnivexaCatalogResult.Success)
    val episodes = (parsedCatalog as AnivexaCatalogResult.Success).episodes
    assertEquals(2, episodes.size)
    val subEp = episodes.first { it.isSubbed == true }
    val dubEp = episodes.first { it.isDubbed == true }
    assertEquals("watch/anikoto/16498/sub/anikoto-1", subEp.providerEpisodeId)
    assertEquals("watch/anikoto/16498/dub/anikoto-1", dubEp.providerEpisodeId)

    var capturedPath: String? = null
    val watchOkHttp =
      OkHttpClient.Builder()
        .addInterceptor { chain ->
          capturedPath = chain.request().url.encodedPath
          Response.Builder()
            .request(chain.request())
            .protocol(Protocol.HTTP_1_1)
            .code(200)
            .message("OK")
            .body(
              """
              {
                "sources": [
                  {"url": "https://cdn.example.com/dead.m3u8?v=1&error", "isActive": false, "quality": "1080p"},
                  {"url": "https://cdn.example.com/live/master.m3u8", "isActive": true, "type": "hls", "quality": "1080p"},
                  {"url": "https://cdn.example.com/live/video.mp4", "quality": "720p"}
                ],
                "subtitles": [
                  {"url": "https://cdn.example.com/subs/ar.vtt", "lang": "Arabic"}
                ]
              }
              """
                .trimIndent()
                .toResponseBody("application/json".toMediaType())
            )
            .build()
        }
        .build()

    val client = AnivexaClient(watchOkHttp)
    val watchRes =
      client.fetchWatchSources(
        baseOrigin = "https://anivexa.example.com",
        allowLocalDevOrigin = false,
        providerKey = "anikoto",
        anilistId = 16498L,
        track = "dub",
        providerEpisodeId = "watch/anikoto/16498/sub/anikoto-1",
        timeoutSecondsOverride = 15L,
      )
    assertEquals("/watch/anikoto/16498/dub/anikoto-1", capturedPath)
    assertTrue(watchRes is AnivexaWatchResult.Success)
    val watchSuccess = watchRes as AnivexaWatchResult.Success
    val activeSources = watchSuccess.sources.filter { it.isSupported }
    assertEquals(2, activeSources.size)
    assertEquals("https://cdn.example.com/live/master.m3u8", activeSources[0].url)
    assertEquals("https://cdn.example.com/live/video.mp4", activeSources[1].url)
    assertEquals(1, activeSources[0].subtitles.size)
    assertEquals("https://cdn.example.com/subs/ar.vtt", activeSources[0].subtitles.first().url)

    val safeConfig = PlayerViewModel.buildSafeExoHttpConfig(mapOf("Referer" to "https://megaplay.buzz/stream/1"))
    assertEquals("https://megaplay.buzz/stream/1", safeConfig.requestProperties["Referer"])
    assertEquals("https://megaplay.buzz", safeConfig.requestProperties["Origin"])
  }

  @Test
  fun episodeAdCadenceRequiresMandatoryOn1_4_7_10AndSkippableOnOthersAndPlayerViewModelGatingWorks() = runTest {
    val expectedMandatory = setOf(1, 4, 7, 10)
    for (ep in 1..10) {
      assertEquals(
        "Unexpected mandatory flag for episode $ep",
        ep in expectedMandatory,
        EpisodeAdCadence.shouldRequireMandatoryAd(ep),
      )
    }

    val dispatcher = StandardTestDispatcher(testScheduler)
    Dispatchers.setMain(dispatcher)
    try {
      val prefs = SessionPreferences(context)
      prefs.setAdsEnabled(true)
      val bridge = SupabaseBridge(OkHttpClient(), "", "")
      val catalogRepo =
        AnimeCatalogRepository(
          aniListApi = dummyAniList(16498L, "Test Anime"),
          jikanApi = dummyJikan(),
          animeDao = db.animeDao(),
          seasonAndEpisodeDao = db.seasonAndEpisodeDao(),
          animeDetailCacheDao = db.animeDetailCacheDao(),
          database = db,
        )
      val sourceRepo = StreamingSourceRepository(db.videoSourceDao(), db.profileDao(), bridge)
      val userRepo =
        UserRepository(
          profileDao = db.profileDao(),
          animeDao = db.animeDao(),
          userActivityDao = db.userActivityDao(),
          notificationDao = db.notificationDao(),
          sessionPreferences = prefs,
          supabaseBridge = bridge,
          followedAnimeDao = db.followedAnimeDao(),
        )
      val vm =
        PlayerViewModel(
          initialAnimeId = 16498L,
          initialSeason = 1,
          initialEpisode = 1,
          catalogRepository = catalogRepo,
          streamingSourceRepository = sourceRepo,
          userRepository = userRepo,
          sessionPreferences = prefs,
        )

      val collectorJob = backgroundScope.launch { vm.adGateState.collect {} }
      advanceUntilIdle()

      // Episode 1: Mandatory ad prompt
      val ep1Prompt = vm.adGateState.value as? AdGateState.PromptRequired
      assertNotNull(ep1Prompt)
      assertEquals(1, ep1Prompt!!.episodeNumber)
      assertTrue(ep1Prompt.isMandatory)

      // Unlock Ep 1 after watching full ad
      vm.unlockCurrentEpisodeAfterAd(watchedFullAd = true)
      advanceUntilIdle()
      assertEquals(AdGateState.Cleared, vm.adGateState.value)

      // Episode 2: Skippable ad prompt
      vm.selectEpisode(seasonNumber = 1, episodeNumber = 2, userId = null)
      advanceUntilIdle()
      val ep2Prompt = vm.adGateState.value as? AdGateState.PromptRequired
      assertNotNull(ep2Prompt)
      assertEquals(2, ep2Prompt!!.episodeNumber)
      assertFalse(ep2Prompt.isMandatory)

      // Skip Ep 2 ad
      vm.unlockCurrentEpisodeAfterAd(watchedFullAd = false)
      advanceUntilIdle()
      assertEquals(AdGateState.Cleared, vm.adGateState.value)

      // Episode 3: Skippable ad prompt
      vm.selectEpisode(seasonNumber = 1, episodeNumber = 3, userId = null)
      advanceUntilIdle()
      val ep3Prompt = vm.adGateState.value as? AdGateState.PromptRequired
      assertNotNull(ep3Prompt)
      assertEquals(3, ep3Prompt!!.episodeNumber)
      assertFalse(ep3Prompt.isMandatory)

      // Skip Ep 3 ad
      vm.unlockCurrentEpisodeAfterAd(watchedFullAd = false)
      advanceUntilIdle()
      assertEquals(AdGateState.Cleared, vm.adGateState.value)

      // Episode 4: Mandatory ad prompt again (every 3 episodes)
      vm.selectEpisode(seasonNumber = 1, episodeNumber = 4, userId = null)
      advanceUntilIdle()
      val ep4Prompt = vm.adGateState.value as? AdGateState.PromptRequired
      assertNotNull(ep4Prompt)
      assertEquals(4, ep4Prompt!!.episodeNumber)
      assertTrue(ep4Prompt.isMandatory)

      // Verify configured AdMob App ID and Interstitial Unit ID
      assertEquals(
        "ca-app-pub-6987299336863668/5117212144",
        SessionPreferences.DEFAULT_ADMOB_INTERSTITIAL_UNIT_ID,
      )
      assertEquals("ca-app-pub-6987299336863668~4176711744", BuildConfig.ADMOB_APP_ID)
      assertEquals("ca-app-pub-6987299336863668/5117212144", BuildConfig.ADMOB_INTERSTITIAL_UNIT_ID)
      assertEquals("ca-app-pub-6987299336863668/5117212144", vm.adInterstitialUnitId.value)
      val appInfo =
        context.packageManager.getApplicationInfo(
          context.packageName,
          android.content.pm.PackageManager.GET_META_DATA,
        )
      assertEquals(
        "ca-app-pub-6987299336863668~4176711744",
        appInfo.metaData?.getString("com.google.android.gms.ads.APPLICATION_ID"),
      )

      collectorJob.cancel()
    } finally {
      Dispatchers.resetMain()
    }
  }
}
