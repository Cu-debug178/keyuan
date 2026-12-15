package cn.edu.haust.campusassistant.ui.screen

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import cn.edu.haust.campusassistant.BuildConfig
import cn.edu.haust.campusassistant.R
import cn.edu.haust.campusassistant.core.capability.CampusMedia
import cn.edu.haust.campusassistant.core.common.ChargeLiveIsland
import java.util.Locale
import java.util.concurrent.atomic.AtomicInteger
import cn.edu.haust.campusassistant.core.datastore.GlassMode
import cn.edu.haust.campusassistant.core.datastore.ThemeMode
import cn.edu.haust.campusassistant.core.datastore.UserPreferences
import cn.edu.haust.campusassistant.core.design.component.CCSettingDivider
import cn.edu.haust.campusassistant.core.design.component.CCSettingGroupLabel
import cn.edu.haust.campusassistant.core.design.component.CCSettingRow
import cn.edu.haust.campusassistant.core.design.component.CCSettingTone
import cn.edu.haust.campusassistant.core.design.component.SolidCard
import cn.edu.haust.campusassistant.core.design.component.CCSwitch
import cn.edu.haust.campusassistant.core.design.component.clickableNoRipple
import cn.edu.haust.campusassistant.core.design.icon.CCIcons
import cn.edu.haust.campusassistant.core.design.theme.LocalIsDark
import cn.edu.haust.campusassistant.core.design.token.CCColor
import cn.edu.haust.campusassistant.core.design.token.CCDarkColor
import cn.edu.haust.campusassistant.core.design.token.CCRadius
import cn.edu.haust.campusassistant.core.design.token.CCSpace
import cn.edu.haust.campusassistant.feature.study.CampusAuthTarget
import cn.edu.haust.campusassistant.feature.study.ChaoxingParser
import cn.edu.haust.campusassistant.feature.study.BellSchedule
import cn.edu.haust.campusassistant.ui.screen.home.CampusMapPois
import java.time.LocalDate
import java.time.LocalTime

/** 我的页子页 —— 对齐参考端 `ProfileSubPage`（`Profile.tsx:24`）。 */
enum class ProfileSubPage { ROOT, ABOUT, PRIVACY, SUPPORT, FEEDBACK, NOTIFICATIONS }

private const val QQ_GROUP_NAME = "科小喵校园助手交流群"
private const val QQ_GROUP_NUMBER = "1091433495"
private const val REPOSITORY = "asweopqvcbmbko-cmyk/kexiaomiao"
private const val HAUST_GUIDE_URL = "https://docs.qq.com/doc/DZlNsbmhTSXRuUURa"
const val RELEASE_WELCOME_VERSION = "0.3.4"

// ── 设计令牌：Profile 页面专用（`profile-system.css` 实测值）──────────────────

private object Pf {
    val canvasLight = Color(0xFFF2F4F8)
    val cardLight = Color(0xFFFFFFFF)
    val cardBorderLight = Color(0x0A0F172A)
    val fieldLight = Color(0xFFE7EBF2)
    val textLight = Color(0xFF151822)
    val secondaryLight = Color(0xFF687082)
    val mutedIconLight = Color(0xFF9AA2B2)
    val pressedLight = Color(0x0B0F172A)
    val accentLight = Color(0xFF5548D9)
    val badgeBgLight = Color(0x1C5548D9)
    val dangerLight = Color(0xFFD9364E)

    val canvasDark = Color(0xFF000000)
    val cardDark = Color(0xFF16171B)
    val cardBorderDark = Color(0x0FFFFFFF)
    val fieldDark = Color(0xFF1C1D22)
    val textDark = Color(0xFFF3F4F8)
    val secondaryDark = Color(0xFF8F94A3)
    val mutedIconDark = Color(0xFF686D7B)
    val pressedDark = Color(0x0FFFFFFF)
    val accentDark = Color(0xFFA69DFF)
    val badgeBgDark = Color(0x29A69DFF)
    val dangerDark = Color(0xFFFF6B81)
}

private data class PfPalette(
    val canvas: Color,
    val card: Color,
    val cardBorder: Color,
    val field: Color,
    val text: Color,
    val secondary: Color,
    val mutedIcon: Color,
    val accent: Color,
    val badgeBg: Color,
    val danger: Color,
    val online: Color,
)

@Composable
private fun pfPalette(): PfPalette {
    val dark = LocalIsDark.current
    return if (dark) {
        PfPalette(
            canvas = Pf.canvasDark,
            card = Pf.cardDark,
            cardBorder = Pf.cardBorderDark,
            field = Pf.fieldDark,
            text = Pf.textDark,
            secondary = Pf.secondaryDark,
            mutedIcon = Pf.mutedIconDark,
            accent = Pf.accentDark,
            badgeBg = Pf.badgeDark(),
            danger = Pf.dangerDark,
            online = Color(0xFF4ADE80),
        )
    } else {
        PfPalette(
            canvas = Pf.canvasLight,
            card = Pf.cardLight,
            cardBorder = Pf.cardBorderLight,
            field = Pf.fieldLight,
            text = Pf.textLight,
            secondary = Pf.secondaryLight,
            mutedIcon = Pf.mutedIconLight,
            accent = Pf.accentLight,
            badgeBg = Pf.badgeBgLight,
            danger = Pf.dangerLight,
            online = Color(0xFF16A34A),
        )
    }
}

private fun Pf.badgeDark(): Color = Color(0x29A69DFF)

/**
 * 我的页 —— 逐块对齐参考端 `pages/Profile.tsx`（971 行，5f20d80）。
 *
 * ## 子页结构（`ProfileSubPage`）
 * - `ROOT`：搜索框 + 同步胶囊 + 应用身份卡 + 4 个设置分组 + 搜索状态
 * - `ABOUT`：流体玻璃球 Hero + 项目仓库 / 当前学期与教学周 / 隐私许可 / 开源许可 / 项目致谢
 * - `PRIVACY`：导语卡 + 5 个隐私分节 + MIT 页脚
 * - `SUPPORT`：感谢支持 + 赞赏码展示与相册保存 + 云端致谢名单（同步 / 缓存 / 领奖台 / 完整榜单）
 * - `FEEDBACK`：QQ 群名 + 群二维码展示与相册保存 + 复制群号 + 加入方式
 * - `NOTIFICATIONS`：委托 [PushSettingsScreen]（P-01）
 */
