package cn.edu.haust.campusassistant

import android.app.*
import android.content.*
import android.content.pm.ServiceInfo
import android.graphics.drawable.Icon
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.provider.Settings
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import kotlinx.serialization.json.*
import cn.edu.haust.campusassistant.core.capability.CourseAudio
import cn.edu.haust.campusassistant.core.capability.LiveNotification
import cn.edu.haust.campusassistant.core.capability.XiaomiFocusIsland
import cn.edu.haust.campusassistant.core.datastore.PushPrefs
import cn.edu.haust.campusassistant.feature.study.CourseTimeline
import cn.edu.haust.campusassistant.feature.study.LiveCourseSessionItem
import cn.edu.haust.campusassistant.feature.study.PushSchedule

internal object CoursePushRuntime {
    private const val PREFS = "course_push_runtime"
    private const val CHANNEL = "haust_live_course"
    private const val COURSE_TICK = "cn.edu.haust.campusassistant.COURSE_TICK"
    private const val BEDTIME = "cn.edu.haust.campusassistant.BEDTIME"
    private const val DIGEST = "cn.edu.haust.campusassistant.NOTICE_DIGEST"
    private const val POWER = "cn.edu.haust.campusassistant.DORM_POWER"
    private const val MUTE = "cn.edu.haust.campusassistant.MUTE_COURSE"
    private const val TOGGLE_DND = "cn.edu.haust.campusassistant.COURSE_DND"
    private const val WHEN = "trigger_at"
    const val NOTIFICATION_ID = 2100000011
    private fun prefs(context: Context) = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    data class Active(
        val item: LiveCourseSessionItem,
        val phase: CourseTimeline.Phase,
        val config: PushPrefs,
        val preview: Boolean,
    )

    @Volatile private var previewUntil = 0L
    @Volatile private var preview: LiveCourseSessionItem? = null
    private val defaultFlags = PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE

    fun config(context: Context) = PushPrefs.fromJson(prefs(context).getString("settings", null))

    fun sessions(context: Context): List<LiveCourseSessionItem> = runCatching {
        Json.parseToJsonElement(prefs(context).getString("sessions", "[]").orEmpty()).jsonArray.mapNotNull { encoded ->
            val row = encoded as? JsonObject ?: return@mapNotNull null
            fun text(k: String) = row[k]?.jsonPrimitive?.contentOrNull.orEmpty()
            fun millis(k: String) = text(k).toLongOrNull() ?: 0
            if (millis("end") <= millis("start")) return@mapNotNull null
            val segments = (row["segments"] as? JsonArray).orEmpty().mapNotNull {
                val values = it as? JsonArray ?: return@mapNotNull null
                val from = values.getOrNull(0)?.jsonPrimitive?.longOrNull ?: return@mapNotNull null
                val to = values.getOrNull(1)?.jsonPrimitive?.longOrNull ?: return@mapNotNull null
                (from to to).takeIf { to > from }
            }
            LiveCourseSessionItem(text("name"), text("room"), text("time"), millis("remind"),
                millis("start"), millis("end"), text("key"), segments)
        }
    }.getOrDefault(emptyList())

    @Synchronized
    fun sync(context: Context, settings: PushPrefs, sessions: List<LiveCourseSessionItem>) {
        val db = prefs(context)
        val keys = sessions.map { it.muteKey }.toSet()
        db.edit().putString("settings", settings.normalized().toJson().toString())
            .putString("sessions", buildJsonArray {
                for (session in sessions) add(buildJsonObject {
                    put("name", session.name); put("room", session.room); put("time", session.timeText)
                    put("remind", session.remindAt); put("start", session.startAt); put("end", session.endAt)
                    put("key", session.muteKey)
                    putJsonArray("segments") {
                        session.segments.forEach { (from, to) ->
                            add(buildJsonArray { add(from); add(to) })
                        }
                    }
                })
            }.toString())
            .putStringSet("muted", db.getStringSet("muted", emptySet()).orEmpty().intersect(keys))
            .apply()
        if (!settings.enabled) db.edit().remove("manual_dnd").remove("manual_dnd_enabled").apply()
        refresh(context)
        scheduleDaily(context)
    }

    fun restore(context: Context) { refresh(context); scheduleDaily(context) }

