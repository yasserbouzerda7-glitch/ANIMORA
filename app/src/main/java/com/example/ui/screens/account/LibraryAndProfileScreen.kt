package com.example.ui.screens.account

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.material.icons.automirrored.rounded.Sort
import androidx.compose.material.icons.rounded.AdminPanelSettings
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.PhotoCamera
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import com.example.core.i18n.AnimoraLocaleManager
import com.example.core.i18n.LocalAnimoraStrings
import com.example.core.i18n.LocalAppLanguage
import com.example.data.local.UserRole
import com.example.data.local.WatchlistStatus
import com.example.data.model.AnimeSummary
import com.example.ui.components.AnimePosterCard
import com.example.ui.components.EmptyStateCard
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.offset
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import com.example.data.local.FavoriteCharacterRecord
import com.example.ui.components.StatsDonutChart
import com.example.ui.components.StatsDonutSegment
import com.example.ui.theme.SunsetAmberPlay
import com.example.ui.theme.SunsetBorder
import com.example.ui.theme.SunsetCanvas
import com.example.ui.theme.SunsetCardElevated
import com.example.ui.theme.SunsetCardSurface
import com.example.ui.theme.SunsetCrimson
import com.example.ui.theme.SunsetCrimsonContainer
import com.example.ui.theme.SunsetRoseTextSecondary
import com.example.ui.theme.SunsetSkyAction
import com.example.ui.theme.SunsetTeal
import com.example.ui.theme.AmberGold
import com.example.ui.theme.CrimsonError
import com.example.ui.theme.EmeraldSuccess
import com.example.ui.theme.ObsidianBlack
import com.example.ui.theme.RoyalViolet
import com.example.ui.theme.TextPrimary
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private enum class LibrarySortMode(val label: String) {
  RECENT("Recent"),
  ALPHABETICAL("A–Z"),
  RATING("Score"),
  RELEASE_YEAR("Year"),
}

