package com.example.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable

private val JarvisDarkColorScheme = darkColorScheme(
    primary = ArcCyan,
    onPrimary = ObsidianBlack,
    primaryContainer = ArcCyanDim,
    onPrimaryContainer = TextPrimary,
    secondary = StarkGold,
    onSecondary = ObsidianBlack,
    secondaryContainer = StarkGoldDim,
    onSecondaryContainer = StarkGoldSoft,
    tertiary = EmeraldOnline,
    onTertiary = ObsidianBlack,
    background = ObsidianBlack,
    onBackground = TextPrimary,
    surface = HudSurface,
    onSurface = TextPrimary,
    surfaceVariant = HudSurfaceElevated,
    onSurfaceVariant = TextSecondary,
    outline = HudSurfaceBorder,
    error = AlertCrimson,
    onError = ObsidianBlack
)

@Composable
fun JarvisTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = JarvisDarkColorScheme,
        typography = JarvisTypography,
        content = content
    )
}
