package com.example.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.ui.theme.SunsetBorder

data class StatsDonutSegment(
  val label: String,
  val count: Int,
  val color: Color,
)

@Composable
fun StatsDonutChart(
  segments: List<StatsDonutSegment>,
  modifier: Modifier = Modifier,
  chartSize: Dp = 132.dp,
  strokeWidth: Dp = 26.dp,
  emptyRingColor: Color = SunsetBorder,
) {
  val total = segments.sumOf { it.count.coerceAtLeast(0) }
  Canvas(modifier = modifier.size(chartSize)) {
    val strokePx = strokeWidth.toPx()
    val inset = strokePx / 2f
    val arcSize = Size(width = size.width - strokePx, height = size.height - strokePx)
    val topLeft = Offset(inset, inset)

    if (total <= 0) {
      drawArc(
        color = emptyRingColor.copy(alpha = 0.55f),
        startAngle = 0f,
        sweepAngle = 360f,
        useCenter = false,
        topLeft = topLeft,
        size = arcSize,
        style = Stroke(width = strokePx),
      )
      return@Canvas
    }

    val activeSegments = segments.filter { it.count > 0 }
    val gapDegrees = if (activeSegments.size > 1) 2.0f else 0f
    val usableDegrees = 360f - (gapDegrees * activeSegments.size)
    var currentStartAngle = -90f

    activeSegments.forEach { seg ->
      val sweep = ((seg.count.toFloat() / total.toFloat()) * usableDegrees).coerceAtLeast(2f)
      drawArc(
        color = seg.color,
        startAngle = currentStartAngle,
        sweepAngle = sweep,
        useCenter = false,
        topLeft = topLeft,
        size = arcSize,
        style = Stroke(width = strokePx, cap = StrokeCap.Butt),
      )
      currentStartAngle += sweep + gapDegrees
    }
  }
}

fun formatCompactStatCount(count: Int): String {
  val safe = count.coerceAtLeast(0)
  return when {
    safe >= 1_000_000 -> String.format("%.1fM", safe / 1_000_000.0).replace(".0M", "M")
    safe >= 1_000 -> "${safe / 1_000}K"
    else -> safe.toString()
  }
}

fun deterministicCharacterBaseHearts(characterId: Long): Int {
  val mod = (kotlin.math.abs(characterId) % 24L).toInt()
  return (4 + mod) * 1000
}
