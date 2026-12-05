package com.example.core.provider.anivexa

import com.example.core.network.ConnectivityObserver
import com.example.core.player.ResolvedVideoSource
import com.example.core.player.VideoProvider
import com.example.data.local.SourceStatus
import com.example.data.local.SourceType
import com.example.data.local.VideoSourceEntity
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update

/**
 * Isolated, optional VideoProvider adapter for Anivexa API servers.
 *
 * Design guarantees:
 * 1. Defaults to `https://anivexa-api-lmg8.onrender.com` with 60s timeout (editable/disableable in Admin).
 * 2. When disabled or invalidly configured, [resolveSources] immediately returns emptyList()
 *    with zero outbound network requests, leaving AniList/Jikan, Room, Supabase, and official embeds untouched.
 * 3. Strictly keeps external provider episode IDs (`providerEpisodeId`) independent of Room `EpisodeEntity.id`.
 * 4. Never bypasses DRM/CAPTCHAs/anti-bot protection or fabricates playback success.
 */
class AnivexaVideoProvider(
  private val client: AnivexaClient,
  private val configStore: AnivexaConfigStore? = null,
  private val connectivityObserver: ConnectivityObserver? = null,
  private val isOnlineProvider: (() -> Boolean)? = null,
) : VideoProvider {

  override val providerId: String = PROVIDER_ID

  override val displayName: String = "Anivexa"

  override val supportedFormats: Set<SourceType> =
    setOf(SourceType.DIRECT_MP4, SourceType.HLS_M3U8, SourceType.DASH_MPD, SourceType.OFFICIAL_EMBED)

  private val _healthRecords = MutableStateFlow<List<AnivexaHealthCheckRecord>>(emptyList())
  val healthRecordsFlow: StateFlow<List<AnivexaHealthCheckRecord>> = _healthRecords.asStateFlow()

  private val runtimeWatchSourceMeta = mutableMapOf<String, Pair<AnivexaWatchSource, Long>>()

  @Volatile
  private var latestPrefsSnapshot: AnivexaLocalPrefs = AnivexaLocalPrefs()

  val snapshotFlow: Flow<AnivexaProviderSnapshot> =
    (configStore?.anivexaConfig ?: flowOf(AnivexaLocalPrefs())).map { prefs ->
      latestPrefsSnapshot = prefs
      val validation =
        if (prefs.baseUrl.isBlank()) {
          AnivexaOriginValidation(isValid = false, errorAr = null)
        } else {
          AnivexaOriginValidator.validateOrigin(prefs.baseUrl, prefs.allowLocalDevOrigin)
        }
      val effectiveProviders =
        prefs.selectedProviders
          .map { it.trim().lowercase() }
          .filter { it in ANIVEXA_PROVIDER_KEYS }
          .ifEmpty { ANIVEXA_PROVIDERS.map { it.key } }
      AnivexaProviderSnapshot(
        prefs = prefs,
        isOriginValid = validation.isValid,
        originValidationMessageAr = validation.errorAr ?: validation.warningAr,
        effectiveProviders = effectiveProviders,
        cooldownRemainingSec = client.cooldownRemainingSeconds(),
      )
    }

  fun latestPrefsOrDefault(): AnivexaLocalPrefs = latestPrefsSnapshot

  private suspend fun currentPrefs(): AnivexaLocalPrefs =
    (configStore?.anivexaConfig?.first() ?: AnivexaLocalPrefs()).also {
      latestPrefsSnapshot = it
    }

  private fun checkOnline(): Boolean =
    isOnlineProvider?.invoke() ?: connectivityObserver?.isOnline?.value ?: true

  override suspend fun resolveSources(
    animeId: Long,
    seasonNumber: Int,
    episodeNumber: Int,
  ): List<ResolvedVideoSource> =
    resolveSourcesForPlayback(
      animeId = animeId,
      seasonNumber = seasonNumber,
      episodeNumber = episodeNumber,
      preferredProviderKey = null,
      preferredTrack = null,
      directProviderEpisodeId = null,
    )

  suspend fun resolveSourcesForPlayback(
    animeId: Long,
    seasonNumber: Int,
    episodeNumber: Int,
    preferredProviderKey: String? = null,
    preferredTrack: String? = null,
    directProviderEpisodeId: String? = null,
  ): List<ResolvedVideoSource> {
    val prefs = currentPrefs()
    if (!prefs.enabled || prefs.baseUrl.isBlank()) return emptyList()
    val originCheck = AnivexaOriginValidator.validateOrigin(prefs.baseUrl, prefs.allowLocalDevOrigin)
    if (!originCheck.isValid) return emptyList()

    val cleanPreferredProvider = preferredProviderKey?.trim()?.lowercase()?.takeIf { it in ANIVEXA_PROVIDER_KEYS }

    val online = checkOnline()
    val resolved = mutableListOf<ResolvedVideoSource>()

    // Fast path when caller already knows exact provider + providerEpisodeId from Detail screen
    if (cleanPreferredProvider != null && !directProviderEpisodeId.isNullOrBlank()) {
      val tracksToTry =
        when (preferredTrack?.lowercase()) {
          "dub" -> listOf("dub", "sub")
          "sub" -> listOf("sub", "dub")
          else -> listOf("sub")
        }
      for (track in tracksToTry) {
        val watch =
          client.fetchWatchSources(
            baseOrigin = originCheck.normalizedOrigin,
            allowLocalDevOrigin = prefs.allowLocalDevOrigin,
            providerKey = cleanPreferredProvider,
            anilistId = animeId,
            track = track,
            providerEpisodeId = directProviderEpisodeId,
            isOnline = online,
            timeoutSecondsOverride = prefs.timeoutSeconds,
          )
        collectWatchSources(
          watch = watch,
          animeId = animeId,
          seasonNumber = seasonNumber,
          episodeNumber = episodeNumber,
          providerKey = cleanPreferredProvider,
          track = track,
          priorityBase = 10,
          out = resolved,
        )
        if (resolved.any { it.source.sourceType != SourceType.OFFICIAL_EMBED.name }) break
      }
      if (resolved.any { it.source.sourceType != SourceType.OFFICIAL_EMBED.name }) {
        return resolved.distinctBy { it.playbackUri }
      }
    }

    val aggregate =
      if (cleanPreferredProvider != null) {
        val single =
          client.fetchSingleProviderEpisodes(
            baseOrigin = originCheck.normalizedOrigin,
            allowLocalDevOrigin = prefs.allowLocalDevOrigin,
            anilistId = animeId,
            providerKey = cleanPreferredProvider,
            strictAniListMapping = prefs.strictAniListMapping,
            isOnline = online,
            timeoutSecondsOverride = prefs.timeoutSeconds,
          )
        if (single.episodes.isNotEmpty()) {
          AnivexaAggregateEpisodesResult(
            anilistId = animeId,
            providerResults = mapOf(cleanPreferredProvider to single),
            episodes = single.episodes,
          )
        } else {
          client.fetchEpisodesByProvider(
            baseOrigin = originCheck.normalizedOrigin,
            allowLocalDevOrigin = prefs.allowLocalDevOrigin,
            anilistId = animeId,
            selectedProviders = prefs.selectedProviders,
            strictAniListMapping = prefs.strictAniListMapping,
            isOnline = online,
            timeoutSecondsOverride = prefs.timeoutSeconds,
            preferredProviderFirst = cleanPreferredProvider,
          )
        }
      } else {
        client.fetchEpisodesByProvider(
          baseOrigin = originCheck.normalizedOrigin,
          allowLocalDevOrigin = prefs.allowLocalDevOrigin,
          anilistId = animeId,
          selectedProviders = prefs.selectedProviders,
          strictAniListMapping = prefs.strictAniListMapping,
          isOnline = online,
          timeoutSecondsOverride = prefs.timeoutSeconds,
        )
      }

    val providerOrder = ANIVEXA_PROVIDERS.mapIndexed { idx, p -> p.key to idx }.toMap()
    val matchingEpisodes =
      aggregate.episodes
        .filter { it.episodeNumber == episodeNumber && (!it.isSpecialOrNonInteger || episodeNumber == 0) }
        .sortedWith(
          compareBy<AnivexaNormalizedEpisode> { if (it.providerKey == cleanPreferredProvider) 0 else 1 }
            .thenBy { providerOrder[it.providerKey] ?: 999 }
            .thenBy { if (preferredTrack?.lowercase() == "dub" && it.isDubbed == true) 0 else 1 }
        )
        .distinctBy { "${it.providerKey}|${it.providerEpisodeId}" }
        .take(MAX_PROVIDERS_PER_EPISODE_LOOKUP)

    if (matchingEpisodes.isEmpty()) {
      val failedProv = aggregate.providerResults.values.firstOrNull {
        it.state == AnivexaProviderState.TIMEOUT || it.state == AnivexaProviderState.FAILED || it.state == AnivexaProviderState.UNAVAILABLE
      }
      if (failedProv != null) {
        appendHealthRecord(
          AnivexaHealthCheckRecord(
            id = "anivexa_cat_${animeId}_${episodeNumber}_${System.currentTimeMillis()}",
            checkedAtMs = System.currentTimeMillis(),
            durationMs = failedProv.durationMs,
            animeId = animeId,
            episodeNumber = episodeNumber,
            providerKey = failedProv.providerKey,
            checkType = "CATALOG_LOOKUP",
            state =
              if (failedProv.state == AnivexaProviderState.TIMEOUT) AnivexaHealthState.TIMEOUT
              else AnivexaHealthState.FAILED,
            httpStatus = failedProv.httpStatus,
            safeError = failedProv.errorMessageAr,
          )
        )
      }
      return emptyList()
    }

    for (ep in matchingEpisodes) {
      val tracksToCheck =
        buildList {
          if (preferredTrack?.lowercase() == "dub" && ep.isDubbed == true) add("dub")
          if (ep.isSubbed != false) add("sub")
          if (ep.isDubbed == true && "dub" !in this) add("dub")
        }.ifEmpty { listOf("sub") }

      for (track in tracksToCheck) {
        val watch =
          client.fetchWatchSources(
            baseOrigin = originCheck.normalizedOrigin,
            allowLocalDevOrigin = prefs.allowLocalDevOrigin,
            providerKey = ep.providerKey,
            anilistId = animeId,
            track = track,
            providerEpisodeId = ep.providerEpisodeId,
            isOnline = online,
            timeoutSecondsOverride = prefs.timeoutSeconds,
          )
        collectWatchSources(
          watch = watch,
          animeId = animeId,
          seasonNumber = seasonNumber,
          episodeNumber = episodeNumber,
          providerKey = ep.providerKey,
          track = track,
          priorityBase = if (ep.providerKey == cleanPreferredProvider) 15 else 35,
          out = resolved,
        )
        // Stop once we already collected at least 2 working native streams across providers
        val nativeCount = resolved.count { it.source.sourceType != SourceType.OFFICIAL_EMBED.name }
        if (nativeCount >= 2 && ep.providerKey != cleanPreferredProvider) {
          break
        }
      }
      val nativeCount = resolved.count { it.source.sourceType != SourceType.OFFICIAL_EMBED.name }
      if (nativeCount >= 2 && cleanPreferredProvider == null) break
    }
    return resolved.distinctBy { it.source.url to it.source.providerId }
  }

  private fun collectWatchSources(
    watch: AnivexaWatchResult,
    animeId: Long,
    seasonNumber: Int,
    episodeNumber: Int,
    providerKey: String,
    track: String,
    priorityBase: Int,
    out: MutableList<ResolvedVideoSource>,
  ) {
    when (watch) {
      is AnivexaWatchResult.Success -> {
        watch.sources.forEachIndexed { index, ws ->
          if (ws.isSupported && ws.isActive && ws.sourceType != null) {
            val syntheticId =
              "anivexa_${ws.providerKey}_${animeId}_s${seasonNumber}_e${episodeNumber}_${track}_$index"
            runtimeWatchSourceMeta[syntheticId] = ws to animeId
            val trackLabel = if (track == "dub") "DUB" else "SUB"
            val externalSubs =
              ws.subtitles.map { sub ->
                val cleanSubUrl = sub.url.substringBefore('?').lowercase()
                val mime =
                  when {
                    cleanSubUrl.endsWith(".srt") -> "application/x-subrip"
                    cleanSubUrl.endsWith(".ass") || cleanSubUrl.endsWith(".ssa") -> "text/x-ssa"
                    else -> "text/vtt"
                  }
                com.example.core.player.ExternalSubtitleTrack(
                  url = sub.url,
                  language = sub.language,
                  label = sub.label,
                  mimeType = mime,
                )
              }
            val subLangSummary =
              externalSubs.firstOrNull()?.language?.uppercase()
                ?: if (track == "dub") "OFF" else "EN"
            val entity =
              VideoSourceEntity(
                id = syntheticId,
                animeId = animeId,
                seasonNumber = seasonNumber,
                episodeNumber = episodeNumber,
                sourceName = "Anivexa (${anivexaProviderDisplayName(ws.providerKey)} • $trackLabel)",
                sourceType = ws.sourceType.name,
                url = ws.url,
                language = if (track == "dub") "DUB" else "JP",
                subtitleLanguage = subLangSummary,
                quality = ws.quality,
                status = SourceStatus.ACTIVE.name,
                priorityOrder = priorityBase + out.size,
                isPrimary = priorityBase <= 15 && index == 0 && ws.sourceType != SourceType.OFFICIAL_EMBED,
                providerId = PROVIDER_ID,
                availableSubtitlesCsv = externalSubs.joinToString(",") { it.language.uppercase() },
              )
            out.add(
              ResolvedVideoSource(
                source = entity,
                playbackUri = ws.url,
                isLocalOffline = false,
                providerId = PROVIDER_ID,
                providerDisplayName = "Anivexa • ${anivexaProviderDisplayName(ws.providerKey)}",
                externalSubtitles = externalSubs,
                playbackHeaders = ws.headers,
              )
            )
          } else {
            appendHealthRecord(
              AnivexaHealthCheckRecord(
                id = "anivexa_unsup_${providerKey}_${System.currentTimeMillis()}",
                checkedAtMs = System.currentTimeMillis(),
                durationMs = watch.durationMs,
                animeId = animeId,
                episodeNumber = episodeNumber,
                providerKey = providerKey,
                checkType = "STREAM_CLASSIFY",
                state = AnivexaHealthState.UNSUPPORTED,
                safeError = ws.unsupportedReasonAr ?: AnivexaHealthState.UNSUPPORTED.labelAr,
              )
            )
          }
        }
      }
      is AnivexaWatchResult.Failure -> {
        appendHealthRecord(
          AnivexaHealthCheckRecord(
            id = "anivexa_wf_${providerKey}_${System.currentTimeMillis()}",
            checkedAtMs = System.currentTimeMillis(),
            durationMs = watch.durationMs,
            animeId = animeId,
            episodeNumber = episodeNumber,
            providerKey = providerKey,
            checkType = "WATCH_LOOKUP",
            state = watch.state,
            httpStatus = watch.httpStatus,
            safeError = watch.safeMessageAr,
          )
        )
      }
    }
  }

  suspend fun fetchMappings(anilistId: Long): AnivexaIdMapping? {
    val prefs = currentPrefs()
    if (!prefs.enabled || prefs.baseUrl.isBlank()) return null
    return client.fetchMappings(
      baseOrigin = prefs.baseUrl,
      allowLocalDevOrigin = prefs.allowLocalDevOrigin,
      anilistId = anilistId,
      timeoutSecondsOverride = prefs.timeoutSeconds,
    )
  }

  suspend fun fetchCatalogForAnime(
    anilistId: Long,
    forceRefresh: Boolean = false,
    onSlowColdStart: (() -> Unit)? = null,
  ): AnivexaCatalogResult? {
    val prefs = currentPrefs()
    if (!prefs.enabled || prefs.baseUrl.isBlank()) return null
    return client.fetchEpisodes(
      baseOrigin = prefs.baseUrl,
      allowLocalDevOrigin = prefs.allowLocalDevOrigin,
      anilistId = anilistId,
      selectedProviders = prefs.selectedProviders,
      strictAniListMapping = prefs.strictAniListMapping,
      isOnline = checkOnline(),
      forceRefresh = forceRefresh,
      timeoutSecondsOverride = prefs.timeoutSeconds,
      onSlowColdStart = onSlowColdStart,
    )
  }

  suspend fun fetchAggregateCatalogForAnime(
    anilistId: Long,
    forceRefresh: Boolean = false,
    preferredProviderFirst: String? = null,
    onSlowColdStart: (() -> Unit)? = null,
    onProgress: ((AnivexaAggregateEpisodesResult) -> Unit)? = null,
  ): AnivexaAggregateEpisodesResult? {
    val prefs = currentPrefs()
    if (!prefs.enabled || prefs.baseUrl.isBlank()) return null
    return client.fetchEpisodesByProvider(
      baseOrigin = prefs.baseUrl,
      allowLocalDevOrigin = prefs.allowLocalDevOrigin,
      anilistId = anilistId,
      selectedProviders = prefs.selectedProviders,
      strictAniListMapping = prefs.strictAniListMapping,
      isOnline = checkOnline(),
      forceRefresh = forceRefresh,
      timeoutSecondsOverride = prefs.timeoutSeconds,
      preferredProviderFirst = preferredProviderFirst,
      onSlowColdStart = onSlowColdStart,
      onProgress = onProgress,
    )
  }

  suspend fun fetchSingleProviderCatalogForAnime(
    anilistId: Long,
    providerKey: String,
    forceRefresh: Boolean = false,
    onSlowColdStart: (() -> Unit)? = null,
  ): AnivexaProviderResult? {
    val prefs = currentPrefs()
    if (!prefs.enabled || prefs.baseUrl.isBlank()) return null
    return client.fetchSingleProviderEpisodes(
      baseOrigin = prefs.baseUrl,
      allowLocalDevOrigin = prefs.allowLocalDevOrigin,
      anilistId = anilistId,
      providerKey = providerKey,
      strictAniListMapping = prefs.strictAniListMapping,
      isOnline = checkOnline(),
      forceRefresh = forceRefresh,
      timeoutSecondsOverride = prefs.timeoutSeconds,
      onSlowColdStart = onSlowColdStart,
    )
  }

  suspend fun runOriginHealthCheck(testAnilistId: Long = 1L): AnivexaHealthCheckRecord {
    val prefs = currentPrefs()
    if (prefs.baseUrl.isBlank()) {
      val rec =
        AnivexaHealthCheckRecord(
          id = "anivexa_origin_${System.currentTimeMillis()}",
          checkedAtMs = System.currentTimeMillis(),
          durationMs = 0L,
          animeId = testAnilistId,
          episodeNumber = null,
          providerKey = "anivexa_api",
          checkType = "ORIGIN_PROBE",
          state = AnivexaHealthState.NOT_TESTED,
          safeError = "أدخل عنوان خادم Anivexa أولاً قبل الفحص.",
        )
      appendHealthRecord(rec)
      configStore?.recordAnivexaCheckResult(
        checkedAtMs = rec.checkedAtMs,
        state = rec.state.name,
        diagnosticMessageAr = rec.safeError.orEmpty(),
        durationMs = 0L,
      )
      return rec
    }

    val record =
      try {
        client.probeOrigin(
          baseOrigin = prefs.baseUrl,
          allowLocalDevOrigin = prefs.allowLocalDevOrigin,
          testAnilistId = testAnilistId,
          timeoutSecondsOverride = prefs.timeoutSeconds,
        )
      } catch (ce: CancellationException) {
        throw ce
      }
    appendHealthRecord(record)
    configStore?.recordAnivexaCheckResult(
      checkedAtMs = record.checkedAtMs,
      state = record.state.name,
      diagnosticMessageAr = record.safeError ?: record.state.labelAr,
      durationMs = record.durationMs,
    )
    currentPrefs()
    return record
  }

  suspend fun testProviderEpisodesHealth(
    animeId: Long,
    providerKey: String,
  ): AnivexaProviderResult {
    val prefs = currentPrefs()
    val startMs = System.currentTimeMillis()
    if (!prefs.enabled || prefs.baseUrl.isBlank()) {
      val disabledRes =
        AnivexaProviderResult(
          providerKey = providerKey,
          state = AnivexaProviderState.FAILED,
          errorCategory = AnivexaErrorCategory.PROVIDER_UNAVAILABLE,
          errorMessageAr = "وحدة Anivexa غير مفعّلة أو عنوان الخادم فارغ.",
        )
      appendHealthRecord(
        AnivexaHealthCheckRecord(
          id = "anivexa_ep_disabled_$startMs",
          checkedAtMs = startMs,
          durationMs = 0L,
          animeId = animeId,
          episodeNumber = null,
          providerKey = providerKey,
          checkType = "EPISODES_PROBE",
          state = AnivexaHealthState.NOT_TESTED,
          safeError = disabledRes.errorMessageAr,
        )
      )
      return disabledRes
    }

    val result =
      client.fetchSingleProviderEpisodes(
        baseOrigin = prefs.baseUrl,
        allowLocalDevOrigin = prefs.allowLocalDevOrigin,
        anilistId = animeId,
        providerKey = providerKey,
        strictAniListMapping = prefs.strictAniListMapping,
        isOnline = checkOnline(),
        forceRefresh = true,
        timeoutSecondsOverride = prefs.timeoutSeconds,
      )

    val mappedHealthState =
      when (result.state) {
        AnivexaProviderState.SUCCESS -> AnivexaHealthState.API_REACHABLE
        AnivexaProviderState.EMPTY -> AnivexaHealthState.API_REACHABLE
        AnivexaProviderState.TIMEOUT -> AnivexaHealthState.TIMEOUT
        AnivexaProviderState.UNAVAILABLE -> AnivexaHealthState.TEMPORARILY_UNAVAILABLE
        else -> AnivexaHealthState.FAILED
      }
    val summaryMsg =
      when (result.state) {
        AnivexaProviderState.SUCCESS ->
          "تم جلب ${result.episodes.size} حلقة من ${result.displayName} (واجهة الحلقات متاحة)."
        AnivexaProviderState.EMPTY ->
          "الواجهة متاحة لكن ${result.displayName} أرجع 0 حلقات للعمل #$animeId."
        else -> result.errorMessageAr ?: result.state.labelAr
      }

    appendHealthRecord(
      AnivexaHealthCheckRecord(
        id = "anivexa_ep_${providerKey}_$startMs",
        checkedAtMs = startMs,
        durationMs = result.durationMs,
        animeId = animeId,
        episodeNumber = null,
        providerKey = providerKey,
        checkType = "EPISODES_PROBE",
        state = mappedHealthState,
        httpStatus = result.httpStatus,
        safeError = summaryMsg,
      )
    )
    return result
  }

  suspend fun testProviderSourceHealth(
    animeId: Long,
    episodeNumber: Int,
    providerKey: String,
    track: String = "sub",
  ): AnivexaHealthCheckRecord {
    val prefs = currentPrefs()
    val startMs = System.currentTimeMillis()
    if (!prefs.enabled || prefs.baseUrl.isBlank()) {
      val rec =
        AnivexaHealthCheckRecord(
          id = "anivexa_disabled_$startMs",
          checkedAtMs = startMs,
          durationMs = 0L,
          animeId = animeId,
          episodeNumber = episodeNumber,
          providerKey = providerKey,
          checkType = "WATCH_PROBE",
          state = AnivexaHealthState.NOT_TESTED,
          safeError = "وحدة Anivexa غير مفعّلة أو عنوان الخادم فارغ.",
        )
      appendHealthRecord(rec)
      return rec
    }

    val epResult =
      client.fetchSingleProviderEpisodes(
        baseOrigin = prefs.baseUrl,
        allowLocalDevOrigin = prefs.allowLocalDevOrigin,
        anilistId = animeId,
        providerKey = providerKey,
        strictAniListMapping = prefs.strictAniListMapping,
        isOnline = checkOnline(),
        forceRefresh = false,
        timeoutSecondsOverride = prefs.timeoutSeconds,
      )
    if (epResult.state != AnivexaProviderState.SUCCESS && epResult.state != AnivexaProviderState.EMPTY) {
      val rec =
        AnivexaHealthCheckRecord(
          id = "anivexa_catfail_${providerKey}_$startMs",
          checkedAtMs = startMs,
          durationMs = epResult.durationMs,
          animeId = animeId,
          episodeNumber = episodeNumber,
          providerKey = providerKey,
          checkType = "WATCH_PROBE",
          state =
            if (epResult.state == AnivexaProviderState.TIMEOUT) AnivexaHealthState.TIMEOUT
            else AnivexaHealthState.FAILED,
          httpStatus = epResult.httpStatus,
          safeError = epResult.errorMessageAr,
        )
      appendHealthRecord(rec)
      return rec
    }

    val ep =
      epResult.episodes.firstOrNull {
        it.providerKey == providerKey && it.episodeNumber == episodeNumber
      } ?: epResult.episodes.firstOrNull { it.providerKey == providerKey }
    if (ep == null) {
      val rec =
        AnivexaHealthCheckRecord(
          id = "anivexa_epmiss_${providerKey}_$startMs",
          checkedAtMs = startMs,
          durationMs = epResult.durationMs,
          animeId = animeId,
          episodeNumber = episodeNumber,
          providerKey = providerKey,
          checkType = "WATCH_PROBE",
          state = AnivexaHealthState.FAILED,
          safeError = "الحلقة $episodeNumber غير متوفرة لدى $providerKey أو بها تعارض معرّف.",
        )
      appendHealthRecord(rec)
      return rec
    }

    val watch =
      client.fetchWatchSources(
        baseOrigin = prefs.baseUrl,
        allowLocalDevOrigin = prefs.allowLocalDevOrigin,
        providerKey = providerKey,
        anilistId = animeId,
        track = track,
        providerEpisodeId = ep.providerEpisodeId,
        isOnline = checkOnline(),
        timeoutSecondsOverride = prefs.timeoutSeconds,
      )
    if (watch is AnivexaWatchResult.Failure) {
      val rec =
        AnivexaHealthCheckRecord(
          id = "anivexa_wfail_${providerKey}_$startMs",
          checkedAtMs = startMs,
          durationMs = watch.durationMs,
          animeId = animeId,
          episodeNumber = episodeNumber,
          providerKey = providerKey,
          checkType = "WATCH_PROBE",
          state = watch.state,
          httpStatus = watch.httpStatus,
          safeError = watch.safeMessageAr,
        )
      appendHealthRecord(rec)
      return rec
    }

    val firstSrc = (watch as AnivexaWatchResult.Success).sources.first()
    val probeRecord =
      client.probeWatchSource(
        source = firstSrc,
        animeId = animeId,
        episodeNumber = episodeNumber,
        allowLocalDevOrigin = prefs.allowLocalDevOrigin,
        timeoutSecondsOverride = prefs.timeoutSeconds,
      )
    appendHealthRecord(probeRecord)
    return probeRecord
  }

  fun recordRuntimePlaybackOutcome(sourceId: String, success: Boolean, safeError: String? = null) {
    if (!sourceId.startsWith("anivexa_")) return
    val meta = runtimeWatchSourceMeta[sourceId]
    val providerKey = meta?.first?.providerKey ?: sourceId.removePrefix("anivexa_").substringBefore('_')
    val animeId = meta?.second
    appendHealthRecord(
      AnivexaHealthCheckRecord(
        id = "anivexa_play_${providerKey}_${System.currentTimeMillis()}",
        checkedAtMs = System.currentTimeMillis(),
        durationMs = 0L,
        animeId = animeId,
        episodeNumber = null,
        providerKey = providerKey,
        checkType = "PLAYER_RUNTIME",
        state = if (success) AnivexaHealthState.PLAYBACK_CONFIRMED else AnivexaHealthState.FAILED,
        safeError =
          if (success) "تم تأكيد بدء التشغيل الفعلي في المشغل."
          else (safeError ?: "تعذّر تشغيل المصدر في المشغل."),
      )
    )
  }

  fun clearHealthRecords() {
    _healthRecords.value = emptyList()
  }

  suspend fun setEnabled(enabled: Boolean) {
    configStore?.setAnivexaEnabled(enabled)
    currentPrefs()
  }

  suspend fun setBaseUrl(rawUrl: String) {
    val trimmed = rawUrl.trim().trimEnd('/')
    client.clearCaches()
    configStore?.setAnivexaBaseUrl(trimmed)
    currentPrefs()
  }

  suspend fun resetBaseUrlToDefault() {
    client.clearCaches()
    configStore?.setAnivexaBaseUrl(DEFAULT_ANIVEXA_BASE_URL)
    currentPrefs()
  }

  suspend fun setTimeoutSeconds(seconds: Long) {
    val clamped = seconds.coerceIn(MIN_ANIVEXA_TIMEOUT_SECONDS, MAX_ANIVEXA_TIMEOUT_SECONDS)
    configStore?.setAnivexaTimeoutSeconds(clamped)
    currentPrefs()
  }

  suspend fun setAllowLocalDevOrigin(allow: Boolean) {
    client.clearCaches()
    configStore?.setAnivexaAllowLocalDevOrigin(allow)
    currentPrefs()
  }

  suspend fun setSelectedProviders(providers: Set<String>) {
    val clean = providers.map { it.trim().lowercase() }.filter { it in ANIVEXA_PROVIDER_KEYS }.toSet()
    configStore?.setAnivexaSelectedProviders(clean)
    currentPrefs()
  }

  suspend fun setStrictAniListMapping(strict: Boolean) {
    configStore?.setAnivexaStrictAniListMapping(strict)
    currentPrefs()
  }

  private fun appendHealthRecord(record: AnivexaHealthCheckRecord) {
    _healthRecords.update { current ->
      (listOf(record) + current).take(MAX_HEALTH_HISTORY)
    }
  }

  companion object {
    const val PROVIDER_ID = "anivexa"
    private const val MAX_PROVIDERS_PER_EPISODE_LOOKUP = 6
    private const val MAX_HEALTH_HISTORY = 100
  }
}
