package com.raisen.tempo.domain.engine

import com.raisen.tempo.domain.model.SegmentType
import com.raisen.tempo.domain.model.TaskItem
import com.raisen.tempo.domain.model.TaskStatus
import com.raisen.tempo.domain.model.TimeSegment
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import kotlin.math.abs

data class DayBounds(
    val startMillis: Long,
    val endMillis: Long
) {
    init {
        require(endMillis > startMillis) { "Day endMillis must be after startMillis" }
    }

    val durationMillis: Long
        get() = endMillis - startMillis

    companion object {
        fun forDate(
            date: LocalDate,
            zoneId: ZoneId = ZoneId.systemDefault()
        ): DayBounds {
            val start = date.atStartOfDay(zoneId).toInstant().toEpochMilli()
            val end = date.plusDays(1).atStartOfDay(zoneId).toInstant().toEpochMilli()
            return DayBounds(startMillis = start, endMillis = end)
        }

        fun forEpochMillis(
            epochMillis: Long,
            zoneId: ZoneId = ZoneId.systemDefault()
        ): DayBounds {
            val date = Instant.ofEpochMilli(epochMillis).atZone(zoneId).toLocalDate()
            return forDate(date = date, zoneId = zoneId)
        }
    }
}

data class OccupiedInterval(
    val taskId: String,
    val startMillis: Long,
    val endMillis: Long
)

data class FreeInterval(
    val startMillis: Long,
    val endMillis: Long
) {
    val durationMillis: Long
        get() = (endMillis - startMillis).coerceAtLeast(0L)
}

object DaySchedulePlanner {

    const val SNAP_MINUTES: Int = 15
    const val SNAP_MILLIS: Long = SNAP_MINUTES * 60_000L

    /**
     * Computes occupied intervals on [dayBounds] for tasks belonging to that day,
     * optionally excluding [excludingTaskId].
     */
    fun occupiedIntervalsForDay(
        tasks: List<TaskItem>,
        segments: List<TimeSegment>,
        dayBounds: DayBounds,
        nowMillis: Long,
        excludingTaskId: String? = null
    ): List<OccupiedInterval> {
        val raw = tasks.mapNotNull { task ->
            if (task.id == excludingTaskId) return@mapNotNull null
            val interval = effectiveIntervalForTask(task, segments, nowMillis) ?: return@mapNotNull null
            val (start, end) = interval
            if (start < dayBounds.startMillis || start >= dayBounds.endMillis) return@mapNotNull null
            OccupiedInterval(
                taskId = task.id,
                startMillis = start.coerceIn(dayBounds.startMillis, dayBounds.endMillis),
                endMillis = end.coerceIn(start, dayBounds.endMillis)
            )
        }.sortedBy { it.startMillis }

        return raw
    }

    /**
     * Returns sorted, non-overlapping free intervals inside [dayBounds] derived from [occupied].
     */
    fun freeIntervals(
        dayBounds: DayBounds,
        occupied: List<OccupiedInterval>
    ): List<FreeInterval> {
        val sorted = occupied.sortedBy { it.startMillis }
        val result = mutableListOf<FreeInterval>()
        var cursor = dayBounds.startMillis

        for (block in sorted) {
            if (block.startMillis > cursor) {
                result += FreeInterval(startMillis = cursor, endMillis = block.startMillis)
            }
            cursor = maxOf(cursor, block.endMillis)
        }
        if (cursor < dayBounds.endMillis) {
            result += FreeInterval(startMillis = cursor, endMillis = dayBounds.endMillis)
        }
        return result
    }

