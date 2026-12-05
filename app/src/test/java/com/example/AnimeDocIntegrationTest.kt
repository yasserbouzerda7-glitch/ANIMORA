package com.example

import android.content.Context
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.unit.LayoutDirection
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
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
import com.example.core.player.ResolvedVideoSource
import com.example.core.player.VideoProvider
import com.example.core.player.VideoProviderRegistry
import com.example.core.provider.animedoc.ANIMEDOC_DAILY_FREE_QUOTA
import com.example.core.provider.animedoc.AnimeDocBrowseRequest
import com.example.core.provider.animedoc.AnimeDocCallResult
import com.example.core.provider.animedoc.AnimeDocClient
import com.example.core.provider.animedoc.AnimeDocConfigStore
import com.example.core.provider.animedoc.AnimeDocDetailRequest
import com.example.core.provider.animedoc.AnimeDocDiagnosticsSnapshot
import com.example.core.provider.animedoc.AnimeDocEndpoint
import com.example.core.provider.animedoc.AnimeDocLocalPrefs
import com.example.core.provider.animedoc.AnimeDocMapping
import com.example.core.provider.animedoc.AnimeDocMappingStore
import com.example.core.provider.animedoc.AnimeDocMediaSourcesRequest
import com.example.core.provider.animedoc.AnimeDocProviderSnapshot
import com.example.core.provider.animedoc.AnimeDocRequestStatus
import com.example.core.provider.animedoc.AnimeDocResponseParser
import com.example.core.provider.animedoc.AnimeDocSearchRequest
import com.example.core.provider.animedoc.AnimeDocSectionRequest
import com.example.core.provider.animedoc.AnimeDocStreamFileRequest
import com.example.core.provider.animedoc.AnimeDocSuccessLevel
import com.example.core.provider.animedoc.AnimeDocSuggestRequest
import com.example.core.provider.animedoc.AnimeDocTrendingRequest
import com.example.core.provider.animedoc.AnimeDocVideoProvider
import com.example.data.local.AnimoraDatabase
import com.example.data.local.AnimeEntity
import com.example.data.local.SessionPreferences
import com.example.data.local.SourceStatus
import com.example.data.local.SourceType
import com.example.data.local.VideoSourceEntity
import com.example.data.repository.AnimeCatalogRepository
import com.example.data.repository.CommunityRepository
import com.example.data.repository.StreamingSourceRepository
import com.example.data.repository.UserRepository
import com.example.core.provider.animedoc.AnimeDocCandidateDiag
import com.example.core.provider.animedoc.AnimeDocExclusionReason
import com.example.data.local.HealthFailureCategory
import com.example.ui.screens.admin.AdminSettingsTab
import com.example.ui.screens.detail.AnimeDetailScreen
import com.example.ui.screens.detail.AnimeDetailViewModel
import com.example.ui.screens.player.PlayerScreen
import com.example.ui.screens.player.PlayerViewModel
import com.example.ui.theme.AnimoraTheme
import java.io.File
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicLong
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Request
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import okio.Buffer
import org.json.JSONObject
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
class AnimeDocIntegrationTest {

  @get:Rule val composeTestRule = createComposeRule()

  private lateinit var context: Context
  private lateinit var db: AnimoraDatabase
  private lateinit var tempMappingFile: File

  private class InMemoryAnimeDocConfigStore(initial: AnimeDocLocalPrefs = AnimeDocLocalPrefs()) :
    AnimeDocConfigStore {
    val state = MutableStateFlow(initial)
    override val animeDocConfig: Flow<AnimeDocLocalPrefs> = state

    override suspend fun setAnimeDocEnabled(enabled: Boolean) {
      state.value = state.value.copy(enabled = enabled)
    }

    override suspend fun setAnimeDocBackendUrl(url: String) {
      state.value = state.value.copy(backendUrl = url.trim().trimEnd('/'))
    }

    override suspend fun setAnimeDocAllowLocalDevOrigin(allow: Boolean) {
      state.value = state.value.copy(allowLocalDevOrigin = allow)
    }

    override suspend fun setAnimeDocMediaCacheTtlMinutes(minutes: Long) {
      state.value = state.value.copy(mediaSourcesCacheTtlMinutes = minutes)
    }

    override suspend fun recordAnimeDocQuotaUsage(dayUtc: String, usedCount: Int, exhaustedUntilMs: Long) {
      state.value =
        state.value.copy(
          quotaWindowDayUtc = dayUtc,
          requestsUsedToday = usedCount,
          quotaExhaustedUntilMs = exhaustedUntilMs,
        )
    }

    override suspend fun recordAnimeDocCheckResult(
      checkedAtMs: Long,
      status: String,
      diagnosticMessageAr: String,
      httpStatus: Int?,
      latencyMs: Long,
    ) {
      state.value =
        state.value.copy(
          lastCheckAtMs = checkedAtMs,
          lastCheckStatus = status,
          lastCheckMessage = diagnosticMessageAr,
          lastCheckHttpStatus = httpStatus,
          lastCheckLatencyMs = latencyMs,
        )
    }
  }

  private fun jsonResponse(request: Request, code: Int, body: String): Response =
    Response.Builder()
      .request(request)
      .protocol(Protocol.HTTP_1_1)
      .code(code)
      .message(if (code in 200..299) "OK" else "Error")
      .body(body.toResponseBody("application/json".toMediaType()))
      .build()

  private fun readRequestBody(request: Request): String {
    val body = request.body ?: return ""
    val buffer = Buffer()
    body.writeTo(buffer)
    return buffer.readUtf8()
  }

  private fun proxyEnvelope(endpoint: String, dataJson: String, ok: Boolean = true, keyConfigured: Boolean = true): String =
    """
      {
        "ok": $ok,
        "backendReachable": true,
        "keyConfigured": $keyConfigured,
        "httpStatus": ${if (ok) 200 else 503},
        "latencyMs": 12,
        "endpoint": "$endpoint",
        "quotaLimit": 20,
        "quotaRemaining": 19,
        "data": $dataJson
      }
    """.trimIndent()

