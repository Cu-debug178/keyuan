package top.qianze.campus.feature.study

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.RadioButtonUnchecked
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch
import kotlinx.coroutines.delay
import top.qianze.campus.core.datastore.AppPrefs
import top.qianze.campus.core.datastore.UserPreferences
import top.qianze.campus.core.design.component.CCSegmentSize
import top.qianze.campus.core.design.component.CCSegmented
import top.qianze.campus.core.design.component.ScreenHeader
import top.qianze.campus.core.design.icon.CCIcons
import top.qianze.campus.core.design.component.SolidCard
import top.qianze.campus.core.design.theme.LocalIsDark
import top.qianze.campus.core.design.token.CCColor
import top.qianze.campus.core.design.token.CCDarkColor
import top.qianze.campus.core.design.token.CCRadius
import top.qianze.campus.core.design.token.CCSpace
import top.qianze.campus.core.network.CampusCookieJar
import java.time.LocalDate
import java.time.Instant
import java.time.ZoneId
import kotlin.math.abs

private val WEEKDAY_LABELS = listOf("周一", "周二", "周三", "周四", "周五", "周六", "周日")

private fun courseCategoryKey(name: String, officialCategory: String): String = when {
    Regex("体育|足球|篮球|排球|乒乓|羽毛|网球|游泳|田径").containsMatchIn(name) -> "sport"
    Regex("电工|电子|电路|编程|程序设计|C语言|计算机|软件|算法|人工智能").containsMatchIn(name) -> "elec"
    Regex("力学|图学|制图|机械|材料|工程|测量|公差").containsMatchIn(name) -> "mech"
    Regex("马克思|毛泽东|思想|政治|形势|政策|历史|哲学|法治").containsMatchIn(name) -> "polit"
    Regex("数学|代数|高数|英语|物理|化学|概率|统计|分析").containsMatchIn(name) -> "math"
    officialCategory.contains("体育") -> "sport"
    officialCategory.contains("思政") || officialCategory.contains("思想") -> "polit"
    officialCategory.contains("基础") || officialCategory.contains("自然") -> "math"
    else -> "math"
}

private fun categoryHue(cat: String): Int = when (cat) {
    "math" -> 237
    "mech" -> 157
    "elec" -> 198
    "polit" -> 277
    "sport" -> 35
    "lab" -> 344
    else -> 237
}

/**
 * 参考端 `schedule-modern.css:347-369` 的 `--sm-course-*` 色彩族：
 * 浅色 `bg = hsl(h 42% 94%)` / `glass = hsl(h 52% 92% / .72)` / `ink = hsl(h 36% 25%)`
 * / `edge = hsl(h 30% 83%)` / `mark = hsl(h 35% 51%)`；深色对应 `hsl(h 30% 22% / .9)` 等。
 */
private data class CoursePalette(
    val bg: Color,
    val glass: Color,
    val ink: Color,
    val edge: Color,
    val mark: Color,
)

private fun coursePalette(cat: String, dark: Boolean): CoursePalette {
    val h = categoryHue(cat)
    return if (dark) {
        CoursePalette(
            bg = Color.hsl(h.toFloat(), 0.30f, 0.22f, alpha = 0.9f),
            glass = Color.hsl(h.toFloat(), 0.35f, 0.28f, alpha = 0.54f),
            ink = Color.hsl(h.toFloat(), 0.65f, 0.89f),
            edge = Color.hsl(h.toFloat(), 0.27f, 0.34f),
            mark = Color.hsl(h.toFloat(), 0.48f, 0.69f),
        )
    } else {
        CoursePalette(
            bg = Color.hsl(h.toFloat(), 0.42f, 0.94f),
            glass = Color.hsl(h.toFloat(), 0.52f, 0.92f, alpha = 0.72f),
            ink = Color.hsl(h.toFloat(), 0.36f, 0.25f),
            edge = Color.hsl(h.toFloat(), 0.30f, 0.83f),
            mark = Color.hsl(h.toFloat(), 0.35f, 0.51f),
        )
    }
}

/** 课表页强调色（`schedule-modern.css:4/17` 的 `--sm-accent`）。 */
private fun scheduleAccent(dark: Boolean): Color =
    if (dark) Color(0xFFAEB9FF) else Color(0xFF4A52C7)

/** 上课中状态色（`schedule-modern.css:8-9/21-22` 的 `--sm-live` / `--sm-live-bg`）。 */
private fun liveFg(dark: Boolean): Color = if (dark) Color(0xFFA1E9BB) else Color(0xFF207048)
private fun liveBg(dark: Boolean): Color = if (dark) Color(0xFF233E35) else Color(0xFFE5F5E9)

/** 当前时间线色（`schedule-modern.css:7/20` 的 `--sm-now`）。 */
private fun nowLineColor(dark: Boolean): Color = if (dark) Color(0xFFFF818A) else Color(0xFFCE464F)

