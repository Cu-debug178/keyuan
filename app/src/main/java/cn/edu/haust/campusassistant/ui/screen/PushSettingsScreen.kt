package cn.edu.haust.campusassistant.ui.screen

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.widget.Toast
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import cn.edu.haust.campusassistant.Campus
import cn.edu.haust.campusassistant.PushCenter
import cn.edu.haust.campusassistant.PushRuntime
import cn.edu.haust.campusassistant.core.datastore.PushPrefs
import cn.edu.haust.campusassistant.core.datastore.UserPreferences
import cn.edu.haust.campusassistant.core.design.component.CCActionOption
import cn.edu.haust.campusassistant.core.design.component.CCActionSheet
import cn.edu.haust.campusassistant.core.design.component.CCFloatingCta
import cn.edu.haust.campusassistant.core.design.component.CCGlassButton
import cn.edu.haust.campusassistant.core.design.component.CCGlassSize
import cn.edu.haust.campusassistant.core.design.component.CCGlassVariant
import cn.edu.haust.campusassistant.core.design.component.CCPageHeader
import cn.edu.haust.campusassistant.core.design.component.CCSettingGroupLabel
import cn.edu.haust.campusassistant.core.design.component.CCSwitch
import cn.edu.haust.campusassistant.core.design.icon.CCIcons
import cn.edu.haust.campusassistant.core.design.theme.LocalHaptics
import cn.edu.haust.campusassistant.core.design.theme.LocalIsDark
import cn.edu.haust.campusassistant.core.design.theme.LocalReducedMotion
import cn.edu.haust.campusassistant.core.design.token.CCColor
import cn.edu.haust.campusassistant.core.design.token.CCDarkColor
import cn.edu.haust.campusassistant.core.design.token.CCMotion
import cn.edu.haust.campusassistant.core.design.token.CCRadius
import cn.edu.haust.campusassistant.core.design.token.CCSpace
import cn.edu.haust.campusassistant.feature.study.PushSchedule
import cn.edu.haust.campusassistant.ui.screen.campus

/**
 * 推送与提醒设置页 —— 逐块对照参考端 `components/PushSettingsView.tsx`（686 行）。
 *
 * ## 七个区块（顺序与文案一致）
 * 0. 总开关卡（开启安卓原生推送 + 下一条胶囊）
 * 1. 自动勿扰（自动勿扰 / 自动静音震动 / 声音模式 / 提前开启 / 下课后延迟恢复）
 * 2. 课前提醒（课程提醒 / 提前提醒时间 / 通知样式 / 岛上缩略态）
 * 3. 课程实时活动（实时活动按钮 / 上课中实时活动 / 课间提醒）
 * 4. 明日课程（睡前提醒 / 提醒时间）
 * 5. 校园通知与待办（午报 / 午报时间 / 考试倒计时 / 学习通作业 / 低电量 / 低电量阈值 / 每日早报 / 早报时间）
 * 6. 系统权限与保活（仅 supported 显示：通知 / 后台运行 / 精准闹钟 / 10 秒定时测试 / 测试通知午报 / 从最近任务隐藏）
 * 底部悬浮 CTA「测试实时活动」+ 统一选择抽屉。
 *
 * ## 未接通项（如实标注，不伪造成功）
 * - 「测试实时活动」：显示课前倒计时和上课进度，按通知能力选择实况胶囊或通知栏进度。
 * - 「测试通知午报」：只汇总本机已缓存的真实校园通知；缓存为空时如实提示未发送。
 * - 低电量预警：首页空调/宿舍电费尚无数据源，开关可保存偏好，但不会触发假通知。
 */
