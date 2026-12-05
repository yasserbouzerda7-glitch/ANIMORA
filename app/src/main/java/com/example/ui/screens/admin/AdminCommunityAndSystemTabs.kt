package com.example.ui.screens.admin

import androidx.compose.animation.AnimatedVisibility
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Block
import androidx.compose.material.icons.rounded.CheckCircleOutline
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.core.ads.AdMonetizationSnapshot
import com.example.core.provider.addons.AddonLiveTestReport
import com.example.core.provider.addons.AddonRuntimeState
import com.example.core.provider.animedoc.AnimeDocCatalogData
import com.example.core.provider.animedoc.AnimeDocDetailData
import com.example.core.provider.animedoc.AnimeDocMapping
import com.example.core.provider.animedoc.AnimeDocMediaSourcesData
import com.example.core.provider.animedoc.AnimeDocProviderSnapshot
import com.example.core.provider.anivexa.ANIVEXA_PROVIDERS
import com.example.core.provider.anivexa.AnivexaHealthState
import com.example.core.provider.anivexa.AnivexaProviderResult
import com.example.core.provider.anivexa.AnivexaProviderSnapshot
import com.example.core.provider.anivexa.AnivexaProviderState
import com.example.core.provider.anivexa.DEFAULT_ANIVEXA_BASE_URL
import com.example.core.provider.syln.SylnProviderSnapshot
import com.example.core.provider.syln.SylnVerificationStatus
import com.example.data.local.AccountStatus
import com.example.data.local.AppSettingsEntity
import com.example.data.local.AuditLogEntity
import com.example.data.local.CommentEntity
import com.example.data.local.ProfileEntity
import com.example.data.local.ReportEntity
import com.example.data.local.ReportStatus
import com.example.data.local.SyncLogEntity
import com.example.data.local.UserRole
import com.example.ui.components.EmptyStateCard
import com.example.ui.theme.AmberGold
import com.example.ui.theme.CrimsonError
import com.example.ui.theme.EmeraldSuccess
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun AdminModerationTab(
  reports: List<ReportEntity>,
  recentComments: List<CommentEntity>,
  onResolveReport: (reportId: String, status: ReportStatus, deleteCommentId: String?) -> Unit,
  onDeleteComment: (String) -> Unit,
) {
  var showOpenOnly by remember { mutableStateOf(false) }
  var pendingDeleteComment by remember { mutableStateOf<CommentEntity?>(null) }

  val filteredReports =
    remember(reports, showOpenOnly) {
      if (showOpenOnly) reports.filter { it.status == ReportStatus.OPEN.name } else reports
    }

  LazyColumn(
    modifier = Modifier.fillMaxSize(),
    contentPadding = PaddingValues(bottom = 28.dp),
    verticalArrangement = Arrangement.spacedBy(10.dp),
  ) {
    item {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Text(
          "البلاغات (${filteredReports.size})",
          style = MaterialTheme.typography.titleMedium,
          fontWeight = FontWeight.Bold,
        )
        FilterChip(
          selected = showOpenOnly,
          onClick = { showOpenOnly = !showOpenOnly },
          label = { Text("المفتوحة فقط") },
        )
      }
    }

    if (filteredReports.isEmpty()) {
      item { EmptyStateCard("لا توجد بلاغات مسجلة حالياً.") }
    } else {
      items(filteredReports, key = { it.id }) { report ->
        val isOpen = report.status == ReportStatus.OPEN.name
        Surface(
          shape = RoundedCornerShape(12.dp),
          color = MaterialTheme.colorScheme.surfaceVariant,
          border = BorderStroke(1.dp, if (isOpen) AmberGold.copy(alpha = 0.6f) else MaterialTheme.colorScheme.outline),
          modifier = Modifier.fillMaxWidth(),
        ) {
          Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.SpaceBetween,
              verticalAlignment = Alignment.CenterVertically,
            ) {
              Text(
                "مُبلّغ: ${report.reporterUsername}",
                color = MaterialTheme.colorScheme.secondary,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Bold,
              )
              AdminBadgeChip(
                text = translateReportStatusAr(report.status),
                color = if (isOpen) AmberGold else EmeraldSuccess,
              )
            }
            Text(report.reason, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurface)
            if (isOpen) {
              Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(
                  onClick = { onResolveReport(report.id, ReportStatus.RESOLVED, report.commentId) },
                  colors = ButtonDefaults.buttonColors(containerColor = CrimsonError),
                ) {
                  Text("حذف التعليق وإغلاق البلاغ")
                }
                OutlinedButton(
                  onClick = { onResolveReport(report.id, ReportStatus.DISMISSED, null) }
                ) {
                  Text("تجاهل")
                }
              }
            }
          }
        }
      }
    }

    item {
      Text(
        "أحدث التعليقات (${recentComments.size})",
        style = MaterialTheme.typography.titleMedium,
        fontWeight = FontWeight.Bold,
        modifier = Modifier.padding(top = 6.dp),
      )
    }

    if (recentComments.isEmpty()) {
      item { EmptyStateCard("لا توجد تعليقات حديثة.") }
    } else {
      items(recentComments, key = { it.id }) { comment ->
        Surface(
          shape = RoundedCornerShape(12.dp),
          color = MaterialTheme.colorScheme.surfaceVariant,
          border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
          modifier = Modifier.fillMaxWidth(),
        ) {
          Row(
            modifier = Modifier.padding(12.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
              Text(
                "${comment.username} (أنمي #${comment.animeId}${comment.episodeNumber?.let { " • ح$it" }.orEmpty()})",
                color = MaterialTheme.colorScheme.secondary,
                style = MaterialTheme.typography.labelLarge,
              )
              Text(comment.content, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurface)
            }
            IconButton(onClick = { pendingDeleteComment = comment }) {
              Icon(Icons.Rounded.DeleteOutline, contentDescription = "حذف التعليق", tint = CrimsonError)
            }
          }
        }
      }
    }
  }

  pendingDeleteComment?.let { comment ->
    ConfirmActionDialog(
      title = "حذف التعليق",
      message = "هل تريد حذف تعليق «${comment.username}» نهائياً؟",
      confirmLabel = "حذف التعليق",
      isDestructive = true,
      onConfirm = {
        onDeleteComment(comment.id)
        pendingDeleteComment = null
      },
      onDismiss = { pendingDeleteComment = null },
    )
  }
}

