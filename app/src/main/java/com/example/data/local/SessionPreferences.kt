package com.example.data.local

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.core.i18n.AppLanguage
import com.example.core.provider.addons.AddonConfigStore
import com.example.core.provider.addons.AddonHealthStatus
import com.example.core.provider.addons.AddonSlotConfig
import com.example.core.provider.addons.AddonUrlHelper
import com.example.core.provider.addons.PreconnectedAddonDefaults
import com.example.core.provider.animedoc.AnimeDocConfigStore
import com.example.core.provider.animedoc.AnimeDocLocalPrefs
import com.example.core.provider.animedoc.AnimeDocRequestStatus
import com.example.core.provider.animedoc.DEFAULT_ANIMEDOC_MEDIA_CACHE_MIN
import com.example.core.provider.animedoc.MAX_ANIMEDOC_MEDIA_CACHE_MIN
import com.example.core.provider.animedoc.MIN_ANIMEDOC_MEDIA_CACHE_MIN
import com.example.core.provider.anivexa.AnivexaConfigStore
import com.example.core.provider.anivexa.AnivexaHealthState
import com.example.core.provider.anivexa.AnivexaLocalPrefs
import com.example.core.provider.syln.SylnConfigStore
import com.example.core.provider.syln.SylnLocalPrefs
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.flow.map

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "animora_prefs")

enum class AnimoraThemeMode {
  SUNSET_FLAMES,
  SYSTEM,
  LIGHT,
  OBSIDIAN_VIOLET,
  MIDNIGHT_BLUE,
  AMOLED_BLACK,
}

enum class SubtitleStylePreset {
  DARK_BOX,
  YELLOW_CLASSIC,
  CLEAN_OUTLINE,
}

data class UserProfileMedia(
  val avatarUrl: String? = null,
  val coverUrl: String? = null,
  val isExplicitAvatarOverride: Boolean = false,
)

data class FavoriteCharacterRecord(
  val id: Long,
  val name: String,
  val nativeName: String? = null,
  val role: String = "MAIN",
  val imageUrl: String? = null,
  val animeId: Long? = null,
  val animeTitle: String? = null,
  val baseHearts: Int = 1000,
  val favoritedAtMs: Long = System.currentTimeMillis(),
)

class SessionPreferences(private val context: Context) : SylnConfigStore, AnivexaConfigStore, AnimeDocConfigStore, AddonConfigStore {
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
  private val keyPreferredQuality = stringPreferencesKey("preferred_quality")
  private val keySkipIntroEnabled = booleanPreferencesKey("skip_intro_enabled")
  private val keySkipOutroEnabled = booleanPreferencesKey("skip_outro_enabled")
  private val keySubtitleScale = floatPreferencesKey("subtitle_scale")
  private val keySubtitleStyle = stringPreferencesKey("subtitle_style")
  private val keyWifiOnlyDownloads = booleanPreferencesKey("wifi_only_downloads")
  private val keyOrientationMode = stringPreferencesKey("settings_orientation_mode")
  private val keyHapticFeedbackEnabled = booleanPreferencesKey("settings_haptic_feedback")
  private val keyShowContinueWatchingHome = booleanPreferencesKey("settings_show_continue_watching_home")
  private val keyUseThumbnailsInHistory = booleanPreferencesKey("settings_use_thumbnails_history")
  private val keyNotificationsAllReleases = booleanPreferencesKey("settings_notifications_all_releases")
  private val keyMatureContentAllowed = booleanPreferencesKey("settings_mature_content_allowed")
  private val keyAlwaysWarnMature18 = booleanPreferencesKey("settings_always_warn_mature_18")
  private val keyHiddenTitles = stringSetPreferencesKey("settings_hidden_titles")
  private val keyHiddenGenres = stringSetPreferencesKey("settings_hidden_genres")
  private val keyPreferredVideoPlayer = stringPreferencesKey("settings_preferred_video_player")
  private val keyPreferredExternalPlayer = stringPreferencesKey("settings_preferred_external_player")
  private val keyInternalPlayerHwPerf = stringPreferencesKey("settings_internal_player_hw_perf")
  private val keyMaxConcurrentDownloads = intPreferencesKey("settings_max_concurrent_downloads")
  private val keyBlockedUsers = stringSetPreferencesKey("settings_blocked_users")
  private val keyUserProfileMediaJson = stringPreferencesKey("user_profile_media_json")
  private val keyFavoriteCharactersJson = stringPreferencesKey("favorite_characters_json")
  private val keyQuickSupportNextAllowedAtMs = longPreferencesKey("quick_support_next_allowed_at_ms")
  private val keySylnEnabled = booleanPreferencesKey("syln_enabled")
  private val keySylnStrictAniListMatch = booleanPreferencesKey("syln_strict_anilist_match")
  private val keySylnLastCheckAtMs = longPreferencesKey("syln_last_check_at_ms")
  private val keySylnLastCheckStatus = stringPreferencesKey("syln_last_check_status")
  private val keySylnLastCheckMessage = stringPreferencesKey("syln_last_check_message")
  private val keyAnivexaEnabled = booleanPreferencesKey("anivexa_enabled")
  private val keyAnivexaBaseUrl = stringPreferencesKey("anivexa_base_url")
  private val keyAnivexaAllowLocalDev = booleanPreferencesKey("anivexa_allow_local_dev")
  private val keyAnivexaSelectedProviders = stringSetPreferencesKey("anivexa_selected_providers")
  private val keyAnivexaStrictAniList = booleanPreferencesKey("anivexa_strict_anilist")
  private val keyAnivexaTimeoutSeconds = longPreferencesKey("anivexa_timeout_seconds")
  private val keyAnivexaLastCheckAtMs = longPreferencesKey("anivexa_last_check_at_ms")
  private val keyAnivexaLastCheckState = stringPreferencesKey("anivexa_last_check_state")
  private val keyAnivexaLastCheckMessage = stringPreferencesKey("anivexa_last_check_message")
  private val keyAnivexaLastCheckDurationMs = longPreferencesKey("anivexa_last_check_duration_ms")
  private val keyAnimeDocEnabled = booleanPreferencesKey("animedoc_enabled")
  private val keyAnimeDocBackendUrl = stringPreferencesKey("animedoc_backend_url")
  private val keyAnimeDocAllowLocalDev = booleanPreferencesKey("animedoc_allow_local_dev")
  private val keyAnimeDocMediaCacheMin = longPreferencesKey("animedoc_media_cache_min")
  private val keyAnimeDocQuotaDay = stringPreferencesKey("animedoc_quota_day_utc")
  private val keyAnimeDocQuotaUsed = intPreferencesKey("animedoc_quota_used")
  private val keyAnimeDocQuotaExhaustedUntil = longPreferencesKey("animedoc_quota_exhausted_until_ms")
  private val keyAnimeDocLastCheckAtMs = longPreferencesKey("animedoc_last_check_at_ms")
  private val keyAnimeDocLastCheckStatus = stringPreferencesKey("animedoc_last_check_status")
  private val keyAnimeDocLastCheckMsg = stringPreferencesKey("animedoc_last_check_msg")
  private val keyAnimeDocLastCheckHttp = intPreferencesKey("animedoc_last_check_http")
  private val keyAnimeDocLastCheckLatency = longPreferencesKey("animedoc_last_check_latency")
  private val keyAddonsConfigJson = stringPreferencesKey("managed_addons_config_json")
  private val keyAdsEnabled = booleanPreferencesKey("ads_monetization_enabled")
  private val keyAdMobInterstitialUnitId = stringPreferencesKey("admob_interstitial_unit_id")
  private val keyAdImpressionsCount = intPreferencesKey("ad_impressions_count")
  private val keyAdSkipsCount = intPreferencesKey("ad_skips_count")

