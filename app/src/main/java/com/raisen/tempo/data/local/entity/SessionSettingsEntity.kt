package com.raisen.tempo.data.local.entity

import androidx.room.Entity
import androidx.room.PrimaryKey
import com.raisen.tempo.domain.model.AppThemeMode

@Entity(tableName = "session_settings")
data class SessionSettingsEntity(
    @PrimaryKey val id: Int = SINGLETON_ID,
    val autoStartNextTrack: Boolean = true,
    val lastSelectedCategory: String = DEFAULT_CATEGORY,
    val themeMode: String = AppThemeMode.DARK.name,
    val highContrast: Boolean = false,
    val vinylColorArgb: Long? = null
) {
    companion object {
        const val SINGLETON_ID = 1
        const val DEFAULT_CATEGORY = "Work"
    }
}
