package com.example.ui.screens.admin

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CloudDownload
import androidx.compose.material.icons.rounded.DynamicFeed
import androidx.compose.material.icons.rounded.Flag
import androidx.compose.material.icons.rounded.HealthAndSafety
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material.icons.rounded.LibraryBooks
import androidx.compose.material.icons.rounded.Movie
import androidx.compose.material.icons.rounded.People
import androidx.compose.material.icons.rounded.PlayCircle
import androidx.compose.material.icons.rounded.PlaylistAdd
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.core.provider.addons.AddonHealthStatus
import com.example.core.provider.addons.AddonRuntimeState
import com.example.data.local.AuditLogEntity
import com.example.data.repository.AdminStats
import com.example.ui.theme.AmberGold
import com.example.ui.theme.CrimsonError
import com.example.ui.theme.EmeraldSuccess
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AdminDashboardTab(
  stats: AdminStats?,
  isLoadingStats: Boolean,
  statsError: String?,
  isSyncing: Boolean,
  recentAuditLogs: List<AuditLogEntity>,
  onRetryStats: () -> Unit,
  onTriggerSync: () -> Unit,
  onQuickAddAnime: () -> Unit,
  onQuickImportAniList: () -> Unit,
  onQuickAddSeason: () -> Unit,
  onQuickAddEpisode: () -> Unit,
  onQuickBulkEpisodes: () -> Unit,
  onQuickAddSource: () -> Unit,
  onNavigateTab: (Int) -> Unit,
  managedAddonStates: List<AddonRuntimeState> = emptyList(),
) {
  val dateFmt = remember { SimpleDateFormat("MM/dd HH:mm", Locale.getDefault()) }

  LazyColumn(
    modifier = Modifier.fillMaxSize(),
    contentPadding = PaddingValues(bottom = 32.dp),
    verticalArrangement = Arrangement.spacedBy(14.dp),
  ) {
    if (isLoadingStats && stats == null) {
      item { LinearProgressIndicator(modifier = Modifier.fillMaxWidth()) }
    }

    if (!statsError.isNullOrBlank()) {
      item {
        Surface(
          shape = RoundedCornerShape(14.dp),
          color = CrimsonError.copy(alpha = 0.14f),
          border = BorderStroke(1.dp, CrimsonError.copy(alpha = 0.5f)),
          modifier = Modifier.fillMaxWidth(),
        ) {
          Row(
            modifier = Modifier.padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
          ) {
            Text(
              statsError,
              color = CrimsonError,
              style = MaterialTheme.typography.bodyMedium,
              modifier = Modifier.weight(1f),
            )
            TextButton(onClick = onRetryStats) {
              Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
              Spacer(modifier = Modifier.width(4.dp))
              Text("إعادة المحاولة")
            }
          }
        }
      }
    }

    item {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Text(
          "نظرة عامة على النظام",
          style = MaterialTheme.typography.titleMedium,
          fontWeight = FontWeight.Bold,
          color = MaterialTheme.colorScheme.onBackground,
        )
        TextButton(onClick = onRetryStats, enabled = !isLoadingStats) {
          Icon(Icons.Rounded.Refresh, contentDescription = "تحديث الإحصائيات", modifier = Modifier.size(18.dp))
          Spacer(modifier = Modifier.width(4.dp))
          Text("تحديث")
        }
      }
    }

    item {
      val s = stats
      Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
          KpiStatCard(
            title = "إجمالي الأنميات",
            value = s?.totalAnimeCached?.toString() ?: "—",
            icon = Icons.Rounded.Movie,
            accent = MaterialTheme.colorScheme.primary,
            onClick = { onNavigateTab(AdminTabs.CATALOG) },
            modifier = Modifier.weight(1f),
          )
          KpiStatCard(
            title = "إجمالي المواسم",
            value = s?.totalSeasons?.toString() ?: "—",
            icon = Icons.Rounded.Layers,
            accent = MaterialTheme.colorScheme.secondary,
            onClick = { onNavigateTab(AdminTabs.SEASONS_EPISODES) },
            modifier = Modifier.weight(1f),
          )
        }
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
          KpiStatCard(
            title = "إجمالي الحلقات",
            value = s?.totalEpisodes?.toString() ?: "—",
            icon = Icons.Rounded.DynamicFeed,
            accent = MaterialTheme.colorScheme.tertiary,
            onClick = { onNavigateTab(AdminTabs.SEASONS_EPISODES) },
            modifier = Modifier.weight(1f),
          )
          KpiStatCard(
            title = "مصادر الفيديو الكلية",
            value = s?.totalVideoSources?.toString() ?: "—",
            icon = Icons.Rounded.PlayCircle,
            accent = MaterialTheme.colorScheme.primary,
            onClick = { onNavigateTab(AdminTabs.SOURCES) },
            modifier = Modifier.weight(1f),
          )
        }
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
          KpiStatCard(
            title = "مصادر نشطة",
            value = s?.activeVideoSources?.toString() ?: "—",
            icon = Icons.Rounded.PlayCircle,
            accent = EmeraldSuccess,
            onClick = { onNavigateTab(AdminTabs.SOURCES) },
            modifier = Modifier.weight(1f),
          )
          KpiStatCard(
            title = "معطّلة / متعطلة",
            value = s?.disabledOrBrokenSources?.toString() ?: "—",
            icon = Icons.Rounded.PlayCircle,
            accent = if ((s?.disabledOrBrokenSources ?: 0) > 0) AmberGold else MaterialTheme.colorScheme.onSurfaceVariant,
            onClick = { onNavigateTab(AdminTabs.SOURCES) },
            modifier = Modifier.weight(1f),
          )
        }
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
          KpiStatCard(
            title = "المستخدمون",
            value = s?.totalUsers?.toString() ?: "—",
            icon = Icons.Rounded.People,
            accent = MaterialTheme.colorScheme.secondary,
            onClick = { onNavigateTab(AdminTabs.USERS) },
            modifier = Modifier.weight(1f),
          )
          KpiStatCard(
            title = "بلاغات التعليقات",
            value = s?.openReports?.toString() ?: "—",
            icon = Icons.Rounded.Flag,
            accent = if ((s?.openReports ?: 0) > 0) CrimsonError else EmeraldSuccess,
            onClick = { onNavigateTab(AdminTabs.MODERATION) },
            modifier = Modifier.weight(1f),
          )
        }
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
          KpiStatCard(
            title = "بلاغات الحلقات المفتوحة",
            value = s?.openEpisodeIssueReports?.toString() ?: "—",
            icon = Icons.Rounded.HealthAndSafety,
            accent = if ((s?.openEpisodeIssueReports ?: 0) > 0) CrimsonError else EmeraldSuccess,
            onClick = { onNavigateTab(AdminTabs.HEALTH_REPORTS) },
            modifier = Modifier.weight(1f),
          )
          KpiStatCard(
            title = "مصادر بأعطال / مهل",
            value = s?.failingHealthChecks?.toString() ?: "—",
            icon = Icons.Rounded.HealthAndSafety,
            accent = if ((s?.failingHealthChecks ?: 0) > 0) AmberGold else EmeraldSuccess,
            onClick = { onNavigateTab(AdminTabs.HEALTH_REPORTS) },
            modifier = Modifier.weight(1f),
          )
        }
        if (managedAddonStates.isNotEmpty()) {
          val enabledCount = managedAddonStates.count { it.config.enabled }
          val onlineCount = managedAddonStates.count { it.config.enabled && it.healthStatus == AddonHealthStatus.ONLINE }
          KpiStatCard(
            title = "الإضافات المربوطة (Kitsu • TMDB • MediaFusion • Comet • OpenSubtitles)",
            value = "$enabledCount مفعّلة ($onlineCount مفحوصة)",
            icon = Icons.Rounded.Sync,
            accent = if (onlineCount > 0) EmeraldSuccess else MaterialTheme.colorScheme.secondary,
            onClick = { onNavigateTab(AdminTabs.SETTINGS) },
            modifier = Modifier.fillMaxWidth(),
          )
        }
      }
    }

    item {
      Text(
        "إجراءات سريعة",
        style = MaterialTheme.typography.titleMedium,
        fontWeight = FontWeight.Bold,
        color = MaterialTheme.colorScheme.onBackground,
      )
      Spacer(modifier = Modifier.height(8.dp))
      FlowRow(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        QuickActionChip("إضافة أنمي", Icons.Rounded.Add, onQuickAddAnime)
        QuickActionChip("استيراد من AniList", Icons.Rounded.CloudDownload, onQuickImportAniList)
        QuickActionChip("إضافة موسم", Icons.Rounded.Layers, onQuickAddSeason)
        QuickActionChip("إضافة حلقة", Icons.Rounded.Add, onQuickAddEpisode)
        QuickActionChip("حلقات دفعة واحدة", Icons.Rounded.PlaylistAdd, onQuickBulkEpisodes)
        QuickActionChip("إضافة مصدر فيديو", Icons.Rounded.PlayCircle, onQuickAddSource)
        QuickActionChip("إدارة الكتالوج", Icons.Rounded.LibraryBooks) { onNavigateTab(AdminTabs.CATALOG) }
        QuickActionChip("تقارير الحلقات والمصادر", Icons.Rounded.HealthAndSafety) {
          onNavigateTab(AdminTabs.HEALTH_REPORTS)
        }
        QuickActionChip("مراجعة التعليقات", Icons.Rounded.Flag) { onNavigateTab(AdminTabs.MODERATION) }
      }
      Spacer(modifier = Modifier.height(10.dp))
      Button(
        onClick = onTriggerSync,
        enabled = !isSyncing,
        modifier = Modifier.fillMaxWidth(),
      ) {
        if (isSyncing) {
          CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
        } else {
          Icon(Icons.Rounded.Sync, contentDescription = null)
        }
        Spacer(modifier = Modifier.width(8.dp))
        Text(if (isSyncing) "جاري مزامنة الكتالوج..." else "تحديث ومزامنة الكتالوج من AniList")
      }
    }

    item {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Text(
          "أحدث العمليات الإدارية (${recentAuditLogs.size})",
          style = MaterialTheme.typography.titleMedium,
          fontWeight = FontWeight.Bold,
          color = MaterialTheme.colorScheme.onBackground,
        )
        TextButton(onClick = { onNavigateTab(AdminTabs.LOGS) }) { Text("عرض السجل الكامل") }
      }
    }

    if (recentAuditLogs.isEmpty()) {
      item {
        Surface(
          shape = RoundedCornerShape(12.dp),
          color = MaterialTheme.colorScheme.surfaceVariant,
          border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
          modifier = Modifier.fillMaxWidth(),
        ) {
          Text(
            "لا توجد عمليات مسجلة بعد.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(16.dp),
          )
        }
      }
    } else {
      items(recentAuditLogs.take(6), key = { it.id }) { log ->
        Surface(
          shape = RoundedCornerShape(12.dp),
          color = MaterialTheme.colorScheme.surfaceVariant,
          border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
          modifier = Modifier.fillMaxWidth(),
        ) {
          Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.SpaceBetween,
              verticalAlignment = Alignment.CenterVertically,
            ) {
              Text(
                translateAuditActionAr(log.action),
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.secondary,
              )
              Text(
                dateFmt.format(Date(log.createdAt)),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
            }
            Text(
              "بواسطة ${log.adminUsername} • #${log.targetId}${log.details.takeIf { it.isNotBlank() }?.let { " — $it" }.orEmpty()}",
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onSurface,
            )
          }
        }
      }
    }
  }
}

