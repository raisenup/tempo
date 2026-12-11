package com.raisen.tempo.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import com.raisen.tempo.domain.model.AppThemeMode

@Composable
fun TempoTheme(
    themeMode: AppThemeMode = AppThemeMode.DARK,
    highContrast: Boolean = false,
    content: @Composable () -> Unit
) {
    val palette = tempoColorsFor(themeMode = themeMode, highContrast = highContrast)
    val colorScheme = if (palette.isLight) {
        lightColorScheme(
            primary = palette.focusAccent,
            onPrimary = palette.surface,
            primaryContainer = palette.focusContainer,
            onPrimaryContainer = palette.focusAccent,
            secondary = palette.idleAccent,
            onSecondary = palette.surface,
            secondaryContainer = palette.idleContainer,
            onSecondaryContainer = palette.idleAccent,
            error = palette.lagAccent,
            onError = palette.surface,
            errorContainer = palette.lagContainer,
            onErrorContainer = palette.lagAccent,
            background = palette.bg,
            onBackground = palette.onSurface,
            surface = palette.surface,
            onSurface = palette.onSurface,
            surfaceVariant = palette.surfaceVariant,
            onSurfaceVariant = palette.onSurfaceMuted,
            outline = palette.outline
        )
    } else {
        darkColorScheme(
            primary = palette.focusAccent,
            onPrimary = palette.bg,
            primaryContainer = palette.focusContainer,
            onPrimaryContainer = palette.focusAccent,
            secondary = palette.idleAccent,
            onSecondary = palette.bg,
            secondaryContainer = palette.idleContainer,
            onSecondaryContainer = palette.idleAccent,
            error = palette.lagAccent,
            onError = palette.bg,
            errorContainer = palette.lagContainer,
            onErrorContainer = palette.lagAccent,
            background = palette.bg,
            onBackground = palette.onSurface,
            surface = palette.surface,
            onSurface = palette.onSurface,
            surfaceVariant = palette.surfaceVariant,
            onSurfaceVariant = palette.onSurfaceMuted,
            outline = palette.outline
        )
    }

    CompositionLocalProvider(LocalTempoColors provides palette) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = Typography,
            content = content
        )
    }
}
