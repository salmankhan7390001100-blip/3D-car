package com.example.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

private val RohiRallyColorScheme = darkColorScheme(
  primary = AmberGauge,
  onPrimary = DuskViolet,
  primaryContainer = RallyRed,
  onPrimaryContainer = Color.White,
  secondary = SunsetGold,
  onSecondary = DuskViolet,
  secondaryContainer = HudSurfaceStrong,
  onSecondaryContainer = OnHud,
  tertiary = WaterCyan,
  onTertiary = DuskViolet,
  background = DuskViolet,
  onBackground = OnHud,
  surface = Color(0xFF1F1435),
  onSurface = OnHud,
  surfaceVariant = Color(0xFF33214D),
  onSurfaceVariant = OnHudMuted,
  error = BrakeRed,
  onError = Color.White,
  outline = HudBorder,
)

@Composable
fun RohiRallyTheme(
  content: @Composable () -> Unit,
) {
  MaterialTheme(
    colorScheme = RohiRallyColorScheme,
    typography = Typography,
    content = content,
  )
}
