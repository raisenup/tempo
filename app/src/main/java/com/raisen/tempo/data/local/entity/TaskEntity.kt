package com.raisen.tempo.data.local.entity

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "tasks")
data class TaskEntity(
    @PrimaryKey val id: String,
    val title: String,
    val category: String,
    val expectedDurationMillis: Long,
    val position: Int,
    val status: String,
    val scheduledStartMillis: Long? = null
)
