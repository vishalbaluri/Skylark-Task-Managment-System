package com.skylark.tasks.core.data.remote.dto

import com.skylark.tasks.core.model.AppConfig
import com.skylark.tasks.core.model.Category
import com.skylark.tasks.core.model.RecurrenceType
import com.skylark.tasks.core.model.SyncState
import com.skylark.tasks.core.model.Task
import com.skylark.tasks.core.model.TaskPriority
import com.skylark.tasks.core.model.TaskStatus
import com.skylark.tasks.core.model.TvDevice
import com.skylark.tasks.core.model.TvLayoutMode
import com.skylark.tasks.core.model.UserProfile
import com.skylark.tasks.core.model.UserRole
import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonNames

@Serializable
data class ProfileDto(
    val id: String,
    val email: String,
    @SerialName("display_name") val displayName: String,
    val role: String,
    val department: String? = null,
    val designation: String? = null,
    @SerialName("avatar_color_hex") val avatarColorHex: String = "#0E7490",
    @SerialName("avatar_url") val avatarUrl: String? = null,
    @SerialName("is_active") val isActive: Boolean = true,
) {
    fun toDomain(): UserProfile = UserProfile(
        id = id,
        email = email,
        displayName = displayName,
        role = UserRole.fromDb(role),
        department = department,
        designation = designation,
        avatarColorHex = avatarColorHex,
        avatarUrl = avatarUrl,
        isActive = isActive,
    )
}

@Serializable
data class CategoryDto(
    val id: String,
    val name: String,
    @SerialName("color_hex") val colorHex: String = "#2563EB",
    @SerialName("is_active") val isActive: Boolean = true,
    @SerialName("sort_order") val sortOrder: Int = 0,
) {
    fun toDomain(): Category = Category(id, name, colorHex, isActive, sortOrder)
}

@Serializable
data class AppConfigDto(
    @SerialName("org_timezone") val orgTimezone: String = "Asia/Kolkata",
    @SerialName("status_labels") val statusLabels: Map<String, String> = emptyMap(),
    @SerialName("priority_labels") val priorityLabels: Map<String, String> = emptyMap(),
    @SerialName("tv_rotation_interval_sec") val tvRotationIntervalSec: Int = 15,
    @SerialName("tv_default_layout") val tvDefaultLayout: String = "BY_STATUS",
) {
    fun toDomain(): AppConfig = AppConfig(
        orgTimezone = orgTimezone,
        statusLabels = statusLabels.ifEmpty { TaskStatus.entries.associate { it.name to it.defaultLabel } },
        priorityLabels = priorityLabels.ifEmpty { TaskPriority.entries.associate { it.name to it.defaultLabel } },
        tvRotationIntervalSec = tvRotationIntervalSec,
        tvDefaultLayout = runCatching { TvLayoutMode.valueOf(tvDefaultLayout) }.getOrDefault(TvLayoutMode.BY_STATUS),
    )
}

@Serializable
data class TvDeviceDto(
    val id: String,
    @SerialName("profile_id") val profileId: String,
    val name: String,
    val location: String = "",
    @SerialName("layout_mode") val layoutMode: String = "BY_STATUS",
    @SerialName("is_active") val isActive: Boolean = true,
    @SerialName("last_seen_at") val lastSeenAt: String? = null,
    @SerialName("app_version") val appVersion: String = "1.0.0",
) {
    fun toDomain(): TvDevice = TvDevice(
        id = id,
        profileId = profileId,
        name = name,
        location = location,
        layoutMode = runCatching { TvLayoutMode.valueOf(layoutMode) }.getOrDefault(TvLayoutMode.BY_STATUS),
        isActive = isActive,
        lastSeenAtIso = lastSeenAt,
        appVersion = appVersion,
    )
}

