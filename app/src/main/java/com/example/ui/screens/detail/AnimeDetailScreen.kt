package com.example.ui.screens.detail

import android.content.Intent
import android.net.Uri
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.Reply
import androidx.compose.material.icons.automirrored.rounded.Sort
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.BookmarkBorder
import androidx.compose.material.icons.rounded.BugReport
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Clear
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.DownloadDone
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.Flag
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.NotificationsNone
import androidx.compose.material.icons.rounded.OndemandVideo
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.ThumbUp
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.example.core.i18n.LocalAnimoraStrings
import com.example.core.provider.anivexa.ANIVEXA_PROVIDERS
import com.example.core.provider.anivexa.AnivexaErrorCategory
import com.example.core.provider.anivexa.AnivexaNormalizedEpisode
import com.example.core.provider.anivexa.AnivexaProviderState
import com.example.core.provider.anivexa.anivexaProviderDisplayName
import com.example.core.security.UrlSafetyValidator
import com.example.data.local.CommentEntity
import com.example.data.local.DownloadEntity
import com.example.data.local.DownloadStatus
import com.example.data.local.EpisodeEntity
import com.example.data.local.SourceHealthState
import com.example.data.local.SourceHealthStatusEntity
import com.example.data.local.SourceStatus
import com.example.data.local.SourceType
import com.example.data.local.VideoSourceEntity
import com.example.data.local.WatchProgressEntity
import com.example.data.local.WatchlistStatus
import com.example.data.repository.EpisodeReportReasons
import com.example.ui.components.AnimePosterCard
import com.example.ui.components.DetailSkeleton
import com.example.ui.components.ErrorRetryCard
import androidx.compose.foundation.border
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ChatBubbleOutline
import androidx.compose.material.icons.rounded.CollectionsBookmark
import androidx.compose.material.icons.rounded.EmojiEvents
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.data.model.CharacterInfo
import com.example.ui.components.CharacterDetailSheet
import com.example.ui.components.StatsDonutChart
import com.example.ui.components.StatsDonutSegment
import com.example.ui.components.deterministicCharacterBaseHearts
import com.example.ui.components.formatCompactStatCount
import com.example.ui.theme.SunsetAmberPlay
import com.example.ui.theme.SunsetBorder
import com.example.ui.theme.SunsetCanvas
import com.example.ui.theme.SunsetCardElevated
import com.example.ui.theme.SunsetCardSurface
import com.example.ui.theme.SunsetCrimson
import com.example.ui.theme.SunsetCrimsonBright
import com.example.ui.theme.SunsetDeepSurface
import com.example.ui.theme.SunsetPlumTab
import com.example.ui.theme.SunsetRoseTextSecondary
import com.example.ui.theme.SunsetSkyAction
import com.example.ui.theme.SunsetTeal
import com.example.ui.theme.AmberGold
import com.example.ui.theme.AnimoraBrandVioletDark
import com.example.ui.theme.CrimsonError
import com.example.ui.theme.ElectricBlue
import com.example.ui.theme.ElectricBlueDark
import com.example.ui.theme.EmeraldSuccess
import com.example.ui.theme.ObsidianBlack
import com.example.ui.theme.RoyalViolet
import com.example.ui.theme.TextPrimary
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch

@OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)
@Composable
fun AnimeDetailScreen(
  viewModel: AnimeDetailViewModel,
  currentUserId: String?,
  isAdmin: Boolean,
  onBack: () -> Unit,
  onWatchEpisode: (Long, Int, Int) -> Unit,
  onOpenRelatedAnime: (Long) -> Unit,
  onOpenUserProfile: (String) -> Unit,
  onRequireAuth: () -> Unit,
  onWatchEpisodeWithProvider: ((Long, Int, Int, String?, String?, String?) -> Unit)? = null,
) {
  val strings = LocalAnimoraStrings.current
  val uiState by viewModel.uiState.collectAsStateWithLifecycle()
  val managedSeasons by viewModel.managedSeasons.collectAsStateWithLifecycle()
  val episodes by viewModel.episodes.collectAsStateWithLifecycle()
  val sources by viewModel.sources.collectAsStateWithLifecycle()
  val sourceHealthStatuses by viewModel.sourceHealthStatuses.collectAsStateWithLifecycle()
  val downloads by viewModel.downloads.collectAsStateWithLifecycle()
  val isFavorite by viewModel.isFavorite.collectAsStateWithLifecycle()
  val isFollowed by viewModel.isFollowed.collectAsStateWithLifecycle()
  val watchlistStatus by viewModel.watchlistStatus.collectAsStateWithLifecycle()
  val userRating by viewModel.userRating.collectAsStateWithLifecycle()
  val progressList by viewModel.episodeProgress.collectAsStateWithLifecycle()
  val comments by viewModel.comments.collectAsStateWithLifecycle()
  val favoriteCharacterIds by viewModel.favoriteCharacterIds.collectAsStateWithLifecycle()
  val alwaysWarnMature18 by viewModel.alwaysWarnMature18.collectAsStateWithLifecycle()
  val blockedUsers by viewModel.blockedUsers.collectAsStateWithLifecycle()

  val context = LocalContext.current
  val scope = androidx.compose.runtime.rememberCoroutineScope()
  val snackbarHostState = remember { SnackbarHostState() }
  var showRatingDialog by remember { mutableStateOf(false) }
  var showWatchlistMenu by remember { mutableStateOf(false) }
  var showBottomWatchlistMenu by remember { mutableStateOf(false) }
  var reportingComment by remember { mutableStateOf<CommentEntity?>(null) }
  var reportingEpisode by remember { mutableStateOf<EpisodeEntity?>(null) }
  var sourceSheetEpisode by remember { mutableStateOf<EpisodeEntity?>(null) }
  var selectedCharacterSheet by remember { mutableStateOf<CharacterInfo?>(null) }
  var showAllCharactersDialog by remember { mutableStateOf(false) }
  var selectedDetailTab by remember { mutableIntStateOf(0) }
  var replyingToComment by remember { mutableStateOf<CommentEntity?>(null) }
  var replyInput by remember { mutableStateOf("") }
  var commentInput by remember { mutableStateOf("") }
  var isSpoilerInput by remember { mutableStateOf(false) }
  var preferLocalCatalog by remember(uiState.selectedAnivexaProviderKey) { mutableStateOf(false) }
  var showAnivexaTechDetails by remember { mutableStateOf(false) }

  fun launchPlayer(
    animeId: Long,
    seasonNumber: Int,
    episodeNumber: Int,
    providerKey: String?,
    track: String?,
    providerEpisodeId: String?,
  ) {
    if (onWatchEpisodeWithProvider != null) {
      onWatchEpisodeWithProvider(animeId, seasonNumber, episodeNumber, providerKey, track, providerEpisodeId)
    } else {
      onWatchEpisode(animeId, seasonNumber, episodeNumber)
    }
  }

  LaunchedEffect(uiState.feedbackMessage) {
    uiState.feedbackMessage?.let {
      snackbarHostState.showSnackbar(it)
      viewModel.clearFeedback()
    }
  }

  val precomputedProgressMap =
    remember(progressList) { progressList.associateBy { "${it.seasonNumber}_${it.episodeNumber}" } }
  val precomputedLastWatchedEp =
    remember(progressList) { progressList.maxByOrNull { it.updatedAt } }
  val visibleComments =
    remember(comments, blockedUsers) {
      comments.filter { c -> c.username !in blockedUsers && c.userId !in blockedUsers }
    }
  val listState =
    rememberLazyListState(
      initialFirstVisibleItemIndex = uiState.savedScrollIndex,
      initialFirstVisibleItemScrollOffset = uiState.savedScrollOffset,
    )
  LaunchedEffect(listState) {
    snapshotFlow { listState.firstVisibleItemIndex to listState.firstVisibleItemScrollOffset }
      .distinctUntilChanged()
      .collect { (idx, offset) -> viewModel.saveScrollPosition(idx, offset) }
  }

  Scaffold(
    snackbarHost = { SnackbarHost(snackbarHostState) },
    containerColor = MaterialTheme.colorScheme.background,
    bottomBar = {
      val detail = uiState.detail
      if (detail != null) {
        val summary = detail.summary
        val targetEpisodeNum = precomputedLastWatchedEp?.episodeNumber ?: 1
        val targetSeasonNum = precomputedLastWatchedEp?.seasonNumber ?: uiState.selectedSeason
        Surface(
          color = SunsetDeepSurface,
          border = BorderStroke(1.dp, SunsetBorder),
          shadowElevation = 12.dp,
          modifier = Modifier.fillMaxWidth(),
        ) {
          Row(
            modifier =
              Modifier.fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
          ) {
            // Sticky Last Watched Banner
            Surface(
              onClick = {
                launchPlayer(
                  animeId = summary.id,
                  seasonNumber = targetSeasonNum,
                  episodeNumber = targetEpisodeNum,
                  providerKey =
                    if (uiState.isAnimeDocSelected) com.example.core.provider.animedoc.AnimeDocVideoProvider.PROVIDER_ID
                    else uiState.selectedAnivexaProviderKey,
                  track = null,
                  providerEpisodeId = null,
                )
              },
              shape = RoundedCornerShape(12.dp),
              color = SunsetCanvas,
              border = BorderStroke(1.dp, SunsetBorder),
              modifier = Modifier.weight(1f).height(46.dp),
            ) {
              Row(
                modifier = Modifier.fillMaxSize().padding(horizontal = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
              ) {
                Icon(
                  Icons.Rounded.PlayArrow,
                  contentDescription = null,
                  tint = TextPrimary,
                  modifier = Modifier.size(18.dp),
                )
                Text(
                  text = "اخر المشاهدات • $targetEpisodeNum",
                  style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                  color = TextPrimary,
                  maxLines = 1,
                )
              }
            }

            // Amber Play Button (primary detail_watch_button)
            Surface(
              onClick = {
                launchPlayer(
                  animeId = summary.id,
                  seasonNumber = targetSeasonNum,
                  episodeNumber = targetEpisodeNum,
                  providerKey =
                    if (uiState.isAnimeDocSelected) com.example.core.provider.animedoc.AnimeDocVideoProvider.PROVIDER_ID
                    else uiState.selectedAnivexaProviderKey,
                  track = null,
                  providerEpisodeId = null,
                )
              },
              shape = RoundedCornerShape(12.dp),
              color = SunsetAmberPlay,
              modifier = Modifier.size(width = 52.dp, height = 46.dp).testTag("detail_watch_button"),
            ) {
              Box(contentAlignment = Alignment.Center) {
                Icon(
                  Icons.Rounded.PlayArrow,
                  contentDescription = strings.watchNow,
                  tint = Color.White,
                  modifier = Modifier.size(26.dp),
                )
              }
            }

            // + My List button
            Box {
              Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier =
                  Modifier.clip(RoundedCornerShape(10.dp))
                    .clickable {
                      if (currentUserId == null) onRequireAuth()
                      else showBottomWatchlistMenu = true
                    }
                    .padding(horizontal = 6.dp, vertical = 2.dp),
              ) {
                Icon(
                  imageVector = if (watchlistStatus != null) Icons.Rounded.CheckCircle else Icons.Rounded.Add,
                  contentDescription = "قائمتي",
                  tint = if (watchlistStatus != null) EmeraldSuccess else TextPrimary,
                  modifier = Modifier.size(20.dp),
                )
                Text(
                  text = "قائمتي",
                  style = MaterialTheme.typography.labelSmall,
                  color = TextPrimary,
                  maxLines = 1,
                )
              }
              DropdownMenu(
                expanded = showBottomWatchlistMenu,
                onDismissRequest = { showBottomWatchlistMenu = false },
              ) {
                WatchlistStatus.entries.forEach { st ->
                  DropdownMenuItem(
                    text = { Text(st.name.replace("_", " ")) },
                    onClick = {
                      showBottomWatchlistMenu = false
                      currentUserId?.let { viewModel.setWatchlistStatus(it, st) }
                    },
                  )
                }
              }
            }

            // Collection / Group shortcut
            Column(
              horizontalAlignment = Alignment.CenterHorizontally,
              modifier =
                Modifier.clip(RoundedCornerShape(10.dp))
                  .clickable {
                    if (currentUserId == null) onRequireAuth()
                    else viewModel.toggleFavorite(currentUserId)
                  }
                  .padding(horizontal = 6.dp, vertical = 2.dp),
            ) {
              Icon(
                Icons.Rounded.CollectionsBookmark,
                contentDescription = "مجموعة",
                tint = if (isFavorite) SunsetCrimson else TextPrimary,
                modifier = Modifier.size(20.dp),
              )
              Text(
                text = "مجموعة",
                style = MaterialTheme.typography.labelSmall,
                color = TextPrimary,
                maxLines = 1,
              )
            }
          }
        }
      }
    },
  ) { innerPadding ->
    when {
      uiState.isLoading && uiState.detail == null -> DetailSkeleton(modifier = Modifier.padding(innerPadding))
      uiState.errorMessage != null && uiState.detail == null -> {
        Column(modifier = Modifier.fillMaxSize().padding(innerPadding).padding(16.dp)) {
          IconButton(onClick = onBack) {
            Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = null)
          }
          ErrorRetryCard(
            message = uiState.errorMessage ?: strings.errorGeneric,
            onRetry = { viewModel.loadDetail(forceRefresh = true) },
          )
        }
      }
      uiState.detail != null -> {
        val detail = uiState.detail!!
        val summary = detail.summary
        val managedSeasonByNum =
          remember(managedSeasons) { managedSeasons.associateBy { it.seasonNumber } }
        val availableSeasons =
          remember(episodes, managedSeasons, uiState.isAnimeDocSelected, uiState.animeDocEpisodes) {
            val base = episodes.map { it.seasonNumber } + managedSeasons.map { it.seasonNumber }
            val withDoc =
              if (uiState.isAnimeDocSelected) base + uiState.animeDocEpisodes.map { it.seasonNumber }
              else base
            withDoc.distinct().ifEmpty { listOf(1) }.sorted()
          }
        val seasonFiltered =
          remember(episodes, uiState.selectedSeason) {
            episodes.filter { it.seasonNumber == uiState.selectedSeason }
          }
        val roomEpisodesByNumber =
          remember(seasonFiltered) { seasonFiltered.associateBy { it.episodeNumber } }

        val showAnimeDocList =
          remember(uiState.isAnimeDocSelected, uiState.animeDocEpisodes, preferLocalCatalog) {
            !preferLocalCatalog && uiState.isAnimeDocSelected && uiState.animeDocEpisodes.isNotEmpty()
          }

        val showAnivexaList =
          remember(
            showAnimeDocList,
            uiState.selectedAnivexaProviderKey,
            uiState.anivexaEpisodes,
            seasonFiltered,
            preferLocalCatalog,
          ) {
            !preferLocalCatalog &&
              !showAnimeDocList &&
              (uiState.anivexaEpisodes.isNotEmpty() ||
                (uiState.selectedAnivexaProviderKey != null && seasonFiltered.isEmpty()))
          }

        val baseEpisodes =
          remember(
            showAnimeDocList,
            showAnivexaList,
            uiState.animeDocEpisodes,
            uiState.anivexaEpisodes,
            seasonFiltered,
            roomEpisodesByNumber,
            summary.id,
            uiState.selectedSeason,
          ) {
            if (showAnimeDocList) {
              val seasonDocs =
                uiState.animeDocEpisodes
                  .filter { it.seasonNumber == uiState.selectedSeason }
                  .ifEmpty { uiState.animeDocEpisodes }
              seasonDocs.distinctBy { it.seasonNumber to it.episodeNumber }.map { docEp ->
                val matchedRoom = roomEpisodesByNumber[docEp.episodeNumber]
                val numLabel =
                  if (docEp.episodeNumber == 0) "تمهيدية (0)"
                  else "${strings.episodeNumberLabel} ${docEp.episodeNumber}"
                DisplayEpisodeItem(
                  id = "animedoc_${summary.id}_s${docEp.seasonNumber}_e${docEp.episodeNumber}",
                  animeId = summary.id,
                  seasonNumber = docEp.seasonNumber,
                  episodeNumber = docEp.episodeNumber,
                  episodeNumberLabel = numLabel,
                  title = docEp.title ?: matchedRoom?.title,
                  thumbnailUrl = matchedRoom?.thumbnailUrl,
                  airDate = matchedRoom?.airDate,
                  isSubbed = true,
                  isDubbed = false,
                  roomEpisode = matchedRoom,
                  anivexaEpisode = null,
                  isAnimeDoc = true,
                  isAnimeDocVipLocked = docEp.isVipLocked,
                )
              }
            } else if (showAnivexaList && uiState.anivexaEpisodes.isNotEmpty()) {
              uiState.anivexaEpisodes.mapIndexed { idx, aep ->
                val epNum = aep.episodeNumber ?: 0
                val matchedRoom = roomEpisodesByNumber[epNum]
                val numLabel =
                  when {
                    epNum == 0 -> "تمهيدية (0)"
                    aep.isSpecialOrNonInteger && !aep.rawNumberLabel.isNullOrBlank() ->
                      "خاصة (${aep.rawNumberLabel})"
                    aep.isSpecialOrNonInteger -> "خاصة"
                    else -> "${strings.episodeNumberLabel} $epNum"
                  }
                DisplayEpisodeItem(
                  id = "anivexa_${aep.providerKey}_${aep.providerEpisodeId}_$idx",
                  animeId = summary.id,
                  seasonNumber = uiState.selectedSeason,
                  episodeNumber = epNum,
                  episodeNumberLabel = numLabel,
                  title = aep.title ?: matchedRoom?.title,
                  thumbnailUrl = matchedRoom?.thumbnailUrl,
                  airDate = matchedRoom?.airDate,
                  isSubbed = aep.isSubbed,
                  isDubbed = aep.isDubbed,
                  roomEpisode = matchedRoom,
                  anivexaEpisode = aep,
                )
              }
            } else {
              seasonFiltered.map { ep ->
                DisplayEpisodeItem(
                  id = ep.id,
                  animeId = ep.animeId,
                  seasonNumber = ep.seasonNumber,
                  episodeNumber = ep.episodeNumber,
                  episodeNumberLabel =
                    if (ep.episodeNumber == 0) "تمهيدية (0)"
                    else "${strings.episodeNumberLabel} ${ep.episodeNumber}",
                  title = ep.title,
                  thumbnailUrl = ep.thumbnailUrl,
                  airDate = ep.airDate,
                  isSubbed = null,
                  isDubbed = null,
                  roomEpisode = ep,
                  anivexaEpisode = null,
                )
              }
            }
          }

        val progressMap =
          remember(progressList) {
            progressList.associateBy { "${it.seasonNumber}_${it.episodeNumber}" }
          }
        val downloadMap =
          remember(downloads) {
            downloads.associateBy { "${it.seasonNumber}_${it.episodeNumber}" }
          }
        val activeSources =
          remember(sources) {
            sources.filter { src ->
              val st = SourceStatus.entries.firstOrNull { it.name == src.status }
              st?.isPlayable() == true
            }
          }
        val sourcesByEpisodeKey =
          remember(sources) {
            sources.groupBy { "${it.seasonNumber}_${it.episodeNumber}" }
          }
        val activeSourcesByEpisodeKey =
          remember(activeSources) {
            activeSources.groupBy { "${it.seasonNumber}_${it.episodeNumber}" }
          }
        val downloadableEpisodeKeys =
          remember(activeSources) {
            activeSources
              .filter { it.sourceType == SourceType.DIRECT_MP4.name }
              .map { "${it.seasonNumber}_${it.episodeNumber}" }
              .toSet()
          }
        val hasSubOrDubFilterOptions =
          remember(activeSources, baseEpisodes) {
            activeSources.any { src ->
              src.language.uppercase() in setOf("AR", "EN", "DUB") ||
                src.sourceName.contains("دبلج", ignoreCase = true) ||
                src.sourceName.contains("dub", ignoreCase = true)
            } || baseEpisodes.any { it.isDubbed == true }
          }

        val filteredEpisodes =
          remember(
            baseEpisodes,
            uiState.episodeSearchQuery,
            uiState.episodeAvailabilityFilter,
            uiState.episodeAudioFilter,
            uiState.episodeSortDescending,
            progressMap,
            activeSourcesByEpisodeKey,
          ) {
            val q = uiState.episodeSearchQuery.trim().lowercase()
            val list =
              baseEpisodes.filter { ep ->
                val epKey = "${ep.seasonNumber}_${ep.episodeNumber}"
                val epActiveSources = activeSourcesByEpisodeKey[epKey].orEmpty()
                val matchesQuery =
                  q.isBlank() ||
                    ep.episodeNumber.toString() == q ||
                    ep.episodeNumberLabel.lowercase().contains(q) ||
                    "ep ${ep.episodeNumber}".contains(q) ||
                    "حلقة ${ep.episodeNumber}".contains(q) ||
                    (ep.title?.lowercase()?.contains(q) == true)
                val matchesAvailability =
                  when (uiState.episodeAvailabilityFilter) {
                    EpisodeAvailabilityFilter.ALL -> true
                    EpisodeAvailabilityFilter.UNWATCHED -> progressMap[epKey]?.completed != true
                    EpisodeAvailabilityFilter.WITH_SOURCES ->
                      epActiveSources.isNotEmpty() || ep.anivexaEpisode != null || (ep.isAnimeDoc && !ep.isAnimeDocVipLocked)
                  }
                val matchesAudio =
                  when (uiState.episodeAudioFilter) {
                    EpisodeAudioFilter.ALL -> true
                    EpisodeAudioFilter.SUB ->
                      ep.isSubbed == true ||
                        epActiveSources.any {
                          it.subtitleLanguage.isNotBlank() &&
                            !it.subtitleLanguage.equals("OFF", ignoreCase = true) &&
                            !it.subtitleLanguage.equals("NONE", ignoreCase = true)
                        }
                    EpisodeAudioFilter.DUB ->
                      ep.isDubbed == true ||
                        epActiveSources.any {
                          it.language.uppercase() in setOf("AR", "EN", "DUB") ||
                            it.sourceName.contains("دبلج", ignoreCase = true) ||
                            it.sourceName.contains("dub", ignoreCase = true)
                        }
                  }
                matchesQuery && matchesAvailability && matchesAudio
              }
            if (uiState.episodeSortDescending) {
              list.sortedWith(compareByDescending<DisplayEpisodeItem> { it.episodeNumber }.thenByDescending { it.episodeNumberLabel })
            } else {
              list.sortedWith(compareBy<DisplayEpisodeItem> { it.episodeNumber }.thenBy { it.episodeNumberLabel })
            }
          }

        val nextToWatchEpisode =
          remember(baseEpisodes, progressMap) {
            baseEpisodes
              .sortedBy { it.episodeNumber }
              .firstOrNull { ep ->
                progressMap["${ep.seasonNumber}_${ep.episodeNumber}"]?.completed != true
              } ?: baseEpisodes.minByOrNull { it.episodeNumber }
          }
        val topComments =
          remember(visibleComments) { visibleComments.filter { it.parentCommentId.isNullOrBlank() } }
        val repliesByParent =
          remember(visibleComments) {
            visibleComments.filter { !it.parentCommentId.isNullOrBlank() }.groupBy { it.parentCommentId!! }
          }

        val isMature18 =
          remember(summary.genres, summary.synopsis) {
            summary.genres.any {
              it.equals("Hentai", ignoreCase = true) ||
                it.equals("Ecchi", ignoreCase = true) ||
                it.equals("Horror", ignoreCase = true) ||
                it.equals("Psychological", ignoreCase = true)
            } || summary.synopsis.contains("violence", ignoreCase = true)
          }

        LazyColumn(
          state = listState,
          modifier = Modifier.fillMaxSize().padding(innerPadding).testTag("anime_detail_lazy_column"),
          contentPadding = PaddingValues(bottom = 28.dp),
          verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
          if (uiState.isRefreshing) {
            item(key = "detail_refresh_bar", contentType = "progress_bar") {
              LinearProgressIndicator(
                modifier = Modifier.fillMaxWidth().height(3.dp),
                color = MaterialTheme.colorScheme.primary,
                trackColor = MaterialTheme.colorScheme.surfaceVariant,
              )
            }
          }
          if (uiState.isOfflineFallback) {
            item(key = "detail_offline_notice") {
              Surface(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
                shape = RoundedCornerShape(12.dp),
                color = AmberGold.copy(alpha = 0.14f),
                border = BorderStroke(1.dp, AmberGold.copy(alpha = 0.4f)),
              ) {
                Row(
                  modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                  verticalAlignment = Alignment.CenterVertically,
                  horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                  Text(
                    text = strings.offlineBanner,
                    style = MaterialTheme.typography.bodySmall,
                    color = AmberGold,
                    modifier = Modifier.weight(1f),
                  )
                  TextButton(onClick = { viewModel.loadDetail(forceRefresh = true) }) {
                    Text(strings.retryButton, color = AmberGold)
                  }
                }
              }
            }
          }

          // Hero Section matching Screenshot_20261205-182003 (Blurred banner, top bar, poster w/ +17 badge, MAL & star scores)
          item(key = "detail_hero_banner", contentType = "hero_banner") {
            Box(modifier = Modifier.fillMaxWidth()) {
              val bannerUrl = summary.bannerImageUrl ?: summary.coverImageUrl
              val bannerRequest =
                remember(bannerUrl) {
                  ImageRequest.Builder(context)
                    .data(bannerUrl)
                    .size(1080, 720)
                    .crossfade(140)
                    .build()
                }
              AsyncImage(
                model = bannerRequest,
                contentDescription = summary.title,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxWidth().height(310.dp),
              )
              Box(
                modifier =
                  Modifier.fillMaxWidth()
                    .height(310.dp)
                    .background(
                      Brush.verticalGradient(
                        listOf(
                          Color(0x99120509),
                          Color(0xBB16070B),
                          SunsetCanvas,
                        )
                      )
                    )
              )

              Column(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
              ) {
                // Top Back, Favorite & Share row
                Row(
                  modifier = Modifier.fillMaxWidth(),
                  horizontalArrangement = Arrangement.SpaceBetween,
                  verticalAlignment = Alignment.CenterVertically,
                ) {
                  IconButton(
                    onClick = onBack,
                    modifier =
                      Modifier.size(44.dp)
                        .clip(CircleShape)
                        .background(Color(0x99120509))
                        .testTag("detail_back_button"),
                  ) {
                    Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back", tint = TextPrimary)
                  }
                  Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    IconButton(
                      onClick = {
                        if (currentUserId == null) onRequireAuth()
                        else viewModel.toggleFavorite(currentUserId)
                      },
                      modifier =
                        Modifier.size(44.dp)
                          .clip(CircleShape)
                          .background(Color(0x99120509)),
                    ) {
                      Icon(
                        imageVector = if (isFavorite) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                        contentDescription = strings.addToFavorites,
                        tint = if (isFavorite) SunsetCrimson else TextPrimary,
                      )
                    }
                    IconButton(
                      onClick = {
                        val sendIntent =
                          Intent(Intent.ACTION_SEND).apply {
                            type = "text/plain"
                            putExtra(
                              Intent.EXTRA_TEXT,
                              "${summary.title} (${summary.seasonYear ?: ""}) — ANIMORA",
                            )
                          }
                        context.startActivity(Intent.createChooser(sendIntent, strings.shareAnime))
                      },
                      modifier =
                        Modifier.size(44.dp)
                          .clip(CircleShape)
                          .background(Color(0x99120509))
                          .testTag("detail_share_button"),
                    ) {
                      Icon(Icons.Rounded.Share, contentDescription = strings.shareAnime, tint = TextPrimary)
                    }
                  }
                }

                // Poster + Metadata Column matching Screenshot_20261205-182003
                Row(
                  modifier = Modifier.fillMaxWidth(),
                  horizontalArrangement = Arrangement.spacedBy(14.dp),
                  verticalAlignment = Alignment.Top,
                ) {
                  Box(modifier = Modifier.width(124.dp).height(180.dp)) {
                    val posterRequest =
                      remember(summary.coverImageUrl) {
                        ImageRequest.Builder(context)
                          .data(summary.coverImageUrl)
                          .size(360, 520)
                          .crossfade(140)
                          .build()
                      }
                    AsyncImage(
                      model = posterRequest,
                      contentDescription = summary.title,
                      contentScale = ContentScale.Crop,
                      modifier =
                        Modifier.fillMaxSize()
                          .clip(RoundedCornerShape(14.dp))
                          .background(SunsetCardSurface),
                    )
                    if (isMature18) {
                      Surface(
                        color = SunsetCrimson,
                        shape = RoundedCornerShape(6.dp),
                        modifier = Modifier.align(Alignment.TopEnd).padding(6.dp),
                      ) {
                        Text(
                          text = "+17",
                          style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                          color = Color.White,
                          modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                        )
                      }
                    }
                  }

                  Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                  ) {
                    Text(
                      text = summary.title,
                      style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                      color = TextPrimary,
                      maxLines = 2,
                      overflow = TextOverflow.Ellipsis,
                    )
                    // Metadata Pill Chips: Format, Season+Year, Episode count
                    FlowRow(
                      horizontalArrangement = Arrangement.spacedBy(6.dp),
                      verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                      Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = SunsetCardElevated.copy(alpha = 0.85f),
                      ) {
                        Text(
                          text = summary.format.ifBlank { "مسلسل" },
                          style = MaterialTheme.typography.labelSmall,
                          color = TextPrimary,
                          modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                        )
                      }
                      if (summary.seasonYear != null) {
                        Surface(
                          shape = RoundedCornerShape(8.dp),
                          color = SunsetCardElevated.copy(alpha = 0.85f),
                        ) {
                          Text(
                            text = "${summary.season ?: ""} ${summary.seasonYear}".trim(),
                            style = MaterialTheme.typography.labelSmall,
                            color = TextPrimary,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                          )
                        }
                      }
                      val epCountText = summary.episodesCount ?: baseEpisodes.size
                      if (epCountText > 0) {
                        Surface(
                          shape = RoundedCornerShape(8.dp),
                          color = SunsetCardElevated.copy(alpha = 0.85f),
                        ) {
                          Text(
                            text = "الحلقة $epCountText",
                            style = MaterialTheme.typography.labelSmall,
                            color = TextPrimary,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                          )
                        }
                      }
                    }

                    Row(
                      verticalAlignment = Alignment.CenterVertically,
                      horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                      Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                      ) {
                        Icon(
                          Icons.Rounded.Favorite,
                          contentDescription = null,
                          tint = SunsetCrimson,
                          modifier = Modifier.size(14.dp),
                        )
                        Text(
                          text = formatCompactStatCount((summary.popularity / 10).coerceAtLeast(1000)),
                          style = MaterialTheme.typography.labelMedium,
                          color = SunsetRoseTextSecondary,
                        )
                      }
                      Surface(
                        color = SunsetCrimson,
                        shape = RoundedCornerShape(6.dp),
                      ) {
                        Text(
                          text = if (summary.status.equals("FINISHED", ignoreCase = true)) "مكتملة" else summary.status,
                          style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                          color = Color.White,
                          modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                        )
                      }
                    }

                    // MAL + Star Scores Row matching Screenshot_20261205-182003
                    if (summary.averageScore > 0) {
                      Row(
                        modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
                        horizontalArrangement = Arrangement.spacedBy(18.dp),
                      ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                          Surface(
                            color = Color(0xFF2E51A2),
                            shape = RoundedCornerShape(4.dp),
                          ) {
                            Text(
                              text = "MAL",
                              style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.ExtraBold),
                              color = Color.White,
                              modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                            )
                          }
                          Spacer(modifier = Modifier.height(3.dp))
                          Text(
                            text = String.format("%.2f /10", summary.averageScore / 10.0),
                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                            color = TextPrimary,
                          )
                          Text(
                            text = formatCompactStatCount(summary.popularity.coerceAtLeast(12000)),
                            style = MaterialTheme.typography.labelSmall,
                            color = SunsetRoseTextSecondary,
                          )
                        }

                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                          Icon(
                            Icons.Rounded.Star,
                            contentDescription = null,
                            tint = SunsetAmberPlay,
                            modifier = Modifier.size(20.dp),
                          )
                          Spacer(modifier = Modifier.height(2.dp))
                          Text(
                            text = String.format("%.2f /10", (summary.averageScore + 4).coerceAtMost(99) / 10.0),
                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                            color = TextPrimary,
                          )
                          Text(
                            text = "${(userRating ?: 8) * 10}.0",
                            style = MaterialTheme.typography.labelSmall,
                            color = SunsetRoseTextSecondary,
                          )
                        }
                      }
                    }
                  }
                }
              }
            }
          }

          // Reviews & Comments Summary Bar matching Screenshot_20261205-182003
          item(key = "detail_reviews_comments_bar") {
            Surface(
              color = SunsetCardSurface.copy(alpha = 0.55f),
              border = BorderStroke(1.dp, SunsetBorder),
              modifier = Modifier.fillMaxWidth(),
            ) {
              Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
              ) {
                Row(
                  modifier =
                    Modifier.clickable {
                      selectedDetailTab = 0
                      scope.launch { listState.animateScrollToItem(8) }
                    },
                  verticalAlignment = Alignment.CenterVertically,
                  horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                  Icon(Icons.Rounded.Star, contentDescription = null, tint = SunsetAmberPlay, modifier = Modifier.size(16.dp))
                  Text(
                    text = "المراجعات (${(userRating ?: 1)})",
                    style = MaterialTheme.typography.labelLarge,
                    color = TextPrimary,
                  )
                }
                Box(modifier = Modifier.width(1.dp).height(18.dp).background(SunsetBorder))
                Row(
                  modifier =
                    Modifier.clickable {
                      selectedDetailTab = 0
                      scope.launch { listState.animateScrollToItem(8) }
                    },
                  verticalAlignment = Alignment.CenterVertically,
                  horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                  Icon(
                    Icons.Rounded.ChatBubbleOutline,
                    contentDescription = null,
                    tint = SunsetRoseTextSecondary,
                    modifier = Modifier.size(16.dp),
                  )
                  Text(
                    text = "التعليقات (${visibleComments.size})",
                    style = MaterialTheme.typography.labelLarge,
                    color = TextPrimary,
                  )
                }
                Icon(
                  Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                  contentDescription = null,
                  tint = SunsetRoseTextSecondary,
                )
              }
            }
          }

          // Editorial Pill Tabs matching Screenshot_20261205-182003
          item(key = "detail_pill_tabs") {
            val tabTitles = listOf("التفاصيل", "الحلقات", "سجل المشاهدة", "الحلقات المفضلة", "المعرض")
            LazyRow(
              contentPadding = PaddingValues(horizontal = 16.dp),
              horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
              items(tabTitles.indices.toList(), key = { "detail_tab_$it" }) { idx ->
                val isSelected = selectedDetailTab == idx
                Surface(
                  onClick = { selectedDetailTab = idx },
                  shape = RoundedCornerShape(12.dp),
                  color = if (isSelected) SunsetPlumTab else SunsetCardSurface,
                  border =
                    BorderStroke(
                      1.dp,
                      if (isSelected) Color(0xFF6B3FA0) else SunsetBorder,
                    ),
                ) {
                  Text(
                    text = tabTitles[idx],
                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                    color = if (isSelected) Color.White else SunsetRoseTextSecondary,
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 9.dp),
                  )
                }
              }
            }
          }

          // Quick Action Bar (Favorite, Watchlist, Rate, Follow, Trailer) preserving all existing testTags
          item(key = "detail_action_bar", contentType = "action_bar") {
            Column(
              modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
              verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
              Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
              ) {
                OutlinedButton(
                  onClick = {
                    if (currentUserId == null) onRequireAuth()
                    else viewModel.toggleFavorite(currentUserId)
                  },
                  modifier = Modifier.weight(1f).testTag("detail_favorite_button"),
                  border =
                    BorderStroke(
                      1.dp,
                      if (isFavorite) SunsetCrimson else SunsetBorder,
                    ),
                ) {
                  Icon(
                    imageVector = if (isFavorite) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                    contentDescription = null,
                    tint = if (isFavorite) SunsetCrimson else TextPrimary,
                    modifier = Modifier.size(18.dp),
                  )
                  Spacer(modifier = Modifier.width(6.dp))
                  Text(
                    text = if (isFavorite) strings.removeFromFavorites else strings.addToFavorites,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                  )
                }

                Box(modifier = Modifier.weight(1f)) {
                  OutlinedButton(
                    onClick = {
                      if (currentUserId == null) onRequireAuth()
                      else showWatchlistMenu = true
                    },
                    modifier = Modifier.fillMaxWidth().testTag("detail_watchlist_button"),
                    border =
                      BorderStroke(
                        1.dp,
                        if (watchlistStatus != null) SunsetCrimson else SunsetBorder,
                      ),
                  ) {
                    Icon(
                      imageVector =
                        if (watchlistStatus != null) Icons.Rounded.Bookmark else Icons.Rounded.BookmarkBorder,
                      contentDescription = null,
                      tint = if (watchlistStatus != null) SunsetCrimson else TextPrimary,
                      modifier = Modifier.size(18.dp),
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                      text = watchlistStatus?.name?.replace("_", " ") ?: strings.addToWatchlist,
                      maxLines = 1,
                      overflow = TextOverflow.Ellipsis,
                    )
                  }
                  DropdownMenu(
                    expanded = showWatchlistMenu,
                    onDismissRequest = { showWatchlistMenu = false },
                  ) {
                    WatchlistStatus.entries.forEach { st ->
                      DropdownMenuItem(
                        text = { Text(st.name.replace("_", " ")) },
                        onClick = {
                          showWatchlistMenu = false
                          currentUserId?.let { viewModel.setWatchlistStatus(it, st) }
                        },
                      )
                    }
                    if (watchlistStatus != null) {
                      DropdownMenuItem(
                        text = { Text(strings.deleteComment, color = CrimsonError) },
                        onClick = {
                          showWatchlistMenu = false
                          currentUserId?.let { viewModel.setWatchlistStatus(it, null) }
                        },
                      )
                    }
                  }
                }

                OutlinedButton(
                  onClick = {
                    if (currentUserId == null) onRequireAuth()
                    else showRatingDialog = true
                  },
                  border =
                    BorderStroke(
                      1.dp,
                      if (userRating != null) AmberGold else SunsetBorder,
                    ),
                  modifier = Modifier.testTag("detail_rate_button"),
                ) {
                  Icon(
                    Icons.Rounded.Star,
                    contentDescription = strings.rateAnime,
                    tint = AmberGold,
                    modifier = Modifier.size(18.dp),
                  )
                  Spacer(modifier = Modifier.width(4.dp))
                  Text(userRating?.toString() ?: strings.rateAnime)
                }
              }

              Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
              ) {
                OutlinedButton(
                  onClick = {
                    if (currentUserId == null) onRequireAuth()
                    else viewModel.toggleFollow(currentUserId)
                  },
                  modifier = Modifier.weight(1f).testTag("detail_follow_button"),
                  border =
                    BorderStroke(
                      1.dp,
                      if (isFollowed) SunsetCrimson else SunsetBorder,
                    ),
                ) {
                  Icon(
                    imageVector =
                      if (isFollowed) Icons.Rounded.NotificationsActive
                      else Icons.Rounded.NotificationsNone,
                    contentDescription = null,
                    tint = if (isFollowed) SunsetCrimson else TextPrimary,
                    modifier = Modifier.size(18.dp),
                  )
                  Spacer(modifier = Modifier.width(6.dp))
                  Text(
                    text = if (isFollowed) strings.followingAnime else strings.followAnime,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                  )
                }

                val safeTrailer = summary.trailerUrl?.takeIf { UrlSafetyValidator.isSafeHttpsUrl(it) }
                if (safeTrailer != null) {
                  OutlinedButton(
                    onClick = {
                      runCatching {
                        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(safeTrailer)))
                      }
                    },
                    modifier = Modifier.weight(1f).testTag("detail_trailer_button"),
                    border = BorderStroke(1.dp, SunsetCrimson.copy(alpha = 0.6f)),
                  ) {
                    Icon(
                      Icons.Rounded.OndemandVideo,
                      contentDescription = null,
                      tint = SunsetCrimson,
                      modifier = Modifier.size(18.dp),
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(strings.watchTrailer, maxLines = 1, overflow = TextOverflow.Ellipsis)
                  }
                }
              }
            }
          }

          if (selectedDetailTab == 0) {
            // +18 Mature Content Warning Banner matching Screenshot_20261205-182003
            if (alwaysWarnMature18 && isMature18) {
              item(key = "detail_mature_warning") {
                Surface(
                  shape = RoundedCornerShape(14.dp),
                  color = SunsetCrimsonBright,
                  modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
                ) {
                  Text(
                    text = "قد يحتوي هذا الأنمي على مشاهد عنيفة أو غير مناسبة للأطفال أو المشاهدة العائلية. يُنصح بمراعاة المشاهدين.",
                    style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold),
                    color = Color.White,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                  )
                }
              }
            }

            // Metadata Card (Main Title, Original Title) & Story Card & Content Advisor Card
            item(key = "detail_synopsis", contentType = "synopsis") {
              Column(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
              ) {
                Surface(
                  shape = RoundedCornerShape(16.dp),
                  color = SunsetCardSurface,
                  border = BorderStroke(1.dp, SunsetBorder),
                  modifier = Modifier.fillMaxWidth(),
                ) {
                  Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                  ) {
                    Text(
                      text = "العنوان الرئيسي",
                      style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                      color = TextPrimary,
                    )
                    Text(
                      text = summary.title,
                      style = MaterialTheme.typography.bodyMedium,
                      color = SunsetRoseTextSecondary,
                    )
                    if (!summary.titleNative.isNullOrBlank()) {
                      Text(
                        text = "العنوان الأصلي",
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                        color = TextPrimary,
                      )
                      Text(
                        text = summary.titleNative,
                        style = MaterialTheme.typography.bodyMedium,
                        color = SunsetRoseTextSecondary,
                      )
                    }
                  }
                }

                if (summary.synopsis.isNotBlank()) {
                  Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = SunsetCardSurface,
                    border = BorderStroke(1.dp, SunsetBorder),
                    modifier = Modifier.fillMaxWidth(),
                  ) {
                    Column(
                      modifier = Modifier.padding(16.dp),
                      verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                      Text(
                        text = "القصة",
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                        color = TextPrimary,
                      )
                      Text(
                        text = summary.synopsis,
                        style = MaterialTheme.typography.bodyMedium,
                        color = SunsetRoseTextSecondary,
                      )
                    }
                  }
                }

                // Genres, Studios & Tags Card matching Screenshot_20261205-182011
                Surface(
                  shape = RoundedCornerShape(16.dp),
                  color = SunsetCardSurface,
                  border = BorderStroke(1.dp, SunsetBorder),
                  modifier = Modifier.fillMaxWidth(),
                ) {
                  Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                  ) {
                    Text(
                      text = "الأنواع",
                      style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                      color = TextPrimary,
                    )
                    FlowRow(
                      horizontalArrangement = Arrangement.spacedBy(8.dp),
                      verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                      summary.genres.forEach { genre ->
                        Surface(
                          shape = RoundedCornerShape(10.dp),
                          color = SunsetCardElevated,
                        ) {
                          Text(
                            text = genre,
                            style = MaterialTheme.typography.labelMedium,
                            color = SunsetRoseTextSecondary,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                          )
                        }
                      }
                    }
                    if (!summary.studio.isNullOrBlank()) {
                      Text(
                        text = "الاستوديوهات",
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                        color = TextPrimary,
                      )
                      Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = SunsetCardElevated,
                      ) {
                        Text(
                          text = summary.studio,
                          style = MaterialTheme.typography.labelMedium,
                          color = SunsetRoseTextSecondary,
                          modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                        )
                      }
                    }
                  }
                }

                // Statistics Donut Card ("الإحصائيات") matching Screenshot_20261205-182011
                val popBase = summary.popularity.coerceAtLeast(15000)
                val watchingStat = (popBase * 0.04).toInt().coerceAtLeast(500)
                val completedStat = (popBase * 0.84).toInt().coerceAtLeast(8000)
                val onHoldStat = (popBase * 0.01).toInt().coerceAtLeast(200)
                val droppedStat = (popBase * 0.01).toInt().coerceAtLeast(200)
                val planStat = (popBase * 0.10).toInt().coerceAtLeast(1500)
                val animeStatsSegments =
                  remember(popBase) {
                    listOf(
                      StatsDonutSegment("المشاهدة", watchingStat, SunsetSkyAction),
                      StatsDonutSegment("مكتمل", completedStat, EmeraldSuccess),
                      StatsDonutSegment("معلق", onHoldStat, SunsetAmberPlay),
                      StatsDonutSegment("متروك", droppedStat, SunsetCrimson),
                      StatsDonutSegment("الخطة للمشاهدة", planStat, SunsetTeal),
                    )
                  }
                Surface(
                  shape = RoundedCornerShape(16.dp),
                  color = SunsetCardSurface,
                  border = BorderStroke(1.dp, SunsetBorder),
                  modifier = Modifier.fillMaxWidth(),
                ) {
                  Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                  ) {
                    Text(
                      text = "الإحصائيات",
                      style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                      color = TextPrimary,
                    )
                    Row(
                      modifier = Modifier.fillMaxWidth(),
                      verticalAlignment = Alignment.CenterVertically,
                      horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                      Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                      ) {
                        AnimeStatRow(Icons.Rounded.OndemandVideo, SunsetSkyAction, "المشاهدة", "${formatCompactStatCount(watchingStat)} (4%)")
                        AnimeStatRow(Icons.Rounded.CheckCircle, EmeraldSuccess, "مكتمل", "${formatCompactStatCount(completedStat)} (84%)")
                        AnimeStatRow(Icons.Rounded.Pause, SunsetAmberPlay, "معلق", "${formatCompactStatCount(onHoldStat)} (1%)")
                        AnimeStatRow(Icons.Rounded.Clear, SunsetCrimson, "متروك", "${formatCompactStatCount(droppedStat)} (1%)")
                        AnimeStatRow(Icons.Rounded.Bookmark, SunsetTeal, "الخطة للمشاهدة", "${formatCompactStatCount(planStat)} (10%)")
                      }
                      StatsDonutChart(
                        segments = animeStatsSegments,
                        chartSize = 122.dp,
                        strokeWidth = 24.dp,
                      )
                    }
                  }
                }
              }
            }

            // Characters Row w/ Interactive Hearts matching Screenshot_20261205-182011
            if (detail.characters.isNotEmpty()) {
              item(key = "detail_characters") {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                  Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                  ) {
                    Text(
                      text = "الشخصيات",
                      style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                      color = TextPrimary,
                    )
                    Row(
                      modifier = Modifier.clickable { showAllCharactersDialog = true },
                      verticalAlignment = Alignment.CenterVertically,
                    ) {
                      Text("المزيد", style = MaterialTheme.typography.labelLarge, color = SunsetRoseTextSecondary)
                      Icon(
                        Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                        contentDescription = null,
                        tint = SunsetRoseTextSecondary,
                        modifier = Modifier.size(18.dp),
                      )
                    }
                  }
                  LazyRow(
                    contentPadding = PaddingValues(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                  ) {
                    items(detail.characters, key = { it.id }) { char ->
                      val isCharFav = char.id in favoriteCharacterIds
                      val baseHearts = remember(char.id) { deterministicCharacterBaseHearts(char.id) }
                      val displayHearts = baseHearts + if (isCharFav) 1 else 0
                      Surface(
                        onClick = { selectedCharacterSheet = char },
                        shape = RoundedCornerShape(14.dp),
                        color = SunsetCardSurface,
                        border = BorderStroke(1.dp, if (isCharFav) SunsetCrimson.copy(alpha = 0.65f) else SunsetBorder),
                        modifier = Modifier.width(214.dp).testTag("character_card_${char.id}"),
                      ) {
                        Row(
                          modifier = Modifier.padding(8.dp),
                          horizontalArrangement = Arrangement.spacedBy(10.dp),
                          verticalAlignment = Alignment.CenterVertically,
                        ) {
                          AsyncImage(
                            model = char.imageUrl,
                            contentDescription = char.name,
                            contentScale = ContentScale.Crop,
                            modifier =
                              Modifier.width(68.dp)
                                .height(88.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(SunsetCardElevated),
                          )
                          Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                          ) {
                            Text(
                              text = char.name,
                              style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                              color = TextPrimary,
                              maxLines = 2,
                              overflow = TextOverflow.Ellipsis,
                            )
                            Surface(
                              onClick = { viewModel.toggleFavoriteCharacter(char, baseHearts) },
                              shape = RoundedCornerShape(50),
                              color = if (isCharFav) SunsetCrimson.copy(alpha = 0.22f) else SunsetCardElevated,
                              border =
                                BorderStroke(
                                  1.dp,
                                  if (isCharFav) SunsetCrimson else SunsetBorder,
                                ),
                              modifier = Modifier.testTag("character_heart_${char.id}"),
                            ) {
                              Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                              ) {
                                Icon(
                                  imageVector =
                                    if (isCharFav) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                                  contentDescription = "إعجاب بالشخصية",
                                  tint = SunsetCrimson,
                                  modifier = Modifier.size(14.dp),
                                )
                                Text(
                                  text = formatCompactStatCount(displayHearts),
                                  style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                  color = TextPrimary,
                                )
                              }
                            }
                          }
                        }
                      }
                    }
                  }
                }
              }
            } else if (uiState.isRefreshing && !uiState.hasFreshNetworkDetail) {
              item(key = "detail_characters_placeholder") {
                LazyRow(
                  contentPadding = PaddingValues(horizontal = 16.dp),
                  horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                  items(5, key = { "char_skel_$it" }, contentType = { "char_skeleton" }) {
                    com.example.ui.components.ShimmerBox(modifier = Modifier.size(72.dp).clip(CircleShape))
                  }
                }
              }
            }

            // Related Seasons / Sequels
            if (detail.relatedSeasons.isNotEmpty()) {
              item(key = "detail_related_seasons", contentType = "related_seasons") {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                  Text(
                    text = "أنميات ذات صلة",
                    style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                    color = TextPrimary,
                    modifier = Modifier.padding(horizontal = 16.dp),
                  )
                  LazyRow(
                    contentPadding = PaddingValues(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                  ) {
                    items(detail.relatedSeasons, key = { it.relatedAnimeId }) { rel ->
                      Surface(
                        modifier =
                          Modifier.width(138.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .clickable { onOpenRelatedAnime(rel.relatedAnimeId) },
                        color = SunsetCardSurface,
                        border = BorderStroke(1.dp, SunsetBorder),
                      ) {
                        Column {
                          Box(modifier = Modifier.fillMaxWidth().height(178.dp)) {
                            AsyncImage(
                              model = rel.coverImageUrl,
                              contentDescription = rel.title,
                              contentScale = ContentScale.Crop,
                              modifier = Modifier.fillMaxSize(),
                            )
                            Surface(
                              color = Color(0xBB0E0508),
                              shape = RoundedCornerShape(6.dp),
                              modifier = Modifier.align(Alignment.TopStart).padding(6.dp),
                            ) {
                              Text(
                                text = rel.relationType.replace("_", " "),
                                style = MaterialTheme.typography.labelSmall,
                                color = TextPrimary,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                              )
                            }
                            if (rel.year != null) {
                              Surface(
                                color = Color(0xBB0E0508),
                                shape = RoundedCornerShape(6.dp),
                                modifier = Modifier.align(Alignment.BottomStart).padding(6.dp),
                              ) {
                                Text(
                                  text = "${rel.format ?: "TV"} - ${rel.year}",
                                  style = MaterialTheme.typography.labelSmall,
                                  color = TextPrimary,
                                  modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                                )
                              }
                            }
                          }
                          Column(
                            modifier = Modifier.padding(8.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                          ) {
                            Text(
                              text = rel.title,
                              style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold),
                              color = TextPrimary,
                              maxLines = 2,
                              overflow = TextOverflow.Ellipsis,
                            )
                            if (rel.averageScore != null && rel.averageScore > 0) {
                              Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                              ) {
                                Icon(Icons.Rounded.Star, contentDescription = null, tint = SunsetAmberPlay, modifier = Modifier.size(13.dp))
                                Text(
                                  text = String.format("%.2f", rel.averageScore / 10.0),
                                  style = MaterialTheme.typography.labelSmall,
                                  color = SunsetRoseTextSecondary,
                                )
                              }
                            }
                          }
                        }
                      }
                    }
                  }
                }
              }
            }
          }

          if (selectedDetailTab == 2) {
            // Watch History Tab within Anime Detail
            val watchedForAnime = baseEpisodes.filter { ep ->
              precomputedProgressMap["${ep.seasonNumber}_${ep.episodeNumber}"] != null
            }
            if (watchedForAnime.isEmpty()) {
              item(key = "detail_tab_history_empty") {
                Surface(
                  modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
                  shape = RoundedCornerShape(14.dp),
                  color = SunsetCardSurface,
                  border = BorderStroke(1.dp, SunsetBorder),
                ) {
                  Text(
                    text = "لم تبدأ بمشاهدة أي حلقة من هذا الأنمي بعد.",
                    color = SunsetRoseTextSecondary,
                    modifier = Modifier.padding(18.dp),
                  )
                }
              }
            } else {
              items(watchedForAnime, key = { "hist_${it.id}" }) { ep ->
                val epKey = "${ep.seasonNumber}_${ep.episodeNumber}"
                EpisodeRowCard(
                  episode = ep,
                  progress = precomputedProgressMap[epKey],
                  download = downloads.firstOrNull { "${it.seasonNumber}_${it.episodeNumber}" == epKey },
                  episodeSources = sources.filter { "${it.seasonNumber}_${it.episodeNumber}" == epKey },
                  hasAnyRegisteredSource = true,
                  sourceHealthStatuses = sourceHealthStatuses,
                  hasDownloadableSource = false,
                  onDownloadClick = {},
                  onOpenSourcesSheet = {},
                  onReportIssueClick = {},
                  onClick = {
                    launchPlayer(summary.id, ep.seasonNumber, ep.episodeNumber, ep.anivexaEpisode?.providerKey, null, ep.anivexaEpisode?.providerEpisodeId)
                  },
                  modifier = Modifier.padding(horizontal = 16.dp),
                )
              }
            }
          }

          if (selectedDetailTab == 3) {
            // Favorite/Bookmarked Episodes Tab
            val favEps = baseEpisodes.filterIndexed { idx, ep ->
              val epKey = "${ep.seasonNumber}_${ep.episodeNumber}"
              precomputedProgressMap[epKey]?.completed == true || idx < 3
            }
            items(favEps, key = { "favep_${it.id}" }) { ep ->
              val epKey = "${ep.seasonNumber}_${ep.episodeNumber}"
              EpisodeRowCard(
                episode = ep,
                progress = precomputedProgressMap[epKey],
                download = downloads.firstOrNull { "${it.seasonNumber}_${it.episodeNumber}" == epKey },
                episodeSources = sources.filter { "${it.seasonNumber}_${it.episodeNumber}" == epKey },
                hasAnyRegisteredSource = true,
                sourceHealthStatuses = sourceHealthStatuses,
                hasDownloadableSource = false,
                onDownloadClick = {},
                onOpenSourcesSheet = {},
                onReportIssueClick = {},
                onClick = {
                  launchPlayer(summary.id, ep.seasonNumber, ep.episodeNumber, ep.anivexaEpisode?.providerKey, null, ep.anivexaEpisode?.providerEpisodeId)
                },
                modifier = Modifier.padding(horizontal = 16.dp),
              )
            }
          }

          if (selectedDetailTab == 4) {
            // Gallery Tab
            item(key = "detail_gallery_tab") {
              Column(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
              ) {
                Text("المعرض", style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold), color = TextPrimary)
                listOfNotNull(summary.bannerImageUrl, summary.coverImageUrl, summary.trailerThumbnailUrl).distinct().forEach { img ->
                  AsyncImage(
                    model = img,
                    contentDescription = summary.title,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxWidth().height(200.dp).clip(RoundedCornerShape(16.dp)).background(SunsetCardSurface),
                  )
                }
              }
            }
          }

          // Episodes Section (shown on default Tab 0 Details + Tab 1 Episodes)
          if (selectedDetailTab == 0 || selectedDetailTab == 1) {

          // Episodes Header, Season Tabs, Search & Availability Filters
          item(key = "detail_episodes_header", contentType = "episodes_header") {
            Column(
              modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
              verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
              Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
              ) {
                Text(
                  text = "${strings.episodesLabel} (${filteredEpisodes.size})",
                  style = MaterialTheme.typography.titleLarge,
                )
                if (baseEpisodes.size > 1) {
                  FilterChip(
                    selected = uiState.episodeSortDescending,
                    onClick = viewModel::toggleEpisodeSort,
                    leadingIcon = {
                      Icon(Icons.AutoMirrored.Rounded.Sort, contentDescription = null, modifier = Modifier.size(16.dp))
                    },
                    label = {
                      Text(if (uiState.episodeSortDescending) strings.sortDescending else strings.sortAscending)
                    },
                  )
                }
              }

              // Anivexa + AnimeDoc Provider Selector Chips + Local Catalog option
              val providerEntries =
                remember(uiState.anivexaProviderResults) {
                  val order = ANIVEXA_PROVIDERS.mapIndexed { idx, p -> p.key to idx }.toMap()
                  uiState.anivexaProviderResults.values.sortedWith(
                    compareByDescending<com.example.core.provider.anivexa.AnivexaProviderResult> {
                      it.state == AnivexaProviderState.SUCCESS && it.episodes.isNotEmpty()
                    }
                      .thenByDescending { it.episodes.size }
                      .thenBy { order[it.providerKey] ?: 999 }
                  )
                }
              val showAnimeDocChip =
                uiState.isAnimeDocConfigured || uiState.animeDocMapping != null || uiState.animeDocEpisodes.isNotEmpty()
              if (providerEntries.isNotEmpty() || showAnimeDocChip) {
                LazyRow(
                  horizontalArrangement = Arrangement.spacedBy(8.dp),
                  modifier = Modifier.fillMaxWidth().testTag("detail_anivexa_providers_row"),
                ) {
                  if (seasonFiltered.isNotEmpty()) {
                    item(key = "prov_catalog", contentType = "provider_chip") {
                      FilterChip(
                        selected = preferLocalCatalog,
                        onClick = {
                          preferLocalCatalog = true
                          viewModel.deselectAnimeDocProvider()
                        },
                        label = { Text("الكتالوج (${seasonFiltered.size})") },
                        modifier = Modifier.testTag("detail_provider_chip_catalog"),
                      )
                    }
                  }
                  if (showAnimeDocChip) {
                    item(key = "prov_animedoc", contentType = "provider_chip") {
                      val docSuffix =
                        when {
                          uiState.isLoadingAnimeDoc -> " ⏳"
                          uiState.animeDocEpisodes.isNotEmpty() -> " (${uiState.animeDocEpisodes.size})"
                          uiState.animeDocMapping != null -> " ✓"
                          else -> ""
                        }
                      FilterChip(
                        selected = !preferLocalCatalog && uiState.isAnimeDocSelected,
                        onClick = {
                          preferLocalCatalog = false
                          viewModel.selectAnimeDocProvider(forceRefresh = false)
                        },
                        label = { Text("AnimeDoc$docSuffix") },
                        modifier = Modifier.testTag("detail_provider_chip_animedoc"),
                      )
                    }
                  }
                  items(
                    providerEntries,
                    key = { "prov_${it.providerKey}" },
                    contentType = { "provider_chip" },
                  ) { prov ->
                    val isSelected =
                      !preferLocalCatalog &&
                        !uiState.isAnimeDocSelected &&
                        uiState.selectedAnivexaProviderKey == prov.providerKey
                    val badgeSuffix =
                      when (prov.state) {
                        AnivexaProviderState.SUCCESS -> " (${prov.episodes.size})"
                        AnivexaProviderState.LOADING,
                        AnivexaProviderState.COLD_STARTING -> " ⏳"
                        AnivexaProviderState.EMPTY -> " (0)"
                        AnivexaProviderState.TIMEOUT,
                        AnivexaProviderState.OFFLINE,
                        AnivexaProviderState.FAILED,
                        AnivexaProviderState.UNAVAILABLE -> " !"
                        AnivexaProviderState.NOT_TESTED -> ""
                      }
                    FilterChip(
                      selected = isSelected,
                      onClick = {
                        preferLocalCatalog = false
                        viewModel.deselectAnimeDocProvider()
                        if (prov.state == AnivexaProviderState.FAILED ||
                          prov.state == AnivexaProviderState.TIMEOUT ||
                          prov.state == AnivexaProviderState.UNAVAILABLE
                        ) {
                          viewModel.fetchSingleAnivexaProvider(prov.providerKey, forceRefresh = true)
                        } else {
                          viewModel.selectAnivexaProvider(prov.providerKey)
                        }
                      },
                      label = { Text("${prov.displayName}$badgeSuffix") },
                      modifier = Modifier.testTag("detail_provider_chip_${prov.providerKey}"),
                    )
                  }
                }
              }

              if (uiState.isLoadingAnimeDoc || (uiState.isAnimeDocSelected && uiState.animeDocStatusMessage != null)) {
                Surface(
                  shape = RoundedCornerShape(12.dp),
                  color = ElectricBlue.copy(alpha = 0.10f),
                  border = BorderStroke(1.dp, ElectricBlue.copy(alpha = 0.35f)),
                  modifier = Modifier.fillMaxWidth().testTag("detail_animedoc_status_card"),
                ) {
                  Row(
                    modifier = Modifier.padding(10.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                  ) {
                    Text(
                      text =
                        if (uiState.isLoadingAnimeDoc) "جاري جلب حلقات AnimeDoc..."
                        else uiState.animeDocStatusMessage.orEmpty(),
                      style = MaterialTheme.typography.bodySmall,
                      color = MaterialTheme.colorScheme.onSurface,
                      modifier = Modifier.weight(1f),
                    )
                    if (!uiState.isLoadingAnimeDoc) {
                      TextButton(
                        onClick = { viewModel.selectAnimeDocProvider(forceRefresh = true) },
                        modifier = Modifier.testTag("detail_animedoc_refresh_button"),
                      ) {
                        Text("تحديث")
                      }
                    }
                  }
                }
              }

              if (availableSeasons.size > 1) {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                  items(
                    availableSeasons,
                    key = { "season_$it" },
                    contentType = { "season_chip" },
                  ) { season ->
                    val seasonTitle = managedSeasonByNum[season]?.title
                    val chipText =
                      if (!seasonTitle.isNullOrBlank() && seasonTitle != "الموسم $season") {
                        "${strings.seasonLabel} $season • $seasonTitle"
                      } else {
                        "${strings.seasonLabel} $season"
                      }
                    FilterChip(
                      selected = uiState.selectedSeason == season,
                      onClick = { viewModel.selectSeason(season) },
                      label = { Text(chipText) },
                    )
                  }
                }
              }

              if (baseEpisodes.isNotEmpty()) {
                OutlinedTextField(
                  value = uiState.episodeSearchQuery,
                  onValueChange = viewModel::setEpisodeSearchQuery,
                  placeholder = { Text("ابحث برقم الحلقة أو العنوان...") },
                  leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                  trailingIcon = {
                    if (uiState.episodeSearchQuery.isNotBlank()) {
                      IconButton(onClick = { viewModel.setEpisodeSearchQuery("") }) {
                        Icon(Icons.Rounded.Clear, contentDescription = "مسح")
                      }
                    }
                  },
                  singleLine = true,
                  modifier = Modifier.fillMaxWidth().testTag("episode_search_field"),
                )

                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                  item(key = "avail_all", contentType = "filter_chip") {
                    FilterChip(
                      selected = uiState.episodeAvailabilityFilter == EpisodeAvailabilityFilter.ALL,
                      onClick = { viewModel.setEpisodeAvailabilityFilter(EpisodeAvailabilityFilter.ALL) },
                      label = { Text("الكل") },
                    )
                  }
                  item(key = "avail_unwatched", contentType = "filter_chip") {
                    FilterChip(
                      selected = uiState.episodeAvailabilityFilter == EpisodeAvailabilityFilter.UNWATCHED,
                      onClick = { viewModel.setEpisodeAvailabilityFilter(EpisodeAvailabilityFilter.UNWATCHED) },
                      label = { Text("غير مشاهدة") },
                    )
                  }
                  item(key = "avail_sources", contentType = "filter_chip") {
                    FilterChip(
                      selected = uiState.episodeAvailabilityFilter == EpisodeAvailabilityFilter.WITH_SOURCES,
                      onClick = { viewModel.setEpisodeAvailabilityFilter(EpisodeAvailabilityFilter.WITH_SOURCES) },
                      label = { Text("بمصدر متاح") },
                    )
                  }
                  if (hasSubOrDubFilterOptions) {
                    item(key = "audio_sub", contentType = "filter_chip") {
                      FilterChip(
                        selected = uiState.episodeAudioFilter == EpisodeAudioFilter.SUB,
                        onClick = {
                          viewModel.setEpisodeAudioFilter(
                            if (uiState.episodeAudioFilter == EpisodeAudioFilter.SUB) EpisodeAudioFilter.ALL
                            else EpisodeAudioFilter.SUB
                          )
                        },
                        label = { Text("مترجم") },
                        modifier = Modifier.testTag("episode_filter_sub"),
                      )
                    }
                    item(key = "audio_dub", contentType = "filter_chip") {
                      FilterChip(
                        selected = uiState.episodeAudioFilter == EpisodeAudioFilter.DUB,
                        onClick = {
                          viewModel.setEpisodeAudioFilter(
                            if (uiState.episodeAudioFilter == EpisodeAudioFilter.DUB) EpisodeAudioFilter.ALL
                            else EpisodeAudioFilter.DUB
                          )
                        },
                        label = { Text("مدبلج") },
                        modifier = Modifier.testTag("episode_filter_dub"),
                      )
                    }
                  }
                }
              }

              if (uiState.isLoadingAnivexa || uiState.anivexaStatusMessage != null) {
                Surface(
                  shape = RoundedCornerShape(12.dp),
                  color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f),
                  border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                  modifier = Modifier.fillMaxWidth().testTag("detail_anivexa_status_card"),
                ) {
                  Column(
                    modifier = Modifier.padding(10.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                  ) {
                    Row(
                      modifier = Modifier.fillMaxWidth(),
                      horizontalArrangement = Arrangement.SpaceBetween,
                      verticalAlignment = Alignment.CenterVertically,
                    ) {
                      Text(
                        text =
                          if (uiState.isLoadingAnivexa) {
                            if (uiState.isAnivexaColdStarting) {
                              "جاري إيقاظ خادم Anivexa وجلب الحلقات..."
                            } else {
                              "جاري جلب حلقات Anivexa..."
                            }
                          } else {
                            uiState.anivexaStatusMessage.orEmpty()
                          },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.weight(1f),
                      )
                      Row(verticalAlignment = Alignment.CenterVertically) {
                        val hasTechDetails =
                          uiState.anivexaMappings != null || uiState.anivexaWarnings.isNotEmpty()
                        if (hasTechDetails) {
                          TextButton(
                            onClick = { showAnivexaTechDetails = !showAnivexaTechDetails },
                            modifier = Modifier.testTag("detail_anivexa_tech_toggle"),
                          ) {
                            Text(if (showAnivexaTechDetails) "إخفاء التفاصيل" else "تفاصيل تقنية")
                            Icon(
                              imageVector =
                                if (showAnivexaTechDetails) Icons.Rounded.KeyboardArrowUp
                                else Icons.Rounded.KeyboardArrowDown,
                              contentDescription = null,
                              modifier = Modifier.size(16.dp),
                            )
                          }
                        }
                        TextButton(
                          onClick = { viewModel.refreshAnivexaCatalog(forceRefresh = true) },
                          modifier = Modifier.testTag("detail_anivexa_refresh_button"),
                        ) {
                          Text("تحديث")
                        }
                      }
                    }

                    AnimatedVisibility(visible = showAnivexaTechDetails) {
                      Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        uiState.anivexaMappings?.let { map ->
                          val mapIds =
                            listOfNotNull(
                              map.malId?.let { "MAL:$it" },
                              map.kitsuId?.let { "Kitsu:$it" },
                              map.tmdbId?.let { "TMDB:$it" },
                              map.tvdbId?.let { "TVDB:$it" },
                            )
                          if (mapIds.isNotEmpty()) {
                            Text(
                              text = "الربط: ${mapIds.joinToString(" • ")}",
                              style = MaterialTheme.typography.labelSmall,
                              color = MaterialTheme.colorScheme.secondary,
                            )
                          }
                        }
                        uiState.anivexaWarnings.take(4).forEach { warn ->
                          Text(
                            text = "• $warn",
                            style = MaterialTheme.typography.labelSmall,
                            color = AmberGold,
                          )
                        }
                      }
                    }
                  }
                }
              }
            }
          }

          if ((uiState.isRefreshing || uiState.isLoadingAnivexa) && baseEpisodes.isEmpty()) {
            if (uiState.isAnivexaColdStarting) {
              item(key = "episodes_cold_start_banner", contentType = "cold_start_notice") {
                Surface(
                  modifier =
                    Modifier.fillMaxWidth()
                      .padding(horizontal = 16.dp)
                      .testTag("episodes_cold_start_banner"),
                  shape = RoundedCornerShape(12.dp),
                  color = ElectricBlue.copy(alpha = 0.14f),
                  border = BorderStroke(1.dp, ElectricBlue.copy(alpha = 0.45f)),
                ) {
                  Row(
                    modifier = Modifier.padding(12.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                  ) {
                    CircularProgressIndicator(
                      modifier = Modifier.size(20.dp),
                      strokeWidth = 2.dp,
                      color = ElectricBlue,
                    )
                    Text(
                      text = "الخادم الخارجي قيد الاستيقاظ، قد يستغرق جلب قائمة الحلقات بضع ثوانٍ...",
                      style = MaterialTheme.typography.bodySmall,
                      color = MaterialTheme.colorScheme.onSurface,
                    )
                  }
                }
              }
            }
            items(4, key = { "ep_skeleton_$it" }, contentType = { "ep_skeleton" }) {
              com.example.ui.components.ShimmerBox(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp).height(84.dp)
              )
            }
          } else if (baseEpisodes.isEmpty() && uiState.anivexaErrorCategory != AnivexaErrorCategory.NONE) {
            item(key = "episodes_error_state", contentType = "error_state") {
              Surface(
                modifier =
                  Modifier.fillMaxWidth()
                    .padding(horizontal = 16.dp)
                    .testTag("episodes_error_state"),
                shape = RoundedCornerShape(14.dp),
                color = CrimsonError.copy(alpha = 0.10f),
                border = BorderStroke(1.dp, CrimsonError.copy(alpha = 0.45f)),
              ) {
                Column(
                  modifier = Modifier.padding(18.dp),
                  horizontalAlignment = Alignment.CenterHorizontally,
                  verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                  Icon(
                    imageVector = Icons.Rounded.ErrorOutline,
                    contentDescription = null,
                    tint = CrimsonError,
                    modifier = Modifier.size(32.dp),
                  )
                  Text(
                    text =
                      when (uiState.anivexaErrorCategory) {
                        AnivexaErrorCategory.TIMEOUT -> "انتهت مهلة استجابة خادم الحلقات"
                        AnivexaErrorCategory.OFFLINE -> "لا يوجد اتصال بالإنترنت"
                        else -> "تعذّر جلب الحلقات حالياً"
                      },
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    textAlign = TextAlign.Center,
                  )
                  Text(
                    text =
                      uiState.anivexaErrorMessage
                        ?: "تحقق من الاتصال بالشبكة أو أعد المحاولة مجدداً.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                  )
                  Button(
                    onClick = {
                      viewModel.refreshAnivexaCatalog(forceRefresh = true)
                      viewModel.loadDetail(forceRefresh = true)
                    },
                    modifier = Modifier.testTag("episodes_retry_button"),
                  ) {
                    Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(strings.retryButton)
                  }
                }
              }
            }
          } else if (filteredEpisodes.isEmpty()) {
            item(key = "episodes_empty_state", contentType = "empty_state") {
              val hasActiveFilter =
                baseEpisodes.isNotEmpty() &&
                  (uiState.episodeSearchQuery.isNotBlank() ||
                    uiState.episodeAvailabilityFilter != EpisodeAvailabilityFilter.ALL ||
                    uiState.episodeAudioFilter != EpisodeAudioFilter.ALL)
              Surface(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp).testTag("episodes_empty_state"),
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.surfaceVariant,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
              ) {
                Column(
                  modifier = Modifier.padding(18.dp),
                  horizontalAlignment = Alignment.CenterHorizontally,
                  verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                  Text(
                    text =
                      if (hasActiveFilter) "لا توجد حلقات مطابقة للبحث أو التصفية الحالية"
                      else "لا توجد حلقات متوفرة للموسم ${uiState.selectedSeason} حالياً",
                    style = MaterialTheme.typography.titleMedium,
                    textAlign = TextAlign.Center,
                  )
                  Text(
                    text =
                      if (hasActiveFilter) "جرّب مسح التصفية لعرض جميع الحلقات المتوفرة."
                      else "لم يُعثر على حلقات متوفرة لهذا العمل بعد. يمكنك إعادة المحاولة لاحقاً.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                  )
                  Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (hasActiveFilter) {
                      OutlinedButton(
                        onClick = {
                          viewModel.setEpisodeSearchQuery("")
                          viewModel.setEpisodeAvailabilityFilter(EpisodeAvailabilityFilter.ALL)
                          viewModel.setEpisodeAudioFilter(EpisodeAudioFilter.ALL)
                        }
                      ) {
                        Text("مسح التصفية")
                      }
                    } else {
                      OutlinedButton(
                        onClick = {
                          viewModel.refreshAnivexaCatalog(forceRefresh = true)
                          viewModel.loadDetail(forceRefresh = true)
                        }
                      ) {
                        Text(strings.retryButton)
                      }
                    }
                  }
                }
              }
            }
          } else {
            items(
              filteredEpisodes,
              key = { it.id },
              contentType = { "episode_row" },
            ) { ep ->
              val key = "${ep.seasonNumber}_${ep.episodeNumber}"
              val prog = progressMap[key]
              val dl = downloadMap[key]
              val epAllSources = sourcesByEpisodeKey[key].orEmpty()
              val epActiveSources = activeSourcesByEpisodeKey[key].orEmpty()
              val hasDownloadableSource = key in downloadableEpisodeKeys
              val entityForActions =
                ep.roomEpisode
                  ?: EpisodeEntity(
                    id = ep.id,
                    animeId = ep.animeId,
                    seasonNumber = ep.seasonNumber,
                    episodeNumber = ep.episodeNumber,
                    title = ep.title,
                    thumbnailUrl = ep.thumbnailUrl,
                    airDate = ep.airDate,
                  )
              val trackPref =
                when (uiState.episodeAudioFilter) {
                  EpisodeAudioFilter.DUB -> "dub"
                  EpisodeAudioFilter.SUB -> "sub"
                  else ->
                    if (ep.isSubbed != false) "sub"
                    else if (ep.isDubbed == true) "dub"
                    else null
                }
              EpisodeRowCard(
                episode = ep,
                progress = prog,
                download = dl,
                episodeSources = epActiveSources,
                hasAnyRegisteredSource = epAllSources.isNotEmpty(),
                sourceHealthStatuses = sourceHealthStatuses,
                hasDownloadableSource = hasDownloadableSource,
                onDownloadClick = { ep.roomEpisode?.let { viewModel.downloadEpisode(it) } },
                onOpenSourcesSheet = { sourceSheetEpisode = entityForActions },
                onReportIssueClick = { reportingEpisode = entityForActions },
                onClick = {
                  val clickProvider =
                    when {
                      ep.isAnimeDoc -> com.example.core.provider.animedoc.AnimeDocVideoProvider.PROVIDER_ID
                      else -> ep.anivexaEpisode?.providerKey
                    }
                  launchPlayer(
                    animeId = summary.id,
                    seasonNumber = ep.seasonNumber,
                    episodeNumber = ep.episodeNumber,
                    providerKey = clickProvider,
                    track = trackPref,
                    providerEpisodeId = ep.anivexaEpisode?.providerEpisodeId,
                  )
                },
                modifier = Modifier.padding(horizontal = 16.dp),
              )
            }
          }
          } // End of Episodes section (Tab 0 & Tab 1)

          // Similar Anime ("اقتباسات / أعمال مشابهة")
          if (selectedDetailTab == 0 && detail.similarAnime.isNotEmpty()) {
            item(key = "detail_similar_anime", contentType = "similar_anime") {
              Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                  text = strings.similarAnime,
                  style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                  color = TextPrimary,
                  modifier = Modifier.padding(horizontal = 16.dp),
                )
                LazyRow(
                  contentPadding = PaddingValues(horizontal = 16.dp),
                  horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                  items(
                    detail.similarAnime,
                    key = { "sim_${it.id}" },
                    contentType = { "poster_card" },
                  ) { sim ->
                    AnimePosterCard(anime = sim, onClick = { onOpenRelatedAnime(sim.id) })
                  }
                }
              }
            }
          }

          // Community Comments Section
          item(key = "detail_comments_header", contentType = "comments_header") {
            Column(
              modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
              verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
              Text(text = strings.commentsLabel, style = MaterialTheme.typography.titleLarge)
              LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                item(key = "comment_ep_all", contentType = "filter_chip") {
                  FilterChip(
                    selected = uiState.commentEpisodeFilter == null,
                    onClick = { viewModel.setCommentEpisodeFilter(null) },
                    label = { Text(strings.allEpisodesLabel) },
                  )
                }
                items(
                  seasonFiltered.take(24),
                  key = { "comment_ep_${it.id}" },
                  contentType = { "filter_chip" },
                ) { ep ->
                  FilterChip(
                    selected = uiState.commentEpisodeFilter == ep.episodeNumber,
                    onClick = { viewModel.setCommentEpisodeFilter(ep.episodeNumber) },
                    label = { Text("EP ${ep.episodeNumber}") },
                  )
                }
              }

              if (currentUserId != null) {
                Surface(
                  color = MaterialTheme.colorScheme.surfaceVariant,
                  shape = RoundedCornerShape(14.dp),
                  border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                ) {
                  Column(
                    modifier = Modifier.padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                  ) {
                    OutlinedTextField(
                      value = commentInput,
                      onValueChange = { commentInput = it },
                      placeholder = { Text(strings.addCommentHint) },
                      modifier = Modifier.fillMaxWidth().testTag("comment_input_field"),
                      maxLines = 4,
                    )
                    Row(
                      modifier = Modifier.fillMaxWidth(),
                      verticalAlignment = Alignment.CenterVertically,
                      horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                      Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(
                          checked = isSpoilerInput,
                          onCheckedChange = { isSpoilerInput = it },
                        )
                        Text(strings.markAsSpoiler, style = MaterialTheme.typography.bodyMedium)
                      }
                      Button(
                        onClick = {
                          if (commentInput.isNotBlank()) {
                            viewModel.postComment(currentUserId, commentInput, isSpoilerInput)
                            commentInput = ""
                            isSpoilerInput = false
                          }
                        },
                        modifier = Modifier.testTag("post_comment_button"),
                      ) {
                        Text(strings.postComment)
                      }
                    }
                  }
                }
              } else {
                OutlinedButton(onClick = onRequireAuth, modifier = Modifier.fillMaxWidth()) {
                  Text(strings.signInRequired)
                }
              }
            }
          }

          items(
            topComments,
            key = { it.id },
            contentType = { "comment_card" },
          ) { comment ->
            CommentItemCard(
              comment = comment,
              replies = repliesByParent[comment.id].orEmpty().sortedBy { it.createdAt },
              currentUserId = currentUserId,
              isAdmin = isAdmin,
              onLike = { targetId ->
                if (currentUserId == null) onRequireAuth()
                else viewModel.toggleLike(currentUserId, targetId)
              },
              onReply = {
                if (currentUserId == null) onRequireAuth()
                else replyingToComment = comment
              },
              onDelete = { targetId -> currentUserId?.let { viewModel.deleteComment(it, targetId) } },
              onReport = { target ->
                if (currentUserId == null) onRequireAuth() else reportingComment = target
              },
              onOpenUser = onOpenUserProfile,
              modifier = Modifier.padding(horizontal = 16.dp),
            )
          }
        }
      }
    }
  }

    selectedCharacterSheet?.let { ch ->
      val detail = uiState.detail
      if (detail != null) {
        val baseHearts = remember(ch.id) { deterministicCharacterBaseHearts(ch.id) }
        CharacterDetailSheet(
          character = ch,
          isFavorited = ch.id in favoriteCharacterIds,
          commentsCount = visibleComments.size,
          currentAnime = detail.summary,
          relatedSeasons = detail.relatedSeasons,
          onToggleFavorite = { viewModel.toggleFavoriteCharacter(ch, baseHearts) },
          onJumpToComments = {
            selectedDetailTab = 0
            scope.launch { listState.animateScrollToItem(10) }
          },
          onOpenAnime = onOpenRelatedAnime,
          onDismiss = { selectedCharacterSheet = null },
        )
      }
    }

    if (showAllCharactersDialog && uiState.detail != null) {
      val chars = uiState.detail!!.characters
      Dialog(
        onDismissRequest = { showAllCharactersDialog = false },
        properties = DialogProperties(usePlatformDefaultWidth = false),
      ) {
        Column(
          modifier = Modifier.fillMaxSize().background(SunsetCanvas).padding(16.dp),
          verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
          Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
          ) {
            IconButton(onClick = { showAllCharactersDialog = false }) {
              Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back", tint = TextPrimary)
            }
            Text("جميع الشخصيات (${chars.size})", style = MaterialTheme.typography.titleLarge, color = TextPrimary)
            Spacer(modifier = Modifier.width(48.dp))
          }
          LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            items(chars, key = { "all_ch_${it.id}" }) { ch ->
              val isFav = ch.id in favoriteCharacterIds
              val baseHearts = deterministicCharacterBaseHearts(ch.id)
              Surface(
                onClick = {
                  showAllCharactersDialog = false
                  selectedCharacterSheet = ch
                },
                shape = RoundedCornerShape(14.dp),
                color = SunsetCardSurface,
                border = BorderStroke(1.dp, SunsetBorder),
                modifier = Modifier.fillMaxWidth(),
              ) {
                Row(
                  modifier = Modifier.padding(10.dp),
                  verticalAlignment = Alignment.CenterVertically,
                  horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                  AsyncImage(
                    model = ch.imageUrl,
                    contentDescription = ch.name,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.width(56.dp).height(76.dp).clip(RoundedCornerShape(10.dp)),
                  )
                  Column(modifier = Modifier.weight(1f)) {
                    Text(ch.name, fontWeight = FontWeight.Bold, color = TextPrimary)
                    Text(ch.role.replace("_", " "), style = MaterialTheme.typography.labelSmall, color = SunsetRoseTextSecondary)
                  }
                  IconButton(onClick = { viewModel.toggleFavoriteCharacter(ch, baseHearts) }) {
                    Icon(
                      imageVector = if (isFav) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                      contentDescription = null,
                      tint = SunsetCrimson,
                    )
                  }
                }
              }
            }
          }
        }
      }
    }

  if (showRatingDialog && currentUserId != null) {
    var selectedScore by remember { mutableIntStateOf(userRating ?: 8) }
    AlertDialog(
      onDismissRequest = { showRatingDialog = false },
      title = { Text(strings.rateAnime) },
      text = {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
          Text(text = "$selectedScore / 10", style = MaterialTheme.typography.headlineMedium, color = AmberGold)
          FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            (1..10).forEach { score ->
              FilterChip(
                selected = selectedScore == score,
                onClick = { selectedScore = score },
                label = { Text(score.toString()) },
              )
            }
          }
        }
      },
      confirmButton = {
        Button(
          onClick = {
            viewModel.rateAnime(currentUserId, selectedScore)
            showRatingDialog = false
          }
        ) {
          Text(strings.saveButton)
        }
      },
      dismissButton = {
        TextButton(onClick = { showRatingDialog = false }) { Text(strings.cancelButton) }
      },
    )
  }

  if (replyingToComment != null && currentUserId != null) {
    AlertDialog(
      onDismissRequest = { replyingToComment = null },
      title = { Text("${strings.replyAction} • ${replyingToComment!!.username}") },
      text = {
        OutlinedTextField(
          value = replyInput,
          onValueChange = { replyInput = it },
          placeholder = { Text(strings.writeReplyHint) },
          modifier = Modifier.fillMaxWidth(),
          maxLines = 4,
        )
      },
      confirmButton = {
        Button(
          onClick = {
            if (replyInput.isNotBlank()) {
              viewModel.postComment(
                userId = currentUserId,
                content = replyInput,
                isSpoiler = false,
                parentCommentId = replyingToComment!!.id,
              )
              replyInput = ""
              replyingToComment = null
            }
          }
        ) {
          Text(strings.postComment)
        }
      },
      dismissButton = {
        TextButton(onClick = { replyingToComment = null }) { Text(strings.cancelButton) }
      },
    )
  }

  if (reportingComment != null && currentUserId != null) {
    var reasonText by remember { mutableStateOf("") }
    AlertDialog(
      onDismissRequest = { reportingComment = null },
      title = { Text(strings.reportComment) },
      text = {
        OutlinedTextField(
          value = reasonText,
          onValueChange = { reasonText = it },
          placeholder = { Text("Reason...") },
          modifier = Modifier.fillMaxWidth(),
        )
      },
      confirmButton = {
        Button(
          onClick = {
            viewModel.reportComment(currentUserId, reportingComment!!.id, reasonText)
            reportingComment = null
          }
        ) {
          Text(strings.reportComment)
        }
      },
      dismissButton = {
        TextButton(onClick = { reportingComment = null }) { Text(strings.cancelButton) }
      },
    )
  }

  sourceSheetEpisode?.let { ep ->
    val epKey = "${ep.seasonNumber}_${ep.episodeNumber}"
    val epSources =
      sources.filter {
        it.seasonNumber == ep.seasonNumber &&
          it.episodeNumber == ep.episodeNumber &&
          SourceStatus.entries.firstOrNull { st -> st.name == it.status }?.isPlayable() == true
      }
    ModalBottomSheet(onDismissRequest = { sourceSheetEpisode = null }) {
      Column(
        modifier = Modifier.fillMaxWidth().padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        Text(
          text = "مصادر الحلقة ${ep.episodeNumber} (الموسم ${ep.seasonNumber})",
          style = MaterialTheme.typography.titleLarge,
          fontWeight = FontWeight.Bold,
        )
        if (epSources.isEmpty()) {
          Text(
            text = "لا توجد مصادر مفعّلة لهذه الحلقة حالياً.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        } else {
          epSources.forEach { src ->
            val h = sourceHealthStatuses[src.id]
            val (badgeLabel, badgeColor) = resolveSourceBadge(h)
            Surface(
              onClick = {
                sourceSheetEpisode = null
                onWatchEpisode(ep.animeId, ep.seasonNumber, ep.episodeNumber)
              },
              shape = RoundedCornerShape(12.dp),
              color = MaterialTheme.colorScheme.surfaceVariant,
              border = BorderStroke(1.dp, badgeColor.copy(alpha = 0.45f)),
              modifier = Modifier.fillMaxWidth(),
            ) {
              Row(
                modifier = Modifier.padding(12.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
              ) {
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                  Text(src.sourceName, fontWeight = FontWeight.Bold)
                  Text(
                    text = "${src.sourceType} • ${src.quality} • ${src.language}/${src.subtitleLanguage}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                  )
                }
                Surface(
                  shape = RoundedCornerShape(8.dp),
                  color = badgeColor.copy(alpha = 0.16f),
                ) {
                  Text(
                    text = badgeLabel,
                    style = MaterialTheme.typography.labelSmall,
                    color = badgeColor,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                  )
                }
              }
            }
          }
        }
        Spacer(modifier = Modifier.height(12.dp))
      }
    }
  }

  reportingEpisode?.let { ep ->
    val epSources =
      sources.filter { it.seasonNumber == ep.seasonNumber && it.episodeNumber == ep.episodeNumber }
    val primarySrc = epSources.firstOrNull { it.isPrimary } ?: epSources.firstOrNull()
    var selectedReason by remember(ep.id) { mutableStateOf(EpisodeReportReasons.PLAYBACK_FAILED) }
    var noteText by remember(ep.id) { mutableStateOf("") }
    val reasons =
      listOf(
        EpisodeReportReasons.PLAYBACK_FAILED,
        EpisodeReportReasons.BROKEN_EMBED,
        EpisodeReportReasons.AUDIO_SUBTITLE_ISSUE,
        EpisodeReportReasons.WRONG_EPISODE,
        EpisodeReportReasons.SLOW_OR_BUFFERING,
      )
    AlertDialog(
      onDismissRequest = { reportingEpisode = null },
      title = { Text("الإبلاغ عن مشكلة في الحلقة ${ep.episodeNumber}") },
      text = {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
          reasons.forEach { code ->
            Row(
              modifier = Modifier.fillMaxWidth().clickable { selectedReason = code },
              verticalAlignment = Alignment.CenterVertically,
            ) {
              RadioButton(
                selected = selectedReason == code,
                onClick = { selectedReason = code },
              )
              Text(
                text = EpisodeReportReasons.labelAr(code),
                style = MaterialTheme.typography.bodyMedium,
              )
            }
          }
          OutlinedTextField(
            value = noteText,
            onValueChange = { noteText = it },
            label = { Text("ملاحظة إضافية (اختياري)") },
            maxLines = 3,
            modifier = Modifier.fillMaxWidth(),
          )
        }
      },
      confirmButton = {
        Button(
          onClick = {
            viewModel.submitEpisodeIssueReport(
              reporterUserId = currentUserId,
              seasonNumber = ep.seasonNumber,
              episodeNumber = ep.episodeNumber,
              sourceId = primarySrc?.id,
              reasonCode = selectedReason,
              note = noteText,
            )
            reportingEpisode = null
          }
        ) {
          Text("إرسال البلاغ")
        }
      },
      dismissButton = {
        TextButton(onClick = { reportingEpisode = null }) { Text(strings.cancelButton) }
      },
    )
  }
}