@Composable
fun MineScreen(
    onReplayOnboarding: () -> Unit = {},
    onOpenAuth: (CampusAuthTarget) -> Unit = {},
    onOpenPushSettings: (() -> Unit)? = null,
    onOpenUpdateSettings: (() -> Unit)? = null,
    onOpenGuide: (() -> Unit)? = null,
    onOpenNotificationSettings: () -> Unit = {},
    /** DS-07：是否进入子页（`page != ROOT`）—— 根组合据此隐藏底栏（参考端 `.mobile-nav.in-sub`）。 */
    onInSubChange: (Boolean) -> Unit = {},
    hasUpdate: Boolean = false,
    feedbackRequest: Int = 0,
    onFeedbackRequestConsumed: () -> Unit = {},
) {
    val app = campus()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val pal = pfPalette()

    val prefs by app.prefs.preferences.collectAsState(initial = UserPreferences())
    val studyState by app.study.state.collectAsState()
    val chargeState by app.chargeStore.state.collectAsState()
    val liveStatus by app.chargeLive.statusFlow.collectAsState()

    var page by remember { mutableStateOf(ProfileSubPage.ROOT) }
    // DS-07：把子页状态回传根组合（本页被组合销毁时也要复位）
    BackHandler(enabled = page != ProfileSubPage.ROOT) {
        page = if (page == ProfileSubPage.PRIVACY) ProfileSubPage.ABOUT else ProfileSubPage.ROOT
    }
    LaunchedEffect(page) { onInSubChange(page != ProfileSubPage.ROOT) }
    LaunchedEffect(feedbackRequest) {
        if (feedbackRequest > 0) {
            page = ProfileSubPage.FEEDBACK
            onFeedbackRequestConsumed()
        }
    }
    DisposableEffect(Unit) { onDispose { onInSubChange(false) } }
    var query by remember { mutableStateOf("") }
    var showThemeDialog by remember { mutableStateOf(false) }
    var showResetDeviceConfirm by remember { mutableStateOf(false) }
    var showClearCampusConfirm by remember { mutableStateOf(false) }
    var showLogoutChaoxingConfirm by remember { mutableStateOf(false) }
    var statusNote by remember { mutableStateOf("") }
    var deviceBusy by remember { mutableStateOf(false) }

    // 设备状态 / 收藏与提醒计数（`App.tsx:1245-1270` 的 refreshChargeDevice）
    var deviceActive by remember { mutableStateOf(false) }
    var deviceRevoked by remember { mutableStateOf(false) }
    var deviceStateLoaded by remember { mutableStateOf(false) }
    var favCount by remember { mutableStateOf<Int?>(null) }
    var subCount by remember { mutableStateOf<Int?>(null) }
    var liveSummary by remember { mutableStateOf("") }
    var lastPollText by remember { mutableStateOf<String?>(null) }
    var showLiveGuide by remember { mutableStateOf(false) }
    var liveStatusSnapshot by remember { mutableStateOf<ChargeLiveIsland.Status?>(null) }

    fun refreshChargeDevice() {
        scope.launch {
            val state = runCatching { withContext(Dispatchers.IO) { app.chargeStore.deviceState() } }.getOrNull()
            deviceActive = state?.activated == true
            deviceRevoked = state?.revoked == true
            deviceStateLoaded = state != null
            val st = app.chargeStore.state.value
            favCount = st.favorites?.size
            subCount = st.subscriptions?.size
            val live = runCatching { app.chargeLive.refreshStatus() }.getOrNull()
            if (live != null) {
                liveStatusSnapshot = live
                liveSummary = ChargeLiveIsland.summary(live.liveTarget, System.currentTimeMillis())
                lastPollText = if (live.lastPollAt > 0) {
                    val t = java.time.Instant.ofEpochMilli(live.lastPollAt)
                        .atZone(java.time.ZoneId.systemDefault()).toLocalTime()
                    "上次后台检查 %02d:%02d".format(t.hour, t.minute)
                } else null
            }
        }
    }

    LaunchedEffect(page) {
        if (page == ProfileSubPage.ROOT) {
            runCatching { app.chargeStore.syncActions() }
            refreshChargeDevice()
        }
    }
    // 回前台 / 从系统通知设置返回：重新拉设备状态、收藏提醒计数与实况状态（`App.tsx:1262-1275`）
    val lifecycleOwner = LocalLifecycleOwner.current
    androidx.compose.runtime.DisposableEffect(lifecycleOwner, page) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME && page == ProfileSubPage.ROOT) refreshChargeDevice()
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }
    LaunchedEffect(statusNote) {
        if (statusNote.isNotEmpty()) {
            Toast.makeText(context, statusNote, Toast.LENGTH_SHORT).show()
            statusNote = ""
        }
    }

    // ── 子页分发（对应 Profile.tsx 的 page === ... 分支）─────────────────
    when (page) {
        ProfileSubPage.NOTIFICATIONS -> {
            PushSettingsScreen(
                onBack = { page = ProfileSubPage.ROOT },
                onToast = { statusNote = it },
                onOpenNotificationSettings = onOpenNotificationSettings,
            )
            return
        }
        ProfileSubPage.PRIVACY -> {
            PrivacySubPage(
                onBack = { page = ProfileSubPage.ABOUT }, pal = pal, dauEnabled = prefs.dauEnabled,
                onDauChange = { enabled ->
                    if (!enabled) app.disableStatisticsNow()
                    scope.launch {
                        runCatching { app.setStatisticsEnabled(enabled) }.onFailure {
                            android.widget.Toast.makeText(context, "隐私设置保存失败，请重试", android.widget.Toast.LENGTH_SHORT).show()
                        }
                    }
                },
            )
            return
        }
        ProfileSubPage.ABOUT -> {
            AboutSubPage(
                pal = pal,
                prefs = prefs,
                versionName = BuildConfig.VERSION_NAME,
                hasUpdate = hasUpdate,
                onBack = { page = ProfileSubPage.ROOT },
                onOpenPrivacy = { page = ProfileSubPage.PRIVACY },
                onOpenUpdateSettings = { onOpenUpdateSettings?.invoke() },
            )
            return
        }
        ProfileSubPage.SUPPORT -> {
            SupportSubPage(
                pal = pal,
                onBack = { page = ProfileSubPage.ROOT },
                onOpenFeedback = { page = ProfileSubPage.FEEDBACK },
                onToast = { statusNote = it },
            )
            return
        }
        ProfileSubPage.FEEDBACK -> {
            FeedbackSubPage(
                pal = pal,
                onBack = { page = ProfileSubPage.ROOT },
                onToast = { statusNote = it },
            )
            return
        }
        ProfileSubPage.ROOT -> Unit
    }

    // ── 主页面（iOS Inset Grouped）────────────────────────────────────────
    val userPrefs = prefs
    val loggedIn = studyState.courses.courses.isNotEmpty()
    val studentName = "" // 教务页面未解析出姓名时留空：`Profile.tsx:404` 的 filter(Boolean) 同义
    val accountValue = if (loggedIn) listOf("已登录", studentName).filter { it.isNotBlank() }.joinToString(" · ") else "未登录"
    val currentWeek = remember(userPrefs.weekAnchorWeek, userPrefs.weekAnchorMonday) {
        BellSchedule.computeCurrentWeek(userPrefs.weekAnchorWeek, userPrefs.weekAnchorMonday, LocalDate.now())
    }
    val term = studyState.courses.term
    val updateValue = "v${BuildConfig.VERSION_NAME}"
    val pushPrefs = userPrefs.pushPrefs
    val pushEnabled = pushPrefs.enabled
    val pushValue = if (pushEnabled) "已开启" else if (studyState.courses.courses.isNotEmpty()) "可开启" else "未开启"
    val lastSync = remember(studyState.courses.fetchedAt) {
        if (studyState.courses.fetchedAt > 0) {
            val t = java.time.Instant.ofEpochMilli(studyState.courses.fetchedAt)
                .atZone(java.time.ZoneId.systemDefault()).toLocalTime()
            "%02d:%02d".format(t.hour, t.minute)
        } else ""
    }
    val syncValue = if (studyState.eamsBusy) "正在同步…" else if (lastSync.isNotEmpty()) "上次 $lastSync" else "立即同步"

    val favoritesKnown = favCount != null
    val subsKnown = subCount != null
    val countsValue = "${favCount ?: "—"} 收藏 · ${subCount ?: "—"} 提醒"
    val countsDesc = if (!favoritesKnown || !subsKnown) "部分数据暂不可用" else "已同步到自建充电后端"
    val deviceStatusText = when {
        deviceRevoked -> "已吊销"
        deviceActive -> "已激活"
        deviceStateLoaded -> "未激活"
        else -> "未激活"
    }

    // 搜索（`Profile.tsx:551-560`）
    val searchTerms = query.trim().lowercase().split(Regex("\\s+")).filter { it.isNotEmpty() }
    val searchActive = searchTerms.isNotEmpty()
    fun rowMatches(title: String, desc: String?, value: String?, group: String): Boolean {
        val text = listOfNotNull(title, desc, value, group).joinToString(" ").lowercase()
        return searchTerms.all { text.contains(it) }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            // DS-17：不整屏铺实色，让根组合的画布渐变透上来
            .verticalScroll(rememberScrollState())
            .padding(horizontal = CCSpace.Side, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        // 大标题（`.pf-title`）
        Text(
            "我的",
            color = pal.text,
            fontSize = 34.sp,
            fontWeight = FontWeight.Bold,
            letterSpacing = (-0.4).sp,
            modifier = Modifier.padding(start = 4.dp, top = 10.dp, bottom = 2.dp),
        )

        // 搜索框始终可见（参考端 `Profile.tsx:899-921`：搜索激活时仍保留输入框与清除按钮）
        PfSearchField(query = query, onQuery = { query = it }, pal = pal)
        // 同步胶囊（`.pf-sync-pill`，仅同步中显示）
        if (studyState.eamsBusy) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(pal.field)
                    .padding(horizontal = 14.dp, vertical = 9.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Icon(CCIcons.Sync, contentDescription = null, tint = pal.accent, modifier = Modifier.size(15.dp))
                Text("正在同步校园数据…", color = pal.secondary, fontSize = 13.sp)
            }
        }

        if (!searchActive) {

            // 应用身份入口卡（`.pf-identity`）
            SolidCard(
                modifier = Modifier.fillMaxWidth(),
                onClick = { page = ProfileSubPage.ABOUT },
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 15.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    // `.pf-app-icon-img-wrap`：54×54、圆角 14、`--pf-field` 底 + 内高光描边 + 投影
                    KexiaomiaoAppIcon(
                        size = AppLogoSpec.IdentitySize,
                        radius = AppLogoSpec.IdentityRadius,
                        shadowElevation = AppLogoSpec.IdentityShadowElevation,
                        shadowColor = AppLogoSpec.IdentityShadowColor,
                        background = pal.field,
                        ringColor = AppLogoSpec.IdentityRing,
                        ringWidth = AppLogoSpec.IdentityRingWidth,
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text("科小喵", color = pal.text, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                        Spacer(Modifier.height(2.dp))
                        Text("版本 ${BuildConfig.VERSION_NAME} · 正式版", color = pal.secondary, fontSize = 12.8.sp)
                    }
                    Icon(CCIcons.Arrow, contentDescription = null, tint = pal.mutedIcon, modifier = Modifier.size(14.dp))
                }
            }

            // ── 第一组（无标题，`Profile.tsx:414-455`）───────────────────
            PfSettingsGroup(pal = pal) {
                CCSettingRow(
                    title = "教务账号",
                    value = accountValue,
                    icon = CCIcons.User,
                    iconTint = Color(0xFF007AFF),
                    dot = loggedIn,
                    onClick = { onOpenAuth(CampusAuthTarget.EAMS) },
                )
                CCSettingDivider(hasIcon = true)
                CCSettingRow(
                    title = "数据同步",
                    value = syncValue,
                    icon = CCIcons.Sync,
                    iconTint = Color(0xFF30B956),
                    syncing = studyState.eamsBusy,
                    onClick = {
                        scope.launch {
                            launch { app.study.refreshEams() }
                            launch { app.notices.refreshAll(userPrefs.subscribedColleges) }
                        }
                    },
                )
                CCSettingDivider(hasIcon = true)
                CCSettingRow(
                    title = "外观主题",
                    value = prefs.themeMode.label,
                    icon = CCIcons.Sun,
                    iconTint = Color(0xFFFF9500),
                    onClick = { showThemeDialog = true },
                )
                CCSettingDivider(hasIcon = true)
                CCSettingRow(
                    title = "推送与提醒",
                    description = if (pushEnabled) "上课、考试、作业、低电量与早报原生通知" else "开启后按课表与待办自动发送系统提醒",
                    value = pushValue,
                    icon = CCIcons.Bell,
                    iconTint = Color(0xFFE5484D),
                    dot = pushEnabled,
                    badge = !pushEnabled && studyState.courses.courses.isNotEmpty(),
                    onClick = onOpenPushSettings ?: { page = ProfileSubPage.NOTIFICATIONS },
                )
                CCSettingDivider(hasIcon = true)
                CCSettingRow(
                    title = "软件更新",
                    value = updateValue,
                    icon = CCIcons.Refresh,
                    iconTint = Color(0xFF5856D6),
                    onClick = { onOpenUpdateSettings?.invoke() },
                )
                CCSettingDivider(hasIcon = true)
                if (onOpenGuide != null) {
                    CCSettingRow(
                        title = "河科大生存指北",
                        description = "报道 / 校园网 / 快递 / 澡堂 / 选课 / 体测 · 致谢 HAUST-guide",
                        value = "开源指南",
                        icon = CCIcons.Book,
                        iconTint = Color(0xFF00A89D),
                        onClick = onOpenGuide,
                    )
                    CCSettingDivider(hasIcon = true)
                }
                CCSettingRow(
                    title = "支持开发者",
                    value = "致谢",
                    icon = CCIcons.Heart,
                    iconTint = Color(0xFFFF2D55),
                    onClick = { page = ProfileSubPage.SUPPORT },
                )
                CCSettingDivider(hasIcon = true)
                CCSettingRow(
                    title = "反馈交流",
                    value = "QQ 群",
                    icon = CCIcons.Chat,
                    iconTint = Color(0xFF0EA5E9),
                    onClick = { page = ProfileSubPage.FEEDBACK },
                )
                CCSettingDivider(hasIcon = true)
                CCSettingRow(
                    title = "重新查看新手引导",
                    icon = CCIcons.Book,
                    iconTint = Color(0xFF007AFF),
                    onClick = onReplayOnboarding,
                )
            }

            // ── 第二组：存储与账号安全（`Profile.tsx:456-482`）─────────────
            CCSettingGroupLabel("存储与账号安全")
            PfSettingsGroup(pal = pal) {
                CCSettingRow(
                    title = "缓存管理",
                    description = "清除本地业务缓存，保留凭据与宿舍绑定",
                    icon = CCIcons.Storage,
                    iconTint = Color(0xFF0EA5E9),
                    onClick = {
                        scope.launch {
                            withContext(Dispatchers.IO) {
                                app.notices.clearAllCache()
                                app.study.clearTransientCache()
                            }
                            statusNote = "已清除本地业务缓存"
                        }
                    },
                )
                CCSettingDivider(hasIcon = true)
                CCSettingRow(
                    title = "退出学习通",
                    description = "仅清除学习通会话与缓存，保留教务与电费",
                    value = if (studyState.chaoxing.loggedIn) "已登录" else "未登录",
                    icon = CCIcons.Logout,
                    iconTint = Color(0xFFFF9500),
                    onClick = { showLogoutChaoxingConfirm = true },
                )
                CCSettingDivider(hasIcon = true)
                CCSettingRow(
                    title = "清除登录凭据",
                    description = "清除全部凭据、会话与账号缓存",
                    icon = CCIcons.Warning,
                    iconTint = pal.danger,
                    tone = CCSettingTone.Red,
                    onClick = { showClearCampusConfirm = true },
                )
            }

            // ── 第三组：充电匿名设备（`Profile.tsx:483-539`）───────────────
            CCSettingGroupLabel("充电匿名设备")
            PfSettingsGroup(pal = pal) {
                CCSettingRow(
                    title = "设备状态",
                    description = "仅用于充电后端，不含任何教务信息",
                    value = deviceStatusText,
                    icon = CCIcons.Bolt,
                    iconTint = Color(0xFF00A89D),
                    dot = deviceActive && !deviceRevoked,
                )
                CCSettingDivider(hasIcon = true)
                CCSettingRow(
                    title = "收藏与提醒",
                    description = countsDesc,
                    value = countsValue,
                    icon = CCIcons.Heart,
                    iconTint = Color(0xFFFF2D55),
                )
                CCSettingDivider(hasIcon = true)
                CCSettingRow(
                    title = "后台空闲轮询（15 分钟）",
                    description = lastPollText ?: "应用切到后台后由系统定时检查空口提醒",
                    value = if (liveStatus.backgroundPollEnabled) "已开启" else "未开启",
                    icon = CCIcons.Bell,
                    iconTint = Color(0xFF30B956),
                    dot = liveStatus.backgroundPollEnabled,
                    syncing = deviceBusy,
                    enabled = !deviceBusy && !deviceRevoked,
                    onClick = {
                        if (deviceBusy || deviceRevoked) return@CCSettingRow
                        scope.launch {
                            deviceBusy = true
                            val want = !liveStatus.backgroundPollEnabled
                            try {
                                if (want) {
                                    // #07：先弹系统运行时权限请求，拒绝后再回退设置页
                                    val perm = withContext(Dispatchers.Main.immediate) {
                                        runCatching { app.requestNotificationPermission() }.getOrDefault(false)
                                    }
                                    val st = withContext(Dispatchers.IO) { app.chargeLive.refreshStatus() }
                                    if (!perm && (!st.notificationsEnabled || !st.permissionGranted)) {
                                        statusNote = "请先开启系统通知权限"
                                        app.chargeLive.openNotificationSettings()
                                        return@launch
                                    }
                                }
                                withContext(Dispatchers.IO) { app.chargeLive.setBackgroundPoll(want) }
                                app.chargeLive.refreshStatus()
                                statusNote = if (want) "已开启 15 分钟后台空闲轮询" else "已关闭后台空闲轮询"
                                refreshChargeDevice()
                            } finally {
                                deviceBusy = false
                            }
                        }
                    },
                )
                CCSettingDivider(hasIcon = true)
                CCSettingRow(
                    title = "充电灵动岛实况",
                    description = if (liveStatus.liveActive) {
                        "${liveSummary.ifBlank { "监控中" }} · 点击关闭"
                    } else {
                        "点此查看开启引导、权限状态并前往挑选插口"
                    },
                    value = if (liveStatus.liveActive) "监控中" else "去开启",
                    icon = CCIcons.Bolt,
                    iconTint = Color(0xFFFF9500),
                    dot = liveStatus.liveActive,
                    syncing = deviceBusy,
                    onClick = {
                        scope.launch {
                            deviceBusy = true
                            try {
                                if (liveStatus.liveActive) {
                                    withContext(Dispatchers.IO) { app.chargeLive.stop() }
                                    app.chargeLive.refreshStatus()
                                    statusNote = "已关闭充电灵动岛实况"
                                } else {
                                    // 参考端打开「充电灵动岛开启引导」弹窗（`App.tsx:2395-2468`）
                                    liveStatusSnapshot = app.chargeLive.refreshStatus()
                                    showLiveGuide = true
                                }
                                refreshChargeDevice()
                            } finally {
                                deviceBusy = false
                            }
                        }
                    },
                )
                CCSettingDivider(hasIcon = true)
                CCSettingRow(
                    title = "轮换设备凭证",
                    description = "换发新的匿名令牌，旧令牌立即失效",
                    icon = CCIcons.Refresh,
                    iconTint = Color(0xFF007AFF),
                    syncing = deviceBusy,
                    enabled = !deviceBusy && deviceActive,
                    onClick = {
                        if (deviceBusy || !deviceActive) return@CCSettingRow
                        scope.launch {
                            deviceBusy = true
                            try {
                                val ok = withContext(Dispatchers.IO) {
                                    runCatching { app.chargeStore.rotateDeviceToken() }.isSuccess
                                }
                                statusNote = if (ok) "设备凭证已轮换" else "轮换失败，请稍后再试"
                                refreshChargeDevice()
                            } finally {
                                deviceBusy = false
                            }
                        }
                    },
                )
                CCSettingDivider(hasIcon = true)
                CCSettingRow(
                    title = "注销并重置设备",
                    description = "吊销匿名设备并清除本机密钥，需二次确认",
                    icon = CCIcons.Logout,
                    iconTint = pal.danger,
                    tone = CCSettingTone.Red,
                    syncing = deviceBusy,
                    enabled = !deviceBusy && deviceActive,
                    onClick = {
                        if (deviceBusy || !deviceActive) return@CCSettingRow
                        showResetDeviceConfirm = true
                    },
                )
            }

            // 隐私边界脚注
            Text(
                text = "隐私边界：教务系统、空闲教室、校园通知与学习通均由手机直连官方域名，账号与 Cookie 仅存本机 Android Keystore，绝不经过 charge.qianze.top。",
                color = pal.secondary.copy(alpha = 0.72f),
                fontSize = 12.sp,
                lineHeight = 17.sp,
                modifier = Modifier.padding(horizontal = 6.dp),
            )
            Spacer(Modifier.height(20.dp))
        } else {
            // ── 搜索结果（`Profile.tsx:935-943`）────────────────────────
            val results = buildList {
                if (rowMatches("关于应用", "科小喵 · 版本 ${BuildConfig.VERSION_NAME}", null, "")) {
                    add(SearchHit("关于应用", "科小喵 · 版本 ${BuildConfig.VERSION_NAME}", "cat") { page = ProfileSubPage.ABOUT })
                }
                if (rowMatches("教务账号", null, accountValue, "")) {
                    add(SearchHit("教务账号", null, "user") { onOpenAuth(CampusAuthTarget.EAMS) })
                }
                if (rowMatches("数据同步", null, syncValue, "")) {
                    add(SearchHit("数据同步", null, "sync") { scope.launch { app.study.refreshEams() } })
                }
                if (rowMatches("外观主题", null, prefs.themeMode.label, "")) {
                    add(SearchHit("外观主题", null, "sun") { showThemeDialog = true })
                }
                if (rowMatches("推送与提醒", if (pushEnabled) "上课、考试、作业、低电量与早报原生通知" else "开启后按课表与待办自动发送系统提醒", pushValue, "")) {
                    add(SearchHit("推送与提醒", null, "bell") { page = ProfileSubPage.NOTIFICATIONS })
                }
                if (rowMatches("软件更新", null, updateValue, "")) {
                    add(SearchHit("软件更新", null, "refresh") { onOpenUpdateSettings?.invoke() })
                }
                if (onOpenGuide != null && rowMatches("河科大生存指北", "报道 / 校园网 / 快递 / 澡堂 / 选课 / 体测 · 致谢 HAUST-guide", "开源指南", "")) {
                    add(SearchHit("河科大生存指北", null, "book", onOpenGuide))
                }
                if (rowMatches("支持开发者", null, "致谢", "")) {
                    add(SearchHit("支持开发者", null, "heart") { page = ProfileSubPage.SUPPORT })
                }
                if (rowMatches("反馈交流", null, "QQ 群", "")) {
                    add(SearchHit("反馈交流", null, "chat") { page = ProfileSubPage.FEEDBACK })
                }
                if (rowMatches("重新查看新手引导", null, null, "")) {
                    add(SearchHit("重新查看新手引导", null, "book", onReplayOnboarding))
                }
                if (rowMatches("存储与账号安全 缓存管理", "清除本地业务缓存，保留凭据与宿舍绑定", null, "存储与账号安全")) {
                    add(SearchHit("缓存管理", "清除本地业务缓存，保留凭据与宿舍绑定", "storage") {
                        scope.launch {
                            withContext(Dispatchers.IO) { app.notices.clearAllCache() }
                            statusNote = "已清除本地业务缓存"
                        }
                    })
                }
                if (rowMatches("退出学习通", "仅清除学习通会话与缓存，保留教务与电费", null, "存储与账号安全")) {
                    add(SearchHit("退出学习通", null, "logout") { showLogoutChaoxingConfirm = true })
                }
                if (rowMatches("清除登录凭据", "清除全部凭据、会话与账号缓存", null, "存储与账号安全")) {
                    add(SearchHit("清除登录凭据", null, "warning") { showClearCampusConfirm = true })
                }
                if (rowMatches("充电匿名设备 设备状态", "仅用于充电后端，不含任何教务信息", deviceStatusText, "充电匿名设备")) {
                    add(SearchHit("设备状态", "仅用于充电后端，不含任何教务信息", "bolt", {}))
                }
                if (rowMatches("收藏与提醒", countsDesc, countsValue, "充电匿名设备")) {
                    add(SearchHit("收藏与提醒", countsDesc, "heart", {}))
                }
                if (rowMatches("后台空闲轮询（15 分钟）", null, null, "充电匿名设备")) {
                    add(SearchHit("后台空闲轮询（15 分钟）", null, "bell", {}))
                }
                if (rowMatches("充电灵动岛实况", null, null, "充电匿名设备")) {
                    add(SearchHit("充电灵动岛实况", null, "bolt", {}))
                }
                if (rowMatches("轮换设备凭证", "换发新的匿名令牌，旧令牌立即失效", null, "充电匿名设备")) {
                    add(SearchHit("轮换设备凭证", null, "refresh", {}))
                }
                if (rowMatches("注销并重置设备", "吊销匿名设备并清除本机密钥，需二次确认", null, "充电匿名设备")) {
                    add(SearchHit("注销并重置设备", null, "logout", {}))
                }
            }
            if (results.isEmpty()) {
                Text(
                    "没有找到相关设置",
                    color = pal.secondary,
                    fontSize = 14.sp,
                    textAlign = TextAlign.Center,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 28.dp),
                )
            } else {
                PfSettingsGroup(pal = pal) {
                    results.forEachIndexed { idx, hit ->
                        CCSettingRow(
                            title = hit.title,
                            description = hit.desc,
                            icon = iconOf(hit.icon),
                            onClick = hit.onClick,
                        )
                        if (idx < results.lastIndex) CCSettingDivider(hasIcon = true)
                    }
                }
            }
        }
    }

    // ── 外观与主题弹窗（含「液态玻璃质感」，`InfoModals.tsx:174-218`）─────
    if (showThemeDialog) {
        AlertDialog(
            onDismissRequest = { showThemeDialog = false },
            title = { Text("外观与主题") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("选择适合现在的色调，所有页面即时更新。", color = pal.secondary, fontSize = 13.sp)
                    // DS-14：顺序固定为「浅色 / 深色 / 跟随系统」（参考端 `InfoModals.tsx:163-168`）；
                    // 点击后**不关闭弹窗**，留在同一弹窗里继续选玻璃质感。
                    ThemeMode.pickerOrder.forEach { mode ->
                        val selected = prefs.themeMode == mode
                        PfChoiceRow(
                            label = mode.label,
                            selected = selected,
                            icon = when (mode) {
                                ThemeMode.LIGHT -> CCIcons.Sun
                                ThemeMode.DARK -> CCIcons.Moon
                                ThemeMode.SYSTEM -> CCIcons.Monitor
                            },
                            pal = pal,
                            onClick = {
                                scope.launch { app.prefs.setThemeMode(mode) }
                            },
                        )
                    }
                    Spacer(Modifier.height(4.dp))
                    Text("液态玻璃质感（低配或省电时可切换为轻量模式）", color = pal.secondary, fontSize = 13.sp)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        PfChoiceRow(
                            label = GlassMode.REFRACTION.label,
                            selected = prefs.glassMode == GlassMode.REFRACTION,
                            icon = CCIcons.Sparkles,
                            pal = pal,
                            modifier = Modifier.weight(1f),
                            onClick = { scope.launch { app.prefs.setGlassMode(GlassMode.REFRACTION) } },
                        )
                        PfChoiceRow(
                            label = GlassMode.LITE.label,
                            selected = prefs.glassMode == GlassMode.LITE,
                            icon = CCIcons.Bolt,
                            pal = pal,
                            modifier = Modifier.weight(1f),
                            onClick = { scope.launch { app.prefs.setGlassMode(GlassMode.LITE) } },
                        )
                    }
                    Text("设置保存在本机。跟随系统会自动响应设备主题变化。", color = pal.secondary.copy(alpha = 0.72f), fontSize = 12.sp)
                }
            },
            confirmButton = { TextButton(onClick = { showThemeDialog = false }) { Text("关闭") } },
        )
    }

    // ── 充电灵动岛开启引导（`App.tsx:2395-2468`）─────────────────────────
    if (showLiveGuide) {
        val snapshot = liveStatusSnapshot ?: ChargeLiveIsland.Status()
        val notifOk = snapshot.notificationsEnabled && snapshot.permissionGranted
        val isApi36 = snapshot.sdkInt >= 36
        val promotedOk = snapshot.promotedAllowed
        androidx.compose.material3.AlertDialog(
            onDismissRequest = { showLiveGuide = false },
            title = { Text("充电灵动岛开启引导") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("点进任意充电中的插口详情页并点击「开启实况」，即可在状态栏/通知栏实时跟踪充电进度，每 5 分钟检查一次，变空闲后立即提醒并自动关闭。")
                    Spacer(Modifier.height(4.dp))
                    LiveGuideItem("系统通知权限", if (notifOk) "已开启" else "未开启（必需）", pal)
                    LiveGuideItem(
                        "实况展示形态",
                        if (isApi36) {
                            if (promotedOk) "Android 16 实况胶囊已就绪" else "需开启「实况通知」胶囊权限"
                        } else {
                            "常驻进度通知（Android 8–15）"
                        },
                        pal,
                    )
                    LiveGuideItem(
                        "后台 15 分钟空闲轮询",
                        if (snapshot.backgroundPollEnabled) "已开启" else "未开启",
                        pal,
                    )
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showLiveGuide = false
                        scope.launch {
                            if (!notifOk) {
                                // #07：先弹系统运行时权限；用户拒绝后才跳设置页
                                withContext(Dispatchers.Main.immediate) {
                                    runCatching { app.requestNotificationPermission() }
                                }
                                val st = withContext(Dispatchers.IO) { app.chargeLive.refreshStatus() }
                                if (!st.notificationsEnabled || !st.permissionGranted) {
                                    app.chargeLive.openNotificationSettings()
                                }
                                refreshChargeDevice()
                            } else if (isApi36 && !promotedOk) {
                                app.chargeLive.openPromotedSettings()
                            } else {
                                statusNote = "请到任意充电中的插口详情页点击「开启实况」"
                            }
                        }
                    },
                ) {
                    Text(
                        when {
                            !notifOk -> "前往开启系统通知权限"
                            isApi36 && !promotedOk -> "前往开启实况胶囊权限"
                            else -> "去充电桩挑选插口"
                        },
                    )
                }
            },
            dismissButton = {
                Row {
                    if (!snapshot.backgroundPollEnabled) {
                        TextButton(
                            onClick = {
                                scope.launch {
                                    val wanted = withContext(Dispatchers.Main.immediate) {
                                        runCatching { app.requestNotificationPermission() }.getOrDefault(false)
                                    }
                                    val st = withContext(Dispatchers.IO) { app.chargeLive.refreshStatus() }
                                    if (!wanted && (!st.notificationsEnabled || !st.permissionGranted)) {
                                        statusNote = "请先开启系统通知权限"
                                        app.chargeLive.openNotificationSettings()
                                    } else {
                                        withContext(Dispatchers.IO) { app.chargeLive.setBackgroundPoll(true) }
                                        app.chargeLive.refreshStatus()
                                        statusNote = "已开启 15 分钟后台空闲轮询"
                                        showLiveGuide = false
                                        refreshChargeDevice()
                                    }
                                }
                            },
                        ) { Text("同步开启轮询") }
                    }
                    TextButton(onClick = { showLiveGuide = false }) { Text("关闭") }
                }
            },
        )
    }

    // ── 注销充电设备确认（`App.tsx:2368-2392`）───────────────────────────
    if (showResetDeviceConfirm) {
        AlertDialog(
            onDismissRequest = { showResetDeviceConfirm = false },
            title = { Text("注销并重置充电设备") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("将吊销当前匿名设备凭证并清除本机密钥。下次启动后会注册新设备，原收藏与空闲提醒不会自动转移。")
                    Text(
                        "仅影响充电后端（charge.qianze.top），不会清除教务、学习通、电费或校园卡数据。",
                        color = pal.secondary,
                        fontSize = 13.sp,
                    )
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showResetDeviceConfirm = false
                        deviceBusy = true
                        scope.launch {
                            val res = withContext(Dispatchers.IO) {
                                runCatching { app.chargeStore.revokeDevice() }
                            }
                            if (res.isSuccess) {
                                // 注销成功：停灵动岛、关后台轮询、清埋点队列（`App.tsx:1282-1288`）
                                runCatching { app.chargeLive.stop() }
                                runCatching { app.chargeLive.setBackgroundPoll(false) }
                                runCatching { app.chargeTrack.clear() }
                                runCatching { app.reminders.sync() }
                                statusNote = "匿名设备已注销并重置"
                            } else {
                                statusNote = "注销失败，请稍后再试"
                            }
                            deviceBusy = false
                            refreshChargeDevice()
                        }
                    },
                ) { Text("确认注销") }
            },
            dismissButton = { TextButton(onClick = { showResetDeviceConfirm = false }) { Text("取消") } },
        )
    }

    // ── 清除登录凭据确认（`App.tsx:2428-2452`）───────────────────────────
    if (showClearCampusConfirm) {
        AlertDialog(
            onDismissRequest = { showClearCampusConfirm = false },
            title = { Text("清除登录凭据？") },
            text = {
                Text("将清除本机保存的教务/学习通 Cookie、登录凭据、课表、考试、通知缓存与空闲教室令牌（不影响充电桩收藏）。")
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showClearCampusConfirm = false
                        scope.launch {
                            withContext(Dispatchers.IO) {
                                app.study.clearAllCampusData()
                                app.notices.clearAllCache()
                                app.prefs.clearBusinessPrefs()
                                cn.edu.haust.campusassistant.PushRuntime.cancelAllStored(context, clearNotifications = true)
                            }
                            statusNote = "已清除登录凭据与账号缓存"
                        }
                    },
                ) { Text("确认清除") }
            },
            dismissButton = { TextButton(onClick = { showClearCampusConfirm = false }) { Text("取消") } },
        )
    }

    // ── 退出学习通确认（`App.tsx:2338-2367`）──────────────────────────────
    if (showLogoutChaoxingConfirm) {
        AlertDialog(
            onDismissRequest = { showLogoutChaoxingConfirm = false },
            title = { Text("退出学习通") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("退出后将仅清除学习通的登录会话、Cookie、已保存凭据和本地任务缓存，避免考试期间触发多端检测。")
                    Text("教务课表、考试安排、空调/宿舍电费和校园卡的登录态将完整保留。", color = pal.secondary, fontSize = 13.sp)
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showLogoutChaoxingConfirm = false
                        scope.launch {
                            val ok = withContext(Dispatchers.IO) {
                                runCatching { app.study.logoutChaoxing() }.isSuccess
                            }
                            statusNote = if (ok) "已退出学习通，教务与电费登录态已保留" else "已清理本地学习通缓存，部分 Cookie 清理失败请重试"
                        }
                    },
                ) { Text("确认退出") }
            },
            dismissButton = { TextButton(onClick = { showLogoutChaoxingConfirm = false }) { Text("取消") } },
        )
    }
}

