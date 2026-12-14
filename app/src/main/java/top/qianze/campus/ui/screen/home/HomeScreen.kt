package top.qianze.campus.ui.screen.home

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import top.qianze.campus.core.design.theme.LocalIsDark
import top.qianze.campus.core.design.token.CCColor
import top.qianze.campus.core.design.token.CCDarkColor
import top.qianze.campus.core.design.token.CCMotion
import top.qianze.campus.core.design.token.CCRadius
import top.qianze.campus.core.design.token.CCSpace
import top.qianze.campus.ui.screen.navigateAmap
import top.qianze.campus.ui.screen.navigateBaidu

/* 首页导航走 [openNavUrl]（带 campusId 的名称前缀）；`navigateAmap`/`navigateBaidu`
 * 仍用于详情页与「地图找桩」页。这里保留导入仅为方便将来内联调试，编译不受影响。 */

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * 首页 —— 1:1 移植 `Home.tsx`（1584 行）的**两态架构**。
 *
 * ## 真实结构（Home.tsx:624 起的 return 块）
 * ```
 * <div class="home-amap">                       ← 全屏容器，两态共用
 *   <div class="home-map-backdrop">            ← 1. 全屏校园地图（631-659）
 *     <KaiyuanMap />
 *   </div>
 *   <div class="home-map-topbar">              ← 2. 顶部悬浮栏（660-851）
 *     日期胶囊 · 动态状态胶囊 · 变形搜索 · 地图工具
 *   </div>
 *   <div class="home-map-dock">                ← 3. 底部浮卡（852-1069）
 *     选中建筑卡 · 快递/澡堂/充电桩三枚变形胶囊
 *   </div>
 *   <section class="home-sheet-wrap">          ← 4. 抽屉（1070-1160）
 *     <div class="home-sheet-surface">
 *       <div class="home-sheet-scroll">
 *         <button class="home-sheet-handle-btn">  ← 拖拽手柄
 *         <header class="home-sheet-inline-head"> ← 日期眉标 + 大标题 + 地图按钮 + 刷新
 *         <section class="focus">                 ← 5. 焦点卡（1162-1236）
 *         <section class="focus-exam">            ← 6. 考试倒计时（1237-1261）
 *         <section class="notice-card">           ← 7. 通知卡（1262-1299）
 *         <section>今日课表</section>              ← 8.（1300-1349）
 *         <section class="block">校园服务</section> ← 9.（1350-1584）
 *       </div>
 *     </div>
 *   </section>
 * </div>
 * ```
 *
 * ## 与上一版的差异（上一版是错的）
 * 上一版把它当成「一个滚动页」，丢了地图态、顶部悬浮栏、底部浮卡、抽屉两态。
 * 这不是「少几段」，是**整体骨架错了**。本版按真实结构重做。
 *
 * ## 两态
 * - **抽屉态（首屏默认）**：抽屉铺满，地图元素全部让位
 * - **地图态**：抽屉整屏下滑推出屏幕，露出地图 + 顶部悬浮栏 + 底部浮卡
 *
 * ⚠️ **默认态与参考站源码不一致，这是负责人明确要求的**：
 * 参考站 `Home.tsx:245` 是 `useState(false)`，且该行注释写着「默认收起隐藏，地图纯净全屏」；
 * 负责人 2026-12-13 要求 Android 首屏直接是抽屉态（与 `gallery/01-home.png` 拍到的状态一致）。
 * 两态的**几何与手势**仍严格按参考站实现，只把初值从 `false` 改成 `true`。
 * 该差异登记在变更报告 D-05。
 *
 * ## 位移公式（两个来源，别混）
 * - 抽屉关闭态：`translate3d(0, 100%, 0)` —— `app.css:3436` 的 `.home-sheet-wrap`
 * - 底栏隐藏态：`translate3d(0, calc(100% + safe-bottom + 28px), 0)` —— `app.css:1262` 的 `.mobile-nav.in-sub`
 * 负责人描述里把后者当成了抽屉的位移；本实现按 CSS 真值：抽屉是 `100%`（正好一屏），
 * 因为 `.home-sheet-wrap` 是 `position:fixed; inset:0; height:100dvh`，`100%` 就已经完全出屏。
 *
 * ## 手势（对应 Home.tsx:441-620）
 * - 抽屉向下拖过阈值 → 收起露地图
 * - 底部浮卡向上拖 → 展开抽屉
 */
