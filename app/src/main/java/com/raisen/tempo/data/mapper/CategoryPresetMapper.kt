package com.raisen.tempo.data.mapper

import com.raisen.tempo.data.local.entity.CategoryPresetEntity
import com.raisen.tempo.domain.model.CategoryPreset

object CategoryPresetMapper {

    fun CategoryPresetEntity.toDomain(): CategoryPreset = CategoryPreset(
        id = id,
        name = name,
        colorArgb = colorArgb,
        position = position
    )

    fun CategoryPreset.toEntity(): CategoryPresetEntity = CategoryPresetEntity(
        id = id,
        name = name,
        colorArgb = colorArgb,
        position = position
    )
}
