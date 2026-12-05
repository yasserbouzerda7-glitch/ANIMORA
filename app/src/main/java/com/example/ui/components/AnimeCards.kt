package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.BookmarkAdd
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.example.core.i18n.LocalAnimoraStrings
import com.example.data.model.AnimeSummary
import com.example.data.model.ContinueWatchingItem
import com.example.ui.theme.AmberGold
import com.example.ui.theme.CrimsonError
import com.example.ui.theme.SunsetAmberPlay
import com.example.ui.theme.SunsetCanvas
import com.example.ui.theme.SunsetCrimson
import com.example.ui.theme.SunsetCrimsonBright
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary

@Composable
fun HeroBannerCard(
  anime: AnimeSummary,
  isFavorite: Boolean,
  onWatchClick: () -> Unit,
  onFavoriteClick: () -> Unit,
  onDetailClick: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val strings = LocalAnimoraStrings.current
  val context = LocalContext.current
  val heroUrl = anime.bannerImageUrl ?: anime.coverImageUrl
  val heroRequest =
    remember(heroUrl) {
      ImageRequest.Builder(context)
        .data(heroUrl)
        .size(960, 760)
        .crossfade(140)
        .build()
    }
  Box(
    modifier =
      modifier
        .fillMaxWidth()
        .height(380.dp)
        .clip(RoundedCornerShape(24.dp))
        .background(MaterialTheme.colorScheme.surfaceVariant)
        .clickable(onClick = onDetailClick)
        .testTag("hero_banner_card")
  ) {
    AsyncImage(
      model = heroRequest,
      contentDescription = anime.title,
      contentScale = ContentScale.Crop,
      modifier = Modifier.fillMaxSize(),
    )
    Box(
      modifier =
        Modifier.fillMaxSize()
          .background(
            Brush.verticalGradient(
              colors =
                listOf(
                  SunsetCanvas.copy(alpha = 0.14f),
                  SunsetCanvas.copy(alpha = 0.56f),
                  SunsetCanvas.copy(alpha = 0.96f),
                )
            )
          )
    )
    Column(
      modifier = Modifier.align(Alignment.BottomStart).fillMaxWidth().padding(20.dp),
      verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
      Surface(
        color = SunsetCrimson.copy(alpha = 0.92f),
        shape = RoundedCornerShape(50),
      ) {
        Text(
          text = strings.featuredLabel,
          style = MaterialTheme.typography.labelSmall,
          color = Color.White,
          modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp),
        )
      }
      Text(
        text = anime.title,
        style = MaterialTheme.typography.headlineLarge,
        color = TextPrimary,
        maxLines = 2,
        overflow = TextOverflow.Ellipsis,
      )
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        if (anime.averageScore > 0) {
          Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
          ) {
            Icon(
              Icons.Rounded.Star,
              contentDescription = null,
              tint = AmberGold,
              modifier = Modifier.size(16.dp),
            )
            Text(
              text = String.format("%.1f", anime.averageScore / 10.0),
              style = MaterialTheme.typography.labelLarge,
              color = AmberGold,
            )
          }
        }
        Text(
          text = listOfNotNull(anime.format, anime.seasonYear?.toString()).joinToString(" • "),
          style = MaterialTheme.typography.bodyMedium,
          color = TextSecondary,
        )
        if (anime.genres.isNotEmpty()) {
          Text(
            text = anime.genres.take(2).joinToString(" / "),
            style = MaterialTheme.typography.bodyMedium,
            color = SunsetCrimsonBright,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
        }
      }
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Button(
          onClick = onWatchClick,
          modifier = Modifier.weight(1f).height(48.dp).testTag("hero_watch_button"),
          colors = ButtonDefaults.buttonColors(containerColor = SunsetAmberPlay, contentColor = Color(0xFF1A0A02)),
          shape = RoundedCornerShape(14.dp),
        ) {
          Icon(Icons.Rounded.PlayArrow, contentDescription = null)
          Spacer(modifier = Modifier.width(6.dp))
          Text(strings.watchNow, fontWeight = FontWeight.Bold)
        }
        FilledTonalIconButton(
          onClick = onFavoriteClick,
          modifier = Modifier.size(48.dp).testTag("hero_favorite_button"),
          colors =
            IconButtonDefaults.filledTonalIconButtonColors(
              containerColor = Color.Black.copy(alpha = 0.55f),
              contentColor = if (isFavorite) CrimsonError else TextPrimary,
            ),
        ) {
          Icon(
            imageVector = if (isFavorite) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
            contentDescription =
              if (isFavorite) strings.removeFromFavorites else strings.addToFavorites,
          )
        }
        FilledTonalIconButton(
          onClick = onDetailClick,
          modifier = Modifier.size(48.dp),
          colors =
            IconButtonDefaults.filledTonalIconButtonColors(
              containerColor = Color.Black.copy(alpha = 0.55f),
              contentColor = TextPrimary,
            ),
        ) {
          Icon(Icons.Rounded.BookmarkAdd, contentDescription = strings.addToWatchlist)
        }
      }
    }
  }
}

