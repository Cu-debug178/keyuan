package cn.edu.haust.campusassistant.feature.study

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import cn.edu.haust.campusassistant.core.datastore.ChaoxingDownloadRecord
import cn.edu.haust.campusassistant.core.datastore.ChaoxingSettings
import cn.edu.haust.campusassistant.core.datastore.UserPreferences
import cn.edu.haust.campusassistant.core.design.component.CCDialog
import cn.edu.haust.campusassistant.core.design.component.CCModal
import cn.edu.haust.campusassistant.core.design.component.CCPrimaryButton
import cn.edu.haust.campusassistant.core.design.component.CCPullToRefresh
import cn.edu.haust.campusassistant.core.design.component.CCSecondaryButton
import cn.edu.haust.campusassistant.core.design.component.CCSegmentSize
import cn.edu.haust.campusassistant.core.design.component.CCSegmented
import cn.edu.haust.campusassistant.core.design.component.CCSwitch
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
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.roundToInt

/* ==========================================================================
 *  学习 Dashboard —— 1:1 迁移 `pages/Dashboard.tsx`（1684 行）
 *
 *  结构（与参考端逐段对应）：
 *    banner（单槽位，按优先级短路）
 *    → 未登录连接卡 / [hero → 三段切换 → 待办·资料·进度 → footer]
 *    → 撤销 Toast（固定在底部，4.2s）+ 普通提示 Toast
 * ========================================================================== */

enum class DashSection { TODO, MATERIALS, PROGRESS }

enum class DashTodoFilter { ALL, WORK, EXAM, ACTIVITY }

internal fun StudyUiState.canLoadChaoxing(examSafeMode: Boolean): Boolean =
    (chaoxing.loggedIn || chaoxing.fetchedAt > 0L) &&
        !chaoxing.authRequired && !chaoxingAuthRequired && !examSafeMode

internal fun StudyUiState.chaoxingRefreshing(): Boolean =
    chaoxingBusy || chaoxingActivitiesBusy || chaoxingProgressBusy || chaoxingCoursesLoading

/** 待办聚合（D8）：作业 + 考试（`buildTodos`）+ 进行中课堂活动，按剩余分钟升序。 */
fun dashboardAllTodos(
    state: StudyUiState,
    prefs: UserPreferences,
    now: Long = System.currentTimeMillis(),
): List<ChaoxingTodo> {
    val ignored = prefs.ignoredChaoxingCourses
    val namesById = dashboardCourseNames(state, dashboardCourses(state))
    val works = ChaoxingParser.filterWorksByIgnoredCourses(
        state.chaoxing.works.map { it.copy(course = ChaoxingRules.completeCourseName(it.course, it.courseId, namesById)) },
        ignored,
    )
    val exams = ChaoxingParser.filterExamsByIgnoredCourses(
        state.chaoxing.exams.map { it.copy(course = ChaoxingRules.completeCourseName(it.course, it.courseId, namesById)) },
        ignored,
    )
    val activities = ChaoxingParser.filterActivitiesByIgnoredCourses(
        state.chaoxingActivities?.activities.orEmpty().map {
            it.copy(courseName = ChaoxingRules.completeCourseName(it.courseName, it.courseId, namesById))
        },
        ignored,
    )
    val hideNonTask = prefs.chaoxingHideNonTaskActivities
    val todos = ChaoxingParser.buildTodos(works, exams, now = now).toMutableList()
    for (item in activities) {
        if (item.ongoing && hideNonTask && ChaoxingParser.isNonTaskActivity(item)) continue
        ChaoxingRules.activityToTodo(item, now)?.let { todos += it }
    }
    return todos.sortedBy { it.minutesLeft ?: Int.MAX_VALUE }
}

/** 合并活动/进度/补拉/总览四处的课程表（`Dashboard.tsx:471-477`）。 */
fun dashboardCourses(state: StudyUiState): List<ChaoxingCourse> {
    val map = LinkedHashMap<String, ChaoxingCourse>()
    val all = buildList {
        addAll(state.chaoxingActivities?.courses.orEmpty())
        addAll(state.chaoxingProgress?.courses.orEmpty())
        addAll(state.chaoxingExtraCourses)
        addAll(state.chaoxing.courses)
    }
    for (c in all) {
        if (c.courseId.isBlank() || c.clazzId.isBlank()) continue
        map.putIfAbsent("${c.courseId}:${c.clazzId}", c)
    }
    return map.values.toList()
}

private fun dashboardCourseNames(state: StudyUiState, courses: List<ChaoxingCourse>): Map<String, String> =
    buildMap {
        fun addName(id: String, name: String) {
            val trimmed = name.trim()
            if (id.isNotBlank() && trimmed.isNotBlank() && !trimmed.endsWith("...") && !trimmed.endsWith("…")) {
                put(id, trimmed)
            }
        }
        state.chaoxing.works.forEach { addName(it.courseId, it.course) }
        state.chaoxing.exams.forEach { addName(it.courseId, it.course) }
        courses.forEach { addName(it.courseId, it.fullCourseName.ifBlank { it.courseName }) }
    }

/** 页头副标题（D10，`Dashboard.tsx:671-679`）。 */
fun chaoxingSubtitle(state: StudyUiState, prefs: UserPreferences, now: Long = System.currentTimeMillis()): String {
    val dash = state.chaoxing
    val loggedIn = dash.loggedIn || dash.fetchedAt > 0L || dash.works.isNotEmpty() || dash.exams.isNotEmpty() || dash.stale
    if (!loggedIn) return "连接学习通后自动汇总待办作业与考试"
    val count = dashboardAllTodos(state, prefs, now).count { it.key !in prefs.manualDoneTodos }
    return "$count 项待办"
}

private fun cBrand(dark: Boolean): Color = if (dark) CCDarkColor.Iris else CCColor.Iris
private fun cInk(dark: Boolean): Color = if (dark) CCDarkColor.Ink else CCColor.Ink
private fun cGrey(dark: Boolean): Color = if (dark) CCDarkColor.Grey else CCColor.Grey
private fun cRaised(dark: Boolean): Color = if (dark) CCDarkColor.Chip else CCColor.Chip
private fun cLine(dark: Boolean): Color = if (dark) CCDarkColor.Hairline else CCColor.Hairline
private fun cCard(dark: Boolean): Color = if (dark) CCDarkColor.Card else CCColor.Card
private fun cDanger(dark: Boolean): Color = if (dark) CCDarkColor.HueRose else CCColor.HueRose
private fun cPolit(dark: Boolean): Color = if (dark) CCDarkColor.CatPolit else CCColor.CatPolit
private fun cSport(dark: Boolean): Color = if (dark) CCDarkColor.CatSport else CCColor.CatSport
private fun cMech(dark: Boolean): Color = if (dark) CCDarkColor.CatMech else CCColor.CatMech

private fun csOf(prefs: UserPreferences, ignored: Set<String> = prefs.ignoredChaoxingCourses): ChaoxingSettings =
    ChaoxingSettings(
        ignoredCourses = ignored,
        autoLoadActivities = prefs.chaoxingAutoLoadActivities,
        autoLoadProgress = prefs.chaoxingAutoLoadProgress,
        hideNonTaskActivities = prefs.chaoxingHideNonTaskActivities,
    )

