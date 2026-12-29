package com.skylark.tasks.core.data.repository

import android.content.Context
import com.skylark.tasks.core.data.di.SupabaseCredentials
import com.skylark.tasks.core.data.local.PendingMutationDao
import com.skylark.tasks.core.data.local.PendingMutationEntity
import com.skylark.tasks.core.data.local.TaskDao
import com.skylark.tasks.core.data.local.TaskEntity
import com.skylark.tasks.core.data.remote.dto.CategoryDto
import com.skylark.tasks.core.data.remote.dto.EdgeErrorResponse
import com.skylark.tasks.core.data.remote.dto.ProfileDto
import com.skylark.tasks.core.data.remote.dto.TaskViewDto
import com.skylark.tasks.core.data.remote.dto.TaskWriteDto
import com.skylark.tasks.core.data.remote.dto.TvDeviceDto
import com.skylark.tasks.core.data.remote.dto.TvPairingCheckResponse
import com.skylark.tasks.core.data.remote.dto.TvPairingRequestResponse
import com.skylark.tasks.core.data.sync.SyncPendingMutationsWorker
import com.skylark.tasks.core.model.Category
import com.skylark.tasks.core.model.SyncState
import com.skylark.tasks.core.model.Task
import com.skylark.tasks.core.model.TaskStatus
import com.skylark.tasks.core.model.TvDevice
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
import io.github.jan.supabase.realtime.realtime
import io.ktor.client.statement.bodyAsText
import io.ktor.http.Headers
import io.ktor.http.HttpHeaders
import io.ktor.http.isSuccess
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.channelFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.datetime.Clock
import java.net.HttpURLConnection
import java.net.URL
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import javax.inject.Inject
import javax.inject.Singleton

private suspend fun SupabaseClient.requireAccessToken(): String {
    auth.awaitInitialization()
    val current = auth.currentAccessTokenOrNull()
    if (!current.isNullOrBlank()) return current
    runCatching { auth.refreshCurrentSession() }
    return auth.currentAccessTokenOrNull()
        ?.takeIf { it.isNotBlank() }
        ?: error("Your session expired. Please log out and sign in again.")
}