@Composable
fun StudyScreen(
    repository: StudyRepository,
    cookieJar: CampusCookieJar,
    prefs: AppPrefs,
    initialTab: StudyTab = StudyTab.SCHEDULE,
    /** 从首页「查空教室」进入时带上的校区名（「开元」/「西苑」），空串则用默认 */
    initialCampus: String = "",
    /** 从首页选中楼栋进入时带上的楼栋名（C5），空串表示不指定 */
    initialBuilding: String = "",
    /** 点教室行 → 回首页 3D 地图定位楼栋（C4；参数是「校区 楼栋 教室」文本） */
    onLocateBuilding: ((String) -> Unit)? = null,
) {
    val state by repository.state.collectAsState()
    val userPrefs by prefs.preferences.collectAsState(initial = UserPreferences())
    val scope = rememberCoroutineScope()
    val dark = LocalIsDark.current
    val ink = if (dark) CCDarkColor.Ink else CCColor.Ink
    val grey = if (dark) CCDarkColor.Grey else CCColor.Grey

    var activeTab by remember(initialTab) { mutableStateOf(initialTab) }
    var authDialog by remember { mutableStateOf<CampusAuthTarget?>(null) }
    var classroomSubtitle by remember { mutableStateOf("自习空教室查询") }
    var classroomRefreshTick by remember { mutableIntStateOf(0) }
    // 课表页头副标题「M/D – M/D · 本周」（由 ScheduleTabContent 回传，`Schedule.tsx:211-214`）
    var scheduleSubtitle by remember { mutableStateOf("") }
    // 课表日/周视图偏好（参考端 `haust-kxm-sched-view`，默认 day）：
    // key 绑定 userPrefs.scheduleViewMode，保证 DataStore 首次回流时能覆盖初始默认值
    var scheduleViewMode by remember(userPrefs.scheduleViewMode) {
        mutableStateOf(userPrefs.scheduleViewMode)
    }

    LaunchedEffect(Unit) {
        repository.loadCache()
    }

    // 从首页「查空教室」带校区进入：若当前字典不是该校区，按目标校区重新加载（`App.tsx:2311-2313`）
    LaunchedEffect(initialCampus) {
        if (initialCampus.isBlank()) return@LaunchedEffect
        val meta = repository.state.value.classroomMeta
        if (meta == null || !meta.campus.contains(initialCampus)) {
            repository.loadClassroomMeta(initialCampus)
        }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        Column(modifier = Modifier.padding(horizontal = CCSpace.Side, vertical = 12.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                ScreenHeader(
                    title = when (activeTab) {
                        StudyTab.CLASSROOMS -> "空闲教室"
                        StudyTab.SCHEDULE -> "课表"
                        else -> "学习"
                    },
                    subtitle = when (activeTab) {
                        StudyTab.CLASSROOMS -> classroomSubtitle
                        StudyTab.SCHEDULE -> scheduleSubtitle.ifBlank {
                            state.courses.term.ifBlank { BellSchedule.forDate().let { "${it.name} · ${it.season}" } }
                        }
                        else -> state.courses.term.ifBlank { BellSchedule.forDate().let { "${it.name} · ${it.season}" } }
                    },
                )
                IconButton(
                    onClick = {
                        if (activeTab == StudyTab.CLASSROOMS) {
                            val meta = repository.state.value.classroomMeta
                            // C7：有 meta 时只重拉当天教室，不重置楼栋（`Classrooms.tsx:254-257`）
                            if (meta == null) scope.launch { repository.loadClassroomMeta(initialCampus) }
                            else classroomRefreshTick += 1
                        } else {
                            scope.launch {
                                when (activeTab) {
                                    StudyTab.SCHEDULE, StudyTab.EXAMS -> repository.refreshEams()
                                    StudyTab.CHAOXING -> repository.refreshChaoxing()
                                    StudyTab.CLASSROOMS -> Unit
                                }
                            }
                        }
                    },
                ) {
                    Icon(Icons.Filled.Refresh, contentDescription = "刷新", tint = ink)
                }
            }

            Spacer(Modifier.height(10.dp))

            // 分段页签：课表 / 考试 / 空闲教室 / 学习通
            Surface(
                color = if (dark) CCDarkColor.SegTrack else CCColor.SegTrack,
                shape = RoundedCornerShape(CCRadius.Full),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(modifier = Modifier.padding(4.dp)) {
                    StudyTab.entries.forEach { tab ->
                        val selected = activeTab == tab
                        Surface(
                            onClick = { activeTab = tab },
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(CCRadius.Full),
                            color = if (selected) (if (dark) CCDarkColor.Card else CCColor.Card) else Color.Transparent,
                        ) {
                            Box(
                                modifier = Modifier.padding(vertical = 8.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(
                                    text = tab.label,
                                    fontSize = 13.sp,
                                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                    color = if (selected) CCColor.Iris else grey,
                                )
                            }
                        }
                    }
                }
            }
        }

        when (activeTab) {
            StudyTab.SCHEDULE -> ScheduleTabContent(
                state = state,
                userPrefs = userPrefs,
                onLogin = { authDialog = CampusAuthTarget.EAMS },
                onRefresh = { scope.launch { repository.refreshEams() } },
                onLocateBuilding = onLocateBuilding,
                viewMode = scheduleViewMode,
                onViewModeChange = { v ->
                    scheduleViewMode = v
                    scope.launch { prefs.setScheduleViewMode(v) }
                },
                onSubtitleChange = { scheduleSubtitle = it },
                onPersistWeekendPref = { prefs.setScheduleWeekendPref(it) },
                onPersistWeekAnchor = { week, monday -> prefs.setWeekAnchor(week, monday) },
            )
            StudyTab.EXAMS -> ExamsTabContent(
                state = state,
                onLogin = { authDialog = CampusAuthTarget.EAMS },
                onRefresh = { scope.launch { repository.refreshEams() } },
            )
            StudyTab.CLASSROOMS -> ClassroomsTabContent(
                state = state,
                repository = repository,
                initialCampus = initialCampus,
                initialBuilding = initialBuilding,
                onLogin = { authDialog = CampusAuthTarget.CLASSROOM },
                onLocateBuilding = onLocateBuilding,
                onSubtitleChange = { classroomSubtitle = it },
                refreshTick = classroomRefreshTick,
            )
            StudyTab.CHAOXING -> ChaoxingTabContent(
                state = state,
                prefs = prefs,
                userPrefs = userPrefs,
                onLogin = { authDialog = CampusAuthTarget.CHAOXING },
                onRefresh = { scope.launch { repository.refreshChaoxing() } },
            )
        }
    }

    authDialog?.let { target ->
        CampusWebAuthDialog(
            target = target,
            cookieJar = cookieJar,
            onDismiss = { authDialog = null },
            onAuthenticated = { classroomToken ->
                authDialog = null
                scope.launch {
                    when (target) {
                        CampusAuthTarget.EAMS -> repository.refreshEams()
                        CampusAuthTarget.CLASSROOM -> {
                            if (!classroomToken.isNullOrBlank()) {
                                repository.saveClassroomToken(classroomToken)
                            }
                            repository.loadClassroomMeta()
                        }
                        CampusAuthTarget.CHAOXING -> repository.refreshChaoxing()
                    }
                }
            },
        )
    }
}

/**
 * 课表面板 —— 与 [StudyScreen] 解耦，便于调试预览以合成课表渲染同一套真实界面
 * （与 [ClassroomsPanel] 同一模式：数据动作经回调注入，正式路径绑到 [AppPrefs]）。
 */
@Composable
fun ScheduleTabContent(
    state: StudyUiState,
    userPrefs: UserPreferences,
    onLogin: () -> Unit,
    onRefresh: () -> Unit,
    onLocateBuilding: ((String) -> Unit)? = null,
    viewMode: String = "day",
    onViewModeChange: (String) -> Unit = {},
    onSubtitleChange: (String) -> Unit = {},
    onPersistWeekendPref: suspend (String) -> Unit = {},
    onPersistWeekAnchor: suspend (week: Int, mondayIso: String) -> Unit = { _, _ -> },
) {
    val today = remember { LocalDate.now() }
    val todayWd = today.dayOfWeek.value
    // S7：周上限 20（`Schedule.tsx:10`）；「回本周」只回当前周，不改锚点、不持久化。
    val currentWeek = remember(userPrefs.weekAnchorWeek, userPrefs.weekAnchorMonday, today) {
        if (userPrefs.weekAnchorWeek > 0) {
            BellSchedule.computeCurrentWeek(userPrefs.weekAnchorWeek, userPrefs.weekAnchorMonday, today)
        } else 1
    }
    var selectedWeek by remember { mutableIntStateOf(currentWeek) }
    var weekTouched by remember { mutableStateOf(false) }
    LaunchedEffect(currentWeek) {
        // 参考端 `App.tsx:1464`：仅在用户没手动选过周时跟随当前周
        if (!weekTouched) selectedWeek = currentWeek
    }
    var selectedDay by remember { mutableIntStateOf(todayWd) }
    var weeksOpen by remember { mutableStateOf(false) }
    var detailSessionId by remember { mutableStateOf<String?>(null) }
    var showConflicts by remember { mutableStateOf(false) }
    var weekendPref by remember { mutableStateOf(userPrefs.scheduleWeekendPref) }
    var extrasExpanded by remember { mutableStateOf<Boolean?>(null) }
    var showAllExtras by remember { mutableStateOf(false) }
    var clockTick by remember { mutableIntStateOf(0) }
    val scope = rememberCoroutineScope()
    val dark = LocalIsDark.current
    val ink = if (dark) CCDarkColor.Ink else CCColor.Ink
    val grey = if (dark) CCDarkColor.Grey else CCColor.Grey
    val accent = scheduleAccent(dark)

    LaunchedEffect(userPrefs.scheduleWeekendPref) {
        if (userPrefs.scheduleWeekendPref != weekendPref) weekendPref = userPrefs.scheduleWeekendPref
    }
    // 每 15 秒刷新「现在」，驱动上课中 / 下一节 / 当前节次（`Schedule.tsx:96-104`）
    LaunchedEffect(Unit) {
        while (true) {
            delay(15_000)
            clockTick += 1
        }
    }
    val nowMinutes = remember(clockTick) { BellSchedule.nowMinutes() }

    // S5：用教务返回的「第 N 教学周」校准锚点（`App.tsx:1459-1467` 的 anchorFromSession）。
    // 锚点周一 = 本次课表 fetchedAt 所在周的周一。
    LaunchedEffect(state.courses.currentWeek, state.courses.fetchedAt) {
        val cw = state.courses.currentWeek
        if (cw !in 1..25) return@LaunchedEffect
        val fetchedDate = if (state.courses.fetchedAt > 0L) {
            Instant.ofEpochMilli(state.courses.fetchedAt).atZone(ZoneId.systemDefault()).toLocalDate()
        } else today
        val monday = BellSchedule.mondayOf(fetchedDate).toString()
        if (userPrefs.weekAnchorWeek != cw || userPrefs.weekAnchorMonday != monday) {
            onPersistWeekAnchor(cw, monday)
        }
        if (!weekTouched) {
            selectedWeek = BellSchedule.computeCurrentWeek(cw, monday, today)
        }
    }

    // 周一的真实日期（`App.tsx:1528-1543`）：锚点周一 + (选中周 - 当前周) 周
    val anchorMonday = remember(userPrefs.weekAnchorWeek, userPrefs.weekAnchorMonday, selectedWeek, currentWeek, today) {
        val base = runCatching { LocalDate.parse(userPrefs.weekAnchorMonday) }.getOrNull()
            ?: BellSchedule.mondayOf(today)
        if (userPrefs.weekAnchorWeek > 0) base.plusWeeks((selectedWeek - currentWeek).toLong())
        else base.plusWeeks((selectedWeek - 1).toLong())
    }
    fun dateFor(day: Int): LocalDate = anchorMonday.plusDays((day - 1).toLong())
    fun dateLabel(day: Int): String = "%d/%d".format(dateFor(day).monthValue, dateFor(day).dayOfMonth)
    fun dateFull(day: Int): String = "%d 月 %d 日".format(dateFor(day).monthValue, dateFor(day).dayOfMonth)

    val isCurrentWeek = selectedWeek == currentWeek
    val isToday = { d: Int -> isCurrentWeek && d == todayWd }
    LaunchedEffect(selectedWeek, currentWeek, selectedDay, userPrefs.weekAnchorMonday) {
        onSubtitleChange("${dateLabel(1)} – ${dateLabel(7)}" + if (isCurrentWeek) " · 本周" else "")
    }

    val weekSessions = remember(state.courses, selectedWeek, today) {
        BellSchedule.sessionsForWeek(state.courses, selectedWeek, today)
    }
    val extras = remember(state.courses, selectedWeek) {
        ScheduleExtras.build(state.courses, selectedWeek)
    }
    val conflicts = remember(weekSessions) { BellSchedule.conflictGroups(weekSessions) }
    val conflictDays = remember(conflicts) {
        conflicts.map { WEEKDAY_LABELS.getOrElse(it.day - 1) { "" } }.filter { it.isNotBlank() }.distinct().joinToString("、")
    }
    val hasWeekendSessions = weekSessions.any { it.weekday > 5 }
    val showWeekends = when (weekendPref) {
        "7" -> true
        "5" -> false
        else -> hasWeekendSessions
    }
    val hiddenWeekendAlert = !showWeekends && hasWeekendSessions
    val visibleDays = if (showWeekends) (1..7).toList() else (1..5).toList()
    val daySessions = remember(weekSessions, selectedDay) {
        weekSessions.filter { it.weekday == selectedDay }.sortedBy { it.startPeriod }
    }
    val detailSession = weekSessions.firstOrNull { it.id == detailSessionId }
    val unscheduledExtras = extras.filter { !it.scheduled }
    val activeUnscheduled = unscheduledExtras.filter { it.activeInWeek }
    val otherUnscheduled = unscheduledExtras.filter { !it.activeInWeek }
    val showExtrasBody = extrasExpanded ?: activeUnscheduled.isNotEmpty()
    val visibleExtras = if (showAllExtras || activeUnscheduled.isEmpty()) activeUnscheduled + otherUnscheduled else activeUnscheduled
    val bell = remember(today) { BellSchedule.forDate(today) }
    // `bellTableLabel`（`adapters.ts:179-182`）：第二套 · 冬季 10/01–04/30
    val bellLabel = "${bell.name} · ${bell.season}"

    // 三态（S11）：未登录教务 / 课表未拉取 / 有表但无课
    val hasTable = state.courses.hasTable
    val loggedIn = hasTable || state.courses.term.isNotBlank() || state.courses.fetchedAt > 0L
    val needsTable = !loggedIn || !hasTable

    fun selectWeek(target: Int) {
        val w = target.coerceIn(1, 20)
        weeksOpen = false
        if (w == selectedWeek) return
        weekTouched = true
        selectedWeek = w
    }

    fun selectDay(target: Int) {
        if (target == selectedDay || target !in 1..7) return
        selectedDay = target
    }

    LazyColumn(
        contentPadding = PaddingValues(horizontal = CCSpace.Side, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        // ── 工具条 + 周次抽屉 1–20（`Schedule.tsx:229-315`）──────────────
        item {
            SolidCard(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Row(
                            modifier = Modifier.weight(1f),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            IconButton(
                                onClick = { selectWeek(selectedWeek - 1) },
                                enabled = selectedWeek > 1,
                                modifier = Modifier.size(32.dp),
                            ) {
                                Icon(
                                    Icons.AutoMirrored.Filled.KeyboardArrowLeft,
                                    contentDescription = "上一周",
                                    tint = accent.copy(alpha = if (selectedWeek > 1) 1f else 0.34f),
                                )
                            }
                            Surface(
                                onClick = { weeksOpen = !weeksOpen },
                                color = Color.Transparent,
                                shape = RoundedCornerShape(CCRadius.Full),
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 4.dp, vertical = 7.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                                ) {
                                    Text(
                                        text = "第 $selectedWeek 周",
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 13.sp,
                                        color = ink,
                                    )
                                    Text(if (weeksOpen) "▴" else "▾", fontSize = 10.sp, color = grey)
                                }
                            }
                            IconButton(
                                onClick = { selectWeek(selectedWeek + 1) },
                                enabled = selectedWeek < 20,
                                modifier = Modifier.size(32.dp),
                            ) {
                                Icon(
                                    Icons.AutoMirrored.Filled.KeyboardArrowRight,
                                    contentDescription = "下一周",
                                    tint = accent.copy(alpha = if (selectedWeek < 20) 1f else 0.34f),
                                )
                            }
                        }
                        if (!isCurrentWeek) {
                            Surface(
                                onClick = {
                                    weeksOpen = false
                                    weekTouched = false
                                    selectedWeek = currentWeek
                                    selectedDay = todayWd
                                },
                                shape = RoundedCornerShape(CCRadius.Full),
                                color = CCColor.IrisTint,
                            ) {
                                Text(
                                    text = "回本周",
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = accent,
                                    modifier = Modifier.padding(horizontal = 9.dp, vertical = 7.dp),
                                )
                            }
                        }
                        if (viewMode == "week") {
                            Surface(
                                onClick = {
                                    val next = if (showWeekends) "5" else "7"
                                    weekendPref = next
                                    scope.launch { onPersistWeekendPref(next) }
                                },
                                shape = RoundedCornerShape(CCRadius.Full),
                                color = if (showWeekends) CCColor.IrisTint else (if (dark) CCDarkColor.Chip else CCColor.Chip),
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 9.dp, vertical = 7.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                                ) {
                                    Text(
                                        text = if (showWeekends) "7 天" else "5 天",
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = if (showWeekends) accent else grey,
                                    )
                                    if (hiddenWeekendAlert) {
                                        Box(
                                            modifier = Modifier
                                                .size(6.dp)
                                                .clip(CircleShape)
                                                .background(CCColor.Fault),
                                        )
                                    }
                                }
                            }
                        }
                        CCSegmented(
                            options = listOf("day" to "日", "week" to "周"),
                            selected = viewMode,
                            onSelect = { if (it != viewMode) onViewModeChange(it) },
                            modifier = Modifier.width(88.dp),
                            size = CCSegmentSize.Sm,
                        )
                    }

                    if (weeksOpen) {
                        Column(
                            modifier = Modifier.padding(top = 4.dp),
                            verticalArrangement = Arrangement.spacedBy(5.dp),
                        ) {
                            (1..20).chunked(10).forEach { rowWeeks ->
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                                ) {
                                    rowWeeks.forEach { w ->
                                        val active = w == selectedWeek
                                        val isCur = w == currentWeek
                                        Box(
                                            modifier = Modifier
                                                .weight(1f)
                                                .heightIn(min = 44.dp)
                                                .clip(RoundedCornerShape(12.dp))
                                                .background(
                                                    if (active) CCColor.IrisTint else (if (dark) CCDarkColor.Chip else CCColor.Chip),
                                                )
                                                .then(
                                                    if (active) Modifier.border(1.dp, accent, RoundedCornerShape(12.dp))
                                                    else Modifier,
                                                )
                                                .clickable { selectWeek(w) }
                                                .padding(vertical = 5.dp),
                                            contentAlignment = Alignment.Center,
                                        ) {
                                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                                Text(
                                                    text = "$w",
                                                    fontSize = 14.sp,
                                                    fontWeight = FontWeight.Bold,
                                                    color = if (active) accent else ink,
                                                )
                                                if (isCur) {
                                                    Text(
                                                        text = "本周",
                                                        fontSize = 8.sp,
                                                        fontWeight = FontWeight.Bold,
                                                        color = accent,
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        if (state.eamsError != null && hasTable) {
            item {
                AuthBannerCard(
                    message = state.eamsError,
                    buttonLabel = if (state.eamsAuthRequired) "去登录统一身份认证" else "重试同步",
                    onAction = if (state.eamsAuthRequired) onLogin else onRefresh,
                )
            }
        }

        // ── 日视图（`Schedule.tsx:318-399`）──────────────────────────────
        if (viewMode == "day") {
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    (1..7).forEach { d ->
                        val active = selectedDay == d
                        val count = weekSessions.count { it.weekday == d }
                        val todayCell = isToday(d)
                        val shape = RoundedCornerShape(16.dp)
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 71.dp)
                                .clip(shape)
                                .then(
                                    if (active) {
                                        Modifier.background(
                                            Brush.linearGradient(listOf(Color(0xFF4A5BD6), Color(0xFF633FBB))),
                                            shape,
                                        )
                                    } else {
                                        Modifier
                                            .background(if (dark) CCDarkColor.Card else CCColor.Card, shape)
                                            .border(1.dp, if (dark) CCDarkColor.Hairline else CCColor.Hairline, shape)
                                    },
                                )
                                .clickable { selectDay(d) }
                                .padding(vertical = 6.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Text(
                                    text = WEEKDAY_LABELS[d - 1].removePrefix("周"),
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = when {
                                        active -> Color.White
                                        todayCell -> accent
                                        else -> grey
                                    },
                                )
                                Text(
                                    text = dateLabel(d).substringAfter("/"),
                                    fontSize = 20.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = when {
                                        active -> Color.White
                                        todayCell -> accent
                                        else -> ink
                                    },
                                )
                                Row(
                                    modifier = Modifier.height(6.dp).padding(top = 2.dp),
                                    horizontalArrangement = Arrangement.spacedBy(2.5.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    repeat(count.coerceAtMost(3)) {
                                        Box(
                                            modifier = Modifier
                                                .size(4.dp)
                                                .clip(CircleShape)
                                                .background(if (active) Color.White.copy(alpha = 0.85f) else accent),
                                        )
                                    }
                                }
                            }
                            if (todayCell) {
                                Box(
                                    modifier = Modifier
                                        .align(Alignment.TopEnd)
                                        .padding(top = 7.dp, end = 6.dp)
                                        .size(4.dp)
                                        .clip(CircleShape)
                                        .background(if (active) Color.White else accent),
                                )
                            }
                        }
                    }
                }
            }

            if (needsTable || daySessions.isEmpty()) {
                item {
                    ScheduleEmptyCard(
                        title = when {
                            !loggedIn -> "还没登录教务"
                            !hasTable -> "课表还没拉下来"
                            else -> "这一天没有课"
                        },
                        sub = when {
                            !loggedIn -> "登录后这里会显示你的课表。"
                            !hasTable -> state.eamsError ?: "点右上角刷新重试一次。"
                            else -> "安排点自己的事吧。"
                        },
                        actionLabel = when {
                            !loggedIn -> "登录教务"
                            !hasTable -> "刷新课表"
                            else -> null
                        },
                        onAction = if (!loggedIn) onLogin else onRefresh,
                        ink = ink,
                        grey = grey,
                    )
                }
            } else {
                item {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.Bottom,
                    ) {
                        Text(
                            text = "${dateFull(selectedDay)} ${WEEKDAY_LABELS[selectedDay - 1]}",
                            fontSize = 20.sp,
                            fontWeight = FontWeight.Bold,
                            color = ink,
                        )
                        Text("${daySessions.size} 门课程", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = grey)
                    }
                }
                item {
                    val density = androidx.compose.ui.platform.LocalDensity.current
                    val threshold = with(density) { 60.dp.toPx() }
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .pointerInput(selectedDay, selectedWeek) {
                                var total = 0f
                                detectHorizontalDragGestures(
                                    onDragStart = { total = 0f },
                                    onDragEnd = {
                                        if (abs(total) >= threshold) {
                                            selectedDay = (selectedDay + if (total < 0) 1 else -1).coerceIn(1, 7)
                                        }
                                    },
                                    onHorizontalDrag = { _, dragAmount -> total += dragAmount },
                                )
                            },
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        val parsed = daySessions.map { sess ->
                            val from = BellSchedule.parseMinutes(sess.startTime) ?: 0
                            val to = BellSchedule.parseMinutes(sess.endTime) ?: 0
                            sess to (from to to)
                        }
                        val nextId = if (isToday(selectedDay)) {
                            parsed.firstOrNull { (_, r) -> r.first > nowMinutes }?.first?.id
                        } else null
                        parsed.forEachIndexed { idx, (sess, range) ->
                            val prev = parsed.getOrNull(idx - 1)?.first
                            val sameSlot = prev != null && prev.startPeriod == sess.startPeriod && prev.endPeriod == sess.endPeriod
                            val live = isToday(selectedDay) && nowMinutes in range.first until range.second
                            val ended = isToday(selectedDay) && nowMinutes >= range.second
                            val next = sess.id == nextId
                            DaySessionRow(
                                sess = sess,
                                sameSlotAsPrev = sameSlot,
                                live = live,
                                ended = ended,
                                next = next,
                                dark = dark,
                                grey = grey,
                                accent = accent,
                                onClick = { detailSessionId = sess.id },
                            )
                        }
                    }
                }
            }
        } else {
            // ── S1 周视图网格：节次 × 星期（`Schedule.tsx:400-490`）──────
            if (needsTable || weekSessions.isEmpty()) {
                item {
                    ScheduleEmptyCard(
                        title = when {
                            !loggedIn -> "还没登录教务"
                            !hasTable -> "课表还没拉下来"
                            else -> "这一周没有课"
                        },
                        sub = when {
                            !loggedIn -> "登录后这里会显示你的课表。"
                            !hasTable -> state.eamsError ?: "点右上角刷新重试一次。"
                            else -> "安排点自己的事吧。"
                        },
                        actionLabel = when {
                            !loggedIn -> "登录教务"
                            !hasTable -> "刷新课表"
                            else -> null
                        },
                        onAction = if (!loggedIn) onLogin else onRefresh,
                        ink = ink,
                        grey = grey,
                    )
                }
            } else {
                item {
                    WeekGrid(
                        sessions = weekSessions,
                        visibleDays = visibleDays,
                        todayWd = todayWd,
                        isCurrentWeek = isCurrentWeek,
                        nowMinutes = nowMinutes,
                        dateLabel = ::dateLabel,
                        bellDate = today,
                        dark = dark,
                        ink = ink,
                        grey = grey,
                        accent = accent,
                        onPick = { detailSessionId = it },
                    )
                }
                item {
                    val legend = listOf(
                        "math" to "数学 / 语言",
                        "mech" to "力学 / 图学",
                        "elec" to "电工 / 编程",
                        "polit" to "思政",
                        "sport" to "体育",
                        "lab" to "实验",
                    ).let { all -> if (weekSessions.any { it.isLab }) all else all.filter { it.first != "lab" } }
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(top = 2.dp),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        legend.forEachIndexed { idx, (cat, label) ->
                            if (idx > 0) Spacer(Modifier.width(10.dp))
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                                Box(
                                    modifier = Modifier
                                        .size(6.dp)
                                        .clip(CircleShape)
                                        .background(coursePalette(cat, dark).mark),
                                )
                                Text(label, fontSize = 11.sp, color = grey, maxLines = 1)
                            }
                        }
                    }
                }
            }
        }

        // ── 实验 / 实践（无固定节次，`Schedule.tsx:494-553`）─────────────
        if (unscheduledExtras.isNotEmpty()) {
            item {
                SolidCard(modifier = Modifier.fillMaxWidth()) {
                    Column {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { extrasExpanded = !showExtrasBody }
                                .padding(horizontal = 14.dp, vertical = 12.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Text(
                                    text = if (activeUnscheduled.isNotEmpty()) "本周实践 / 无固定节次实验" else "其他周实践 / 无固定节次实验",
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = ink,
                                )
                                Surface(
                                    color = if (activeUnscheduled.isNotEmpty()) CCColor.IrisTint else CCColor.Chip,
                                    shape = RoundedCornerShape(CCRadius.Full),
                                ) {
                                    Text(
                                        text = if (activeUnscheduled.isNotEmpty()) "本周 ${activeUnscheduled.size} 项" else "共 ${unscheduledExtras.size} 项",
                                        fontSize = 10.5.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = if (activeUnscheduled.isNotEmpty()) accent else grey,
                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                                    )
                                }
                            }
                            Text(if (showExtrasBody) "▴" else "▾", fontSize = 11.sp, color = grey)
                        }
                        if (showExtrasBody) {
                            Column(
                                modifier = Modifier.padding(start = 14.dp, end = 14.dp, bottom = 12.dp),
                                verticalArrangement = Arrangement.spacedBy(9.dp),
                            ) {
                                visibleExtras.forEach { item ->
                                    val isLab = item.kind == ResolvedSession.KIND_LAB
                                    val meta = listOfNotNull(
                                        item.timeText.ifBlank { item.weeks }.takeIf { it.isNotBlank() },
                                        item.room.takeIf { it.isNotBlank() },
                                        item.teacher.takeIf { it.isNotBlank() },
                                        item.batch.takeIf { it.isNotBlank() }?.let { "批次：$it" },
                                        item.note.takeIf { it.isNotBlank() },
                                    )
                                    Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                        Row(
                                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                        ) {
                                            Text(
                                                text = if (isLab) "实验" else "实践",
                                                fontSize = 10.sp,
                                                fontWeight = FontWeight.Bold,
                                                color = Color.White,
                                                modifier = Modifier
                                                    .clip(RoundedCornerShape(4.dp))
                                                    .background(coursePalette(if (isLab) "lab" else "elec", dark).mark)
                                                    .padding(horizontal = 5.dp, vertical = 1.dp),
                                            )
                                            Text(
                                                text = if (item.activeInWeek) "本周" else item.weeks.ifBlank { "其他周" },
                                                fontSize = 11.sp,
                                                fontWeight = FontWeight.SemiBold,
                                                color = if (item.activeInWeek) accent else grey,
                                            )
                                        }
                                        Text(item.title, fontSize = 14.sp, fontWeight = FontWeight.Bold, color = ink)
                                        if (meta.isNotEmpty()) {
                                            Text(
                                                text = meta.joinToString(" · "),
                                                fontSize = 11.5.sp,
                                                color = grey,
                                                lineHeight = 17.sp,
                                            )
                                        }
                                    }
                                }
                                if (activeUnscheduled.isNotEmpty() && otherUnscheduled.isNotEmpty()) {
                                    Surface(
                                        onClick = { showAllExtras = !showAllExtras },
                                        shape = RoundedCornerShape(CCRadius.Full),
                                        color = if (dark) CCDarkColor.Chip else CCColor.Chip,
                                        modifier = Modifier.fillMaxWidth(),
                                    ) {
                                        Text(
                                            text = if (showAllExtras) "仅看本周" else "展开本学期其他周（+${otherUnscheduled.size} 项）",
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            color = grey,
                                            textAlign = TextAlign.Center,
                                            modifier = Modifier.padding(vertical = 8.dp),
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // ── 冲突提示条（`Schedule.tsx:555-564`）─────────────────────────
        if (conflicts.isNotEmpty()) {
            item {
                Surface(
                    onClick = { showConflicts = true },
                    color = CCColor.ChargingBg,
                    shape = RoundedCornerShape(CCRadius.Tile),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Icon(CCIcons.Warning, contentDescription = null, tint = CCColor.ChargingText, modifier = Modifier.size(16.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "本周有 ${conflicts.size} 组课程冲突",
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Bold,
                                color = CCColor.ChargingText,
                            )
                            Text(
                                text = "$conflictDays · 查看并确认安排",
                                fontSize = 11.5.sp,
                                color = CCColor.ChargingText,
                            )
                        }
                        Icon(CCIcons.Arrow, contentDescription = null, tint = CCColor.ChargingText, modifier = Modifier.size(14.dp))
                    }
                }
            }
        }

        // ── S10 页脚：当前作息方案 + 非教务下发免责 ─────────────────────
        item {
            Text(
                text = (if (viewMode == "day") "左右滑动切换日期 · " else "") +
                    "作息：$bellLabel（通用参考，非教务下发）",
                fontSize = 11.sp,
                color = grey,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth().padding(horizontal = 6.dp, vertical = 6.dp),
            )
        }
    }

    // ── S2 课程详情弹窗（`InfoModals.tsx:27-121` 的 CourseModal）───────
    detailSession?.let { sess ->
        val conflictsOf = sess.conflictIds.mapNotNull { cid -> weekSessions.firstOrNull { it.id == cid } }
        CourseDetailDialog(
            sess = sess,
            week = selectedWeek,
            today = today,
            conflicts = conflictsOf,
            dark = dark,
            ink = ink,
            grey = grey,
            onDismiss = { detailSessionId = null },
            onConflict = {
                detailSessionId = null
                showConflicts = true
            },
            onLocateRoom = onLocateBuilding?.let { locate ->
                {
                    detailSessionId = null
                    locate(sess.room)
                }
            },
        )
    }

    // ── 冲突弹窗（`InfoModals.tsx:123-164` 的 ConflictModal）──────────
    if (showConflicts) {
        ConflictDialog(
            groups = conflicts,
            dark = dark,
            ink = ink,
            grey = grey,
            onDismiss = { showConflicts = false },
            onPick = { id ->
                showConflicts = false
                detailSessionId = id
            },
        )
    }
}

@Composable
private fun ScheduleEmptyCard(
    title: String,
    sub: String,
    actionLabel: String?,
    onAction: () -> Unit,
    ink: Color,
    grey: Color,
) {
    SolidCard(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(title, fontWeight = FontWeight.Bold, fontSize = 16.sp, color = ink)
            if (sub.isNotBlank()) {
                Text(sub, fontSize = 13.sp, color = grey, lineHeight = 19.sp)
            }
            if (actionLabel != null) {
                Button(
                    onClick = onAction,
                    shape = RoundedCornerShape(CCRadius.Tile),
                    colors = ButtonDefaults.buttonColors(containerColor = CCColor.Iris),
                ) {
                    Text(actionLabel)
                }
            }
        }
    }
}

/** 日视图时间轴行（`schedule-modern.css:314-485` 的 `.sm-timeline-row` / `.sm-day-card`）。 */
@Composable
private fun DaySessionRow(
    sess: ResolvedSession,
    sameSlotAsPrev: Boolean,
    live: Boolean,
    ended: Boolean,
    next: Boolean,
    dark: Boolean,
    grey: Color,
    accent: Color,
    onClick: () -> Unit,
) {
    val cat = if (sess.isLab) "lab" else courseCategoryKey(sess.courseName, sess.officialCategory)
    val pal = coursePalette(cat, dark)
    val cardBg = if (dark) CCDarkColor.Card else CCColor.Card
    val ink = pal.ink
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(androidx.compose.foundation.layout.IntrinsicSize.Min)
            .alpha(if (ended) 0.72f else 1f),
        verticalAlignment = Alignment.Top,
    ) {
        Box(modifier = Modifier.width(54.dp).fillMaxHeight()) {
            if (!sameSlotAsPrev) {
                Column(modifier = Modifier.fillMaxWidth().padding(top = 12.dp, end = 8.dp)) {
                    Text(sess.startTime, fontSize = 14.sp, fontWeight = FontWeight.Bold, color = if (dark) CCDarkColor.Ink else CCColor.Ink)
                    Text(sess.endTime, fontSize = 11.sp, color = grey, modifier = Modifier.padding(top = 2.dp))
                }
            }
            Box(
                modifier = Modifier
                    .align(Alignment.CenterEnd)
                    .width(1.dp)
                    .fillMaxHeight()
                    .background(if (dark) CCDarkColor.Hairline else CCColor.Hairline),
            )
            if (!sameSlotAsPrev) {
                Box(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(top = 20.dp)
                        .offset(x = 2.dp)
                        .size(5.dp)
                        .clip(CircleShape)
                        .background(accent),
                )
            }
        }
        Spacer(Modifier.width(9.dp))
        Surface(
            onClick = onClick,
            color = cardBg,
            shape = RoundedCornerShape(17.dp),
            border = BorderStroke(1.dp, if (live) accent else pal.edge),
            modifier = Modifier.weight(1f),
        ) {
            Box(modifier = Modifier.fillMaxWidth()) {
                Box(
                    modifier = Modifier
                        .align(Alignment.CenterStart)
                        .padding(top = 10.dp, bottom = 10.dp)
                        .width(4.dp)
                        .height(52.dp)
                        .clip(RoundedCornerShape(CCRadius.Full))
                        .background(pal.mark),
                )
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 17.dp, end = 14.dp, top = 12.dp, bottom = 13.dp),
                    verticalArrangement = Arrangement.spacedBy(7.dp),
                ) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Surface(
                            color = if (dark) CCDarkColor.Card else CCColor.Card,
                            shape = RoundedCornerShape(CCRadius.Full),
                        ) {
                            Text(
                                text = "第 ${sess.startPeriod}" + (if (sess.endPeriod > sess.startPeriod) "–${sess.endPeriod}" else "") + " 节",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                color = ink,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                            )
                        }
                        if (sess.isLab) {
                            Surface(color = pal.mark, shape = RoundedCornerShape(CCRadius.Full)) {
                                Text(
                                    text = "实验",
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = Color.White,
                                    modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp),
                                )
                            }
                        }
                        if (live) {
                            Row(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(CCRadius.Full))
                                    .background(liveBg(dark))
                                    .padding(horizontal = 8.dp, vertical = 2.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp),
                            ) {
                                Box(Modifier.size(6.dp).clip(CircleShape).background(liveFg(dark)))
                                Text("上课中", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = liveFg(dark))
                            }
                        }
                        if (next) {
                            Surface(color = CCColor.IrisTint, shape = RoundedCornerShape(CCRadius.Full)) {
                                Text(
                                    text = "下一节",
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = accent,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                                )
                            }
                        }
                    }
                    Text(sess.courseName, fontSize = 17.sp, fontWeight = FontWeight.Bold, color = ink, lineHeight = 22.sp)
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            Icon(CCIcons.Pin, contentDescription = null, tint = ink, modifier = Modifier.size(13.dp))
                            Text(sess.room.ifBlank { "教室待定" }, fontSize = 12.sp, color = ink)
                        }
                        if (sess.teacher.isNotBlank()) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                Icon(CCIcons.User, contentDescription = null, tint = ink, modifier = Modifier.size(13.dp))
                                Text(sess.teacher, fontSize = 12.sp, color = ink)
                            }
                        }
                    }
                    if (sess.conflictIds.isNotEmpty()) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            Icon(CCIcons.Warning, contentDescription = null, tint = CCColor.Fault, modifier = Modifier.size(13.dp))
                            Text(
                                "同时段还有 ${sess.conflictIds.size} 门课",
                                fontSize = 12.sp,
                                color = CCColor.FaultText,
                                fontWeight = FontWeight.SemiBold,
                            )
                        }
                    }
                }
            }
        }
    }
}

