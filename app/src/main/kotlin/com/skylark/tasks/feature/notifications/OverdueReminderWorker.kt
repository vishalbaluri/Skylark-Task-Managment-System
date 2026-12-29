package com.skylark.tasks.feature.notifications

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.hilt.work.HiltWorker
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.skylark.tasks.MainActivity
import com.skylark.tasks.core.common.time.OrgClock
import com.skylark.tasks.core.data.local.TaskDao
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject
import java.util.Calendar
import java.util.TimeZone
import java.util.concurrent.TimeUnit

@HiltWorker
class OverdueReminderWorker @AssistedInject constructor(
    @Assisted appContext: Context,
    @Assisted params: WorkerParameters,
    private val taskDao: TaskDao,
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val today = OrgClock.todayDateKey()
        val pending = taskDao.getIncompleteTasksUpToDate(today)
        if (pending.isEmpty()) return Result.success()

        val overdueCount = pending.count { it.dateKey < today }
        val todayCount = pending.count { it.dateKey == today }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = ContextCompat.checkSelfPermission(
                applicationContext,
                Manifest.permission.POST_NOTIFICATIONS,
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted) return Result.success()
        }

        ensureChannel(applicationContext)

        val body = buildString {
            if (overdueCount > 0) append("$overdueCount overdue")
            if (overdueCount > 0 && todayCount > 0) append(" and ")
            if (todayCount > 0) append("$todayCount due today")
            append(" — tap to review your tasks.")
        }

        val intent = Intent(applicationContext, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val pendingIntent = PendingIntent.getActivity(
            applicationContext,
            0,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        val notification = NotificationCompat.Builder(applicationContext, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_dialog_info)
            .setContentTitle("Skylark Tasks Reminder")
            .setContentText(body)
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setAutoCancel(true)
            .setContentIntent(pendingIntent)
            .build()

        NotificationManagerCompat.from(applicationContext).notify(NOTIFICATION_ID, notification)
        return Result.success()
    }

    companion object {
        private const val WORK_NAME = "skylark_daily_overdue_reminder"
        private const val CHANNEL_ID = "skylark_reminders"
        private const val NOTIFICATION_ID = 1001
        private const val TARGET_HOUR = 9
        private const val TARGET_MINUTE = 30

        internal fun millisUntilNextMorningReminder(
            nowMillis: Long = System.currentTimeMillis(),
            timeZone: TimeZone = TimeZone.getTimeZone("Asia/Kolkata"),
        ): Long {
            val now = Calendar.getInstance(timeZone).apply {
                timeInMillis = nowMillis
            }
            val next = Calendar.getInstance(timeZone).apply {
                timeInMillis = nowMillis
                set(Calendar.HOUR_OF_DAY, TARGET_HOUR)
                set(Calendar.MINUTE, TARGET_MINUTE)
                set(Calendar.SECOND, 0)
                set(Calendar.MILLISECOND, 0)
                if (timeInMillis <= now.timeInMillis) {
                    add(Calendar.DAY_OF_YEAR, 1)
                }
            }
            return (next.timeInMillis - now.timeInMillis).coerceAtLeast(1_000L)
        }

        fun schedule(context: Context) {
            val initialDelayMs = millisUntilNextMorningReminder()
            val request = PeriodicWorkRequestBuilder<OverdueReminderWorker>(24, TimeUnit.HOURS)
                .setInitialDelay(initialDelayMs, TimeUnit.MILLISECONDS)
                .build()
            WorkManager.getInstance(context).enqueueUniquePeriodicWork(
                WORK_NAME,
                ExistingPeriodicWorkPolicy.UPDATE,
                request,
            )
        }

        fun cancel(context: Context) {
            WorkManager.getInstance(context).cancelUniqueWork(WORK_NAME)
        }

        private fun ensureChannel(context: Context) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                val manager = context.getSystemService(NotificationManager::class.java) ?: return
                val channel = NotificationChannel(
                    CHANNEL_ID,
                    "Daily Task Reminders",
                    NotificationManager.IMPORTANCE_DEFAULT,
                ).apply {
                    description = "Daily reminders for pending and overdue tasks"
                }
                manager.createNotificationChannel(channel)
            }
        }
    }
}