@Composable
fun PushSettingsScreen(
    onBack: () -> Unit,
    onToast: (String) -> Unit = {},
    onOpenNotificationSettings: () -> Unit = {},
) {
    val app = campus()
    val context = app
    val scope = rememberCoroutineScope()
    val dark = LocalIsDark.current
    val ink = if (dark) CCDarkColor.Ink else CCColor.Ink
    val grey = if (dark) CCDarkColor.Grey else CCColor.Grey
    val faint = if (dark) CCDarkColor.Faint else CCColor.Faint
    val sheetBg = if (dark) CCDarkColor.Card else CCColor.Card

    val prefsState by app.prefs.preferences.collectAsState(initial = UserPreferences())
    val prefs = prefsState.pushPrefs
    val studyState by app.study.state.collectAsState()

    var status by remember { mutableStateOf(PushCenter.currentStatus(context)) }
    var busy by remember { mutableStateOf(false) }
    var picker by remember { mutableStateOf<String?>(null) }
    var nextText by remember { mutableStateOf<String?>(null) }
    var scheduledCount by remember { mutableStateOf(status.scheduledCount) }

    fun refresh() {
        status = PushCenter.currentStatus(context)
    }

    fun refreshNext(currentPrefs: PushPrefs) {
        val now = System.currentTimeMillis()
        val table = studyState.courses.takeIf { it.courses.isNotEmpty() }
        val week = if (table != null) {
            cn.edu.haust.campusassistant.feature.study.BellSchedule.resolveCurrentWeekOrNull(
                prefsState.weekAnchorWeek, prefsState.weekAnchorMonday,
            ) ?: 0
        } else 0
        val items = PushSchedule.build(table, week, studyState.exams.exams, studyState.chaoxing, currentPrefs, now)
        val live = PushSchedule.buildLiveSessions(table, week, currentPrefs, now)
        val next = PushSchedule.earliest(items, live, currentPrefs, now)
        nextText = next?.let { "${PushSchedule.formatNextTrigger(it.triggerAt, now)} · ${it.title}" }
    }

    suspend fun patch(next: PushPrefs) {
        app.prefs.setPushPrefs(next)
        val res = withContext(Dispatchers.IO) {
            PushCenter.sync(
                context,
                next,
                prefsState.weekAnchorWeek,
                prefsState.weekAnchorMonday,
            )
        }
        scheduledCount = res.scheduled
        refresh()
        refreshNext(next)
    }

    LaunchedEffect(prefs, studyState.courses, studyState.exams, studyState.chaoxing, prefsState.weekAnchorMonday) {
        refreshNext(prefs)
    }
    val onResume by rememberUpdatedState(newValue = {
        refresh()
        scheduledCount = status.scheduledCount
        refreshNext(prefs)
    })

    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) onResume()
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    // ── 交互逻辑（与 PushSettingsView.tsx 的 handle* 一一对应）──────────────
    /**
     * #07：先走系统运行时权限弹窗（Android 13+），用户拒绝后才回退到设置页引导。
     * 参考端 `PushSettingsView.handleMasterToggle` 调 `requestNativePushPermission()` 同义。
     */
    suspend fun ensureNotificationPermission(): Boolean {
        val granted = runCatching { app.requestNotificationPermission() }.getOrDefault(false)
        refresh()
        return granted && PushCenter.currentStatus(context).let { it.notificationsEnabled && it.permissionGranted }
    }

    fun handleMasterToggle(want: Boolean) {
        if (busy) return
        scope.launch {
            if (!want) {
                patch(prefs.copy(enabled = false))
                onToast("已关闭本地原生推送")
                return@launch
            }
            busy = true
            try {
                if (!ensureNotificationPermission()) {
                    onToast("请先在系统设置中允许科小喵发送通知")
                    PushRuntime.openNotificationSettings(context)
                    return@launch
                }
                patch(prefs.copy(enabled = true))
                onToast("已开启原生推送，正在自动排程提醒")
            } finally {
                busy = false
            }
        }
    }

    fun handleAutoDndToggle(next: Boolean) {
        if (next && !status.dndAccessGranted) {
            onToast("请先授予「勿扰权限」，授权后上课将自动静音")
            PushRuntime.openDndSettings(context)
            return
        }
        scope.launch {
            patch(prefs.copy(autoDnd = next))
            onToast(if (next) "已开启上课自动勿扰（下课自动恢复）" else "已关闭上课自动勿扰")
        }
    }

    fun handleLivePreview() {
        scope.launch {
            if (!ensureNotificationPermission()) {
                onToast("通知权限未开启，请先授权")
                PushRuntime.openNotificationSettings(context)
                return@launch
            }
            cn.edu.haust.campusassistant.CoursePushRuntime.startPreview(context)
            onToast("实况预览已启动（前 20 秒课前倒计时，后 40 秒上课进度条）")
        }
    }

    fun handleNoticeDigestTest() {
        scope.launch {
            if (!ensureNotificationPermission()) {
                onToast("通知权限未开启，请先授权")
                PushRuntime.openNotificationSettings(context)
                return@launch
            }
            val count = withContext(Dispatchers.IO) { PushCenter.testNoticeDigest(context) }
            if (count > 0) onToast("已拉取并推送 $count 条通知汇总")
            else if (count == 0) onToast("午报测试通知已发送，请查看通知栏")
            else onToast("午报测试发送失败，请检查网络与通知权限")
        }
    }

    fun handleDelayedAlarmTest() {
        scope.launch {
            if (!ensureNotificationPermission()) {
                onToast("通知权限未开启，请先授权")
                PushRuntime.openNotificationSettings(context)
                return@launch
            }
            val perm = PushCenter.currentStatus(context)
            val ok = PushRuntime.scheduleDelayedTest(context, 10)
            if (ok) {
                onToast(
                    if (perm.exactAlarmAllowed) "已预约 10 秒后强唤醒定时测试，现在可锁屏或退回桌面验证"
                    else "已预约 10 秒后测试（未开启精准闹钟，建议同时授权精准闹钟）",
                )
            } else {
                onToast("定时测试预约失败，请检查通知与精确闹钟权限")
            }
        }
    }

    fun handleHideFromRecents(next: Boolean) {
        PushRuntime.setHideFromRecents(context, next)
        refresh()
        onToast(if (next) "已开启：退后台后自动隐藏最近任务卡片，防一键清理误杀" else "已关闭：恢复在最近任务列表显示科小喵卡片")
    }

    val activeCount = maxOf(scheduledCount, status.scheduledCount)
    val enabled = prefs.enabled
    val soundModeLabel = if (prefs.soundMode == PushPrefs.SOUND_VIBRATE) "震动" else "静音"
    val chipLabel = when (prefs.liveChipMode) {
        PushPrefs.CHIP_ROOM -> "地点"
        PushPrefs.CHIP_COURSE -> "课程名"
        else -> "倒计时"
    }

    // ── 抽屉配置（10 个 picker，逐项对照 sheetConfig）────────────────────
    fun sheetOptions(key: String): List<CCActionOption<Any>> = when (key) {
        "soundMode" -> listOf(
            CCActionOption(PushPrefs.SOUND_SILENT, "静音", "将媒体与铃声均置为静音"),
            CCActionOption(PushPrefs.SOUND_VIBRATE, "震动", "媒体静音，来电与提醒保持震动"),
        )
        "quietLead", "quietDelay" -> listOf(0, 5, 10).map { CCActionOption<Any>(it, "$it 分钟") }
        "courseLead" -> listOf(10, 15, 20, 30).map { CCActionOption<Any>(it, "$it 分钟") }
        "notifStyle" -> listOf(
            CCActionOption<Any>("live", "实时活动", "状态栏实况胶囊 + 课前倒计时 + 上课进度条"),
            CCActionOption<Any>("standard", "普通通知", "仅在课前弹出一次性标准系统通知"),
        )
        "chipMode" -> listOf(
            CCActionOption<Any>(PushPrefs.CHIP_COUNTDOWN, "倒计时", "例如：15分钟"),
            CCActionOption<Any>(PushPrefs.CHIP_ROOM, "地点", "例如：公教1-201"),
            CCActionOption<Any>(PushPrefs.CHIP_COURSE, "课程名", "例如：高等数学"),
        )
        "bedtimeTime" -> listOf("21:00", "21:30", "22:00", "22:30").map { CCActionOption<Any>(it, it) }
        "powerThreshold" -> listOf(5, 10, 15, 20).map { CCActionOption<Any>(it, "$it 度") }
        "digestTime" -> listOf("07:00", "07:30", "08:00").map { CCActionOption<Any>(it, it) }
        "noticeDigestTime" -> listOf("12:00", "18:00", "21:00").map { CCActionOption<Any>(it, it) }
        else -> emptyList()
    }
    val sheetTitle: String = when (picker) {
        "soundMode" -> "上课声音模式"
        "quietLead" -> "提前开启"
        "quietDelay" -> "下课后延迟恢复"
        "courseLead" -> "提前提醒时间"
        "notifStyle" -> "通知样式"
        "chipMode" -> "岛上缩略态"
        "bedtimeTime" -> "睡前提醒时间"
        "powerThreshold" -> "低电量预警阈值"
        "digestTime" -> "每日早报时间"
        "noticeDigestTime" -> "校园通知午报时间"
        else -> ""
    }
    val sheetSubtitle: String? = when (picker) {
        "soundMode" -> "上课时自动切换的系统声音状态"
        "quietLead" -> "开课前提前进入勿扰 / 静音状态"
        "quietDelay" -> "下课后稍作延迟再恢复原有音量与勿扰状态"
        "courseLead" -> "上课前弹出实况胶囊或通知的提前时长"
        "chipMode" -> "状态栏实况胶囊上展示的核心短文本"
        "bedtimeTime" -> "次日有课时提醒检查并设置闹钟"
        "powerThreshold" -> "宿舍或空调剩余电量低于该值时立即提醒"
        "noticeDigestTime" -> "汇总过去 24 小时新发布的全校/教务/学院通知"
        else -> null
    }
    val sheetValue: Any? = when (picker) {
        "soundMode" -> prefs.soundMode
        "quietLead" -> prefs.quietLeadMinutes
        "quietDelay" -> prefs.quietDelayRestoreMinutes
        "courseLead" -> prefs.courseLeadMinutes
        "notifStyle" -> if (prefs.liveCourse) "live" else "standard"
        "chipMode" -> prefs.liveChipMode
        "bedtimeTime" -> prefs.bedtimeTime
        "powerThreshold" -> prefs.powerThresholdKwh
        "digestTime" -> prefs.digestTime
        "noticeDigestTime" -> prefs.noticeDigestTime
        else -> null
    }

    Box(modifier = Modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = CCSpace.Side)
                .padding(top = 68.dp, bottom = 96.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            // ── 总开关卡 ────────────────────────────────────────────────
            PushGroup(title = null, dimmed = false, dark = dark) {
                Column {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("开启安卓原生推送", color = ink, fontSize = 15.5.sp, fontWeight = FontWeight.Medium)
                            Spacer(Modifier.height(2.dp))
                            Text(
                                text = when {
                                    prefs.enabled && activeCount > 0 -> "已排程 $activeCount 项提醒 · 零服务器纯本地运行"
                                    prefs.enabled -> "已开启 · 同步课表与待办后自动排程"
                                    else -> "纯本地系统通知与实况胶囊，支持重启自动恢复"
                                },
                                color = grey,
                                fontSize = 12.8.sp,
                                lineHeight = 17.sp,
                            )
                        }
                        Spacer(Modifier.width(10.dp))
                        CCSwitch(
                            checked = prefs.enabled,
                            onChange = { handleMasterToggle(it) },
                            label = "开启安卓原生推送",
                            enabled = !busy,
                        )
                    }
                    if (prefs.enabled && !nextText.isNullOrBlank()) {
                        Box(
                            Modifier
                                .fillMaxWidth()
                                .height(0.6.dp)
                                .background(if (dark) Color(0x12FFFFFF) else CCColor.Hairline),
                        )
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(if (dark) Color(0x08FFFFFF) else Color(0x050F172A))
                                .padding(horizontal = 16.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                "下一条",
                                color = if (dark) CCDarkColor.Iris else CCColor.Iris,
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(CCRadius.Full))
                                    .background(if (dark) CCDarkColor.IrisTint else CCColor.IrisTint)
                                    .padding(horizontal = 8.dp, vertical = 2.dp),
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = nextText.orEmpty(),
                                color = grey,
                                fontSize = 12.5.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f),
                            )
                        }
                    }
                }
            }

            // ── 分组 1：自动勿扰 ────────────────────────────────────────
            PushGroup(title = "自动勿扰", dimmed = !enabled, dark = dark) {
                PushSwitchRow(
                    title = "自动勿扰",
                    checked = prefs.autoDnd,
                    enabled = enabled,
                    onChange = { handleAutoDndToggle(it) },
                )
                PushDivider(dark)
                PushSwitchRow(
                    title = "自动静音 / 震动",
                    description = "上课时静音媒体，下课恢复原音量；课中手动调整会保留",
                    checked = prefs.autoMuteMedia,
                    enabled = enabled,
                    onChange = { scope.launch { patch(prefs.copy(autoMuteMedia = it)) } },
                )
                PushDivider(dark)
                PushPickerRow(
                    title = "上课声音模式",
                    value = soundModeLabel,
                    enabled = enabled,
                    chevrons = true,
                    onClick = { picker = "soundMode" },
                )
                PushDivider(dark)
                PushPickerRow(
                    title = "提前开启",
                    value = "${prefs.quietLeadMinutes} 分钟",
                    enabled = enabled,
                    onClick = { picker = "quietLead" },
                )
                PushDivider(dark)
                PushPickerRow(
                    title = "下课后延迟恢复",
                    value = "${prefs.quietDelayRestoreMinutes} 分钟",
                    enabled = enabled,
                    onClick = { picker = "quietDelay" },
                )
            }

            // ── 分组 2：课前提醒 ────────────────────────────────────────
            PushGroup(title = "课前提醒", dimmed = !enabled, dark = dark) {
                PushSwitchRow(
                    title = "课程提醒",
                    checked = prefs.course,
                    enabled = enabled,
                    onChange = { scope.launch { patch(prefs.copy(course = it)) } },
                )
                PushDivider(dark)
                PushPickerRow(
                    title = "提前提醒时间",
                    value = "${prefs.courseLeadMinutes} 分钟",
                    enabled = enabled && prefs.course,
                    onClick = { picker = "courseLead" },
                )
                PushDivider(dark)
                PushPickerRow(
                    title = "通知样式",
                    value = if (prefs.liveCourse) "实时活动" else "普通通知",
                    enabled = enabled && prefs.course,
                    chevrons = true,
                    onClick = { picker = "notifStyle" },
                )
                PushDivider(dark)
                PushPickerRow(
                    title = "岛上缩略态",
                    value = chipLabel,
                    enabled = enabled && prefs.course && prefs.liveCourse,
                    chevrons = true,
                    onClick = { picker = "chipMode" },
                )
            }

            // ── 分组 3：课程实时活动 ────────────────────────────────────
            val liveEnabled = enabled && prefs.course && prefs.liveCourse
            PushGroup(title = "课程实时活动", dimmed = !liveEnabled, dark = dark) {
                PushSwitchRow(
                    title = "实时活动按钮",
                    description = "显示取消提醒和课程勿扰按钮",
                    checked = prefs.showLiveActions,
                    enabled = liveEnabled,
                    onChange = { scope.launch { patch(prefs.copy(showLiveActions = it)) } },
                )
                PushDivider(dark)
                PushSwitchRow(
                    title = "上课中实时活动",
                    description = "开启后会用实时活动进度条提醒距离最近课间或下课还有多久",
                    checked = prefs.duringClassLive,
                    enabled = liveEnabled,
                    onChange = { scope.launch { patch(prefs.copy(duringClassLive = it)) } },
                )
                PushDivider(dark)
                PushSwitchRow(
                    title = "课间提醒",
                    description = "开启后会在课间用实时活动提醒你还有多久上课",
                    checked = prefs.breakLive,
                    enabled = liveEnabled && prefs.duringClassLive,
                    onChange = { scope.launch { patch(prefs.copy(breakLive = it)) } },
                )
                // PushSettingsView.tsx:521-545：API36 实时更新权限入口 + 旧款小米焦点通知说明。
                if (status.supportsPromotedCapsule) {
                    PushDivider(dark)
                    PushLinkRow(
                        title = "超级岛 / 实时更新权限",
                        description = if (status.liveUpdatesAllowed) {
                            "已开启，课程倒计时与上课进度可直接上岛显示"
                        } else {
                            "未开启时将退化为普通通知，点此去系统设置开启「实时更新 / 焦点通知」"
                        },
                        value = if (status.liveUpdatesAllowed) "已开启" else "去开启",
                        enabled = liveEnabled,
                        onClick = { PushRuntime.openNotificationSettings(context) },
                    )
                }
                if (status.xiaomiFocusLegacyNote) {
                    PushDivider(dark)
                    Column(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(2.dp),
                    ) {
                        Text("小米低版本焦点通知说明", color = ink.copy(alpha = if (liveEnabled) 1f else 0.45f), fontSize = 15.2.sp, fontWeight = FontWeight.Medium)
                        Text(
                            "当前为 Android 15 及以下，小米私有焦点通知需企业白名单；已附带兼容参数并自动降级为常驻进度通知",
                            color = grey.copy(alpha = if (liveEnabled) 1f else 0.45f),
                            fontSize = 12.5.sp,
                            lineHeight = 17.sp,
                        )
                    }
                }
            }

            // ── 分组 4：明日课程 ────────────────────────────────────────
            PushGroup(title = "明日课程", dimmed = !enabled, dark = dark) {
                PushSwitchRow(
                    title = "睡前提醒",
                    description = "第二天有课时，在你设置的时间提醒你检查闹钟",
                    checked = prefs.bedtime,
                    enabled = enabled,
                    onChange = { scope.launch { patch(prefs.copy(bedtime = it)) } },
                )
                PushDivider(dark)
                PushPickerRow(
                    title = "提醒时间",
                    value = prefs.bedtimeTime,
                    enabled = enabled && prefs.bedtime,
                    onClick = { picker = "bedtimeTime" },
                )
            }

            // ── 分组 5：校园通知与待办 ──────────────────────────────────
            PushGroup(title = "校园通知与待办", dimmed = !enabled, dark = dark) {
                PushSwitchRow(
                    title = "校园通知午报（过去 24h）",
                    description = "定时后台汇总全校、新闻、教务处与订阅学院新通知",
                    checked = prefs.noticeDigest,
                    enabled = enabled,
                    onChange = { scope.launch { patch(prefs.copy(noticeDigest = it)) } },
                )
                PushDivider(dark)
                PushPickerRow(
                    title = "午报推送时间",
                    value = prefs.noticeDigestTime,
                    enabled = enabled && prefs.noticeDigest,
                    onClick = { picker = "noticeDigestTime" },
                )
                PushDivider(dark)
                PushSwitchRow(
                    title = "考试倒计时提醒",
                    description = "教务考试与学习通考试，考前 1 天及 1 小时提醒",
                    checked = prefs.exam,
                    enabled = enabled,
                    onChange = { scope.launch { patch(prefs.copy(exam = it)) } },
                )
                PushDivider(dark)
                PushSwitchRow(
                    title = "学习通作业截止提醒",
                    description = "未提交作业截止前 24 小时与 2 小时自动提醒",
                    checked = prefs.chaoxing,
                    enabled = enabled,
                    onChange = { scope.launch { patch(prefs.copy(chaoxing = it)) } },
                )
                PushDivider(dark)
                PushSwitchRow(
                    title = "低电量预警",
                    description = "宿舍或空调剩余电量低于阈值时即时弹窗（24h 内防重复）",
                    checked = prefs.power,
                    enabled = enabled,
                    onChange = { scope.launch { patch(prefs.copy(power = it)) } },
                )
                PushDivider(dark)
                PushPickerRow(
                    title = "低电量预警阈值",
                    value = "${prefs.powerThresholdKwh} 度",
                    enabled = enabled && prefs.power,
                    onClick = { picker = "powerThreshold" },
                )
                PushDivider(dark)
                PushSwitchRow(
                    title = "每日早报",
                    description = "每天定时汇总今日课程数、第一节课教室与近期考试",
                    checked = prefs.digest,
                    enabled = enabled,
                    onChange = { scope.launch { patch(prefs.copy(digest = it)) } },
                )
                PushDivider(dark)
                PushPickerRow(
                    title = "每日早报时间",
                    value = prefs.digestTime,
                    enabled = enabled && prefs.digest,
                    onClick = { picker = "digestTime" },
                )
            }

            // ── 分组 6：系统权限与保活 ──────────────────────────────────
            val allReady = status.notificationsEnabled && status.exactAlarmAllowed && status.ignoringBatteryOptimizations
            PushGroup(title = null, dimmed = false, dark = dark) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 14.dp),
                ) {
                    Text("系统权限与保活", color = ink, fontSize = 15.5.sp, fontWeight = FontWeight.Medium)
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = if (allReady) "通知、精准闹钟与后台保活均已就绪，提醒将准点送达"
                        else "请同时开启「精准闹钟」与「后台运行」，避免锁屏休眠时提醒延迟",
                        color = grey,
                        fontSize = 12.8.sp,
                        lineHeight = 17.sp,
                    )
                }
                PushDivider(dark)
                PushSwitchRow(
                    title = "从最近任务隐藏",
                    description = "退后台后自动隐藏多任务卡片，防止一键清理误杀闹钟与实况",
                    checked = status.hideFromRecents,
                    enabled = true,
                    onChange = { handleHideFromRecents(it) },
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 6.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    PushPillButton(
                        text = if (status.notificationsEnabled) "通知已开启" else "去开启通知",
                        modifier = Modifier.weight(1f),
                        onClick = { PushRuntime.openNotificationSettings(context) },
                    )
                    PushPillButton(
                        text = if (status.ignoringBatteryOptimizations) "后台已放行" else "放行后台运行",
                        modifier = Modifier.weight(1f),
                        onClick = { PushRuntime.openBatterySettings(context) },
                    )
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 2.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    PushPillButton(
                        text = if (status.exactAlarmAllowed) "精准闹钟已开启" else "授权精准闹钟",
                        modifier = Modifier.weight(1f),
                        onClick = { PushRuntime.openExactAlarmSettings(context) },
                    )
                    PushPillButton(
                        text = "10秒定时测试",
                        modifier = Modifier.weight(1f),
                        onClick = { handleDelayedAlarmTest() },
                    )
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 2.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    PushPillButton(
                        text = "测试通知午报",
                        modifier = Modifier.weight(1f),
                        onClick = { handleNoticeDigestTest() },
                    )
                }
                Spacer(Modifier.height(6.dp))
            }
        }

        // ── 吸顶页头 ────────────────────────────────────────────────────
        CCPageHeader(
            title = "推送与提醒",
            subtitle = null,
            onBack = onBack,
            modifier = Modifier
                .align(Alignment.TopCenter)
                .fillMaxWidth()
                .padding(horizontal = CCSpace.Side, vertical = 6.dp),
        )

        // ── 底部悬浮 CTA「测试实时活动」─────────────────────────────────
        CCFloatingCta(
            label = "测试实时活动",
            onClick = { handleLivePreview() },
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(horizontal = CCSpace.Side, vertical = 14.dp),
        )
    }

    // ── 统一底部选择抽屉 ────────────────────────────────────────────────
    val opts = if (picker != null) sheetOptions(picker!!) else emptyList()
    CCActionSheet(
        open = picker != null && opts.isNotEmpty(),
        title = sheetTitle,
        subtitle = sheetSubtitle,
        options = opts,
        value = sheetValue ?: "",
        onSelect = { v ->
            val key = picker
            val next: PushPrefs = when (key) {
                "soundMode" -> prefs.copy(soundMode = v as String)
                "quietLead" -> prefs.copy(quietLeadMinutes = v as Int)
                "quietDelay" -> prefs.copy(quietDelayRestoreMinutes = v as Int)
                "courseLead" -> prefs.copy(courseLeadMinutes = v as Int)
                "notifStyle" -> prefs.copy(liveCourse = v == "live")
                "chipMode" -> prefs.copy(liveChipMode = v as String)
                "bedtimeTime" -> prefs.copy(bedtimeTime = v as String)
                "powerThreshold" -> prefs.copy(powerThresholdKwh = v as Int)
                "digestTime" -> prefs.copy(digestTime = v as String)
                "noticeDigestTime" -> prefs.copy(noticeDigestTime = v as String)
                else -> prefs
            }
            scope.launch { patch(next) }
        },
        onClose = { picker = null },
    )
}

