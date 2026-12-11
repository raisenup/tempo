package com.raisen.tempo.feature.tempo

import com.raisen.tempo.domain.model.AppThemeMode
import com.raisen.tempo.domain.model.CategoryCatalog
import com.raisen.tempo.domain.model.PlaybackPhase
import com.raisen.tempo.domain.model.ReviewPeriod
import com.raisen.tempo.domain.model.RhythmStatus
import com.raisen.tempo.domain.model.TaskStatus
import com.raisen.tempo.domain.model.VinylCatalog

enum class TempoTab {
    PLAYER,
    QUEUE
}

data class CategoryOptionUiModel(
    val id: String,
    val name: String,
    val colorArgb: Long,
    val canDelete: Boolean
)

data class CategoryEditorDialogState(
    val editingCategoryId: String?,
    val name: String,
    val selectedColorArgb: Long,
    val nameError: String?,
    val isSaveEnabled: Boolean
)

data class SettingsUiModel(
    val autoStartNextTrack: Boolean = true,
    val themeMode: AppThemeMode = AppThemeMode.DARK,
    val highContrast: Boolean = false,
    val selectedVinylColorArgb: Long? = null,
    val vinylColorPaletteArgb: List<Long> = VinylCatalog.paletteColorsArgb,
    val categories: List<CategoryOptionUiModel> = DEFAULT_CATEGORY_OPTIONS,
    val colorPaletteArgb: List<Long> = CategoryCatalog.paletteColorsArgb,
    val editorDialog: CategoryEditorDialogState? = null
)

data class DayBarChipUiModel(
    val epochDay: Long,
    val dayOfWeekShort: String,
    val dayOfMonth: String,
    val isToday: Boolean,
    val isSelected: Boolean,
    val hasBlocks: Boolean
)

data class TimelineMinuteRange(
    val taskId: String,
    val startMinute: Int,
    val endMinute: Int
)

data class QueueTaskUiModel(
    val id: String,
    val title: String,
    val displayTitle: String,
    val hasCustomTitle: Boolean,
    val category: String,
    val categoryColorArgb: Long? = null,
    val status: TaskStatus,
    val scheduledDateEpochDay: Long = 0L,
    val startMinuteOfDay: Int = 0,
    val expectedDurationMinutes: Int,
    val startTimeLabel: String = "",
    val endTimeLabel: String = "",
    val plannedLabel: String,
    val actualLabel: String?,
    val deviationLabel: String?,
    val isLag: Boolean,
    val canEdit: Boolean,
    val canDelete: Boolean,
    val canDrag: Boolean
)

data class DayTimelineUiModel(
    val todayEpochDay: Long = 0L,
    val selectedDateEpochDay: Long = 0L,
    val selectedDateTitle: String = "",
    val isSelectedToday: Boolean = true,
    val isPastDay: Boolean = false,
    val canAddBlocks: Boolean = true,
    val dayChips: List<DayBarChipUiModel> = emptyList(),
    val nowMinuteOfDay: Float? = null,
    val nowTimeLabel: String? = null,
    val blocks: List<QueueTaskUiModel> = emptyList(),
    val occupiedRanges: List<TimelineMinuteRange> = emptyList(),
    val pendingCount: Int = 0,
    val completedCount: Int = 0
)

data class PlayerUiModel(
    val phase: PlaybackPhase = PlaybackPhase.STOPPED,
    val isSpinning: Boolean = false,
    val vinylAccentColorArgb: Long? = null,
    val activeTaskTitle: String? = null,
    val activeTaskCategory: String? = null,
    val activeTaskCategoryColorArgb: Long? = null,
    val primaryTimerText: String = "00:00",
    val secondaryTimerText: String? = null,
    val progressFraction: Float = 0f,
    val upNextTitle: String? = null,
    val upNextDurationLabel: String? = null,
    val canPlayOrResume: Boolean = false,
    val canPause: Boolean = false,
    val canStopSession: Boolean = false,
    val canNextTrack: Boolean = false,
    val canSkipTrack: Boolean = false,
    val autoStartNextTrack: Boolean = true,
    val totalFocusLabel: String = "00:00",
    val totalIdleLabel: String = "00:00"
)

data class CreateTaskFormState(
    val isDialogOpen: Boolean = false,
    val scheduledDateEpochDay: Long = 0L,
    val scheduledDateLabel: String = "",
    val startMinuteOfDay: Int = 9 * 60,
    val startTimeLabel: String = "09:00",
    val endTimeLabel: String = "09:30",
    val durationPreviewLabel: String = "30m",
    val resolvedTimeHint: String? = null,
    val slotError: String? = null,
    val title: String = "",
    val selectedCategory: String = CategoryCatalog.defaultPresets.first().name,
    val selectedCategoryColorArgb: Long = CategoryCatalog.defaultPresets.first().colorArgb,
    val durationMinutesText: String = "30",
    val durationError: String? = null,
    val isSubmitEnabled: Boolean = true
)

