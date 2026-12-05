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

  @Query("UPDATE profiles SET accountStatus = :status, updatedAt = :updatedAt WHERE id = :userId")
  suspend fun updateAccountStatus(
    userId: String,
    status: String,
    updatedAt: Long = System.currentTimeMillis(),
  )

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

  @Query("SELECT * FROM anime ORDER BY popularity DESC")
  suspend fun getAllAnimeOnce(): List<AnimeEntity>

  @Query("SELECT * FROM anime WHERE isFeatured = 1 ORDER BY popularity DESC")
  fun observeFeaturedAnime(): Flow<List<AnimeEntity>>

  @Query("SELECT * FROM anime WHERE id = :animeId LIMIT 1")
  fun observeAnime(animeId: Long): Flow<AnimeEntity?>

  @Query("SELECT * FROM anime WHERE id = :animeId LIMIT 1")
  suspend fun getAnimeById(animeId: Long): AnimeEntity?

  @Query("SELECT * FROM anime WHERE id IN (:ids)")
  suspend fun getAnimeByIds(ids: List<Long>): List<AnimeEntity>

  @Query("SELECT * FROM anime WHERE malId = :malId LIMIT 1")
  suspend fun getAnimeByMalId(malId: Long): AnimeEntity?

  @Query("SELECT * FROM anime ORDER BY popularity DESC LIMIT :limit")
  suspend fun getTopAnimeLimited(limit: Int): List<AnimeEntity>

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

  @Query("DELETE FROM anime WHERE id = :animeId")
  suspend fun deleteAnimeById(animeId: Long)

  @Query(
    """
    SELECT * FROM anime
    WHERE titleRomaji LIKE '%' || :query || '%'
       OR IFNULL(titleEnglish, '') LIKE '%' || :query || '%'
       OR IFNULL(titleNative, '') LIKE '%' || :query || '%'
       OR genresCsv LIKE '%' || :query || '%'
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

  @Query("SELECT * FROM anime_seasons WHERE animeId = :animeId ORDER BY sortOrder ASC")
  suspend fun getSeasons(animeId: Long): List<AnimeSeasonEntity>

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun upsertSeasons(seasons: List<AnimeSeasonEntity>)

  @Query("DELETE FROM anime_seasons WHERE animeId = :animeId")
  suspend fun deleteRelatedSeasonsForAnime(animeId: Long)

  @Query("SELECT * FROM managed_seasons WHERE animeId = :animeId ORDER BY seasonNumber ASC")
  fun observeManagedSeasons(animeId: Long): Flow<List<ManagedSeasonEntity>>

  @Query("SELECT * FROM managed_seasons ORDER BY animeId ASC, seasonNumber ASC")
  fun observeAllManagedSeasons(): Flow<List<ManagedSeasonEntity>>

  @Query("SELECT * FROM managed_seasons WHERE animeId = :animeId ORDER BY seasonNumber ASC")
  suspend fun getManagedSeasons(animeId: Long): List<ManagedSeasonEntity>

  @Query("SELECT * FROM managed_seasons WHERE animeId = :animeId AND seasonNumber = :seasonNumber LIMIT 1")
  suspend fun getManagedSeason(animeId: Long, seasonNumber: Int): ManagedSeasonEntity?

  @Query("SELECT COUNT(*) FROM managed_seasons")
  suspend fun countManagedSeasons(): Int

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun upsertManagedSeason(season: ManagedSeasonEntity)

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun upsertManagedSeasons(seasons: List<ManagedSeasonEntity>)

  @Query("DELETE FROM managed_seasons WHERE id = :seasonId")
  suspend fun deleteManagedSeason(seasonId: String)

  @Query("DELETE FROM managed_seasons WHERE animeId = :animeId")
  suspend fun deleteManagedSeasonsForAnime(animeId: Long)

  @Query(
    "SELECT * FROM episodes WHERE animeId = :animeId ORDER BY seasonNumber ASC, episodeNumber ASC"
  )
  fun observeEpisodes(animeId: Long): Flow<List<EpisodeEntity>>

  @Query("SELECT * FROM episodes ORDER BY animeId ASC, seasonNumber ASC, episodeNumber ASC")
  fun observeAllEpisodes(): Flow<List<EpisodeEntity>>

  @Query("SELECT COUNT(*) FROM episodes")
  suspend fun countEpisodes(): Int

  @Query(
    "SELECT * FROM episodes WHERE animeId = :animeId ORDER BY seasonNumber ASC, episodeNumber ASC"
  )
  suspend fun getEpisodes(animeId: Long): List<EpisodeEntity>

  @Query(
    "SELECT * FROM episodes WHERE animeId = :animeId AND seasonNumber = :seasonNumber ORDER BY episodeNumber ASC"
  )
  suspend fun getEpisodesForSeason(animeId: Long, seasonNumber: Int): List<EpisodeEntity>

  @Query(
    "SELECT * FROM episodes WHERE animeId = :animeId AND seasonNumber = :seasonNumber AND episodeNumber = :episodeNumber LIMIT 1"
  )
  suspend fun getEpisode(
    animeId: Long,
    seasonNumber: Int,
    episodeNumber: Int,
  ): EpisodeEntity?

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun upsertEpisodes(episodes: List<EpisodeEntity>)

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun upsertEpisode(episode: EpisodeEntity)

  @Query("DELETE FROM episodes WHERE id = :episodeId")
  suspend fun deleteEpisode(episodeId: String)

  @Query("DELETE FROM episodes WHERE animeId = :animeId AND seasonNumber = :seasonNumber")
  suspend fun deleteEpisodesForSeason(animeId: Long, seasonNumber: Int)

  @Query("DELETE FROM episodes WHERE animeId = :animeId")
  suspend fun deleteEpisodesForAnime(animeId: Long)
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

  @Query(
    """
    SELECT * FROM video_sources
    WHERE animeId = :animeId AND seasonNumber = :seasonNumber AND episodeNumber = :episodeNumber
    ORDER BY isPrimary DESC, priorityOrder ASC, createdAt DESC
  """
  )
  suspend fun getSourcesForEpisode(
    animeId: Long,
    seasonNumber: Int,
    episodeNumber: Int,
  ): List<VideoSourceEntity>

  @Query(
    "SELECT * FROM video_sources WHERE animeId = :animeId ORDER BY seasonNumber ASC, episodeNumber ASC, isPrimary DESC, priorityOrder ASC"
  )
  fun observeSourcesForAnime(animeId: Long): Flow<List<VideoSourceEntity>>

  @Query("SELECT * FROM video_sources WHERE id = :sourceId LIMIT 1")
  suspend fun getSourceById(sourceId: String): VideoSourceEntity?

  @Query("SELECT * FROM video_sources ORDER BY updatedAt DESC")
  fun observeAllSources(): Flow<List<VideoSourceEntity>>

  @Query("SELECT * FROM video_sources ORDER BY updatedAt DESC")
  suspend fun getAllSourcesOnce(): List<VideoSourceEntity>

  @Query("SELECT DISTINCT animeId FROM video_sources WHERE status IN ('ACTIVE', 'AVAILABLE')")
  fun observePlayableAnimeIds(): Flow<List<Long>>

  @Query("SELECT COUNT(*) FROM video_sources")
  suspend fun countSources(): Int

  @Query("SELECT COUNT(*) FROM video_sources WHERE status IN ('ACTIVE', 'AVAILABLE')")
  suspend fun countActiveSources(): Int

  @Query("SELECT COUNT(*) FROM video_sources WHERE status IN ('BROKEN', 'DISABLED', 'TEMPORARILY_UNAVAILABLE', 'EXPIRED')")
  suspend fun countInactiveOrBrokenSources(): Int

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun upsertSource(source: VideoSourceEntity)

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun upsertSources(sources: List<VideoSourceEntity>)

  @Query(
    "UPDATE video_sources SET isPrimary = 0 WHERE animeId = :animeId AND seasonNumber = :seasonNumber AND episodeNumber = :episodeNumber"
  )
  suspend fun clearPrimaryForEpisode(animeId: Long, seasonNumber: Int, episodeNumber: Int)

  @Query("UPDATE video_sources SET isPrimary = 1, updatedAt = :updatedAt WHERE id = :sourceId")
  suspend fun setPrimary(sourceId: String, updatedAt: Long = System.currentTimeMillis())

  @Query("UPDATE video_sources SET priorityOrder = :priorityOrder, updatedAt = :updatedAt WHERE id = :sourceId")
  suspend fun updatePriority(sourceId: String, priorityOrder: Int, updatedAt: Long = System.currentTimeMillis())

  @Query(
    "UPDATE video_sources SET status = :status, lastError = :lastError, lastVerifiedAt = :verifiedAt, updatedAt = :updatedAt WHERE id = :sourceId"
  )
  suspend fun updateSourceHealth(
    sourceId: String,
    status: String,
    lastError: String?,
    verifiedAt: Long?,
    updatedAt: Long = System.currentTimeMillis(),
  )

  @Query("DELETE FROM video_sources WHERE id = :sourceId")
  suspend fun deleteSource(sourceId: String)

  @Query("DELETE FROM video_sources WHERE animeId = :animeId AND seasonNumber = :seasonNumber")
  suspend fun deleteSourcesForSeason(animeId: Long, seasonNumber: Int)

  @Query("DELETE FROM video_sources WHERE animeId = :animeId")
  suspend fun deleteSourcesForAnime(animeId: Long)
}

@Dao
interface UserActivityDao {
  @Query("SELECT * FROM watch_progress WHERE userId = :userId ORDER BY updatedAt DESC")
  fun observeWatchProgress(userId: String): Flow<List<WatchProgressEntity>>

  @Query("SELECT * FROM watch_progress WHERE userId = :userId")
  suspend fun getAllProgressOnce(userId: String): List<WatchProgressEntity>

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

  @Query(
    "DELETE FROM watch_history WHERE userId = :userId AND animeId = :animeId AND seasonNumber = :seasonNumber AND episodeNumber = :episodeNumber"
  )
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

  @Query("SELECT MAX(createdAt) FROM comments WHERE userId = :userId")
  suspend fun getLastCommentTimestamp(userId: String): Long?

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
  @Query(
    "SELECT * FROM notifications WHERE userId = :userId OR userId = 'GLOBAL' ORDER BY createdAt DESC LIMIT 80"
  )
  fun observeNotifications(userId: String): Flow<List<NotificationEntity>>

  @Query(
    "SELECT COUNT(*) FROM notifications WHERE (userId = :userId OR userId = 'GLOBAL') AND isRead = 0"
  )
  fun observeUnreadCount(userId: String): Flow<Int>

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun upsertNotification(notification: NotificationEntity)

  @Query("UPDATE notifications SET isRead = 1 WHERE userId = :userId OR userId = 'GLOBAL'")
  suspend fun markAllRead(userId: String)

  @Query("DELETE FROM notifications WHERE id = :notificationId")
  suspend fun deleteNotification(notificationId: String)
}

@Dao
interface DownloadDao {
  @Query("SELECT * FROM downloads ORDER BY createdAt DESC")
  fun observeAllDownloads(): Flow<List<DownloadEntity>>

  @Query("SELECT * FROM downloads ORDER BY createdAt DESC")
  suspend fun getAllDownloadsOnce(): List<DownloadEntity>

  @Query("SELECT * FROM downloads WHERE id = :id LIMIT 1")
  suspend fun getDownloadById(id: String): DownloadEntity?

  @Query(
    "SELECT * FROM downloads WHERE animeId = :animeId AND seasonNumber = :seasonNumber AND episodeNumber = :episodeNumber LIMIT 1"
  )
  suspend fun getDownloadForEpisode(
    animeId: Long,
    seasonNumber: Int,
    episodeNumber: Int,
  ): DownloadEntity?

  @Query("SELECT * FROM downloads WHERE animeId = :animeId")
  fun observeDownloadsForAnime(animeId: Long): Flow<List<DownloadEntity>>

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun upsertDownload(download: DownloadEntity)

  @Query(
    "UPDATE downloads SET status = :status, downloadedBytes = :downloadedBytes, totalBytes = :totalBytes, speedBytesPerSec = :speedBps, etaSeconds = :etaSec, errorMessage = :errorMessage, updatedAt = :updatedAt WHERE id = :id"
  )
  suspend fun updateProgress(
    id: String,
    status: String,
    downloadedBytes: Long,
    totalBytes: Long,
    speedBps: Long,
    etaSec: Long,
    errorMessage: String?,
    updatedAt: Long = System.currentTimeMillis(),
  )

  @Query("DELETE FROM downloads WHERE id = :id")
  suspend fun deleteDownload(id: String)

  @Query("DELETE FROM downloads WHERE status = 'COMPLETED'")
  suspend fun deleteCompleted()

  @Query("DELETE FROM downloads")
  suspend fun deleteAll()
}

@Dao
interface SearchHistoryDao {
  @Query("SELECT * FROM search_history ORDER BY searchedAt DESC LIMIT 15")
  fun observeHistory(): Flow<List<SearchHistoryEntity>>

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun upsertQuery(entry: SearchHistoryEntity)

  @Query("DELETE FROM search_history WHERE query = :query")
  suspend fun deleteQuery(query: String)

  @Query("DELETE FROM search_history")
  suspend fun clearAll()
}

@Dao
interface FollowedAnimeDao {
  @Query("SELECT * FROM followed_anime WHERE userId = :userId ORDER BY createdAt DESC")
  fun observeFollowed(userId: String): Flow<List<FollowedAnimeEntity>>

  @Query("SELECT EXISTS(SELECT 1 FROM followed_anime WHERE userId = :userId AND animeId = :animeId)")
  fun observeIsFollowed(userId: String, animeId: Long): Flow<Boolean>

  @Query("SELECT * FROM followed_anime WHERE userId = :userId AND animeId = :animeId LIMIT 1")
  suspend fun getFollowed(userId: String, animeId: Long): FollowedAnimeEntity?

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun upsertFollowed(entry: FollowedAnimeEntity)

  @Query("DELETE FROM followed_anime WHERE userId = :userId AND animeId = :animeId")
  suspend fun removeFollowed(userId: String, animeId: Long)
}

@Dao
interface SyncLogDao {
  @Query("SELECT * FROM sync_logs ORDER BY createdAt DESC LIMIT 50")
  fun observeSyncLogs(): Flow<List<SyncLogEntity>>

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun insertLog(log: SyncLogEntity)
}

@Dao
interface AuditLogDao {
  @Query("SELECT * FROM audit_logs ORDER BY createdAt DESC LIMIT 100")
  fun observeAuditLogs(): Flow<List<AuditLogEntity>>

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun insertLog(log: AuditLogEntity)
}

@Dao
interface AnimeDetailCacheDao {
  @Query("SELECT * FROM anime_detail_cache WHERE animeId = :animeId LIMIT 1")
  suspend fun getDetailCache(animeId: Long): AnimeDetailCacheEntity?

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun upsertDetailCache(cache: AnimeDetailCacheEntity)
}

@Dao
interface SourceHealthDao {
  @Query("SELECT * FROM source_health_statuses ORDER BY updatedAt DESC")
  fun observeAllStatuses(): Flow<List<SourceHealthStatusEntity>>

  @Query("SELECT * FROM source_health_statuses WHERE animeId = :animeId ORDER BY seasonNumber ASC, episodeNumber ASC")
  fun observeStatusesForAnime(animeId: Long): Flow<List<SourceHealthStatusEntity>>

  @Query("SELECT * FROM source_health_statuses WHERE sourceId = :sourceId LIMIT 1")
  suspend fun getStatusBySourceId(sourceId: String): SourceHealthStatusEntity?

  @Query("SELECT * FROM source_health_statuses ORDER BY updatedAt DESC")
  suspend fun getAllStatusesOnce(): List<SourceHealthStatusEntity>

  @Query(
    "SELECT COUNT(*) FROM source_health_statuses WHERE healthState IN ('FAILED', 'TIMED_OUT', 'UNSUPPORTED', 'TEMPORARILY_UNAVAILABLE')"
  )
  suspend fun countFailingStatuses(): Int

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun upsertStatus(status: SourceHealthStatusEntity)

  @Query("DELETE FROM source_health_statuses WHERE sourceId = :sourceId")
  suspend fun deleteStatus(sourceId: String)

  @Query("DELETE FROM source_health_statuses WHERE animeId = :animeId")
  suspend fun deleteStatusesForAnime(animeId: Long)
}

@Dao
interface EpisodeIssueReportDao {
  @Query("SELECT * FROM episode_issue_reports ORDER BY createdAt DESC")
  fun observeAllReports(): Flow<List<EpisodeIssueReportEntity>>

  @Query("SELECT * FROM episode_issue_reports ORDER BY createdAt DESC")
  suspend fun getAllReportsOnce(): List<EpisodeIssueReportEntity>

  @Query("SELECT COUNT(*) FROM episode_issue_reports WHERE status = 'OPEN'")
  fun observeOpenReportsCount(): Flow<Int>

  @Query("SELECT COUNT(*) FROM episode_issue_reports WHERE status = 'OPEN'")
  suspend fun countOpenReports(): Int

  @Query(
    """
    SELECT * FROM episode_issue_reports
    WHERE reporterId = :reporterId
      AND animeId = :animeId
      AND seasonNumber = :seasonNumber
      AND episodeNumber = :episodeNumber
      AND ((:sourceId IS NULL AND sourceId IS NULL) OR sourceId = :sourceId)
      AND createdAt >= :sinceMs
    ORDER BY createdAt DESC
    LIMIT 1
    """
  )
  suspend fun getRecentDuplicateReport(
    reporterId: String,
    animeId: Long,
    seasonNumber: Int,
    episodeNumber: Int,
    sourceId: String?,
    sinceMs: Long,
  ): EpisodeIssueReportEntity?

  @Query(
    "SELECT COUNT(DISTINCT reporterId) FROM episode_issue_reports WHERE sourceId = :sourceId AND status = 'OPEN'"
  )
  suspend fun countDistinctOpenReportersForSource(sourceId: String): Int

  @Query("SELECT COUNT(*) FROM episode_issue_reports WHERE sourceId = :sourceId AND status = 'OPEN'")
  suspend fun countOpenReportsForSource(sourceId: String): Int

  @Query("SELECT * FROM episode_issue_reports WHERE id = :reportId LIMIT 1")
  suspend fun getReportById(reportId: String): EpisodeIssueReportEntity?

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun upsertReport(report: EpisodeIssueReportEntity)

  @Query(
    "UPDATE episode_issue_reports SET status = :status, reviewedByAdminId = :adminId, reviewedAt = :reviewedAt WHERE id = :reportId"
  )
  suspend fun updateReportStatus(
    reportId: String,
    status: String,
    adminId: String,
    reviewedAt: Long,
  )
}

