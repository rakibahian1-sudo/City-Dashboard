package com.example.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable

private val CityDashboardDarkColorScheme =
  darkColorScheme(
    primary = CyanAccent,
    onPrimary = MidnightBg,
    secondary = EmeraldAccent,
    onSecondary = MidnightBg,
    background = MidnightBg,
    onBackground = TextPrimary,
    surface = MidnightSurface,
    onSurface = TextPrimary,
    surfaceVariant = MidnightSurfaceVariant,
    onSurfaceVariant = TextSecondary,
    outline = MidnightBorder,
    error = ErrorCoral,
    onError = MidnightBg,
  )

@Composable
fun CityDashboardTheme(content: @Composable () -> Unit) {
  MaterialTheme(
    colorScheme = CityDashboardDarkColorScheme,
    typography = Typography,
    content = content,
  )
}
