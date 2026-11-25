package com.example.ui.screens.admin

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.StarOutline
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.core.i18n.LocalAnimoraStrings
import com.example.data.local.ProfileEntity
import com.example.data.local.ReportStatus
import com.example.data.local.SourceStatus
import com.example.data.local.SourceType
import com.example.data.local.UserRole
import com.example.data.local.VideoSourceEntity
import com.example.ui.components.EmptyStateCard
import com.example.ui.theme.AmberGold
import com.example.ui.theme.CrimsonError
import com.example.ui.theme.ElectricBlue
import com.example.ui.theme.ElevatedNight
import com.example.ui.theme.EmeraldSuccess
import com.example.ui.theme.ObsidianBlack
import com.example.ui.theme.RoyalViolet
import com.example.ui.theme.SurfaceBorder
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AdminScreen(
  viewModel: AdminViewModel,
  currentProfile: ProfileEntity?,
  onBack: () -> Unit,
) {
  val strings = LocalAnimoraStrings.current
  val stats by viewModel.stats.collectAsStateWithLifecycle()
  val allSources by viewModel.allSources.collectAsStateWithLifecycle()
  val cachedAnime by viewModel.cachedAnime.collectAsStateWithLifecycle()
  val users by viewModel.users.collectAsStateWithLifecycle()
  val reports by viewModel.reports.collectAsStateWithLifecycle()
  val recentComments by viewModel.recentComments.collectAsStateWithLifecycle()
  val settings by viewModel.appSettings.collectAsStateWithLifecycle()
  val feedback by viewModel.feedback.collectAsStateWithLifecycle()

  val snackbarHostState = remember { SnackbarHostState() }
  var selectedTab by remember { mutableIntStateOf(0) }
  var editingSource by remember { mutableStateOf<VideoSourceEntity?>(null) }
  var showAddSourceDialog by remember { mutableStateOf(false) }
  var showAddAnimeDialog by remember { mutableStateOf(false) }
  var showAddEpisodeDialog by remember { mutableStateOf(false) }

  // Strict DB-role verification in UI + Repository
  if (currentProfile == null || currentProfile.role != UserRole.ADMIN.name) {
    Scaffold(containerColor = ObsidianBlack) { pad ->
      Column(
        modifier = Modifier.fillMaxSize().padding(pad).padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
      ) {
        Icon(Icons.Rounded.Security, contentDescription = null, tint = CrimsonError, modifier = Modifier.size(56.dp))
        Spacer(modifier = Modifier.height(12.dp))
        Text("Admin Access Required", style = MaterialTheme.typography.headlineMedium, color = CrimsonError)
        Spacer(modifier = Modifier.height(16.dp))
        Button(onClick = onBack) { Text("Back") }
      }
    }
    return
  }

  val adminId = currentProfile.id

  LaunchedEffect(adminId) {
    viewModel.refreshStats(adminId)
  }

  LaunchedEffect(feedback) {
    feedback?.let {
      snackbarHostState.showSnackbar(it)
      viewModel.clearFeedback()
    }
  }

  val tabs =
    listOf(
      strings.adminStatsTab,
      strings.adminSourcesTab,
      strings.adminCatalogTab,
      strings.adminModerationTab,
      strings.adminUsersTab,
      strings.adminSettingsTab,
    )

  Scaffold(
    containerColor = ObsidianBlack,
    snackbarHost = { SnackbarHost(snackbarHostState) },
    floatingActionButton = {
      if (selectedTab == 1) {
        FloatingActionButton(
          onClick = {
            editingSource = null
            showAddSourceDialog = true
          },
          containerColor = ElectricBlue,
          contentColor = ObsidianBlack,
          modifier = Modifier.testTag("admin_add_source_fab"),
        ) {
          Icon(Icons.Rounded.Add, contentDescription = "Add Source")
        }
      }
    },
  ) { innerPadding ->
    Column(modifier = Modifier.fillMaxSize().padding(innerPadding).padding(horizontal = 16.dp)) {
      Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        IconButton(onClick = onBack) {
          Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back", tint = TextPrimary)
        }
        Text(strings.adminDashboardTitle, style = MaterialTheme.typography.headlineMedium)
      }

      LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        items(tabs.indices.toList()) { idx ->
          FilterChip(
            selected = selectedTab == idx,
            onClick = { selectedTab = idx },
            label = { Text(tabs[idx]) },
          )
        }
      }

      Spacer(modifier = Modifier.height(12.dp))

      when (selectedTab) {
        0 -> {
          // Overview Stats
          Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            val s = stats
            StatRow("Registered Users", s?.totalUsers ?: 0)
            StatRow("Cached Anime Titles", s?.totalAnimeCached ?: 0)
            StatRow("Streaming Video Sources", s?.totalVideoSources ?: 0)
            StatRow("Community Comments", s?.totalComments ?: 0)
            StatRow("Open Reports", s?.openReports ?: 0)
          }
        }
        1 -> {
          // Streaming Source Manager
          if (allSources.isEmpty()) {
            EmptyStateCard("No video sources configured yet. Tap + to add a licensed MP4, HLS (.m3u8), or Official Embed.")
          } else {
            LazyColumn(
              contentPadding = PaddingValues(bottom = 84.dp),
              verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
              items(allSources, key = { it.id }) { src ->
                Surface(
                  shape = RoundedCornerShape(14.dp),
                  color = ElevatedNight,
                  border = BorderStroke(1.dp, if (src.isPrimary) ElectricBlue else SurfaceBorder),
                  modifier = Modifier.fillMaxWidth(),
                ) {
                  Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(
                      modifier = Modifier.fillMaxWidth(),
                      horizontalArrangement = Arrangement.SpaceBetween,
                      verticalAlignment = Alignment.CenterVertically,
                    ) {
                      Text(src.sourceName, fontWeight = FontWeight.Bold, color = TextPrimary)
                      Text(
                        text = src.status,
                        color = if (src.status == SourceStatus.ACTIVE.name) EmeraldSuccess else AmberGold,
                        style = MaterialTheme.typography.labelSmall,
                      )
                    }
                    Text(
                      "Anime #${src.animeId} • S${src.seasonNumber} E${src.episodeNumber} • ${src.sourceType} • ${src.quality} (${src.language}/${src.subtitleLanguage})",
                      style = MaterialTheme.typography.bodyMedium,
                      color = TextSecondary,
                    )
                    Text(src.url, style = MaterialTheme.typography.labelSmall, color = ElectricBlue, maxLines = 1)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                      if (!src.isPrimary) {
                        OutlinedButton(onClick = { viewModel.setPrimarySource(adminId, src) }) {
                          Text("Set Primary")
                        }
                      }
                      IconButton(
                        onClick = {
                          editingSource = src
                          showAddSourceDialog = true
                        }
                      ) {
                        Icon(Icons.Rounded.Edit, contentDescription = "Edit")
                      }
                      IconButton(onClick = { viewModel.deleteSource(adminId, src.id) }) {
                        Icon(Icons.Rounded.DeleteOutline, contentDescription = "Delete", tint = CrimsonError)
                      }
                    }
                  }
                }
              }
            }
          }
        }
        2 -> {
          // Catalog & Featured Manager
          Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
              Button(onClick = { showAddAnimeDialog = true }, modifier = Modifier.weight(1f)) {
                Text("Add / Edit Anime")
              }
              OutlinedButton(onClick = { showAddEpisodeDialog = true }, modifier = Modifier.weight(1f)) {
                Text("Add / Edit Episode")
              }
            }
            LazyColumn(
              contentPadding = PaddingValues(bottom = 24.dp),
              verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
              items(cachedAnime, key = { it.id }) { anime ->
                Surface(
                  shape = RoundedCornerShape(12.dp),
                  color = ElevatedNight,
                  border = BorderStroke(1.dp, SurfaceBorder),
                  modifier = Modifier.fillMaxWidth(),
                ) {
                  Row(
                    modifier = Modifier.padding(12.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                  ) {
                    Column(modifier = Modifier.weight(1f)) {
                      Text(anime.title, fontWeight = FontWeight.SemiBold)
                      Text("ID: ${anime.id} • ${anime.format}", style = MaterialTheme.typography.labelSmall, color = TextSecondary)
                    }
                    IconButton(onClick = { viewModel.toggleFeatured(adminId, anime.id, !anime.isFeatured) }) {
                      Icon(
                        imageVector = if (anime.isFeatured) Icons.Rounded.Star else Icons.Rounded.StarOutline,
                        contentDescription = "Feature",
                        tint = if (anime.isFeatured) AmberGold else TextSecondary,
                      )
                    }
                  }
                }
              }
            }
          }
        }
        3 -> {
          // Reports & Comments Moderation
          LazyColumn(
            contentPadding = PaddingValues(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
          ) {
            item { Text("Reports (${reports.size})", style = MaterialTheme.typography.titleMedium) }
            items(reports, key = { it.id }) { report ->
              Surface(
                shape = RoundedCornerShape(12.dp),
                color = ElevatedNight,
                border = BorderStroke(1.dp, SurfaceBorder),
                modifier = Modifier.fillMaxWidth(),
              ) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                  Text("${report.reporterUsername} • ${report.status}", color = AmberGold, style = MaterialTheme.typography.labelLarge)
                  Text(report.reason, style = MaterialTheme.typography.bodyMedium)
                  if (report.status == ReportStatus.OPEN.name) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                      Button(onClick = { viewModel.resolveReport(adminId, report.id, ReportStatus.RESOLVED, report.commentId) }) {
                        Text("Remove Comment")
                      }
                      OutlinedButton(onClick = { viewModel.resolveReport(adminId, report.id, ReportStatus.DISMISSED) }) {
                        Text("Dismiss")
                      }
                    }
                  }
                }
              }
            }
            item { Text("Recent Comments (${recentComments.size})", style = MaterialTheme.typography.titleMedium) }
            items(recentComments, key = { it.id }) { comment ->
              Surface(
                shape = RoundedCornerShape(12.dp),
                color = ElevatedNight,
                modifier = Modifier.fillMaxWidth(),
              ) {
                Row(
                  modifier = Modifier.padding(12.dp),
                  horizontalArrangement = Arrangement.SpaceBetween,
                  verticalAlignment = Alignment.CenterVertically,
                ) {
                  Column(modifier = Modifier.weight(1f)) {
                    Text("${comment.username} (Anime #${comment.animeId})", color = ElectricBlue, style = MaterialTheme.typography.labelLarge)
                    Text(comment.content, style = MaterialTheme.typography.bodyMedium)
                  }
                  IconButton(onClick = { viewModel.deleteComment(adminId, comment.id) }) {
                    Icon(Icons.Rounded.DeleteOutline, contentDescription = "Delete", tint = CrimsonError)
                  }
                }
              }
            }
          }
        }
        4 -> {
          // Users & Roles
          LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            items(users, key = { it.id }) { user ->
              Surface(
                shape = RoundedCornerShape(12.dp),
                color = ElevatedNight,
                border = BorderStroke(1.dp, SurfaceBorder),
                modifier = Modifier.fillMaxWidth(),
              ) {
                Row(
                  modifier = Modifier.padding(12.dp),
                  horizontalArrangement = Arrangement.SpaceBetween,
                  verticalAlignment = Alignment.CenterVertically,
                ) {
                  Column(modifier = Modifier.weight(1f)) {
                    Text(user.username, fontWeight = FontWeight.Bold)
                    Text("${user.email} • ${user.role}", style = MaterialTheme.typography.bodyMedium, color = TextSecondary)
                  }
                  if (user.id != adminId) {
                    val nextRole = if (user.role == UserRole.ADMIN.name) UserRole.USER else UserRole.ADMIN
                    OutlinedButton(onClick = { viewModel.updateUserRole(adminId, user.id, nextRole) }) {
                      Text(if (nextRole == UserRole.ADMIN) "Make Admin" else "Set User")
                    }
                  }
                }
              }
            }
          }
        }
        5 -> {
          // App Settings
          var settingKey by remember { mutableStateOf("announcement_banner") }
          var settingValue by remember { mutableStateOf("") }
          Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            OutlinedTextField(value = settingKey, onValueChange = { settingKey = it }, label = { Text("Key") }, modifier = Modifier.fillMaxWidth())
            OutlinedTextField(value = settingValue, onValueChange = { settingValue = it }, label = { Text("Value") }, modifier = Modifier.fillMaxWidth())
            Button(
              onClick = { viewModel.updateSetting(adminId, settingKey, settingValue) },
              modifier = Modifier.fillMaxWidth(),
            ) {
              Text(strings.saveButton)
            }
            settings.forEach { s ->
              Surface(shape = RoundedCornerShape(10.dp), color = ElevatedNight, modifier = Modifier.fillMaxWidth()) {
                Text("${s.key}: ${s.value}", modifier = Modifier.padding(12.dp))
              }
            }
          }
        }
      }
    }
  }

  if (showAddSourceDialog) {
    SourceEditorDialog(
      initial = editingSource,
      defaultAnimeId = cachedAnime.firstOrNull()?.id ?: 1L,
      onDismiss = { showAddSourceDialog = false },
      onSave = { animeId, season, episode, name, type, url, lang, subLang, quality, status, isPrimary, order ->
        viewModel.saveVideoSource(
          adminUserId = adminId,
          sourceId = editingSource?.id,
          animeId = animeId,
          seasonNumber = season,
          episodeNumber = episode,
          sourceName = name,
          sourceType = type,
          url = url,
          language = lang,
          subtitleLanguage = subLang,
          quality = quality,
          status = status,
          isPrimary = isPrimary,
          priorityOrder = order,
        )
        showAddSourceDialog = false
      },
    )
  }

  if (showAddAnimeDialog) {
    var idText by remember { mutableStateOf("900001") }
    var titleText by remember { mutableStateOf("") }
    var nativeText by remember { mutableStateOf("") }
    var synopsisText by remember { mutableStateOf("") }
    var formatText by remember { mutableStateOf("TV") }
    var genresText by remember { mutableStateOf("Action,Fantasy") }
    var yearText by remember { mutableStateOf("2026") }
    var coverText by remember { mutableStateOf("") }

    AlertDialog(
      onDismissRequest = { showAddAnimeDialog = false },
      title = { Text("Add / Edit Anime") },
      text = {
        Column(modifier = Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
          OutlinedTextField(value = idText, onValueChange = { idText = it }, label = { Text("Anime ID") })
          OutlinedTextField(value = titleText, onValueChange = { titleText = it }, label = { Text("Title") })
          OutlinedTextField(value = nativeText, onValueChange = { nativeText = it }, label = { Text("Japanese Title") })
          OutlinedTextField(value = formatText, onValueChange = { formatText = it }, label = { Text("Format (TV/MOVIE)") })
          OutlinedTextField(value = genresText, onValueChange = { genresText = it }, label = { Text("Genres CSV") })
          OutlinedTextField(value = yearText, onValueChange = { yearText = it }, label = { Text("Year") })
          OutlinedTextField(value = coverText, onValueChange = { coverText = it }, label = { Text("Cover HTTPS URL") })
          OutlinedTextField(value = synopsisText, onValueChange = { synopsisText = it }, label = { Text("Synopsis") }, maxLines = 3)
        }
      },
      confirmButton = {
        Button(
          onClick = {
            viewModel.upsertCustomAnime(
              adminUserId = adminId,
              id = idText.toLongOrNull() ?: System.currentTimeMillis(),
              title = titleText,
              nativeTitle = nativeText,
              synopsis = synopsisText,
              format = formatText,
              genresCsv = genresText,
              year = yearText.toIntOrNull(),
              coverUrl = coverText,
            )
            showAddAnimeDialog = false
          }
        ) {
          Text(strings.saveButton)
        }
      },
      dismissButton = { TextButton(onClick = { showAddAnimeDialog = false }) { Text(strings.cancelButton) } },
    )
  }

  if (showAddEpisodeDialog) {
    var animeIdText by remember { mutableStateOf((cachedAnime.firstOrNull()?.id ?: 1L).toString()) }
    var seasonText by remember { mutableStateOf("1") }
    var episodeText by remember { mutableStateOf("1") }
    var titleText by remember { mutableStateOf("") }
    var thumbText by remember { mutableStateOf("") }

    AlertDialog(
      onDismissRequest = { showAddEpisodeDialog = false },
      title = { Text("Add / Edit Episode") },
      text = {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
          OutlinedTextField(value = animeIdText, onValueChange = { animeIdText = it }, label = { Text("Anime ID") })
          OutlinedTextField(value = seasonText, onValueChange = { seasonText = it }, label = { Text("Season #") })
          OutlinedTextField(value = episodeText, onValueChange = { episodeText = it }, label = { Text("Episode #") })
          OutlinedTextField(value = titleText, onValueChange = { titleText = it }, label = { Text("Episode Title") })
          OutlinedTextField(value = thumbText, onValueChange = { thumbText = it }, label = { Text("Thumbnail HTTPS URL") })
        }
      },
      confirmButton = {
        Button(
          onClick = {
            viewModel.upsertEpisode(
              adminUserId = adminId,
              animeId = animeIdText.toLongOrNull() ?: 1L,
              seasonNumber = seasonText.toIntOrNull() ?: 1,
              episodeNumber = episodeText.toIntOrNull() ?: 1,
              title = titleText,
              thumbnailUrl = thumbText,
            )
            showAddEpisodeDialog = false
          }
        ) {
          Text(strings.saveButton)
        }
      },
      dismissButton = { TextButton(onClick = { showAddEpisodeDialog = false }) { Text(strings.cancelButton) } },
    )
  }
}

