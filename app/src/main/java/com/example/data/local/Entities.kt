package com.example.data.local

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

enum class UserRole {
  USER,
  ADMIN,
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
  OFFICIAL_EMBED,
}

enum class SourceStatus {
  ACTIVE,
  BROKEN,
  DISABLED,
}

enum class ReportStatus {
  OPEN,
  RESOLVED,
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
  val preferredLanguage: String = "ar",
  val supabaseToken: String? = null,
  val createdAt: Long = System.currentTimeMillis(),
  val updatedAt: Long = System.currentTimeMillis(),
  val googleId: String? = null,
)

@Entity(tableName = "anime")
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
)

@Entity(
  tableName = "video_sources",
  indices = [Index(value = ["animeId", "seasonNumber", "episodeNumber"])],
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
)

@Entity(
  tableName = "watch_history",
  indices = [Index(value = ["userId", "animeId", "seasonNumber", "episodeNumber"], unique = true)],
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
)
data class FavoriteEntity(
  val userId: String,
  val animeId: Long,
  val createdAt: Long = System.currentTimeMillis(),
)

@Entity(
  tableName = "watchlist",
  primaryKeys = ["userId", "animeId"],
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
)