// ══════════════════════════════════════════════════════════════════════════
//  子页
// ══════════════════════════════════════════════════════════════════════════

@Composable
private fun AboutSubPage(
    pal: PfPalette,
    prefs: UserPreferences,
    versionName: String,
    hasUpdate: Boolean,
    onBack: () -> Unit,
    onOpenPrivacy: () -> Unit,
    onOpenUpdateSettings: () -> Unit,
) {
    val context = LocalContext.current
    val currentWeek = remember(prefs.weekAnchorWeek, prefs.weekAnchorMonday) {
        BellSchedule.computeCurrentWeek(prefs.weekAnchorWeek, prefs.weekAnchorMonday, LocalDate.now())
    }
    val week = if (prefs.weekAnchorWeek > 0) currentWeek else 1
    val term = ""
    val credits = listOf(
        Triple("Kotlin + Jetpack Compose", "原生 Android 界面与状态架构", CCIcons.Grid),
        Triple("MapLibre + Material 3", "原生 3D 校园地图与系统组件", CCIcons.Bolt),
        Triple("SleepDown-Schedule", "界面动效与 ColorOS / iOS 质感参考", CCIcons.Github),
    )

    Column(
        modifier = Modifier
            .fillMaxSize()
            // DS-17：不整屏铺实色，让根组合的画布渐变透上来
            .verticalScroll(rememberScrollState())
            .padding(horizontal = CCSpace.Side, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        PfSubHeader(title = "关于应用", backLabel = "返回设置", onBack = onBack, pal = pal)

        // 流体玻璃球 Hero（`.pf-about-hero`）
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(292.dp)
                .clip(RoundedCornerShape(28.dp))
                .background(
                    Brush.linearGradient(
                        listOf(Color(0xFF1B2258), Color(0xFF312C7C), Color(0xFF1E1D52)),
                        start = androidx.compose.ui.geometry.Offset(0f, 0f),
                        end = androidx.compose.ui.geometry.Offset(900f, 900f),
                    ),
                ),
        ) {
            // 玻璃球占位（参考端为两个径向渐变球 + 浮动动画）
            Box(
                Modifier
                    .align(Alignment.TopEnd)
                    .padding(top = 8.dp, end = 8.dp)
                    .size(180.dp)
                    .clip(RoundedCornerShape(CCRadius.Full))
                    .background(Color(0x55CEE0FF)),
            )
            Box(
                Modifier
                    .align(Alignment.BottomStart)
                    .padding(bottom = 8.dp, start = 8.dp)
                    .size(160.dp)
                    .clip(RoundedCornerShape(CCRadius.Full))
                    .background(Color(0x4DA4D2FF)),
            )
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 20.dp, vertical = 30.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
            ) {
                Text("科小喵", color = Color.White, fontSize = 32.sp, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(6.dp))
                Text(versionName, color = Color.White.copy(alpha = 0.84f), fontSize = 16.sp)
                Spacer(Modifier.height(24.dp))
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(CCRadius.Full))
                        .background(Color(0x33FFFFFF))
                        .border(1.dp, Color(0x42FFFFFF), RoundedCornerShape(CCRadius.Full))
                        .clickableNoRipple(onClick = onOpenUpdateSettings)
                        .padding(horizontal = 22.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        if (hasUpdate) "发现新版本" else "检查更新",
                        color = Color.White,
                        fontSize = 14.5.sp,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Spacer(Modifier.width(6.dp))
                    Icon(CCIcons.External, contentDescription = null, tint = Color.White, modifier = Modifier.size(15.dp))
                }
            }
        }

        PfSettingsGroup(pal = pal) {
            CCSettingRow(
                title = "项目仓库",
                description = REPOSITORY,
                onClick = {
                    runCatching {
                        context.startActivity(
                            Intent(Intent.ACTION_VIEW, Uri.parse("https://github.com/$REPOSITORY"))
                                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                        )
                    }
                },
            )
            CCSettingDivider()
            // 参考端 `Profile.tsx:879-883` 该行只有 title + description，没有右侧 value
            CCSettingRow(
                title = "当前学期与教学周",
                description = "第 $week 教学周" + if (term.isNotBlank()) " · $term" else "",
            )
        }

        PfSettingsGroup(pal = pal) {
            CCSettingRow(title = "隐私许可", onClick = onOpenPrivacy)
            CCSettingDivider()
            CCSettingRow(title = "开源许可", value = "MIT License")
        }

        CCSettingGroupLabel("项目致谢")
        PfSettingsGroup(pal = pal) {
            credits.forEachIndexed { idx, (title, desc, icon) ->
                CCSettingRow(title = title, description = desc, icon = icon)
                if (idx < credits.lastIndex) CCSettingDivider(hasIcon = true)
            }
        }
        Spacer(Modifier.height(20.dp))
    }
}

