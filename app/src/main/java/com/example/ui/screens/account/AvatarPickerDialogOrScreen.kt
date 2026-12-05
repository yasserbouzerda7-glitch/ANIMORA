package com.example.ui.screens.account

import android.app.Activity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.layout.navigationBarsPadding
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
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.AddPhotoAlternate
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.PlayCircle
import androidx.compose.material.icons.rounded.WorkspacePremium
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil.compose.AsyncImage
import com.example.core.storage.LocalProfileMediaStore
import com.example.ui.theme.EmeraldSuccess
import com.example.ui.theme.SunsetBorder
import com.example.ui.theme.SunsetCanvas
import com.example.ui.theme.SunsetCardSurface
import com.example.ui.theme.SunsetCrimson
import com.example.ui.theme.SunsetDeepSurface
import com.example.ui.theme.SunsetPlumTab
import com.example.ui.theme.SunsetRoseTextSecondary
import com.example.ui.theme.SunsetSkyAction
import com.example.ui.theme.TextPrimary
import kotlinx.coroutines.delay

private data class AvatarPresetCategory(
  val title: String,
  val avatarUrls: List<String>,
)

private val PRESET_AVATAR_CATEGORIES =
  listOf(
    AvatarPresetCategory(
      title = "ATTACK ON TITAN",
      avatarUrls =
        listOf(
          "https://s4.anilist.co/file/anilistcdn/character/large/b40882-dsj7U85852f8.png",
          "https://s4.anilist.co/file/anilistcdn/character/large/b45627-CR68RyZmddGG.png",
          "https://s4.anilist.co/file/anilistcdn/character/large/b40881-F3gr1P28C8dL.png",
          "https://s4.anilist.co/file/anilistcdn/character/large/b46494-90v5yE0k6N7e.png",
        ),
    ),
    AvatarPresetCategory(
      title = "JUJUTSU KAISEN",
      avatarUrls =
        listOf(
          "https://s4.anilist.co/file/anilistcdn/character/large/b127691-Um2dQ70J2Q2f.png",
          "https://s4.anilist.co/file/anilistcdn/character/large/b127212-cF9k6Q4E0k7X.png",
          "https://s4.anilist.co/file/anilistcdn/character/large/b126635-bykM9nA41a9M.png",
          "https://s4.anilist.co/file/anilistcdn/character/large/b133700-9n97r7h1nL48.png",
        ),
    ),
    AvatarPresetCategory(
      title = "OVERLORD",
      avatarUrls =
        listOf(
          "https://s4.anilist.co/file/anilistcdn/character/large/b89105-x2a5fF3lR2N6.png",
          "https://s4.anilist.co/file/anilistcdn/character/large/b89106-t4G4j5uH5B6n.png",
          "https://s4.anilist.co/file/anilistcdn/character/large/b89390-z6X5U6d7K8mF.png",
          "https://s4.anilist.co/file/anilistcdn/character/large/b89391-p1M3b7K2J9sQ.png",
        ),
    ),
    AvatarPresetCategory(
      title = "DEMON SLAYER",
      avatarUrls =
        listOf(
          "https://s4.anilist.co/file/anilistcdn/character/large/b126071-BT6h9R7T8T4f.png",
          "https://s4.anilist.co/file/anilistcdn/character/large/b127518-K9F0uX8k6T2c.png",
          "https://s4.anilist.co/file/anilistcdn/character/large/b129130-Q5Y6t4K1N2p7.png",
          "https://s4.anilist.co/file/anilistcdn/character/large/b129131-J7X1p3L8M6c2.png",
        ),
    ),
    AvatarPresetCategory(
      title = "SOLO LEVELING",
      avatarUrls =
        listOf(
          "https://s4.anilist.co/file/anilistcdn/character/large/b129928-n3L1B7fX8m5T.png",
          "https://s4.anilist.co/file/anilistcdn/character/large/b137345-P9W1v5J3n9F1.png",
          "https://s4.anilist.co/file/anilistcdn/character/large/b137346-k5P4q7T8J2b4.png",
        ),
    ),
  )

