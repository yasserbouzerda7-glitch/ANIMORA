package com.example.core.provider.animedoc

import android.net.Uri
import androidx.media3.common.MimeTypes
import com.example.core.player.ExternalSubtitleTrack
import com.example.core.provider.anivexa.AnivexaOriginValidator
import com.example.core.security.UrlSafetyValidator
import com.example.data.local.SourceType
import java.util.Locale
import org.json.JSONArray
import org.json.JSONObject

data class ProxyEnvelope(
  val ok: Boolean,
  val backendReachable: Boolean,
  val keyConfigured: Boolean?,
  val httpStatus: Int?,
  val latencyMs: Long,
  val quotaLimit: Int?,
  val quotaRemaining: Int?,
  val quotaReset: String?,
  val error: String?,
  val dataAny: Any?,
)

object AnimeDocResponseParser {

  fun unwrapProxyEnvelope(
    rawBody: String,
    transportHttpStatus: Int,
    transportLatencyMs: Long,
  ): ProxyEnvelope {
    val trimmed = rawBody.trim()
    if (trimmed.isBlank()) {
      return ProxyEnvelope(
        ok = transportHttpStatus in 200..299,
        backendReachable = true,
        keyConfigured = null,
        httpStatus = transportHttpStatus,
        latencyMs = transportLatencyMs,
        quotaLimit = null,
        quotaRemaining = null,
        quotaReset = null,
        error = if (transportHttpStatus in 200..299) null else "Empty response ($transportHttpStatus)",
        dataAny = null,
      )
    }

    val rootObj = runCatching { JSONObject(trimmed) }.getOrNull()
    if (rootObj != null && (rootObj.has("backendReachable") || rootObj.has("keyConfigured") || rootObj.has("endpoint"))) {
      val ok = rootObj.optBoolean("ok", transportHttpStatus in 200..299)
      val reachable = rootObj.optBoolean("backendReachable", true)
      val keyConfigured =
        if (rootObj.has("keyConfigured") && !rootObj.isNull("keyConfigured")) {
          rootObj.optBoolean("keyConfigured")
        } else null
      val httpStatus =
        if (rootObj.has("httpStatus") && !rootObj.isNull("httpStatus")) {
          rootObj.optInt("httpStatus", transportHttpStatus)
        } else transportHttpStatus
      val latencyMs = rootObj.optLong("latencyMs", transportLatencyMs).coerceAtLeast(0L)
      val quotaLimit = optPositiveIntOrNull(rootObj, "quotaLimit")
      val quotaRemaining = optIntOrNull(rootObj, "quotaRemaining")
      val quotaReset = rootObj.optString("quotaReset", "").takeIf { it.isNotBlank() && it != "null" }
      val error = rootObj.optString("error", "").takeIf { it.isNotBlank() && it != "null" }
      val dataAny = if (rootObj.has("data") && !rootObj.isNull("data")) rootObj.get("data") else null
      return ProxyEnvelope(
        ok = ok,
        backendReachable = reachable,
        keyConfigured = keyConfigured,
        httpStatus = httpStatus,
        latencyMs = latencyMs,
        quotaLimit = quotaLimit,
        quotaRemaining = quotaRemaining,
        quotaReset = quotaReset,
        error = error,
        dataAny = dataAny,
      )
    }

    val rawAny: Any? =
      rootObj
        ?: runCatching { JSONArray(trimmed) }.getOrNull()
    return ProxyEnvelope(
      ok = transportHttpStatus in 200..299 && rawAny != null,
      backendReachable = true,
      keyConfigured = null,
      httpStatus = transportHttpStatus,
      latencyMs = transportLatencyMs,
      quotaLimit = null,
      quotaRemaining = null,
      quotaReset = null,
      error =
        if (rawAny == null) "Response is not valid JSON"
        else if (transportHttpStatus !in 200..299) "HTTP $transportHttpStatus"
        else null,
      dataAny = rawAny,
    )
  }

