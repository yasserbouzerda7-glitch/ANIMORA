package com.example.ui.screens.player

import android.annotation.SuppressLint
import android.app.Activity
import android.content.pm.ActivityInfo
import android.view.ViewGroup
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.annotation.OptIn
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.PlaylistPlay
import androidx.compose.material.icons.automirrored.rounded.VolumeOff
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.ClosedCaption
import androidx.compose.material.icons.rounded.Forward10
import androidx.compose.material.icons.rounded.Fullscreen
import androidx.compose.material.icons.rounded.FullscreenExit
import androidx.compose.material.icons.rounded.HighQuality
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Replay10
import androidx.compose.material.icons.rounded.SettingsApplications
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.VideoLibrary
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.PlaybackException
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.Player
import androidx.media3.common.TrackSelectionOverride
import androidx.media3.common.Tracks
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.PlayerView
import com.example.core.i18n.LocalAnimoraStrings
import com.example.core.security.UrlSafetyValidator
import com.example.data.local.SourceType
import com.example.data.local.VideoSourceEntity
import com.example.ui.theme.AmberGold
import com.example.ui.theme.ElectricBlue
import com.example.ui.theme.ElevatedNight
import com.example.ui.theme.ObsidianBlack
import com.example.ui.theme.RoyalViolet
import com.example.ui.theme.SurfaceBorder
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import kotlinx.coroutines.delay