  private val fakeAniListApi =
    object : AniListApi {
      override suspend fun queryPage(request: GraphQlRequest): AniListPageResponse =
        AniListPageResponse()

      override suspend fun queryDetail(request: GraphQlRequest): AniListDetailResponse =
        AniListDetailResponse(
          AniListDetailData(
            AniListMedia(
              id = 16498L,
              title = AniListTitle(romaji = "Shingeki no Kyojin", english = "Attack on Titan", native = "進撃の巨人"),
              seasonYear = 2013,
              episodes = 25,
            )
          )
        )
    }

  private val fakeJikanApi =
    object : JikanApi {
      override suspend fun getAnimeEpisodes(malId: Long, page: Int) = JikanEpisodesResponse(emptyList())

      override suspend fun getEpisodeThumbnails(malId: Long, page: Int) = JikanEpisodeVideosResponse(emptyList())
    }

  @Before
  fun setUp() {
    context = ApplicationProvider.getApplicationContext()
    db = Room.inMemoryDatabaseBuilder(context, AnimoraDatabase::class.java).allowMainThreadQueries().build()
    tempMappingFile = File(context.filesDir, "test_animedoc_mappings_${System.nanoTime()}.json")
  }

  @After
  fun tearDown() {
    db.close()
    tempMappingFile.delete()
  }

  @Test
  fun client_neverCallsUpstreamDirectly_andNeverSendsApiKeyHeader() = runTest {
    val requestedUrls = mutableListOf<String>()
    val sawApiKeyHeader = mutableListOf<Boolean>()
    val clientHttp =
      OkHttpClient.Builder()
        .addInterceptor { chain ->
          val req = chain.request()
          requestedUrls += req.url.toString()
          sawApiKeyHeader += (req.header("X-API-Key") != null || req.header("x-api-key") != null)
          val bodyText = readRequestBody(req)
          val ep = runCatching { JSONObject(bodyText).optString("action") }.getOrDefault("")
          assertEquals("status", ep)
          jsonResponse(
            req,
            503,
            """{"ok":false,"backendReachable":true,"keyConfigured":false,"httpStatus":503,"latencyMs":5,"endpoint":"status","error":"Missing ANIMEDOC_API_KEY secret"}""",
          )
        }
        .build()

    val client = AnimeDocClient(okHttpClient = clientHttp, supabaseAnonKey = "anon_public_only")
    val proxyUrl = "https://example-project.supabase.co/functions/v1/animedoc-proxy"
    val res = client.checkBackendStatus(proxyUrl, allowLocalDevOrigin = false)

    assertTrue(res is AnimeDocCallResult.Failure)
    assertEquals(1, requestedUrls.size)
    assertEquals(proxyUrl, requestedUrls.first())
    assertFalse(requestedUrls.first().contains("api.animedoc.cloud"))
    assertFalse(sawApiKeyHeader.any { it })
    assertEquals(true, client.diagnosticsFlow.value.backendReachable)
    assertEquals(false, client.diagnosticsFlow.value.backendKeyConfigured)
  }

