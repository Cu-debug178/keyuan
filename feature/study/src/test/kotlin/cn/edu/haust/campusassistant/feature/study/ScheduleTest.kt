package cn.edu.haust.campusassistant.feature.study

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.LocalTime

class ScheduleTest {

    @Test
    fun todayExamUsesFirstValidStartTime() {
        val today = LocalDate.of(2026, 12, 17)
        val timeRange = "09：30—11:30"
        assertEquals(570, BellSchedule.examStartMinute(timeRange))
        assertEquals(690, BellSchedule.examEndMinute(timeRange))
        assertEquals(660, BellSchedule.examEndMinute("09:00-11:00"))
        assertEquals(null, BellSchedule.examEndMinute("09:00"))
        assertEquals(null, BellSchedule.examEndMinute("时间另行通知"))
        assertEquals(0, BellSchedule.daysUntilExam("2026-12-17", timeRange, today, LocalTime.of(9, 30)))
        assertEquals(-1, BellSchedule.daysUntilExam("2026-12-17", timeRange, today, LocalTime.of(9, 31)))
        assertEquals(0, BellSchedule.daysUntilExam("2026-12-17", "时间另行通知", today, LocalTime.NOON))
        assertEquals(1, BellSchedule.daysUntilExam("2026-12-18", timeRange, today, LocalTime.NOON))
    }

    @Test
    fun completedAndUnknownWeeksDoNotGenerateFutureClasses() {
        assertTrue(BellSchedule.weeksInclude("第１ ～ ８周", 8))
        assertFalse(BellSchedule.weeksInclude("第１ ～ ８周", 9))
        assertFalse(BellSchedule.weeksInclude("时间待定", 9))
        assertFalse(BellSchedule.weeksInclude("9-99周", 9))
        assertFalse(BellSchedule.weeksInclude("第8周（单）", 8))
        assertTrue(BellSchedule.weeksInclude("每周", 9))
        val table = CourseTableData(courses = listOf(course(
            name = "已结课",
            slots = listOf(CourseSlot("1-8周", 1, listOf(1, 2), "A101")),
        )))
        assertEquals(1, BellSchedule.sessionsForWeek(table, 8).size)
        assertTrue(BellSchedule.sessionsForWeek(table, 9).isEmpty())
    }

    private fun course(
        no: String = "1",
        name: String,
        teacher: String = "张老师",
        category: String = "专业必修",
        slots: List<CourseSlot>,
    ) = CourseItem(
        no = no,
        code = "C$no",
        name = name,
        teacher = teacher,
        weeks = "1-16周",
        category = category,
        slots = slots,
    )

    // ── S8：runs 拆段 ──────────────────────────────────────────────────────
    @Test
    fun runsSplitsDisconnectedPeriods() {
        assertEquals(listOf(1 to 1, 3 to 3), BellSchedule.runs(listOf(1, 3)))
        assertEquals(listOf(1 to 3), BellSchedule.runs(listOf(1, 2, 3)))
        assertEquals(listOf(1 to 2, 4 to 5, 8 to 8), BellSchedule.runs(listOf(5, 1, 2, 4, 5, 8)))
        assertEquals(listOf(2 to 4), BellSchedule.runs(listOf(3, 2, 4, 3)))
        assertTrue(BellSchedule.runs(emptyList()).isEmpty())
    }

    @Test
    fun sessionsForWeekSplitsDisconnectedSlotIntoTwoSessions() {
        val table = CourseTableData(
            courses = listOf(
                course(name = "高等数学", slots = listOf(CourseSlot("1-16周", 1, listOf(1, 3), "开元公教1-101"))),
            ),
        )
        val sessions = BellSchedule.sessionsForWeek(table, week = 5, dateForBell = LocalDate.of(2026, 12, 14))
        assertEquals(2, sessions.size)
        assertEquals(listOf("1|1|1", "1|1|3"), sessions.map { it.id })
        assertEquals(1 to 1, sessions[0].startPeriod to sessions[0].endPeriod)
        assertEquals(3 to 3, sessions[1].startPeriod to sessions[1].endPeriod)
    }

