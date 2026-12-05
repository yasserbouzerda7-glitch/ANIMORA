package com.example.data.local

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

enum class UserRole {
  USER,
  ADMIN,
}

enum class AccountStatus {
  ACTIVE,
  SUSPENDED,
}

enum class WatchlistStatus {
  PLAN_TO_WATCH,
  WATCHING,
  COMPLETED,
  ON_HOLD,
  DROPPED,
}

enum class SourceType {
  DIRECT_MP4,
  HLS_M3U8,
  DASH_MPD,
  OFFICIAL_EMBED,
}

enum class SourceStatus {
  ACTIVE,
  AVAILABLE,
  BROKEN,
  TEMPORARILY_UNAVAILABLE,
  DISABLED,
  EXPIRED,
  REQUIRES_REVIEW;

  fun isPlayable(): Boolean = this == ACTIVE || this == AVAILABLE
}

enum class DownloadStatus {
  QUEUED,
  DOWNLOADING,
  PAUSED,
  COMPLETED,
  FAILED,
  CANCELLED,
}

enum class ReportStatus {
  OPEN,
  RESOLVED,
  DISMISSED,
}

enum class SourceHealthState {
  UNTESTED,
  PENDING_TEST,
  ACCESSIBLE_VERIFIED,
  EMBED_REACHABLE,
  TEMPORARILY_UNAVAILABLE,
  FAILED,
  UNSUPPORTED,
  TIMED_OUT,
}

enum class HealthFailureCategory {
  NONE,
  NETWORK_ERROR,
  TIMEOUT,
  HTTP_ERROR,
  UNAVAILABLE_EMBED,
  UNSUPPORTED_CONTENT,
  PLAYBACK_DECODE_ERROR,
  TEST_INCONCLUSIVE,
}

enum class HealthCheckOrigin {
  NONE,
  AUTOMATED_CHECK,
  USER_REPORT,
  BOTH,
}

enum class EpisodeIssueReportStatus {
  OPEN,
  REVIEWED,
  DISMISSED,
}

@Entity(
  tableName = "profiles",
  indices = [Index(value = ["email"], unique = true), Index(value = ["username"], unique = true)],
)
data class ProfileEntity(
  @PrimaryKey val id: String,
  val username: String,
  val email: String,
  val passwordHash: String = "",
  val avatarUrl: String? = null,
  val bio: String = "",
  val role: String = UserRole.USER.name,
  val accountStatus: String = AccountStatus.ACTIVE.name,
  val preferredLanguage: String = "ar",
  val supabaseToken: String? = null,
  val createdAt: Long = System.currentTimeMillis(),
  val updatedAt: Long = System.currentTimeMillis(),
  val googleId: String? = null,
)

@Entity(
  tableName = "anime",
  indices =
    [
      Index(value = ["popularity"]),
      Index(value = ["isFeatured"]),
      Index(value = ["format"]),
      Index(value = ["status"]),
      Index(value = ["seasonYear"]),
      Index(value = ["averageScore"]),
    ],
)
data class AnimeEntity(
  @PrimaryKey val id: Long,
  val malId: Long? = null,
  val titleRomaji: String,
  val titleEnglish: String? = null,
  val titleNative: String? = null,
  val coverImageUrl: String? = null,
  val bannerImageUrl: String? = null,
  val synopsis: String = "",
  val format: String = "TV",
  val genresCsv: String = "",
  val season: String? = null,
  val seasonYear: Int? = null,
  val episodesCount: Int? = null,
  val durationMinutes: Int? = null,
  val status: String = "FINISHED",
  val averageScore: Int = 0,
  val popularity: Int = 0,
  val studio: String? = null,
  val isFeatured: Boolean = false,
  val updatedAt: Long = System.currentTimeMillis(),
  val lastSyncedAt: Long = 0L,
  val trailerUrl: String? = null,
  val trailerSite: String? = null,
  val trailerThumbnailUrl: String? = null,
)

@Entity(
  tableName = "anime_seasons",
  indices = [Index(value = ["animeId"])],
)
data class AnimeSeasonEntity(
  @PrimaryKey val id: String,
  val animeId: Long,
  val relatedAnimeId: Long,
  val relationType: String,
  val seasonLabel: String,
  val coverImageUrl: String? = null,
  val sortOrder: Int = 1,
  val releaseYear: Int? = null,
)

@Entity(
  tableName = "managed_seasons",
  indices = [Index(value = ["animeId", "seasonNumber"], unique = true)],
)
data class ManagedSeasonEntity(
  @PrimaryKey val id: String,
  val animeId: Long,
  val seasonNumber: Int,
  val title: String,
  val synopsis: String = "",
  val releaseYear: Int? = null,
  val episodeCountHint: Int? = null,
  val coverImageUrl: String? = null,
  val status: String = "FINISHED",
  val updatedAt: Long = System.currentTimeMillis(),
)

