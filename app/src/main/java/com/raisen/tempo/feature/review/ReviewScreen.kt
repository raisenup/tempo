package com.raisen.tempo.feature.review

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ChevronLeft
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.PlayCircle
import androidx.compose.material.icons.rounded.RadioButtonUnchecked
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.raisen.tempo.domain.model.PlaybackPhase
import com.raisen.tempo.domain.model.ReviewPeriod
import com.raisen.tempo.domain.model.RhythmStatus
import com.raisen.tempo.domain.model.TaskStatus
import com.raisen.tempo.feature.tempo.DailyReviewTaskUiModel
import com.raisen.tempo.feature.tempo.DailyReviewUiModel
import com.raisen.tempo.feature.tempo.ReviewCategoryBreakdownUiModel
import com.raisen.tempo.feature.tempo.ReviewMonthCellUiModel
import com.raisen.tempo.feature.tempo.ReviewWeekBarUiModel
import com.raisen.tempo.ui.theme.TempoBg
import com.raisen.tempo.ui.theme.TempoFocusAccent
import com.raisen.tempo.ui.theme.TempoFocusContainer
import com.raisen.tempo.ui.theme.TempoIdleAccent
import com.raisen.tempo.ui.theme.TempoIdleContainer
import com.raisen.tempo.ui.theme.TempoLagAccent
import com.raisen.tempo.ui.theme.TempoLagContainer
import com.raisen.tempo.ui.theme.TempoOnSurface
import com.raisen.tempo.ui.theme.TempoOnSurfaceMuted
import com.raisen.tempo.ui.theme.TempoOutline
import com.raisen.tempo.ui.theme.TempoSurface
import com.raisen.tempo.ui.theme.TempoSurfaceVariant

private val WEEKDAY_HEADERS = listOf("Mon", "Tue", "Wed", "Thu", "Fri", "Sat", "Sun")

@Composable
fun ReviewScreen(
    review: DailyReviewUiModel,
    onNavigateBack: () -> Unit,
    onPeriodSelected: (ReviewPeriod) -> Unit,
    onPreviousPeriod: () -> Unit,
    onNextPeriod: () -> Unit,
    onJumpToCurrentPeriod: () -> Unit,
    onDaySelected: (Long) -> Unit,
    modifier: Modifier = Modifier
) {
    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        item(key = "header") {
            ReviewTopBar(
                isCurrentPeriod = review.isCurrentPeriod,
                isTimerActive = review.isTimerActive,
                activePhase = review.activePhase,
                onNavigateBack = onNavigateBack,
                onJumpToCurrentPeriod = onJumpToCurrentPeriod
            )
        }

        item(key = "period-nav") {
            PeriodNavigationSection(
                selectedPeriod = review.period,
                periodTitle = review.periodTitle,
                canGoNext = review.canGoNextPeriod,
                onPeriodSelected = onPeriodSelected,
                onPreviousPeriod = onPreviousPeriod,
                onNextPeriod = onNextPeriod
            )
        }

        item(key = "hero-rhythm") {
            HeroRhythmCard(review = review)
        }

        when (review.period) {
            ReviewPeriod.DAY -> {
                item(key = "plan-vs-fact-header") {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 2.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "PLAN VS FACT (${review.tasks.size})",
                            style = MaterialTheme.typography.labelSmall,
                            color = TempoOnSurfaceMuted
                        )
                        Text(
                            text = "Track = Plan · Fill = Fact",
                            style = MaterialTheme.typography.labelSmall,
                            color = TempoOnSurfaceMuted.copy(alpha = 0.72f)
                        )
                    }
                }

                if (review.tasks.isEmpty()) {
                    item(key = "day-empty") {
                        EmptyReviewCard("No time blocks scheduled for this day.")
                    }
                } else {
                    items(
                        items = review.tasks,
                        key = { it.id }
                    ) { task ->
                        PlanVsFactBlockCard(task = task)
                    }
                }
            }

            ReviewPeriod.WEEK -> {
                item(key = "week-chart") {
                    WeekFocusBarChartCard(
                        bars = review.weekBars,
                        onDaySelected = onDaySelected
                    )
                }
            }

            ReviewPeriod.MONTH -> {
                item(key = "month-heatmap") {
                    MonthHeatmapCard(
                        leadingEmptySlots = review.monthLeadingEmptySlots,
                        cells = review.monthCells,
                        onDaySelected = onDaySelected
                    )
                }
            }
        }

        item(key = "category-breakdown") {
            CategoryBreakdownCard(
                categories = review.categories,
                plannedLabel = review.plannedLabel
            )
        }

        item(key = "bottom-spacer") {
            Spacer(modifier = Modifier.height(8.dp))
        }
    }
}

