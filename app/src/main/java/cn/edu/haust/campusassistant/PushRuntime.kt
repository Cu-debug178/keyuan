package cn.edu.haust.campusassistant

import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.PowerManager
import android.provider.Settings
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import cn.edu.haust.campusassistant.feature.study.PushSchedule
import cn.edu.haust.campusassistant.feature.study.PushScheduleItem
import kotlinx.serialization.json.contentOrNull

/**
 * 安卓原生推送执行层 —— 对齐参考端 `NativePushReceiver.java` / `NativePushPlugin.java`
 * 的通道、闹钟、状态与系统设置跳转。
 *
 * ## 四条红线
 * 1. **零版本判断**：本文件不出现 `Build.VERSION`。精确闹钟能力用反射探测
 *    （`AlarmManager.canScheduleExactAlarms` 只有 API 31+ 有），调度一律
 *    `setAlarmClock` + `SecurityException` 降级 `setAndAllowWhileIdle`。
 * 2. **只投递真实排程**：`sync()` 先取消旧闹钟再按当前课表/考试/学习通重建，
 *    没数据就不排，绝不编造课程或考试。
 * 3. **重启自愈**：排程以 JSON 落 SharedPreferences，开机/换时区/换时间/应用更新后重排。
 * 4. **点击路由**：通知携带 `route`，由 `MainActivity` 取出后交给 Compose 导航。
 */
object PushRuntime {

    const val PREFS_NAME = "campus_native_push_v1"
    const val KEY_SCHEDULES = "schedules_json"
    const val KEY_HIDE_FROM_RECENTS = "hide_from_recents"

    const val ACTION_FIRE_PUSH = "cn.edu.haust.campusassistant.ACTION_FIRE_PUSH"
    const val EXTRA_ID = "push_id"
    const val EXTRA_CHANNEL = "push_channel"
    const val EXTRA_TITLE = "push_title"
    const val EXTRA_BODY = "push_body"
    const val EXTRA_ROUTE = "haust_push_route"

    const val CHANNEL_COURSE = PushSchedule.CHANNEL_COURSE
    const val CHANNEL_EXAM = PushSchedule.CHANNEL_EXAM
    const val CHANNEL_POWER = PushSchedule.CHANNEL_POWER
    const val CHANNEL_DIGEST = PushSchedule.CHANNEL_DIGEST

    private const val MAX_ALARMS = 120

    // ── 通道 ──────────────────────────────────────────────────────────────

    fun ensureChannels(context: Context) {
        val nm = context.getSystemService(NotificationManager::class.java) ?: return
        createChannel(nm, CHANNEL_COURSE, "上课提醒", "课前自动提醒课程名称、教室与开课时间", NotificationManager.IMPORTANCE_HIGH)
        createChannel(nm, CHANNEL_EXAM, "考试与作业截止", "教务考试倒计时与学习通作业截止提醒", NotificationManager.IMPORTANCE_HIGH)
        createChannel(nm, CHANNEL_POWER, "低电量预警", "宿舍电费或空调电费低于设定阈值时提醒", NotificationManager.IMPORTANCE_HIGH)
        createChannel(nm, CHANNEL_DIGEST, "每日早报", "每日定时汇总今日课程安排与近期考试", NotificationManager.IMPORTANCE_DEFAULT)
    }

    private fun createChannel(
        nm: NotificationManager,
        id: String,
        name: String,
        desc: String,
        importance: Int,
    ) {
        if (nm.getNotificationChannel(id) != null) return
        val channel = NotificationChannel(id, name, importance).apply {
            description = desc
            enableVibration(importance >= NotificationManager.IMPORTANCE_HIGH)
            setShowBadge(true)
        }
        nm.createNotificationChannel(channel)
    }

    fun sanitizeChannel(raw: String?): String = when (raw) {
        CHANNEL_EXAM, CHANNEL_POWER, CHANNEL_DIGEST -> raw
        else -> CHANNEL_COURSE
    }

