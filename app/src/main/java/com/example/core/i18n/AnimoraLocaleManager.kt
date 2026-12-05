package com.example.core.i18n

import android.app.Activity
import android.app.LocaleManager
import android.content.Context
import android.content.ContextWrapper
import android.content.res.Configuration
import android.os.Build
import android.os.LocaleList
import android.view.View
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.unit.LayoutDirection
import java.text.NumberFormat
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

val LocalAppLanguage = staticCompositionLocalOf { AppLanguage.AR }

/**
 * Central Android + Compose Locale Management System for ANIMORA.
 *
 * Bridges:
 * 1. Supported app languages (`en`, `fr`, `ar`) & RTL layout direction (`LayoutDirection.Rtl` for Arabic).
 * 2. Android `Configuration` / `LocaleList` & `createConfigurationContext` for XML `strings.xml` resources.
 * 3. Android 13+ `android.app.LocaleManager` per-app language synchronization.
 * 4. Synchronous cold-start preference mirror so `MainActivity.attachBaseContext` boots in the saved locale.
 * 5. Locale-aware date & number formatting (`java.util.Locale`).
 */
object AnimoraLocaleManager {
  private const val PREFS_NAME = "animora_locale_sync"
  private const val KEY_LANGUAGE_CODE = "selected_language_code"

  val supportedLanguages: List<AppLanguage> = listOf(AppLanguage.AR, AppLanguage.EN, AppLanguage.FR)

  fun toLocaleTag(language: AppLanguage): String = language.code

  fun toLocale(language: AppLanguage): Locale = Locale.forLanguageTag(language.code)

  fun layoutDirectionFor(language: AppLanguage): LayoutDirection =
    if (language.isRtl) LayoutDirection.Rtl else LayoutDirection.Ltr

  fun androidLayoutDirectionFor(language: AppLanguage): Int =
    if (language.isRtl) View.LAYOUT_DIRECTION_RTL else View.LAYOUT_DIRECTION_LTR

  fun applyLocaleToConfiguration(baseConfig: Configuration, language: AppLanguage): Configuration {
    val locale = toLocale(language)
    return Configuration(baseConfig).apply {
      setLocales(LocaleList(locale))
      setLayoutDirection(locale)
    }
  }

  fun applyLocaleToContext(base: Context, language: AppLanguage): Context {
    val locale = toLocale(language)
    Locale.setDefault(locale)
    val config = applyLocaleToConfiguration(base.resources.configuration, language)
    return base.createConfigurationContext(config)
  }

  fun persistSyncLanguageMirror(context: Context, language: AppLanguage) {
    runCatching {
      context
        .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        .edit()
        .putString(KEY_LANGUAGE_CODE, language.code)
        .apply()
    }
  }

  fun readSyncLanguageMirror(context: Context): AppLanguage? =
    runCatching {
      val code =
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
          .getString(KEY_LANGUAGE_CODE, null)
      code?.takeIf { it.isNotBlank() }?.let(AppLanguage::fromCode)
    }.getOrNull()

  fun resolvePlatformOrSystemLanguage(context: Context): AppLanguage {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
      val platformLocales =
        runCatching {
          context.getSystemService(LocaleManager::class.java)?.applicationLocales
        }.getOrNull()
      if (platformLocales != null && !platformLocales.isEmpty) {
        val tag = platformLocales[0]?.toLanguageTag()
        if (!tag.isNullOrBlank()) {
          return AppLanguage.fromCode(tag)
        }
      }
    }
    readSyncLanguageMirror(context)?.let { return it }
    val sysTag = context.resources.configuration.locales.takeIf { !it.isEmpty }?.get(0)?.language
    return when {
      sysTag.equals("en", ignoreCase = true) -> AppLanguage.EN
      sysTag.equals("fr", ignoreCase = true) -> AppLanguage.FR
      sysTag.equals("ar", ignoreCase = true) -> AppLanguage.AR
      else -> AppLanguage.AR
    }
  }

  fun syncPlatformLocale(context: Context, language: AppLanguage) {
    val locale = toLocale(language)
    Locale.setDefault(locale)
    persistSyncLanguageMirror(context, language)

    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
      runCatching {
        val localeManager = context.getSystemService(LocaleManager::class.java)
        val currentTag = localeManager?.applicationLocales?.takeIf { !it.isEmpty }?.get(0)?.language
        if (!language.code.equals(currentTag, ignoreCase = true)) {
          localeManager?.applicationLocales = LocaleList.forLanguageTags(language.code)
        }
      }
    }

    context.findActivity()?.window?.decorView?.layoutDirection = androidLayoutDirectionFor(language)
  }

  fun formatDate(
    timestampMs: Long,
    pattern: String,
    language: AppLanguage,
    timeZone: TimeZone = TimeZone.getDefault(),
  ): String {
    val formatter = SimpleDateFormat(pattern, toLocale(language))
    formatter.timeZone = timeZone
    return formatter.format(Date(timestampMs))
  }

  fun formatDecimal(
    value: Number,
    fractionDigits: Int = 2,
    language: AppLanguage,
  ): String {
    val nf = NumberFormat.getNumberInstance(toLocale(language))
    nf.minimumFractionDigits = fractionDigits
    nf.maximumFractionDigits = fractionDigits
    return nf.format(value)
  }
}

tailrec fun Context.findActivity(): Activity? =
  when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
  }

@Composable
fun rememberLocalizedConfiguration(language: AppLanguage): Configuration {
  val baseConfig = LocalConfiguration.current
  return remember(baseConfig, language) {
    AnimoraLocaleManager.applyLocaleToConfiguration(baseConfig, language)
  }
}
