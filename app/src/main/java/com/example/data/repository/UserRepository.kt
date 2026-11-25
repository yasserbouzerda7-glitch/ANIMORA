package com.example.data.repository

import com.example.core.auth.GoogleAccountInfo
import com.example.core.network.SupabaseBridge
import com.example.data.local.AnimeDao
import com.example.data.local.FavoriteEntity
import com.example.data.local.NotificationDao
import com.example.data.local.NotificationEntity
import com.example.data.local.ProfileDao
import com.example.data.local.ProfileEntity
import com.example.data.local.RatingEntity
import com.example.data.local.SessionPreferences
import com.example.data.local.UserActivityDao
import com.example.data.local.UserRole
import com.example.data.local.WatchHistoryEntity
import com.example.data.local.WatchProgressEntity
import com.example.data.local.WatchlistEntity
import com.example.data.local.WatchlistStatus
import com.example.data.model.AnimeSummary
import com.example.data.model.ContinueWatchingItem
import com.example.data.model.toSummary
import java.util.UUID
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import org.json.JSONObject

data class WatchlistAnimeItem(
  val anime: AnimeSummary,
  val status: WatchlistStatus,
  val updatedAt: Long,
)

data class WatchHistoryAnimeItem(
  val anime: AnimeSummary,
  val seasonNumber: Int,
  val episodeNumber: Int,
  val watchedAt: Long,
)

