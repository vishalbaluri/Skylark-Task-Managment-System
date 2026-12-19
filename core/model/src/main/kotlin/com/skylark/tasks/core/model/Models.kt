package com.skylark.tasks.core.model

import kotlinx.serialization.Serializable

@Serializable
data class UserProfile(
    val id: String,
    val email: String,
    val displayName: String,
    val role: UserRole,
    val department: String? = null,
    val designation: String? = null,
    val avatarColorHex: String = "#0E7490",
    val avatarUrl: String? = null,
    val isActive: Boolean = true,
) {
    val initials: String
        get() = displayName
            .trim()
            .split(Regex("\\s+"))
            .filter { it.isNotEmpty() }
            .take(2)
            .joinToString("") { it.first().uppercaseChar().toString() }
            .ifEmpty { "SK" }
}

@Serializable
data class Category(
    val id: String,
    val name: String,
    val colorHex: String = "#2563EB",
    val isActive: Boolean = true,
    val sortOrder: Int = 0,
)

@Serializable
data class Task(
    val id: String,
    val title: String,
    val description: String = "",
    val status: TaskStatus = TaskStatus.TODO,
    val priority: TaskPriority = TaskPriority.MEDIUM,
    val assigneeId: String,
    val assigneeName: String = "",
    val assigneeDesignation: String? = null,
    val assigneeAvatarColor: String = "#0E7490",
    val assigneeAvatarUrl: String? = null,
    val createdById: String,
    val createdByRole: UserRole = UserRole.USER,
    val categoryId: String? = null,
    val categoryName: String? = null,
    val categoryColorHex: String? = null,
    val dateKey: String,
    val dueAtIso: String? = null,
    val completedAtIso: String? = null,
    val recurrenceType: RecurrenceType = RecurrenceType.NONE,
    val recurrenceEndDate: String? = null,
    val isArchived: Boolean = false,
    val updatedAtIso: String? = null,
    val syncState: SyncState = SyncState.SYNCED,
) {
    val isAssignedByAdmin: Boolean
        get() = createdByRole == UserRole.ADMIN
}

@Serializable
data class AppConfig(
    val orgTimezone: String = "Asia/Kolkata",
    val statusLabels: Map<String, String> = TaskStatus.entries.associate { it.name to it.defaultLabel },
    val priorityLabels: Map<String, String> = TaskPriority.entries.associate { it.name to it.defaultLabel },
    val tvRotationIntervalSec: Int = 15,
    val tvDefaultLayout: TvLayoutMode = TvLayoutMode.BY_STATUS,
) {
    fun labelFor(status: TaskStatus): String = statusLabels[status.name] ?: status.defaultLabel
    fun labelFor(priority: TaskPriority): String = priorityLabels[priority.name] ?: priority.defaultLabel
}

@Serializable
data class TvDevice(
    val id: String,
    val profileId: String,
    val name: String,
    val location: String = "",
    val layoutMode: TvLayoutMode = TvLayoutMode.BY_STATUS,
    val isActive: Boolean = true,
    val lastSeenAtIso: String? = null,
    val appVersion: String = "1.0.0",
)

@Serializable
data class DashboardSummary(
    val total: Int = 0,
    val completed: Int = 0,
    val pending: Int = 0,
    val overdue: Int = 0,
) {
    companion object {
        fun from(tasks: List<Task>, todayDateKey: String): DashboardSummary {
            val total = tasks.size
            val completed = tasks.count { it.status == TaskStatus.COMPLETED }
            val pending = tasks.count { it.status != TaskStatus.COMPLETED }
            val overdue = tasks.count {
                it.status != TaskStatus.COMPLETED && it.dateKey < todayDateKey
            }
            return DashboardSummary(total, completed, pending, overdue)
        }
    }
}

@Serializable
data class TaskFilters(
    val employeeId: String? = null,
    val dateKey: String? = null,
    val status: TaskStatus? = null,
    val priority: TaskPriority? = null,
    val categoryId: String? = null,
    val searchQuery: String = "",
)
