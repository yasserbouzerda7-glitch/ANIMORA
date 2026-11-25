package com.example.ui.screens.detail

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.local.CommentEntity
import com.example.data.local.EpisodeEntity
import com.example.data.local.VideoSourceEntity
import com.example.data.local.WatchProgressEntity
import com.example.data.local.WatchlistStatus
import com.example.data.model.AnimeDetail
import com.example.data.repository.AnimeCatalogRepository
import com.example.data.repository.CommunityRepository
import com.example.data.repository.StreamingSourceRepository
import com.example.data.repository.UserRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class AnimeDetailUiState(
  val isLoading: Boolean = true,
  val detail: AnimeDetail? = null,
  val errorMessage: String? = null,
  val selectedSeason: Int = 1,
  val commentEpisodeFilter: Int? = null,
  val feedbackMessage: String? = null,
)

class AnimeDetailViewModel(
  private val animeId: Long,
  private val catalogRepository: AnimeCatalogRepository,
  private val streamingSourceRepository: StreamingSourceRepository,
  private val userRepository: UserRepository,
  private val communityRepository: CommunityRepository,
) : ViewModel() {

  private val _uiState = MutableStateFlow(AnimeDetailUiState())
  val uiState: StateFlow<AnimeDetailUiState> = _uiState.asStateFlow()

  val episodes: StateFlow<List<EpisodeEntity>> =
    catalogRepository
      .observeEpisodes(animeId)
      .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

  val sources: StateFlow<List<VideoSourceEntity>> =
    streamingSourceRepository
      .observeAllSourcesForAnime(animeId)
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

  init {
    loadDetail()
  }

  fun loadDetail(forceRefresh: Boolean = false) {
    viewModelScope.launch {
      _uiState.value = _uiState.value.copy(isLoading = true, errorMessage = null)
      catalogRepository
        .fetchAnimeDetail(animeId, forceRefresh)
        .onSuccess { detail ->
          _uiState.value = _uiState.value.copy(isLoading = false, detail = detail)
        }
        .onFailure { err ->
          _uiState.value =
            _uiState.value.copy(isLoading = false, errorMessage = err.localizedMessage)
        }
    }
  }

  fun selectSeason(season: Int) {
    _uiState.value = _uiState.value.copy(selectedSeason = season)
  }

  fun setCommentEpisodeFilter(episodeNumber: Int?) {
    _uiState.value = _uiState.value.copy(commentEpisodeFilter = episodeNumber)
  }

  fun toggleFavorite(userId: String) {
    viewModelScope.launch {
      userRepository.toggleFavorite(userId, animeId, isFavorite.value)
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
          _uiState.value = _uiState.value.copy(feedbackMessage = "Report submitted")
        }
        .onFailure { err ->
          _uiState.value = _uiState.value.copy(feedbackMessage = err.localizedMessage)
        }
    }
  }

  fun clearFeedback() {
    _uiState.value = _uiState.value.copy(feedbackMessage = null)
  }
}
