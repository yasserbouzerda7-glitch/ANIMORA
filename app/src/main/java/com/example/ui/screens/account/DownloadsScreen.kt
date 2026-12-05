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
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.DownloadDone
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import com.example.data.local.DownloadEntity
import com.example.data.local.DownloadStatus
import com.example.ui.components.EmptyStateCard
import com.example.ui.theme.AmberGold
import com.example.ui.theme.CrimsonError
import com.example.ui.theme.EmeraldSuccess

@Composable
fun DownloadsScreen(
  viewModel: AccountViewModel,
  onBack: () -> Unit,
  onPlayDownloadedEpisode: (Long, Int, Int) -> Unit,
  onOpenAnimeDetail: (Long) -> Unit,
) {
  val strings = LocalAnimoraStrings.current
  val downloads by viewModel.downloads.collectAsStateWithLifecycle()
  val storageStats by viewModel.downloadStorageStats.collectAsStateWithLifecycle()

  LaunchedEffect(downloads.size) {
    viewModel.refreshDownloadStorageStats()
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
        IconButton(onClick = onBack, modifier = Modifier.testTag("downloads_back_button")) {
          Icon(
            Icons.AutoMirrored.Rounded.ArrowBack,
            contentDescription = "Back",
            tint = MaterialTheme.colorScheme.onBackground,
          )
        }
        Text(
          text = strings.downloadsTitle,
          style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold),
          color = MaterialTheme.colorScheme.onBackground,
        )
      }
      if (downloads.any { it.status == DownloadStatus.COMPLETED.name }) {
        TextButton(onClick = viewModel::clearCompletedDownloads) {
          Text(strings.clearCompletedAction, color = CrimsonError)
        }
      }
    }

    storageStats?.let { stats ->
      Surface(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp),
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceVariant,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
      ) {
        Row(
          modifier = Modifier.padding(14.dp),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Text(
            text = "${strings.storageUsedLabel}: ${formatBytes(stats.usedByDownloadsBytes)}",
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.primary,
          )
          Text(
            text = "${strings.storageFreeLabel}: ${formatBytes(stats.availableDeviceBytes)}",
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
      }
    }

    if (downloads.isEmpty()) {
      Column(
        modifier = Modifier.fillMaxSize().padding(20.dp),
        verticalArrangement = Arrangement.Center,
      ) {
        EmptyStateCard(message = strings.noDownloadsMessage)
      }
    } else {
      LazyColumn(
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
      ) {
        items(downloads, key = { it.id }) { item ->
          DownloadItemCard(
            item = item,
            onPlay = { onPlayDownloadedEpisode(item.animeId, item.seasonNumber, item.episodeNumber) },
            onOpenAnime = { onOpenAnimeDetail(item.animeId) },
            onPause = { viewModel.pauseDownload(item.id) },
            onResume = { viewModel.resumeDownload(item.id) },
            onDelete = { viewModel.cancelOrDeleteDownload(item.id) },
          )
        }
      }
    }
  }
}

