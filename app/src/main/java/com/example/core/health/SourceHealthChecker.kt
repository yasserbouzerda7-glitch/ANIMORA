package com.example.core.health

import com.example.core.security.UrlSafetyValidator
import com.example.data.local.HealthFailureCategory
import com.example.data.local.SourceHealthState
import com.example.data.local.SourceType
import com.example.data.local.VideoSourceEntity
import java.io.File
import java.io.InterruptedIOException
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import java.util.concurrent.TimeUnit
import javax.net.ssl.SSLException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response

data class SourceDiagnosticResult(
  val healthState: SourceHealthState,
  val failureCategory: HealthFailureCategory,
  val httpStatusCode: Int?,
  val safeErrorDetails: String?,
  val checkedAtMs: Long,
)

class SourceHealthChecker(
  private val okHttpClient: OkHttpClient,
) {
  suspend fun checkSource(
    source: VideoSourceEntity,
    timeoutSeconds: Int = DEFAULT_TIMEOUT_SECONDS,
  ): SourceDiagnosticResult =
    withContext(Dispatchers.IO) {
      val now = System.currentTimeMillis()
      val clampedTimeout = timeoutSeconds.coerceIn(MIN_TIMEOUT_SECONDS, MAX_TIMEOUT_SECONDS)

      if (source.id.startsWith("offline_") || source.url.startsWith("file://")) {
        return@withContext checkOfflineSource(source.url, now)
      }

      if (!UrlSafetyValidator.isSafeHttpsUrl(source.url)) {
        return@withContext SourceDiagnosticResult(
          healthState = SourceHealthState.UNSUPPORTED,
          failureCategory = HealthFailureCategory.UNSUPPORTED_CONTENT,
          httpStatusCode = null,
          safeErrorDetails = "الرابط غير مدعوم أو ليس بصيغة HTTPS آمنة",
          checkedAtMs = now,
        )
      }

      val client =
        okHttpClient
          .newBuilder()
          .connectTimeout(clampedTimeout.toLong(), TimeUnit.SECONDS)
          .readTimeout(clampedTimeout.toLong(), TimeUnit.SECONDS)
          .writeTimeout(clampedTimeout.toLong(), TimeUnit.SECONDS)
          .callTimeout(clampedTimeout.toLong(), TimeUnit.SECONDS)
          .followRedirects(true)
          .build()

      val type = SourceType.entries.firstOrNull { it.name == source.sourceType } ?: SourceType.DIRECT_MP4

      try {
        when (type) {
          SourceType.DIRECT_MP4 -> checkDirectStream(client, source.url, now)
          SourceType.HLS_M3U8 -> checkHlsManifest(client, source.url, now)
          SourceType.DASH_MPD -> checkDashManifest(client, source.url, now)
          SourceType.OFFICIAL_EMBED -> checkOfficialEmbed(client, source.url, now)
        }
      } catch (e: CancellationException) {
        throw e
      } catch (e: SocketTimeoutException) {
        SourceDiagnosticResult(
          healthState = SourceHealthState.TIMED_OUT,
          failureCategory = HealthFailureCategory.TIMEOUT,
          httpStatusCode = null,
          safeErrorDetails = "انتهت مهلة الفحص بعد $clampedTimeout ثوانٍ",
          checkedAtMs = now,
        )
      } catch (e: InterruptedIOException) {
        SourceDiagnosticResult(
          healthState = SourceHealthState.TIMED_OUT,
          failureCategory = HealthFailureCategory.TIMEOUT,
          httpStatusCode = null,
          safeErrorDetails = "انقطع الاتصال أو انتهت المهلة بعد $clampedTimeout ثوانٍ",
          checkedAtMs = now,
        )
      } catch (e: UnknownHostException) {
        SourceDiagnosticResult(
          healthState = SourceHealthState.FAILED,
          failureCategory = HealthFailureCategory.NETWORK_ERROR,
          httpStatusCode = null,
          safeErrorDetails = "تعذّر العثور على الخادم (خطأ DNS)",
          checkedAtMs = now,
        )
      } catch (e: SSLException) {
        SourceDiagnosticResult(
          healthState = SourceHealthState.FAILED,
          failureCategory = HealthFailureCategory.NETWORK_ERROR,
          httpStatusCode = null,
          safeErrorDetails = "فشل التحقق الأمني من شهادة TLS/HTTPS",
          checkedAtMs = now,
        )
      } catch (e: Exception) {
        SourceDiagnosticResult(
          healthState = SourceHealthState.FAILED,
          failureCategory = HealthFailureCategory.NETWORK_ERROR,
          httpStatusCode = null,
          safeErrorDetails = sanitizeErrorText(e.message) ?: "خطأ غير متوقع في الشبكة أثناء الفحص",
          checkedAtMs = now,
        )
      }
    }

  private fun checkOfflineSource(rawUrl: String, now: Long): SourceDiagnosticResult {
    val cleanPath = rawUrl.removePrefix("file://")
    val file = File(cleanPath)
    return if (file.exists() && file.isFile && file.length() > 0L) {
      SourceDiagnosticResult(
        healthState = SourceHealthState.ACCESSIBLE_VERIFIED,
        failureCategory = HealthFailureCategory.NONE,
        httpStatusCode = null,
        safeErrorDetails = "ملف التنزيل المحلي موجود وصالح للقراءة",
        checkedAtMs = now,
      )
    } else {
      SourceDiagnosticResult(
        healthState = SourceHealthState.FAILED,
        failureCategory = HealthFailureCategory.UNSUPPORTED_CONTENT,
        httpStatusCode = null,
        safeErrorDetails = "ملف التنزيل المحلي غير موجود أو فارغ",
        checkedAtMs = now,
      )
    }
  }

  private fun checkDirectStream(
    client: OkHttpClient,
    url: String,
    now: Long,
  ): SourceDiagnosticResult {
    val headReq =
      Request.Builder()
        .url(url)
        .head()
        .header("User-Agent", USER_AGENT)
        .build()

    client.newCall(headReq).execute().use { headRes ->
      if (headRes.code in setOf(400, 403, 405, 501)) {
        val rangeReq =
          Request.Builder()
            .url(url)
            .get()
            .header("Range", "bytes=0-0")
            .header("User-Agent", USER_AGENT)
            .build()
        client.newCall(rangeReq).execute().use { rangeRes ->
          return evaluateDirectStreamResponse(rangeRes, now)
        }
      }
      return evaluateDirectStreamResponse(headRes, now)
    }
  }

  private fun evaluateDirectStreamResponse(response: Response, now: Long): SourceDiagnosticResult {
    val code = response.code
    val contentType = response.header("Content-Type")?.lowercase().orEmpty()
    return when {
      code in 200..299 -> {
        when {
          contentType.startsWith("text/html") || contentType.startsWith("application/xhtml") ->
            SourceDiagnosticResult(
              healthState = SourceHealthState.UNSUPPORTED,
              failureCategory = HealthFailureCategory.UNSUPPORTED_CONTENT,
              httpStatusCode = code,
              safeErrorDetails = "الرابط أعاد صفحة HTML وليس ملف فيديو MP4 مباشر",
              checkedAtMs = now,
            )
          contentType.contains("mpegurl") ->
            SourceDiagnosticResult(
              healthState = SourceHealthState.UNSUPPORTED,
              failureCategory = HealthFailureCategory.UNSUPPORTED_CONTENT,
              httpStatusCode = code,
              safeErrorDetails = "الرابط يشير إلى قائمة HLS بينما النوع المختار MP4 مباشر",
              checkedAtMs = now,
            )
          contentType.isBlank() ||
            contentType.startsWith("video/") ||
            contentType.contains("octet-stream") ->
            SourceDiagnosticResult(
              healthState = SourceHealthState.ACCESSIBLE_VERIFIED,
              failureCategory = HealthFailureCategory.NONE,
              httpStatusCode = code,
              safeErrorDetails = "تم التحقق من استجابة بث الفيديو المباشر (HTTP $code)",
              checkedAtMs = now,
            )
          else ->
            SourceDiagnosticResult(
              healthState = SourceHealthState.UNSUPPORTED,
              failureCategory = HealthFailureCategory.UNSUPPORTED_CONTENT,
              httpStatusCode = code,
              safeErrorDetails = "نوع المحتوى غير مدعوم للبث المباشر: ${contentType.substringBefore(';')}",
              checkedAtMs = now,
            )
        }
      }
      code == 429 || code == 503 ->
        SourceDiagnosticResult(
          healthState = SourceHealthState.TEMPORARILY_UNAVAILABLE,
          failureCategory = HealthFailureCategory.HTTP_ERROR,
          httpStatusCode = code,
          safeErrorDetails = "الخادم مزدحم أو متوقف مؤقتاً (HTTP $code)",
          checkedAtMs = now,
        )
      else ->
        SourceDiagnosticResult(
          healthState = SourceHealthState.FAILED,
          failureCategory = HealthFailureCategory.HTTP_ERROR,
          httpStatusCode = code,
          safeErrorDetails = "فشل الوصول للمصدر المباشر (HTTP $code)",
          checkedAtMs = now,
        )
    }
  }

  private fun checkHlsManifest(
    client: OkHttpClient,
    url: String,
    now: Long,
  ): SourceDiagnosticResult {
    val req =
      Request.Builder()
        .url(url)
        .get()
        .header("User-Agent", USER_AGENT)
        .header("Accept", "application/vnd.apple.mpegurl, application/x-mpegURL, text/plain, */*")
        .build()

    client.newCall(req).execute().use { res ->
      val code = res.code
      val contentType = res.header("Content-Type")?.lowercase().orEmpty()
      if (code !in 200..299) {
        return SourceDiagnosticResult(
          healthState =
            if (code == 429 || code == 503) SourceHealthState.TEMPORARILY_UNAVAILABLE
            else SourceHealthState.FAILED,
          failureCategory = HealthFailureCategory.HTTP_ERROR,
          httpStatusCode = code,
          safeErrorDetails =
            if (code == 429 || code == 503) "خادم البث متوقف مؤقتاً (HTTP $code)"
            else "فشل جلب قائمة HLS (HTTP $code)",
          checkedAtMs = now,
        )
      }

      val bodyPreview = readLimitedText(res, MAX_MANIFEST_PREVIEW_BYTES)
      val trimmed = bodyPreview.trimStart()
      return when {
        trimmed.startsWith("#EXTM3U") || trimmed.take(512).contains("#EXTM3U") ->
          SourceDiagnosticResult(
            healthState = SourceHealthState.ACCESSIBLE_VERIFIED,
            failureCategory = HealthFailureCategory.NONE,
            httpStatusCode = code,
            safeErrorDetails = "تم التحقق من ترويسة قائمة HLS (#EXTM3U) بنجاح",
            checkedAtMs = now,
          )
        trimmed.startsWith("<html", ignoreCase = true) ||
          trimmed.startsWith("<!doctype", ignoreCase = true) ||
          contentType.startsWith("text/html") ->
          SourceDiagnosticResult(
            healthState = SourceHealthState.UNSUPPORTED,
            failureCategory = HealthFailureCategory.UNSUPPORTED_CONTENT,
            httpStatusCode = code,
            safeErrorDetails = "الرابط أعاد صفحة HTML بدلاً من قائمة بث .m3u8 صالحة",
            checkedAtMs = now,
          )
        else ->
          SourceDiagnosticResult(
            healthState = SourceHealthState.UNSUPPORTED,
            failureCategory = HealthFailureCategory.UNSUPPORTED_CONTENT,
            httpStatusCode = code,
            safeErrorDetails = "الاستجابة لا تحتوي ترويسة #EXTM3U صالحة",
            checkedAtMs = now,
          )
      }
    }
  }

  private fun checkDashManifest(
    client: OkHttpClient,
    url: String,
    now: Long,
  ): SourceDiagnosticResult {
    val req =
      Request.Builder()
        .url(url)
        .get()
        .header("User-Agent", USER_AGENT)
        .header("Accept", "application/dash+xml, application/xml, text/xml, */*")
        .build()

    client.newCall(req).execute().use { res ->
      val code = res.code
      val contentType = res.header("Content-Type")?.lowercase().orEmpty()
      if (code !in 200..299) {
        return SourceDiagnosticResult(
          healthState =
            if (code == 429 || code == 503) SourceHealthState.TEMPORARILY_UNAVAILABLE
            else SourceHealthState.FAILED,
          failureCategory = HealthFailureCategory.HTTP_ERROR,
          httpStatusCode = code,
          safeErrorDetails =
            if (code == 429 || code == 503) "خادم DASH متوقف مؤقتاً (HTTP $code)"
            else "فشل جلب قائمة DASH (HTTP $code)",
          checkedAtMs = now,
        )
      }

      val bodyPreview = readLimitedText(res, MAX_MANIFEST_PREVIEW_BYTES)
      val trimmed = bodyPreview.trimStart()
      return when {
        trimmed.contains("<MPD", ignoreCase = true) ->
          SourceDiagnosticResult(
            healthState = SourceHealthState.ACCESSIBLE_VERIFIED,
            failureCategory = HealthFailureCategory.NONE,
            httpStatusCode = code,
            safeErrorDetails = "تم التحقق من قائمة DASH (.mpd) بنجاح",
            checkedAtMs = now,
          )
        trimmed.startsWith("<html", ignoreCase = true) ||
          trimmed.startsWith("<!doctype", ignoreCase = true) ||
          contentType.startsWith("text/html") ->
          SourceDiagnosticResult(
            healthState = SourceHealthState.UNSUPPORTED,
            failureCategory = HealthFailureCategory.UNSUPPORTED_CONTENT,
            httpStatusCode = code,
            safeErrorDetails = "الرابط أعاد صفحة HTML بدلاً من قائمة DASH (.mpd) صالحة",
            checkedAtMs = now,
          )
        else ->
          SourceDiagnosticResult(
            healthState = SourceHealthState.UNSUPPORTED,
            failureCategory = HealthFailureCategory.UNSUPPORTED_CONTENT,
            httpStatusCode = code,
            safeErrorDetails = "الاستجابة لا تحتوي وسم <MPD> صالحاً",
            checkedAtMs = now,
          )
      }
    }
  }

  private fun checkOfficialEmbed(
    client: OkHttpClient,
    url: String,
    now: Long,
  ): SourceDiagnosticResult {
    val req =
      Request.Builder()
        .url(url)
        .get()
        .header("User-Agent", USER_AGENT)
        .build()

    client.newCall(req).execute().use { res ->
      val code = res.code
      return when {
        code in 200..299 ->
          SourceDiagnosticResult(
            healthState = SourceHealthState.EMBED_REACHABLE,
            failureCategory = HealthFailureCategory.NONE,
            httpStatusCode = code,
            safeErrorDetails =
              "صفحة التضمين متاحة (HTTP $code) — لم يتم التحقق من تشغيل الفيديو الفعلي داخل WebView",
            checkedAtMs = now,
          )
        code == 429 || code == 503 ->
          SourceDiagnosticResult(
            healthState = SourceHealthState.TEMPORARILY_UNAVAILABLE,
            failureCategory = HealthFailureCategory.UNAVAILABLE_EMBED,
            httpStatusCode = code,
            safeErrorDetails = "صفحة التضمين متوقفة مؤقتاً أو مقيّدة المعدّل (HTTP $code)",
            checkedAtMs = now,
          )
        code == 401 || code == 403 ->
          SourceDiagnosticResult(
            healthState = SourceHealthState.TEMPORARILY_UNAVAILABLE,
            failureCategory = HealthFailureCategory.UNAVAILABLE_EMBED,
            httpStatusCode = code,
            safeErrorDetails = "صفحة التضمين ترفض الفحص الآلي المباشر (HTTP $code)",
            checkedAtMs = now,
          )
        else ->
          SourceDiagnosticResult(
            healthState = SourceHealthState.FAILED,
            failureCategory = HealthFailureCategory.UNAVAILABLE_EMBED,
            httpStatusCode = code,
            safeErrorDetails = "صفحة التضمين غير متاحة (HTTP $code)",
            checkedAtMs = now,
          )
      }
    }
  }

  private fun readLimitedText(response: Response, maxBytes: Long): String {
    val source = response.body?.source() ?: return ""
    source.request(maxBytes)
    val bytesToRead = minOf(source.buffer.size, maxBytes)
    return source.buffer.clone().readByteString(bytesToRead).utf8()
  }

  companion object {
    const val DEFAULT_TIMEOUT_SECONDS = 8
    const val MIN_TIMEOUT_SECONDS = 3
    const val MAX_TIMEOUT_SECONDS = 20
    private const val MAX_MANIFEST_PREVIEW_BYTES = 32_768L
    private const val USER_AGENT = "ANIMORA-HealthCheck/1.0"

    fun sanitizeErrorText(raw: String?): String? {
      if (raw.isNullOrBlank()) return null
      return raw
        .replace(Regex("https?://\\S+"), "[url]")
        .replace(Regex("(?i)\\bBearer\\s+\\S+"), "Bearer [redacted]")
        .replace(
          Regex("(?i)(api[_-]?key|token|secret|password|authorization)\\s*[:=]\\s*\\S+"),
          "$1=[redacted]",
        )
        .trim()
        .take(200)
        .ifBlank { null }
    }
  }
}