/** 周网格（`Schedule.tsx:405-481` + `schedule-modern.css:487-618`）：34dp 节次轴 + 5/7 天列，行高 56dp。 */
@Composable
private fun WeekGrid(
    sessions: List<ResolvedSession>,
    visibleDays: List<Int>,
    todayWd: Int,
    isCurrentWeek: Boolean,
    nowMinutes: Int,
    dateLabel: (Int) -> String,
    bellDate: LocalDate,
    dark: Boolean,
    ink: Color,
    grey: Color,
    accent: Color,
    onPick: (String) -> Unit,
) {
    val rowCount = 12
    val rowHeight = 56.dp
    val lineColor = if (dark) Color(0xFF252D3B) else Color(0xFFEDF0F5)
    val surface = if (dark) CCDarkColor.Card else CCColor.Card
    val todayLane = if (dark) Color(0x128594FF) else Color(0x0B5660D2)
    val periods = remember(bellDate) {
        (1..rowCount).map { n -> BellSchedule.periodTime(n, bellDate) }
    }
    val activePeriodIndex = if (isCurrentWeek && todayWd in visibleDays) {
        periods.indexOfFirst { (start, end) ->
            val from = BellSchedule.parseMinutes(start) ?: -1
            val to = BellSchedule.parseMinutes(end) ?: -1
            from >= 0 && to > from && nowMinutes in from until to
        }
    } else -1
    val activeTopFraction = if (activePeriodIndex >= 0) {
        val (start, end) = periods[activePeriodIndex]
        val from = BellSchedule.parseMinutes(start) ?: 0
        val to = BellSchedule.parseMinutes(end) ?: 1
        ((nowMinutes - from).toFloat() / (to - from).coerceAtLeast(1)).coerceIn(0f, 1f)
    } else 0f

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(17.dp))
            .background(surface)
            .border(1.dp, lineColor, RoundedCornerShape(17.dp)),
    ) {
        // 表头（42dp，`schedule-modern.css:499-521`）
        Row(
            modifier = Modifier.fillMaxWidth().height(42.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(modifier = Modifier.width(34.dp), contentAlignment = Alignment.Center) {
                Text("节次", fontSize = 9.sp, color = grey)
            }
            visibleDays.forEach { d ->
                val todayCell = isCurrentWeek && d == todayWd
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .background(if (todayCell) CCColor.IrisTint else Color.Transparent),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                ) {
                    Text(
                        text = WEEKDAY_LABELS[d - 1].removePrefix("周"),
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        color = if (todayCell) accent else grey,
                    )
                    Text(
                        text = dateLabel(d),
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        color = if (todayCell) accent else grey,
                    )
                }
            }
        }

        // 主体：左侧节次/时间轴 + 星期列（红线偏移相对此 Box，不含 42dp 表头）
        Box(modifier = Modifier.fillMaxWidth()) {
            Row(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.width(34.dp)) {
                    periods.forEachIndexed { index, (start, _) ->
                        Column(
                            modifier = Modifier.fillMaxWidth().height(rowHeight),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center,
                        ) {
                            Text("${index + 1}", fontSize = 13.sp, fontWeight = FontWeight.Bold, color = ink)
                            Text(start, fontSize = 9.sp, color = grey)
                        }
                    }
                }
                visibleDays.forEach { d ->
                    val todayCol = isCurrentWeek && d == todayWd
                    val cellSessions = sessions
                        .filter { it.weekday == d }
                        .filter { it.startPeriod in 1..rowCount && it.endPeriod <= rowCount }
                        .filterNot { session -> session.conflictIds.any { cid -> cid < session.id } }
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(rowHeight * rowCount)
                            .background(if (todayCol) todayLane else Color.Transparent),
                    ) {
                        // 节次横线（`schedule-modern.css:540-544` 的重复渐变）
                        for (i in 1 until rowCount) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .offset(y = rowHeight * i)
                                    .height(1.dp)
                                    .background(lineColor),
                            )
                        }
                        // 列间竖线（border-inline-start）
                        Box(
                            modifier = Modifier
                                .align(Alignment.CenterStart)
                                .width(1.dp)
                                .fillMaxHeight()
                                .background(lineColor),
                        )
                        // 今日列加粗红线（`Schedule.tsx:476-479` 的 `.sm-now-today`）
                        if (todayCol && activePeriodIndex in 0 until rowCount) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .offset(y = rowHeight * activePeriodIndex + rowHeight * activeTopFraction - 0.5.dp)
                                    .height(2.dp)
                                    .background(nowLineColor(dark)),
                            )
                        }
                        // 课程块（冲突对只画 id 字典序最小的一门，`Schedule.tsx:447-450`）
                        cellSessions.forEach { sess ->
                            val height = rowHeight * (sess.endPeriod - sess.startPeriod + 1) - 4.dp
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = if (visibleDays.size >= 7) 1.dp else 2.dp)
                                    .offset(y = rowHeight * (sess.startPeriod - 1) + 2.dp)
                                    .height(height),
                            ) {
                                WeekGridCard(
                                    sess = sess,
                                    dark = dark,
                                    modifier = Modifier.fillMaxSize(),
                                    onClick = { onPick(sess.id) },
                                )
                            }
                        }
                    }
                }
            }
            // 当前节次红线（`Schedule.tsx:471-480` + `schedule-modern.css:741-768`）：
            // 全宽 1dp 彩色线 + 今日列 2dp 实线；y 相对主体 Box（不含 42dp 表头）
            if (activePeriodIndex >= 0 && activePeriodIndex < rowCount) {
                val y = rowHeight * activePeriodIndex + rowHeight * activeTopFraction
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .offset(y = y)
                        .height(1.dp)
                        .background(nowLineColor(dark).copy(alpha = 0.56f)),
                )
            }
        }
    }
}

