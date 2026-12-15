package cn.edu.haust.campusassistant.feature.study

import java.time.*
import org.junit.Assert.*
import org.junit.Test
import cn.edu.haust.campusassistant.core.datastore.PushPrefs

class CourseTimelineTest {
    private val zone = ZoneId.of("Asia/Shanghai")
    private fun at(day: Int, h: Int, m: Int): Long =
        LocalDate.of(2026, 12, day).atTime(h, m).atZone(zone).toInstant().toEpochMilli()
    private val session = LiveCourseSessionItem("工程力学", "公教3-305", "08:00-09:40",
        at(15, 7, 45), at(15, 8, 0), at(15, 9, 40), "course-1",
        listOf(at(15, 8, 0) to at(15, 8, 45), at(15, 8, 55) to at(15, 9, 40)))

    @Test fun countdownBreakAndProgressHaveIndependentBoundaries() {
        assertNull(CourseTimeline.phase(session, at(15, 7, 44)))
        val before = CourseTimeline.phase(session, at(15, 7, 45))!!
        assertEquals(CourseTimeline.Stage.BEFORE_CLASS, before.stage)
        assertEquals(15, before.minutesLeft(at(15, 7, 45)))
        assertEquals(CourseTimeline.Stage.IN_CLASS, CourseTimeline.phase(session, session.startAt)?.stage)
        assertEquals(CourseTimeline.Stage.BREAK, CourseTimeline.phase(session, at(15, 8, 45))?.stage)
        assertEquals(0, CourseTimeline.phase(session, at(15, 8, 55))!!.progress(at(15, 8, 55)))
        assertNull(CourseTimeline.phase(session, session.endAt))
    }

    @Test fun quietLeadAndRestoreWindowsApplyOnlyWhileEnabled() {
        val prefs = PushPrefs(enabled = true, autoDnd = true, quietLeadMinutes = 5, quietDelayRestoreMinutes = 10)
        assertFalse(CourseTimeline.quiet(session, prefs, at(15, 7, 54)))
        assertTrue(CourseTimeline.quiet(session, prefs, at(15, 7, 55)))
        assertTrue(CourseTimeline.quiet(session, prefs, at(15, 9, 49)))
        assertFalse(CourseTimeline.quiet(session, prefs, at(15, 9, 50)))
        assertFalse(CourseTimeline.quiet(session, prefs.copy(enabled = false), at(15, 8, 10)))
        assertEquals(at(15, 9, 50), CourseTimeline.nextBoundary(listOf(session), prefs, at(15, 9, 41)))
    }

    @Test fun bedtimeUsesTomorrowInLocalTimeAndDoesNotReuseTheExpiredAlarm() {
        assertEquals(at(15, 22, 0), CourseTimeline.nextDaily("22:00", at(15, 20, 0), zone))
        assertEquals(at(16, 22, 0), CourseTimeline.nextDaily("22:00", at(15, 22, 0), zone))
        assertEquals(listOf(session), CourseTimeline.tomorrow(listOf(session, session), at(14, 22, 0), zone))
        assertEquals(emptyList<LiveCourseSessionItem>(), CourseTimeline.tomorrow(listOf(session), at(15, 22, 0), zone))
    }
}