@Composable
fun DashboardPanel(
    state: StudyUiState,
    userPrefs: UserPreferences,
    loading: Boolean,
    settingsOpen: Boolean,
    onSettingsOpenChange: (Boolean) -> Unit,
    onLogin: () -> Unit,
    onRefresh: () -> Unit,
    onOpenItem: (url: String, title: String, downloadSubDir: String?) -> Unit,
    onLaunchApp: () -> Unit,
    onToggleExamSafeMode: (Boolean) -> Unit,
    onToggleManualDone: (String) -> Unit,
    onRemoveManualDone: (String) -> Unit,
    onSettingsChanged: (ChaoxingSettings) -> Unit,
    onRemoveDownload: (String) -> Unit,
    onClearDownloads: () -> Unit,
    onOpenDownload: (ChaoxingDownloadRecord) -> Unit,
    onLogout: () -> Unit,
    onLoadCourses: () -> Unit = {},
    onViewChange: (DashSection, DashTodoFilter) -> Unit = { _, _ -> },
    onLoadActivities: (Boolean) -> Unit = {},
    onLoadProgress: (Boolean) -> Unit = {},
    /** 仅调试预览用：直接落到指定视图（正式路径不传）。 */
    initialSection: DashSection = DashSection.TODO,
    initialTodoFilter: DashTodoFilter = DashTodoFilter.ALL,
    initialUndoToast: Pair<String, String>? = null,
) {
    val dark = LocalIsDark.current
    val reduced = LocalReducedMotion.current
    val haptics = LocalHaptics.current
    val dash = state.chaoxing
    val loggedIn = dash.loggedIn || dash.fetchedAt > 0L
    val hasCachedData = dash.works.isNotEmpty() || dash.exams.isNotEmpty() || dash.stale
    val ignored = userPrefs.ignoredChaoxingCourses
    val downloadHistory = userPrefs.chaoxingDownloadHistory
    val autoLoadActivities = userPrefs.chaoxingAutoLoadActivities
    val autoLoadProgress = userPrefs.chaoxingAutoLoadProgress
    val hideNonTask = userPrefs.chaoxingHideNonTaskActivities
    val examSafeMode = userPrefs.chaoxingExamSafeMode
    val canLoad = state.canLoadChaoxing(examSafeMode)
    val refreshing = loading || state.chaoxingRefreshing()

    var section by remember { mutableStateOf(initialSection) }
    var todoFilter by remember { mutableStateOf(initialTodoFilter) }
    var foldOpen by remember { mutableStateOf(if (initialSection == DashSection.PROGRESS) setOf("progressDone") else setOf<String>()) }
    var materialQuery by remember { mutableStateOf("") }
    var undoToast by remember { mutableStateOf(initialUndoToast) }
    var noticeToast by remember { mutableStateOf<String?>(null) }
    var swipedKey by remember { mutableStateOf<String?>(null) }
    var confirmIgnoreKey by remember { mutableStateOf<String?>(null) }
    val listState = rememberLazyListState()
    val progressBounds = remember { mutableMapOf<String, Rect>() }
    var listCoordinates: LayoutCoordinates? by remember { mutableStateOf(null) }

    fun closeProgressCard() {
        swipedKey = null
        confirmIgnoreKey = null
    }

    LaunchedEffect(listState.isScrollInProgress) {
        if (listState.isScrollInProgress) closeProgressCard()
    }

    val now = System.currentTimeMillis()
    val minuteBucket = now / 60_000
    val allTodos = remember(
        state.chaoxing, state.chaoxingActivities, state.chaoxingProgress, state.chaoxingExtraCourses,
        ignored, hideNonTask, minuteBucket,
    ) {
        dashboardAllTodos(state, userPrefs, now)
    }
    val todos = allTodos.filter { it.key !in userPrefs.manualDoneTodos }
    val manualDoneTodos = allTodos.filter { it.key in userPrefs.manualDoneTodos }
    val courses = remember(state.chaoxing, state.chaoxingActivities, state.chaoxingProgress, state.chaoxingExtraCourses) {
        dashboardCourses(state)
    }
    val namesById = remember(state.chaoxing, courses) { dashboardCourseNames(state, courses) }
    fun courseNameOf(course: String, courseId: String): String =
        ChaoxingRules.completeCourseName(course, courseId, namesById)

    val filteredActivities = ChaoxingParser.filterActivitiesByIgnoredCourses(
        state.chaoxingActivities?.activities.orEmpty().map {
            it.copy(courseName = courseNameOf(it.courseName, it.courseId))
        },
        ignored,
    )
    val ongoingActivities = filteredActivities.filter {
        it.ongoing && ChaoxingParser.activityKey(it) !in userPrefs.manualDoneTodos
    }
    val manualDoneActivities = filteredActivities.filter {
        it.ongoing && ChaoxingParser.activityKey(it) in userPrefs.manualDoneTodos
    }
    val endedActivities = filteredActivities.filter { !it.ongoing }
    // 「活动」tab 展示全部进行中活动（含签到/通知），与参考端一致；
    // 隐藏只作用于「待办」聚合（dashboardAllTodos）。
    val visibleActivities = ongoingActivities
    val hiddenNonTaskCount = if (hideNonTask) {
        ongoingActivities.count { ChaoxingParser.isNonTaskActivity(it) }
    } else {
        0
    }

    val works = ChaoxingParser.filterWorksByIgnoredCourses(
        state.chaoxing.works.map { w -> w.copy(course = courseNameOf(w.course, w.courseId)) },
        ignored,
    )
    val exams = ChaoxingParser.filterExamsByIgnoredCourses(
        state.chaoxing.exams.map { e -> e.copy(course = courseNameOf(e.course, e.courseId)) },
        ignored,
    )
    val activeExams = exams.filter {
        !it.finished && !ChaoxingRules.isExamExpired(it, now) && ChaoxingParser.examKey(it) !in userPrefs.manualDoneTodos
    }
    val inProgressExams = activeExams.filter { ChaoxingRules.isExamInProgress(it, now) }
    val manualDoneExams = exams.filter {
        !it.finished && !ChaoxingRules.isExamExpired(it, now) && ChaoxingParser.examKey(it) in userPrefs.manualDoneTodos
    }
    val doneExams = exams.filter { it.finished || ChaoxingRules.isExamExpired(it, now) }
    val manualDoneWorks = works.filter {
        it.uncommitted && !ChaoxingParser.isWorkExpired(it) && ChaoxingParser.workKey(it) in userPrefs.manualDoneTodos
    }
    val expiredWorks = works.filter { it.uncommitted && ChaoxingParser.isWorkExpired(it) }
    val doneWorks = works.filter { !it.uncommitted }

    // 资料视图：课程分组（`Dashboard.tsx:478-492`）
    val materialCourses = ChaoxingParser.filterCoursesByIgnoredCourses(courses, ignored)
    val trimmedQuery = materialQuery.trim().lowercase()
    val filteredMaterialCourses = if (trimmedQuery.isEmpty()) {
        materialCourses
    } else {
        materialCourses.filter {
            it.courseName.lowercase().contains(trimmedQuery) ||
                it.teacherName.lowercase().contains(trimmedQuery)
        }
    }
    val timetableNames = state.courses.courses.map { it.name }
    val currentTermCourses = if (timetableNames.isNotEmpty()) {
        filteredMaterialCourses.filter { ChaoxingParser.matchCourseToTimetable(it.courseName, timetableNames) }
    } else {
        emptyList()
    }
    val otherMaterialCourses = if (timetableNames.isNotEmpty() && currentTermCourses.isNotEmpty()) {
        filteredMaterialCourses.filterNot { ChaoxingParser.matchCourseToTimetable(it.courseName, timetableNames) }
    } else {
        filteredMaterialCourses
    }

    // 进度视图（`Dashboard.tsx:503-508`）
    val progressResult = state.chaoxingProgress
    val progress = ChaoxingParser.filterProgressByIgnoredCourses(progressResult?.progress.orEmpty(), ignored)
    val inProgressCourses = progress
        .filter { it.totalTasks > 0 && it.completedTasks < it.totalTasks }
        .sortedWith(compareBy({ it.percent ?: 0 }, { -(it.totalTasks - it.completedTasks) }))
    val noTaskCourses = progress.filter { it.totalTasks == 0 }
    val completedCourses = progress.filter { it.totalTasks > 0 && it.completedTasks >= it.totalTasks }

    val todoWorkCount = todos.count { it.kind == "work" }
    val todoExamCount = todos.count { it.kind == "exam" }
    val visibleTodos = when (todoFilter) {
        DashTodoFilter.ALL -> todos
        DashTodoFilter.WORK -> todos.filter { it.kind == "work" }
        DashTodoFilter.EXAM -> todos.filter { it.kind == "exam" }
        DashTodoFilter.ACTIVITY -> emptyList()
    }
    val urgentTodos = visibleTodos.filter { it.urgent }
    val normalTodos = visibleTodos.filter { !it.urgent }
    val hero = todos.firstOrNull()
    val heroCountdown = hero?.let { ChaoxingRules.formatCountdown(it.minutesLeft, it.timeText, now) }
    val updating = refreshing
    val incomplete = dash.error != null || dash.authRequired ||
        (autoLoadActivities && state.chaoxingActivities?.error != null)

    // 设置页「按课程忽略」候选（`Dashboard.tsx:509-512`）
    val discovered = remember(ignored, works, exams, courses) {
        val map = LinkedHashMap<String, String>()
        val raw = buildList {
            addAll(ignored)
            addAll(works.map { it.course })
            addAll(exams.map { it.course })
            addAll(courses.map { it.courseName })
        }
        for (name in raw) {
            val trimmed = name.trim()
            if (trimmed.isEmpty()) continue
            val key = ChaoxingParser.normalizeCourseName(trimmed)
            if (key.isEmpty()) continue
            map.putIfAbsent(key, trimmed)
        }
        map.values.toList()
    }

    fun toggleFold(key: String) {
        foldOpen = if (key in foldOpen) foldOpen - key else foldOpen + key
    }

    val wantActivities = autoLoadActivities || (section == DashSection.TODO && todoFilter == DashTodoFilter.ACTIVITY)
    val wantProgress = autoLoadProgress || section == DashSection.PROGRESS
    LaunchedEffect(canLoad, wantActivities) {
        if (canLoad && wantActivities) onLoadActivities(false)
    }
    LaunchedEffect(canLoad, wantProgress) {
        if (canLoad && wantProgress) onLoadProgress(false)
    }
    LaunchedEffect(canLoad, section, courses.isEmpty()) {
        if (canLoad && section == DashSection.MATERIALS && courses.isEmpty()) onLoadCourses()
    }
    LaunchedEffect(section, todoFilter) {
        swipedKey = null
        confirmIgnoreKey = null
        onViewChange(section, todoFilter)
    }
    LaunchedEffect(undoToast) {
        if (undoToast != null) {
            delay(4200)
            undoToast = null
        }
    }
    LaunchedEffect(noticeToast) {
        if (noticeToast != null) {
            delay(2400)
            noticeToast = null
        }
    }
    LaunchedEffect(settingsOpen) {
        if (settingsOpen) {
            swipedKey = null
            confirmIgnoreKey = null
        }
    }

    var previousIgnored by remember { mutableStateOf(ignored) }
    LaunchedEffect(ignored) {
        if (previousIgnored == ignored) return@LaunchedEffect
        val normalized = ignored.map(ChaoxingParser::normalizeCourseName).toSet()
        val unignored = previousIgnored.any { ChaoxingParser.normalizeCourseName(it) !in normalized }
        previousIgnored = ignored
        if (!canLoad || !unignored) return@LaunchedEffect
        if (wantActivities) onLoadActivities(false)
        if (wantProgress) onLoadProgress(false)
    }

    fun removeManualDone(key: String) {
        if (undoToast?.first == key) undoToast = null
        onRemoveManualDone(key)
    }

    val banner = dashboardBanner(
        state = state,
        loggedIn = loggedIn,
        hasCachedData = hasCachedData,
        loading = loading,
        examSafeMode = examSafeMode,
        inProgressCount = inProgressExams.size,
        dark = LocalIsDark.current,
    )

    Box(Modifier.fillMaxSize()) {
        CCPullToRefresh(
            refreshing = refreshing,
            onRefresh = onRefresh,
            modifier = Modifier.fillMaxSize(),
        ) {
            LazyColumn(
                state = listState,
                modifier = Modifier
                    .fillMaxSize()
                    .onGloballyPositioned { listCoordinates = it }
                    .pointerInput(Unit) {
                        awaitEachGesture {
                            val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Final)
                            val bounds = swipedKey?.let(progressBounds::get)
                            val coordinates = listCoordinates
                            if (bounds != null && coordinates?.isAttached == true &&
                                !bounds.contains(coordinates.localToRoot(down.position))
                            ) {
                                closeProgressCard()
                            }
                        }
                    },
                contentPadding = PaddingValues(start = CCSpace.Side, end = CCSpace.Side, top = 14.dp, bottom = 30.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
            if (banner != null) {
                item(key = "banner") {
                    BannerRow(
                        text = banner.text,
                        bg = banner.bg,
                        border = banner.border,
                        actionLabel = banner.actionLabel,
                        actionColor = banner.actionColor,
                        showDot = banner.showDot,
                        onAction = when (banner.action) {
                            BannerAction.TOGGLE_SAFE_OFF -> { { onToggleExamSafeMode(false) } }
                            BannerAction.TOGGLE_SAFE_ON -> { { onToggleExamSafeMode(true) } }
                            BannerAction.LOGIN -> onLogin
                            BannerAction.REFRESH -> if (refreshing) null else onRefresh
                            BannerAction.NONE -> null
                        },
                    )
                }
            }

            if (!loggedIn && !hasCachedData) {
                item(key = "connect") {
                    DashConnectCard(loading = loading, onLogin = onLogin, onLaunchApp = onLaunchApp)
                }
            } else {
                item(key = "hero") {
                    DashHero(
                        hero = hero,
                        heroCountdown = heroCountdown,
                        todoCount = todos.size,
                        updating = updating,
                        incomplete = incomplete,
                        courseName = hero?.let { courseNameOf(it.course, "") }.orEmpty(),
                        onClick = {
                            swipedKey = null
                            confirmIgnoreKey = null
                            hero?.let { onOpenItem(it.url, it.title, null) }
                        },
                    )
                }

                item(key = "segmented") {
                    CCSegmented(
                        options = listOf(
                            DashSection.TODO to if (todos.isNotEmpty()) "待办 ${todos.size}" else "待办",
                            DashSection.MATERIALS to if (downloadHistory.isNotEmpty()) "资料 · ${downloadHistory.size}" else "资料",
                            DashSection.PROGRESS to "进度",
                        ),
                        selected = section,
                        onSelect = {
                            swipedKey = null
                            confirmIgnoreKey = null
                            section = it
                        },
                        size = CCSegmentSize.Lg,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }

                when (section) {
                    DashSection.PROGRESS -> {
                        item(key = "prog-hint") {
                            DashProgressHint(
                                ignoredCount = ignored.size,
                                onManageIgnored = { onSettingsOpenChange(true) },
                            )
                        }
                        val courseLoading = state.chaoxingProgressBusy ||
                            (progressResult == null && loggedIn && autoLoadProgress && !examSafeMode)
                        if (courseLoading) {
                            item(key = "prog-sync") {
                                DashSyncBanner(
                                    if (progressResult != null) "正在后台更新课程进度…（先展示上次缓存）" else "正在后台更新课程进度…",
                                )
                            }
                        }
                        val authRequired = progressResult?.authRequired == true
                        val courseError = progressResult?.error
                        if (!courseLoading && (authRequired || courseError != null)) {
                            item(key = "prog-banner") {
                                BannerRow(
                                    text = when {
                                        authRequired -> "学习通登录已过期，请重新登录"
                                        courseError == "parse" -> "课程数据解析失败，请稍后重试"
                                        else -> "课程数据请求失败，请检查网络"
                                    },
                                    bg = CCThemeColor.irisTint,
                                    border = CCThemeColor.iris.copy(alpha = 0.26f),
                                    actionLabel = if (authRequired) "重新登录" else null,
                                    onAction = if (authRequired) onLogin else null,
                                )
                            }
                        }
                        val cards = inProgressCourses + noTaskCourses
                        if (cards.isNotEmpty()) {
                            item(key = "prog-grid") {
                                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                    cards.forEach { item ->
                                        val key = "${item.courseId}:${item.clazzId}"
                                        SwipeProgressCard(
                                            item = item,
                                            isOpen = swipedKey == key,
                                            confirming = confirmIgnoreKey == key,
                                            onPositioned = { progressBounds[key] = it },
                                            onDragStart = { if (swipedKey != key) closeProgressCard() },
                                            onOpen = {
                                                swipedKey = key
                                                confirmIgnoreKey = null
                                            },
                                            onClose = ::closeProgressCard,
                                            onIgnore = {
                                                if (confirmIgnoreKey != key) {
                                                    confirmIgnoreKey = key
                                                } else {
                                                    onSettingsChanged(csOf(userPrefs, ignored + item.courseName))
                                                    closeProgressCard()
                                                }
                                            },
                                            onVisit = { onOpenItem(item.url, item.courseName, null) },
                                        )
                                    }
                                }
                            }
                        }
                        if (completedCourses.isNotEmpty()) {
                            item(key = "prog-done") {
                                DashFold(
                                    label = "已完成 ${completedCourses.size} 门",
                                    open = "progressDone" in foldOpen,
                                    onToggle = { toggleFold("progressDone") },
                                ) {
                                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                        completedCourses.forEach { item ->
                                            val key = "${item.courseId}:${item.clazzId}"
                                            SwipeProgressCard(
                                                item = item,
                                                isOpen = swipedKey == key,
                                                confirming = confirmIgnoreKey == key,
                                                onPositioned = { progressBounds[key] = it },
                                                onDragStart = { if (swipedKey != key) closeProgressCard() },
                                                onOpen = {
                                                swipedKey = key
                                                confirmIgnoreKey = null
                                            },
                                                onClose = ::closeProgressCard,
                                                onIgnore = {
                                                    if (confirmIgnoreKey != key) {
                                                        confirmIgnoreKey = key
                                                    } else {
                                                        onSettingsChanged(csOf(userPrefs, ignored + item.courseName))
                                                        closeProgressCard()
                                                    }
                                                },
                                                onVisit = { onOpenItem(item.url, item.courseName, null) },
                                            )
                                        }
                                    }
                                }
                            }
                        }
                        if (!courseLoading && !authRequired && courseError == null &&
                            progressResult != null && progress.isEmpty()
                        ) {
                            item(key = "prog-empty") {
                                DashEmpty(
                                    title = "暂无课程进度",
                                    sub = "点右上角刷新重试，或在设置里检查是否忽略了课程。",
                                    icon = CCIcons.Book,
                                )
                            }
                        }
                    }

                    DashSection.MATERIALS -> {
                        if (downloadHistory.isNotEmpty()) {
                            item(key = "mat-history") {
                                DashDownloadHistory(
                                    records = downloadHistory,
                                    expanded = "allDownloads" in foldOpen,
                                    onToggleExpand = { toggleFold("allDownloads") },
                                    onOpen = onOpenDownload,
                                    onRemove = { rec -> onRemoveDownload(rec.id) },
                                    onClear = {
                                        onClearDownloads()
                                        noticeToast = "已清空下载历史记录（已保存文件仍在手机 Download 目录）"
                                    },
                                )
                            }
                        }
                        item(key = "mat-search") {
                            DashSearchField(value = materialQuery, onValueChange = { materialQuery = it })
                        }
                        if (state.chaoxingCoursesLoading && materialCourses.isEmpty()) {
                            item(key = "mat-loading") { DashSyncBanner("正在加载学习通课程列表…") }
                        }
                        if (currentTermCourses.isNotEmpty()) {
                            item(key = "mat-current") {
                                DashCourseGroup(
                                    title = "本学期课程",
                                    count = currentTermCourses.size,
                                    courses = currentTermCourses,
                                    muted = false,
                                    onOpen = {
                                        onOpenItem(
                                            ChaoxingParser.courseMaterialsUrl(it, folderEnc = it.enc),
                                            "${it.courseName} · 资料",
                                            it.courseName,
                                        )
                                    },
                                )
                            }
                        }
                        if (otherMaterialCourses.isNotEmpty()) {
                            if (currentTermCourses.isNotEmpty() && trimmedQuery.isEmpty()) {
                                item(key = "mat-other-fold") {
                                    DashFold(
                                        label = "往期 / 其他课程 (${otherMaterialCourses.size})",
                                        open = "otherMaterialCourses" in foldOpen,
                                        onToggle = { toggleFold("otherMaterialCourses") },
                                    ) {
                                        DashCourseRows(
                                            courses = otherMaterialCourses,
                                            muted = true,
                                            onOpen = {
                                                onOpenItem(
                                                    ChaoxingParser.courseMaterialsUrl(it, folderEnc = it.enc),
                                                    "${it.courseName} · 资料",
                                                    it.courseName,
                                                )
                                            },
                                        )
                                    }
                                }
                            } else {
                                item(key = "mat-other") {
                                    DashCourseGroup(
                                        title = if (trimmedQuery.isNotEmpty()) "搜索结果" else "全部课程",
                                        count = otherMaterialCourses.size,
                                        courses = otherMaterialCourses,
                                        muted = false,
                                        onOpen = {
                                            onOpenItem(
                                                ChaoxingParser.courseMaterialsUrl(it, folderEnc = it.enc),
                                                "${it.courseName} · 资料",
                                                it.courseName,
                                            )
                                        },
                                    )
                                }
                            }
                        }
                        if (!state.chaoxingCoursesLoading && filteredMaterialCourses.isEmpty()) {
                            item(key = "mat-empty") {
                                DashEmpty(
                                    title = if (trimmedQuery.isNotEmpty()) "未找到匹配课程" else "暂无课程列表",
                                    sub = if (trimmedQuery.isNotEmpty()) "换个关键词试试。" else "点击右上角刷新重新拉取学习通课程列表。",
                                    icon = CCIcons.Book,
                                )
                            }
                        }
                        item(key = "mat-tip") {
                            Text(
                                text = "点击课程直达学习通资料页（支持双指缩放），下载自动保存至 Download/科小喵/<课程名>/",
                                fontSize = 11.5.sp,
                                lineHeight = 17.sp,
                                color = cGrey(dark),
                                textAlign = TextAlign.Center,
                                modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp),
                            )
                        }
                    }

                    DashSection.TODO -> {
                        item(key = "pills") {
                            DashFilterPills(
                                filter = todoFilter,
                                countAll = todos.size,
                                countWork = todoWorkCount,
                                countExam = todoExamCount,
                                countActivity = visibleActivities.size,
                                onSelect = { todoFilter = it },
                            )
                        }

                        if (todoFilter == DashTodoFilter.ACTIVITY) {
                            val courseLoading = state.chaoxingActivitiesBusy ||
                                (state.chaoxingActivities == null && loggedIn && autoLoadActivities && !examSafeMode)
                            if (courseLoading) {
                                item(key = "act-sync") {
                                    DashSyncBanner(
                                        if (state.chaoxingActivities != null) "正在后台更新课堂活动…（先展示上次缓存）" else "正在后台更新课堂活动…",
                                    )
                                }
                            }
                            val actAuth = state.chaoxingActivities?.authRequired == true
                            val actError = state.chaoxingActivities?.error
                            if (!courseLoading && (actAuth || actError != null)) {
                                item(key = "act-banner") {
                                    BannerRow(
                                        text = when {
                                            actAuth -> "学习通登录已过期，请重新登录"
                                            actError == "parse" -> "课程数据解析失败，请稍后重试"
                                            else -> "课程数据请求失败，请检查网络"
                                        },
                                        bg = CCThemeColor.irisTint,
                                        border = CCThemeColor.iris.copy(alpha = 0.26f),
                                        actionLabel = if (actAuth) "重新登录" else null,
                                        onAction = if (actAuth) onLogin else null,
                                    )
                                }
                            }
                            if (visibleActivities.isNotEmpty()) {
                                item(key = "act-ongoing") {
                                    DashGroupHead(label = "进行中活动", count = visibleActivities.size, urgent = true)
                                    Spacer(Modifier.height(8.dp))
                                    DashCardList {
                                        visibleActivities.forEachIndexed { index, item ->
                                            val key = ChaoxingParser.activityKey(item)
                                            DashTodoRow(
                                                showDivider = index > 0,
                                                title = item.title,
                                                kindLabel = item.type,
                                                kind = "activity",
                                                course = item.courseName,
                                                badgeText = item.status,
                                                badgeLevel = "urgent",
                                                checked = false,
                                                done = false,
                                                onChecked = {
                                                    onToggleManualDone(key)
                                                    undoToast = key to item.title
                                                },
                                                onClick = {
                                                    onOpenItem(
                                                        ChaoxingParser.sanitizeActivityUrl(item.url, activityCourse(item)),
                                                        item.title,
                                                        null,
                                                    )
                                                },
                                            )
                                        }
                                    }
                                }
                            } else if (!courseLoading) {
                                item(key = "act-empty") {
                                    DashEmpty(
                                        title = "暂无进行中课堂活动",
                                        sub = "已结束活动已折叠在下方。",
                                        icon = CCIcons.Check,
                                    )
                                }
                            }
                            if (manualDoneActivities.isNotEmpty() || endedActivities.isNotEmpty()) {
                                item(key = "act-fold") {
                                    DashFold(
                                        label = "已结束 / 已完成活动 (${manualDoneActivities.size + endedActivities.size})",
                                        open = "activities" in foldOpen,
                                        onToggle = { toggleFold("activities") },
                                    ) {
                                        DashCardList {
                                            manualDoneActivities.forEachIndexed { index, item ->
                                                val key = ChaoxingParser.activityKey(item)
                                                DashTodoRow(
                                                    showDivider = index > 0,
                                                    title = item.title,
                                                    kindLabel = item.type,
                                                    kind = "activity",
                                                    course = item.courseName,
                                                    badgeText = "手动完成",
                                                    badgeLevel = "done",
                                                    checked = true,
                                                    done = true,
                                                    onChecked = { removeManualDone(key) },
                                                    onClick = {
                                                        onOpenItem(
                                                            ChaoxingParser.sanitizeActivityUrl(item.url, activityCourse(item)),
                                                            item.title,
                                                            null,
                                                        )
                                                    },
                                                )
                                            }
                                            endedActivities.forEachIndexed { index, item ->
                                                DashDoneRow(
                                                    showDivider = manualDoneActivities.isNotEmpty() || index > 0,
                                                    title = item.title,
                                                    sub = "${item.courseName} · ${item.type}",
                                                    badge = item.status,
                                                    onClick = {
                                                        onOpenItem(
                                                            ChaoxingParser.sanitizeActivityUrl(item.url, activityCourse(item)),
                                                            item.title,
                                                            null,
                                                        )
                                                    },
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        } else {
                            if (visibleTodos.isNotEmpty()) {
                                if (urgentTodos.isNotEmpty()) {
                                    item(key = "urgent-group") {
                                        DashGroupHead(label = "24 小时内截止", count = urgentTodos.size, urgent = true)
                                        Spacer(Modifier.height(8.dp))
                                        DashCardList {
                                            urgentTodos.forEachIndexed { index, item ->
                                                val key = item.key
                                                val cd = ChaoxingRules.formatCountdown(item.minutesLeft, item.timeText, now)
                                                DashTodoRow(
                                                    showDivider = index > 0,
                                                    title = item.title,
                                                    kindLabel = kindLabelOf(item.kind),
                                                    kind = item.kind,
                                                    course = courseNameOf(item.course, ""),
                                                    badgeText = cd?.short.orEmpty(),
                                                    badgeLevel = cd?.level ?: "normal",
                                                    checked = false,
                                                    done = false,
                                                    onChecked = {
                                                        onToggleManualDone(key)
                                                        undoToast = key to item.title
                                                    },
                                                    onClick = { onOpenItem(item.url, item.title, null) },
                                                )
                                            }
                                        }
                                    }
                                }
                                if (normalTodos.isNotEmpty()) {
                                    item(key = "normal-group") {
                                        DashGroupHead(label = "近期进行中", count = normalTodos.size, urgent = false)
                                        Spacer(Modifier.height(8.dp))
                                        DashCardList {
                                            normalTodos.forEachIndexed { index, item ->
                                                val key = item.key
                                                val cd = ChaoxingRules.formatCountdown(item.minutesLeft, item.timeText, now)
                                                DashTodoRow(
                                                    showDivider = index > 0,
                                                    title = item.title,
                                                    kindLabel = kindLabelOf(item.kind),
                                                    kind = item.kind,
                                                    course = courseNameOf(item.course, ""),
                                                    badgeText = cd?.short.orEmpty(),
                                                    badgeLevel = cd?.level ?: "normal",
                                                    checked = false,
                                                    done = false,
                                                    onChecked = {
                                                        onToggleManualDone(key)
                                                        undoToast = key to item.title
                                                    },
                                                    onClick = { onOpenItem(item.url, item.title, null) },
                                                )
                                            }
                                        }
                                    }
                                }
                            } else if (!updating && !incomplete) {
                                item(key = "todo-empty") {
                                    DashEmpty(
                                        title = when (todoFilter) {
                                            DashTodoFilter.ALL -> "当前没有未完成待办"
                                            DashTodoFilter.WORK -> "暂无待提交作业"
                                            else -> "暂无待考 / 进行中考试"
                                        },
                                        sub = if (todoFilter == DashTodoFilter.ALL) {
                                            "可以去「资料」下载课件，或点上方分类查看历史记录。"
                                        } else {
                                            "历史记录已折叠在下方。"
                                        },
                                        icon = CCIcons.Check,
                                    )
                                }
                            }

                            if (todoFilter == DashTodoFilter.ALL && manualDoneTodos.isNotEmpty()) {
                                item(key = "manual-done-fold") {
                                    DashFold(
                                        label = "已手动完成 (${manualDoneTodos.size})",
                                        open = "manualDoneTodos" in foldOpen,
                                        onToggle = { toggleFold("manualDoneTodos") },
                                    ) {
                                        DashCardList {
                                            manualDoneTodos.forEachIndexed { index, item ->
                                                val key = item.key
                                                DashTodoRow(
                                                    showDivider = index > 0,
                                                    title = item.title,
                                                    kindLabel = kindLabelOf(item.kind),
                                                    kind = item.kind,
                                                    course = courseNameOf(item.course, ""),
                                                    badgeText = "手动完成",
                                                    badgeLevel = "done",
                                                    checked = true,
                                                    done = true,
                                                    onChecked = { removeManualDone(key) },
                                                    onClick = { onOpenItem(item.url, item.title, null) },
                                                )
                                            }
                                        }
                                    }
                                }
                            }

                            if (todoFilter == DashTodoFilter.ALL && hideNonTask && hiddenNonTaskCount > 0) {
                                item(key = "filter-hint") {
                                    Row(
                                        modifier = Modifier.fillMaxWidth().padding(horizontal = 6.dp),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Text(
                                            "已隐藏 $hiddenNonTaskCount 项签到、通知等非任务活动",
                                            fontSize = 12.sp,
                                            color = cGrey(dark),
                                        )
                                        Text(
                                            "去「活动」查看",
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            color = cBrand(dark),
                                            modifier = Modifier.clickable { todoFilter = DashTodoFilter.ACTIVITY },
                                        )
                                    }
                                }
                            }

                            if (todoFilter == DashTodoFilter.WORK && expiredWorks.isNotEmpty()) {
                                item(key = "expired-works") {
                                    DashFold(
                                        label = "已过期 / 无法提交作业 (${expiredWorks.size})",
                                        open = "expiredWorks" in foldOpen,
                                        onToggle = { toggleFold("expiredWorks") },
                                    ) {
                                        DashCardList {
                                            expiredWorks.forEachIndexed { index, w ->
                                                DashDoneRow(
                                                    showDivider = index > 0,
                                                    title = w.title,
                                                    sub = courseNameOf(w.course, w.courseId).ifBlank { "学习通课程" },
                                                    badge = w.status.ifBlank { "已过期" },
                                                    onClick = { onOpenItem(w.url, w.title, null) },
                                                )
                                            }
                                        }
                                    }
                                }
                            }

                            if (todoFilter == DashTodoFilter.WORK && (manualDoneWorks.isNotEmpty() || doneWorks.isNotEmpty())) {
                                item(key = "works-fold") {
                                    DashFold(
                                        label = "已提交 / 已完成作业 (${manualDoneWorks.size + doneWorks.size})",
                                        open = "works" in foldOpen,
                                        onToggle = { toggleFold("works") },
                                    ) {
                                        DashCardList {
                                            manualDoneWorks.forEachIndexed { index, w ->
                                                val key = ChaoxingParser.workKey(w)
                                                DashTodoRow(
                                                    showDivider = index > 0,
                                                    title = w.title,
                                                    kindLabel = "作业",
                                                    kind = "work",
                                                    course = courseNameOf(w.course, w.courseId).ifBlank { "学习通课程" },
                                                    badgeText = "手动完成",
                                                    badgeLevel = "done",
                                                    checked = true,
                                                    done = true,
                                                    onChecked = { removeManualDone(key) },
                                                    onClick = { onOpenItem(w.url, w.title, null) },
                                                )
                                            }
                                            doneWorks.forEachIndexed { index, w ->
                                                DashDoneRow(
                                                    showDivider = manualDoneWorks.isNotEmpty() || index > 0,
                                                    title = w.title,
                                                    sub = courseNameOf(w.course, w.courseId).ifBlank { "学习通课程" },
                                                    badge = w.status.ifBlank { "已提交" },
                                                    onClick = { onOpenItem(w.url, w.title, null) },
                                                )
                                            }
                                        }
                                    }
                                }
                            }

                            if (todoFilter == DashTodoFilter.EXAM && (manualDoneExams.isNotEmpty() || doneExams.isNotEmpty())) {
                                item(key = "exams-fold") {
                                    DashFold(
                                        label = "已完成 / 已过期考试 (${manualDoneExams.size + doneExams.size})",
                                        open = "exams" in foldOpen,
                                        onToggle = { toggleFold("exams") },
                                    ) {
                                        DashCardList {
                                            manualDoneExams.forEachIndexed { index, ex ->
                                                val key = ChaoxingParser.examKey(ex)
                                                DashTodoRow(
                                                    showDivider = index > 0,
                                                    title = ex.title,
                                                    kindLabel = "考试",
                                                    kind = "exam",
                                                    course = courseNameOf(ex.course, ex.courseId).ifBlank { "考试课程" },
                                                    badgeText = "手动完成",
                                                    badgeLevel = "done",
                                                    checked = true,
                                                    done = true,
                                                    onChecked = { removeManualDone(key) },
                                                    onClick = { onOpenItem(ex.url, ex.title, null) },
                                                )
                                            }
                                            doneExams.forEachIndexed { index, ex ->
                                                DashDoneRow(
                                                    showDivider = manualDoneExams.isNotEmpty() || index > 0,
                                                    title = ex.title,
                                                    sub = courseNameOf(ex.course, ex.courseId).ifBlank { "考试课程" },
                                                    badge = ex.status.ifBlank { if (ex.finished) "已完成" else "已过期" },
                                                    onClick = { onOpenItem(ex.url, ex.title, null) },
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                item(key = "footer") {
                    Text(
                        text = "点击左侧圆圈可手动标记完成 · 点击条目直达学习通提交页",
                        fontSize = 11.sp,
                        color = cGrey(dark),
                        textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth().padding(top = 12.dp, bottom = 4.dp),
                    )
                }
            }
            }
        }

        // ── 撤销 Toast（`Dashboard.tsx:1676-1681` + `.dash-undo-toast`）──
        var lastNotice by remember { mutableStateOf("") }
        if (noticeToast != null) lastNotice = noticeToast.orEmpty()
        var lastUndo by remember { mutableStateOf(undoToast) }
        if (undoToast != null) lastUndo = undoToast
        val toastBg = if (dark) Color(0xFFF3F4F6) else CCColor.Ink
        val toastFg = if (dark) CCDarkColor.Ground else CCColor.Ground
        val undoBtnBg = if (dark) Color(0x1F5548D9) else CCColor.UndoBtnBg
        val undoBtnFg = if (dark) CCColor.Iris else CCColor.UndoBtnFg

        Column(
            modifier = Modifier.align(Alignment.BottomCenter).padding(horizontal = 16.dp, vertical = 18.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            AnimatedVisibility(
                visible = noticeToast != null,
                enter = slideInVertically(tween(CCMotion.duration(220, reduced), easing = CCMotion.SpringEasing)) { it / 2 } +
                    fadeIn(tween(CCMotion.duration(220, reduced))),
                exit = slideOutVertically(tween(CCMotion.duration(180, reduced))) { it / 2 } +
                    fadeOut(tween(CCMotion.duration(160, reduced))),
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .widthIn(max = 420.dp)
                        .shadow(6.dp, RoundedCornerShape(14.dp))
                        .clip(RoundedCornerShape(14.dp))
                        .background(toastBg)
                        .padding(horizontal = 16.dp, vertical = 11.dp),
                ) {
                    Text(lastNotice, fontSize = 12.5.sp, color = toastFg, maxLines = 2, overflow = TextOverflow.Ellipsis)
                }
            }
            AnimatedVisibility(
                visible = undoToast != null,
                enter = slideInVertically(tween(CCMotion.duration(220, reduced), easing = CCMotion.SpringEasing)) { it / 2 } +
                    fadeIn(tween(CCMotion.duration(220, reduced))),
                exit = slideOutVertically(tween(CCMotion.duration(180, reduced))) { it / 2 } +
                    fadeOut(tween(CCMotion.duration(160, reduced))),
            ) {
                lastUndo?.let { (key, title) ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .widthIn(max = 420.dp)
                            .shadow(8.dp, RoundedCornerShape(16.dp))
                            .clip(RoundedCornerShape(16.dp))
                            .background(toastBg)
                            .padding(start = 16.dp, end = 14.dp, top = 11.dp, bottom = 11.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = "已标记完成「${title}」",
                            color = toastFg,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Medium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f),
                        )
                        Spacer(Modifier.width(12.dp))
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(CCRadius.Full))
                                .background(undoBtnBg)
                                .clickablePressable(targetScale = CCMotion.BUTTON_PRESS_SCALE) {
                                    haptics.light()
                                    removeManualDone(key)
                                    undoToast = null
                                }
                                .padding(horizontal = 10.dp, vertical = 4.dp),
                        ) {
                            Text(
                                "撤销",
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                color = undoBtnFg,
                            )
                        }
                    }
                }
            }
        }

        if (settingsOpen) {
            DashboardSettingsDialog(
                prefs = userPrefs,
                discoveredCourses = discovered,
                onDismiss = { onSettingsOpenChange(false) },
                onToggleExamSafeMode = onToggleExamSafeMode,
                onChanged = onSettingsChanged,
                onLogout = {
                    onSettingsOpenChange(false)
                    onLogout()
                },
                showLogout = loggedIn || hasCachedData,
            )
        }
    }
}

private fun activityCourse(activity: ChaoxingActivity): ChaoxingCourse = ChaoxingCourse(
    courseId = activity.courseId,
    clazzId = activity.clazzId,
    courseName = activity.courseName,
)

private fun kindLabelOf(kind: String): String = when (kind) {
    "exam" -> "考试"
    "work" -> "作业"
    else -> "活动"
}

// ── Banner 规格（单槽位，按优先级短路；`Dashboard.tsx:847-965`）────────────

private enum class BannerAction { NONE, TOGGLE_SAFE_OFF, TOGGLE_SAFE_ON, LOGIN, REFRESH }

private data class BannerSpec(
    val text: String,
    val bg: Color,
    val border: Color,
    val actionLabel: String?,
    val actionColor: Color = CCColor.Iris,
    val action: BannerAction = BannerAction.NONE,
    val showDot: Boolean = false,
)

/** 原仓 Dashboard.tsx:975-983：错误横幅文案，失败分区/整页缓存存在合法时间时显示 zh-CN 缓存时间。 */
internal fun chaoxingErrorBannerText(
    label: String,
    reason: String,
    cachedAt: Long,
    hasCachedData: Boolean,
    now: Long = System.currentTimeMillis(),
): String {
    if (cachedAt > 0L) {
        val text = java.text.SimpleDateFormat("yyyy/M/d HH:mm:ss", java.util.Locale.CHINA)
            .format(java.util.Date(cachedAt))
        return "$label$reason，显示 $text 的缓存"
    }
    return if (hasCachedData) "$label$reason，当前显示上次缓存" else "$label$reason，请稍后重试"
}

private fun dashboardBanner(
    state: StudyUiState,
    loggedIn: Boolean,
    hasCachedData: Boolean,
    loading: Boolean,
    examSafeMode: Boolean,
    inProgressCount: Int,
    dark: Boolean,
): BannerSpec? {
    val dash = state.chaoxing
    if (examSafeMode) {
        return BannerSpec(
            text = "考试安全模式已开启：已暂停学习通同步、无感续登与内嵌打开（教务与电费正常）",
            bg = if (dark) Color(0x2610B981) else CCColor.ExamSafeBg,
            border = if (dark) Color(0x4D10B981) else CCColor.ExamSafeBorder,
            actionLabel = "关闭",
            actionColor = if (dark) Color(0xFF34D399) else CCColor.ExamSafeBtn,
            action = BannerAction.TOGGLE_SAFE_OFF,
        )
    }
    if (inProgressCount > 0 && (loggedIn || hasCachedData)) {
        return BannerSpec(
            text = "检测到 $inProgressCount 场正在进行/即将开考的考试，已自动暂停学习通无感续登；建议开启考试安全模式防多端异常",
            bg = if (dark) Color(0x26F59E0B) else CCColor.ExamWarnBg,
            border = if (dark) Color(0x52F59E0B) else CCColor.ExamWarnBorder,
            actionLabel = "开启保护",
            actionColor = if (dark) Color(0xFFFBBF24) else CCColor.ExamWarnBtn,
            action = BannerAction.TOGGLE_SAFE_ON,
        )
    }
    val recovery = dash.recovery
    val authRequired = dash.authRequired || state.chaoxingAuthRequired
    if (loading && hasCachedData && (authRequired || recovery?.state == "recovering")) {
        return BannerSpec(
            text = "正在无感续登学习通…",
            bg = if (dark) CCDarkColor.IrisTint else CCColor.IrisTint,
            border = (if (dark) CCDarkColor.Iris else CCColor.Iris).copy(alpha = 0.26f),
            actionLabel = null,
            showDot = true,
        )
    }
    if (hasCachedData) {
        val (fallback, action) = when (recovery?.state) {
            "retryable" -> "学习通网络波动或续登冷却中，当前显示上次缓存" to BannerAction.REFRESH
            "no_credential" -> "当前为免密登录，会话已过期（勾选保存密码可开启自动续登）" to BannerAction.LOGIN
            "risk_required" -> "学习通触发安全验证，请手动完成校验" to BannerAction.LOGIN
            "manual_required" -> "学习通登录已过期，当前显示上次缓存" to BannerAction.LOGIN
            else -> if (authRequired) "学习通登录已过期，当前显示上次缓存" to BannerAction.LOGIN
                else "" to null
        }
        if (action != null) {
            return BannerSpec(
                text = recovery?.message.orEmpty().ifBlank { fallback },
                bg = if (dark) CCDarkColor.IrisTint else CCColor.IrisTint,
                border = (if (dark) CCDarkColor.Iris else CCColor.Iris).copy(alpha = 0.26f),
                actionLabel = when {
                    action == BannerAction.REFRESH -> if (loading) "刷新中" else "立即重试"
                    recovery?.state == "risk_required" -> "去验证"
                    else -> "重新登录"
                },
                action = action,
            )
        }
    }
    if (dash.error != null && !authRequired) {
        val label = when (dash.failedSection) {
            "works" -> "作业"
            "exams" -> "考试"
            else -> "学习通待办"
        }
        val reason = if (dash.error == "parse") "列表未能识别" else "网络请求失败"
        val cachedAt = if (dash.failedSection.isNotBlank()) dash.cachedSectionAt else if (dash.stale) dash.fetchedAt else 0L
        return BannerSpec(
            text = chaoxingErrorBannerText(label, reason, cachedAt, hasCachedData),
            bg = if (dark) CCDarkColor.IrisTint else CCColor.IrisTint,
            border = (if (dark) CCDarkColor.Iris else CCColor.Iris).copy(alpha = 0.26f),
            actionLabel = if (loading) "刷新中" else "重试",
            action = BannerAction.REFRESH,
        )
    }
    return null
}

@Composable
private fun BannerRow(
    text: String,
    bg: Color,
    border: Color,
    actionLabel: String? = null,
    actionColor: Color = CCColor.Iris,
    showDot: Boolean = false,
    onAction: (() -> Unit)? = null,
) {
    val dark = LocalIsDark.current
    val reduced = LocalReducedMotion.current
    val haptics = LocalHaptics.current
    val resolvedActionColor = if (actionColor == CCColor.Iris) CCThemeColor.iris else actionColor
    val pulseTransition = if (showDot && !reduced) rememberInfiniteTransition(label = "recover-dot") else null
    val dotAlpha = pulseTransition?.animateFloat(
        initialValue = 0.35f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(1200), RepeatMode.Reverse),
        label = "recover-dot-alpha",
    )?.value ?: 1f
    Surface(
        color = bg,
        shape = RoundedCornerShape(14.dp),
        border = BorderStroke(1.dp, border),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier.padding(start = 14.dp, end = 12.dp, top = 10.dp, bottom = 10.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (showDot) {
                Box(
                    modifier = Modifier
                        .size(8.dp)
                        .graphicsLayer { alpha = dotAlpha }
                        .clip(CircleShape)
                        .background(CCThemeColor.iris),
                )
                Spacer(Modifier.width(8.dp))
            }
            Text(
                text = text,
                fontSize = 12.sp,
                lineHeight = 17.sp,
                color = cInk(dark),
                modifier = Modifier.weight(1f),
            )
            if (actionLabel != null && onAction != null) {
                Spacer(Modifier.width(10.dp))
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(CCRadius.Full))
                        .background(resolvedActionColor)
                        .clickablePressable(targetScale = CCMotion.BUTTON_PRESS_SCALE) {
                            haptics.light()
                            onAction()
                        }
                        .padding(horizontal = 12.dp, vertical = 6.dp),
                ) {
                    Text(
                        actionLabel,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        color = if (dark && resolvedActionColor == CCDarkColor.Iris) CCDarkColor.BrandInk else Color.White,
                    )
                }
            }
        }
    }
}

// ── 未登录连接卡 ───────────────────────────────────────────────────────────

@Composable
private fun DashConnectCard(loading: Boolean, onLogin: () -> Unit, onLaunchApp: () -> Unit) {
    val dark = LocalIsDark.current
    val cardShape = RoundedCornerShape(CCRadius.Card)
    val cardShadow = if (dark) Color(0x66000000) else CCShadow.VioletGrey.copy(alpha = CCShadow.CardAlpha)
    val primaryShadow = CCThemeColor.iris.copy(alpha = 0.26f)
    val btnShape = RoundedCornerShape(CCRadius.Full)
    Surface(
        color = cCard(dark),
        shape = cardShape,
        modifier = Modifier
            .fillMaxWidth()
            .shadow(
                elevation = CCShadow.CardElevation,
                shape = cardShape,
                ambientColor = cardShadow,
                spotColor = cardShadow,
            ),
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 26.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(52.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .background(CCThemeColor.irisTint),
                contentAlignment = Alignment.Center,
            ) {
                Icon(CCIcons.Grid, contentDescription = null, tint = CCThemeColor.iris, modifier = Modifier.size(26.dp))
            }
            Text("连接超星学习通", fontSize = 18.sp, fontWeight = FontWeight.Bold, color = cInk(dark))
            Text(
                "在应用内登录一次学习通（支持手机号、验证码或河科大机构账号），即可自动汇总全部课程的待办作业与考试，点击直达提交页。",
                fontSize = 13.sp,
                lineHeight = 21.sp,
                color = cGrey(dark),
                textAlign = TextAlign.Center,
                modifier = Modifier.widthIn(max = 320.dp),
            )
            Spacer(Modifier.height(16.dp))
            Surface(
                onClick = onLogin,
                shape = btnShape,
                color = CCThemeColor.iris,
                modifier = Modifier
                    .fillMaxWidth()
                    .shadow(
                        elevation = if (loading) 0.dp else 9.dp,
                        shape = btnShape,
                        ambientColor = primaryShadow,
                        spotColor = primaryShadow,
                    ),
            ) {
                Text(
                    if (loading) "正在连接…" else "登录超星学习通",
                    fontSize = 15.sp,
                    fontWeight = FontWeight(650),
                    color = if (dark) CCDarkColor.BrandInk else Color.White,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.padding(horizontal = 20.dp, vertical = 13.dp),
                )
            }
            Surface(
                onClick = onLaunchApp,
                shape = btnShape,
                color = cRaised(dark),
                border = BorderStroke(1.dp, CCThemeColor.hairline),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 42.dp)
                        .padding(horizontal = 16.dp, vertical = 9.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        "打开学习通 App",
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = cInk(dark),
                        textAlign = TextAlign.Center,
                    )
                }
            }
        }
    }
}

// ── Hero 焦点卡 ────────────────────────────────────────────────────────────

@Composable
private fun DashHero(
    hero: ChaoxingTodo?,
    heroCountdown: ChaoxingRules.CountdownBadge?,
    todoCount: Int,
    updating: Boolean,
    incomplete: Boolean,
    courseName: String,
    onClick: () -> Unit,
) {
    val dark = LocalIsDark.current
    val urgent = hero?.urgent == true
    val from = when {
        hero == null -> if (dark) CCDarkColor.HeroClearFrom else CCColor.HeroClearFrom
        urgent -> if (dark) CCDarkColor.HeroUrgentFrom else CCColor.HeroUrgentFrom
        else -> if (dark) CCDarkColor.WashTop else CCColor.WashTop
    }
    val to = when {
        hero == null -> if (dark) CCDarkColor.HeroClearTo else CCColor.HeroClearTo
        urgent -> if (dark) CCDarkColor.HeroUrgentTo else CCColor.HueRose
        else -> if (dark) CCDarkColor.WashBottom else CCColor.WashBottom
    }
    val shadowColor = when {
        hero == null -> CCColor.HeroShadowClear
        urgent -> CCColor.HeroShadowUrgent
        else -> CCColor.HeroShadowNormal
    }
    val haptics = LocalHaptics.current
    val shape = RoundedCornerShape(24.dp)
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .shadow(10.dp, shape, ambientColor = shadowColor, spotColor = shadowColor)
            .clip(shape)
            .background(Brush.linearGradient(listOf(from, to)))
            .then(
                if (hero != null) {
                    Modifier.clickablePressable {
                        haptics.light()
                        onClick()
                    }
                } else Modifier,
            ),
    ) {
        // `::after` 170dp 白 11% 装饰圆（右上溢出）
        Box(
            modifier = Modifier
                .align(Alignment.TopEnd)
                .offset(x = 46.dp, y = (-54).dp)
                .size(170.dp)
                .clip(CircleShape)
                .background(Color(0x1CFFFFFF)),
        )
        Column(
            modifier = Modifier.padding(horizontal = 20.dp, vertical = 18.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            when {
                hero != null -> {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Surface(color = Color(0x38FFFFFF), shape = RoundedCornerShape(CCRadius.Full)) {
                            Text(
                                text = "${if (urgent) "即将截止" else "最近待办"} · ${kindLabelOf(hero.kind)}",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                color = Color.White,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 3.dp),
                            )
                        }
                        Text(
                            courseName.ifBlank { if (hero.kind == "exam") "考试课程" else "学习通" },
                            fontSize = 12.sp,
                            color = Color.White.copy(alpha = 0.9f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f).padding(start = 10.dp),
                            textAlign = TextAlign.End,
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(
                                text = hero.title,
                                fontSize = 17.sp,
                                lineHeight = 23.sp,
                                fontWeight = FontWeight.Bold,
                                color = Color.White,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                text = if (todoCount > 1) "共 $todoCount 项未完成待办 · 点击直达任务页 ›" else "点击直达学习通提交页 ›",
                                fontSize = 12.sp,
                                color = Color.White.copy(alpha = 0.86f),
                            )
                        }
                        if (heroCountdown != null) {
                            Spacer(Modifier.width(14.dp))
                            Column(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(Color(0x2E000000))
                                    .padding(horizontal = 11.dp, vertical = 8.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                            ) {
                                Text(
                                    heroCountdown.main,
                                    fontSize = 21.sp,
                                    fontWeight = FontWeight.Black,
                                    color = Color.White,
                                    style = TextStyle(fontFeatureSettings = "tnum"),
                                )
                                if (heroCountdown.unit.isNotEmpty()) {
                                    Text(
                                        heroCountdown.unit,
                                        fontSize = 11.sp,
                                        color = Color.White.copy(alpha = 0.88f),
                                    )
                                }
                            }
                        }
                    }
                }
                updating || incomplete -> {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            text = if (updating) "正在更新待办…" else "部分待办未能更新",
                            fontSize = 17.sp,
                            lineHeight = 23.sp,
                            fontWeight = FontWeight.Bold,
                            color = Color.White,
                        )
                        Text(
                            text = if (updating) "作业、考试和活动会分批显示。" else "请稍后刷新，或打开学习通确认。",
                            fontSize = 12.sp,
                            color = Color.White.copy(alpha = 0.88f),
                        )
                    }
                }
                else -> {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Surface(color = Color(0x38FFFFFF), shape = RoundedCornerShape(CCRadius.Full)) {
                            Text(
                                "全部清空",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                color = Color.White,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 3.dp),
                            )
                        }
                        Text("学习通", fontSize = 12.sp, color = Color.White.copy(alpha = 0.9f))
                    }
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            "当前没有未完成待办",
                            fontSize = 17.sp,
                            lineHeight = 23.sp,
                            fontWeight = FontWeight.Bold,
                            color = Color.White,
                        )
                        Text(
                            "所有已识别的作业与进行中考试都已处理完毕。",
                            fontSize = 12.sp,
                            color = Color.White.copy(alpha = 0.88f),
                        )
                    }
                }
            }
        }
    }
}

