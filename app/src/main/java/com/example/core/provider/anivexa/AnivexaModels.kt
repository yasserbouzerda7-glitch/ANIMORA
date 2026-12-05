package com.example.core.provider.anivexa

import com.example.core.security.UrlSafetyValidator
import com.example.data.local.SourceType
import java.net.URI
import kotlinx.coroutines.flow.Flow

const val DEFAULT_ANIVEXA_BASE_URL = "https://anivexa-api-lmg8.onrender.com"
const val DEFAULT_ANIVEXA_TIMEOUT_SECONDS = 60L
const val MIN_ANIVEXA_TIMEOUT_SECONDS = 15L
const val MAX_ANIVEXA_TIMEOUT_SECONDS = 90L

data class AnivexaProviderDescriptor(
  val key: String,
  val displayName: String,
  val notesAr: String,
)

/**
 * Exactly the 13 documented provider route keys from Anivexa API documentation,
 * ordered with verified live working & fast HLS/MP4 providers first.
 */
val ANIVEXA_PROVIDERS: List<AnivexaProviderDescriptor> =
  listOf(
    AnivexaProviderDescriptor("anikoto", "AniKoto", "بث HLS سريع مع ترجمات"),
    AnivexaProviderDescriptor("animeheaven", "AnimeHeaven", "بث MP4 مباشر وسريع"),
    AnivexaProviderDescriptor("anipm", "AniPM", "بث HLS سريع"),
    AnivexaProviderDescriptor("reanime", "ReAnime", "يدعم مسار إعادة التوجيه /stream/reanime"),
    AnivexaProviderDescriptor("animeonsen", "AnimeOnsen", "يدعم بث DASH (.mpd) و HLS عبر Media3"),
    AnivexaProviderDescriptor("animegg", "AnimeGG", "مصدر بديل للحلقات"),
    AnivexaProviderDescriptor("anihq", "AniHQ", "مصدر عام للحلقات"),
    AnivexaProviderDescriptor("animenosub", "AnimeNoSub", "مصدر عام للحلقات"),
    AnivexaProviderDescriptor("anizone", "AniZone", "مصدر عام للحلقات"),
    AnivexaProviderDescriptor("aniwaves", "AniWaves", "مصدر عام للحلقات"),
    AnivexaProviderDescriptor("pahenime", "PaheNime", "مصدر عام للحلقات"),
    AnivexaProviderDescriptor("kaa", "KAA", "مصدر عام للحلقات"),
    AnivexaProviderDescriptor("animedunya", "AnimeDunya", "مصدر عام للحلقات"),
  )

val ANIVEXA_PROVIDER_KEYS: Set<String> = ANIVEXA_PROVIDERS.map { it.key }.toSet()

fun anivexaProviderDisplayName(key: String): String =
  ANIVEXA_PROVIDERS.firstOrNull { it.key.equals(key, ignoreCase = true) }?.displayName ?: key

enum class AnivexaHealthState(val labelAr: String) {
  NOT_TESTED("غير مفحوص"),
  REQUEST_PENDING("قيد الفحص"),
  API_REACHABLE("الواجهة متاحة"),
  EMBED_PAGE_REACHABLE("صفحة التضمين متاحة"),
  MANIFEST_VALIDATED("تم التحقق من البث/القائمة"),
  PLAYBACK_CONFIRMED("تم تأكيد التشغيل الفعلي"),
  TEMPORARILY_UNAVAILABLE("غير متاح مؤقتاً"),
  FAILED("فشل الوصول"),
  TIMEOUT("انتهت المهلة"),
  RATE_LIMITED("تجاوز حد الطلبات (429)"),
  UNSUPPORTED("غير مدعوم في المشغل أو محمي"),
}

enum class AnivexaProviderState(val labelAr: String) {
  NOT_TESTED("غير مفحوص"),
  LOADING("جاري الجلب"),
  COLD_STARTING("يستغرق الخادم وقتاً للاستيقاظ (Cold Start)"),
  SUCCESS("متاح"),
  EMPTY("لا توجد حلقات"),
  FAILED("تعذّر الجلب"),
  TIMEOUT("انتهت المهلة"),
  OFFLINE("غير متصل بالإنترنت"),
  UNAVAILABLE("غير متاح مؤقتاً"),
}

