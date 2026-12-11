package com.raisen.tempo.domain

import com.raisen.tempo.domain.engine.DayBounds
import com.raisen.tempo.domain.engine.TempoEngine
import com.raisen.tempo.domain.model.PlaybackPhase
import com.raisen.tempo.domain.model.PlaybackSettings
import com.raisen.tempo.domain.model.PlaybackStatus
import com.raisen.tempo.domain.model.SegmentType
import com.raisen.tempo.domain.model.TaskItem
import com.raisen.tempo.domain.model.TaskStatus
import com.raisen.tempo.domain.model.TempoSessionState
import com.raisen.tempo.domain.model.TimeSegment
import com.raisen.tempo.domain.time.TempoClock
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

private class FakeTempoClock(initialMillis: Long = 1_000_000L) : TempoClock {
    var currentMillis: Long = initialMillis
    override fun nowMillis(): Long = currentMillis
    fun advanceBy(deltaMillis: Long) {
        currentMillis += deltaMillis
    }
}

class TempoEngineTest {

    private lateinit var clock: FakeTempoClock
    private lateinit var engine: TempoEngine
    private var nextSegmentSeq = 0

    @Before
    fun setUp() {
        clock = FakeTempoClock(initialMillis = 1_000_000L)
        nextSegmentSeq = 0
        engine = TempoEngine(
            clock = clock,
            segmentIdGenerator = { "seg-${++nextSegmentSeq}" }
        )
    }

    @Test
    fun play_startsFirstPendingTaskAndOpensFocusSegment() {
        var state = TempoSessionState()
        state = engine.addTask(state, id = "t1", title = "Design domain", category = "Dev", expectedDurationMillis = 25.min)
        state = engine.addTask(state, id = "t2", title = "Write tests", category = "Dev", expectedDurationMillis = 15.min)

        state = engine.play(state)

        assertEquals(PlaybackStatus.PLAYING, state.playbackStatus)
        assertEquals("t1", state.activeTaskId)
        assertEquals(TaskStatus.ACTIVE, state.orderedTasks[0].status)
        assertEquals(TaskStatus.PENDING, state.orderedTasks[1].status)
        assertEquals(1, state.segments.size)
        assertEquals(SegmentType.FOCUS, state.openSegment?.type)
        assertEquals("t1", state.openSegment?.taskId)
        assertEquals(clock.currentMillis, state.openSegment?.startedAtMillis)

        clock.advanceBy(10.min)
        val snapshot = engine.activeTrackSnapshot(state)
        assertEquals(PlaybackPhase.FOCUSING, snapshot.phase)
        assertEquals(10.min, snapshot.taskProgress?.actualFocusMillis)
        assertEquals(15.min, snapshot.taskProgress?.remainingMillis)
        assertEquals(0L, snapshot.taskProgress?.lagMillis)
        assertEquals(0L, snapshot.taskProgress?.leadMillis)
    }

    @Test
    fun pauseAndResume_recordsIdleSeparatelyFromTaskFocus() {
        var state = TempoSessionState()
        state = engine.addTask(state, id = "t1", title = "Deep work", expectedDurationMillis = 20.min)

        state = engine.play(state)
        clock.advanceBy(8.min)

        state = engine.pause(state)
        assertEquals(PlaybackStatus.IDLE, state.playbackStatus)
        assertEquals(SegmentType.IDLE, state.openSegment?.type)
        assertNull(state.openSegment?.taskId)

        // Long pause (30 min) must NOT push the 20-min task into Lag
        clock.advanceBy(30.min)
        val pausedSnapshot = engine.activeTrackSnapshot(state)
        assertEquals(PlaybackPhase.IDLE, pausedSnapshot.phase)
        assertEquals(30.min, pausedSnapshot.currentIdleMillis)
        assertEquals(8.min, pausedSnapshot.taskProgress?.actualFocusMillis)
        assertEquals(12.min, pausedSnapshot.taskProgress?.remainingMillis)
        assertFalse(pausedSnapshot.taskProgress!!.isLagging)

        state = engine.resume(state)
        assertEquals(PlaybackStatus.PLAYING, state.playbackStatus)
        assertEquals(SegmentType.FOCUS, state.openSegment?.type)

        clock.advanceBy(5.min)
        val resumedSnapshot = engine.activeTrackSnapshot(state)
        assertEquals(PlaybackPhase.FOCUSING, resumedSnapshot.phase)
        assertEquals(13.min, resumedSnapshot.taskProgress?.actualFocusMillis)
        assertEquals(7.min, resumedSnapshot.taskProgress?.remainingMillis)
        assertEquals(0L, resumedSnapshot.currentIdleMillis)

        val metrics = engine.sessionMetrics(state)
        assertEquals(13.min, metrics.totalFocusMillis)
        assertEquals(30.min, metrics.totalIdleMillis)
    }

