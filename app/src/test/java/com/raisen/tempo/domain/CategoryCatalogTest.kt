package com.raisen.tempo.domain

import com.raisen.tempo.domain.model.CategoryCatalog
import com.raisen.tempo.domain.model.CategoryPreset
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class CategoryCatalogTest {

    @Test
    fun isNameTaken_checksCaseInsensitivelyAndRespectsExcludingId() {
        val presets = CategoryCatalog.defaultPresets

        assertTrue(CategoryCatalog.isNameTaken(presets, "work"))
        assertTrue(CategoryCatalog.isNameTaken(presets, "  STUDY  "))
        assertFalse(CategoryCatalog.isNameTaken(presets, "Design"))
        assertFalse(CategoryCatalog.isNameTaken(presets, "   "))
        assertFalse(CategoryCatalog.isNameTaken(presets, "Work", excludingId = "cat-work"))
        assertTrue(CategoryCatalog.isNameTaken(presets, "Study", excludingId = "cat-work"))
    }

    @Test
    fun colorForName_returnsMatchingColorOrNullFallback() {
        val presets = CategoryCatalog.defaultPresets

        assertEquals(0xFF5EEAD4L, CategoryCatalog.colorForName(presets, "Work"))
        assertEquals(0xFF60A5FAL, CategoryCatalog.colorForName(presets, "study"))
        assertNull(CategoryCatalog.colorForName(presets, "DeletedCategory"))
        assertNull(CategoryCatalog.colorForName(presets, ""))
    }

    @Test
    fun categoryPreset_validatesInvariants() {
        assertThrows(IllegalArgumentException::class.java) {
            CategoryPreset(id = "", name = "Work", colorArgb = 0xFF5EEAD4L, position = 0)
        }
        assertThrows(IllegalArgumentException::class.java) {
            CategoryPreset(id = "c1", name = "   ", colorArgb = 0xFF5EEAD4L, position = 0)
        }
        assertThrows(IllegalArgumentException::class.java) {
            CategoryPreset(id = "c1", name = "Work", colorArgb = 0xFF5EEAD4L, position = -1)
        }
    }
}
