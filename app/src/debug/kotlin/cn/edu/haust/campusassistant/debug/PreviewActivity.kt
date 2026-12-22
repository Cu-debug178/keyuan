package cn.edu.haust.campusassistant.debug

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Surface
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import kotlinx.coroutines.launch
import cn.edu.haust.campusassistant.core.design.icon.CCIcons
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.material3.Text
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowInsetsControllerCompat
import cn.edu.haust.campusassistant.Feed
import cn.edu.haust.campusassistant.core.datastore.ChaoxingDownloadRecord
import cn.edu.haust.campusassistant.core.datastore.UserPreferences
import cn.edu.haust.campusassistant.core.network.CampusCookieJar
import cn.edu.haust.campusassistant.core.design.component.ScreenHeader
import cn.edu.haust.campusassistant.core.design.theme.CampusChargeTheme
import cn.edu.haust.campusassistant.core.design.theme.LocalIsDark
import cn.edu.haust.campusassistant.core.design.token.CCColor
import cn.edu.haust.campusassistant.core.design.token.CCDarkColor
import cn.edu.haust.campusassistant.core.design.token.CCSpace
import cn.edu.haust.campusassistant.feature.study.BellSchedule
import cn.edu.haust.campusassistant.feature.study.ChaoxingActivitiesResult
import cn.edu.haust.campusassistant.feature.study.ChaoxingActivity
import cn.edu.haust.campusassistant.feature.study.ChaoxingCourse
import cn.edu.haust.campusassistant.feature.study.ChaoxingCourseProgress
import cn.edu.haust.campusassistant.feature.study.ChaoxingDashboardData
import cn.edu.haust.campusassistant.feature.study.ChaoxingExam
import cn.edu.haust.campusassistant.feature.study.ChaoxingParser
import cn.edu.haust.campusassistant.feature.study.ChaoxingProgressResult
import cn.edu.haust.campusassistant.feature.study.ChaoxingWork
import cn.edu.haust.campusassistant.feature.study.DashSection
import cn.edu.haust.campusassistant.feature.study.DashTodoFilter
import cn.edu.haust.campusassistant.feature.study.DashboardPanel
import cn.edu.haust.campusassistant.feature.study.ExamsTabContent
import cn.edu.haust.campusassistant.feature.study.chaoxingSubtitle
import cn.edu.haust.campusassistant.feature.study.ClassroomDayResult
import cn.edu.haust.campusassistant.feature.study.ClassroomMeta
import cn.edu.haust.campusassistant.feature.study.ClassroomParser
import cn.edu.haust.campusassistant.feature.study.ClassroomSlotItem
import cn.edu.haust.campusassistant.feature.study.ClassroomWeek
import cn.edu.haust.campusassistant.feature.study.ClassroomsPanel
import cn.edu.haust.campusassistant.feature.study.CourseItem
import cn.edu.haust.campusassistant.feature.study.CourseSlot
import cn.edu.haust.campusassistant.feature.study.CourseTableData
import cn.edu.haust.campusassistant.feature.study.ExamItem
import cn.edu.haust.campusassistant.feature.study.ExamTableData
import cn.edu.haust.campusassistant.feature.study.ScheduleTabContent
import cn.edu.haust.campusassistant.feature.study.StudyUiState
import cn.edu.haust.campusassistant.ui.screen.home.HomeScreen
import cn.edu.haust.campusassistant.ui.screen.home.HomePoiFilter
import cn.edu.haust.campusassistant.ui.screen.home.HomePreviewState
import java.time.LocalDate

/**
 * **仅 debug 构建**的验收预览页（`src/debug`，不会进 release APK）。
 *
 * 为什么需要它：教务课表与空闲教室都要求河科大统一身份认证，本机没有真实学号凭据 →
 * 模拟器上只能看到登录引导，无法对 C1–C10 / S1–S11 的界面做真实截图。
 * 本页把**同一套正式组件**（[ClassroomsPanel]、[ScheduleTabContent]、[HomeScreen]）
 * 挂到合成数据上，渲染路径与线上完全一致；截图用于验收布局与算法输出，不冒充线上数据。
 *
 * 用法：
 * - `adb shell am start -n cn.edu.haust.campusassistant/.debug.PreviewActivity --es mode classrooms`
 * - `adb shell am start -n cn.edu.haust.campusassistant/.debug.PreviewActivity --es mode schedule --es view week`
 * - `--es mode schedule-empty`（未登录教务）/ `--es mode schedule-no-table`（课表未拉取）
 * - `adb shell am start -n cn.edu.haust.campusassistant/.debug.PreviewActivity --es mode home-focus`
 */
class PreviewActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        val initialMode = intent.getStringExtra("mode").orEmpty().ifBlank { "classrooms" }
        val initialView = intent.getStringExtra("view").orEmpty().ifBlank { "day" }
        val initialPanel = intent.getStringExtra("panel").orEmpty()
        val initialDark = intent.getBooleanExtra("dark", false)
        WindowInsetsControllerCompat(window, window.decorView).apply {
            isAppearanceLightStatusBars = !initialDark
            isAppearanceLightNavigationBars = !initialDark
        }
        setContent {
            CampusChargeTheme(darkTheme = initialDark) {
                PreviewContent(initialMode, initialView, initialPanel)
            }
        }
    }
}

private fun previewMeta(today: LocalDate): ClassroomMeta {
    val monday = today.with(java.time.DayOfWeek.MONDAY)
    val weeks = (1..20).map { w ->
        ClassroomWeek(
            weekOfSemester = w.toString(),
            startDay = monday.plusWeeks((w - 1).toLong()).toString(),
            endDay = monday.plusWeeks((w - 1).toLong()).plusDays(6).toString(),
        )
    }
    return ClassroomMeta(
        campus = "开元校区",
        campuses = listOf("开元校区", "西苑校区"),
        buildings = ClassroomParser.sortBuildings(
            listOf("公教1号楼", "公教2号楼", "工科2号楼", "文科1号楼", "图书馆", "农医教学楼"),
        ),
        weeks = weeks,
        fetchedAt = 1L,
    )
}

private fun previewRooms(): List<ClassroomSlotItem> {
    fun r(name: String, free: List<Boolean>, type: String = "多媒体", seat: Int = 120) = ClassroomSlotItem(
        building = "公教1号楼", classroom = name, campus = "开元校区",
        roomType = type, seat = seat, freeSlots = free,
    )
    return listOf(
        r("公教1-101", listOf(true, true, true, true, true), seat = 180),
        r("公教1-201", listOf(true, true, false, false, false)),
        r("公教1-305", listOf(true, false, false, false, false), type = "智慧教室", seat = 60),
        r("公教1-402", listOf(false, false, true, true, false), seat = 90),
        r("公教1-103", listOf(false, false, false, false, false), seat = 200),
        r("公教1-205", listOf(false, false, true, true, true)),
        r("公教1-108", listOf(false, true, false, false, false)),
    )
}

/**
 * 合成课表：刻意包含验收需要的全部形态
 * - 断节 `periods=[1,3]` → 必须拆成两条 session（S8）
 * - 周一 1–2 节两门不同课重叠 → 冲突互记 + 冲突弹窗（S3）
 * - 有固定节次的实验（周三 5–6）与无固定节次的集中实践（S4）
 * - 周六有课 → 「5 天/7 天」切换与提示点（S9）
 */
