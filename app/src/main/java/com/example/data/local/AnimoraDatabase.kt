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
    ],
  version = 2,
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

    fun build(context: Context): AnimoraDatabase =
      Room.databaseBuilder(
          context.applicationContext,
          AnimoraDatabase::class.java,
          "animora_database.db",
        )
        .addMigrations(MIGRATION_1_2)
        .build()
  }
}
