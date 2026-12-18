package cn.edu.haust.campusassistant.ui.screen.home

import org.junit.Assert.assertEquals
import org.junit.Test

class FocusIdleCopyTest {
    @Test
    fun cachedCoursesWithoutWeekDoNotClaimTodayHasNoClasses() {
        val focus = focusIdleCopy(false, true, true, null, 0, hasOfficialWeek = false)
        assertEquals("当前教学周待同步", focus.title)
        assertEquals(FocusIdleAction.RETRY, focus.action)
        assertEquals("教学周待同步，可在全部课表中选择周次。",
            scheduleEmptyMessage(false, true, true, null, hasOfficialWeek = false))
    }
    @Test
    fun unboundAccountShowsLoginAction() {
        assertEquals(FocusIdleCopy("登录教务，查看今天的课", "课表、考试都会在登录后同步到这里。", FocusIdleAction.LOGIN),
            focusIdleCopy(refreshing = false, loggedIn = false, hasTable = false, courseError = null, groupCount = 0))
    }

    @Test
    fun verifyingAccountShowsNoActionEvenWhenOnlyWhitespaceIsPresent() {
        for (message in listOf("正在验证", " ")) {
            assertEquals(FocusIdleCopy("正在验证登录状态…", "课表、考试都会在登录后同步到这里。", FocusIdleAction.NONE),
                focusIdleCopy(false, false, false, null, 0, message))
        }
    }

    @Test
    fun fetchingTimetableHasPriorityOverAnOldError() {
        assertEquals(FocusIdleCopy("已登录，正在同步今日课表…", "课表与考试拉取完成后会立即展示在这里。", FocusIdleAction.NONE),
            focusIdleCopy(true, true, false, "上次读取失败", 2))
    }

    @Test
    fun missingTimetableOffersRetryWithTheServerOrDefaultMessage() {
        assertEquals(FocusIdleCopy("课表还没读到", "课表、考试都会在登录后同步到这里。", FocusIdleAction.RETRY),
            focusIdleCopy(false, true, false, "", 0))
        assertEquals(FocusIdleCopy("课表同步失败", "课表、考试都会在登录后同步到这里。", FocusIdleAction.RETRY),
            focusIdleCopy(false, true, false, "课表同步失败", 0))
    }

    @Test
    fun completedLessonsAndAnEmptyDayShowDistinctCopyAndNoAction() {
        assertEquals(FocusIdleCopy("今天的课都上完了", "好好休息，或者去自习室坐一会儿。", FocusIdleAction.NONE),
            focusIdleCopy(false, true, true, null, 3))
        assertEquals(FocusIdleCopy("今天没有课", "好好休息，或者去自习室坐一会儿。", FocusIdleAction.NONE),
            focusIdleCopy(false, true, true, null, 0))
    }
}
