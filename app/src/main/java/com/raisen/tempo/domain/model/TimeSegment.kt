package com.raisen.tempo.domain.model

enum class SegmentType {
    FOCUS,
    IDLE
}

data class TimeSegment(
    val id: String,
    val type: SegmentType,
    val taskId: String?,
    val startedAtMillis: Long,
    val endedAtMillis: Long? = null
) {
    init {
        require(id.isNotBlank()) { "Segment id must not be blank" }
        when (type) {
            SegmentType.FOCUS -> require(!taskId.isNullOrBlank()) {
                "FOCUS segment must reference a taskId"
            }

            SegmentType.IDLE -> require(taskId == null) {
                "IDLE segment must not reference a taskId"
            }
        }
        if (endedAtMillis != null) {
            require(endedAtMillis >= startedAtMillis) {
                "endedAtMillis ($endedAtMillis) cannot be earlier than startedAtMillis ($startedAtMillis)"
            }
        }
    }

    val isOpen: Boolean
        get() = endedAtMillis == null

    fun durationAt(nowMillis: Long): Long {
        val end = endedAtMillis ?: nowMillis
        return (end - startedAtMillis).coerceAtLeast(0L)
    }
}
