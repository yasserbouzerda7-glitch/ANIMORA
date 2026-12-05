package com.example.data.repository

import com.example.core.health.SourceDiagnosticResult
import com.example.core.health.SourceHealthChecker
import com.example.core.network.SupabaseBridge
import com.example.data.local.AnimeDao
import com.example.data.local.AppSettingsDao
import com.example.data.local.AppSettingsEntity
import com.example.data.local.AuditLogDao
import com.example.data.local.AuditLogEntity
import com.example.data.local.EpisodeIssueReportDao
import com.example.data.local.EpisodeIssueReportEntity
import com.example.data.local.EpisodeIssueReportStatus
import com.example.data.local.HealthCheckOrigin
import com.example.data.local.HealthFailureCategory
import com.example.data.local.ProfileDao
import com.example.data.local.ProfileEntity
import com.example.data.local.SourceHealthDao
import com.example.data.local.SourceHealthState
import com.example.data.local.SourceHealthStatusEntity
import com.example.data.local.SourceStatus
import com.example.data.local.UserRole
import com.example.data.local.VideoSourceDao
import com.example.data.local.VideoSourceEntity
import java.util.UUID
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import org.json.JSONArray
import org.json.JSONObject

object EpisodeReportReasons {
  const val PLAYBACK_FAILED = "PLAYBACK_FAILED"
  const val BROKEN_EMBED = "BROKEN_EMBED"
  const val AUDIO_SUBTITLE_ISSUE = "AUDIO_SUBTITLE_ISSUE"
  const val WRONG_EPISODE = "WRONG_EPISODE"
  const val SLOW_OR_BUFFERING = "SLOW_OR_BUFFERING"
  const val OTHER = "OTHER"

  fun labelAr(code: String): String =
    when (code) {
      PLAYBACK_FAILED -> "الحلقة لا تعمل / تعذر التشغيل"
      BROKEN_EMBED -> "مشغل التضمين معطل أو محجوب"
      AUDIO_SUBTITLE_ISSUE -> "مشكلة في الصوت أو الترجمة"
      WRONG_EPISODE -> "رقم أو محتوى الحلقة غير مطابق"
      SLOW_OR_BUFFERING -> "تقطيع شديد أو بطء في المصدر"
      else -> "مشكلة أخرى"
    }
}

class CooldownActiveException(
  val remainingSeconds: Long,
  message: String,
) : IllegalStateException(message)

data class BatchHealthCheckSummary(
  val testedCount: Int,
  val verifiedCount: Int,
  val embedReachableCount: Int,
  val failingCount: Int,
  val skippedCooldownCount: Int,
)