private fun previewChaoxingState(now: Long): StudyUiState {
    val courses = listOf(
        ChaoxingCourse("100", "300", "操作系统", "操作系统A", "99", "李老师", enc = "E1", pEnc = "P1"),
        ChaoxingCourse("101", "301", "数据结构与算法", "数据结构与算法", "99", "王老师"),
        ChaoxingCourse("102", "302", "大学物理", "大学物理", "99", "赵老师"),
        ChaoxingCourse("103", "303", "马克思主义基本原理", "马克思主义基本原理", "99", "陈老师"),
    )
    val minute = 60_000L
    val dash = ChaoxingDashboardData(
        loggedIn = true,
        works = listOf(
            ChaoxingWork(
                title = "第三次实验报告：进程调度",
                courseId = "100", workId = "w1", clazzId = "300",
                url = "https://mooc1-api.chaoxing.com/work/doHomeWorkNew?courseId=100&workId=w1",
                status = "待提交", uncommitted = true, expired = false,
                course = "操作系统", leftTime = "剩余 5 小时 30 分",
            ),
            ChaoxingWork(
                title = "第二章课后习题",
                courseId = "101", workId = "w2", clazzId = "301",
                url = "https://mooc1-api.chaoxing.com/work/doHomeWorkNew?courseId=101&workId=w2",
                status = "待提交", uncommitted = true, expired = false,
                course = "数据结构与算法", leftTime = "剩余 2 天 3 小时",
            ),
            ChaoxingWork(
                title = "已过期作业：线性表练习",
                courseId = "101", workId = "w3", clazzId = "301",
                url = "https://mooc1-api.chaoxing.com/work/doHomeWorkNew?courseId=101&workId=w3",
                status = "已过期", uncommitted = true, expired = true,
                course = "数据结构与算法", leftTime = "已过期",
            ),
            ChaoxingWork(
                title = "已提交作业：绪论",
                courseId = "100", workId = "w4", clazzId = "300",
                url = "https://mooc1-api.chaoxing.com/work/doHomeWorkNew?courseId=100&workId=w4",
                status = "已提交", uncommitted = false, expired = false,
                course = "操作系统", leftTime = "",
            ),
        ),
        exams = listOf(
            ChaoxingExam(
                title = "操作系统期末考试",
                courseId = "100", examId = "e1", classId = "300",
                url = "https://mooc1.chaoxing.com/exam-ans/exam/test/reVersionTestStartNew?examId=e1",
                status = "进行中", finished = false, expired = false,
                course = "操作系统", timeLeft = "剩余 90 分钟",
            ),
            ChaoxingExam(
                title = "大学物理期末考试",
                courseId = "102", examId = "e2", classId = "302",
                url = "https://mooc1.chaoxing.com/exam-ans/exam/test/reVersionTestStartNew?examId=e2",
                status = "未开始", finished = false, expired = false,
                course = "大学物理", timeLeft = "2026-12-20 09:00~11:00",
            ),
            ChaoxingExam(
                title = "已结束考试：近代史纲要",
                courseId = "103", examId = "e3", classId = "303",
                url = "https://mooc1.chaoxing.com/exam-ans/exam/test/reVersionTestStartNew?examId=e3",
                status = "已完成", finished = true, expired = true,
                course = "马克思主义基本原理", timeLeft = "",
            ),
        ),
        courses = courses,
        fetchedAt = now,
    )
    val activities = ChaoxingActivitiesResult(
        loggedIn = true,
        courses = courses,
        activities = listOf(
            ChaoxingActivity(
                activeId = "a1", activeType = "42", title = "随堂测验：页面置换算法",
                type = "随堂测验", status = "进行中", courseName = "操作系统",
                courseId = "100", clazzId = "300", ongoing = true, finished = false,
                endTime = ((now + 25 * minute) / 1000).toString(),
                url = "https://mobilelearn.chaoxing.com/widget/pcpick/stu/index?courseId=100&jclassId=300",
            ),
            ChaoxingActivity(
                activeId = "a2", activeType = "2", title = "课堂签到",
                type = "签到", status = "进行中", courseName = "数据结构与算法",
                courseId = "101", clazzId = "301", ongoing = true, finished = false,
                endTime = "",
                url = "https://mobilelearn.chaoxing.com/widget/sign/pcStuSignController/preSign?activeId=a2",
            ),
            ChaoxingActivity(
                activeId = "a3", activeType = "35", title = "分组任务：课程设计选题",
                type = "分组任务", status = "进行中", courseName = "数据结构与算法",
                courseId = "101", clazzId = "301", ongoing = true, finished = false,
                endTime = ((now + 3 * 24 * 60 * minute) / 1000).toString(),
                url = "https://mobilelearn.chaoxing.com/widget/pcpick/stu/index?courseId=101&jclassId=301",
            ),
            ChaoxingActivity(
                activeId = "a4", activeType = "42", title = "已结束随堂测验",
                type = "随堂测验", status = "已结束", courseName = "操作系统",
                courseId = "100", clazzId = "300", ongoing = false, finished = true,
                endTime = "", url = "",
            ),
        ),
        fetchedAt = now,
    )
    val progress = ChaoxingProgressResult(
        loggedIn = true,
        courses = courses,
        progress = listOf(
            ChaoxingCourseProgress("100", "300", "操作系统", "李老师", 12, 20, 60, "https://stat2-ans.chaoxing.com/study-data/index?courseid=100"),
            ChaoxingCourseProgress("101", "301", "数据结构与算法", "王老师", 18, 20, 90, "https://stat2-ans.chaoxing.com/study-data/index?courseid=101"),
            ChaoxingCourseProgress("102", "302", "大学物理", "赵老师", 0, 0, null, "https://stat2-ans.chaoxing.com/study-data/index?courseid=102"),
            ChaoxingCourseProgress("103", "303", "马克思主义基本原理", "陈老师", 20, 20, 100, "https://stat2-ans.chaoxing.com/study-data/index?courseid=103"),
        ),
        fetchedAt = now,
    )
    return StudyUiState(
        courses = previewCourseTable(16, now),
        chaoxing = dash,
        chaoxingActivities = activities,
        chaoxingProgress = progress,
    )
}

private fun previewDownloadHistory(now: Long): List<ChaoxingDownloadRecord> = listOf(
    ChaoxingDownloadRecord(
        id = "d1", fileName = "第5章 虚拟内存.pdf", courseName = "操作系统", size = 1_887_436,
        uri = "content://downloads/1", mimeType = "application/pdf",
        path = "Download/科小喵/操作系统/第5章 虚拟内存.pdf", savedAt = now - 3 * 60_000L,
    ),
    ChaoxingDownloadRecord(
        id = "d2", fileName = "实验指导书.docx", courseName = "数据结构与算法", size = 428_032,
        uri = "content://downloads/2", mimeType = "application/vnd.openxmlformats-officedocument.wordprocessingml.document",
        path = "Download/科小喵/数据结构与算法/实验指导书.docx", savedAt = now - 2 * 3600_000L,
    ),
    ChaoxingDownloadRecord(
        id = "d3", fileName = "课程大纲.pptx", courseName = "大学物理", size = 3_145_728,
        uri = "content://downloads/3", mimeType = "application/vnd.ms-powerpoint",
        path = "Download/科小喵/大学物理/课程大纲.pptx", savedAt = now - 26 * 3600_000L,
    ),
)

private fun previewCourseTable(currentWeek: Int, fetchedAt: Long): CourseTableData = CourseTableData(
    term = "2026-2027学年 1 学期",
    currentWeek = currentWeek,
    fetchedAt = fetchedAt,
    courses = listOf(
        CourseItem(
            no = "1", code = "MA101", name = "高等数学", teacher = "张教授", credits = "5.0",
            weeks = "1-18周", category = "公共基础", examType = "考试",
            slots = listOf(
                // 断节：1、3 节 → 拆成 [1,1] 与 [3,3]
                CourseSlot("1-18周", 1, listOf(1, 3), "开元公教1-101"),
                // 与「大学英语」重叠 → 冲突
                CourseSlot("1-18周", 1, listOf(5, 6), "开元公教1-101"),
            ),
        ),
        CourseItem(
            no = "2", code = "EN102", name = "大学英语", teacher = "李老师", credits = "3.0",
            weeks = "1-18周", category = "公共基础",
            slots = listOf(CourseSlot("1-18周", 1, listOf(5, 6), "开元公教2-201")),
        ),
        CourseItem(
            no = "3", code = "EE201", name = "电工电子技术", teacher = "王老师", credits = "4.0",
            weeks = "1-18周", category = "专业必修",
            slots = listOf(CourseSlot("1-18周", 2, listOf(3, 4), "开元工科2-305")),
        ),
        CourseItem(
            no = "4", code = "PE100", name = "体育（排球）", teacher = "赵老师", credits = "1.0",
            weeks = "1-18周", category = "公共基础",
            slots = listOf(CourseSlot("1-18周", 3, listOf(7, 8), "开元体育馆")),
        ),
        CourseItem(
            no = "5", code = "PL301", name = "马克思主义基本原理", teacher = "陈老师", credits = "3.0",
            weeks = "1-18周", category = "思政必修",
            slots = listOf(CourseSlot("1-18周", 4, listOf(1, 2), "开元文科1-105")),
        ),
        CourseItem(
            no = "6", code = "ME210", name = "工程制图", teacher = "刘老师", credits = "3.0",
            weeks = "1-18周", category = "专业必修",
            slots = listOf(CourseSlot("1-18周", 5, listOf(9, 10), "开元工科2-108")),
        ),
        // 周六有课 → 触发「5/7 天」提示点
        CourseItem(
            no = "7", code = "MA102", name = "线性代数", teacher = "张教授", credits = "2.0",
            weeks = "1-18周", category = "公共基础",
            slots = listOf(CourseSlot("1-18周", 6, listOf(1, 2), "开元公教1-205")),
        ),
    ),
    labs = listOf(
        mapOf(
            "课程名称" to "大学物理",
            "实验项目" to "示波器的使用",
            "指导教师" to "孙老师",
            "实验地点" to "物理实验中心 201",
            "周次" to "3-18周",
            "星期" to "星期三",
            "节次" to "5-6节",
            "实验批次" to "1 批",
        ),
    ),
    practice = listOf(
        mapOf(
            "课程名称" to "金工实习",
            "起止周" to "11-12周",
            "指导教师" to "周老师",
            "备注" to "集中实践，地点另行通知",
        ),
    ),
)

