package com.skylark.tasks.core.data.sync

import android.content.Context
import androidx.hilt.work.HiltWorker
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.skylark.tasks.core.data.local.PendingMutationDao
import com.skylark.tasks.core.data.local.TaskDao
import com.skylark.tasks.core.data.remote.dto.TaskWriteDto
import com.skylark.tasks.core.model.SyncState
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject
import io.github.jan.supabase.SupabaseClient
import io.github.jan.supabase.postgrest.from
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject

@HiltWorker
class SyncPendingMutationsWorker @AssistedInject constructor(
    @Assisted appContext: Context,
    @Assisted params: WorkerParameters,
    private val pendingMutationDao: PendingMutationDao,
    private val taskDao: TaskDao,
    private val supabase: SupabaseClient,
    private val json: Json,
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val queued = pendingMutationDao.getAllOrdered()
        if (queued.isEmpty()) return Result.success()

        var shouldRetry = false
        for (mutation in queued) {
            try {
                when (mutation.operation) {
                    "UPDATE_STATUS" -> {
                        val payload = json.decodeFromString<JsonObject>(mutation.payloadJson)
                        supabase.from("tasks").update(payload) {
                            filter { eq("id", mutation.taskId) }
                        }
                        taskDao.updateSyncState(mutation.taskId, SyncState.SYNCED.name)
                    }
                    "UPSERT" -> {
                        val dto = json.decodeFromString<TaskWriteDto>(mutation.payloadJson)
                        supabase.from("tasks").upsert(dto)
                        taskDao.updateSyncState(mutation.taskId, SyncState.SYNCED.name)
                    }
                    "DELETE" -> {
                        supabase.from("tasks").delete {
                            filter { eq("id", mutation.taskId) }
                        }
                    }
                }
                pendingMutationDao.deleteBySeq(mutation.seq)
            } catch (e: Exception) {
                taskDao.updateSyncState(mutation.taskId, SyncState.FAILED.name)
                shouldRetry = true
            }
        }
        return if (shouldRetry) Result.retry() else Result.success()
    }

    companion object {
        private const val UNIQUE_WORK_NAME = "skylark_sync_pending_mutations"

        fun enqueue(context: Context) {
            val request = OneTimeWorkRequestBuilder<SyncPendingMutationsWorker>()
                .setConstraints(
                    Constraints.Builder()
                        .setRequiredNetworkType(NetworkType.CONNECTED)
                        .build(),
                )
                .build()
            WorkManager.getInstance(context).enqueueUniqueWork(
                UNIQUE_WORK_NAME,
                ExistingWorkPolicy.REPLACE,
                request,
            )
        }
    }
}