@Composable
fun AnimePosterCard(
  anime: AnimeSummary,
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
  widthDp: Int = 138,
) {
  Column(
    modifier =
      modifier
        .width(widthDp.dp)
        .clip(RoundedCornerShape(14.dp))
        .clickable(onClick = onClick)
        .testTag("anime_card_${anime.id}"),
    verticalArrangement = Arrangement.spacedBy(6.dp),
  ) {
    Box(
      modifier =
        Modifier.fillMaxWidth()
          .height((widthDp * 1.42f).dp)
          .clip(RoundedCornerShape(14.dp))
          .background(MaterialTheme.colorScheme.surfaceVariant)
    ) {
      val context = LocalContext.current
      val coverRequest =
        remember(anime.coverImageUrl, widthDp) {
          ImageRequest.Builder(context)
            .data(anime.coverImageUrl)
            .size((widthDp * 3).coerceAtLeast(320), (widthDp * 4.2f).toInt().coerceAtLeast(440))
            .crossfade(140)
            .build()
        }
      AsyncImage(
        model = coverRequest,
        contentDescription = anime.title,
        contentScale = ContentScale.Crop,
        modifier = Modifier.fillMaxSize(),
      )
      Box(
        modifier =
          Modifier.fillMaxSize()
            .background(
              Brush.verticalGradient(
                listOf(Color.Transparent, Color.Transparent, SunsetCanvas.copy(alpha = 0.78f))
              )
            )
      )
      if (anime.averageScore > 0) {
        Surface(
          modifier = Modifier.align(Alignment.TopEnd).padding(8.dp),
          color = SunsetCanvas.copy(alpha = 0.84f),
          shape = RoundedCornerShape(8.dp),
          border = BorderStroke(1.dp, Color.White.copy(alpha = 0.14f)),
        ) {
          Row(
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 3.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(3.dp),
          ) {
            Icon(
              Icons.Rounded.Star,
              contentDescription = null,
              tint = AmberGold,
              modifier = Modifier.size(12.dp),
            )
            Text(
              text = String.format("%.1f", anime.averageScore / 10.0),
              style = MaterialTheme.typography.labelSmall,
              color = TextPrimary,
            )
          }
        }
      }
      Surface(
        modifier = Modifier.align(Alignment.BottomStart).padding(8.dp),
        color = SunsetCrimson.copy(alpha = 0.90f),
        shape = RoundedCornerShape(6.dp),
      ) {
        Text(
          text = anime.format,
          style = MaterialTheme.typography.labelSmall,
          color = Color.White,
          modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
        )
      }
    }
    Text(
      text = anime.title,
      style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
      color = MaterialTheme.colorScheme.onBackground,
      maxLines = 2,
      overflow = TextOverflow.Ellipsis,
    )
    if (anime.genres.isNotEmpty()) {
      Text(
        text = anime.genres.take(2).joinToString(" • "),
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
      )
    }
  }
}

@Composable
fun ContinueWatchingCard(
  item: ContinueWatchingItem,
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val strings = LocalAnimoraStrings.current
  val remainingMin = (item.remainingMs / 60_000L).coerceAtLeast(0L)
  Surface(
    modifier =
      modifier
        .width(236.dp)
        .clip(RoundedCornerShape(16.dp))
        .clickable(onClick = onClick)
        .testTag("continue_watching_${item.anime.id}"),
    color = MaterialTheme.colorScheme.surfaceVariant,
    shape = RoundedCornerShape(16.dp),
    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
  ) {
    Column {
      Box(modifier = Modifier.fillMaxWidth().height(126.dp)) {
        val context = LocalContext.current
        val cwUrl = item.anime.bannerImageUrl ?: item.anime.coverImageUrl
        val cwRequest =
          remember(cwUrl) {
            ImageRequest.Builder(context)
              .data(cwUrl)
              .size(680, 380)
              .crossfade(120)
              .build()
          }
        AsyncImage(
          model = cwRequest,
          contentDescription = item.anime.title,
          contentScale = ContentScale.Crop,
          modifier = Modifier.fillMaxSize(),
        )
        Box(
          modifier =
            Modifier.fillMaxSize()
              .background(
                Brush.verticalGradient(listOf(Color.Transparent, SunsetCanvas.copy(alpha = 0.85f)))
              )
        )
        Surface(
          modifier = Modifier.align(Alignment.Center),
          color = SunsetAmberPlay.copy(alpha = 0.94f),
          shape = RoundedCornerShape(50),
        ) {
          Icon(
            Icons.Rounded.PlayArrow,
            contentDescription = strings.watchNow,
            tint = Color(0xFF1A0A02),
            modifier = Modifier.padding(8.dp).size(24.dp),
          )
        }
        Row(
          modifier = Modifier.align(Alignment.BottomStart).fillMaxWidth().padding(10.dp),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Text(
            text = "S${item.seasonNumber} • ${strings.episodeNumberLabel} ${item.episodeNumber}",
            style = MaterialTheme.typography.labelSmall,
            color = TextPrimary,
          )
          if (remainingMin > 0L) {
            Surface(
              color = SunsetCanvas.copy(alpha = 0.78f),
              shape = RoundedCornerShape(6.dp),
            ) {
              Text(
                text = "${remainingMin}m ${strings.remainingLabel}",
                style = MaterialTheme.typography.labelSmall,
                color = SunsetCrimsonBright,
                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
              )
            }
          }
        }
      }
      LinearProgressIndicator(
        progress = { item.progressFraction },
        modifier = Modifier.fillMaxWidth().height(3.dp),
        color = MaterialTheme.colorScheme.primary,
        trackColor = MaterialTheme.colorScheme.surfaceContainerHigh,
      )
      Text(
        text = item.anime.title,
        style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
        color = MaterialTheme.colorScheme.onSurface,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
      )
    }
  }
}
