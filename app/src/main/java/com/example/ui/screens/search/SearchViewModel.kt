package com.example.ui.screens.search

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.model.AnimeSort
import com.example.data.model.AnimeSummary
import com.example.data.model.EpisodeLengthFilter
import com.example.data.model.SearchFilter
import com.example.data.repository.AnimeCatalogRepository
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class SearchUiState(
  val filter: SearchFilter = SearchFilter(),
  val results: List<AnimeSummary> = emptyList(),
  val currentPage: Int = 1,
  val hasNextPage: Boolean = false,
  val isLoading: Boolean = false,
  val isLoadingMore: Boolean = false,
  val errorMessage: String? = null,
)

class SearchViewModel(private val catalogRepository: AnimeCatalogRepository) : ViewModel() {
  private val _uiState = MutableStateFlow(SearchUiState())
  val uiState: StateFlow<SearchUiState> = _uiState.asStateFlow()

  val searchHistory: StateFlow<List<String>> =
    catalogRepository
      .observeSearchHistory()
      .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

  private var searchJob: Job? = null
  private var lastAppliedPresetKey: String? = null

  val genres =
    listOf(
      "Action",
      "Adventure",
      "Comedy",
      "Drama",
      "Fantasy",
      "Horror",
      "Mystery",
      "Psychological",
      "Romance",
      "Sci-Fi",
      "Slice of Life",
      "Sports",
      "Supernatural",
      "Thriller",
    )
  val formats = listOf("TV", "MOVIE", "OVA", "ONA", "SPECIAL")
  val seasons = listOf("WINTER", "SPRING", "SUMMER", "FALL")
  val statuses = listOf("RELEASING", "FINISHED", "NOT_YET_RELEASED")
  val years = (2026 downTo 1995).toList()

  init {
    executeSearch(reset = true)
  }

  fun applyPresetIfNeeded(preset: String?, genre: String?) {
    val key = "${preset.orEmpty()}_${genre.orEmpty()}"
    if (key == "_" || key == lastAppliedPresetKey) return
    lastAppliedPresetKey = key
    val targetFilter =
      when {
        !genre.isNullOrBlank() -> SearchFilter(genre = genre, sort = AnimeSort.POPULARITY)
        preset == "popular" -> SearchFilter(sort = AnimeSort.POPULARITY)
        preset == "latest" -> SearchFilter(status = "RELEASING", sort = AnimeSort.NEWEST)
        preset == "upcoming" -> SearchFilter(status = "NOT_YET_RELEASED", sort = AnimeSort.POPULARITY)
        else -> return
      }
    _uiState.value = _uiState.value.copy(filter = targetFilter)
    executeSearch(reset = true)
  }

  fun updateQuery(query: String) {
    _uiState.value = _uiState.value.copy(filter = _uiState.value.filter.copy(query = query))
    searchJob?.cancel()
    searchJob =
      viewModelScope.launch {
        delay(380L)
        if (query.trim().length >= 2) {
          catalogRepository.recordSearchQuery(query)
        }
        executeSearch(reset = true)
      }
  }

  fun selectHistoryQuery(query: String) {
    _uiState.value = _uiState.value.copy(filter = _uiState.value.filter.copy(query = query))
    executeSearch(reset = true)
  }

  fun deleteHistoryQuery(query: String) {
    viewModelScope.launch { catalogRepository.deleteSearchQuery(query) }
  }

  fun clearSearchHistory() {
    viewModelScope.launch { catalogRepository.clearSearchHistory() }
  }

  fun updateFilter(newFilter: SearchFilter) {
    _uiState.value = _uiState.value.copy(filter = newFilter)
    executeSearch(reset = true)
  }

  fun resetFilters() {
    val q = _uiState.value.filter.query
    _uiState.value = _uiState.value.copy(filter = SearchFilter(query = q))
    executeSearch(reset = true)
  }

  fun loadNextPage() {
    val state = _uiState.value
    if (state.isLoading || state.isLoadingMore || !state.hasNextPage) return
    executeSearch(reset = false)
  }

  fun executeSearch(reset: Boolean = true) {
    viewModelScope.launch {
      val state = _uiState.value
      val targetPage = if (reset) 1 else state.currentPage + 1
      _uiState.value =
        if (reset) state.copy(isLoading = true, errorMessage = null)
        else state.copy(isLoadingMore = true, errorMessage = null)

      val res =
        catalogRepository.fetchSection(
          key = "search",
          filter = state.filter,
          page = targetPage,
          perPage = 18,
        )
      res
        .onSuccess { page ->
          val merged =
            if (reset) page.items
            else (_uiState.value.results + page.items).distinctBy { it.id }
          _uiState.value =
            _uiState.value.copy(
              results = merged,
              currentPage = page.currentPage,
              hasNextPage = page.hasNextPage,
              isLoading = false,
              isLoadingMore = false,
            )
        }
        .onFailure { err ->
          _uiState.value =
            _uiState.value.copy(
              isLoading = false,
              isLoadingMore = false,
              errorMessage = err.localizedMessage,
            )
        }
    }
  }
}