    @Test
    fun automaticLag_worksAfterLargeTimeJumpSimulatingAppRestart() {
        var state = TempoSessionState()
        state = engine.addTask(state, id = "t1", title = "Refactor", expectedDurationMillis = 20.min)

        state = engine.play(state)
        // Simulate process killed & reopened 27 minutes later without any intermediate ticks
        clock.advanceBy(27.min)

        val snapshot = engine.activeTrackSnapshot(state)
        assertEquals(PlaybackPhase.LAGGING, snapshot.phase)
        assertTrue(snapshot.taskProgress!!.isLagging)
        assertEquals(27.min, snapshot.taskProgress!!.actualFocusMillis)
        assertEquals(0L, snapshot.taskProgress!!.remainingMillis)
        assertEquals(7.min, snapshot.taskProgress!!.lagMillis)
        assertEquals(0L, snapshot.taskProgress!!.leadMillis)
    }

    @Test
    fun nextTrack_withAutoStartDefault_completesWithLeadAndStartsNextTask() {
        var state = TempoSessionState()
        state = engine.addTask(state, id = "t1", title = "Task 1", expectedDurationMillis = 20.min)
        state = engine.addTask(state, id = "t2", title = "Task 2", expectedDurationMillis = 15.min)

        state = engine.play(state)
        clock.advanceBy(14.min)

        state = engine.nextTrack(state)

        assertEquals(PlaybackStatus.PLAYING, state.playbackStatus)
        assertEquals("t2", state.activeTaskId)
        assertEquals(TaskStatus.COMPLETED, state.orderedTasks[0].status)
        assertEquals(TaskStatus.ACTIVE, state.orderedTasks[1].status)
        assertEquals("t2", state.openSegment?.taskId)

        val t1Progress = engine.taskProgress(state, "t1")
        assertEquals(14.min, t1Progress.actualFocusMillis)
        assertEquals(6.min, t1Progress.leadMillis)
        assertEquals(0L, t1Progress.lagMillis)
        assertTrue(t1Progress.hasLead)
    }

    @Test
    fun nextTrack_withAutoStartDisabled_waitsForManualPlayWithoutAccumulatingIdle() {
        var state = TempoSessionState(settings = PlaybackSettings(autoStartNextTrack = false))
        state = engine.addTask(state, id = "t1", title = "Task 1", expectedDurationMillis = 10.min)
        state = engine.addTask(state, id = "t2", title = "Task 2", expectedDurationMillis = 15.min)

        state = engine.play(state)
        clock.advanceBy(10.min)

        state = engine.nextTrack(state)

        assertEquals(PlaybackStatus.STOPPED, state.playbackStatus)
        assertNull(state.activeTaskId)
        assertNull(state.openSegment)
        assertEquals(TaskStatus.COMPLETED, state.orderedTasks[0].status)
        assertEquals(TaskStatus.PENDING, state.orderedTasks[1].status)

        // Waiting 20 minutes before manually pressing Play must not count as IDLE
        clock.advanceBy(20.min)
        assertEquals(0L, engine.sessionMetrics(state).totalIdleMillis)
        assertEquals(PlaybackPhase.STOPPED, engine.activeTrackSnapshot(state).phase)

        // Manual Play starts Task 2
        state = engine.play(state)
        assertEquals(PlaybackStatus.PLAYING, state.playbackStatus)
        assertEquals("t2", state.activeTaskId)
        assertEquals(TaskStatus.ACTIVE, state.orderedTasks[1].status)
        assertEquals("t2", state.openSegment?.taskId)
    }

    @Test
    fun nextTrack_onLastTask_stopsSessionAndStopsIdleTracking() {
        var state = TempoSessionState(settings = PlaybackSettings(autoStartNextTrack = true))
        state = engine.addTask(state, id = "t1", title = "Only task", expectedDurationMillis = 15.min)

        state = engine.play(state)
        clock.advanceBy(18.min)

        state = engine.nextTrack(state)

        assertEquals(PlaybackStatus.STOPPED, state.playbackStatus)
        assertNull(state.activeTaskId)
        assertNull(state.openSegment)
        assertEquals(TaskStatus.COMPLETED, state.orderedTasks.single().status)

        // Time passes after queue completion — neither focus nor idle changes
        clock.advanceBy(40.min)
        val metrics = engine.sessionMetrics(state)
        assertEquals(18.min, metrics.totalFocusMillis)
        assertEquals(3.min, metrics.totalLagMillis)
        assertEquals(0L, metrics.totalIdleMillis)
        assertEquals(1, metrics.completedTasksCount)
    }

    @Test
    fun nextTrack_whilePaused_closesIdleAndAdvancesCleanly() {
        var state = TempoSessionState()
        state = engine.addTask(state, id = "t1", title = "Task 1", expectedDurationMillis = 20.min)
        state = engine.addTask(state, id = "t2", title = "Task 2", expectedDurationMillis = 10.min)

        state = engine.play(state)
        clock.advanceBy(12.min)
        state = engine.pause(state)
        clock.advanceBy(5.min)

        state = engine.nextTrack(state)

        assertEquals(PlaybackStatus.PLAYING, state.playbackStatus)
        assertEquals("t2", state.activeTaskId)
        assertEquals(12.min, engine.taskProgress(state, "t1").actualFocusMillis)
        assertEquals(8.min, engine.taskProgress(state, "t1").leadMillis)
        assertEquals(5.min, engine.sessionMetrics(state).totalIdleMillis)
    }

