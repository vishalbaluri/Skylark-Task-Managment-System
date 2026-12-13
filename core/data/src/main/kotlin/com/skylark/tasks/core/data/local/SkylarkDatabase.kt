package com.skylark.tasks.core.data.local

import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.RoomDatabase
import com.skylark.tasks.core.model.RecurrenceType
import com.skylark.tasks.core.model.SyncState
import com.skylark.tasks.core.model.Task
import com.skylark.tasks.core.model.TaskPriority
import com.skylark.tasks.core.model.TaskStatus
import com.skylark.tasks.core.model.UserRole
import kotlinx.coroutines.flow.Flow

@Entity(tableName = "tasks")
data class TaskEntity(
    @PrimaryKey val id: String,
    val title: String,
    val description: String,
    val status: String,
    val priority: String,
    val assigneeId: String,
    val assigneeName: String,
    val assigneeAvatarColor: String,
    val createdById: String,
    val createdByRole: String,
    val categoryId: String?,
    val categoryName: String?,
    val categoryColorHex: String?,
    val dateKey: String,
    val dueAtIso: String?,
    val completedAtIso: String?,
    val recurrenceType: String,
    val recurrenceEndDate: String?,
    val isArchived: Boolean,
    val updatedAtIso: String?,
    val syncState: String,
) {
    fun toDomain(): Task = Task(
        id = id,
        title = title,
        description = description,
        status = runCatching { TaskStatus.valueOf(status) }.getOrDefault(TaskStatus.TODO),
        priority = runCatching { TaskPriority.valueOf(priority) }.getOrDefault(TaskPriority.MEDIUM),
        assigneeId = assigneeId,
        assigneeName = assigneeName,
        assigneeAvatarColor = assigneeAvatarColor,
        createdById = createdById,
        createdByRole = UserRole.fromDb(createdByRole),
        categoryId = categoryId,
        categoryName = categoryName,
        categoryColorHex = categoryColorHex,
        dateKey = dateKey,
        dueAtIso = dueAtIso,
        completedAtIso = completedAtIso,
        recurrenceType = runCatching { RecurrenceType.valueOf(recurrenceType) }.getOrDefault(RecurrenceType.NONE),
        recurrenceEndDate = recurrenceEndDate,
        isArchived = isArchived,
        updatedAtIso = updatedAtIso,
        syncState = runCatching { SyncState.valueOf(syncState) }.getOrDefault(SyncState.SYNCED),
    )

    companion object {
        fun fromDomain(task: Task): TaskEntity = TaskEntity(
            id = task.id,
            title = task.title,
            description = task.description,
            status = task.status.name,
            priority = task.priority.name,
            assigneeId = task.assigneeId,
            assigneeName = task.assigneeName,
            assigneeAvatarColor = task.assigneeAvatarColor,
            createdById = task.createdById,
            createdByRole = task.createdByRole.toDb(),
            categoryId = task.categoryId,
            categoryName = task.categoryName,
            categoryColorHex = task.categoryColorHex,
            dateKey = task.dateKey,
            dueAtIso = task.dueAtIso,
            completedAtIso = task.completedAtIso,
            recurrenceType = task.recurrenceType.name,
            recurrenceEndDate = task.recurrenceEndDate,
            isArchived = task.isArchived,
            updatedAtIso = task.updatedAtIso,
            syncState = task.syncState.name,
        )
    }
}

@Entity(tableName = "pending_mutations")
data class PendingMutationEntity(
    @PrimaryKey(autoGenerate = true) val seq: Long = 0,
    val taskId: String,
    val operation: String, // "UPSERT" | "DELETE"
    val payloadJson: String,
    val createdAtEpochMs: Long = System.currentTimeMillis(),
)

@Dao
interface TaskDao {
    @Query("SELECT * FROM tasks WHERE isArchived = 0 AND dateKey = :dateKey ORDER BY updatedAtIso DESC")
    fun observeTasksForDate(dateKey: String): Flow<List<TaskEntity>>

    @Query("SELECT * FROM tasks WHERE isArchived = 0 AND assigneeId = :assigneeId AND dateKey = :dateKey ORDER BY updatedAtIso DESC")
    fun observeTasksForUserDate(assigneeId: String, dateKey: String): Flow<List<TaskEntity>>

    @Query("SELECT * FROM tasks WHERE isArchived = 0 ORDER BY dateKey DESC, updatedAtIso DESC")
    fun observeAllActiveTasks(): Flow<List<TaskEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(tasks: List<TaskEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(task: TaskEntity)

    @Query("DELETE FROM tasks WHERE id = :taskId")
    suspend fun deleteById(taskId: String)

    @Query("UPDATE tasks SET syncState = :syncState WHERE id = :taskId")
    suspend fun updateSyncState(taskId: String, syncState: String)

    @Query("DELETE FROM tasks")
    suspend fun clearAll()
}

@Dao
interface PendingMutationDao {
    @Query("SELECT COUNT(*) FROM pending_mutations")
    fun observeCount(): Flow<Int>

    @Query("SELECT * FROM pending_mutations ORDER BY seq ASC")
    suspend fun getAllOrdered(): List<PendingMutationEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun enqueue(mutation: PendingMutationEntity)

    @Query("DELETE FROM pending_mutations WHERE seq = :seq")
    suspend fun deleteBySeq(seq: Long)
}

@Database(
    entities = [TaskEntity::class, PendingMutationEntity::class],
    version = 1,
    exportSchema = false,
)
abstract class SkylarkDatabase : RoomDatabase() {
    abstract fun taskDao(): TaskDao
    abstract fun pendingMutationDao(): PendingMutationDao
}