  @Test
  fun allNineDocumentedEndpoints_areRoutedThroughProxy_andParsedDefensively() = runTest {
    val observedEndpoints = mutableListOf<String>()
    val proxyUrl = "https://example-project.supabase.co/functions/v1/animedoc-proxy"
    val clientHttp =
      OkHttpClient.Builder()
        .addInterceptor { chain ->
          val req = chain.request()
          if (req.url.toString() == proxyUrl) {
            val payload = JSONObject(readRequestBody(req))
            val ep = payload.getString("action")
            observedEndpoints += ep
            val body =
              when (ep) {
                "home" ->
                  proxyEnvelope(
                    ep,
                    """{"data":{"operatingList":[{"title":"Trending","subjects":[{"subjectId":"777","detailPath":"aot-s1","title":"Attack on Titan","releaseDate":"2013"}]}]}}""",
                  )
                "section", "trending", "browse", "search" ->
                  proxyEnvelope(
                    ep,
                    """{"data":{"items":[{"subjectId":"777","detailPath":"aot-s1","title":"Attack on Titan","year":2013,"subjectType":2}],"pager":{"hasMore":false}}}""",
                  )
                "suggest" ->
                  proxyEnvelope(
                    ep,
                    """{"data":{"items":[{"keyword":"Attack on Titan","subjectId":"777","detailPath":"aot-s1","title":"Attack on Titan"}]}}""",
                  )
                "detail" ->
                  proxyEnvelope(
                    ep,
                    """{"data":{"subject":{"subjectId":"777","detailPath":"aot-s1","title":"Attack on Titan"},"resource":{"seasons":[{"se":1,"maxEp":2}]}}}""",
                  )
                "media-sources" ->
                  proxyEnvelope(
                    ep,
                    """{"data":{"downloads":[{"url":"https://cdn.example.net/aot/ep1.m3u8","resolution":1080,"format":"hls"}],"captions":[{"url":"https://cdn.example.net/aot/ep1_ar.vtt","lan":"ar","lanName":"Arabic"}]}}""",
                  )
                "stream-file" ->
                  proxyEnvelope(
                    ep,
                    """{"available":true,"statusCode":200,"contentType":"video/mp4"}""",
                  )
                else -> proxyEnvelope(ep, "{}")
              }
            jsonResponse(req, 200, body)
          } else {
            Response.Builder()
              .request(req)
              .protocol(Protocol.HTTP_1_1)
              .code(200)
              .message("OK")
              .body("".toResponseBody("application/vnd.apple.mpegurl".toMediaType()))
              .build()
          }
        }
        .build()

    val client = AnimeDocClient(okHttpClient = clientHttp)

    assertTrue(client.fetchHome(proxyUrl, false) is AnimeDocCallResult.Success)
    assertTrue(client.fetchSection(proxyUrl, false, AnimeDocSectionRequest(section = "popular")) is AnimeDocCallResult.Success)
    assertTrue(client.fetchTrending(proxyUrl, false, AnimeDocTrendingRequest(1, 10)) is AnimeDocCallResult.Success)
    assertTrue(client.fetchBrowse(proxyUrl, false, AnimeDocBrowseRequest(genre = "Action")) is AnimeDocCallResult.Success)
    assertTrue(client.suggest(proxyUrl, false, AnimeDocSuggestRequest("Attack"), debounceMs = 0L) is AnimeDocCallResult.Success)
    assertTrue(client.search(proxyUrl, false, AnimeDocSearchRequest("Attack")) is AnimeDocCallResult.Success)
    val detailRes = client.fetchDetail(proxyUrl, false, AnimeDocDetailRequest("aot-s1"))
    assertTrue(detailRes is AnimeDocCallResult.Success)
    assertEquals(2, (detailRes as AnimeDocCallResult.Success).data.episodes.size)

    val mediaRes =
      client.fetchMediaSources(
        backendUrl = proxyUrl,
        allowLocalDevOrigin = false,
        request = AnimeDocMediaSourcesRequest(detailPath = "aot-s1", subjectId = "777", season = 1, episode = 1),
        verifyReachability = true,
      )
    assertTrue(mediaRes is AnimeDocCallResult.Success)
    val mediaData = (mediaRes as AnimeDocCallResult.Success).data
    assertEquals(1, mediaData.playableDirectCandidates.size)
    assertEquals(1, mediaData.subtitles.size)
    assertEquals("ar", mediaData.subtitles.first().language)
    assertEquals(true, mediaData.playableDirectCandidates.first().isReachable)

    val streamCheck = client.checkStreamFileEndpoint(proxyUrl, false, AnimeDocStreamFileRequest("https://cdn.example.net/aot/ep1.mp4"))
    assertTrue(streamCheck is AnimeDocCallResult.Success)
    assertTrue((streamCheck as AnimeDocCallResult.Success).data.available)

    assertEquals(
      listOf("home", "section", "trending", "browse", "suggest", "search", "detail", "media-sources", "stream-file"),
      observedEndpoints,
    )
    assertEquals(AnimeDocSuccessLevel.CANDIDATE_URL_REACHABLE, client.diagnosticsFlow.value.highestSuccessLevel)
    assertFalse(client.diagnosticsFlow.value.devicePlaybackTested)
  }

  @Test
  fun parser_rejectsVipProxyExpiredAndHtmlUrls_andAttachesSubtitlesOnlyWhenReturned() {
    val vipJson = JSONObject("""{"isVip":true,"downloads":[{"url":"https://cdn.example.net/vip.mp4","isVip":true}]}""")
    val vipParsed = AnimeDocResponseParser.parseMediaSourcesPayload(vipJson, "aot", "777", 1, 1, allowLocalDevOrigin = false)!!
    assertTrue(vipParsed.isVipLocked)
    assertTrue(vipParsed.playableDirectCandidates.isEmpty())

    val proxyOnlyJson = JSONObject("""{"streams":[{"url":"https://api.animedoc.cloud/api/v2/anime/stream-file/?url=abc","requiresProxy":true}]}""")
    val proxyParsed = AnimeDocResponseParser.parseMediaSourcesPayload(proxyOnlyJson, "aot", "777", 1, 1, allowLocalDevOrigin = false)!!
    assertTrue(proxyParsed.requiresPaidProxy)
    assertTrue(proxyParsed.playableDirectCandidates.isEmpty())

    val mixedJson =
      JSONObject(
        """{
          "streams":[
            {"url":"https://cdn.example.net/expired.mp4","expiresAt":1000},
            {"url":"https://cdn.example.net/watch/embed.html","format":"html"},
            {"url":"https://cdn.example.net/video_720.mp4","quality":"720p","headers":{"Referer":"https://cdn.example.net","X-API-Key":"leak","Authorization":"Bearer bad"}}
          ]
        }"""
      )
    val mixedParsed =
      AnimeDocResponseParser.parseMediaSourcesPayload(
        dataAny = mixedJson,
        detailPath = "aot",
        subjectId = "777",
        season = 1,
        episode = 1,
        allowLocalDevOrigin = false,
        nowMs = 1_700_000_000_000L,
      )!!
    assertEquals(1, mixedParsed.playableDirectCandidates.size)
    val validCand = mixedParsed.playableDirectCandidates.first()
    assertEquals(SourceType.DIRECT_MP4, validCand.sourceType)
    assertTrue(validCand.headers.containsKey("Referer"))
    assertFalse(validCand.headers.keys.any { it.equals("X-API-Key", ignoreCase = true) })
    assertFalse(validCand.headers.keys.any { it.equals("Authorization", ignoreCase = true) })
    assertTrue(mixedParsed.subtitles.isEmpty())
  }

  @Test
  fun mappingStore_persistsAndNeverUsesAniListIdVerbatimAsDetailPath() {
    val store = AnimeDocMappingStore(tempMappingFile)
    assertFalse(
      store.saveMapping(
        AnimeDocMapping(
          anilistId = 16498L,
          animeTitle = "Attack on Titan",
          subjectId = "777",
          detailPath = "16498",
          matchedTitle = "Attack on Titan",
          confidenceScore = 100,
          mappedAtMs = 1000L,
        )
      )
    )
    assertNull(store.getMapping(16498L))

    assertTrue(
      store.saveMapping(
        AnimeDocMapping(
          anilistId = 16498L,
          animeTitle = "Attack on Titan",
          subjectId = "777",
          detailPath = "attack-on-titan-abc",
          matchedTitle = "Attack on Titan",
          confidenceScore = 100,
          mappedAtMs = 2000L,
        )
      )
    )

    val reloaded = AnimeDocMappingStore(tempMappingFile)
    val loaded = reloaded.getMapping(16498L)
    assertNotNull(loaded)
    assertEquals("777", loaded?.subjectId)
    assertEquals("attack-on-titan-abc", loaded?.detailPath)
  }

