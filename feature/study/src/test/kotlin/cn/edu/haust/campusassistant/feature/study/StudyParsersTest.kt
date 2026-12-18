package cn.edu.haust.campusassistant.feature.study

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class StudyParsersTest {

    @Test
    fun officialTeachingWeekIgnoresWeekSelectorsAndCourseRanges() {
        val schedule = "<div class='week-list'>1 至 19 周</div><button data-week='4'>第 4 周</button>"
        assertEquals(0, EamsParser.extractPageInfo(schedule).currentWeek)
        assertEquals(16, EamsParser.extractPageInfo("$schedule<input name='currentWeek' value='16'>").currentWeek)
        assertEquals(17, EamsParser.extractPageInfo("$schedule 当前第 17 周").currentWeek)
    }

    @Test
    fun calendarOnlySuppliesTeachingWeekForAnUnambiguousDateInRange() {
        val weeks = listOf(
            ClassroomWeek("15", "2026-12-07", "2026-12-13"),
            ClassroomWeek("16", "2026-12-14", "2026-12-20"),
        )
        assertEquals(16, ClassroomParser.teachingWeekOn(weeks, LocalDate.parse("2026-12-20")))
        assertNull(ClassroomParser.teachingWeekOn(weeks, LocalDate.parse("2026-12-21")))
        val conflicting = weeks + ClassroomWeek("1", "2026-12-14", "2026-12-20")
        assertNull(ClassroomParser.teachingWeekOn(conflicting, LocalDate.parse("2026-12-14")))
    }

    @Test
    fun examsListKeepsPastAndSameDayExamsInDateOrder() {
        val today = LocalDate.parse("2026-12-18")
        val earlier = ExamItem(name = "已结束的考试", date = "2026-12-17", time = "08:00")
        val todayExam = ExamItem(name = "今天的考试", date = "2026-12-18", time = "08:00")
        val later = ExamItem(name = "明天的考试", date = "2026-12-19", time = "08:00")
        assertEquals(
            listOf(earlier to -1, todayExam to 0, later to 1),
            BellSchedule.examRows(listOf(later, todayExam, earlier), today),
        )
    }

    @Test
    fun eamsExtractsIdsAndSemester() {
        val html = """
            <html><body>
              <input id="semesterCalendar_target" value="182"/>
              <script>bg.form.addInput(form, "ids", "20240199");</script>
            </body></html>
        """.trimIndent()
        val info = EamsParser.extractPageInfo(html, "JSESSIONID=abc; semester.id=183")
        assertEquals("20240199", info.ids)
        assertEquals("183", info.semesterId)

        val fallback = EamsParser.extractPageInfo(html, "")
        assertEquals("182", fallback.semesterId)
    }

    @Test
    fun eamsParsesTheoryCourseTableAndContinuationRows() {
        val html = """
            <html><body>
            <div>2026-2027学年 1 学期 个人课表</div>
            <table>
              <tr>
                <th>序号</th><th>课程名称</th><th>任课教师</th><th>学分</th>
                <th>总学时</th><th>理论</th><th>实验</th><th>起止周</th>
                <th>人数</th><th>课程类别</th><th>考核</th><th>周次</th><th>节次</th><th>地点</th>
              </tr>
              <tr>
                <td>1</td><td>[CS101]数据结构与算法</td><td>张教授</td><td>4.0</td>
                <td>64</td><td>48</td><td>16</td><td>1-16周</td>
                <td>90</td><td>专业必修</td><td>考试</td><td>1-16周</td><td>星期一[1-2节]</td><td>开元公教2-201</td>
              </tr>
              <tr>
                <td>1-15单周</td><td>星期三[3-4节]</td><td>开元公教3-305</td>
              </tr>
            </table>
            </body></html>
        """.trimIndent()
        val res = EamsParser.parseCourseTableHtml(html)
        assertFalse(res.loginRequired)
        assertTrue(res.recognized)
        assertEquals("2026-2027学年1学期", res.term)
        assertEquals(1, res.courses.size)
        val c = res.courses[0]
        assertEquals("CS101", c.code)
        assertEquals("数据结构与算法", c.name)
        assertEquals("张教授", c.teacher)
        assertEquals(2, c.slots.size)
        assertEquals(1, c.slots[0].weekday)
        assertEquals(listOf(1, 2), c.slots[0].periods)
        assertEquals("开元公教2-201", c.slots[0].room)
        assertEquals(3, c.slots[1].weekday)
        assertEquals("1-15单周", c.slots[1].weeks)
        assertEquals("开元公教3-305", c.slots[1].room)
    }

    @Test
    fun eamsParsesExamTableAndDetectsLoginWall() {
        val html = """
            <html><body>
            <div>2026-2027学年1学期</div>
            <table>
              <tr><th>考试批次</th><th>课程序号</th><th>课程名称</th><th>考试类别</th><th>考试日期</th><th>考试安排</th><th>考试地点</th><th>考场座位号</th><th>考试情况</th><th>其它说明</th></tr>
              <tr><td>期末</td><td>CS101</td><td>数据结构与算法</td><td>闭卷</td><td>2026-12-20</td><td>09:00-11:00</td><td>开元公教3-305</td><td>18</td><td>正常</td><td></td></tr>
            </table>
            </body></html>
        """.trimIndent()
        val res = EamsParser.parseExamTableHtml(html)
        assertTrue(res.recognized)
        assertFalse(res.loginRequired)
        assertEquals(1, res.exams.size)
        assertEquals("数据结构与算法", res.exams[0].name)
        assertEquals("开元公教3-305", res.exams[0].room)
        assertEquals(6, BellSchedule.daysUntilExam("2026-12-20", LocalDate.of(2026, 12, 14)))

        val loginHtml = """<html><body><form><input type="password"/>请先登录统一身份认证</form></body></html>"""
        assertTrue(EamsParser.parseCourseTableHtml(loginHtml).loginRequired)
    }

    @Test
    fun bellScheduleHandlesSummerWinterAndWeekRanges() {
        assertEquals("summer", BellSchedule.forDate(LocalDate.of(2026, 6, 15)).key)
        assertEquals("14:30" to "15:15", BellSchedule.periodTime(5, LocalDate.of(2026, 6, 15)))
        assertEquals("winter", BellSchedule.forDate(LocalDate.of(2026, 12, 14)).key)
        assertEquals("14:00" to "14:45", BellSchedule.periodTime(5, LocalDate.of(2026, 12, 14)))

        assertTrue(BellSchedule.weeksInclude("1-15单周", 3))
        assertFalse(BellSchedule.weeksInclude("1-15单周", 4))
        assertTrue(BellSchedule.weeksInclude("2-16双周", 8))
        assertTrue(BellSchedule.weeksInclude("1-4,7-9周", 8))
        assertFalse(BellSchedule.weeksInclude("1-4,7-9周", 5))
    }

    @Test
    fun classroomParserMergesSlotsSortsBuildingsAndDescribesRuns() {
        val sorted = ClassroomParser.sortBuildings(listOf("实验楼A", "公教10", "工科2号楼", "公教2", "文科1号楼"))
        assertEquals(listOf("公教2", "公教10", "工科2号楼", "文科1号楼", "实验楼A"), sorted)

        assertEquals(FloorGroup(3, "3 楼"), ClassroomParser.extractFloor("公教1-305"))
        assertEquals(FloorGroup(0, "地下层"), ClassroomParser.extractFloor("B102"))
        assertEquals("305", ClassroomParser.compactClassroomName("开元公教1号楼", "开元公教1-305多媒体*"))

        val r1 = RawClassroomRecord("公教1号楼", "公教1-305", "开元校区", "多媒体", 120)
        val merged = ClassroomParser.mergeDaySlots(listOf(listOf(r1), listOf(r1), emptyList(), emptyList(), emptyList()))
        assertEquals(1, merged.size)
        assertEquals(listOf(true, true, false, false, false), merged[0].freeSlots)
        val run = ClassroomParser.describeFreeRun(merged[0].freeSlots, 0)
        assertEquals(2, run.spanCount)
        assertTrue(run.label.contains("1–4"))

        // TC-09：六个时刻默认节次、findWeekForDate、normalizeApiDate、多教室自然排序与 5 槽向量
        assertEquals(0, ClassroomParser.getDefaultSlotIndex(java.time.LocalTime.of(8, 30)))
        assertEquals(1, ClassroomParser.getDefaultSlotIndex(java.time.LocalTime.of(10, 20)))
        assertEquals(2, ClassroomParser.getDefaultSlotIndex(java.time.LocalTime.of(14, 15)))
        assertEquals(3, ClassroomParser.getDefaultSlotIndex(java.time.LocalTime.of(16, 10)))
        assertEquals(4, ClassroomParser.getDefaultSlotIndex(java.time.LocalTime.of(19, 5)))
        assertEquals(0, ClassroomParser.getDefaultSlotIndex(java.time.LocalTime.of(21, 0)))

        val weeks = listOf(
            ClassroomWeek("14", "2026-12-07", "2026-12-13"),
            ClassroomWeek("15", "2026-12-14", "2026-12-20"),
        )
        val hit = ClassroomParser.findWeekForDate(weeks, "2026-12-09")!!
        assertEquals("14", hit.first.weekOfSemester)
        assertEquals(3, hit.second)
        assertEquals("14", ClassroomParser.findWeekForDate(weeks, "2026-12-28")!!.first.weekOfSemester)
        assertEquals(null, ClassroomParser.findWeekForDate(emptyList(), "2026-12-09"))

        val ts20261207 = java.time.LocalDate.of(2026, 12, 7)
            .atStartOfDay(java.time.ZoneId.of("Asia/Shanghai")).toInstant().toEpochMilli()
        assertEquals("2026-12-07", ClassroomParser.normalizeApiDate((ts20261207 / 1000L).toString()))
        assertEquals("2026-12-07", ClassroomParser.normalizeApiDate(ts20261207.toString()))
        assertEquals("2026-12-09", ClassroomParser.normalizeApiDate("2026-12-09T00:00:00Z"))
        assertEquals("", ClassroomParser.normalizeApiDate("  "))

        val multi = ClassroomParser.mergeDaySlots(
            listOf(
                listOf(RawClassroomRecord("公教1", "1-201", "开元校区", "多媒体", 120)),
                listOf(
                    RawClassroomRecord("公教1", "1-201", "开元校区", "多媒体", 120),
                    RawClassroomRecord("公教1", "1-101", "开元校区", "普通", 60),
                ),
                listOf(RawClassroomRecord("公教1", "1-201", "开元校区", "多媒体", 120)),
                emptyList(),
                listOf(RawClassroomRecord("公教1", "1-101", "开元校区", "普通", 60)),
            ),
            fallbackCampus = "开元校区",
            fallbackBuilding = "公教1",
        )
        assertEquals(2, multi.size)
        assertEquals("1-101", multi[0].classroom)
        assertEquals(listOf(false, true, false, false, true), multi[0].freeSlots)
        assertEquals("1-201", multi[1].classroom)
        assertEquals(listOf(true, true, true, false, false), multi[1].freeSlots)
    }

    @Test
    fun chaoxingParserBuildsTodosAndFiltersIgnoredAndExpired() {
        val workHtml = """
            <html><body>
            <ul class="nav">
              <li data="/work/doHomeWorkNew?courseId=100&workId=200&clazzId=300">
                <div role="option">
                  <p>第三次实验报告</p>
                  <span class="status">未交</span>
                  <span>操作系统</span>
                  <div class="fr">剩余5小时30分</div>
                </div>
              </li>
              <li data="/work/doHomeWorkNew?courseId=101&workId=201&clazzId=301">
                <div role="option">
                  <p>已截止作业</p>
                  <span class="status">已过期</span>
                  <span>编译原理</span>
                  <div class="fr">已过期</div>
                </div>
              </li>
            </ul>
            </body></html>
        """.trimIndent()
        val parsed = ChaoxingParser.parseWorkListHtml(workHtml)
        assertTrue(parsed.recognized)
        assertFalse(parsed.loginRequired)
        assertEquals(2, parsed.items.size)
        assertEquals(330, ChaoxingParser.parseLeftTimeMinutes("剩余5小时30分"))

        val todos = ChaoxingParser.buildTodos(parsed.items, emptyList())
        assertEquals(1, todos.size)
        assertEquals("第三次实验报告", todos[0].title)
        assertTrue(todos[0].urgent)

        val filtered = ChaoxingParser.buildTodos(parsed.items, emptyList(), setOf("操作系统"))
        assertTrue(filtered.isEmpty())

        val coursesJson = """
            {"channelList":[{"cataid":"100000002","content":{"cpi":"99","clazz":{"data":[{"id":"300"}]},"course":{"data":[{"id":"100","name":"操作系统","teacherfactor":"李老师"}]}}}]}
        """.trimIndent()
        val courses = ChaoxingParser.parseCourseListJson(coursesJson)
        assertEquals(1, courses.size)
        assertEquals("操作系统", courses[0].courseName)
    }
}