enum class AnivexaErrorCategory(val labelAr: String) {
  NONE("لا يوجد"),
  TIMEOUT("انتهاء المهلة"),
  OFFLINE("انقطاع الاتصال"),
  HTTP_4XX("خطأ في الطلب (4xx)"),
  HTTP_5XX("عطل مؤقت في الخادم (5xx)"),
  INVALID_RESPONSE("استجابة غير صالحة"),
  EMPTY_RESULT("قائمة حلقات فارغة"),
  PROVIDER_UNAVAILABLE("المزوّد غير متاح"),
  UNSUPPORTED("تنسيق غير مدعوم أو محمي"),
}

data class AnivexaLocalPrefs(
  val enabled: Boolean = true,
  val baseUrl: String = DEFAULT_ANIVEXA_BASE_URL,
  val allowLocalDevOrigin: Boolean = false,
  val selectedProviders: Set<String> = emptySet(),
  val strictAniListMapping: Boolean = true,
  val timeoutSeconds: Long = DEFAULT_ANIVEXA_TIMEOUT_SECONDS,
  val lastCheckAtMs: Long = 0L,
  val lastCheckState: String = AnivexaHealthState.NOT_TESTED.name,
  val lastCheckMessage: String = "لم يتم ضبط أو فحص خادم Anivexa بعد",
  val lastCheckDurationMs: Long = 0L,
)

data class AnivexaProviderSnapshot(
  val prefs: AnivexaLocalPrefs,
  val isOriginValid: Boolean,
  val originValidationMessageAr: String?,
  val effectiveProviders: List<String>,
  val cooldownRemainingSec: Long = 0L,
) {
  val isReadyForRequests: Boolean
    get() = prefs.enabled && isOriginValid && prefs.baseUrl.isNotBlank()
}

data class AnivexaIdMapping(
  val requestedAnilistId: Long,
  val echoedAnilistId: Long? = null,
  val hasIdMismatch: Boolean = false,
  val malId: Long? = null,
  val tvdbId: Long? = null,
  val tmdbId: Long? = null,
  val kitsuId: Long? = null,
  val anidbId: Long? = null,
)

data class AnivexaNormalizedEpisode(
  val anilistId: Long,
  val providerKey: String,
  val providerEpisodeId: String,
  val episodeNumber: Int?,
  val rawNumberLabel: String? = null,
  val title: String? = null,
  val isSubbed: Boolean? = null,
  val isDubbed: Boolean? = null,
  val isSpecialOrNonInteger: Boolean = false,
)

data class AnivexaProviderResult(
  val providerKey: String,
  val displayName: String = anivexaProviderDisplayName(providerKey),
  val state: AnivexaProviderState,
  val errorCategory: AnivexaErrorCategory = AnivexaErrorCategory.NONE,
  val episodes: List<AnivexaNormalizedEpisode> = emptyList(),
  val errorMessageAr: String? = null,
  val technicalDetails: String? = null,
  val httpStatus: Int? = null,
  val durationMs: Long = 0L,
  val fetchedAtMs: Long = 0L,
  val fromCache: Boolean = false,
)

data class AnivexaAggregateEpisodesResult(
  val anilistId: Long,
  val providerResults: Map<String, AnivexaProviderResult>,
  val episodes: List<AnivexaNormalizedEpisode>,
  val warnings: List<String> = emptyList(),
  val idMapping: AnivexaIdMapping? = null,
  val isColdStarting: Boolean = false,
  val isOfflineStaleFallback: Boolean = false,
  val hasAniListMismatch: Boolean = false,
  val durationMs: Long = 0L,
) {
  val workingProviderKeys: List<String>
    get() = providerResults.values.filter { it.state == AnivexaProviderState.SUCCESS && it.episodes.isNotEmpty() }.map { it.providerKey }
}

