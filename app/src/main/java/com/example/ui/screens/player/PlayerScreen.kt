package com.example.ui.screens.player

import android.annotation.SuppressLint
import android.app.Activity
import android.app.PictureInPictureParams
import android.content.pm.ActivityInfo
import android.graphics.Color as AndroidColor
import android.net.Uri
import android.os.Build
import android.util.Rational
import android.view.ViewGroup
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.annotation.OptIn
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.PlaylistPlay
import androidx.compose.material.icons.automirrored.rounded.VolumeOff
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.Audiotrack
import androidx.compose.material.icons.rounded.BugReport
import androidx.compose.material.icons.rounded.ClosedCaption
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.FastForward
import androidx.compose.material.icons.rounded.Forward10
import androidx.compose.material.icons.rounded.Fullscreen
import androidx.compose.material.icons.rounded.FullscreenExit
import androidx.compose.material.icons.rounded.HighQuality
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PictureInPictureAlt
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.PlayCircle
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Replay10
import androidx.compose.material.icons.rounded.SettingsApplications
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.VideoLibrary
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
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
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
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
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.ui.CaptionStyleCompat
import androidx.media3.ui.PlayerView
import androidx.media3.ui.SubtitleView
import com.example.core.ads.AdGateState
import com.example.core.i18n.LocalAnimoraStrings
import com.example.core.security.UrlSafetyValidator
import com.example.data.local.HealthFailureCategory
import com.example.data.local.SourceType
import com.example.data.local.SubtitleStylePreset
import com.example.data.repository.EpisodeReportReasons
import com.example.ui.theme.AmberGold
import com.example.ui.theme.CrimsonError
import com.example.ui.theme.ElectricBlue
import com.example.ui.theme.EmeraldSuccess
import com.example.ui.theme.ObsidianBlack
import com.example.ui.theme.SunsetAmberPlay
import com.example.ui.theme.SunsetBorder
import com.example.ui.theme.SunsetCanvas
import com.example.ui.theme.SunsetCardElevated
import com.example.ui.theme.SunsetCardSurface
import com.example.ui.theme.SunsetCrimson
import com.example.ui.theme.SunsetCrimsonBright
import com.example.ui.theme.SunsetDeepSurface
import com.example.ui.theme.SunsetSkyAction
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import kotlinx.coroutines.delay

