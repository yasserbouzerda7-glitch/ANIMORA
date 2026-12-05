package com.example.ui.components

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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.ChatBubbleOutline
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.data.model.AnimeSummary
import com.example.data.model.CharacterInfo
import com.example.data.model.RelatedSeason
import com.example.ui.theme.AmberGold
import com.example.ui.theme.SunsetBorder
import com.example.ui.theme.SunsetCanvas
import com.example.ui.theme.SunsetCardElevated
import com.example.ui.theme.SunsetCardSurface
import com.example.ui.theme.SunsetCrimson
import com.example.ui.theme.SunsetRoseTextSecondary
import com.example.ui.theme.TextPrimary

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun CharacterDetailSheet(
  character: CharacterInfo,
  isFavorited: Boolean,
  commentsCount: Int,
  currentAnime: AnimeSummary,
  relatedSeasons: List<RelatedSeason>,
  onToggleFavorite: () -> Unit,
  onJumpToComments: () -> Unit,
  onOpenAnime: (Long) -> Unit,
  onDismiss: () -> Unit,
) {
  val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
  val baseHearts = deterministicCharacterBaseHearts(character.id)
  val displayHearts = baseHearts + if (isFavorited) 1 else 0

  ModalBottomSheet(
    onDismissRequest = onDismiss,
    sheetState = sheetState,
    containerColor = SunsetCanvas,
    contentColor = TextPrimary,
    dragHandle = null,
  ) {
    LazyColumn(
      modifier = Modifier.fillMaxWidth().padding(bottom = 24.dp),
      contentPadding = PaddingValues(16.dp),
      verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
      // Top navigation row matching Screenshot_20261205-182020
      item {
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          IconButton(
            onClick = onDismiss,
            modifier = Modifier.size(44.dp).clip(CircleShape).background(SunsetCardSurface),
          ) {
            Icon(
              Icons.AutoMirrored.Rounded.ArrowBack,
              contentDescription = "Back",
              tint = TextPrimary,
            )
          }
          Surface(
            shape = CircleShape,
            color = SunsetCardSurface,
            border = BorderStroke(1.dp, SunsetBorder),
          ) {
            Icon(
              Icons.Rounded.Info,
              contentDescription = character.role,
              tint = TextPrimary,
              modifier = Modifier.padding(10.dp).size(20.dp),
            )
          }
        }
      }

      // Character Portrait & Name + Heart Count
      item {
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(14.dp),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          AsyncImage(
            model = character.imageUrl,
            contentDescription = character.name,
            contentScale = ContentScale.Crop,
            modifier =
              Modifier.width(102.dp)
                .height(138.dp)
                .clip(RoundedCornerShape(14.dp))
                .background(SunsetCardSurface),
          )
          Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(
              text = character.name,
              style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold),
              color = TextPrimary,
            )
            if (!character.nativeName.isNullOrBlank()) {
              Text(
                text = character.nativeName,
                style = MaterialTheme.typography.bodyMedium,
                color = SunsetRoseTextSecondary,
              )
            }
            Row(
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(6.dp),
              modifier = Modifier.clickable(onClick = onToggleFavorite),
            ) {
              Icon(
                imageVector = if (isFavorited) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                contentDescription = null,
                tint = SunsetCrimson,
                modifier = Modifier.size(18.dp),
              )
              Text(
                text = formatCompactStatCount(displayHearts),
                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                color = SunsetRoseTextSecondary,
              )
            }
            Surface(
              shape = RoundedCornerShape(8.dp),
              color = SunsetCardElevated,
              border = BorderStroke(1.dp, SunsetBorder),
            ) {
              Text(
                text = character.role.replace("_", " "),
                style = MaterialTheme.typography.labelSmall,
                color = SunsetRoseTextSecondary,
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
              )
            }
          }
        }
      }

      // Comments + Heart Action Row matching Screenshot_20261205-182020
      item {
        Surface(
          shape = RoundedCornerShape(14.dp),
          color = SunsetCardSurface,
          border = BorderStroke(1.dp, SunsetBorder),
          modifier = Modifier.fillMaxWidth(),
        ) {
          Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Row(
              modifier =
                Modifier.weight(1f)
                  .clickable {
                    onDismiss()
                    onJumpToComments()
                  }
                  .padding(vertical = 4.dp),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
              Icon(
                Icons.Rounded.ChatBubbleOutline,
                contentDescription = null,
                tint = SunsetRoseTextSecondary,
                modifier = Modifier.size(18.dp),
              )
              Text(
                text = "التعليقات ($commentsCount)",
                style = MaterialTheme.typography.titleSmall,
                color = TextPrimary,
                modifier = Modifier.weight(1f),
              )
              Icon(
                Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                contentDescription = null,
                tint = SunsetRoseTextSecondary,
              )
            }
            Box(
              modifier =
                Modifier.padding(horizontal = 10.dp)
                  .width(1.dp)
                  .height(24.dp)
                  .background(SunsetBorder)
            )
            IconButton(
              onClick = onToggleFavorite,
              modifier = Modifier.size(44.dp).testTag("character_sheet_heart_${character.id}"),
            ) {
              Icon(
                imageVector = if (isFavorited) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                contentDescription = "إعجاب بالشخصية",
                tint = if (isFavorited) SunsetCrimson else TextPrimary,
                modifier = Modifier.size(24.dp),
              )
            }
          }
        }
      }

      // Related Anime Section
      item {
        Text(
          text = "أنميات ذات صلة",
          style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
          color = TextPrimary,
        )
      }

      // Current Anime Card
      item {
        CharacterRelatedAnimeRowCard(
          title = currentAnime.title,
          coverUrl = currentAnime.coverImageUrl,
          genres = currentAnime.genres,
          score = currentAnime.averageScore,
          hearts = (currentAnime.popularity.coerceAtLeast(1000) / 10).coerceAtLeast(1000),
          badgeLabel = currentAnime.status.replace("_", " "),
          footerLabel = "${currentAnime.format} - ${currentAnime.seasonYear ?: ""}",
          onClick = {
            onDismiss()
            onOpenAnime(currentAnime.id)
          },
        )
      }

      items(relatedSeasons.take(6), key = { it.relatedAnimeId }) { rel ->
        CharacterRelatedAnimeRowCard(
          title = rel.title,
          coverUrl = rel.coverImageUrl,
          genres = listOf(rel.relationType.replace("_", " ")),
          score = rel.averageScore ?: 0,
          hearts = ((rel.averageScore ?: 75) * 140),
          badgeLabel = rel.relationType.replace("_", " "),
          footerLabel = listOfNotNull(rel.format, rel.year?.toString()).joinToString(" - "),
          onClick = {
            onDismiss()
            onOpenAnime(rel.relatedAnimeId)
          },
        )
      }
    }
  }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CharacterRelatedAnimeRowCard(
  title: String,
  coverUrl: String?,
  genres: List<String>,
  score: Int,
  hearts: Int,
  badgeLabel: String,
  footerLabel: String,
  onClick: () -> Unit,
) {
  Surface(
    onClick = onClick,
    shape = RoundedCornerShape(16.dp),
    color = SunsetCardSurface,
    border = BorderStroke(1.dp, SunsetBorder),
    modifier = Modifier.fillMaxWidth(),
  ) {
    Row(
      modifier = Modifier.padding(10.dp),
      horizontalArrangement = Arrangement.spacedBy(12.dp),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Box(
        modifier =
          Modifier.width(96.dp)
            .height(136.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(SunsetCardElevated)
      ) {
        AsyncImage(
          model = coverUrl,
          contentDescription = title,
          contentScale = ContentScale.Crop,
          modifier = Modifier.fillMaxSize(),
        )
        Surface(
          color = SunsetCrimson,
          shape = RoundedCornerShape(6.dp),
          modifier = Modifier.align(Alignment.TopEnd).padding(6.dp),
        ) {
          Text(
            text = badgeLabel,
            style = MaterialTheme.typography.labelSmall,
            color = Color.White,
            maxLines = 1,
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
          )
        }
        if (footerLabel.isNotBlank()) {
          Surface(
            color = Color(0xCC0D0508),
            shape = RoundedCornerShape(6.dp),
            modifier = Modifier.align(Alignment.BottomStart).padding(6.dp),
          ) {
            Text(
              text = footerLabel,
              style = MaterialTheme.typography.labelSmall,
              color = TextPrimary,
              maxLines = 1,
              modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
            )
          }
        }
      }
      Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(
          text = title,
          style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
          color = TextPrimary,
          maxLines = 2,
          overflow = TextOverflow.Ellipsis,
        )
        FlowRow(
          horizontalArrangement = Arrangement.spacedBy(6.dp),
          verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
          genres.take(3).forEach { g ->
            Surface(
              shape = RoundedCornerShape(6.dp),
              color = SunsetCardElevated,
            ) {
              Text(
                text = g,
                style = MaterialTheme.typography.labelSmall,
                color = SunsetRoseTextSecondary,
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
              )
            }
          }
        }
        if (score > 0) {
          Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
          ) {
            Icon(Icons.Rounded.Star, contentDescription = null, tint = AmberGold, modifier = Modifier.size(15.dp))
            Text(
              text = String.format("%.2f", score / 10.0),
              style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
              color = TextPrimary,
            )
          }
        }
        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
          Icon(Icons.Rounded.Favorite, contentDescription = null, tint = SunsetCrimson, modifier = Modifier.size(14.dp))
          Text(
            text = formatCompactStatCount(hearts),
            style = MaterialTheme.typography.labelMedium,
            color = TextPrimary,
          )
        }
      }
    }
  }
}