  @Test
  fun client_respectsCachingDedupErrorNonCaching_andDailyFreeQuotaLimit() = runTest {
    val calls = AtomicInteger(0)
    val fakeNow = AtomicLong(1_700_000_000_000L)
    val returnError = AtomicInteger(0)
    val proxyUrl = "https://example-project.supabase.co/functions/v1/animedoc-proxy"

    val httpClient =
      OkHttpClient.Builder()
        .addInterceptor { chain ->
          val req = chain.request()
          val payload = JSONObject(readRequestBody(req))
          val ep = payload.getString("action")
          val n = calls.incrementAndGet()
          if (returnError.get() == 1) {
            jsonResponse(req, 502, """{"ok":false,"backendReachable":true,"keyConfigured":true,"httpStatus":502,"endpoint":"$ep","error":"Upstream 502"}""")
          } else {
            jsonResponse(
              req,
              200,
              proxyEnvelope(ep, """{"data":{"streams":[{"url":"https://cdn.example.net/ep_$n.mp4"}]}}"""),
            )
          }
        }
        .build()

    val client = AnimeDocClient(okHttpClient = httpClient, clockMs = { fakeNow.get() })
    val req = AnimeDocMediaSourcesRequest("aot-s1", "777", 1, 1)

    // In-flight deduplication: 3 concurrent calls trigger only 1 HTTP request
    val concurrent = (1..3).map {
      async { client.fetchMediaSources(proxyUrl, false, req, mediaCacheTtlMinutes = 5L) }
    }.awaitAll()
    assertTrue(concurrent.all { it is AnimeDocCallResult.Success })
    assertEquals(1, calls.get())

    // Within 5 min TTL -> cached (still 1 HTTP call)
    fakeNow.addAndGet(2 * 60_000L)
    assertTrue(client.fetchMediaSources(proxyUrl, false, req, mediaCacheTtlMinutes = 5L) is AnimeDocCallResult.Success)
    assertEquals(1, calls.get())

    // After 5 min TTL -> refreshes; if error happens, error is NOT cached
    fakeNow.addAndGet(4 * 60_000L)
    returnError.set(1)
    assertTrue(client.fetchMediaSources(proxyUrl, false, req, mediaCacheTtlMinutes = 5L) is AnimeDocCallResult.Failure)
    assertEquals(2, calls.get())

    returnError.set(0)
    assertTrue(client.fetchMediaSources(proxyUrl, false, req, mediaCacheTtlMinutes = 5L) is AnimeDocCallResult.Success)
    assertEquals(3, calls.get())

    // Exhaust remaining quota up to 20
    for (epNum in 2..ANIMEDOC_DAILY_FREE_QUOTA) {
      val r =
        client.fetchMediaSources(
          proxyUrl,
          false,
          AnimeDocMediaSourcesRequest("aot-s1", "777", 1, epNum),
        )
      if (epNum <= 18) { // 3 requests already used above -> 3 + 17 = 20
        assertTrue("Expected success on quota step $epNum", r is AnimeDocCallResult.Success)
      } else {
        assertTrue(r is AnimeDocCallResult.Failure)
        assertEquals(AnimeDocRequestStatus.QUOTA_EXHAUSTED, (r as AnimeDocCallResult.Failure).status)
      }
    }
    assertEquals(ANIMEDOC_DAILY_FREE_QUOTA, client.diagnosticsFlow.value.requestsUsedToday)
    assertTrue(client.diagnosticsFlow.value.quotaExhausted)
  }

