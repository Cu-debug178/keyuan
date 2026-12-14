package top.qianze.campus.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Person
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Snackbar
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import top.qianze.campus.core.datastore.UserPreferences
import top.qianze.campus.core.design.component.GlassTabBar
import top.qianze.campus.core.design.component.TabItem
import top.qianze.campus.core.design.theme.LocalIsDark
import top.qianze.campus.core.design.token.CCColor
import top.qianze.campus.core.design.token.CCDarkColor
import top.qianze.campus.core.design.token.CCGlass
import top.qianze.campus.core.design.token.CCMotion
import top.qianze.campus.feature.notices.NoticesScreen
import top.qianze.campus.feature.study.CampusAuthTarget
import top.qianze.campus.feature.study.CampusWebAuthDialog
import top.qianze.campus.feature.study.StudyScreen
import top.qianze.campus.feature.study.StudyTab
import top.qianze.campus.ui.screen.ChargerListScreen
import top.qianze.campus.ui.screen.FavoritesScreen
import top.qianze.campus.ui.screen.MapScreen
import top.qianze.campus.ui.screen.MineScreen
import top.qianze.campus.ui.screen.PortDetailScreen
import top.qianze.campus.ui.screen.StationDetailScreen
import top.qianze.campus.ui.screen.campus
import top.qianze.campus.ui.screen.home.HomeScreen
import top.qianze.campus.widget.CampusGlanceWidget

object Routes {
    // 一级 tab（契约 §2.1）
    const val HOME = "home"
    const val STUDY = "study"
    const val NOTICES = "notices"
    const val MINE = "mine"

    // 二级（充电桩业务）
    const val CHARGERS = "chargers"
    const val MAP = "map"
    const val FAVORITES = "favorites"

    const val STATION_DETAIL = "station/{provider}/{stationId}"
    fun stationDetail(provider: String, stationId: String) = "station/$provider/$stationId"

    const val PORT_DETAIL = "port/{provider}/{stationId}/{connectorId}"
    fun portDetail(provider: String, stationId: String, connectorId: String) =
        "port/$provider/$stationId/$connectorId"
}

private data class TabDef(val route: String, val label: String, val icon: ImageVector)

private val TABS = listOf(
    TabDef(Routes.HOME, "首页", Icons.Filled.Home),
    TabDef(Routes.STUDY, "学习", Icons.AutoMirrored.Filled.MenuBook),
    TabDef(Routes.NOTICES, "通知", Icons.Filled.Notifications),
    TabDef(Routes.MINE, "我的", Icons.Filled.Person),
)