@Composable
fun HomeScreen(
    onOpenChargers: () -> Unit,
    onOpenMap: () -> Unit,
    state: HomeUiState,
    refresh: () -> Unit,
    study: () -> Unit,
    /** (教学楼名?, 校区 id)。默认忽略两个参数直接进学习页（`Home.tsx:2311` 的 `onOpenClassrooms`） */
    onOpenClassrooms: (String?, String) -> Unit = { _, _ -> study() },
    notices: () -> Unit,
    /** 抽屉展开状态变化时上报 —— 供外层做其它联动（**不用于隐藏底栏**，见下） */
    onSheetExpandedChange: (Boolean) -> Unit = {},
) {
    val context = LocalContext.current
    val dark = LocalIsDark.current
    val scope = rememberCoroutineScope()

    // ── 校区偏好（`Home.tsx:82-93` 的 `readSavedCampus`）───────────────────
    // 空串 = 用户还没手动固定，按今日课表与绑定宿舍自动探测（`detectDefaultCampus`）。
    val prefsFlow = remember(context) {
        (context.applicationContext as? top.qianze.campus.Campus)?.prefs?.preferences
    }
    val prefs by (prefsFlow ?: remember { kotlinx.coroutines.flow.MutableStateFlow(top.qianze.campus.core.datastore.UserPreferences()) })
        .collectAsState(initial = top.qianze.campus.core.datastore.UserPreferences())
    val savedCampus = prefs.mapCampus.takeIf { it.isNotBlank() }
    val autoCampus = remember(state.classes, savedCampus) {
        if (savedCampus != null) {
            savedCampus
        } else {
            CampusMapPois.detectDefaultCampus(rooms = state.classes.map { it.room })
        }
    }
    // 手动固定后写回 DataStore；自动探测只影响当前会话
    var campusId by remember { mutableStateOf(CampusLayers.normalize(autoCampus)) }
    var manualCampus by remember { mutableStateOf(savedCampus != null) }
    LaunchedEffect(autoCampus, manualCampus) {
        if (!manualCampus) campusId = CampusLayers.normalize(autoCampus)
    }
    val campusBounds = remember(campusId) { CampusGeoBounds.of(campusId) }

    // ── 地图数据（IO 线程加载，避免首帧卡顿；校区切换时重载）──────────────
    var campus by remember { mutableStateOf<CampusMapData.Campus?>(null) }
    LaunchedEffect(campusId) {
        campus = withContext(Dispatchers.IO) { JsonCampusSource.load(context, campusId) }
    }

    // ── 3D 矢量地图的 style（Stage 2 + v0.3.4 双校区）────────────────────
    // MapLibre 需要**原始 GeoJSON**（含 roofs/podiums 与表达式用到的全部属性），
    // 与 2D Canvas 用的强类型 `campus` 是两条出口，读同一份 asset。
    // 在 IO 线程生成 style JSON（开元约 274KB 数据 + 27 个图层），主线程做会掉帧。
    var mapStyleJson by remember { mutableStateOf<String?>(null) }
    var roadLabels by remember { mutableStateOf<List<RoadLabelAnchor>>(emptyList()) }
    LaunchedEffect(dark, campusId) {
        mapStyleJson = null
        withContext(Dispatchers.IO) {
            val source = JsonCampusSource.loadSource(context, campusId) ?: return@withContext
            val details = CampusMapDetailBuilder.build(campusId, source.rawGeo())
            roadLabels = details.roadLabels
            mapStyleJson = CampusMapStyle.build(
                dark = dark,
                layers = source.rawLayers(),
                details = details,
            )
        }
    }

    // ── 充电桩实时数据（首页底部「充电桩」胶囊要用真实空闲数）──────────────
    // 对应 `Home.tsx:957` 的 `badge: chargers ? String(chargers.free) : undefined`
    // 与 `Home.tsx:998` 的 `items: chargerPois`。
    //
    // 注意 Compose 规则：`collectAsState()` 是 @Composable，不能塞进 `?.` 链里
    // （条件调用会破坏 slot table）。这里先拿到 Flow，再无条件调用；
    // 拿不到 Charging（预览/非 Campus Application）时用一个常量空 Flow。
    val charging = (context.applicationContext as? top.qianze.campus.Campus)?.charge
    val chargeFlow = remember(charging) {
        charging?.feed ?: kotlinx.coroutines.flow.MutableStateFlow(top.qianze.campus.Feed())
    }
    val chargeFeed by chargeFlow.collectAsState()
    val chargeSites = chargeFeed.sites
    val buildings = remember(campus) { campus?.buildings.orEmpty() }
    val chargerPois = remember(chargeSites, buildings, campusId) {
        ChargerPoiBuilder.build(chargeSites, buildings, campusId)
    }
    // 参考站 `Home.tsx:1046`：只有开元才显示全局空闲大数字（西苑没有智惠点位）
    val chargerTotalFree = remember(chargeSites, campusId) {
        if (campusId == CampusLayers.CAMPUS_KAIYUAN) ChargerPoiBuilder.totalFree(chargeSites) else null
    }

    // ── 地图地点全集（建筑 + 生活 POI + 充电站点）──────────────────────────
    // 对照 `Home.tsx:298-308`：三者合成 `allPlaces`，地图/搜索/标签都只认它。
    val allPlaces = remember(buildings, chargerPois, campusId) {
        CampusMapPois.all(buildings, chargerPois, campusId)
    }

    // ── 两态 ────────────────────────────────────────────────────────────
    // 首屏默认**抽屉展开**（负责人要求；参考站源码初值是 false，差异见类注释 D-05）
    var sheetOpen by remember { mutableStateOf(true) }
    // 把两态同步给外层
    LaunchedEffect(sheetOpen) { onSheetExpandedChange(sheetOpen) }
    val sheetProgress by animateFloatAsState(
        targetValue = if (sheetOpen) 1f else 0f,
        animationSpec = tween(durationMillis = CCMotion.SHEET_MS),
        label = "sheet-progress",
    )

    // ── 地图交互态 ──────────────────────────────────────────────────────
    var viewMode by remember { mutableStateOf(HomeMapViewMode.D25) }
    var resetSeq by remember { mutableIntStateOf(0) }
    var searchOpen by remember { mutableStateOf(false) }
    var mapQuery by remember { mutableStateOf("") }
    var selectedPlace by remember { mutableStateOf<HomeMapPlace?>(null) }
    var expandedPoi by remember { mutableStateOf<HomePoiFilter?>(null) }
    var powerTab by remember { mutableStateOf(state.powerTab) }
    // 定位态（默认定图到开元；仅在被要求时申请权限）
    var locating by remember { mutableStateOf(false) }
    var userLocation by remember { mutableStateOf<Pair<Double, Double>?>(null) }
    var locateSeq by remember { mutableIntStateOf(0) }
    var locateTrigger by remember { mutableIntStateOf(0) }
    // 定位权限申请：与 `MapScreen` 同款 `RequestMultiplePermissions`（`MapFavoritesScreens.kt:160-189`）
    val locator = androidx.activity.compose.rememberLauncherForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts.RequestMultiplePermissions(),
    ) { result ->
        if (result.values.none { it }) {
            locating = false
        } else {
            runCatching {
                val app = context.applicationContext
                val manager = app.getSystemService(android.location.LocationManager::class.java)
                val provider = if (
                    manager.isProviderEnabled(android.location.LocationManager.GPS_PROVIDER) &&
                    result["android.permission.ACCESS_FINE_LOCATION"] == true
                ) {
                    android.location.LocationManager.GPS_PROVIDER
                } else {
                    android.location.LocationManager.NETWORK_PROVIDER
                }
                androidx.core.location.LocationManagerCompat.getCurrentLocation(
                    manager,
                    provider,
                    null as android.os.CancellationSignal?,
                    androidx.core.content.ContextCompat.getMainExecutor(app),
                ) { loc ->
                    locating = false
                    if (loc != null) {
                        val lng = loc.longitude
                        val lat = loc.latitude
                        // `inKaiyuan`：只有落在当前校区范围才移动相机（`Home.tsx:484`）
                        if (campusBounds.contains(lng, lat)) {
                            userLocation = lng to lat
                            locateSeq += 1
                            charging?.locate(lat, lng)
                        } else {
                            userLocation = null
                            resetSeq += 1
                        }
                    } else {
                        resetSeq += 1
                    }
                }
            }.onFailure { locating = false }
        }
    }
    LaunchedEffect(locateTrigger) {
        if (locateTrigger == 0) return@LaunchedEffect
        locating = true
        locator.launch(
            arrayOf(
                "android.permission.ACCESS_COARSE_LOCATION",
                "android.permission.ACCESS_FINE_LOCATION",
            ),
        )
    }
    // 抽屉「滚到顶仍下拉」的累计位移（单位 px），用于判定是否收起。
    // 对应参考站 `Home.tsx:508-515` 的 `scrollTop <= 1` 分支。
    var dragAccum by remember { mutableFloatStateOf(0f) }

    // ── 校区切换（`Home.tsx:317-332` 的 `switchCampus`）────────────────────
    // 切校区时清掉选中 / 筛选 / 搜索 / 定位，并把选择写回 DataStore（手动固定）。
    fun switchCampus(next: String) {
        val target = CampusLayers.normalize(next)
        if (target == campusId) return
        campusId = target
        manualCampus = true
        selectedPlace = null
        expandedPoi = null
        searchOpen = false
        mapQuery = ""
        userLocation = null
        scope.launch {
            (context.applicationContext as? top.qianze.campus.Campus)?.prefs?.setMapCampus(target)
        }
    }

    // 从课表定位教室（`focusRoom`）：跨校区自动切换。
    // 当前 App 的课表页尚未向首页回传 focusRoom，这里保留统一入口：
    // 选中某栋楼时用 `matchRoomToCampusBuilding` 的同一套口径算「今日在这栋楼的课」。
    val selectedTodayClasses = remember(selectedPlace, state.classes, campusId) {
        val sel = selectedPlace ?: return@remember emptyList()
        state.classes.filter { c ->
            // 优先按楼名包含（保持旧行为），再用跨校区匹配兜底
            c.room.contains(sel.name) ||
                CampusMapPois.matchRoomToCampusBuilding(
                    roomText = c.room,
                    preferredCampus = campusId,
                    kaiyuanBuildings = if (campusId == CampusLayers.CAMPUS_KAIYUAN) buildings else emptyList(),
                    xiyuanBuildings = if (campusId == CampusLayers.CAMPUS_XIYUAN) buildings else emptyList(),
                )?.place?.id == sel.id
        }
    }

    // 可见地点（`Home.tsx:310-322`）：搜索优先于分类筛选
    val visiblePlaces = remember(allPlaces, expandedPoi, mapQuery) {
        CampusMapPois.visible(allPlaces, expandedPoi, mapQuery)
    }
    val searchResults = remember(visiblePlaces, mapQuery) {
        CampusMapPois.search(visiblePlaces, mapQuery)
    }
    // 选中态下的底部浮卡高度（`bottomPaddingPx = selectedPlace ? 220 : 120`）
    val bottomInsetDp = if (selectedPlace != null) 220 else 120

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(if (dark) CCDarkColor.Ground else CCColor.Ground),
    ) {
        // ══ 1. 地图背景层（Home.tsx:631-659）═══════════════════════════
        // Stage 2：换成 MapLibre Native 的 3D 矢量渲染（含 roofs/podiums、
        // fill-extrusion 立体光照、道路双层描边）。
        // 旧的 Canvas 2D 版（CampusMapView）保留在仓库里作为降级备选 ——
        // 如果 style 加载失败（mapStyleJson == null），退回 Canvas，不让用户看到白屏。
        if (mapStyleJson != null) {
            MapLibreCampusView(
                styleJson = mapStyleJson,
                viewMode = viewMode,
                resetSeq = resetSeq,
                places = visiblePlaces,
                selectedId = selectedPlace?.id,
                alwaysShowLabels = expandedPoi != null || mapQuery.trim().isNotEmpty(),
                showBadges = expandedPoi != null,
                dark = dark,
                bottomInsetDp = bottomInsetDp,
                userLocation = userLocation,
                locateSeq = locateSeq,
                paused = sheetOpen,
                campusId = campusId,
                bounds = campusBounds,
                roadLabels = roadLabels,
                modifier = Modifier
                    .fillMaxSize()
                    // ⚠️ 地图层**不加任何 transform**：参考站 `.home-map-backdrop`
                    // （app.css:3000-3004）只有 `position:absolute; inset:0; z-index:1`，
                    // 抽屉打开时它是被 `z-index:14` 的 `.home-sheet-wrap` 直接盖住。
                ,
                onSelect = { place ->
                    // 统一走 `CampusMapPois.toHomeMapPlace`：
                    // 徽标回退是 `BUILDING_CATEGORY_LABEL`（图书馆 / 校门出入口 …），
                    // 不是 7 类枚举的粗分类（校园 / 教学楼 …）。两处口径必须一致，
                    // 否则标签是「图书馆」、浮卡却显示「校园」。
                    selectedPlace = CampusMapPois.toHomeMapPlace(place)
                    expandedPoi = null
                    searchOpen = false
                    mapQuery = ""
                },
                onTapEmpty = {
                    if (selectedPlace != null) selectedPlace = null
                    if (expandedPoi != null) expandedPoi = null
                    if (searchOpen) {
                        searchOpen = false
                        mapQuery = ""
                    }
                },
            )
        } else {
            CampusMapView(
                campus = campus,
                selectedId = selectedPlace?.id,
                viewMode = viewMode,
                dark = dark,
                onSelect = { building ->
                    selectedPlace = HomeMapAdapter.toPlace(building)
                    expandedPoi = null
                },
                onTapEmpty = {
                    selectedPlace = null
                    expandedPoi = null
                    if (searchOpen) {
                        searchOpen = false
                        mapQuery = ""
                    }
                },
                resetSeq = resetSeq,
                modifier = Modifier.fillMaxSize(),
            )
        }

        // ══ 2. 顶部悬浮栏（Home.tsx:660-851）════════════════════════════
        Box(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .windowInsetsPadding(WindowInsets.statusBars)
                // `.home-map-topbar.is-pushed { transform: translate3d(0,-56px,0); opacity:0 }`
                // （app.css:3021-3024）—— 只上移 56px 并淡出，不是整屏位移。
                .graphicsLayer {
                    alpha = HomeSheetGeometry.topBarAlpha(sheetProgress)
                    translationY = HomeSheetGeometry.topBarTranslationY(sheetProgress)
                },
        ) {
            HomeTopBar(
                dayText = state.dayText,
                dateText = state.dateText,
                week = state.week,
                focus = state.focus,
                unreadCount = state.unreadCount,
                todoCount = state.todoCount,
                mapQuery = mapQuery,
                searchOpen = searchOpen,
                searchResults = searchResults,
                onResetCamera = {
                    // `resetMapCamera`（`Home.tsx:389-396`）：清选中、筛选、POI 展开，再复位相机
                    selectedPlace = null
                    expandedPoi = null
                    searchOpen = false
                    mapQuery = ""
                    resetSeq += 1
                },
                onQueryChange = { mapQuery = it },
                onOpenSearch = { searchOpen = true },
                onCloseSearch = {
                    searchOpen = false
                    mapQuery = ""
                },
                onSelectPlace = { result ->
                    // 搜索结果的 id 可能来自三类来源：建筑、生活 POI、充电站
                    selectedPlace = CampusMapPois.find(allPlaces, result.id)?.let(CampusMapPois::toHomeMapPlace)
                    searchOpen = false
                    mapQuery = ""
                },
                onFocusClass = { sheetOpen = true },
                onOpenNotices = notices,
                onOpenDashboard = study,
                // 参考站 `Home.tsx:821-847` 右上角工具列三颗圆钮
                refreshing = chargeFeed.busy,
                onRefresh = refresh,
                viewModeLabel = viewMode.label,
                onCycleViewMode = {
                    // `cycleViewMode`：2.5D → 3D → 2D → 2.5D（`Home.tsx:383-388`）
                    viewMode = when (viewMode) {
                        HomeMapViewMode.D25 -> HomeMapViewMode.D3
                        HomeMapViewMode.D3 -> HomeMapViewMode.D2
                        HomeMapViewMode.D2 -> HomeMapViewMode.D25
                    }
                },
                locating = locating,
                onLocate = { /* 由下方 LaunchedEffect + 权限 launcher 处理 */ locateTrigger += 1 },
                campusLabel = if (campusId == CampusLayers.CAMPUS_XIYUAN) "西苑" else "开元",
                onCycleCampus = {
                    switchCampus(
                        if (campusId == CampusLayers.CAMPUS_XIYUAN) {
                            CampusLayers.CAMPUS_KAIYUAN
                        } else {
                            CampusLayers.CAMPUS_XIYUAN
                        },
                    )
                },
            )
        }

        // ══ 3. 底部浮卡（Home.tsx:852-1069）═════════════════════════════
        Box(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .windowInsetsPadding(WindowInsets.navigationBars)
                // `.home-map-dock { bottom: calc(var(--nav-h) + var(--safe-bottom) + 14px) }`
                // （app.css:3228-3232）—— dock 必须**让开底栏**，否则三枚 POI 胶囊
                // 会和玻璃底栏叠在一起（实测出现过「充电桩 4/10」压在底栏上）。
                // --nav-h=60 + 14 = 74dp（safe 已由上面的 navigationBarsPadding 承担）。
                .padding(bottom = HomeSheetGeometry.DOCK_BOTTOM_INSET_DP.dp)
                // `.home-map-dock.is-hidden { transform: translate3d(0,28px,0); opacity:0 }`
                // （app.css:3241-3245）—— 只下沉 28px 并淡出。
                .graphicsLayer {
                    alpha = HomeSheetGeometry.dockAlpha(sheetProgress)
                    translationY = HomeSheetGeometry.dockTranslationY(sheetProgress)
                },
        ) {
            HomeMapDock(
                selectedPlace = selectedPlace,
                focusHint = "",
                todayClassesAtSelected = selectedTodayClasses.map { c -> HomeClassChip(c.id, c.name) },
                poiExpanded = expandedPoi,
                poisByFilter = mapOf(
                    // ⚠️ 快递/澡堂必须来自 `CampusMapPois.pois(campusId)`（按当前校区取表），
                    // **不能**从 `buildings` 按 category 过滤：GeoJSON 的 buildings 图层里
                    // 没有 express/bath 这些生活 POI，过滤结果恒为空（实测 size=0）。
                    HomePoiFilter.EXPRESS to CampusMapPois.pois(campusId)
                        .filter { it.category == "express" }
                        .map { HomePoi(it.id, it.name, it.desc, it.badge.orEmpty()) },
                    HomePoiFilter.BATH to CampusMapPois.pois(campusId)
                        .filter { it.category == "bath" }
                        .map { HomePoi(it.id, it.name, it.desc, it.badge.orEmpty()) },
                    // ⚠️ 不再写死单条「地图找桩」。
                    // 对照 `Home.tsx:998` 的 `items: chargerPois`：展开后横向列出
                    // **真实校园充电站点**（每个 chip 带站级「空闲/总数」徽标），
                    // 末尾由 HomeMapDock 追加「全部 ›」。
                    HomePoiFilter.CHARGER to chargerPois.mapIndexed { idx, p ->
                        HomePoi(
                            id = p.id,
                            name = p.label,
                            desc = if (p.badge != null) "空闲 ${p.badge}" else "待同步",
                            badge = p.badge.orEmpty(),
                        )
                    },
                ),
                // 胶囊折叠态右侧大数字 = 全局空闲口求和（`Home.tsx:957`；v0.3.4 仅开元显示）
                chargerBadge = chargerTotalFree?.toString(),
                onCloseSelected = { selectedPlace = null },
                onExpandPoi = { expandedPoi = it },
                onCollapsePoi = { expandedPoi = null },
                onSelectPoi = { poi ->
                    // 点 chip → 选中该地点并飞过去（`Home.tsx:1009-1014`）。
                    // 三类 id 都在 `allPlaces` 里：建筑、生活 POI、充电站点。
                    val place = CampusMapPois.find(allPlaces, poi.id)
                    if (place != null) {
                        selectedPlace = CampusMapPois.toHomeMapPlace(place)
                    } else if (poi.id.startsWith("poi-charger-placeholder-")) {
                        // 无数据占位条：没有坐标可飞，退回到「打开充电列表」
                        onOpenChargers()
                    } else {
                        onOpenChargers()
                    }
                },
                // 展开列表末尾的「全部 ›」（`Home.tsx:1026-1031`）
                onOpenChargerList = onOpenChargers,
                onNavigateAmap = {
                    val p = selectedPlace
                    val c = p?.center
                    if (p != null && c != null) {
                        openNavUrl(
                            context,
                            CampusMapPois.amapAppUrl(p.name, c, campusId),
                            CampusMapPois.externalNavUrl(p.name, c, campusId),
                            amapPackage = "com.autonavi.minimap",
                            failToast = "未安装可用地图应用",
                        )
                    }
                },
                onNavigateBaidu = {
                    val p = selectedPlace
                    val c = p?.center
                    if (p != null && c != null) {
                        openNavUrl(
                            context,
                            CampusMapPois.baiduAppUrl(p.name, c, campusId),
                            CampusMapPois.baiduWebNavUrl(p.name, c, campusId),
                            amapPackage = "com.baidu.BaiduMap",
                            failToast = "未安装百度地图或系统地图",
                        )
                    }
                },
                onOpenSchedule = { study() },
                onOpenClassrooms = { name -> onOpenClassrooms(name, campusId) },
                onOpenChargers = onOpenChargers,
                onRequestFullSheet = { sheetOpen = true },
            )
        }

        // ══ 4. 抽屉（Home.tsx:1070-1160）════════════════════════════════
        HomeSheet(
            expanded = sheetOpen,
            onExpand = { sheetOpen = true },
            onCollapse = { sheetOpen = false },
            focus = state.focus,
            exam = state.exam,
            modifier = Modifier
                .fillMaxSize()
                // clipToBounds 必须开：抽屉未展开时整体在屏幕下方，
                // 不裁剪的话它的内容会从底栏缝隙里露出来（实测过）。
                .clipToBounds()
                // `.home-sheet-wrap { transform: translate3d(0,100%,0) }`（app.css:3436）
                // → 关闭态整体下移恰好一屏高度（`inset:0; height:100dvh`，100% 就是整屏）。
                // `.is-open { transform: translate3d(0,0,0) }`（app.css:3443）。
                .graphicsLayer {
                    translationY = HomeSheetGeometry.sheetTranslationY(sheetProgress, size.height)
                },
        ) {
            // 抽屉内可滚动区（`.home-sheet-scroll`，app.css:3452-3458）
            //
            // ⚠️ 结构与 CSS 的一一对应（上一版写错了）：
            //   CSS: `overflow-y:auto` + `padding: ...` —— **padding 在滚动容器自身上，
            //   内容滚动时不会进入 padding 区**。
            //   Compose: 若把 padding 写在 `verticalScroll` 之后（内侧），padding 会跟着内容一起滚，
            //   结果标题会滚进状态栏下面（实测出现过）。
            //   正确做法是拆成两层：
            //     外层 Box：fillMaxSize + 所有 inset/padding（固定不动）
            //     内层 Column：fillMaxSize + verticalScroll（只滚内容）
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .windowInsetsPadding(WindowInsets.statusBars)
                    .navigationBarsPadding()
                    .padding(
                        start = 14.dp,
                        end = 14.dp,
                        top = 6.dp,
                        // padding-bottom: calc(var(--nav-h) + safe + 26)
                        // 参考站 --nav-h=60（含底栏 8px 底距的余量）、safe≈24、26 → 110px。
                        // 本端底栏实际占位 = BottomMargin(8) + Padding(5)*2 + ButtonHeight(48) = 66dp，
                        // 比参考站的 60 多 6dp；safe 已由上面的 navigationBarsPadding() 承担，
                        // 所以这里再留 66 + 26 + 6(补差) = 98dp，取 100dp。
                        bottom = HomeSheetGeometry.SHEET_SCROLL_BOTTOM_DP.dp,
                    ),
            ) {
                // 用 rememberUpdatedState 持有最新回调，避免 nestedScroll 的
                // remember 闭包捕获旧值（sheetOpen 变化后仍读到 true）。
                val collapseSheetState = rememberUpdatedState(newValue = { sheetOpen = false })
                val isSheetOpenState = rememberUpdatedState(sheetOpen)
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        // ⚠️ 这是参考站 `locked='drag'` 分支的 Compose 等价物：
                        // CSS 版在 `Home.tsx:508-515` 判断「向下拖 且 scrollTop <= 1」时才让抽屉
                        // 接管手势，否则交给滚动。Compose 里对应 `nestedScroll`：
                        // 列表已经在顶部时，多余的向下拖动（available.y > 0）转成「收起抽屉」。
                        .nestedScroll(
                            remember {
                                object : NestedScrollConnection {
                                    override fun onPostScroll(
                                        consumed: Offset,
                                        available: Offset,
                                        source: NestedScrollSource,
                                    ): Offset {
                                        // available.y > 0 = 用户还在往下拉，但列表已到顶
                                        if (available.y > 0f && isSheetOpenState.value) {
                                            dragAccum += available.y
                                            if (dragAccum > HomeSheetGeometry.DRAG_CLOSE_THRESHOLD_PX) {
                                                dragAccum = 0f
                                                collapseSheetState.value()
                                            }
                                            return available
                                        }
                                        if (available.y < 0f) dragAccum = 0f
                                        return Offset.Zero
                                    }
                                }
                            }
                        )
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(CCSpace.CardGap),
                ) {
                // 5. 焦点卡 + 标题行（Home.tsx:1092-1236）
                HomeSheetHeaderAndFocus(
                    dayText = state.dayText,
                    dateText = state.dateText,
                    week = state.week,
                    refreshing = state.chargerLoading,
                    focus = state.focus,
                    onRefresh = refresh,
                    onBackToMap = { sheetOpen = false },
                    onOpenSchedule = study,
                )

                // 6. 考试倒计时（Home.tsx:1237-1261）
                state.exam?.let { exam ->
                    HomeExamCard(exam = exam, onClick = study)
                }

                // 7. 通知卡（Home.tsx:1262-1299）
                if (state.unreadCount > 0) {
                    HomeNoticeCard(
                        unreadCount = state.unreadCount,
                        notices = state.notices,
                        onOpenAll = notices,
                        onOpenNotice = { notices() },
                    )
                }

                // 8. 今日课表（Home.tsx:1300-1349）
                HomeTodaySchedule(
                    classes = state.classes,
                    onOpenSchedule = study,
                )

                // 9. 校园服务（Home.tsx:1350-1584）
                HomeServices(
                    powerTab = powerTab,
                    onSelectPowerTab = { powerTab = it },
                    hasDormSupport = true,
                    aircon = state.aircon,
                    dorm = state.dorm,
                    onBindRoom = { study() },
                    onBindDormRoom = { study() },
                    chargerFree = state.chargerFree,
                    chargerTotal = state.chargerTotal,
                    chargerStale = state.chargerStale,
                    chargerLoading = state.chargerLoading,
                    cardBalance = state.cardBalance,
                    cardSyncText = state.cardSyncText,
                    onOpenChargers = onOpenChargers,
                    onOpenCard = { study() },
                    onOpenClassrooms = { onOpenClassrooms(null, campusId) },
                    onOpenGuide = null,
                )
                }   // 内层 Column（滚动内容）
            }       // 外层 Box（固定 inset/padding）
        }
    }

    // 底部浮卡向上拖时给一点触觉反馈（对应 kexiaomiao 的 haptic('light')）
    LaunchedEffect(sheetOpen) {
        if (sheetOpen) scope.launch { /* 触觉反馈接入点 */ }
    }
}

/**
 * 打开导航：先试 App 深链（`androidamap://` / `baidumap://`），失败再退网页链接，
 * 都失败才 Toast（`Home.tsx:420-437` 的 `navigateWithAmapApp` / `navigateWithBaiduApp`）。
 */
private fun openNavUrl(
    context: android.content.Context,
    appUrl: String,
    webUrl: String,
    amapPackage: String,
    failToast: String,
) {
    val app = android.content.Intent(android.content.Intent.ACTION_VIEW, android.net.Uri.parse(appUrl))
        .setPackage(amapPackage)
    val ok = runCatching { context.startActivity(app) }.isSuccess ||
        runCatching {
            context.startActivity(
                android.content.Intent(android.content.Intent.ACTION_VIEW, android.net.Uri.parse(webUrl)),
            )
        }.isSuccess
    if (!ok) android.widget.Toast.makeText(context, failToast, android.widget.Toast.LENGTH_SHORT).show()
}
