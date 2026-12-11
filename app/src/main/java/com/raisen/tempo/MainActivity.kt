package com.raisen.tempo

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.PlaylistPlay
import androidx.compose.material.icons.rounded.PlayCircle
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.raisen.tempo.domain.model.AppThemeMode
import com.raisen.tempo.domain.model.ReviewPeriod
import com.raisen.tempo.feature.player.PlayerScreen
import com.raisen.tempo.feature.queue.QueueScreen
import com.raisen.tempo.feature.review.ReviewScreen
import com.raisen.tempo.feature.settings.SettingsScreen
import com.raisen.tempo.feature.tempo.TempoTab
import com.raisen.tempo.feature.tempo.TempoUiState
import com.raisen.tempo.feature.tempo.TempoViewModel
import com.raisen.tempo.ui.theme.TempoBg
import com.raisen.tempo.ui.theme.TempoFocusAccent
import com.raisen.tempo.ui.theme.TempoOnSurface
import com.raisen.tempo.ui.theme.TempoOnSurfaceMuted
import com.raisen.tempo.ui.theme.TempoSurface
import com.raisen.tempo.ui.theme.TempoTheme

private enum class SecondaryDestination {
    NONE,
    SETTINGS,
    DAILY_REVIEW
}

class MainActivity : ComponentActivity() {

    private var openPlayerTrigger by mutableIntStateOf(0)
    private var showNotificationRationale by mutableStateOf(false)

