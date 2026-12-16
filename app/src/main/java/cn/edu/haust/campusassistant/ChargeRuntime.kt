package cn.edu.haust.campusassistant

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.core.app.NotificationManagerCompat
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import cn.edu.haust.campusassistant.core.capability.DeviceCapabilityManager
import cn.edu.haust.campusassistant.core.common.ChargeLiveIsland
import cn.edu.haust.campusassistant.core.common.ChargeTrack
import cn.edu.haust.campusassistant.core.network.ChargeBackend

/** 埋点队列的同步键值存储（SharedPreferences；`ChargeTrack.Storage` 要求同步读写）。 */
class PrefsTrackStorage(context: Context) : ChargeTrack.Storage {
    private val prefs = context.applicationContext.getSharedPreferences("charge_track", Context.MODE_PRIVATE)
    override fun get(key: String): String? = prefs.getString(key, null)
    override fun put(key: String, value: String) {
        prefs.edit().putString(key, value).apply()
    }

    override fun remove(key: String) {
        prefs.edit().remove(key).apply()
    }
}

/**
 * 充电灵动岛 / 后台轮询的本机状态（SharedPreferences）。
 *
 * 与参考站 `charge_stage3_prefs` 键名保持一致，便于对照排查。
 */
class ChargeLivePrefs(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    var backgroundPollEnabled: Boolean
        get() = prefs.getBoolean(KEY_BG_POLL_ENABLED, false)
        set(value) = prefs.edit().putBoolean(KEY_BG_POLL_ENABLED, value).apply()

    var lastPollAt: Long
        get() = prefs.getLong(KEY_LAST_POLL_AT, 0L)
        set(value) = prefs.edit().putLong(KEY_LAST_POLL_AT, value).apply()

    var lastPollDelivered: Int
        get() = prefs.getInt(KEY_LAST_POLL_DELIVERED, 0)
        set(value) = prefs.edit().putInt(KEY_LAST_POLL_DELIVERED, value).apply()

    var lastPollStatus: String
        get() = prefs.getString(KEY_LAST_POLL_STATUS, "").orEmpty()
        set(value) = prefs.edit().putString(KEY_LAST_POLL_STATUS, value).apply()

    companion object {
        const val PREFS_NAME = "charge_stage3_prefs"
        const val KEY_BG_POLL_ENABLED = "bg_poll_enabled"
        const val KEY_LAST_POLL_AT = "last_poll_at"
        const val KEY_LAST_POLL_DELIVERED = "last_poll_delivered"
        const val KEY_LAST_POLL_STATUS = "last_poll_status"
    }
}

/**
 * 灵动岛能力与系统状态收口 —— 业务层**不得**再写 `Build.VERSION` 判断。
 *
 * 版本判断只在 `:core:capability` 内部发生；本类只把能力结果翻译成
 * [ChargeLiveIsland.Status]（UI 与原生层共用同一份数据类）。
 */
class ChargeLiveController(private val app: Campus) {
    /** 供 Compose 观察的实时状态（`ChargerListScreen` 与「我的」页共用）。 */
    val statusFlow: StateFlow<ChargeLiveIsland.Status> =
        MutableStateFlow(ChargeLiveIsland.Status.UNSUPPORTED)

    private val caps: DeviceCapabilityManager
        get() = app.capabilities

    private val prefs: ChargeLivePrefs
        get() = app.chargeLivePrefs

    /** 刷新并发布当前状态。 */
    fun refreshStatus(): ChargeLiveIsland.Status {
        val next = status()
        (statusFlow as MutableStateFlow).value = next
        return next
    }

    /** 后台轮询「立即跑一次」（对应参考站 `runBackgroundPollNow`）。 */
    fun runBackgroundPollNow() {
        enqueueReminderOnce(app)
        refreshStatus()
    }