  fun parseCatalogPayload(
    endpoint: AnimeDocEndpoint,
    dataAny: Any?,
  ): AnimeDocCatalogData? {
    val root = unwrapDataLayer(dataAny) ?: return null
    val subjects = mutableListOf<AnimeDocSubjectSummary>()
    val suggestions = mutableListOf<String>()
    val sectionTitles = mutableListOf<String>()
    var hasMore: Boolean? = null

    when (root) {
      is JSONArray -> {
        collectSubjectsFromArray(root, subjects, suggestions)
      }
      is JSONObject -> {
        hasMore =
          optBooleanNullable(root, "hasMore")
            ?: root.optJSONObject("pager")?.let { optBooleanNullable(it, "hasMore") }
            ?: root.optJSONObject("pagination")?.let { optBooleanNullable(it, "hasNextPage") }

        val arrayKeys =
          listOf(
            "items",
            "results",
            "subjectList",
            "subjects",
            "list",
            "rows",
            "suggestions",
            "keywords",
            "operatingList",
            "sections",
            "banner",
            "topPickList",
            "hot",
          )
        for (key in arrayKeys) {
          val arr = root.optJSONArray(key) ?: continue
          if (key == "sections" || key == "operatingList") {
            collectSectionGroups(arr, subjects, sectionTitles)
          } else {
            collectSubjectsFromArray(arr, subjects, suggestions)
          }
        }
        // Nested data object if upstream wrapped { code: 0, data: { items: [...] } }
        val innerData = root.opt("data")
        if (innerData != null && innerData !== root) {
          val nested = parseCatalogPayload(endpoint, innerData)
          if (nested != null) {
            subjects.addAll(nested.subjects)
            suggestions.addAll(nested.suggestionTerms)
            sectionTitles.addAll(nested.sectionTitles)
            if (hasMore == null) hasMore = nested.hasMore
          }
        }
      }
      else -> return null
    }

    val dedupedSubjects =
      subjects
        .filter { it.subjectId.isNotBlank() && it.detailPath.isNotBlank() && it.title.isNotBlank() }
        .distinctBy { "${it.subjectId}|${it.detailPath}" }

    val recognizedKeys =
      when (root) {
        is JSONArray -> true
        is JSONObject ->
          dedupedSubjects.isNotEmpty() ||
            suggestions.isNotEmpty() ||
            sectionTitles.isNotEmpty() ||
            listOf("items", "results", "subjectList", "subjects", "list", "sections", "operatingList", "suggestions", "data")
              .any { root.has(it) }
        else -> false
      }

    if (!recognizedKeys) return null

    return AnimeDocCatalogData(
      endpoint = endpoint,
      subjects = dedupedSubjects,
      suggestionTerms = suggestions.distinct(),
      sectionTitles = sectionTitles.distinct(),
      hasMore = hasMore,
      parsedSuccessfully = true,
    )
  }

  fun parseDetailPayload(
    dataAny: Any?,
    fallbackDetailPath: String = "",
  ): AnimeDocDetailData? {
    val root = unwrapDataLayer(dataAny) as? JSONObject ?: return null
    val dataObj =
      when {
        root.optJSONObject("subject") != null -> root
        root.optJSONObject("data")?.optJSONObject("subject") != null -> root.getJSONObject("data")
        root.optJSONObject("data") != null && hasDetailIdentifiers(root.getJSONObject("data")) ->
          root.getJSONObject("data")
        else -> root
      }

    val subjectObj = dataObj.optJSONObject("subject") ?: dataObj
    val subjectId = firstNonBlankString(subjectObj, "subjectId", "id")
    val detailPath =
      firstNonBlankString(subjectObj, "detailPath", "path", "slug")
        .ifBlank { firstNonBlankString(dataObj, "detailPath") }
        .ifBlank { fallbackDetailPath.trim() }
    val title = firstNonBlankString(subjectObj, "title", "name", "subjectTitle", "englishTitle")

    if (subjectId.isBlank() && detailPath.isBlank() && title.isBlank()) {
      return null
    }

    val coverUrl =
      subjectObj.optJSONObject("cover")?.optString("url")?.takeIf { it.isNotBlank() }
        ?: firstNonBlankString(subjectObj, "coverUrl", "poster", "image", "thumbnail").takeIf { it.isNotBlank() }
    val releaseYear =
      optPositiveIntOrNull(subjectObj, "releaseYear")
        ?: optPositiveIntOrNull(subjectObj, "year")
        ?: firstNonBlankString(subjectObj, "releaseDate").take(4).toIntOrNull()
    val subjectType = optIntOrNull(subjectObj, "subjectType")
    val description =
      firstNonBlankString(subjectObj, "description", "synopsis", "overview").takeIf { it.isNotBlank() }

    val seasons = mutableListOf<AnimeDocSeasonSummary>()
    val episodes = mutableListOf<AnimeDocEpisodeItem>()

    val resourceObj = dataObj.optJSONObject("resource") ?: subjectObj.optJSONObject("resource")
    val seasonArray =
      dataObj.optJSONArray("seasons")
        ?: resourceObj?.optJSONArray("seasons")
        ?: subjectObj.optJSONArray("seasons")

    if (seasonArray != null) {
      for (i in 0 until seasonArray.length()) {
        val sObj = seasonArray.optJSONObject(i) ?: continue
        val seNum =
          optPositiveIntOrNull(sObj, "se")
            ?: optPositiveIntOrNull(sObj, "season")
            ?: optPositiveIntOrNull(sObj, "seasonNumber")
            ?: (i + 1)
        val maxEp =
          optPositiveIntOrNull(sObj, "maxEp")
            ?: optPositiveIntOrNull(sObj, "totalEpisodes")
            ?: optPositiveIntOrNull(sObj, "episodesCount")
        val sTitle = firstNonBlankString(sObj, "title", "name").takeIf { it.isNotBlank() }
        seasons.add(AnimeDocSeasonSummary(seasonNumber = seNum, maxEpisode = maxEp, title = sTitle))

        val epArr = sObj.optJSONArray("episodes")
        if (epArr != null) {
          collectEpisodeItems(epArr, defaultSeason = seNum, out = episodes)
        } else if (maxEp != null && maxEp in 1..500) {
          val allEpIds = sObj.optString("allEp", "")
          val parsedEpNums =
            if (allEpIds.isNotBlank()) {
              allEpIds.split(',').mapNotNull { it.trim().toIntOrNull() }.filter { it >= 0 }
            } else emptyList()
          val epNums = if (parsedEpNums.isNotEmpty()) parsedEpNums else (1..maxEp).toList()
          epNums.forEach { epNum ->
            episodes.add(AnimeDocEpisodeItem(seasonNumber = seNum, episodeNumber = epNum))
          }
        }
      }
    }

    val topEpisodes = dataObj.optJSONArray("episodes") ?: subjectObj.optJSONArray("episodes")
    if (topEpisodes != null) {
      collectEpisodeItems(topEpisodes, defaultSeason = 1, out = episodes)
    }

    return AnimeDocDetailData(
      subjectId = subjectId,
      detailPath = detailPath,
      title = title,
      subjectType = subjectType,
      coverUrl = coverUrl,
      releaseYear = releaseYear,
      description = description,
      seasons = seasons.distinctBy { it.seasonNumber }.sortedBy { it.seasonNumber },
      episodes = episodes.distinctBy { it.seasonNumber to it.episodeNumber }.sortedWith(compareBy({ it.seasonNumber }, { it.episodeNumber })),
      parsedSuccessfully = subjectId.isNotBlank() || detailPath.isNotBlank(),
    )
  }