@Composable
private fun PreviewContent(mode: String, initialView: String, initialPanel: String = "") {
    val dark = LocalIsDark.current
    val today = remember { LocalDate.of(2026, 12, 15) } // 周二
    val meta = remember { previewMeta(today) }
    var focusRoom by remember {
        mutableStateOf(
            when (mode) {
                "home-focus" -> "开元校区 公教1号楼 公教1-305"
                else -> null
            },
        )
    }
    var showHome by remember { mutableStateOf(mode == "home-focus" || mode == "home-exam") }
    var showExam by remember { mutableStateOf(false) }
    when {
        mode.startsWith("charger-") -> {
            PreviewCharger(mode)
        }
        mode.startsWith("statistics-privacy") -> {
            var enabled by remember(mode) { mutableStateOf(mode != "statistics-privacy-off") }
            Box(
                Modifier
                    .fillMaxSize()
                    .background(if (dark) CCDarkColor.Ground else CCColor.Ground)
                    .statusBarsPadding()
                    .navigationBarsPadding(),
            ) {
                cn.edu.haust.campusassistant.ui.screen.StatisticsPrivacyContent(enabled, { enabled = it }, {})
            }
        }
        mode == "support-sponsors" || mode == "feedback-qr" -> {
            val (canvasTop, canvasRest) = cn.edu.haust.campusassistant.core.design.theme.GlassVisuals.canvasGradient(dark)
            Box(
                Modifier
                    .fillMaxSize()
                    .background(
                        androidx.compose.ui.graphics.Brush.verticalGradient(
                            colorStops = arrayOf(
                                0f to canvasTop,
                                cn.edu.haust.campusassistant.core.design.theme.GlassVisuals.CANVAS_GRADIENT_STOP to canvasRest,
                                1f to canvasRest,
                            ),
                        ),
                    )
                    .statusBarsPadding()
                    .navigationBarsPadding(),
            ) {
                if (mode == "support-sponsors") {
                    cn.edu.haust.campusassistant.ui.screen.SupportSubPageContent(
                        manifest = cn.edu.haust.campusassistant.ui.screen.SponsorsStore.BUNDLED_MANIFEST,
                        hasCache = true,
                        loading = false,
                        savingQr = false,
                        qrSaved = false,
                        sponsorGuideOpen = false,
                        onBack = {},
                        onRefreshSponsors = {},
                        onSaveQr = {},
                        onDismissGuide = {},
                        onOpenFeedback = {},
                    )
                } else {
                    cn.edu.haust.campusassistant.ui.screen.FeedbackSubPageContent(
                        groupCopied = false,
                        savingGroupQr = false,
                        groupQrSaved = false,
                        onBack = {},
                        onCopyGroupNumber = {},
                        onSaveGroupQr = {},
                    )
                }
            }
        }
        mode.startsWith("oobe-step") -> {
            var step by remember(mode) { mutableIntStateOf((mode.removePrefix("oobe-step").toIntOrNull() ?: 1) - 1) }
            var theme by remember { mutableStateOf(cn.edu.haust.campusassistant.core.datastore.ThemeMode.SYSTEM) }
            var campus by remember { mutableStateOf("kaiyuan") }
            var colleges by remember { mutableStateOf(listOf("jd", "dx")) }
            cn.edu.haust.campusassistant.ui.screen.OnboardingScreen(
                step = step, replayMode = false, theme = theme, campus = campus, subscribedColleges = colleges,
                onChangeTheme = { theme = it }, onChangeCampus = { campus = it },
                onChangeColleges = { colleges = it }, onBindAccount = {}, onStartDemo = {}, onSkip = {},
                onStepChange = { step = it },
            )
        }
        mode.startsWith("ds-") -> PreviewDesignSystem(mode)
        mode == "webview" -> {
            // D3：验证「应用内 WebView」而非外跳浏览器（学习通登录页真实渲染）
            val cookieJar = remember { CampusCookieJar() }
            var open by remember { mutableStateOf(true) }
            Box(Modifier.fillMaxSize().background(if (dark) CCDarkColor.Ground else CCColor.Ground)) {
                if (!open) {
                    Text("预览结束", modifier = Modifier.padding(24.dp))
                }
            }
            if (open) {
                cn.edu.haust.campusassistant.feature.study.ChaoxingWebViewDialog(
                    url = "https://passport2.chaoxing.com/login?fid=&newversion=true&refer=https%3A%2F%2Fi.chaoxing.com",
                    title = "学习通任务",
                    downloadSubDir = "操作系统",
                    cookieJar = cookieJar,
                    onDismiss = { open = false },
                    onDownloadSaved = {},
                )
            }
        }
        mode == "home-exam" && !showExam -> {
            // D13：合成一场 3 天后的考试，验证首页「考试胶囊 + 考试倒计时卡」两个入口
            val examState = remember {
                val now = today.atStartOfDay(java.time.ZoneId.systemDefault()).toInstant().toEpochMilli()
                Feed().home(
                    study = StudyUiState(
                        courses = previewCourseTable(16, now),
                        exams = ExamTableData(
                            term = "2026-2027学年 1 学期",
                            exams = listOf(
                                ExamItem(
                                    batch = "期末", code = "MA101", name = "高等数学",
                                    type = "闭卷", date = "2026-12-18", time = "09:00-11:00",
                                    room = "开元公教1-101", seat = "18", status = "正常",
                                ),
                            ),
                            fetchedAt = now,
                        ),
                    ),
                )
            }
            HomeScreen(
                onOpenChargers = {},
                state = examState,
                refresh = {},
                study = {},
                onOpenExam = { showExam = true },
                notices = {},
            )
        }
        showExam -> {
            Box(Modifier.fillMaxSize().background(if (dark) CCDarkColor.Ground else CCColor.Ground)) {
                Column(Modifier.fillMaxSize().padding(horizontal = CCSpace.Side, vertical = 12.dp)) {
                    ScreenHeader(title = "考试", subtitle = "2026-2027学年 1 学期")
                    ExamsTabContent(
                        state = StudyUiState(
                            exams = ExamTableData(
                                term = "2026-2027学年 1 学期",
                                exams = listOf(
                                    ExamItem(
                                        batch = "期末", code = "MA101", name = "高等数学",
                                        type = "闭卷", date = "2026-12-18", time = "09:00-11:00",
                                        room = "开元公教1-101", seat = "18", status = "正常",
                                    ),
                                    ExamItem(
                                        batch = "期末", code = "CS101", name = "数据结构与算法",
                                        type = "闭卷", date = "2026-12-20", time = "14:00-16:00",
                                        room = "开元公教2-201", seat = "05", status = "正常",
                                    ),
                                ),
                                fetchedAt = 1L,
                            ),
                        ),
                        onLogin = {},
                        onRefresh = {},
                    )
                }
            }
        }
        mode.startsWith("dashboard") -> {
            val now = remember { System.currentTimeMillis() }
            val baseState = remember {
                if (mode == "dashboard-clear") {
                    val full = previewChaoxingState(now)
                    full.copy(
                        chaoxing = full.chaoxing.copy(works = emptyList(), exams = emptyList()),
                        chaoxingActivities = full.chaoxingActivities?.copy(activities = emptyList()),
                    )
                } else {
                    previewChaoxingState(now)
                }
            }
            val downloads = remember { previewDownloadHistory(now) }
            var prefs by remember {
                mutableStateOf(
                    UserPreferences(
                        chaoxingDownloadHistory = downloads,
                        ignoredChaoxingCourses = if (mode == "dashboard-ignored" || initialPanel == "settings") setOf("大学物理") else emptySet(),
                        manualDoneTodos = if (mode == "dashboard-manual") mapOf("work:101:w2" to now) else emptyMap(),
                        chaoxingExamSafeMode = mode == "dashboard-exam-safe",
                    ),
                )
            }
            var settingsOpen by remember { mutableStateOf(mode == "dashboard-settings" || initialPanel == "settings") }
            var state by remember { mutableStateOf(baseState) }
            val section = when (initialPanel) {
                "materials" -> DashSection.MATERIALS
                "progress" -> DashSection.PROGRESS
                else -> DashSection.TODO
            }
            val todoFilter = when (initialPanel) {
                "activity" -> DashTodoFilter.ACTIVITY
                "work" -> DashTodoFilter.WORK
                "exam" -> DashTodoFilter.EXAM
                else -> DashTodoFilter.ALL
            }
            val undo = if (initialPanel == "undo" || mode == "dashboard-undo") {
                "work:100:w1" to "第三次实验报告：进程调度"
            } else {
                null
            }
            Box(Modifier.fillMaxSize().background(if (dark) CCDarkColor.Ground else CCColor.Ground)) {
                Column(
                    Modifier
                        .fillMaxSize()
                        .statusBarsPadding()
                        .padding(horizontal = CCSpace.Side, vertical = 12.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        ScreenHeader(title = "学习通", subtitle = chaoxingSubtitle(state, prefs, now), modifier = Modifier.weight(1f))
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            val ignoredCount = prefs.ignoredChaoxingCourses.size
                            androidx.compose.material3.Surface(
                                onClick = { settingsOpen = true },
                                shape = androidx.compose.foundation.shape.RoundedCornerShape(14.dp),
                                color = CCColor.IrisTint,
                            ) {
                                Text(
                                    text = if (ignoredCount > 0) "设置($ignoredCount)" else "设置",
                                    fontSize = 13.sp,
                                    fontWeight = androidx.compose.ui.text.font.FontWeight.SemiBold,
                                    color = CCColor.Iris,
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                )
                            }
                            androidx.compose.material3.Surface(
                                onClick = {},
                                shape = androidx.compose.foundation.shape.RoundedCornerShape(14.dp),
                                color = CCColor.IrisTint,
                            ) {
                                Text(
                                    text = "打开 App",
                                    fontSize = 13.sp,
                                    fontWeight = androidx.compose.ui.text.font.FontWeight.SemiBold,
                                    color = CCColor.Iris,
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                )
                            }
                        }
                    }
                    Spacer(Modifier.height(10.dp))
                    DashboardPanel(
                        state = state,
                        userPrefs = prefs,
                        loading = false,
                        settingsOpen = settingsOpen,
                        onSettingsOpenChange = { settingsOpen = it },
                        onLogin = {},
                        onRefresh = {},
                        onOpenItem = { _, _, _ -> },
                        onLaunchApp = {},
                        onToggleExamSafeMode = { prefs = prefs.copy(chaoxingExamSafeMode = it) },
                        onToggleManualDone = { key -> prefs = prefs.copy(manualDoneTodos = prefs.manualDoneTodos + (key to now)) },
                        onRemoveManualDone = { key -> prefs = prefs.copy(manualDoneTodos = prefs.manualDoneTodos - key) },
                        onSettingsChanged = { next ->
                            prefs = prefs.copy(
                                ignoredChaoxingCourses = next.ignoredCourses,
                                chaoxingAutoLoadActivities = next.autoLoadActivities,
                                chaoxingAutoLoadProgress = next.autoLoadProgress,
                                chaoxingHideNonTaskActivities = next.hideNonTaskActivities,
                            )
                            state = state
                        },
                        onRemoveDownload = { id ->
                            prefs = prefs.copy(chaoxingDownloadHistory = prefs.chaoxingDownloadHistory.filterNot { it.id == id })
                        },
                        onClearDownloads = { prefs = prefs.copy(chaoxingDownloadHistory = emptyList()) },
                        onOpenDownload = {},
                        onLogout = {},
                        initialSection = section,
                        initialTodoFilter = todoFilter,
                        initialUndoToast = undo,
                    )
                }
            }
        }
        showHome -> {
            HomeScreen(
                onOpenChargers = {},
                state = remember { Feed().home() },
                refresh = {},
                study = {},
                notices = {},
                focusRoom = focusRoom,
                onConsumeFocus = { focusRoom = null },
            )
        }
        mode.startsWith("notices") || mode.startsWith("notice-") -> {
            PreviewNotices(mode)
        }
        mode.startsWith("card") -> {
            PreviewCard()
        }
        mode.startsWith("home-") -> {
            PreviewHomeState(mode)
        }
        mode.startsWith("schedule") -> {
            // 课表样例跟随真实本周（锚点周一 = 2026-12-14 为第 16 教学周）；
            // ScheduleTabContent 内部用真实日期，样例周次/考试日期也必须用真实今天，否则考试会被周过滤掉
            val realToday = remember { LocalDate.now(java.time.ZoneId.of("Asia/Shanghai")) }
            val anchorMonday = remember { LocalDate.of(2026, 12, 14) }
            val week = (java.time.temporal.ChronoUnit.WEEKS.between(anchorMonday, realToday.with(java.time.DayOfWeek.MONDAY)).toInt() + 16).coerceIn(1, 18)
            val table = remember {
                previewCourseTable(
                    currentWeek = week,
                    // S5 校准用：fetchedAt 必须是真实时间（否则锚点会落到 1970 年）
                    fetchedAt = System.currentTimeMillis(),
                )
            }
            // S11 三态验证：schedule-empty = 未登录教务；schedule-no-table = 已登录但课表未拉取
            val previewState = remember {
                when (mode) {
                    "schedule-empty" -> StudyUiState()
                    "schedule-no-table" -> StudyUiState(
                        courses = CourseTableData(term = "2026-2027学年 1 学期"),
                        eamsError = "教务同步失败：请检查网络",
                    )
                    else -> StudyUiState(
                        courses = table,
                        // 本周四一场考试：验收「考试直接标进课表」
                        exams = ExamTableData(
                            term = table.term,
                            exams = listOf(
                                ExamItem(
                                    batch = "期末", code = "EE201", name = "电工电子技术",
                                    type = "闭卷",
                                    date = realToday.with(java.time.DayOfWeek.MONDAY).plusDays(3).toString(),
                                    time = "10:00-12:00",
                                    room = "开元工科2-305", seat = "12", status = "正常",
                                ),
                            ),
                            fetchedAt = table.fetchedAt,
                        ),
                    )
                }
            }
            val userPrefs = remember {
                UserPreferences(
                    // 锚点周次固定为锚点周一所属的第 16 周；当前周由 ScheduleTabContent 按真实日期推算
                    weekAnchorWeek = if (mode in setOf("schedule-empty", "schedule-unknown-week")) 0 else 16,
                    weekAnchorMonday = if (mode in setOf("schedule-empty", "schedule-unknown-week")) "" else anchorMonday.toString(),
                )
            }
            var subtitle by remember { mutableStateOf("") }
            var tick by remember { mutableIntStateOf(0) }
            Box(Modifier.fillMaxSize().background(if (dark) CCDarkColor.Ground else CCColor.Ground)) {
                Column(Modifier.fillMaxSize().padding(horizontal = CCSpace.Side, vertical = 12.dp)) {
                    ScreenHeader(title = "课程表", subtitle = subtitle.ifBlank { table.term })
                    ScheduleTabContent(
                        state = previewState,
                        userPrefs = userPrefs,
                        onLogin = {},
                        onRefresh = { tick += 1 },
                        onLocateBuilding = { roomOrBuilding ->
                            focusRoom = roomOrBuilding
                            showHome = true
                        },
                        onSubtitleChange = { subtitle = it },
                    )
                }
            }
        }
        else -> {
            var classroomState by remember {
                mutableStateOf(
                    StudyUiState(
                        classroomMeta = meta,
                        classroomDay = ClassroomDayResult(
                            campus = meta.campus,
                            building = "公教1号楼",
                            date = today.toString(),
                            items = previewRooms(),
                        ),
                    ),
                )
            }
            Box(Modifier.fillMaxSize().background(if (dark) CCDarkColor.Ground else CCColor.Ground)) {
                Column(Modifier.fillMaxSize().padding(horizontal = CCSpace.Side, vertical = 12.dp)) {
                    ScreenHeader(title = "空闲教室", subtitle = "第 16 教学周 · 周二")
                    ClassroomsPanel(
                        state = classroomState,
                        onQuery = { _, building, date, _ ->
                            classroomState = classroomState.copy(
                                classroomDay = classroomState.classroomDay?.copy(
                                    building = building,
                                    date = date,
                                ),
                            )
                        },
                        onClearDay = {},
                        onLoadMeta = { campus ->
                            classroomState = classroomState.copy(
                                classroomMeta = meta.copy(campus = if (campus.isNotBlank()) campus else meta.campus),
                                classroomDay = classroomState.classroomDay?.copy(
                                    building = if (campus == "西苑校区") "西苑1号楼" else "公教1号楼",
                                ),
                            )
                        },
                        onLogin = {},
                        onLocateBuilding = { roomOrBuilding ->
                            focusRoom = roomOrBuilding
                            showHome = true
                        },
                        initialBuilding = "公教1号楼",
                    )
                }
            }
        }
    }
}

