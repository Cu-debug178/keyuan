package top.qianze.campus.feature.study

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch
import top.qianze.campus.core.datastore.AppPrefs
import top.qianze.campus.core.datastore.UserPreferences
import top.qianze.campus.core.design.component.CCSegmentSize
import top.qianze.campus.core.design.component.CCSegmented
import top.qianze.campus.core.design.component.ScreenHeader
import top.qianze.campus.core.design.component.SolidCard
import top.qianze.campus.core.design.theme.LocalIsDark
import top.qianze.campus.core.design.token.CCColor
import top.qianze.campus.core.design.token.CCDarkColor
import top.qianze.campus.core.design.token.CCRadius
import top.qianze.campus.core.design.token.CCSpace
import top.qianze.campus.core.network.CampusCookieJar
import java.time.LocalDate

private val WEEKDAY_LABELS = listOf("周一", "周二", "周三", "周四", "周五", "周六", "周日")

private fun courseColor(name: String, officialCategory: String): Color = when {
    Regex("体育|足球|篮球|排球|乒乓|羽毛|网球|游泳|田径").containsMatchIn(name) -> CCColor.CatSport
    Regex("电工|电子|电路|编程|程序设计|C语言|计算机|软件|算法|人工智能").containsMatchIn(name) -> CCColor.CatElec
    Regex("力学|图学|制图|机械|材料|工程|测量|公差").containsMatchIn(name) -> CCColor.CatMech
    Regex("马克思|毛泽东|思想|政治|形势|政策|历史|哲学|法治").containsMatchIn(name) -> CCColor.CatPolit
    Regex("实验").containsMatchIn(name) -> CCColor.CatLab
    officialCategory.contains("体育") -> CCColor.CatSport
    officialCategory.contains("思政") -> CCColor.CatPolit
    else -> CCColor.CatMath
}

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
                    title = if (activeTab == StudyTab.CLASSROOMS) "空闲教室" else "学习",
                    subtitle = if (activeTab == StudyTab.CLASSROOMS) classroomSubtitle
                    else state.courses.term.ifBlank { BellSchedule.forDate().let { "${it.name} · ${it.season}" } },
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
                prefs = prefs,
                userPrefs = userPrefs,
                onLogin = { authDialog = CampusAuthTarget.EAMS },
                onRefresh = { scope.launch { repository.refreshEams() } },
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