    @Test
    fun reorderPendingTasks_changesNextTrackOrderWithoutAffectingActiveOrCompleted() {
        var state = TempoSessionState()
        state = engine.addTask(state, id = "t1", title = "First", expectedDurationMillis = 10.min)
        state = engine.addTask(state, id = "t2", title = "Second", expectedDurationMillis = 10.min)
        state = engine.addTask(state, id = "t3", title = "Third", expectedDurationMillis = 10.min)

        state = engine.play(state)
        state = engine.reorderPendingTasks(state, listOf("t3", "t2"))

        assertEquals(listOf("t1", "t3", "t2"), state.orderedTasks.map { it.id })
        assertEquals(listOf(0, 1, 2), state.orderedTasks.map { it.position })

        clock.advanceBy(10.min)
        state = engine.nextTrack(state)
        assertEquals("t3", state.activeTaskId)
    }

    @Test
    fun sessionMetrics_aggregatesPlanFocusIdleLagAndLeadAcrossDay() {
        var state = TempoSessionState()
        state = engine.addTask(state, id = "t1", title = "Fast task", expectedDurationMillis = 20.min)
        state = engine.addTask(state, id = "t2", title = "Slow task", expectedDurationMillis = 15.min)
        state = engine.addTask(state, id = "t3", title = "Unstarted", expectedDurationMillis = 10.min)

        // t1: 15m focus -> 5m Lead
        state = engine.play(state)
        clock.advanceBy(15.min)
        state = engine.nextTrack(state)

        // t2: 10m focus + 4m idle + 11m focus = 21m focus -> 6m Lag
        clock.advanceBy(10.min)
        state = engine.pause(state)
        clock.advanceBy(4.min)
        state = engine.play(state) // play() from IDLE acts as resume()
        clock.advanceBy(11.min)

        // Disable auto-start before finishing t2 so t3 remains pending
        state = engine.updateSettings(state, PlaybackSettings(autoStartNextTrack = false))
        state = engine.nextTrack(state)

        val metrics = engine.sessionMetrics(state)
        assertEquals(45.min, metrics.totalPlannedMillis)
        assertEquals(35.min, metrics.completedPlannedMillis)
        assertEquals(36.min, metrics.totalFocusMillis)
        assertEquals(4.min, metrics.totalIdleMillis)
        assertEquals(6.min, metrics.totalLagMillis)
        assertEquals(5.min, metrics.totalLeadMillis)
        assertEquals(2, metrics.completedTasksCount)
        assertEquals(3, metrics.totalTasksCount)
    }

    @Test
    fun idempotentCommandsAndEmptyQueue_doNotMutateState() {
        val empty = TempoSessionState()
        assertEquals(empty, engine.play(empty))
        assertEquals(empty, engine.pause(empty))
        assertEquals(empty, engine.resume(empty))
        assertEquals(empty, engine.nextTrack(empty))

        var state = engine.addTask(empty, id = "t1", title = "Task", expectedDurationMillis = 10.min)
        state = engine.play(state)
        assertEquals(state, engine.play(state))
        assertEquals(state, engine.resume(state))

        state = engine.pause(state)
        assertEquals(state, engine.pause(state))
    }

    @Test
    fun backwardClockJump_clampsDurationToZeroAndPreservesSegmentInvariant() {
        var state = TempoSessionState()
        state = engine.addTask(state, id = "t1", title = "Task", expectedDurationMillis = 10.min)

        state = engine.play(state)
        val startedAt = clock.currentMillis

        // Device clock adjusted 5 minutes backwards
        clock.advanceBy(-5.min)

        val snapshot = engine.activeTrackSnapshot(state)
        assertEquals(0L, snapshot.taskProgress?.actualFocusMillis)
        assertEquals(10.min, snapshot.taskProgress?.remainingMillis)

        state = engine.pause(state)
        val closedFocus = state.segments.first()
        assertEquals(startedAt, closedFocus.endedAtMillis)
        assertEquals(0L, closedFocus.durationAt(clock.currentMillis))
    }

    @Test
    fun modelValidation_rejectsInvalidTaskAndSegmentInvariants() {
        assertThrows(IllegalArgumentException::class.java) {
            TaskItem(id = "t1", title = "Invalid", expectedDurationMillis = 0L, position = 0)
        }
        assertThrows(IllegalArgumentException::class.java) {
            TimeSegment(id = "s1", type = SegmentType.FOCUS, taskId = null, startedAtMillis = 100L)
        }
        assertThrows(IllegalArgumentException::class.java) {
            TimeSegment(id = "s2", type = SegmentType.IDLE, taskId = "t1", startedAtMillis = 100L)
        }
        assertThrows(IllegalArgumentException::class.java) {
            TimeSegment(
                id = "s3",
                type = SegmentType.IDLE,
                taskId = null,
                startedAtMillis = 200L,
                endedAtMillis = 100L
            )
        }
    }

