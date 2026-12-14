package top.qianze.campus

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.core.app.NotificationManagerCompat
import top.qianze.campus.core.capability.DeviceCapabilityManager
import top.qianze.campus.core.common.ChargeLiveIsland
import top.qianze.campus.core.common.ChargeTrack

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
    private val caps: DeviceCapabilityManager
        get() = app.capabilities

    private val prefs: ChargeLivePrefs
        get() = app.chargeLivePrefs

    fun status(): ChargeLiveIsland.Status {
        val notifications = caps.notifications()
        val manager = NotificationManagerCompat.from(app)
        val enabled = manager.areNotificationsEnabled()
        val live = caps.liveUpdates()
        return ChargeLiveIsland.Status(
            supported = true,
            // 由能力层注入 API level，UI 层只比较数值（契约 §10 允许的形态）
            sdkInt = app.sdkInt(),
            notificationsEnabled = enabled,
            permissionGranted = notifications.available,
            promotedAllowed = live.available,
            backgroundPollEnabled = prefs.backgroundPollEnabled,
            lastPollAt = prefs.lastPollAt,
            lastPollDelivered = prefs.lastPollDelivered,
            lastPollStatus = prefs.lastPollStatus,
            liveActive = app.chargeLiveTarget != null,
            liveTarget = app.chargeLiveTarget,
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
