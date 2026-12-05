package com.example.core.provider.anivexa

import com.example.data.local.SourceType
import org.json.JSONArray
import org.json.JSONObject
import org.json.JSONTokener

object AnivexaResponseParser {

  private val PROTECTED_KEYWORDS =
    listOf("drm", "widevine", "playready", "fairplay", "encrypted", "cipher", "captcha", "cloudflare", "turnstile", "challenge")

  fun parseMapResponse(requestedAnilistId: Long, jsonText: String): AnivexaIdMapping? {
    val root = runCatching { JSONTokener(jsonText.trim()).nextValue() }.getOrNull() ?: return null
    val obj =
      when (root) {
        is JSONObject -> root.optJSONObject("data") ?: root.optJSONObject("mappings") ?: root
        else -> return null
      }

    val echoedAnilist = readPositiveLong(obj, "anilistId", "anilist_id", "anilist", "id")
    val mismatch = echoedAnilist != null && echoedAnilist != requestedAnilistId

    return AnivexaIdMapping(
      requestedAnilistId = requestedAnilistId,
      echoedAnilistId = echoedAnilist,
      hasIdMismatch = mismatch,
      malId = readPositiveLong(obj, "malId", "mal_id", "mal", "myanimelist"),
      tvdbId = readPositiveLong(obj, "tvdbId", "tvdb_id", "tvdb", "thetvdb"),
      tmdbId = readPositiveLong(obj, "tmdbId", "tmdb_id", "tmdb", "themoviedb"),
      kitsuId = readPositiveLong(obj, "kitsuId", "kitsu_id", "kitsu"),
      anidbId = readPositiveLong(obj, "anidbId", "anidb_id", "anidb"),
    )
  }

