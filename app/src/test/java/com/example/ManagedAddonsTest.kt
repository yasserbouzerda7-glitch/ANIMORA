package com.example

import com.example.core.player.ExternalSubtitleTrack
import com.example.core.player.PlaybackPreferenceContext
import com.example.core.player.ResolvedVideoSource
import com.example.core.player.VideoProvider
import com.example.core.player.VideoProviderRegistry
import com.example.core.provider.addons.AddonConfigStore
import com.example.core.provider.addons.AddonDisplayMasker
import com.example.core.provider.addons.AddonHealthStatus
import com.example.core.provider.addons.AddonProtocolClient
import com.example.core.provider.addons.AddonSlotConfig
import com.example.core.provider.addons.AddonUrlHelper
import com.example.core.provider.addons.PreconnectedAddonDefaults
import com.example.data.local.SourceStatus
import com.example.data.local.SourceType
import com.example.data.local.VideoSourceEntity
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.runBlocking
import okhttp3.Interceptor
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class ManagedAddonsTest {

  @Test
  fun preconnectedAddonsContainAllFiveDefaultSlotsWithNativeAliases() {
    val slotIds = PreconnectedAddonDefaults.ALL.map { it.slotId }
    assertEquals(
      listOf(
        PreconnectedAddonDefaults.SLOT_KITSU,
        PreconnectedAddonDefaults.SLOT_TMDB,
        PreconnectedAddonDefaults.SLOT_MEDIAFUSION,
        PreconnectedAddonDefaults.SLOT_COMET,
        PreconnectedAddonDefaults.SLOT_OPENSUBTITLES,
      ),
      slotIds,
    )
    PreconnectedAddonDefaults.ALL.forEach { def ->
      assertTrue(def.defaultManifestUrl.startsWith("https://"))
      assertTrue(def.defaultManifestUrl.endsWith("/manifest.json"))
      assertFalse(def.defaultNativeAlias.contains("mediafusion", ignoreCase = true))
      assertFalse(def.defaultNativeAlias.contains("comet", ignoreCase = true))
      assertFalse(def.defaultNativeAlias.contains("kitsu", ignoreCase = true))
      assertFalse(def.defaultNativeAlias.contains("opensubtitles", ignoreCase = true))
    }
  }

  @Test
  fun displayMaskerHidesAllAddonAndDebridNamesFromViewers() {
    val sanitized =
      AddonDisplayMasker.sanitizeViewerLabel(
        "[RD+] MediaFusion Comet Anime Kitsu TMDB Cyberflix OpenSubtitles ElfHosted 1080p"
      )
    assertFalse(sanitized.contains("MediaFusion", ignoreCase = true))
    assertFalse(sanitized.contains("Comet", ignoreCase = true))
    assertFalse(sanitized.contains("Kitsu", ignoreCase = true))
    assertFalse(sanitized.contains("TMDB", ignoreCase = true))
    assertFalse(sanitized.contains("Cyberflix", ignoreCase = true))
    assertFalse(sanitized.contains("OpenSubtitles", ignoreCase = true))
    assertFalse(sanitized.contains("ElfHosted", ignoreCase = true))
    assertFalse(sanitized.contains("[RD+]", ignoreCase = true))
    assertTrue(sanitized.contains("ANIMORA"))

    val serverLabel =
      AddonDisplayMasker.buildNativeServerLabel(
        nativeAlias = "سيرفر ANIMORA السريع",
        indexOneBased = 1,
        qualityLabel = "1080p",
      )
    assertEquals("سيرفر ANIMORA السريع • 1080p", serverLabel)
  }

  @Test
  fun urlHelperNormalizesManifestAndBaseUrls() {
    assertEquals(
      "https://comet.elfhosted.com/abc123/manifest.json",
      AddonUrlHelper.normalizeManifestUrl("stremio://comet.elfhosted.com/abc123/manifest.json"),
    )
    assertEquals(
      "https://comet.elfhosted.com/abc123",
      AddonUrlHelper.toBaseUrl("https://comet.elfhosted.com/abc123/manifest.json"),
    )
  }

  @Test
  fun protocolClientParsesKitsuStreamsAndOpenSubtitlesWithMaskedNames() = runBlocking {
    val client =
      OkHttpClient.Builder()
        .addInterceptor(
          Interceptor { chain ->
            val url = chain.request().url.toString()
            val (code, body) =
              when {
                url.contains("anime-kitsu.strem.fun/catalog/anime/") ->
                  200 to
                    """{"metas":[{"id":"kitsu:7442","kitsu_id":"7442","imdb_id":"tt2560140","name":"Attack on Titan","poster":"https://media.kitsu.app/poster.jpg"}]}"""
                url.contains("mediafusion.elfhosted.com/stream/") ->
                  200 to
                    """{"streams":[{"name":"MediaFusion [RD+] 1080p","url":"https://cdn.example.com/aot_s1e1_1080p.m3u8"},{"name":"P2P","infoHash":"abcdef123456"}]}"""
                url.contains("comet.elfhosted.com/stream/") -> 403 to "Forbidden"
                url.contains("opensubtitles-v3.strem.io/subtitles/") ->
                  200 to
                    """{"subtitles":[{"lang":"eng","url":"https://subs5.strem.io/en/sub.srt"},{"lang":"ara","url":"https://subs5.strem.io/ar/sub.srt"}]}"""
                else -> 404 to "{}"
              }
            Response.Builder()
              .request(chain.request())
              .protocol(Protocol.HTTP_1_1)
              .code(code)
              .message(if (code == 200) "OK" else "Error")
              .body(body.toResponseBody("application/json".toMediaType()))
              .build()
          }
        )
        .build()

    val protocol = AddonProtocolClient(client)
    val meta =
      protocol.resolveKitsuAndImdb(
        "https://anime-kitsu.strem.fun/manifest.json",
        listOf("Attack on Titan"),
      )
    assertEquals("kitsu:7442", meta?.kitsuId)
    assertEquals("tt2560140", meta?.imdbId)

    val mfOutcome =
      protocol.fetchStreams(
        slotId = PreconnectedAddonDefaults.SLOT_MEDIAFUSION,
        manifestOrBaseUrl = "https://mediafusion.elfhosted.com/manifest.json",
        nativeAlias = "خادم ANIMORA فائق السرعة",
        type = "series",
        stremioMediaId = "tt2560140:1:1",
      )
    assertEquals(1, mfOutcome.items.size)
    assertEquals(1, mfOutcome.infoHashOnlyCount)
    assertEquals("خادم ANIMORA فائق السرعة • 1080p", mfOutcome.items.first().maskedDisplayName)
    assertEquals(SourceType.HLS_M3U8, mfOutcome.items.first().sourceType)

    val cometOutcome =
      protocol.fetchStreams(
        slotId = PreconnectedAddonDefaults.SLOT_COMET,
        manifestOrBaseUrl = "https://comet.elfhosted.com/manifest.json",
        nativeAlias = "سيرفر ANIMORA السريع",
        type = "series",
        stremioMediaId = "kitsu:7442:1",
      )
    assertTrue(cometOutcome.needsConfig)
    assertEquals(403, cometOutcome.httpCode)

    val subs =
      protocol.fetchSubtitles(
        subManifestOrBaseUrl = "https://opensubtitles-v3.strem.io/manifest.json",
        imdbId = "tt2560140",
        seasonNumber = 1,
        episodeNumber = 1,
        isMovie = false,
        preferredLangCode = "AR",
      )
    assertEquals(2, subs.size)
    assertEquals("ar", subs.first().language)
    assertEquals("العربية", subs.first().label)
    assertEquals("en", subs[1].language)
    assertEquals("English", subs[1].label)
  }

  @Test
  fun videoProviderRegistryMasksAddonLabelsOnViewerSources() = runBlocking {
    val fakeProvider =
      object : VideoProvider {
        override val providerId: String = "custom_test"
        override val displayName: String = "MediaFusion Server"
        override val supportedFormats: Set<SourceType> = setOf(SourceType.HLS_M3U8)

        override suspend fun resolveSources(
          animeId: Long,
          seasonNumber: Int,
          episodeNumber: Int,
        ): List<ResolvedVideoSource> =
          listOf(
            ResolvedVideoSource(
              source =
                VideoSourceEntity(
                  id = "src_1",
                  animeId = animeId,
                  seasonNumber = seasonNumber,
                  episodeNumber = episodeNumber,
                  sourceName = "MediaFusion [RD+] 1080p",
                  sourceType = SourceType.HLS_M3U8.name,
                  url = "https://cdn.example.com/video.m3u8",
                  status = SourceStatus.ACTIVE.name,
                ),
              playbackUri = "https://cdn.example.com/video.m3u8",
              isLocalOffline = false,
              providerId = "custom_test",
              providerDisplayName = "Comet",
              externalSubtitles =
                listOf(
                  ExternalSubtitleTrack(
                    url = "https://subs.example.com/ar.srt",
                    language = "ar",
                    label = "العربية",
                    mimeType = "application/x-subrip",
                  )
                ),
            )
          )
      }

    val registry = VideoProviderRegistry(listOf(fakeProvider))
    val ranked =
      registry.resolveRankedSources(
        animeId = 1L,
        seasonNumber = 1,
        episodeNumber = 1,
        prefs = PlaybackPreferenceContext(),
      )
    assertEquals(1, ranked.size)
    assertFalse(ranked.first().source.sourceName.contains("MediaFusion", ignoreCase = true))
    assertFalse(ranked.first().providerDisplayName.contains("Comet", ignoreCase = true))
  }
}