// ── 筛选 pill ──────────────────────────────────────────────────────────────

@Composable
private fun DashFilterPills(
    filter: DashTodoFilter,
    countAll: Int,
    countWork: Int,
    countExam: Int,
    countActivity: Int,
    onSelect: (DashTodoFilter) -> Unit,
) {
    val dark = LocalIsDark.current
    val reduced = LocalReducedMotion.current
    val haptics = LocalHaptics.current
    val items = listOf(
        DashTodoFilter.ALL to "全部 $countAll",
        DashTodoFilter.WORK to "作业 $countWork",
        DashTodoFilter.EXAM to "考试 $countExam",
        DashTodoFilter.ACTIVITY to "活动 $countActivity",
    )
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState())
            .padding(vertical = 2.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        items.forEach { (value, label) ->
            val selected = filter == value
            val bg by animateColorAsState(
                targetValue = if (selected) CCThemeColor.irisTint else cCard(dark),
                animationSpec = tween(CCMotion.duration(150, reduced)),
                label = "dash-pill-bg",
            )
            val fg by animateColorAsState(
                targetValue = if (selected) cBrand(dark) else cGrey(dark),
                animationSpec = tween(CCMotion.duration(150, reduced)),
                label = "dash-pill-fg",
            )
            val edge by animateColorAsState(
                targetValue = if (selected) CCThemeColor.iris.copy(alpha = 0.38f) else cLine(dark),
                animationSpec = tween(CCMotion.duration(150, reduced)),
                label = "dash-pill-edge",
            )
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(CCRadius.Full))
                    .background(bg, RoundedCornerShape(CCRadius.Full))
                    .border(1.dp, edge, RoundedCornerShape(CCRadius.Full))
                    .clickablePressable(targetScale = CCMotion.BUTTON_PRESS_SCALE) {
                        haptics.light()
                        onSelect(value)
                    }
                    .padding(horizontal = 12.dp, vertical = 6.dp),
            ) {
                Text(
                    label,
                    fontSize = 12.sp,
                    fontWeight = if (selected) FontWeight.Bold else FontWeight.SemiBold,
                    color = fg,
                )
            }
        }
    }
}

