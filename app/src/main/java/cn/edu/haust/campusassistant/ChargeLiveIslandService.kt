package cn.edu.haust.campusassistant

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.graphics.drawable.Icon
import cn.edu.haust.campusassistant.core.capability.AndroidPlatformProbe
import cn.edu.haust.campusassistant.core.capability.DeviceCapabilityManager
import cn.edu.haust.campusassistant.core.capability.LiveNotification
import cn.edu.haust.campusassistant.core.capability.XiaomiFocusIsland
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import cn.edu.haust.campusassistant.core.common.ChargeCore
import cn.edu.haust.campusassistant.core.common.ChargeLiveIsland
import kotlinx.serialization.json.put
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonPrimitive
import java.util.concurrent.Executors

/** 灵动岛实况的本机持久化 + 前台服务启停（与 `ChargeLiveController` 分离，方便测试/复用）。 */
object ChargeLiveRuntime {
    private const val PREFS = "charge_live_island"
    private const val KEY_TARGET = "live_target_json"
    /** 单次监控最长 24 小时（止损坏死/忘关）。 */
    const val MAX_WATCH_MS = 24L * 60 * 60 * 1000

    fun loadTarget(context: Context): ChargeLiveIsland.Target? {
        val raw = context.applicationContext
            .getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getString(KEY_TARGET, null) ?: return null
        val obj = ChargeJson.parse(raw) ?: return null
        fun str(key: String): String =
            (obj[key]?.jsonPrimitive?.contentOrNull).orEmpty()
        val target = runCatching {
            ChargeLiveIsland.Target(
                provider = str("provider"),
                stationName = str("stationName"),
                displayName = str("displayName"),
                stationId = str("stationId"),
                connectorId = str("connectorId"),
                status = str("status"),
                elapsedMinutes = str("elapsedMinutes").toIntOrNull(),
                chargingSince = str("chargingSince").ifBlank { null },
                power = str("power").toDoubleOrNull(),
                startedWatchAtMs = str("startedWatchAtMs").toLongOrNull() ?: 0L,
                lastSyncAtMs = str("lastSyncAtMs").toLongOrNull() ?: 0L,
            )
        }.getOrNull() ?: return null
        if (System.currentTimeMillis() - target.startedWatchAtMs > MAX_WATCH_MS) {
            clear(context)
            return null
        }
        return target
    }

    fun save(context: Context, target: ChargeLiveIsland.Target) {
        if (target.provider.isBlank() || target.stationId.isBlank() || target.connectorId.isBlank()) {
            clear(context)
            return
        }
        val json = kotlinx.serialization.json.buildJsonObject {
            put("provider", target.provider)
            put("stationName", target.stationName)
            put("displayName", target.displayName)
            put("stationId", target.stationId)
            put("connectorId", target.connectorId)
            put("status", target.status)
            target.elapsedMinutes?.let { put("elapsedMinutes", it) }
            target.chargingSince?.let { put("chargingSince", it) }
            target.power?.let { put("power", it) }
            put("startedWatchAtMs", target.startedWatchAtMs)
            put("lastSyncAtMs", target.lastSyncAtMs)
        }
        context.applicationContext
            .getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit().putString(KEY_TARGET, json.toString()).apply()
    }

    fun clear(context: Context) {
        context.applicationContext
            .getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit().remove(KEY_TARGET).apply()
    }

    fun start(context: Context, target: ChargeLiveIsland.Target): Boolean {
        val app = context.applicationContext as? Campus
        ChargeNotifyChannels.ensureLiveChannel(context)
        val now = System.currentTimeMillis()
        val stamped = target.copy(
            startedWatchAtMs = if (target.startedWatchAtMs > 0) target.startedWatchAtMs else now,
            lastSyncAtMs = if (target.lastSyncAtMs > 0) target.lastSyncAtMs else now,
        )
        save(context, stamped)
        app?.chargeLiveTarget = stamped
        return try {
            ContextCompat.startForegroundService(
                context,
                Intent(context, ChargeLiveIslandService::class.java).setAction(ChargeLiveIslandService.ACTION_START_OR_UPDATE),
            )
            true
        } catch (_: Exception) {
            false
        }
    }