  fun parseMediaSourcesPayload(
    dataAny: Any?,
    detailPath: String,
    subjectId: String,
    season: Int,
    episode: Int,
    allowLocalDevOrigin: Boolean = false,
    nowMs: Long = System.currentTimeMillis(),
  ): AnimeDocMediaSourcesData? {
    val rootAny = unwrapDataLayer(dataAny) ?: return null
    val dataObj: JSONObject =
      when (rootAny) {
        is JSONArray -> JSONObject().apply { put("sources", rootAny) }
        is JSONObject -> resolveMediaSourceObject(rootAny) ?: return null
        else -> return null
      }

    val topVip =
      optBooleanNullable(dataObj, "vipOnly") == true ||
        optBooleanNullable(dataObj, "isVip") == true ||
        optBooleanNullable(dataObj, "locked") == true ||
        optBooleanNullable(dataObj, "isLocked") == true ||
        optBooleanNullable(dataObj, "requiresVip") == true ||
        optBooleanNullable(dataObj, "vip") == true ||
        (optBooleanNullable(dataObj, "limited") == true && optBooleanNullable(dataObj, "hasResource") == false) ||
        firstNonBlankString(dataObj, "status", "lockReason", "message").let { msg ->
          msg.contains("vip", ignoreCase = true) || msg.contains("locked", ignoreCase = true)
        }

    val topHeaders = parseSafeHeaders(dataObj.optJSONObject("headers"))
    val candidates = mutableListOf<AnimeDocMediaCandidate>()
    val subtitles = mutableListOf<ExternalSubtitleTrack>()
    val subKeys = listOf("captions", "subtitles", "subtitleTracks", "tracks")

    val listKeys =
      listOf(
        "downloads",
        "sources",
        "streams",
        "mediaSources",
        "files",
        "list",
        "items",
        "videos",
        "links",
        "qualities",
        "urls",
        "backupSources",
        "playInfo",
      )
    for (key in listKeys) {
      val arr = dataObj.optJSONArray(key) ?: continue
      for (i in 0 until arr.length()) {
        val obj = arr.optJSONObject(i) ?: continue
        parseCandidateItem(
          obj = obj,
          inheritedHeaders = topHeaders,
          allowLocalDevOrigin = allowLocalDevOrigin,
          nowMs = nowMs,
        )?.let { candidates.add(it) }
        for (sKey in subKeys) {
          val nestedSubArr = obj.optJSONArray(sKey) ?: continue
          for (j in 0 until nestedSubArr.length()) {
            val sObj = nestedSubArr.optJSONObject(j) ?: continue
            parseSubtitleItem(sObj, allowLocalDevOrigin)?.let { subtitles.add(it) }
          }
        }
      }
    }

    // Some responses expose a single primary url or nested playInfo object directly
    if (candidates.isEmpty()) {
      val directUrl =
        firstNonBlankString(
          dataObj,
          "url",
          "streamUrl",
          "fileUrl",
          "playUrl",
          "videoUrl",
          "mediaUrl",
          "hlsUrl",
          "mp4Url",
          "link",
          "src",
          "file",
        )
      if (directUrl.isNotBlank()) {
        parseCandidateItem(
          obj = dataObj,
          inheritedHeaders = topHeaders,
          allowLocalDevOrigin = allowLocalDevOrigin,
          nowMs = nowMs,
        )?.let { candidates.add(it) }
      }
    }

    for (key in subKeys) {
      val arr = dataObj.optJSONArray(key) ?: continue
      for (i in 0 until arr.length()) {
        val obj = arr.optJSONObject(i) ?: continue
        parseSubtitleItem(obj, allowLocalDevOrigin)?.let { subtitles.add(it) }
      }
    }

    // Keep playable items ahead of non-playable duplicates if identical URLs appear twice
    val distinctCandidates =
      candidates
        .sortedByDescending { it.isPlayableDirect }
        .distinctBy { cand ->
          cand.url.ifBlank { "${cand.qualityLabel}_${cand.formatLabel}_${cand.exclusionReason?.name}" }
        }
    val distinctSubtitles = subtitles.distinctBy { it.url }

    val allVipLocked =
      topVip ||
        (distinctCandidates.isNotEmpty() && distinctCandidates.all { it.isVipLocked })
    val allRequireProxy =
      distinctCandidates.isNotEmpty() && distinctCandidates.all { it.requiresStreamProxy }

    val blockedReason =
      when {
        allVipLocked -> "المصدر مقفل بباقة VIP في AnimeDoc"
        allRequireProxy -> "المصدر يتطلب Stream Proxy غير متاح على الخطة المجانية"
        distinctCandidates.isEmpty() -> "لم يُرجع AnimeDoc أي روابط وسائط لهذه الحلقة"
        distinctCandidates.none { it.isPlayableDirect } ->
          distinctCandidates.firstOrNull { !it.invalidReason.isNullOrBlank() }?.invalidReason
            ?: "الروابط المعادة غير متوافقة أو منتهية الصلاحية"
        else -> null
      }

    return AnimeDocMediaSourcesData(
      detailPath = detailPath,
      subjectId = subjectId,
      season = season,
      episode = episode,
      candidates = distinctCandidates,
      subtitles = distinctSubtitles,
      isVipLocked = allVipLocked,
      requiresPaidProxy = allRequireProxy,
      freePlanBlockedReason = blockedReason,
      parsedSuccessfully = true,
    )
  }

