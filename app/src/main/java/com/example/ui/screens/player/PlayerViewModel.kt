package com.example.ui.screens.player

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.local.EpisodeEntity
import com.example.data.local.SessionPreferences
import com.example.data.local.SourceType
import com.example.data.local.VideoSourceEntity
import com.example.data.repository.AnimeCatalogRepository
import com.example.data.repository.StreamingSourceRepository
import com.example.data.repository.UserRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class EpisodeTarget(
  val animeId: Long,
  val seasonNumber: Int,
  val episodeNumber: Int,
)

class PlayerViewModel(
  initialAnimeId: Long,
  initialSeason: Int,
  initialEpisode: Int,
  private val catalogRepository: AnimeCatalogRepository,
  private val streamingSourceRepository: StreamingSourceRepository,
  private val userRepository: UserRepository,
  sessionPreferences: SessionPreferences,
) : ViewModel() {

  private val _target =
    MutableStateFlow(EpisodeTarget(initialAnimeId, initialSeason, initialEpisode))
  val target: StateFlow<EpisodeTarget> = _target.asStateFlow()

  private val _selectedSourceId = MutableStateFlow<String?>(null)
  val selectedSourceId: StateFlow<String?> = _selectedSourceId.asStateFlow()

  private val _initialPositionMs = MutableStateFlow(0L)
  val initialPositionMs: StateFlow<Long> = _initialPositionMs.asStateFlow()

  val defaultSpeed: StateFlow<Float> =
    sessionPreferences.defaultPlaybackSpeed.stateIn(
      viewModelScope,
      SharingStarted.WhileSubscribed(5000L),
      1.0f,
    )

  val preferredSubtitleLang: StateFlow<String> =
    sessionPreferences.preferredSubtitleLang.stateIn(
      viewModelScope,
      SharingStarted.WhileSubscribed(5000L),
      "AR",
    )

  val autoPlayNext: StateFlow<Boolean> =
    sessionPreferences.autoPlayNext.stateIn(
      viewModelScope,
      SharingStarted.WhileSubscribed(5000L),
      true,
    )

  val episodes: StateFlow<List<EpisodeEntity>> =
    catalogRepository
      .observeEpisodes(initialAnimeId)
      .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

  @OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
  val sources: StateFlow<List<VideoSourceEntity>> =
    _target
      .flatMapLatest { t ->
        streamingSourceRepository.observePlayableSources(
          t.animeId,
          t.seasonNumber,
          t.episodeNumber,
        )
      }
      .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

  fun selectEpisode(seasonNumber: Int, episodeNumber: Int, userId: String?) {
    _selectedSourceId.value = null
    _target.value = EpisodeTarget(_target.value.animeId, seasonNumber, episodeNumber)
    loadSavedPosition(userId)
  }

  fun selectSource(sourceId: String) {
    _selectedSourceId.value = sourceId
  }

  fun loadSavedPosition(userId: String?) {
    if (userId.isNullOrBlank()) {
      _initialPositionMs.value = 0L
      return
    }
    val t = _target.value
    viewModelScope.launch {
      _initialPositionMs.value =
        userRepository.getSavedPositionMs(userId, t.animeId, t.seasonNumber, t.episodeNumber)
    }
  }

  fun saveProgress(
    userId: String?,
    positionMs: Long,
    durationMs: Long,
    markCompleted: Boolean = false,
  ) {
    if (userId.isNullOrBlank()) return
    val t = _target.value
    viewModelScope.launch {
      userRepository.saveWatchProgress(
        userId = userId,
        animeId = t.animeId,
        seasonNumber = t.seasonNumber,
        episodeNumber = t.episodeNumber,
        positionMs = positionMs,
        durationMs = durationMs,
        markCompleted = markCompleted,
      )
    }
  }

  fun resolveActiveSource(available: List<VideoSourceEntity>, selectedId: String?): VideoSourceEntity? {
    if (available.isEmpty()) return null
    return available.firstOrNull { it.id == selectedId }
      ?: available.firstOrNull { it.isPrimary }
      ?: available.first()
  }

  fun sourceTypeOf(source: VideoSourceEntity): SourceType =
    SourceType.entries.firstOrNull { it.name == source.sourceType } ?: SourceType.DIRECT_MP4
}