  fun parseEpisodesResponse(
    requestedAnilistId: Long,
    requestedProviders: List<String>,
    jsonText: String,
    strictAniListMapping: Boolean,
  ): AnivexaCatalogResult {
    val trimmed = jsonText.trim()
    if (trimmed.isEmpty()) {
      return AnivexaCatalogResult.Failure(
        state = AnivexaHealthState.FAILED,
        safeMessageAr = "استجابة فارغة من مسار الحلقات في Anivexa.",
      )
    }
    val parsed =
      runCatching { JSONTokener(trimmed).nextValue() }.getOrNull()
        ?: return AnivexaCatalogResult.Failure(
          state = AnivexaHealthState.FAILED,
          safeMessageAr = "تنسيق استجابة غير صالح (ليس JSON) من مسار الحلقات.",
        )

    val warnings = mutableListOf<String>()
    var hasMismatch = false
    val rawEpisodes = mutableListOf<AnivexaNormalizedEpisode>()
    val defaultProvider = requestedProviders.singleOrNull() ?: "anivexa"

    when (parsed) {
      is JSONArray -> {
        collectEpisodeArray(
          arr = parsed,
          fallbackProvider = defaultProvider,
          requestedAnilistId = requestedAnilistId,
          out = rawEpisodes,
          warnings = warnings,
        )
      }
      is JSONObject -> {
        val errorMsg = parsed.optString("error").takeIf { it.isNotBlank() && it != "null" }
          ?: parsed.optString("message").takeIf { it.isNotBlank() && it != "null" && parsed.optBoolean("success", true).not() }
        if (errorMsg != null) {
          return AnivexaCatalogResult.Failure(
            state = AnivexaHealthState.FAILED,
            safeMessageAr = "أبلغ خادم Anivexa عن خطأ في مسار الحلقات.",
          )
        }

        val echoedId = readPositiveLong(parsed, "anilistId", "anilist_id", "anilist")
        if (echoedId != null && echoedId != requestedAnilistId) {
          hasMismatch = true
          warnings.add("تعارض معرّف AniList: المطلوب #$requestedAnilistId والمُعاد #$echoedId")
          if (strictAniListMapping) {
            return AnivexaCatalogResult.Success(
              anilistId = requestedAnilistId,
              episodes = emptyList(),
              warnings = warnings,
              hasAniListMismatch = true,
            )
          }
        }

        val directEpisodesArr = parsed.optJSONArray("episodes") ?: parsed.optJSONArray("results")
        val directEpisodesObj = parsed.optJSONObject("episodes")
        if (directEpisodesArr != null) {
          collectEpisodeArray(
            arr = directEpisodesArr,
            fallbackProvider = parsed.optString("provider").takeIf { it.isNotBlank() } ?: defaultProvider,
            requestedAnilistId = requestedAnilistId,
            out = rawEpisodes,
            warnings = warnings,
          )
        } else if (directEpisodesObj != null) {
          collectEpisodeSubDubObject(
            obj = directEpisodesObj,
            fallbackProvider = parsed.optString("provider").takeIf { it.isNotBlank() } ?: defaultProvider,
            requestedAnilistId = requestedAnilistId,
            out = rawEpisodes,
            warnings = warnings,
          )
        }

        val dataObj = parsed.optJSONObject("data")
        val dataArr = parsed.optJSONArray("data")
        if (dataArr != null) {
          collectEpisodeArray(
            arr = dataArr,
            fallbackProvider = defaultProvider,
            requestedAnilistId = requestedAnilistId,
            out = rawEpisodes,
            warnings = warnings,
          )
        }
        val providersObj = parsed.optJSONObject("providers") ?: dataObj ?: parsed
        val keys = providersObj.keys()
        val ignoredMetaKeys =
          setOf(
            "anilistId",
            "anilist_id",
            "anilist",
            "episodes",
            "results",
            "data",
            "providers",
            "success",
            "error",
            "message",
            "page",
            "type",
            "mappings",
            "meta",
            "id",
          )
        while (keys.hasNext()) {
          val key = keys.next()
          if (key in ignoredMetaKeys) {
            continue
          }
          val normalizedKey = key.lowercase().trim()
          val providerHint = if (normalizedKey in ANIVEXA_PROVIDER_KEYS) normalizedKey else key
          when (val child = providersObj.opt(key)) {
            is JSONArray ->
              collectEpisodeArray(
                arr = child,
                fallbackProvider = providerHint,
                requestedAnilistId = requestedAnilistId,
                out = rawEpisodes,
                warnings = warnings,
              )
            is JSONObject -> {
              val childEchoId = readPositiveLong(child, "anilistId", "anilist_id", "anilist")
              if (childEchoId != null && childEchoId != requestedAnilistId) {
                hasMismatch = true
                warnings.add("تجاهل قائمة المزوّد $providerHint لتعارض AniList ID (#$childEchoId != #$requestedAnilistId)")
                if (strictAniListMapping) continue
              }
              val childArr = child.optJSONArray("episodes") ?: child.optJSONArray("results") ?: child.optJSONArray("data")
              val childEpisodesObj = child.optJSONObject("episodes")
              if (childArr != null) {
                collectEpisodeArray(
                  arr = childArr,
                  fallbackProvider = providerHint,
                  requestedAnilistId = requestedAnilistId,
                  out = rawEpisodes,
                  warnings = warnings,
                )
              } else if (childEpisodesObj != null) {
                collectEpisodeSubDubObject(
                  obj = childEpisodesObj,
                  fallbackProvider = providerHint,
                  requestedAnilistId = requestedAnilistId,
                  out = rawEpisodes,
                  warnings = warnings,
                )
              }
            }
          }
        }
      }
      else -> {
        return AnivexaCatalogResult.Failure(
          state = AnivexaHealthState.FAILED,
          safeMessageAr = "بنية JSON غير متوقعة في استجابة الحلقات.",
        )
      }
    }

    val seenIds = mutableSetOf<String>()
    val deduped = mutableListOf<AnivexaNormalizedEpisode>()
    var duplicateCount = 0
    for (ep in rawEpisodes) {
      val dedupKey = "${ep.providerKey}|${ep.providerEpisodeId}"
      if (!seenIds.add(dedupKey)) {
        duplicateCount++
      } else {
        deduped.add(ep)
      }
    }
    if (duplicateCount > 0) {
      warnings.add("تم استبعاد $duplicateCount مدخل حلقة مكرر من الاستجابة.")
    }

    val episodesByProvider = deduped.groupBy { it.providerKey }
    val signatureByProvider =
      episodesByProvider.values.map { list ->
        list.map { it.episodeNumber?.toString() ?: it.rawNumberLabel ?: it.providerEpisodeId }.toSet()
      }
    val providerDisagreement =
      episodesByProvider.size > 1 && signatureByProvider.distinct().size > 1
    if (providerDisagreement) {
      warnings.add("تفاوت عدد الحلقات بين المزوّدين — يعرض التطبيق عدد الحلقات الموثّقة دون دمج قسري.")
    }

    return AnivexaCatalogResult.Success(
      anilistId = requestedAnilistId,
      episodes = deduped,
      warnings = warnings.distinct(),
      hasAniListMismatch = hasMismatch,
      duplicateCount = duplicateCount,
      providerDisagreement = providerDisagreement,
    )
  }

