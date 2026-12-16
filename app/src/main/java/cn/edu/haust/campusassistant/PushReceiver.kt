package cn.edu.haust.campusassistant

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

/** ActionManager 闹钟触发 → 投递通知（对应参考端 `NativePushReceiver`）。 */
class PushReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context?, intent: Intent?) {
        if (context == null || intent == null) return
        if (intent.action != PushRuntime.ACTION_FIRE_PUSH) return
        val title = intent.getStringExtra(PushRuntime.EXTRA_TITLE).orEmpty()
        if (title.isBlank()) return
        val id = intent.getIntExtra(PushRuntime.EXTRA_ID, 0)
        PushRuntime.showNotification(
            context = context,
            id = if (id > 0) id else (System.currentTimeMillis() and 0x7fffffff).toInt(),
            channel = intent.getStringExtra(PushRuntime.EXTRA_CHANNEL).orEmpty(),
            title = title,
            body = intent.getStringExtra(PushRuntime.EXTRA_BODY).orEmpty(),
            route = intent.getStringExtra(PushRuntime.EXTRA_ROUTE).orEmpty(),
        )
    }
}

/** 开机 / 换时区 / 应用更新 / 精确闹钟授权变化后重建排程（对应 `NativePushBootReceiver`）。 */
class PushBootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context?, intent: Intent?) {
        if (context == null) return
        val action = intent?.action ?: return
        if (action !in ALLOWED_ACTIONS) return
        // Course and account state is credential protected. BOOT_COMPLETED runs after unlock.
        if (!context.getSystemService(android.os.UserManager::class.java).isUserUnlocked) return
        runCatching { PushRuntime.rescheduleFromStorage(context) }
        runCatching { CoursePushRuntime.restore(context) }
    }

    private companion object {
        val ALLOWED_ACTIONS = setOf(
            Intent.ACTION_BOOT_COMPLETED,
            Intent.ACTION_LOCKED_BOOT_COMPLETED,
            Intent.ACTION_MY_PACKAGE_REPLACED,
            Intent.ACTION_DATE_CHANGED,
            Intent.ACTION_TIME_CHANGED,
            Intent.ACTION_TIMEZONE_CHANGED,
            "android.app.action.SCHEDULE_EXACT_ALARM_PERMISSION_STATE_CHANGED",
        )
    }
}
