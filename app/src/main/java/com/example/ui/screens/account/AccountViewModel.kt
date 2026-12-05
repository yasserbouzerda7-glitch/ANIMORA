package com.example.ui.screens.account

import android.app.Activity
import android.content.Context
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import coil.annotation.ExperimentalCoilApi
import coil.imageLoader
import com.example.AppContainer
import com.example.core.ads.AdMonetizationManager
import com.example.core.auth.GoogleSignInAttempt
import com.example.core.auth.GoogleSignInHelper
import com.example.core.i18n.AppLanguage
import com.example.core.network.ConnectivityObserver
import com.example.core.network.SupabaseBridge
import com.example.core.storage.LocalProfileMediaStore
import com.example.data.download.AnimeDownloadManager
import com.example.data.download.DownloadStorageStats
import com.example.data.local.AnimoraThemeMode
import com.example.data.local.DownloadEntity
import com.example.data.local.FavoriteCharacterRecord
import com.example.data.local.NotificationEntity
import com.example.data.local.ProfileEntity
import com.example.data.local.SessionPreferences
import com.example.data.local.WatchlistStatus
import com.example.data.model.AnimeSummary
import com.example.data.repository.AccountSuspendedException
import com.example.data.repository.AnimeCatalogRepository
import com.example.data.repository.EmailAuthSignUpResult
import com.example.data.repository.UserRepository
import com.example.data.repository.WatchHistoryAnimeItem
import com.example.data.repository.WatchlistAnimeItem
import java.io.File
import java.io.IOException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class AuthUiState(
  val isLoading: Boolean = false,
  val errorMessage: String? = null,
  val infoMessage: String? = null,
  val verificationPendingEmail: String? = null,
  val pendingRecoveryAccessToken: String? = null,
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
  private val downloadManager: AnimeDownloadManager? = null,
  private val adMonetizationManager: AdMonetizationManager? = null,
) : ViewModel() {

  private val _authUiState = MutableStateFlow(AuthUiState())
  val authUiState: StateFlow<AuthUiState> = _authUiState.asStateFlow()

  private val _hasAnyAdmin = MutableStateFlow(true)
  val hasAnyAdmin: StateFlow<Boolean> = _hasAnyAdmin.asStateFlow()

  private val _scheduleState = MutableStateFlow(ScheduleUiState())
  val scheduleState: StateFlow<ScheduleUiState> = _scheduleState.asStateFlow()

  private val _isFetchingRandom = MutableStateFlow(false)
  val isFetchingRandom: StateFlow<Boolean> = _isFetchingRandom.asStateFlow()

  private val _downloadStorageStats = MutableStateFlow<DownloadStorageStats?>(null)
  val downloadStorageStats: StateFlow<DownloadStorageStats?> = _downloadStorageStats.asStateFlow()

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
      AnimoraThemeMode.SUNSET_FLAMES,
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

  val preferredQuality: StateFlow<String> =
    sessionPreferences.preferredQuality.stateIn(
      viewModelScope,
      SharingStarted.WhileSubscribed(5000L),
      "AUTO",
    )

  val defaultPlaybackSpeed: StateFlow<Float> =
    sessionPreferences.defaultPlaybackSpeed.stateIn(
      viewModelScope,
      SharingStarted.WhileSubscribed(5000L),
      1.0f,
    )

  val skipIntroEnabled: StateFlow<Boolean> =
    sessionPreferences.skipIntroEnabled.stateIn(
      viewModelScope,
      SharingStarted.WhileSubscribed(5000L),
      true,
    )

  val skipOutroEnabled: StateFlow<Boolean> =
    sessionPreferences.skipOutroEnabled.stateIn(
      viewModelScope,
      SharingStarted.WhileSubscribed(5000L),
      false,
    )

  val wifiOnlyDownloads: StateFlow<Boolean> =
    sessionPreferences.wifiOnlyDownloads.stateIn(
      viewModelScope,
      SharingStarted.WhileSubscribed(5000L),
      true,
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

  val orientationMode: StateFlow<String> =
    sessionPreferences.orientationMode.stateIn(
      viewModelScope,
      SharingStarted.WhileSubscribed(5000L),
      "AUTO",
    )

  val hapticFeedbackEnabled: StateFlow<Boolean> =
    sessionPreferences.hapticFeedbackEnabled.stateIn(
      viewModelScope,
      SharingStarted.WhileSubscribed(5000L),
      true,
    )

  val showContinueWatchingHome: StateFlow<Boolean> =
    sessionPreferences.showContinueWatchingHome.stateIn(
      viewModelScope,
      SharingStarted.WhileSubscribed(5000L),
      true,
    )

  val useThumbnailsInHistory: StateFlow<Boolean> =
    sessionPreferences.useThumbnailsInHistory.stateIn(
      viewModelScope,
      SharingStarted.WhileSubscribed(5000L),
      true,
    )

  val notificationsAllReleases: StateFlow<Boolean> =
    sessionPreferences.notificationsAllReleases.stateIn(
      viewModelScope,
      SharingStarted.WhileSubscribed(5000L),
      true,
    )

  val matureContentAllowed: StateFlow<Boolean> =
    sessionPreferences.matureContentAllowed.stateIn(
      viewModelScope,
      SharingStarted.WhileSubscribed(5000L),
      true,
    )

  val alwaysWarnMature18: StateFlow<Boolean> =
    sessionPreferences.alwaysWarnMature18.stateIn(
      viewModelScope,
      SharingStarted.WhileSubscribed(5000L),
      true,
    )

  val hiddenTitles: StateFlow<Set<String>> =
    sessionPreferences.hiddenTitles.stateIn(
      viewModelScope,
      SharingStarted.WhileSubscribed(5000L),
      emptySet(),
    )

  val hiddenGenres: StateFlow<Set<String>> =
    sessionPreferences.hiddenGenres.stateIn(
      viewModelScope,
      SharingStarted.WhileSubscribed(5000L),
      emptySet(),
    )

  val preferredVideoPlayer: StateFlow<String> =
    sessionPreferences.preferredVideoPlayer.stateIn(
      viewModelScope,
      SharingStarted.WhileSubscribed(5000L),
      "INTERNAL_ONLY",
    )

  val preferredExternalPlayer: StateFlow<String> =
    sessionPreferences.preferredExternalPlayer.stateIn(
      viewModelScope,
      SharingStarted.WhileSubscribed(5000L),
      "",
    )

  val internalPlayerHwPerf: StateFlow<String> =
    sessionPreferences.internalPlayerHwPerf.stateIn(
      viewModelScope,
      SharingStarted.WhileSubscribed(5000L),
      "MEDIUM",
    )

  val maxConcurrentDownloads: StateFlow<Int> =
    sessionPreferences.maxConcurrentDownloads.stateIn(
      viewModelScope,
      SharingStarted.WhileSubscribed(5000L),
      5,
    )

  val blockedUsers: StateFlow<Set<String>> =
    sessionPreferences.blockedUsers.stateIn(
      viewModelScope,
      SharingStarted.WhileSubscribed(5000L),
      emptySet(),
    )

  val adsEnabled: StateFlow<Boolean> =
    sessionPreferences.adsEnabled.stateIn(
      viewModelScope,
      SharingStarted.WhileSubscribed(5000L),
      true,
    )

  val quickSupportNextAllowedAtMs: StateFlow<Long> =
    sessionPreferences.quickSupportNextAllowedAtMs.stateIn(
      viewModelScope,
      SharingStarted.WhileSubscribed(5000L),
      0L,
    )

  @OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
  val coverBannerUrl: StateFlow<String?> =
    userRepository.currentUserIdFlow
      .flatMapLatest { uid -> sessionPreferences.observeUserMedia(uid).map { it.coverUrl } }
      .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), null)

  @OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
  val favoriteCharacters: StateFlow<List<FavoriteCharacterRecord>> =
    userRepository.currentUserIdFlow
      .flatMapLatest { uid -> sessionPreferences.observeFavoriteCharacters(uid) }
      .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

  val isSupabaseConfigured: Boolean
    get() = supabaseBridge.isConfigured

  val isGoogleConfigured: Boolean
    get() = true

  val downloads: StateFlow<List<DownloadEntity>> =
    (downloadManager?.observeDownloads() ?: flowOf(emptyList()))
      .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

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
  val totalWatchTimeMs: StateFlow<Long> =
    userRepository.currentUserIdFlow
      .flatMapLatest { uid ->
        if (uid.isNullOrBlank()) flowOf(0L)
        else userRepository.observeTotalWatchTimeMs(uid)
      }
      .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), 0L)

  @OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
  val followedAnimeIds: StateFlow<Set<Long>> =
    userRepository.currentUserIdFlow
      .flatMapLatest { uid ->
        if (uid.isNullOrBlank()) flowOf(emptySet())
        else userRepository.observeFollowedAnime(uid).map { list -> list.map { it.animeId }.toSet() }
      }
      .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptySet())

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
  private var autoSignInAttempted = false

  init {
    refreshAdminAvailability()
    refreshDownloadStorageStats()
    viewModelScope.launch {
      userRepository.restoreAndRefreshSessionIfNeeded()
      refreshAdminAvailability()
    }
  }

  fun attemptFirebaseAutoSignIn(context: Context) {
    if (autoSignInAttempted) return
    autoSignInAttempted = true
    viewModelScope.launch {
      val existingUid = userRepository.currentUserIdFlow.firstOrNull()
      if (!existingUid.isNullOrBlank()) return@launch
      val account = googleSignInHelper.attemptAutoSignIn(context) ?: return@launch
      userRepository.signInWithGoogleAccount(account)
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
            if (payload.type.equals("recovery", ignoreCase = true)) {
              _authUiState.value =
                AuthUiState(
                  isLoading = false,
                  pendingRecoveryAccessToken = payload.accessToken,
                )
            } else {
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

  fun refreshDownloadStorageStats() {
    val mgr = downloadManager ?: return
    viewModelScope.launch {
      _downloadStorageStats.value = mgr.getStorageStats()
    }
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

  fun signInWithEmail(email: String, password: String, onSuccess: () -> Unit = {}) {
    viewModelScope.launch {
      _authUiState.value = AuthUiState(isLoading = true)
      userRepository
        .signInWithEmail(email, password)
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
  }

  fun signUpWithEmail(
    email: String,
    password: String,
    confirmPassword: String,
    username: String,
    onSuccess: () -> Unit = {},
  ) {
    if (password != confirmPassword) {
      _authUiState.value = AuthUiState(errorMessage = "Passwords do not match")
      return
    }
    viewModelScope.launch {
      _authUiState.value = AuthUiState(isLoading = true)
      userRepository
        .signUpWithEmail(email, password, username)
        .onSuccess { result ->
          when (result) {
            is EmailAuthSignUpResult.SignedIn -> {
              _authUiState.value = AuthUiState(isLoading = false)
              refreshAdminAvailability()
              onSuccess()
            }
            is EmailAuthSignUpResult.EmailVerificationPending -> {
              _authUiState.value =
                AuthUiState(
                  isLoading = false,
                  verificationPendingEmail = result.email,
                )
            }
          }
        }
        .onFailure { err ->
          _authUiState.value =
            AuthUiState(isLoading = false, errorMessage = formatAuthError(err))
        }
    }
  }

  fun requestPasswordReset(email: String, successNotice: String) {
    viewModelScope.launch {
      _authUiState.value = AuthUiState(isLoading = true)
      userRepository
        .requestPasswordReset(email)
        .onSuccess {
          _authUiState.value = AuthUiState(isLoading = false, infoMessage = successNotice)
        }
        .onFailure { err ->
          _authUiState.value =
            AuthUiState(isLoading = false, errorMessage = formatAuthError(err))
        }
    }
  }

  fun resendVerificationEmail(email: String, successNotice: String) {
    viewModelScope.launch {
      _authUiState.value = _authUiState.value.copy(isLoading = true, errorMessage = null)
      userRepository
        .resendEmailVerification(email)
        .onSuccess {
          _authUiState.value =
            _authUiState.value.copy(isLoading = false, infoMessage = successNotice)
        }
        .onFailure { err ->
          _authUiState.value =
            _authUiState.value.copy(isLoading = false, errorMessage = formatAuthError(err))
        }
    }
  }

  fun completePasswordRecovery(newPassword: String, confirmPassword: String) {
    val token = _authUiState.value.pendingRecoveryAccessToken ?: return
    if (newPassword != confirmPassword) {
      _authUiState.value = _authUiState.value.copy(errorMessage = "Passwords do not match")
      return
    }
    viewModelScope.launch {
      _authUiState.value = _authUiState.value.copy(isLoading = true, errorMessage = null)
      userRepository
        .completePasswordRecoveryWithToken(token, newPassword)
        .onSuccess {
          _authUiState.value =
            AuthUiState(isLoading = false, infoMessage = "Password updated. You may sign in now.")
        }
        .onFailure { err ->
          _authUiState.value =
            _authUiState.value.copy(isLoading = false, errorMessage = formatAuthError(err))
        }
    }
  }

  fun dismissVerificationPending() {
    _authUiState.value = _authUiState.value.copy(verificationPendingEmail = null)
  }

  private fun formatAuthError(err: Throwable): String {
    if (err is AccountSuspendedException) {
      return err.message ?: "Account suspended"
    }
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
          else -> "تعذر إتمام المصادقة حالياً."
        }
      AppLanguage.FR ->
        when {
          isOffline -> "Aucune connexion Internet. Veuillez vérifier votre réseau et réessayer."
          isCancelled -> "Connexion Google annulée."
          isExpiredSession -> "La session d'authentification a expiré, veuillez réessayer."
          else -> "Impossible de finaliser l'authentification pour le moment."
        }
      AppLanguage.EN ->
        when {
          isOffline -> "No internet connection. Please check your network and try again."
          isCancelled -> "Google sign-in was cancelled."
          isExpiredSession -> "OAuth session expired, please try again."
          else -> "Unable to complete authentication right now."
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
      withContext(NonCancellable) {
        googleSignInHelper.clearCredentialState(context)
        userRepository.logout()
      }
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

  fun toggleFollowAnime(animeId: Long, nextAiringAt: Long? = null) {
    val uid = currentProfile.value?.id ?: return
    viewModelScope.launch {
      userRepository.toggleFollowAnime(uid, animeId, nextAiringAt)
    }
  }

  fun markNotificationsRead() {
    val uid = currentProfile.value?.id ?: return
    viewModelScope.launch { userRepository.markNotificationsRead(uid) }
  }

  fun deleteNotification(notificationId: String) {
    viewModelScope.launch { userRepository.deleteNotification(notificationId) }
  }

  fun pauseDownload(downloadId: String) {
    downloadManager?.pauseDownload(downloadId)
  }

  fun resumeDownload(downloadId: String) {
    downloadManager?.resumeDownload(downloadId)
  }

  fun cancelOrDeleteDownload(downloadId: String) {
    downloadManager?.cancelAndDelete(downloadId)
    refreshDownloadStorageStats()
  }

  fun clearCompletedDownloads() {
    downloadManager?.clearCompletedRecordsAndFiles()
    refreshDownloadStorageStats()
  }

  @OptIn(ExperimentalCoilApi::class)
  fun clearImageAndApiCache(context: Context, onCleared: (Long) -> Unit) {
    viewModelScope.launch {
      val freedBytes =
        withContext(Dispatchers.IO) {
          runCatching {
            context.imageLoader.memoryCache?.clear()
            context.imageLoader.diskCache?.clear()
          }
          deleteDirContentsSize(context.cacheDir)
        }
      onCleared(freedBytes)
    }
  }

  fun clearSearchHistory() {
    viewModelScope.launch { catalogRepository.clearSearchHistory() }
  }

  private fun deleteDirContentsSize(dir: File?): Long {
    if (dir == null || !dir.exists()) return 0L
    var freed = 0L
    dir.listFiles()?.forEach { child ->
      freed +=
        if (child.isDirectory) {
          val s = deleteDirContentsSize(child)
          child.delete()
          s
        } else {
          val len = child.length()
          if (child.delete()) len else 0L
        }
    }
    return freed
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

  fun setPreferredQuality(quality: String) {
    viewModelScope.launch { sessionPreferences.setPreferredQuality(quality) }
  }

  fun setDefaultPlaybackSpeed(speed: Float) {
    viewModelScope.launch { sessionPreferences.setDefaultPlaybackSpeed(speed) }
  }

  fun setSkipIntroEnabled(enabled: Boolean) {
    viewModelScope.launch { sessionPreferences.setSkipIntroEnabled(enabled) }
  }

  fun setSkipOutroEnabled(enabled: Boolean) {
    viewModelScope.launch { sessionPreferences.setSkipOutroEnabled(enabled) }
  }

  fun setWifiOnlyDownloads(enabled: Boolean) {
    viewModelScope.launch { sessionPreferences.setWifiOnlyDownloads(enabled) }
  }

  fun setNotificationsEnabled(enabled: Boolean) {
    viewModelScope.launch { sessionPreferences.setNotificationsEnabled(enabled) }
  }

  fun setPublicProfileEnabled(enabled: Boolean) {
    viewModelScope.launch { sessionPreferences.setPublicProfileEnabled(enabled) }
  }

  fun setOrientationMode(mode: String) {
    viewModelScope.launch { sessionPreferences.setOrientationMode(mode) }
  }

  fun setHapticFeedbackEnabled(enabled: Boolean) {
    viewModelScope.launch { sessionPreferences.setHapticFeedbackEnabled(enabled) }
  }

  fun setShowContinueWatchingHome(enabled: Boolean) {
    viewModelScope.launch { sessionPreferences.setShowContinueWatchingHome(enabled) }
  }

  fun setUseThumbnailsInHistory(enabled: Boolean) {
    viewModelScope.launch { sessionPreferences.setUseThumbnailsInHistory(enabled) }
  }

  fun setNotificationsAllReleases(enabled: Boolean) {
    viewModelScope.launch { sessionPreferences.setNotificationsAllReleases(enabled) }
  }

  fun setMatureContentAllowed(allowed: Boolean) {
    viewModelScope.launch { sessionPreferences.setMatureContentAllowed(allowed) }
  }

  fun setAlwaysWarnMature18(enabled: Boolean) {
    viewModelScope.launch { sessionPreferences.setAlwaysWarnMature18(enabled) }
  }

  fun addHiddenTitle(title: String) {
    val clean = title.trim()
    if (clean.isBlank()) return
    viewModelScope.launch { sessionPreferences.setHiddenTitles(hiddenTitles.value + clean) }
  }

  fun removeHiddenTitle(title: String) {
    viewModelScope.launch { sessionPreferences.setHiddenTitles(hiddenTitles.value - title) }
  }

  fun toggleHiddenGenre(genre: String) {
    viewModelScope.launch {
      val current = hiddenGenres.value
      sessionPreferences.setHiddenGenres(if (genre in current) current - genre else current + genre)
    }
  }

  fun setPreferredVideoPlayer(player: String) {
    viewModelScope.launch { sessionPreferences.setPreferredVideoPlayer(player) }
  }

  fun setPreferredExternalPlayer(player: String) {
    viewModelScope.launch { sessionPreferences.setPreferredExternalPlayer(player) }
  }

  fun setInternalPlayerHwPerf(perf: String) {
    viewModelScope.launch { sessionPreferences.setInternalPlayerHwPerf(perf) }
  }

  fun setMaxConcurrentDownloads(count: Int) {
    viewModelScope.launch { sessionPreferences.setMaxConcurrentDownloads(count) }
  }

  fun blockUser(username: String) {
    val clean = username.trim()
    if (clean.isBlank()) return
    viewModelScope.launch { sessionPreferences.setBlockedUsers(blockedUsers.value + clean) }
  }

  fun unblockUser(username: String) {
    viewModelScope.launch { sessionPreferences.setBlockedUsers(blockedUsers.value - username) }
  }

  fun saveGalleryAvatar(context: Context, sourceUri: Uri, onResult: (Result<String>) -> Unit = {}) {
    val profile = currentProfile.value ?: return
    viewModelScope.launch {
      val saved =
        LocalProfileMediaStore.savePickedImageToInternalStorage(
          context = context,
          userId = profile.id,
          kind = "avatar",
          sourceUri = sourceUri,
        )
      saved.onSuccess { persistentUri ->
        userRepository.updateProfile(
          userId = profile.id,
          username = profile.username,
          bio = profile.bio,
          avatarUrl = persistentUri,
        )
      }
      onResult(saved)
    }
  }

  fun saveGalleryCover(context: Context, sourceUri: Uri, onResult: (Result<String>) -> Unit = {}) {
    val profile = currentProfile.value ?: return
    viewModelScope.launch {
      val saved =
        LocalProfileMediaStore.savePickedImageToInternalStorage(
          context = context,
          userId = profile.id,
          kind = "cover",
          sourceUri = sourceUri,
        )
      saved.onSuccess { persistentUri ->
        sessionPreferences.saveUserCoverOverride(profile.id, persistentUri)
      }
      onResult(saved)
    }
  }

  fun selectPresetAvatar(avatarUrl: String) {
    val profile = currentProfile.value ?: return
    viewModelScope.launch {
      userRepository.updateProfile(
        userId = profile.id,
        username = profile.username,
        bio = profile.bio,
        avatarUrl = avatarUrl,
      )
    }
  }

  fun toggleFavoriteCharacter(record: FavoriteCharacterRecord) {
    val uid = currentProfile.value?.id
    viewModelScope.launch { sessionPreferences.toggleFavoriteCharacter(uid, record) }
  }

  fun tryShowAdMobInterstitial(
    activity: Activity?,
    onCompleted: () -> Unit,
    onUnavailable: () -> Unit,
  ): Boolean {
    val mgr = adMonetizationManager ?: run {
      onUnavailable()
      return false
    }
    return mgr.tryShowInterstitial(
      activity = activity,
      unitId = SessionPreferences.DEFAULT_ADMOB_INTERSTITIAL_UNIT_ID,
      onCompleted = onCompleted,
      onUnavailable = onUnavailable,
    )
  }

  fun preloadInterstitialAd() {
    adMonetizationManager?.preloadInterstitial(SessionPreferences.DEFAULT_ADMOB_INTERSTITIAL_UNIT_ID)
  }

  fun recordQuickSupportWatched() {
    viewModelScope.launch { sessionPreferences.recordQuickSupportWatched() }
  }

  fun snoozeQuickSupportBreak() {
    viewModelScope.launch { sessionPreferences.snoozeQuickSupportBreak() }
  }

  fun deleteCurrentAccount(context: Context, onDeleted: () -> Unit = {}) {
    val uid = currentProfile.value?.id ?: return
    viewModelScope.launch {
      withContext(NonCancellable) {
        googleSignInHelper.clearCredentialState(context)
        userRepository.deleteAccountData(uid)
      }
      onDeleted()
    }
  }

  suspend fun calculateCacheSizeMb(context: Context): Double =
    withContext(Dispatchers.IO) {
      val bytes = computeDirSize(context.cacheDir)
      bytes / (1024.0 * 1024.0)
    }

  private fun computeDirSize(dir: File?): Long {
    if (dir == null || !dir.exists()) return 0L
    var total = 0L
    dir.listFiles()?.forEach { child ->
      total += if (child.isDirectory) computeDirSize(child) else child.length()
    }
    return total
  }

  fun filterWatchlist(status: WatchlistStatus): List<WatchlistAnimeItem> =
    watchlist.value.filter { it.status == status }
}
