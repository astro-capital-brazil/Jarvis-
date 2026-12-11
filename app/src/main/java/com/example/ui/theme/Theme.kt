package com.example.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

private val JarvisDarkColorScheme = darkColorScheme(
    primary = ArcCyan,
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = ArcCyanDim,
    onPrimaryContainer = TextPrimary,
    secondary = ChatGptSendBlue,
    onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = StarkGoldDim,
    onSecondaryContainer = StarkGoldSoft,
    tertiary = EmeraldOnline,
    onTertiary = Color(0xFF04140D),
    background = ChatGptBackground,
    onBackground = TextPrimary,
    surface = ChatGptAiSurface,
    onSurface = TextPrimary,
    surfaceVariant = ChatGptComposerSurface,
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
