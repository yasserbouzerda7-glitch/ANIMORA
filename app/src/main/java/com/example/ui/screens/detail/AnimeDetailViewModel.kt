package com.example.ui.screens.detail

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.core.provider.animedoc.ANIMEDOC_DAILY_FREE_QUOTA
import com.example.core.provider.animedoc.AnimeDocCallResult
import com.example.core.provider.animedoc.AnimeDocDetailData
import com.example.core.provider.animedoc.AnimeDocEpisodeItem
import com.example.core.provider.animedoc.AnimeDocMapping
import com.example.core.provider.animedoc.AnimeDocVideoProvider
import com.example.core.provider.anivexa.ANIVEXA_PROVIDERS
import com.example.core.provider.anivexa.AnivexaErrorCategory
import com.example.core.provider.anivexa.AnivexaIdMapping
import com.example.core.provider.anivexa.AnivexaNormalizedEpisode
import com.example.core.provider.anivexa.AnivexaProviderResult
import com.example.core.provider.anivexa.AnivexaProviderState
import com.example.core.provider.anivexa.AnivexaVideoProvider
import com.example.data.download.AnimeDownloadManager
import com.example.data.local.CommentEntity
import com.example.data.local.DownloadEntity
import com.example.data.local.EpisodeEntity
import com.example.data.local.FavoriteCharacterRecord
import com.example.data.local.ManagedSeasonEntity
import com.example.data.local.SessionPreferences
import com.example.data.local.SourceHealthStatusEntity
import com.example.data.local.SourceStatus
import com.example.data.local.SourceType
import com.example.data.local.VideoSourceEntity
import com.example.data.local.WatchProgressEntity
import com.example.data.local.WatchlistStatus
import com.example.data.model.AnimeDetail
import com.example.data.model.CharacterInfo
import com.example.data.repository.AnimeCatalogRepository
import com.example.data.repository.CommunityRepository
import com.example.data.repository.SourceHealthRepository
import com.example.data.repository.StreamingSourceRepository
import com.example.data.repository.UserRepository
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

enum class EpisodeAvailabilityFilter {
  ALL,
  UNWATCHED,
  WITH_SOURCES,
}

enum class EpisodeAudioFilter {
  ALL,
  SUB,
  DUB,
}

data class AnimeDetailUiState(
  val isLoading: Boolean = true,
  val isRefreshing: Boolean = false,
  val hasFreshNetworkDetail: Boolean = false,
  val isOfflineFallback: Boolean = false,
  val detail: AnimeDetail? = null,
  val errorMessage: String? = null,
  val selectedSeason: Int = 1,
  val episodeSortDescending: Boolean = false,
  val episodeSearchQuery: String = "",
  val episodeAvailabilityFilter: EpisodeAvailabilityFilter = EpisodeAvailabilityFilter.ALL,
  val episodeAudioFilter: EpisodeAudioFilter = EpisodeAudioFilter.ALL,
  val savedScrollIndex: Int = 0,
  val savedScrollOffset: Int = 0,
  val commentEpisodeFilter: Int? = null,
  val feedbackMessage: String? = null,
  val anivexaStatusMessage: String? = null,
  val anivexaWarnings: List<String> = emptyList(),
  val anivexaAvailableProvidersCount: Int = 0,
  val anivexaEpisodeNumbers: Set<Int> = emptySet(),
  val anivexaMappings: AnivexaIdMapping? = null,
  val isLoadingAnivexa: Boolean = false,
  val isAnivexaColdStarting: Boolean = false,
  val anivexaErrorCategory: AnivexaErrorCategory = AnivexaErrorCategory.NONE,
  val anivexaErrorMessage: String? = null,
  val anivexaProviderResults: Map<String, AnivexaProviderResult> = emptyMap(),
  val selectedAnivexaProviderKey: String? = null,
  val anivexaEpisodes: List<AnivexaNormalizedEpisode> = emptyList(),
  val isAnimeDocConfigured: Boolean = false,
  val isAnimeDocSelected: Boolean = false,
  val isLoadingAnimeDoc: Boolean = false,
  val animeDocMapping: AnimeDocMapping? = null,
  val animeDocDetail: AnimeDocDetailData? = null,
  val animeDocEpisodes: List<AnimeDocEpisodeItem> = emptyList(),
  val animeDocStatusMessage: String? = null,
  val animeDocQuotaUsed: Int = 0,
  val animeDocQuotaLimit: Int = ANIMEDOC_DAILY_FREE_QUOTA,
)

