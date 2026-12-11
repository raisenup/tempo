package com.raisen.tempo.data.mapper

import com.raisen.tempo.data.local.entity.SessionSettingsEntity
import com.raisen.tempo.data.local.entity.TaskEntity
import com.raisen.tempo.data.local.entity.TimeSegmentEntity
import com.raisen.tempo.data.repository.PersistedSession
import com.raisen.tempo.domain.model.AppThemeMode
import com.raisen.tempo.domain.model.PlaybackSettings
import com.raisen.tempo.domain.model.PlaybackStatus
import com.raisen.tempo.domain.model.SegmentType
import com.raisen.tempo.domain.model.TaskItem
import com.raisen.tempo.domain.model.TaskStatus
import com.raisen.tempo.domain.model.TempoSessionState
import com.raisen.tempo.domain.model.TimeSegment

object SessionStateMapper {

    fun toDomain(
        taskEntities: List<TaskEntity>,
        segmentEntities: List<TimeSegmentEntity>,
        settingsEntity: SessionSettingsEntity?
    ): PersistedSession {
        val tasks = taskEntities.map { it.toDomain() }
        val segments = segmentEntities.map { it.toDomain() }
        val resolvedThemeMode = settingsEntity?.themeMode
            ?.let { raw -> runCatching { AppThemeMode.valueOf(raw) }.getOrNull() }
            ?: AppThemeMode.DARK
        val settings = PlaybackSettings(
            autoStartNextTrack = settingsEntity?.autoStartNextTrack ?: true,
            themeMode = resolvedThemeMode,
            highContrast = settingsEntity?.highContrast ?: false,
            vinylColorArgb = settingsEntity?.vinylColorArgb
        )
        val lastSelectedCategory = settingsEntity?.lastSelectedCategory
            ?: SessionSettingsEntity.DEFAULT_CATEGORY

        val openSegment = segments.lastOrNull { it.isOpen }
        val (activeTaskId, playbackStatus) = when (openSegment?.type) {
            SegmentType.FOCUS -> openSegment.taskId to PlaybackStatus.PLAYING
            SegmentType.IDLE -> {
                val activeId = tasks.firstOrNull { it.status == TaskStatus.ACTIVE }?.id
                if (activeId != null) {
                    activeId to PlaybackStatus.IDLE
                } else {
                    null to PlaybackStatus.STOPPED
                }
            }

            null -> null to PlaybackStatus.STOPPED
        }

        val sessionState = TempoSessionState(
            tasks = tasks,
            segments = segments,
            activeTaskId = activeTaskId,
            playbackStatus = playbackStatus,
            settings = settings
        )

        return PersistedSession(
            sessionState = sessionState,
            lastSelectedCategory = lastSelectedCategory
        )
    }

    fun TaskEntity.toDomain(): TaskItem = TaskItem(
        id = id,
        title = title,
        category = category,
        expectedDurationMillis = expectedDurationMillis,
        position = position,
        status = TaskStatus.valueOf(status),
        scheduledStartMillis = scheduledStartMillis
    )

    fun TaskItem.toEntity(): TaskEntity = TaskEntity(
        id = id,
        title = title,
        category = category,
        expectedDurationMillis = expectedDurationMillis,
        position = position,
        status = status.name,
        scheduledStartMillis = scheduledStartMillis
    )

    fun TimeSegmentEntity.toDomain(): TimeSegment = TimeSegment(
        id = id,
        type = SegmentType.valueOf(type),
        taskId = taskId,
        startedAtMillis = startedAtMillis,
        endedAtMillis = endedAtMillis
    )

    fun TimeSegment.toEntity(): TimeSegmentEntity = TimeSegmentEntity(
        id = id,
        type = type.name,
        taskId = taskId,
        startedAtMillis = startedAtMillis,
        endedAtMillis = endedAtMillis
    )
}
