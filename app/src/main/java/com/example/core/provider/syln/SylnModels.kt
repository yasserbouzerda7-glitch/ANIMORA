package com.example.core.provider.syln

import android.net.Uri
import com.example.core.security.UrlSafetyValidator
import com.example.data.local.SourceType

/**
 * Current verification status of the external Syln.dev provider.
 *
 * IMPORTANT: Public API documentation, endpoints, JSON schemas, authentication
 * specifications, rate-limit quotas, and playback/embedding licensing terms for
 * syln.dev could NOT be verified (syln.dev and api.syln.dev returned Cloudflare
 * HTTP 523 / unreachable origin, and docs.syln.dev failed DNS resolution).
 *
 * Therefore, this provider MUST remain strictly gated and disabled for live
 * scraping/playback until official Syln.dev documentation and permitted usage
 * are verified and implemented against real contracts.
 */
enum class SylnVerificationStatus {
  UNVERIFIED_DOCS_INACCESSIBLE,
  DISABLED,
  VERIFIED_READY,
}

data class SylnProviderCapabilities(
  val verificationStatus: SylnVerificationStatus = SylnVerificationStatus.UNVERIFIED_DOCS_INACCESSIBLE,
  val isEndpointContractVerified: Boolean = false,
  val isPlaybackPermitted: Boolean = false,
  val supportsAniListMapping: Boolean = false,
  val supportsDirectStream: Boolean = false,
  val supportsOfficialEmbed: Boolean = false,
  val documentedRateLimitPerMinute: Int? = null,
  val documentedMaxQuality: String? = null,
  val missingRequirements: List<String> = DEFAULT_MISSING_REQUIREMENTS,
) {
  fun canFetchEpisodesOrMetadata(): Boolean =
    verificationStatus == SylnVerificationStatus.VERIFIED_READY && isEndpointContractVerified

  fun canResolvePlayableSources(): Boolean =
    canFetchEpisodesOrMetadata() &&
      isPlaybackPermitted &&
      (supportsDirectStream || supportsOfficialEmbed)

  companion object {
    val DEFAULT_MISSING_REQUIREMENTS =
      listOf(
        "توثيق رسمي معلن يحدد Base URL ونقاط النهاية الفعلية لـ Syln.dev",
        "مخطط استجابة JSON الموثق للبحث والحلقات والمصادر",
        "تأكيد دعم الربط الرسمي عبر معرّف AniList ID",
        "نوع المصادقة أو متطلبات مفتاح API وحدود الخطة المجانية",
        "تصريح قانوني وتقني صريح لأنواع البث المسموح تشغيلها أو تضمينها",
      )
  }
}

data class SylnLocalPrefs(
  val enabled: Boolean = false,
  val strictAniListMatchOnly: Boolean = true,
  val lastCheckAtMs: Long = 0L,
  val lastCheckStatus: String = "UNVERIFIED",
  val lastCheckMessage: String = "لم يتم إجراء فحص اتصال بعد",
)

data class SylnProviderSnapshot(
  val prefs: SylnLocalPrefs,
  val capabilities: SylnProviderCapabilities,
  val hasConfiguredBaseUrl: Boolean,
  val hasConfiguredApiKey: Boolean,
) {
  val isEffectivelyActive: Boolean
    get() = prefs.enabled && capabilities.canResolvePlayableSources()
}

data class SylnConnectionTestResult(
  val reachable: Boolean,
  val httpStatus: Int?,
  val checkedAtMs: Long,
  val statusCodeLabel: String,
  val diagnosticMessageAr: String,
  val contractVerified: Boolean = false,
)

data class SylnMatchCriteria(
  val aniListId: Long?,
  val malId: Long? = null,
  val expectedTitle: String,
  val format: String? = null,
  val seasonYear: Int? = null,
)

data class SylnCandidateMatch(
  val remoteAniListId: Long?,
  val remoteMalId: Long? = null,
  val remoteTitle: String,
  val remoteFormat: String? = null,
  val remoteSeasonYear: Int? = null,
)

sealed interface SylnMatchDecision {
  data class Confirmed(val candidate: SylnCandidateMatch) : SylnMatchDecision

  data class Rejected(val reasonAr: String) : SylnMatchDecision
}

/**
 * Enforces safe anime matching rules so unrelated sequels, OVAs, movies, or specials
 * are never silently linked via ambiguous title-only heuristics.
 */
