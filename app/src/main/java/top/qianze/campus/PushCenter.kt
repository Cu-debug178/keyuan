package top.qianze.campus

import android.content.Context
import top.qianze.campus.core.datastore.PushPrefs
import top.qianze.campus.feature.study.BellSchedule
import top.qianze.campus.feature.study.PushSchedule
import top.qianze.campus.feature.study.PushSyncResult

/**
 * 推送排程调度门面 —— 对齐参考端 `App.tsx` 的 `syncPushSchedulesNow`：
 * 读当前课表/考试/学习通 → `PushSchedule.build` → `PushRuntime.sync`（真闹钟）。
 *
 * ## 数据来源
 * 全部来自本机已同步的 `StudyRepository` 状态；没有数据就不排（返回 0），
 * 绝不为了「看起来在工作」而编造课程/考试。
 */
object PushCenter {

    /** 与参考端 `NativePushStatus` 同形，供设置页展示。 */
    data class Status(
        val supported: Boolean = true,
        val notificationsEnabled: Boolean = false,
        val permissionGranted: Boolean = false,
        val exactAlarmAllowed: Boolean = false,
        val liveUpdatesAllowed: Boolean = false,
        val dndAccessGranted: Boolean = false,
        val ignoringBatteryOptimizations: Boolean = false,
        val hideFromRecents: Boolean = false,
        val liveSessionCount: Int = 0,
        val scheduledCount: Int = 0,
    )

    fun currentStatus(context: Context): Status {
        val app = context.applicationContext as? Campus
        val notif = app?.capabilities?.notifications()
        val live = app?.capabilities?.liveUpdates()
        return Status(
            supported = true,
            notificationsEnabled = androidx.core.app.NotificationManagerCompat
                .from(context).areNotificationsEnabled(),
            permissionGranted = notif?.available == true,
            exactAlarmAllowed = PushRuntime.exactAlarmAllowed(context),
            liveUpdatesAllowed = live?.available == true,
            dndAccessGranted = PushRuntime.dndAccessGranted(context),
            ignoringBatteryOptimizations = PushRuntime.ignoringBatteryOptimizations(context),
            hideFromRecents = PushRuntime.hideFromRecents(context),
            liveSessionCount = PushRuntime.liveSessionCount(context),
            scheduledCount = PushRuntime.scheduledCount(context),
        )
    }

    /**
     * 用当前课表 / 考试 / 学习通重建排程。返回参考端同形的
     * `{scheduled, exact, nextItem}`；`prefs.enabled=false` 时清空全部闹钟。
     *
     * @param anchorWeek  教学周锚点（`UserPreferences.weekAnchorWeek`）
     * @param anchorMonday 锚点周一 ISO 日期（`UserPreferences.weekAnchorMonday`）
     */
    fun sync(
        context: Context,
        prefs: PushPrefs,
        anchorWeek: Int = 0,
        anchorMonday: String = "",
    ): PushSyncResult {
        val app = context.applicationContext as? Campus
        if (!prefs.enabled) {
            PushRuntime.cancelAllStored(context, clearNotifications = false)
            return PushSyncResult(scheduled = 0, exact = PushRuntime.canUseExactAlarms(context), nextItem = null)
        }
        val study = app?.study?.state?.value
        val table = study?.courses?.takeIf { it.courses.isNotEmpty() }
        val currentWeek = if (table != null) {
            BellSchedule.computeCurrentWeek(anchorWeek, anchorMonday)
        } else {
            1
        }
        val exams = study?.exams?.exams.orEmpty()
        val chaoxing = study?.chaoxing
        val now = System.currentTimeMillis()
        val items = PushSchedule.build(table, currentWeek, exams, chaoxing, prefs, now)
        val liveSessions = PushSchedule.buildLiveSessions(table, currentWeek, prefs, now)
        val scheduled = PushRuntime.sync(context, items)
        val next = PushSchedule.earliest(items, liveSessions, prefs, now)
        return PushSyncResult(
            scheduled = scheduled,
            exact = PushRuntime.canUseExactAlarms(context),
            nextItem = next,
        )
    }

    /** 手动「测试通知午报」：没有真实通知数据时不发送，避免假成功。 */
    fun testNoticeDigest(context: Context): Int {
        val app = context.applicationContext as? Campus ?: return 0
        val notices = app.notices.state.value.items.take(5)
        if (notices.isEmpty()) return 0
        val body = notices.joinToString("；") { it.title }
        PushRuntime.showNotification(
            context = context,
            id = PushSchedule.stablePushId("notice-digest:${System.currentTimeMillis()}"),
            channel = PushRuntime.CHANNEL_DIGEST,
            title = "校园通知午报 · ${notices.size} 条新通知",
            body = body,
            route = PushSchedule.ROUTE_NOTICES,
        )
        return notices.size
    }

    /** 「测试实时活动」是否可用：复用能力层，不做假动画。 */
    fun livePreviewSupported(context: Context): Boolean {
        val app = context.applicationContext as? Campus ?: return false
        return app.capabilities.liveUpdates().available
    }
}