@Composable
private fun DashGroupHead(label: String, count: Int, urgent: Boolean) {
    val dark = LocalIsDark.current
    Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            label,
            fontSize = 12.sp,
            fontWeight = FontWeight.SemiBold,
            color = if (urgent) cDanger(dark) else cGrey(dark),
        )
        Surface(
            color = if (urgent) CCThemeColor.roseTintSoft else cRaised(dark),
            shape = RoundedCornerShape(CCRadius.Full),
        ) {
            Text(
                count.toString(),
                fontSize = 11.sp,
                color = if (urgent) cDanger(dark) else cGrey(dark),
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 1.dp),
            )
        }
    }
}

@Composable
private fun DashCardList(content: @Composable ColumnScope.() -> Unit) {
    val dark = LocalIsDark.current
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(CCRadius.Card))
            .background(cCard(dark)),
        content = content,
    )
}

@Composable
private fun RowDivider(dark: Boolean) {
    Box(Modifier.fillMaxWidth().height(1.dp).background(cLine(dark)))
}

@Composable
private fun DashTodoRow(
    title: String,
    kindLabel: String,
    kind: String,
    course: String,
    badgeText: String,
    badgeLevel: String,
    checked: Boolean,
    done: Boolean,
    onChecked: () -> Unit,
    onClick: () -> Unit,
    showDivider: Boolean = false,
) {
    val dark = LocalIsDark.current
    val reduced = LocalReducedMotion.current
    val haptics = LocalHaptics.current
    val kindColor = when (kind) {
        "exam" -> cDanger(dark)
        "activity" -> cPolit(dark)
        else -> cBrand(dark)
    }
    val checkBg by animateColorAsState(
        targetValue = if (checked) cBrand(dark) else Color.Transparent,
        animationSpec = tween(CCMotion.duration(160, reduced)),
        label = "todo-check-bg",
    )
    val checkBorder by animateColorAsState(
        targetValue = if (checked) cBrand(dark) else cGrey(dark).copy(alpha = 0.45f),
        animationSpec = tween(CCMotion.duration(160, reduced)),
        label = "todo-check-border",
    )
    Column(Modifier.fillMaxWidth()) {
        if (showDivider) RowDivider(dark)
        Row(
            modifier = Modifier.fillMaxWidth().padding(start = 4.dp, end = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            // `.dash-check` 36×44，圆 20dp、1.8dp 边
            Box(
                modifier = Modifier
                    .size(width = 36.dp, height = 44.dp)
                    .clickablePressable(targetScale = 0.9f) {
                        haptics.light()
                        onChecked()
                    },
                contentAlignment = Alignment.Center,
            ) {
                Box(
                    modifier = Modifier
                        .size(20.dp)
                        .clip(CircleShape)
                        .background(checkBg)
                        .border(1.8.dp, checkBorder, CircleShape),
                    contentAlignment = Alignment.Center,
                ) {
                    if (checked) {
                        Icon(
                            CCIcons.Check,
                            contentDescription = null,
                            tint = if (dark) CCDarkColor.BrandInk else Color.White,
                            modifier = Modifier.size(12.dp),
                        )
                    }
                }
            }
            Row(
                modifier = Modifier
                    .weight(1f)
                    .clickablePressable(targetScale = CCMotion.SCHEDULE_PRESS_SCALE) {
                        haptics.light()
                        onClick()
                    }
                    .padding(start = 4.dp, top = 13.dp, bottom = 13.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        title,
                        fontSize = 14.sp,
                        lineHeight = 19.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = if (done) cGrey(dark) else cInk(dark),
                        textDecoration = if (done) TextDecoration.LineThrough else TextDecoration.None,
                        maxLines = 3,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Surface(color = kindColor.copy(alpha = 0.12f), shape = RoundedCornerShape(6.dp)) {
                            Text(
                                kindLabel,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = kindColor,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.dp),
                            )
                        }
                        Text(
                            course.ifBlank { if (kind == "exam") "考试课程" else "学习通课程" },
                            fontSize = 12.sp,
                            color = cGrey(dark),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
                if (badgeText.isNotBlank()) {
                    val (bg, fg) = badgeColors(badgeLevel, dark)
                    Surface(
                        color = bg,
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.widthIn(max = 112.dp),
                    ) {
                        Text(
                            badgeText,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            color = fg,
                            modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
                Icon(CCIcons.Arrow, contentDescription = null, tint = cGrey(dark), modifier = Modifier.size(14.dp))
            }
        }
    }
}

private fun badgeColors(level: String, dark: Boolean): Pair<Color, Color> = when (level) {
    "urgent" -> (if (dark) CCDarkColor.HueRoseTint else CCColor.RoseTintSoft) to cDanger(dark)
    "soon" -> (if (dark) CCDarkColor.HueApricot else CCColor.HueApricot).copy(alpha = 0.16f) to cSport(dark)
    "done" -> cRaised(dark) to cGrey(dark)
    else -> (if (dark) CCDarkColor.IrisTint else CCColor.IrisTint) to cBrand(dark)
}

@Composable
private fun DashDoneRow(
    title: String,
    sub: String,
    badge: String,
    onClick: () -> Unit,
    showDivider: Boolean = false,
) {
    val dark = LocalIsDark.current
    val haptics = LocalHaptics.current
    Column(Modifier.fillMaxWidth()) {
        if (showDivider) RowDivider(dark)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickablePressable(targetScale = CCMotion.SCHEDULE_PRESS_SCALE) {
                    haptics.light()
                    onClick()
                }
                .padding(start = 12.dp, end = 2.dp, top = 13.dp, bottom = 13.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    title,
                    fontSize = 14.sp,
                    lineHeight = 19.sp,
                    color = cGrey(dark),
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(sub, fontSize = 12.sp, color = cGrey(dark), maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            Surface(color = cRaised(dark), shape = RoundedCornerShape(10.dp)) {
                Text(
                    badge,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = cGrey(dark),
                    modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp),
                )
            }
            Icon(CCIcons.Arrow, contentDescription = null, tint = cGrey(dark), modifier = Modifier.size(14.dp))
        }
    }
}

@Composable
private fun DashFold(label: String, open: Boolean, onToggle: () -> Unit, content: @Composable () -> Unit) {
    val dark = LocalIsDark.current
    val reduced = LocalReducedMotion.current
    val haptics = LocalHaptics.current
    val chevronAngle by animateFloatAsState(
        targetValue = if (open) 0f else 180f,
        animationSpec = tween(CCMotion.duration(220, reduced), easing = CCMotion.SpringEasing),
        label = "dash-fold-chevron",
    )
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        val shape = RoundedCornerShape(14.dp)
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .clip(shape)
                .background(cCard(dark), shape)
                .border(1.dp, cLine(dark), shape)
                .clickablePressable(targetScale = CCMotion.SCHEDULE_PRESS_SCALE) {
                    haptics.light()
                    onToggle()
                },
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 11.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(label, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = cGrey(dark))
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(if (open) "收起" else "展开", fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = cGrey(dark))
                    Icon(
                        CCIcons.ChevronUp,
                        contentDescription = null,
                        tint = cGrey(dark),
                        modifier = Modifier
                            .size(12.dp)
                            .graphicsLayer { rotationZ = chevronAngle },
                    )
                }
            }
        }
        AnimatedVisibility(
            visible = open,
            enter = expandVertically(tween(CCMotion.duration(220, reduced), easing = CCMotion.SpringEasing)) +
                fadeIn(tween(CCMotion.duration(160, reduced))),
            exit = shrinkVertically(tween(CCMotion.duration(180, reduced))) +
                fadeOut(tween(CCMotion.duration(140, reduced))),
        ) {
            content()
        }
    }
}

@Composable
private fun DashSyncBanner(text: String) {
    val reduced = LocalReducedMotion.current
    val syncTransition = if (!reduced) rememberInfiniteTransition(label = "dash-sync") else null
    val dotAlpha = syncTransition?.animateFloat(
        initialValue = 0.35f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(1200), RepeatMode.Reverse),
        label = "dash-sync-dot-alpha",
    )?.value ?: 1f
    val dotScale = syncTransition?.animateFloat(
        initialValue = 0.85f,
        targetValue = 1.12f,
        animationSpec = infiniteRepeatable(tween(1200), RepeatMode.Reverse),
        label = "dash-sync-dot-scale",
    )?.value ?: 1f
    val barShift = syncTransition?.animateFloat(
        initialValue = -0.35f,
        targetValue = 1.35f,
        animationSpec = infiniteRepeatable(tween(1100, easing = LinearEasing)),
        label = "dash-sync-bar",
    )?.value ?: 0.5f
    var trackWidthPx by remember { mutableFloatStateOf(0f) }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(CCThemeColor.irisTint),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 11.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Box(
                Modifier
                    .size(8.dp)
                    .graphicsLayer {
                        alpha = dotAlpha
                        scaleX = dotScale
                        scaleY = dotScale
                    }
                    .clip(CircleShape)
                    .background(CCThemeColor.iris),
            )
            Text(text, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = CCThemeColor.iris)
        }
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(2.dp)
                .onSizeChanged { trackWidthPx = it.width.toFloat().coerceAtLeast(1f) }
                .background(CCThemeColor.iris.copy(alpha = 0.14f)),
        ) {
            if (trackWidthPx > 0f) {
                val center = trackWidthPx * barShift
                val half = trackWidthPx * 0.28f
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.horizontalGradient(
                                colors = listOf(Color.Transparent, CCThemeColor.iris, Color.Transparent),
                                startX = center - half,
                                endX = center + half,
                            ),
                        ),
                )
            }
        }
    }
}

