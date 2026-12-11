package com.raisen.tempo.domain.model

import com.raisen.tempo.domain.engine.DayBounds

enum class ReviewPeriod {
    DAY,
    WEEK,
    MONTH
}

enum class RhythmStatus {
    NO_DATA,
    ON_BEAT,
    LEAD,
    LAG
}

data class DayBucketSpec(
    val epochDay: Long,
    val bounds: DayBounds,
    val includeUnscheduled: Boolean = false
)

data class PeriodProportions(
    val onPlanFocusFraction: Float,
    val lagFraction: Float,
    val idleFraction: Float
) {
    val hasTrackedTime: Boolean
        get() = onPlanFocusFraction > 0f || lagFraction > 0f || idleFraction > 0f
}

data class DayBucketSummary(
    val epochDay: Long,
    val focusMillis: Long,
    val onPlanFocusMillis: Long,
    val idleMillis: Long,
    val lagMillis: Long,
    val plannedMillis: Long,
    val completedCount: Int,
    val totalCount: Int,
    val barHeightFraction: Float,
    val lagPortionOfBar: Float,
    val intensityLevel: Int
)

data class PlanVsFactBlock(
    val taskId: String,
    val title: String,
    val category: String,
    val status: TaskStatus,
    val plannedMillis: Long,
    val actualFocusMillis: Long,
    val lagMillis: Long,
    val leadMillis: Long,
    val planMarkerFraction: Float,
    val focusWithinPlanFraction: Float,
    val lagOverflowFraction: Float
) {
    val displayTitle: String
        get() = title.ifBlank { category }
}

data class CategoryBreakdownItem(
    val category: String,
    val focusMillis: Long,
    val plannedMillis: Long,
    val tasksCount: Int,
    val completedCount: Int,
    val shareFraction: Float
)

data class PeriodReviewAnalytics(
    val period: ReviewPeriod,
    val metrics: SessionMetrics,
    val rhythmStatus: RhythmStatus,
    val proportions: PeriodProportions,
    val dayBuckets: List<DayBucketSummary>,
    val categoryBreakdown: List<CategoryBreakdownItem>,
    val dayPlanVsFactBlocks: List<PlanVsFactBlock>
)
