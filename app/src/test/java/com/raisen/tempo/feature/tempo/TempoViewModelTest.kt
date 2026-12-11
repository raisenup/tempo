package com.raisen.tempo.feature.tempo

import com.raisen.tempo.data.repository.PersistedSession
import com.raisen.tempo.data.repository.TempoRepository
import com.raisen.tempo.domain.engine.TempoEngine
import com.raisen.tempo.domain.model.AppThemeMode
import com.raisen.tempo.domain.model.CategoryCatalog
import com.raisen.tempo.domain.model.CategoryPreset
import com.raisen.tempo.domain.model.PlaybackPhase
import com.raisen.tempo.domain.model.ReviewPeriod
import com.raisen.tempo.domain.model.RhythmStatus
import com.raisen.tempo.domain.model.TaskStatus
import com.raisen.tempo.domain.model.TempoSessionState
import com.raisen.tempo.domain.time.TempoClock
import com.raisen.tempo.notification.PlaybackServiceController
import java.time.Instant
import java.time.ZoneOffset
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

private class InMemoryTempoRepository(
    initial: PersistedSession = PersistedSession(),
    initialCategories: List<CategoryPreset> = CategoryCatalog.defaultPresets
) : TempoRepository {
    private val state = MutableStateFlow(initial)
    private val categories = MutableStateFlow(initialCategories)

    override fun observeSession(): Flow<PersistedSession> = state

    override fun observeCategories(): Flow<List<CategoryPreset>> = categories

    override suspend fun updateSession(
        updatedCategory: String?,
        transform: (TempoSessionState) -> TempoSessionState
    ) {
        val current = state.value
        state.value = PersistedSession(
            sessionState = transform(current.sessionState),
            lastSelectedCategory = updatedCategory ?: current.lastSelectedCategory
        )
    }

    override suspend fun addCategory(id: String, name: String, colorArgb: Long) {
        val current = categories.value
        val cleanName = name.trim()
        if (cleanName.isBlank() || CategoryCatalog.isNameTaken(current, cleanName)) return
        val nextPos = (current.maxOfOrNull { it.position } ?: -1) + 1
        categories.value = current + CategoryPreset(
            id = id,
            name = cleanName,
            colorArgb = colorArgb,
            position = nextPos
        )
    }

    override suspend fun updateCategory(id: String, name: String, colorArgb: Long) {
        val current = categories.value
        val existing = current.firstOrNull { it.id == id } ?: return
        val cleanName = name.trim()
        if (cleanName.isBlank() || CategoryCatalog.isNameTaken(current, cleanName, excludingId = id)) return

        categories.value = current.map { preset ->
            if (preset.id == id) preset.copy(name = cleanName, colorArgb = colorArgb) else preset
        }

        if (existing.name != cleanName) {
            val currentPersisted = state.value
            val renamedTasks = currentPersisted.sessionState.tasks.map { task ->
                if (task.category == existing.name) task.copy(category = cleanName) else task
            }
            val nextLastCategory = if (currentPersisted.lastSelectedCategory.equals(existing.name, ignoreCase = true)) {
                cleanName
            } else {
                currentPersisted.lastSelectedCategory
            }
            state.value = PersistedSession(
                sessionState = currentPersisted.sessionState.copy(tasks = renamedTasks),
                lastSelectedCategory = nextLastCategory
            )
        }
    }

    override suspend fun deleteCategory(id: String) {
        val current = categories.value
        if (current.size <= 1) return
        val target = current.firstOrNull { it.id == id } ?: return
        val remaining = current
            .filterNot { it.id == id }
            .mapIndexed { index, preset -> preset.copy(position = index) }
        categories.value = remaining

        val currentPersisted = state.value
        if (currentPersisted.lastSelectedCategory.equals(target.name, ignoreCase = true)) {
            state.value = currentPersisted.copy(lastSelectedCategory = remaining.first().name)
        }
    }
}

private class TestClock(var now: Long = 1_000_000L) : TempoClock {
    override fun nowMillis(): Long = now
    fun advance(millis: Long) {
        now += millis
    }
}

@OptIn(ExperimentalCoroutinesApi::class)
class TempoViewModelTest {

    private val mainDispatcher = StandardTestDispatcher()

