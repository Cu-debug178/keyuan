package cn.edu.haust.campusassistant.feature.study

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import cn.edu.haust.campusassistant.core.datastore.PushPrefs
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId

/**
 * 推送排程纯逻辑回归 —— 对照参考端 `native-push.ts` 的
 * `buildNativePushSchedules` / `buildLiveCourseSessions` / `stablePushId` / `formatNextTrigger`。
 *
 * 覆盖用户可见的排程行为：
 * - 总开关关闭 → 不排任何提醒；
 * - 上课提醒在「实时活动开启」时不重复排（由 LiveCourse 统一管理）；
 * - 考试 24h / 1h 提醒；学习通作业 24h / 2h 提醒；过期与已完成跳过；
 * - 早报文案含今日课数/首节课/近期考试；
 * - 最多 120 条；`stablePushId` 稳定且为正。
 */
class PushScheduleTest {

    private val zone = ZoneId.systemDefault()

    private fun ms(date: LocalDate, h: Int, m: Int = 0): Long =
        LocalDateTime.of(date, LocalTime.of(h, m)).atZone(zone).toInstant().toEpochMilli()

    /** 构造一张「本周一 08:00 起、每周一第 1-2 节」的课表。 */
    private fun tableWithMondayCourse(): CourseTableData = CourseTableData(
        term = "2026-2027学年1学期",
        courses = listOf(
            CourseItem(
                no = "1",
                code = "CS101",
                name = "数据结构",
                teacher = "张教授",
                weeks = "1-16周",
                slots = listOf(CourseSlot(weeks = "1-16周", weekday = 1, periods = listOf(1, 2), room = "公教1-203")),
            ),
        ),
        fetchedAt = 1L,
    )

    @Test
    fun `disabled prefs produce no schedules and no live sessions`() {
        val now = ms(LocalDate.of(2026, 12, 14), 7) // 周一
        val prefs = PushPrefs(enabled = false)
        val items = PushSchedule.build(tableWithMondayCourse(), 16, emptyList(), null, prefs, now)
        assertTrue(items.isEmpty())
        assertTrue(PushSchedule.buildLiveSessions(tableWithMondayCourse(), 16, prefs, now).isEmpty())
    }

    @Test
    fun `liveCourse suppresses duplicate standard course reminders`() {
        // 2026-12-14 是周一；第 16 周
        val now = ms(LocalDate.of(2026, 12, 14), 7)
        val prefs = PushPrefs(enabled = true, course = true, liveCourse = true, digest = false, exam = false, chaoxing = false)
        val items = PushSchedule.build(tableWithMondayCourse(), 16, emptyList(), null, prefs, now)
        assertTrue("开启实时活动时不应再排普通上课提醒", items.none { it.channel == PushSchedule.CHANNEL_COURSE })

        val standard = prefs.copy(liveCourse = false)
        val standardItems = PushSchedule.build(tableWithMondayCourse(), 16, emptyList(), null, standard, now)
        val course = standardItems.firstOrNull { it.channel == PushSchedule.CHANNEL_COURSE }
        assertTrue("关闭实时活动时应排普通上课提醒", course != null)
        assertEquals("即将上课 · 数据结构", course!!.title)
        assertEquals(ms(LocalDate.of(2026, 12, 14), 8) - 15 * 60_000L, course.triggerAt)
        assertTrue(course.body.contains("08:00 开课（第 1-2 节） · 公教1-203"))
    }

    @Test
    fun `digest includes today's class count and first course`() {
        val now = ms(LocalDate.of(2026, 12, 14), 6)
        val prefs = PushPrefs(enabled = true, course = false, liveCourse = true, digest = true, digestTime = "07:30", exam = false, chaoxing = false)
        val items = PushSchedule.build(tableWithMondayCourse(), 16, emptyList(), null, prefs, now)
        val today = items.firstOrNull { it.channel == PushSchedule.CHANNEL_DIGEST }
        assertTrue(today != null)
        assertEquals("科小喵早报 · 第 16 周", today!!.title)
        assertTrue(today.body.contains("今日 1 节课，首节 08:00 数据结构（公教1-203）"))
    }