/** 周网格课程块（`schedule-modern.css:551-618` 的 `.sm-week-card`）。 */
@Composable
private fun WeekGridCard(
    sess: ResolvedSession,
    dark: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    val cat = if (sess.isLab) "lab" else courseCategoryKey(sess.courseName, sess.officialCategory)
    val pal = coursePalette(cat, dark)
    Surface(
        onClick = onClick,
        color = pal.bg,
        shape = RoundedCornerShape(9.dp),
        border = BorderStroke(1.dp, pal.edge),
        modifier = modifier,
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = if (sess.isLab) 3.dp else 4.dp, vertical = 4.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                if (sess.isLab) {
                    Text(
                        text = "实验",
                        fontSize = 8.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color.White,
                        modifier = Modifier
                            .clip(RoundedCornerShape(4.dp))
                            .background(pal.mark)
                            .padding(horizontal = 3.dp),
                    )
                }
                Text(
                    text = sess.courseName,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = pal.ink,
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis,
                    lineHeight = 12.sp,
                )
                val room = sess.room.replace(Regex("^开元\\s*"), "").trim()
                if (room.isNotBlank()) {
                    Spacer(Modifier.weight(1f))
                    Text(
                        text = room,
                        fontSize = 8.5.sp,
                        color = pal.ink,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier
                            .clip(RoundedCornerShape(4.dp))
                            .background(pal.glass)
                            .padding(horizontal = 3.dp),
                    )
                }
            }
            if (sess.conflictIds.isNotEmpty()) {
                Icon(
                    CCIcons.Warning,
                    contentDescription = "课程冲突",
                    tint = CCColor.Fault,
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(top = 2.dp, end = 2.dp)
                        .size(10.dp),
                )
            }
        }
    }
}

