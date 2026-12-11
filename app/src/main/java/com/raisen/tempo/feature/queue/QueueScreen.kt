package com.raisen.tempo.feature.queue

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateIntAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.FactCheck
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ChevronLeft
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.DragHandle
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import com.raisen.tempo.domain.engine.DayBounds
import com.raisen.tempo.domain.engine.DaySchedulePlanner
import com.raisen.tempo.domain.engine.OccupiedInterval
import com.raisen.tempo.domain.model.PlaybackPhase
import com.raisen.tempo.domain.model.TaskStatus
import com.raisen.tempo.feature.tempo.CategoryOptionUiModel
import com.raisen.tempo.feature.tempo.DayBarChipUiModel
import com.raisen.tempo.feature.tempo.DayTimelineUiModel
import com.raisen.tempo.feature.tempo.DeleteTaskDialogState
import com.raisen.tempo.feature.tempo.DurationFormatter
import com.raisen.tempo.feature.tempo.QueueTaskUiModel
import com.raisen.tempo.feature.tempo.TempoUiState
import com.raisen.tempo.feature.tempo.TempoViewModel
import com.raisen.tempo.feature.tempo.TimelineMinuteRange
import com.raisen.tempo.ui.theme.TempoBg
import com.raisen.tempo.ui.theme.TempoFocusAccent
import com.raisen.tempo.ui.theme.TempoFocusContainer
import com.raisen.tempo.ui.theme.TempoIdleAccent
import com.raisen.tempo.ui.theme.TempoLagAccent
import com.raisen.tempo.ui.theme.TempoLagContainer
import com.raisen.tempo.ui.theme.TempoOnSurface
import com.raisen.tempo.ui.theme.TempoOnSurfaceMuted
import com.raisen.tempo.ui.theme.TempoOutline
import com.raisen.tempo.ui.theme.TempoSurface
import com.raisen.tempo.ui.theme.TempoSurfaceVariant
import kotlinx.coroutines.delay
import kotlin.math.roundToInt

private val HOUR_HEIGHT = 120.dp
private val LEFT_GUTTER_WIDTH = 52.dp
private val MIN_STANDALONE_BLOCK_HEIGHT = 20.dp
private val BLOCK_VERTICAL_INSET = 1.dp
private const val MINUTES_PER_DAY = 24 * 60

@Composable
fun QueueScreen(
    uiState: TempoUiState,
    onSelectDate: (Long) -> Unit,
    onPreviousDay: () -> Unit,
    onNextDay: () -> Unit,
    onJumpToToday: () -> Unit,
    onOpenCreateTaskDialog: (Int?) -> Unit,
    onDismissCreateTaskDialog: () -> Unit,
    onCreateDateChanged: (Long) -> Unit,
    onCreateStartTimeChanged: (Int) -> Unit,
    onTitleChanged: (String) -> Unit,
    onCategorySelected: (String) -> Unit,
    onDurationMinutesChanged: (String) -> Unit,
    onDurationPresetSelected: (Int) -> Unit,
    onAddTask: () -> Unit,
    onRescheduleTask: (String, Int) -> Unit,
    onOpenEditTask: (String) -> Unit,
    onEditTaskDateChanged: (Long) -> Unit,
    onEditTaskStartTimeChanged: (Int) -> Unit,
    onEditTaskTitleChanged: (String) -> Unit,
    onEditTaskCategorySelected: (String) -> Unit,
    onEditTaskDurationMinutesChanged: (String) -> Unit,
    onEditTaskDurationPresetSelected: (Int) -> Unit,
    onDismissEditTask: () -> Unit,
    onSaveEditedTask: () -> Unit,
    onPlayTaskNow: (String) -> Unit,
    onDeleteTaskRequested: (String) -> Unit,
    onConfirmDeleteTask: () -> Unit,
    onDismissDeleteTask: () -> Unit,
    onOpenDailyReview: () -> Unit,
    modifier: Modifier = Modifier
) {
    val dayTimeline = uiState.dayTimeline

    if (uiState.form.isDialogOpen) {
        TimeBlockEditorBottomSheet(
            sheetTitle = "New Time Block",
            confirmButtonLabel = "Add Block",
            isActiveTask = false,
            minDateEpochDay = dayTimeline.todayEpochDay,
            scheduledDateEpochDay = uiState.form.scheduledDateEpochDay,
            scheduledDateLabel = uiState.form.scheduledDateLabel,
            startMinuteOfDay = uiState.form.startMinuteOfDay,
            startTimeLabel = uiState.form.startTimeLabel,
            endTimeLabel = uiState.form.endTimeLabel,
            durationPreviewLabel = uiState.form.durationPreviewLabel,
            resolvedTimeHint = uiState.form.resolvedTimeHint,
            slotError = uiState.form.slotError,
            title = uiState.form.title,
            selectedCategory = uiState.form.selectedCategory,
            selectedCategoryColorArgb = uiState.form.selectedCategoryColorArgb,
            durationMinutesText = uiState.form.durationMinutesText,
            durationError = uiState.form.durationError,
            isConfirmEnabled = uiState.form.isSubmitEnabled,
            categories = uiState.availableCategories,
            durationPresets = uiState.durationPresetsMinutes,
            onDateChanged = onCreateDateChanged,
            onStartTimeChanged = onCreateStartTimeChanged,
            onTitleChanged = onTitleChanged,
            onCategorySelected = onCategorySelected,
            onDurationMinutesChanged = onDurationMinutesChanged,
            onDurationPresetSelected = onDurationPresetSelected,
            onConfirm = onAddTask,
            onPlayNow = null,
            onDelete = null,
            onDismiss = onDismissCreateTaskDialog
        )
    }

    uiState.editTaskDialog?.let { dialog ->
        TimeBlockEditorBottomSheet(
            sheetTitle = if (dialog.isActiveTask) "Edit Active Block" else "Edit Time Block",
            confirmButtonLabel = "Save Changes",
            isActiveTask = dialog.isActiveTask,
            minDateEpochDay = dayTimeline.todayEpochDay,
            scheduledDateEpochDay = dialog.scheduledDateEpochDay,
            scheduledDateLabel = dialog.scheduledDateLabel,
            startMinuteOfDay = dialog.startMinuteOfDay,
            startTimeLabel = dialog.startTimeLabel,
            endTimeLabel = dialog.endTimeLabel,
            durationPreviewLabel = dialog.durationPreviewLabel,
            resolvedTimeHint = dialog.resolvedTimeHint,
            slotError = dialog.slotError,
            title = dialog.title,
            selectedCategory = dialog.selectedCategory,
            selectedCategoryColorArgb = dialog.selectedCategoryColorArgb,
            durationMinutesText = dialog.durationMinutesText,
            durationError = dialog.durationError,
            isConfirmEnabled = dialog.isSaveEnabled,
            categories = uiState.availableCategories,
            durationPresets = uiState.durationPresetsMinutes,
            onDateChanged = onEditTaskDateChanged,
            onStartTimeChanged = onEditTaskStartTimeChanged,
            onTitleChanged = onEditTaskTitleChanged,
            onCategorySelected = onEditTaskCategorySelected,
            onDurationMinutesChanged = onEditTaskDurationMinutesChanged,
            onDurationPresetSelected = onEditTaskDurationPresetSelected,
            onConfirm = onSaveEditedTask,
            onPlayNow = if (dialog.canPlayNow) {
                { onPlayTaskNow(dialog.taskId) }
            } else {
                null
            },
            onDelete = { onDeleteTaskRequested(dialog.taskId) },
            onDismiss = onDismissEditTask
        )
    }

    uiState.deleteTaskDialog?.let { dialog ->
        DeleteTaskDialog(
            dialog = dialog,
            onConfirm = onConfirmDeleteTask,
            onDismiss = onDismissDeleteTask
        )
    }

    Box(modifier = modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(top = 14.dp)
        ) {
            QueueHeader(
                dateTitle = dayTimeline.selectedDateTitle,
                pendingCount = dayTimeline.pendingCount,
                completedCount = dayTimeline.completedCount,
                isSelectedToday = dayTimeline.isSelectedToday,
                isPastDay = dayTimeline.isPastDay,
                onJumpToToday = onJumpToToday,
                onOpenDailyReview = onOpenDailyReview,
                modifier = Modifier.padding(horizontal = 20.dp)
            )

            Spacer(modifier = Modifier.height(10.dp))

            DayBarStrip(
                chips = dayTimeline.dayChips,
                onSelectDate = onSelectDate,
                onPreviousDay = onPreviousDay,
                onNextDay = onNextDay,
                modifier = Modifier.padding(horizontal = 16.dp)
            )

            Spacer(modifier = Modifier.height(10.dp))
            HorizontalDivider(color = TempoOutline)

            DayTimelineCanvas(
                dayTimeline = dayTimeline,
                onTapEmptySlot = { minuteOfDay -> onOpenCreateTaskDialog(minuteOfDay) },
                onRescheduleTask = onRescheduleTask,
                onEditTask = onOpenEditTask,
                onDeleteTask = onDeleteTaskRequested,
                modifier = Modifier.weight(1f)
            )
        }

        if (dayTimeline.canAddBlocks) {
            FloatingActionButton(
                onClick = { onOpenCreateTaskDialog(null) },
                containerColor = TempoFocusAccent,
                contentColor = TempoBg,
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(20.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.Add,
                    contentDescription = "Add time block"
                )
            }
        }
    }
}