class UserRepository(
  private val profileDao: ProfileDao,
  private val animeDao: AnimeDao,
  private val userActivityDao: UserActivityDao,
  private val notificationDao: NotificationDao,
  private val sessionPreferences: SessionPreferences,
  private val supabaseBridge: SupabaseBridge,
) {
  val currentUserIdFlow: Flow<String?> = sessionPreferences.currentUserId

  @OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
  val currentProfileFlow: Flow<ProfileEntity?> =
    sessionPreferences.currentUserId.flatMapLatest { uid ->
      if (uid.isNullOrBlank()) flowOf(null) else profileDao.observeProfile(uid)
    }

  fun observePublicProfile(userId: String): Flow<ProfileEntity?> =
    profileDao.observeProfile(userId)

  suspend fun signInWithGoogleAccount(account: GoogleAccountInfo): Result<ProfileEntity> =
    runCatching {
      val cleanEmail = account.email.trim().lowercase()
      require(cleanEmail.isNotBlank()) { "Google account email is required" }

      var resolvedUserId: String? = null
      var supabaseToken: String? = null
      var refreshToken: String? = null
      var expiresAtEpochSec: Long? = null
      var resolvedSub = account.googleSub
      var resolvedName = account.displayName.trim().ifBlank { cleanEmail.substringBefore("@") }
      var resolvedAvatar = account.avatarUrl

      if (supabaseBridge.isConfigured) {
        require(account.idToken.isNotBlank()) { "Google ID token is required for Supabase sign-in" }
        val sbSession =
          supabaseBridge.signInWithGoogleIdToken(account.idToken, account.nonce).getOrThrow()
        resolvedUserId = sbSession.userId.takeIf { it.isNotBlank() }
        supabaseToken = sbSession.accessToken.takeIf { it.isNotBlank() }
        refreshToken = sbSession.refreshToken
        expiresAtEpochSec = sbSession.expiresAtEpochSec
        if (!sbSession.googleSub.isNullOrBlank()) resolvedSub = sbSession.googleSub
        if (sbSession.displayName.isNotBlank()) resolvedName = sbSession.displayName
        if (!sbSession.avatarUrl.isNullOrBlank()) resolvedAvatar = sbSession.avatarUrl
      }

      persistAndActivateGoogleProfile(
        googleSub = resolvedSub,
        email = cleanEmail,
        displayName = resolvedName,
        avatarUrl = resolvedAvatar,
        preferredUserId = resolvedUserId,
        supabaseToken = supabaseToken,
        refreshToken = refreshToken,
        expiresAtEpochSec = expiresAtEpochSec,
      )
    }

  suspend fun completeSupabaseOAuthSession(
    accessToken: String,
    refreshToken: String? = null,
    expiresAtEpochSec: Long? = null,
  ): Result<ProfileEntity> =
    runCatching {
      val sbSession = supabaseBridge.fetchUserFromAccessToken(accessToken).getOrThrow()
      val cleanEmail = sbSession.email.trim().lowercase()
      require(cleanEmail.isNotBlank()) { "Google account email missing from session" }

      persistAndActivateGoogleProfile(
        googleSub = sbSession.googleSub ?: sbSession.userId,
        email = cleanEmail,
        displayName = sbSession.displayName,
        avatarUrl = sbSession.avatarUrl,
        preferredUserId = sbSession.userId.takeIf { it.isNotBlank() },
        supabaseToken = sbSession.accessToken,
        refreshToken = refreshToken ?: sbSession.refreshToken,
        expiresAtEpochSec = expiresAtEpochSec ?: sbSession.expiresAtEpochSec,
      )
    }

  suspend fun completeSupabasePkceSession(
    authCode: String,
    codeVerifier: String,
  ): Result<ProfileEntity> =
    runCatching {
      val sbSession = supabaseBridge.exchangePkceCode(authCode, codeVerifier).getOrThrow()
      val cleanEmail = sbSession.email.trim().lowercase()
      require(cleanEmail.isNotBlank()) { "Google account email missing from session" }

      persistAndActivateGoogleProfile(
        googleSub = sbSession.googleSub ?: sbSession.userId,
        email = cleanEmail,
        displayName = sbSession.displayName,
        avatarUrl = sbSession.avatarUrl,
        preferredUserId = sbSession.userId.takeIf { it.isNotBlank() },
        supabaseToken = sbSession.accessToken,
        refreshToken = sbSession.refreshToken,
        expiresAtEpochSec = sbSession.expiresAtEpochSec,
      )
    }

  suspend fun restoreAndRefreshSessionIfNeeded(): Result<Unit> =
    runCatching {
      val uid = sessionPreferences.currentUserId.firstOrNull() ?: return@runCatching
      val localProfile = profileDao.getProfileById(uid)
      if (localProfile == null) {
        sessionPreferences.clearAuthSession()
        return@runCatching
      }
      if (!supabaseBridge.isConfigured) return@runCatching

      val nowSec = System.currentTimeMillis() / 1000L
      val expiresAt = sessionPreferences.getSupabaseTokenExpiresAt()
      val refreshToken = sessionPreferences.getSupabaseRefreshToken()
      val needsRefresh = localProfile.supabaseToken.isNullOrBlank() || expiresAt <= nowSec + 120L

      val activeSession =
        if (needsRefresh && !refreshToken.isNullOrBlank()) {
          val refreshed = supabaseBridge.refreshSession(refreshToken)
          val err = refreshed.exceptionOrNull()
          if (err is com.example.core.network.SupabaseHttpException && err.statusCode in listOf(400, 401)) {
            logoutUser(uid)
            return@runCatching
          }
          refreshed.getOrNull()
        } else {
          val token = localProfile.supabaseToken ?: return@runCatching
          val fetched = supabaseBridge.fetchUserFromAccessToken(token)
          val err = fetched.exceptionOrNull()
          if (err is com.example.core.network.SupabaseHttpException && err.statusCode == 401 && !refreshToken.isNullOrBlank()) {
            val refreshed = supabaseBridge.refreshSession(refreshToken)
            val refErr = refreshed.exceptionOrNull()
            if (refErr is com.example.core.network.SupabaseHttpException && refErr.statusCode in listOf(400, 401)) {
              logoutUser(uid)
              return@runCatching
            }
            refreshed.getOrNull()
          } else {
            fetched.getOrNull()
          }
        }

      if (activeSession != null && activeSession.accessToken.isNotBlank()) {
        val remoteProfile =
          supabaseBridge.fetchProfile(uid, activeSession.accessToken).getOrNull()
        val updated =
          localProfile.copy(
            googleId = activeSession.googleSub ?: localProfile.googleId,
            email = activeSession.email.trim().lowercase().ifBlank { localProfile.email },
            username = remoteProfile?.username?.takeIf { it.isNotBlank() } ?: localProfile.username,
            bio = remoteProfile?.bio ?: localProfile.bio,
            avatarUrl =
              activeSession.avatarUrl?.takeIf { it.isNotBlank() }
                ?: remoteProfile?.avatarUrl
                ?: localProfile.avatarUrl,
            role = remoteProfile?.role?.takeIf { it.isNotBlank() } ?: localProfile.role,
            supabaseToken = activeSession.accessToken,
            updatedAt = System.currentTimeMillis(),
          )
        profileDao.upsertProfile(updated)
        sessionPreferences.saveSupabaseTokens(
          refreshToken = activeSession.refreshToken ?: refreshToken,
          expiresAtEpochSec = activeSession.expiresAtEpochSec,
        )
      }
    }

  private suspend fun persistAndActivateGoogleProfile(
    googleSub: String,
    email: String,
    displayName: String,
    avatarUrl: String?,
    preferredUserId: String?,
    supabaseToken: String?,
    refreshToken: String?,
    expiresAtEpochSec: Long?,
  ): ProfileEntity {
    val remoteProfile =
      if (supabaseBridge.isConfigured && !preferredUserId.isNullOrBlank() && !supabaseToken.isNullOrBlank()) {
        supabaseBridge.fetchProfile(preferredUserId, supabaseToken).getOrNull()
      } else null

    val existingBySub = profileDao.getProfileByGoogleId(googleSub)
    val existingByEmail = profileDao.getProfileByEmail(email)
    val existingById = preferredUserId?.let { profileDao.getProfileById(it) }
    val existing = existingById ?: existingBySub ?: existingByEmail

    val now = System.currentTimeMillis()
    val finalId = preferredUserId ?: existing?.id ?: UUID.randomUUID().toString()

    // Avoid duplicate local rows if migrating from a pre-Supabase local profile ID to Supabase auth.uid
    listOfNotNull(existingBySub, existingByEmail)
      .distinctBy { it.id }
      .filter { it.id != finalId }
      .forEach { duplicate -> profileDao.deleteProfileById(duplicate.id) }

    val desiredName =
      remoteProfile?.username?.takeIf { it.isNotBlank() }
        ?: existing?.username?.takeIf { it.isNotBlank() }
        ?: resolveUniqueUsername(displayName, finalId)

    val isFirstLocalUser = existing == null && profileDao.countUsers() == 0
    val finalRole =
      remoteProfile?.role?.takeIf { it.isNotBlank() }
        ?: existing?.role
        ?: if (isFirstLocalUser && !supabaseBridge.isConfigured) UserRole.ADMIN.name else UserRole.USER.name

    val finalAvatar =
      avatarUrl?.takeIf { it.isNotBlank() }
        ?: remoteProfile?.avatarUrl?.takeIf { it.isNotBlank() }
        ?: existing?.avatarUrl

    val finalBio =
      remoteProfile?.bio?.takeIf { it.isNotBlank() }
        ?: existing?.bio
        ?: ""

    val profile =
      ProfileEntity(
        id = finalId,
        googleId = googleSub,
        username = desiredName,
        email = email,
        passwordHash = "",
        avatarUrl = finalAvatar,
        bio = finalBio,
        role = finalRole,
        preferredLanguage = existing?.preferredLanguage ?: "ar",
        supabaseToken = supabaseToken ?: existing?.supabaseToken,
        createdAt = existing?.createdAt ?: now,
        updatedAt = now,
      )

    profileDao.upsertProfile(profile)
    sessionPreferences.setCurrentUserId(profile.id)
    sessionPreferences.saveSupabaseTokens(refreshToken = refreshToken, expiresAtEpochSec = expiresAtEpochSec)

    if (supabaseBridge.isConfigured && !supabaseToken.isNullOrBlank()) {
      supabaseBridge.syncOwnProfile(
        userId = profile.id,
        googleSub = profile.googleId,
        username = profile.username,
        email = profile.email,
        avatarUrl = profile.avatarUrl,
        bio = profile.bio,
        remoteExists = remoteProfile != null,
        accessToken = supabaseToken,
      )
    }

    if (existing == null) {
      notificationDao.upsertNotification(
        NotificationEntity(
          id = UUID.randomUUID().toString(),
          userId = profile.id,
          title = "Welcome to ANIMORA",
          body = "Signed in with Google as ${profile.email}",
          isRead = false,
          createdAt = now,
        )
      )
    }
    return profile
  }

  private suspend fun resolveUniqueUsername(desired: String, currentUserId: String): String {
    val base = desired.trim().take(24).ifBlank { "animora_user" }
    val collision = profileDao.getProfileByUsername(base)
    if (collision == null || collision.id == currentUserId) return base
    return "${base}_${(100..999).random()}"
  }

  suspend fun logout() {
    val uid = sessionPreferences.currentUserId.firstOrNull()
    logoutUser(uid)
  }

  suspend fun logoutUser(userId: String?) {
    val token = userId?.let { profileDao.getProfileById(it)?.supabaseToken }
    if (!userId.isNullOrBlank()) {
      profileDao.clearSupabaseToken(userId)
    }
    sessionPreferences.clearAuthSession()
    if (!token.isNullOrBlank()) {
      supabaseBridge.signOut(token)
    }
  }

  suspend fun updateProfile(
    userId: String,
    username: String,
    bio: String,
    avatarUrl: String?,
  ): Result<Unit> =
    runCatching {
      val existing = profileDao.getProfileById(userId) ?: error("Profile not found")
      val cleanName = username.trim()
      require(cleanName.length in 3..30) { "Username must be 3–30 characters" }
      val collision = profileDao.getProfileByUsername(cleanName)
      if (collision != null && collision.id != userId) error("Username already taken")
      val updated =
        existing.copy(
          username = cleanName,
          bio = bio.trim().take(250),
          avatarUrl = avatarUrl ?: existing.avatarUrl,
          updatedAt = System.currentTimeMillis(),
        )
      profileDao.upsertProfile(updated)
      if (supabaseBridge.isConfigured && !existing.supabaseToken.isNullOrBlank()) {
        supabaseBridge.syncOwnProfile(
          userId = updated.id,
          googleSub = updated.googleId,
          username = updated.username,
          email = updated.email,
          avatarUrl = updated.avatarUrl,
          bio = updated.bio,
          remoteExists = true,
          accessToken = existing.supabaseToken,
        )
      }
    }

  suspend fun hasAnyAdmin(): Boolean = profileDao.countAdmins() > 0

  suspend fun claimFirstAdmin(userId: String): Result<Unit> =
    runCatching {
      if (profileDao.countAdmins() > 0) {
        throw SecurityException("Primary admin already exists")
      }
      profileDao.getProfileById(userId) ?: error("User not found")
      profileDao.updateRole(userId, UserRole.ADMIN.name)
    }

  fun observeNotifications(userId: String): Flow<List<NotificationEntity>> =
    notificationDao.observeNotifications(userId)

  fun observeUnreadNotificationsCount(userId: String): Flow<Int> =
    notificationDao.observeUnreadCount(userId)

  suspend fun markNotificationsRead(userId: String) {
    notificationDao.markAllRead(userId)
  }

  fun observeIsFavorite(userId: String, animeId: Long): Flow<Boolean> =
    userActivityDao.observeIsFavorite(userId, animeId)

  fun observeWatchlistEntry(userId: String, animeId: Long): Flow<WatchlistStatus?> =
    userActivityDao.observeWatchlistEntry(userId, animeId).map { entry ->
      entry?.let { raw ->
        WatchlistStatus.entries.firstOrNull { it.name == raw.status }
      }
    }

  fun observeRating(userId: String, animeId: Long): Flow<Int?> =
    userActivityDao.observeRating(userId, animeId).map { it?.score }

  fun observeAnimeProgress(userId: String, animeId: Long): Flow<List<WatchProgressEntity>> =
    userActivityDao.observeAnimeProgress(userId, animeId)

  fun observeContinueWatching(userId: String): Flow<List<ContinueWatchingItem>> =
    combine(userActivityDao.observeWatchProgress(userId), animeDao.observeAllAnime()) {
      progressList,
      animeList ->
      val animeMap = animeList.associateBy { it.id }
      progressList
        .filter { !it.completed && it.positionMs > 0L }
        .distinctBy { it.animeId }
        .mapNotNull { progress ->
          val anime = animeMap[progress.animeId]?.toSummary() ?: return@mapNotNull null
          ContinueWatchingItem(
            anime = anime,
            seasonNumber = progress.seasonNumber,
            episodeNumber = progress.episodeNumber,
            positionMs = progress.positionMs,
            durationMs = progress.durationMs,
            updatedAt = progress.updatedAt,
          )
        }
        .take(15)
    }

  fun observeFavoritesWithAnime(userId: String): Flow<List<AnimeSummary>> =
    combine(userActivityDao.observeFavorites(userId), animeDao.observeAllAnime()) { favs, anime ->
      val animeMap = anime.associateBy { it.id }
      favs.mapNotNull { animeMap[it.animeId]?.toSummary() }
    }

  fun observeWatchlistWithAnime(userId: String): Flow<List<WatchlistAnimeItem>> =
    combine(userActivityDao.observeWatchlist(userId), animeDao.observeAllAnime()) { list, anime ->
      val animeMap = anime.associateBy { it.id }
      list.mapNotNull { entry ->
        val summary = animeMap[entry.animeId]?.toSummary() ?: return@mapNotNull null
        val status =
          WatchlistStatus.entries.firstOrNull { it.name == entry.status }
            ?: WatchlistStatus.PLAN_TO_WATCH
        WatchlistAnimeItem(summary, status, entry.updatedAt)
      }
    }

  fun observeWatchHistoryWithAnime(userId: String): Flow<List<WatchHistoryAnimeItem>> =
    combine(userActivityDao.observeWatchHistory(userId), animeDao.observeAllAnime()) {
      history,
      anime ->
      val animeMap = anime.associateBy { it.id }
      history.mapNotNull { entry ->
        val summary = animeMap[entry.animeId]?.toSummary() ?: return@mapNotNull null
        WatchHistoryAnimeItem(summary, entry.seasonNumber, entry.episodeNumber, entry.watchedAt)
      }
    }

  suspend fun toggleFavorite(userId: String, animeId: Long, currentlyFavorite: Boolean) {
    if (currentlyFavorite) {
      userActivityDao.removeFavorite(userId, animeId)
    } else {
      userActivityDao.addFavorite(FavoriteEntity(userId = userId, animeId = animeId))
      syncRowIfConnected(userId, "favorites") {
        put("user_id", userId)
        put("anime_id", animeId)
      }
    }
  }

  suspend fun setWatchlistStatus(userId: String, animeId: Long, status: WatchlistStatus?) {
    if (status == null) {
      userActivityDao.removeWatchlist(userId, animeId)
    } else {
      userActivityDao.upsertWatchlist(
        WatchlistEntity(userId = userId, animeId = animeId, status = status.name)
      )
      syncRowIfConnected(userId, "watchlist") {
        put("user_id", userId)
        put("anime_id", animeId)
        put("status", status.name)
      }
    }
  }

  suspend fun removeWatchHistoryItem(
    userId: String,
    animeId: Long,
    seasonNumber: Int,
    episodeNumber: Int,
  ) {
    userActivityDao.deleteHistoryItem(userId, animeId, seasonNumber, episodeNumber)
  }

  suspend fun rateAnime(userId: String, animeId: Long, score: Int) {
    val bounded = score.coerceIn(1, 10)
    userActivityDao.upsertRating(RatingEntity(userId = userId, animeId = animeId, score = bounded))
    syncRowIfConnected(userId, "ratings") {
      put("user_id", userId)
      put("anime_id", animeId)
      put("score", bounded)
    }
  }

  suspend fun saveWatchProgress(
    userId: String,
    animeId: Long,
    seasonNumber: Int,
    episodeNumber: Int,
    positionMs: Long,
    durationMs: Long,
    markCompleted: Boolean = false,
  ) {
    val isCompleted =
      markCompleted || (durationMs > 0L && positionMs.toFloat() / durationMs.toFloat() >= 0.90f)
    val now = System.currentTimeMillis()
    val id = "${userId}_${animeId}_${seasonNumber}_$episodeNumber"
    val safePos = positionMs.coerceAtLeast(0L)
    val safeDur = durationMs.coerceAtLeast(0L)
    userActivityDao.upsertProgress(
      WatchProgressEntity(
        id = id,
        userId = userId,
        animeId = animeId,
        seasonNumber = seasonNumber,
        episodeNumber = episodeNumber,
        positionMs = safePos,
        durationMs = safeDur,
        completed = isCompleted,
        updatedAt = now,
      )
    )
    userActivityDao.upsertHistory(
      WatchHistoryEntity(
        id = id,
        userId = userId,
        animeId = animeId,
        seasonNumber = seasonNumber,
        episodeNumber = episodeNumber,
        watchedAt = now,
      )
    )
    syncRowIfConnected(userId, "watch_progress") {
      put("id", id)
      put("user_id", userId)
      put("anime_id", animeId)
      put("season_number", seasonNumber)
      put("episode_number", episodeNumber)
      put("position_ms", safePos)
      put("duration_ms", safeDur)
      put("completed", isCompleted)
    }
  }

  suspend fun getSavedPositionMs(
    userId: String,
    animeId: Long,
    seasonNumber: Int,
    episodeNumber: Int,
  ): Long =
    userActivityDao.getEpisodeProgress(userId, animeId, seasonNumber, episodeNumber)?.positionMs ?: 0L

  private suspend fun syncRowIfConnected(
    userId: String,
    table: String,
    builder: JSONObject.() -> Unit,
  ) {
    if (!supabaseBridge.isConfigured) return
    val token = profileDao.getProfileById(userId)?.supabaseToken ?: return
    supabaseBridge.upsertTableRow(table, JSONObject().apply(builder), token)
  }
}
