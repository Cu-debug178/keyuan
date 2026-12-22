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
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.EaseInOutSine
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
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
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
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
import cn.edu.haust.campusassistant.core.datastore.CampusAccount
import cn.edu.haust.campusassistant.core.datastore.ThemeMode
import cn.edu.haust.campusassistant.core.datastore.UserPreferences
import cn.edu.haust.campusassistant.core.design.component.CCDialog
import cn.edu.haust.campusassistant.core.design.component.CCGlassButton
import cn.edu.haust.campusassistant.core.design.component.CCGlassSize
import cn.edu.haust.campusassistant.core.design.component.CCGlassVariant
import cn.edu.haust.campusassistant.core.design.component.CCIosIconTone
import cn.edu.haust.campusassistant.core.design.component.CCModal
import cn.edu.haust.campusassistant.core.design.component.CCPageHeader
import cn.edu.haust.campusassistant.core.design.component.CCSettingDivider
import cn.edu.haust.campusassistant.core.design.component.CCSettingGroupLabel
import cn.edu.haust.campusassistant.core.design.component.CCSettingRow
import cn.edu.haust.campusassistant.core.design.component.CCSettingTone
import cn.edu.haust.campusassistant.core.design.component.CCSwitch
import cn.edu.haust.campusassistant.core.design.component.clickableNoRipple
import cn.edu.haust.campusassistant.core.design.component.pressScale
import cn.edu.haust.campusassistant.core.design.icon.CCIcons
import cn.edu.haust.campusassistant.core.design.theme.LocalHaptics
import cn.edu.haust.campusassistant.core.design.theme.LocalIsDark
import cn.edu.haust.campusassistant.core.design.theme.LocalReducedMotion
import cn.edu.haust.campusassistant.core.design.theme.LocalTabBarInset
import cn.edu.haust.campusassistant.core.design.token.CCColor
import cn.edu.haust.campusassistant.core.design.token.CCDarkColor
import cn.edu.haust.campusassistant.core.design.token.CCMotion
import cn.edu.haust.campusassistant.core.design.token.CCRadius
import cn.edu.haust.campusassistant.core.design.token.CCSpace
import cn.edu.haust.campusassistant.core.network.CampusAuthDiag
import cn.edu.haust.campusassistant.feature.study.CampusAuthTarget
import cn.edu.haust.campusassistant.feature.study.ChaoxingParser
import cn.edu.haust.campusassistant.feature.study.BellSchedule
import cn.edu.haust.campusassistant.ui.screen.home.CampusMapPois
import cn.edu.haust.campusassistant.widget.CampusGlanceWidget
import java.time.LocalDate
import java.time.LocalTime

/** 我的页子页 —— 对齐参考端 `ProfileSubPage`（`Profile.tsx:24`）。 */
enum class ProfileSubPage { ROOT, ABOUT, PRIVACY, SUPPORT, FEEDBACK, NOTIFICATIONS, WIDGETS }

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
    val pressed: Color,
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
            pressed = Pf.pressedDark,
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
            pressed = Pf.pressedLight,
        )
    }
}