@Composable
private fun ScheduleTabContent(
    state: StudyUiState,
    prefs: AppPrefs,
    userPrefs: UserPreferences,
    onLogin: () -> Unit,
    onRefresh: () -> Unit,
) {
    val today = remember { LocalDate.now() }
    val currentWeek = remember(userPrefs.weekAnchorWeek, userPrefs.weekAnchorMonday) {
        BellSchedule.computeCurrentWeek(userPrefs.weekAnchorWeek, userPrefs.weekAnchorMonday, today)
    }
    var selectedWeek by remember(currentWeek) { mutableIntStateOf(currentWeek) }
    var selectedDay by remember { mutableIntStateOf(today.dayOfWeek.value) }
    var weekMode by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val dark = LocalIsDark.current
    val ink = if (dark) CCDarkColor.Ink else CCColor.Ink
    val grey = if (dark) CCDarkColor.Grey else CCColor.Grey

    val weekSessions = remember(state.courses, selectedWeek) {
        BellSchedule.sessionsForWeek(state.courses, selectedWeek, today)
    }
    val daySessions = remember(weekSessions, selectedDay) {
        weekSessions.filter { it.weekday == selectedDay }
    }

    LazyColumn(
        contentPadding = PaddingValues(horizontal = CCSpace.Side, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            SolidCard(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            IconButton(onClick = { if (selectedWeek > 1) selectedWeek-- }) {
                                Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, contentDescription = "上一周")
                            }
                            Text(
                                text = "第 $selectedWeek 教学周",
                                fontWeight = FontWeight.Bold,
                                fontSize = 16.sp,
                                color = ink,
                            )
                            IconButton(onClick = { if (selectedWeek < 25) selectedWeek++ }) {
                                Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = "下一周")
                            }
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            if (selectedWeek != currentWeek) {
                                TextButton(
                                    onClick = {
                                        scope.launch {
                                            prefs.setWeekAnchor(selectedWeek, BellSchedule.mondayOf(today).toString())
                                        }
                                    },
                                ) { Text("设为本周") }
                            }
                            // 课表视图：日 / 周（参考端 `Schedule.tsx:281` 的 LiquidSegmented，size=sm）
                            CCSegmented(
                                options = listOf("day" to "日", "week" to "周"),
                                selected = if (weekMode) "week" else "day",
                                onSelect = { weekMode = it == "week" },
                                modifier = Modifier.width(96.dp),
                                size = CCSegmentSize.Sm,
                            )
                        }
                    }

                    if (!weekMode) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            WEEKDAY_LABELS.forEachIndexed { idx, label ->
                                val wd = idx + 1
                                val active = selectedDay == wd
                                val count = weekSessions.count { it.weekday == wd }
                                Surface(
                                    onClick = { selectedDay = wd },
                                    modifier = Modifier.weight(1f),
                                    shape = RoundedCornerShape(12.dp),
                                    color = if (active) CCColor.Iris else (if (dark) CCDarkColor.Chip else CCColor.Chip),
                                ) {
                                    Column(
                                        modifier = Modifier.padding(vertical = 8.dp),
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                    ) {
                                        Text(
                                            text = label.removePrefix("周"),
                                            fontSize = 13.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = if (active) Color.White else ink,
                                        )
                                        Text(
                                            text = if (count > 0) "${count}节" else "·",
                                            fontSize = 10.sp,
                                            color = if (active) Color.White.copy(alpha = 0.85f) else grey,
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        if (state.eamsError != null) {
            item {
                AuthBannerCard(
                    message = state.eamsError,
                    buttonLabel = if (state.eamsAuthRequired) "去登录统一身份认证" else "重试同步",
                    onAction = if (state.eamsAuthRequired) onLogin else onRefresh,
                )
            }
        }

        if (state.courses.courses.isEmpty()) {
            item {
                SolidCard(modifier = Modifier.fillMaxWidth()) {
                    Column(
                        modifier = Modifier.padding(20.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Text("尚未同步教务课表", fontWeight = FontWeight.Bold, fontSize = 16.sp, color = ink)
                        Text(
                            "登录河南科技大学统一身份认证后，应用将直连校内教务系统解析本学期课表并离线缓存到本机。",
                            fontSize = 13.sp,
                            color = grey,
                            lineHeight = 19.sp,
                        )
                        Button(
                            onClick = onLogin,
                            shape = RoundedCornerShape(CCRadius.Tile),
                            colors = ButtonDefaults.buttonColors(containerColor = CCColor.Iris),
                        ) {
                            Text("登录教务同步课表")
                        }
                    }
                }
            }
        } else if (!weekMode) {
            if (daySessions.isEmpty()) {
                item {
                    SolidCard(modifier = Modifier.fillMaxWidth()) {
                        Column(modifier = Modifier.padding(20.dp)) {
                            Text("${WEEKDAY_LABELS[selectedDay - 1]}无课程安排", fontWeight = FontWeight.SemiBold, color = ink)
                            Text("可切换周次或去「空闲教室」找自习室。", fontSize = 13.sp, color = grey)
                        }
                    }
                }
            } else {
                items(daySessions, key = { it.id }) { sess ->
                    SessionCard(sess = sess, showWeekday = false)
                }
            }
        } else {
            val grouped = weekSessions.groupBy { it.weekday }
            WEEKDAY_LABELS.forEachIndexed { idx, label ->
                val wd = idx + 1
                val list = grouped[wd].orEmpty()
                if (list.isNotEmpty()) {
                    item(key = "hdr-$wd") {
                        Text(
                            text = "$label · ${list.size} 段课",
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = grey,
                            modifier = Modifier.padding(top = 4.dp),
                        )
                    }
                    items(list, key = { it.id }) { sess ->
                        SessionCard(sess = sess, showWeekday = false)
                    }
                }
            }
        }
    }
}

@Composable
private fun SessionCard(sess: ResolvedSession, showWeekday: Boolean) {
    val dark = LocalIsDark.current
    val ink = if (dark) CCDarkColor.Ink else CCColor.Ink
    val grey = if (dark) CCDarkColor.Grey else CCColor.Grey
    val barColor = courseColor(sess.courseName, sess.officialCategory)

    SolidCard(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier
                    .width(4.dp)
                    .height(48.dp)
                    .clip(RoundedCornerShape(CCRadius.Full))
                    .background(barColor),
            )
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(sess.courseName, fontWeight = FontWeight.Bold, fontSize = 16.sp, color = ink)
                val meta = listOfNotNull(
                    sess.room.ifBlank { "教室待定" },
                    sess.teacher.takeIf(String::isNotBlank),
                    if (showWeekday) WEEKDAY_LABELS.getOrNull(sess.weekday - 1) else null,
                ).joinToString(" · ")
                Text(meta, fontSize = 13.sp, color = grey)
            }
            Column(horizontalAlignment = Alignment.End) {
                Text(
                    text = "第 ${sess.startPeriod}-${sess.endPeriod} 节",
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = barColor,
                )
                Text("${sess.startTime}–${sess.endTime}", fontSize = 12.sp, color = grey)
            }
        }
    }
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
