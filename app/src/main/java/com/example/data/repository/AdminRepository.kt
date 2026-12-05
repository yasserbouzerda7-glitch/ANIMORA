package com.example.data.repository

import androidx.room.withTransaction
import com.example.core.network.SupabaseBridge
import com.example.core.security.UrlSafetyValidator
import com.example.data.local.AccountStatus
import com.example.data.local.AnimeDao
import com.example.data.local.AnimeEntity
import com.example.data.local.AnimoraDatabase
import com.example.data.local.AppSettingsDao
import com.example.data.local.AppSettingsEntity
import com.example.data.local.AuditLogDao
import com.example.data.local.AuditLogEntity
import com.example.data.local.CommentEntity
import com.example.data.local.CommunityDao
import com.example.data.local.EpisodeEntity
import com.example.data.local.EpisodeIssueReportDao
import com.example.data.local.ManagedSeasonEntity
import com.example.data.local.ProfileDao
import com.example.data.local.ProfileEntity
import com.example.data.local.ReportEntity
import com.example.data.local.ReportStatus
import com.example.data.local.SeasonAndEpisodeDao
import com.example.data.local.SourceHealthDao
import com.example.data.local.SyncLogDao
import com.example.data.local.SyncLogEntity
import com.example.data.local.UserRole
import com.example.data.local.VideoSourceDao
import com.example.data.model.AnimeSummary
import com.example.data.model.toEntity
import java.util.UUID
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import org.json.JSONArray
import org.json.JSONObject

data class AdminStats(
  val totalUsers: Int,
  val totalAnimeCached: Int,
  val totalSeasons: Int = 0,
  val totalEpisodes: Int = 0,
  val totalVideoSources: Int,
  val activeVideoSources: Int = 0,
  val disabledOrBrokenSources: Int = 0,
  val totalComments: Int,
  val openReports: Int,
  val openEpisodeIssueReports: Int = 0,
  val failingHealthChecks: Int = 0,
)

enum class BulkConflictPolicy {
  SKIP_DUPLICATES,
  UPDATE_EXISTING,
}

data class BulkEpisodeResult(
  val seasonNumber: Int,
  val requestedCount: Int,
  val createdCount: Int,
  val updatedCount: Int,
  val skippedCount: Int,
  val failedItems: List<String> = emptyList(),
)

class DuplicateAnimeConflictException(
  val existingAnime: AnimeEntity,
  message: String,
) : IllegalStateException(message)