@Composable
private fun DashEmpty(title: String, sub: String, icon: androidx.compose.ui.graphics.vector.ImageVector) {
    val dark = LocalIsDark.current
    Column(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 44.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Icon(icon, contentDescription = null, tint = cGrey(dark), modifier = Modifier.size(36.dp))
        Text(title, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = cInk(dark))
        Text(
            sub,
            fontSize = 13.sp,
            lineHeight = 19.sp,
            color = cGrey(dark),
            textAlign = TextAlign.Center,
        )
    }
}

@Composable
private fun DashProgressHint(ignoredCount: Int, onManageIgnored: () -> Unit) {
    val dark = LocalIsDark.current
    Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 2.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text("左滑课程卡片可快速忽略", fontSize = 12.sp, color = cGrey(dark))
        if (ignoredCount > 0) {
            Text(
                "管理已忽略 ($ignoredCount)",
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold,
                color = cBrand(dark),
                modifier = Modifier.heightIn(min = 32.dp).clickable(onClick = onManageIgnored).padding(vertical = 6.dp),
            )
        }
    }
}

/**
 * 左滑忽略卡片（`Dashboard.tsx:192-350` + `dashboard-swipe.css`）。
 *
 * `swipeReveal = 92`，越界阻尼 0.25，位移夹在 −112…0，越过 −44 视为打开；
 * 二次点击「确认忽略」才真正写入忽略清单。
 */
