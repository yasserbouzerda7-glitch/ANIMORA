package com.example.ui.screens.account

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.DoneAll
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.NotificationsNone
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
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
import com.example.core.i18n.AnimoraLocaleManager
import com.example.core.i18n.LocalAnimoraStrings
import com.example.core.i18n.LocalAppLanguage
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.ErrorRetryCard
import com.example.ui.theme.AmberGold
import com.example.ui.theme.CrimsonError
import com.example.ui.theme.EmeraldSuccess
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

@Composable
fun NotificationsScreen(
  viewModel: AccountViewModel,
  onBack: () -> Unit,
  onOpenAnime: (Long) -> Unit,
) {
  val strings = LocalAnimoraStrings.current
  val appLanguage = LocalAppLanguage.current
  val notifications by viewModel.notifications.collectAsStateWithLifecycle()
  val timeFormatter =
    remember(appLanguage) {
      SimpleDateFormat("MMM d • HH:mm", AnimoraLocaleManager.toLocale(appLanguage))
    }

  Column(
    modifier =
      Modifier.fillMaxSize()
        .background(MaterialTheme.colorScheme.background)
        .statusBarsPadding()
        .navigationBarsPadding()
  ) {
    Row(
      modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 10.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.SpaceBetween,
    ) {
      Row(verticalAlignment = Alignment.CenterVertically) {
        IconButton(onClick = onBack, modifier = Modifier.testTag("notifications_back_button")) {
          Icon(
            Icons.AutoMirrored.Rounded.ArrowBack,
            contentDescription = strings.backAction,
            tint = MaterialTheme.colorScheme.onBackground,
          )
        }
        Text(
          text = strings.notificationsTitle,
          style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold),
          color = MaterialTheme.colorScheme.onBackground,
        )
      }
      if (notifications.any { !it.isRead }) {
        IconButton(onClick = viewModel::markNotificationsRead) {
          Icon(Icons.Rounded.DoneAll, contentDescription = "Mark read", tint = MaterialTheme.colorScheme.primary)
        }
      }
    }

    if (notifications.isEmpty()) {
      Column(modifier = Modifier.fillMaxSize().padding(20.dp), verticalArrangement = Arrangement.Center) {
        EmptyStateCard(message = strings.noNotifications)
      }
    } else {
      LazyColumn(
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        items(notifications, key = { it.id }) { item ->
          Surface(
            modifier =
              Modifier.fillMaxWidth().clickable(enabled = item.animeId != null) {
                item.animeId?.let(onOpenAnime)
              },
            shape = RoundedCornerShape(16.dp),
            color =
              if (item.isRead) MaterialTheme.colorScheme.surfaceVariant
              else MaterialTheme.colorScheme.secondary.copy(alpha = 0.14f),
            border =
              BorderStroke(
                1.dp,
                if (item.isRead) MaterialTheme.colorScheme.outline
                else MaterialTheme.colorScheme.secondary,
              ),
          ) {
            Row(
              modifier = Modifier.padding(14.dp),
              horizontalArrangement = Arrangement.spacedBy(12.dp),
              verticalAlignment = Alignment.CenterVertically,
            ) {
              Icon(
                Icons.Rounded.Notifications,
                contentDescription = null,
                tint =
                  if (item.isRead) MaterialTheme.colorScheme.onSurfaceVariant
                  else MaterialTheme.colorScheme.primary,
              )
              Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Row(
                  horizontalArrangement = Arrangement.spacedBy(8.dp),
                  verticalAlignment = Alignment.CenterVertically,
                ) {
                  Surface(
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    shape = RoundedCornerShape(6.dp),
                  ) {
                    Text(
                      text = item.notificationType.replace("_", " "),
                      style = MaterialTheme.typography.labelSmall,
                      color = MaterialTheme.colorScheme.primary,
                      modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                    )
                  }
                  Text(
                    text = timeFormatter.format(Date(item.createdAt)),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                  )
                }
                Text(item.title, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurface)
                Text(
                  item.body,
                  style = MaterialTheme.typography.bodyMedium,
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
              }
              IconButton(
                onClick = { viewModel.deleteNotification(item.id) },
                modifier = Modifier.size(36.dp),
              ) {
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
      }
    }
  }
}

@Composable
fun ScheduleScreen(
  viewModel: AccountViewModel,
  onBack: () -> Unit,
  onOpenAnimeDetail: (Long) -> Unit,
) {
  val strings = LocalAnimoraStrings.current
  val appLanguage = LocalAppLanguage.current
  val state by viewModel.scheduleState.collectAsStateWithLifecycle()
  val followedIds by viewModel.followedAnimeIds.collectAsStateWithLifecycle()
  val currentProfile by viewModel.currentProfile.collectAsStateWithLifecycle()
  val localTzId = TimeZone.getDefault().id
  val nowSec = System.currentTimeMillis() / 1000L

  LaunchedEffect(Unit) {
    if (state.items.isEmpty() && !state.isLoading) {
      viewModel.loadAiringSchedule()
    }
  }

  Column(
    modifier =
      Modifier.fillMaxSize()
        .background(MaterialTheme.colorScheme.background)
        .statusBarsPadding()
        .navigationBarsPadding()
  ) {
    Row(
      modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 10.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.SpaceBetween,
    ) {
      Row(verticalAlignment = Alignment.CenterVertically) {
        IconButton(onClick = onBack, modifier = Modifier.testTag("schedule_back_button")) {
          Icon(
            Icons.AutoMirrored.Rounded.ArrowBack,
            contentDescription = "Back",
            tint = MaterialTheme.colorScheme.onBackground,
          )
        }
        Column {
          Text(
            text = strings.airingSchedule,
            style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold),
            color = MaterialTheme.colorScheme.onBackground,
          )
          Text(
            text = "${strings.localTimezoneLabel}: $localTzId",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
      }
    }

    when {
      state.isLoading -> {
        Column(
          modifier = Modifier.fillMaxSize(),
          horizontalAlignment = Alignment.CenterHorizontally,
          verticalArrangement = Arrangement.Center,
        ) {
          CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
        }
      }
      state.errorMessage != null && state.items.isEmpty() -> {
        Column(modifier = Modifier.padding(16.dp)) {
          ErrorRetryCard(
            message = state.errorMessage ?: strings.errorGeneric,
            onRetry = viewModel::loadAiringSchedule,
          )
        }
      }
      state.items.isEmpty() -> {
        Column(modifier = Modifier.padding(16.dp)) {
          EmptyStateCard(message = strings.emptyListMessage)
        }
      }
      else -> {
        val formatter =
          remember(appLanguage) {
            SimpleDateFormat("EEE • HH:mm", AnimoraLocaleManager.toLocale(appLanguage))
          }
        LazyColumn(
          contentPadding = PaddingValues(16.dp),
          verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
          items(state.items, key = { it.id }) { entry ->
            val hasAired = entry.airingAtSeconds <= nowSec
            val isFollowing = entry.anime.id in followedIds
            Surface(
              modifier =
                Modifier.fillMaxWidth().clickable { onOpenAnimeDetail(entry.anime.id) },
              shape = RoundedCornerShape(16.dp),
              color = MaterialTheme.colorScheme.surfaceVariant,
              border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
            ) {
              Row(
                modifier = Modifier.padding(12.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically,
              ) {
                AsyncImage(
                  model = entry.anime.coverImageUrl,
                  contentDescription = entry.anime.title,
                  contentScale = ContentScale.Crop,
                  modifier = Modifier.width(56.dp).height(78.dp).clip(RoundedCornerShape(10.dp)),
                )
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                  Text(
                    text = entry.anime.title,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                  )
                  Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                  ) {
                    Text(
                      text = "${strings.episodeNumberLabel} ${entry.episodeNumber}",
                      style = MaterialTheme.typography.labelLarge,
                      color = MaterialTheme.colorScheme.primary,
                    )
                    Surface(
                      color =
                        if (hasAired) EmeraldSuccess.copy(alpha = 0.16f)
                        else AmberGold.copy(alpha = 0.16f),
                      shape = RoundedCornerShape(6.dp),
                    ) {
                      Text(
                        text = if (hasAired) strings.airedBadge else strings.upcomingBadge,
                        style = MaterialTheme.typography.labelSmall,
                        color = if (hasAired) EmeraldSuccess else AmberGold,
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                      )
                    }
                  }
                  Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                  ) {
                    Icon(
                      Icons.Rounded.Schedule,
                      contentDescription = null,
                      tint = MaterialTheme.colorScheme.secondary,
                      modifier = Modifier.size(14.dp),
                    )
                    Text(
                      text = formatter.format(Date(entry.airingAtSeconds * 1000L)),
                      style = MaterialTheme.typography.labelSmall,
                      color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                  }
                }
                if (currentProfile != null) {
                  IconButton(
                    onClick = { viewModel.toggleFollowAnime(entry.anime.id, entry.airingAtSeconds) }
                  ) {
                    Icon(
                      imageVector =
                        if (isFollowing) Icons.Rounded.NotificationsActive
                        else Icons.Rounded.NotificationsNone,
                      contentDescription = strings.followAnime,
                      tint =
                        if (isFollowing) MaterialTheme.colorScheme.secondary
                        else MaterialTheme.colorScheme.onSurfaceVariant,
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
