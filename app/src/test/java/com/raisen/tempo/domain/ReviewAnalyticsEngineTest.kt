package com.raisen.tempo.domain

import com.raisen.tempo.domain.engine.DayBounds
import com.raisen.tempo.domain.engine.ReviewAnalyticsEngine
import com.raisen.tempo.domain.engine.TempoEngine
import com.raisen.tempo.domain.model.DayBucketSpec
import com.raisen.tempo.domain.model.PlaybackSettings
import com.raisen.tempo.domain.model.ReviewPeriod
import com.raisen.tempo.domain.model.RhythmStatus
import com.raisen.tempo.domain.model.TempoSessionState
import com.raisen.tempo.domain.time.TempoClock
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

private class AnalyticsTestClock(var now: Long = 100_000_000L) : TempoClock {
    override fun nowMillis(): Long = now
}

class ReviewAnalyticsEngineTest {

    private val Int.min: Long get() = this * 60_000L
    private val Int.hour: Long get() = this * 60 * 60_000L

    @Test
    fun analyzePeriod_day_computesPlanVsFactBoxesProportionsAndCategories() {
        val dayStart = 100_000_000L
        val dayEnd = dayStart + 24.hour
        val dayBounds = DayBounds(dayStart, dayEnd)
        val clock = AnalyticsTestClock(dayStart + 9.hour)
        var segSeq = 0
        val engine = TempoEngine(clock = clock, segmentIdGenerator = { "seg-${++segSeq}" })
        val analyticsEngine = ReviewAnalyticsEngine(engine)

        var state = TempoSessionState(settings = PlaybackSettings(autoStartNextTrack = false))
        // Block 1: Plan 20m, Fact 30m -> +10m Lag (planMarker = 20/30, focusWithin = 20/30, lagOverflow = 10/30)
        state = engine.addTask(state, id = "b1", title = "API work", category = "Work", expectedDurationMillis = 20.min, scheduledStartMillis = dayStart + 9.hour)
        // Block 2: Plan 20m, Fact 15m -> -5m Lead (planMarker = 1.0, focusWithin = 15/20, lagOverflow = 0)
        state = engine.addTask(state, id = "b2", title = "Read paper", category = "Study", expectedDurationMillis = 20.min, scheduledStartMillis = dayStart + 11.hour)
        // Block 3: Plan 15m, Pending (0m focus)
        state = engine.addTask(state, id = "b3", title = "Inbox", category = "Admin", expectedDurationMillis = 15.min, scheduledStartMillis = dayStart + 14.hour)

        // Execute b1 for 30m with 5m idle in the middle
        state = engine.playTask(state, "b1", nowMillis = dayStart + 9.hour, todayBounds = dayBounds)
        state = engine.pause(state, nowMillis = dayStart + 9.hour + 10.min)
        state = engine.resume(state, nowMillis = dayStart + 9.hour + 15.min)
        state = engine.nextTrack(state, nowMillis = dayStart + 9.hour + 35.min, todayBounds = dayBounds)

        // Execute b2 for 15m -> 5m Lead
        state = engine.playTask(state, "b2", nowMillis = dayStart + 11.hour, todayBounds = dayBounds)
        state = engine.nextTrack(state, nowMillis = dayStart + 11.hour + 15.min, todayBounds = dayBounds)

        val result = analyticsEngine.analyzePeriod(
            state = state,
            period = ReviewPeriod.DAY,
            daySpecs = listOf(DayBucketSpec(epochDay = 20_000L, bounds = dayBounds, includeUnscheduled = true)),
            nowMillis = dayStart + 18.hour
        )

        // Net deviation = 10m lag - 5m lead = +5m -> LAG
        assertEquals(RhythmStatus.LAG, result.rhythmStatus)
        assertEquals(45.min, result.metrics.totalFocusMillis)
        assertEquals(5.min, result.metrics.totalIdleMillis)
        assertEquals(10.min, result.metrics.totalLagMillis)
        assertEquals(5.min, result.metrics.totalLeadMillis)

        // Proportions: total tracked = 45m focus + 5m idle = 50m
        // onPlanFocus = 35m (0.70), lag = 10m (0.20), idle = 5m (0.10) -> sum = 1.00
        assertTrue(result.proportions.hasTrackedTime)
        assertEquals(0.70f, result.proportions.onPlanFocusFraction, 0.001f)
        assertEquals(0.20f, result.proportions.lagFraction, 0.001f)
        assertEquals(0.10f, result.proportions.idleFraction, 0.001f)

        // Plan vs Fact boxes
        assertEquals(3, result.dayPlanVsFactBlocks.size)
        val lagBox = result.dayPlanVsFactBlocks[0]
        assertEquals("b1", lagBox.taskId)
        assertEquals(2f / 3f, lagBox.planMarkerFraction, 0.001f)
        assertEquals(2f / 3f, lagBox.focusWithinPlanFraction, 0.001f)
        assertEquals(1f / 3f, lagBox.lagOverflowFraction, 0.001f)

        val leadBox = result.dayPlanVsFactBlocks[1]
        assertEquals("b2", leadBox.taskId)
        assertEquals(1f, leadBox.planMarkerFraction, 0.001f)
        assertEquals(0.75f, leadBox.focusWithinPlanFraction, 0.001f)
        assertEquals(0f, leadBox.lagOverflowFraction, 0.001f)

        val pendingBox = result.dayPlanVsFactBlocks[2]
        assertEquals("b3", pendingBox.taskId)
        assertEquals(1f, pendingBox.planMarkerFraction, 0.001f)
        assertEquals(0f, pendingBox.focusWithinPlanFraction, 0.001f)

        // Category breakdown sorted by focusMillis desc: Work (30m), Study (15m), Admin (0m)
        assertEquals(listOf("Work", "Study", "Admin"), result.categoryBreakdown.map { it.category })
        assertEquals(30f / 45f, result.categoryBreakdown[0].shareFraction, 0.001f)
        assertEquals(15f / 45f, result.categoryBreakdown[1].shareFraction, 0.001f)
        assertEquals(0f, result.categoryBreakdown[2].shareFraction, 0.001f)
    }

