package cn.edu.haust.campusassistant.ui

import cn.edu.haust.campusassistant.HomeSyncStage
import cn.edu.haust.campusassistant.bannerFor
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import kotlinx.coroutines.launch
import cn.edu.haust.campusassistant.PushCenter
import cn.edu.haust.campusassistant.core.capability.GlassEffects
import cn.edu.haust.campusassistant.core.datastore.UserPreferences
import cn.edu.haust.campusassistant.core.network.AppEventName
import cn.edu.haust.campusassistant.core.design.component.CCToastHost
import cn.edu.haust.campusassistant.core.design.component.GlassTabBar
import cn.edu.haust.campusassistant.core.design.component.TabItem
import cn.edu.haust.campusassistant.core.design.component.ccBackdropSource
import cn.edu.haust.campusassistant.core.design.icon.CCIcons
import cn.edu.haust.campusassistant.core.design.theme.GlassVisuals
import cn.edu.haust.campusassistant.core.design.theme.LocalBackdropLayer
import cn.edu.haust.campusassistant.core.design.theme.LocalBackdropOrigin
import cn.edu.haust.campusassistant.core.design.theme.LocalInsideBackdropSource
import cn.edu.haust.campusassistant.core.design.theme.LocalIsDark
import cn.edu.haust.campusassistant.core.design.theme.LocalModalBlur
import cn.edu.haust.campusassistant.core.design.theme.LocalReducedMotion
import cn.edu.haust.campusassistant.core.design.theme.LocalTabBarInset
import cn.edu.haust.campusassistant.core.design.theme.ModalBlurController
import cn.edu.haust.campusassistant.core.design.token.CCGlass
import cn.edu.haust.campusassistant.core.design.token.CCMotion
import cn.edu.haust.campusassistant.feature.notices.CardScreen
import cn.edu.haust.campusassistant.feature.notices.NoticesScreen
import cn.edu.haust.campusassistant.feature.study.CampusAuthTarget
import cn.edu.haust.campusassistant.core.network.CampusRelogin
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withTimeoutOrNull
import cn.edu.haust.campusassistant.feature.study.CampusWebAuthDialog
import cn.edu.haust.campusassistant.feature.study.StudyScreen
import cn.edu.haust.campusassistant.feature.study.StudyTab
import cn.edu.haust.campusassistant.ui.screen.CampusInAppWebDialog
import cn.edu.haust.campusassistant.ui.screen.ChargerListScreen
import cn.edu.haust.campusassistant.ui.screen.MineScreen
import cn.edu.haust.campusassistant.ui.screen.OnboardingScreen
import cn.edu.haust.campusassistant.ui.screen.OnboardingExit
import cn.edu.haust.campusassistant.ui.screen.onboardingExit
import cn.edu.haust.campusassistant.ui.screen.campusDemo
import cn.edu.haust.campusassistant.feature.notices.NoticesContent
import cn.edu.haust.campusassistant.feature.notices.CardContent
import cn.edu.haust.campusassistant.feature.notices.CardUiState
import cn.edu.haust.campusassistant.ui.screen.UpdateAvailableModal
import cn.edu.haust.campusassistant.ui.screen.UpdateScreen
import cn.edu.haust.campusassistant.ui.screen.campus
import cn.edu.haust.campusassistant.ui.screen.home.CampusLayers
import cn.edu.haust.campusassistant.ui.screen.home.CampusMapData
import cn.edu.haust.campusassistant.ui.screen.home.CampusMapPois
import cn.edu.haust.campusassistant.ui.screen.home.HomeScreen
import cn.edu.haust.campusassistant.ui.screen.home.JsonCampusSource
import cn.edu.haust.campusassistant.widget.CampusGlanceWidget

object Routes {
    // 一级 tab（v0.3.5 五栏底栏：首页 / 学习通 / 资料 / 充电桩 / 我的）
    const val HOME = "home"
    const val STUDY = "study"
    const val RESOURCES = "resources"
    const val CHARGERS = "chargers"
    const val MINE = "mine"

    // 二级（课表 / 空教室 / 考试 / 通知 / 校园卡）
    const val TIMETABLE = "timetable"
    const val CLASSROOM = "classroom"
    const val EXAM = "exam"
    const val NOTICES = "notices"
    const val CARD = "card"
}

private data class TabDef(val route: String, val label: String, val icon: ImageVector)

/** 五栏底栏 —— 对齐参考端 v0.3.5 `App.tsx:134-140` 的 `NAV`。 */
private val TABS = listOf(
    TabDef(Routes.HOME, "首页", CCIcons.Home),
    TabDef(Routes.STUDY, "学习通", CCIcons.Book),
    TabDef(Routes.RESOURCES, "资料", CCIcons.Folder),
    TabDef(Routes.CHARGERS, "充电桩", CCIcons.Bolt),
    TabDef(Routes.MINE, "我的", CCIcons.User),
)

/** 软著/应用内名称：与参考端「科小喵」对齐（`Profile.tsx` / `Onboarding.tsx`）。 */
const val APP_DISPLAY_NAME = "科小喵"

/**
 * 根 Composable。
 *
 * ## 新手引导门禁（`App.tsx:435-439` / `:2890-2908`）
 * `AppPrefs` 首次读盘完成前不渲染主界面，避免「先闪首页再弹引导」；
 * `onboardingCompleted=false` 时整屏展示 [OnboardingScreen]（不放进 NavHost，避免返回栈泄漏）。
 * 回看模式（「重新查看新手引导」）不覆盖现有数据与偏好。
 */
