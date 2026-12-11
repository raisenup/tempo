package com.raisen.tempo.domain.model

enum class AppThemeMode {
    DARK,
    MIDNIGHT,
    LIGHT
}

object VinylCatalog {
    val paletteColorsArgb: List<Long> = listOf(
        0xFF5EEAD4L, // Teal
        0xFFFB7185L, // Crimson Rose
        0xFFFBBF24L, // Warm Gold
        0xFF60A5FAL, // Cobalt Blue
        0xFFA78BFAL, // Electric Violet
        0xFF34D399L, // Emerald
        0xFFFB923CL, // Sunset Orange
        0xFFF472B6L, // Magenta Pink
        0xFF38BDF8L, // Cyan Sky
        0xFFE2E8F0L  // Classic Ivory
    )
}
