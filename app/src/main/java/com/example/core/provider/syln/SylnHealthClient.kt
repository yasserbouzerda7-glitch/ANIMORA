package com.example.core.provider.syln

import com.example.core.security.UrlSafetyValidator
import java.io.IOException
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import java.util.concurrent.atomic.AtomicReference
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request

/**
 * Isolated network adapter for Syln.dev.
 *
 * Notice: No API search/episode/stream paths are hardcoded here because Syln.dev's
 * official endpoint schema and permitted usage could not be verified publicly
 * (origin returns Cloudflare HTTP 523 / unreachable). Only non-destructive HTTPS
 * reachability diagnostics are executed when explicitly invoked by an Admin.
 */
class SylnHealthClient(
  private val okHttpClient: OkHttpClient,
  private val configuredBaseUrl: String? = null,
  private val apiKeyProvider: () -> String? = { null },
  private val minProbeIntervalMs: Long = 3_000L,
  private val nowProvider: () -> Long = { System.currentTimeMillis() },
) {
  private val probeMutex = Mutex()
  private val inFlightProbe = AtomicReference<CompletableDeferred<SylnConnectionTestResult>?>(null)
  @Volatile private var lastProbeResult: SylnConnectionTestResult? = null
  @Volatile private var lastRateLimitUntilMs: Long = 0L

  val sanitizedOriginUrl: String
    get() {
      val raw = configuredBaseUrl?.trim().takeUnless { it.isNullOrBlank() } ?: DEFAULT_ORIGIN
      return if (UrlSafetyValidator.isSafeHttpsUrl(raw)) raw.trimEnd('/') else DEFAULT_ORIGIN
    }

  fun hasConfiguredBaseUrl(): Boolean =
    !configuredBaseUrl.isNullOrBlank() && UrlSafetyValidator.isSafeHttpsUrl(configuredBaseUrl)

  fun hasConfiguredApiKey(): Boolean = !apiKeyProvider()?.trim().isNullOrBlank()

  suspend fun testConnection(
    capabilities: SylnProviderCapabilities = SylnProviderCapabilities(),
  ): SylnConnectionTestResult {
    inFlightProbe.get()?.let { existing ->
      return existing.await()
    }

    val deferred = CompletableDeferred<SylnConnectionTestResult>()
    if (!inFlightProbe.compareAndSet(null, deferred)) {
      return inFlightProbe.get()?.await() ?: testConnection(capabilities)
    }

    return try {
      val result =
        probeMutex.withLock {
          val now = nowProvider()
          if (now < lastRateLimitUntilMs) {
            return@withLock SylnConnectionTestResult(
              reachable = false,
              httpStatus = 429,
              checkedAtMs = now,
              statusCodeLabel = "RATE_LIMITED",
              diagnosticMessageAr =
                "تم تأجيل الفحص احتراماً لحد المعدّل المؤقت (429). حاول بعد قليل.",
              contractVerified = capabilities.isEndpointContractVerified,
            )
          }
          lastProbeResult?.let { prev ->
            if (now - prev.checkedAtMs in 0 until minProbeIntervalMs) {
              return@withLock prev
            }
          }

          executeSafeReachabilityProbe(now, capabilities).also { lastProbeResult = it }
        }
      deferred.complete(result)
      result
    } catch (ce: CancellationException) {
      deferred.cancel(ce)
      throw ce
    } catch (t: Throwable) {
      val fallback =
        SylnConnectionTestResult(
          reachable = false,
          httpStatus = null,
          checkedAtMs = nowProvider(),
          statusCodeLabel = "ERROR",
          diagnosticMessageAr = sanitizeErrorMessage(t),
          contractVerified = false,
        )
      deferred.complete(fallback)
      fallback
    } finally {
      inFlightProbe.compareAndSet(deferred, null)
    }
  }

  private suspend fun executeSafeReachabilityProbe(
    checkedAt: Long,
    capabilities: SylnProviderCapabilities,
  ): SylnConnectionTestResult =
    withContext(Dispatchers.IO) {
      val targetOrigin = sanitizedOriginUrl
      if (!UrlSafetyValidator.isSafeHttpsUrl(targetOrigin)) {
        return@withContext SylnConnectionTestResult(
          reachable = false,
          httpStatus = null,
          checkedAtMs = checkedAt,
          statusCodeLabel = "INVALID_URL",
          diagnosticMessageAr = "عنوان الخادم غير صالح أو لا يطابق سياسة HTTPS الآمنة.",
          contractVerified = false,
        )
      }

      try {
        val req =
          Request.Builder()
            .url(targetOrigin)
            .head()
            .header("Accept", "application/json, text/plain")
            .build()

        okHttpClient.newCall(req).execute().use { res ->
          val code = res.code
          if (code == 429) {
            val retryAfterSec = res.header("Retry-After")?.toLongOrNull()?.coerceIn(1L, 120L) ?: 10L
            lastRateLimitUntilMs = checkedAt + retryAfterSec * 1000L
          }

          val diagnostic =
            when {
              code == 523 ->
                "تم الاتصال بـ Cloudflare لكن الخادم الأصلي لـ syln.dev غير متاح (HTTP 523)، كما أن توثيق API ونقاط النهاية غير موثّقة بعد."
              code == 429 ->
                "استجاب الخادم برمز حد المعدّل HTTP 429؛ يرجى الانتظار قبل إعادة المحاولة."
              code in 200..299 && !capabilities.isEndpointContractVerified ->
                "الخادم قابل للوصول (HTTP $code)، لكن نقاط النهاية الرسمية وصلاحيات التشغيل ما زالت غير موثّقة لذلك يبقى التشغيل معطّلاً بأمان."
              code in 200..299 ->
                "تم التحقق من الاتصال بنجاح (HTTP $code)."
              code == 401 || code == 403 ->
                "رفض الخادم الطلب (HTTP $code): يلزم توثيق رسمي لطريقة المصادقة أو صلاحية الوصول."
              else ->
                "استجاب الخادم برمز HTTP $code دون توفر عقد API موثّق للاستخدام الآمن."
            }

          SylnConnectionTestResult(
            reachable = code in 200..399,
            httpStatus = code,
            checkedAtMs = checkedAt,
            statusCodeLabel =
              when {
                code in 200..299 && capabilities.isEndpointContractVerified -> "READY"
                code == 523 -> "ORIGIN_UNREACHABLE_523"
                code == 429 -> "RATE_LIMITED_429"
                else -> "HTTP_$code"
              },
            diagnosticMessageAr = diagnostic,
            contractVerified = capabilities.isEndpointContractVerified,
          )
        }
      } catch (ce: CancellationException) {
        throw ce
      } catch (_: SocketTimeoutException) {
        SylnConnectionTestResult(
          reachable = false,
          httpStatus = null,
          checkedAtMs = checkedAt,
          statusCodeLabel = "TIMEOUT",
          diagnosticMessageAr = "انتهت مهلة الاتصال بـ syln.dev دون استجابة.",
          contractVerified = false,
        )
      } catch (_: UnknownHostException) {
        SylnConnectionTestResult(
          reachable = false,
          httpStatus = null,
          checkedAtMs = checkedAt,
          statusCodeLabel = "DNS_UNRESOLVED",
          diagnosticMessageAr = "تعذّر حل اسم النطاق أو لا يوجد اتصال بالإنترنت.",
          contractVerified = false,
        )
      } catch (io: IOException) {
        SylnConnectionTestResult(
          reachable = false,
          httpStatus = null,
          checkedAtMs = checkedAt,
          statusCodeLabel = "NETWORK_ERROR",
          diagnosticMessageAr = sanitizeErrorMessage(io),
          contractVerified = false,
        )
      }
    }

  private fun sanitizeErrorMessage(t: Throwable): String {
    val raw = t.javaClass.simpleName
    // Never include headers, URL query params, or API keys in diagnostics.
    return "تعذّر فحص اتصال Syln.dev ($raw). تأكد من الشبكة وتوثيق API الرسمي."
  }

  companion object {
    const val DEFAULT_ORIGIN = "https://syln.dev"
  }
}