@Composable
private fun QueueHeader(
    dateTitle: String,
    pendingCount: Int,
    completedCount: Int,
    isSelectedToday: Boolean,
    isPastDay: Boolean,
    onJumpToToday: () -> Unit,
    onOpenDailyReview: () -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Row(
                modifier = Modifier.height(34.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = "Queue",
                    style = MaterialTheme.typography.headlineSmall,
                    color = TempoOnSurface
                )
                if (!isSelectedToday) {
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(999.dp))
                            .background(TempoFocusContainer)
                            .border(
                                width = 1.dp,
                                color = TempoFocusAccent.copy(alpha = 0.45f),
                                shape = RoundedCornerShape(999.dp)
                            )
                            .clickable(onClick = onJumpToToday)
                            .padding(horizontal = 9.dp, vertical = 3.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "Today",
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                            color = TempoFocusAccent
                        )
                    }
                }
            }
            val subtitle = if (isPastDay) {
                "$dateTitle · $completedCount done · History"
            } else {
                "$dateTitle · $pendingCount up next · $completedCount done"
            }
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = TempoOnSurfaceMuted,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }

        Spacer(modifier = Modifier.width(8.dp))

        HeaderActionChip(
            icon = Icons.AutoMirrored.Rounded.FactCheck,
            label = "Review",
            onClick = onOpenDailyReview
        )
    }
}

@Composable
private fun HeaderActionChip(
    icon: ImageVector,
    label: String,
    onClick: () -> Unit
) {
    Surface(
        onClick = onClick,
        color = TempoSurface,
        shape = RoundedCornerShape(12.dp),
        border = BorderStroke(1.dp, TempoOutline)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = TempoFocusAccent,
                modifier = Modifier.size(16.dp)
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge,
                color = TempoOnSurface
            )
        }
    }
}

@Composable
private fun DayBarStrip(
    chips: List<DayBarChipUiModel>,
    onSelectDate: (Long) -> Unit,
    onPreviousDay: () -> Unit,
    onNextDay: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        color = TempoSurface,
        shape = RoundedCornerShape(18.dp),
        border = BorderStroke(1.dp, TempoOutline.copy(alpha = 0.7f))
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 4.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(30.dp)
                    .clip(CircleShape)
                    .clickable(onClick = onPreviousDay),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Rounded.ChevronLeft,
                    contentDescription = "Previous day",
                    tint = TempoOnSurfaceMuted,
                    modifier = Modifier.size(20.dp)
                )
            }

            Row(
                modifier = Modifier.weight(1f),
                horizontalArrangement = Arrangement.spacedBy(3.dp)
            ) {
                chips.forEach { chip ->
                    val targetBg = when {
                        chip.isSelected -> TempoFocusContainer
                        chip.isToday -> TempoSurfaceVariant.copy(alpha = 0.85f)
                        else -> Color.Transparent
                    }
                    val targetBorder = when {
                        chip.isSelected -> TempoFocusAccent.copy(alpha = 0.65f)
                        chip.isToday -> TempoOutline.copy(alpha = 0.7f)
                        else -> Color.Transparent
                    }
                    val animatedBg by animateColorAsState(
                        targetValue = targetBg,
                        animationSpec = tween(durationMillis = 160),
                        label = "day-chip-bg"
                    )
                    val animatedBorder by animateColorAsState(
                        targetValue = targetBorder,
                        animationSpec = tween(durationMillis = 160),
                        label = "day-chip-border"
                    )
                    val chipShape = RoundedCornerShape(12.dp)

                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .clip(chipShape)
                            .background(animatedBg)
                            .border(
                                width = if (chip.isSelected || chip.isToday) 1.dp else 0.dp,
                                color = animatedBorder,
                                shape = chipShape
                            )
                            .clickable { onSelectDate(chip.epochDay) }
                            .padding(vertical = 7.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(3.dp)
                    ) {
                        Text(
                            text = chip.dayOfWeekShort,
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontWeight = if (chip.isSelected) FontWeight.SemiBold else FontWeight.Normal
                            ),
                            color = when {
                                chip.isSelected -> TempoFocusAccent
                                chip.isToday -> TempoOnSurface
                                else -> TempoOnSurfaceMuted
                            },
                            maxLines = 1
                        )
                        Text(
                            text = chip.dayOfMonth,
                            style = MaterialTheme.typography.titleSmall.copy(
                                fontWeight = if (chip.isSelected || chip.isToday) FontWeight.SemiBold else FontWeight.Medium
                            ),
                            color = when {
                                chip.isSelected -> TempoOnSurface
                                chip.isToday -> TempoFocusAccent
                                else -> TempoOnSurfaceMuted
                            },
                            maxLines = 1
                        )
                        Box(
                            modifier = Modifier
                                .size(5.dp)
                                .clip(CircleShape)
                                .background(
                                    if (chip.hasBlocks) {
                                        if (chip.isSelected || chip.isToday) {
                                            TempoFocusAccent
                                        } else {
                                            TempoOnSurfaceMuted.copy(alpha = 0.6f)
                                        }
                                    } else {
                                        Color.Transparent
                                    }
                                )
                        )
                    }
                }
            }

            Box(
                modifier = Modifier
                    .size(30.dp)
                    .clip(CircleShape)
                    .clickable(onClick = onNextDay),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Rounded.ChevronRight,
                    contentDescription = "Next day",
                    tint = TempoOnSurfaceMuted,
                    modifier = Modifier.size(20.dp)
                )
            }
        }
    }
}

