package cn.edu.haust.campusassistant

import android.content.Context
import cn.edu.haust.campusassistant.core.capability.XiaomiFocusIsland
import cn.edu.haust.campusassistant.core.datastore.PushPrefs
import cn.edu.haust.campusassistant.feature.study.BellSchedule
import cn.edu.haust.campusassistant.feature.study.PushSchedule
import cn.edu.haust.campusassistant.feature.study.PushSyncResult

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
        val sdkInt: Int = 0,
        /** API 36+ 才展示「超级岛 / 实时更新权限」行。 */
        val supportsPromotedCapsule: Boolean = false,
        /** 旧款小米 HyperOS 焦点通知兼容说明行。 */
        val xiaomiFocusLegacyNote: Boolean = false,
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
            sdkInt = app?.sdkInt() ?: 0,
            supportsPromotedCapsule = app?.capabilities?.supportsPromotedCapsule() == true,
            xiaomiFocusLegacyNote = XiaomiFocusIsland.isCompatibleDevice(),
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
            CoursePushRuntime.sync(context, prefs, emptyList())
            CampusDailyPush.cancel(context)
            return PushSyncResult(scheduled = 0, exact = PushRuntime.canUseExactAlarms(context), nextItem = null)
        }
        val study = app?.study?.state?.value
        val table = study?.courses?.takeIf { it.courses.isNotEmpty() }
        val currentWeek = if (table != null) {
            BellSchedule.resolveCurrentWeekOrNull(anchorWeek, anchorMonday) ?: 0
        } else {
            0
        }
        val exams = study?.exams?.exams.orEmpty()
        val chaoxing = study?.chaoxing
        val now = System.currentTimeMillis()
        val items = PushSchedule.build(table, currentWeek, exams, chaoxing, prefs, now)
        val liveSessions = PushSchedule.buildLiveSessions(table, currentWeek, prefs, now)
        val ordinary = PushRuntime.sync(context, items)
        CoursePushRuntime.sync(context, prefs, liveSessions)
        val scheduled = ordinary + CoursePushRuntime.countLive(context) + CoursePushRuntime.countDaily(context)
        val next = PushSchedule.earliest(items, liveSessions, prefs, now)
        return PushSyncResult(
            scheduled = scheduled,
            exact = PushRuntime.canUseExactAlarms(context),
            nextItem = next,
        )
    }

    /** Fetch and show a one-off digest without consuming the scheduled deduplication state. */
    suspend fun testNoticeDigest(context: Context): Int = CampusDailyPush.sendDigest(context, manual = true)

}