@Composable
private fun SwipeProgressCard(
    item: ChaoxingCourseProgress,
    isOpen: Boolean,
    confirming: Boolean,
    onPositioned: (Rect) -> Unit,
    onDragStart: () -> Unit,
    onOpen: () -> Unit,
    onClose: () -> Unit,
    onIgnore: () -> Unit,
    onVisit: () -> Unit,
) {
    val dark = LocalIsDark.current
    val reduced = LocalReducedMotion.current
    val haptics = LocalHaptics.current
    val density = LocalDensity.current
    val full = item.totalTasks > 0 && item.completedTasks >= item.totalTasks
    val revealPx = with(density) { 92.dp.toPx() }
    val minOffsetPx = with(density) { (-112).dp.toPx() }
    val openThresholdPx = with(density) { (-44).dp.toPx() }
    var dragOffsetPx by remember { mutableFloatStateOf(Float.NaN) }
    val startDrag by rememberUpdatedState(onDragStart)
    val open by rememberUpdatedState(onOpen)
    val close by rememberUpdatedState(onClose)
    val targetPx = if (isOpen) -revealPx else 0f
    val animatedPx by animateFloatAsState(
        targetValue = if (dragOffsetPx.isNaN()) targetPx else dragOffsetPx,
        animationSpec = tween(
            durationMillis = CCMotion.duration(220, reduced),
            easing = CubicBezierEasing(0.22f, 1f, 0.36f, 1f),
        ),
        label = "swipe-offset-px",
    )
    val offsetPx = if (dragOffsetPx.isNaN()) animatedPx else dragOffsetPx
    val revealWidthDp = with(density) { max(-offsetPx, revealPx).toDp() }
    val actionBg by animateColorAsState(
        targetValue = if (confirming) CCColor.SwipeConfirmBg else CCColor.SwipeActionBg,
        animationSpec = tween(CCMotion.duration(180, reduced)),
        label = "swipe-action-bg",
    )
    val actionFg by animateColorAsState(
        targetValue = if (confirming) Color.White else CCColor.SwipeActionFg,
        animationSpec = tween(CCMotion.duration(180, reduced)),
        label = "swipe-action-fg",
    )

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .shadow(
                elevation = if (dark) 0.dp else 2.dp,
                shape = RoundedCornerShape(CCRadius.Card),
                ambientColor = Color(0x141F2A3A),
                spotColor = Color(0x141F2A3A),
            )
            .clip(RoundedCornerShape(CCRadius.Card))
            .onGloballyPositioned { onPositioned(it.boundsInRoot()) }
            .background(if (offsetPx < -0.5f) actionBg else cCard(dark)),
    ) {
        // 右侧忽略按钮：`matchParentSize` 保证揭示底色与卡片等高（避免露出橙边）
        Box(
            modifier = Modifier.matchParentSize(),
            contentAlignment = Alignment.CenterEnd,
        ) {
            Box(
                modifier = Modifier
                    .width(revealWidthDp)
                    .fillMaxHeight()
                    .clip(RoundedCornerShape(topEnd = CCRadius.Card, bottomEnd = CCRadius.Card))
                    .background(actionBg)
                    .clickablePressable(
                        enabled = isOpen,
                        targetScale = CCMotion.BUTTON_PRESS_SCALE,
                    ) {
                        if (confirming) haptics.medium() else haptics.light()
                        onIgnore()
                    },
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    if (confirming) "确认忽略" else "忽略",
                    fontSize = 14.sp,
                    fontWeight = if (confirming) FontWeight.Black else FontWeight.SemiBold,
                    color = actionFg,
                    modifier = Modifier.padding(horizontal = 12.dp),
                )
            }
        }
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .offset { IntOffset(offsetPx.roundToInt(), 0) }
                .pointerInput(isOpen, revealPx, minOffsetPx, openThresholdPx) {
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                        val startPx = if (isOpen) -revealPx else 0f
                        var drag = Offset.Zero
                        var dragging = false
                        try {
                            while (true) {
                                val event = awaitPointerEvent(PointerEventPass.Initial)
                                val change = event.changes.firstOrNull { it.id == down.id } ?: break
                                if (change.isConsumed || event.changes.count { it.pressed } > 1) break
                                if (!change.pressed) {
                                    if (dragging) {
                                        change.consume()
                                        val shouldOpen = dragOffsetPx < openThresholdPx
                                        if (shouldOpen != isOpen) {
                                            haptics.light()
                                            if (shouldOpen) open() else close()
                                        }
                                    }
                                    break
                                }
                                drag += change.positionChange()
                                if (!dragging) {
                                    if (max(abs(drag.x), abs(drag.y)) < viewConfiguration.touchSlop) continue
                                    if (abs(drag.x) <= abs(drag.y) || (!isOpen && drag.x > 0f)) break
                                    dragging = true
                                    startDrag()
                                }
                                change.consume()
                                val raw = startPx + drag.x
                                val resisted = if (raw < -revealPx) -revealPx + (raw + revealPx) * 0.25f else raw
                                dragOffsetPx = resisted.coerceIn(minOffsetPx, 0f)
                            }
                        } finally {
                            dragOffsetPx = Float.NaN
                        }
                    }
                }
                .background(cCard(dark))
                .clickable {
                    haptics.light()
                    if (isOpen) onClose() else onVisit()
                }
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top,
            ) {
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Text(
                        item.courseName,
                        fontSize = 15.sp,
                        lineHeight = 20.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = cInk(dark),
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        buildString {
                            if (item.teacherName.isNotBlank()) append(item.teacherName).append(" · ")
                            append(
                                if (item.totalTasks > 0) {
                                    "已完成 ${item.completedTasks} / ${item.totalTasks} 任务点"
                                } else {
                                    "暂无章节任务点"
                                },
                            )
                        },
                        fontSize = 12.sp,
                        color = cGrey(dark),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Spacer(Modifier.width(12.dp))
                Text(
                    if (item.percent == null) "—" else "${item.percent}%",
                    fontSize = 20.sp,
                    fontWeight = FontWeight.Black,
                    color = if (full) cMech(dark) else cBrand(dark),
                    style = TextStyle(fontFeatureSettings = "tnum"),
                )
                Text(
                    "···",
                    modifier = Modifier
                        .padding(start = 6.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .semantics { contentDescription = "课程操作" }
                        .clickablePressable {
                            haptics.light()
                            if (isOpen) onClose() else onOpen()
                        }
                        .padding(horizontal = 9.dp, vertical = 2.dp),
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Bold,
                    color = cGrey(dark),
                )
            }
            val pct = (item.percent ?: 0).coerceIn(0, 100)
            val fillFraction by animateFloatAsState(
                targetValue = pct / 100f,
                animationSpec = tween(CCMotion.duration(350, reduced), easing = CCMotion.SpringEasing),
                label = "progress-bar-fill",
            )
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(6.dp)
                    .clip(RoundedCornerShape(CCRadius.Full))
                    .background(cRaised(dark)),
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth(fillFraction)
                        .height(6.dp)
                        .clip(RoundedCornerShape(CCRadius.Full))
                        .background(
                            Brush.horizontalGradient(
                                if (full) {
                                    if (dark) listOf(CCDarkColor.HeroClearFrom, CCDarkColor.HeroClearTo)
                                    else listOf(CCColor.HeroClearFrom, cMech(dark))
                                } else {
                                    listOf(if (dark) CCDarkColor.WashTop else CCColor.WashTop, cBrand(dark))
                                },
                            ),
                        ),
                )
            }
        }
    }
}