// ══════════════════════════════════════════════════════════════════════════
//  P2 第四批验收：通知页 / 校园卡页 / 首页 map-render 合成数据预览
// ══════════════════════════════════════════════════════════════════════════

/** 一个合成通知的锚点日期（相对今天偏移，用于 N-13 分组）。 */
private fun noticeItem(
    source: String,
    sourceName: String,
    id: String,
    title: String,
    daysAgo: Int,
    dept: String = sourceName,
    today: LocalDate = LocalDate.of(2026, 12, 15),
): cn.edu.haust.campusassistant.feature.notices.NoticeItem {
    val date = today.minusDays(daysAgo.toLong()).toString()
    val host = when (source) {
        "jwc" -> "jwc.haust.edu.cn"
        "school", "news" -> "i-haust-edu-cn-s.haust.edu.cn"
        else -> "${source}.haust.edu.cn"
    }
    return cn.edu.haust.campusassistant.feature.notices.NoticeItem(
        source = source,
        sourceName = sourceName,
        id = id,
        title = title,
        date = date,
        dept = dept,
        url = "https://$host/info/1024/$id.htm",
    )
}

/** 合成通知集合：覆盖今天 / 近 7 天 / 更早三组，含已读与未读、学院与核心来源。 */
private fun previewNotices(today: LocalDate = LocalDate.of(2026, 12, 15)): List<cn.edu.haust.campusassistant.feature.notices.NoticeItem> = listOf(
    noticeItem("jwc", "教务处", "9001", "关于 2026-2027 学年第一学期期末考试安排的通知", 0, today = today),
    noticeItem("school", "全校通知", "9002", "关于校园网核心设备维护期间访问异常的说明", 0, today = today),
    noticeItem("rj", "软件学院", "9003", "软件学院 2026 届毕业设计答辩分组名单公布", 1, today = today),
    noticeItem("dx", "信息学院", "9004", "信息工程学院实验室开放预约（第 16 教学周）", 3, today = today),
    noticeItem("news", "校园新闻", "9005", "我校在第十七届“挑战杯”中获佳绩", 6, today = today),
    noticeItem("cl", "材料学院", "9006", "材料科学与工程学院学术讲座通知", 12, today = today),
    noticeItem("jwc", "教务处", "9007", "关于开展本学期教学检查的通知", 30, today = today),
)