/** S2 课程详情弹窗（对齐 `InfoModals.tsx:27-121` 的 `CourseModal`）。 */
@Composable
private fun CourseDetailDialog(
    sess: ResolvedSession,
    week: Int,
    today: LocalDate,
    conflicts: List<ResolvedSession>,
    dark: Boolean,
    ink: Color,
    grey: Color,
    onDismiss: () -> Unit,
    onConflict: () -> Unit,
    onLocateRoom: (() -> Unit)?,
) {
    val isLab = sess.isLab
    val cat = if (isLab) "lab" else courseCategoryKey(sess.courseName, sess.officialCategory)
    val pal = coursePalette(cat, dark)
    val bell = BellSchedule.forDate(today)
    androidx.compose.material3.AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = if (isLab) "实验详情" else "课程详情",
                fontWeight = FontWeight.Bold,
                fontSize = 18.sp,
                color = ink,
            )
        },
        text = {
            Column(
                modifier = Modifier.heightIn(max = 480.dp).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Surface(color = pal.bg, shape = RoundedCornerShape(CCRadius.Full)) {
                    Text(
                        text = (if (isLab) "实验课 · " else "") + "第 $week 周 · ${WEEKDAY_LABELS[sess.weekday - 1]}",
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        color = pal.ink,
                        modifier = Modifier.padding(horizontal = 9.dp, vertical = 3.dp),
                    )
                }
                Text(sess.courseName, fontWeight = FontWeight.Bold, fontSize = 17.sp, color = ink)
                if (isLab && sess.labCourse.isNotBlank()) DetailRow("所属课程", sess.labCourse, ink, grey)
                if (isLab && sess.labProject.isNotBlank()) DetailRow("实验项目", sess.labProject, ink, grey)
                if (isLab && sess.labBatch.isNotBlank()) DetailRow("实验批次", sess.labBatch, ink, grey)
                DetailRow(
                    "节次",
                    "第 ${sess.startPeriod}" + (if (sess.endPeriod > sess.startPeriod) "–${sess.endPeriod}" else "") + " 节",
                    ink,
                    grey,
                )
                DetailRow(
                    "上课时间",
                    "${sess.startTime}–${sess.endTime}（学校作息 · ${bell.name} · ${bell.season}）",
                    ink,
                    grey,
                )
                DetailRow(if (isLab) "指导教师" else "教师", sess.teacher.ifBlank { "—" }, ink, grey)
                DetailRow(if (isLab) "实验地点" else "教室", sess.room.ifBlank { "—" }, ink, grey)
                DetailRow("起止周", sess.weeks.ifBlank { "—" }, ink, grey)
                if (sess.note.isNotBlank()) DetailRow("备注", sess.note, ink, grey)
                if (conflicts.isNotEmpty()) {
                    Surface(
                        onClick = onConflict,
                        color = CCColor.ChargingBg,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Icon(CCIcons.Warning, contentDescription = null, tint = CCColor.ChargingText, modifier = Modifier.size(16.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "同一时段还有 ${conflicts.size} 门课",
                                    fontSize = 12.5.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = CCColor.ChargingText,
                                )
                                Text(
                                    text = conflicts.map { it.courseName }.joinToString("、"),
                                    fontSize = 11.5.sp,
                                    color = CCColor.ChargingText,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                            Icon(CCIcons.Arrow, contentDescription = null, tint = CCColor.ChargingText, modifier = Modifier.size(13.dp))
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("知道了") }
        },
        dismissButton = if (sess.room.isNotBlank() && onLocateRoom != null) {
            {
                TextButton(onClick = onLocateRoom) {
                    Icon(CCIcons.Pin, contentDescription = null, modifier = Modifier.size(14.dp))
                    Spacer(Modifier.width(3.dp))
                    Text("在 3D 校园地图中定位楼栋", fontSize = 12.5.sp)
                }
            }
        } else null,
    )
}

@Composable
private fun DetailRow(label: String, value: String, ink: Color, grey: Color) {
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(label, fontSize = 12.5.sp, color = grey, modifier = Modifier.width(64.dp))
        Text(value, fontSize = 12.5.sp, color = ink, modifier = Modifier.weight(1f))
    }
}

/** 冲突弹窗（对齐 `InfoModals.tsx:123-164` 的 `ConflictModal`）。 */
@Composable
private fun ConflictDialog(
    groups: List<ConflictGroup>,
    dark: Boolean,
    ink: Color,
    grey: Color,
    onDismiss: () -> Unit,
    onPick: (String) -> Unit,
) {
    androidx.compose.material3.AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("课程冲突", fontWeight = FontWeight.Bold, fontSize = 18.sp, color = ink) },
        text = {
            Column(
                modifier = Modifier.heightIn(max = 420.dp).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text(
                    "同一时间存在多门课程，请以教务系统最终安排为准。这里只展示冲突，不会替你选课。",
                    fontSize = 12.5.sp,
                    color = grey,
                    lineHeight = 18.sp,
                )
                groups.forEach { g ->
                    Text(
                        text = "${WEEKDAY_LABELS.getOrElse(g.day - 1) { "" }} · 第 ${g.start}" +
                            (if (g.end > g.start) "–${g.end}" else "") + " 节",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        color = grey,
                    )
                    SolidCard(modifier = Modifier.fillMaxWidth()) {
                        Column {
                            g.items.forEachIndexed { idx, item ->
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable { onPick(item.id) }
                                        .padding(horizontal = 12.dp, vertical = 9.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(item.courseName, fontSize = 13.5.sp, fontWeight = FontWeight.Bold, color = ink)
                                        Text(
                                            "${item.teacher.ifBlank { "—" }} · ${item.room.ifBlank { "—" }}",
                                            fontSize = 11.5.sp,
                                            color = grey,
                                        )
                                    }
                                    Icon(CCIcons.Arrow, contentDescription = null, tint = grey, modifier = Modifier.size(13.dp))
                                }
                                if (idx < g.items.lastIndex) {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(start = 12.dp)
                                            .height(0.5.dp)
                                            .background(if (dark) CCDarkColor.Hairline else CCColor.Hairline),
                                    )
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("关闭") } },
    )
}
@Composable
private fun ExamsTabContent(
    state: StudyUiState,
    onLogin: () -> Unit,
    onRefresh: () -> Unit,
) {
    val today = remember { LocalDate.now() }
    val dark = LocalIsDark.current
    val ink = if (dark) CCDarkColor.Ink else CCColor.Ink
    val grey = if (dark) CCDarkColor.Grey else CCColor.Grey

    val sorted = remember(state.exams) {
        state.exams.exams.map { it to BellSchedule.daysUntilExam(it.date, today) }
            .sortedWith(
                compareBy(
                    { (_, d) -> d == null || d < 0 },
                    { (_, d) -> d ?: Int.MAX_VALUE },
                ),
            )
    }

    LazyColumn(
        contentPadding = PaddingValues(horizontal = CCSpace.Side, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        if (state.eamsError != null) {
            item {
                AuthBannerCard(
                    message = state.eamsError,
                    buttonLabel = if (state.eamsAuthRequired) "去登录教务" else "重试",
                    onAction = if (state.eamsAuthRequired) onLogin else onRefresh,
                )
            }
        }
        if (sorted.isEmpty()) {
            item {
                SolidCard(modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text("暂无考试安排", fontWeight = FontWeight.Bold, fontSize = 16.sp, color = ink)
                        Text("教务系统公布考场与时间后，同步即可展示倒计时。", fontSize = 13.sp, color = grey)
                        OutlinedButton(onClick = if (state.courses.courses.isEmpty()) onLogin else onRefresh) {
                            Text(if (state.courses.courses.isEmpty()) "登录教务系统" else "立即刷新考试表")
                        }
                    }
                }
            }
        } else {
            items(sorted, key = { (e, _) -> "${e.batch}|${e.code}|${e.name}|${e.date}" }) { (exam, days) ->
                val urgent = days != null && days in 0..14
                SolidCard(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(exam.name, fontWeight = FontWeight.Bold, fontSize = 16.sp, color = ink)
                            Text(
                                text = listOf(exam.date, exam.time).filter(String::isNotBlank).joinToString(" · ")
                                    .ifBlank { "时间待公布" },
                                fontSize = 13.sp,
                                color = grey,
                            )
                            Text(
                                text = listOfNotNull(
                                    exam.room.ifBlank { "考场待公布" },
                                    exam.seat.takeIf(String::isNotBlank)?.let { "座位 $it" },
                                    exam.type.takeIf(String::isNotBlank),
                                ).joinToString(" · "),
                                fontSize = 12.5.sp,
                                color = grey,
                            )
                        }
                        Spacer(Modifier.width(12.dp))
                        Surface(
                            color = when {
                                days == null -> CCColor.Chip
                                days < 0 -> CCColor.OfflineBg
                                urgent -> CCColor.ExamUrgentCountBg
                                else -> CCColor.IrisTint
                            },
                            shape = RoundedCornerShape(14.dp),
                        ) {
                            Column(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                            ) {
                                Text(
                                    text = when {
                                        days == null -> "待定"
                                        days < 0 -> "已结束"
                                        days == 0 -> "今天"
                                        else -> "${days}天"
                                    },
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 18.sp,
                                    color = when {
                                        days == null -> grey
                                        days < 0 -> CCColor.Offline
                                        urgent -> CCColor.ExamUrgentTagFg
                                        else -> CCColor.Iris
                                    },
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

/**
 * 空闲教室面板 —— 与 [StudyScreen] 解耦，便于调试预览以合成数据渲染同一套真实界面。
 *
 * 所有数据动作都通过回调注入：正式路径由 [ClassroomsTabContent] 绑到
 * [StudyRepository]；调试预览绑到内存假数据。
 */
@Composable
fun ClassroomsPanel(
    state: StudyUiState,
    onQuery: (campus: String, building: String, date: String, force: Boolean) -> Unit,
    onClearDay: () -> Unit,
    onLoadMeta: (String) -> Unit,
    onLogin: () -> Unit,
    initialCampus: String = "",
    initialBuilding: String = "",
    onLocateBuilding: ((String) -> Unit)? = null,
    onSubtitleChange: (String) -> Unit = {},
    refreshTick: Int = 0,
) {
    val today = remember { LocalDate.now() }
    val dateChoices = remember(today) { ClassroomBrowser.buildDateChoices(today) }
    var dateChoice by remember { mutableIntStateOf(0) }
    val selectedDate = dateChoices.getOrElse(dateChoice) { dateChoices[0] }.date
    // C1：多选节次（至少保留一个、新增后升序；`Classrooms.tsx:194-203`）
    var selectedSlots by remember { mutableStateOf(listOf(ClassroomParser.getDefaultSlotIndex())) }
    var onlyLongFree by remember { mutableStateOf(false) }
    var pickerOpen by remember { mutableStateOf(false) }
    var selectedBuilding by remember(state.classroomMeta) {
        mutableStateOf(state.classroomMeta?.buildings?.firstOrNull().orEmpty())
    }
    var buildingApplied by remember { mutableStateOf(false) }
    val dark = LocalIsDark.current
    val ink = if (dark) CCDarkColor.Ink else CCColor.Ink
    val grey = if (dark) CCDarkColor.Grey else CCColor.Grey

    // C5：首页选中教学楼进入时优先匹配该楼栋，且只应用一次（`Classrooms.tsx:94-101/127-134`）
    LaunchedEffect(state.classroomMeta, initialCampus, initialBuilding) {
        val meta = state.classroomMeta ?: return@LaunchedEffect
        if (!buildingApplied) {
            val target = initialBuilding.ifBlank { initialCampus.ifBlank { "" } }
            if (target.isNotBlank()) {
                val matched = ClassroomBrowser.matchBuildingOption(meta.buildings, target)
                if (matched != null) {
                    selectedBuilding = matched
                    buildingApplied = true
                    return@LaunchedEffect
                }
            }
        }
        // 切校区后原楼栋不在新列表里 → 回退第一栋
        if (selectedBuilding.isBlank() || selectedBuilding !in meta.buildings) {
            selectedBuilding = meta.buildings.firstOrNull().orEmpty()
        }
        buildingApplied = true
    }

    val weekInfo = remember(state.classroomMeta, selectedDate) {
        state.classroomMeta?.weeks?.let { ClassroomParser.findWeekForDate(it, selectedDate) }
    }
    // C10：副标题「第 N 教学周 · 周X」，无字典时退回通用文案
    LaunchedEffect(weekInfo) {
        val w = weekInfo
        onSubtitleChange(
            if (w != null) "第 ${w.first.weekOfSemester} 教学周 · ${ClassroomBrowser.weekdayLabel(w.second)}"
            else "自习空教室查询",
        )
    }

    // C6：切楼栋/日期先清空，避免闪上一栋列表；请求代次保证旧响应不覆盖
    LaunchedEffect(state.classroomMeta?.campus, selectedBuilding, selectedDate, refreshTick) {
        val campus = state.classroomMeta?.campus.orEmpty()
        if (campus.isBlank() || selectedBuilding.isBlank()) return@LaunchedEffect
        if (refreshTick > 0) {
            onQuery(campus, selectedBuilding, selectedDate, true)
        } else {
            onClearDay()
            onQuery(campus, selectedBuilding, selectedDate, false)
        }
    }

    val anchorSlot = selectedSlots.firstOrNull() ?: ClassroomParser.getDefaultSlotIndex()
    // C2/C9：freeList 按楼层分组 + busyRooms 保留
    val browser = remember(state.classroomDay, selectedSlots, anchorSlot, onlyLongFree) {
        ClassroomBrowser.build(
            rooms = state.classroomDay?.items.orEmpty(),
            selectedSlots = selectedSlots,
            anchorSlot = anchorSlot,
            onlyLongFree = onlyLongFree,
        )
    }
    val hasMeta = state.classroomMeta != null
    // 三态：没 meta 且未认证 → 登录引导；meta 但查询失败 → 错误；有数据但都无空 → 空态
    val showLoginGate = !hasMeta || state.classroomAuthRequired

    LazyColumn(
        contentPadding = PaddingValues(horizontal = CCSpace.Side, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        if (state.classroomError != null && !showLoginGate) {
            item {
                AuthBannerCard(
                    message = state.classroomError.orEmpty(),
                    buttonLabel = "重试",
                    onAction = {
                        val campus = state.classroomMeta?.campus.orEmpty()
                        if (campus.isNotBlank() && selectedBuilding.isNotBlank()) {
                            onQuery(campus, selectedBuilding, selectedDate, true)
                        }
                    },
                )
            }
        }

        if (showLoginGate) {
            item {
                SolidCard(modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text("登录后可查询空闲教室", fontWeight = FontWeight.Bold, fontSize = 16.sp, color = ink)
                        Text(
                            state.classroomError ?: "空闲教室复用河科大统一身份认证，登录后自动查询各教学楼实时空闲情况。",
                            fontSize = 13.sp,
                            color = grey,
                            lineHeight = 19.sp,
                        )
                        Button(
                            onClick = onLogin,
                            shape = RoundedCornerShape(CCRadius.Tile),
                            colors = ButtonDefaults.buttonColors(containerColor = CCColor.Iris),
                        ) {
                            Text("去登录教务账号")
                        }
                    }
                }
            }
            return@LazyColumn
        }

        val meta = state.classroomMeta ?: return@LazyColumn

        // ── 顶部两行控制条（`Classrooms.tsx:280-322`）────────────────────
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                // 楼栋触发条：楼栋 + 校区后缀 + ▾
                Surface(
                    onClick = { pickerOpen = true },
                    shape = RoundedCornerShape(CCRadius.Full),
                    color = if (dark) CCDarkColor.Card else CCColor.Card,
                    modifier = Modifier.weight(1f),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 13.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(7.dp),
                    ) {
                        Text(
                            text = selectedBuilding.ifBlank { "选择教学楼" },
                            fontSize = 14.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = ink,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false),
                        )
                        if (meta.campus.isNotBlank()) {
                            Text(
                                text = meta.campus.removeSuffix("校区"),
                                fontSize = 11.5.sp,
                                color = grey,
                            )
                        }
                        Text("▾", fontSize = 11.sp, color = grey)
                    }
                }
                CCSegmented(
                    options = dateChoices.mapIndexed { idx, d -> idx to d.label },
                    selected = dateChoice,
                    onSelect = { dateChoice = it },
                    modifier = Modifier.width(164.dp),
                    size = CCSegmentSize.Sm,
                )
            }
        }

        // 5 个节次胶囊（多选）
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                ClassroomParser.SLOTS.forEach { slot ->
                    val active = slot.index in selectedSlots
                    Surface(
                        onClick = { selectedSlots = ClassroomBrowser.toggleSlot(selectedSlots, slot.index) },
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(CCRadius.Full),
                        color = if (active) CCColor.Iris else (if (dark) CCDarkColor.Card else CCColor.Card),
                    ) {
                        Box(
                            modifier = Modifier.padding(vertical = 8.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = slot.shortLabel,
                                fontSize = 12.5.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = if (active) Color.White else grey,
                                maxLines = 1,
                            )
                        }
                    }
                }
            }
        }

        // ── 汇总与连空筛选（`Classrooms.tsx:325-349`）────────────────────
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = ClassroomBrowser.summaryText(browser.totalCount, selectedSlots, state.classroomBusy),
                    fontSize = 12.5.sp,
                    color = grey,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                Surface(
                    onClick = { onlyLongFree = !onlyLongFree },
                    shape = RoundedCornerShape(CCRadius.Full),
                    color = if (onlyLongFree) CCColor.AvailableBg else (if (dark) CCDarkColor.Card else CCColor.Card),
                ) {
                    Text(
                        text = if (onlyLongFree) "✓ 连空 2 节+" else "连空 2 节+",
                        fontSize = 11.8.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = if (onlyLongFree) CCColor.AvailableText else grey,
                        modifier = Modifier.padding(horizontal = 11.dp, vertical = 6.dp),
                    )
                }
            }
        }

        // ── 图例（`Classrooms.tsx:351-358`）──────────────────────────────
        if (browser.floorGroups.isNotEmpty() || browser.busyRooms.isNotEmpty()) {
            item {
                Row(
                    modifier = Modifier.padding(horizontal = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("全天 1–10 节状态条：", fontSize = 11.5.sp, color = grey)
                    LegendBarItem(free = true, label = "空闲", grey = grey)
                    LegendBarItem(free = false, label = "占用", grey = grey)
                    Text(
                        "点教室可定位 3D 地图",
                        fontSize = 11.5.sp,
                        color = grey.copy(alpha = 0.78f),
                        modifier = Modifier.weight(1f),
                        textAlign = TextAlign.End,
                    )
                }
            }
        }

        if (state.classroomBusy && browser.floorGroups.isEmpty() && browser.busyRooms.isEmpty()) {
            item { Text("正在并发查询 5 个节次的空闲教室…", color = grey, fontSize = 13.sp) }
        } else if (browser.floorGroups.isEmpty() && browser.busyRooms.isEmpty()) {
            item {
                SolidCard(modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text("该教学楼今日暂无空闲教室", fontWeight = FontWeight.SemiBold, color = ink)
                        Text("可切换日期或点左上角切换其他教学楼。", fontSize = 13.sp, color = grey)
                    }
                }
            }
        } else {
            // ── 楼层分组（`Classrooms.tsx:385-442`）──────────────────────
            browser.floorGroups.forEach { group ->
                item(key = "floor-${group.order}") {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 6.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(group.label, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = grey)
                        FloorCountBadge("${group.items.size}", grey)
                    }
                }
                item(key = "floor-card-${group.order}") {
                    SolidCard(modifier = Modifier.fillMaxWidth()) {
                        Column {
                            group.items.forEachIndexed { idx, item ->
                                ClassroomRow(
                                    room = item.room,
                                    statusText = item.run.shortLabel,
                                    statusAll = item.run.isAllDay,
                                    statusLong = item.run.spanCount >= 2,
                                    selectedSlots = selectedSlots,
                                    busyRow = false,
                                    grey = grey,
                                    ink = ink,
                                    onClick = {
                                        onLocateBuilding?.invoke("${meta.campus} ${item.room.building} ${item.room.classroom}".trim())
                                    },
                                )
                                if (idx < group.items.lastIndex) HairlineLine()
                            }
                        }
                    }
                }
            }

            // ── 所选时段有课 · 其他时段空闲（`Classrooms.tsx:444-496`）────
            if (browser.busyRooms.isNotEmpty()) {
                item(key = "busy-head") {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 6.dp, vertical = 4.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            "所选时段有课 · 其他时段空闲",
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = grey,
                            modifier = Modifier.weight(1f),
                        )
                        FloorCountBadge("${browser.busyRooms.size}", grey)
                    }
                }
                item(key = "busy-card") {
                    SolidCard(modifier = Modifier.fillMaxWidth()) {
                        Column {
                            browser.busyRooms.forEachIndexed { idx, item ->
                                ClassroomRow(
                                    room = item.room,
                                    statusText = item.otherLabel,
                                    statusAll = false,
                                    statusLong = false,
                                    selectedSlots = selectedSlots,
                                    busyRow = true,
                                    grey = grey,
                                    ink = ink,
                                    onClick = {
                                        onLocateBuilding?.invoke("${meta.campus} ${item.room.building} ${item.room.classroom}".trim())
                                    },
                                )
                                if (idx < browser.busyRooms.lastIndex) HairlineLine()
                            }
                        }
                    }
                }
            }
        }
    }

    // ── 校区与教学楼选择弹层（`Classrooms.tsx:503-569` 的 ClassroomPicker）──
    val pickerMeta = state.classroomMeta
    if (pickerOpen && pickerMeta != null) {
        ClassroomPickerSheet(
            meta = pickerMeta,
            selectedCampus = pickerMeta.campus,
            selectedBuilding = selectedBuilding,
            onDismiss = { pickerOpen = false },
            onPickCampus = { campusName ->
                pickerOpen = false
                onLoadMeta(campusName)
            },
            onPickBuilding = { b ->
                pickerOpen = false
                if (b != selectedBuilding) {
                    selectedBuilding = b
                }
            },
        )
    }
}