  override val sylnConfig: Flow<SylnLocalPrefs> =
    context.dataStore.data.map { prefs ->
      SylnLocalPrefs(
        enabled = prefs[keySylnEnabled] ?: false,
        strictAniListMatchOnly = prefs[keySylnStrictAniListMatch] ?: true,
        lastCheckAtMs = prefs[keySylnLastCheckAtMs] ?: 0L,
        lastCheckStatus = prefs[keySylnLastCheckStatus] ?: "UNVERIFIED",
        lastCheckMessage = prefs[keySylnLastCheckMessage] ?: "لم يتم إجراء فحص اتصال بعد",
      )
    }

  override val anivexaConfig: Flow<AnivexaLocalPrefs> =
    context.dataStore.data.map { prefs ->
      AnivexaLocalPrefs(
        enabled = prefs[keyAnivexaEnabled] ?: true,
        baseUrl =
          prefs[keyAnivexaBaseUrl]?.takeIf { it.isNotBlank() }
            ?: com.example.core.provider.anivexa.DEFAULT_ANIVEXA_BASE_URL,
        allowLocalDevOrigin = prefs[keyAnivexaAllowLocalDev] ?: false,
        selectedProviders = prefs[keyAnivexaSelectedProviders] ?: emptySet(),
        strictAniListMapping = prefs[keyAnivexaStrictAniList] ?: true,
        timeoutSeconds =
          (prefs[keyAnivexaTimeoutSeconds]
            ?: com.example.core.provider.anivexa.DEFAULT_ANIVEXA_TIMEOUT_SECONDS)
            .coerceIn(
              com.example.core.provider.anivexa.MIN_ANIVEXA_TIMEOUT_SECONDS,
              com.example.core.provider.anivexa.MAX_ANIVEXA_TIMEOUT_SECONDS,
            ),
        lastCheckAtMs = prefs[keyAnivexaLastCheckAtMs] ?: 0L,
        lastCheckState = prefs[keyAnivexaLastCheckState] ?: AnivexaHealthState.NOT_TESTED.name,
        lastCheckMessage = prefs[keyAnivexaLastCheckMessage] ?: "لم يتم فحص خادم Anivexa بعد",
        lastCheckDurationMs = prefs[keyAnivexaLastCheckDurationMs] ?: 0L,
      )
    }

