package com.example.core.provider.animedoc

import com.example.core.network.ConnectivityObserver
import com.example.core.player.ResolvedVideoSource
import com.example.core.player.VideoProvider
import com.example.core.provider.anivexa.AnivexaOriginValidator
import com.example.data.local.AnimeDao
import com.example.data.local.SourceStatus
import com.example.data.local.SourceType
import com.example.data.local.VideoSourceEntity
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf

/**
 * Isolated VideoProvider adapter for AnimeDoc API v2 routed exclusively via a secure backend proxy.
 *
 * Guarantees:
 * - Never embeds or accepts `ANIMEDOC_API_KEY` on Android.
 * - Never passes AniList IDs as AnimeDoc `subjectId` or `detailPath`; always resolves via explicit [AnimeDocMappingStore].
 * - Never routes free-plan ExoPlayer streams through Stream Proxy (`/stream-file/`).
 * - Never auto-fires endpoints on app startup (respects the 20 req/day free quota).
 * - Cleanly returns `emptyList()` on unmapped titles, VIP-locks, quota limits, or errors so Anivexa fallback takes over.
 */
class AnimeDocVideoProvider(
  val client: AnimeDocClient,
  val mappingStore: AnimeDocMappingStore,
  private val animeDao: AnimeDao? = null,
  private val configStore: AnimeDocConfigStore? = null,
  private val connectivityObserver: ConnectivityObserver? = null,
  private val defaultBackendProxyUrl: String = "",
  private val isOnlineProvider: (() -> Boolean)? = null,
) : VideoProvider {

  override val providerId: String = PROVIDER_ID

  override val displayName: String = "AnimeDoc"

  override val supportedFormats: Set<SourceType> =
    setOf(SourceType.DIRECT_MP4, SourceType.HLS_M3U8, SourceType.DASH_MPD)

  private val runtimeSourceMeta = ConcurrentHashMap<String, AnimeDocMediaSourcesRequest>()

  @Volatile
  private var latestPrefsSnapshot: AnimeDocLocalPrefs = AnimeDocLocalPrefs()

  val diagnosticsFlow = client.diagnosticsFlow

  val snapshotFlow: Flow<AnimeDocProviderSnapshot> =
    combine(
      configStore?.animeDocConfig ?: flowOf(AnimeDocLocalPrefs()),
      client.diagnosticsFlow,
      mappingStore.mappingsFlow,
    ) { prefs, diag, mappings ->
      latestPrefsSnapshot = prefs
      client.hydrateQuotaFromPrefs(prefs)
      val effectiveUrl = resolveEffectiveBackendUrl(prefs)
      val validation =
        if (effectiveUrl.isBlank()) {
          com.example.core.provider.anivexa.AnivexaOriginValidation(
            isValid = false,
            errorAr = "لم يُضبط رابط Supabase Edge Function أو الخادم الوسيط الآمن بعد.",
          )
        } else {
          AnivexaOriginValidator.validateOrigin(effectiveUrl, prefs.allowLocalDevOrigin)
        }
      AnimeDocProviderSnapshot(
        prefs = prefs,
        isBackendUrlValid = validation.isValid,
        backendValidationMessageAr = validation.errorAr ?: validation.warningAr,
        effectiveBackendUrl = effectiveUrl,
        diagnostics = diag,
        mappingsCount = mappings.size,
      )
    }

  fun resolveEffectiveBackendUrl(prefs: AnimeDocLocalPrefs = latestPrefsSnapshot): String =
    prefs.backendUrl.trim().trimEnd('/').ifBlank { defaultBackendProxyUrl.trim().trimEnd('/') }

  private suspend fun currentPrefs(): AnimeDocLocalPrefs =
    (configStore?.animeDocConfig?.first() ?: AnimeDocLocalPrefs()).also {
      latestPrefsSnapshot = it
      client.hydrateQuotaFromPrefs(it)
    }

  private fun checkOnline(): Boolean =
    isOnlineProvider?.invoke() ?: connectivityObserver?.isOnline?.value ?: true

  override suspend fun resolveSources(
    animeId: Long,
    seasonNumber: Int,
    episodeNumber: Int,
  ): List<ResolvedVideoSource> =
    resolveSourcesForEpisode(
      animeId = animeId,
      seasonNumber = seasonNumber,
      episodeNumber = episodeNumber,
      allowAutoDiscoverySearch = true,
    )

  suspend fun resolveSourcesForEpisode(
    animeId: Long,
    seasonNumber: Int,
    episodeNumber: Int,
    allowAutoDiscoverySearch: Boolean = true,
  ): List<ResolvedVideoSource> {
    val prefs = currentPrefs()
    if (!prefs.enabled || !checkOnline()) return emptyList()
    val effectiveUrl = resolveEffectiveBackendUrl(prefs)
    if (effectiveUrl.isBlank()) return emptyList()
    val originCheck = AnivexaOriginValidator.validateOrigin(effectiveUrl, prefs.allowLocalDevOrigin)
    if (!originCheck.isValid) return emptyList()

    client.recordContextAnimeId(animeId)

    val mapping =
      resolveOrDiscoverMapping(
        animeId = animeId,
        allowNetworkSearch = allowAutoDiscoverySearch,
      ) ?: return emptyList()

    val mediaResult =
      client.fetchMediaSources(
        backendUrl = originCheck.normalizedOrigin,
        allowLocalDevOrigin = prefs.allowLocalDevOrigin,
        request =
          AnimeDocMediaSourcesRequest(
            detailPath = mapping.detailPath,
            subjectId = mapping.subjectId,
            season = seasonNumber.coerceAtLeast(1),
            episode = episodeNumber.coerceAtLeast(1),
          ),
        mediaCacheTtlMinutes = prefs.mediaSourcesCacheTtlMinutes,
        forceRefresh = false,
        verifyReachability = false,
      )

    if (mediaResult !is AnimeDocCallResult.Success) {
      return emptyList()
    }

    val mediaData = mediaResult.data
    val playable = mediaData.playableDirectCandidates
    if (playable.isEmpty()) return emptyList()

    return playable.mapIndexed { idx, cand ->
      val sourceId =
        "animedoc_${mapping.subjectId}_s${seasonNumber}_e${episodeNumber}_$idx"
      runtimeSourceMeta[sourceId] =
        AnimeDocMediaSourcesRequest(
          detailPath = mapping.detailPath,
          subjectId = mapping.subjectId,
          season = seasonNumber,
          episode = episodeNumber,
        )
      val subSummary =
        mediaData.subtitles.firstOrNull()?.language?.uppercase() ?: "OFF"
      val entity =
        VideoSourceEntity(
          id = sourceId,
          animeId = animeId,
          seasonNumber = seasonNumber,
          episodeNumber = episodeNumber,
          sourceName = "AnimeDoc • ${cand.qualityLabel}",
          sourceType = (cand.sourceType ?: SourceType.DIRECT_MP4).name,
          url = cand.url,
          language = "JP",
          subtitleLanguage = subSummary,
          quality = cand.qualityLabel,
          status = SourceStatus.ACTIVE.name,
          priorityOrder = 20 + idx,
          isPrimary = false,
          providerId = PROVIDER_ID,
        )
      ResolvedVideoSource(
        source = entity,
        playbackUri = cand.url,
        isLocalOffline = false,
        providerId = PROVIDER_ID,
        providerDisplayName = "AnimeDoc (${cand.qualityLabel})",
        externalSubtitles = mediaData.subtitles,
        playbackHeaders = cand.headers,
        explicitMimeType = cand.mimeType,
      )
    }
  }

  suspend fun resolveOrDiscoverMapping(
    animeId: Long,
    allowNetworkSearch: Boolean,
    explicitTitles: List<String> = emptyList(),
    explicitYear: Int? = null,
  ): AnimeDocMapping? {
    mappingStore.getMapping(animeId)?.let { existing ->
      if (existing.isValid()) return existing
    }
    if (!allowNetworkSearch) return null

    val prefs = currentPrefs()
    if (!prefs.enabled || !checkOnline()) return null
    val effectiveUrl = resolveEffectiveBackendUrl(prefs)
    val originCheck = AnivexaOriginValidator.validateOrigin(effectiveUrl, prefs.allowLocalDevOrigin)
    if (!originCheck.isValid) return null

    val localAnime = animeDao?.getAnimeById(animeId)
    val candidateTitles =
      (explicitTitles + listOfNotNull(localAnime?.titleEnglish, localAnime?.titleRomaji, localAnime?.titleNative))
        .map { it.trim() }
        .filter { it.length >= 2 }
        .distinct()
    val searchKeyword =
      candidateTitles.firstOrNull { it.any { ch -> ch in 'a'..'z' || ch in 'A'..'Z' } }
        ?: candidateTitles.firstOrNull()
    if (searchKeyword.isNullOrBlank()) {
      mappingStore.markUnmapped(animeId, "لا يوجد عنوان صالح للبحث في AnimeDoc")
      return null
    }

    val searchRes =
      client.search(
        backendUrl = originCheck.normalizedOrigin,
        allowLocalDevOrigin = prefs.allowLocalDevOrigin,
        request = AnimeDocSearchRequest(keyword = searchKeyword, page = 1, perPage = 8),
        catalogTtlMinutes = prefs.catalogCacheTtlMinutes,
      )

    if (searchRes !is AnimeDocCallResult.Success) {
      val msg = (searchRes as? AnimeDocCallResult.Failure)?.safeMessage ?: "فشل بحث AnimeDoc"
      mappingStore.markUnmapped(animeId, msg)
      return null
    }

    val targetYear = explicitYear ?: localAnime?.seasonYear
    val scored =
      searchRes.data.subjects
        .map { subj ->
          subj to AnimeDocMappingStore.scoreCandidateMatch(candidateTitles, targetYear, subj)
        }
        .sortedByDescending { it.second }

    val bestPair = scored.firstOrNull()
    if (bestPair == null || bestPair.second < AnimeDocMappingStore.MIN_AUTO_MAP_CONFIDENCE) {
      mappingStore.markUnmapped(
        animeId,
        "لم يُعثر على مطابقة موثوقة في AnimeDoc لعنوان «$searchKeyword» — التحويل إلى Anivexa",
      )
      return null
    }

    val bestSubj = bestPair.first
    val mapping =
      AnimeDocMapping(
        anilistId = animeId,
        animeTitle = searchKeyword,
        subjectId = bestSubj.subjectId,
        detailPath = bestSubj.detailPath,
        matchedTitle = bestSubj.title,
        confidenceScore = bestPair.second,
        mappedAtMs = System.currentTimeMillis(),
        seasonCountHint = bestSubj.totalSeasons,
      )
    return if (mappingStore.saveMapping(mapping)) mapping else null
  }

  suspend fun fetchMappedAnimeDetail(
    animeId: Long,
    allowDiscoverySearch: Boolean,
    explicitTitles: List<String> = emptyList(),
    explicitYear: Int? = null,
    forceRefresh: Boolean = false,
  ): AnimeDocCallResult<AnimeDocDetailData> {
    val prefs = currentPrefs()
    val effectiveUrl = resolveEffectiveBackendUrl(prefs)
    val originCheck = AnivexaOriginValidator.validateOrigin(effectiveUrl, prefs.allowLocalDevOrigin)
    if (!prefs.enabled || !originCheck.isValid) {
      return AnimeDocCallResult.Failure(
        status = AnimeDocRequestStatus.BACKEND_UNREACHABLE,
        safeMessage = originCheck.errorAr ?: "وحدة AnimeDoc معطّلة أو غير مضبوطة.",
      )
    }

    val mapping =
      resolveOrDiscoverMapping(
        animeId = animeId,
        allowNetworkSearch = allowDiscoverySearch,
        explicitTitles = explicitTitles,
        explicitYear = explicitYear,
      )
        ?: return AnimeDocCallResult.Failure(
          status = AnimeDocRequestStatus.NO_MAPPING,
          safeMessage = mappingStore.getUnmappedNote(animeId)?.first
            ?: "تعذّر ربط هذا العمل بسجل AnimeDoc.",
        )

    return client.fetchDetail(
      backendUrl = originCheck.normalizedOrigin,
      allowLocalDevOrigin = prefs.allowLocalDevOrigin,
      request = AnimeDocDetailRequest(detailPath = mapping.detailPath),
      catalogTtlMinutes = prefs.catalogCacheTtlMinutes,
      forceRefresh = forceRefresh,
    )
  }

  fun recordRuntimePlaybackOutcome(
    sourceId: String,
    success: Boolean,
    safeError: String? = null,
    errorCodeName: String? = null,
    activeSourceName: String? = null,
  ) {
    if (!sourceId.startsWith("animedoc_")) return
    client.markDevicePlaybackOutcome(
      success = success,
      errorMessage = safeError,
      errorCodeName = errorCodeName,
      activeSourceName = activeSourceName ?: sourceId,
    )
  }

  fun recordRuntimePlayerLifecycle(
    sourceId: String?,
    state: String,
    activeSourceName: String? = null,
    bufferingStartedAtMs: Long? = null,
    playerReadyAtMs: Long? = null,
    errorCodeName: String? = null,
    safeError: String? = null,
  ) {
    if (sourceId == null || !sourceId.startsWith("animedoc_")) return
    client.markPlayerLifecycleState(
      state = state,
      activeSourceName = activeSourceName ?: sourceId,
      bufferingStartedAtMs = bufferingStartedAtMs,
      playerReadyAtMs = playerReadyAtMs,
      errorCodeName = errorCodeName,
      safeErrorMessage = safeError,
    )
  }

  suspend fun runBackendStatusCheck(): AnimeDocCallResult<Boolean> {
    val prefs = currentPrefs()
    val effectiveUrl = resolveEffectiveBackendUrl(prefs)
    val startMs = System.currentTimeMillis()
    if (effectiveUrl.isBlank()) {
      val msg = "أدخل رابط الخادم الوسيط (Edge Function) أولاً."
      configStore?.recordAnimeDocCheckResult(
        checkedAtMs = startMs,
        status = AnimeDocRequestStatus.BACKEND_UNREACHABLE.name,
        diagnosticMessageAr = msg,
        httpStatus = null,
        latencyMs = 0L,
      )
      return AnimeDocCallResult.Failure(
        status = AnimeDocRequestStatus.BACKEND_UNREACHABLE,
        safeMessage = msg,
      )
    }
    val res = client.checkBackendStatus(effectiveUrl, prefs.allowLocalDevOrigin)
    when (res) {
      is AnimeDocCallResult.Success ->
        configStore?.recordAnimeDocCheckResult(
          checkedAtMs = System.currentTimeMillis(),
          status = AnimeDocRequestStatus.SUCCESS.name,
          diagnosticMessageAr = "الخادم الوسيط متصل و ANIMEDOC_API_KEY مهيأ على الخادم.",
          httpStatus = res.httpStatus,
          latencyMs = res.latencyMs,
        )
      is AnimeDocCallResult.Failure ->
        configStore?.recordAnimeDocCheckResult(
          checkedAtMs = System.currentTimeMillis(),
          status = res.status.name,
          diagnosticMessageAr = res.safeMessage,
          httpStatus = res.httpStatus,
          latencyMs = res.latencyMs,
        )
    }
    return res
  }

  suspend fun adminTestSearch(keyword: String, subjectType: Int? = null): AnimeDocCallResult<AnimeDocCatalogData> {
    val prefs = currentPrefs()
    return client.search(
      backendUrl = resolveEffectiveBackendUrl(prefs),
      allowLocalDevOrigin = prefs.allowLocalDevOrigin,
      request = AnimeDocSearchRequest(keyword = keyword, page = 1, perPage = 8, subjectType = subjectType),
      catalogTtlMinutes = prefs.catalogCacheTtlMinutes,
      forceRefresh = false,
    )
  }

  suspend fun adminTestDetail(detailPath: String): AnimeDocCallResult<AnimeDocDetailData> {
    val prefs = currentPrefs()
    return client.fetchDetail(
      backendUrl = resolveEffectiveBackendUrl(prefs),
      allowLocalDevOrigin = prefs.allowLocalDevOrigin,
      request = AnimeDocDetailRequest(detailPath = detailPath),
      catalogTtlMinutes = prefs.catalogCacheTtlMinutes,
      forceRefresh = false,
    )
  }

  suspend fun adminTestMediaSources(
    detailPath: String,
    subjectId: String,
    season: Int,
    episode: Int,
  ): AnimeDocCallResult<AnimeDocMediaSourcesData> {
    val prefs = currentPrefs()
    return client.fetchMediaSources(
      backendUrl = resolveEffectiveBackendUrl(prefs),
      allowLocalDevOrigin = prefs.allowLocalDevOrigin,
      request =
        AnimeDocMediaSourcesRequest(
          detailPath = detailPath,
          subjectId = subjectId,
          season = season,
          episode = episode,
        ),
      mediaCacheTtlMinutes = prefs.mediaSourcesCacheTtlMinutes,
      forceRefresh = false,
      verifyReachability = true,
    )
  }

  suspend fun setEnabled(enabled: Boolean) {
    configStore?.setAnimeDocEnabled(enabled)
    currentPrefs()
  }

  suspend fun setBackendUrl(url: String) {
    client.clearCaches()
    configStore?.setAnimeDocBackendUrl(url)
    currentPrefs()
  }

  suspend fun setAllowLocalDevOrigin(allow: Boolean) {
    client.clearCaches()
    configStore?.setAnimeDocAllowLocalDevOrigin(allow)
    currentPrefs()
  }

  suspend fun setMediaCacheTtlMinutes(minutes: Long) {
    configStore?.setAnimeDocMediaCacheTtlMinutes(minutes)
    currentPrefs()
  }

  companion object {
    const val PROVIDER_ID = "animedoc"
  }
}
