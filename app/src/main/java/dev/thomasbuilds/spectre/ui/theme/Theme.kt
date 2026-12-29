package dev.thomasbuilds.spectre.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.sp

internal class StatusColors(val green: Color, val yellow: Color, val orange: Color, val red: Color)

private val DarkStatusColors =
  StatusColors(green = Color(0xFF22C55E), yellow = Color(0xFFEAB308), orange = Color(0xFFF97316), red = Color(0xFFEF4444))

// Dark enough for a contrast of 3:1 on a light background.
private val LightStatusColors =
  StatusColors(green = Color(0xFF039C46), yellow = Color(0xFFAA8103), orange = Color(0xFFDE6301), red = Color(0xFFEF4444))

internal val LocalStatusColors = staticCompositionLocalOf { DarkStatusColors }

private val DarkColors = darkColorScheme(
  primary = Color(0xFFF4F4F4),
  onPrimary = Color.Black,
  primaryContainer = Color(0xFF333333),
  onPrimaryContainer = Color(0xFFF4F4F4),
  inversePrimary = Color(0xFF0A0A0A),
  secondary = Color(0xFFF4F4F4),
  onSecondary = Color.Black,
  secondaryContainer = Color(0xFF333333),
  onSecondaryContainer = Color(0xFFF4F4F4),
  tertiary = Color(0xFFF4F4F4),
  onTertiary = Color.Black,
  tertiaryContainer = Color(0xFF333333),
  onTertiaryContainer = Color(0xFFF4F4F4),
  background = Color(0xFF121212),
  onBackground = Color(0xFFF4F4F4),
  surface = Color(0xFF1F1F1F),
  onSurface = Color(0xFFF4F4F4),
  surfaceVariant = Color(0xFF333333),
  onSurfaceVariant = Color(0xFFAAAAAA),
  surfaceTint = Color.Transparent,
  inverseSurface = Color(0xFFF4F4F4),
  inverseOnSurface = Color(0xFF1F1F1F),
  error = Color(0xFFF05050),
  onError = Color.Black,
  errorContainer = Color(0xFF333333),
  onErrorContainer = Color(0xFFF05050),
  outline = Color(0xFF6C6C6C),
  outlineVariant = Color(0xFF333333),
  scrim = Color.Black,
  surfaceBright = Color(0xFF333333),
  surfaceContainer = Color(0xFF1F1F1F),
  surfaceContainerHigh = Color(0xFF292929),
  surfaceContainerHighest = Color(0xFF333333),
  surfaceContainerLow = Color(0xFF1F1F1F),
  surfaceContainerLowest = Color(0xFF121212),
  surfaceDim = Color(0xFF121212),
  primaryFixed = Color(0xFFF4F4F4),
  primaryFixedDim = Color(0xFFAAAAAA),
  onPrimaryFixed = Color.Black,
  onPrimaryFixedVariant = Color(0xFF333333),
  secondaryFixed = Color(0xFFF4F4F4),
  secondaryFixedDim = Color(0xFFAAAAAA),
  onSecondaryFixed = Color.Black,
  onSecondaryFixedVariant = Color(0xFF333333),
  tertiaryFixed = Color(0xFFF4F4F4),
  tertiaryFixedDim = Color(0xFFAAAAAA),
  onTertiaryFixed = Color.Black,
  onTertiaryFixedVariant = Color(0xFF333333)
)