    fun stop(context: Context) {
        clear(context)
        (context.applicationContext as? Campus)?.chargeLiveTarget = null
        runCatching {
            context.startService(
                Intent(context, ChargeLiveIslandService::class.java).setAction(ChargeLiveIslandService.ACTION_STOP),
            )
        }.onFailure {
            runCatching { context.stopService(Intent(context, ChargeLiveIslandService::class.java)) }
        }
        runCatching {
            NotificationManagerCompat.from(context).cancel(ChargeLiveIslandService.LIVE_NOTIFICATION_ID)
        }
    }
}

/**
 * 充电灵动岛前台服务 —— 对应参考站 `ChargeLiveIslandService.java`：
 * - 每分钟边界刷新已充时长与 12 小时封顶进度条；
 * - 每 5 分钟（或用户点「立即刷新」）同步一次 `/api/v1/site`，插口变空闲时发提醒并自动停止；
 * - 最长 24 小时止损退出。
 */
class ChargeLiveIslandService : Service() {
    private val handler = Handler(Looper.getMainLooper())
    private val syncExecutor = Executors.newSingleThreadExecutor()
    private val tickRunnable = Runnable { refreshTick(false) }

    @Volatile
    private var syncing = false

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_STOP -> {
                stopAndClear()
                return START_NOT_STICKY
            }
            else -> refreshTick(intent?.action == ACTION_REFRESH)
        }
        return START_STICKY
    }

    private fun refreshTick(forceSync: Boolean) {
        handler.removeCallbacks(tickRunnable)
        val now = System.currentTimeMillis()
        val target = ChargeLiveRuntime.loadTarget(this)
        if (target == null || !NotificationManagerCompat.from(this).areNotificationsEnabled()) {
            stopAndClear()
            return
        }
        val notification = buildNotification(this, target, now)
        val typedForeground = (applicationContext as? Campus)
            ?.capabilities
            ?.typedForegroundService()
            ?.available == true
        try {
            if (typedForeground) {
                startForeground(LIVE_NOTIFICATION_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
            } else {
                // #05：三参重载 API 29 才有，SPECIAL_USE 类型 API 34 才有；26–33 走两参，
                // 否则低版本抛 NoSuchMethodError（Error，catch(Exception) 捕不到 → 崩溃）。
                startForeground(LIVE_NOTIFICATION_ID, notification)
            }
        } catch (_: Throwable) {
            stopAndClear()
            return
        }
        val shouldSync = forceSync || now - target.lastSyncAtMs >= BACKEND_SYNC_INTERVAL_MS
        if (shouldSync && !syncing) {
            syncing = true
            syncExecutor.execute {
                val keepRunning = try {
                    syncTarget()
                } catch (_: Throwable) {
                    true
                } finally {
                    syncing = false
                }
                handler.post {
                    if (!keepRunning) {
                        stopAndClear()
                    } else {
                        val updated = ChargeLiveRuntime.loadTarget(this)
                        if (updated != null && NotificationManagerCompat.from(this).areNotificationsEnabled()) {
                            runCatching {
                                NotificationManagerCompat.from(this).notify(
                                    LIVE_NOTIFICATION_ID,
                                    buildNotification(this, updated, System.currentTimeMillis()),
                                )
                            }
                        }
                    }
                }
            }
        }
        val delay = 60_000L - (now % 60_000L) + 250L
        handler.postDelayed(tickRunnable, delay.coerceIn(5_000L, 61_000L))
    }

    /**
     * 同步被监控插口的实时状态。返回 false = 插口已由充电变为空闲（已发提醒，应自动停止实况）。
     */
    private fun syncTarget(): Boolean {
        val current = ChargeLiveRuntime.loadTarget(this) ?: return false
        val app = applicationContext as? Campus ?: return true
        val attempt = kotlinx.coroutines.runBlocking {
            runCatching { app.chargeStore.fetchSiteDetail(current.stationName, current.provider, poll = true) }
        }
        val failure = attempt.exceptionOrNull()
        if (failure is cn.edu.haust.campusassistant.core.network.ChargeApiError) {
            // 设备被吊销 / 令牌失效：持久化终态并停止实况（参考端 250-275 行同义）
            if (failure.code == "DEVICE_REVOKED" || failure.status == 401 || failure.status == 403) {
                ChargeLiveRuntime.clear(this)
                app.chargeLiveTarget = null
                runCatching { app.chargeLive.setBackgroundPoll(false) }
                return false
            }
        }
        val result = attempt.getOrNull() ?: return true
        val devices = ChargeJson.devices(result.devices)
        for (device in devices) {
            if (device.stationId != current.stationId) continue
            for (c in device.connectors) {
                if (c.connectorId != current.connectorId) continue
                val next = ChargeCore.normalizeStatus(c.status)
                if (ChargeCore.normalizeStatus(current.status) == "CHARGING" && next == "AVAILABLE") {
                    val title = "${current.displayName} · ${current.connectorId} 号口已空闲"
                    val body = "设备 ${current.stationId} 的 ${current.connectorId} 号口已结束充电并变为可用。"
                    postIdleAlert(this, DONE_ALERT_NOTIFICATION_ID, title, body)
                    ChargeLiveRuntime.clear(this)
                    (app).chargeLiveTarget = null
                    return false
                }
                val changedToCharging = next == "CHARGING" && ChargeCore.normalizeStatus(current.status) != next
                val startChanged = c.chargingSince != null && current.chargingSince != null &&
                    c.chargingSince != current.chargingSince
                val newSession = changedToCharging || startChanged
                val updated = current.copy(
                    status = next,
                    elapsedMinutes = c.elapsedMinutes ?: current.elapsedMinutes.takeUnless { newSession },
                    chargingSince = c.chargingSince ?: current.chargingSince.takeUnless { newSession },
                    power = c.power ?: current.power.takeUnless { newSession },
                    lastSyncAtMs = if (c.elapsedMinutes != null || newSession) System.currentTimeMillis() else current.lastSyncAtMs,
                )
                ChargeLiveRuntime.save(this, updated)
                app.chargeLiveTarget = updated
                return true
            }
        }
        return true
    }

    private fun stopAndClear() {
        handler.removeCallbacks(tickRunnable)
        runCatching { stopForeground(STOP_FOREGROUND_REMOVE) }
        runCatching { NotificationManagerCompat.from(this).cancel(LIVE_NOTIFICATION_ID) }
        stopSelf()
    }

    override fun onDestroy() {
        handler.removeCallbacks(tickRunnable)
        syncExecutor.shutdownNow()
        super.onDestroy()
    }

    companion object {
        const val ACTION_START_OR_UPDATE = "cn.edu.haust.campusassistant.CHARGE_LIVE_SVC_START"
        const val ACTION_REFRESH = "cn.edu.haust.campusassistant.CHARGE_LIVE_SVC_REFRESH"
        const val ACTION_STOP = "cn.edu.haust.campusassistant.CHARGE_LIVE_SVC_STOP"
        const val LIVE_NOTIFICATION_ID = 2_100_000_001
        const val DONE_ALERT_NOTIFICATION_ID = 2_100_000_002
        const val BACKEND_SYNC_INTERVAL_MS = 5L * 60L * 1000L

        /**
         * 构建常驻实况通知。
         *
         * Android 16 上用 `setRequestPromotedOngoing(true)` 走状态栏实况胶囊；
         * 低版本自动降级为普通进度通知（不写版本判断：系统不认识的方法在 API 36 才存在，
         * 由 :core:capability 选择进度样式与胶囊能力。
         */
        fun buildNotification(context: Context, target: ChargeLiveIsland.Target, nowMs: Long): Notification {
            ChargeNotifyChannels.ensureLiveChannel(context)
            // #06 / F-6：已充时长必须随时钟走（锚点 = lastSyncAtMs），不能只显示开启时刻的旧值。
            val liveElapsed = ChargeLiveIsland.elapsedAt(target, nowMs)
            val elapsed = if (ChargeCore.normalizeStatus(target.status) == "CHARGING") liveElapsed else null
            val charging = ChargeCore.normalizeStatus(target.status) == "CHARGING"
            val chip = ChargeLiveIsland.chip(target.status, elapsed)
            val progress = ChargeLiveIsland.notifyProgress(target, nowMs)
            val duration = ChargeCore.describeCharge(elapsed, nowMillis = nowMs)
            val subtitle = when {
                !charging -> "${ChargeCore.STATUS_LABELS[ChargeCore.normalizeStatus(target.status)] ?: "未知"} · 设备 ${target.stationId} · 实况盯口中"
                elapsed == null -> "正在充电 · 预计最多充 12 小时"
                duration.overtime -> "已充 ${duration.elapsed}（已超过 12 小时）"
                else -> "已充 ${duration.elapsed} · 预计最多剩 ${duration.remaining}"
            }
            val title = "${target.displayName.ifBlank { target.stationName }} · ${ChargeCore.pinLabel(target.connectorId)} 号口"
            val launch = context.packageManager.getLaunchIntentForPackage(context.packageName)
                ?: Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER).setPackage(context.packageName)
            launch.addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP)
            // #12：点击实况通知直达充电桩页（参考端 ChargeLiveIslandController.java:358）
            launch.putExtra(PushRuntime.EXTRA_ROUTE, cn.edu.haust.campusassistant.feature.study.PushSchedule.ROUTE_CHARGERS)
            val flags = PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            val contentIntent = PendingIntent.getActivity(context, LIVE_NOTIFICATION_ID, launch, flags)
            val stopIntent = PendingIntent.getBroadcast(
                context,
                LIVE_NOTIFICATION_ID + 1,
                Intent(context, ChargeLiveActionReceiver::class.java).setAction(ChargeLiveActionReceiver.ACTION_STOP),
                flags,
            )
            val refreshIntent = PendingIntent.getBroadcast(
                context,
                LIVE_NOTIFICATION_ID + 2,
                Intent(context, ChargeLiveActionReceiver::class.java).setAction(ChargeLiveActionReceiver.ACTION_REFRESH),
                flags,
            )
            val icon = Icon.createWithResource(context, R.drawable.ic_stat_kexiaomiao)
            val expanded = "$subtitle\n设备 " + target.stationId +
                (target.power?.let { " · 实时功率 " + it.toInt() + " W" } ?: "")
            val builder = Notification.Builder(context, ChargeNotifyChannels.CHANNEL_LIVE_ISLAND)
                .setSmallIcon(R.drawable.ic_stat_kexiaomiao)
                .setLargeIcon(Icon.createWithResource(context, R.mipmap.ic_launcher))
                .setColor(if (charging) 0xFFFF9500.toInt() else 0xFF34C759.toInt())
                .setContentTitle(title)
                .setContentText(subtitle)
                .setContentIntent(contentIntent)
                .setOngoing(true)
                .setOnlyAlertOnce(true)
                .setShowWhen(false)
                .setUsesChronometer(false)
                .setCategory(if (charging && elapsed != null) Notification.CATEGORY_PROGRESS else Notification.CATEGORY_STATUS)
                .addAction(Notification.Action.Builder(icon, "立即刷新", refreshIntent).build())
                .addAction(Notification.Action.Builder(icon, "关闭实况", stopIntent).build())
            val capabilities = (context.applicationContext as? Campus)?.capabilities
                ?: DeviceCapabilityManager(AndroidPlatformProbe(context))
            LiveNotification.applyStyle(
                builder, capabilities, progress.takeIf { charging && elapsed != null },
                expanded, chip, Icon.createWithResource(context, R.drawable.ic_live_dot),
            )
            XiaomiFocusIsland.attach(
                builder = builder,
                icon = icon,
                business = "kexiaomiao_charge",
                title = title,
                content = subtitle,
                chip = chip,
                progress = progress,
                accent = if (charging) "#FF9500" else "#34C759",
            )
            return builder.build()
        }
    }
}

/** 通知栏「立即刷新」「关闭实况」按钮。 */
class ChargeLiveActionReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        when (intent?.action) {
            ACTION_STOP -> ChargeLiveRuntime.stop(context)
            ACTION_REFRESH -> runCatching {
                context.startService(
                    Intent(context, ChargeLiveIslandService::class.java)
                        .setAction(ChargeLiveIslandService.ACTION_REFRESH),
                )
            }
        }
    }

    companion object {
        const val ACTION_STOP = "cn.edu.haust.campusassistant.CHARGE_LIVE_ACTION_STOP"
        const val ACTION_REFRESH = "cn.edu.haust.campusassistant.CHARGE_LIVE_ACTION_REFRESH"
    }
}
