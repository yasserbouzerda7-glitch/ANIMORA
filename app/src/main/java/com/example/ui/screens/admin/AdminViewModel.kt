package com.example.ui.screens.admin

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.local.AnimeEntity
import com.example.data.local.AppSettingsEntity
import com.example.data.local.CommentEntity
import com.example.data.local.EpisodeEntity
import com.example.data.local.ProfileEntity
import com.example.data.local.ReportEntity
import com.example.data.local.ReportStatus
import com.example.data.local.SourceStatus
import com.example.data.local.SourceType
import com.example.data.local.UserRole
import com.example.data.local.VideoSourceEntity
import com.example.data.model.AnimeSummary
import com.example.data.repository.AdminRepository
import com.example.data.repository.AdminStats
import com.example.data.repository.AnimeCatalogRepository
import com.example.data.repository.StreamingSourceRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class AdminViewModel(
  private val adminRepository: AdminRepository,
  private val streamingSourceRepository: StreamingSourceRepository,
  catalogRepository: AnimeCatalogRepository,
) : ViewModel() {

  private val _stats = MutableStateFlow<AdminStats?>(null)
  val stats: StateFlow<AdminStats?> = _stats.asStateFlow()

  private val _feedback = MutableStateFlow<String?>(null)
  val feedback: StateFlow<String?> = _feedback.asStateFlow()

  val allSources: StateFlow<List<VideoSourceEntity>> =
    streamingSourceRepository
      .observeAllSources()
      .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

  val cachedAnime: StateFlow<List<AnimeSummary>> =
    catalogRepository
      .observeCachedCatalog()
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

  fun refreshStats(adminUserId: String) {
    viewModelScope.launch {
      adminRepository
        .loadStats(adminUserId)
        .onSuccess { _stats.value = it }
        .onFailure { _feedback.value = it.localizedMessage }
    }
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
        )
        .onSuccess {
          _feedback.value = "Source saved"
          refreshStats(adminUserId)
        }
        .onFailure { _feedback.value = it.localizedMessage }
    }
  }

  fun setPrimarySource(adminUserId: String, source: VideoSourceEntity) {
    viewModelScope.launch {
      streamingSourceRepository
        .setPrimarySource(adminUserId, source)
        .onSuccess { _feedback.value = "Primary source updated" }
        .onFailure { _feedback.value = it.localizedMessage }
    }
  }

  fun deleteSource(adminUserId: String, sourceId: String) {
    viewModelScope.launch {
      streamingSourceRepository
        .deleteSource(adminUserId, sourceId)
        .onSuccess {
          _feedback.value = "Source deleted"
          refreshStats(adminUserId)
        }
        .onFailure { _feedback.value = it.localizedMessage }
    }
  }

  fun toggleFeatured(adminUserId: String, animeId: Long, featured: Boolean) {
    viewModelScope.launch {
      adminRepository
        .setFeaturedAnime(adminUserId, animeId, featured)
        .onSuccess { _feedback.value = "Featured status updated" }
        .onFailure { _feedback.value = it.localizedMessage }
    }
  }

  fun upsertCustomAnime(
    adminUserId: String,
    id: Long,
    title: String,
    nativeTitle: String,
    synopsis: String,
    format: String,
    genresCsv: String,
    year: Int?,
    coverUrl: String?,
  ) {
    viewModelScope.launch {
      val entity =
        AnimeEntity(
          id = id,
          titleRomaji = title.trim(),
          titleEnglish = title.trim(),
          titleNative = nativeTitle.trim().ifBlank { null },
          synopsis = synopsis.trim(),
          format = format,
          genresCsv = genresCsv,
          seasonYear = year,
          coverImageUrl = coverUrl?.takeIf { it.isNotBlank() },
          bannerImageUrl = coverUrl?.takeIf { it.isNotBlank() },
        )
      adminRepository
        .upsertAnime(adminUserId, entity)
        .onSuccess {
          _feedback.value = "Anime saved"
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
        )
      adminRepository
        .upsertEpisode(adminUserId, entity)
        .onSuccess { _feedback.value = "Episode saved" }
        .onFailure { _feedback.value = it.localizedMessage }
    }
  }

  fun updateUserRole(adminUserId: String, targetUserId: String, role: UserRole) {
    viewModelScope.launch {
      adminRepository
        .updateUserRole(adminUserId, targetUserId, role)
        .onSuccess { _feedback.value = "User role updated" }
        .onFailure { _feedback.value = it.localizedMessage }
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
          _feedback.value = "Report updated"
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
          _feedback.value = "Comment removed"
          refreshStats(adminUserId)
        }
        .onFailure { _feedback.value = it.localizedMessage }
    }
  }

  fun updateSetting(adminUserId: String, key: String, value: String) {
    viewModelScope.launch {
      adminRepository
        .updateAppSetting(adminUserId, key, value)
        .onSuccess { _feedback.value = "Setting saved" }
        .onFailure { _feedback.value = it.localizedMessage }
    }
  }

  fun clearFeedback() {
    _feedback.value = null
  }
}
