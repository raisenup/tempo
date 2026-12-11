package com.raisen.tempo.domain.model

enum class TaskStatus {
    PENDING,
    ACTIVE,
    COMPLETED
}

data class TaskItem(
    val id: String,
    val title: String = "",
    val category: String = "",
    val expectedDurationMillis: Long,
    val position: Int,
    val status: TaskStatus = TaskStatus.PENDING,
    val scheduledStartMillis: Long? = null
) {
    init {
        require(id.isNotBlank()) { "Task id must not be blank" }
        require(title.isNotBlank() || category.isNotBlank()) {
            "Task must have either a title or a category"
        }
        require(expectedDurationMillis > 0L) { "Expected duration must be positive" }
        require(position >= 0) { "Task position must be non-negative" }
    }

    val displayTitle: String
        get() = title.ifBlank { category }
}