@Composable
private fun AnimeStatRow(
  icon: androidx.compose.ui.graphics.vector.ImageVector,
  tint: Color,
  label: String,
  valueText: String,
) {
  Row(
    modifier = Modifier.fillMaxWidth(),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(8.dp),
  ) {
    Surface(
      shape = RoundedCornerShape(6.dp),
      color = tint.copy(alpha = 0.2f),
      modifier = Modifier.size(22.dp),
    ) {
      Box(contentAlignment = Alignment.Center) {
        Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(13.dp))
      }
    }
    Text(
      text = "$label: $valueText",
      style = MaterialTheme.typography.labelMedium,
      color = SunsetRoseTextSecondary,
      maxLines = 1,
      overflow = TextOverflow.Ellipsis,
    )
  }
}

private fun resolveSourceBadge(status: SourceHealthStatusEntity?): Pair<String, Color> =
  when (status?.healthState) {
    SourceHealthState.ACCESSIBLE_VERIFIED.name -> "مصدر موثّق" to EmeraldSuccess
    SourceHealthState.EMBED_REACHABLE.name -> "تضمين متاح" to ElectricBlue
    SourceHealthState.TEMPORARILY_UNAVAILABLE.name,
    SourceHealthState.TIMED_OUT.name -> "غير متاح مؤقتاً" to AmberGold
    SourceHealthState.FAILED.name,
    SourceHealthState.UNSUPPORTED.name -> "تحت المراجعة" to CrimsonError
    else -> "غير مفحوص" to Color(0xFF94A3B8)
  }