@Composable
private fun PrivacySubPage(
    onBack: () -> Unit,
    pal: PfPalette,
    dauEnabled: Boolean,
    onDauChange: (Boolean) -> Unit,
) {
    val sections = listOf(
        "1. 本地优先，业务数据直连" to "科小喵是一款纯本地运行的开源校园助手。你的教务课表、考试安排、通知缓存、电费读数、校园卡余额与学习通待办均直接与河南科技大学官方系统或超星官方接口通信，不经过任何第三方中转服务器，我们不会收集、上传或统计你的任何个人数据。",
        "2. 账号凭据本机加密存储" to "当你主动勾选「保存密码」时，统一身份认证账号密码与学习通凭据仅保存在本机 Android Keystore 加密存储区中，用于断网重连、应用升级后静默续登与电费认证换票。未勾选保存密码时，凭据仅用于当次登录流程，不落盘留存。",
        "3. 联网访问范围说明" to "应用仅在必要时访问以下合法域名：学校官方系统（*.haust.edu.cn）、校园充电（charge.qianze.top）、超星学习通官方接口以及 GitHub / jsDelivr 更新清单。开启匿名统计时，额外访问 cloud.umami.is。",
        "4. 权限最小化原则" to "应用不申请通讯录、短信或通话记录权限。定位仅在你主动请求地图定位或测距时读取。提醒、相册保存和应用内安装按 Android 规范使用对应的权限。",
        "5. 匿名活跃与功能热度统计（可一键关闭）" to
            "为帮助作者了解日活和常用功能，默认向 Umami 发送匿名页面路径、功能名称、版本号和屏幕尺寸。充电热度由自建后端使用本机随机访客编号统计。统计不会在请求内容中包含学号、姓名、Cookie、IP、定位、搜索词或硬件编号。关闭后停止两处统计，校园功能继续使用。",
        "6. 随时可控与彻底清除" to "你可以随时在「设置 → 退出学习通」单独清除学习通会话与缓存，或在「设置 → 清除登录凭据」一键彻底销毁本机所有已保存凭据、Cookie 与账号缓存。项目全部源代码以 MIT 协议公开，欢迎随时审计。",
    )
    Column(
        modifier = Modifier
            .fillMaxSize()
            // DS-17：不整屏铺实色，让根组合的画布渐变透上来
            .verticalScroll(rememberScrollState())
            .padding(horizontal = CCSpace.Side, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        PfSubHeader(title = "隐私许可", backLabel = "返回关于应用", onBack = onBack, pal = pal)

        SolidCard(modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.padding(16.dp)) {
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(CCRadius.Full))
                        .background(pal.badgeBg)
                        .padding(horizontal = 10.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                ) {
                    Icon(CCIcons.Shield, contentDescription = null, tint = pal.accent, modifier = Modifier.size(13.dp))
                    Text("本地优先 · 开源透明", color = pal.accent, fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold)
                }
                Spacer(Modifier.height(10.dp))
                Text("科小喵隐私与数据安全许可", color = pal.text, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(6.dp))
                Text(
                    "我们尊重每一位河科大同学的隐私权。科小喵以「最小权限、本机存储、直连学校接口」为核心原则设计，以下是完整的数据处理说明。",
                    color = pal.secondary,
                    fontSize = 13.5.sp,
                    lineHeight = 20.sp,
                )
            }
        }

        SolidCard(modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp)) {
                sections.forEach { (title, body) ->
                    Column(modifier = Modifier.padding(vertical = 12.dp)) {
                        Text(title, color = pal.text, fontSize = 14.5.sp, fontWeight = FontWeight.SemiBold)
                        Spacer(Modifier.height(4.dp))
                        Text(body, color = pal.secondary, fontSize = 13.sp, lineHeight = 19.sp)
                    }
                }
            }
        }

        SolidCard(modifier = Modifier.fillMaxWidth()) {
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 14.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text("匿名使用统计", fontSize = 14.5.sp, fontWeight = FontWeight.SemiBold, color = pal.text)
                    Text("仅统计日活与功能热度，不含个人信息；关闭后停止一切匿名上报",
                        fontSize = 12.sp, lineHeight = 17.sp, color = pal.secondary)
                }
                CCSwitch(checked = dauEnabled, onChange = onDauChange, label = "匿名使用统计开关")
            }
        }

        Text(
            "本项目遵循 MIT 开源许可协议 · 代码托管于 GitHub ($REPOSITORY)",
            color = pal.secondary.copy(alpha = 0.8f),
            fontSize = 12.sp,
            textAlign = TextAlign.Center,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 8.dp),
        )
        Spacer(Modifier.height(20.dp))
    }
}