  fun parseStreamFilePayload(
    dataAny: Any?,
    requestedUrl: String,
    httpStatus: Int?,
  ): AnimeDocStreamFileCheckData {
    val root = unwrapDataLayer(dataAny) as? JSONObject
    val available = httpStatus != null && httpStatus in 200..299
    val message =
      root?.let { firstNonBlankString(it, "message", "error", "status").takeIf { s -> s.isNotBlank() } }
    val contentType =
      root?.let { firstNonBlankString(it, "contentType", "mimeType").takeIf { s -> s.isNotBlank() } }
    return AnimeDocStreamFileCheckData(
      requestedUrl = requestedUrl,
      available = available,
      statusCode = httpStatus,
      contentType = contentType,
      message = message,
    )
  }

  private fun parseCandidateItem(
    obj: JSONObject,
    inheritedHeaders: Map<String, String>,
    allowLocalDevOrigin: Boolean,
    nowMs: Long,
  ): AnimeDocMediaCandidate? {
    val nestedTarget =
      obj.optJSONObject("resource")
        ?: obj.optJSONObject("source")
        ?: obj.optJSONObject("file")?.takeIf { it.has("url") || it.has("src") }
    val urlKeys =
      arrayOf(
        "url",
        "streamUrl",
        "downloadUrl",
        "fileUrl",
        "playUrl",
        "videoUrl",
        "mediaUrl",
        "hlsUrl",
        "mp4Url",
        "file",
        "src",
        "link",
      )
    val rawUrl =
      firstNonBlankString(obj, *urlKeys)
        .ifBlank { nestedTarget?.let { firstNonBlankString(it, *urlKeys) }.orEmpty() }
    val qualityPx =
      optPositiveIntOrNull(obj, "resolution")
        ?: optPositiveIntOrNull(obj, "height")
        ?: nestedTarget?.let { optPositiveIntOrNull(it, "resolution") ?: optPositiveIntOrNull(it, "height") }
    val qualityLabel =
      firstNonBlankString(obj, "quality", "qualityLabel", "label")
        .ifBlank { nestedTarget?.let { firstNonBlankString(it, "quality", "qualityLabel", "label") }.orEmpty() }
        .ifBlank { qualityPx?.let { "${it}p" } ?: "AUTO" }

    val isVipLocked =
      optBooleanNullable(obj, "isVip") == true ||
        optBooleanNullable(obj, "vip") == true ||
        optBooleanNullable(obj, "vipOnly") == true ||
        optBooleanNullable(obj, "locked") == true ||
        optBooleanNullable(obj, "isLocked") == true ||
        optBooleanNullable(obj, "requiresVip") == true ||
        optBooleanNullable(obj, "free") == false

    val explicitProxyFlag =
      optBooleanNullable(obj, "requiresProxy") == true ||
        optBooleanNullable(obj, "proxyRequired") == true ||
        rawUrl.contains("/api/v2/anime/stream-file", ignoreCase = true) ||
        rawUrl.contains("/stream-proxy", ignoreCase = true)

    val explicitMime =
      firstNonBlankString(obj, "mimeType", "contentType", "type")
        .ifBlank { nestedTarget?.let { firstNonBlankString(it, "mimeType", "contentType", "type") }.orEmpty() }
        .lowercase(Locale.US)
    val explicitFormat =
      firstNonBlankString(obj, "format", "ext", "container")
        .ifBlank { nestedTarget?.let { firstNonBlankString(it, "format", "ext", "container") }.orEmpty() }
        .lowercase(Locale.US)

    val (detectedSourceType, detectedMime) = detectFormatAndMime(rawUrl, explicitMime, explicitFormat)

    val itemHeaders =
      inheritedHeaders +
        parseSafeHeaders(obj.optJSONObject("headers")) +
        parseSafeHeaders(nestedTarget?.optJSONObject("headers"))
    val referer = firstNonBlankString(obj, "referer", "Referer")
    val userAgent = firstNonBlankString(obj, "userAgent", "user_agent", "User-Agent")
    val origin = firstNonBlankString(obj, "origin", "Origin")
    val finalHeaders =
      buildMap {
        putAll(itemHeaders)
        sanitizeHeaderValue(referer)?.let { put("Referer", it) }
        sanitizeHeaderValue(userAgent)?.let { put("User-Agent", it) }
        sanitizeHeaderValue(origin)?.let { put("Origin", it) }
      }

    val isUrlExpired = checkExplicitExpiry(obj, rawUrl, nowMs)
    val isSafeUrl =
      rawUrl.isNotBlank() && AnivexaOriginValidator.isSafeStreamUrl(rawUrl, allowLocalDevOrigin)

    val exclusionReason =
      when {
        isVipLocked -> AnimeDocExclusionReason.VIP_LOCKED
        rawUrl.isBlank() -> AnimeDocExclusionReason.EMPTY_URL
        explicitProxyFlag -> AnimeDocExclusionReason.PAID_PROXY_REQUIRED
        !isSafeUrl -> AnimeDocExclusionReason.INVALID_SCHEME
        isUrlExpired -> AnimeDocExclusionReason.EXPIRED
        detectedSourceType == SourceType.OFFICIAL_EMBED -> AnimeDocExclusionReason.EMBED_HTML
        detectedSourceType == null -> AnimeDocExclusionReason.UNKNOWN_FORMAT
        else -> null
      }

    val invalidReason =
      when (exclusionReason) {
        AnimeDocExclusionReason.VIP_LOCKED -> "مقفل بباقة VIP"
        AnimeDocExclusionReason.EMPTY_URL -> "رابط فارغ"
        AnimeDocExclusionReason.PAID_PROXY_REQUIRED -> "يتطلب Stream Proxy (غير مدعوم على الخطة المجانية)"
        AnimeDocExclusionReason.INVALID_SCHEME -> "رابط غير آمن أو بروتوكول غير مسموح"
        AnimeDocExclusionReason.EXPIRED -> "انتهت صلاحية الرابط المؤقت"
        AnimeDocExclusionReason.EMBED_HTML -> "صفحة تضمين HTML غير مدعومة مباشرة في ExoPlayer"
        AnimeDocExclusionReason.UNKNOWN_FORMAT -> "تنسيق وسائط غير معروف بدون نوع MIME موثوق"
        null -> null
      }

    val isPlayableDirect =
      exclusionReason == null &&
        detectedSourceType in setOf(SourceType.DIRECT_MP4, SourceType.HLS_M3U8, SourceType.DASH_MPD)

    return AnimeDocMediaCandidate(
      url = rawUrl,
      qualityLabel = qualityLabel,
      resolutionPx = qualityPx,
      formatLabel = explicitFormat.ifBlank { detectedSourceType?.name ?: "UNKNOWN" },
      mimeType = detectedMime,
      sourceType = detectedSourceType,
      isVipLocked = isVipLocked,
      isExpiredOrInvalid = rawUrl.isBlank() || !isSafeUrl || isUrlExpired,
      requiresStreamProxy = explicitProxyFlag,
      invalidReason = invalidReason,
      exclusionReason = exclusionReason,
      headers = finalHeaders,
      isPlayableDirect = isPlayableDirect,
    )
  }

