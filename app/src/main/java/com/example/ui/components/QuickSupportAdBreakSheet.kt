package com.example.ui.components

import android.app.Activity
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.PlayCircle
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.ui.theme.SunsetCrimson
import kotlinx.coroutines.delay

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun QuickSupportAdBreakSheet(
  onTryShowAdMob: (Activity?, onCompleted: () -> Unit, onUnavailable: () -> Unit) -> Boolean,
  onPreloadAd: () -> Unit,
  onWatchedCompleted: () -> Unit,
  onSnooze: () -> Unit,
  onDismiss: () -> Unit,
) {
  val context = LocalContext.current
  val activity = context as? Activity
  val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
  var isRunningSponsorTimer by remember { mutableStateOf(false) }
  var secondsLeft by remember { mutableIntStateOf(10) }

  LaunchedEffect(Unit) { onPreloadAd() }

  LaunchedEffect(isRunningSponsorTimer) {
    if (isRunningSponsorTimer) {
      for (sec in 10 downTo 1) {
        secondsLeft = sec
        delay(1000L)
      }
      secondsLeft = 0
      isRunningSponsorTimer = false
      onWatchedCompleted()
      onDismiss()
    }
  }

  ModalBottomSheet(
    onDismissRequest = {
      if (!isRunningSponsorTimer) {
        onSnooze()
        onDismiss()
      }
    },
    sheetState = sheetState,
    containerColor = Color(0xFFFAFAFC),
    contentColor = Color(0xFF111827),
    shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
    dragHandle = null,
    modifier = Modifier.testTag("quick_support_ad_break_sheet"),
  ) {
    Column(
      modifier =
        Modifier.fillMaxWidth()
          .navigationBarsPadding()
          .padding(horizontal = 22.dp, vertical = 22.dp),
      horizontalAlignment = Alignment.CenterHorizontally,
      verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
      Text(
        text = "استراحة دعم سريعة",
        style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold),
        color = Color(0xFF111827),
        textAlign = TextAlign.Center,
      )
      Text(
        text = "هذه الاستراحة غير مرتبطة بحلقة. هي فقط تساعد في تغطية تكاليف تشغيل التطبيق.",
        style = MaterialTheme.typography.bodyMedium,
        color = Color(0xFF6B7280),
        textAlign = TextAlign.Center,
      )

      Surface(
        shape = RoundedCornerShape(18.dp),
        color = Color(0xFFF3F4F6),
        modifier = Modifier.fillMaxWidth(),
      ) {
        Column(
          modifier = Modifier.padding(16.dp),
          verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
          QuickSupportBulletRow(
            icon = Icons.Rounded.Schedule,
            text = "تستغرق حوالي 10 إلى 30 ثانية",
          )
          QuickSupportBulletRow(
            icon = Icons.AutoMirrored.Rounded.ArrowForward,
            text = "التالية بعد 60 دقيقة",
          )
          QuickSupportBulletRow(
            icon = Icons.Rounded.Favorite,
            text = "سنشكرك بعد ذلك",
          )
          QuickSupportBulletRow(
            icon = Icons.Rounded.Check,
            text = "مشاركتك تُبقي التطبيق حيّاً",
          )
        }
      }

      if (isRunningSponsorTimer) {
        Column(
          modifier = Modifier.fillMaxWidth(),
          horizontalAlignment = Alignment.CenterHorizontally,
          verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          Text(
            text = "شكراً لدعمك! متبقي $secondsLeft ثانية...",
            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
            color = SunsetCrimson,
          )
          LinearProgressIndicator(
            progress = { ((10 - secondsLeft).coerceIn(0, 10)) / 10f },
            color = SunsetCrimson,
            trackColor = Color(0xFFE5E7EB),
            modifier = Modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(50)),
          )
        }
      } else {
        Button(
          onClick = {
            onTryShowAdMob(
              activity,
              {
                onWatchedCompleted()
                onDismiss()
              },
              {
                isRunningSponsorTimer = true
              },
            )
          },
          colors =
            ButtonDefaults.buttonColors(
              containerColor = SunsetCrimson,
              contentColor = Color.White,
            ),
          shape = RoundedCornerShape(14.dp),
          modifier =
            Modifier.fillMaxWidth()
              .height(52.dp)
              .testTag("quick_support_watch_now"),
        ) {
          Icon(Icons.Rounded.PlayCircle, contentDescription = null)
          Spacer(modifier = Modifier.width(8.dp))
          Text("شاهد الآن", style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold))
        }

        OutlinedButton(
          onClick = {
            onSnooze()
            onDismiss()
          },
          border = BorderStroke(1.dp, Color(0xFFD1D5DB)),
          shape = RoundedCornerShape(14.dp),
          modifier =
            Modifier.fillMaxWidth()
              .height(50.dp)
              .testTag("quick_support_snooze"),
        ) {
          Text(
            text = "لاحقاً • 5 دقيقة",
            color = Color(0xFF1F2937),
            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
          )
        }
      }

      Row(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        repeat(3) {
          Icon(
            Icons.Rounded.Favorite,
            contentDescription = null,
            tint = SunsetCrimson,
            modifier = Modifier.size(16.dp),
          )
        }
      }
    }
  }
}

@Composable
private fun QuickSupportBulletRow(
  icon: ImageVector,
  text: String,
) {
  Row(
    modifier = Modifier.fillMaxWidth(),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(12.dp),
  ) {
    Icon(
      imageVector = icon,
      contentDescription = null,
      tint = SunsetCrimson,
      modifier = Modifier.size(20.dp),
    )
    Text(
      text = text,
      style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
      color = Color(0xFF1F2937),
    )
  }
}