@Composable
private fun DashDownloadHistory(
    records: List<ChaoxingDownloadRecord>,
    expanded: Boolean,
    onToggleExpand: () -> Unit,
    onOpen: (ChaoxingDownloadRecord) -> Unit,
    onRemove: (ChaoxingDownloadRecord) -> Unit,
    onClear: () -> Unit,
) {
    val dark = LocalIsDark.current
    val shown = if (expanded) records.take(50) else records.take(4)
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text("最近下载", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = cGrey(dark))
            Text(
                "清空记录",
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold,
                color = cGrey(dark),
                modifier = Modifier.clickable(onClick = onClear).padding(horizontal = 4.dp, vertical = 2.dp),
            )
        }
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(CCRadius.Card))
                .background(cCard(dark)),
        ) {
            shown.forEachIndexed { index, rec ->
                if (index > 0) RowDivider(dark)
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    val ext = Regex("\\.([a-z0-9]{1,6})$", RegexOption.IGNORE_CASE)
                        .find(rec.fileName)?.groupValues?.getOrNull(1)?.uppercase().orEmpty().ifBlank { "FILE" }
                    Surface(color = CCThemeColor.irisTint, shape = RoundedCornerShape(8.dp)) {
                        Box(Modifier.widthIn(min = 38.dp).height(26.dp), contentAlignment = Alignment.Center) {
                            Text(ext.take(4), fontSize = 10.sp, fontWeight = FontWeight.Black, color = CCThemeColor.iris)
                        }
                    }
                    Column(
                        modifier = Modifier.weight(1f).clickable { onOpen(rec) },
                        verticalArrangement = Arrangement.spacedBy(3.dp),
                    ) {
                        Text(
                            rec.fileName,
                            fontSize = 14.sp,
                            lineHeight = 19.sp,
                            color = cInk(dark),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            listOf(
                                rec.courseName,
                                ChaoxingRules.formatFileSize(rec.size),
                                ChaoxingRules.formatSavedTime(rec.savedAt),
                            ).filter { it.isNotBlank() }.joinToString(" · "),
                            fontSize = 12.sp,
                            color = cGrey(dark),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    Surface(onClick = { onOpen(rec) }, color = if (LocalIsDark.current) Color(0x2610B981) else CCColor.ExamSafeBg, shape = RoundedCornerShape(CCRadius.Full)) {
                        Text(
                            "打开",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = CCThemeColor.examSafeBtn,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                        )
                    }
                    Text(
                        "×",
                        fontSize = 16.sp,
                        color = cGrey(dark),
                        modifier = Modifier.clickable { onRemove(rec) }.padding(horizontal = 4.dp),
                    )
                }
            }
        }
        if (records.size > 4) {
            Surface(
                onClick = onToggleExpand,
                shape = RoundedCornerShape(14.dp),
                color = cCard(dark),
                border = androidx.compose.foundation.BorderStroke(1.dp, cLine(dark)),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 11.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        if (expanded) "收起历史记录" else "查看全部 ${records.size} 条下载历史",
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = cGrey(dark),
                    )
                    Text(if (expanded) "收起" else "展开 ›", fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = cGrey(dark))
                }
            }
        }
    }
}

