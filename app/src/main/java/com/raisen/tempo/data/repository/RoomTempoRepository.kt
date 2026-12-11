package com.raisen.tempo.data.repository

import com.raisen.tempo.data.local.TempoDao
import com.raisen.tempo.data.local.entity.SessionSettingsEntity
import com.raisen.tempo.data.mapper.CategoryPresetMapper.toDomain
import com.raisen.tempo.data.mapper.CategoryPresetMapper.toEntity
import com.raisen.tempo.data.mapper.SessionStateMapper
import com.raisen.tempo.data.mapper.SessionStateMapper.toEntity
import com.raisen.tempo.domain.model.CategoryCatalog
import com.raisen.tempo.domain.model.CategoryPreset
import com.raisen.tempo.domain.model.TempoSessionState
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

class RoomTempoRepository(
    private val dao: TempoDao
) : TempoRepository {

    private val writeMutex = Mutex()

    override fun observeSession(): Flow<PersistedSession> = combine(
        dao.observeTasks(),
        dao.observeSegments(),
        dao.observeSettings()
    ) { tasks, segments, settings ->
        SessionStateMapper.toDomain(tasks, segments, settings)
    }

    override fun observeCategories(): Flow<List<CategoryPreset>> =
        dao.observeCategories()
            .onStart { ensureDefaultCategoriesSeeded() }
            .map { entities ->
                if (entities.isEmpty()) {
                    CategoryCatalog.defaultPresets
                } else {
                    entities.map { it.toDomain() }
                }
            }

    override suspend fun updateSession(
        updatedCategory: String?,
        transform: (TempoSessionState) -> TempoSessionState
    ) {
        writeMutex.withLock {
            val currentSettings = dao.getSettings()
            val currentPersisted = SessionStateMapper.toDomain(
                taskEntities = dao.getTasks(),
                segmentEntities = dao.getSegments(),
                settingsEntity = currentSettings
            )

            val nextState = transform(currentPersisted.sessionState)
            val nextCategory = updatedCategory ?: currentPersisted.lastSelectedCategory
            val nextSettings = SessionSettingsEntity(
                id = SessionSettingsEntity.SINGLETON_ID,
                autoStartNextTrack = nextState.settings.autoStartNextTrack,
                lastSelectedCategory = nextCategory,
                themeMode = nextState.settings.themeMode.name,
                highContrast = nextState.settings.highContrast,
                vinylColorArgb = nextState.settings.vinylColorArgb
            )

            dao.saveSessionSnapshot(
                tasks = nextState.tasks.map { it.toEntity() },
                segments = nextState.segments.map { it.toEntity() },
                settings = nextSettings
            )
        }
    }

    override suspend fun addCategory(
        id: String,
        name: String,
        colorArgb: Long
    ) {
        writeMutex.withLock {
            ensureDefaultCategoriesSeededLocked()
            val current = dao.getCategories().map { it.toDomain() }
            val cleanName = name.trim()
            if (cleanName.isBlank() || CategoryCatalog.isNameTaken(current, cleanName)) {
                return
            }
            val nextPosition = (current.maxOfOrNull { it.position } ?: -1) + 1
            val created = CategoryPreset(
                id = id,
                name = cleanName,
                colorArgb = colorArgb,
                position = nextPosition
            )
            dao.upsertCategories(listOf(created.toEntity()))
        }
    }

    override suspend fun updateCategory(
        id: String,
        name: String,
        colorArgb: Long
    ) {
        writeMutex.withLock {
            ensureDefaultCategoriesSeededLocked()
            val current = dao.getCategories().map { it.toDomain() }
            val existing = current.firstOrNull { it.id == id } ?: return
            val cleanName = name.trim()
            if (cleanName.isBlank() ||
                CategoryCatalog.isNameTaken(current, cleanName, excludingId = id)
            ) {
                return
            }

            val updated = existing.copy(
                name = cleanName,
                colorArgb = colorArgb
            )
            val currentSettings = dao.getSettings()
            val updatedSettings = if (
                existing.name != cleanName &&
                currentSettings != null &&
                currentSettings.lastSelectedCategory.equals(existing.name, ignoreCase = true)
            ) {
                currentSettings.copy(lastSelectedCategory = cleanName)
            } else {
                null
            }

            dao.updateCategoryAndTasks(
                updatedCategory = updated.toEntity(),
                oldName = existing.name,
                updatedSettings = updatedSettings
            )
        }
    }

    override suspend fun deleteCategory(id: String) {
        writeMutex.withLock {
            ensureDefaultCategoriesSeededLocked()
            val current = dao.getCategories().map { it.toDomain() }
            if (current.size <= 1) return

            val target = current.firstOrNull { it.id == id } ?: return
            val remaining = current
                .filterNot { it.id == id }
                .mapIndexed { index, preset -> preset.copy(position = index) }

            val currentSettings = dao.getSettings()
            val fallbackCategory = remaining.first().name
            val updatedSettings = if (
                currentSettings != null &&
                currentSettings.lastSelectedCategory.equals(target.name, ignoreCase = true)
            ) {
                currentSettings.copy(lastSelectedCategory = fallbackCategory)
            } else {
                null
            }

            dao.deleteCategoryAndNormalize(
                categoryId = id,
                remainingCategories = remaining.map { it.toEntity() },
                updatedSettings = updatedSettings
            )
        }
    }

    private suspend fun ensureDefaultCategoriesSeeded() {
        writeMutex.withLock {
            ensureDefaultCategoriesSeededLocked()
        }
    }

    private suspend fun ensureDefaultCategoriesSeededLocked() {
        if (dao.getCategories().isEmpty()) {
            dao.upsertCategories(CategoryCatalog.defaultPresets.map { it.toEntity() })
        }
    }
}
