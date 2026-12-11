package com.raisen.tempo.data.local.entity

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "category_presets")
data class CategoryPresetEntity(
    @PrimaryKey val id: String,
    val name: String,
    val colorArgb: Long,
    val position: Int
)