sealed interface AnivexaCatalogResult {
  data class Success(
    val anilistId: Long,
    val episodes: List<AnivexaNormalizedEpisode>,
    val warnings: List<String>,
    val fromCache: Boolean = false,
    val isOfflineStaleFallback: Boolean = false,
    val hasAniListMismatch: Boolean = false,
    val duplicateCount: Int = 0,
    val providerDisagreement: Boolean = false,
    val durationMs: Long = 0L,
  ) : AnivexaCatalogResult

  data class Failure(
    val state: AnivexaHealthState,
    val safeMessageAr: String,
    val httpStatus: Int? = null,
    val retryAfterSec: Long? = null,
    val durationMs: Long = 0L,
    val errorCategory: AnivexaErrorCategory = AnivexaErrorCategory.PROVIDER_UNAVAILABLE,
  ) : AnivexaCatalogResult
}

data class AnivexaSubtitleTrack(
  val url: String,
  val label: String,
  val language: String,
)

data class AnivexaWatchSource(
  val providerKey: String,
  val providerEpisodeId: String,
  val track: String,
  val url: String,
  val sourceType: SourceType?,
  val quality: String = "AUTO",
  val isSupported: Boolean = true,
  val unsupportedReasonAr: String? = null,
  val headers: Map<String, String> = emptyMap(),
  val subtitles: List<AnivexaSubtitleTrack> = emptyList(),
  val isActive: Boolean = true,
  val embedUrl: String? = null,
)

sealed interface AnivexaWatchResult {
  data class Success(
    val sources: List<AnivexaWatchSource>,
    val warnings: List<String> = emptyList(),
    val fromCache: Boolean = false,
    val durationMs: Long = 0L,
  ) : AnivexaWatchResult

  data class Failure(
    val state: AnivexaHealthState,
    val safeMessageAr: String,
    val httpStatus: Int? = null,
    val retryAfterSec: Long? = null,
    val durationMs: Long = 0L,
  ) : AnivexaWatchResult
}

data class AnivexaHealthCheckRecord(
  val id: String,
  val checkedAtMs: Long,
  val durationMs: Long,
  val animeId: Long?,
  val episodeNumber: Int?,
  val providerKey: String,
  val checkType: String,
  val state: AnivexaHealthState,
  val httpStatus: Int? = null,
  val safeError: String? = null,
)

data class AnivexaOriginValidation(
  val isValid: Boolean,
  val normalizedOrigin: String = "",
  val errorAr: String? = null,
  val warningAr: String? = null,
)