// ══════════════════════════════════════════════════════════════════════════
//  小部件（对应 `.sd-group` / `.sd-card` / `.sd-row`）
// ══════════════════════════════════════════════════════════════════════════

@Composable
private fun PushGroup(
    title: String?,
    dimmed: Boolean,
    dark: Boolean,
    content: @Composable androidx.compose.foundation.layout.ColumnScope.() -> Unit,
) {
    val reduced = LocalReducedMotion.current
    val groupAlpha by animateFloatAsState(
        targetValue = if (dimmed) 0.48f else 1f,
        animationSpec = tween(CCMotion.duration(180, reduced)),
        label = "pushGroupAlpha",
    )
    val shape = RoundedCornerShape(22.dp)
    val cardBg = if (dark) Color(0xFF141519) else CCColor.Card
    val cardBorder = if (dark) Color(0x14FFFFFF) else Color(0x0A0F172A)
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        if (title != null) CCSettingGroupLabel(title)
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .graphicsLayer { alpha = groupAlpha }
                .clip(shape)
                .background(cardBg, shape)
                .border(1.dp, cardBorder, shape),
        ) {
            Column(
                modifier = Modifier.fillMaxWidth(),
                content = content,
            )
        }
    }
}

@Composable
private fun PushSwitchRow(
    title: String,
    checked: Boolean,
    enabled: Boolean,
    onChange: (Boolean) -> Unit,
    description: String? = null,
) {
    val dark = LocalIsDark.current
    val ink = if (dark) CCDarkColor.Ink else CCColor.Ink
    val grey = if (dark) CCDarkColor.Grey else CCColor.Grey
    val alpha = if (enabled) 1f else 0.45f
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(title, color = ink.copy(alpha = alpha), fontSize = 15.2.sp, fontWeight = FontWeight.Medium)
            if (!description.isNullOrBlank()) {
                Spacer(Modifier.height(2.dp))
                Text(description, color = grey.copy(alpha = alpha), fontSize = 12.5.sp, lineHeight = 17.sp)
            }
        }
        Spacer(Modifier.width(10.dp))
        CCSwitch(checked = checked, onChange = onChange, label = title, enabled = enabled)
    }
}

