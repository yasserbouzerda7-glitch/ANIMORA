package com.example.core.provider.addons

import com.example.core.player.ExternalSubtitleTrack
import com.example.data.local.SourceType
import kotlinx.coroutines.flow.Flow

enum class AddonSlotType(val labelAr: String) {
  METADATA("بيانات ومعرّفات"),
  CATALOG("كتالوج وعروض"),
  STREAM("بث مباشر"),
  SUBTITLE("ترجمات"),
}

enum class AddonHealthStatus(val labelAr: String) {
  NOT_TESTED("لم يُفحص بعد"),
  ONLINE("متصل ويعمل"),
  NEEDS_CONFIG("يتطلب تهيئة Debrid/رابط مخصّص"),
  UNREACHABLE("تعذّر الاتصال"),
  ERROR("خطأ استجابة"),
}

data class DefaultAddonDefinition(
  val slotId: String,
  val adminTitle: String,
  val defaultNativeAlias: String,
  val slotType: AddonSlotType,
  val defaultManifestUrl: String,
  val adminDescriptionAr: String,
  val defaultPriorityOrder: Int,
)

object PreconnectedAddonDefaults {
  const val SLOT_KITSU = "kitsu_meta"
  const val SLOT_TMDB = "tmdb_catalog"
  const val SLOT_MEDIAFUSION = "mediafusion_stream"
  const val SLOT_COMET = "comet_stream"
  const val SLOT_OPENSUBTITLES = "opensubtitles_sub"

  val ALL: List<DefaultAddonDefinition> =
    listOf(
      DefaultAddonDefinition(
        slotId = SLOT_KITSU,
        adminTitle = "Anime Kitsu",
        defaultNativeAlias = "خادم البيانات الأساسي",
        slotType = AddonSlotType.METADATA,
        defaultManifestUrl = "https://anime-kitsu.strem.fun/manifest.json",
        adminDescriptionAr = "ربط تلقائي لمعرّفات Kitsu و IMDb وكتالوج الأنمي (يعمل مجاناً بدون مفتاح)",
        defaultPriorityOrder = 1,
      ),
      DefaultAddonDefinition(
        slotId = SLOT_TMDB,
        adminTitle = "Cyberflix / TMDB",
        defaultNativeAlias = "كتالوج العروض العالمي",
        slotType = AddonSlotType.CATALOG,
        defaultManifestUrl = "https://94c8cb9f702d-tmdb-addon.baby-beamup.club/manifest.json",
        adminDescriptionAr = "كتالوج بديل محدث لـ Cyberflix عبر TMDB لجلب المعرّفات والبيانات الإضافية",
        defaultPriorityOrder = 2,
      ),
      DefaultAddonDefinition(
        slotId = SLOT_MEDIAFUSION,
        adminTitle = "MediaFusion",
        defaultNativeAlias = "خادم ANIMORA فائق السرعة",
        slotType = AddonSlotType.STREAM,
        defaultManifestUrl = "https://mediafusion.elfhosted.com/manifest.json",
        adminDescriptionAr = "مصدر بث مباشر؛ يمكنك لصق رابط Manifest مهيأ بـ Debrid لفتح جميع روابط HTTPS",
        defaultPriorityOrder = 3,
      ),
      DefaultAddonDefinition(
        slotId = SLOT_COMET,
        adminTitle = "Comet",
        defaultNativeAlias = "سيرفر ANIMORA السريع",
        slotType = AddonSlotType.STREAM,
        defaultManifestUrl = "https://comet.elfhosted.com/manifest.json",
        adminDescriptionAr = "مصدر بث عالي السرعة؛ يتطلب وضع رابط التهيئة (Manifest مع Debrid أو خادم خاص)",
        defaultPriorityOrder = 4,
      ),
      DefaultAddonDefinition(
        slotId = SLOT_OPENSUBTITLES,
        adminTitle = "OpenSubtitles v3",
        defaultNativeAlias = "الترجمة الفورية",
        slotType = AddonSlotType.SUBTITLE,
        defaultManifestUrl = "https://opensubtitles-v3.strem.io/manifest.json",
        adminDescriptionAr = "جلب ترجمات عربية وإنجليزية وفرنسية حقيقية وربطها بالمشغّل تلقائياً",
        defaultPriorityOrder = 5,
      ),
    )

  fun findDefault(slotId: String): DefaultAddonDefinition? = ALL.firstOrNull { it.slotId == slotId }
}

data class AddonSlotConfig(
  val slotId: String,
  val manifestUrl: String,
  val enabled: Boolean,
  val nativeDisplayAlias: String,
  val lastCheckStatus: String = AddonHealthStatus.NOT_TESTED.name,
  val lastCheckMessage: String = "مربوط مسبقاً — جاهز للفحص",
  val lastCheckHttpCode: Int? = null,
  val lastCheckLatencyMs: Long = 0L,
  val lastCheckAtMs: Long = 0L,
  val detectedAddonName: String = "",
  val detectedVersion: String = "",
  val resourcesCsv: String = "",
  val requiresConfigHint: Boolean = false,
)

data class AddonRuntimeState(
  val definition: DefaultAddonDefinition,
  val config: AddonSlotConfig,
) {
  val healthStatus: AddonHealthStatus
    get() =
      AddonHealthStatus.entries.firstOrNull { it.name == config.lastCheckStatus }
        ?: AddonHealthStatus.NOT_TESTED

  val effectiveBaseUrl: String
    get() = AddonUrlHelper.toBaseUrl(config.manifestUrl)
}

data class StremioManifestSummary(
  val id: String,
  val name: String,
  val version: String,
  val description: String,
  val resources: List<String>,
  val types: List<String>,
  val idPrefixes: List<String>,
  val configurable: Boolean,
  val configurationRequired: Boolean,
  val httpCode: Int,
  val latencyMs: Long,
)