object AnivexaOriginValidator {
  fun validateOrigin(rawUrl: String, allowLocalDevOrigin: Boolean): AnivexaOriginValidation {
    val trimmed = rawUrl.trim().trimEnd('/')
    if (trimmed.isBlank()) {
      return AnivexaOriginValidation(
        isValid = false,
        errorAr = "لم يتم إدخال عنوان خادم Anivexa. يعمل التطبيق بشكل طبيعي بدونه.",
      )
    }

    val uri =
      runCatching { URI(trimmed) }.getOrNull()
        ?: return AnivexaOriginValidation(isValid = false, errorAr = "تنسيق الرابط غير صالح.")
    val scheme = uri.scheme?.lowercase().orEmpty()
    val host = uri.host?.lowercase().orEmpty()

    if (!uri.userInfo.isNullOrBlank()) {
      return AnivexaOriginValidation(isValid = false, errorAr = "يُمنع تضمين بيانات اعتماد داخل الرابط.")
    }
    if (host.isBlank()) {
      return AnivexaOriginValidation(isValid = false, errorAr = "الرابط لا يحتوي على اسم نطاق صالح.")
    }
    if (host == "169.254.169.254" || host.endsWith(".internal")) {
      return AnivexaOriginValidation(isValid = false, errorAr = "عنوان غير مسموح لأسباب أمنية.")
    }

    if (scheme == "https" && UrlSafetyValidator.isSafeHttpsUrl(trimmed)) {
      val cleanPath = uri.path?.trimEnd('/').orEmpty()
      val origin =
        buildString {
          append("https://")
          append(host)
          if (uri.port != -1 && uri.port != 443) {
            append(':').append(uri.port)
          }
          append(cleanPath)
        }
      return AnivexaOriginValidation(isValid = true, normalizedOrigin = origin)
    }

    if (!allowLocalDevOrigin) {
      return AnivexaOriginValidation(
        isValid = false,
        errorAr =
          if (scheme == "http") {
            "في الوضع القياسي يُقبل HTTPS العام فقط. فعّل خيار «السماح بأصل التطوير المحلي» لاختبار شبكة محلية أو المحاكي."
          } else {
            "الرابط مرفوض أمنياً؛ استخدم خادم HTTPS عام موثوق."
          },
      )
    }

    if (scheme != "http" && scheme != "https") {
      return AnivexaOriginValidation(isValid = false, errorAr = "يُسمح ببروتوكول HTTP أو HTTPS فقط.")
    }

    val isLocalTarget =
      host == "10.0.2.2" ||
        host == "localhost" ||
        host == "127.0.0.1" ||
        host.startsWith("192.168.") ||
        host.startsWith("10.") ||
        host.matches(Regex("^172\\.(1[6-9]|2[0-9]|3[0-1])\\..*"))

    if (!isLocalTarget) {
      return AnivexaOriginValidation(
        isValid = false,
        errorAr = "يُسمح بـ HTTP في وضع المطور فقط للشبكة المحلية أو 10.0.2.2.",
      )
    }

    val cleanPath = uri.path?.trimEnd('/').orEmpty()
    val origin =
      buildString {
        append(scheme).append("://").append(host)
        if (uri.port != -1) {
          append(':').append(uri.port)
        }
        append(cleanPath)
      }
    val warning =
      if (host == "localhost" || host == "127.0.0.1") {
        "تنبيه: على هاتف أندرويد الفعلي يشير localhost إلى الهاتف نفسه؛ استخدم عنوان الكمبيوتر على الشبكة أو 10.0.2.2 في المحاكي."
      } else {
        null
      }
    return AnivexaOriginValidation(isValid = true, normalizedOrigin = origin, warningAr = warning)
  }

  fun isSafeStreamUrl(rawUrl: String, allowLocalDevOrigin: Boolean): Boolean {
    val trimmed = rawUrl.trim()
    if (trimmed.isBlank()) return false
    if (UrlSafetyValidator.isSafeHttpsUrl(trimmed)) return true
    if (!allowLocalDevOrigin) return false
    val uri = runCatching { URI(trimmed) }.getOrNull() ?: return false
    val scheme = uri.scheme?.lowercase().orEmpty()
    val host = uri.host?.lowercase().orEmpty()
    if (scheme != "http" && scheme != "https") return false
    if (!uri.userInfo.isNullOrBlank()) return false
    if (host == "169.254.169.254" || host.endsWith(".internal")) return false
    return host == "10.0.2.2" ||
      host == "localhost" ||
      host == "127.0.0.1" ||
      host.startsWith("192.168.") ||
      host.startsWith("10.") ||
      host.matches(Regex("^172\\.(1[6-9]|2[0-9]|3[0-1])\\..*"))
  }
}

interface AnivexaConfigStore {
  val anivexaConfig: Flow<AnivexaLocalPrefs>

  suspend fun setAnivexaEnabled(enabled: Boolean)

  suspend fun setAnivexaBaseUrl(baseUrl: String)

  suspend fun setAnivexaAllowLocalDevOrigin(allow: Boolean)

  suspend fun setAnivexaSelectedProviders(providers: Set<String>)

  suspend fun setAnivexaStrictAniListMapping(strict: Boolean)

  suspend fun setAnivexaTimeoutSeconds(seconds: Long) {}

  suspend fun recordAnivexaCheckResult(
    checkedAtMs: Long,
    state: String,
    diagnosticMessageAr: String,
    durationMs: Long,
  )
}
