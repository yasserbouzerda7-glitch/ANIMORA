package com.example.ui.screens.admin

import android.content.Intent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Dashboard
import androidx.compose.material.icons.rounded.Flag
import androidx.compose.material.icons.rounded.HealthAndSafety
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material.icons.rounded.LibraryBooks
import androidx.compose.material.icons.rounded.People
import androidx.compose.material.icons.rounded.PlayCircle
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.local.EpisodeEntity
import com.example.data.local.ManagedSeasonEntity
import com.example.data.local.ProfileEntity
import com.example.data.local.SourceStatus
import com.example.data.local.UserRole
import com.example.data.local.VideoSourceEntity
import com.example.data.model.AnimeSummary
import com.example.ui.theme.CrimsonError

private data class AdminTabItem(
  val index: Int,
  val title: String,
  val icon: ImageVector,
)

@Composable
fun AdminScreen(
  viewModel: AdminViewModel,
  currentProfile: ProfileEntity?,
  onBack: () -> Unit,
) {
  CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
    AdminScreenContent(
      viewModel = viewModel,
      currentProfile = currentProfile,
      onBack = onBack,
    )
  }
}

@Composable
private fun AdminScreenContent(
  viewModel: AdminViewModel,
  currentProfile: ProfileEntity?,
  onBack: () -> Unit,
) {
  val stats by viewModel.stats.collectAsStateWithLifecycle()
  val statsError by viewModel.statsError.collectAsStateWithLifecycle()
  val isLoadingStats by viewModel.isLoadingStats.collectAsStateWithLifecycle()
  val allSources by viewModel.allSources.collectAsStateWithLifecycle()
  val cachedAnime by viewModel.cachedAnime.collectAsStateWithLifecycle()
  val managedSeasons by viewModel.managedSeasons.collectAsStateWithLifecycle()
  val allEpisodes by viewModel.allEpisodes.collectAsStateWithLifecycle()
  val users by viewModel.users.collectAsStateWithLifecycle()
  val reports by viewModel.reports.collectAsStateWithLifecycle()
  val recentComments by viewModel.recentComments.collectAsStateWithLifecycle()
  val settings by viewModel.appSettings.collectAsStateWithLifecycle()
  val auditLogs by viewModel.auditLogs.collectAsStateWithLifecycle()
  val syncLogs by viewModel.syncLogs.collectAsStateWithLifecycle()
  val isSyncing by viewModel.isSyncing.collectAsStateWithLifecycle()
  val feedback by viewModel.feedback.collectAsStateWithLifecycle()
  val selectedTab by viewModel.selectedTab.collectAsStateWithLifecycle()
  val selectedAnimeId by viewModel.selectedAnimeId.collectAsStateWithLifecycle()
  val selectedSeasonNumber by viewModel.selectedSeasonNumber.collectAsStateWithLifecycle()
  val selectedEpisodeNumber by viewModel.selectedEpisodeNumber.collectAsStateWithLifecycle()
  val anilistResults by viewModel.anilistSearchResults.collectAsStateWithLifecycle()
  val isSearchingAnilist by viewModel.isSearchingAnilist.collectAsStateWithLifecycle()
  val anilistError by viewModel.anilistSearchError.collectAsStateWithLifecycle()
  val pendingImportConflict by viewModel.pendingImportConflict.collectAsStateWithLifecycle()
  val pendingAnimeSaveConflict by viewModel.pendingAnimeSaveConflict.collectAsStateWithLifecycle()
  val bulkResult by viewModel.bulkResult.collectAsStateWithLifecycle()
  val sylnSnapshot by viewModel.sylnSnapshot.collectAsStateWithLifecycle()
  val isTestingSyln by viewModel.isTestingSyln.collectAsStateWithLifecycle()
  val anivexaSnapshot by viewModel.anivexaSnapshot.collectAsStateWithLifecycle()
  val isTestingAnivexa by viewModel.isTestingAnivexa.collectAsStateWithLifecycle()
  val anivexaHealthRecords by viewModel.anivexaHealthRecords.collectAsStateWithLifecycle()
  val anivexaAdminTestAnimeId by viewModel.anivexaAdminTestAnimeId.collectAsStateWithLifecycle()
  val anivexaAdminProviderResults by viewModel.anivexaAdminProviderResults.collectAsStateWithLifecycle()
  val anivexaLastWatchTestMessage by viewModel.anivexaLastWatchTestMessage.collectAsStateWithLifecycle()
  val animeDocSnapshot by viewModel.animeDocSnapshot.collectAsStateWithLifecycle()
  val isTestingAnimeDoc by viewModel.isTestingAnimeDoc.collectAsStateWithLifecycle()
  val animeDocLastTestMessage by viewModel.animeDocLastTestMessage.collectAsStateWithLifecycle()
  val animeDocLastSearchResult by viewModel.animeDocLastSearchResult.collectAsStateWithLifecycle()
  val animeDocLastDetailResult by viewModel.animeDocLastDetailResult.collectAsStateWithLifecycle()
  val animeDocLastMediaResult by viewModel.animeDocLastMediaResult.collectAsStateWithLifecycle()
  val animeDocMappings by viewModel.animeDocMappings.collectAsStateWithLifecycle()
  val sourceHealthStatuses by viewModel.sourceHealthStatuses.collectAsStateWithLifecycle()
  val episodeIssueReports by viewModel.episodeIssueReports.collectAsStateWithLifecycle()
  val openEpisodeReportsCount by viewModel.openEpisodeReportsCount.collectAsStateWithLifecycle()
  val healthCheckTimeoutSec by viewModel.healthCheckTimeoutSec.collectAsStateWithLifecycle()
  val testingSourceIds by viewModel.testingSourceIds.collectAsStateWithLifecycle()
  val isBatchTestingHealth by viewModel.isBatchTestingHealth.collectAsStateWithLifecycle()
  val healthExportSharePayload by viewModel.healthExportSharePayload.collectAsStateWithLifecycle()
  val managedAddonStates by viewModel.managedAddonStates.collectAsStateWithLifecycle()
  val testingAddonSlotIds by viewModel.testingAddonSlotIds.collectAsStateWithLifecycle()
  val isTestingAllAddons by viewModel.isTestingAllAddons.collectAsStateWithLifecycle()
  val lastAddonLiveTestReport by viewModel.lastAddonLiveTestReport.collectAsStateWithLifecycle()
  val isRunningAddonLiveTest by viewModel.isRunningAddonLiveTest.collectAsStateWithLifecycle()
  val adMonetizationSnapshot by viewModel.adMonetizationSnapshot.collectAsStateWithLifecycle()

  val context = LocalContext.current
  val snackbarHostState = remember { SnackbarHostState() }

  // Dialog states
  var animeEditorState by remember { mutableStateOf<Pair<AnimeSummary?, Boolean>?>(null) }
  var showAniListImportDialog by remember { mutableStateOf(false) }
  var seasonDialogState by remember { mutableStateOf<Pair<Long, ManagedSeasonEntity?>?>(null) }
  var episodeDialogState by remember { mutableStateOf<Triple<Long, Int, EpisodeEntity?>?>(null) }
  var bulkDialogContext by remember { mutableStateOf<Pair<Long, Int>?>(null) }
  var editingSource by remember { mutableStateOf<VideoSourceEntity?>(null) }
  var showSourceDialog by remember { mutableStateOf(false) }

  // Strict DB-role verification in UI + Repository
  if (currentProfile == null || currentProfile.role != UserRole.ADMIN.name) {
    Scaffold(containerColor = MaterialTheme.colorScheme.background) { pad ->
      Column(
        modifier = Modifier.fillMaxSize().padding(pad).padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
      ) {
        Icon(
          Icons.Rounded.Security,
          contentDescription = null,
          tint = CrimsonError,
          modifier = Modifier.size(56.dp),
        )
        Spacer(modifier = Modifier.height(12.dp))
        Text(
          "يتطلب صلاحيات المشرف للوصول إلى لوحة الإدارة",
          style = MaterialTheme.typography.titleLarge,
          fontWeight = FontWeight.Bold,
          color = CrimsonError,
        )
        Spacer(modifier = Modifier.height(16.dp))
        Button(onClick = onBack) { Text("عودة") }
      }
    }
    return
  }

  val adminId = currentProfile.id

  LaunchedEffect(adminId) { viewModel.refreshStats(adminId) }

  LaunchedEffect(feedback) {
    feedback?.let {
      snackbarHostState.showSnackbar(it)
      viewModel.clearFeedback()
    }
  }

  LaunchedEffect(healthExportSharePayload) {
    val payload = healthExportSharePayload ?: return@LaunchedEffect
    val shareIntent =
      Intent(Intent.ACTION_SEND).apply {
        type = "text/plain"
        putExtra(Intent.EXTRA_SUBJECT, payload.first)
        putExtra(Intent.EXTRA_TEXT, payload.second)
      }
    runCatching { context.startActivity(Intent.createChooser(shareIntent, payload.first)) }
    viewModel.consumeHealthExportSharePayload()
  }

  val defaultAnimeId = selectedAnimeId ?: cachedAnime.firstOrNull()?.id ?: 1L
  val openReportsCount = stats?.openReports ?: reports.count { it.status == "OPEN" }
  val failingHealthCount = stats?.failingHealthChecks ?: 0
  val healthBadgeCount = openEpisodeReportsCount + failingHealthCount

  val tabs =
    remember(openReportsCount, healthBadgeCount) {
      listOf(
        AdminTabItem(AdminTabs.DASHBOARD, "الرئيسية", Icons.Rounded.Dashboard),
        AdminTabItem(
          AdminTabs.HEALTH_REPORTS,
          if (healthBadgeCount > 0) "تقارير الحلقات والمصادر ($healthBadgeCount)"
          else "تقارير الحلقات والمصادر",
          Icons.Rounded.HealthAndSafety,
        ),
        AdminTabItem(AdminTabs.CATALOG, "الكتالوج", Icons.Rounded.LibraryBooks),
        AdminTabItem(AdminTabs.SEASONS_EPISODES, "المواسم والحلقات", Icons.Rounded.Layers),
        AdminTabItem(AdminTabs.SOURCES, "مصادر الفيديو", Icons.Rounded.PlayCircle),
        AdminTabItem(
          AdminTabs.MODERATION,
          if (openReportsCount > 0) "البلاغات ($openReportsCount)" else "البلاغات",
          Icons.Rounded.Flag,
        ),
        AdminTabItem(AdminTabs.USERS, "المستخدمون", Icons.Rounded.People),
        AdminTabItem(AdminTabs.LOGS, "السجلات والمزامنة", Icons.Rounded.History),
        AdminTabItem(AdminTabs.SETTINGS, "الإعدادات", Icons.Rounded.Settings),
      )
    }

  Scaffold(
    containerColor = MaterialTheme.colorScheme.background,
    snackbarHost = { SnackbarHost(snackbarHostState) },
    floatingActionButton = {
      if (selectedTab == AdminTabs.SOURCES) {
        FloatingActionButton(
          onClick = {
            editingSource = null
            showSourceDialog = true
          },
          containerColor = MaterialTheme.colorScheme.secondary,
          contentColor = MaterialTheme.colorScheme.onSecondary,
          modifier = Modifier.testTag("admin_add_source_fab"),
        ) {
          Icon(Icons.Rounded.Add, contentDescription = "إضافة مصدر فيديو")
        }
      }
    },
  ) { innerPadding ->
    Column(
      modifier = Modifier.fillMaxSize().padding(innerPadding).padding(horizontal = 16.dp)
    ) {
      Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        IconButton(onClick = onBack) {
          Icon(
            Icons.AutoMirrored.Rounded.ArrowBack,
            contentDescription = "رجوع",
            tint = MaterialTheme.colorScheme.onBackground,
          )
        }
        Column(modifier = Modifier.weight(1f)) {
          Text(
            "لوحة تحكم ANIMORA",
            style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onBackground,
          )
          Text(
            "مشرف الجلسة: ${currentProfile.username}",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.secondary,
          )
        }
      }

      LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        items(tabs, key = { it.index }) { tab ->
          FilterChip(
            selected = selectedTab == tab.index,
            onClick = { viewModel.selectTab(tab.index) },
            leadingIcon = {
              Icon(tab.icon, contentDescription = null, modifier = Modifier.size(16.dp))
            },
            label = { Text(tab.title) },
          )
        }
      }

      Spacer(modifier = Modifier.height(12.dp))

      when (selectedTab) {
        AdminTabs.HEALTH_REPORTS ->
          AdminHealthReportsTab(
            cachedAnime = cachedAnime,
            allSources = allSources,
            healthStatuses = sourceHealthStatuses,
            episodeIssueReports = episodeIssueReports,
            selectedAnimeId = selectedAnimeId,
            timeoutSeconds = healthCheckTimeoutSec,
            testingSourceIds = testingSourceIds,
            isBatchTesting = isBatchTestingHealth,
            onSelectAnimeFilter = { animeId -> viewModel.selectAnimeContext(animeId) },
            onTestSingleSource = { sourceId, bypass ->
              viewModel.testSingleSource(adminId, sourceId, bypassCooldown = bypass)
            },
            onTestBatchSources = { sourceIds ->
              viewModel.testBatchHealthSources(adminId, sourceIds)
            },
            onToggleSourceStatus = { src ->
              val isCurrentlyActive =
                src.status == SourceStatus.ACTIVE.name || src.status == SourceStatus.AVAILABLE.name
              val next = if (isCurrentlyActive) SourceStatus.DISABLED else SourceStatus.ACTIVE
              viewModel.updateSourceStatus(adminId, src.id, next)
            },
            onReviewEpisodeReport = { reportId, newStatus, updateSourceStatus ->
              viewModel.reviewEpisodeIssueReport(adminId, reportId, newStatus, updateSourceStatus)
            },
            onUpdateTimeoutSeconds = { sec -> viewModel.updateHealthCheckTimeout(adminId, sec) },
            onExportJson = { viewModel.exportHealthReport(adminId, asCsv = false) },
            onExportCsv = { viewModel.exportHealthReport(adminId, asCsv = true) },
            anivexaHealthRecords = anivexaHealthRecords,
            onClearAnivexaHealthRecords = { viewModel.clearAnivexaHealthRecords() },
          )

        AdminTabs.DASHBOARD ->
          AdminDashboardTab(
            stats = stats,
            isLoadingStats = isLoadingStats,
            statsError = statsError,
            isSyncing = isSyncing,
            recentAuditLogs = auditLogs,
            onRetryStats = { viewModel.refreshStats(adminId) },
            onTriggerSync = { viewModel.triggerCatalogSync(adminId) },
            onQuickAddAnime = { animeEditorState = null to true },
            onQuickImportAniList = { showAniListImportDialog = true },
            onQuickAddSeason = { seasonDialogState = defaultAnimeId to null },
            onQuickAddEpisode = {
              episodeDialogState = Triple(defaultAnimeId, selectedSeasonNumber, null)
            },
            onQuickBulkEpisodes = { bulkDialogContext = defaultAnimeId to selectedSeasonNumber },
            onQuickAddSource = {
              editingSource = null
              showSourceDialog = true
            },
            onNavigateTab = { viewModel.selectTab(it) },
            managedAddonStates = managedAddonStates,
          )

        AdminTabs.CATALOG ->
          AdminCatalogTab(
            cachedAnime = cachedAnime,
            managedSeasons = managedSeasons,
            allEpisodes = allEpisodes,
            allSources = allSources,
            onAddManualAnime = { animeEditorState = null to true },
            onOpenAniListImport = { showAniListImportDialog = true },
            onEditAnime = { anime -> animeEditorState = anime to false },
            onManageSeasonsAndEpisodes = { animeId -> viewModel.openSeasonsForAnime(animeId) },
            onManageSources = { animeId -> viewModel.openSourcesForAnime(animeId) },
            onToggleFeatured = { animeId, featured ->
              viewModel.toggleFeatured(adminId, animeId, featured)
            },
            onDeleteAnime = { animeId -> viewModel.deleteAnime(adminId, animeId) },
          )

        AdminTabs.SEASONS_EPISODES ->
          AdminSeasonsAndEpisodesTab(
            cachedAnime = cachedAnime,
            selectedAnimeId = selectedAnimeId,
            selectedSeasonNumber = selectedSeasonNumber,
            managedSeasons = managedSeasons,
            allEpisodes = allEpisodes,
            allSources = allSources,
            bulkResult = bulkResult,
            onSelectAnime = { animeId -> viewModel.selectAnimeContext(animeId) },
            onSelectSeason = { seasonNum -> viewModel.selectSeasonContext(seasonNum) },
            onOpenAddSeason = { animeId -> seasonDialogState = animeId to null },
            onEditSeason = { season -> seasonDialogState = season.animeId to season },
            onDeleteSeason = { animeId, seasonNum, cascade ->
              viewModel.deleteManagedSeason(adminId, animeId, seasonNum, cascade)
            },
            onOpenAddEpisode = { animeId, seasonNum ->
              episodeDialogState = Triple(animeId, seasonNum, null)
            },
            onEditEpisode = { ep ->
              episodeDialogState = Triple(ep.animeId, ep.seasonNumber, ep)
            },
            onDeleteEpisode = { epId -> viewModel.deleteEpisode(adminId, epId) },
            onOpenBulkCreator = { animeId, seasonNum ->
              bulkDialogContext = animeId to seasonNum
            },
            onOpenSourcesForEpisode = { animeId, seasonNum, epNum ->
              viewModel.openSourcesForAnime(animeId, seasonNum, epNum)
            },
            onDismissBulkResult = { viewModel.dismissBulkResult() },
          )

        AdminTabs.SOURCES ->
          AdminSourcesTab(
            cachedAnime = cachedAnime,
            allEpisodes = allEpisodes,
            allSources = allSources,
            selectedAnimeId = selectedAnimeId,
            selectedSeasonNumber = selectedSeasonNumber,
            selectedEpisodeNumber = selectedEpisodeNumber,
            onSelectAnimeFilter = { animeId -> viewModel.selectAnimeContext(animeId) },
            onSelectEpisodeFilter = { epNum -> viewModel.selectEpisodeContext(epNum) },
            onEditSource = { src ->
              editingSource = src
              showSourceDialog = true
            },
            onSetPrimary = { src -> viewModel.setPrimarySource(adminId, src) },
            onReorderSource = { src, moveUp -> viewModel.reorderSource(adminId, src, moveUp) },
            onToggleStatus = { src ->
              val isCurrentlyActive =
                src.status == SourceStatus.ACTIVE.name || src.status == SourceStatus.AVAILABLE.name
              val next = if (isCurrentlyActive) SourceStatus.DISABLED else SourceStatus.ACTIVE
              viewModel.updateSourceStatus(adminId, src.id, next)
            },
            onDeleteSource = { srcId -> viewModel.deleteSource(adminId, srcId) },
          )

        AdminTabs.MODERATION ->
          AdminModerationTab(
            reports = reports,
            recentComments = recentComments,
            onResolveReport = { reportId, status, commentId ->
              viewModel.resolveReport(adminId, reportId, status, commentId)
            },
            onDeleteComment = { commentId -> viewModel.deleteComment(adminId, commentId) },
          )

        AdminTabs.USERS ->
          AdminUsersTab(
            adminId = adminId,
            users = users,
            onUpdateRole = { targetId, role -> viewModel.updateUserRole(adminId, targetId, role) },
            onUpdateStatus = { targetId, status ->
              viewModel.suspendOrRestoreUser(adminId, targetId, status)
            },
          )

        AdminTabs.LOGS ->
          AdminLogsTab(
            isSyncing = isSyncing,
            syncLogs = syncLogs,
            auditLogs = auditLogs,
            onTriggerSync = { viewModel.triggerCatalogSync(adminId) },
          )

        AdminTabs.SETTINGS ->
          AdminSettingsTab(
            settings = settings,
            onSaveSetting = { k, v -> viewModel.updateSetting(adminId, k, v) },
            sylnSnapshot = sylnSnapshot,
            isTestingSyln = isTestingSyln,
            onToggleSylnEnabled = { enabled -> viewModel.setSylnEnabled(adminId, enabled) },
            onToggleSylnStrictMatch = { strict -> viewModel.setSylnStrictAniListMatch(adminId, strict) },
            onTestSylnConnection = { viewModel.testSylnConnection(adminId) },
            anivexaSnapshot = anivexaSnapshot,
            isTestingAnivexa = isTestingAnivexa,
            onToggleAnivexaEnabled = { enabled -> viewModel.setAnivexaEnabled(adminId, enabled) },
            onSaveAnivexaBaseUrl = { url, allowDev ->
              viewModel.saveAnivexaBaseUrl(adminId, url, allowDev)
            },
            onToggleAnivexaLocalDev = { allow -> viewModel.setAnivexaAllowLocalDevOrigin(adminId, allow) },
            onToggleAnivexaProvider = { key -> viewModel.toggleAnivexaProvider(adminId, key) },
            onToggleAnivexaStrictMatch = { strict ->
              viewModel.setAnivexaStrictAniListMapping(adminId, strict)
            },
            onTestAnivexaConnection = { viewModel.testAnivexaConnection(adminId) },
            onResetAnivexaBaseUrl = { viewModel.resetAnivexaBaseUrl(adminId) },
            onSetAnivexaTimeoutSeconds = { sec -> viewModel.setAnivexaTimeoutSeconds(adminId, sec) },
            anivexaTestAnimeId = anivexaAdminTestAnimeId,
            anivexaProviderResults = anivexaAdminProviderResults,
            anivexaLastWatchTestMessage = anivexaLastWatchTestMessage,
            onTestAnivexaEpisodes = { animeId, providerKey ->
              viewModel.testAnivexaEpisodes(adminId, animeId, providerKey)
            },
            onTestAnivexaWatch = { animeId, ep, providerKey, track ->
              viewModel.testAnivexaWatch(adminId, animeId, ep, providerKey, track)
            },
            diagnosticSummaryProvider = { viewModel.buildAnivexaDiagnosticSummary() },
            animeDocSnapshot = animeDocSnapshot,
            isTestingAnimeDoc = isTestingAnimeDoc,
            animeDocLastTestMessage = animeDocLastTestMessage,
            animeDocLastSearchResult = animeDocLastSearchResult,
            animeDocLastDetailResult = animeDocLastDetailResult,
            animeDocLastMediaResult = animeDocLastMediaResult,
            animeDocMappings = animeDocMappings,
            onToggleAnimeDocEnabled = { enabled -> viewModel.setAnimeDocEnabled(adminId, enabled) },
            onSaveAnimeDocBackendUrl = { url, allowDev ->
              viewModel.saveAnimeDocBackendUrl(adminId, url, allowDev)
            },
            onToggleAnimeDocLocalDev = { allow -> viewModel.setAnimeDocAllowLocalDevOrigin(adminId, allow) },
            onSetAnimeDocMediaCacheTtl = { min -> viewModel.setAnimeDocMediaCacheTtl(adminId, min) },
            onTestAnimeDocBackendStatus = { viewModel.testAnimeDocBackendStatus(adminId) },
            onTestAnimeDocSearch = { kw -> viewModel.testAnimeDocSearch(adminId, kw) },
            onTestAnimeDocDetail = { path -> viewModel.testAnimeDocDetail(adminId, path) },
            onTestAnimeDocMediaSources = { detailPath, subjectId, season, ep ->
              viewModel.testAnimeDocMediaSources(adminId, detailPath, subjectId, season, ep)
            },
            onClearAnimeDocCaches = { viewModel.clearAnimeDocCaches(adminId) },
            onRemoveAnimeDocMapping = { aid -> viewModel.removeAnimeDocMapping(adminId, aid) },
            animeDocDiagnosticSummaryProvider = { viewModel.buildAnimeDocDiagnosticSummary() },
            managedAddonStates = managedAddonStates,
            testingAddonSlotIds = testingAddonSlotIds,
            isTestingAllAddons = isTestingAllAddons,
            lastAddonLiveTestReport = lastAddonLiveTestReport,
            isRunningAddonLiveTest = isRunningAddonLiveTest,
            onSaveManagedAddonConfig = { slotId, url, enabled, alias ->
              viewModel.saveManagedAddonConfig(adminId, slotId, url, enabled, alias)
            },
            onResetManagedAddonDefault = { slotId ->
              viewModel.resetManagedAddonDefault(adminId, slotId)
            },
            onTestSingleManagedAddon = { slotId ->
              viewModel.testSingleManagedAddon(adminId, slotId)
            },
            onTestAllManagedAddons = { viewModel.testAllManagedAddons(adminId) },
            onRunAddonLiveLookupTest = { title -> viewModel.runAddonLiveLookupTest(adminId, title) },
            adMonetizationSnapshot = adMonetizationSnapshot,
            onToggleAdsEnabled = { enabled -> viewModel.setAdsEnabled(adminId, enabled) },
            onSaveAdMobUnitId = { unitId -> viewModel.saveAdMobInterstitialUnitId(adminId, unitId) },
            onResetAdMobUnitId = { viewModel.resetAdMobInterstitialUnitId(adminId) },
          )
      }
    }
  }

  animeEditorState?.let { (initialSummary, isNewDraft) ->
    AnimeEditorDialog(
      initial = initialSummary,
      isNewDraft = isNewDraft,
      onDismiss = { animeEditorState = null },
      onSave = {
        id,
        title,
        englishTitle,
        nativeTitle,
        synopsis,
        format,
        genresCsv,
        season,
        year,
        status,
        episodesCount,
        studio,
        malId,
        isFeatured,
        coverUrl,
        bannerUrl,
        allowOverwrite ->
        viewModel.upsertCustomAnime(
          adminUserId = adminId,
          id = id,
          title = title,
          englishTitle = englishTitle,
          nativeTitle = nativeTitle,
          synopsis = synopsis,
          format = format,
          genresCsv = genresCsv,
          season = season,
          year = year,
          status = status,
          episodesCount = episodesCount,
          studio = studio,
          malId = malId,
          isFeatured = isFeatured,
          coverUrl = coverUrl,
          bannerUrl = bannerUrl,
          allowOverwrite = allowOverwrite,
        )
        animeEditorState = null
      },
    )
  }

  if (showAniListImportDialog) {
    val existingIds = remember(cachedAnime) { cachedAnime.map { it.id }.toSet() }
    AniListImportDialog(
      existingAnimeIds = existingIds,
      results = anilistResults,
      isSearching = isSearchingAnilist,
      searchError = anilistError,
      onSearch = { viewModel.searchAniList(it) },
      onEditBeforeImport = { summary ->
        showAniListImportDialog = false
        animeEditorState = summary to false
      },
      onDirectImport = { summary ->
        viewModel.importFromAniList(adminId, summary, overwriteExisting = false)
      },
      onDismiss = {
        showAniListImportDialog = false
        viewModel.clearAniListSearch()
      },
    )
  }

  pendingImportConflict?.let { (summary, message) ->
    ConfirmActionDialog(
      title = "تأكيد استبدال بيانات أنمي موجود",
      message = "$message\nهل تريد تحديث بيانات هذا الأنمي في الكتالوج ببيانات AniList الجديدة؟",
      confirmLabel = "تحديث البيانات",
      isDestructive = false,
      onConfirm = {
        viewModel.importFromAniList(adminId, summary, overwriteExisting = true)
      },
      onDismiss = { viewModel.dismissImportConflict() },
    )
  }

  pendingAnimeSaveConflict?.let { (_, message) ->
    ConfirmActionDialog(
      title = "تنبيه وجود سجل مطابق",
      message = "$message\nهل تريد الكتابة فوق السجل الحالي وتحديثه؟",
      confirmLabel = "نعم، تحديث السجل",
      isDestructive = false,
      onConfirm = { viewModel.confirmOverwriteAnimeSave(adminId) },
      onDismiss = { viewModel.dismissAnimeSaveConflict() },
    )
  }

  seasonDialogState?.let { (animeId, existingSeason) ->
    val existingSeasonNumbers =
      managedSeasons.filter { it.animeId == animeId }.map { it.seasonNumber }
    val suggestedNum = (existingSeasonNumbers.maxOrNull() ?: 0) + 1
    SeasonEditorDialog(
      cachedAnime = cachedAnime,
      initialAnimeId = animeId,
      initialSeason = existingSeason,
      suggestedSeasonNumber = suggestedNum,
      onDismiss = { seasonDialogState = null },
      onSave = { aId, sNum, title, year, synopsis, cover, status, epHint, isEdit ->
        viewModel.upsertManagedSeason(
          adminUserId = adminId,
          animeId = aId,
          seasonNumber = sNum,
          title = title,
          releaseYear = year,
          synopsis = synopsis,
          coverUrl = cover,
          status = status,
          episodeCountHint = epHint,
          isEdit = isEdit,
        )
        seasonDialogState = null
      },
    )
  }

  episodeDialogState?.let { (animeId, seasonNum, existingEp) ->
    val existingEpsInSeason =
      allEpisodes.filter { it.animeId == animeId && it.seasonNumber == seasonNum }.map { it.episodeNumber }
    val suggestedEpNum = (existingEpsInSeason.maxOrNull() ?: 0) + 1
    EpisodeEditorDialog(
      cachedAnime = cachedAnime,
      initialAnimeId = animeId,
      initialSeasonNumber = seasonNum,
      initialEpisode = existingEp,
      suggestedEpisodeNumber = suggestedEpNum,
      onDismiss = { episodeDialogState = null },
      onSave = { aId, sNum, eNum, title, thumb, airDate, synopsis, durMin, isEdit ->
        viewModel.upsertEpisode(
          adminUserId = adminId,
          animeId = aId,
          seasonNumber = sNum,
          episodeNumber = eNum,
          title = title,
          thumbnailUrl = thumb,
          airDate = airDate,
          synopsis = synopsis,
          durationMinutes = durMin,
          isEdit = isEdit,
        )
        episodeDialogState = null
      },
    )
  }

  bulkDialogContext?.let { (animeId, seasonNum) ->
    BulkEpisodeCreatorDialog(
      cachedAnime = cachedAnime,
      allEpisodes = allEpisodes,
      initialAnimeId = animeId,
      initialSeasonNumber = seasonNum,
      onDismiss = { bulkDialogContext = null },
      onExecute = { aId, sNum, startEp, endEp, pattern, durMin, thumb, airDate, policy ->
        viewModel.bulkCreateEpisodes(
          adminUserId = adminId,
          animeId = aId,
          seasonNumber = sNum,
          startEpisode = startEp,
          endEpisode = endEp,
          titlePattern = pattern,
          durationMinutes = durMin,
          thumbnailUrl = thumb,
          airDate = airDate,
          conflictPolicy = policy,
        )
        bulkDialogContext = null
      },
    )
  }

  if (showSourceDialog) {
    SourceEditorDialog(
      initial = editingSource,
      cachedAnime = cachedAnime,
      allEpisodes = allEpisodes,
      defaultAnimeId = defaultAnimeId,
      defaultSeasonNumber = selectedSeasonNumber,
      defaultEpisodeNumber = selectedEpisodeNumber,
      onDismiss = { showSourceDialog = false },
      onSave = {
        animeId,
        season,
        episode,
        name,
        type,
        url,
        lang,
        subLang,
        quality,
        status,
        isPrimary,
        order,
        introStartMs,
        introEndMs,
        outroStartMs,
        outroEndMs ->
        viewModel.saveVideoSource(
          adminUserId = adminId,
          sourceId = editingSource?.id,
          animeId = animeId,
          seasonNumber = season,
          episodeNumber = episode,
          sourceName = name,
          sourceType = type,
          url = url,
          language = lang,
          subtitleLanguage = subLang,
          quality = quality,
          status = status,
          isPrimary = isPrimary,
          priorityOrder = order,
          introStartMs = introStartMs,
          introEndMs = introEndMs,
          outroStartMs = outroStartMs,
          outroEndMs = outroEndMs,
        )
        showSourceDialog = false
      },
    )
  }
}