  override val animeDocConfig: Flow<AnimeDocLocalPrefs> =
    context.dataStore.data.map { prefs ->
      AnimeDocLocalPrefs(
        enabled = prefs[keyAnimeDocEnabled] ?: true,
        backendUrl = prefs[keyAnimeDocBackendUrl].orEmpty(),
        allowLocalDevOrigin = prefs[keyAnimeDocAllowLocalDev] ?: false,
        mediaSourcesCacheTtlMinutes =
          (prefs[keyAnimeDocMediaCacheMin] ?: DEFAULT_ANIMEDOC_MEDIA_CACHE_MIN)
            .coerceIn(MIN_ANIMEDOC_MEDIA_CACHE_MIN, MAX_ANIMEDOC_MEDIA_CACHE_MIN),
        requestsUsedToday = prefs[keyAnimeDocQuotaUsed] ?: 0,
        quotaWindowDayUtc = prefs[keyAnimeDocQuotaDay].orEmpty(),
        quotaExhaustedUntilMs = prefs[keyAnimeDocQuotaExhaustedUntil] ?: 0L,
        lastCheckAtMs = prefs[keyAnimeDocLastCheckAtMs] ?: 0L,
        lastCheckStatus = prefs[keyAnimeDocLastCheckStatus] ?: AnimeDocRequestStatus.NOT_TESTED.name,
        lastCheckMessage = prefs[keyAnimeDocLastCheckMsg] ?: "لم يتم فحص اتصال AnimeDoc بعد",
        lastCheckHttpStatus = prefs[keyAnimeDocLastCheckHttp]?.takeIf { it > 0 },
        lastCheckLatencyMs = prefs[keyAnimeDocLastCheckLatency] ?: 0L,
      )
    }