@Composable
private fun ReviewTopBar(
    isCurrentPeriod: Boolean,
    isTimerActive: Boolean,
    activePhase: PlaybackPhase,
    onNavigateBack: () -> Unit,
    onJumpToCurrentPeriod: () -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            IconButton(
                onClick = onNavigateBack,
                modifier = Modifier.size(38.dp)
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                    contentDescription = "Back",
                    tint = TempoOnSurface
                )
            }
            Text(
                text = "Review",
                style = MaterialTheme.typography.headlineSmall,
                color = TempoOnSurface
            )
            if (!isCurrentPeriod) {
                Surface(
                    onClick = onJumpToCurrentPeriod,
                    color = TempoFocusContainer,
                    shape = RoundedCornerShape(999.dp)
                ) {
                    Text(
                        text = "Today",
                        style = MaterialTheme.typography.labelSmall,
                        color = TempoFocusAccent,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                    )
                }
            }
        }

        if (isTimerActive) {
            val (label, accent, container) = when (activePhase) {
                PlaybackPhase.FOCUSING -> Triple("ACTIVE", TempoFocusAccent, TempoFocusContainer)
                PlaybackPhase.LAGGING -> Triple("LAGGING", TempoLagAccent, TempoLagContainer)
                PlaybackPhase.IDLE -> Triple("IDLE", TempoIdleAccent, TempoIdleContainer)
                PlaybackPhase.STOPPED -> Triple("STOPPED", TempoOnSurfaceMuted, TempoSurfaceVariant)
            }
            Surface(
                color = container,
                shape = RoundedCornerShape(999.dp)
            ) {
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelSmall,
                    color = accent,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                )
            }
        }
    }
}