@Composable
fun LibraryScreen(
  viewModel: AccountViewModel,
  initialTab: Int = 0,
  onOpenAnimeDetail: (Long) -> Unit,
  onWatchEpisode: (Long, Int, Int) -> Unit,
  onOpenDownloads: () -> Unit = {},
  onRequireAuth: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val strings = LocalAnimoraStrings.current
  val profile by viewModel.currentProfile.collectAsStateWithLifecycle()
  val favorites by viewModel.favorites.collectAsStateWithLifecycle()
  val watchlist by viewModel.watchlist.collectAsStateWithLifecycle()
  val history by viewModel.watchHistory.collectAsStateWithLifecycle()
  val useThumbnailsInHistory by viewModel.useThumbnailsInHistory.collectAsStateWithLifecycle()

  // Preserve historic 0..4 indices (0=Favorites,1=Watching,2=PlanToWatch,3=Completed,4=History) + 5=All, 6=OnHold, 7=Dropped
  var selectedTab by remember { mutableIntStateOf(initialTab.coerceIn(0, 7)) }
  var sortMode by remember { mutableStateOf(LibrarySortMode.RECENT) }
  var showSortMenu by remember { mutableStateOf(false) }

  LaunchedEffect(initialTab) {
    selectedTab = initialTab.coerceIn(0, 7)
  }

  val tabEntries =
    listOf(
      5 to strings.allTab,
      0 to strings.favoritesTab,
      1 to strings.watchingTab,
      2 to strings.watchlistTab,
      3 to strings.completedTab,
      6 to strings.onHoldTab,
      7 to strings.droppedTab,
      4 to strings.historyTab,
    )

  if (profile == null) {
    Column(
      modifier = modifier.fillMaxSize().statusBarsPadding().padding(24.dp),
      horizontalAlignment = Alignment.CenterHorizontally,
      verticalArrangement = Arrangement.Center,
    ) {
      EmptyStateCard(message = strings.signInRequired)
      Spacer(modifier = Modifier.height(16.dp))
      Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Button(
          onClick = onRequireAuth,
          colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.secondary),
        ) {
          Text(strings.continueWithGoogle)
        }
        OutlinedButton(onClick = onOpenDownloads) {
          Icon(Icons.Rounded.Download, contentDescription = null)
          Spacer(modifier = Modifier.width(6.dp))
          Text(strings.downloadsTab)
        }
      }
    }
    return
  }

  fun sortSummaries(items: List<AnimeSummary>): List<AnimeSummary> =
    when (sortMode) {
      LibrarySortMode.RECENT -> items
      LibrarySortMode.ALPHABETICAL -> items.sortedBy { it.title.lowercase() }
      LibrarySortMode.RATING -> items.sortedByDescending { it.averageScore }
      LibrarySortMode.RELEASE_YEAR -> items.sortedByDescending { it.seasonYear ?: 0 }
    }

  Column(modifier = modifier.fillMaxSize().statusBarsPadding().padding(horizontal = 16.dp)) {
    Spacer(modifier = Modifier.height(12.dp))
    Row(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.SpaceBetween,
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Text(
        text = strings.navLibrary,
        style = MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight.Bold),
        color = MaterialTheme.colorScheme.onBackground,
      )
      Row(verticalAlignment = Alignment.CenterVertically) {
        IconButton(onClick = onOpenDownloads, modifier = Modifier.testTag("library_downloads_button")) {
          Icon(
            Icons.Rounded.Download,
            contentDescription = strings.downloadsTab,
            tint = MaterialTheme.colorScheme.primary,
          )
        }
        Box {
          IconButton(onClick = { showSortMenu = true }, modifier = Modifier.testTag("library_sort_button")) {
            Icon(
              Icons.AutoMirrored.Rounded.Sort,
              contentDescription = strings.sortByLabel,
              tint = MaterialTheme.colorScheme.onBackground,
            )
          }
          DropdownMenu(expanded = showSortMenu, onDismissRequest = { showSortMenu = false }) {
            LibrarySortMode.entries.forEach { mode ->
              DropdownMenuItem(
                text = { Text(mode.label) },
                onClick = {
                  sortMode = mode
                  showSortMenu = false
                },
              )
            }
          }
        }
      }
    }
    Spacer(modifier = Modifier.height(8.dp))
    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
      items(tabEntries, key = { it.first }) { (tabId, label) ->
        FilterChip(
          selected = selectedTab == tabId,
          onClick = { selectedTab = tabId },
          label = { Text(label) },
          colors =
            FilterChipDefaults.filterChipColors(
              selectedContainerColor = MaterialTheme.colorScheme.secondary,
              selectedLabelColor = MaterialTheme.colorScheme.onSecondary,
              containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
              labelColor = MaterialTheme.colorScheme.onSurfaceVariant,
            ),
          modifier = Modifier.testTag("library_tab_$tabId"),
        )
      }
      item {
        FilterChip(
          selected = false,
          onClick = onOpenDownloads,
          label = { Text(strings.downloadsTab) },
          leadingIcon = {
            Icon(Icons.Rounded.Download, contentDescription = null, modifier = Modifier.size(16.dp))
          },
          modifier = Modifier.testTag("library_tab_downloads"),
        )
      }
    }
    Spacer(modifier = Modifier.height(12.dp))

    when (selectedTab) {
      5 -> {
        val combined = sortSummaries((favorites + watchlist.map { it.anime }).distinctBy { it.id })
        if (combined.isEmpty()) EmptyStateCard(strings.emptyListMessage)
        else {
          LazyVerticalGrid(
            columns = GridCells.Adaptive(116.dp),
            contentPadding = PaddingValues(bottom = 104.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
          ) {
            items(combined, key = { "all_${it.id}" }) { anime ->
              AnimePosterCard(
                anime = anime,
                onClick = { onOpenAnimeDetail(anime.id) },
                widthDp = 120,
              )
            }
          }
        }
      }
      0 -> {
        val sortedFav = sortSummaries(favorites)
        if (sortedFav.isEmpty()) EmptyStateCard(strings.emptyListMessage)
        else {
          LazyVerticalGrid(
            columns = GridCells.Adaptive(116.dp),
            contentPadding = PaddingValues(bottom = 104.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
          ) {
            items(sortedFav, key = { it.id }) { anime ->
              Box {
                AnimePosterCard(
                  anime = anime,
                  onClick = { onOpenAnimeDetail(anime.id) },
                  widthDp = 120,
                )
                IconButton(
                  onClick = { viewModel.removeFavorite(anime.id) },
                  modifier =
                    Modifier.align(Alignment.TopStart)
                      .padding(4.dp)
                      .size(28.dp)
                      .clip(CircleShape)
                      .background(ObsidianBlack.copy(alpha = 0.72f)),
                ) {
                  Icon(
                    Icons.Rounded.Close,
                    contentDescription = strings.deleteComment,
                    tint = CrimsonError,
                    modifier = Modifier.size(16.dp),
                  )
                }
              }
            }
          }
        }
      }
      1,
      2,
      3,
      6,
      7 -> {
        val status =
          when (selectedTab) {
            1 -> WatchlistStatus.WATCHING
            2 -> WatchlistStatus.PLAN_TO_WATCH
            3 -> WatchlistStatus.COMPLETED
            6 -> WatchlistStatus.ON_HOLD
            else -> WatchlistStatus.DROPPED
          }
        val filteredRaw = watchlist.filter { it.status == status }
        val sortedFiltered =
          when (sortMode) {
            LibrarySortMode.RECENT -> filteredRaw
            LibrarySortMode.ALPHABETICAL -> filteredRaw.sortedBy { it.anime.title.lowercase() }
            LibrarySortMode.RATING -> filteredRaw.sortedByDescending { it.anime.averageScore }
            LibrarySortMode.RELEASE_YEAR -> filteredRaw.sortedByDescending { it.anime.seasonYear ?: 0 }
          }
        if (sortedFiltered.isEmpty()) EmptyStateCard(strings.emptyListMessage)
        else {
          LazyVerticalGrid(
            columns = GridCells.Adaptive(116.dp),
            contentPadding = PaddingValues(bottom = 104.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
          ) {
            items(sortedFiltered, key = { it.anime.id }) { item ->
              Box {
                AnimePosterCard(
                  anime = item.anime,
                  onClick = { onOpenAnimeDetail(item.anime.id) },
                  widthDp = 120,
                )
                IconButton(
                  onClick = { viewModel.removeWatchlist(item.anime.id) },
                  modifier =
                    Modifier.align(Alignment.TopStart)
                      .padding(4.dp)
                      .size(28.dp)
                      .clip(CircleShape)
                      .background(ObsidianBlack.copy(alpha = 0.72f)),
                ) {
                  Icon(
                    Icons.Rounded.Close,
                    contentDescription = strings.deleteComment,
                    tint = CrimsonError,
                    modifier = Modifier.size(16.dp),
                  )
                }
              }
            }
          }
        }
      }
      4 -> {
        if (history.isEmpty()) EmptyStateCard(strings.emptyListMessage)
        else {
          LazyColumn(
            contentPadding = PaddingValues(bottom = 104.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
          ) {
            items(history, key = { "${it.anime.id}_${it.seasonNumber}_${it.episodeNumber}" }) { item ->
              Surface(
                modifier =
                  Modifier.fillMaxWidth().clickable {
                    onWatchEpisode(item.anime.id, item.seasonNumber, item.episodeNumber)
                  },
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.surfaceVariant,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
              ) {
                Row(
                  modifier = Modifier.padding(12.dp),
                  horizontalArrangement = Arrangement.spacedBy(12.dp),
                  verticalAlignment = Alignment.CenterVertically,
                ) {
                  if (useThumbnailsInHistory) {
                    AsyncImage(
                      model = item.anime.coverImageUrl,
                      contentDescription = item.anime.title,
                      contentScale = ContentScale.Crop,
                      modifier = Modifier.width(54.dp).height(76.dp).clip(RoundedCornerShape(8.dp)),
                    )
                  }
                  Column(modifier = Modifier.weight(1f)) {
                    Text(
                      item.anime.title,
                      fontWeight = FontWeight.SemiBold,
                      color = MaterialTheme.colorScheme.onSurface,
                    )
                    Text(
                      "S${item.seasonNumber} • ${strings.episodeNumberLabel} ${item.episodeNumber}",
                      color = MaterialTheme.colorScheme.primary,
                      style = MaterialTheme.typography.bodyMedium,
                    )
                  }
                  IconButton(
                    onClick = {
                      viewModel.removeHistoryItem(
                        item.anime.id,
                        item.seasonNumber,
                        item.episodeNumber,
                      )
                    }
                  ) {
                    Icon(
                      Icons.Rounded.DeleteOutline,
                      contentDescription = strings.deleteComment,
                      tint = MaterialTheme.colorScheme.onSurfaceVariant,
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

@Composable
fun ProfileScreen(
  viewModel: AccountViewModel,
  onOpenAuth: () -> Unit,
  onOpenSettings: () -> Unit,
  onOpenLibraryTab: (Int) -> Unit,
  onOpenDownloads: () -> Unit = {},
  onOpenAdmin: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val strings = LocalAnimoraStrings.current
  val appLanguage = LocalAppLanguage.current
  val context = LocalContext.current
  val profile by viewModel.currentProfile.collectAsStateWithLifecycle()
  val hasAnyAdmin by viewModel.hasAnyAdmin.collectAsStateWithLifecycle()
  val favorites by viewModel.favorites.collectAsStateWithLifecycle()
  val watchlist by viewModel.watchlist.collectAsStateWithLifecycle()
  val history by viewModel.watchHistory.collectAsStateWithLifecycle()
  val totalWatchTimeMs by viewModel.totalWatchTimeMs.collectAsStateWithLifecycle()
  val coverBannerUrl by viewModel.coverBannerUrl.collectAsStateWithLifecycle()
  val favoriteCharacters by viewModel.favoriteCharacters.collectAsStateWithLifecycle()
  val publicProfileEnabled by viewModel.publicProfileEnabled.collectAsStateWithLifecycle()
  val adsEnabled by viewModel.adsEnabled.collectAsStateWithLifecycle()

  var showEditDialog by remember { mutableStateOf(false) }
  var showAvatarPicker by remember { mutableStateOf(false) }
  var showFavCharactersDialog by remember { mutableStateOf(false) }

  val coverPickerLauncher =
    rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
      if (uri != null && profile != null) {
        viewModel.saveGalleryCover(context, uri)
      }
    }

  val totalMin = (totalWatchTimeMs / 60_000L).coerceAtLeast(0L)
  val watchHours = totalMin / 60L
  val watchRemMin = totalMin % 60L
  val formattedWatchTime = if (watchHours > 0) "${watchHours}h ${watchRemMin}m" else "${watchRemMin}m"
  val watchingCount = watchlist.count { it.status == WatchlistStatus.WATCHING }
  val completedCount = watchlist.count { it.status == WatchlistStatus.COMPLETED }
  val droppedCount = watchlist.count { it.status == WatchlistStatus.DROPPED }
  val planCount = watchlist.count { it.status == WatchlistStatus.PLAN_TO_WATCH }
  val onHoldCount = watchlist.count { it.status == WatchlistStatus.ON_HOLD }

  val activitySegments =
    remember(favorites.size, watchingCount, completedCount, droppedCount, planCount, onHoldCount) {
      listOf(
        StatsDonutSegment("المفضلة", favorites.size, SunsetCrimson),
        StatsDonutSegment("المشاهدة", watchingCount, SunsetSkyAction),
        StatsDonutSegment("مكتمل", completedCount, EmeraldSuccess),
        StatsDonutSegment("متروك", droppedCount, Color(0xFF6B7280)),
        StatsDonutSegment("الخطة للمشاهدة", planCount, SunsetTeal),
        StatsDonutSegment("أكمل لاحقاً", onHoldCount, SunsetAmberPlay),
      )
    }

  LazyColumn(
    modifier = modifier.fillMaxSize().background(MaterialTheme.colorScheme.background),
    contentPadding = PaddingValues(bottom = 110.dp),
    verticalArrangement = Arrangement.spacedBy(16.dp),
  ) {
    if (profile == null) {
      item {
        Row(
          modifier = Modifier.fillMaxWidth().statusBarsPadding().padding(horizontal = 16.dp, vertical = 12.dp),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Text(
            text = strings.navAccount,
            style = MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight.Bold),
            color = MaterialTheme.colorScheme.onBackground,
          )
          IconButton(
            onClick = onOpenSettings,
            modifier = Modifier.size(48.dp).testTag("account_open_settings"),
          ) {
            Icon(
              Icons.Rounded.Settings,
              contentDescription = strings.settingsTitle,
              tint = MaterialTheme.colorScheme.onBackground,
            )
          }
        }
      }
      item {
        Surface(
          shape = RoundedCornerShape(20.dp),
          color = MaterialTheme.colorScheme.surfaceVariant,
          border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
          modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
        ) {
          Column(
            modifier = Modifier.padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
          ) {
            Text(strings.googleAuthTitle, style = MaterialTheme.typography.headlineSmall)
            Text(strings.signInRequired, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Button(
              onClick = onOpenAuth,
              modifier = Modifier.fillMaxWidth().height(50.dp).testTag("profile_login_button"),
              colors =
                ButtonDefaults.buttonColors(
                  containerColor = SunsetCrimson,
                  contentColor = Color.White,
                ),
              shape = RoundedCornerShape(14.dp),
            ) {
              Text(strings.continueWithGoogle, fontWeight = FontWeight.Bold)
            }
          }
        }
      }
    } else {
      val p = profile!!
      val memberSinceFormatted =
        SimpleDateFormat("MMM dd, yyyy", AnimoraLocaleManager.toLocale(appLanguage))
          .format(Date(p.createdAt))
      val handleText =
        "@" +
          p.username
            .lowercase(Locale.US)
            .replace(Regex("[^a-z0-9_\\u0600-\\u06FF]"), "_")
            .trim('_')
            .ifBlank { "animora_user" }

      // Cover Banner + Overlapping Avatar Header matching Screenshot_20261205-182209
      item {
        Column(modifier = Modifier.fillMaxWidth()) {
          Box(modifier = Modifier.fillMaxWidth().height(190.dp)) {
            if (!coverBannerUrl.isNullOrBlank()) {
              AsyncImage(
                model = coverBannerUrl,
                contentDescription = p.username,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
              )
            } else {
              Box(
                modifier =
                  Modifier.fillMaxSize()
                    .background(
                      Brush.linearGradient(
                        listOf(
                          SunsetCrimsonContainer,
                          Color(0xFF8C1432),
                          SunsetCrimson.copy(alpha = 0.75f),
                          SunsetCanvas,
                        )
                      )
                    )
              )
            }
            Box(
              modifier =
                Modifier.fillMaxSize()
                  .background(
                    Brush.verticalGradient(
                      listOf(
                        Color(0x55000000),
                        Color.Transparent,
                        SunsetCanvas.copy(alpha = 0.85f),
                      )
                    )
                  )
            )
            // Top bar: Settings / Close + Edit Cover pill
            Row(
              modifier =
                Modifier.fillMaxWidth()
                  .statusBarsPadding()
                  .padding(horizontal = 14.dp, vertical = 8.dp),
              horizontalArrangement = Arrangement.SpaceBetween,
              verticalAlignment = Alignment.CenterVertically,
            ) {
              IconButton(
                onClick = onOpenSettings,
                modifier =
                  Modifier.size(44.dp)
                    .clip(CircleShape)
                    .background(Color(0x99120509))
                    .testTag("account_open_settings"),
              ) {
                Icon(
                  Icons.Rounded.Settings,
                  contentDescription = strings.settingsTitle,
                  tint = TextPrimary,
                )
              }
              Surface(
                onClick = {
                  coverPickerLauncher.launch(
                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                  )
                },
                shape = RoundedCornerShape(50),
                color = Color(0xAA16070B),
                border = BorderStroke(1.dp, Color.White.copy(alpha = 0.2f)),
                modifier = Modifier.testTag("profile_edit_cover_button"),
              ) {
                Row(
                  modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                  verticalAlignment = Alignment.CenterVertically,
                  horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                  Icon(
                    Icons.Rounded.Image,
                    contentDescription = null,
                    tint = TextPrimary,
                    modifier = Modifier.size(16.dp),
                  )
                  Text(
                    text = "تعديل الغلاف",
                    style = MaterialTheme.typography.labelMedium,
                    color = TextPrimary,
                  )
                }
              }
            }
          }

          // Avatar + Name + Handle row overlapping banner bottom
          Column(
            modifier =
              Modifier.fillMaxWidth()
                .padding(horizontal = 16.dp)
                .offset(y = (-36).dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
          ) {
            Row(
              verticalAlignment = Alignment.Bottom,
              horizontalArrangement = Arrangement.spacedBy(14.dp),
            ) {
              Box(
                modifier =
                  Modifier.size(92.dp)
                    .clickable { showAvatarPicker = true }
                    .testTag("profile_avatar_box")
              ) {
                if (!p.avatarUrl.isNullOrBlank()) {
                  AsyncImage(
                    model = p.avatarUrl,
                    contentDescription = p.username,
                    contentScale = ContentScale.Crop,
                    modifier =
                      Modifier.fillMaxSize()
                        .clip(CircleShape)
                        .border(3.5.dp, SunsetCanvas, CircleShape),
                  )
                } else {
                  Surface(
                    modifier =
                      Modifier.fillMaxSize()
                        .border(3.5.dp, SunsetCanvas, CircleShape),
                    shape = CircleShape,
                    color = SunsetCrimsonContainer,
                  ) {
                    Icon(
                      Icons.Rounded.Person,
                      contentDescription = p.username,
                      tint = TextPrimary,
                      modifier = Modifier.padding(18.dp),
                    )
                  }
                }
                // Amber camera badge matching Screenshot_20261205-182209
                Surface(
                  onClick = { showAvatarPicker = true },
                  shape = CircleShape,
                  color = SunsetAmberPlay,
                  border = BorderStroke(2.dp, SunsetCanvas),
                  modifier =
                    Modifier.align(Alignment.BottomEnd)
                      .size(28.dp)
                      .testTag("profile_avatar_camera_badge"),
                ) {
                  Box(contentAlignment = Alignment.Center) {
                    Icon(
                      Icons.Rounded.PhotoCamera,
                      contentDescription = strings.changeAvatar,
                      tint = Color(0xFF16070B),
                      modifier = Modifier.size(15.dp),
                    )
                  }
                }
              }

              Column(
                modifier = Modifier.weight(1f).padding(bottom = 4.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp),
              ) {
                Row(
                  verticalAlignment = Alignment.CenterVertically,
                  horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                  Text(
                    text = p.username,
                    style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.onBackground,
                  )
                  Surface(
                    color =
                      if (p.role == UserRole.ADMIN.name) AmberGold.copy(alpha = 0.2f)
                      else SunsetCrimson.copy(alpha = 0.18f),
                    shape = RoundedCornerShape(50),
                  ) {
                    Text(
                      text = p.role,
                      color = if (p.role == UserRole.ADMIN.name) AmberGold else SunsetCrimson,
                      style = MaterialTheme.typography.labelSmall,
                      modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                    )
                  }
                }
                Text(
                  text = handleText,
                  style = MaterialTheme.typography.bodySmall,
                  color = SunsetRoseTextSecondary,
                )
              }
            }

            if (p.bio.isNotBlank()) {
              Text(
                text = p.bio,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
            }

            // Two-pill action row: [Public/Private] & [Edit Profile] matching Screenshot_20261205-182209
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
              Surface(
                onClick = { viewModel.setPublicProfileEnabled(!publicProfileEnabled) },
                shape = RoundedCornerShape(50),
                color = SunsetCardSurface,
                border = BorderStroke(1.dp, SunsetBorder),
                modifier = Modifier.weight(1f).height(44.dp),
              ) {
                Row(
                  modifier = Modifier.fillMaxSize(),
                  verticalAlignment = Alignment.CenterVertically,
                  horizontalArrangement = Arrangement.Center,
                ) {
                  Icon(
                    imageVector =
                      if (publicProfileEnabled) Icons.Rounded.Public else Icons.Rounded.Lock,
                    contentDescription = null,
                    tint = TextPrimary,
                    modifier = Modifier.size(16.dp),
                  )
                  Spacer(modifier = Modifier.width(6.dp))
                  Text(
                    text = if (publicProfileEnabled) "عام" else "خاص",
                    style = MaterialTheme.typography.labelLarge,
                    color = TextPrimary,
                  )
                }
              }

              Surface(
                onClick = { showEditDialog = true },
                shape = RoundedCornerShape(50),
                color = Color.White,
                modifier = Modifier.weight(1f).height(44.dp).testTag("profile_edit_button"),
              ) {
                Row(
                  modifier = Modifier.fillMaxSize(),
                  verticalAlignment = Alignment.CenterVertically,
                  horizontalArrangement = Arrangement.Center,
                ) {
                  Icon(
                    Icons.Rounded.Edit,
                    contentDescription = null,
                    tint = Color(0xFF16070B),
                    modifier = Modifier.size(16.dp),
                  )
                  Spacer(modifier = Modifier.width(6.dp))
                  Text(
                    text = "تعديل الملف الشخصي",
                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                    color = Color(0xFF16070B),
                    maxLines = 1,
                  )
                }
              }
            }

            Row(
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
              Icon(
                Icons.Rounded.CalendarMonth,
                contentDescription = null,
                tint = SunsetRoseTextSecondary,
                modifier = Modifier.size(15.dp),
              )
              Text(
                text = "انضم ($memberSinceFormatted) • $formattedWatchTime",
                style = MaterialTheme.typography.bodySmall,
                color = SunsetRoseTextSecondary,
              )
            }

            if (p.role == UserRole.ADMIN.name) {
              Button(
                onClick = onOpenAdmin,
                modifier = Modifier.fillMaxWidth().testTag("open_admin_dashboard_button"),
                colors =
                  ButtonDefaults.buttonColors(
                    containerColor = SunsetCrimson,
                    contentColor = Color.White,
                  ),
                shape = RoundedCornerShape(14.dp),
              ) {
                Icon(Icons.Rounded.AdminPanelSettings, contentDescription = null)
                Spacer(modifier = Modifier.width(8.dp))
                Text(strings.adminDashboardTitle, fontWeight = FontWeight.Bold)
              }
            } else if (!hasAnyAdmin) {
              Surface(
                color = AmberGold.copy(alpha = 0.12f),
                shape = RoundedCornerShape(14.dp),
                border = BorderStroke(1.dp, AmberGold.copy(alpha = 0.4f)),
              ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                  Text(strings.adminClaimTitle, fontWeight = FontWeight.Bold, color = AmberGold)
                  Text(
                    strings.adminClaimMessage,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                  )
                  Button(
                    onClick = { viewModel.claimFirstAdmin(p.id) },
                    colors = ButtonDefaults.buttonColors(containerColor = AmberGold, contentColor = ObsidianBlack),
                  ) {
                    Text(strings.adminClaimButton)
                  }
                }
              }
            }
          }
        }
      }
    }

    // Overview Card ("نظرة عامة": Episodes & Favorite Characters) matching Screenshot_20261205-182209
    item {
      Column(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        Text(
          text = "نظرة عامة",
          style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
          color = MaterialTheme.colorScheme.onBackground,
        )
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
          StatMiniBox(
            value = history.size.toString(),
            label = "Episodes",
            onClick = { onOpenLibraryTab(4) },
            modifier = Modifier.weight(1f),
          )
          StatMiniBox(
            value = favoriteCharacters.size.toString(),
            label = "Favorite Characters",
            onClick = { showFavCharactersDialog = true },
            modifier = Modifier.weight(1f),
          )
        }
      }
    }

    // Activity Card ("النشاط" + Donut Ring Chart) matching Screenshot_20261205-182209
    item {
      Column(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        Text(
          text = "النشاط",
          style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
          color = MaterialTheme.colorScheme.onBackground,
        )
        Surface(
          shape = RoundedCornerShape(18.dp),
          color = MaterialTheme.colorScheme.surfaceVariant,
          border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
          modifier = Modifier.fillMaxWidth(),
        ) {
          Row(
            modifier = Modifier.fillMaxWidth().padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp),
          ) {
            Column(
              modifier = Modifier.weight(1f),
              verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
              ActivityLegendRow(
                icon = Icons.Rounded.Favorite,
                tint = SunsetCrimson,
                label = "المفضلة",
                count = favorites.size,
                onClick = { onOpenLibraryTab(0) },
              )
              ActivityLegendRow(
                icon = Icons.Rounded.PlayArrow,
                tint = SunsetSkyAction,
                label = "المشاهدة",
                count = watchingCount,
                onClick = { onOpenLibraryTab(1) },
              )
              ActivityLegendRow(
                icon = Icons.Rounded.Check,
                tint = EmeraldSuccess,
                label = "مكتمل",
                count = completedCount,
                onClick = { onOpenLibraryTab(3) },
              )
              ActivityLegendRow(
                icon = Icons.Rounded.Pause,
                tint = Color(0xFF9CA3AF),
                label = "متروك",
                count = droppedCount,
                onClick = { onOpenLibraryTab(7) },
              )
              ActivityLegendRow(
                icon = Icons.Rounded.Bookmark,
                tint = SunsetTeal,
                label = "الخطة للمشاهدة",
                count = planCount,
                onClick = { onOpenLibraryTab(2) },
              )
              ActivityLegendRow(
                icon = Icons.Rounded.Schedule,
                tint = SunsetAmberPlay,
                label = "أكمل لاحقاً",
                count = onHoldCount,
                onClick = { onOpenLibraryTab(6) },
              )
            }
            StatsDonutChart(
              segments = activitySegments,
              chartSize = 124.dp,
              strokeWidth = 24.dp,
            )
          }
        }
      }
    }

    // Quick Shortcuts Card
    item {
      Surface(
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surfaceVariant,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
      ) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
          AccountActionRow(
            icon = Icons.Rounded.Favorite,
            label = strings.favoritesTab,
            onClick = { onOpenLibraryTab(0) },
          )
          AccountActionRow(
            icon = Icons.Rounded.History,
            label = strings.historyTab,
            onClick = { onOpenLibraryTab(4) },
          )
          AccountActionRow(
            icon = Icons.Rounded.Download,
            label = strings.downloadsTitle,
            onClick = onOpenDownloads,
          )
          AccountActionRow(
            icon = Icons.Rounded.Settings,
            label = strings.settingsTitle,
            onClick = onOpenSettings,
          )
        }
      }
    }

    if (profile != null) {
      item {
        OutlinedButton(
          onClick = { viewModel.logout(context) },
          modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp).testTag("logout_button"),
          border = BorderStroke(1.dp, CrimsonError),
          shape = RoundedCornerShape(14.dp),
        ) {
          Icon(Icons.AutoMirrored.Rounded.Logout, contentDescription = null, tint = CrimsonError)
          Spacer(modifier = Modifier.width(8.dp))
          Text(strings.logoutButton, color = CrimsonError)
        }
      }
    }
  }

  if (showAvatarPicker && profile != null) {
    AvatarPickerDialogOrScreen(
      currentAvatarUrl = profile!!.avatarUrl,
      adsEnabled = adsEnabled,
      onTryShowAdMob = viewModel::tryShowAdMobInterstitial,
      onPreloadAd = viewModel::preloadInterstitialAd,
      onGalleryImagePicked = { uri -> viewModel.saveGalleryAvatar(context, uri) },
      onSelectPresetAvatar = viewModel::selectPresetAvatar,
      onDismiss = { showAvatarPicker = false },
    )
  }

  if (showFavCharactersDialog) {
    AlertDialog(
      onDismissRequest = { showFavCharactersDialog = false },
      containerColor = SunsetCardSurface,
      titleContentColor = TextPrimary,
      textContentColor = TextPrimary,
      title = { Text("الشخصيات المفضلة (${favoriteCharacters.size})") },
      text = {
        if (favoriteCharacters.isEmpty()) {
          Text(
            text = "لم تضف أي شخصية إلى المفضلة بعد. اضغط على أيقونة القلب داخل صفحة أي أنمي لحفظ شخصياتك المفضلة.",
            color = SunsetRoseTextSecondary,
          )
        } else {
          Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            favoriteCharacters.take(12).forEach { fc ->
              Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
              ) {
                AsyncImage(
                  model = fc.imageUrl,
                  contentDescription = fc.name,
                  contentScale = ContentScale.Crop,
                  modifier = Modifier.size(44.dp).clip(CircleShape).background(SunsetCardElevated),
                )
                Column(modifier = Modifier.weight(1f)) {
                  Text(fc.name, fontWeight = FontWeight.Bold, color = TextPrimary)
                  if (!fc.animeTitle.isNullOrBlank()) {
                    Text(fc.animeTitle, style = MaterialTheme.typography.labelSmall, color = SunsetRoseTextSecondary)
                  }
                }
                IconButton(onClick = { viewModel.toggleFavoriteCharacter(fc) }) {
                  Icon(Icons.Rounded.Favorite, contentDescription = "إزالة", tint = SunsetCrimson)
                }
              }
            }
          }
        }
      },
      confirmButton = {
        TextButton(onClick = { showFavCharactersDialog = false }) { Text(strings.okButton) }
      },
    )
  }

  if (showEditDialog && profile != null) {
    var editedName by remember { mutableStateOf(profile!!.username) }
    var editedBio by remember { mutableStateOf(profile!!.bio) }
    AlertDialog(
      onDismissRequest = { showEditDialog = false },
      title = { Text(strings.editProfile) },
      text = {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
          OutlinedTextField(
            value = editedName,
            onValueChange = { editedName = it },
            label = { Text(strings.usernameLabel) },
          )
          OutlinedTextField(
            value = editedBio,
            onValueChange = { editedBio = it },
            label = { Text(strings.bioLabel) },
            maxLines = 3,
          )
        }
      },
      confirmButton = {
        Button(
          onClick = {
            viewModel.updateProfile(profile!!.id, editedName, editedBio, profile!!.avatarUrl)
            showEditDialog = false
          }
        ) {
          Text(strings.saveButton)
        }
      },
      dismissButton = {
        TextButton(onClick = { showEditDialog = false }) { Text(strings.cancelButton) }
      },
    )
  }
}

@Composable
private fun ActivityLegendRow(
  icon: androidx.compose.ui.graphics.vector.ImageVector,
  tint: Color,
  label: String,
  count: Int,
  onClick: () -> Unit,
) {
  Row(
    modifier = Modifier.fillMaxWidth().clickable(onClick = onClick),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(10.dp),
  ) {
    Surface(
      shape = RoundedCornerShape(6.dp),
      color = tint.copy(alpha = 0.18f),
      modifier = Modifier.size(24.dp),
    ) {
      Box(contentAlignment = Alignment.Center) {
        Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(14.dp))
      }
    }
    Text(
      text = label,
      style = MaterialTheme.typography.bodySmall,
      color = MaterialTheme.colorScheme.onSurfaceVariant,
      modifier = Modifier.weight(1f),
    )
    Text(
      text = count.toString(),
      style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
      color = MaterialTheme.colorScheme.onSurface,
    )
  }
}

@Composable
private fun StatMiniBox(
  value: String,
  label: String,
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
) {
  Surface(
    onClick = onClick,
    modifier = modifier,
    shape = RoundedCornerShape(16.dp),
    color = MaterialTheme.colorScheme.surfaceVariant,
    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
  ) {
    Column(
      modifier = Modifier.padding(vertical = 16.dp, horizontal = 14.dp),
      horizontalAlignment = Alignment.Start,
      verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
      Text(
        value,
        style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold),
        color = MaterialTheme.colorScheme.onSurface,
      )
      Text(
        label,
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        maxLines = 1,
      )
    }
  }
}

@Composable
private fun AccountActionRow(
  icon: androidx.compose.ui.graphics.vector.ImageVector,
  label: String,
  onClick: () -> Unit,
) {
  Surface(
    onClick = onClick,
    color = MaterialTheme.colorScheme.surfaceVariant,
    shape = RoundedCornerShape(12.dp),
    modifier = Modifier.fillMaxWidth(),
  ) {
    Row(
      modifier = Modifier.padding(horizontal = 12.dp, vertical = 12.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      Icon(icon, contentDescription = null, tint = SunsetCrimson)
      Text(label, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurface)
    }
  }
}

@Composable
fun PublicProfileScreen(
  userId: String,
  viewModel: AccountViewModel,
  onBack: () -> Unit,
) {
  val profile by
    remember(userId) { viewModel.observePublicProfile(userId) }
      .collectAsStateWithLifecycle(initialValue = null)

  Column(
    modifier =
      Modifier.fillMaxSize()
        .background(MaterialTheme.colorScheme.background)
        .statusBarsPadding()
        .padding(16.dp)
  ) {
    IconButton(onClick = onBack) {
      Icon(
        Icons.AutoMirrored.Rounded.ArrowBack,
        contentDescription = "Back",
        tint = MaterialTheme.colorScheme.onBackground,
      )
    }
    Spacer(modifier = Modifier.height(16.dp))
    if (profile != null) {
      val p = profile!!
      Surface(
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surfaceVariant,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
        modifier = Modifier.fillMaxWidth(),
      ) {
        Column(
          modifier = Modifier.padding(24.dp),
          horizontalAlignment = Alignment.CenterHorizontally,
          verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
          if (!p.avatarUrl.isNullOrBlank()) {
            AsyncImage(
              model = p.avatarUrl,
              contentDescription = p.username,
              contentScale = ContentScale.Crop,
              modifier = Modifier.size(88.dp).clip(CircleShape),
            )
          } else {
            Surface(modifier = Modifier.size(88.dp), shape = CircleShape, color = RoyalViolet) {
              Icon(
                Icons.Rounded.Person,
                contentDescription = null,
                tint = TextPrimary,
                modifier = Modifier.padding(20.dp),
              )
            }
          }
          Text(p.username, style = MaterialTheme.typography.headlineMedium)
          Text(
            p.role,
            color = MaterialTheme.colorScheme.primary,
            style = MaterialTheme.typography.labelLarge,
          )
          if (p.bio.isNotBlank()) {
            Text(
              p.bio,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
              style = MaterialTheme.typography.bodyLarge,
            )
          }
        }
      }
    }
  }
}