@Singleton
class AuthRepository @Inject constructor(
    private val supabase: SupabaseClient,
    private val creds: SupabaseCredentials,
    private val taskDao: TaskDao,
    private val pendingMutationDao: PendingMutationDao,
    private val json: Json,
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

    suspend fun hasLocalSession(): Boolean = runCatching {
        supabase.auth.awaitInitialization()
        supabase.auth.currentSessionOrNull() != null
    }.getOrDefault(false)

    suspend fun currentProfileOrNull(): UserProfile? = runCatching {
        supabase.auth.awaitInitialization()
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

    suspend fun updatePassword(newPassword: String): Result<Unit> = runCatching {
        supabase.auth.updateUser {
            password = newPassword
        }
    }

    suspend fun updateEmail(newEmail: String, userId: String): Result<UserProfile> = runCatching {
        val normalized = newEmail.trim().lowercase()
        supabase.requireAccessToken()
        val response = supabase.functions.invoke(
            function = "update-email",
            body = buildJsonObject { put("email", normalized) },
        )
        val rawBody = response.bodyAsText()
        if (!response.status.isSuccess()) {
            val serverMessage = runCatching {
                json.decodeFromString<EdgeErrorResponse>(rawBody).error
            }.getOrNull()
            error(serverMessage ?: "Failed to update email (HTTP ${response.status.value}).")
        }
        supabase.from("profiles")
            .select { filter { eq("id", userId) } }
            .decodeSingle<ProfileDto>()
            .toDomain()
    }

    suspend fun updateProfileDetails(
        userId: String,
        displayName: String,
        department: String?,
        designation: String?,
        avatarColorHex: String,
    ): Result<UserProfile> = runCatching {
        val trimmedDept = department?.trim()?.takeIf { it.isNotEmpty() }
        val trimmedDesig = designation?.trim()?.takeIf { it.isNotEmpty() }
        supabase.from("profiles").update(
            buildJsonObject {
                put("display_name", displayName.trim())
                if (trimmedDept != null) put("department", trimmedDept) else put("department", JsonNull)
                if (trimmedDesig != null) put("designation", trimmedDesig) else put("designation", JsonNull)
                put("avatar_color_hex", avatarColorHex)
            },
        ) {
            filter { eq("id", userId) }
        }
        supabase.from("profiles")
            .select { filter { eq("id", userId) } }
            .decodeSingle<ProfileDto>()
            .toDomain()
    }

    suspend fun uploadAvatar(userId: String, jpegBytes: ByteArray): Result<UserProfile> = runCatching {
        val token = supabase.requireAccessToken()
        val publicUrl = tryUploadAvatarViaPresignedS3(token, jpegBytes)
            ?: uploadAvatarToSupabaseStorage(userId, token, jpegBytes)

        supabase.from("profiles").update(
            buildJsonObject { put("avatar_url", publicUrl) },
        ) {
            filter { eq("id", userId) }
        }
        supabase.from("profiles")
            .select { filter { eq("id", userId) } }
            .decodeSingle<ProfileDto>()
            .toDomain()
    }

    private suspend fun tryUploadAvatarViaPresignedS3(token: String, jpegBytes: ByteArray): String? {
        val presign = runCatching {
            val response = supabase.functions.invoke(
                function = "create-upload-url",
                body = buildJsonObject { put("contentType", "image/jpeg") },
            )
            if (!response.status.isSuccess()) return@runCatching null
            val obj = json.parseToJsonElement(response.bodyAsText()).jsonObject
            val uploadUrl = obj["uploadUrl"]?.jsonPrimitive?.content ?: return@runCatching null
            val publicUrl = obj["publicUrl"]?.jsonPrimitive?.content ?: return@runCatching null
            uploadUrl to publicUrl
        }.getOrNull() ?: return null

        val (uploadUrl, publicUrl) = presign
        withContext(Dispatchers.IO) {
            val conn = (URL(uploadUrl).openConnection() as HttpURLConnection).apply {
                requestMethod = "PUT"
                doOutput = true
                setFixedLengthStreamingMode(jpegBytes.size)
                setRequestProperty("Content-Type", "image/jpeg")
                setRequestProperty("Content-Length", jpegBytes.size.toString())
                connectTimeout = 15_000
                readTimeout = 20_000
            }
            try {
                conn.outputStream.use { it.write(jpegBytes) }
                val code = conn.responseCode
                if (code !in 200..299) {
                    val err = conn.errorStream?.bufferedReader()?.readText().orEmpty()
                    error("External storage upload failed (HTTP $code): $err")
                }
            } finally {
                conn.disconnect()
            }
        }
        return publicUrl
    }

    private suspend fun uploadAvatarToSupabaseStorage(
        userId: String,
        token: String,
        jpegBytes: ByteArray,
    ): String {
        val baseUrl = creds.url.trimEnd('/')
        val objectPath = "$userId.jpg"
        val uploadUrl = "$baseUrl/storage/v1/object/avatars/$objectPath"

        withContext(Dispatchers.IO) {
            val conn = (URL(uploadUrl).openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"
                doOutput = true
                setRequestProperty("Authorization", "Bearer $token")
                setRequestProperty("apikey", creds.anonKey)
                setRequestProperty("Content-Type", "image/jpeg")
                setRequestProperty("x-upsert", "true")
                connectTimeout = 15_000
                readTimeout = 20_000
            }
            try {
                conn.outputStream.use { it.write(jpegBytes) }
                val code = conn.responseCode
                if (code !in 200..299) {
                    val err = conn.errorStream?.bufferedReader()?.readText().orEmpty()
                    error("Storage upload failed (HTTP $code): $err")
                }
            } finally {
                conn.disconnect()
            }
        }

        return "$baseUrl/storage/v1/object/public/avatars/$objectPath?v=${System.currentTimeMillis()}"
    }

    suspend fun removeAvatar(userId: String): Result<UserProfile> = runCatching {
        val token = supabase.auth.currentAccessTokenOrNull()
        if (token != null) {
            val baseUrl = creds.url.trimEnd('/')
            val deleteUrl = "$baseUrl/storage/v1/object/avatars/$userId.jpg"
            runCatching {
                withContext(Dispatchers.IO) {
                    val conn = (URL(deleteUrl).openConnection() as HttpURLConnection).apply {
                        requestMethod = "DELETE"
                        setRequestProperty("Authorization", "Bearer $token")
                        setRequestProperty("apikey", creds.anonKey)
                    }
                    try {
                        conn.responseCode
                    } finally {
                        conn.disconnect()
                    }
                }
            }
        }
        supabase.from("profiles").update(
            buildJsonObject { put("avatar_url", JsonNull) },
        ) {
            filter { eq("id", userId) }
        }
        supabase.from("profiles")
            .select { filter { eq("id", userId) } }
            .decodeSingle<ProfileDto>()
            .toDomain()
    }

    suspend fun signUpEmployee(
        displayName: String,
        email: String,
        password: String,
        department: String?,
        designation: String? = null,
    ): Result<Unit> = runCatching {
        val response = supabase.functions.invoke(
            function = "employee-signup",
            body = buildJsonObject {
                put("displayName", displayName.trim())
                put("email", email.trim().lowercase())
                put("password", password)
                if (!department.isNullOrBlank()) put("department", department.trim())
                if (!designation.isNullOrBlank()) put("designation", designation.trim())
            },
        )
        val rawBody = response.bodyAsText()
        if (!response.status.isSuccess()) {
            val serverMessage = runCatching {
                json.decodeFromString<EdgeErrorResponse>(rawBody).error
            }.getOrNull()
            error(serverMessage ?: "Sign-up failed (HTTP ${response.status.value}).")
        }
    }

    suspend fun signOut() {
        runCatching { supabase.auth.signOut() }
        pendingMutationDao.clearAll()
        taskDao.clearAll()
    }
}

@Singleton
class TaskRepository @Inject constructor(
    @param:ApplicationContext private val context: Context,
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

    fun observeUserTodayAndCarryOverTasks(userId: String, todayDateKey: String): Flow<List<Task>> =
        taskDao.observeUserTodayAndCarryOverTasks(userId, todayDateKey).map { list -> list.map { it.toDomain() } }

    suspend fun refreshActiveTasks(): Result<Unit> = runCatching {
        val remote = supabase.from("tv_display_tasks")
            .select { filter { eq("is_archived", false) } }
            .decodeList<TaskViewDto>()
            .map { TaskEntity.fromDomain(it.toDomain(SyncState.SYNCED)) }
        taskDao.upsertAll(remote)
    }

    suspend fun updateTaskStatusOfflineFirst(task: Task, newStatus: TaskStatus): Result<Unit> = runCatching {
        val completedAt = if (newStatus == TaskStatus.COMPLETED) Clock.System.now().toString() else null
        val optimistic = task.copy(
            status = newStatus,
            completedAtIso = completedAt,
            syncState = SyncState.PENDING,
        )
        taskDao.upsert(TaskEntity.fromDomain(optimistic))

        val statusPayload = buildJsonObject {
            put("status", newStatus.toDb())
            if (completedAt != null) put("completed_at", completedAt) else put("completed_at", JsonNull)
        }

        // PATCH only status & completed_at so RLS allows both users and admins to update any task.
        try {
            supabase.from("tasks").update(statusPayload) {
                filter { eq("id", task.id) }
            }
            pendingMutationDao.deleteForTask(task.id)
            taskDao.updateSyncState(task.id, SyncState.SYNCED.name)
        } catch (e: Exception) {
            pendingMutationDao.deleteForTask(task.id)
            pendingMutationDao.enqueue(
                PendingMutationEntity(
                    taskId = task.id,
                    operation = "UPDATE_STATUS",
                    payloadJson = statusPayload.toString(),
                ),
            )
            SyncPendingMutationsWorker.enqueue(context)
            throw e
        }
    }

    suspend fun upsertTaskOfflineFirst(task: Task, isAdmin: Boolean = false): Result<Unit> = runCatching {
        val existing = taskDao.getById(task.id)
        val completedAt = if (task.status == TaskStatus.COMPLETED) {
            task.completedAtIso ?: Clock.System.now().toString()
        } else {
            null
        }
        val normalizedTask = task.copy(completedAtIso = completedAt)
        val dto = TaskWriteDto.fromDomain(normalizedTask)
        val optimistic = normalizedTask.copy(syncState = SyncState.PENDING)
        taskDao.upsert(TaskEntity.fromDomain(optimistic))

        // Try immediate remote sync first: PATCH existing tasks, UPSERT new tasks.
        // Using PATCH avoids triggering INSERT RLS checks on existing/admin-assigned tasks.
        try {
            if (existing != null) {
                val canEditDetails = isAdmin || existing.createdByRole != UserRole.ADMIN.toDb()
                val updatePayload = buildJsonObject {
                    put("status", normalizedTask.status.toDb())
                    if (completedAt != null) put("completed_at", completedAt) else put("completed_at", JsonNull)
                    if (canEditDetails) {
                        put("title", normalizedTask.title)
                        put("description", normalizedTask.description)
                        put("priority", normalizedTask.priority.name)
                        if (isAdmin) put("assignee_id", normalizedTask.assigneeId)
                        if (normalizedTask.categoryId != null) put("category_id", normalizedTask.categoryId) else put("category_id", JsonNull)
                        put("date_key", normalizedTask.dateKey)
                        if (normalizedTask.dueAtIso != null) put("due_at", normalizedTask.dueAtIso) else put("due_at", JsonNull)
                        put("recurrence_type", normalizedTask.recurrenceType.name)
                        if (normalizedTask.recurrenceEndDate != null) put("recurrence_end_date", normalizedTask.recurrenceEndDate) else put("recurrence_end_date", JsonNull)
                        put("is_archived", normalizedTask.isArchived)
                    }
                }
                supabase.from("tasks").update(updatePayload) {
                    filter { eq("id", normalizedTask.id) }
                }
            } else {
                supabase.from("tasks").upsert(dto)
            }
            pendingMutationDao.deleteForTask(normalizedTask.id)
            taskDao.updateSyncState(normalizedTask.id, SyncState.SYNCED.name)
        } catch (e: Exception) {
            // Fall back to WorkManager outbox queue if offline or request failed.
            val payload = json.encodeToString(dto)
            pendingMutationDao.deleteForTask(normalizedTask.id)
            pendingMutationDao.enqueue(
                PendingMutationEntity(
                    taskId = normalizedTask.id,
                    operation = "UPSERT",
                    payloadJson = payload,
                ),
            )
            SyncPendingMutationsWorker.enqueue(context)
            throw e
        }
    }

    suspend fun deleteTaskOfflineFirst(taskId: String): Result<Unit> = runCatching {
        taskDao.deleteById(taskId)

        // Try immediate remote delete first.
        try {
            supabase.from("tasks").delete {
                filter { eq("id", taskId) }
            }
            pendingMutationDao.deleteForTask(taskId)
        } catch (e: Exception) {
            pendingMutationDao.deleteForTask(taskId)
            pendingMutationDao.enqueue(
                PendingMutationEntity(
                    taskId = taskId,
                    operation = "DELETE",
                    payloadJson = "{}",
                ),
            )
            SyncPendingMutationsWorker.enqueue(context)
            throw e
        }
    }

    suspend fun exportTasksCsv(fallbackTasks: List<Task>): Result<String> = runCatching {
        val response = runCatching {
            supabase.requireAccessToken()
            supabase.functions.invoke(
                function = "export-report-csv",
                body = buildJsonObject {},
            )
        }.getOrNull()

        if (response != null && response.status.isSuccess()) {
            return@runCatching response.bodyAsText()
        }

        // Local fallback if Edge Function is not yet deployed or offline
        fun csvCell(value: String?): String {
            val s = value.orEmpty()
            return if (s.contains(',') || s.contains('"') || s.contains('\n') || s.contains('\r')) {
                "\"${s.replace("\"", "\"\"")}\""
            } else {
                s
            }
        }
        val header = "ID,Title,Description,Status,Priority,Assignee,Category,Date,Due At,Completed At,Updated At"
        val rows = fallbackTasks.map { t ->
            listOf(
                t.id,
                t.title,
                t.description,
                t.status.toDb(),
                t.priority.name,
                t.assigneeName,
                t.categoryName,
                t.dateKey,
                t.dueAtIso,
                t.completedAtIso,
                t.updatedAtIso,
            ).joinToString(",") { csvCell(it) }
        }
        (listOf(header) + rows).joinToString("\n")
    }

    private fun Task.isCompletedOnDate(todayDateKey: String): Boolean {
        if (status != TaskStatus.COMPLETED) return false
        val completed = completedAtIso?.takeIf { it.isNotBlank() } ?: return false
        return runCatching {
            com.skylark.tasks.core.common.time.OrgClock.dateKeyFor(
                kotlinx.datetime.Instant.parse(completed),
            ) == todayDateKey
        }.getOrDefault(completed.startsWith(todayDateKey))
    }

    private fun List<Task>.filterForTvToday(dateKey: String): List<Task> = filter { task ->
        !task.isArchived && (
            task.dateKey == dateKey ||
                (task.dateKey < dateKey && task.status != TaskStatus.COMPLETED) ||
                task.isCompletedOnDate(dateKey)
            )
    }

    suspend fun loadCachedTvTasks(dateKey: String): List<Task> = withContext(Dispatchers.IO) {
        runCatching {
            taskDao.observeAllActiveTasks().first().map { it.toDomain() }.filterForTvToday(dateKey)
        }.getOrDefault(emptyList())
    }

    suspend fun refreshTvTasks(dateKey: String): Result<List<Task>> = withContext(Dispatchers.IO) {
        runCatching {
            supabase.auth.awaitInitialization()
            val remote = supabase.from("tv_display_tasks")
                .select {
                    filter {
                        eq("is_archived", false)
                    }
                }
                .decodeList<TaskViewDto>()
                .map { it.toDomain(SyncState.SYNCED) }
            if (remote.isEmpty()) {
                taskDao.deleteAllSynced()
            } else {
                taskDao.deleteSyncedNotIn(remote.map { it.id })
                taskDao.upsertAll(remote.map { TaskEntity.fromDomain(it) })
            }
            remote.filterForTvToday(dateKey)
        }
    }

    fun observeRealtimeTaskChanges(dateKey: String): Flow<List<Task>> = channelFlow {
        // 1. Emit cached tasks immediately (<10ms) so the TV board renders instantly
        val cached = loadCachedTvTasks(dateKey)
        if (cached.isNotEmpty()) {
            send(cached)
        }

        // 2. Ensure Auth session is initialized before querying & subscribing under RLS
        runCatching { supabase.auth.awaitInitialization() }
        refreshTvTasks(dateKey).onSuccess { send(it) }

        // 3. Subscribe to Realtime changes with safe error handling & cleanup
        val channel = supabase.channel("tv-tasks-live")
        val changes = channel.postgresChangeFlow<PostgresAction>(schema = "public") {
            table = "tasks"
        }
        val collector = launch {
            runCatching {
                changes.collect {
                    val today = com.skylark.tasks.core.common.time.OrgClock.todayDateKey()
                    refreshTvTasks(today).onSuccess { send(it) }
                }
            }
        }
        runCatching { channel.subscribe() }
        awaitClose {
            collector.cancel()
            launch {
                runCatching { channel.unsubscribe() }
                runCatching { supabase.realtime.removeChannel(channel) }
            }
        }
    }.flowOn(Dispatchers.IO)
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
        designation: String? = null,
    ): Result<Unit> = runCatching {
        supabase.requireAccessToken()
        supabase.functions.invoke(
            function = "admin-create-employee",
            body = buildJsonObject {
                put("email", email.trim().lowercase())
                put("password", password)
                put("displayName", displayName.trim())
                put("role", role.toDb())
                if (!department.isNullOrBlank()) put("department", department.trim())
                if (!designation.isNullOrBlank()) put("designation", designation.trim())
            },
        )
    }

    suspend fun setEmployeeActive(userId: String, isActive: Boolean): Result<Unit> = runCatching {
        supabase.requireAccessToken()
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

    suspend fun updateCategory(categoryId: String, name: String, colorHex: String? = null): Result<Unit> = runCatching {
        supabase.from("categories").update(
            buildJsonObject {
                put("name", name.trim())
                if (colorHex != null) put("color_hex", colorHex)
            },
        ) {
            filter { eq("id", categoryId) }
        }
    }

    suspend fun deleteCategory(categoryId: String): Result<Unit> = runCatching {
        supabase.from("categories").delete {
            filter { eq("id", categoryId) }
        }
    }
}