    @Test
    fun editTask_updatesPendingAndActiveRecalculatingLagAndLocksCompleted() {
        var state = TempoSessionState()
        state = engine.addTask(state, id = "t1", title = "First", category = "Work", expectedDurationMillis = 15.min)
        state = engine.addTask(state, id = "t2", title = "Second", category = "Admin", expectedDurationMillis = 10.min)

        // Edit PENDING task
        state = engine.editTask(
            state = state,
            taskId = "t2",
            title = "Second updated",
            category = "Study",
            expectedDurationMillis = 30.min
        )
        val editedPending = state.orderedTasks[1]
        assertEquals("Second updated", editedPending.title)
        assertEquals("Study", editedPending.category)
        assertEquals(30.min, editedPending.expectedDurationMillis)
        assertEquals(1, editedPending.position)

        // Start t1 and run into Lag (18m on 15m plan -> 3m Lag)
        state = engine.play(state)
        clock.advanceBy(18.min)
        assertEquals(PlaybackPhase.LAGGING, engine.activeTrackSnapshot(state).phase)
        assertEquals(3.min, engine.activeTrackSnapshot(state).taskProgress?.lagMillis)

        // Extend active task duration to 25m -> immediately returns to FOCUSING without closing segment
        val openSegmentBefore = state.openSegment
        state = engine.editTask(
            state = state,
            taskId = "t1",
            title = "First extended",
            category = "Personal",
            expectedDurationMillis = 25.min
        )
        val snapshotAfterEdit = engine.activeTrackSnapshot(state)
        assertEquals(openSegmentBefore, state.openSegment)
        assertEquals("First extended", snapshotAfterEdit.activeTask?.title)
        assertEquals("Personal", snapshotAfterEdit.activeTask?.category)
        assertEquals(PlaybackPhase.FOCUSING, snapshotAfterEdit.phase)
        assertEquals(7.min, snapshotAfterEdit.taskProgress?.remainingMillis)
        assertEquals(0L, snapshotAfterEdit.taskProgress?.lagMillis)

        // Complete t1, then verify COMPLETED task cannot be edited
        state = engine.nextTrack(state)
        val stateAfterCompletion = state
        val attemptedEdit = engine.editTask(
            state = stateAfterCompletion,
            taskId = "t1",
            title = "Should not change",
            category = "Health",
            expectedDurationMillis = 5.min
        )
        assertEquals(stateAfterCompletion, attemptedEdit)
    }

    @Test
    fun deleteTask_removesPendingActiveAndLocksCompletedWithConsistentMetrics() {
        var state = TempoSessionState()
        state = engine.addTask(state, id = "t1", title = "Done track", category = "Work", expectedDurationMillis = 15.min)
        state = engine.addTask(state, id = "t2", title = "Active track", category = "Work", expectedDurationMillis = 20.min)
        state = engine.addTask(state, id = "t3", title = "Pending A", category = "Admin", expectedDurationMillis = 10.min)
        state = engine.addTask(state, id = "t4", title = "Pending B", category = "Study", expectedDurationMillis = 10.min)

        // Complete t1 in 10m (5m Lead) -> t2 auto-starts
        state = engine.play(state)
        clock.advanceBy(10.min)
        state = engine.nextTrack(state)

        // Delete pending task t3 -> t4 reindexed, active playback untouched
        state = engine.deleteTask(state, taskId = "t3")
        assertEquals(listOf("t1", "t2", "t4"), state.orderedTasks.map { it.id })
        assertEquals(listOf(0, 1, 2), state.orderedTasks.map { it.position })
        assertEquals("t2", state.activeTaskId)
        assertEquals(PlaybackStatus.PLAYING, state.playbackStatus)

        // Run t2 for 8m focus, pause for 4m idle, then delete active task t2 while paused
        clock.advanceBy(8.min)
        state = engine.pause(state)
        clock.advanceBy(4.min)

        state = engine.deleteTask(state, taskId = "t2")
        assertEquals(PlaybackStatus.STOPPED, state.playbackStatus)
        assertNull(state.activeTaskId)
        assertNull(state.openSegment)
        assertEquals(listOf("t1", "t4"), state.orderedTasks.map { it.id })
        assertEquals(listOf(0, 1), state.orderedTasks.map { it.position })
        assertTrue(state.segments.none { it.type == SegmentType.FOCUS && it.taskId == "t2" })

        val metrics = engine.sessionMetrics(state)
        assertEquals(10.min, metrics.totalFocusMillis)
        assertEquals(4.min, metrics.totalIdleMillis)
        assertEquals(5.min, metrics.totalLeadMillis)
        assertEquals(0L, metrics.totalLagMillis)
        assertEquals(1, metrics.completedTasksCount)
        assertEquals(2, metrics.totalTasksCount)

        // Attempting to delete COMPLETED task t1 is a no-op
        assertEquals(state, engine.deleteTask(state, taskId = "t1"))
    }

