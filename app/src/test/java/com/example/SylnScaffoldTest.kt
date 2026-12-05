package com.example

import android.content.Context
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.unit.LayoutDirection
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.core.network.AniListApi
import com.example.core.network.AniListDetailResponse
import com.example.core.network.AniListPageResponse
import com.example.core.network.GraphQlRequest
import com.example.core.network.JikanApi
import com.example.core.network.JikanEpisodeVideosResponse
import com.example.core.network.JikanEpisodesResponse
import com.example.core.network.SupabaseBridge
import com.example.core.player.PlaybackPreferenceContext
import com.example.core.player.SupabaseCatalogVideoProvider
import com.example.core.player.VideoProviderRegistry
import com.example.core.provider.syln.SylnCandidateMatch
import com.example.core.provider.syln.SylnConfigStore
import com.example.core.provider.syln.SylnHealthClient
import com.example.core.provider.syln.SylnLocalPrefs
import com.example.core.provider.syln.SylnMatchCriteria
import com.example.core.provider.syln.SylnMatchDecision
import com.example.core.provider.syln.SylnProviderCapabilities
import com.example.core.provider.syln.SylnProviderSnapshot
import com.example.core.provider.syln.SylnSafeMatcher
import com.example.core.provider.syln.SylnSourceValidationResult
import com.example.core.provider.syln.SylnSourceValidator
import com.example.core.provider.syln.SylnVerificationStatus
import com.example.core.provider.syln.SylnVideoProvider
import com.example.data.local.AnimoraDatabase
import com.example.data.local.ProfileEntity
import com.example.data.local.SessionPreferences
import com.example.data.local.SourceStatus
import com.example.data.local.SourceType
import com.example.data.local.UserRole
import com.example.data.local.VideoSourceEntity
import com.example.data.repository.AdminRepository
import com.example.data.repository.AnimeCatalogRepository
import com.example.data.repository.StreamingSourceRepository
import com.example.ui.screens.admin.AdminSettingsTab
import com.example.ui.screens.admin.AdminViewModel
import com.example.ui.theme.AnimoraTheme
import java.net.SocketTimeoutException
import java.util.concurrent.atomic.AtomicInteger
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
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
class SylnScaffoldTest {

  @get:Rule val composeTestRule = createComposeRule()

  private lateinit var context: Context
  private lateinit var db: AnimoraDatabase
  private lateinit var prefs: SessionPreferences

  private class InMemorySylnConfigStore : SylnConfigStore {
    private val state = MutableStateFlow(SylnLocalPrefs())
    override val sylnConfig: Flow<SylnLocalPrefs> = state

    override suspend fun setSylnEnabled(enabled: Boolean) {
      state.value = state.value.copy(enabled = enabled)
    }

    override suspend fun setSylnStrictAniListMatch(strict: Boolean) {
      state.value = state.value.copy(strictAniListMatchOnly = strict)
    }

    override suspend fun recordSylnCheckResult(
      checkedAtMs: Long,
      statusCodeLabel: String,
      diagnosticMessageAr: String,
    ) {
      state.value =
        state.value.copy(
          lastCheckAtMs = checkedAtMs,
          lastCheckStatus = statusCodeLabel,
          lastCheckMessage = diagnosticMessageAr,
        )
    }
  }

  @Before
  fun setup() {
    context = ApplicationProvider.getApplicationContext()
    db = Room.inMemoryDatabaseBuilder(context, AnimoraDatabase::class.java).allowMainThreadQueries().build()
    prefs = SessionPreferences(context)
  }

  @After
  fun tearDown() {
    db.close()
  }

  @Test
  fun `syln provider stays disabled by default, gates unverified playback, and preserves fallback providers`() =
    runTest {
      val networkHits = AtomicInteger(0)
      val stubClient =
        OkHttpClient.Builder()
          .addInterceptor { chain ->
            networkHits.incrementAndGet()
            Response.Builder()
              .request(chain.request())
              .protocol(Protocol.HTTP_1_1)
              .code(523)
              .message("Origin Unreachable")
              .body("error code: 523".toResponseBody("text/plain".toMediaType()))
              .build()
          }
          .build()

      val store = InMemorySylnConfigStore()
      val healthClient = SylnHealthClient(okHttpClient = stubClient)
      val sylnProvider = SylnVideoProvider(healthClient = healthClient, configStore = store)

      // Existing Supabase catalog source still resolves cleanly
      db.videoSourceDao().upsertSource(
        VideoSourceEntity(
          id = "sb-1",
          animeId = 21L,
          seasonNumber = 1,
          episodeNumber = 1,
          sourceName = "خادم أساسي",
          sourceType = SourceType.HLS_M3U8.name,
          url = "https://cdn.example.com/21/ep1.m3u8",
          language = "JA",
          subtitleLanguage = "AR",
          quality = "1080p",
          status = SourceStatus.ACTIVE.name,
          isPrimary = true,
          priorityOrder = 0,
        )
      )

      val registry =
        VideoProviderRegistry(
          listOf(
            SupabaseCatalogVideoProvider(db.videoSourceDao()),
            sylnProvider,
          )
        )

      // Disabled by default -> returns empty without network call
      assertTrue(sylnProvider.resolveSources(21L, 1, 1).isEmpty())
      assertEquals(0, networkHits.get())

      // Even if toggle is flipped on in preferences, unverified contract STILL blocks resolution safely
      sylnProvider.setEnabled(true)
      assertTrue(store.sylnConfig.first().enabled)
      assertTrue(sylnProvider.resolveSources(21L, 1, 1).isEmpty())
      assertEquals(0, networkHits.get())

      // Existing provider sources remain ranked and playable without disruption
      val ranked = registry.resolveRankedSources(21L, 1, 1, PlaybackPreferenceContext())
      assertEquals(1, ranked.size)
      assertEquals("sb-1", ranked.first().source.id)
    }

