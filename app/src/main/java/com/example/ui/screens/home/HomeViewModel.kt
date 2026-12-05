package com.example.ui.screens.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.core.network.ConnectivityObserver
import com.example.data.local.SessionPreferences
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
  val heroCarousel: List<AnimeSummary> = emptyList(),
  val recentReleases: List<AnimeCatalogRepository.AiringScheduleItem> = emptyList(),
  val latestAnime: List<AnimeSummary> = emptyList(),
  val mostWatched: List<AnimeSummary> = emptyList(),
  val topRated: List<AnimeSummary> = emptyList(),
  val seasonal: List<AnimeSummary> = emptyList(),
  val upcomingAnime: List<AnimeSummary> = emptyList(),
  val latestMovies: List<AnimeSummary> = emptyList(),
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
  private val sessionPreferences: SessionPreferences? = null,
) : ViewModel() {

  private val _uiState = MutableStateFlow(HomeUiState())
  val uiState: StateFlow<HomeUiState> = _uiState.asStateFlow()

  val isOnline: StateFlow<Boolean> = connectivityObserver.isOnline

  val showContinueWatchingHome: StateFlow<Boolean> =
    (sessionPreferences?.showContinueWatchingHome ?: flowOf(true))
      .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), true)

  val hiddenGenres: StateFlow<Set<String>> =
    (sessionPreferences?.hiddenGenres ?: flowOf(emptySet()))
      .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptySet())

  val hiddenTitles: StateFlow<Set<String>> =
    (sessionPreferences?.hiddenTitles ?: flowOf(emptySet()))
      .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptySet())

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
  val heroFavoriteIds: StateFlow<Set<Long>> =
    userRepository.currentUserIdFlow
      .flatMapLatest { uid ->
        if (uid.isNullOrBlank()) flowOf(emptySet())
        else
          userRepository.observeFavoritesWithAnime(uid).let { flow ->
            kotlinx.coroutines.flow.flow {
              flow.collect { list -> emit(list.map { it.id }.toSet()) }
            }
          }
      }
      .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptySet())

  @OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
  val heroFavoriteState: StateFlow<Boolean> =
    combine(heroFavoriteIds, _uiState) { favIds, state ->
      val id = state.featuredHero?.id
      id != null && id in favIds
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), false)

  val availableGenres =
    listOf(
      "Action",
      "Adventure",
      "Fantasy",
      "Sci-Fi",
      "Mystery",
      "Drama",
      "Romance",
      "Thriller",
      "Horror",
      "Comedy",
    )

  init {
    loadHomeFeeds()
    observeFeaturedOverride()
  }

  private fun observeFeaturedOverride() {
    viewModelScope.launch {
      catalogRepository.observeFeaturedAnime().collect { featuredList ->
        val pinned = featuredList.firstOrNull()
        if (pinned != null) {
          val mergedCarousel =
            (featuredList + _uiState.value.heroCarousel).distinctBy { it.id }.take(5)
          _uiState.value =
            _uiState.value.copy(featuredHero = pinned, heroCarousel = mergedCarousel)
        }
      }
    }
  }

  fun loadHomeFeeds(forceRefresh: Boolean = false) {
    viewModelScope.launch {
      val hasExistingUi = _uiState.value.heroCarousel.isNotEmpty() || _uiState.value.mostWatched.isNotEmpty()
      if (!hasExistingUi) {
        val localSnapshot = catalogRepository.getCachedHomeSnapshot(limit = 45)
        if (localSnapshot.isNotEmpty()) {
          val featuredLocal = localSnapshot.filter { it.isFeatured }
          val sortedScore = localSnapshot.sortedByDescending { it.averageScore }
          val airingLocal = localSnapshot.filter { it.status == "RELEASING" }
          val upcomingLocal = localSnapshot.filter { it.status == "NOT_YET_RELEASED" }
          val moviesLocal = localSnapshot.filter { it.format == "MOVIE" }
          val hero = featuredLocal.firstOrNull() ?: airingLocal.firstOrNull() ?: localSnapshot.firstOrNull()
          val carousel = (featuredLocal + airingLocal + localSnapshot).distinctBy { it.id }.take(5)
          _uiState.value =
            _uiState.value.copy(
              isLoading = false,
              featuredHero = hero,
              heroCarousel = carousel,
              latestAnime = airingLocal.ifEmpty { localSnapshot.take(15) },
              mostWatched = localSnapshot.take(15),
              topRated = sortedScore.take(15),
              seasonal = localSnapshot.drop(10).take(15).ifEmpty { localSnapshot.take(15) },
              upcomingAnime = upcomingLocal.take(15),
              latestMovies = moviesLocal.take(15),
              newReleases = localSnapshot.sortedByDescending { it.seasonYear ?: 0 }.take(15),
              popularClassics = localSnapshot.drop(15).take(15),
              errorMessage = null,
            )
        } else {
          _uiState.value = _uiState.value.copy(isLoading = true, errorMessage = null)
        }
      } else {
        _uiState.value = _uiState.value.copy(errorMessage = null)
      }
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
      val seasonalDef = async {
        catalogRepository.fetchCurrentSeason(page = 1, forceRefresh = forceRefresh)
      }
      val recentReleasesDef = async { catalogRepository.fetchRecentReleases(limit = 14) }
      val upcomingDef = async {
        catalogRepository.fetchSection(
          "upcoming",
          SearchFilter(status = "NOT_YET_RELEASED", sort = AnimeSort.POPULARITY),
          page = 1,
          forceRefresh = forceRefresh,
        )
      }
      val moviesDef = async {
        catalogRepository.fetchSection(
          "latest_movies",
          SearchFilter(format = "MOVIE", sort = AnimeSort.NEWEST),
          page = 1,
          forceRefresh = forceRefresh,
        )
      }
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
      val recentReleases = recentReleasesDef.await().getOrNull().orEmpty()
      val upcoming = upcomingDef.await().getOrNull()?.items.orEmpty()
      val movies = moviesDef.await().getOrNull()?.items.orEmpty()
      val newest = newDef.await().getOrNull()?.items.orEmpty()
      val classics = classicsDef.await().getOrNull()?.items.orEmpty()
      val genreItems = genreDef.await().getOrNull()?.items.orEmpty()

      val currentFeatured = _uiState.value.featuredHero
      val hero = currentFeatured ?: trending.firstOrNull() ?: popular.firstOrNull()
      val carousel =
        (listOfNotNull(currentFeatured) + trending + popular).distinctBy { it.id }.take(5)
      val hasAnyData =
        trending.isNotEmpty() || popular.isNotEmpty() || topRated.isNotEmpty() || seasonal.isNotEmpty()

      _uiState.value =
        _uiState.value.copy(
          isLoading = false,
          featuredHero = hero,
          heroCarousel = carousel,
          recentReleases = recentReleases,
          latestAnime = trending,
          mostWatched = popular,
          topRated = topRated,
          seasonal = seasonal,
          upcomingAnime = upcoming,
          latestMovies = movies,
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

  fun toggleHeroFavorite(userId: String?, animeId: Long? = null) {
    val targetId = animeId ?: _uiState.value.featuredHero?.id ?: return
    if (userId.isNullOrBlank()) return
    val currentlyFav = targetId in heroFavoriteIds.value
    viewModelScope.launch {
      userRepository.toggleFavorite(userId, targetId, currentlyFav)
    }
  }
}