    @Test
    fun optionalTitle_allowsCategoryOnlyBlocksAndRejectsBlankTitleAndCategory() {
        var state = TempoSessionState()
        state = engine.addTask(
            state = state,
            id = "t1",
            title = "",
            category = "Study",
            expectedDurationMillis = 25.min
        )
        assertEquals("Study", state.orderedTasks.single().displayTitle)

        assertThrows(IllegalArgumentException::class.java) {
            TaskItem(id = "t2", title = "   ", category = "  ", expectedDurationMillis = 10.min, position = 0)
        }
    }

    @Test
    fun dayTimelineSlots_computesActualAndProjectedSlotsAcrossStatusesAndReorder() {
        val start = clock.currentMillis
        var state = TempoSessionState()
        state = engine.addTask(state, id = "t1", title = "", category = "Work", expectedDurationMillis = 20.min)
        state = engine.addTask(state, id = "t2", title = "Deep study", category = "Study", expectedDurationMillis = 30.min)
        state = engine.addTask(state, id = "t3", title = "", category = "Health", expectedDurationMillis = 15.min)

        // All pending at start: sequential projected slots
        val initialSlots = engine.dayTimelineSlots(state, nowMillis = start)
        assertEquals(start, initialSlots["t1"]?.startMillis)
        assertEquals(start + 20.min, initialSlots["t1"]?.endMillis)
        assertEquals(start + 20.min, initialSlots["t2"]?.startMillis)
        assertEquals(start + 50.min, initialSlots["t2"]?.endMillis)
        assertEquals(start + 50.min, initialSlots["t3"]?.startMillis)
        assertEquals(start + 65.min, initialSlots["t3"]?.endMillis)

        // Complete t1 in 15m (actual 0..15m), t2 auto-starts at 15m and runs 10m (now = 25m, 20m remaining)
        state = engine.play(state)
        clock.advanceBy(15.min)
        state = engine.nextTrack(state)
        clock.advanceBy(10.min)

        val liveNow = clock.currentMillis // start + 25m
        val liveSlots = engine.dayTimelineSlots(state, nowMillis = liveNow)

        assertEquals(false, liveSlots["t1"]?.isProjected)
        assertEquals(start, liveSlots["t1"]?.startMillis)
        assertEquals(start + 15.min, liveSlots["t1"]?.endMillis)

        assertEquals(true, liveSlots["t2"]?.isProjected)
        assertEquals(start + 15.min, liveSlots["t2"]?.startMillis)
        assertEquals(liveNow + 20.min, liveSlots["t2"]?.endMillis) // start + 45m

        assertEquals(true, liveSlots["t3"]?.isProjected)
        assertEquals(liveNow + 20.min, liveSlots["t3"]?.startMillis)
        assertEquals(liveNow + 35.min, liveSlots["t3"]?.endMillis)
    }

    @Test
    fun rescheduleTask_clampsWithoutOverlapAndReordersPendingTasksChronologically() {
        val dayStart = 10_000_000L
        val dayBounds = DayBounds(startMillis = dayStart, endMillis = dayStart + 24 * 60.min)
        var state = TempoSessionState()
        state = engine.addTask(
            state = state,
            id = "t1",
            category = "Work",
            expectedDurationMillis = 60.min,
            scheduledStartMillis = dayStart + 10 * 60.min,
            dayBounds = dayBounds
        )
        state = engine.addTask(
            state = state,
            id = "t2",
            category = "Study",
            expectedDurationMillis = 30.min,
            scheduledStartMillis = dayStart + 12 * 60.min,
            dayBounds = dayBounds
        )

        // Drag t2 up into the top edge of t1 [10:00..11:00] at 09:45 -> clamps flush at 09:30 and moves before t1
        state = engine.rescheduleTask(
            state = state,
            taskId = "t2",
            desiredStartMillis = dayStart + 9 * 60.min + 45.min,
            dayBounds = dayBounds
        )

        assertEquals(listOf("t2", "t1"), state.orderedTasks.map { it.id })
        assertEquals(dayStart + 9 * 60.min + 30.min, state.orderedTasks[0].scheduledStartMillis)
        assertEquals(dayStart + 10 * 60.min, state.orderedTasks[1].scheduledStartMillis)
    }

