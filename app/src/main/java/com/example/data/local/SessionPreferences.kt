package com.example.data.local

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.core.i18n.AppLanguage
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.flow.map

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "animora_prefs")

enum class AnimoraThemeMode {
  OBSIDIAN_VIOLET,
  MIDNIGHT_BLUE,
  AMOLED_BLACK,
}

class SessionPreferences(private val context: Context) {
  private val keyCurrentUserId = stringPreferencesKey("current_user_id")
  private val keyLanguage = stringPreferencesKey("app_language")
  private val keyAutoPlayNext = booleanPreferencesKey("auto_play_next")
  private val keyDataSaver = booleanPreferencesKey("data_saver")
  private val keyThemeMode = stringPreferencesKey("theme_mode")
  private val keySubtitlePref = stringPreferencesKey("preferred_subtitle_lang")
  private val keyDefaultSpeed = floatPreferencesKey("default_playback_speed")
  private val keyNotificationsEnabled = booleanPreferencesKey("notifications_enabled")
  private val keyPublicProfileEnabled = booleanPreferencesKey("public_profile_enabled")
  private val keyOAuthPkceVerifier = stringPreferencesKey("oauth_pkce_verifier")
  private val keySupabaseRefreshToken = stringPreferencesKey("supabase_refresh_token")
  private val keySupabaseExpiresAt = longPreferencesKey("supabase_token_expires_at")

  val currentUserId: Flow<String?> =
    context.dataStore.data.map { prefs -> prefs[keyCurrentUserId]?.takeIf { it.isNotBlank() } }

  val appLanguage: Flow<AppLanguage> =
    context.dataStore.data.map { prefs -> AppLanguage.fromCode(prefs[keyLanguage]) }

  val autoPlayNext: Flow<Boolean> =
    context.dataStore.data.map { prefs -> prefs[keyAutoPlayNext] ?: true }

  val dataSaver: Flow<Boolean> =
    context.dataStore.data.map { prefs -> prefs[keyDataSaver] ?: false }

  val themeMode: Flow<AnimoraThemeMode> =
    context.dataStore.data.map { prefs ->
      AnimoraThemeMode.entries.firstOrNull { it.name == prefs[keyThemeMode] }
        ?: AnimoraThemeMode.OBSIDIAN_VIOLET
    }

  val preferredSubtitleLang: Flow<String> =
    context.dataStore.data.map { prefs -> prefs[keySubtitlePref] ?: "AR" }

  val defaultPlaybackSpeed: Flow<Float> =
    context.dataStore.data.map { prefs -> prefs[keyDefaultSpeed] ?: 1.0f }

  val notificationsEnabled: Flow<Boolean> =
    context.dataStore.data.map { prefs -> prefs[keyNotificationsEnabled] ?: true }

  val publicProfileEnabled: Flow<Boolean> =
    context.dataStore.data.map { prefs -> prefs[keyPublicProfileEnabled] ?: true }

  suspend fun setCurrentUserId(userId: String?) {
    context.dataStore.edit { prefs ->
      if (userId.isNullOrBlank()) prefs.remove(keyCurrentUserId)
      else prefs[keyCurrentUserId] = userId
    }
  }

  suspend fun saveSupabaseTokens(refreshToken: String?, expiresAtEpochSec: Long?) {
    context.dataStore.edit { prefs ->
      if (!refreshToken.isNullOrBlank()) {
        prefs[keySupabaseRefreshToken] = refreshToken
      }
      if (expiresAtEpochSec != null && expiresAtEpochSec > 0L) {
        prefs[keySupabaseExpiresAt] = expiresAtEpochSec
      }
    }
  }

  suspend fun getSupabaseRefreshToken(): String? =
    context.dataStore.data.map { it[keySupabaseRefreshToken] }.firstOrNull()?.takeIf { it.isNotBlank() }

  suspend fun getSupabaseTokenExpiresAt(): Long =
    context.dataStore.data.map { it[keySupabaseExpiresAt] ?: 0L }.firstOrNull() ?: 0L

  suspend fun clearAuthSession() {
    context.dataStore.edit { prefs ->
      prefs.remove(keyCurrentUserId)
      prefs.remove(keySupabaseRefreshToken)
      prefs.remove(keySupabaseExpiresAt)
      prefs.remove(keyOAuthPkceVerifier)
    }
  }

  suspend fun setAppLanguage(language: AppLanguage) {
    context.dataStore.edit { prefs -> prefs[keyLanguage] = language.code }
  }

  suspend fun setAutoPlayNext(enabled: Boolean) {
    context.dataStore.edit { prefs -> prefs[keyAutoPlayNext] = enabled }
  }

  suspend fun setDataSaver(enabled: Boolean) {
    context.dataStore.edit { prefs -> prefs[keyDataSaver] = enabled }
  }

  suspend fun setThemeMode(mode: AnimoraThemeMode) {
    context.dataStore.edit { prefs -> prefs[keyThemeMode] = mode.name }
  }

  suspend fun setPreferredSubtitleLang(lang: String) {
    context.dataStore.edit { prefs -> prefs[keySubtitlePref] = lang }
  }

  suspend fun setDefaultPlaybackSpeed(speed: Float) {
    context.dataStore.edit { prefs -> prefs[keyDefaultSpeed] = speed.coerceIn(0.5f, 2.0f) }
  }

  suspend fun setNotificationsEnabled(enabled: Boolean) {
    context.dataStore.edit { prefs -> prefs[keyNotificationsEnabled] = enabled }
  }

  suspend fun setPublicProfileEnabled(enabled: Boolean) {
    context.dataStore.edit { prefs -> prefs[keyPublicProfileEnabled] = enabled }
  }

  suspend fun saveOAuthPkceVerifier(verifier: String?) {
    context.dataStore.edit { prefs ->
      if (verifier.isNullOrBlank()) prefs.remove(keyOAuthPkceVerifier)
      else prefs[keyOAuthPkceVerifier] = verifier
    }
  }

  suspend fun consumeOAuthPkceVerifier(): String? {
    val current = context.dataStore.data.map { it[keyOAuthPkceVerifier] }.firstOrNull()
    context.dataStore.edit { it.remove(keyOAuthPkceVerifier) }
    return current?.takeIf { it.isNotBlank() }
  }
}