private fun ProfileSubPage.depth(): Int = when (this) {
    ProfileSubPage.ROOT -> 0
    ProfileSubPage.PRIVACY -> 2
    else -> 1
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
    onOpenChargers: () -> Unit = {},
    onOpenNotificationSettings: () -> Unit = {},
    /** DS-07：是否进入子页（`page != ROOT`）—— 根组合据此隐藏底栏（参考端 `.mobile-nav.in-sub`）。 */
    onInSubChange: (Boolean) -> Unit = {},
    hasUpdate: Boolean = false,
    feedbackRequest: Int = 0,
    onFeedbackRequestConsumed: () -> Unit = {},
    onToast: ((String) -> Unit)? = null,
) {
    val app = campus()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val pal = pfPalette()

    val prefs by app.prefs.preferences.collectAsState(initial = UserPreferences())
    val studyState by app.study.state.collectAsState()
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
    var showCampusDialog by remember { mutableStateOf(false) }
    var showResetDeviceConfirm by remember { mutableStateOf(false) }
    var showSchoolAccount by remember { mutableStateOf(false) }
    var showClearCampusConfirm by remember { mutableStateOf(false) }
    var showLogoutChaoxingConfirm by remember { mutableStateOf(false) }
    var statusNote by remember { mutableStateOf("") }
    var deviceBusy by remember { mutableStateOf(false) }
    var dataSyncing by remember { mutableStateOf(false) }
    var clearingCache by remember { mutableStateOf(false) }
    var pushScheduledCount by remember { mutableStateOf(0) }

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

    fun syncCampusData() {
        if (dataSyncing) return
        if (prefs.demoMode) {
            statusNote = "绑定校园账号后即可同步真实数据"
            return
        }
        dataSyncing = true
        scope.launch {
            try {
                app.homeRefresh.refresh(prefs, force = true)
                statusNote = "数据同步完成"
            } catch (cancelled: kotlinx.coroutines.CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                statusNote = "数据同步失败，请稍后重试"
            } finally {
                dataSyncing = false
            }
        }
    }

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
            onToast?.invoke(statusNote) ?: Toast.makeText(context, statusNote, Toast.LENGTH_SHORT).show()
            statusNote = ""
        }
    }

    // ── 主/子页状态（深度感知方向性过渡，1:1 对齐 profile-system.css）────
    val dark = LocalIsDark.current
    val reduced = LocalReducedMotion.current
    val haptics = LocalHaptics.current
    val density = LocalDensity.current
    val tabBarInset = LocalTabBarInset.current
    val enterSlidePx = with(density) { 28.dp.roundToPx() }
    val returnSlidePx = with(density) { 18.dp.roundToPx() }

    val userPrefs = prefs
    val loggedIn = !userPrefs.demoMode && studyState.schoolSessionVerified
    val studentName = studyState.courses.studentName
    val accountValue = when {
        userPrefs.demoMode -> "演示模式"
        loggedIn -> listOf("已登录", studentName).filter(String::isNotBlank).joinToString(" · ")
        else -> "未登录"
    }
    val term = studyState.courses.term
    val updateValue = if (hasUpdate) "发现新版本" else "v${BuildConfig.VERSION_NAME}"
    val pushPrefs = userPrefs.pushPrefs
    val pushEnabled = pushPrefs.enabled
    LaunchedEffect(page, pushPrefs, studyState.courses.fetchedAt) {
        if (page == ProfileSubPage.ROOT) {
            pushScheduledCount = withContext(Dispatchers.IO) {
                cn.edu.haust.campusassistant.PushRuntime.scheduledCount(context)
            }
        }
    }
    val pushValue = when {
        pushEnabled && pushScheduledCount > 0 -> "已开启 · $pushScheduledCount 项"
        pushEnabled -> "已开启"
        studyState.courses.courses.isNotEmpty() -> "可开启"
        else -> "未开启"
    }
    val lastSync = remember(studyState.courses.fetchedAt) {
        if (studyState.courses.fetchedAt > 0) {
            val t = java.time.Instant.ofEpochMilli(studyState.courses.fetchedAt)
                .atZone(java.time.ZoneId.systemDefault()).toLocalTime()
            "%02d:%02d".format(t.hour, t.minute)
        } else ""
    }
    val syncingCampusData = dataSyncing || studyState.eamsBusy
    val syncValue = if (syncingCampusData) "正在同步…" else if (lastSync.isNotEmpty()) "上次 $lastSync" else "立即同步"

    fun toggleBackgroundPoll(want: Boolean, onChanged: () -> Unit = {}) {
        if (deviceBusy || deviceRevoked) return
        deviceBusy = true
        scope.launch {
            try {
                if (want) {
                    val granted = app.requestNotificationPermission()
                    val status = withContext(Dispatchers.IO) { app.chargeLive.refreshStatus() }
                    if (!granted && (!status.notificationsEnabled || !status.permissionGranted)) {
                        statusNote = "请先开启系统通知权限"
                        app.chargeLive.openNotificationSettings()
                        return@launch
                    }
                }
                withContext(Dispatchers.IO) { app.chargeLive.setBackgroundPoll(want) }
                app.chargeLive.refreshStatus()
                statusNote = if (want) "已开启 15 分钟后台空闲轮询" else "已关闭后台空闲轮询"
                refreshChargeDevice()
                onChanged()
            } catch (cancelled: kotlinx.coroutines.CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                statusNote = "后台轮询设置失败，请稍后再试"
            } finally {
                deviceBusy = false
            }
        }
    }

    fun clearBusinessCaches() {
        if (clearingCache) return
        clearingCache = true
        scope.launch {
            try {
                app.homeRefresh.clearBusinessCaches()
                CampusGlanceWidget.refreshAll(context)
                statusNote = "已清除本地业务缓存"
            } catch (cancelled: kotlinx.coroutines.CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                statusNote = "清理缓存失败，请稍后重试"
            } finally {
                clearingCache = false
            }
        }
    }

    fun toggleChargePolling() = toggleBackgroundPoll(!liveStatus.backgroundPollEnabled)

    fun showChargeLive() {
        if (deviceBusy) return
        deviceBusy = true
        scope.launch {
            try {
                if (liveStatus.liveActive) {
                    withContext(Dispatchers.IO) { app.chargeLive.stop() }
                    app.chargeLive.refreshStatus()
                    statusNote = "已关闭充电灵动岛实况"
                } else {
                    liveStatusSnapshot = app.chargeLive.refreshStatus()
                    showLiveGuide = true
                }
                refreshChargeDevice()
            } catch (cancelled: kotlinx.coroutines.CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                statusNote = "无法更新充电实况，请稍后再试"
            } finally {
                deviceBusy = false
            }
        }
    }

    fun rotateChargeDevice() {
        if (deviceBusy || !deviceActive) return
        deviceBusy = true
        scope.launch {
            try {
                withContext(Dispatchers.IO) { app.chargeStore.rotateDeviceToken() }
                statusNote = "设备凭证已轮换"
                refreshChargeDevice()
            } catch (cancelled: kotlinx.coroutines.CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                statusNote = "轮换失败，请稍后再试"
            } finally {
                deviceBusy = false
            }
        }
    }

    fun confirmResetChargeDevice() {
        if (!deviceBusy && deviceActive) showResetDeviceConfirm = true
    }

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

    fun updateChargeDeviceInfo() {
        refreshChargeDevice()
        statusNote = "充电设备 · $deviceStatusText"
    }

    val searchTerms = query.trim().lowercase().split(Regex("\\s+")).filter { it.isNotEmpty() }
    val searchActive = searchTerms.isNotEmpty()
    fun rowMatches(title: String, desc: String?, value: String?, group: String): Boolean {
        val text = listOfNotNull(title, desc, value, group).joinToString(" ").lowercase()
        return searchTerms.all { text.contains(it) }
    }

    AnimatedContent(
        targetState = page,
        transitionSpec = {
            if (reduced) {
                fadeIn(tween(0)).togetherWith(fadeOut(tween(0)))
            } else {
                val forward = targetState.depth() >= initialState.depth()
                if (forward) {
                    (fadeIn(tween(320, easing = CCMotion.SpringEasing)) +
                        slideInHorizontally(tween(320, easing = CCMotion.SpringEasing)) { enterSlidePx } +
                        scaleIn(
                            initialScale = 0.985f,
                            animationSpec = tween(320, easing = CCMotion.SpringEasing),
                        ))
                        .togetherWith(fadeOut(tween(180)))
                } else {
                    (fadeIn(
                        initialAlpha = 0.45f,
                        animationSpec = tween(280, easing = CCMotion.SpringEasing),
                    ) +
                        slideInHorizontally(tween(280, easing = CCMotion.SpringEasing)) { -returnSlidePx } +
                        scaleIn(
                            initialScale = 0.988f,
                            animationSpec = tween(280, easing = CCMotion.SpringEasing),
                        ))
                        .togetherWith(fadeOut(tween(160)))
                }
            }
        },
        modifier = Modifier.fillMaxSize(),
        label = "profilePageTransition",
    ) { currentPage ->
        when (currentPage) {
            ProfileSubPage.WIDGETS -> {
                WidgetSettingsScreen(onBack = { page = ProfileSubPage.ROOT }, onToast = { statusNote = it })
            }
            ProfileSubPage.NOTIFICATIONS -> {
                PushSettingsScreen(
                    onBack = { page = ProfileSubPage.ROOT },
                    onToast = { statusNote = it },
                    onOpenNotificationSettings = onOpenNotificationSettings,
                )
            }
            ProfileSubPage.PRIVACY -> {
                PrivacySubPage(
                    onBack = { page = ProfileSubPage.ABOUT },
                    pal = pal,
                    dauEnabled = prefs.dauEnabled,
                    onDauChange = { enabled ->
                        if (!enabled) app.disableStatisticsNow()
                        scope.launch {
                            runCatching { app.setStatisticsEnabled(enabled) }.onFailure {
                                statusNote = "隐私设置保存失败，请重试"
                            }
                        }
                    },
                )
            }
            ProfileSubPage.ABOUT -> {
                AboutSubPage(
                    pal = pal,
                    prefs = prefs,
                    versionName = BuildConfig.VERSION_NAME,
                    term = term,
                    hasUpdate = hasUpdate,
                    onBack = { page = ProfileSubPage.ROOT },
                    onOpenPrivacy = { page = ProfileSubPage.PRIVACY },
                    onOpenUpdateSettings = { onOpenUpdateSettings?.invoke() },
                )
            }
            ProfileSubPage.SUPPORT -> {
                SupportSubPage(
                    pal = pal,
                    onBack = { page = ProfileSubPage.ROOT },
                    onOpenFeedback = { page = ProfileSubPage.FEEDBACK },
                    onToast = { statusNote = it },
                )
            }
            ProfileSubPage.FEEDBACK -> {
                FeedbackSubPage(
                    pal = pal,
                    onBack = { page = ProfileSubPage.ROOT },
                    onToast = { statusNote = it },
                )
            }
            ProfileSubPage.ROOT -> {
                val syncIconSpin = if (studyState.eamsBusy && !reduced) {
                    val tr = rememberInfiniteTransition(label = "pfSyncPillSpin")
                    val d by tr.animateFloat(
                        initialValue = 0f,
                        targetValue = 360f,
                        animationSpec = infiniteRepeatable(tween(1000, easing = LinearEasing)),
                        label = "pfSyncPillDeg",
                    )
                    d
                } else 0f

                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = CCSpace.Side)
                        .padding(top = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    Text(
                        "我的",
                        color = pal.text,
                        fontSize = 34.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = (-0.4).sp,
                        modifier = Modifier.padding(start = 4.dp, top = 10.dp, bottom = 2.dp),
                    )

                    PfSearchField(query = query, onQuery = { query = it }, pal = pal)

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
                            Icon(
                                CCIcons.Sync,
                                contentDescription = null,
                                tint = pal.accent,
                                modifier = Modifier.size(15.dp).rotate(syncIconSpin),
                            )
                            Text("正在同步校园数据…", color = pal.secondary, fontSize = 13.sp)
                        }
                    }

                    if (!searchActive) {
                        val idShape = RoundedCornerShape(22.dp)
                        val idInteraction = remember { MutableInteractionSource() }
                        val idPressed by idInteraction.collectIsPressedAsState()
                        val idBg by animateColorAsState(
                            targetValue = if (idPressed) pal.pressed else pal.card,
                            animationSpec = tween(CCMotion.duration(180, reduced)),
                            label = "pfIdentityBg",
                        )
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .pressScale(idInteraction, targetScale = 0.978f, durationMs = 220)
                                .clip(idShape)
                                .background(idBg, idShape)
                                .border(1.dp, pal.cardBorder, idShape)
                                .clickableNoRipple(interactionSource = idInteraction) {
                                    haptics.light()
                                    page = ProfileSubPage.ABOUT
                                }
                                .padding(horizontal = 16.dp, vertical = 15.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(14.dp),
                        ) {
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
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text("版本 ${BuildConfig.VERSION_NAME}", color = pal.secondary, fontSize = 12.8.sp)
                                    Text(" · ", color = pal.secondary, fontSize = 12.8.sp)
                                    Text(
                                        text = if (hasUpdate) "发现新版本" else "正式版",
                                        color = if (hasUpdate) pal.accent else pal.secondary,
                                        fontSize = 12.8.sp,
                                        fontWeight = if (hasUpdate) FontWeight.SemiBold else FontWeight.Normal,
                                    )
                                }
                            }
                            Icon(CCIcons.Arrow, contentDescription = null, tint = pal.mutedIcon, modifier = Modifier.size(14.dp))
                        }

                        // ── 第一组 ────────────────────────────────────────────
                        PfSettingsGroup(pal = pal) {
                            CCSettingRow(
                                title = "教务账号",
                                value = accountValue,
                                icon = CCIcons.User,
                                iosTone = CCIosIconTone.Blue,
                                dot = loggedIn,
                                onClick = { if (loggedIn) showSchoolAccount = true else onOpenAuth(CampusAuthTarget.EAMS) },
                            )
                            CCSettingDivider(iosIcon = true)
                            CCSettingRow(
                                title = "数据同步",
                                value = syncValue,
                                icon = CCIcons.Sync,
                                iosTone = CCIosIconTone.Green,
                                syncing = syncingCampusData,
                                onClick = ::syncCampusData,
                            )
                            CCSettingDivider(iosIcon = true)
                            CCSettingRow(
                                title = "外观主题",
                                value = prefs.themeMode.label,
                                icon = CCIcons.Sun,
                                iosTone = CCIosIconTone.Amber,
                                onClick = { showThemeDialog = true },
                            )
                            CCSettingDivider(iosIcon = true)
                            CCSettingRow(
                                title = "默认校区",
                                description = "首页地图与充电桩列表、统计通用",
                                value = if (prefs.mapCampus == "kaiyuan") "开元校区" else "西苑校区",
                                icon = CCIcons.Map,
                                iosTone = CCIosIconTone.Teal,
                                onClick = { showCampusDialog = true },
                            )
                            CCSettingDivider(iosIcon = true)
                            CCSettingRow(
                                title = "推送与提醒",
                                description = if (pushEnabled) "上课、考试、作业、低电量与早报原生通知" else "开启后按课表与待办自动发送系统提醒",
                                value = pushValue,
                                icon = CCIcons.Bell,
                                iosTone = CCIosIconTone.Red,
                                dot = pushEnabled,
                                badge = !pushEnabled && studyState.courses.courses.isNotEmpty(),
                                onClick = onOpenPushSettings ?: { page = ProfileSubPage.NOTIFICATIONS },
                            )
                            CCSettingDivider(iosIcon = true)
                            CCSettingRow(
                                title = "桌面小组件",
                                icon = CCIcons.Calendar,
                                iosTone = CCIosIconTone.Violet,
                                onClick = { page = ProfileSubPage.WIDGETS },
                            )
                            CCSettingDivider(iosIcon = true)
                            CCSettingRow(
                                title = "软件更新",
                                value = updateValue,
                                badge = hasUpdate,
                                icon = CCIcons.Refresh,
                                iosTone = CCIosIconTone.Violet,
                                onClick = { onOpenUpdateSettings?.invoke() },
                            )
                            CCSettingDivider(iosIcon = true)
                            if (onOpenGuide != null) {
                                CCSettingRow(
                                    title = "河科大生存指北",
                                    description = "报道 / 校园网 / 快递 / 澡堂 / 选课 / 体测 · 致谢 HAUST-guide",
                                    value = "开源指南",
                                    icon = CCIcons.Book,
                                    iosTone = CCIosIconTone.Teal,
                                    onClick = onOpenGuide,
                                )
                                CCSettingDivider(iosIcon = true)
                            }
                            CCSettingRow(
                                title = "支持开发者",
                                value = "致谢",
                                icon = CCIcons.Heart,
                                iosTone = CCIosIconTone.Pink,
                                onClick = { page = ProfileSubPage.SUPPORT },
                            )
                            CCSettingDivider(iosIcon = true)
                            CCSettingRow(
                                title = "反馈交流",
                                value = "QQ 群",
                                icon = CCIcons.Chat,
                                iosTone = CCIosIconTone.Sky,
                                onClick = { page = ProfileSubPage.FEEDBACK },
                            )
                            CCSettingDivider(iosIcon = true)
                            CCSettingRow(
                                title = "重新查看新手引导",
                                icon = CCIcons.Book,
                                iosTone = CCIosIconTone.Blue,
                                onClick = onReplayOnboarding,
                            )
                        }

                        // ── 第二组：存储与账号安全 ───────────────────────────
                        CCSettingGroupLabel("存储与账号安全")
                        PfSettingsGroup(pal = pal) {
                            CCSettingRow(
                                title = "缓存管理",
                                description = "清除本地业务缓存，保留凭据与宿舍绑定",
                                icon = CCIcons.Storage,
                                iosTone = CCIosIconTone.Sky,
                                syncing = clearingCache,
                                enabled = !clearingCache,
                                onClick = ::clearBusinessCaches,
                            )
                            CCSettingDivider(iosIcon = true)
                            CCSettingRow(
                                title = "退出学习通",
                                description = "仅清除学习通会话与缓存，保留教务与电费",
                                value = if (studyState.chaoxing.loggedIn) "已登录" else "未登录",
                                icon = CCIcons.Logout,
                                iosTone = CCIosIconTone.Amber,
                                onClick = { showLogoutChaoxingConfirm = true },
                            )
                            CCSettingDivider(iosIcon = true)
                            CCSettingRow(
                                title = "清除登录凭据",
                                description = "清除全部凭据、会话与账号缓存",
                                icon = CCIcons.Warning,
                                iosTone = CCIosIconTone.Red,
                                tone = CCSettingTone.Red,
                                onClick = { showClearCampusConfirm = true },
                            )
                        }

                        // ── 第三组：充电匿名设备 ─────────────────────────────
                        CCSettingGroupLabel("充电匿名设备")
                        PfSettingsGroup(pal = pal) {
                            CCSettingRow(
                                title = "设备状态",
                                description = "仅用于充电后端，不含任何教务信息",
                                value = deviceStatusText,
                                icon = CCIcons.Bolt,
                                iosTone = CCIosIconTone.Teal,
                                dot = deviceActive && !deviceRevoked,
                                onClick = ::updateChargeDeviceInfo,
                            )
                            CCSettingDivider(iosIcon = true)
                            CCSettingRow(
                                title = "收藏与提醒",
                                description = countsDesc,
                                value = countsValue,
                                icon = CCIcons.Heart,
                                iosTone = CCIosIconTone.Pink,
                                onClick = onOpenChargers,
                            )
                            CCSettingDivider(iosIcon = true)
                            CCSettingRow(
                                title = "后台空闲轮询（15 分钟）",
                                description = lastPollText ?: "应用切到后台后由系统定时检查空口提醒",
                                value = if (liveStatus.backgroundPollEnabled) "已开启" else "未开启",
                                icon = CCIcons.Bell,
                                iosTone = CCIosIconTone.Green,
                                dot = liveStatus.backgroundPollEnabled,
                                syncing = deviceBusy,
                                enabled = !deviceBusy && !deviceRevoked,
                                onClick = ::toggleChargePolling,
                            )
                            CCSettingDivider(iosIcon = true)
                            CCSettingRow(
                                title = "充电灵动岛实况",
                                description = if (liveStatus.liveActive) {
                                    "${liveSummary.ifBlank { "监控中" }} · 点击关闭"
                                } else {
                                    "点此查看开启引导、权限状态并前往挑选插口"
                                },
                                value = if (liveStatus.liveActive) "监控中" else "去开启",
                                icon = CCIcons.Bolt,
                                iosTone = CCIosIconTone.Amber,
                                dot = liveStatus.liveActive,
                                syncing = deviceBusy,
                                enabled = !deviceBusy,
                                onClick = ::showChargeLive,
                            )
                            CCSettingDivider(iosIcon = true)
                            CCSettingRow(
                                title = "轮换设备凭证",
                                description = "换发新的匿名令牌，旧令牌立即失效",
                                icon = CCIcons.Refresh,
                                iosTone = CCIosIconTone.Blue,
                                syncing = deviceBusy,
                                enabled = !deviceBusy && deviceActive,
                                onClick = ::rotateChargeDevice,
                            )
                            CCSettingDivider(iosIcon = true)
                            CCSettingRow(
                                title = "注销并重置设备",
                                description = "吊销匿名设备并清除本机密钥，需二次确认",
                                icon = CCIcons.Logout,
                                iosTone = CCIosIconTone.Red,
                                tone = CCSettingTone.Red,
                                syncing = deviceBusy,
                                enabled = !deviceBusy && deviceActive,
                                onClick = ::confirmResetChargeDevice,
                            )
                        }

                        Text(
                            text = "隐私边界：教务系统、空闲教室、校园通知与学习通均由手机直连官方域名，账号与 Cookie 仅存本机 Android Keystore，绝不经过 charge.qianze.top。",
                            color = pal.secondary.copy(alpha = 0.72f),
                            fontSize = 12.sp,
                            lineHeight = 17.sp,
                            modifier = Modifier.padding(horizontal = 6.dp),
                        )
                        Spacer(Modifier.height(tabBarInset + 12.dp))
                    } else {
                        val results = buildList {
                            if (rowMatches("关于应用", "科小喵 · 版本 ${BuildConfig.VERSION_NAME}", null, "")) {
                                add(SearchHit("关于应用", "科小喵 · 版本 ${BuildConfig.VERSION_NAME}", null, false, false, "cat", CCIosIconTone.Violet) { page = ProfileSubPage.ABOUT })
                            }
                            if (rowMatches("教务账号", null, accountValue, "")) {
                                add(SearchHit("教务账号", null, accountValue, loggedIn, false, "user", CCIosIconTone.Blue) {
                                    if (loggedIn) showSchoolAccount = true else onOpenAuth(CampusAuthTarget.EAMS)
                                })
                            }
                            if (rowMatches("数据同步", null, syncValue, "")) {
                                add(SearchHit("数据同步", null, syncValue, false, false, "sync", CCIosIconTone.Green, onClick = ::syncCampusData))
                            }
                            if (rowMatches("外观主题", null, prefs.themeMode.label, "")) {
                                add(SearchHit("外观主题", null, prefs.themeMode.label, false, false, "sun", CCIosIconTone.Amber) { showThemeDialog = true })
                            }
                            if (rowMatches("默认校区", "首页地图与充电桩列表、统计通用", if (prefs.mapCampus == "kaiyuan") "开元校区" else "西苑校区", "")) {
                                add(SearchHit("默认校区", null, if (prefs.mapCampus == "kaiyuan") "开元校区" else "西苑校区", false, false, "map", CCIosIconTone.Teal) { showCampusDialog = true })
                            }
                            if (rowMatches("推送与提醒", if (pushEnabled) "上课、考试、作业、低电量与早报原生通知" else "开启后按课表与待办自动发送系统提醒", pushValue, "")) {
                                add(SearchHit("推送与提醒", null, pushValue, pushEnabled, !pushEnabled && studyState.courses.courses.isNotEmpty(), "bell", CCIosIconTone.Red) { page = ProfileSubPage.NOTIFICATIONS })
                            }
                            if (rowMatches("软件更新", null, updateValue, "")) {
                                add(SearchHit("软件更新", null, updateValue, false, hasUpdate, "refresh", CCIosIconTone.Violet) { onOpenUpdateSettings?.invoke() })
                            }
                            // Profile.tsx:474-481：桌面小组件拥有独立搜索行。
                            if (rowMatches("桌面小组件", "今日课表 4×2 / 整周课表 4×4 / 校园状态 2×2", "3 款可添加", "")) {
                                add(SearchHit("桌面小组件", "今日课表 4×2 / 整周课表 4×4 / 校园状态 2×2", "3 款可添加", false, false, "calendar", CCIosIconTone.Violet) { page = ProfileSubPage.WIDGETS })
                            }
                            if (onOpenGuide != null && rowMatches("河科大生存指北", "报道 / 校园网 / 快递 / 澡堂 / 选课 / 体测 · 致谢 HAUST-guide", "开源指南", "")) {
                                add(SearchHit("河科大生存指北", null, "开源指南", false, false, "book", CCIosIconTone.Teal, onClick = onOpenGuide))
                            }
                            if (rowMatches("支持开发者", null, "致谢", "")) {
                                add(SearchHit("支持开发者", null, "致谢", false, false, "heart", CCIosIconTone.Pink) { page = ProfileSubPage.SUPPORT })
                            }
                            if (rowMatches("反馈交流", null, "QQ 群", "")) {
                                add(SearchHit("反馈交流", null, "QQ 群", false, false, "chat", CCIosIconTone.Sky) { page = ProfileSubPage.FEEDBACK })
                            }
                            if (rowMatches("重新查看新手引导", null, null, "")) {
                                add(SearchHit("重新查看新手引导", null, null, false, false, "book", CCIosIconTone.Blue, onClick = onReplayOnboarding))
                            }
                            if (rowMatches("存储与账号安全 缓存管理", "清除本地业务缓存，保留凭据与宿舍绑定", null, "存储与账号安全")) {
                                add(SearchHit("缓存管理", "清除本地业务缓存，保留凭据与宿舍绑定", null, false, false, "storage", CCIosIconTone.Sky, enabled = !clearingCache, onClick = ::clearBusinessCaches))
                            }
                            if (rowMatches("退出学习通", "仅清除学习通会话与缓存，保留教务与电费", null, "存储与账号安全")) {
                                add(SearchHit("退出学习通", null, if (studyState.chaoxing.loggedIn) "已登录" else "未登录", false, false, "logout", CCIosIconTone.Amber) { showLogoutChaoxingConfirm = true })
                            }
                            if (rowMatches("清除登录凭据", "清除全部凭据、会话与账号缓存", null, "存储与账号安全")) {
                                add(SearchHit("清除登录凭据", null, null, false, false, "warning", CCIosIconTone.Red, CCSettingTone.Red) { showClearCampusConfirm = true })
                            }
                            if (rowMatches("充电匿名设备 设备状态", "仅用于充电后端，不含任何教务信息", deviceStatusText, "充电匿名设备")) {
                                add(SearchHit("设备状态", "仅用于充电后端，不含任何教务信息", deviceStatusText, deviceActive && !deviceRevoked, false, "bolt", CCIosIconTone.Teal, onClick = ::updateChargeDeviceInfo))
                            }
                            if (rowMatches("收藏与提醒", countsDesc, countsValue, "充电匿名设备")) {
                                add(SearchHit("收藏与提醒", countsDesc, countsValue, false, false, "heart", CCIosIconTone.Pink, onClick = onOpenChargers))
                            }
                            if (rowMatches("后台空闲轮询（15 分钟）", null, null, "充电匿名设备")) {
                                add(SearchHit("后台空闲轮询（15 分钟）", null, if (liveStatus.backgroundPollEnabled) "已开启" else "未开启", liveStatus.backgroundPollEnabled, false, "bell", CCIosIconTone.Green, enabled = !deviceBusy && !deviceRevoked, onClick = ::toggleChargePolling))
                            }
                            if (rowMatches("充电灵动岛实况", null, null, "充电匿名设备")) {
                                add(SearchHit("充电灵动岛实况", null, if (liveStatus.liveActive) "监控中" else "去开启", liveStatus.liveActive, false, "bolt", CCIosIconTone.Amber, enabled = !deviceBusy, onClick = ::showChargeLive))
                            }
                            if (rowMatches("轮换设备凭证", "换发新的匿名令牌，旧令牌立即失效", null, "充电匿名设备")) {
                                add(SearchHit("轮换设备凭证", null, null, false, false, "refresh", CCIosIconTone.Blue, enabled = !deviceBusy && deviceActive, onClick = ::rotateChargeDevice))
                            }
                            if (rowMatches("注销并重置设备", "吊销匿名设备并清除本机密钥，需二次确认", null, "充电匿名设备")) {
                                add(SearchHit("注销并重置设备", null, null, false, false, "logout", CCIosIconTone.Red, CCSettingTone.Red, enabled = !deviceBusy && deviceActive, onClick = ::confirmResetChargeDevice))
                            }
                        }
                        AnimatedContent(
                            targetState = results.isEmpty(),
                            transitionSpec = {
                                fadeIn(tween(CCMotion.duration(220, reduced), easing = CCMotion.SpringEasing))
                                    .togetherWith(fadeOut(tween(CCMotion.duration(120, reduced))))
                            },
                            label = "pfSearchResults",
                        ) { empty ->
                            if (empty) {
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
                                            value = hit.value,
                                            icon = iconOf(hit.icon),
                                            iosTone = hit.iosTone,
                                            tone = hit.tone,
                                            dot = hit.dot,
                                            badge = hit.badge,
                                            enabled = hit.enabled,
                                            onClick = hit.onClick,
                                        )
                                        if (idx < results.lastIndex) CCSettingDivider(iosIcon = true)
                                    }
                                }
                            }
                        }
                        Spacer(Modifier.height(tabBarInset + 12.dp))
                    }
                }
            }
        }
    }

    // ── 外观与主题弹窗 ────────────────────────────────────────────────────
    if (showThemeDialog) {
        CCModal(
            title = "外观与主题",
            subtitle = null,
            onClose = { showThemeDialog = false },
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text("选择适合现在的色调，所有页面即时更新。", color = pal.secondary, fontSize = 13.5.sp)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    ThemeMode.pickerOrder.forEach { mode ->
                        val selected = prefs.themeMode == mode
                        val tileIcon = when (mode) {
                            ThemeMode.LIGHT -> CCIcons.Sun
                            ThemeMode.DARK -> CCIcons.Moon
                            ThemeMode.SYSTEM -> CCIcons.Monitor
                        }
                        val tileInteraction = remember { MutableInteractionSource() }
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .pressScale(tileInteraction, targetScale = 0.96f, durationMs = 160)
                                .clip(RoundedCornerShape(16.dp))
                                .background(if (selected) pal.badgeBg else pal.field)
                                .border(
                                    1.dp,
                                    if (selected) pal.accent else Color.Transparent,
                                    RoundedCornerShape(16.dp),
                                )
                                .semantics {
                                    role = Role.RadioButton
                                    contentDescription = mode.label
                                    stateDescription = if (selected) "已选中" else "未选中"
                                }
                                .clickableNoRipple(role = Role.RadioButton, interactionSource = tileInteraction) {
                                    haptics.light()
                                    scope.launch { app.prefs.setThemeMode(mode) }
                                }
                                .padding(vertical = 14.dp, horizontal = 8.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Icon(
                                imageVector = tileIcon,
                                contentDescription = null,
                                tint = if (selected) pal.accent else pal.secondary,
                                modifier = Modifier.size(20.dp),
                            )
                            Text(
                                text = mode.label,
                                color = if (selected) pal.accent else pal.text,
                                fontSize = 13.5.sp,
                                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                            )
                        }
                    }
                }
                Text("液态玻璃质感（低配或省电时可切换为轻量模式）", color = pal.secondary, fontSize = 13.5.sp)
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
        }
    }

    // ── 默认校区弹窗（全局设置：首页地图 / 充电桩列表与统计共用）──────────
    if (showCampusDialog) {
        CCModal(
            title = "默认校区",
            subtitle = null,
            onClose = { showCampusDialog = false },
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text("首页地图、充电桩列表与统计默认显示所选校区；默认西苑，可随时切换。", color = pal.secondary, fontSize = 13.5.sp)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    PfChoiceRow(
                        label = "西苑校区",
                        selected = prefs.mapCampus != "kaiyuan",
                        icon = CCIcons.Map,
                        pal = pal,
                        modifier = Modifier.weight(1f),
                        onClick = { scope.launch { app.prefs.setMapCampus("xiyuan") } },
                    )
                    PfChoiceRow(
                        label = "开元校区",
                        selected = prefs.mapCampus == "kaiyuan",
                        icon = CCIcons.Map,
                        pal = pal,
                        modifier = Modifier.weight(1f),
                        onClick = { scope.launch { app.prefs.setMapCampus("kaiyuan") } },
                    )
                }
                Text("设置保存在本机，重启后仍生效；首页地图右上角也可快速切换。", color = pal.secondary.copy(alpha = 0.72f), fontSize = 12.sp)
            }
        }
    }

    // ── 充电灵动岛开启引导 ──────────────────────────────────────────────
    if (showLiveGuide) {
        val snapshot = liveStatusSnapshot ?: ChargeLiveIsland.Status()
        val notifOk = snapshot.notificationsEnabled && snapshot.permissionGranted
        val isApi36 = snapshot.supportsPromotedCapsule
        val promotedOk = snapshot.promotedAllowed
        CCModal(
            title = "充电灵动岛开启引导",
            subtitle = null,
            onClose = { showLiveGuide = false },
        ) { requestDismiss ->
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    "点进任意充电中的插口详情页并点击「开启实况」，即可在状态栏/通知栏实时跟踪充电进度，每 5 分钟检查一次，变空闲后立即提醒并自动关闭。",
                    color = pal.secondary,
                    fontSize = 13.5.sp,
                    lineHeight = 20.sp,
                )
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
                Spacer(Modifier.height(4.dp))
                val needsPromoted = isApi36 && !promotedOk
                val needsPermission = !notifOk || needsPromoted
                if (needsPermission) {
                    CCGlassButton(
                        onClick = {
                            scope.launch {
                                if (!notifOk) {
                                    app.requestNotificationPermission()
                                    val status = withContext(Dispatchers.IO) { app.chargeLive.refreshStatus() }
                                    if (!status.notificationsEnabled || !status.permissionGranted) {
                                        app.chargeLive.openNotificationSettings()
                                    }
                                    refreshChargeDevice()
                                } else {
                                    app.chargeLive.openPromotedSettings()
                                }
                            }
                        },
                        variant = CCGlassVariant.Primary,
                        size = CCGlassSize.Lg,
                        block = true,
                        text = if (!notifOk) "前往开启系统通知权限" else "前往开启实况胶囊权限",
                    )
                }
                CCGlassButton(
                    onClick = {
                        requestDismiss()
                        onOpenChargers()
                    },
                    variant = if (needsPermission) CCGlassVariant.Secondary else CCGlassVariant.Primary,
                    size = CCGlassSize.Lg,
                    block = true,
                    text = "去充电桩挑选插口",
                )
                if (!snapshot.backgroundPollEnabled) {
                    CCGlassButton(
                        onClick = { toggleBackgroundPoll(true, requestDismiss) },
                        variant = CCGlassVariant.Secondary,
                        size = CCGlassSize.Md,
                        block = true,
                        enabled = !deviceBusy && !deviceRevoked,
                        text = "同步开启 15 分钟后台轮询",
                    )
                }
                CCGlassButton(
                    onClick = { requestDismiss() },
                    variant = CCGlassVariant.Secondary,
                    size = CCGlassSize.Md,
                    block = true,
                    text = "关闭",
                )
            }
        }
    }

    // ── 注销充电设备确认 ────────────────────────────────────────────────
    if (showResetDeviceConfirm) {
        CCDialog(onClose = { showResetDeviceConfirm = false }) { requestDismiss ->
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text("注销并重置充电设备", color = pal.text, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                Text(
                    "将吊销当前匿名设备凭证并清除本机密钥。下次启动后会注册新设备，原收藏与空闲提醒不会自动转移。",
                    color = pal.secondary,
                    fontSize = 14.sp,
                    lineHeight = 20.sp,
                )
                Text(
                    "仅影响充电后端（charge.qianze.top），不会清除教务、学习通、电费或校园卡数据。",
                    color = pal.secondary,
                    fontSize = 13.sp,
                    lineHeight = 19.sp,
                )
                Spacer(Modifier.height(4.dp))
                CCGlassButton(
                    onClick = {
                        requestDismiss()
                        deviceBusy = true
                        scope.launch {
                            val res = withContext(Dispatchers.IO) {
                                runCatching { app.chargeStore.revokeDevice() }
                            }
                            if (res.isSuccess) {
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
                    variant = CCGlassVariant.Danger,
                    size = CCGlassSize.Lg,
                    block = true,
                    text = "确认注销",
                )
                CCGlassButton(
                    onClick = { requestDismiss() },
                    variant = CCGlassVariant.Secondary,
                    size = CCGlassSize.Md,
                    block = true,
                    text = "取消",
                )
            }
        }
    }

    if (showSchoolAccount && loggedIn) {
        var saved by remember { mutableStateOf<Boolean?>(null) }
        LaunchedEffect(Unit) { saved = app.campusLogin.load(CampusAccount.SCHOOL) != null }
        CCDialog(onClose = { showSchoolAccount = false }) { dismiss ->
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("教务账号管理", color = pal.text, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                Text("当前状态 · $accountValue", color = pal.text)
                Text(when (saved) {
                    true -> "自动续登 · 已通过本机 Keystore 加密保存密码"
                    false -> "自动续登 · 未保存密码（过期需手动登录）"
                    null -> "自动续登 · 检测中…"
                }, color = pal.secondary)
                Text(
                    "当前教务会话有效，无需重复登录（短时间频繁登录可能触发学校统一认证风控）。",
                    color = pal.secondary,
                    fontSize = 13.sp,
                    lineHeight = 19.sp,
                )
                CCGlassButton(
                    onClick = { dismiss(); syncCampusData() },
                    variant = CCGlassVariant.Primary, block = true, text = "立即同步教务数据",
                )
                CCGlassButton(
                    onClick = { dismiss(); onOpenAuth(CampusAuthTarget.EAMS) },
                    variant = CCGlassVariant.Secondary, block = true, text = "切换其他教务账号",
                )
                CCGlassButton(
                    onClick = { showSchoolAccount = false; showClearCampusConfirm = true },
                    variant = CCGlassVariant.Danger, block = true, text = "退出登录并清除凭据",
                )
            }
        }
    }

    // ── 清除登录凭据确认 ────────────────────────────────────────────────
    if (showClearCampusConfirm) {
        CCDialog(onClose = { showClearCampusConfirm = false }) { requestDismiss ->
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text("清除登录凭据？", color = pal.text, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                Text(
                    "将清除本机保存的教务/学习通 Cookie、登录凭据、课表、考试、通知缓存、本地诊断日志与空闲教室令牌（充电桩收藏继续保留）。",
                    color = pal.secondary,
                    fontSize = 14.sp,
                    lineHeight = 20.sp,
                )
                Spacer(Modifier.height(4.dp))
                CCGlassButton(
                    onClick = {
                        requestDismiss()
                        scope.launch {
                            withContext(Dispatchers.IO) {
                                app.study.clearAllCampusData()
                                app.notices.clearAllCache()
                                app.card.clearCache()
                                app.dormPower.clearCredentialsCache()
                                app.aircon.clearCredentialsCache()
                                app.casTokenAuth.clearCache()
                                app.homeRefresh.clearCache()
                                app.prefs.clearBusinessPrefs()
                                CampusAuthDiag.clear()
                                cn.edu.haust.campusassistant.PushRuntime.cancelAllStored(context, clearNotifications = true)
                            }
                            CampusGlanceWidget.refreshAll(context)
                            statusNote = "已清除登录凭据与账号缓存"
                        }
                    },
                    variant = CCGlassVariant.Danger,
                    size = CCGlassSize.Lg,
                    block = true,
                    text = "确认清除",
                )
                CCGlassButton(
                    onClick = { requestDismiss() },
                    variant = CCGlassVariant.Secondary,
                    size = CCGlassSize.Md,
                    block = true,
                    text = "取消",
                )
            }
        }
    }

    // ── 退出学习通确认 ──────────────────────────────────────────────────
    if (showLogoutChaoxingConfirm) {
        CCDialog(onClose = { showLogoutChaoxingConfirm = false }) { requestDismiss ->
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text("退出学习通", color = pal.text, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                Text(
                    "退出后将仅清除学习通的登录会话、Cookie、已保存凭据和本地任务缓存，避免考试期间触发多端检测。",
                    color = pal.secondary,
                    fontSize = 14.sp,
                    lineHeight = 20.sp,
                )
                Text(
                    "教务课表、考试安排、空调/宿舍电费和校园卡的登录态将完整保留。",
                    color = pal.secondary,
                    fontSize = 13.sp,
                    lineHeight = 19.sp,
                )
                Spacer(Modifier.height(4.dp))
                CCGlassButton(
                    onClick = {
                        requestDismiss()
                        scope.launch {
                            val ok = withContext(Dispatchers.IO) {
                                runCatching { app.study.logoutChaoxing() }.isSuccess
                            }
                            statusNote = if (ok) "已退出学习通，教务与电费登录态已保留" else "已清理本地学习通缓存，部分 Cookie 清理失败请重试"
                        }
                    },
                    variant = CCGlassVariant.Primary,
                    size = CCGlassSize.Lg,
                    block = true,
                    text = "确认退出",
                )
                CCGlassButton(
                    onClick = { requestDismiss() },
                    variant = CCGlassVariant.Secondary,
                    size = CCGlassSize.Md,
                    block = true,
                    text = "取消",
                )
            }
        }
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
    term: String,
    hasUpdate: Boolean,
    onBack: () -> Unit,
    onOpenPrivacy: () -> Unit,
    onOpenUpdateSettings: () -> Unit,
) {
    val context = LocalContext.current
    val dark = LocalIsDark.current
    val reduced = LocalReducedMotion.current
    val haptics = LocalHaptics.current
    val week = remember(prefs.weekAnchorWeek, prefs.weekAnchorMonday) {
        BellSchedule.resolveCurrentWeekOrNull(prefs.weekAnchorWeek, prefs.weekAnchorMonday, LocalDate.now()) ?: 0
    }
    val credits = listOf(
        Triple("Kotlin + Jetpack Compose", "原生 Android 界面与状态架构", CCIcons.Grid to CCIosIconTone.Blue.iconTint(dark)),
        Triple("MapLibre + Material 3", "原生 3D 校园地图与系统组件", CCIcons.Bolt to CCIosIconTone.Teal.iconTint(dark)),
        Triple("SleepDown-Schedule", "界面动效与 ColorOS / iOS 质感参考", CCIcons.Github to CCIosIconTone.Neutral.iconTint(dark)),
    )

    val orbsInfinite = rememberInfiniteTransition(label = "aboutOrbs")
    val orbAT by orbsInfinite.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(9000, easing = EaseInOutSine), RepeatMode.Reverse),
        label = "aboutOrbA",
    )
    val orbBT by orbsInfinite.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(11000, easing = EaseInOutSine), RepeatMode.Reverse),
        label = "aboutOrbB",
    )

    Box(modifier = Modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = CCSpace.Side)
                .padding(top = 68.dp, bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            val heroShape = RoundedCornerShape(28.dp)
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(292.dp)
                    .shadow(
                        elevation = 14.dp,
                        shape = heroShape,
                        ambientColor = Color(0x471B2258),
                        spotColor = Color(0x471B2258),
                    )
                    .clip(heroShape),
            ) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val w = this.size.width
                    val h = this.size.height
                    drawRect(
                        brush = Brush.linearGradient(
                            colorStops = arrayOf(
                                0.00f to Color(0xFF1B2258),
                                0.48f to Color(0xFF312C7C),
                                1.00f to Color(0xFF1E1D52),
                            ),
                            start = Offset(w * 0.21f, 0f),
                            end = Offset(w * 0.79f, h),
                        ),
                    )
                    val ta = if (reduced) 0.5f else orbAT
                    val tb = if (reduced) 0.5f else orbBT
                    val ra = 155.dp.toPx() * (1f + 0.045f * ta)
                    val ca = Offset(
                        x = w + 72.dp.toPx() - 155.dp.toPx() - 12.dp.toPx() * ta,
                        y = -64.dp.toPx() + 155.dp.toPx() + 10.dp.toPx() * ta,
                    )
                    drawCircle(
                        brush = Brush.radialGradient(
                            colorStops = arrayOf(
                                0.00f to Color(0x8CCEE0FF),
                                0.42f to Color(0x5C8480F0),
                                0.74f to Color(0x143D389E),
                                1.00f to Color.Transparent,
                            ),
                            center = Offset(ca.x - ra * 0.36f, ca.y - ra * 0.36f),
                            radius = ra * 1.18f,
                        ),
                        radius = ra,
                        center = ca,
                    )
                    drawCircle(
                        color = Color(0x3DFFFFFF),
                        radius = ra - 1.dp.toPx(),
                        center = ca,
                        style = Stroke(width = 1.dp.toPx()),
                    )
                    val rb = 140.dp.toPx() * (1f + 0.05f * tb)
                    val cb = Offset(
                        x = -68.dp.toPx() + 140.dp.toPx() + 14.dp.toPx() * tb,
                        y = h + 118.dp.toPx() - 140.dp.toPx() - 10.dp.toPx() * tb,
                    )
                    drawCircle(
                        brush = Brush.radialGradient(
                            colorStops = arrayOf(
                                0.00f to Color(0x94A4D2FF),
                                0.48f to Color(0x576586E8),
                                0.78f to Color(0x0F2C348C),
                                1.00f to Color.Transparent,
                            ),
                            center = Offset(cb.x + rb * 0.16f, cb.y - rb * 0.52f),
                            radius = rb * 1.18f,
                        ),
                        radius = rb,
                        center = cb,
                    )
                    drawCircle(
                        color = Color(0x38FFFFFF),
                        radius = rb - 1.dp.toPx(),
                        center = cb,
                        style = Stroke(width = 1.dp.toPx()),
                    )
                }
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 20.dp, vertical = 30.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                ) {
                    Text(
                        "科小喵",
                        color = Color.White,
                        fontSize = 32.sp,
                        fontWeight = FontWeight.Bold,
                        style = TextStyle(
                            shadow = Shadow(
                                color = Color(0x590A0E30),
                                offset = Offset(0f, 4f),
                                blurRadius = 14f,
                            ),
                        ),
                    )
                    Spacer(Modifier.height(6.dp))
                    Text(versionName, color = Color.White.copy(alpha = 0.84f), fontSize = 16.sp)
                    Spacer(Modifier.height(24.dp))
                    val pillInteraction = remember { MutableInteractionSource() }
                    val pillPressed by pillInteraction.collectIsPressedAsState()
                    val pillBg by animateColorAsState(
                        targetValue = if (pillPressed) Color(0x4DFFFFFF) else Color(0x33FFFFFF),
                        animationSpec = tween(CCMotion.duration(180, reduced)),
                        label = "aboutPillBg",
                    )
                    Row(
                        modifier = Modifier
                            .pressScale(pillInteraction, targetScale = 0.94f, durationMs = 220)
                            .clip(RoundedCornerShape(CCRadius.Full))
                            .background(pillBg)
                            .border(1.dp, Color(0x42FFFFFF), RoundedCornerShape(CCRadius.Full))
                            .clickableNoRipple(interactionSource = pillInteraction) {
                                haptics.light()
                                onOpenUpdateSettings()
                            }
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
                    trailingIcon = CCIcons.External,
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
                CCSettingRow(
                    title = "当前学期与教学周",
                    description = (if (week > 0) "第 $week 教学周" else "教学周未同步") + if (term.isNotBlank()) " · $term" else "",
                )
            }

            PfSettingsGroup(pal = pal) {
                CCSettingRow(title = "隐私许可", onClick = onOpenPrivacy)
                CCSettingDivider()
                CCSettingRow(title = "开源许可", value = "MIT License")
            }

            CCSettingGroupLabel("项目致谢")
            PfSettingsGroup(pal = pal) {
                credits.forEachIndexed { idx, (title, desc, iconWithTint) ->
                    CCSettingRow(
                        title = title,
                        description = desc,
                        icon = iconWithTint.first,
                        iconTint = iconWithTint.second,
                    )
                    if (idx < credits.lastIndex) CCSettingDivider(hasIcon = true)
                }
            }
        }

        CCPageHeader(
            title = "关于应用",
            subtitle = null,
            onBack = onBack,
            modifier = Modifier
                .align(Alignment.TopCenter)
                .fillMaxWidth()
                .padding(horizontal = CCSpace.Side, vertical = 6.dp),
        )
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
        // 文案逐字对齐 Profile.tsx:185-214。
        "1. 本地优先与零教务中转服务器" to "科小喵是一款纯本地运行的开源校园助手。你的教务课表、考试安排、通知缓存、电费读数、校园卡余额与学习通待办均由本机直接与河南科技大学官方系统或超星官方接口通信，不经过开发者或任何第三方中转服务器，开发者在物理上无法接触、查看或存储你的任何校园账号与个人业务数据。",
        "2. 账号凭据本机硬件加密存储" to "当你主动勾选「保存密码」时，统一身份认证账号密码与学习通凭据仅保存在本机 Android Keystore（AES-256-GCM）硬件加密存储区中，且应用已禁用系统云备份（allowBackup=false），仅用于断网重连、应用升级后静默续登与电费认证换票。未勾选保存密码时，凭据仅用于当次登录流程，不落盘留存。",
        "3. 联网访问范围说明" to "应用仅在必要时访问以下合法域名：学校官方教务/通知/统一认证/统一支付平台（*.haust.edu.cn）、校园电控平台（17wanxiao.com）、超星学习通官方接口（*.chaoxing.com）、充电桩聚合接口（charge.qianze.top，匿名设备凭证与校园账号完全隔离）、可关闭的匿名统计（cloud.umami.is）以及 GitHub / jsDelivr 云端版本更新清单。",
        "4. 权限最小化原则" to "应用不申请通讯录、短信、通话记录、相机或麦克风等敏感权限。定位权限仅在你主动点击地图定位或充电桩步行测距时按需请求，且绝不上传位置坐标；相册写入、通知提醒与未知来源安装权限仅在你使用对应功能时按系统规范申请。",
        "5. 匿名活跃与功能热度统计（可一键关闭）" to "为帮助作者了解每日使用人数与常用功能以便优先维护，应用默认仅发送匿名页面路径、版本号与白名单功能热度计数，绝不采集学号、姓名、Cookie、精准定位或设备硬件号。你可以在下方随时一键关闭，关闭后零统计请求。",
        "6. 随时可控与彻底清除" to "你可以随时在「设置 → 退出学习通」单独清除学习通会话与缓存，或在「设置 → 清除登录凭据」一键彻底销毁本机所有已保存凭据、Cookie、诊断日志、桌面小组件数据与账号缓存。项目全部源代码以 MIT 协议公开，欢迎随时审计。",
        "7. 非官方开源声明与校方沟通渠道" to "科小喵为河科大学生自发维护的非官方开源第三方工具，免费无广告，与河南科技大学官方及超星官方无隶属关系。如学校信息中心、相关部门或任何权益方对接口访问方式、数据展示或合规事宜有建议或调整要求，欢迎通过 GitHub 仓库（asweopqvcbmbko-cmyk/kexiaomiao）提交 Issue 联系，我们将第一时间积极响应并配合整改或下架。",
    )
    Box(modifier = Modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = CCSpace.Side)
                .padding(top = 68.dp, bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            PfSettingsGroup(pal = pal) {
                Column(modifier = Modifier.padding(18.dp)) {
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(CCRadius.Full))
                            .background(Color(0x2122C55E))
                            .padding(horizontal = 11.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Icon(CCIcons.Shield, contentDescription = null, tint = pal.online, modifier = Modifier.size(14.dp))
                        Text("本地优先 · 开源透明", color = pal.online, fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold)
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

            PfSettingsGroup(pal = pal) {
                Column(modifier = Modifier.padding(horizontal = 18.dp, vertical = 6.dp)) {
                    sections.forEachIndexed { idx, (title, body) ->
                        Column(modifier = Modifier.padding(vertical = 14.dp)) {
                            Text(title, color = pal.text, fontSize = 14.5.sp, fontWeight = FontWeight.SemiBold)
                            Spacer(Modifier.height(6.dp))
                            Text(body, color = pal.secondary, fontSize = 13.sp, lineHeight = 19.sp)
                        }
                        if (idx < sections.lastIndex) {
                            Box(
                                Modifier
                                    .fillMaxWidth()
                                    .height(0.5.dp)
                                    .background(pal.cardBorder),
                            )
                        }
                    }
                }
            }

            PfSettingsGroup(pal = pal) {
                Row(
                    Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 14.dp),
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
        }

        CCPageHeader(
            title = "隐私许可",
            subtitle = null,
            onBack = onBack,
            modifier = Modifier.align(Alignment.TopCenter),
        )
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
    val haptics = LocalHaptics.current
    val shape = RoundedCornerShape(CCRadius.Full)
    val interaction = remember { MutableInteractionSource() }
    val shadowMod = if (shadowColor != null) {
        Modifier.shadow(elevation = 6.dp, shape = shape, ambientColor = shadowColor, spotColor = shadowColor)
    } else {
        Modifier
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(46.dp)
            .pressScale(interaction, animate = enabled, targetScale = 0.965f, durationMs = 200)
            .then(shadowMod)
            .clip(shape)
            .background(background)
            .then(if (borderColor != Color.Transparent) Modifier.border(1.dp, borderColor, shape) else Modifier)
            .graphicsLayer { alpha = if (enabled) 1f else 0.72f }
            .clickableNoRipple(enabled = enabled, interactionSource = interaction) {
                haptics.light()
                onClick()
            },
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
    val reqIdCounter = remember { AtomicInteger(0) }

    var manifest by remember { mutableStateOf(SponsorsStore.BUNDLED_MANIFEST) }
    var hasCache by remember { mutableStateOf(false) }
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
        val cached = withContext(Dispatchers.IO) { SponsorsStore.readCached(storage) }
        if (reqIdCounter.get() == 0) {
            if (cached != null) {
                manifest = cached
                hasCache = true
            }
            refreshSponsors(manual = false)
        }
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
    val haptics = LocalHaptics.current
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

    Box(modifier = Modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = CCSpace.Side)
                .padding(top = 68.dp, bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            PfSettingsGroup(pal = pal) {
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

            PfSettingsGroup(pal = pal) {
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
                        val savedGreenTop by animateColorAsState(
                            targetValue = if (qrSaved) Color(0xFF22C55E) else Color(0xFFE5B842),
                            animationSpec = tween(220),
                            label = "rewardBtnTop",
                        )
                        val savedGreenBottom by animateColorAsState(
                            targetValue = if (qrSaved) Color(0xFF16A34A) else Color(0xFFD49A24),
                            animationSpec = tween(220),
                            label = "rewardBtnBot",
                        )
                        QrCapsuleButton(
                            text = when {
                                savingQr -> "正在保存到相册…"
                                qrSaved -> "已保存到系统相册"
                                else -> "保存赞赏码到相册"
                            },
                            icon = if (qrSaved) CCIcons.Check else CCIcons.Download,
                            background = Brush.linearGradient(listOf(savedGreenTop, savedGreenBottom)),
                            contentColor = Color.White,
                            enabled = !savingQr,
                            shadowColor = (if (qrSaved) Color(0xFF16A34A) else Color(0xFFD49A24)).copy(alpha = 0.28f),
                            onClick = onSaveQr,
                        )
                    }
                }
            }

            PfSettingsGroup(pal = pal) {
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
                PfSettingsGroup(pal = pal) {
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
                            val refreshInteraction = remember { MutableInteractionSource() }
                            val refreshPressed by refreshInteraction.collectIsPressedAsState()
                            Box(
                                modifier = Modifier
                                    .size(34.dp)
                                    .pressScale(refreshInteraction, animate = !loading, targetScale = 0.9f, durationMs = 180)
                                    .clip(RoundedCornerShape(CCRadius.Full))
                                    .background(if (refreshPressed && !loading) pal.pressed else pal.field)
                                    .graphicsLayer { alpha = if (loading) 0.65f else 1f }
                                    .semantics { contentDescription = "刷新致谢名单" }
                                    .clickableNoRipple(enabled = !loading, interactionSource = refreshInteraction) {
                                        haptics.light()
                                        onRefreshSponsors()
                                    },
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
        }

        CCPageHeader(
            title = "捐赠支持",
            subtitle = null,
            onBack = onBack,
            modifier = Modifier
                .align(Alignment.TopCenter)
                .fillMaxWidth()
                .padding(horizontal = CCSpace.Side, vertical = 6.dp),
        )
    }

    if (sponsorGuideOpen) {
        CCDialog(onClose = onDismissGuide) { requestDismiss ->
            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .clip(CircleShape)
                        .background(Color(0x2422C55E)),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(CCIcons.Check, contentDescription = null, tint = pal.online, modifier = Modifier.size(22.dp))
                }
                Text("赞赏码已保存到相册", color = pal.text, fontSize = 18.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
                Text(
                    "打开微信「扫一扫」，从相册选择刚保存的赞赏码即可完成赞赏。",
                    color = pal.secondary,
                    fontSize = 14.sp,
                    lineHeight = 21.sp,
                    textAlign = TextAlign.Center,
                )
                Text(
                    "赞助成功后，欢迎加入$QQ_GROUP_NAME（群号 $QQ_GROUP_NUMBER）——作者会优先关注并重点处理赞助者的 Bug 反馈与功能建议；如果想在致谢榜留名，也可以在群里发个消息备注昵称。",
                    color = pal.secondary,
                    fontSize = 14.sp,
                    lineHeight = 21.sp,
                    textAlign = TextAlign.Center,
                )
                Spacer(Modifier.height(4.dp))
                CCGlassButton(
                    onClick = {
                        requestDismiss()
                        onOpenFeedback()
                    },
                    variant = CCGlassVariant.Primary,
                    size = CCGlassSize.Lg,
                    block = true,
                    text = "去反馈交流群",
                )
                CCGlassButton(
                    onClick = { requestDismiss() },
                    variant = CCGlassVariant.Secondary,
                    size = CCGlassSize.Md,
                    block = true,
                    text = "知道了",
                )
            }
        }
    }
}

@Composable
private fun FeedbackSubPage(pal: PfPalette, onBack: () -> Unit, onToast: (String) -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var groupCopied by remember { mutableStateOf(false) }
    var copiedJob by remember { mutableStateOf<Job?>(null) }

    val app = campus()
    val study by app.study.state.collectAsState()
    val online by app.networkAvailableFlow.collectAsState()
    val haptics = LocalHaptics.current
    var reportExpanded by remember { mutableStateOf(false) }
    var reportCopied by remember { mutableStateOf(false) }
    val diagRevision by CampusAuthDiag.revision.collectAsState()
    val reportEvents = remember(diagRevision) { CampusAuthDiag.snapshot() }
    val report = remember(reportEvents, study.schoolSessionVerified, study.chaoxing.loggedIn, online) {
        DiagnosticReport.build(
            reportEvents, BuildConfig.VERSION_NAME, android.os.Build.VERSION.RELEASE, online,
            study.schoolSessionVerified, study.chaoxing.loggedIn,
        )
    }
    LaunchedEffect(reportCopied) {
        if (reportCopied) {
            delay(2000L)
            reportCopied = false
        }
    }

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
        diagnostics = {
            PfSettingsGroup(pal = pal) {
                Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("问题诊断与 Bug 反馈", color = pal.text, fontSize = 16.5.sp, fontWeight = FontWeight.Bold)
                    Text(
                        "遇到登录、同步或闪退问题时，可以复制脱敏报告。当前已记录 ${reportEvents.size} 条日志。",
                        color = pal.secondary, fontSize = 13.5.sp,
                    )
                    CCGlassButton(
                        onClick = {
                            haptics.light()
                            val copied = runCatching {
                                context.getSystemService(ClipboardManager::class.java)
                                    .setPrimaryClip(ClipData.newPlainText("科小喵脱敏诊断报告", report))
                            }.isSuccess
                            reportCopied = copied
                            onToast(if (copied) "已复制脱敏诊断报告，可直接发到 QQ 群或 Issue" else "复制失败，请展开下方预览手动复制")
                        },
                        variant = CCGlassVariant.Primary, block = true, icon = if (reportCopied) CCIcons.Check else CCIcons.Copy,
                        text = if (reportCopied) "已复制脱敏诊断报告" else "一键复制脱敏诊断报告",
                    )
                    CCGlassButton(
                        onClick = {
                            haptics.light()
                            runCatching {
                                context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(DiagnosticReport.issueUrl(report))))
                            }.onFailure { onToast("无法打开 GitHub，请检查浏览器") }
                        },
                        variant = CCGlassVariant.Secondary, block = true,
                        text = "去 GitHub 提交 Issue（自动带摘要）",
                    )
                    Text(
                        "查看脱敏报告内容 / 清空日志", color = pal.accent, fontSize = 12.sp,
                        modifier = Modifier.clickableNoRipple { reportExpanded = !reportExpanded },
                    )
                    if (reportExpanded) {
                        SelectionContainer {
                            Text(report, color = pal.secondary, fontSize = 11.sp, lineHeight = 16.sp)
                        }
                        CCGlassButton(
                            onClick = {
                                CampusAuthDiag.clear()
                                // revision 递增会触发重组并重新 snapshot()
                                onToast("已清空本地诊断日志")
                            },
                            variant = CCGlassVariant.Secondary, text = "清空日志",
                        )
                    }
                }
            }
        },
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
    diagnostics: @Composable () -> Unit = {},
) {
    val pal = pfPalette()
    val dark = LocalIsDark.current
    Box(modifier = Modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = CCSpace.Side)
                .padding(top = 68.dp, bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            diagnostics()
            PfSettingsGroup(pal = pal) {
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

            PfSettingsGroup(pal = pal) {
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
                        val copyTop by animateColorAsState(
                            targetValue = if (groupCopied) Color(0xFF22C55E) else if (dark) CCDarkColor.IrisTop else CCColor.IrisTop,
                            animationSpec = tween(220),
                            label = "copyTop",
                        )
                        val copyBot by animateColorAsState(
                            targetValue = if (groupCopied) Color(0xFF16A34A) else if (dark) CCDarkColor.Iris else CCColor.Iris,
                            animationSpec = tween(220),
                            label = "copyBot",
                        )
                        QrCapsuleButton(
                            text = if (groupCopied) "已复制群号 $QQ_GROUP_NUMBER" else "复制 QQ 群号 $QQ_GROUP_NUMBER",
                            icon = if (groupCopied) CCIcons.Check else CCIcons.Copy,
                            background = Brush.verticalGradient(listOf(copyTop, copyBot)),
                            contentColor = Color.White,
                            onClick = onCopyGroupNumber,
                        )
                        CCGlassButton(
                            onClick = { onSaveGroupQr() },
                            variant = CCGlassVariant.Secondary,
                            size = CCGlassSize.Lg,
                            block = true,
                            enabled = !savingGroupQr,
                            icon = if (groupQrSaved) CCIcons.Check else CCIcons.Download,
                            text = when {
                                savingGroupQr -> "正在保存到相册…"
                                groupQrSaved -> "已保存到系统相册"
                                else -> "保存群二维码到相册"
                            },
                        )
                    }
                }
            }

            PfSettingsGroup(pal = pal) {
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
        }

        CCPageHeader(
            title = "反馈交流",
            subtitle = null,
            onBack = onBack,
            modifier = Modifier
                .align(Alignment.TopCenter)
                .fillMaxWidth()
                .padding(horizontal = CCSpace.Side, vertical = 6.dp),
        )
    }
}