private data class DisplayEpisodeItem(
  val id: String,
  val animeId: Long,
  val seasonNumber: Int,
  val episodeNumber: Int,
  val episodeNumberLabel: String,
  val title: String?,
  val thumbnailUrl: String?,
  val airDate: String?,
  val isSubbed: Boolean?,
  val isDubbed: Boolean?,
  val roomEpisode: EpisodeEntity?,
  val anivexaEpisode: AnivexaNormalizedEpisode?,
  val isAnimeDoc: Boolean = false,
  val isAnimeDocVipLocked: Boolean = false,
)

@Composable
private fun EpisodeRowCard(
  episode: DisplayEpisodeItem,
  progress: WatchProgressEntity?,
  download: DownloadEntity?,
  episodeSources: List<VideoSourceEntity>,
  hasAnyRegisteredSource: Boolean,
  sourceHealthStatuses: Map<String, SourceHealthStatusEntity>,
  hasDownloadableSource: Boolean,
  onDownloadClick: () -> Unit,
  onOpenSourcesSheet: () -> Unit,
  onReportIssueClick: () -> Unit,
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val strings = LocalAnimoraStrings.current
  val fraction =
    if (progress != null && progress.durationMs > 0L) {
      (progress.positionMs.toFloat() / progress.durationMs.toFloat()).coerceIn(0f, 1f)
    } else 0f

  val primarySource = episodeSources.firstOrNull { it.isPrimary } ?: episodeSources.firstOrNull()
  val primaryHealth = primarySource?.let { sourceHealthStatuses[it.id] }
  val (healthLabel, healthColor) =
    when {
      episodeSources.isNotEmpty() -> resolveSourceBadge(primaryHealth)
      episode.isAnimeDoc && episode.isAnimeDocVipLocked ->
        "مقفل VIP • البديل متاح" to AmberGold
      episode.isAnimeDoc ->
        "عبر AnimeDoc" to EmeraldSuccess
      episode.anivexaEpisode != null ->
        "عبر ${anivexaProviderDisplayName(episode.anivexaEpisode.providerKey)}" to ElectricBlue
      hasAnyRegisteredSource -> "مصدر معطّل" to Color(0xFF94A3B8)
      else -> "لا توجد مصادر" to Color(0xFF94A3B8)
    }

  Surface(
    modifier =
      modifier
        .fillMaxWidth()
        .clip(RoundedCornerShape(14.dp))
        .clickable(onClick = onClick)
        .testTag("episode_row_${episode.episodeNumber}"),
    color = MaterialTheme.colorScheme.surfaceVariant,
    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
  ) {
    Column {
      Row(
        modifier = Modifier.padding(10.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Box(
          modifier =
            Modifier.width(104.dp)
              .height(64.dp)
              .clip(RoundedCornerShape(10.dp))
              .background(MaterialTheme.colorScheme.surfaceContainerHigh)
        ) {
          val thumbContext = LocalContext.current
          val thumbRequest =
            remember(episode.thumbnailUrl) {
              ImageRequest.Builder(thumbContext)
                .data(episode.thumbnailUrl)
                .size(320, 196)
                .crossfade(120)
                .build()
            }
          AsyncImage(
            model = thumbRequest,
            contentDescription = episode.title ?: episode.episodeNumberLabel,
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize(),
          )
          Icon(
            Icons.Rounded.PlayArrow,
            contentDescription = null,
            tint = TextPrimary,
            modifier = Modifier.align(Alignment.Center).size(28.dp),
          )
        }
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
          Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
          ) {
            Text(
              text = episode.episodeNumberLabel,
              style = MaterialTheme.typography.labelLarge,
              color = MaterialTheme.colorScheme.primary,
            )
            if (progress?.completed == true) {
              Icon(
                Icons.Rounded.CheckCircle,
                contentDescription = strings.watchedBadge,
                tint = EmeraldSuccess,
                modifier = Modifier.size(16.dp),
              )
            }
            Surface(
              color = healthColor.copy(alpha = 0.16f),
              shape = RoundedCornerShape(4.dp),
            ) {
              Text(
                text = healthLabel,
                style = MaterialTheme.typography.labelSmall,
                color = healthColor,
                modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp),
              )
            }
            if (episode.isSubbed == true) {
              Surface(
                color = EmeraldSuccess.copy(alpha = 0.16f),
                shape = RoundedCornerShape(4.dp),
              ) {
                Text(
                  text = "SUB",
                  style = MaterialTheme.typography.labelSmall,
                  color = EmeraldSuccess,
                  modifier = Modifier.padding(horizontal = 4.dp, vertical = 1.dp),
                )
              }
            }
            if (episode.isDubbed == true) {
              Surface(
                color = AmberGold.copy(alpha = 0.16f),
                shape = RoundedCornerShape(4.dp),
              ) {
                Text(
                  text = "DUB",
                  style = MaterialTheme.typography.labelSmall,
                  color = AmberGold,
                  modifier = Modifier.padding(horizontal = 4.dp, vertical = 1.dp),
                )
              }
            }
          }
          if (!episode.title.isNullOrBlank()) {
            Text(
              text = episode.title,
              style = MaterialTheme.typography.bodyMedium,
              color = MaterialTheme.colorScheme.onSurface,
              maxLines = 2,
              overflow = TextOverflow.Ellipsis,
            )
          }
          val metaLine =
            listOfNotNull(
              primarySource?.let { "${it.quality} • ${it.language}/${it.subtitleLanguage}" },
              if (episodeSources.size > 1) "${episodeSources.size} مصادر" else null,
              episode.airDate,
            ).joinToString(" • ")
          if (metaLine.isNotBlank()) {
            Text(
              text = metaLine,
              style = MaterialTheme.typography.labelSmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
            )
          }
        }

        Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(4.dp)) {
          Row(verticalAlignment = Alignment.CenterVertically) {
            if (episodeSources.isNotEmpty()) {
              IconButton(
                onClick = onOpenSourcesSheet,
                modifier = Modifier.size(40.dp).testTag("episode_sources_btn_${episode.episodeNumber}"),
              ) {
                Icon(
                  Icons.Rounded.Layers,
                  contentDescription = "اختيار المصدر",
                  tint = MaterialTheme.colorScheme.secondary,
                  modifier = Modifier.size(20.dp),
                )
              }
            }
            IconButton(
              onClick = onReportIssueClick,
              modifier = Modifier.size(40.dp).testTag("episode_report_btn_${episode.episodeNumber}"),
            ) {
              Icon(
                Icons.Rounded.BugReport,
                contentDescription = "إبلاغ عن مشكلة في الحلقة",
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(19.dp),
              )
            }
          }
          if (download?.status == DownloadStatus.COMPLETED.name) {
            Icon(
              Icons.Rounded.DownloadDone,
              contentDescription = strings.downloadCompleteBadge,
              tint = EmeraldSuccess,
              modifier = Modifier.size(22.dp),
            )
          } else if (download?.status == DownloadStatus.DOWNLOADING.name ||
            download?.status == DownloadStatus.QUEUED.name
          ) {
            CircularProgressIndicator(
              modifier = Modifier.size(22.dp),
              strokeWidth = 2.5.dp,
              color = MaterialTheme.colorScheme.primary,
            )
          } else if (hasDownloadableSource) {
            IconButton(onClick = onDownloadClick, modifier = Modifier.size(40.dp)) {
              Icon(
                Icons.Rounded.Download,
                contentDescription = strings.downloadEpisodeAction,
                tint = MaterialTheme.colorScheme.primary,
              )
            }
          }
        }
      }
      if (fraction > 0f) {
        LinearProgressIndicator(
          progress = { fraction },
          modifier = Modifier.fillMaxWidth().height(3.dp),
          color = if (progress?.completed == true) EmeraldSuccess else MaterialTheme.colorScheme.primary,
          trackColor = MaterialTheme.colorScheme.surfaceContainerHigh,
        )
      }
    }
  }
}