@Composable
fun CampusChargeApp() {
    val application = campus()
    val reminders = application.reminders
    val charging = application.charge
    val studyRepo = application.study
    val noticeRepo = application.notices
    val prefs = application.prefs
    val scope = rememberCoroutineScope()

    val banner by reminders.banner.collectAsState()
    val feed by charging.feed.collectAsState()
    val studyState by studyRepo.state.collectAsState()
    val noticesState by noticeRepo.state.collectAsState()
    val userPrefs by prefs.preferences.collectAsState(initial = UserPreferences())

    var studyInitialTab by remember { mutableStateOf(StudyTab.SCHEDULE) }
    // 从首页「查空教室」带入的校区（「开元」/「西苑」）；`App.tsx:2311-2313` 的 classroomInitCampus
    var classroomInitCampus by remember { mutableStateOf("") }
    var globalAuthTarget by remember { mutableStateOf<CampusAuthTarget?>(null) }
    // 充电三视图（列表 / 站点详情 / 单口详情）在 `ChargerListScreen` 内部以 `openKey` 切换
    var chargerOpenKey by remember { mutableStateOf<String?>(null) }

    // ── 共享实时定位（`App.tsx:534-535` 的 userLocation / locatingUser / locateSeq）────
    // 地图与充电页「定位测距」共用同一份位置；仅在用户主动点击时申请权限。
    var userLocation by remember { mutableStateOf<Pair<Double, Double>?>(null) }
    var locating by remember { mutableStateOf(false) }
    // 定位成功序号：地图相机靠它触发一次「飞到当前位置」（`Home.tsx:290` 的 locateSeq）
    var locateSeq by remember { androidx.compose.runtime.mutableIntStateOf(0) }
    val locator = androidx.activity.compose.rememberLauncherForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts.RequestMultiplePermissions(),
    ) { result ->
        if (result.values.none { it }) {
            locating = false
            android.widget.Toast.makeText(application, "定位失败，请检查系统定位开关与权限", android.widget.Toast.LENGTH_SHORT).show()
        } else {
            runCatching {
                val manager = application.getSystemService(android.location.LocationManager::class.java)
                val fine = result["android.permission.ACCESS_FINE_LOCATION"] == true
                val provider = if (
                    manager.isProviderEnabled(android.location.LocationManager.GPS_PROVIDER) && fine
                ) {
                    android.location.LocationManager.GPS_PROVIDER
                } else {
                    android.location.LocationManager.NETWORK_PROVIDER
                }
                androidx.core.location.LocationManagerCompat.getCurrentLocation(
                    manager,
                    provider,
                    null as android.os.CancellationSignal?,
                    androidx.core.content.ContextCompat.getMainExecutor(application),
                ) { loc ->
                    locating = false
                    if (loc != null) {
                        val coord = loc.longitude to loc.latitude
                        userLocation = coord
                        locateSeq += 1
                        // 旧 `Feed` 视图（首页充电胶囊 / 地图页）按用户位置重算距离
                        charging.locate(loc.latitude, loc.longitude)
                    } else {
                        android.widget.Toast.makeText(application, "定位超时，请稍后重试", android.widget.Toast.LENGTH_SHORT).show()
                    }
                }
            }.onFailure {
                locating = false
                android.widget.Toast.makeText(application, "定位服务暂不可用", android.widget.Toast.LENGTH_SHORT).show()
            }
        }
    }
    fun locate() {
        locating = true
        locator.launch(
            arrayOf(
                "android.permission.ACCESS_COARSE_LOCATION",
                "android.permission.ACCESS_FINE_LOCATION",
            ),
        )
    }

    LaunchedEffect(Unit) {
        launch { studyRepo.loadCache() }
        launch { noticeRepo.loadCached() }
        launch { charging.refresh() }
        launch {
            reminders.sync()
            while (true) {
                if (application.foreground && reminders.subscriptions.value.isNotEmpty()) {
                    runCatching { reminders.poll(inApp = true) }
                }
                delay(60_000)
            }
        }
    }

    LaunchedEffect(studyState.courses.fetchedAt) {
        if (studyState.courses.fetchedAt > 0L) {
            CampusGlanceWidget.refreshAll(application)
        }
    }

    LaunchedEffect(banner) {
        if (banner.isNotEmpty()) {
            delay(4200)
            reminders.banner.compareAndSet(banner, "")
        }
    }

    val nav = rememberNavController()
    val backStack by nav.currentBackStackEntryAsState()
    val currentRoute = backStack?.destination?.route
    val dark = LocalIsDark.current

    fun switchTab(target: String) {
        if (target != currentRoute) {
            nav.navigate(target) {
                popUpTo(nav.graph.findStartDestination().id) { saveState = true }
                launchSingleTop = true
                restoreState = true
            }
        }
    }

    val showTabBar = TABS.any { it.route == currentRoute }

    Scaffold(
        containerColor = if (dark) CCDarkColor.Ground else CCColor.Ground,
        snackbarHost = {
            if (banner.isNotEmpty()) {
                Snackbar(Modifier.padding(16.dp)) { Text(banner) }
            }
        },
        bottomBar = {
            AnimatedVisibility(
                visible = showTabBar,
                enter = slideInVertically(
                    animationSpec = tween(CCMotion.PILL_MS),
                    initialOffsetY = { it },
                ) + fadeIn(animationSpec = tween(220)),
                exit = slideOutVertically(
                    animationSpec = tween(CCMotion.PILL_MS),
                    targetOffsetY = { it },
                ) + fadeOut(animationSpec = tween(220)),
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
                        onSelect = { idx -> switchTab(TABS[idx].route) },
                    )
                }
            }
        },
    ) { innerPadding ->
        NavHost(
            navController = nav,
            startDestination = Routes.HOME,
        ) {
            // ---- 一级 tab ----
            composable(Routes.HOME) {
                HomeScreen(
                    state = feed.home(study = studyState, notices = noticesState, prefs = userPrefs),
                    refresh = {
                        scope.launch {
                            launch { charging.refresh() }
                            launch { noticeRepo.refreshAll(userPrefs.subscribedColleges) }
                        }
                    },
                    study = {
                        studyInitialTab = StudyTab.SCHEDULE
                        switchTab(Routes.STUDY)
                    },
                    onOpenClassrooms = { _, campus ->
                        classroomInitCampus = when (campus) {
                            "xiyuan" -> "西苑"
                            "kaiyuan" -> "开元"
                            else -> ""
                        }
                        studyInitialTab = StudyTab.CLASSROOMS
                        switchTab(Routes.STUDY)
                    },
                    notices = { switchTab(Routes.NOTICES) },
                    onOpenChargers = {
                        chargerOpenKey = null
                        nav.navigate(Routes.CHARGERS)
                    },
                    // 5f20d80（`App.tsx:2724-2727`）：首页选中充电楼栋 → 带 chargerKey 直达插口明细
                    onOpenChargerDetail = { rowKey ->
                        chargerOpenKey = rowKey
                        nav.navigate(Routes.CHARGERS)
                    },
                    onOpenMap = { nav.navigate(Routes.MAP) },
                    // 与充电页共用一份定位（`App.tsx:2578-2580` / `:2728-2731`）
                    sharedUserLocation = userLocation,
                    sharedLocating = locating,
                    sharedLocateSeq = locateSeq,
                    onLocateUser = { locate() },
                )
            }
            composable(Routes.STUDY) {
                Box(Modifier.padding(innerPadding)) {
                    StudyScreen(
                        repository = studyRepo,
                        cookieJar = application.campusCookies,
                        prefs = prefs,
                        initialTab = studyInitialTab,
                        initialCampus = classroomInitCampus,
                    )
                }
            }
            composable(Routes.NOTICES) {
                Box(Modifier.padding(innerPadding)) {
                    NoticesScreen(
                        repository = noticeRepo,
                        prefs = prefs,
                        onRequestSchoolLogin = { globalAuthTarget = CampusAuthTarget.EAMS },
                    )
                }
            }
            composable(Routes.MINE) {
                Box(Modifier.padding(innerPadding)) {
                    MineScreen(
                        onOpenFavorites = { nav.navigate(Routes.FAVORITES) },
                        onOpenAuth = { target -> globalAuthTarget = target },
                    )
                }
            }

            // ---- 充电桩二级页 ----
            composable(Routes.CHARGERS) {
                Box(Modifier.padding(innerPadding)) {
                    ChargerListScreen(
                        onBack = {
                            if (chargerOpenKey != null) chargerOpenKey = null else nav.popBackStack()
                        },
                        onOpenMap = { nav.navigate(Routes.MAP) },
                        openKey = chargerOpenKey,
                        onOpenKey = { chargerOpenKey = it },
                        userLocation = userLocation,
                        locating = locating,
                        onLocate = { locate() },
                    )
                }
            }
            composable(Routes.MAP) {
                Box(Modifier.padding(innerPadding)) {
                    MapScreen(
                        onBack = { nav.popBackStack() },
                        open = { p, id -> nav.navigate(Routes.stationDetail(p, id)) },
                    )
                }
            }
            composable(Routes.FAVORITES) {
                Box(Modifier.padding(innerPadding)) {
                    FavoritesScreen(
                        back = { nav.popBackStack() },
                        map = { nav.navigate(Routes.MAP) },
                        open = { p, id -> nav.navigate(Routes.stationDetail(p, id)) },
                    )
                }
            }
            composable(Routes.STATION_DETAIL) { entry ->
                Box(Modifier.padding(innerPadding)) {
                    StationDetailScreen(
                        provider = entry.arguments?.getString("provider").orEmpty(),
                        stationId = entry.arguments?.getString("stationId").orEmpty(),
                        onBack = { nav.popBackStack() },
                        onOpenPort = { p, sid, cid -> nav.navigate(Routes.portDetail(p, sid, cid)) },
                    )
                }
            }
            composable(Routes.PORT_DETAIL) { entry ->
                Box(Modifier.padding(innerPadding)) {
                    PortDetailScreen(
                        provider = entry.arguments?.getString("provider").orEmpty(),
                        stationId = entry.arguments?.getString("stationId").orEmpty(),
                        connectorId = entry.arguments?.getString("connectorId").orEmpty(),
                        onBack = { nav.popBackStack() },
                    )
                }
            }
        }
    }

    globalAuthTarget?.let { target ->
        CampusWebAuthDialog(
            target = target,
            cookieJar = application.campusCookies,
            onDismiss = { globalAuthTarget = null },
            onAuthenticated = { classroomToken ->
                globalAuthTarget = null
                scope.launch {
                    when (target) {
                        CampusAuthTarget.EAMS -> {
                            launch { studyRepo.refreshEams() }
                            launch { noticeRepo.refreshAll(userPrefs.subscribedColleges) }
                        }
                        CampusAuthTarget.CLASSROOM -> {
                            if (!classroomToken.isNullOrBlank()) studyRepo.saveClassroomToken(classroomToken)
                            studyRepo.loadClassroomMeta()
                        }
                        CampusAuthTarget.CHAOXING -> studyRepo.refreshChaoxing()
                    }
                }
            },
        )
    }
}
