package com.raisen.tempo.notification

import com.raisen.tempo.domain.engine.TempoEngine
import com.raisen.tempo.domain.model.PlaybackPhase
import com.raisen.tempo.domain.model.TempoSessionState
import com.raisen.tempo.domain.time.TempoClock
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

private class StepClock(var now: Long = 100_000L) : TempoClock {
    override fun nowMillis(): Long = now
    fun advanceMinutes(minutes: Long) {
        now += minutes * 60_000L
    }
}

class PlaybackNotificationFormatterTest {

    @Test
    fun format_returnsNullWhenStopped() {
        val clock = StepClock()
        val engine = TempoEngine(clock = clock)
        val state = engine.addTask(
            state = TempoSessionState(),
            id = "t1",
            title = "Write spec",
            category = "Work",
            expectedDurationMillis = 20 * 60_000L
        )

        val snapshot = engine.activeTrackSnapshot(state, clock.nowMillis())
        assertNull(PlaybackNotificationFormatter.format(snapshot))
    }

    @Test
    fun format_switchesChronometerProgressBadgeAndActionsAcrossFocusLagIdleAndRecoveredFocus() {
        val clock = StepClock()
        var segSeq = 0
        val engine = TempoEngine(clock = clock, segmentIdGenerator = { "seg-${++segSeq}" })

        var state = engine.addTask(
            state = TempoSessionState(),
            id = "t1",
            title = "Deep focus",
            category = "Work",
            expectedDurationMillis = 20 * 60_000L
        )

        val customCategoryColor = 0xFF60A5FAL

        // Focus after 5m -> 15:00 countdown, 25% progress, FOCUS badge, Skip available
        state = engine.play(state)
        clock.advanceMinutes(5)
        val focusContent = PlaybackNotificationFormatter.format(
            snapshot = engine.activeTrackSnapshot(state, clock.nowMillis()),
            resolvedVinylColorArgb = customCategoryColor,
            canSkipTrack = true
        )!!
        assertEquals(PlaybackPhase.FOCUSING, focusContent.phase)
        assertEquals("Deep focus", focusContent.title)
        assertEquals("Work · Plan 20m", focusContent.subtitle)
        assertEquals("FOCUS", focusContent.phaseBadgeLabel)
        assertTrue(focusContent.chronometerIsCountDown)
        assertEquals("%s", focusContent.chronometerFormat)
        assertEquals(15 * 60_000L, focusContent.chronometerOffsetMillis)
        assertEquals(customCategoryColor.toInt(), focusContent.vinylAccentColorArgb)
        assertEquals(250, focusContent.progressCurrent)
        assertEquals(PlaybackNotificationFormatter.PROGRESS_MAX, focusContent.progressMax)
        assertTrue(focusContent.canSkipTrack)
        assertFalse(focusContent.showStopAction)
        assertFalse(focusContent.isPaused)
        assertFalse(focusContent.isLagging)

        // Cross into Lag (+03:00 over plan) -> count-up "+%s" chronometer, LAG badge, full progress bar
        clock.advanceMinutes(18)
        val lagContent = PlaybackNotificationFormatter.format(
            snapshot = engine.activeTrackSnapshot(state, clock.nowMillis()),
            resolvedVinylColorArgb = customCategoryColor,
            canSkipTrack = false
        )!!
        assertEquals(PlaybackPhase.LAGGING, lagContent.phase)
        assertEquals("Work · Plan 20m", lagContent.subtitle)
        assertEquals("LAG", lagContent.phaseBadgeLabel)
        assertFalse(lagContent.chronometerIsCountDown)
        assertEquals("+%s", lagContent.chronometerFormat)
        assertEquals(3 * 60_000L, lagContent.chronometerOffsetMillis)
        assertEquals(PlaybackNotificationFormatter.LAG_ACCENT_ARGB, lagContent.vinylAccentColorArgb)
        assertEquals(PlaybackNotificationFormatter.PROGRESS_MAX, lagContent.progressCurrent)
        assertEquals(PlaybackNotificationFormatter.PROGRESS_MAX, lagContent.progressMax)
        assertFalse(lagContent.canSkipTrack)
        assertFalse(lagContent.showStopAction)
        assertFalse(lagContent.isPaused)
        assertTrue(lagContent.isLagging)

        // Pause while lagging -> "Idle %s" count-up chronometer, PAUSED · LAG badge, contextual Stop action
        state = engine.pause(state)
        clock.advanceMinutes(2)
        val idleContent = PlaybackNotificationFormatter.format(
            snapshot = engine.activeTrackSnapshot(state, clock.nowMillis()),
            resolvedVinylColorArgb = customCategoryColor,
            canSkipTrack = true
        )!!
        assertEquals(PlaybackPhase.IDLE, idleContent.phase)
        assertEquals("In Lag (+03:00) · Work", idleContent.subtitle)
        assertEquals("PAUSED · LAG", idleContent.phaseBadgeLabel)
        assertFalse(idleContent.chronometerIsCountDown)
        assertEquals("Idle %s", idleContent.chronometerFormat)
        assertEquals(2 * 60_000L, idleContent.chronometerOffsetMillis)
        assertEquals(PlaybackNotificationFormatter.IDLE_ACCENT_ARGB, idleContent.vinylAccentColorArgb)
        assertEquals(0, idleContent.progressMax)
        assertEquals(0, idleContent.progressCurrent)
        assertFalse(idleContent.canSkipTrack)
        assertTrue(idleContent.showStopAction)
        assertTrue(idleContent.isPaused)
        assertTrue(idleContent.isLagging)

        // Resume and extend duration to 30m -> returns smoothly to FOCUSING countdown & category color
        state = engine.resume(state)
        state = engine.editTask(
            state = state,
            taskId = "t1",
            title = "Deep focus",
            category = "Work",
            expectedDurationMillis = 30 * 60_000L
        )
        val recoveredContent = PlaybackNotificationFormatter.format(
            snapshot = engine.activeTrackSnapshot(state, clock.nowMillis()),
            resolvedVinylColorArgb = customCategoryColor,
            canSkipTrack = false
        )!!
        assertEquals(PlaybackPhase.FOCUSING, recoveredContent.phase)
        assertEquals("Work · Plan 30m", recoveredContent.subtitle)
        assertEquals("FOCUS", recoveredContent.phaseBadgeLabel)
        assertTrue(recoveredContent.chronometerIsCountDown)
        assertEquals(7 * 60_000L, recoveredContent.chronometerOffsetMillis)
        assertEquals(customCategoryColor.toInt(), recoveredContent.vinylAccentColorArgb)
        assertFalse(recoveredContent.isLagging)
    }