@kotlin.OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@OptIn(UnstableApi::class)
@Composable
fun PlayerScreen(
  viewModel: PlayerViewModel,
  currentUserId: String?,
  isAdmin: Boolean,
  isInPictureInPictureMode: Boolean = false,
  onBack: () -> Unit,
  onOpenAdminSources: () -> Unit,
) {
  val strings = LocalAnimoraStrings.current
  val context = LocalContext.current
  val activity = context as? Activity

  val target by viewModel.target.collectAsStateWithLifecycle()
  val episodes by viewModel.episodes.collectAsStateWithLifecycle()
  val rawSources by viewModel.sources.collectAsStateWithLifecycle()
  val rankedSources by viewModel.resolvedSources.collectAsStateWithLifecycle()
  val isResolvingSources by viewModel.isResolvingSources.collectAsStateWithLifecycle()
  val resolutionDiagnosticHint by viewModel.resolutionDiagnosticHint.collectAsStateWithLifecycle()
  val selectedSourceId by viewModel.selectedSourceId.collectAsStateWithLifecycle()
  val initialPositionMs by viewModel.initialPositionMs.collectAsStateWithLifecycle()
  val defaultSpeed by viewModel.defaultSpeed.collectAsStateWithLifecycle()
  val preferredSubLang by viewModel.preferredSubtitleLang.collectAsStateWithLifecycle()
  val autoPlayNext by viewModel.autoPlayNext.collectAsStateWithLifecycle()
  val skipIntroEnabled by viewModel.skipIntroEnabled.collectAsStateWithLifecycle()
  val skipOutroEnabled by viewModel.skipOutroEnabled.collectAsStateWithLifecycle()
  val subtitleScale by viewModel.subtitleScale.collectAsStateWithLifecycle()
  val subtitleStyle by viewModel.subtitleStyle.collectAsStateWithLifecycle()
  val failoverBannerVisible by viewModel.failoverBannerVisible.collectAsStateWithLifecycle()
  val reportFeedback by viewModel.reportFeedback.collectAsStateWithLifecycle()
  val adGateState by viewModel.adGateState.collectAsStateWithLifecycle()
  val isAdCleared = adGateState is AdGateState.Cleared
  val snackbarHostState = remember { SnackbarHostState() }

  val activeSource = viewModel.resolveActiveSource(rankedSources, rawSources, selectedSourceId)
  val activeResolvedSource =
    rankedSources.firstOrNull { it.source.id == activeSource?.id }
  val currentEpisodeEntity =
    episodes.firstOrNull {
      it.seasonNumber == target.seasonNumber && it.episodeNumber == target.episodeNumber
    }

  // Real skip markers only (source overrides episode metadata; 0L/0L means unavailable — never fabricated)
  val introStartMs =
    activeSource?.introStartMs?.takeIf { activeSource.introEndMs > it }
      ?: currentEpisodeEntity?.introStartMs ?: 0L
  val introEndMs =
    activeSource?.introEndMs?.takeIf { it > introStartMs }
      ?: currentEpisodeEntity?.introEndMs ?: 0L
  val outroStartMs =
    activeSource?.outroStartMs?.takeIf { activeSource.outroEndMs > it }
      ?: currentEpisodeEntity?.outroStartMs ?: 0L
  val outroEndMs =
    activeSource?.outroEndMs?.takeIf { it > outroStartMs }
      ?: currentEpisodeEntity?.outroEndMs ?: 0L

  var isFullscreen by remember { mutableStateOf(false) }
  var showControls by remember { mutableStateOf(true) }
  var isPlaying by remember { mutableStateOf(true) }
  var isBuffering by remember { mutableStateOf(false) }
  var playbackRetryNonce by remember(activeSource?.id) { mutableIntStateOf(0) }
  var hasConfirmedPlaybackForSource by remember(activeSource?.id, playbackRetryNonce) { mutableStateOf(false) }
  var categorizedError by remember { mutableStateOf<CategorizedPlaybackError?>(null) }
  var isMuted by remember { mutableStateOf(false) }
  var playbackSpeed by remember { mutableFloatStateOf(1.0f) }
  var currentTracks by remember { mutableStateOf(Tracks.EMPTY) }
  var nextEpisodeCountdownSec by remember(target) { mutableIntStateOf(0) }
  var countdownCancelled by remember(target) { mutableStateOf(false) }
  var isSponsorAdRunning by remember(target) { mutableStateOf(false) }
  var sponsorSecondsLeft by remember(target) { mutableIntStateOf(8) }

  var showSourcesSheet by remember { mutableStateOf(false) }
  var showEpisodesSheet by remember { mutableStateOf(false) }
  var showSpeedSheet by remember { mutableStateOf(false) }
  var showQualitySheet by remember { mutableStateOf(false) }
  var showSubtitleSheet by remember { mutableStateOf(false) }
  var showAudioSheet by remember { mutableStateOf(false) }
  var showIssueReportDialog by remember { mutableStateOf(false) }

  LaunchedEffect(reportFeedback) {
    reportFeedback?.let {
      snackbarHostState.showSnackbar(it)
      viewModel.clearReportFeedback()
    }
  }

  LaunchedEffect(defaultSpeed) {
    playbackSpeed = defaultSpeed
  }

  LaunchedEffect(target, currentUserId) {
    viewModel.loadSavedPosition(currentUserId)
    viewModel.preloadAdIfNeeded()
  }

  LaunchedEffect(isSponsorAdRunning, target) {
    if (isSponsorAdRunning) {
      sponsorSecondsLeft = 8
      while (sponsorSecondsLeft > 0) {
        delay(1000L)
        sponsorSecondsLeft -= 1
      }
      isSponsorAdRunning = false
      viewModel.unlockCurrentEpisodeAfterAd(watchedFullAd = true)
    }
  }

  LaunchedEffect(activeSource?.id) {
    categorizedError = null
  }

  // Handle fullscreen orientation and system bars
  DisposableEffect(isFullscreen, isInPictureInPictureMode) {
    if (activity != null && !isInPictureInPictureMode) {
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
    remember(activeSource?.id, activeResolvedSource?.playbackUri, playbackRetryNonce) {
      if (isNativeExoSource && activeSource != null) {
        val streamUri = activeResolvedSource?.playbackUri?.ifBlank { activeSource.url } ?: activeSource.url
        val isLocalOffline =
          activeResolvedSource?.isLocalOffline == true || streamUri.startsWith("file://")
        val playerBuilder = ExoPlayer.Builder(context)
        if (!isLocalOffline) {
          val httpConfig =
            PlayerViewModel.buildSafeExoHttpConfig(activeResolvedSource?.playbackHeaders.orEmpty())
          val httpFactory =
            DefaultHttpDataSource.Factory()
              .setUserAgent(httpConfig.userAgent)
              .setAllowCrossProtocolRedirects(true)
              .setConnectTimeoutMs(15_000)
              .setReadTimeoutMs(20_000)
              .apply {
                if (httpConfig.requestProperties.isNotEmpty()) {
                  setDefaultRequestProperties(httpConfig.requestProperties)
                }
              }
          playerBuilder.setMediaSourceFactory(DefaultMediaSourceFactory(httpFactory))
        }
        viewModel.reportPlayerLifecycle(
          sourceId = activeSource.id,
          sourceName = activeSource.sourceName,
          state = "LOADING",
        )
        playerBuilder.build().apply {
          val builder = MediaItem.Builder().setUri(streamUri)
          when (viewModel.sourceTypeOf(activeSource)) {
            SourceType.HLS_M3U8 -> builder.setMimeType(MimeTypes.APPLICATION_M3U8)
            SourceType.DASH_MPD -> builder.setMimeType(MimeTypes.APPLICATION_MPD)
            SourceType.DIRECT_MP4 -> {
              val explicitMime =
                activeResolvedSource?.explicitMimeType?.takeIf { it.startsWith("video/") }
                  ?: MimeTypes.VIDEO_MP4
              builder.setMimeType(explicitMime)
            }
            else -> Unit
          }
          val subtitleConfigs =
            activeResolvedSource
              ?.externalSubtitles
              .orEmpty()
              .filter { UrlSafetyValidator.isSafeHttpsUrl(it.url) }
              .map { sub ->
                val isDefault = sub.language.equals(preferredSubLang, ignoreCase = true)
                MediaItem.SubtitleConfiguration.Builder(Uri.parse(sub.url))
                  .setMimeType(sub.mimeType)
                  .setLanguage(sub.language)
                  .setLabel(sub.label)
                  .setSelectionFlags(if (isDefault) C.SELECTION_FLAG_DEFAULT else 0)
                  .build()
              }
          if (subtitleConfigs.isNotEmpty()) {
            builder.setSubtitleConfigurations(subtitleConfigs)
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
          playWhenReady = isAdCleared
        }
      } else null
    }

  LaunchedEffect(exoPlayer, isAdCleared) {
    if (exoPlayer != null) {
      if (isAdCleared) {
        exoPlayer.playWhenReady = true
        exoPlayer.play()
      } else {
        exoPlayer.playWhenReady = false
        exoPlayer.pause()
      }
    }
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

  // Timeout watchdog so ExoPlayer buffering never hangs indefinitely on unresponsive CDNs
  LaunchedEffect(
    exoPlayer,
    activeSource?.id,
    playbackRetryNonce,
    isBuffering,
    hasConfirmedPlaybackForSource,
    categorizedError,
  ) {
    val src = activeSource ?: return@LaunchedEffect
    if (exoPlayer != null && isBuffering && !hasConfirmedPlaybackForSource && categorizedError == null) {
      delay(20_000L)
      if (isBuffering && !hasConfirmedPlaybackForSource && categorizedError == null) {
        val timeoutMsg = "انتهت مهلة بدء تشغيل المصدر (20 ثانية) دون استجابة الخادم."
        val switched =
          viewModel.reportPlaybackFailureAndFailover(
            failedSourceId = src.id,
            errorMessage = timeoutMsg,
            failureCategory = HealthFailureCategory.TIMEOUT,
            errorCodeName = "PLAYBACK_INIT_TIMEOUT",
          )
        if (!switched) {
          categorizedError =
            CategorizedPlaybackError(
              category = HealthFailureCategory.TIMEOUT,
              titleAr = "انتهت مهلة بدء التشغيل",
              messageAr = timeoutMsg,
              errorCodeName = "PLAYBACK_INIT_TIMEOUT",
            )
        }
        isBuffering = false
      }
    }
  }

  DisposableEffect(exoPlayer, activeSource?.id, playbackRetryNonce) {
    val listener =
      object : Player.Listener {
        override fun onIsPlayingChanged(playing: Boolean) {
          isPlaying = playing
          val src = activeSource
          if (playing && src != null && exoPlayer?.playbackState == Player.STATE_READY) {
            if (!hasConfirmedPlaybackForSource) {
              hasConfirmedPlaybackForSource = true
              viewModel.reportPlayerLifecycle(
                sourceId = src.id,
                sourceName = src.sourceName,
                state = "PLAYING_VERIFIED",
                playerReadyAtMs = System.currentTimeMillis(),
              )
              viewModel.markSourceHealthy(src.id)
            }
          }
        }

        override fun onPlaybackStateChanged(playbackState: Int) {
          isBuffering = playbackState == Player.STATE_BUFFERING
          val src = activeSource
          if (playbackState == Player.STATE_BUFFERING && src != null) {
            viewModel.reportPlayerLifecycle(
              sourceId = src.id,
              sourceName = src.sourceName,
              state = "BUFFERING",
              bufferingStartedAtMs = System.currentTimeMillis(),
            )
          }
          if (playbackState == Player.STATE_READY && src != null) {
            val readyAt = System.currentTimeMillis()
            viewModel.reportPlayerLifecycle(
              sourceId = src.id,
              sourceName = src.sourceName,
              state = "READY",
              playerReadyAtMs = readyAt,
            )
            val actuallyPlaying =
              exoPlayer?.isPlaying == true || (exoPlayer?.currentPosition ?: 0L) > 0L
            if (actuallyPlaying && !hasConfirmedPlaybackForSource) {
              hasConfirmedPlaybackForSource = true
              viewModel.markSourceHealthy(src.id)
            }
          }
          if (playbackState == Player.STATE_ENDED) {
            if (src != null) {
              viewModel.reportPlayerLifecycle(
                sourceId = src.id,
                sourceName = src.sourceName,
                state = "ENDED",
              )
            }
            viewModel.saveProgress(
              userId = currentUserId,
              positionMs = exoPlayer?.currentPosition?.coerceAtLeast(0L) ?: 0L,
              durationMs = exoPlayer?.duration?.coerceAtLeast(0L) ?: 0L,
              markCompleted = true,
            )
            if (autoPlayNext && nextEpisode != null && !countdownCancelled) {
              nextEpisodeCountdownSec = 5
            }
          }
        }

        override fun onPlayerError(error: PlaybackException) {
          val mapped = viewModel.categorizePlaybackException(error)
          val switched =
            activeSource?.let { src ->
              viewModel.reportPlaybackFailureAndFailover(
                failedSourceId = src.id,
                errorMessage = mapped.messageAr,
                failureCategory = mapped.category,
                errorCodeName = mapped.errorCodeName ?: error.errorCodeName,
              )
            } ?: false
          if (!switched) {
            categorizedError = mapped
          }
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

  // Next episode countdown timer when playback ends
  LaunchedEffect(nextEpisodeCountdownSec, countdownCancelled) {
    if (nextEpisodeCountdownSec > 0 && !countdownCancelled && nextEpisode != null) {
      delay(1000L)
      if (nextEpisodeCountdownSec == 1) {
        nextEpisodeCountdownSec = 0
        viewModel.selectEpisode(nextEpisode.seasonNumber, nextEpisode.episodeNumber, currentUserId)
      } else {
        nextEpisodeCountdownSec -= 1
      }
    }
  }

  val sourcePool =
    if (rankedSources.isNotEmpty()) rankedSources.map { it.source } else rawSources

  Scaffold(
    snackbarHost = { SnackbarHost(snackbarHostState) },
    containerColor = SunsetCanvas,
  ) { scaffoldPad ->
    Column(
      modifier =
        Modifier.fillMaxSize()
          .padding(scaffoldPad)
          .background(
            Brush.verticalGradient(
              listOf(
                SunsetCanvas,
                SunsetDeepSurface,
                SunsetCanvas,
              )
            )
          )
    ) {
      // Cinema Video Stage with Ambient Glow Backdrop
      Box(
        modifier =
          if (isFullscreen || isInPictureInPictureMode) {
            Modifier.fillMaxSize().background(Color.Black)
          } else {
            Modifier.fillMaxWidth()
              .background(
                Brush.radialGradient(
                  listOf(
                    SunsetCrimson.copy(alpha = 0.24f),
                    SunsetAmberPlay.copy(alpha = 0.08f),
                    SunsetCanvas,
                  )
                )
              )
              .padding(horizontal = 8.dp, vertical = 6.dp)
              .clip(RoundedCornerShape(18.dp))
              .aspectRatio(16f / 9f)
              .background(Color.Black)
          }
      ) {
        if (activeSource == null) {
          if (isResolvingSources) {
            Column(
              modifier =
                Modifier.fillMaxSize()
                  .background(
                    Brush.radialGradient(
                      listOf(SunsetCrimson.copy(alpha = 0.24f), Color.Black)
                    )
                  )
                  .padding(20.dp)
                  .testTag("player_resolving_indicator"),
              horizontalAlignment = Alignment.CenterHorizontally,
              verticalArrangement = Arrangement.Center,
            ) {
              Surface(
                shape = CircleShape,
                color = SunsetCardSurface.copy(alpha = 0.88f),
                border = BorderStroke(1.dp, SunsetCrimsonBright.copy(alpha = 0.55f)),
              ) {
                CircularProgressIndicator(
                  color = SunsetCrimsonBright,
                  strokeWidth = 3.dp,
                  modifier = Modifier.padding(14.dp).size(34.dp),
                )
              }
              Spacer(modifier = Modifier.height(12.dp))
              Text(
                text = "جاري تجهيز أفضل سيرفرات المشاهدة...",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
                color = TextPrimary,
                textAlign = TextAlign.Center,
              )
              Spacer(modifier = Modifier.height(4.dp))
              Text(
                text = "ANIMORA Cinema Engine",
                style = MaterialTheme.typography.labelSmall,
                color = SunsetAmberPlay,
              )
            }
          } else {
            Column(
              modifier =
                Modifier.fillMaxSize()
                  .background(
                    Brush.verticalGradient(listOf(SunsetDeepSurface, Color.Black))
                  )
                  .padding(20.dp),
              horizontalAlignment = Alignment.CenterHorizontally,
              verticalArrangement = Arrangement.Center,
            ) {
              Surface(
                shape = CircleShape,
                color = AmberGold.copy(alpha = 0.14f),
                border = BorderStroke(1.dp, AmberGold.copy(alpha = 0.45f)),
              ) {
                Icon(
                  Icons.Rounded.VideoLibrary,
                  contentDescription = null,
                  tint = AmberGold,
                  modifier = Modifier.padding(12.dp).size(30.dp),
                )
              }
              Spacer(modifier = Modifier.height(10.dp))
              Text(
                text = strings.noSourceTitle,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = TextPrimary,
                textAlign = TextAlign.Center,
              )
              Spacer(modifier = Modifier.height(4.dp))
              Text(
                text = resolutionDiagnosticHint ?: strings.noSourceMessage,
                style = MaterialTheme.typography.bodySmall,
                color = TextSecondary,
                textAlign = TextAlign.Center,
                maxLines = 3,
                overflow = TextOverflow.Ellipsis,
              )
              Spacer(modifier = Modifier.height(12.dp))
              FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
              ) {
                Button(
                  onClick = { viewModel.retryResolveSources() },
                  colors = ButtonDefaults.buttonColors(containerColor = SunsetCrimson),
                  modifier = Modifier.testTag("player_retry_resolve_button"),
                ) {
                  Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                  Spacer(modifier = Modifier.width(6.dp))
                  Text(strings.retryButton)
                }
                OutlinedButton(
                  onClick = { showIssueReportDialog = true },
                  border = BorderStroke(1.dp, SunsetBorder),
                  modifier = Modifier.testTag("player_no_source_report_button"),
                ) {
                  Icon(Icons.Rounded.BugReport, contentDescription = null, modifier = Modifier.size(16.dp))
                  Spacer(modifier = Modifier.width(6.dp))
                  Text("الحلقة لا تعمل")
                }
                if (isAdmin) {
                  OutlinedButton(onClick = onOpenAdminSources) {
                    Icon(Icons.Rounded.SettingsApplications, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(strings.addSourceAction)
                  }
                }
              }
            }
          }
        } else if (viewModel.sourceTypeOf(activeSource) == SourceType.OFFICIAL_EMBED) {
          if (isAdCleared) {
            HardenedEmbedWebView(
              url = activeSource.url,
              hasAlternativeSource = sourcePool.size > 1,
              isFullscreen = isFullscreen,
              onToggleFullscreen = { isFullscreen = !isFullscreen },
              onError = { category, detail ->
                viewModel.reportEmbedLoadError(activeSource, category, detail)
              },
              onSwitchSource = { showSourcesSheet = true },
              onReportIssue = { showIssueReportDialog = true },
              modifier = Modifier.fillMaxSize(),
            )
          } else {
            Box(
              modifier =
                Modifier.fillMaxSize()
                  .background(
                    Brush.radialGradient(listOf(SunsetCrimson.copy(alpha = 0.28f), SunsetCanvas))
                  )
            )
          }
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
            update = { view ->
              view.player = exoPlayer
              view.subtitleView?.let { subView ->
                subView.setFractionalTextSize(SubtitleView.DEFAULT_TEXT_SIZE_FRACTION * subtitleScale)
                subView.setStyle(captionStyleForPreset(subtitleStyle))
              }
            },
            modifier =
              Modifier.fillMaxSize().clickable(enabled = !isInPictureInPictureMode && isAdCleared) {
                showControls = !showControls
              },
          )

          if (isAdCleared && isBuffering && categorizedError == null) {
            Surface(
              shape = CircleShape,
              color = SunsetCanvas.copy(alpha = 0.78f),
              border = BorderStroke(1.dp, SunsetCrimsonBright.copy(alpha = 0.55f)),
              modifier = Modifier.align(Alignment.Center),
            ) {
              CircularProgressIndicator(
                color = SunsetCrimsonBright,
                strokeWidth = 3.dp,
                modifier = Modifier.padding(12.dp).size(34.dp),
              )
            }
          }

          if (isAdCleared) {
            // Isolated 1000ms timer scope for skip-marker button & seek slider so root PlayerScreen avoids per-second recomposition
            PlayerIsolatedProgressAndControls(
              exoPlayer = exoPlayer,
              target = target,
              currentUserId = currentUserId,
              showControls = showControls,
              isInPictureInPictureMode = isInPictureInPictureMode,
              isPlaying = isPlaying,
              isMuted = isMuted,
              isFullscreen = isFullscreen,
              skipIntroEnabled = skipIntroEnabled,
              skipOutroEnabled = skipOutroEnabled,
              introStartMs = introStartMs,
              introEndMs = introEndMs,
              outroStartMs = outroStartMs,
              outroEndMs = outroEndMs,
              onSaveProgress = viewModel::saveProgress,
              onBack = onBack,
              onOpenSources = { showSourcesSheet = true },
              onOpenAudio = { showAudioSheet = true },
              onOpenQuality = { showQualitySheet = true },
              onOpenSubtitles = { showSubtitleSheet = true },
              onOpenSpeed = { showSpeedSheet = true },
              onEnterPip = {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && activity != null) {
                  runCatching {
                    activity.enterPictureInPictureMode(
                      PictureInPictureParams.Builder()
                        .setAspectRatio(Rational(16, 9))
                        .build()
                    )
                  }
                }
              },
              canEnterPip = Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && activity != null,
              onToggleMute = {
                isMuted = !isMuted
                exoPlayer.volume = if (isMuted) 0f else 1f
              },
              onToggleFullscreen = { isFullscreen = !isFullscreen },
              modifier = Modifier.fillMaxSize(),
            )
          }

          // Next Episode Countdown Overlay
          if (isAdCleared && !isInPictureInPictureMode && nextEpisodeCountdownSec > 0 && nextEpisode != null) {
            Surface(
              color = SunsetCardSurface.copy(alpha = 0.96f),
              shape = RoundedCornerShape(18.dp),
              border = BorderStroke(1.dp, SunsetCrimsonBright.copy(alpha = 0.7f)),
              modifier = Modifier.align(Alignment.Center).padding(20.dp),
            ) {
              Column(
                modifier = Modifier.padding(20.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(10.dp),
              ) {
                Text(
                  text = "${strings.nextEpisodeCountdownTitle} ${nextEpisodeCountdownSec}s",
                  style = MaterialTheme.typography.titleMedium,
                  fontWeight = FontWeight.Bold,
                  color = TextPrimary,
                )
                Text(
                  text = "S${nextEpisode.seasonNumber} • ${strings.episodeNumberLabel} ${nextEpisode.episodeNumber}",
                  style = MaterialTheme.typography.bodyMedium,
                  color = SunsetAmberPlay,
                )
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                  OutlinedButton(
                    onClick = {
                      countdownCancelled = true
                      nextEpisodeCountdownSec = 0
                    }
                  ) {
                    Text(strings.cancelButton)
                  }
                  Button(
                    onClick = {
                      nextEpisodeCountdownSec = 0
                      viewModel.selectEpisode(
                        nextEpisode.seasonNumber,
                        nextEpisode.episodeNumber,
                        currentUserId,
                      )
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = SunsetCrimson),
                  ) {
                    Text(strings.playNowAction)
                  }
                }
              }
            }
          }

          val err = categorizedError
          if (isAdCleared && err != null) {
            Column(
              modifier =
                Modifier.fillMaxSize()
                  .background(ObsidianBlack.copy(alpha = 0.92f))
                  .padding(20.dp)
                  .testTag("player_error_overlay"),
              horizontalAlignment = Alignment.CenterHorizontally,
              verticalArrangement = Arrangement.Center,
            ) {
              Icon(
                Icons.Rounded.ErrorOutline,
                contentDescription = null,
                tint = CrimsonError,
                modifier = Modifier.size(36.dp),
              )
              Spacer(modifier = Modifier.height(6.dp))
              Text(
                text = err.titleAr,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = TextPrimary,
                textAlign = TextAlign.Center,
              )
              Spacer(modifier = Modifier.height(4.dp))
              Text(
                text = err.messageAr,
                style = MaterialTheme.typography.bodySmall,
                color = TextSecondary,
                textAlign = TextAlign.Center,
              )
              Spacer(modifier = Modifier.height(12.dp))
              FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
              ) {
                Button(
                  onClick = {
                    categorizedError = null
                    playbackRetryNonce++
                  },
                  colors = ButtonDefaults.buttonColors(containerColor = SunsetCrimson),
                ) {
                  Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                  Spacer(modifier = Modifier.width(4.dp))
                  Text(strings.retryButton)
                }
                if (sourcePool.size > 1) {
                  OutlinedButton(onClick = { showSourcesSheet = true }) {
                    Icon(Icons.Rounded.Layers, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("تبديل المصدر")
                  }
                }
                OutlinedButton(onClick = { showIssueReportDialog = true }) {
                  Icon(Icons.Rounded.BugReport, contentDescription = null, modifier = Modifier.size(16.dp))
                  Spacer(modifier = Modifier.width(4.dp))
                  Text("الحلقة لا تعمل")
                }
              }
            }
          }
        }

        // Luxury 3-Episode Ad Gate Overlay (Ep 1, 4, 7 mandatory; Ep 2, 3, 5, 6 skippable)
        val pendingAdPrompt = adGateState as? AdGateState.PromptRequired
        if (activeSource != null && pendingAdPrompt != null && !isInPictureInPictureMode) {
          LuxuryPreWatchAdGateOverlay(
            prompt = pendingAdPrompt,
            isSponsorAdRunning = isSponsorAdRunning,
            sponsorSecondsLeft = sponsorSecondsLeft,
            strings = strings,
            onWatchAd = {
              val shownRealAd =
                viewModel.tryShowAdMobInterstitial(
                  activity = activity,
                  onCompleted = { viewModel.unlockCurrentEpisodeAfterAd(watchedFullAd = true) },
                  onUnavailable = {
                    sponsorSecondsLeft = 8
                    isSponsorAdRunning = true
                  },
                )
              if (!shownRealAd) {
                sponsorSecondsLeft = 8
                isSponsorAdRunning = true
              }
            },
            onSkipAd = {
              isSponsorAdRunning = false
              viewModel.unlockCurrentEpisodeAfterAd(watchedFullAd = false)
            },
            modifier = Modifier.fillMaxSize(),
          )
        }

        if (!isInPictureInPictureMode &&
          (activeSource == null || viewModel.sourceTypeOf(activeSource) == SourceType.OFFICIAL_EMBED || !isAdCleared)
        ) {
          Surface(
            shape = CircleShape,
            color = ObsidianBlack.copy(alpha = 0.68f),
            border = BorderStroke(1.dp, Color.White.copy(alpha = 0.16f)),
            modifier = Modifier.align(Alignment.TopStart).padding(10.dp),
          ) {
            IconButton(onClick = onBack, modifier = Modifier.size(38.dp)) {
              Icon(
                Icons.AutoMirrored.Rounded.ArrowBack,
                contentDescription = strings.backAction,
                tint = TextPrimary,
                modifier = Modifier.size(20.dp),
              )
            }
          }
        }
      }

      if (failoverBannerVisible && !isInPictureInPictureMode) {
        Surface(
          color = SunsetCrimson.copy(alpha = 0.92f),
          border = BorderStroke(1.dp, SunsetAmberPlay.copy(alpha = 0.55f)),
          modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp),
          shape = RoundedCornerShape(12.dp),
        ) {
          Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Text(
              text = strings.failedSourceBanner,
              style = MaterialTheme.typography.labelMedium,
              color = TextPrimary,
              modifier = Modifier.weight(1f),
            )
            IconButton(onClick = viewModel::dismissFailoverBanner, modifier = Modifier.size(28.dp)) {
              Icon(Icons.Rounded.Close, contentDescription = "Dismiss", tint = TextPrimary, modifier = Modifier.size(16.dp))
            }
          }
        }
      }

      if (!isFullscreen && !isInPictureInPictureMode) {
        Column(
          modifier = Modifier.fillMaxSize().padding(horizontal = 14.dp, vertical = 10.dp),
          verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
          // Luxury Cinema Info & Episode Navigation Card
          Surface(
            shape = RoundedCornerShape(18.dp),
            color = SunsetCardSurface.copy(alpha = 0.94f),
            border = BorderStroke(1.dp, SunsetBorder),
            modifier = Modifier.fillMaxWidth(),
          ) {
            Column(
              modifier =
                Modifier.background(
                  Brush.horizontalGradient(
                    listOf(
                      SunsetCrimson.copy(alpha = 0.16f),
                      SunsetAmberPlay.copy(alpha = 0.08f),
                      Color.Transparent,
                    )
                  )
                ).padding(14.dp),
              verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
              Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
              ) {
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                  Surface(
                    shape = RoundedCornerShape(50),
                    color = SunsetCrimson.copy(alpha = 0.24f),
                    border = BorderStroke(1.dp, SunsetCrimsonBright.copy(alpha = 0.55f)),
                  ) {
                    Text(
                      text = strings.cinemaModeLabel,
                      style = MaterialTheme.typography.labelSmall,
                      color = SunsetAmberPlay,
                      fontWeight = FontWeight.Bold,
                      modifier = Modifier.padding(horizontal = 10.dp, vertical = 3.dp),
                    )
                  }
                  Text(
                    text = "S${target.seasonNumber} • ${strings.episodeNumberLabel} ${target.episodeNumber}",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.ExtraBold,
                    color = TextPrimary,
                  )
                  currentEpisodeEntity?.title?.takeIf { it.isNotBlank() }?.let { epTitle ->
                    Text(
                      text = epTitle,
                      style = MaterialTheme.typography.bodySmall,
                      color = TextSecondary,
                      maxLines = 1,
                      overflow = TextOverflow.Ellipsis,
                    )
                  }
                }

                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                  if (previousEpisode != null) {
                    OutlinedButton(
                      onClick = {
                        viewModel.saveProgress(
                          currentUserId,
                          exoPlayer?.currentPosition?.coerceAtLeast(0L) ?: 0L,
                          exoPlayer?.duration?.coerceAtLeast(0L) ?: 0L,
                        )
                        viewModel.selectEpisode(
                          previousEpisode.seasonNumber,
                          previousEpisode.episodeNumber,
                          currentUserId,
                        )
                      },
                      border = BorderStroke(1.dp, SunsetBorder),
                      contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                      modifier = Modifier.testTag("player_previous_episode_button"),
                    ) {
                      Icon(Icons.Rounded.SkipPrevious, contentDescription = null, modifier = Modifier.size(18.dp))
                      Spacer(modifier = Modifier.width(2.dp))
                      Text(strings.previousEpisode, style = MaterialTheme.typography.labelMedium)
                    }
                  }
                  if (nextEpisode != null) {
                    Button(
                      onClick = {
                        viewModel.saveProgress(
                          currentUserId,
                          exoPlayer?.currentPosition?.coerceAtLeast(0L) ?: 0L,
                          exoPlayer?.duration?.coerceAtLeast(0L) ?: 0L,
                          markCompleted = true,
                        )
                        viewModel.selectEpisode(nextEpisode.seasonNumber, nextEpisode.episodeNumber, currentUserId)
                      },
                      colors = ButtonDefaults.buttonColors(containerColor = SunsetCrimson),
                      contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                      modifier = Modifier.testTag("player_next_episode_button"),
                    ) {
                      Icon(Icons.Rounded.SkipNext, contentDescription = null, modifier = Modifier.size(18.dp))
                      Spacer(modifier = Modifier.width(2.dp))
                      Text(strings.nextEpisode, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                    }
                  }
                }
              }

              if (activeSource != null) {
                FlowRow(
                  horizontalArrangement = Arrangement.spacedBy(6.dp),
                  verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                  CinemaStatBadge(text = activeSource.sourceName, accent = SunsetSkyAction)
                  CinemaStatBadge(text = activeSource.quality, accent = EmeraldSuccess)
                  CinemaStatBadge(text = "${activeSource.language}/${activeSource.subtitleLanguage}", accent = AmberGold)
                }
              }

              // Sleek Action Bar inside Cinema Deck
              Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
              ) {
                Surface(
                  onClick = { showSourcesSheet = true },
                  shape = RoundedCornerShape(12.dp),
                  color = SunsetCardElevated,
                  border = BorderStroke(1.dp, SunsetCrimsonBright.copy(alpha = 0.45f)),
                  modifier = Modifier.weight(1f).testTag("player_sources_button"),
                ) {
                  Row(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically,
                  ) {
                    Icon(Icons.Rounded.Layers, contentDescription = null, tint = SunsetAmberPlay, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(5.dp))
                    Text(
                      text = "${strings.selectSource} (${sourcePool.size})",
                      style = MaterialTheme.typography.labelMedium,
                      color = TextPrimary,
                      maxLines = 1,
                      overflow = TextOverflow.Ellipsis,
                    )
                  }
                }
                Surface(
                  onClick = { showEpisodesSheet = true },
                  shape = RoundedCornerShape(12.dp),
                  color = SunsetCardElevated,
                  border = BorderStroke(1.dp, SunsetBorder),
                  modifier = Modifier.weight(1f).testTag("player_episodes_button"),
                ) {
                  Row(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically,
                  ) {
                    Icon(Icons.AutoMirrored.Rounded.PlaylistPlay, contentDescription = null, tint = TextPrimary, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(5.dp))
                    Text(
                      text = strings.episodeList,
                      style = MaterialTheme.typography.labelMedium,
                      color = TextPrimary,
                      maxLines = 1,
                    )
                  }
                }
                Surface(
                  onClick = { showIssueReportDialog = true },
                  shape = RoundedCornerShape(12.dp),
                  color = SunsetCardElevated,
                  border = BorderStroke(1.dp, CrimsonError.copy(alpha = 0.5f)),
                  modifier = Modifier.testTag("player_report_issue_button"),
                ) {
                  Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically,
                  ) {
                    Icon(Icons.Rounded.BugReport, contentDescription = "الحلقة لا تعمل", tint = CrimsonError, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("إبلاغ", style = MaterialTheme.typography.labelMedium, color = TextPrimary)
                  }
                }
              }
            }
          }

          if (episodes.isNotEmpty()) {
            Text(
              text = strings.quickSwitchLabel,
              style = MaterialTheme.typography.labelLarge,
              fontWeight = FontWeight.Bold,
              color = TextSecondary,
            )
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
              items(episodes, key = { "quick_${it.id}" }) { ep ->
                val selected =
                  ep.seasonNumber == target.seasonNumber && ep.episodeNumber == target.episodeNumber
                Surface(
                  onClick = { viewModel.selectEpisode(ep.seasonNumber, ep.episodeNumber, currentUserId) },
                  shape = RoundedCornerShape(12.dp),
                  color = if (selected) SunsetCrimson else SunsetCardSurface,
                  border = BorderStroke(1.dp, if (selected) SunsetCrimsonBright else SunsetBorder),
                ) {
                  Text(
                    text = "${strings.episodeNumberLabel} ${ep.episodeNumber}",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                    color = if (selected) Color.White else TextSecondary,
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                  )
                }
              }
            }
          }

          LazyColumn(
            verticalArrangement = Arrangement.spacedBy(8.dp),
            contentPadding = PaddingValues(bottom = 18.dp),
          ) {
            items(episodes, key = { it.id }) { ep ->
              val selected =
                ep.seasonNumber == target.seasonNumber && ep.episodeNumber == target.episodeNumber
              Surface(
                modifier =
                  Modifier.fillMaxWidth().clickable {
                    viewModel.selectEpisode(ep.seasonNumber, ep.episodeNumber, currentUserId)
                  },
                shape = RoundedCornerShape(14.dp),
                color = if (selected) SunsetCrimson.copy(alpha = 0.24f) else SunsetCardSurface,
                border = BorderStroke(1.dp, if (selected) SunsetCrimsonBright else SunsetBorder),
              ) {
                Row(
                  modifier = Modifier.padding(12.dp),
                  horizontalArrangement = Arrangement.SpaceBetween,
                  verticalAlignment = Alignment.CenterVertically,
                ) {
                  Row(
                    modifier = Modifier.weight(1f),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                  ) {
                    Surface(
                      shape = RoundedCornerShape(10.dp),
                      color = if (selected) SunsetCrimsonBright.copy(alpha = 0.24f) else SunsetDeepSurface,
                      border = BorderStroke(1.dp, if (selected) SunsetCrimsonBright else SunsetBorder),
                      modifier = Modifier.size(40.dp),
                    ) {
                      Box(contentAlignment = Alignment.Center) {
                        Text(
                          text = "${ep.episodeNumber}",
                          style = MaterialTheme.typography.titleSmall,
                          fontWeight = FontWeight.Bold,
                          color = if (selected) SunsetAmberPlay else TextPrimary,
                        )
                      }
                    }
                    Column(modifier = Modifier.weight(1f)) {
                      Text(
                        text = "S${ep.seasonNumber} • ${strings.episodeNumberLabel} ${ep.episodeNumber}",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold,
                        color = if (selected) SunsetAmberPlay else TextPrimary,
                      )
                      if (!ep.title.isNullOrBlank()) {
                        Text(
                          text = ep.title,
                          style = MaterialTheme.typography.bodySmall,
                          color = TextSecondary,
                          maxLines = 1,
                          overflow = TextOverflow.Ellipsis,
                        )
                      }
                    }
                  }
                  Icon(
                    imageVector = if (selected) Icons.Rounded.PlayCircle else Icons.Rounded.PlayArrow,
                    contentDescription = null,
                    tint = if (selected) SunsetAmberPlay else TextSecondary,
                  )
                }
              }
            }
          }
        }
      }
    }
  }

  // Source Switcher Sheet
  if (showSourcesSheet) {
    ModalBottomSheet(onDismissRequest = { showSourcesSheet = false }, containerColor = SunsetCardSurface) {
      Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(strings.selectSource, style = MaterialTheme.typography.titleLarge)
        if (sourcePool.isEmpty()) {
          Text(strings.noSourceTitle, color = TextSecondary)
        } else {
          sourcePool.forEach { src ->
            val selected = src.id == activeSource?.id
            Surface(
              onClick = {
                viewModel.selectSource(src.id)
                showSourcesSheet = false
              },
              shape = RoundedCornerShape(12.dp),
              color = if (selected) SunsetCrimson.copy(alpha = 0.28f) else SunsetCanvas,
              border = BorderStroke(1.dp, if (selected) SunsetCrimsonBright else SunsetBorder),
              modifier = Modifier.fillMaxWidth(),
            ) {
              Row(
                modifier = Modifier.padding(14.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
              ) {
                Column(modifier = Modifier.weight(1f)) {
                  Text(src.sourceName, fontWeight = FontWeight.Bold)
                  Text(
                    "${src.sourceType} • ${src.quality} • ${src.language} / Sub: ${src.subtitleLanguage}",
                    style = MaterialTheme.typography.bodyMedium,
                    color = TextSecondary,
                  )
                }
                if (src.isPrimary || src.id.startsWith("offline_")) {
                  Text(
                    if (src.id.startsWith("offline_")) "Offline" else "Primary",
                    color = SunsetAmberPlay,
                    style = MaterialTheme.typography.labelSmall,
                  )
                }
              }
            }
          }
        }
        Spacer(modifier = Modifier.height(16.dp))
      }
    }
  }

  // Audio Track Sheet
  if (showAudioSheet) {
    ModalBottomSheet(onDismissRequest = { showAudioSheet = false }, containerColor = SunsetCardSurface) {
      Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(strings.selectAudioTrack, style = MaterialTheme.typography.titleLarge)
        val audioGroups = currentTracks.groups.filter { it.type == C.TRACK_TYPE_AUDIO }
        if (exoPlayer != null && audioGroups.isNotEmpty()) {
          audioGroups.forEach { group ->
            for (i in 0 until group.length) {
              val fmt = group.getTrackFormat(i)
              Surface(
                onClick = {
                  exoPlayer.trackSelectionParameters =
                    exoPlayer.trackSelectionParameters
                      .buildUpon()
                      .setOverrideForType(TrackSelectionOverride(group.mediaTrackGroup, i))
                      .build()
                  showAudioSheet = false
                },
                shape = RoundedCornerShape(10.dp),
                color = if (group.isTrackSelected(i)) SunsetCrimson else SunsetCanvas,
                modifier = Modifier.fillMaxWidth(),
              ) {
                Text(
                  text = fmt.label ?: fmt.language?.uppercase() ?: "Audio ${i + 1}",
                  modifier = Modifier.padding(14.dp),
                )
              }
            }
          }
        } else {
          Text(activeSource?.language ?: "JA", color = TextSecondary)
        }
        Spacer(modifier = Modifier.height(16.dp))
      }
    }
  }

  // Playback Speed Sheet
  if (showSpeedSheet && exoPlayer != null) {
    ModalBottomSheet(onDismissRequest = { showSpeedSheet = false }, containerColor = SunsetCardSurface) {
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
            color = if (playbackSpeed == spd) SunsetCrimson else SunsetCanvas,
            modifier = Modifier.fillMaxWidth(),
          ) {
            Text("${spd}x", modifier = Modifier.padding(14.dp))
          }
        }
        Spacer(modifier = Modifier.height(16.dp))
      }
    }
  }

  // Quality Sheet
  if (showQualitySheet) {
    ModalBottomSheet(onDismissRequest = { showQualitySheet = false }, containerColor = SunsetCardSurface) {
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
            color = SunsetCanvas,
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
                color = if (group.isTrackSelected(i)) SunsetCrimson else SunsetCanvas,
                modifier = Modifier.fillMaxWidth(),
              ) {
                Text("${format.height}p", modifier = Modifier.padding(14.dp))
              }
            }
          }
        } else {
          sourcePool.forEach { src ->
            Surface(
              onClick = {
                viewModel.selectSource(src.id)
                showQualitySheet = false
              },
              shape = RoundedCornerShape(10.dp),
              color = if (src.id == activeSource?.id) SunsetCrimson else SunsetCanvas,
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

  // Subtitle Track, Size & Style Sheet
  if (showSubtitleSheet) {
    ModalBottomSheet(onDismissRequest = { showSubtitleSheet = false }, containerColor = SunsetCardSurface) {
      Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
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
            color = SunsetCanvas,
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
                color = if (group.isTrackSelected(i)) SunsetCrimson else SunsetCanvas,
                modifier = Modifier.fillMaxWidth(),
              ) {
                Text(fmt.label ?: fmt.language ?: "Track ${i + 1}", modifier = Modifier.padding(14.dp))
              }
            }
          }
        } else {
          Text(activeSource?.subtitleLanguage ?: "N/A", color = TextSecondary)
        }

        Text(strings.subtitleSizeLabel, style = MaterialTheme.typography.labelLarge)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          listOf(0.85f to "S", 1.0f to "M", 1.25f to "L", 1.5f to "XL").forEach { (scale, label) ->
            FilterChip(
              selected = subtitleScale == scale,
              onClick = { viewModel.setSubtitleScale(scale) },
              label = { Text(label) },
            )
          }
        }

        Text(strings.subtitleStyleLabel, style = MaterialTheme.typography.labelLarge)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          listOf(
            SubtitleStylePreset.DARK_BOX to strings.subtitleStyleDarkBox,
            SubtitleStylePreset.YELLOW_CLASSIC to strings.subtitleStyleYellow,
            SubtitleStylePreset.CLEAN_OUTLINE to strings.subtitleStyleOutline,
          ).forEach { (preset, label) ->
            FilterChip(
              selected = subtitleStyle == preset,
              onClick = { viewModel.setSubtitleStyle(preset) },
              label = { Text(label) },
            )
          }
        }
        Spacer(modifier = Modifier.height(16.dp))
      }
    }
  }

  if (showEpisodesSheet) {
    ModalBottomSheet(onDismissRequest = { showEpisodesSheet = false }, containerColor = SunsetCardSurface) {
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
            color = SunsetCanvas,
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

  if (showIssueReportDialog) {
    var selectedReason by remember(target, activeSource?.id) {
      mutableStateOf(
        if (activeSource != null && viewModel.sourceTypeOf(activeSource) == SourceType.OFFICIAL_EMBED) {
          EpisodeReportReasons.BROKEN_EMBED
        } else {
          EpisodeReportReasons.PLAYBACK_FAILED
        }
      )
    }
    var noteText by remember(target) { mutableStateOf("") }
    val reasons =
      listOf(
        EpisodeReportReasons.PLAYBACK_FAILED,
        EpisodeReportReasons.BROKEN_EMBED,
        EpisodeReportReasons.AUDIO_SUBTITLE_ISSUE,
        EpisodeReportReasons.WRONG_EPISODE,
        EpisodeReportReasons.SLOW_OR_BUFFERING,
      )
    AlertDialog(
      onDismissRequest = { showIssueReportDialog = false },
      title = { Text("الإبلاغ عن مشكلة • الحلقة ${target.episodeNumber}") },
      text = {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
          reasons.forEach { code ->
            Row(
              modifier = Modifier.fillMaxWidth().clickable { selectedReason = code },
              verticalAlignment = Alignment.CenterVertically,
            ) {
              RadioButton(selected = selectedReason == code, onClick = { selectedReason = code })
              Text(EpisodeReportReasons.labelAr(code), style = MaterialTheme.typography.bodyMedium)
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
              sourceId = activeSource?.id,
              reasonCode = selectedReason,
              note = noteText,
            )
            showIssueReportDialog = false
          },
          modifier = Modifier.testTag("player_submit_issue_report_button"),
        ) {
          Text("إرسال البلاغ")
        }
      },
      dismissButton = {
        TextButton(onClick = { showIssueReportDialog = false }) { Text(strings.cancelButton) }
      },
    )
  }
}

