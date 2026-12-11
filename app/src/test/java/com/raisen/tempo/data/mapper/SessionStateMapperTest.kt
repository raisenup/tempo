package com.raisen.tempo.data.mapper

import com.raisen.tempo.data.local.entity.SessionSettingsEntity
import com.raisen.tempo.data.local.entity.TaskEntity
import com.raisen.tempo.data.local.entity.TimeSegmentEntity
import com.raisen.tempo.domain.model.AppThemeMode
import com.raisen.tempo.domain.model.PlaybackStatus
import com.raisen.tempo.domain.model.SegmentType
import com.raisen.tempo.domain.model.TaskStatus
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Test

class SessionStateMapperTest {

    @Test
    fun toDomain_restoresPlayingStateFromOpenFocusSegment() {
        val scheduledAt = 1_700_000_000_000L
        val tasks = listOf(
            TaskEntity("t1", "Write DAO", "Work", 20 * 60_000L, 0, TaskStatus.ACTIVE.name, scheduledAt),
            TaskEntity("t2", "Build UI", "Work", 30 * 60_000L, 1, TaskStatus.PENDING.name, scheduledAt + 20 * 60_000L)
        )
        val segments = listOf(
            TimeSegmentEntity("s1", SegmentType.FOCUS.name, "t1", 10_000L, null)
        )
        val settings = SessionSettingsEntity(
            autoStartNextTrack = false,
            lastSelectedCategory = "Study",
            themeMode = AppThemeMode.MIDNIGHT.name,
            highContrast = true,
            vinylColorArgb = 0xFFFB7185L
        )

        val restored = SessionStateMapper.toDomain(tasks, segments, settings)

        assertEquals(PlaybackStatus.PLAYING, restored.sessionState.playbackStatus)
        assertEquals("t1", restored.sessionState.activeTaskId)
        assertEquals(scheduledAt, restored.sessionState.orderedTasks[0].scheduledStartMillis)
        assertEquals(scheduledAt + 20 * 60_000L, restored.sessionState.orderedTasks[1].scheduledStartMillis)
        assertFalse(restored.sessionState.settings.autoStartNextTrack)
        assertEquals(AppThemeMode.MIDNIGHT, restored.sessionState.settings.themeMode)
        assertEquals(true, restored.sessionState.settings.highContrast)
        assertEquals(0xFFFB7185L, restored.sessionState.settings.vinylColorArgb)
        assertEquals("Study", restored.lastSelectedCategory)
    }

    @Test
    fun toDomain_restoresIdleStateFromOpenIdleSegmentAndActiveTask() {
        val tasks = listOf(
            TaskEntity("t1", "Read docs", "Study", 15 * 60_000L, 0, TaskStatus.ACTIVE.name)
        )
        val segments = listOf(
            TimeSegmentEntity("s1", SegmentType.FOCUS.name, "t1", 10_000L, 20_000L),
            TimeSegmentEntity("s2", SegmentType.IDLE.name, null, 20_000L, null)
        )

        val restored = SessionStateMapper.toDomain(tasks, segments, null)

        assertEquals(PlaybackStatus.IDLE, restored.sessionState.playbackStatus)
        assertEquals("t1", restored.sessionState.activeTaskId)
        assertEquals(SessionSettingsEntity.DEFAULT_CATEGORY, restored.lastSelectedCategory)
    }

    @Test
    fun toDomain_restoresStoppedStateWhenAllSegmentsClosed() {
        val tasks = listOf(
            TaskEntity("t1", "Done task", "Work", 10 * 60_000L, 0, TaskStatus.COMPLETED.name),
            TaskEntity("t2", "Next task", "Personal", 15 * 60_000L, 1, TaskStatus.PENDING.name)
        )
        val segments = listOf(
            TimeSegmentEntity("s1", SegmentType.FOCUS.name, "t1", 10_000L, 50_000L)
        )

        val restored = SessionStateMapper.toDomain(tasks, segments, null)

        assertEquals(PlaybackStatus.STOPPED, restored.sessionState.playbackStatus)
        assertNull(restored.sessionState.activeTaskId)
    }

    @Test
    fun toDomain_fallsBackToDarkThemeWhenStoredThemeModeIsUnknown() {
        val settings = SessionSettingsEntity(
            themeMode = "LEGACY_UNKNOWN",
            highContrast = false,
            vinylColorArgb = null
        )

        val restored = SessionStateMapper.toDomain(emptyList(), emptyList(), settings)

        assertEquals(AppThemeMode.DARK, restored.sessionState.settings.themeMode)
        assertFalse(restored.sessionState.settings.highContrast)
        assertNull(restored.sessionState.settings.vinylColorArgb)
    }
}