  private fun collectEpisodeSubDubObject(
    obj: JSONObject,
    fallbackProvider: String,
    requestedAnilistId: Long,
    out: MutableList<AnivexaNormalizedEpisode>,
    warnings: MutableList<String>,
  ) {
    val subArr = obj.optJSONArray("sub")
    if (subArr != null) {
      collectEpisodeArray(
        arr = subArr,
        fallbackProvider = fallbackProvider,
        requestedAnilistId = requestedAnilistId,
        out = out,
        warnings = warnings,
        defaultTrackHint = "sub",
      )
    }
    val dubArr = obj.optJSONArray("dub")
    if (dubArr != null) {
      collectEpisodeArray(
        arr = dubArr,
        fallbackProvider = fallbackProvider,
        requestedAnilistId = requestedAnilistId,
        out = out,
        warnings = warnings,
        defaultTrackHint = "dub",
      )
    }
    val keys = obj.keys()
    while (keys.hasNext()) {
      val k = keys.next()
      if (k.equals("sub", ignoreCase = true) || k.equals("dub", ignoreCase = true)) continue
      obj.optJSONArray(k)?.let { arr ->
        collectEpisodeArray(
          arr = arr,
          fallbackProvider = fallbackProvider,
          requestedAnilistId = requestedAnilistId,
          out = out,
          warnings = warnings,
          defaultTrackHint = null,
        )
      }
    }
  }

  private fun collectEpisodeArray(
    arr: JSONArray,
    fallbackProvider: String,
    requestedAnilistId: Long,
    out: MutableList<AnivexaNormalizedEpisode>,
    warnings: MutableList<String>,
    defaultTrackHint: String? = null,
  ) {
    for (i in 0 until arr.length()) {
      val item = arr.optJSONObject(i) ?: continue
      val provider =
        item.optString("provider").takeIf { it.isNotBlank() && it != "null" }?.lowercase()
          ?: fallbackProvider
      val epId =
        readString(item, "id", "episodeId", "epId", "slug", "key")
          ?: continue // never guess episode watch IDs if missing from response

      val rawNumStr = readString(item, "number", "episodeNumber", "episode", "ep")
      val parsedNumFloat =
        when (val rawVal = item.opt("number") ?: item.opt("episodeNumber") ?: item.opt("episode") ?: item.opt("ep")) {
          is Number -> rawVal.toDouble()
          is String -> rawVal.trim().toDoubleOrNull()
          else -> null
        }
      val isPositiveIntEpisode = parsedNumFloat != null && parsedNumFloat >= 1.0 && parsedNumFloat % 1.0 == 0.0
      val isZeroPrologue = parsedNumFloat != null && parsedNumFloat == 0.0
      val epNumberInt =
        when {
          isPositiveIntEpisode -> parsedNumFloat!!.toInt()
          isZeroPrologue -> 0
          else -> null
        }
      val flaggedSpecial =
        item.optBoolean("isFiller", false) ||
          item.optBoolean("isSpecial", false) ||
          item.optBoolean("special", false) ||
          (parsedNumFloat != null && !isPositiveIntEpisode)
      if (epNumberInt == null && rawNumStr != null) {
        warnings.add("الحلقة «$rawNumStr» ($provider) ذات ترقيم غير قياسي أو خاصة ولم تُدمج كرقم عادي.")
      }

      val title = readString(item, "title", "name", "episodeTitle")
      val explicitSub = readNullableBool(item, "isSubbed", "hasSub", "sub", "subbed")
      val explicitDub = readNullableBool(item, "isDubbed", "hasDub", "dub", "dubbed")

      // Infer from explicit audio/track fields ONLY if explicitly present, never guessing both
      val audioHint = readString(item, "audio", "track", "type", "language", "lang")?.lowercase() ?: defaultTrackHint
      val finalSub =
        explicitSub
          ?: when {
            audioHint == "sub" -> true
            audioHint == "dub" -> false
            else -> null
          }
      val finalDub =
        explicitDub
          ?: when {
            audioHint == "dub" -> true
            audioHint == "sub" -> false
            else -> null
          }

      out.add(
        AnivexaNormalizedEpisode(
          anilistId = requestedAnilistId,
          providerKey = provider,
          providerEpisodeId = epId,
          episodeNumber = epNumberInt,
          rawNumberLabel = rawNumStr,
          title = title,
          isSubbed = finalSub,
          isDubbed = finalDub,
          isSpecialOrNonInteger = flaggedSpecial,
        )
      )
    }
  }