    @Test
    fun playbackCutoff_withTodayBounds_stopsBeforeTomorrowBlocks() {
        val todayStart = 100_000_000L
        val tomorrowStart = todayStart + 24 * 60.min
        var state = TempoSessionState()
        state = engine.addTask(
            state = state,
            id = "today-1",
            category = "Work",
            expectedDurationMillis = 20.min,
            scheduledStartMillis = todayStart + 10 * 60.min
        )
        state = engine.addTask(
            state = state,
            id = "tomorrow-1",
            category = "Study",
            expectedDurationMillis = 45.min,
            scheduledStartMillis = tomorrowStart + 9 * 60.min
        )

        // Complete today-1 with todayBounds -> must NOT auto-start tomorrow-1
        val todayBounds = DayBounds(startMillis = todayStart, endMillis = tomorrowStart)
        state = engine.play(state, nowMillis = todayStart + 10 * 60.min, todayBounds = todayBounds)
        assertEquals("today-1", state.activeTaskId)
        state = engine.nextTrack(state, nowMillis = todayStart + 10 * 60.min + 15.min, todayBounds = todayBounds)
        assertEquals(PlaybackStatus.STOPPED, state.playbackStatus)
        assertNull(state.activeTaskId)
        assertEquals(TaskStatus.COMPLETED, state.tasks.first { it.id == "today-1" }.status)
        assertEquals(TaskStatus.PENDING, state.tasks.first { it.id == "tomorrow-1" }.status)
    }

    @Test
    fun play_withTodayBounds_ignoresYesterdayAndTomorrowBlocks() {
        val yesterdayStart = 100_000_000L
        val todayStart = yesterdayStart + 24 * 60.min
        val tomorrowStart = todayStart + 24 * 60.min
        val todayBounds = DayBounds(startMillis = todayStart, endMillis = tomorrowStart)

        var state = TempoSessionState()
        state = engine.addTask(
            state = state,
            id = "yesterday-1",
            category = "Admin",
            expectedDurationMillis = 15.min,
            scheduledStartMillis = yesterdayStart + 14 * 60.min
        )
        state = engine.addTask(
            state = state,
            id = "today-1",
            category = "Work",
            expectedDurationMillis = 25.min,
            scheduledStartMillis = todayStart + 10 * 60.min
        )
        state = engine.addTask(
            state = state,
            id = "tomorrow-1",
            category = "Study",
            expectedDurationMillis = 30.min,
            scheduledStartMillis = tomorrowStart + 9 * 60.min
        )

        state = engine.play(state, nowMillis = todayStart + 10 * 60.min, todayBounds = todayBounds)
        assertEquals("today-1", state.activeTaskId)
        assertEquals(TaskStatus.PENDING, state.tasks.first { it.id == "yesterday-1" }.status)
        assertEquals(TaskStatus.PENDING, state.tasks.first { it.id == "tomorrow-1" }.status)
    }

    @Test
    fun playTask_startsSelectedPendingBlockTodayAndRejectsOtherDays() {
        val yesterdayStart = 100_000_000L
        val dayStart = yesterdayStart + 24 * 60.min
        val tomorrowStart = dayStart + 24 * 60.min
        val todayBounds = DayBounds(startMillis = dayStart, endMillis = tomorrowStart)

        var state = TempoSessionState()
        state = engine.addTask(state, id = "past", title = "Past", category = "Admin", expectedDurationMillis = 20.min, scheduledStartMillis = yesterdayStart + 15 * 60.min)
        state = engine.addTask(state, id = "t1", title = "First", category = "Work", expectedDurationMillis = 20.min, scheduledStartMillis = dayStart + 9 * 60.min)
        state = engine.addTask(state, id = "t2", title = "Second", category = "Study", expectedDurationMillis = 20.min, scheduledStartMillis = dayStart + 10 * 60.min)
        state = engine.addTask(state, id = "t3", title = "Third", category = "Health", expectedDurationMillis = 20.min, scheduledStartMillis = dayStart + 11 * 60.min)
        state = engine.addTask(state, id = "future", title = "Future", category = "Work", expectedDurationMillis = 20.min, scheduledStartMillis = tomorrowStart + 9 * 60.min)

        // Attempting to play past or future blocks with todayBounds is ignored
        val afterPastAttempt = engine.playTask(state, taskId = "past", nowMillis = dayStart + 9 * 60.min, todayBounds = todayBounds)
        assertEquals(state, afterPastAttempt)
        val afterFutureAttempt = engine.playTask(state, taskId = "future", nowMillis = dayStart + 9 * 60.min, todayBounds = todayBounds)
        assertEquals(state, afterFutureAttempt)

        // Start t3 directly -> t1 and t2 stay PENDING
        state = engine.playTask(state, taskId = "t3", nowMillis = dayStart + 9 * 60.min, todayBounds = todayBounds)
        assertEquals("t3", state.activeTaskId)
        assertEquals(PlaybackStatus.PLAYING, state.playbackStatus)
        assertEquals(TaskStatus.PENDING, state.tasks.first { it.id == "t1" }.status)
        assertEquals(TaskStatus.PENDING, state.tasks.first { it.id == "t2" }.status)
        assertEquals(TaskStatus.ACTIVE, state.tasks.first { it.id == "t3" }.status)

        // Switch directly to t1 after 6m -> t3 returns to PENDING preserving its 6m focus
        state = engine.playTask(state, taskId = "t1", nowMillis = dayStart + 9 * 60.min + 6.min, todayBounds = todayBounds)
        assertEquals("t1", state.activeTaskId)
        assertEquals(TaskStatus.PENDING, state.tasks.first { it.id == "t3" }.status)
        assertEquals(6.min, engine.taskProgress(state, "t3", nowMillis = dayStart + 9 * 60.min + 6.min).actualFocusMillis)
        assertEquals(0L, engine.taskProgress(state, "t3", nowMillis = dayStart + 9 * 60.min + 6.min).leadMillis)
    }