@Composable
private fun PeriodNavigationSection(
    selectedPeriod: ReviewPeriod,
    periodTitle: String,
    canGoNext: Boolean,
    onPeriodSelected: (ReviewPeriod) -> Unit,
    onPreviousPeriod: () -> Unit,
    onNextPeriod: () -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        // Sleek full-pill segmented control with generous outer/inner breathing room
        Surface(
            modifier = Modifier.fillMaxWidth(),
            color = TempoSurfaceVariant,
            shape = RoundedCornerShape(999.dp),
            border = BorderStroke(1.dp, TempoOutline.copy(alpha = 0.7f))
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 6.dp, vertical = 5.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                ReviewPeriod.entries.forEach { period ->
                    val isSelected = period == selectedPeriod
                    val label = when (period) {
                        ReviewPeriod.DAY -> "Day"
                        ReviewPeriod.WEEK -> "Week"
                        ReviewPeriod.MONTH -> "Month"
                    }
                    val pillColor by animateColorAsState(
                        targetValue = if (isSelected) TempoSurface else Color.Transparent,
                        animationSpec = tween(durationMillis = 180),
                        label = "period-pill-bg"
                    )
                    val textColor by animateColorAsState(
                        targetValue = if (isSelected) TempoFocusAccent else TempoOnSurfaceMuted,
                        animationSpec = tween(durationMillis = 180),
                        label = "period-pill-fg"
                    )
                    Surface(
                        onClick = { onPeriodSelected(period) },
                        modifier = Modifier.weight(1f),
                        color = pillColor,
                        shape = RoundedCornerShape(999.dp),
                        border = if (isSelected) {
                            BorderStroke(1.dp, TempoFocusAccent.copy(alpha = 0.45f))
                        } else {
                            null
                        },
                        shadowElevation = if (isSelected) 2.dp else 0.dp
                    ) {
                        Box(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = label,
                                style = MaterialTheme.typography.labelLarge.copy(
                                    fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium
                                ),
                                color = textColor,
                                maxLines = 1
                            )
                        }
                    }
                }
            }
        }

        // Balanced period date navigator
        Surface(
            modifier = Modifier.fillMaxWidth(),
            color = TempoSurface,
            shape = RoundedCornerShape(14.dp),
            border = BorderStroke(1.dp, TempoOutline.copy(alpha = 0.65f))
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 6.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                IconButton(
                    onClick = onPreviousPeriod,
                    modifier = Modifier.size(34.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.ChevronLeft,
                        contentDescription = "Previous period",
                        tint = TempoOnSurface
                    )
                }
                Text(
                    text = periodTitle,
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                    color = TempoOnSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                IconButton(
                    onClick = onNextPeriod,
                    enabled = canGoNext,
                    modifier = Modifier.size(34.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.ChevronRight,
                        contentDescription = "Next period",
                        tint = TempoOnSurface.copy(alpha = if (canGoNext) 1f else 0.22f)
                    )
                }
            }
        }
    }
}

@Composable
private fun HeroRhythmCard(
    review: DailyReviewUiModel
) {
    val (badgeContainer, badgeContent, glowAccent) = when (review.rhythmStatus) {
        RhythmStatus.ON_BEAT -> Triple(TempoFocusContainer, TempoFocusAccent, TempoFocusAccent)
        RhythmStatus.LEAD -> Triple(TempoFocusContainer, TempoFocusAccent, TempoFocusAccent)
        RhythmStatus.LAG -> Triple(TempoLagContainer, TempoLagAccent, TempoLagAccent)
        RhythmStatus.NO_DATA -> Triple(TempoSurfaceVariant, TempoOnSurfaceMuted, TempoOnSurfaceMuted)
    }

    val topGlow = glowAccent.copy(alpha = 0.09f).compositeOver(TempoSurface)

    Surface(
        modifier = Modifier.fillMaxWidth(),
        color = TempoSurface,
        shape = RoundedCornerShape(22.dp),
        border = BorderStroke(1.dp, TempoOutline)
    ) {
        Column(
            modifier = Modifier
                .background(
                    Brush.verticalGradient(
                        colors = listOf(topGlow, TempoSurface)
                    )
                )
                .padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = "FOCUS TIME",
                        style = MaterialTheme.typography.labelSmall,
                        color = TempoOnSurfaceMuted
                    )
                    Text(
                        text = review.heroFocusLabel,
                        style = MaterialTheme.typography.displaySmall.copy(fontWeight = FontWeight.SemiBold),
                        color = TempoOnSurface
                    )
                }

                Column(
                    horizontalAlignment = Alignment.End,
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Surface(
                        color = badgeContainer,
                        shape = RoundedCornerShape(999.dp),
                        border = BorderStroke(1.dp, badgeContent.copy(alpha = 0.3f))
                    ) {
                        Text(
                            text = review.rhythmBadgeLabel,
                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                            color = badgeContent,
                            modifier = Modifier.padding(horizontal = 11.dp, vertical = 5.dp)
                        )
                    }
                    Text(
                        text = "${review.completedTasksCount}/${review.totalTasksCount} done · ${review.planFactPercentLabel} plan",
                        style = MaterialTheme.typography.labelSmall,
                        color = TempoOnSurfaceMuted
                    )
                }
            }

            // Solid horizontal stacked proportion bar: Focus (on plan) · Lag · Idle
            ProportionStackedBar(
                onPlanFocusFraction = review.onPlanFocusFraction,
                lagFraction = review.lagFraction,
                idleFraction = review.idleFraction,
                hasTrackedTime = review.hasTrackedProportions
            )

            // Clean 3-column mini-stats strip (never cramps on narrow screens)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                HeroStatChip(
                    label = "Focus",
                    value = review.focusLabel,
                    dotColor = TempoFocusAccent,
                    modifier = Modifier.weight(1f)
                )
                HeroStatChip(
                    label = "Idle",
                    value = review.idleLabel,
                    dotColor = TempoIdleAccent,
                    modifier = Modifier.weight(1f)
                )
                HeroStatChip(
                    label = "Lag",
                    value = review.lagLabel,
                    dotColor = TempoLagAccent,
                    modifier = Modifier.weight(1f)
                )
            }
        }
    }
}