@Composable
private fun PushPickerRow(
    title: String,
    value: String,
    enabled: Boolean,
    onClick: () -> Unit,
    chevrons: Boolean = false,
) {
    val dark = LocalIsDark.current
    val reduced = LocalReducedMotion.current
    val haptics = LocalHaptics.current
    val ink = if (dark) CCDarkColor.Ink else CCColor.Ink
    val grey = if (dark) CCDarkColor.Grey else CCColor.Grey
    val faint = if (dark) CCDarkColor.Faint else CCColor.Faint
    val alpha = if (enabled) 1f else 0.45f
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val rowBg by animateColorAsState(
        targetValue = if (pressed && enabled) {
            if (dark) Color(0x14FFFFFF) else Color(0x0A0F172A)
        } else {
            Color.Transparent
        },
        animationSpec = tween(CCMotion.duration(120, reduced)),
        label = "pushPickerBg",
    )
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(rowBg)
            .clickable(interactionSource = interaction, indication = null, enabled = enabled) {
                haptics.light()
                onClick()
            }
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = title,
            color = ink.copy(alpha = alpha),
            fontSize = 15.2.sp,
            fontWeight = FontWeight.Medium,
            modifier = Modifier.weight(1f),
        )
        Text(
            text = value,
            color = grey.copy(alpha = alpha),
            fontSize = 13.5.sp,
            style = androidx.compose.ui.text.TextStyle(fontFeatureSettings = "tnum"),
        )
        Spacer(Modifier.width(4.dp))
        if (chevrons) {
            val chevronColor = faint.copy(alpha = alpha)
            Canvas(modifier = Modifier.size(14.dp)) {
                val w = this.size.width
                val h = this.size.height
                val stroke = Stroke(width = 1.5.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
                val upPath = Path().apply {
                    moveTo(w * 0.25f, h * 0.40f)
                    lineTo(w * 0.50f, h * 0.16f)
                    lineTo(w * 0.75f, h * 0.40f)
                }
                val downPath = Path().apply {
                    moveTo(w * 0.25f, h * 0.60f)
                    lineTo(w * 0.50f, h * 0.84f)
                    lineTo(w * 0.75f, h * 0.60f)
                }
                drawPath(upPath, color = chevronColor, style = stroke)
                drawPath(downPath, color = chevronColor, style = stroke)
            }
        } else {
            Icon(
                imageVector = CCIcons.Arrow,
                contentDescription = null,
                tint = faint.copy(alpha = alpha),
                modifier = Modifier.size(15.dp),
            )
        }
    }
}

