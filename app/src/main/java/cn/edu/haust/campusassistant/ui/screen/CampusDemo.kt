package cn.edu.haust.campusassistant.ui.screen

import java.time.DayOfWeek
import java.time.LocalDate
import java.time.temporal.TemporalAdjusters
import cn.edu.haust.campusassistant.feature.notices.*
import cn.edu.haust.campusassistant.feature.study.*

/** Explicit sample mode. Its data stays in the renderer and never enters Room, reminders or charging. */
internal data class CampusDemo(
    val study: StudyUiState,
    val notices: NoticesUiState,
    val card: CardInfo,
    val monday: String,
) {
    fun body(item: NoticeItem): NoticeBodyResult {
        val paragraphs = when (item.id) {
            "demo-jwc-1" -> listOf("这是一条演示模式的示例教务通知正文。",
                "登录你的河科大校园账号后，科小喵会自动同步教务处、全校通知、校园新闻与学院通知，并支持点击按需拉取正文与离线缓存阅读。")
            "demo-school-1" -> listOf("这是一条演示模式的示例全校通知。",
                "在真实模式下，支持校园网直连与校外 WebVPN 自动切换，所有已读状态和缓存内容仅保存在你的本机设备中。")
            "demo-news-1" -> listOf("这是一条演示模式的示例校园新闻。",
                "你可以在首页顶部直接浏览最新未读通知，或在通知页按来源筛选并一键标记全部已读。")
            "demo-cl-1" -> listOf("这是一条演示模式的示例学院通知。",
                "点击顶部「去登录」绑定你的校园账号后，即可立即退出示例模式并拉取实时数据。")
            else -> listOf("这是演示模式的示例通知正文。登录校园账号后即可查看学校实时通知与附件。")
        }
        return NoticeBodyResult.Success(NoticeBody(item.title, item.date, item.dept, paragraphs,
            emptyList(), emptyList(), "", sourceUrl = ""))
    }
}

