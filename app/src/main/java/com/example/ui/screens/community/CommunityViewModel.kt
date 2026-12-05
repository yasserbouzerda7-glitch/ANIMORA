package com.example.ui.screens.community

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.local.CommentEntity
import com.example.data.model.AnimeSummary
import com.example.data.repository.AnimeCatalogRepository
import com.example.data.repository.CommunityRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

enum class CommunitySortMode {
  LATEST,
  MOST_LIKED,
}

data class CommunityPostItem(
  val comment: CommentEntity,
  val anime: AnimeSummary?,
  val replies: List<CommentEntity>,
)

class CommunityViewModel(
  private val communityRepository: CommunityRepository,
  catalogRepository: AnimeCatalogRepository,
) : ViewModel() {

  private val _feedbackMessage = MutableStateFlow<String?>(null)
  val feedbackMessage: StateFlow<String?> = _feedbackMessage.asStateFlow()

  private val _searchQuery = MutableStateFlow("")
  val searchQuery: StateFlow<String> = _searchQuery.asStateFlow()

  private val _sortMode = MutableStateFlow(CommunitySortMode.LATEST)
  val sortMode: StateFlow<CommunitySortMode> = _sortMode.asStateFlow()

  val cachedAnime: StateFlow<List<AnimeSummary>> =
    catalogRepository
      .observeCachedCatalog()
      .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

  val feedItems: StateFlow<List<CommunityPostItem>> =
    combine(
      communityRepository.observeRecentComments(),
      catalogRepository.observeCachedCatalog(),
      _searchQuery,
      _sortMode,
    ) { allComments, animeList, query, sort ->
      val animeMap = animeList.associateBy { it.id }
      val repliesByParent =
        allComments.filter { !it.parentCommentId.isNullOrBlank() }.groupBy { it.parentCommentId!! }
      val trimmedQuery = query.trim().lowercase()
      val items =
        allComments
          .filter { it.parentCommentId.isNullOrBlank() }
          .map { top ->
            CommunityPostItem(
              comment = top,
              anime = animeMap[top.animeId],
              replies = repliesByParent[top.id].orEmpty().sortedBy { it.createdAt },
            )
          }
          .filter { item ->
            if (trimmedQuery.isEmpty()) true
            else {
              item.comment.content.lowercase().contains(trimmedQuery) ||
                item.comment.username.lowercase().contains(trimmedQuery) ||
                (item.anime?.title?.lowercase()?.contains(trimmedQuery) == true)
            }
          }
      when (sort) {
        CommunitySortMode.LATEST -> items.sortedByDescending { it.comment.createdAt }
        CommunitySortMode.MOST_LIKED ->
          items.sortedWith(
            compareByDescending<CommunityPostItem> { it.comment.likesCount }
              .thenByDescending { it.comment.createdAt }
          )
      }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

  fun updateSearchQuery(query: String) {
    _searchQuery.value = query
  }

  fun setSortMode(mode: CommunitySortMode) {
    _sortMode.value = mode
  }

  fun publishPost(
    userId: String,
    animeId: Long,
    content: String,
    isSpoiler: Boolean,
    episodeNumber: Int? = null,
    parentCommentId: String? = null,
  ) {
    viewModelScope.launch {
      communityRepository
        .addComment(
          userId = userId,
          animeId = animeId,
          episodeNumber = episodeNumber,
          content = content,
          isSpoiler = isSpoiler,
          parentCommentId = parentCommentId,
        )
        .onFailure { err -> _feedbackMessage.value = err.localizedMessage }
    }
  }

  fun toggleLike(userId: String, commentId: String) {
    viewModelScope.launch { communityRepository.toggleLike(userId, commentId) }
  }

  fun deleteComment(userId: String, commentId: String) {
    viewModelScope.launch {
      communityRepository
        .deleteComment(userId, commentId)
        .onFailure { err -> _feedbackMessage.value = err.localizedMessage }
    }
  }

  fun reportComment(userId: String, commentId: String, reason: String) {
    viewModelScope.launch {
      communityRepository
        .reportComment(userId, commentId, reason)
        .onSuccess { _feedbackMessage.value = "Report submitted" }
        .onFailure { err -> _feedbackMessage.value = err.localizedMessage }
    }
  }

  fun clearFeedback() {
    _feedbackMessage.value = null
  }
}
