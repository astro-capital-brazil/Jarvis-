package com.example.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

private val JarvisDarkColorScheme = darkColorScheme(
    primary = ArcCyan,
    onPrimary = Color(0xFF05130E),
    primaryContainer = ArcCyanDim,
    onPrimaryContainer = TextPrimary,
    secondary = StarkGold,
    onSecondary = Color(0xFF06131D),
    secondaryContainer = StarkGoldDim,
    onSecondaryContainer = StarkGoldSoft,
    tertiary = EmeraldOnline,
    onTertiary = Color(0xFF04140D),
    background = ObsidianBlack,
    onBackground = TextPrimary,
    surface = HudSurface,
    onSurface = TextPrimary,
    surfaceVariant = HudSurfaceElevated,
    onSurfaceVariant = TextSecondary,
    outline = HudSurfaceBorder,
    error = AlertCrimson,
    onError = Color(0xFF180404)
)

@Composable
fun JarvisTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = JarvisDarkColorScheme,
        typography = JarvisTypography,
        content = content
    )
}