@Composable
private fun PfSettingsGroup(
    pal: PfPalette,
    content: @Composable androidx.compose.foundation.layout.ColumnScope.() -> Unit,
) {
    val shape = RoundedCornerShape(22.dp)
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(pal.card, shape)
            .border(1.dp, pal.cardBorder, shape),
    ) {
        Column(modifier = Modifier.fillMaxWidth(), content = content)
    }
}

@Composable
private fun PfSearchField(query: String, onQuery: (String) -> Unit, pal: PfPalette) {
    val reduced = LocalReducedMotion.current
    val haptics = LocalHaptics.current
    var focused by remember { mutableStateOf(false) }
    val focusRequester = remember { FocusRequester() }
    val borderColor by animateColorAsState(
        targetValue = if (focused) pal.accent else Color.Transparent,
        animationSpec = tween(CCMotion.duration(220, reduced), easing = CCMotion.SpringEasing),
        label = "pfSearchFocus",
    )
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(44.dp)
            .clip(RoundedCornerShape(CCRadius.Full))
            .background(pal.field)
            .border(1.5.dp, borderColor, RoundedCornerShape(CCRadius.Full))
            .padding(start = 15.dp, end = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Icon(
            CCIcons.Search,
            contentDescription = null,
            tint = pal.secondary.copy(alpha = 0.78f),
            modifier = Modifier.size(17.dp),
        )
        BasicTextField(
            value = query,
            onValueChange = onQuery,
            singleLine = true,
            textStyle = TextStyle(color = pal.text, fontSize = 15.sp),
            cursorBrush = SolidColor(pal.accent),
            modifier = Modifier
                .weight(1f)
                .focusRequester(focusRequester)
                .onFocusChanged { focused = it.isFocused },
            decorationBox = { inner ->
                if (query.isEmpty()) {
                    Text("搜索设置项", color = pal.secondary.copy(alpha = 0.85f), fontSize = 15.sp)
                }
                inner()
            },
        )
        AnimatedVisibility(
            visible = query.isNotEmpty(),
            enter = fadeIn(tween(CCMotion.duration(180, reduced))) +
                scaleIn(initialScale = 0.75f, animationSpec = tween(CCMotion.duration(220, reduced), easing = CCMotion.SpringEasing)),
            exit = fadeOut(tween(CCMotion.duration(140, reduced))) +
                scaleOut(targetScale = 0.75f, animationSpec = tween(CCMotion.duration(140, reduced))),
        ) {
            val clearInteraction = remember { MutableInteractionSource() }
            val clearPressed by clearInteraction.collectIsPressedAsState()
            Box(
                modifier = Modifier
                    .size(32.dp)
                    .pressScale(clearInteraction, targetScale = 0.88f, durationMs = 160)
                    .clip(RoundedCornerShape(CCRadius.Full))
                    .background(if (clearPressed) pal.pressed else Color.Transparent)
                    .clickableNoRipple(interactionSource = clearInteraction) {
                        haptics.light()
                        onQuery("")
                        runCatching { focusRequester.requestFocus() }
                    },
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
    val haptics = LocalHaptics.current
    val interaction = remember { MutableInteractionSource() }
    Row(
        modifier = modifier
            .pressScale(interaction, targetScale = 0.96f, durationMs = 160)
            .clip(RoundedCornerShape(14.dp))
            .background(if (selected) pal.badgeBg else pal.field)
            .border(1.dp, if (selected) pal.accent.copy(alpha = 0.55f) else Color.Transparent, RoundedCornerShape(14.dp))
            .semantics {
                role = Role.RadioButton
                contentDescription = label
                stateDescription = if (selected) "已选中" else "未选中"
            }
            .clickableNoRipple(role = Role.RadioButton, interactionSource = interaction) {
                haptics.light()
                onClick()
            }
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
    val desc: String? = null,
    val value: String? = null,
    val dot: Boolean = false,
    val badge: Boolean = false,
    val icon: String,
    val iosTone: CCIosIconTone = CCIosIconTone.Blue,
    val tone: CCSettingTone = CCSettingTone.Neutral,
    val enabled: Boolean = true,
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
    "map" -> CCIcons.Map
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
