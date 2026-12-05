package com.example.ui.screens.player

import android.app.Activity
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.media3.common.PlaybackException
import androidx.media3.datasource.HttpDataSource
import com.example.core.ads.AdGateState
import com.example.core.ads.AdMonetizationManager
import com.example.core.ads.EpisodeAdCadence
import com.example.core.health.SourceHealthChecker
import com.example.core.network.ConnectivityObserver
import com.example.core.player.PlaybackPreferenceContext
import com.example.core.player.ResolvedVideoSource
import com.example.core.player.VideoProviderRegistry
import com.example.core.provider.animedoc.AnimeDocClient
import com.example.core.provider.animedoc.AnimeDocVideoProvider
import com.example.core.provider.anivexa.AnivexaVideoProvider
import com.example.data.local.EpisodeEntity
import com.example.data.local.HealthFailureCategory
import com.example.data.local.SessionPreferences
import com.example.data.local.SourceType
import com.example.data.local.SubtitleStylePreset
import com.example.data.local.VideoSourceEntity
import com.example.data.repository.AnimeCatalogRepository
import com.example.data.repository.SourceHealthRepository
import com.example.data.repository.StreamingSourceRepository
import com.example.data.repository.UserRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class EpisodeTarget(
  val animeId: Long,
  val seasonNumber: Int,
  val episodeNumber: Int,
)

data class CategorizedPlaybackError(
  val category: HealthFailureCategory,
  val titleAr: String,
  val messageAr: String,
  val errorCodeName: String? = null,
)

data class SafeExoHttpConfig(
  val userAgent: String,
  val requestProperties: Map<String, String>,
)

