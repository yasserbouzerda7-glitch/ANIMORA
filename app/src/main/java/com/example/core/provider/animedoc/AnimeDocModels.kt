package com.example.core.provider.animedoc

import com.example.core.player.ExternalSubtitleTrack
import com.example.data.local.SourceType
import kotlinx.coroutines.flow.Flow

const val ANIMEDOC_DAILY_FREE_QUOTA = 20
const val DEFAULT_ANIMEDOC_CATALOG_CACHE_MIN = 180L
const val DEFAULT_ANIMEDOC_MEDIA_CACHE_MIN = 10L
const val MIN_ANIMEDOC_MEDIA_CACHE_MIN = 1L
const val MAX_ANIMEDOC_MEDIA_CACHE_MIN = 30L
const val DEFAULT_ANIMEDOC_TIMEOUT_SECONDS = 25L

enum class AnimeDocEndpoint(val path: String, val method: String, val consumesUpstreamQuota: Boolean) {
  STATUS("status", "GET", false),
  HOME("home", "GET", true),
  SECTION("section", "GET", true),
  TRENDING("trending", "GET", true),
  BROWSE("browse", "GET", true),
  SUGGEST("suggest", "POST", true),
  SEARCH("search", "POST", true),
  DETAIL("detail", "GET", true),
  MEDIA_SOURCES("media-sources", "GET", true),
  STREAM_FILE("stream-file", "GET", true),
}

/**
 * Distinct verification levels requested in Phase 7 — never conflate HTTP 200 with actual playback.
 */
enum class AnimeDocSuccessLevel(val labelAr: String, val stepOrder: Int) {
  NOT_TESTED("لم يتم الاختبار بعد", 0),
  API_REQUEST_SUCCEEDED("1. نجح طلب الواجهة (API 200)", 1),
  RESPONSE_PARSED_SUCCEEDED("2. تم تحليل الاستجابة بنجاح", 2),
  CANDIDATE_URL_FOUND("3. تم العثور على رابط مرشح", 3),
  CANDIDATE_URL_REACHABLE("4. الرابط المرشح قابل للوصول", 4),
  ACTUAL_PLAYBACK_SUCCEEDED("5. نجح التشغيل الفعلي على الجهاز", 5),
}

enum class AnimeDocRequestStatus(val labelAr: String) {
  NOT_TESTED("غير مفحوص"),
  SUCCESS("نجح"),
  PARSE_ERROR("فشل تحليل البنية"),
  NO_MAPPING("بلا ربط مطابق"),
  EMPTY("فارغ"),
  VIP_LOCKED("مقفل (VIP)"),
  PROXY_REQUIRED("يتطلب Stream Proxy (غير متاح بالمجاني)"),
  QUOTA_EXHAUSTED("استُنفدت الحصة اليومية (20/يوم)"),
  RATE_LIMITED("تم تقييد الطلبات (429)"),
  BACKEND_UNREACHABLE("تعذّر الوصول للخادم الوسيط"),
  FAILED("فشل الطلب"),
}

data class AnimeDocLocalPrefs(
  val enabled: Boolean = true,
  val backendUrl: String = "",
  val allowLocalDevOrigin: Boolean = false,
  val mediaSourcesCacheTtlMinutes: Long = DEFAULT_ANIMEDOC_MEDIA_CACHE_MIN,
  val catalogCacheTtlMinutes: Long = DEFAULT_ANIMEDOC_CATALOG_CACHE_MIN,
  val requestsUsedToday: Int = 0,
  val quotaWindowDayUtc: String = "",
  val quotaExhaustedUntilMs: Long = 0L,
  val lastCheckAtMs: Long = 0L,
  val lastCheckStatus: String = AnimeDocRequestStatus.NOT_TESTED.name,
  val lastCheckMessage: String = "لم يتم فحص اتصال AnimeDoc بعد",
  val lastCheckHttpStatus: Int? = null,
  val lastCheckLatencyMs: Long = 0L,
)

data class AnimeDocSectionRequest(
  val id: String? = null,
  val section: String? = null,
  val genre: String? = null,
  val kind: String? = null,
  val country: String? = null,
  val year: Int? = null,
  val sort: String? = null,
)

data class AnimeDocTrendingRequest(
  val page: Int = 1,
  val perPage: Int = 20,
)

data class AnimeDocBrowseRequest(
  val channelId: String? = null,
  val sort: String? = null,
  val genre: String? = null,
  val page: Int = 1,
  val perPage: Int = 20,
)

data class AnimeDocSuggestRequest(
  val keyword: String,
  val perPage: Int = 10,
)

data class AnimeDocSearchRequest(
  val keyword: String,
  val page: Int = 1,
  val perPage: Int = 10,
  val subjectType: Int? = null,
)

