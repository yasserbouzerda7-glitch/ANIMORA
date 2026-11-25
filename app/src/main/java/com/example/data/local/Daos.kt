package com.example.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface ProfileDao {
  @Query("SELECT * FROM profiles WHERE id = :id LIMIT 1")
  fun observeProfile(id: String): Flow<ProfileEntity?>

  @Query("SELECT * FROM profiles WHERE id = :id LIMIT 1")
  suspend fun getProfileById(id: String): ProfileEntity?

  @Query("SELECT * FROM profiles WHERE googleId = :googleId LIMIT 1")
  suspend fun getProfileByGoogleId(googleId: String): ProfileEntity?

  @Query("SELECT * FROM profiles WHERE LOWER(email) = LOWER(:email) LIMIT 1")
  suspend fun getProfileByEmail(email: String): ProfileEntity?

  @Query("SELECT * FROM profiles WHERE LOWER(username) = LOWER(:username) LIMIT 1")
  suspend fun getProfileByUsername(username: String): ProfileEntity?

  @Query("SELECT * FROM profiles ORDER BY createdAt DESC")
  fun observeAllProfiles(): Flow<List<ProfileEntity>>

  @Query("SELECT COUNT(*) FROM profiles WHERE role = 'ADMIN'")
  suspend fun countAdmins(): Int

  @Query("SELECT COUNT(*) FROM profiles")
  suspend fun countUsers(): Int

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun upsertProfile(profile: ProfileEntity)

  @Query("UPDATE profiles SET role = :role, updatedAt = :updatedAt WHERE id = :userId")
  suspend fun updateRole(userId: String, role: String, updatedAt: Long = System.currentTimeMillis())

  @Query("UPDATE profiles SET passwordHash = :hash, updatedAt = :updatedAt WHERE id = :userId")
  suspend fun updatePasswordHash(
    userId: String,
    hash: String,
    updatedAt: Long = System.currentTimeMillis(),
  )

  @Query("UPDATE profiles SET supabaseToken = NULL, updatedAt = :updatedAt WHERE id = :userId")
  suspend fun clearSupabaseToken(userId: String, updatedAt: Long = System.currentTimeMillis())

  @Query("DELETE FROM profiles WHERE id = :userId")
  suspend fun deleteProfileById(userId: String)
}

@Dao
interface AnimeDao {
  @Query("SELECT * FROM anime ORDER BY popularity DESC")
  fun observeAllAnime(): Flow<List<AnimeEntity>>

  @Query("SELECT * FROM anime WHERE isFeatured = 1 ORDER BY popularity DESC")
  fun observeFeaturedAnime(): Flow<List<AnimeEntity>>

  @Query("SELECT * FROM anime WHERE id = :animeId LIMIT 1")
  fun observeAnime(animeId: Long): Flow<AnimeEntity?>

  @Query("SELECT * FROM anime WHERE id = :animeId LIMIT 1")
  suspend fun getAnimeById(animeId: Long): AnimeEntity?

  @Query("SELECT * FROM anime WHERE id IN (:ids)")
  suspend fun getAnimeByIds(ids: List<Long>): List<AnimeEntity>

  @Query("SELECT COUNT(*) FROM anime")
  suspend fun countAnime(): Int

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun upsertAnimeList(items: List<AnimeEntity>)

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun upsertAnime(item: AnimeEntity)

  @Query("UPDATE anime SET isFeatured = :featured, updatedAt = :updatedAt WHERE id = :animeId")
  suspend fun setFeatured(
    animeId: Long,
    featured: Boolean,
    updatedAt: Long = System.currentTimeMillis(),
  )

  @Query(
    """
    SELECT * FROM anime
    WHERE titleRomaji LIKE '%' || :query || '%'
       OR IFNULL(titleEnglish, '') LIKE '%' || :query || '%'
       OR IFNULL(titleNative, '') LIKE '%' || :query || '%'
    ORDER BY popularity DESC
    LIMIT 60
  """
  )
  suspend fun searchCached(query: String): List<AnimeEntity>
}

