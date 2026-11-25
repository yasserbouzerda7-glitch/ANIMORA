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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.core.i18n.LocalAnimoraStrings
import com.example.data.model.AnimeSummary
import com.example.data.model.ContinueWatchingItem
import com.example.ui.theme.AmberGold
import com.example.ui.theme.CrimsonError
import com.example.ui.theme.ElectricBlue
import com.example.ui.theme.ElevatedNight
import com.example.ui.theme.ObsidianBlack
import com.example.ui.theme.RoyalViolet
import com.example.ui.theme.SurfaceBorder
import com.example.ui.theme.SurfaceGlass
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
  Box(
    modifier =
      modifier
        .fillMaxWidth()
        .height(380.dp)
        .clip(RoundedCornerShape(24.dp))
        .background(ElevatedNight)
        .clickable(onClick = onDetailClick)
        .testTag("hero_banner_card")
  ) {
    AsyncImage(
      model = anime.bannerImageUrl ?: anime.coverImageUrl,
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
                  ObsidianBlack.copy(alpha = 0.15f),
                  ObsidianBlack.copy(alpha = 0.55f),
                  ObsidianBlack.copy(alpha = 0.96f),
                )
            )
          )
    )
    Column(
      modifier = Modifier.align(Alignment.BottomStart).fillMaxWidth().padding(20.dp),
      verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
      Surface(
        color = RoyalViolet.copy(alpha = 0.85f),
        shape = RoundedCornerShape(50),
      ) {
        Text(
          text = strings.featuredLabel,
          style = MaterialTheme.typography.labelSmall,
          color = TextPrimary,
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
            color = ElectricBlue,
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
          colors = ButtonDefaults.buttonColors(containerColor = ElectricBlue, contentColor = ObsidianBlack),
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
              containerColor = SurfaceGlass.copy(alpha = 0.9f),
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
              containerColor = SurfaceGlass.copy(alpha = 0.9f),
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
          .background(ElevatedNight)
    ) {
      AsyncImage(
        model = anime.coverImageUrl,
        contentDescription = anime.title,
        contentScale = ContentScale.Crop,
        modifier = Modifier.fillMaxSize(),
      )
      Box(
        modifier =
          Modifier.fillMaxSize()
            .background(
              Brush.verticalGradient(
                listOf(Color.Transparent, Color.Transparent, ObsidianBlack.copy(alpha = 0.72f))
              )
            )
      )
      if (anime.averageScore > 0) {
        Surface(
          modifier = Modifier.align(Alignment.TopEnd).padding(8.dp),
          color = ObsidianBlack.copy(alpha = 0.82f),
          shape = RoundedCornerShape(8.dp),
          border = BorderStroke(1.dp, SurfaceBorder),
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
        color = RoyalViolet.copy(alpha = 0.85f),
        shape = RoundedCornerShape(6.dp),
      ) {
        Text(
          text = anime.format,
          style = MaterialTheme.typography.labelSmall,
          color = TextPrimary,
          modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
        )
      }
    }
    Text(
      text = anime.title,
      style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
      color = TextPrimary,
      maxLines = 2,
      overflow = TextOverflow.Ellipsis,
    )
    if (anime.genres.isNotEmpty()) {
      Text(
        text = anime.genres.take(2).joinToString(" • "),
        style = MaterialTheme.typography.labelSmall,
        color = TextSecondary,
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
  Surface(
    modifier =
      modifier
        .width(230.dp)
        .clip(RoundedCornerShape(16.dp))
        .clickable(onClick = onClick)
        .testTag("continue_watching_${item.anime.id}"),
    color = ElevatedNight,
    shape = RoundedCornerShape(16.dp),
    border = BorderStroke(1.dp, SurfaceBorder),
  ) {
    Column {
      Box(modifier = Modifier.fillMaxWidth().height(124.dp)) {
        AsyncImage(
          model = item.anime.bannerImageUrl ?: item.anime.coverImageUrl,
          contentDescription = item.anime.title,
          contentScale = ContentScale.Crop,
          modifier = Modifier.fillMaxSize(),
        )
        Box(
          modifier =
            Modifier.fillMaxSize()
              .background(
                Brush.verticalGradient(listOf(Color.Transparent, ObsidianBlack.copy(alpha = 0.8f)))
              )
        )
        Surface(
          modifier = Modifier.align(Alignment.Center),
          color = ElectricBlue.copy(alpha = 0.9f),
          shape = RoundedCornerShape(50),
        ) {
          Icon(
            Icons.Rounded.PlayArrow,
            contentDescription = strings.watchNow,
            tint = ObsidianBlack,
            modifier = Modifier.padding(8.dp).size(24.dp),
          )
        }
        Text(
          text = "S${item.seasonNumber} • ${strings.episodeNumberLabel} ${item.episodeNumber}",
          style = MaterialTheme.typography.labelSmall,
          color = TextPrimary,
          modifier = Modifier.align(Alignment.BottomStart).padding(10.dp),
        )
      }
      LinearProgressIndicator(
        progress = { item.progressFraction },
        modifier = Modifier.fillMaxWidth().height(3.dp),
        color = ElectricBlue,
        trackColor = SurfaceGlass,
      )
      Text(
        text = item.anime.title,
        style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
      )
    }
  }
}