@OptIn(UnstableApi::class)
@Composable
private fun PlayerIsolatedProgressAndControls(
  exoPlayer: ExoPlayer,
  target: EpisodeTarget,
  currentUserId: String?,
  showControls: Boolean,
  isInPictureInPictureMode: Boolean,
  isPlaying: Boolean,
  isMuted: Boolean,
  isFullscreen: Boolean,
  skipIntroEnabled: Boolean,
  skipOutroEnabled: Boolean,
  introStartMs: Long,
  introEndMs: Long,
  outroStartMs: Long,
  outroEndMs: Long,
  onSaveProgress: (String?, Long, Long, Boolean) -> Unit,
  onBack: () -> Unit,
  onOpenSources: () -> Unit,
  onOpenAudio: () -> Unit,
  onOpenQuality: () -> Unit,
  onOpenSubtitles: () -> Unit,
  onOpenSpeed: () -> Unit,
  onEnterPip: () -> Unit,
  canEnterPip: Boolean,
  onToggleMute: () -> Unit,
  onToggleFullscreen: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val strings = LocalAnimoraStrings.current
  var currentPositionMs by remember { mutableLongStateOf(0L) }
  var durationMs by remember { mutableLongStateOf(0L) }
  var autoSkippedIntroForEpisode by remember(target) { mutableStateOf(false) }
  var autoSkippedOutroForEpisode by remember(target) { mutableStateOf(false) }

  LaunchedEffect(
    exoPlayer,
    skipIntroEnabled,
    skipOutroEnabled,
    introStartMs,
    introEndMs,
    outroStartMs,
    outroEndMs,
  ) {
    var tick = 0
    while (true) {
      val pos = exoPlayer.currentPosition.coerceAtLeast(0L)
      val dur = exoPlayer.duration.coerceAtLeast(0L)
      currentPositionMs = pos
      durationMs = dur
      if (skipIntroEnabled &&
        !autoSkippedIntroForEpisode &&
        introEndMs > introStartMs &&
        pos in introStartMs until introEndMs
      ) {
        autoSkippedIntroForEpisode = true
        exoPlayer.seekTo(introEndMs)
      }
      if (skipOutroEnabled &&
        !autoSkippedOutroForEpisode &&
        outroEndMs > outroStartMs &&
        pos in outroStartMs until outroEndMs
      ) {
        autoSkippedOutroForEpisode = true
        exoPlayer.seekTo(outroEndMs)
      }
      if (tick % 5 == 0 && pos > 0L) {
        onSaveProgress(currentUserId, pos, dur, false)
      }
      tick++
      delay(1000L)
    }
  }

  val inIntroWindow = introEndMs > introStartMs && currentPositionMs in introStartMs until introEndMs
  val inOutroWindow = outroEndMs > outroStartMs && currentPositionMs in outroStartMs until outroEndMs

  Box(modifier = modifier) {
    if (!isInPictureInPictureMode && (inIntroWindow || inOutroWindow)) {
      Button(
        onClick = {
          val dest = if (inIntroWindow) introEndMs else outroEndMs
          exoPlayer.seekTo(dest)
        },
        colors = ButtonDefaults.buttonColors(containerColor = SunsetCrimson, contentColor = Color.White),
        modifier =
          Modifier.align(Alignment.BottomEnd)
            .padding(end = 16.dp, bottom = if (showControls) 72.dp else 18.dp)
            .testTag("player_skip_marker_button"),
      ) {
        Icon(Icons.Rounded.FastForward, contentDescription = null)
        Spacer(modifier = Modifier.width(6.dp))
        Text(if (inIntroWindow) strings.skipIntroLabel else strings.skipOutroLabel)
      }
    }

    AnimatedVisibility(
      visible = showControls && !isInPictureInPictureMode,
      modifier = Modifier.fillMaxSize(),
    ) {
      Box(
        modifier =
          Modifier.fillMaxSize()
            .background(
              Brush.verticalGradient(
                listOf(
                  Color.Black.copy(alpha = 0.78f),
                  Color.Black.copy(alpha = 0.22f),
                  Color.Black.copy(alpha = 0.86f),
                )
              )
            )
            .padding(12.dp)
      ) {
        Row(
          modifier = Modifier.align(Alignment.TopCenter).fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
            Surface(
              shape = CircleShape,
              color = SunsetCardSurface.copy(alpha = 0.78f),
              border = BorderStroke(1.dp, Color.White.copy(alpha = 0.14f)),
            ) {
              IconButton(onClick = onBack, modifier = Modifier.size(36.dp)) {
                Icon(
                  Icons.AutoMirrored.Rounded.ArrowBack,
                  contentDescription = strings.backAction,
                  tint = TextPrimary,
                  modifier = Modifier.size(18.dp),
                )
              }
            }
            Spacer(modifier = Modifier.width(8.dp))
            Text(
              text = "S${target.seasonNumber} • ${strings.episodeNumberLabel} ${target.episodeNumber}",
              style = MaterialTheme.typography.titleSmall,
              fontWeight = FontWeight.Bold,
              color = TextPrimary,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
            )
          }
          Surface(
            shape = RoundedCornerShape(50),
            color = SunsetCardSurface.copy(alpha = 0.80f),
            border = BorderStroke(1.dp, Color.White.copy(alpha = 0.14f)),
          ) {
            Row(modifier = Modifier.padding(horizontal = 4.dp)) {
              IconButton(onClick = onOpenSources, modifier = Modifier.size(36.dp)) {
                Icon(Icons.Rounded.Layers, contentDescription = strings.selectSource, tint = SunsetAmberPlay, modifier = Modifier.size(18.dp))
              }
              IconButton(onClick = onOpenAudio, modifier = Modifier.size(36.dp)) {
                Icon(Icons.Rounded.Audiotrack, contentDescription = strings.selectAudioTrack, tint = TextPrimary, modifier = Modifier.size(18.dp))
              }
              IconButton(onClick = onOpenQuality, modifier = Modifier.size(36.dp)) {
                Icon(Icons.Rounded.HighQuality, contentDescription = strings.selectQuality, tint = TextPrimary, modifier = Modifier.size(18.dp))
              }
              IconButton(onClick = onOpenSubtitles, modifier = Modifier.size(36.dp)) {
                Icon(Icons.Rounded.ClosedCaption, contentDescription = strings.selectSubtitle, tint = TextPrimary, modifier = Modifier.size(18.dp))
              }
              IconButton(onClick = onOpenSpeed, modifier = Modifier.size(36.dp)) {
                Icon(Icons.Rounded.Speed, contentDescription = strings.playbackSpeed, tint = TextPrimary, modifier = Modifier.size(18.dp))
              }
              if (canEnterPip) {
                IconButton(onClick = onEnterPip, modifier = Modifier.size(36.dp)) {
                  Icon(Icons.Rounded.PictureInPictureAlt, contentDescription = strings.pipAction, tint = TextPrimary, modifier = Modifier.size(18.dp))
                }
              }
            }
          }
        }

        Row(
          modifier = Modifier.align(Alignment.Center),
          horizontalArrangement = Arrangement.spacedBy(24.dp),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Surface(
            shape = CircleShape,
            color = SunsetCardSurface.copy(alpha = 0.78f),
            border = BorderStroke(1.dp, Color.White.copy(alpha = 0.18f)),
          ) {
            IconButton(
              onClick = { exoPlayer.seekTo((exoPlayer.currentPosition - 10_000L).coerceAtLeast(0L)) },
              modifier = Modifier.size(46.dp),
            ) {
              Icon(Icons.Rounded.Replay10, contentDescription = "-10s", tint = TextPrimary, modifier = Modifier.size(28.dp))
            }
          }
          Surface(
            onClick = { if (exoPlayer.isPlaying) exoPlayer.pause() else exoPlayer.play() },
            shape = CircleShape,
            color = Color.Transparent,
            border = BorderStroke(1.5.dp, SunsetAmberPlay.copy(alpha = 0.85f)),
            shadowElevation = 12.dp,
            modifier = Modifier.size(62.dp),
          ) {
            Box(
              modifier =
                Modifier.fillMaxSize()
                  .background(Brush.linearGradient(listOf(SunsetCrimson, SunsetCrimsonBright))),
              contentAlignment = Alignment.Center,
            ) {
              Icon(
                imageVector = if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                contentDescription = null,
                tint = Color.White,
                modifier = Modifier.size(36.dp),
              )
            }
          }
          Surface(
            shape = CircleShape,
            color = SunsetCardSurface.copy(alpha = 0.78f),
            border = BorderStroke(1.dp, Color.White.copy(alpha = 0.18f)),
          ) {
            IconButton(
              onClick = { exoPlayer.seekTo(exoPlayer.currentPosition + 10_000L) },
              modifier = Modifier.size(46.dp),
            ) {
              Icon(Icons.Rounded.Forward10, contentDescription = "+10s", tint = TextPrimary, modifier = Modifier.size(28.dp))
            }
          }
        }

        Column(modifier = Modifier.align(Alignment.BottomCenter).fillMaxWidth()) {
          Slider(
            value = if (durationMs > 0L) currentPositionMs.toFloat() / durationMs.toFloat() else 0f,
            onValueChange = { frac ->
              if (durationMs > 0L) exoPlayer.seekTo((frac * durationMs).toLong())
            },
            colors =
              SliderDefaults.colors(
                thumbColor = SunsetCrimsonBright,
                activeTrackColor = SunsetCrimsonBright,
                inactiveTrackColor = Color.White.copy(alpha = 0.25f),
              ),
          )
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Surface(
              shape = RoundedCornerShape(50),
              color = SunsetCanvas.copy(alpha = 0.75f),
            ) {
              Text(
                text = "${formatDuration(currentPositionMs)} / ${formatDuration(durationMs)}",
                style = MaterialTheme.typography.labelSmall,
                color = TextPrimary,
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
              )
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
              IconButton(onClick = onToggleMute, modifier = Modifier.size(36.dp)) {
                Icon(
                  imageVector = if (isMuted) Icons.AutoMirrored.Rounded.VolumeOff else Icons.AutoMirrored.Rounded.VolumeUp,
                  contentDescription = "Mute",
                  tint = TextPrimary,
                )
              }
              IconButton(onClick = onToggleFullscreen, modifier = Modifier.size(36.dp)) {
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
}

@Composable
private fun LuxuryPreWatchAdGateOverlay(
  prompt: AdGateState.PromptRequired,
  isSponsorAdRunning: Boolean,
  sponsorSecondsLeft: Int,
  strings: com.example.core.i18n.AnimoraStrings,
  onWatchAd: () -> Unit,
  onSkipAd: () -> Unit,
  modifier: Modifier = Modifier,
) {
  Box(
    modifier =
      modifier
        .background(
          Brush.radialGradient(
            listOf(
              SunsetCrimson.copy(alpha = 0.34f),
              SunsetCanvas.copy(alpha = 0.96f),
            )
          )
        )
        .padding(14.dp)
        .testTag("player_ad_gate_overlay"),
    contentAlignment = Alignment.Center,
  ) {
    Surface(
      shape = RoundedCornerShape(18.dp),
      color = SunsetCardSurface.copy(alpha = 0.97f),
      border =
        BorderStroke(
          1.dp,
          if (prompt.isMandatory) SunsetAmberPlay.copy(alpha = 0.75f) else SunsetCrimsonBright.copy(alpha = 0.75f),
        ),
      modifier = Modifier.fillMaxWidth(0.95f),
    ) {
      Column(
        modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        Surface(
          shape = RoundedCornerShape(50),
          color =
            if (prompt.isMandatory) SunsetAmberPlay.copy(alpha = 0.16f)
            else SunsetCrimson.copy(alpha = 0.18f),
          border =
            BorderStroke(
              1.dp,
              if (prompt.isMandatory) SunsetAmberPlay.copy(alpha = 0.6f)
              else SunsetCrimsonBright.copy(alpha = 0.6f),
            ),
        ) {
          Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp),
          ) {
            if (prompt.isMandatory) {
              Icon(Icons.Rounded.Lock, contentDescription = null, tint = SunsetAmberPlay, modifier = Modifier.size(14.dp))
            }
            Text(
              text = if (prompt.isMandatory) strings.adMandatoryBadge else strings.adSkippableBadge,
              style = MaterialTheme.typography.labelSmall,
              fontWeight = FontWeight.Bold,
              color = if (prompt.isMandatory) SunsetAmberPlay else SunsetCrimsonBright,
            )
          }
        }

        Text(
          text = strings.adGateTitle,
          style = MaterialTheme.typography.titleMedium,
          fontWeight = FontWeight.ExtraBold,
          color = TextPrimary,
          textAlign = TextAlign.Center,
        )

        if (!isSponsorAdRunning) {
          Text(
            text = strings.adGateSharedMessage,
            style = MaterialTheme.typography.bodySmall,
            color = TextSecondary,
            textAlign = TextAlign.Center,
            maxLines = 3,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.testTag("player_ad_gate_message"),
          )

          Row(
            modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Button(
              onClick = onWatchAd,
              colors = ButtonDefaults.buttonColors(containerColor = SunsetCrimson, contentColor = Color.White),
              modifier = Modifier.weight(1f).testTag("player_ad_watch_button"),
            ) {
              Icon(Icons.Rounded.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
              Spacer(modifier = Modifier.width(4.dp))
              Text(
                text = strings.adWatchNowButton,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                fontWeight = FontWeight.Bold,
              )
            }

            if (!prompt.isMandatory) {
              OutlinedButton(
                onClick = onSkipAd,
                border = BorderStroke(1.dp, SunsetAmberPlay.copy(alpha = 0.7f)),
                modifier = Modifier.testTag("player_ad_skip_button"),
              ) {
                Text(strings.adSkipButton, color = SunsetAmberPlay, fontWeight = FontWeight.SemiBold)
              }
            }
          }
        } else {
          Text(
            text = strings.adSponsorPlayingLabel,
            style = MaterialTheme.typography.labelMedium,
            color = SunsetAmberPlay,
            fontWeight = FontWeight.Bold,
          )
          LinearProgressIndicator(
            progress = { ((8 - sponsorSecondsLeft).coerceIn(0, 8)) / 8f },
            color = SunsetCrimsonBright,
            trackColor = SunsetBorder,
            modifier = Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(50)),
          )
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Text(
              text = "${strings.adUnlockInSecondsLabel} ${sponsorSecondsLeft}s",
              style = MaterialTheme.typography.labelMedium,
              color = TextPrimary,
            )
            if (!prompt.isMandatory) {
              TextButton(
                onClick = onSkipAd,
                modifier = Modifier.testTag("player_ad_skip_button"),
              ) {
                Text(strings.adSkipButton, color = SunsetAmberPlay)
              }
            }
          }
        }
      }
    }
  }
}

@Composable
private fun CinemaStatBadge(text: String, accent: Color) {
  Surface(
    shape = RoundedCornerShape(50),
    color = accent.copy(alpha = 0.14f),
    border = BorderStroke(1.dp, accent.copy(alpha = 0.45f)),
  ) {
    Text(
      text = text,
      style = MaterialTheme.typography.labelSmall,
      color = accent,
      fontWeight = FontWeight.SemiBold,
      modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
    )
  }
}

@OptIn(UnstableApi::class)
private fun captionStyleForPreset(preset: SubtitleStylePreset): CaptionStyleCompat =
  when (preset) {
    SubtitleStylePreset.DARK_BOX ->
      CaptionStyleCompat(
        AndroidColor.WHITE,
        AndroidColor.argb(180, 0, 0, 0),
        AndroidColor.TRANSPARENT,
        CaptionStyleCompat.EDGE_TYPE_DROP_SHADOW,
        AndroidColor.BLACK,
        null,
      )
    SubtitleStylePreset.YELLOW_CLASSIC ->
      CaptionStyleCompat(
        AndroidColor.YELLOW,
        AndroidColor.TRANSPARENT,
        AndroidColor.TRANSPARENT,
        CaptionStyleCompat.EDGE_TYPE_OUTLINE,
        AndroidColor.BLACK,
        null,
      )
    SubtitleStylePreset.CLEAN_OUTLINE ->
      CaptionStyleCompat(
        AndroidColor.WHITE,
        AndroidColor.TRANSPARENT,
        AndroidColor.TRANSPARENT,
        CaptionStyleCompat.EDGE_TYPE_OUTLINE,
        AndroidColor.BLACK,
        null,
      )
  }

@kotlin.OptIn(ExperimentalLayoutApi::class)
@SuppressLint("SetJavaScriptEnabled")
@Composable
private fun HardenedEmbedWebView(
  url: String,
  hasAlternativeSource: Boolean,
  isFullscreen: Boolean,
  onToggleFullscreen: () -> Unit,
  onError: (HealthFailureCategory, String) -> Unit,
  onSwitchSource: () -> Unit,
  onReportIssue: () -> Unit,
  modifier: Modifier = Modifier,
) {
  if (!UrlSafetyValidator.isSafeHttpsUrl(url)) {
    Box(
      modifier = modifier.background(ObsidianBlack).padding(20.dp),
      contentAlignment = Alignment.Center,
    ) {
      Text(
        text = "رابط التضمين غير صالح أو ليس بصيغة HTTPS آمنة",
        color = CrimsonError,
        textAlign = TextAlign.Center,
      )
    }
    return
  }

  var isLoading by remember(url) { mutableStateOf(true) }
  var embedError by remember(url) { mutableStateOf<String?>(null) }
  var reloadNonce by remember(url) { mutableIntStateOf(0) }
  var webViewRef by remember { mutableStateOf<WebView?>(null) }

  LaunchedEffect(url, reloadNonce, isLoading) {
    if (isLoading && embedError == null) {
      delay(15_000L)
      if (isLoading && embedError == null) {
        isLoading = false
        val msg = "انتهت مهلة تحميل مشغل التضمين (15 ثانية). قد يكون المصدر بطيئاً أو محجوباً."
        embedError = msg
        onError(HealthFailureCategory.TIMEOUT, msg)
      }
    }
  }

  DisposableEffect(Unit) {
    onDispose {
      webViewRef?.apply {
        stopLoading()
        loadUrl("about:blank")
        clearHistory()
        removeAllViews()
        destroy()
      }
      webViewRef = null
    }
  }

  Box(modifier = modifier.background(Color.Black)) {
    AndroidView(
      factory = { context ->
        WebView(context).apply {
          setBackgroundColor(AndroidColor.BLACK)
          settings.javaScriptEnabled = true
          settings.domStorageEnabled = true
          settings.mediaPlaybackRequiresUserGesture = false
          settings.allowFileAccess = false
          settings.allowContentAccess = false
          settings.mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
          settings.setSupportMultipleWindows(false)
          settings.javaScriptCanOpenWindowsAutomatically = false
          tag = "$url#$reloadNonce"
          webViewClient =
            object : WebViewClient() {
              override fun shouldOverrideUrlLoading(
                view: WebView?,
                request: WebResourceRequest?,
              ): Boolean {
                val targetUrl = request?.url?.toString().orEmpty()
                return !UrlSafetyValidator.isSafeHttpsUrl(targetUrl)
              }

              override fun onPageStarted(
                view: WebView?,
                pageUrl: String?,
                favicon: android.graphics.Bitmap?,
              ) {
                isLoading = true
                embedError = null
              }

              override fun onPageFinished(view: WebView?, pageUrl: String?) {
                isLoading = false
              }

              override fun onReceivedError(
                view: WebView?,
                request: WebResourceRequest?,
                error: WebResourceError?,
              ) {
                if (request?.isForMainFrame == true) {
                  isLoading = false
                  val msg = "تعذّر تحميل صفحة التضمين (خطأ اتصال أو شهادة أمان)"
                  embedError = msg
                  onError(HealthFailureCategory.UNAVAILABLE_EMBED, msg)
                }
              }

              override fun onReceivedHttpError(
                view: WebView?,
                request: WebResourceRequest?,
                errorResponse: WebResourceResponse?,
              ) {
                if (request?.isForMainFrame == true && (errorResponse?.statusCode ?: 0) >= 400) {
                  isLoading = false
                  val code = errorResponse?.statusCode ?: 0
                  val msg = "صفحة التضمين أعادت استجابة غير صالحة (HTTP $code)"
                  embedError = msg
                  onError(HealthFailureCategory.HTTP_ERROR, msg)
                }
              }
            }
          webViewRef = this
          loadUrl(url)
        }
      },
      update = { webView ->
        val desiredTag = "$url#$reloadNonce"
        if (webView.tag != desiredTag) {
          webView.tag = desiredTag
          isLoading = true
          embedError = null
          webView.loadUrl(url)
        }
      },
      modifier = Modifier.fillMaxSize(),
    )

    if (!isLoading && embedError == null) {
      IconButton(
        onClick = onToggleFullscreen,
        modifier =
          Modifier.align(Alignment.BottomEnd)
            .padding(8.dp)
            .background(ObsidianBlack.copy(alpha = 0.65f), RoundedCornerShape(10.dp))
            .testTag("embed_fullscreen_button"),
      ) {
        Icon(
          imageVector = if (isFullscreen) Icons.Rounded.FullscreenExit else Icons.Rounded.Fullscreen,
          contentDescription = if (isFullscreen) "الخروج من ملء الشاشة" else "ملء الشاشة",
          tint = TextPrimary,
        )
      }
    }

    if (isLoading && embedError == null) {
      Column(
        modifier = Modifier.align(Alignment.Center),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        CircularProgressIndicator(color = ElectricBlue, modifier = Modifier.size(36.dp))
        Text(
          text = "جاري تحميل مشغل التضمين...",
          style = MaterialTheme.typography.labelMedium,
          color = TextPrimary,
        )
      }
    }

    embedError?.let { errText ->
      Column(
        modifier =
          Modifier.fillMaxSize()
            .background(ObsidianBlack.copy(alpha = 0.92f))
            .padding(20.dp)
            .testTag("embed_error_overlay"),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
      ) {
        Icon(
          Icons.Rounded.ErrorOutline,
          contentDescription = null,
          tint = CrimsonError,
          modifier = Modifier.size(34.dp),
        )
        Spacer(modifier = Modifier.height(6.dp))
        Text(
          text = "تعذّر تحميل التضمين",
          style = MaterialTheme.typography.titleMedium,
          fontWeight = FontWeight.Bold,
          color = TextPrimary,
        )
        Spacer(modifier = Modifier.height(4.dp))
        Text(
          text = errText,
          style = MaterialTheme.typography.bodySmall,
          color = TextSecondary,
          textAlign = TextAlign.Center,
        )
        Spacer(modifier = Modifier.height(12.dp))
        FlowRow(
          horizontalArrangement = Arrangement.spacedBy(8.dp),
          verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          Button(
            onClick = {
              embedError = null
              isLoading = true
              reloadNonce++
            }
          ) {
            Text("إعادة المحاولة")
          }
          if (hasAlternativeSource) {
            OutlinedButton(onClick = onSwitchSource) { Text("تبديل المصدر") }
          }
          OutlinedButton(onClick = onReportIssue) { Text("الحلقة لا تعمل") }
        }
      }
    }
  }
}

private fun formatDuration(ms: Long): String {
  val totalSeconds = (ms / 1000L).coerceAtLeast(0L)
  val minutes = totalSeconds / 60L
  val seconds = totalSeconds % 60L
  return "%02d:%02d".format(minutes, seconds)
}
