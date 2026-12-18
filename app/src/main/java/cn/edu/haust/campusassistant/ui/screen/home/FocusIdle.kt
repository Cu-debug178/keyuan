package cn.edu.haust.campusassistant.ui.screen.home

/**
 * 首页焦点卡空闲态文案与按钮 —— 逐分支翻译参考端 `Home.tsx:1465-1496`。
 *
 * 六种主标题 + 三种副标题 + 两枚按钮（登录教务 / 重新读取）。
 * 抽成纯函数便于 JVM 直接断言每个分支，避免与参考端文案漂移。
 *
 * ```tsx
 * // Home.tsx:1467-1477
 * props.refreshing && props.loggedIn && !props.hasTable ? '已登录，正在同步今日课表…'
 *   : props.syncMessage && !props.loggedIn ? '正在验证登录状态…'
 *     : !props.loggedIn ? '登录教务，查看今天的课'
 *       : !props.hasTable ? props.courseError || '课表还没读到'
 *         : groups.length ? '今天的课都上完了'
 *           : '今天没有课'
 * // Home.tsx:1480-1484
 * props.refreshing && props.loggedIn && !props.hasTable ? '课表与考试拉取完成后会立即展示在这里。'
 *   : props.loggedIn && props.hasTable ? '好好休息，或者去自习室坐一会儿。'
 *     : '课表、考试都会在登录后同步到这里。'
 * // Home.tsx:1486-1494
 * !props.loggedIn && !props.syncMessage ? '登录教务'
 *   : props.loggedIn && !props.hasTable && !props.refreshing ? '重新读取'
 * ```
 */
enum class FocusIdleAction {
    /** 不显示按钮 */
    NONE,

    /** `.focus-btn`「登录教务」—— `Home.tsx:1487` */
    LOGIN,

    /** `.focus-btn`「重新读取」—— `Home.tsx:1491` */
    RETRY,
}

data class FocusIdleCopy(
    val title: String,
    val subtitle: String,
    val action: FocusIdleAction,
)

internal fun focusIdleCopy(
    refreshing: Boolean,
    loggedIn: Boolean,
    hasTable: Boolean,
    courseError: String?,
    groupCount: Int,
    syncMessage: String = "",
    hasOfficialWeek: Boolean = true,
): FocusIdleCopy {
    val syncing = refreshing && loggedIn && !hasTable
    val title = when {
        syncing -> "已登录，正在同步今日课表…"
        syncMessage.isNotEmpty() && !loggedIn -> "正在验证登录状态…"
        !loggedIn -> "登录教务，查看今天的课"
        !hasTable -> courseError?.takeIf { it.isNotEmpty() } ?: "课表还没读到"
        !hasOfficialWeek -> "当前教学周待同步"
        groupCount > 0 -> "今天的课都上完了"
        else -> "今天没有课"
    }
    val subtitle = when {
        syncing -> "课表与考试拉取完成后会立即展示在这里。"
        loggedIn && hasTable && !hasOfficialWeek -> "课表已读取，可在全部课表中选择周次。"
        loggedIn && hasTable -> "好好休息，或者去自习室坐一会儿。"
        else -> "课表、考试都会在登录后同步到这里。"
    }
    val action = when {
        !loggedIn && syncMessage.isEmpty() -> FocusIdleAction.LOGIN
        loggedIn && (!hasTable || !hasOfficialWeek) && !refreshing -> FocusIdleAction.RETRY
        else -> FocusIdleAction.NONE
    }
    return FocusIdleCopy(title, subtitle, action)
}
