package cn.edu.haust.campusassistant.ui.screen.home

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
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
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.changedToDownIgnoreConsumed
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import cn.edu.haust.campusassistant.core.design.theme.LocalHaptics
import cn.edu.haust.campusassistant.core.design.theme.LocalIsDark
import cn.edu.haust.campusassistant.core.design.theme.LocalReducedMotion
import cn.edu.haust.campusassistant.core.design.token.CCColor
import cn.edu.haust.campusassistant.core.design.token.CCDarkColor
import cn.edu.haust.campusassistant.core.design.token.CCMotion
import cn.edu.haust.campusassistant.core.design.token.CCRadius
import cn.edu.haust.campusassistant.core.design.token.CCSpace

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
    state: HomeUiState,
    refresh: () -> Unit,
    study: () -> Unit,
    /**
     * D13：首页两个考试入口（左上考试胶囊 `Home.tsx:915-932` + 考试倒计时卡 `Home.tsx:1440-1462`）
     * 都进入考试页（`App.tsx:2756` 的 `onExam={() => setSub('exam')}`）。
     * null = 不渲染胶囊，考试卡回退到 [study]。
     */
    onOpenExam: (() -> Unit)? = null,
    /** (教学楼名?, 校区 id)。默认忽略两个参数直接进学习页（`Home.tsx:2311` 的 `onOpenClassrooms`） */
    onOpenClassrooms: (String?, String) -> Unit = { _, _ -> study() },
    /** N-02：校园卡 tile 点击进校园卡页（`App.tsx:2737` 的 `onOpenCard`）。null = 回退到 [study]。 */
    onOpenCard: (() -> Unit)? = null,
    /** N-09：首页单条通知点击（先标已读再开详情）。null = 回退到 [notices] 进通知页。 */
    onOpenNotice: ((HomeNotice) -> Unit)? = null,
    notices: () -> Unit,
    /** 抽屉展开状态变化时上报 —— 供外层做其它联动（**不用于隐藏底栏**，见下） */
    onSheetExpandedChange: (Boolean) -> Unit = {},
    /**
     * 选中充电楼栋后「查看插口明细」直达（`Home.tsx:1116-1122` 的 `onOpenChargerDetail`）。
     * 参数是站点跨端主键 `provider|name|areaId`（= 充电页的 `openKey`）。null = 回退到打开列表。
     */
    onOpenChargerDetail: ((String) -> Unit)? = null,
    /**
     * 与充电页共享的实时 WGS-84 位置 `(经度, 纬度)`（`Home.tsx:290-300` 的 props 优先）。
     * 仅在 [onLocateUser] 非空时生效 —— 那时定位状态完全由外层（App）持有。
     */
    sharedUserLocation: Pair<Double, Double>? = null,
    /** 共享「定位中…」状态（同上，随 [onLocateUser] 一起提供） */
    sharedLocating: Boolean = false,
    /** 共享定位成功序号（地图相机「飞到当前位置」的触发计数，`Home.tsx:290` 的 locateSeq） */
    sharedLocateSeq: Int = 0,
    /** 点击定位（首页顶栏圆钮与选中卡「定位测距」都走它）。null = 首页自持定位 */
    onLocateUser: (() -> Unit)? = null,
    /** 打开《河科大生存指北》（`Home.tsx` 的 onOpenGuide；null = 不显示该引导卡） */
    onOpenGuide: (() -> Unit)? = null,
    onFastCodeOpened: () -> Unit = {},
    onRetrySchedule: () -> Unit = refresh,
    /** 焦点卡空闲态「登录教务」按钮（`Home.tsx:1487`） */
    onLogin: () -> Unit = {},
    /** 焦点卡空闲态「正在验证登录状态…」分支的 `props.syncMessage`（默认空串） */
    syncMessage: String = "",
    demoMode: Boolean = false,
    showDemoTip: Boolean = false,
    /**
     * C4：从空闲教室点教室行带来的「定位楼栋」请求（`Home.tsx:381-398` 的 focusRoom）。
     * 消费后自动收起抽屉、切到对应校区、选中该楼栋并飞过去。
     */
    focusRoom: String? = null,
    onConsumeFocus: () -> Unit = {},
    /**
     * 仅 debug 预览页使用：进入首页时直接落到指定交互态（默认 null = 正常首屏）。
     * 生产调用方不传，行为与之前完全一致。
     */
    previewState: HomePreviewState? = null,
    onPowerSettings: ((HomePowerTab) -> Unit)? = null,
    dormRoomLabel: String? = null,
    dormPowerHint: String? = null,
    airconRoomLabel: String? = null,
    airconPowerHint: String? = null,
    onToast: ((String) -> Unit)? = null,
    onDismissDemoTip: () -> Unit = {},
) {
    val context = LocalContext.current
    val scheduleHint = scheduleEmptyMessage(
        state.refreshingSchedule, state.schoolLoggedIn, state.hasSchedule, state.courseError, state.week > 0,
    )
    val dark = LocalIsDark.current
    val reduced = LocalReducedMotion.current
    val haptics = LocalHaptics.current
    val density = LocalDensity.current
    val scope = rememberCoroutineScope()
    val notifyToast: (String) -> Unit = { msg ->
        onToast?.invoke(msg) ?: android.widget.Toast.makeText(context, msg, android.widget.Toast.LENGTH_SHORT).show()
    }

    // ── 校区偏好（全局设置：首页地图、充电列表与统计共用）──────────────────
    // 一律默认西苑；只有用户显式选择开元后才切换，不再按课表/宿舍自动探测。
    val prefsFlow = remember(context) {
        (context.applicationContext as? cn.edu.haust.campusassistant.Campus)?.prefs?.preferences
    }
    val prefs by (prefsFlow ?: remember { kotlinx.coroutines.flow.MutableStateFlow(cn.edu.haust.campusassistant.core.datastore.UserPreferences()) })
        .collectAsState(initial = cn.edu.haust.campusassistant.core.datastore.UserPreferences())
    val savedCampus = prefs.mapCampus.ifBlank { CampusLayers.CAMPUS_XIYUAN }
    var campusId by remember { mutableStateOf(CampusLayers.normalize(savedCampus)) }
    val campusBounds = remember(campusId) { CampusGeoBounds.of(campusId) }

    // ── 地图数据（IO 线程加载，避免首帧卡顿；校区切换时重载）──────────────
    var campus by remember { mutableStateOf<CampusMapData.Campus?>(null) }
    var kaiyuanBuildings by remember { mutableStateOf<List<CampusMapData.Building>>(emptyList()) }
    var xiyuanBuildings by remember { mutableStateOf<List<CampusMapData.Building>>(emptyList()) }
    LaunchedEffect(Unit) {
        withContext(Dispatchers.IO) {
            kaiyuanBuildings = JsonCampusSource.load(context, CampusLayers.CAMPUS_KAIYUAN)?.buildings.orEmpty()
            xiyuanBuildings = JsonCampusSource.load(context, CampusLayers.CAMPUS_XIYUAN)?.buildings.orEmpty()
        }
    }
    LaunchedEffect(campusId) {
        campus = withContext(Dispatchers.IO) { JsonCampusSource.load(context, campusId) }
    }

    // ── 3D 矢量地图的 style（Stage 2 + v0.3.4 双校区）────────────────────
    // MapLibre 需要**原始 GeoJSON**（含 roofs/podiums 与表达式用到的全部属性），
    // 与 2D Canvas 用的强类型 `campus` 是两条出口，读同一份 asset。
    // 在 IO 线程生成 style JSON（开元约 274KB 数据 + 27 个图层），主线程做会掉帧。
    var mapStyleJson by remember { mutableStateOf<String?>(null) }
    var mapLoadFailed by remember { mutableStateOf(false) }
    var roadLabels by remember { mutableStateOf<List<RoadLabelAnchor>>(emptyList()) }
    // 声明在样式生成之前：开元 D3 精细模型要求 GPT 专用调色板，切换视图模式需重建 style。
    // 视图模式跨会话保存（prefs.homeMapMode），首帧后从 DataStore 恢复一次。
    var viewMode by remember { mutableStateOf(HomeMapViewMode.D25) }
    LaunchedEffect(prefs.homeMapMode, prefsFlow) {
        if (prefsFlow != null) {
            viewMode = when (prefs.homeMapMode) {
                "d3" -> HomeMapViewMode.D3
                "d2" -> HomeMapViewMode.D2
                else -> HomeMapViewMode.D25
            }
        }
    }
    LaunchedEffect(dark, campusId, viewMode) {
        val data = withContext(Dispatchers.IO) {
            val source = JsonCampusSource.loadSource(context, campusId) ?: return@withContext null
            val details = CampusMapDetailBuilder.build(campusId, source.rawGeo())
            CampusMapStyle.build(
                dark = dark,
                layers = source.rawLayers(),
                details = details,
                gptPalette = CampusLayers.normalize(campusId) == CampusLayers.CAMPUS_KAIYUAN && viewMode == HomeMapViewMode.D3,
            ) to details.roadLabels
        }
        mapLoadFailed = data == null
        if (data != null) {
            mapStyleJson = data.first
            roadLabels = data.second
        }
    }

    // ── 定位状态（声明在所有使用点之前）─────────────────────────────────
    // 5f20d80（`Home.tsx:293-300`）：App 传入 userLocation/locating/onLocateUser 时，
    // 首页完全复用共享定位（与充电页「定位测距」同一份位置）；否则首页自持 launcher。
    val sharedLocate = onLocateUser != null
    var localLocating by remember { mutableStateOf(false) }
    var localUserLocation by remember { mutableStateOf<Pair<Double, Double>?>(null) }
    var locateSeq by remember { mutableIntStateOf(0) }
    var locateTrigger by remember { mutableIntStateOf(0) }
    val locating = if (sharedLocate) sharedLocating else localLocating
    val userLocation = if (sharedLocate) sharedUserLocation else localUserLocation
    // 地图相机跳转序号：共享时用 App 的计数，否则用本地（定位成功时自增）
    val effectiveLocateSeq = if (sharedLocate) sharedLocateSeq else locateSeq

    // ── 充电桩实时数据（首页底部「充电桩」胶囊要用真实空闲数）──────────────
    // 对应 `Home.tsx:957` 的 `badge: chargers ? String(chargers.free) : undefined`
    // 与 `Home.tsx:998` 的 `items: chargerPois`。
    //
    // 注意 Compose 规则：`collectAsState()` 是 @Composable，不能塞进 `?.` 链里
    // （条件调用会破坏 slot table）。这里先拿到 Flow，再无条件调用；
    // 拿不到 Charging（预览/非 Campus Application）时用一个常量空 Flow。
    val charging = (context.applicationContext as? cn.edu.haust.campusassistant.Campus)?.charge
    val chargeFlow = remember(charging) {
        charging?.feed ?: kotlinx.coroutines.flow.MutableStateFlow(cn.edu.haust.campusassistant.Feed())
    }
    val chargeFeed by chargeFlow.collectAsState()
    val chargeSites = chargeFeed.sites
    val buildings = remember(campus) { campus?.buildings.orEmpty() }
    val resolvedKaiyuanBuildings = remember(kaiyuanBuildings, buildings, campusId) {
        kaiyuanBuildings.ifEmpty {
            if (CampusLayers.normalize(campusId) == CampusLayers.CAMPUS_KAIYUAN) buildings else emptyList()
        }
    }
    val resolvedXiyuanBuildings = remember(xiyuanBuildings, buildings, campusId) {
        xiyuanBuildings.ifEmpty {
            if (CampusLayers.normalize(campusId) == CampusLayers.CAMPUS_XIYUAN) buildings else emptyList()
        }
    }
    val chargerPois = remember(chargeSites, buildings, campusId, userLocation) {
        // 5f20d80（`Home.tsx:410-423`）：有用户位置时按「非 0 空闲 → 近似点最后 → 距离」排序
        ChargerPoiBuilder.build(chargeSites, buildings, campusId, userLocation)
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

    // ── 两态与实时指尖跟随拖拽 ────────────────────────────────────────────
    var sheetOpen by remember { mutableStateOf(previewState?.sheetOpen ?: false) }
    LaunchedEffect(sheetOpen) { onSheetExpandedChange(sheetOpen) }
    var containerHeightPx by remember { mutableFloatStateOf(0f) }
    val sheetY = remember { Animatable(0f) }
    var sheetLaidOut by remember { mutableStateOf(false) }
    var isSheetDragging by remember { mutableStateOf(false) }

    LaunchedEffect(sheetOpen, containerHeightPx, isSheetDragging, reduced) {
        if (isSheetDragging || containerHeightPx <= 1f) return@LaunchedEffect
        val target = if (sheetOpen) 0f else containerHeightPx
        if (!sheetLaidOut) {
            sheetY.snapTo(target)
            sheetLaidOut = true
            return@LaunchedEffect
        }
        val animMs = CCMotion.duration(HomeSheetGeometry.SHEET_ANIM_MS, reduced)
        if (animMs <= 0) sheetY.snapTo(target)
        else sheetY.animateTo(target, tween(durationMillis = animMs, easing = CCMotion.SpringEasing))
    }
    val sheetProgress = if (sheetLaidOut && containerHeightPx > 1f) {
        (1f - sheetY.value / containerHeightPx).coerceIn(0f, 1f)
    } else if (sheetOpen) 1f else 0f

    // ── 地图交互态 ──────────────────────────────────────────────────────
    var resetSeq by remember { mutableIntStateOf(0) }
    var searchOpen by remember { mutableStateOf(false) }
    var mapQuery by remember { mutableStateOf("") }
    var selectedPlace by remember { mutableStateOf<HomeMapPlace?>(null) }
    var expandedPoi by remember { mutableStateOf(previewState?.expandedPoi) }
    // dock 胶囊展开态跨会话保存（prefs.homeDockPoi）：先恢复一次，之后随变化写回。
    var dockRestored by remember { mutableStateOf(false) }
    LaunchedEffect(prefs.homeDockPoi, prefsFlow) {
        if (prefsFlow != null && !dockRestored) {
            if (previewState == null) {
                expandedPoi = when (prefs.homeDockPoi) {
                    "express" -> HomePoiFilter.EXPRESS
                    "bath" -> HomePoiFilter.BATH
                    "charger" -> HomePoiFilter.CHARGER
                    else -> null
                }
            }
            dockRestored = true
        }
    }
    LaunchedEffect(expandedPoi, dockRestored, prefsFlow) {
        if (prefsFlow != null && dockRestored && previewState == null) {
            val wire = when (expandedPoi) {
                HomePoiFilter.EXPRESS -> "express"
                HomePoiFilter.BATH -> "bath"
                HomePoiFilter.CHARGER -> "charger"
                null -> ""
            }
            (context.applicationContext as? cn.edu.haust.campusassistant.Campus)?.prefs?.setHomeDockPoi(wire)
        }
    }
    /** MAP-01：课程胶囊点选楼栋后显示在选中卡上的焦点提示（`Home.tsx:514`）。 */
    var focusHint by remember { mutableStateOf("") }
    var powerTab by remember { mutableStateOf(state.powerTab) }
    var powerTabPicked by remember { mutableStateOf(false) }
    LaunchedEffect(prefs.powerTab, prefsFlow, dormRoomLabel, airconRoomLabel) {
        if (prefsFlow != null) {
            val onlyDormIsBound = dormRoomLabel != null && airconRoomLabel == null
            powerTab = if (prefs.powerTab == "dorm" || (onlyDormIsBound && !powerTabPicked)) {
                HomePowerTab.DORM
            } else HomePowerTab.AIRCON
        }
    }
    // 在「我的」里改默认校区后回到首页时同步，并清掉旧校区的选中/筛选/搜索。
    LaunchedEffect(savedCampus) {
        val target = CampusLayers.normalize(savedCampus)
        if (target != campusId) {
            campusId = target
            selectedPlace = null
            expandedPoi = null
            focusHint = ""
            searchOpen = false
            mapQuery = ""
            if (!sharedLocate) localUserLocation = null
        }
    }
    // v0.3.5：取件快码弹窗（`Home.tsx:307` 的 fastCodeOpen）
    var fastCodeOpen by remember { mutableStateOf(previewState?.fastCodeOpen ?: false) }

    fun openSheet() {
        val changed = !sheetOpen
        expandedPoi = null
        searchOpen = false
        mapQuery = ""
        if (changed) {
            haptics.light()
            sheetOpen = true
        }
    }

    fun closeSheet() {
        if (sheetOpen) {
            haptics.light()
            sheetOpen = false
        }
    }

    // ── 埋点（`Home.tsx:370` / `:471`）──────────────────────────────────
    // Home 只在「用户动作」处上报：切校区、展开充电桩 dock、点开某类 POI。
    // 不在这里上报 page_view —— 首页常驻，每次重组都会重复计数。
    val trackApp = (context.applicationContext as? cn.edu.haust.campusassistant.Campus)?.chargeTrack
    fun trackCharge(name: String, props: Map<String, Any?> = emptyMap(), page: String = "app/map") {
        trackApp?.track(
            name,
            cn.edu.haust.campusassistant.core.common.ChargeTrack.Opts(
                page = page,
                campus = campusId,
                props = props.ifEmpty { null },
            ),
        )
    }

    // ── 定位状态已在上面声明（chargerPois 需要 userLocation 排序）────────────

    // ── 校区切换（`Home.tsx:317-332` 的 `switchCampus`）────────────────────
    // 切校区时清掉选中 / 筛选 / 搜索 / 定位，并把选择写回 DataStore（手动固定）。
    fun switchCampus(next: String, savePref: Boolean = true) {
        val target = CampusLayers.normalize(next)
        if (target == campusId) return
        val from = campusId
        campusId = target
        selectedPlace = null
        expandedPoi = null
        focusHint = ""
        searchOpen = false
        mapQuery = ""
        if (!sharedLocate) localUserLocation = null
        if (savePref) {
            scope.launch {
                (context.applicationContext as? cn.edu.haust.campusassistant.Campus)?.prefs?.setMapCampus(target)
            }
            // `Home.tsx:370` 的 campus_switch 埋点
            trackCharge("campus_switch", mapOf("from" to from, "to" to target))
        }
    }

    // ── MAP-01：课程胶囊点选楼栋（`Home.tsx:502-518` 的 `focusClassOnMap`）────
    // 命中：必要时切校区（不写偏好、不清搜索词）→ 清筛选 → 选中楼栋 → 写 focusHint；
    // 未命中：回退打开课表（`props.onOpenSchedule()`）。
    fun focusClassOnMap() {
        val focus = state.focus ?: return
        val primary = focus.sessions.firstOrNull()
        val roomText = primary?.room?.ifBlank { primary.name }.orEmpty()
        val matched = CampusMapPois.matchRoomToCampusBuilding(
            roomText = roomText,
            preferredCampus = campusId,
            kaiyuanBuildings = resolvedKaiyuanBuildings,
            xiyuanBuildings = resolvedXiyuanBuildings,
        )
        if (matched == null) {
            study()
            return
        }
        if (matched.campusId != CampusLayers.normalize(campusId)) {
            campusId = matched.campusId
        }
        expandedPoi = null
        selectedPlace = CampusMapPois.toHomeMapPlace(matched.place)
        focusHint = focusHintText(focus, primary)
    }

    // ── 仅 debug 预览：进入即落到目标交互态（默认 previewState=null 不生效）──
    var previewApplied by remember { mutableStateOf(false) }
    LaunchedEffect(previewState, buildings, campus) {
        val p = previewState ?: return@LaunchedEffect
        if (previewApplied) return@LaunchedEffect
        if (campus == null) return@LaunchedEffect
        if (p.focusClass) {
            focusClassOnMap()
        } else if (!p.selectedPlaceId.isNullOrBlank()) {
            val place = CampusMapPois.find(allPlaces, p.selectedPlaceId)
            if (place != null) selectedPlace = CampusMapPois.toHomeMapPlace(place)
        }
        previewApplied = true
    }

    // ── C4：消费「定位楼栋」请求（`Home.tsx:381-398` 的 focusRoom 副作用）─────
    // 从空闲教室点教室行回来后：识别校区 → 必要时切校区 → 选中匹配楼栋 → 收起抽屉。
    LaunchedEffect(focusRoom, campusId, resolvedKaiyuanBuildings, resolvedXiyuanBuildings) {
        val room = focusRoom ?: return@LaunchedEffect
        if (resolvedKaiyuanBuildings.isEmpty() && resolvedXiyuanBuildings.isEmpty()) return@LaunchedEffect
        val matched = CampusMapPois.matchRoomToCampusBuilding(
            roomText = room,
            preferredCampus = campusId,
            kaiyuanBuildings = resolvedKaiyuanBuildings,
            xiyuanBuildings = resolvedXiyuanBuildings,
        )
        if (matched != null) {
            if (matched.campusId != CampusLayers.normalize(campusId)) {
                switchCampus(matched.campusId, savePref = false)
            }
            selectedPlace = CampusMapPois.toHomeMapPlace(matched.place)
            focusHint = "已定位到 " + matched.place.name
            expandedPoi = null
            searchOpen = false
            mapQuery = ""
            sheetOpen = false
        } else {
            focusHint = "未匹配到「$room」，请在地图中搜索"
            notifyToast(focusHint)
        }
        onConsumeFocus()
    }

    // 地图只在「用户位置落在当前校区内」时显示定位点（`Home.tsx:300-303` 的 mapUserLocation）
    val mapUserLocation = remember(userLocation, campusId) {
        if (userLocation != null && CampusMapPois.isCoordInCampus(userLocation, campusId)) userLocation else null
    }
    var lastHandledLocateSeq by remember { mutableIntStateOf(0) }
    LaunchedEffect(effectiveLocateSeq, userLocation) {
        if (effectiveLocateSeq <= lastHandledLocateSeq) return@LaunchedEffect
        lastHandledLocateSeq = effectiveLocateSeq
        val coord = userLocation ?: return@LaunchedEffect
        val target = CampusMapPois.detectCampusAtLocation(coord)
        if (target == null) {
            resetSeq += 1
        } else if (target != campusId) {
            switchCampus(target, savePref = false)
        }
    }
    // 定位权限申请：与 `MapScreen` 同款 `RequestMultiplePermissions`（`MapFavoritesScreens.kt:160-189`）
    val locator = androidx.activity.compose.rememberLauncherForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts.RequestMultiplePermissions(),
    ) { result ->
        if (result.values.none { it }) {
            localLocating = false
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
                    localLocating = false
                    if (loc != null) {
                        val lng = loc.longitude
                        val lat = loc.latitude
                        // 5f20d80（`Home.tsx:534-570`）：落在哪个校区就自动切到哪个校区；
                        // 两个校区都不在才回退视角（不再写死开元边界）。
                        val coord = lng to lat
                        val inCampus = CampusMapPois.detectCampusAtLocation(coord)
                        if (inCampus != null) {
                            if (inCampus != campusId) switchCampus(inCampus, savePref = false)
                            localUserLocation = coord
                            locateSeq += 1
                            charging?.locate(lat, lng)
                        } else {
                            localUserLocation = null
                            resetSeq += 1
                        }
                    } else {
                        resetSeq += 1
                    }
                }
            }.onFailure { localLocating = false }
        }
    }
    LaunchedEffect(locateTrigger) {
        if (locateTrigger == 0) return@LaunchedEffect
        localLocating = true
        locator.launch(
            arrayOf(
                "android.permission.ACCESS_COARSE_LOCATION",
                "android.permission.ACCESS_FINE_LOCATION",
            ),
        )
    }
    /** 顶栏圆钮 / 选中卡「定位测距」统一入口（`Home.tsx:534` 的 locateUserOnMap）。 */
    fun locate() {
        if (onLocateUser != null) onLocateUser() else locateTrigger += 1
    }
    BackHandler(enabled = searchOpen || selectedPlace != null || expandedPoi != null || sheetOpen) {
        when {
            searchOpen -> {
                searchOpen = false
                mapQuery = ""
            }
            selectedPlace != null -> {
                selectedPlace = null
                focusHint = ""
            }
            expandedPoi != null -> expandedPoi = null
            sheetOpen -> closeSheet()
        }
    }
    val captureMapTouches = sheetOpen || isSheetDragging || sheetProgress > 0.01f
    val openSheetGestures = Modifier.pointerInput(expandedPoi, sheetOpen, containerHeightPx, density.density) {
        if (sheetOpen || expandedPoi != null || containerHeightPx < 2f) return@pointerInput
        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
            val velocity = VelocityTracker()
            velocity.addPosition(down.uptimeMillis, Offset.Zero)
            val height = containerHeightPx
            var captured = false
            var y = height
            try {
                while (true) {
                    val event = awaitPointerEvent(PointerEventPass.Initial)
                    val change = event.changes.firstOrNull { it.id == down.id } ?: break
                    if (change.isConsumed || event.changes.count { it.pressed } > 1) break
                    val displacement = change.position - down.position
                    if (!change.pressed) {
                        if (captured) {
                            change.consume()
                            val vy = velocity.calculateVelocity().y
                            if (HomeSheetGeometry.snapDecision(y, vy, height, density.density, wasOpen = false)) openSheet()
                        }
                        break
                    }
                    if (!captured) {
                        if (displacement.getDistance() < viewConfiguration.touchSlop) continue
                        if (!HomeSheetGeometry.startsOpening(displacement.x, displacement.y)) break
                        captured = true
                        isSheetDragging = true
                    }
                    change.consume()
                    y = (height + displacement.y).coerceIn(0f, height)
                    val aim = y
                    velocity.addPosition(change.uptimeMillis, Offset(0f, displacement.y))
                    scope.launch { sheetY.snapTo(aim) }
                }
            } finally {
                if (captured) isSheetDragging = false
            }
        }
    }

    // 从课表定位教室（`focusRoom`）：跨校区自动切换。
    // 当前 App 的课表页尚未向首页回传 focusRoom，这里保留统一入口：
    // 选中某栋楼时用 `matchRoomToCampusBuilding` 的同一套口径算「今日在这栋楼的课」。
    val selectedTodayClasses = remember(
        selectedPlace,
        state.classes,
        campusId,
        resolvedKaiyuanBuildings,
        resolvedXiyuanBuildings,
    ) {
        val sel = selectedPlace ?: return@remember emptyList()
        // MAP-07 / Home.tsx:458-463：c.room 为空时回退 c.name；只按匹配楼栋 id 判断
        state.classes.filter { c ->
            CampusMapPois.matchRoomToCampusBuilding(
                roomText = c.room.ifBlank { c.name },
                preferredCampus = campusId,
                kaiyuanBuildings = resolvedKaiyuanBuildings,
                xiyuanBuildings = resolvedXiyuanBuildings,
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
            .onSizeChanged { sz ->
                containerHeightPx = sz.height.toFloat()
            }
            .then(
                if (showDemoTip) {
                    Modifier.pointerInput(showDemoTip) {
                        awaitPointerEventScope {
                            while (true) {
                                val ev = awaitPointerEvent(PointerEventPass.Initial)
                                if (ev.changes.any { it.changedToDownIgnoreConsumed() }) {
                                    onDismissDemoTip()
                                    break
                                }
                            }
                        }
                    }
                } else Modifier,
            ),
    ) {
        // ══ 1. 地图背景层（Home.tsx:631-659）═══════════════════════════
        if (mapStyleJson != null && !mapLoadFailed) {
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
                userLocation = mapUserLocation,
                locateSeq = effectiveLocateSeq,
                paused = captureMapTouches,
                campusId = campusId,
                bounds = campusBounds,
                roadLabels = roadLabels,
                allPlaces = allPlaces,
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
                    haptics.light()
                    focusHint = ""
                    searchOpen = false
                    mapQuery = ""
                },
                onTapEmpty = {
                    if (selectedPlace != null) selectedPlace = null
                    if (expandedPoi != null) expandedPoi = null
                    if (focusHint.isNotEmpty()) focusHint = ""
                    if (searchOpen) {
                        searchOpen = false
                        mapQuery = ""
                    }
                },
            )
        } else if (mapLoadFailed) {
            CampusMapView(
                campus = campus,
                selectedId = selectedPlace?.id,
                viewMode = viewMode,
                dark = dark,
                onSelect = { b ->
                    selectedPlace = CampusMapPois.find(allPlaces, b.id)?.let(CampusMapPois::toHomeMapPlace)
                        ?: HomeMapPlace(
                            id = b.id,
                            name = b.name,
                            category = HomeMapAdapter.categoryOf(b.category),
                            desc = b.desc,
                            badge = b.badge.orEmpty().ifBlank { CampusMapData.categoryLabel(b.category) },
                            center = b.center,
                            categoryLabel = CampusMapData.categoryLabel(b.category),
                        )
                    haptics.light()
                    focusHint = ""
                    searchOpen = false
                    mapQuery = ""
                },
                onTapEmpty = {
                    if (selectedPlace != null) selectedPlace = null
                    if (expandedPoi != null) expandedPoi = null
                    if (focusHint.isNotEmpty()) focusHint = ""
                    if (searchOpen) {
                        searchOpen = false
                        mapQuery = ""
                    }
                },
                modifier = Modifier.fillMaxSize(),
                resetSeq = resetSeq,
                user = mapUserLocation,
            )
        } else {
            val loadingCampus = if (campusId == CampusLayers.CAMPUS_XIYUAN) "西苑" else "开元"
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(if (dark) CCDarkColor.Ground else CCColor.Ground),
                contentAlignment = Alignment.Center,
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(24.dp),
                        strokeWidth = 2.5.dp,
                        color = if (dark) CCDarkColor.Iris else CCColor.Iris,
                    )
                    Text(
                        text = "正在加载${loadingCampus}校区离线地图…",
                        color = if (dark) CCDarkColor.Grey else CCColor.Grey,
                        fontSize = 13.sp,
                    )
                }
            }
        }

        // ══ 2. 顶部悬浮栏（Home.tsx:660-851）════════════════════════════
        Box(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .windowInsetsPadding(WindowInsets.statusBars)
                .graphicsLayer {
                    alpha = HomeSheetGeometry.topBarAlphaLive(sheetProgress)
                    translationY = HomeSheetGeometry.topBarTranslationPx(sheetProgress, density.density)
                },
        ) {
            HomeTopBar(
                dayText = state.dayText,
                dateText = state.dateText,
                week = state.week,
                focus = state.focus,
                unreadCount = state.unreadCount,
                mapQuery = mapQuery,
                searchOpen = searchOpen,
                searchResults = searchResults,
                onResetCamera = {
                    // `resetMapCamera`（`Home.tsx:389-396`）：清选中、筛选、POI 展开，再复位相机
                    selectedPlace = null
                    expandedPoi = null
                    focusHint = ""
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
                    focusHint = ""
                    searchOpen = false
                    mapQuery = ""
                },
                onFocusClass = { focusClassOnMap() },
                onOpenNotices = notices,
                exam = state.exam,
                onOpenExam = onOpenExam,
                // 参考站 `Home.tsx:821-847` 右上角工具列三颗圆钮
                refreshing = chargeFeed.busy || state.refreshingSchedule,
                onRefresh = refresh,
                viewModeLabel = viewMode.label,
                onCycleViewMode = {
                    // `cycleViewMode`：2.5D → 3D → 2D → 2.5D（`Home.tsx:383-388`），跨会话保存
                    val next = when (viewMode) {
                        HomeMapViewMode.D25 -> HomeMapViewMode.D3
                        HomeMapViewMode.D3 -> HomeMapViewMode.D2
                        HomeMapViewMode.D2 -> HomeMapViewMode.D25
                    }
                    viewMode = next
                    scope.launch {
                        (context.applicationContext as? cn.edu.haust.campusassistant.Campus)?.prefs?.setHomeMapMode(
                            when (next) {
                                HomeMapViewMode.D3 -> "d3"
                                HomeMapViewMode.D2 -> "d2"
                                HomeMapViewMode.D25 -> "d25"
                            },
                        )
                    }
                },
                locating = locating,
                onLocate = { locate() },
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
                .graphicsLayer {
                    alpha = HomeSheetGeometry.dockAlpha(sheetProgress)
                    translationY = HomeSheetGeometry.dockTranslationPx(sheetProgress, density.density)
                },
        ) {
            HomeMapDock(
                selectedPlace = selectedPlace,
                focusHint = focusHint,
                // MAP-07：课程 chip 文案「第 start–end 节 · name（room）」
                todayClassesAtSelected = selectedTodayClasses.map { c -> HomeClassChip(c.id, c.classChipText) },
                poiExpanded = expandedPoi,
                poisByFilter = mapOf(
                    // ⚠️ 快递/澡堂必须来自 `CampusMapPois.pois(campusId)`（按当前校区取表），
                    // **不能**从 `buildings` 按 category 过滤：GeoJSON 的 buildings 图层里
                    // 没有 express/bath 这些生活 POI，过滤结果恒为空（实测 size=0）。
                    HomePoiFilter.EXPRESS to CampusMapPois.pois(campusId)
                        .filter { it.category == "express" }
                        .map { HomePoi(it.id, it.name, it.desc, it.badge.orEmpty(), it.center) },
                    HomePoiFilter.BATH to CampusMapPois.pois(campusId)
                        .filter { it.category == "bath" }
                        .map { HomePoi(it.id, it.name, it.desc, it.badge.orEmpty(), it.center) },
                    // ⚠️ 不再写死单条「地图找桩」。
                    // 对照 `Home.tsx:998` 的 `items: chargerPois`：展开后横向列出
                    // **真实校园充电站点**（每个 chip 带站级「空闲/总数」徽标），
                    // 末尾由 HomeMapDock 追加「全部 ›」。
                    HomePoiFilter.CHARGER to chargerPois.mapIndexed { idx, p ->
                        HomePoi(
                            id = p.id,
                            // MAP-09：带「充电桩」后缀，chip 渲染时再裁剪（`Home.tsx:214/1214`）
                            name = p.mapName.ifBlank { p.label },
                            desc = p.desc,
                            badge = p.badge.orEmpty(),
                            center = p.center,
                            approximate = p.approximate,
                            chargerKey = p.chargerKey,
                        )
                    },
                ),
                // 胶囊折叠态右侧大数字 = 全局空闲口求和（`Home.tsx:957`；v0.3.4 仅开元显示）
                chargerBadge = chargerTotalFree?.toString(),
                userLocation = userLocation,
                locating = locating,
                onLocateUser = { locate() },
                onCloseSelected = { selectedPlace = null; focusHint = "" },
                onExpandPoi = { filter ->
                    expandedPoi = filter
                    focusHint = ""
                    // 5f20d80（`Home.tsx:471-480`）：展开充电桩 dock 时记 page_view + map_view
                    if (filter == HomePoiFilter.CHARGER) {
                        trackCharge("page_view")
                        trackCharge("map_view", mapOf("entry" to "charger_dock"))
                    }
                },
                onCollapsePoi = { expandedPoi = null },
                onSelectPoi = { poi ->
                    // 点 chip → 选中该地点并飞过去（`Home.tsx:1009-1014`）。
                    // 三类 id 都在 `allPlaces` 里：建筑、生活 POI、充电站点。
                    val place = CampusMapPois.find(allPlaces, poi.id)
                    focusHint = ""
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
                // 选中充电桩卡「查看插口明细」带 chargerKey 直达站点详情（5f20d80）
                onOpenChargerDetail = onOpenChargerDetail,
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
                            onToast = notifyToast,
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
                            onToast = notifyToast,
                        )
                    }
                },
                onOpenSchedule = { study() },
                onOpenClassrooms = { name -> onOpenClassrooms(name, campusId) },
                onOpenClassroomsCapsule = { onOpenClassrooms(null, campusId) },
                onOpenFastCode = { fastCodeOpen = true },
                onOpenChargers = onOpenChargers,
                onRequestFullSheet = { openSheet() },
                openSheetGestures = openSheetGestures,
            )
        }

        if (captureMapTouches) {
            Box(Modifier.matchParentSize().pointerInput(Unit) {
                awaitPointerEventScope {
                    while (true) awaitPointerEvent(PointerEventPass.Initial).changes.forEach { it.consume() }
                }
            })
        }

        // ══ 4. 抽屉（Home.tsx:1070-1160）════════════════════════════════
        val swrRefreshing = (state.refreshingSchedule || state.chargerLoading) && state.hasSchedule
        HomeSheet(
            expanded = sheetOpen,
            onExpand = { openSheet() },
            onCollapse = { closeSheet() },
            focus = state.focus,
            exam = state.exam,
            swrActive = swrRefreshing,
            onHandleDragStart = { isSheetDragging = true },
            onHandleDragDelta = { dy ->
                val vh = containerHeightPx.coerceAtLeast(1f)
                val next = (sheetY.value + dy).coerceIn(0f, vh)
                scope.launch { sheetY.snapTo(next) }
            },
            onHandleDragEnd = { vy ->
                val vh = containerHeightPx.coerceAtLeast(1f)
                val stayOpen = HomeSheetGeometry.snapDecision(
                    currentY = sheetY.value,
                    velocityPxPerSec = vy,
                    viewportHeightPx = vh,
                    density = density.density,
                    wasOpen = true,
                )
                isSheetDragging = false
                if (!stayOpen) {
                    closeSheet()
                } else {
                    scope.launch {
                        val animMs = CCMotion.duration(HomeSheetGeometry.SHEET_ANIM_MS, reduced)
                        if (animMs <= 0) sheetY.snapTo(0f)
                        else sheetY.animateTo(0f, tween(animMs, easing = CCMotion.SpringEasing))
                    }
                }
            },
            onHandleDragCancel = { isSheetDragging = false },
            modifier = Modifier
                .fillMaxSize()
                .clipToBounds()
                .graphicsLayer {
                    translationY = if (sheetLaidOut) {
                        sheetY.value
                    } else if (sheetOpen) 0f else size.height
                },
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 14.dp).padding(top = 2.dp),
            ) {
                val closeSheetState = rememberUpdatedState(newValue = { closeSheet() })
                val isSheetOpenState = rememberUpdatedState(sheetOpen)
                val vhState = rememberUpdatedState(containerHeightPx)
                val scrollState = rememberScrollState()
                var startedAtTop by remember { mutableStateOf(false) }
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .pointerInput(scrollState) {
                            awaitEachGesture {
                                val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                                startedAtTop = scrollState.value <= 1
                                while (true) {
                                    val event = awaitPointerEvent(PointerEventPass.Final)
                                    val change = event.changes.firstOrNull { it.id == down.id } ?: break
                                    if (!change.pressed) break
                                    val movement = change.position - down.position
                                    val horizontal = kotlin.math.abs(movement.x)
                                    if (!change.isConsumed && horizontal > viewConfiguration.touchSlop &&
                                        horizontal > kotlin.math.abs(movement.y)
                                    ) {
                                        change.consume()
                                    }
                                }
                            }
                        }
                        .nestedScroll(
                            remember {
                                object : NestedScrollConnection {
                                    override fun onPreScroll(
                                        available: Offset,
                                        source: NestedScrollSource,
                                    ): Offset {
                                        if (isSheetDragging && available.y != 0f) {
                                            val vh = vhState.value.coerceAtLeast(1f)
                                            val cur = sheetY.value
                                            val next = (cur + available.y).coerceIn(0f, vh)
                                            val dyConsumed = next - cur
                                            scope.launch { sheetY.snapTo(next) }
                                            if (next <= 0f && available.y < 0f) {
                                                isSheetDragging = false
                                            }
                                            return Offset(0f, dyConsumed)
                                        }
                                        return Offset.Zero
                                    }

                                    override fun onPostScroll(
                                        consumed: Offset,
                                        available: Offset,
                                        source: NestedScrollSource,
                                    ): Offset {
                                        if (source == NestedScrollSource.UserInput &&
                                            available.y > 0f &&
                                            startedAtTop &&
                                            isSheetOpenState.value
                                        ) {
                                            isSheetDragging = true
                                            val vh = vhState.value.coerceAtLeast(1f)
                                            val cur = sheetY.value
                                            val next = (cur + available.y).coerceIn(0f, vh)
                                            scope.launch { sheetY.snapTo(next) }
                                            return available
                                        }
                                        return Offset.Zero
                                    }

                                    override suspend fun onPreFling(available: Velocity): Velocity {
                                        if (!isSheetDragging) return Velocity.Zero
                                        val vh = vhState.value.coerceAtLeast(1f)
                                        val stayOpen = HomeSheetGeometry.snapDecision(
                                            currentY = sheetY.value,
                                            velocityPxPerSec = available.y,
                                            viewportHeightPx = vh,
                                            density = density.density,
                                            wasOpen = true,
                                        )
                                        isSheetDragging = false
                                        if (!stayOpen) {
                                            closeSheetState.value()
                                        } else {
                                            scope.launch {
                                                val animMs = CCMotion.duration(HomeSheetGeometry.SHEET_ANIM_MS, reduced)
                                                if (animMs <= 0) sheetY.snapTo(0f)
                                                else sheetY.animateTo(0f, tween(animMs, easing = CCMotion.SpringEasing))
                                            }
                                        }
                                        return available
                                    }
                                }
                            },
                        )
                        .verticalScroll(scrollState)
                        .navigationBarsPadding()
                        .padding(bottom = HomeSheetGeometry.SHEET_SCROLL_BOTTOM_DP.dp),
                    verticalArrangement = Arrangement.spacedBy(CCSpace.CardGap),
                ) {
                // App.tsx:2701-2702：未登录且所有数据为空时的首次加载骨架；此时不渲染下面的卡片。
                val homeSkeleton = homeInitialSkeleton(
                    demoMode = demoMode,
                    syncMessage = syncMessage,
                    refreshing = state.chargerLoading || state.refreshingSchedule,
                    loggedIn = state.schoolLoggedIn,
                    hasTable = state.hasSchedule,
                    noticesEmpty = state.notices.isEmpty(),
                    chargersEmpty = state.chargerFree == null && state.chargerTotal == null,
                    cardMissing = state.cardBalance == null,
                    airconMissing = state.aircon == null,
                )
                // 5. 焦点卡 + 标题行（Home.tsx:1092-1236）
                HomeSheetHeaderAndFocus(
                    dayText = state.dayText,
                    dateText = state.dateText,
                    week = state.week,
                    refreshing = state.chargerLoading || state.refreshingSchedule,
                    refreshingSchedule = state.refreshingSchedule,
                    focus = state.focus,
                    onRefresh = refresh,
                    onRetrySchedule = onRetrySchedule,
                    onBackToMap = { closeSheet() },
                    onOpenSchedule = study,
                    loggedIn = state.schoolLoggedIn,
                    hasTable = state.hasSchedule,
                    hasOfficialWeek = state.week > 0,
                    courseError = state.courseError,
                    groupCount = state.classes.size,
                    syncMessage = syncMessage,
                    onLogin = onLogin,
                    initialSkeleton = homeSkeleton,
                    beforeFocus = if (demoMode) {
                        { HomeDemoBanner(showDemoTip, onLogin) }
                    } else null,
                )

                if (!homeSkeleton) {
                // 6. 考试倒计时（Home.tsx:1237-1261）
                state.exam?.let { exam ->
                    HomeExamCard(exam = exam, onClick = onOpenExam ?: study)
                }

                // 7. 通知卡（Home.tsx:1262-1299）—— N-10：始终渲染（无未读时显示「已全部已读」）
                HomeNoticeCard(
                    unreadCount = state.unreadCount,
                    notices = state.notices,
                    onOpenAll = notices,
                    onOpenNotice = { notice -> onOpenNotice?.invoke(notice) ?: notices() },
                )

                // 8. 今日课表（Home.tsx:1300-1349）
                HomeTodaySchedule(
                    classes = state.classes,
                    onOpenSchedule = study,
                    emptyMessage = scheduleHint,
                )

                // 9. 校园服务（Home.tsx:1350-1584）
                HomeServices(
                    powerTab = powerTab,
                    onSelectPowerTab = { next ->
                        powerTabPicked = true
                        powerTab = next
                        scope.launch {
                            (context.applicationContext as? cn.edu.haust.campusassistant.Campus)?.prefs
                                ?.setPowerTab(if (next == HomePowerTab.DORM) "dorm" else "aircon")
                        }
                    },
                    hasDormSupport = true,
                    aircon = state.aircon,
                    dorm = state.dorm,
                    onBindRoom = { onPowerSettings?.invoke(HomePowerTab.AIRCON) },
                    onBindDormRoom = { onPowerSettings?.invoke(HomePowerTab.DORM) },
                    dormRoomLabel = dormRoomLabel,
                    dormPowerHint = dormPowerHint,
                    airconRoomLabel = airconRoomLabel,
                    airconPowerHint = airconPowerHint,
                    chargerFree = state.chargerFree,
                    chargerTotal = state.chargerTotal,
                    chargerStale = state.chargerStale,
                    chargerLocalCache = state.chargerLocalCache,
                    chargerLoading = state.chargerLoading,
                    cardBalance = state.cardBalance,
                    cardSyncText = state.cardSyncText,
                    onOpenChargers = onOpenChargers,
                    onOpenCard = onOpenCard ?: { study() },
                    onOpenClassrooms = { onOpenClassrooms(null, campusId) },
                    onOpenGuide = onOpenGuide,
                )
                }
                }   // 内层 Column（滚动内容）
            }       // 外层 Box（固定 inset/padding）
        }
    }

    // v0.3.5：取件快码弹窗（`Home.tsx:1867-1872`）
    val openExternal: ((String) -> Boolean)? = remember(context) {
        { url -> cn.edu.haust.campusassistant.util.ExternalLinks.open(context, url) }
    }
    FastCodeModal(
        open = fastCodeOpen,
        onClose = { fastCodeOpen = false },
        onOpenExternal = openExternal,
        onTrack = { onFastCodeOpened() },
        onToast = notifyToast,
    )
}

