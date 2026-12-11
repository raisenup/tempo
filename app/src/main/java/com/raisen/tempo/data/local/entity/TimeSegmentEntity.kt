package com.raisen.tempo.data.local.entity

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "time_segments")
data class TimeSegmentEntity(
    @PrimaryKey val id: String,
    val type: String,
    val taskId: String?,
    val startedAtMillis: Long,
    val endedAtMillis: Long?
)
