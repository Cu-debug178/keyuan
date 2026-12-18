package cn.edu.haust.campusassistant.ui.screen.home

internal fun scheduleEmptyMessage(
    refreshing: Boolean, loggedIn: Boolean, hasTable: Boolean, error: String?, hasOfficialWeek: Boolean,
): String =
    when {
        refreshing && loggedIn && !hasTable -> "正在同步今日课表，请稍候…"
        !loggedIn -> "登录教务后显示今日课程。"
        hasTable && !hasOfficialWeek -> "教学周待同步，可在全部课表中选择周次。"
        hasTable -> "今天没有排课。"
        else -> error?.takeIf(String::isNotBlank) ?: "暂未读取到课表。"
    }