    // ── S3：冲突互记 / 分组 / 概览 ─────────────────────────────────────────
    @Test
    fun overlappingDifferentCoursesRecordConflictsMutually() {
        val table = CourseTableData(
            courses = listOf(
                course(
                    no = "1", name = "高等数学",
                    slots = listOf(CourseSlot("1-16周", 1, listOf(1, 2), "公教1-101")),
                ),
                course(
                    no = "2", name = "大学英语",
                    slots = listOf(CourseSlot("1-16周", 1, listOf(2, 3), "公教1-102")),
                ),
                // 同一门课不同时段：不算冲突
                course(
                    no = "1", name = "高等数学",
                    slots = listOf(CourseSlot("1-16周", 1, listOf(2, 3), "公教1-103")),
                ),
                // 不同天同时段：不算冲突
                course(
                    no = "3", name = "线性代数",
                    slots = listOf(CourseSlot("1-16周", 2, listOf(1, 2), "公教1-104")),
                ),
            ),
        )
        val sessions = BellSchedule.sessionsForWeek(table, week = 2, dateForBell = LocalDate.of(2026, 12, 14))
        val math1 = sessions.first { it.id == "1|1|1" }
        val english = sessions.first { it.id == "2|1|2" }
        assertTrue(english.id in math1.conflictIds)
        assertTrue(math1.id in english.conflictIds)
        // 同一门课的另一段（1|1|2）与英语重叠，但同名不算冲突 → 只和数学 1|1|1 冲突
        val math2 = sessions.first { it.id == "1|1|2" }
        assertEquals(listOf("2|1|2"), math2.conflictIds)
        // 不同天同时段不算冲突
        assertEquals(emptyList<String>(), sessions.first { it.id == "3|2|1" }.conflictIds)
        // 排序：按星期 → 开始节次 → 课名
        assertEquals(listOf(1, 2, 2), sessions.filter { it.weekday == 1 }.map { it.startPeriod })
        assertEquals(1, sessions.first { it.weekday == 2 }.startPeriod)
    }

    @Test
    fun conflictGroupsMergeOverlappingChainAndWeekSummaryCountsOnce() {
        val table = CourseTableData(
            courses = listOf(
                course(no = "1", name = "课程A", slots = listOf(CourseSlot("1-16周", 3, listOf(1, 2), "A"))),
                course(no = "2", name = "课程B", slots = listOf(CourseSlot("1-16周", 3, listOf(2, 3), "B"))),
                course(no = "3", name = "课程C", slots = listOf(CourseSlot("1-16周", 3, listOf(3, 4), "C"))),
                course(no = "4", name = "课程D", slots = listOf(CourseSlot("1-16周", 5, listOf(5, 6), "D"))),
                course(no = "5", name = "课程E", slots = listOf(CourseSlot("1-16周", 5, listOf(6, 7), "E"))),
            ),
        )
        val sessions = BellSchedule.sessionsForWeek(table, week = 1, dateForBell = LocalDate.of(2026, 12, 14))
        val groups = BellSchedule.conflictGroups(sessions)
        assertEquals(2, groups.size)
        // 参考端 conflictGroups：按「同一天且区间重叠」合并 → A(1-2)+B(2-3)+C(3-4) 链式并成一组
        // （group 用 `s.start <= g.end && g.start <= s.end` 判定；C 的 start=3 > 当前 g.end=3? 3<=3 成立，合并）
        val g0 = groups[0]
        assertEquals(3, g0.day)
        assertEquals(1, g0.start)
        assertEquals(4, g0.end)
        assertEquals(setOf("课程A", "课程B", "课程C"), g0.items.map { it.courseName }.toSet())
        assertEquals(2, groups.size)
        assertEquals(5, groups[1].day)
        assertEquals(5 to 7, groups[1].start to groups[1].end)

        // 注意：参考端 weekSummary 逐「冲突对」统计（`${day}|${min(start)}|${max(end)}`），
        // 因此链式重叠 A-B、B-C 会算 2 组，比 conflictGroups 合并后的 1 组多 —— 这是参考端原样语义。
        val summary = BellSchedule.weekSummary(sessions)
        assertEquals(5, summary.first)
        assertEquals(3, summary.second)
    }

