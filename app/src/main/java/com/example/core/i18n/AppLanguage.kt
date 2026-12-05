package com.example.core.i18n

enum class AppLanguage(val code: String, val displayName: String, val isRtl: Boolean) {
  AR("ar", "العربية", true),
  EN("en", "English", false),
  FR("fr", "Français", false);

  companion object {
    fun fromCode(code: String?): AppLanguage {
      val base = code?.trim()?.substringBefore('-')?.substringBefore('_')
      return entries.firstOrNull { it.code.equals(base, ignoreCase = true) } ?: AR
    }
  }
}
