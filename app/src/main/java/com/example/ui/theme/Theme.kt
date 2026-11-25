package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.example.data.local.AnimoraThemeMode

private val ObsidianVioletScheme =
  darkColorScheme(
    primary = ElectricBlue,
    onPrimary = ObsidianBlack,
    primaryContainer = DeepViolet,
    onPrimaryContainer = TextPrimary,
    secondary = AnimoraBrandViolet,
    onSecondary = TextPrimary,
    secondaryContainer = SurfaceGlass,
    onSecondaryContainer = TextPrimary,
    tertiary = NeonCyan,
    onTertiary = ObsidianBlack,
    background = ObsidianBlack,
    onBackground = TextPrimary,
    surface = DeepMidnight,
    onSurface = TextPrimary,
    surfaceVariant = ElevatedNight,
    onSurfaceVariant = TextSecondary,
    surfaceContainerLowest = ObsidianBlack,
    surfaceContainerLow = DeepMidnight,
    surfaceContainer = ElevatedNight,
    surfaceContainerHigh = SurfaceGlass,
    surfaceContainerHighest = Color(0xFF25253D),
    outline = SurfaceBorder,
    outlineVariant = Color(0xFF1F1F33),
    error = CrimsonError,
    onError = TextPrimary,
  )

private val MidnightBlueScheme =
  ObsidianVioletScheme.copy(
    primary = ElectricBlue,
    secondary = RoyalViolet,
    background = Color(0xFF070B14),
    surface = Color(0xFF0D1322),
    surfaceVariant = Color(0xFF131C31),
  )

private val AmoledBlackScheme =
  ObsidianVioletScheme.copy(
    primary = AnimoraBrandViolet,
    onPrimary = TextPrimary,
    secondary = ElectricBlue,
    background = PureAmoledBlack,
    surface = Color(0xFF0A0A0F),
    surfaceVariant = Color(0xFF12121A),
  )

val AnimoraShapes =
  Shapes(
    extraSmall = RoundedCornerShape(6.dp),
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(14.dp),
    large = RoundedCornerShape(20.dp),
    extraLarge = RoundedCornerShape(28.dp),
  )

@Composable
fun AnimoraTheme(
  themeMode: AnimoraThemeMode = AnimoraThemeMode.OBSIDIAN_VIOLET,
  content: @Composable () -> Unit,
) {
  val scheme =
    when (themeMode) {
      AnimoraThemeMode.OBSIDIAN_VIOLET -> ObsidianVioletScheme
      AnimoraThemeMode.MIDNIGHT_BLUE -> MidnightBlueScheme
      AnimoraThemeMode.AMOLED_BLACK -> AmoledBlackScheme
    }
  MaterialTheme(
    colorScheme = scheme,
    typography = AnimoraTypography,
    shapes = AnimoraShapes,
    content = content,
  )
}