    // ── S4：实验 / 实践入表 ────────────────────────────────────────────────
    @Test
    fun labsAndPracticeWithFixedPeriodsEnterWeekTable() {
        val table = CourseTableData(
            courses = listOf(
                course(no = "1", name = "大学物理", slots = listOf(CourseSlot("1-16周", 1, listOf(1, 2), "公教1-101"))),
            ),
            labs = listOf(
                mapOf(
                    "课程名称" to "大学物理",
                    "实验项目" to "示波器的使用",
                    "指导教师" to "李老师",
                    "实验地点" to "物理实验中心 201",
                    "周次" to "3-10周",
                    "星期" to "星期三",
                    "节次" to "5-6节",
                ),
            ),
            practice = listOf(
                mapOf(
                    "课程名称" to "金工实习",
                    "起止周" to "11-12周",
                    "指导教师" to "王老师",
                    "备注" to "集中实践",
                ),
            ),
        )
        val sessions = BellSchedule.sessionsForWeek(table, week = 4, dateForBell = LocalDate.of(2026, 12, 14))
        val lab = sessions.firstOrNull { it.kind == ResolvedSession.KIND_LAB }
        assertTrue(lab != null)
        assertEquals("lab|0|3|5", lab!!.id)
        assertEquals("大学物理 · 示波器的使用", lab.courseName)
        assertEquals(5 to 6, lab.startPeriod to lab.endPeriod)
        assertEquals("物理实验中心 201", lab.room)
        assertEquals("李老师", lab.teacher)
        assertEquals("大学物理", lab.labCourse)
        assertEquals("示波器的使用", lab.labProject)
        assertTrue(lab.isLab)

        // 实践无固定节次 → 不进周表，只进 extras 清单
        assertTrue(sessions.none { it.kind == ResolvedSession.KIND_PRACTICE })
        val extras = ScheduleExtras.build(table, 4)
        val practice = extras.firstOrNull { it.kind == ResolvedSession.KIND_PRACTICE }
        assertTrue(practice != null)
        assertFalse(practice!!.scheduled)
        assertFalse(practice.activeInWeek) // 11-12 周，第 4 周不在范围内
        val labExtra = extras.first { it.kind == ResolvedSession.KIND_LAB }
        assertTrue(labExtra.scheduled)
        assertEquals("11-12周", practice.weeks)
    }

    // ── S5 / S7：教学周上限 20 ─────────────────────────────────────────────
    @Test
    fun computeCurrentWeekCapsAt20AndWeekPrefIsBounded() {
        val today = LocalDate.of(2026, 12, 14) // 周一
        assertEquals(16, BellSchedule.computeCurrentWeek(16, "2026-12-14", today))
        assertEquals(17, BellSchedule.computeCurrentWeek(16, "2026-12-07", today))
        // 超过 20 周夹到 20
        assertEquals(20, BellSchedule.computeCurrentWeek(16, "2026-06-01", today))
        // 未设锚点 → 第 1 周
        assertEquals(1, BellSchedule.computeCurrentWeek(0, "", today))
    }

    // ── EamsParser：实验/实践表 + 第 N 教学周 ──────────────────────────────
    @Test
    fun eamsParsesLabsPracticeTablesAndCurrentWeek() {
        val html = """
            <html><body>
            <div>2026-2027学年 1 学期 个人课表 当前第 16 教学周</div>
            <table>
              <tr>
                <th>序号</th><th>课程名称</th><th>任课教师</th><th>学分</th>
                <th>总学时</th><th>理论</th><th>实验</th><th>起止周</th>
                <th>人数</th><th>课程类别</th><th>考核</th><th>周次</th><th>节次</th><th>地点</th>
              </tr>
              <tr>
                <td>1</td><td>高等数学</td><td>张教授</td><td>5.0</td>
                <td>80</td><td>80</td><td>0</td><td>1-16周</td>
                <td>100</td><td>公共基础</td><td>考试</td><td>1-16周</td><td>星期一[1-2节]</td><td>公教1-101</td>
              </tr>
            </table>
            <table>
              <tr><th>课程名称</th><th>实验项目</th><th>指导教师</th><th>实验地点</th><th>周次</th><th>星期</th><th>节次</th><th>实验批次</th></tr>
              <tr><td>大学物理</td><td>示波器的使用</td><td>李老师</td><td>实验楼201</td><td>3-10周</td><td>星期三</td><td>5-6节</td><td>1批</td></tr>
            </table>
            <table>
              <tr><th>课程名称</th><th>起止周</th><th>指导教师</th><th>备注</th></tr>
              <tr><td>金工实习</td><td>11-12周</td><td>王老师</td><td>集中实践</td></tr>
            </table>
            </body></html>
        """.trimIndent()
        val res = EamsParser.parseCourseTableHtml(html)
        assertTrue(res.recognized)
        assertEquals(16, res.currentWeek)
        assertEquals(1, res.courses.size)
        assertEquals(1, res.labs.size)
        assertEquals("示波器的使用", res.labs[0]["实验项目"])
        assertEquals(1, res.practice.size)
        assertEquals("金工实习", res.practice[0]["课程名称"])

        val table = CourseTableData(
            term = res.term,
            courses = res.courses,
            labs = res.labs,
            practice = res.practice,
            currentWeek = res.currentWeek,
        )
        assertTrue(table.hasTable)
        val sessions = BellSchedule.sessionsForWeek(table, 4, LocalDate.of(2026, 12, 14))
        assertTrue(sessions.any { it.id == "lab|0|3|5" && it.isLab })
    }