  fun parseWatchResponse(
    providerKey: String,
    providerEpisodeId: String,
    track: String,
    jsonText: String,
    allowLocalDevOrigin: Boolean,
  ): AnivexaWatchResult {
    val trimmed = jsonText.trim()
    if (trimmed.isEmpty()) {
      return AnivexaWatchResult.Failure(
        state = AnivexaHealthState.FAILED,
        safeMessageAr = "استجابة فارغة من مسار المشاهدة /watch.",
      )
    }
    val parsed =
      runCatching { JSONTokener(trimmed).nextValue() }.getOrNull()
        ?: return AnivexaWatchResult.Failure(
          state = AnivexaHealthState.FAILED,
          safeMessageAr = "تعذّر قراءة بيانات المصادر (استجابة ليست JSON صالحاً).",
        )

    val candidateObjects = mutableListOf<JSONObject>()
    val warnings = mutableListOf<String>()
    var rootNestedObj: JSONObject? = null

    when (parsed) {
      is JSONArray -> {
        for (i in 0 until parsed.length()) {
          parsed.optJSONObject(i)?.let { candidateObjects.add(it) }
        }
      }
      is JSONObject -> {
        if (parsed.optBoolean("encrypted", false) || parsed.optBoolean("isEncrypted", false)) {
          return AnivexaWatchResult.Failure(
            state = AnivexaHealthState.UNSUPPORTED,
            safeMessageAr = "المصدر يعتمد على بث مشفّر أو محمي (DRM) ولا يدعم ANIMORA فك التشفير.",
          )
        }
        val nested = parsed.optJSONObject("data") ?: parsed
        rootNestedObj = nested
        listOf("sources", "streams", "links", "servers", "results").forEach { key ->
          nested.optJSONArray(key)?.let { arr ->
            for (i in 0 until arr.length()) {
              arr.optJSONObject(i)?.let { candidateObjects.add(it) }
            }
          }
        }
        if (candidateObjects.isEmpty()) {
          candidateObjects.add(nested)
        }
      }
      else -> {
        return AnivexaWatchResult.Failure(
          state = AnivexaHealthState.FAILED,
          safeMessageAr = "بنية استجابة غير متوقعة من مسار /watch.",
        )
      }
    }

    val rootHeaders = rootNestedObj?.let { extractSafePlaybackHeaders(it, allowLocalDevOrigin) }.orEmpty()
    val rootRequiresRestrictedAuth = rootNestedObj?.let { hasRestrictedCredentialsOrCookies(it) } == true
    val rootSubtitles = rootNestedObj?.let { extractSubtitles(it, allowLocalDevOrigin) }.orEmpty()

    val results = mutableListOf<AnivexaWatchSource>()
    val seenUrls = mutableSetOf<String>()

    for (obj in candidateObjects) {
      val explicitStreamUrl = readString(obj, "url", "src", "file", "stream", "streamUrl")
      val explicitEmbedUrl = readString(obj, "embed", "embedUrl", "iframe")
      val rawUrl = explicitStreamUrl ?: explicitEmbedUrl ?: continue
      if (!seenUrls.add(rawUrl)) continue

      // Skip inactive mirrors (e.g., animeheaven `isActive: false` with `&error` query tokens)
      val hasExplicitInactive = obj.has("isActive") && !obj.optBoolean("isActive", true)
      val isKnownErrorMirror = rawUrl.contains("&error", ignoreCase = true) || rawUrl.endsWith("/error")
      if (hasExplicitInactive || isKnownErrorMirror) {
        warnings.add("تم تجاوز مرآة بث غير نشطة لدى $providerKey.")
        continue
      }

      // Strictly block DRM/protection/credential/cookie-gated/CAPTCHA flows
      val requiresRestrictedAuth = rootRequiresRestrictedAuth || hasRestrictedCredentialsOrCookies(obj)
      val textHint =
        listOfNotNull(
          readString(obj, "type", "format", "protection", "drm", "note", "message"),
          rawUrl,
        ).joinToString(" ").lowercase()
      val isProtected =
        obj.optBoolean("encrypted", false) ||
          obj.optBoolean("isDrm", false) ||
          obj.optBoolean("drm", false) ||
          PROTECTED_KEYWORDS.any { textHint.contains(it) }

      if (isProtected) {
        results.add(
          AnivexaWatchSource(
            providerKey = providerKey,
            providerEpisodeId = providerEpisodeId,
            track = track,
            url = rawUrl,
            sourceType = null,
            isSupported = false,
            unsupportedReasonAr = "مصدر محمي أو يتطلب تخطي حماية/فك تشفير — مرفوض أمنياً.",
          )
        )
        continue
      }

      if (requiresRestrictedAuth) {
        results.add(
          AnivexaWatchSource(
            providerKey = providerKey,
            providerEpisodeId = providerEpisodeId,
            track = track,
            url = rawUrl,
            sourceType = null,
            isSupported = false,
            unsupportedReasonAr = "يتطلب ملفات تعريف ارتباط أو رموز تفويض خاصة بالخادم غير مدعومة أمنياً.",
          )
        )
        continue
      }

      if (!AnivexaOriginValidator.isSafeStreamUrl(rawUrl, allowLocalDevOrigin)) {
        warnings.add("تم تجاهل رابط مصدر غير آمن أو غير موثوق من $providerKey.")
        continue
      }

      val objHeaders = extractSafePlaybackHeaders(obj, allowLocalDevOrigin)
      val mergedHeaders =
        linkedMapOf<String, String>().apply {
          putAll(rootHeaders)
          putAll(objHeaders)
          // Automatically supply Origin from Referer so strict CDNs (e.g., anipm / settlar.io) accept manifest fetches
          val ref = this["Referer"]
          if (!ref.isNullOrBlank() && this["Origin"].isNullOrBlank()) {
            deriveOriginFromUrl(ref)?.let { this["Origin"] = it }
          }
        }
      val mergedSubs = (rootSubtitles + extractSubtitles(obj, allowLocalDevOrigin)).distinctBy { it.url }

      val quality = readString(obj, "quality", "label", "resolution") ?: "AUTO"
      val explicitType = readString(obj, "type", "format")?.lowercase().orEmpty()
      val cleanUrlPath = rawUrl.substringBefore('?').substringBefore('#')
      val isM3u8 =
        obj.optBoolean("isM3U8", false) ||
          cleanUrlPath.endsWith(".m3u8", ignoreCase = true) ||
          rawUrl.contains(".m3u8", ignoreCase = true) ||
          explicitType.contains("hls")
      val isMpd =
        cleanUrlPath.endsWith(".mpd", ignoreCase = true) ||
          rawUrl.contains(".mpd", ignoreCase = true) ||
          explicitType.contains("dash")
      val isDirectVideo =
        cleanUrlPath.endsWith(".mp4", ignoreCase = true) ||
          cleanUrlPath.endsWith(".mkv", ignoreCase = true) ||
          cleanUrlPath.endsWith(".webm", ignoreCase = true) ||
          rawUrl.contains(".mp4", ignoreCase = true) ||
          rawUrl.contains(".mkv", ignoreCase = true) ||
          rawUrl.contains(".webm", ignoreCase = true) ||
          explicitType == "mp4" ||
          explicitType == "video/mp4"
      val isPureEmbed =
        explicitStreamUrl == null ||
          explicitType.contains("embed") ||
          explicitType.contains("iframe")

      val classifiedType =
        when {
          isMpd -> SourceType.DASH_MPD
          isM3u8 -> SourceType.HLS_M3U8
          isDirectVideo && !isPureEmbed -> SourceType.DIRECT_MP4
          else -> SourceType.OFFICIAL_EMBED
        }

      val backupEmbed =
        (explicitEmbedUrl ?: rootNestedObj?.let { readString(it, "embedUrl", "embed", "iframe") })
          ?.takeIf {
            it != rawUrl &&
              AnivexaOriginValidator.isSafeStreamUrl(it, allowLocalDevOrigin) &&
              PROTECTED_KEYWORDS.none { kw -> it.lowercase().contains(kw) }
          }

      results.add(
        AnivexaWatchSource(
          providerKey = providerKey,
          providerEpisodeId = providerEpisodeId,
          track = track,
          url = rawUrl,
          sourceType = classifiedType,
          quality = quality,
          isSupported = true,
          headers = mergedHeaders,
          subtitles = mergedSubs,
          isActive = true,
          embedUrl = backupEmbed,
        )
      )
    }

    // Add root backup embedUrl/embed as lowest-priority WebView fallback if not already in list
    val rootBackupEmbed =
      rootNestedObj?.let { readString(it, "embedUrl", "embed", "iframe") }
        ?.takeIf {
          seenUrls.add(it) &&
            AnivexaOriginValidator.isSafeStreamUrl(it, allowLocalDevOrigin) &&
            PROTECTED_KEYWORDS.none { kw -> it.lowercase().contains(kw) }
        }
    if (rootBackupEmbed != null && !rootRequiresRestrictedAuth) {
      results.add(
        AnivexaWatchSource(
          providerKey = providerKey,
          providerEpisodeId = providerEpisodeId,
          track = track,
          url = rootBackupEmbed,
          sourceType = SourceType.OFFICIAL_EMBED,
          quality = "EMBED",
          isSupported = true,
          headers = rootHeaders,
          subtitles = rootSubtitles,
          isActive = true,
        )
      )
    }

    if (results.isEmpty()) {
      return AnivexaWatchResult.Failure(
        state = AnivexaHealthState.FAILED,
        safeMessageAr = "لم تُرجع الاستجابة أي روابط بث أو تضمين صالحة.",
      )
    }
    return AnivexaWatchResult.Success(sources = results, warnings = warnings)
  }

