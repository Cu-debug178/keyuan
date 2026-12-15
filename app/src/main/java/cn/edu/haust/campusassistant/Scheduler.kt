package cn.edu.haust.campusassistant

import android.content.Context
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import cn.edu.haust.campusassistant.core.common.ChargeNotifyPoller
import cn.edu.haust.campusassistant.core.network.ChargeApiError
import cn.edu.haust.campusassistant.core.network.ChargeBackend
import cn.edu.haust.campusassistant.widget.CampusGlanceWidget
import java.util.concurrent.TimeUnit

/**
 * 后台空闲提醒 Worker（WorkManager，15 分钟周期）—— 对齐参考站 `ChargeNotifyWorker`：
 *
 * 安全与业务红线：
 * - 只请求自建充电后端（[ChargeBackend] 已做 origin 校验与重定向关闭）；
 * - 使用 Keystore AES-GCM 匿名设备令牌（[VaultDeviceStore]）；
 * - 401/403 `DEVICE_REVOKED` 持久化吊销终态并**自动停止后续后台轮询**；
 * - 无通知权限或投递失败时**不 ACK**，避免吞掉服务端事件；
 * - 通知 ID 与前台轮询共用 `2_000_000_000 + id % 100_000_000` 区间，天然去重。
 */
class ReminderWorker(
    context: Context,
    params: WorkerParameters,
) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        // 用块体而非 `= try {}`：分支里有多处 `return Result.*()`，
        // Kotlin 禁止在表达式体内 return。
        return try {
        val app = applicationContext as Campus
        val controller = app.chargeLive
        val prefs = app.chargeLivePrefs
        val now = System.currentTimeMillis()

        if (!app.chargeNotificationsEnabled()) {
            controller.recordPoll(now, 0, "no_permission")
            return Result.success()
        }

        val store = app.chargeStore
        // #10 / F-10：无令牌时不得静默注册新匿名设备（参考端 `ChargeNotifyWorker` 区分
        // `no_token` 直接结束本轮、`revoked` 停轮询）。先只读检查令牌再决定是否请求。
        when (store.peekStoredToken()) {
            is ChargeBackend.StoredToken.None -> {
                controller.recordPoll(now, 0, "no_token")
                return Result.success()
            }
            is ChargeBackend.StoredToken.Revoked -> {
                controller.setBackgroundPoll(false)
                controller.recordPoll(now, 0, "revoked")
                return Result.success()
            }
            is ChargeBackend.StoredToken.Active -> Unit
        }
        val events = try {
            store.pollPending()
        } catch (e: ChargeApiError) {
            when {
                e.code == "DEVICE_REVOKED" || e.status == 401 || e.status == 403 -> {
                    if (e.code == "DEVICE_REVOKED") {
                        controller.setBackgroundPoll(false)
                        controller.recordPoll(now, 0, "revoked")
                    } else {
                        controller.recordPoll(now, 0, "auth_error")
                    }
                    return Result.success()
                }
                e.status == 429 || e.status >= 500 -> {
                    controller.recordPoll(now, 0, "retry_${e.status}")
                    return Result.retry()
                }
                else -> {
                    controller.recordPoll(now, 0, "http_${e.status}")
                    return Result.success()
                }
            }
        } catch (e: Exception) {
            controller.recordPoll(now, 0, "network_retry")
            return Result.retry()
        }

        if (events.isEmpty()) {
            controller.recordPoll(now, 0, "ok")
            return Result.success()
        }

        val batch = events
            .filter { it.id > 0 }
            .map {
                ChargeNotifyPoller.Event(
                    id = it.id,
                    title = it.title,
                    body = it.body,
                    stationName = it.stationName,
                    connectorId = it.connectorId,
                )
            }
            .take(ChargeNotifyPoller.MAX_BATCH)

        val delivered = ArrayList<Long>()
        for (event in batch) {
            if (postIdleAlert(applicationContext, event.notificationId, event.safeTitle, event.safeBody)) {
                delivered.add(event.id)
            }
        }
        if (delivered.isNotEmpty()) {
            runCatching { store.ackPending(delivered) }
        }
        controller.recordPoll(now, delivered.size, "ok")
        CampusGlanceWidget.refreshAll(applicationContext)
        Result.success()
        } catch (_: Exception) {
            Result.retry()
        }
    }
}

/** 是否允许发系统通知（能力层判断权限 + 系统总开关）。 */
internal fun Campus.chargeNotificationsEnabled(): Boolean {
    val capability = capabilities.notifications()
    if (!capability.available) return false
    return androidx.core.app.NotificationManagerCompat.from(this).areNotificationsEnabled()
}