    @Before
    fun setUp() {
        Dispatchers.setMain(mainDispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun addTaskAndReschedule_updatesTimelineOrderAndRemembersLastCategory() = runTest(mainDispatcher) {
        val repo = InMemoryTempoRepository()
        val clock = TestClock(now = Instant.parse("2026-12-08T09:00:00Z").toEpochMilli())
        var idSeq = 0
        val vm = TempoViewModel(
            repository = repo,
            engine = TempoEngine(clock = clock, segmentIdGenerator = { "seg-${++idSeq}" }),
            clock = clock,
            taskIdGenerator = { "task-${++idSeq}" },
            zoneId = ZoneOffset.UTC
        )

        val collector = collectState(vm)
        runCurrent()

        vm.onOpenCreateTaskDialog(preferredStartMinute = 10 * 60)
        vm.onCategorySelected("Study")
        vm.onTitleChanged("Read Room docs")
        vm.onDurationPresetSelected(15)
        runCurrent()
        assertTrue(vm.uiState.value.form.isSubmitEnabled)

        vm.onAddTask()
        runCurrent()

        assertEquals("", vm.uiState.value.form.title)
        assertEquals("Study", vm.uiState.value.form.selectedCategory)
        assertEquals(1, vm.uiState.value.queueTasks.size)
        assertEquals("10:00", vm.uiState.value.queueTasks[0].startTimeLabel)
        assertEquals("10:15", vm.uiState.value.queueTasks[0].endTimeLabel)

        // Second block defaults to after first block (10:15)
        vm.onOpenCreateTaskDialog()
        vm.onTitleChanged("Practice Compose")
        vm.onDurationMinutesChanged("30")
        runCurrent()
        assertEquals("10:15", vm.uiState.value.form.startTimeLabel)
        vm.onAddTask()
        runCurrent()

        assertEquals(listOf("Read Room docs", "Practice Compose"), vm.uiState.value.queueTasks.map { it.title })
        val secondId = vm.uiState.value.queueTasks[1].id

        // Drag second block earlier to 09:00 -> reorders ahead of first block
        vm.onRescheduleTask(secondId, targetStartMinuteOfDay = 9 * 60)
        runCurrent()

        assertEquals(listOf("Practice Compose", "Read Room docs"), vm.uiState.value.queueTasks.map { it.title })
        assertEquals("09:00", vm.uiState.value.queueTasks[0].startTimeLabel)
        assertEquals("09:30", vm.uiState.value.queueTasks[0].endTimeLabel)
        collector.cancel()
        advanceUntilIdle()
    }

    @Test
    fun playerFlow_andRestartRestoration_showLagAfterTimeJump() = runTest(mainDispatcher) {
        val repo = InMemoryTempoRepository()
        val clock = TestClock()
        var segSeq = 0
        var taskSeq = 0
        val engine = TempoEngine(clock = clock, segmentIdGenerator = { "seg-${++segSeq}" })

        val vm1 = TempoViewModel(
            repository = repo,
            engine = engine,
            clock = clock,
            taskIdGenerator = { "t-${++taskSeq}" }
        )
        val collector1 = collectState(vm1)
        runCurrent()

        vm1.onTitleChanged("Ship vertical slice")
        vm1.onDurationPresetSelected(10)
        runCurrent()
        vm1.onAddTask()
        runCurrent()

        vm1.onPlayOrResume()
        runCurrent()
        assertEquals(PlaybackPhase.FOCUSING, vm1.uiState.value.player.phase)
        assertEquals("10:00", vm1.uiState.value.player.primaryTimerText)

        // Simulate app closed & reopened 12m 15s later (new ViewModel over persisted repo)
        collector1.cancel()
        clock.advance((12 * 60 + 15) * 1_000L)

        val vm2 = TempoViewModel(
            repository = repo,
            engine = engine,
            clock = clock
        )
        val collector2 = collectState(vm2)
        runCurrent()

        val restoredPlayer = vm2.uiState.value.player
        assertEquals(PlaybackPhase.LAGGING, restoredPlayer.phase)
        assertEquals("+02:15", restoredPlayer.primaryTimerText)
        assertTrue(restoredPlayer.canPause)
        assertTrue(restoredPlayer.canNextTrack)

        vm2.onPause()
        runCurrent()
        assertEquals(PlaybackPhase.IDLE, vm2.uiState.value.player.phase)
        assertFalse(vm2.uiState.value.player.canPause)
        assertTrue(vm2.uiState.value.player.canPlayOrResume)

        collector2.cancel()
        advanceUntilIdle()
    }

    @Test
    fun dailyReview_computesLiveSummaryMetricsAndTaskListForSelectedDay() = runTest(mainDispatcher) {
        val repo = InMemoryTempoRepository()
        val clock = TestClock(now = Instant.parse("2026-12-07T09:00:00Z").toEpochMilli())
        var segSeq = 0
        var taskSeq = 0
        val vm = TempoViewModel(
            repository = repo,
            engine = TempoEngine(clock = clock, segmentIdGenerator = { "seg-${++segSeq}" }),
            clock = clock,
            taskIdGenerator = { "task-${++taskSeq}" },
            zoneId = ZoneOffset.UTC
        )
        val collector = collectState(vm)
        runCurrent()

        vm.onToggleAutoStart(false)
        runCurrent()

        vm.onTitleChanged("Write Daily Review")
        vm.onDurationPresetSelected(20)
        runCurrent()
        vm.onAddTask()
        runCurrent()

        vm.onTitleChanged("Optional cleanup")
        vm.onDurationPresetSelected(10)
        runCurrent()
        vm.onAddTask()
        runCurrent()

        // Complete task 1 in 15m (5m Lead)
        vm.onPlayOrResume()
        runCurrent()
        clock.advance(15 * 60_000L)
        vm.onNextTrack()
        runCurrent()

        val review = vm.uiState.value.review
        assertTrue(review.isToday)
        assertFalse(review.isTimerActive)
        assertEquals(1, review.completedTasksCount)
        assertEquals(2, review.totalTasksCount)
        assertEquals("50%", review.planFactPercentLabel)
        assertEquals("100%", review.focusSharePercentLabel)
        assertEquals("-05:00", review.netDeviationLabel)
        assertEquals(2, review.tasks.size)
        assertEquals(TaskStatus.COMPLETED, review.tasks[0].status)
        assertEquals("-05:00", review.tasks[0].deviationLabel)
        assertEquals(TaskStatus.PENDING, review.tasks[1].status)

        collector.cancel()
        advanceUntilIdle()
    }

    @Test
    fun editAndDeleteTasks_enforceStatusRulesAndRequireConfirmationForActiveTask() = runTest(mainDispatcher) {
        val repo = InMemoryTempoRepository()
        val clock = TestClock()
        var segSeq = 0
        var taskSeq = 0
        val vm = TempoViewModel(
            repository = repo,
            engine = TempoEngine(clock = clock, segmentIdGenerator = { "seg-${++segSeq}" }),
            clock = clock,
            taskIdGenerator = { "task-${++taskSeq}" }
        )
        val collector = collectState(vm)
        runCurrent()

        listOf("Task 1" to 10, "Task 2" to 10, "Task 3" to 15).forEach { (title, mins) ->
            vm.onTitleChanged(title)
            vm.onDurationPresetSelected(mins)
            runCurrent()
            vm.onAddTask()
            runCurrent()
        }

        // Complete task-1 in 8m -> task-2 becomes ACTIVE, task-3 stays PENDING
        vm.onPlayOrResume()
        runCurrent()
        clock.advance(8 * 60_000L)
        vm.onNextTrack()
        runCurrent()

        // Completed task-1 is locked for editing and deletion
        val completedRow = vm.uiState.value.queueTasks.first { it.id == "task-1" }
        assertFalse(completedRow.canEdit)
        assertFalse(completedRow.canDelete)
        vm.onOpenEditTask("task-1")
        vm.onDeleteTaskRequested("task-1")
        runCurrent()
        assertNull(vm.uiState.value.editTaskDialog)
        assertEquals(3, vm.uiState.value.queueTasks.size)

        // Edit PENDING task-3
        vm.onOpenEditTask("task-3")
        runCurrent()
        assertNotNull(vm.uiState.value.editTaskDialog)
        assertFalse(vm.uiState.value.editTaskDialog!!.isActiveTask)
        vm.onEditTaskTitleChanged("Task 3 refined")
        vm.onEditTaskCategorySelected("Study")
        vm.onEditTaskDurationPresetSelected(25)
        runCurrent()
        vm.onSaveEditedTask()
        runCurrent()

        assertNull(vm.uiState.value.editTaskDialog)
        val updatedPending = vm.uiState.value.queueTasks.first { it.id == "task-3" }
        assertEquals("Task 3 refined", updatedPending.title)
        assertEquals("Study", updatedPending.category)
        assertEquals("25m", updatedPending.plannedLabel)

        // Let ACTIVE task-2 run into Lag (12m on 10m plan), then extend duration to 20m
        clock.advance(12 * 60_000L)
        advanceTimeBy(1_000L)
        runCurrent()
        assertEquals(PlaybackPhase.LAGGING, vm.uiState.value.player.phase)

        vm.onOpenEditTask("task-2")
        runCurrent()
        assertTrue(vm.uiState.value.editTaskDialog!!.isActiveTask)
        vm.onEditTaskDurationMinutesChanged("20")
        runCurrent()
        vm.onSaveEditedTask()
        runCurrent()

        assertEquals(PlaybackPhase.FOCUSING, vm.uiState.value.player.phase)
        assertEquals("08:00", vm.uiState.value.player.primaryTimerText)

        // Deleting PENDING task-3 also requires confirmation before removal
        vm.onDeleteTaskRequested("task-3")
        runCurrent()
        assertNotNull(vm.uiState.value.deleteTaskDialog)
        assertFalse(vm.uiState.value.deleteTaskDialog!!.isActiveTask)
        assertEquals(3, vm.uiState.value.queueTasks.size)

        vm.onDismissDeleteTask()
        runCurrent()
        assertNull(vm.uiState.value.deleteTaskDialog)
        assertEquals(3, vm.uiState.value.queueTasks.size)

        vm.onDeleteTaskRequested("task-3")
        runCurrent()
        vm.onConfirmDeleteTask()
        runCurrent()
        assertNull(vm.uiState.value.deleteTaskDialog)
        assertEquals(listOf("task-1", "task-2"), vm.uiState.value.queueTasks.map { it.id })

        // Deleting ACTIVE task-2 requires confirmation with active flag
        vm.onDeleteTaskRequested("task-2")
        runCurrent()
        assertNotNull(vm.uiState.value.deleteTaskDialog)
        assertTrue(vm.uiState.value.deleteTaskDialog!!.isActiveTask)
        assertEquals("task-2", vm.uiState.value.deleteTaskDialog?.taskId)
        assertEquals(2, vm.uiState.value.queueTasks.size)

        vm.onDismissDeleteTask()
        runCurrent()
        assertNull(vm.uiState.value.deleteTaskDialog)
        assertEquals(PlaybackPhase.FOCUSING, vm.uiState.value.player.phase)

        // Confirming stops timer, removes task-2 and its focus segments, keeps task-1 metrics intact
        vm.onDeleteTaskRequested("task-2")
        runCurrent()
        vm.onConfirmDeleteTask()
        runCurrent()

        assertNull(vm.uiState.value.deleteTaskDialog)
        assertEquals(PlaybackPhase.STOPPED, vm.uiState.value.player.phase)
        assertEquals(listOf("task-1"), vm.uiState.value.queueTasks.map { it.id })
        assertEquals("08:00", vm.uiState.value.player.totalFocusLabel)

        collector.cancel()
        advanceUntilIdle()
    }

    @Test
    fun dayTimeline_persistsExplicitTimeAcrossRestartAndUpdatesNowLineWhenStopped() = runTest(mainDispatcher) {
        val repo = InMemoryTempoRepository()
        val clock = TestClock(now = Instant.parse("2026-12-08T10:00:00Z").toEpochMilli())
        var seq = 0
        val engine = TempoEngine(clock = clock, segmentIdGenerator = { "seg-${++seq}" })
        val vm1 = TempoViewModel(
            repository = repo,
            engine = engine,
            clock = clock,
            taskIdGenerator = { "t-${++seq}" },
            zoneId = ZoneOffset.UTC,
            idleClockTickMillis = 1_000L
        )
        val collector1 = collectState(vm1)
        runCurrent()

        // Create untitled block explicitly at 11:00..11:30
        vm1.onOpenCreateTaskDialog(preferredStartMinute = 11 * 60)
        vm1.onCategorySelected("Study")
        vm1.onDurationPresetSelected(30)
        runCurrent()
        vm1.onAddTask()
        runCurrent()

        assertEquals("10:00", vm1.uiState.value.dayTimeline.nowTimeLabel)
        assertEquals("11:00", vm1.uiState.value.queueTasks.single().startTimeLabel)
        assertEquals("11:30", vm1.uiState.value.queueTasks.single().endTimeLabel)

        // Advance clock by 14m while STOPPED -> Now line advances, block time stays anchored at 11:00..11:30
        clock.advance(14 * 60_000L)
        advanceTimeBy(1_000L)
        runCurrent()
        assertEquals("10:14", vm1.uiState.value.dayTimeline.nowTimeLabel)
        assertEquals("11:00", vm1.uiState.value.queueTasks.single().startTimeLabel)
        assertEquals("11:30", vm1.uiState.value.queueTasks.single().endTimeLabel)

        // Recreate ViewModel (simulate app restart) -> block still anchored at 11:00..11:30
        collector1.cancel()
        clock.advance(10 * 60_000L)

        val vm2 = TempoViewModel(
            repository = repo,
            engine = engine,
            clock = clock,
            zoneId = ZoneOffset.UTC,
            idleClockTickMillis = 1_000L
        )
        val collector2 = collectState(vm2)
        runCurrent()

        assertEquals("10:24", vm2.uiState.value.dayTimeline.nowTimeLabel)
        assertEquals("11:00", vm2.uiState.value.queueTasks.single().startTimeLabel)
        assertEquals("11:30", vm2.uiState.value.queueTasks.single().endTimeLabel)

        // Switch Day Bar to Tomorrow -> Now line hidden, can schedule tomorrow without affecting today
        vm2.onNextDay()
        runCurrent()
        assertFalse(vm2.uiState.value.dayTimeline.isSelectedToday)
        assertNull(vm2.uiState.value.dayTimeline.nowMinuteOfDay)
        assertTrue(vm2.uiState.value.queueTasks.isEmpty())

        vm2.onOpenCreateTaskDialog(preferredStartMinute = 9 * 60)
        vm2.onCategorySelected("Work")
        vm2.onDurationPresetSelected(45)
        runCurrent()
        vm2.onAddTask()
        runCurrent()
        assertEquals(1, vm2.uiState.value.queueTasks.size)
        assertEquals("09:00", vm2.uiState.value.queueTasks.single().startTimeLabel)

        // Jumping back to Today still shows Today's anchored block intact
        vm2.onJumpToToday()
        runCurrent()
        assertTrue(vm2.uiState.value.dayTimeline.isSelectedToday)
        assertEquals(1, vm2.uiState.value.queueTasks.size)
        assertEquals("11:00", vm2.uiState.value.queueTasks.single().startTimeLabel)

        collector2.cancel()
        advanceUntilIdle()
    }

    @Test
    fun settingsCategories_addRenameUpdateColorAndDeleteProtectLast() = runTest(mainDispatcher) {
        val repo = InMemoryTempoRepository()
        val clock = TestClock(now = Instant.parse("2026-12-07T10:00:00Z").toEpochMilli())
        var segSeq = 0
        var taskSeq = 0
        var catSeq = 0
        val vm = TempoViewModel(
            repository = repo,
            engine = TempoEngine(clock = clock, segmentIdGenerator = { "seg-${++segSeq}" }),
            clock = clock,
            taskIdGenerator = { "task-${++taskSeq}" },
            categoryIdGenerator = { "cat-custom-${++catSeq}" },
            zoneId = ZoneOffset.UTC
        )
        val collector = collectState(vm)
        runCurrent()

        // Create task in "Work"
        vm.onCategorySelected("Work")
        vm.onTitleChanged("Build settings screen")
        vm.onDurationPresetSelected(20)
        runCurrent()
        vm.onAddTask()
        runCurrent()

        // Add custom category with duplicate validation
        vm.onOpenAddCategory()
        runCurrent()
        vm.onCategoryEditorNameChanged("work")
        runCurrent()
        assertNotNull(vm.uiState.value.settings.editorDialog?.nameError)
        assertFalse(vm.uiState.value.settings.editorDialog!!.isSaveEnabled)

        vm.onCategoryEditorNameChanged("Design")
        vm.onCategoryEditorColorSelected(0xFFF472B6L)
        runCurrent()
        assertNull(vm.uiState.value.settings.editorDialog?.nameError)
        assertTrue(vm.uiState.value.settings.editorDialog!!.isSaveEnabled)
        vm.onSaveCategoryEditor()
        runCurrent()

        assertTrue(vm.uiState.value.availableCategories.any { it.name == "Design" && it.colorArgb == 0xFFF472B6L })

        // Rename "Work" -> "Engineering" and change color
        vm.onOpenEditCategory("cat-work")
        runCurrent()
        vm.onCategoryEditorNameChanged("Engineering")
        vm.onCategoryEditorColorSelected(0xFFFB7185L)
        runCurrent()
        vm.onSaveCategoryEditor()
        runCurrent()

        // Queue task updates to new name & color
        val renamedTask = vm.uiState.value.queueTasks.single()
        assertEquals("Engineering", renamedTask.category)
        assertEquals(0xFFFB7185L, renamedTask.categoryColorArgb)

        // Delete "Engineering": queue task retains name with neutral null fallback color
        vm.onDeleteCategory("cat-work")
        runCurrent()
        val taskAfterCategoryDelete = vm.uiState.value.queueTasks.single()
        assertEquals("Engineering", taskAfterCategoryDelete.category)
        assertNull(taskAfterCategoryDelete.categoryColorArgb)
        assertTrue(vm.uiState.value.form.selectedCategory != "Engineering")

        // Delete all but one category; the last category cannot be deleted
        val idsToRemove = vm.uiState.value.settings.categories.drop(1).map { it.id }
        idsToRemove.forEach { id ->
            vm.onDeleteCategory(id)
            runCurrent()
        }
        assertEquals(1, vm.uiState.value.settings.categories.size)
        val lastCategory = vm.uiState.value.settings.categories.single()
        assertFalse(lastCategory.canDelete)

        vm.onDeleteCategory(lastCategory.id)
        runCurrent()
        assertEquals(1, vm.uiState.value.settings.categories.size)

        collector.cancel()
        advanceUntilIdle()
    }

    @Test
    fun createTimeBlockDialog_supportsOptionalTitleAndDynamicDayTimeline() = runTest(mainDispatcher) {
        val repo = InMemoryTempoRepository()
        val clock = TestClock(now = Instant.parse("2026-12-08T09:00:00Z").toEpochMilli())
        var seq = 0
        val vm = TempoViewModel(
            repository = repo,
            engine = TempoEngine(clock = clock, segmentIdGenerator = { "seg-${++seq}" }),
            clock = clock,
            taskIdGenerator = { "block-${++seq}" },
            zoneId = ZoneOffset.UTC
        )
        val collector = collectState(vm)
        runCurrent()

        // Open create dialog via FAB action and verify 10-minute minimum duration validation
        assertFalse(vm.uiState.value.form.isDialogOpen)
        vm.onOpenCreateTaskDialog()
        runCurrent()
        assertTrue(vm.uiState.value.form.isDialogOpen)
        assertTrue(vm.uiState.value.form.isSubmitEnabled)

        vm.onDurationMinutesChanged("5")
        runCurrent()
        assertFalse(vm.uiState.value.form.isSubmitEnabled)
        assertEquals("Minimum duration is 10m", vm.uiState.value.form.durationError)

        vm.onDurationMinutesChanged("10")
        runCurrent()
        assertTrue(vm.uiState.value.form.isSubmitEnabled)
        assertNull(vm.uiState.value.form.durationError)

        vm.onCategorySelected("Study")
        vm.onDurationPresetSelected(90)
        runCurrent()
        assertEquals("09:00", vm.uiState.value.form.startTimeLabel)
        assertEquals("10:30", vm.uiState.value.form.endTimeLabel)
        assertEquals("1.5h", vm.uiState.value.form.durationPreviewLabel)
        assertEquals(0xFF60A5FAL, vm.uiState.value.form.selectedCategoryColorArgb)

        vm.onDurationPresetSelected(30)
        runCurrent()
        vm.onAddTask()
        runCurrent()

        assertFalse(vm.uiState.value.form.isDialogOpen)
        val firstBlock = vm.uiState.value.queueTasks.single()
        assertEquals("", firstBlock.title)
        assertEquals("Study", firstBlock.displayTitle)
        assertFalse(firstBlock.hasCustomTitle)
        assertEquals("09:00", firstBlock.startTimeLabel)
        assertEquals("09:30", firstBlock.endTimeLabel)

        // Add second block with custom title -> auto-suggested right after first block at 09:30
        vm.onOpenCreateTaskDialog()
        vm.onCategorySelected("Work")
        vm.onDurationPresetSelected(45)
        vm.onTitleChanged("Deep sprint")
        runCurrent()
        vm.onAddTask()
        runCurrent()

        val blocksBeforeReschedule = vm.uiState.value.queueTasks
        assertEquals("09:30", blocksBeforeReschedule[1].startTimeLabel)
        assertEquals("10:15", blocksBeforeReschedule[1].endTimeLabel)
        assertEquals("Deep sprint", blocksBeforeReschedule[1].displayTitle)
        assertTrue(blocksBeforeReschedule[1].hasCustomTitle)

        // Drag second block into top of first block (08:30) -> clamps flush at 08:15..09:00 without overlapping
        vm.onRescheduleTask(blocksBeforeReschedule[1].id, targetStartMinuteOfDay = 8 * 60 + 30)
        runCurrent()

        val blocksAfterReschedule = vm.uiState.value.queueTasks
        assertEquals("Deep sprint", blocksAfterReschedule[0].displayTitle)
        assertEquals("08:15", blocksAfterReschedule[0].startTimeLabel)
        assertEquals("09:00", blocksAfterReschedule[0].endTimeLabel)
        assertEquals("Study", blocksAfterReschedule[1].displayTitle)
        assertEquals("09:00", blocksAfterReschedule[1].startTimeLabel)
        assertEquals("09:30", blocksAfterReschedule[1].endTimeLabel)

        collector.cancel()
        advanceUntilIdle()
    }

    @Test
    fun playerVinylSpinningAndAppearanceSettings_persistAndResolveCategoryOrCustomColor() = runTest(mainDispatcher) {
        val repo = InMemoryTempoRepository()
        val clock = TestClock(now = Instant.parse("2026-12-08T10:00:00Z").toEpochMilli())
        var segSeq = 0
        var taskSeq = 0
        val engine = TempoEngine(clock = clock, segmentIdGenerator = { "seg-${++segSeq}" })

        val vm1 = TempoViewModel(
            repository = repo,
            engine = engine,
            clock = clock,
            taskIdGenerator = { "t-${++taskSeq}" },
            zoneId = ZoneOffset.UTC
        )
        val collector1 = collectState(vm1)
        runCurrent()

        // Defaults: Dark theme, normal contrast, Auto vinyl color
        assertEquals(AppThemeMode.DARK, vm1.uiState.value.settings.themeMode)
        assertFalse(vm1.uiState.value.settings.highContrast)
        assertNull(vm1.uiState.value.settings.selectedVinylColorArgb)

        // Add Study (0xFF60A5FA) and Health (0xFF34D399) blocks
        vm1.onOpenCreateTaskDialog(preferredStartMinute = 10 * 60)
        vm1.onCategorySelected("Study")
        vm1.onDurationPresetSelected(15)
        runCurrent()
        vm1.onAddTask()
        runCurrent()

        vm1.onOpenCreateTaskDialog(preferredStartMinute = 10 * 60 + 15)
        vm1.onCategorySelected("Health")
        vm1.onDurationPresetSelected(20)
        runCurrent()
        vm1.onAddTask()
        runCurrent()

        // Stopped -> not spinning, preview takes up-next category color (Study)
        assertFalse(vm1.uiState.value.player.isSpinning)
        assertEquals(0xFF60A5FAL, vm1.uiState.value.player.vinylAccentColorArgb)

        // Play -> FOCUSING -> spinning with Study color
        vm1.onPlayOrResume()
        runCurrent()
        assertEquals(PlaybackPhase.FOCUSING, vm1.uiState.value.player.phase)
        assertTrue(vm1.uiState.value.player.isSpinning)
        assertEquals(0xFF60A5FAL, vm1.uiState.value.player.vinylAccentColorArgb)

        // Lagging -> keeps spinning
        clock.advance(18 * 60_000L)
        advanceTimeBy(1_000L)
        runCurrent()
        assertEquals(PlaybackPhase.LAGGING, vm1.uiState.value.player.phase)
        assertTrue(vm1.uiState.value.player.isSpinning)

        // Pause -> IDLE -> stops spinning
        vm1.onPause()
        runCurrent()
        assertEquals(PlaybackPhase.IDLE, vm1.uiState.value.player.phase)
        assertFalse(vm1.uiState.value.player.isSpinning)

        // Next Track -> auto-starts Health -> spinning & vinyl color switches to Health
        vm1.onNextTrack()
        runCurrent()
        assertTrue(vm1.uiState.value.player.isSpinning)
        assertEquals(0xFF34D399L, vm1.uiState.value.player.vinylAccentColorArgb)

        // Update appearance settings: Midnight + High Contrast + fixed Crimson vinyl color
        vm1.onThemeModeSelected(AppThemeMode.MIDNIGHT)
        vm1.onToggleHighContrast(true)
        vm1.onVinylColorSelected(0xFFFB7185L)
        runCurrent()

        assertEquals(AppThemeMode.MIDNIGHT, vm1.uiState.value.settings.themeMode)
        assertTrue(vm1.uiState.value.settings.highContrast)
        assertEquals(0xFFFB7185L, vm1.uiState.value.settings.selectedVinylColorArgb)
        assertEquals(0xFFFB7185L, vm1.uiState.value.player.vinylAccentColorArgb)

        // Verify persistence across ViewModel restart
        collector1.cancel()
        val vm2 = TempoViewModel(
            repository = repo,
            engine = engine,
            clock = clock,
            zoneId = ZoneOffset.UTC
        )
        val collector2 = collectState(vm2)
        runCurrent()

        assertEquals(AppThemeMode.MIDNIGHT, vm2.uiState.value.settings.themeMode)
        assertTrue(vm2.uiState.value.settings.highContrast)
        assertEquals(0xFFFB7185L, vm2.uiState.value.player.vinylAccentColorArgb)

        // Switch back to Auto -> follows active Health category color again
        vm2.onVinylColorSelected(null)
        runCurrent()
        assertNull(vm2.uiState.value.settings.selectedVinylColorArgb)
        assertEquals(0xFF34D399L, vm2.uiState.value.player.vinylAccentColorArgb)

        collector2.cancel()
        advanceUntilIdle()
    }

    @Test
    fun unifiedQueueHistory_keepsPastDaysReadOnlyOnTheirDatesAndScopesPlayerToToday() = runTest(mainDispatcher) {
        val repo = InMemoryTempoRepository()
        val clock = TestClock(now = Instant.parse("2026-12-08T10:00:00Z").toEpochMilli())
        var segSeq = 0
        var taskSeq = 0
        val engine = TempoEngine(clock = clock, segmentIdGenerator = { "seg-${++segSeq}" })

        val vmDay1 = TempoViewModel(
            repository = repo,
            engine = engine,
            clock = clock,
            taskIdGenerator = { "t-${++taskSeq}" },
            zoneId = ZoneOffset.UTC
        )
        val collector1 = collectState(vmDay1)
        runCurrent()

        vmDay1.onToggleAutoStart(false)
        runCurrent()

        // Dec 8: complete 1 block and leave 1 block pending
        vmDay1.onOpenCreateTaskDialog(preferredStartMinute = 10 * 60)
        vmDay1.onTitleChanged("Dec 8 done")
        vmDay1.onDurationPresetSelected(15)
        runCurrent()
        vmDay1.onAddTask()
        runCurrent()

        vmDay1.onOpenCreateTaskDialog(preferredStartMinute = 14 * 60)
        vmDay1.onTitleChanged("Dec 8 missed")
        vmDay1.onDurationPresetSelected(30)
        runCurrent()
        vmDay1.onAddTask()
        runCurrent()

        vmDay1.onPlayOrResume()
        runCurrent()
        clock.advance(15 * 60_000L)
        vmDay1.onNextTrack()
        runCurrent()

        // Pre-plan Dec 9 and Dec 10 blocks
        vmDay1.onNextDay()
        runCurrent()
        vmDay1.onOpenCreateTaskDialog(preferredStartMinute = 9 * 60)
        vmDay1.onTitleChanged("Dec 9 plan")
        vmDay1.onDurationPresetSelected(30)
        runCurrent()
        vmDay1.onAddTask()
        runCurrent()

        vmDay1.onNextDay()
        runCurrent()
        vmDay1.onOpenCreateTaskDialog(preferredStartMinute = 11 * 60)
        vmDay1.onTitleChanged("Dec 10 plan")
        vmDay1.onDurationPresetSelected(45)
        runCurrent()
        vmDay1.onAddTask()
        runCurrent()

        collector1.cancel()

        // Reopen app on Dec 9 morning
        clock.now = Instant.parse("2026-12-09T08:30:00Z").toEpochMilli()
        val vmDay2 = TempoViewModel(
            repository = repo,
            engine = engine,
            clock = clock,
            taskIdGenerator = { "t-${++taskSeq}" },
            zoneId = ZoneOffset.UTC
        )
        val collector2 = collectState(vmDay2)
        runCurrent()

        // Today (Dec 9) shows only Dec 9 block, and Play starts Dec 9 block (never Dec 8 missed!)
        assertTrue(vmDay2.uiState.value.dayTimeline.canAddBlocks)
        assertFalse(vmDay2.uiState.value.dayTimeline.isPastDay)
        assertEquals(listOf("Dec 9 plan"), vmDay2.uiState.value.queueTasks.map { it.title })
        assertEquals("Dec 9 plan", vmDay2.uiState.value.player.upNextTitle)

        vmDay2.onPlayOrResume()
        runCurrent()
        assertEquals("Dec 9 plan", vmDay2.uiState.value.player.activeTaskTitle)

        // Browse back to Dec 8 via Day Bar -> both Dec 8 blocks stay intact on Dec 8, strictly read-only
        vmDay2.onPreviousDay()
        runCurrent()
        assertTrue(vmDay2.uiState.value.dayTimeline.isPastDay)
        assertFalse(vmDay2.uiState.value.dayTimeline.canAddBlocks)
        val dec8Blocks = vmDay2.uiState.value.queueTasks
        assertEquals(listOf("Dec 8 done", "Dec 8 missed"), dec8Blocks.map { it.title })
        assertTrue(dec8Blocks.all { !it.canEdit && !it.canDelete && !it.canDrag })

        // Attempted mutations on past day are ignored
        vmDay2.onOpenCreateTaskDialog(preferredStartMinute = 12 * 60)
        runCurrent()
        assertFalse(vmDay2.uiState.value.form.isDialogOpen)
        vmDay2.onOpenEditTask(dec8Blocks[1].id)
        runCurrent()
        assertNull(vmDay2.uiState.value.editTaskDialog)
        vmDay2.onRescheduleTask(dec8Blocks[1].id, targetStartMinuteOfDay = 16 * 60)
        runCurrent()
        assertEquals("14:00", vmDay2.uiState.value.queueTasks[1].startTimeLabel)

        // Opening Review while viewing Dec 8 shows Dec 8 summary without leaking Dec 9 active timer
        vmDay2.onOpenReview()
        runCurrent()
        val dec8Review = vmDay2.uiState.value.review
        assertFalse(dec8Review.isToday)
        assertFalse(dec8Review.isTimerActive)
        assertEquals(1, dec8Review.completedTasksCount)
        assertEquals(2, dec8Review.totalTasksCount)
        assertEquals("15:00", dec8Review.focusLabel)

        // Dec 10 pre-planned block is preserved and editable
        vmDay2.onJumpToToday()
        vmDay2.onNextDay()
        runCurrent()
        assertTrue(vmDay2.uiState.value.dayTimeline.canAddBlocks)
        assertEquals(listOf("Dec 10 plan"), vmDay2.uiState.value.queueTasks.map { it.title })
        assertTrue(vmDay2.uiState.value.queueTasks.single().canEdit)

        collector2.cancel()
        advanceUntilIdle()
    }

    @Test
    fun playSpecificPendingBlock_activatesItWithoutCompletingEarlierPendingBlocks() = runTest(mainDispatcher) {
        val repo = InMemoryTempoRepository()
        val clock = TestClock(now = Instant.parse("2026-12-09T09:00:00Z").toEpochMilli())
        var seq = 0
        val vm = TempoViewModel(
            repository = repo,
            engine = TempoEngine(clock = clock, segmentIdGenerator = { "seg-${++seq}" }),
            clock = clock,
            taskIdGenerator = { "b-${++seq}" },
            zoneId = ZoneOffset.UTC
        )
        val collector = collectState(vm)
        runCurrent()

        listOf(9 * 60 to "First", 10 * 60 to "Second", 11 * 60 to "Third").forEach { (startMin, title) ->
            vm.onOpenCreateTaskDialog(preferredStartMinute = startMin)
            vm.onTitleChanged(title)
            vm.onDurationPresetSelected(30)
            runCurrent()
            vm.onAddTask()
            runCurrent()
        }

        // Open edit sheet on Tomorrow's block -> canPlayNow must be false
        vm.onNextDay()
        runCurrent()
        vm.onOpenCreateTaskDialog(preferredStartMinute = 9 * 60)
        vm.onTitleChanged("Tomorrow block")
        vm.onDurationPresetSelected(30)
        runCurrent()
        vm.onAddTask()
        runCurrent()
        val tomorrowId = vm.uiState.value.queueTasks.single().id
        vm.onOpenEditTask(tomorrowId)
        runCurrent()
        assertFalse(vm.uiState.value.editTaskDialog!!.canPlayNow)
        vm.onDismissEditTask()
        runCurrent()

        // Jump back to Today, open Third block -> canPlayNow is true -> Play Now activates Third
        vm.onJumpToToday()
        runCurrent()
        val thirdId = vm.uiState.value.queueTasks.first { it.title == "Third" }.id
        vm.onOpenEditTask(thirdId)
        runCurrent()
        assertTrue(vm.uiState.value.editTaskDialog!!.canPlayNow)

        vm.onPlayTaskNow(thirdId)
        runCurrent()

        assertNull(vm.uiState.value.editTaskDialog)
        assertEquals("Third", vm.uiState.value.player.activeTaskTitle)
        assertEquals(PlaybackPhase.FOCUSING, vm.uiState.value.player.phase)

        // Earlier blocks First and Second stay PENDING (not COMPLETED!)
        val byTitle = vm.uiState.value.queueTasks.associateBy { it.title }
        assertEquals(TaskStatus.PENDING, byTitle.getValue("First").status)
        assertEquals(TaskStatus.PENDING, byTitle.getValue("Second").status)
        assertEquals(TaskStatus.ACTIVE, byTitle.getValue("Third").status)

        collector.cancel()
        advanceUntilIdle()
    }

    private fun TestScope.collectState(vm: TempoViewModel) =
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
            vm.uiState.collect()
        }

    @Test
    fun playbackServiceController_syncsLifecycleWithSessionAndExternalNotificationActions() = runTest(mainDispatcher) {
        val repo = InMemoryTempoRepository()
        val clock = TestClock(now = Instant.parse("2026-12-09T10:00:00Z").toEpochMilli())
        var segSeq = 0
        var taskSeq = 0
        val engine = TempoEngine(clock = clock, segmentIdGenerator = { "seg-${++segSeq}" })

        var ensureRunningCalls = 0
        var stopCalls = 0
        val fakeServiceController = object : PlaybackServiceController {
            override fun ensureRunning() {
                ensureRunningCalls += 1
            }

            override fun stopIfRunning() {
                stopCalls += 1
            }
        }

        val vm = TempoViewModel(
            repository = repo,
            engine = engine,
            clock = clock,
            playbackServiceController = fakeServiceController,
            taskIdGenerator = { "t-${++taskSeq}" },
            zoneId = ZoneOffset.UTC
        )
        val collector = collectState(vm)
        runCurrent()

        // Initially STOPPED -> service is not started or stopped needlessly
        assertEquals(0, ensureRunningCalls)
        assertEquals(0, stopCalls)

        vm.onToggleAutoStart(false)
        vm.onOpenCreateTaskDialog(preferredStartMinute = 10 * 60)
        vm.onTitleChanged("Design review")
        vm.onDurationPresetSelected(15)
        runCurrent()
        vm.onAddTask()
        runCurrent()

        // Start playback -> Foreground Service requested once
        vm.onPlayOrResume()
        runCurrent()
        assertEquals(1, ensureRunningCalls)
        assertEquals(0, stopCalls)

        // Pause triggered externally (simulating notification Pause action via repository) -> stays running in IDLE
        repo.updateSession { state -> engine.pause(state, nowMillis = clock.nowMillis() + 60_000L) }
        runCurrent()
        assertEquals(PlaybackPhase.IDLE, vm.uiState.value.player.phase)
        assertEquals(1, ensureRunningCalls)
        assertEquals(0, stopCalls)

        // Next Track triggered externally (simulating notification Next Track action) -> stops session and service
        repo.updateSession { state -> engine.nextTrack(state, nowMillis = clock.nowMillis() + 120_000L) }
        runCurrent()
        assertEquals(PlaybackPhase.STOPPED, vm.uiState.value.player.phase)
        assertEquals(1, ensureRunningCalls)
        assertEquals(1, stopCalls)

        collector.cancel()
        advanceUntilIdle()
    }

    @Test
    fun skipTrack_switchesToNextBlockTodayWithoutCompletingAndDisablesWhenSingleBlock() = runTest(mainDispatcher) {
        val repo = InMemoryTempoRepository()
        val clock = TestClock(now = Instant.parse("2026-12-09T09:00:00Z").toEpochMilli())
        var seq = 0
        val vm = TempoViewModel(
            repository = repo,
            engine = TempoEngine(clock = clock, segmentIdGenerator = { "seg-${++seq}" }),
            clock = clock,
            taskIdGenerator = { "b-${++seq}" },
            zoneId = ZoneOffset.UTC
        )
        val collector = collectState(vm)
        runCurrent()

        vm.onOpenCreateTaskDialog(preferredStartMinute = 9 * 60)
        vm.onTitleChanged("Alpha")
        vm.onDurationPresetSelected(25)
        runCurrent()
        vm.onAddTask()
        runCurrent()

        vm.onPlayOrResume()
        runCurrent()
        // Only 1 unfinished block today -> canSkipTrack is false
        assertFalse(vm.uiState.value.player.canSkipTrack)

        // Add second block today -> canSkipTrack becomes true
        vm.onOpenCreateTaskDialog(preferredStartMinute = 10 * 60)
        vm.onTitleChanged("Beta")
        vm.onDurationPresetSelected(30)
        runCurrent()
        vm.onAddTask()
        runCurrent()
        assertTrue(vm.uiState.value.player.canSkipTrack)

        // Skip Alpha -> activates Beta, keeps Alpha PENDING
        clock.advance(4 * 60_000L)
        vm.onSkipTrack()
        runCurrent()
        assertEquals("Beta", vm.uiState.value.player.activeTaskTitle)
        val byTitle = vm.uiState.value.queueTasks.associateBy { it.title }
        assertEquals(TaskStatus.PENDING, byTitle.getValue("Alpha").status)
        assertEquals(TaskStatus.ACTIVE, byTitle.getValue("Beta").status)

        // Skip Beta -> cycles back to Alpha starting fresh at full 25:00
        vm.onSkipTrack()
        runCurrent()
        assertEquals("Alpha", vm.uiState.value.player.activeTaskTitle)
        assertEquals("25:00", vm.uiState.value.player.primaryTimerText)

        collector.cancel()
        advanceUntilIdle()
    }

    @Test
    fun fullStopAndIdle30MinuteAutoStop_preserveFocusDiscardForgottenIdleAndStopService() = runTest(mainDispatcher) {
        val repo = InMemoryTempoRepository()
        val clock = TestClock(now = Instant.parse("2026-12-09T09:00:00Z").toEpochMilli())
        var segSeq = 0
        var taskSeq = 0
        val engine = TempoEngine(clock = clock, segmentIdGenerator = { "seg-${++segSeq}" })

        var stopServiceCalls = 0
        val serviceController = object : PlaybackServiceController {
            override fun ensureRunning() = Unit
            override fun stopIfRunning() {
                stopServiceCalls += 1
            }
        }

        val vm = TempoViewModel(
            repository = repo,
            engine = engine,
            clock = clock,
            playbackServiceController = serviceController,
            taskIdGenerator = { "t-${++taskSeq}" },
            zoneId = ZoneOffset.UTC
        )
        val collector = collectState(vm)
        runCurrent()

        vm.onOpenCreateTaskDialog(preferredStartMinute = 9 * 60)
        vm.onTitleChanged("Deep writing")
        vm.onDurationPresetSelected(30)
        runCurrent()
        vm.onAddTask()
        runCurrent()

        // Start, focus 6m, then manual Full Stop -> returns to PENDING preserving 6m focus
        vm.onPlayOrResume()
        runCurrent()
        assertTrue(vm.uiState.value.player.canStopSession)

        clock.advance(6 * 60_000L)
        vm.onStopSession()
        runCurrent()

        assertEquals(PlaybackPhase.STOPPED, vm.uiState.value.player.phase)
        assertFalse(vm.uiState.value.player.canStopSession)
        assertEquals(1, stopServiceCalls)
        assertEquals(TaskStatus.PENDING, vm.uiState.value.queueTasks.single().status)
        assertEquals("06:00", vm.uiState.value.review.focusLabel)

        // Start again (picks up 6m already done), focus 4m more, pause into IDLE, and leave paused > 30m
        vm.onPlayOrResume()
        runCurrent()
        clock.advance(4 * 60_000L)
        vm.onPause()
        runCurrent()
        assertEquals(PlaybackPhase.IDLE, vm.uiState.value.player.phase)
        assertTrue(vm.uiState.value.player.canStopSession)

        // Advance clock by 31 minutes and tick -> auto-stops, discards forgotten IDLE, keeps 10m focus!
        clock.advance(31 * 60_000L)
        advanceTimeBy(1_000L)
        runCurrent()

        assertEquals(PlaybackPhase.STOPPED, vm.uiState.value.player.phase)
        assertFalse(vm.uiState.value.player.canStopSession)
        assertEquals(2, stopServiceCalls)
        assertEquals(TaskStatus.PENDING, vm.uiState.value.queueTasks.single().status)
        assertEquals("10:00", vm.uiState.value.review.focusLabel)
        assertEquals("00:00", vm.uiState.value.review.idleLabel)

        collector.cancel()
        advanceUntilIdle()
    }

    @Test
    fun reviewPeriodNavigation_switchesDayWeekMonthClampsFutureAndDrillsDownIntoDay() = runTest(mainDispatcher) {
        val repo = InMemoryTempoRepository()
        // Wednesday, Dec 9, 2026 (week Mon Dec 7 – Sun Dec 13; month Dec 2026 starts Tuesday -> 1 leading slot)
        val clock = TestClock(now = Instant.parse("2026-12-09T10:00:00Z").toEpochMilli())
        var segSeq = 0
        var taskSeq = 0
        val engine = TempoEngine(clock = clock, segmentIdGenerator = { "seg-${++segSeq}" })
        val vm = TempoViewModel(
            repository = repo,
            engine = engine,
            clock = clock,
            taskIdGenerator = { "t-${++taskSeq}" },
            zoneId = ZoneOffset.UTC
        )
        val collector = collectState(vm)
        runCurrent()

        vm.onToggleAutoStart(false)
        vm.onOpenCreateTaskDialog(preferredStartMinute = 10 * 60)
        vm.onCategorySelected("Study")
        vm.onTitleChanged("Algorithms")
        vm.onDurationPresetSelected(20)
        runCurrent()
        vm.onAddTask()
        runCurrent()

        // Complete block in 20m -> On Beat
        vm.onPlayOrResume()
        runCurrent()
        clock.advance(20 * 60_000L)
        vm.onNextTrack()
        runCurrent()

        // Default DAY mode on Today: cannot go forward past Today
        val dayReview = vm.uiState.value.review
        assertEquals(ReviewPeriod.DAY, dayReview.period)
        assertTrue(dayReview.isCurrentPeriod)
        assertFalse(dayReview.canGoNextPeriod)
        assertEquals(RhythmStatus.ON_BEAT, dayReview.rhythmStatus)
        assertEquals("20m", dayReview.heroFocusLabel)
        assertEquals(1, dayReview.categories.size)
        assertEquals("Study", dayReview.categories.single().category)
        assertEquals(0xFF60A5FAL, dayReview.categories.single().colorArgb)

        // Switch to WEEK: 7 Mon–Sun bars, Dec 9 (Wednesday, index 2) has full bar height, future days flagged
        vm.onReviewPeriodSelected(ReviewPeriod.WEEK)
        runCurrent()
        val weekReview = vm.uiState.value.review
        assertEquals(ReviewPeriod.WEEK, weekReview.period)
        assertEquals("7 – 13 Dec", weekReview.periodTitle)
        assertFalse(weekReview.canGoNextPeriod)
        assertEquals(7, weekReview.weekBars.size)
        assertTrue(weekReview.weekBars[2].isToday)
        assertEquals(1f, weekReview.weekBars[2].barHeightFraction)
        assertTrue(weekReview.weekBars[3].isFuture)

        // Previous week enables Next button; Next returns to current week
        vm.onReviewPreviousPeriod()
        runCurrent()
        assertFalse(vm.uiState.value.review.isCurrentPeriod)
        assertTrue(vm.uiState.value.review.canGoNextPeriod)
        assertEquals("30 Nov – 6 Dec", vm.uiState.value.review.periodTitle)

        vm.onReviewNextPeriod()
        runCurrent()
        assertTrue(vm.uiState.value.review.isCurrentPeriod)
        assertFalse(vm.uiState.value.review.canGoNextPeriod)

        // Switch to MONTH: Dec 2026 has 31 cells and 1 leading empty slot (Dec 1 is Tuesday)
        vm.onReviewPeriodSelected(ReviewPeriod.MONTH)
        runCurrent()
        val monthReview = vm.uiState.value.review
        assertEquals(ReviewPeriod.MONTH, monthReview.period)
        assertEquals("December 2026", monthReview.periodTitle)
        assertEquals(1, monthReview.monthLeadingEmptySlots)
        assertEquals(31, monthReview.monthCells.size)
        assertTrue(monthReview.monthCells[8].isToday)
        assertTrue(monthReview.monthCells[8].intensityLevel >= 1)
        assertTrue(monthReview.monthCells[9].isFuture)

        // Tapping a future day cell is ignored
        vm.onReviewDaySelected(monthReview.monthCells[9].epochDay)
        runCurrent()
        assertEquals(ReviewPeriod.MONTH, vm.uiState.value.review.period)

        // Tapping a past day cell drills down into DAY mode for that day
        val dec8EpochDay = monthReview.monthCells[7].epochDay
        vm.onReviewDaySelected(dec8EpochDay)
        runCurrent()
        assertEquals(ReviewPeriod.DAY, vm.uiState.value.review.period)
        assertFalse(vm.uiState.value.review.isToday)
        assertTrue(vm.uiState.value.review.canGoNextPeriod)

        collector.cancel()
        advanceUntilIdle()
    }
}
