package com.raisen.tempo.notification

import android.content.Context
import androidx.core.content.ContextCompat

class AndroidPlaybackServiceController(
    context: Context
) : PlaybackServiceController {

    private val appContext = context.applicationContext

    override fun ensureRunning() {
        TempoNotificationChannels.ensureCreated(appContext)
        try {
            ContextCompat.startForegroundService(
                appContext,
                TempoPlaybackService.startIntent(appContext)
            )
        } catch (_: IllegalStateException) {
            // Android 12+ ForegroundServiceStartNotAllowedException if app is not in foreground
        } catch (_: SecurityException) {
            // Guard against restricted service start environments
        }
    }

    override fun stopIfRunning() {
        try {
            appContext.stopService(TempoPlaybackService.stopIntent(appContext))
        } catch (_: IllegalStateException) {
            // Ignore if service is not running or cannot be stopped
        }
    }
}
