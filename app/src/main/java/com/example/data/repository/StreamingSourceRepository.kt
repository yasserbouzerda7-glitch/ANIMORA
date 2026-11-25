package com.example.data.repository

import com.example.core.network.SupabaseBridge
import com.example.core.security.UrlSafetyValidator
import com.example.data.local.ProfileDao
import com.example.data.local.SourceStatus
import com.example.data.local.SourceType
import com.example.data.local.UserRole
import com.example.data.local.VideoSourceDao
import com.example.data.local.VideoSourceEntity
import java.util.UUID
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import org.json.JSONObject

class StreamingSourceRepository(
  private val videoSourceDao: VideoSourceDao,
  private val profileDao: ProfileDao,
  private val supabaseBridge: SupabaseBridge,
) {
  fun observePlayableSources(
    animeId: Long,
    seasonNumber: Int,
    episodeNumber: Int,
  ): Flow<List<VideoSourceEntity>> =
    videoSourceDao.observeSourcesForEpisode(animeId, seasonNumber, episodeNumber).map { list ->
      list.filter { it.status == SourceStatus.ACTIVE.name }
    }

  fun observeAllSourcesForAnime(animeId: Long): Flow<List<VideoSourceEntity>> =
    videoSourceDao.observeSourcesForAnime(animeId)

  fun observeAllSources(): Flow<List<VideoSourceEntity>> = videoSourceDao.observeAllSources()

  suspend fun upsertSource(
    adminUserId: String,
    sourceId: String? = null,
    animeId: Long,
    seasonNumber: Int,
    episodeNumber: Int,
    sourceName: String,
    sourceType: SourceType,
    url: String,
    language: String,
    subtitleLanguage: String,
    quality: String,
    status: SourceStatus,
    isPrimary: Boolean,
    priorityOrder: Int,
  ): Result<VideoSourceEntity> =
    runCatching {
      requireAdmin(adminUserId)
      require(sourceName.trim().length in 2..80) { "Source name must be 2–80 characters" }
      require(seasonNumber >= 1 && episodeNumber >= 1) { "Invalid season or episode number" }
      require(UrlSafetyValidator.isSafeHttpsUrl(url)) {
        "Video source URL must be a valid public HTTPS link"
      }

      if (isPrimary) {
        videoSourceDao.clearPrimaryForEpisode(animeId, seasonNumber, episodeNumber)
      }

      val now = System.currentTimeMillis()
      val entity =
        VideoSourceEntity(
          id = sourceId ?: UUID.randomUUID().toString(),
          animeId = animeId,
          seasonNumber = seasonNumber,
          episodeNumber = episodeNumber,
          sourceName = sourceName.trim(),
          sourceType = sourceType.name,
          url = url.trim(),
          language = language.trim().ifBlank { "JA" },
          subtitleLanguage = subtitleLanguage.trim().ifBlank { "AR" },
          quality = quality.trim().ifBlank { "1080p" },
          status = status.name,
          isPrimary = isPrimary,
          priorityOrder = priorityOrder,
          addedByUserId = adminUserId,
          createdAt = now,
          updatedAt = now,
        )
      videoSourceDao.upsertSource(entity)

      if (supabaseBridge.isConfigured) {
        val token = profileDao.getProfileById(adminUserId)?.supabaseToken
        supabaseBridge.upsertTableRow(
          table = "video_sources",
          payload =
            JSONObject().apply {
              put("id", entity.id)
              put("anime_id", entity.animeId)
              put("season_number", entity.seasonNumber)
              put("episode_number", entity.episodeNumber)
              put("source_name", entity.sourceName)
              put("source_type", entity.sourceType)
              put("url", entity.url)
              put("language", entity.language)
              put("subtitle_language", entity.subtitleLanguage)
              put("quality", entity.quality)
              put("status", entity.status)
              put("is_primary", entity.isPrimary)
              put("priority_order", entity.priorityOrder)
            },
          accessToken = token,
        )
      }
      entity
    }

  suspend fun setPrimarySource(
    adminUserId: String,
    source: VideoSourceEntity,
  ): Result<Unit> =
    runCatching {
      requireAdmin(adminUserId)
      videoSourceDao.clearPrimaryForEpisode(
        source.animeId,
        source.seasonNumber,
        source.episodeNumber,
      )
      videoSourceDao.setPrimary(source.id)
    }

  suspend fun deleteSource(adminUserId: String, sourceId: String): Result<Unit> =
    runCatching {
      requireAdmin(adminUserId)
      videoSourceDao.deleteSource(sourceId)
    }

  private suspend fun requireAdmin(userId: String) {
    val profile = profileDao.getProfileById(userId)
      ?: throw SecurityException("Authentication required")
    if (profile.role != UserRole.ADMIN.name) {
      throw SecurityException("Admin role required to manage streaming sources")
    }
  }
}
