package com.raisen.tempo.data.repository

import com.raisen.tempo.data.local.entity.SessionSettingsEntity
import com.raisen.tempo.domain.model.CategoryPreset
import com.raisen.tempo.domain.model.TempoSessionState
import kotlinx.coroutines.flow.Flow

data class PersistedSession(
    val sessionState: TempoSessionState = TempoSessionState(),
    val lastSelectedCategory: String = SessionSettingsEntity.DEFAULT_CATEGORY
)

interface TempoRepository {
    fun observeSession(): Flow<PersistedSession>

    fun observeCategories(): Flow<List<CategoryPreset>>

    suspend fun updateSession(
        updatedCategory: String? = null,
        transform: (TempoSessionState) -> TempoSessionState
    )

    suspend fun addCategory(
        id: String,
        name: String,
        colorArgb: Long
    )

    suspend fun updateCategory(
        id: String,
        name: String,
        colorArgb: Long
    )

    suspend fun deleteCategory(id: String)
}
