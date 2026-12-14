package top.qianze.campus.feature.study

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.RadioButtonUnchecked
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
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
import androidx.compose.ui.text.style.TextDecoration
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
) {
    val state by repository.state.collectAsState()
    val userPrefs by prefs.preferences.collectAsState(initial = UserPreferences())
    val scope = rememberCoroutineScope()
    val dark = LocalIsDark.current
    val ink = if (dark) CCDarkColor.Ink else CCColor.Ink
    val grey = if (dark) CCDarkColor.Grey else CCColor.Grey

    var activeTab by remember(initialTab) { mutableStateOf(initialTab) }
    var authDialog by remember { mutableStateOf<CampusAuthTarget?>(null) }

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
                    title = "学习",
                    subtitle = state.courses.term.ifBlank { BellSchedule.forDate().let { "${it.name} · ${it.season}" } },
                )
                IconButton(
                    onClick = {
                        scope.launch {
                            when (activeTab) {
                                StudyTab.SCHEDULE, StudyTab.EXAMS -> repository.refreshEams()
                                StudyTab.CLASSROOMS -> repository.loadClassroomMeta()
                                StudyTab.CHAOXING -> repository.refreshChaoxing()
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
                onLogin = { authDialog = CampusAuthTarget.CLASSROOM },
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

@Composable
private fun ClassroomsTabContent(
    state: StudyUiState,
    repository: StudyRepository,
    onLogin: () -> Unit,
    initialCampus: String = "",
) {
    val scope = rememberCoroutineScope()
    val today = remember { LocalDate.now() }
    var dateOffset by remember { mutableIntStateOf(0) }
    val selectedDate = remember(dateOffset) { today.plusDays(dateOffset.toLong()).toString() }
    var selectedSlot by remember { mutableIntStateOf(ClassroomParser.getDefaultSlotIndex()) }
    var selectedBuilding by remember(state.classroomMeta) {
        mutableStateOf(state.classroomMeta?.buildings?.firstOrNull().orEmpty())
    }
    // 从首页「查空教室」带校区进入：优先选中该校区（`App.tsx:2311-2313` 的 classroomInitCampus）
    LaunchedEffect(state.classroomMeta, initialCampus) {
        val meta = state.classroomMeta ?: return@LaunchedEffect
        if (initialCampus.isBlank()) return@LaunchedEffect
        if (meta.campus.contains(initialCampus)) {
            val preferred = meta.buildings.firstOrNull { it.contains(initialCampus) }
                ?: meta.buildings.firstOrNull()
            if (preferred != null) selectedBuilding = preferred
        }
    }
    val dark = LocalIsDark.current
    val ink = if (dark) CCDarkColor.Ink else CCColor.Ink
    val grey = if (dark) CCDarkColor.Grey else CCColor.Grey

    LaunchedEffect(state.classroomMeta?.campus, selectedBuilding, selectedDate) {
        val campus = state.classroomMeta?.campus.orEmpty()
        if (campus.isNotBlank() && selectedBuilding.isNotBlank()) {
            repository.queryFreeClassrooms(campus, selectedBuilding, selectedDate)
        }
    }

    val freeAtSlot = remember(state.classroomDay, selectedSlot) {
        state.classroomDay?.items.orEmpty()
            .filter { it.freeSlots.getOrElse(selectedSlot) { false } }
            .groupBy { ClassroomParser.extractFloor(it.classroom) }
            .entries
            .sortedBy { it.key.order }
    }

    LazyColumn(
        contentPadding = PaddingValues(horizontal = CCSpace.Side, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        if (state.classroomError != null) {
            item {
                AuthBannerCard(
                    message = state.classroomError,
                    buttonLabel = if (state.classroomAuthRequired) "去认证空闲教室" else "重试",
                    onAction = {
                        if (state.classroomAuthRequired) onLogin()
                        else scope.launch { repository.loadClassroomMeta() }
                    },
                )
            }
        }

        val meta = state.classroomMeta
        if (meta == null) {
            item {
                SolidCard(modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text("空闲教室直连查询", fontWeight = FontWeight.Bold, fontSize = 16.sp, color = ink)
                        Text(
                            "支持开元/西苑各教学楼 5 大节次并发查询，自动计算连空时段与楼层分组。",
                            fontSize = 13.sp,
                            color = grey,
                        )
                        Button(
                            onClick = onLogin,
                            shape = RoundedCornerShape(CCRadius.Tile),
                            colors = ButtonDefaults.buttonColors(containerColor = CCColor.Iris),
                        ) {
                            Text("认证并加载教学楼")
                        }
                    }
                }
            }
        } else {
            item {
                SolidCard(modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            // 日期选择：今天 / 明天 / 后天（参考端 `Classrooms.tsx:297` 的 LiquidSegmented，size=sm）
                            CCSegmented(
                                options = listOf(0 to "今天", 1 to "明天", 2 to "后天"),
                                selected = dateOffset,
                                onSelect = { dateOffset = it },
                                modifier = Modifier.width(196.dp),
                                size = CCSegmentSize.Sm,
                            )
                        }
                        Row(
                            modifier = Modifier.horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            ClassroomParser.SLOTS.forEach { slot ->
                                FilterChip(
                                    selected = selectedSlot == slot.index,
                                    onClick = { selectedSlot = slot.index },
                                    label = { Text("${slot.shortLabel}节") },
                                )
                            }
                        }
                        Row(
                            modifier = Modifier.horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            meta.buildings.forEach { b ->
                                FilterChip(
                                    selected = selectedBuilding == b,
                                    onClick = { selectedBuilding = b },
                                    label = { Text(b) },
                                )
                            }
                        }
                    }
                }
            }

            if (state.classroomBusy && freeAtSlot.isEmpty()) {
                item { Text("正在并发查询 5 个节次的空闲教室…", color = grey, fontSize = 13.sp) }
            } else if (freeAtSlot.isEmpty()) {
                item {
                    SolidCard(modifier = Modifier.fillMaxWidth()) {
                        Box(Modifier.padding(20.dp)) {
                            Text("该教学楼在所选节次暂无空闲教室", color = grey, fontSize = 14.sp)
                        }
                    }
                }
            } else {
                freeAtSlot.forEach { (floor, rooms) ->
                    item(key = "fl-${floor.order}") {
                        Text(
                            text = "${floor.label} · ${rooms.size} 间空闲",
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = grey,
                        )
                    }
                    items(rooms, key = { "${it.building}:${it.classroom}" }) { room ->
                        val run = ClassroomParser.describeFreeRun(room.freeSlots, selectedSlot)
                        SolidCard(modifier = Modifier.fillMaxWidth()) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(14.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                    Text(
                                        text = ClassroomParser.compactClassroomName(room.building, room.classroom),
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 16.sp,
                                        color = ink,
                                    )
                                    Text(
                                        text = listOfNotNull(
                                            run.label,
                                            room.seat.takeIf { it > 0 }?.let { "${it}座" },
                                        ).joinToString(" · "),
                                        fontSize = 12.5.sp,
                                        color = grey,
                                    )
                                }
                                Surface(
                                    color = if (run.spanCount >= 2) CCColor.AvailableBg else CCColor.IrisTint,
                                    shape = RoundedCornerShape(CCRadius.Full),
                                ) {
                                    Text(
                                        text = run.shortLabel,
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = if (run.spanCount >= 2) CCColor.AvailableText else CCColor.Iris,
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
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
