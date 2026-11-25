package com.example.ui.screens.account

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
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
import androidx.compose.material.icons.rounded.DoneAll
import androidx.compose.material.icons.rounded.Notifications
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
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.ErrorRetryCard
import com.example.ui.theme.AnimoraBrandViolet
import com.example.ui.theme.ElectricBlue
import com.example.ui.theme.ElevatedNight
import com.example.ui.theme.ObsidianBlack
import com.example.ui.theme.SurfaceBorder
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun NotificationsScreen(
  viewModel: AccountViewModel,
  onBack: () -> Unit,
  onOpenAnime: (Long) -> Unit,
) {
  val strings = LocalAnimoraStrings.current
  val notifications by viewModel.notifications.collectAsStateWithLifecycle()

  Column(
    modifier =
      Modifier.fillMaxSize()
        .background(ObsidianBlack)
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
          Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back", tint = TextPrimary)
        }
        Text(
          text = strings.notificationsTitle,
          style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold),
          color = TextPrimary,
        )
      }
      if (notifications.any { !it.isRead }) {
        IconButton(onClick = viewModel::markNotificationsRead) {
          Icon(Icons.Rounded.DoneAll, contentDescription = "Mark read", tint = ElectricBlue)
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
            color = if (item.isRead) ElevatedNight else AnimoraBrandViolet.copy(alpha = 0.16f),
            border = BorderStroke(1.dp, if (item.isRead) SurfaceBorder else AnimoraBrandViolet),
          ) {
            Row(
              modifier = Modifier.padding(14.dp),
              horizontalArrangement = Arrangement.spacedBy(12.dp),
              verticalAlignment = Alignment.CenterVertically,
            ) {
              Icon(
                Icons.Rounded.Notifications,
                contentDescription = null,
                tint = if (item.isRead) TextSecondary else ElectricBlue,
              )
              Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(item.title, fontWeight = FontWeight.SemiBold, color = TextPrimary)
                Text(item.body, style = MaterialTheme.typography.bodyMedium, color = TextSecondary)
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
  val state by viewModel.scheduleState.collectAsStateWithLifecycle()

  LaunchedEffect(Unit) {
    if (state.items.isEmpty() && !state.isLoading) {
      viewModel.loadAiringSchedule()
    }
  }

  Column(
    modifier =
      Modifier.fillMaxSize()
        .background(ObsidianBlack)
        .statusBarsPadding()
        .navigationBarsPadding()
  ) {
    Row(
      modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 10.dp),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      IconButton(onClick = onBack, modifier = Modifier.testTag("schedule_back_button")) {
        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back", tint = TextPrimary)
      }
      Text(
        text = strings.airingSchedule,
        style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold),
        color = TextPrimary,
      )
    }

    when {
      state.isLoading -> {
        Column(
          modifier = Modifier.fillMaxSize(),
          horizontalAlignment = Alignment.CenterHorizontally,
          verticalArrangement = Arrangement.Center,
        ) {
          CircularProgressIndicator(color = ElectricBlue)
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
        val formatter = SimpleDateFormat("EEE • HH:mm", Locale.getDefault())
        LazyColumn(
          contentPadding = PaddingValues(16.dp),
          verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
          items(state.items, key = { it.id }) { entry ->
            Surface(
              modifier =
                Modifier.fillMaxWidth().clickable { onOpenAnimeDetail(entry.anime.id) },
              shape = RoundedCornerShape(16.dp),
              color = ElevatedNight,
              border = BorderStroke(1.dp, SurfaceBorder),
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
                    color = TextPrimary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                  )
                  Text(
                    text = "${strings.episodeNumberLabel} ${entry.episodeNumber}",
                    style = MaterialTheme.typography.labelLarge,
                    color = ElectricBlue,
                  )
                  Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                  ) {
                    Icon(
                      Icons.Rounded.Schedule,
                      contentDescription = null,
                      tint = AnimoraBrandViolet,
                      modifier = Modifier.size(14.dp),
                    )
                    Text(
                      text = formatter.format(Date(entry.airingAtSeconds * 1000L)),
                      style = MaterialTheme.typography.labelSmall,
                      color = TextSecondary,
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