    @Test
    fun analyzePeriod_weekAndMonth_normalizeBarsAndHeatmapLevelsAcrossDays() {
        val baseDayStart = 200_000_000L
        val clock = AnalyticsTestClock(baseDayStart)
        var segSeq = 0
        val engine = TempoEngine(clock = clock, segmentIdGenerator = { "seg-${++segSeq}" })
        val analyticsEngine = ReviewAnalyticsEngine(engine)

        var state = TempoSessionState(settings = PlaybackSettings(autoStartNextTrack = false))
        // Day 0: 60m focus (on beat)
        val day0Bounds = DayBounds(baseDayStart, baseDayStart + 24.hour)
        state = engine.addTask(state, id = "d0", category = "Work", expectedDurationMillis = 60.min, scheduledStartMillis = baseDayStart + 9.hour)
        state = engine.playTask(state, "d0", nowMillis = baseDayStart + 9.hour, todayBounds = day0Bounds)
        state = engine.nextTrack(state, nowMillis = baseDayStart + 10.hour, todayBounds = day0Bounds)

        // Day 2: 30m focus (50% of peak day, 20m planned + 10m lag)
        val day2Start = baseDayStart + 2 * 24.hour
        val day2Bounds = DayBounds(day2Start, day2Start + 24.hour)
        state = engine.addTask(state, id = "d2", category = "Study", expectedDurationMillis = 20.min, scheduledStartMillis = day2Start + 10.hour)
        state = engine.playTask(state, "d2", nowMillis = day2Start + 10.hour, todayBounds = day2Bounds)
        state = engine.nextTrack(state, nowMillis = day2Start + 10.hour + 30.min, todayBounds = day2Bounds)

        val specs = (0 until 7).map { offset ->
            val start = baseDayStart + offset * 24.hour
            DayBucketSpec(
                epochDay = 20_000L + offset,
                bounds = DayBounds(start, start + 24.hour)
            )
        }

        val weekResult = analyticsEngine.analyzePeriod(
            state = state,
            period = ReviewPeriod.WEEK,
            daySpecs = specs,
            nowMillis = baseDayStart + 6 * 24.hour + 12.hour
        )

        assertEquals(7, weekResult.dayBuckets.size)
        assertTrue(weekResult.dayPlanVsFactBlocks.isEmpty())
        assertEquals(90.min, weekResult.metrics.totalFocusMillis)
        assertEquals(1f, weekResult.dayBuckets[0].barHeightFraction, 0.001f)
        assertEquals(4, weekResult.dayBuckets[0].intensityLevel)
        assertEquals(0f, weekResult.dayBuckets[1].barHeightFraction, 0.001f)
        assertEquals(0, weekResult.dayBuckets[1].intensityLevel)
        assertEquals(0.5f, weekResult.dayBuckets[2].barHeightFraction, 0.001f)
        assertEquals(1f / 3f, weekResult.dayBuckets[2].lagPortionOfBar, 0.001f)
        assertEquals(3, weekResult.dayBuckets[2].intensityLevel)

        // Empty week returns NO_DATA
        val emptyResult = analyticsEngine.analyzePeriod(
            state = TempoSessionState(),
            period = ReviewPeriod.MONTH,
            daySpecs = specs,
            nowMillis = baseDayStart + 12.hour
        )
        assertEquals(RhythmStatus.NO_DATA, emptyResult.rhythmStatus)
        assertFalse(emptyResult.proportions.hasTrackedTime)
    }
}
