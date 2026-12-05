package com.example.ui.screens.admin

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.core.ads.AdMonetizationManager
import com.example.core.ads.AdMonetizationSnapshot
import com.example.core.provider.addons.AddonLiveTestReport
import com.example.core.provider.addons.AddonRuntimeState
import com.example.core.provider.addons.AddonSlotConfig
import com.example.core.provider.addons.ManagedAddonVideoProvider
import com.example.core.provider.addons.PreconnectedAddonDefaults
import com.example.core.provider.animedoc.ANIMEDOC_DAILY_FREE_QUOTA
import com.example.core.provider.animedoc.AnimeDocCallResult
import com.example.core.provider.animedoc.AnimeDocCatalogData
import com.example.core.provider.animedoc.AnimeDocDetailData
import com.example.core.provider.animedoc.AnimeDocDiagnosticsSnapshot
import com.example.core.provider.animedoc.AnimeDocLocalPrefs
import com.example.core.provider.animedoc.AnimeDocMapping
import com.example.core.provider.animedoc.AnimeDocMediaSourcesData
import com.example.core.provider.animedoc.AnimeDocProviderSnapshot
import com.example.core.provider.animedoc.AnimeDocVideoProvider
import com.example.core.provider.anivexa.ANIVEXA_PROVIDERS
import com.example.core.provider.anivexa.AnivexaHealthCheckRecord
import com.example.core.provider.anivexa.AnivexaLocalPrefs
import com.example.core.provider.anivexa.AnivexaOriginValidator
import com.example.core.provider.anivexa.AnivexaProviderResult
import com.example.core.provider.anivexa.AnivexaProviderSnapshot
import com.example.core.provider.anivexa.AnivexaProviderState
import com.example.core.provider.anivexa.AnivexaVideoProvider
import com.example.core.provider.anivexa.DEFAULT_ANIVEXA_BASE_URL
import com.example.core.provider.syln.SylnLocalPrefs
import com.example.core.provider.syln.SylnProviderCapabilities
import com.example.core.provider.syln.SylnProviderSnapshot
import com.example.core.provider.syln.SylnVideoProvider
import com.example.core.health.SourceHealthChecker
import com.example.data.local.AccountStatus
import com.example.data.local.AnimeEntity
import com.example.data.local.AppSettingsEntity
import com.example.data.local.AuditLogEntity
import com.example.data.local.CommentEntity
import com.example.data.local.EpisodeEntity
import com.example.data.local.EpisodeIssueReportEntity
import com.example.data.local.EpisodeIssueReportStatus
import com.example.data.local.ManagedSeasonEntity
import com.example.data.local.ProfileEntity
import com.example.data.local.ReportEntity
import com.example.data.local.ReportStatus
import com.example.data.local.SourceHealthStatusEntity
import com.example.data.local.SourceStatus
import com.example.data.local.SourceType
import com.example.data.local.SyncLogEntity
import com.example.data.local.UserRole
import com.example.data.local.VideoSourceEntity
import com.example.data.model.AnimeSummary
import com.example.data.repository.AdminRepository
import com.example.data.repository.AdminStats
import com.example.data.repository.AnimeCatalogRepository
import com.example.data.repository.BulkConflictPolicy
import com.example.data.repository.BulkEpisodeResult
import com.example.data.repository.DuplicateAnimeConflictException
import com.example.data.repository.SourceHealthRepository
import com.example.data.repository.StreamingSourceRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

object AdminTabs {
  const val DASHBOARD = 0
  const val CATALOG = 1
  const val SEASONS_EPISODES = 2
  const val SOURCES = 3
  const val MODERATION = 4
  const val USERS = 5
  const val LOGS = 6
  const val SETTINGS = 7
  const val HEALTH_REPORTS = 8
}