  @Test
  fun `safe matcher enforces AniList ID, rejects title-only mismatches, and validates player formats`() {
    val unverifiedCaps = SylnProviderCapabilities()
    val verifiedCaps =
      SylnProviderCapabilities(
        verificationStatus = SylnVerificationStatus.VERIFIED_READY,
        isEndpointContractVerified = true,
        isPlaybackPermitted = true,
        supportsAniListMapping = true,
        supportsDirectStream = true,
        supportsOfficialEmbed = true,
      )

    // 1. Unverified provider always rejects matching
    val unverifiedDecision =
      SylnSafeMatcher.verifyMatch(
        criteria = SylnMatchCriteria(aniListId = 154587L, expectedTitle = "Frieren", format = "TV", seasonYear = 2023),
        candidate = SylnCandidateMatch(remoteAniListId = 154587L, remoteTitle = "Frieren", remoteFormat = "TV", remoteSeasonYear = 2023),
        strictAniListMatchOnly = true,
        capabilities = unverifiedCaps,
      )
    assertTrue(unverifiedDecision is SylnMatchDecision.Rejected)

    // 2. Title-only without AniList ID is rejected when strict mode is enabled
    val titleOnlyRejected =
      SylnSafeMatcher.verifyMatch(
        criteria = SylnMatchCriteria(aniListId = 154587L, expectedTitle = "Frieren", format = "TV", seasonYear = 2023),
        candidate = SylnCandidateMatch(remoteAniListId = null, remoteTitle = "Frieren", remoteFormat = "TV", remoteSeasonYear = 2023),
        strictAniListMatchOnly = true,
        capabilities = verifiedCaps,
      )
    assertTrue(titleOnlyRejected is SylnMatchDecision.Rejected)

    // 3. Mismatched format (MOVIE vs TV) is rejected even on matching ID protection check
    val formatMismatch =
      SylnSafeMatcher.verifyMatch(
        criteria = SylnMatchCriteria(aniListId = 100L, expectedTitle = "Anime", format = "TV", seasonYear = 2024),
        candidate = SylnCandidateMatch(remoteAniListId = 100L, remoteTitle = "Anime Movie", remoteFormat = "MOVIE", remoteSeasonYear = 2024),
        strictAniListMatchOnly = true,
        capabilities = verifiedCaps,
      )
    assertTrue(formatMismatch is SylnMatchDecision.Rejected)

    // 4. Exact AniList ID + format + year matches cleanly
    val confirmed =
      SylnSafeMatcher.verifyMatch(
        criteria = SylnMatchCriteria(aniListId = 154587L, expectedTitle = "Frieren", format = "TV", seasonYear = 2023),
        candidate = SylnCandidateMatch(remoteAniListId = 154587L, remoteTitle = "Sousou no Frieren", remoteFormat = "TV", remoteSeasonYear = 2023),
        strictAniListMatchOnly = true,
        capabilities = verifiedCaps,
      )
    assertTrue(confirmed is SylnMatchDecision.Confirmed)

    // 5. Player compatibility validator
    assertTrue(
      SylnSourceValidator.validateForPlayer(
        rawUrl = "https://cdn.example.com/master.m3u8",
        declaredType = SourceType.HLS_M3U8,
        capabilities = unverifiedCaps,
      ) is SylnSourceValidationResult.Rejected
    )
    assertTrue(
      SylnSourceValidator.validateForPlayer(
        rawUrl = "http://cdn.example.com/master.m3u8",
        declaredType = SourceType.HLS_M3U8,
        capabilities = verifiedCaps,
      ) is SylnSourceValidationResult.Rejected
    )
    assertTrue(
      SylnSourceValidator.validateForPlayer(
        rawUrl = "https://embed.example.com/watch.html",
        declaredType = SourceType.DIRECT_MP4,
        capabilities = verifiedCaps,
      ) is SylnSourceValidationResult.Rejected
    )
    assertTrue(
      SylnSourceValidator.validateForPlayer(
        rawUrl = "https://cdn.example.com/master.m3u8",
        declaredType = SourceType.HLS_M3U8,
        capabilities = verifiedCaps,
      ) is SylnSourceValidationResult.Permitted
    )
  }