@Dao
interface SeasonAndEpisodeDao {
  @Query("SELECT * FROM anime_seasons WHERE animeId = :animeId ORDER BY sortOrder ASC")
  fun observeSeasons(animeId: Long): Flow<List<AnimeSeasonEntity>>

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun upsertSeasons(seasons: List<AnimeSeasonEntity>)

  @Query(
    "SELECT * FROM episodes WHERE animeId = :animeId ORDER BY seasonNumber ASC, episodeNumber ASC"
  )
  fun observeEpisodes(animeId: Long): Flow<List<EpisodeEntity>>

  @Query(
    "SELECT * FROM episodes WHERE animeId = :animeId ORDER BY seasonNumber ASC, episodeNumber ASC"
  )
  suspend fun getEpisodes(animeId: Long): List<EpisodeEntity>

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun upsertEpisodes(episodes: List<EpisodeEntity>)

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun upsertEpisode(episode: EpisodeEntity)

  @Query("DELETE FROM episodes WHERE id = :episodeId")
  suspend fun deleteEpisode(episodeId: String)
}

@Dao
interface VideoSourceDao {
  @Query(
    """
    SELECT * FROM video_sources
    WHERE animeId = :animeId AND seasonNumber = :seasonNumber AND episodeNumber = :episodeNumber
    ORDER BY isPrimary DESC, priorityOrder ASC, createdAt DESC
  """
  )
  fun observeSourcesForEpisode(
    animeId: Long,
    seasonNumber: Int,
    episodeNumber: Int,
  ): Flow<List<VideoSourceEntity>>

  @Query("SELECT * FROM video_sources WHERE animeId = :animeId ORDER BY seasonNumber ASC, episodeNumber ASC, isPrimary DESC, priorityOrder ASC")
  fun observeSourcesForAnime(animeId: Long): Flow<List<VideoSourceEntity>>

  @Query("SELECT * FROM video_sources ORDER BY updatedAt DESC")
  fun observeAllSources(): Flow<List<VideoSourceEntity>>

  @Query("SELECT COUNT(*) FROM video_sources")
  suspend fun countSources(): Int

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun upsertSource(source: VideoSourceEntity)

  @Query(
    "UPDATE video_sources SET isPrimary = 0 WHERE animeId = :animeId AND seasonNumber = :seasonNumber AND episodeNumber = :episodeNumber"
  )
  suspend fun clearPrimaryForEpisode(animeId: Long, seasonNumber: Int, episodeNumber: Int)

  @Query("UPDATE video_sources SET isPrimary = 1, updatedAt = :updatedAt WHERE id = :sourceId")
  suspend fun setPrimary(sourceId: String, updatedAt: Long = System.currentTimeMillis())

  @Query("DELETE FROM video_sources WHERE id = :sourceId")
  suspend fun deleteSource(sourceId: String)
}

@Dao
interface UserActivityDao {
  @Query("SELECT * FROM watch_progress WHERE userId = :userId ORDER BY updatedAt DESC")
  fun observeWatchProgress(userId: String): Flow<List<WatchProgressEntity>>

  @Query(
    "SELECT * FROM watch_progress WHERE userId = :userId AND animeId = :animeId ORDER BY seasonNumber ASC, episodeNumber ASC"
  )
  fun observeAnimeProgress(userId: String, animeId: Long): Flow<List<WatchProgressEntity>>

  @Query(
    "SELECT * FROM watch_progress WHERE userId = :userId AND animeId = :animeId AND seasonNumber = :seasonNumber AND episodeNumber = :episodeNumber LIMIT 1"
  )
  suspend fun getEpisodeProgress(
    userId: String,
    animeId: Long,
    seasonNumber: Int,
    episodeNumber: Int,
  ): WatchProgressEntity?

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun upsertProgress(progress: WatchProgressEntity)

  @Query("SELECT * FROM watch_history WHERE userId = :userId ORDER BY watchedAt DESC")
  fun observeWatchHistory(userId: String): Flow<List<WatchHistoryEntity>>

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun upsertHistory(history: WatchHistoryEntity)

  @Query("DELETE FROM watch_history WHERE userId = :userId AND animeId = :animeId AND seasonNumber = :seasonNumber AND episodeNumber = :episodeNumber")
  suspend fun deleteHistoryItem(userId: String, animeId: Long, seasonNumber: Int, episodeNumber: Int)