/** Debug preview uses this renderer with an in-memory toggle. */
@Composable
internal fun StatisticsPrivacyContent(enabled: Boolean, onChange: (Boolean) -> Unit, onBack: () -> Unit) {
    PrivacySubPage(onBack, pfPalette(), enabled, onChange)
}

@Composable
private fun rememberQrGallerySaver(
    resId: Int,
    filePrefix: String,
    onSaved: () -> Unit,
    onFailed: () -> Unit,
): Triple<Boolean, Boolean, () -> Unit> {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var saving by remember { mutableStateOf(false) }
    var saved by remember { mutableStateOf(false) }
    var resetJob by remember { mutableStateOf<Job?>(null) }

    fun executeSave() {
        if (saving) return
        saving = true
        scope.launch {
            val ok = withContext(Dispatchers.IO) {
                runCatching {
                    context.resources.openRawResource(resId).use { stream ->
                        CampusMedia.savePicture(
                            context = context,
                            filename = "$filePrefix-${System.currentTimeMillis()}.jpg",
                            type = "image/jpeg",
                            input = stream,
                        )
                    }
                }.isSuccess
            }
            saving = false
            if (ok) {
                saved = true
                resetJob?.cancel()
                resetJob = scope.launch {
                    delay(2400L)
                    saved = false
                }
                onSaved()
            } else {
                onFailed()
            }
        }
    }

    val requestPermission = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { granted ->
        if (granted) executeSave() else onFailed()
    }

    DisposableEffect(Unit) {
        onDispose { resetJob?.cancel() }
    }

    val trigger = {
        if (!saving) {
            if (CampusMedia.needsWritePermission(context)) {
                requestPermission.launch(CampusMedia.LEGACY_STORAGE_PERMISSION)
            } else {
                executeSave()
            }
        }
    }
    return Triple(saving, saved, trigger)
}

