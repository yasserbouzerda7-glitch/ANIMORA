package com.example.ui.screens.detail

import android.content.Intent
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.Reply
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.BookmarkBorder
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.Flag
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.PlayArrow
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
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import com.example.core.i18n.LocalAnimoraStrings
import com.example.data.local.CommentEntity
import com.example.data.local.EpisodeEntity
import com.example.data.local.WatchProgressEntity
import com.example.data.local.WatchlistStatus
import com.example.ui.components.AnimePosterCard
import com.example.ui.components.DetailSkeleton
import com.example.ui.components.ErrorRetryCard
import com.example.ui.theme.AmberGold
import com.example.ui.theme.CrimsonError
import com.example.ui.theme.ElectricBlue
import com.example.ui.theme.ElevatedNight
import com.example.ui.theme.EmeraldSuccess
import com.example.ui.theme.ObsidianBlack
import com.example.ui.theme.RoyalViolet
import com.example.ui.theme.SurfaceBorder
import com.example.ui.theme.SurfaceGlass
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary

@OptIn(ExperimentalLayoutApi::class)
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
) {
  val strings = LocalAnimoraStrings.current
  val uiState by viewModel.uiState.collectAsStateWithLifecycle()
  val episodes by viewModel.episodes.collectAsStateWithLifecycle()
  val sources by viewModel.sources.collectAsStateWithLifecycle()
  val isFavorite by viewModel.isFavorite.collectAsStateWithLifecycle()
  val watchlistStatus by viewModel.watchlistStatus.collectAsStateWithLifecycle()
  val userRating by viewModel.userRating.collectAsStateWithLifecycle()
  val progressList by viewModel.episodeProgress.collectAsStateWithLifecycle()
  val comments by viewModel.comments.collectAsStateWithLifecycle()

  val context = LocalContext.current
  val snackbarHostState = remember { SnackbarHostState() }
  var showRatingDialog by remember { mutableStateOf(false) }
  var showWatchlistMenu by remember { mutableStateOf(false) }
  var reportingComment by remember { mutableStateOf<CommentEntity?>(null) }
  var replyingToComment by remember { mutableStateOf<CommentEntity?>(null) }
  var replyInput by remember { mutableStateOf("") }
  var commentInput by remember { mutableStateOf("") }
  var isSpoilerInput by remember { mutableStateOf(false) }

  LaunchedEffect(uiState.feedbackMessage) {
    uiState.feedbackMessage?.let {
      snackbarHostState.showSnackbar(it)
      viewModel.clearFeedback()
    }
  }

  Scaffold(
    snackbarHost = { SnackbarHost(snackbarHostState) },
    containerColor = ObsidianBlack,
  ) { innerPadding ->
    when {
      uiState.isLoading -> DetailSkeleton(modifier = Modifier.padding(innerPadding))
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
        val availableSeasons =
          episodes.map { it.seasonNumber }.distinct().ifEmpty { listOf(1) }.sorted()
        val filteredEpisodes = episodes.filter { it.seasonNumber == uiState.selectedSeason }
        val progressMap = progressList.associateBy { "${it.seasonNumber}_${it.episodeNumber}" }
        val sourceEpisodeKeys =
          sources.filter { it.status == "ACTIVE" }.map { "${it.seasonNumber}_${it.episodeNumber}" }.toSet()

        val nextToWatchEpisode =
          filteredEpisodes.firstOrNull { ep ->
            progressMap["${ep.seasonNumber}_${ep.episodeNumber}"]?.completed != true
          } ?: filteredEpisodes.firstOrNull()

        LazyColumn(
          modifier = Modifier.fillMaxSize().padding(innerPadding),
          contentPadding = PaddingValues(bottom = 36.dp),
          verticalArrangement = Arrangement.spacedBy(18.dp),
        ) {
          // Cinematic Banner + Back Button
          item {
            Box(modifier = Modifier.fillMaxWidth().height(250.dp)) {
              AsyncImage(
                model = summary.bannerImageUrl ?: summary.coverImageUrl,
                contentDescription = summary.title,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
              )
              Box(
                modifier =
                  Modifier.fillMaxSize()
                    .background(
                      Brush.verticalGradient(
                        listOf(
                          ObsidianBlack.copy(alpha = 0.55f),
                          Color.Transparent,
                          ObsidianBlack,
                        )
                      )
                    )
              )
              IconButton(
                onClick = onBack,
                modifier =
                  Modifier.padding(12.dp)
                    .size(48.dp)
                    .clip(CircleShape)
                    .background(ObsidianBlack.copy(alpha = 0.65f))
                    .testTag("detail_back_button"),
              ) {
                Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back", tint = TextPrimary)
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
                  Modifier.align(Alignment.TopEnd)
                    .padding(12.dp)
                    .size(48.dp)
                    .clip(CircleShape)
                    .background(ObsidianBlack.copy(alpha = 0.65f))
                    .testTag("detail_share_button"),
              ) {
                Icon(Icons.Rounded.Share, contentDescription = strings.shareAnime, tint = TextPrimary)
              }
            }
          }

          // Poster & Metadata Header
          item {
            Row(
              modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
              horizontalArrangement = Arrangement.spacedBy(14.dp),
            ) {
              AsyncImage(
                model = summary.coverImageUrl,
                contentDescription = summary.title,
                contentScale = ContentScale.Crop,
                modifier =
                  Modifier.width(114.dp)
                    .height(166.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(ElevatedNight),
              )
              Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(6.dp),
              ) {
                Text(
                  text = summary.title,
                  style = MaterialTheme.typography.headlineMedium,
                  color = TextPrimary,
                )
                if (!summary.titleNative.isNullOrBlank()) {
                  Text(
                    text = summary.titleNative,
                    style = MaterialTheme.typography.bodyMedium,
                    color = TextSecondary,
                  )
                }
                Row(
                  verticalAlignment = Alignment.CenterVertically,
                  horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                  if (summary.averageScore > 0) {
                    Icon(Icons.Rounded.Star, contentDescription = null, tint = AmberGold, modifier = Modifier.size(16.dp))
                    Text(
                      text = String.format("%.1f / 10", summary.averageScore / 10.0),
                      style = MaterialTheme.typography.labelLarge,
                      color = AmberGold,
                    )
                  }
                  Text(
                    text = listOfNotNull(summary.format, summary.seasonYear?.toString()).joinToString(" • "),
                    style = MaterialTheme.typography.bodyMedium,
                    color = ElectricBlue,
                  )
                }
                Text(
                  text = "${strings.statusLabel}: ${summary.status.replace("_", " ")}",
                  style = MaterialTheme.typography.bodyMedium,
                  color = TextSecondary,
                )
                if (!summary.studio.isNullOrBlank()) {
                  Text(
                    text = "${strings.studioLabel}: ${summary.studio}",
                    style = MaterialTheme.typography.bodyMedium,
                    color = TextSecondary,
                  )
                }
                if (summary.episodesCount != null) {
                  Text(
                    text = "${strings.episodesLabel}: ${summary.episodesCount}",
                    style = MaterialTheme.typography.bodyMedium,
                    color = TextSecondary,
                  )
                }
              }
            }
          }

          // Action Bar: Watch, Favorite, Watchlist, Rate
          item {
            Column(
              modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
              verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
              Button(
                onClick = {
                  val targetEp = nextToWatchEpisode?.episodeNumber ?: 1
                  val targetSeason = nextToWatchEpisode?.seasonNumber ?: uiState.selectedSeason
                  onWatchEpisode(summary.id, targetSeason, targetEp)
                },
                modifier = Modifier.fillMaxWidth().height(50.dp).testTag("detail_watch_button"),
                colors = ButtonDefaults.buttonColors(containerColor = ElectricBlue, contentColor = ObsidianBlack),
                shape = RoundedCornerShape(14.dp),
              ) {
                Icon(Icons.Rounded.PlayArrow, contentDescription = null)
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                  text =
                    if (nextToWatchEpisode != null) {
                      "${strings.watchNow} • ${strings.episodeNumberLabel} ${nextToWatchEpisode.episodeNumber}"
                    } else {
                      strings.watchNow
                    },
                  fontWeight = FontWeight.Bold,
                )
              }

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
                  border = BorderStroke(1.dp, if (isFavorite) CrimsonError else SurfaceBorder),
                ) {
                  Icon(
                    imageVector = if (isFavorite) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                    contentDescription = null,
                    tint = if (isFavorite) CrimsonError else TextPrimary,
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
                    border = BorderStroke(1.dp, if (watchlistStatus != null) ElectricBlue else SurfaceBorder),
                  ) {
                    Icon(
                      imageVector =
                        if (watchlistStatus != null) Icons.Rounded.Bookmark else Icons.Rounded.BookmarkBorder,
                      contentDescription = null,
                      tint = if (watchlistStatus != null) ElectricBlue else TextPrimary,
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
                  border = BorderStroke(1.dp, if (userRating != null) AmberGold else SurfaceBorder),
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
            }
          }

          // Genres & Synopsis
          item {
            Column(
              modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
              verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
              FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                summary.genres.forEach { genre ->
                  AssistChip(onClick = {}, label = { Text(genre) })
                }
              }
              if (summary.synopsis.isNotBlank()) {
                Text(
                  text = summary.synopsis,
                  style = MaterialTheme.typography.bodyLarge,
                  color = TextSecondary,
                )
              }
            }
          }

          // Characters
          if (detail.characters.isNotEmpty()) {
            item {
              Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                  text = strings.charactersLabel,
                  style = MaterialTheme.typography.titleLarge,
                  modifier = Modifier.padding(horizontal = 16.dp),
                )
                LazyRow(
                  contentPadding = PaddingValues(horizontal = 16.dp),
                  horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                  items(detail.characters, key = { it.id }) { char ->
                    Column(
                      modifier = Modifier.width(88.dp),
                      horizontalAlignment = Alignment.CenterHorizontally,
                      verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                      AsyncImage(
                        model = char.imageUrl,
                        contentDescription = char.name,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.size(72.dp).clip(CircleShape).background(ElevatedNight),
                      )
                      Text(
                        text = char.name,
                        style = MaterialTheme.typography.labelSmall,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                      )
                    }
                  }
                }
              }
            }
          }

          // Related Seasons / Sequels
          if (detail.relatedSeasons.isNotEmpty()) {
            item {
              Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                  text = strings.seasonsAndRelations,
                  style = MaterialTheme.typography.titleLarge,
                  modifier = Modifier.padding(horizontal = 16.dp),
                )
                LazyRow(
                  contentPadding = PaddingValues(horizontal = 16.dp),
                  horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                  items(detail.relatedSeasons, key = { it.relatedAnimeId }) { rel ->
                    Surface(
                      modifier =
                        Modifier.width(190.dp)
                          .clip(RoundedCornerShape(14.dp))
                          .clickable { onOpenRelatedAnime(rel.relatedAnimeId) },
                      color = ElevatedNight,
                      border = BorderStroke(1.dp, SurfaceBorder),
                    ) {
                      Row(
                        modifier = Modifier.padding(10.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                      ) {
                        AsyncImage(
                          model = rel.coverImageUrl,
                          contentDescription = rel.title,
                          contentScale = ContentScale.Crop,
                          modifier = Modifier.width(48.dp).height(68.dp).clip(RoundedCornerShape(8.dp)),
                        )
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                          Text(
                            text = rel.relationType.replace("_", " "),
                            style = MaterialTheme.typography.labelSmall,
                            color = ElectricBlue,
                          )
                          Text(
                            text = rel.title,
                            style = MaterialTheme.typography.bodyMedium,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                          )
                        }
                      }
                    }
                  }
                }
              }
            }
          }

          // Episodes Header & Season Tabs
          item {
            Column(
              modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
              verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
              Text(text = strings.episodesLabel, style = MaterialTheme.typography.titleLarge)
              if (availableSeasons.size > 1) {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                  items(availableSeasons) { season ->
                    FilterChip(
                      selected = uiState.selectedSeason == season,
                      onClick = { viewModel.selectSeason(season) },
                      label = { Text("${strings.seasonLabel} $season") },
                    )
                  }
                }
              }
            }
          }

          if (filteredEpisodes.isEmpty()) {
            item {
              Surface(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
                shape = RoundedCornerShape(14.dp),
                color = ElevatedNight,
              ) {
                Row(
                  modifier = Modifier.padding(16.dp),
                  verticalAlignment = Alignment.CenterVertically,
                  horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                  Text(
                    text = "${strings.episodeNumberLabel} 1",
                    style = MaterialTheme.typography.titleMedium,
                  )
                  Button(onClick = { onWatchEpisode(summary.id, uiState.selectedSeason, 1) }) {
                    Icon(Icons.Rounded.PlayArrow, contentDescription = null)
                    Text(strings.watchNow)
                  }
                }
              }
            }
          } else {
            items(filteredEpisodes, key = { it.id }) { ep ->
              val prog = progressMap["${ep.seasonNumber}_${ep.episodeNumber}"]
              val hasActiveSource = "${ep.seasonNumber}_${ep.episodeNumber}" in sourceEpisodeKeys
              EpisodeRowCard(
                episode = ep,
                progress = prog,
                hasActiveSource = hasActiveSource,
                onClick = { onWatchEpisode(summary.id, ep.seasonNumber, ep.episodeNumber) },
                modifier = Modifier.padding(horizontal = 16.dp),
              )
            }
          }

          // Similar Anime
          if (detail.similarAnime.isNotEmpty()) {
            item {
              Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                  text = strings.similarAnime,
                  style = MaterialTheme.typography.titleLarge,
                  modifier = Modifier.padding(horizontal = 16.dp),
                )
                LazyRow(
                  contentPadding = PaddingValues(horizontal = 16.dp),
                  horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                  items(detail.similarAnime, key = { "sim_${it.id}" }) { sim ->
                    AnimePosterCard(anime = sim, onClick = { onOpenRelatedAnime(sim.id) })
                  }
                }
              }
            }
          }

          // Community Comments Section
          item {
            Column(
              modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
              verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
              Text(text = strings.commentsLabel, style = MaterialTheme.typography.titleLarge)
              LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                item {
                  FilterChip(
                    selected = uiState.commentEpisodeFilter == null,
                    onClick = { viewModel.setCommentEpisodeFilter(null) },
                    label = { Text(strings.allEpisodesLabel) },
                  )
                }
                items(filteredEpisodes.take(24)) { ep ->
                  FilterChip(
                    selected = uiState.commentEpisodeFilter == ep.episodeNumber,
                    onClick = { viewModel.setCommentEpisodeFilter(ep.episodeNumber) },
                    label = { Text("EP ${ep.episodeNumber}") },
                  )
                }
              }

              if (currentUserId != null) {
                Surface(
                  color = ElevatedNight,
                  shape = RoundedCornerShape(14.dp),
                  border = BorderStroke(1.dp, SurfaceBorder),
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

          val topComments = comments.filter { it.parentCommentId.isNullOrBlank() }
          val repliesByParent =
            comments.filter { !it.parentCommentId.isNullOrBlank() }.groupBy { it.parentCommentId!! }

          items(topComments, key = { it.id }) { comment ->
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
}

@Composable
private fun EpisodeRowCard(
  episode: EpisodeEntity,
  progress: WatchProgressEntity?,
  hasActiveSource: Boolean,
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val strings = LocalAnimoraStrings.current
  val fraction =
    if (progress != null && progress.durationMs > 0L) {
      (progress.positionMs.toFloat() / progress.durationMs.toFloat()).coerceIn(0f, 1f)
    } else 0f

  Surface(
    modifier =
      modifier
        .fillMaxWidth()
        .clip(RoundedCornerShape(14.dp))
        .clickable(onClick = onClick)
        .testTag("episode_row_${episode.episodeNumber}"),
    color = ElevatedNight,
    border = BorderStroke(1.dp, SurfaceBorder),
  ) {
    Column {
      Row(
        modifier = Modifier.padding(10.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Box(
          modifier =
            Modifier.width(104.dp).height(64.dp).clip(RoundedCornerShape(10.dp)).background(SurfaceGlass)
        ) {
          AsyncImage(
            model = episode.thumbnailUrl,
            contentDescription = episode.title ?: "${strings.episodeNumberLabel} ${episode.episodeNumber}",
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
              text = "${strings.episodeNumberLabel} ${episode.episodeNumber}",
              style = MaterialTheme.typography.labelLarge,
              color = ElectricBlue,
            )
            if (progress?.completed == true) {
              Icon(
                Icons.Rounded.CheckCircle,
                contentDescription = strings.watchedBadge,
                tint = EmeraldSuccess,
                modifier = Modifier.size(16.dp),
              )
            }
            if (hasActiveSource) {
              Surface(
                color = EmeraldSuccess.copy(alpha = 0.2f),
                shape = RoundedCornerShape(4.dp),
              ) {
                Text(
                  text = "HD",
                  style = MaterialTheme.typography.labelSmall,
                  color = EmeraldSuccess,
                  modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp),
                )
              }
            }
          }
          if (!episode.title.isNullOrBlank()) {
            Text(
              text = episode.title,
              style = MaterialTheme.typography.bodyMedium,
              color = TextPrimary,
              maxLines = 2,
              overflow = TextOverflow.Ellipsis,
            )
          }
          if (!episode.airDate.isNullOrBlank()) {
            Text(
              text = episode.airDate,
              style = MaterialTheme.typography.labelSmall,
              color = TextSecondary,
            )
          }
        }
      }
      if (fraction > 0f) {
        LinearProgressIndicator(
          progress = { fraction },
          modifier = Modifier.fillMaxWidth().height(3.dp),
          color = if (progress?.completed == true) EmeraldSuccess else ElectricBlue,
          trackColor = SurfaceGlass,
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
    color = ElevatedNight,
    border = BorderStroke(1.dp, SurfaceBorder),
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
                modifier = Modifier.padding(6.dp),
              )
            }
          }
          Column {
            Text(
              text = comment.username,
              style = MaterialTheme.typography.labelLarge,
              color = TextPrimary,
            )
            if (comment.episodeNumber != null) {
              Text(
                text = "${strings.episodeNumberLabel} ${comment.episodeNumber}",
                style = MaterialTheme.typography.labelSmall,
                color = ElectricBlue,
              )
            }
          }
        }
        Row {
          IconButton(onClick = { onLike(comment.id) }, modifier = Modifier.size(36.dp)) {
            Icon(
              Icons.Rounded.ThumbUp,
              contentDescription = null,
              tint = if (isLiked) ElectricBlue else TextSecondary,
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
              tint = TextSecondary,
              modifier = Modifier.size(18.dp),
            )
          }
          IconButton(onClick = { onReport(comment) }, modifier = Modifier.size(36.dp)) {
            Icon(
              Icons.Rounded.Flag,
              contentDescription = strings.reportComment,
              tint = TextSecondary,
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
              Text(strings.tapToReveal, style = MaterialTheme.typography.labelSmall, color = TextSecondary)
            }
          }
        }
      } else {
        Text(
          text = comment.content,
          style = MaterialTheme.typography.bodyMedium,
          color = TextPrimary,
          modifier = if (!spoilerRevealed) Modifier.blur(8.dp) else Modifier,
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
              color = SurfaceGlass,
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
                    color = ElectricBlue,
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
                Text(reply.content, style = MaterialTheme.typography.bodySmall, color = TextPrimary)
              }
            }
          }
        }
      }
    }
  }
}
