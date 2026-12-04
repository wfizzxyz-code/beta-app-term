package com.example.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import com.example.model.GlassThemeConfig

val LocalGlassConfig = staticCompositionLocalOf { GlassThemeConfig() }

@Composable
fun AetherShellTheme(
    glassConfig: GlassThemeConfig = GlassThemeConfig(),
    content: @Composable () -> Unit
) {
    val accent = glassConfig.accentColor
    val secondary = glassConfig.secondaryColor

    val colorScheme = darkColorScheme(
        primary = accent,
        onPrimary = DeepObsidian,
        primaryContainer = accent.copy(alpha = 0.20f),
        onPrimaryContainer = IceWhite,
        secondary = secondary,
        onSecondary = DeepObsidian,
        secondaryContainer = secondary.copy(alpha = 0.22f),
        onSecondaryContainer = IceWhite,
        tertiary = EmeraldGlow,
        background = DeepObsidian,
        onBackground = IceWhite,
        surface = MidnightNavy,
        onSurface = IceWhite,
        surfaceVariant = SlateGlass,
        onSurfaceVariant = MistGrey,
        outline = Color.White.copy(alpha = 0.18f),
        error = CoralAlert,
        onError = DeepObsidian
    )

    CompositionLocalProvider(LocalGlassConfig provides glassConfig) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = AetherTypography,
            content = content
        )
    }
}
