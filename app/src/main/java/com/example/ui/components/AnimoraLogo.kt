package com.example.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.theme.AnimoraBrandViolet
import com.example.ui.theme.ElectricBlue
import com.example.ui.theme.OutfitFontFamily
import com.example.ui.theme.RoyalViolet
import com.example.ui.theme.TextPrimary

@Composable
fun AnimoraLogo(
  modifier: Modifier = Modifier,
  iconSize: Dp = 28.dp,
  showWordmark: Boolean = true,
) {
  Row(
    modifier = modifier,
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(10.dp),
  ) {
    // Signature ANIMORA mark matching the user's attached geometric pill + droplet icon (#7A62FB)
    Canvas(modifier = Modifier.size(iconSize)) {
      val w = size.width
      val h = size.height
      val brandBrush =
        Brush.linearGradient(
          colors = listOf(AnimoraBrandViolet, RoyalViolet),
          start = Offset(0f, 0f),
          end = Offset(w, h),
        )

      // Tilted rounded pill capsule on the upper-left diagonal
      rotate(degrees = -45f, pivot = Offset(w * 0.42f, h * 0.48f)) {
        val pillW = w * 0.78f
        val pillH = h * 0.30f
        drawRoundRect(
          brush = brandBrush,
          topLeft = Offset(w * 0.42f - pillW / 2f, h * 0.48f - pillH / 2f),
          size = Size(pillW, pillH),
          cornerRadius = CornerRadius(pillH / 2f, pillH / 2f),
        )
      }

      // Nested geometric droplet on the lower-right
      val cx = w * 0.72f
      val cy = h * 0.68f
      val r = w * 0.19f
      val dropPath =
        Path().apply {
          moveTo(cx, cy - r * 1.38f)
          cubicTo(
            cx + r * 0.65f,
            cy - r * 0.90f,
            cx + r,
            cy - r * 0.35f,
            cx + r,
            cy + r * 0.05f,
          )
          cubicTo(
            cx + r,
            cy + r * 0.62f,
            cx + r * 0.55f,
            cy + r * 1.05f,
            cx,
            cy + r * 1.05f,
          )
          cubicTo(
            cx - r * 0.55f,
            cy + r * 1.05f,
            cx - r,
            cy + r * 0.62f,
            cx - r,
            cy + r * 0.05f,
          )
          cubicTo(
            cx - r,
            cy - r * 0.35f,
            cx - r * 0.65f,
            cy - r * 0.90f,
            cx,
            cy - r * 1.38f,
          )
          close()
        }
      rotate(degrees = -45f, pivot = Offset(cx, cy)) {
        drawPath(path = dropPath, color = AnimoraBrandViolet)
      }
    }

    if (showWordmark) {
      Text(
        text = "ANIMORA",
        style =
          MaterialTheme.typography.titleLarge.copy(
            fontFamily = OutfitFontFamily,
            fontWeight = FontWeight.Bold,
            letterSpacing = 2.5.sp,
            color = TextPrimary,
          ),
      )
    }
  }
}