data class AnimeDocDetailRequest(
  val detailPath: String,
)

data class AnimeDocMediaSourcesRequest(
  val detailPath: String,
  val subjectId: String,
  val season: Int,
  val episode: Int,
)

data class AnimeDocStreamFileRequest(
  val url: String,
)

data class AnimeDocSubjectSummary(
  val subjectId: String,
  val detailPath: String,
  val title: String,
  val subjectType: Int? = null,
  val coverUrl: String? = null,
  val releaseYear: Int? = null,
  val totalSeasons: Int? = null,
  val totalEpisodes: Int? = null,
  val rating: Double? = null,
  val description: String? = null,
)

data class AnimeDocSeasonSummary(
  val seasonNumber: Int,
  val maxEpisode: Int? = null,
  val title: String? = null,
)

data class AnimeDocEpisodeItem(
  val seasonNumber: Int,
  val episodeNumber: Int,
  val title: String? = null,
  val isVipLocked: Boolean = false,
)

data class AnimeDocCatalogData(
  val endpoint: AnimeDocEndpoint,
  val subjects: List<AnimeDocSubjectSummary>,
  val suggestionTerms: List<String> = emptyList(),
  val sectionTitles: List<String> = emptyList(),
  val hasMore: Boolean? = null,
  val parsedSuccessfully: Boolean = true,
)

data class AnimeDocDetailData(
  val subjectId: String,
  val detailPath: String,
  val title: String,
  val subjectType: Int? = null,
  val coverUrl: String? = null,
  val releaseYear: Int? = null,
  val description: String? = null,
  val seasons: List<AnimeDocSeasonSummary> = emptyList(),
  val episodes: List<AnimeDocEpisodeItem> = emptyList(),
  val parsedSuccessfully: Boolean = true,
)

enum class AnimeDocExclusionReason(val labelAr: String) {
  VIP_LOCKED("مقفل (VIP)"),
  EMPTY_URL("رابط فارغ"),
  INVALID_SCHEME("مخطط/رابط غير آمن"),
  EXPIRED("انتهت الصلاحية"),
  EMBED_HTML("صفحة تضمين HTML"),
  PAID_PROXY_REQUIRED("يتطلب Stream Proxy"),
  UNKNOWN_FORMAT("تنسيق غير معروف"),
}

data class AnimeDocCandidateDiag(
  val qualityLabel: String,
  val detectedType: String,
  val hostPreview: String,
  val isPlayableDirect: Boolean,
  val exclusionReason: AnimeDocExclusionReason? = null,
  val isReachable: Boolean? = null,
  val reachabilityHttpStatus: Int? = null,
  val reachabilityNote: String? = null,
)

data class AnimeDocMediaCandidate(
  val url: String,
  val qualityLabel: String = "AUTO",
  val resolutionPx: Int? = null,
  val formatLabel: String = "",
  val mimeType: String? = null,
  val sourceType: SourceType? = null,
  val isVipLocked: Boolean = false,
  val isExpiredOrInvalid: Boolean = false,
  val requiresStreamProxy: Boolean = false,
  val invalidReason: String? = null,
  val exclusionReason: AnimeDocExclusionReason? = null,
  val headers: Map<String, String> = emptyMap(),
  val isPlayableDirect: Boolean = false,
  val isReachable: Boolean? = null,
  val reachabilityHttpStatus: Int? = null,
  val reachabilityNote: String? = null,
)

data class AnimeDocMediaSourcesData(
  val detailPath: String,
  val subjectId: String,
  val season: Int,
  val episode: Int,
  val candidates: List<AnimeDocMediaCandidate>,
  val subtitles: List<ExternalSubtitleTrack>,
  val isVipLocked: Boolean = false,
  val requiresPaidProxy: Boolean = false,
  val freePlanBlockedReason: String? = null,
  val parsedSuccessfully: Boolean = true,
) {
  val playableDirectCandidates: List<AnimeDocMediaCandidate>
    get() = candidates.filter { it.isPlayableDirect && !it.isVipLocked && !it.isExpiredOrInvalid && !it.requiresStreamProxy }

  fun exclusionCounts(): Map<AnimeDocExclusionReason, Int> =
    candidates.mapNotNull { it.exclusionReason }.groupingBy { it }.eachCount()
}

data class AnimeDocStreamFileCheckData(
  val requestedUrl: String,
  val available: Boolean,
  val statusCode: Int? = null,
  val contentType: String? = null,
  val message: String? = null,
)

data class AnimeDocMapping(
  val anilistId: Long,
  val animeTitle: String,
  val subjectId: String,
  val detailPath: String,
  val matchedTitle: String,
  val confidenceScore: Int,
  val mappedAtMs: Long,
  val seasonCountHint: Int? = null,
  val mappingNotes: String? = null,
) {
  fun isValid(): Boolean =
    anilistId > 0L && subjectId.isNotBlank() && detailPath.isNotBlank()
}

