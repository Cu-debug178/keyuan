package cn.edu.haust.campusassistant

import android.content.Context
import androidx.work.*
import java.time.LocalDate
import java.util.Locale
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import cn.edu.haust.campusassistant.core.datastore.PushPrefs
import cn.edu.haust.campusassistant.feature.notices.NoticeItem
import cn.edu.haust.campusassistant.feature.study.PushSchedule

internal object CampusDailyPush {
    private val lock = Mutex()
    private const val DAY_MS = 86_400_000L

    fun enqueue(context: Context, digest: Boolean) {
        val name = if (digest) "campus-daily-notices" else "campus-daily-power"
        val req = OneTimeWorkRequestBuilder<CampusDailyPushWorker>()
            .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
            .setInputData(workDataOf("digest" to digest))
            .build()
        WorkManager.getInstance(context).enqueueUniqueWork(name, ExistingWorkPolicy.KEEP, req)
    }

    fun cancel(context: Context) {
        val work = WorkManager.getInstance(context)
        work.cancelUniqueWork("campus-daily-notices")
        work.cancelUniqueWork("campus-daily-power")
    }

    fun candidates(items: List<NoticeItem>, today: LocalDate, delivered: Set<String>): List<NoticeItem> {
        val days = setOf(today.toString(), today.minusDays(1).toString())
        return items.filter { it.date.take(10) in days && it.key !in delivered }
            .distinctBy { it.key }.sortedByDescending { it.date }
    }

    suspend fun sendDigest(context: Context, manual: Boolean): Int = lock.withLock {
        val app = context.applicationContext as Campus
        val config = CoursePushRuntime.config(context)
        if (!manual && (!config.enabled || !config.noticeDigest)) return@withLock 0
        app.study.loadCache()
        val preferences = app.prefs.preferences.first()
        app.notices.refreshAll(preferences.subscribedColleges)
        val all = app.notices.state.value.items
        val storage = context.getSharedPreferences("campus-daily-push", Context.MODE_PRIVATE)
        val known = storage.getStringSet("seen-notices", emptySet()).orEmpty().toSet()
        val day = LocalDate.now()
        val fresh = candidates(all, day, known)
        val items = if (fresh.isNotEmpty() || !manual) fresh else candidates(all, day, emptySet()).ifEmpty { all.take(5) }
        if (items.isEmpty()) {
            if (!manual) return@withLock 0
            val shown = PushRuntime.showNotification(context, PushSchedule.stablePushId("notice-digest"),
                PushSchedule.CHANNEL_DIGEST, "校园通知午报测试", "过去 24 小时暂无新发布通知。",
                PushSchedule.ROUTE_NOTICES)
            // 手动测试即使 0 条也会发测试通知：0=已发送，-1=通知展示失败。
            return@withLock if (shown) 0 else -1
        }
        val text = items.take(5).joinToString("\n") { "· [" + it.sourceName + "] " + it.title } +
            (if (items.size > 5) "\n… 等共 " + items.size + " 条，点击查看全部" else "")
        val title = if (manual && fresh.isEmpty()) "校园通知午报（预览）" else "校园通知午报 · 过去24h新增 " + items.size + " 条"
        val shown = PushRuntime.showNotification(context, PushSchedule.stablePushId("notice-digest"),
            PushSchedule.CHANNEL_DIGEST, title, text, PushSchedule.ROUTE_NOTICES)
        if (!shown) return@withLock if (manual) -1 else 0
        if (!manual) storage.edit().putStringSet("seen-notices", (fresh.map { it.key } + known).distinct().take(500).toSet()).apply()
        items.size
    }

    fun shouldNotifyPower(remaining: Double, threshold: Int, now: Long, last: Long): Boolean =
        remaining.isFinite() && remaining < threshold && (last == 0L || now - last >= DAY_MS)

    @Synchronized
    fun checkPower(context: Context, state: DormPowerState, settings: PushPrefs, now: Long = System.currentTimeMillis()): Boolean {
        if (!settings.enabled || !settings.power || state.refreshing || state.error != null) return false
        val reading = state.reading ?: return false
        val room = state.room ?: return false
        return notifyLowPower(context, "power:" + room.key, "宿舍照明电费", reading.title, reading.remaining, reading.syncedAt, settings, now)
    }

    @Synchronized
    fun checkAirconPower(context: Context, state: AirconState, settings: PushPrefs, now: Long = System.currentTimeMillis()): Boolean {
        if (!settings.enabled || !settings.power || state.refreshing || state.error != null) return false
        val reading = state.reading ?: return false
        val room = state.room ?: return false
        return notifyLowPower(context, "aircon:" + room.roomVerify, "宿舍空调电费", room.label, reading.remainingKwh, reading.syncedAt, settings, now)
    }

    private fun notifyLowPower(
        context: Context,
        key: String,
        kindLabel: String,
        title: String,
        remaining: Double,
        syncedAt: Long,
        settings: PushPrefs,
        now: Long,
    ): Boolean {
        if (now - syncedAt !in 0L..15 * 60_000L) return false
        val storage = context.getSharedPreferences("campus-daily-push", Context.MODE_PRIVATE)
        if (remaining >= settings.powerThresholdKwh) {
            storage.edit().remove(key).apply()
            return false
        }
        if (!shouldNotifyPower(remaining, settings.powerThresholdKwh, now, storage.getLong(key, 0L))) return false
        val text = String.format(Locale.CHINA, "%s 当前剩余 %.1f 度，已低于 %d 度预警线，请及时充值",
            title, remaining, settings.powerThresholdKwh)
        val sent = PushRuntime.showNotification(context, PushSchedule.stablePushId(key),
            PushSchedule.CHANNEL_POWER, "低电量预警 · $kindLabel", text, PushSchedule.ROUTE_HOME)
        if (sent) storage.edit().putLong(key, now).apply()
        return sent
    }
}

class CampusDailyPushWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val digest = inputData.getBoolean("digest", false)
        return try {
            if (digest) CampusDailyPush.sendDigest(applicationContext, manual = false)
            else {
                val app = applicationContext as Campus
                val settings = CoursePushRuntime.config(app)
                if (settings.enabled && settings.power) {
                    app.study.loadCache()
                    app.dormPower.restore()
                    app.aircon.restore()
                    app.dormPower.refresh()
                    app.aircon.refresh()
                    CampusDailyPush.checkPower(app, app.dormPower.state.value, settings)
                    CampusDailyPush.checkAirconPower(app, app.aircon.state.value, settings)
                }
            }
            Result.success()
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            if (runAttemptCount < 2) Result.retry() else Result.failure()
        }
    }
}