private fun previewNoticeBodies(): Map<String, cn.edu.haust.campusassistant.feature.notices.NoticeBody> {
    fun body(id: String, title: String, paras: List<String>, images: List<String> = emptyList(), atts: List<Pair<String, String>> = emptyList()) =
        cn.edu.haust.campusassistant.feature.notices.NoticeBody(
            title = title,
            date = "2026-12-15",
            dept = "教务处",
            paragraphs = paras,
            images = images,
            attachments = atts.map { cn.edu.haust.campusassistant.feature.notices.NoticeAttachment(it.first, it.second) },
            url = "https://jwc.haust.edu.cn/info/1024/$id.htm",
            sourceUrl = "https://jwc.haust.edu.cn/info/1024/$id.htm",
        )
    return mapOf(
        "jwc:9001" to body(
            "9001",
            "关于 2026-2027 学年第一学期期末考试安排的通知",
            paras = listOf(
                "各学院、各相关部门：",
                "根据学校教学工作计划，2026-2027 学年第一学期期末考试将于第 17-18 教学周进行，具体安排见附件。",
                "请各学院及时通知学生登录教务系统查询个人考试时间与考场，携带学生证按时参加考试。",
                "考试期间请严格遵守考场纪律，严禁携带手机等电子设备进入考场。",
            ),
            images = listOf("https://jwc.haust.edu.cn/uploads/exam-arrangement.png"),
            atts = listOf("2026-2027-1 期末考试安排表.pdf" to "https://jwc.haust.edu.cn/files/exam.pdf"),
        ),
        "school:9002" to body(
            "9002",
            "关于校园网核心设备维护期间访问异常的说明",
            paras = listOf("维护时间：12 月 16 日 00:00–06:00。", "维护期间校园网访问可能中断，请提前保存数据。"),
        ),
        "rj:9003" to body("9003", "软件学院 2026 届毕业设计答辩分组名单公布", paras = listOf("答辩时间：12 月 20 日。")),
        "dx:9004" to body("9004", "信息工程学院实验室开放预约（第 16 教学周）", paras = listOf("开放时间见表格。")),
        "news:9005" to body("9005", "我校在第十七届“挑战杯”中获佳绩", paras = listOf("近日，第十七届“挑战杯”落下帷幕。")),
        "cl:9006" to body("9006", "材料科学与工程学院学术讲座通知", paras = listOf("讲座主题：先进材料。")),
        "jwc:9007" to body("9007", "关于开展本学期教学检查的通知", paras = listOf("检查时间：12 月 1 日–12 月 10 日。")),
    )
}

/** 合成正文图片（N-01 验收：让 NoticeImage 走真实 BitmapFactory 解码并显示）。 */
private fun previewPngBytes(): ByteArray? = runCatching {
    val bmp = android.graphics.Bitmap.createBitmap(720, 360, android.graphics.Bitmap.Config.ARGB_8888)
    val canvas = android.graphics.Canvas(bmp)
    canvas.drawColor(android.graphics.Color.rgb(242, 244, 248))
    val paint = android.graphics.Paint().apply {
        color = android.graphics.Color.rgb(85, 72, 217)
        textSize = 44f
        isAntiAlias = true
    }
    canvas.drawText("2026-2027-1 期末考试安排", 70f, 170f, paint)
    paint.color = android.graphics.Color.rgb(31, 31, 36)
    paint.textSize = 28f
    canvas.drawText("第 17–18 教学周 · 具体安排见附件", 70f, 230f, paint)
    val out = java.io.ByteArrayOutputStream()
    bmp.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, out)
    out.toByteArray()
}.getOrNull()

@Composable
private fun PreviewNotices(mode: String) {
    val dark = LocalIsDark.current
    val today = remember { LocalDate.of(2026, 12, 15) }
    val items = remember { previewNotices(today) }
    val bodies = remember { previewNoticeBodies() }
    // 已读：9004/9005/9006/9007 已读，其余未读（覆盖前缀「已读：/未读：」与未读数）
    val readKeys = remember { setOf("dx:9004", "news:9005", "cl:9006", "jwc:9007") }
    val state = remember {
        cn.edu.haust.campusassistant.feature.notices.NoticesUiState(
            items = items,
            busy = false,
            error = null,
            authRequired = false,
            lastSyncedAt = System.currentTimeMillis(),
        )
    }
    val prefs = remember {
        UserPreferences(
            subscribedColleges = listOf("rj", "dx", "cl"),
            readNoticeKeys = readKeys,
        )
    }
    val openKey = when (mode) {
        "notices-detail", "notices-detail-image", "notice-detail" -> "jwc:9001"
        "notices-detail-auth" -> "school:9002"
        else -> null
    }
    Box(
        Modifier
            .fillMaxSize()
            .background(if (dark) CCDarkColor.Ground else CCColor.Ground)
            .statusBarsPadding(),
    ) {
        cn.edu.haust.campusassistant.feature.notices.NoticesContent(
            state = state,
            userPrefs = prefs,
            openNoticeKey = openKey,
            onConsumedOpenKey = {},
            onRequestSchoolLogin = {},
            onRefresh = {},
            onMarkRead = {},
            onMarkAllRead = {},
            onSaveColleges = {},
            loadBody = { item ->
                if (mode == "notices-detail-auth") {
                    cn.edu.haust.campusassistant.feature.notices.NoticeBodyResult.Failure(
                        failure = "auth",
                        message = "请先登录科大 VPN 后查看这条通知。",
                        pageType = "login",
                    )
                } else {
                    val b = bodies[item.key]
                    if (b != null) cn.edu.haust.campusassistant.feature.notices.NoticeBodyResult.Success(b)
                    else cn.edu.haust.campusassistant.feature.notices.NoticeBodyResult.Failure("parse", "未找到正文，可在应用内打开原文查看。", pageType = "content-unmatched")
                }
            },
            loadImage = { url, _ ->
                if (url.contains("exam-arrangement")) previewPngBytes() else null
            },
            initialShowCollegePicker = mode == "notices-picker",
        )
    }
}

@Composable
private fun PreviewCard() {
    val dark = LocalIsDark.current
    val at = remember {
        java.time.LocalDateTime.of(2026, 12, 15, 9, 5)
            .atZone(java.time.ZoneId.systemDefault()).toInstant().toEpochMilli()
    }
    val state = cn.edu.haust.campusassistant.feature.notices.CardUiState(
        info = cn.edu.haust.campusassistant.feature.notices.CardInfo(balance = "86.40", fetchedAt = at),
        busy = false,
        error = null,
        authRequired = false,
        hasCache = true,
    )
    Box(
        Modifier
            .fillMaxSize()
            .background(if (dark) CCDarkColor.Ground else CCColor.Ground)
            .statusBarsPadding(),
    ) {
        cn.edu.haust.campusassistant.feature.notices.CardContent(
            state = state,
            onBack = {},
            onRefresh = {},
            onRequestSchoolLogin = {},
        )
    }
}

@Composable
private fun PreviewHomeState(mode: String) {
    val dark = LocalIsDark.current
    val today = remember { LocalDate.of(2026, 12, 15) }
    val state = remember {
        val now = today.atStartOfDay(java.time.ZoneId.systemDefault()).toInstant().toEpochMilli()
        val study = StudyUiState(courses = previewCourseTable(16, now))
        val noticeItems = previewNotices(today)
        val notices = cn.edu.haust.campusassistant.feature.notices.NoticesUiState(items = noticeItems)
        // 「已全部已读」：所有通知 key 都进 readNoticeKeys → unreadCount = 0（N-10）
        val prefs = if (mode == "home-notice-read") {
            UserPreferences(readNoticeKeys = noticeItems.map { it.key }.toSet())
        } else {
            UserPreferences()
        }
        val fixture = Feed().home(study = study, notices = notices, prefs = prefs, today = today)
        when (mode) {
            "home-v035-focus-idle" -> fixture.copy(
                focus = null, classes = emptyList(), schoolLoggedIn = false, hasSchedule = false,
                refreshingSchedule = false, courseError = null,
            )
            else -> fixture
        }
    }
    val previewState = when (mode) {
        "home-bath", "home-bath-selected", "ds-dark-home" -> HomePreviewState(
            sheetOpen = false,
            expandedPoi = if (mode == "home-bath") HomePoiFilter.BATH else null,
            selectedPlaceId = if (mode == "home-bath-selected") "poi-bath-jiayuan" else null,
        )
        "home-empty-capsule", "home-dock", "home-v035-dock" -> HomePreviewState(sheetOpen = false)
        "home-v035-fastcode" -> HomePreviewState(sheetOpen = false, fastCodeOpen = true)
        "home-class-focus" -> HomePreviewState(sheetOpen = false, focusClass = true)
        "home-notice-read" -> HomePreviewState(sheetOpen = true)
        else -> null
    }
    Box(Modifier.fillMaxSize().background(if (dark) CCDarkColor.Ground else CCColor.Ground)) {
        if (mode == "home-application-web") {
            // 应用内原文：直接渲染正式 CampusInAppWebDialog，URL 用真实存在的教务处公告
            cn.edu.haust.campusassistant.ui.screen.CampusInAppWebDialog(
                url = "https://jwc.haust.edu.cn/tongzhigonggaodetail.jsp?urltype=news.NewsContentUrl&wbtreeid=1101&wbnewsid=19319",
                title = "教务处通知原文",
                cookieJar = remember { CampusCookieJar() },
                onDismiss = {},
            )
        } else {
            HomeScreen(
                onOpenChargers = {},
                state = state,
                refresh = {},
                study = {},
                notices = {},
                onOpenCard = {},
                onOpenNotice = {},
                previewState = previewState,
            )
        }
    }
}


// ══════════════════════════════════════════════════════════════════════════
//  P2 第五批：设计系统 14 条验收预览
// ══════════════════════════════════════════════════════════════════════════

