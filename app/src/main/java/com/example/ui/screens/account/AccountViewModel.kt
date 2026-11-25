package com.example.ui.screens.account

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.AppContainer
import com.example.core.auth.GoogleSignInAttempt
import com.example.core.auth.GoogleSignInHelper
import com.example.core.i18n.AppLanguage
import com.example.core.network.ConnectivityObserver
import com.example.core.network.SupabaseBridge
import java.io.IOException
import com.example.data.local.AnimoraThemeMode
import com.example.data.local.NotificationEntity
import com.example.data.local.ProfileEntity
import com.example.data.local.SessionPreferences
import com.example.data.local.WatchlistStatus
import com.example.data.model.AnimeSummary
import com.example.data.repository.AnimeCatalogRepository
import com.example.data.repository.UserRepository
import com.example.data.repository.WatchHistoryAnimeItem
import com.example.data.repository.WatchlistAnimeItem
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class AuthUiState(
  val isLoading: Boolean = false,
  val errorMessage: String? = null,
  val infoMessage: String? = null,
)

data class ScheduleUiState(
  val isLoading: Boolean = false,
  val items: List<AnimeCatalogRepository.AiringScheduleItem> = emptyList(),
  val errorMessage: String? = null,
)

class AccountViewModel(
  private val userRepository: UserRepository,
  private val sessionPreferences: SessionPreferences,
  private val supabaseBridge: SupabaseBridge,
  private val googleSignInHelper: GoogleSignInHelper,
  private val catalogRepository: AnimeCatalogRepository,
  private val connectivityObserver: ConnectivityObserver? = null,
) : ViewModel() {

  private val _authUiState = MutableStateFlow(AuthUiState())
  val authUiState: StateFlow<AuthUiState> = _authUiState.asStateFlow()

  private val _hasAnyAdmin = MutableStateFlow(true)
  val hasAnyAdmin: StateFlow<Boolean> = _hasAnyAdmin.asStateFlow()

  private val _scheduleState = MutableStateFlow(ScheduleUiState())
  val scheduleState: StateFlow<ScheduleUiState> = _scheduleState.asStateFlow()

  private val _isFetchingRandom = MutableStateFlow(false)
  val isFetchingRandom: StateFlow<Boolean> = _isFetchingRandom.asStateFlow()

  val currentProfile: StateFlow<ProfileEntity?> =
    userRepository.currentProfileFlow.stateIn(
      viewModelScope,
      SharingStarted.WhileSubscribed(5000L),
      null,
    )

  val appLanguage: StateFlow<AppLanguage> =
    sessionPreferences.appLanguage.stateIn(
      viewModelScope,
      SharingStarted.WhileSubscribed(5000L),
      AppLanguage.AR,
    )

  val themeMode: StateFlow<AnimoraThemeMode> =
    sessionPreferences.themeMode.stateIn(
      viewModelScope,
      SharingStarted.WhileSubscribed(5000L),
      AnimoraThemeMode.OBSIDIAN_VIOLET,
    )

  val autoPlayNext: StateFlow<Boolean> =
    sessionPreferences.autoPlayNext.stateIn(
      viewModelScope,
      SharingStarted.WhileSubscribed(5000L),
      true,
    )

  val dataSaver: StateFlow<Boolean> =
    sessionPreferences.dataSaver.stateIn(
      viewModelScope,
      SharingStarted.WhileSubscribed(5000L),
      false,
    )

  val preferredSubtitleLang: StateFlow<String> =
    sessionPreferences.preferredSubtitleLang.stateIn(
      viewModelScope,
      SharingStarted.WhileSubscribed(5000L),
      "AR",
    )

  val defaultPlaybackSpeed: StateFlow<Float> =
    sessionPreferences.defaultPlaybackSpeed.stateIn(
      viewModelScope,
      SharingStarted.WhileSubscribed(5000L),
      1.0f,
    )

  val notificationsEnabled: StateFlow<Boolean> =
    sessionPreferences.notificationsEnabled.stateIn(
      viewModelScope,
      SharingStarted.WhileSubscribed(5000L),
      true,
    )

  val publicProfileEnabled: StateFlow<Boolean> =
    sessionPreferences.publicProfileEnabled.stateIn(
      viewModelScope,
      SharingStarted.WhileSubscribed(5000L),
      true,
    )

  val isSupabaseConfigured: Boolean
    get() = supabaseBridge.isConfigured

  val isGoogleConfigured: Boolean
    get() = googleSignInHelper.isGoogleClientConfigured || supabaseBridge.isConfigured

  @OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
  val favorites: StateFlow<List<AnimeSummary>> =
    userRepository.currentUserIdFlow
      .flatMapLatest { uid ->
        if (uid.isNullOrBlank()) flowOf(emptyList())
        else userRepository.observeFavoritesWithAnime(uid)
      }
      .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

  @OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
  val watchlist: StateFlow<List<WatchlistAnimeItem>> =
    userRepository.currentUserIdFlow
      .flatMapLatest { uid ->
        if (uid.isNullOrBlank()) flowOf(emptyList())
        else userRepository.observeWatchlistWithAnime(uid)
      }
      .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

  @OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
  val watchHistory: StateFlow<List<WatchHistoryAnimeItem>> =
    userRepository.currentUserIdFlow
      .flatMapLatest { uid ->
        if (uid.isNullOrBlank()) flowOf(emptyList())
        else userRepository.observeWatchHistoryWithAnime(uid)
      }
      .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

  @OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
  val notifications: StateFlow<List<NotificationEntity>> =
    userRepository.currentUserIdFlow
      .flatMapLatest { uid ->
        val effectiveUid = uid ?: "GLOBAL"
        userRepository.observeNotifications(effectiveUid)
      }
      .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

  @OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
  val unreadNotificationsCount: StateFlow<Int> =
    userRepository.currentUserIdFlow
      .flatMapLatest { uid ->
        if (uid.isNullOrBlank()) flowOf(0)
        else userRepository.observeUnreadNotificationsCount(uid)
      }
      .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), 0)

  private var observingOAuth = false

  init {
    refreshAdminAvailability()
    viewModelScope.launch {
      userRepository.restoreAndRefreshSessionIfNeeded()
      refreshAdminAvailability()
    }
  }

  fun observeOAuthCallbacks(
    payloadFlow: StateFlow<AppContainer.OAuthCallbackPayload?>,
    onConsumed: () -> Unit,
  ) {
    if (observingOAuth) return
    observingOAuth = true
    viewModelScope.launch {
      payloadFlow.collect { payload ->
        if (payload == null) return@collect
        onConsumed()
        when (payload) {
          is AppContainer.OAuthCallbackPayload.PkceCode -> {
            _authUiState.value = AuthUiState(isLoading = true)
            val verifier = sessionPreferences.consumeOAuthPkceVerifier()
            if (verifier.isNullOrBlank()) {
              _authUiState.value =
                AuthUiState(
                  isLoading = false,
                  errorMessage = localizedAuthError(isExpiredSession = true),
                )
            } else {
              userRepository
                .completeSupabasePkceSession(payload.code, verifier)
                .onSuccess {
                  _authUiState.value = AuthUiState(isLoading = false)
                  refreshAdminAvailability()
                }
                .onFailure { err ->
                  _authUiState.value =
                    AuthUiState(isLoading = false, errorMessage = formatAuthError(err))
                }
            }
          }
          is AppContainer.OAuthCallbackPayload.ImplicitAccessToken -> {
            _authUiState.value = AuthUiState(isLoading = true)
            userRepository
              .completeSupabaseOAuthSession(
                accessToken = payload.accessToken,
                refreshToken = payload.refreshToken,
                expiresAtEpochSec = payload.expiresAtEpochSec,
              )
              .onSuccess {
                _authUiState.value = AuthUiState(isLoading = false)
                refreshAdminAvailability()
              }
              .onFailure { err ->
                _authUiState.value =
                  AuthUiState(isLoading = false, errorMessage = formatAuthError(err))
              }
          }
          is AppContainer.OAuthCallbackPayload.Failure -> {
            val isCancelled =
              payload.message.contains("access_denied", ignoreCase = true) ||
                payload.message.contains("cancel", ignoreCase = true)
            _authUiState.value =
              if (isCancelled) {
                AuthUiState(isLoading = false, errorMessage = localizedAuthError(isCancelled = true))
              } else {
                AuthUiState(isLoading = false, errorMessage = payload.message)
              }
          }
        }
      }
    }
  }

  fun refreshAdminAvailability() {
    viewModelScope.launch { _hasAnyAdmin.value = userRepository.hasAnyAdmin() }
  }

  fun observePublicProfile(userId: String): Flow<ProfileEntity?> =
    userRepository.observePublicProfile(userId)

  fun signInWithGoogle(
    activityContext: Context,
    onLaunchBrowserOAuth: (String) -> Unit,
    onSuccess: () -> Unit = {},
  ) {
    if (connectivityObserver?.isOnline?.value == false) {
      _authUiState.value =
        AuthUiState(isLoading = false, errorMessage = localizedAuthError(isOffline = true))
      return
    }
    viewModelScope.launch {
      _authUiState.value = AuthUiState(isLoading = true)
      when (val attempt = googleSignInHelper.signInWithGoogle(activityContext)) {
        is GoogleSignInAttempt.Success -> {
          userRepository
            .signInWithGoogleAccount(attempt.account)
            .onSuccess {
              _authUiState.value = AuthUiState(isLoading = false)
              refreshAdminAvailability()
              onSuccess()
            }
            .onFailure { err ->
              _authUiState.value =
                AuthUiState(isLoading = false, errorMessage = formatAuthError(err))
            }
        }
        is GoogleSignInAttempt.LaunchBrowserOAuth -> {
          sessionPreferences.saveOAuthPkceVerifier(attempt.codeVerifier)
          _authUiState.value = AuthUiState(isLoading = false)
          onLaunchBrowserOAuth(attempt.authorizeUrl)
        }
        is GoogleSignInAttempt.NotConfigured -> {
          _authUiState.value = AuthUiState(isLoading = false, errorMessage = attempt.reason)
        }
        GoogleSignInAttempt.Cancelled -> {
          _authUiState.value = AuthUiState(isLoading = false)
        }
        is GoogleSignInAttempt.Error -> {
          _authUiState.value = AuthUiState(isLoading = false, errorMessage = attempt.message)
        }
      }
    }
  }

  private fun formatAuthError(err: Throwable): String {
    if (err is IOException) {
      return localizedAuthError(isOffline = true)
    }
    return err.localizedMessage?.takeIf { it.isNotBlank() } ?: localizedAuthError()
  }

  private fun localizedAuthError(
    isOffline: Boolean = false,
    isCancelled: Boolean = false,
    isExpiredSession: Boolean = false,
  ): String {
    return when (appLanguage.value) {
      AppLanguage.AR ->
        when {
          isOffline -> "لا يوجد اتصال بالإنترنت. يرجى التحقق من الشبكة والمحاولة مجدداً."
          isCancelled -> "تم إلغاء تسجيل الدخول عبر Google."
          isExpiredSession -> "انتهت صلاحية جلسة المصادقة، يرجى المحاولة مجدداً."
          else -> "تعذر إتمام تسجيل الدخول عبر Google حالياً."
        }
      AppLanguage.FR ->
        when {
          isOffline -> "Aucune connexion Internet. Veuillez vérifier votre réseau et réessayer."
          isCancelled -> "Connexion Google annulée."
          isExpiredSession -> "La session d'authentification a expiré, veuillez réessayer."
          else -> "Impossible de finaliser la connexion Google pour le moment."
        }
      AppLanguage.EN ->
        when {
          isOffline -> "No internet connection. Please check your network and try again."
          isCancelled -> "Google sign-in was cancelled."
          isExpiredSession -> "OAuth session expired, please try again."
          else -> "Unable to complete Google sign-in right now."
        }
    }
  }

  fun reportAuthError(message: String) {
    _authUiState.value = AuthUiState(isLoading = false, errorMessage = message)
  }

  fun clearAuthError() {
    _authUiState.value = AuthUiState()
  }

  fun logout(context: Context) {
    viewModelScope.launch {
      googleSignInHelper.clearCredentialState(context)
      userRepository.logout()
    }
  }

  fun updateProfile(userId: String, username: String, bio: String, avatarUrl: String?) {
    viewModelScope.launch { userRepository.updateProfile(userId, username, bio, avatarUrl) }
  }

  fun claimFirstAdmin(userId: String) {
    viewModelScope.launch {
      userRepository.claimFirstAdmin(userId)
      refreshAdminAvailability()
    }
  }

  fun removeFavorite(animeId: Long) {
    val uid = currentProfile.value?.id ?: return
    viewModelScope.launch { userRepository.toggleFavorite(uid, animeId, currentlyFavorite = true) }
  }

  fun removeWatchlist(animeId: Long) {
    val uid = currentProfile.value?.id ?: return
    viewModelScope.launch { userRepository.setWatchlistStatus(uid, animeId, null) }
  }

  fun removeHistoryItem(animeId: Long, seasonNumber: Int, episodeNumber: Int) {
    val uid = currentProfile.value?.id ?: return
    viewModelScope.launch {
      userRepository.removeWatchHistoryItem(uid, animeId, seasonNumber, episodeNumber)
    }
  }

  fun markNotificationsRead() {
    val uid = currentProfile.value?.id ?: return
    viewModelScope.launch { userRepository.markNotificationsRead(uid) }
  }

  fun loadAiringSchedule() {
    viewModelScope.launch {
      _scheduleState.value = _scheduleState.value.copy(isLoading = true, errorMessage = null)
      catalogRepository
        .fetchAiringSchedule(daysAhead = 7)
        .onSuccess { items ->
          _scheduleState.value = ScheduleUiState(isLoading = false, items = items)
        }
        .onFailure { err ->
          _scheduleState.value =
            _scheduleState.value.copy(isLoading = false, errorMessage = err.localizedMessage)
        }
    }
  }

  fun openRandomAnime(onFound: (Long) -> Unit, onError: (String) -> Unit = {}) {
    if (_isFetchingRandom.value) return
    viewModelScope.launch {
      _isFetchingRandom.value = true
      catalogRepository
        .fetchRandomAnime()
        .onSuccess { anime ->
          _isFetchingRandom.value = false
          onFound(anime.id)
        }
        .onFailure { err ->
          _isFetchingRandom.value = false
          onError(err.localizedMessage ?: "Unable to fetch random anime")
        }
    }
  }

  fun setLanguage(language: AppLanguage) {
    viewModelScope.launch { sessionPreferences.setAppLanguage(language) }
  }

  fun cycleLanguage() {
    val next =
      when (appLanguage.value) {
        AppLanguage.AR -> AppLanguage.EN
        AppLanguage.EN -> AppLanguage.FR
        AppLanguage.FR -> AppLanguage.AR
      }
    setLanguage(next)
  }

  fun setThemeMode(mode: AnimoraThemeMode) {
    viewModelScope.launch { sessionPreferences.setThemeMode(mode) }
  }

  fun setAutoPlayNext(enabled: Boolean) {
    viewModelScope.launch { sessionPreferences.setAutoPlayNext(enabled) }
  }

  fun setDataSaver(enabled: Boolean) {
    viewModelScope.launch { sessionPreferences.setDataSaver(enabled) }
  }

  fun setPreferredSubtitleLang(lang: String) {
    viewModelScope.launch { sessionPreferences.setPreferredSubtitleLang(lang) }
  }

  fun setDefaultPlaybackSpeed(speed: Float) {
    viewModelScope.launch { sessionPreferences.setDefaultPlaybackSpeed(speed) }
  }

  fun setNotificationsEnabled(enabled: Boolean) {
    viewModelScope.launch { sessionPreferences.setNotificationsEnabled(enabled) }
  }

  fun setPublicProfileEnabled(enabled: Boolean) {
    viewModelScope.launch { sessionPreferences.setPublicProfileEnabled(enabled) }
  }

  fun filterWatchlist(status: WatchlistStatus): List<WatchlistAnimeItem> =
    watchlist.value.filter { it.status == status }
}