  private fun parseSubtitleItem(
    obj: JSONObject,
    allowLocalDevOrigin: Boolean,
  ): ExternalSubtitleTrack? {
    val url = firstNonBlankString(obj, "url", "file", "src", "link")
    if (url.isBlank() || !AnivexaOriginValidator.isSafeStreamUrl(url, allowLocalDevOrigin)) {
      return null
    }
    val lang =
      firstNonBlankString(obj, "lan", "lang", "language", "code", "srclang")
        .ifBlank { "en" }
        .lowercase(Locale.US)
    val label =
      firstNonBlankString(obj, "lanName", "label", "name", "languageName")
        .ifBlank { lang.uppercase(Locale.US) }
    val format = firstNonBlankString(obj, "format", "type", "ext").lowercase(Locale.US)
    val path = runCatching { Uri.parse(url).path?.lowercase(Locale.US).orEmpty() }.getOrDefault("")
    val mimeType =
      when {
        format.contains("vtt") || path.endsWith(".vtt") -> MimeTypes.TEXT_VTT
        format.contains("ass") || format.contains("ssa") || path.endsWith(".ass") || path.endsWith(".ssa") ->
          MimeTypes.TEXT_SSA
        format.contains("srt") || path.endsWith(".srt") -> MimeTypes.APPLICATION_SUBRIP
        else -> MimeTypes.APPLICATION_SUBRIP
      }
    return ExternalSubtitleTrack(
      url = url,
      language = lang,
      label = label,
      mimeType = mimeType,
    )
  }

