package com.example.core.provider.addons

import android.net.Uri
import androidx.media3.common.MimeTypes
import com.example.core.player.ExternalSubtitleTrack
import com.example.core.security.UrlSafetyValidator
import com.example.data.local.SourceType
import java.net.URI
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject

class AddonProtocolClient(
  private val okHttpClient: OkHttpClient,
) {
  private val kitsuCache = ConcurrentHashMap<String, KitsuMetaResolution>()
  private val tmdbImdbCache = ConcurrentHashMap<String, String>()

  private fun isSafePublicHttpsUrl(url: String): Boolean {
    val clean = url.trim()
    if (clean.isEmpty() || clean.length > 2048) return false
    val uri = runCatching { URI(clean) }.getOrNull() ?: return false
    if (!uri.scheme.equals("https", ignoreCase = true)) return false
    val host = uri.host?.lowercase() ?: return false
    if (host in setOf("localhost", "127.0.0.1", "0.0.0.0", "169.254.169.254", "::1", "[::1]")) {
      return false
    }
    if (host.startsWith("10.") || host.startsWith("192.168.")) return false
    if (host.startsWith("172.")) {
      val octet = host.removePrefix("172.").substringBefore(".").toIntOrNull()
      if (octet != null && octet in 16..31) return false
    }
    return runCatching { UrlSafetyValidator.isSafeHttpsUrl(clean) }.getOrDefault(true)
  }

  suspend fun fetchManifest(manifestUrl: String): Result<StremioManifestSummary> =
    withContext(Dispatchers.IO) {
      runCatching {
        val normalized = AddonUrlHelper.normalizeManifestUrl(manifestUrl)
        require(isSafePublicHttpsUrl(normalized)) { "رابط الـ Manifest يجب أن يكون رابط HTTPS عام صالح" }
        val startMs = System.currentTimeMillis()
        val req =
          Request.Builder()
            .url(normalized)
            .header("Accept", "application/json")
            .header("User-Agent", USER_AGENT)
            .get()
            .build()
        okHttpClient.newCall(req).execute().use { res ->
          val latency = (System.currentTimeMillis() - startMs).coerceAtLeast(1L)
          val body = res.body?.string().orEmpty()
          if (!res.isSuccessful) {
            error("HTTP ${res.code}: تعذّر قراءة manifest الإضافة")
          }
          val json = JSONObject(body)
          val id = json.optString("id").ifBlank { error("ملف manifest لا يحتوي على id") }
          val name = json.optString("name").ifBlank { id }
          val version = json.optString("version").ifBlank { "1.0.0" }
          val description = json.optString("description")
          val resources = parseResourceNames(json.optJSONArray("resources"))
          val types = parseStringArray(json.optJSONArray("types"))
          val prefixes = parseStringArray(json.optJSONArray("idPrefixes"))
          val hints = json.optJSONObject("behaviorHints")
          val configurable = hints?.optBoolean("configurable", false) ?: false
          val configReq = hints?.optBoolean("configurationRequired", false) ?: false
          StremioManifestSummary(
            id = id,
            name = name,
            version = version,
            description = description,
            resources = resources,
            types = types,
            idPrefixes = prefixes,
            configurable = configurable,
            configurationRequired = configReq,
            httpCode = res.code,
            latencyMs = latency,
          )
        }
      }
    }

  suspend fun resolveKitsuAndImdb(
    kitsuManifestOrBaseUrl: String,
    titleCandidates: List<String>,
  ): KitsuMetaResolution? =
    withContext(Dispatchers.IO) {
      val baseUrl = AddonUrlHelper.toBaseUrl(kitsuManifestOrBaseUrl)
      if (!isSafePublicHttpsUrl(baseUrl)) return@withContext null

      val cleanTitles =
        titleCandidates.map { it.trim() }.filter { it.length >= 2 }.distinct()
      for (title in cleanTitles) {
        val cacheKey = "${baseUrl}_${title.lowercase()}"
        kitsuCache[cacheKey]?.let { return@withContext it }

        val encoded = Uri.encode(title)
        val searchUrl = "$baseUrl/catalog/anime/kitsu-anime-list/search=$encoded.json"
        val json = executeJsonGet(searchUrl)?.first ?: continue
        val metas = json.optJSONArray("metas") ?: continue
        if (metas.length() == 0) continue

        val chosen = pickBestMetaMatch(metas, title) ?: continue
        var kitsuId = chosen.optString("kitsu_id").ifBlank { chosen.optString("id") }
        if (kitsuId.isNotBlank() && !kitsuId.startsWith("kitsu:")) {
          kitsuId = "kitsu:$kitsuId"
        }
        var imdbId = chosen.optString("imdb_id").takeIf { it.startsWith("tt") }
        val metaTitle = chosen.optString("name").takeIf { it.isNotBlank() }
        val poster = chosen.optString("poster").takeIf { it.startsWith("https://") }

        // If imdb_id wasn't in catalog result, query Kitsu meta endpoint
        if (imdbId == null && kitsuId.isNotBlank()) {
          val metaUrl = "$baseUrl/meta/anime/${Uri.encode(kitsuId)}.json"
          val metaObj = executeJsonGet(metaUrl)?.first?.optJSONObject("meta")
          val metaImdb = metaObj?.optString("imdb_id")?.takeIf { it.startsWith("tt") }
          if (metaImdb != null) imdbId = metaImdb
        }

        val result =
          KitsuMetaResolution(
            kitsuId = kitsuId.takeIf { it.isNotBlank() },
            imdbId = imdbId,
            title = metaTitle,
            posterUrl = poster,
          )
        kitsuCache[cacheKey] = result
        return@withContext result
      }
      null
    }

  suspend fun resolveImdbViaTmdb(
    tmdbManifestOrBaseUrl: String,
    titleCandidates: List<String>,
    isMovie: Boolean,
  ): String? =
    withContext(Dispatchers.IO) {
      val baseUrl = AddonUrlHelper.toBaseUrl(tmdbManifestOrBaseUrl)
      if (!isSafePublicHttpsUrl(baseUrl)) return@withContext null
      val typePath = if (isMovie) "movie" else "series"
      val catalogId = "tmdb.top"
      for (title in titleCandidates.map { it.trim() }.filter { it.length >= 2 }.distinct()) {
        val cacheKey = "${baseUrl}_${typePath}_${title.lowercase()}"
        tmdbImdbCache[cacheKey]?.let { return@withContext it }

        val url = "$baseUrl/catalog/$typePath/$catalogId/search=${Uri.encode(title)}.json"
        val json = executeJsonGet(url)?.first ?: continue
        val metas = json.optJSONArray("metas") ?: continue
        for (i in 0 until metas.length()) {
          val obj = metas.optJSONObject(i) ?: continue
          val imdbId =
            obj.optString("imdb_id").takeIf { it.startsWith("tt") }
              ?: obj.optString("id").takeIf { it.startsWith("tt") }
          if (imdbId != null) {
            tmdbImdbCache[cacheKey] = imdbId
            return@withContext imdbId
          }
        }
      }
      null
    }

  suspend fun fetchStreams(
    slotId: String,
    manifestOrBaseUrl: String,
    nativeAlias: String,
    type: String,
    stremioMediaId: String,
  ): AddonStreamFetchOutcome =
    withContext(Dispatchers.IO) {
      val baseUrl = AddonUrlHelper.toBaseUrl(manifestOrBaseUrl)
      if (!isSafePublicHttpsUrl(baseUrl)) {
        return@withContext AddonStreamFetchOutcome(
          statusMessageAr = "رابط الإضافة غير صالح",
          needsConfig = true,
        )
      }

      val url = "$baseUrl/stream/$type/${Uri.encode(stremioMediaId)}.json"
      val startMs = System.currentTimeMillis()
      val pair = executeJsonGetWithStatus(url)
      val latency = (System.currentTimeMillis() - startMs).coerceAtLeast(1L)
      val httpCode = pair.second

      if (httpCode == 401 || httpCode == 403) {
        return@withContext AddonStreamFetchOutcome(
          httpCode = httpCode,
          latencyMs = latency,
          statusMessageAr = "الخادم يتطلب رابط تهيئة (Manifest مع Debrid أو خادم خاص)",
          needsConfig = true,
        )
      }
      val json = pair.first
      if (json == null) {
        return@withContext AddonStreamFetchOutcome(
          httpCode = httpCode,
          latencyMs = latency,
          statusMessageAr = if (httpCode != null) "استجابة HTTP $httpCode" else "تعذّر الاتصال بالخادم",
        )
      }

      val streamsArr = json.optJSONArray("streams") ?: JSONArray()
      val items = mutableListOf<AddonStreamItem>()
      var infoHashOnlyCount = 0
      var directIdx = 1

      for (i in 0 until streamsArr.length()) {
        val obj = streamsArr.optJSONObject(i) ?: continue
        val directUrl = obj.optString("url").trim()
        if (directUrl.isNotBlank() && isSafePublicHttpsUrl(directUrl)) {
          val rawTitle = listOf(obj.optString("name"), obj.optString("title"), obj.optString("description")).joinToString(" ")
          val quality = AddonDisplayMasker.detectQualityLabel("$rawTitle $directUrl")
          val isHls = directUrl.contains(".m3u8", ignoreCase = true)
          val isDash = directUrl.contains(".mpd", ignoreCase = true)
          val sourceType =
            when {
              isHls -> SourceType.HLS_M3U8
              isDash -> SourceType.DASH_MPD
              else -> SourceType.DIRECT_MP4
            }
          val headers = extractHeaders(obj.optJSONObject("behaviorHints"))
          items.add(
            AddonStreamItem(
              slotId = slotId,
              directHttpsUrl = directUrl,
              sourceType = sourceType,
              qualityLabel = quality,
              maskedDisplayName = AddonDisplayMasker.buildNativeServerLabel(nativeAlias, directIdx++, quality),
              requestHeaders = headers,
            )
          )
        } else if (obj.optString("infoHash").isNotBlank()) {
          infoHashOnlyCount++
        }
      }

      val statusMsg =
        when {
          items.isNotEmpty() -> "تم العثور على ${items.size} رابط بث مباشر"
          infoHashOnlyCount > 0 ->
            "عُثر على $infoHashOnlyCount نتيجة P2P فقط — فعّل رابط Manifest مع Debrid لتحويلها إلى بث مباشر"
          else -> "لا توجد روابط بث مباشر مطابقة دون تهيئة Debrid"
        }

      AddonStreamFetchOutcome(
        items = items,
        infoHashOnlyCount = infoHashOnlyCount,
        httpCode = httpCode,
        latencyMs = latency,
        statusMessageAr = statusMsg,
        needsConfig = items.isEmpty() && infoHashOnlyCount > 0,
      )
    }

  suspend fun fetchSubtitles(
    subManifestOrBaseUrl: String,
    imdbId: String,
    seasonNumber: Int,
    episodeNumber: Int,
    isMovie: Boolean,
    preferredLangCode: String = "AR",
  ): List<ExternalSubtitleTrack> =
    withContext(Dispatchers.IO) {
      if (!imdbId.startsWith("tt")) return@withContext emptyList()
      val baseUrl = AddonUrlHelper.toBaseUrl(subManifestOrBaseUrl)
      if (!isSafePublicHttpsUrl(baseUrl)) return@withContext emptyList()

      val type = if (isMovie) "movie" else "series"
      val mediaId = if (isMovie) imdbId else "$imdbId:$seasonNumber:$episodeNumber"
      val url = "$baseUrl/subtitles/$type/${Uri.encode(mediaId)}.json"
      val json = executeJsonGet(url)?.first ?: return@withContext emptyList()
      val subsArr = json.optJSONArray("subtitles") ?: return@withContext emptyList()

      val normalizedPref =
        when (preferredLangCode.uppercase()) {
          "AR" -> "ar"
          "EN" -> "en"
          "FR" -> "fr"
          else -> "ar"
        }

      val collected = mutableListOf<ExternalSubtitleTrack>()
      val seenPerLang = mutableMapOf<String, Int>()

      for (i in 0 until subsArr.length()) {
        val obj = subsArr.optJSONObject(i) ?: continue
        val subUrl = obj.optString("url").trim()
        if (!isSafePublicHttpsUrl(subUrl)) continue
        val rawLang = obj.optString("lang").lowercase()
        val iso2 = mapSubtitleLangToIso2(rawLang)
        if (iso2 !in setOf("ar", "en", "fr")) continue

        val countForLang = seenPerLang[iso2] ?: 0
        if (countForLang >= 2) continue
        seenPerLang[iso2] = countForLang + 1

        val mime =
          if (subUrl.contains(".vtt", ignoreCase = true)) MimeTypes.TEXT_VTT
          else MimeTypes.APPLICATION_SUBRIP

        val track =
          AddonDisplayMasker.sanitizeSubtitleTrack(
            ExternalSubtitleTrack(
              url = subUrl,
              language = iso2,
              label = iso2.uppercase(),
              mimeType = mime,
            )
          )
        collected.add(track)
      }

      collected.sortedBy {
        when (it.language) {
          normalizedPref -> 0
          "ar" -> 1
          "en" -> 2
          "fr" -> 3
          else -> 4
        }
      }
    }

  private fun mapSubtitleLangToIso2(rawLang: String): String =
    when {
      rawLang == "ara" || rawLang == "ar" || rawLang.startsWith("ar-") -> "ar"
      rawLang == "eng" || rawLang == "en" || rawLang.startsWith("en-") -> "en"
      rawLang == "fre" || rawLang == "fra" || rawLang == "fr" || rawLang.startsWith("fr-") -> "fr"
      else -> rawLang.take(2)
    }

  private fun pickBestMetaMatch(metas: JSONArray, query: String): JSONObject? {
    val qLower = query.trim().lowercase()
    for (i in 0 until metas.length()) {
      val obj = metas.optJSONObject(i) ?: continue
      val name = obj.optString("name").trim().lowercase()
      if (name == qLower) return obj
      val aliases = obj.optJSONArray("aliases")
      if (aliases != null) {
        for (a in 0 until aliases.length()) {
          if (aliases.optString(a).trim().lowercase() == qLower) return obj
        }
      }
    }
    return metas.optJSONObject(0)
  }

  private fun extractHeaders(hints: JSONObject?): Map<String, String> {
    val reqHeaders = hints?.optJSONObject("proxyHeaders")?.optJSONObject("request") ?: return emptyMap()
    val result = mutableMapOf<String, String>()
    val keys = reqHeaders.keys()
    while (keys.hasNext()) {
      val k = keys.next()
      val v = reqHeaders.optString(k)
      if (k.isNotBlank() && v.isNotBlank() && !k.equals("Authorization", ignoreCase = true)) {
        result[k] = v
      }
    }
    return result
  }

  private fun parseResourceNames(arr: JSONArray?): List<String> {
    if (arr == null) return emptyList()
    val out = mutableListOf<String>()
    for (i in 0 until arr.length()) {
      val item = arr.opt(i)
      when (item) {
        is String -> out.add(item)
        is JSONObject -> item.optString("name").takeIf { it.isNotBlank() }?.let { out.add(it) }
      }
    }
    return out
  }

  private fun parseStringArray(arr: JSONArray?): List<String> {
    if (arr == null) return emptyList()
    val out = mutableListOf<String>()
    for (i in 0 until arr.length()) {
      arr.optString(i).takeIf { it.isNotBlank() }?.let { out.add(it) }
    }
    return out
  }

  private fun executeJsonGet(url: String): Pair<JSONObject?, Int?>? {
    val res = executeJsonGetWithStatus(url)
    return if (res.first != null) res else null
  }

  private fun executeJsonGetWithStatus(url: String): Pair<JSONObject?, Int?> {
    return runCatching {
      val req =
        Request.Builder()
          .url(url)
          .header("Accept", "application/json")
          .header("User-Agent", USER_AGENT)
          .get()
          .build()
      okHttpClient.newCall(req).execute().use { res ->
        val code = res.code
        if (!res.isSuccessful) {
          return@use null to code
        }
        val body = res.body?.string().orEmpty()
        val obj = runCatching { JSONObject(body) }.getOrNull()
        obj to code
      }
    }.getOrElse { null to null }
  }

  companion object {
    private const val USER_AGENT = "ANIMORA-Android/1.0"
  }
}
