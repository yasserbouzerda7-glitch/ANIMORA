package com.example.ui.screens.home

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.core.i18n.LocalAnimoraStrings
import com.example.data.model.AnimeSummary
import com.example.ui.components.AnimoraLogo
import com.example.ui.components.AnimePosterCard
import com.example.ui.components.ContinueWatchingCard
import com.example.ui.components.ErrorRetryCard
import com.example.ui.components.HeroBannerCard
import com.example.ui.components.HomeSkeleton
import com.example.ui.components.OfflineBanner
import com.example.ui.components.OfflineScreen
import com.example.ui.components.ShimmerBox
import com.example.ui.theme.AnimoraBrandViolet
import com.example.ui.theme.CrimsonError
import com.example.ui.theme.ElectricBlue
import com.example.ui.theme.ElevatedNight
import com.example.ui.theme.SurfaceBorder
import com.example.ui.theme.SurfaceGlass
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary

@Composable
fun HomeScreen(
  viewModel: HomeViewModel,
  currentUserId: String?,
  unreadNotificationsCount: Int,
  onOpenDrawer: () -> Unit,
  onOpenNotifications: () -> Unit,
  onOpenSearch: () -> Unit,
  onOpenAnimeDetail: (Long) -> Unit,
  onWatchAnime: (Long, Int, Int) -> Unit,
  onRequireAuth: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val strings = LocalAnimoraStrings.current
  val uiState by viewModel.uiState.collectAsStateWithLifecycle()
  val isOnline by viewModel.isOnline.collectAsStateWithLifecycle()
  val continueWatching by viewModel.continueWatching.collectAsStateWithLifecycle()
  val recommendations by viewModel.recommendations.collectAsStateWithLifecycle()
  val isHeroFavorite by viewModel.heroFavoriteState.collectAsStateWithLifecycle()

  Column(modifier = modifier.fillMaxSize().statusBarsPadding()) {
    // Physical LTR top bar so 3-dot drawer button always sits in the upper-left corner even in Arabic RTL
    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
      Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
      ) {
        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
          IconButton(
            onClick = onOpenDrawer,
            modifier = Modifier.size(48.dp).testTag("open_drawer_button"),
          ) {
            Icon(
              Icons.Rounded.MoreVert,
              contentDescription = "Menu",
              tint = TextPrimary,
            )
          }
          AnimoraLogo(iconSize = 26.dp, showWordmark = true)
        }

        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(2.dp),
        ) {
          Box {
            IconButton(
              onClick = onOpenNotifications,
              modifier = Modifier.size(48.dp).testTag("home_notifications_button"),
            ) {
              Icon(
                Icons.Rounded.Notifications,
                contentDescription = strings.notificationsTitle,
                tint = TextPrimary,
              )
            }
            if (unreadNotificationsCount > 0) {
              Box(
                modifier =
                  Modifier.align(Alignment.TopEnd)
                    .padding(top = 10.dp, end = 10.dp)
                    .size(9.dp)
                    .clip(CircleShape)
                    .background(CrimsonError)
              )
            }
          }
          IconButton(
            onClick = onOpenSearch,
            modifier = Modifier.size(48.dp).testTag("home_quick_search_icon"),
          ) {
            Icon(
              Icons.Rounded.Search,
              contentDescription = strings.navDiscover,
              tint = TextPrimary,
            )
          }
        }
      }
    }

    if (!isOnline) {
      OfflineBanner()
    }

    when {
      uiState.isLoading -> {
        HomeSkeleton()
      }
      !isOnline && uiState.featuredHero == null && continueWatching.isEmpty() -> {
        OfflineScreen(onRetry = { viewModel.loadHomeFeeds(forceRefresh = true) })
      }
      uiState.errorMessage != null && uiState.featuredHero == null -> {
        Column(modifier = Modifier.fillMaxSize().padding(16.dp)) {
          ErrorRetryCard(
            message = uiState.errorMessage ?: strings.errorGeneric,
            onRetry = { viewModel.loadHomeFeeds(forceRefresh = true) },
          )
        }
      }
      else -> {
        LazyColumn(
          modifier = Modifier.fillMaxSize(),
          contentPadding = PaddingValues(bottom = 104.dp),
          verticalArrangement = Arrangement.spacedBy(22.dp),
        ) {
          // Quick Search Bar Pill
          item {
            Surface(
              modifier =
                Modifier.fillMaxWidth()
                  .padding(horizontal = 16.dp)
                  .clickable(onClick = onOpenSearch)
                  .testTag("home_quick_search_bar"),
              shape = RoundedCornerShape(16.dp),
              color = ElevatedNight,
              border = BorderStroke(1.dp, SurfaceBorder),
            ) {
              Row(
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
              ) {
                Icon(
                  Icons.Rounded.Search,
                  contentDescription = null,
                  tint = ElectricBlue,
                  modifier = Modifier.size(20.dp),
                )
                Text(
                  text = strings.quickSearchHint,
                  style = MaterialTheme.typography.bodyMedium,
                  color = TextSecondary,
                )
              }
            }
          }

          // Hero Featured Banner
          uiState.featuredHero?.let { hero ->
            item {
              HeroBannerCard(
                anime = hero,
                isFavorite = isHeroFavorite,
                onWatchClick = { onWatchAnime(hero.id, 1, 1) },
                onFavoriteClick = {
                  if (currentUserId == null) onRequireAuth()
                  else viewModel.toggleHeroFavorite(currentUserId)
                },
                onDetailClick = { onOpenAnimeDetail(hero.id) },
                modifier = Modifier.padding(horizontal = 16.dp),
              )
            }
          }

          // Continue Watching
          if (continueWatching.isNotEmpty()) {
            item {
              SectionHeader(title = strings.sectionContinueWatching)
              Spacer(modifier = Modifier.height(10.dp))
              LazyRow(
                contentPadding = PaddingValues(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
              ) {
                items(continueWatching, key = { "${it.anime.id}_${it.episodeNumber}" }) { item ->
                  ContinueWatchingCard(
                    item = item,
                    onClick = { onWatchAnime(item.anime.id, item.seasonNumber, item.episodeNumber) },
                  )
                }
              }
            }
          }

          // Recommended For You
          if (recommendations.isNotEmpty()) {
            item {
              AnimeCarouselSection(
                title = strings.sectionForYou,
                items = recommendations,
                onAnimeClick = onOpenAnimeDetail,
              )
            }
          }

          // Latest Airing
          if (uiState.latestAnime.isNotEmpty()) {
            item {
              AnimeCarouselSection(
                title = strings.sectionLatestAnime,
                items = uiState.latestAnime,
                onAnimeClick = onOpenAnimeDetail,
              )
            }
          }

          // Most Watched
          if (uiState.mostWatched.isNotEmpty()) {
            item {
              AnimeCarouselSection(
                title = strings.sectionMostWatched,
                items = uiState.mostWatched,
                onAnimeClick = onOpenAnimeDetail,
              )
            }
          }

          // Top Rated
          if (uiState.topRated.isNotEmpty()) {
            item {
              AnimeCarouselSection(
                title = strings.sectionTopRated,
                items = uiState.topRated,
                onAnimeClick = onOpenAnimeDetail,
              )
            }
          }

          // Seasonal
          if (uiState.seasonal.isNotEmpty()) {
            item {
              AnimeCarouselSection(
                title = strings.sectionSeasonal,
                items = uiState.seasonal,
                onAnimeClick = onOpenAnimeDetail,
              )
            }
          }

          // Browse by Genre
          item {
            SectionHeader(title = strings.sectionByGenre)
            Spacer(modifier = Modifier.height(10.dp))
            LazyRow(
              contentPadding = PaddingValues(horizontal = 16.dp),
              horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
              items(viewModel.availableGenres) { genre ->
                val selected = uiState.selectedGenre == genre
                FilterChip(
                  selected = selected,
                  onClick = { viewModel.selectGenre(genre) },
                  label = { Text(genre) },
                  colors =
                    FilterChipDefaults.filterChipColors(
                      selectedContainerColor = AnimoraBrandViolet,
                      selectedLabelColor = TextPrimary,
                      containerColor = SurfaceGlass,
                      labelColor = TextSecondary,
                    ),
                )
              }
            }
            Spacer(modifier = Modifier.height(12.dp))
            if (uiState.isGenreLoading) {
              LazyRow(
                contentPadding = PaddingValues(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
              ) {
                items(5) { ShimmerBox(modifier = Modifier.width(138.dp).height(196.dp)) }
              }
            } else {
              LazyRow(
                contentPadding = PaddingValues(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
              ) {
                items(uiState.genreAnime, key = { "genre_${it.id}" }) { anime ->
                  AnimePosterCard(anime = anime, onClick = { onOpenAnimeDetail(anime.id) })
                }
              }
            }
          }

          // New Anime
          if (uiState.newReleases.isNotEmpty()) {
            item {
              AnimeCarouselSection(
                title = strings.sectionNewAnime,
                items = uiState.newReleases,
                onAnimeClick = onOpenAnimeDetail,
              )
            }
          }

          // Popular Classics
          if (uiState.popularClassics.isNotEmpty()) {
            item {
              AnimeCarouselSection(
                title = strings.sectionPopularAnime,
                items = uiState.popularClassics,
                onAnimeClick = onOpenAnimeDetail,
              )
            }
          }
        }
      }
    }
  }
}

@Composable
private fun SectionHeader(title: String, modifier: Modifier = Modifier) {
  Text(
    text = title,
    style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
    color = TextPrimary,
    modifier = modifier.padding(horizontal = 16.dp),
  )
}

@Composable
private fun AnimeCarouselSection(
  title: String,
  items: List<AnimeSummary>,
  onAnimeClick: (Long) -> Unit,
) {
  Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
    SectionHeader(title = title)
    LazyRow(
      contentPadding = PaddingValues(horizontal = 16.dp),
      horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      items(items, key = { "${title}_${it.id}" }) { anime ->
        AnimePosterCard(anime = anime, onClick = { onAnimeClick(anime.id) })
      }
    }
  }
}