    @Test
    fun `exam milestones 24h and 1h are scheduled and finished ones skipped`() {
        val now = LocalDateTime.of(2026, 12, 14, 8, 0).atZone(zone).toInstant().toEpochMilli()
        val exam = ExamItem(
            name = "高等数学",
            date = "2026-12-16",
            time = "09:00",
            room = "公教2-101",
            seat = "12",
        )
        val prefs = PushPrefs(enabled = true, course = false, digest = false, exam = true, chaoxing = false)
        val items = PushSchedule.build(null, 16, listOf(exam), null, prefs, now)
        val examItems = items.filter { it.channel == PushSchedule.CHANNEL_EXAM }
        assertEquals(2, examItems.size)
        assertTrue(examItems.any { it.title == "考试提醒 · 高等数学" && it.body.startsWith("明天即将开考") })
        assertTrue(examItems.any { it.body.startsWith("1 小时后开考") })
        assertTrue(examItems.all { it.body.contains("公教2-101 12座") })
    }

    @Test
    fun `chaoxing uncommitted work gets 24h and 2h reminders while expired skipped`() {
        val now = LocalDateTime.of(2026, 12, 14, 8, 0).atZone(zone).toInstant().toEpochMilli()
        val work = ChaoxingWork(
            title = "第5章作业",
            courseId = "c1",
            workId = "w1",
            clazzId = "cl1",
            url = "",
            status = "未交",
            uncommitted = true,
            expired = false,
            course = "大学英语",
            leftTime = "剩余3天",
        )
        val expiredWork = work.copy(title = "旧作业", expired = true, leftTime = "已截止")
        val dash = ChaoxingDashboardData(loggedIn = true, works = listOf(work, expiredWork), fetchedAt = now)
        val prefs = PushPrefs(enabled = true, course = false, digest = false, exam = false, chaoxing = true)
        val items = PushSchedule.build(null, 16, emptyList(), dash, prefs, now)
        val workItems = items.filter { it.title.startsWith("作业即将截止") }
        assertEquals(2, workItems.size)
        assertEquals("作业即将截止 · 第5章作业", workItems[0].title)
        assertTrue(workItems.all { it.body.startsWith("大学英语 · ") })
        assertTrue(items.none { it.title.contains("旧作业") })
    }

    @Test
    fun `schedules are sorted ascending and capped at 120`() {
        val now = ms(LocalDate.of(2026, 12, 14), 0)
        val exams = (1..80).map { i ->
            ExamItem(
                name = "考试$i",
                date = "2026-12-${(15 + (i % 10)).toString().padStart(2, '0')}",
                time = "09:00",
            )
        }
        val prefs = PushPrefs(enabled = true, course = false, digest = false, exam = true, chaoxing = false)
        val items = PushSchedule.build(tableWithMondayCourse(), 16, exams, null, prefs, now)
        assertTrue(items.size <= 120)
        assertEquals(items.map { it.triggerAt }.sorted(), items.map { it.triggerAt })
        assertTrue(items.isNotEmpty())
    }

    @Test
    fun `stable push id is deterministic and positive`() {
        val a = PushSchedule.stablePushId("course:2026-12-14:1:数据结构")
        val b = PushSchedule.stablePushId("course:2026-12-14:1:数据结构")
        val c = PushSchedule.stablePushId("course:2026-12-15:1:数据结构")
        assertEquals(a, b)
        assertNotEquals(a, c)
        assertTrue(a > 0)
        assertTrue(a < 2_000_000_000)
    }

    @Test
    fun `format next trigger distinguishes today tomorrow and later`() {
        val now = ms(LocalDate.of(2026, 12, 14), 10)
        assertEquals("今天 15:30", PushSchedule.formatNextTrigger(ms(LocalDate.of(2026, 12, 14), 15, 30), now))
        assertEquals("明天 07:00", PushSchedule.formatNextTrigger(ms(LocalDate.of(2026, 12, 15), 7), now))
        assertEquals("12月20日 09:05", PushSchedule.formatNextTrigger(ms(LocalDate.of(2026, 12, 20), 9, 5), now))
    }