@Composable
private fun HeroStatChip(
    label: String,
    value: String,
    dotColor: Color,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        color = TempoSurfaceVariant.copy(alpha = 0.72f),
        shape = RoundedCornerShape(12.dp),
        border = BorderStroke(1.dp, TempoOutline.copy(alpha = 0.55f))
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(3.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(7.dp)
                        .clip(CircleShape)
                        .background(dotColor)
                )
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelSmall,
                    color = TempoOnSurfaceMuted
                )
            }
            Text(
                text = value,
                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                color = TempoOnSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun ProportionStackedBar(
    onPlanFocusFraction: Float,
    lagFraction: Float,
    idleFraction: Float,
    hasTrackedTime: Boolean
) {
    val trackColor = TempoSurfaceVariant
    val outlineColor = TempoOutline.copy(alpha = 0.55f)
    val focusColor = TempoFocusAccent
    val lagColor = TempoLagAccent
    val idleColor = TempoIdleAccent

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(10.dp)
            .clip(RoundedCornerShape(999.dp))
            .background(trackColor)
            .border(0.75.dp, outlineColor, RoundedCornerShape(999.dp))
    ) {
        if (hasTrackedTime) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                if (size.width <= 0f) return@Canvas
                var cursorX = 0f

                val focusWidth = size.width * onPlanFocusFraction.coerceIn(0f, 1f)
                if (focusWidth > 0f) {
                    drawRect(
                        color = focusColor,
                        topLeft = Offset(cursorX, 0f),
                        size = Size(focusWidth, size.height)
                    )
                    cursorX += focusWidth
                }

                val lagWidth = size.width * lagFraction.coerceIn(0f, 1f)
                if (lagWidth > 0f) {
                    drawRect(
                        color = lagColor,
                        topLeft = Offset(cursorX, 0f),
                        size = Size(lagWidth, size.height)
                    )
                    cursorX += lagWidth
                }

                val idleWidth = (size.width - cursorX).coerceAtLeast(0f)
                if (idleFraction > 0f && idleWidth > 0f) {
                    drawRect(
                        color = idleColor,
                        topLeft = Offset(cursorX, 0f),
                        size = Size(idleWidth, size.height)
                    )
                }
            }
        }
    }
}

