package com.skylark.tasks.core.model

import kotlinx.serialization.Serializable

@Serializable
enum class UserRole {
    ADMIN,
    USER,
    TV,
    ;

    companion object {
        fun fromDb(value: String): UserRole = when (value.lowercase()) {
            "admin" -> ADMIN
            "tv" -> TV
            else -> USER
        }
    }

    fun toDb(): String = name.lowercase()
}

@Serializable
enum class TaskStatus(val defaultLabel: String) {
    TODO("To Do"),
    IN_PROGRESS("In Progress"),
    DONE("Done"),
    ;

    fun next(): TaskStatus = when (this) {
        TODO -> IN_PROGRESS
        IN_PROGRESS -> DONE
        DONE -> TODO
    }
}

@Serializable
enum class TaskPriority(val defaultLabel: String, val sortWeight: Int) {
    CRITICAL("Critical", 4),
    HIGH("High", 3),
    MEDIUM("Medium", 2),
    LOW("Low", 1),
}

@Serializable
enum class RecurrenceType(val displayLabel: String) {
    NONE("None"),
    DAILY("Daily"),
    WEEKDAYS("Weekdays"),
    WEEKLY("Weekly"),
}

@Serializable
enum class SyncState {
    SYNCED,
    PENDING,
    FAILED,
}

@Serializable
enum class TvLayoutMode {
    BY_STATUS,
    BY_EMPLOYEE,
}