  private fun detectFormatAndMime(
    rawUrl: String,
    explicitMime: String,
    explicitFormat: String,
  ): Pair<SourceType?, String?> {
    val path = runCatching { Uri.parse(rawUrl).path?.lowercase(Locale.US).orEmpty() }.getOrDefault("")
    val query = runCatching { Uri.parse(rawUrl).query?.lowercase(Locale.US).orEmpty() }.getOrDefault("")
    val mimeClean = explicitMime.substringBefore(';').trim()
    return when {
      mimeClean.contains("mpegurl") ||
        explicitFormat in setOf("hls", "m3u8") ||
        path.endsWith(".m3u8") ||
        query.contains(".m3u8") ->
        SourceType.HLS_M3U8 to MimeTypes.APPLICATION_M3U8
      mimeClean.contains("dash") ||
        explicitFormat in setOf("dash", "mpd") ||
        path.endsWith(".mpd") ||
        query.contains(".mpd") ->
        SourceType.DASH_MPD to MimeTypes.APPLICATION_MPD
      mimeClean.startsWith("video/") ||
        explicitFormat in setOf("mp4", "mkv", "webm", "mov", "m4v") ||
        path.endsWith(".mp4") ||
        path.endsWith(".mkv") ||
        path.endsWith(".webm") ||
        path.endsWith(".mov") ||
        path.endsWith(".m4v") ->
        SourceType.DIRECT_MP4 to (mimeClean.takeIf { it.startsWith("video/") } ?: MimeTypes.VIDEO_MP4)
      mimeClean.contains("text/html") ||
        mimeClean.contains("xhtml") ||
        explicitFormat in setOf("html", "htm", "embed", "iframe", "webview") ||
        path.endsWith(".html") ||
        path.endsWith(".htm") ||
        path.endsWith(".php") ||
        path.contains("/embed/") ->
        SourceType.OFFICIAL_EMBED to "text/html"
      else -> null to null
    }
  }

  private fun checkExplicitExpiry(obj: JSONObject, rawUrl: String, nowMs: Long): Boolean {
    for (key in listOf("expiresAt", "expireAt", "exp", "expires", "expire")) {
      if (!obj.has(key) || obj.isNull(key)) continue
      val raw = obj.opt(key)
      val expMs: Long? =
        when (raw) {
          is Number -> {
            val num = raw.toLong()
            if (num <= 0L) null
            else if (key in setOf("expires", "expire") && num < 946_684_800L) {
              // Relative TTL seconds like 3600 should not be misinterpreted as 1970 Unix epoch
              null
            } else {
              if (num < 10_000_000_000L) num * 1000L else num
            }
          }
          is String -> {
            val s = raw.trim()
            s.toLongOrNull()?.let { num ->
              if (num <= 0L) null
              else if (key in setOf("expires", "expire") && num < 946_684_800L) null
              else if (num < 10_000_000_000L) num * 1000L else num
            } ?: parseIsoTimestampMs(s)
          }
          else -> null
        }
      if (expMs != null && expMs <= nowMs) return true
    }
    if (rawUrl.isNotBlank()) {
      val uri = runCatching { Uri.parse(rawUrl) }.getOrNull()
      val queryExp =
        listOf("exp", "expires", "expires_at", "expire")
          .firstNotNullOfOrNull { q -> uri?.getQueryParameter(q)?.toLongOrNull() }
      if (queryExp != null && queryExp >= 946_684_800L) {
        val expMs = if (queryExp < 10_000_000_000L) queryExp * 1000L else queryExp
        if (expMs <= nowMs) return true
      }
    }
    return false
  }

