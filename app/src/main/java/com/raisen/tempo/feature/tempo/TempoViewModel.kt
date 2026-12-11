package com.raisen.tempo.feature.tempo

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.raisen.tempo.data.repository.PersistedSession
import com.raisen.tempo.data.repository.TempoRepository
import com.raisen.tempo.domain.engine.DayBounds
import com.raisen.tempo.domain.engine.DaySchedulePlanner
import com.raisen.tempo.domain.engine.ReviewAnalyticsEngine
import com.raisen.tempo.domain.engine.TempoEngine
import com.raisen.tempo.domain.model.AppThemeMode
import com.raisen.tempo.domain.model.CategoryCatalog
import com.raisen.tempo.domain.model.CategoryPreset
import com.raisen.tempo.domain.model.DayBucketSpec
import com.raisen.tempo.domain.model.PlaybackPhase
import com.raisen.tempo.domain.model.PlaybackStatus
import com.raisen.tempo.domain.model.ReviewPeriod
import com.raisen.tempo.domain.model.RhythmStatus
import com.raisen.tempo.domain.model.TaskStatus
import com.raisen.tempo.domain.model.TaskTimelineSlot
import com.raisen.tempo.domain.model.TempoSessionState
import com.raisen.tempo.domain.model.VinylCatalog
import com.raisen.tempo.domain.time.TempoClock
import com.raisen.tempo.notification.PlaybackServiceController
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId
import java.time.temporal.TemporalAdjusters
import java.util.UUID
import java.util.concurrent.atomic.AtomicBoolean
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

private data class FormDraft(
    val isDialogOpen: Boolean = false,
    val scheduledDateEpochDay: Long? = null,
    val startMinuteOfDay: Int? = null,
    val title: String = "",
    val selectedCategoryOverride: String? = null,
    val durationMinutesText: String = "30"
)

private data class EditTaskDraft(
    val taskId: String,
    val scheduledDateEpochDay: Long,
    val startMinuteOfDay: Int,
    val title: String,
    val selectedCategory: String,
    val durationMinutesText: String
)

private data class QueueManagementDraftState(
    val selectedDateEpochDay: Long? = null,
    val editTaskDraft: EditTaskDraft? = null,
    val pendingDeleteTaskId: String? = null
)

private data class CategoryEditorDraft(
    val editingCategoryId: String? = null,
    val originalName: String? = null,
    val name: String = "",
    val selectedColorArgb: Long = CategoryCatalog.paletteColorsArgb.first()
)

private data class ReviewNavigationDraft(
    val period: ReviewPeriod = ReviewPeriod.DAY,
    val anchorDateEpochDay: Long? = null
)

private data class PersistedBundle(
    val persistedSession: PersistedSession,
    val nowMillis: Long,
    val categories: List<CategoryPreset>
)

private data class DraftsBundle(
    val form: FormDraft,
    val queueManagement: QueueManagementDraftState,
    val categoryEditor: CategoryEditorDraft?,
    val reviewNavigation: ReviewNavigationDraft
)

