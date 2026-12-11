package com.raisen.tempo.feature.tempo

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.roundToInt

object DurationFormatter {

    private val timeOfDayFormatter: DateTimeFormatter =
        DateTimeFormatter.ofPattern("HH:mm", Locale.ENGLISH)

    private val dayHeaderFormatter: DateTimeFormatter =
        DateTimeFormatter.ofPattern("EEE, d MMM", Locale.ENGLISH)

    private val shortDayOfWeekFormatter: DateTimeFormatter =
        DateTimeFormatter.ofPattern("EEE", Locale.ENGLISH)

    private val shortMonthDayFormatter: DateTimeFormatter =
        DateTimeFormatter.ofPattern("d MMM", Locale.ENGLISH)

    private val monthYearFormatter: DateTimeFormatter =
        DateTimeFormatter.ofPattern("MMMM yyyy", Locale.ENGLISH)

    fun formatClock(millis: Long): String {
        val totalSeconds = millis.coerceAtLeast(0L) / 1_000L
        val hours = totalSeconds / 3_600L
        val minutes = (totalSeconds % 3_600L) / 60L
        val seconds = totalSeconds % 60L
        return if (hours > 0L) {
            "%d:%02d:%02d".format(hours, minutes, seconds)
        } else {
            "%02d:%02d".format(minutes, seconds)
        }
    }

    fun formatLag(lagMillis: Long): String = "+${formatClock(lagMillis)}"

    fun formatLead(leadMillis: Long): String = "-${formatClock(leadMillis)}"

    fun formatCompactMinutes(millis: Long): String {
        val totalMinutes = millis.coerceAtLeast(0L) / 60_000L
        if (totalMinutes == 0L) return "<1m"
        val hours = totalMinutes / 60L
        val minutes = totalMinutes % 60L
        return when {
            hours > 0L && minutes > 0L -> "${hours}h ${minutes}m"
            hours > 0L -> "${hours}h"
            else -> "${minutes}m"
        }
    }

    fun formatSummaryDuration(millis: Long): String {
        if (millis <= 0L) return "0m"
        return formatCompactMinutes(millis)
    }

    fun formatHeroDuration(millis: Long): String {
        val safe = millis.coerceAtLeast(0L)
        if (safe == 0L) return "0m"
        if (safe < 60_000L) return formatClock(safe)
        return formatCompactMinutes(safe)
    }

    fun formatDurationPreset(minutes: Int): String {
        if (minutes <= 0) return "0m"
        val hours = minutes / 60
        val remainder = minutes % 60
        return when {
            hours > 0 && remainder == 0 -> "${hours}h"
            hours > 0 && remainder == 30 -> "${hours}.5h"
            hours > 0 -> "${hours}h ${remainder}m"
            else -> "${minutes}m"
        }
    }

    fun formatPercent(ratio: Float?): String {
        if (ratio == null || !ratio.isFinite()) return "—"
        val percent = (ratio * 100f).roundToInt().coerceAtLeast(0)
        return "$percent%"
    }

    fun formatNetDeviation(netDeviationMillis: Long): String = when {
        netDeviationMillis > 0L -> formatLag(netDeviationMillis)
        netDeviationMillis < 0L -> formatLead(-netDeviationMillis)
        else -> "On plan"
    }

    fun formatTimeOfDay(
        epochMillis: Long,
        zoneId: ZoneId = ZoneId.systemDefault()
    ): String = Instant.ofEpochMilli(epochMillis)
        .atZone(zoneId)
        .format(timeOfDayFormatter)

    fun formatMinuteOfDay(minuteOfDay: Int): String {
        val clamped = minuteOfDay.coerceIn(0, 24 * 60)
        val hours = clamped / 60
        val minutes = clamped % 60
        return "%02d:%02d".format(hours, minutes)
    }

    fun formatDayHeader(date: LocalDate, today: LocalDate): String {
        val formatted = date.format(dayHeaderFormatter)
        return when (date) {
            today -> "Today · $formatted"
            today.plusDays(1) -> "Tomorrow · $formatted"
            today.minusDays(1) -> "Yesterday · $formatted"
            else -> formatted
        }
    }

    fun formatShortDayOfWeek(date: LocalDate): String =
        date.format(shortDayOfWeekFormatter)

    fun formatWeekRange(startDate: LocalDate, endDate: LocalDate): String =
        if (startDate.month == endDate.month && startDate.year == endDate.year) {
            "${startDate.dayOfMonth} – ${endDate.format(shortMonthDayFormatter)}"
        } else {
            "${startDate.format(shortMonthDayFormatter)} – ${endDate.format(shortMonthDayFormatter)}"
        }

    fun formatMonthHeader(date: LocalDate): String =
        date.format(monthYearFormatter)
}