@Composable
fun AdminUsersTab(
  adminId: String,
  users: List<ProfileEntity>,
  onUpdateRole: (targetUserId: String, nextRole: UserRole) -> Unit,
  onUpdateStatus: (targetUserId: String, nextStatus: AccountStatus) -> Unit,
) {
  var searchQuery by remember { mutableStateOf("") }
  var roleFilter by remember { mutableStateOf<String?>(null) }
  var pendingRoleChange by remember { mutableStateOf<Pair<ProfileEntity, UserRole>?>(null) }
  var pendingStatusChange by remember { mutableStateOf<Pair<ProfileEntity, AccountStatus>?>(null) }

  val filteredUsers =
    remember(users, searchQuery, roleFilter) {
      val q = searchQuery.trim().lowercase()
      users.filter { u ->
        val matchesQuery =
          q.isBlank() || u.username.lowercase().contains(q) || u.email.lowercase().contains(q)
        val matchesFilter =
          when (roleFilter) {
            "ADMIN" -> u.role == UserRole.ADMIN.name
            "SUSPENDED" -> u.accountStatus == AccountStatus.SUSPENDED.name
            else -> true
          }
        matchesQuery && matchesFilter
      }
    }

  Column(modifier = Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
    OutlinedTextField(
      value = searchQuery,
      onValueChange = { searchQuery = it },
      label = { Text("ابحث بالاسم أو البريد الإلكتروني") },
      leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
      singleLine = true,
      modifier = Modifier.fillMaxWidth(),
    )

    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
      listOf(null to "الجميع (${users.size})", "ADMIN" to "المشرفون", "SUSPENDED" to "الموقوفون")
        .forEach { (key, label) ->
          item {
            FilterChip(
              selected = roleFilter == key,
              onClick = { roleFilter = if (roleFilter == key) null else key },
              label = { Text(label) },
            )
          }
        }
    }

    if (filteredUsers.isEmpty()) {
      EmptyStateCard("لا يوجد مستخدمون مطابقون للبحث.")
    } else {
      LazyColumn(
        contentPadding = PaddingValues(bottom = 28.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        items(filteredUsers, key = { it.id }) { user ->
          val isSuspended = user.accountStatus == AccountStatus.SUSPENDED.name
          val isAdminUser = user.role == UserRole.ADMIN.name

          Surface(
            shape = RoundedCornerShape(12.dp),
            color = MaterialTheme.colorScheme.surfaceVariant,
            border = BorderStroke(1.dp, if (isSuspended) CrimsonError else MaterialTheme.colorScheme.outline),
            modifier = Modifier.fillMaxWidth(),
          ) {
            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
              Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
              ) {
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                  Text(user.username, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface)
                  Text(
                    user.email,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                  )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                  AdminBadgeChip(
                    text = if (isAdminUser) "مشرف" else "مستخدم",
                    color = if (isAdminUser) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.primary,
                  )
                  AdminBadgeChip(
                    text = if (isSuspended) "موقوف" else "نشط",
                    color = if (isSuspended) CrimsonError else EmeraldSuccess,
                  )
                }
              }

              if (user.id != adminId) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                  val nextRole = if (isAdminUser) UserRole.USER else UserRole.ADMIN
                  OutlinedButton(onClick = { pendingRoleChange = user to nextRole }) {
                    Text(if (nextRole == UserRole.ADMIN) "ترقية لمشرف" else "تحويل لمستخدم")
                  }
                  val nextStatus = if (isSuspended) AccountStatus.ACTIVE else AccountStatus.SUSPENDED
                  Button(
                    onClick = { pendingStatusChange = user to nextStatus },
                    colors =
                      ButtonDefaults.buttonColors(
                        containerColor = if (isSuspended) EmeraldSuccess else CrimsonError
                      ),
                  ) {
                    Icon(
                      if (isSuspended) Icons.Rounded.CheckCircleOutline else Icons.Rounded.Block,
                      contentDescription = null,
                      modifier = Modifier.size(16.dp),
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(if (isSuspended) "استعادة الحساب" else "تعليق الحساب")
                  }
                }
              }
            }
          }
        }
      }
    }
  }

  pendingRoleChange?.let { (user, nextRole) ->
    ConfirmActionDialog(
      title = "تغيير صلاحية المستخدم",
      message =
        if (nextRole == UserRole.ADMIN) "هل تريد منح «${user.username}» صلاحيات المشرف الكاملة؟"
        else "هل تريد سحب صلاحيات الإشراف من «${user.username}»؟",
      confirmLabel = "تأكيد التغيير",
      isDestructive = false,
      onConfirm = {
        onUpdateRole(user.id, nextRole)
        pendingRoleChange = null
      },
      onDismiss = { pendingRoleChange = null },
    )
  }

  pendingStatusChange?.let { (user, nextStatus) ->
    ConfirmActionDialog(
      title = if (nextStatus == AccountStatus.SUSPENDED) "تعليق الحساب" else "استعادة الحساب",
      message =
        if (nextStatus == AccountStatus.SUSPENDED) "سيتم منع «${user.username}» من تسجيل الدخول والمشاركة. هل تريد المتابعة؟"
        else "هل تريد إعادة تفعيل حساب «${user.username}»؟",
      confirmLabel = if (nextStatus == AccountStatus.SUSPENDED) "تعليق الآن" else "تفعيل",
      isDestructive = nextStatus == AccountStatus.SUSPENDED,
      onConfirm = {
        onUpdateStatus(user.id, nextStatus)
        pendingStatusChange = null
      },
      onDismiss = { pendingStatusChange = null },
    )
  }
}