    // ── 通知投递 ──────────────────────────────────────────────────────────

    fun showNotification(
        context: Context,
        id: Int,
        channel: String,
        title: String,
        body: String,
        route: String,
    ): Boolean {
        ensureChannels(context)
        val manager = NotificationManagerCompat.from(context)
        if (!manager.areNotificationsEnabled()) return false
        val safeChannel = sanitizeChannel(channel)
        val launch = context.packageManager.getLaunchIntentForPackage(context.packageName)
            ?: Intent(context, MainActivity::class.java)
        launch.addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_NEW_TASK)
        launch.putExtra(EXTRA_ROUTE, route.ifBlank { PushSchedule.ROUTE_HOME })
        val flags = PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        val contentIntent = PendingIntent.getActivity(context, id, launch, flags)
        val priority = if (safeChannel == CHANNEL_DIGEST) {
            NotificationCompat.PRIORITY_DEFAULT
        } else {
            NotificationCompat.PRIORITY_HIGH
        }
        val category = if (safeChannel == CHANNEL_COURSE || safeChannel == CHANNEL_EXAM) {
            NotificationCompat.CATEGORY_REMINDER
        } else {
            NotificationCompat.CATEGORY_STATUS
        }
        val notification = NotificationCompat.Builder(context, safeChannel)
            .setSmallIcon(R.drawable.ic_stat_kexiaomiao)
            .setLargeIcon(notificationAppIcon(context))
            .setColor(0xFF5560F5.toInt())
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setAutoCancel(true)
            .setPriority(priority)
            .setCategory(category)
            .setContentIntent(contentIntent)
            .build()
        return try {
            manager.notify(id, notification)
            true
        } catch (_: SecurityException) {
            false
        }
    }

    /** 立即发一条测试通知（对应 `notifyNow`）。 */
    fun notifyNow(context: Context, channel: String, title: String, body: String, route: String): Boolean {
        if (title.isBlank()) return false
        val id = cn.edu.haust.campusassistant.feature.study.PushSchedule.stablePushId("test:${System.currentTimeMillis()}")
        return showNotification(context, id, channel, title.trim(), body.trim(), route)
    }

    // ── 闹钟 ──────────────────────────────────────────────────────────────

    fun canUseExactAlarms(context: Context): Boolean {
        val am = context.getSystemService(AlarmManager::class.java) ?: return false
        return try {
            // canScheduleExactAlarms 仅 API 31+ 存在：反射探测，避免业务层写版本分支
            val method = am.javaClass.getMethod("canScheduleExactAlarms")
            method.invoke(am) as? Boolean ?: true
        } catch (_: NoSuchMethodException) {
            true
        } catch (_: Exception) {
            false
        }
    }

    private fun buildAlarmIntent(
        context: Context,
        item: PushScheduleItem,
    ): PendingIntent {
        val intent = Intent(context, PushReceiver::class.java).apply {
            action = ACTION_FIRE_PUSH
            putExtra(EXTRA_ID, item.id)
            putExtra(EXTRA_CHANNEL, sanitizeChannel(item.channel))
            putExtra(EXTRA_TITLE, item.title)
            putExtra(EXTRA_BODY, item.body)
            putExtra(EXTRA_ROUTE, item.route)
        }
        val flags = PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        return PendingIntent.getBroadcast(context, item.id, intent, flags)
    }

    private fun scheduleOne(context: Context, am: AlarmManager, item: PushScheduleItem, exact: Boolean) {
        val pi = buildAlarmIntent(context, item)
        try {
            if (exact) {
                val show = Intent(context, MainActivity::class.java)
                    .addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_NEW_TASK)
                val showPi = PendingIntent.getActivity(
                    context,
                    item.id + 1,
                    show,
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
                )
                am.setAlarmClock(AlarmManager.AlarmClockInfo(item.triggerAt, showPi), pi)
            } else {
                am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, item.triggerAt, pi)
            }
        } catch (_: SecurityException) {
            // 精确闹钟权限被撤销的瞬间会抛；降级普通闹钟
            try {
                am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, item.triggerAt, pi)
            } catch (_: Exception) {
            }
        }
    }

    /**
     * 用最新排程整体替换旧闹钟（对应 `syncSchedules`）：先取消旧闹钟（不清理通知栏），
     * 再逐条排入，并把实际排入的排程落盘（供开机重排与状态页计数）。
     */
    fun sync(context: Context, items: List<PushScheduleItem>): Int {
        ensureChannels(context)
        cancelAllStored(context, clearNotifications = false)
        val am = context.getSystemService(AlarmManager::class.java) ?: return 0
        val now = System.currentTimeMillis()
        val exact = canUseExactAlarms(context)
        val kept = ArrayList<PushScheduleItem>()
        for (item in items.take(MAX_ALARMS)) {
            if (item.id <= 0 || item.triggerAt <= now + 5_000L || item.title.isBlank()) continue
            scheduleOne(context, am, item, exact)
            kept.add(item)
        }
        writeStored(context, kept)
        return kept.size
    }

    /** 取消所有已存闹钟；`clearNotifications` 时同时清空通知栏。 */
    fun cancelAllStored(context: Context, clearNotifications: Boolean) {
        val stored = readStored(context)
        val am = context.getSystemService(AlarmManager::class.java)
        if (am != null) {
            for (item in stored) {
                val pi = buildAlarmIntent(context, item)
                runCatching { am.cancel(pi) }
                runCatching { pi.cancel() }
            }
        }
        writeStored(context, emptyList())
        if (clearNotifications) {
            runCatching { NotificationManagerCompat.from(context).cancelAll() }
        }
    }

    /** 开机 / 换时区 / 应用更新后按落盘排程重建闹钟（对应 `rescheduleFromStorage`）。 */
    fun rescheduleFromStorage(context: Context): Int {
        ensureChannels(context)
        val stored = readStored(context)
        val am = context.getSystemService(AlarmManager::class.java) ?: return 0
        val now = System.currentTimeMillis()
        val exact = canUseExactAlarms(context)
        val kept = ArrayList<PushScheduleItem>()
        for (item in stored) {
            if (item.id <= 0 || item.triggerAt <= now + 5_000L || item.title.isBlank()) continue
            scheduleOne(context, am, item, exact)
            kept.add(item)
        }
        writeStored(context, kept)
        return kept.size
    }

    private fun writeStored(context: Context, items: List<PushScheduleItem>) {
        val arr = kotlinx.serialization.json.buildJsonArray {
            items.forEach { item ->
                add(
                    kotlinx.serialization.json.buildJsonObject {
                        put("id", kotlinx.serialization.json.JsonPrimitive(item.id))
                        put("triggerAt", kotlinx.serialization.json.JsonPrimitive(item.triggerAt))
                        put("channel", kotlinx.serialization.json.JsonPrimitive(item.channel))
                        put("title", kotlinx.serialization.json.JsonPrimitive(item.title))
                        put("body", kotlinx.serialization.json.JsonPrimitive(item.body))
                        put("route", kotlinx.serialization.json.JsonPrimitive(item.route))
                    },
                )
            }
        }
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit().putString(KEY_SCHEDULES, arr.toString()).apply()
    }

    private fun readStored(context: Context): List<PushScheduleItem> {
        val raw = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getString(KEY_SCHEDULES, null) ?: return emptyList()
        return runCatching {
            val arr = kotlinx.serialization.json.Json.parseToJsonElement(raw) as kotlinx.serialization.json.JsonArray
            arr.mapNotNull { el ->
                val o = el as? kotlinx.serialization.json.JsonObject ?: return@mapNotNull null
                fun s(key: String): String =
                    (o[key] as? kotlinx.serialization.json.JsonPrimitive)?.contentOrNull.orEmpty()
                PushScheduleItem(
                    id = s("id").toIntOrNull() ?: return@mapNotNull null,
                    triggerAt = s("triggerAt").toLongOrNull() ?: return@mapNotNull null,
                    channel = sanitizeChannel(s("channel")),
                    title = s("title"),
                    body = s("body"),
                    route = s("route").ifBlank { PushSchedule.ROUTE_HOME },
                )
            }
        }.getOrDefault(emptyList())
    }

    /** 已排程且尚未到期的条数（状态页 `scheduledCount`）。 */
    fun scheduledCount(context: Context): Int {
        val now = System.currentTimeMillis()
        return readStored(context).count { it.triggerAt > now + 5_000L } +
            CoursePushRuntime.countLive(context, now) + CoursePushRuntime.countDaily(context)
    }

    // ── 系统状态与设置跳转 ────────────────────────────────────────────────

    fun exactAlarmAllowed(context: Context): Boolean = canUseExactAlarms(context)

    fun dndAccessGranted(context: Context): Boolean {
        val nm = context.getSystemService(NotificationManager::class.java) ?: return false
        return runCatching { nm.isNotificationPolicyAccessGranted }.getOrDefault(false)
    }

    fun ignoringBatteryOptimizations(context: Context): Boolean {
        val pm = context.getSystemService(PowerManager::class.java) ?: return false
        return runCatching { pm.isIgnoringBatteryOptimizations(context.packageName) }.getOrDefault(false)
    }

    fun hideFromRecents(context: Context): Boolean =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getBoolean(KEY_HIDE_FROM_RECENTS, false)

    fun setHideFromRecents(context: Context, enabled: Boolean): Boolean {
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit().putBoolean(KEY_HIDE_FROM_RECENTS, enabled).apply()
        return enabled
    }

    fun openNotificationSettings(context: Context): Boolean = openFirst(
        context,
        listOf(
            Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                .putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName),
            Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", context.packageName, null)),
        ),
    )

    fun openExactAlarmSettings(context: Context): Boolean = openFirst(
        context,
        listOf(
            Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, Uri.fromParts("package", context.packageName, null)),
            Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", context.packageName, null)),
        ),
    )

    fun openDndSettings(context: Context): Boolean =
        openFirst(context, listOf(Intent(Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS)))

    fun openBatterySettings(context: Context): Boolean {
        val direct = Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, Uri.parse("package:${context.packageName}"))
        val list = Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)
        val details = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", context.packageName, null))
        val candidates = if (ignoringBatteryOptimizations(context)) listOf(list, details) else listOf(direct, list, details)
        return openFirst(context, candidates)
    }

    private fun openFirst(context: Context, intents: List<Intent>): Boolean {
        for (intent in intents) {
            try {
                intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                context.startActivity(intent)
                return true
            } catch (_: Exception) {
            }
        }
        return false
    }

    /** 30 秒内发一条测试通知（对应 `scheduleDelayedTest`）。 */
    fun scheduleDelayedTest(context: Context, delaySeconds: Int): Boolean {
        ensureChannels(context)
        val manager = NotificationManagerCompat.from(context)
        if (!manager.areNotificationsEnabled()) return false
        val am = context.getSystemService(AlarmManager::class.java) ?: return false
        val delay = delaySeconds.coerceIn(5, 60) * 1000L
        val item = PushScheduleItem(
            id = 20_260_988,
            triggerAt = System.currentTimeMillis() + delay,
            channel = CHANNEL_COURSE,
            title = "科小喵定时闹钟测试",
            body = "定时测试已送达；若未开启「精确闹钟」，锁屏后可能被系统延迟 5~15 分钟。",
            route = PushSchedule.ROUTE_SCHEDULE,
        )
        scheduleOne(context, am, item, canUseExactAlarms(context))
        return true
    }

    fun liveSessionCount(context: Context): Int = CoursePushRuntime.countLive(context)
}