@Composable
fun CampusChargeApp() {
    val application = campus()
    val reminders = application.reminders
    val charging = application.charge
    val studyRepo = application.study
    val noticeRepo = application.notices
    val cardRepo = application.card
    val dormPower = application.dormPower
    val dormState by dormPower.state.collectAsState()
    val aircon = application.aircon
    val airconState by aircon.state.collectAsState()
    var powerPanel by remember { mutableStateOf<cn.edu.haust.campusassistant.ui.screen.home.HomePowerTab?>(null) }
    var powerLoginEpoch by remember { mutableIntStateOf(0) }
    var noticeLoginEpoch by remember { mutableIntStateOf(0) }
    val prefs = application.prefs
    val scope = rememberCoroutineScope()
    val homeSyncStage by application.homeRefresh.stage.collectAsState()
    var verifyingSchool by remember { mutableStateOf(false) }

    val banner by reminders.banner.collectAsState()
    val feed by charging.feed.collectAsState()
    val studyState by studyRepo.state.collectAsState()
    val noticesState by noticeRepo.state.collectAsState()
    val cardState by cardRepo.state.collectAsState()
    // null = DataStore 尚未完成首读（用于引导门禁防首帧闪首页）
    val userPrefsOrNull by prefs.preferences.collectAsState(initial = null)
    val userPrefs = userPrefsOrNull ?: UserPreferences()
    val demo = remember(userPrefs.demoMode) { if (userPrefs.demoMode) campusDemo() else null }
    var demoReadKeys by remember(userPrefs.demoMode) { mutableStateOf(emptySet<String>()) }
    var demoColleges by remember(userPrefs.demoMode) {
        mutableStateOf((userPrefs.subscribedColleges + "cl").distinct())
    }
    val displayedStudy = demo?.study ?: studyState
    val displayedPrefs = if (demo == null) userPrefs else userPrefs.copy(
        weekAnchorWeek = 12, weekAnchorMonday = demo.monday,
        readNoticeKeys = demoReadKeys, subscribedColleges = demoColleges,
    )

    LaunchedEffect(dormState.reading?.syncedAt, airconState.reading?.syncedAt, userPrefs.pushPrefs) {
        cn.edu.haust.campusassistant.CampusDailyPush.checkPower(application, dormState, userPrefs.pushPrefs)
        cn.edu.haust.campusassistant.CampusDailyPush.checkAirconPower(application, airconState, userPrefs.pushPrefs)
    }

    var onboardingOpen by remember { mutableStateOf(false) }
    var onboardingReplay by remember { mutableStateOf(false) }
    var onboardingStep by remember { mutableIntStateOf(0) }
    var onboardingInitialized by remember { mutableStateOf(false) }

    // 首读完成后决定是否展示引导：完成标记为假 → 冷启动引导
    LaunchedEffect(userPrefsOrNull) {
        val loaded = userPrefsOrNull ?: return@LaunchedEffect
        if (!onboardingInitialized) {
            val hasRealData = if (loaded.onboardingCompleted && !loaded.demoMode) false
                else hasExistingUserData(application)
            if (loaded.demoMode && hasRealData) prefs.setDemoMode(false)
            if (!loaded.onboardingCompleted) {
                onboardingOpen = true
                onboardingReplay = loaded.completedLegacyOnboarding || hasRealData
                onboardingStep = 0
            }
            onboardingInitialized = true
        }
    }

    var studyInitialTab by remember { mutableStateOf(StudyTab.CHAOXING) }
    var classroomInitCampus by remember { mutableStateOf("") }
    var classroomInitBuilding by remember { mutableStateOf("") }
    /** C4：教室行点「定位」后要在首页地图选中并飞到该楼栋（`App.tsx:2611-2617` 的 mapFocusRoom）。 */
    var mapFocusRoom by remember { mutableStateOf<String?>(null) }
    var globalAuthTarget by remember { mutableStateOf<CampusAuthTarget?>(null) }
    var chargerOpenKey by remember { mutableStateOf<String?>(null) }
    /** N-09：首页单条通知点击后要在通知页直开的 key（`NoticeItem.key`）。 */
    var noticeOpenKey by remember { mutableStateOf<String?>(null) }
    /** N-09 / Home.tsx:1580-1594：首页单条通知点击后原地弹出正文弹窗（不切走路由）。 */
    var homeDetailNotice by remember { mutableStateOf<cn.edu.haust.campusassistant.feature.notices.NoticeItem?>(null) }
    var returnToHomeNotice by remember { mutableStateOf<cn.edu.haust.campusassistant.feature.notices.NoticeItem?>(null) }
    /** N-06：应用内浏览器请求（原文 / 附件）。 */
    var inAppBrowser by remember { mutableStateOf<Pair<String, String>?>(null) }

    // N-06：把应用内浏览器实现注入 notices 模块（避免 feature:notices 依赖 app 层）
    DisposableEffect(Unit) {
        cn.edu.haust.campusassistant.feature.notices.noticesBrowserLauncher = { url, title ->
            inAppBrowser = url to title
        }
        onDispose {
            cn.edu.haust.campusassistant.feature.notices.noticesBrowserLauncher = null
        }
    }
    var showUpdate by remember { mutableStateOf(false) }
    var dismissedUpdateVersion by remember { mutableStateOf<String?>(null) }
    val releaseManifest by application.updates.manifest.collectAsState()
    var releaseWelcome by remember { mutableStateOf(false) }
    var welcomeFeedback by remember { mutableIntStateOf(0) }
    var studyTabRequestKey by remember { mutableIntStateOf(0) }
    /** DS-07：我的页子页状态（由 MineScreen 回调回传）—— 子页时隐藏底栏（参考端 `.mobile-nav.in-sub`）。 */
    var mineInSub by remember { mutableStateOf(false) }

    // D11：联网状态监听（ConnectivityManager 回调 → Campus.networkAvailableFlow）
    val mainContext = androidx.compose.ui.platform.LocalContext.current
    androidx.compose.runtime.DisposableEffect(Unit) {
        val app = mainContext.applicationContext as? cn.edu.haust.campusassistant.Campus
        val cm = mainContext.getSystemService(android.net.ConnectivityManager::class.java)
        val callback = object : android.net.ConnectivityManager.NetworkCallback() {
            override fun onAvailable(network: android.net.Network) {
                app?.networkAvailableFlow?.value = true
            }

            override fun onLost(network: android.net.Network) {
                app?.networkAvailableFlow?.value = false
            }
        }
        runCatching { cm?.registerDefaultNetworkCallback(callback) }
        onDispose { runCatching { cm?.unregisterNetworkCallback(callback) } }
    }

    // ── 共享实时定位（`App.tsx:534-535`）─────────────────────────────────
    var userLocation by remember { mutableStateOf<Pair<Double, Double>?>(null) }
    var locating by remember { mutableStateOf(false) }
    var locateSeq by remember { mutableIntStateOf(0) }
    val locator = androidx.activity.compose.rememberLauncherForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts.RequestMultiplePermissions(),
    ) { result ->
        if (result.values.none { it }) {
            locating = false
            android.widget.Toast.makeText(application, "定位失败，请检查系统定位开关与权限", android.widget.Toast.LENGTH_SHORT).show()
        } else {
            scope.launch {
                try {
                    val loc = currentCampusLocation(application, result["android.permission.ACCESS_FINE_LOCATION"] == true)
                    if (loc != null) {
                        val coord = loc.longitude to loc.latitude
                        userLocation = coord
                        locateSeq += 1
                        charging.locate(loc.latitude, loc.longitude)
                    } else {
                        android.widget.Toast.makeText(application, "定位超时，请稍后重试", android.widget.Toast.LENGTH_SHORT).show()
                    }
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (_: Exception) {
                    android.widget.Toast.makeText(application, "定位服务暂不可用", android.widget.Toast.LENGTH_SHORT).show()
                } finally {
                    locating = false
                }
            }
        }
    }
    fun locate() {
        if (locating) return
        locating = true
        locator.launch(
            arrayOf(
                "android.permission.ACCESS_COARSE_LOCATION",
                "android.permission.ACCESS_FINE_LOCATION",
            ),
        )
    }

    // ── 启动初始化（引导结束后才启动数据请求，`App.tsx:1186/1199` 同义）───
    LaunchedEffect(onboardingOpen, onboardingInitialized) {
        if (!onboardingInitialized || onboardingOpen) return@LaunchedEffect
        launch { application.homeRefresh.restore() }
        launch { reminders.sync() }
        // 推送排程：引导结束 + 课表/学习通就绪后重建一次（`App.tsx:781-787` 600ms debounce 的等价）
        delay(600)
        runCatching { PushCenter.sync(application, userPrefs.pushPrefs, userPrefs.weekAnchorWeek, userPrefs.weekAnchorMonday) }
    }

    // D11：切回前台 / 联网恢复时静默刷新学习通（`App.tsx:1414-1457`）
    val foregroundFlow = (application as? cn.edu.haust.campusassistant.Campus)?.foregroundFlow
    val isForeground by (foregroundFlow ?: remember { kotlinx.coroutines.flow.MutableStateFlow(false) }).collectAsState()
    val networkAvailable by (application as? cn.edu.haust.campusassistant.Campus)?.networkAvailableFlow
        ?.collectAsState() ?: remember { mutableStateOf(true) }
    LaunchedEffect(isForeground, networkAvailable, onboardingInitialized, onboardingOpen, userPrefs.updateSettings.autoCheck) {
        if (isForeground && networkAvailable && onboardingInitialized && !onboardingOpen && userPrefs.updateSettings.autoCheck) {
            delay(1800)
            application.updates.autoCheck()
        }
    }
    val welcomeVersion = cn.edu.haust.campusassistant.BuildConfig.VERSION_NAME
    LaunchedEffect(onboardingInitialized, onboardingOpen, globalAuthTarget, showUpdate, userPrefs.releaseWelcomeSeenVersion) {
        if (onboardingInitialized && !onboardingOpen && !showUpdate && globalAuthTarget == null &&
            userPrefs.releaseWelcomeSeenVersion != welcomeVersion) {
            delay(650)
            releaseWelcome = true
        }
    }
    LaunchedEffect(onboardingInitialized, onboardingOpen) {
        application.setOnboardingReady(onboardingInitialized && !onboardingOpen)
    }
    var firstDailyReport by remember { mutableStateOf(true) }
    LaunchedEffect(onboardingInitialized, onboardingOpen, userPrefsOrNull?.dauEnabled, isForeground, networkAvailable) {
        if (!onboardingInitialized || onboardingOpen || userPrefsOrNull?.dauEnabled != true) {
            firstDailyReport = true
            return@LaunchedEffect
        }
        if (!isForeground || !networkAvailable) return@LaunchedEffect
        if (firstDailyReport) {
            delay(2500L)
            firstDailyReport = false
        }
        application.dau.reportDailyActive()
    }
    var stationListLoaded by remember { mutableStateOf(false) }
    LaunchedEffect(isForeground, networkAvailable, onboardingInitialized, onboardingOpen) {
        if (!onboardingInitialized || onboardingOpen || !isForeground || !networkAvailable) return@LaunchedEffect
        while (true) {
            if (!application.chargeStore.state.value.deviceRevoked) {
                charging.refresh(poll = stationListLoaded)
                stationListLoaded = true
            }
            delay(60_000L)
        }
    }
    val subscriptions by reminders.subscriptions.collectAsState()
    LaunchedEffect(isForeground, networkAvailable, onboardingInitialized, onboardingOpen, subscriptions.isNotEmpty()) {
        if (!onboardingInitialized || onboardingOpen || !isForeground || !networkAvailable || subscriptions.isEmpty()) return@LaunchedEffect
        reminders.startForegroundPolling()
        try {
            while (true) {
                reminders.tick()
                delay(60_000L)
            }
        } finally {
            reminders.stopForegroundPolling()
        }
    }

    val chaoxingReloginBlock = remember(
        userPrefs.chaoxingExamSafeMode,
        studyState.chaoxing.exams,
        userPrefs.manualDoneTodos,
        studyState.chaoxingAuthRequired,
    ) {
        cn.edu.haust.campusassistant.feature.study.ChaoxingRules.shouldBlockChaoxingSilentRelogin(
            examSafeMode = userPrefs.chaoxingExamSafeMode,
            dash = studyState.chaoxing,
            manualDone = userPrefs.manualDoneTodos,
        )
    }

    LaunchedEffect(
        isForeground,
        networkAvailable,
        onboardingInitialized,
        onboardingOpen,
        studyState.eamsAuthRequired,
        dormState.authNeeded,
        airconState.authNeeded,
        studyState.chaoxingAuthRequired,
        chaoxingReloginBlock,
        userPrefs.demoMode,
        globalAuthTarget,
    ) {
        if (!isForeground || !networkAvailable || !onboardingInitialized || onboardingOpen || globalAuthTarget != null || userPrefs.demoMode) return@LaunchedEffect
        val account = cn.edu.haust.campusassistant.core.datastore.CampusAccount.SCHOOL
        val chaoxing = cn.edu.haust.campusassistant.core.datastore.CampusAccount.CHAOXING
        if (studyState.chaoxingAuthRequired && chaoxingReloginBlock != null && !studyState.eamsAuthRequired) {
            studyRepo.recordSilentReloginBlocked(chaoxingReloginBlock)
        }
        val target = when {
            (studyState.eamsAuthRequired || dormState.authNeeded || airconState.authNeeded) &&
                application.campusLogin.canRecover(account) -> CampusAuthTarget.EAMS
            chaoxingReloginBlock == null && studyState.chaoxingAuthRequired &&
                application.campusLogin.canRecover(chaoxing) -> CampusAuthTarget.CHAOXING
            else -> null
        }
        if (target == null) return@LaunchedEffect
        val schoolAttempt = target == CampusAuthTarget.EAMS
        if (schoolAttempt) verifyingSchool = true
        val recovered = try {
            application.recoverCampus(target) == CampusRelogin.SUCCESS
        } finally {
            if (schoolAttempt) verifyingSchool = false
        }
        if (recovered) {
            scope.launch {
                when (target) {
                    CampusAuthTarget.EAMS -> {
                        application.resetElectricitySession()
                        powerLoginEpoch += 1
                        noticeLoginEpoch += 1
                        studyRepo.markSchoolSessionVerified()
                        application.homeRefresh.refresh(userPrefs, force = true, afterSchoolLogin = true)
                    }
                    CampusAuthTarget.CHAOXING -> studyRepo.refreshChaoxing(bypassCooldown = true)
                    else -> Unit
                }
            }
        }
    }

    // 课表 / 考试 / 学习通变化后自动重建推送排程
    LaunchedEffect(studyState.courses.fetchedAt, studyState.exams.fetchedAt, studyState.chaoxing.fetchedAt) {
        if (!onboardingInitialized || onboardingOpen) return@LaunchedEffect
        if (studyState.courses.fetchedAt <= 0L && studyState.exams.fetchedAt <= 0L && studyState.chaoxing.fetchedAt <= 0L) {
            return@LaunchedEffect
        }
        runCatching {
            PushCenter.sync(application, userPrefs.pushPrefs, userPrefs.weekAnchorWeek, userPrefs.weekAnchorMonday)
        }
    }

    LaunchedEffect(
        studyState.courses.fetchedAt, studyState.exams.fetchedAt, studyState.chaoxing.fetchedAt,
        dormState.reading?.syncedAt, userPrefs.weekAnchorWeek, userPrefs.weekAnchorMonday,
        userPrefs.manualDoneTodos, userPrefs.ignoredChaoxingCourses,
    ) {
        CampusGlanceWidget.refreshAll(application)
    }

    LaunchedEffect(banner) {
        val message = banner ?: return@LaunchedEffect
        delay(cn.edu.haust.campusassistant.BannerMessages.DISPLAY_MS)
        reminders.dismissBanner(message)
    }

    val modalBlur = remember { ModalBlurController() }
    val reducedMotion = LocalReducedMotion.current
    val density = LocalDensity.current
    val densityVal = density.density.coerceAtLeast(1f)
    val blurDp by animateFloatAsState(
        targetValue = if (modalBlur.active && !reducedMotion) 8f else 0f,
        animationSpec = tween(durationMillis = CCMotion.duration(180, reducedMotion)),
        label = "modal-blur",
    )
    val hostBlurEffect = remember(blurDp, densityVal) {
        if (blurDp > 0.5f) GlassEffects.createBlurRenderEffect(blurDp * densityVal) else null
    }
    val backdropLayer = rememberGraphicsLayer()
    var backdropOrigin by remember { mutableStateOf(Offset.Zero) }

    CompositionLocalProvider(
        LocalModalBlur provides modalBlur,
        LocalBackdropOrigin provides backdropOrigin,
        LocalTabBarInset provides 82.dp,
    ) {
        when {
            // ── 引导页：整屏替换，不进入 NavHost ────────────────────────
            onboardingOpen || !onboardingInitialized -> {
                if (!onboardingOpen) {
                    Box(Modifier.fillMaxSize())
                } else {
                    fun finishOnboarding(exit: OnboardingExit) {
                        scope.launch {
                            when (exit) {
                                OnboardingExit.CONTINUE -> prefs.setOnboardingCompleted(true)
                                OnboardingExit.ACCOUNT -> {
                                    prefs.setDemoMode(false)
                                    prefs.setOnboardingCompleted(true)
                                }
                                OnboardingExit.DEMO -> prefs.setDemoMode(true)
                            }
                            // The reference dismisses the release welcome at every onboarding exit.
                            prefs.setReleaseWelcomeSeenVersion(welcomeVersion)
                            onboardingOpen = false
                            onboardingReplay = false
                            if (exit == OnboardingExit.ACCOUNT) globalAuthTarget = CampusAuthTarget.EAMS
                        }
                    }
                    BackHandler(enabled = onboardingStep > 0 || onboardingReplay) {
                        if (onboardingStep > 0) {
                            onboardingStep -= 1
                        } else if (onboardingReplay) {
                            finishOnboarding(OnboardingExit.CONTINUE)
                        }
                    }
                    Box(Modifier.fillMaxSize().graphicsLayer { renderEffect = hostBlurEffect }) {
                        OnboardingScreen(
                            step = onboardingStep,
                            replayMode = onboardingReplay,
                            theme = userPrefs.themeMode,
                            campus = userPrefs.mapCampus,
                            subscribedColleges = userPrefs.subscribedColleges,
                            onChangeTheme = { mode -> scope.launch { prefs.setThemeMode(mode) } },
                            onChangeCampus = { campus -> scope.launch { prefs.setMapCampus(campus) } },
                            onChangeColleges = { ids -> scope.launch { prefs.setSubscribedColleges(ids) } },
                            onStepChange = { onboardingStep = it },
                            onBindAccount = { finishOnboarding(onboardingExit(onboardingReplay, bindAccount = true)) },
                            onStartDemo = { finishOnboarding(onboardingExit(onboardingReplay, bindAccount = false)) },
                            onSkip = { finishOnboarding(onboardingExit(onboardingReplay, bindAccount = false)) },
                        )
                    }
                }
            }

            else -> {

    val nav = rememberNavController()
    val restoredTab = remember { userPrefs.lastTab.takeIf { route -> TABS.any { it.route == route } } ?: Routes.HOME }
    var tabRestored by remember { mutableStateOf(false) }
    val backStack by nav.currentBackStackEntryAsState()
    val currentRoute = backStack?.destination?.route

    var wasOnline by remember { mutableStateOf(networkAvailable) }
    LaunchedEffect(isForeground, networkAvailable, onboardingInitialized, onboardingOpen, userPrefs.demoMode) {
        val fromOnline = networkAvailable && !wasOnline
        wasOnline = networkAvailable
        if (!onboardingInitialized || onboardingOpen || !isForeground || !networkAvailable || userPrefs.demoMode) {
            return@LaunchedEffect
        }
        delay(if (fromOnline) 1_200L else 300L)
        runCatching {
            application.homeRefresh.refresh(
                settings = userPrefs,
                force = false,
                fromOnline = fromOnline,
                dashboardVisible = nav.currentDestination?.route == Routes.STUDY,
            )
        }.onFailure { if (it is kotlinx.coroutines.CancellationException) throw it }
    }
    val dark = LocalIsDark.current

    fun switchTab(target: String) {
        if (target != nav.currentDestination?.route) {
            nav.navigate(target) {
                popUpTo(nav.graph.findStartDestination().id) { saveState = true }
                launchSingleTop = true
                restoreState = true
            }
        }
    }

    LaunchedEffect(Unit) {
        val startedAt = nav.currentBackStackEntryFlow.first().destination.route
        if (startedAt == Routes.HOME) switchTab(restoredTab)
        tabRestored = true
    }

    fun navigateToHomeAndFocus(room: String) {
        val subpages = setOf(Routes.TIMETABLE, Routes.CLASSROOM, Routes.EXAM, Routes.NOTICES, Routes.CARD)
        while (nav.currentDestination?.route in subpages && nav.popBackStack()) {
            // The active subpage is popped without saving it.
        }
        classroomInitBuilding = ""
        classroomInitCampus = ""
        mapFocusRoom = room
        if (!nav.popBackStack(Routes.HOME, inclusive = false) && nav.currentDestination?.route != Routes.HOME) {
            nav.navigate(Routes.HOME) { launchSingleTop = true }
        }
    }

    // #12：消费通知栏点击路由（参考端 App.tsx:791-818 的 navigateByPushRoute）
    val pendingPushRoute by application.pendingPushRoute.collectAsState()
    LaunchedEffect(pendingPushRoute, onboardingInitialized, onboardingOpen, tabRestored) {
        val route = pendingPushRoute ?: return@LaunchedEffect
        if (!onboardingInitialized || onboardingOpen || !tabRestored) return@LaunchedEffect
        application.pendingPushRoute.value = null
        when (route) {
            cn.edu.haust.campusassistant.feature.study.PushSchedule.ROUTE_SCHEDULE -> {
                nav.navigate(Routes.TIMETABLE)
            }
            cn.edu.haust.campusassistant.feature.study.PushSchedule.ROUTE_EXAM -> {
                nav.navigate(Routes.EXAM)
            }
            cn.edu.haust.campusassistant.feature.study.PushSchedule.ROUTE_DASHBOARD -> {
                studyInitialTab = StudyTab.CHAOXING
                studyTabRequestKey += 1
                switchTab(Routes.STUDY)
            }
            cn.edu.haust.campusassistant.feature.study.PushSchedule.ROUTE_NOTICES -> {
                // v0.3.5：通知是首页子页（参考端 setTab('home') + setSub('notices')）
                switchTab(Routes.HOME)
                nav.navigate(Routes.NOTICES)
            }
            cn.edu.haust.campusassistant.feature.study.PushSchedule.ROUTE_CHARGERS -> {
                chargerOpenKey = null
                switchTab(Routes.CHARGERS)
            }
            else -> switchTab(Routes.HOME)
        }
    }

    val isTabRoot = TABS.any { it.route == currentRoute }
    // DS-07：一级 tab 显示底栏；「我的」进入子页时底栏下移淡出（参考端 `App.tsx:2958`）
    val inSub = currentRoute == Routes.MINE && mineInSub
    val showTabBar = isTabRoot && !inSub
    LaunchedEffect(currentRoute, tabRestored) {
        val route = currentRoute
        if (tabRestored && route != null && TABS.any { it.route == route }) prefs.setLastTab(route)
    }
    LaunchedEffect(currentRoute, studyInitialTab, onboardingInitialized, onboardingOpen, userPrefsOrNull?.dauEnabled) {
        if (!onboardingInitialized || onboardingOpen || userPrefsOrNull?.dauEnabled != true) return@LaunchedEffect
        val event = when (currentRoute) {
            Routes.HOME -> AppEventName.TAB_HOME
            Routes.STUDY -> if (studyInitialTab == StudyTab.EXAMS) AppEventName.OPEN_EXAM else AppEventName.TAB_DASHBOARD
            Routes.RESOURCES -> AppEventName.TAB_RESOURCES
            Routes.CHARGERS -> AppEventName.TAB_CHARGERS
            Routes.MINE -> AppEventName.TAB_PROFILE
            Routes.TIMETABLE -> AppEventName.OPEN_SCHEDULE
            Routes.CLASSROOM -> AppEventName.OPEN_CLASSROOMS
            Routes.EXAM -> AppEventName.OPEN_EXAM
            Routes.NOTICES -> AppEventName.OPEN_NOTICES
            Routes.CARD -> AppEventName.OPEN_CARD
            else -> null
        }
        event?.let { application.dau.track(it) }
    }
    BackHandler(enabled = showTabBar && currentRoute != Routes.HOME) {
        if (!nav.popBackStack(Routes.HOME, inclusive = false)) switchTab(Routes.HOME)
    }
    // v0.3.5：通知从底栏改为首页子页，返回键与页头返回都回到首页（等价参考端 `if (sub) setSub(null)`）。
    // 注意不能直接 switchTab(HOME)：restoreState=true 会把已保存的 NOTICES 一起恢复回来。
    fun closeNoticesSub() {
        if (!nav.popBackStack(Routes.HOME, inclusive = false)) switchTab(Routes.HOME)
    }
    BackHandler(enabled = currentRoute == Routes.NOTICES) { closeNoticesSub() }

    fun mainTab(target: String) {
        if (target == Routes.STUDY && studyInitialTab != StudyTab.CHAOXING) {
            studyInitialTab = StudyTab.CHAOXING
            studyTabRequestKey += 1
        }
        switchTab(target)
    }
    // v0.3.5：移除主区域左右滑切底栏手势（参考端 App.tsx 删除 handleMainTouchStart/End）
    // 离开「我的」tab 时复位（MineScreen 会被组合销毁，但状态在根组合里要主动清）
    LaunchedEffect(currentRoute) {
        if (currentRoute != Routes.MINE) mineInSub = false
    }

    // DS-17：画布渐变（`body { background: linear-gradient(180deg, ground-top 0%, ground 44%) }`）
    val (canvasTop, canvasRest) = GlassVisuals.canvasGradient(dark)
    val slideTabPx = with(density) { 20.dp.toPx().toInt() }
    val slidePushPx = with(density) { 26.dp.toPx().toInt() }
    val slidePopPx = with(density) { 18.dp.toPx().toInt() }
    val tabExtraHidePx = with(density) { 28.dp.toPx().toInt() }
    val tabContentPadding = Modifier
        .statusBarsPadding()
        .navigationBarsPadding()
        .padding(bottom = 82.dp)
    val subContentPadding = Modifier
        .statusBarsPadding()
        .navigationBarsPadding()

    // 首页的地图是原生 View，底栏在该页使用玻璃底色。
    val composeBackdrop = backdropLayer.takeIf { currentRoute != null && currentRoute != Routes.HOME }
    var homeClock by remember { mutableStateOf(java.time.LocalDateTime.now()) }
    LaunchedEffect(isForeground) {
        if (isForeground) {
            while (true) {
                homeClock = java.time.LocalDateTime.now()
                delay(30_000L)
            }
        }
    }
    CompositionLocalProvider(LocalBackdropLayer provides composeBackdrop) {
    Box(modifier = Modifier.fillMaxSize()) {
        // 可被全站弹窗虚化的主舞台（包含主画布+NavHost 以及 浮动液态玻璃底栏）
        Box(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer { renderEffect = hostBlurEffect },
        ) {
            // 1a. 底层画布与路由页 —— 录制到 backdropLayer，供上层玻璃底栏实时折射模糊
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .then(composeBackdrop?.let { layer ->
                        Modifier.ccBackdropSource(layer) { backdropOrigin = it }
                    } ?: Modifier)
                    .background(
                        Brush.verticalGradient(
                            colorStops = arrayOf(
                                0f to canvasTop,
                                GlassVisuals.CANVAS_GRADIENT_STOP to canvasRest,
                                1f to canvasRest,
                            ),
                        ),
                    ),
            ) {
                CompositionLocalProvider(LocalInsideBackdropSource provides (composeBackdrop != null)) {
                    NavHost(
                        navController = nav,
                        startDestination = Routes.HOME,
                        enterTransition = {
                            if (reducedMotion) {
                                EnterTransition.None
                            } else {
                                val fromIdx = TABS.indexOfFirst { it.route == initialState.destination.route }
                                val toIdx = TABS.indexOfFirst { it.route == targetState.destination.route }
                                when {
                                    fromIdx >= 0 && toIdx >= 0 && fromIdx != toIdx -> {
                                        val forward = toIdx > fromIdx
                                        slideInHorizontally(
                                            tween(220, easing = CCMotion.SpringEasing),
                                        ) { if (forward) slideTabPx else -slideTabPx } +
                                            fadeIn(tween(220, easing = CCMotion.SpringEasing), initialAlpha = 0.45f)
                                    }
                                    toIdx < 0 -> {
                                        slideInHorizontally(
                                            tween(280, easing = CCMotion.SpringEasing),
                                        ) { slidePushPx } +
                                            scaleIn(tween(280, easing = CCMotion.SpringEasing), initialScale = 0.988f) +
                                            fadeIn(tween(280, easing = CCMotion.SpringEasing), initialAlpha = 0.25f)
                                    }
                                    else -> fadeIn(tween(200))
                                }
                            }
                        },
                        exitTransition = {
                            if (reducedMotion) {
                                ExitTransition.None
                            } else {
                                val fromIdx = TABS.indexOfFirst { it.route == initialState.destination.route }
                                val toIdx = TABS.indexOfFirst { it.route == targetState.destination.route }
                                when {
                                    fromIdx >= 0 && toIdx >= 0 && fromIdx != toIdx -> {
                                        val forward = toIdx > fromIdx
                                        slideOutHorizontally(
                                            tween(220, easing = CCMotion.SpringEasing),
                                        ) { if (forward) -slideTabPx else slideTabPx } +
                                            fadeOut(tween(180))
                                    }
                                    toIdx < 0 -> {
                                        slideOutHorizontally(
                                            tween(240, easing = CCMotion.SpringEasing),
                                        ) { -slidePopPx } +
                                            fadeOut(tween(200))
                                    }
                                    else -> fadeOut(tween(180))
                                }
                            }
                        },
                        popEnterTransition = {
                            if (reducedMotion) {
                                EnterTransition.None
                            } else {
                                val fromIdx = TABS.indexOfFirst { it.route == initialState.destination.route }
                                val toIdx = TABS.indexOfFirst { it.route == targetState.destination.route }
                                when {
                                    fromIdx >= 0 && toIdx >= 0 && fromIdx != toIdx -> {
                                        val forward = toIdx > fromIdx
                                        slideInHorizontally(
                                            tween(220, easing = CCMotion.SpringEasing),
                                        ) { if (forward) slideTabPx else -slideTabPx } +
                                            fadeIn(tween(220, easing = CCMotion.SpringEasing), initialAlpha = 0.45f)
                                    }
                                    else -> {
                                        slideInHorizontally(
                                            tween(240, easing = CCMotion.SpringEasing),
                                        ) { -slidePopPx } +
                                            scaleIn(tween(240, easing = CCMotion.SpringEasing), initialScale = 0.99f) +
                                            fadeIn(tween(240, easing = CCMotion.SpringEasing), initialAlpha = 0.45f)
                                    }
                                }
                            }
                        },
                        popExitTransition = {
                            if (reducedMotion) {
                                ExitTransition.None
                            } else {
                                val fromIdx = TABS.indexOfFirst { it.route == initialState.destination.route }
                                val toIdx = TABS.indexOfFirst { it.route == targetState.destination.route }
                                when {
                                    fromIdx >= 0 && toIdx >= 0 && fromIdx != toIdx -> {
                                        val forward = toIdx > fromIdx
                                        slideOutHorizontally(
                                            tween(220, easing = CCMotion.SpringEasing),
                                        ) { if (forward) -slideTabPx else slideTabPx } +
                                            fadeOut(tween(180))
                                    }
                                    else -> {
                                        slideOutHorizontally(
                                            tween(240, easing = CCMotion.SpringEasing),
                                        ) { slidePushPx } +
                                            fadeOut(tween(200))
                                    }
                                }
                            }
                        },
                    ) {
            // ---- 一级 tab ----
            composable(Routes.HOME) {
                HomeScreen(
                    state = feed.home(
                        study = displayedStudy,
                        notices = demo?.notices ?: noticesState,
                        prefs = displayedPrefs,
                        today = homeClock.toLocalDate(),
                        now = homeClock.toLocalTime(),
                        card = demo?.card ?: cardState.info,
                    ).copy(
                        refreshingSchedule = displayedStudy.eamsCourseBusy,
                        schoolLoggedIn = demo != null || displayedStudy.schoolSessionVerified,
                        hasSchedule = displayedStudy.courses.hasTable,
                        courseError = displayedStudy.eamsCourseError,
                        aircon = demo?.let {
                            cn.edu.haust.campusassistant.ui.screen.home.HomePowerReading(
                                "空调电量", "示例房间", 42.6, "度", "示例读数", balanceYuan = 23.4,
                            )
                        } ?: airconState.reading?.let { value ->
                            val stamp = java.text.SimpleDateFormat("MM/dd HH:mm", java.util.Locale.CHINA).format(java.util.Date(value.syncedAt))
                            cn.edu.haust.campusassistant.ui.screen.home.HomePowerReading(
                                "空调电量", value.room.label, value.remainingKwh, value.quantityUnit,
                                if (airconState.error == null) "更新于 " + stamp else "上次读数 · " + stamp,
                                balanceYuan = value.balanceYuan,
                            )
                        },
                        dorm = dormState.reading?.takeUnless { demo != null }?.let { value ->
                        val stamp = java.text.SimpleDateFormat("MM/dd HH:mm", java.util.Locale.CHINA).format(java.util.Date(value.syncedAt))
                        cn.edu.haust.campusassistant.ui.screen.home.HomePowerReading(
                            "宿舍电费", value.title, value.remaining, "度",
                            if (dormState.error == null) "更新于 " + stamp else "上次读数 · " + stamp,
                            usedKwh = value.used,
                        )
                    }),
                    onPowerSettings = { if (demo != null) globalAuthTarget = CampusAuthTarget.EAMS else powerPanel = it },
                    dormRoomLabel = dormState.room?.label,
                    dormPowerHint = if (dormState.refreshing) "正在查询电量…" else dormState.error,
                    airconRoomLabel = airconState.room?.label,
                    airconPowerHint = if (airconState.refreshing) "正在查询电量…" else airconState.error,
                    refresh = {
                        scope.launch {
                            if (demo == null) application.homeRefresh.refresh(userPrefs, force = true)
                            else {
                                charging.refresh()
                                reminders.showBanner("当前为演示模式，登录校园账号后可同步实时数据")
                            }
                        }
                    },
                    onRetrySchedule = {
                        scope.launch { studyRepo.refreshEams(bypassCooldown = true, courseOnly = true) }
                    },
                    study = { nav.navigate(Routes.TIMETABLE) },
                    onOpenDashboard = {
                        studyInitialTab = StudyTab.CHAOXING
                        studyTabRequestKey += 1
                        switchTab(Routes.STUDY)
                    },
                    // D13：首页考试胶囊与考试倒计时卡都到「考试」列表（`App.tsx:2756`）
                    onOpenExam = { nav.navigate(Routes.EXAM) },
                    onOpenClassrooms = { name, campus ->
                        classroomInitCampus = when (campus) {
                            "xiyuan" -> "西苑"
                            "kaiyuan" -> "开元"
                            else -> ""
                        }
                        // C5：首页选中的教学楼名不能被丢弃（`App.tsx:2311-2313` 的 initialBuilding）
                        classroomInitBuilding = name.orEmpty()
                        nav.navigate(Routes.CLASSROOM)
                    },
                    notices = { nav.navigate(Routes.NOTICES) },
                    // N-09 / Home.tsx:1580-1594：首页单条通知点击 → 立即标已读并原地弹出正文弹窗
                    onOpenNotice = { notice ->
                        if (demo != null) {
                            demoReadKeys = demoReadKeys + notice.id
                        } else {
                            scope.launch { prefs.markNoticeRead(notice.id) }
                        }
                        val sourceNotices = demo?.notices ?: noticesState
                        homeDetailNotice = sourceNotices.items.firstOrNull { it.key == notice.id }
                            ?: cn.edu.haust.campusassistant.feature.notices.NoticeItem(
                                source = notice.id.substringBefore(':', ""),
                                sourceName = notice.source,
                                id = notice.id.substringAfter(':', notice.id),
                                title = notice.title,
                                date = notice.dateText,
                                dept = "",
                                url = "",
                            )
                    },
                    // N-02：校园卡 tile → 校园卡页
                    onOpenCard = { nav.navigate(Routes.CARD) },
                    onOpenChargers = {
                        chargerOpenKey = null
                        switchTab(Routes.CHARGERS)
                    },
                    onOpenChargerDetail = { rowKey ->
                        chargerOpenKey = rowKey
                        switchTab(Routes.CHARGERS)
                    },
                    sharedUserLocation = userLocation,
                    sharedLocating = locating,
                    sharedLocateSeq = locateSeq,
                    onLocateUser = { locate() },
                    onOpenGuide = { openGuide(application) },
                    onOpenHekehui = { switchTab(Routes.RESOURCES) },
                    onFastCodeOpened = { application.trackAppEvent(AppEventName.OPEN_FASTCODE) },
                    onLogin = {
                        if (demo != null) scope.launch { prefs.dismissDemoTip() }
                        globalAuthTarget = CampusAuthTarget.EAMS
                    },
                    demoMode = demo != null,
                    showDemoTip = demo != null && !userPrefs.demoTipDismissed,
                    syncMessage = when {
                        globalAuthTarget == CampusAuthTarget.EAMS -> ""
                        verifyingSchool -> HomeSyncStage.LOGGING_IN.message(false)
                        else -> homeSyncStage.bannerFor(studyState)
                    },
                    focusRoom = mapFocusRoom,
                    onConsumeFocus = { mapFocusRoom = null },
                    onToast = reminders::showBanner,
                    onDismissDemoTip = { if (demo != null) scope.launch { prefs.dismissDemoTip() } },
                )
            }
            composable(Routes.STUDY) {
                Box(tabContentPadding) {
                    androidx.compose.runtime.key(studyTabRequestKey) {
                        StudyScreen(
                            repository = studyRepo,
                            demoState = demo?.study,
                            onRequestAuth = { globalAuthTarget = it },
                            cookieJar = application.campusCookies,
                            prefs = prefs,
                            initialTab = studyInitialTab,
                            initialCampus = classroomInitCampus,
                            initialBuilding = classroomInitBuilding,
                            onOpenSection = { section ->
                                when (section) {
                                    StudyTab.SCHEDULE -> nav.navigate(Routes.TIMETABLE)
                                    StudyTab.EXAMS -> nav.navigate(Routes.EXAM)
                                    StudyTab.CLASSROOMS -> {
                                        classroomInitCampus = ""
                                        classroomInitBuilding = ""
                                        nav.navigate(Routes.CLASSROOM)
                                    }
                                    StudyTab.CHAOXING -> { studyInitialTab = section; studyTabRequestKey += 1 }
                                }
                            },
                            // C4：教室行 → 回首页 3D 地图定位楼栋（`App.tsx:2611-2617`）
                            onLocateBuilding = { roomOrBuilding ->
                                studyInitialTab = StudyTab.CHAOXING
                                studyTabRequestKey += 1
                                navigateToHomeAndFocus(roomOrBuilding)
                            },
                        )
                    }
                }
            }
            composable(Routes.TIMETABLE) {
                Box(subContentPadding) {
                    StudyScreen(
                        repository = studyRepo,
                        cookieJar = application.campusCookies,
                        prefs = prefs,
                        initialTab = StudyTab.SCHEDULE,
                        onBack = { nav.popBackStack() },
                        onOpenSection = { if (it == StudyTab.EXAMS) nav.navigate(Routes.EXAM) },
                        demoState = demo?.study,
                        onRequestAuth = { globalAuthTarget = it },
                        onLocateBuilding = ::navigateToHomeAndFocus,
                    )
                }
            }
            composable(Routes.EXAM) {
                Box(subContentPadding) {
                    StudyScreen(
                        repository = studyRepo,
                        cookieJar = application.campusCookies,
                        prefs = prefs,
                        initialTab = StudyTab.EXAMS,
                        onBack = { nav.popBackStack() },
                        demoState = demo?.study,
                        onRequestAuth = { globalAuthTarget = it },
                    )
                }
            }
            composable(Routes.CLASSROOM) {
                val buildings by produceState(emptyMap<String, List<CampusMapData.Building>>(), application) {
                    value = withContext(Dispatchers.IO) {
                        listOf(CampusLayers.CAMPUS_KAIYUAN, CampusLayers.CAMPUS_XIYUAN).associateWith { campus ->
                            JsonCampusSource.load(application, campus)?.buildings.orEmpty()
                        }
                    }
                }
                Box(subContentPadding) {
                    StudyScreen(
                        studyRepo, application.campusCookies, prefs,
                        initialTab = StudyTab.CLASSROOMS,
                        initialCampus = classroomInitCampus,
                        initialBuilding = classroomInitBuilding,
                        onBack = { nav.popBackStack() },
                        demoState = demo?.study,
                        onRequestAuth = { globalAuthTarget = it },
                        onLocateBuilding = ::navigateToHomeAndFocus,
                        canLocateClassroom = { label ->
                            CampusMapPois.matchRoomToCampusBuilding(
                                label,
                                kaiyuanBuildings = buildings[CampusLayers.CAMPUS_KAIYUAN].orEmpty(),
                                xiyuanBuildings = buildings[CampusLayers.CAMPUS_XIYUAN].orEmpty(),
                            ) != null
                        },
                    )
                }
            }
            composable(Routes.NOTICES) {
                Box(subContentPadding) {
                    if (demo != null) {
                        NoticesContent(
                            state = demo.notices, userPrefs = displayedPrefs, openNoticeKey = noticeOpenKey,
                            onConsumedOpenKey = { noticeOpenKey = null },
                            onRequestSchoolLogin = { globalAuthTarget = CampusAuthTarget.EAMS },
                            onRefresh = {}, onMarkRead = { demoReadKeys = demoReadKeys + it },
                            onMarkAllRead = { demoReadKeys = demoReadKeys + it },
                            onSaveColleges = { demoColleges = it },
                            loadBody = { demo.body(it) }, loadImage = { _, _ -> null },
                            onBack = { closeNoticesSub() },
                        )
                    } else NoticesScreen(
                        repository = noticeRepo,
                        prefs = prefs,
                        onRequestSchoolLogin = { globalAuthTarget = CampusAuthTarget.EAMS },
                        openNoticeKey = noticeOpenKey,
                        onConsumedOpenKey = { noticeOpenKey = null },
                        loginEpoch = noticeLoginEpoch,
                        onBack = { closeNoticesSub() },
                    )
                }
            }
            composable(Routes.CARD) {
                Box(subContentPadding) {
                    if (demo != null) {
                        CardContent(CardUiState(info = demo.card), { nav.popBackStack() }, {},
                            { globalAuthTarget = CampusAuthTarget.EAMS })
                    } else CardScreen(
                        repository = cardRepo,
                        onBack = { nav.popBackStack() },
                        onRequestSchoolLogin = { globalAuthTarget = CampusAuthTarget.EAMS },
                    )
                }
            }
            composable(Routes.MINE) {
                Box(subContentPadding) {
                    MineScreen(
                        onInSubChange = { mineInSub = it },
                        hasUpdate = releaseManifest?.takeIf { it.includeBeta == userPrefs.updateSettings.includeBeta }
                            ?.best?.versionName?.let { it != userPrefs.updateSettings.ignoredVersion } == true,
                        feedbackRequest = welcomeFeedback,
                        onFeedbackRequestConsumed = { welcomeFeedback = 0 },
                        onReplayOnboarding = {
                            onboardingStep = 0
                            onboardingReplay = true
                            onboardingOpen = true
                        },
                        onOpenAuth = { target -> globalAuthTarget = target },
                        onOpenPushSettings = null, // 「推送与提醒」在 MineScreen 内部以子页承载
                        onOpenUpdateSettings = { showUpdate = true },
                        onOpenGuide = { openGuide(application) },
                        onOpenChargers = { mainTab(Routes.CHARGERS) },
                        onOpenNotificationSettings = {
                            application.chargeLive.openNotificationSettings()
                        },
                        onToast = reminders::showBanner,
                    )
                }
            }

            // v0.3.5：资料 tab = 河科汇资料库（`HekehuiHub`）
            composable(Routes.RESOURCES) {
                Box(tabContentPadding) {
                    cn.edu.haust.campusassistant.ui.screen.HekehuiResourcesScreen(
                        repository = application.hekehui,
                        onTrack = { AppEventName.parse(it)?.let(application::trackAppEvent) },
                        onToast = reminders::showBanner,
                    )
                }
            }

            // ---- 充电桩一级 tab（v0.3.5 从二级页升为底栏独立入口）----
            composable(Routes.CHARGERS) {
                Box(tabContentPadding) {
                    ChargerListScreen(
                        openKey = chargerOpenKey,
                        onOpenKey = { chargerOpenKey = it },
                        userLocation = userLocation,
                        locating = locating,
                        onLocate = { locate() },
                        onToast = reminders::showBanner,
                    )
                }
            }
        }
                }
            }

            // 1b. 浮动液态玻璃底栏（位于 ccBackdropSource 之外，实时采样底层画布 + 320ms Spring 滑入滑出）
            AnimatedVisibility(
                visible = showTabBar,
                modifier = Modifier.align(Alignment.BottomCenter),
                enter = if (reducedMotion) {
                    fadeIn(tween(0))
                } else {
                    slideInVertically(
                        animationSpec = tween(durationMillis = 320, easing = CCMotion.SpringEasing),
                        initialOffsetY = { it + tabExtraHidePx },
                    ) + fadeIn(animationSpec = tween(220))
                },
                exit = if (reducedMotion) {
                    fadeOut(tween(0))
                } else {
                    slideOutVertically(
                        animationSpec = tween(durationMillis = 320, easing = CCMotion.SpringEasing),
                        targetOffsetY = { it + tabExtraHidePx },
                    ) + fadeOut(animationSpec = tween(220))
                },
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .windowInsetsPadding(WindowInsets.navigationBars)
                        .padding(
                            horizontal = CCGlass.SideMargin,
                            vertical = CCGlass.BottomMargin,
                        ),
                    contentAlignment = Alignment.Center,
                ) {
                    GlassTabBar(
                        items = TABS.map { TabItem(it.label, it.icon) },
                        selectedIndex = TABS.indexOfFirst { it.route == currentRoute }.coerceAtLeast(0),
                        onSelect = { idx -> mainTab(TABS[idx].route) },
                    )
                }
            }

            val updEnterPx = with(density) { 32.dp.roundToPx() }
            val updExitPx = with(density) { 28.dp.roundToPx() }
            AnimatedVisibility(
                visible = showUpdate,
                enter = if (reducedMotion) {
                    EnterTransition.None
                } else {
                    fadeIn(tween(CCMotion.duration(320, reducedMotion))) +
                        slideInHorizontally(tween(CCMotion.duration(320, reducedMotion), easing = CCMotion.SpringEasing)) { updEnterPx } +
                        scaleIn(
                            initialScale = 0.985f,
                            animationSpec = tween(CCMotion.duration(320, reducedMotion), easing = CCMotion.SpringEasing),
                        )
                },
                exit = if (reducedMotion) {
                    ExitTransition.None
                } else {
                    fadeOut(tween(CCMotion.duration(220, reducedMotion))) +
                        slideOutHorizontally(tween(CCMotion.duration(220, reducedMotion))) { updExitPx }
                },
            ) {
                UpdateScreen(
                    onBack = { showUpdate = false },
                    onToast = reminders::showBanner,
                )
            }
        }

        // 2. 全站悬浮 Toast 胶囊（替代 Material Snackbar）
        CCToastHost(
            message = banner?.text,
            bottomClearance = if (showTabBar) 88.dp else 26.dp,
        )
    }

    if (releaseWelcome && !showUpdate && globalAuthTarget == null) {
        fun closeWelcome() {
            releaseWelcome = false
            scope.launch { prefs.setReleaseWelcomeSeenVersion(welcomeVersion) }
        }
        cn.edu.haust.campusassistant.ui.screen.ReleaseWelcome(
            version = welcomeVersion,
            close = ::closeWelcome,
            onToast = reminders::showBanner,
        ) {
            closeWelcome()
            welcomeFeedback += 1
            switchTab(Routes.MINE)
        }
    }

    val bestAvailable = releaseManifest?.takeIf { it.includeBeta == userPrefs.updateSettings.includeBeta }?.best?.takeIf {
        it.versionName != userPrefs.updateSettings.ignoredVersion &&
            it.versionName != dismissedUpdateVersion
    }
    if (bestAvailable != null && !showUpdate && !releaseWelcome && globalAuthTarget == null) {
        UpdateAvailableModal(
            release = bestAvailable,
            onIgnore = { ver ->
                dismissedUpdateVersion = ver
                scope.launch {
                    prefs.setUpdateSettings(userPrefs.updateSettings.copy(ignoredVersion = ver))
                }
                // App.tsx:2539-2545：忽略版本时给出可见反馈。
                reminders.showBanner("已忽略 v$ver 的提醒")
            },
            onClose = { dismissedUpdateVersion = bestAvailable.versionName },
        )
    }

    when (powerPanel) {
        cn.edu.haust.campusassistant.ui.screen.home.HomePowerTab.AIRCON ->
            cn.edu.haust.campusassistant.ui.screen.AirconBindingDialog(
                aircon, powerLoginEpoch,
                onLogin = { globalAuthTarget = CampusAuthTarget.EAMS },
                onDismiss = { powerPanel = null },
            )
        cn.edu.haust.campusassistant.ui.screen.home.HomePowerTab.DORM ->
            cn.edu.haust.campusassistant.ui.screen.DormBindingDialog(
                dormPower, powerLoginEpoch,
                onLogin = { globalAuthTarget = CampusAuthTarget.DORM_POWER },
                onDismiss = { powerPanel = null },
                schoolLoggedIn = demo != null || displayedStudy.schoolSessionVerified,
                onAuthorizeDorm = { globalAuthTarget = CampusAuthTarget.DORM_POWER },
            )
        null -> Unit
    }

    homeDetailNotice?.let { item ->
        cn.edu.haust.campusassistant.feature.notices.NoticeDetailDialog(
            item = item,
            loadBody = { n ->
                if (demo != null) demo.body(n) else noticeRepo.loadBodyDetailed(n)
            },
            loadImage = { imgUrl, referer ->
                if (demo != null) null else noticeRepo.fetchNoticeImage(imgUrl, referer)
            },
            onRequestSchoolLogin = {
                returnToHomeNotice = item
                homeDetailNotice = null
                globalAuthTarget = CampusAuthTarget.EAMS
            },
            onDismiss = { homeDetailNotice = null },
            loginEpoch = noticeLoginEpoch,
        )
    }

    globalAuthTarget?.let { target ->
        CampusWebAuthDialog(
            target = target,
            cookieJar = application.campusCookies,
            memory = application.campusLogin,
            readSchoolAccount = application::readSchoolSessionAccount,
            onSchoolSessionReady = application::acceptSchoolSession,
            initialChaoxingAccount = userPrefs.chaoxingLastAccount,
            onRememberChaoxingAccount = { acct -> scope.launch { prefs.setChaoxingLastAccount(acct) } },
            onDismiss = {
                globalAuthTarget = null
                homeDetailNotice = returnToHomeNotice ?: homeDetailNotice
                returnToHomeNotice = null
            },
            onAuthenticated = { classroomToken ->
                globalAuthTarget = null
                scope.launch {
                    if (userPrefs.demoMode && target in setOf(CampusAuthTarget.EAMS, CampusAuthTarget.CHAOXING)) {
                        prefs.setDemoMode(false)
                    }
                    when (target) {
                        CampusAuthTarget.EAMS -> {
                            application.resetElectricitySession()
                            powerLoginEpoch += 1
                            noticeLoginEpoch += 1
                            if (returnToHomeNotice != null) {
                                homeDetailNotice = returnToHomeNotice
                                returnToHomeNotice = null
                            }
                            application.homeRefresh.refresh(
                                userPrefs.copy(demoMode = false), force = true, afterSchoolLogin = true,
                            )
                        }
                        CampusAuthTarget.CLASSROOM -> {
                            if (!classroomToken.isNullOrBlank()) studyRepo.saveClassroomToken(classroomToken)
                            studyRepo.loadClassroomMeta()
                        }
                        CampusAuthTarget.CHAOXING -> studyRepo.refreshAfterChaoxingLogin()
                        CampusAuthTarget.DORM_POWER -> {
                            dormPower.sessionChanged()
                            aircon.clearSession()
                            powerLoginEpoch += 1
                        }
                    }
                }
            },
        )
    }

    // N-06：通知原文 / 附件的应用内浏览器
    inAppBrowser?.let { (url, title) ->
        CampusInAppWebDialog(
            url = url,
            title = title,
            cookieJar = application.campusCookies,
            onDismiss = { inAppBrowser = null },
        )
    }
    } // end backdrop provider
            } // end else (MainShell)
        } // end when
    } // end CompositionLocalProvider
}