@Entity(tableName = "anime_detail_cache")
data class AnimeDetailCacheEntity(
  @PrimaryKey val animeId: Long,
  val charactersJson: String = "[]",
  val similarIdsCsv: String = "",
  val detailFetchedAt: Long = System.currentTimeMillis(),
)

@Entity(
  tableName = "episodes",
  indices = [Index(value = ["animeId", "seasonNumber", "episodeNumber"], unique = true)],
)
data class EpisodeEntity(
  @PrimaryKey val id: String,
  val animeId: Long,
  val seasonNumber: Int = 1,
  val episodeNumber: Int,
  val title: String? = null,
  val thumbnailUrl: String? = null,
  val durationSeconds: Int = 1440,
  val airDate: String? = null,
  val synopsis: String? = null,
  val isFiller: Boolean = false,
  val introStartMs: Long = 0L,
  val introEndMs: Long = 0L,
  val outroStartMs: Long = 0L,
  val outroEndMs: Long = 0L,
  val updatedAt: Long = 0L,
)

@Entity(
  tableName = "video_sources",
  indices =
    [
      Index(value = ["animeId", "seasonNumber", "episodeNumber"]),
      Index(value = ["animeId", "status"]),
    ],
)
data class VideoSourceEntity(
  @PrimaryKey val id: String,
  val animeId: Long,
  val seasonNumber: Int = 1,
  val episodeNumber: Int,
  val sourceName: String,
  val sourceType: String = SourceType.HLS_M3U8.name,
  val url: String,
  val language: String = "JA",
  val subtitleLanguage: String = "AR",
  val quality: String = "1080p",
  val status: String = SourceStatus.ACTIVE.name,
  val isPrimary: Boolean = false,
  val priorityOrder: Int = 0,
  val addedByUserId: String = "",
  val createdAt: Long = System.currentTimeMillis(),
  val updatedAt: Long = System.currentTimeMillis(),
  val providerId: String = "supabase",
  val rightsStatus: String = "AUTHORIZED",
  val availableSubtitlesCsv: String = "",
  val availableAudioCsv: String = "",
  val lastVerifiedAt: Long? = null,
  val lastError: String? = null,
  val expiresAt: Long? = null,
  val introStartMs: Long = 0L,
  val introEndMs: Long = 0L,
  val outroStartMs: Long = 0L,
  val outroEndMs: Long = 0L,
)

@Entity(
  tableName = "watch_history",
  indices =
    [
      Index(value = ["userId", "animeId", "seasonNumber", "episodeNumber"], unique = true),
      Index(value = ["userId", "watchedAt"]),
    ],
)
data class WatchHistoryEntity(
  @PrimaryKey val id: String,
  val userId: String,
  val animeId: Long,
  val seasonNumber: Int = 1,
  val episodeNumber: Int,
  val watchedAt: Long = System.currentTimeMillis(),
)

@Entity(
  tableName = "watch_progress",
  indices = [Index(value = ["userId", "animeId", "seasonNumber", "episodeNumber"], unique = true)],
)
data class WatchProgressEntity(
  @PrimaryKey val id: String,
  val userId: String,
  val animeId: Long,
  val seasonNumber: Int = 1,
  val episodeNumber: Int,
  val positionMs: Long = 0L,
  val durationMs: Long = 0L,
  val completed: Boolean = false,
  val updatedAt: Long = System.currentTimeMillis(),
)

@Entity(
  tableName = "favorites",
  primaryKeys = ["userId", "animeId"],
  indices = [Index(value = ["userId"])],
)
data class FavoriteEntity(
  val userId: String,
  val animeId: Long,
  val createdAt: Long = System.currentTimeMillis(),
)

@Entity(
  tableName = "watchlist",
  primaryKeys = ["userId", "animeId"],
  indices = [Index(value = ["userId"])],
)
data class WatchlistEntity(
  val userId: String,
  val animeId: Long,
  val status: String = WatchlistStatus.PLAN_TO_WATCH.name,
  val updatedAt: Long = System.currentTimeMillis(),
)

@Entity(
  tableName = "ratings",
  primaryKeys = ["userId", "animeId"],
)
data class RatingEntity(
  val userId: String,
  val animeId: Long,
  val score: Int,
  val updatedAt: Long = System.currentTimeMillis(),
)

@Entity(
  tableName = "comments",
  indices = [Index(value = ["animeId", "episodeNumber"])],
)
data class CommentEntity(
  @PrimaryKey val id: String,
  val userId: String,
  val username: String,
  val userAvatarUrl: String? = null,
  val animeId: Long,
  val episodeNumber: Int? = null,
  val content: String,
  val isSpoiler: Boolean = false,
  val likesCount: Int = 0,
  val likedByCsv: String = "",
  val createdAt: Long = System.currentTimeMillis(),
  val parentCommentId: String? = null,
)

@Entity(
  tableName = "reports",
  indices = [Index(value = ["commentId"])],
)
data class ReportEntity(
  @PrimaryKey val id: String,
  val commentId: String,
  val reporterId: String,
  val reporterUsername: String,
  val reason: String,
  val status: String = ReportStatus.OPEN.name,
  val createdAt: Long = System.currentTimeMillis(),
)

