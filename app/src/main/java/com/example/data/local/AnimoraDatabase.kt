package com.example.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
  entities =
    [
      ProfileEntity::class,
      AnimeEntity::class,
      AnimeSeasonEntity::class,
      EpisodeEntity::class,
      VideoSourceEntity::class,
      WatchHistoryEntity::class,
      WatchProgressEntity::class,
      FavoriteEntity::class,
      WatchlistEntity::class,
      RatingEntity::class,
      CommentEntity::class,
      ReportEntity::class,
      AppSettingsEntity::class,
      NotificationEntity::class,
      DownloadEntity::class,
      SearchHistoryEntity::class,
      FollowedAnimeEntity::class,
      SyncLogEntity::class,
      AuditLogEntity::class,
      ManagedSeasonEntity::class,
      AnimeDetailCacheEntity::class,
      SourceHealthStatusEntity::class,
      EpisodeIssueReportEntity::class,
    ],
  version = 5,
  exportSchema = false,
)
abstract class AnimoraDatabase : RoomDatabase() {
  abstract fun profileDao(): ProfileDao
  abstract fun animeDao(): AnimeDao
  abstract fun seasonAndEpisodeDao(): SeasonAndEpisodeDao
  abstract fun videoSourceDao(): VideoSourceDao
  abstract fun userActivityDao(): UserActivityDao
  abstract fun communityDao(): CommunityDao
  abstract fun appSettingsDao(): AppSettingsDao
  abstract fun notificationDao(): NotificationDao
  abstract fun downloadDao(): DownloadDao
  abstract fun searchHistoryDao(): SearchHistoryDao
  abstract fun followedAnimeDao(): FollowedAnimeDao
  abstract fun syncLogDao(): SyncLogDao
  abstract fun auditLogDao(): AuditLogDao
  abstract fun animeDetailCacheDao(): AnimeDetailCacheDao
  abstract fun sourceHealthDao(): SourceHealthDao
  abstract fun episodeIssueReportDao(): EpisodeIssueReportDao

