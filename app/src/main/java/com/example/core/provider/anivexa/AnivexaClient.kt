package com.example.core.provider.anivexa

import com.example.core.health.SourceHealthChecker
import com.example.data.local.SourceType
import java.io.IOException
import java.io.InterruptedIOException
import java.net.SocketTimeoutException
import java.net.URLEncoder
import java.util.concurrent.TimeUnit
import kotlin.random.Random
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response

class AnivexaClient(
  private val okHttpClient: OkHttpClient,
  private val clockMs: () -> Long = System::currentTimeMillis,
  private val timeoutSeconds: Long = DEFAULT_TIMEOUT_SECONDS,
  private val catalogTtlMs: Long = DEFAULT_CATALOG_TTL_MS,
  private val watchTtlMs: Long = DEFAULT_WATCH_TTL_MS,
  private val minRequestSpacingMs: Long = DEFAULT_MIN_SPACING_MS,
  private val retryBackoffBaseMs: Long = DEFAULT_RETRY_BACKOFF_BASE_MS,
  private val coldStartNoticeDelayMs: Long = DEFAULT_COLD_START_NOTICE_DELAY_MS,
) {
  companion object {
    const val DEFAULT_TIMEOUT_SECONDS = DEFAULT_ANIVEXA_TIMEOUT_SECONDS
    const val CONNECT_TIMEOUT_SECONDS = 15L
    const val DEFAULT_CATALOG_TTL_MS = 5 * 60_000L
    const val DEFAULT_WATCH_TTL_MS = 2 * 60_000L
    const val DEFAULT_MIN_SPACING_MS = 250L
    const val DEFAULT_RETRY_BACKOFF_BASE_MS = 1_000L
    const val DEFAULT_COLD_START_NOTICE_DELAY_MS = 4_000L
    private const val DEFAULT_RATE_LIMIT_COOLDOWN_SEC = 15L
    private const val MAX_GET_RETRIES = 2
    private const val MAX_CONCURRENT_PROVIDER_FETCHES = 3
  }

  private data class CachedEntry<T>(val value: T, val cachedAtMs: Long)

  private data class HttpFetchResult(
    val ok: Boolean,
    val statusCode: Int? = null,
    val bodyText: String? = null,
    val contentType: String? = null,
    val locationHeader: String? = null,
    val retryAfterSec: Long? = null,
    val failureState: AnivexaHealthState = AnivexaHealthState.FAILED,
    val errorCategory: AnivexaErrorCategory = AnivexaErrorCategory.NONE,
    val safeErrorAr: String? = null,
    val durationMs: Long = 0L,
  )

  private val concurrencySemaphore = Semaphore(MAX_CONCURRENT_PROVIDER_FETCHES)
  private val stateMutex = Mutex()
  private val inFlightRequests = mutableMapOf<String, CompletableDeferred<HttpFetchResult>>()
  private val catalogCache = LinkedHashMap<String, CachedEntry<AnivexaCatalogResult.Success>>()
  private val providerCatalogCache = LinkedHashMap<String, CachedEntry<AnivexaProviderResult>>()
  private val watchCache = LinkedHashMap<String, CachedEntry<AnivexaWatchResult.Success>>()
  private val mapCache = LinkedHashMap<String, CachedEntry<AnivexaIdMapping>>()

  @Volatile private var lastRequestTimestampMs: Long = 0L
  @Volatile private var cooldownUntilMs: Long = 0L

  fun cooldownRemainingSeconds(): Long {
    val diff = cooldownUntilMs - clockMs()
    return if (diff > 0L) ((diff + 999L) / 1000L) else 0L
  }

  fun clearCaches() {
    catalogCache.clear()
    providerCatalogCache.clear()
    watchCache.clear()
    mapCache.clear()
  }

  suspend fun fetchMappings(
    baseOrigin: String,
    allowLocalDevOrigin: Boolean,
    anilistId: Long,
    timeoutSecondsOverride: Long? = null,
  ): AnivexaIdMapping? {
    val validation = AnivexaOriginValidator.validateOrigin(baseOrigin, allowLocalDevOrigin)
    if (!validation.isValid) return null
    val cacheKey = "${validation.normalizedOrigin}|map|$anilistId"
    val now = clockMs()
    val cached = stateMutex.withLock { mapCache[cacheKey] }
    if (cached != null && now - cached.cachedAtMs <= catalogTtlMs) {
      return cached.value
    }

    val url = "${validation.normalizedOrigin}/map/$anilistId"
    val res =
      executeIdempotentGet(
        url = url,
        followRedirects = true,
        isOnline = true,
        timeoutSecondsOverride = timeoutSecondsOverride,
      )
    if (!res.ok || res.bodyText.isNullOrBlank()) return cached?.value
    val mapping = AnivexaResponseParser.parseMapResponse(anilistId, res.bodyText)
    if (mapping != null) {
      stateMutex.withLock {
        mapCache[cacheKey] = CachedEntry(mapping, clockMs())
        trimCache(mapCache, 40)
      }
    }
    return mapping
  }

  suspend fun fetchSingleProviderEpisodes(
    baseOrigin: String,
    allowLocalDevOrigin: Boolean,
    anilistId: Long,
    providerKey: String,
    strictAniListMapping: Boolean,
    isOnline: Boolean = true,
    forceRefresh: Boolean = false,
    timeoutSecondsOverride: Long? = null,
    onSlowColdStart: (() -> Unit)? = null,
  ): AnivexaProviderResult {
    val normalizedProvider = providerKey.trim().lowercase()
    if (normalizedProvider !in ANIVEXA_PROVIDER_KEYS) {
      return AnivexaProviderResult(
        providerKey = normalizedProvider,
        state = AnivexaProviderState.FAILED,
        errorCategory = AnivexaErrorCategory.PROVIDER_UNAVAILABLE,
        errorMessageAr = "مفتاح المزوّد غير مدعوم في التوثيق.",
      )
    }
    val validation = AnivexaOriginValidator.validateOrigin(baseOrigin, allowLocalDevOrigin)
    if (!validation.isValid) {
      return AnivexaProviderResult(
        providerKey = normalizedProvider,
        state = AnivexaProviderState.FAILED,
        errorCategory = AnivexaErrorCategory.INVALID_RESPONSE,
        errorMessageAr = validation.errorAr ?: "عنوان خادم Anivexa غير صالح.",
      )
    }

    val cacheKey = "${validation.normalizedOrigin}|p|$anilistId|$normalizedProvider|$strictAniListMapping"
    val now = clockMs()
    val cached = stateMutex.withLock { providerCatalogCache[cacheKey] }
    if (!forceRefresh && cached != null && now - cached.cachedAtMs <= catalogTtlMs) {
      return cached.value.copy(fromCache = true)
    }
    if (!isOnline) {
      return cached?.value?.copy(fromCache = true)
        ?: AnivexaProviderResult(
          providerKey = normalizedProvider,
          state = AnivexaProviderState.OFFLINE,
          errorCategory = AnivexaErrorCategory.OFFLINE,
          errorMessageAr = "لا يوجد اتصال بالإنترنت حالياً.",
        )
    }

    val route = "${validation.normalizedOrigin}/episodes/$normalizedProvider/$anilistId"
    val res =
      executeIdempotentGet(
        url = route,
        followRedirects = true,
        isOnline = true,
        timeoutSecondsOverride = timeoutSecondsOverride,
        onSlowColdStart = onSlowColdStart,
      )
    if (!res.ok) {
      if (cached != null && !forceRefresh && res.failureState != AnivexaHealthState.RATE_LIMITED) {
        return cached.value.copy(
          fromCache = true,
          technicalDetails = "استُخدمت نسخة محفوظة مؤقتاً بعد فشل التحديث: ${res.safeErrorAr}",
        )
      }
      return mapHttpFailureToProviderResult(normalizedProvider, res)
    }

    val parsed =
      AnivexaResponseParser.parseEpisodesResponse(
        requestedAnilistId = anilistId,
        requestedProviders = listOf(normalizedProvider),
        jsonText = res.bodyText.orEmpty(),
        strictAniListMapping = strictAniListMapping,
      )
    return when (parsed) {
      is AnivexaCatalogResult.Success -> {
        val provEpisodes =
          parsed.episodes
            .filter { it.providerKey.equals(normalizedProvider, ignoreCase = true) || parsed.episodes.all { ep -> ep.providerKey == "anivexa" } }
            .map { if (it.providerKey == "anivexa") it.copy(providerKey = normalizedProvider) else it }
        val result =
          if (provEpisodes.isEmpty()) {
            AnivexaProviderResult(
              providerKey = normalizedProvider,
              state = AnivexaProviderState.EMPTY,
              errorCategory = AnivexaErrorCategory.EMPTY_RESULT,
              episodes = emptyList(),
              errorMessageAr = "لا تتوفر حلقات لهذا العمل لدى ${anivexaProviderDisplayName(normalizedProvider)}.",
              technicalDetails = parsed.warnings.firstOrNull(),
              httpStatus = res.statusCode,
              durationMs = res.durationMs,
              fetchedAtMs = clockMs(),
            )
          } else {
            AnivexaProviderResult(
              providerKey = normalizedProvider,
              state = AnivexaProviderState.SUCCESS,
              errorCategory = AnivexaErrorCategory.NONE,
              episodes = provEpisodes,
              technicalDetails = parsed.warnings.firstOrNull(),
              httpStatus = res.statusCode,
              durationMs = res.durationMs,
              fetchedAtMs = clockMs(),
            )
          }
        // Only cache non-empty valid provider results so retries always hit network on empty/failure
        if (result.state == AnivexaProviderState.SUCCESS) {
          stateMutex.withLock {
            providerCatalogCache[cacheKey] = CachedEntry(result, clockMs())
            trimCache(providerCatalogCache, 120)
          }
        }
        result
      }
      is AnivexaCatalogResult.Failure ->
        AnivexaProviderResult(
          providerKey = normalizedProvider,
          state = AnivexaProviderState.FAILED,
          errorCategory = AnivexaErrorCategory.INVALID_RESPONSE,
          errorMessageAr = parsed.safeMessageAr,
          httpStatus = res.statusCode,
          durationMs = res.durationMs,
          fetchedAtMs = clockMs(),
        )
    }
  }

  /**
   * Fetches episodes separated per provider.
   * Strategy:
   * 1. Use aggregate route `/episodes/{anilistId}` or multi-provider `/episodes/{p1}/{p2}/{anilistId}` first.
   * 2. If aggregate succeeds and contains episodes, split per provider cleanly.
   * 3. If aggregate fails/times out or returns 0 episodes, fallback to per-provider
   *    `/episodes/{provider}/{anilistId}` requests with bounded concurrency (max 3),
   *    reporting working providers immediately via [onProgress] without waiting for all 13 to fail.
   */
  suspend fun fetchEpisodesByProvider(
    baseOrigin: String,
    allowLocalDevOrigin: Boolean,
    anilistId: Long,
    selectedProviders: Set<String>,
    strictAniListMapping: Boolean,
    isOnline: Boolean = true,
    forceRefresh: Boolean = false,
    timeoutSecondsOverride: Long? = null,
    preferredProviderFirst: String? = null,
    onSlowColdStart: (() -> Unit)? = null,
    onProgress: ((AnivexaAggregateEpisodesResult) -> Unit)? = null,
  ): AnivexaAggregateEpisodesResult {
    val startMs = clockMs()
    val validation = AnivexaOriginValidator.validateOrigin(baseOrigin, allowLocalDevOrigin)
    if (!validation.isValid) {
      return AnivexaAggregateEpisodesResult(
        anilistId = anilistId,
        providerResults =
          ANIVEXA_PROVIDERS.associate { desc ->
            desc.key to
              AnivexaProviderResult(
                providerKey = desc.key,
                state = AnivexaProviderState.FAILED,
                errorCategory = AnivexaErrorCategory.INVALID_RESPONSE,
                errorMessageAr = validation.errorAr ?: "عنوان خادم Anivexa غير صالح.",
              )
          },
        episodes = emptyList(),
        warnings = listOfNotNull(validation.errorAr),
      )
    }

    val selectedSet =
      selectedProviders
        .map { it.trim().lowercase() }
        .filter { it in ANIVEXA_PROVIDER_KEYS }
        .toSet()
    val orderedBase =
      ANIVEXA_PROVIDERS
        .map { it.key }
        .let { all -> if (selectedSet.isEmpty()) all else all.filter { it in selectedSet } }
    val requested =
      orderedBase.let { list ->
        val pref = preferredProviderFirst?.trim()?.lowercase()
        if (pref != null && pref in list) listOf(pref) + list.filterNot { it == pref }
        else list
      }

    val resultMap = linkedMapOf<String, AnivexaProviderResult>()
    val now = clockMs()

    if (!forceRefresh) {
      stateMutex.withLock {
        requested.forEach { key ->
          val cKey = "${validation.normalizedOrigin}|p|$anilistId|$key|$strictAniListMapping"
          val cached = providerCatalogCache[cKey]
          if (cached != null && now - cached.cachedAtMs <= catalogTtlMs) {
            resultMap[key] = cached.value.copy(fromCache = true)
          }
        }
      }
      if (resultMap.size == requested.size) {
        val allEps = resultMap.values.flatMap { it.episodes }
        return AnivexaAggregateEpisodesResult(
          anilistId = anilistId,
          providerResults = resultMap,
          episodes = allEps,
          durationMs = clockMs() - startMs,
        )
      }
    }

    if (!isOnline) {
      requested.forEach { key ->
        if (key !in resultMap) {
          resultMap[key] =
            AnivexaProviderResult(
              providerKey = key,
              state = AnivexaProviderState.OFFLINE,
              errorCategory = AnivexaErrorCategory.OFFLINE,
              errorMessageAr = "لا يوجد اتصال بالإنترنت.",
            )
        }
      }
      val allEps = resultMap.values.flatMap { it.episodes }
      return AnivexaAggregateEpisodesResult(
        anilistId = anilistId,
        providerResults = resultMap,
        episodes = allEps,
        isOfflineStaleFallback = allEps.isNotEmpty(),
        durationMs = clockMs() - startMs,
      )
    }

    val missingProviders = requested.filter { it !in resultMap }
    val warnings = mutableListOf<String>()
    var hasMismatch = false
    var coldStarted = false
    val coldStartWrapper: () -> Unit = {
      coldStarted = true
      onSlowColdStart?.invoke()
    }

    // If only 1 provider is missing, fetch it directly via /episodes/{provider}/{anilistId}
    if (missingProviders.size == 1) {
      val single =
        fetchSingleProviderEpisodes(
          baseOrigin = validation.normalizedOrigin,
          allowLocalDevOrigin = allowLocalDevOrigin,
          anilistId = anilistId,
          providerKey = missingProviders.first(),
          strictAniListMapping = strictAniListMapping,
          isOnline = true,
          forceRefresh = forceRefresh,
          timeoutSecondsOverride = timeoutSecondsOverride,
          onSlowColdStart = coldStartWrapper,
        )
      resultMap[missingProviders.first()] = single
      val snapshot =
        AnivexaAggregateEpisodesResult(
          anilistId = anilistId,
          providerResults = resultMap.toMap(),
          episodes = resultMap.values.flatMap { it.episodes },
          warnings = warnings,
          isColdStarting = coldStarted,
          durationMs = (clockMs() - startMs).coerceAtLeast(0L),
        )
      onProgress?.invoke(snapshot)
      return snapshot
    }

    // Try aggregate route first for multi-provider lookup
    val aggregateRoute =
      if (selectedProviders.isEmpty()) {
        "${validation.normalizedOrigin}/episodes/$anilistId"
      } else {
        "${validation.normalizedOrigin}/episodes/${missingProviders.sorted().joinToString("/")}/$anilistId"
      }

    val aggRes =
      executeIdempotentGet(
        url = aggregateRoute,
        followRedirects = true,
        isOnline = true,
        timeoutSecondsOverride = timeoutSecondsOverride,
        onSlowColdStart = coldStartWrapper,
      )

    var aggregateWorked = false
    if (aggRes.ok) {
      val parsed =
        AnivexaResponseParser.parseEpisodesResponse(
          requestedAnilistId = anilistId,
          requestedProviders = missingProviders,
          jsonText = aggRes.bodyText.orEmpty(),
          strictAniListMapping = strictAniListMapping,
        )
      if (parsed is AnivexaCatalogResult.Success) {
        hasMismatch = parsed.hasAniListMismatch
        warnings.addAll(parsed.warnings)
        val byProvider = parsed.episodes.groupBy { it.providerKey.lowercase() }
        if (byProvider.isNotEmpty()) {
          aggregateWorked = true
          missingProviders.forEach { key ->
            val eps = byProvider[key].orEmpty()
            val pRes =
              if (eps.isNotEmpty()) {
                AnivexaProviderResult(
                  providerKey = key,
                  state = AnivexaProviderState.SUCCESS,
                  errorCategory = AnivexaErrorCategory.NONE,
                  episodes = eps,
                  httpStatus = aggRes.statusCode,
                  durationMs = aggRes.durationMs,
                  fetchedAtMs = clockMs(),
                )
              } else {
                AnivexaProviderResult(
                  providerKey = key,
                  state = AnivexaProviderState.EMPTY,
                  errorCategory = AnivexaErrorCategory.EMPTY_RESULT,
                  errorMessageAr = "لا توجد حلقات من ${anivexaProviderDisplayName(key)} في الاستجابة المجمعة.",
                  httpStatus = aggRes.statusCode,
                  durationMs = aggRes.durationMs,
                  fetchedAtMs = clockMs(),
                )
              }
            resultMap[key] = pRes
            if (pRes.state == AnivexaProviderState.SUCCESS) {
              stateMutex.withLock {
                val cKey = "${validation.normalizedOrigin}|p|$anilistId|$key|$strictAniListMapping"
                providerCatalogCache[cKey] = CachedEntry(pRes, clockMs())
                trimCache(providerCatalogCache, 120)
              }
            }
          }
          // Also retain any extra documented providers returned by /episodes/{id}
          byProvider.forEach { (key, eps) ->
            if (key !in resultMap && key in ANIVEXA_PROVIDER_KEYS && eps.isNotEmpty()) {
              val pRes =
                AnivexaProviderResult(
                  providerKey = key,
                  state = AnivexaProviderState.SUCCESS,
                  episodes = eps,
                  httpStatus = aggRes.statusCode,
                  durationMs = aggRes.durationMs,
                  fetchedAtMs = clockMs(),
                )
              resultMap[key] = pRes
            }
          }
          val partial =
            AnivexaAggregateEpisodesResult(
              anilistId = anilistId,
              providerResults = resultMap.toMap(),
              episodes = resultMap.values.flatMap { it.episodes },
              warnings = warnings.distinct(),
              isColdStarting = coldStarted,
              hasAniListMismatch = hasMismatch,
              durationMs = (clockMs() - startMs).coerceAtLeast(0L),
            )
          onProgress?.invoke(partial)
        }
      }
    }

    // Fallback to per-provider routes with bounded concurrency when aggregate failed/timed out/empty
    // (Skip individual storm if aggregate rate-limited us with 429)
    if (!aggregateWorked && aggRes.failureState != AnivexaHealthState.RATE_LIMITED) {
      val fallbackCandidates =
        if (selectedProviders.isEmpty()) missingProviders.take(DEFAULT_FALLBACK_PROVIDERS_LIMIT)
        else missingProviders

      val progressMutex = Mutex()
      val fetchSemaphore = Semaphore(MAX_CONCURRENT_PROVIDER_FETCHES)
      coroutineScope {
        fallbackCandidates
          .map { key ->
            async {
              fetchSemaphore.withPermit {
                val pRes =
                  fetchSingleProviderEpisodes(
                    baseOrigin = validation.normalizedOrigin,
                    allowLocalDevOrigin = allowLocalDevOrigin,
                    anilistId = anilistId,
                    providerKey = key,
                    strictAniListMapping = strictAniListMapping,
                    isOnline = true,
                    forceRefresh = forceRefresh,
                    timeoutSecondsOverride = timeoutSecondsOverride,
                    onSlowColdStart = coldStartWrapper,
                  )
                progressMutex.withLock {
                  resultMap[key] = pRes
                  onProgress?.invoke(
                    AnivexaAggregateEpisodesResult(
                      anilistId = anilistId,
                      providerResults = resultMap.toMap(),
                      episodes = resultMap.values.flatMap { it.episodes },
                      warnings = warnings.distinct(),
                      isColdStarting = coldStarted,
                      hasAniListMismatch = hasMismatch,
                      durationMs = (clockMs() - startMs).coerceAtLeast(0L),
                    )
                  )
                }
              }
            }
          }
          .awaitAll()
      }

      // Mark any unqueried providers explicitly as NOT_TESTED if only prioritized subset ran
      missingProviders.forEach { key ->
        if (key !in resultMap) {
          resultMap[key] =
            AnivexaProviderResult(
              providerKey = key,
              state = AnivexaProviderState.NOT_TESTED,
              errorMessageAr = "لم يُفحص بعد — اضغط على اسم المزوّد لجلبه مباشرة.",
            )
        }
      }
    } else if (!aggregateWorked) {
      val aggFailure = mapHttpFailureToProviderResult("anihq", aggRes)
      missingProviders.forEach { key ->
        if (key !in resultMap) {
          resultMap[key] = aggFailure.copy(providerKey = key, displayName = anivexaProviderDisplayName(key))
        }
      }
    }

    return AnivexaAggregateEpisodesResult(
      anilistId = anilistId,
      providerResults = resultMap.toMap(),
      episodes = resultMap.values.flatMap { it.episodes },
      warnings = warnings.distinct(),
      isColdStarting = coldStarted,
      hasAniListMismatch = hasMismatch,
      durationMs = (clockMs() - startMs).coerceAtLeast(0L),
    )
  }

  suspend fun fetchEpisodes(
    baseOrigin: String,
    allowLocalDevOrigin: Boolean,
    anilistId: Long,
    selectedProviders: Set<String>,
    strictAniListMapping: Boolean,
    isOnline: Boolean = true,
    forceRefresh: Boolean = false,
    timeoutSecondsOverride: Long? = null,
    onSlowColdStart: (() -> Unit)? = null,
  ): AnivexaCatalogResult {
    val validation = AnivexaOriginValidator.validateOrigin(baseOrigin, allowLocalDevOrigin)
    if (!validation.isValid) {
      return AnivexaCatalogResult.Failure(
        state = AnivexaHealthState.FAILED,
        safeMessageAr = validation.errorAr ?: "عنوان خادم Anivexa غير صالح.",
        errorCategory = AnivexaErrorCategory.INVALID_RESPONSE,
      )
    }

    val safeProviders =
      selectedProviders.map { it.trim().lowercase() }.filter { it in ANIVEXA_PROVIDER_KEYS }.sorted()
    val cacheKey = "${validation.normalizedOrigin}|ep|$anilistId|${safeProviders.joinToString(",")}|$strictAniListMapping"
    val now = clockMs()
    val cached = stateMutex.withLock { catalogCache[cacheKey] }

    if (!forceRefresh && cached != null && now - cached.cachedAtMs <= catalogTtlMs) {
      return cached.value.copy(fromCache = true, isOfflineStaleFallback = false)
    }
    if (!isOnline) {
      return cached?.value?.copy(
        fromCache = true,
        isOfflineStaleFallback = true,
        warnings = cached.value.warnings + "وضع عدم الاتصال: يتم عرض بيانات مؤقتة محفوظة مسبقاً.",
      )
        ?: AnivexaCatalogResult.Failure(
          state = AnivexaHealthState.TEMPORARILY_UNAVAILABLE,
          safeMessageAr = "لا يوجد اتصال بالشبكة ولا توجد بيانات مؤقتة محفوظة من Anivexa.",
          errorCategory = AnivexaErrorCategory.OFFLINE,
        )
    }

    val route =
      if (safeProviders.isEmpty()) {
        "${validation.normalizedOrigin}/episodes/$anilistId"
      } else {
        "${validation.normalizedOrigin}/episodes/${safeProviders.joinToString("/")}/$anilistId"
      }

    val res =
      executeIdempotentGet(
        url = route,
        followRedirects = true,
        isOnline = true,
        timeoutSecondsOverride = timeoutSecondsOverride,
        onSlowColdStart = onSlowColdStart,
      )
    if (!res.ok) {
      if (cached != null && !forceRefresh && res.failureState != AnivexaHealthState.RATE_LIMITED) {
        return cached.value.copy(
          fromCache = true,
          isOfflineStaleFallback = true,
          warnings =
            cached.value.warnings +
              "تعذّر التحديث من Anivexa (${res.safeErrorAr ?: res.failureState.labelAr}) — عرض نسخة مؤقتة.",
        )
      }
      return AnivexaCatalogResult.Failure(
        state = res.failureState,
        safeMessageAr = res.safeErrorAr ?: res.failureState.labelAr,
        httpStatus = res.statusCode,
        retryAfterSec = res.retryAfterSec,
        durationMs = res.durationMs,
        errorCategory = res.errorCategory,
      )
    }

    val parsed =
      AnivexaResponseParser.parseEpisodesResponse(
        requestedAnilistId = anilistId,
        requestedProviders = safeProviders,
        jsonText = res.bodyText.orEmpty(),
        strictAniListMapping = strictAniListMapping,
      )
    return when (parsed) {
      is AnivexaCatalogResult.Success -> {
        val withDuration = parsed.copy(durationMs = res.durationMs)
        // Do not cache empty episode lists for long TTL
        if (withDuration.episodes.isNotEmpty()) {
          stateMutex.withLock {
            catalogCache[cacheKey] = CachedEntry(withDuration, clockMs())
            trimCache(catalogCache, 40)
          }
        }
        withDuration
      }
      is AnivexaCatalogResult.Failure -> parsed.copy(durationMs = res.durationMs)
    }
  }

  suspend fun fetchWatchSources(
    baseOrigin: String,
    allowLocalDevOrigin: Boolean,
    providerKey: String,
    anilistId: Long,
    track: String,
    providerEpisodeId: String,
    isOnline: Boolean = true,
    timeoutSecondsOverride: Long? = null,
    onSlowColdStart: (() -> Unit)? = null,
  ): AnivexaWatchResult {
    val normalizedProvider = providerKey.trim().lowercase()
    if (normalizedProvider !in ANIVEXA_PROVIDER_KEYS) {
      return AnivexaWatchResult.Failure(
        state = AnivexaHealthState.UNSUPPORTED,
        safeMessageAr = "مفتاح المزوّد غير مدرج ضمن قائمة مزوّدي Anivexa الموثقين.",
      )
    }
    if (providerEpisodeId.isBlank()) {
      return AnivexaWatchResult.Failure(
        state = AnivexaHealthState.FAILED,
        safeMessageAr = "معرّف الحلقة الخاص بالمزوّد مفقود ولا يمكن تخمينه.",
      )
    }
    val safeTrack = if (track.lowercase() == "dub") "dub" else "sub"
    val validation = AnivexaOriginValidator.validateOrigin(baseOrigin, allowLocalDevOrigin)
    if (!validation.isValid) {
      return AnivexaWatchResult.Failure(
        state = AnivexaHealthState.FAILED,
        safeMessageAr = validation.errorAr ?: "عنوان خادم Anivexa غير صالح.",
      )
    }

    val cacheKey = "${validation.normalizedOrigin}|w|$normalizedProvider|$anilistId|$safeTrack|$providerEpisodeId"
    val now = clockMs()
    val cached = stateMutex.withLock { watchCache[cacheKey] }
    if (cached != null && now - cached.cachedAtMs <= watchTtlMs) {
      return cached.value.copy(fromCache = true)
    }
    if (!isOnline) {
      return cached?.value?.copy(fromCache = true)
        ?: AnivexaWatchResult.Failure(
          state = AnivexaHealthState.TEMPORARILY_UNAVAILABLE,
          safeMessageAr = "لا يوجد اتصال بالشبكة لجلب مصادر الحلقة من Anivexa.",
        )
    }

    val cleanEpPath = providerEpisodeId.trim().trimStart('/')
    val url =
      if (cleanEpPath.startsWith("watch/", ignoreCase = true)) {
        val segments = cleanEpPath.split('/').toMutableList()
        if (segments.size >= 5 && (segments[3].equals("sub", true) || segments[3].equals("dub", true))) {
          segments[3] = safeTrack
        }
        "${validation.normalizedOrigin}/${segments.joinToString("/")}"
      } else {
        val encodedEpId = URLEncoder.encode(providerEpisodeId, "UTF-8").replace("+", "%20")
        "${validation.normalizedOrigin}/watch/$normalizedProvider/$anilistId/$safeTrack/$encodedEpId"
      }
    val res =
      executeIdempotentGet(
        url = url,
        followRedirects = true,
        isOnline = true,
        timeoutSecondsOverride = timeoutSecondsOverride,
        onSlowColdStart = onSlowColdStart,
      )
    if (!res.ok) {
      return AnivexaWatchResult.Failure(
        state = res.failureState,
        safeMessageAr = res.safeErrorAr ?: res.failureState.labelAr,
        httpStatus = res.statusCode,
        retryAfterSec = res.retryAfterSec,
        durationMs = res.durationMs,
      )
    }

    val parsed =
      AnivexaResponseParser.parseWatchResponse(
        providerKey = normalizedProvider,
        providerEpisodeId = providerEpisodeId,
        track = safeTrack,
        jsonText = res.bodyText.orEmpty(),
        allowLocalDevOrigin = allowLocalDevOrigin,
      )
    return when (parsed) {
      is AnivexaWatchResult.Success -> {
        val withDuration = parsed.copy(durationMs = res.durationMs)
        if (withDuration.sources.any { it.isSupported }) {
          stateMutex.withLock {
            watchCache[cacheKey] = CachedEntry(withDuration, clockMs())
            trimCache(watchCache, 60)
          }
        }
        withDuration
      }
      is AnivexaWatchResult.Failure -> parsed.copy(durationMs = res.durationMs)
    }
  }

  /**
   * Safe redirect inspection for documented `/stream/reanime/:id/sub|dub/:ep` route.
   * Never forwards cookies/credentials and strictly validates redirect target before returning it.
   */
  suspend fun inspectReanimeStreamRedirect(
    baseOrigin: String,
    allowLocalDevOrigin: Boolean,
    anilistId: Long,
    track: String,
    providerEpisodeId: String,
    timeoutSecondsOverride: Long? = null,
  ): AnivexaWatchResult {
    val validation = AnivexaOriginValidator.validateOrigin(baseOrigin, allowLocalDevOrigin)
    if (!validation.isValid) {
      return AnivexaWatchResult.Failure(
        state = AnivexaHealthState.FAILED,
        safeMessageAr = validation.errorAr ?: "عنوان خادم Anivexa غير صالح.",
      )
    }
    val safeTrack = if (track.lowercase() == "dub") "dub" else "sub"
    val cleanId =
      providerEpisodeId.trim().let { raw ->
        if (raw.trimStart('/').startsWith("watch/", ignoreCase = true)) raw.substringAfterLast('/')
        else raw
      }
    val encodedEpId = URLEncoder.encode(cleanId, "UTF-8").replace("+", "%20")
    val url = "${validation.normalizedOrigin}/stream/reanime/$anilistId/$safeTrack/$encodedEpId"
    val res =
      executeIdempotentGet(
        url = url,
        followRedirects = false,
        isOnline = true,
        timeoutSecondsOverride = timeoutSecondsOverride,
      )

    val location = res.locationHeader
    if (res.statusCode in 300..399 && !location.isNullOrBlank()) {
      if (!AnivexaOriginValidator.isSafeStreamUrl(location, allowLocalDevOrigin)) {
        return AnivexaWatchResult.Failure(
          state = AnivexaHealthState.UNSUPPORTED,
          safeMessageAr = "وجهة إعادة التوجيه من ReAnime غير آمنة أو محجوبة أمنياً.",
          httpStatus = res.statusCode,
          durationMs = res.durationMs,
        )
      }
      val type =
        when {
          location.contains(".m3u8", ignoreCase = true) -> SourceType.HLS_M3U8
          location.contains(".mpd", ignoreCase = true) -> SourceType.DASH_MPD
          location.contains(".mp4", ignoreCase = true) -> SourceType.DIRECT_MP4
          else -> SourceType.OFFICIAL_EMBED
        }
      return AnivexaWatchResult.Success(
        sources =
          listOf(
            AnivexaWatchSource(
              providerKey = "reanime",
              providerEpisodeId = providerEpisodeId,
              track = safeTrack,
              url = location,
              sourceType = type,
              isSupported = true,
            )
          ),
        durationMs = res.durationMs,
      )
    }

    if (res.ok && !res.bodyText.isNullOrBlank()) {
      return AnivexaResponseParser.parseWatchResponse(
        providerKey = "reanime",
        providerEpisodeId = providerEpisodeId,
        track = safeTrack,
        jsonText = res.bodyText,
        allowLocalDevOrigin = allowLocalDevOrigin,
      )
    }

    return AnivexaWatchResult.Failure(
      state = res.failureState,
      safeMessageAr = res.safeErrorAr ?: "تعذّر فحص مسار البث من ReAnime.",
      httpStatus = res.statusCode,
      durationMs = res.durationMs,
    )
  }

  suspend fun probeOrigin(
    baseOrigin: String,
    allowLocalDevOrigin: Boolean,
    testAnilistId: Long = 1L,
    timeoutSecondsOverride: Long? = null,
  ): AnivexaHealthCheckRecord {
    val startMs = clockMs()
    val validation = AnivexaOriginValidator.validateOrigin(baseOrigin, allowLocalDevOrigin)
    if (!validation.isValid) {
      return AnivexaHealthCheckRecord(
        id = "anivexa_origin_$startMs",
        checkedAtMs = startMs,
        durationMs = 0L,
        animeId = testAnilistId,
        episodeNumber = null,
        providerKey = "anivexa_api",
        checkType = "ORIGIN_PROBE",
        state = AnivexaHealthState.FAILED,
        safeError = validation.errorAr,
      )
    }

    // Use documented lightweight endpoint /map/{id} to verify origin reachability honestly
    val probeUrl = "${validation.normalizedOrigin}/map/$testAnilistId"
    val res =
      executeIdempotentGet(
        url = probeUrl,
        followRedirects = true,
        isOnline = true,
        timeoutSecondsOverride = timeoutSecondsOverride,
      )
    val state =
      when {
        res.ok -> AnivexaHealthState.API_REACHABLE
        res.statusCode == 404 -> AnivexaHealthState.API_REACHABLE // server responded to documented route shape
        else -> res.failureState
      }
    val safeMsg =
      when (state) {
        AnivexaHealthState.API_REACHABLE ->
          buildString {
            append("الخادم متاح واستجاب عبر /map/$testAnilistId (${res.statusCode ?: 200}).")
            validation.warningAr?.let { append(" ").append(it) }
          }
        else -> res.safeErrorAr ?: state.labelAr
      }
    return AnivexaHealthCheckRecord(
      id = "anivexa_origin_$startMs",
      checkedAtMs = startMs,
      durationMs = res.durationMs,
      animeId = testAnilistId,
      episodeNumber = null,
      providerKey = "anivexa_api",
      checkType = "ORIGIN_PROBE",
      state = state,
      httpStatus = res.statusCode,
      safeError = safeMsg,
    )
  }

  suspend fun probeWatchSource(
    source: AnivexaWatchSource,
    animeId: Long?,
    episodeNumber: Int?,
    allowLocalDevOrigin: Boolean,
    timeoutSecondsOverride: Long? = null,
  ): AnivexaHealthCheckRecord {
    val startMs = clockMs()
    if (!source.isSupported || source.sourceType == null) {
      return AnivexaHealthCheckRecord(
        id = "anivexa_src_${source.providerKey}_$startMs",
        checkedAtMs = startMs,
        durationMs = 0L,
        animeId = animeId,
        episodeNumber = episodeNumber,
        providerKey = source.providerKey,
        checkType = "STREAM_VERIFY",
        state = AnivexaHealthState.UNSUPPORTED,
        safeError = source.unsupportedReasonAr ?: AnivexaHealthState.UNSUPPORTED.labelAr,
      )
    }
    if (!AnivexaOriginValidator.isSafeStreamUrl(source.url, allowLocalDevOrigin)) {
      return AnivexaHealthCheckRecord(
        id = "anivexa_src_${source.providerKey}_$startMs",
        checkedAtMs = startMs,
        durationMs = 0L,
        animeId = animeId,
        episodeNumber = episodeNumber,
        providerKey = source.providerKey,
        checkType = "STREAM_VERIFY",
        state = AnivexaHealthState.UNSUPPORTED,
        safeError = "الرابط مرفوض من التحقق الأمني للمشغل.",
      )
    }

    val res =
      executeIdempotentGet(
        url = source.url,
        followRedirects = true,
        isOnline = true,
        headerOnly = source.sourceType == SourceType.DIRECT_MP4,
        timeoutSecondsOverride = timeoutSecondsOverride,
        extraHeaders = source.headers,
      )
    val state =
      when {
        !res.ok -> res.failureState
        source.sourceType == SourceType.OFFICIAL_EMBED -> AnivexaHealthState.EMBED_PAGE_REACHABLE
        source.sourceType == SourceType.HLS_M3U8 -> {
          val body = res.bodyText.orEmpty()
          if (body.trimStart().startsWith("#EXTM3U", ignoreCase = true)) {
            AnivexaHealthState.MANIFEST_VALIDATED
          } else {
            AnivexaHealthState.FAILED
          }
        }
        source.sourceType == SourceType.DASH_MPD -> {
          val body = res.bodyText.orEmpty()
          if (body.contains("<MPD", ignoreCase = true)) {
            AnivexaHealthState.MANIFEST_VALIDATED
          } else {
            AnivexaHealthState.FAILED
          }
        }
        source.sourceType == SourceType.DIRECT_MP4 -> {
          val ct = res.contentType?.lowercase().orEmpty()
          if (ct.contains("text/html")) AnivexaHealthState.FAILED
          else AnivexaHealthState.MANIFEST_VALIDATED
        }
        else -> AnivexaHealthState.UNSUPPORTED
      }

    val detailMsg =
      when (state) {
        AnivexaHealthState.EMBED_PAGE_REACHABLE ->
          "صفحة التضمين متاحة (لا يضمن التشغيل الكامل داخل WebView)."
        AnivexaHealthState.MANIFEST_VALIDATED ->
          "تم التحقق من استجابة البث/القائمة تقنياً (${source.sourceType.name}) — بانتظار تأكيد التشغيل في المشغل."
        AnivexaHealthState.FAILED ->
          res.safeErrorAr ?: "الاستجابة لا تطابق ملف بث فيديو أو قائمة HLS/DASH صالحة."
        else -> res.safeErrorAr ?: state.labelAr
      }

    return AnivexaHealthCheckRecord(
      id = "anivexa_src_${source.providerKey}_$startMs",
      checkedAtMs = startMs,
      durationMs = res.durationMs,
      animeId = animeId,
      episodeNumber = episodeNumber,
      providerKey = source.providerKey,
      checkType = "STREAM_VERIFY",
      state = state,
      httpStatus = res.statusCode,
      safeError = detailMsg,
    )
  }

  private fun mapHttpFailureToProviderResult(
    providerKey: String,
    res: HttpFetchResult,
  ): AnivexaProviderResult {
    val state =
      when {
        res.statusCode == 404 || res.statusCode == 410 -> AnivexaProviderState.UNAVAILABLE
        res.failureState == AnivexaHealthState.TIMEOUT -> AnivexaProviderState.TIMEOUT
        res.failureState == AnivexaHealthState.RATE_LIMITED ||
          res.failureState == AnivexaHealthState.TEMPORARILY_UNAVAILABLE -> AnivexaProviderState.UNAVAILABLE
        res.errorCategory == AnivexaErrorCategory.OFFLINE -> AnivexaProviderState.OFFLINE
        else -> AnivexaProviderState.FAILED
      }
    return AnivexaProviderResult(
      providerKey = providerKey,
      state = state,
      errorCategory = res.errorCategory,
      episodes = emptyList(),
      errorMessageAr = res.safeErrorAr ?: state.labelAr,
      technicalDetails = res.statusCode?.let { "HTTP $it" },
      httpStatus = res.statusCode,
      durationMs = res.durationMs,
      fetchedAtMs = clockMs(),
    )
  }

  private suspend fun executeIdempotentGet(
    url: String,
    followRedirects: Boolean,
    isOnline: Boolean,
    headerOnly: Boolean = false,
    timeoutSecondsOverride: Long? = null,
    onSlowColdStart: (() -> Unit)? = null,
    extraHeaders: Map<String, String> = emptyMap(),
  ): HttpFetchResult {
    if (!isOnline) {
      return HttpFetchResult(
        ok = false,
        failureState = AnivexaHealthState.TEMPORARILY_UNAVAILABLE,
        errorCategory = AnivexaErrorCategory.OFFLINE,
        safeErrorAr = "لا يوجد اتصال بالإنترنت حالياً.",
      )
    }

    val remaining = cooldownRemainingSeconds()
    if (remaining > 0L) {
      return HttpFetchResult(
        ok = false,
        statusCode = 429,
        retryAfterSec = remaining,
        failureState = AnivexaHealthState.RATE_LIMITED,
        errorCategory = AnivexaErrorCategory.HTTP_4XX,
        safeErrorAr = "تم تفعيل التهدئة بعد تجاوز الحد: انتظر $remaining ثانية.",
      )
    }

    val effectiveTimeoutSec =
      (timeoutSecondsOverride ?: timeoutSeconds).coerceIn(
        MIN_ANIVEXA_TIMEOUT_SECONDS,
        MAX_ANIVEXA_TIMEOUT_SECONDS,
      )
    val headerSig = extraHeaders.entries.sortedBy { it.key }.joinToString(",") { "${it.key}=${it.value}" }
    val dedupKey = "${if (headerOnly) "HEAD_RANGE" else "GET"}|$followRedirects|$effectiveTimeoutSec|$headerSig|$url"
    var createdNewDeferred = false
    val deferred =
      stateMutex.withLock {
        val existing = inFlightRequests[dedupKey]
        if (existing != null) {
          existing
        } else {
          createdNewDeferred = true
          CompletableDeferred<HttpFetchResult>().also { inFlightRequests[dedupKey] = it }
        }
      }

    if (!createdNewDeferred) {
      return deferred.await()
    }

    return try {
      val result =
        coroutineScope {
          val coldStartJob =
            if (onSlowColdStart != null) {
              launch {
                delay(coldStartNoticeDelayMs)
                onSlowColdStart.invoke()
              }
            } else {
              null
            }
          try {
            concurrencySemaphore.withPermit {
              performSpacingWait()
              runGetWithRetries(
                url = url,
                followRedirects = followRedirects,
                headerOnly = headerOnly,
                effectiveTimeoutSec = effectiveTimeoutSec,
                extraHeaders = extraHeaders,
              )
            }
          } finally {
            coldStartJob?.cancel()
          }
        }
      deferred.complete(result)
      result
    } catch (ce: CancellationException) {
      deferred.cancel(ce)
      throw ce
    } catch (t: Throwable) {
      val fail =
        HttpFetchResult(
          ok = false,
          failureState = AnivexaHealthState.FAILED,
          errorCategory = AnivexaErrorCategory.PROVIDER_UNAVAILABLE,
          safeErrorAr = sanitizeSafeMessage(t.localizedMessage) ?: "فشل الطلب الخارجي.",
        )
      deferred.complete(fail)
      fail
    } finally {
      stateMutex.withLock {
        inFlightRequests.remove(dedupKey)
      }
    }
  }

  private suspend fun performSpacingWait() {
    val waitMs =
      stateMutex.withLock {
        val now = clockMs()
        val earliest = lastRequestTimestampMs + minRequestSpacingMs
        val delta = (earliest - now).coerceAtLeast(0L)
        lastRequestTimestampMs = now + delta
        delta
      }
    if (waitMs > 0L) {
      delay(waitMs)
    }
  }

  private suspend fun runGetWithRetries(
    url: String,
    followRedirects: Boolean,
    headerOnly: Boolean,
    effectiveTimeoutSec: Long,
    extraHeaders: Map<String, String> = emptyMap(),
  ): HttpFetchResult {
    var attempt = 0
    var lastResult: HttpFetchResult? = null
    while (attempt <= MAX_GET_RETRIES) {
      val res = performSingleRequest(url, followRedirects, headerOnly, effectiveTimeoutSec, extraHeaders)
      lastResult = res
      if (res.ok || res.statusCode in 300..399) return res
      // Never retry 429 or any 4xx client error
      if (res.failureState == AnivexaHealthState.RATE_LIMITED || (res.statusCode != null && res.statusCode in 400..499)) {
        return res
      }
      val isRetryable =
        res.failureState == AnivexaHealthState.TIMEOUT ||
          (res.statusCode != null && res.statusCode >= 500) ||
          (res.statusCode == null && res.failureState == AnivexaHealthState.TEMPORARILY_UNAVAILABLE)

      if (!isRetryable || attempt == MAX_GET_RETRIES) {
        return res
      }
      attempt++
      val expDelay = retryBackoffBaseMs * (1L shl (attempt - 1))
      val jitter = if (retryBackoffBaseMs > 0L) Random.nextLong(0L, 250L) else 0L
      if (expDelay + jitter > 0L) {
        delay(expDelay + jitter)
      }
    }
    return lastResult
      ?: HttpFetchResult(
        ok = false,
        failureState = AnivexaHealthState.FAILED,
        errorCategory = AnivexaErrorCategory.PROVIDER_UNAVAILABLE,
        safeErrorAr = "فشل الطلب.",
      )
  }

  private suspend fun performSingleRequest(
    url: String,
    followRedirects: Boolean,
    headerOnly: Boolean,
    effectiveTimeoutSec: Long,
    extraHeaders: Map<String, String> = emptyMap(),
  ): HttpFetchResult =
    withContext(Dispatchers.IO) {
      val start = clockMs()
      val client =
        okHttpClient
          .newBuilder()
          .connectTimeout(minOf(CONNECT_TIMEOUT_SECONDS, effectiveTimeoutSec), TimeUnit.SECONDS)
          .readTimeout(effectiveTimeoutSec, TimeUnit.SECONDS)
          .writeTimeout(effectiveTimeoutSec, TimeUnit.SECONDS)
          .callTimeout(effectiveTimeoutSec + 5L, TimeUnit.SECONDS)
          .followRedirects(followRedirects)
          .followSslRedirects(followRedirects)
          .build()

      val defaultUa =
        if (extraHeaders.isNotEmpty()) {
          "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Mobile Safari/537.36"
        } else {
          "ANIMORA-Android/1.0"
        }
      val reqBuilder =
        Request.Builder()
          .url(url)
          .header("Accept", "application/json, application/vnd.apple.mpegurl, application/dash+xml, */*")
          .header("User-Agent", extraHeaders["User-Agent"] ?: defaultUa)
      extraHeaders["Referer"]?.let { reqBuilder.header("Referer", it) }
      extraHeaders["Origin"]?.let { reqBuilder.header("Origin", it) }
      if (headerOnly) {
        reqBuilder.header("Range", "bytes=0-1023")
      }

      try {
        client.newCall(reqBuilder.build()).execute().use { resp ->
          val duration = (clockMs() - start).coerceAtLeast(0L)
          handleResponse(resp, duration, headerOnly)
        }
      } catch (ce: CancellationException) {
        throw ce
      } catch (_: SocketTimeoutException) {
        HttpFetchResult(
          ok = false,
          failureState = AnivexaHealthState.TIMEOUT,
          errorCategory = AnivexaErrorCategory.TIMEOUT,
          safeErrorAr = "انتهت مهلة الاتصال بالخادم (${effectiveTimeoutSec}ث) — قد يكون الخادم قيد الاستيقاظ.",
          durationMs = (clockMs() - start).coerceAtLeast(0L),
        )
      } catch (_: InterruptedIOException) {
        HttpFetchResult(
          ok = false,
          failureState = AnivexaHealthState.TIMEOUT,
          errorCategory = AnivexaErrorCategory.TIMEOUT,
          safeErrorAr = "انتهت مهلة الاستجابة (${effectiveTimeoutSec}ث).",
          durationMs = (clockMs() - start).coerceAtLeast(0L),
        )
      } catch (ioe: IOException) {
        HttpFetchResult(
          ok = false,
          failureState = AnivexaHealthState.TEMPORARILY_UNAVAILABLE,
          errorCategory = AnivexaErrorCategory.OFFLINE,
          safeErrorAr = sanitizeSafeMessage(ioe.localizedMessage) ?: "تعذّر الوصول إلى الخادم حالياً.",
          durationMs = (clockMs() - start).coerceAtLeast(0L),
        )
      }
    }

  private fun handleResponse(
    resp: Response,
    durationMs: Long,
    headerOnly: Boolean,
  ): HttpFetchResult {
    val code = resp.code
    val contentType = resp.header("Content-Type")
    val location = resp.header("Location")

    if (code == 429) {
      val retrySec =
        resp.header("Retry-After")?.trim()?.toLongOrNull()?.coerceIn(1L, 300L)
          ?: DEFAULT_RATE_LIMIT_COOLDOWN_SEC
      cooldownUntilMs = maxOf(cooldownUntilMs, clockMs() + retrySec * 1000L)
      return HttpFetchResult(
        ok = false,
        statusCode = code,
        retryAfterSec = retrySec,
        failureState = AnivexaHealthState.RATE_LIMITED,
        errorCategory = AnivexaErrorCategory.HTTP_4XX,
        safeErrorAr = "الخادم طلب التهدئة (HTTP 429): انتظر $retrySec ثانية.",
        durationMs = durationMs,
      )
    }

    if (code in 300..399 && !location.isNullOrBlank()) {
      return HttpFetchResult(
        ok = false,
        statusCode = code,
        locationHeader = location,
        contentType = contentType,
        failureState = AnivexaHealthState.API_REACHABLE,
        durationMs = durationMs,
      )
    }

    if (code !in 200..299) {
      val state =
        when (code) {
          in 500..599 -> AnivexaHealthState.TEMPORARILY_UNAVAILABLE
          401, 403 -> AnivexaHealthState.UNSUPPORTED
          else -> AnivexaHealthState.FAILED
        }
      val category =
        when (code) {
          in 500..599 -> AnivexaErrorCategory.HTTP_5XX
          in 400..499 -> AnivexaErrorCategory.HTTP_4XX
          else -> AnivexaErrorCategory.PROVIDER_UNAVAILABLE
        }
      return HttpFetchResult(
        ok = false,
        statusCode = code,
        contentType = contentType,
        failureState = state,
        errorCategory = category,
        safeErrorAr =
          when (code) {
            401, 403 -> "رفض الخادم الطلب أو فرض حماية وصول (HTTP $code)."
            404 -> "المورد غير موجود على المسار المحدد (HTTP 404)."
            in 500..599 -> "عطل مؤقت في خادم Anivexa (HTTP $code)."
            else -> "فشل الطلب برمز HTTP $code."
          },
        durationMs = durationMs,
      )
    }

    val bodyText =
      if (headerOnly) {
        null
      } else {
        // Bounded read max 512 KB to protect memory from unexpected huge HTML/payloads
        resp.body?.source()?.let { source ->
          source.request(512L * 1024L)
          val bytesToRead = minOf(source.buffer.size, 512L * 1024L)
          source.buffer.clone().readUtf8(bytesToRead)
        }
      }

    return HttpFetchResult(
      ok = true,
      statusCode = code,
      bodyText = bodyText,
      contentType = contentType,
      durationMs = durationMs,
    )
  }

  private fun sanitizeSafeMessage(raw: String?): String? {
    val base = SourceHealthChecker.sanitizeErrorText(raw) ?: return null
    return base
      .replace(Regex("(?i)(token|apikey|key|secret|cookie|authorization)=[^&\\s]+"), "$1=[REDACTED]")
      .take(180)
  }

  private fun <V> trimCache(map: LinkedHashMap<String, V>, maxSize: Int) {
    while (map.size > maxSize) {
      val firstKey = map.entries.firstOrNull()?.key ?: break
      map.remove(firstKey)
    }
  }
}

private const val DEFAULT_FALLBACK_PROVIDERS_LIMIT = 6