    /**
     * 启动充电灵动岛实况：保存目标并拉起前台服务（实际通知由服务刷新）。
     * 失败（例如未授予通知权限）返回 false。
     */
    fun start(input: ChargeLiveIsland.StartInput): Boolean {
        if (input.provider.isBlank() || input.stationId.isBlank() || input.connectorId.isBlank()) return false
        val target = ChargeLiveIsland.Target(
            provider = input.provider,
            stationName = input.stationName,
            displayName = input.displayName.ifBlank { input.stationName },
            stationId = input.stationId,
            connectorId = input.connectorId,
            status = input.status.ifBlank { "CHARGING" },
            elapsedMinutes = input.elapsedMinutes,
            chargingSince = input.chargingSince,
            power = input.power,
        )
        return ChargeLiveRuntime.start(app, target)
    }

    /** 关闭充电灵动岛实况并清理目标。 */
    fun stop() {
        ChargeLiveRuntime.stop(app)
        refreshStatus()
    }

    fun status(): ChargeLiveIsland.Status {
        val notifications = caps.notifications()
        val manager = NotificationManagerCompat.from(app)
        val enabled = manager.areNotificationsEnabled()
        val live = caps.liveUpdates()
        // 磁盘优先：进程重启后内存字段为 null，但前台服务仍按落盘目标在跑；
        // 通知栏「关闭实况」/服务自停后，下一次 refresh 也能立即反映为未开启。
        val target = ChargeLiveRuntime.loadTarget(app)
        app.chargeLiveTarget = target
        return ChargeLiveIsland.Status(
            supported = true,
            sdkInt = app.sdkInt(),
            supportsPromotedCapsule = caps.supportsPromotedCapsule(),
            notificationsEnabled = enabled,
            permissionGranted = notifications.available,
            promotedAllowed = live.available,
            backgroundPollEnabled = prefs.backgroundPollEnabled,
            lastPollAt = prefs.lastPollAt,
            lastPollDelivered = prefs.lastPollDelivered,
            lastPollStatus = prefs.lastPollStatus,
            liveActive = target != null,
            liveTarget = target,
        )
    }

    fun setBackgroundPoll(enabled: Boolean) {
        prefs.backgroundPollEnabled = enabled
        scheduleReminders(app, enabled)
    }

    fun recordPoll(atMs: Long, delivered: Int, status: String) {
        prefs.lastPollAt = atMs
        prefs.lastPollDelivered = delivered
        prefs.lastPollStatus = status
    }

    /** 当前 UI 层的健康状态摘要（给 `ChargerListScreen` 的引导弹窗）。 */
    fun statusForUi(): ChargeLiveIsland.Status = refreshStatus()

    /**
     * #07：请求系统通知权限（Android 13+ 走运行时弹窗；低版本/已授权直接 true）。
     * 调用后自动刷新并返回最新状态。
     */
    suspend fun requestPermissionAndRefresh(): ChargeLiveIsland.Status {
        runCatching { app.requestNotificationPermission() }
        return refreshStatus()
    }

    /** 打开系统通知设置（普通提醒与灵动岛都需要）。 */
    fun openNotificationSettings(): Boolean {
        val pkg = app.packageName
        val candidates = listOf(
            Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                .putExtra(Settings.EXTRA_APP_PACKAGE, pkg),
            Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", pkg, null)),
        )
        return openFirst(candidates)
    }

    /** 打开「实况通知 / 实时更新」设置（API 36 有独立页面时优先）。 */
    fun openPromotedSettings(): Boolean {
        val pkg = app.packageName
        val candidates = listOf(
            Intent(ACTION_PROMOTION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, pkg),
            Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                .putExtra(Settings.EXTRA_APP_PACKAGE, pkg),
            Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", pkg, null)),
        )
        return openFirst(candidates)
    }

    private fun openFirst(intents: List<Intent>): Boolean {
        for (intent in intents) {
            try {
                intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                app.startActivity(intent)
                return true
            } catch (_: Exception) {
            }
        }
        return false
    }

    companion object {
        /** `android.settings.APP_NOTIFICATION_PROMOTION_SETTINGS`（字符串直用，避免依赖 36 SDK 常量）。 */
        const val ACTION_PROMOTION_SETTINGS = "android.settings.APP_NOTIFICATION_PROMOTION_SETTINGS"
    }
}