  @Test
  fun registry_prefersAnimeDocWhenRequested_andFallsBackToAnivexaOnErrorOrVip() = runTest {
    val callsToProxy = AtomicInteger(0)
    val mode = AtomicInteger(0) // 0 = healthy AnimeDoc, 1 = VIP locked
    val proxyUrl = "https://example-project.supabase.co/functions/v1/animedoc-proxy"

    val http =
      OkHttpClient.Builder()
        .addInterceptor { chain ->
          callsToProxy.incrementAndGet()
          val req = chain.request()
          val ep = JSONObject(readRequestBody(req)).getString("action")
          val body =
            if (mode.get() == 0) {
              proxyEnvelope(
                ep,
                """{"data":{"streams":[{"url":"https://cdn.example.net/direct.m3u8","format":"hls"}],"captions":[{"url":"https://cdn.example.net/ar.vtt","lan":"ar","lanName":"العربية"}]}}""",
              )
            } else {
              proxyEnvelope(ep, """{"isVip":true,"downloads":[]}""")
            }
          jsonResponse(req, 200, body)
        }
        .build()

    val mappingStore = AnimeDocMappingStore(tempMappingFile)
    mappingStore.saveMapping(
      AnimeDocMapping(16498L, "Attack on Titan", "777", "aot-s1", "Attack on Titan", 100, 1000L)
    )
    val docProvider =
      AnimeDocVideoProvider(
        client = AnimeDocClient(http),
        mappingStore = mappingStore,
        animeDao = db.animeDao(),
        configStore = InMemoryAnimeDocConfigStore(AnimeDocLocalPrefs(enabled = true, backendUrl = proxyUrl)),
        isOnlineProvider = { true },
      )

    val fallbackProvider =
      object : VideoProvider {
        override val providerId: String = "anivexa_hianime"
        override val displayName: String = "Anivexa HiAnime"
        override val supportedFormats: Set<SourceType> = setOf(SourceType.HLS_M3U8)

        override suspend fun resolveSources(animeId: Long, seasonNumber: Int, episodeNumber: Int): List<ResolvedVideoSource> =
          listOf(
            ResolvedVideoSource(
              source =
                VideoSourceEntity(
                  id = "anivexa_hianime_16498_e1_sub",
                  animeId = animeId,
                  seasonNumber = seasonNumber,
                  episodeNumber = episodeNumber,
                  sourceName = "Anivexa HiAnime",
                  sourceType = SourceType.HLS_M3U8.name,
                  url = "https://backup.example.net/e1.m3u8",
                  status = SourceStatus.ACTIVE.name,
                  providerId = "anivexa_hianime",
                ),
              playbackUri = "https://backup.example.net/e1.m3u8",
              isLocalOffline = false,
              providerId = "anivexa_hianime",
              providerDisplayName = "Anivexa HiAnime",
            )
          )
      }

    val registry = VideoProviderRegistry(listOf(docProvider, fallbackProvider))

    // 1. Explicit non-AnimeDoc provider skips AnimeDoc network lookup (0 quota spent)
    val skippedDoc =
      registry.resolveRankedSources(
        16498L,
        1,
        1,
        PlaybackPreferenceContext(preferredProviderKey = "hianime"),
      )
    assertEquals(0, callsToProxy.get())
    assertEquals("anivexa_hianime", skippedDoc.first().providerId)

    // 2. Explicit AnimeDoc returns AnimeDoc first + preserves fallback + carries subtitles
    val docFirst =
      registry.resolveRankedSources(
        16498L,
        1,
        1,
        PlaybackPreferenceContext(preferredProviderKey = AnimeDocVideoProvider.PROVIDER_ID),
      )
    assertEquals(1, callsToProxy.get())
    assertEquals(AnimeDocVideoProvider.PROVIDER_ID, docFirst.first().providerId)
    assertEquals(1, docFirst.first().externalSubtitles.size)
    assertEquals(2, docFirst.size)

    // 3. Runtime playback reporting updates level 5 ONLY when called
    docProvider.recordRuntimePlaybackOutcome(docFirst.first().source.id, success = true)
    assertTrue(docProvider.diagnosticsFlow.value.devicePlaybackTested)
    assertTrue(docProvider.diagnosticsFlow.value.devicePlaybackSucceeded)
    assertEquals(AnimeDocSuccessLevel.ACTUAL_PLAYBACK_SUCCEEDED, docProvider.diagnosticsFlow.value.highestSuccessLevel)

    // 4. VIP-locked episode falls back cleanly to Anivexa
    mode.set(1)
    val vipFallback =
      registry.resolveRankedSources(
        16498L,
        1,
        2,
        PlaybackPreferenceContext(preferredProviderKey = AnimeDocVideoProvider.PROVIDER_ID),
      )
    assertEquals(1, vipFallback.size)
    assertEquals("anivexa_hianime", vipFallback.first().providerId)
  }