/** 图例色条（`classrooms.css:174-183` 的 `.cr-legend-item i`）。 */
@Composable
private fun LegendBarItem(free: Boolean, label: String, grey: Color) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        Box(
            modifier = Modifier
                .width(11.dp)
                .height(4.dp)
                .clip(RoundedCornerShape(CCRadius.Full))
                .background(if (free) Color(0xFF34D399) else Color(0x5794A3B8)),
        )
        Text(label, fontSize = 11.5.sp, color = grey)
    }
}

@Composable
private fun FloorCountBadge(text: String, grey: Color) {
    val dark = LocalIsDark.current
    Surface(
        color = if (dark) CCDarkColor.Chip else CCColor.Chip,
        shape = RoundedCornerShape(CCRadius.Full),
    ) {
        Text(
            text = text,
            fontSize = 11.sp,
            fontWeight = FontWeight.SemiBold,
            color = grey,
            modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp),
        )
    }
}

@Composable
private fun HairlineLine() {
    val dark = LocalIsDark.current
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 16.dp)
            .height(0.5.dp)
            .background(if (dark) CCDarkColor.Hairline else CCColor.Hairline),
    )
}

/**
 * 教室行（`classrooms.css:263-385` 的 `.cr-room-row`）：
 * 左侧教室名 + 类型/座位；右侧状态胶囊 + 5 格全天状态条 + 箭头。
 */