@Composable
private fun PlanVsFactBlockCard(
    task: DailyReviewTaskUiModel
) {
    val accentColor = task.categoryColorArgb?.let { Color(it) } ?: TempoFocusAccent
    val isCompleted = task.status == TaskStatus.COMPLETED
    val isActive = task.status == TaskStatus.ACTIVE

    Surface(
        modifier = Modifier.fillMaxWidth(),
        color = TempoSurface,
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(1.dp, TempoOutline)
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 15.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Icon(
                    imageVector = when (task.status) {
                        TaskStatus.COMPLETED -> Icons.Rounded.CheckCircle
                        TaskStatus.ACTIVE -> Icons.Rounded.PlayCircle
                        TaskStatus.PENDING -> Icons.Rounded.RadioButtonUnchecked
                    },
                    contentDescription = task.status.name,
                    tint = when (task.status) {
                        TaskStatus.COMPLETED, TaskStatus.ACTIVE -> accentColor
                        TaskStatus.PENDING -> TempoOnSurfaceMuted
                    },
                    modifier = Modifier.size(18.dp)
                )

                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = task.title,
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                        color = if (isCompleted || isActive) TempoOnSurface else TempoOnSurfaceMuted,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (task.category.isNotBlank() && !task.category.equals(task.title, ignoreCase = true)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(7.dp)
                                    .clip(CircleShape)
                                    .background(accentColor)
                            )
                            Text(
                                text = task.category,
                                style = MaterialTheme.typography.labelSmall,
                                color = TempoOnSurfaceMuted,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }

                if (task.deviationLabel != null) {
                    DeviationBadge(
                        label = task.deviationLabel,
                        isLag = task.isLag,
                        isLead = task.hasLead
                    )
                }
            }

            // Clipped single-track Plan vs Fact bar (fills stay strictly inside the rounded frame)
            PlanVsFactBar(
                planMarkerFraction = task.planMarkerFraction,
                focusWithinPlanFraction = task.focusWithinPlanFraction,
                lagOverflowFraction = task.lagOverflowFraction,
                hasLead = task.hasLead,
                categoryColor = accentColor
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                val statusSuffix = when (task.status) {
                    TaskStatus.ACTIVE -> " · Active"
                    TaskStatus.PENDING -> " · Unfinished"
                    TaskStatus.COMPLETED -> ""
                }
                Text(
                    text = "Fact ${task.actualLabel}$statusSuffix",
                    style = MaterialTheme.typography.labelSmall,
                    color = TempoOnSurface
                )
                Text(
                    text = "Plan ${task.plannedLabel}",
                    style = MaterialTheme.typography.labelSmall,
                    color = TempoOnSurfaceMuted
                )
            }
        }
    }
}

@Composable
private fun PlanVsFactBar(
    planMarkerFraction: Float,
    focusWithinPlanFraction: Float,
    lagOverflowFraction: Float,
    hasLead: Boolean,
    categoryColor: Color
) {
    val barShape = RoundedCornerShape(8.dp)
    val trackColor = TempoSurfaceVariant
    val borderColor = TempoOutline.copy(alpha = 0.8f)
    val lagColor = TempoLagAccent
    val leadSpareTint = TempoFocusAccent.copy(alpha = 0.16f)
    val dividerColor = TempoSurface

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(14.dp)
            .clip(barShape)
            .background(trackColor)
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            if (size.width <= 0f) return@Canvas
            val minVisiblePx = 3.dp.toPx()
            val planX = (size.width * planMarkerFraction.coerceIn(0f, 1f)).coerceIn(0f, size.width)
            val rawFocusWidth = size.width * focusWithinPlanFraction.coerceIn(0f, 1f)
            val focusWidth = if (rawFocusWidth > 0f) {
                rawFocusWidth.coerceAtLeast(minVisiblePx).coerceAtMost(planX)
            } else {
                0f
            }
            val lagWidth = (size.width * lagOverflowFraction.coerceIn(0f, 1f))
                .coerceIn(0f, (size.width - planX).coerceAtLeast(0f))

            // 1. Subtle Lead spare region inside the planned track
            if (hasLead && focusWidth < planX) {
                drawRect(
                    color = leadSpareTint,
                    topLeft = Offset(focusWidth, 0f),
                    size = Size((planX - focusWidth).coerceAtLeast(0f), size.height)
                )
            }

            // 2. Actual focus fill strictly inside [0, planX] (clipped by outer barShape)
            if (focusWidth > 0f) {
                drawRect(
                    color = categoryColor.copy(alpha = 0.9f),
                    topLeft = Offset.Zero,
                    size = Size(focusWidth, size.height)
                )
            }

            // 3. Lag overflow seamlessly extending [planX, size.width] with a crisp boundary notch
            if (lagWidth > 0f) {
                drawRect(
                    color = lagColor,
                    topLeft = Offset(planX, 0f),
                    size = Size(size.width - planX, size.height)
                )
                drawLine(
                    color = dividerColor,
                    start = Offset(planX, 0f),
                    end = Offset(planX, size.height),
                    strokeWidth = 2.dp.toPx()
                )
            }
        }

        // Crisp border rendered ON TOP so fills never bleed outside the bar frame
        Box(
            modifier = Modifier
                .fillMaxSize()
                .border(1.dp, borderColor, barShape)
        )
    }
}