internal suspend fun warmUpSchoolPortal(app: cn.edu.haust.campusassistant.Campus) {
    try {
        withTimeoutOrNull(4_500L) { app.campusBrowser.warmupNoticePortal() }
    } catch (cancelled: CancellationException) {
        throw cancelled
    } catch (_: Exception) {
        // Notices and campus card can still try their own signed-in request.
    }
}

/** 本机是否已有真实用户偏好/缓存（冷启动判断进入「回看模式」用，`snapshot.ts:62-83` 同义）。 */
private suspend fun hasExistingUserData(app: cn.edu.haust.campusassistant.Campus): Boolean =
    kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
        // Partial setup choices do not count as an existing account.
        !app.db.load("school:courses").isNullOrBlank() ||
            !app.vault.read("dorm_power_room").isNullOrBlank() ||
            !app.vault.read("aircon_room").isNullOrBlank() ||
            !app.vault.read("school_session_account").isNullOrBlank() ||
            app.campusLogin.load(cn.edu.haust.campusassistant.core.datastore.CampusAccount.SCHOOL) != null
    }

/** 打开《河科大生存指北》—— 内置 WebView 不可用时退回系统浏览器。 */
private fun openGuide(context: android.content.Context) {
    val url = "https://docs.qq.com/doc/DZlNsbmhTSXRuUURa"
    cn.edu.haust.campusassistant.util.ExternalLinks.open(context, url)
}