    @Test
    fun `live sessions merge adjacent periods of same course and keep next future session`() {
        val now = ms(LocalDate.of(2026, 12, 14), 7)
        val prefs = PushPrefs(enabled = true, course = true, liveCourse = true, autoDnd = false, bedtime = false)
        val table = CourseTableData(
            courses = listOf(
                CourseItem(
                    no = "1", code = "CS101", name = "数据结构", teacher = "张",
                    weeks = "1-16周",
                    slots = listOf(
                        CourseSlot("1-16周", 1, listOf(1), "A"),
                        CourseSlot("1-16周", 1, listOf(2), "A"),
                    ),
                ),
            ),
            fetchedAt = 1L,
        )
        val sessions = PushSchedule.buildLiveSessions(table, 16, prefs, now)
        assertTrue(sessions.isNotEmpty())
        val first = sessions.first()
        assertEquals("数据结构", first.name)
        assertEquals(2, first.segments.size)
        assertEquals(ms(LocalDate.of(2026, 12, 14), 8) - 15 * 60_000L, first.remindAt)
        assertTrue(first.endAt > first.startAt)
    }

    @Test
    fun `parse flexible datetime handles chaoxing relative time`() {
        val base = ms(LocalDate.of(2026, 12, 14), 10)
        val parsed = PushSchedule.parseFlexibleDateTime("", "剩余2小时30分钟", base)
        assertEquals(base + (2 * 60 + 30) * 60_000L, parsed)
    }

    @Test
    fun `normalize route accepts only known push routes`() {
        // #12：通知点击路由必须经过白名单校验，未知值一律拒绝
        assertEquals(PushSchedule.ROUTE_CHARGERS, PushSchedule.normalizeRoute(" chargers "))
        assertEquals(PushSchedule.ROUTE_HOME, PushSchedule.normalizeRoute("home"))
        assertEquals(PushSchedule.ROUTE_SCHEDULE, PushSchedule.normalizeRoute("schedule"))
        assertEquals(PushSchedule.ROUTE_EXAM, PushSchedule.normalizeRoute("exam"))
        assertEquals(PushSchedule.ROUTE_DASHBOARD, PushSchedule.normalizeRoute("dashboard"))
        assertEquals(PushSchedule.ROUTE_NOTICES, PushSchedule.normalizeRoute("notices"))
        assertEquals(null, PushSchedule.normalizeRoute("evil://x"))
        assertEquals(null, PushSchedule.normalizeRoute(""))
        assertEquals(null, PushSchedule.normalizeRoute(null))
    }

