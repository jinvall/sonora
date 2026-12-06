package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

private val SonoraDarkColorScheme = darkColorScheme(
  primary = ElectricCyan,
  onPrimary = StudioObsidian,
  primaryContainer = ElectricCyanContainer,
  onPrimaryContainer = ElectricCyan,
  secondary = WarmAmber,
  onSecondary = StudioObsidian,
  secondaryContainer = WarmAmberContainer,
  onSecondaryContainer = WarmAmber,
  tertiary = EmeraldInTune,
  onTertiary = StudioObsidian,
  tertiaryContainer = EmeraldContainer,
  onTertiaryContainer = EmeraldInTune,
  background = StudioObsidian,
  onBackground = TextPrimary,
  surface = StudioPanel,
  onSurface = TextPrimary,
  surfaceVariant = StudioCard,
  onSurfaceVariant = TextSecondary,
  surfaceContainerHigh = StudioCardElevated,
  outline = StudioOutline,
  error = CoralAlert,
  onError = Color.White,
  errorContainer = CoralContainer,
  onErrorContainer = CoralAlert,
)

private val SonoraLightColorScheme = lightColorScheme(
  primary = LightPrimary,
  onPrimary = Color.White,
  secondary = LightSecondary,
  onSecondary = Color.White,
  tertiary = Color(0xFF006D4C),
  background = LightBackground,
  onBackground = Color(0xFF0E1726),
  surface = LightSurface,
  onSurface = Color(0xFF0E1726),
  surfaceVariant = LightSurfaceVariant,
  onSurfaceVariant = Color(0xFF3E5068),
)

val SonoraShapes = Shapes(
  small = RoundedCornerShape(10.dp),
  medium = RoundedCornerShape(16.dp),
  large = RoundedCornerShape(22.dp),
)

@Composable
fun SonoraTheme(
  darkTheme: Boolean = true, // Pro-audio dark studio aesthetic by default
  content: @Composable () -> Unit,
) {
  val colorScheme = if (darkTheme) SonoraDarkColorScheme else SonoraLightColorScheme
  MaterialTheme(
    colorScheme = colorScheme,
    typography = SonoraTypography,
    shapes = SonoraShapes,
    content = content,
  )
}