@Composable
private fun ClassroomRow(
    room: ClassroomSlotItem,
    statusText: String,
    statusAll: Boolean,
    statusLong: Boolean,
    selectedSlots: List<Int>,
    busyRow: Boolean,
    grey: Color,
    ink: Color,
    onClick: () -> Unit,
) {
    val displayName = ClassroomParser.compactClassroomName(room.building, room.classroom)
        .ifBlank { room.classroom }
    val metaText = listOfNotNull(
        room.roomType.takeIf { it.isNotBlank() },
        room.seat.takeIf { it > 0 }?.let { "${it} 座" },
    ).joinToString(" · ")
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 13.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(3.dp),
        ) {
            Text(
                text = displayName,
                fontSize = 15.5.sp,
                fontWeight = FontWeight.Bold,
                color = if (busyRow) grey else ink,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (metaText.isNotBlank()) {
                Text(metaText, fontSize = 12.sp, color = grey, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
        Spacer(Modifier.width(10.dp))
        Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(6.dp)) {
            val pillColor = when {
                busyRow -> if (LocalIsDark.current) CCDarkColor.Chip else CCColor.Chip
                statusAll -> CCColor.AvailableBg
                statusLong -> CCColor.AvailableBg
                else -> CCColor.IrisTint
            }
            val pillText = when {
                busyRow -> grey
                statusAll || statusLong -> CCColor.AvailableText
                else -> CCColor.Iris
            }
            Surface(color = pillColor, shape = RoundedCornerShape(CCRadius.Full)) {
                Text(
                    text = statusText,
                    fontSize = 11.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = pillText,
                    maxLines = 1,
                    modifier = Modifier.padding(horizontal = 9.dp, vertical = 3.dp),
                )
            }
            // 5 格全天状态条：绿色=空闲，灰=占用，选中节次加描边
            Row(horizontalArrangement = Arrangement.spacedBy(3.5.dp), verticalAlignment = Alignment.CenterVertically) {
                ClassroomParser.SLOTS.forEach { slot ->
                    val free = room.freeSlots.getOrElse(slot.index) { false }
                    val selected = slot.index in selectedSlots
                    Box(
                        modifier = Modifier
                            .width(13.dp)
                            .height(if (selected) 5.dp else 4.dp)
                            .clip(RoundedCornerShape(CCRadius.Full))
                            .background(if (free) Color(0xFF34D399) else Color(0x4794A3B8))
                            .then(
                                if (selected) {
                                    Modifier.border(1.dp, CCColor.Iris.copy(alpha = 0.35f), RoundedCornerShape(CCRadius.Full))
                                } else Modifier
                            ),
                    )
                }
            }
        }
    }
}

/** 教学楼选择弹层 —— 对齐 `Classrooms.tsx:503-569` 的 `ClassroomPicker`。 */
@Composable
private fun ClassroomPickerSheet(
    meta: ClassroomMeta,
    selectedCampus: String,
    selectedBuilding: String,
    onDismiss: () -> Unit,
    onPickCampus: (String) -> Unit,
    onPickBuilding: (String) -> Unit,
) {
    val dark = LocalIsDark.current
    val ink = if (dark) CCDarkColor.Ink else CCColor.Ink
    val grey = if (dark) CCDarkColor.Grey else CCColor.Grey
    androidx.compose.ui.window.Dialog(
        onDismissRequest = onDismiss,
        properties = androidx.compose.ui.window.DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 24.dp),
            contentAlignment = Alignment.BottomCenter,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 460.dp)
                    .heightIn(max = 560.dp)
                    .clip(RoundedCornerShape(26.dp))
                    .background(if (dark) CCDarkColor.Card else CCColor.Card)
                    .padding(horizontal = 16.dp, vertical = 14.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text("选择教学楼", fontSize = 16.sp, fontWeight = FontWeight.Bold, color = ink)
                if (meta.campuses.size > 1) {
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        meta.campuses.forEach { c ->
                            val active = c == selectedCampus
                            Surface(
                                onClick = { if (!active) onPickCampus(c) },
                                shape = RoundedCornerShape(CCRadius.Full),
                                color = if (active) CCColor.Iris else (if (dark) CCDarkColor.Chip else CCColor.Chip),
                            ) {
                                Text(
                                    text = c,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = if (active) Color.White else grey,
                                    modifier = Modifier.padding(horizontal = 15.dp, vertical = 8.dp),
                                )
                            }
                        }
                    }
                }
                Column(
                    modifier = Modifier
                        .heightIn(max = 420.dp)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    meta.buildings.forEach { b ->
                        val active = b == selectedBuilding
                        Surface(
                            onClick = { onPickBuilding(b) },
                            shape = RoundedCornerShape(CCRadius.Tile),
                            color = if (active) CCColor.IrisTint else Color.Transparent,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text(
                                text = b,
                                fontSize = 14.5.sp,
                                fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
                                color = if (active) CCColor.Iris else ink,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 11.dp),
                            )
                        }
                    }
                }
            }
        }
    }
}