@Entity(tableName = "app_settings")
data class AppSettingsEntity(
  @PrimaryKey val key: String,
  val value: String,
  val updatedAt: Long = System.currentTimeMillis(),
)

@Entity(
  tableName = "notifications",
  indices = [Index(value = ["userId"])],
)
data class NotificationEntity(
  @PrimaryKey val id: String,
  val userId: String,
  val title: String,
  val body: String,
  val animeId: Long? = null,
  val isRead: Boolean = false,
  val createdAt: Long = System.currentTimeMillis(),
  val notificationType: String = "SYSTEM",
  val artworkUrl: String? = null,
)

@Entity(
  tableName = "downloads",
  indices = [Index(value = ["animeId", "seasonNumber", "episodeNumber"], unique = true)],
)
data class DownloadEntity(
  @PrimaryKey val id: String,
  val animeId: Long,
  val animeTitle: String,
  val animeCoverUrl: String? = null,
  val seasonNumber: Int = 1,
  val episodeNumber: Int,
  val episodeTitle: String? = null,
  val sourceId: String,
  val sourceUrl: String,
  val localFilePath: String,
  val totalBytes: Long = 0L,
  val downloadedBytes: Long = 0L,
  val speedBytesPerSec: Long = 0L,
  val etaSeconds: Long = 0L,
  val status: String = DownloadStatus.QUEUED.name,
  val errorMessage: String? = null,
  val createdAt: Long = System.currentTimeMillis(),
  val updatedAt: Long = System.currentTimeMillis(),
  val expiresAt: Long? = null,
)

@Entity(tableName = "search_history")
data class SearchHistoryEntity(
  @PrimaryKey val query: String,
  val searchedAt: Long = System.currentTimeMillis(),
)

@Entity(
  tableName = "followed_anime",
  primaryKeys = ["userId", "animeId"],
  indices = [Index(value = ["userId"])],
)
data class FollowedAnimeEntity(
  val userId: String,
  val animeId: Long,
  val reminderEnabled: Boolean = true,
  val nextAiringAt: Long? = null,
  val createdAt: Long = System.currentTimeMillis(),
)

@Entity(tableName = "sync_logs")
data class SyncLogEntity(
  @PrimaryKey val id: String,
  val syncType: String,
  val status: String,
  val itemsSynced: Int = 0,
  val message: String = "",
  val createdAt: Long = System.currentTimeMillis(),
)

@Entity(
  tableName = "audit_logs",
  indices = [Index(value = ["createdAt"])],
)
data class AuditLogEntity(
  @PrimaryKey val id: String,
  val adminUserId: String,
  val adminUsername: String,
  val action: String,
  val targetType: String,
  val targetId: String,
  val details: String = "",
  val createdAt: Long = System.currentTimeMillis(),
)

@Entity(
  tableName = "source_health_statuses",
  indices =
    [
      Index(value = ["animeId", "seasonNumber", "episodeNumber"]),
      Index(value = ["healthState"]),
      Index(value = ["lastCheckedAtMs"]),
    ],
)
data class SourceHealthStatusEntity(
  @PrimaryKey val sourceId: String,
  val animeId: Long,
  val animeTitle: String = "",
  val seasonNumber: Int = 1,
  val episodeNumber: Int,
  val providerId: String = "supabase",
  val sourceName: String = "",
  val sourceType: String = SourceType.HLS_M3U8.name,
  val trackLabel: String = "JA / AR",
  val healthState: String = SourceHealthState.UNTESTED.name,
  val checkOrigin: String = HealthCheckOrigin.NONE.name,
  val failureCategory: String = HealthFailureCategory.NONE.name,
  val httpStatusCode: Int? = null,
  val safeErrorDetails: String? = null,
  val lastCheckedAtMs: Long? = null,
  val nextAllowedCheckAtMs: Long = 0L,
  val consecutiveFailures: Int = 0,
  val openUserReportsCount: Int = 0,
  val updatedAt: Long = System.currentTimeMillis(),
)

@Entity(
  tableName = "episode_issue_reports",
  indices =
    [
      Index(value = ["animeId", "seasonNumber", "episodeNumber"]),
      Index(value = ["sourceId"]),
      Index(value = ["status"]),
      Index(value = ["reporterId", "animeId", "createdAt"]),
    ],
)
data class EpisodeIssueReportEntity(
  @PrimaryKey val id: String,
  val animeId: Long,
  val seasonNumber: Int = 1,
  val episodeNumber: Int,
  val sourceId: String? = null,
  val providerId: String? = null,
  val reporterId: String,
  val reasonCode: String,
  val note: String = "",
  val status: String = EpisodeIssueReportStatus.OPEN.name,
  val createdAt: Long = System.currentTimeMillis(),
  val reviewedByAdminId: String? = null,
  val reviewedAt: Long? = null,
)