object SylnSafeMatcher {
  fun verifyMatch(
    criteria: SylnMatchCriteria,
    candidate: SylnCandidateMatch?,
    strictAniListMatchOnly: Boolean,
    capabilities: SylnProviderCapabilities,
  ): SylnMatchDecision {
    if (!capabilities.supportsAniListMapping && strictAniListMatchOnly) {
      return SylnMatchDecision.Rejected("ربط AniList ID عبر Syln غير موثّق رسمياً حتى الآن")
    }
    if (candidate == null) {
      return SylnMatchDecision.Rejected("لم يتم العثور على تطابق موثّق في Syln لهذا العمل")
    }
    val expectedAniList = criteria.aniListId
    if (expectedAniList != null && candidate.remoteAniListId != null) {
      if (expectedAniList != candidate.remoteAniListId) {
        return SylnMatchDecision.Rejected(
          "تعارض معرّف AniList (${candidate.remoteAniListId} != $expectedAniList)"
        )
      }
      if (
        !criteria.format.isNullOrBlank() &&
          !candidate.remoteFormat.isNullOrBlank() &&
          !criteria.format.equals(candidate.remoteFormat, ignoreCase = true)
      ) {
        return SylnMatchDecision.Rejected(
          "تعارض نوع الإصدار (${candidate.remoteFormat} بدلاً من ${criteria.format})"
        )
      }
      if (
        criteria.seasonYear != null &&
          candidate.remoteSeasonYear != null &&
          criteria.seasonYear != candidate.remoteSeasonYear
      ) {
        return SylnMatchDecision.Rejected(
          "تعارض سنة الإصدار (${candidate.remoteSeasonYear} بدلاً من ${criteria.seasonYear})"
        )
      }
      return SylnMatchDecision.Confirmed(candidate)
    }

    if (strictAniListMatchOnly) {
      return SylnMatchDecision.Rejected(
        "المطابقة مقيدة بمعرّف AniList المؤكد فقط لتجنب ربط المواسم أو الأفلام بشكل خاطئ"
      )
    }

    // Secondary ID fallback (MAL ID) still requires exact ID + format check; never title-only.
    if (criteria.malId != null && criteria.malId == candidate.remoteMalId) {
      return SylnMatchDecision.Confirmed(candidate)
    }
    return SylnMatchDecision.Rejected(
      "تم رفض المطابقة بالاسم فقط لحماية بيانات المواسم والأوفا والأفلام"
    )
  }
}

sealed interface SylnSourceValidationResult {
  data class Permitted(val cleanUrl: String, val sourceType: SourceType) : SylnSourceValidationResult

  data class Rejected(val reasonAr: String) : SylnSourceValidationResult
}

/**
 * Validates candidate source URLs against ANIMORA security & player compatibility policies.
 * Never attempts to convert embed pages into direct stream links or bypass access controls.
 */
object SylnSourceValidator {
  fun validateForPlayer(
    rawUrl: String?,
    declaredType: SourceType?,
    capabilities: SylnProviderCapabilities,
  ): SylnSourceValidationResult {
    if (!capabilities.isPlaybackPermitted) {
      return SylnSourceValidationResult.Rejected(
        "صلاحيات تشغيل أو تضمين مصادر Syln.dev غير موثّقة أو غير مصرح بها"
      )
    }
    val cleanUrl = rawUrl?.trim().orEmpty()
    if (!UrlSafetyValidator.isSafeHttpsUrl(cleanUrl)) {
      return SylnSourceValidationResult.Rejected("رابط المصدر غير آمن أو لا يبدأ بـ https://")
    }
    val type =
      declaredType
        ?: return SylnSourceValidationResult.Rejected("نوع مصدر التشغيل غير مدعوم في المشغّل")

    val path = runCatching { Uri.parse(cleanUrl).path?.lowercase().orEmpty() }.getOrDefault("")
    return when (type) {
      SourceType.DIRECT_MP4, SourceType.HLS_M3U8, SourceType.DASH_MPD -> {
        if (!capabilities.supportsDirectStream) {
          SylnSourceValidationResult.Rejected("البث المباشر عبر Syln غير مصرح به")
        } else if (type == SourceType.DIRECT_MP4 && (path.endsWith(".html") || path.endsWith(".php"))) {
          SylnSourceValidationResult.Rejected("لا يمكن معاملة صفحة ويب كملف MP4 مباشر")
        } else {
          SylnSourceValidationResult.Permitted(cleanUrl, type)
        }
      }
      SourceType.OFFICIAL_EMBED -> {
        if (!capabilities.supportsOfficialEmbed) {
          SylnSourceValidationResult.Rejected("التضمين الرسمي عبر Syln غير مصرح به")
        } else {
          SylnSourceValidationResult.Permitted(cleanUrl, type)
        }
      }
    }
  }
}