@Composable
fun AdminLogsTab(
  isSyncing: Boolean,
  syncLogs: List<SyncLogEntity>,
  auditLogs: List<AuditLogEntity>,
  onTriggerSync: () -> Unit,
) {
  val fmt = remember { SimpleDateFormat("MM/dd HH:mm", Locale.getDefault()) }

  LazyColumn(
    modifier = Modifier.fillMaxSize(),
    contentPadding = PaddingValues(bottom = 28.dp),
    verticalArrangement = Arrangement.spacedBy(10.dp),
  ) {
    item {
      Button(
        onClick = onTriggerSync,
        enabled = !isSyncing,
        modifier = Modifier.fillMaxWidth().testTag("admin_trigger_sync_button"),
      ) {
        if (isSyncing) {
          CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
        } else {
          Icon(Icons.Rounded.Sync, contentDescription = null)
        }
        Spacer(modifier = Modifier.width(8.dp))
        Text(if (isSyncing) "جاري المزامنة..." else "تشغيل مزامنة الكتالوج والجدول الآن")
      }
    }

    item {
      Text(
        "سجل المزامنة (${syncLogs.size})",
        style = MaterialTheme.typography.titleMedium,
        fontWeight = FontWeight.Bold,
        color = MaterialTheme.colorScheme.onBackground,
      )
    }

    if (syncLogs.isEmpty()) {
      item { EmptyStateCard("لم يتم تسجيل عمليات مزامنة بعد.") }
    } else {
      items(syncLogs.take(25), key = { it.id }) { sync ->
        Surface(
          shape = RoundedCornerShape(12.dp),
          color = MaterialTheme.colorScheme.surfaceVariant,
          border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
          modifier = Modifier.fillMaxWidth(),
        ) {
          Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
              Text(
                if (sync.status == "SUCCESS") "مزامنة ناجحة" else "فشلت المزامنة",
                style = MaterialTheme.typography.labelLarge,
                color = if (sync.status == "SUCCESS") EmeraldSuccess else CrimsonError,
              )
              Text(
                fmt.format(Date(sync.createdAt)),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
            }
            Text(
              "العناصر المتزامنة: ${sync.itemsSynced}${sync.message.takeIf { it.isNotBlank() }?.let { " • $it" }.orEmpty()}",
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onSurface,
            )
          }
        }
      }
    }

    item {
      Text(
        "سجل تدقيق الإدارة (${auditLogs.size})",
        style = MaterialTheme.typography.titleMedium,
        fontWeight = FontWeight.Bold,
        color = MaterialTheme.colorScheme.onBackground,
      )
    }

    if (auditLogs.isEmpty()) {
      item { EmptyStateCard("لا توجد عمليات تدقيق إدارية مسجلة حتى الآن.") }
    } else {
      items(auditLogs.take(50), key = { it.id }) { log ->
        Surface(
          shape = RoundedCornerShape(12.dp),
          color = MaterialTheme.colorScheme.surfaceVariant,
          border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
          modifier = Modifier.fillMaxWidth(),
        ) {
          Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
              Text(
                translateAuditActionAr(log.action),
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.secondary,
              )
              Text(
                fmt.format(Date(log.createdAt)),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
            }
            Text(
              "بواسطة ${log.adminUsername} → #${log.targetId} ${log.details}",
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onSurface,
            )
          }
        }
      }
    }
  }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AdminSettingsTab(
  settings: List<AppSettingsEntity>,
  onSaveSetting: (key: String, value: String) -> Unit,
  sylnSnapshot: SylnProviderSnapshot? = null,
  isTestingSyln: Boolean = false,
  onToggleSylnEnabled: (Boolean) -> Unit = {},
  onToggleSylnStrictMatch: (Boolean) -> Unit = {},
  onTestSylnConnection: () -> Unit = {},
  anivexaSnapshot: AnivexaProviderSnapshot? = null,
  isTestingAnivexa: Boolean = false,
  onToggleAnivexaEnabled: (Boolean) -> Unit = {},
  onSaveAnivexaBaseUrl: (String, Boolean) -> Unit = { _, _ -> },
  onToggleAnivexaLocalDev: (Boolean) -> Unit = {},
  onToggleAnivexaProvider: (String) -> Unit = {},
  onToggleAnivexaStrictMatch: (Boolean) -> Unit = {},
  onTestAnivexaConnection: () -> Unit = {},
  onResetAnivexaBaseUrl: () -> Unit = {},
  onSetAnivexaTimeoutSeconds: (Long) -> Unit = {},
  anivexaTestAnimeId: Long = 16498L,
  anivexaProviderResults: Map<String, AnivexaProviderResult> = emptyMap(),
  anivexaLastWatchTestMessage: String? = null,
  onTestAnivexaEpisodes: (animeId: Long, providerKey: String?) -> Unit = { _, _ -> },
  onTestAnivexaWatch: (animeId: Long, episodeNumber: Int, providerKey: String, track: String) -> Unit = { _, _, _, _ -> },
  diagnosticSummaryProvider: (() -> String)? = null,
  animeDocSnapshot: AnimeDocProviderSnapshot? = null,
  isTestingAnimeDoc: Boolean = false,
  animeDocLastTestMessage: String? = null,
  animeDocLastSearchResult: AnimeDocCatalogData? = null,
  animeDocLastDetailResult: AnimeDocDetailData? = null,
  animeDocLastMediaResult: AnimeDocMediaSourcesData? = null,
  animeDocMappings: List<AnimeDocMapping> = emptyList(),
  onToggleAnimeDocEnabled: (Boolean) -> Unit = {},
  onSaveAnimeDocBackendUrl: (String, Boolean) -> Unit = { _, _ -> },
  onToggleAnimeDocLocalDev: (Boolean) -> Unit = {},
  onSetAnimeDocMediaCacheTtl: (Long) -> Unit = {},
  onTestAnimeDocBackendStatus: () -> Unit = {},
  onTestAnimeDocSearch: (String) -> Unit = {},
  onTestAnimeDocDetail: (String) -> Unit = {},
  onTestAnimeDocMediaSources: (String, String, Int, Int) -> Unit = { _, _, _, _ -> },
  onClearAnimeDocCaches: () -> Unit = {},
  onRemoveAnimeDocMapping: (Long) -> Unit = {},
  animeDocDiagnosticSummaryProvider: (() -> String)? = null,
  managedAddonStates: List<AddonRuntimeState> = emptyList(),
  testingAddonSlotIds: Set<String> = emptySet(),
  isTestingAllAddons: Boolean = false,
  lastAddonLiveTestReport: AddonLiveTestReport? = null,
  isRunningAddonLiveTest: Boolean = false,
  onSaveManagedAddonConfig: (slotId: String, manifestUrl: String, enabled: Boolean, nativeAlias: String) -> Unit = { _, _, _, _ -> },
  onResetManagedAddonDefault: (slotId: String) -> Unit = {},
  onTestSingleManagedAddon: (slotId: String) -> Unit = {},
  onTestAllManagedAddons: () -> Unit = {},
  onRunAddonLiveLookupTest: (sampleTitle: String) -> Unit = {},
  adMonetizationSnapshot: AdMonetizationSnapshot? = null,
  onToggleAdsEnabled: (Boolean) -> Unit = {},
  onSaveAdMobUnitId: (String) -> Unit = {},
  onResetAdMobUnitId: () -> Unit = {},
) {
  var settingKey by remember { mutableStateOf("announcement_banner") }
  var settingValue by remember { mutableStateOf("") }
  val fmt = remember { SimpleDateFormat("yyyy/MM/dd HH:mm", Locale.getDefault()) }
  val clipboardManager = LocalClipboardManager.current

  LazyColumn(
    modifier = Modifier.fillMaxSize(),
    contentPadding = PaddingValues(bottom = 28.dp),
    verticalArrangement = Arrangement.spacedBy(12.dp),
  ) {
    if (adMonetizationSnapshot != null) {
      item(key = "ad_monetization_settings_card") {
        AdminAdMonetizationCard(
          snapshot = adMonetizationSnapshot,
          onToggleAdsEnabled = onToggleAdsEnabled,
          onSaveAdMobUnitId = onSaveAdMobUnitId,
          onResetAdMobUnitId = onResetAdMobUnitId,
        )
      }
    }
    if (managedAddonStates.isNotEmpty()) {
      item(key = "managed_addons_settings_card") {
        AdminManagedAddonsCard(
          addons = managedAddonStates,
          testingSlotIds = testingAddonSlotIds,
          isTestingAll = isTestingAllAddons,
          lastLiveTestReport = lastAddonLiveTestReport,
          isRunningLiveTest = isRunningAddonLiveTest,
          onSaveAddonConfig = onSaveManagedAddonConfig,
          onResetAddonDefault = onResetManagedAddonDefault,
          onTestSingleAddon = onTestSingleManagedAddon,
          onTestAllAddons = onTestAllManagedAddons,
          onRunLiveLookupTest = onRunAddonLiveLookupTest,
        )
      }
    }
    if (animeDocSnapshot != null) {
      item(key = "animedoc_settings_card") {
        AdminAnimeDocDiagnosticsCard(
          snapshot = animeDocSnapshot,
          isTesting = isTestingAnimeDoc,
          lastTestMessage = animeDocLastTestMessage,
          lastSearchResult = animeDocLastSearchResult,
          lastDetailResult = animeDocLastDetailResult,
          lastMediaResult = animeDocLastMediaResult,
          mappings = animeDocMappings,
          onToggleEnabled = onToggleAnimeDocEnabled,
          onSaveBackendUrl = onSaveAnimeDocBackendUrl,
          onToggleLocalDev = onToggleAnimeDocLocalDev,
          onSetMediaCacheTtl = onSetAnimeDocMediaCacheTtl,
          onTestBackendStatus = onTestAnimeDocBackendStatus,
          onTestSearch = onTestAnimeDocSearch,
          onTestDetail = onTestAnimeDocDetail,
          onTestMediaSources = onTestAnimeDocMediaSources,
          onClearCaches = onClearAnimeDocCaches,
          onRemoveMapping = onRemoveAnimeDocMapping,
          diagnosticSummaryProvider = animeDocDiagnosticSummaryProvider,
        )
      }
    }
    if (anivexaSnapshot != null) {
      item(key = "anivexa_settings_card") {
        val prefs = anivexaSnapshot.prefs
        var baseUrlInput by remember(prefs.baseUrl) { mutableStateOf(prefs.baseUrl) }
        var allowLocalDevInput by remember(prefs.allowLocalDevOrigin) { mutableStateOf(prefs.allowLocalDevOrigin) }
        var testAnimeIdInput by remember(anivexaTestAnimeId) { mutableStateOf(anivexaTestAnimeId.toString()) }
        var testEpInput by remember { mutableStateOf("1") }
        var testTrackInput by remember { mutableStateOf("sub") }
        var selectedDiagProvider by remember { mutableStateOf(ANIVEXA_PROVIDERS.first().key) }
        var expandedDiagProvider by remember { mutableStateOf<String?>(null) }
        var copiedSummary by remember { mutableStateOf(false) }

        val lastState =
          AnivexaHealthState.entries.firstOrNull { it.name == prefs.lastCheckState }
            ?: AnivexaHealthState.NOT_TESTED
        val statusBadgeColor =
          when {
            !prefs.enabled -> MaterialTheme.colorScheme.secondary
            lastState == AnivexaHealthState.API_REACHABLE ||
              lastState == AnivexaHealthState.MANIFEST_VALIDATED ||
              lastState == AnivexaHealthState.PLAYBACK_CONFIRMED -> EmeraldSuccess
            lastState == AnivexaHealthState.RATE_LIMITED ||
              lastState == AnivexaHealthState.TIMEOUT ||
              lastState == AnivexaHealthState.TEMPORARILY_UNAVAILABLE -> AmberGold
            lastState == AnivexaHealthState.FAILED ||
              lastState == AnivexaHealthState.UNSUPPORTED -> CrimsonError
            anivexaSnapshot.isReadyForRequests -> EmeraldSuccess
            else -> AmberGold
          }
        val statusLabel =
          when {
            !prefs.enabled -> "معطّل (افتراضي)"
            !anivexaSnapshot.isOriginValid -> "ينتظر رابط خادم صالح"
            else -> lastState.labelAr
          }

        Surface(
          shape = RoundedCornerShape(14.dp),
          color = MaterialTheme.colorScheme.surfaceVariant,
          border = BorderStroke(1.dp, statusBadgeColor.copy(alpha = 0.5f)),
          modifier = Modifier.fillMaxWidth().testTag("admin_anivexa_provider_card"),
        ) {
          Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
          ) {
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.SpaceBetween,
              verticalAlignment = Alignment.CenterVertically,
            ) {
              Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                  "مزوّد الحلقات الخارجي: Anivexa API (اختياري)",
                  style = MaterialTheme.typography.titleMedium,
                  fontWeight = FontWeight.Bold,
                  color = MaterialTheme.colorScheme.onSurface,
                )
                Text(
                  "يتطلب خادم Anivexa مستضاف من قِبلك. معزول بالكامل ولا يؤثر على باقي التطبيق عند تعطيله.",
                  style = MaterialTheme.typography.bodySmall,
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
              }
              AdminBadgeChip(text = statusLabel, color = statusBadgeColor)
            }

            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.SpaceBetween,
              verticalAlignment = Alignment.CenterVertically,
            ) {
              Column(modifier = Modifier.weight(1f)) {
                Text("تفعيل مزوّد Anivexa", fontWeight = FontWeight.SemiBold)
                Text(
                  if (prefs.enabled) "سيتم استدعاء مسارات Anivexa عند توفر عنوان صالح"
                  else "متوقف كلياً — صفر طلبات شبكة نحو Anivexa",
                  style = MaterialTheme.typography.bodySmall,
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
              }
              Switch(
                checked = prefs.enabled,
                onCheckedChange = onToggleAnivexaEnabled,
                modifier = Modifier.testTag("admin_anivexa_enable_switch"),
              )
            }

            OutlinedTextField(
              value = baseUrlInput,
              onValueChange = { baseUrlInput = it },
              label = { Text("عنوان خادم Anivexa (Origin URL)") },
              placeholder = { Text(DEFAULT_ANIVEXA_BASE_URL) },
              singleLine = true,
              modifier = Modifier.fillMaxWidth().testTag("admin_anivexa_base_url_input"),
            )

            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
              Button(
                onClick = { onSaveAnivexaBaseUrl(baseUrlInput, allowLocalDevInput) },
                modifier = Modifier.weight(1f).testTag("admin_anivexa_save_url_button"),
              ) {
                Text("حفظ العنوان")
              }
              OutlinedButton(
                onClick = {
                  baseUrlInput = DEFAULT_ANIVEXA_BASE_URL
                  onResetAnivexaBaseUrl()
                },
                modifier = Modifier.testTag("admin_anivexa_reset_url_button"),
              ) {
                Text("إعادة للافتراضي")
              }
            }

            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.SpaceBetween,
              verticalAlignment = Alignment.CenterVertically,
            ) {
              Column(modifier = Modifier.weight(1f)) {
                Text("السماح بأصل التطوير المحلي (HTTP / LAN)", fontWeight = FontWeight.SemiBold)
                Text(
                  "ملاحظة أندرويد: localhost على الهاتف يشير للهاتف نفسه؛ استخدم 10.0.2.2 في المحاكي أو عنوان IP الشبكة المحلية.",
                  style = MaterialTheme.typography.bodySmall,
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
              }
              Switch(
                checked = allowLocalDevInput,
                onCheckedChange = { checked ->
                  allowLocalDevInput = checked
                  onToggleAnivexaLocalDev(checked)
                },
                modifier = Modifier.testTag("admin_anivexa_local_dev_switch"),
              )
            }

            Text(
              text = "مهلة الاستجابة (Timeout): ${prefs.timeoutSeconds} ثانية",
              style = MaterialTheme.typography.labelMedium,
              fontWeight = FontWeight.Bold,
            )
            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
              items(listOf(15L, 30L, 45L, 60L, 90L), key = { "timeout_$it" }) { sec ->
                FilterChip(
                  selected = prefs.timeoutSeconds == sec,
                  onClick = { onSetAnivexaTimeoutSeconds(sec) },
                  label = { Text("${sec}ث") },
                  modifier = Modifier.testTag("admin_anivexa_timeout_$sec"),
                )
              }
            }

            anivexaSnapshot.originValidationMessageAr?.let { msg ->
              Text(
                text = msg,
                style = MaterialTheme.typography.bodySmall,
                color = if (anivexaSnapshot.isOriginValid) AmberGold else CrimsonError,
              )
            }

            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.SpaceBetween,
              verticalAlignment = Alignment.CenterVertically,
            ) {
              Column(modifier = Modifier.weight(1f)) {
                Text("مطابقة صارمة لمعرّف AniList", fontWeight = FontWeight.SemiBold)
                Text(
                  "منع ربط أي استجابة تحتوي معرّف AniList متعارض مع العمل المفتوح",
                  style = MaterialTheme.typography.bodySmall,
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
              }
              Switch(
                checked = prefs.strictAniListMapping,
                onCheckedChange = onToggleAnivexaStrictMatch,
                modifier = Modifier.testTag("admin_anivexa_strict_match_switch"),
              )
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.4f))

            Text(
              text =
                if (prefs.selectedProviders.isEmpty()) "تصفية المزوّدين: الكل مفعّل (${ANIVEXA_PROVIDERS.size} مزوّد)"
                else "المزوّدون المحدّدون (${prefs.selectedProviders.size}):",
              style = MaterialTheme.typography.labelMedium,
              fontWeight = FontWeight.Bold,
            )
            FlowRow(
              horizontalArrangement = Arrangement.spacedBy(6.dp),
              verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
              ANIVEXA_PROVIDERS.forEach { desc ->
                val isSelected = desc.key in prefs.selectedProviders
                FilterChip(
                  selected = isSelected,
                  onClick = { onToggleAnivexaProvider(desc.key) },
                  label = { Text(desc.key) },
                  modifier = Modifier.testTag("anivexa_provider_chip_${desc.key}"),
                )
              }
            }

            val lastCheckLabel =
              if (prefs.lastCheckAtMs > 0L) {
                "${fmt.format(Date(prefs.lastCheckAtMs))} • ${lastState.labelAr} (${prefs.lastCheckDurationMs}ms)"
              } else {
                "لم يُسجَّل فحص بعد"
              }
            Text(
              "آخر تشخيص: $lastCheckLabel",
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
              prefs.lastCheckMessage,
              style = MaterialTheme.typography.bodySmall,
              color = statusBadgeColor,
              modifier = Modifier.testTag("admin_anivexa_last_diagnostic"),
            )

            OutlinedButton(
              onClick = onTestAnivexaConnection,
              enabled = !isTestingAnivexa && anivexaSnapshot.cooldownRemainingSec == 0L,
              modifier = Modifier.fillMaxWidth().testTag("admin_anivexa_test_button"),
            ) {
              if (isTestingAnivexa) {
                CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
              } else {
                Icon(Icons.Rounded.Sync, contentDescription = null, modifier = Modifier.size(18.dp))
              }
              Spacer(modifier = Modifier.width(8.dp))
              Text(
                when {
                  isTestingAnivexa -> "جاري فحص اتصال خادم Anivexa..."
                  anivexaSnapshot.cooldownRemainingSec > 0L ->
                    "تهدئة Rate Limit (${anivexaSnapshot.cooldownRemainingSec}ث)"
                  else -> "اختبار اتصال Anivexa الآن"
                }
              )
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.4f))

            Text(
              "أدوات فحص الحلقات والمشاهدة المباشر",
              style = MaterialTheme.typography.labelLarge,
              fontWeight = FontWeight.Bold,
            )
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
              OutlinedTextField(
                value = testAnimeIdInput,
                onValueChange = { testAnimeIdInput = it.filter(Char::isDigit) },
                label = { Text("AniList ID") },
                singleLine = true,
                modifier = Modifier.weight(1f).testTag("admin_anivexa_test_anime_id_input"),
              )
              OutlinedTextField(
                value = testEpInput,
                onValueChange = { testEpInput = it.filter(Char::isDigit) },
                label = { Text("رقم الحلقة") },
                singleLine = true,
                modifier = Modifier.weight(0.7f).testTag("admin_anivexa_test_ep_input"),
              )
            }

            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
              items(ANIVEXA_PROVIDERS, key = { "diag_sel_${it.key}" }) { desc ->
                FilterChip(
                  selected = selectedDiagProvider == desc.key,
                  onClick = { selectedDiagProvider = desc.key },
                  label = { Text(desc.displayName) },
                )
              }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
              FilterChip(
                selected = testTrackInput == "sub",
                onClick = { testTrackInput = "sub" },
                label = { Text("SUB") },
              )
              FilterChip(
                selected = testTrackInput == "dub",
                onClick = { testTrackInput = "dub" },
                label = { Text("DUB") },
              )
            }

            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
              OutlinedButton(
                onClick = {
                  val aid = testAnimeIdInput.toLongOrNull() ?: 16498L
                  onTestAnivexaEpisodes(aid, null)
                },
                enabled = !isTestingAnivexa,
                modifier = Modifier.weight(1f).testTag("admin_anivexa_test_episodes_button"),
              ) {
                Text("فحص الحلقات")
              }
              OutlinedButton(
                onClick = {
                  val aid = testAnimeIdInput.toLongOrNull() ?: 16498L
                  val ep = testEpInput.toIntOrNull()?.coerceAtLeast(1) ?: 1
                  onTestAnivexaWatch(aid, ep, selectedDiagProvider, testTrackInput)
                },
                enabled = !isTestingAnivexa,
                modifier = Modifier.weight(1f).testTag("admin_anivexa_test_watch_button"),
              ) {
                Text("فحص المشاهدة")
              }
            }

            anivexaLastWatchTestMessage?.let { msg ->
              Text(
                text = msg,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.secondary,
                modifier = Modifier.testTag("admin_anivexa_watch_test_result"),
              )
            }

            if (anivexaProviderResults.isNotEmpty()) {
              Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                anivexaProviderResults.values.forEach { res ->
                  val resColor =
                    when (res.state) {
                      AnivexaProviderState.SUCCESS -> EmeraldSuccess
                      AnivexaProviderState.LOADING,
                      AnivexaProviderState.TIMEOUT,
                      AnivexaProviderState.EMPTY -> AmberGold
                      else -> CrimsonError
                    }
                  Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    border = BorderStroke(1.dp, resColor.copy(alpha = 0.45f)),
                    modifier = Modifier.fillMaxWidth().testTag("admin_anivexa_diag_${res.providerKey}"),
                  ) {
                    Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                      Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                      ) {
                        Text(
                          text = "${res.displayName}: ${res.state.labelAr} (${res.episodes.size} • ${res.durationMs}ms)",
                          style = MaterialTheme.typography.labelMedium,
                          color = resColor,
                          modifier = Modifier.weight(1f),
                        )
                        Row {
                          if (!res.errorMessageAr.isNullOrBlank()) {
                            TextButton(
                              onClick = {
                                expandedDiagProvider =
                                  if (expandedDiagProvider == res.providerKey) null else res.providerKey
                              }
                            ) {
                              Text("التفاصيل")
                            }
                          }
                          IconButton(
                            onClick = {
                              val aid = testAnimeIdInput.toLongOrNull() ?: 16498L
                              onTestAnivexaEpisodes(aid, res.providerKey)
                            },
                            modifier = Modifier.size(32.dp),
                          ) {
                            Icon(Icons.Rounded.Refresh, contentDescription = "إعادة فحص المزوّد", modifier = Modifier.size(16.dp))
                          }
                        }
                      }
                      AnimatedVisibility(visible = expandedDiagProvider == res.providerKey && !res.errorMessageAr.isNullOrBlank()) {
                        Text(
                          text = "HTTP ${res.httpStatus ?: "-"} • ${res.errorMessageAr.orEmpty()}",
                          style = MaterialTheme.typography.bodySmall,
                          color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                      }
                    }
                  }
                }
              }
            }

            OutlinedButton(
              onClick = {
                val summary =
                  diagnosticSummaryProvider?.invoke()
                    ?: buildString {
                      appendLine("BaseUrl: ${prefs.baseUrl}")
                      appendLine("TimeoutSec: ${prefs.timeoutSeconds}")
                      appendLine("LastCheck: ${prefs.lastCheckState} - ${prefs.lastCheckMessage}")
                    }
                clipboardManager.setText(AnnotatedString(summary))
                copiedSummary = true
              },
              modifier = Modifier.fillMaxWidth().testTag("admin_anivexa_copy_summary_button"),
            ) {
              Icon(Icons.Rounded.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
              Spacer(modifier = Modifier.width(6.dp))
              Text(if (copiedSummary) "تم نسخ ملخص التشخيص" else "نسخ ملخص الفحص")
            }
          }
        }
      }
    }

    if (sylnSnapshot != null) {
      item {
        val cap = sylnSnapshot.capabilities
        val prefs = sylnSnapshot.prefs
        val isVerifiedReady =
          cap.verificationStatus == SylnVerificationStatus.VERIFIED_READY &&
            cap.isEndpointContractVerified
        val statusLabel =
          when {
            isVerifiedReady && prefs.enabled -> "موثّق ومفعّل"
            isVerifiedReady -> "موثّق (معطّل)"
            else -> "غير موثّق — قيد الانتظار"
          }
        val statusColor =
          when {
            isVerifiedReady && prefs.enabled -> EmeraldSuccess
            isVerifiedReady -> MaterialTheme.colorScheme.secondary
            else -> AmberGold
          }

        Surface(
          shape = RoundedCornerShape(14.dp),
          color = MaterialTheme.colorScheme.surfaceVariant,
          border = BorderStroke(1.dp, statusColor.copy(alpha = 0.5f)),
          modifier = Modifier.fillMaxWidth().testTag("admin_syln_provider_card"),
        ) {
          Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
          ) {
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.SpaceBetween,
              verticalAlignment = Alignment.CenterVertically,
            ) {
              Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                  "مزوّد البيانات والمصادر الخارجي: Syln.dev",
                  style = MaterialTheme.typography.titleMedium,
                  fontWeight = FontWeight.Bold,
                  color = MaterialTheme.colorScheme.onSurface,
                )
                Text(
                  "وحدة مستقلة ومعزولة لا تؤثر على AniList أو Jikan أو المصادر الحالية",
                  style = MaterialTheme.typography.bodySmall,
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
              }
              AdminBadgeChip(text = statusLabel, color = statusColor)
            }

            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.SpaceBetween,
              verticalAlignment = Alignment.CenterVertically,
            ) {
              Column(modifier = Modifier.weight(1f)) {
                Text("تفعيل وحدة Syln.dev", fontWeight = FontWeight.SemiBold)
                Text(
                  if (cap.canResolvePlayableSources()) "تفعيل جلب المصادر المصرّح بها"
                  else "معطّل وظيفياً بأمان لغياب التوثيق الرسمي وعقد التشغيل",
                  style = MaterialTheme.typography.bodySmall,
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
              }
              Switch(
                checked = prefs.enabled,
                onCheckedChange = onToggleSylnEnabled,
                modifier = Modifier.testTag("admin_syln_enable_switch"),
              )
            }

            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.SpaceBetween,
              verticalAlignment = Alignment.CenterVertically,
            ) {
              Column(modifier = Modifier.weight(1f)) {
                Text("مطابقة صارمة عبر AniList ID فقط", fontWeight = FontWeight.SemiBold)
                Text(
                  "منع الربط بالعنوان فقط وتجنّب التعديل التلقائي للكتالوج",
                  style = MaterialTheme.typography.bodySmall,
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
              }
              Switch(
                checked = prefs.strictAniListMatchOnly,
                onCheckedChange = onToggleSylnStrictMatch,
                modifier = Modifier.testTag("admin_syln_strict_match_switch"),
              )
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.4f))

            Text(
              "الحصة والحدود الموثقة: " +
                (cap.documentedRateLimitPerMinute?.let { "$it طلب/دقيقة" }
                  ?: "غير متوفرة — لم يتم التحقق من خطة أو حدود رسمية بعد"),
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onSurface,
            )

            val lastCheckLabel =
              if (prefs.lastCheckAtMs > 0L) {
                "${fmt.format(Date(prefs.lastCheckAtMs))} (${prefs.lastCheckStatus})"
              } else {
                "لم يُسجَّل فحص بعد"
              }
            Text(
              "آخر فحص اتصال: $lastCheckLabel",
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
              prefs.lastCheckMessage,
              style = MaterialTheme.typography.bodySmall,
              color = if (prefs.lastCheckStatus == "READY") EmeraldSuccess else AmberGold,
              modifier = Modifier.testTag("admin_syln_last_diagnostic"),
            )

            if (cap.missingRequirements.isNotEmpty() && !isVerifiedReady) {
              Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                  "متطلبات التوثيق المفقودة لتشغيل المزوّد:",
                  style = MaterialTheme.typography.labelMedium,
                  fontWeight = FontWeight.Bold,
                  color = MaterialTheme.colorScheme.secondary,
                )
                cap.missingRequirements.forEach { req ->
                  Text(
                    "• $req",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                  )
                }
              }
            }

            OutlinedButton(
              onClick = onTestSylnConnection,
              enabled = !isTestingSyln,
              modifier = Modifier.fillMaxWidth().testTag("admin_syln_test_button"),
            ) {
              if (isTestingSyln) {
                CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
              } else {
                Icon(Icons.Rounded.Sync, contentDescription = null, modifier = Modifier.size(18.dp))
              }
              Spacer(modifier = Modifier.width(8.dp))
              Text(if (isTestingSyln) "جاري فحص اتصال Syln.dev..." else "اختبار اتصال Syln.dev الآن")
            }
          }
        }
      }
    }

    item {
      Text(
        "إعدادات التطبيق العامة",
        style = MaterialTheme.typography.titleMedium,
        fontWeight = FontWeight.Bold,
      )
    }

    item {
      LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        listOf(
          "announcement_banner" to "شريط الإعلان",
          "maintenance_mode" to "وضع الصيانة",
          "default_video_quality" to "الجودة الافتراضية",
        ).forEach { (key, label) ->
          item {
            FilterChip(
              selected = settingKey == key,
              onClick = {
                settingKey = key
                settingValue = settings.firstOrNull { it.key == key }?.value.orEmpty()
              },
              label = { Text(label) },
            )
          }
        }
      }
    }

    item {
      Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedTextField(
          value = settingKey,
          onValueChange = { settingKey = it },
          label = { Text("مفتاح الإعداد") },
          modifier = Modifier.fillMaxWidth(),
        )
        OutlinedTextField(
          value = settingValue,
          onValueChange = { settingValue = it },
          label = { Text("القيمة") },
          modifier = Modifier.fillMaxWidth(),
        )
        Button(
          onClick = { onSaveSetting(settingKey, settingValue) },
          enabled = settingKey.isNotBlank(),
          modifier = Modifier.fillMaxWidth(),
        ) {
          Text("حفظ الإعداد")
        }
      }
    }

    if (settings.isEmpty()) {
      item { EmptyStateCard("لا توجد إعدادات مخصصة محفوظة حالياً.") }
    } else {
      items(settings, key = { it.key }) { item ->
        Surface(
          shape = RoundedCornerShape(12.dp),
          color = MaterialTheme.colorScheme.surfaceVariant,
          border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
          modifier = Modifier.fillMaxWidth(),
        ) {
          Row(
            modifier = Modifier.fillMaxWidth().padding(12.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Column(modifier = Modifier.weight(1f)) {
              Text(item.key, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.secondary)
              Text(item.value, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurface)
            }
            OutlinedButton(
              onClick = {
                settingKey = item.key
                settingValue = item.value
              }
            ) {
              Text("تعديل")
            }
          }
        }
      }
    }
  }
}