@Composable
private fun QrCapsuleButton(
    text: String,
    icon: ImageVector,
    background: Brush,
    contentColor: Color,
    enabled: Boolean = true,
    borderColor: Color = Color.Transparent,
    shadowColor: Color? = null,
    onClick: () -> Unit,
) {
    val shape = RoundedCornerShape(CCRadius.Full)
    val shadowMod = if (shadowColor != null) {
        Modifier.shadow(elevation = 6.dp, shape = shape, ambientColor = shadowColor, spotColor = shadowColor)
    } else {
        Modifier
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(46.dp)
            .then(shadowMod)
            .clip(shape)
            .background(background)
            .then(if (borderColor != Color.Transparent) Modifier.border(1.dp, borderColor, shape) else Modifier)
            .graphicsLayer { alpha = if (enabled) 1f else 0.72f }
            .clickableNoRipple(enabled = enabled, onClick = onClick),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center,
    ) {
        Icon(icon, contentDescription = null, tint = contentColor, modifier = Modifier.size(17.dp))
        Spacer(Modifier.width(8.dp))
        Text(text, color = contentColor, fontSize = 14.5.sp, fontWeight = FontWeight.SemiBold)
    }
}

@Composable
private fun SupportSubPage(
    pal: PfPalette,
    onBack: () -> Unit,
    onOpenFeedback: () -> Unit,
    onToast: (String) -> Unit,
) {
    val app = campus()
    val scope = rememberCoroutineScope()
    val storage = remember(app) { SponsorsStore.snapshotsStorage(app.db) }
    val initialCached = remember(storage) { SponsorsStore.readCached(storage) }
    val reqIdCounter = remember { AtomicInteger(0) }

    var manifest by remember { mutableStateOf(initialCached ?: SponsorsStore.BUNDLED_MANIFEST) }
    var hasCache by remember { mutableStateOf(initialCached != null) }
    var loading by remember { mutableStateOf(false) }
    var sponsorGuideOpen by remember { mutableStateOf(false) }

    val (savingQr, qrSaved, onSaveQr) = rememberQrGallerySaver(
        resId = R.drawable.reward_qr,
        filePrefix = "KeXiaoMiao-Reward-QR",
        onSaved = { sponsorGuideOpen = true },
        onFailed = { onToast("保存失败，请直接截屏识别") },
    )

    fun refreshSponsors(manual: Boolean) {
        val reqId = reqIdCounter.incrementAndGet()
        loading = true
        scope.launch {
            val res = SponsorsStore.fetchRemote(storage = storage)
            if (reqId != reqIdCounter.get()) return@launch
            manifest = res.manifest
            hasCache = res.ok || res.fromCache
            loading = false
            if (manual) {
                onToast(if (res.ok) "致谢名单已更新" else "暂时无法同步云端名单，已展示本地内容")
            }
        }
    }

    LaunchedEffect(Unit) {
        refreshSponsors(manual = false)
    }
    DisposableEffect(Unit) {
        onDispose { reqIdCounter.incrementAndGet() }
    }

    SupportSubPageContent(
        manifest = manifest,
        hasCache = hasCache,
        loading = loading,
        savingQr = savingQr,
        qrSaved = qrSaved,
        sponsorGuideOpen = sponsorGuideOpen,
        onBack = onBack,
        onRefreshSponsors = { refreshSponsors(manual = true) },
        onSaveQr = onSaveQr,
        onDismissGuide = { sponsorGuideOpen = false },
        onOpenFeedback = {
            sponsorGuideOpen = false
            onOpenFeedback()
        },
    )
}