    @Test
    fun sessionMetrics_withDayBounds_isolatesYesterdayAndTodayWithoutLeakage() {
        val yesterdayStart = 100_000_000L
        val todayStart = yesterdayStart + 24 * 60.min
        val tomorrowStart = todayStart + 24 * 60.min
        val yesterdayBounds = DayBounds(yesterdayStart, todayStart)
        val todayBounds = DayBounds(todayStart, tomorrowStart)

        var state = TempoSessionState(settings = PlaybackSettings(autoStartNextTrack = false))
        state = engine.addTask(state, id = "y-done", category = "Work", expectedDurationMillis = 20.min, scheduledStartMillis = yesterdayStart + 10 * 60.min)
        state = engine.addTask(state, id = "y-missed", category = "Admin", expectedDurationMillis = 15.min, scheduledStartMillis = yesterdayStart + 14 * 60.min)
        state = engine.addTask(state, id = "today-active", category = "Study", expectedDurationMillis = 30.min, scheduledStartMillis = todayStart + 9 * 60.min)

        // Complete y-done on yesterday in 15m (5m lead)
        state = engine.playTask(state, taskId = "y-done", nowMillis = yesterdayStart + 10 * 60.min, todayBounds = yesterdayBounds)
        state = engine.nextTrack(state, nowMillis = yesterdayStart + 10 * 60.min + 15.min, todayBounds = yesterdayBounds)

        // Start today-active on today for 10m and pause for 4m idle
        state = engine.playTask(state, taskId = "today-active", nowMillis = todayStart + 9 * 60.min, todayBounds = todayBounds)
        state = engine.pause(state, nowMillis = todayStart + 9 * 60.min + 10.min)
        val now = todayStart + 9 * 60.min + 14.min

        // Yesterday metrics must NOT include today's active task or open idle segment
        val yesterdayMetrics = engine.sessionMetrics(state, nowMillis = now, dayBounds = yesterdayBounds, includeUnscheduled = false)
        assertEquals(2, yesterdayMetrics.totalTasksCount)
        assertEquals(1, yesterdayMetrics.completedTasksCount)
        assertEquals(35.min, yesterdayMetrics.totalPlannedMillis)
        assertEquals(15.min, yesterdayMetrics.totalFocusMillis)
        assertEquals(0L, yesterdayMetrics.totalIdleMillis)
        assertEquals(5.min, yesterdayMetrics.totalLeadMillis)

        // Today metrics must ONLY include today's task and idle
        val todayMetrics = engine.sessionMetrics(state, nowMillis = now, dayBounds = todayBounds, includeUnscheduled = true)
        assertEquals(1, todayMetrics.totalTasksCount)
        assertEquals(0, todayMetrics.completedTasksCount)
        assertEquals(30.min, todayMetrics.totalPlannedMillis)
        assertEquals(10.min, todayMetrics.totalFocusMillis)
        assertEquals(4.min, todayMetrics.totalIdleMillis)
    }

    @Test
    fun skipTrack_cyclesTodayUnfinishedBlocksWithoutCompletingAndIgnoresOtherDays() {
        val yesterdayStart = 100_000_000L
        val todayStart = yesterdayStart + 24 * 60.min
        val tomorrowStart = todayStart + 24 * 60.min
        val todayBounds = DayBounds(todayStart, tomorrowStart)

        var state = TempoSessionState()
        state = engine.addTask(state, id = "past", category = "Admin", expectedDurationMillis = 15.min, scheduledStartMillis = yesterdayStart + 10 * 60.min)
        state = engine.addTask(state, id = "t1", title = "First", category = "Work", expectedDurationMillis = 20.min, scheduledStartMillis = todayStart + 9 * 60.min)
        state = engine.addTask(state, id = "t2", title = "Second", category = "Study", expectedDurationMillis = 20.min, scheduledStartMillis = todayStart + 10 * 60.min)
        state = engine.addTask(state, id = "t3", title = "Third", category = "Health", expectedDurationMillis = 20.min, scheduledStartMillis = todayStart + 11 * 60.min)
        state = engine.addTask(state, id = "future", category = "Work", expectedDurationMillis = 20.min, scheduledStartMillis = tomorrowStart + 9 * 60.min)

        state = engine.play(state, nowMillis = todayStart + 9 * 60.min, todayBounds = todayBounds)
        assertEquals("t1", state.activeTaskId)
        assertEquals("t2", engine.nextSkipTargetId(state, todayBounds))

        // Skip t1 after 5m -> t1 resets its focus segments to 0 so next launch starts fresh; t2 becomes ACTIVE
        state = engine.skipTrack(state, nowMillis = todayStart + 9 * 60.min + 5.min, todayBounds = todayBounds)
        assertEquals("t2", state.activeTaskId)
        assertEquals(TaskStatus.PENDING, state.tasks.first { it.id == "t1" }.status)
        val resetProgress = engine.taskProgress(state, "t1", nowMillis = todayStart + 9 * 60.min + 5.min)
        assertEquals(0L, resetProgress.actualFocusMillis)
        assertEquals(20.min, resetProgress.remainingMillis)

        // Skip t2 -> t3 becomes ACTIVE
        state = engine.skipTrack(state, nowMillis = todayStart + 9 * 60.min + 8.min, todayBounds = todayBounds)
        assertEquals("t3", state.activeTaskId)

        // Skip t3 -> wraps cleanly back to t1 starting fresh with full 20m remaining (never touching yesterday/tomorrow!)
        val wrapTime = todayStart + 9 * 60.min + 10.min
        state = engine.skipTrack(state, nowMillis = wrapTime, todayBounds = todayBounds)
        assertEquals("t1", state.activeTaskId)
        assertEquals(0L, engine.taskProgress(state, "t1", nowMillis = wrapTime).actualFocusMillis)
        assertEquals(20.min, engine.taskProgress(state, "t1", nowMillis = wrapTime).remainingMillis)
        assertEquals(TaskStatus.PENDING, state.tasks.first { it.id == "past" }.status)
        assertEquals(TaskStatus.PENDING, state.tasks.first { it.id == "future" }.status)
    }