class SourceHealthRepository(
  private val sourceHealthDao: SourceHealthDao,
  private val episodeIssueReportDao: EpisodeIssueReportDao,
  private val videoSourceDao: VideoSourceDao,
  private val animeDao: AnimeDao,
  private val profileDao: ProfileDao,
  private val healthChecker: SourceHealthChecker,
  private val appSettingsDao: AppSettingsDao? = null,
  private val auditLogDao: AuditLogDao? = null,
  private val supabaseBridge: SupabaseBridge? = null,
  private val perSourceCooldownMs: Long = DEFAULT_PER_SOURCE_COOLDOWN_MS,
  private val userReportDuplicateWindowMs: Long = DEFAULT_USER_REPORT_COOLDOWN_MS,
) {
  private val checkSemaphore = Semaphore(permits = 2)

  private val _timeoutSeconds = MutableStateFlow(SourceHealthChecker.DEFAULT_TIMEOUT_SECONDS)
  val timeoutSeconds: StateFlow<Int> = _timeoutSeconds.asStateFlow()

  fun observeAllHealthStatuses(): Flow<List<SourceHealthStatusEntity>> =
    sourceHealthDao.observeAllStatuses()

  fun observeHealthStatusesForAnime(animeId: Long): Flow<Map<String, SourceHealthStatusEntity>> =
    sourceHealthDao.observeStatusesForAnime(animeId).map { list ->
      list.associateBy { it.sourceId }
    }

  fun observeAllEpisodeReports(): Flow<List<EpisodeIssueReportEntity>> =
    episodeIssueReportDao.observeAllReports()

  fun observeOpenEpisodeReportsCount(): Flow<Int> =
    episodeIssueReportDao.observeOpenReportsCount()

  suspend fun refreshTimeoutSetting(): Int {
    val saved = appSettingsDao?.getSetting(KEY_HEALTH_CHECK_TIMEOUT_SEC)?.toIntOrNull()
    val clamped =
      (saved ?: SourceHealthChecker.DEFAULT_TIMEOUT_SECONDS)
        .coerceIn(SourceHealthChecker.MIN_TIMEOUT_SECONDS, SourceHealthChecker.MAX_TIMEOUT_SECONDS)
    _timeoutSeconds.value = clamped
    return clamped
  }

  suspend fun updateTimeoutSeconds(adminUserId: String, seconds: Int): Result<Int> =
    runCatching {
      val admin = requireAdmin(adminUserId)
      val clamped =
        seconds.coerceIn(
          SourceHealthChecker.MIN_TIMEOUT_SECONDS,
          SourceHealthChecker.MAX_TIMEOUT_SECONDS,
        )
      appSettingsDao?.upsertSetting(
        AppSettingsEntity(
          key = KEY_HEALTH_CHECK_TIMEOUT_SEC,
          value = clamped.toString(),
        )
      )
      _timeoutSeconds.value = clamped
      recordAudit(admin, "UPDATE_HEALTH_CHECK_TIMEOUT", "SETTING", KEY_HEALTH_CHECK_TIMEOUT_SEC, "${clamped}s")
      clamped
    }

  /**
   * User-facing report ("الحلقة لا تعمل").
   * Never marks an active source permanently broken from a single report.
   * Enforces per-reporter duplicate cooldown and avoids exposing PII in public views.
   */
  suspend fun submitUserEpisodeReport(
    reporterUserId: String?,
    animeId: Long,
    seasonNumber: Int,
    episodeNumber: Int,
    sourceId: String?,
    reasonCode: String,
    note: String = "",
  ): Result<EpisodeIssueReportEntity> =
    runCatching {
      val cleanReporter = reporterUserId?.trim()?.takeIf { it.isNotBlank() } ?: "anon_viewer"
      require(animeId > 0L && seasonNumber >= 1 && episodeNumber >= 1) {
        "بيانات الحلقة غير صالحة للبلاغ"
      }
      val cleanNote = note.trim().take(400)
      val cleanReason = reasonCode.trim().ifBlank { EpisodeReportReasons.PLAYBACK_FAILED }
      val now = System.currentTimeMillis()
      val sinceMs = now - userReportDuplicateWindowMs

      val duplicate =
        episodeIssueReportDao.getRecentDuplicateReport(
          reporterId = cleanReporter,
          animeId = animeId,
          seasonNumber = seasonNumber,
          episodeNumber = episodeNumber,
          sourceId = sourceId,
          sinceMs = sinceMs,
        )
      if (duplicate != null) {
        error("تم استلام بلاغك لهذه الحلقة مؤخراً وهو قيد المراجعة. يرجى الانتظار قبل إرسال بلاغ مكرر.")
      }

      val source = sourceId?.let { videoSourceDao.getSourceById(it) }
      val report =
        EpisodeIssueReportEntity(
          id = UUID.randomUUID().toString(),
          animeId = animeId,
          seasonNumber = seasonNumber,
          episodeNumber = episodeNumber,
          sourceId = source?.id ?: sourceId,
          providerId = source?.providerId,
          reporterId = cleanReporter,
          reasonCode = cleanReason,
          note = cleanNote,
          status = EpisodeIssueReportStatus.OPEN.name,
          createdAt = now,
        )
      episodeIssueReportDao.upsertReport(report)

      if (source != null) {
        updateAggregatedHealthFromReport(source, now)
      }

      if (supabaseBridge?.isConfigured == true) {
        val token = reporterUserId?.let { profileDao.getProfileById(it)?.supabaseToken }
        supabaseBridge.upsertTableRow(
          table = "episode_issue_reports",
          payload =
            JSONObject().apply {
              put("id", report.id)
              put("anime_id", report.animeId)
              put("season_number", report.seasonNumber)
              put("episode_number", report.episodeNumber)
              put("source_id", report.sourceId ?: JSONObject.NULL)
              put("provider_id", report.providerId ?: JSONObject.NULL)
              put("reporter_id", report.reporterId)
              put("reason_code", report.reasonCode)
              put("note", report.note)
              put("status", report.status)
              put("created_at", report.createdAt)
            },
          accessToken = token,
        )
      }

      report
    }

  private suspend fun updateAggregatedHealthFromReport(
    source: VideoSourceEntity,
    now: Long,
  ) {
    val existing = sourceHealthDao.getStatusBySourceId(source.id)
    val openCount = episodeIssueReportDao.countOpenReportsForSource(source.id)
    val distinctOpenReporters = episodeIssueReportDao.countDistinctOpenReportersForSource(source.id)
    val animeTitle = animeDao.getAnimeById(source.animeId)?.let { it.titleEnglish ?: it.titleRomaji } ?: ""

    val prevState =
      existing?.healthState?.let { name ->
        SourceHealthState.entries.firstOrNull { it.name == name }
      } ?: SourceHealthState.UNTESTED

    val prevOrigin =
      existing?.checkOrigin?.let { name ->
        HealthCheckOrigin.entries.firstOrNull { it.name == name }
      } ?: HealthCheckOrigin.NONE

    val nextOrigin =
      when (prevOrigin) {
        HealthCheckOrigin.AUTOMATED_CHECK, HealthCheckOrigin.BOTH -> HealthCheckOrigin.BOTH
        else -> HealthCheckOrigin.USER_REPORT
      }

    // Cautious aggregation: a single user report NEVER marks a source broken or failed.
    // Only >=3 distinct open user reports without a recent automated verification in the last 10m
    // flag the source as TEMPORARILY_UNAVAILABLE for admin inspection.
    val recentlyVerified =
      prevState == SourceHealthState.ACCESSIBLE_VERIFIED &&
        (existing?.lastCheckedAtMs ?: 0L) > now - 10 * 60_000L

    val nextState =
      if (distinctOpenReporters >= MULTI_REPORT_THRESHOLD && !recentlyVerified &&
        prevState == SourceHealthState.UNTESTED
      ) {
        SourceHealthState.TEMPORARILY_UNAVAILABLE
      } else {
        prevState
      }

    val updated =
      SourceHealthStatusEntity(
        sourceId = source.id,
        animeId = source.animeId,
        animeTitle = existing?.animeTitle?.ifBlank { animeTitle } ?: animeTitle,
        seasonNumber = source.seasonNumber,
        episodeNumber = source.episodeNumber,
        providerId = source.providerId,
        sourceName = source.sourceName,
        sourceType = source.sourceType,
        trackLabel = "${source.language} / ${source.subtitleLanguage}",
        healthState = nextState.name,
        checkOrigin = nextOrigin.name,
        failureCategory = existing?.failureCategory ?: HealthFailureCategory.NONE.name,
        httpStatusCode = existing?.httpStatusCode,
        safeErrorDetails =
          existing?.safeErrorDetails
            ?: if (openCount > 0) "توجد $openCount بلاغات من المشاهدين بانتظار الفحص" else null,
        lastCheckedAtMs = existing?.lastCheckedAtMs,
        nextAllowedCheckAtMs = existing?.nextAllowedCheckAtMs ?: 0L,
        consecutiveFailures = existing?.consecutiveFailures ?: 0,
        openUserReportsCount = openCount,
        updatedAt = now,
      )
    sourceHealthDao.upsertStatus(updated)
  }

  /**
   * Records observed ExoPlayer / Embed runtime status without pretending automated probe passed
   * when an error occurred.
   */
  suspend fun recordRuntimePlaybackError(
    source: VideoSourceEntity,
    category: HealthFailureCategory,
    safeDetails: String,
  ) {
    if (source.id.startsWith("offline_")) return
    val now = System.currentTimeMillis()
    val existing = sourceHealthDao.getStatusBySourceId(source.id)
    val animeTitle = animeDao.getAnimeById(source.animeId)?.let { it.titleEnglish ?: it.titleRomaji } ?: ""
    val openCount = episodeIssueReportDao.countOpenReportsForSource(source.id)

    val nextOrigin =
      if ((existing?.openUserReportsCount ?: 0) > 0 || openCount > 0) HealthCheckOrigin.BOTH
      else HealthCheckOrigin.AUTOMATED_CHECK

    val nextState =
      when (category) {
        HealthFailureCategory.TIMEOUT -> SourceHealthState.TIMED_OUT
        HealthFailureCategory.UNSUPPORTED_CONTENT -> SourceHealthState.UNSUPPORTED
        else -> SourceHealthState.TEMPORARILY_UNAVAILABLE
      }

    sourceHealthDao.upsertStatus(
      SourceHealthStatusEntity(
        sourceId = source.id,
        animeId = source.animeId,
        animeTitle = existing?.animeTitle?.ifBlank { animeTitle } ?: animeTitle,
        seasonNumber = source.seasonNumber,
        episodeNumber = source.episodeNumber,
        providerId = source.providerId,
        sourceName = source.sourceName,
        sourceType = source.sourceType,
        trackLabel = "${source.language} / ${source.subtitleLanguage}",
        healthState = nextState.name,
        checkOrigin = nextOrigin.name,
        failureCategory = category.name,
        httpStatusCode = existing?.httpStatusCode,
        safeErrorDetails = SourceHealthChecker.sanitizeErrorText(safeDetails),
        lastCheckedAtMs = now,
        nextAllowedCheckAtMs = existing?.nextAllowedCheckAtMs ?: 0L,
        consecutiveFailures = (existing?.consecutiveFailures ?: 0) + 1,
        openUserReportsCount = openCount,
        updatedAt = now,
      )
    )
  }

  suspend fun recordRuntimePlaybackSuccess(source: VideoSourceEntity) {
    if (source.id.startsWith("offline_")) return
    val now = System.currentTimeMillis()
    val existing = sourceHealthDao.getStatusBySourceId(source.id)
    val animeTitle = animeDao.getAnimeById(source.animeId)?.let { it.titleEnglish ?: it.titleRomaji } ?: ""
    val openCount = episodeIssueReportDao.countOpenReportsForSource(source.id)
    sourceHealthDao.upsertStatus(
      SourceHealthStatusEntity(
        sourceId = source.id,
        animeId = source.animeId,
        animeTitle = existing?.animeTitle?.ifBlank { animeTitle } ?: animeTitle,
        seasonNumber = source.seasonNumber,
        episodeNumber = source.episodeNumber,
        providerId = source.providerId,
        sourceName = source.sourceName,
        sourceType = source.sourceType,
        trackLabel = "${source.language} / ${source.subtitleLanguage}",
        healthState = SourceHealthState.ACCESSIBLE_VERIFIED.name,
        checkOrigin = if (openCount > 0) HealthCheckOrigin.BOTH.name else HealthCheckOrigin.AUTOMATED_CHECK.name,
        failureCategory = HealthFailureCategory.NONE.name,
        httpStatusCode = existing?.httpStatusCode,
        safeErrorDetails = "تم تشغيل البث بنجاح في المشغل",
        lastCheckedAtMs = now,
        nextAllowedCheckAtMs = existing?.nextAllowedCheckAtMs ?: 0L,
        consecutiveFailures = 0,
        openUserReportsCount = openCount,
        updatedAt = now,
      )
    )
  }

  suspend fun testSource(
    adminUserId: String,
    sourceId: String,
    bypassCooldown: Boolean = false,
  ): Result<SourceHealthStatusEntity> =
    runCatching {
      val admin = requireAdmin(adminUserId)
      val source =
        videoSourceDao.getSourceById(sourceId) ?: error("المصدر المطلوب فحصه غير موجود")
      val existing = sourceHealthDao.getStatusBySourceId(sourceId)
      val now = System.currentTimeMillis()

      if (!bypassCooldown && existing != null && existing.nextAllowedCheckAtMs > now) {
        val remainingSec = ((existing.nextAllowedCheckAtMs - now) / 1000L).coerceAtLeast(1L)
        throw CooldownActiveException(
          remainingSec,
          "يرجى الانتظار $remainingSec ثانية قبل إعادة فحص هذا المصدر",
        )
      }

      val timeoutSec = refreshTimeoutSetting()
      val animeTitle =
        animeDao.getAnimeById(source.animeId)?.let { it.titleEnglish ?: it.titleRomaji } ?: ""
      val openReports = episodeIssueReportDao.countOpenReportsForSource(sourceId)

      val pendingEntity =
        SourceHealthStatusEntity(
          sourceId = source.id,
          animeId = source.animeId,
          animeTitle = animeTitle,
          seasonNumber = source.seasonNumber,
          episodeNumber = source.episodeNumber,
          providerId = source.providerId,
          sourceName = source.sourceName,
          sourceType = source.sourceType,
          trackLabel = "${source.language} / ${source.subtitleLanguage}",
          healthState = SourceHealthState.PENDING_TEST.name,
          checkOrigin =
            if (openReports > 0) HealthCheckOrigin.BOTH.name
            else HealthCheckOrigin.AUTOMATED_CHECK.name,
          failureCategory = existing?.failureCategory ?: HealthFailureCategory.NONE.name,
          httpStatusCode = existing?.httpStatusCode,
          safeErrorDetails = "جاري فحص المصدر...",
          lastCheckedAtMs = existing?.lastCheckedAtMs,
          nextAllowedCheckAtMs = now + perSourceCooldownMs,
          consecutiveFailures = existing?.consecutiveFailures ?: 0,
          openUserReportsCount = openReports,
          updatedAt = now,
        )
      sourceHealthDao.upsertStatus(pendingEntity)

      val result: SourceDiagnosticResult =
        checkSemaphore.withPermit {
          healthChecker.checkSource(source, timeoutSeconds = timeoutSec)
        }

      val isSuccess =
        result.healthState == SourceHealthState.ACCESSIBLE_VERIFIED ||
          result.healthState == SourceHealthState.EMBED_REACHABLE
      val consecutiveFailures = if (isSuccess) 0 else (existing?.consecutiveFailures ?: 0) + 1
      val finishMs = System.currentTimeMillis()
      val finalStatus =
        pendingEntity.copy(
          healthState = result.healthState.name,
          failureCategory = result.failureCategory.name,
          httpStatusCode = result.httpStatusCode,
          safeErrorDetails = result.safeErrorDetails,
          lastCheckedAtMs = result.checkedAtMs,
          nextAllowedCheckAtMs = finishMs + perSourceCooldownMs,
          consecutiveFailures = consecutiveFailures,
          openUserReportsCount = episodeIssueReportDao.countOpenReportsForSource(sourceId),
          updatedAt = finishMs,
        )
      sourceHealthDao.upsertStatus(finalStatus)

      // Keep VideoSourceEntity verification metadata accurate without inventing health on embeds
      when (result.healthState) {
        SourceHealthState.ACCESSIBLE_VERIFIED ->
          videoSourceDao.updateSourceHealth(source.id, SourceStatus.ACTIVE.name, null, result.checkedAtMs)
        SourceHealthState.EMBED_REACHABLE ->
          videoSourceDao.updateSourceHealth(
            source.id,
            source.status,
            result.safeErrorDetails,
            result.checkedAtMs,
          )
        SourceHealthState.TEMPORARILY_UNAVAILABLE, SourceHealthState.TIMED_OUT ->
          videoSourceDao.updateSourceHealth(
            source.id,
            SourceStatus.TEMPORARILY_UNAVAILABLE.name,
            result.safeErrorDetails,
            result.checkedAtMs,
          )
        SourceHealthState.FAILED, SourceHealthState.UNSUPPORTED ->
          videoSourceDao.updateSourceHealth(
            source.id,
            SourceStatus.BROKEN.name,
            result.safeErrorDetails,
            result.checkedAtMs,
          )
        else -> Unit
      }

      syncHealthStatusToSupabase(admin, finalStatus)
      recordAudit(
        admin,
        "HEALTH_CHECK_SOURCE",
        "VIDEO_SOURCE",
        source.id,
        "state=${finalStatus.healthState}, http=${finalStatus.httpStatusCode ?: "-"}",
      )
      finalStatus
    }

  suspend fun testBatchSources(
    adminUserId: String,
    sourceIds: List<String>,
    maxBatch: Int = MAX_BATCH_SIZE,
  ): Result<BatchHealthCheckSummary> =
    runCatching {
      requireAdmin(adminUserId)
      val targets = sourceIds.distinct().take(maxBatch.coerceIn(1, MAX_BATCH_SIZE))
      var tested = 0
      var verified = 0
      var embed = 0
      var failing = 0
      var skipped = 0

      for ((idx, id) in targets.withIndex()) {
        val outcome = testSource(adminUserId, id, bypassCooldown = false)
        outcome.fold(
          onSuccess = { st ->
            tested++
            when (st.healthState) {
              SourceHealthState.ACCESSIBLE_VERIFIED.name -> verified++
              SourceHealthState.EMBED_REACHABLE.name -> embed++
              SourceHealthState.FAILED.name,
              SourceHealthState.TIMED_OUT.name,
              SourceHealthState.UNSUPPORTED.name,
              SourceHealthState.TEMPORARILY_UNAVAILABLE.name -> failing++
            }
          },
          onFailure = { err ->
            if (err is CooldownActiveException) skipped++
            else failing++
          },
        )
        if (idx < targets.lastIndex) {
          delay(BATCH_THROTTLE_MS)
        }
      }

      BatchHealthCheckSummary(
        testedCount = tested,
        verifiedCount = verified,
        embedReachableCount = embed,
        failingCount = failing,
        skippedCooldownCount = skipped,
      )
    }

  suspend fun reviewEpisodeReport(
    adminUserId: String,
    reportId: String,
    newStatus: EpisodeIssueReportStatus,
    updateSourceStatus: SourceStatus? = null,
  ): Result<Unit> =
    runCatching {
      val admin = requireAdmin(adminUserId)
      val report = episodeIssueReportDao.getReportById(reportId) ?: error("البلاغ غير موجود")
      val now = System.currentTimeMillis()
      episodeIssueReportDao.updateReportStatus(reportId, newStatus.name, admin.id, now)

      val sid = report.sourceId
      if (!sid.isNullOrBlank()) {
        val source = videoSourceDao.getSourceById(sid)
        if (updateSourceStatus != null && source != null) {
          videoSourceDao.updateSourceHealth(
            sourceId = sid,
            status = updateSourceStatus.name,
            lastError =
              if (updateSourceStatus.isPlayable()) null
              else "تم تحديث الحالة بعد مراجعة بلاغ: ${EpisodeReportReasons.labelAr(report.reasonCode)}",
            verifiedAt = now,
          )
        }
        val remainingOpen = episodeIssueReportDao.countOpenReportsForSource(sid)
        val existingHealth = sourceHealthDao.getStatusBySourceId(sid)
        if (existingHealth != null) {
          sourceHealthDao.upsertStatus(
            existingHealth.copy(
              openUserReportsCount = remainingOpen,
              healthState =
                when (updateSourceStatus) {
                  SourceStatus.DISABLED, SourceStatus.BROKEN -> SourceHealthState.FAILED.name
                  SourceStatus.TEMPORARILY_UNAVAILABLE -> SourceHealthState.TEMPORARILY_UNAVAILABLE.name
                  else -> existingHealth.healthState
                },
              updatedAt = now,
            )
          )
        }
      }

      recordAudit(
        admin,
        "REVIEW_EPISODE_REPORT",
        "EPISODE_ISSUE_REPORT",
        reportId,
        "status=${newStatus.name}, sourceStatus=${updateSourceStatus?.name ?: "-"}",
      )
    }

  suspend fun buildHealthExportCsv(adminUserId: String): Result<String> =
    runCatching {
      requireAdmin(adminUserId)
      val statuses = sourceHealthDao.getAllStatusesOnce()
      val allSources = videoSourceDao.getAllSourcesOnce()
      val animeMap = animeDao.getAllAnimeOnce().associateBy { it.id }
      val statusMap = statuses.associateBy { it.sourceId }
      val openReportsBySource =
        episodeIssueReportDao
          .getAllReportsOnce()
          .filter { it.status == EpisodeIssueReportStatus.OPEN.name && !it.sourceId.isNullOrBlank() }
          .groupingBy { it.sourceId!! }
          .eachCount()

      buildString {
        appendLine(
          "source_id,anime_id,anime_title,season,episode,provider_id,source_name,source_type,track,health_state,origin,failure_category,http_code,open_user_reports,last_checked_at_ms,details"
        )
        allSources.forEach { src ->
          val st = statusMap[src.id]
          val animeName =
            (st?.animeTitle?.takeIf { it.isNotBlank() }
              ?: animeMap[src.animeId]?.let { it.titleEnglish ?: it.titleRomaji }
              ?: "Anime #${src.animeId}")
              .replace("\"", "\"\"")
          val details = (st?.safeErrorDetails ?: src.lastError ?: "").replace("\"", "\"\"")
          val openCount = openReportsBySource[src.id] ?: st?.openUserReportsCount ?: 0
          appendLine(
            "\"${src.id}\",${src.animeId},\"$animeName\",${src.seasonNumber},${src.episodeNumber}," +
              "\"${src.providerId}\",\"${src.sourceName.replace("\"", "\"\"")}\",\"${src.sourceType}\"," +
              "\"${src.language}/${src.subtitleLanguage}\",\"${st?.healthState ?: SourceHealthState.UNTESTED.name}\"," +
              "\"${st?.checkOrigin ?: HealthCheckOrigin.NONE.name}\",\"${st?.failureCategory ?: HealthFailureCategory.NONE.name}\"," +
              "${st?.httpStatusCode ?: ""},$openCount,${st?.lastCheckedAtMs ?: ""},\"$details\""
          )
        }
      }
    }

  suspend fun buildHealthExportJson(adminUserId: String): Result<String> =
    runCatching {
      requireAdmin(adminUserId)
      val statuses = sourceHealthDao.getAllStatusesOnce().associateBy { it.sourceId }
      val allSources = videoSourceDao.getAllSourcesOnce()
      val reports = episodeIssueReportDao.getAllReportsOnce()
      val animeMap = animeDao.getAllAnimeOnce().associateBy { it.id }

      val sourcesJson = JSONArray()
      allSources.forEach { src ->
        val st = statuses[src.id]
        val animeTitle =
          st?.animeTitle?.takeIf { it.isNotBlank() }
            ?: animeMap[src.animeId]?.let { it.titleEnglish ?: it.titleRomaji }
            ?: "Anime #${src.animeId}"
        sourcesJson.put(
          JSONObject().apply {
            put("sourceId", src.id)
            put("animeId", src.animeId)
            put("animeTitle", animeTitle)
            put("seasonNumber", src.seasonNumber)
            put("episodeNumber", src.episodeNumber)
            put("providerId", src.providerId)
            put("sourceName", src.sourceName)
            put("sourceType", src.sourceType)
            put("track", "${src.language}/${src.subtitleLanguage}")
            put("healthState", st?.healthState ?: SourceHealthState.UNTESTED.name)
            put("origin", st?.checkOrigin ?: HealthCheckOrigin.NONE.name)
            put("failureCategory", st?.failureCategory ?: HealthFailureCategory.NONE.name)
            put("httpStatusCode", st?.httpStatusCode ?: JSONObject.NULL)
            put("safeErrorDetails", st?.safeErrorDetails ?: JSONObject.NULL)
            put("lastCheckedAtMs", st?.lastCheckedAtMs ?: JSONObject.NULL)
            put("openUserReportsCount", st?.openUserReportsCount ?: 0)
          }
        )
      }

      val reportsJson = JSONArray()
      reports.forEach { rep ->
        reportsJson.put(
          JSONObject().apply {
            put("id", rep.id)
            put("animeId", rep.animeId)
            put("seasonNumber", rep.seasonNumber)
            put("episodeNumber", rep.episodeNumber)
            put("sourceId", rep.sourceId ?: JSONObject.NULL)
            put("reasonCode", rep.reasonCode)
            put("status", rep.status)
            put("createdAt", rep.createdAt)
          }
        )
      }

      JSONObject().apply {
        put("generatedAtMs", System.currentTimeMillis())
        put("totalSources", allSources.size)
        put("totalEpisodeReports", reports.size)
        put("sources", sourcesJson)
        put("episodeIssueReports", reportsJson)
      }.toString(2)
    }

  private suspend fun syncHealthStatusToSupabase(
    admin: ProfileEntity,
    status: SourceHealthStatusEntity,
  ) {
    val token = admin.supabaseToken
    if (supabaseBridge?.isConfigured != true || token.isNullOrBlank()) return
    supabaseBridge.upsertTableRow(
      table = "source_health_statuses",
      payload =
        JSONObject().apply {
          put("source_id", status.sourceId)
          put("anime_id", status.animeId)
          put("season_number", status.seasonNumber)
          put("episode_number", status.episodeNumber)
          put("provider_id", status.providerId)
          put("health_state", status.healthState)
          put("check_origin", status.checkOrigin)
          put("failure_category", status.failureCategory)
          put("http_status_code", status.httpStatusCode ?: JSONObject.NULL)
          put("safe_error_details", status.safeErrorDetails ?: JSONObject.NULL)
          put("last_checked_at_ms", status.lastCheckedAtMs ?: JSONObject.NULL)
          put("open_user_reports_count", status.openUserReportsCount)
        },
      accessToken = token,
    )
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

  companion object {
    const val KEY_HEALTH_CHECK_TIMEOUT_SEC = "health_check_timeout_sec"
    const val DEFAULT_PER_SOURCE_COOLDOWN_MS = 60_000L
    const val DEFAULT_USER_REPORT_COOLDOWN_MS = 10 * 60_000L
    const val MULTI_REPORT_THRESHOLD = 3
    const val MAX_BATCH_SIZE = 10
    private const val BATCH_THROTTLE_MS = 350L
  }
}