@Composable
private fun DayTimelineCanvas(
    dayTimeline: DayTimelineUiModel,
    onTapEmptySlot: (Int) -> Unit,
    onRescheduleTask: (String, Int) -> Unit,
    onEditTask: (String) -> Unit,
    onDeleteTask: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val density = LocalDensity.current
    val hourHeightPx = with(density) { HOUR_HEIGHT.toPx() }
    val scrollState = rememberScrollState()

    var draggedTaskId by remember { mutableStateOf<String?>(null) }
    var draggedPreviewMinute by remember { mutableIntStateOf(0) }
    var pendingDropOverrides by remember { mutableStateOf<Map<String, Int>>(emptyMap()) }

    LaunchedEffect(dayTimeline.selectedDateEpochDay) {
        draggedTaskId = null
        pendingDropOverrides = emptyMap()
        val targetMinute = when {
            dayTimeline.nowMinuteOfDay != null -> (dayTimeline.nowMinuteOfDay.toInt() - 90).coerceAtLeast(0)
            dayTimeline.blocks.isNotEmpty() -> (dayTimeline.blocks.first().startMinuteOfDay - 60).coerceAtLeast(0)
            else -> 8 * 60
        }
        val targetScrollPx = ((targetMinute / 60f) * hourHeightPx).roundToInt()
        scrollState.scrollTo(targetScrollPx)
    }

    // Clear optimistic drop overrides once Room/ViewModel emits the updated persisted startMinute
    LaunchedEffect(dayTimeline.blocks, pendingDropOverrides) {
        if (pendingDropOverrides.isEmpty()) return@LaunchedEffect
        val blockStartById = dayTimeline.blocks.associate { it.id to it.startMinuteOfDay }
        val remaining = pendingDropOverrides.filter { (id, targetMinute) ->
            val persisted = blockStartById[id]
            persisted != null && persisted != targetMinute
        }
        if (remaining.size != pendingDropOverrides.size) {
            pendingDropOverrides = remaining
        } else {
            // Safety fallback in case a reschedule was rejected or unchanged
            delay(500L)
            pendingDropOverrides = emptyMap()
        }
    }

    val effectiveOccupiedRanges = remember(dayTimeline.occupiedRanges, pendingDropOverrides) {
        if (pendingDropOverrides.isEmpty()) {
            dayTimeline.occupiedRanges
        } else {
            dayTimeline.occupiedRanges.map { range ->
                val overrideStart = pendingDropOverrides[range.taskId]
                if (overrideStart != null) {
                    val duration = range.endMinute - range.startMinute
                    range.copy(
                        startMinute = overrideStart,
                        endMinute = (overrideStart + duration).coerceAtMost(MINUTES_PER_DAY)
                    )
                } else {
                    range
                }
            }
        }
    }

    val latestOccupiedRanges by rememberUpdatedState(effectiveOccupiedRanges)
    val latestOnReschedule by rememberUpdatedState(onRescheduleTask)
    val latestOnTapEmpty by rememberUpdatedState(onTapEmptySlot)
    val latestCanAddBlocks by rememberUpdatedState(dayTimeline.canAddBlocks)

    Box(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(scrollState)
            .padding(top = 8.dp, bottom = 96.dp, end = 14.dp)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(HOUR_HEIGHT * 24)
        ) {
            // 24-hour background grid
            Column(modifier = Modifier.fillMaxSize()) {
                for (hour in 0 until 24) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(HOUR_HEIGHT)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxSize(),
                            verticalAlignment = Alignment.Top
                        ) {
                            Text(
                                text = "%02d:00".format(hour),
                                style = MaterialTheme.typography.labelSmall,
                                color = TempoOnSurfaceMuted,
                                modifier = Modifier
                                    .width(LEFT_GUTTER_WIDTH)
                                    .padding(end = 8.dp)
                            )
                            Box(modifier = Modifier.weight(1f).fillMaxHeight()) {
                                HorizontalDivider(
                                    color = TempoOutline.copy(alpha = 0.55f),
                                    thickness = 1.dp,
                                    modifier = Modifier.align(Alignment.TopStart)
                                )
                                HorizontalDivider(
                                    color = TempoOutline.copy(alpha = 0.22f),
                                    thickness = 0.5.dp,
                                    modifier = Modifier.align(Alignment.CenterStart)
                                )
                            }
                        }
                    }
                }
            }

            // Interactive day-grid column (tap empty space to create block + positioned blocks)
            val verticalInsetPx = with(density) { BLOCK_VERTICAL_INSET.roundToPx() }
            val minStandaloneHeightPx = with(density) { MIN_STANDALONE_BLOCK_HEIGHT.roundToPx() }
            val minAbsoluteHeightPx = with(density) { 16.dp.roundToPx() }

            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(start = LEFT_GUTTER_WIDTH)
                    .pointerInput(dayTimeline.selectedDateEpochDay, hourHeightPx) {
                        detectTapGestures { offset ->
                            if (!latestCanAddBlocks) return@detectTapGestures
                            val rawMinute = ((offset.y / hourHeightPx) * 60f).toInt()
                            val snappedMinute = ((rawMinute / DaySchedulePlanner.SNAP_MINUTES) *
                                DaySchedulePlanner.SNAP_MINUTES)
                                .coerceIn(0, MINUTES_PER_DAY - DaySchedulePlanner.SNAP_MINUTES)
                            latestOnTapEmpty(snappedMinute)
                        }
                    }
            ) {
                dayTimeline.blocks.forEach { block ->
                    key(block.id) {
                        val isDragged = draggedTaskId == block.id
                        val latestBlock by rememberUpdatedState(block)
                        val settledStartMinute = pendingDropOverrides[block.id] ?: block.startMinuteOfDay
                        val latestSettledStartMinute by rememberUpdatedState(settledStartMinute)

                        val layoutMetrics = computeBlockLayoutMetrics(
                            taskId = block.id,
                            startMinute = settledStartMinute,
                            durationMinutes = block.expectedDurationMinutes,
                            occupiedRanges = effectiveOccupiedRanges,
                            hourHeightPx = hourHeightPx,
                            verticalInsetPx = verticalInsetPx,
                            minStandaloneHeightPx = minStandaloneHeightPx,
                            minAbsoluteHeightPx = minAbsoluteHeightPx
                        )
                        val cardHeightDp = with(density) { layoutMetrics.cardHeightPx.toDp() }

                        // Stationary pointerInput on the non-moving base card prevents coordinate feedback jitter
                        val dragHandleModifier = if (block.canDrag) {
                            Modifier.pointerInput(block.id, hourHeightPx) {
                                var cumulativeDragY = 0f
                                var startMinuteAtDragBegin = 0
                                var durationAtDragBegin = 0

                                detectDragGestures(
                                    onDragStart = {
                                        val current = latestBlock
                                        val startMin = latestSettledStartMinute
                                        cumulativeDragY = 0f
                                        startMinuteAtDragBegin = startMin
                                        durationAtDragBegin = current.expectedDurationMinutes
                                        draggedTaskId = current.id
                                        draggedPreviewMinute = startMin
                                    },
                                    onDrag = { change, dragAmount ->
                                        val current = latestBlock
                                        if (draggedTaskId != current.id) return@detectDragGestures
                                        change.consume()
                                        cumulativeDragY += dragAmount.y
                                        val deltaMinutes = ((cumulativeDragY / hourHeightPx) * 60f).roundToInt()
                                        val maxStart = (MINUTES_PER_DAY - durationAtDragBegin).coerceAtLeast(0)
                                        val rawDesired = (startMinuteAtDragBegin + deltaMinutes)
                                            .coerceIn(0, maxStart)
                                        val snappedDesired = ((rawDesired + 7) / DaySchedulePlanner.SNAP_MINUTES) *
                                            DaySchedulePlanner.SNAP_MINUTES

                                        val clampedMinute = clampMinuteToFreeSlot(
                                            desiredMinute = snappedDesired,
                                            durationMinutes = durationAtDragBegin,
                                            taskId = current.id,
                                            occupiedRanges = latestOccupiedRanges
                                        )
                                        if (clampedMinute != null) {
                                            draggedPreviewMinute = clampedMinute
                                        }
                                    },
                                    onDragEnd = {
                                        val current = latestBlock
                                        val finalMinute = draggedPreviewMinute
                                        val initialMinute = startMinuteAtDragBegin
                                        if (finalMinute != initialMinute) {
                                            pendingDropOverrides = pendingDropOverrides + (current.id to finalMinute)
                                            latestOnReschedule(current.id, finalMinute)
                                        }
                                        draggedTaskId = null
                                    },
                                    onDragCancel = {
                                        draggedTaskId = null
                                    }
                                )
                            }
                        } else {
                            Modifier
                        }

                        CalendarBlockCard(
                            block = block,
                            cardHeightDp = cardHeightDp,
                            isDragged = false,
                            previewStartMinute = if (pendingDropOverrides.containsKey(block.id)) {
                                settledStartMinute
                            } else {
                                null
                            },
                            dragHandleModifier = dragHandleModifier,
                            onEdit = { onEditTask(block.id) },
                            onDelete = { onDeleteTask(block.id) },
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 4.dp)
                                .offset { IntOffset(0, layoutMetrics.cardTopPx) }
                                .height(cardHeightDp)
                                .alpha(if (isDragged) 0.25f else 1f)
                                .zIndex(if (block.status == TaskStatus.ACTIVE) 2f else 1f)
                        )
                    }
                }

                // Smooth floating preview card while dragging (decoupled from stationary pointerInput)
                val activeDraggedBlock = draggedTaskId?.let { id ->
                    dayTimeline.blocks.firstOrNull { it.id == id }
                }
                if (activeDraggedBlock != null) {
                    val previewMetrics = computeBlockLayoutMetrics(
                        taskId = activeDraggedBlock.id,
                        startMinute = draggedPreviewMinute,
                        durationMinutes = activeDraggedBlock.expectedDurationMinutes,
                        occupiedRanges = effectiveOccupiedRanges,
                        hourHeightPx = hourHeightPx,
                        verticalInsetPx = verticalInsetPx,
                        minStandaloneHeightPx = minStandaloneHeightPx,
                        minAbsoluteHeightPx = minAbsoluteHeightPx
                    )
                    val animatedTopPx by animateIntAsState(
                        targetValue = previewMetrics.cardTopPx,
                        animationSpec = spring(
                            dampingRatio = Spring.DampingRatioNoBouncy,
                            stiffness = Spring.StiffnessHigh
                        ),
                        label = "drag-preview-top"
                    )
                    val previewHeightDp = with(density) { previewMetrics.cardHeightPx.toDp() }

                    CalendarBlockCard(
                        block = activeDraggedBlock,
                        cardHeightDp = previewHeightDp,
                        isDragged = true,
                        previewStartMinute = draggedPreviewMinute,
                        dragHandleModifier = Modifier,
                        onEdit = {},
                        onDelete = {},
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 4.dp)
                            .offset { IntOffset(0, animatedTopPx) }
                            .height(previewHeightDp)
                            .zIndex(5f)
                    )
                }
            }

            // Live Now horizontal indicator on today
            val nowMinute = dayTimeline.nowMinuteOfDay
            val nowLabel = dayTimeline.nowTimeLabel
            if (nowMinute != null && nowLabel != null) {
                val nowOffsetPx = ((nowMinute / 60f) * hourHeightPx).roundToInt()
                val nowHalfBadgePx = with(density) { 9.dp.roundToPx() }
                NowIndicatorLine(
                    timeLabel = nowLabel,
                    modifier = Modifier
                        .fillMaxWidth()
                        .offset { IntOffset(0, nowOffsetPx - nowHalfBadgePx) }
                        .zIndex(4f)
                )
            }
        }
    }
}