@Composable
private fun DownloadItemCard(
  item: DownloadEntity,
  onPlay: () -> Unit,
  onOpenAnime: () -> Unit,
  onPause: () -> Unit,
  onResume: () -> Unit,
  onDelete: () -> Unit,
) {
  val strings = LocalAnimoraStrings.current
  val status = DownloadStatus.entries.firstOrNull { it.name == item.status } ?: DownloadStatus.FAILED
  val progress =
    if (item.totalBytes > 0L) (item.downloadedBytes.toFloat() / item.totalBytes.toFloat()).coerceIn(0f, 1f)
    else 0f

  Surface(
    shape = RoundedCornerShape(16.dp),
    color = MaterialTheme.colorScheme.surfaceVariant,
    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
    modifier = Modifier.fillMaxWidth().testTag("download_card_${item.id}"),
  ) {
    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
      Row(
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        AsyncImage(
          model = item.animeCoverUrl,
          contentDescription = item.animeTitle,
          contentScale = ContentScale.Crop,
          modifier =
            Modifier.width(56.dp)
              .height(78.dp)
              .clip(RoundedCornerShape(10.dp))
              .clickable(onClick = onOpenAnime),
        )
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
          Text(
            text = item.animeTitle,
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
          Text(
            text = "S${item.seasonNumber} • ${strings.episodeNumberLabel} ${item.episodeNumber}",
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.primary,
          )
          val statusColor =
            when (status) {
              DownloadStatus.COMPLETED -> EmeraldSuccess
              DownloadStatus.FAILED, DownloadStatus.CANCELLED -> CrimsonError
              DownloadStatus.PAUSED -> AmberGold
              else -> MaterialTheme.colorScheme.primary
            }
          val detailLine =
            when (status) {
              DownloadStatus.DOWNLOADING ->
                "${(progress * 100).toInt()}% • ${formatBytes(item.speedBytesPerSec)}/s"
              DownloadStatus.COMPLETED ->
                "${strings.downloadCompleteBadge} • ${formatBytes(item.totalBytes)}"
              DownloadStatus.FAILED -> item.errorMessage ?: "Failed"
              else -> status.name
            }
          Text(
            text = detailLine,
            style = MaterialTheme.typography.labelSmall,
            color = statusColor,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
        }

        when (status) {
          DownloadStatus.COMPLETED -> {
            IconButton(onClick = onPlay) {
              Icon(Icons.Rounded.PlayArrow, contentDescription = strings.playOfflineAction, tint = EmeraldSuccess)
            }
          }
          DownloadStatus.DOWNLOADING, DownloadStatus.QUEUED -> {
            IconButton(onClick = onPause) {
              Icon(Icons.Rounded.Pause, contentDescription = strings.pauseAction, tint = AmberGold)
            }
          }
          DownloadStatus.PAUSED -> {
            IconButton(onClick = onResume) {
              Icon(Icons.Rounded.PlayArrow, contentDescription = strings.resumeAction, tint = MaterialTheme.colorScheme.primary)
            }
          }
          DownloadStatus.FAILED, DownloadStatus.CANCELLED -> {
            IconButton(onClick = onResume) {
              Icon(Icons.Rounded.Refresh, contentDescription = strings.retryButton, tint = MaterialTheme.colorScheme.primary)
            }
          }
        }
        IconButton(onClick = onDelete) {
          Icon(Icons.Rounded.DeleteOutline, contentDescription = strings.deleteComment, tint = CrimsonError)
        }
      }

      if (status == DownloadStatus.DOWNLOADING || status == DownloadStatus.PAUSED || status == DownloadStatus.QUEUED) {
        LinearProgressIndicator(
          progress = { progress },
          modifier = Modifier.fillMaxWidth().height(4.dp).clip(RoundedCornerShape(4.dp)),
          color = if (status == DownloadStatus.PAUSED) AmberGold else MaterialTheme.colorScheme.primary,
        )
      } else if (status == DownloadStatus.COMPLETED) {
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.End,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Icon(
            Icons.Rounded.DownloadDone,
            contentDescription = null,
            tint = EmeraldSuccess,
            modifier = Modifier.size(16.dp),
          )
          Spacer(modifier = Modifier.width(6.dp))
          OutlinedButton(onClick = onPlay) {
            Text(strings.playOfflineAction)
          }
        }
      }
    }
  }
}

private fun formatBytes(bytes: Long): String {
  if (bytes <= 0L) return "0 MB"
  val kb = bytes / 1024.0
  val mb = kb / 1024.0
  val gb = mb / 1024.0
  return when {
    gb >= 1.0 -> String.format("%.2f GB", gb)
    mb >= 1.0 -> String.format("%.1f MB", mb)
    else -> String.format("%.0f KB", kb)
  }
}
