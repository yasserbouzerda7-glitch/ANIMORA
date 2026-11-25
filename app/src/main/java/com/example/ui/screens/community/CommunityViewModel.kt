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

  val cachedAnime: StateFlow<List<AnimeSummary>> =
    catalogRepository
      .observeCachedCatalog()
      .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

  val feedItems: StateFlow<List<CommunityPostItem>> =
    combine(
      communityRepository.observeRecentComments(),
      catalogRepository.observeCachedCatalog(),
    ) { allComments, animeList ->
      val animeMap = animeList.associateBy { it.id }
      val repliesByParent =
        allComments.filter { !it.parentCommentId.isNullOrBlank() }.groupBy { it.parentCommentId!! }
      allComments
        .filter { it.parentCommentId.isNullOrBlank() }
        .map { top ->
          CommunityPostItem(
            comment = top,
            anime = animeMap[top.animeId],
            replies = repliesByParent[top.id].orEmpty().sortedBy { it.createdAt },
          )
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

  fun publishPost(
    userId: String,
    animeId: Long,
    content: String,
    isSpoiler: Boolean,
    parentCommentId: String? = null,
  ) {
    viewModelScope.launch {
      communityRepository
        .addComment(
          userId = userId,
          animeId = animeId,
          episodeNumber = null,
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