@Singleton
class TvRepository @Inject constructor(
    private val supabase: SupabaseClient,
    private val json: Json,
) {
    suspend fun requestPairingCode(deviceName: String): Result<TvPairingRequestResponse> = runCatching {
        val response = supabase.functions.invoke(
            function = "tv-request-pairing",
            body = buildJsonObject { put("deviceName", deviceName) },
        )
        val rawBody = response.bodyAsText()
        if (!response.status.isSuccess()) {
            error("Pairing request failed (HTTP ${response.status.value}): $rawBody")
        }
        runCatching {
            json.decodeFromString<TvPairingRequestResponse>(rawBody)
        }.getOrElse { parseErr ->
            error("Unexpected pairing response: $rawBody (${parseErr.message})")
        }
    }

    suspend fun checkPairingStatus(code: String): Result<TvPairingCheckResponse> = runCatching {
        val response = supabase.functions.invoke(
            function = "tv-check-pairing",
            body = buildJsonObject { put("code", code) },
        )
        val rawBody = response.bodyAsText()
        if (!response.status.isSuccess()) {
            error("Pairing check failed (HTTP ${response.status.value}): $rawBody")
        }
        runCatching {
            json.decodeFromString<TvPairingCheckResponse>(rawBody)
        }.getOrElse { parseErr ->
            error("Unexpected pairing check response: $rawBody (${parseErr.message})")
        }
    }

    suspend fun approvePairing(code: String, name: String, location: String): Result<Unit> = runCatching {
        supabase.requireAccessToken()
        val response = supabase.functions.invoke(
            function = "tv-approve-pairing",
            body = buildJsonObject {
                put("code", code.trim())
                put("name", name.trim())
                put("location", location.trim())
            },
        )
        if (!response.status.isSuccess()) {
            val rawBody = response.bodyAsText()
            val serverMessage = runCatching {
                json.decodeFromString<EdgeErrorResponse>(rawBody).error
            }.getOrNull()
            error(serverMessage ?: "Pairing failed (HTTP ${response.status.value}): $rawBody")
        }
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
            supabase.requireAccessToken()
            supabase.functions.invoke(
                function = "tv-heartbeat",
                body = buildJsonObject { put("appVersion", appVersion) },
            )
        }
    }

}