@Serializable
data class TaskViewDto(
    val id: String,
    val title: String,
    val description: String = "",
    val status: String = "TODO",
    val priority: String = "MEDIUM",
    @SerialName("assignee_id") val assigneeId: String,
    @SerialName("assignee_name") val assigneeName: String = "",
    @SerialName("assignee_designation") val assigneeDesignation: String? = null,
    @SerialName("assignee_avatar_color") val assigneeAvatarColor: String = "#0E7490",
    @SerialName("assignee_avatar_url") val assigneeAvatarUrl: String? = null,
    @SerialName("created_by_id") val createdById: String,
    @SerialName("created_by_role") val createdByRole: String = "user",
    @SerialName("category_id") val categoryId: String? = null,
    @SerialName("category_name") val categoryName: String? = null,
    @SerialName("category_color_hex") val categoryColorHex: String? = null,
    @SerialName("date_key") val dateKey: String,
    @SerialName("due_at") val dueAt: String? = null,
    @SerialName("completed_at") val completedAt: String? = null,
    @SerialName("recurrence_type") val recurrenceType: String = "NONE",
    @SerialName("recurrence_end_date") val recurrenceEndDate: String? = null,
    @SerialName("is_archived") val isArchived: Boolean = false,
    @SerialName("updated_at") val updatedAt: String? = null,
) {
    fun toDomain(syncState: SyncState = SyncState.SYNCED): Task = Task(
        id = id,
        title = title,
        description = description,
        status = TaskStatus.fromDb(status),
        priority = runCatching { TaskPriority.valueOf(priority) }.getOrDefault(TaskPriority.MEDIUM),
        assigneeId = assigneeId,
        assigneeName = assigneeName,
        assigneeDesignation = assigneeDesignation,
        assigneeAvatarColor = assigneeAvatarColor,
        assigneeAvatarUrl = assigneeAvatarUrl,
        createdById = createdById,
        createdByRole = UserRole.fromDb(createdByRole),
        categoryId = categoryId,
        categoryName = categoryName,
        categoryColorHex = categoryColorHex,
        dateKey = dateKey,
        dueAtIso = dueAt,
        completedAtIso = completedAt,
        recurrenceType = runCatching { RecurrenceType.valueOf(recurrenceType) }.getOrDefault(RecurrenceType.NONE),
        recurrenceEndDate = recurrenceEndDate,
        isArchived = isArchived,
        updatedAtIso = updatedAt,
        syncState = syncState,
    )
}

@Serializable
data class TaskWriteDto(
    val id: String,
    val title: String,
    val description: String,
    val status: String,
    val priority: String,
    @SerialName("assignee_id") val assigneeId: String,
    @SerialName("created_by_id") val createdById: String,
    @SerialName("created_by_role") val createdByRole: String,
    @SerialName("category_id") val categoryId: String? = null,
    @SerialName("date_key") val dateKey: String,
    @SerialName("due_at") val dueAt: String? = null,
    @SerialName("completed_at") val completedAt: String? = null,
    @SerialName("recurrence_type") val recurrenceType: String = "NONE",
    @SerialName("recurrence_end_date") val recurrenceEndDate: String? = null,
    @SerialName("is_archived") val isArchived: Boolean = false,
) {
    companion object {
        fun fromDomain(task: Task): TaskWriteDto = TaskWriteDto(
            id = task.id,
            title = task.title,
            description = task.description,
            status = task.status.toDb(),
            priority = task.priority.name,
            assigneeId = task.assigneeId,
            createdById = task.createdById,
            createdByRole = task.createdByRole.toDb(),
            categoryId = task.categoryId,
            dateKey = task.dateKey,
            dueAt = task.dueAtIso,
            completedAt = task.completedAtIso,
            recurrenceType = task.recurrenceType.name,
            recurrenceEndDate = task.recurrenceEndDate,
            isArchived = task.isArchived,
        )
    }
}

@OptIn(ExperimentalSerializationApi::class)
@Serializable
data class TvPairingRequestResponse(
    val code: String,
    @JsonNames("expires_at") val expiresAt: String,
)

@Serializable
data class TvPairingCheckResponse(
    val status: String,
    val email: String? = null,
    val password: String? = null,
)

@Serializable
data class EdgeErrorResponse(
    val error: String? = null,
)