    // ── ScheduleExtras：无固定节次的实践清单 ──────────────────────────────
    @Test
    fun scheduleExtrasBuildParsesTimeTextAndWeekFilter() {
        val table = CourseTableData(
            practice = listOf(
                mapOf(
                    "课程名称" to "金工实习",
                    "起止周" to "11-12周",
                    "指导教师" to "王老师",
                    "备注" to "集中实践",
                ),
                mapOf(
                    "课程名称" to "电子工艺实习",
                    "实验时间" to "第 5 周 星期四 7-8节",
                    "实验地点" to "电工电子实验中心",
                ),
            ),
        )
        val extras = ScheduleExtras.build(table, week = 5)
        assertEquals(2, extras.size)
        assertEquals("金工实习", extras[0].title)
        assertFalse(extras[0].activeInWeek)
        assertFalse(extras[0].scheduled)
        val second = extras[1]
        assertEquals("电子工艺实习", second.title)
        // 合并时间文本里可解析出星期/节次 → 进入周表且本周生效
        assertTrue(second.scheduled)
        assertTrue(second.activeInWeek)
        val sessions = BellSchedule.sessionsForWeek(table, 5, LocalDate.of(2026, 12, 14))
        val s = sessions.firstOrNull { it.kind == ResolvedSession.KIND_PRACTICE }
        assertTrue(s != null)
        assertEquals(4, s!!.weekday)
        assertEquals(7 to 8, s.startPeriod to s.endPeriod)
        assertEquals("电工电子实验中心", s.room)
    }

    @Test
    fun parsePeriodNumbersAndWeekdayHandleChineseForms() {
        assertEquals(3, ScheduleExtras.parseWeekday("星期三"))
        assertEquals(7, ScheduleExtras.parseWeekday("周日"))
        assertEquals(1, ScheduleExtras.parseWeekday("周一"))
        assertEquals(listOf(1, 2, 3, 4), ScheduleExtras.parsePeriodNumbers("第1-4节"))
        assertEquals(listOf(3, 5), ScheduleExtras.parsePeriodNumbers("3，5"))
        assertEquals("1-16周", ScheduleExtras.extractInlineWeeks("周一 1-2节 (1-16周)"))
    }

    @Test
    fun tc13WeeksIncludePeriod12EamsParsePeriodsAndCrossWeekMondayAnchor() {
        assertTrue(BellSchedule.weeksInclude("第13周", 13))
        assertFalse(BellSchedule.weeksInclude("第13周", 12))
        assertTrue(BellSchedule.weeksInclude("1-15周(单)", 13))
        assertFalse(BellSchedule.weeksInclude("1-15周(单)", 14))
        assertTrue(BellSchedule.weeksInclude("1-15周 (单)", 13))
        assertFalse(BellSchedule.weeksInclude("1-15周 (单)", 14))
        assertTrue(BellSchedule.weeksInclude("双2-16", 10))
        assertFalse(BellSchedule.weeksInclude("双2-16", 9))
        assertTrue(BellSchedule.weeksInclude("双 2-16", 10))
        assertTrue(BellSchedule.weeksInclude("12，14、16", 14))
        assertFalse(BellSchedule.weeksInclude("12，14、16", 15))

        assertEquals("20:40" to "21:25", BellSchedule.periodTime(12, LocalDate.of(2026, 11, 26)))

        assertEquals(listOf(9, 10, 11, 12), EamsParser.parsePeriods("9 - 12"))
        assertEquals(listOf(9, 10, 11, 12), EamsParser.parsePeriods("9 至 12节"))
        assertEquals(listOf(10, 11, 12), EamsParser.parsePeriods("10-12节"))
        assertEquals(listOf(1, 2, 9, 10, 11), EamsParser.parsePeriods("1, 2, 9 - 11"))

        val sundayNight = LocalDate.of(2026, 11, 29)
        val mondayEarly = LocalDate.of(2026, 11, 30)
        val thursday = LocalDate.of(2026, 12, 3)
        assertEquals(LocalDate.of(2026, 11, 23), BellSchedule.mondayOf(sundayNight))
        assertEquals(14, BellSchedule.computeCurrentWeek(13, "2026-11-23", mondayEarly))
        assertEquals(14, BellSchedule.computeCurrentWeek(13, "2026-11-23", thursday))
        assertEquals(mondayEarly, BellSchedule.mondayForWeek(13, "2026-11-23", 14, mondayEarly))
    }