@Composable
private fun PreviewDesignSystem(mode: String) {
    val dark = LocalIsDark.current
    val (canvasTop, canvasRest) = cn.edu.haust.campusassistant.core.design.theme.GlassVisuals.canvasGradient(dark)
    Box(
        Modifier
            .fillMaxSize()
            .background(
                androidx.compose.ui.graphics.Brush.verticalGradient(
                    colorStops = arrayOf(
                        0f to canvasTop,
                        cn.edu.haust.campusassistant.core.design.theme.GlassVisuals.CANVAS_GRADIENT_STOP to canvasRest,
                        1f to canvasRest,
                    ),
                ),
            )
            .statusBarsPadding(),
    ) {
        when (mode) {
            "ds-theme-dialog" -> PreviewThemeDialog()
            "ds-switch" -> PreviewSwitchShowcase()
            "ds-cta-sheet" -> PreviewCtaSheetShowcase(showSheet = true)
            "ds-cta" -> PreviewCtaSheetShowcase(showSheet = false)
            "ds-tabbar" -> PreviewTabBarShowcase()
            "ds-header" -> PreviewHeaderShowcase()
            "ds-dark-home" -> PreviewHomeState("home-notice-read")
            "ds-dark-notices" -> PreviewNotices("notices")
            "ds-dark-workspace" -> PreviewDarkWorkspace()
            "ds-dark-charger" -> PreviewDarkCharger()
            else -> PreviewDesignSystemHome()
        }
    }
}

@Composable
private fun PreviewDesignSystemHome() {
    val dark = LocalIsDark.current
    Column(Modifier.fillMaxSize()) {
        cn.edu.haust.campusassistant.core.design.component.CCPageHeader(
            title = "设计系统",
            subtitle = "P2 第五批 · DS-02..DS-17",
            subAbove = true,
            onRefresh = {},
            onAction = {},
            actionLabel = "更多",
        )
        Column(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = CCSpace.Side),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
        cn.edu.haust.campusassistant.core.design.component.FocusCard(
            badge = "正在上课",
            timeText = "08:00–09:40",
            title = "高等数学 A",
            subtitle = "公教 1-305 · 张老师",
            footer = "今日还有 3 节课",
            showLiveDot = true,
        )
        cn.edu.haust.campusassistant.core.design.component.CCCard(
            modifier = Modifier.fillMaxWidth(),
            contentPadding = 14.dp,
        ) {
            Text(
                "画布渐变：顶部 #F5F6FA → 44% #F2F4F8；深色 #121118 → #0E0D12",
                color = if (dark) CCDarkColor.Ink else CCColor.Ink,
                fontSize = 13.sp,
            )
        }
        }
    }
}

@Composable
private fun PreviewThemeDialog() {
    val app = cn.edu.haust.campusassistant.ui.screen.campus()
    val scope = rememberCoroutineScope()
    val prefs by app.prefs.preferences.collectAsState(initial = UserPreferences())
    var open by remember { mutableStateOf(true) }
    val dark = LocalIsDark.current
    Column(Modifier.fillMaxSize()) {
        cn.edu.haust.campusassistant.core.design.component.CCPageHeader(
            title = "外观与主题",
            subtitle = "主题顺序：浅色 / 深色 / 跟随系统 · 点击不关闭弹窗",
            subAbove = false,
        )
        Column(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = CCSpace.Side),
        ) {
            if (!open) {
                androidx.compose.material3.TextButton(onClick = { open = true }) { Text("重新打开主题弹窗") }
            }
        }
    }
    if (open) {
        androidx.compose.material3.AlertDialog(
            onDismissRequest = { open = false },
            title = { Text("外观与主题") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("选择适合现在的色调，所有页面即时更新。", fontSize = 13.sp)
                    cn.edu.haust.campusassistant.core.datastore.ThemeMode.pickerOrder.forEach { mode ->
                        cn.edu.haust.campusassistant.core.design.component.CCSettingRow(
                            title = mode.label,
                            value = if (prefs.themeMode == mode) "已选中" else null,
                            icon = when (mode) {
                                cn.edu.haust.campusassistant.core.datastore.ThemeMode.LIGHT -> CCIcons.Sun
                                cn.edu.haust.campusassistant.core.datastore.ThemeMode.DARK -> CCIcons.Moon
                                else -> CCIcons.Monitor
                            },
                            onClick = { scope.launch { app.prefs.setThemeMode(mode) } },
                        )
                    }
                    Text("液态玻璃质感（低配或省电时可切换为轻量模式）", fontSize = 13.sp)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        cn.edu.haust.campusassistant.core.design.component.CCGlassButton(
                            onClick = { scope.launch { app.prefs.setGlassMode(cn.edu.haust.campusassistant.core.datastore.GlassMode.REFRACTION) } },
                            text = "液态折射",
                            icon = CCIcons.Sparkles,
                            modifier = Modifier.weight(1f),
                            variant = cn.edu.haust.campusassistant.core.design.component.CCGlassVariant.Secondary,
                        )
                        cn.edu.haust.campusassistant.core.design.component.CCGlassButton(
                            onClick = { scope.launch { app.prefs.setGlassMode(cn.edu.haust.campusassistant.core.datastore.GlassMode.LITE) } },
                            text = "轻量流畅",
                            icon = CCIcons.Bolt,
                            modifier = Modifier.weight(1f),
                            variant = cn.edu.haust.campusassistant.core.design.component.CCGlassVariant.Secondary,
                        )
                    }
                }
            },
            confirmButton = {
                androidx.compose.material3.TextButton(onClick = { open = false }) { Text("关闭") }
            },
        )
    }
    if (dark) {
        Box(Modifier.size(1.dp)) { Text("", fontSize = 1.sp) }
    }
}

@Composable
private fun PreviewSwitchShowcase() {
    val dark = LocalIsDark.current
    var a by remember { mutableStateOf(true) }
    var b by remember { mutableStateOf(false) }
    var seg by remember { mutableStateOf("日") }
    Column(Modifier.fillMaxSize()) {
        cn.edu.haust.campusassistant.core.design.component.CCPageHeader(
            title = "开关 / 分段",
            subtitle = "浅关 rgba(148,163,184,.34) / 浅开 #546fc6 · 深关 rgba(255,255,255,.16) / 深开 #5b78c7",
            subAbove = false,
        )
        Column(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = CCSpace.Side),
            verticalArrangement = Arrangement.spacedBy(18.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                cn.edu.haust.campusassistant.core.design.component.CCSwitch(
                    checked = a, onChange = { a = it }, label = "开启推送（开）",
                )
                Text(if (a) "已开启" else "已关闭", color = if (dark) CCDarkColor.Ink else CCColor.Ink)
            }
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                cn.edu.haust.campusassistant.core.design.component.CCSwitch(
                    checked = b, onChange = { b = it }, label = "开启推送（关）",
                )
                Text(if (b) "已开启" else "已关闭", color = if (dark) CCDarkColor.Ink else CCColor.Ink)
            }
            cn.edu.haust.campusassistant.core.design.component.CCSegmented(
                options = listOf("日" to "日", "周" to "周"),
                selected = seg,
                onSelect = { seg = it },
                modifier = Modifier.fillMaxWidth(),
            )
            cn.edu.haust.campusassistant.core.design.component.CCSegmented(
                options = listOf("全部" to "全部", "未读" to "未读", "教务处" to "教务处", "全校" to "全校"),
                selected = "全部",
                onSelect = {},
                modifier = Modifier.fillMaxWidth(),
                size = cn.edu.haust.campusassistant.core.design.component.CCSegmentSize.Sm,
            )
        }
    }
}