  @Query("SELECT * FROM favorites WHERE userId = :userId ORDER BY createdAt DESC")
  fun observeFavorites(userId: String): Flow<List<FavoriteEntity>>

  @Query("SELECT EXISTS(SELECT 1 FROM favorites WHERE userId = :userId AND animeId = :animeId)")
  fun observeIsFavorite(userId: String, animeId: Long): Flow<Boolean>

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun addFavorite(favorite: FavoriteEntity)

  @Query("DELETE FROM favorites WHERE userId = :userId AND animeId = :animeId")
  suspend fun removeFavorite(userId: String, animeId: Long)

  @Query("SELECT * FROM watchlist WHERE userId = :userId ORDER BY updatedAt DESC")
  fun observeWatchlist(userId: String): Flow<List<WatchlistEntity>>

  @Query("SELECT * FROM watchlist WHERE userId = :userId AND animeId = :animeId LIMIT 1")
  fun observeWatchlistEntry(userId: String, animeId: Long): Flow<WatchlistEntity?>

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun upsertWatchlist(entry: WatchlistEntity)

  @Query("DELETE FROM watchlist WHERE userId = :userId AND animeId = :animeId")
  suspend fun removeWatchlist(userId: String, animeId: Long)

  @Query("SELECT * FROM ratings WHERE userId = :userId")
  fun observeUserRatings(userId: String): Flow<List<RatingEntity>>

  @Query("SELECT * FROM ratings WHERE userId = :userId AND animeId = :animeId LIMIT 1")
  fun observeRating(userId: String, animeId: Long): Flow<RatingEntity?>

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun upsertRating(rating: RatingEntity)
}

@Dao
interface CommunityDao {
  @Query(
    """
    SELECT * FROM comments
    WHERE animeId = :animeId AND (:episodeNumber IS NULL OR episodeNumber = :episodeNumber)
    ORDER BY createdAt DESC
  """
  )
  fun observeComments(animeId: Long, episodeNumber: Int?): Flow<List<CommentEntity>>

  @Query("SELECT * FROM comments ORDER BY createdAt DESC LIMIT 150")
  fun observeRecentComments(): Flow<List<CommentEntity>>

  @Query("SELECT * FROM comments WHERE id = :commentId LIMIT 1")
  suspend fun getCommentById(commentId: String): CommentEntity?

  @Query("SELECT COUNT(*) FROM comments")
  suspend fun countComments(): Int

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun upsertComment(comment: CommentEntity)

  @Query("DELETE FROM comments WHERE id = :commentId OR parentCommentId = :commentId")
  suspend fun deleteComment(commentId: String)

  @Query("SELECT * FROM reports ORDER BY createdAt DESC")
  fun observeAllReports(): Flow<List<ReportEntity>>

  @Query("SELECT COUNT(*) FROM reports WHERE status = 'OPEN'")
  suspend fun countOpenReports(): Int

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun upsertReport(report: ReportEntity)

  @Query("UPDATE reports SET status = :status WHERE id = :reportId")
  suspend fun updateReportStatus(reportId: String, status: String)
}

@Dao
interface AppSettingsDao {
  @Query("SELECT * FROM app_settings ORDER BY key ASC")
  fun observeAllSettings(): Flow<List<AppSettingsEntity>>

  @Query("SELECT value FROM app_settings WHERE key = :key LIMIT 1")
  suspend fun getSetting(key: String): String?

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun upsertSetting(setting: AppSettingsEntity)
}

@Dao
interface NotificationDao {
  @Query("SELECT * FROM notifications WHERE userId = :userId OR userId = 'GLOBAL' ORDER BY createdAt DESC LIMIT 50")
  fun observeNotifications(userId: String): Flow<List<NotificationEntity>>

  @Query("SELECT COUNT(*) FROM notifications WHERE (userId = :userId OR userId = 'GLOBAL') AND isRead = 0")
  fun observeUnreadCount(userId: String): Flow<Int>

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun upsertNotification(notification: NotificationEntity)

  @Query("UPDATE notifications SET isRead = 1 WHERE userId = :userId OR userId = 'GLOBAL'")
  suspend fun markAllRead(userId: String)
}