    /**
     * 原仓 MainActivity.java:199 的亮屏自愈门禁：仅当课程实况或上课自动勿扰处于活动时才补刷。
     * 无活动实况/静音时不应产生无意义刷新。
     */
    fun shouldHealOnScreen(config: PushPrefs, sessions: List<LiveCourseSessionItem>, now: Long): Boolean {
        if (!config.enabled || !config.course) return false
        if (sessions.any { CourseTimeline.phase(it, now) != null }) return true
        if (!config.autoDnd) return false
        return sessions.any { CourseTimeline.quiet(it, config, now) }
    }

    fun countLive(context: Context, now: Long = System.currentTimeMillis()): Int {
        val settings = config(context)
        if (!settings.enabled || !settings.course || !settings.liveCourse) return 0
        val muted = prefs(context).getStringSet("muted", emptySet()).orEmpty()
        return sessions(context).count { it.endAt > now && it.muteKey !in muted }
    }

    fun countDaily(context: Context): Int = listOf(BEDTIME, DIGEST, POWER).count {
        prefs(context).getLong(it, 0L) > System.currentTimeMillis()
    }

    fun active(context: Context, now: Long): Active? {
        val config = config(context)
        val trial = preview
        if (trial != null && now < previewUntil) {
            val phase = CourseTimeline.phase(trial, now) ?: return null
            return Active(trial, phase, config, true)
        }
        if (!config.enabled || !config.course || !config.liveCourse) return null
        val muted = prefs(context).getStringSet("muted", emptySet()).orEmpty()
        return sessions(context).asSequence().filterNot { it.muteKey in muted }.mapNotNull { item ->
            val phase = CourseTimeline.phase(item, now) ?: return@mapNotNull null
            if (phase.stage == CourseTimeline.Stage.BREAK && !config.breakLive ||
                phase.stage == CourseTimeline.Stage.IN_CLASS && !config.duringClassLive) null
            else Active(item, phase, config, false)
        }.sortedBy { if (it.phase.stage == CourseTimeline.Stage.IN_CLASS) 0 else 1 }.firstOrNull()
    }

    fun startPreview(context: Context) {
        val now = System.currentTimeMillis()
        // PushSettingsView.tsx:170-172：前 20 秒课前倒计时，后 40 秒上课进度条。
        val start = now + 20_000L
        previewUntil = now + 60_000L
        preview = LiveCourseSessionItem("实况预览 · 课程提醒", "公教3-305", "预览课程", now, start,
            previewUntil, "preview", listOf(start to previewUntil))
        refresh(context)
    }

    @Synchronized
    fun refresh(context: Context) {
        val now = System.currentTimeMillis()
        val settings = config(context)
        val data = sessions(context)
        val store = prefs(context)
        val quiet = data.any { CourseTimeline.quiet(it, settings, now) }
        val manual = store.getLong("manual_dnd", 0L) > now
        val dnd = settings.enabled && if (manual) store.getBoolean("manual_dnd_enabled", false) else quiet && settings.autoDnd
        CourseAudio.apply(context, dnd, quiet && settings.autoMuteMedia,
            settings.soundMode == PushPrefs.SOUND_VIBRATE)

        val current = active(context, now)
        var fallback: Long? = null
        if (current != null && NotificationManagerCompat.from(context).areNotificationsEnabled()) {
            val intent = Intent(context, LiveCourseForegroundService::class.java)
            runCatching { ContextCompat.startForegroundService(context, intent) }.onFailure {
                runCatching { NotificationManagerCompat.from(context).notify(NOTIFICATION_ID, notification(context, current, now)) }
                fallback = minOf(now + 60_000L, current.phase.ends)
            }
        } else {
            context.stopService(Intent(context, LiveCourseForegroundService::class.java))
            NotificationManagerCompat.from(context).cancel(NOTIFICATION_ID)
        }
        val boundary = if (settings.enabled) CourseTimeline.nextBoundary(data, settings, now) else null
        val next = listOfNotNull(boundary, fallback, previewUntil.takeIf { it > now },
            store.getLong("manual_dnd", 0L).takeIf { it > now }).minOrNull()
        schedule(context, COURSE_TICK, next)
    }

    private fun scheduleDaily(context: Context, clock: Long = System.currentTimeMillis()) {
        val config = config(context)
        schedule(context, BEDTIME, if (config.enabled && config.bedtime) CourseTimeline.nextDaily(config.bedtimeTime, clock) else null)
        schedule(context, DIGEST, if (config.enabled && config.noticeDigest) CourseTimeline.nextDaily(config.noticeDigestTime, clock) else null)
        schedule(context, POWER, if (config.enabled && config.power) CourseTimeline.nextDaily(config.digestTime, clock) else null)
    }

