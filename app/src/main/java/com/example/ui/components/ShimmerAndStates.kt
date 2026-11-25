package com.example.ui.components

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CloudOff
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.MovieFilter
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.core.i18n.LocalAnimoraStrings
import com.example.ui.theme.AmberGold
import com.example.ui.theme.CrimsonError
import com.example.ui.theme.ElectricBlue
import com.example.ui.theme.ElevatedNight
import com.example.ui.theme.SurfaceBorder
import com.example.ui.theme.SurfaceGlass
import com.example.ui.theme.TextSecondary

@Composable
fun ShimmerBox(modifier: Modifier = Modifier) {
  val transition = rememberInfiniteTransition(label = "shimmer")
  val shift by
    transition.animateFloat(
      initialValue = 0f,
      targetValue = 900f,
      animationSpec =
        infiniteRepeatable(
          animation = tween(durationMillis = 1200, easing = LinearEasing),
          repeatMode = RepeatMode.Restart,
        ),
      label = "shimmerShift",
    )
  val brush =
    Brush.linearGradient(
      colors = listOf(ElevatedNight, SurfaceGlass, ElevatedNight),
      start = Offset(shift - 300f, 0f),
      end = Offset(shift, 300f),
    )
  Box(modifier = modifier.clip(RoundedCornerShape(12.dp)).background(brush))
}

@Composable
fun HomeSkeleton(modifier: Modifier = Modifier) {
  Column(
    modifier = modifier.fillMaxWidth().padding(16.dp),
    verticalArrangement = Arrangement.spacedBy(20.dp),
  ) {
    ShimmerBox(modifier = Modifier.fillMaxWidth().height(340.dp))
    repeat(3) {
      Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        ShimmerBox(modifier = Modifier.width(160.dp).height(22.dp))
        LazyRow(
          contentPadding = PaddingValues(end = 8.dp),
          horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
          items(5) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
              ShimmerBox(modifier = Modifier.width(132.dp).height(188.dp))
              ShimmerBox(modifier = Modifier.width(110.dp).height(14.dp))
            }
          }
        }
      }
    }
  }
}

@Composable
fun DetailSkeleton(modifier: Modifier = Modifier) {
  Column(
    modifier = modifier.fillMaxWidth().padding(16.dp),
    verticalArrangement = Arrangement.spacedBy(16.dp),
  ) {
    ShimmerBox(modifier = Modifier.fillMaxWidth().height(230.dp))
    Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
      ShimmerBox(modifier = Modifier.width(110.dp).height(160.dp))
      Column(
        modifier = Modifier.weight(1f),
        verticalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        ShimmerBox(modifier = Modifier.fillMaxWidth().height(24.dp))
        ShimmerBox(modifier = Modifier.width(140.dp).height(16.dp))
        ShimmerBox(modifier = Modifier.fillMaxWidth().height(42.dp))
      }
    }
    ShimmerBox(modifier = Modifier.fillMaxWidth().height(90.dp))
    repeat(4) { ShimmerBox(modifier = Modifier.fillMaxWidth().height(72.dp)) }
  }
}

@Composable
fun OfflineBanner(modifier: Modifier = Modifier) {
  val strings = LocalAnimoraStrings.current
  Surface(
    modifier = modifier.fillMaxWidth(),
    color = AmberGold.copy(alpha = 0.16f),
    tonalElevation = 2.dp,
  ) {
    Row(
      modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
      Icon(
        imageVector = Icons.Rounded.CloudOff,
        contentDescription = strings.offlineTitle,
        tint = AmberGold,
        modifier = Modifier.size(18.dp),
      )
      Text(
        text = strings.offlineBanner,
        style = MaterialTheme.typography.bodyMedium,
        color = AmberGold,
      )
    }
  }
}

@Composable
fun OfflineScreen(onRetry: () -> Unit, modifier: Modifier = Modifier) {
  val strings = LocalAnimoraStrings.current
  Column(
    modifier = modifier.fillMaxSize().padding(32.dp),
    horizontalAlignment = Alignment.CenterHorizontally,
    verticalArrangement = Arrangement.Center,
  ) {
    Icon(
      imageVector = Icons.Rounded.CloudOff,
      contentDescription = strings.offlineTitle,
      tint = ElectricBlue,
      modifier = Modifier.size(64.dp),
    )
    Spacer(modifier = Modifier.height(16.dp))
    Text(
      text = strings.offlineTitle,
      style = MaterialTheme.typography.headlineMedium,
      textAlign = TextAlign.Center,
    )
    Spacer(modifier = Modifier.height(8.dp))
    Text(
      text = strings.offlineSubtitle,
      style = MaterialTheme.typography.bodyLarge,
      color = TextSecondary,
      textAlign = TextAlign.Center,
    )
    Spacer(modifier = Modifier.height(24.dp))
    Button(
      onClick = onRetry,
      colors = ButtonDefaults.buttonColors(containerColor = ElectricBlue),
    ) {
      Icon(Icons.Rounded.Refresh, contentDescription = null)
      Spacer(modifier = Modifier.width(8.dp))
      Text(strings.retryButton)
    }
  }
}

@Composable
fun ErrorRetryCard(message: String, onRetry: () -> Unit, modifier: Modifier = Modifier) {
  val strings = LocalAnimoraStrings.current
  Surface(
    modifier = modifier.fillMaxWidth(),
    shape = RoundedCornerShape(16.dp),
    color = CrimsonError.copy(alpha = 0.12f),
    border = androidx.compose.foundation.BorderStroke(1.dp, CrimsonError.copy(alpha = 0.35f)),
  ) {
    Column(
      modifier = Modifier.padding(20.dp),
      horizontalAlignment = Alignment.CenterHorizontally,
      verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
      Icon(
        imageVector = Icons.Rounded.ErrorOutline,
        contentDescription = null,
        tint = CrimsonError,
        modifier = Modifier.size(32.dp),
      )
      Text(
        text = message.ifBlank { strings.errorGeneric },
        style = MaterialTheme.typography.bodyLarge,
        textAlign = TextAlign.Center,
      )
      Button(onClick = onRetry) {
        Icon(Icons.Rounded.Refresh, contentDescription = null)
        Spacer(modifier = Modifier.width(8.dp))
        Text(strings.retryButton)
      }
    }
  }
}

@Composable
fun EmptyStateCard(
  message: String,
  modifier: Modifier = Modifier,
) {
  Surface(
    modifier = modifier.fillMaxWidth(),
    shape = RoundedCornerShape(16.dp),
    color = ElevatedNight,
    border = androidx.compose.foundation.BorderStroke(1.dp, SurfaceBorder),
  ) {
    Column(
      modifier = Modifier.padding(28.dp),
      horizontalAlignment = Alignment.CenterHorizontally,
      verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
      Icon(
        imageVector = Icons.Rounded.MovieFilter,
        contentDescription = null,
        tint = Color(0xFF64748B),
        modifier = Modifier.size(36.dp),
      )
      Text(
        text = message,
        style = MaterialTheme.typography.bodyLarge,
        color = TextSecondary,
        textAlign = TextAlign.Center,
      )
    }
  }
}