/** 投递一条充电空闲提醒；返回是否真的投递成功（失败时不 ACK）。 */
internal fun postIdleAlert(context: Context, notificationId: Int, title: String, body: String): Boolean {
    val manager = androidx.core.app.NotificationManagerCompat.from(context)
    if (!manager.areNotificationsEnabled()) return false
    ChargeNotifyChannels.ensureAlertChannel(context)
    val launch = context.packageManager.getLaunchIntentForPackage(context.packageName)
        ?: android.content.Intent(android.content.Intent.ACTION_MAIN)
            .addCategory(android.content.Intent.CATEGORY_LAUNCHER)
            .setPackage(context.packageName)
    launch.addFlags(android.content.Intent.FLAG_ACTIVITY_SINGLE_TOP or android.content.Intent.FLAG_ACTIVITY_CLEAR_TOP)
    // #12：点击充电空闲提醒直达充电桩页（参考端 ChargeNotifyWorker.java:157）
    launch.putExtra(PushRuntime.EXTRA_ROUTE, cn.edu.haust.campusassistant.feature.study.PushSchedule.ROUTE_CHARGERS)
    val flags = android.app.PendingIntent.FLAG_UPDATE_CURRENT or android.app.PendingIntent.FLAG_IMMUTABLE
    val contentIntent = android.app.PendingIntent.getActivity(context, notificationId, launch, flags)
    val notification = androidx.core.app.NotificationCompat.Builder(context, ChargeNotifyChannels.CHANNEL_IDLE_ALERTS)
        .setSmallIcon(R.drawable.ic_stat_kexiaomiao)
        .setLargeIcon(notificationAppIcon(context))
        .setColor(0xFF34C759.toInt())
        .setContentTitle(title)
        .setContentText(body)
        .setStyle(androidx.core.app.NotificationCompat.BigTextStyle().bigText(body))
        .setAutoCancel(true)
        .setPriority(androidx.core.app.NotificationCompat.PRIORITY_HIGH)
        .setCategory(androidx.core.app.NotificationCompat.CATEGORY_REMINDER)
        .setContentIntent(contentIntent)
        .build()
    return try {
        manager.notify(notificationId, notification)
        true
    } catch (_: SecurityException) {
        false
    }
}

/** 通知渠道（API 26+ 必需；本模块无版本判断，直接创建，低版本系统会忽略）。 */
internal object ChargeNotifyChannels {
    const val CHANNEL_IDLE_ALERTS = "charge_idle_alerts"
    const val CHANNEL_LIVE_ISLAND = "charge_live_island"

    fun ensureAlertChannel(context: Context) {
        val manager = context.getSystemService(android.app.NotificationManager::class.java) ?: return
        if (manager.getNotificationChannel(CHANNEL_IDLE_ALERTS) != null) return
        val channel = android.app.NotificationChannel(
            CHANNEL_IDLE_ALERTS,
            "充电桩空闲提醒",
            android.app.NotificationManager.IMPORTANCE_HIGH,
        ).apply {
            description = "关注的充电楼栋或插口变为空闲时及时提醒"
            enableVibration(true)
            setShowBadge(true)
        }
        manager.createNotificationChannel(channel)
    }

    fun ensureLiveChannel(context: Context) {
        val manager = context.getSystemService(android.app.NotificationManager::class.java) ?: return
        if (manager.getNotificationChannel(CHANNEL_LIVE_ISLAND) != null) return
        val channel = android.app.NotificationChannel(
            CHANNEL_LIVE_ISLAND,
            "充电灵动岛实况",
            android.app.NotificationManager.IMPORTANCE_DEFAULT,
        ).apply {
            description = "单插口充电时长与实时状态胶囊"
            setSound(null, null)
            enableVibration(false)
            setShowBadge(false)
        }
        manager.createNotificationChannel(channel)
    }
}

/** 15 分钟唯一周期任务 ID（与灵动岛/课程无关，互不覆盖）。 */
const val CHARGE_PERIODIC_WORK = "charge_idle_poll_15m"

/**
 * 开启/关闭后台 15 分钟空闲轮询（对应参考站 `ChargeNotifyWorker.setPeriodicEnabled`）。
 *
 * `enabled = false` 时取消唯一任务。默认开关初始为 false，需要用户在页面主动开启。
 */
fun scheduleReminders(context: Context, active: Boolean) {
    val appContext = context.applicationContext
    ChargeNotifyPrefs.setEnabled(appContext, active)
    val manager = WorkManager.getInstance(appContext)
    if (!active) {
        manager.cancelUniqueWork(CHARGE_PERIODIC_WORK)
        return
    }
    ChargeNotifyChannels.ensureAlertChannel(appContext)
    manager.enqueueUniquePeriodicWork(
        CHARGE_PERIODIC_WORK,
        ExistingPeriodicWorkPolicy.UPDATE,
        PeriodicWorkRequestBuilder<ReminderWorker>(15, TimeUnit.MINUTES)
            .setConstraints(
                Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build(),
            )
            .addTag(CHARGE_PERIODIC_WORK)
            .build(),
    )
}

/** 立即跑一次后台轮询（用户点「立即检查」或订阅后引导）。 */
fun enqueueReminderOnce(context: Context) {
    val appContext = context.applicationContext
    ChargeNotifyChannels.ensureAlertChannel(appContext)
    WorkManager.getInstance(appContext).enqueue(
        androidx.work.OneTimeWorkRequestBuilder<ReminderWorker>()
            .setConstraints(
                Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build(),
            )
            .addTag("charge_idle_poll_once")
            .build(),
    )
}

/** 后台轮询开关在 SharedPreferences 的镜像（供 Worker 判断/重置）。 */
internal object ChargeNotifyPrefs {
    private const val PREFS = ChargeLivePrefs.PREFS_NAME
    private const val KEY = ChargeLivePrefs.KEY_BG_POLL_ENABLED

    fun isEnabled(context: Context): Boolean =
        context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getBoolean(KEY, false)

    fun setEnabled(context: Context, enabled: Boolean) {
        context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit().putBoolean(KEY, enabled).apply()
    }
}