    private fun pending(context: Context, action: String, trigger: Long = 0L) = PendingIntent.getBroadcast(
        context, PushSchedule.stablePushId(action),
        Intent(context, LiveCourseActionReceiver::class.java).setAction(action).putExtra(WHEN, trigger),
        defaultFlags,
    )

    private fun schedule(context: Context, action: String, trigger: Long?) {
        val alarms = context.getSystemService(AlarmManager::class.java) ?: return
        val store = prefs(context)
        val whenMs = trigger ?: 0L
        val operation = pending(context, action, whenMs)
        if (trigger == null) {
            alarms.cancel(operation)
            store.edit().remove(action).apply()
            return
        }
        store.edit().putLong(action, whenMs).apply()
        if (PushRuntime.canUseExactAlarms(context)) try {
            val launch = PendingIntent.getActivity(context, 20260999, Intent(context, MainActivity::class.java), defaultFlags)
            alarms.setAlarmClock(AlarmManager.AlarmClockInfo(whenMs, launch), operation)
            return
        } catch (_: SecurityException) {
            // Permission can be revoked while an alarm is being scheduled.
        }
        alarms.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, whenMs, operation)
    }

    fun receive(context: Context, intent: Intent) {
        val action = intent.action ?: return
        val now = System.currentTimeMillis()
        when (action) {
            COURSE_TICK -> refresh(context)
            MUTE -> {
                val current = active(context, now) ?: return
                if (current.preview) { previewUntil = 0L; preview = null }
                else {
                    val store = prefs(context)
                    val muted = store.getStringSet("muted", emptySet()).orEmpty().toSet() + current.item.muteKey
                    store.edit().putStringSet("muted", muted).apply()
                }
                refresh(context)
            }
            TOGGLE_DND -> {
                val current = active(context, now) ?: return
                if (current.preview || !PushRuntime.dndAccessGranted(context)) return
                val store = prefs(context)
                val currentlyEnabled = courseDndEnabled(context, current.config, now)
                store.edit().putLong("manual_dnd", current.item.endAt)
                    .putBoolean("manual_dnd_enabled", !currentlyEnabled).apply()
                refresh(context)
            }
            BEDTIME, DIGEST, POWER -> {
                val at = intent.getLongExtra(WHEN, 0L)
                if (at <= 0L || at != prefs(context).getLong(action, 0L) || at > now) return
                scheduleDaily(context, now)
                if (now - at > 8 * 60 * 60_000L) return
                if (action == BEDTIME) {
                    val tomorrow = CourseTimeline.tomorrow(sessions(context), at)
                    val first = tomorrow.firstOrNull() ?: return
                    PushRuntime.showNotification(context, PushSchedule.stablePushId("bedtime"), PushSchedule.CHANNEL_DIGEST,
                        "睡前提醒 · 明天有 " + tomorrow.size + " 段课",
                        first.timeText + " · " + first.name + " · " + first.room, PushSchedule.ROUTE_SCHEDULE)
                } else CampusDailyPush.enqueue(context, digest = action == DIGEST)
            }
        }
    }

    private fun courseDndEnabled(context: Context, settings: PushPrefs, now: Long): Boolean {
        val store = prefs(context)
        return if (store.getLong("manual_dnd", 0L) > now) {
            store.getBoolean("manual_dnd_enabled", false)
        } else {
            settings.autoDnd && sessions(context).any { CourseTimeline.quiet(it, settings, now) }
        }
    }

    fun notification(context: Context, current: Active, now: Long): Notification {
        val manager = context.getSystemService(NotificationManager::class.java)
        manager.createNotificationChannel(NotificationChannel(CHANNEL, "课程实时活动", NotificationManager.IMPORTANCE_LOW))
        val mins = current.phase.minutesLeft(now)
        val status = when (current.phase.stage) {
            CourseTimeline.Stage.BEFORE_CLASS -> if (mins == 0) "准备上课" else "还有 $mins 分钟上课"
            CourseTimeline.Stage.IN_CLASS -> "上课中 · 还有 $mins 分钟下课"
            CourseTimeline.Stage.BREAK -> "课间休息 · 还有 $mins 分钟上课"
        }
        val countdown = "${mins}分钟"
        val chip = if (current.phase.stage != CourseTimeline.Stage.BEFORE_CLASS) countdown else {
            when (current.config.liveChipMode) {
                PushPrefs.CHIP_ROOM -> current.item.room.trim().take(5).ifBlank { countdown }
                PushPrefs.CHIP_COURSE -> current.item.name.trim().take(5)
                else -> if (mins == 0) "准备上课" else countdown
            }
        }
        val click = Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_NEW_TASK)
            .putExtra(PushRuntime.EXTRA_ROUTE, PushSchedule.ROUTE_SCHEDULE)
        val icon = Icon.createWithResource(context, R.drawable.ic_stat_kexiaomiao)
        val launcherIcon = Icon.createWithResource(context, R.mipmap.ic_launcher)
        val subtitle = listOf(status, current.item.timeText).filter(String::isNotBlank).joinToString(" · ")
        val room = current.item.room
        val expanded = if (room.isBlank()) subtitle else "$subtitle\n教室：$room"
        val summary = if (room.isBlank()) status else "$status · $room"
        val muteIntent = pending(context, MUTE)
        val builder = Notification.Builder(context, CHANNEL)
            .setSmallIcon(R.drawable.ic_stat_kexiaomiao)
            .setLargeIcon(launcherIcon)
            .setContentTitle(current.item.name).setContentText(subtitle)
            .setColor(0xFF5560F5.toInt()).setShowWhen(false).setUsesChronometer(false)
            .setDeleteIntent(muteIntent)
            .setOngoing(true).setOnlyAlertOnce(true).setCategory(Notification.CATEGORY_PROGRESS)
            .setContentIntent(PendingIntent.getActivity(context, NOTIFICATION_ID, click, defaultFlags))
        if (current.config.showLiveActions || current.preview) {
            val muteLabel = if (current.preview) "关闭预览" else "取消本次提醒"
            builder.addAction(Notification.Action.Builder(icon, muteLabel, muteIntent).build())
            if (!current.preview) {
                val action = if (PushRuntime.dndAccessGranted(context)) {
                    val label = if (courseDndEnabled(context, current.config, now)) "关闭勿扰" else "开启勿扰"
                    Notification.Action.Builder(icon, label, pending(context, TOGGLE_DND))
                } else {
                    val settings = Intent(Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS)
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
                    val grant = PendingIntent.getActivity(context, NOTIFICATION_ID + 12, settings, defaultFlags)
                    Notification.Action.Builder(icon, "授权勿扰", grant)
                }
                builder.addAction(action.build())
            }
        }
        val caps = (context.applicationContext as Campus).capabilities
        val progress = current.phase.progress(now)
        LiveNotification.applyStyle(builder, caps, progress, expanded, chip,
            Icon.createWithResource(context, R.drawable.ic_live_dot))
        XiaomiFocusIsland.attach(
            builder, launcherIcon, "kexiaomiao_course", current.item.name, summary,
            chip, progress, "#5560F5",
        )
        return builder.build()
    }
}

class LiveCourseActionReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) = CoursePushRuntime.receive(context, intent)
}

class LiveCourseForegroundService : Service() {
    private val handler = Handler(Looper.getMainLooper())
    private val tick = Runnable { render() }
    override fun onBind(intent: Intent?): IBinder? = null
    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        render()
        return START_NOT_STICKY
    }

    private fun render() {
        handler.removeCallbacks(tick)
        val now = System.currentTimeMillis()
        val active = CoursePushRuntime.active(this, now)
        if (active == null || !NotificationManagerCompat.from(this).areNotificationsEnabled()) {
            stopForeground(STOP_FOREGROUND_REMOVE)
            stopSelf()
            return
        }
        val note = CoursePushRuntime.notification(this, active, now)
        try {
            if ((application as Campus).capabilities.typedForegroundService().available) {
                startForeground(CoursePushRuntime.NOTIFICATION_ID, note, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
            } else startForeground(CoursePushRuntime.NOTIFICATION_ID, note)
            handler.postDelayed(tick, minOf(30_000L, (active.phase.ends - now).coerceAtLeast(1000L)))
        } catch (_: RuntimeException) {
            stopSelf()
        }
    }

    override fun onDestroy() {
        handler.removeCallbacks(tick)
        super.onDestroy()
    }
}