  override val addonConfigs: Flow<Map<String, AddonSlotConfig>> =
    context.dataStore.data.map { prefs ->
      parseAddonConfigsJson(prefs[keyAddonsConfigJson])
    }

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
        ?: AnimoraThemeMode.SUNSET_FLAMES
    }

  val preferredSubtitleLang: Flow<String> =
    context.dataStore.data.map { prefs -> prefs[keySubtitlePref] ?: "AR" }

  val defaultPlaybackSpeed: Flow<Float> =
    context.dataStore.data.map { prefs -> prefs[keyDefaultSpeed] ?: 1.0f }

  val notificationsEnabled: Flow<Boolean> =
    context.dataStore.data.map { prefs -> prefs[keyNotificationsEnabled] ?: true }

  val publicProfileEnabled: Flow<Boolean> =
    context.dataStore.data.map { prefs -> prefs[keyPublicProfileEnabled] ?: true }

  val preferredQuality: Flow<String> =
    context.dataStore.data.map { prefs -> prefs[keyPreferredQuality] ?: "AUTO" }

  val skipIntroEnabled: Flow<Boolean> =
    context.dataStore.data.map { prefs -> prefs[keySkipIntroEnabled] ?: true }

  val skipOutroEnabled: Flow<Boolean> =
    context.dataStore.data.map { prefs -> prefs[keySkipOutroEnabled] ?: false }

  val subtitleScale: Flow<Float> =
    context.dataStore.data.map { prefs -> (prefs[keySubtitleScale] ?: 1.0f).coerceIn(0.75f, 1.75f) }

  val subtitleStyle: Flow<SubtitleStylePreset> =
    context.dataStore.data.map { prefs ->
      SubtitleStylePreset.entries.firstOrNull { it.name == prefs[keySubtitleStyle] }
        ?: SubtitleStylePreset.DARK_BOX
    }

  val wifiOnlyDownloads: Flow<Boolean> =
    context.dataStore.data.map { prefs -> prefs[keyWifiOnlyDownloads] ?: true }

  val orientationMode: Flow<String> =
    context.dataStore.data.map { prefs -> prefs[keyOrientationMode] ?: "AUTO" }

  val hapticFeedbackEnabled: Flow<Boolean> =
    context.dataStore.data.map { prefs -> prefs[keyHapticFeedbackEnabled] ?: true }

  val showContinueWatchingHome: Flow<Boolean> =
    context.dataStore.data.map { prefs -> prefs[keyShowContinueWatchingHome] ?: true }

  val useThumbnailsInHistory: Flow<Boolean> =
    context.dataStore.data.map { prefs -> prefs[keyUseThumbnailsInHistory] ?: true }

  val notificationsAllReleases: Flow<Boolean> =
    context.dataStore.data.map { prefs -> prefs[keyNotificationsAllReleases] ?: true }

  val matureContentAllowed: Flow<Boolean> =
    context.dataStore.data.map { prefs -> prefs[keyMatureContentAllowed] ?: true }

  val alwaysWarnMature18: Flow<Boolean> =
    context.dataStore.data.map { prefs -> prefs[keyAlwaysWarnMature18] ?: true }

  val hiddenTitles: Flow<Set<String>> =
    context.dataStore.data.map { prefs -> prefs[keyHiddenTitles] ?: emptySet() }

  val hiddenGenres: Flow<Set<String>> =
    context.dataStore.data.map { prefs -> prefs[keyHiddenGenres] ?: emptySet() }

  val preferredVideoPlayer: Flow<String> =
    context.dataStore.data.map { prefs -> prefs[keyPreferredVideoPlayer] ?: "INTERNAL_ONLY" }

  val preferredExternalPlayer: Flow<String> =
    context.dataStore.data.map { prefs -> prefs[keyPreferredExternalPlayer].orEmpty() }

  val internalPlayerHwPerf: Flow<String> =
    context.dataStore.data.map { prefs -> prefs[keyInternalPlayerHwPerf] ?: "MEDIUM" }

  val maxConcurrentDownloads: Flow<Int> =
    context.dataStore.data.map { prefs -> (prefs[keyMaxConcurrentDownloads] ?: 5).coerceIn(1, 5) }

  val blockedUsers: Flow<Set<String>> =
    context.dataStore.data.map { prefs -> prefs[keyBlockedUsers] ?: emptySet() }

  val userProfileMediaMap: Flow<Map<String, UserProfileMedia>> =
    context.dataStore.data.map { prefs -> parseUserProfileMediaJson(prefs[keyUserProfileMediaJson]) }

  fun observeUserMedia(userId: String?): Flow<UserProfileMedia> {
    val key = userId?.takeIf { it.isNotBlank() } ?: "GUEST"
    return userProfileMediaMap.map { map -> map[key] ?: UserProfileMedia() }
  }

  val favoriteCharactersMap: Flow<Map<String, List<FavoriteCharacterRecord>>> =
    context.dataStore.data.map { prefs ->
      parseFavoriteCharactersJson(prefs[keyFavoriteCharactersJson])
    }

  fun observeFavoriteCharacters(userId: String?): Flow<List<FavoriteCharacterRecord>> {
    val key = userId?.takeIf { it.isNotBlank() } ?: "GUEST"
    return favoriteCharactersMap.map { map -> map[key].orEmpty() }
  }

  val quickSupportNextAllowedAtMs: Flow<Long> =
    context.dataStore.data.map { prefs -> prefs[keyQuickSupportNextAllowedAtMs] ?: 0L }

  val adsEnabled: Flow<Boolean> =
    context.dataStore.data.map { prefs -> prefs[keyAdsEnabled] ?: true }

  val adMobInterstitialUnitId: Flow<String> =
    context.dataStore.data.map { prefs ->
      prefs[keyAdMobInterstitialUnitId]?.takeIf { it.isNotBlank() }
        ?: com.example.BuildConfig.ADMOB_INTERSTITIAL_UNIT_ID.takeIf { it.isNotBlank() }
        ?: DEFAULT_ADMOB_INTERSTITIAL_UNIT_ID
    }

  val adImpressionsCount: Flow<Int> =
    context.dataStore.data.map { prefs -> prefs[keyAdImpressionsCount] ?: 0 }

  val adSkipsCount: Flow<Int> =
    context.dataStore.data.map { prefs -> prefs[keyAdSkipsCount] ?: 0 }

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
    com.example.core.i18n.AnimoraLocaleManager.persistSyncLanguageMirror(context, language)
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

  suspend fun clearThemeModeOverride() {
    context.dataStore.edit { prefs -> prefs.remove(keyThemeMode) }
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

  suspend fun setPreferredQuality(quality: String) {
    context.dataStore.edit { prefs -> prefs[keyPreferredQuality] = quality }
  }

  suspend fun setSkipIntroEnabled(enabled: Boolean) {
    context.dataStore.edit { prefs -> prefs[keySkipIntroEnabled] = enabled }
  }

  suspend fun setSkipOutroEnabled(enabled: Boolean) {
    context.dataStore.edit { prefs -> prefs[keySkipOutroEnabled] = enabled }
  }

  suspend fun setSubtitleScale(scale: Float) {
    context.dataStore.edit { prefs -> prefs[keySubtitleScale] = scale.coerceIn(0.75f, 1.75f) }
  }

  suspend fun setSubtitleStyle(style: SubtitleStylePreset) {
    context.dataStore.edit { prefs -> prefs[keySubtitleStyle] = style.name }
  }

  suspend fun setWifiOnlyDownloads(enabled: Boolean) {
    context.dataStore.edit { prefs -> prefs[keyWifiOnlyDownloads] = enabled }
  }

  suspend fun setOrientationMode(mode: String) {
    context.dataStore.edit { prefs -> prefs[keyOrientationMode] = mode }
  }

  suspend fun setHapticFeedbackEnabled(enabled: Boolean) {
    context.dataStore.edit { prefs -> prefs[keyHapticFeedbackEnabled] = enabled }
  }

  suspend fun setShowContinueWatchingHome(enabled: Boolean) {
    context.dataStore.edit { prefs -> prefs[keyShowContinueWatchingHome] = enabled }
  }

  suspend fun setUseThumbnailsInHistory(enabled: Boolean) {
    context.dataStore.edit { prefs -> prefs[keyUseThumbnailsInHistory] = enabled }
  }

  suspend fun setNotificationsAllReleases(enabled: Boolean) {
    context.dataStore.edit { prefs -> prefs[keyNotificationsAllReleases] = enabled }
  }

  suspend fun setMatureContentAllowed(allowed: Boolean) {
    context.dataStore.edit { prefs -> prefs[keyMatureContentAllowed] = allowed }
  }

  suspend fun setAlwaysWarnMature18(enabled: Boolean) {
    context.dataStore.edit { prefs -> prefs[keyAlwaysWarnMature18] = enabled }
  }

  suspend fun setHiddenTitles(titles: Set<String>) {
    context.dataStore.edit { prefs -> prefs[keyHiddenTitles] = titles }
  }

  suspend fun setHiddenGenres(genres: Set<String>) {
    context.dataStore.edit { prefs -> prefs[keyHiddenGenres] = genres }
  }

  suspend fun setPreferredVideoPlayer(player: String) {
    context.dataStore.edit { prefs -> prefs[keyPreferredVideoPlayer] = player }
  }

  suspend fun setPreferredExternalPlayer(player: String) {
    context.dataStore.edit { prefs -> prefs[keyPreferredExternalPlayer] = player }
  }

  suspend fun setInternalPlayerHwPerf(perf: String) {
    context.dataStore.edit { prefs -> prefs[keyInternalPlayerHwPerf] = perf }
  }

  suspend fun setMaxConcurrentDownloads(count: Int) {
    context.dataStore.edit { prefs -> prefs[keyMaxConcurrentDownloads] = count.coerceIn(1, 5) }
  }

  suspend fun setBlockedUsers(users: Set<String>) {
    context.dataStore.edit { prefs -> prefs[keyBlockedUsers] = users }
  }

  suspend fun getSavedUserMedia(userId: String?): UserProfileMedia {
    val key = userId?.takeIf { it.isNotBlank() } ?: "GUEST"
    val map = context.dataStore.data.map { parseUserProfileMediaJson(it[keyUserProfileMediaJson]) }.firstOrNull().orEmpty()
    return map[key] ?: UserProfileMedia()
  }

  suspend fun saveUserAvatarOverride(userId: String?, avatarUrl: String?, explicitOverride: Boolean = true) {
    val key = userId?.takeIf { it.isNotBlank() } ?: "GUEST"
    context.dataStore.edit { prefs ->
      val map = parseUserProfileMediaJson(prefs[keyUserProfileMediaJson]).toMutableMap()
      val existing = map[key] ?: UserProfileMedia()
      map[key] = existing.copy(avatarUrl = avatarUrl, isExplicitAvatarOverride = explicitOverride)
      prefs[keyUserProfileMediaJson] = serializeUserProfileMediaJson(map)
    }
  }

  suspend fun saveUserCoverOverride(userId: String?, coverUrl: String?) {
    val key = userId?.takeIf { it.isNotBlank() } ?: "GUEST"
    context.dataStore.edit { prefs ->
      val map = parseUserProfileMediaJson(prefs[keyUserProfileMediaJson]).toMutableMap()
      val existing = map[key] ?: UserProfileMedia()
      map[key] = existing.copy(coverUrl = coverUrl)
      prefs[keyUserProfileMediaJson] = serializeUserProfileMediaJson(map)
    }
  }

  suspend fun toggleFavoriteCharacter(userId: String?, character: FavoriteCharacterRecord): Boolean {
    val key = userId?.takeIf { it.isNotBlank() } ?: "GUEST"
    var isNowFavorite = false
    context.dataStore.edit { prefs ->
      val map = parseFavoriteCharactersJson(prefs[keyFavoriteCharactersJson]).toMutableMap()
      val currentList = map[key].orEmpty().toMutableList()
      val existingIdx = currentList.indexOfFirst { it.id == character.id }
      if (existingIdx >= 0) {
        currentList.removeAt(existingIdx)
        isNowFavorite = false
      } else {
        currentList.add(0, character.copy(favoritedAtMs = System.currentTimeMillis()))
        isNowFavorite = true
      }
      map[key] = currentList
      prefs[keyFavoriteCharactersJson] = serializeFavoriteCharactersJson(map)
    }
    return isNowFavorite
  }

  suspend fun recordQuickSupportWatched(nowMs: Long = System.currentTimeMillis()) {
    context.dataStore.edit { prefs ->
      prefs[keyQuickSupportNextAllowedAtMs] = nowMs + QUICK_SUPPORT_COOLDOWN_MS
      prefs[keyAdImpressionsCount] = (prefs[keyAdImpressionsCount] ?: 0) + 1
    }
  }

  suspend fun snoozeQuickSupportBreak(nowMs: Long = System.currentTimeMillis()) {
    context.dataStore.edit { prefs ->
      prefs[keyQuickSupportNextAllowedAtMs] = nowMs + QUICK_SUPPORT_SNOOZE_MS
    }
  }

  suspend fun setAdsEnabled(enabled: Boolean) {
    context.dataStore.edit { prefs -> prefs[keyAdsEnabled] = enabled }
  }

  suspend fun setAdMobInterstitialUnitId(unitId: String) {
    val clean = unitId.trim()
    context.dataStore.edit { prefs ->
      if (clean.isBlank()) prefs.remove(keyAdMobInterstitialUnitId)
      else prefs[keyAdMobInterstitialUnitId] = clean
    }
  }

  suspend fun recordAdImpressionCompleted() {
    context.dataStore.edit { prefs ->
      prefs[keyAdImpressionsCount] = (prefs[keyAdImpressionsCount] ?: 0) + 1
    }
  }

  suspend fun recordAdSkipped() {
    context.dataStore.edit { prefs ->
      prefs[keyAdSkipsCount] = (prefs[keyAdSkipsCount] ?: 0) + 1
    }
  }

  companion object {
    const val DEFAULT_ADMOB_INTERSTITIAL_UNIT_ID = "ca-app-pub-6987299336863668/5117212144"
    const val QUICK_SUPPORT_COOLDOWN_MS = 60 * 60_000L
    const val QUICK_SUPPORT_SNOOZE_MS = 5 * 60_000L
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

  override suspend fun setSylnEnabled(enabled: Boolean) {
    context.dataStore.edit { prefs -> prefs[keySylnEnabled] = enabled }
  }

  override suspend fun setSylnStrictAniListMatch(strict: Boolean) {
    context.dataStore.edit { prefs -> prefs[keySylnStrictAniListMatch] = strict }
  }

  override suspend fun recordSylnCheckResult(
    checkedAtMs: Long,
    statusCodeLabel: String,
    diagnosticMessageAr: String,
  ) {
    context.dataStore.edit { prefs ->
      prefs[keySylnLastCheckAtMs] = checkedAtMs
      prefs[keySylnLastCheckStatus] = statusCodeLabel
      prefs[keySylnLastCheckMessage] = diagnosticMessageAr.take(300)
    }
  }

  override suspend fun setAnivexaEnabled(enabled: Boolean) {
    context.dataStore.edit { prefs -> prefs[keyAnivexaEnabled] = enabled }
  }

  override suspend fun setAnivexaBaseUrl(baseUrl: String) {
    context.dataStore.edit { prefs -> prefs[keyAnivexaBaseUrl] = baseUrl.trim().trimEnd('/') }
  }

  override suspend fun setAnivexaAllowLocalDevOrigin(allow: Boolean) {
    context.dataStore.edit { prefs -> prefs[keyAnivexaAllowLocalDev] = allow }
  }

  override suspend fun setAnivexaSelectedProviders(providers: Set<String>) {
    context.dataStore.edit { prefs -> prefs[keyAnivexaSelectedProviders] = providers }
  }

  override suspend fun setAnivexaStrictAniListMapping(strict: Boolean) {
    context.dataStore.edit { prefs -> prefs[keyAnivexaStrictAniList] = strict }
  }

  override suspend fun setAnivexaTimeoutSeconds(seconds: Long) {
    val clamped =
      seconds.coerceIn(
        com.example.core.provider.anivexa.MIN_ANIVEXA_TIMEOUT_SECONDS,
        com.example.core.provider.anivexa.MAX_ANIVEXA_TIMEOUT_SECONDS,
      )
    context.dataStore.edit { prefs -> prefs[keyAnivexaTimeoutSeconds] = clamped }
  }

  override suspend fun recordAnivexaCheckResult(
    checkedAtMs: Long,
    state: String,
    diagnosticMessageAr: String,
    durationMs: Long,
  ) {
    context.dataStore.edit { prefs ->
      prefs[keyAnivexaLastCheckAtMs] = checkedAtMs
      prefs[keyAnivexaLastCheckState] = state
      prefs[keyAnivexaLastCheckMessage] = diagnosticMessageAr.take(300)
      prefs[keyAnivexaLastCheckDurationMs] = durationMs.coerceAtLeast(0L)
    }
  }

  override suspend fun setAnimeDocEnabled(enabled: Boolean) {
    context.dataStore.edit { prefs -> prefs[keyAnimeDocEnabled] = enabled }
  }

  override suspend fun setAnimeDocBackendUrl(url: String) {
    context.dataStore.edit { prefs -> prefs[keyAnimeDocBackendUrl] = url.trim().trimEnd('/') }
  }

  override suspend fun setAnimeDocAllowLocalDevOrigin(allow: Boolean) {
    context.dataStore.edit { prefs -> prefs[keyAnimeDocAllowLocalDev] = allow }
  }

  override suspend fun setAnimeDocMediaCacheTtlMinutes(minutes: Long) {
    val clamped = minutes.coerceIn(MIN_ANIMEDOC_MEDIA_CACHE_MIN, MAX_ANIMEDOC_MEDIA_CACHE_MIN)
    context.dataStore.edit { prefs -> prefs[keyAnimeDocMediaCacheMin] = clamped }
  }

  override suspend fun recordAnimeDocQuotaUsage(dayUtc: String, usedCount: Int, exhaustedUntilMs: Long) {
    context.dataStore.edit { prefs ->
      prefs[keyAnimeDocQuotaDay] = dayUtc
      prefs[keyAnimeDocQuotaUsed] = usedCount.coerceAtLeast(0)
      prefs[keyAnimeDocQuotaExhaustedUntil] = exhaustedUntilMs.coerceAtLeast(0L)
    }
  }

  override suspend fun recordAnimeDocCheckResult(
    checkedAtMs: Long,
    status: String,
    diagnosticMessageAr: String,
    httpStatus: Int?,
    latencyMs: Long,
  ) {
    context.dataStore.edit { prefs ->
      prefs[keyAnimeDocLastCheckAtMs] = checkedAtMs
      prefs[keyAnimeDocLastCheckStatus] = status
      prefs[keyAnimeDocLastCheckMsg] = diagnosticMessageAr.take(300)
      if (httpStatus != null && httpStatus > 0) {
        prefs[keyAnimeDocLastCheckHttp] = httpStatus
      } else {
        prefs.remove(keyAnimeDocLastCheckHttp)
      }
      prefs[keyAnimeDocLastCheckLatency] = latencyMs.coerceAtLeast(0L)
    }
  }

  override suspend fun saveAddonConfig(
    slotId: String,
    manifestUrl: String,
    enabled: Boolean,
    nativeAlias: String,
  ) {
    val def = PreconnectedAddonDefaults.findDefault(slotId) ?: return
    val cleanUrl = AddonUrlHelper.normalizeManifestUrl(manifestUrl).ifBlank { def.defaultManifestUrl }
    val cleanAlias = nativeAlias.trim().ifBlank { def.defaultNativeAlias }
    context.dataStore.edit { prefs ->
      val map = parseAddonConfigsJson(prefs[keyAddonsConfigJson]).toMutableMap()
      val existing = map[slotId]
      map[slotId] =
        (existing ?: AddonSlotConfig(
          slotId = slotId,
          manifestUrl = def.defaultManifestUrl,
          enabled = true,
          nativeDisplayAlias = def.defaultNativeAlias,
        )).copy(
          manifestUrl = cleanUrl,
          enabled = enabled,
          nativeDisplayAlias = cleanAlias,
        )
      prefs[keyAddonsConfigJson] = serializeAddonConfigsJson(map)
    }
  }

  override suspend fun resetAddonToDefault(slotId: String) {
    val def = PreconnectedAddonDefaults.findDefault(slotId) ?: return
    context.dataStore.edit { prefs ->
      val map = parseAddonConfigsJson(prefs[keyAddonsConfigJson]).toMutableMap()
      map[slotId] =
        AddonSlotConfig(
          slotId = def.slotId,
          manifestUrl = def.defaultManifestUrl,
          enabled = true,
          nativeDisplayAlias = def.defaultNativeAlias,
        )
      prefs[keyAddonsConfigJson] = serializeAddonConfigsJson(map)
    }
  }

  override suspend fun recordAddonCheckResult(
    slotId: String,
    status: AddonHealthStatus,
    message: String,
    httpCode: Int?,
    latencyMs: Long,
    detectedName: String,
    detectedVersion: String,
    resourcesCsv: String,
    requiresConfigHint: Boolean,
  ) {
    val def = PreconnectedAddonDefaults.findDefault(slotId) ?: return
    context.dataStore.edit { prefs ->
      val map = parseAddonConfigsJson(prefs[keyAddonsConfigJson]).toMutableMap()
      val existing =
        map[slotId]
          ?: AddonSlotConfig(
            slotId = def.slotId,
            manifestUrl = def.defaultManifestUrl,
            enabled = true,
            nativeDisplayAlias = def.defaultNativeAlias,
          )
      map[slotId] =
        existing.copy(
          lastCheckStatus = status.name,
          lastCheckMessage = message.take(300),
          lastCheckHttpCode = httpCode,
          lastCheckLatencyMs = latencyMs.coerceAtLeast(0L),
          lastCheckAtMs = System.currentTimeMillis(),
          detectedAddonName = detectedName.ifBlank { existing.detectedAddonName },
          detectedVersion = detectedVersion.ifBlank { existing.detectedVersion },
          resourcesCsv = resourcesCsv.ifBlank { existing.resourcesCsv },
          requiresConfigHint = requiresConfigHint,
        )
      prefs[keyAddonsConfigJson] = serializeAddonConfigsJson(map)
    }
  }

  private fun parseAddonConfigsJson(raw: String?): Map<String, AddonSlotConfig> {
    if (raw.isNullOrBlank()) return emptyMap()
    return runCatching {
      val root = org.json.JSONObject(raw)
      val out = mutableMapOf<String, AddonSlotConfig>()
      val keys = root.keys()
      while (keys.hasNext()) {
        val k = keys.next()
        val obj = root.optJSONObject(k) ?: continue
        out[k] =
          AddonSlotConfig(
            slotId = k,
            manifestUrl = obj.optString("manifestUrl"),
            enabled = obj.optBoolean("enabled", true),
            nativeDisplayAlias = obj.optString("nativeDisplayAlias"),
            lastCheckStatus =
              obj.optString("lastCheckStatus").ifBlank { AddonHealthStatus.NOT_TESTED.name },
            lastCheckMessage =
              obj.optString("lastCheckMessage").ifBlank { "مربوط مسبقاً — جاهز للفحص" },
            lastCheckHttpCode = obj.optInt("lastCheckHttpCode", 0).takeIf { it > 0 },
            lastCheckLatencyMs = obj.optLong("lastCheckLatencyMs", 0L),
            lastCheckAtMs = obj.optLong("lastCheckAtMs", 0L),
            detectedAddonName = obj.optString("detectedAddonName"),
            detectedVersion = obj.optString("detectedVersion"),
            resourcesCsv = obj.optString("resourcesCsv"),
            requiresConfigHint = obj.optBoolean("requiresConfigHint", false),
          )
      }
      out
    }.getOrElse { emptyMap() }
  }

  private fun serializeAddonConfigsJson(map: Map<String, AddonSlotConfig>): String {
    val root = org.json.JSONObject()
    map.forEach { (k, v) ->
      root.put(
        k,
        org.json.JSONObject().apply {
          put("manifestUrl", v.manifestUrl)
          put("enabled", v.enabled)
          put("nativeDisplayAlias", v.nativeDisplayAlias)
          put("lastCheckStatus", v.lastCheckStatus)
          put("lastCheckMessage", v.lastCheckMessage)
          put("lastCheckHttpCode", v.lastCheckHttpCode ?: 0)
          put("lastCheckLatencyMs", v.lastCheckLatencyMs)
          put("lastCheckAtMs", v.lastCheckAtMs)
          put("detectedAddonName", v.detectedAddonName)
          put("detectedVersion", v.detectedVersion)
          put("resourcesCsv", v.resourcesCsv)
          put("requiresConfigHint", v.requiresConfigHint)
        },
      )
    }
    return root.toString()
  }

  private fun parseUserProfileMediaJson(raw: String?): Map<String, UserProfileMedia> {
    if (raw.isNullOrBlank()) return emptyMap()
    return runCatching {
      val root = org.json.JSONObject(raw)
      val out = mutableMapOf<String, UserProfileMedia>()
      val keys = root.keys()
      while (keys.hasNext()) {
        val k = keys.next()
        val obj = root.optJSONObject(k) ?: continue
        out[k] =
          UserProfileMedia(
            avatarUrl = obj.optString("avatarUrl").takeIf { it.isNotBlank() },
            coverUrl = obj.optString("coverUrl").takeIf { it.isNotBlank() },
            isExplicitAvatarOverride = obj.optBoolean("explicitAvatar", false),
          )
      }
      out
    }.getOrElse { emptyMap() }
  }

  private fun serializeUserProfileMediaJson(map: Map<String, UserProfileMedia>): String {
    val root = org.json.JSONObject()
    map.forEach { (k, v) ->
      root.put(
        k,
        org.json.JSONObject().apply {
          put("avatarUrl", v.avatarUrl.orEmpty())
          put("coverUrl", v.coverUrl.orEmpty())
          put("explicitAvatar", v.isExplicitAvatarOverride)
        },
      )
    }
    return root.toString()
  }

  private fun parseFavoriteCharactersJson(raw: String?): Map<String, List<FavoriteCharacterRecord>> {
    if (raw.isNullOrBlank()) return emptyMap()
    return runCatching {
      val root = org.json.JSONObject(raw)
      val out = mutableMapOf<String, List<FavoriteCharacterRecord>>()
      val keys = root.keys()
      while (keys.hasNext()) {
        val k = keys.next()
        val arr = root.optJSONArray(k) ?: continue
        val list = mutableListOf<FavoriteCharacterRecord>()
        for (i in 0 until arr.length()) {
          val obj = arr.optJSONObject(i) ?: continue
          list.add(
            FavoriteCharacterRecord(
              id = obj.optLong("id"),
              name = obj.optString("name"),
              nativeName = obj.optString("nativeName").takeIf { it.isNotBlank() },
              role = obj.optString("role").ifBlank { "MAIN" },
              imageUrl = obj.optString("imageUrl").takeIf { it.isNotBlank() },
              animeId = obj.optLong("animeId", 0L).takeIf { it > 0L },
              animeTitle = obj.optString("animeTitle").takeIf { it.isNotBlank() },
              baseHearts = obj.optInt("baseHearts", 1000),
              favoritedAtMs = obj.optLong("favoritedAtMs", 0L),
            )
          )
        }
        out[k] = list
      }
      out
    }.getOrElse { emptyMap() }
  }

  private fun serializeFavoriteCharactersJson(map: Map<String, List<FavoriteCharacterRecord>>): String {
    val root = org.json.JSONObject()
    map.forEach { (k, list) ->
      val arr = org.json.JSONArray()
      list.forEach { c ->
        arr.put(
          org.json.JSONObject().apply {
            put("id", c.id)
            put("name", c.name)
            put("nativeName", c.nativeName.orEmpty())
            put("role", c.role)
            put("imageUrl", c.imageUrl.orEmpty())
            put("animeId", c.animeId ?: 0L)
            put("animeTitle", c.animeTitle.orEmpty())
            put("baseHearts", c.baseHearts)
            put("favoritedAtMs", c.favoritedAtMs)
          }
        )
      }
      root.put(k, arr)
    }
    return root.toString()
  }
}