@OptIn(ExperimentalCoroutinesApi::class)
class TempoViewModel(
    private val repository: TempoRepository,
    private val engine: TempoEngine,
    private val clock: TempoClock,
    private val playbackServiceController: PlaybackServiceController = PlaybackServiceController.NoOp,
    private val taskIdGenerator: () -> String = { UUID.randomUUID().toString() },
    private val categoryIdGenerator: () -> String = { UUID.randomUUID().toString() },
    private val zoneId: ZoneId = ZoneId.systemDefault(),
    private val tickIntervalMillis: Long = 1_000L,
    private val idleClockTickMillis: Long = 30_000L
) : ViewModel() {

    private val reviewAnalyticsEngine = ReviewAnalyticsEngine(engine)
    private val formDraft = MutableStateFlow(FormDraft())
    private val queueManagementDraft = MutableStateFlow(QueueManagementDraftState())
    private val categoryEditorDraft = MutableStateFlow<CategoryEditorDraft?>(null)
    private val reviewNavigationDraft = MutableStateFlow(ReviewNavigationDraft())
    private var lastServiceRunningState: Boolean? = null
    private var hasStartedPlaybackService: Boolean = false
    private val isAutoStoppingIdle = AtomicBoolean(false)

    private val timedSessionFlow: Flow<Pair<PersistedSession, Long>> = repository
        .observeSession()
        .onEach { persisted ->
            val shouldRun = persisted.sessionState.playbackStatus != PlaybackStatus.STOPPED &&
                persisted.sessionState.activeTask != null
            if (shouldRun != lastServiceRunningState) {
                lastServiceRunningState = shouldRun
                if (shouldRun) {
                    hasStartedPlaybackService = true
                    playbackServiceController.ensureRunning()
                } else if (hasStartedPlaybackService) {
                    playbackServiceController.stopIfRunning()
                }
            }
        }
        .flatMapLatest { persisted ->
            flow {
                while (true) {
                    emit(persisted to clock.nowMillis())
                    val delayMillis = if (persisted.sessionState.playbackStatus != PlaybackStatus.STOPPED) {
                        tickIntervalMillis
                    } else {
                        idleClockTickMillis
                    }
                    delay(delayMillis)
                }
            }
        }
        .onEach { (persisted, nowMillis) ->
            maybeAutoStopExpiredIdle(persisted.sessionState, nowMillis)
        }

    private val persistedBundleFlow: Flow<PersistedBundle> = combine(
        timedSessionFlow,
        repository.observeCategories()
    ) { (persisted, nowMillis), categories ->
        PersistedBundle(
            persistedSession = persisted,
            nowMillis = nowMillis,
            categories = categories
        )
    }

    private val draftsBundleFlow: Flow<DraftsBundle> = combine(
        formDraft,
        queueManagementDraft,
        categoryEditorDraft,
        reviewNavigationDraft
    ) { form, queueMgmt, categoryEditor, reviewNav ->
        DraftsBundle(
            form = form,
            queueManagement = queueMgmt,
            categoryEditor = categoryEditor,
            reviewNavigation = reviewNav
        )
    }

    val uiState: StateFlow<TempoUiState> = combine(
        persistedBundleFlow,
        draftsBundleFlow
    ) { persistedBundle, draftsBundle ->
        buildUiState(
            persisted = persistedBundle.persistedSession,
            nowMillis = persistedBundle.nowMillis,
            categories = persistedBundle.categories,
            draft = draftsBundle.form,
            queueMgmtState = draftsBundle.queueManagement,
            categoryEditorState = draftsBundle.categoryEditor,
            reviewNavState = draftsBundle.reviewNavigation
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000L),
        initialValue = TempoUiState()
    )

    fun onPlayOrResume() {
        viewModelScope.launch {
            val now = clock.nowMillis()
            val todayBounds = dayBoundsFor(localDateAt(now))
            repository.updateSession { state ->
                engine.play(state, nowMillis = now, todayBounds = todayBounds)
            }
        }
    }

    fun onPlayTaskNow(taskId: String) {
        queueManagementDraft.update {
            it.copy(
                editTaskDraft = null,
                pendingDeleteTaskId = null
            )
        }
        viewModelScope.launch {
            val now = clock.nowMillis()
            val todayBounds = dayBoundsFor(localDateAt(now))
            repository.updateSession { state ->
                engine.playTask(
                    state = state,
                    taskId = taskId,
                    nowMillis = now,
                    todayBounds = todayBounds
                )
            }
        }
    }

    fun onPause() {
        viewModelScope.launch {
            repository.updateSession { state ->
                engine.pause(state, clock.nowMillis())
            }
        }
    }

    fun onStopSession() {
        viewModelScope.launch {
            repository.updateSession { state ->
                engine.stopSession(state, clock.nowMillis())
            }
        }
    }

    fun onNextTrack() {
        viewModelScope.launch {
            val now = clock.nowMillis()
            val todayBounds = dayBoundsFor(localDateAt(now))
            repository.updateSession { state ->
                engine.nextTrack(state, nowMillis = now, todayBounds = todayBounds)
            }
        }
    }

    fun onSkipTrack() {
        viewModelScope.launch {
            val now = clock.nowMillis()
            val todayBounds = dayBoundsFor(localDateAt(now))
            repository.updateSession { state ->
                engine.skipTrack(state, nowMillis = now, todayBounds = todayBounds)
            }
        }
    }

    fun onToggleAutoStart(enabled: Boolean) {
        viewModelScope.launch {
            repository.updateSession { state ->
                engine.updateSettings(
                    state = state,
                    settings = state.settings.copy(autoStartNextTrack = enabled)
                )
            }
        }
    }

    fun onThemeModeSelected(themeMode: AppThemeMode) {
        viewModelScope.launch {
            repository.updateSession { state ->
                engine.updateSettings(
                    state = state,
                    settings = state.settings.copy(themeMode = themeMode)
                )
            }
        }
    }

    fun onToggleHighContrast(enabled: Boolean) {
        viewModelScope.launch {
            repository.updateSession { state ->
                engine.updateSettings(
                    state = state,
                    settings = state.settings.copy(highContrast = enabled)
                )
            }
        }
    }

    fun onVinylColorSelected(colorArgb: Long?) {
        viewModelScope.launch {
            repository.updateSession { state ->
                engine.updateSettings(
                    state = state,
                    settings = state.settings.copy(vinylColorArgb = colorArgb)
                )
            }
        }
    }

    fun onSelectDate(epochDay: Long) {
        val todayEpochDay = localDateAt(clock.nowMillis()).toEpochDay()
        queueManagementDraft.update { state ->
            if (epochDay < todayEpochDay) {
                state.copy(
                    selectedDateEpochDay = epochDay,
                    editTaskDraft = null,
                    pendingDeleteTaskId = null
                )
            } else {
                state.copy(selectedDateEpochDay = epochDay)
            }
        }
    }

    fun onPreviousDay() {
        onSelectDate(resolveCurrentSelectedEpochDay() - 1L)
    }

    fun onNextDay() {
        onSelectDate(resolveCurrentSelectedEpochDay() + 1L)
    }

    fun onJumpToToday() {
        queueManagementDraft.update { it.copy(selectedDateEpochDay = null) }
    }

    fun onOpenReview() {
        val today = localDateAt(clock.nowMillis())
        val queueSelected = queueManagementDraft.value.selectedDateEpochDay
            ?.let { LocalDate.ofEpochDay(it) }
            ?: today
        val clamped = if (queueSelected.isAfter(today)) today else queueSelected
        reviewNavigationDraft.value = ReviewNavigationDraft(
            period = ReviewPeriod.DAY,
            anchorDateEpochDay = if (clamped == today) null else clamped.toEpochDay()
        )
    }

    fun onReviewPeriodSelected(period: ReviewPeriod) {
        val today = localDateAt(clock.nowMillis())
        reviewNavigationDraft.update { current ->
            val anchor = current.anchorDateEpochDay
                ?.let { LocalDate.ofEpochDay(it) }
                ?.let { if (it.isAfter(today)) today else it }
            val normalizedAnchor = when {
                anchor == null -> null
                isDateInCurrentPeriod(anchor, today, period) -> null
                else -> anchor.toEpochDay()
            }
            current.copy(
                period = period,
                anchorDateEpochDay = normalizedAnchor
            )
        }
    }

    fun onReviewPreviousPeriod() {
        val today = localDateAt(clock.nowMillis())
        reviewNavigationDraft.update { current ->
            val anchor = current.anchorDateEpochDay
                ?.let { LocalDate.ofEpochDay(it) }
                ?.let { if (it.isAfter(today)) today else it }
                ?: today
            val shifted = when (current.period) {
                ReviewPeriod.DAY -> anchor.minusDays(1)
                ReviewPeriod.WEEK -> anchor.minusWeeks(1)
                ReviewPeriod.MONTH -> anchor.withDayOfMonth(1).minusMonths(1)
            }
            current.copy(anchorDateEpochDay = shifted.toEpochDay())
        }
    }

    fun onReviewNextPeriod() {
        val today = localDateAt(clock.nowMillis())
        reviewNavigationDraft.update { current ->
            val anchor = current.anchorDateEpochDay
                ?.let { LocalDate.ofEpochDay(it) }
                ?: return@update current
            val shifted = when (current.period) {
                ReviewPeriod.DAY -> anchor.plusDays(1)
                ReviewPeriod.WEEK -> anchor.plusWeeks(1)
                ReviewPeriod.MONTH -> anchor.withDayOfMonth(1).plusMonths(1)
            }
            val nextEpochDay = if (
                shifted.isAfter(today) || isDateInCurrentPeriod(shifted, today, current.period)
            ) {
                null
            } else {
                shifted.toEpochDay()
            }
            current.copy(anchorDateEpochDay = nextEpochDay)
        }
    }

    fun onReviewJumpToCurrentPeriod() {
        reviewNavigationDraft.update { it.copy(anchorDateEpochDay = null) }
    }

    fun onReviewDaySelected(epochDay: Long) {
        val todayEpochDay = localDateAt(clock.nowMillis()).toEpochDay()
        if (epochDay > todayEpochDay) return
        reviewNavigationDraft.value = ReviewNavigationDraft(
            period = ReviewPeriod.DAY,
            anchorDateEpochDay = if (epochDay == todayEpochDay) null else epochDay
        )
    }

    fun onOpenCreateTaskDialog(preferredStartMinute: Int? = null) {
        val todayEpochDay = localDateAt(clock.nowMillis()).toEpochDay()
        val selectedEpochDay = resolveCurrentSelectedEpochDay()
        if (selectedEpochDay < todayEpochDay) return

        formDraft.update {
            it.copy(
                isDialogOpen = true,
                scheduledDateEpochDay = selectedEpochDay,
                startMinuteOfDay = preferredStartMinute?.coerceIn(0, LAST_START_MINUTE),
                title = ""
            )
        }
    }

    fun onDismissCreateTaskDialog() {
        formDraft.update {
            it.copy(
                isDialogOpen = false,
                scheduledDateEpochDay = null,
                startMinuteOfDay = null
            )
        }
    }

    fun onCreateDateChanged(epochDay: Long) {
        val todayEpochDay = localDateAt(clock.nowMillis()).toEpochDay()
        val safeEpochDay = epochDay.coerceAtLeast(todayEpochDay)
        formDraft.update {
            it.copy(
                scheduledDateEpochDay = safeEpochDay,
                startMinuteOfDay = null
            )
        }
    }

    fun onCreateStartTimeChanged(minuteOfDay: Int) {
        formDraft.update {
            it.copy(startMinuteOfDay = minuteOfDay.coerceIn(0, LAST_START_MINUTE))
        }
    }

    fun onTitleChanged(title: String) {
        formDraft.update { it.copy(title = title.take(MAX_TASK_TITLE_LENGTH)) }
    }

    fun onCategorySelected(category: String) {
        formDraft.update { it.copy(selectedCategoryOverride = category) }
    }

    fun onDurationMinutesChanged(input: String) {
        val digitsOnly = input.filter { it.isDigit() }.take(3)
        formDraft.update { it.copy(durationMinutesText = digitsOnly) }
    }

    fun onDurationPresetSelected(minutes: Int) {
        formDraft.update { it.copy(durationMinutesText = minutes.toString()) }
    }

    fun onAddTask() {
        val currentForm = uiState.value.form
        val cleanTitle = currentForm.title.trim()
        val chosenCategory = currentForm.selectedCategory.trim()
        val minutes = parseValidMinutes(currentForm.durationMinutesText) ?: return
        if ((cleanTitle.isBlank() && chosenCategory.isBlank()) || currentForm.slotError != null) return

        val targetDate = LocalDate.ofEpochDay(currentForm.scheduledDateEpochDay)
        val today = localDateAt(clock.nowMillis())
        if (targetDate.isBefore(today)) return

        val dayBounds = dayBoundsFor(targetDate)
        val desiredStartMillis = startMillisFor(targetDate, currentForm.startMinuteOfDay)

        formDraft.update {
            it.copy(
                isDialogOpen = false,
                scheduledDateEpochDay = null,
                startMinuteOfDay = null,
                title = "",
                selectedCategoryOverride = chosenCategory
            )
        }

        // If user created a block on a different day from the form, switch Day Bar to that day
        queueManagementDraft.update { it.copy(selectedDateEpochDay = currentForm.scheduledDateEpochDay) }

        viewModelScope.launch {
            val now = clock.nowMillis()
            repository.updateSession(updatedCategory = chosenCategory) { state ->
                engine.addTask(
                    state = state,
                    id = taskIdGenerator(),
                    title = cleanTitle,
                    category = chosenCategory,
                    expectedDurationMillis = minutes * 60_000L,
                    scheduledStartMillis = desiredStartMillis,
                    dayBounds = dayBounds,
                    nowMillis = now
                )
            }
        }
    }

    fun onRescheduleTask(taskId: String, targetStartMinuteOfDay: Int) {
        val selectedEpochDay = resolveCurrentSelectedEpochDay()
        val targetDate = LocalDate.ofEpochDay(selectedEpochDay)
        val today = localDateAt(clock.nowMillis())
        if (targetDate.isBefore(today)) return

        val dayBounds = dayBoundsFor(targetDate)
        val desiredStartMillis = startMillisFor(
            date = targetDate,
            minuteOfDay = targetStartMinuteOfDay.coerceIn(0, LAST_START_MINUTE)
        )

        viewModelScope.launch {
            val now = clock.nowMillis()
            repository.updateSession { state ->
                engine.rescheduleTask(
                    state = state,
                    taskId = taskId,
                    desiredStartMillis = desiredStartMillis,
                    dayBounds = dayBounds,
                    nowMillis = now
                )
            }
        }
    }

    fun onOpenEditTask(taskId: String) {
        val task = uiState.value.dayTimeline.blocks.firstOrNull { it.id == taskId } ?: return
        if (!task.canEdit) return

        val resolvedCategory = task.category.takeIf { it.isNotBlank() }
            ?: uiState.value.availableCategories.firstOrNull()?.name
            ?: CategoryCatalog.defaultPresets.first().name
        queueManagementDraft.update {
            it.copy(
                editTaskDraft = EditTaskDraft(
                    taskId = task.id,
                    scheduledDateEpochDay = task.scheduledDateEpochDay,
                    startMinuteOfDay = task.startMinuteOfDay,
                    title = task.title,
                    selectedCategory = resolvedCategory,
                    durationMinutesText = task.expectedDurationMinutes.toString()
                ),
                pendingDeleteTaskId = null
            )
        }
    }

    fun onEditTaskDateChanged(epochDay: Long) {
        val todayEpochDay = localDateAt(clock.nowMillis()).toEpochDay()
        val safeEpochDay = epochDay.coerceAtLeast(todayEpochDay)
        queueManagementDraft.update { state ->
            val current = state.editTaskDraft ?: return@update state
            state.copy(editTaskDraft = current.copy(scheduledDateEpochDay = safeEpochDay))
        }
    }

    fun onEditTaskStartTimeChanged(minuteOfDay: Int) {
        queueManagementDraft.update { state ->
            val current = state.editTaskDraft ?: return@update state
            state.copy(
                editTaskDraft = current.copy(
                    startMinuteOfDay = minuteOfDay.coerceIn(0, LAST_START_MINUTE)
                )
            )
        }
    }

    fun onEditTaskTitleChanged(title: String) {
        queueManagementDraft.update { state ->
            val current = state.editTaskDraft ?: return@update state
            state.copy(editTaskDraft = current.copy(title = title.take(MAX_TASK_TITLE_LENGTH)))
        }
    }

    fun onEditTaskCategorySelected(category: String) {
        queueManagementDraft.update { state ->
            val current = state.editTaskDraft ?: return@update state
            state.copy(editTaskDraft = current.copy(selectedCategory = category))
        }
    }

    fun onEditTaskDurationMinutesChanged(input: String) {
        val digitsOnly = input.filter { it.isDigit() }.take(3)
        queueManagementDraft.update { state ->
            val current = state.editTaskDraft ?: return@update state
            state.copy(editTaskDraft = current.copy(durationMinutesText = digitsOnly))
        }
    }

    fun onEditTaskDurationPresetSelected(minutes: Int) {
        queueManagementDraft.update { state ->
            val current = state.editTaskDraft ?: return@update state
            state.copy(editTaskDraft = current.copy(durationMinutesText = minutes.toString()))
        }
    }

    fun onDismissEditTask() {
        queueManagementDraft.update { it.copy(editTaskDraft = null) }
    }

    fun onSaveEditedTask() {
        val dialog = uiState.value.editTaskDialog ?: return
        val cleanTitle = dialog.title.trim()
        val cleanCategory = dialog.selectedCategory.trim()
        val minutes = parseValidMinutes(dialog.durationMinutesText) ?: return
        if ((cleanTitle.isBlank() && cleanCategory.isBlank()) || dialog.slotError != null) return

        val targetDate = LocalDate.ofEpochDay(dialog.scheduledDateEpochDay)
        val today = localDateAt(clock.nowMillis())
        if (targetDate.isBefore(today)) return

        val dayBounds = dayBoundsFor(targetDate)
        val desiredStartMillis = startMillisFor(targetDate, dialog.startMinuteOfDay)

        queueManagementDraft.update {
            it.copy(
                editTaskDraft = null,
                selectedDateEpochDay = dialog.scheduledDateEpochDay
            )
        }

        viewModelScope.launch {
            val now = clock.nowMillis()
            repository.updateSession { state ->
                engine.editTask(
                    state = state,
                    taskId = dialog.taskId,
                    title = cleanTitle,
                    category = cleanCategory,
                    expectedDurationMillis = minutes * 60_000L,
                    scheduledStartMillis = desiredStartMillis,
                    keepExistingSchedule = false,
                    dayBounds = dayBounds,
                    nowMillis = now
                )
            }
        }
    }

    fun onDeleteTaskRequested(taskId: String) {
        val task = uiState.value.dayTimeline.blocks.firstOrNull { it.id == taskId } ?: return
        if (!task.canDelete) return

        queueManagementDraft.update {
            it.copy(
                editTaskDraft = null,
                pendingDeleteTaskId = task.id
            )
        }
    }

    fun onDismissDeleteTask() {
        queueManagementDraft.update { it.copy(pendingDeleteTaskId = null) }
    }

    fun onConfirmDeleteTask() {
        val taskId = uiState.value.deleteTaskDialog?.taskId ?: run {
            queueManagementDraft.update { it.copy(pendingDeleteTaskId = null) }
            return
        }
        queueManagementDraft.update {
            it.copy(
                editTaskDraft = null,
                pendingDeleteTaskId = null
            )
        }
        performDeleteTask(taskId)
    }

    private fun performDeleteTask(taskId: String) {
        viewModelScope.launch {
            repository.updateSession { state ->
                engine.deleteTask(
                    state = state,
                    taskId = taskId,
                    nowMillis = clock.nowMillis()
                )
            }
        }
    }

    fun onOpenAddCategory() {
        val usedColors = uiState.value.settings.categories.map { it.colorArgb }.toSet()
        val suggestedColor = CategoryCatalog.paletteColorsArgb.firstOrNull { it !in usedColors }
            ?: CategoryCatalog.paletteColorsArgb.first()
        categoryEditorDraft.value = CategoryEditorDraft(
            editingCategoryId = null,
            originalName = null,
            name = "",
            selectedColorArgb = suggestedColor
        )
    }

    fun onOpenEditCategory(categoryId: String) {
        val existing = uiState.value.settings.categories.firstOrNull { it.id == categoryId } ?: return
        categoryEditorDraft.value = CategoryEditorDraft(
            editingCategoryId = existing.id,
            originalName = existing.name,
            name = existing.name,
            selectedColorArgb = existing.colorArgb
        )
    }

    fun onCategoryEditorNameChanged(name: String) {
        categoryEditorDraft.update { current ->
            current?.copy(name = name)
        }
    }

    fun onCategoryEditorColorSelected(colorArgb: Long) {
        categoryEditorDraft.update { current ->
            current?.copy(selectedColorArgb = colorArgb)
        }
    }

    fun onDismissCategoryEditor() {
        categoryEditorDraft.value = null
    }

    fun onSaveCategoryEditor() {
        val dialog = uiState.value.settings.editorDialog ?: return
        if (!dialog.isSaveEnabled) return

        val cleanName = dialog.name.trim()
        val selectedColor = dialog.selectedColorArgb
        val editingId = dialog.editingCategoryId
        val originalName = categoryEditorDraft.value?.originalName

        categoryEditorDraft.value = null

        if (editingId != null && originalName != null &&
            formDraft.value.selectedCategoryOverride?.equals(originalName, ignoreCase = true) == true
        ) {
            formDraft.update { it.copy(selectedCategoryOverride = cleanName) }
        }

        viewModelScope.launch {
            if (editingId == null) {
                repository.addCategory(
                    id = categoryIdGenerator(),
                    name = cleanName,
                    colorArgb = selectedColor
                )
            } else {
                repository.updateCategory(
                    id = editingId,
                    name = cleanName,
                    colorArgb = selectedColor
                )
            }
        }
    }

    fun onDeleteCategory(categoryId: String) {
        val target = uiState.value.settings.categories.firstOrNull { it.id == categoryId } ?: return
        if (!target.canDelete) return

        if (categoryEditorDraft.value?.editingCategoryId == categoryId) {
            categoryEditorDraft.value = null
        }
        if (formDraft.value.selectedCategoryOverride?.equals(target.name, ignoreCase = true) == true) {
            formDraft.update { it.copy(selectedCategoryOverride = null) }
        }

        viewModelScope.launch {
            repository.deleteCategory(categoryId)
        }
    }

    private fun buildUiState(
        persisted: PersistedSession,
        nowMillis: Long,
        categories: List<CategoryPreset>,
        draft: FormDraft,
        queueMgmtState: QueueManagementDraftState,
        categoryEditorState: CategoryEditorDraft?,
        reviewNavState: ReviewNavigationDraft
    ): TempoUiState {
        val session = persisted.sessionState
        val effectiveCategories = categories.ifEmpty { CategoryCatalog.defaultPresets }
        val today = localDateAt(nowMillis)
        val todayBounds = dayBoundsFor(today)
        val selectedDate = queueMgmtState.selectedDateEpochDay
            ?.let { LocalDate.ofEpochDay(it) }
            ?: today

        val snapshot = engine.activeTrackSnapshot(session, nowMillis)
        val todayMetrics = engine.sessionMetrics(session, nowMillis, dayBounds = todayBounds)
        val todayPendingTasks = session.pendingTasksInDay(todayBounds)
        val upNext = todayPendingTasks.firstOrNull()

        val progress = snapshot.taskProgress
        val progressFraction = if (progress != null && progress.expectedDurationMillis > 0L) {
            (progress.actualFocusMillis.toFloat() / progress.expectedDurationMillis.toFloat())
                .coerceIn(0f, 1f)
        } else {
            0f
        }

        val (primaryTimerText, secondaryTimerText) = when (snapshot.phase) {
            PlaybackPhase.STOPPED -> {
                val previewTimer = upNext?.let {
                    DurationFormatter.formatClock(it.expectedDurationMillis)
                } ?: "00:00"
                val hint = if (upNext != null) {
                    "Ready · ${upNext.displayTitle}"
                } else {
                    "Add time blocks in Queue to start"
                }
                previewTimer to hint
            }

            PlaybackPhase.FOCUSING -> {
                val p = requireNotNull(progress)
                DurationFormatter.formatClock(p.remainingMillis) to
                    "Focus ${DurationFormatter.formatClock(p.actualFocusMillis)} / ${
                        DurationFormatter.formatClock(p.expectedDurationMillis)
                    }"
            }

            PlaybackPhase.LAGGING -> {
                val p = requireNotNull(progress)
                DurationFormatter.formatLag(p.lagMillis) to
                    "Over plan · Focus ${DurationFormatter.formatClock(p.actualFocusMillis)} / ${
                        DurationFormatter.formatClock(p.expectedDurationMillis)
                    }"
            }

            PlaybackPhase.IDLE -> {
                val p = requireNotNull(progress)
                val taskStatusDetail = if (p.isLagging) {
                    "Paused in Lag ${DurationFormatter.formatLag(p.lagMillis)}"
                } else {
                    "Paused · Focus ${DurationFormatter.formatClock(p.actualFocusMillis)} / ${
                        DurationFormatter.formatClock(p.expectedDurationMillis)
                    }"
                }
                DurationFormatter.formatClock(snapshot.currentIdleMillis) to taskStatusDetail
            }
        }

        val activeTask = snapshot.activeTask
        val activeCategoryName = activeTask?.category?.takeIf {
            it.isNotBlank() && activeTask.title.isNotBlank()
        }
        val activeTaskCategoryColor = activeTask?.category
            ?.takeIf { it.isNotBlank() }
            ?.let { CategoryCatalog.colorForName(effectiveCategories, it) }
        val upNextCategoryColor = upNext?.category
            ?.takeIf { it.isNotBlank() }
            ?.let { CategoryCatalog.colorForName(effectiveCategories, it) }
        val resolvedVinylAccentColorArgb = session.settings.vinylColorArgb
            ?: activeTaskCategoryColor
            ?: upNextCategoryColor

        val playerUi = PlayerUiModel(
            phase = snapshot.phase,
            isSpinning = snapshot.phase == PlaybackPhase.FOCUSING ||
                snapshot.phase == PlaybackPhase.LAGGING,
            vinylAccentColorArgb = resolvedVinylAccentColorArgb,
            activeTaskTitle = activeTask?.displayTitle,
            activeTaskCategory = activeCategoryName,
            activeTaskCategoryColorArgb = activeCategoryName?.let {
                CategoryCatalog.colorForName(effectiveCategories, it)
            },
            primaryTimerText = primaryTimerText,
            secondaryTimerText = secondaryTimerText,
            progressFraction = progressFraction,
            upNextTitle = upNext?.displayTitle,
            upNextDurationLabel = upNext?.let {
                DurationFormatter.formatCompactMinutes(it.expectedDurationMillis)
            },
            canPlayOrResume = session.playbackStatus == PlaybackStatus.IDLE ||
                (session.playbackStatus == PlaybackStatus.STOPPED && todayPendingTasks.isNotEmpty()),
            canPause = session.playbackStatus == PlaybackStatus.PLAYING,
            canStopSession = session.playbackStatus != PlaybackStatus.STOPPED &&
                snapshot.activeTask != null,
            canNextTrack = snapshot.activeTask != null,
            canSkipTrack = engine.nextSkipTargetId(session, todayBounds) != null,
            autoStartNextTrack = session.settings.autoStartNextTrack,
            totalFocusLabel = DurationFormatter.formatClock(todayMetrics.totalFocusMillis),
            totalIdleLabel = DurationFormatter.formatClock(todayMetrics.totalIdleMillis)
        )

        val timelineSlots = engine.dayTimelineSlots(session, nowMillis)
        val dayTimelineUi = buildDayTimelineUi(
            session = session,
            timelineSlots = timelineSlots,
            effectiveCategories = effectiveCategories,
            today = today,
            selectedDate = selectedDate,
            nowMillis = nowMillis
        )

        val editTaskDialog = queueMgmtState.editTaskDraft?.let { editDraft ->
            val targetTask = session.tasks.firstOrNull {
                it.id == editDraft.taskId && it.status != TaskStatus.COMPLETED
            }
            targetTask?.let { task ->
                val isActiveTask = task.status == TaskStatus.ACTIVE
                val editDate = LocalDate.ofEpochDay(editDraft.scheduledDateEpochDay)
                val editDayBounds = dayBoundsFor(editDate)
                val editDurationMinutes = parseValidMinutes(editDraft.durationMinutesText)
                val (resolvedHint, slotError) = if (isActiveTask) {
                    null to null
                } else {
                    evaluateScheduleSlot(
                        session = session,
                        dayDate = editDate,
                        dayBounds = editDayBounds,
                        desiredStartMinute = editDraft.startMinuteOfDay,
                        durationMinutes = editDurationMinutes,
                        nowMillis = nowMillis,
                        excludingTaskId = task.id
                    )
                }

                val editEndMinute = (editDraft.startMinuteOfDay + (editDurationMinutes ?: 0))
                    .coerceAtMost(24 * 60)
                val editCategoryColorArgb = CategoryCatalog.colorForName(
                    effectiveCategories,
                    editDraft.selectedCategory
                ) ?: CategoryCatalog.paletteColorsArgb.first()

                EditTaskDialogState(
                    taskId = task.id,
                    scheduledDateEpochDay = editDraft.scheduledDateEpochDay,
                    scheduledDateLabel = DurationFormatter.formatDayHeader(editDate, today),
                    startMinuteOfDay = editDraft.startMinuteOfDay,
                    startTimeLabel = DurationFormatter.formatMinuteOfDay(editDraft.startMinuteOfDay),
                    endTimeLabel = if (editDurationMinutes != null) {
                        DurationFormatter.formatMinuteOfDay(editEndMinute)
                    } else {
                        "—"
                    },
                    durationPreviewLabel = editDurationMinutes?.let {
                        DurationFormatter.formatDurationPreset(it)
                    } ?: "—",
                    resolvedTimeHint = resolvedHint,
                    slotError = slotError,
                    title = editDraft.title,
                    selectedCategory = editDraft.selectedCategory,
                    selectedCategoryColorArgb = editCategoryColorArgb,
                    durationMinutesText = editDraft.durationMinutesText,
                    durationError = durationValidationError(editDraft.durationMinutesText),
                    isActiveTask = isActiveTask,
                    canPlayNow = !isActiveTask &&
                        task.status == TaskStatus.PENDING &&
                        (task.scheduledStartMillis == null ||
                            (task.scheduledStartMillis >= todayBounds.startMillis &&
                                task.scheduledStartMillis < todayBounds.endMillis)),
                    isSaveEnabled = (editDraft.title.isNotBlank() || editDraft.selectedCategory.isNotBlank()) &&
                        editDurationMinutes != null &&
                        slotError == null
                )
            }
        }

        val deleteTaskDialog = queueMgmtState.pendingDeleteTaskId?.let { targetId ->
            val targetTask = session.tasks.firstOrNull {
                it.id == targetId && it.status != TaskStatus.COMPLETED
            }
            targetTask?.let { task ->
                DeleteTaskDialogState(
                    taskId = task.id,
                    taskTitle = task.displayTitle,
                    isActiveTask = task.status == TaskStatus.ACTIVE,
                    activePhase = snapshot.phase
                )
            }
        }

        val reviewUi = buildPeriodReviewUi(
            session = session,
            nowMillis = nowMillis,
            today = today,
            activePhase = snapshot.phase,
            effectiveCategories = effectiveCategories,
            reviewNavState = reviewNavState
        )

        val categoryOptions = effectiveCategories.map { preset ->
            CategoryOptionUiModel(
                id = preset.id,
                name = preset.name,
                colorArgb = preset.colorArgb,
                canDelete = effectiveCategories.size > 1
            )
        }

        val categoryEditorDialog = categoryEditorState?.let { editor ->
            val trimmed = editor.name.trim()
            val isDuplicate = CategoryCatalog.isNameTaken(
                presets = effectiveCategories,
                candidateName = trimmed,
                excludingId = editor.editingCategoryId
            )
            val nameError = if (isDuplicate) "Category name already exists" else null
            CategoryEditorDialogState(
                editingCategoryId = editor.editingCategoryId,
                name = editor.name,
                selectedColorArgb = editor.selectedColorArgb,
                nameError = nameError,
                isSaveEnabled = trimmed.isNotBlank() && !isDuplicate
            )
        }

        val settingsUi = SettingsUiModel(
            autoStartNextTrack = session.settings.autoStartNextTrack,
            themeMode = session.settings.themeMode,
            highContrast = session.settings.highContrast,
            selectedVinylColorArgb = session.settings.vinylColorArgb,
            vinylColorPaletteArgb = VinylCatalog.paletteColorsArgb,
            categories = categoryOptions,
            colorPaletteArgb = CategoryCatalog.paletteColorsArgb,
            editorDialog = categoryEditorDialog
        )

        val resolvedCategory = draft.selectedCategoryOverride
            ?.let { chosen -> effectiveCategories.firstOrNull { it.name.equals(chosen, ignoreCase = true) }?.name }
            ?: effectiveCategories.firstOrNull {
                it.name.equals(persisted.lastSelectedCategory, ignoreCase = true)
            }?.name
            ?: effectiveCategories.first().name

        val formDate = draft.scheduledDateEpochDay
            ?.let { LocalDate.ofEpochDay(it) }
            ?: selectedDate
        val formDayBounds = dayBoundsFor(formDate)
        val formDurationMinutes = parseValidMinutes(draft.durationMinutesText)
        val resolvedFormStartMinute = draft.startMinuteOfDay ?: run {
            val occupied = DaySchedulePlanner.occupiedIntervalsForDay(
                tasks = session.tasks,
                segments = session.segments,
                dayBounds = formDayBounds,
                nowMillis = nowMillis
            )
            val suggestedMillis = DaySchedulePlanner.suggestDefaultStart(
                durationMillis = (formDurationMinutes ?: 25) * 60_000L,
                dayBounds = formDayBounds,
                occupied = occupied,
                isToday = formDate == today,
                nowMillis = nowMillis
            )
            if (suggestedMillis != null) {
                minuteOfDayAt(suggestedMillis, formDayBounds.startMillis)
            } else {
                9 * 60
            }
        }

        val (formResolvedHint, formSlotError) = evaluateScheduleSlot(
            session = session,
            dayDate = formDate,
            dayBounds = formDayBounds,
            desiredStartMinute = resolvedFormStartMinute,
            durationMinutes = formDurationMinutes,
            nowMillis = nowMillis,
            excludingTaskId = null
        )

        val formEndMinute = (resolvedFormStartMinute + (formDurationMinutes ?: 0))
            .coerceAtMost(24 * 60)
        val formCategoryColorArgb = CategoryCatalog.colorForName(effectiveCategories, resolvedCategory)
            ?: CategoryCatalog.paletteColorsArgb.first()

        val formState = CreateTaskFormState(
            isDialogOpen = draft.isDialogOpen,
            scheduledDateEpochDay = formDate.toEpochDay(),
            scheduledDateLabel = DurationFormatter.formatDayHeader(formDate, today),
            startMinuteOfDay = resolvedFormStartMinute,
            startTimeLabel = DurationFormatter.formatMinuteOfDay(resolvedFormStartMinute),
            endTimeLabel = if (formDurationMinutes != null) {
                DurationFormatter.formatMinuteOfDay(formEndMinute)
            } else {
                "—"
            },
            durationPreviewLabel = formDurationMinutes?.let {
                DurationFormatter.formatDurationPreset(it)
            } ?: "—",
            resolvedTimeHint = formResolvedHint,
            slotError = formSlotError,
            title = draft.title,
            selectedCategory = resolvedCategory,
            selectedCategoryColorArgb = formCategoryColorArgb,
            durationMinutesText = draft.durationMinutesText,
            durationError = durationValidationError(draft.durationMinutesText),
            isSubmitEnabled = (draft.title.isNotBlank() || resolvedCategory.isNotBlank()) &&
                formDurationMinutes != null &&
                formSlotError == null
        )

        return TempoUiState(
            isLoaded = true,
            player = playerUi,
            dayTimeline = dayTimelineUi,
            queueTasks = dayTimelineUi.blocks,
            editTaskDialog = editTaskDialog,
            deleteTaskDialog = deleteTaskDialog,
            review = reviewUi,
            settings = settingsUi,
            availableCategories = categoryOptions,
            form = formState,
            pendingCount = dayTimelineUi.pendingCount,
            completedCount = dayTimelineUi.completedCount
        )
    }

    private fun buildDayTimelineUi(
        session: TempoSessionState,
        timelineSlots: Map<String, TaskTimelineSlot>,
        effectiveCategories: List<CategoryPreset>,
        today: LocalDate,
        selectedDate: LocalDate,
        nowMillis: Long
    ): DayTimelineUiModel {
        val selectedDayBounds = dayBoundsFor(selectedDate)
        val datesWithBlocks = session.orderedTasks.mapNotNull { task ->
            val slotStart = timelineSlots[task.id]?.startMillis ?: return@mapNotNull null
            localDateAt(slotStart).toEpochDay()
        }.toSet()

        val stripStart = selectedDate.minusDays(2)
        val dayChips = (0L..6L).map { offset ->
            val date = stripStart.plusDays(offset)
            val epochDay = date.toEpochDay()
            DayBarChipUiModel(
                epochDay = epochDay,
                dayOfWeekShort = DurationFormatter.formatShortDayOfWeek(date),
                dayOfMonth = date.dayOfMonth.toString(),
                isToday = date == today,
                isSelected = date == selectedDate,
                hasBlocks = epochDay in datesWithBlocks
            )
        }

        val isSelectedToday = selectedDate == today
        val isPastDay = selectedDate.isBefore(today)

        val blocksForDay = session.orderedTasks
            .mapNotNull { task ->
                val slot = timelineSlots[task.id] ?: return@mapNotNull null
                val slotDate = localDateAt(slot.startMillis)
                if (slotDate != selectedDate) return@mapNotNull null
                task to slot
            }
            .sortedBy { (_, slot) -> slot.startMillis }
            .map { (task, slot) ->
                val taskProgress = engine.taskProgress(session, task.id, nowMillis)
                val actualLabel = when (task.status) {
                    TaskStatus.PENDING -> null
                    TaskStatus.ACTIVE, TaskStatus.COMPLETED ->
                        DurationFormatter.formatClock(taskProgress.actualFocusMillis)
                }
                val (deviationLabel, isLag) = when {
                    taskProgress.isLagging -> DurationFormatter.formatLag(taskProgress.lagMillis) to true
                    taskProgress.hasLead -> DurationFormatter.formatLead(taskProgress.leadMillis) to false
                    else -> null to false
                }
                val startMinute = minuteOfDayAt(slot.startMillis, selectedDayBounds.startMillis)
                val durationMinutes = (task.expectedDurationMillis / 60_000L)
                    .coerceAtLeast(1L)
                    .toInt()
                val isEditableOrDeletable = !isPastDay && task.status != TaskStatus.COMPLETED

                QueueTaskUiModel(
                    id = task.id,
                    title = task.title,
                    displayTitle = task.displayTitle,
                    hasCustomTitle = task.title.isNotBlank(),
                    category = task.category,
                    categoryColorArgb = CategoryCatalog.colorForName(effectiveCategories, task.category),
                    status = task.status,
                    scheduledDateEpochDay = selectedDate.toEpochDay(),
                    startMinuteOfDay = startMinute,
                    expectedDurationMinutes = durationMinutes,
                    startTimeLabel = DurationFormatter.formatMinuteOfDay(startMinute),
                    endTimeLabel = DurationFormatter.formatMinuteOfDay(
                        (startMinute + durationMinutes).coerceAtMost(24 * 60)
                    ),
                    plannedLabel = DurationFormatter.formatCompactMinutes(task.expectedDurationMillis),
                    actualLabel = actualLabel,
                    deviationLabel = deviationLabel,
                    isLag = isLag,
                    canEdit = isEditableOrDeletable,
                    canDelete = isEditableOrDeletable,
                    canDrag = !isPastDay && task.status == TaskStatus.PENDING
                )
            }

        val occupiedRanges = blocksForDay.map { block ->
            TimelineMinuteRange(
                taskId = block.id,
                startMinute = block.startMinuteOfDay,
                endMinute = (block.startMinuteOfDay + block.expectedDurationMinutes).coerceAtMost(24 * 60)
            )
        }

        val (nowMinuteOfDay, nowTimeLabel) = if (isSelectedToday) {
            val zonedNow = Instant.ofEpochMilli(nowMillis).atZone(zoneId)
            val minuteFloat = zonedNow.hour * 60f + zonedNow.minute + zonedNow.second / 60f
            minuteFloat to DurationFormatter.formatTimeOfDay(nowMillis, zoneId)
        } else {
            null to null
        }

        return DayTimelineUiModel(
            todayEpochDay = today.toEpochDay(),
            selectedDateEpochDay = selectedDate.toEpochDay(),
            selectedDateTitle = DurationFormatter.formatDayHeader(selectedDate, today),
            isSelectedToday = isSelectedToday,
            isPastDay = isPastDay,
            canAddBlocks = !isPastDay,
            dayChips = dayChips,
            nowMinuteOfDay = nowMinuteOfDay,
            nowTimeLabel = nowTimeLabel,
            blocks = blocksForDay,
            occupiedRanges = occupiedRanges,
            pendingCount = blocksForDay.count { it.status == TaskStatus.PENDING },
            completedCount = blocksForDay.count { it.status == TaskStatus.COMPLETED }
        )
    }

    private fun evaluateScheduleSlot(
        session: TempoSessionState,
        dayDate: LocalDate,
        dayBounds: DayBounds,
        desiredStartMinute: Int,
        durationMinutes: Int?,
        nowMillis: Long,
        excludingTaskId: String?
    ): Pair<String?, String?> {
        if (durationMinutes == null) return null to null
        val durationMillis = durationMinutes * 60_000L
        val desiredStartMillis = startMillisFor(dayDate, desiredStartMinute)
        val occupied = DaySchedulePlanner.occupiedIntervalsForDay(
            tasks = session.tasks,
            segments = session.segments,
            dayBounds = dayBounds,
            nowMillis = nowMillis,
            excludingTaskId = excludingTaskId
        )
        val resolvedMillis = DaySchedulePlanner.resolveNonOverlappingStart(
            desiredStartMillis = desiredStartMillis,
            durationMillis = durationMillis,
            dayBounds = dayBounds,
            occupied = occupied
        ) ?: return null to "No free slot of ${durationMinutes}m left on this day"

        val resolvedMinute = minuteOfDayAt(resolvedMillis, dayBounds.startMillis)
        return if (resolvedMinute != desiredStartMinute) {
            val endMinute = (resolvedMinute + durationMinutes).coerceAtMost(24 * 60)
            "Snaps to nearest free slot: ${DurationFormatter.formatMinuteOfDay(resolvedMinute)} – ${
                DurationFormatter.formatMinuteOfDay(endMinute)
            }" to null
        } else {
            null to null
        }
    }

    private fun buildPeriodReviewUi(
        session: TempoSessionState,
        nowMillis: Long,
        today: LocalDate,
        activePhase: PlaybackPhase,
        effectiveCategories: List<CategoryPreset>,
        reviewNavState: ReviewNavigationDraft
    ): DailyReviewUiModel {
        val period = reviewNavState.period
        val rawAnchor = reviewNavState.anchorDateEpochDay
            ?.let { LocalDate.ofEpochDay(it) }
            ?: today
        val anchorDate = if (rawAnchor.isAfter(today)) today else rawAnchor
        val isCurrentPeriod = isDateInCurrentPeriod(anchorDate, today, period)

        val daySpecs: List<DayBucketSpec>
        val periodTitle: String
        val monthLeadingEmptySlots: Int

        when (period) {
            ReviewPeriod.DAY -> {
                daySpecs = listOf(
                    DayBucketSpec(
                        epochDay = anchorDate.toEpochDay(),
                        bounds = dayBoundsFor(anchorDate),
                        includeUnscheduled = anchorDate == today
                    )
                )
                periodTitle = DurationFormatter.formatDayHeader(anchorDate, today)
                monthLeadingEmptySlots = 0
            }

            ReviewPeriod.WEEK -> {
                val weekStart = weekStartFor(anchorDate)
                val weekEnd = weekStart.plusDays(6)
                daySpecs = (0L..6L).map { offset ->
                    val date = weekStart.plusDays(offset)
                    DayBucketSpec(
                        epochDay = date.toEpochDay(),
                        bounds = dayBoundsFor(date),
                        includeUnscheduled = date == today
                    )
                }
                periodTitle = DurationFormatter.formatWeekRange(weekStart, weekEnd)
                monthLeadingEmptySlots = 0
            }

            ReviewPeriod.MONTH -> {
                val monthStart = anchorDate.withDayOfMonth(1)
                val daysInMonth = anchorDate.lengthOfMonth()
                daySpecs = (0 until daysInMonth).map { offset ->
                    val date = monthStart.plusDays(offset.toLong())
                    DayBucketSpec(
                        epochDay = date.toEpochDay(),
                        bounds = dayBoundsFor(date),
                        includeUnscheduled = date == today
                    )
                }
                periodTitle = DurationFormatter.formatMonthHeader(monthStart)
                monthLeadingEmptySlots = monthStart.dayOfWeek.value - 1
            }
        }

        val analytics = reviewAnalyticsEngine.analyzePeriod(
            state = session,
            period = period,
            daySpecs = daySpecs,
            nowMillis = nowMillis
        )
        val metrics = analytics.metrics
        val todayEpochDay = today.toEpochDay()

        val rhythmBadgeLabel = when (analytics.rhythmStatus) {
            RhythmStatus.NO_DATA -> "No activity"
            RhythmStatus.ON_BEAT -> "On Beat"
            RhythmStatus.LAG -> "Lag ${DurationFormatter.formatLag(metrics.netDeviationMillis)}"
            RhythmStatus.LEAD -> "Lead ${DurationFormatter.formatLead(-metrics.netDeviationMillis)}"
        }

        val taskUiModels = analytics.dayPlanVsFactBlocks.map { block ->
            val (deviationLabel, isLag, hasLead) = when {
                block.lagMillis > 0L -> Triple(DurationFormatter.formatLag(block.lagMillis), true, false)
                block.leadMillis > 0L -> Triple(DurationFormatter.formatLead(block.leadMillis), false, true)
                else -> Triple(null, false, false)
            }
            DailyReviewTaskUiModel(
                id = block.taskId,
                title = block.displayTitle,
                category = block.category,
                categoryColorArgb = CategoryCatalog.colorForName(effectiveCategories, block.category),
                status = block.status,
                plannedLabel = DurationFormatter.formatCompactMinutes(block.plannedMillis),
                actualLabel = DurationFormatter.formatClock(block.actualFocusMillis),
                deviationLabel = deviationLabel,
                isLag = isLag,
                hasLead = hasLead,
                planMarkerFraction = block.planMarkerFraction,
                focusWithinPlanFraction = block.focusWithinPlanFraction,
                lagOverflowFraction = block.lagOverflowFraction
            )
        }

        val weekBars = if (period == ReviewPeriod.WEEK) {
            analytics.dayBuckets.map { bucket ->
                val date = LocalDate.ofEpochDay(bucket.epochDay)
                ReviewWeekBarUiModel(
                    epochDay = bucket.epochDay,
                    dayShortLabel = DurationFormatter.formatShortDayOfWeek(date),
                    dayNumberLabel = date.dayOfMonth.toString(),
                    focusCompactLabel = DurationFormatter.formatSummaryDuration(bucket.focusMillis),
                    barHeightFraction = bucket.barHeightFraction,
                    lagPortionOfBar = bucket.lagPortionOfBar,
                    isToday = bucket.epochDay == todayEpochDay,
                    isFuture = bucket.epochDay > todayEpochDay,
                    hasActivity = bucket.focusMillis > 0L || bucket.totalCount > 0
                )
            }
        } else {
            emptyList()
        }

        val monthCells = if (period == ReviewPeriod.MONTH) {
            analytics.dayBuckets.map { bucket ->
                val date = LocalDate.ofEpochDay(bucket.epochDay)
                ReviewMonthCellUiModel(
                    epochDay = bucket.epochDay,
                    dayOfMonth = date.dayOfMonth,
                    intensityLevel = bucket.intensityLevel,
                    focusCompactLabel = DurationFormatter.formatSummaryDuration(bucket.focusMillis),
                    isToday = bucket.epochDay == todayEpochDay,
                    isFuture = bucket.epochDay > todayEpochDay
                )
            }
        } else {
            emptyList()
        }

        val categoryUiModels = analytics.categoryBreakdown.map { item ->
            ReviewCategoryBreakdownUiModel(
                category = item.category,
                colorArgb = CategoryCatalog.colorForName(effectiveCategories, item.category),
                focusLabel = DurationFormatter.formatSummaryDuration(item.focusMillis),
                plannedLabel = DurationFormatter.formatSummaryDuration(item.plannedMillis),
                sharePercentLabel = DurationFormatter.formatPercent(item.shareFraction),
                shareFraction = item.shareFraction,
                completedTasksCount = item.completedCount,
                totalTasksCount = item.tasksCount
            )
        }

        val isViewingTodayDay = period == ReviewPeriod.DAY && anchorDate == today

        return DailyReviewUiModel(
            period = period,
            periodTitle = periodTitle,
            dateTitle = periodTitle,
            isCurrentPeriod = isCurrentPeriod,
            canGoNextPeriod = !isCurrentPeriod,
            isToday = isViewingTodayDay,
            isTimerActive = isCurrentPeriod && session.playbackStatus != PlaybackStatus.STOPPED,
            activePhase = activePhase,
            rhythmStatus = analytics.rhythmStatus,
            rhythmBadgeLabel = rhythmBadgeLabel,
            heroFocusLabel = DurationFormatter.formatHeroDuration(metrics.totalFocusMillis),
            onPlanFocusFraction = analytics.proportions.onPlanFocusFraction,
            lagFraction = analytics.proportions.lagFraction,
            idleFraction = analytics.proportions.idleFraction,
            hasTrackedProportions = analytics.proportions.hasTrackedTime,
            completedTasksCount = metrics.completedTasksCount,
            totalTasksCount = metrics.totalTasksCount,
            incompleteTasksCount = metrics.incompleteTasksCount,
            plannedLabel = DurationFormatter.formatSummaryDuration(metrics.totalPlannedMillis),
            completedPlannedLabel = DurationFormatter.formatSummaryDuration(metrics.completedPlannedMillis),
            focusLabel = DurationFormatter.formatClock(metrics.totalFocusMillis),
            idleLabel = DurationFormatter.formatClock(metrics.totalIdleMillis),
            lagLabel = DurationFormatter.formatLag(metrics.totalLagMillis),
            leadLabel = DurationFormatter.formatLead(metrics.totalLeadMillis),
            planFactPercentLabel = DurationFormatter.formatPercent(metrics.planFactRatio),
            focusSharePercentLabel = DurationFormatter.formatPercent(metrics.focusRatio),
            netDeviationLabel = DurationFormatter.formatNetDeviation(metrics.netDeviationMillis),
            isNetLag = metrics.netDeviationMillis > 0L,
            hasNetLead = metrics.netDeviationMillis < 0L,
            tasks = taskUiModels,
            weekBars = weekBars,
            monthLeadingEmptySlots = monthLeadingEmptySlots,
            monthCells = monthCells,
            categories = categoryUiModels
        )
    }

    private fun weekStartFor(date: LocalDate): LocalDate =
        date.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))

    private fun isDateInCurrentPeriod(
        date: LocalDate,
        today: LocalDate,
        period: ReviewPeriod
    ): Boolean = when (period) {
        ReviewPeriod.DAY -> date == today
        ReviewPeriod.WEEK -> weekStartFor(date) == weekStartFor(today)
        ReviewPeriod.MONTH -> YearMonth.from(date) == YearMonth.from(today)
    }

    private fun maybeAutoStopExpiredIdle(
        session: TempoSessionState,
        nowMillis: Long
    ) {
        if (engine.autoStopIfIdleExpired(session, nowMillis) == null) return
        if (!isAutoStoppingIdle.compareAndSet(false, true)) return

        viewModelScope.launch {
            try {
                repository.updateSession { latest ->
                    engine.autoStopIfIdleExpired(latest, clock.nowMillis()) ?: latest
                }
            } finally {
                isAutoStoppingIdle.set(false)
            }
        }
    }

    private fun resolveCurrentSelectedEpochDay(): Long =
        queueManagementDraft.value.selectedDateEpochDay ?: localDateAt(clock.nowMillis()).toEpochDay()

    private fun localDateAt(epochMillis: Long): LocalDate =
        Instant.ofEpochMilli(epochMillis).atZone(zoneId).toLocalDate()

    private fun dayBoundsFor(date: LocalDate): DayBounds =
        DayBounds.forDate(date, zoneId)

    private fun startMillisFor(date: LocalDate, minuteOfDay: Int): Long {
        val clamped = minuteOfDay.coerceIn(0, LAST_START_MINUTE)
        return date.atStartOfDay(zoneId).plusMinutes(clamped.toLong()).toInstant().toEpochMilli()
    }

    private fun minuteOfDayAt(epochMillis: Long, dayStartMillis: Long): Int =
        ((epochMillis - dayStartMillis) / 60_000L).toInt().coerceIn(0, 24 * 60)

    private fun parseValidMinutes(text: String): Int? =
        text.toIntOrNull()?.takeIf { it in MIN_DURATION_MINUTES..MAX_DURATION_MINUTES }

    private fun durationValidationError(text: String): String? {
        if (text.isBlank()) return null
        val value = text.toIntOrNull() ?: return "Enter a valid duration"
        return when {
            value < MIN_DURATION_MINUTES -> "Minimum duration is ${MIN_DURATION_MINUTES}m"
            value > MAX_DURATION_MINUTES -> "Maximum duration is ${MAX_DURATION_MINUTES}m"
            else -> null
        }
    }

    companion object {
        private const val LAST_START_MINUTE = 24 * 60 - 1
        const val MIN_DURATION_MINUTES = 10
        const val MAX_DURATION_MINUTES = 600
        const val MAX_TASK_TITLE_LENGTH = 60
    }
}
