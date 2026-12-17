package cn.edu.haust.campusassistant.feature.study

import android.content.Intent
import android.net.Uri
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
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
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import cn.edu.haust.campusassistant.core.datastore.AppPrefs
import cn.edu.haust.campusassistant.core.datastore.UserPreferences
import cn.edu.haust.campusassistant.core.design.component.CCModal
import cn.edu.haust.campusassistant.core.design.component.CCPrimaryButton
import cn.edu.haust.campusassistant.core.design.component.CCPullToRefresh
import cn.edu.haust.campusassistant.core.design.component.CCSecondaryButton
import cn.edu.haust.campusassistant.core.design.component.CCSegmentSize
import cn.edu.haust.campusassistant.core.design.component.CCSegmented
import cn.edu.haust.campusassistant.core.design.component.CCShimmerBox
import cn.edu.haust.campusassistant.core.design.component.SolidCard
import cn.edu.haust.campusassistant.core.design.component.clickablePressable
import cn.edu.haust.campusassistant.core.design.icon.CCIcons
import cn.edu.haust.campusassistant.core.design.theme.LocalHaptics
import cn.edu.haust.campusassistant.core.design.theme.LocalIsDark
import cn.edu.haust.campusassistant.core.design.theme.LocalReducedMotion
import cn.edu.haust.campusassistant.core.design.token.CCColor
import cn.edu.haust.campusassistant.core.design.token.CCDarkColor
import cn.edu.haust.campusassistant.core.design.token.CCMotion
import cn.edu.haust.campusassistant.core.design.token.CCRadius
import cn.edu.haust.campusassistant.core.design.token.CCShadow
import cn.edu.haust.campusassistant.core.design.token.CCSpace
import cn.edu.haust.campusassistant.core.design.token.CCThemeColor
import cn.edu.haust.campusassistant.core.network.CampusCookieJar
import java.time.LocalDate
import java.time.LocalTime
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
    onBack: (() -> Unit)? = null,
    onOpenSection: ((StudyTab) -> Unit)? = null,
    demoState: StudyUiState? = null,
    onDemoLogin: ((CampusAuthTarget) -> Unit)? = null,
    onRequestAuth: ((CampusAuthTarget) -> Unit)? = null,
    canLocateClassroom: (String) -> Boolean = { true },
) {
    val liveState by repository.state.collectAsState()
    val state = demoState ?: liveState
    val demo = demoState != null
    val userPrefs by prefs.preferences.collectAsState(initial = UserPreferences())
    val scope = rememberCoroutineScope()
    val dark = LocalIsDark.current
    val ink = if (dark) CCDarkColor.Ink else CCColor.Ink
    val grey = if (dark) CCDarkColor.Grey else CCColor.Grey
    val appContext = LocalContext.current
    val haptics = LocalHaptics.current

    var activeTab by remember(initialTab) { mutableStateOf(initialTab) }
    var authDialog by remember { mutableStateOf<CampusAuthTarget?>(null) }
    fun login(target: CampusAuthTarget) {
        val destination = if (demo && target == CampusAuthTarget.CLASSROOM) CampusAuthTarget.EAMS else target
        val callback = onRequestAuth ?: onDemoLogin.takeIf { demo }
        if (callback != null) callback(destination) else authDialog = destination
    }
    var dashSection by remember { mutableStateOf(DashSection.TODO) }
    var dashFilter by remember { mutableStateOf(DashTodoFilter.ALL) }

    fun refresh() {
        val message = when {
            demo -> "当前为演示模式，登录校园账号后可同步实时数据"
            activeTab == StudyTab.CHAOXING && userPrefs.chaoxingExamSafeMode ->
                "考试安全模式已开启，请先关闭或点击右上角打开学习通 App"
            else -> null
        }
        if (message != null) {
            android.widget.Toast.makeText(appContext, message, android.widget.Toast.LENGTH_SHORT).show()
            return
        }
        scope.launch {
            if (activeTab != StudyTab.CHAOXING) {
                repository.refreshEams(bypassCooldown = true)
            } else if (!state.canLoadChaoxing(userPrefs.chaoxingExamSafeMode)) {
                repository.refreshChaoxing(bypassCooldown = true)
            } else {
                when (dashSection) {
                    DashSection.MATERIALS -> repository.loadChaoxingCourses()
                    DashSection.PROGRESS -> repository.refreshChaoxingProgress(force = true)
                    DashSection.TODO -> if (dashFilter == DashTodoFilter.ACTIVITY) {
                        repository.refreshChaoxingActivities(force = true)
                    } else {
                        repository.refreshChaoxing(bypassCooldown = true)
                    }
                }
            }
        }
    }
    var classroomSubtitle by remember { mutableStateOf("自习空教室查询") }
    var classroomRefreshTick by remember { mutableIntStateOf(0) }
    // 课表页头副标题「M/D – M/D · 本周」（由 ScheduleTabContent 回传，`Schedule.tsx:211-214`）
    var scheduleSubtitle by remember { mutableStateOf("") }
    // 课表日/周视图偏好（参考端 `haust-kxm-sched-view`，默认 day）：
    // key 绑定 userPrefs.scheduleViewMode，保证 DataStore 首次回流时能覆盖初始默认值
    var scheduleViewMode by remember(userPrefs.scheduleViewMode) {
        mutableStateOf(userPrefs.scheduleViewMode)
    }
    // 学习 Dashboard（D9）：设置弹层由页头按钮打开
    var chaoxingSettingsOpen by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        if (!demo) repository.loadCache()
    }

    // D11：进入「学习」页自动刷新（60 秒节流；考试安全模式内仓库直接跳过）
    LaunchedEffect(activeTab) {
        if (!demo && activeTab == StudyTab.CHAOXING) {
            repository.refreshChaoxingIfStale()
        }
    }

    // 从首页「查空教室」带校区进入：若当前字典不是该校区，按目标校区重新加载（`App.tsx:2311-2313`）
    LaunchedEffect(activeTab, initialCampus) {
        if (!demo && activeTab == StudyTab.CLASSROOMS) repository.loadClassroomMeta(initialCampus)
    }

    Column(modifier = Modifier.fillMaxSize()) {
        // 页头全宽出血（`.ag-header { margin: 0 -16px }`），内部自带 16dp 横向内边距。
        // 深色下表面色是 #000000，若被外层 padding / weight 包住会变成硬边黑块。
        val headerTitle = when (activeTab) {
            StudyTab.CLASSROOMS -> "空闲教室"
            StudyTab.SCHEDULE -> "课表"
            StudyTab.EXAMS -> "考试"
            StudyTab.CHAOXING -> "学习通"
        }
        val headerSubtitle = when (activeTab) {
            StudyTab.CLASSROOMS -> classroomSubtitle
            StudyTab.SCHEDULE -> scheduleSubtitle.ifBlank {
                state.courses.term.ifBlank { BellSchedule.forDate().let { "${it.name} · ${it.season}" } }
            }
            StudyTab.CHAOXING -> chaoxingSubtitle(state, userPrefs)
            StudyTab.EXAMS -> if (state.exams.exams.isEmpty()) "暂无数据" else "已发布 ${state.exams.exams.size} 场"
        }
        val refreshHeader: () -> Unit = {
            if (demo) refresh()
            else if (activeTab == StudyTab.CLASSROOMS) {
                val meta = repository.state.value.classroomMeta
                // C7：有 meta 时只重拉当天教室，不重置楼栋（`Classrooms.tsx:254-257`）
                if (meta == null) scope.launch { repository.loadClassroomMeta(initialCampus) }
                else classroomRefreshTick += 1
            } else {
                refresh()
            }
        }
        val currentRefreshBusy = when (activeTab) {
            StudyTab.SCHEDULE, StudyTab.EXAMS -> state.eamsBusy
            StudyTab.CHAOXING -> state.chaoxingRefreshing()
            StudyTab.CLASSROOMS -> state.classroomBusy
        }
        cn.edu.haust.campusassistant.core.design.component.CCPageHeader(
            title = headerTitle,
            subtitle = headerSubtitle,
            onRefresh = refreshHeader,
            onBack = onBack,
            refreshBusy = currentRefreshBusy,
            extra = if (activeTab == StudyTab.CHAOXING) {
                {
                    // D9：学习页头两个按钮「设置(N)」「打开 App」（`Dashboard.tsx:742-755`）
                    val ignoredCount = userPrefs.ignoredChaoxingCourses.size
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box(
                            modifier = Modifier
                                .height(40.dp)
                                .clip(RoundedCornerShape(14.dp))
                                .background(CCThemeColor.irisTint)
                                .clickablePressable {
                                    haptics.light()
                                    chaoxingSettingsOpen = true
                                }
                                .padding(horizontal = 14.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = if (ignoredCount > 0) "设置($ignoredCount)" else "设置",
                                fontSize = 13.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = CCThemeColor.iris,
                            )
                        }
                        Box(
                            modifier = Modifier
                                .height(40.dp)
                                .clip(RoundedCornerShape(14.dp))
                                .background(CCThemeColor.irisTint)
                                .clickablePressable {
                                    haptics.light()
                                    launchChaoxingApp(appContext)
                                }
                                .padding(horizontal = 14.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = "打开 App",
                                fontSize = 13.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = CCThemeColor.iris,
                            )
                        }
                    }
                }
            } else {
                null
            },
        )

        Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
            when (activeTab) {
            StudyTab.SCHEDULE -> ScheduleTabContent(
                state = state,
                userPrefs = userPrefs,
                onLogin = { login(CampusAuthTarget.EAMS) },
                onRefresh = ::refresh,
                onLocateBuilding = onLocateBuilding,
                viewMode = scheduleViewMode,
                onViewModeChange = { v ->
                    scheduleViewMode = v
                    scope.launch { prefs.setScheduleViewMode(v) }
                },
                onSubtitleChange = { scheduleSubtitle = it },
                onPersistWeekendPref = { if (!demo) prefs.setScheduleWeekendPref(it) },
            )
            StudyTab.EXAMS -> ExamsTabContent(
                state = state,
                onLogin = { login(CampusAuthTarget.EAMS) },
                onRefresh = ::refresh,
            )
            StudyTab.CLASSROOMS -> if (demo) {
                AuthBannerCard("登录校园账号后查询自习空教室", "去登录") { login(CampusAuthTarget.CLASSROOM) }
            } else ClassroomsTabContent(
                state = state,
                repository = repository,
                initialCampus = initialCampus,
                initialBuilding = initialBuilding,
                onLogin = { login(CampusAuthTarget.CLASSROOM) },
                onLocateBuilding = onLocateBuilding,
                canLocateClassroom = canLocateClassroom,
                onSubtitleChange = { classroomSubtitle = it },
                refreshTick = classroomRefreshTick,
            )
            StudyTab.CHAOXING -> ChaoxingTabContent(
                state = state,
                prefs = prefs,
                userPrefs = userPrefs,
                cookieJar = cookieJar,
                settingsOpen = chaoxingSettingsOpen,
                onSettingsOpenChange = { chaoxingSettingsOpen = it },
                onLogin = { login(CampusAuthTarget.CHAOXING) },
                onRefresh = ::refresh,
                onViewChange = { section, filter ->
                    dashSection = section
                    dashFilter = filter
                },
                repository = repository,
                demo = demo,
            )
            }
        }
    }

    authDialog?.let { target ->
        CampusWebAuthDialog(
            target = target,
            cookieJar = cookieJar,
            memory = repository.loginMemory,
            onDismiss = { authDialog = null },
            onAuthenticated = { classroomToken ->
                authDialog = null
                scope.launch {
                    when (target) {
                        CampusAuthTarget.EAMS -> repository.refreshEams(bypassCooldown = true)
                        CampusAuthTarget.CLASSROOM -> {
                            if (!classroomToken.isNullOrBlank()) {
                                repository.saveClassroomToken(classroomToken)
                            }
                            repository.loadClassroomMeta()
                        }
                        CampusAuthTarget.CHAOXING -> repository.refreshAfterChaoxingLogin()
                        CampusAuthTarget.DORM_POWER -> Unit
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
) {
    val teachingZone = remember { ZoneId.of("Asia/Shanghai") }
    var today by remember { mutableStateOf(LocalDate.now(teachingZone)) }
    LaunchedEffect(teachingZone) {
        while (true) {
            today = LocalDate.now(teachingZone)
            delay(15_000L)
        }
    }
    val todayWd = today.dayOfWeek.value
    // S7：周上限 20（`Schedule.tsx:10`）；「回本周」只回官方当前周，不编造第 1 周、不持久化。
    val officialWeek = remember(userPrefs.weekAnchorWeek, userPrefs.weekAnchorMonday, today) {
        BellSchedule.resolveCurrentWeekOrNull(userPrefs.weekAnchorWeek, userPrefs.weekAnchorMonday, today)
    }
    val currentWeek = officialWeek ?: 0
    var selectedWeek by remember { mutableIntStateOf(officialWeek ?: 1) }
    var weekTouched by remember { mutableStateOf(false) }
    LaunchedEffect(officialWeek) {
        // 参考端 `App.tsx:1464`：仅在用户没手动选过周时跟随官方当前周
        if (!weekTouched && officialWeek != null) selectedWeek = officialWeek
    }
    var selectedDay by remember { mutableIntStateOf(todayWd) }
    var daySlideDir by remember { mutableIntStateOf(0) }
    var weeksOpen by remember { mutableStateOf(false) }
    var detailSessionId by remember { mutableStateOf<String?>(null) }
    var conflictScope by remember { mutableStateOf<ConflictScope?>(null) }
    var weekendPref by remember { mutableStateOf(userPrefs.scheduleWeekendPref) }
    var extrasExpanded by remember { mutableStateOf<Boolean?>(null) }
    var showAllExtras by remember { mutableStateOf(false) }
    var clockTick by remember { mutableIntStateOf(0) }
    val scope = rememberCoroutineScope()
    val dark = LocalIsDark.current
    val reduced = LocalReducedMotion.current
    val haptics = LocalHaptics.current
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

    // 周一的真实日期（`App.tsx:1528-1543`）：以锚点周一与锚点周次差推算选中周周一
    val anchorMonday = remember(userPrefs.weekAnchorWeek, userPrefs.weekAnchorMonday, selectedWeek, today) {
        BellSchedule.mondayForWeek(
            anchorWeek = userPrefs.weekAnchorWeek,
            anchorMondayIso = userPrefs.weekAnchorMonday,
            targetWeek = selectedWeek,
            today = today,
        )
    }
    fun dateFor(day: Int): LocalDate = anchorMonday.plusDays((day - 1).toLong())
    fun dateLabel(day: Int): String =
        if (officialWeek == null) "" else "%d/%d".format(dateFor(day).monthValue, dateFor(day).dayOfMonth)
    fun dateFull(day: Int): String =
        if (officialWeek == null) "日期待同步" else "%d 月 %d 日".format(dateFor(day).monthValue, dateFor(day).dayOfMonth)

    val showWeekSelection = !state.courses.hasTable || officialWeek != null || weekTouched
    val isCurrentWeek = officialWeek != null && selectedWeek == officialWeek
    val isToday = { d: Int -> isCurrentWeek && d == todayWd }
    LaunchedEffect(selectedWeek, officialWeek, selectedDay, userPrefs.weekAnchorMonday, showWeekSelection) {
        onSubtitleChange(when {
            officialWeek == null && !weekTouched -> "教学周待同步"
            officialWeek == null -> "第 $selectedWeek 周 · 历史周浏览"
            else -> "${dateLabel(1)} – ${dateLabel(7)}" + if (isCurrentWeek) " · 本周" else ""
        })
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
    val loggedIn = !state.eamsAuthRequired &&
        (hasTable || state.courses.term.isNotBlank() || state.eamsError != null)
    val needsTable = !hasTable

    fun selectWeek(target: Int) {
        val w = target.coerceIn(1, 20)
        weeksOpen = false
        if (w == selectedWeek && showWeekSelection) return
        weekTouched = true
        daySlideDir = 0
        selectedWeek = w
    }

    fun selectDay(target: Int) {
        if (target == selectedDay || target !in 1..7) return
        daySlideDir = if (target > selectedDay) 1 else -1
        selectedDay = target
    }

    CCPullToRefresh(
        refreshing = state.eamsBusy,
        onRefresh = onRefresh,
        modifier = Modifier.fillMaxSize(),
    ) {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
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
                            Box(
                                modifier = Modifier
                                    .size(32.dp)
                                    .clip(CircleShape)
                                    .clickablePressable(
                                        enabled = selectedWeek > 1,
                                        targetScale = CCMotion.CONTROL_PRESS_SCALE,
                                    ) {
                                        haptics.light()
                                        selectWeek(selectedWeek - 1)
                                    },
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(
                                    CCIcons.Left,
                                    contentDescription = "上一周",
                                    tint = accent.copy(alpha = if (selectedWeek > 1) 1f else 0.34f),
                                    modifier = Modifier.size(16.dp),
                                )
                            }
                            val chevronAngle by animateFloatAsState(
                                targetValue = if (weeksOpen) 0f else 180f,
                                animationSpec = tween(CCMotion.duration(220, reduced), easing = CCMotion.SpringEasing),
                                label = "week-drawer-chevron",
                            )
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(CCRadius.Full))
                                    .clickablePressable(targetScale = CCMotion.BUTTON_PRESS_SCALE) {
                                        haptics.light()
                                        weeksOpen = !weeksOpen
                                    }
                                    .padding(horizontal = 6.dp, vertical = 7.dp),
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                                ) {
                                    Text(
                                        text = if (showWeekSelection) "第 $selectedWeek 周" else "选择周次",
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 13.sp,
                                        color = ink,
                                        style = TextStyle(fontFeatureSettings = "tnum"),
                                    )
                                    Icon(
                                        CCIcons.ChevronUp,
                                        contentDescription = if (weeksOpen) "收起周次" else "展开周次",
                                        tint = grey,
                                        modifier = Modifier
                                            .size(12.dp)
                                            .graphicsLayer { rotationZ = chevronAngle },
                                    )
                                }
                            }
                            Box(
                                modifier = Modifier
                                    .size(32.dp)
                                    .clip(CircleShape)
                                    .clickablePressable(
                                        enabled = selectedWeek < 20,
                                        targetScale = CCMotion.CONTROL_PRESS_SCALE,
                                    ) {
                                        haptics.light()
                                        selectWeek(if (showWeekSelection) selectedWeek + 1 else 1)
                                    },
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(
                                    CCIcons.Arrow,
                                    contentDescription = "下一周",
                                    tint = accent.copy(alpha = if (selectedWeek < 20) 1f else 0.34f),
                                    modifier = Modifier.size(16.dp),
                                )
                            }
                        }
                        if (officialWeek != null && !isCurrentWeek) {
                            val pillShape = RoundedCornerShape(CCRadius.Full)
                            Box(
                                modifier = Modifier
                                    .clip(pillShape)
                                    .background(CCThemeColor.irisTint, pillShape)
                                    .border(1.dp, accent.copy(alpha = 0.28f), pillShape)
                                    .clickablePressable(targetScale = CCMotion.BUTTON_PRESS_SCALE) {
                                        haptics.light()
                                        weeksOpen = false
                                        weekTouched = false
                                        selectedWeek = officialWeek
                                        daySlideDir = 0
                                        selectedDay = todayWd
                                    }
                                    .padding(horizontal = 9.dp, vertical = 7.dp),
                            ) {
                                Text(
                                    text = "回本周",
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = accent,
                                )
                            }
                        } else if (officialWeek == null && hasTable) {
                            Text(
                                text = "周次待同步",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = grey,
                                modifier = Modifier.padding(horizontal = 6.dp),
                            )
                        }
                        if (viewMode == "week") {
                            val weekendBg by animateColorAsState(
                                targetValue = if (showWeekends) CCThemeColor.irisTint else CCThemeColor.chip,
                                animationSpec = tween(CCMotion.duration(160, reduced)),
                                label = "weekend-pill-bg",
                            )
                            val weekendFg by animateColorAsState(
                                targetValue = if (showWeekends) accent else grey,
                                animationSpec = tween(CCMotion.duration(160, reduced)),
                                label = "weekend-pill-fg",
                            )
                            val pillShape = RoundedCornerShape(CCRadius.Full)
                            Box(
                                modifier = Modifier
                                    .clip(pillShape)
                                    .background(weekendBg, pillShape)
                                    .border(
                                        1.dp,
                                        if (showWeekends) accent.copy(alpha = 0.28f) else CCThemeColor.hairline,
                                        pillShape,
                                    )
                                    .clickablePressable(targetScale = CCMotion.BUTTON_PRESS_SCALE) {
                                        haptics.light()
                                        val next = if (showWeekends) "5" else "7"
                                        weekendPref = next
                                        scope.launch { onPersistWeekendPref(next) }
                                    }
                                    .padding(horizontal = 9.dp, vertical = 7.dp),
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                                ) {
                                    Text(
                                        text = if (showWeekends) "7 天" else "5 天",
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = weekendFg,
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
                            onSelect = {
                                if (it != viewMode) {
                                    haptics.light()
                                    onViewModeChange(it)
                                }
                            },
                            modifier = Modifier.width(88.dp),
                            size = CCSegmentSize.Sm,
                        )
                    }

                    AnimatedVisibility(
                        visible = weeksOpen,
                        enter = expandVertically(
                            tween(CCMotion.duration(240, reduced), easing = CCMotion.SpringEasing),
                        ) + fadeIn(tween(CCMotion.duration(180, reduced))),
                        exit = shrinkVertically(tween(CCMotion.duration(180, reduced))) +
                            fadeOut(tween(CCMotion.duration(140, reduced))),
                    ) {
                        Column(
                            modifier = Modifier.padding(top = 4.dp),
                            verticalArrangement = Arrangement.spacedBy(5.dp),
                        ) {
                            (1..20).chunked(5).forEach { rowWeeks ->
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                                ) {
                                    rowWeeks.forEach { w ->
                                        val active = showWeekSelection && w == selectedWeek
                                        val isCur = w == currentWeek
                                        val cellBg by animateColorAsState(
                                            targetValue = if (active) CCThemeColor.irisTint else CCThemeColor.chip,
                                            animationSpec = tween(CCMotion.duration(150, reduced)),
                                            label = "week-cell-bg",
                                        )
                                        val cellBorder by animateColorAsState(
                                            targetValue = if (active) accent else Color.Transparent,
                                            animationSpec = tween(CCMotion.duration(150, reduced)),
                                            label = "week-cell-border",
                                        )
                                        Box(
                                            modifier = Modifier
                                                .weight(1f)
                                                .heightIn(min = 44.dp)
                                                .clip(RoundedCornerShape(12.dp))
                                                .background(cellBg)
                                                .border(1.dp, cellBorder, RoundedCornerShape(12.dp))
                                                .clickablePressable(targetScale = CCMotion.BUTTON_PRESS_SCALE) {
                                                    haptics.light()
                                                    selectWeek(w)
                                                }
                                                .padding(vertical = 5.dp),
                                            contentAlignment = Alignment.Center,
                                        ) {
                                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                                Text(
                                                    text = "$w",
                                                    fontSize = 14.sp,
                                                    fontWeight = FontWeight.Bold,
                                                    color = if (active) accent else ink,
                                                    style = TextStyle(fontFeatureSettings = "tnum"),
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

        if (!showWeekSelection) {
            item {
                ScheduleEmptyCard(
                    title = "当前教学周待同步",
                    sub = "刷新教务课表，或选择一个教学周查看已同步的课程。",
                    actionLabel = "刷新课表",
                    onAction = onRefresh,
                    ink = ink,
                    grey = grey,
                )
            }
            return@LazyColumn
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
                        val inactiveBg = if (dark) CCDarkColor.Card else CCColor.Card
                        val inactiveBorder = if (dark) CCDarkColor.Hairline else CCColor.Hairline
                        val labelColor by animateColorAsState(
                            targetValue = when {
                                active -> Color.White
                                todayCell -> accent
                                else -> grey
                            },
                            animationSpec = tween(CCMotion.duration(160, reduced)),
                            label = "day-ribbon-label",
                        )
                        val numColor by animateColorAsState(
                            targetValue = when {
                                active -> Color.White
                                todayCell -> accent
                                else -> ink
                            },
                            animationSpec = tween(CCMotion.duration(160, reduced)),
                            label = "day-ribbon-num",
                        )
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 71.dp)
                                .then(
                                    if (active) {
                                        Modifier.shadow(
                                            elevation = CCShadow.IrisElevation,
                                            shape = shape,
                                            ambientColor = Color(0x524A5BD6),
                                            spotColor = Color(0x524A5BD6),
                                        )
                                    } else Modifier,
                                )
                                .clip(shape)
                                .then(
                                    if (active) {
                                        Modifier.background(
                                            Brush.linearGradient(listOf(Color(0xFF4A5BD6), Color(0xFF633FBB))),
                                            shape,
                                        )
                                    } else {
                                        Modifier
                                            .background(inactiveBg, shape)
                                            .border(1.dp, inactiveBorder, shape)
                                    },
                                )
                                .clickablePressable(targetScale = CCMotion.BUTTON_PRESS_SCALE) {
                                    haptics.light()
                                    selectDay(d)
                                }
                                .padding(vertical = 6.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Text(
                                    text = WEEKDAY_LABELS[d - 1].removePrefix("周"),
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = labelColor,
                                )
                                Text(
                                    text = dateLabel(d).substringAfter("/"),
                                    fontSize = 20.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = numColor,
                                    style = TextStyle(fontFeatureSettings = "tnum"),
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

            if (needsTable) {
                item {
                    ScheduleEmptyCard(
                        title = if (!loggedIn) "还没登录教务" else "课表还没拉下来",
                        sub = if (!loggedIn) "登录后这里会显示你的课表。" else (state.eamsError ?: "点右上角刷新重试一次。"),
                        actionLabel = if (!loggedIn) "登录教务" else "刷新课表",
                        onAction = if (!loggedIn) onLogin else onRefresh,
                        ink = ink,
                        grey = grey,
                    )
                }
            } else {
                item {
                    val density = LocalDensity.current
                    val threshold = with(density) { 60.dp.toPx() }
                    val slidePx = with(density) { 22.dp.roundToPx() }
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 420.dp)
                            .pointerInput(selectedDay, selectedWeek) {
                                var totalX = 0f
                                var totalY = 0f
                                detectHorizontalDragGestures(
                                    onDragStart = {
                                        totalX = 0f
                                        totalY = 0f
                                    },
                                    onDragEnd = {
                                        val delta = resolveDaySwipeDelta(totalX, totalY, threshold)
                                        if (delta != 0) {
                                            val next = (selectedDay + delta).coerceIn(1, 7)
                                            if (next != selectedDay) {
                                                haptics.light()
                                                selectDay(next)
                                            }
                                        }
                                    },
                                    onHorizontalDrag = { change, dragAmount ->
                                        totalX += dragAmount
                                        totalY += abs(change.position.y - change.previousPosition.y)
                                    },
                                )
                            },
                    ) {
                        AnimatedContent(
                            targetState = selectedDay,
                            transitionSpec = {
                                val dir = daySlideDir
                                if (dir == 0 || reduced) return@AnimatedContent EnterTransition.None togetherWith ExitTransition.None
                                val animMs = CCMotion.duration(220, reduced)
                                (slideInHorizontally(tween(animMs, easing = CCMotion.SpringEasing)) { dir * slidePx } +
                                    fadeIn(tween(animMs))) togetherWith
                                    (slideOutHorizontally(tween(animMs, easing = CCMotion.SpringEasing)) { -dir * slidePx } +
                                        fadeOut(tween(CCMotion.duration(160, reduced))))
                            },
                            label = "day-viewport-swipe",
                        ) { targetDay ->
                            val targetSessions = remember(weekSessions, targetDay) {
                                weekSessions.filter { it.weekday == targetDay }.sortedBy { it.startPeriod }
                            }
                            if (targetSessions.isEmpty()) {
                                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                    Text(
                                        "${dateFull(targetDay)} ${WEEKDAY_LABELS[targetDay - 1]}",
                                        color = ink, fontWeight = FontWeight.Bold, fontSize = 20.sp,
                                        modifier = Modifier.padding(top = 4.dp),
                                    )
                                    ScheduleEmptyCard(
                                        title = "这一天没有课", sub = "安排点自己的事吧。",
                                        actionLabel = null, onAction = onRefresh, ink = ink, grey = grey,
                                    )
                                }
                            } else {
                                Column(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalArrangement = Arrangement.spacedBy(10.dp),
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.Bottom,
                                    ) {
                                        Text(
                                            text = "${dateFull(targetDay)} ${WEEKDAY_LABELS[targetDay - 1]}",
                                            fontSize = 20.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = ink,
                                        )
                                        Text("${targetSessions.size} 门课程", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = grey)
                                    }
                                    val parsed = targetSessions.map { sess ->
                                        val from = BellSchedule.parseMinutes(sess.startTime) ?: 0
                                        val to = BellSchedule.parseMinutes(sess.endTime) ?: 0
                                        sess to (from to to)
                                    }
                                    val nextId = if (isToday(targetDay)) {
                                        parsed.firstOrNull { (_, r) -> r.first > nowMinutes }?.first?.id
                                    } else null
                                    parsed.forEachIndexed { idx, (sess, range) ->
                                        val prev = parsed.getOrNull(idx - 1)?.first
                                        val sameSlot = prev != null && prev.startPeriod == sess.startPeriod && prev.endPeriod == sess.endPeriod
                                        val live = isToday(targetDay) && nowMinutes in range.first until range.second
                                        val ended = isToday(targetDay) && nowMinutes >= range.second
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
                val extrasChevron by animateFloatAsState(
                    targetValue = if (showExtrasBody) 0f else 180f,
                    animationSpec = tween(CCMotion.duration(220, reduced), easing = CCMotion.SpringEasing),
                    label = "extras-chevron",
                )
                SolidCard(modifier = Modifier.fillMaxWidth()) {
                    Column {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickablePressable(targetScale = CCMotion.SCHEDULE_PRESS_SCALE) {
                                    haptics.light()
                                    extrasExpanded = !showExtrasBody
                                }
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
                                    color = if (activeUnscheduled.isNotEmpty()) CCThemeColor.irisTint else CCThemeColor.chip,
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
                            Icon(
                                CCIcons.ChevronUp,
                                contentDescription = if (showExtrasBody) "收起" else "展开",
                                tint = grey,
                                modifier = Modifier
                                    .size(13.dp)
                                    .graphicsLayer { rotationZ = extrasChevron },
                            )
                        }
                        AnimatedVisibility(
                            visible = showExtrasBody,
                            enter = expandVertically(
                                tween(CCMotion.duration(220, reduced), easing = CCMotion.SpringEasing),
                            ) + fadeIn(tween(CCMotion.duration(160, reduced))),
                            exit = shrinkVertically(tween(CCMotion.duration(180, reduced))) +
                                fadeOut(tween(CCMotion.duration(140, reduced))),
                        ) {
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
                                                color = if (dark && isLab) Color(0xFF1A0B10) else Color.White,
                                                modifier = Modifier
                                                    .clip(RoundedCornerShape(CCRadius.Full))
                                                    .background(coursePalette(if (isLab) "lab" else "elec", dark).mark)
                                                    .padding(horizontal = 6.dp, vertical = 1.dp),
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
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(RoundedCornerShape(CCRadius.Full))
                                            .background(CCThemeColor.chip)
                                            .clickablePressable(targetScale = CCMotion.BUTTON_PRESS_SCALE) {
                                                haptics.light()
                                                showAllExtras = !showAllExtras
                                            }
                                            .padding(vertical = 8.dp),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        Text(
                                            text = if (showAllExtras) "仅看本周" else "展开本学期其他周（+${otherUnscheduled.size} 项）",
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            color = grey,
                                            textAlign = TextAlign.Center,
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
                val shape = RoundedCornerShape(CCRadius.Tile)
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(shape)
                        .background(CCThemeColor.chargingBg, shape)
                        .border(1.dp, CCThemeColor.chargingText.copy(alpha = 0.22f), shape)
                        .clickablePressable(targetScale = CCMotion.SCHEDULE_PRESS_SCALE) {
                            haptics.light()
                            conflictScope = ConflictScope.Week
                        }
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Icon(CCIcons.Warning, contentDescription = null, tint = CCThemeColor.chargingText, modifier = Modifier.size(16.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "本周有 ${conflicts.size} 组课程冲突",
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Bold,
                                color = CCThemeColor.chargingText,
                            )
                            Text(
                                text = "$conflictDays · 查看并确认安排",
                                fontSize = 11.5.sp,
                                color = CCThemeColor.chargingText,
                            )
                        }
                        Icon(CCIcons.Arrow, contentDescription = null, tint = CCThemeColor.chargingText, modifier = Modifier.size(14.dp))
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
                conflictScope = ConflictScope.ForSession(sess.id)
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
    conflictScope?.let { conflict ->
        val visibleGroups = when (conflict) {
            ConflictScope.Week -> conflicts
            is ConflictScope.ForSession -> conflicts.filter { group -> group.items.any { it.id == conflict.id } }
        }
        ConflictDialog(
            groups = visibleGroups,
            dark = dark,
            ink = ink,
            grey = grey,
            onDismiss = { conflictScope = null },
            onPick = { id ->
                conflictScope = null
                detailSessionId = id
            },
        )
    }
}

private sealed interface ConflictScope {
    data object Week : ConflictScope
    data class ForSession(val id: String) : ConflictScope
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
                val haptics = LocalHaptics.current
                CCPrimaryButton(
                    text = actionLabel,
                    fullWidth = false,
                    onClick = {
                        haptics.light()
                        onAction()
                    },
                )
            }
        }
    }
}

/** 日视图时间轴行（`schedule-modern.css:314-485` 的 `.sm-timeline-row` / `.sm-day-card`）。 */
@OptIn(ExperimentalLayoutApi::class)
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
    val haptics = LocalHaptics.current
    val reduced = LocalReducedMotion.current
    val cardShape = RoundedCornerShape(17.dp)
    val liveTransition = if (live && !reduced) rememberInfiniteTransition(label = "day-live") else null
    val haloAlpha = liveTransition?.animateFloat(
        initialValue = 0.45f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(2500), RepeatMode.Reverse),
        label = "day-live-halo",
    )?.value ?: 1f
    val dotAlpha = liveTransition?.animateFloat(
        initialValue = 0.42f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(1800), RepeatMode.Reverse),
        label = "day-live-dot",
    )?.value ?: 1f
    val dotScale = liveTransition?.animateFloat(
        initialValue = 0.84f,
        targetValue = 1.08f,
        animationSpec = infiniteRepeatable(tween(1800), RepeatMode.Reverse),
        label = "day-live-dot-scale",
    )?.value ?: 1f
    val glassWash = Brush.linearGradient(
        if (dark) listOf(Color(0x0FFFFFFF), Color.Transparent)
        else listOf(Color(0x4DFFFFFF), Color.Transparent),
    )

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(IntrinsicSize.Min),
        verticalAlignment = Alignment.Top,
    ) {
        Box(modifier = Modifier.width(54.dp).fillMaxHeight()) {
            if (!sameSlotAsPrev) {
                Column(modifier = Modifier.fillMaxWidth().padding(top = 12.dp, end = 8.dp)) {
                    Text(
                        sess.startTime,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold,
                        color = if (dark) CCDarkColor.Ink else CCColor.Ink,
                        style = TextStyle(fontFeatureSettings = "tnum"),
                    )
                    Text(
                        sess.endTime,
                        fontSize = 11.sp,
                        color = grey,
                        style = TextStyle(fontFeatureSettings = "tnum"),
                        modifier = Modifier.padding(top = 2.dp),
                    )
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
        Box(
            modifier = Modifier
                .weight(1f)
                .alpha(if (ended) 0.72f else 1f)
                .then(
                    if (live) {
                        Modifier.shadow(
                            elevation = CCShadow.IrisElevation,
                            shape = cardShape,
                            ambientColor = accent.copy(alpha = 0.35f * haloAlpha),
                            spotColor = accent.copy(alpha = 0.35f * haloAlpha),
                        )
                    } else Modifier,
                )
                .clip(cardShape)
                .background(cardBg, cardShape)
                .background(glassWash, cardShape)
                .border(
                    width = if (live) 1.5.dp else 1.dp,
                    color = if (live) accent.copy(alpha = haloAlpha) else pal.edge,
                    shape = cardShape,
                )
                .clickablePressable(targetScale = 0.96f) {
                    haptics.light()
                    onClick()
                },
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(IntrinsicSize.Min),
            ) {
                Box(
                    modifier = Modifier
                        .align(Alignment.CenterStart)
                        .padding(vertical = 10.dp)
                        .width(4.dp)
                        .fillMaxHeight()
                        .clip(RoundedCornerShape(CCRadius.Full))
                        .background(pal.mark),
                )
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 17.dp, end = 14.dp, top = 12.dp, bottom = 13.dp),
                    verticalArrangement = Arrangement.spacedBy(7.dp),
                ) {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Surface(
                            color = pal.glass,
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
                                    color = if (dark) Color(0xFF1A0B10) else Color.White,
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
                                Box(
                                    Modifier
                                        .size(6.dp)
                                        .graphicsLayer {
                                            alpha = dotAlpha
                                            scaleX = dotScale
                                            scaleY = dotScale
                                        }
                                        .clip(CircleShape)
                                        .background(liveFg(dark)),
                                )
                                Text("上课中", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = liveFg(dark))
                            }
                        }
                        if (next) {
                            Surface(color = CCThemeColor.irisTint, shape = RoundedCornerShape(CCRadius.Full)) {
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
                    Text(
                        sess.courseName,
                        fontSize = 17.sp,
                        fontWeight = FontWeight.Bold,
                        color = ink,
                        lineHeight = 22.sp,
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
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
                                color = CCThemeColor.faultText,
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
    val rowCount = maxOf(12, sessions.maxOfOrNull { it.endPeriod } ?: 0)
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
                        .background(if (todayCell) CCThemeColor.irisTint else Color.Transparent),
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
                        // 今日列加粗红线画在课程块之上（`Schedule.tsx:476-479` 的 `.sm-now-today`）
                        if (todayCol && activePeriodIndex in 0 until rowCount) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .offset(y = rowHeight * activePeriodIndex + rowHeight * activeTopFraction - 0.5.dp)
                                    .height(2.dp)
                                    .background(nowLineColor(dark)),
                            )
                        }
                    }
                }
            }
            // 当前节次红线（`Schedule.tsx:471-480` + `schedule-modern.css:741-768`）：
            // 从 34dp 节次轴右侧起画 1dp 彩色线 + 左侧 6dp 圆点；y 相对主体 Box（不含 42dp 表头）
            if (activePeriodIndex >= 0 && activePeriodIndex < rowCount) {
                val y = rowHeight * activePeriodIndex + rowHeight * activeTopFraction
                Box(
                    modifier = Modifier
                        .padding(start = 34.dp)
                        .fillMaxWidth()
                        .offset(y = y)
                        .height(1.dp)
                        .background(nowLineColor(dark).copy(alpha = 0.56f)),
                )
                Box(
                    modifier = Modifier
                        .offset(x = 31.dp, y = y - 2.5.dp)
                        .size(6.dp)
                        .clip(CircleShape)
                        .background(nowLineColor(dark)),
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
    val haptics = LocalHaptics.current
    val shape = RoundedCornerShape(9.dp)
    Box(
        modifier = modifier
            .clip(shape)
            .background(pal.bg, shape)
            .border(1.dp, pal.edge, shape)
            .clickablePressable(targetScale = CCMotion.SCHEDULE_PRESS_SCALE) {
                haptics.light()
                onClick()
            },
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
                        color = if (dark) Color(0xFF1A0B10) else Color.White,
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
    val haptics = LocalHaptics.current
    CCModal(
        title = if (isLab) "实验详情" else "课程详情",
        subtitle = null,
        onClose = onDismiss,
    ) { requestDismiss ->
        Surface(color = pal.bg, shape = RoundedCornerShape(CCRadius.Full)) {
            Text(
                text = (if (isLab) "实验课 · " else "") + "第 $week 周 · ${WEEKDAY_LABELS[sess.weekday - 1]}",
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
                color = pal.ink,
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
            )
        }
        Spacer(Modifier.height(8.dp))
        Text(sess.courseName, fontWeight = FontWeight.Bold, fontSize = 18.sp, color = ink)
        Spacer(Modifier.height(10.dp))
        Column(
            modifier = Modifier
                .weight(1f, fill = false)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            val detailRows = buildList {
                if (isLab && sess.labCourse.isNotBlank()) add("所属课程" to sess.labCourse)
                if (isLab && sess.labProject.isNotBlank()) add("实验项目" to sess.labProject)
                if (isLab && sess.labBatch.isNotBlank()) add("实验批次" to sess.labBatch)
                add("节次" to "第 ${sess.startPeriod}" + (if (sess.endPeriod > sess.startPeriod) "–${sess.endPeriod}" else "") + " 节")
                add("上课时间" to "${sess.startTime}–${sess.endTime}（学校作息 · ${bell.name} · ${bell.season}）")
                add((if (isLab) "指导教师" else "教师") to sess.teacher.ifBlank { "—" })
                add((if (isLab) "实验地点" else "教室") to sess.room.ifBlank { "—" })
                add("起止周" to sess.weeks.ifBlank { "—" })
                if (sess.note.isNotBlank()) add("备注" to sess.note)
            }
            val rowShape = RoundedCornerShape(14.dp)
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(rowShape)
                    .background(CCThemeColor.chip, rowShape)
                    .border(1.dp, CCThemeColor.hairline, rowShape),
            ) {
                detailRows.forEachIndexed { idx, (label, value) ->
                    DetailRow(label, value, ink, grey)
                    if (idx < detailRows.lastIndex) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(start = 12.dp)
                                .height(0.5.dp)
                                .background(CCThemeColor.hairline),
                        )
                    }
                }
            }
            if (conflicts.isNotEmpty()) {
                val warnShape = RoundedCornerShape(12.dp)
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(warnShape)
                        .background(CCThemeColor.chargingBg, warnShape)
                        .border(1.dp, CCThemeColor.chargingText.copy(alpha = 0.24f), warnShape)
                        .clickablePressable(targetScale = CCMotion.SCHEDULE_PRESS_SCALE) {
                            haptics.light()
                            onConflict()
                        }
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Icon(CCIcons.Warning, contentDescription = null, tint = CCThemeColor.chargingText, modifier = Modifier.size(16.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "同一时段还有 ${conflicts.size} 门课",
                                fontSize = 12.5.sp,
                                fontWeight = FontWeight.Bold,
                                color = CCThemeColor.chargingText,
                            )
                            Text(
                                text = conflicts.map { it.courseName }.joinToString("、"),
                                fontSize = 11.5.sp,
                                color = CCThemeColor.chargingText,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        Icon(CCIcons.Arrow, contentDescription = null, tint = CCThemeColor.chargingText, modifier = Modifier.size(13.dp))
                    }
                }
            }
        }
        Spacer(Modifier.height(14.dp))
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            if (sess.room.isNotBlank() && onLocateRoom != null) {
                CCSecondaryButton(
                    text = "在 3D 校园地图中定位楼栋",
                    leadingIcon = CCIcons.Pin,
                    onClick = {
                        haptics.light()
                        onLocateRoom()
                    },
                )
            }
            CCPrimaryButton(
                text = "知道了",
                onClick = {
                    haptics.light()
                    requestDismiss()
                },
            )
        }
    }
}

@Composable
private fun DetailRow(label: String, value: String, ink: Color, grey: Color) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 9.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Text(label, fontSize = 12.5.sp, color = grey, modifier = Modifier.width(64.dp))
        Text(
            value,
            fontSize = 12.5.sp,
            fontWeight = FontWeight.Medium,
            color = ink,
            modifier = Modifier.weight(1f),
        )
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
    val haptics = LocalHaptics.current
    CCModal(
        title = "课程冲突",
        subtitle = "请以教务系统最终安排为准",
        onClose = onDismiss,
    ) { requestDismiss ->
        Column(
            modifier = Modifier
                .weight(1f, fill = false)
                .verticalScroll(rememberScrollState()),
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
                val groupShape = RoundedCornerShape(14.dp)
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(groupShape)
                        .background(CCThemeColor.chip, groupShape)
                        .border(1.dp, CCThemeColor.hairline, groupShape),
                ) {
                    g.items.forEachIndexed { idx, item ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickablePressable(targetScale = CCMotion.SCHEDULE_PRESS_SCALE) {
                                    haptics.light()
                                    onPick(item.id)
                                }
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
        Spacer(Modifier.height(14.dp))
        CCPrimaryButton(
            text = "关闭",
            onClick = {
                haptics.light()
                requestDismiss()
            },
        )
    }
}
@Composable
fun ExamsTabContent(
    state: StudyUiState,
    onLogin: () -> Unit,
    onRefresh: () -> Unit,
) {
    val today = remember { LocalDate.now() }
    val dark = LocalIsDark.current
    val ink = if (dark) CCDarkColor.Ink else CCColor.Ink
    val grey = if (dark) CCDarkColor.Grey else CCColor.Grey

    var clock by remember { mutableStateOf(LocalTime.now()) }
    LaunchedEffect(Unit) {
        while (true) { delay(30_000L); clock = LocalTime.now() }
    }
    val sorted = remember(state.exams, clock) {
        state.exams.exams.mapNotNull { exam ->
            val days = BellSchedule.daysUntilExam(exam.date, today)
            if (days == 0 && BellSchedule.daysUntilExam(exam.date, exam.time, today, clock) == -1) null else exam to days
        }
            .sortedWith(
                compareBy(
                    { (_, d) -> d == null || d < 0 },
                    { (_, d) -> d ?: Int.MAX_VALUE },
                    { (exam, _) -> BellSchedule.examStartMinute(exam.time) ?: Int.MAX_VALUE },
                ),
            )
    }

    CCPullToRefresh(refreshing = state.eamsBusy, onRefresh = onRefresh, modifier = Modifier.fillMaxSize()) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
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
                        val haptics = LocalHaptics.current
                        CCSecondaryButton(
                            text = if (state.eamsAuthRequired) "登录教务系统" else "刷新考试安排",
                            fullWidth = false,
                            onClick = {
                                haptics.light()
                                if (state.eamsAuthRequired) onLogin() else onRefresh()
                            },
                        )
                    }
                }
            }
        } else {
            itemsIndexed(sorted, key = { index, (e, _) -> "$index|${e.batch}|${e.code}|${e.name}|${e.date}" }) { _, (exam, days) ->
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
                                text = listOf(BellSchedule.openAtLabel(exam.date), exam.time).filter(String::isNotBlank).joinToString(" · ")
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
                                days == null -> CCThemeColor.chip
                                days < 0 -> CCThemeColor.offlineBg
                                urgent -> CCThemeColor.examUrgentCountBg
                                else -> CCThemeColor.irisTint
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
                                        days < 0 -> CCThemeColor.offlineText
                                        urgent -> CCThemeColor.examUrgentTagFg
                                        else -> CCThemeColor.iris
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
    canLocateClassroom: (String) -> Boolean = { true },
) {
    val today = remember { LocalDate.now() }
    val dateChoices = remember(today) { ClassroomBrowser.buildDateChoices(today) }
    var dateChoice by remember { mutableIntStateOf(0) }
    val selectedDate = dateChoices.getOrElse(dateChoice) { dateChoices[0] }.date
    // C1：多选节次（至少保留一个、新增后升序；`Classrooms.tsx:194-203`）
    var selectedSlots by remember { mutableStateOf(listOf(ClassroomParser.getDefaultSlotIndex())) }
    var onlyLongFree by remember { mutableStateOf(false) }
    var pickerOpen by remember { mutableStateOf(false) }
    var selectedBuilding by remember(state.classroomMeta?.campus) {
        mutableStateOf(state.classroomMeta?.buildings?.firstOrNull().orEmpty())
    }
    var buildingApplied by remember(initialCampus, initialBuilding) { mutableStateOf(false) }
    val dark = LocalIsDark.current
    val reduced = LocalReducedMotion.current
    val haptics = LocalHaptics.current
    val ink = if (dark) CCDarkColor.Ink else CCColor.Ink
    val grey = if (dark) CCDarkColor.Grey else CCColor.Grey

    // C5：首页选中教学楼进入时优先匹配该楼栋，且只应用一次（`Classrooms.tsx:94-101/127-134`）
    LaunchedEffect(state.classroomMeta, initialCampus, initialBuilding) {
        val meta = state.classroomMeta ?: return@LaunchedEffect
        if (!buildingApplied) {
            val target = initialBuilding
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
    var lastHandledTick by remember { mutableIntStateOf(refreshTick) }
    LaunchedEffect(state.classroomMeta?.campus, selectedBuilding, selectedDate, refreshTick) {
        val campus = state.classroomMeta?.campus.orEmpty()
        if (campus.isBlank() || selectedBuilding.isBlank()) return@LaunchedEffect
        val force = refreshTick != lastHandledTick
        lastHandledTick = refreshTick
        if (force) {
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
    val showLoginGate = state.classroomAuthRequired

    CCPullToRefresh(
        refreshing = state.classroomBusy,
        onRefresh = {
            val campus = state.classroomMeta?.campus.orEmpty()
            if (campus.isBlank()) onLoadMeta(initialCampus)
            else if (selectedBuilding.isNotBlank()) onQuery(campus, selectedBuilding, selectedDate, true)
        },
        modifier = Modifier.fillMaxSize(),
    ) {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(horizontal = CCSpace.Side, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
        if (hasMeta && state.classroomError != null && !showLoginGate) {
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
                        CCPrimaryButton(
                            text = "去登录教务账号",
                            fullWidth = false,
                            onClick = {
                                haptics.light()
                                onLogin()
                            },
                        )
                    }
                }
            }
            return@LazyColumn
        }

        if (!hasMeta) {
            item {
                val error = state.classroomError
                if (error != null && !state.classroomBusy) {
                    AuthBannerCard(error, "重新加载") { onLoadMeta(initialCampus) }
                } else {
                    SolidCard(modifier = Modifier.fillMaxWidth()) {
                        Column(
                            Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            Text("正在加载教室字典…", fontSize = 13.sp, color = grey)
                            repeat(3) {
                                Box(Modifier.fillMaxWidth().height(36.dp).clip(RoundedCornerShape(10.dp))
                                    .background(CCThemeColor.chip))
                            }
                        }
                    }
                }
            }
            return@LazyColumn
        }
        val meta = state.classroomMeta ?: return@LazyColumn
        fun locator(room: ClassroomSlotItem): (() -> Unit)? {
            val open = onLocateBuilding ?: return null
            val label = "${meta.campus} ${room.building} ${room.classroom}".trim()
            return if (canLocateClassroom(label)) ({ open(label) }) else null
        }

        // ── 顶部两行控制条（`Classrooms.tsx:280-322`）────────────────────
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                // 楼栋触发条：楼栋 + 校区后缀 + 箭头
                val pickerShape = RoundedCornerShape(CCRadius.Full)
                val pickerChevron by animateFloatAsState(
                    targetValue = if (pickerOpen) 0f else 180f,
                    animationSpec = tween(CCMotion.duration(220, reduced), easing = CCMotion.SpringEasing),
                    label = "classroom-picker-chevron",
                )
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .clip(pickerShape)
                        .background(if (dark) CCDarkColor.Card else CCColor.Card, pickerShape)
                        .border(1.dp, CCThemeColor.hairline, pickerShape)
                        .clickablePressable(targetScale = CCMotion.BUTTON_PRESS_SCALE) {
                            haptics.light()
                            pickerOpen = true
                        }
                        .padding(horizontal = 13.dp, vertical = 10.dp),
                ) {
                    Row(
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
                        Icon(
                            CCIcons.ChevronUp,
                            contentDescription = null,
                            tint = grey,
                            modifier = Modifier
                                .size(12.dp)
                                .graphicsLayer { rotationZ = pickerChevron },
                        )
                    }
                }
                CCSegmented(
                    options = dateChoices.mapIndexed { idx, d -> idx to d.label },
                    selected = dateChoice,
                    onSelect = {
                        haptics.light()
                        dateChoice = it
                    },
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
                    val pillShape = RoundedCornerShape(CCRadius.Full)
                    val bg by animateColorAsState(
                        targetValue = if (active) CCThemeColor.iris else CCThemeColor.card,
                        animationSpec = tween(CCMotion.duration(150, reduced)),
                        label = "slot-pill-bg",
                    )
                    val fg by animateColorAsState(
                        targetValue = when {
                            active && dark -> CCDarkColor.BrandInk
                            active -> Color.White
                            else -> grey
                        },
                        animationSpec = tween(CCMotion.duration(150, reduced)),
                        label = "slot-pill-fg",
                    )
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .clip(pillShape)
                            .background(bg, pillShape)
                            .border(
                                1.dp,
                                if (active) CCThemeColor.iris else CCThemeColor.hairline,
                                pillShape,
                            )
                            .clickablePressable(targetScale = CCMotion.BUTTON_PRESS_SCALE) {
                                haptics.light()
                                selectedSlots = ClassroomBrowser.toggleSlot(selectedSlots, slot.index)
                            }
                            .padding(vertical = 8.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = slot.shortLabel,
                            fontSize = 12.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = fg,
                            maxLines = 1,
                        )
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
                val longShape = RoundedCornerShape(CCRadius.Full)
                val longBg by animateColorAsState(
                    targetValue = if (onlyLongFree) CCThemeColor.availableBg else CCThemeColor.card,
                    animationSpec = tween(CCMotion.duration(150, reduced)),
                    label = "long-free-bg",
                )
                val longFg by animateColorAsState(
                    targetValue = if (onlyLongFree) CCThemeColor.availableText else grey,
                    animationSpec = tween(CCMotion.duration(150, reduced)),
                    label = "long-free-fg",
                )
                Box(
                    modifier = Modifier
                        .clip(longShape)
                        .background(longBg, longShape)
                        .border(
                            1.dp,
                            if (onlyLongFree) CCThemeColor.availableText.copy(alpha = 0.35f) else CCThemeColor.hairline,
                            longShape,
                        )
                        .clickablePressable(targetScale = CCMotion.BUTTON_PRESS_SCALE) {
                            haptics.light()
                            onlyLongFree = !onlyLongFree
                        }
                        .padding(horizontal = 11.dp, vertical = 6.dp),
                ) {
                    Text(
                        text = if (onlyLongFree) "✓ 连空 2 节+" else "连空 2 节+",
                        fontSize = 11.8.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = longFg,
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
            item {
                val skelShape = RoundedCornerShape(22.dp)
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(skelShape)
                        .background(if (dark) CCDarkColor.Card else CCColor.Card, skelShape)
                        .border(1.dp, CCThemeColor.hairline, skelShape)
                        .padding(vertical = 8.dp),
                ) {
                    repeat(5) { idx ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 10.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                CCShimmerBox(modifier = Modifier.width(86.dp).height(15.dp))
                                CCShimmerBox(modifier = Modifier.width(128.dp).height(11.dp))
                            }
                            Column(
                                horizontalAlignment = Alignment.End,
                                verticalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                CCShimmerBox(
                                    modifier = Modifier.width(56.dp).height(18.dp),
                                    shape = RoundedCornerShape(CCRadius.Full),
                                )
                                CCShimmerBox(modifier = Modifier.width(78.dp).height(5.dp))
                            }
                        }
                        if (idx < 4) HairlineLine()
                    }
                }
            }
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
                                    onClick = locator(item.room),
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
                                    onClick = locator(item.room),
                                )
                                if (idx < browser.busyRooms.lastIndex) HairlineLine()
                            }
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
                onClearDay()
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
    onClick: (() -> Unit)?,
) {
    val dark = LocalIsDark.current
    val reduced = LocalReducedMotion.current
    val haptics = LocalHaptics.current
    val displayName = ClassroomParser.compactClassroomName(room.building, room.classroom)
        .ifBlank { room.classroom }
    val metaText = listOfNotNull(
        room.roomType.takeIf { it.isNotBlank() },
        room.seat.takeIf { it > 0 }?.let { "${it} 座" },
    ).joinToString(" · ")
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .then(if (onClick != null) Modifier.clickablePressable(targetScale = CCMotion.SCHEDULE_PRESS_SCALE) {
                haptics.light()
                onClick()
            } else Modifier)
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
                busyRow -> CCThemeColor.chip
                statusAll -> if (dark) Color(0x2B10B981) else Color(0x21059669)
                statusLong -> if (dark) Color(0x36059669) else Color(0x2E047857)
                else -> CCThemeColor.irisTint
            }
            val pillText = when {
                busyRow -> grey
                statusAll -> if (dark) Color(0xFF34D399) else Color(0xFF047857)
                statusLong -> if (dark) Color(0xFF6EE7B7) else Color(0xFF065F46)
                else -> CCThemeColor.iris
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
            // 5 格全天状态条：绿色=空闲，灰=占用，选中节次带微妙过渡动画
            Row(horizontalArrangement = Arrangement.spacedBy(3.5.dp), verticalAlignment = Alignment.CenterVertically) {
                ClassroomParser.SLOTS.forEach { slot ->
                    val free = room.freeSlots.getOrElse(slot.index) { false }
                    val selected = slot.index in selectedSlots
                    val barHeight by animateDpAsState(
                        targetValue = if (selected) 5.dp else 4.dp,
                        animationSpec = tween(CCMotion.duration(180, reduced)),
                        label = "slot-bar-h",
                    )
                    val barColor by animateColorAsState(
                        targetValue = if (free) Color(0xFF34D399) else Color(0x4794A3B8),
                        animationSpec = tween(CCMotion.duration(180, reduced)),
                        label = "slot-bar-c",
                    )
                    Box(
                        modifier = Modifier
                            .width(13.dp)
                            .height(barHeight)
                            .clip(RoundedCornerShape(CCRadius.Full))
                            .background(barColor)
                            .then(
                                if (selected) {
                                    Modifier.border(1.dp, CCThemeColor.iris.copy(alpha = 0.42f), RoundedCornerShape(CCRadius.Full))
                                } else Modifier
                            ),
                    )
                }
            }
        }
        if (onClick != null) {
            Spacer(Modifier.width(8.dp))
            Icon(CCIcons.Arrow, contentDescription = null, tint = grey.copy(alpha = 0.55f), modifier = Modifier.size(15.dp))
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
    val reduced = LocalReducedMotion.current
    val haptics = LocalHaptics.current
    val ink = if (dark) CCDarkColor.Ink else CCColor.Ink
    val grey = if (dark) CCDarkColor.Grey else CCColor.Grey
    CCModal(
        title = "选择教学楼",
        onClose = onDismiss,
    ) { requestDismiss ->
        if (meta.campuses.size > 1) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                meta.campuses.forEach { c ->
                    val active = c == selectedCampus
                    val pillShape = RoundedCornerShape(CCRadius.Full)
                    val bg by animateColorAsState(
                        targetValue = if (active) CCThemeColor.iris else CCThemeColor.chip,
                        animationSpec = tween(CCMotion.duration(150, reduced)),
                        label = "picker-campus-bg",
                    )
                    val fg by animateColorAsState(
                        targetValue = when {
                            active && dark -> CCDarkColor.BrandInk
                            active -> Color.White
                            else -> grey
                        },
                        animationSpec = tween(CCMotion.duration(150, reduced)),
                        label = "picker-campus-fg",
                    )
                    Box(
                        modifier = Modifier
                            .clip(pillShape)
                            .background(bg, pillShape)
                            .clickablePressable(targetScale = CCMotion.BUTTON_PRESS_SCALE) {
                                if (!active) {
                                    haptics.light()
                                    onPickCampus(c)
                                }
                            }
                            .padding(horizontal = 15.dp, vertical = 8.dp),
                    ) {
                        Text(
                            text = c,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = fg,
                        )
                    }
                }
            }
            Spacer(Modifier.height(12.dp))
        }
        Column(
            modifier = Modifier
                .weight(1f, fill = false)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            meta.buildings.chunked(2).forEach { rowBuildings ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    rowBuildings.forEach { b ->
                        val active = b == selectedBuilding
                        val tileShape = RoundedCornerShape(14.dp)
                        val tileBg by animateColorAsState(
                            targetValue = if (active) CCThemeColor.irisTint else CCThemeColor.chip,
                            animationSpec = tween(CCMotion.duration(150, reduced)),
                            label = "picker-bld-bg",
                        )
                        val tileBorder by animateColorAsState(
                            targetValue = if (active) CCThemeColor.iris else CCThemeColor.hairline,
                            animationSpec = tween(CCMotion.duration(150, reduced)),
                            label = "picker-bld-border",
                        )
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 42.dp)
                                .clip(tileShape)
                                .background(tileBg, tileShape)
                                .border(1.dp, tileBorder, tileShape)
                                .clickablePressable(targetScale = CCMotion.BUTTON_PRESS_SCALE) {
                                    haptics.light()
                                    onPickBuilding(b)
                                    requestDismiss()
                                }
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            contentAlignment = Alignment.CenterStart,
                        ) {
                            Text(
                                text = b,
                                fontSize = 14.sp,
                                fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
                                color = if (active) CCThemeColor.iris else ink,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                    if (rowBuildings.size == 1) {
                        Spacer(Modifier.weight(1f))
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
    canLocateClassroom: (String) -> Boolean = { true },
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
        canLocateClassroom = canLocateClassroom,
    )
}

@Composable
private fun ChaoxingTabContent(
    state: StudyUiState,
    prefs: AppPrefs,
    userPrefs: UserPreferences,
    cookieJar: CampusCookieJar,
    settingsOpen: Boolean,
    onSettingsOpenChange: (Boolean) -> Unit,
    onLogin: () -> Unit,
    onRefresh: () -> Unit,
    onViewChange: (DashSection, DashTodoFilter) -> Unit,
    repository: StudyRepository,
    demo: Boolean = false,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var webRequest by remember { mutableStateOf<ChaoxingWebPayload?>(null) }
    var demoDone by remember { mutableStateOf(emptyMap<String, Long>()) }

    DashboardPanel(
        state = state,
        userPrefs = if (demo) {
            userPrefs.copy(chaoxingDownloadHistory = emptyList(), manualDoneTodos = demoDone)
        } else {
            userPrefs
        },
        loading = state.chaoxingBusy,
        settingsOpen = settingsOpen,
        onSettingsOpenChange = onSettingsOpenChange,
        onLogin = onLogin,
        onRefresh = onRefresh,
        onViewChange = onViewChange,
        onOpenItem = { url, title, downloadSubDir ->
            // D3 + 考试安全模式拦截（`App.tsx:1916-1929`）
            when {
                demo -> android.widget.Toast.makeText(context, "演示模式示例条目，登录学习通后可直接打开原任务页", android.widget.Toast.LENGTH_SHORT).show()
                url.isBlank() -> Unit
                userPrefs.chaoxingExamSafeMode -> {
                    android.widget.Toast.makeText(
                        context,
                        "考试安全模式已开启，请先关闭或点击右上角打开学习通 App",
                        android.widget.Toast.LENGTH_SHORT,
                    ).show()
                }
                else -> {
                    webRequest = ChaoxingWebPayload(url, title.ifBlank { "学习通任务" }, downloadSubDir)
                }
            }
        },
        onLaunchApp = { launchChaoxingApp(context) },
        onToggleExamSafeMode = safeMode@{ enabled ->
            if (demo) return@safeMode
            scope.launch {
                repository.setExamSafeMode(enabled)
                android.widget.Toast.makeText(
                    context,
                    if (enabled) "已开启考试安全模式，学习通同步与无感续登已暂停" else "已关闭考试安全模式，恢复学习通同步",
                    android.widget.Toast.LENGTH_SHORT,
                ).show()
            }
        },
        onToggleManualDone = { key ->
            if (demo) {
                demoDone = if (key in demoDone) demoDone - key else demoDone + (key to System.currentTimeMillis())
            } else {
                scope.launch { prefs.toggleManualDoneTodo(key) }
            }
        },
        onRemoveManualDone = { key ->
            if (demo) demoDone = demoDone - key
            else scope.launch { prefs.removeManualDoneTodo(key) }
        },
        onSettingsChanged = settings@{ next ->
            if (demo) return@settings
            scope.launch {
                prefs.setIgnoredChaoxingCourses(next.ignoredCourses)
                prefs.setChaoxingAutoLoadActivities(next.autoLoadActivities)
                prefs.setChaoxingAutoLoadProgress(next.autoLoadProgress)
                prefs.setChaoxingHideNonTaskActivities(next.hideNonTaskActivities)
            }
        },
        onRemoveDownload = { id -> scope.launch { repository.removeChaoxingDownloadRecord(id) } },
        onClearDownloads = { scope.launch { repository.clearChaoxingDownloadHistory() } },
        onOpenDownload = { record ->
            val opened = runCatching {
                val intent = Intent(Intent.ACTION_VIEW).apply {
                    setDataAndType(Uri.parse(record.uri), record.mimeType.ifBlank { "*/*" })
                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                // SchoolBrowserPlugin.openDownloadedFile：系统中转选择器打开已下载资料。
                context.startActivity(Intent.createChooser(intent, "选择应用打开资料"))
            }.isSuccess
            if (!opened) {
                android.widget.Toast.makeText(context, "未找到可打开该文件的应用", android.widget.Toast.LENGTH_SHORT).show()
            }
        },
        onLogout = { if (!demo) scope.launch { repository.logoutChaoxing() } },
        onLoadCourses = { if (!demo) scope.launch { repository.loadChaoxingCourses() } },
        onLoadActivities = { force -> if (!demo) scope.launch { repository.refreshChaoxingActivities(force) } },
        onLoadProgress = { force -> if (!demo) scope.launch { repository.refreshChaoxingProgress(force) } },
    )

    webRequest?.let { payload ->
        ChaoxingWebViewDialog(
            url = payload.url,
            title = payload.title,
            downloadSubDir = payload.downloadSubDir,
            cookieJar = cookieJar,
            onDismiss = { webRequest = null },
            onDownloadSaved = { record ->
                scope.launch { repository.addChaoxingDownloadRecord(record) }
            },
        )
    }
}

private data class ChaoxingWebPayload(
    val url: String,
    val title: String,
    val downloadSubDir: String?,
)

/** 打开学习通 App（`App.tsx:1931-1936` 的 `launchApp('com.chaoxing.mobile')`）。 */
private fun launchChaoxingApp(context: android.content.Context) {
    val intent = context.packageManager.getLaunchIntentForPackage("com.chaoxing.mobile")
    if (intent == null) {
        android.widget.Toast.makeText(context, "未检测到「学习通」App，请先安装后再试", android.widget.Toast.LENGTH_SHORT).show()
    } else {
        runCatching { context.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
    }
}

@Composable
private fun AuthBannerCard(
    message: String,
    buttonLabel: String,
    onAction: () -> Unit,
) {
    Surface(
        color = CCThemeColor.chargingBg,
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
                color = CCThemeColor.chargingText,
                fontSize = 13.sp,
                modifier = Modifier.weight(1f),
            )
            TextButton(onClick = onAction) { Text(buttonLabel) }
        }
    }
}

/**
 * 课表日视图横滑判别（对齐 `Schedule.tsx`：超过位移阈值且横向主导 `|dx| >= 1.5 * |dy|` 才切天）。
 */
internal fun resolveDaySwipeDelta(dx: Float, dy: Float, thresholdPx: Float): Int {
    if (abs(dx) < thresholdPx) return 0
    if (abs(dx) < abs(dy) * 1.5f) return 0
    return if (dx < 0f) 1 else -1
}
