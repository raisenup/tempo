package com.raisen.tempo.domain.model

data class CategoryPreset(
    val id: String,
    val name: String,
    val colorArgb: Long,
    val position: Int
) {
    init {
        require(id.isNotBlank()) { "Category id must not be blank" }
        require(name.isNotBlank()) { "Category name must not be blank" }
        require(position >= 0) { "Category position must be non-negative" }
    }
}

object CategoryCatalog {
    val paletteColorsArgb: List<Long> = listOf(
        0xFF5EEAD4L, // Teal
        0xFF60A5FAL, // Blue
        0xFFA78BFAL, // Violet
        0xFF34D399L, // Emerald
        0xFFFBBF24L, // Amber
        0xFFFB923CL, // Orange
        0xFFFB7185L, // Rose
        0xFFF472B6L, // Pink
        0xFF38BDF8L, // Sky
        0xFF94A3B8L  // Slate
    )

    val defaultPresets: List<CategoryPreset> = listOf(
        CategoryPreset(id = "cat-work", name = "Work", colorArgb = 0xFF5EEAD4L, position = 0),
        CategoryPreset(id = "cat-study", name = "Study", colorArgb = 0xFF60A5FAL, position = 1),
        CategoryPreset(id = "cat-personal", name = "Personal", colorArgb = 0xFFA78BFAL, position = 2),
        CategoryPreset(id = "cat-health", name = "Health", colorArgb = 0xFF34D399L, position = 3),
        CategoryPreset(id = "cat-admin", name = "Admin", colorArgb = 0xFFFBBF24L, position = 4)
    )

    fun isNameTaken(
        presets: List<CategoryPreset>,
        candidateName: String,
        excludingId: String? = null
    ): Boolean {
        val normalized = candidateName.trim()
        if (normalized.isEmpty()) return false
        return presets.any { preset ->
            preset.id != excludingId && preset.name.equals(normalized, ignoreCase = true)
        }
    }

    fun colorForName(
        presets: List<CategoryPreset>,
        categoryName: String
    ): Long? {
        if (categoryName.isBlank()) return null
        return presets.firstOrNull { it.name.equals(categoryName, ignoreCase = true) }?.colorArgb
    }
}