  private fun hasRestrictedCredentialsOrCookies(obj: JSONObject): Boolean {
    if (obj.optJSONObject("cookies")?.let { it.length() > 0 } == true) return true
    if (readString(obj, "cookie", "authorization") != null) return true
    val headersObj = obj.optJSONObject("headers") ?: return false
    val keys = headersObj.keys()
    while (keys.hasNext()) {
      val k = keys.next().trim().lowercase()
      if (k == "cookie" || k == "set-cookie" || k == "authorization") return true
    }
    return false
  }

  private fun extractSafePlaybackHeaders(
    obj: JSONObject,
    allowLocalDevOrigin: Boolean,
  ): Map<String, String> {
    val out = linkedMapOf<String, String>()
    readString(obj, "referer", "Referer")
      ?.takeIf { AnivexaOriginValidator.isSafeStreamUrl(it, allowLocalDevOrigin) }
      ?.let { out["Referer"] = it }
    readString(obj, "origin", "Origin")
      ?.takeIf { AnivexaOriginValidator.isSafeStreamUrl(it, allowLocalDevOrigin) }
      ?.let { out["Origin"] = it }
    readString(obj, "userAgent", "user-agent", "User-Agent")
      ?.replace("\r", "")
      ?.replace("\n", "")
      ?.takeIf { it.isNotBlank() }
      ?.let { out["User-Agent"] = it }

    val headersObj = obj.optJSONObject("headers")
    if (headersObj != null) {
      val keys = headersObj.keys()
      while (keys.hasNext()) {
        val rawKey = keys.next().trim()
        val rawVal = headersObj.optString(rawKey).replace("\r", "").replace("\n", "").trim()
        if (rawVal.isBlank() || rawVal == "null") continue
        when (rawKey.lowercase()) {
          "referer" ->
            if (AnivexaOriginValidator.isSafeStreamUrl(rawVal, allowLocalDevOrigin)) {
              out["Referer"] = rawVal
            }
          "origin" ->
            if (AnivexaOriginValidator.isSafeStreamUrl(rawVal, allowLocalDevOrigin)) {
              out["Origin"] = rawVal
            }
          "user-agent" -> out["User-Agent"] = rawVal
        }
      }
    }
    val ref = out["Referer"]
    if (!ref.isNullOrBlank() && out["Origin"].isNullOrBlank()) {
      deriveOriginFromUrl(ref)?.let { out["Origin"] = it }
    }
    return out
  }