@Composable
fun AvatarPickerDialogOrScreen(
  currentAvatarUrl: String?,
  adsEnabled: Boolean,
  onTryShowAdMob: (Activity?, onCompleted: () -> Unit, onUnavailable: () -> Unit) -> Boolean,
  onPreloadAd: () -> Unit,
  onGalleryImagePicked: (android.net.Uri) -> Unit,
  onSelectPresetAvatar: (String) -> Unit,
  onDismiss: () -> Unit,
) {
  val context = LocalContext.current
  val activity = context as? Activity
  var selectedUrl by remember(currentAvatarUrl) { mutableStateOf(currentAvatarUrl) }
  var isWatchingSponsorAd by remember { mutableStateOf(false) }
  var sponsorCountdownSec by remember { mutableIntStateOf(0) }
  var galleryUnlockedOnce by remember { mutableStateOf(false) }

  LaunchedEffect(Unit) { onPreloadAd() }

  val galleryPickerLauncher =
    rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
      if (uri != null) {
        onGalleryImagePicked(uri)
        onDismiss()
      }
    }

  LaunchedEffect(isWatchingSponsorAd) {
    if (isWatchingSponsorAd) {
      for (sec in 8 downTo 1) {
        sponsorCountdownSec = sec
        delay(1000L)
      }
      sponsorCountdownSec = 0
      isWatchingSponsorAd = false
      galleryUnlockedOnce = true
      galleryPickerLauncher.launch(
        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
      )
    }
  }

  fun handleGalleryUploadTap() {
    if (isWatchingSponsorAd) return
    if (!adsEnabled || galleryUnlockedOnce) {
      galleryPickerLauncher.launch(
        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
      )
      return
    }
    onTryShowAdMob(
      activity,
      {
        galleryUnlockedOnce = true
        galleryPickerLauncher.launch(
          PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
        )
      },
      {
        isWatchingSponsorAd = true
      },
    )
  }

  Dialog(
    onDismissRequest = { if (!isWatchingSponsorAd) onDismiss() },
    properties = DialogProperties(usePlatformDefaultWidth = false),
  ) {
    Box(
      modifier =
        Modifier.fillMaxSize()
          .background(SunsetCanvas)
          .statusBarsPadding()
          .navigationBarsPadding()
    ) {
      Column(modifier = Modifier.fillMaxSize()) {
        // Header Bar
        Row(
          modifier =
            Modifier.fillMaxWidth()
              .background(SunsetDeepSurface)
              .padding(horizontal = 8.dp, vertical = 10.dp),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          IconButton(
            onClick = { if (!isWatchingSponsorAd) onDismiss() },
            modifier = Modifier.size(48.dp).testTag("avatar_picker_back"),
          ) {
            Icon(
              Icons.AutoMirrored.Rounded.ArrowBack,
              contentDescription = "Back",
              tint = TextPrimary,
            )
          }
          Text(
            text = "اختر صورتك الرمزية",
            style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
            color = TextPrimary,
          )
        }

        LazyColumn(
          modifier = Modifier.weight(1f).fillMaxWidth(),
          contentPadding = PaddingValues(16.dp),
          verticalArrangement = Arrangement.spacedBy(18.dp),
        ) {
          // Uploaded files + Ad Gate section
          item {
            val hasLocalUpload = LocalProfileMediaStore.isLocalManagedMediaUri(currentAvatarUrl)
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
              Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
              ) {
                Column {
                  Text(
                    text = "ملفاتي المرفوعة",
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                    color = TextPrimary,
                  )
                  Text(
                    text = "JPG, PNG, WEBP • صورة شخصية من معرض الهاتف",
                    style = MaterialTheme.typography.labelSmall,
                    color = SunsetRoseTextSecondary,
                  )
                }
                Text(
                  text = if (hasLocalUpload) "1 / 9" else "0 / 9",
                  style = MaterialTheme.typography.labelLarge,
                  color = SunsetRoseTextSecondary,
                )
              }

              // Ad-gated purple/plum unlock banner matching Screenshot_20261205-182221
              Surface(
                shape = RoundedCornerShape(14.dp),
                color = SunsetPlumTab.copy(alpha = 0.72f),
                border = BorderStroke(1.dp, Color(0xFF5E3385)),
                modifier = Modifier.fillMaxWidth(),
              ) {
                Row(
                  modifier = Modifier.padding(14.dp),
                  verticalAlignment = Alignment.CenterVertically,
                  horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                  Icon(
                    Icons.Rounded.WorkspacePremium,
                    contentDescription = null,
                    tint = Color(0xFFC084FC),
                    modifier = Modifier.size(24.dp),
                  )
                  Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                  ) {
                    Text(
                      text =
                        if (galleryUnlockedOnce || !adsEnabled) "الرفع من المعرض جاهز الآن"
                        else "شاهد إعلاناً لفتح الرفع من المعرض",
                      style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                      color = TextPrimary,
                    )
                    Text(
                      text =
                        if (galleryUnlockedOnce || !adsEnabled) "اضغط على أيقونة المعرض لاختيار صورتك"
                        else "مكافأة مشاهدة إعلان قصير تُفعّل رفع صورة من جهازك فوراً",
                      style = MaterialTheme.typography.bodySmall,
                      color = SunsetRoseTextSecondary,
                    )
                    Surface(
                      shape = RoundedCornerShape(50),
                      color = Color(0xFF1F1630),
                      border = BorderStroke(1.dp, Color(0xFF4C336E)),
                    ) {
                      Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                      ) {
                        Box(
                          modifier =
                            Modifier.size(8.dp)
                              .clip(CircleShape)
                              .background(if (galleryUnlockedOnce) EmeraldSuccess else SunsetCrimson)
                        )
                        Text(
                          text = if (galleryUnlockedOnce) "مفتوح" else "شاهد إعلاناً",
                          style = MaterialTheme.typography.labelSmall,
                          color = TextPrimary,
                        )
                      }
                    }
                  }
                }
              }

              // Gallery upload circle + existing uploaded avatar preview
              Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(14.dp),
              ) {
                Surface(
                  onClick = ::handleGalleryUploadTap,
                  shape = CircleShape,
                  color = SunsetCardSurface,
                  border = BorderStroke(1.5.dp, SunsetCrimson.copy(alpha = 0.65f)),
                  modifier = Modifier.size(72.dp).testTag("avatar_gallery_upload_button"),
                ) {
                  Box(contentAlignment = Alignment.Center) {
                    Icon(
                      imageVector =
                        if (galleryUnlockedOnce || !adsEnabled) Icons.Rounded.AddPhotoAlternate
                        else Icons.Rounded.Lock,
                      contentDescription = "رفع من المعرض",
                      tint = TextPrimary,
                      modifier = Modifier.size(28.dp),
                    )
                  }
                }

                if (hasLocalUpload && !currentAvatarUrl.isNullOrBlank()) {
                  val isSelected = selectedUrl == currentAvatarUrl
                  Box(
                    modifier =
                      Modifier.size(72.dp)
                        .clip(CircleShape)
                        .border(
                          width = if (isSelected) 3.dp else 1.5.dp,
                          color = if (isSelected) SunsetSkyAction else SunsetBorder,
                          shape = CircleShape,
                        )
                        .clickable { selectedUrl = currentAvatarUrl }
                  ) {
                    AsyncImage(
                      model = currentAvatarUrl,
                      contentDescription = "صورة المعرض",
                      contentScale = ContentScale.Crop,
                      modifier = Modifier.fillMaxSize(),
                    )
                  }
                }
              }
            }
          }

          // Categorized Anime Character Preset Rows
          items(PRESET_AVATAR_CATEGORIES, key = { it.title }) { category ->
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
              Text(
                text = category.title,
                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                color = TextPrimary,
              )
              LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                items(category.avatarUrls) { url ->
                  val isSelected = selectedUrl == url
                  Box(
                    modifier =
                      Modifier.size(74.dp)
                        .clip(CircleShape)
                        .border(
                          width = if (isSelected) 3.dp else 1.5.dp,
                          color = if (isSelected) SunsetSkyAction else SunsetBorder,
                          shape = CircleShape,
                        )
                        .clickable { selectedUrl = url }
                  ) {
                    AsyncImage(
                      model = url,
                      contentDescription = category.title,
                      contentScale = ContentScale.Crop,
                      modifier = Modifier.fillMaxSize(),
                    )
                    Box(
                      modifier =
                        Modifier.align(Alignment.TopStart)
                          .padding(4.dp)
                          .size(18.dp)
                          .clip(CircleShape)
                          .background(if (isSelected) SunsetSkyAction else Color(0x99000000))
                          .border(1.5.dp, Color.White, CircleShape),
                      contentAlignment = Alignment.Center,
                    ) {
                      if (isSelected) {
                        Icon(
                          Icons.Rounded.Check,
                          contentDescription = null,
                          tint = Color.White,
                          modifier = Modifier.size(12.dp),
                        )
                      }
                    }
                  }
                }
              }
            }
          }
        }

        // Bottom Blue Save Bar matching Screenshot_20261205-182221
        Surface(
          color = SunsetDeepSurface,
          border = BorderStroke(1.dp, SunsetBorder),
          modifier = Modifier.fillMaxWidth(),
        ) {
          Button(
            onClick = {
              val chosen = selectedUrl
              if (!chosen.isNullOrBlank()) {
                onSelectPresetAvatar(chosen)
              }
              onDismiss()
            },
            enabled = !isWatchingSponsorAd && !selectedUrl.isNullOrBlank(),
            colors =
              ButtonDefaults.buttonColors(
                containerColor = SunsetSkyAction,
                contentColor = Color.White,
              ),
            shape = RoundedCornerShape(14.dp),
            modifier =
              Modifier.fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp)
                .height(50.dp)
                .testTag("avatar_picker_save_button"),
          ) {
            Icon(Icons.Rounded.Check, contentDescription = null)
            Spacer(modifier = Modifier.width(8.dp))
            Text("حفظ", fontWeight = FontWeight.Bold)
          }
        }
      }

      // Mandatory Sponsor Ad Countdown Overlay for Gallery Upload Gate
      if (isWatchingSponsorAd) {
        Box(
          modifier = Modifier.fillMaxSize().background(Color(0xEE0D0407)),
          contentAlignment = Alignment.Center,
        ) {
          Surface(
            shape = RoundedCornerShape(22.dp),
            color = SunsetCardSurface,
            border = BorderStroke(1.dp, SunsetCrimson.copy(alpha = 0.6f)),
            modifier = Modifier.fillMaxWidth().padding(24.dp),
          ) {
            Column(
              modifier = Modifier.padding(22.dp),
              horizontalAlignment = Alignment.CenterHorizontally,
              verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
              Icon(
                Icons.Rounded.PlayCircle,
                contentDescription = null,
                tint = SunsetCrimson,
                modifier = Modifier.size(44.dp),
              )
              Text(
                text = "إعلان فتح رفع الصور من المعرض",
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                color = TextPrimary,
              )
              Text(
                text = "يتم الآن تشغيل إعلان قصير لدعم التطبيق... المتبقي $sponsorCountdownSec ثانية",
                style = MaterialTheme.typography.bodySmall,
                color = SunsetRoseTextSecondary,
              )
              LinearProgressIndicator(
                progress = { ((8 - sponsorCountdownSec).coerceIn(0, 8)) / 8f },
                color = SunsetCrimson,
                trackColor = SunsetBorder,
                modifier = Modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(50)),
              )
              CircularProgressIndicator(
                modifier = Modifier.size(28.dp),
                color = SunsetCrimson,
                strokeWidth = 2.5.dp,
              )
            }
          }
        }
      }
    }
  }
}
