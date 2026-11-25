package com.example.ui.screens.account

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.core.i18n.AppLanguage
import com.example.core.i18n.LocalAnimoraStrings
import com.example.data.local.AnimoraThemeMode
import com.example.ui.theme.AnimoraBrandViolet
import com.example.ui.theme.CrimsonError
import com.example.ui.theme.ElectricBlue
import com.example.ui.theme.ElevatedNight
import com.example.ui.theme.EmeraldSuccess
import com.example.ui.theme.ObsidianBlack
import com.example.ui.theme.SurfaceBorder
import com.example.ui.theme.SurfaceGlass
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SettingsScreen(
  viewModel: AccountViewModel,
  onBack: () -> Unit,
  onOpenAuth: () -> Unit,
) {
  val strings = LocalAnimoraStrings.current
  val context = LocalContext.current
  val profile by viewModel.currentProfile.collectAsStateWithLifecycle()
  val appLanguage by viewModel.appLanguage.collectAsStateWithLifecycle()
  val themeMode by viewModel.themeMode.collectAsStateWithLifecycle()
  val autoPlayNext by viewModel.autoPlayNext.collectAsStateWithLifecycle()
  val dataSaver by viewModel.dataSaver.collectAsStateWithLifecycle()
  val subtitlePref by viewModel.preferredSubtitleLang.collectAsStateWithLifecycle()
  val defaultSpeed by viewModel.defaultPlaybackSpeed.collectAsStateWithLifecycle()
  val notificationsEnabled by viewModel.notificationsEnabled.collectAsStateWithLifecycle()
  val publicProfileEnabled by viewModel.publicProfileEnabled.collectAsStateWithLifecycle()

  var showAboutDialog by remember { mutableStateOf(false) }

  Column(
    modifier =
      Modifier.fillMaxSize()
        .background(ObsidianBlack)
        .statusBarsPadding()
        .navigationBarsPadding()
  ) {
    Row(
      modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 10.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      IconButton(onClick = onBack, modifier = Modifier.testTag("settings_back_button")) {
        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back", tint = TextPrimary)
      }
      Text(
        text = strings.settingsTitle,
        style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold),
        color = TextPrimary,
      )
    }

    LazyColumn(
      modifier = Modifier.fillMaxSize(),
      contentPadding = PaddingValues(16.dp),
      verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
      // Language & Theme
      item {
        SettingsCard {
          Text(strings.languageSetting, style = MaterialTheme.typography.titleMedium, color = TextPrimary)
          FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            AppLanguage.entries.forEach { lang ->
              FilterChip(
                selected = appLanguage == lang,
                onClick = { viewModel.setLanguage(lang) },
                label = { Text(lang.displayName) },
                colors =
                  FilterChipDefaults.filterChipColors(
                    selectedContainerColor = AnimoraBrandViolet,
                    selectedLabelColor = TextPrimary,
                    containerColor = SurfaceGlass,
                  ),
                modifier = Modifier.testTag("settings_lang_${lang.code}"),
              )
            }
          }

          Spacer(modifier = Modifier.height(6.dp))
          Text(strings.themeSetting, style = MaterialTheme.typography.titleMedium, color = TextPrimary)
          FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf(
              AnimoraThemeMode.OBSIDIAN_VIOLET to strings.themeObsidian,
              AnimoraThemeMode.MIDNIGHT_BLUE to strings.themeMidnight,
              AnimoraThemeMode.AMOLED_BLACK to strings.themeAmoled,
            ).forEach { (mode, label) ->
              FilterChip(
                selected = themeMode == mode,
                onClick = { viewModel.setThemeMode(mode) },
                label = { Text(label) },
                colors =
                  FilterChipDefaults.filterChipColors(
                    selectedContainerColor = AnimoraBrandViolet,
                    selectedLabelColor = TextPrimary,
                    containerColor = SurfaceGlass,
                  ),
              )
            }
          }
        }
      }

      // Playback Preferences
      item {
        SettingsCard {
          SettingsToggleRow(
            title = strings.autoPlaySetting,
            checked = autoPlayNext,
            onCheckedChange = viewModel::setAutoPlayNext,
          )
          SettingsToggleRow(
            title = strings.dataSaverSetting,
            checked = dataSaver,
            onCheckedChange = viewModel::setDataSaver,
          )

          Text(strings.subtitlePrefSetting, style = MaterialTheme.typography.labelLarge, color = TextSecondary)
          FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf("AR", "EN", "FR", "OFF").forEach { code ->
              FilterChip(
                selected = subtitlePref == code,
                onClick = { viewModel.setPreferredSubtitleLang(code) },
                label = { Text(code) },
              )
            }
          }

          Text(strings.playbackSpeedSetting, style = MaterialTheme.typography.labelLarge, color = TextSecondary)
          FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf(0.75f, 1.0f, 1.25f, 1.5f).forEach { spd ->
              FilterChip(
                selected = defaultSpeed == spd,
                onClick = { viewModel.setDefaultPlaybackSpeed(spd) },
                label = { Text("${spd}x") },
              )
            }
          }
        }
      }

      // Notifications & Privacy
      item {
        SettingsCard {
          SettingsToggleRow(
            title = strings.notificationsSetting,
            checked = notificationsEnabled,
            onCheckedChange = viewModel::setNotificationsEnabled,
          )
          SettingsToggleRow(
            title = strings.publicProfileLabel,
            checked = publicProfileEnabled,
            onCheckedChange = viewModel::setPublicProfileEnabled,
          )
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Text(strings.supabaseStatusLabel, style = MaterialTheme.typography.bodyMedium, color = TextSecondary)
            Text(
              text = if (viewModel.isSupabaseConfigured) strings.supabaseConnected else strings.supabaseLocalMode,
              color = if (viewModel.isSupabaseConfigured) EmeraldSuccess else ElectricBlue,
              style = MaterialTheme.typography.labelLarge,
            )
          }
        }
      }

      // About & Account Action
      item {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
          OutlinedButton(
            onClick = { showAboutDialog = true },
            modifier = Modifier.fillMaxWidth(),
            border = BorderStroke(1.dp, SurfaceBorder),
          ) {
            Icon(Icons.Rounded.Info, contentDescription = null, tint = ElectricBlue)
            Spacer(modifier = Modifier.width(8.dp))
            Text(strings.aboutAnimora)
          }

          if (profile != null) {
            OutlinedButton(
              onClick = { viewModel.logout(context) },
              modifier = Modifier.fillMaxWidth().testTag("settings_logout_button"),
              border = BorderStroke(1.dp, CrimsonError),
            ) {
              Icon(Icons.AutoMirrored.Rounded.Logout, contentDescription = null, tint = CrimsonError)
              Spacer(modifier = Modifier.width(8.dp))
              Text(strings.logoutButton, color = CrimsonError)
            }
          } else {
            OutlinedButton(
              onClick = onOpenAuth,
              modifier = Modifier.fillMaxWidth(),
              border = BorderStroke(1.dp, ElectricBlue),
            ) {
              Text(strings.continueWithGoogle, color = ElectricBlue)
            }
          }
        }
      }
    }
  }

  if (showAboutDialog) {
    AlertDialog(
      onDismissRequest = { showAboutDialog = false },
      title = { Text(strings.aboutAnimora) },
      text = { Text(strings.aboutAnimoraBody, color = TextSecondary) },
      confirmButton = {
        TextButton(onClick = { showAboutDialog = false }) { Text("OK") }
      },
    )
  }
}

@Composable
private fun SettingsCard(content: @Composable () -> Unit) {
  Surface(
    shape = RoundedCornerShape(18.dp),
    color = ElevatedNight,
    border = BorderStroke(1.dp, SurfaceBorder),
    modifier = Modifier.fillMaxWidth(),
  ) {
    Column(
      modifier = Modifier.padding(16.dp),
      verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
      content()
    }
  }
}

@Composable
private fun SettingsToggleRow(
  title: String,
  checked: Boolean,
  onCheckedChange: (Boolean) -> Unit,
) {
  Row(
    modifier = Modifier.fillMaxWidth(),
    horizontalArrangement = Arrangement.SpaceBetween,
    verticalAlignment = Alignment.CenterVertically,
  ) {
    Text(text = title, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
    Switch(checked = checked, onCheckedChange = onCheckedChange)
  }
}