@Composable
private fun StatRow(label: String, count: Int) {
  Surface(
    shape = RoundedCornerShape(14.dp),
    color = ElevatedNight,
    border = BorderStroke(1.dp, SurfaceBorder),
    modifier = Modifier.fillMaxWidth(),
  ) {
    Row(
      modifier = Modifier.padding(16.dp),
      horizontalArrangement = Arrangement.SpaceBetween,
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Text(label, style = MaterialTheme.typography.titleMedium)
      Text(count.toString(), style = MaterialTheme.typography.headlineMedium, color = ElectricBlue)
    }
  }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SourceEditorDialog(
  initial: VideoSourceEntity?,
  defaultAnimeId: Long,
  onDismiss: () -> Unit,
  onSave: (Long, Int, Int, String, SourceType, String, String, String, String, SourceStatus, Boolean, Int) -> Unit,
) {
  var animeId by remember { mutableStateOf((initial?.animeId ?: defaultAnimeId).toString()) }
  var season by remember { mutableStateOf((initial?.seasonNumber ?: 1).toString()) }
  var episode by remember { mutableStateOf((initial?.episodeNumber ?: 1).toString()) }
  var name by remember { mutableStateOf(initial?.sourceName ?: "") }
  var type by remember {
    mutableStateOf(
      SourceType.entries.firstOrNull { it.name == initial?.sourceType } ?: SourceType.HLS_M3U8
    )
  }
  var url by remember { mutableStateOf(initial?.url ?: "") }
  var lang by remember { mutableStateOf(initial?.language ?: "JA") }
  var subLang by remember { mutableStateOf(initial?.subtitleLanguage ?: "AR") }
  var quality by remember { mutableStateOf(initial?.quality ?: "1080p") }
  var status by remember {
    mutableStateOf(
      SourceStatus.entries.firstOrNull { it.name == initial?.status } ?: SourceStatus.ACTIVE
    )
  }
  var isPrimary by remember { mutableStateOf(initial?.isPrimary ?: true) }
  var priority by remember { mutableStateOf((initial?.priorityOrder ?: 0).toString()) }

  AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text(if (initial == null) "Add Streaming Source" else "Edit Streaming Source") },
    text = {
      Column(
        modifier = Modifier.verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        OutlinedTextField(value = animeId, onValueChange = { animeId = it }, label = { Text("Anime ID") })
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          OutlinedTextField(value = season, onValueChange = { season = it }, label = { Text("Season") }, modifier = Modifier.weight(1f))
          OutlinedTextField(value = episode, onValueChange = { episode = it }, label = { Text("Episode") }, modifier = Modifier.weight(1f))
        }
        OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Source Name") })
        Text("Source Type", style = MaterialTheme.typography.labelLarge)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
          SourceType.entries.forEach { t ->
            FilterChip(selected = type == t, onClick = { type = t }, label = { Text(t.name) })
          }
        }
        OutlinedTextField(value = url, onValueChange = { url = it }, label = { Text("HTTPS Video / Embed URL") })
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          OutlinedTextField(value = lang, onValueChange = { lang = it }, label = { Text("Audio") }, modifier = Modifier.weight(1f))
          OutlinedTextField(value = subLang, onValueChange = { subLang = it }, label = { Text("Sub") }, modifier = Modifier.weight(1f))
          OutlinedTextField(value = quality, onValueChange = { quality = it }, label = { Text("Quality") }, modifier = Modifier.weight(1f))
        }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
          SourceStatus.entries.forEach { st ->
            FilterChip(selected = status == st, onClick = { status = st }, label = { Text(st.name) })
          }
        }
        OutlinedTextField(value = priority, onValueChange = { priority = it }, label = { Text("Priority Order") })
        Row(verticalAlignment = Alignment.CenterVertically) {
          Checkbox(checked = isPrimary, onCheckedChange = { isPrimary = it })
          Text("Primary Source")
        }
      }
    },
    confirmButton = {
      Button(
        onClick = {
          onSave(
            animeId.toLongOrNull() ?: defaultAnimeId,
            season.toIntOrNull() ?: 1,
            episode.toIntOrNull() ?: 1,
            name,
            type,
            url,
            lang,
            subLang,
            quality,
            status,
            isPrimary,
            priority.toIntOrNull() ?: 0,
          )
        }
      ) {
        Text("Save")
      }
    },
    dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
  )
}
