package top.qianze.campus

import android.content.Context
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import top.qianze.campus.widget.CampusGlanceWidget
import java.util.concurrent.TimeUnit

class ReminderWorker(
    context: Context,
    params: WorkerParameters,
) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result = try {
        val app = applicationContext as Campus
        app.reminders.poll(inApp = false)
        CampusGlanceWidget.refreshAll(applicationContext)
        Result.success()
    } catch (_: Exception) {
        Result.retry()
    }
}

fun scheduleReminders(context: Context, active: Boolean) {
    val manager = WorkManager.getInstance(context)
    if (active) {
        manager.enqueueUniquePeriodicWork(
            "empty-ports",
            ExistingPeriodicWorkPolicy.KEEP,
            PeriodicWorkRequestBuilder<ReminderWorker>(15, TimeUnit.MINUTES)
                .setConstraints(
                    Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build(),
                )
                .build(),
        )
    } else {
        manager.cancelUniqueWork("empty-ports")
    }
}