  @Test
  fun `health client handles HTTP 523, rate limit cooldown, single-flight dedup, timeouts, and secret redaction`() =
    runTest {
      var clock = 10_000L
      val hits = AtomicInteger(0)
      var mode = "523"

      val stubOkHttp =
        OkHttpClient.Builder()
          .addInterceptor { chain ->
            hits.incrementAndGet()
            when (mode) {
              "523" -> {
                Thread.sleep(40)
                Response.Builder()
                  .request(chain.request())
                  .protocol(Protocol.HTTP_2)
                  .code(523)
                  .message("Origin Is Unreachable")
                  .body("error code: 523".toResponseBody("text/plain".toMediaType()))
                  .build()
              }
              "429" ->
                Response.Builder()
                  .request(chain.request())
                  .protocol(Protocol.HTTP_2)
                  .code(429)
                  .header("Retry-After", "25")
                  .message("Too Many Requests")
                  .body("rate limited".toResponseBody("text/plain".toMediaType()))
                  .build()
              else -> throw SocketTimeoutException("Simulated timeout")
            }
          }
          .build()

      val secretToken = "super-secret-syln-token-xyz"
      val healthClient =
        SylnHealthClient(
          okHttpClient = stubOkHttp,
          apiKeyProvider = { secretToken },
          minProbeIntervalMs = 2_000L,
          nowProvider = { clock },
        )

      // 1. Concurrent probes deduplicate to 1 HTTP request and handle HTTP 523 cleanly
      val d1 = async { healthClient.testConnection() }
      val d2 = async { healthClient.testConnection() }
      val r1 = d1.await()
      val r2 = d2.await()
      assertEquals(1, hits.get())
      assertFalse(r1.reachable)
      assertEquals(523, r1.httpStatus)
      assertEquals("ORIGIN_UNREACHABLE_523", r1.statusCodeLabel)
      assertEquals(r1.diagnosticMessageAr, r2.diagnosticMessageAr)
      assertFalse(r1.diagnosticMessageAr.contains(secretToken))

      // 2. HTTP 429 triggers cooldown so subsequent probe does NOT hammer server
      clock = 20_000L
      mode = "429"
      val r429 = healthClient.testConnection()
      assertEquals(429, r429.httpStatus)
      assertEquals("RATE_LIMITED_429", r429.statusCodeLabel)
      assertEquals(2, hits.get())

      clock = 25_000L // Within 25s Retry-After window
      val cooldownBlocked = healthClient.testConnection()
      assertEquals("RATE_LIMITED", cooldownBlocked.statusCodeLabel)
      assertEquals(2, hits.get())

      // 3. SocketTimeoutException handled cleanly after cooldown expires
      clock = 60_000L
      mode = "TIMEOUT"
      val timeoutRes = healthClient.testConnection()
      assertFalse(timeoutRes.reachable)
      assertNull(timeoutRes.httpStatus)
      assertEquals("TIMEOUT", timeoutRes.statusCodeLabel)
      assertFalse(timeoutRes.diagnosticMessageAr.contains(secretToken))
    }

  @Test
  fun `health client propagates coroutine CancellationException cleanly`() =
    runTest {
      val stubClient =
        OkHttpClient.Builder()
          .addInterceptor {
            throw CancellationException("Cancelled by scope")
          }
          .build()
      val healthClient = SylnHealthClient(okHttpClient = stubClient)
      var cancelled = false
      try {
        healthClient.testConnection()
      } catch (_: CancellationException) {
        cancelled = true
      }
      assertTrue(cancelled)
    }

