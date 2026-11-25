package com.example.ui.screens.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.core.network.ConnectivityObserver
import com.example.data.model.AnimeSort
import com.example.data.model.AnimeSummary
import com.example.data.model.ContinueWatchingItem
import com.example.data.model.SearchFilter
import com.example.data.repository.AnimeCatalogRepository
import com.example.data.repository.RecommendationProvider
import com.example.data.repository.UserRepository
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class HomeUiState(
  val isLoading: Boolean = true,
  val errorMessage: String? = null,
  val featuredHero: AnimeSummary? = null,
  val latestAnime: List<AnimeSummary> = emptyList(),
  val mostWatched: List<AnimeSummary> = emptyList(),
  val topRated: List<AnimeSummary> = emptyList(),
  val seasonal: List<AnimeSummary> = emptyList(),
  val newReleases: List<AnimeSummary> = emptyList(),
  val popularClassics: List<AnimeSummary> = emptyList(),
  val selectedGenre: String = "Action",
  val genreAnime: List<AnimeSummary> = emptyList(),
  val isGenreLoading: Boolean = false,
)

class HomeViewModel(
  private val catalogRepository: AnimeCatalogRepository,
  private val userRepository: UserRepository,
  private val recommendationProvider: RecommendationProvider,
  private val connectivityObserver: ConnectivityObserver,
) : ViewModel() {

  private val _uiState = MutableStateFlow(HomeUiState())
  val uiState: StateFlow<HomeUiState> = _uiState.asStateFlow()

  val isOnline: StateFlow<Boolean> = connectivityObserver.isOnline

  @OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
  val continueWatching: StateFlow<List<ContinueWatchingItem>> =
    userRepository.currentUserIdFlow
      .flatMapLatest { uid ->
        if (uid.isNullOrBlank()) flowOf(emptyList())
        else userRepository.observeContinueWatching(uid)
      }
      .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

  @OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
  val recommendations: StateFlow<List<AnimeSummary>> =
    userRepository.currentUserIdFlow
      .flatMapLatest { uid -> recommendationProvider.observeRecommendations(uid) }
      .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

  @OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
  val heroFavoriteState: StateFlow<Boolean> =
    combine(userRepository.currentUserIdFlow, _uiState) { uid, state -> uid to state.featuredHero?.id }
      .flatMapLatest { (uid, animeId) ->
        if (uid.isNullOrBlank() || animeId == null) flowOf(false)
        else userRepository.observeIsFavorite(uid, animeId)
      }
      .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), false)

  val availableGenres =
    listOf("Action", "Adventure", "Fantasy", "Sci-Fi", "Mystery", "Drama", "Romance", "Thriller", "Sports")

  init {
    loadHomeFeeds()
    observeFeaturedOverride()
  }

  private fun observeFeaturedOverride() {
    viewModelScope.launch {
      catalogRepository.observeFeaturedAnime().collect { featuredList ->
        val pinned = featuredList.firstOrNull()
        if (pinned != null) {
          _uiState.value = _uiState.value.copy(featuredHero = pinned)
        }
      }
    }
  }

  fun loadHomeFeeds(forceRefresh: Boolean = false) {
    viewModelScope.launch {
      _uiState.value = _uiState.value.copy(isLoading = true, errorMessage = null)
      val trendingDef = async {
        catalogRepository.fetchSection(
          "trending",
          SearchFilter(status = "RELEASING", sort = AnimeSort.TRENDING),
          page = 1,
          forceRefresh = forceRefresh,
        )
      }
      val popularDef = async {
        catalogRepository.fetchSection(
          "most_watched",
          SearchFilter(sort = AnimeSort.POPULARITY),
          page = 1,
          forceRefresh = forceRefresh,
        )
      }
      val topRatedDef = async {
        catalogRepository.fetchSection(
          "top_rated",
          SearchFilter(sort = AnimeSort.SCORE),
          page = 1,
          forceRefresh = forceRefresh,
        )
      }
      val seasonalDef = async { catalogRepository.fetchCurrentSeason(page = 1, forceRefresh = forceRefresh) }
      val newDef = async {
        catalogRepository.fetchSection(
          "new_releases",
          SearchFilter(sort = AnimeSort.NEWEST, minScore = 60),
          page = 1,
          forceRefresh = forceRefresh,
        )
      }
      val classicsDef = async {
        catalogRepository.fetchSection(
          "popular_page2",
          SearchFilter(sort = AnimeSort.POPULARITY),
          page = 2,
          forceRefresh = forceRefresh,
        )
      }
      val genreDef = async {
        catalogRepository.fetchSection(
          "genre_${_uiState.value.selectedGenre}",
          SearchFilter(genre = _uiState.value.selectedGenre, sort = AnimeSort.POPULARITY),
          page = 1,
          forceRefresh = forceRefresh,
        )
      }

      val trending = trendingDef.await().getOrNull()?.items.orEmpty()
      val popular = popularDef.await().getOrNull()?.items.orEmpty()
      val topRated = topRatedDef.await().getOrNull()?.items.orEmpty()
      val seasonal = seasonalDef.await().getOrNull()?.items.orEmpty()
      val newest = newDef.await().getOrNull()?.items.orEmpty()
      val classics = classicsDef.await().getOrNull()?.items.orEmpty()
      val genreItems = genreDef.await().getOrNull()?.items.orEmpty()

      val currentFeatured = _uiState.value.featuredHero
      val hero = currentFeatured ?: trending.firstOrNull() ?: popular.firstOrNull()
      val hasAnyData = trending.isNotEmpty() || popular.isNotEmpty() || topRated.isNotEmpty()

      _uiState.value =
        _uiState.value.copy(
          isLoading = false,
          featuredHero = hero,
          latestAnime = trending,
          mostWatched = popular,
          topRated = topRated,
          seasonal = seasonal,
          newReleases = newest,
          popularClassics = classics,
          genreAnime = genreItems,
          errorMessage = if (!hasAnyData) "Network unavailable" else null,
        )
    }
  }

  fun selectGenre(genre: String) {
    if (_uiState.value.selectedGenre == genre && _uiState.value.genreAnime.isNotEmpty()) return
    _uiState.value = _uiState.value.copy(selectedGenre = genre, isGenreLoading = true)
    viewModelScope.launch {
      val result =
        catalogRepository.fetchSection(
          "genre_$genre",
          SearchFilter(genre = genre, sort = AnimeSort.POPULARITY),
          page = 1,
        )
      _uiState.value =
        _uiState.value.copy(
          genreAnime = result.getOrNull()?.items.orEmpty(),
          isGenreLoading = false,
        )
    }
  }

  fun toggleHeroFavorite(userId: String?) {
    val hero = _uiState.value.featuredHero ?: return
    if (userId.isNullOrBlank()) return
    viewModelScope.launch {
      userRepository.toggleFavorite(userId, hero.id, heroFavoriteState.value)
    }
  }
}