@Composable
private fun AdminAdMonetizationCard(
  snapshot: AdMonetizationSnapshot,
  onToggleAdsEnabled: (Boolean) -> Unit,
  onSaveAdMobUnitId: (String) -> Unit,
  onResetAdMobUnitId: () -> Unit,
) {
  var unitIdInput by remember(snapshot.interstitialUnitId) {
    mutableStateOf(snapshot.interstitialUnitId)
  }
  val badgeColor = if (snapshot.adsEnabled) EmeraldSuccess else AmberGold
  Surface(
    shape = RoundedCornerShape(14.dp),
    color = MaterialTheme.colorScheme.surfaceVariant,
    border = BorderStroke(1.dp, badgeColor.copy(alpha = 0.55f)),
    modifier = Modifier.fillMaxWidth().testTag("admin_ads_monetization_card"),
  ) {
    Column(
      modifier = Modifier.padding(14.dp),
      verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
          Text(
            text = "إعدادات الأرباح والإعلانات (AdMob)",
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onSurface,
          )
          Text(
            text = "الحلقة 1، 4، 7... إعلان إلزامي بدون تخطي • الحلقات 2، 3، 5، 6... نفس الرسالة مع خيار التخطي",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
        AdminBadgeChip(
          text = if (snapshot.adsEnabled) "مفعّل" else "متوقف",
          color = badgeColor,
        )
      }

      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Column(modifier = Modifier.weight(1f)) {
          Text("تفعيل بوابة الإعلانات قبل التشغيل", fontWeight = FontWeight.SemiBold)
          Text(
            text =
              if (snapshot.adsEnabled) "سيظهر الإعلان تلقائياً بنظام كل 3 حلقات إعلان إلزامي"
              else "الإعلانات متوقفة مؤقتاً — تبدأ الحلقات مباشرة",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
        Switch(
          checked = snapshot.adsEnabled,
          onCheckedChange = onToggleAdsEnabled,
          modifier = Modifier.testTag("admin_ads_enable_switch"),
        )
      }

      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        Surface(
          shape = RoundedCornerShape(10.dp),
          color = MaterialTheme.colorScheme.surfaceContainerHigh,
          modifier = Modifier.weight(1f),
        ) {
          Column(modifier = Modifier.padding(10.dp)) {
            Text("مشاهدات مكتملة", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text("${snapshot.impressionsCount}", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = EmeraldSuccess)
          }
        }
        Surface(
          shape = RoundedCornerShape(10.dp),
          color = MaterialTheme.colorScheme.surfaceContainerHigh,
          modifier = Modifier.weight(1f),
        ) {
          Column(modifier = Modifier.padding(10.dp)) {
            Text("مرات التخطي", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text("${snapshot.skipsCount}", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = AmberGold)
          }
        }
      }

      OutlinedTextField(
        value = unitIdInput,
        onValueChange = { unitIdInput = it },
        label = { Text("معرّف وحدة AdMob Interstitial") },
        singleLine = true,
        modifier = Modifier.fillMaxWidth().testTag("admin_admob_unit_id_input"),
      )

      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        Button(
          onClick = { onSaveAdMobUnitId(unitIdInput) },
          modifier = Modifier.weight(1f).testTag("admin_admob_save_button"),
        ) {
          Text("حفظ معرّف الإعلان")
        }
        OutlinedButton(
          onClick = onResetAdMobUnitId,
          modifier = Modifier.testTag("admin_admob_reset_button"),
        ) {
          Text("استعادة الافتراضي")
        }
      }
    }
  }
}