    @Test
    fun `tc08 schedule routes merging across lunch and day splits bedtime and quiet restore`() {
        val baseNow = ms(LocalDate.of(2026, 12, 14), 7, 0) // 周一 07:00
        val table = CourseTableData(
            courses = listOf(
                CourseItem(
                    no = "1", code = "MA101", name = "高等数学", teacher = "王教授", weeks = "1-16",
                    slots = listOf(
                        CourseSlot("1-16", 1, listOf(1, 2), "开元公教1-201"),
                        CourseSlot("1-16", 1, listOf(3, 4, 5), "开元公教1-201"),
                        CourseSlot("1-16", 2, listOf(1), "开元公教1-201"),
                    ),
                ),
            ),
            fetchedAt = 1L,
        )
        val exams = listOf(ExamItem(name = "高等数学", date = "2026-12-16", time = "09:00"))
        val dash = ChaoxingDashboardData(
            loggedIn = true,
            works = listOf(ChaoxingWork("第5章作业", "c1", "w1", "cl1", "", "未交", true, false, "高等数学", "剩余3天")),
            fetchedAt = baseNow,
        )

        val standardPrefs = PushPrefs(enabled = true, course = true, liveCourse = false, digest = true, exam = true, chaoxing = true)
        val stdItems = PushSchedule.build(table, 15, exams, dash, standardPrefs, baseNow)
        assertTrue(stdItems.any { it.channel == PushSchedule.CHANNEL_COURSE && it.route == PushSchedule.ROUTE_SCHEDULE })
        assertTrue(stdItems.any { it.channel == PushSchedule.CHANNEL_EXAM && it.title.contains("考试提醒") && it.route == PushSchedule.ROUTE_EXAM })
        assertTrue(stdItems.any { it.channel == PushSchedule.CHANNEL_EXAM && it.title.contains("第5章作业") && it.route == PushSchedule.ROUTE_DASHBOARD })

        // 同日相邻短间隙(1-2 与 3-4)合并为 4 节且 11:40 下课，跨午休第 5 节与周二第 1 节各自独立成段
        val livePrefs = PushPrefs(enabled = true, course = true, liveCourse = true, autoDnd = true, autoMuteMedia = true, quietDelayRestoreMinutes = 5, bedtime = true)
        val sessions = PushSchedule.buildLiveSessions(table, 15, livePrefs, baseNow)
        assertEquals(listOf(4, 1, 1), sessions.map { it.segments.size })
        assertEquals(ms(LocalDate.of(2026, 12, 14), 11, 40), sessions[0].endAt)

        // 课间刷新仍保留完整实况会话及相同 muteKey
        val midBreak = PushSchedule.buildLiveSessions(table, 15, livePrefs, ms(LocalDate.of(2026, 12, 14), 8, 50))
        assertEquals(sessions[0], midBreak[0])

        // 仅开启睡前提醒仍可读取课表会话
        val bedtimeOnly = livePrefs.copy(course = false, liveCourse = false, autoDnd = false, autoMuteMedia = false, bedtime = true)
        assertEquals(sessions, PushSchedule.buildLiveSessions(table, 15, bedtimeOnly, baseNow))

        // 静音延迟恢复边界：11:43 仍在 +5m 窗口内；11:45 到期（冬令时第 4 节 11:40 结束，+5m = 11:45）
        val quietAt1143 = PushSchedule.buildLiveSessions(
            table, 15,
            livePrefs.copy(course = false, liveCourse = false, autoDnd = false, autoMuteMedia = true, bedtime = false, quietDelayRestoreMinutes = 5),
            ms(LocalDate.of(2026, 12, 14), 11, 43),
        )
        assertEquals(sessions[0], quietAt1143[0])

        val quietAt1145 = PushSchedule.buildLiveSessions(
            table, 15,
            livePrefs.copy(course = false, liveCourse = false, autoDnd = true, autoMuteMedia = false, bedtime = false, quietDelayRestoreMinutes = 5),
            ms(LocalDate.of(2026, 12, 14), 11, 45),
        )
        assertEquals(sessions[1], quietAt1145[0])
    }

    @Test
    fun `unknown currentWeek never falls back to week 1 reminders or live sessions`() {
        val now = ms(LocalDate.of(2026, 12, 14), 7, 0)
        val finishedCourseTable = CourseTableData(
            term = "2026-2027学年1学期",
            courses = listOf(
                CourseItem(
                    no = "1",
                    code = "CS100",
                    name = "已结课导论",
                    teacher = "李老师",
                    weeks = "1-8周",
                    slots = listOf(CourseSlot("1-8周", 1, listOf(1, 2), "A101")),
                ),
            ),
            fetchedAt = 1L,
        )
        val prefs = PushPrefs(enabled = true, course = true, liveCourse = false, digest = true, exam = true, chaoxing = true)
        val exam = ExamItem(name = "高等数学", date = "2026-12-16", time = "09:00")
        val items = PushSchedule.build(finishedCourseTable, 0, listOf(exam), null, prefs, now)
        assertTrue("未知周次时不应为 1-8 周已结课课程排上课提醒", items.none { it.channel == PushSchedule.CHANNEL_COURSE })
        assertTrue("未知周次时早报标题不应编造第 1 周", items.filter { it.channel == PushSchedule.CHANNEL_DIGEST }.none { it.title.contains("第 1 周") })
        assertTrue("未知周次仍应保留已知日期的考试提醒", items.any { it.channel == PushSchedule.CHANNEL_EXAM })

        val livePrefs = PushPrefs(enabled = true, course = true, liveCourse = true)
        assertTrue("未知周次时不应生成实况课表会话", PushSchedule.buildLiveSessions(finishedCourseTable, 0, livePrefs, now).isEmpty())
    }
}
