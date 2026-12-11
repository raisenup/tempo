package com.raisen.tempo.domain.model

import com.raisen.tempo.domain.engine.DayBounds

enum class PlaybackStatus {
    STOPPED,
    PLAYING,
    IDLE
}

data class PlaybackSettings(
    val autoStartNextTrack: Boolean = true,
    val themeMode: AppThemeMode = AppThemeMode.DARK,
    val highContrast: Boolean = false,
    val vinylColorArgb: Long? = null
)

data class TempoSessionState(
    val tasks: List<TaskItem> = emptyList(),
    val segments: List<TimeSegment> = emptyList(),
    val activeTaskId: String? = null,
    val playbackStatus: PlaybackStatus = PlaybackStatus.STOPPED,
    val settings: PlaybackSettings = PlaybackSettings()
) {
    val activeTask: TaskItem?
        get() = activeTaskId?.let { id -> tasks.firstOrNull { it.id == id } }

    val openSegment: TimeSegment?
        get() = segments.lastOrNull { it.isOpen }

    val orderedTasks: List<TaskItem>
        get() = tasks.sortedBy { it.position }

    val pendingTasks: List<TaskItem>
        get() = orderedTasks.filter { it.status == TaskStatus.PENDING }

    fun pendingTasksInDay(dayBounds: DayBounds?): List<TaskItem> =
        if (dayBounds == null) {
            pendingTasks
        } else {
            pendingTasks.filter { task ->
                val start = task.scheduledStartMillis
                start == null || (start >= dayBounds.startMillis && start < dayBounds.endMillis)
            }
        }
}
