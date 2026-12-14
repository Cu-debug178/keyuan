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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import top.qianze.campus.Feed
import top.qianze.campus.core.design.component.ScreenHeader
import top.qianze.campus.core.design.theme.CampusChargeTheme
import top.qianze.campus.core.design.theme.LocalIsDark
import top.qianze.campus.core.design.token.CCColor
import top.qianze.campus.core.design.token.CCDarkColor
import top.qianze.campus.core.design.token.CCSpace
import top.qianze.campus.feature.study.ClassroomDayResult
import top.qianze.campus.feature.study.ClassroomMeta
import top.qianze.campus.feature.study.ClassroomParser
import top.qianze.campus.feature.study.ClassroomSlotItem
import top.qianze.campus.feature.study.ClassroomWeek
import top.qianze.campus.feature.study.ClassroomsPanel
import top.qianze.campus.feature.study.StudyUiState
import top.qianze.campus.ui.screen.home.HomeScreen
import java.time.LocalDate

/**
 * **仅 debug 构建**的验收预览页（`src/debug`，不会进 release APK）。
 *
 * 为什么需要它：空闲教室数据来自 `idle-classroom.haust.edu.cn`，必须走河科大统一身份
 * 认证拿 `X-Id-Token`，本机无真实学号凭据 → 模拟器上只能看到登录引导，无法对
 * C1–C10 的界面（多选节次、连空段、楼层分组、busy 分组、定位楼栋）做真实截图。
 *
 * 本页把**同一套正式组件**（`ClassroomsPanel`、`HomeScreen`）挂到合成教室数据上，
 * 渲染路径与线上完全一致；截图用于验收布局与算法输出，不冒充线上数据。
 *
 * 点击任一教室行会走真实回调 [ClassroomsPanel.onLocateBuilding] → 切到 [HomeScreen]
 * 并用 `focusRoom` 选中对应楼栋，复现 C4「点教室 → 回首页 3D 地图定位楼栋」全链路。
 *
 * 用法：`adb shell am start -n top.qianze.campus/.debug.PreviewActivity --es mode classrooms`
 */
class PreviewActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        val initialMode = intent.getStringExtra("mode").orEmpty().ifBlank { "classrooms" }
        setContent {
            CampusChargeTheme(darkTheme = false) {
                PreviewContent(initialMode)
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
        // 全天空闲（1 楼）
        r("公教1-101", listOf(true, true, true, true, true), seat = 180),
        // 连空 1-2、3-4 节（2 楼，span=2）
        r("公教1-201", listOf(true, true, false, false, false)),
        // 仅 1-2 节空闲（3 楼，span=1）
        r("公教1-305", listOf(true, false, false, false, false), type = "智慧教室", seat = 60),
        // 5-8 节连空（4 楼，span=2）
        r("公教1-402", listOf(false, false, true, true, false), seat = 90),
        // 今日有课（busy）
        r("公教1-103", listOf(false, false, false, false, false), seat = 200),
        // 仅 5-6、7-8、9-10 节空（busy：otherLabel 前 2 个 + 等）
        r("公教1-205", listOf(false, false, true, true, true)),
        // 仅 3-4 节空（busy）
        r("公教1-108", listOf(false, true, false, false, false)),
    )
}

@Composable
private fun PreviewContent(mode: String) {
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
    // 点教室行后进入首页分支并停留（focusRoom 被消费后不能退回教室面板）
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
                        // C4 全链路：点教室行 → 这里接收「校区 楼栋 教室」→ 首页地图 focusRoom 选中楼栋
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
