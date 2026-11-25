package com.example.ui.screens.community

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Reply
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Flag
import androidx.compose.material.icons.rounded.Forum
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.ThumbUp
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import com.example.core.i18n.LocalAnimoraStrings
import com.example.data.local.CommentEntity
import com.example.ui.components.EmptyStateCard
import com.example.ui.theme.AnimoraBrandViolet
import com.example.ui.theme.CrimsonError
import com.example.ui.theme.ElectricBlue
import com.example.ui.theme.ElevatedNight
import com.example.ui.theme.RoyalViolet
import com.example.ui.theme.SurfaceBorder
import com.example.ui.theme.SurfaceGlass
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary

@Composable
fun CommunityScreen(
  viewModel: CommunityViewModel,
  currentUserId: String?,
  isAdmin: Boolean,
  onOpenAnimeDetail: (Long) -> Unit,
  onOpenUserProfile: (String) -> Unit,
  onRequireAuth: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val strings = LocalAnimoraStrings.current
  val feedItems by viewModel.feedItems.collectAsStateWithLifecycle()
  val animePool by viewModel.cachedAnime.collectAsStateWithLifecycle()
  val feedback by viewModel.feedbackMessage.collectAsStateWithLifecycle()

  val snackbarHostState = remember { SnackbarHostState() }
  var myPostsOnly by remember { mutableStateOf(false) }
  var postText by remember { mutableStateOf("") }
  var postSpoiler by remember { mutableStateOf(false) }
  var selectedAnimeId by remember { mutableLongStateOf(0L) }
  var replyingTo by remember { mutableStateOf<CommentEntity?>(null) }
  var replyText by remember { mutableStateOf("") }
  var reportingComment by remember { mutableStateOf<CommentEntity?>(null) }

  LaunchedEffect(animePool) {
    if (selectedAnimeId == 0L && animePool.isNotEmpty()) {
      selectedAnimeId = animePool.first().id
    }
  }

  LaunchedEffect(feedback) {
    feedback?.let {
      snackbarHostState.showSnackbar(it)
      viewModel.clearFeedback()
    }
  }

  val displayed =
    if (myPostsOnly && currentUserId != null) {
      feedItems.filter { it.comment.userId == currentUserId }
    } else {
      feedItems
    }

  Column(modifier = modifier.fillMaxSize().statusBarsPadding()) {
    SnackbarHost(snackbarHostState)

    Row(
      modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
      horizontalArrangement = Arrangement.SpaceBetween,
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        Icon(Icons.Rounded.Forum, contentDescription = null, tint = AnimoraBrandViolet)
        Text(
          text = strings.communityFeedTitle,
          style = MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight.Bold),
          color = TextPrimary,
        )
      }
      if (currentUserId != null) {
        FilterChip(
          selected = myPostsOnly,
          onClick = { myPostsOnly = !myPostsOnly },
          label = { Text(strings.navAccount) },
          colors =
            FilterChipDefaults.filterChipColors(
              selectedContainerColor = AnimoraBrandViolet,
              selectedLabelColor = TextPrimary,
              containerColor = SurfaceGlass,
            ),
        )
      }
    }

    LazyColumn(
      modifier = Modifier.fillMaxSize(),
      contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 104.dp),
      verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
      // Discussion Composer
      item {
        if (currentUserId == null) {
          Surface(
            color = ElevatedNight,
            shape = RoundedCornerShape(16.dp),
            border = BorderStroke(1.dp, SurfaceBorder),
            modifier = Modifier.fillMaxWidth(),
          ) {
            Column(
              modifier = Modifier.padding(16.dp),
              verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
              Text(strings.signInRequired, color = TextSecondary)
              Button(
                onClick = onRequireAuth,
                colors = ButtonDefaults.buttonColors(containerColor = AnimoraBrandViolet),
              ) {
                Text(strings.continueWithGoogle)
              }
            }
          }
        } else {
          Surface(
            color = ElevatedNight,
            shape = RoundedCornerShape(16.dp),
            border = BorderStroke(1.dp, SurfaceBorder),
            modifier = Modifier.fillMaxWidth(),
          ) {
            Column(
              modifier = Modifier.padding(14.dp),
              verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
              Text(strings.newDiscussionLabel, style = MaterialTheme.typography.titleMedium, color = TextPrimary)
              if (animePool.isNotEmpty()) {
                Text(strings.selectAnimeLabel, style = MaterialTheme.typography.labelSmall, color = TextSecondary)
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                  items(animePool.take(15), key = { it.id }) { anime ->
                    FilterChip(
                      selected = selectedAnimeId == anime.id,
                      onClick = { selectedAnimeId = anime.id },
                      label = { Text(anime.title, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                    )
                  }
                }
              }
              OutlinedTextField(
                value = postText,
                onValueChange = { postText = it },
                placeholder = { Text(strings.addCommentHint) },
                modifier = Modifier.fillMaxWidth().testTag("community_post_input"),
                maxLines = 4,
              )
              Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
              ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                  Checkbox(checked = postSpoiler, onCheckedChange = { postSpoiler = it })
                  Text(strings.markAsSpoiler, style = MaterialTheme.typography.bodyMedium)
                }
                Button(
                  onClick = {
                    val targetAnimeId =
                      if (selectedAnimeId != 0L) selectedAnimeId else animePool.firstOrNull()?.id ?: 1L
                    if (postText.isNotBlank()) {
                      viewModel.publishPost(currentUserId, targetAnimeId, postText, postSpoiler)
                      postText = ""
                      postSpoiler = false
                    }
                  },
                  colors = ButtonDefaults.buttonColors(containerColor = AnimoraBrandViolet),
                  modifier = Modifier.testTag("community_post_submit"),
                ) {
                  Text(strings.postComment)
                }
              }
            }
          }
        }
      }

      if (displayed.isEmpty()) {
        item { EmptyStateCard(message = strings.emptyListMessage) }
      } else {
        items(displayed, key = { it.comment.id }) { post ->
          CommunityFeedCard(
            post = post,
            currentUserId = currentUserId,
            isAdmin = isAdmin,
            onOpenAnime = { onOpenAnimeDetail(post.comment.animeId) },
            onOpenUser = onOpenUserProfile,
            onLike = { commentId ->
              if (currentUserId == null) onRequireAuth()
              else viewModel.toggleLike(currentUserId, commentId)
            },
            onReply = { target ->
              if (currentUserId == null) onRequireAuth()
              else replyingTo = target
            },
            onDelete = { commentId ->
              currentUserId?.let { viewModel.deleteComment(it, commentId) }
            },
            onReport = { target ->
              if (currentUserId == null) onRequireAuth()
              else reportingComment = target
            },
          )
        }
      }
    }
  }

  if (replyingTo != null && currentUserId != null) {
    AlertDialog(
      onDismissRequest = { replyingTo = null },
      title = { Text("${strings.replyAction} • ${replyingTo!!.username}") },
      text = {
        OutlinedTextField(
          value = replyText,
          onValueChange = { replyText = it },
          placeholder = { Text(strings.writeReplyHint) },
          modifier = Modifier.fillMaxWidth(),
          maxLines = 4,
        )
      },
      confirmButton = {
        Button(
          onClick = {
            if (replyText.isNotBlank()) {
              viewModel.publishPost(
                userId = currentUserId,
                animeId = replyingTo!!.animeId,
                content = replyText,
                isSpoiler = false,
                parentCommentId = replyingTo!!.id,
              )
              replyText = ""
              replyingTo = null
            }
          }
        ) {
          Text(strings.postComment)
        }
      },
      dismissButton = {
        TextButton(onClick = { replyingTo = null }) { Text(strings.cancelButton) }
      },
    )
  }

  if (reportingComment != null && currentUserId != null) {
    var reason by remember { mutableStateOf("") }
    AlertDialog(
      onDismissRequest = { reportingComment = null },
      title = { Text(strings.reportComment) },
      text = {
        OutlinedTextField(
          value = reason,
          onValueChange = { reason = it },
          placeholder = { Text("Reason...") },
          modifier = Modifier.fillMaxWidth(),
        )
      },
      confirmButton = {
        Button(
          onClick = {
            viewModel.reportComment(currentUserId, reportingComment!!.id, reason)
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
private fun CommunityFeedCard(
  post: CommunityPostItem,
  currentUserId: String?,
  isAdmin: Boolean,
  onOpenAnime: () -> Unit,
  onOpenUser: (String) -> Unit,
  onLike: (String) -> Unit,
  onReply: (CommentEntity) -> Unit,
  onDelete: (String) -> Unit,
  onReport: (CommentEntity) -> Unit,
) {
  val strings = LocalAnimoraStrings.current
  val comment = post.comment
  var spoilerRevealed by remember(comment.id) { mutableStateOf(!comment.isSpoiler) }
  val isLiked =
    currentUserId != null &&
      comment.likedByCsv.split(",").any { it.trim() == currentUserId }

  Surface(
    shape = RoundedCornerShape(18.dp),
    color = ElevatedNight,
    border = BorderStroke(1.dp, SurfaceBorder),
    modifier = Modifier.fillMaxWidth(),
  ) {
    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Row(
          modifier = Modifier.clickable { onOpenUser(comment.userId) }.weight(1f),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
          if (!comment.userAvatarUrl.isNullOrBlank()) {
            AsyncImage(
              model = comment.userAvatarUrl,
              contentDescription = comment.username,
              contentScale = ContentScale.Crop,
              modifier = Modifier.size(38.dp).clip(CircleShape),
            )
          } else {
            Surface(modifier = Modifier.size(38.dp), shape = CircleShape, color = RoyalViolet) {
              Icon(Icons.Rounded.Person, contentDescription = comment.username, modifier = Modifier.padding(8.dp))
            }
          }
          Column {
            Text(comment.username, style = MaterialTheme.typography.titleSmall, color = TextPrimary)
            if (post.anime != null) {
              Text(
                text = post.anime.title,
                style = MaterialTheme.typography.labelSmall,
                color = ElectricBlue,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.clickable(onClick = onOpenAnime),
              )
            }
          }
        }
        if (currentUserId == comment.userId || isAdmin) {
          IconButton(onClick = { onDelete(comment.id) }, modifier = Modifier.size(36.dp)) {
            Icon(Icons.Rounded.DeleteOutline, contentDescription = strings.deleteComment, tint = CrimsonError)
          }
        }
      }

      if (comment.isSpoiler && !spoilerRevealed) {
        Surface(
          onClick = { spoilerRevealed = true },
          shape = RoundedCornerShape(12.dp),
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
        Text(comment.content, style = MaterialTheme.typography.bodyLarge, color = TextPrimary)
      }

      Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
        Row(
          modifier = Modifier.clickable { onLike(comment.id) }.padding(vertical = 4.dp),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
          Icon(
            Icons.Rounded.ThumbUp,
            contentDescription = null,
            tint = if (isLiked) ElectricBlue else TextSecondary,
            modifier = Modifier.size(18.dp),
          )
          Text(comment.likesCount.toString(), style = MaterialTheme.typography.labelMedium, color = TextSecondary)
        }
        Row(
          modifier = Modifier.clickable { onReply(comment) }.padding(vertical = 4.dp),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
          Icon(Icons.AutoMirrored.Rounded.Reply, contentDescription = strings.replyAction, tint = TextSecondary, modifier = Modifier.size(18.dp))
          Text(strings.replyAction, style = MaterialTheme.typography.labelMedium, color = TextSecondary)
        }
        Spacer(modifier = Modifier.weight(1f))
        IconButton(onClick = { onReport(comment) }, modifier = Modifier.size(32.dp)) {
          Icon(Icons.Rounded.Flag, contentDescription = strings.reportComment, tint = TextSecondary, modifier = Modifier.size(16.dp))
        }
      }

      if (post.replies.isNotEmpty()) {
        Column(
          modifier = Modifier.fillMaxWidth().padding(start = 14.dp),
          verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          post.replies.forEach { reply ->
            Surface(
              shape = RoundedCornerShape(12.dp),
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
                    style = MaterialTheme.typography.labelLarge,
                    color = ElectricBlue,
                    modifier = Modifier.clickable { onOpenUser(reply.userId) },
                  )
                  if (currentUserId == reply.userId || isAdmin) {
                    IconButton(onClick = { onDelete(reply.id) }, modifier = Modifier.size(28.dp)) {
                      Icon(Icons.Rounded.DeleteOutline, contentDescription = strings.deleteComment, tint = CrimsonError, modifier = Modifier.size(16.dp))
                    }
                  }
                }
                Text(reply.content, style = MaterialTheme.typography.bodyMedium, color = TextPrimary)
              }
            }
          }
        }
      }
    }
  }
}
