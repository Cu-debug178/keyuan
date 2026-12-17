package cn.edu.haust.campusassistant

import cn.edu.haust.campusassistant.core.datastore.PushPrefs
import cn.edu.haust.campusassistant.feature.study.LiveCourseSessionItem
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CoursePushRuntimeTest {
    private fun session(start: Long, end: Long) = LiveCourseSessionItem(
        name = "高数", room = "公教1-101", timeText = "08:00–09:40",
        remindAt = start - 60_000L, startAt = start, endAt = end, muteKey = "k",
        segments = listOf(start to end),
    )

    @Test
    fun screenHealOnlyRunsWhenLiveOrQuietIsActive() {
        val now = 1_000_000L
        val prefs = PushPrefs(enabled = true, course = true, liveCourse = true, autoDnd = false)
        assertFalse(CoursePushRuntime.shouldHealOnScreen(prefs, emptyList(), now))
        assertTrue(CoursePushRuntime.shouldHealOnScreen(prefs, listOf(session(now - 10_000L, now + 30_000L)), now))
        // finished session and autoDnd disabled -> no heal
        assertFalse(CoursePushRuntime.shouldHealOnScreen(prefs, listOf(session(now - 60_000L, now - 10_000L)), now))
        // disabled feature suppresses even active sessions
        assertFalse(CoursePushRuntime.shouldHealOnScreen(prefs.copy(enabled = false), listOf(session(now, now + 30_000L)), now))
    }
}