/** 正式路径：把 [ClassroomsPanel] 的数据动作绑到 [StudyRepository]。 */
@Composable
private fun ClassroomsTabContent(
    state: StudyUiState,
    repository: StudyRepository,
    onLogin: () -> Unit,
    initialCampus: String = "",
    initialBuilding: String = "",
    onLocateBuilding: ((String) -> Unit)? = null,
    onSubtitleChange: (String) -> Unit = {},
    refreshTick: Int = 0,
) {
    val scope = rememberCoroutineScope()
    ClassroomsPanel(
        state = state,
        onQuery = { campus, building, date, force ->
            scope.launch { repository.queryFreeClassrooms(campus, building, date, force) }
        },
        onClearDay = { repository.clearClassroomDay() },
        onLoadMeta = { campusName -> scope.launch { repository.loadClassroomMeta(campusName) } },
        onLogin = onLogin,
        initialCampus = initialCampus,
        initialBuilding = initialBuilding,
        onLocateBuilding = onLocateBuilding,
        onSubtitleChange = onSubtitleChange,
        refreshTick = refreshTick,
    )
}

@Composable
private fun ChaoxingTabContent(
    state: StudyUiState,
    prefs: AppPrefs,
    userPrefs: UserPreferences,
    onLogin: () -> Unit,
    onRefresh: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val dark = LocalIsDark.current
    val ink = if (dark) CCDarkColor.Ink else CCColor.Ink
    val grey = if (dark) CCDarkColor.Grey else CCColor.Grey

    val todos = remember(state.chaoxing, userPrefs.ignoredChaoxingCourses) {
        ChaoxingParser.buildTodos(
            works = state.chaoxing.works,
            exams = state.chaoxing.exams,
            ignoredCourses = userPrefs.ignoredChaoxingCourses,
        )
    }

    LazyColumn(
        contentPadding = PaddingValues(horizontal = CCSpace.Side, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        if (state.chaoxingError != null) {
            item {
                AuthBannerCard(
                    message = state.chaoxingError,
                    buttonLabel = if (state.chaoxingAuthRequired) "去登录学习通" else "重试",
                    onAction = if (state.chaoxingAuthRequired) onLogin else onRefresh,
                )
            }
        }

        if (!state.chaoxing.loggedIn && todos.isEmpty() && state.chaoxing.courses.isEmpty()) {
            item {
                SolidCard(modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text("连接超星学习通", fontWeight = FontWeight.Bold, fontSize = 16.sp, color = ink)
                        Text(
                            "登录后本地自动抓取待交作业、在线考试与在修课程，凭据与会话仅保存在本机 Keystore。",
                            fontSize = 13.sp,
                            color = grey,
                            lineHeight = 19.sp,
                        )
                        Button(
                            onClick = onLogin,
                            shape = RoundedCornerShape(CCRadius.Tile),
                            colors = ButtonDefaults.buttonColors(containerColor = CCColor.Iris),
                        ) {
                            Text("登录学习通")
                        }
                    }
                }
            }
        } else {
            item {
                val activeCount = todos.count { it.key !in userPrefs.manualDoneTodos }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "待办作业与考试（$activeCount）",
                        fontSize = 14.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = grey,
                    )
                    TextButton(onClick = onRefresh, enabled = !state.chaoxingBusy) {
                        Text(if (state.chaoxingBusy) "同步中…" else "同步最新")
                    }
                }
            }

            if (todos.isEmpty()) {
                item {
                    SolidCard(modifier = Modifier.fillMaxWidth()) {
                        Box(Modifier.padding(20.dp)) {
                            Text("当前没有待提交的学习通作业或考试", color = grey, fontSize = 14.sp)
                        }
                    }
                }
            } else {
                items(todos, key = { it.key }) { todo ->
                    val done = todo.key in userPrefs.manualDoneTodos
                    SolidCard(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                runCatching {
                                    context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(todo.url)))
                                }
                            },
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            IconButton(
                                onClick = { scope.launch { prefs.toggleManualDoneTodo(todo.key) } },
                                modifier = Modifier.size(32.dp),
                            ) {
                                Icon(
                                    imageVector = if (done) Icons.Filled.CheckCircle else Icons.Filled.RadioButtonUnchecked,
                                    contentDescription = "标记完成",
                                    tint = if (done) CCColor.Available else grey,
                                )
                            }
                            Spacer(Modifier.width(8.dp))
                            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                Text(
                                    text = todo.title,
                                    fontWeight = FontWeight.SemiBold,
                                    fontSize = 15.sp,
                                    color = if (done) grey else ink,
                                    textDecoration = if (done) TextDecoration.LineThrough else TextDecoration.None,
                                )
                                Text(
                                    text = listOfNotNull(
                                        if (todo.kind == "exam") "考试" else "作业",
                                        todo.course.takeIf(String::isNotBlank),
                                        todo.status.takeIf(String::isNotBlank),
                                    ).joinToString(" · "),
                                    fontSize = 12.5.sp,
                                    color = grey,
                                )
                            }
                            if (todo.timeText.isNotBlank()) {
                                Surface(
                                    color = if (todo.urgent && !done) CCColor.RoseTint else CCColor.Chip,
                                    shape = RoundedCornerShape(CCRadius.Full),
                                ) {
                                    Text(
                                        text = todo.timeText,
                                        fontSize = 11.5.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = if (todo.urgent && !done) CCColor.RoseInk else grey,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                    )
                                }
                            }
                        }
                    }
                }
            }

            if (state.chaoxing.courses.isNotEmpty()) {
                item {
                    Text(
                        text = "在修课程（${state.chaoxing.courses.size}）",
                        fontSize = 14.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = grey,
                        modifier = Modifier.padding(top = 6.dp),
                    )
                }
                items(state.chaoxing.courses, key = { "${it.courseId}_${it.clazzId}" }) { course ->
                    val ignored = course.courseName in userPrefs.ignoredChaoxingCourses
                    SolidCard(modifier = Modifier.fillMaxWidth()) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 12.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(course.courseName, fontWeight = FontWeight.SemiBold, fontSize = 15.sp, color = ink)
                                if (course.teacherName.isNotBlank()) {
                                    Text(course.teacherName, fontSize = 12.5.sp, color = grey)
                                }
                            }
                            TextButton(
                                onClick = {
                                    scope.launch {
                                        val next = userPrefs.ignoredChaoxingCourses.toMutableSet()
                                        if (!next.add(course.courseName)) next.remove(course.courseName)
                                        prefs.setIgnoredChaoxingCourses(next)
                                    }
                                },
                            ) {
                                Text(if (ignored) "已屏蔽待办" else "屏蔽待办")
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun AuthBannerCard(
    message: String,
    buttonLabel: String,
    onAction: () -> Unit,
) {
    Surface(
        color = CCColor.ChargingBg,
        shape = RoundedCornerShape(CCRadius.Tile),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = message,
                color = CCColor.ChargingText,
                fontSize = 13.sp,
                modifier = Modifier.weight(1f),
            )
            TextButton(onClick = onAction) { Text(buttonLabel) }
        }
    }
}
