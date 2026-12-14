package top.qianze.campus.debug

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import top.qianze.campus.Feed
import top.qianze.campus.core.datastore.UserPreferences
import top.qianze.campus.core.design.component.ScreenHeader
import top.qianze.campus.core.design.theme.CampusChargeTheme
import top.qianze.campus.core.design.theme.LocalIsDark
import top.qianze.campus.core.design.token.CCColor
import top.qianze.campus.core.design.token.CCDarkColor
import top.qianze.campus.core.design.token.CCSpace
import top.qianze.campus.feature.study.BellSchedule
import top.qianze.campus.feature.study.ClassroomDayResult
import top.qianze.campus.feature.study.ClassroomMeta
import top.qianze.campus.feature.study.ClassroomParser
import top.qianze.campus.feature.study.ClassroomSlotItem
import top.qianze.campus.feature.study.ClassroomWeek
import top.qianze.campus.feature.study.ClassroomsPanel
import top.qianze.campus.feature.study.CourseItem
import top.qianze.campus.feature.study.CourseSlot
import top.qianze.campus.feature.study.CourseTableData
import top.qianze.campus.feature.study.ScheduleTabContent
import top.qianze.campus.feature.study.StudyUiState
import top.qianze.campus.ui.screen.home.HomeScreen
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
 * - `adb shell am start -n top.qianze.campus/.debug.PreviewActivity --es mode classrooms`
 * - `adb shell am start -n top.qianze.campus/.debug.PreviewActivity --es mode schedule --es view week`
 * - `--es mode schedule-empty`（未登录教务）/ `--es mode schedule-no-table`（课表未拉取）
 * - `adb shell am start -n top.qianze.campus/.debug.PreviewActivity --es mode home-focus`
 */
class PreviewActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        val initialMode = intent.getStringExtra("mode").orEmpty().ifBlank { "classrooms" }
        val initialView = intent.getStringExtra("view").orEmpty().ifBlank { "day" }
        setContent {
            CampusChargeTheme(darkTheme = false) {
                PreviewContent(initialMode, initialView)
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
private fun previewCourseTable(currentWeek: Int, fetchedAt: Long): CourseTableData = CourseTableData(
    term = "2026-2027学年 1 学期",
    currentWeek = currentWeek,
    fetchedAt = fetchedAt,
    courses = listOf(
        CourseItem(
            no = "1", code = "MA101", name = "高等数学", teacher = "张教授", credits = "5.0",
            weeks = "1-16周", category = "公共基础", examType = "考试",
            slots = listOf(
                // 断节：1、3 节 → 拆成 [1,1] 与 [3,3]
                CourseSlot("1-16周", 1, listOf(1, 3), "开元公教1-101"),
                // 与「大学英语」重叠 → 冲突
                CourseSlot("1-16周", 1, listOf(5, 6), "开元公教1-101"),
            ),
        ),
        CourseItem(
            no = "2", code = "EN102", name = "大学英语", teacher = "李老师", credits = "3.0",
            weeks = "1-16周", category = "公共基础",
            slots = listOf(CourseSlot("1-16周", 1, listOf(5, 6), "开元公教2-201")),
        ),
        CourseItem(
            no = "3", code = "EE201", name = "电工电子技术", teacher = "王老师", credits = "4.0",
            weeks = "1-16周", category = "专业必修",
            slots = listOf(CourseSlot("1-16周", 2, listOf(3, 4), "开元工科2-305")),
        ),
        CourseItem(
            no = "4", code = "PE100", name = "体育（排球）", teacher = "赵老师", credits = "1.0",
            weeks = "1-16周", category = "公共基础",
            slots = listOf(CourseSlot("1-16周", 3, listOf(7, 8), "开元体育馆")),
        ),
        CourseItem(
            no = "5", code = "PL301", name = "马克思主义基本原理", teacher = "陈老师", credits = "3.0",
            weeks = "1-16周", category = "思政必修",
            slots = listOf(CourseSlot("1-16周", 4, listOf(1, 2), "开元文科1-105")),
        ),
        CourseItem(
            no = "6", code = "ME210", name = "工程制图", teacher = "刘老师", credits = "3.0",
            weeks = "1-16周", category = "专业必修",
            slots = listOf(CourseSlot("1-16周", 5, listOf(9, 10), "开元工科2-108")),
        ),
        // 周六有课 → 触发「5/7 天」提示点
        CourseItem(
            no = "7", code = "MA102", name = "线性代数", teacher = "张教授", credits = "2.0",
            weeks = "1-16周", category = "公共基础",
            slots = listOf(CourseSlot("1-16周", 6, listOf(1, 2), "开元公教1-205")),
        ),
    ),
    labs = listOf(
        mapOf(
            "课程名称" to "大学物理",
            "实验项目" to "示波器的使用",
            "指导教师" to "孙老师",
            "实验地点" to "物理实验中心 201",
            "周次" to "3-16周",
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
private fun PreviewContent(mode: String, initialView: String) {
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
    var showHome by remember { mutableStateOf(mode == "home-focus") }
    when {
        showHome -> {
            HomeScreen(
                onOpenChargers = {},
                onOpenMap = {},
                state = remember { Feed().home() },
                refresh = {},
                study = {},
                notices = {},
                focusRoom = focusRoom,
                onConsumeFocus = { focusRoom = null },
            )
        }
        mode.startsWith("schedule") -> {
            // 合成一个「第 16 教学周」的课表：锚点周一 = 2026-12-14
            val week = 16
            val table = remember {
                previewCourseTable(
                    currentWeek = week,
                    // S5 校准用：fetchedAt 必须是真实时间（否则锚点会落到 1970 年）
                    fetchedAt = today.atStartOfDay(java.time.ZoneId.systemDefault()).toInstant().toEpochMilli(),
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
                    else -> StudyUiState(courses = table)
                }
            }
            var viewMode by remember { mutableStateOf(if (initialView == "week") "week" else "day") }
            var userPrefs by remember {
                mutableStateOf(
                    UserPreferences(
                        weekAnchorWeek = if (mode == "schedule-empty") 0 else week,
                        weekAnchorMonday = if (mode == "schedule-empty") "" else "2026-12-14",
                        scheduleWeekendPref = if (mode == "schedule-weekends") "7" else "auto",
                        scheduleViewMode = viewMode,
                    ),
                )
            }
            var subtitle by remember { mutableStateOf("") }
            var tick by remember { mutableIntStateOf(0) }
            Box(Modifier.fillMaxSize().background(if (dark) CCDarkColor.Ground else CCColor.Ground)) {
                Column(Modifier.fillMaxSize().padding(horizontal = CCSpace.Side, vertical = 12.dp)) {
                    ScreenHeader(title = "课表", subtitle = subtitle.ifBlank { table.term })
                    ScheduleTabContent(
                        state = previewState,
                        userPrefs = userPrefs,
                        onLogin = {},
                        onRefresh = { tick += 1 },
                        onLocateBuilding = { roomOrBuilding ->
                            focusRoom = roomOrBuilding
                            showHome = true
                        },
                        viewMode = viewMode,
                        onViewModeChange = { viewMode = it },
                        onSubtitleChange = { subtitle = it },
                        onPersistWeekendPref = { pref ->
                            userPrefs = userPrefs.copy(scheduleWeekendPref = pref)
                        },
                        onPersistWeekAnchor = { _, _ -> },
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
