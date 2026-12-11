package com.raisen.tempo.domain.engine

import com.raisen.tempo.domain.model.CategoryBreakdownItem
import com.raisen.tempo.domain.model.DayBucketSpec
import com.raisen.tempo.domain.model.DayBucketSummary
import com.raisen.tempo.domain.model.PeriodProportions
import com.raisen.tempo.domain.model.PeriodReviewAnalytics
import com.raisen.tempo.domain.model.PlanVsFactBlock
import com.raisen.tempo.domain.model.ReviewPeriod
import com.raisen.tempo.domain.model.RhythmStatus
import com.raisen.tempo.domain.model.SegmentType
import com.raisen.tempo.domain.model.SessionMetrics
import com.raisen.tempo.domain.model.TaskItem
import com.raisen.tempo.domain.model.TaskStatus
import com.raisen.tempo.domain.model.TempoSessionState
import com.raisen.tempo.domain.model.TimeSegment

/**
 * Pure domain aggregator that computes [PeriodReviewAnalytics] for Day, Week, and Month windows
 * directly from [TempoSessionState] tasks and timestamped [TimeSegment]s.
 */
class ReviewAnalyticsEngine(
    private val tempoEngine: TempoEngine
) {

    fun analyzePeriod(
        state: TempoSessionState,
        period: ReviewPeriod,
        daySpecs: List<DayBucketSpec>,
        nowMillis: Long
    ): PeriodReviewAnalytics {
        if (daySpecs.isEmpty()) {
            return PeriodReviewAnalytics(
                period = period,
                metrics = SessionMetrics(
                    totalPlannedMillis = 0L,
                    completedPlannedMillis = 0L,
                    totalFocusMillis = 0L,
                    totalIdleMillis = 0L,
                    totalLagMillis = 0L,
                    totalLeadMillis = 0L,
                    completedTasksCount = 0,
                    totalTasksCount = 0
                ),
                rhythmStatus = RhythmStatus.NO_DATA,
                proportions = PeriodProportions(0f, 0f, 0f),
                dayBuckets = emptyList(),
                categoryBreakdown = emptyList(),
                dayPlanVsFactBlocks = emptyList()
            )
        }

        val firstFocusByTaskId = buildFirstFocusTimestampMap(state.segments)
        val matchedTasksByDay = LinkedHashMap<Long, List<TaskItem>>(daySpecs.size)
        val rawBuckets = ArrayList<RawDayBucket>(daySpecs.size)

        var totalPlannedMillis = 0L
        var completedPlannedMillis = 0L
        var totalFocusMillis = 0L
        var totalIdleMillis = 0L
        var totalLagMillis = 0L
        var totalLeadMillis = 0L
        var completedTasksCount = 0
        var totalTasksCount = 0

        val periodTaskIds = LinkedHashSet<String>()
        val periodTasks = ArrayList<TaskItem>()

        daySpecs.forEach { spec ->
            val dayMetrics = tempoEngine.sessionMetrics(
                state = state,
                nowMillis = nowMillis,
                dayBounds = spec.bounds,
                includeUnscheduled = spec.includeUnscheduled
            )
            val dayTasks = state.orderedTasks.filter { task ->
                isTaskInDay(task, firstFocusByTaskId, spec.bounds, spec.includeUnscheduled)
            }
            matchedTasksByDay[spec.epochDay] = dayTasks
            dayTasks.forEach { task ->
                if (periodTaskIds.add(task.id)) {
                    periodTasks += task
                }
            }

            totalPlannedMillis += dayMetrics.totalPlannedMillis
            completedPlannedMillis += dayMetrics.completedPlannedMillis
            totalFocusMillis += dayMetrics.totalFocusMillis
            totalIdleMillis += dayMetrics.totalIdleMillis
            totalLagMillis += dayMetrics.totalLagMillis
            totalLeadMillis += dayMetrics.totalLeadMillis
            completedTasksCount += dayMetrics.completedTasksCount
            totalTasksCount += dayMetrics.totalTasksCount

            val onPlanFocus = (dayMetrics.totalFocusMillis - dayMetrics.totalLagMillis).coerceAtLeast(0L)
            rawBuckets += RawDayBucket(
                epochDay = spec.epochDay,
                focusMillis = dayMetrics.totalFocusMillis,
                onPlanFocusMillis = onPlanFocus,
                idleMillis = dayMetrics.totalIdleMillis,
                lagMillis = dayMetrics.totalLagMillis,
                plannedMillis = dayMetrics.totalPlannedMillis,
                completedCount = dayMetrics.completedTasksCount,
                totalCount = dayMetrics.totalTasksCount
            )
        }

        val aggregateMetrics = SessionMetrics(
            totalPlannedMillis = totalPlannedMillis,
            completedPlannedMillis = completedPlannedMillis,
            totalFocusMillis = totalFocusMillis,
            totalIdleMillis = totalIdleMillis,
            totalLagMillis = totalLagMillis,
            totalLeadMillis = totalLeadMillis,
            completedTasksCount = completedTasksCount,
            totalTasksCount = totalTasksCount
        )

        val rhythmStatus = computeRhythmStatus(aggregateMetrics)
        val proportions = computeProportions(
            totalFocusMillis = totalFocusMillis,
            totalLagMillis = totalLagMillis,
            totalIdleMillis = totalIdleMillis
        )

        val maxDayFocusMillis = rawBuckets.maxOfOrNull { it.focusMillis } ?: 0L
        val heatmapScaleMillis = maxDayFocusMillis.coerceAtLeast(MIN_HEATMAP_SCALE_MILLIS)
        val dayBuckets = rawBuckets.map { raw ->
            val barHeight = if (maxDayFocusMillis > 0L && raw.focusMillis > 0L) {
                (raw.focusMillis.toFloat() / maxDayFocusMillis.toFloat()).coerceIn(0f, 1f)
            } else {
                0f
            }
            val lagPortion = if (raw.focusMillis > 0L && raw.lagMillis > 0L) {
                (raw.lagMillis.toFloat() / raw.focusMillis.toFloat()).coerceIn(0f, 1f)
            } else {
                0f
            }
            DayBucketSummary(
                epochDay = raw.epochDay,
                focusMillis = raw.focusMillis,
                onPlanFocusMillis = raw.onPlanFocusMillis,
                idleMillis = raw.idleMillis,
                lagMillis = raw.lagMillis,
                plannedMillis = raw.plannedMillis,
                completedCount = raw.completedCount,
                totalCount = raw.totalCount,
                barHeightFraction = barHeight,
                lagPortionOfBar = lagPortion,
                intensityLevel = computeHeatmapLevel(raw.focusMillis, heatmapScaleMillis)
            )
        }

        val categoryBreakdown = computeCategoryBreakdown(
            state = state,
            tasks = periodTasks,
            nowMillis = nowMillis
        )

        val dayPlanVsFactBlocks = if (period == ReviewPeriod.DAY && daySpecs.size == 1) {
            val singleDayTasks = matchedTasksByDay[daySpecs.first().epochDay].orEmpty()
                .sortedWith(
                    compareBy<TaskItem> { it.scheduledStartMillis ?: Long.MAX_VALUE }
                        .thenBy { it.position }
                )
            singleDayTasks.map { task -> buildPlanVsFactBlock(state, task, nowMillis) }
        } else {
            emptyList()
        }

        return PeriodReviewAnalytics(
            period = period,
            metrics = aggregateMetrics,
            rhythmStatus = rhythmStatus,
            proportions = proportions,
            dayBuckets = dayBuckets,
            categoryBreakdown = categoryBreakdown,
            dayPlanVsFactBlocks = dayPlanVsFactBlocks
        )
    }

    private fun computeRhythmStatus(metrics: SessionMetrics): RhythmStatus {
        if (metrics.totalFocusMillis == 0L && metrics.totalIdleMillis == 0L && metrics.totalTasksCount == 0) {
            return RhythmStatus.NO_DATA
        }
        if (metrics.totalFocusMillis == 0L && metrics.completedTasksCount == 0) {
            return RhythmStatus.NO_DATA
        }
        val net = metrics.netDeviationMillis
        return when {
            net > ON_BEAT_TOLERANCE_MILLIS -> RhythmStatus.LAG
            net < -ON_BEAT_TOLERANCE_MILLIS -> RhythmStatus.LEAD
            else -> RhythmStatus.ON_BEAT
        }
    }

    private fun computeProportions(
        totalFocusMillis: Long,
        totalLagMillis: Long,
        totalIdleMillis: Long
    ): PeriodProportions {
        val totalTracked = totalFocusMillis + totalIdleMillis
        if (totalTracked <= 0L) {
            return PeriodProportions(0f, 0f, 0f)
        }
        val onPlanFocus = (totalFocusMillis - totalLagMillis).coerceAtLeast(0L)
        val lag = totalLagMillis.coerceAtMost(totalFocusMillis).coerceAtLeast(0L)
        val idle = totalIdleMillis.coerceAtLeast(0L)
        val denom = (onPlanFocus + lag + idle).toFloat().coerceAtLeast(1f)
        return PeriodProportions(
            onPlanFocusFraction = (onPlanFocus / denom).coerceIn(0f, 1f),
            lagFraction = (lag / denom).coerceIn(0f, 1f),
            idleFraction = (idle / denom).coerceIn(0f, 1f)
        )
    }

    private fun computeHeatmapLevel(focusMillis: Long, scaleMillis: Long): Int {
        if (focusMillis <= 0L || scaleMillis <= 0L) return 0
        val ratio = focusMillis.toFloat() / scaleMillis.toFloat()
        return when {
            ratio >= 0.75f -> 4
            ratio >= 0.50f -> 3
            ratio >= 0.25f -> 2
            else -> 1
        }
    }

    private fun computeCategoryBreakdown(
        state: TempoSessionState,
        tasks: List<TaskItem>,
        nowMillis: Long
    ): List<CategoryBreakdownItem> {
        if (tasks.isEmpty()) return emptyList()

        val grouped = LinkedHashMap<String, MutableCategoryAccumulator>()
        tasks.forEach { task ->
            val categoryKey = task.category.trim().ifBlank { "Uncategorized" }
            val progress = tempoEngine.taskProgress(state, task.id, nowMillis)
            val acc = grouped.getOrPut(categoryKey) { MutableCategoryAccumulator(categoryKey) }
            acc.focusMillis += progress.actualFocusMillis
            acc.plannedMillis += task.expectedDurationMillis
            acc.tasksCount += 1
            if (task.status == TaskStatus.COMPLETED) {
                acc.completedCount += 1
            }
        }

        val totalFocus = grouped.values.sumOf { it.focusMillis }
        val totalPlanned = grouped.values.sumOf { it.plannedMillis }

        return grouped.values
            .sortedWith(
                compareByDescending<MutableCategoryAccumulator> { it.focusMillis }
                    .thenByDescending { it.plannedMillis }
                    .thenBy { it.category.lowercase() }
            )
            .map { acc ->
                val share = when {
                    totalFocus > 0L -> (acc.focusMillis.toFloat() / totalFocus.toFloat()).coerceIn(0f, 1f)
                    totalPlanned > 0L -> (acc.plannedMillis.toFloat() / totalPlanned.toFloat()).coerceIn(0f, 1f)
                    else -> 0f
                }
                CategoryBreakdownItem(
                    category = acc.category,
                    focusMillis = acc.focusMillis,
                    plannedMillis = acc.plannedMillis,
                    tasksCount = acc.tasksCount,
                    completedCount = acc.completedCount,
                    shareFraction = share
                )
            }
    }

    private fun buildPlanVsFactBlock(
        state: TempoSessionState,
        task: TaskItem,
        nowMillis: Long
    ): PlanVsFactBlock {
        val progress = tempoEngine.taskProgress(state, task.id, nowMillis)
        val planned = task.expectedDurationMillis.coerceAtLeast(1L)
        val actual = progress.actualFocusMillis.coerceAtLeast(0L)
        val scale = maxOf(planned, actual).toFloat()

        val planMarkerFraction = (planned / scale).coerceIn(0f, 1f)
        val focusWithinPlan = minOf(actual, planned)
        val focusWithinPlanFraction = (focusWithinPlan / scale).coerceIn(0f, 1f)
        val lagOverflow = (actual - planned).coerceAtLeast(0L)
        val lagOverflowFraction = (lagOverflow / scale).coerceIn(0f, 1f)

        return PlanVsFactBlock(
            taskId = task.id,
            title = task.title,
            category = task.category,
            status = task.status,
            plannedMillis = task.expectedDurationMillis,
            actualFocusMillis = progress.actualFocusMillis,
            lagMillis = progress.lagMillis,
            leadMillis = progress.leadMillis,
            planMarkerFraction = planMarkerFraction,
            focusWithinPlanFraction = focusWithinPlanFraction,
            lagOverflowFraction = lagOverflowFraction
        )
    }

    private fun buildFirstFocusTimestampMap(segments: List<TimeSegment>): Map<String, Long> {
        val result = HashMap<String, Long>()
        segments.forEach { segment ->
            if (segment.type == SegmentType.FOCUS && segment.taskId != null) {
                val existing = result[segment.taskId]
                if (existing == null || segment.startedAtMillis < existing) {
                    result[segment.taskId] = segment.startedAtMillis
                }
            }
        }
        return result
    }

    private fun isTaskInDay(
        task: TaskItem,
        firstFocusByTaskId: Map<String, Long>,
        dayBounds: DayBounds,
        includeUnscheduled: Boolean
    ): Boolean {
        val explicitStart = task.scheduledStartMillis
        if (explicitStart != null) {
            return explicitStart >= dayBounds.startMillis && explicitStart < dayBounds.endMillis
        }
        val firstFocus = firstFocusByTaskId[task.id]
        if (firstFocus != null) {
            return firstFocus >= dayBounds.startMillis && firstFocus < dayBounds.endMillis
        }
        return includeUnscheduled
    }

    private data class RawDayBucket(
        val epochDay: Long,
        val focusMillis: Long,
        val onPlanFocusMillis: Long,
        val idleMillis: Long,
        val lagMillis: Long,
        val plannedMillis: Long,
        val completedCount: Int,
        val totalCount: Int
    )

    private class MutableCategoryAccumulator(
        val category: String,
        var focusMillis: Long = 0L,
        var plannedMillis: Long = 0L,
        var tasksCount: Int = 0,
        var completedCount: Int = 0
    )

    companion object {
        const val ON_BEAT_TOLERANCE_MILLIS: Long = 60_000L
        const val MIN_HEATMAP_SCALE_MILLIS: Long = 30 * 60_000L
    }
}