data class KitsuMetaResolution(
  val kitsuId: String? = null,
  val imdbId: String? = null,
  val title: String? = null,
  val posterUrl: String? = null,
)

data class AddonStreamItem(
  val slotId: String,
  val directHttpsUrl: String,
  val sourceType: SourceType,
  val qualityLabel: String,
  val maskedDisplayName: String,
  val subtitleLanguageHint: String = "AR",
  val audioLanguageHint: String = "JA",
  val requestHeaders: Map<String, String> = emptyMap(),
)

data class AddonStreamFetchOutcome(
  val items: List<AddonStreamItem> = emptyList(),
  val infoHashOnlyCount: Int = 0,
  val httpCode: Int? = null,
  val latencyMs: Long = 0L,
  val statusMessageAr: String = "",
  val needsConfig: Boolean = false,
)

data class AddonLiveTestReport(
  val testedTitle: String,
  val kitsuId: String?,
  val imdbId: String?,
  val directStreamsCount: Int,
  val torrentOnlyCount: Int,
  val subtitlesCount: Int,
  val summaryMessageAr: String,
)

interface AddonConfigStore {
  val addonConfigs: Flow<Map<String, AddonSlotConfig>>

  suspend fun saveAddonConfig(slotId: String, manifestUrl: String, enabled: Boolean, nativeAlias: String)

  suspend fun resetAddonToDefault(slotId: String)

  suspend fun recordAddonCheckResult(
    slotId: String,
    status: AddonHealthStatus,
    message: String,
    httpCode: Int?,
    latencyMs: Long,
    detectedName: String = "",
    detectedVersion: String = "",
    resourcesCsv: String = "",
    requiresConfigHint: Boolean = false,
  )
}

object AddonUrlHelper {
  fun normalizeManifestUrl(raw: String): String {
    val trimmed = raw.trim()
    if (trimmed.isBlank()) return ""
    val upgraded =
      when {
        trimmed.startsWith("https://", ignoreCase = true) -> trimmed
        trimmed.startsWith("stremio://", ignoreCase = true) ->
          "https://" + trimmed.substringAfter("://")
        trimmed.startsWith("http://", ignoreCase = true) ->
          "https://" + trimmed.substringAfter("://")
        else -> "https://$trimmed"
      }
    return if (upgraded.endsWith("/manifest.json", ignoreCase = true)) {
      upgraded
    } else {
      upgraded.trimEnd('/') + "/manifest.json"
    }
  }

  fun toBaseUrl(manifestOrBaseUrl: String): String {
    val clean = manifestOrBaseUrl.trim()
    if (clean.isBlank()) return ""
    val withHttps =
      when {
        clean.startsWith("https://", ignoreCase = true) -> clean
        clean.startsWith("stremio://", ignoreCase = true) -> "https://" + clean.substringAfter("://")
        clean.startsWith("http://", ignoreCase = true) -> "https://" + clean.substringAfter("://")
        else -> "https://$clean"
      }
    return if (withHttps.endsWith("/manifest.json", ignoreCase = true)) {
      withHttps.dropLast("/manifest.json".length).trimEnd('/')
    } else {
      withHttps.trimEnd('/')
    }
  }
}

object AddonDisplayMasker {
  private val FORBIDDEN_EXTERNAL_BRANDS =
    listOf(
      "mediafusion",
      "comet",
      "kitsu",
      "tmdb",
      "cyberflix",
      "opensubtitles",
      "stremio",
      "elfhosted",
      "torrentio",
      "real-debrid",
      "alldebrid",
      "premiumize",
      "torbox",
    )

  fun detectQualityLabel(rawText: String): String {
    val lower = rawText.lowercase()
    return when {
      "2160" in lower || "4k" in lower || "uhd" in lower -> "4K"
      "1080" in lower || "fhd" in lower -> "1080p"
      "720" in lower || "hd" in lower -> "720p"
      "480" in lower || "sd" in lower -> "480p"
      "360" in lower -> "360p"
      else -> "AUTO"
    }
  }

  fun buildNativeServerLabel(
    nativeAlias: String,
    indexOneBased: Int,
    qualityLabel: String,
  ): String {
    val sanitizedAlias = sanitizeViewerLabel(nativeAlias).ifBlank { "خادم ANIMORA" }
    val qPart = qualityLabel.takeIf { it.isNotBlank() && it != "AUTO" }?.let { " • $it" }.orEmpty()
    val numPart = if (indexOneBased > 1) " #$indexOneBased" else ""
    return "$sanitizedAlias$numPart$qPart"
  }

  fun sanitizeViewerLabel(raw: String): String {
    var cleaned = raw.trim()
    for (brand in FORBIDDEN_EXTERNAL_BRANDS) {
      cleaned = cleaned.replace(Regex("(?i)\\b${Regex.escape(brand)}\\b"), "ANIMORA")
    }
    cleaned = cleaned.replace(Regex("\\[(?:RD|AD|PM|TB|DL|P2P|HDR|DV)\\+?]", RegexOption.IGNORE_CASE), "")
    return cleaned.replace(Regex("\\s{2,}"), " ").trim()
  }

  fun sanitizeSubtitleTrack(track: ExternalSubtitleTrack): ExternalSubtitleTrack {
    val nativeLabel =
      when (track.language.lowercase()) {
        "ar", "ara" -> "العربية"
        "en", "eng" -> "English"
        "fr", "fre", "fra" -> "Français"
        "ja", "jpn" -> "日本語"
        "es", "spa" -> "Español"
        else -> sanitizeViewerLabel(track.label).ifBlank { track.language.uppercase() }
      }
    return track.copy(label = nativeLabel)
  }
}
