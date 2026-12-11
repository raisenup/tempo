package com.raisen.tempo.domain.engine

import com.raisen.tempo.domain.model.ActiveTrackSnapshot
import com.raisen.tempo.domain.model.PlaybackPhase
import com.raisen.tempo.domain.model.PlaybackSettings
import com.raisen.tempo.domain.model.PlaybackStatus
import com.raisen.tempo.domain.model.SegmentType
import com.raisen.tempo.domain.model.SessionMetrics
import com.raisen.tempo.domain.model.TaskItem
import com.raisen.tempo.domain.model.TaskProgress
import com.raisen.tempo.domain.model.TaskStatus
import com.raisen.tempo.domain.model.TaskTimelineSlot
import com.raisen.tempo.domain.model.TempoSessionState
import com.raisen.tempo.domain.model.TimeSegment
import com.raisen.tempo.domain.time.SystemTempoClock
import com.raisen.tempo.domain.time.TempoClock
import java.util.UUID

class TempoEngine(
    private val clock: TempoClock = SystemTempoClock,
    private val segmentIdGenerator: () -> String = { UUID.randomUUID().toString() }
) {
    fun addTask(
        state: TempoSessionState,
        id: String,
        title: String = "",
        category: String = "",
        expectedDurationMillis: Long,
        scheduledStartMillis: Long? = null,
        dayBounds: DayBounds? = null,
        nowMillis: Long = clock.nowMillis()
    ): TempoSessionState {
        require(state.tasks.none { it.id == id }) { "Task with id '$id' already exists" }

        val resolvedStart = if (scheduledStartMillis != null && dayBounds != null) {
            val occupied = DaySchedulePlanner.occupiedIntervalsForDay(
                tasks = state.tasks,
                segments = state.segments,
                dayBounds = dayBounds,
                nowMillis = nowMillis
            )
            DaySchedulePlanner.resolveNonOverlappingStart(
                desiredStartMillis = scheduledStartMillis,
                durationMillis = expectedDurationMillis,
                dayBounds = dayBounds,
                occupied = occupied
            ) ?: return state
        } else {
            scheduledStartMillis
        }

        val nextPosition = (state.tasks.maxOfOrNull { it.position } ?: -1) + 1
        val newTask = TaskItem(
            id = id,
            title = title,
            category = category,
            expectedDurationMillis = expectedDurationMillis,
            position = nextPosition,
            status = TaskStatus.PENDING,
            scheduledStartMillis = resolvedStart
        )
        return state.copy(tasks = normalizeTaskOrder(state.tasks + newTask))
    }

    fun editTask(
        state: TempoSessionState,
        taskId: String,
        title: String,
        category: String,
        expectedDurationMillis: Long,
        scheduledStartMillis: Long? = null,
        keepExistingSchedule: Boolean = true,
        dayBounds: DayBounds? = null,
        nowMillis: Long = clock.nowMillis()
    ): TempoSessionState {
        val existing = state.tasks.firstOrNull { it.id == taskId } ?: return state
        if (existing.status == TaskStatus.COMPLETED) return state

        val resolvedStart = if (existing.status == TaskStatus.ACTIVE) {
            existing.scheduledStartMillis
        } else {
            val desiredStart = if (keepExistingSchedule && scheduledStartMillis == null) {
                existing.scheduledStartMillis
            } else {
                scheduledStartMillis
            }

            if (desiredStart != null && dayBounds != null) {
                val occupied = DaySchedulePlanner.occupiedIntervalsForDay(
                    tasks = state.tasks,
                    segments = state.segments,
                    dayBounds = dayBounds,
                    nowMillis = nowMillis,
                    excludingTaskId = taskId
                )
                DaySchedulePlanner.resolveNonOverlappingStart(
                    desiredStartMillis = desiredStart,
                    durationMillis = expectedDurationMillis,
                    dayBounds = dayBounds,
                    occupied = occupied
                ) ?: return state
            } else {
                desiredStart
            }
        }

        val updatedTask = existing.copy(
            title = title,
            category = category,
            expectedDurationMillis = expectedDurationMillis,
            scheduledStartMillis = resolvedStart
        )
        val updatedTasks = state.tasks.map { task ->
            if (task.id == taskId) updatedTask else task
        }
        return state.copy(tasks = normalizeTaskOrder(updatedTasks))
    }

    fun rescheduleTask(
        state: TempoSessionState,
        taskId: String,
        desiredStartMillis: Long,
        dayBounds: DayBounds,
        nowMillis: Long = clock.nowMillis()
    ): TempoSessionState {
        val existing = state.tasks.firstOrNull { it.id == taskId } ?: return state
        if (existing.status != TaskStatus.PENDING) return state

        val occupied = DaySchedulePlanner.occupiedIntervalsForDay(
            tasks = state.tasks,
            segments = state.segments,
            dayBounds = dayBounds,
            nowMillis = nowMillis,
            excludingTaskId = taskId
        )
        val resolvedStart = DaySchedulePlanner.resolveNonOverlappingStart(
            desiredStartMillis = desiredStartMillis,
            durationMillis = existing.expectedDurationMillis,
            dayBounds = dayBounds,
            occupied = occupied
        ) ?: return state

        if (resolvedStart == existing.scheduledStartMillis) return state

        val updatedTasks = state.tasks.map { task ->
            if (task.id == taskId) task.copy(scheduledStartMillis = resolvedStart) else task
        }
        return state.copy(tasks = normalizeTaskOrder(updatedTasks))
    }

    fun deleteTask(
        state: TempoSessionState,
        taskId: String,
        nowMillis: Long = clock.nowMillis()
    ): TempoSessionState {
        val existing = state.tasks.firstOrNull { it.id == taskId } ?: return state
        if (existing.status == TaskStatus.COMPLETED) return state

        val remainingTasks = state.orderedTasks
            .filterNot { it.id == taskId }
            .mapIndexed { index, task -> task.copy(position = index) }

        if (existing.status == TaskStatus.ACTIVE || state.activeTaskId == taskId) {
            val (closedSegments, _) = closeOpenSegment(state.segments, nowMillis)
            val remainingSegments = closedSegments.filterNot { segment ->
                segment.type == SegmentType.FOCUS && segment.taskId == taskId
            }
            return state.copy(
                tasks = remainingTasks,
                segments = remainingSegments,
                activeTaskId = null,
                playbackStatus = PlaybackStatus.STOPPED
            )
        }

        return state.copy(tasks = remainingTasks)
    }

    fun reorderPendingTasks(
        state: TempoSessionState,
        orderedPendingIds: List<String>
    ): TempoSessionState {
        val pendingById = state.pendingTasks.associateBy { it.id }
        require(orderedPendingIds.size == pendingById.size && orderedPendingIds.toSet() == pendingById.keys) {
            "orderedPendingIds must contain each pending task id exactly once"
        }

        val completedTasks = state.orderedTasks.filter { it.status == TaskStatus.COMPLETED }
        val activeTasks = state.orderedTasks.filter { it.status == TaskStatus.ACTIVE }
        val reorderedPending = orderedPendingIds.map { pendingById.getValue(it) }

        val normalizedTasks = (completedTasks + activeTasks + reorderedPending)
            .mapIndexed { index, task -> task.copy(position = index) }

        return state.copy(tasks = normalizedTasks)
    }

    fun updateSettings(
        state: TempoSessionState,
        settings: PlaybackSettings
    ): TempoSessionState = state.copy(settings = settings)

    fun play(
        state: TempoSessionState,
        nowMillis: Long = clock.nowMillis(),
        todayBounds: DayBounds? = null
    ): TempoSessionState = when (state.playbackStatus) {
        PlaybackStatus.PLAYING -> state
        PlaybackStatus.IDLE -> resume(state, nowMillis)
        PlaybackStatus.STOPPED -> startNextPendingTask(state, nowMillis, todayBounds)
    }

    /**
     * Directly starts a specific [TaskStatus.PENDING] task without marking earlier pending tasks as completed.
     * If another task is currently active (playing or paused), its open segment is closed and it returns
     * to [TaskStatus.PENDING] with its already-recorded focus segments preserved.
     */
    fun playTask(
        state: TempoSessionState,
        taskId: String,
        nowMillis: Long = clock.nowMillis(),
        todayBounds: DayBounds? = null
    ): TempoSessionState {
        val target = state.tasks.firstOrNull { it.id == taskId } ?: return state
        if (target.status != TaskStatus.PENDING) return state
        if (todayBounds != null && !isWithinDayOrUnscheduled(target, todayBounds)) return state

        val (closedSegments, effectiveNow) = closeOpenSegment(state.segments, nowMillis)
        val previousActiveId = state.activeTaskId

        val updatedTasks = state.tasks.map { task ->
            when (task.id) {
                taskId -> task.copy(status = TaskStatus.ACTIVE)
                previousActiveId -> if (task.status == TaskStatus.ACTIVE) {
                    task.copy(status = TaskStatus.PENDING)
                } else {
                    task
                }

                else -> task
            }
        }

        val focusSegment = TimeSegment(
            id = segmentIdGenerator(),
            type = SegmentType.FOCUS,
            taskId = taskId,
            startedAtMillis = effectiveNow,
            endedAtMillis = null
        )

        return state.copy(
            tasks = normalizeTaskOrder(updatedTasks),
            segments = closedSegments + focusSegment,
            activeTaskId = taskId,
            playbackStatus = PlaybackStatus.PLAYING
        )
    }

    fun pause(
        state: TempoSessionState,
        nowMillis: Long = clock.nowMillis()
    ): TempoSessionState {
        if (state.playbackStatus != PlaybackStatus.PLAYING) return state

        val (closedSegments, effectiveNow) = closeOpenSegment(state.segments, nowMillis)
        val idleSegment = TimeSegment(
            id = segmentIdGenerator(),
            type = SegmentType.IDLE,
            taskId = null,
            startedAtMillis = effectiveNow,
            endedAtMillis = null
        )

        return state.copy(
            segments = closedSegments + idleSegment,
            playbackStatus = PlaybackStatus.IDLE
        )
    }

    fun resume(
        state: TempoSessionState,
        nowMillis: Long = clock.nowMillis()
    ): TempoSessionState {
        if (state.playbackStatus != PlaybackStatus.IDLE) return state

        val (closedSegments, effectiveNow) = closeOpenSegment(state.segments, nowMillis)
        val activeId = state.activeTaskId
            ?: return state.copy(
                segments = closedSegments,
                activeTaskId = null,
                playbackStatus = PlaybackStatus.STOPPED
            )

        val focusSegment = TimeSegment(
            id = segmentIdGenerator(),
            type = SegmentType.FOCUS,
            taskId = activeId,
            startedAtMillis = effectiveNow,
            endedAtMillis = null
        )

        return state.copy(
            segments = closedSegments + focusSegment,
            playbackStatus = PlaybackStatus.PLAYING
        )
    }

    /**
     * Performs a full session stop: closes the currently open segment ([SegmentType.FOCUS] or
     * [SegmentType.IDLE]) at [nowMillis], keeps all recorded segments, returns the active task to
     * [TaskStatus.PENDING] (unless already completed), and transitions to [PlaybackStatus.STOPPED].
     */
    fun stopSession(
        state: TempoSessionState,
        nowMillis: Long = clock.nowMillis()
    ): TempoSessionState {
        val hasOpenSegment = state.segments.any { it.isOpen }
        if (state.playbackStatus == PlaybackStatus.STOPPED &&
            state.activeTaskId == null &&
            !hasOpenSegment
        ) {
            return state
        }

        val (closedSegments, _) = closeOpenSegment(state.segments, nowMillis)
        val activeId = state.activeTaskId
        val updatedTasks = state.tasks.map { task ->
            if (task.id == activeId && task.status == TaskStatus.ACTIVE) {
                task.copy(status = TaskStatus.PENDING)
            } else {
                task
            }
        }

        return state.copy(
            tasks = normalizeTaskOrder(updatedTasks),
            segments = closedSegments,
            activeTaskId = null,
            playbackStatus = PlaybackStatus.STOPPED
        )
    }

    /**
     * Automatically stops the session if it has been continuously in [PlaybackStatus.IDLE] for at
     * least [maxIdleMillis] (30 minutes by default). Discards the forgotten open [SegmentType.IDLE]
     * segment so it does not distort daily statistics, returns the active task to
     * [TaskStatus.PENDING] preserving its recorded focus segments, and transitions to
     * [PlaybackStatus.STOPPED]. Returns null when no auto-stop is needed.
     */
    fun autoStopIfIdleExpired(
        state: TempoSessionState,
        nowMillis: Long = clock.nowMillis(),
        maxIdleMillis: Long = DEFAULT_IDLE_AUTO_STOP_MILLIS
    ): TempoSessionState? {
        if (state.playbackStatus != PlaybackStatus.IDLE) return null
        val openIdle = state.segments.lastOrNull { it.isOpen && it.type == SegmentType.IDLE }
            ?: return null
        if (nowMillis - openIdle.startedAtMillis < maxIdleMillis) return null

        val activeId = state.activeTaskId
        val updatedTasks = state.tasks.map { task ->
            if (task.id == activeId && task.status == TaskStatus.ACTIVE) {
                task.copy(status = TaskStatus.PENDING)
            } else {
                task
            }
        }
        val remainingSegments = state.segments.filterNot { it.id == openIdle.id }

        return state.copy(
            tasks = normalizeTaskOrder(updatedTasks),
            segments = remainingSegments,
            activeTaskId = null,
            playbackStatus = PlaybackStatus.STOPPED
        )
    }

    fun nextTrack(
        state: TempoSessionState,
        nowMillis: Long = clock.nowMillis(),
        todayBounds: DayBounds? = null
    ): TempoSessionState {
        val currentActiveId = state.activeTaskId
        if (state.playbackStatus == PlaybackStatus.STOPPED || currentActiveId == null) {
            return state
        }

        val (closedSegments, effectiveNow) = closeOpenSegment(state.segments, nowMillis)
        val completedTasks = state.tasks.map { task ->
            if (task.id == currentActiveId) task.copy(status = TaskStatus.COMPLETED) else task
        }

        val nextPending = completedTasks
            .filter { task ->
                task.status == TaskStatus.PENDING &&
                    (todayBounds == null || isWithinDayOrUnscheduled(task, todayBounds))
            }
            .minByOrNull { it.position }

        if (nextPending == null || !state.settings.autoStartNextTrack) {
            return state.copy(
                tasks = completedTasks,
                segments = closedSegments,
                activeTaskId = null,
                playbackStatus = PlaybackStatus.STOPPED
            )
        }

        val updatedTasks = completedTasks.map { task ->
            if (task.id == nextPending.id) task.copy(status = TaskStatus.ACTIVE) else task
        }
        val nextFocusSegment = TimeSegment(
            id = segmentIdGenerator(),
            type = SegmentType.FOCUS,
            taskId = nextPending.id,
            startedAtMillis = effectiveNow,
            endedAtMillis = null
        )

        return state.copy(
            tasks = updatedTasks,
            segments = closedSegments + nextFocusSegment,
            activeTaskId = nextPending.id,
            playbackStatus = PlaybackStatus.PLAYING
        )
    }

    /**
     * Returns the next unfinished task id in [todayBounds] to switch to without completing the
     * current active task, or null when there is no other unfinished task in the day.
     */
    fun nextSkipTargetId(
        state: TempoSessionState,
        todayBounds: DayBounds? = null
    ): String? {
        val activeId = state.activeTaskId ?: return null
        val unfinishedInDay = state.tasks
            .filter { task ->
                task.status != TaskStatus.COMPLETED &&
                    (todayBounds == null || isWithinDayOrUnscheduled(task, todayBounds))
            }
            .sortedWith(
                compareBy<TaskItem> { it.scheduledStartMillis ?: Long.MAX_VALUE }
                    .thenBy { it.position }
            )
        if (unfinishedInDay.size <= 1) return null
        val activeIndex = unfinishedInDay.indexOfFirst { it.id == activeId }
        if (activeIndex == -1) {
            return unfinishedInDay.firstOrNull { it.id != activeId }?.id
        }
        val nextIndex = (activeIndex + 1) % unfinishedInDay.size
        return unfinishedInDay[nextIndex].id
    }

    /**
     * Skips the currently active block, discarding its recorded [SegmentType.FOCUS] segments so
     * that when it is started again later it begins from scratch, returns it to
     * [TaskStatus.PENDING], and activates the next unfinished block in [todayBounds].
     */
    fun skipTrack(
        state: TempoSessionState,
        nowMillis: Long = clock.nowMillis(),
        todayBounds: DayBounds? = null
    ): TempoSessionState {
        val activeId = state.activeTaskId ?: return state
        val nextTargetId = nextSkipTargetId(state, todayBounds) ?: return state
        val currentActive = state.tasks.firstOrNull { it.id == activeId } ?: return state
        val nextTarget = state.tasks.firstOrNull { it.id == nextTargetId } ?: return state

        val (closedSegments, effectiveNow) = closeOpenSegment(state.segments, nowMillis)
        val segmentsWithoutSkippedFocus = closedSegments.filterNot { segment ->
            segment.type == SegmentType.FOCUS && segment.taskId == activeId
        }

        val updatedTasks = state.tasks.map { task ->
            when (task.id) {
                nextTargetId -> task.copy(status = TaskStatus.ACTIVE)
                activeId -> {
                    val repositioned = if (
                        currentActive.scheduledStartMillis == null &&
                        nextTarget.scheduledStartMillis == null
                    ) {
                        (state.tasks.maxOfOrNull { it.position } ?: 0) + 1
                    } else {
                        task.position
                    }
                    task.copy(status = TaskStatus.PENDING, position = repositioned)
                }

                else -> task
            }
        }

        val nextFocusSegment = TimeSegment(
            id = segmentIdGenerator(),
            type = SegmentType.FOCUS,
            taskId = nextTargetId,
            startedAtMillis = effectiveNow,
            endedAtMillis = null
        )

        return state.copy(
            tasks = normalizeTaskOrder(updatedTasks),
            segments = segmentsWithoutSkippedFocus + nextFocusSegment,
            activeTaskId = nextTargetId,
            playbackStatus = PlaybackStatus.PLAYING
        )
    }

    fun taskProgress(
        state: TempoSessionState,
        taskId: String,
        nowMillis: Long = clock.nowMillis()
    ): TaskProgress {
        val task = requireNotNull(state.tasks.firstOrNull { it.id == taskId }) {
            "Task with id '$taskId' not found"
        }
        return calculateTaskProgress(task, state.segments, nowMillis)
    }

    fun activeTrackSnapshot(
        state: TempoSessionState,
        nowMillis: Long = clock.nowMillis()
    ): ActiveTrackSnapshot {
        val activeTask = state.activeTask
        if (state.playbackStatus == PlaybackStatus.STOPPED || activeTask == null) {
            return ActiveTrackSnapshot(
                phase = PlaybackPhase.STOPPED,
                activeTask = null,
                taskProgress = null,
                currentIdleMillis = 0L
            )
        }

        val progress = calculateTaskProgress(activeTask, state.segments, nowMillis)
        val currentIdleMillis = if (state.playbackStatus == PlaybackStatus.IDLE) {
            state.openSegment
                ?.takeIf { it.type == SegmentType.IDLE }
                ?.durationAt(nowMillis)
                ?: 0L
        } else {
            0L
        }

        val phase = when (state.playbackStatus) {
            PlaybackStatus.STOPPED -> PlaybackPhase.STOPPED
            PlaybackStatus.IDLE -> PlaybackPhase.IDLE
            PlaybackStatus.PLAYING -> if (progress.isLagging) {
                PlaybackPhase.LAGGING
            } else {
                PlaybackPhase.FOCUSING
            }
        }

        return ActiveTrackSnapshot(
            phase = phase,
            activeTask = activeTask,
            taskProgress = progress,
            currentIdleMillis = currentIdleMillis
        )
    }

    fun sessionMetrics(
        state: TempoSessionState,
        nowMillis: Long = clock.nowMillis(),
        dayBounds: DayBounds? = null,
        includeUnscheduled: Boolean = true
    ): SessionMetrics {
        val scopedTasks = if (dayBounds == null) {
            state.tasks
        } else {
            state.tasks.filter { task ->
                isTaskInDay(task, state.segments, dayBounds, includeUnscheduled)
            }
        }
        val scopedTaskIds = scopedTasks.map { it.id }.toSet()
        val scopedSegments = if (dayBounds == null) {
            state.segments
        } else {
            state.segments.filter { segment ->
                when (segment.type) {
                    SegmentType.FOCUS -> segment.taskId in scopedTaskIds
                    SegmentType.IDLE -> segment.startedAtMillis >= dayBounds.startMillis &&
                        segment.startedAtMillis < dayBounds.endMillis
                }
            }
        }

        val progresses = scopedTasks.map { task ->
            calculateTaskProgress(task, scopedSegments, nowMillis)
        }

        val totalPlannedMillis = scopedTasks.sumOf { it.expectedDurationMillis }
        val completedTasks = scopedTasks.filter { it.status == TaskStatus.COMPLETED }
        val completedPlannedMillis = completedTasks.sumOf { it.expectedDurationMillis }
        val totalFocusMillis = scopedSegments
            .filter { it.type == SegmentType.FOCUS }
            .sumOf { it.durationAt(nowMillis) }
        val totalIdleMillis = scopedSegments
            .filter { it.type == SegmentType.IDLE }
            .sumOf { it.durationAt(nowMillis) }
        val totalLagMillis = progresses.sumOf { it.lagMillis }
        val totalLeadMillis = progresses.sumOf { it.leadMillis }

        return SessionMetrics(
            totalPlannedMillis = totalPlannedMillis,
            completedPlannedMillis = completedPlannedMillis,
            totalFocusMillis = totalFocusMillis,
            totalIdleMillis = totalIdleMillis,
            totalLagMillis = totalLagMillis,
            totalLeadMillis = totalLeadMillis,
            completedTasksCount = completedTasks.size,
            totalTasksCount = scopedTasks.size
        )
    }

    fun dayTimelineSlots(
        state: TempoSessionState,
        nowMillis: Long = clock.nowMillis()
    ): Map<String, TaskTimelineSlot> {
        val slots = LinkedHashMap<String, TaskTimelineSlot>(state.tasks.size)
        var fallbackCursor = nowMillis

        state.orderedTasks.forEach { task ->
            val explicitStart = task.scheduledStartMillis
            if (explicitStart != null) {
                val end = explicitStart + task.expectedDurationMillis
                slots[task.id] = TaskTimelineSlot(
                    taskId = task.id,
                    startMillis = explicitStart,
                    endMillis = end,
                    isProjected = false
                )
                fallbackCursor = maxOf(fallbackCursor, end)
                return@forEach
            }

            val taskFocusSegments = state.segments.filter {
                it.type == SegmentType.FOCUS && it.taskId == task.id
            }

            when (task.status) {
                TaskStatus.COMPLETED -> {
                    if (taskFocusSegments.isNotEmpty()) {
                        val start = taskFocusSegments.minOf { it.startedAtMillis }
                        val end = maxOf(start, taskFocusSegments.maxOf { it.endedAtMillis ?: nowMillis })
                        slots[task.id] = TaskTimelineSlot(
                            taskId = task.id,
                            startMillis = start,
                            endMillis = end,
                            isProjected = false
                        )
                    } else {
                        val end = fallbackCursor + task.expectedDurationMillis
                        slots[task.id] = TaskTimelineSlot(
                            taskId = task.id,
                            startMillis = fallbackCursor,
                            endMillis = end,
                            isProjected = true
                        )
                    }
                }

                TaskStatus.ACTIVE -> {
                    val progress = calculateTaskProgress(task, state.segments, nowMillis)
                    val start = taskFocusSegments.minOfOrNull { it.startedAtMillis } ?: nowMillis
                    val end = maxOf(start, nowMillis + progress.remainingMillis)
                    slots[task.id] = TaskTimelineSlot(
                        taskId = task.id,
                        startMillis = start,
                        endMillis = end,
                        isProjected = true
                    )
                    fallbackCursor = maxOf(nowMillis, end)
                }

                TaskStatus.PENDING -> {
                    val start = fallbackCursor
                    val end = start + task.expectedDurationMillis
                    slots[task.id] = TaskTimelineSlot(
                        taskId = task.id,
                        startMillis = start,
                        endMillis = end,
                        isProjected = true
                    )
                    fallbackCursor = end
                }
            }
        }

        return slots
    }

    private fun startNextPendingTask(
        state: TempoSessionState,
        nowMillis: Long,
        todayBounds: DayBounds? = null
    ): TempoSessionState {
        val nextTask = state.pendingTasksInDay(todayBounds).firstOrNull() ?: return state
        val updatedTasks = state.tasks.map { task ->
            if (task.id == nextTask.id) task.copy(status = TaskStatus.ACTIVE) else task
        }
        val focusSegment = TimeSegment(
            id = segmentIdGenerator(),
            type = SegmentType.FOCUS,
            taskId = nextTask.id,
            startedAtMillis = nowMillis,
            endedAtMillis = null
        )
        return state.copy(
            tasks = updatedTasks,
            segments = state.segments + focusSegment,
            activeTaskId = nextTask.id,
            playbackStatus = PlaybackStatus.PLAYING
        )
    }

    private fun isWithinDayOrUnscheduled(task: TaskItem, dayBounds: DayBounds): Boolean {
        val start = task.scheduledStartMillis ?: return true
        return start >= dayBounds.startMillis && start < dayBounds.endMillis
    }

    private fun isTaskInDay(
        task: TaskItem,
        segments: List<TimeSegment>,
        dayBounds: DayBounds,
        includeUnscheduled: Boolean
    ): Boolean {
        val explicitStart = task.scheduledStartMillis
        if (explicitStart != null) {
            return explicitStart >= dayBounds.startMillis && explicitStart < dayBounds.endMillis
        }
        val firstFocusStart = segments
            .filter { it.type == SegmentType.FOCUS && it.taskId == task.id }
            .minOfOrNull { it.startedAtMillis }
        if (firstFocusStart != null) {
            return firstFocusStart >= dayBounds.startMillis && firstFocusStart < dayBounds.endMillis
        }
        return includeUnscheduled
    }

    private fun normalizeTaskOrder(tasks: List<TaskItem>): List<TaskItem> {
        val ordered = tasks.sortedBy { it.position }
        val completed = ordered.filter { it.status == TaskStatus.COMPLETED }
        val active = ordered.filter { it.status == TaskStatus.ACTIVE }
        val pending = ordered
            .filter { it.status == TaskStatus.PENDING }
            .sortedWith(
                compareBy<TaskItem> { it.scheduledStartMillis ?: Long.MAX_VALUE }
                    .thenBy { it.position }
            )
        return (completed + active + pending).mapIndexed { index, task ->
            task.copy(position = index)
        }
    }

    private fun closeOpenSegment(
        segments: List<TimeSegment>,
        nowMillis: Long
    ): Pair<List<TimeSegment>, Long> {
        val openIndex = segments.indexOfLast { it.isOpen }
        if (openIndex == -1) return segments to nowMillis

        val open = segments[openIndex]
        val effectiveEnd = maxOf(open.startedAtMillis, nowMillis)
        val updated = segments.toMutableList().apply {
            this[openIndex] = open.copy(endedAtMillis = effectiveEnd)
        }
        return updated to effectiveEnd
    }

    private fun calculateTaskProgress(
        task: TaskItem,
        segments: List<TimeSegment>,
        nowMillis: Long
    ): TaskProgress {
        val actualFocusMillis = segments
            .filter { it.type == SegmentType.FOCUS && it.taskId == task.id }
            .sumOf { it.durationAt(nowMillis) }

        val remainingMillis = (task.expectedDurationMillis - actualFocusMillis).coerceAtLeast(0L)
        val lagMillis = (actualFocusMillis - task.expectedDurationMillis).coerceAtLeast(0L)
        val leadMillis = if (task.status == TaskStatus.COMPLETED) {
            (task.expectedDurationMillis - actualFocusMillis).coerceAtLeast(0L)
        } else {
            0L
        }

        return TaskProgress(
            taskId = task.id,
            status = task.status,
            expectedDurationMillis = task.expectedDurationMillis,
            actualFocusMillis = actualFocusMillis,
            remainingMillis = remainingMillis,
            lagMillis = lagMillis,
            leadMillis = leadMillis
        )
    }

    companion object {
        const val DEFAULT_IDLE_AUTO_STOP_MILLIS: Long = 30 * 60_000L
    }
}