/**
 * MAP-01：课程胶囊点选楼栋后选中卡上的焦点提示（`Home.tsx:502-518`）：
 * `正在上课 · 课程名（教室）` / `下一节 08:00 · 课程名（教室）`；
 * 教室为空显示「教室待定」。
 */
internal fun focusHintText(focus: HomeFocus, session: HomeSession?): String = buildString {
    append(if (focus.phase == HomeFocusPhase.CURRENT) "正在上课" else "下一节 ${focus.start}")
    append(" · ")
    append(session?.name.orEmpty())
    append("（")
    append(session?.room?.ifBlank { "教室待定" } ?: "教室待定")
    append("）")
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
    onToast: (String) -> Unit = { msg ->
        android.widget.Toast.makeText(context, msg, android.widget.Toast.LENGTH_SHORT).show()
    },
) {
    val app = android.content.Intent(android.content.Intent.ACTION_VIEW, android.net.Uri.parse(appUrl))
        .setPackage(amapPackage)
    val ok = runCatching { context.startActivity(app) }.isSuccess ||
        runCatching {
            context.startActivity(
                android.content.Intent(android.content.Intent.ACTION_VIEW, android.net.Uri.parse(webUrl)),
            )
        }.isSuccess
    if (!ok) onToast(failToast)
}