class AdminViewModel(
  private val adminRepository: AdminRepository,
  private val streamingSourceRepository: StreamingSourceRepository,
  private val catalogRepository: AnimeCatalogRepository,
  private val sylnVideoProvider: SylnVideoProvider? = null,
  private val sourceHealthRepository: SourceHealthRepository? = null,
  private val anivexaVideoProvider: AnivexaVideoProvider? = null,
  private val animeDocVideoProvider: AnimeDocVideoProvider? = null,
  private val managedAddonVideoProvider: ManagedAddonVideoProvider? = null,
  private val adMonetizationManager: AdMonetizationManager? = null,
) : ViewModel() {

  private val _stats = MutableStateFlow<AdminStats?>(null)
  val stats: StateFlow<AdminStats?> = _stats.asStateFlow()

  private val _statsError = MutableStateFlow<String?>(null)
  val statsError: StateFlow<String?> = _statsError.asStateFlow()

  private val _isLoadingStats = MutableStateFlow(false)
  val isLoadingStats: StateFlow<Boolean> = _isLoadingStats.asStateFlow()

  private val _feedback = MutableStateFlow<String?>(null)
  val feedback: StateFlow<String?> = _feedback.asStateFlow()

  private val _isSyncing = MutableStateFlow(false)
  val isSyncing: StateFlow<Boolean> = _isSyncing.asStateFlow()

  private val _selectedTab = MutableStateFlow(AdminTabs.DASHBOARD)
  val selectedTab: StateFlow<Int> = _selectedTab.asStateFlow()

  private val _selectedAnimeId = MutableStateFlow<Long?>(null)
  val selectedAnimeId: StateFlow<Long?> = _selectedAnimeId.asStateFlow()

  private val _selectedSeasonNumber = MutableStateFlow(1)
  val selectedSeasonNumber: StateFlow<Int> = _selectedSeasonNumber.asStateFlow()

  private val _selectedEpisodeNumber = MutableStateFlow<Int?>(null)
  val selectedEpisodeNumber: StateFlow<Int?> = _selectedEpisodeNumber.asStateFlow()

  private val _anilistSearchResults = MutableStateFlow<List<AnimeSummary>>(emptyList())
  val anilistSearchResults: StateFlow<List<AnimeSummary>> = _anilistSearchResults.asStateFlow()

  private val _isSearchingAnilist = MutableStateFlow(false)
  val isSearchingAnilist: StateFlow<Boolean> = _isSearchingAnilist.asStateFlow()

  private val _anilistSearchError = MutableStateFlow<String?>(null)
  val anilistSearchError: StateFlow<String?> = _anilistSearchError.asStateFlow()

  private val _pendingImportConflict = MutableStateFlow<Pair<AnimeSummary, String>?>(null)
  val pendingImportConflict: StateFlow<Pair<AnimeSummary, String>?> =
    _pendingImportConflict.asStateFlow()

  private val _pendingAnimeSaveConflict = MutableStateFlow<Pair<AnimeEntity, String>?>(null)
  val pendingAnimeSaveConflict: StateFlow<Pair<AnimeEntity, String>?> =
    _pendingAnimeSaveConflict.asStateFlow()

  private val _bulkResult = MutableStateFlow<BulkEpisodeResult?>(null)
  val bulkResult: StateFlow<BulkEpisodeResult?> = _bulkResult.asStateFlow()

  val allSources: StateFlow<List<VideoSourceEntity>> =
    streamingSourceRepository
      .observeAllSources()
      .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

  val cachedAnime: StateFlow<List<AnimeSummary>> =
    catalogRepository
      .observeCachedCatalog()
      .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

  val managedSeasons: StateFlow<List<ManagedSeasonEntity>> =
    catalogRepository
      .observeAllManagedSeasons()
      .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

  val allEpisodes: StateFlow<List<EpisodeEntity>> =
    catalogRepository
      .observeAllEpisodes()
      .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

  val users: StateFlow<List<ProfileEntity>> =
    adminRepository
      .observeAllUsers()
      .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

  val reports: StateFlow<List<ReportEntity>> =
    adminRepository
      .observeAllReports()
      .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

  val recentComments: StateFlow<List<CommentEntity>> =
    adminRepository
      .observeRecentComments()
      .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

  val appSettings: StateFlow<List<AppSettingsEntity>> =
    adminRepository
      .observeAllSettings()
      .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

  val auditLogs: StateFlow<List<AuditLogEntity>> =
    adminRepository
      .observeAuditLogs()
      .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

  val syncLogs: StateFlow<List<SyncLogEntity>> =
    adminRepository
      .observeSyncLogs()
      .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

  private val _isTestingSyln = MutableStateFlow(false)
  val isTestingSyln: StateFlow<Boolean> = _isTestingSyln.asStateFlow()

  val sourceHealthStatuses: StateFlow<List<SourceHealthStatusEntity>> =
    (sourceHealthRepository?.observeAllHealthStatuses() ?: flowOf(emptyList()))
      .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

  val episodeIssueReports: StateFlow<List<EpisodeIssueReportEntity>> =
    (sourceHealthRepository?.observeAllEpisodeReports() ?: flowOf(emptyList()))
      .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

  val openEpisodeReportsCount: StateFlow<Int> =
    (sourceHealthRepository?.observeOpenEpisodeReportsCount() ?: flowOf(0))
      .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), 0)

  val healthCheckTimeoutSec: StateFlow<Int> =
    (sourceHealthRepository?.timeoutSeconds ?: MutableStateFlow(SourceHealthChecker.DEFAULT_TIMEOUT_SECONDS))

  private val _testingSourceIds = MutableStateFlow<Set<String>>(emptySet())
  val testingSourceIds: StateFlow<Set<String>> = _testingSourceIds.asStateFlow()

  private val _isBatchTestingHealth = MutableStateFlow(false)
  val isBatchTestingHealth: StateFlow<Boolean> = _isBatchTestingHealth.asStateFlow()

  private val _healthExportSharePayload = MutableStateFlow<Pair<String, String>?>(null)
  val healthExportSharePayload: StateFlow<Pair<String, String>?> =
    _healthExportSharePayload.asStateFlow()

  private val _isTestingAnivexa = MutableStateFlow(false)
  val isTestingAnivexa: StateFlow<Boolean> = _isTestingAnivexa.asStateFlow()

  private val _anivexaAdminTestAnimeId = MutableStateFlow(16498L)
  val anivexaAdminTestAnimeId: StateFlow<Long> = _anivexaAdminTestAnimeId.asStateFlow()

  private val _anivexaAdminProviderResults =
    MutableStateFlow<Map<String, AnivexaProviderResult>>(emptyMap())
  val anivexaAdminProviderResults: StateFlow<Map<String, AnivexaProviderResult>> =
    _anivexaAdminProviderResults.asStateFlow()

  private val _anivexaLastWatchTestMessage = MutableStateFlow<String?>(null)
  val anivexaLastWatchTestMessage: StateFlow<String?> = _anivexaLastWatchTestMessage.asStateFlow()

  val anivexaSnapshot: StateFlow<AnivexaProviderSnapshot> =
    (anivexaVideoProvider?.snapshotFlow
        ?: flowOf(
          AnivexaProviderSnapshot(
            prefs = AnivexaLocalPrefs(),
            isOriginValid = false,
            originValidationMessageAr = null,
            effectiveProviders = ANIVEXA_PROVIDERS.map { it.key },
          )
        ))
      .stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(5000L),
        AnivexaProviderSnapshot(
          prefs = AnivexaLocalPrefs(),
          isOriginValid = false,
          originValidationMessageAr = null,
          effectiveProviders = ANIVEXA_PROVIDERS.map { it.key },
        ),
      )

  val anivexaHealthRecords: StateFlow<List<AnivexaHealthCheckRecord>> =
    (anivexaVideoProvider?.healthRecordsFlow ?: flowOf(emptyList()))
      .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

  val sylnSnapshot: StateFlow<SylnProviderSnapshot> =
    (sylnVideoProvider?.snapshotFlow
        ?: flowOf(
          SylnProviderSnapshot(
            prefs = SylnLocalPrefs(),
            capabilities = SylnProviderCapabilities(),
            hasConfiguredBaseUrl = false,
            hasConfiguredApiKey = false,
          )
        ))
      .stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(5000L),
        SylnProviderSnapshot(
          prefs = SylnLocalPrefs(),
          capabilities = sylnVideoProvider?.capabilities ?: SylnProviderCapabilities(),
          hasConfiguredBaseUrl = false,
          hasConfiguredApiKey = false,
        ),
      )

  private val _isTestingAnimeDoc = MutableStateFlow(false)
  val isTestingAnimeDoc: StateFlow<Boolean> = _isTestingAnimeDoc.asStateFlow()

  private val defaultAddonRuntimeList: List<AddonRuntimeState> =
    PreconnectedAddonDefaults.ALL.map { def ->
      AddonRuntimeState(
        definition = def,
        config =
          AddonSlotConfig(
            slotId = def.slotId,
            manifestUrl = def.defaultManifestUrl,
            enabled = true,
            nativeDisplayAlias = def.defaultNativeAlias,
          ),
      )
    }

  val managedAddonStates: StateFlow<List<AddonRuntimeState>> =
    (managedAddonVideoProvider?.addonStatesFlow ?: flowOf(defaultAddonRuntimeList))
      .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), defaultAddonRuntimeList)

  private val _testingAddonSlotIds = MutableStateFlow<Set<String>>(emptySet())
  val testingAddonSlotIds: StateFlow<Set<String>> = _testingAddonSlotIds.asStateFlow()

  private val _isTestingAllAddons = MutableStateFlow(false)
  val isTestingAllAddons: StateFlow<Boolean> = _isTestingAllAddons.asStateFlow()

  private val _lastAddonLiveTestReport = MutableStateFlow<AddonLiveTestReport?>(null)
  val lastAddonLiveTestReport: StateFlow<AddonLiveTestReport?> = _lastAddonLiveTestReport.asStateFlow()

  private val _isRunningAddonLiveTest = MutableStateFlow(false)
  val isRunningAddonLiveTest: StateFlow<Boolean> = _isRunningAddonLiveTest.asStateFlow()

  private val _animeDocLastTestMessage = MutableStateFlow<String?>(null)
  val animeDocLastTestMessage: StateFlow<String?> = _animeDocLastTestMessage.asStateFlow()

  private val _animeDocLastSearchResult = MutableStateFlow<AnimeDocCatalogData?>(null)
  val animeDocLastSearchResult: StateFlow<AnimeDocCatalogData?> = _animeDocLastSearchResult.asStateFlow()

  private val _animeDocLastDetailResult = MutableStateFlow<AnimeDocDetailData?>(null)
  val animeDocLastDetailResult: StateFlow<AnimeDocDetailData?> = _animeDocLastDetailResult.asStateFlow()

  private val _animeDocLastMediaResult = MutableStateFlow<AnimeDocMediaSourcesData?>(null)
  val animeDocLastMediaResult: StateFlow<AnimeDocMediaSourcesData?> = _animeDocLastMediaResult.asStateFlow()

  val animeDocMappings: StateFlow<List<AnimeDocMapping>> =
    (animeDocVideoProvider?.mappingStore?.mappingsFlow?.map { map ->
        map.values.sortedByDescending { it.mappedAtMs }
      } ?: flowOf<List<AnimeDocMapping>>(emptyList()))
      .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

  val animeDocSnapshot: StateFlow<AnimeDocProviderSnapshot> =
    (animeDocVideoProvider?.snapshotFlow
        ?: flowOf(
          AnimeDocProviderSnapshot(
            prefs = AnimeDocLocalPrefs(),
            isBackendUrlValid = false,
            backendValidationMessageAr = null,
            effectiveBackendUrl = "",
            diagnostics = AnimeDocDiagnosticsSnapshot(),
            mappingsCount = 0,
          )
        ))
      .stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(5000L),
        AnimeDocProviderSnapshot(
          prefs = AnimeDocLocalPrefs(),
          isBackendUrlValid = false,
          backendValidationMessageAr = null,
          effectiveBackendUrl = "",
          diagnostics = AnimeDocDiagnosticsSnapshot(),
          mappingsCount = 0,
        ),
      )

  val adMonetizationSnapshot: StateFlow<AdMonetizationSnapshot> =
    (if (adMonetizationManager != null) {
        combine(
          adMonetizationManager.adsEnabledFlow,
          adMonetizationManager.interstitialUnitIdFlow,
          adMonetizationManager.adImpressionsCountFlow,
          adMonetizationManager.adSkipsCountFlow,
          adMonetizationManager.isAdLoadedReady,
        ) { enabled, unitId, impressions, skips, ready ->
          AdMonetizationSnapshot(
            adsEnabled = enabled,
            interstitialUnitId = unitId,
            impressionsCount = impressions,
            skipsCount = skips,
            isAdLoadedReady = ready,
          )
        }
      } else {
        flowOf(AdMonetizationSnapshot())
      })
      .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), AdMonetizationSnapshot())

  fun selectTab(tabIndex: Int) {
    _selectedTab.value = tabIndex
  }

  fun selectAnimeContext(animeId: Long?, seasonNumber: Int = 1, episodeNumber: Int? = null) {
    _selectedAnimeId.value = animeId
    _selectedSeasonNumber.value = seasonNumber.coerceAtLeast(1)
    _selectedEpisodeNumber.value = episodeNumber
  }

  fun selectSeasonContext(seasonNumber: Int) {
    _selectedSeasonNumber.value = seasonNumber.coerceAtLeast(1)
    _selectedEpisodeNumber.value = null
  }

  fun selectEpisodeContext(episodeNumber: Int?) {
    _selectedEpisodeNumber.value = episodeNumber
  }

  fun openSeasonsForAnime(animeId: Long) {
    selectAnimeContext(animeId = animeId, seasonNumber = 1, episodeNumber = null)
    _selectedTab.value = AdminTabs.SEASONS_EPISODES
  }

  fun openSourcesForAnime(animeId: Long, seasonNumber: Int = 1, episodeNumber: Int? = null) {
    selectAnimeContext(animeId = animeId, seasonNumber = seasonNumber, episodeNumber = episodeNumber)
    _selectedTab.value = AdminTabs.SOURCES
  }

  fun refreshStats(adminUserId: String) {
    viewModelScope.launch {
      _isLoadingStats.value = true
      _statsError.value = null
      adminRepository
        .loadStats(adminUserId)
        .onSuccess { _stats.value = it }
        .onFailure {
          val msg = it.localizedMessage ?: "تعذّر تحميل الإحصائيات"
          _statsError.value = msg
          _feedback.value = msg
        }
      _isLoadingStats.value = false
    }
  }

  fun searchAniList(query: String) {
    viewModelScope.launch {
      _isSearchingAnilist.value = true
      _anilistSearchError.value = null
      catalogRepository
        .searchAniListForAdmin(query)
        .onSuccess { _anilistSearchResults.value = it }
        .onFailure { _anilistSearchError.value = it.localizedMessage ?: "فشل البحث في AniList" }
      _isSearchingAnilist.value = false
    }
  }

  fun clearAniListSearch() {
    _anilistSearchResults.value = emptyList()
    _anilistSearchError.value = null
  }

  fun importFromAniList(
    adminUserId: String,
    summary: AnimeSummary,
    overwriteExisting: Boolean = false,
  ) {
    viewModelScope.launch {
      adminRepository
        .importAnimeFromAniList(adminUserId, summary, overwriteExisting)
        .onSuccess { imported ->
          _pendingImportConflict.value = null
          _selectedAnimeId.value = imported.id
          _feedback.value = "تم استيراد «${imported.titleEnglish ?: imported.titleRomaji}» بنجاح"
          refreshStats(adminUserId)
        }
        .onFailure { err ->
          if (err is DuplicateAnimeConflictException) {
            _pendingImportConflict.value = summary to (err.localizedMessage ?: "الأنمي موجود مسبقاً")
          } else {
            _feedback.value = err.localizedMessage ?: "تعذّر استيراد الأنمي"
          }
        }
    }
  }

  fun dismissImportConflict() {
    _pendingImportConflict.value = null
  }

  fun saveVideoSource(
    adminUserId: String,
    sourceId: String?,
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
  ) {
    viewModelScope.launch {
      streamingSourceRepository
        .upsertSource(
          adminUserId = adminUserId,
          sourceId = sourceId,
          animeId = animeId,
          seasonNumber = seasonNumber,
          episodeNumber = episodeNumber,
          sourceName = sourceName,
          sourceType = sourceType,
          url = url,
          language = language,
          subtitleLanguage = subtitleLanguage,
          quality = quality,
          status = status,
          isPrimary = isPrimary,
          priorityOrder = priorityOrder,
          introStartMs = introStartMs,
          introEndMs = introEndMs,
          outroStartMs = outroStartMs,
          outroEndMs = outroEndMs,
        )
        .onSuccess {
          _feedback.value = "تم حفظ مصدر الفيديو بنجاح"
          refreshStats(adminUserId)
        }
        .onFailure { _feedback.value = it.localizedMessage ?: "تعذّر حفظ المصدر" }
    }
  }

  fun updateSourceStatus(adminUserId: String, sourceId: String, status: SourceStatus) {
    viewModelScope.launch {
      streamingSourceRepository
        .updateSourceStatus(adminUserId, sourceId, status)
        .onSuccess {
          _feedback.value =
            when (status) {
              SourceStatus.ACTIVE -> "تم تفعيل المصدر بنجاح"
              SourceStatus.DISABLED -> "تم تعطيل المصدر بنجاح"
              else -> "تم تحديث حالة المصدر"
            }
          refreshStats(adminUserId)
        }
        .onFailure { _feedback.value = it.localizedMessage }
    }
  }

  fun reorderSource(adminUserId: String, source: VideoSourceEntity, moveUp: Boolean) {
    viewModelScope.launch {
      streamingSourceRepository
        .reorderSourcePriority(adminUserId, source, moveUp)
        .onSuccess { _feedback.value = "تم تحديث ترتيب أولوية المصدر" }
        .onFailure { _feedback.value = it.localizedMessage }
    }
  }

  fun setPrimarySource(adminUserId: String, source: VideoSourceEntity) {
    viewModelScope.launch {
      streamingSourceRepository
        .setPrimarySource(adminUserId, source)
        .onSuccess { _feedback.value = "تم تعيين المصدر الأساسي للحلقة" }
        .onFailure { _feedback.value = it.localizedMessage }
    }
  }

  fun deleteSource(adminUserId: String, sourceId: String) {
    viewModelScope.launch {
      streamingSourceRepository
        .deleteSource(adminUserId, sourceId)
        .onSuccess {
          _feedback.value = "تم حذف المصدر بنجاح"
          refreshStats(adminUserId)
        }
        .onFailure { _feedback.value = it.localizedMessage }
    }
  }

  fun toggleFeatured(adminUserId: String, animeId: Long, featured: Boolean) {
    viewModelScope.launch {
      adminRepository
        .setFeaturedAnime(adminUserId, animeId, featured)
        .onSuccess {
          _feedback.value = if (featured) "تم تمييز الأنمي في الواجهة" else "تمت إزالة التمييز عن الأنمي"
        }
        .onFailure { _feedback.value = it.localizedMessage }
    }
  }

  fun deleteAnime(adminUserId: String, animeId: Long) {
    viewModelScope.launch {
      adminRepository
        .deleteAnime(adminUserId, animeId)
        .onSuccess {
          if (_selectedAnimeId.value == animeId) {
            _selectedAnimeId.value = null
            _selectedEpisodeNumber.value = null
          }
          _feedback.value = "تم حذف الأنمي وجميع مواسمه وحلقاته"
          refreshStats(adminUserId)
        }
        .onFailure { _feedback.value = it.localizedMessage }
    }
  }

  fun upsertCustomAnime(
    adminUserId: String,
    id: Long,
    title: String,
    englishTitle: String = title,
    nativeTitle: String = "",
    synopsis: String = "",
    format: String = "TV",
    genresCsv: String = "",
    season: String? = null,
    year: Int? = null,
    status: String = "FINISHED",
    episodesCount: Int? = null,
    studio: String? = null,
    malId: Long? = null,
    isFeatured: Boolean = false,
    coverUrl: String? = null,
    bannerUrl: String? = null,
    allowOverwrite: Boolean = true,
  ) {
    viewModelScope.launch {
      val entity =
        AnimeEntity(
          id = id,
          malId = malId,
          titleRomaji = title.trim(),
          titleEnglish = englishTitle.trim().ifBlank { title.trim() },
          titleNative = nativeTitle.trim().ifBlank { null },
          synopsis = synopsis.trim(),
          format = format.trim().ifBlank { "TV" },
          genresCsv = genresCsv.trim(),
          season = season?.trim()?.takeIf { it.isNotBlank() },
          seasonYear = year,
          episodesCount = episodesCount,
          status = status.trim().ifBlank { "FINISHED" },
          studio = studio?.trim()?.takeIf { it.isNotBlank() },
          isFeatured = isFeatured,
          coverImageUrl = coverUrl?.trim()?.takeIf { it.isNotBlank() },
          bannerImageUrl = bannerUrl?.trim()?.takeIf { it.isNotBlank() } ?: coverUrl?.trim()?.takeIf { it.isNotBlank() },
        )
      adminRepository
        .upsertAnime(adminUserId, entity, allowOverwrite = allowOverwrite)
        .onSuccess {
          _pendingAnimeSaveConflict.value = null
          _selectedAnimeId.value = entity.id
          _feedback.value = "تم حفظ بيانات الأنمي بنجاح"
          refreshStats(adminUserId)
        }
        .onFailure { err ->
          if (err is DuplicateAnimeConflictException) {
            _pendingAnimeSaveConflict.value = entity to (err.localizedMessage ?: "الأنمي موجود مسبقاً")
          } else {
            _feedback.value = err.localizedMessage ?: "تعذّر حفظ الأنمي"
          }
        }
    }
  }

  fun confirmOverwriteAnimeSave(adminUserId: String) {
    val (entity, _) = _pendingAnimeSaveConflict.value ?: return
    upsertCustomAnime(
      adminUserId = adminUserId,
      id = entity.id,
      title = entity.titleRomaji,
      englishTitle = entity.titleEnglish ?: entity.titleRomaji,
      nativeTitle = entity.titleNative ?: "",
      synopsis = entity.synopsis,
      format = entity.format,
      genresCsv = entity.genresCsv,
      season = entity.season,
      year = entity.seasonYear,
      status = entity.status,
      episodesCount = entity.episodesCount,
      studio = entity.studio,
      malId = entity.malId,
      isFeatured = entity.isFeatured,
      coverUrl = entity.coverImageUrl,
      bannerUrl = entity.bannerImageUrl,
      allowOverwrite = true,
    )
  }

  fun dismissAnimeSaveConflict() {
    _pendingAnimeSaveConflict.value = null
  }

  fun upsertManagedSeason(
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
  ) {
    viewModelScope.launch {
      adminRepository
        .upsertManagedSeason(
          adminUserId = adminUserId,
          animeId = animeId,
          seasonNumber = seasonNumber,
          title = title,
          releaseYear = releaseYear,
          synopsis = synopsis,
          coverUrl = coverUrl,
          status = status,
          episodeCountHint = episodeCountHint,
          isEdit = isEdit,
        )
        .onSuccess { season ->
          _selectedSeasonNumber.value = season.seasonNumber
          _feedback.value = if (isEdit) "تم تحديث بيانات الموسم بنجاح" else "تمت إضافة الموسم بنجاح"
          refreshStats(adminUserId)
        }
        .onFailure { _feedback.value = it.localizedMessage ?: "تعذّر حفظ الموسم" }
    }
  }

  fun deleteManagedSeason(
    adminUserId: String,
    animeId: Long,
    seasonNumber: Int,
    deleteEpisodesAndSources: Boolean = true,
  ) {
    viewModelScope.launch {
      adminRepository
        .deleteManagedSeason(adminUserId, animeId, seasonNumber, deleteEpisodesAndSources)
        .onSuccess {
          if (_selectedSeasonNumber.value == seasonNumber) {
            _selectedSeasonNumber.value = 1
            _selectedEpisodeNumber.value = null
          }
          _feedback.value = "تم حذف الموسم بنجاح"
          refreshStats(adminUserId)
        }
        .onFailure { _feedback.value = it.localizedMessage }
    }
  }

  fun upsertEpisode(
    adminUserId: String,
    animeId: Long,
    seasonNumber: Int,
    episodeNumber: Int,
    title: String,
    thumbnailUrl: String?,
    airDate: String? = null,
    synopsis: String? = null,
    durationMinutes: Int = 24,
    isEdit: Boolean = true,
  ) {
    viewModelScope.launch {
      val entity =
        EpisodeEntity(
          id = "${animeId}_${seasonNumber}_$episodeNumber",
          animeId = animeId,
          seasonNumber = seasonNumber,
          episodeNumber = episodeNumber,
          title = title.trim().ifBlank { null },
          thumbnailUrl = thumbnailUrl?.takeIf { it.isNotBlank() },
          durationSeconds = durationMinutes.coerceIn(1, 300) * 60,
          airDate = airDate?.trim()?.takeIf { it.isNotBlank() },
          synopsis = synopsis?.trim()?.takeIf { it.isNotBlank() },
        )
      adminRepository
        .upsertEpisode(adminUserId, entity, isEdit = isEdit)
        .onSuccess {
          _feedback.value = if (isEdit) "تم تحديث الحلقة بنجاح" else "تمت إضافة الحلقة بنجاح"
          refreshStats(adminUserId)
        }
        .onFailure { _feedback.value = it.localizedMessage ?: "تعذّر حفظ الحلقة" }
    }
  }

  fun deleteEpisode(adminUserId: String, episodeId: String) {
    viewModelScope.launch {
      adminRepository
        .deleteEpisode(adminUserId, episodeId)
        .onSuccess {
          _feedback.value = "تم حذف الحلقة بنجاح"
          refreshStats(adminUserId)
        }
        .onFailure { _feedback.value = it.localizedMessage }
    }
  }

  fun bulkCreateEpisodes(
    adminUserId: String,
    animeId: Long,
    seasonNumber: Int,
    startEpisode: Int,
    endEpisode: Int,
    titlePattern: String,
    durationMinutes: Int,
    thumbnailUrl: String?,
    airDate: String?,
    conflictPolicy: BulkConflictPolicy,
  ) {
    viewModelScope.launch {
      adminRepository
        .bulkCreateEpisodes(
          adminUserId = adminUserId,
          animeId = animeId,
          seasonNumber = seasonNumber,
          startEpisode = startEpisode,
          endEpisode = endEpisode,
          titlePattern = titlePattern,
          durationMinutes = durationMinutes,
          thumbnailUrl = thumbnailUrl,
          airDate = airDate,
          conflictPolicy = conflictPolicy,
        )
        .onSuccess { res ->
          _bulkResult.value = res
          _feedback.value =
            "اكتملت الدفعة: +${res.createdCount} جديدة، ${res.updatedCount} محدّثة، ${res.skippedCount} متخطاة"
          refreshStats(adminUserId)
        }
        .onFailure { _feedback.value = it.localizedMessage ?: "فشلت عملية إنشاء الحلقات" }
    }
  }

  fun dismissBulkResult() {
    _bulkResult.value = null
  }

  fun updateUserRole(adminUserId: String, targetUserId: String, role: UserRole) {
    viewModelScope.launch {
      adminRepository
        .updateUserRole(adminUserId, targetUserId, role)
        .onSuccess {
          _feedback.value =
            if (role == UserRole.ADMIN) "تمت ترقية المستخدم إلى مشرف" else "تم تغيير الدور إلى مستخدم عادي"
        }
        .onFailure { _feedback.value = it.localizedMessage }
    }
  }

  fun suspendOrRestoreUser(adminUserId: String, targetUserId: String, status: AccountStatus) {
    viewModelScope.launch {
      adminRepository
        .updateUserAccountStatus(adminUserId, targetUserId, status)
        .onSuccess {
          _feedback.value =
            if (status == AccountStatus.SUSPENDED) "تم تعليق حساب المستخدم" else "تمت استعادة تفعيل الحساب"
        }
        .onFailure { _feedback.value = it.localizedMessage }
    }
  }

  fun triggerCatalogSync(adminUserId: String) {
    if (_isSyncing.value) return
    viewModelScope.launch {
      _isSyncing.value = true
      catalogRepository
        .triggerCatalogSync()
        .onSuccess { count ->
          _feedback.value = "تمت مزامنة $count عنصر في الكتالوج بنجاح"
          refreshStats(adminUserId)
        }
        .onFailure { _feedback.value = it.localizedMessage ?: "فشلت المزامنة" }
      _isSyncing.value = false
    }
  }

  fun resolveReport(
    adminUserId: String,
    reportId: String,
    status: ReportStatus,
    deleteCommentId: String? = null,
  ) {
    viewModelScope.launch {
      adminRepository
        .resolveReport(adminUserId, reportId, status, deleteCommentId)
        .onSuccess {
          _feedback.value =
            if (status == ReportStatus.RESOLVED) "تمت معالجة البلاغ وحذف التعليق" else "تم إغلاق البلاغ"
          refreshStats(adminUserId)
        }
        .onFailure { _feedback.value = it.localizedMessage }
    }
  }

  fun deleteComment(adminUserId: String, commentId: String) {
    viewModelScope.launch {
      adminRepository
        .deleteCommentAsAdmin(adminUserId, commentId)
        .onSuccess {
          _feedback.value = "تم حذف التعليق بنجاح"
          refreshStats(adminUserId)
        }
        .onFailure { _feedback.value = it.localizedMessage }
    }
  }

  fun updateSetting(adminUserId: String, key: String, value: String) {
    viewModelScope.launch {
      adminRepository
        .updateAppSetting(adminUserId, key, value)
        .onSuccess { _feedback.value = "تم حفظ الإعداد بنجاح" }
        .onFailure { _feedback.value = it.localizedMessage }
    }
  }

  fun setSylnEnabled(adminUserId: String, enabled: Boolean) {
    val provider = sylnVideoProvider ?: return
    viewModelScope.launch {
      adminRepository
        .runAuthorizedProviderAction(
          adminUserId = adminUserId,
          auditAction = "SYLN_CONFIG_UPDATE",
          targetId = SylnVideoProvider.PROVIDER_ID,
          detailsForResult = { "enabled=$enabled (contractVerified=${provider.capabilities.isEndpointContractVerified})" },
        ) {
          provider.setEnabled(enabled)
        }
        .onSuccess {
          _feedback.value =
            if (enabled) {
              "تم تفعيل التفضيل، لكن التشغيل يبقى محجوباً حتى توثيق نقاط Syln.dev رسمياً"
            } else {
              "تم تعطيل مزوّد Syln.dev بأمان"
            }
        }
        .onFailure { _feedback.value = it.localizedMessage ?: "يتطلب صلاحيات المشرف" }
    }
  }

  fun setSylnStrictAniListMatch(adminUserId: String, strict: Boolean) {
    val provider = sylnVideoProvider ?: return
    viewModelScope.launch {
      adminRepository
        .runAuthorizedProviderAction(
          adminUserId = adminUserId,
          auditAction = "SYLN_CONFIG_UPDATE",
          targetId = SylnVideoProvider.PROVIDER_ID,
          detailsForResult = { "strictAniListMatchOnly=$strict" },
        ) {
          provider.setStrictAniListMatch(strict)
        }
        .onSuccess {
          _feedback.value =
            if (strict) "تم تفعيل المطابقة الصارمة عبر معرّف AniList"
            else "تم تحديث تفضيل المطابقة (يُرفض الربط العشوائي بالعنوان دائماً)"
        }
        .onFailure { _feedback.value = it.localizedMessage ?: "يتطلب صلاحيات المشرف" }
    }
  }

  fun testSylnConnection(adminUserId: String) {
    val provider = sylnVideoProvider ?: return
    if (_isTestingSyln.value) return
    viewModelScope.launch {
      _isTestingSyln.value = true
      adminRepository
        .runAuthorizedProviderAction(
          adminUserId = adminUserId,
          auditAction = "SYLN_CONNECTION_TEST",
          targetId = SylnVideoProvider.PROVIDER_ID,
          detailsForResult = { res -> "status=${res.statusCodeLabel}, http=${res.httpStatus ?: "-"}" },
        ) {
          provider.runConnectionCheck()
        }
        .onSuccess { result -> _feedback.value = result.diagnosticMessageAr }
        .onFailure { _feedback.value = it.localizedMessage ?: "تعذّر إجراء الفحص: يتطلب صلاحيات المشرف" }
      _isTestingSyln.value = false
    }
  }

  fun setAnivexaEnabled(adminUserId: String, enabled: Boolean) {
    val provider = anivexaVideoProvider ?: return
    viewModelScope.launch {
      adminRepository
        .runAuthorizedProviderAction(
          adminUserId = adminUserId,
          auditAction = "ANIVEXA_CONFIG_UPDATE",
          targetId = AnivexaVideoProvider.PROVIDER_ID,
          detailsForResult = { "enabled=$enabled" },
        ) {
          provider.setEnabled(enabled)
        }
        .onSuccess {
          _feedback.value =
            if (enabled) "تم تفعيل مزوّد Anivexa الاختياري."
            else "تم إيقاف مزوّد Anivexa بأمان — لن يرسل أي طلبات."
        }
        .onFailure { _feedback.value = it.localizedMessage ?: "يتطلب صلاحيات المشرف" }
    }
  }

  fun saveAnivexaBaseUrl(adminUserId: String, rawUrl: String, allowLocalDev: Boolean) {
    val provider = anivexaVideoProvider ?: return
    val trimmed = rawUrl.trim().trimEnd('/')
    if (trimmed.isNotEmpty()) {
      val validation = AnivexaOriginValidator.validateOrigin(trimmed, allowLocalDev)
      if (!validation.isValid) {
        _feedback.value = validation.errorAr ?: "عنوان خادم Anivexa غير صالح."
        return
      }
    }
    viewModelScope.launch {
      adminRepository
        .runAuthorizedProviderAction(
          adminUserId = adminUserId,
          auditAction = "ANIVEXA_CONFIG_UPDATE",
          targetId = AnivexaVideoProvider.PROVIDER_ID,
          detailsForResult = { "baseUrlUpdated=${trimmed.isNotEmpty()}, allowLocalDev=$allowLocalDev" },
        ) {
          provider.setAllowLocalDevOrigin(allowLocalDev)
          provider.setBaseUrl(trimmed)
        }
        .onSuccess {
          _feedback.value =
            if (trimmed.isEmpty()) "تم مسح عنوان خادم Anivexa."
            else "تم حفظ عنوان خادم Anivexa بنجاح."
        }
        .onFailure { _feedback.value = it.localizedMessage ?: "يتطلب صلاحيات المشرف" }
    }
  }

  fun setAnivexaAllowLocalDevOrigin(adminUserId: String, allow: Boolean) {
    val provider = anivexaVideoProvider ?: return
    viewModelScope.launch {
      adminRepository
        .runAuthorizedProviderAction(
          adminUserId = adminUserId,
          auditAction = "ANIVEXA_CONFIG_UPDATE",
          targetId = AnivexaVideoProvider.PROVIDER_ID,
          detailsForResult = { "allowLocalDevOrigin=$allow" },
        ) {
          provider.setAllowLocalDevOrigin(allow)
        }
        .onSuccess {
          _feedback.value =
            if (allow) "تم تفعيل وضع التطوير المحلي (10.0.2.2 / LAN HTTP)."
            else "تم إغلاق وضع HTTP المحلي — يُقبل HTTPS العام فقط."
        }
        .onFailure { _feedback.value = it.localizedMessage ?: "يتطلب صلاحيات المشرف" }
    }
  }

  fun toggleAnivexaProvider(adminUserId: String, providerKey: String) {
    val provider = anivexaVideoProvider ?: return
    val currentSelected = anivexaSnapshot.value.prefs.selectedProviders
    val next =
      if (providerKey in currentSelected) currentSelected - providerKey
      else currentSelected + providerKey
    viewModelScope.launch {
      adminRepository
        .runAuthorizedProviderAction(
          adminUserId = adminUserId,
          auditAction = "ANIVEXA_CONFIG_UPDATE",
          targetId = AnivexaVideoProvider.PROVIDER_ID,
          detailsForResult = { "selectedProviders=${next.size}" },
        ) {
          provider.setSelectedProviders(next)
        }
        .onFailure { _feedback.value = it.localizedMessage ?: "يتطلب صلاحيات المشرف" }
    }
  }

  fun setAnivexaStrictAniListMapping(adminUserId: String, strict: Boolean) {
    val provider = anivexaVideoProvider ?: return
    viewModelScope.launch {
      adminRepository
        .runAuthorizedProviderAction(
          adminUserId = adminUserId,
          auditAction = "ANIVEXA_CONFIG_UPDATE",
          targetId = AnivexaVideoProvider.PROVIDER_ID,
          detailsForResult = { "strictAniListMapping=$strict" },
        ) {
          provider.setStrictAniListMapping(strict)
        }
        .onSuccess {
          _feedback.value =
            if (strict) "تم تفعيل المطابقة الصارمة لمعرّف AniList."
            else "تم تخفيف مطابقة معرّف AniList مع استمرار التحذير عند التعارض."
        }
        .onFailure { _feedback.value = it.localizedMessage ?: "يتطلب صلاحيات المشرف" }
    }
  }

  fun setAnivexaAdminTestAnimeId(animeId: Long) {
    if (animeId > 0L) {
      _anivexaAdminTestAnimeId.value = animeId
    }
  }

  fun resetAnivexaBaseUrl(adminUserId: String) {
    val provider = anivexaVideoProvider ?: return
    viewModelScope.launch {
      adminRepository
        .runAuthorizedProviderAction(
          adminUserId = adminUserId,
          auditAction = "ANIVEXA_CONFIG_UPDATE",
          targetId = AnivexaVideoProvider.PROVIDER_ID,
          detailsForResult = { "resetBaseUrlToDefault=$DEFAULT_ANIVEXA_BASE_URL" },
        ) {
          provider.resetBaseUrlToDefault()
        }
        .onSuccess {
          _feedback.value = "تمت استعادة العنوان الافتراضي لـ Anivexa ($DEFAULT_ANIVEXA_BASE_URL)."
        }
        .onFailure { _feedback.value = it.localizedMessage ?: "يتطلب صلاحيات المشرف" }
    }
  }

  fun setAnivexaTimeoutSeconds(adminUserId: String, seconds: Long) {
    val provider = anivexaVideoProvider ?: return
    viewModelScope.launch {
      adminRepository
        .runAuthorizedProviderAction(
          adminUserId = adminUserId,
          auditAction = "ANIVEXA_CONFIG_UPDATE",
          targetId = AnivexaVideoProvider.PROVIDER_ID,
          detailsForResult = { "timeoutSeconds=$seconds" },
        ) {
          provider.setTimeoutSeconds(seconds)
        }
        .onSuccess {
          _feedback.value = "تم ضبط مهلة اتصال Anivexa على ${seconds} ثانية."
        }
        .onFailure { _feedback.value = it.localizedMessage ?: "يتطلب صلاحيات المشرف" }
    }
  }

  fun testAnivexaConnection(adminUserId: String) {
    val provider = anivexaVideoProvider ?: return
    if (_isTestingAnivexa.value) return
    val testId = _anivexaAdminTestAnimeId.value
    viewModelScope.launch {
      _isTestingAnivexa.value = true
      adminRepository
        .runAuthorizedProviderAction(
          adminUserId = adminUserId,
          auditAction = "ANIVEXA_CONNECTION_TEST",
          targetId = AnivexaVideoProvider.PROVIDER_ID,
          detailsForResult = { rec -> "state=${rec.state.name}, http=${rec.httpStatus ?: "-"}" },
        ) {
          provider.runOriginHealthCheck(testAnilistId = testId)
        }
        .onSuccess { rec -> _feedback.value = rec.safeError ?: rec.state.labelAr }
        .onFailure { _feedback.value = it.localizedMessage ?: "تعذّر إجراء الفحص: يتطلب صلاحيات المشرف" }
      _isTestingAnivexa.value = false
    }
  }

  fun testAnivexaEpisodes(
    adminUserId: String,
    animeId: Long,
    providerKey: String? = null,
  ) {
    val provider = anivexaVideoProvider ?: return
    if (_isTestingAnivexa.value) return
    _anivexaAdminTestAnimeId.value = animeId
    viewModelScope.launch {
      _isTestingAnivexa.value = true
      val cleanKey = providerKey?.trim()?.lowercase()?.takeIf { it.isNotBlank() }
      if (cleanKey != null) {
        _anivexaAdminProviderResults.update { map ->
          map.toMutableMap().apply {
            this[cleanKey] =
              AnivexaProviderResult(providerKey = cleanKey, state = AnivexaProviderState.LOADING)
          }
        }
        adminRepository
          .runAuthorizedProviderAction(
            adminUserId = adminUserId,
            auditAction = "ANIVEXA_EPISODES_TEST",
            targetId = "${cleanKey}_$animeId",
            detailsForResult = { r -> "state=${r.state.name}, eps=${r.episodes.size}" },
          ) {
            provider.testProviderEpisodesHealth(animeId = animeId, providerKey = cleanKey)
          }
          .onSuccess { res ->
            _anivexaAdminProviderResults.update { map ->
              map.toMutableMap().apply { this[cleanKey] = res }
            }
            _feedback.value =
              if (res.state == AnivexaProviderState.SUCCESS) {
                "فحص الحلقات ($cleanKey): ${res.episodes.size} حلقة متاحة"
              } else {
                res.errorMessageAr ?: res.state.labelAr
              }
          }
          .onFailure { _feedback.value = it.localizedMessage ?: "تعذّر فحص الحلقات" }
      } else {
        adminRepository
          .runAuthorizedProviderAction(
            adminUserId = adminUserId,
            auditAction = "ANIVEXA_EPISODES_BATCH_TEST",
            targetId = animeId.toString(),
            detailsForResult = { agg ->
              val working = agg?.workingProviderKeys?.size ?: 0
              "working=$working, eps=${agg?.episodes?.size ?: 0}"
            },
          ) {
            provider.fetchAggregateCatalogForAnime(
              anilistId = animeId,
              forceRefresh = true,
              onProgress = { partial ->
                _anivexaAdminProviderResults.value = partial.providerResults
              },
            )
          }
          .onSuccess { agg ->
            if (agg != null) {
              _anivexaAdminProviderResults.value = agg.providerResults
              _feedback.value =
                "اكتمل فحص الحلقات: ${agg.workingProviderKeys.size} مزوّد عامل، ${agg.episodes.mapNotNull { it.episodeNumber }.distinct().size} حلقة فريدة."
            } else {
              _feedback.value = "وحدة Anivexa معطّلة أو عنوان الخادم فارغ."
            }
          }
          .onFailure { _feedback.value = it.localizedMessage ?: "تعذّر فحص الحلقات" }
      }
      _isTestingAnivexa.value = false
    }
  }

  fun testAnivexaWatch(
    adminUserId: String,
    animeId: Long,
    episodeNumber: Int,
    providerKey: String,
    track: String = "sub",
  ) {
    val provider = anivexaVideoProvider ?: return
    if (_isTestingAnivexa.value) return
    _anivexaAdminTestAnimeId.value = animeId
    viewModelScope.launch {
      _isTestingAnivexa.value = true
      adminRepository
        .runAuthorizedProviderAction(
          adminUserId = adminUserId,
          auditAction = "ANIVEXA_WATCH_TEST",
          targetId = "${providerKey}_${animeId}_e$episodeNumber",
          detailsForResult = { rec -> "ep=$episodeNumber, track=$track, state=${rec.state.name}, http=${rec.httpStatus ?: "-"}" },
        ) {
          provider.testProviderSourceHealth(
            animeId = animeId,
            episodeNumber = episodeNumber,
            providerKey = providerKey,
            track = track,
          )
        }
        .onSuccess { rec ->
          val msg = "فحص المشاهدة ($providerKey • ep $episodeNumber • $track): ${rec.state.labelAr} — ${rec.safeError.orEmpty()}"
          _anivexaLastWatchTestMessage.value = msg
          _feedback.value = msg
        }
        .onFailure { _feedback.value = it.localizedMessage ?: "تعذّر فحص المشاهدة" }
      _isTestingAnivexa.value = false
    }
  }

  fun testAnivexaProviderSource(
    adminUserId: String,
    animeId: Long,
    episodeNumber: Int,
    providerKey: String,
  ) {
    testAnivexaWatch(adminUserId, animeId, episodeNumber, providerKey, track = "sub")
  }

  fun buildAnivexaDiagnosticSummary(): String {
    val prefs = anivexaVideoProvider?.latestPrefsOrDefault() ?: anivexaSnapshot.value.prefs
    val providerLines =
      _anivexaAdminProviderResults.value.values.joinToString("\n") { res ->
        val extra = res.errorMessageAr ?: "${res.episodes.size} eps"
        "- ${res.providerKey}: ${res.state.labelAr} (${res.durationMs}ms, http=${res.httpStatus ?: "-"}) [$extra]"
      }.ifBlank { "- لم يُجرَ فحص للمزوّدين بعد" }
    return buildString {
      appendLine("ANIMORA — ملخص تشخيص Anivexa")
      appendLine("Enabled: ${prefs.enabled}")
      appendLine("BaseUrl: ${prefs.baseUrl}")
      appendLine("TimeoutSec: ${prefs.timeoutSeconds}")
      appendLine("LastOriginCheck: ${prefs.lastCheckState} (${prefs.lastCheckDurationMs}ms) - ${prefs.lastCheckMessage}")
      _anivexaLastWatchTestMessage.value?.let { appendLine("LastWatchCheck: $it") }
      appendLine("TestAniListId: ${_anivexaAdminTestAnimeId.value}")
      appendLine("Providers:")
      append(providerLines)
    }
  }

  fun clearAnivexaHealthRecords() {
    anivexaVideoProvider?.clearHealthRecords()
  }

  fun setAnimeDocEnabled(adminUserId: String, enabled: Boolean) {
    val provider = animeDocVideoProvider ?: return
    viewModelScope.launch {
      adminRepository
        .runAuthorizedProviderAction(
          adminUserId = adminUserId,
          auditAction = "ANIMEDOC_CONFIG_UPDATE",
          targetId = AnimeDocVideoProvider.PROVIDER_ID,
          detailsForResult = { "enabled=$enabled" },
        ) {
          provider.setEnabled(enabled)
        }
        .onSuccess {
          _feedback.value =
            if (enabled) "تم تفعيل مزوّد AnimeDoc (مع التزام الحصة 20/يوم)."
            else "تم إيقاف مزوّد AnimeDoc — صفر طلبات شبكة."
        }
        .onFailure { _feedback.value = it.localizedMessage ?: "يتطلب صلاحيات المشرف" }
    }
  }

  fun saveAnimeDocBackendUrl(adminUserId: String, url: String, allowLocalDev: Boolean) {
    val provider = animeDocVideoProvider ?: return
    val check = AnivexaOriginValidator.validateOrigin(url, allowLocalDev)
    if (!check.isValid) {
      _feedback.value = check.errorAr ?: "رابط الخادم الوسيط غير صالح"
      return
    }
    viewModelScope.launch {
      adminRepository
        .runAuthorizedProviderAction(
          adminUserId = adminUserId,
          auditAction = "ANIMEDOC_CONFIG_UPDATE",
          targetId = AnimeDocVideoProvider.PROVIDER_ID,
          detailsForResult = { "backendUrl=${check.normalizedOrigin}, allowLocalDev=$allowLocalDev" },
        ) {
          provider.setAllowLocalDevOrigin(allowLocalDev)
          provider.setBackendUrl(check.normalizedOrigin)
        }
        .onSuccess {
          _feedback.value = check.warningAr ?: "تم حفظ رابط الخادم الوسيط لـ AnimeDoc."
        }
        .onFailure { _feedback.value = it.localizedMessage ?: "يتطلب صلاحيات المشرف" }
    }
  }

  fun setAnimeDocAllowLocalDevOrigin(adminUserId: String, allow: Boolean) {
    val provider = animeDocVideoProvider ?: return
    viewModelScope.launch {
      adminRepository
        .runAuthorizedProviderAction(
          adminUserId = adminUserId,
          auditAction = "ANIMEDOC_CONFIG_UPDATE",
          targetId = AnimeDocVideoProvider.PROVIDER_ID,
          detailsForResult = { "allowLocalDev=$allow" },
        ) {
          provider.setAllowLocalDevOrigin(allow)
        }
        .onFailure { _feedback.value = it.localizedMessage ?: "يتطلب صلاحيات المشرف" }
    }
  }

  fun setAnimeDocMediaCacheTtl(adminUserId: String, minutes: Long) {
    val provider = animeDocVideoProvider ?: return
    viewModelScope.launch {
      adminRepository
        .runAuthorizedProviderAction(
          adminUserId = adminUserId,
          auditAction = "ANIMEDOC_CONFIG_UPDATE",
          targetId = AnimeDocVideoProvider.PROVIDER_ID,
          detailsForResult = { "mediaTtlMinutes=$minutes" },
        ) {
          provider.setMediaCacheTtlMinutes(minutes)
        }
        .onSuccess { _feedback.value = "تم ضبط مدة حفظ روابط media-sources على $minutes دقيقة." }
        .onFailure { _feedback.value = it.localizedMessage ?: "يتطلب صلاحيات المشرف" }
    }
  }

  fun testAnimeDocBackendStatus(adminUserId: String) {
    val provider = animeDocVideoProvider ?: return
    if (_isTestingAnimeDoc.value) return
    viewModelScope.launch {
      _isTestingAnimeDoc.value = true
      adminRepository
        .runAuthorizedProviderAction(
          adminUserId = adminUserId,
          auditAction = "ANIMEDOC_STATUS_CHECK",
          targetId = AnimeDocVideoProvider.PROVIDER_ID,
          detailsForResult = { res ->
            when (res) {
              is AnimeDocCallResult.Success -> "status=OK, http=${res.httpStatus}, latency=${res.latencyMs}ms"
              is AnimeDocCallResult.Failure -> "status=${res.status.name}, http=${res.httpStatus ?: "-"}"
            }
          },
        ) {
          provider.runBackendStatusCheck()
        }
        .onSuccess { res ->
          val msg =
            when (res) {
              is AnimeDocCallResult.Success ->
                "فحص الوسيط: متصل ومفتاح الخادم مهيأ (${res.latencyMs}ms, 0 حصة مستهلكة)"
              is AnimeDocCallResult.Failure -> res.safeMessage
            }
          _animeDocLastTestMessage.value = msg
          _feedback.value = msg
        }
        .onFailure { _feedback.value = it.localizedMessage ?: "يتطلب صلاحيات المشرف" }
      _isTestingAnimeDoc.value = false
    }
  }

  fun testAnimeDocSearch(adminUserId: String, keyword: String) {
    val provider = animeDocVideoProvider ?: return
    if (_isTestingAnimeDoc.value || keyword.isBlank()) return
    viewModelScope.launch {
      _isTestingAnimeDoc.value = true
      adminRepository
        .runAuthorizedProviderAction(
          adminUserId = adminUserId,
          auditAction = "ANIMEDOC_SEARCH_TEST",
          targetId = keyword.take(40),
          detailsForResult = { res ->
            when (res) {
              is AnimeDocCallResult.Success -> "count=${res.data.subjects.size}, http=${res.httpStatus}"
              is AnimeDocCallResult.Failure -> "err=${res.status.name}, http=${res.httpStatus ?: "-"}"
            }
          },
        ) {
          provider.adminTestSearch(keyword)
        }
        .onSuccess { res ->
          when (res) {
            is AnimeDocCallResult.Success -> {
              _animeDocLastSearchResult.value = res.data
              val first = res.data.subjects.firstOrNull()
              val msg =
                if (first != null) {
                  "بحث AnimeDoc: ${res.data.subjects.size} نتيجة • أول مطابقة: ${first.title} (id=${first.subjectId}, path=${first.detailPath})"
                } else {
                  "بحث AnimeDoc: 0 نتائج لكلمة «$keyword»"
                }
              _animeDocLastTestMessage.value = msg
              _feedback.value = msg
            }
            is AnimeDocCallResult.Failure -> {
              _animeDocLastTestMessage.value = res.safeMessage
              _feedback.value = res.safeMessage
            }
          }
        }
        .onFailure { _feedback.value = it.localizedMessage ?: "يتطلب صلاحيات المشرف" }
      _isTestingAnimeDoc.value = false
    }
  }

  fun testAnimeDocDetail(adminUserId: String, detailPath: String) {
    val provider = animeDocVideoProvider ?: return
    if (_isTestingAnimeDoc.value || detailPath.isBlank()) return
    viewModelScope.launch {
      _isTestingAnimeDoc.value = true
      adminRepository
        .runAuthorizedProviderAction(
          adminUserId = adminUserId,
          auditAction = "ANIMEDOC_DETAIL_TEST",
          targetId = detailPath.take(40),
          detailsForResult = { res ->
            when (res) {
              is AnimeDocCallResult.Success -> "eps=${res.data.episodes.size}, http=${res.httpStatus}"
              is AnimeDocCallResult.Failure -> "err=${res.status.name}, http=${res.httpStatus ?: "-"}"
            }
          },
        ) {
          provider.adminTestDetail(detailPath)
        }
        .onSuccess { res ->
          when (res) {
            is AnimeDocCallResult.Success -> {
              _animeDocLastDetailResult.value = res.data
              val msg =
                "تفاصيل AnimeDoc: ${res.data.title} • ${res.data.seasons.size} مواسم • ${res.data.episodes.size} حلقة"
              _animeDocLastTestMessage.value = msg
              _feedback.value = msg
            }
            is AnimeDocCallResult.Failure -> {
              _animeDocLastTestMessage.value = res.safeMessage
              _feedback.value = res.safeMessage
            }
          }
        }
        .onFailure { _feedback.value = it.localizedMessage ?: "يتطلب صلاحيات المشرف" }
      _isTestingAnimeDoc.value = false
    }
  }

  fun testAnimeDocMediaSources(
    adminUserId: String,
    detailPath: String,
    subjectId: String,
    season: Int,
    episode: Int,
  ) {
    val provider = animeDocVideoProvider ?: return
    if (_isTestingAnimeDoc.value || detailPath.isBlank() || subjectId.isBlank()) return
    viewModelScope.launch {
      _isTestingAnimeDoc.value = true
      adminRepository
        .runAuthorizedProviderAction(
          adminUserId = adminUserId,
          auditAction = "ANIMEDOC_MEDIA_SOURCES_TEST",
          targetId = "${subjectId}_s${season}_e$episode",
          detailsForResult = { res ->
            when (res) {
              is AnimeDocCallResult.Success ->
                "candidates=${res.data.candidates.size}, direct=${res.data.playableDirectCandidates.size}, vip=${res.data.isVipLocked}"
              is AnimeDocCallResult.Failure -> "err=${res.status.name}, http=${res.httpStatus ?: "-"}"
            }
          },
        ) {
          provider.adminTestMediaSources(
            detailPath = detailPath,
            subjectId = subjectId,
            season = season.coerceAtLeast(1),
            episode = episode.coerceAtLeast(1),
          )
        }
        .onSuccess { res ->
          when (res) {
            is AnimeDocCallResult.Success -> {
              _animeDocLastMediaResult.value = res.data
              val reachable = res.data.candidates.count { it.isReachable == true }
              val msg =
                "مصادر AnimeDoc (S$season E$episode): ${res.data.candidates.size} مصدر • ${res.data.playableDirectCandidates.size} مباشر • $reachable قابل للوصول • ترجمة=${res.data.subtitles.size}"
              _animeDocLastTestMessage.value = msg
              _feedback.value = msg
            }
            is AnimeDocCallResult.Failure -> {
              _animeDocLastTestMessage.value = res.safeMessage
              _feedback.value = res.safeMessage
            }
          }
        }
        .onFailure { _feedback.value = it.localizedMessage ?: "يتطلب صلاحيات المشرف" }
      _isTestingAnimeDoc.value = false
    }
  }

  fun clearAnimeDocCaches(adminUserId: String) {
    val provider = animeDocVideoProvider ?: return
    viewModelScope.launch {
      adminRepository
        .runAuthorizedProviderAction(
          adminUserId = adminUserId,
          auditAction = "ANIMEDOC_CLEAR_CACHE",
          targetId = AnimeDocVideoProvider.PROVIDER_ID,
          detailsForResult = { "cleared" },
        ) {
          provider.client.clearCaches()
        }
        .onSuccess { _feedback.value = "تم تفريغ ذاكرة AnimeDoc المؤقتة." }
    }
  }

  fun removeAnimeDocMapping(adminUserId: String, anilistId: Long) {
    val provider = animeDocVideoProvider ?: return
    viewModelScope.launch {
      adminRepository
        .runAuthorizedProviderAction(
          adminUserId = adminUserId,
          auditAction = "ANIMEDOC_REMOVE_MAPPING",
          targetId = anilistId.toString(),
          detailsForResult = { "removed" },
        ) {
          provider.mappingStore.removeMapping(anilistId)
        }
        .onSuccess { _feedback.value = "تم حذف ربط AniList #$anilistId." }
    }
  }

  fun buildAnimeDocDiagnosticSummary(): String {
    val snap = animeDocSnapshot.value
    val d = snap.diagnostics
    return buildString {
      appendLine("ANIMORA — AnimeDoc Diagnostics (Key-Free, Redacted)")
      appendLine("Enabled: ${snap.prefs.enabled}")
      appendLine("BackendProxyHost: ${com.example.core.provider.animedoc.AnimeDocClient.hostPreviewOf(snap.effectiveBackendUrl)}")
      appendLine("BackendReachable: ${d.backendReachable} | KeyConfiguredOnServer: ${d.backendKeyConfigured}")
      appendLine("QuotaUsedToday: ${d.requestsUsedToday}/${ANIMEDOC_DAILY_FREE_QUOTA} (Exhausted=${d.quotaExhausted})")
      appendLine("HighestSuccessLevel: ${d.highestSuccessLevel.name}")
      appendLine("Context: animeId=${d.lastAnimeId ?: "-"} | subjectId=${d.lastSubjectId ?: "-"} | detailPath=${d.lastDetailPathRedacted ?: "-"} | S${d.lastSeason ?: "-"}E${d.lastEpisode ?: "-"}")
      appendLine("Status -> API:${d.apiResponseStatus} | Search:${d.searchStatus} | Detail:${d.detailStatus} | MediaSources:${d.mediaSourcesStatus}")
      appendLine("LastHTTP: ${d.lastHttpStatus ?: "-"} | LatencyMs: ${d.lastLatencyMs}")
      appendLine("Candidates -> Total:${d.returnedSourcesCount} | NonEmpty:${d.nonEmptyCandidateUrlsCount} | DirectPlayable:${d.directPlayableCount} | Excluded:${d.excludedCandidatesCount} | Reachable:${d.reachableUrlsCount}")
      if (d.exclusionCounts.isNotEmpty()) {
        appendLine("Exclusions: ${d.exclusionCounts.entries.joinToString(", ") { "${it.key.name}=${it.value}" }}")
      }
      d.reachabilityNote?.let { appendLine("ReachabilityNote: $it") }
      if (d.candidateDetails.isNotEmpty()) {
        appendLine("CandidateDetails:")
        d.candidateDetails.forEachIndexed { idx, c ->
          appendLine("  #${idx + 1} type=${c.detectedType} q=${c.qualityLabel} host=${c.hostPreview} direct=${c.isPlayableDirect} reachable=${c.isReachable} http=${c.reachabilityHttpStatus ?: "-"} excl=${c.exclusionReason?.name ?: "-"} note=${c.reachabilityNote ?: "-"}")
        }
      }
      appendLine("SubtitlesReturned: ${d.subtitlesReturned}")
      appendLine("PlayerState: ${d.playerState} | ActiveSource: ${d.activePlaybackSource ?: "-"}")
      appendLine("BufferingStartedAtMs: ${d.bufferingStartedAtMs ?: "-"} | PlayerReadyAtMs: ${d.playerReadyAtMs ?: "-"}")
      if (d.exoPlayerErrorCode != null || d.exoPlayerErrorMessage != null) {
        appendLine("ExoPlayerError: ${d.exoPlayerErrorCode ?: "-"} | ${d.exoPlayerErrorMessage ?: "-"}")
      }
      appendLine("DevicePlaybackTested: ${d.devicePlaybackTested} | DevicePlaybackSucceeded: ${d.devicePlaybackSucceeded}")
      d.lastError?.let { appendLine("LastError: ${com.example.core.provider.animedoc.AnimeDocClient.sanitizeDiagnosticText(it) ?: it}") }
      _animeDocLastTestMessage.value?.let { appendLine("LastAdminAction: ${com.example.core.provider.animedoc.AnimeDocClient.sanitizeDiagnosticText(it) ?: it}") }
    }
  }

  fun testSingleSource(
    adminUserId: String,
    sourceId: String,
    bypassCooldown: Boolean = false,
  ) {
    val repo = sourceHealthRepository ?: return
    if (sourceId in _testingSourceIds.value) return
    viewModelScope.launch {
      _testingSourceIds.update { it + sourceId }
      repo
        .testSource(adminUserId, sourceId, bypassCooldown = bypassCooldown)
        .onSuccess { status ->
          _feedback.value = status.safeErrorDetails ?: "اكتمل فحص المصدر"
          refreshStats(adminUserId)
        }
        .onFailure { err ->
          _feedback.value = err.localizedMessage ?: "تعذّر فحص المصدر"
        }
      _testingSourceIds.update { it - sourceId }
    }
  }

  fun testBatchHealthSources(adminUserId: String, sourceIds: List<String>) {
    val repo = sourceHealthRepository ?: return
    if (_isBatchTestingHealth.value) return
    if (sourceIds.isEmpty()) {
      _feedback.value = "لا توجد مصادر مطابقة للفحص الجماعي"
      return
    }
    viewModelScope.launch {
      _isBatchTestingHealth.value = true
      repo
        .testBatchSources(adminUserId, sourceIds)
        .onSuccess { summary ->
          _feedback.value =
            "تم فحص ${summary.testedCount} مصدر: ${summary.verifiedCount} سليم، ${summary.embedReachableCount} تضمين متاح، ${summary.failingCount} عطل، ${summary.skippedCooldownCount} في فترة التهدئة"
          refreshStats(adminUserId)
        }
        .onFailure { err ->
          _feedback.value = err.localizedMessage ?: "فشل الفحص الجماعي للمصادر"
        }
      _isBatchTestingHealth.value = false
    }
  }

  fun reviewEpisodeIssueReport(
    adminUserId: String,
    reportId: String,
    newStatus: EpisodeIssueReportStatus,
    updateSourceStatus: SourceStatus? = null,
  ) {
    val repo = sourceHealthRepository ?: return
    viewModelScope.launch {
      repo
        .reviewEpisodeReport(adminUserId, reportId, newStatus, updateSourceStatus)
        .onSuccess {
          _feedback.value = "تم تحديث حالة البلاغ بنجاح"
          refreshStats(adminUserId)
        }
        .onFailure { err ->
          _feedback.value = err.localizedMessage ?: "تعذّر تحديث البلاغ"
        }
    }
  }

  fun updateHealthCheckTimeout(adminUserId: String, seconds: Int) {
    val repo = sourceHealthRepository ?: return
    viewModelScope.launch {
      repo
        .updateTimeoutSeconds(adminUserId, seconds)
        .onSuccess { clamped ->
          _feedback.value = "تم ضبط مهلة فحص المصادر على ${clamped} ثوانٍ"
        }
        .onFailure { err ->
          _feedback.value = err.localizedMessage ?: "تعذّر تحديث المهلة"
        }
    }
  }

  fun exportHealthReport(adminUserId: String, asCsv: Boolean) {
    val repo = sourceHealthRepository ?: return
    viewModelScope.launch {
      val result =
        if (asCsv) repo.buildHealthExportCsv(adminUserId)
        else repo.buildHealthExportJson(adminUserId)
      result
        .onSuccess { payload ->
          val title =
            if (asCsv) "تقرير صحة مصادر ANIMORA (CSV)"
            else "تقرير صحة مصادر ANIMORA (JSON)"
          _healthExportSharePayload.value = title to payload
        }
        .onFailure { err ->
          _feedback.value = err.localizedMessage ?: "تعذّر تصدير التقرير"
        }
    }
  }

  fun consumeHealthExportSharePayload() {
    _healthExportSharePayload.value = null
  }

  fun clearFeedback() {
    _feedback.value = null
  }

  fun saveManagedAddonConfig(
    adminUserId: String,
    slotId: String,
    manifestUrl: String,
    enabled: Boolean,
    nativeAlias: String,
  ) {
    val provider = managedAddonVideoProvider ?: return
    viewModelScope.launch {
      adminRepository
        .runAuthorizedProviderAction(
          adminUserId = adminUserId,
          auditAction = "UPDATE_ADDON_CONFIG",
          targetId = slotId,
          detailsForResult = { "enabled=$enabled alias=$nativeAlias" },
        ) {
          provider.updateAddonConfig(slotId, manifestUrl, enabled, nativeAlias)
        }
        .onSuccess {
          _feedback.value = "تم حفظ إعدادات الإضافة بنجاح"
        }
        .onFailure { err ->
          _feedback.value = err.localizedMessage ?: "تعذّر حفظ إعدادات الإضافة"
        }
    }
  }

  fun resetManagedAddonDefault(adminUserId: String, slotId: String) {
    val provider = managedAddonVideoProvider ?: return
    viewModelScope.launch {
      adminRepository
        .runAuthorizedProviderAction(
          adminUserId = adminUserId,
          auditAction = "RESET_ADDON_DEFAULT",
          targetId = slotId,
          detailsForResult = { "reset" },
        ) {
          provider.resetAddonToDefault(slotId)
        }
        .onSuccess {
          _feedback.value = "تمت استعادة الرابط والاسم الافتراضي للإضافة"
        }
        .onFailure { err ->
          _feedback.value = err.localizedMessage ?: "تعذّر استعادة الإعدادات الافتراضية"
        }
    }
  }

  fun testSingleManagedAddon(adminUserId: String, slotId: String) {
    val provider = managedAddonVideoProvider ?: return
    if (slotId in _testingAddonSlotIds.value) return
    viewModelScope.launch {
      _testingAddonSlotIds.update { it + slotId }
      adminRepository
        .runAuthorizedProviderAction(
          adminUserId = adminUserId,
          auditAction = "TEST_ADDON_CONNECTION",
          targetId = slotId,
          detailsForResult = { st -> st?.config?.lastCheckMessage ?: "tested" },
        ) {
          provider.testSingleAddon(slotId)
        }
        .onSuccess { st ->
          _feedback.value = st?.config?.lastCheckMessage ?: "اكتمل فحص الإضافة"
        }
        .onFailure { err ->
          _feedback.value = err.localizedMessage ?: "تعذّر فحص الإضافة"
        }
      _testingAddonSlotIds.update { it - slotId }
    }
  }

  fun testAllManagedAddons(adminUserId: String) {
    val provider = managedAddonVideoProvider ?: return
    if (_isTestingAllAddons.value) return
    viewModelScope.launch {
      _isTestingAllAddons.value = true
      adminRepository
        .runAuthorizedProviderAction(
          adminUserId = adminUserId,
          auditAction = "TEST_ALL_ADDONS",
          targetId = "all_addons",
          detailsForResult = { list -> "checked=${list.size}" },
        ) {
          provider.testAllAddons()
        }
        .onSuccess { list ->
          val online = list.count { it.healthStatus == com.example.core.provider.addons.AddonHealthStatus.ONLINE }
          _feedback.value = "تم فحص ${list.size} إضافات ($online متصل)"
        }
        .onFailure { err ->
          _feedback.value = err.localizedMessage ?: "تعذّر فحص الإضافات"
        }
      _isTestingAllAddons.value = false
    }
  }

  fun runAddonLiveLookupTest(adminUserId: String, sampleTitle: String) {
    val provider = managedAddonVideoProvider ?: return
    if (_isRunningAddonLiveTest.value) return
    viewModelScope.launch {
      _isRunningAddonLiveTest.value = true
      adminRepository
        .runAuthorizedProviderAction(
          adminUserId = adminUserId,
          auditAction = "LIVE_TEST_ADDONS",
          targetId = sampleTitle.trim().take(40),
          detailsForResult = { r -> r.summaryMessageAr },
        ) {
          provider.runLiveLookupDiagnostic(sampleTitle.trim().ifBlank { "Attack on Titan" })
        }
        .onSuccess { report ->
          _lastAddonLiveTestReport.value = report
          _feedback.value = report.summaryMessageAr
        }
        .onFailure { err ->
          _feedback.value = err.localizedMessage ?: "فشل الاختبار الحي للإضافات"
        }
      _isRunningAddonLiveTest.value = false
    }
  }

  fun setAdsEnabled(adminUserId: String, enabled: Boolean) {
    val manager = adMonetizationManager ?: return
    viewModelScope.launch {
      adminRepository
        .runAuthorizedProviderAction(
          adminUserId = adminUserId,
          auditAction = "UPDATE_ADS_CONFIG",
          targetId = "admob_ads",
          detailsForResult = { "enabled=$enabled" },
        ) {
          manager.setAdsEnabled(enabled)
        }
        .onSuccess {
          _feedback.value =
            if (enabled) "تم تفعيل نظام الإعلانات (كل 3 حلقات إعلان إلزامي)."
            else "تم إيقاف الإعلانات مؤقتاً من لوحة الإدارة."
        }
        .onFailure { err -> _feedback.value = err.localizedMessage ?: "يتطلب صلاحيات المشرف" }
    }
  }

  fun saveAdMobInterstitialUnitId(adminUserId: String, rawUnitId: String) {
    val manager = adMonetizationManager ?: return
    val clean = rawUnitId.trim()
    if (clean.isEmpty() || !clean.startsWith("ca-app-pub-")) {
      _feedback.value = "أدخل معرّف وحدة AdMob Interstitial صحيح يبدأ بـ ca-app-pub-"
      return
    }
    viewModelScope.launch {
      adminRepository
        .runAuthorizedProviderAction(
          adminUserId = adminUserId,
          auditAction = "UPDATE_ADMOB_UNIT_ID",
          targetId = "admob_interstitial",
          detailsForResult = { "updated" },
        ) {
          manager.setInterstitialUnitId(clean)
          manager.preloadInterstitial(clean)
        }
        .onSuccess {
          _feedback.value = "تم حفظ معرّف الإعلانات وتحديث التهيئة بنجاح."
        }
        .onFailure { err -> _feedback.value = err.localizedMessage ?: "يتطلب صلاحيات المشرف" }
    }
  }

  fun resetAdMobInterstitialUnitId(adminUserId: String) {
    val manager = adMonetizationManager ?: return
    viewModelScope.launch {
      adminRepository
        .runAuthorizedProviderAction(
          adminUserId = adminUserId,
          auditAction = "RESET_ADMOB_UNIT_ID",
          targetId = "admob_interstitial",
          detailsForResult = { "resetToTestId" },
        ) {
          manager.resetInterstitialUnitIdToDefault()
        }
        .onSuccess {
          _feedback.value = "تمت استعادة معرّف الاختبار الرسمي من Google AdMob."
        }
        .onFailure { err -> _feedback.value = err.localizedMessage ?: "يتطلب صلاحيات المشرف" }
    }
  }
}