@Composable
internal fun SupportSubPageContent(
    manifest: SponsorsManifest,
    hasCache: Boolean,
    loading: Boolean,
    savingQr: Boolean,
    qrSaved: Boolean,
    sponsorGuideOpen: Boolean,
    onBack: () -> Unit,
    onRefreshSponsors: () -> Unit,
    onSaveQr: () -> Unit,
    onDismissGuide: () -> Unit,
    onOpenFeedback: () -> Unit,
) {
    val pal = pfPalette()
    val sorted = manifest.entries
    val podium = if (sorted.size >= 3) listOf(sorted[1], sorted[0], sorted[2]) else emptyList()
    val rest = if (sorted.size >= 3) sorted.drop(3) else sorted
    val showInitialLoading = loading && !hasCache && sorted.isEmpty()

    val spinTransition = rememberInfiniteTransition(label = "sponsors_spin")
    val spinDegrees by spinTransition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1000, easing = LinearEasing),
            repeatMode = RepeatMode.Restart,
        ),
        label = "sponsors_spin_deg",
    )

    Column(
        modifier = Modifier
            .fillMaxSize()
            // DS-17：不整屏铺实色，让根组合的画布渐变透上来
            .verticalScroll(rememberScrollState())
            .padding(horizontal = CCSpace.Side, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        PfSubHeader(title = "捐赠支持", backLabel = "返回设置", onBack = onBack, pal = pal)

        SolidCard(modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("感谢支持", color = pal.text, fontSize = 16.5.sp, fontWeight = FontWeight.Bold)
                Text(
                    "科小喵将继续保持简洁、免费开源和无广告打扰。你的赞赏会用于测试设备、应用维护和后续校园新功能适配。捐赠完全自愿，不会影响任何功能使用。",
                    color = pal.secondary,
                    fontSize = 13.5.sp,
                    lineHeight = 21.sp,
                )
            }
        }

        SolidCard(modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.fillMaxWidth()) {
                Image(
                    painter = painterResource(R.drawable.reward_qr),
                    contentDescription = "科小喵开发者微信赞赏码",
                    contentScale = ContentScale.FillWidth,
                    modifier = Modifier.fillMaxWidth(),
                )
                CCSettingDivider(hasIcon = false)
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(pal.card)
                        .padding(start = 16.dp, top = 14.dp, end = 16.dp, bottom = 16.dp),
                ) {
                    val savedGreen = listOf(Color(0xFF22C55E), Color(0xFF16A34A))
                    val rewardGold = listOf(Color(0xFFE5B842), Color(0xFFD49A24))
                    QrCapsuleButton(
                        text = when {
                            savingQr -> "正在保存到相册…"
                            qrSaved -> "已保存到系统相册"
                            else -> "保存赞赏码到相册"
                        },
                        icon = if (qrSaved) CCIcons.Check else CCIcons.Download,
                        background = Brush.linearGradient(if (qrSaved) savedGreen else rewardGold),
                        contentColor = Color.White,
                        enabled = !savingQr,
                        shadowColor = (if (qrSaved) Color(0xFF16A34A) else Color(0xFFD49A24)).copy(alpha = 0.28f),
                        onClick = onSaveQr,
                    )
                }
            }
        }

        SolidCard(modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("使用方式", color = pal.text, fontSize = 16.5.sp, fontWeight = FontWeight.Bold)
                Text(
                    "保存上方微信赞赏码到相册，打开微信「扫一扫」从相册识别即可（微信赞赏码仅展示昵称，安全透明）。谢谢你愿意支持这个小小的校园助手继续变好。",
                    color = pal.secondary,
                    fontSize = 13.5.sp,
                    lineHeight = 21.sp,
                )
            }
        }

        if (manifest.published) {
            SolidCard(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.Top,
                    ) {
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .padding(end = 12.dp),
                            verticalArrangement = Arrangement.spacedBy(3.dp),
                        ) {
                            Text(manifest.title, color = pal.text, fontSize = 16.5.sp, fontWeight = FontWeight.Bold)
                            Text(manifest.subtitle, color = pal.secondary, fontSize = 13.sp)
                        }
                        Box(
                            modifier = Modifier
                                .size(34.dp)
                                .clip(RoundedCornerShape(CCRadius.Full))
                                .background(pal.field)
                                .graphicsLayer { alpha = if (loading) 0.65f else 1f }
                                .semantics { contentDescription = "刷新致谢名单" }
                                .clickableNoRipple(enabled = !loading, onClick = onRefreshSponsors),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = CCIcons.Refresh,
                                contentDescription = "刷新致谢名单",
                                tint = pal.secondary,
                                modifier = Modifier
                                    .size(16.dp)
                                    .then(if (loading) Modifier.rotate(spinDegrees) else Modifier),
                            )
                        }
                    }

                    if (podium.size == 3) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = 8.dp),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalAlignment = Alignment.Bottom,
                        ) {
                            podium.forEachIndexed { idx, entry ->
                                val rank = when (idx) {
                                    1 -> 1
                                    0 -> 2
                                    else -> 3
                                }
                                val medal = when (rank) {
                                    1 -> "🥇"
                                    2 -> "🥈"
                                    else -> "🥉"
                                }
                                val (pillarHeight, pillarGradient) = when (rank) {
                                    1 -> 82.dp to listOf(Color(0xFFB88C38), Color(0xFF6B5224))
                                    2 -> 62.dp to listOf(Color(0xFF64748B), Color(0xFF334155))
                                    else -> 48.dp to listOf(Color(0xFF9A5B3B), Color(0xFF5B3623))
                                }
                                Column(
                                    modifier = Modifier.weight(1f),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(4.dp),
                                ) {
                                    Text(medal, fontSize = 24.sp, lineHeight = 24.sp)
                                    Text(
                                        entry.name,
                                        color = pal.text,
                                        fontSize = 13.5.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        textAlign = TextAlign.Center,
                                    )
                                    Text(
                                        "¥%.2f".format(Locale.US, entry.amount),
                                        color = pal.secondary,
                                        fontSize = 12.sp,
                                        maxLines = 1,
                                        textAlign = TextAlign.Center,
                                    )
                                    if (!entry.note.isNullOrBlank()) {
                                        Text(
                                            "“${entry.note}”",
                                            color = pal.secondary.copy(alpha = 0.9f),
                                            fontSize = 11.sp,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            textAlign = TextAlign.Center,
                                        )
                                    }
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(top = 4.dp)
                                            .height(pillarHeight)
                                            .clip(
                                                RoundedCornerShape(
                                                    topStart = 14.dp,
                                                    topEnd = 14.dp,
                                                    bottomStart = 8.dp,
                                                    bottomEnd = 8.dp,
                                                ),
                                            )
                                            .background(Brush.verticalGradient(pillarGradient)),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        Text(
                                            rank.toString(),
                                            color = Color.White,
                                            fontSize = 16.sp,
                                            fontWeight = FontWeight.Bold,
                                        )
                                    }
                                }
                            }
                        }
                    }

                    if (rest.isNotEmpty()) {
                        Column(modifier = Modifier.fillMaxWidth()) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 2.dp, vertical = 10.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text("昵称", color = pal.secondary, fontSize = 12.sp)
                                Text("赞赏金额", color = pal.secondary, fontSize = 12.sp)
                            }
                            CCSettingDivider(hasIcon = false)
                            rest.forEachIndexed { idx, entry ->
                                if (idx > 0) CCSettingDivider(hasIcon = false)
                                val meta = listOfNotNull(
                                    entry.note?.takeIf { it.isNotBlank() },
                                    entry.date?.takeIf { it.isNotBlank() },
                                ).joinToString(" · ")
                                val medal = if (podium.isEmpty()) {
                                    when (idx) {
                                        0 -> "🥇"
                                        1 -> "🥈"
                                        else -> null
                                    }
                                } else null
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 2.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .weight(1f)
                                            .padding(end = 12.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                                    ) {
                                        if (medal != null) {
                                            Text(medal, fontSize = 20.sp, lineHeight = 20.sp)
                                        }
                                        Column(
                                            modifier = Modifier.weight(1f),
                                            verticalArrangement = Arrangement.spacedBy(2.dp),
                                        ) {
                                            Text(
                                                entry.name,
                                                color = pal.text,
                                                fontSize = 14.sp,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                            )
                                            if (meta.isNotEmpty()) {
                                                Text(
                                                    meta,
                                                    color = pal.secondary,
                                                    fontSize = 12.sp,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis,
                                                )
                                            }
                                        }
                                    }
                                    Text(
                                        "¥%.2f".format(Locale.US, entry.amount),
                                        color = pal.accent,
                                        fontSize = 14.sp,
                                        fontWeight = FontWeight.Bold,
                                    )
                                }
                            }
                        }
                    } else if (podium.isEmpty()) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(14.dp))
                                .background(pal.field)
                                .padding(horizontal = 10.dp, vertical = 20.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                if (showInitialLoading) "正在同步最新致谢名单…" else "虚位以待，成为第一位投喂科小喵的同学～",
                                color = pal.secondary,
                                fontSize = 13.5.sp,
                                textAlign = TextAlign.Center,
                            )
                        }
                    }
                }
            }
        }
        Spacer(Modifier.height(20.dp))
    }

    if (sponsorGuideOpen) {
        AlertDialog(
            onDismissRequest = onDismissGuide,
            title = { Text("赞赏码已保存到相册") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        "打开微信「扫一扫」，从相册选择刚保存的赞赏码即可完成赞赏。",
                        color = pal.secondary,
                        fontSize = 14.sp,
                        lineHeight = 21.sp,
                    )
                    Text(
                        "赞助成功后，欢迎加入$QQ_GROUP_NAME（群号 $QQ_GROUP_NUMBER）——作者会优先关注并重点处理赞助者的 Bug 反馈与功能建议；如果想在致谢榜留名，也可以在群里发个消息备注昵称。",
                        color = pal.secondary,
                        fontSize = 14.sp,
                        lineHeight = 21.sp,
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = onOpenFeedback) { Text("去反馈交流群") }
            },
            dismissButton = {
                TextButton(onClick = onDismissGuide) { Text("知道了") }
            },
        )
    }
}

