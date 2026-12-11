package com.raisen.tempo.notification

import android.app.Notification
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import android.os.SystemClock
import android.view.View
import android.widget.RemoteViews
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.raisen.tempo.MainActivity
import com.raisen.tempo.R
import com.raisen.tempo.TempoApplication
import com.raisen.tempo.domain.engine.DayBounds
import com.raisen.tempo.domain.model.CategoryCatalog
import com.raisen.tempo.domain.model.PlaybackPhase
import com.raisen.tempo.domain.model.PlaybackStatus
import kotlin.math.abs
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.launch

@OptIn(ExperimentalCoroutinesApi::class)
class TempoPlaybackService : Service() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    private var observerJob: Job? = null
    private var isInForeground = false
    private var hasObservedActiveSession = false
    private var lastRenderKey: NotificationRenderKey? = null
    private var lastChronometerBaseMillis: Long = Long.MIN_VALUE

    private data class NotificationRenderKey(
        val phase: PlaybackPhase,
        val title: String,
        val subtitle: String,
        val phaseBadgeLabel: String,
        val vinylAccentColorArgb: Int,
        val isPaused: Boolean,
        val isLagging: Boolean,
        val canSkipTrack: Boolean,
        val showStopAction: Boolean,
        val progressBucket: Int
    )

    private val container by lazy { (application as TempoApplication).container }
    private val notificationManager by lazy { getSystemService(NotificationManager::class.java) }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        TempoNotificationChannels.ensureCreated(this)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        TempoNotificationChannels.ensureCreated(this)

        when (intent?.action) {
            ACTION_STOP -> {
                stopAndDismiss()
                return START_NOT_STICKY
            }

            ACTION_PAUSE -> {
                ensureForegroundStarted()
                ensureObservingSession()
                handlePause()
            }

            ACTION_RESUME -> {
                ensureForegroundStarted()
                ensureObservingSession()
                handleResume()
            }

            ACTION_NEXT_TRACK -> {
                ensureForegroundStarted()
                ensureObservingSession()
                handleCompleteTrack()
            }

            ACTION_SKIP_TRACK -> {
                ensureForegroundStarted()
                ensureObservingSession()
                handleSkipTrack()
            }

            ACTION_STOP_SESSION -> {
                ensureForegroundStarted()
                ensureObservingSession()
                handleStopSession()
            }

            else -> {
                ensureForegroundStarted()
                ensureObservingSession()
            }
        }

        return START_NOT_STICKY
    }

    override fun onDestroy() {
        observerJob?.cancel()
        serviceScope.cancel()
        isInForeground = false
        super.onDestroy()
    }

    private fun handlePause() {
        serviceScope.launch {
            val now = container.clock.nowMillis()
            container.repository.updateSession { state ->
                container.engine.pause(state, nowMillis = now)
            }
        }
    }

    private fun handleResume() {
        serviceScope.launch {
            val now = container.clock.nowMillis()
            val todayBounds = DayBounds.forEpochMillis(now)
            container.repository.updateSession { state ->
                container.engine.play(
                    state = state,
                    nowMillis = now,
                    todayBounds = todayBounds
                )
            }
        }
    }

    private fun handleCompleteTrack() {
        serviceScope.launch {
            val now = container.clock.nowMillis()
            val todayBounds = DayBounds.forEpochMillis(now)
            container.repository.updateSession { state ->
                container.engine.nextTrack(
                    state = state,
                    nowMillis = now,
                    todayBounds = todayBounds
                )
            }
        }
    }

    private fun handleSkipTrack() {
        serviceScope.launch {
            val now = container.clock.nowMillis()
            val todayBounds = DayBounds.forEpochMillis(now)
            container.repository.updateSession { state ->
                container.engine.skipTrack(
                    state = state,
                    nowMillis = now,
                    todayBounds = todayBounds
                )
            }
        }
    }

    private fun handleStopSession() {
        serviceScope.launch {
            val now = container.clock.nowMillis()
            container.repository.updateSession { state ->
                container.engine.stopSession(
                    state = state,
                    nowMillis = now
                )
            }
        }
    }

    private fun ensureForegroundStarted() {
        if (isInForeground) return
        startForegroundCompat(buildBootstrapNotification())
        isInForeground = true
    }

    private fun ensureObservingSession() {
        if (observerJob?.isActive == true) return
        observerJob = serviceScope.launch {
            combine(
                container.repository.observeSession(),
                container.repository.observeCategories()
            ) { persisted, categories ->
                persisted to categories
            }
                .flatMapLatest { (persisted, categories) ->
                    flow {
                        val session = persisted.sessionState
                        if (session.playbackStatus == PlaybackStatus.STOPPED || session.activeTask == null) {
                            emit(null)
                        } else {
                            val effectiveCategories = categories.ifEmpty { CategoryCatalog.defaultPresets }
                            while (true) {
                                val now = container.clock.nowMillis()
                                if (session.playbackStatus == PlaybackStatus.IDLE &&
                                    container.engine.autoStopIfIdleExpired(session, nowMillis = now) != null
                                ) {
                                    container.repository.updateSession { latest ->
                                        container.engine.autoStopIfIdleExpired(
                                            state = latest,
                                            nowMillis = container.clock.nowMillis()
                                        ) ?: latest
                                    }
                                    break
                                }
                                val todayBounds = DayBounds.forEpochMillis(now)
                                val snapshot = container.engine.activeTrackSnapshot(
                                    state = session,
                                    nowMillis = now
                                )
                                val activeCategoryColor = snapshot.activeTask?.category
                                    ?.takeIf { it.isNotBlank() }
                                    ?.let { CategoryCatalog.colorForName(effectiveCategories, it) }
                                val resolvedVinylColor = session.settings.vinylColorArgb ?: activeCategoryColor
                                val canSkip = container.engine.nextSkipTargetId(session, todayBounds) != null

                                emit(
                                    PlaybackNotificationFormatter.format(
                                        snapshot = snapshot,
                                        resolvedVinylColorArgb = resolvedVinylColor,
                                        canSkipTrack = canSkip
                                    )
                                )
                                delay(TICK_INTERVAL_MILLIS)
                            }
                        }
                    }
                }
                .collectLatest { content ->
                    if (content == null) {
                        if (!hasObservedActiveSession) {
                            // Brief grace window in case Room commit finishes right after service startup
                            delay(STARTUP_STOP_GRACE_MILLIS)
                        }
                        stopAndDismiss()
                    } else {
                        hasObservedActiveSession = true
                        val renderKey = content.toRenderKey()
                        val expectedBase = computeChronometerBase(content)
                        val chronometerDrifted = lastChronometerBaseMillis == Long.MIN_VALUE ||
                            abs(expectedBase - lastChronometerBaseMillis) > CHRONOMETER_DRIFT_TOLERANCE_MILLIS

                        if (renderKey != lastRenderKey || chronometerDrifted) {
                            lastRenderKey = renderKey
                            lastChronometerBaseMillis = expectedBase
                            val notification = buildPlaybackNotification(content, expectedBase)
                            if (!isInForeground) {
                                startForegroundCompat(notification)
                                isInForeground = true
                            } else {
                                notifySafely(notification)
                            }
                        }
                    }
                }
        }
    }

    private fun startForegroundCompat(notification: Notification) {
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                startForeground(
                    NOTIFICATION_ID,
                    notification,
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
                )
            } else {
                startForeground(NOTIFICATION_ID, notification)
            }
        } catch (_: SecurityException) {
            stopSelf()
        }
    }

    private fun notifySafely(notification: Notification) {
        try {
            notificationManager?.notify(NOTIFICATION_ID, notification)
        } catch (_: SecurityException) {
            // Permission revoked while running; keep timer state intact without crashing
        }
    }

    private fun stopAndDismiss() {
        observerJob?.cancel()
        observerJob = null
        lastRenderKey = null
        lastChronometerBaseMillis = Long.MIN_VALUE
        hasObservedActiveSession = false
        if (isInForeground) {
            stopForeground(STOP_FOREGROUND_REMOVE)
            isInForeground = false
        }
        notificationManager?.cancel(NOTIFICATION_ID)
        stopSelf()
    }

    private fun buildBootstrapNotification(): Notification =
        NotificationCompat.Builder(this, TempoNotificationChannels.PLAYBACK_CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_notification_tempo)
            .setContentTitle("tempo")
            .setContentText("Syncing active session…")
            .setColor(PlaybackNotificationFormatter.FOCUS_ACCENT_ARGB)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setSilent(true)
            .setShowWhen(false)
            .setSortKey(TOP_SORT_KEY)
            .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
            .setCategory(NotificationCompat.CATEGORY_PROGRESS)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setContentIntent(openPlayerPendingIntent())
            .build()

    private fun buildPlaybackNotification(
        content: PlaybackNotificationContent,
        chronometerBaseMillis: Long
    ): Notification {
        val collapsedViews = buildCollapsedRemoteViews(content, chronometerBaseMillis)
        val expandedViews = buildExpandedRemoteViews(content, chronometerBaseMillis)

        return NotificationCompat.Builder(this, TempoNotificationChannels.PLAYBACK_CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_notification_tempo)
            .setColor(content.vinylAccentColorArgb)
            .setStyle(NotificationCompat.DecoratedCustomViewStyle())
            .setCustomContentView(collapsedViews)
            .setCustomBigContentView(expandedViews)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setSilent(true)
            .setShowWhen(false)
            .setSortKey(TOP_SORT_KEY)
            .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
            .setCategory(NotificationCompat.CATEGORY_PROGRESS)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setContentIntent(openPlayerPendingIntent())
            .build()
    }

    private fun buildCollapsedRemoteViews(
        content: PlaybackNotificationContent,
        chronometerBaseMillis: Long
    ): RemoteViews {
        val views = RemoteViews(packageName, R.layout.notification_tempo_collapsed)
        bindCommonHeader(views, content, chronometerBaseMillis)
        bindActionButtons(views, content, includeTextLabels = false)
        return views
    }

    private fun buildExpandedRemoteViews(
        content: PlaybackNotificationContent,
        chronometerBaseMillis: Long
    ): RemoteViews {
        val views = RemoteViews(packageName, R.layout.notification_tempo_expanded)
        bindCommonHeader(views, content, chronometerBaseMillis)
        views.setTextViewText(R.id.tv_subtitle, content.subtitle)

        if (content.progressMax <= 0) {
            views.setViewVisibility(R.id.fl_progress_container, View.GONE)
        } else {
            views.setViewVisibility(R.id.fl_progress_container, View.VISIBLE)
            if (content.isLagging) {
                views.setViewVisibility(R.id.pb_progress_focus, View.GONE)
                views.setViewVisibility(R.id.pb_progress_lag, View.VISIBLE)
                views.setProgressBar(R.id.pb_progress_lag, content.progressMax, content.progressCurrent, false)
            } else {
                views.setViewVisibility(R.id.pb_progress_lag, View.GONE)
                views.setViewVisibility(R.id.pb_progress_focus, View.VISIBLE)
                views.setProgressBar(R.id.pb_progress_focus, content.progressMax, content.progressCurrent, false)
            }
        }

        bindActionButtons(views, content, includeTextLabels = true)
        return views
    }

    private fun bindActionButtons(
        views: RemoteViews,
        content: PlaybackNotificationContent,
        includeTextLabels: Boolean
    ) {
        val secondaryTextColor = ContextCompat.getColor(this, R.color.notification_button_text)
        val primaryFgColor = ContextCompat.getColor(this, R.color.notification_primary_fg)
        val primaryPillBg = primaryPillDrawable(content.phase)

        // 1. Done button
        views.setInt(R.id.iv_done_icon, "setColorFilter", secondaryTextColor)
        views.setOnClickPendingIntent(
            R.id.btn_done,
            serviceActionPendingIntent(ACTION_NEXT_TRACK, REQUEST_CODE_NEXT)
        )

        // 2. Primary Pause / Resume pill
        views.setInt(R.id.btn_primary, "setBackgroundResource", primaryPillBg)
        views.setImageViewResource(
            R.id.iv_primary_icon,
            if (content.isPaused) R.drawable.ic_notification_play else R.drawable.ic_notification_pause
        )
        views.setInt(R.id.iv_primary_icon, "setColorFilter", primaryFgColor)
        if (includeTextLabels) {
            views.setTextViewText(R.id.tv_primary_label, if (content.isPaused) "Resume" else "Pause")
        }
        views.setOnClickPendingIntent(
            R.id.btn_primary,
            if (content.isPaused) {
                serviceActionPendingIntent(ACTION_RESUME, REQUEST_CODE_RESUME)
            } else {
                serviceActionPendingIntent(ACTION_PAUSE, REQUEST_CODE_PAUSE)
            }
        )

        // 3. Tertiary Skip (in Focus/Lag) or Stop (in Idle)
        when {
            content.showStopAction -> {
                views.setViewVisibility(R.id.btn_tertiary, View.VISIBLE)
                views.setImageViewResource(R.id.iv_tertiary_icon, R.drawable.ic_notification_stop)
                views.setInt(R.id.iv_tertiary_icon, "setColorFilter", secondaryTextColor)
                if (includeTextLabels) {
                    views.setTextViewText(R.id.tv_tertiary_label, "Stop")
                }
                views.setOnClickPendingIntent(
                    R.id.btn_tertiary,
                    serviceActionPendingIntent(ACTION_STOP_SESSION, REQUEST_CODE_STOP_SESSION)
                )
            }

            content.canSkipTrack -> {
                views.setViewVisibility(R.id.btn_tertiary, View.VISIBLE)
                views.setImageViewResource(R.id.iv_tertiary_icon, R.drawable.ic_notification_next)
                views.setInt(R.id.iv_tertiary_icon, "setColorFilter", secondaryTextColor)
                if (includeTextLabels) {
                    views.setTextViewText(R.id.tv_tertiary_label, "Skip")
                }
                views.setOnClickPendingIntent(
                    R.id.btn_tertiary,
                    serviceActionPendingIntent(ACTION_SKIP_TRACK, REQUEST_CODE_SKIP)
                )
            }

            else -> {
                views.setViewVisibility(R.id.btn_tertiary, View.GONE)
            }
        }
    }

    private fun bindCommonHeader(
        views: RemoteViews,
        content: PlaybackNotificationContent,
        chronometerBaseMillis: Long
    ) {
        views.setTextViewText(R.id.tv_title, content.title)

        val (badgeBgRes, badgeTextColorRes) = when (content.phase) {
            PlaybackPhase.FOCUSING, PlaybackPhase.STOPPED ->
                R.drawable.bg_notification_badge_focus to R.color.notification_focus_accent
            PlaybackPhase.LAGGING ->
                R.drawable.bg_notification_badge_lag to R.color.notification_lag_accent
            PlaybackPhase.IDLE ->
                R.drawable.bg_notification_badge_idle to R.color.notification_idle_accent
        }
        views.setTextViewText(R.id.tv_phase_badge, content.phaseBadgeLabel)
        views.setInt(R.id.tv_phase_badge, "setBackgroundResource", badgeBgRes)
        views.setTextColor(R.id.tv_phase_badge, ContextCompat.getColor(this, badgeTextColorRes))

        val timerColorRes = when (content.phase) {
            PlaybackPhase.FOCUSING, PlaybackPhase.STOPPED -> R.color.notification_title_text
            PlaybackPhase.LAGGING -> R.color.notification_lag_accent
            PlaybackPhase.IDLE -> R.color.notification_idle_accent
        }
        views.setTextColor(R.id.chronometer_timer, ContextCompat.getColor(this, timerColorRes))
        views.setChronometerCountDown(R.id.chronometer_timer, content.chronometerIsCountDown)
        views.setChronometer(
            R.id.chronometer_timer,
            chronometerBaseMillis,
            content.chronometerFormat,
            true
        )
    }

    private fun primaryPillDrawable(phase: PlaybackPhase): Int = when (phase) {
        PlaybackPhase.FOCUSING, PlaybackPhase.STOPPED -> R.drawable.bg_notification_pill_focus
        PlaybackPhase.LAGGING -> R.drawable.bg_notification_pill_lag
        PlaybackPhase.IDLE -> R.drawable.bg_notification_pill_idle
    }

    private fun computeChronometerBase(content: PlaybackNotificationContent): Long {
        val nowElapsed = SystemClock.elapsedRealtime()
        return if (content.chronometerIsCountDown) {
            nowElapsed + content.chronometerOffsetMillis
        } else {
            nowElapsed - content.chronometerOffsetMillis
        }
    }

    private fun PlaybackNotificationContent.toRenderKey(): NotificationRenderKey =
        NotificationRenderKey(
            phase = phase,
            title = title,
            subtitle = subtitle,
            phaseBadgeLabel = phaseBadgeLabel,
            vinylAccentColorArgb = vinylAccentColorArgb,
            isPaused = isPaused,
            isLagging = isLagging,
            canSkipTrack = canSkipTrack,
            showStopAction = showStopAction,
            progressBucket = progressBucket
        )

    private fun openPlayerPendingIntent(): PendingIntent {
        val intent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(MainActivity.EXTRA_OPEN_PLAYER, true)
        }
        return PendingIntent.getActivity(
            this,
            REQUEST_CODE_OPEN_PLAYER,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    private fun serviceActionPendingIntent(action: String, requestCode: Int): PendingIntent {
        val intent = Intent(this, TempoPlaybackService::class.java).apply {
            this.action = action
        }
        return PendingIntent.getService(
            this,
            requestCode,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    companion object {
        const val NOTIFICATION_ID = 1001

        const val ACTION_START = "com.raisen.tempo.action.PLAYBACK_START"
        const val ACTION_STOP = "com.raisen.tempo.action.PLAYBACK_STOP"
        const val ACTION_PAUSE = "com.raisen.tempo.action.PLAYBACK_PAUSE"
        const val ACTION_RESUME = "com.raisen.tempo.action.PLAYBACK_RESUME"
        const val ACTION_NEXT_TRACK = "com.raisen.tempo.action.PLAYBACK_NEXT_TRACK"
        const val ACTION_SKIP_TRACK = "com.raisen.tempo.action.PLAYBACK_SKIP_TRACK"
        const val ACTION_STOP_SESSION = "com.raisen.tempo.action.PLAYBACK_STOP_SESSION"

        private const val TICK_INTERVAL_MILLIS = 1_000L
        private const val STARTUP_STOP_GRACE_MILLIS = 1_500L
        private const val CHRONOMETER_DRIFT_TOLERANCE_MILLIS = 2_000L
        private const val TOP_SORT_KEY = "0000_tempo"

        private const val REQUEST_CODE_OPEN_PLAYER = 2000
        private const val REQUEST_CODE_PAUSE = 2001
        private const val REQUEST_CODE_RESUME = 2002
        private const val REQUEST_CODE_NEXT = 2003
        private const val REQUEST_CODE_SKIP = 2004
        private const val REQUEST_CODE_STOP_SESSION = 2005

        fun startIntent(context: Context): Intent =
            Intent(context, TempoPlaybackService::class.java).apply {
                action = ACTION_START
            }

        fun stopIntent(context: Context): Intent =
            Intent(context, TempoPlaybackService::class.java).apply {
                action = ACTION_STOP
            }
    }
}
