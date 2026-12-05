package com.example.ui.screens.admin

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.BugReport
import androidx.compose.material.icons.rounded.CheckCircleOutline
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.HealthAndSafety
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.core.provider.anivexa.AnivexaHealthCheckRecord
import com.example.core.provider.anivexa.AnivexaHealthState
import com.example.data.local.EpisodeIssueReportEntity
import com.example.data.local.EpisodeIssueReportStatus
import com.example.data.local.HealthCheckOrigin
import com.example.data.local.HealthFailureCategory
import com.example.data.local.SourceHealthState
import com.example.data.local.SourceHealthStatusEntity
import com.example.data.local.SourceStatus
import com.example.data.local.SourceType
import com.example.data.local.VideoSourceEntity
import com.example.data.model.AnimeSummary
import com.example.data.repository.EpisodeReportReasons
import com.example.ui.components.EmptyStateCard
import com.example.ui.theme.AmberGold
import com.example.ui.theme.CrimsonError
import com.example.ui.theme.ElectricBlue
import com.example.ui.theme.EmeraldSuccess
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private enum class HealthFilterMode(val labelAr: String) {
  ALL("الكل"),
  FAILING("أعطال ومهل"),
  UNTESTED("غير مفحوص"),
  EMBED("تضمين فقط"),
  REPORTED("بلاغات المشاهدين"),
  VERIFIED("سليم ومفحوص"),
}

private enum class HealthSortMode(val labelAr: String) {
  FAILING_FIRST("الأعطال أولاً"),
  MOST_REPORTED("الأكثر بلاغاً"),
  LATEST_CHECK("أحدث فحص"),
}

