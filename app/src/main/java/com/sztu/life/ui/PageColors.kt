package com.sztu.life.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import com.ovolife.app.ui.LocalUiMode
import com.ovolife.app.ui.UiMode
import top.yukonga.miuix.kmp.theme.MiuixTheme

/**
 * Theme colors for feature pages.
 *
 * [pageBackground] is the page surface (what the Scaffold draws), while [surface] and
 * [surfaceHigh] are elevated container tokens for cards and chips. Keeping them separate avoids
 * cards becoming invisible when the page background equals the surface color, which happened in
 * dark mode before.
 */
data class PageColors(
    val pageBackground: Color,
    val surface: Color,
    val surfaceHigh: Color,
    val onBackground: Color,
    val onSurfaceVariant: Color,
    val primary: Color,
    val primaryContainer: Color,
    val onPrimary: Color,
    val onPrimaryContainer: Color,
    val outline: Color,
    val error: Color,
)

@Composable
fun rememberPageColors(): PageColors {
    return when (LocalUiMode.current) {
        UiMode.Material -> {
            val scheme = MaterialTheme.colorScheme
            PageColors(
                pageBackground = scheme.surface,
                surface = scheme.surfaceContainerLow,
                surfaceHigh = scheme.surfaceContainerHigh,
                onBackground = scheme.onSurface,
                onSurfaceVariant = scheme.onSurfaceVariant,
                primary = scheme.primary,
                primaryContainer = scheme.primaryContainer,
                onPrimary = scheme.onPrimary,
                onPrimaryContainer = scheme.onPrimaryContainer,
                outline = scheme.outline,
                error = scheme.error,
            )
        }

        UiMode.Miuix -> {
            val scheme = MiuixTheme.colorScheme
            PageColors(
                pageBackground = scheme.surface,
                surface = scheme.surfaceContainer,
                surfaceHigh = scheme.surfaceContainerHigh,
                onBackground = scheme.onBackground,
                onSurfaceVariant = scheme.onBackgroundVariant,
                primary = scheme.primary,
                primaryContainer = scheme.primaryContainer,
                onPrimary = scheme.onPrimary,
                onPrimaryContainer = scheme.onPrimaryContainer,
                outline = scheme.outline,
                error = scheme.error,
            )
        }
    }
}