  private fun parseIsoTimestampMs(value: String): Long? {
    if (value.length < 19 || !value.contains('T')) return null
    val patterns = listOf("yyyy-MM-dd'T'HH:mm:ss'Z'", "yyyy-MM-dd'T'HH:mm:ss.SSS'Z'")
    for (p in patterns) {
      val parsed =
        runCatching {
          java.text.SimpleDateFormat(p, Locale.US).apply {
            timeZone = java.util.TimeZone.getTimeZone("UTC")
          }.parse(value)?.time
        }.getOrNull()
      if (parsed != null) return parsed
    }
    return null
  }

  private fun parseSafeHeaders(obj: JSONObject?): Map<String, String> {
    if (obj == null) return emptyMap()
    val allowed = setOf("referer", "user-agent", "origin")
    val out = mutableMapOf<String, String>()
    val keys = obj.keys()
    while (keys.hasNext()) {
      val k = keys.next()
      if (k.lowercase(Locale.US) !in allowed) continue
      val v = sanitizeHeaderValue(obj.optString(k, "")) ?: continue
      out[k] = v
    }
    return out
  }

  private fun sanitizeHeaderValue(raw: String?): String? {
    if (raw.isNullOrBlank()) return null
    val clean = raw.replace("\r", "").replace("\n", "").trim()
    return clean.takeIf { it.isNotBlank() && it.length <= 512 }
  }

  private fun collectSectionGroups(
    arr: JSONArray,
    outSubjects: MutableList<AnimeDocSubjectSummary>,
    outSectionTitles: MutableList<String>,
  ) {
    for (i in 0 until arr.length()) {
      val obj = arr.optJSONObject(i) ?: continue
      val secTitle = firstNonBlankString(obj, "title", "name", "sectionName")
      if (secTitle.isNotBlank()) outSectionTitles.add(secTitle)
      for (nestedKey in listOf("subjects", "items", "list", "banner", "hot")) {
        val nestedArr = obj.optJSONArray(nestedKey) ?: continue
        collectSubjectsFromArray(nestedArr, outSubjects, mutableListOf())
      }
      // Some home lists put subjects directly in the array
      parseSubjectObject(obj)?.let { outSubjects.add(it) }
    }
  }

  private fun collectSubjectsFromArray(
    arr: JSONArray,
    outSubjects: MutableList<AnimeDocSubjectSummary>,
    outSuggestions: MutableList<String>,
  ) {
    for (i in 0 until arr.length()) {
      when (val item = arr.opt(i)) {
        is String -> {
          val clean = item.trim()
          if (clean.isNotBlank()) outSuggestions.add(clean)
        }
        is JSONObject -> {
          parseSubjectObject(item)?.let { outSubjects.add(it) }
          val suggestWord = firstNonBlankString(item, "keyword", "word", "term", "title")
          if (suggestWord.isNotBlank()) outSuggestions.add(suggestWord)
        }
      }
    }
  }

  private fun collectEpisodeItems(
    arr: JSONArray,
    defaultSeason: Int,
    out: MutableList<AnimeDocEpisodeItem>,
  ) {
    for (i in 0 until arr.length()) {
      when (val item = arr.opt(i)) {
        is Number -> {
          out.add(AnimeDocEpisodeItem(seasonNumber = defaultSeason, episodeNumber = item.toInt()))
        }
        is JSONObject -> {
          val se =
            optPositiveIntOrNull(item, "season")
              ?: optPositiveIntOrNull(item, "se")
              ?: defaultSeason
          val ep =
            optIntOrNull(item, "episode")
              ?: optIntOrNull(item, "ep")
              ?: optIntOrNull(item, "episodeNumber")
              ?: (i + 1)
          val title = firstNonBlankString(item, "title", "name").takeIf { it.isNotBlank() }
          val vip =
            optBooleanNullable(item, "isVip") == true ||
              optBooleanNullable(item, "vip") == true ||
              optBooleanNullable(item, "locked") == true
          out.add(AnimeDocEpisodeItem(seasonNumber = se, episodeNumber = ep, title = title, isVipLocked = vip))
        }
      }
    }
  }