@Composable
private fun WeekFocusBarChartCard(
    bars: List<ReviewWeekBarUiModel>,
    onDaySelected: (Long) -> Unit
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        color = TempoSurface,
        shape = RoundedCornerShape(18.dp),
        border = BorderStroke(1.dp, TempoOutline)
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "DAILY FOCUS · MON–SUN",
                    style = MaterialTheme.typography.labelSmall,
                    color = TempoOnSurfaceMuted
                )
                Text(
                    text = "Tap a day to inspect",
                    style = MaterialTheme.typography.labelSmall,
                    color = TempoOnSurfaceMuted.copy(alpha = 0.72f)
                )
            }

            Box(modifier = Modifier.fillMaxWidth()) {
                // Subtle horizontal reference gridlines behind the bar tracks
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 24.dp, bottom = 38.dp)
                        .height(112.dp),
                    verticalArrangement = Arrangement.SpaceBetween
                ) {
                    HorizontalDivider(color = TempoOutline.copy(alpha = 0.25f), thickness = 0.75.dp)
                    HorizontalDivider(color = TempoOutline.copy(alpha = 0.25f), thickness = 0.75.dp)
                    HorizontalDivider(color = TempoOutline.copy(alpha = 0.35f), thickness = 0.75.dp)
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.Bottom
                ) {
                    bars.forEach { bar ->
                        WeekBarColumn(
                            bar = bar,
                            onClick = { if (!bar.isFuture) onDaySelected(bar.epochDay) },
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun WeekBarColumn(
    bar: ReviewWeekBarUiModel,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val columnBg = if (bar.isToday) TempoFocusContainer.copy(alpha = 0.35f) else Color.Transparent
    val columnModifier = if (bar.isFuture) {
        modifier.alpha(0.35f)
    } else {
        modifier
            .clip(RoundedCornerShape(12.dp))
            .background(columnBg)
            .clickable(onClick = onClick)
    }

    Column(
        modifier = columnModifier.padding(vertical = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Text(
            text = if (bar.barHeightFraction > 0f) bar.focusCompactLabel else " ",
            style = MaterialTheme.typography.labelSmall,
            color = if (bar.isToday) TempoFocusAccent else TempoOnSurfaceMuted,
            maxLines = 1,
            overflow = TextOverflow.Clip
        )

        Box(
            modifier = Modifier
                .width(22.dp)
                .height(112.dp)
                .clip(RoundedCornerShape(8.dp))
                .background(TempoSurfaceVariant.copy(alpha = 0.8f)),
            contentAlignment = Alignment.BottomCenter
        ) {
            if (bar.barHeightFraction > 0f) {
                val effectiveHeightFraction = bar.barHeightFraction.coerceAtLeast(0.08f)
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .fillMaxHeight(effectiveHeightFraction)
                        .clip(RoundedCornerShape(8.dp))
                ) {
                    if (bar.lagPortionOfBar > 0.01f) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .weight(bar.lagPortionOfBar.coerceIn(0.05f, 1f))
                                .background(TempoLagAccent)
                        )
                    }
                    val focusWeight = (1f - bar.lagPortionOfBar).coerceAtLeast(0f)
                    if (focusWeight > 0.01f) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .weight(focusWeight)
                                .background(TempoFocusAccent)
                        )
                    }
                }
            }
        }

        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                text = bar.dayShortLabel,
                style = MaterialTheme.typography.labelSmall.copy(
                    fontWeight = if (bar.isToday) FontWeight.SemiBold else FontWeight.Normal
                ),
                color = if (bar.isToday) TempoFocusAccent else TempoOnSurfaceMuted
            )
            Text(
                text = bar.dayNumberLabel,
                style = MaterialTheme.typography.labelSmall,
                color = if (bar.isToday) TempoOnSurface else TempoOnSurfaceMuted.copy(alpha = 0.72f)
            )
        }
    }
}