private val LightColors = lightColorScheme(
  primary = Color(0xFF0A0A0A),
  onPrimary = Color.White,
  primaryContainer = Color(0xFFDADADA),
  onPrimaryContainer = Color(0xFF0A0A0A),
  inversePrimary = Color(0xFFF4F4F4),
  secondary = Color(0xFF0A0A0A),
  onSecondary = Color.White,
  secondaryContainer = Color(0xFFDADADA),
  onSecondaryContainer = Color(0xFF0A0A0A),
  tertiary = Color(0xFF0A0A0A),
  onTertiary = Color.White,
  tertiaryContainer = Color(0xFFDADADA),
  onTertiaryContainer = Color(0xFF0A0A0A),
  background = Color.White,
  onBackground = Color(0xFF0A0A0A),
  surface = Color(0xFFF0F0F0),
  onSurface = Color(0xFF0A0A0A),
  surfaceVariant = Color(0xFFDADADA),
  onSurfaceVariant = Color(0xFF525252),
  surfaceTint = Color.Transparent,
  inverseSurface = Color(0xFF0A0A0A),
  inverseOnSurface = Color(0xFFF0F0F0),
  error = Color(0xFFCF1D29),
  onError = Color.White,
  errorContainer = Color(0xFFDADADA),
  onErrorContainer = Color(0xFFCF1D29),
  outline = Color(0xFF888888),
  outlineVariant = Color(0xFFDADADA),
  scrim = Color.Black,
  surfaceBright = Color.White,
  surfaceContainer = Color(0xFFF0F0F0),
  surfaceContainerHigh = Color(0xFFF0F0F0),
  surfaceContainerHighest = Color(0xFFDADADA),
  surfaceContainerLow = Color(0xFFF0F0F0),
  surfaceContainerLowest = Color.White,
  surfaceDim = Color(0xFFDADADA),
  primaryFixed = Color(0xFF0A0A0A),
  primaryFixedDim = Color(0xFF525252),
  onPrimaryFixed = Color.White,
  onPrimaryFixedVariant = Color(0xFFDADADA),
  secondaryFixed = Color(0xFF0A0A0A),
  secondaryFixedDim = Color(0xFF525252),
  onSecondaryFixed = Color.White,
  onSecondaryFixedVariant = Color(0xFFDADADA),
  tertiaryFixed = Color(0xFF0A0A0A),
  tertiaryFixedDim = Color(0xFF525252),
  onTertiaryFixed = Color.White,
  onTertiaryFixedVariant = Color(0xFFDADADA)
)

private const val DIGITS_OF_EQUAL_WIDTH = "tnum"

private val SpectreTypography = Typography().run {
  copy(
    displayLarge = displayLarge.copy(
      fontSize = 88.sp,
      lineHeight = 88.sp,
      letterSpacing = (-2).sp,
      fontFeatureSettings = DIGITS_OF_EQUAL_WIDTH
    ),
    displayMedium = displayMedium.copy(
      fontSize = 44.sp,
      lineHeight = 44.sp,
      letterSpacing = (-1).sp,
      fontFeatureSettings = DIGITS_OF_EQUAL_WIDTH
    ),
    headlineSmall = headlineSmall.copy(fontFeatureSettings = DIGITS_OF_EQUAL_WIDTH),
    titleLarge = titleLarge.copy(fontWeight = FontWeight.Medium),
    titleMedium = titleMedium.copy(lineHeight = 22.sp, letterSpacing = 0.sp, fontFeatureSettings = DIGITS_OF_EQUAL_WIDTH),
    titleSmall = titleSmall.copy(letterSpacing = 0.sp),
    bodyLarge = bodyLarge.copy(letterSpacing = 0.sp),
    bodyMedium = bodyMedium.copy(letterSpacing = 0.sp),
    bodySmall = bodySmall.copy(fontSize = 13.sp, lineHeight = 17.sp, letterSpacing = 0.1.sp)
  )
}

@Composable
fun SpectreTheme(content: @Composable () -> Unit) {
  val isDark = isSystemInDarkTheme()

  CompositionLocalProvider(
    LocalStatusColors provides if (isDark) DarkStatusColors else LightStatusColors,
    // All text is in English, and a right-to-left layout turns "-41 dBm" into "dBm 41-".
    LocalLayoutDirection provides LayoutDirection.Ltr
  ) {
    MaterialTheme(colorScheme = if (isDark) DarkColors else LightColors, typography = SpectreTypography, content = content)
  }
}
