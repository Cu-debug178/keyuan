package cn.edu.haust.campusassistant.widget

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.LocalTime

class CampusWidgetStateTest {

    @Test
    fun emptyCacheReturnsSafeOfflineFallback() {
        val snap = CampusWidgetStateBuilder.build(
            stationsJson = null,
            coursesJson = null,
            today = LocalDate.of(2026, 12, 14),
            now = LocalTime.of(9, 0),
        )
        assertEquals("等待同步", snap.chargerHeadline)
        assertFalse(snap.hasFreePorts)
        assertEquals("尚未同步课表", snap.classTitle)
    }

    @Test
    fun aggregatesFreePortsAndFindsCurrentAndNextClass() {
        val stationsJson = """
            {"saved":1765680000000,"items":[
              {"stationId":"1","freePorts":4,"totalPorts":10},
              {"stationId":"2","freePorts":6,"totalPorts":12}
            ]}
        """.trimIndent()
        val coursesJson = """
            {"courses":[{
              "no":"1","code":"CS101","name":"数据结构与算法","teacher":"张教授","weeks":"1-16周","category":"专业",
              "slots":[
                {"weeks":"1-16周","weekday":1,"periods":[1,2],"room":"开元公教2-201"},
                {"weeks":"1-16周","weekday":1,"periods":[5,6],"room":"开元公教3-305"}
              ]
            }]}
        """.trimIndent()

        // 2026-12-14 是周一；08:30 正在上第 1-2 节
        val during = CampusWidgetStateBuilder.build(
            stationsJson = stationsJson,
            coursesJson = coursesJson,
            anchorWeek = 12,
            anchorMondayIso = "2026-12-14",
            today = LocalDate.of(2026, 12, 14),
            now = LocalTime.of(8, 30),
        )
        assertEquals("10 / 22 空闲", during.chargerHeadline)
        assertTrue(during.hasFreePorts)
        assertEquals("正在上课", during.classTag)
        assertEquals("数据结构与算法", during.classTitle)
        assertTrue(during.classMeta.contains("开元公教2-201"))

        // 11:00 下一节是下午第 5-6 节
        val between = CampusWidgetStateBuilder.build(
            stationsJson = stationsJson,
            coursesJson = coursesJson,
            anchorWeek = 12,
            anchorMondayIso = "2026-12-14",
            today = LocalDate.of(2026, 12, 14),
            now = LocalTime.of(11, 0),
        )
        assertEquals("下一节课", between.classTag)
        assertTrue(between.classMeta.contains("开元公教3-305"))

        // 21:00 今日课程已结束
        val ended = CampusWidgetStateBuilder.build(
            stationsJson = stationsJson,
            coursesJson = coursesJson,
            anchorWeek = 12,
            anchorMondayIso = "2026-12-14",
            today = LocalDate.of(2026, 12, 14),
            now = LocalTime.of(21, 0),
        )
        assertEquals("今日结束", ended.classTag)
    }

    @Test
    fun unknownWeekAnchorDoesNotDisplayFinishedWeek1Courses() {
        val finishedJson = """
            {"courses":[{
              "no":"1","code":"CS100","name":"已结课导论","teacher":"李老师","weeks":"1-8周","category":"专业",
              "slots":[{"weeks":"1-8周","weekday":1,"periods":[1,2],"room":"公教1-101"}]
            }]}
        """.trimIndent()
        val unknown = CampusWidgetStateBuilder.build(
            stationsJson = null,
            coursesJson = finishedJson,
            anchorWeek = 0,
            anchorMondayIso = "",
            today = LocalDate.of(2026, 12, 14),
            now = LocalTime.of(8, 30),
        )
        assertEquals("周次待同步", unknown.classTag)
        assertEquals("待同步当前教学周", unknown.classTitle)

        val week9 = CampusWidgetStateBuilder.build(
            stationsJson = null,
            coursesJson = finishedJson,
            anchorWeek = 9,
            anchorMondayIso = "2026-12-14",
            today = LocalDate.of(2026, 12, 14),
            now = LocalTime.of(8, 30),
        )
        assertEquals("第 9 周", week9.classTag)
        assertEquals("今天无课", week9.classTitle)
    }
}
