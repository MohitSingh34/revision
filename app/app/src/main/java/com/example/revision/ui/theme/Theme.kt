package com.example.revision.ui.theme

import android.app.Activity
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat

private val DarkColorScheme = darkColorScheme(
    primary = WarmLavender,
    onPrimary = Color.White,
    primaryContainer = GitHubSurfaceVariant,
    onPrimaryContainer = GitHubText,
    secondary = GitHubSuccess,
    onSecondary = Color.White,
    tertiary = WarmPeach,
    error = GitHubDanger,
    onError = Color.White,
    background = GitHubBg,
    onBackground = GitHubText,
    surface = GitHubSurface,
    onSurface = GitHubText,
    surfaceVariant = GitHubSurfaceVariant,
    onSurfaceVariant = GitHubTextMuted,
    outline = GitHubBorder
)

private val LightColorScheme = lightColorScheme(
    primary = WarmPlumPrimary,
    onPrimary = Color.White,
    primaryContainer = WarmLavenderPill,
    onPrimaryContainer = WarmPlumPrimary,
    secondary = GitHubSuccess,
    onSecondary = Color.White,
    tertiary = WarmPeach,
    error = GitHubLightDanger,
    onError = Color.White,
    background = WarmCreamBg,
    onBackground = WarmInkText,
    surface = WarmCreamSurface,
    onSurface = WarmInkText,
    surfaceVariant = WarmCreamSurfaceVariant,
    onSurfaceVariant = WarmMutedText,
    outline = WarmCreamBorder
)

@Composable
fun RevisionTheme(
    darkTheme: Boolean = false,
    content: @Composable () -> Unit
) {
    val colorScheme = if (darkTheme) DarkColorScheme else LightColorScheme

    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as? Activity)?.window
            if (window != null) {
                @Suppress("DEPRECATION")
                window.statusBarColor = colorScheme.background.toArgb()
                @Suppress("DEPRECATION")
                window.navigationBarColor = colorScheme.surface.toArgb()
                val controller = WindowCompat.getInsetsController(window, view)
                controller.isAppearanceLightStatusBars = !darkTheme
                controller.isAppearanceLightNavigationBars = !darkTheme
            }
        }
    }

    MaterialTheme(
        colorScheme = colorScheme,
        typography = AppTypography,
        content = content
    )
}
