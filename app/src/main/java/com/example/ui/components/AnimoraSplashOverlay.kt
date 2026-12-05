package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.core.i18n.AppLanguage
import com.example.core.i18n.LocalAppLanguage
import kotlinx.coroutines.delay

/**
 * Full-screen crimson-moon ANIMORA splash/loading screen matching the user's reference artwork,
 * with a live animated crimson spinner ring and glowing red progress bar.
 */
@Composable
fun AnimoraSplashOverlay(
  visible: Boolean,
  onFinished: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val lang = LocalAppLanguage.current
  val loadingCopy =
    when (lang) {
      AppLanguage.AR -> "جاري تحميل التطبيق..."
      AppLanguage.FR -> "Chargement de l'application..."
      AppLanguage.EN -> "Loading app..."
    }

  val progress = remember { Animatable(0.12f) }
  LaunchedEffect(visible) {
    if (visible) {
      progress.animateTo(
        targetValue = 0.72f,
        animationSpec = tween(durationMillis = 650, easing = FastOutSlowInEasing),
      )
      progress.animateTo(
        targetValue = 1.0f,
        animationSpec = tween(durationMillis = 550, easing = FastOutSlowInEasing),
      )
      delay(180L)
      onFinished()
    }
  }

  AnimatedVisibility(
    visible = visible,
    enter = fadeIn(animationSpec = tween(150)),
    exit = fadeOut(animationSpec = tween(320)),
    modifier = modifier.fillMaxSize().testTag("animora_splash_overlay"),
  ) {
    val infiniteTransition = rememberInfiniteTransition(label = "splash_spin")
    val spinDegrees by
      infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec =
          infiniteRepeatable(
            animation = tween(durationMillis = 1050, easing = LinearEasing),
            repeatMode = RepeatMode.Restart,
          ),
        label = "splash_spin_deg",
      )

    Box(
      modifier =
        Modifier.fillMaxSize()
          .background(Color(0xFF070204))
          .clickable(
            interactionSource = remember { MutableInteractionSource() },
            indication = null,
            onClick = onFinished,
          )
    ) {
      Image(
        painter = painterResource(id = R.drawable.animora_splash_bg),
        contentDescription = "ANIMORA",
        contentScale = ContentScale.Crop,
        modifier = Modifier.fillMaxSize(),
      )

      // Soft dark crimson vignette mask cleanly covering only the baked-in lower loading band
      Box(
        modifier =
          Modifier.fillMaxWidth()
            .height(260.dp)
            .align(Alignment.BottomCenter)
            .background(
              Brush.verticalGradient(
                colorStops =
                  arrayOf(
                    0.0f to Color.Transparent,
                    0.22f to Color(0xF0080204),
                    0.78f to Color(0xF5080204),
                    1.0f to Color(0xAA060103),
                  )
              )
            )
      )

      Column(
        modifier =
          Modifier.align(Alignment.BottomCenter)
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(horizontal = 36.dp, vertical = 56.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(14.dp),
      ) {
        // Animated crimson sweep ring spinner
        Canvas(modifier = Modifier.size(44.dp)) {
          val strokeWidth = 3.5.dp.toPx()
          drawCircle(
            color = Color(0x44FFFFFF),
            style = Stroke(width = strokeWidth),
          )
          rotate(degrees = spinDegrees) {
            drawArc(
              brush =
                Brush.sweepGradient(
                  listOf(
                    Color.Transparent,
                    Color(0xFFE51B4D),
                    Color(0xFFFF4D6D),
                    Color(0xFFFFFFFF),
                  )
                ),
              startAngle = 0f,
              sweepAngle = 240f,
              useCenter = false,
              style = Stroke(width = strokeWidth, cap = StrokeCap.Round),
            )
          }
        }

        Text(
          text = loadingCopy,
          color = Color(0xFFE8DCE0),
          fontSize = 15.sp,
          fontWeight = FontWeight.Medium,
          textAlign = TextAlign.Center,
        )

        Spacer(modifier = Modifier.height(2.dp))

        // Glowing crimson pill progress bar
        Box(
          modifier =
            Modifier.fillMaxWidth()
              .height(14.dp)
              .clip(RoundedCornerShape(50))
              .background(Color(0xAA0F0407))
              .border(1.dp, Color(0xAA8C1D35), RoundedCornerShape(50))
              .padding(2.dp)
        ) {
          Box(
            modifier =
              Modifier.fillMaxWidth(progress.value.coerceIn(0.06f, 1f))
                .height(10.dp)
                .clip(RoundedCornerShape(50))
                .background(
                  Brush.horizontalGradient(
                    listOf(
                      Color(0xFFB80F38),
                      Color(0xFFE51B4D),
                      Color(0xFFFF385C),
                    )
                  )
                )
          )
        }
      }
    }
  }
}
