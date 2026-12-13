package com.skylark.tasks.core.data.repository

import android.content.Context
import com.skylark.tasks.core.data.local.PendingMutationDao
import com.skylark.tasks.core.data.local.PendingMutationEntity
import com.skylark.tasks.core.data.local.TaskDao
import com.skylark.tasks.core.data.local.TaskEntity
import com.skylark.tasks.core.data.remote.dto.AppConfigDto
import com.skylark.tasks.core.data.remote.dto.CategoryDto
import com.skylark.tasks.core.data.remote.dto.ProfileDto
import com.skylark.tasks.core.data.remote.dto.TaskViewDto
import com.skylark.tasks.core.data.remote.dto.TaskWriteDto
import com.skylark.tasks.core.data.remote.dto.TvDeviceDto
import com.skylark.tasks.core.data.remote.dto.TvPairingCheckResponse
import com.skylark.tasks.core.data.remote.dto.TvPairingRequestResponse
import com.skylark.tasks.core.data.sync.SyncPendingMutationsWorker
import com.skylark.tasks.core.model.AppConfig
import com.skylark.tasks.core.model.Category
import com.skylark.tasks.core.model.SyncState
import com.skylark.tasks.core.model.Task
import com.skylark.tasks.core.model.TvDevice
import com.skylark.tasks.core.model.TvLayoutMode
import com.skylark.tasks.core.model.UserProfile
import com.skylark.tasks.core.model.UserRole
import dagger.hilt.android.qualifiers.ApplicationContext
import io.github.jan.supabase.SupabaseClient
import io.github.jan.supabase.auth.auth
import io.github.jan.supabase.auth.providers.builtin.Email
import io.github.jan.supabase.functions.functions
import io.github.jan.supabase.postgrest.from
import io.github.jan.supabase.realtime.PostgresAction
import io.github.jan.supabase.realtime.channel
import io.github.jan.supabase.realtime.postgresChangeFlow
import io.ktor.client.call.body
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.channelFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class AuthRepository @Inject constructor(
    private val supabase: SupabaseClient,
    private val taskDao: TaskDao,
) {
    suspend fun signIn(email: String, password: String): Result<UserProfile> = runCatching {
        supabase.auth.signInWith(Email) {
            this.email = email.trim().lowercase()
            this.password = password
        }
        val uid = supabase.auth.currentUserOrNull()?.id
            ?: error("Signed in, but no user ID returned")
        val profile = supabase.from("profiles")
            .select { filter { eq("id", uid) } }
            .decodeSingle<ProfileDto>()
            .toDomain()
        if (!profile.isActive) {
            supabase.auth.signOut()
            error("Your account has been deactivated. Contact an administrator.")
        }
        profile
    }

    suspend fun currentProfileOrNull(): UserProfile? = runCatching {
        val uid = supabase.auth.currentUserOrNull()?.id ?: return null
        val profile = supabase.from("profiles")
            .select { filter { eq("id", uid) } }
            .decodeSingle<ProfileDto>()
            .toDomain()
        if (!profile.isActive) {
            supabase.auth.signOut()
            return null
        }
        profile
    }.getOrNull()

    suspend fun sendPasswordReset(email: String): Result<Unit> = runCatching {
        supabase.auth.resetPasswordForEmail(email.trim().lowercase())
    }

    suspend fun signOut() {
        runCatching { supabase.auth.signOut() }
        taskDao.clearAll()
    }
}

@Singleton
class TaskRepository @Inject constructor(
    @ApplicationContext private val context: Context,
    private val supabase: SupabaseClient,
    private val taskDao: TaskDao,
    private val pendingMutationDao: PendingMutationDao,
    private val json: Json,
) {
    val pendingSyncCount: Flow<Int> = pendingMutationDao.observeCount()

    fun observeAllActiveTasks(): Flow<List<Task>> =
        taskDao.observeAllActiveTasks().map { list -> list.map { it.toDomain() } }

    fun observeUserTasksForDate(userId: String, dateKey: String): Flow<List<Task>> =
        taskDao.observeTasksForUserDate(userId, dateKey).map { list -> list.map { it.toDomain() } }

    fun observeTasksForDate(dateKey: String): Flow<List<Task>> =
        taskDao.observeTasksForDate(dateKey).map { list -> list.map { it.toDomain() } }

    suspend fun refreshActiveTasks(): Result<Unit> = runCatching {
        val remote = supabase.from("tv_display_tasks")
            .select { filter { eq("is_archived", false) } }
            .decodeList<TaskViewDto>()
            .map { TaskEntity.fromDomain(it.toDomain(SyncState.SYNCED)) }
        taskDao.upsertAll(remote)
    }

    suspend fun upsertTaskOfflineFirst(task: Task): Result<Unit> = runCatching {
        val optimistic = task.copy(syncState = SyncState.PENDING)
        taskDao.upsert(TaskEntity.fromDomain(optimistic))
        val payload = json.encodeToString(TaskWriteDto.fromDomain(task))
        pendingMutationDao.enqueue(
            PendingMutationEntity(
                taskId = task.id,
                operation = "UPSERT",
                payloadJson = payload,
            ),
        )
        SyncPendingMutationsWorker.enqueue(context)
    }

    suspend fun deleteTaskOfflineFirst(taskId: String): Result<Unit> = runCatching {
        taskDao.deleteById(taskId)
        pendingMutationDao.enqueue(
            PendingMutationEntity(
                taskId = taskId,
                operation = "DELETE",
                payloadJson = "{}",
            ),
        )
        SyncPendingMutationsWorker.enqueue(context)
    }

    fun observeRealtimeTaskChanges(dateKey: String): Flow<List<Task>> = channelFlow {
        // Initial load from cache then remote
        val initial = runCatching {
            supabase.from("tv_display_tasks")
                .select {
                    filter {
                        eq("is_archived", false)
                        eq("date_key", dateKey)
                    }
                }
                .decodeList<TaskViewDto>()
                .map { it.toDomain() }
        }.getOrDefault(emptyList())
        if (initial.isNotEmpty()) {
            taskDao.upsertAll(initial.map { TaskEntity.fromDomain(it) })
            send(initial)
        }

        val channel = supabase.channel("tv-tasks-$dateKey")
        val changes = channel.postgresChangeFlow<PostgresAction>(schema = "public") {
            table = "tasks"
        }
        val collector = launch {
            changes.collect {
                val refreshed = runCatching {
                    supabase.from("tv_display_tasks")
                        .select {
                            filter {
                                eq("is_archived", false)
                                eq("date_key", dateKey)
                            }
                        }
                        .decodeList<TaskViewDto>()
                        .map { it.toDomain() }
                }.getOrNull()
                if (refreshed != null) {
                    taskDao.upsertAll(refreshed.map { TaskEntity.fromDomain(it) })
                    send(refreshed)
                }
            }
        }
        channel.subscribe()
        awaitClose {
            collector.cancel()
        }
    }
}

