package com.example.data.repository

import com.example.data.local.AnimeDao
import com.example.data.local.AnimeEntity
import com.example.data.local.AppSettingsDao
import com.example.data.local.AppSettingsEntity
import com.example.data.local.CommentEntity
import com.example.data.local.CommunityDao
import com.example.data.local.EpisodeEntity
import com.example.data.local.ProfileDao
import com.example.data.local.ProfileEntity
import com.example.data.local.ReportEntity
import com.example.data.local.ReportStatus
import com.example.data.local.SeasonAndEpisodeDao
import com.example.data.local.UserRole
import com.example.data.local.VideoSourceDao
import kotlinx.coroutines.flow.Flow

data class AdminStats(
  val totalUsers: Int,
  val totalAnimeCached: Int,
  val totalVideoSources: Int,
  val totalComments: Int,
  val openReports: Int,
)

class AdminRepository(
  private val profileDao: ProfileDao,
  private val animeDao: AnimeDao,
  private val seasonAndEpisodeDao: SeasonAndEpisodeDao,
  private val videoSourceDao: VideoSourceDao,
  private val communityDao: CommunityDao,
  private val appSettingsDao: AppSettingsDao,
) {
  fun observeAllUsers(): Flow<List<ProfileEntity>> = profileDao.observeAllProfiles()

  fun observeAllReports(): Flow<List<ReportEntity>> = communityDao.observeAllReports()

  fun observeRecentComments(): Flow<List<CommentEntity>> = communityDao.observeRecentComments()

  fun observeAllSettings(): Flow<List<AppSettingsEntity>> = appSettingsDao.observeAllSettings()

  suspend fun loadStats(adminUserId: String): Result<AdminStats> =
    runCatching {
      requireAdmin(adminUserId)
      AdminStats(
        totalUsers = profileDao.countUsers(),
        totalAnimeCached = animeDao.countAnime(),
        totalVideoSources = videoSourceDao.countSources(),
        totalComments = communityDao.countComments(),
        openReports = communityDao.countOpenReports(),
      )
    }

  suspend fun setFeaturedAnime(
    adminUserId: String,
    animeId: Long,
    featured: Boolean,
  ): Result<Unit> =
    runCatching {
      requireAdmin(adminUserId)
      animeDao.setFeatured(animeId, featured)
    }

  suspend fun upsertAnime(adminUserId: String, anime: AnimeEntity): Result<Unit> =
    runCatching {
      requireAdmin(adminUserId)
      require(anime.titleRomaji.isNotBlank()) { "Title required" }
      animeDao.upsertAnime(anime.copy(updatedAt = System.currentTimeMillis()))
    }

  suspend fun upsertEpisode(adminUserId: String, episode: EpisodeEntity): Result<Unit> =
    runCatching {
      requireAdmin(adminUserId)
      require(episode.seasonNumber >= 1 && episode.episodeNumber >= 1) { "Invalid episode index" }
      seasonAndEpisodeDao.upsertEpisode(episode)
    }

  suspend fun deleteEpisode(adminUserId: String, episodeId: String): Result<Unit> =
    runCatching {
      requireAdmin(adminUserId)
      seasonAndEpisodeDao.deleteEpisode(episodeId)
    }

  suspend fun updateUserRole(
    adminUserId: String,
    targetUserId: String,
    newRole: UserRole,
  ): Result<Unit> =
    runCatching {
      requireAdmin(adminUserId)
      if (adminUserId == targetUserId && newRole != UserRole.ADMIN) {
        error("Admins cannot demote themselves")
      }
      profileDao.updateRole(targetUserId, newRole.name)
    }

  suspend fun resolveReport(
    adminUserId: String,
    reportId: String,
    newStatus: ReportStatus,
    deleteReportedCommentId: String? = null,
  ): Result<Unit> =
    runCatching {
      requireAdmin(adminUserId)
      communityDao.updateReportStatus(reportId, newStatus.name)
      if (!deleteReportedCommentId.isNullOrBlank()) {
        communityDao.deleteComment(deleteReportedCommentId)
      }
    }

  suspend fun deleteCommentAsAdmin(adminUserId: String, commentId: String): Result<Unit> =
    runCatching {
      requireAdmin(adminUserId)
      communityDao.deleteComment(commentId)
    }

  suspend fun updateAppSetting(adminUserId: String, key: String, value: String): Result<Unit> =
    runCatching {
      requireAdmin(adminUserId)
      require(key.isNotBlank()) { "Setting key required" }
      appSettingsDao.upsertSetting(AppSettingsEntity(key = key.trim(), value = value.trim()))
    }

  private suspend fun requireAdmin(userId: String) {
    val profile =
      profileDao.getProfileById(userId) ?: throw SecurityException("Authentication required")
    if (profile.role != UserRole.ADMIN.name) {
      throw SecurityException("Admin privileges required")
    }
  }
}