    @Test
    fun stopSession_closesOpenSegmentPreservesFocusAndReturnsTaskToPending() {
        var state = TempoSessionState()
        state = engine.addTask(state, id = "t1", title = "Deep work", category = "Work", expectedDurationMillis = 25.min)

        // Start, work 8m, then manual Full Stop directly from FOCUS
        state = engine.play(state)
        clock.advanceBy(8.min)
        state = engine.stopSession(state)

        assertEquals(PlaybackStatus.STOPPED, state.playbackStatus)
        assertNull(state.activeTaskId)
        assertEquals(TaskStatus.PENDING, state.tasks.single().status)
        assertTrue(state.segments.none { it.isOpen })
        assertEquals(8.min, engine.taskProgress(state, "t1").actualFocusMillis)
        assertEquals(17.min, engine.taskProgress(state, "t1").remainingMillis)

        // Start again -> resumes with 8m already recorded, pause for 3m, then manual Full Stop from IDLE
        state = engine.play(state)
        clock.advanceBy(2.min)
        state = engine.pause(state)
        clock.advanceBy(3.min)
        state = engine.stopSession(state)

        assertEquals(PlaybackStatus.STOPPED, state.playbackStatus)
        assertNull(state.activeTaskId)
        assertEquals(TaskStatus.PENDING, state.tasks.single().status)
        assertTrue(state.segments.none { it.isOpen })
        val metrics = engine.sessionMetrics(state)
        assertEquals(10.min, metrics.totalFocusMillis)
        assertEquals(3.min, metrics.totalIdleMillis)
    }

    @Test
    fun autoStopIfIdleExpired_under30MinReturnsNull_at30MinDiscardsForgottenIdleAndPreservesFocus() {
        var state = TempoSessionState()
        state = engine.addTask(state, id = "t1", title = "Review PR", category = "Work", expectedDurationMillis = 30.min)

        // Work 6m, take an intentional 4m pause, resume for 5m -> 11m focus, 4m closed idle
        state = engine.play(state)
        clock.advanceBy(6.min)
        state = engine.pause(state)
        clock.advanceBy(4.min)
        state = engine.resume(state)
        clock.advanceBy(5.min)

        // Pause again and forget about it
        state = engine.pause(state)
        val forgottenPauseStart = clock.currentMillis

        // At 29m 59s -> must NOT auto-stop yet
        assertNull(
            engine.autoStopIfIdleExpired(
                state = state,
                nowMillis = forgottenPauseStart + TempoEngine.DEFAULT_IDLE_AUTO_STOP_MILLIS - 1_000L
            )
        )

        // At 30m 00s -> auto-stops, discards ONLY the forgotten open IDLE segment, keeps earlier 4m idle & 11m focus
        val stopped = engine.autoStopIfIdleExpired(
            state = state,
            nowMillis = forgottenPauseStart + TempoEngine.DEFAULT_IDLE_AUTO_STOP_MILLIS
        )
        assertTrue(stopped != null)
        assertEquals(PlaybackStatus.STOPPED, stopped!!.playbackStatus)
        assertNull(stopped.activeTaskId)
        assertEquals(TaskStatus.PENDING, stopped.tasks.single().status)
        assertTrue(stopped.segments.none { it.isOpen })

        val metrics = engine.sessionMetrics(stopped, nowMillis = forgottenPauseStart + 45.min)
        assertEquals(11.min, metrics.totalFocusMillis)
        assertEquals(4.min, metrics.totalIdleMillis)
    }

    private val Int.min: Long
        get() = this * 60_000L
}
