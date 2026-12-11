package com.raisen.tempo.domain

import com.raisen.tempo.domain.engine.DayBounds
import com.raisen.tempo.domain.engine.DaySchedulePlanner
import com.raisen.tempo.domain.engine.OccupiedInterval
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class DaySchedulePlannerTest {

    private val dayStart = 0L
    private val dayBounds = DayBounds(startMillis = dayStart, endMillis = 24.hours)

    @Test
    fun resolveNonOverlappingStart_returnsDesiredWhenSlotIsFree() {
        val occupied = listOf(
            OccupiedInterval("t1", 10.hours, 11.hours),
            OccupiedInterval("t2", 14.hours, 15.hours)
        )

        val resolved = DaySchedulePlanner.resolveNonOverlappingStart(
            desiredStartMillis = 12.hours,
            durationMillis = 45.min,
            dayBounds = dayBounds,
            occupied = occupied
        )

        assertEquals(12.hours, resolved)
    }

    @Test
    fun resolveNonOverlappingStart_clampsFlushToNearestNeighborEdgeWithoutShiftingNeighbors() {
        val occupied = listOf(
            OccupiedInterval("t1", 14.hours, 15.hours)
        )

        // Desired 13:45 for 30m overlaps top of [14:00, 15:00] -> clamps flush above at 13:30
        val above = DaySchedulePlanner.resolveNonOverlappingStart(
            desiredStartMillis = 13.hours + 45.min,
            durationMillis = 30.min,
            dayBounds = dayBounds,
            occupied = occupied
        )
        assertEquals(13.hours + 30.min, above)

        // Desired 14:40 for 30m is closer to bottom edge 15:00 -> snaps flush right after at 15:00
        val below = DaySchedulePlanner.resolveNonOverlappingStart(
            desiredStartMillis = 14.hours + 40.min,
            durationMillis = 30.min,
            dayBounds = dayBounds,
            occupied = occupied
        )
        assertEquals(15.hours, below)
    }

    @Test
    fun resolveNonOverlappingStart_skipsTooSmallGapsAndReturnsNullWhenDayIsFull() {
        // Only a 15m gap between [10:00, 11:00] and [11:15, 12:00]
        val occupied = listOf(
            OccupiedInterval("t1", 10.hours, 11.hours),
            OccupiedInterval("t2", 11.hours + 15.min, 12.hours)
        )

        // 30m block cannot fit inside 15m gap -> clamps flush after 12:00 (closest valid edge)
        val resolved = DaySchedulePlanner.resolveNonOverlappingStart(
            desiredStartMillis = 11.hours + 5.min,
            durationMillis = 30.min,
            dayBounds = dayBounds,
            occupied = occupied
        )
        assertEquals(12.hours, resolved)

        // Completely full day returns null
        val fullDay = listOf(OccupiedInterval("full", 0L, 24.hours))
        assertNull(
            DaySchedulePlanner.resolveNonOverlappingStart(
                desiredStartMillis = 9.hours,
                durationMillis = 15.min,
                dayBounds = dayBounds,
                occupied = fullDay
            )
        )
    }

    @Test
    fun suggestDefaultStart_picksAfterLastBlockOrRoundedNowOrMorning() {
        // Empty future day -> 09:00
        assertEquals(
            9.hours,
            DaySchedulePlanner.suggestDefaultStart(
                durationMillis = 30.min,
                dayBounds = dayBounds,
                occupied = emptyList(),
                isToday = false,
                nowMillis = 14.hours + 12.min
            )
        )

        // Empty today at 14:12 -> rounded up to 14:15
        assertEquals(
            14.hours + 15.min,
            DaySchedulePlanner.suggestDefaultStart(
                durationMillis = 30.min,
                dayBounds = dayBounds,
                occupied = emptyList(),
                isToday = true,
                nowMillis = 14.hours + 12.min
            )
        )

        // Day with existing block ending at 16:30 -> 16:30
        val occupied = listOf(OccupiedInterval("t1", 15.hours, 16.hours + 30.min))
        assertEquals(
            16.hours + 30.min,
            DaySchedulePlanner.suggestDefaultStart(
                durationMillis = 25.min,
                dayBounds = dayBounds,
                occupied = occupied,
                isToday = true,
                nowMillis = 14.hours + 12.min
            )
        )
    }

    private val Int.min: Long
        get() = this * 60_000L

    private val Int.hours: Long
        get() = this * 60 * 60_000L
}
