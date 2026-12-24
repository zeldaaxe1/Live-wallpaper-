package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

private val SolisColorScheme = darkColorScheme(
  primary = SolarGold,
  onPrimary = Color(0xFF1A1405),
  primaryContainer = Color(0x33FFC857),
  onPrimaryContainer = SolarGold,
  secondary = HorizonCyan,
  onSecondary = Color(0xFF061E31),
  secondaryContainer = Color(0x2E7DD3FC),
  onSecondaryContainer = HorizonCyan,
  tertiary = TwilightViolet,
  onTertiary = Color(0xFF160E2E),
  background = SkyMidnightTop,
  onBackground = TextPrimary,
  surface = SkyMidnightMid,
  onSurface = TextPrimary,
  surfaceVariant = GlassDarkFill,
  onSurfaceVariant = TextSecondary,
  outline = GlassDarkBorder,
  outlineVariant = Color(0x1FFFFFFF),
  error = AlertCoral,
  onError = Color(0xFF2B0707),
)

val SolisShapes = Shapes(
  small = RoundedCornerShape(12.dp),
  medium = RoundedCornerShape(18.dp),
  large = RoundedCornerShape(24.dp),
  extraLarge = RoundedCornerShape(28.dp),
)

@Composable
fun SolisTheme(content: @Composable () -> Unit) {
  MaterialTheme(
    colorScheme = SolisColorScheme,
    typography = SolisTypography,
    shapes = SolisShapes,
    content = content,
  )
}
