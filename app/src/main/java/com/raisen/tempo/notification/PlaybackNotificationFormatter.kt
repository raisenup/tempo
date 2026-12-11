package com.raisen.tempo.notification

import com.raisen.tempo.domain.model.ActiveTrackSnapshot
import com.raisen.tempo.domain.model.PlaybackPhase
import com.raisen.tempo.feature.tempo.DurationFormatter

data class PlaybackNotificationContent(
    val phase: PlaybackPhase,
    val title: String,
    val subtitle: String,
    val phaseBadgeLabel: String,
    val chronometerIsCountDown: Boolean,
    val chronometerFormat: String,
    val chronometerOffsetMillis: Long,
    val vinylAccentColorArgb: Int,
    val isPaused: Boolean,
    val isLagging: Boolean,
    val canSkipTrack: Boolean,
    val showStopAction: Boolean,
    val progressMax: Int,
    val progressCurrent: Int
) {
    val progressBucket: Int
        get() = progressCurrent / 20
}

object PlaybackNotificationFormatter {

    const val FOCUS_ACCENT_ARGB: Int = 0xFF5EEAD4.toInt()
    const val LAG_ACCENT_ARGB: Int = 0xFFFB7185.toInt()
    const val IDLE_ACCENT_ARGB: Int = 0xFFFBBF24.toInt()
    const val PROGRESS_MAX: Int = 1_000

    fun format(
        snapshot: ActiveTrackSnapshot,
        resolvedVinylColorArgb: Long? = null,
        canSkipTrack: Boolean = false
    ): PlaybackNotificationContent? {
        val activeTask = snapshot.activeTask ?: return null
        val progress = snapshot.taskProgress ?: return null
        if (snapshot.phase == PlaybackPhase.STOPPED) return null

        val customCategory = activeTask.category
            .takeIf { it.isNotBlank() && activeTask.title.isNotBlank() }
        val focusAccent = resolvedVinylColorArgb?.toInt() ?: FOCUS_ACCENT_ARGB
        val plannedLabel = "Plan ${DurationFormatter.formatCompactMinutes(progress.expectedDurationMillis)}"
        val standardSubtitle = if (customCategory != null) {
            "$customCategory · $plannedLabel"
        } else {
            plannedLabel
        }

        return when (snapshot.phase) {
            PlaybackPhase.STOPPED -> null

            PlaybackPhase.FOCUSING -> {
                val progressCurrent = if (progress.expectedDurationMillis > 0L) {
                    ((progress.actualFocusMillis * PROGRESS_MAX) / progress.expectedDurationMillis)
                        .toInt()
                        .coerceIn(0, PROGRESS_MAX)
                } else {
                    0
                }
                PlaybackNotificationContent(
                    phase = PlaybackPhase.FOCUSING,
                    title = activeTask.displayTitle,
                    subtitle = standardSubtitle,
                    phaseBadgeLabel = "FOCUS",
                    chronometerIsCountDown = true,
                    chronometerFormat = "%s",
                    chronometerOffsetMillis = progress.remainingMillis.coerceAtLeast(0L),
                    vinylAccentColorArgb = focusAccent,
                    isPaused = false,
                    isLagging = false,
                    canSkipTrack = canSkipTrack,
                    showStopAction = false,
                    progressMax = PROGRESS_MAX,
                    progressCurrent = progressCurrent
                )
            }

            PlaybackPhase.LAGGING -> {
                PlaybackNotificationContent(
                    phase = PlaybackPhase.LAGGING,
                    title = activeTask.displayTitle,
                    subtitle = standardSubtitle,
                    phaseBadgeLabel = "LAG",
                    chronometerIsCountDown = false,
                    chronometerFormat = "+%s",
                    chronometerOffsetMillis = progress.lagMillis.coerceAtLeast(0L),
                    vinylAccentColorArgb = LAG_ACCENT_ARGB,
                    isPaused = false,
                    isLagging = true,
                    canSkipTrack = canSkipTrack,
                    showStopAction = false,
                    progressMax = PROGRESS_MAX,
                    progressCurrent = PROGRESS_MAX
                )
            }

            PlaybackPhase.IDLE -> {
                val idleSubtitle = if (progress.isLagging) {
                    val lagPrefix = "In Lag (${DurationFormatter.formatLag(progress.lagMillis)})"
                    if (customCategory != null) "$lagPrefix · $customCategory" else lagPrefix
                } else {
                    standardSubtitle
                }
                val badgeLabel = if (progress.isLagging) "PAUSED · LAG" else "PAUSED"
                PlaybackNotificationContent(
                    phase = PlaybackPhase.IDLE,
                    title = activeTask.displayTitle,
                    subtitle = idleSubtitle,
                    phaseBadgeLabel = badgeLabel,
                    chronometerIsCountDown = false,
                    chronometerFormat = "Idle %s",
                    chronometerOffsetMillis = snapshot.currentIdleMillis.coerceAtLeast(0L),
                    vinylAccentColorArgb = IDLE_ACCENT_ARGB,
                    isPaused = true,
                    isLagging = progress.isLagging,
                    canSkipTrack = false,
                    showStopAction = true,
                    progressMax = 0,
                    progressCurrent = 0
                )
            }
        }
    }
}
