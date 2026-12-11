package com.raisen.tempo.notification

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context

object TempoNotificationChannels {
    const val PLAYBACK_CHANNEL_ID = "tempo_playback_ongoing"

    fun ensureCreated(context: Context) {
        val manager = context.getSystemService(NotificationManager::class.java) ?: return
        if (manager.getNotificationChannel(PLAYBACK_CHANNEL_ID) != null) return

        val channel = NotificationChannel(
            PLAYBACK_CHANNEL_ID,
            "Active Timer",
            NotificationManager.IMPORTANCE_LOW
        ).apply {
            description = "Ongoing timer progress, Lag status, and Pause / Next Track controls."
            setShowBadge(false)
            enableVibration(false)
            setSound(null, null)
            lockscreenVisibility = Notification.VISIBILITY_PUBLIC
        }
        manager.createNotificationChannel(channel)
    }
}