private data class BlockLayoutMetrics(
    val cardTopPx: Int,
    val cardHeightPx: Int
)

private fun computeBlockLayoutMetrics(
    taskId: String,
    startMinute: Int,
    durationMinutes: Int,
    occupiedRanges: List<TimelineMinuteRange>,
    hourHeightPx: Float,
    verticalInsetPx: Int,
    minStandaloneHeightPx: Int,
    minAbsoluteHeightPx: Int
): BlockLayoutMetrics {
    val endMinute = (startMinute + durationMinutes).coerceAtMost(MINUTES_PER_DAY)
    val slotTopPx = ((startMinute / 60f) * hourHeightPx).roundToInt()
    val slotBottomPx = ((endMinute / 60f) * hourHeightPx).roundToInt()
    val exactSlotHeightPx = (slotBottomPx - slotTopPx).coerceAtLeast(minAbsoluteHeightPx)

    val nextBlockStartMinute = occupiedRanges
        .asSequence()
        .filter { it.taskId != taskId && it.startMinute >= endMinute }
        .minOfOrNull { it.startMinute }
        ?: MINUTES_PER_DAY
    val maxAllowedHeightPx = (((nextBlockStartMinute / 60f) * hourHeightPx).roundToInt() - slotTopPx)
        .coerceAtLeast(exactSlotHeightPx)

    val visualSlotHeightPx = exactSlotHeightPx.coerceAtLeast(
        minOf(minStandaloneHeightPx, maxAllowedHeightPx)
    )
    return BlockLayoutMetrics(
        cardTopPx = slotTopPx + verticalInsetPx,
        cardHeightPx = (visualSlotHeightPx - verticalInsetPx * 2).coerceAtLeast(minAbsoluteHeightPx)
    )
}