    /**
     * Resolves a non-overlapping start timestamp within [dayBounds] for a block of [durationMillis].
     *
     * If [desiredStartMillis] fits inside a free gap without overlap, it is returned as-is (clamped to day bounds).
     * Otherwise, the block is clamped/snapped flush against the nearest valid neighboring block edge
     * (without pushing or shifting other blocks). Returns null only if no gap in the day can fit [durationMillis].
     */
    fun resolveNonOverlappingStart(
        desiredStartMillis: Long,
        durationMillis: Long,
        dayBounds: DayBounds,
        occupied: List<OccupiedInterval>
    ): Long? {
        if (durationMillis <= 0L || durationMillis > dayBounds.durationMillis) return null

        val latestPossibleStart = dayBounds.endMillis - durationMillis
        val clampedDesired = desiredStartMillis.coerceIn(dayBounds.startMillis, latestPossibleStart)

        val fittingGaps = freeIntervals(dayBounds, occupied)
            .filter { it.durationMillis >= durationMillis }

        if (fittingGaps.isEmpty()) return null

        // Check if desired start fits directly without touching any neighbor
        fittingGaps.firstOrNull { gap ->
            clampedDesired >= gap.startMillis && clampedDesired + durationMillis <= gap.endMillis
        }?.let { return clampedDesired }

        // Snap flush to the closest valid edge across all fitting gaps
        return fittingGaps
            .map { gap -> clampedDesired.coerceIn(gap.startMillis, gap.endMillis - durationMillis) }
            .minWithOrNull(
                compareBy<Long> { candidate -> abs(candidate - clampedDesired) }
                    .thenBy { candidate -> candidate }
            )
    }

    /**
     * Suggests a convenient default start timestamp on [dayBounds] for a new block:
     * - After the last block of that day (if any), or
     * - Rounded current time on today, or
     * - 09:00 on an empty future/other day,
     * always resolved to a non-overlapping free slot.
     */
    fun suggestDefaultStart(
        durationMillis: Long,
        dayBounds: DayBounds,
        occupied: List<OccupiedInterval>,
        isToday: Boolean,
        nowMillis: Long,
        defaultMorningOffsetMillis: Long = 9 * 60 * 60_000L
    ): Long? {
        val preferred = when {
            occupied.isNotEmpty() -> occupied.maxOf { it.endMillis }
            isToday -> roundUpToStep(nowMillis, stepMillis = 5 * 60_000L)
                .coerceIn(dayBounds.startMillis, dayBounds.endMillis)

            else -> (dayBounds.startMillis + defaultMorningOffsetMillis)
                .coerceIn(dayBounds.startMillis, dayBounds.endMillis)
        }
        return resolveNonOverlappingStart(
            desiredStartMillis = preferred,
            durationMillis = durationMillis,
            dayBounds = dayBounds,
            occupied = occupied
        )
    }

    fun snapMillisToStep(
        millis: Long,
        dayStartMillis: Long,
        stepMillis: Long = SNAP_MILLIS
    ): Long {
        val offset = (millis - dayStartMillis).coerceAtLeast(0L)
        val snappedOffset = ((offset + stepMillis / 2L) / stepMillis) * stepMillis
        return dayStartMillis + snappedOffset
    }

    fun effectiveIntervalForTask(
        task: TaskItem,
        segments: List<TimeSegment>,
        nowMillis: Long
    ): Pair<Long, Long>? {
        val explicitStart = task.scheduledStartMillis
        if (explicitStart != null) {
            return explicitStart to (explicitStart + task.expectedDurationMillis)
        }

        val focusSegments = segments.filter { it.type == SegmentType.FOCUS && it.taskId == task.id }
        return when (task.status) {
            TaskStatus.COMPLETED -> {
                val start = focusSegments.minOfOrNull { it.startedAtMillis } ?: return null
                val actualEnd = focusSegments.maxOfOrNull { it.endedAtMillis ?: nowMillis }
                start to maxOf(start, actualEnd ?: (start + task.expectedDurationMillis))
            }

            TaskStatus.ACTIVE -> {
                val start = focusSegments.minOfOrNull { it.startedAtMillis } ?: nowMillis
                start to (start + task.expectedDurationMillis)
            }

            TaskStatus.PENDING -> null
        }
    }

    private fun roundUpToStep(millis: Long, stepMillis: Long): Long {
        val remainder = millis % stepMillis
        return if (remainder == 0L) millis else millis + (stepMillis - remainder)
    }
}