    private val requestNotificationPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        setNotificationPromptDismissed(!granted)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        handleIncomingIntent(intent)
        checkInitialNotificationPrompt()

        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(Color.TRANSPARENT)
        )
        val container = (application as TempoApplication).container
        setContent {
            val viewModel: TempoViewModel = viewModel(factory = container.tempoViewModelFactory)
            val uiState by viewModel.uiState.collectAsStateWithLifecycle()
            val isLightTheme = uiState.settings.themeMode == AppThemeMode.LIGHT

            LaunchedEffect(isLightTheme) {
                enableEdgeToEdge(
                    statusBarStyle = if (isLightTheme) {
                        SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT)
                    } else {
                        SystemBarStyle.dark(Color.TRANSPARENT)
                    },
                    navigationBarStyle = if (isLightTheme) {
                        SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT)
                    } else {
                        SystemBarStyle.dark(Color.TRANSPARENT)
                    }
                )
            }

            TempoTheme(
                themeMode = uiState.settings.themeMode,
                highContrast = uiState.settings.highContrast
            ) {
                if (showNotificationRationale) {
                    NotificationPermissionRationaleDialog(
                        onAllow = {
                            showNotificationRationale = false
                            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                                requestNotificationPermissionLauncher.launch(
                                    Manifest.permission.POST_NOTIFICATIONS
                                )
                            }
                        },
                        onDismiss = {
                            setNotificationPromptDismissed(true)
                            showNotificationRationale = false
                        }
                    )
                }

                TempoRootScreen(
                    uiState = uiState,
                    openPlayerTrigger = openPlayerTrigger,
                    onPlayOrResume = viewModel::onPlayOrResume,
                    onPause = viewModel::onPause,
                    onStopSession = viewModel::onStopSession,
                    onNextTrack = viewModel::onNextTrack,
                    onSkipTrack = viewModel::onSkipTrack,
                    onToggleAutoStart = viewModel::onToggleAutoStart,
                    onThemeModeSelected = viewModel::onThemeModeSelected,
                    onToggleHighContrast = viewModel::onToggleHighContrast,
                    onVinylColorSelected = viewModel::onVinylColorSelected,
                    onSelectDate = viewModel::onSelectDate,
                    onPreviousDay = viewModel::onPreviousDay,
                    onNextDay = viewModel::onNextDay,
                    onJumpToToday = viewModel::onJumpToToday,
                    onOpenReview = viewModel::onOpenReview,
                    onReviewPeriodSelected = viewModel::onReviewPeriodSelected,
                    onReviewPreviousPeriod = viewModel::onReviewPreviousPeriod,
                    onReviewNextPeriod = viewModel::onReviewNextPeriod,
                    onReviewJumpToCurrentPeriod = viewModel::onReviewJumpToCurrentPeriod,
                    onReviewDaySelected = viewModel::onReviewDaySelected,
                    onOpenCreateTaskDialog = viewModel::onOpenCreateTaskDialog,
                    onDismissCreateTaskDialog = viewModel::onDismissCreateTaskDialog,
                    onCreateDateChanged = viewModel::onCreateDateChanged,
                    onCreateStartTimeChanged = viewModel::onCreateStartTimeChanged,
                    onTitleChanged = viewModel::onTitleChanged,
                    onCategorySelected = viewModel::onCategorySelected,
                    onDurationMinutesChanged = viewModel::onDurationMinutesChanged,
                    onDurationPresetSelected = viewModel::onDurationPresetSelected,
                    onAddTask = viewModel::onAddTask,
                    onRescheduleTask = viewModel::onRescheduleTask,
                    onOpenEditTask = viewModel::onOpenEditTask,
                    onEditTaskDateChanged = viewModel::onEditTaskDateChanged,
                    onEditTaskStartTimeChanged = viewModel::onEditTaskStartTimeChanged,
                    onEditTaskTitleChanged = viewModel::onEditTaskTitleChanged,
                    onEditTaskCategorySelected = viewModel::onEditTaskCategorySelected,
                    onEditTaskDurationMinutesChanged = viewModel::onEditTaskDurationMinutesChanged,
                    onEditTaskDurationPresetSelected = viewModel::onEditTaskDurationPresetSelected,
                    onDismissEditTask = viewModel::onDismissEditTask,
                    onSaveEditedTask = viewModel::onSaveEditedTask,
                    onPlayTaskNow = viewModel::onPlayTaskNow,
                    onDeleteTaskRequested = viewModel::onDeleteTaskRequested,
                    onConfirmDeleteTask = viewModel::onConfirmDeleteTask,
                    onDismissDeleteTask = viewModel::onDismissDeleteTask,
                    onOpenAddCategory = viewModel::onOpenAddCategory,
                    onOpenEditCategory = viewModel::onOpenEditCategory,
                    onCategoryEditorNameChanged = viewModel::onCategoryEditorNameChanged,
                    onCategoryEditorColorSelected = viewModel::onCategoryEditorColorSelected,
                    onDismissCategoryEditor = viewModel::onDismissCategoryEditor,
                    onSaveCategoryEditor = viewModel::onSaveCategoryEditor,
                    onDeleteCategory = viewModel::onDeleteCategory
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleIncomingIntent(intent)
    }

    private fun handleIncomingIntent(intent: Intent?) {
        if (intent?.getBooleanExtra(EXTRA_OPEN_PLAYER, false) == true) {
            openPlayerTrigger += 1
        }
    }

    private fun checkInitialNotificationPrompt() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return
        val granted = ContextCompat.checkSelfPermission(
            this,
            Manifest.permission.POST_NOTIFICATIONS
        ) == PackageManager.PERMISSION_GRANTED
        if (granted) {
            setNotificationPromptDismissed(false)
            showNotificationRationale = false
            return
        }

        val prefs = getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        if (!prefs.getBoolean(KEY_NOTIFICATION_PROMPT_DISMISSED, false)) {
            showNotificationRationale = true
        }
    }

    private fun setNotificationPromptDismissed(dismissed: Boolean) {
        getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putBoolean(KEY_NOTIFICATION_PROMPT_DISMISSED, dismissed)
            .apply()
    }

    companion object {
        const val EXTRA_OPEN_PLAYER = "com.raisen.tempo.extra.OPEN_PLAYER"
        private const val PREFS_NAME = "tempo_app_prefs"
        private const val KEY_NOTIFICATION_PROMPT_DISMISSED = "notification_prompt_dismissed"
    }
}