private data class CombinedSourceHealthRow(
  val source: VideoSourceEntity,
  val animeTitle: String,
  val health: SourceHealthStatusEntity?,
  val openReportsCount: Int,
) {
  val effectiveHealthState: String
    get() = health?.healthState ?: SourceHealthState.UNTESTED.name

  val effectiveOrigin: String
    get() =
      health?.checkOrigin
        ?: if (openReportsCount > 0) HealthCheckOrigin.USER_REPORT.name
        else HealthCheckOrigin.NONE.name
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AdminHealthReportsTab(
  cachedAnime: List<AnimeSummary>,
  allSources: List<VideoSourceEntity>,
  healthStatuses: List<SourceHealthStatusEntity>,
  episodeIssueReports: List<EpisodeIssueReportEntity>,
  selectedAnimeId: Long?,
  timeoutSeconds: Int,
  testingSourceIds: Set<String>,
  isBatchTesting: Boolean,
  onSelectAnimeFilter: (Long?) -> Unit,
  onTestSingleSource: (sourceId: String, bypassCooldown: Boolean) -> Unit,
  onTestBatchSources: (sourceIds: List<String>) -> Unit,
  onToggleSourceStatus: (VideoSourceEntity) -> Unit,
  onReviewEpisodeReport: (reportId: String, newStatus: EpisodeIssueReportStatus, updateSourceStatus: SourceStatus?) -> Unit,
  onUpdateTimeoutSeconds: (Int) -> Unit,
  onExportJson: () -> Unit,
  onExportCsv: () -> Unit,
  anivexaHealthRecords: List<AnivexaHealthCheckRecord> = emptyList(),
  onClearAnivexaHealthRecords: () -> Unit = {},
) {
  var filterMode by remember { mutableStateOf(HealthFilterMode.ALL) }
  var sortMode by remember { mutableStateOf(HealthSortMode.FAILING_FIRST) }
  var selectedSeasonFilter by remember { mutableStateOf<Int?>(null) }
  var selectedTypeFilter by remember { mutableStateOf<String?>(null) }
  var searchQuery by remember { mutableStateOf("") }
  var showAllReviewedReports by remember { mutableStateOf(false) }
  var anivexaProviderFilter by remember { mutableStateOf<String?>(null) }

  val dateFmt = remember { SimpleDateFormat("MM/dd HH:mm", Locale.getDefault()) }
  val animeById = remember(cachedAnime) { cachedAnime.associateBy { it.id } }
  val statusBySourceId = remember(healthStatuses) { healthStatuses.associateBy { it.sourceId } }
  val selectedAnime = remember(animeById, selectedAnimeId) { selectedAnimeId?.let { animeById[it] } }

  val openReportCountsBySource =
    remember(episodeIssueReports) {
      episodeIssueReports
        .filter { it.status == EpisodeIssueReportStatus.OPEN.name && !it.sourceId.isNullOrBlank() }
        .groupingBy { it.sourceId!! }
        .eachCount()
    }

  val availableSeasons =
    remember(allSources, selectedAnimeId) {
      if (selectedAnimeId == null) emptyList()
      else
        allSources
          .filter { it.animeId == selectedAnimeId }
          .map { it.seasonNumber }
          .distinct()
          .sorted()
    }

  val combinedRows =
    remember(allSources, animeById, statusBySourceId, openReportCountsBySource) {
      allSources.map { src ->
        val health = statusBySourceId[src.id]
        val title =
          health?.animeTitle?.takeIf { it.isNotBlank() }
            ?: animeById[src.animeId]?.title
            ?: "أنمي #${src.animeId}"
        val openReports = maxOf(openReportCountsBySource[src.id] ?: 0, health?.openUserReportsCount ?: 0)
        CombinedSourceHealthRow(
          source = src,
          animeTitle = title,
          health = health,
          openReportsCount = openReports,
        )
      }
    }

  val filteredRows =
    remember(
      combinedRows,
      filterMode,
      sortMode,
      selectedAnimeId,
      selectedSeasonFilter,
      selectedTypeFilter,
      searchQuery,
    ) {
      val q = searchQuery.trim().lowercase()
      val base =
        combinedRows.filter { row ->
          val st = row.effectiveHealthState
          val matchesMode =
            when (filterMode) {
              HealthFilterMode.ALL -> true
              HealthFilterMode.FAILING ->
                st == SourceHealthState.FAILED.name ||
                  st == SourceHealthState.TIMED_OUT.name ||
                  st == SourceHealthState.UNSUPPORTED.name ||
                  st == SourceHealthState.TEMPORARILY_UNAVAILABLE.name
              HealthFilterMode.UNTESTED -> st == SourceHealthState.UNTESTED.name
              HealthFilterMode.EMBED ->
                row.source.sourceType == SourceType.OFFICIAL_EMBED.name ||
                  st == SourceHealthState.EMBED_REACHABLE.name
              HealthFilterMode.REPORTED -> row.openReportsCount > 0
              HealthFilterMode.VERIFIED -> st == SourceHealthState.ACCESSIBLE_VERIFIED.name
            }
          val matchesAnime = selectedAnimeId == null || row.source.animeId == selectedAnimeId
          val matchesSeason =
            selectedAnimeId == null || selectedSeasonFilter == null || row.source.seasonNumber == selectedSeasonFilter
          val matchesType = selectedTypeFilter == null || row.source.sourceType == selectedTypeFilter
          val matchesQuery =
            q.isBlank() ||
              row.animeTitle.lowercase().contains(q) ||
              row.source.sourceName.lowercase().contains(q) ||
              row.source.id.lowercase().contains(q) ||
              row.source.providerId.lowercase().contains(q) ||
              "ep ${row.source.episodeNumber}".contains(q) ||
              row.source.episodeNumber.toString() == q
          matchesMode && matchesAnime && matchesSeason && matchesType && matchesQuery
        }

      when (sortMode) {
        HealthSortMode.FAILING_FIRST ->
          base.sortedWith(
            compareBy<CombinedSourceHealthRow> { stateSortPriority(it.effectiveHealthState) }
              .thenByDescending { it.openReportsCount }
              .thenByDescending { it.health?.lastCheckedAtMs ?: 0L }
          )
        HealthSortMode.MOST_REPORTED ->
          base.sortedWith(
            compareByDescending<CombinedSourceHealthRow> { it.openReportsCount }
              .thenBy { stateSortPriority(it.effectiveHealthState) }
          )
        HealthSortMode.LATEST_CHECK ->
          base.sortedByDescending { it.health?.lastCheckedAtMs ?: 0L }
      }
    }

  val visibleIssueReports =
    remember(episodeIssueReports, selectedAnimeId, showAllReviewedReports) {
      episodeIssueReports.filter { rep ->
        val matchesAnime = selectedAnimeId == null || rep.animeId == selectedAnimeId
        val matchesOpen = showAllReviewedReports || rep.status == EpisodeIssueReportStatus.OPEN.name
        matchesAnime && matchesOpen
      }
    }

  val filteredAnivexaRecords =
    remember(anivexaHealthRecords, selectedAnimeId, anivexaProviderFilter, searchQuery) {
      val q = searchQuery.trim().lowercase()
      anivexaHealthRecords.filter { rec ->
        val matchesAnime = selectedAnimeId == null || rec.animeId == selectedAnimeId
        val matchesProvider = anivexaProviderFilter == null || rec.providerKey == anivexaProviderFilter
        val matchesQ =
          q.isBlank() ||
            rec.providerKey.lowercase().contains(q) ||
            rec.state.labelAr.lowercase().contains(q) ||
            (rec.safeError?.lowercase()?.contains(q) == true)
        matchesAnime && matchesProvider && matchesQ
      }
    }

  val verifiedCount =
    remember(combinedRows) {
      combinedRows.count { it.effectiveHealthState == SourceHealthState.ACCESSIBLE_VERIFIED.name }
    }
  val failingCount =
    remember(combinedRows) {
      combinedRows.count {
        it.effectiveHealthState == SourceHealthState.FAILED.name ||
          it.effectiveHealthState == SourceHealthState.TIMED_OUT.name ||
          it.effectiveHealthState == SourceHealthState.UNSUPPORTED.name ||
          it.effectiveHealthState == SourceHealthState.TEMPORARILY_UNAVAILABLE.name
      }
    }
  val untestedCount =
    remember(combinedRows) {
      combinedRows.count { it.effectiveHealthState == SourceHealthState.UNTESTED.name }
    }
  val openReportsTotal =
    remember(episodeIssueReports) {
      episodeIssueReports.count { it.status == EpisodeIssueReportStatus.OPEN.name }
    }

  LazyColumn(
    modifier = Modifier.fillMaxSize().testTag("admin_health_reports_tab"),
    contentPadding = PaddingValues(bottom = 36.dp),
    verticalArrangement = Arrangement.spacedBy(12.dp),
  ) {
    // Summary Metrics (grounded in real DB records only)
    item(key = "health_summary_header", contentType = "health_summary") {
      Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceVariant,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
        modifier = Modifier.fillMaxWidth(),
      ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
          Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            Icon(
              Icons.Rounded.HealthAndSafety,
              contentDescription = null,
              tint = ElectricBlue,
              modifier = Modifier.size(22.dp),
            )
            Column(modifier = Modifier.weight(1f)) {
              Text(
                text = "تقارير الحلقات والمصادر",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
              )
              Text(
                text = "مراقبة حالة الوصول للمصادر وبلاغات المشاهدين دون تخمين",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
            }
          }

          FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            AdminBadgeChip("سليم: $verifiedCount", EmeraldSuccess)
            AdminBadgeChip("أعطال/مهل: $failingCount", if (failingCount > 0) CrimsonError else EmeraldSuccess)
            AdminBadgeChip("غير مفحوص: $untestedCount", AmberGold)
            AdminBadgeChip(
              "بلاغات مفتوحة: $openReportsTotal",
              if (openReportsTotal > 0) CrimsonError else EmeraldSuccess,
            )
          }

          Text(
            text = "مهلة الفحص التقني:",
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
          LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            items(listOf(5, 8, 12, 15), key = { "timeout_$it" }) { sec ->
              FilterChip(
                selected = timeoutSeconds == sec,
                onClick = { onUpdateTimeoutSeconds(sec) },
                label = { Text("${sec} ث") },
              )
            }
          }

          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            Button(
              onClick = { onTestBatchSources(filteredRows.map { it.source.id }.take(10)) },
              enabled = !isBatchTesting && filteredRows.isNotEmpty(),
              modifier = Modifier.weight(1f).testTag("health_batch_test_button"),
            ) {
              if (isBatchTesting) {
                CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
              } else {
                Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
              }
              Spacer(modifier = Modifier.width(6.dp))
              Text("فحص دفعة (10)")
            }
            OutlinedButton(
              onClick = onExportJson,
              modifier = Modifier.testTag("health_export_json_button"),
            ) {
              Icon(Icons.Rounded.Share, contentDescription = null, modifier = Modifier.size(16.dp))
              Spacer(modifier = Modifier.width(4.dp))
              Text("JSON")
            }
            OutlinedButton(
              onClick = onExportCsv,
              modifier = Modifier.testTag("health_export_csv_button"),
            ) {
              Icon(Icons.Rounded.Download, contentDescription = null, modifier = Modifier.size(16.dp))
              Spacer(modifier = Modifier.width(4.dp))
              Text("CSV")
            }
          }
        }
      }
    }

    // Filters & Search
    item(key = "health_filters", contentType = "health_filters") {
      Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        AdminAnimeSelectorCard(
          selectedAnime = selectedAnime,
          cachedAnime = cachedAnime,
          placeholder = "تصفية التقارير حسب الأنمي (الكل الآن)",
          onSelectAnime = {
            selectedSeasonFilter = null
            onSelectAnimeFilter(it.id)
          },
        )
        if (selectedAnimeId != null) {
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Text(
              text = "الأنمي المحدد: ${selectedAnime?.title ?: "#$selectedAnimeId"}",
              style = MaterialTheme.typography.labelMedium,
              color = MaterialTheme.colorScheme.secondary,
            )
            TextButton(
              onClick = {
                selectedSeasonFilter = null
                onSelectAnimeFilter(null)
              }
            ) {
              Text("عرض الكل")
            }
          }
          if (availableSeasons.size > 1) {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
              item {
                FilterChip(
                  selected = selectedSeasonFilter == null,
                  onClick = { selectedSeasonFilter = null },
                  label = { Text("كل المواسم") },
                )
              }
              items(availableSeasons, key = { "hs_season_$it" }) { season ->
                FilterChip(
                  selected = selectedSeasonFilter == season,
                  onClick = { selectedSeasonFilter = season },
                  label = { Text("الموسم $season") },
                )
              }
            }
          }
        }

        OutlinedTextField(
          value = searchQuery,
          onValueChange = { searchQuery = it },
          label = { Text("بحث بالأنمي أو المصدر أو رقم الحلقة") },
          leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
          singleLine = true,
          modifier = Modifier.fillMaxWidth(),
        )

        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
          items(HealthFilterMode.entries, key = { it.name }) { mode ->
            FilterChip(
              selected = filterMode == mode,
              onClick = { filterMode = mode },
              label = { Text(mode.labelAr) },
            )
          }
        }

        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
          items(SourceType.entries, key = { "type_${it.name}" }) { st ->
            FilterChip(
              selected = selectedTypeFilter == st.name,
              onClick = { selectedTypeFilter = if (selectedTypeFilter == st.name) null else st.name },
              label = { Text(translateSourceTypeAr(st.name)) },
            )
          }
          items(HealthSortMode.entries, key = { "sort_${it.name}" }) { sort ->
            FilterChip(
              selected = sortMode == sort,
              onClick = { sortMode = sort },
              label = { Text("ترتيب: ${sort.labelAr}") },
            )
          }
        }
      }
    }

    // Section 1: User Issue Reports ("الحلقة لا تعمل")
    item(key = "user_reports_section_header", contentType = "section_header") {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Text(
          text = "بلاغات المشاهدين (${visibleIssueReports.size})",
          style = MaterialTheme.typography.titleMedium,
          fontWeight = FontWeight.Bold,
        )
        TextButton(onClick = { showAllReviewedReports = !showAllReviewedReports }) {
          Text(if (showAllReviewedReports) "المفتوحة فقط" else "عرض السجل الكامل")
        }
      }
    }

    if (visibleIssueReports.isEmpty()) {
      item(key = "user_reports_empty", contentType = "empty_card") {
        EmptyStateCard("لا توجد بلاغات حلقات مفتوحة مطابقة للتصفية الحالية.")
      }
    } else {
      items(visibleIssueReports, key = { "ep_report_${it.id}" }, contentType = { "ep_report_card" }) { report ->
        val animeTitle = animeById[report.animeId]?.title ?: "أنمي #${report.animeId}"
        val isOpen = report.status == EpisodeIssueReportStatus.OPEN.name
        Surface(
          shape = RoundedCornerShape(14.dp),
          color = MaterialTheme.colorScheme.surfaceVariant,
          border =
            BorderStroke(
              1.dp,
              if (isOpen) CrimsonError.copy(alpha = 0.45f) else MaterialTheme.colorScheme.outline,
            ),
          modifier = Modifier.fillMaxWidth().testTag("admin_issue_report_${report.id}"),
        ) {
          Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.SpaceBetween,
              verticalAlignment = Alignment.CenterVertically,
            ) {
              Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier.weight(1f),
              ) {
                Icon(
                  Icons.Rounded.BugReport,
                  contentDescription = null,
                  tint = if (isOpen) CrimsonError else EmeraldSuccess,
                  modifier = Modifier.size(18.dp),
                )
                Text(
                  text = "$animeTitle • م${report.seasonNumber} ح${report.episodeNumber}",
                  style = MaterialTheme.typography.titleSmall,
                  fontWeight = FontWeight.Bold,
                  maxLines = 1,
                  overflow = TextOverflow.Ellipsis,
                )
              }
              AdminBadgeChip(
                text = translateIssueReportStatusAr(report.status),
                color = if (isOpen) CrimsonError else EmeraldSuccess,
              )
            }

            Text(
              text = EpisodeReportReasons.labelAr(report.reasonCode),
              style = MaterialTheme.typography.bodyMedium,
              color = MaterialTheme.colorScheme.onSurface,
            )

            if (report.note.isNotBlank()) {
              Text(
                text = report.note,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
            }

            Text(
              text =
                listOfNotNull(
                  report.sourceId?.let { "المصدر: $it" },
                  report.providerId?.let { "المزوّد: $it" },
                  dateFmt.format(Date(report.createdAt)),
                ).joinToString(" • "),
              style = MaterialTheme.typography.labelSmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            if (isOpen) {
              FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
              ) {
                if (!report.sourceId.isNullOrBlank()) {
                  OutlinedButton(
                    onClick = { onTestSingleSource(report.sourceId, false) },
                  ) {
                    Icon(Icons.Rounded.PlayArrow, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("فحص المصدر")
                  }
                  OutlinedButton(
                    onClick = {
                      onReviewEpisodeReport(
                        report.id,
                        EpisodeIssueReportStatus.REVIEWED,
                        SourceStatus.TEMPORARILY_UNAVAILABLE,
                      )
                    },
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = CrimsonError),
                  ) {
                    Text("مراجعة وتعطيل مؤقت")
                  }
                }
                TextButton(
                  onClick = {
                    onReviewEpisodeReport(report.id, EpisodeIssueReportStatus.DISMISSED, null)
                  }
                ) {
                  Icon(Icons.Rounded.CheckCircleOutline, contentDescription = null, modifier = Modifier.size(16.dp))
                  Spacer(modifier = Modifier.width(4.dp))
                  Text("إغلاق البلاغ")
                }
              }
            }
          }
        }
      }
    }

    // Section 2: Source Health Diagnostics
    item(key = "source_health_section_header", contentType = "section_header") {
      Spacer(modifier = Modifier.height(4.dp))
      Text(
        text = "حالة المصادر والفحص التقني (${filteredRows.size})",
        style = MaterialTheme.typography.titleMedium,
        fontWeight = FontWeight.Bold,
      )
    }

    if (filteredRows.isEmpty()) {
      item(key = "source_health_empty", contentType = "empty_card") {
        EmptyStateCard("لا توجد مصادر مطابقة لمعايير التصفية الحالية.")
      }
    } else {
      items(filteredRows, key = { "sh_${it.source.id}" }, contentType = { "source_health_card" }) { row ->
        val src = row.source
        val h = row.health
        val state = row.effectiveHealthState
        val stateColor = healthStateColor(state)
        val isTesting = src.id in testingSourceIds
        val now = System.currentTimeMillis()
        val cooldownSec =
          if (h != null && h.nextAllowedCheckAtMs > now) ((h.nextAllowedCheckAtMs - now) / 1000L).coerceAtLeast(1L)
          else 0L

        Surface(
          shape = RoundedCornerShape(14.dp),
          color = MaterialTheme.colorScheme.surfaceVariant,
          border = BorderStroke(1.dp, stateColor.copy(alpha = 0.45f)),
          modifier = Modifier.fillMaxWidth().testTag("source_health_card_${src.id}"),
        ) {
          Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.SpaceBetween,
              verticalAlignment = Alignment.CenterVertically,
            ) {
              Column(modifier = Modifier.weight(1f)) {
                Text(
                  text = "${row.animeTitle} • م${src.seasonNumber} ح${src.episodeNumber}",
                  style = MaterialTheme.typography.titleSmall,
                  fontWeight = FontWeight.Bold,
                  maxLines = 1,
                  overflow = TextOverflow.Ellipsis,
                )
                Text(
                  text = "${src.sourceName} (#${src.id.take(10)}) • ${src.providerId}",
                  style = MaterialTheme.typography.labelSmall,
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
              }
              AdminBadgeChip(translateHealthStateAr(state), stateColor)
            }

            FlowRow(
              horizontalArrangement = Arrangement.spacedBy(6.dp),
              verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
              AdminBadgeChip(translateSourceTypeAr(src.sourceType), MaterialTheme.colorScheme.primary)
              AdminBadgeChip("${src.language} / ${src.subtitleLanguage}", MaterialTheme.colorScheme.secondary)
              AdminBadgeChip(translateCheckOriginAr(row.effectiveOrigin), MaterialTheme.colorScheme.onSurfaceVariant)
              if (row.openReportsCount > 0) {
                AdminBadgeChip("بلاغات: ${row.openReportsCount}", CrimsonError)
              }
              if (h?.httpStatusCode != null) {
                AdminBadgeChip("HTTP ${h.httpStatusCode}", stateColor)
              }
            }

            if (h != null && h.failureCategory != HealthFailureCategory.NONE.name) {
              Text(
                text = "التصنيف: ${translateFailureCategoryAr(h.failureCategory)}",
                style = MaterialTheme.typography.labelMedium,
                color = stateColor,
              )
            }

            val detailsText = h?.safeErrorDetails ?: src.lastError
            if (!detailsText.isNullOrBlank()) {
              Text(
                text = detailsText,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurface,
              )
            }

            Text(
              text =
                if (h?.lastCheckedAtMs != null) {
                  "آخر فحص: ${dateFmt.format(Date(h.lastCheckedAtMs))} • إخفاقات متتالية: ${h.consecutiveFailures}"
                } else {
                  "لم يجرِ فحص تقني لهذا المصدر بعد • الحالة الإدارية: ${translateSourceStatusAr(src.status)}"
                },
              style = MaterialTheme.typography.labelSmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.spacedBy(8.dp),
              verticalAlignment = Alignment.CenterVertically,
            ) {
              Button(
                onClick = { onTestSingleSource(src.id, false) },
                enabled = !isTesting && cooldownSec == 0L,
                modifier = Modifier.weight(1f).testTag("test_source_btn_${src.id}"),
              ) {
                if (isTesting) {
                  CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                } else {
                  Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                }
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                  when {
                    isTesting -> "جاري الفحص..."
                    cooldownSec > 0L -> "انتظر ${cooldownSec}ث"
                    else -> "فحص المصدر"
                  }
                )
              }

              val isActive =
                src.status == SourceStatus.ACTIVE.name || src.status == SourceStatus.AVAILABLE.name
              OutlinedButton(
                onClick = { onToggleSourceStatus(src) },
                colors =
                  ButtonDefaults.outlinedButtonColors(
                    contentColor = if (isActive) AmberGold else EmeraldSuccess
                  ),
              ) {
                Text(if (isActive) "تعطيل" else "تفعيل")
              }
            }
          }
        }
      }
    }

    // Section 3: Automated Anivexa Health Diagnostics (separate from user reports)
    if (anivexaHealthRecords.isNotEmpty()) {
      item(key = "anivexa_health_section_header", contentType = "section_header") {
        Spacer(modifier = Modifier.height(6.dp))
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Text(
            text = "فحوصات Anivexa التقنية (${filteredAnivexaRecords.size})",
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
          )
          TextButton(onClick = onClearAnivexaHealthRecords) {
            Text("مسح السجل")
          }
        }
        val providers = anivexaHealthRecords.map { it.providerKey }.distinct()
        if (providers.size > 1) {
          LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            item {
              FilterChip(
                selected = anivexaProviderFilter == null,
                onClick = { anivexaProviderFilter = null },
                label = { Text("كل المزوّدين") },
              )
            }
            items(providers, key = { "anivexa_filter_$it" }) { prov ->
              FilterChip(
                selected = anivexaProviderFilter == prov,
                onClick = { anivexaProviderFilter = if (anivexaProviderFilter == prov) null else prov },
                label = { Text(prov) },
              )
            }
          }
        }
      }

      items(
        filteredAnivexaRecords,
        key = { "anivexa_rec_${it.id}" },
        contentType = { "anivexa_health_card" },
      ) { rec ->
        val recColor =
          when (rec.state) {
            AnivexaHealthState.PLAYBACK_CONFIRMED,
            AnivexaHealthState.MANIFEST_VALIDATED,
            AnivexaHealthState.API_REACHABLE -> EmeraldSuccess
            AnivexaHealthState.EMBED_PAGE_REACHABLE,
            AnivexaHealthState.REQUEST_PENDING -> ElectricBlue
            AnivexaHealthState.RATE_LIMITED,
            AnivexaHealthState.TIMEOUT,
            AnivexaHealthState.TEMPORARILY_UNAVAILABLE -> AmberGold
            AnivexaHealthState.FAILED,
            AnivexaHealthState.UNSUPPORTED -> CrimsonError
            AnivexaHealthState.NOT_TESTED -> MaterialTheme.colorScheme.onSurfaceVariant
          }
        Surface(
          shape = RoundedCornerShape(14.dp),
          color = MaterialTheme.colorScheme.surfaceVariant,
          border = BorderStroke(1.dp, recColor.copy(alpha = 0.45f)),
          modifier = Modifier.fillMaxWidth().testTag("anivexa_health_card_${rec.id}"),
        ) {
          Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.SpaceBetween,
              verticalAlignment = Alignment.CenterVertically,
            ) {
              Text(
                text =
                  buildString {
                    append(rec.providerKey)
                    rec.animeId?.let { append(" • #$it") }
                    rec.episodeNumber?.let { append(" ح$it") }
                  },
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
              )
              AdminBadgeChip(rec.state.labelAr, recColor)
            }
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
              AdminBadgeChip(rec.checkType, MaterialTheme.colorScheme.secondary)
              AdminBadgeChip("${rec.durationMs}ms", MaterialTheme.colorScheme.onSurfaceVariant)
              rec.httpStatus?.let { AdminBadgeChip("HTTP $it", recColor) }
            }
            rec.safeError?.takeIf { it.isNotBlank() }?.let { err ->
              Text(text = err, style = MaterialTheme.typography.bodySmall)
            }
            Text(
              text = "وقت الفحص: ${dateFmt.format(Date(rec.checkedAtMs))}",
              style = MaterialTheme.typography.labelSmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }
        }
      }
    }
  }
}

private fun stateSortPriority(state: String): Int =
  when (state) {
    SourceHealthState.FAILED.name -> 0
    SourceHealthState.TIMED_OUT.name -> 1
    SourceHealthState.UNSUPPORTED.name -> 2
    SourceHealthState.TEMPORARILY_UNAVAILABLE.name -> 3
    SourceHealthState.UNTESTED.name -> 4
    SourceHealthState.PENDING_TEST.name -> 5
    SourceHealthState.EMBED_REACHABLE.name -> 6
    SourceHealthState.ACCESSIBLE_VERIFIED.name -> 7
    else -> 8
  }