private fun clampMinuteToFreeSlot(
    desiredMinute: Int,
    durationMinutes: Int,
    taskId: String,
    occupiedRanges: List<TimelineMinuteRange>
): Int? {
    val dayBounds = DayBounds(startMillis = 0L, endMillis = MINUTES_PER_DAY.toLong())
    val occupied = occupiedRanges
        .filterNot { it.taskId == taskId }
        .map { range ->
            OccupiedInterval(
                taskId = range.taskId,
                startMillis = range.startMinute.toLong(),
                endMillis = range.endMinute.toLong()
            )
        }
    return DaySchedulePlanner.resolveNonOverlappingStart(
        desiredStartMillis = desiredMinute.toLong(),
        durationMillis = durationMinutes.toLong(),
        dayBounds = dayBounds,
        occupied = occupied
    )?.toInt()
}

@Composable
private fun NowIndicatorLine(
    timeLabel: String,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .width(LEFT_GUTTER_WIDTH)
                .padding(end = 4.dp),
            contentAlignment = Alignment.CenterEnd
        ) {
            Surface(
                color = TempoLagAccent,
                shape = RoundedCornerShape(6.dp)
            ) {
                Text(
                    text = timeLabel,
                    style = MaterialTheme.typography.labelSmall,
                    color = TempoBg,
                    modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp)
                )
            }
        }
        Box(
            modifier = Modifier
                .size(8.dp)
                .clip(CircleShape)
                .background(TempoLagAccent)
        )
        Box(
            modifier = Modifier
                .weight(1f)
                .height(2.dp)
                .background(TempoLagAccent)
        )
    }
}

