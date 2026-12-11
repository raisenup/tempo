package com.raisen.tempo.domain.model

enum class PlaybackPhase {
    STOPPED,
    FOCUSING,
    LAGGING,
    IDLE
}

data class TaskProgress(
    val taskId: String,
    val status: TaskStatus,
    val expectedDurationMillis: Long,
    val actualFocusMillis: Long,
    val remainingMillis: Long,
    val lagMillis: Long,
    val leadMillis: Long
) {
    val isLagging: Boolean
        get() = lagMillis > 0L

    val hasLead: Boolean
        get() = leadMillis > 0L
}

data class ActiveTrackSnapshot(
    val phase: PlaybackPhase,
    val activeTask: TaskItem?,
    val taskProgress: TaskProgress?,
    val currentIdleMillis: Long
)

data class TaskTimelineSlot(
    val taskId: String,
    val startMillis: Long,
    val endMillis: Long,
    val isProjected: Boolean
)

data class SessionMetrics(
    val totalPlannedMillis: Long,
    val completedPlannedMillis: Long,
    val totalFocusMillis: Long,
    val totalIdleMillis: Long,
    val totalLagMillis: Long,
    val totalLeadMillis: Long,
    val completedTasksCount: Int,
    val totalTasksCount: Int
) {
    val totalTrackedMillis: Long
        get() = totalFocusMillis + totalIdleMillis

    val incompleteTasksCount: Int
        get() = (totalTasksCount - completedTasksCount).coerceAtLeast(0)

    val focusRatio: Float?
        get() = if (totalTrackedMillis > 0L) {
            totalFocusMillis.toFloat() / totalTrackedMillis.toFloat()
        } else {
            null
        }

    val planFactRatio: Float?
        get() = if (totalPlannedMillis > 0L) {
            totalFocusMillis.toFloat() / totalPlannedMillis.toFloat()
        } else {
            null
        }

    val netDeviationMillis: Long
        get() = totalLagMillis - totalLeadMillis
}
