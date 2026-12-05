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
      val now = System.currentTimeMillis()
      list.filter { src ->
        val st = SourceStatus.entries.firstOrNull { it.name == src.status }
        val notExpired = src.expiresAt == null || src.expiresAt <= 0L || src.expiresAt > now
        st != null && st.isPlayable() && notExpired
      }
    }

  fun observePlayableAnimeIds(): Flow<Set<Long>> =
    videoSourceDao.observePlayableAnimeIds().map { it.toSet() }

  fun observeAllSourcesForAnime(animeId: Long): Flow<List<VideoSourceEntity>> =
    videoSourceDao.observeSourcesForAnime(animeId)

  fun observeAllSources(): Flow<List<VideoSourceEntity>> = videoSourceDao.observeAllSources()

  suspend fun reportPlaybackError(sourceId: String, errorMessage: String) {
    if (sourceId.startsWith("offline_")) return
    videoSourceDao.updateSourceHealth(
      sourceId = sourceId,
      status = SourceStatus.TEMPORARILY_UNAVAILABLE.name,
      lastError = errorMessage.take(200),
      verifiedAt = System.currentTimeMillis(),
    )
  }

  suspend fun markSourceVerifiedHealthy(sourceId: String) {
    if (sourceId.startsWith("offline_")) return
    videoSourceDao.updateSourceHealth(
      sourceId = sourceId,
      status = SourceStatus.ACTIVE.name,
      lastError = null,
      verifiedAt = System.currentTimeMillis(),
    )
  }

  suspend fun updateSourceStatus(
    adminUserId: String,
    sourceId: String,
    status: SourceStatus,
    errorNote: String? = null,
  ): Result<Unit> =
    runCatching {
      requireAdmin(adminUserId)
      videoSourceDao.updateSourceHealth(
        sourceId = sourceId,
        status = status.name,
        lastError = errorNote,
        verifiedAt = System.currentTimeMillis(),
      )
    }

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
    introStartMs: Long = 0L,
    introEndMs: Long = 0L,
    outroStartMs: Long = 0L,
    outroEndMs: Long = 0L,
    providerId: String = if (sourceType == SourceType.OFFICIAL_EMBED) "official_embed" else "supabase",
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
          providerId = providerId,
          lastVerifiedAt = if (status.isPlayable()) now else null,
          introStartMs = introStartMs,
          introEndMs = introEndMs,
          outroStartMs = outroStartMs,
          outroEndMs = outroEndMs,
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
              put("provider_id", entity.providerId)
              put("intro_start_ms", entity.introStartMs)
              put("intro_end_ms", entity.introEndMs)
              put("outro_start_ms", entity.outroStartMs)
              put("outro_end_ms", entity.outroEndMs)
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
      if (supabaseBridge.isConfigured) {
        val token = profileDao.getProfileById(adminUserId)?.supabaseToken
        if (!token.isNullOrBlank()) {
          supabaseBridge.deleteTableRow("video_sources", "id=eq.$sourceId", token)
        }
      }
    }

  suspend fun reorderSourcePriority(
    adminUserId: String,
    source: VideoSourceEntity,
    moveUp: Boolean,
  ): Result<Unit> =
    runCatching {
      requireAdmin(adminUserId)
      val siblings =
        videoSourceDao
          .getSourcesForEpisode(source.animeId, source.seasonNumber, source.episodeNumber)
          .sortedWith(compareByDescending<VideoSourceEntity> { it.isPrimary }.thenBy { it.priorityOrder }.thenByDescending { it.createdAt })
          .toMutableList()
      val currentIndex = siblings.indexOfFirst { it.id == source.id }
      if (currentIndex == -1) return@runCatching
      val targetIndex = if (moveUp) currentIndex - 1 else currentIndex + 1
      if (targetIndex !in siblings.indices) return@runCatching

      val swapped = siblings.removeAt(currentIndex)
      siblings.add(targetIndex, swapped)
      siblings.forEachIndexed { idx, item ->
        videoSourceDao.updatePriority(item.id, idx)
      }
    }

  private suspend fun requireAdmin(userId: String) {
    val profile = profileDao.getProfileById(userId)
      ?: throw SecurityException("Authentication required")
    if (profile.role != UserRole.ADMIN.name) {
      throw SecurityException("Admin role required to manage streaming sources")
    }
    if (supabaseBridge.isConfigured) {
      val serverOk = supabaseBridge.verifyAdminOnServer(profile.id, profile.supabaseToken)
      if (!serverOk) {
        throw SecurityException("Server verification failed: Admin privileges required")
      }
    }
  }

  companion object {
    fun validateSourceCompatibility(type: SourceType, url: String): String? {
      val clean = url.trim()
      if (clean.isBlank()) return "أدخل رابط البث بصيغة HTTPS"
      if (!UrlSafetyValidator.isSafeHttpsUrl(clean)) {
        return "الرابط غير صالح أو غير آمن — يجب أن يبدأ بـ https:// ولا يشير لعنوان محلي"
      }
      val path = runCatching { android.net.Uri.parse(clean).path?.lowercase().orEmpty() }.getOrDefault("")
      return when (type) {
        SourceType.DIRECT_MP4 ->
          if (path.endsWith(".m3u8")) "تنبيه: الرابط ينتهي بـ .m3u8 بينما نوع المصدر المختار DIRECT_MP4" else null
        SourceType.HLS_M3U8 ->
          if (path.endsWith(".mp4")) "تنبيه: الرابط ينتهي بـ .mp4 بينما نوع المصدر المختار HLS_M3U8" else null
        SourceType.DASH_MPD ->
          if (path.endsWith(".html") || path.endsWith(".php")) "تنبيه: الرابط يشير لصفحة ويب وليس ملف DASH (.mpd)" else null
        SourceType.OFFICIAL_EMBED -> null
      }
    }
  }
}