  private fun extractSubtitles(
    obj: JSONObject,
    allowLocalDevOrigin: Boolean,
  ): List<AnivexaSubtitleTrack> {
    val out = mutableListOf<AnivexaSubtitleTrack>()
    val seen = mutableSetOf<String>()
    listOf("subtitles", "tracks", "captions").forEach { key ->
      val arr = obj.optJSONArray(key) ?: return@forEach
      for (i in 0 until arr.length()) {
        val item = arr.optJSONObject(i) ?: continue
        val subUrl = readString(item, "url", "src", "file") ?: continue
        if (!AnivexaOriginValidator.isSafeStreamUrl(subUrl, allowLocalDevOrigin)) continue
        if (!seen.add(subUrl)) continue
        val label = readString(item, "label", "name", "lang") ?: "Subtitle ${out.size + 1}"
        val lang = readString(item, "srclang", "lang", "language") ?: label.take(2).lowercase()
        out.add(AnivexaSubtitleTrack(url = subUrl, label = label, language = lang))
      }
    }
    return out
  }

  private fun deriveOriginFromUrl(rawUrl: String): String? =
    runCatching {
      val uri = java.net.URI(rawUrl.trim())
      val scheme = uri.scheme?.lowercase() ?: return null
      val host = uri.host?.lowercase() ?: return null
      if ((scheme != "https" && scheme != "http") || host.isBlank()) return null
      buildString {
        append(scheme).append("://").append(host)
        if (uri.port != -1 && uri.port != 80 && uri.port != 443) {
          append(':').append(uri.port)
        }
      }
    }.getOrNull()

  private fun readPositiveLong(obj: JSONObject, vararg keys: String): Long? {
    for (k in keys) {
      if (!obj.has(k) || obj.isNull(k)) continue
      val v =
        when (val raw = obj.opt(k)) {
          is Number -> raw.toLong()
          is String -> raw.trim().toLongOrNull()
          else -> null
        }
      if (v != null && v > 0L) return v
    }
    return null
  }

  private fun readString(obj: JSONObject, vararg keys: String): String? {
    for (k in keys) {
      if (!obj.has(k) || obj.isNull(k)) continue
      val s = obj.optString(k).trim()
      if (s.isNotEmpty() && s != "null") return s
    }
    return null
  }

  private fun readNullableBool(obj: JSONObject, vararg keys: String): Boolean? {
    for (k in keys) {
      if (!obj.has(k) || obj.isNull(k)) continue
      val raw = obj.opt(k)
      when (raw) {
        is Boolean -> return raw
        is Number -> return raw.toInt() != 0
        is String -> {
          val lower = raw.trim().lowercase()
          if (lower == "true" || lower == "1" || lower == "yes") return true
          if (lower == "false" || lower == "0" || lower == "no") return false
        }
      }
    }
    return null
  }
}