data class EditTaskDialogState(
    val taskId: String,
    val scheduledDateEpochDay: Long,
    val scheduledDateLabel: String,
    val startMinuteOfDay: Int,
    val startTimeLabel: String,
    val endTimeLabel: String,
    val durationPreviewLabel: String,
    val resolvedTimeHint: String?,
    val slotError: String?,
    val title: String,
    val selectedCategory: String,
    val selectedCategoryColorArgb: Long,
    val durationMinutesText: String,
    val durationError: String? = null,
    val isActiveTask: Boolean,
    val canPlayNow: Boolean,
    val isSaveEnabled: Boolean
)

data class DeleteTaskDialogState(
    val taskId: String,
    val taskTitle: String,
    val isActiveTask: Boolean,
    val activePhase: PlaybackPhase
)

data class DailyReviewTaskUiModel(
    val id: String,
    val title: String,
    val category: String,
    val categoryColorArgb: Long? = null,
    val status: TaskStatus,
    val plannedLabel: String,
    val actualLabel: String,
    val deviationLabel: String?,
    val isLag: Boolean,
    val hasLead: Boolean = false,
    val planMarkerFraction: Float = 1f,
    val focusWithinPlanFraction: Float = 0f,
    val lagOverflowFraction: Float = 0f
)

data class ReviewWeekBarUiModel(
    val epochDay: Long,
    val dayShortLabel: String,
    val dayNumberLabel: String,
    val focusCompactLabel: String,
    val barHeightFraction: Float,
    val lagPortionOfBar: Float,
    val isToday: Boolean,
    val isFuture: Boolean,
    val hasActivity: Boolean
)

data class ReviewMonthCellUiModel(
    val epochDay: Long,
    val dayOfMonth: Int,
    val intensityLevel: Int,
    val focusCompactLabel: String,
    val isToday: Boolean,
    val isFuture: Boolean
)

data class ReviewCategoryBreakdownUiModel(
    val category: String,
    val colorArgb: Long?,
    val focusLabel: String,
    val plannedLabel: String,
    val sharePercentLabel: String,
    val shareFraction: Float,
    val completedTasksCount: Int,
    val totalTasksCount: Int
)

data class DailyReviewUiModel(
    val period: ReviewPeriod = ReviewPeriod.DAY,
    val periodTitle: String = "",
    val dateTitle: String = "",
    val isCurrentPeriod: Boolean = true,
    val canGoNextPeriod: Boolean = false,
    val isToday: Boolean = true,
    val isTimerActive: Boolean = false,
    val activePhase: PlaybackPhase = PlaybackPhase.STOPPED,
    val rhythmStatus: RhythmStatus = RhythmStatus.NO_DATA,
    val rhythmBadgeLabel: String = "No activity",
    val heroFocusLabel: String = "0m",
    val onPlanFocusFraction: Float = 0f,
    val lagFraction: Float = 0f,
    val idleFraction: Float = 0f,
    val hasTrackedProportions: Boolean = false,
    val completedTasksCount: Int = 0,
    val totalTasksCount: Int = 0,
    val incompleteTasksCount: Int = 0,
    val plannedLabel: String = "0m",
    val completedPlannedLabel: String = "0m",
    val focusLabel: String = "00:00",
    val idleLabel: String = "00:00",
    val lagLabel: String = "+00:00",
    val leadLabel: String = "-00:00",
    val planFactPercentLabel: String = "—",
    val focusSharePercentLabel: String = "—",
    val netDeviationLabel: String = "On plan",
    val isNetLag: Boolean = false,
    val hasNetLead: Boolean = false,
    val tasks: List<DailyReviewTaskUiModel> = emptyList(),
    val weekBars: List<ReviewWeekBarUiModel> = emptyList(),
    val monthLeadingEmptySlots: Int = 0,
    val monthCells: List<ReviewMonthCellUiModel> = emptyList(),
    val categories: List<ReviewCategoryBreakdownUiModel> = emptyList()
)

data class TempoUiState(
    val isLoaded: Boolean = false,
    val player: PlayerUiModel = PlayerUiModel(),
    val dayTimeline: DayTimelineUiModel = DayTimelineUiModel(),
    val queueTasks: List<QueueTaskUiModel> = emptyList(),
    val editTaskDialog: EditTaskDialogState? = null,
    val deleteTaskDialog: DeleteTaskDialogState? = null,
    val review: DailyReviewUiModel = DailyReviewUiModel(),
    val settings: SettingsUiModel = SettingsUiModel(),
    val availableCategories: List<CategoryOptionUiModel> = DEFAULT_CATEGORY_OPTIONS,
    val durationPresetsMinutes: List<Int> = DEFAULT_DURATION_PRESETS_MINUTES,
    val form: CreateTaskFormState = CreateTaskFormState(),
    val pendingCount: Int = 0,
    val completedCount: Int = 0
)

val DEFAULT_CATEGORY_OPTIONS: List<CategoryOptionUiModel> = CategoryCatalog.defaultPresets.map { preset ->
    CategoryOptionUiModel(
        id = preset.id,
        name = preset.name,
        colorArgb = preset.colorArgb,
        canDelete = CategoryCatalog.defaultPresets.size > 1
    )
}
val DEFAULT_DURATION_PRESETS_MINUTES: List<Int> = listOf(15, 30, 45, 60, 90, 120)