@Composable
private fun MonthHeatmapCard(
    leadingEmptySlots: Int,
    cells: List<ReviewMonthCellUiModel>,
    onDaySelected: (Long) -> Unit
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        color = TempoSurface,
        shape = RoundedCornerShape(18.dp),
        border = BorderStroke(1.dp, TempoOutline)
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "FOCUS HEATMAP",
                    style = MaterialTheme.typography.labelSmall,
                    color = TempoOnSurfaceMuted
                )
                HeatmapLegend()
            }

            // Mon..Sun header row
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                WEEKDAY_HEADERS.forEach { day ->
                    Text(
                        text = day,
                        style = MaterialTheme.typography.labelSmall,
                        color = TempoOnSurfaceMuted,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            val totalSlots = leadingEmptySlots + cells.size
            val rowCount = (totalSlots + 6) / 7

            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                for (row in 0 until rowCount) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        for (col in 0 until 7) {
                            val slotIndex = row * 7 + col
                            val cellIndex = slotIndex - leadingEmptySlots
                            if (cellIndex in cells.indices) {
                                val cell = cells[cellIndex]
                                HeatmapDayCell(
                                    cell = cell,
                                    onClick = { if (!cell.isFuture) onDaySelected(cell.epochDay) },
                                    modifier = Modifier.weight(1f)
                                )
                            } else {
                                Spacer(modifier = Modifier.weight(1f).aspectRatio(1f))
                            }
                        }
                    }
                }
            }

            Text(
                text = "Tap any day to open its Plan vs Fact breakdown",
                style = MaterialTheme.typography.labelSmall,
                color = TempoOnSurfaceMuted.copy(alpha = 0.72f),
                modifier = Modifier.fillMaxWidth(),
                textAlign = TextAlign.Center
            )
        }
    }
}

@Composable
private fun HeatmapLegend() {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Text(
            text = "Less",
            style = MaterialTheme.typography.labelSmall,
            color = TempoOnSurfaceMuted.copy(alpha = 0.75f)
        )
        for (level in 0..4) {
            Box(
                modifier = Modifier
                    .size(10.dp)
                    .clip(RoundedCornerShape(3.dp))
                    .background(heatmapCellColor(level))
            )
        }
        Text(
            text = "More",
            style = MaterialTheme.typography.labelSmall,
            color = TempoOnSurfaceMuted.copy(alpha = 0.75f)
        )
    }
}

@Composable
private fun HeatmapDayCell(
    cell: ReviewMonthCellUiModel,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val bgColor = heatmapCellColor(cell.intensityLevel)
    val textColor = when {
        cell.intensityLevel >= 3 -> TempoBg
        cell.isToday -> TempoFocusAccent
        else -> TempoOnSurface
    }
    val cellShape = RoundedCornerShape(9.dp)

    val cellModifier = modifier
        .aspectRatio(1f)
        .alpha(if (cell.isFuture) 0.3f else 1f)
        .clip(cellShape)
        .background(bgColor)
        .border(
            width = if (cell.isToday) 1.5.dp else 0.6.dp,
            color = if (cell.isToday) TempoOnSurface else TempoOutline.copy(alpha = 0.45f),
            shape = cellShape
        )
        .let { base ->
            if (!cell.isFuture) base.clickable(onClick = onClick) else base
        }

    Box(
        modifier = cellModifier,
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = cell.dayOfMonth.toString(),
            style = MaterialTheme.typography.labelSmall.copy(
                fontWeight = if (cell.isToday || cell.intensityLevel >= 3) FontWeight.SemiBold else FontWeight.Normal
            ),
            color = textColor
        )
    }
}

