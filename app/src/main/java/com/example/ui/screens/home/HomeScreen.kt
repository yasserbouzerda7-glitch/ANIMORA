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
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.PlayArrow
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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.example.core.i18n.AnimoraLocaleManager
import com.example.core.i18n.LocalAnimoraStrings
import com.example.core.i18n.LocalAppLanguage
import com.example.data.model.AnimeSummary
import com.example.data.repository.AnimeCatalogRepository
import com.example.ui.components.AnimoraLogo
import com.example.ui.components.AnimePosterCard
import com.example.ui.components.ContinueWatchingCard
import com.example.ui.components.ErrorRetryCard
import com.example.ui.components.HeroBannerCard
import com.example.ui.components.HomeSkeleton
import com.example.ui.components.OfflineBanner
import com.example.ui.components.OfflineScreen
import com.example.ui.components.ShimmerBox
import com.example.ui.theme.CrimsonError
import com.example.ui.theme.SunsetAmberPlay
import com.example.ui.theme.SunsetCanvas
import com.example.ui.theme.SunsetCrimson
import com.example.ui.theme.TextPrimary
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlinx.coroutines.delay

@Composable
fun HomeScreen(
  viewModel: HomeViewModel,
  currentUserId: String?,
  currentUserAvatarUrl: String? = null,
  unreadNotificationsCount: Int,
  onOpenDrawer: () -> Unit,
  onOpenNotifications: () -> Unit,
  onOpenSearch: () -> Unit,
  onOpenProfile: () -> Unit = {},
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
  val heroFavoriteIds by viewModel.heroFavoriteIds.collectAsStateWithLifecycle()
  val showContinueWatchingHome by viewModel.showContinueWatchingHome.collectAsStateWithLifecycle()
  val hiddenGenres by viewModel.hiddenGenres.collectAsStateWithLifecycle()
  val hiddenTitles by viewModel.hiddenTitles.collectAsStateWithLifecycle()

  fun filterVisible(list: List<AnimeSummary>): List<AnimeSummary> {
    if (hiddenGenres.isEmpty() && hiddenTitles.isEmpty()) return list
    val lowerTitles = hiddenTitles.map { it.trim().lowercase() }.toSet()
    val lowerGenres = hiddenGenres.map { it.trim().lowercase() }.toSet()
    return list.filter { anime ->
      val titleMatch = anime.title.trim().lowercase() in lowerTitles
      val genreMatch = anime.genres.any { it.trim().lowercase() in lowerGenres }
      !titleMatch && !genreMatch
    }
  }

  Column(modifier = modifier.fillMaxSize().statusBarsPadding()) {
    // Physical LTR top bar so drawer trigger stays pinned to the upper-left corner in RTL too
    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
      Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 6.dp),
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
              contentDescription = strings.menuAction,
              tint = MaterialTheme.colorScheme.onBackground,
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
                tint = MaterialTheme.colorScheme.onBackground,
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
              tint = MaterialTheme.colorScheme.onBackground,
            )
          }
          IconButton(
            onClick = onOpenProfile,
            modifier = Modifier.size(48.dp).testTag("home_profile_button"),
          ) {
            if (!currentUserAvatarUrl.isNullOrBlank()) {
              val ctx = LocalContext.current
              val avatarReq =
                remember(currentUserAvatarUrl) {
                  ImageRequest.Builder(ctx)
                    .data(currentUserAvatarUrl)
                    .size(96, 96)
                    .crossfade(120)
                    .build()
                }
              AsyncImage(
                model = avatarReq,
                contentDescription = strings.navAccount,
                contentScale = ContentScale.Crop,
                modifier = Modifier.size(28.dp).clip(CircleShape),
              )
            } else {
              Icon(
                Icons.Rounded.Person,
                contentDescription = strings.navAccount,
                tint = MaterialTheme.colorScheme.onBackground,
              )
            }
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
        val heroList =
          uiState.heroCarousel.ifEmpty { listOfNotNull(uiState.featuredHero) }
        val visibleRecommendations =
          remember(recommendations, hiddenGenres, hiddenTitles) { filterVisible(recommendations) }
        val visibleLatest =
          remember(uiState.latestAnime, hiddenGenres, hiddenTitles) { filterVisible(uiState.latestAnime) }
        val visibleMostWatched =
          remember(uiState.mostWatched, hiddenGenres, hiddenTitles) { filterVisible(uiState.mostWatched) }
        val visibleSeasonal =
          remember(uiState.seasonal, hiddenGenres, hiddenTitles) { filterVisible(uiState.seasonal) }
        val visibleUpcoming =
          remember(uiState.upcomingAnime, hiddenGenres, hiddenTitles) { filterVisible(uiState.upcomingAnime) }
        val visibleMovies =
          remember(uiState.latestMovies, hiddenGenres, hiddenTitles) { filterVisible(uiState.latestMovies) }
        val visibleTopRated =
          remember(uiState.topRated, hiddenGenres, hiddenTitles) { filterVisible(uiState.topRated) }
        val visibleNewReleases =
          remember(uiState.newReleases, hiddenGenres, hiddenTitles) { filterVisible(uiState.newReleases) }
        val visibleClassics =
          remember(uiState.popularClassics, hiddenGenres, hiddenTitles) { filterVisible(uiState.popularClassics) }

        LazyColumn(
          modifier = Modifier.fillMaxSize(),
          contentPadding = PaddingValues(bottom = 104.dp),
          verticalArrangement = Arrangement.spacedBy(22.dp),
        ) {
          // Quick Search Bar Pill
          item(key = "home_quick_search", contentType = "search_pill") {
            Surface(
              modifier =
                Modifier.fillMaxWidth()
                  .padding(horizontal = 16.dp)
                  .clickable(onClick = onOpenSearch)
                  .testTag("home_quick_search_bar"),
              shape = RoundedCornerShape(16.dp),
              color = MaterialTheme.colorScheme.surfaceVariant,
              border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
            ) {
              Row(
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
              ) {
                Icon(
                  Icons.Rounded.Search,
                  contentDescription = null,
                  tint = MaterialTheme.colorScheme.primary,
                  modifier = Modifier.size(20.dp),
                )
                Text(
                  text = strings.quickSearchHint,
                  style = MaterialTheme.typography.bodyMedium,
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
              }
            }
          }

          // Hero Featured Carousel (swipeable + subtle auto-advance)
          if (heroList.isNotEmpty()) {
            item(key = "home_hero_carousel", contentType = "hero_carousel") {
              val pagerState = rememberPagerState(pageCount = { heroList.size })
              LaunchedEffect(heroList.size, pagerState.isScrollInProgress) {
                if (heroList.size > 1 && !pagerState.isScrollInProgress) {
                  delay(6000L)
                  val nextPage = (pagerState.currentPage + 1) % heroList.size
                  pagerState.animateScrollToPage(nextPage)
                }
              }
              Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                HorizontalPager(
                  state = pagerState,
                  contentPadding = PaddingValues(horizontal = 16.dp),
                  pageSpacing = 12.dp,
                ) { pageIdx ->
                  val hero = heroList[pageIdx]
                  HeroBannerCard(
                    anime = hero,
                    isFavorite = hero.id in heroFavoriteIds,
                    onWatchClick = { onWatchAnime(hero.id, 1, 1) },
                    onFavoriteClick = {
                      if (currentUserId == null) onRequireAuth()
                      else viewModel.toggleHeroFavorite(currentUserId, hero.id)
                    },
                    onDetailClick = { onOpenAnimeDetail(hero.id) },
                  )
                }
                if (heroList.size > 1) {
                  Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically,
                  ) {
                    repeat(heroList.size) { idx ->
                      val selected = idx == pagerState.currentPage
                      Box(
                        modifier =
                          Modifier.padding(horizontal = 3.dp)
                            .height(6.dp)
                            .width(if (selected) 18.dp else 6.dp)
                            .clip(CircleShape)
                            .background(
                              if (selected) MaterialTheme.colorScheme.primary
                              else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.35f)
                            )
                      )
                    }
                  }
                }
              }
            }
          }

          // Continue Watching
          if (showContinueWatchingHome && continueWatching.isNotEmpty()) {
            item(key = "home_continue_watching", contentType = "carousel_section") {
              SectionHeader(title = strings.sectionContinueWatching)
              Spacer(modifier = Modifier.height(10.dp))
              LazyRow(
                contentPadding = PaddingValues(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
              ) {
                items(
                  continueWatching,
                  key = { "${it.anime.id}_${it.seasonNumber}_${it.episodeNumber}" },
                  contentType = { "continue_card" },
                ) { item ->
                  ContinueWatchingCard(
                    item = item,
                    onClick = { onWatchAnime(item.anime.id, item.seasonNumber, item.episodeNumber) },
                  )
                }
              }
            }
          }

          // Recently Released Episodes
          if (uiState.recentReleases.isNotEmpty()) {
            item(key = "home_recent_releases", contentType = "carousel_section") {
              SectionHeader(title = strings.sectionRecentReleases)
              Spacer(modifier = Modifier.height(10.dp))
              LazyRow(
                contentPadding = PaddingValues(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
              ) {
                items(
                  uiState.recentReleases,
                  key = { "recent_${it.id}" },
                  contentType = { "recent_card" },
                ) { release ->
                  RecentEpisodeReleaseCard(
                    item = release,
                    onWatchClick = { onWatchAnime(release.anime.id, 1, release.episodeNumber) },
                    onDetailClick = { onOpenAnimeDetail(release.anime.id) },
                  )
                }
              }
            }
          }

          // Recommended For You
          if (visibleRecommendations.isNotEmpty()) {
            item(key = "home_recommended", contentType = "carousel_section") {
              AnimeCarouselSection(
                title = strings.sectionForYou,
                items = visibleRecommendations,
                onAnimeClick = onOpenAnimeDetail,
              )
            }
          }

          // Trending / Latest Airing
          if (visibleLatest.isNotEmpty()) {
            item(key = "home_latest", contentType = "carousel_section") {
              AnimeCarouselSection(
                title = strings.sectionLatestAnime,
                items = visibleLatest,
                onAnimeClick = onOpenAnimeDetail,
              )
            }
          }

          // Most Watched / Popular
          if (visibleMostWatched.isNotEmpty()) {
            item(key = "home_most_watched", contentType = "carousel_section") {
              AnimeCarouselSection(
                title = strings.sectionMostWatched,
                items = visibleMostWatched,
                onAnimeClick = onOpenAnimeDetail,
              )
            }
          }

          // Seasonal
          if (visibleSeasonal.isNotEmpty()) {
            item(key = "home_seasonal", contentType = "carousel_section") {
              AnimeCarouselSection(
                title = strings.sectionSeasonal,
                items = visibleSeasonal,
                onAnimeClick = onOpenAnimeDetail,
              )
            }
          }

          // Upcoming Anime
          if (visibleUpcoming.isNotEmpty()) {
            item(key = "home_upcoming", contentType = "carousel_section") {
              AnimeCarouselSection(
                title = strings.sectionUpcoming,
                items = visibleUpcoming,
                onAnimeClick = onOpenAnimeDetail,
              )
            }
          }

          // Latest Anime Movies
          if (visibleMovies.isNotEmpty()) {
            item(key = "home_movies", contentType = "carousel_section") {
              AnimeCarouselSection(
                title = strings.sectionLatestMovies,
                items = visibleMovies,
                onAnimeClick = onOpenAnimeDetail,
              )
            }
          }

          // Browse by Genre
          item(key = "home_genre_browser", contentType = "genre_browser") {
            SectionHeader(title = strings.sectionByGenre)
            Spacer(modifier = Modifier.height(10.dp))
            LazyRow(
              contentPadding = PaddingValues(horizontal = 16.dp),
              horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
              items(viewModel.availableGenres, key = { "genre_chip_$it" }, contentType = { "genre_chip" }) { genre ->
                val selected = uiState.selectedGenre == genre
                FilterChip(
                  selected = selected,
                  onClick = { viewModel.selectGenre(genre) },
                  label = { Text(genre) },
                  colors =
                    FilterChipDefaults.filterChipColors(
                      selectedContainerColor = MaterialTheme.colorScheme.secondary,
                      selectedLabelColor = MaterialTheme.colorScheme.onSecondary,
                      containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                      labelColor = MaterialTheme.colorScheme.onSurfaceVariant,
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
                items(5, key = { "shimmer_genre_$it" }) { ShimmerBox(modifier = Modifier.width(138.dp).height(196.dp)) }
              }
            } else {
              val visibleGenre = remember(uiState.genreAnime, hiddenGenres, hiddenTitles) { filterVisible(uiState.genreAnime) }
              LazyRow(
                contentPadding = PaddingValues(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
              ) {
                items(
                  visibleGenre,
                  key = { "genre_${it.id}" },
                  contentType = { "poster_card" },
                ) { anime ->
                  AnimePosterCard(anime = anime, onClick = { onOpenAnimeDetail(anime.id) })
                }
              }
            }
          }

          // Top Rated
          if (visibleTopRated.isNotEmpty()) {
            item(key = "home_top_rated", contentType = "carousel_section") {
              AnimeCarouselSection(
                title = strings.sectionTopRated,
                items = visibleTopRated,
                onAnimeClick = onOpenAnimeDetail,
              )
            }
          }

          // New Releases
          if (visibleNewReleases.isNotEmpty()) {
            item(key = "home_new_releases", contentType = "carousel_section") {
              AnimeCarouselSection(
                title = strings.sectionNewAnime,
                items = visibleNewReleases,
                onAnimeClick = onOpenAnimeDetail,
              )
            }
          }

          // Popular Classics
          if (visibleClassics.isNotEmpty()) {
            item(key = "home_classics", contentType = "carousel_section") {
              AnimeCarouselSection(
                title = strings.sectionPopularAnime,
                items = visibleClassics,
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
private fun RecentEpisodeReleaseCard(
  item: AnimeCatalogRepository.AiringScheduleItem,
  onWatchClick: () -> Unit,
  onDetailClick: () -> Unit,
) {
  val strings = LocalAnimoraStrings.current
  val appLanguage = LocalAppLanguage.current
  val context = LocalContext.current
  val formatter =
    remember(appLanguage) {
      SimpleDateFormat("MMM d • HH:mm", AnimoraLocaleManager.toLocale(appLanguage))
    }
  val imageUrl = item.anime.bannerImageUrl ?: item.anime.coverImageUrl
  val cardImageRequest =
    remember(imageUrl) {
      ImageRequest.Builder(context)
        .data(imageUrl)
        .size(630, 354)
        .crossfade(120)
        .build()
    }
  Surface(
    modifier =
      Modifier.width(210.dp)
        .clip(RoundedCornerShape(16.dp))
        .clickable(onClick = onDetailClick),
    color = MaterialTheme.colorScheme.surfaceVariant,
    shape = RoundedCornerShape(16.dp),
    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
  ) {
    Column {
      Box(modifier = Modifier.fillMaxWidth().height(118.dp)) {
        AsyncImage(
          model = cardImageRequest,
          contentDescription = item.anime.title,
          contentScale = ContentScale.Crop,
          modifier = Modifier.fillMaxSize(),
        )
        Box(
          modifier =
            Modifier.fillMaxSize()
              .background(
                Brush.verticalGradient(listOf(Color.Transparent, SunsetCanvas.copy(alpha = 0.88f)))
              )
        )
        Surface(
          color = SunsetCrimson.copy(alpha = 0.92f),
          shape = RoundedCornerShape(8.dp),
          modifier = Modifier.align(Alignment.TopStart).padding(8.dp),
        ) {
          Text(
            text = "${strings.episodeNumberLabel} ${item.episodeNumber}",
            style = MaterialTheme.typography.labelSmall,
            color = Color.White,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
          )
        }
        Surface(
          onClick = onWatchClick,
          color = SunsetAmberPlay.copy(alpha = 0.94f),
          shape = CircleShape,
          modifier = Modifier.align(Alignment.BottomEnd).padding(8.dp),
        ) {
          Icon(
            Icons.Rounded.PlayArrow,
            contentDescription = strings.watchNow,
            tint = Color(0xFF1A0A02),
            modifier = Modifier.padding(6.dp).size(20.dp),
          )
        }
      }
      Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(
          text = item.anime.title,
          style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
          color = MaterialTheme.colorScheme.onSurface,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
        Text(
          text = formatter.format(Date(item.airingAtSeconds * 1000L)),
          style = MaterialTheme.typography.labelSmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      }
    }
  }
}

@Composable
private fun SectionHeader(title: String, modifier: Modifier = Modifier) {
  Text(
    text = title,
    style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
    color = MaterialTheme.colorScheme.onBackground,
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
      items(
        items,
        key = { "${title}_${it.id}" },
        contentType = { "poster_card" },
      ) { anime ->
        AnimePosterCard(anime = anime, onClick = { onAnimeClick(anime.id) })
      }
    }
  }
}