  @Test
  fun adminDiagnosticsCard_rendersFiveSuccessLevels_andZeroApiKey() {
    val snapshot =
      AnimeDocProviderSnapshot(
        prefs = AnimeDocLocalPrefs(enabled = true, backendUrl = "https://proj.supabase.co/functions/v1/animedoc-proxy"),
        isBackendUrlValid = true,
        backendValidationMessageAr = null,
        effectiveBackendUrl = "https://proj.supabase.co/functions/v1/animedoc-proxy",
        diagnostics =
          AnimeDocDiagnosticsSnapshot(
            backendReachable = true,
            backendKeyConfigured = true,
            apiResponseStatus = AnimeDocRequestStatus.SUCCESS,
            searchStatus = AnimeDocRequestStatus.SUCCESS,
            detailStatus = AnimeDocRequestStatus.SUCCESS,
            mediaSourcesStatus = AnimeDocRequestStatus.SUCCESS,
            lastHttpStatus = 200,
            lastLatencyMs = 44L,
            returnedSourcesCount = 2,
            nonEmptyCandidateUrlsCount = 2,
            reachableUrlsCount = 1,
            subtitlesReturned = true,
            devicePlaybackTested = false,
            devicePlaybackSucceeded = false,
            highestSuccessLevel = AnimeDocSuccessLevel.CANDIDATE_URL_REACHABLE,
            requestsUsedToday = 3,
            dailyQuotaLimit = ANIMEDOC_DAILY_FREE_QUOTA,
            quotaExhausted = false,
          ),
        mappingsCount = 1,
      )

    composeTestRule.setContent {
      AnimoraTheme {
        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
          AdminSettingsTab(
            settings = emptyList(),
            onSaveSetting = { _, _ -> },
            animeDocSnapshot = snapshot,
          )
        }
      }
    }
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("admin_animedoc_provider_card").assertIsDisplayed()
    composeTestRule.onNodeWithTag("admin_animedoc_success_levels").performScrollTo().assertIsDisplayed()
    composeTestRule.onNodeWithTag("admin_animedoc_metrics_box").performScrollTo().assertIsDisplayed()
    composeTestRule.onNodeWithTag("admin_animedoc_device_playback_status").performScrollTo().assertIsDisplayed()
  }

  @Test
  fun detailScreen_doesZeroAnimeDocRequestsOnInit_andFetchesOnlyWhenUserSelectsAnimeDocChip() = runTest {
    val testDispatcher = StandardTestDispatcher(testScheduler)
    Dispatchers.setMain(testDispatcher)
    try {
      db.animeDao().upsertAnime(
        AnimeEntity(
          id = 16498L,
          titleRomaji = "Shingeki no Kyojin",
          titleEnglish = "Attack on Titan",
          titleNative = "進撃の巨人",
          seasonYear = 2013,
          episodesCount = 25,
        )
      )
      val proxyUrl = "https://proj.supabase.co/functions/v1/animedoc-proxy"
      val httpCalls = AtomicInteger(0)
      val http =
        OkHttpClient.Builder()
          .addInterceptor { chain ->
            httpCalls.incrementAndGet()
            val req = chain.request()
            val ep = JSONObject(readRequestBody(req)).getString("action")
            val body =
              when (ep) {
                "search" ->
                  proxyEnvelope(
                    ep,
                    """{"data":{"items":[{"subjectId":"777","detailPath":"aot-s1","title":"Attack on Titan","year":2013}]}}""",
                  )
                "detail" ->
                  proxyEnvelope(
                    ep,
                    """{"data":{"subject":{"subjectId":"777","detailPath":"aot-s1","title":"Attack on Titan"},"resource":{"seasons":[{"se":1,"maxEp":3}]}}}""",
                  )
                else -> proxyEnvelope(ep, "{}")
              }
            jsonResponse(req, 200, body)
          }
          .build()

      val docProvider =
        AnimeDocVideoProvider(
          client = AnimeDocClient(http),
          mappingStore = AnimeDocMappingStore(tempMappingFile),
          animeDao = db.animeDao(),
          configStore = InMemoryAnimeDocConfigStore(AnimeDocLocalPrefs(enabled = true, backendUrl = proxyUrl)),
          isOnlineProvider = { true },
        )
      val bridge = SupabaseBridge(http, "", "")
      val catalogRepo =
        AnimeCatalogRepository(
          aniListApi = fakeAniListApi,
          jikanApi = fakeJikanApi,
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
          communityRepository = CommunityRepository(db.communityDao(), db.profileDao(), minPostIntervalMs = 5_000L),
          animeDocVideoProvider = docProvider,
        )

      val detailDeadline = System.currentTimeMillis() + 5_000L
      while (vm.uiState.value.detail == null && System.currentTimeMillis() < detailDeadline) {
        advanceUntilIdle()
        Thread.sleep(20)
      }
      advanceUntilIdle()
      // Critical quota safeguard: 0 AnimeDoc requests fired automatically on AnimeDetail init
      assertEquals(0, httpCalls.get())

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
      composeTestRule.waitForIdle()
      composeTestRule
        .onNodeWithTag("anime_detail_lazy_column")
        .performScrollToNode(hasTestTag("detail_anivexa_providers_row"))
      composeTestRule.waitForIdle()
      composeTestRule.onNodeWithTag("detail_provider_chip_animedoc").performClick()
      composeTestRule.waitUntil(timeoutMillis = 5_000L) {
        testScheduler.advanceUntilIdle()
        !vm.uiState.value.isLoadingAnimeDoc && httpCalls.get() >= 2
      }
      advanceUntilIdle()
      composeTestRule.waitForIdle()

      // Search + Detail executed strictly upon explicit chip selection
      assertEquals(2, httpCalls.get())
      assertEquals(3, vm.uiState.value.animeDocEpisodes.size)
    } finally {
      Dispatchers.resetMain()
    }
  }

  @Test
  fun parser_handlesWrappedNestedFormats_extensionlessMime_dash_andExcludesUnsafeHtmlOrUnknown() {
    val wrappedJson =
      JSONObject(
        """{
          "code": 0,
          "data": {
            "result": {
              "videos": [
                {
                  "quality": "1080p",
                  "resource": {
                    "playUrl": "https://cdn.example.net/stream/token123",
                    "mimeType": "video/mp4"
                  },
                  "headers": {
                    "Referer": "https://animedoc.example.net/",
                    "Origin": "https://animedoc.example.net",
                    "Cookie": "session=secret",
                    "Authorization": "Bearer leak"
                  }
                },
                {
                  "label": "DASH",
                  "mp4Url": "https://cdn.example.net/manifest.mpd",
                  "format": "dash"
                },
                {
                  "label": "HTTP Cleartext",
                  "url": "http://cdn.example.net/insecure.mp4"
                },
                {
                  "label": "Unknown Blob",
                  "url": "https://cdn.example.net/opaque-endpoint"
                },
                {
                  "label": "HTML Embed",
                  "url": "https://cdn.example.net/player/frame.html"
                },
                {
                  "label": "TTL Relative Only",
                  "url": "https://cdn.example.net/valid_ttl.m3u8?expires=3600",
                  "expires": 3600
                }
              ],
              "subtitles": [
                {"url": "https://cdn.example.net/ar.vtt", "lang": "ar", "label": "العربية"},
                {"url": "http://insecure.example.net/en.srt", "lang": "en"}
              ]
            }
          }
        }"""
      )

    val parsed =
      AnimeDocResponseParser.parseMediaSourcesPayload(
        dataAny = wrappedJson,
        detailPath = "aot-s1",
        subjectId = "777",
        season = 1,
        episode = 1,
        allowLocalDevOrigin = false,
        nowMs = 1_700_000_000_000L,
      )!!

    assertEquals(6, parsed.candidates.size)
    assertEquals(3, parsed.playableDirectCandidates.size)
    assertEquals(
      listOf(SourceType.DIRECT_MP4, SourceType.DASH_MPD, SourceType.HLS_M3U8),
      parsed.playableDirectCandidates.map { it.sourceType },
    )
    // Only HTTPS subtitle survives; cleartext http subtitle rejected
    assertEquals(1, parsed.subtitles.size)
    assertEquals("ar", parsed.subtitles.first().language)

    val mp4Cand = parsed.playableDirectCandidates.first()
    assertEquals("video/mp4", mp4Cand.mimeType)
    assertEquals("https://animedoc.example.net/", mp4Cand.headers["Referer"])
    assertEquals("https://animedoc.example.net", mp4Cand.headers["Origin"])
    assertFalse(mp4Cand.headers.containsKey("Cookie"))
    assertFalse(mp4Cand.headers.containsKey("Authorization"))

    val counts = parsed.exclusionCounts()
    assertEquals(1, counts[AnimeDocExclusionReason.INVALID_SCHEME])
    assertEquals(1, counts[AnimeDocExclusionReason.UNKNOWN_FORMAT])
    assertEquals(1, counts[AnimeDocExclusionReason.EMBED_HTML])
  }

  @Test
  fun reachabilityProbe_fallsBackFromHead403ToGetRange_rejectsHtmlAndInsecureRedirectDowngrades() = runTest {
    val methodsSeen = mutableListOf<String>()
    val http =
      OkHttpClient.Builder()
        .addInterceptor { chain ->
          val req = chain.request()
          val url = req.url.toString()
          methodsSeen += "${req.method}:$url"
          when {
            url == "https://cdn.example.net/head403.mp4" && req.method == "HEAD" ->
              Response.Builder()
                .request(req)
                .protocol(Protocol.HTTP_1_1)
                .code(403)
                .message("Forbidden")
                .body("".toResponseBody("text/plain".toMediaType()))
                .build()
            url == "https://cdn.example.net/head403.mp4" && req.method == "GET" ->
              Response.Builder()
                .request(req)
                .protocol(Protocol.HTTP_1_1)
                .code(206)
                .message("Partial Content")
                .body("ftypmp42".toResponseBody("video/mp4".toMediaType()))
                .build()
            url == "https://cdn.example.net/playlist.m3u8" && req.method == "GET" ->
              Response.Builder()
                .request(req)
                .protocol(Protocol.HTTP_1_1)
                .code(200)
                .message("OK")
                .body("#EXTM3U\n#EXT-X-STREAM-INF:BANDWIDTH=800000\nseg.ts".toResponseBody("application/vnd.apple.mpegurl".toMediaType()))
                .build()
            url == "https://cdn.example.net/fake200html.mp4" ->
              Response.Builder()
                .request(req)
                .protocol(Protocol.HTTP_1_1)
                .code(200)
                .message("OK")
                .body("<!doctype html><html><body>Access Denied</body></html>".toResponseBody("text/html".toMediaType()))
                .build()
            url == "https://cdn.example.net/downgrade.mp4" ->
              Response.Builder()
                .request(req)
                .protocol(Protocol.HTTP_1_1)
                .code(302)
                .message("Found")
                .header("Location", "http://insecure.example.net/video.mp4")
                .body("".toResponseBody(null))
                .build()
            else ->
              Response.Builder()
                .request(req)
                .protocol(Protocol.HTTP_1_1)
                .code(404)
                .message("Not Found")
                .body("".toResponseBody(null))
                .build()
          }
        }
        .build()

    val client = AnimeDocClient(okHttpClient = http)

    val mp4Probe =
      client.probeCandidateUrlDetailed(
        url = "https://cdn.example.net/head403.mp4",
        expectedSourceType = SourceType.DIRECT_MP4,
      )
    assertTrue(mp4Probe.reachable)
    assertEquals(206, mp4Probe.httpStatus)
    assertTrue(methodsSeen.contains("HEAD:https://cdn.example.net/head403.mp4"))
    assertTrue(methodsSeen.contains("GET:https://cdn.example.net/head403.mp4"))

    val hlsProbe =
      client.probeCandidateUrlDetailed(
        url = "https://cdn.example.net/playlist.m3u8",
        expectedSourceType = SourceType.HLS_M3U8,
      )
    assertTrue(hlsProbe.reachable)
    assertEquals(200, hlsProbe.httpStatus)

    val htmlProbe =
      client.probeCandidateUrlDetailed(
        url = "https://cdn.example.net/fake200html.mp4",
        expectedSourceType = SourceType.DIRECT_MP4,
      )
    assertFalse(htmlProbe.reachable)

    val downgradeProbe =
      client.probeCandidateUrlDetailed(
        url = "https://cdn.example.net/downgrade.mp4",
        expectedSourceType = SourceType.DIRECT_MP4,
        allowLocalDevOrigin = false,
      )
    assertFalse(downgradeProbe.reachable)
    assertEquals(302, downgradeProbe.httpStatus)
  }

  @Test
  fun playerViewModel_failsOverFromBrokenAnimeDocToAnivexa_recordsErrorCodeAndSafeHeaders() = runTest {
    val testDispatcher = StandardTestDispatcher(testScheduler)
    Dispatchers.setMain(testDispatcher)
    try {
      val proxyUrl = "https://proj.supabase.co/functions/v1/animedoc-proxy"
      val http =
        OkHttpClient.Builder()
          .addInterceptor { chain ->
            val req = chain.request()
            val ep = JSONObject(readRequestBody(req)).getString("action")
            val body =
              if (ep == "media-sources") {
                proxyEnvelope(
                  ep,
                  """{"data":{"streams":[{"url":"https://cdn.example.net/broken_doc.m3u8","format":"hls","headers":{"Referer":"https://animedoc.example.net","User-Agent":"CustomPlayer/2.0","Authorization":"Bearer secret","Cookie":"sid=123"}}]}}""",
                )
              } else proxyEnvelope(ep, "{}")
            jsonResponse(req, 200, body)
          }
          .build()

      val mappingStore = AnimeDocMappingStore(tempMappingFile)
      mappingStore.saveMapping(
        AnimeDocMapping(16498L, "Attack on Titan", "777", "aot-s1", "Attack on Titan", 100, 1000L)
      )
      val docProvider =
        AnimeDocVideoProvider(
          client = AnimeDocClient(http),
          mappingStore = mappingStore,
          animeDao = db.animeDao(),
          configStore = InMemoryAnimeDocConfigStore(AnimeDocLocalPrefs(enabled = true, backendUrl = proxyUrl)),
          isOnlineProvider = { true },
        )

      val anivexaFallback =
        object : VideoProvider {
          override val providerId: String = "anivexa_hianime"
          override val displayName: String = "Anivexa HiAnime"
          override val supportedFormats: Set<SourceType> = setOf(SourceType.HLS_M3U8)

          override suspend fun resolveSources(animeId: Long, seasonNumber: Int, episodeNumber: Int): List<ResolvedVideoSource> =
            listOf(
              ResolvedVideoSource(
                source =
                  VideoSourceEntity(
                    id = "anivexa_hianime_16498_e1_sub",
                    animeId = animeId,
                    seasonNumber = seasonNumber,
                    episodeNumber = episodeNumber,
                    sourceName = "Anivexa HiAnime",
                    sourceType = SourceType.HLS_M3U8.name,
                    url = "https://anivexa.example.net/backup.m3u8",
                    status = SourceStatus.ACTIVE.name,
                    providerId = "anivexa_hianime",
                  ),
                playbackUri = "https://anivexa.example.net/backup.m3u8",
                isLocalOffline = false,
                providerId = "anivexa_hianime",
                providerDisplayName = "Anivexa HiAnime",
              )
            )
        }

      val bridge = SupabaseBridge(http, "", "")
      val catalogRepo =
        AnimeCatalogRepository(
          aniListApi = fakeAniListApi,
          jikanApi = fakeJikanApi,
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
          videoProviderRegistry = VideoProviderRegistry(listOf(docProvider, anivexaFallback)),
          animeDocVideoProvider = docProvider,
          initialPreferredProvider = AnimeDocVideoProvider.PROVIDER_ID,
        )

      val resolveDeadline = System.currentTimeMillis() + 5_000L
      while ((vm.isResolvingSources.value || vm.resolvedSources.value.isEmpty()) &&
        System.currentTimeMillis() < resolveDeadline
      ) {
        advanceUntilIdle()
        Thread.sleep(20)
      }
      advanceUntilIdle()
      assertFalse(vm.isResolvingSources.value)
      val ranked = vm.resolvedSources.value
      assertEquals(2, ranked.size)
      val docSource = ranked.first()
      assertEquals(AnimeDocVideoProvider.PROVIDER_ID, docSource.providerId)

      val exoHeaders = PlayerViewModel.buildSafeExoHttpConfig(docSource.playbackHeaders)
      assertEquals("CustomPlayer/2.0", exoHeaders.userAgent)
      assertEquals("https://animedoc.example.net", exoHeaders.requestProperties["Referer"])
      assertFalse(exoHeaders.requestProperties.containsKey("Authorization"))
      assertFalse(exoHeaders.requestProperties.containsKey("Cookie"))

      // Simulate ExoPlayer failure on AnimeDoc candidate -> fails over cleanly to Anivexa
      val switched =
        vm.reportPlaybackFailureAndFailover(
          failedSourceId = docSource.source.id,
          errorMessage = "HTTP 403",
          failureCategory = HealthFailureCategory.HTTP_ERROR,
          errorCodeName = "ERROR_CODE_IO_BAD_HTTP_STATUS",
        )
      advanceUntilIdle()
      assertTrue(switched)
      assertTrue(vm.failoverBannerVisible.value)
      assertEquals("anivexa_hianime_16498_e1_sub", vm.selectedSourceId.value)
      assertTrue(docProvider.diagnosticsFlow.value.devicePlaybackTested)
      assertFalse(docProvider.diagnosticsFlow.value.devicePlaybackSucceeded)
      assertEquals("ERROR_CODE_IO_BAD_HTTP_STATUS", docProvider.diagnosticsFlow.value.exoPlayerErrorCode)
    } finally {
      Dispatchers.resetMain()
    }
  }

  @Test
  fun adminDiagnosticsCard_rendersDetailedCandidateAndPlayerDiagnosticsBox() {
    val snapshot =
      AnimeDocProviderSnapshot(
        prefs = AnimeDocLocalPrefs(enabled = true, backendUrl = "https://proj.supabase.co/functions/v1/animedoc-proxy"),
        isBackendUrlValid = true,
        backendValidationMessageAr = null,
        effectiveBackendUrl = "https://proj.supabase.co/functions/v1/animedoc-proxy",
        diagnostics =
          AnimeDocDiagnosticsSnapshot(
            backendReachable = true,
            backendKeyConfigured = true,
            apiResponseStatus = AnimeDocRequestStatus.SUCCESS,
            mediaSourcesStatus = AnimeDocRequestStatus.SUCCESS,
            returnedSourcesCount = 3,
            directPlayableCount = 2,
            excludedCandidatesCount = 1,
            exclusionCounts = mapOf(AnimeDocExclusionReason.VIP_LOCKED to 1),
            candidateDetails =
              listOf(
                AnimeDocCandidateDiag(
                  qualityLabel = "1080p",
                  detectedType = "HLS_M3U8",
                  hostPreview = "cdn.example.net",
                  isPlayableDirect = true,
                  isReachable = true,
                  reachabilityHttpStatus = 200,
                  reachabilityNote = "GET محدود ناجح (200)",
                )
              ),
            playerState = "ERROR",
            exoPlayerErrorCode = "ERROR_CODE_IO_BAD_HTTP_STATUS",
            exoPlayerErrorMessage = "HTTP 403",
            activePlaybackSource = "AnimeDoc • 1080p",
            highestSuccessLevel = AnimeDocSuccessLevel.CANDIDATE_URL_REACHABLE,
          ),
      )

    composeTestRule.setContent {
      AnimoraTheme {
        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
          AdminSettingsTab(
            settings = emptyList(),
            onSaveSetting = { _, _ -> },
            animeDocSnapshot = snapshot,
          )
        }
      }
    }
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("admin_animedoc_playback_diag_box").performScrollTo().assertIsDisplayed()
  }
}