@Composable
private fun heatmapCellColor(level: Int): Color = when (level) {
    0 -> TempoSurfaceVariant
    1 -> TempoFocusAccent.copy(alpha = 0.24f).compositeOver(TempoSurface)
    2 -> TempoFocusAccent.copy(alpha = 0.46f).compositeOver(TempoSurface)
    3 -> TempoFocusAccent.copy(alpha = 0.72f).compositeOver(TempoSurface)
    else -> TempoFocusAccent
}

@Composable
private fun CategoryBreakdownCard(
    categories: List<ReviewCategoryBreakdownUiModel>,
    plannedLabel: String
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        color = TempoSurface,
        shape = RoundedCornerShape(18.dp),
        border = BorderStroke(1.dp, TempoOutline)
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "CATEGORIES",
                    style = MaterialTheme.typography.labelSmall,
                    color = TempoOnSurfaceMuted
                )
                Text(
                    text = "Plan $plannedLabel",
                    style = MaterialTheme.typography.labelSmall,
                    color = TempoOnSurfaceMuted
                )
            }

            if (categories.isEmpty()) {
                Text(
                    text = "No category activity recorded in this period.",
                    style = MaterialTheme.typography.bodySmall,
                    color = TempoOnSurfaceMuted
                )
            } else {
                categories.forEach { item ->
                    CategoryBreakdownRow(item = item)
                }
            }
        }
    }
}

@Composable
private fun CategoryBreakdownRow(
    item: ReviewCategoryBreakdownUiModel
) {
    val barColor = item.colorArgb?.let { Color(it) } ?: TempoOnSurfaceMuted
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.weight(1f)
            ) {
                Box(
                    modifier = Modifier
                        .size(9.dp)
                        .clip(CircleShape)
                        .background(barColor)
                )
                Text(
                    text = item.category,
                    style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                    color = TempoOnSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "${item.completedTasksCount}/${item.totalTasksCount}",
                    style = MaterialTheme.typography.labelSmall,
                    color = TempoOnSurfaceMuted
                )
            }
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = "${item.focusLabel} · ${item.sharePercentLabel}",
                style = MaterialTheme.typography.labelMedium,
                color = TempoOnSurface
            )
        }

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(8.dp)
                .clip(RoundedCornerShape(999.dp))
                .background(TempoSurfaceVariant)
        ) {
            if (item.shareFraction > 0f) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth(item.shareFraction.coerceIn(0.03f, 1f))
                        .fillMaxHeight()
                        .clip(RoundedCornerShape(999.dp))
                        .background(barColor)
                )
            }
        }
    }
}

@Composable
private fun EmptyReviewCard(message: String) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        color = TempoSurface,
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(1.dp, TempoOutline)
    ) {
        Text(
            text = message,
            style = MaterialTheme.typography.bodyMedium,
            color = TempoOnSurfaceMuted,
            modifier = Modifier.padding(18.dp)
        )
    }
}

@Composable
private fun DeviationBadge(
    label: String,
    isLag: Boolean,
    isLead: Boolean
) {
    val (container, content) = when {
        isLag -> TempoLagContainer to TempoLagAccent
        isLead -> TempoFocusContainer to TempoFocusAccent
        else -> TempoSurfaceVariant to TempoOnSurfaceMuted
    }
    Surface(
        color = container,
        shape = RoundedCornerShape(8.dp)
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
            color = content,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
        )
    }
}