@kotlin.OptIn(ExperimentalMaterial3Api::class)
@OptIn(UnstableApi::class)
@Composable
fun PlayerScreen(
  viewModel: PlayerViewModel,
  currentUserId: String?,
  isAdmin: Boolean,
  onBack: () -> Unit,
  onOpenAdminSources: () -> Unit,
) {
  val strings = LocalAnimoraStrings.current
  val context = LocalContext.current
  val activity = context as? Activity

  val target by viewModel.target.collectAsStateWithLifecycle()
  val episodes by viewModel.episodes.collectAsStateWithLifecycle()
  val sources by viewModel.sources.collectAsStateWithLifecycle()
  val selectedSourceId by viewModel.selectedSourceId.collectAsStateWithLifecycle()
  val initialPositionMs by viewModel.initialPositionMs.collectAsStateWithLifecycle()
  val defaultSpeed by viewModel.defaultSpeed.collectAsStateWithLifecycle()
  val preferredSubLang by viewModel.preferredSubtitleLang.collectAsStateWithLifecycle()
  val autoPlayNext by viewModel.autoPlayNext.collectAsStateWithLifecycle()

  val activeSource = viewModel.resolveActiveSource(sources, selectedSourceId)

  var isFullscreen by remember { mutableStateOf(false) }
  var showControls by remember { mutableStateOf(true) }
  var isPlaying by remember { mutableStateOf(true) }
  var isBuffering by remember { mutableStateOf(false) }
  var playbackError by remember { mutableStateOf<String?>(null) }
  var isMuted by remember { mutableStateOf(false) }
  var playbackSpeed by remember { mutableFloatStateOf(1.0f) }
  var currentPositionMs by remember { mutableLongStateOf(0L) }
  var durationMs by remember { mutableLongStateOf(0L) }
  var currentTracks by remember { mutableStateOf(Tracks.EMPTY) }

  var showSourcesSheet by remember { mutableStateOf(false) }
  var showEpisodesSheet by remember { mutableStateOf(false) }
  var showSpeedSheet by remember { mutableStateOf(false) }
  var showQualitySheet by remember { mutableStateOf(false) }
  var showSubtitleSheet by remember { mutableStateOf(false) }

  LaunchedEffect(defaultSpeed) {
    playbackSpeed = defaultSpeed
  }

  LaunchedEffect(target, currentUserId) {
    viewModel.loadSavedPosition(currentUserId)
  }

  // Handle fullscreen orientation and system bars
  DisposableEffect(isFullscreen) {
    if (activity != null) {
      val window = activity.window
      val controller = WindowCompat.getInsetsController(window, window.decorView)
      if (isFullscreen) {
        activity.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
        controller.systemBarsBehavior =
          WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        controller.hide(WindowInsetsCompat.Type.systemBars())
      } else {
        activity.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
        controller.show(WindowInsetsCompat.Type.systemBars())
      }
    }
    onDispose {
      if (activity != null) {
        activity.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
        val window = activity.window
        WindowCompat.getInsetsController(window, window.decorView)
          .show(WindowInsetsCompat.Type.systemBars())
      }
    }
  }

  val isNativeExoSource =
    activeSource != null && viewModel.sourceTypeOf(activeSource) != SourceType.OFFICIAL_EMBED

  val exoPlayer =
    remember(activeSource?.id) {
      playbackError = null
      if (isNativeExoSource && activeSource != null) {
        ExoPlayer.Builder(context).build().apply {
          val builder = MediaItem.Builder().setUri(activeSource.url)
          if (viewModel.sourceTypeOf(activeSource) == SourceType.HLS_M3U8) {
            builder.setMimeType(MimeTypes.APPLICATION_M3U8)
          }
          setMediaItem(builder.build())
          playbackParameters = PlaybackParameters(playbackSpeed)
          trackSelectionParameters =
            trackSelectionParameters
              .buildUpon()
              .setPreferredTextLanguage(preferredSubLang.lowercase())
              .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, preferredSubLang == "OFF")
              .build()
          prepare()
          playWhenReady = true
        }
      } else null
    }

  LaunchedEffect(exoPlayer, initialPositionMs) {
    if (exoPlayer != null && initialPositionMs > 1000L) {
      exoPlayer.seekTo(initialPositionMs)
    }
  }

  val previousEpisode =
    episodes.firstOrNull {
      it.seasonNumber == target.seasonNumber && it.episodeNumber == target.episodeNumber - 1
    }

  val nextEpisode =
    episodes.firstOrNull {
      it.seasonNumber == target.seasonNumber && it.episodeNumber == target.episodeNumber + 1
    }

  DisposableEffect(exoPlayer) {
    val listener =
      object : Player.Listener {
        override fun onIsPlayingChanged(playing: Boolean) {
          isPlaying = playing
        }

        override fun onPlaybackStateChanged(playbackState: Int) {
          isBuffering = playbackState == Player.STATE_BUFFERING
          if (playbackState == Player.STATE_ENDED && autoPlayNext && nextEpisode != null) {
            viewModel.saveProgress(currentUserId, currentPositionMs, durationMs, markCompleted = true)
            viewModel.selectEpisode(nextEpisode.seasonNumber, nextEpisode.episodeNumber, currentUserId)
          }
        }

        override fun onPlayerError(error: PlaybackException) {
          playbackError = error.localizedMessage ?: strings.playbackErrorMessage
          isBuffering = false
        }

        override fun onTracksChanged(tracks: Tracks) {
          currentTracks = tracks
        }
      }
    exoPlayer?.addListener(listener)
    onDispose {
      if (exoPlayer != null) {
        viewModel.saveProgress(
          userId = currentUserId,
          positionMs = exoPlayer.currentPosition,
          durationMs = exoPlayer.duration.coerceAtLeast(0L),
        )
        exoPlayer.removeListener(listener)
        exoPlayer.release()
      }
    }
  }

  // Periodic watch progress polling & auto-save every 5 seconds
  LaunchedEffect(exoPlayer) {
    var tick = 0
    while (exoPlayer != null) {
      currentPositionMs = exoPlayer.currentPosition.coerceAtLeast(0L)
      durationMs = exoPlayer.duration.coerceAtLeast(0L)
      if (tick % 5 == 0 && currentPositionMs > 0L) {
        viewModel.saveProgress(currentUserId, currentPositionMs, durationMs)
      }
      tick++
      delay(1000L)
    }
  }

  Column(modifier = Modifier.fillMaxSize().background(ObsidianBlack)) {
    // Video Stage
    Box(
      modifier =
        if (isFullscreen) Modifier.fillMaxSize()
        else Modifier.fillMaxWidth().aspectRatio(16f / 9f).background(Color.Black)
    ) {
      if (activeSource == null) {
        // Explicit "No Licensed Source" state — never fake playback
        Column(
          modifier = Modifier.fillMaxSize().padding(20.dp),
          horizontalAlignment = Alignment.CenterHorizontally,
          verticalArrangement = Arrangement.Center,
        ) {
          Icon(
            Icons.Rounded.VideoLibrary,
            contentDescription = null,
            tint = AmberGold,
            modifier = Modifier.size(44.dp),
          )
          Spacer(modifier = Modifier.height(8.dp))
          Text(
            text = strings.noSourceTitle,
            style = MaterialTheme.typography.titleMedium,
            color = TextPrimary,
            textAlign = TextAlign.Center,
          )
          Spacer(modifier = Modifier.height(4.dp))
          Text(
            text = strings.noSourceMessage,
            style = MaterialTheme.typography.bodyMedium,
            color = TextSecondary,
            textAlign = TextAlign.Center,
          )
          if (isAdmin) {
            Spacer(modifier = Modifier.height(10.dp))
            Button(onClick = onOpenAdminSources) {
              Icon(Icons.Rounded.SettingsApplications, contentDescription = null)
              Spacer(modifier = Modifier.width(6.dp))
              Text(strings.addSourceAction)
            }
          }
        }
      } else if (viewModel.sourceTypeOf(activeSource) == SourceType.OFFICIAL_EMBED) {
        HardenedEmbedWebView(url = activeSource.url, modifier = Modifier.fillMaxSize())
      } else if (exoPlayer != null) {
        AndroidView(
          factory = { ctx ->
            PlayerView(ctx).apply {
              player = exoPlayer
              useController = false
              layoutParams =
                ViewGroup.LayoutParams(
                  ViewGroup.LayoutParams.MATCH_PARENT,
                  ViewGroup.LayoutParams.MATCH_PARENT,
                )
            }
          },
          update = { it.player = exoPlayer },
          modifier =
            Modifier.fillMaxSize().clickable { showControls = !showControls },
        )

        if (isBuffering && playbackError == null) {
          CircularProgressIndicator(
            color = ElectricBlue,
            modifier = Modifier.align(Alignment.Center).size(42.dp),
          )
        }

        if (playbackError != null) {
          Column(
            modifier =
              Modifier.fillMaxSize()
                .background(ObsidianBlack.copy(alpha = 0.85f))
                .padding(20.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
          ) {
            Text(
              text = strings.playbackErrorMessage,
              style = MaterialTheme.typography.bodyLarge,
              color = TextPrimary,
              textAlign = TextAlign.Center,
            )
            Spacer(modifier = Modifier.height(12.dp))
            Button(
              onClick = {
                playbackError = null
                exoPlayer.prepare()
                exoPlayer.playWhenReady = true
              }
            ) {
              Text(strings.retryButton)
            }
          }
        }

        // Custom Cinematic Player Controls Overlay
        androidx.compose.animation.AnimatedVisibility(
          visible = showControls,
          modifier = Modifier.fillMaxSize(),
        ) {
          Box(
            modifier =
              Modifier.fillMaxSize()
                .background(Color.Black.copy(alpha = 0.48f))
                .padding(12.dp)
          ) {
            // Top bar
            Row(
              modifier = Modifier.align(Alignment.TopCenter).fillMaxWidth(),
              horizontalArrangement = Arrangement.SpaceBetween,
              verticalAlignment = Alignment.CenterVertically,
            ) {
              Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onBack) {
                  Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back", tint = TextPrimary)
                }
                Text(
                  text = "S${target.seasonNumber} • ${strings.episodeNumberLabel} ${target.episodeNumber}",
                  style = MaterialTheme.typography.titleMedium,
                  color = TextPrimary,
                )
              }
              Row {
                IconButton(onClick = { showSourcesSheet = true }) {
                  Icon(Icons.Rounded.Layers, contentDescription = strings.selectSource, tint = TextPrimary)
                }
                IconButton(onClick = { showQualitySheet = true }) {
                  Icon(Icons.Rounded.HighQuality, contentDescription = strings.selectQuality, tint = TextPrimary)
                }
                IconButton(onClick = { showSubtitleSheet = true }) {
                  Icon(Icons.Rounded.ClosedCaption, contentDescription = strings.selectSubtitle, tint = TextPrimary)
                }
                IconButton(onClick = { showSpeedSheet = true }) {
                  Icon(Icons.Rounded.Speed, contentDescription = strings.playbackSpeed, tint = TextPrimary)
                }
              }
            }

            // Center Play/Pause + Rewind/Forward
            Row(
              modifier = Modifier.align(Alignment.Center),
              horizontalArrangement = Arrangement.spacedBy(24.dp),
              verticalAlignment = Alignment.CenterVertically,
            ) {
              IconButton(
                onClick = { exoPlayer.seekTo((exoPlayer.currentPosition - 10_000L).coerceAtLeast(0L)) },
                modifier = Modifier.size(48.dp),
              ) {
                Icon(Icons.Rounded.Replay10, contentDescription = "-10s", tint = TextPrimary, modifier = Modifier.size(34.dp))
              }
              IconButton(
                onClick = { if (exoPlayer.isPlaying) exoPlayer.pause() else exoPlayer.play() },
                modifier = Modifier.size(56.dp),
              ) {
                Icon(
                  imageVector = if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                  contentDescription = null,
                  tint = ElectricBlue,
                  modifier = Modifier.size(44.dp),
                )
              }
              IconButton(
                onClick = { exoPlayer.seekTo(exoPlayer.currentPosition + 10_000L) },
                modifier = Modifier.size(48.dp),
              ) {
                Icon(Icons.Rounded.Forward10, contentDescription = "+10s", tint = TextPrimary, modifier = Modifier.size(34.dp))
              }
            }

            // Bottom Scrubbar + Mute + Fullscreen
            Column(modifier = Modifier.align(Alignment.BottomCenter).fillMaxWidth()) {
              Slider(
                value = if (durationMs > 0L) currentPositionMs.toFloat() / durationMs.toFloat() else 0f,
                onValueChange = { frac ->
                  if (durationMs > 0L) exoPlayer.seekTo((frac * durationMs).toLong())
                },
                colors = SliderDefaults.colors(thumbColor = ElectricBlue, activeTrackColor = ElectricBlue),
              )
              Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
              ) {
                Text(
                  text = "${formatDuration(currentPositionMs)} / ${formatDuration(durationMs)}",
                  style = MaterialTheme.typography.labelSmall,
                  color = TextPrimary,
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                  IconButton(
                    onClick = {
                      isMuted = !isMuted
                      exoPlayer.volume = if (isMuted) 0f else 1f
                    }
                  ) {
                    Icon(
                      imageVector = if (isMuted) Icons.AutoMirrored.Rounded.VolumeOff else Icons.AutoMirrored.Rounded.VolumeUp,
                      contentDescription = "Mute",
                      tint = TextPrimary,
                    )
                  }
                  IconButton(onClick = { isFullscreen = !isFullscreen }) {
                    Icon(
                      imageVector = if (isFullscreen) Icons.Rounded.FullscreenExit else Icons.Rounded.Fullscreen,
                      contentDescription = if (isFullscreen) strings.exitFullscreenLabel else strings.fullscreenLabel,
                      tint = TextPrimary,
                    )
                  }
                }
              }
            }
          }
        }
      }

      if (activeSource == null || viewModel.sourceTypeOf(activeSource) == SourceType.OFFICIAL_EMBED) {
        IconButton(
          onClick = onBack,
          modifier = Modifier.align(Alignment.TopStart).padding(8.dp),
        ) {
          Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back", tint = TextPrimary)
        }
      }
    }

    if (!isFullscreen) {
      // Portrait Episode Info, Source Switcher & Next Episode
      Column(
        modifier = Modifier.fillMaxSize().padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
      ) {
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Column(modifier = Modifier.weight(1f)) {
            Text(
              text = "S${target.seasonNumber} • ${strings.episodeNumberLabel} ${target.episodeNumber}",
              style = MaterialTheme.typography.titleLarge,
              color = TextPrimary,
            )
            if (activeSource != null) {
              Text(
                text = "${activeSource.sourceName} • ${activeSource.quality} • ${activeSource.language}/${activeSource.subtitleLanguage}",
                style = MaterialTheme.typography.bodyMedium,
                color = ElectricBlue,
              )
            }
          }
          Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (previousEpisode != null) {
              OutlinedButton(
                onClick = {
                  viewModel.saveProgress(currentUserId, currentPositionMs, durationMs)
                  viewModel.selectEpisode(
                    previousEpisode.seasonNumber,
                    previousEpisode.episodeNumber,
                    currentUserId,
                  )
                },
                modifier = Modifier.testTag("player_previous_episode_button"),
              ) {
                Icon(Icons.Rounded.SkipPrevious, contentDescription = null)
                Spacer(modifier = Modifier.width(4.dp))
                Text(strings.previousEpisode)
              }
            }
            if (nextEpisode != null) {
              Button(
                onClick = {
                  viewModel.saveProgress(currentUserId, currentPositionMs, durationMs, markCompleted = true)
                  viewModel.selectEpisode(nextEpisode.seasonNumber, nextEpisode.episodeNumber, currentUserId)
                },
                colors = ButtonDefaults.buttonColors(containerColor = RoyalViolet),
                modifier = Modifier.testTag("player_next_episode_button"),
              ) {
                Icon(Icons.Rounded.SkipNext, contentDescription = null)
                Spacer(modifier = Modifier.width(4.dp))
                Text(strings.nextEpisode)
              }
            }
          }
        }

        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
          OutlinedButton(
            onClick = { showSourcesSheet = true },
            modifier = Modifier.weight(1f).testTag("player_sources_button"),
          ) {
            Icon(Icons.Rounded.Layers, contentDescription = null)
            Spacer(modifier = Modifier.width(6.dp))
            Text("${strings.selectSource} (${sources.size})")
          }
          OutlinedButton(
            onClick = { showEpisodesSheet = true },
            modifier = Modifier.weight(1f).testTag("player_episodes_button"),
          ) {
            Icon(Icons.AutoMirrored.Rounded.PlaylistPlay, contentDescription = null)
            Spacer(modifier = Modifier.width(6.dp))
            Text(strings.episodeList)
          }
        }

        Text(
          text = strings.episodeList,
          style = MaterialTheme.typography.titleMedium,
          color = TextPrimary,
        )
        LazyColumn(
          verticalArrangement = Arrangement.spacedBy(8.dp),
          contentPadding = PaddingValues(bottom = 16.dp),
        ) {
          items(episodes, key = { it.id }) { ep ->
            val selected =
              ep.seasonNumber == target.seasonNumber && ep.episodeNumber == target.episodeNumber
            Surface(
              modifier =
                Modifier.fillMaxWidth().clickable {
                  viewModel.selectEpisode(ep.seasonNumber, ep.episodeNumber, currentUserId)
                },
              shape = RoundedCornerShape(12.dp),
              color = if (selected) RoyalViolet.copy(alpha = 0.28f) else ElevatedNight,
              border = BorderStroke(1.dp, if (selected) ElectricBlue else SurfaceBorder),
            ) {
              Row(
                modifier = Modifier.padding(12.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
              ) {
                Column(modifier = Modifier.weight(1f)) {
                  Text(
                    text = "S${ep.seasonNumber} • ${strings.episodeNumberLabel} ${ep.episodeNumber}",
                    style = MaterialTheme.typography.labelLarge,
                    color = ElectricBlue,
                  )
                  if (!ep.title.isNullOrBlank()) {
                    Text(ep.title, style = MaterialTheme.typography.bodyMedium, color = TextPrimary)
                  }
                }
                Icon(Icons.Rounded.PlayArrow, contentDescription = null, tint = TextPrimary)
              }
            }
          }
        }
      }
    }
  }

  // Source Switcher Sheet
  if (showSourcesSheet) {
    ModalBottomSheet(onDismissRequest = { showSourcesSheet = false }, containerColor = ElevatedNight) {
      Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(strings.selectSource, style = MaterialTheme.typography.titleLarge)
        if (sources.isEmpty()) {
          Text(strings.noSourceTitle, color = TextSecondary)
        } else {
          sources.forEach { src ->
            val selected = src.id == activeSource?.id
            Surface(
              onClick = {
                viewModel.selectSource(src.id)
                showSourcesSheet = false
              },
              shape = RoundedCornerShape(12.dp),
              color = if (selected) RoyalViolet.copy(alpha = 0.3f) else ObsidianBlack,
              border = BorderStroke(1.dp, if (selected) ElectricBlue else SurfaceBorder),
              modifier = Modifier.fillMaxWidth(),
            ) {
              Row(
                modifier = Modifier.padding(14.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
              ) {
                Column {
                  Text(src.sourceName, fontWeight = FontWeight.Bold)
                  Text(
                    "${src.sourceType} • ${src.quality} • ${src.language} / Sub: ${src.subtitleLanguage}",
                    style = MaterialTheme.typography.bodyMedium,
                    color = TextSecondary,
                  )
                }
                if (src.isPrimary) {
                  Text("Primary", color = ElectricBlue, style = MaterialTheme.typography.labelSmall)
                }
              }
            }
          }
        }
        Spacer(modifier = Modifier.height(16.dp))
      }
    }
  }

  // Playback Speed Sheet
  if (showSpeedSheet && exoPlayer != null) {
    ModalBottomSheet(onDismissRequest = { showSpeedSheet = false }, containerColor = ElevatedNight) {
      Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(strings.playbackSpeed, style = MaterialTheme.typography.titleLarge)
        listOf(0.5f, 0.75f, 1.0f, 1.25f, 1.5f, 2.0f).forEach { spd ->
          Surface(
            onClick = {
              playbackSpeed = spd
              exoPlayer.playbackParameters = PlaybackParameters(spd)
              showSpeedSheet = false
            },
            shape = RoundedCornerShape(10.dp),
            color = if (playbackSpeed == spd) RoyalViolet else ObsidianBlack,
            modifier = Modifier.fillMaxWidth(),
          ) {
            Text("${spd}x", modifier = Modifier.padding(14.dp))
          }
        }
        Spacer(modifier = Modifier.height(16.dp))
      }
    }
  }

  // Quality Sheet (Media3 video track groups or multi-source quality)
  if (showQualitySheet) {
    ModalBottomSheet(onDismissRequest = { showQualitySheet = false }, containerColor = ElevatedNight) {
      Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(strings.selectQuality, style = MaterialTheme.typography.titleLarge)
        val videoGroups =
          currentTracks.groups.filter { it.type == C.TRACK_TYPE_VIDEO && it.isSupported }
        if (exoPlayer != null && videoGroups.isNotEmpty()) {
          Surface(
            onClick = {
              exoPlayer.trackSelectionParameters =
                exoPlayer.trackSelectionParameters.buildUpon().clearOverridesOfType(C.TRACK_TYPE_VIDEO).build()
              showQualitySheet = false
            },
            shape = RoundedCornerShape(10.dp),
            color = ObsidianBlack,
            modifier = Modifier.fillMaxWidth(),
          ) {
            Text("Auto", modifier = Modifier.padding(14.dp))
          }
          videoGroups.forEach { group ->
            for (i in 0 until group.length) {
              val format = group.getTrackFormat(i)
              Surface(
                onClick = {
                  exoPlayer.trackSelectionParameters =
                    exoPlayer.trackSelectionParameters
                      .buildUpon()
                      .setOverrideForType(TrackSelectionOverride(group.mediaTrackGroup, i))
                      .build()
                  showQualitySheet = false
                },
                shape = RoundedCornerShape(10.dp),
                color = if (group.isTrackSelected(i)) RoyalViolet else ObsidianBlack,
                modifier = Modifier.fillMaxWidth(),
              ) {
                Text("${format.height}p", modifier = Modifier.padding(14.dp))
              }
            }
          }
        } else {
          sources.forEach { src ->
            Surface(
              onClick = {
                viewModel.selectSource(src.id)
                showQualitySheet = false
              },
              shape = RoundedCornerShape(10.dp),
              color = if (src.id == activeSource?.id) RoyalViolet else ObsidianBlack,
              modifier = Modifier.fillMaxWidth(),
            ) {
              Text("${src.quality} (${src.sourceName})", modifier = Modifier.padding(14.dp))
            }
          }
        }
        Spacer(modifier = Modifier.height(16.dp))
      }
    }
  }

  // Subtitle Track Sheet
  if (showSubtitleSheet) {
    ModalBottomSheet(onDismissRequest = { showSubtitleSheet = false }, containerColor = ElevatedNight) {
      Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(strings.selectSubtitle, style = MaterialTheme.typography.titleLarge)
        val textGroups = currentTracks.groups.filter { it.type == C.TRACK_TYPE_TEXT }
        if (exoPlayer != null && textGroups.isNotEmpty()) {
          Surface(
            onClick = {
              exoPlayer.trackSelectionParameters =
                exoPlayer.trackSelectionParameters
                  .buildUpon()
                  .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, true)
                  .build()
              showSubtitleSheet = false
            },
            shape = RoundedCornerShape(10.dp),
            color = ObsidianBlack,
            modifier = Modifier.fillMaxWidth(),
          ) {
            Text("Off", modifier = Modifier.padding(14.dp))
          }
          textGroups.forEach { group ->
            for (i in 0 until group.length) {
              val fmt = group.getTrackFormat(i)
              Surface(
                onClick = {
                  exoPlayer.trackSelectionParameters =
                    exoPlayer.trackSelectionParameters
                      .buildUpon()
                      .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, false)
                      .setOverrideForType(TrackSelectionOverride(group.mediaTrackGroup, i))
                      .build()
                  showSubtitleSheet = false
                },
                shape = RoundedCornerShape(10.dp),
                color = if (group.isTrackSelected(i)) RoyalViolet else ObsidianBlack,
                modifier = Modifier.fillMaxWidth(),
              ) {
                Text(fmt.label ?: fmt.language ?: "Track ${i + 1}", modifier = Modifier.padding(14.dp))
              }
            }
          }
        } else {
          Text(activeSource?.subtitleLanguage ?: "N/A", color = TextSecondary)
        }
        Spacer(modifier = Modifier.height(16.dp))
      }
    }
  }

  if (showEpisodesSheet) {
    ModalBottomSheet(onDismissRequest = { showEpisodesSheet = false }, containerColor = ElevatedNight) {
      LazyColumn(
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        items(episodes, key = { "sheet_${it.id}" }) { ep ->
          Surface(
            onClick = {
              viewModel.selectEpisode(ep.seasonNumber, ep.episodeNumber, currentUserId)
              showEpisodesSheet = false
            },
            shape = RoundedCornerShape(10.dp),
            color = ObsidianBlack,
            modifier = Modifier.fillMaxWidth(),
          ) {
            Text(
              text = "S${ep.seasonNumber} • ${strings.episodeNumberLabel} ${ep.episodeNumber} ${ep.title.orEmpty()}",
              modifier = Modifier.padding(14.dp),
            )
          }
        }
      }
    }
  }
}

@SuppressLint("SetJavaScriptEnabled")
@Composable
private fun HardenedEmbedWebView(url: String, modifier: Modifier = Modifier) {
  if (!UrlSafetyValidator.isSafeHttpsUrl(url)) return
  AndroidView(
    factory = { context ->
      WebView(context).apply {
        settings.javaScriptEnabled = true
        settings.domStorageEnabled = true
        settings.mediaPlaybackRequiresUserGesture = false
        settings.allowFileAccess = false
        settings.allowContentAccess = false
        webViewClient =
          object : WebViewClient() {
            override fun shouldOverrideUrlLoading(
              view: WebView?,
              request: WebResourceRequest?,
            ): Boolean {
              val targetUrl = request?.url?.toString().orEmpty()
              return !UrlSafetyValidator.isSafeHttpsUrl(targetUrl)
            }
          }
        loadUrl(url)
      }
    },
    modifier = modifier,
  )
}

private fun formatDuration(ms: Long): String {
  val totalSeconds = (ms / 1000L).coerceAtLeast(0L)
  val minutes = totalSeconds / 60L
  val seconds = totalSeconds % 60L
  return "%02d:%02d".format(minutes, seconds)
}