class AnimeDetailViewModel(
  private val animeId: Long,
  private val catalogRepository: AnimeCatalogRepository,
  private val streamingSourceRepository: StreamingSourceRepository,
  private val userRepository: UserRepository,
  private val communityRepository: CommunityRepository,
  private val downloadManager: AnimeDownloadManager? = null,
  private val sourceHealthRepository: SourceHealthRepository? = null,
  private val anivexaVideoProvider: AnivexaVideoProvider? = null,
  private val animeDocVideoProvider: AnimeDocVideoProvider? = null,
  private val sessionPreferences: SessionPreferences? = null,
) : ViewModel() {

  private val _uiState = MutableStateFlow(AnimeDetailUiState())
  val uiState: StateFlow<AnimeDetailUiState> = _uiState.asStateFlow()

  private var detailLoadJob: Job? = null
  private var anivexaLoadJob: Job? = null
  private var animeDocLoadJob: Job? = null

  val managedSeasons: StateFlow<List<ManagedSeasonEntity>> =
    catalogRepository
      .observeManagedSeasons(animeId)
      .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

  val episodes: StateFlow<List<EpisodeEntity>> =
    catalogRepository
      .observeEpisodes(animeId)
      .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

  val sources: StateFlow<List<VideoSourceEntity>> =
    streamingSourceRepository
      .observeAllSourcesForAnime(animeId)
      .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

  val sourceHealthStatuses: StateFlow<Map<String, SourceHealthStatusEntity>> =
    (sourceHealthRepository?.observeHealthStatusesForAnime(animeId) ?: flowOf(emptyMap()))
      .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyMap())

  val downloads: StateFlow<List<DownloadEntity>> =
    (downloadManager?.observeDownloadsForAnime(animeId) ?: flowOf(emptyList()))
      .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

  @OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
  val isFavorite: StateFlow<Boolean> =
    userRepository.currentUserIdFlow
      .flatMapLatest { uid ->
        if (uid.isNullOrBlank()) flowOf(false)
        else userRepository.observeIsFavorite(uid, animeId)
      }
      .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), false)

  @OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
  val isFollowed: StateFlow<Boolean> =
    userRepository.currentUserIdFlow
      .flatMapLatest { uid ->
        if (uid.isNullOrBlank()) flowOf(false)
        else userRepository.observeIsFollowedAnime(uid, animeId)
      }
      .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), false)

  @OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
  val watchlistStatus: StateFlow<WatchlistStatus?> =
    userRepository.currentUserIdFlow
      .flatMapLatest { uid ->
        if (uid.isNullOrBlank()) flowOf(null)
        else userRepository.observeWatchlistEntry(uid, animeId)
      }
      .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), null)

  @OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
  val userRating: StateFlow<Int?> =
    userRepository.currentUserIdFlow
      .flatMapLatest { uid ->
        if (uid.isNullOrBlank()) flowOf(null)
        else userRepository.observeRating(uid, animeId)
      }
      .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), null)

  @OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
  val episodeProgress: StateFlow<List<WatchProgressEntity>> =
    userRepository.currentUserIdFlow
      .flatMapLatest { uid ->
        if (uid.isNullOrBlank()) flowOf(emptyList())
        else userRepository.observeAnimeProgress(uid, animeId)
      }
      .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

  @OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
  val comments: StateFlow<List<CommentEntity>> =
    _uiState
      .flatMapLatest { state -> communityRepository.observeComments(animeId, state.commentEpisodeFilter) }
      .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

  @OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
  val favoriteCharacterIds: StateFlow<Set<Long>> =
    userRepository.currentUserIdFlow
      .flatMapLatest { uid ->
        sessionPreferences?.observeFavoriteCharacters(uid)?.map { list -> list.map { it.id }.toSet() }
          ?: flowOf(emptySet())
      }
      .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptySet())

  val alwaysWarnMature18: StateFlow<Boolean> =
    (sessionPreferences?.alwaysWarnMature18 ?: flowOf(true))
      .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), true)

  val matureContentAllowed: StateFlow<Boolean> =
    (sessionPreferences?.matureContentAllowed ?: flowOf(true))
      .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), true)

  val blockedUsers: StateFlow<Set<String>> =
    (sessionPreferences?.blockedUsers ?: flowOf(emptySet()))
      .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptySet())

  init {
    loadDetail()
    refreshAnivexaCatalog(forceRefresh = false)
    observeLocalAnimeDocState()
  }

  private fun observeLocalAnimeDocState() {
    val docProvider = animeDocVideoProvider ?: return
    val existingMapping = docProvider.mappingStore.getMapping(animeId)
    _uiState.update { it.copy(animeDocMapping = existingMapping) }
    viewModelScope.launch {
      docProvider.snapshotFlow.collect { snap ->
        _uiState.update { state ->
          state.copy(
            isAnimeDocConfigured = snap.isReadyForRequests,
            animeDocQuotaUsed = snap.diagnostics.requestsUsedToday,
            animeDocQuotaLimit = snap.diagnostics.dailyQuotaLimit,
            animeDocMapping = docProvider.mappingStore.getMapping(animeId) ?: state.animeDocMapping,
          )
        }
      }
    }
  }

  fun selectAnimeDocProvider(forceRefresh: Boolean = false) {
    val docProvider = animeDocVideoProvider ?: return
    animeDocLoadJob?.cancel()
    _uiState.update {
      it.copy(
        isAnimeDocSelected = true,
        isLoadingAnimeDoc = true,
        animeDocStatusMessage = null,
      )
    }
    animeDocLoadJob =
      viewModelScope.launch {
        val summary = _uiState.value.detail?.summary
        val explicitTitles = listOfNotNull(summary?.title, summary?.titleNative)
        val res =
          docProvider.fetchMappedAnimeDetail(
            animeId = animeId,
            allowDiscoverySearch = true,
            explicitTitles = explicitTitles,
            explicitYear = summary?.seasonYear,
            forceRefresh = forceRefresh,
          )
        val updatedMapping = docProvider.mappingStore.getMapping(animeId)
        when (res) {
          is AnimeDocCallResult.Success -> {
            val eps =
              res.data.episodes
                .distinctBy { it.seasonNumber to it.episodeNumber }
                .sortedWith(compareBy<AnimeDocEpisodeItem> { it.seasonNumber }.thenBy { it.episodeNumber })
            _uiState.update { state ->
              val currentSeasons = eps.map { it.seasonNumber }.distinct()
              val nextSeason =
                if (state.selectedSeason in currentSeasons || currentSeasons.isEmpty()) state.selectedSeason
                else currentSeasons.first()
              state.copy(
                isLoadingAnimeDoc = false,
                isAnimeDocSelected = true,
                animeDocMapping = updatedMapping,
                animeDocDetail = res.data,
                animeDocEpisodes = eps,
                selectedSeason = nextSeason,
                animeDocStatusMessage =
                  if (eps.isEmpty()) {
                    "لم يُعثر على حلقات متوفرة في AnimeDoc — يمكنك المتابعة عبر Anivexa."
                  } else {
                    "متاح عبر AnimeDoc (${eps.size} حلقة) • ربط: ${res.data.title}"
                  },
              )
            }
          }
          is AnimeDocCallResult.Failure -> {
            val fallbackNotice = "${res.safeMessage} — تم التحويل تلقائياً إلى Anivexa."
            _uiState.update { state ->
              val hasAnivexaFallback = state.anivexaEpisodes.isNotEmpty()
              state.copy(
                isLoadingAnimeDoc = false,
                isAnimeDocSelected = !hasAnivexaFallback,
                animeDocMapping = updatedMapping,
                animeDocStatusMessage = fallbackNotice,
                feedbackMessage = if (hasAnivexaFallback) fallbackNotice else state.feedbackMessage,
              )
            }
          }
        }
      }
  }

  fun deselectAnimeDocProvider() {
    _uiState.update { it.copy(isAnimeDocSelected = false) }
  }

  fun selectAnivexaProvider(providerKey: String?) {
    val cleanKey = providerKey?.trim()?.lowercase()?.takeIf { it.isNotBlank() }
    _uiState.update { state ->
      val updatedEpisodes =
        if (cleanKey == null) {
          val bestProv = pickBestWorkingProvider(state.anivexaProviderResults)
          if (bestProv != null) state.anivexaProviderResults[bestProv]?.episodes.orEmpty()
          else emptyList()
        } else {
          state.anivexaProviderResults[cleanKey]?.episodes.orEmpty()
        }
      state.copy(
        isAnimeDocSelected = false,
        selectedAnivexaProviderKey = cleanKey,
        anivexaEpisodes = updatedEpisodes,
      )
    }
    if (cleanKey != null) {
      val currentResult = _uiState.value.anivexaProviderResults[cleanKey]
      if (currentResult == null || currentResult.state == AnivexaProviderState.NOT_TESTED) {
        fetchSingleAnivexaProvider(cleanKey, forceRefresh = false)
      }
    }
  }

  fun fetchSingleAnivexaProvider(providerKey: String, forceRefresh: Boolean = true) {
    val provider = anivexaVideoProvider ?: return
    val cleanKey = providerKey.trim().lowercase()
    anivexaLoadJob?.cancel()
    anivexaLoadJob =
      viewModelScope.launch {
        _uiState.update {
          val loadingMap = it.anivexaProviderResults.toMutableMap()
          loadingMap[cleanKey] =
            (loadingMap[cleanKey] ?: AnivexaProviderResult(providerKey = cleanKey, state = AnivexaProviderState.LOADING))
              .copy(state = AnivexaProviderState.LOADING, errorMessageAr = null)
          it.copy(
            isLoadingAnivexa = true,
            isAnivexaColdStarting = false,
            anivexaErrorMessage = null,
            anivexaErrorCategory = AnivexaErrorCategory.NONE,
            anivexaProviderResults = loadingMap,
            selectedAnivexaProviderKey = cleanKey,
          )
        }
        val res =
          provider.fetchSingleProviderCatalogForAnime(
            anilistId = animeId,
            providerKey = cleanKey,
            forceRefresh = forceRefresh,
            onSlowColdStart = {
              _uiState.update { it.copy(isAnivexaColdStarting = true) }
            },
          )
        if (res == null) {
          _uiState.update {
            it.copy(
              isLoadingAnivexa = false,
              isAnivexaColdStarting = false,
            )
          }
          return@launch
        }
        _uiState.update { state ->
          val nextResults = state.anivexaProviderResults.toMutableMap()
          nextResults[cleanKey] = res
          val workingCount = nextResults.values.count { it.state == AnivexaProviderState.SUCCESS && it.episodes.isNotEmpty() }
          val allEpNums = nextResults.values.flatMap { it.episodes }.mapNotNull { it.episodeNumber }.toSet()
          val selectedEps =
            if (state.selectedAnivexaProviderKey == cleanKey) res.episodes
            else state.anivexaEpisodes
          val errCat =
            if (res.state == AnivexaProviderState.SUCCESS || res.state == AnivexaProviderState.EMPTY) {
              AnivexaErrorCategory.NONE
            } else {
              res.errorCategory
            }
          state.copy(
            isLoadingAnivexa = false,
            isAnivexaColdStarting = false,
            anivexaProviderResults = nextResults,
            anivexaEpisodes = selectedEps,
            anivexaEpisodeNumbers = allEpNums,
            anivexaAvailableProvidersCount = workingCount,
            anivexaErrorCategory = errCat,
            anivexaErrorMessage = if (errCat != AnivexaErrorCategory.NONE) res.errorMessageAr else null,
            anivexaStatusMessage = buildAnivexaStatusMessage(nextResults, isOfflineStale = false),
          )
        }
      }
  }

  fun refreshAnivexaCatalog(forceRefresh: Boolean = true) {
    val provider = anivexaVideoProvider ?: return
    anivexaLoadJob?.cancel()
    _uiState.update {
      it.copy(
        isLoadingAnivexa = true,
        isAnivexaColdStarting = false,
        anivexaErrorMessage = null,
        anivexaErrorCategory = AnivexaErrorCategory.NONE,
      )
    }
    anivexaLoadJob =
      viewModelScope.launch {
        val mapping = runCatching { provider.fetchMappings(animeId) }.getOrNull()
        val selectedKey = _uiState.value.selectedAnivexaProviderKey
        val aggregate =
          provider.fetchAggregateCatalogForAnime(
            anilistId = animeId,
            forceRefresh = forceRefresh,
            preferredProviderFirst = selectedKey,
            onSlowColdStart = {
              _uiState.update { it.copy(isAnivexaColdStarting = true) }
            },
            onProgress = { partial ->
              _uiState.update { current ->
                applyAggregateResult(
                  current = current,
                  aggregate = partial,
                  mapping = mapping ?: current.anivexaMappings,
                  isStillLoading = true,
                )
              }
            },
          )

        if (aggregate == null) {
          _uiState.update {
            it.copy(
              isLoadingAnivexa = false,
              isAnivexaColdStarting = false,
              anivexaStatusMessage = null,
              anivexaWarnings = emptyList(),
              anivexaAvailableProvidersCount = 0,
              anivexaEpisodeNumbers = emptySet(),
              anivexaMappings = null,
              anivexaProviderResults = emptyMap(),
              anivexaEpisodes = emptyList(),
            )
          }
          return@launch
        }

        _uiState.update { current ->
          applyAggregateResult(
            current = current,
            aggregate = aggregate,
            mapping = mapping ?: current.anivexaMappings,
            isStillLoading = false,
          )
        }
      }
  }

  private fun applyAggregateResult(
    current: AnimeDetailUiState,
    aggregate: com.example.core.provider.anivexa.AnivexaAggregateEpisodesResult,
    mapping: AnivexaIdMapping?,
    isStillLoading: Boolean,
  ): AnimeDetailUiState {
    val results = aggregate.providerResults
    val workingProviders = aggregate.workingProviderKeys
    val effectiveSelectedKey =
      when {
        current.selectedAnivexaProviderKey != null && current.selectedAnivexaProviderKey in results ->
          current.selectedAnivexaProviderKey
        workingProviders.isNotEmpty() -> pickBestWorkingProvider(results) ?: workingProviders.first()
        else -> current.selectedAnivexaProviderKey
      }

    val displayEpisodes =
      when {
        effectiveSelectedKey != null -> results[effectiveSelectedKey]?.episodes.orEmpty()
        else -> aggregate.episodes
      }

    val epNums = aggregate.episodes.mapNotNull { it.episodeNumber }.toSet()
    val hasAnyEpisodes = aggregate.episodes.isNotEmpty()
    val primaryFailure =
      if (!hasAnyEpisodes && !isStillLoading) {
        results.values.firstOrNull {
          it.state == AnivexaProviderState.TIMEOUT ||
            it.state == AnivexaProviderState.OFFLINE ||
            it.state == AnivexaProviderState.FAILED ||
            it.state == AnivexaProviderState.UNAVAILABLE
        }
      } else {
        null
      }

    return current.copy(
      isLoadingAnivexa = isStillLoading,
      isAnivexaColdStarting = if (!isStillLoading) false else current.isAnivexaColdStarting,
      anivexaMappings = mapping,
      anivexaWarnings = aggregate.warnings,
      anivexaProviderResults = results,
      selectedAnivexaProviderKey = effectiveSelectedKey,
      anivexaEpisodes = displayEpisodes,
      anivexaEpisodeNumbers = epNums,
      anivexaAvailableProvidersCount = workingProviders.size,
      anivexaErrorCategory = primaryFailure?.errorCategory ?: AnivexaErrorCategory.NONE,
      anivexaErrorMessage = primaryFailure?.errorMessageAr,
      anivexaStatusMessage = buildAnivexaStatusMessage(results, aggregate.isOfflineStaleFallback),
    )
  }

  private fun pickBestWorkingProvider(results: Map<String, AnivexaProviderResult>): String? {
    val orderedCandidates =
      ANIVEXA_PROVIDERS.mapNotNull { desc ->
        val res = results[desc.key]
        if (res != null && res.state == AnivexaProviderState.SUCCESS && res.episodes.isNotEmpty()) res else null
      }
    val bestOrdered = orderedCandidates.maxByOrNull { it.episodes.size }?.providerKey
    return bestOrdered ?: results.values.filter { it.episodes.isNotEmpty() }.maxByOrNull { it.episodes.size }?.providerKey
  }

  private fun buildAnivexaStatusMessage(
    results: Map<String, AnivexaProviderResult>,
    isOfflineStale: Boolean,
  ): String? {
    if (results.isEmpty()) return null
    val working = results.values.filter { it.state == AnivexaProviderState.SUCCESS && it.episodes.isNotEmpty() }
    if (working.isNotEmpty()) {
      val uniqueEps = working.flatMap { it.episodes }.mapNotNull { it.episodeNumber }.distinct().size
      return "متاح عبر Anivexa: $uniqueEps حلقة من ${working.size} مزوّد" +
        if (isOfflineStale) " (نسخة مؤقتة)" else ""
    }
    val timeoutCount = results.values.count { it.state == AnivexaProviderState.TIMEOUT }
    if (timeoutCount > 0) {
      return "انتهت مهلة الاتصال بمزوّدي البث — قد يكون الخادم قيد الاستيقاظ."
    }
    val offlineCount = results.values.count { it.state == AnivexaProviderState.OFFLINE }
    if (offlineCount > 0) {
      return "لا يوجد اتصال بالإنترنت لجلب الحلقات."
    }
    val failCount = results.values.count { it.state == AnivexaProviderState.FAILED || it.state == AnivexaProviderState.UNAVAILABLE }
    if (failCount > 0) {
      return "تعذّر الوصول لمزوّدي البث الخارجي حالياً."
    }
    return "لم يُعثر على حلقات متوفرة في المزوّدين المفحوصين."
  }

  fun loadDetail(forceRefresh: Boolean = false) {
    detailLoadJob?.cancel()
    detailLoadJob =
      viewModelScope.launch {
        val currentDetail = _uiState.value.detail
        val cached = currentDetail ?: catalogRepository.getCachedAnimeDetail(animeId)
        if (cached != null) {
          val hasSections =
            cached.characters.isNotEmpty() ||
              cached.relatedSeasons.isNotEmpty() ||
              cached.similarAnime.isNotEmpty()
          _uiState.update {
            it.copy(
              isLoading = false,
              isRefreshing = true,
              hasFreshNetworkDetail = hasSections,
              isOfflineFallback = false,
              detail = cached,
              errorMessage = null,
            )
          }
        } else {
          _uiState.update {
            it.copy(
              isLoading = true,
              isRefreshing = false,
              isOfflineFallback = false,
              errorMessage = null,
            )
          }
        }

        when (val result = catalogRepository.fetchAnimeDetailWithStatus(animeId, forceRefresh)) {
          is AnimeCatalogRepository.DetailSyncResult.Fresh -> {
            _uiState.update {
              it.copy(
                isLoading = false,
                isRefreshing = false,
                hasFreshNetworkDetail = true,
                isOfflineFallback = false,
                detail = result.detail,
                errorMessage = null,
              )
            }
          }
          is AnimeCatalogRepository.DetailSyncResult.CachedFallback -> {
            _uiState.update {
              it.copy(
                isLoading = false,
                isRefreshing = false,
                isOfflineFallback = true,
                detail = result.detail,
                errorMessage = result.cause.localizedMessage,
              )
            }
          }
          is AnimeCatalogRepository.DetailSyncResult.Failed -> {
            val hasFallback = _uiState.value.detail != null || cached != null
            _uiState.update {
              it.copy(
                isLoading = false,
                isRefreshing = false,
                isOfflineFallback = hasFallback,
                detail = it.detail ?: cached,
                errorMessage = result.cause.localizedMessage,
              )
            }
          }
        }
      }
  }

  fun selectSeason(season: Int) {
    _uiState.update { it.copy(selectedSeason = season) }
  }

  fun toggleEpisodeSort() {
    _uiState.update { it.copy(episodeSortDescending = !it.episodeSortDescending) }
  }

  fun setEpisodeSearchQuery(query: String) {
    _uiState.update { it.copy(episodeSearchQuery = query) }
  }

  fun setEpisodeAvailabilityFilter(filter: EpisodeAvailabilityFilter) {
    _uiState.update { it.copy(episodeAvailabilityFilter = filter) }
  }

  fun setEpisodeAudioFilter(filter: EpisodeAudioFilter) {
    _uiState.update { it.copy(episodeAudioFilter = filter) }
  }

  fun saveScrollPosition(index: Int, offset: Int) {
    _uiState.update { it.copy(savedScrollIndex = index, savedScrollOffset = offset) }
  }

  fun setCommentEpisodeFilter(episodeNumber: Int?) {
    _uiState.update { it.copy(commentEpisodeFilter = episodeNumber) }
  }

  fun toggleFavorite(userId: String) {
    viewModelScope.launch {
      userRepository.toggleFavorite(userId, animeId, isFavorite.value)
    }
  }

  fun toggleFavoriteCharacter(char: CharacterInfo, baseHearts: Int) {
    val prefs = sessionPreferences ?: return
    val summary = _uiState.value.detail?.summary
    viewModelScope.launch {
      val uid = userRepository.currentUserIdFlow.firstOrNull()
      prefs.toggleFavoriteCharacter(
        userId = uid,
        character =
          FavoriteCharacterRecord(
            id = char.id,
            name = char.name,
            nativeName = char.nativeName,
            role = char.role,
            imageUrl = char.imageUrl,
            animeId = summary?.id ?: animeId,
            animeTitle = summary?.title,
            baseHearts = baseHearts,
          ),
      )
    }
  }

  fun toggleFollow(userId: String) {
    viewModelScope.launch {
      userRepository.toggleFollowAnime(userId, animeId)
    }
  }

  fun setWatchlistStatus(userId: String, status: WatchlistStatus?) {
    viewModelScope.launch {
      userRepository.setWatchlistStatus(userId, animeId, status)
    }
  }

  fun rateAnime(userId: String, score: Int) {
    viewModelScope.launch {
      userRepository.rateAnime(userId, animeId, score)
    }
  }

  fun downloadEpisode(ep: EpisodeEntity) {
    val mgr = downloadManager ?: return
    val summary = _uiState.value.detail?.summary ?: return
    val playableDirect =
      sources.value.firstOrNull { src ->
        val st = SourceStatus.entries.firstOrNull { it.name == src.status }
        src.seasonNumber == ep.seasonNumber &&
          src.episodeNumber == ep.episodeNumber &&
          src.sourceType == SourceType.DIRECT_MP4.name &&
          st?.isPlayable() == true
      }
    if (playableDirect == null) {
      _uiState.value =
        _uiState.value.copy(
          feedbackMessage = "يتطلب التحميل مصدر MP4 مباشر نشطاً لهذه الحلقة."
        )
      return
    }
    viewModelScope.launch {
      mgr
        .enqueueDownload(
          animeId = summary.id,
          animeTitle = summary.title,
          animeCoverUrl = summary.coverImageUrl,
          seasonNumber = ep.seasonNumber,
          episodeNumber = ep.episodeNumber,
          episodeTitle = ep.title,
          source = playableDirect,
        )
        .onSuccess {
          _uiState.value =
            _uiState.value.copy(feedbackMessage = "بدء تنزيل الحلقة ${ep.episodeNumber}")
        }
        .onFailure { err ->
          _uiState.value = _uiState.value.copy(feedbackMessage = err.localizedMessage)
        }
    }
  }

  fun postComment(
    userId: String,
    content: String,
    isSpoiler: Boolean,
    parentCommentId: String? = null,
  ) {
    viewModelScope.launch {
      communityRepository
        .addComment(
          userId = userId,
          animeId = animeId,
          episodeNumber = _uiState.value.commentEpisodeFilter,
          content = content,
          isSpoiler = isSpoiler,
          parentCommentId = parentCommentId,
        )
        .onFailure { err ->
          _uiState.value = _uiState.value.copy(feedbackMessage = err.localizedMessage)
        }
    }
  }

  fun toggleLike(userId: String, commentId: String) {
    viewModelScope.launch {
      communityRepository.toggleLike(userId, commentId)
    }
  }

  fun deleteComment(userId: String, commentId: String) {
    viewModelScope.launch {
      communityRepository
        .deleteComment(userId, commentId)
        .onFailure { err ->
          _uiState.value = _uiState.value.copy(feedbackMessage = err.localizedMessage)
        }
    }
  }

  fun reportComment(userId: String, commentId: String, reason: String) {
    viewModelScope.launch {
      communityRepository
        .reportComment(userId, commentId, reason)
        .onSuccess {
          _uiState.value = _uiState.value.copy(feedbackMessage = "تم إرسال البلاغ")
        }
        .onFailure { err ->
          _uiState.value = _uiState.value.copy(feedbackMessage = err.localizedMessage)
        }
    }
  }

  fun submitEpisodeIssueReport(
    reporterUserId: String?,
    seasonNumber: Int,
    episodeNumber: Int,
    sourceId: String?,
    reasonCode: String,
    note: String,
  ) {
    val repo = sourceHealthRepository ?: return
    viewModelScope.launch {
      repo
        .submitUserEpisodeReport(
          reporterUserId = reporterUserId,
          animeId = animeId,
          seasonNumber = seasonNumber,
          episodeNumber = episodeNumber,
          sourceId = sourceId,
          reasonCode = reasonCode,
          note = note,
        )
        .onSuccess {
          _uiState.update {
            it.copy(feedbackMessage = "تم استلام بلاغك عن الحلقة $episodeNumber وسيتم فحص المصدر.")
          }
        }
        .onFailure { err ->
          _uiState.update {
            it.copy(feedbackMessage = err.localizedMessage ?: "تعذّر إرسال البلاغ حالياً.")
          }
        }
    }
  }

  fun clearFeedback() {
    _uiState.update { it.copy(feedbackMessage = null) }
  }
}