    @Test
    fun format_untitledBlockUsesCategoryAsTitleAndCleanSubtitle() {
        val clock = StepClock()
        val engine = TempoEngine(clock = clock)

        var state = engine.addTask(
            state = TempoSessionState(),
            id = "t1",
            title = "",
            category = "Study",
            expectedDurationMillis = 10 * 60_000L
        )
        state = engine.play(state)

        val focus = PlaybackNotificationFormatter.format(
            engine.activeTrackSnapshot(state, clock.nowMillis())
        )!!
        assertEquals("Study", focus.title)
        assertEquals("Plan 10m", focus.subtitle)
        assertEquals("FOCUS", focus.phaseBadgeLabel)

        clock.advanceMinutes(11)
        val lag = PlaybackNotificationFormatter.format(
            engine.activeTrackSnapshot(state, clock.nowMillis())
        )!!
        assertEquals("Study", lag.title)
        assertEquals("Plan 10m", lag.subtitle)
        assertEquals("LAG", lag.phaseBadgeLabel)

        state = engine.pause(state)
        val idle = PlaybackNotificationFormatter.format(
            engine.activeTrackSnapshot(state, clock.nowMillis())
        )!!
        assertEquals("In Lag (+01:00)", idle.subtitle)
        assertEquals("PAUSED · LAG", idle.phaseBadgeLabel)
    }
}
