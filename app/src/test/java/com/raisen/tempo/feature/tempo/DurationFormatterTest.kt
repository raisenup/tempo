package com.raisen.tempo.feature.tempo

import java.time.Instant
import java.time.ZoneOffset
import org.junit.Assert.assertEquals
import org.junit.Test

class DurationFormatterTest {

    @Test
    fun formatClock_formatsMinutesAndHoursAndClampsNegatives() {
        assertEquals("00:00", DurationFormatter.formatClock(0L))
        assertEquals("00:00", DurationFormatter.formatClock(-5_000L))
        assertEquals("05:09", DurationFormatter.formatClock(309_000L))
        assertEquals("25:00", DurationFormatter.formatClock(25 * 60_000L))
        assertEquals("1:05:03", DurationFormatter.formatClock((3_600 + 303) * 1_000L))
    }

    @Test
    fun formatLagAndLead_includeExpectedSignPrefix() {
        assertEquals("+02:15", DurationFormatter.formatLag(135_000L))
        assertEquals("-04:30", DurationFormatter.formatLead(270_000L))
    }

    @Test
    fun formatCompactMinutes_handlesSubMinuteMinutesAndHours() {
        assertEquals("<1m", DurationFormatter.formatCompactMinutes(30_000L))
        assertEquals("25m", DurationFormatter.formatCompactMinutes(25 * 60_000L))
        assertEquals("1h", DurationFormatter.formatCompactMinutes(60 * 60_000L))
        assertEquals("1h 15m", DurationFormatter.formatCompactMinutes(75 * 60_000L))
    }

    @Test
    fun formatReviewHelpers_formatZeroDurationPercentAndNetDeviation() {
        assertEquals("0m", DurationFormatter.formatSummaryDuration(0L))
        assertEquals("25m", DurationFormatter.formatSummaryDuration(25 * 60_000L))

        assertEquals("—", DurationFormatter.formatPercent(null))
        assertEquals("80%", DurationFormatter.formatPercent(0.8f))
        assertEquals("125%", DurationFormatter.formatPercent(1.25f))

        assertEquals("On plan", DurationFormatter.formatNetDeviation(0L))
        assertEquals("+03:00", DurationFormatter.formatNetDeviation(3 * 60_000L))
        assertEquals("-02:30", DurationFormatter.formatNetDeviation(-150_000L))

        val instantMillis = Instant.parse("2026-12-07T18:45:00Z").toEpochMilli()
        assertEquals(
            "18:45",
            DurationFormatter.formatTimeOfDay(instantMillis, ZoneOffset.UTC)
        )
        assertEquals("15m", DurationFormatter.formatDurationPreset(15))
        assertEquals("30m", DurationFormatter.formatDurationPreset(30))
        assertEquals("45m", DurationFormatter.formatDurationPreset(45))
        assertEquals("1h", DurationFormatter.formatDurationPreset(60))
        assertEquals("1.5h", DurationFormatter.formatDurationPreset(90))
        assertEquals("2h", DurationFormatter.formatDurationPreset(120))
    }
}