class AdminRepository(
  private val profileDao: ProfileDao,
  private val animeDao: AnimeDao,
  private val seasonAndEpisodeDao: SeasonAndEpisodeDao,
  private val videoSourceDao: VideoSourceDao,
  private val communityDao: CommunityDao,
  private val appSettingsDao: AppSettingsDao,
  private val auditLogDao: AuditLogDao? = null,
  private val syncLogDao: SyncLogDao? = null,
  private val supabaseBridge: SupabaseBridge? = null,
  private val database: AnimoraDatabase? = null,
  private val sourceHealthDao: SourceHealthDao? = null,
  private val episodeIssueReportDao: EpisodeIssueReportDao? = null,
) {
  fun observeAllUsers(): Flow<List<ProfileEntity>> = profileDao.observeAllProfiles()

  fun observeAllReports(): Flow<List<ReportEntity>> = communityDao.observeAllReports()

  fun observeRecentComments(): Flow<List<CommentEntity>> = communityDao.observeRecentComments()

  fun observeAllSettings(): Flow<List<AppSettingsEntity>> = appSettingsDao.observeAllSettings()

  fun observeAuditLogs(): Flow<List<AuditLogEntity>> =
    auditLogDao?.observeAuditLogs() ?: flowOf(emptyList())

  fun observeSyncLogs(): Flow<List<SyncLogEntity>> =
    syncLogDao?.observeSyncLogs() ?: flowOf(emptyList())

  private suspend fun <T> runInTransaction(block: suspend () -> T): T {
    val db = database
    return if (db != null) db.withTransaction { block() } else block()
  }

  suspend fun loadStats(adminUserId: String): Result<AdminStats> =
    runCatching {
      requireAdmin(adminUserId)
      AdminStats(
        totalUsers = profileDao.countUsers(),
        totalAnimeCached = animeDao.countAnime(),
        totalSeasons = seasonAndEpisodeDao.countManagedSeasons(),
        totalEpisodes = seasonAndEpisodeDao.countEpisodes(),
        totalVideoSources = videoSourceDao.countSources(),
        activeVideoSources = videoSourceDao.countActiveSources(),
        disabledOrBrokenSources = videoSourceDao.countInactiveOrBrokenSources(),
        totalComments = communityDao.countComments(),
        openReports = communityDao.countOpenReports(),
        openEpisodeIssueReports = episodeIssueReportDao?.countOpenReports() ?: 0,
        failingHealthChecks = sourceHealthDao?.countFailingStatuses() ?: 0,
      )
    }

  suspend fun setFeaturedAnime(
    adminUserId: String,
    animeId: Long,
    featured: Boolean,
  ): Result<Unit> =
    runCatching {
      val admin = requireAdmin(adminUserId)
      animeDao.setFeatured(animeId, featured)
      recordAudit(admin, "SET_FEATURED", "ANIME", animeId.toString(), "featured=$featured")
    }

  suspend fun upsertAnime(
    adminUserId: String,
    anime: AnimeEntity,
    allowOverwrite: Boolean = true,
  ): Result<Unit> =
    runCatching {
      val admin = requireAdmin(adminUserId)
      require(anime.id > 0L) { "معرّف الأنمي غير صالح" }
      require(anime.titleRomaji.isNotBlank()) { "عنوان الأنمي مطلوب" }
      val cleanCover = anime.coverImageUrl?.trim()?.takeIf { it.isNotBlank() }
      if (cleanCover != null) {
        require(UrlSafetyValidator.isSafeHttpsUrl(cleanCover)) {
          "رابط صورة الغلاف يجب أن يكون رابط HTTPS آمن"
        }
      }
      val cleanBanner = anime.bannerImageUrl?.trim()?.takeIf { it.isNotBlank() }
      if (cleanBanner != null) {
        require(UrlSafetyValidator.isSafeHttpsUrl(cleanBanner)) {
          "رابط صورة البانر يجب أن يكون رابط HTTPS آمن"
        }
      }

      val existingById = animeDao.getAnimeById(anime.id)
      val existingByMal = anime.malId?.let { animeDao.getAnimeByMalId(it) }?.takeIf { it.id != anime.id }
      if (!allowOverwrite) {
        if (existingById != null) {
          throw DuplicateAnimeConflictException(
            existingById,
            "الأنمي بالمعرّف ${anime.id} موجود مسبقاً (${existingById.titleEnglish ?: existingById.titleRomaji})",
          )
        }
        if (existingByMal != null) {
          throw DuplicateAnimeConflictException(
            existingByMal,
            "يوجد أنمي مسجل بنفس معرّف MAL (${anime.malId}): ${existingByMal.titleEnglish ?: existingByMal.titleRomaji}",
          )
        }
      }

      val cleanEntity =
        anime.copy(
          titleRomaji = anime.titleRomaji.trim(),
          titleEnglish = anime.titleEnglish?.trim()?.takeIf { it.isNotBlank() },
          titleNative = anime.titleNative?.trim()?.takeIf { it.isNotBlank() },
          coverImageUrl = cleanCover,
          bannerImageUrl = cleanBanner ?: cleanCover,
          synopsis = anime.synopsis.trim(),
          studio = anime.studio?.trim()?.takeIf { it.isNotBlank() },
          updatedAt = System.currentTimeMillis(),
        )

      runInTransaction {
        animeDao.upsertAnime(cleanEntity)
        if (seasonAndEpisodeDao.getManagedSeason(cleanEntity.id, 1) == null) {
          seasonAndEpisodeDao.upsertManagedSeason(
            ManagedSeasonEntity(
              id = "${cleanEntity.id}_1",
              animeId = cleanEntity.id,
              seasonNumber = 1,
              title = "الموسم 1",
              releaseYear = cleanEntity.seasonYear,
              episodeCountHint = cleanEntity.episodesCount,
              coverImageUrl = cleanEntity.coverImageUrl,
              status = cleanEntity.status,
            )
          )
        }
      }
      syncAnimeToSupabase(admin, cleanEntity)
      recordAudit(admin, "UPSERT_ANIME", "ANIME", cleanEntity.id.toString(), cleanEntity.titleRomaji)
    }

  suspend fun importAnimeFromAniList(
    adminUserId: String,
    summary: AnimeSummary,
    overwriteExisting: Boolean = false,
  ): Result<AnimeEntity> =
    runCatching {
      val admin = requireAdmin(adminUserId)
      val existingById = animeDao.getAnimeById(summary.id)
      val existingByMal =
        summary.malId?.let { animeDao.getAnimeByMalId(it) }?.takeIf { it.id != summary.id }
      val duplicate = existingById ?: existingByMal
      if (duplicate != null && !overwriteExisting) {
        throw DuplicateAnimeConflictException(
          duplicate,
          "العمل «${duplicate.titleEnglish ?: duplicate.titleRomaji}» موجود بالفعل في الكتالوج (#${duplicate.id})",
        )
      }

      val entity =
        summary.toEntity(
          existingFeatured = duplicate?.isFeatured ?: summary.isFeatured,
          existingTrailerUrl = duplicate?.trailerUrl,
          existingTrailerSite = duplicate?.trailerSite,
          existingTrailerThumb = duplicate?.trailerThumbnailUrl,
        )
      runInTransaction {
        animeDao.upsertAnime(entity)
        if (seasonAndEpisodeDao.getManagedSeason(entity.id, 1) == null) {
          seasonAndEpisodeDao.upsertManagedSeason(
            ManagedSeasonEntity(
              id = "${entity.id}_1",
              animeId = entity.id,
              seasonNumber = 1,
              title = "الموسم 1",
              releaseYear = entity.seasonYear,
              episodeCountHint = entity.episodesCount,
              coverImageUrl = entity.coverImageUrl,
              status = entity.status,
            )
          )
        }
      }
      syncAnimeToSupabase(admin, entity)
      recordAudit(
        admin,
        "IMPORT_ANILIST_ANIME",
        "ANIME",
        entity.id.toString(),
        "${entity.titleRomaji} (overwrite=$overwriteExisting)",
      )
      entity
    }

  suspend fun deleteAnime(adminUserId: String, animeId: Long): Result<Unit> =
    runCatching {
      val admin = requireAdmin(adminUserId)
      runInTransaction {
        sourceHealthDao?.deleteStatusesForAnime(animeId)
        videoSourceDao.deleteSourcesForAnime(animeId)
        seasonAndEpisodeDao.deleteEpisodesForAnime(animeId)
        seasonAndEpisodeDao.deleteManagedSeasonsForAnime(animeId)
        seasonAndEpisodeDao.deleteRelatedSeasonsForAnime(animeId)
        animeDao.deleteAnimeById(animeId)
      }
      val token = admin.supabaseToken
      if (supabaseBridge?.isConfigured == true && !token.isNullOrBlank()) {
        supabaseBridge.deleteTableRow("anime", "id=eq.$animeId", token)
      }
      recordAudit(admin, "DELETE_ANIME", "ANIME", animeId.toString(), "حذف شامل مع المواسم والحلقات والمصادر")
    }

  suspend fun upsertManagedSeason(
    adminUserId: String,
    animeId: Long,
    seasonNumber: Int,
    title: String,
    releaseYear: Int? = null,
    synopsis: String = "",
    coverUrl: String? = null,
    status: String = "FINISHED",
    episodeCountHint: Int? = null,
    isEdit: Boolean = false,
  ): Result<ManagedSeasonEntity> =
    runCatching {
      val admin = requireAdmin(adminUserId)
      require(seasonNumber >= 1) { "رقم الموسم يجب أن يكون 1 أو أكبر" }
      val cleanTitle = title.trim().ifBlank { "الموسم $seasonNumber" }
      require(animeDao.getAnimeById(animeId) != null) { "الأنمي المحدد غير موجود في الكتالوج" }
      val cleanCover = coverUrl?.trim()?.takeIf { it.isNotBlank() }
      if (cleanCover != null) {
        require(UrlSafetyValidator.isSafeHttpsUrl(cleanCover)) {
          "رابط غلاف الموسم يجب أن يكون HTTPS آمن"
        }
      }

      val existing = seasonAndEpisodeDao.getManagedSeason(animeId, seasonNumber)
      if (!isEdit && existing != null) {
        error("الموسم رقم $seasonNumber مسجل مسبقاً لهذا الأنمي")
      }

      val entity =
        ManagedSeasonEntity(
          id = "${animeId}_$seasonNumber",
          animeId = animeId,
          seasonNumber = seasonNumber,
          title = cleanTitle,
          synopsis = synopsis.trim(),
          releaseYear = releaseYear,
          episodeCountHint = episodeCountHint ?: existing?.episodeCountHint,
          coverImageUrl = cleanCover ?: existing?.coverImageUrl,
          status = status,
          updatedAt = System.currentTimeMillis(),
        )
      seasonAndEpisodeDao.upsertManagedSeason(entity)
      syncSeasonToSupabase(admin, entity)
      recordAudit(
        admin,
        if (isEdit) "UPDATE_SEASON" else "CREATE_SEASON",
        "SEASON",
        entity.id,
        "$cleanTitle (S$seasonNumber)",
      )
      entity
    }

  suspend fun deleteManagedSeason(
    adminUserId: String,
    animeId: Long,
    seasonNumber: Int,
    deleteEpisodesAndSources: Boolean = true,
  ): Result<Unit> =
    runCatching {
      val admin = requireAdmin(adminUserId)
      val seasonId = "${animeId}_$seasonNumber"
      runInTransaction {
        seasonAndEpisodeDao.deleteManagedSeason(seasonId)
        if (deleteEpisodesAndSources) {
          videoSourceDao.deleteSourcesForSeason(animeId, seasonNumber)
          seasonAndEpisodeDao.deleteEpisodesForSeason(animeId, seasonNumber)
        }
      }
      val token = admin.supabaseToken
      if (supabaseBridge?.isConfigured == true && !token.isNullOrBlank()) {
        supabaseBridge.deleteTableRow("managed_seasons", "id=eq.$seasonId", token)
      }
      recordAudit(
        admin,
        "DELETE_SEASON",
        "SEASON",
        seasonId,
        "cascade=$deleteEpisodesAndSources",
      )
    }

  suspend fun upsertEpisode(
    adminUserId: String,
    episode: EpisodeEntity,
    isEdit: Boolean = true,
  ): Result<Unit> =
    runCatching {
      val admin = requireAdmin(adminUserId)
      require(episode.seasonNumber >= 1 && episode.episodeNumber >= 1) {
        "رقم الموسم ورقم الحلقة يجب أن يكونا 1 أو أكبر"
      }
      require(animeDao.getAnimeById(episode.animeId) != null) {
        "الأنمي المحدد غير موجود في الكتالوج"
      }
      val cleanThumb = episode.thumbnailUrl?.trim()?.takeIf { it.isNotBlank() }
      if (cleanThumb != null) {
        require(UrlSafetyValidator.isSafeHttpsUrl(cleanThumb)) {
          "رابط صورة الحلقة يجب أن يكون رابط HTTPS آمن"
        }
      }

      val existing =
        seasonAndEpisodeDao.getEpisode(
          episode.animeId,
          episode.seasonNumber,
          episode.episodeNumber,
        )
      if (!isEdit && existing != null) {
        error("الحلقة رقم ${episode.episodeNumber} في الموسم ${episode.seasonNumber} موجودة مسبقاً")
      }

      val cleanEpisode =
        episode.copy(
          id = "${episode.animeId}_${episode.seasonNumber}_${episode.episodeNumber}",
          title = episode.title?.trim()?.takeIf { it.isNotBlank() },
          thumbnailUrl = cleanThumb,
          airDate = episode.airDate?.trim()?.takeIf { it.isNotBlank() },
          synopsis = episode.synopsis?.trim()?.takeIf { it.isNotBlank() },
          durationSeconds = episode.durationSeconds.coerceIn(60, 18_000),
          updatedAt = System.currentTimeMillis(),
        )

      runInTransaction {
        ensureManagedSeasonExistsLocked(cleanEpisode.animeId, cleanEpisode.seasonNumber)
        seasonAndEpisodeDao.upsertEpisode(cleanEpisode)
      }
      syncEpisodeToSupabase(admin, cleanEpisode)
      recordAudit(
        admin,
        if (isEdit) "UPSERT_EPISODE" else "CREATE_EPISODE",
        "EPISODE",
        cleanEpisode.id,
        "S${cleanEpisode.seasonNumber}E${cleanEpisode.episodeNumber}",
      )
    }

  suspend fun bulkCreateEpisodes(
    adminUserId: String,
    animeId: Long,
    seasonNumber: Int,
    startEpisode: Int,
    endEpisode: Int,
    titlePattern: String = "الحلقة {n}",
    durationMinutes: Int = 24,
    thumbnailUrl: String? = null,
    airDate: String? = null,
    conflictPolicy: BulkConflictPolicy = BulkConflictPolicy.SKIP_DUPLICATES,
  ): Result<BulkEpisodeResult> =
    runCatching {
      val admin = requireAdmin(adminUserId)
      require(animeDao.getAnimeById(animeId) != null) { "الأنمي المحدد غير موجود في الكتالوج" }
      require(seasonNumber >= 1) { "رقم الموسم يجب أن يكون 1 أو أكبر" }
      require(startEpisode >= 1) { "رقم الحلقة الأولى يجب أن يكون 1 أو أكبر" }
      require(endEpisode >= startEpisode) { "رقم الحلقة الأخيرة يجب أن يساوي أو يتجاوز رقم البداية" }
      val totalRequested = endEpisode - startEpisode + 1
      require(totalRequested <= 500) { "الحد الأقصى للدفعة الواحدة هو 500 حلقة" }

      val cleanThumb = thumbnailUrl?.trim()?.takeIf { it.isNotBlank() }
      if (cleanThumb != null) {
        require(UrlSafetyValidator.isSafeHttpsUrl(cleanThumb)) {
          "رابط الصورة المصغرة يجب أن يكون HTTPS آمن"
        }
      }
      val cleanPattern = titlePattern.trim().ifBlank { "الحلقة {n}" }
      val cleanDurationSec = (durationMinutes.coerceIn(1, 300)) * 60
      val cleanAirDate = airDate?.trim()?.takeIf { it.isNotBlank() }

      val result =
        runInTransaction {
          ensureManagedSeasonExistsLocked(animeId, seasonNumber)
          val existingByNumber =
            seasonAndEpisodeDao.getEpisodesForSeason(animeId, seasonNumber).associateBy {
              it.episodeNumber
            }

          var created = 0
          var updated = 0
          var skipped = 0
          val failed = mutableListOf<String>()
          val toSave = mutableListOf<EpisodeEntity>()
          val now = System.currentTimeMillis()

          for (epNum in startEpisode..endEpisode) {
            val prev = existingByNumber[epNum]
            val formattedTitle =
              if (cleanPattern.contains("{n}")) {
                cleanPattern.replace("{n}", epNum.toString())
              } else {
                "$cleanPattern $epNum"
              }
            if (prev != null) {
              when (conflictPolicy) {
                BulkConflictPolicy.SKIP_DUPLICATES -> {
                  skipped++
                }
                BulkConflictPolicy.UPDATE_EXISTING -> {
                  toSave.add(
                    prev.copy(
                      title = formattedTitle,
                      thumbnailUrl = cleanThumb ?: prev.thumbnailUrl,
                      durationSeconds = cleanDurationSec,
                      airDate = cleanAirDate ?: prev.airDate,
                      updatedAt = now,
                    )
                  )
                  updated++
                }
              }
            } else {
              toSave.add(
                EpisodeEntity(
                  id = "${animeId}_${seasonNumber}_$epNum",
                  animeId = animeId,
                  seasonNumber = seasonNumber,
                  episodeNumber = epNum,
                  title = formattedTitle,
                  thumbnailUrl = cleanThumb,
                  durationSeconds = cleanDurationSec,
                  airDate = cleanAirDate,
                  updatedAt = now,
                )
              )
              created++
            }
          }

          if (toSave.isNotEmpty()) {
            seasonAndEpisodeDao.upsertEpisodes(toSave)
          }

          BulkEpisodeResult(
            seasonNumber = seasonNumber,
            requestedCount = totalRequested,
            createdCount = created,
            updatedCount = updated,
            skippedCount = skipped,
            failedItems = failed,
          )
        }

      recordAudit(
        admin,
        "BULK_CREATE_EPISODES",
        "SEASON",
        "${animeId}_$seasonNumber",
        "range=$startEpisode..$endEpisode policy=${conflictPolicy.name} created=${result.createdCount} updated=${result.updatedCount} skipped=${result.skippedCount}",
      )
      result
    }

  private suspend fun ensureManagedSeasonExistsLocked(animeId: Long, seasonNumber: Int) {
    if (seasonAndEpisodeDao.getManagedSeason(animeId, seasonNumber) == null) {
      val anime = animeDao.getAnimeById(animeId)
      seasonAndEpisodeDao.upsertManagedSeason(
        ManagedSeasonEntity(
          id = "${animeId}_$seasonNumber",
          animeId = animeId,
          seasonNumber = seasonNumber,
          title = "الموسم $seasonNumber",
          releaseYear = if (seasonNumber == 1) anime?.seasonYear else null,
          coverImageUrl = anime?.coverImageUrl,
          status = anime?.status ?: "FINISHED",
        )
      )
    }
  }

  suspend fun deleteEpisode(adminUserId: String, episodeId: String): Result<Unit> =
    runCatching {
      val admin = requireAdmin(adminUserId)
      seasonAndEpisodeDao.deleteEpisode(episodeId)
      val token = admin.supabaseToken
      if (supabaseBridge?.isConfigured == true && !token.isNullOrBlank()) {
        supabaseBridge.deleteTableRow("episodes", "id=eq.$episodeId", token)
      }
      recordAudit(admin, "DELETE_EPISODE", "EPISODE", episodeId, "")
    }

  suspend fun updateUserRole(
    adminUserId: String,
    targetUserId: String,
    newRole: UserRole,
  ): Result<Unit> =
    runCatching {
      val admin = requireAdmin(adminUserId)
      if (adminUserId == targetUserId && newRole != UserRole.ADMIN) {
        error("لا يمكن للمشرف سحب صلاحية الإشراف من نفسه")
      }
      profileDao.updateRole(targetUserId, newRole.name)
      val token = admin.supabaseToken
      if (supabaseBridge?.isConfigured == true && !token.isNullOrBlank()) {
        supabaseBridge.patchProfileAdminFields(
          targetUserId = targetUserId,
          role = newRole.name,
          accessToken = token,
        )
      }
      recordAudit(admin, "UPDATE_ROLE", "USER", targetUserId, "role=${newRole.name}")
    }

  suspend fun updateUserAccountStatus(
    adminUserId: String,
    targetUserId: String,
    newStatus: AccountStatus,
  ): Result<Unit> =
    runCatching {
      val admin = requireAdmin(adminUserId)
      if (adminUserId == targetUserId && newStatus == AccountStatus.SUSPENDED) {
        error("لا يمكن للمشرف تعليق حسابه الشخصي")
      }
      profileDao.updateAccountStatus(targetUserId, newStatus.name)
      val token = admin.supabaseToken
      if (supabaseBridge?.isConfigured == true && !token.isNullOrBlank()) {
        supabaseBridge.patchProfileAdminFields(
          targetUserId = targetUserId,
          accountStatus = newStatus.name,
          accessToken = token,
        )
      }
      recordAudit(admin, "UPDATE_ACCOUNT_STATUS", "USER", targetUserId, "status=${newStatus.name}")
    }

  suspend fun resolveReport(
    adminUserId: String,
    reportId: String,
    newStatus: ReportStatus,
    deleteReportedCommentId: String? = null,
  ): Result<Unit> =
    runCatching {
      val admin = requireAdmin(adminUserId)
      communityDao.updateReportStatus(reportId, newStatus.name)
      if (!deleteReportedCommentId.isNullOrBlank()) {
        communityDao.deleteComment(deleteReportedCommentId)
      }
      recordAudit(admin, "RESOLVE_REPORT", "REPORT", reportId, "status=${newStatus.name}")
    }

  suspend fun deleteCommentAsAdmin(adminUserId: String, commentId: String): Result<Unit> =
    runCatching {
      val admin = requireAdmin(adminUserId)
      communityDao.deleteComment(commentId)
      recordAudit(admin, "DELETE_COMMENT", "COMMENT", commentId, "")
    }

  suspend fun updateAppSetting(adminUserId: String, key: String, value: String): Result<Unit> =
    runCatching {
      val admin = requireAdmin(adminUserId)
      require(key.isNotBlank()) { "مفتاح الإعداد مطلوب" }
      appSettingsDao.upsertSetting(AppSettingsEntity(key = key.trim(), value = value.trim()))
      recordAudit(admin, "UPDATE_SETTING", "SETTING", key.trim(), value.trim())
    }

  private suspend fun syncAnimeToSupabase(admin: ProfileEntity, anime: AnimeEntity) {
    val token = admin.supabaseToken
    if (supabaseBridge?.isConfigured != true || token.isNullOrBlank()) return
    val genresArr = JSONArray()
    anime.genresCsv.split(",").map { it.trim() }.filter { it.isNotEmpty() }.forEach { genresArr.put(it) }
    supabaseBridge.upsertTableRow(
      table = "anime",
      payload =
        JSONObject().apply {
          put("id", anime.id)
          put("mal_id", anime.malId ?: JSONObject.NULL)
          put("title_romaji", anime.titleRomaji)
          put("title_english", anime.titleEnglish ?: JSONObject.NULL)
          put("title_native", anime.titleNative ?: JSONObject.NULL)
          put("cover_image_url", anime.coverImageUrl ?: JSONObject.NULL)
          put("banner_image_url", anime.bannerImageUrl ?: JSONObject.NULL)
          put("synopsis", anime.synopsis)
          put("format", anime.format)
          put("genres", genresArr)
          put("season", anime.season ?: JSONObject.NULL)
          put("season_year", anime.seasonYear ?: JSONObject.NULL)
          put("episodes_count", anime.episodesCount ?: JSONObject.NULL)
          put("status", anime.status)
          put("average_score", anime.averageScore)
          put("popularity", anime.popularity)
          put("studio", anime.studio ?: JSONObject.NULL)
          put("is_featured", anime.isFeatured)
        },
      accessToken = token,
    )
  }

  private suspend fun syncSeasonToSupabase(admin: ProfileEntity, season: ManagedSeasonEntity) {
    val token = admin.supabaseToken
    if (supabaseBridge?.isConfigured != true || token.isNullOrBlank()) return
    supabaseBridge.upsertTableRow(
      table = "managed_seasons",
      payload =
        JSONObject().apply {
          put("id", season.id)
          put("anime_id", season.animeId)
          put("season_number", season.seasonNumber)
          put("title", season.title)
          put("synopsis", season.synopsis)
          put("release_year", season.releaseYear ?: JSONObject.NULL)
          put("episode_count_hint", season.episodeCountHint ?: JSONObject.NULL)
          put("cover_image_url", season.coverImageUrl ?: JSONObject.NULL)
          put("status", season.status)
        },
      accessToken = token,
    )
  }

  private suspend fun syncEpisodeToSupabase(admin: ProfileEntity, episode: EpisodeEntity) {
    val token = admin.supabaseToken
    if (supabaseBridge?.isConfigured != true || token.isNullOrBlank()) return
    supabaseBridge.upsertTableRow(
      table = "episodes",
      payload =
        JSONObject().apply {
          put("id", episode.id)
          put("anime_id", episode.animeId)
          put("season_number", episode.seasonNumber)
          put("episode_number", episode.episodeNumber)
          put("title", episode.title ?: JSONObject.NULL)
          put("thumbnail_url", episode.thumbnailUrl ?: JSONObject.NULL)
          put("duration_seconds", episode.durationSeconds)
          put("air_date", episode.airDate ?: JSONObject.NULL)
          put("synopsis", episode.synopsis ?: JSONObject.NULL)
        },
      accessToken = token,
    )
  }

  suspend fun <T> runAuthorizedProviderAction(
    adminUserId: String,
    auditAction: String,
    targetId: String,
    detailsForResult: (T) -> String,
    block: suspend () -> T,
  ): Result<T> =
    runCatching {
      val admin = requireAdmin(adminUserId)
      val value = block()
      recordAudit(admin, auditAction, "PROVIDER", targetId, detailsForResult(value))
      value
    }

  private suspend fun recordAudit(
    admin: ProfileEntity,
    action: String,
    targetType: String,
    targetId: String,
    details: String,
  ) {
    val log =
      AuditLogEntity(
        id = UUID.randomUUID().toString(),
        adminUserId = admin.id,
        adminUsername = admin.username,
        action = action,
        targetType = targetType,
        targetId = targetId,
        details = details,
      )
    auditLogDao?.insertLog(log)
    val token = admin.supabaseToken
    if (supabaseBridge?.isConfigured == true && !token.isNullOrBlank()) {
      supabaseBridge.upsertTableRow(
        table = "audit_logs",
        payload =
          JSONObject().apply {
            put("id", log.id)
            put("admin_user_id", log.adminUserId)
            put("admin_username", log.adminUsername)
            put("action", log.action)
            put("target_type", log.targetType)
            put("target_id", log.targetId)
            put("details", log.details)
          },
        accessToken = token,
      )
    }
  }

  private suspend fun requireAdmin(userId: String): ProfileEntity {
    val profile =
      profileDao.getProfileById(userId) ?: throw SecurityException("Authentication required")
    if (profile.role != UserRole.ADMIN.name) {
      throw SecurityException("Admin privileges required")
    }
    if (supabaseBridge?.isConfigured == true) {
      val serverOk = supabaseBridge.verifyAdminOnServer(profile.id, profile.supabaseToken)
      if (!serverOk) {
        throw SecurityException("Server verification failed: Admin privileges required")
      }
    }
    return profile
  }
}