@Composable
private fun DashSearchField(value: String, onValueChange: (String) -> Unit) {
    val dark = LocalIsDark.current
    val reduced = LocalReducedMotion.current
    var focused by remember { mutableStateOf(false) }
    val borderColor by animateColorAsState(
        targetValue = if (focused) CCThemeColor.iris else cLine(dark),
        animationSpec = tween(CCMotion.duration(160, reduced)),
        label = "dash-search-border",
    )
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(cCard(dark))
            .border(1.dp, borderColor, RoundedCornerShape(14.dp))
            .padding(horizontal = 14.dp, vertical = 10.dp),
    ) {
        if (value.isEmpty()) {
            Text("搜索课程名或任课老师…", fontSize = 13.5.sp, color = cGrey(dark))
        }
        BasicTextField(
            value = value,
            onValueChange = onValueChange,
            singleLine = true,
            textStyle = TextStyle(fontSize = 13.5.sp, color = cInk(dark)),
            cursorBrush = SolidColor(CCThemeColor.iris),
            modifier = Modifier
                .fillMaxWidth()
                .onFocusChanged { focused = it.isFocused },
        )
    }
}

@Composable
private fun DashCourseGroup(
    title: String,
    count: Int,
    courses: List<ChaoxingCourse>,
    muted: Boolean,
    onOpen: (ChaoxingCourse) -> Unit,
) {
    val dark = LocalIsDark.current
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(title, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = cGrey(dark))
            Surface(color = cRaised(dark), shape = RoundedCornerShape(CCRadius.Full)) {
                Text(
                    count.toString(),
                    fontSize = 11.sp,
                    color = cGrey(dark),
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 1.dp),
                )
            }
        }
        DashCourseRows(courses = courses, muted = muted, onOpen = onOpen)
    }
}

@Composable
private fun DashCourseRows(courses: List<ChaoxingCourse>, muted: Boolean, onOpen: (ChaoxingCourse) -> Unit) {
    val dark = LocalIsDark.current
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(CCRadius.Card))
            .background(cCard(dark)),
    ) {
        courses.forEachIndexed { index, c ->
            if (index > 0) RowDivider(dark)
            Row(
                modifier = Modifier.fillMaxWidth().clickable { onOpen(c) }.padding(horizontal = 14.dp, vertical = 13.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        c.courseName,
                        fontSize = 14.sp,
                        lineHeight = 19.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = if (muted) cGrey(dark) else cInk(dark),
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        if (!muted) {
                            Surface(color = CCThemeColor.irisTint, shape = RoundedCornerShape(6.dp)) {
                                Text(
                                    "本学期",
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = CCThemeColor.iris,
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.dp),
                                )
                            }
                        }
                        Text(
                            c.teacherName.ifBlank { if (muted) "点击查看资料" else "点击查看手机适配版资料并下载" },
                            fontSize = 12.sp,
                            color = cGrey(dark),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
                Icon(CCIcons.Arrow, contentDescription = null, tint = cGrey(dark), modifier = Modifier.size(14.dp))
            }
        }
    }
}

// ── 学习设置弹层（`Dashboard.tsx:758-845`）──────────────────────────────────

@Composable
private fun DashboardSettingsDialog(
    prefs: UserPreferences,
    discoveredCourses: List<String>,
    onDismiss: () -> Unit,
    onToggleExamSafeMode: (Boolean) -> Unit,
    onChanged: (ChaoxingSettings) -> Unit,
    onLogout: () -> Unit,
    showLogout: Boolean,
) {
    val dark = LocalIsDark.current
    val reduced = LocalReducedMotion.current
    val haptics = LocalHaptics.current
    var confirmLogout by remember { mutableStateOf(false) }
    val ignored = prefs.ignoredChaoxingCourses
    val normalizedIgnored = remember(ignored) { ignored.map { ChaoxingParser.normalizeCourseName(it) }.toSet() }
    val current = csOf(prefs)

    CCModal(
        title = "学习设置",
        onClose = onDismiss,
    ) { _ ->
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f, fill = false)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            // 1. 考试安全模式（绿色框）
            Surface(
                color = if (dark) Color(0x2610B981) else CCColor.ExamSafeBg,
                shape = RoundedCornerShape(14.dp),
                border = BorderStroke(1.dp, if (dark) Color(0x4D10B981) else CCColor.ExamSafeBorder),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(Modifier.padding(horizontal = 12.dp, vertical = 10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Text(
                            "考试安全模式（暂停学习通同步与无感续登）",
                            fontSize = 14.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = cInk(dark),
                            modifier = Modifier.weight(1f),
                        )
                        CCSwitch(
                            checked = prefs.chaoxingExamSafeMode,
                            onChange = onToggleExamSafeMode,
                            label = "考试安全模式",
                        )
                    }
                    Text(
                        "开启后彻底停止学习通请求并拦截内嵌打开，防考试多端检测；教务考场与电费不受影响，考完关闭即恢复。",
                        fontSize = 11.5.sp,
                        lineHeight = 17.sp,
                        color = cGrey(dark),
                        modifier = Modifier.padding(top = 6.dp),
                    )
                }
            }

            // 2-4. 三个自动/隐藏开关
            SettingSwitchRow(
                label = "进入仪表盘自动加载课程任务",
                checked = prefs.chaoxingAutoLoadActivities,
                onCheckedChange = { onChanged(current.copy(autoLoadActivities = it)) },
            )
            SettingSwitchRow(
                label = "进入仪表盘自动加载课程进度",
                checked = prefs.chaoxingAutoLoadProgress,
                onCheckedChange = { onChanged(current.copy(autoLoadProgress = it)) },
            )
            SettingSwitchRow(
                label = "待办隐藏签到、通知等非任务活动",
                checked = prefs.chaoxingHideNonTaskActivities,
                onCheckedChange = { onChanged(current.copy(hideNonTaskActivities = it)) },
            )

            Text("按课程忽略（忽略后各标签均隐藏）", fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = cInk(dark))
            if (discoveredCourses.isEmpty()) {
                Text("暂无已发现的课程", fontSize = 12.sp, color = cGrey(dark))
            }
            discoveredCourses.forEach { name ->
                val key = ChaoxingParser.normalizeCourseName(name)
                val isIgnored = key in normalizedIgnored
                val pillBg by animateColorAsState(
                    targetValue = if (isIgnored) CCThemeColor.iris else cRaised(dark),
                    animationSpec = tween(CCMotion.duration(150, reduced)),
                    label = "ignore-pill-bg",
                )
                val pillFg by animateColorAsState(
                    targetValue = when {
                        isIgnored && dark -> CCDarkColor.BrandInk
                        isIgnored -> Color.White
                        else -> cGrey(dark)
                    },
                    animationSpec = tween(CCMotion.duration(150, reduced)),
                    label = "ignore-pill-fg",
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        name,
                        fontSize = 13.sp,
                        color = cInk(dark),
                        modifier = Modifier.weight(1f).padding(end = 10.dp),
                    )
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(CCRadius.Full))
                            .background(pillBg, RoundedCornerShape(CCRadius.Full))
                            .border(
                                1.dp,
                                if (isIgnored) CCThemeColor.iris else cLine(dark),
                                RoundedCornerShape(CCRadius.Full),
                            )
                            .clickablePressable(targetScale = CCMotion.BUTTON_PRESS_SCALE) {
                                haptics.light()
                                val next = if (isIgnored) {
                                    ignored.filterNot { ChaoxingParser.normalizeCourseName(it) == key }.toSet()
                                } else {
                                    ignored + name
                                }
                                onChanged(current.copy(ignoredCourses = next))
                            }
                            .padding(horizontal = 14.dp, vertical = 6.dp),
                    ) {
                        Text(
                            if (isIgnored) "已忽略" else "忽略",
                            fontSize = 13.sp,
                            fontWeight = if (isIgnored) FontWeight.SemiBold else FontWeight.Normal,
                            color = pillFg,
                        )
                    }
                }
            }

            if (showLogout) {
                Box(Modifier.fillMaxWidth().padding(top = 2.dp).height(1.dp).background(cLine(dark)))
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(CCRadius.Full))
                        .background(cRaised(dark))
                        .clickablePressable(targetScale = CCMotion.BUTTON_PRESS_SCALE) {
                            haptics.light()
                            confirmLogout = true
                        }
                        .padding(vertical = 11.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        "退出学习通账号（不影响教务与电费）",
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = cDanger(dark),
                        textAlign = TextAlign.Center,
                    )
                }
            }
        }
    }

    if (confirmLogout) {
        CCDialog(onClose = { confirmLogout = false }) { _ ->
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text("退出学习通账号？", fontSize = 17.sp, fontWeight = FontWeight.Bold, color = cInk(dark))
                Text(
                    "将清除本机学习通登录态、手动完成记录与下载历史；教务与电费登录不受影响。",
                    fontSize = 13.sp,
                    lineHeight = 19.sp,
                    color = cGrey(dark),
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    CCSecondaryButton(
                        text = "取消",
                        fullWidth = false,
                        modifier = Modifier.weight(1f),
                        onClick = {
                            haptics.light()
                            confirmLogout = false
                        },
                    )
                    CCPrimaryButton(
                        text = "退出",
                        fullWidth = false,
                        modifier = Modifier.weight(1f),
                        onClick = {
                            haptics.medium()
                            confirmLogout = false
                            onLogout()
                        },
                    )
                }
            }
        }
    }
}

@Composable
private fun SettingSwitchRow(label: String, checked: Boolean, onCheckedChange: (Boolean) -> Unit) {
    val dark = LocalIsDark.current
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, fontSize = 14.sp, color = cInk(dark), modifier = Modifier.weight(1f).padding(end = 10.dp))
        CCSwitch(
            checked = checked,
            onChange = onCheckedChange,
            label = label,
        )
    }
}