@Composable
private fun FeedbackSubPage(pal: PfPalette, onBack: () -> Unit, onToast: (String) -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var groupCopied by remember { mutableStateOf(false) }
    var copiedJob by remember { mutableStateOf<Job?>(null) }

    val (savingGroupQr, groupQrSaved, onSaveGroupQr) = rememberQrGallerySaver(
        resId = R.drawable.qq_group_qr,
        filePrefix = "KeXiaoMiao-QQ-Group-QR",
        onSaved = { onToast("群二维码已保存到相册，可打开 QQ 扫一扫加入") },
        onFailed = { onToast("保存失败，请直接截屏识别") },
    )

    DisposableEffect(Unit) {
        onDispose { copiedJob?.cancel() }
    }

    FeedbackSubPageContent(
        groupCopied = groupCopied,
        savingGroupQr = savingGroupQr,
        groupQrSaved = groupQrSaved,
        onBack = onBack,
        onCopyGroupNumber = {
            val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
            cm?.setPrimaryClip(ClipData.newPlainText("qq", QQ_GROUP_NUMBER))
            groupCopied = true
            copiedJob?.cancel()
            copiedJob = scope.launch {
                delay(2400L)
                groupCopied = false
            }
            onToast("已复制 QQ 群号 $QQ_GROUP_NUMBER")
        },
        onSaveGroupQr = onSaveGroupQr,
    )
}

@Composable
internal fun FeedbackSubPageContent(
    groupCopied: Boolean,
    savingGroupQr: Boolean,
    groupQrSaved: Boolean,
    onBack: () -> Unit,
    onCopyGroupNumber: () -> Unit,
    onSaveGroupQr: () -> Unit,
) {
    val pal = pfPalette()
    val dark = LocalIsDark.current
    Column(
        modifier = Modifier
            .fillMaxSize()
            // DS-17：不整屏铺实色，让根组合的画布渐变透上来
            .verticalScroll(rememberScrollState())
            .padding(horizontal = CCSpace.Side, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        PfSubHeader(title = "反馈交流", backLabel = "返回设置", onBack = onBack, pal = pal)

        SolidCard(modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(QQ_GROUP_NAME, color = pal.text, fontSize = 16.5.sp, fontWeight = FontWeight.Bold)
                Text(
                    "遇到 Bug、想提功能建议或使用中有疑问，欢迎加入 QQ 群直接反馈交流。群号：$QQ_GROUP_NUMBER。",
                    color = pal.secondary,
                    fontSize = 13.5.sp,
                    lineHeight = 21.sp,
                )
            }
        }

        SolidCard(modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.fillMaxWidth()) {
                Image(
                    painter = painterResource(R.drawable.qq_group_qr),
                    contentDescription = "${QQ_GROUP_NAME}二维码",
                    contentScale = ContentScale.FillWidth,
                    modifier = Modifier.fillMaxWidth(),
                )
                CCSettingDivider(hasIcon = false)
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(pal.card)
                        .padding(start = 16.dp, top = 14.dp, end = 16.dp, bottom = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    val copiedGreen = listOf(Color(0xFF22C55E), Color(0xFF16A34A))
                    val primaryGrad = if (dark) {
                        listOf(CCDarkColor.IrisTop, CCDarkColor.Iris)
                    } else {
                        listOf(CCColor.IrisTop, CCColor.Iris)
                    }
                    QrCapsuleButton(
                        text = if (groupCopied) "已复制群号 $QQ_GROUP_NUMBER" else "复制 QQ 群号 $QQ_GROUP_NUMBER",
                        icon = if (groupCopied) CCIcons.Check else CCIcons.Copy,
                        background = Brush.verticalGradient(if (groupCopied) copiedGreen else primaryGrad),
                        contentColor = Color.White,
                        onClick = onCopyGroupNumber,
                    )
                    QrCapsuleButton(
                        text = when {
                            savingGroupQr -> "正在保存到相册…"
                            groupQrSaved -> "已保存到系统相册"
                            else -> "保存群二维码到相册"
                        },
                        icon = if (groupQrSaved) CCIcons.Check else CCIcons.Download,
                        background = SolidColor(pal.field),
                        contentColor = pal.text,
                        enabled = !savingGroupQr,
                        borderColor = pal.cardBorder,
                        onClick = onSaveGroupQr,
                    )
                }
            }
        }

        SolidCard(modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("加入方式", color = pal.text, fontSize = 16.5.sp, fontWeight = FontWeight.Bold)
                Text(
                    "点击「复制 QQ 群号」后打开 QQ 搜索群号即可加入，也可以保存上方二维码到相册，在 QQ「扫一扫」中从相册识别进群。",
                    color = pal.secondary,
                    fontSize = 13.5.sp,
                    lineHeight = 21.sp,
                )
            }
        }
        Spacer(Modifier.height(20.dp))
    }
}

@Composable
private fun PfSubHeader(
    title: String,
    backLabel: String,
    onBack: () -> Unit,
    pal: PfPalette,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 6.dp, bottom = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Box(
            modifier = Modifier
                .size(40.dp)
                .clip(RoundedCornerShape(CCRadius.Full))
                .background(pal.card)
                .border(1.dp, pal.cardBorder, RoundedCornerShape(CCRadius.Full))
                .clickableNoRipple(onClick = onBack),
            contentAlignment = Alignment.Center,
        ) {
            Icon(CCIcons.Left, contentDescription = backLabel, tint = pal.text, modifier = Modifier.size(18.dp))
        }
        Text(title, color = pal.text, fontSize = 21.sp, fontWeight = FontWeight.Bold)
    }
}

@Composable
private fun PfSettingsGroup(
    pal: PfPalette,
    content: @Composable androidx.compose.foundation.layout.ColumnScope.() -> Unit,
) {
    SolidCard(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.fillMaxWidth(), content = content)
    }
}

@Composable
private fun PfSearchField(query: String, onQuery: (String) -> Unit, pal: PfPalette) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(44.dp)
            .clip(RoundedCornerShape(CCRadius.Full))
            .background(pal.field)
            .padding(start = 15.dp, end = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Icon(CCIcons.Search, contentDescription = null, tint = pal.secondary, modifier = Modifier.size(17.dp))
        BasicTextField(
            value = query,
            onValueChange = onQuery,
            singleLine = true,
            textStyle = TextStyle(color = pal.text, fontSize = 15.sp),
            cursorBrush = SolidColor(pal.accent),
            modifier = Modifier.weight(1f),
            decorationBox = { inner ->
                if (query.isEmpty()) {
                    Text("搜索设置项", color = pal.secondary.copy(alpha = 0.85f), fontSize = 15.sp)
                }
                inner()
            },
        )
        if (query.isNotEmpty()) {
            Box(
                modifier = Modifier
                    .size(32.dp)
                    .clip(RoundedCornerShape(CCRadius.Full))
                    .clickableNoRipple { onQuery("") },
                contentAlignment = Alignment.Center,
            ) {
                Icon(CCIcons.Close, contentDescription = "清除搜索", tint = pal.secondary, modifier = Modifier.size(15.dp))
            }
        }
    }
}

@Composable
private fun PfChoiceRow(
    label: String,
    selected: Boolean,
    icon: ImageVector,
    pal: PfPalette,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier
            .clip(RoundedCornerShape(14.dp))
            .background(if (selected) pal.badgeBg else pal.field)
            .border(1.dp, if (selected) pal.accent.copy(alpha = 0.4f) else Color.Transparent, RoundedCornerShape(14.dp))
            .semantics {
                role = Role.RadioButton
                contentDescription = label
                stateDescription = if (selected) "已选中" else "未选中"
            }
            .clickableNoRipple(role = Role.RadioButton, onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Icon(icon, contentDescription = null, tint = if (selected) pal.accent else pal.secondary, modifier = Modifier.size(17.dp))
        Text(
            label,
            color = if (selected) pal.accent else pal.text,
            fontSize = 14.sp,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
            modifier = Modifier.weight(1f),
        )
        if (selected) {
            Icon(CCIcons.Check, contentDescription = null, tint = pal.accent, modifier = Modifier.size(16.dp))
        }
    }
}

private data class SearchHit(
    val title: String,
    val desc: String?,
    val icon: String,
    val onClick: () -> Unit,
)

private fun iconOf(name: String): ImageVector = when (name) {
    "cat" -> CCIcons.Cat
    "user" -> CCIcons.User
    "sync" -> CCIcons.Sync
    "sun" -> CCIcons.Sun
    "bell" -> CCIcons.Bell
    "refresh" -> CCIcons.Refresh
    "book" -> CCIcons.Book
    "heart" -> CCIcons.Heart
    "chat" -> CCIcons.Chat
    "storage" -> CCIcons.Storage
    "logout" -> CCIcons.Logout
    "warning" -> CCIcons.Warning
    "bolt" -> CCIcons.Bolt
    else -> CCIcons.Info
}

@Composable
private fun LiveGuideItem(label: String, value: String, pal: PfPalette) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(pal.field)
            .padding(horizontal = 10.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, color = pal.secondary, fontSize = 12.5.sp, modifier = Modifier.weight(1f))
        Text(value, color = pal.text, fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold)
    }
}