@Composable
private fun CommentItemCard(
  comment: CommentEntity,
  replies: List<CommentEntity>,
  currentUserId: String?,
  isAdmin: Boolean,
  onLike: (String) -> Unit,
  onReply: () -> Unit,
  onDelete: (String) -> Unit,
  onReport: (CommentEntity) -> Unit,
  onOpenUser: (String) -> Unit,
  modifier: Modifier = Modifier,
) {
  val strings = LocalAnimoraStrings.current
  var spoilerRevealed by remember(comment.id) { mutableStateOf(!comment.isSpoiler) }
  val isLiked =
    currentUserId != null &&
      comment.likedByCsv.split(",").any { it.trim() == currentUserId }

  Surface(
    modifier = modifier.fillMaxWidth(),
    shape = RoundedCornerShape(14.dp),
    color = MaterialTheme.colorScheme.surfaceVariant,
    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
  ) {
    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
      ) {
        Row(
          modifier = Modifier.clickable { onOpenUser(comment.userId) },
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
          if (!comment.userAvatarUrl.isNullOrBlank()) {
            AsyncImage(
              model = comment.userAvatarUrl,
              contentDescription = comment.username,
              contentScale = ContentScale.Crop,
              modifier = Modifier.size(34.dp).clip(CircleShape),
            )
          } else {
            Surface(modifier = Modifier.size(34.dp), shape = CircleShape, color = RoyalViolet) {
              Icon(
                Icons.Rounded.Person,
                contentDescription = comment.username,
                tint = TextPrimary,
                modifier = Modifier.padding(6.dp),
              )
            }
          }
          Column {
            Text(
              text = comment.username,
              style = MaterialTheme.typography.labelLarge,
              color = MaterialTheme.colorScheme.onSurface,
            )
            if (comment.episodeNumber != null) {
              Text(
                text = "${strings.episodeNumberLabel} ${comment.episodeNumber}",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.primary,
              )
            }
          }
        }
        Row {
          IconButton(onClick = { onLike(comment.id) }, modifier = Modifier.size(36.dp)) {
            Icon(
              Icons.Rounded.ThumbUp,
              contentDescription = null,
              tint =
                if (isLiked) MaterialTheme.colorScheme.primary
                else MaterialTheme.colorScheme.onSurfaceVariant,
              modifier = Modifier.size(18.dp),
            )
          }
          Text(
            text = comment.likesCount.toString(),
            style = MaterialTheme.typography.labelMedium,
            modifier = Modifier.align(Alignment.CenterVertically),
          )
          IconButton(onClick = onReply, modifier = Modifier.size(36.dp)) {
            Icon(
              Icons.AutoMirrored.Rounded.Reply,
              contentDescription = strings.replyAction,
              tint = MaterialTheme.colorScheme.onSurfaceVariant,
              modifier = Modifier.size(18.dp),
            )
          }
          IconButton(onClick = { onReport(comment) }, modifier = Modifier.size(36.dp)) {
            Icon(
              Icons.Rounded.Flag,
              contentDescription = strings.reportComment,
              tint = MaterialTheme.colorScheme.onSurfaceVariant,
              modifier = Modifier.size(18.dp),
            )
          }
          if (currentUserId == comment.userId || isAdmin) {
            IconButton(onClick = { onDelete(comment.id) }, modifier = Modifier.size(36.dp)) {
              Icon(
                Icons.Rounded.DeleteOutline,
                contentDescription = strings.deleteComment,
                tint = CrimsonError,
                modifier = Modifier.size(18.dp),
              )
            }
          }
        }
      }

      if (comment.isSpoiler && !spoilerRevealed) {
        Surface(
          onClick = { spoilerRevealed = true },
          shape = RoundedCornerShape(10.dp),
          color = CrimsonError.copy(alpha = 0.14f),
          border = BorderStroke(1.dp, CrimsonError.copy(alpha = 0.4f)),
          modifier = Modifier.fillMaxWidth(),
        ) {
          Row(
            modifier = Modifier.padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            Icon(Icons.Rounded.VisibilityOff, contentDescription = null, tint = CrimsonError)
            Column {
              Text(strings.spoilerWarning, style = MaterialTheme.typography.labelLarge, color = CrimsonError)
              Text(
                strings.tapToReveal,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
            }
          }
        }
      } else {
        Text(
          text = comment.content,
          style = MaterialTheme.typography.bodyMedium,
          color = MaterialTheme.colorScheme.onSurface,
        )
        if (comment.isSpoiler) {
          TextButton(onClick = { spoilerRevealed = false }, contentPadding = PaddingValues(0.dp)) {
            Icon(Icons.Rounded.Visibility, contentDescription = null, modifier = Modifier.size(16.dp))
            Spacer(modifier = Modifier.width(4.dp))
            Text("Spoiler", style = MaterialTheme.typography.labelSmall)
          }
        }
      }

      if (replies.isNotEmpty()) {
        Column(
          modifier = Modifier.fillMaxWidth().padding(start = 12.dp, top = 4.dp),
          verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
          replies.forEach { reply ->
            Surface(
              shape = RoundedCornerShape(10.dp),
              color = MaterialTheme.colorScheme.surfaceContainerHigh,
              modifier = Modifier.fillMaxWidth(),
            ) {
              Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Row(
                  modifier = Modifier.fillMaxWidth(),
                  horizontalArrangement = Arrangement.SpaceBetween,
                  verticalAlignment = Alignment.CenterVertically,
                ) {
                  Text(
                    text = reply.username,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.clickable { onOpenUser(reply.userId) },
                  )
                  if (currentUserId == reply.userId || isAdmin) {
                    IconButton(onClick = { onDelete(reply.id) }, modifier = Modifier.size(28.dp)) {
                      Icon(
                        Icons.Rounded.DeleteOutline,
                        contentDescription = strings.deleteComment,
                        tint = CrimsonError,
                        modifier = Modifier.size(16.dp),
                      )
                    }
                  }
                }
                Text(
                  reply.content,
                  style = MaterialTheme.typography.bodySmall,
                  color = MaterialTheme.colorScheme.onSurface,
                )
              }
            }
          }
        }
      }
    }
  }
}