    @Test
    fun resolveCurrentWeekOrNullReturnsNullWithoutAnchorAndParsesMultiSourceHtml() {
        val today = LocalDate.of(2026, 12, 14)
        assertEquals(null, BellSchedule.resolveCurrentWeekOrNull(0, "", today))
        assertEquals(null, BellSchedule.resolveCurrentWeekOrNull(-1, "2026-12-14", today))
        assertEquals(null, BellSchedule.resolveCurrentWeekOrNull(12, "", today))
        assertEquals(null, BellSchedule.resolveCurrentWeekOrNull(12, "invalid", today))
        assertEquals(16, BellSchedule.resolveCurrentWeekOrNull(16, "2026-12-14", today))

        val domWeekHtml = """<html><body><div class="week-info" data-week="17">2026-2027学年 1 学期</div></body></html>"""
        assertEquals(17, EamsParser.extractPageInfo(domWeekHtml).currentWeek)

        val scriptWeekHtml = """<html><body><script>var currentWeek = 15;</script></body></html>"""
        assertEquals(15, EamsParser.extractPageInfo(scriptWeekHtml).currentWeek)

        val prefixWeekHtml = """<html><body><div>本周为第 14 周</div></body></html>"""
        assertEquals(14, EamsParser.extractPageInfo(prefixWeekHtml).currentWeek)
    }

    @Test
    fun `adapter helpers periodSection weekdayName openAtLabel and examsSorted`() {
        assertTrue(BellSchedule.periodSection(1, java.time.LocalDate.of(2026, 12, 1)) == "上午")
        assertTrue(BellSchedule.periodSection(10, java.time.LocalDate.of(2026, 12, 1)) == "晚上")
        // 原仓 periodSection 先 Math.round(p)-1 再夹到列表范围，越界返回末节时段。
        assertEquals("晚上", BellSchedule.periodSection(99))
        assertEquals("一", BellSchedule.weekdayName(1))
        assertEquals("日", BellSchedule.weekdayName(7))
        assertEquals("12月17日", BellSchedule.openAtLabel("2026-12-17"))
        assertEquals("bad", BellSchedule.openAtLabel("bad"))
        val early = ExamItem(name = "B", date = "2026-12-18", time = "09:00")
        val late = ExamItem(name = "A", date = "2026-12-18", time = "14:00")
        val next = ExamItem(name = "C", date = "2026-12-19", time = "08:00")
        assertEquals(listOf("B", "A", "C"), BellSchedule.examsSorted(listOf(next, late, early)).map { it.name })
    }


    @Test
    fun adapterWeekRangeMondayAndTaskIdentityMatchUpstream() {
        assertEquals(1 to 16, BellSchedule.weekRange("1-16周"))
        assertEquals(1 to 15, BellSchedule.weekRange("1-15单周"))
        assertEquals(2 to 16, BellSchedule.weekRange("[2-6],[8-16]"))
        assertEquals(13 to 13, BellSchedule.weekRange("第13周"))
        assertEquals(null, BellSchedule.weekRange("无"))
        assertEquals("2026-12-14", BellSchedule.localMondayString(java.time.LocalDate.of(2026, 12, 17)))
        assertEquals("2026-12-14", BellSchedule.localMondayString(java.time.LocalDate.of(2026, 12, 14)))
        val a = ChaoxingParser.taskIdentityKey("work", " 操作系统 ", "第三章", "https://mooc1-api.chaoxing.com/work/do?b=2&enc=abc&a=1&sign=xyz")
        val b = ChaoxingParser.taskIdentityKey("work", "操作系统", "不同标题", "https://mooc1-api.chaoxing.com/work/do?a=1&b=2&timestamp=5")
        assertEquals(a, b)
        assertEquals("work|操作系统|第三章", ChaoxingParser.taskIdentityKey("work", "操作系统", " 第三章 ", "").replace(" ", ""))
    }

}