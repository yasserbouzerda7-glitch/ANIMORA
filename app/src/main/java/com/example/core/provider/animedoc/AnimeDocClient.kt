package com.example.core.provider.animedoc

import com.example.core.provider.anivexa.AnivexaOriginValidator
import java.io.IOException
import java.net.SocketTimeoutException
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject

/**
 * Secure AnimeDoc backend-proxy client.
 *
 * Security & Quota Guarantees:
 * 1. Never stores or sends `ANIMEDOC_API_KEY`; communicates ONLY with the secure Supabase Edge Function
 *    (or admin-configured HTTPS proxy backend).
 * 2. Never calls `api.animedoc.cloud` directly.
 * 3. Never caches failures/errors as successful responses.
 * 4. Deduplicates in-flight calls and enforces the 20 requests/day free-plan quota + 429 cooldown.
 */
class AnimeDocClient(
  private val okHttpClient: OkHttpClient,
  private val supabaseAnonKey: String = "",
  private val accessTokenProvider: () -> String? = { null },
  private val clockMs: () -> Long = System::currentTimeMillis,
  private val configStore: AnimeDocConfigStore? = null,
) {
  companion object {
    private val JSON_MEDIA = "application/json; charset=utf-8".toMediaType()
    private const val MAX_CACHE_ENTRIES = 64
    private const val MAX_HISTORY_ENTRIES = 25
    private const val DEFAULT_SUGGEST_DEBOUNCE_MS = 380L
    private const val MAX_SAFE_REDIRECTS = 5
    private const val PROBE_PREVIEW_MAX_BYTES = 4096L
    const val DEFAULT_PLAYER_USER_AGENT =
      "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/126.0.0.0 Mobile Safari/537.36"

    fun redactDetailPath(raw: String?): String? {
      val clean = raw?.trim()?.substringBefore('?')?.takeIf { it.isNotBlank() } ?: return null
      return if (clean.length <= 8) "***" else "${clean.take(4)}...${clean.takeLast(3)}"
    }

    fun hostPreviewOf(rawUrl: String?): String {
      if (rawUrl.isNullOrBlank()) return "-"
      return runCatching { android.net.Uri.parse(rawUrl.trim()).host?.takeIf { it.isNotBlank() } }
        .getOrNull() ?: "-"
    }

    fun sanitizeDiagnosticText(raw: String?): String? {
      if (raw.isNullOrBlank()) return null
      return com.example.core.health.SourceHealthChecker.sanitizeErrorText(raw)
        ?.replace(Regex("(?i)(cookie|set-cookie)\\s*[:=]\\s*\\S+"), "$1=[redacted]")
    }
  }

  data class ReachabilityProbeResult(
    val reachable: Boolean,
    val httpStatus: Int?,
    val note: String? = null,
  )

  private data class CachedValue<T>(
    val value: T,
    val httpStatus: Int,
    val cachedAtMs: Long,
  )

  private data class RawProxyCall(
    val ok: Boolean,
    val backendReachable: Boolean,
    val keyConfigured: Boolean?,
    val httpStatus: Int?,
    val latencyMs: Long,
    val envelope: ProxyEnvelope?,
    val failureStatus: AnimeDocRequestStatus,
    val safeError: String?,
  )

  private val mutex = Mutex()
  private val inFlight = mutableMapOf<String, CompletableDeferred<RawProxyCall>>()
  private val catalogCache = LinkedHashMap<String, CachedValue<AnimeDocCatalogData>>()
  private val detailCache = LinkedHashMap<String, CachedValue<AnimeDocDetailData>>()
  private val mediaSourcesCache = LinkedHashMap<String, CachedValue<AnimeDocMediaSourcesData>>()

  private val _diagnostics = MutableStateFlow(AnimeDocDiagnosticsSnapshot())
  val diagnosticsFlow: StateFlow<AnimeDocDiagnosticsSnapshot> = _diagnostics.asStateFlow()

  @Volatile private var currentDayUtc: String = utcDayString(clockMs())
  @Volatile private var requestsUsedToday: Int = 0
  @Volatile private var quotaExhaustedUntilMs: Long = 0L

  fun hydrateQuotaFromPrefs(prefs: AnimeDocLocalPrefs) {
    val today = utcDayString(clockMs())
    if (prefs.quotaWindowDayUtc == today) {
      currentDayUtc = today
      requestsUsedToday = prefs.requestsUsedToday.coerceAtLeast(0)
      quotaExhaustedUntilMs = prefs.quotaExhaustedUntilMs
    } else {
      currentDayUtc = today
      requestsUsedToday = 0
      quotaExhaustedUntilMs = 0L
    }
    _diagnostics.update {
      it.copy(
        requestsUsedToday = requestsUsedToday,
        quotaExhausted = isQuotaExhaustedLocked(clockMs()),
      )
    }
  }

  fun clearCaches() {
    catalogCache.clear()
    detailCache.clear()
    mediaSourcesCache.clear()
  }

  fun recordContextAnimeId(animeId: Long) {
    if (animeId > 0L) {
      _diagnostics.update { it.copy(lastAnimeId = animeId) }
    }
  }

  fun markPlayerLifecycleState(
    state: String,
    activeSourceName: String? = null,
    bufferingStartedAtMs: Long? = null,
    playerReadyAtMs: Long? = null,
    errorCodeName: String? = null,
    safeErrorMessage: String? = null,
  ) {
    _diagnostics.update { cur ->
      cur.copy(
        playerState = state,
        activePlaybackSource = activeSourceName ?: cur.activePlaybackSource,
        bufferingStartedAtMs =
          when {
            bufferingStartedAtMs != null -> bufferingStartedAtMs
            state == "LOADING" || state == "IDLE" -> null
            else -> cur.bufferingStartedAtMs
          },
        playerReadyAtMs =
          when {
            playerReadyAtMs != null -> playerReadyAtMs
            state == "LOADING" || state == "IDLE" -> null
            else -> cur.playerReadyAtMs
          },
        exoPlayerErrorCode = errorCodeName ?: if (state == "READY" || state == "PLAYING") null else cur.exoPlayerErrorCode,
        exoPlayerErrorMessage =
          sanitizeDiagnosticText(safeErrorMessage)
            ?: if (state == "READY" || state == "PLAYING") null else cur.exoPlayerErrorMessage,
      )
    }
  }

  fun markDevicePlaybackOutcome(
    success: Boolean,
    errorMessage: String? = null,
    errorCodeName: String? = null,
    activeSourceName: String? = null,
  ) {
    val now = clockMs()
    val safeErr = sanitizeDiagnosticText(errorMessage)
    _diagnostics.update { cur ->
      val nextLevel =
        if (success) AnimeDocSuccessLevel.ACTUAL_PLAYBACK_SUCCEEDED
        else cur.highestSuccessLevel
      cur.copy(
        devicePlaybackTested = true,
        devicePlaybackSucceeded = if (success) true else cur.devicePlaybackSucceeded,
        highestSuccessLevel = nextLevel,
        playerState = if (success) "PLAYING_VERIFIED" else "ERROR",
        playerReadyAtMs = if (success) (cur.playerReadyAtMs ?: now) else cur.playerReadyAtMs,
        activePlaybackSource = activeSourceName ?: cur.activePlaybackSource,
        exoPlayerErrorCode = if (success) null else (errorCodeName ?: cur.exoPlayerErrorCode),
        exoPlayerErrorMessage = if (success) null else (safeErr ?: cur.exoPlayerErrorMessage),
        lastError = if (success) cur.lastError else (safeErr ?: cur.lastError),
        lastErrorAtMs = if (success || safeErr == null) cur.lastErrorAtMs else now,
      )
    }
  }

  suspend fun checkBackendStatus(
    backendUrl: String,
    allowLocalDevOrigin: Boolean,
  ): AnimeDocCallResult<Boolean> {
    val call =
      executeProxyRequest(
        backendUrl = backendUrl,
        allowLocalDevOrigin = allowLocalDevOrigin,
        endpoint = AnimeDocEndpoint.STATUS,
        paramsJson = JSONObject(),
        cacheKey = null,
      )
    val now = clockMs()
    val keyOk = call.keyConfigured == true && call.ok
    val status =
      when {
        !call.backendReachable -> AnimeDocRequestStatus.BACKEND_UNREACHABLE
        call.keyConfigured == false -> AnimeDocRequestStatus.FAILED
        call.ok -> AnimeDocRequestStatus.SUCCESS
        else -> call.failureStatus
      }
    recordEndpointDiagnostic(
      AnimeDocEndpointDiagnostic(
        endpoint = AnimeDocEndpoint.STATUS,
        status = status,
        httpStatus = call.httpStatus,
        latencyMs = call.latencyMs,
        parsedOk = call.backendReachable,
        errorMessage = call.safeError,
        checkedAtMs = now,
      ),
      backendReachable = call.backendReachable,
      keyConfigured = call.keyConfigured,
      successLevelHint = null,
    )
    return if (keyOk) {
      AnimeDocCallResult.Success(data = true, httpStatus = call.httpStatus ?: 200, latencyMs = call.latencyMs)
    } else {
      AnimeDocCallResult.Failure(
        status = status,
        httpStatus = call.httpStatus,
        latencyMs = call.latencyMs,
        safeMessage =
          call.safeError
            ?: if (call.keyConfigured == false) "الخادم الوسيط يعمل لكن ANIMEDOC_API_KEY غير مضبوط في الأسرار."
            else "تعذّر الوصول إلى الخادم الوسيط الآمن.",
      )
    }
  }

  suspend fun fetchHome(
    backendUrl: String,
    allowLocalDevOrigin: Boolean,
    catalogTtlMinutes: Long = DEFAULT_ANIMEDOC_CATALOG_CACHE_MIN,
    forceRefresh: Boolean = false,
  ): AnimeDocCallResult<AnimeDocCatalogData> =
    fetchCatalogEndpoint(
      backendUrl = backendUrl,
      allowLocalDevOrigin = allowLocalDevOrigin,
      endpoint = AnimeDocEndpoint.HOME,
      paramsJson = JSONObject(),
      cacheKey = "home",
      ttlMs = catalogTtlMinutes.coerceAtLeast(1L) * 60_000L,
      forceRefresh = forceRefresh,
    )

  suspend fun fetchSection(
    backendUrl: String,
    allowLocalDevOrigin: Boolean,
    request: AnimeDocSectionRequest,
    catalogTtlMinutes: Long = DEFAULT_ANIMEDOC_CATALOG_CACHE_MIN,
    forceRefresh: Boolean = false,
  ): AnimeDocCallResult<AnimeDocCatalogData> {
    val params =
      JSONObject().apply {
        request.id?.takeIf { it.isNotBlank() }?.let { put("id", it) }
        request.section?.takeIf { it.isNotBlank() }?.let { put("section", it) }
        request.genre?.takeIf { it.isNotBlank() }?.let { put("genre", it) }
        request.kind?.takeIf { it.isNotBlank() }?.let { put("kind", it) }
        request.country?.takeIf { it.isNotBlank() }?.let { put("country", it) }
        request.year?.let { put("year", it) }
        request.sort?.takeIf { it.isNotBlank() }?.let { put("sort", it) }
      }
    return fetchCatalogEndpoint(
      backendUrl = backendUrl,
      allowLocalDevOrigin = allowLocalDevOrigin,
      endpoint = AnimeDocEndpoint.SECTION,
      paramsJson = params,
      cacheKey = "section|${params}",
      ttlMs = catalogTtlMinutes.coerceAtLeast(1L) * 60_000L,
      forceRefresh = forceRefresh,
    )
  }

  suspend fun fetchTrending(
    backendUrl: String,
    allowLocalDevOrigin: Boolean,
    request: AnimeDocTrendingRequest = AnimeDocTrendingRequest(),
    catalogTtlMinutes: Long = DEFAULT_ANIMEDOC_CATALOG_CACHE_MIN,
    forceRefresh: Boolean = false,
  ): AnimeDocCallResult<AnimeDocCatalogData> {
    val params =
      JSONObject().apply {
        put("page", request.page.coerceAtLeast(1))
        put("perPage", request.perPage.coerceIn(1, 50))
      }
    return fetchCatalogEndpoint(
      backendUrl = backendUrl,
      allowLocalDevOrigin = allowLocalDevOrigin,
      endpoint = AnimeDocEndpoint.TRENDING,
      paramsJson = params,
      cacheKey = "trending|${request.page}|${request.perPage}",
      ttlMs = catalogTtlMinutes.coerceAtLeast(1L) * 60_000L,
      forceRefresh = forceRefresh,
    )
  }

  suspend fun fetchBrowse(
    backendUrl: String,
    allowLocalDevOrigin: Boolean,
    request: AnimeDocBrowseRequest,
    catalogTtlMinutes: Long = DEFAULT_ANIMEDOC_CATALOG_CACHE_MIN,
    forceRefresh: Boolean = false,
  ): AnimeDocCallResult<AnimeDocCatalogData> {
    val params =
      JSONObject().apply {
        request.channelId?.takeIf { it.isNotBlank() }?.let { put("channelId", it) }
        request.sort?.takeIf { it.isNotBlank() }?.let { put("sort", it) }
        request.genre?.takeIf { it.isNotBlank() }?.let { put("genre", it) }
        put("page", request.page.coerceAtLeast(1))
        put("perPage", request.perPage.coerceIn(1, 50))
      }
    return fetchCatalogEndpoint(
      backendUrl = backendUrl,
      allowLocalDevOrigin = allowLocalDevOrigin,
      endpoint = AnimeDocEndpoint.BROWSE,
      paramsJson = params,
      cacheKey = "browse|${params}",
      ttlMs = catalogTtlMinutes.coerceAtLeast(1L) * 60_000L,
      forceRefresh = forceRefresh,
    )
  }

  suspend fun suggest(
    backendUrl: String,
    allowLocalDevOrigin: Boolean,
    request: AnimeDocSuggestRequest,
    debounceMs: Long = DEFAULT_SUGGEST_DEBOUNCE_MS,
    catalogTtlMinutes: Long = DEFAULT_ANIMEDOC_CATALOG_CACHE_MIN,
  ): AnimeDocCallResult<AnimeDocCatalogData> {
    val cleanKeyword = request.keyword.trim()
    if (cleanKeyword.length < 2) {
      return AnimeDocCallResult.Failure(
        status = AnimeDocRequestStatus.EMPTY,
        safeMessage = "أدخل حرفين على الأقل للاقتراحات.",
      )
    }
    if (debounceMs > 0L) {
      delay(debounceMs)
    }
    val params =
      JSONObject().apply {
        put("keyword", cleanKeyword)
        put("perPage", request.perPage.coerceIn(1, 20))
      }
    return fetchCatalogEndpoint(
      backendUrl = backendUrl,
      allowLocalDevOrigin = allowLocalDevOrigin,
      endpoint = AnimeDocEndpoint.SUGGEST,
      paramsJson = params,
      cacheKey = "suggest|${cleanKeyword.lowercase(Locale.US)}|${request.perPage}",
      ttlMs = catalogTtlMinutes.coerceAtLeast(1L) * 60_000L,
      forceRefresh = false,
    )
  }

  suspend fun search(
    backendUrl: String,
    allowLocalDevOrigin: Boolean,
    request: AnimeDocSearchRequest,
    catalogTtlMinutes: Long = DEFAULT_ANIMEDOC_CATALOG_CACHE_MIN,
    forceRefresh: Boolean = false,
  ): AnimeDocCallResult<AnimeDocCatalogData> {
    val cleanKeyword = request.keyword.trim()
    if (cleanKeyword.isBlank()) {
      return AnimeDocCallResult.Failure(
        status = AnimeDocRequestStatus.EMPTY,
        safeMessage = "كلمة البحث فارغة.",
      )
    }
    val params =
      JSONObject().apply {
        put("keyword", cleanKeyword)
        put("page", request.page.coerceAtLeast(1))
        put("perPage", request.perPage.coerceIn(1, 30))
        request.subjectType?.let { put("subjectType", it) }
      }
    return fetchCatalogEndpoint(
      backendUrl = backendUrl,
      allowLocalDevOrigin = allowLocalDevOrigin,
      endpoint = AnimeDocEndpoint.SEARCH,
      paramsJson = params,
      cacheKey = "search|${cleanKeyword.lowercase(Locale.US)}|${request.page}|${request.perPage}|${request.subjectType ?: "-"}",
      ttlMs = catalogTtlMinutes.coerceAtLeast(1L) * 60_000L,
      forceRefresh = forceRefresh,
    )
  }

  suspend fun fetchDetail(
    backendUrl: String,
    allowLocalDevOrigin: Boolean,
    request: AnimeDocDetailRequest,
    catalogTtlMinutes: Long = DEFAULT_ANIMEDOC_CATALOG_CACHE_MIN,
    forceRefresh: Boolean = false,
  ): AnimeDocCallResult<AnimeDocDetailData> {
    val cleanPath = request.detailPath.trim()
    if (cleanPath.isBlank()) {
      return AnimeDocCallResult.Failure(
        status = AnimeDocRequestStatus.NO_MAPPING,
        safeMessage = "معرّف detailPath مفقود.",
      )
    }
    val cacheKey = "detail|$cleanPath"
    val now = clockMs()
    val ttlMs = catalogTtlMinutes.coerceAtLeast(1L) * 60_000L
    val cached = mutex.withLock { detailCache[cacheKey] }
    if (!forceRefresh && cached != null && now - cached.cachedAtMs <= ttlMs) {
      recordEndpointDiagnostic(
        AnimeDocEndpointDiagnostic(
          endpoint = AnimeDocEndpoint.DETAIL,
          status = AnimeDocRequestStatus.SUCCESS,
          httpStatus = cached.httpStatus,
          latencyMs = 0L,
          parsedOk = true,
          checkedAtMs = now,
          fromCache = true,
        ),
        backendReachable = true,
        keyConfigured = true,
        successLevelHint = AnimeDocSuccessLevel.RESPONSE_PARSED_SUCCEEDED,
      )
      return AnimeDocCallResult.Success(cached.value, cached.httpStatus, 0L, fromCache = true)
    }

    val params = JSONObject().apply { put("detailPath", cleanPath) }
    val call =
      executeProxyRequest(
        backendUrl = backendUrl,
        allowLocalDevOrigin = allowLocalDevOrigin,
        endpoint = AnimeDocEndpoint.DETAIL,
        paramsJson = params,
        cacheKey = cacheKey,
      )
    if (!call.ok || call.envelope == null) {
      recordEndpointDiagnostic(
        AnimeDocEndpointDiagnostic(
          endpoint = AnimeDocEndpoint.DETAIL,
          status = call.failureStatus,
          httpStatus = call.httpStatus,
          latencyMs = call.latencyMs,
          parsedOk = false,
          errorMessage = call.safeError,
          checkedAtMs = clockMs(),
        ),
        backendReachable = call.backendReachable,
        keyConfigured = call.keyConfigured,
        successLevelHint = null,
      )
      return AnimeDocCallResult.Failure(
        status = call.failureStatus,
        httpStatus = call.httpStatus,
        latencyMs = call.latencyMs,
        safeMessage = call.safeError ?: "تعذّر جلب تفاصيل AnimeDoc.",
      )
    }

    val parsed = AnimeDocResponseParser.parseDetailPayload(call.envelope.dataAny, cleanPath)
    if (parsed == null || !parsed.parsedSuccessfully) {
      val msg = "نجح الاتصال لكن تعذّر تحليل بنية Detail من AnimeDoc."
      recordEndpointDiagnostic(
        AnimeDocEndpointDiagnostic(
          endpoint = AnimeDocEndpoint.DETAIL,
          status = AnimeDocRequestStatus.PARSE_ERROR,
          httpStatus = call.httpStatus,
          latencyMs = call.latencyMs,
          parsedOk = false,
          errorMessage = msg,
          checkedAtMs = clockMs(),
        ),
        backendReachable = true,
        keyConfigured = call.keyConfigured,
        successLevelHint = AnimeDocSuccessLevel.API_REQUEST_SUCCEEDED,
      )
      return AnimeDocCallResult.Failure(
        status = AnimeDocRequestStatus.PARSE_ERROR,
        httpStatus = call.httpStatus,
        latencyMs = call.latencyMs,
        safeMessage = msg,
      )
    }

    val statusCode = call.httpStatus ?: 200
    mutex.withLock {
      detailCache[cacheKey] = CachedValue(parsed, statusCode, clockMs())
      trimCache(detailCache)
    }
    recordEndpointDiagnostic(
      AnimeDocEndpointDiagnostic(
        endpoint = AnimeDocEndpoint.DETAIL,
        status = AnimeDocRequestStatus.SUCCESS,
        httpStatus = statusCode,
        latencyMs = call.latencyMs,
        parsedOk = true,
        checkedAtMs = clockMs(),
      ),
      backendReachable = true,
      keyConfigured = call.keyConfigured,
      successLevelHint = AnimeDocSuccessLevel.RESPONSE_PARSED_SUCCEEDED,
    )
    return AnimeDocCallResult.Success(parsed, statusCode, call.latencyMs, fromCache = false)
  }

  suspend fun fetchMediaSources(
    backendUrl: String,
    allowLocalDevOrigin: Boolean,
    request: AnimeDocMediaSourcesRequest,
    mediaCacheTtlMinutes: Long = DEFAULT_ANIMEDOC_MEDIA_CACHE_MIN,
    forceRefresh: Boolean = false,
    verifyReachability: Boolean = false,
  ): AnimeDocCallResult<AnimeDocMediaSourcesData> {
    if (request.detailPath.isBlank() || request.subjectId.isBlank()) {
      return AnimeDocCallResult.Failure(
        status = AnimeDocRequestStatus.NO_MAPPING,
        safeMessage = "معلومات الربط detailPath / subjectId غير مكتملة.",
      )
    }
    val cacheKey =
      "media|${request.detailPath}|${request.subjectId}|${request.season}|${request.episode}"
    val now = clockMs()
    val ttlMs =
      mediaCacheTtlMinutes.coerceIn(MIN_ANIMEDOC_MEDIA_CACHE_MIN, MAX_ANIMEDOC_MEDIA_CACHE_MIN) * 60_000L
    val cached = mutex.withLock { mediaSourcesCache[cacheKey] }
    if (!forceRefresh && cached != null && now - cached.cachedAtMs <= ttlMs) {
      val enrichedCached =
        if (verifyReachability) enrichWithReachability(cached.value, allowLocalDevOrigin) else cached.value
      recordMediaDiagnostic(
        data = enrichedCached,
        httpStatus = cached.httpStatus,
        latencyMs = 0L,
        fromCache = true,
      )
      return AnimeDocCallResult.Success(enrichedCached, cached.httpStatus, 0L, fromCache = true)
    }

    val params =
      JSONObject().apply {
        put("detailPath", request.detailPath.trim())
        put("subjectId", request.subjectId.trim())
        put("season", request.season.coerceAtLeast(0))
        put("episode", request.episode.coerceAtLeast(0))
      }
    val call =
      executeProxyRequest(
        backendUrl = backendUrl,
        allowLocalDevOrigin = allowLocalDevOrigin,
        endpoint = AnimeDocEndpoint.MEDIA_SOURCES,
        paramsJson = params,
        cacheKey = cacheKey,
      )
    if (!call.ok || call.envelope == null) {
      recordEndpointDiagnostic(
        AnimeDocEndpointDiagnostic(
          endpoint = AnimeDocEndpoint.MEDIA_SOURCES,
          status = call.failureStatus,
          httpStatus = call.httpStatus,
          latencyMs = call.latencyMs,
          parsedOk = false,
          errorMessage = call.safeError,
          checkedAtMs = clockMs(),
        ),
        backendReachable = call.backendReachable,
        keyConfigured = call.keyConfigured,
        successLevelHint = null,
      )
      return AnimeDocCallResult.Failure(
        status = call.failureStatus,
        httpStatus = call.httpStatus,
        latencyMs = call.latencyMs,
        safeMessage = call.safeError ?: "تعذّر جلب روابط الحلقة من AnimeDoc.",
      )
    }

    val parsed =
      AnimeDocResponseParser.parseMediaSourcesPayload(
        dataAny = call.envelope.dataAny,
        detailPath = request.detailPath,
        subjectId = request.subjectId,
        season = request.season,
        episode = request.episode,
        allowLocalDevOrigin = allowLocalDevOrigin,
        nowMs = clockMs(),
      )
    if (parsed == null) {
      val msg = "نجح الاتصال (HTTP ${call.httpStatus ?: 200}) لكن بنية media-sources غير متوقعة."
      recordEndpointDiagnostic(
        AnimeDocEndpointDiagnostic(
          endpoint = AnimeDocEndpoint.MEDIA_SOURCES,
          status = AnimeDocRequestStatus.PARSE_ERROR,
          httpStatus = call.httpStatus,
          latencyMs = call.latencyMs,
          parsedOk = false,
          errorMessage = msg,
          checkedAtMs = clockMs(),
        ),
        backendReachable = true,
        keyConfigured = call.keyConfigured,
        successLevelHint = AnimeDocSuccessLevel.API_REQUEST_SUCCEEDED,
      )
      return AnimeDocCallResult.Failure(
        status = AnimeDocRequestStatus.PARSE_ERROR,
        httpStatus = call.httpStatus,
        latencyMs = call.latencyMs,
        safeMessage = msg,
      )
    }

    val finalData = if (verifyReachability) enrichWithReachability(parsed, allowLocalDevOrigin) else parsed
    val statusCode = call.httpStatus ?: 200

    // Only cache usable non-error media-sources responses; never cache VIP-locked / completely empty failures as valid cache
    if (finalData.playableDirectCandidates.isNotEmpty()) {
      mutex.withLock {
        mediaSourcesCache[cacheKey] = CachedValue(finalData, statusCode, clockMs())
        trimCache(mediaSourcesCache)
      }
    }

    recordMediaDiagnostic(
      data = finalData,
      httpStatus = statusCode,
      latencyMs = call.latencyMs,
      fromCache = false,
    )

    if (finalData.playableDirectCandidates.isEmpty()) {
      val failStatus =
        when {
          finalData.isVipLocked -> AnimeDocRequestStatus.VIP_LOCKED
          finalData.requiresPaidProxy -> AnimeDocRequestStatus.PROXY_REQUIRED
          else -> AnimeDocRequestStatus.EMPTY
        }
      return AnimeDocCallResult.Failure(
        status = failStatus,
        httpStatus = statusCode,
        latencyMs = call.latencyMs,
        safeMessage = finalData.freePlanBlockedReason ?: failStatus.labelAr,
      )
    }

    return AnimeDocCallResult.Success(finalData, statusCode, call.latencyMs, fromCache = false)
  }

  /**
   * Implements `/api/v2/anime/stream-file/` endpoint client for documented parity & admin check,
   * while strictly keeping ExoPlayer free-plan playback on direct URLs only.
   */
  suspend fun checkStreamFileEndpoint(
    backendUrl: String,
    allowLocalDevOrigin: Boolean,
    request: AnimeDocStreamFileRequest,
  ): AnimeDocCallResult<AnimeDocStreamFileCheckData> {
    val cleanUrl = request.url.trim()
    if (!AnivexaOriginValidator.isSafeStreamUrl(cleanUrl, allowLocalDevOrigin)) {
      return AnimeDocCallResult.Failure(
        status = AnimeDocRequestStatus.FAILED,
        safeMessage = "رابط stream-file غير آمن أو غير صالح.",
      )
    }
    val params = JSONObject().apply { put("url", cleanUrl) }
    val call =
      executeProxyRequest(
        backendUrl = backendUrl,
        allowLocalDevOrigin = allowLocalDevOrigin,
        endpoint = AnimeDocEndpoint.STREAM_FILE,
        paramsJson = params,
        cacheKey = null,
      )
    if (!call.ok) {
      return AnimeDocCallResult.Failure(
        status = call.failureStatus,
        httpStatus = call.httpStatus,
        latencyMs = call.latencyMs,
        safeMessage = call.safeError ?: "تعذّر فحص stream-file.",
      )
    }
    val parsed =
      AnimeDocResponseParser.parseStreamFilePayload(
        dataAny = call.envelope?.dataAny,
        requestedUrl = cleanUrl,
        httpStatus = call.httpStatus,
      )
    return AnimeDocCallResult.Success(parsed, call.httpStatus ?: 200, call.latencyMs)
  }

  suspend fun probeCandidateUrlReachability(
    url: String,
    headers: Map<String, String> = emptyMap(),
  ): Pair<Boolean, Int?> {
    val detailed = probeCandidateUrlDetailed(url = url, headers = headers)
    return detailed.reachable to detailed.httpStatus
  }

  suspend fun probeCandidateUrlDetailed(
    url: String,
    headers: Map<String, String> = emptyMap(),
    expectedSourceType: com.example.data.local.SourceType? = null,
    allowLocalDevOrigin: Boolean = false,
  ): ReachabilityProbeResult =
    withContext(Dispatchers.IO) {
      val cleanUrl = url.trim()
      if (cleanUrl.isBlank()) {
        return@withContext ReachabilityProbeResult(false, null, "رابط فارغ")
      }
      if (!AnivexaOriginValidator.isSafeStreamUrl(cleanUrl, allowLocalDevOrigin)) {
        return@withContext ReachabilityProbeResult(false, null, "رابط غير آمن أو بروتوكول غير مسموح")
      }

      val probeClient =
        okHttpClient.newBuilder()
          .connectTimeout(10, TimeUnit.SECONDS)
          .readTimeout(12, TimeUnit.SECONDS)
          .followRedirects(false)
          .followSslRedirects(false)
          .build()

      fun buildProbeRequest(
        targetUrl: String,
        method: String,
        rangeHeader: String? = null,
        acceptHeader: String? = null,
      ): Request {
        val b = Request.Builder().url(targetUrl)
        var hasUserAgent = false
        headers.forEach { (k, v) ->
          val low = k.lowercase(Locale.US)
          if (low in setOf("referer", "user-agent", "origin")) {
            val cleanVal = v.replace("\r", "").replace("\n", "").trim()
            if (cleanVal.isNotEmpty()) {
              b.header(k, cleanVal)
              if (low == "user-agent") hasUserAgent = true
            }
          }
        }
        if (!hasUserAgent) {
          b.header("User-Agent", DEFAULT_PLAYER_USER_AGENT)
        }
        if (!rangeHeader.isNullOrBlank()) {
          b.header("Range", rangeHeader)
        }
        if (!acceptHeader.isNullOrBlank()) {
          b.header("Accept", acceptHeader)
        }
        return if (method == "HEAD") b.head().build() else b.get().build()
      }

      fun executeFollowingSafeRedirects(
        method: String,
        rangeHeader: String? = null,
        acceptHeader: String? = null,
      ): Pair<okhttp3.Response?, ReachabilityProbeResult?> {
        var currentUrl = cleanUrl
        for (hop in 0..MAX_SAFE_REDIRECTS) {
          val res = probeClient.newCall(buildProbeRequest(currentUrl, method, rangeHeader, acceptHeader)).execute()
          if (res.code in setOf(301, 302, 303, 307, 308)) {
            val loc = res.header("Location")?.trim()
            val redirectTarget =
              if (!loc.isNullOrBlank()) res.request.url.resolve(loc)?.toString() else null
            val code = res.code
            res.close()
            if (redirectTarget.isNullOrBlank() ||
              !AnivexaOriginValidator.isSafeStreamUrl(redirectTarget, allowLocalDevOrigin)
            ) {
              return null to ReachabilityProbeResult(false, code, "تم رفض إعادة التوجيه غير الآمنة (HTTP $code)")
            }
            currentUrl = redirectTarget
            continue
          }
          return res to null
        }
        return null to ReachabilityProbeResult(false, null, "تجاوز الحد الأقصى لإعادة التوجيه")
      }

      fun readPreviewUtf8(res: okhttp3.Response): String {
        val source = res.body?.source() ?: return ""
        source.request(PROBE_PREVIEW_MAX_BYTES)
        val toRead = minOf(source.buffer.size, PROBE_PREVIEW_MAX_BYTES)
        return source.buffer.clone().readByteString(toRead).utf8()
      }

      fun isHtmlResponse(code: Int, contentType: String, preview: String): Boolean {
        val trim = preview.trimStart()
        return contentType.startsWith("text/html") ||
          contentType.startsWith("application/xhtml") ||
          trim.startsWith("<!doctype", ignoreCase = true) ||
          trim.startsWith("<html", ignoreCase = true) ||
          (code in 200..299 && trim.startsWith("<head", ignoreCase = true))
      }

      runCatching {
        if (expectedSourceType == com.example.data.local.SourceType.HLS_M3U8 ||
          expectedSourceType == com.example.data.local.SourceType.DASH_MPD
        ) {
          val accept =
            if (expectedSourceType == com.example.data.local.SourceType.HLS_M3U8) {
              "application/vnd.apple.mpegurl, application/x-mpegURL, text/plain, */*"
            } else {
              "application/dash+xml, application/xml, text/xml, */*"
            }
          val (res, redirectErr) = executeFollowingSafeRedirects("GET", acceptHeader = accept)
          if (redirectErr != null) return@withContext redirectErr
          res!!.use { r ->
            val code = r.code
            val contentType =
              (r.header("Content-Type") ?: r.body?.contentType()?.toString())
                .orEmpty()
                .lowercase(Locale.US)
            if (code !in 200..299 && code != 206) {
              return@withContext ReachabilityProbeResult(false, code, "فشل فحص قائمة البث (HTTP $code)")
            }
            val preview = readPreviewUtf8(r)
            if (isHtmlResponse(code, contentType, preview)) {
              return@withContext ReachabilityProbeResult(false, code, "الرابط أعاد صفحة HTML بدلاً من قائمة البث")
            }
            val trimmed = preview.trim()
            if (expectedSourceType == com.example.data.local.SourceType.HLS_M3U8 &&
              trimmed.isNotEmpty() &&
              !trimmed.contains("#EXTM3U")
            ) {
              return@withContext ReachabilityProbeResult(false, code, "استجابة HLS لا تحتوي #EXTM3U صالحة")
            }
            if (expectedSourceType == com.example.data.local.SourceType.DASH_MPD &&
              trimmed.isNotEmpty() &&
              !trimmed.contains("<MPD", ignoreCase = true)
            ) {
              return@withContext ReachabilityProbeResult(false, code, "استجابة DASH لا تحتوي وسم <MPD> صالحاً")
            }
            return@withContext ReachabilityProbeResult(
              true,
              code,
              "GET محدود ناجح ($code) — بعض الخوادم لا تدعم HEAD",
            )
          }
        }

        val (headRes, headRedirectErr) = executeFollowingSafeRedirects("HEAD")
        if (headRedirectErr != null) return@withContext headRedirectErr
        val headCode =
          headRes!!.use { r ->
            val code = r.code
            val contentType =
              (r.header("Content-Type") ?: r.body?.contentType()?.toString())
                .orEmpty()
                .lowercase(Locale.US)
            if (code in 200..299) {
              if (contentType.startsWith("text/html") || contentType.startsWith("application/xhtml")) {
                return@withContext ReachabilityProbeResult(false, code, "HEAD أعاد HTML بدلاً من ملف فيديو")
              }
              return@withContext ReachabilityProbeResult(true, code, "HEAD ناجح ($code)")
            }
            if (code !in setOf(400, 403, 405, 501)) {
              return@withContext ReachabilityProbeResult(false, code, "HEAD فشل برمز HTTP $code")
            }
            code
          }

        val (getRes, getRedirectErr) = executeFollowingSafeRedirects("GET", rangeHeader = "bytes=0-1023")
        if (getRedirectErr != null) return@withContext getRedirectErr
        getRes!!.use { r ->
          val code = r.code
          val contentType =
            (r.header("Content-Type") ?: r.body?.contentType()?.toString())
              .orEmpty()
              .lowercase(Locale.US)
          if (code !in 200..299 && code != 206) {
            return@withContext ReachabilityProbeResult(
              false,
              code,
              "فشل HEAD ($headCode) و GET Range ($code)",
            )
          }
          val preview = readPreviewUtf8(r)
          if (isHtmlResponse(code, contentType, preview)) {
            return@withContext ReachabilityProbeResult(false, code, "GET Range أعاد صفحة HTML بدلاً من الفيديو")
          }
          ReachabilityProbeResult(
            true,
            code,
            "GET Range ناجح ($code) — قد لا يدعم الخادم HEAD ($headCode)",
          )
        }
      }.getOrElse { err ->
        ReachabilityProbeResult(
          false,
          null,
          "تعذّر الفحص (${err.javaClass.simpleName})",
        )
      }
    }

  private suspend fun enrichWithReachability(
    data: AnimeDocMediaSourcesData,
    allowLocalDevOrigin: Boolean = false,
  ): AnimeDocMediaSourcesData {
    val updated =
      data.candidates.map { cand ->
        if (!cand.isPlayableDirect) {
          cand.copy(reachabilityNote = cand.invalidReason)
        } else {
          val probe =
            probeCandidateUrlDetailed(
              url = cand.url,
              headers = cand.headers,
              expectedSourceType = cand.sourceType,
              allowLocalDevOrigin = allowLocalDevOrigin,
            )
          cand.copy(
            isReachable = probe.reachable,
            reachabilityHttpStatus = probe.httpStatus,
            reachabilityNote = probe.note,
          )
        }
      }
    return data.copy(candidates = updated)
  }

  private suspend fun fetchCatalogEndpoint(
    backendUrl: String,
    allowLocalDevOrigin: Boolean,
    endpoint: AnimeDocEndpoint,
    paramsJson: JSONObject,
    cacheKey: String,
    ttlMs: Long,
    forceRefresh: Boolean,
  ): AnimeDocCallResult<AnimeDocCatalogData> {
    val now = clockMs()
    val cached = mutex.withLock { catalogCache[cacheKey] }
    if (!forceRefresh && cached != null && now - cached.cachedAtMs <= ttlMs) {
      recordEndpointDiagnostic(
        AnimeDocEndpointDiagnostic(
          endpoint = endpoint,
          status = AnimeDocRequestStatus.SUCCESS,
          httpStatus = cached.httpStatus,
          latencyMs = 0L,
          parsedOk = true,
          returnedSourcesCount = cached.value.subjects.size,
          checkedAtMs = now,
          fromCache = true,
        ),
        backendReachable = true,
        keyConfigured = true,
        successLevelHint = AnimeDocSuccessLevel.RESPONSE_PARSED_SUCCEEDED,
      )
      return AnimeDocCallResult.Success(cached.value, cached.httpStatus, 0L, fromCache = true)
    }

    val call =
      executeProxyRequest(
        backendUrl = backendUrl,
        allowLocalDevOrigin = allowLocalDevOrigin,
        endpoint = endpoint,
        paramsJson = paramsJson,
        cacheKey = cacheKey,
      )
    if (!call.ok || call.envelope == null) {
      recordEndpointDiagnostic(
        AnimeDocEndpointDiagnostic(
          endpoint = endpoint,
          status = call.failureStatus,
          httpStatus = call.httpStatus,
          latencyMs = call.latencyMs,
          parsedOk = false,
          errorMessage = call.safeError,
          checkedAtMs = clockMs(),
        ),
        backendReachable = call.backendReachable,
        keyConfigured = call.keyConfigured,
        successLevelHint = null,
      )
      return AnimeDocCallResult.Failure(
        status = call.failureStatus,
        httpStatus = call.httpStatus,
        latencyMs = call.latencyMs,
        safeMessage = call.safeError ?: "تعذّر تنفيذ طلب ${endpoint.path}.",
      )
    }

    val parsed = AnimeDocResponseParser.parseCatalogPayload(endpoint, call.envelope.dataAny)
    if (parsed == null) {
      val msg = "نجح الاتصال لكن تعذّر تحليل استجابة ${endpoint.path}."
      recordEndpointDiagnostic(
        AnimeDocEndpointDiagnostic(
          endpoint = endpoint,
          status = AnimeDocRequestStatus.PARSE_ERROR,
          httpStatus = call.httpStatus,
          latencyMs = call.latencyMs,
          parsedOk = false,
          errorMessage = msg,
          checkedAtMs = clockMs(),
        ),
        backendReachable = true,
        keyConfigured = call.keyConfigured,
        successLevelHint = AnimeDocSuccessLevel.API_REQUEST_SUCCEEDED,
      )
      return AnimeDocCallResult.Failure(
        status = AnimeDocRequestStatus.PARSE_ERROR,
        httpStatus = call.httpStatus,
        latencyMs = call.latencyMs,
        safeMessage = msg,
      )
    }

    val statusCode = call.httpStatus ?: 200
    mutex.withLock {
      catalogCache[cacheKey] = CachedValue(parsed, statusCode, clockMs())
      trimCache(catalogCache)
    }
    recordEndpointDiagnostic(
      AnimeDocEndpointDiagnostic(
        endpoint = endpoint,
        status = if (parsed.subjects.isEmpty() && parsed.suggestionTerms.isEmpty()) AnimeDocRequestStatus.EMPTY else AnimeDocRequestStatus.SUCCESS,
        httpStatus = statusCode,
        latencyMs = call.latencyMs,
        parsedOk = true,
        returnedSourcesCount = parsed.subjects.size,
        checkedAtMs = clockMs(),
      ),
      backendReachable = true,
      keyConfigured = call.keyConfigured,
      successLevelHint = AnimeDocSuccessLevel.RESPONSE_PARSED_SUCCEEDED,
    )
    return AnimeDocCallResult.Success(parsed, statusCode, call.latencyMs, fromCache = false)
  }

  private suspend fun executeProxyRequest(
    backendUrl: String,
    allowLocalDevOrigin: Boolean,
    endpoint: AnimeDocEndpoint,
    paramsJson: JSONObject,
    cacheKey: String?,
  ): RawProxyCall {
    val originCheck = AnivexaOriginValidator.validateOrigin(backendUrl, allowLocalDevOrigin)
    if (!originCheck.isValid) {
      return RawProxyCall(
        ok = false,
        backendReachable = false,
        keyConfigured = null,
        httpStatus = null,
        latencyMs = 0L,
        envelope = null,
        failureStatus = AnimeDocRequestStatus.BACKEND_UNREACHABLE,
        safeError = originCheck.errorAr ?: "رابط الخادم الوسيط لـ AnimeDoc غير صالح.",
      )
    }

    val now = clockMs()
    if (endpoint.consumesUpstreamQuota) {
      var quotaBlockedMsg: String? = null
      mutex.withLock {
        rollDayIfNeededLocked(now)
        if (isQuotaExhaustedLocked(now)) {
          quotaBlockedMsg = "تم استنفاد الحد اليومي المجاني لـ AnimeDoc ($ANIMEDOC_DAILY_FREE_QUOTA طلب/يوم)."
        }
      }
      if (quotaBlockedMsg != null) {
        return RawProxyCall(
          ok = false,
          backendReachable = true,
          keyConfigured = true,
          httpStatus = 429,
          latencyMs = 0L,
          envelope = null,
          failureStatus = AnimeDocRequestStatus.QUOTA_EXHAUSTED,
          safeError = quotaBlockedMsg,
        )
      }
    }

    val dedupKey = cacheKey ?: "${endpoint.path}|$paramsJson"
    var existingDeferred: CompletableDeferred<RawProxyCall>? = null
    val ownedDeferred = CompletableDeferred<RawProxyCall>()
    mutex.withLock {
      val active = inFlight[dedupKey]
      if (active != null) {
        existingDeferred = active
      } else {
        inFlight[dedupKey] = ownedDeferred
      }
    }
    if (existingDeferred != null) {
      return existingDeferred!!.await()
    }

    val outcome =
      try {
        performHttpProxyCall(
          targetUrl = originCheck.normalizedOrigin,
          endpoint = endpoint,
          paramsJson = paramsJson,
        )
      } finally {
        mutex.withLock { inFlight.remove(dedupKey) }
      }
    ownedDeferred.complete(outcome)
    return outcome
  }

  private suspend fun performHttpProxyCall(
    targetUrl: String,
    endpoint: AnimeDocEndpoint,
    paramsJson: JSONObject,
  ): RawProxyCall =
    withContext(Dispatchers.IO) {
      val startedAt = clockMs()
      val requestBodyObj =
        JSONObject().apply {
          put("action", endpoint.path)
          put("params", paramsJson)
        }
      val client =
        okHttpClient.newBuilder()
          .connectTimeout(15, TimeUnit.SECONDS)
          .readTimeout(DEFAULT_ANIMEDOC_TIMEOUT_SECONDS, TimeUnit.SECONDS)
          .build()

      val reqBuilder =
        Request.Builder()
          .url(targetUrl)
          .header("Accept", "application/json")
      if (supabaseAnonKey.isNotBlank()) {
        reqBuilder.header("apikey", supabaseAnonKey)
      }
      val bearer = accessTokenProvider()?.takeIf { it.isNotBlank() } ?: supabaseAnonKey.takeIf { it.isNotBlank() }
      if (bearer != null) {
        reqBuilder.header("Authorization", "Bearer $bearer")
      }
      reqBuilder.post(requestBodyObj.toString().toRequestBody(JSON_MEDIA))

      try {
        client.newCall(reqBuilder.build()).execute().use { response ->
          val body = response.body?.string().orEmpty()
          val elapsed = (clockMs() - startedAt).coerceAtLeast(0L)
          val envelope = AnimeDocResponseParser.unwrapProxyEnvelope(body, response.code, elapsed)
          val effectiveStatus = envelope.httpStatus ?: response.code

          if (endpoint.consumesUpstreamQuota && envelope.backendReachable && envelope.keyConfigured != false) {
            recordQuotaFromResponse(effectiveStatus, envelope.quotaRemaining, elapsed)
          }

          if (effectiveStatus == 429) {
            return@withContext RawProxyCall(
              ok = false,
              backendReachable = envelope.backendReachable,
              keyConfigured = envelope.keyConfigured,
              httpStatus = 429,
              latencyMs = envelope.latencyMs,
              envelope = envelope,
              failureStatus = AnimeDocRequestStatus.RATE_LIMITED,
              safeError = envelope.error ?: "تم بلوغ حد الطلبات (HTTP 429) في AnimeDoc.",
            )
          }

          if (!envelope.ok || effectiveStatus !in 200..299) {
            val status =
              when {
                !envelope.backendReachable -> AnimeDocRequestStatus.BACKEND_UNREACHABLE
                envelope.keyConfigured == false -> AnimeDocRequestStatus.FAILED
                else -> AnimeDocRequestStatus.FAILED
              }
            return@withContext RawProxyCall(
              ok = false,
              backendReachable = envelope.backendReachable,
              keyConfigured = envelope.keyConfigured,
              httpStatus = effectiveStatus,
              latencyMs = envelope.latencyMs,
              envelope = envelope,
              failureStatus = status,
              safeError = envelope.error ?: "فشل الطلب برمز HTTP $effectiveStatus",
            )
          }

          RawProxyCall(
            ok = true,
            backendReachable = envelope.backendReachable,
            keyConfigured = envelope.keyConfigured,
            httpStatus = effectiveStatus,
            latencyMs = envelope.latencyMs,
            envelope = envelope,
            failureStatus = AnimeDocRequestStatus.SUCCESS,
            safeError = null,
          )
        }
      } catch (ce: CancellationException) {
        throw ce
      } catch (e: SocketTimeoutException) {
        RawProxyCall(
          ok = false,
          backendReachable = false,
          keyConfigured = null,
          httpStatus = null,
          latencyMs = (clockMs() - startedAt).coerceAtLeast(0L),
          envelope = null,
          failureStatus = AnimeDocRequestStatus.BACKEND_UNREACHABLE,
          safeError = "انتهت مهلة الاتصال بالخادم الوسيط لـ AnimeDoc.",
        )
      } catch (e: IOException) {
        RawProxyCall(
          ok = false,
          backendReachable = false,
          keyConfigured = null,
          httpStatus = null,
          latencyMs = (clockMs() - startedAt).coerceAtLeast(0L),
          envelope = null,
          failureStatus = AnimeDocRequestStatus.BACKEND_UNREACHABLE,
          safeError = "تعذّر الاتصال بالخادم الوسيط الآمن (${e.javaClass.simpleName}).",
        )
      }
    }

  private suspend fun recordQuotaFromResponse(
    httpStatus: Int,
    quotaRemainingHeader: Int?,
    latencyMs: Long,
  ) {
    val now = clockMs()
    var snapshotDay = ""
    var snapshotUsed = 0
    var snapshotExhaustedUntil = 0L
    mutex.withLock {
      rollDayIfNeededLocked(now)
      requestsUsedToday = (requestsUsedToday + 1).coerceAtMost(999)
      if (quotaRemainingHeader != null && quotaRemainingHeader >= 0) {
        val computedUsed = (ANIMEDOC_DAILY_FREE_QUOTA - quotaRemainingHeader).coerceAtLeast(requestsUsedToday)
        requestsUsedToday = computedUsed
      }
      if (httpStatus == 429 || requestsUsedToday >= ANIMEDOC_DAILY_FREE_QUOTA) {
        quotaExhaustedUntilMs = endOfUtcDayMs(now)
      }
      snapshotDay = currentDayUtc
      snapshotUsed = requestsUsedToday
      snapshotExhaustedUntil = quotaExhaustedUntilMs
    }
    _diagnostics.update {
      it.copy(
        requestsUsedToday = snapshotUsed,
        quotaExhausted = snapshotExhaustedUntil > now || snapshotUsed >= ANIMEDOC_DAILY_FREE_QUOTA,
        lastLatencyMs = latencyMs,
      )
    }
    configStore?.recordAnimeDocQuotaUsage(snapshotDay, snapshotUsed, snapshotExhaustedUntil)
  }

  private fun recordMediaDiagnostic(
    data: AnimeDocMediaSourcesData,
    httpStatus: Int,
    latencyMs: Long,
    fromCache: Boolean,
  ) {
    val now = clockMs()
    val nonEmptyCount = data.candidates.count { it.url.isNotBlank() }
    val reachableCount = data.candidates.count { it.isReachable == true }
    val directCount = data.playableDirectCandidates.size
    val exclusions = data.exclusionCounts()
    val excludedCount = data.candidates.size - directCount
    val candidateDiags =
      data.candidates.map { c ->
        AnimeDocCandidateDiag(
          qualityLabel = c.qualityLabel,
          detectedType = c.sourceType?.name ?: c.formatLabel.ifBlank { "UNKNOWN" },
          hostPreview = hostPreviewOf(c.url),
          isPlayableDirect = c.isPlayableDirect,
          exclusionReason = c.exclusionReason,
          isReachable = c.isReachable,
          reachabilityHttpStatus = c.reachabilityHttpStatus,
          reachabilityNote = c.reachabilityNote ?: c.invalidReason,
        )
      }
    val probeCheckedAny = data.candidates.any { it.isReachable != null }
    val overallReachabilityNote =
      when {
        reachableCount > 0 ->
          data.candidates.firstOrNull { it.isReachable == true }?.reachabilityNote
            ?: "تم التحقق من قابلية الوصول عبر الشبكة"
        probeCheckedAny && directCount > 0 ->
          "قد لا يدعم الخادم HEAD أو رفض الفحص — سيجرّب ExoPlayer الرابط المباشر مباشرة"
        else -> null
      }
    val status =
      when {
        directCount > 0 -> AnimeDocRequestStatus.SUCCESS
        data.isVipLocked -> AnimeDocRequestStatus.VIP_LOCKED
        data.requiresPaidProxy -> AnimeDocRequestStatus.PROXY_REQUIRED
        else -> AnimeDocRequestStatus.EMPTY
      }
    val level =
      when {
        reachableCount > 0 -> AnimeDocSuccessLevel.CANDIDATE_URL_REACHABLE
        nonEmptyCount > 0 -> AnimeDocSuccessLevel.CANDIDATE_URL_FOUND
        data.parsedSuccessfully -> AnimeDocSuccessLevel.RESPONSE_PARSED_SUCCEEDED
        else -> AnimeDocSuccessLevel.API_REQUEST_SUCCEEDED
      }
    _diagnostics.update { cur ->
      cur.copy(
        lastSubjectId = data.subjectId.takeIf { it.isNotBlank() } ?: cur.lastSubjectId,
        lastDetailPathRedacted = redactDetailPath(data.detailPath) ?: cur.lastDetailPathRedacted,
        lastSeason = data.season,
        lastEpisode = data.episode,
        directPlayableCount = directCount,
        excludedCandidatesCount = excludedCount.coerceAtLeast(0),
        exclusionCounts = exclusions,
        candidateDetails = candidateDiags,
        reachabilityNote = overallReachabilityNote ?: cur.reachabilityNote,
      )
    }
    recordEndpointDiagnostic(
      AnimeDocEndpointDiagnostic(
        endpoint = AnimeDocEndpoint.MEDIA_SOURCES,
        status = status,
        httpStatus = httpStatus,
        latencyMs = latencyMs,
        parsedOk = data.parsedSuccessfully,
        returnedSourcesCount = data.candidates.size,
        nonEmptyCandidateUrlsCount = nonEmptyCount,
        reachableUrlsCount = reachableCount,
        subtitlesReturned = data.subtitles.isNotEmpty(),
        errorMessage = data.freePlanBlockedReason,
        checkedAtMs = now,
        fromCache = fromCache,
      ),
      backendReachable = true,
      keyConfigured = true,
      successLevelHint = level,
    )
  }

  private fun recordEndpointDiagnostic(
    entry: AnimeDocEndpointDiagnostic,
    backendReachable: Boolean,
    keyConfigured: Boolean?,
    successLevelHint: AnimeDocSuccessLevel?,
  ) {
    _diagnostics.update { cur ->
      val nextLevel =
        if (successLevelHint != null && successLevelHint.stepOrder > cur.highestSuccessLevel.stepOrder) {
          successLevelHint
        } else {
          cur.highestSuccessLevel
        }
      val nextError =
        if (entry.status != AnimeDocRequestStatus.SUCCESS && !entry.errorMessage.isNullOrBlank()) {
          entry.errorMessage
        } else cur.lastError
      val nextErrorAt =
        if (entry.status != AnimeDocRequestStatus.SUCCESS && !entry.errorMessage.isNullOrBlank()) {
          entry.checkedAtMs
        } else cur.lastErrorAtMs

      cur.copy(
        backendReachable = backendReachable,
        backendKeyConfigured = keyConfigured ?: cur.backendKeyConfigured,
        apiResponseStatus = if (entry.endpoint == AnimeDocEndpoint.STATUS) entry.status else cur.apiResponseStatus,
        searchStatus = if (entry.endpoint == AnimeDocEndpoint.SEARCH) entry.status else cur.searchStatus,
        detailStatus = if (entry.endpoint == AnimeDocEndpoint.DETAIL) entry.status else cur.detailStatus,
        mediaSourcesStatus =
          if (entry.endpoint == AnimeDocEndpoint.MEDIA_SOURCES) entry.status else cur.mediaSourcesStatus,
        lastHttpStatus = entry.httpStatus ?: cur.lastHttpStatus,
        lastLatencyMs = if (entry.latencyMs > 0L) entry.latencyMs else cur.lastLatencyMs,
        returnedSourcesCount =
          if (entry.endpoint == AnimeDocEndpoint.MEDIA_SOURCES) entry.returnedSourcesCount
          else cur.returnedSourcesCount,
        nonEmptyCandidateUrlsCount =
          if (entry.endpoint == AnimeDocEndpoint.MEDIA_SOURCES) entry.nonEmptyCandidateUrlsCount
          else cur.nonEmptyCandidateUrlsCount,
        reachableUrlsCount =
          if (entry.endpoint == AnimeDocEndpoint.MEDIA_SOURCES) entry.reachableUrlsCount
          else cur.reachableUrlsCount,
        subtitlesReturned =
          if (entry.endpoint == AnimeDocEndpoint.MEDIA_SOURCES) entry.subtitlesReturned
          else cur.subtitlesReturned,
        lastError = nextError,
        lastErrorAtMs = nextErrorAt,
        highestSuccessLevel = nextLevel,
        endpointHistory = (listOf(entry) + cur.endpointHistory).take(MAX_HISTORY_ENTRIES),
      )
    }
  }

  private fun rollDayIfNeededLocked(nowMs: Long) {
    val today = utcDayString(nowMs)
    if (today != currentDayUtc) {
      currentDayUtc = today
      requestsUsedToday = 0
      quotaExhaustedUntilMs = 0L
    }
  }

  private fun isQuotaExhaustedLocked(nowMs: Long): Boolean =
    requestsUsedToday >= ANIMEDOC_DAILY_FREE_QUOTA ||
      (quotaExhaustedUntilMs > 0L && nowMs < quotaExhaustedUntilMs)

  private fun <T> trimCache(cache: LinkedHashMap<String, T>) {
    while (cache.size > MAX_CACHE_ENTRIES) {
      val firstKey = cache.entries.firstOrNull()?.key ?: break
      cache.remove(firstKey)
    }
  }

  private fun utcDayString(nowMs: Long): String {
    val fmt = SimpleDateFormat("yyyy-MM-dd", Locale.US)
    fmt.timeZone = TimeZone.getTimeZone("UTC")
    return fmt.format(Date(nowMs))
  }

  private fun endOfUtcDayMs(nowMs: Long): Long {
    val dayMs = 86_400_000L
    return ((nowMs / dayMs) + 1L) * dayMs
  }
}
