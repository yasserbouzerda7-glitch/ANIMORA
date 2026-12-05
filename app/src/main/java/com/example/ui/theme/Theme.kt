package com.example.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.example.data.local.AnimoraThemeMode

private val SunsetFlamesScheme =
  darkColorScheme(
    primary = SunsetCrimson,
    onPrimary = Color.White,
    primaryContainer = SunsetCrimsonContainer,
    onPrimaryContainer = TextPrimary,
    secondary = SunsetCrimsonBright,
    onSecondary = Color.White,
    secondaryContainer = SunsetCardElevated,
    onSecondaryContainer = TextPrimary,
    tertiary = SunsetAmberPlay,
    onTertiary = Color(0xFF1A0A02),
    background = SunsetCanvas,
    onBackground = TextPrimary,
    surface = SunsetDeepSurface,
    onSurface = TextPrimary,
    surfaceVariant = SunsetCardSurface,
    onSurfaceVariant = SunsetRoseTextSecondary,
    surfaceContainerLowest = Color(0xFF100407),
    surfaceContainerLow = SunsetDeepSurface,
    surfaceContainer = SunsetCardSurface,
    surfaceContainerHigh = SunsetCardElevated,
    surfaceContainerHighest = SunsetSurfaceHighest,
    outline = SunsetBorder,
    outlineVariant = Color(0xFF3B1B26),
    error = Color(0xFFFF3B5C),
    onError = Color.White,
  )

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
    onSurfaceVariant = Color(0xFF94A3B8),
    surfaceContainerLowest = ObsidianBlack,
    surfaceContainerLow = DeepMidnight,
    surfaceContainer = ElevatedNight,
    surfaceContainerHigh = SurfaceGlass,
    surfaceContainerHighest = Color(0xFF25253D),
    outline = SurfaceBorder,
    outlineVariant = Color(0xFF1F1F33),
    error = Color(0xFFEF4444),
    onError = TextPrimary,
  )

private val MidnightBlueScheme =
  ObsidianVioletScheme.copy(
    primary = ElectricBlue,
    secondary = RoyalViolet,
    background = Color(0xFF070B14),
    surface = Color(0xFF0D1322),
    surfaceVariant = Color(0xFF131C31),
    surfaceContainer = Color(0xFF131C31),
    surfaceContainerHigh = Color(0xFF1A2540),
  )

private val AmoledBlackScheme =
  ObsidianVioletScheme.copy(
    primary = SunsetCrimson,
    onPrimary = Color.White,
    secondary = SunsetCrimsonBright,
    background = PureAmoledBlack,
    surface = Color(0xFF0A0608),
    surfaceVariant = Color(0xFF140B0E),
    surfaceContainer = Color(0xFF12080B),
    surfaceContainerHigh = Color(0xFF1D0D12),
    outline = Color(0xFF2D161E),
  )

private val CrispLightScheme =
  lightColorScheme(
    primary = Color(0xFFC81441),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFFFE4EA),
    onPrimaryContainer = Color(0xFF5A091D),
    secondary = ElectricBlueDark,
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFE0F2FE),
    onSecondaryContainer = Color(0xFF0C4A6E),
    tertiary = AmberGold,
    onTertiary = Color.White,
    background = LightCanvas,
    onBackground = LightTextPrimary,
    surface = LightSurface,
    onSurface = LightTextPrimary,
    surfaceVariant = LightSurfaceVariant,
    onSurfaceVariant = LightTextSecondary,
    surfaceContainerLowest = LightCanvas,
    surfaceContainerLow = LightSurface,
    surfaceContainer = LightSurface,
    surfaceContainerHigh = LightSurfaceVariant,
    surfaceContainerHighest = Color(0xFFE2E6F2),
    outline = LightBorder,
    outlineVariant = Color(0xFFE8ECF5),
    error = Color(0xFFDC2626),
    onError = Color.White,
  )

val AnimoraShapes =
  Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(14.dp),
    large = RoundedCornerShape(18.dp),
    extraLarge = RoundedCornerShape(26.dp),
  )

@Composable
fun AnimoraTheme(
  themeMode: AnimoraThemeMode = AnimoraThemeMode.SUNSET_FLAMES,
  content: @Composable () -> Unit,
) {
  val systemDark = isSystemInDarkTheme()
  val scheme =
    when (themeMode) {
      AnimoraThemeMode.SUNSET_FLAMES -> SunsetFlamesScheme
      AnimoraThemeMode.SYSTEM -> if (systemDark) SunsetFlamesScheme else CrispLightScheme
      AnimoraThemeMode.LIGHT -> CrispLightScheme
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