@Composable
private fun KpiStatCard(
  title: String,
  value: String,
  icon: ImageVector,
  accent: Color,
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
) {
  Surface(
    shape = RoundedCornerShape(14.dp),
    color = MaterialTheme.colorScheme.surfaceVariant,
    border = BorderStroke(1.dp, accent.copy(alpha = 0.32f)),
    modifier = modifier.clickable(onClick = onClick),
  ) {
    Column(
      modifier = Modifier.padding(12.dp),
      verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Text(
          title,
          style = MaterialTheme.typography.labelMedium,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Icon(icon, contentDescription = null, tint = accent, modifier = Modifier.size(18.dp))
      }
      Text(
        value,
        style = MaterialTheme.typography.headlineMedium,
        fontWeight = FontWeight.Bold,
        color = accent,
      )
    }
  }
}

@Composable
private fun QuickActionChip(
  label: String,
  icon: ImageVector,
  onClick: () -> Unit,
) {
  OutlinedButton(
    onClick = onClick,
    shape = RoundedCornerShape(12.dp),
    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
  ) {
    Icon(icon, contentDescription = null, modifier = Modifier.size(16.dp))
    Spacer(modifier = Modifier.width(6.dp))
    Text(label, style = MaterialTheme.typography.labelLarge)
  }
}