@Composable
private fun PreviewCtaSheetShowcase(showSheet: Boolean) {
    var open by remember { mutableStateOf(showSheet) }
    val dark = LocalIsDark.current
    Column(Modifier.fillMaxSize()) {
        cn.edu.haust.campusassistant.core.design.component.CCPageHeader(
            title = "CTA / 选择抽屉",
            subtitle = "玻璃材质 · --ag-cta-bg · blur(22px) 近似",
            subAbove = false,
        )
        Column(
            Modifier
                .fillMaxWidth()
                .weight(1f)
                .padding(horizontal = CCSpace.Side)
                .navigationBarsPadding()
                .padding(bottom = 14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (!open) {
                androidx.compose.material3.TextButton(onClick = { open = true }) { Text("重新打开选择抽屉") }
            }
            Box(Modifier.weight(1f))
            cn.edu.haust.campusassistant.core.design.component.CCFloatingCta(
                label = "测试实时活动",
                icon = CCIcons.Bolt,
                onClick = {},
            )
        }
    }
    cn.edu.haust.campusassistant.core.design.component.CCActionSheet(
        open = open,
        title = "选择外观",
        subtitle = "设置保存在本机，跟随系统会自动响应设备主题",
        options = listOf(
            cn.edu.haust.campusassistant.core.design.component.CCActionOption("light", "浅色", "明亮清爽"),
            cn.edu.haust.campusassistant.core.design.component.CCActionOption("dark", "深色", "夜间护眼"),
            cn.edu.haust.campusassistant.core.design.component.CCActionOption("system", "跟随系统", "自动切换"),
        ),
        value = if (dark) "dark" else "light",
        onSelect = {},
        onClose = { open = false },
    )
}

@Composable
private fun PreviewTabBarShowcase() {
    var index by remember { mutableIntStateOf(0) }
    val dark = LocalIsDark.current
    Box(
        Modifier
            .fillMaxSize()
            .padding(horizontal = CCSpace.Side, vertical = 14.dp),
        contentAlignment = Alignment.BottomCenter,
    ) {
        cn.edu.haust.campusassistant.core.design.component.GlassTabBar(
            items = listOf(
                cn.edu.haust.campusassistant.core.design.component.TabItem("首页", CCIcons.Home),
                cn.edu.haust.campusassistant.core.design.component.TabItem("学习通", CCIcons.Book),
                cn.edu.haust.campusassistant.core.design.component.TabItem("资料", CCIcons.Folder),
                cn.edu.haust.campusassistant.core.design.component.TabItem("充电桩", CCIcons.Bolt),
                cn.edu.haust.campusassistant.core.design.component.TabItem("我的", CCIcons.User),
            ),
            selectedIndex = index,
            onSelect = { index = it },
        )
    }
    Box(Modifier.padding(16.dp)) {
        Text(
            "底栏拖拽切页：左右滑动试一下",
            color = if (dark) CCDarkColor.Ink else CCColor.Ink,
            fontSize = 13.sp,
        )
    }
}

@Composable
private fun PreviewHeaderShowcase() {
    val dark = LocalIsDark.current
    Column(Modifier.fillMaxSize()) {
        cn.edu.haust.campusassistant.core.design.component.CCPageHeader(
            title = "校园通知",
            subtitle = "3 条未读",
            subAbove = false,
            onBack = {},
            onRefresh = {},
            onAction = {},
            actionLabel = "更多",
            actionDot = true,
        )
        Column(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = CCSpace.Side),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            cn.edu.haust.campusassistant.core.design.component.CCPageHeader(
                title = "首页",
                subtitle = "2026-12-15 周二",
                subAbove = true,
                onRefresh = {},
            )
            Text(
                "标题 19.8sp（根页 26.4sp）/ 副标题 12.5sp / 圆钮 40dp 玻璃",
                color = if (dark) CCDarkColor.Ink else CCColor.Ink,
                fontSize = 12.sp,
            )
        }
    }
}

@Composable
private fun PreviewDarkWorkspace() {
    val dark = LocalIsDark.current
    Column(Modifier.fillMaxSize()) {
        cn.edu.haust.campusassistant.core.design.component.CCPageHeader(
            title = "学习通",
            subtitle = "深色模式 · 2026-2027 学年 1 学期",
            subAbove = false,
            onRefresh = {},
        )
        Column(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = CCSpace.Side),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Surface(
                color = cn.edu.haust.campusassistant.core.design.token.CCThemeColor.irisTint,
            ) {
                Text(
                    "学习通",
                    color = cn.edu.haust.campusassistant.core.design.token.CCThemeColor.iris,
                    fontSize = 13.sp,
                    fontWeight = androidx.compose.ui.text.font.FontWeight.SemiBold,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                )
            }
            Surface(color = if (dark) CCDarkColor.Chip else CCColor.Chip) {
                Text(
                    "第 16 教学周",
                    color = if (dark) CCDarkColor.Ink else CCColor.Ink,
                    fontSize = 13.sp,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                )
            }
        }
        cn.edu.haust.campusassistant.core.design.component.CCCard(
            modifier = Modifier.fillMaxWidth(),
            contentPadding = 14.dp,
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    "深色下品牌色改用 CCDarkColor.Iris",
                    color = cn.edu.haust.campusassistant.core.design.token.CCThemeColor.iris,
                    fontSize = 15.sp,
                    fontWeight = androidx.compose.ui.text.font.FontWeight.Bold,
                )
                Text(
                    "浅色 #5548d9 落在 #1C1B22 上对比度仅 2.7:1；深色 #8f85ff 达到 5.2:1",
                    color = if (dark) CCDarkColor.Grey else CCColor.Grey,
                    fontSize = 12.5.sp,
                )
            }
        }
        Surface(
            color = cn.edu.haust.campusassistant.core.design.token.CCThemeColor.chargingBg,
            shape = RoundedCornerShape(16.dp),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Text(
                "本周有 2 组课程冲突",
                color = cn.edu.haust.campusassistant.core.design.token.CCThemeColor.chargingText,
                fontSize = 13.sp,
                fontWeight = androidx.compose.ui.text.font.FontWeight.Bold,
                modifier = Modifier.padding(14.dp),
            )
        }
        }
    }
}

@Composable
private fun PreviewDarkCharger() {
    val dark = LocalIsDark.current
    Column(Modifier.fillMaxSize()) {
        cn.edu.haust.campusassistant.core.design.component.CCPageHeader(
            title = "充电桩",
            subtitle = "开元校区 · 3 个站点",
            subAbove = false,
            onBack = {},
            onRefresh = {},
        )
        Column(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = CCSpace.Side),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            listOf(
                Triple("17", "空闲", CCColor.Available),
                Triple("23", "充电中", CCColor.Charging),
                Triple("2", "故障", CCColor.Fault),
            ).forEach { (num, label, color) ->
                Surface(
                    color = color.copy(alpha = 0.14f),
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.weight(1f),
                ) {
                    Column(
                        Modifier.padding(12.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Text(num, color = color, fontSize = 24.sp, fontWeight = androidx.compose.ui.text.font.FontWeight.Bold)
                        Text(label, color = if (dark) CCDarkColor.Grey else CCColor.Grey, fontSize = 11.5.sp)
                    }
                }
            }
        }
        cn.edu.haust.campusassistant.core.design.component.CCCard(
            modifier = Modifier.fillMaxWidth(),
            contentPadding = 14.dp,
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    "公教 1 号楼充电站",
                    color = if (dark) CCDarkColor.Ink else CCColor.Ink,
                    fontSize = 16.sp,
                    fontWeight = androidx.compose.ui.text.font.FontWeight.Bold,
                )
                Text(
                    "距你 120 米 · 01–10 号口",
                    color = if (dark) CCDarkColor.Grey else CCColor.Grey,
                    fontSize = 12.5.sp,
                )
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        "01 空闲",
                        color = cn.edu.haust.campusassistant.core.design.token.CCThemeColor.availableText,
                        fontSize = 11.5.sp,
                        modifier = Modifier
                            .clip(RoundedCornerShape(999.dp))
                            .background(cn.edu.haust.campusassistant.core.design.token.CCThemeColor.availableBg)
                            .padding(horizontal = 8.dp, vertical = 3.dp),
                    )
                    Text(
                        "02 充电中",
                        color = cn.edu.haust.campusassistant.core.design.token.CCThemeColor.chargingText,
                        fontSize = 11.5.sp,
                        modifier = Modifier
                            .clip(RoundedCornerShape(999.dp))
                            .background(cn.edu.haust.campusassistant.core.design.token.CCThemeColor.chargingBg)
                            .padding(horizontal = 8.dp, vertical = 3.dp),
                    )
                }
            }
        }
        }
    }
}