@Composable
private fun CalendarBlockCard(
    block: QueueTaskUiModel,
    cardHeightDp: androidx.compose.ui.unit.Dp,
    isDragged: Boolean,
    previewStartMinute: Int?,
    dragHandleModifier: Modifier,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
    modifier: Modifier = Modifier
) {
    val isActive = block.status == TaskStatus.ACTIVE
    val isCompleted = block.status == TaskStatus.COMPLETED
    val isUltraCompact = cardHeightDp < 25.dp
    val isCompact = cardHeightDp < 54.dp
    val categoryAccent = block.categoryColorArgb?.let { Color(it) } ?: TempoOnSurfaceMuted

    val containerColor = categoryAccent
        .copy(
            alpha = when {
                isDragged -> 0.28f
                isActive -> 0.22f
                isCompleted -> 0.08f
                else -> 0.14f
            }
        )
        .compositeOver(TempoSurface)

    val borderColor = when {
        isDragged -> TempoFocusAccent
        isActive -> categoryAccent.copy(alpha = 0.85f)
        isCompleted -> TempoOutline.copy(alpha = 0.7f)
        else -> categoryAccent.copy(alpha = 0.45f)
    }

    val displayedTimeRange = if (previewStartMinute != null) {
        val endMinute = (previewStartMinute + block.expectedDurationMinutes).coerceAtMost(MINUTES_PER_DAY)
        "${DurationFormatter.formatMinuteOfDay(previewStartMinute)}–${DurationFormatter.formatMinuteOfDay(endMinute)}"
    } else {
        "${block.startTimeLabel}–${block.endTimeLabel}"
    }

    Surface(
        modifier = modifier
            .then(if (block.canEdit) Modifier.clickable(onClick = onEdit) else Modifier),
        color = containerColor,
        shape = RoundedCornerShape(if (isUltraCompact) 8.dp else 12.dp),
        border = BorderStroke(
            width = if (isDragged || isActive) 1.5.dp else 1.dp,
            color = borderColor
        )
    ) {
        Row(modifier = Modifier.fillMaxSize()) {
            Box(
                modifier = Modifier
                    .width(4.dp)
                    .fillMaxHeight()
                    .background(categoryAccent.copy(alpha = if (isCompleted) 0.45f else 1f))
            )

            if (isCompact) {
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .padding(horizontal = if (isUltraCompact) 6.dp else 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(if (isUltraCompact) 4.dp else 6.dp)
                ) {
                    BlockLeadingIndicator(
                        status = block.status,
                        canDrag = block.canDrag,
                        isDragged = isDragged,
                        compact = isUltraCompact,
                        categoryAccent = categoryAccent,
                        dragHandleModifier = dragHandleModifier
                    )

                    Text(
                        text = block.displayTitle,
                        style = if (isUltraCompact) MaterialTheme.typography.labelMedium else MaterialTheme.typography.titleSmall,
                        color = if (isCompleted) TempoOnSurfaceMuted else TempoOnSurface,
                        textDecoration = if (isCompleted) TextDecoration.LineThrough else null,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )

                    Text(
                        text = displayedTimeRange,
                        style = MaterialTheme.typography.labelSmall,
                        color = if (isDragged) TempoFocusAccent else TempoOnSurfaceMuted,
                        maxLines = 1
                    )

                    if (block.deviationLabel != null && !isUltraCompact) {
                        DeviationPill(label = block.deviationLabel, isLag = block.isLag)
                    }

                    if (block.canDelete) {
                        IconButton(
                            onClick = onDelete,
                            modifier = Modifier.size(if (isUltraCompact) 20.dp else 24.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.DeleteOutline,
                                contentDescription = "Delete time block",
                                tint = TempoOnSurfaceMuted,
                                modifier = Modifier.size(if (isUltraCompact) 14.dp else 16.dp)
                            )
                        }
                    }
                }
            } else {
                val titleMaxLines = if (cardHeightDp >= 84.dp) 2 else 1
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .padding(horizontal = 10.dp, vertical = 6.dp),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f),
                        verticalAlignment = Alignment.Top,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        BlockLeadingIndicator(
                            status = block.status,
                            canDrag = block.canDrag,
                            isDragged = isDragged,
                            compact = false,
                            categoryAccent = categoryAccent,
                            dragHandleModifier = dragHandleModifier
                        )

                        Text(
                            text = block.displayTitle,
                            style = MaterialTheme.typography.titleMedium,
                            color = if (isCompleted) TempoOnSurfaceMuted else TempoOnSurface,
                            textDecoration = if (isCompleted) TextDecoration.LineThrough else null,
                            maxLines = titleMaxLines,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )

                        if (block.canDelete) {
                            IconButton(
                                onClick = onDelete,
                                modifier = Modifier.size(26.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.DeleteOutline,
                                    contentDescription = "Delete time block",
                                    tint = TempoOnSurfaceMuted,
                                    modifier = Modifier.size(17.dp)
                                )
                            }
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        val subtitle = buildString {
                            append(displayedTimeRange)
                            append(" · ")
                            append(block.plannedLabel)
                            if (block.hasCustomTitle && block.category.isNotBlank()) {
                                append(" · ")
                                append(block.category)
                            }
                            if (block.actualLabel != null) {
                                append(" · Fact ")
                                append(block.actualLabel)
                            }
                        }
                        Text(
                            text = subtitle,
                            style = MaterialTheme.typography.bodySmall,
                            color = if (isDragged) TempoFocusAccent else TempoOnSurfaceMuted,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )

                        if (block.deviationLabel != null) {
                            Spacer(modifier = Modifier.width(6.dp))
                            DeviationPill(label = block.deviationLabel, isLag = block.isLag)
                        } else if (isActive) {
                            Spacer(modifier = Modifier.width(6.dp))
                            Surface(
                                color = TempoSurfaceVariant,
                                shape = RoundedCornerShape(6.dp)
                            ) {
                                Text(
                                    text = "NOW",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = categoryAccent,
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun BlockLeadingIndicator(
    status: TaskStatus,
    canDrag: Boolean,
    isDragged: Boolean,
    compact: Boolean,
    categoryAccent: Color,
    dragHandleModifier: Modifier
) {
    if (canDrag) {
        Box(
            modifier = dragHandleModifier.size(if (compact) 20.dp else 28.dp),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = Icons.Rounded.DragHandle,
                contentDescription = "Drag to reschedule",
                tint = if (isDragged) TempoFocusAccent else TempoOnSurfaceMuted,
                modifier = Modifier.size(if (compact) 15.dp else 18.dp)
            )
        }
    } else {
        when (status) {
            TaskStatus.ACTIVE -> Icon(
                imageVector = Icons.Rounded.PlayArrow,
                contentDescription = "Active",
                tint = categoryAccent,
                modifier = Modifier.size(if (compact) 14.dp else 17.dp)
            )

            TaskStatus.COMPLETED -> Icon(
                imageVector = Icons.Rounded.CheckCircle,
                contentDescription = "Completed",
                tint = TempoOnSurfaceMuted,
                modifier = Modifier.size(if (compact) 14.dp else 16.dp)
            )

            TaskStatus.PENDING -> Unit
        }
    }
}

@Composable
private fun DeviationPill(
    label: String,
    isLag: Boolean
) {
    Surface(
        color = if (isLag) TempoLagContainer else TempoFocusContainer,
        shape = RoundedCornerShape(6.dp)
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = if (isLag) TempoLagAccent else TempoFocusAccent,
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun TimeBlockEditorBottomSheet(
    sheetTitle: String,
    confirmButtonLabel: String,
    isActiveTask: Boolean,
    minDateEpochDay: Long,
    scheduledDateEpochDay: Long,
    scheduledDateLabel: String,
    startMinuteOfDay: Int,
    startTimeLabel: String,
    endTimeLabel: String,
    durationPreviewLabel: String,
    resolvedTimeHint: String?,
    slotError: String?,
    title: String,
    selectedCategory: String,
    selectedCategoryColorArgb: Long,
    durationMinutesText: String,
    durationError: String?,
    isConfirmEnabled: Boolean,
    categories: List<CategoryOptionUiModel>,
    durationPresets: List<Int>,
    onDateChanged: (Long) -> Unit,
    onStartTimeChanged: (Int) -> Unit,
    onTitleChanged: (String) -> Unit,
    onCategorySelected: (String) -> Unit,
    onDurationMinutesChanged: (String) -> Unit,
    onDurationPresetSelected: (Int) -> Unit,
    onConfirm: () -> Unit,
    onPlayNow: (() -> Unit)?,
    onDelete: (() -> Unit)?,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val accentColor by animateColorAsState(
        targetValue = Color(selectedCategoryColorArgb),
        label = "bottom-sheet-accent"
    )
    var showTimePicker by remember { mutableStateOf(false) }

    if (showTimePicker) {
        val timePickerState = rememberTimePickerState(
            initialHour = (startMinuteOfDay / 60).coerceIn(0, 23),
            initialMinute = (startMinuteOfDay % 60).coerceIn(0, 59),
            is24Hour = true
        )
        AlertDialog(
            onDismissRequest = { showTimePicker = false },
            containerColor = TempoSurface,
            titleContentColor = TempoOnSurface,
            title = { Text("Start time") },
            text = { TimePicker(state = timePickerState) },
            confirmButton = {
                TextButton(
                    onClick = {
                        onStartTimeChanged(timePickerState.hour * 60 + timePickerState.minute)
                        showTimePicker = false
                    }
                ) {
                    Text("OK", color = accentColor)
                }
            },
            dismissButton = {
                TextButton(onClick = { showTimePicker = false }) {
                    Text("Cancel", color = TempoOnSurfaceMuted)
                }
            }
        )
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = TempoSurface,
        contentColor = TempoOnSurface,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
        dragHandle = { BottomSheetDefaults.DragHandle(color = TempoOutline) }
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .imePadding()
                .navigationBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 20.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // Sheet header with subtle category accent indicator
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = sheetTitle,
                    style = MaterialTheme.typography.headlineSmall,
                    color = TempoOnSurface
                )
                Surface(
                    color = accentColor.copy(alpha = 0.16f).compositeOver(TempoSurfaceVariant),
                    shape = RoundedCornerShape(999.dp),
                    border = BorderStroke(1.dp, accentColor.copy(alpha = 0.45f))
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(7.dp)
                                .clip(CircleShape)
                                .background(accentColor)
                        )
                        Text(
                            text = selectedCategory,
                            style = MaterialTheme.typography.labelMedium,
                            color = accentColor,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }

            // 1. Hero block: Category quick preset chips
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "CATEGORY",
                    style = MaterialTheme.typography.labelSmall,
                    color = TempoOnSurfaceMuted
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    categories.forEach { category ->
                        val isSelected = selectedCategory.equals(category.name, ignoreCase = true)
                        val chipColor = Color(category.colorArgb)
                        Surface(
                            onClick = { onCategorySelected(category.name) },
                            color = if (isSelected) {
                                chipColor.copy(alpha = 0.20f).compositeOver(TempoSurfaceVariant)
                            } else {
                                TempoSurfaceVariant
                            },
                            shape = RoundedCornerShape(14.dp),
                            border = BorderStroke(
                                width = if (isSelected) 1.5.dp else 1.dp,
                                color = if (isSelected) chipColor else TempoOutline
                            )
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(7.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(9.dp)
                                        .clip(CircleShape)
                                        .background(chipColor)
                                )
                                Text(
                                    text = category.name,
                                    style = MaterialTheme.typography.labelLarge,
                                    color = if (isSelected) TempoOnSurface else TempoOnSurfaceMuted
                                )
                            }
                        }
                    }
                }
            }

            // 2. Middle compact dark card: Live range preview + Date/Start Time + Duration presets
            Surface(
                modifier = Modifier.fillMaxWidth(),
                color = accentColor.copy(alpha = 0.05f).compositeOver(TempoSurfaceVariant),
                shape = RoundedCornerShape(20.dp),
                border = BorderStroke(1.dp, accentColor.copy(alpha = 0.22f).compositeOver(TempoOutline))
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    // Live range preview: HH:mm → HH:mm + total duration pill
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(
                                text = "TIME RANGE",
                                style = MaterialTheme.typography.labelSmall,
                                color = TempoOnSurfaceMuted
                            )
                            Text(
                                text = "$startTimeLabel → $endTimeLabel",
                                style = MaterialTheme.typography.titleLarge,
                                color = TempoOnSurface
                            )
                        }
                        Surface(
                            color = accentColor.copy(alpha = 0.16f).compositeOver(TempoSurface),
                            shape = RoundedCornerShape(10.dp),
                            border = BorderStroke(1.dp, accentColor.copy(alpha = 0.4f))
                        ) {
                            Text(
                                text = durationPreviewLabel,
                                style = MaterialTheme.typography.labelLarge,
                                color = accentColor,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                            )
                        }
                    }

                    if (!isActiveTask) {
                        HorizontalDivider(color = TempoOutline.copy(alpha = 0.65f))

                        // Date switcher row
                        val canGoToPreviousDay = scheduledDateEpochDay > minDateEpochDay
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            IconButton(
                                onClick = { onDateChanged(scheduledDateEpochDay - 1L) },
                                enabled = canGoToPreviousDay,
                                modifier = Modifier.size(34.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.ChevronLeft,
                                    contentDescription = "Previous day",
                                    tint = TempoOnSurfaceMuted.copy(
                                        alpha = if (canGoToPreviousDay) 1f else 0.3f
                                    ),
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                            Text(
                                text = scheduledDateLabel,
                                style = MaterialTheme.typography.titleSmall,
                                color = TempoOnSurface
                            )
                            IconButton(
                                onClick = { onDateChanged(scheduledDateEpochDay + 1L) },
                                modifier = Modifier.size(34.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.ChevronRight,
                                    contentDescription = "Next day",
                                    tint = TempoOnSurfaceMuted,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }

                        // Start time row: -15m | clickable HH:mm TimePicker | +15m
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Surface(
                                onClick = { onStartTimeChanged((startMinuteOfDay - 15).coerceAtLeast(0)) },
                                color = TempoSurface,
                                shape = RoundedCornerShape(12.dp),
                                border = BorderStroke(1.dp, TempoOutline)
                            ) {
                                Text(
                                    text = "-15m",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = TempoOnSurface,
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)
                                )
                            }

                            Surface(
                                onClick = { showTimePicker = true },
                                color = TempoSurface,
                                shape = RoundedCornerShape(12.dp),
                                border = BorderStroke(1.dp, accentColor.copy(alpha = 0.55f)),
                                modifier = Modifier.weight(1f)
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                    horizontalArrangement = Arrangement.Center,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Schedule,
                                        contentDescription = "Pick start time",
                                        tint = accentColor,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(
                                        text = startTimeLabel,
                                        style = MaterialTheme.typography.titleMedium,
                                        color = TempoOnSurface
                                    )
                                }
                            }

                            Surface(
                                onClick = {
                                    onStartTimeChanged(
                                        (startMinuteOfDay + 15).coerceAtMost(MINUTES_PER_DAY - 15)
                                    )
                                },
                                color = TempoSurface,
                                shape = RoundedCornerShape(12.dp),
                                border = BorderStroke(1.dp, TempoOutline)
                            ) {
                                Text(
                                    text = "+15m",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = TempoOnSurface,
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)
                                )
                            }
                        }

                        if (slotError != null) {
                            Text(
                                text = slotError,
                                style = MaterialTheme.typography.bodySmall,
                                color = TempoLagAccent
                            )
                        } else if (resolvedTimeHint != null) {
                            Text(
                                text = resolvedTimeHint,
                                style = MaterialTheme.typography.bodySmall,
                                color = TempoIdleAccent
                            )
                        }
                    }

                    HorizontalDivider(color = TempoOutline.copy(alpha = 0.65f))

                    // Duration presets: 15m, 30m, 45m, 1h, 1.5h, 2h + custom minutes input
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text(
                            text = "DURATION",
                            style = MaterialTheme.typography.labelSmall,
                            color = TempoOnSurfaceMuted
                        )

                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            durationPresets.chunked(3).forEach { rowPresets ->
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    rowPresets.forEach { minutes ->
                                        val isSelected = durationMinutesText == minutes.toString()
                                        CompactTogglePill(
                                            label = DurationFormatter.formatDurationPreset(minutes),
                                            selected = isSelected,
                                            accentColor = accentColor,
                                            onClick = { onDurationPresetSelected(minutes) },
                                            modifier = Modifier.weight(1f)
                                        )
                                    }
                                    repeat(3 - rowPresets.size) {
                                        Spacer(modifier = Modifier.weight(1f))
                                    }
                                }
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text(
                                    text = "Custom duration",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = TempoOnSurfaceMuted
                                )
                                Text(
                                    text = durationError ?: "Min ${TempoViewModel.MIN_DURATION_MINUTES}m",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (durationError != null) TempoLagAccent else TempoOnSurfaceMuted.copy(alpha = 0.72f)
                                )
                            }
                            OutlinedTextField(
                                value = durationMinutesText,
                                onValueChange = onDurationMinutesChanged,
                                singleLine = true,
                                isError = durationError != null,
                                suffix = {
                                    Text(
                                        text = "min",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = TempoOnSurfaceMuted
                                    )
                                },
                                shape = RoundedCornerShape(12.dp),
                                colors = OutlinedTextFieldDefaults.colors(
                                    focusedBorderColor = accentColor,
                                    unfocusedBorderColor = TempoOutline,
                                    errorBorderColor = TempoLagAccent,
                                    focusedContainerColor = TempoSurface,
                                    unfocusedContainerColor = TempoSurface
                                ),
                                keyboardOptions = KeyboardOptions(
                                    keyboardType = KeyboardType.Number,
                                    imeAction = ImeAction.Done
                                ),
                                keyboardActions = KeyboardActions(
                                    onDone = { if (isConfirmEnabled) onConfirm() }
                                ),
                                modifier = Modifier.width(120.dp)
                            )
                        }
                    }

                    if (isActiveTask) {
                        Text(
                            text = "Updating duration immediately recalculates remaining time or Lag without interrupting the timer.",
                            style = MaterialTheme.typography.bodySmall,
                            color = TempoOnSurfaceMuted
                        )
                    }
                }
            }

            // 3. Minimalist optional title input
            OutlinedTextField(
                value = title,
                onValueChange = onTitleChanged,
                label = { Text("Title (optional)") },
                placeholder = {
                    Text(
                        text = "Shown as \"$selectedCategory\" if left blank",
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                },
                supportingText = if (title.isNotEmpty()) {
                    {
                        Text(
                            text = "${title.length}/${TempoViewModel.MAX_TASK_TITLE_LENGTH}",
                            style = MaterialTheme.typography.labelSmall,
                            color = TempoOnSurfaceMuted
                        )
                    }
                } else {
                    null
                },
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = accentColor,
                    focusedLabelColor = accentColor,
                    unfocusedBorderColor = TempoOutline,
                    focusedContainerColor = TempoSurfaceVariant,
                    unfocusedContainerColor = TempoSurfaceVariant
                ),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(onDone = { if (isConfirmEnabled) onConfirm() }),
                modifier = Modifier.fillMaxWidth()
            )

            // 4. Full-width primary action + Play Now (today's pending block) + discreet delete action
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (onPlayNow != null) {
                    FilledTonalButton(
                        onClick = onPlayNow,
                        shape = RoundedCornerShape(16.dp),
                        colors = ButtonDefaults.filledTonalButtonColors(
                            containerColor = accentColor.copy(alpha = 0.16f).compositeOver(TempoSurfaceVariant),
                            contentColor = accentColor
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(50.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.PlayArrow,
                            contentDescription = null,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "Play Now",
                            style = MaterialTheme.typography.titleMedium
                        )
                    }
                }

                Button(
                    onClick = onConfirm,
                    enabled = isConfirmEnabled,
                    shape = RoundedCornerShape(16.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = accentColor,
                        contentColor = TempoBg,
                        disabledContainerColor = TempoSurfaceVariant,
                        disabledContentColor = TempoOnSurfaceMuted
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(54.dp)
                ) {
                    Text(
                        text = confirmButtonLabel,
                        style = MaterialTheme.typography.titleMedium
                    )
                }

                if (onDelete != null) {
                    TextButton(
                        onClick = onDelete,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.DeleteOutline,
                            contentDescription = null,
                            tint = TempoLagAccent,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "Delete Time Block",
                            style = MaterialTheme.typography.labelLarge,
                            color = TempoLagAccent
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun CompactTogglePill(
    label: String,
    selected: Boolean,
    accentColor: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        onClick = onClick,
        color = if (selected) {
            accentColor.copy(alpha = 0.20f).compositeOver(TempoSurface)
        } else {
            TempoSurface
        },
        shape = RoundedCornerShape(10.dp),
        border = BorderStroke(
            width = if (selected) 1.25.dp else 1.dp,
            color = if (selected) accentColor else TempoOutline
        ),
        modifier = modifier
    ) {
        Box(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 9.dp),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge,
                color = if (selected) accentColor else TempoOnSurfaceMuted,
                maxLines = 1
            )
        }
    }
}

@Composable
private fun DeleteTaskDialog(
    dialog: DeleteTaskDialogState,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit
) {
    val titleText = if (dialog.isActiveTask) "Delete active block?" else "Delete time block?"
    val bodyText = if (dialog.isActiveTask) {
        val phaseText = when (dialog.activePhase) {
            PlaybackPhase.FOCUSING -> "currently focusing"
            PlaybackPhase.LAGGING -> "currently in lag"
            PlaybackPhase.IDLE -> "currently paused"
            PlaybackPhase.STOPPED -> "active"
        }
        "\"${dialog.taskTitle}\" is $phaseText. Deleting it will stop the timer and remove its recorded focus segments so today's metrics stay accurate."
    } else {
        "Remove \"${dialog.taskTitle}\" from your schedule?"
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = TempoSurface,
        titleContentColor = TempoOnSurface,
        textContentColor = TempoOnSurfaceMuted,
        title = { Text(text = titleText) },
        text = { Text(text = bodyText) },
        confirmButton = {
            TextButton(onClick = onConfirm) {
                Text(
                    text = if (dialog.isActiveTask) "Stop & Delete" else "Delete",
                    color = TempoLagAccent
                )
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(text = "Cancel", color = TempoOnSurfaceMuted)
            }
        }
    )
}