  @Test
  fun `admin RBAC blocks non-admin Syln changes and allows admin connection test with audit log`() =
    runTest {
      val testDispatcher = StandardTestDispatcher(testScheduler)
      Dispatchers.setMain(testDispatcher)
      try {
        val admin =
          ProfileEntity(
            id = "admin-syln",
            username = "FounderAdmin",
            email = "admin@animora.app",
            role = UserRole.ADMIN.name,
          )
        val viewer =
          ProfileEntity(
            id = "viewer-syln",
            username = "RegularUser",
            email = "user@animora.app",
            role = UserRole.USER.name,
          )
        db.profileDao().upsertProfile(admin)
        db.profileDao().upsertProfile(viewer)

        val stubClient =
          OkHttpClient.Builder()
            .addInterceptor { chain ->
              Response.Builder()
                .request(chain.request())
                .protocol(Protocol.HTTP_2)
                .code(523)
                .message("Origin Is Unreachable")
                .body("error code: 523".toResponseBody("text/plain".toMediaType()))
                .build()
            }
            .build()

        val healthClient = SylnHealthClient(okHttpClient = stubClient)
        val sylnProvider = SylnVideoProvider(healthClient = healthClient, configStore = prefs)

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
            supabaseBridge = SupabaseBridge(stubClient, "", ""),
            database = db,
          )
        val sourceRepo =
          StreamingSourceRepository(
            videoSourceDao = db.videoSourceDao(),
            profileDao = db.profileDao(),
            supabaseBridge = SupabaseBridge(stubClient, "", ""),
          )
        val catalogRepo =
          AnimeCatalogRepository(
            aniListApi =
              object : AniListApi {
                override suspend fun queryPage(request: GraphQlRequest) = AniListPageResponse()

                override suspend fun queryDetail(request: GraphQlRequest) = AniListDetailResponse()
              },
            jikanApi =
              object : JikanApi {
                override suspend fun getAnimeEpisodes(malId: Long, page: Int) =
                  JikanEpisodesResponse(emptyList())

                override suspend fun getEpisodeThumbnails(malId: Long, page: Int) =
                  JikanEpisodeVideosResponse(emptyList())
              },
            animeDao = db.animeDao(),
            seasonAndEpisodeDao = db.seasonAndEpisodeDao(),
            database = db,
          )

        val adminVm =
          AdminViewModel(
            adminRepository = adminRepo,
            streamingSourceRepository = sourceRepo,
            catalogRepository = catalogRepo,
            sylnVideoProvider = sylnProvider,
          )

        // Non-admin rejected
        adminVm.setSylnEnabled(viewer.id, true)
        val waitNonAdmin = System.currentTimeMillis() + 3_000L
        while (adminVm.feedback.value == null && System.currentTimeMillis() < waitNonAdmin) {
          advanceUntilIdle()
          Thread.sleep(20)
        }
        assertFalse(prefs.sylnConfig.first().enabled)

        // Admin triggers connection test -> records audit log & check result in SessionPreferences
        adminVm.clearFeedback()
        adminVm.testSylnConnection(admin.id)
        val waitCheck = System.currentTimeMillis() + 5_000L
        while (
          (adminVm.isTestingSyln.value || adminVm.feedback.value == null) &&
            System.currentTimeMillis() < waitCheck
        ) {
          advanceUntilIdle()
          Thread.sleep(25)
        }

        val savedPrefs = prefs.sylnConfig.first()
        assertEquals("ORIGIN_UNREACHABLE_523", savedPrefs.lastCheckStatus)
        assertTrue(savedPrefs.lastCheckAtMs > 0L)

        val logs = db.auditLogDao().observeAuditLogs().first()
        assertTrue(logs.any { it.action == "SYLN_CONNECTION_TEST" && it.adminUserId == admin.id })
      } finally {
        Dispatchers.resetMain()
      }
    }

  @Test
  fun `admin RTL UI renders Syln provider status card, toggle switches, and test connection button`() {
    var toggledEnable: Boolean? = null
    var toggledStrict: Boolean? = null
    var tested = false

    composeTestRule.setContent {
      AnimoraTheme {
        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
          AdminSettingsTab(
            settings = emptyList(),
            onSaveSetting = { _, _ -> },
            sylnSnapshot =
              SylnProviderSnapshot(
                prefs =
                  SylnLocalPrefs(
                    enabled = false,
                    strictAniListMatchOnly = true,
                    lastCheckAtMs = 1_700_000_000_000L,
                    lastCheckStatus = "ORIGIN_UNREACHABLE_523",
                    lastCheckMessage = "HTTP 523: توثيق API غير متاح",
                  ),
                capabilities = SylnProviderCapabilities(),
                hasConfiguredBaseUrl = false,
                hasConfiguredApiKey = false,
              ),
            isTestingSyln = false,
            onToggleSylnEnabled = { toggledEnable = it },
            onToggleSylnStrictMatch = { toggledStrict = it },
            onTestSylnConnection = { tested = true },
          )
        }
      }
    }

    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("admin_syln_provider_card").assertIsDisplayed()
    composeTestRule.onNodeWithTag("admin_syln_last_diagnostic").assertIsDisplayed()
    composeTestRule.onNodeWithTag("admin_syln_enable_switch").performScrollTo().performClick()
    composeTestRule.onNodeWithTag("admin_syln_strict_match_switch").performScrollTo().performClick()
    composeTestRule.onNodeWithTag("admin_syln_test_button").performScrollTo().performClick()
    composeTestRule.waitForIdle()

    assertEquals(true, toggledEnable)
    assertEquals(false, toggledStrict)
    assertTrue(tested)
  }
}