  private fun parseSubjectObject(obj: JSONObject): AnimeDocSubjectSummary? {
    val subjectId = firstNonBlankString(obj, "subjectId", "id")
    val detailPath = firstNonBlankString(obj, "detailPath", "path", "slug")
    val title = firstNonBlankString(obj, "title", "name", "subjectTitle")
    if (subjectId.isBlank() || detailPath.isBlank() || title.isBlank()) return null

    val coverUrl =
      obj.optJSONObject("cover")?.optString("url")?.takeIf { it.isNotBlank() }
        ?: firstNonBlankString(obj, "coverUrl", "poster", "image", "thumbnail").takeIf { it.isNotBlank() }
    val year =
      optPositiveIntOrNull(obj, "releaseYear")
        ?: optPositiveIntOrNull(obj, "year")
        ?: firstNonBlankString(obj, "releaseDate").take(4).toIntOrNull()

    return AnimeDocSubjectSummary(
      subjectId = subjectId,
      detailPath = detailPath,
      title = title,
      subjectType = optIntOrNull(obj, "subjectType"),
      coverUrl = coverUrl,
      releaseYear = year,
      totalSeasons = optPositiveIntOrNull(obj, "seasonsCount") ?: optPositiveIntOrNull(obj, "totalSeasons"),
      totalEpisodes = optPositiveIntOrNull(obj, "episodesCount") ?: optPositiveIntOrNull(obj, "totalEpisodes"),
      rating = obj.optDouble("imdbRatingValue").takeIf { !it.isNaN() }
        ?: obj.optDouble("rating").takeIf { !it.isNaN() },
      description = firstNonBlankString(obj, "description", "synopsis").takeIf { it.isNotBlank() },
    )
  }

  private fun unwrapDataLayer(dataAny: Any?, depth: Int = 0): Any? {
    if (dataAny !is JSONObject || depth >= 3) return dataAny
    if ((dataAny.has("code") || dataAny.has("status")) &&
      dataAny.has("data") &&
      !dataAny.isNull("data") &&
      !hasMediaSourceKeys(dataAny) &&
      !hasDetailIdentifiers(dataAny)
    ) {
      return unwrapDataLayer(dataAny.get("data"), depth + 1)
    }
    for (wrapperKey in listOf("data", "result", "payload")) {
      if (dataAny.has(wrapperKey) &&
        !dataAny.isNull(wrapperKey) &&
        !hasMediaSourceKeys(dataAny) &&
        !hasDetailIdentifiers(dataAny) &&
        dataAny.length() <= 3
      ) {
        val next = dataAny.opt(wrapperKey)
        if (next is JSONObject || next is JSONArray) {
          return unwrapDataLayer(next, depth + 1)
        }
      }
    }
    return dataAny
  }

  private fun resolveMediaSourceObject(obj: JSONObject, depth: Int = 0): JSONObject? {
    if (hasMediaSourceKeys(obj)) return obj
    if (depth >= 3) return null
    for (key in listOf("data", "result", "payload", "resource", "media")) {
      val nested = obj.optJSONObject(key) ?: continue
      val resolved = resolveMediaSourceObject(nested, depth + 1)
      if (resolved != null) return resolved
    }
    return null
  }

  private fun hasDetailIdentifiers(obj: JSONObject): Boolean =
    obj.has("subject") || obj.has("subjectId") || obj.has("detailPath") || obj.has("resource")

  private fun hasMediaSourceKeys(obj: JSONObject): Boolean =
    listOf(
      "downloads",
      "sources",
      "streams",
      "mediaSources",
      "files",
      "captions",
      "subtitles",
      "subtitleTracks",
      "tracks",
      "list",
      "items",
      "videos",
      "links",
      "qualities",
      "urls",
      "backupSources",
      "playInfo",
      "url",
      "streamUrl",
      "fileUrl",
      "playUrl",
      "videoUrl",
      "mediaUrl",
      "hlsUrl",
      "mp4Url",
    ).any { obj.has(it) }

  private fun firstNonBlankString(obj: JSONObject, vararg keys: String): String {
    for (k in keys) {
      if (!obj.has(k) || obj.isNull(k)) continue
      val raw = obj.opt(k)
      val str =
        when (raw) {
          is String -> raw.trim()
          is Number -> raw.toString()
          else -> ""
        }
      if (str.isNotBlank() && str != "null") return str
    }
    return ""
  }

  private fun optIntOrNull(obj: JSONObject, key: String): Int? {
    if (!obj.has(key) || obj.isNull(key)) return null
    val v = obj.opt(key)
    return when (v) {
      is Number -> v.toInt()
      is String -> v.trim().toIntOrNull()
      else -> null
    }
  }

  private fun optPositiveIntOrNull(obj: JSONObject, key: String): Int? =
    optIntOrNull(obj, key)?.takeIf { it > 0 }

  private fun optBooleanNullable(obj: JSONObject, key: String): Boolean? {
    if (!obj.has(key) || obj.isNull(key)) return null
    return when (val v = obj.opt(key)) {
      is Boolean -> v
      is String -> v.trim().lowercase(Locale.US).toBooleanStrictOrNull()
      is Number -> v.toInt() != 0
      else -> null
    }
  }
}