@Composable
private fun PushDivider(dark: Boolean) {
    Box(
        Modifier
            .fillMaxWidth()
            .padding(start = 16.dp)
            .height(0.6.dp)
            .background(if (dark) CCDarkColor.Hairline else CCColor.Hairline),
    )
}

@Composable
private fun PushLinkRow(
    title: String,
    description: String,
    value: String,
    enabled: Boolean,
    onClick: () -> Unit,
) {
    val dark = LocalIsDark.current
    val ink = if (dark) CCDarkColor.Ink else CCColor.Ink
    val grey = if (dark) CCDarkColor.Grey else CCColor.Grey
    val faint = if (dark) CCDarkColor.Faint else CCColor.Faint
    val haptics = LocalHaptics.current
    val alpha = if (enabled) 1f else 0.45f
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(enabled = enabled) {
                haptics.light()
                onClick()
            }
            .padding(horizontal = 16.dp, vertical = 13.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(title, color = ink.copy(alpha = alpha), fontSize = 15.2.sp, fontWeight = FontWeight.Medium)
            Text(description, color = grey.copy(alpha = alpha), fontSize = 12.5.sp, lineHeight = 17.sp)
        }
        Spacer(Modifier.width(10.dp))
        Text(value, color = grey.copy(alpha = alpha), fontSize = 13.5.sp)
        Spacer(Modifier.width(4.dp))
        Icon(CCIcons.Arrow, contentDescription = null, tint = faint.copy(alpha = alpha), modifier = Modifier.size(15.dp))
    }
}

@Composable
private fun PushPillButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    CCGlassButton(
        onClick = { onClick() },
        modifier = modifier,
        variant = CCGlassVariant.Secondary,
        size = CCGlassSize.Sm,
        block = true,
        text = text,
    )
}
