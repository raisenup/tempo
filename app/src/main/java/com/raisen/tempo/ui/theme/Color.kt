package com.raisen.tempo.ui.theme

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import com.raisen.tempo.domain.model.AppThemeMode

@Immutable
data class TempoColors(
    val bg: Color,
    val surface: Color,
    val surfaceVariant: Color,
    val outline: Color,
    val onSurface: Color,
    val onSurfaceMuted: Color,
    val focusAccent: Color,
    val focusContainer: Color,
    val lagAccent: Color,
    val lagContainer: Color,
    val idleAccent: Color,
    val idleContainer: Color,
    val isLight: Boolean,
    val isHighContrast: Boolean
)

val DarkTempoColors = TempoColors(
    bg = Color(0xFF0B0C0E),
    surface = Color(0xFF14161A),
    surfaceVariant = Color(0xFF1C1F26),
    outline = Color(0xFF2A2E37),
    onSurface = Color(0xFFF2F4F7),
    onSurfaceMuted = Color(0xFF9AA2B1),
    focusAccent = Color(0xFF5EEAD4),
    focusContainer = Color(0xFF102A28),
    lagAccent = Color(0xFFFB7185),
    lagContainer = Color(0xFF2D1419),
    idleAccent = Color(0xFFFBBF24),
    idleContainer = Color(0xFF292112),
    isLight = false,
    isHighContrast = false
)

val DarkHighContrastTempoColors = TempoColors(
    bg = Color(0xFF000000),
    surface = Color(0xFF0D0F14),
    surfaceVariant = Color(0xFF1A1E28),
    outline = Color(0xFF6B768A),
    onSurface = Color(0xFFFFFFFF),
    onSurfaceMuted = Color(0xFFD5DCE8),
    focusAccent = Color(0xFF64FFEA),
    focusContainer = Color(0xFF0E3834),
    lagAccent = Color(0xFFFF6B81),
    lagContainer = Color(0xFF42141E),
    idleAccent = Color(0xFFFFD166),
    idleContainer = Color(0xFF3D2E10),
    isLight = false,
    isHighContrast = true
)

val MidnightTempoColors = TempoColors(
    bg = Color(0xFF070B17),
    surface = Color(0xFF0F172A),
    surfaceVariant = Color(0xFF18233C),
    outline = Color(0xFF2B3A5C),
    onSurface = Color(0xFFEEF2FF),
    onSurfaceMuted = Color(0xFF94A3C8),
    focusAccent = Color(0xFF38BDF8),
    focusContainer = Color(0xFF0C253A),
    lagAccent = Color(0xFFFB7185),
    lagContainer = Color(0xFF2E1422),
    idleAccent = Color(0xFFFBBF24),
    idleContainer = Color(0xFF2B2214),
    isLight = false,
    isHighContrast = false
)

val MidnightHighContrastTempoColors = TempoColors(
    bg = Color(0xFF02050E),
    surface = Color(0xFF0A1328),
    surfaceVariant = Color(0xFF172547),
    outline = Color(0xFF6482BD),
    onSurface = Color(0xFFFFFFFF),
    onSurfaceMuted = Color(0xFFD2DEF7),
    focusAccent = Color(0xFF67D4FF),
    focusContainer = Color(0xFF0E3352),
    lagAccent = Color(0xFFFF6B81),
    lagContainer = Color(0xFF441428),
    idleAccent = Color(0xFFFFD166),
    idleContainer = Color(0xFF3D2F10),
    isLight = false,
    isHighContrast = true
)

val LightTempoColors = TempoColors(
    bg = Color(0xFFF4F6FA),
    surface = Color(0xFFFFFFFF),
    surfaceVariant = Color(0xFFE9EEF5),
    outline = Color(0xFFCBD4E1),
    onSurface = Color(0xFF111827),
    onSurfaceMuted = Color(0xFF526075),
    focusAccent = Color(0xFF0D9488),
    focusContainer = Color(0xFFCCFBF1),
    lagAccent = Color(0xFFE11D48),
    lagContainer = Color(0xFFFFE4E6),
    idleAccent = Color(0xFFD97706),
    idleContainer = Color(0xFFFEF3C7),
    isLight = true,
    isHighContrast = false
)

val LightHighContrastTempoColors = TempoColors(
    bg = Color(0xFFFFFFFF),
    surface = Color(0xFFF8FAFC),
    surfaceVariant = Color(0xFFE2E8F0),
    outline = Color(0xFF475569),
    onSurface = Color(0xFF000000),
    onSurfaceMuted = Color(0xFF1E293B),
    focusAccent = Color(0xFF0F766E),
    focusContainer = Color(0xFFB2F5EA),
    lagAccent = Color(0xFFBE123C),
    lagContainer = Color(0xFFFECDD3),
    idleAccent = Color(0xFFB45309),
    idleContainer = Color(0xFFFDE68A),
    isLight = true,
    isHighContrast = true
)

fun tempoColorsFor(
    themeMode: AppThemeMode,
    highContrast: Boolean
): TempoColors = when (themeMode) {
    AppThemeMode.DARK -> if (highContrast) DarkHighContrastTempoColors else DarkTempoColors
    AppThemeMode.MIDNIGHT -> if (highContrast) MidnightHighContrastTempoColors else MidnightTempoColors
    AppThemeMode.LIGHT -> if (highContrast) LightHighContrastTempoColors else LightTempoColors
}

val LocalTempoColors = staticCompositionLocalOf { DarkTempoColors }

val TempoBg: Color
    @Composable @ReadOnlyComposable get() = LocalTempoColors.current.bg

val TempoSurface: Color
    @Composable @ReadOnlyComposable get() = LocalTempoColors.current.surface

val TempoSurfaceVariant: Color
    @Composable @ReadOnlyComposable get() = LocalTempoColors.current.surfaceVariant

val TempoOutline: Color
    @Composable @ReadOnlyComposable get() = LocalTempoColors.current.outline

val TempoOnSurface: Color
    @Composable @ReadOnlyComposable get() = LocalTempoColors.current.onSurface

val TempoOnSurfaceMuted: Color
    @Composable @ReadOnlyComposable get() = LocalTempoColors.current.onSurfaceMuted

val TempoFocusAccent: Color
    @Composable @ReadOnlyComposable get() = LocalTempoColors.current.focusAccent

val TempoFocusContainer: Color
    @Composable @ReadOnlyComposable get() = LocalTempoColors.current.focusContainer

val TempoLagAccent: Color
    @Composable @ReadOnlyComposable get() = LocalTempoColors.current.lagAccent

val TempoLagContainer: Color
    @Composable @ReadOnlyComposable get() = LocalTempoColors.current.lagContainer

val TempoIdleAccent: Color
    @Composable @ReadOnlyComposable get() = LocalTempoColors.current.idleAccent

val TempoIdleContainer: Color
    @Composable @ReadOnlyComposable get() = LocalTempoColors.current.idleContainer