  companion object {
    val MIGRATION_1_2 =
      object : Migration(1, 2) {
        override fun migrate(db: SupportSQLiteDatabase) {
          db.execSQL("ALTER TABLE profiles ADD COLUMN googleId TEXT")
          db.execSQL("ALTER TABLE comments ADD COLUMN parentCommentId TEXT")
          db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS notifications (
              id TEXT NOT NULL PRIMARY KEY,
              userId TEXT NOT NULL,
              title TEXT NOT NULL,
              body TEXT NOT NULL,
              animeId INTEGER,
              isRead INTEGER NOT NULL DEFAULT 0,
              createdAt INTEGER NOT NULL
            )
            """.trimIndent()
          )
          db.execSQL("CREATE INDEX IF NOT EXISTS index_notifications_userId ON notifications(userId)")
        }
      }

    val MIGRATION_2_3 =
      object : Migration(2, 3) {
        override fun migrate(db: SupportSQLiteDatabase) {
          db.execSQL("ALTER TABLE profiles ADD COLUMN accountStatus TEXT NOT NULL DEFAULT 'ACTIVE'")

          db.execSQL("ALTER TABLE anime ADD COLUMN lastSyncedAt INTEGER NOT NULL DEFAULT 0")
          db.execSQL("ALTER TABLE anime ADD COLUMN trailerUrl TEXT")
          db.execSQL("ALTER TABLE anime ADD COLUMN trailerSite TEXT")
          db.execSQL("ALTER TABLE anime ADD COLUMN trailerThumbnailUrl TEXT")
          db.execSQL("CREATE INDEX IF NOT EXISTS index_anime_popularity ON anime(popularity)")
          db.execSQL("CREATE INDEX IF NOT EXISTS index_anime_isFeatured ON anime(isFeatured)")

          db.execSQL("ALTER TABLE episodes ADD COLUMN introStartMs INTEGER NOT NULL DEFAULT 0")
          db.execSQL("ALTER TABLE episodes ADD COLUMN introEndMs INTEGER NOT NULL DEFAULT 0")
          db.execSQL("ALTER TABLE episodes ADD COLUMN outroStartMs INTEGER NOT NULL DEFAULT 0")
          db.execSQL("ALTER TABLE episodes ADD COLUMN outroEndMs INTEGER NOT NULL DEFAULT 0")
          db.execSQL("ALTER TABLE episodes ADD COLUMN updatedAt INTEGER NOT NULL DEFAULT 0")

          db.execSQL(
            "ALTER TABLE video_sources ADD COLUMN providerId TEXT NOT NULL DEFAULT 'supabase'"
          )
          db.execSQL(
            "ALTER TABLE video_sources ADD COLUMN rightsStatus TEXT NOT NULL DEFAULT 'AUTHORIZED'"
          )
          db.execSQL(
            "ALTER TABLE video_sources ADD COLUMN availableSubtitlesCsv TEXT NOT NULL DEFAULT ''"
          )
          db.execSQL(
            "ALTER TABLE video_sources ADD COLUMN availableAudioCsv TEXT NOT NULL DEFAULT ''"
          )
          db.execSQL("ALTER TABLE video_sources ADD COLUMN lastVerifiedAt INTEGER")
          db.execSQL("ALTER TABLE video_sources ADD COLUMN lastError TEXT")
          db.execSQL("ALTER TABLE video_sources ADD COLUMN expiresAt INTEGER")
          db.execSQL("ALTER TABLE video_sources ADD COLUMN introStartMs INTEGER NOT NULL DEFAULT 0")
          db.execSQL("ALTER TABLE video_sources ADD COLUMN introEndMs INTEGER NOT NULL DEFAULT 0")
          db.execSQL("ALTER TABLE video_sources ADD COLUMN outroStartMs INTEGER NOT NULL DEFAULT 0")
          db.execSQL("ALTER TABLE video_sources ADD COLUMN outroEndMs INTEGER NOT NULL DEFAULT 0")

          db.execSQL(
            "CREATE INDEX IF NOT EXISTS index_watch_history_userId_watchedAt ON watch_history(userId, watchedAt)"
          )
          db.execSQL("CREATE INDEX IF NOT EXISTS index_favorites_userId ON favorites(userId)")
          db.execSQL("CREATE INDEX IF NOT EXISTS index_watchlist_userId ON watchlist(userId)")

          db.execSQL(
            "ALTER TABLE notifications ADD COLUMN notificationType TEXT NOT NULL DEFAULT 'SYSTEM'"
          )
          db.execSQL("ALTER TABLE notifications ADD COLUMN artworkUrl TEXT")

          db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS downloads (
              id TEXT NOT NULL PRIMARY KEY,
              animeId INTEGER NOT NULL,
              animeTitle TEXT NOT NULL,
              animeCoverUrl TEXT,
              seasonNumber INTEGER NOT NULL DEFAULT 1,
              episodeNumber INTEGER NOT NULL,
              episodeTitle TEXT,
              sourceId TEXT NOT NULL,
              sourceUrl TEXT NOT NULL,
              localFilePath TEXT NOT NULL,
              totalBytes INTEGER NOT NULL DEFAULT 0,
              downloadedBytes INTEGER NOT NULL DEFAULT 0,
              speedBytesPerSec INTEGER NOT NULL DEFAULT 0,
              etaSeconds INTEGER NOT NULL DEFAULT 0,
              status TEXT NOT NULL DEFAULT 'QUEUED',
              errorMessage TEXT,
              createdAt INTEGER NOT NULL,
              updatedAt INTEGER NOT NULL,
              expiresAt INTEGER
            )
            """.trimIndent()
          )
          db.execSQL(
            "CREATE UNIQUE INDEX IF NOT EXISTS index_downloads_animeId_seasonNumber_episodeNumber ON downloads(animeId, seasonNumber, episodeNumber)"
          )

          db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS search_history (
              query TEXT NOT NULL PRIMARY KEY,
              searchedAt INTEGER NOT NULL
            )
            """.trimIndent()
          )

          db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS followed_anime (
              userId TEXT NOT NULL,
              animeId INTEGER NOT NULL,
              reminderEnabled INTEGER NOT NULL DEFAULT 1,
              nextAiringAt INTEGER,
              createdAt INTEGER NOT NULL,
              PRIMARY KEY(userId, animeId)
            )
            """.trimIndent()
          )
          db.execSQL(
            "CREATE INDEX IF NOT EXISTS index_followed_anime_userId ON followed_anime(userId)"
          )

          db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS sync_logs (
              id TEXT NOT NULL PRIMARY KEY,
              syncType TEXT NOT NULL,
              status TEXT NOT NULL,
              itemsSynced INTEGER NOT NULL DEFAULT 0,
              message TEXT NOT NULL DEFAULT '',
              createdAt INTEGER NOT NULL
            )
            """.trimIndent()
          )

          db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS audit_logs (
              id TEXT NOT NULL PRIMARY KEY,
              adminUserId TEXT NOT NULL,
              adminUsername TEXT NOT NULL,
              action TEXT NOT NULL,
              targetType TEXT NOT NULL,
              targetId TEXT NOT NULL,
              details TEXT NOT NULL DEFAULT '',
              createdAt INTEGER NOT NULL
            )
            """.trimIndent()
          )
          db.execSQL(
            "CREATE INDEX IF NOT EXISTS index_audit_logs_createdAt ON audit_logs(createdAt)"
          )
        }
      }

    val MIGRATION_3_4 =
      object : Migration(3, 4) {
        override fun migrate(db: SupportSQLiteDatabase) {
          db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS managed_seasons (
              id TEXT NOT NULL PRIMARY KEY,
              animeId INTEGER NOT NULL,
              seasonNumber INTEGER NOT NULL,
              title TEXT NOT NULL,
              synopsis TEXT NOT NULL DEFAULT '',
              releaseYear INTEGER,
              episodeCountHint INTEGER,
              coverImageUrl TEXT,
              status TEXT NOT NULL DEFAULT 'FINISHED',
              updatedAt INTEGER NOT NULL DEFAULT 0
            )
            """.trimIndent()
          )
          db.execSQL(
            "CREATE UNIQUE INDEX IF NOT EXISTS index_managed_seasons_animeId_seasonNumber ON managed_seasons(animeId, seasonNumber)"
          )

          db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS anime_detail_cache (
              animeId INTEGER NOT NULL PRIMARY KEY,
              charactersJson TEXT NOT NULL DEFAULT '[]',
              similarIdsCsv TEXT NOT NULL DEFAULT '',
              detailFetchedAt INTEGER NOT NULL DEFAULT 0
            )
            """.trimIndent()
          )

          db.execSQL("CREATE INDEX IF NOT EXISTS index_anime_format ON anime(format)")
          db.execSQL("CREATE INDEX IF NOT EXISTS index_anime_status ON anime(status)")
          db.execSQL("CREATE INDEX IF NOT EXISTS index_anime_seasonYear ON anime(seasonYear)")
          db.execSQL("CREATE INDEX IF NOT EXISTS index_anime_averageScore ON anime(averageScore)")
          db.execSQL(
            "CREATE INDEX IF NOT EXISTS index_video_sources_animeId_status ON video_sources(animeId, status)"
          )
        }
      }

    val MIGRATION_4_5 =
      object : Migration(4, 5) {
        override fun migrate(db: SupportSQLiteDatabase) {
          db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS source_health_statuses (
              sourceId TEXT NOT NULL PRIMARY KEY,
              animeId INTEGER NOT NULL,
              animeTitle TEXT NOT NULL DEFAULT '',
              seasonNumber INTEGER NOT NULL DEFAULT 1,
              episodeNumber INTEGER NOT NULL,
              providerId TEXT NOT NULL DEFAULT 'supabase',
              sourceName TEXT NOT NULL DEFAULT '',
              sourceType TEXT NOT NULL DEFAULT 'HLS_M3U8',
              trackLabel TEXT NOT NULL DEFAULT 'JA / AR',
              healthState TEXT NOT NULL DEFAULT 'UNTESTED',
              checkOrigin TEXT NOT NULL DEFAULT 'NONE',
              failureCategory TEXT NOT NULL DEFAULT 'NONE',
              httpStatusCode INTEGER,
              safeErrorDetails TEXT,
              lastCheckedAtMs INTEGER,
              nextAllowedCheckAtMs INTEGER NOT NULL DEFAULT 0,
              consecutiveFailures INTEGER NOT NULL DEFAULT 0,
              openUserReportsCount INTEGER NOT NULL DEFAULT 0,
              updatedAt INTEGER NOT NULL DEFAULT 0
            )
            """.trimIndent()
          )
          db.execSQL(
            "CREATE INDEX IF NOT EXISTS index_source_health_statuses_animeId_seasonNumber_episodeNumber ON source_health_statuses(animeId, seasonNumber, episodeNumber)"
          )
          db.execSQL(
            "CREATE INDEX IF NOT EXISTS index_source_health_statuses_healthState ON source_health_statuses(healthState)"
          )
          db.execSQL(
            "CREATE INDEX IF NOT EXISTS index_source_health_statuses_lastCheckedAtMs ON source_health_statuses(lastCheckedAtMs)"
          )

          db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS episode_issue_reports (
              id TEXT NOT NULL PRIMARY KEY,
              animeId INTEGER NOT NULL,
              seasonNumber INTEGER NOT NULL DEFAULT 1,
              episodeNumber INTEGER NOT NULL,
              sourceId TEXT,
              providerId TEXT,
              reporterId TEXT NOT NULL,
              reasonCode TEXT NOT NULL,
              note TEXT NOT NULL DEFAULT '',
              status TEXT NOT NULL DEFAULT 'OPEN',
              createdAt INTEGER NOT NULL DEFAULT 0,
              reviewedByAdminId TEXT,
              reviewedAt INTEGER
            )
            """.trimIndent()
          )
          db.execSQL(
            "CREATE INDEX IF NOT EXISTS index_episode_issue_reports_animeId_seasonNumber_episodeNumber ON episode_issue_reports(animeId, seasonNumber, episodeNumber)"
          )
          db.execSQL(
            "CREATE INDEX IF NOT EXISTS index_episode_issue_reports_sourceId ON episode_issue_reports(sourceId)"
          )
          db.execSQL(
            "CREATE INDEX IF NOT EXISTS index_episode_issue_reports_status ON episode_issue_reports(status)"
          )
          db.execSQL(
            "CREATE INDEX IF NOT EXISTS index_episode_issue_reports_reporterId_animeId_createdAt ON episode_issue_reports(reporterId, animeId, createdAt)"
          )
        }
      }

    fun build(context: Context): AnimoraDatabase =
      Room.databaseBuilder(
          context.applicationContext,
          AnimoraDatabase::class.java,
          "animora_database.db",
        )
        .addMigrations(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4, MIGRATION_4_5)
        .build()
  }
}