data class AnimeDocEndpointDiagnostic(
  val endpoint: AnimeDocEndpoint,
  val status: AnimeDocRequestStatus,
  val httpStatus: Int? = null,
  val latencyMs: Long = 0L,
  val parsedOk: Boolean = false,
  val returnedSourcesCount: Int = 0,
  val nonEmptyCandidateUrlsCount: Int = 0,
  val reachableUrlsCount: Int = 0,
  val subtitlesReturned: Boolean = false,
  val errorMessage: String? = null,
  val checkedAtMs: Long = 0L,
  val fromCache: Boolean = false,
)

data class AnimeDocDiagnosticsSnapshot(
  val backendReachable: Boolean? = null,
  val backendKeyConfigured: Boolean? = null,
  val apiResponseStatus: AnimeDocRequestStatus = AnimeDocRequestStatus.NOT_TESTED,
  val searchStatus: AnimeDocRequestStatus = AnimeDocRequestStatus.NOT_TESTED,
  val detailStatus: AnimeDocRequestStatus = AnimeDocRequestStatus.NOT_TESTED,
  val mediaSourcesStatus: AnimeDocRequestStatus = AnimeDocRequestStatus.NOT_TESTED,
  val lastHttpStatus: Int? = null,
  val lastLatencyMs: Long = 0L,
  val returnedSourcesCount: Int = 0,
  val nonEmptyCandidateUrlsCount: Int = 0,
  val reachableUrlsCount: Int = 0,
  val directPlayableCount: Int = 0,
  val excludedCandidatesCount: Int = 0,
  val exclusionCounts: Map<AnimeDocExclusionReason, Int> = emptyMap(),
  val candidateDetails: List<AnimeDocCandidateDiag> = emptyList(),
  val reachabilityNote: String? = null,
  val lastAnimeId: Long? = null,
  val lastSubjectId: String? = null,
  val lastDetailPathRedacted: String? = null,
  val lastSeason: Int? = null,
  val lastEpisode: Int? = null,
  val subtitlesReturned: Boolean = false,
  val lastError: String? = null,
  val lastErrorAtMs: Long = 0L,
  val devicePlaybackTested: Boolean = false,
  val devicePlaybackSucceeded: Boolean = false,
  val playerState: String = "IDLE",
  val exoPlayerErrorCode: String? = null,
  val exoPlayerErrorMessage: String? = null,
  val activePlaybackSource: String? = null,
  val bufferingStartedAtMs: Long? = null,
  val playerReadyAtMs: Long? = null,
  val highestSuccessLevel: AnimeDocSuccessLevel = AnimeDocSuccessLevel.NOT_TESTED,
  val requestsUsedToday: Int = 0,
  val dailyQuotaLimit: Int = ANIMEDOC_DAILY_FREE_QUOTA,
  val quotaExhausted: Boolean = false,
  val endpointHistory: List<AnimeDocEndpointDiagnostic> = emptyList(),
)

data class AnimeDocProviderSnapshot(
  val prefs: AnimeDocLocalPrefs,
  val isBackendUrlValid: Boolean,
  val backendValidationMessageAr: String?,
  val effectiveBackendUrl: String,
  val diagnostics: AnimeDocDiagnosticsSnapshot,
  val mappingsCount: Int = 0,
) {
  val isReadyForRequests: Boolean
    get() = prefs.enabled && isBackendUrlValid && effectiveBackendUrl.isNotBlank()
}

sealed interface AnimeDocCallResult<out T> {
  data class Success<T>(
    val data: T,
    val httpStatus: Int,
    val latencyMs: Long,
    val fromCache: Boolean = false,
  ) : AnimeDocCallResult<T>

  data class Failure(
    val status: AnimeDocRequestStatus,
    val httpStatus: Int? = null,
    val latencyMs: Long = 0L,
    val safeMessage: String,
    val quotaRemaining: Int? = null,
  ) : AnimeDocCallResult<Nothing>
}

interface AnimeDocConfigStore {
  val animeDocConfig: Flow<AnimeDocLocalPrefs>

  suspend fun setAnimeDocEnabled(enabled: Boolean)

  suspend fun setAnimeDocBackendUrl(url: String)

  suspend fun setAnimeDocAllowLocalDevOrigin(allow: Boolean)

  suspend fun setAnimeDocMediaCacheTtlMinutes(minutes: Long)

  suspend fun recordAnimeDocQuotaUsage(dayUtc: String, usedCount: Int, exhaustedUntilMs: Long)

  suspend fun recordAnimeDocCheckResult(
    checkedAtMs: Long,
    status: String,
    diagnosticMessageAr: String,
    httpStatus: Int?,
    latencyMs: Long,
  )
}