@Composable
private fun NotificationPermissionRationaleDialog(
    onAllow: () -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = TempoSurface,
        titleContentColor = TempoOnSurface,
        textContentColor = TempoOnSurfaceMuted,
        title = { Text("Enable timer notifications") },
        text = {
            Text(
                "Notifications let Tempo display your live focus timer, Lag indicator, and quick Pause / Next Track controls in the notification shade."
            )
        },
        confirmButton = {
            TextButton(onClick = onAllow) {
                Text("Allow", color = TempoFocusAccent)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Not now", color = TempoOnSurfaceMuted)
            }
        }
    )
}

@Composable
private fun TempoRootScreen(
    uiState: TempoUiState,
    openPlayerTrigger: Int,
    onPlayOrResume: () -> Unit,
    onPause: () -> Unit,
    onStopSession: () -> Unit,
    onNextTrack: () -> Unit,
    onSkipTrack: () -> Unit,
    onToggleAutoStart: (Boolean) -> Unit,
    onThemeModeSelected: (AppThemeMode) -> Unit,
    onToggleHighContrast: (Boolean) -> Unit,
    onVinylColorSelected: (Long?) -> Unit,
    onSelectDate: (Long) -> Unit,
    onPreviousDay: () -> Unit,
    onNextDay: () -> Unit,
    onJumpToToday: () -> Unit,
    onOpenReview: () -> Unit,
    onReviewPeriodSelected: (ReviewPeriod) -> Unit,
    onReviewPreviousPeriod: () -> Unit,
    onReviewNextPeriod: () -> Unit,
    onReviewJumpToCurrentPeriod: () -> Unit,
    onReviewDaySelected: (Long) -> Unit,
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
    onOpenAddCategory: () -> Unit,
    onOpenEditCategory: (String) -> Unit,
    onCategoryEditorNameChanged: (String) -> Unit,
    onCategoryEditorColorSelected: (Long) -> Unit,
    onDismissCategoryEditor: () -> Unit,
    onSaveCategoryEditor: () -> Unit,
    onDeleteCategory: (String) -> Unit
) {
    var selectedTab by rememberSaveable { mutableStateOf(TempoTab.PLAYER) }
    var secondaryDestination by rememberSaveable { mutableStateOf(SecondaryDestination.NONE) }

    LaunchedEffect(openPlayerTrigger) {
        if (openPlayerTrigger > 0) {
            secondaryDestination = SecondaryDestination.NONE
            selectedTab = TempoTab.PLAYER
        }
    }

    BackHandler(enabled = secondaryDestination != SecondaryDestination.NONE) {
        secondaryDestination = SecondaryDestination.NONE
    }

    Scaffold(
        modifier = Modifier.fillMaxSize(),
        containerColor = TempoBg,
        bottomBar = {
            if (secondaryDestination == SecondaryDestination.NONE) {
                NavigationBar(containerColor = TempoSurface) {
                    NavigationBarItem(
                        selected = selectedTab == TempoTab.PLAYER,
                        onClick = { selectedTab = TempoTab.PLAYER },
                        icon = {
                            Icon(
                                imageVector = Icons.Rounded.PlayCircle,
                                contentDescription = "Player"
                            )
                        },
                        label = { Text("Player") }
                    )
                    NavigationBarItem(
                        selected = selectedTab == TempoTab.QUEUE,
                        onClick = { selectedTab = TempoTab.QUEUE },
                        icon = {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.PlaylistPlay,
                                contentDescription = "Queue"
                            )
                        },
                        label = { Text("Queue") }
                    )
                }
            }
        }
    ) { innerPadding ->
        when (secondaryDestination) {
            SecondaryDestination.SETTINGS -> SettingsScreen(
                settings = uiState.settings,
                onNavigateBack = { secondaryDestination = SecondaryDestination.NONE },
                onToggleAutoStart = onToggleAutoStart,
                onThemeModeSelected = onThemeModeSelected,
                onToggleHighContrast = onToggleHighContrast,
                onVinylColorSelected = onVinylColorSelected,
                onOpenAddCategory = onOpenAddCategory,
                onOpenEditCategory = onOpenEditCategory,
                onCategoryEditorNameChanged = onCategoryEditorNameChanged,
                onCategoryEditorColorSelected = onCategoryEditorColorSelected,
                onDismissCategoryEditor = onDismissCategoryEditor,
                onSaveCategoryEditor = onSaveCategoryEditor,
                onDeleteCategory = onDeleteCategory,
                modifier = Modifier.padding(innerPadding)
            )

            SecondaryDestination.DAILY_REVIEW -> ReviewScreen(
                review = uiState.review,
                onNavigateBack = { secondaryDestination = SecondaryDestination.NONE },
                onPeriodSelected = onReviewPeriodSelected,
                onPreviousPeriod = onReviewPreviousPeriod,
                onNextPeriod = onReviewNextPeriod,
                onJumpToCurrentPeriod = onReviewJumpToCurrentPeriod,
                onDaySelected = onReviewDaySelected,
                modifier = Modifier.padding(innerPadding)
            )

            SecondaryDestination.NONE -> when (selectedTab) {
                TempoTab.PLAYER -> PlayerScreen(
                    player = uiState.player,
                    onPlayOrResume = onPlayOrResume,
                    onPause = onPause,
                    onStopSession = onStopSession,
                    onNextTrack = onNextTrack,
                    onSkipTrack = onSkipTrack,
                    onOpenQueue = { selectedTab = TempoTab.QUEUE },
                    onOpenSettings = { secondaryDestination = SecondaryDestination.SETTINGS },
                    modifier = Modifier.padding(innerPadding)
                )

                TempoTab.QUEUE -> QueueScreen(
                    uiState = uiState,
                    onSelectDate = onSelectDate,
                    onPreviousDay = onPreviousDay,
                    onNextDay = onNextDay,
                    onJumpToToday = onJumpToToday,
                    onOpenCreateTaskDialog = onOpenCreateTaskDialog,
                    onDismissCreateTaskDialog = onDismissCreateTaskDialog,
                    onCreateDateChanged = onCreateDateChanged,
                    onCreateStartTimeChanged = onCreateStartTimeChanged,
                    onTitleChanged = onTitleChanged,
                    onCategorySelected = onCategorySelected,
                    onDurationMinutesChanged = onDurationMinutesChanged,
                    onDurationPresetSelected = onDurationPresetSelected,
                    onAddTask = onAddTask,
                    onRescheduleTask = onRescheduleTask,
                    onOpenEditTask = onOpenEditTask,
                    onEditTaskDateChanged = onEditTaskDateChanged,
                    onEditTaskStartTimeChanged = onEditTaskStartTimeChanged,
                    onEditTaskTitleChanged = onEditTaskTitleChanged,
                    onEditTaskCategorySelected = onEditTaskCategorySelected,
                    onEditTaskDurationMinutesChanged = onEditTaskDurationMinutesChanged,
                    onEditTaskDurationPresetSelected = onEditTaskDurationPresetSelected,
                    onDismissEditTask = onDismissEditTask,
                    onSaveEditedTask = onSaveEditedTask,
                    onPlayTaskNow = { taskId ->
                        onPlayTaskNow(taskId)
                        selectedTab = TempoTab.PLAYER
                    },
                    onDeleteTaskRequested = onDeleteTaskRequested,
                    onConfirmDeleteTask = onConfirmDeleteTask,
                    onDismissDeleteTask = onDismissDeleteTask,
                    onOpenDailyReview = {
                        onOpenReview()
                        secondaryDestination = SecondaryDestination.DAILY_REVIEW
                    },
                    modifier = Modifier.padding(innerPadding)
                )
            }
        }
    }
}