internal fun campusDemo(today: LocalDate = LocalDate.now(), now: Long = System.currentTimeMillis()): CampusDemo {
    val day = today.dayOfWeek.value
    val following = day % 7 + 1
    val weeks = "1-16"
    val term = "示例学期"
    val courseTable = CourseTableData(term = term, currentWeek = 12, fetchedAt = now, courses = listOf(
        CourseItem("01", "DEMO101", "高等数学（上）", "张老师", "5.0", "80", weeks, "公共基础", "考试",
            listOf(CourseSlot(weeks, day, listOf(1, 2), "开元公教2-201"), CourseSlot(weeks, following, listOf(3, 4), "开元公教2-201")), "120"),
        CourseItem("02", "DEMO204", "数据结构与算法", "李老师", "4.0", "64", weeks, "专业必修", "考试",
            listOf(CourseSlot(weeks, day, listOf(5, 6), "工科2-405")), "90"),
        CourseItem("03", "DEMO108", "大学物理实验", "王老师", "2.0", "32", weeks, "实验实践", "考查",
            listOf(CourseSlot(weeks, day, listOf(7, 8), "物理实验楼302")), "48"),
    ))
    val exams = ExamTableData(term, listOf(
        ExamItem("期末考试（示例）", "DEMO204", "数据结构与算法", "闭卷", today.plusDays(6).toString(), "09:00-11:00", "开元公教3-305", "18", "正常"),
        ExamItem("期末考试（示例）", "DEMO101", "高等数学（上）", "闭卷", today.plusDays(15).toString(), "14:30-16:30", "开元公教2-101", "07", "正常"),
    ), now)
    val notices = NoticesUiState(listOf(
        NoticeItem("jwc", "教务处", "demo-jwc-1", "【示例】关于本学期期末考试日程与考场查询的通知", today.toString(), "教务处", "https://jwc.haust.edu.cn/tzgg.htm"),
        NoticeItem("school", "全校通知", "demo-school-1", "【示例】关于图书馆期末延长开放时间的通知", today.minusDays(1).toString(), "图书馆", "https://www.haust.edu.cn/"),
        NoticeItem("news", "校园新闻", "demo-news-1", "【示例】我校学子在全国大学生学科竞赛中斩获佳绩", today.minusDays(2).toString(), "党委宣传部", "https://www.haust.edu.cn/"),
        NoticeItem("cl", "材料学院", "demo-cl-1", "【示例】学术前沿系列讲座与实验室安全培训预告", today.minusDays(3).toString(), "材料科学与工程学院", "https://cl.haust.edu.cn/"),
    ), lastSyncedAt = now)

    val cxCourses = listOf(
        ChaoxingCourse("demo-math", "demo-1", "高等数学", teacherName = "张老师"),
        ChaoxingCourse("demo-code", "demo-2", "程序设计基础", teacherName = "李老师"),
        ChaoxingCourse("demo-english", "demo-3", "大学英语", teacherName = "王老师"),
    )
    fun work(i: Int, title: String, left: String, waiting: Boolean): ChaoxingWork {
        val course = cxCourses[i]
        return ChaoxingWork(title, course.courseId, "demo-w" + (i + 1), course.clazzId,
            "https://mooc1-api.chaoxing.com/work/stu-work", if (waiting) "待提交" else "已提交", waiting, false, course.courseName, left)
    }
    fun exam(id: Int, i: Int, title: String, left: String, status: String): ChaoxingExam {
        val course = cxCourses[i]
        return ChaoxingExam(title, course.courseId, "demo-e" + id, course.clazzId,
            "https://mooc1-api.chaoxing.com/exam-ans/exam/phone/examcode", status, status == "已完成", status == "已过期", course.courseName, left)
    }
    val cx = ChaoxingDashboardData(true,
        listOf(work(0, "第六章积分练习", "剩余7小时30分钟", true), work(1, "实验四 · 链表操作", "剩余3天2小时", true),
            work(2, "Unit 4 Reading Journal", "", false)),
        listOf(exam(1, 1, "数组与指针单元测验", "剩余45分钟", "进行中"),
            exam(2, 0, "期中模拟考试", "剩余4天", "进行中"),
            exam(3, 2, "词汇阶段测验", "", "已完成"), exam(4, 0, "函数与极限随堂测验", "", "已过期")),
        cxCourses, now,
    )
    data class Activity(val course: Int, val title: String, val type: String, val ongoing: Boolean)
    val cxActivities = listOf(
        Activity(0, "第六章课堂签到", "签到", true), Activity(1, "链表随堂练习", "随堂测验", true),
        Activity(2, "Unit 4 阅读讨论", "主题讨论", true), Activity(1, "实验课节奏反馈", "问卷", false),
        Activity(0, "定积分概念抢答", "抢答", false),
    ).mapIndexed { i, activity ->
        val course = cxCourses[activity.course]
        ChaoxingActivity(activeId = "demo-a" + i, title = activity.title, type = activity.type,
            status = if (activity.ongoing) "进行中" else "已结束", courseName = course.courseName,
            courseId = course.courseId, clazzId = course.clazzId, ongoing = activity.ongoing,
            finished = !activity.ongoing, url = "https://mobilelearn.chaoxing.com/")
    }
    val cxProgress = cxCourses.zip(listOf(12 to 16, 7 to 12, 10 to 10)).map { (course, counts) ->
        val (complete, total) = counts
        ChaoxingCourseProgress(course.courseId, course.clazzId, course.courseName, course.teacherName,
            complete, total, kotlin.math.round(complete * 100.0 / total).toInt(), "https://stat2-ans.chaoxing.com/study-data/index")
    }
    return CampusDemo(
        StudyUiState(courses = courseTable, exams = exams, chaoxing = cx,
            chaoxingActivities = ChaoxingActivitiesResult(loggedIn = true, courses = cxCourses, activities = cxActivities, fetchedAt = now),
            chaoxingProgress = ChaoxingProgressResult(loggedIn = true, courses = cxCourses, progress = cxProgress, fetchedAt = now)),
        notices, CardInfo(balance = "68.50", fetchedAt = now),
        today.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY)).toString(),
    )
}