private class InMemoryAddonConfigStore : AddonConfigStore {
  private val state = MutableStateFlow<Map<String, AddonSlotConfig>>(emptyMap())
  override val addonConfigs: Flow<Map<String, AddonSlotConfig>> = state

  override suspend fun saveAddonConfig(
    slotId: String,
    manifestUrl: String,
    enabled: Boolean,
    nativeAlias: String,
  ) {
    val cur = state.value.toMutableMap()
    cur[slotId] = AddonSlotConfig(slotId, manifestUrl, enabled, nativeAlias)
    state.value = cur
  }

  override suspend fun resetAddonToDefault(slotId: String) {
    val cur = state.value.toMutableMap()
    cur.remove(slotId)
    state.value = cur
  }

  override suspend fun recordAddonCheckResult(
    slotId: String,
    status: AddonHealthStatus,
    message: String,
    httpCode: Int?,
    latencyMs: Long,
    detectedName: String,
    detectedVersion: String,
    resourcesCsv: String,
    requiresConfigHint: Boolean,
  ) {
    val cur = state.value.toMutableMap()
    val def = PreconnectedAddonDefaults.findDefault(slotId) ?: return
    cur[slotId] =
      (cur[slotId] ?: AddonSlotConfig(slotId, def.defaultManifestUrl, true, def.defaultNativeAlias))
        .copy(lastCheckStatus = status.name, lastCheckMessage = message)
    state.value = cur
  }
}