@Singleton
class UserRepository @Inject constructor(
    private val supabase: SupabaseClient,
) {
    suspend fun fetchAllProfiles(): Result<List<UserProfile>> = runCatching {
        supabase.from("profiles")
            .select()
            .decodeList<ProfileDto>()
            .map { it.toDomain() }
            .filter { it.role != UserRole.TV }
    }

    suspend fun createEmployee(
        email: String,
        password: String,
        displayName: String,
        role: UserRole,
        department: String?,
    ): Result<Unit> = runCatching {
        supabase.functions.invoke(
            function = "admin-create-employee",
            body = buildJsonObject {
                put("email", email.trim().lowercase())
                put("password", password)
                put("displayName", displayName.trim())
                put("role", role.toDb())
                if (!department.isNullOrBlank()) put("department", department.trim())
            },
        )
    }

    suspend fun setEmployeeActive(userId: String, isActive: Boolean): Result<Unit> = runCatching {
        supabase.functions.invoke(
            function = "admin-set-employee-active",
            body = buildJsonObject {
                put("userId", userId)
                put("isActive", isActive)
            },
        )
    }
}

@Singleton
class ConfigRepository @Inject constructor(
    private val supabase: SupabaseClient,
) {
    suspend fun fetchAppConfig(): Result<AppConfig> = runCatching {
        supabase.from("app_config")
            .select { filter { eq("id", 1) } }
            .decodeSingle<AppConfigDto>()
            .toDomain()
    }

    suspend fun fetchCategories(): Result<List<Category>> = runCatching {
        supabase.from("categories")
            .select()
            .decodeList<CategoryDto>()
            .map { it.toDomain() }
            .sortedBy { it.sortOrder }
    }

    suspend fun addCategory(name: String, colorHex: String): Result<Unit> = runCatching {
        supabase.from("categories").insert(
            buildJsonObject {
                put("name", name.trim())
                put("color_hex", colorHex)
                put("is_active", true)
            },
        )
    }
}

@Singleton
class TvRepository @Inject constructor(
    private val supabase: SupabaseClient,
) {
    suspend fun requestPairingCode(deviceName: String): Result<TvPairingRequestResponse> = runCatching {
        supabase.functions.invoke(
            function = "tv-request-pairing",
            body = buildJsonObject { put("deviceName", deviceName) },
        ).body()
    }

    suspend fun checkPairingStatus(code: String): Result<TvPairingCheckResponse> = runCatching {
        supabase.functions.invoke(
            function = "tv-check-pairing",
            body = buildJsonObject { put("code", code) },
        ).body()
    }

    suspend fun approvePairing(code: String, name: String, location: String): Result<Unit> = runCatching {
        supabase.functions.invoke(
            function = "tv-approve-pairing",
            body = buildJsonObject {
                put("code", code.trim())
                put("name", name.trim())
                put("location", location.trim())
            },
        )
    }

    suspend fun fetchTvDevices(): Result<List<TvDevice>> = runCatching {
        supabase.from("tv_devices")
            .select()
            .decodeList<TvDeviceDto>()
            .map { it.toDomain() }
    }

    suspend fun setTvDeviceActive(deviceId: String, isActive: Boolean): Result<Unit> = runCatching {
        supabase.from("tv_devices").update(
            buildJsonObject { put("is_active", isActive) },
        ) {
            filter { eq("id", deviceId) }
        }
    }

    suspend fun sendHeartbeat(appVersion: String) {
        runCatching {
            supabase.functions.invoke(
                function = "tv-heartbeat",
                body = buildJsonObject { put("appVersion", appVersion) },
            )
        }
    }

    suspend fun updateTvLayout(deviceId: String, layoutMode: TvLayoutMode): Result<Unit> = runCatching {
        supabase.from("tv_devices").update(
            buildJsonObject { put("layout_mode", layoutMode.name) },
        ) {
            filter { eq("id", deviceId) }
        }
    }
}