@Composable
private fun PreviewCharger(mode: String) {
    val dark = LocalIsDark.current
    val (canvasTop, canvasRest) = cn.edu.haust.campusassistant.core.design.theme.GlassVisuals.canvasGradient(dark)
    val qianyuanKey = "zzsx|河科大开元校区乾园8|27"
    val jingyuanKey = "zzsx|河科大开元校区菁园12|31"
    val previewDevices = remember {
        val elapsedForFirst = listOf(265, 210, 120, 45, 195, 50, 60, 145, 225, 35)
        fun connectorsOf(sid: String, elapsedList: List<Int>, freeIndex: Int = -1) = (0..9).map { idx ->
            cn.edu.haust.campusassistant.core.common.ChargeCore.ConnectorRef(
                stationId = sid,
                connectorId = idx.toString(),
                status = if (idx == freeIndex) "AVAILABLE" else "CHARGING",
                elapsedMinutes = if (idx == freeIndex) 0 else elapsedList[idx % elapsedList.size],
                power = null,
                chargingSince = if (idx == 4) "2026-12-15T10:27:00+08:00" else null,
            )
        }
        listOf(
            cn.edu.haust.campusassistant.core.common.ChargeRows.DeviceRow(
                provider = "zzsx",
                stationId = "SGR00000322",
                rawName = "河科大开元校区乾园8",
                areaId = "27",
                zone = "north",
                totalPorts = 10,
                freePorts = 0,
                chargingPorts = 10,
                maxElapsedMinutes = 265,
                distanceMeters = 65.0,
                connectors = listOf(
                    cn.edu.haust.campusassistant.core.common.ChargeCore.ConnectorRef("SGR00000322", "0", "CHARGING", 265, null),
                    cn.edu.haust.campusassistant.core.common.ChargeCore.ConnectorRef("SGR00000322", "1", "CHARGING", 215, null),
                    cn.edu.haust.campusassistant.core.common.ChargeCore.ConnectorRef("SGR00000322", "2", "CHARGING", 115, null),
                    cn.edu.haust.campusassistant.core.common.ChargeCore.ConnectorRef("SGR00000322", "3", "CHARGING", 55, null),
                    cn.edu.haust.campusassistant.core.common.ChargeCore.ConnectorRef("SGR00000322", "4", "CHARGING", 256, null, "2026-12-15T10:27:00+08:00"),
                    cn.edu.haust.campusassistant.core.common.ChargeCore.ConnectorRef("SGR00000322", "5", "CHARGING", 40, null),
                    cn.edu.haust.campusassistant.core.common.ChargeCore.ConnectorRef("SGR00000322", "6", "CHARGING", 45, null),
                    cn.edu.haust.campusassistant.core.common.ChargeCore.ConnectorRef("SGR00000322", "7", "CHARGING", 145, null),
                    cn.edu.haust.campusassistant.core.common.ChargeCore.ConnectorRef("SGR00000322", "8", "CHARGING", 225, null),
                    cn.edu.haust.campusassistant.core.common.ChargeCore.ConnectorRef("SGR00000322", "9", "CHARGING", 30, null),
                ),
                jumpName = "中州充电",
                jumpAppId = "wx0000000000000001",
                online = true,
            ),
            cn.edu.haust.campusassistant.core.common.ChargeRows.DeviceRow(
                provider = "zzsx",
                stationId = "SGR00000321",
                rawName = "河科大开元校区乾园8",
                areaId = "27",
                zone = "north",
                totalPorts = 10,
                freePorts = 0,
                chargingPorts = 10,
                maxElapsedMinutes = 240,
                distanceMeters = 65.0,
                connectors = connectorsOf("SGR00000321", elapsedForFirst),
                jumpName = "中州充电",
                jumpAppId = "wx0000000000000001",
                online = true,
            ),
        ) + (320 downTo 313).map { num ->
            val sid = "SGR00000$num"
            val zone = if (num <= 315) "south" else "north"
            val freeIdx = if (num == 313) 0 else -1
            cn.edu.haust.campusassistant.core.common.ChargeRows.DeviceRow(
                provider = "zzsx",
                stationId = sid,
                rawName = "河科大开元校区乾园8",
                areaId = "27",
                zone = zone,
                totalPorts = 10,
                freePorts = if (freeIdx >= 0) 1 else 0,
                chargingPorts = if (freeIdx >= 0) 9 else 10,
                maxElapsedMinutes = 200,
                distanceMeters = 68.0,
                connectors = connectorsOf(sid, elapsedForFirst, freeIdx),
                jumpName = "中州充电",
                jumpAppId = "wx0000000000000001",
                online = true,
            )
        }
    }
    val qianyuanRow = remember {
        cn.edu.haust.campusassistant.core.common.ChargeRows.Row(
            key = qianyuanKey,
            provider = "zzsx",
            providerName = "双新电器",
            name = "乾园8号楼",
            rawName = "河科大开元校区乾园8",
            areaId = "27",
            zone = null,
            zoneLabel = null,
            stationIds = previewDevices.map { it.stationId },
            deviceCount = 10,
            totalPorts = 100,
            freePorts = 1,
            chargingPorts = 99,
            maxElapsedMinutes = 265,
            distanceMeters = 65.0,
            lat = 34.602,
            lng = 112.422,
            connectors = emptyList(),
            jumpName = "中州充电",
            jumpAppId = "wx0000000000000001",
            online = true,
            full = false,
        )
    }
    val allPreviewRows = remember {
        val jingyuan12 = cn.edu.haust.campusassistant.core.common.ChargeRows.Row(
            key = jingyuanKey,
            provider = "zzsx",
            providerName = "双新电器",
            name = "菁园12号楼",
            rawName = "河科大开元校区菁园12",
            areaId = "31",
            zone = null,
            zoneLabel = null,
            stationIds = listOf("SGR00000401"),
            deviceCount = 5,
            totalPorts = 50,
            freePorts = 2,
            chargingPorts = 48,
            maxElapsedMinutes = 180,
            distanceMeters = 838.0,
            lat = 34.597,
            lng = 112.413,
            connectors = emptyList(),
            jumpName = "中州充电",
            jumpAppId = "wx0000000000000001",
            online = true,
            full = false,
        )
        val extraFree = (1..57).map { idx ->
            cn.edu.haust.campusassistant.core.common.ChargeRows.Row(
                key = "zzsx|free-$idx|$idx",
                provider = "zzsx",
                providerName = "双新电器",
                name = "示例站点 $idx",
                rawName = "示例站点 $idx",
                areaId = "$idx",
                zone = null,
                zoneLabel = null,
                stationIds = listOf("DEV$idx"),
                deviceCount = 2,
                totalPorts = 20,
                freePorts = 6,
                chargingPorts = 14,
                maxElapsedMinutes = 90,
                distanceMeters = 900.0 + idx,
                lat = null,
                lng = null,
                connectors = emptyList(),
                jumpName = "中州充电",
                jumpAppId = null,
                online = true,
                full = false,
            )
        }
        val extraFull = (1..22).map { idx ->
            cn.edu.haust.campusassistant.core.common.ChargeRows.Row(
                key = "zzsx|full-$idx|$idx",
                provider = "zzsx",
                providerName = "双新电器",
                name = "满载站点 $idx",
                rawName = "满载站点 $idx",
                areaId = "f$idx",
                zone = null,
                zoneLabel = null,
                stationIds = listOf("FULL$idx"),
                deviceCount = 2,
                totalPorts = 20,
                freePorts = 0,
                chargingPorts = 10,
                maxElapsedMinutes = 120,
                distanceMeters = 1200.0 + idx,
                lat = null,
                lng = null,
                connectors = emptyList(),
                jumpName = "中州充电",
                jumpAppId = null,
                online = true,
                full = true,
            )
        }
        listOf(qianyuanRow, jingyuan12) + extraFree + extraFull
    }
    var filter by remember { mutableStateOf("all") }
    var sort by remember { mutableStateOf(cn.edu.haust.campusassistant.core.common.ChargeCore.SortMode.DISTANCE) }
    var query by remember { mutableStateOf("") }
    var favs by remember { mutableStateOf(emptySet<String>()) }
    var subs by remember { mutableStateOf(mapOf(qianyuanKey to "乾园8号楼")) }

    Box(
        Modifier
            .fillMaxSize()
            .background(
                androidx.compose.ui.graphics.Brush.verticalGradient(
                    colorStops = arrayOf(
                        0f to canvasTop,
                        cn.edu.haust.campusassistant.core.design.theme.GlassVisuals.CANVAS_GRADIENT_STOP to canvasRest,
                        1f to canvasRest,
                    ),
                ),
            )
            .statusBarsPadding()
            .navigationBarsPadding(),
    ) {
        when (mode) {
            "charger-list" -> cn.edu.haust.campusassistant.ui.screen.ChargerListContent(
                title = "充电桩",
                allRows = allPreviewRows,
                visibleRows = allPreviewRows,
                deviceCount = 174,
                totalPorts = 1752,
                freePorts = 368,
                chargingPorts = 1282,
                loading = false,
                error = null,
                isLocalCache = false,
                isBackendStale = true,
                syncClock = "14:43",
                ageSec = 19,
                favorites = favs,
                subscriptions = subs,
                notifyDisabled = false,
                busyKey = null,
                liveStatus = cn.edu.haust.campusassistant.core.common.ChargeLiveIsland.Status(
                    supported = true,
                    sdkInt = 36,
                    notificationsEnabled = true,
                    permissionGranted = true,
                    promotedAllowed = true,
                    backgroundPollEnabled = true,
                ),
                onlyMode = false,
                filter = filter,
                onFilterChange = { filter = it },
                sort = sort,
                onSortChange = { sort = it },
                query = query,
                onQueryChange = { query = it },
                userLocation = null,
                locating = false,
                onLocate = {},
                onBack = {},
                onRefresh = {},
                onOpenBgGuide = {},
                onOpenStation = {},
                onToggleFavorite = { r -> favs = if (r.key in favs) favs - r.key else favs + r.key },
                onToggleSubscribe = { r -> subs = if (r.key in subs) subs - r.key else subs + (r.key to r.name) },
            )
            "charger-station" -> cn.edu.haust.campusassistant.ui.screen.StationDetailScreenV2(
                row = qianyuanRow,
                detail = cn.edu.haust.campusassistant.ui.screen.ChargeBackendDetail(
                    row = qianyuanRow,
                    devices = previewDevices,
                    totalPorts = 100,
                    freePorts = 1,
                    chargingPorts = 99,
                    generatedAt = "2026-12-15T14:43:00+08:00",
                ),
                loading = false,
                error = "",
                favorites = favs,
                subscriptions = subs,
                notifyDisabled = false,
                busy = false,
                onBack = {},
                onRefresh = {},
                onToggleFavorite = { favs = if (qianyuanKey in favs) favs - qianyuanKey else favs + qianyuanKey },
                onToggleSubscribe = { subs = if (qianyuanKey in subs) subs - qianyuanKey else subs + (qianyuanKey to "乾园8号楼") },
                onOpenPort = { _, _ -> },
                toast = {},
            )
            "charger-port" -> cn.edu.haust.campusassistant.ui.screen.PortDetailScreenV2(
                row = qianyuanRow,
                deviceId = "SGR00000322",
                connector = previewDevices.first().connectors[4],
                subscriptions = subs,
                notifyDisabled = false,
                liveStatus = cn.edu.haust.campusassistant.core.common.ChargeLiveIsland.Status(
                    supported = true,
                    sdkInt = 36,
                    notificationsEnabled = true,
                    permissionGranted = true,
                    promotedAllowed = true,
                ),
                liveBusy = false,
                onBack = {},
                onRefresh = {},
                onTogglePortNotify = {},
                onToggleLive = {},
                onOpenPromotedGuide = {},
                toast = {},
            )
        }
    }
}
