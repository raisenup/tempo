package com.raisen.tempo.data.local

import androidx.room.Dao
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Upsert
import com.raisen.tempo.data.local.entity.CategoryPresetEntity
import com.raisen.tempo.data.local.entity.SessionSettingsEntity
import com.raisen.tempo.data.local.entity.TaskEntity
import com.raisen.tempo.data.local.entity.TimeSegmentEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface TempoDao {

    @Query("SELECT * FROM tasks ORDER BY position ASC")
    fun observeTasks(): Flow<List<TaskEntity>>

    @Query("SELECT * FROM time_segments ORDER BY startedAtMillis ASC, rowid ASC")
    fun observeSegments(): Flow<List<TimeSegmentEntity>>

    @Query("SELECT * FROM session_settings WHERE id = ${SessionSettingsEntity.SINGLETON_ID}")
    fun observeSettings(): Flow<SessionSettingsEntity?>

    @Query("SELECT * FROM category_presets ORDER BY position ASC")
    fun observeCategories(): Flow<List<CategoryPresetEntity>>

    @Query("SELECT * FROM category_presets ORDER BY position ASC")
    suspend fun getCategories(): List<CategoryPresetEntity>

    @Upsert
    suspend fun upsertCategories(categories: List<CategoryPresetEntity>)

    @Query("DELETE FROM category_presets WHERE id = :categoryId")
    suspend fun deleteCategoryById(categoryId: String)

    @Query("UPDATE tasks SET category = :newName WHERE category = :oldName")
    suspend fun renameTasksCategory(oldName: String, newName: String)

    @Query("SELECT * FROM tasks ORDER BY position ASC")
    suspend fun getTasks(): List<TaskEntity>

    @Query("SELECT * FROM time_segments ORDER BY startedAtMillis ASC, rowid ASC")
    suspend fun getSegments(): List<TimeSegmentEntity>

    @Query("SELECT * FROM session_settings WHERE id = ${SessionSettingsEntity.SINGLETON_ID}")
    suspend fun getSettings(): SessionSettingsEntity?

    @Upsert
    suspend fun upsertTasks(tasks: List<TaskEntity>)

    @Upsert
    suspend fun upsertSegments(segments: List<TimeSegmentEntity>)

    @Upsert
    suspend fun upsertSettings(settings: SessionSettingsEntity)

    @Query("DELETE FROM tasks")
    suspend fun clearTasks()

    @Query("DELETE FROM time_segments")
    suspend fun clearSegments()

    @Transaction
    suspend fun saveSessionSnapshot(
        tasks: List<TaskEntity>,
        segments: List<TimeSegmentEntity>,
        settings: SessionSettingsEntity
    ) {
        clearTasks()
        if (tasks.isNotEmpty()) {
            upsertTasks(tasks)
        }
        clearSegments()
        if (segments.isNotEmpty()) {
            upsertSegments(segments)
        }
        upsertSettings(settings)
    }

    @Transaction
    suspend fun updateCategoryAndTasks(
        updatedCategory: CategoryPresetEntity,
        oldName: String,
        updatedSettings: SessionSettingsEntity?
    ) {
        upsertCategories(listOf(updatedCategory))
        if (oldName != updatedCategory.name) {
            renameTasksCategory(oldName = oldName, newName = updatedCategory.name)
        }
        if (updatedSettings != null) {
            upsertSettings(updatedSettings)
        }
    }

    @Transaction
    suspend fun deleteCategoryAndNormalize(
        categoryId: String,
        remainingCategories: List<CategoryPresetEntity>,
        updatedSettings: SessionSettingsEntity?
    ) {
        deleteCategoryById(categoryId)
        if (remainingCategories.isNotEmpty()) {
            upsertCategories(remainingCategories)
        }
        if (updatedSettings != null) {
            upsertSettings(updatedSettings)
        }
    }
}
