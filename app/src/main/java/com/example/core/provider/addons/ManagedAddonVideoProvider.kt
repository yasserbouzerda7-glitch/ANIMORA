package com.example.core.provider.addons

import com.example.core.network.ConnectivityObserver
import com.example.core.player.ExternalSubtitleTrack
import com.example.core.player.ResolvedVideoSource
import com.example.core.player.VideoProvider
import com.example.data.local.AnimeDao
import com.example.data.local.AnimeEntity
import com.example.data.local.SourceStatus
import com.example.data.local.SourceType
import com.example.data.local.VideoSourceEntity
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map

class ManagedAddonVideoProvider(
  private val client: AddonProtocolClient,
  private val animeDao: AnimeDao,
  private val configStore: AddonConfigStore? = null,
  private val connectivityObserver: ConnectivityObserver? = null,
  private val isOnlineProvider: (() -> Boolean)? = null,
) : VideoProvider {

  override val providerId: String = PROVIDER_ID

  // Strictly native branding for any viewer-facing fallback
  override val displayName: String = "خادم ANIMORA"

  override val supportedFormats: Set<SourceType> =
    setOf(SourceType.DIRECT_MP4, SourceType.HLS_M3U8, SourceType.DASH_MPD)

  private val resolvedIdsCache = ConcurrentHashMap<Long, KitsuMetaResolution>()

  val addonStatesFlow: Flow<List<AddonRuntimeState>> =
    (configStore?.addonConfigs ?: flowOf(emptyMap())).map { storedMap ->
      buildRuntimeStates(storedMap)
    }

  private fun buildRuntimeStates(storedMap: Map<String, AddonSlotConfig>): List<AddonRuntimeState> =
    PreconnectedAddonDefaults.ALL.map { def ->
      val stored = storedMap[def.slotId]
      val cfg =
        if (stored != null) {
          stored.copy(
            manifestUrl = stored.manifestUrl.ifBlank { def.defaultManifestUrl },
            nativeDisplayAlias = stored.nativeDisplayAlias.ifBlank { def.defaultNativeAlias },
          )
        } else {
          AddonSlotConfig(
            slotId = def.slotId,
            manifestUrl = def.defaultManifestUrl,
            enabled = true,
            nativeDisplayAlias = def.defaultNativeAlias,
          )
        }
      AddonRuntimeState(definition = def, config = cfg)
    }

  private suspend fun currentStates(): List<AddonRuntimeState> =
    buildRuntimeStates(configStore?.addonConfigs?.first() ?: emptyMap())

  private fun isOnline(): Boolean =
    isOnlineProvider?.invoke() ?: connectivityObserver?.isOnline?.value ?: true

  override suspend fun resolveSources(
    animeId: Long,
    seasonNumber: Int,
    episodeNumber: Int,
  ): List<ResolvedVideoSource> =
    resolveSourcesWithPreferredSubtitles(
      animeId = animeId,
      seasonNumber = seasonNumber,
      episodeNumber = episodeNumber,
      preferredSubtitleLang = "AR",
    )

  suspend fun resolveSourcesWithPreferredSubtitles(
    animeId: Long,
    seasonNumber: Int,
    episodeNumber: Int,
    preferredSubtitleLang: String = "AR",
  ): List<ResolvedVideoSource> {
    if (!isOnline()) return emptyList()
    val states = currentStates()
    val enabledStreams = states.filter { it.definition.slotType == AddonSlotType.STREAM && it.config.enabled }
    if (enabledStreams.isEmpty()) return emptyList()

    val anime = animeDao.getAnimeById(animeId) ?: return emptyList()
    val metaIds = resolveExternalIdsForAnime(anime, states)
    val isMovie = anime.format.equals("MOVIE", ignoreCase = true)

    val subtitles =
      resolveSubtitlesForAnime(
        animeId = animeId,
        seasonNumber = seasonNumber,
        episodeNumber = episodeNumber,
        preferredSubtitleLang = preferredSubtitleLang,
        preResolvedIds = metaIds,
        preloadedStates = states,
      )

    val resolvedList = mutableListOf<ResolvedVideoSource>()

    coroutineScope {
      val outcomes =
        enabledStreams.map { slot ->
          async {
            val stremioPair = pickMediaIdForSlot(slot, metaIds, anime, seasonNumber, episodeNumber, isMovie)
              ?: return@async slot to null
            val outcome =
              client.fetchStreams(
                slotId = slot.definition.slotId,
                manifestOrBaseUrl = slot.config.manifestUrl,
                nativeAlias = slot.config.nativeDisplayAlias,
                type = stremioPair.first,
                stremioMediaId = stremioPair.second,
              )
            slot to outcome
          }
        }.awaitAll()

      for ((slot, outcome) in outcomes) {
        if (outcome == null) continue
        if (outcome.items.isEmpty()) {
          // Record honest non-destructive telemetry for Admin visibility without overriding if never needed
          val newStatus =
            when {
              outcome.needsConfig || outcome.httpCode == 401 || outcome.httpCode == 403 ->
                AddonHealthStatus.NEEDS_CONFIG
              outcome.httpCode == null -> AddonHealthStatus.UNREACHABLE
              else -> null
            }
          if (newStatus != null) {
            configStore?.recordAddonCheckResult(
              slotId = slot.definition.slotId,
              status = newStatus,
              message = outcome.statusMessageAr,
              httpCode = outcome.httpCode,
              latencyMs = outcome.latencyMs,
              requiresConfigHint = newStatus == AddonHealthStatus.NEEDS_CONFIG,
            )
          }
          continue
        }

        configStore?.recordAddonCheckResult(
          slotId = slot.definition.slotId,
          status = AddonHealthStatus.ONLINE,
          message = outcome.statusMessageAr,
          httpCode = outcome.httpCode,
          latencyMs = outcome.latencyMs,
          requiresConfigHint = false,
        )

        outcome.items.forEachIndexed { idx, item ->
          val sourceId = "native_srv_${slot.definition.slotId}_${animeId}_${seasonNumber}_${episodeNumber}_$idx"
          val entity =
            VideoSourceEntity(
              id = sourceId,
              animeId = animeId,
              seasonNumber = seasonNumber,
              episodeNumber = episodeNumber,
              sourceName = item.maskedDisplayName,
              sourceType = item.sourceType.name,
              url = item.directHttpsUrl,
              language = item.audioLanguageHint,
              subtitleLanguage = preferredSubtitleLang.uppercase(),
              quality = item.qualityLabel,
              status = SourceStatus.ACTIVE.name,
              isPrimary = idx == 0 && slot.definition.defaultPriorityOrder <= 3,
              priorityOrder = slot.definition.defaultPriorityOrder * 10 + idx,
              providerId = PROVIDER_ID,
              availableSubtitlesCsv = subtitles.joinToString(",") { it.language.uppercase() },
            )
          resolvedList.add(
            ResolvedVideoSource(
              source = entity,
              playbackUri = item.directHttpsUrl,
              isLocalOffline = false,
              providerId = PROVIDER_ID,
              providerDisplayName = item.maskedDisplayName,
              externalSubtitles = subtitles,
              playbackHeaders = item.requestHeaders,
            )
          )
        }
      }
    }

    return resolvedList
  }

  suspend fun resolveSubtitlesForAnime(
    animeId: Long,
    seasonNumber: Int,
    episodeNumber: Int,
    preferredSubtitleLang: String = "AR",
    preResolvedIds: KitsuMetaResolution? = null,
    preloadedStates: List<AddonRuntimeState>? = null,
  ): List<ExternalSubtitleTrack> {
    if (!isOnline()) return emptyList()
    val states = preloadedStates ?: currentStates()
    val openSubs =
      states.firstOrNull {
        it.definition.slotId == PreconnectedAddonDefaults.SLOT_OPENSUBTITLES && it.config.enabled
      } ?: return emptyList()

    val anime = animeDao.getAnimeById(animeId) ?: return emptyList()
    val ids = preResolvedIds ?: resolveExternalIdsForAnime(anime, states)
    val imdbId = ids?.imdbId?.takeIf { it.startsWith("tt") } ?: return emptyList()
    val isMovie = anime.format.equals("MOVIE", ignoreCase = true)

    return client.fetchSubtitles(
      subManifestOrBaseUrl = openSubs.config.manifestUrl,
      imdbId = imdbId,
      seasonNumber = seasonNumber,
      episodeNumber = episodeNumber,
      isMovie = isMovie,
      preferredLangCode = preferredSubtitleLang,
    )
  }

  private suspend fun resolveExternalIdsForAnime(
    anime: AnimeEntity,
    states: List<AddonRuntimeState>,
  ): KitsuMetaResolution? {
    resolvedIdsCache[anime.id]?.let { return it }

    val titles =
      listOfNotNull(anime.titleEnglish, anime.titleRomaji, anime.titleNative)
        .map { it.trim() }
        .filter { it.isNotBlank() }
        .distinct()
    if (titles.isEmpty()) return null

    var resolved: KitsuMetaResolution? = null
    val kitsuSlot =
      states.firstOrNull { it.definition.slotId == PreconnectedAddonDefaults.SLOT_KITSU && it.config.enabled }
    if (kitsuSlot != null) {
      resolved = client.resolveKitsuAndImdb(kitsuSlot.config.manifestUrl, titles)
    }

    if (resolved?.imdbId == null) {
      val tmdbSlot =
        states.firstOrNull { it.definition.slotId == PreconnectedAddonDefaults.SLOT_TMDB && it.config.enabled }
      if (tmdbSlot != null) {
        val isMovie = anime.format.equals("MOVIE", ignoreCase = true)
        val tmdbImdb = client.resolveImdbViaTmdb(tmdbSlot.config.manifestUrl, titles, isMovie)
        if (tmdbImdb != null) {
          resolved =
            (resolved ?: KitsuMetaResolution(title = titles.first())).copy(imdbId = tmdbImdb)
        }
      }
    }

    if (resolved != null) {
      resolvedIdsCache[anime.id] = resolved
    }
    return resolved
  }

  private fun pickMediaIdForSlot(
    slot: AddonRuntimeState,
    ids: KitsuMetaResolution?,
    anime: AnimeEntity,
    seasonNumber: Int,
    episodeNumber: Int,
    isMovie: Boolean,
  ): Pair<String, String>? {
    val imdbId = ids?.imdbId
    val kitsuId = ids?.kitsuId
    return when (slot.definition.slotId) {
      PreconnectedAddonDefaults.SLOT_COMET -> {
        when {
          !kitsuId.isNullOrBlank() -> "anime" to "$kitsuId:$episodeNumber"
          !imdbId.isNullOrBlank() && isMovie -> "movie" to imdbId
          !imdbId.isNullOrBlank() -> "series" to "$imdbId:$seasonNumber:$episodeNumber"
          else -> null
        }
      }
      PreconnectedAddonDefaults.SLOT_MEDIAFUSION -> {
        when {
          !imdbId.isNullOrBlank() && isMovie -> "movie" to imdbId
          !imdbId.isNullOrBlank() -> "series" to "$imdbId:$seasonNumber:$episodeNumber"
          anime.malId != null -> "series" to "mal:${anime.malId}:$episodeNumber"
          else -> null
        }
      }
      else -> {
        when {
          !imdbId.isNullOrBlank() && isMovie -> "movie" to imdbId
          !imdbId.isNullOrBlank() -> "series" to "$imdbId:$seasonNumber:$episodeNumber"
          !kitsuId.isNullOrBlank() -> "anime" to "$kitsuId:$episodeNumber"
          else -> null
        }
      }
    }
  }

  // --- Admin Management Operations ---

  suspend fun updateAddonConfig(
    slotId: String,
    manifestUrl: String,
    enabled: Boolean,
    nativeAlias: String,
  ) {
    configStore?.saveAddonConfig(slotId, manifestUrl, enabled, nativeAlias)
  }

  suspend fun resetAddonToDefault(slotId: String) {
    configStore?.resetAddonToDefault(slotId)
  }

  suspend fun testSingleAddon(slotId: String): AddonRuntimeState? {
    val state = currentStates().firstOrNull { it.definition.slotId == slotId } ?: return null
    val manifestRes = client.fetchManifest(state.config.manifestUrl)
    if (manifestRes.isFailure) {
      val errMsg = manifestRes.exceptionOrNull()?.message ?: "تعذّر الوصول للإضافة"
      configStore?.recordAddonCheckResult(
        slotId = slotId,
        status = AddonHealthStatus.UNREACHABLE,
        message = errMsg,
        httpCode = null,
        latencyMs = 0L,
      )
      return currentStates().firstOrNull { it.definition.slotId == slotId }
    }

    val summary = manifestRes.getOrThrow()
    // For stream addons, probe whether live streaming returns direct links or needs Debrid config
    var finalStatus = AddonHealthStatus.ONLINE
    var finalMessage = "تم قراءة الـ Manifest بنجاح (${summary.name} v${summary.version})"
    var finalHttp = summary.httpCode
    var finalLatency = summary.latencyMs
    var requiresConfig = summary.configurationRequired

    if (state.definition.slotType == AddonSlotType.STREAM) {
      val probe =
        client.fetchStreams(
          slotId = slotId,
          manifestOrBaseUrl = state.config.manifestUrl,
          nativeAlias = state.config.nativeDisplayAlias,
          type = "series",
          stremioMediaId = "tt2560140:1:1",
        )
      finalHttp = probe.httpCode ?: summary.httpCode
      finalLatency = (summary.latencyMs + probe.latencyMs) / 2L
      when {
        probe.items.isNotEmpty() -> {
          finalStatus = AddonHealthStatus.ONLINE
          finalMessage = "متصل وجاهز — عُثر على ${probe.items.size} رابط بث مباشر"
          requiresConfig = false
        }
        probe.needsConfig || probe.httpCode == 401 || probe.httpCode == 403 -> {
          finalStatus = AddonHealthStatus.NEEDS_CONFIG
          finalMessage = "الخادم متصل ولكن يتطلب رابط Manifest مهيأ بخدمة Debrid (${probe.statusMessageAr})"
          requiresConfig = true
        }
        else -> {
          finalStatus = AddonHealthStatus.ONLINE
          finalMessage = "Manifest متصل (لا توجد روابط مباشرة في الاختبار المبدئي بدون Debrid)"
          requiresConfig = summary.configurable
        }
      }
    }

    configStore?.recordAddonCheckResult(
      slotId = slotId,
      status = finalStatus,
      message = finalMessage,
      httpCode = finalHttp,
      latencyMs = finalLatency,
      detectedName = summary.name,
      detectedVersion = summary.version,
      resourcesCsv = summary.resources.joinToString(", "),
      requiresConfigHint = requiresConfig,
    )
    return currentStates().firstOrNull { it.definition.slotId == slotId }
  }

  suspend fun testAllAddons(): List<AddonRuntimeState> {
    coroutineScope {
      PreconnectedAddonDefaults.ALL.map { def ->
        async { testSingleAddon(def.slotId) }
      }.awaitAll()
    }
    return currentStates()
  }

  suspend fun runLiveLookupDiagnostic(sampleTitle: String = "Attack on Titan"): AddonLiveTestReport {
    val states = currentStates()
    val kitsuSlot = states.firstOrNull { it.definition.slotId == PreconnectedAddonDefaults.SLOT_KITSU }
    val tmdbSlot = states.firstOrNull { it.definition.slotId == PreconnectedAddonDefaults.SLOT_TMDB }
    val subsSlot = states.firstOrNull { it.definition.slotId == PreconnectedAddonDefaults.SLOT_OPENSUBTITLES }

    val kitsuRes =
      kitsuSlot?.let {
        client.resolveKitsuAndImdb(it.config.manifestUrl, listOf(sampleTitle))
      }
    val imdbId =
      kitsuRes?.imdbId
        ?: tmdbSlot?.let { client.resolveImdbViaTmdb(it.config.manifestUrl, listOf(sampleTitle), false) }

    val subs =
      if (imdbId != null && subsSlot != null) {
        client.fetchSubtitles(subsSlot.config.manifestUrl, imdbId, 1, 1, false, "AR")
      } else {
        emptyList()
      }

    var directCount = 0
    var torrentOnlyCount = 0
    if (imdbId != null) {
      val streamSlots = states.filter { it.definition.slotType == AddonSlotType.STREAM && it.config.enabled }
      for (slot in streamSlots) {
        val outcome =
          client.fetchStreams(
            slotId = slot.definition.slotId,
            manifestOrBaseUrl = slot.config.manifestUrl,
            nativeAlias = slot.config.nativeDisplayAlias,
            type = "series",
            stremioMediaId = "$imdbId:1:1",
          )
        directCount += outcome.items.size
        torrentOnlyCount += outcome.infoHashOnlyCount
      }
    }

    val summary =
      buildString {
        append("اختبار «$sampleTitle»: ")
        append("Kitsu=${kitsuRes?.kitsuId ?: "—"}، IMDb=${imdbId ?: "—"}، ")
        append("الترجمات=${subs.size}، ")
        append("بث مباشر=$directCount")
        if (torrentOnlyCount > 0) append(" (روابط P2P تحتاج Debrid=$torrentOnlyCount)")
      }

    return AddonLiveTestReport(
      testedTitle = sampleTitle,
      kitsuId = kitsuRes?.kitsuId,
      imdbId = imdbId,
      directStreamsCount = directCount,
      torrentOnlyCount = torrentOnlyCount,
      subtitlesCount = subs.size,
      summaryMessageAr = summary,
    )
  }

  companion object {
    const val PROVIDER_ID = "animora_native_stream"
  }
}