class PlayerViewModel(
  initialAnimeId: Long,
  initialSeason: Int,
  initialEpisode: Int,
  private val catalogRepository: AnimeCatalogRepository,
  private val streamingSourceRepository: StreamingSourceRepository,
  private val userRepository: UserRepository,
  private val sessionPreferences: SessionPreferences,
  private val videoProviderRegistry: VideoProviderRegistry? = null,
  private val connectivityObserver: ConnectivityObserver? = null,
  private val sourceHealthRepository: SourceHealthRepository? = null,
  private val anivexaVideoProvider: AnivexaVideoProvider? = null,
  private val animeDocVideoProvider: AnimeDocVideoProvider? = null,
  initialPreferredProvider: String? = null,
  initialPreferredTrack: String? = null,
  initialPreferredProviderEpisodeId: String? = null,
  private val adMonetizationManager: AdMonetizationManager? = null,
) : ViewModel() {

  private val _target =
    MutableStateFlow(EpisodeTarget(initialAnimeId, initialSeason, initialEpisode))
  val target: StateFlow<EpisodeTarget> = _target.asStateFlow()

  private val _unlockedEpisodeKeys = MutableStateFlow<Set<String>>(emptySet())

  val adsEnabled: StateFlow<Boolean> =
    (adMonetizationManager?.adsEnabledFlow ?: sessionPreferences.adsEnabled)
      .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), true)

  val adInterstitialUnitId: StateFlow<String> =
    (adMonetizationManager?.interstitialUnitIdFlow ?: sessionPreferences.adMobInterstitialUnitId)
      .stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(5000L),
        SessionPreferences.DEFAULT_ADMOB_INTERSTITIAL_UNIT_ID,
      )

  val adGateState: StateFlow<AdGateState> =
    combine(_target, _unlockedEpisodeKeys, adsEnabled) { t, unlocked, enabled ->
      if (!enabled) {
        AdGateState.Cleared
      } else {
        val key = EpisodeAdCadence.episodeKey(t.animeId, t.seasonNumber, t.episodeNumber)
        if (key in unlocked) {
          AdGateState.Cleared
        } else {
          AdGateState.PromptRequired(
            episodeKey = key,
            episodeNumber = t.episodeNumber,
            isMandatory = EpisodeAdCadence.shouldRequireMandatoryAd(t.episodeNumber),
          )
        }
      }
    }.stateIn(
      viewModelScope,
      SharingStarted.WhileSubscribed(5000L),
      AdGateState.PromptRequired(
        episodeKey = EpisodeAdCadence.episodeKey(initialAnimeId, initialSeason, initialEpisode),
        episodeNumber = initialEpisode,
        isMandatory = EpisodeAdCadence.shouldRequireMandatoryAd(initialEpisode),
      ),
    )

  private val _preferredProviderKey =
    MutableStateFlow(initialPreferredProvider?.trim()?.lowercase()?.takeIf { it.isNotBlank() })
  private val _preferredTrack =
    MutableStateFlow(initialPreferredTrack?.trim()?.lowercase()?.takeIf { it.isNotBlank() })
  private val _preferredProviderEpisodeId =
    MutableStateFlow(initialPreferredProviderEpisodeId?.takeIf { it.isNotBlank() })

  private val _selectedSourceId = MutableStateFlow<String?>(null)
  val selectedSourceId: StateFlow<String?> = _selectedSourceId.asStateFlow()

  private val _initialPositionMs = MutableStateFlow(0L)
  val initialPositionMs: StateFlow<Long> = _initialPositionMs.asStateFlow()

  private val _failedSourceIds = MutableStateFlow<Set<String>>(emptySet())
  val failedSourceIds: StateFlow<Set<String>> = _failedSourceIds.asStateFlow()

  private val _failoverBannerVisible = MutableStateFlow(false)
  val failoverBannerVisible: StateFlow<Boolean> = _failoverBannerVisible.asStateFlow()

  private val _resolvedSources = MutableStateFlow<List<ResolvedVideoSource>>(emptyList())
  val resolvedSources: StateFlow<List<ResolvedVideoSource>> = _resolvedSources.asStateFlow()

  private val _isResolvingSources = MutableStateFlow(true)
  val isResolvingSources: StateFlow<Boolean> = _isResolvingSources.asStateFlow()

  private val _resolutionDiagnosticHint = MutableStateFlow<String?>(null)
  val resolutionDiagnosticHint: StateFlow<String?> = _resolutionDiagnosticHint.asStateFlow()

  private val _reportFeedback = MutableStateFlow<String?>(null)
  val reportFeedback: StateFlow<String?> = _reportFeedback.asStateFlow()

  val defaultSpeed: StateFlow<Float> =
    sessionPreferences.defaultPlaybackSpeed.stateIn(
      viewModelScope,
      SharingStarted.WhileSubscribed(5000L),
      1.0f,
    )

  val preferredSubtitleLang: StateFlow<String> =
    sessionPreferences.preferredSubtitleLang.stateIn(
      viewModelScope,
      SharingStarted.WhileSubscribed(5000L),
      "AR",
    )

  val preferredQuality: StateFlow<String> =
    sessionPreferences.preferredQuality.stateIn(
      viewModelScope,
      SharingStarted.WhileSubscribed(5000L),
      "AUTO",
    )

  val autoPlayNext: StateFlow<Boolean> =
    sessionPreferences.autoPlayNext.stateIn(
      viewModelScope,
      SharingStarted.WhileSubscribed(5000L),
      true,
    )

  val skipIntroEnabled: StateFlow<Boolean> =
    sessionPreferences.skipIntroEnabled.stateIn(
      viewModelScope,
      SharingStarted.WhileSubscribed(5000L),
      true,
    )

  val skipOutroEnabled: StateFlow<Boolean> =
    sessionPreferences.skipOutroEnabled.stateIn(
      viewModelScope,
      SharingStarted.WhileSubscribed(5000L),
      false,
    )

  val subtitleScale: StateFlow<Float> =
    sessionPreferences.subtitleScale.stateIn(
      viewModelScope,
      SharingStarted.WhileSubscribed(5000L),
      1.0f,
    )

  val subtitleStyle: StateFlow<SubtitleStylePreset> =
    sessionPreferences.subtitleStyle.stateIn(
      viewModelScope,
      SharingStarted.WhileSubscribed(5000L),
      SubtitleStylePreset.DARK_BOX,
    )

  val episodes: StateFlow<List<EpisodeEntity>> =
    catalogRepository
      .observeEpisodes(initialAnimeId)
      .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

  @OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
  val sources: StateFlow<List<VideoSourceEntity>> =
    _target
      .flatMapLatest { t ->
        streamingSourceRepository.observePlayableSources(
          t.animeId,
          t.seasonNumber,
          t.episodeNumber,
        )
      }
      .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

  init {
    viewModelScope.launch {
      combine(
        _target,
        sources,
        preferredSubtitleLang,
        preferredQuality,
        sessionPreferences.dataSaver,
      ) { t, _, subLang, prefQuality, dataSaver ->
        val ctx =
          PlaybackPreferenceContext(
            preferredSubtitleLang = subLang,
            preferredQuality = prefQuality,
            dataSaver = dataSaver,
            isOnline = connectivityObserver?.isOnline?.value ?: true,
            preferredProviderKey = _preferredProviderKey.value,
            preferredTrack = _preferredTrack.value,
            preferredProviderEpisodeId = _preferredProviderEpisodeId.value,
          )
        t to ctx
      }.collect { (t, ctx) ->
        resolveFromProviders(t, ctx)
      }
    }
  }

  private suspend fun resolveFromProviders(t: EpisodeTarget, prefs: PlaybackPreferenceContext) {
    _isResolvingSources.value = true
    try {
      val registry = videoProviderRegistry
      if (registry != null) {
        val ranked = registry.resolveRankedSources(t.animeId, t.seasonNumber, t.episodeNumber, prefs)
        _resolvedSources.value = ranked
        _resolutionDiagnosticHint.value =
          if (ranked.isEmpty()) {
            animeDocVideoProvider?.diagnosticsFlow?.value?.lastError
              ?.takeIf { it.isNotBlank() }
          } else null
      } else {
        _resolvedSources.value =
          sources.value.map { src ->
            ResolvedVideoSource(
              source = src,
              playbackUri = src.url,
              isLocalOffline = false,
              providerId = src.providerId,
              providerDisplayName = src.sourceName,
            )
          }
        _resolutionDiagnosticHint.value = null
      }
    } finally {
      _isResolvingSources.value = false
    }
  }

  fun retryResolveSources() {
    val t = _target.value
    viewModelScope.launch {
      val ctx =
        PlaybackPreferenceContext(
          preferredSubtitleLang = preferredSubtitleLang.value,
          preferredQuality = preferredQuality.value,
          dataSaver = false,
          isOnline = connectivityObserver?.isOnline?.value ?: true,
          preferredProviderKey = _preferredProviderKey.value,
          preferredTrack = _preferredTrack.value,
          preferredProviderEpisodeId = _preferredProviderEpisodeId.value,
        )
      _failedSourceIds.value = emptySet()
      _selectedSourceId.value = null
      resolveFromProviders(t, ctx)
    }
  }

  fun unlockCurrentEpisodeAfterAd(watchedFullAd: Boolean) {
    val t = _target.value
    val key = EpisodeAdCadence.episodeKey(t.animeId, t.seasonNumber, t.episodeNumber)
    _unlockedEpisodeKeys.value = _unlockedEpisodeKeys.value + key
    viewModelScope.launch {
      if (watchedFullAd) {
        adMonetizationManager?.recordAdWatched() ?: sessionPreferences.recordAdImpressionCompleted()
      } else {
        adMonetizationManager?.recordAdSkipped() ?: sessionPreferences.recordAdSkipped()
      }
    }
  }

  fun preloadAdIfNeeded() {
    if (adsEnabled.value) {
      adMonetizationManager?.preloadInterstitial(adInterstitialUnitId.value)
    }
  }

  fun tryShowAdMobInterstitial(
    activity: Activity?,
    onCompleted: () -> Unit,
    onUnavailable: () -> Unit,
  ): Boolean {
    val manager = adMonetizationManager
    if (manager == null) {
      onUnavailable()
      return false
    }
    return manager.tryShowInterstitial(
      activity = activity,
      unitId = adInterstitialUnitId.value,
      onCompleted = onCompleted,
      onUnavailable = onUnavailable,
    )
  }

  fun selectEpisode(seasonNumber: Int, episodeNumber: Int, userId: String?) {
    _selectedSourceId.value = null
    _failedSourceIds.value = emptySet()
    _failoverBannerVisible.value = false
    _preferredProviderEpisodeId.value = null
    _isResolvingSources.value = true
    _target.value = EpisodeTarget(_target.value.animeId, seasonNumber, episodeNumber)
    loadSavedPosition(userId)
    preloadAdIfNeeded()
  }

  fun selectSource(sourceId: String) {
    _failoverBannerVisible.value = false
    _selectedSourceId.value = sourceId
  }

  fun dismissFailoverBanner() {
    _failoverBannerVisible.value = false
  }

  fun setSubtitleScale(scale: Float) {
    viewModelScope.launch { sessionPreferences.setSubtitleScale(scale) }
  }

  fun setSubtitleStyle(style: SubtitleStylePreset) {
    viewModelScope.launch { sessionPreferences.setSubtitleStyle(style) }
  }

  fun loadSavedPosition(userId: String?) {
    if (userId.isNullOrBlank()) {
      _initialPositionMs.value = 0L
      return
    }
    val t = _target.value
    viewModelScope.launch {
      _initialPositionMs.value =
        userRepository.getSavedPositionMs(userId, t.animeId, t.seasonNumber, t.episodeNumber)
    }
  }

  fun saveProgress(
    userId: String?,
    positionMs: Long,
    durationMs: Long,
    markCompleted: Boolean = false,
  ) {
    if (userId.isNullOrBlank()) return
    val t = _target.value
    viewModelScope.launch {
      userRepository.saveWatchProgress(
        userId = userId,
        animeId = t.animeId,
        seasonNumber = t.seasonNumber,
        episodeNumber = t.episodeNumber,
        positionMs = positionMs,
        durationMs = durationMs,
        markCompleted = markCompleted,
      )
    }
  }

  fun reportPlaybackFailureAndFailover(
    failedSourceId: String,
    errorMessage: String,
    failureCategory: HealthFailureCategory = HealthFailureCategory.PLAYBACK_DECODE_ERROR,
    errorCodeName: String? = null,
  ): Boolean {
    val updatedFailed = _failedSourceIds.value + failedSourceId
    _failedSourceIds.value = updatedFailed
    val failedSource =
      _resolvedSources.value.firstOrNull { it.source.id == failedSourceId }?.source
        ?: sources.value.firstOrNull { it.id == failedSourceId }
    anivexaVideoProvider?.recordRuntimePlaybackOutcome(failedSourceId, success = false, safeError = errorMessage)
    animeDocVideoProvider?.recordRuntimePlaybackOutcome(
      sourceId = failedSourceId,
      success = false,
      safeError = errorMessage,
      errorCodeName = errorCodeName,
      activeSourceName = failedSource?.sourceName ?: failedSourceId,
    )
    viewModelScope.launch {
      try {
        streamingSourceRepository.reportPlaybackError(failedSourceId, errorMessage)
        if (failedSource != null) {
          sourceHealthRepository?.recordRuntimePlaybackError(failedSource, failureCategory, errorMessage)
        }
      } catch (ce: CancellationException) {
        throw ce
      } catch (_: Throwable) {
      }
    }
    val ranked = _resolvedSources.value
    val next =
      videoProviderRegistry?.pickFailoverCandidate(ranked, updatedFailed)
        ?: ranked.firstOrNull { it.source.id !in updatedFailed }
    if (next != null) {
      _selectedSourceId.value = next.source.id
      _failoverBannerVisible.value = true
      return true
    }
    return false
  }

  fun reportPlayerLifecycle(
    sourceId: String?,
    sourceName: String?,
    state: String,
    bufferingStartedAtMs: Long? = null,
    playerReadyAtMs: Long? = null,
    errorCodeName: String? = null,
    safeError: String? = null,
  ) {
    animeDocVideoProvider?.recordRuntimePlayerLifecycle(
      sourceId = sourceId,
      state = state,
      activeSourceName = sourceName,
      bufferingStartedAtMs = bufferingStartedAtMs,
      playerReadyAtMs = playerReadyAtMs,
      errorCodeName = errorCodeName,
      safeError = safeError,
    )
  }

  fun reportEmbedLoadError(
    source: VideoSourceEntity,
    category: HealthFailureCategory,
    detail: String,
  ) {
    anivexaVideoProvider?.recordRuntimePlaybackOutcome(source.id, success = false, safeError = detail)
    animeDocVideoProvider?.recordRuntimePlaybackOutcome(
      sourceId = source.id,
      success = false,
      safeError = detail,
      activeSourceName = source.sourceName,
    )
    viewModelScope.launch {
      try {
        sourceHealthRepository?.recordRuntimePlaybackError(source, category, detail)
      } catch (ce: CancellationException) {
        throw ce
      } catch (_: Throwable) {
      }
    }
  }

  fun markSourceHealthy(sourceId: String) {
    val active =
      _resolvedSources.value.firstOrNull { it.source.id == sourceId }?.source
        ?: sources.value.firstOrNull { it.id == sourceId }
    anivexaVideoProvider?.recordRuntimePlaybackOutcome(sourceId, success = true)
    animeDocVideoProvider?.recordRuntimePlaybackOutcome(
      sourceId = sourceId,
      success = true,
      activeSourceName = active?.sourceName ?: sourceId,
    )
    viewModelScope.launch {
      streamingSourceRepository.markSourceVerifiedHealthy(sourceId)
      if (active != null) {
        sourceHealthRepository?.recordRuntimePlaybackSuccess(active)
      }
    }
  }

  fun submitEpisodeIssueReport(
    reporterUserId: String?,
    sourceId: String?,
    reasonCode: String,
    note: String,
  ) {
    val repo = sourceHealthRepository ?: return
    val t = _target.value
    viewModelScope.launch {
      repo
        .submitUserEpisodeReport(
          reporterUserId = reporterUserId,
          animeId = t.animeId,
          seasonNumber = t.seasonNumber,
          episodeNumber = t.episodeNumber,
          sourceId = sourceId,
          reasonCode = reasonCode,
          note = note,
        )
        .onSuccess {
          _reportFeedback.value = "شكراً لك، تم إرسال البلاغ عن الحلقة ${t.episodeNumber} للمراجعة."
        }
        .onFailure { err ->
          _reportFeedback.value = err.localizedMessage ?: "تعذّر إرسال البلاغ حالياً."
        }
    }
  }

  fun clearReportFeedback() {
    _reportFeedback.value = null
  }

  fun categorizePlaybackException(error: PlaybackException?): CategorizedPlaybackError {
    if (error == null) {
      return CategorizedPlaybackError(
        category = HealthFailureCategory.PLAYBACK_DECODE_ERROR,
        titleAr = "تعذّر تشغيل الفيديو",
        messageAr = "حدث خطأ غير متوقع أثناء تشغيل المصدر الحالي. يمكنك المحاولة مجدداً أو تبديل المصدر.",
      )
    }
    val codeName = error.errorCodeName
    val invalidHttp = findCause<HttpDataSource.InvalidResponseCodeException>(error)
    return when (error.errorCode) {
      PlaybackException.ERROR_CODE_IO_CLEARTEXT_NOT_PERMITTED ->
        CategorizedPlaybackError(
          category = HealthFailureCategory.UNSUPPORTED_CONTENT,
          titleAr = "رابط غير مشفر (HTTP) مرفوض",
          messageAr = "حظر التطبيق التحويل إلى HTTP غير الآمن. جرّب مصدراً آخر بصيغة HTTPS.",
          errorCodeName = codeName,
        )
      PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_FAILED,
      PlaybackException.ERROR_CODE_IO_UNSPECIFIED ->
        CategorizedPlaybackError(
          category = HealthFailureCategory.NETWORK_ERROR,
          titleAr = "انقطاع الاتصال بالخادم",
          messageAr = "تعذّر الاتصال بخادم الفيديو. تحقق من الشبكة أو جرّب مصدراً آخر.",
          errorCodeName = codeName,
        )
      PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_TIMEOUT ->
        CategorizedPlaybackError(
          category = HealthFailureCategory.TIMEOUT,
          titleAr = "انتهت مهلة الاتصال",
          messageAr = "استغرق المصدر وقتاً طويلاً للاستجابة. جرّب التبديل إلى مصدر بديل.",
          errorCodeName = codeName,
        )
      PlaybackException.ERROR_CODE_IO_INVALID_HTTP_CONTENT_TYPE ->
        CategorizedPlaybackError(
          category = HealthFailureCategory.UNSUPPORTED_CONTENT,
          titleAr = "الرابط لم يُرجع بث فيديو صالحاً",
          messageAr = "أعاد الخادم صفحة HTML أو نوع محتوى غير مدعوم بدلاً من الفيديو.",
          errorCodeName = codeName,
        )
      PlaybackException.ERROR_CODE_IO_BAD_HTTP_STATUS,
      PlaybackException.ERROR_CODE_IO_FILE_NOT_FOUND -> {
        val statusSuffix = invalidHttp?.responseCode?.let { " (HTTP $it)" }.orEmpty()
        CategorizedPlaybackError(
          category = HealthFailureCategory.HTTP_ERROR,
          titleAr = "المصدر غير متاح حالياً$statusSuffix",
          messageAr =
            when (invalidHttp?.responseCode) {
              403, 410 -> "رفض الخادم الوصول للرابط أو انتهت صلاحيته$statusSuffix. جارٍ التبديل لمصدر بديل إن وُجد."
              else -> "الخادم رفض الطلب أو أزال الملف مؤقتاً$statusSuffix. جرّب تبديل المصدر أو الإبلاغ عن الحلقة."
            },
          errorCodeName = codeName,
        )
      }
      PlaybackException.ERROR_CODE_PARSING_CONTAINER_MALFORMED,
      PlaybackException.ERROR_CODE_PARSING_MANIFEST_MALFORMED,
      PlaybackException.ERROR_CODE_PARSING_CONTAINER_UNSUPPORTED,
      PlaybackException.ERROR_CODE_PARSING_MANIFEST_UNSUPPORTED,
      PlaybackException.ERROR_CODE_DECODER_INIT_FAILED,
      PlaybackException.ERROR_CODE_DECODING_FAILED,
      PlaybackException.ERROR_CODE_DECODING_FORMAT_UNSUPPORTED ->
        CategorizedPlaybackError(
          category = HealthFailureCategory.UNSUPPORTED_CONTENT,
          titleAr = "تنسيق البث غير مدعوم",
          messageAr = "هذا الرابط لا يطابق تنسيق فيديو مدعوماً أو تعذّر فك تشفيره على الجهاز.",
          errorCodeName = codeName,
        )
      else ->
        CategorizedPlaybackError(
          category = HealthFailureCategory.PLAYBACK_DECODE_ERROR,
          titleAr = "تعذّر تشغيل المصدر",
          messageAr =
            SourceHealthChecker.sanitizeErrorText(error.localizedMessage)
              ?: "حدث خلل أثناء تشغيل الحلقة ($codeName). يمكنك تبديل المصدر أو إرسال بلاغ.",
          errorCodeName = codeName,
        )
    }
  }

  private inline fun <reified T : Throwable> findCause(root: Throwable?): T? {
    var cur = root
    var steps = 0
    while (cur != null && steps < 8) {
      if (cur is T) return cur
      cur = cur.cause
      steps++
    }
    return null
  }

  fun resolveActiveSource(
    ranked: List<ResolvedVideoSource>,
    fallbackRaw: List<VideoSourceEntity>,
    selectedId: String?,
  ): VideoSourceEntity? {
    val pool =
      if (ranked.isNotEmpty()) ranked.map { it.source } else fallbackRaw
    if (pool.isEmpty()) return null
    val failed = _failedSourceIds.value
    return pool.firstOrNull { it.id == selectedId && it.id !in failed }
      ?: pool.firstOrNull { it.id !in failed }
      ?: pool.firstOrNull { it.id == selectedId }
      ?: pool.firstOrNull { it.isPrimary }
      ?: pool.first()
  }

  fun sourceTypeOf(source: VideoSourceEntity): SourceType =
    SourceType.entries.firstOrNull { it.name == source.sourceType } ?: SourceType.DIRECT_MP4

  companion object {
    fun buildSafeExoHttpConfig(rawHeaders: Map<String, String>): SafeExoHttpConfig {
      var userAgent = AnimeDocClient.DEFAULT_PLAYER_USER_AGENT
      val props = linkedMapOf<String, String>()
      rawHeaders.forEach { (k, v) ->
        val cleanVal = v.replace("\r", "").replace("\n", "").trim()
        if (cleanVal.isEmpty()) return@forEach
        when (k.lowercase()) {
          "user-agent" -> userAgent = cleanVal
          "referer" -> props["Referer"] = cleanVal
          "origin" -> props["Origin"] = cleanVal
        }
      }
      val referer = props["Referer"]
      if (!referer.isNullOrBlank() && !props.containsKey("Origin")) {
        runCatching {
          val uri = java.net.URI(referer)
          val scheme = uri.scheme
          val host = uri.host
          if (!scheme.isNullOrBlank() && !host.isNullOrBlank()) {
            val portPart = if (uri.port != -1 && uri.port != 80 && uri.port != 443) ":${uri.port}" else ""
            props["Origin"] = "$scheme://$host$portPart"
          }
        }
      }
      return SafeExoHttpConfig(userAgent = userAgent, requestProperties = props)
    }
  }
}
