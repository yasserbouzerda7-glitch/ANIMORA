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
import androidx.compose.material.icons.rounded.AdminPanelSettings
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.PhotoCamera
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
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
import com.example.core.i18n.LocalAnimoraStrings
import com.example.data.local.UserRole
import com.example.data.local.WatchlistStatus
import com.example.ui.components.AnimePosterCard
import com.example.ui.components.EmptyStateCard
import com.example.ui.theme.AmberGold
import com.example.ui.theme.AnimoraBrandViolet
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
fun LibraryScreen(
  viewModel: AccountViewModel,
  initialTab: Int = 0,
  onOpenAnimeDetail: (Long) -> Unit,
  onWatchEpisode: (Long, Int, Int) -> Unit,
  onRequireAuth: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val strings = LocalAnimoraStrings.current
  val profile by viewModel.currentProfile.collectAsStateWithLifecycle()
  val favorites by viewModel.favorites.collectAsStateWithLifecycle()
  val watchlist by viewModel.watchlist.collectAsStateWithLifecycle()
  val history by viewModel.watchHistory.collectAsStateWithLifecycle()

  var selectedTab by remember { mutableIntStateOf(initialTab.coerceIn(0, 4)) }
  LaunchedEffect(initialTab) {
    selectedTab = initialTab.coerceIn(0, 4)
  }

  val tabs =
    listOf(
      strings.favoritesTab,
      strings.watchingTab,
      strings.watchlistTab,
      strings.completedTab,
      strings.historyTab,
    )

  if (profile == null) {
    Column(
      modifier = modifier.fillMaxSize().statusBarsPadding().padding(24.dp),
      horizontalAlignment = Alignment.CenterHorizontally,
      verticalArrangement = Arrangement.Center,
    ) {
      EmptyStateCard(message = strings.signInRequired)
      Spacer(modifier = Modifier.height(16.dp))
      Button(
        onClick = onRequireAuth,
        colors = ButtonDefaults.buttonColors(containerColor = AnimoraBrandViolet),
      ) {
        Text(strings.continueWithGoogle)
      }
    }
    return
  }

  Column(modifier = modifier.fillMaxSize().statusBarsPadding().padding(horizontal = 16.dp)) {
    Spacer(modifier = Modifier.height(12.dp))
    Text(
      text = strings.navLibrary,
      style = MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight.Bold),
      color = TextPrimary,
    )
    Spacer(modifier = Modifier.height(10.dp))
    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
      items(tabs.indices.toList()) { idx ->
        FilterChip(
          selected = selectedTab == idx,
          onClick = { selectedTab = idx },
          label = { Text(tabs[idx]) },
          colors =
            FilterChipDefaults.filterChipColors(
              selectedContainerColor = AnimoraBrandViolet,
              selectedLabelColor = TextPrimary,
              containerColor = SurfaceGlass,
              labelColor = TextSecondary,
            ),
          modifier = Modifier.testTag("library_tab_$idx"),
        )
      }
    }
    Spacer(modifier = Modifier.height(12.dp))

    when (selectedTab) {
      0 -> {
        if (favorites.isEmpty()) EmptyStateCard(strings.emptyListMessage)
        else {
          LazyVerticalGrid(
            columns = GridCells.Adaptive(116.dp),
            contentPadding = PaddingValues(bottom = 104.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
          ) {
            items(favorites, key = { it.id }) { anime ->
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
      3 -> {
        val status =
          when (selectedTab) {
            1 -> WatchlistStatus.WATCHING
            2 -> WatchlistStatus.PLAN_TO_WATCH
            else -> WatchlistStatus.COMPLETED
          }
        val filtered = watchlist.filter { it.status == status }
        if (filtered.isEmpty()) EmptyStateCard(strings.emptyListMessage)
        else {
          LazyVerticalGrid(
            columns = GridCells.Adaptive(116.dp),
            contentPadding = PaddingValues(bottom = 104.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
          ) {
            items(filtered, key = { it.anime.id }) { item ->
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
                color = ElevatedNight,
                border = BorderStroke(1.dp, SurfaceBorder),
              ) {
                Row(
                  modifier = Modifier.padding(12.dp),
                  horizontalArrangement = Arrangement.spacedBy(12.dp),
                  verticalAlignment = Alignment.CenterVertically,
                ) {
                  AsyncImage(
                    model = item.anime.coverImageUrl,
                    contentDescription = item.anime.title,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.width(54.dp).height(76.dp).clip(RoundedCornerShape(8.dp)),
                  )
                  Column(modifier = Modifier.weight(1f)) {
                    Text(item.anime.title, fontWeight = FontWeight.SemiBold, color = TextPrimary)
                    Text(
                      "S${item.seasonNumber} • ${strings.episodeNumberLabel} ${item.episodeNumber}",
                      color = ElectricBlue,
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
                      tint = TextSecondary,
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
  onOpenAdmin: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val strings = LocalAnimoraStrings.current
  val context = LocalContext.current
  val profile by viewModel.currentProfile.collectAsStateWithLifecycle()
  val hasAnyAdmin by viewModel.hasAnyAdmin.collectAsStateWithLifecycle()
  val favorites by viewModel.favorites.collectAsStateWithLifecycle()
  val watchlist by viewModel.watchlist.collectAsStateWithLifecycle()
  val history by viewModel.watchHistory.collectAsStateWithLifecycle()

  var showEditDialog by remember { mutableStateOf(false) }

  val photoPickerLauncher =
    rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
      if (uri != null && profile != null) {
        viewModel.updateProfile(
          userId = profile!!.id,
          username = profile!!.username,
          bio = profile!!.bio,
          avatarUrl = uri.toString(),
        )
      }
    }

  LazyColumn(
    modifier = modifier.fillMaxSize().statusBarsPadding(),
    contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 104.dp),
    verticalArrangement = Arrangement.spacedBy(16.dp),
  ) {
    item {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Text(
          text = strings.navAccount,
          style = MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight.Bold),
          color = TextPrimary,
        )
        IconButton(
          onClick = onOpenSettings,
          modifier = Modifier.size(48.dp).testTag("account_open_settings"),
        ) {
          Icon(Icons.Rounded.Settings, contentDescription = strings.settingsTitle, tint = TextPrimary)
        }
      }
    }

    item {
      if (profile == null) {
        Surface(
          shape = RoundedCornerShape(20.dp),
          color = ElevatedNight,
          border = BorderStroke(1.dp, SurfaceBorder),
          modifier = Modifier.fillMaxWidth(),
        ) {
          Column(
            modifier = Modifier.padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
          ) {
            Text(strings.googleAuthTitle, style = MaterialTheme.typography.headlineSmall)
            Text(strings.signInRequired, color = TextSecondary)
            Button(
              onClick = onOpenAuth,
              modifier = Modifier.fillMaxWidth().height(50.dp).testTag("profile_login_button"),
              colors =
                ButtonDefaults.buttonColors(
                  containerColor = AnimoraBrandViolet,
                  contentColor = TextPrimary,
                ),
              shape = RoundedCornerShape(14.dp),
            ) {
              Text(strings.continueWithGoogle, fontWeight = FontWeight.Bold)
            }
          }
        }
      } else {
        val p = profile!!
        Surface(
          shape = RoundedCornerShape(20.dp),
          color = ElevatedNight,
          border = BorderStroke(1.dp, SurfaceBorder),
          modifier = Modifier.fillMaxWidth(),
        ) {
          Column(
            modifier = Modifier.padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
          ) {
            Row(
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(14.dp),
            ) {
              if (!p.avatarUrl.isNullOrBlank()) {
                AsyncImage(
                  model = p.avatarUrl,
                  contentDescription = p.username,
                  contentScale = ContentScale.Crop,
                  modifier = Modifier.size(68.dp).clip(CircleShape),
                )
              } else {
                Surface(modifier = Modifier.size(68.dp), shape = CircleShape, color = RoyalViolet) {
                  Icon(Icons.Rounded.Person, contentDescription = null, modifier = Modifier.padding(14.dp))
                }
              }
              Column(modifier = Modifier.weight(1f)) {
                Text(p.username, style = MaterialTheme.typography.titleLarge, color = TextPrimary)
                Text(p.email, style = MaterialTheme.typography.bodyMedium, color = TextSecondary)
                Surface(
                  color =
                    if (p.role == UserRole.ADMIN.name) AmberGold.copy(alpha = 0.2f)
                    else ElectricBlue.copy(alpha = 0.16f),
                  shape = RoundedCornerShape(50),
                ) {
                  Text(
                    text = p.role,
                    color = if (p.role == UserRole.ADMIN.name) AmberGold else ElectricBlue,
                    style = MaterialTheme.typography.labelSmall,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 3.dp),
                  )
                }
              }
            }
            if (p.bio.isNotBlank()) {
              Text(p.bio, style = MaterialTheme.typography.bodyMedium, color = TextSecondary)
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
              OutlinedButton(
                onClick = {
                  photoPickerLauncher.launch(
                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                  )
                },
                modifier = Modifier.weight(1f),
              ) {
                Icon(Icons.Rounded.PhotoCamera, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text(strings.changeAvatar, maxLines = 1)
              }
              OutlinedButton(
                onClick = { showEditDialog = true },
                modifier = Modifier.weight(1f),
              ) {
                Icon(Icons.Rounded.Edit, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text(strings.editProfile, maxLines = 1)
              }
            }
            if (p.role == UserRole.ADMIN.name) {
              Button(
                onClick = onOpenAdmin,
                modifier = Modifier.fillMaxWidth().testTag("open_admin_dashboard_button"),
                colors = ButtonDefaults.buttonColors(containerColor = RoyalViolet),
              ) {
                Icon(Icons.Rounded.AdminPanelSettings, contentDescription = null)
                Spacer(modifier = Modifier.width(8.dp))
                Text(strings.adminDashboardTitle)
              }
            } else if (!hasAnyAdmin) {
              Surface(
                color = AmberGold.copy(alpha = 0.12f),
                shape = RoundedCornerShape(14.dp),
                border = BorderStroke(1.dp, AmberGold.copy(alpha = 0.4f)),
              ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                  Text(strings.adminClaimTitle, fontWeight = FontWeight.Bold, color = AmberGold)
                  Text(strings.adminClaimMessage, style = MaterialTheme.typography.bodyMedium, color = TextSecondary)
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

    // Watch Statistics Row
    item {
      Surface(
        shape = RoundedCornerShape(20.dp),
        color = ElevatedNight,
        border = BorderStroke(1.dp, SurfaceBorder),
        modifier = Modifier.fillMaxWidth(),
      ) {
        Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
          Text(strings.watchStatsTitle, style = MaterialTheme.typography.titleMedium, color = TextPrimary)
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
          ) {
            StatMiniBox(
              value = history.size.toString(),
              label = strings.watchedEpisodesStat,
              onClick = { onOpenLibraryTab(4) },
              modifier = Modifier.weight(1f),
            )
            StatMiniBox(
              value = favorites.size.toString(),
              label = strings.favoritesStat,
              onClick = { onOpenLibraryTab(0) },
              modifier = Modifier.weight(1f),
            )
            StatMiniBox(
              value = watchlist.size.toString(),
              label = strings.watchlistStat,
              onClick = { onOpenLibraryTab(2) },
              modifier = Modifier.weight(1f),
            )
          }
        }
      }
    }

    // Quick Shortcuts Card
    item {
      Surface(
        shape = RoundedCornerShape(20.dp),
        color = ElevatedNight,
        border = BorderStroke(1.dp, SurfaceBorder),
        modifier = Modifier.fillMaxWidth(),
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
          modifier = Modifier.fillMaxWidth().testTag("logout_button"),
          border = BorderStroke(1.dp, CrimsonError),
        ) {
          Icon(Icons.AutoMirrored.Rounded.Logout, contentDescription = null, tint = CrimsonError)
          Spacer(modifier = Modifier.width(8.dp))
          Text(strings.logoutButton, color = CrimsonError)
        }
      }
    }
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
private fun StatMiniBox(
  value: String,
  label: String,
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
) {
  Surface(
    onClick = onClick,
    modifier = modifier,
    shape = RoundedCornerShape(14.dp),
    color = SurfaceGlass,
  ) {
    Column(
      modifier = Modifier.padding(vertical = 12.dp, horizontal = 8.dp),
      horizontalAlignment = Alignment.CenterHorizontally,
      verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
      Text(value, style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold), color = ElectricBlue)
      Text(label, style = MaterialTheme.typography.labelSmall, color = TextSecondary, maxLines = 1)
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
    color = ElevatedNight,
    shape = RoundedCornerShape(12.dp),
    modifier = Modifier.fillMaxWidth(),
  ) {
    Row(
      modifier = Modifier.padding(horizontal = 12.dp, vertical = 12.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      Icon(icon, contentDescription = null, tint = AnimoraBrandViolet)
      Text(label, style = MaterialTheme.typography.bodyLarge, color = TextPrimary)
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

  Column(modifier = Modifier.fillMaxSize().background(ObsidianBlack).statusBarsPadding().padding(16.dp)) {
    IconButton(onClick = onBack) {
      Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back", tint = TextPrimary)
    }
    Spacer(modifier = Modifier.height(16.dp))
    if (profile != null) {
      val p = profile!!
      Surface(
        shape = RoundedCornerShape(20.dp),
        color = ElevatedNight,
        border = BorderStroke(1.dp, SurfaceBorder),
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
              Icon(Icons.Rounded.Person, contentDescription = null, modifier = Modifier.padding(20.dp))
            }
          }
          Text(p.username, style = MaterialTheme.typography.headlineMedium)
          Text(p.role, color = ElectricBlue, style = MaterialTheme.typography.labelLarge)
          if (p.bio.isNotBlank()) {
            Text(p.bio, color = TextSecondary, style = MaterialTheme.typography.bodyLarge)
          }
        }
      }
    }
  }
}
