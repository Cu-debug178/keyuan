package cn.edu.haust.campusassistant.ui.screen

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.foundation.layout.heightIn
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import cn.edu.haust.campusassistant.Campus
import cn.edu.haust.campusassistant.ChargeJson
import cn.edu.haust.campusassistant.userMessage
import cn.edu.haust.campusassistant.ChargeNotifyEvent
import cn.edu.haust.campusassistant.core.capability.DeviceCapabilityManager
import cn.edu.haust.campusassistant.core.capability.AndroidPlatformProbe
import cn.edu.haust.campusassistant.core.common.ChargeCore
import cn.edu.haust.campusassistant.core.common.ChargeLiveIsland
import cn.edu.haust.campusassistant.core.common.ChargeRows
import cn.edu.haust.campusassistant.core.common.ChargeTrack
import cn.edu.haust.campusassistant.core.design.component.CCCard
import cn.edu.haust.campusassistant.core.design.component.CCEmpty
import cn.edu.haust.campusassistant.core.design.component.CCModal
import cn.edu.haust.campusassistant.core.design.component.CCPageHeader
import cn.edu.haust.campusassistant.core.design.component.CCPrimaryButton
import cn.edu.haust.campusassistant.core.design.component.CCPullToRefresh
import cn.edu.haust.campusassistant.core.design.component.CCSegmentSize
import cn.edu.haust.campusassistant.core.design.component.CCSegmented
import cn.edu.haust.campusassistant.core.design.component.SolidCard
import cn.edu.haust.campusassistant.core.design.component.clickablePressable
import cn.edu.haust.campusassistant.core.design.icon.CCIcons
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Navigation
import cn.edu.haust.campusassistant.core.design.theme.LocalHaptics
import cn.edu.haust.campusassistant.core.design.theme.LocalIsDark
import cn.edu.haust.campusassistant.core.design.token.CCColor
import cn.edu.haust.campusassistant.core.design.token.CCDarkColor
import cn.edu.haust.campusassistant.core.design.token.CCThemeColor
import cn.edu.haust.campusassistant.core.design.token.CCFontSize
import cn.edu.haust.campusassistant.core.design.token.CCMotion
import cn.edu.haust.campusassistant.core.design.token.CCRadius
import cn.edu.haust.campusassistant.core.design.token.CCSpace
import cn.edu.haust.campusassistant.core.design.token.CCShadow
import cn.edu.haust.campusassistant.ui.screen.home.CampusMapPois
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * 充电桩主页面 —— 1:1 移植 `ChargersPage.tsx`（v0.3.5）。
 *
 * ## 三个视图（同屏切换，不依赖旧路由）
 * 1. **列表**：搜索 / 收藏 / 空闲 / 运营商筛选、距离-空闲-已充排序、收藏置顶、
 *    服务端缓存与本地离线缓存分别提示。
 * 2. **站点详情**（`DetailView`）：站级 KPI、状态图例、双区 tab、
 *    **每台设备一张卡**的插口柱状网格（`PortBarGrid`，key = `stationId:connectorId`）。
 * 3. **单口详情**（`PortDetailView`）：12 小时进度、单口提醒、灵动岛开关、
 *    实时功率与起充参考、复制/导航/扫码引导。
 *
 * ## 红线
 * - 插口原号原样展示（[ChargeCore.pinLabel]），绝不补零、绝不 +1；
 * - 12 小时一律「预计最多」；超时时长照实展示；
 * - 满载判定 `freePorts == 0`；`totalPorts == 0` 是「无口」不是满载；
 * - 设备统计以插口实时状态为准，绝不把不同设备的插口拍平。
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ChargerListScreen(
    /** v0.3.5：充电桩升为底栏一级 tab，根视图不再显示返回按钮（`ChargersPage.tsx:946` 的 `onBack?`）。 */
    onBack: (() -> Unit)? = null,
    only: Set<String>? = null,
    openKey: String? = null,
    onOpenKey: (String?) -> Unit = {},
    /** 与首页地图共享的实时 WGS-84 位置 `(经度, 纬度)`（`App.tsx:2578` 的 `userLocation`）。 */
    userLocation: Pair<Double, Double>? = null,
    /** 正在定位（按钮显示「定位中…」）。 */
    locating: Boolean = false,
    /** 点击「定位测距」；为 null 时不渲染该按钮（参考端 `{props.onLocate ? ... : null}`）。 */
    onLocate: (() -> Unit)? = null,
    onToast: ((String) -> Unit)? = null,
) {
    val app = campus()
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    val storeState by app.chargeStore.state.collectAsState()
    val liveStatus by app.chargeLive.statusFlow.collectAsState()
    // 校区偏好（全局设置：首页地图与充电列表/统计共用），一律默认西苑。
    val userPrefs by app.prefs.preferences.collectAsState(
        initial = cn.edu.haust.campusassistant.core.datastore.UserPreferences(),
    )
    val campusSel = userPrefs.mapCampus.ifBlank { CampusMapPois.CAMPUS_XIYUAN }
    val dark = LocalIsDark.current
    val ink = if (dark) CCDarkColor.Ink else CCColor.Ink
    val grey = if (dark) CCDarkColor.Grey else CCColor.Grey

    var filter by remember { mutableStateOf(if (only != null) "fav" else "all") }
    var sort by remember { mutableStateOf(ChargeCore.SortMode.DISTANCE) }
    var query by remember { mutableStateOf("") }
    var busyKey by remember { mutableStateOf<String?>(null) }
    var detail by remember { mutableStateOf<ChargeBackendDetail?>(null) }
    var detailLoading by remember { mutableStateOf(false) }
    var detailRequest by remember { mutableIntStateOf(0) }
    var detailError by remember { mutableStateOf("") }
    var selectedPort by remember { mutableStateOf<Pair<String, String>?>(null) }
    var toast by remember { mutableStateOf("") }
    var guide by remember { mutableStateOf<GuideState?>(null) }
    var liveBusy by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        if (storeState.rows.isEmpty()) app.chargeStore.refresh()
        app.chargeStore.syncActions()
    }
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner, app) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) app.chargeLive.refreshStatus()
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }
    LaunchedEffect(toast) {
        if (toast.isNotEmpty()) {
            if (onToast != null) onToast(toast)
            else Toast.makeText(context, toast, Toast.LENGTH_SHORT).show()
            toast = ""
        }
    }

    // ── 定位测距：用户位置存在时按「标定坐标 / 后端坐标纠偏」重算实际直线距离 ──
    // 对应 `ChargersPage.tsx:1227-1234` 的 `resolvedRows`。
    val resolvedRows = remember(storeState.rows, userLocation) {
        if (userLocation == null) {
            storeState.rows
        } else {
            storeState.rows.map { row ->
                val coord = ChargeCore.resolveStationCoord(
                    row.name,
                    row.lng,
                    row.lat,
                    CampusMapPois.ALL_CALIBRATED_CHARGER_CENTERS,
                )
                val live = ChargeCore.haversineMeters(userLocation, coord)
                if (live == null) row else row.copy(distanceMeters = live)
            }
        }
    }

    // ── 按校区筛选列表与统计（全局默认校区偏好，默认西苑）──────────────────
    // 站点名含「西苑/南院/北院」归西苑，其余归开元（与收藏/订阅埋点同一判定与回退）。
    val campusRows = remember(resolvedRows, campusSel) {
        resolvedRows.filter { row ->
            val campus = CampusMapPois.detectCampusFromText(row.rawName.ifBlank { row.name })
                ?: CampusMapPois.CAMPUS_KAIYUAN
            campus == campusSel
        }
    }
    val campusTotalPorts = remember(campusRows) { campusRows.sumOf { it.totalPorts } }
    val campusFreePorts = remember(campusRows) { campusRows.sumOf { it.freePorts } }
    val campusChargingPorts = remember(campusRows) { campusRows.sumOf { it.chargingPorts } }
    val campusDeviceCount = remember(campusRows) { campusRows.sumOf { it.deviceCount } }

    // ── 灵动岛 / 后台轮询引导动作（对齐 `ChargersPage.tsx:1003-1103`） ──────
    fun enableBackgroundPoll() {
        scope.launch {
            liveBusy = true
            // #07：先弹系统运行时权限请求（Android 13+），拒绝才进入设置引导
            val perm = app.chargeLive.requestPermissionAndRefresh()
            if (!perm.notificationsEnabled || !perm.permissionGranted) {
                guide = GuideState.Permission("bg")
                liveBusy = false
                return@launch
            }
            app.chargeLive.setBackgroundPoll(true)
            app.chargeLive.refreshStatus()
            toast = "已开启 15 分钟后台空闲轮询"
            guide = null
            liveBusy = false
        }
    }

    fun startLiveIsland(
        input: ChargeLiveIsland.StartInput,
        portLabel: String,
        alsoEnableBgPoll: Boolean = false,
    ) {
        scope.launch {
            liveBusy = true
            // #07：先弹系统运行时权限请求（Android 13+），拒绝才进入设置引导
            val perm = app.chargeLive.requestPermissionAndRefresh()
            if (!perm.notificationsEnabled || !perm.permissionGranted) {
                guide = GuideState.Permission("live")
                liveBusy = false
                return@launch
            }
            val started = app.chargeLive.start(input)
            var next = app.chargeLive.refreshStatus()
            if (alsoEnableBgPoll && !next.backgroundPollEnabled) {
                runCatching { app.chargeLive.setBackgroundPoll(true) }
                next = app.chargeLive.refreshStatus()
            }
            if (!started) {
                toast = "灵动岛启动失败，请检查系统通知设置"
                guide = GuideState.Permission("live")
                liveBusy = false
                return@launch
            }
            toast = "已开启 $portLabel 号口灵动岛实况"
            guide = if (ChargeLiveIsland.resolvePermissionGuide(next) == ChargeLiveIsland.Guide.LIVE_PROMOTED) {
                GuideState.Promoted
            } else {
                null
            }
            liveBusy = false
        }
    }

    fun stopLiveIsland() {
        scope.launch {
            liveBusy = true
            app.chargeLive.stop()
            app.chargeLive.refreshStatus()
            toast = "已关闭充电灵动岛实况"
            liveBusy = false
        }
    }

    fun postPortSubscribed(input: ChargeLiveIsland.StartInput, portLabel: String, alreadyLive: Boolean) {
        scope.launch {
            val st = app.chargeLive.refreshStatus()
            val label = input.displayName.ifBlank { input.stationName }
            when (ChargeLiveIsland.resolvePostSubscribeGuide(st, "port", input.status, alreadyLive)) {
                ChargeLiveIsland.Guide.SUBSCRIBE_PORT ->
                    guide = GuideState.SubscribePort(input, portLabel, label)
                ChargeLiveIsland.Guide.SUBSCRIBE_BG ->
                    guide = GuideState.BackgroundPoll("$label · $portLabel 号口")
                else -> Unit
            }
        }
    }

    val favorites = storeState.favorites
    val subscriptions = storeState.subscriptions
    val rows = remember(campusRows, filter, sort, query, favorites, only) {
        val keyword = query.trim().lowercase()
        val base = campusRows.filter { row ->
            when {
                only != null -> row.key in only
                filter == "fav" -> favorites?.contains(row.key) == true
                filter == "free" -> row.freePorts > 0
                filter in PROVIDER_CODES -> row.provider == filter
                else -> true
            }
        }.filter { row ->
            keyword.isEmpty() || "${row.name} ${row.providerName}".lowercase().contains(keyword)
        }
        val sorted = ChargeRows.sort(base, sort)
        // 默认距离排序时收藏置顶（`ChargersPage.tsx` 的 pinned 逻辑）
        if (sort == ChargeCore.SortMode.DISTANCE && filter == "all" && !favorites.isNullOrEmpty()) {
            sorted.filter { it.key in favorites } + sorted.filter { it.key !in favorites }
        } else {
            sorted
        }
    }

    BackHandler(enabled = selectedPort != null || openKey != null) {
        if (selectedPort != null) selectedPort = null else onOpenKey(null)
    }
    val openedRow = openKey?.let { key -> resolvedRows.firstOrNull { it.key == key } }
    val currentOpenKey by rememberUpdatedState(openKey)

    suspend fun refreshDetail(row: ChargeRows.Row, showErrorToast: Boolean = false) {
        val request = ++detailRequest
        detailLoading = true
        detailError = ""
        fun isCurrent() = request == detailRequest && currentOpenKey == row.key
        try {
            val site = app.chargeStore.fetchSiteDetail(row.rawName, row.provider)
            if (!isCurrent()) return
            val devices = ChargeJson.devices(site.devices)
            app.chargeStore.mergeDevices(devices)
            if (!isCurrent()) return
            detail = ChargeBackendDetail(
                row = row,
                devices = devices,
                totalPorts = site.totalPorts,
                freePorts = site.freePorts,
                chargingPorts = site.chargingPorts,
                generatedAt = site.generatedAt,
            )
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (error: Exception) {
            if (isCurrent()) {
                detailError = (error as? cn.edu.haust.campusassistant.core.network.ChargeApiError)?.userMessage()
                    ?: error.message ?: "实时插口数据加载失败"
                if (showErrorToast) toast = detailError
            }
        } finally {
            if (request == detailRequest) detailLoading = false
        }
    }

    val activePort = selectedPort?.let { (deviceId, cid) ->
        detail?.devices?.firstOrNull { it.stationId == deviceId }
            ?.connectors?.firstOrNull { it.connectorId == cid }
            ?.let { deviceId to it }
    }

    // 列表页浏览与搜索防抖上报（对齐 ChargersPage.tsx:1290-1305）
    LaunchedEffect(openedRow == null) {
        if (openedRow == null) {
            app.chargeTrack.track("page_view", ChargeTrack.Opts(page = "app/chargers"))
        }
    }
    LaunchedEffect(query, rows.size, openedRow == null) {
        val keyword = query.trim()
        if (keyword.isEmpty() || openedRow != null) return@LaunchedEffect
        delay(700)
        app.chargeTrack.track(
            "search",
            ChargeTrack.Opts(
                page = "app/chargers",
                props = mapOf("keyword" to keyword.take(32), "resultCount" to rows.size.toString()),
            ),
        )
    }

    // 打开详情时清理旧站状态并拉取实时插口明细（对齐 ChargersPage.tsx:673-700, 1453）
    LaunchedEffect(openedRow?.key) {
        val row = openedRow
        if (row == null) {
            detailRequest += 1
            detailLoading = false
            detail = null
            detailError = ""
            selectedPort = null
            return@LaunchedEffect
        }
        if (detail?.row?.key != row.key) {
            detail = null
            selectedPort = null
        }
        val campus = CampusMapPois.detectCampusFromText(row.rawName.ifBlank { row.name }) ?: CampusMapPois.CAMPUS_KAIYUAN
        val sid = row.stationIds.firstOrNull() ?: row.rawName.ifBlank { row.name }
        app.chargeTrack.track(
            "page_view",
            ChargeTrack.Opts(page = "app/station", campus = campus, provider = row.provider, stationId = sid),
        )
        app.chargeTrack.track(
            "station_view",
            ChargeTrack.Opts(page = "app/station", campus = campus, provider = row.provider, stationId = sid),
        )
        refreshDetail(row)
    }

    // 单口详情浏览上报（仅切换具体插口时上报一次，对齐 ChargersPage.tsx:329-347）
    LaunchedEffect(openedRow?.key, activePort?.first, activePort?.second?.connectorId) {
        val row = openedRow ?: return@LaunchedEffect
        val (deviceId, connector) = activePort ?: return@LaunchedEffect
        val campus = CampusMapPois.detectCampusFromText(row.rawName.ifBlank { row.name }) ?: CampusMapPois.CAMPUS_KAIYUAN
        val status = ChargeCore.normalizeStatus(connector.status)
        app.chargeTrack.track(
            "page_view",
            ChargeTrack.Opts(page = "app/port", campus = campus, provider = row.provider, stationId = deviceId),
        )
        app.chargeTrack.track(
            "pile_view",
            ChargeTrack.Opts(
                page = "app/port",
                campus = campus,
                provider = row.provider,
                stationId = deviceId,
                props = mapOf("connectorId" to connector.connectorId, "status" to status),
            ),
        )
    }

    val springEasing = remember {
        CubicBezierEasing(CCMotion.SPRING_X1, CCMotion.SPRING_Y1, CCMotion.SPRING_X2, CCMotion.SPRING_Y2)
    }
    var lastOpenedRow by remember { mutableStateOf(openedRow) }
    if (openedRow != null) lastOpenedRow = openedRow
    var lastActivePort by remember { mutableStateOf(activePort) }
    if (activePort != null) lastActivePort = activePort
    val viewLevel = when {
        openedRow != null && activePort != null -> 2
        openedRow != null -> 1
        else -> 0
    }

    val fmt = remember { SimpleDateFormat("HH:mm", Locale.getDefault()) }
    val syncClock = if (storeState.updatedAt > 0) fmt.format(Date(storeState.updatedAt)) else ""
    val isLocalCache = storeState.localCache || (!storeState.error.isNullOrBlank() && storeState.rows.isNotEmpty())
    val isBackendStale = storeState.stale && !isLocalCache

    Box(modifier = Modifier.fillMaxSize()) {
        AnimatedContent(
            targetState = viewLevel,
            transitionSpec = {
                val forward = targetState > initialState
                (slideInHorizontally(tween(260, easing = springEasing)) { w -> if (forward) w / 4 else -w / 4 } +
                    fadeIn(tween(220))) togetherWith
                    (slideOutHorizontally(tween(200)) { w -> if (forward) -w / 6 else w / 6 } +
                        fadeOut(tween(180)))
            },
            label = "charger-nav",
        ) { level ->
            when (level) {
                2 -> {
                    val row = openedRow ?: lastOpenedRow
                    val port = activePort ?: lastActivePort
                    if (row != null && port != null) {
                        val (deviceId, connector) = port
                        val portLabel = ChargeCore.pinLabel(connector.connectorId)
                        val portCampus = CampusMapPois.detectCampusFromText(row.rawName.ifBlank { row.name })
                            ?: CampusMapPois.CAMPUS_KAIYUAN
                        val portInput = ChargeLiveIsland.StartInput(
                            provider = row.provider,
                            stationName = row.rawName,
                            displayName = row.name,
                            stationId = deviceId,
                            connectorId = connector.connectorId,
                            status = ChargeCore.normalizeStatus(connector.status),
                            elapsedMinutes = connector.elapsedMinutes,
                            power = connector.power,
                            chargingSince = connector.chargingSince,
                        )
                        val portLive = liveStatus.liveActive && ChargeLiveIsland.isSameTarget(
                            liveStatus.liveTarget?.key,
                            portInput.key,
                        )
                        PortDetailScreenV2(
                            row = row,
                            deviceId = deviceId,
                            connector = connector,
                            subscriptions = subscriptions,
                            notifyDisabled = storeState.notifyDisabled,
                            busy = busyKey == row.key,
                            refreshing = detailLoading,
                            liveStatus = liveStatus,
                            liveBusy = liveBusy,
                            onBack = { selectedPort = null },
                            onRefresh = {
                                scope.launch { refreshDetail(row, showErrorToast = true) }
                            },
                            onTogglePortNotify = {
                                scope.launch {
                                    busyKey = row.key
                                    val portKey = ChargeCore.notifyPortKeyOf(row.provider, deviceId, connector.connectorId)
                                    val wasSub = subscriptions?.containsKey(portKey) == true
                                    val err = app.chargeStore.togglePortNotify(row, deviceId, connector.connectorId)
                                    if (err != null) {
                                        toast = err
                                    } else {
                                        toast = if (wasSub) "已取消 $portLabel 号口提醒" else "已订阅 $portLabel 号口空闲提醒"
                                        if (!wasSub) {
                                            app.chargeTrack.track(
                                                "notify_subscribe",
                                                ChargeTrack.Opts(
                                                    page = "app/port",
                                                    campus = portCampus,
                                                    provider = row.provider,
                                                    stationId = deviceId,
                                                    props = mapOf("kind" to "port", "connectorId" to connector.connectorId),
                                                ),
                                            )
                                            postPortSubscribed(portInput, portLabel, portLive)
                                        }
                                    }
                                    busyKey = null
                                }
                            },
                            onToggleLive = {
                                if (portLive) stopLiveIsland() else startLiveIsland(portInput, portLabel, alsoEnableBgPoll = false)
                            },
                            onOpenPromotedGuide = { guide = GuideState.Promoted },
                            onTrackProviderJump = { target ->
                                app.chargeTrack.track(
                                    "provider_jump",
                                    ChargeTrack.Opts(
                                        page = "app/port",
                                        campus = portCampus,
                                        provider = row.provider,
                                        stationId = deviceId,
                                        props = mapOf("target" to target),
                                    ),
                                )
                            },
                            toast = { toast = it },
                        )
                    }
                }

                1 -> {
                    val row = openedRow ?: lastOpenedRow
                    if (row != null) {
                        val stationCampus = CampusMapPois.detectCampusFromText(row.rawName.ifBlank { row.name })
                            ?: CampusMapPois.CAMPUS_KAIYUAN
                        StationDetailScreenV2(
                            row = row,
                            detail = detail,
                            loading = detailLoading,
                            error = detailError,
                            favorites = favorites,
                            subscriptions = subscriptions,
                            notifyDisabled = storeState.notifyDisabled,
                            busy = busyKey == row.key,
                            onBack = { onOpenKey(null); selectedPort = null },
                            onRefresh = {
                                scope.launch { refreshDetail(row) }
                            },
                            onToggleFavorite = {
                                scope.launch {
                                    busyKey = row.key
                                    val wasFav = favorites?.contains(row.key) == true
                                    val err = app.chargeStore.toggleFavorite(row, page = "app/station", campus = stationCampus)
                                    toast = err ?: if (wasFav) "已取消收藏" else "已收藏该站点"
                                    busyKey = null
                                }
                            },
                            onToggleSubscribe = {
                                scope.launch {
                                    busyKey = row.key
                                    val wasSub = subscriptions?.containsKey(row.key) == true
                                    val err = app.chargeStore.toggleStationNotify(row, page = "app/station", campus = stationCampus)
                                    if (err != null) {
                                        toast = err
                                    } else {
                                        toast = if (wasSub) "已关闭该站点提醒" else "已订阅「空闲了提醒我一次」"
                                        if (!wasSub) {
                                            val st = app.chargeLive.refreshStatus()
                                            if (ChargeLiveIsland.resolvePostSubscribeGuide(st, "station") == ChargeLiveIsland.Guide.SUBSCRIBE_BG) {
                                                guide = GuideState.BackgroundPoll(row.name)
                                            }
                                        }
                                    }
                                    busyKey = null
                                }
                            },
                            onOpenPort = { deviceId, connectorId ->
                                selectedPort = deviceId to connectorId
                            },
                            onTrackProviderJump = { target ->
                                app.chargeTrack.track(
                                    "provider_jump",
                                    ChargeTrack.Opts(
                                        page = "app/station",
                                        campus = stationCampus,
                                        provider = row.provider,
                                        stationId = row.stationIds.firstOrNull() ?: row.rawName.ifBlank { row.name },
                                        props = mapOf("target" to target),
                                    ),
                                )
                            },
                            toast = { toast = it },
                        )
                    }
                }

                else -> {
                    ChargerListContent(
                        title = if (only != null) "我的收藏" else "充电桩",
                        allRows = campusRows,
                        visibleRows = rows,
                        deviceCount = campusDeviceCount,
                        totalPorts = campusTotalPorts,
                        freePorts = campusFreePorts,
                        chargingPorts = campusChargingPorts,
                        campus = campusSel,
                        onCampusChange = { target ->
                            if (target != campusSel) {
                                scope.launch { app.prefs.setMapCampus(target) }
                                app.chargeTrack.track(
                                    "campus_switch",
                                    ChargeTrack.Opts(page = "app/chargers", campus = target),
                                )
                            }
                        },
                        loading = storeState.loading,
                        error = storeState.error,
                        isLocalCache = isLocalCache,
                        isBackendStale = isBackendStale,
                        syncClock = syncClock,
                        ageSec = storeState.ageSec,
                        favorites = favorites,
                        subscriptions = subscriptions,
                        notifyDisabled = storeState.notifyDisabled,
                        busyKey = busyKey,
                        liveStatus = liveStatus,
                        onlyMode = only != null,
                        filter = filter,
                        onFilterChange = { filter = it },
                        sort = sort,
                        onSortChange = { sort = it },
                        query = query,
                        onQueryChange = { query = it },
                        userLocation = userLocation,
                        locating = locating,
                        onLocate = onLocate,
                        onBack = onBack,
                        onRefresh = { scope.launch { app.chargeStore.refresh(); app.chargeStore.syncActions() } },
                        onOpenBgGuide = { guide = GuideState.BackgroundPoll() },
                        onOpenStation = { row ->
                            if (row.key.isBlank()) return@ChargerListContent
                            onOpenKey(row.key)
                        },
                        onToggleFavorite = { row ->
                            scope.launch {
                                busyKey = row.key
                                val wasFav = favorites?.contains(row.key) == true
                                val campus = CampusMapPois.detectCampusFromText(row.rawName.ifBlank { row.name })
                                    ?: CampusMapPois.CAMPUS_KAIYUAN
                                val err = app.chargeStore.toggleFavorite(row, page = "app/chargers", campus = campus)
                                toast = err ?: if (wasFav) "已取消收藏" else "已收藏该站点"
                                busyKey = null
                            }
                        },
                        onToggleSubscribe = { row ->
                            scope.launch {
                                busyKey = row.key
                                val wasSub = subscriptions?.containsKey(row.key) == true
                                val campus = CampusMapPois.detectCampusFromText(row.rawName.ifBlank { row.name })
                                    ?: CampusMapPois.CAMPUS_KAIYUAN
                                val err = app.chargeStore.toggleStationNotify(row, page = "app/chargers", campus = campus)
                                toast = err ?: if (wasSub) "已关闭该站点提醒" else "已订阅「空闲了提醒我一次」"
                                if (err == null && !wasSub) {
                                    val st = app.chargeLive.refreshStatus()
                                    if (ChargeLiveIsland.resolvePostSubscribeGuide(st, "station") == ChargeLiveIsland.Guide.SUBSCRIBE_BG) {
                                        guide = GuideState.BackgroundPoll(row.name)
                                    }
                                }
                                busyKey = null
                            }
                        },
                    )
                }
            }
        }

        GuideDialog(
            state = guide,
            liveStatus = liveStatus,
            liveBusy = liveBusy,
            onDismiss = { guide = null },
            onEnableBackgroundPoll = { enableBackgroundPoll() },
            onOpenNotificationSettings = { app.chargeLive.openNotificationSettings() },
            onOpenPromotedSettings = { app.chargeLive.openPromotedSettings() },
            onStartLiveIsland = { input, portLabel -> startLiveIsland(input, portLabel, alsoEnableBgPoll = true) },
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun ChargerListContent(
    title: String,
    allRows: List<ChargeRows.Row>,
    visibleRows: List<ChargeRows.Row>,
    deviceCount: Int,
    totalPorts: Int,
    freePorts: Int,
    chargingPorts: Int,
    /** 全局默认校区（与首页地图共用偏好）；列表与 KPI 已按该校区过滤。 */
    campus: String = CampusMapPois.CAMPUS_XIYUAN,
    onCampusChange: (String) -> Unit = {},
    loading: Boolean,
    error: String?,
    isLocalCache: Boolean,
    isBackendStale: Boolean,
    syncClock: String,
    ageSec: Int?,
    favorites: Set<String>?,
    subscriptions: Map<String, String>?,
    notifyDisabled: Boolean,
    busyKey: String?,
    liveStatus: ChargeLiveIsland.Status,
    onlyMode: Boolean,
    filter: String,
    onFilterChange: (String) -> Unit,
    sort: ChargeCore.SortMode,
    onSortChange: (ChargeCore.SortMode) -> Unit,
    query: String,
    onQueryChange: (String) -> Unit,
    userLocation: Pair<Double, Double>?,
    locating: Boolean,
    onLocate: (() -> Unit)?,
    onBack: (() -> Unit)?,
    onRefresh: () -> Unit,
    onOpenBgGuide: () -> Unit,
    onOpenStation: (ChargeRows.Row) -> Unit,
    onToggleFavorite: (ChargeRows.Row) -> Unit,
    onToggleSubscribe: (ChargeRows.Row) -> Unit,
    stationCountOverride: Int? = null,
) {
    val dark = LocalIsDark.current
    val ink = if (dark) CCDarkColor.Ink else CCColor.Ink
    val grey = if (dark) CCDarkColor.Grey else CCColor.Grey
    val freeSites = remember(allRows) { allRows.count { it.freePorts > 0 } }
    val stationCount = stationCountOverride ?: allRows.size
    val subtitleCount = stationCountOverride ?: visibleRows.size

    Column(modifier = Modifier.fillMaxSize()) {
        ChargeHeader(
            title = title,
            subtitle = "空闲 $freePorts / $totalPorts · $subtitleCount 座站点",
            onBack = onBack,
            onRefresh = onRefresh,
            busy = loading,
        )
        CCPullToRefresh(
            refreshing = loading,
            onRefresh = onRefresh,
            modifier = Modifier.weight(1f),
        ) {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(start = CCSpace.Side, end = CCSpace.Side, top = 6.dp, bottom = 12.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
            item {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    if (isLocalCache) {
                        InfoBanner((error ?: "网络刷新失败") + "，当前显示本机离线缓存。")
                    } else if (isBackendStale) {
                        InfoBanner("后端部分平台采集延迟，当前显示服务端上次同步数据。")
                    } else if (!error.isNullOrBlank()) {
                        InfoBanner(error)
                    }

                    val subscriptionCount = subscriptions?.size ?: 0
                    if (liveStatus.supported && subscriptionCount > 0 &&
                        (!liveStatus.backgroundPollEnabled || !liveStatus.notificationsEnabled || !liveStatus.permissionGranted)
                    ) {
                        ChargeListBanner(
                            CCIcons.Bell,
                            "已订阅 $subscriptionCount 个空闲提醒 · 后台轮询未开启",
                            "点此引导开启 15 分钟后台检测与通知权限，切出应用也能收到提醒",
                            CCColor.Available,
                            onOpenBgGuide,
                        )
                    }
                    val favoritesFree = allRows.filter { it.freePorts > 0 && favorites?.contains(it.key) == true }
                    if (favoritesFree.isNotEmpty()) {
                        val names = favoritesFree.take(2).joinToString("、") { it.name }
                        val more = if (favoritesFree.size > 2) " 等 ${favoritesFree.size} 处" else ""
                        ChargeListBanner(
                            CCIcons.Bolt,
                            "你收藏的站点现在有空闲",
                            names + more + " · 共 " + favoritesFree.sumOf { it.freePorts } + " 个空闲口",
                            CCColor.Available,
                            { onFilterChange("fav") },
                        )
                    }

                    // 校区切换：写入全局偏好，首页地图与统计同步跟随（默认西苑）。
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        ChargeChip(
                            "西苑",
                            { onCampusChange(CampusMapPois.CAMPUS_XIYUAN) },
                            campus != CampusMapPois.CAMPUS_KAIYUAN,
                            icon = CCIcons.Map,
                        )
                        ChargeChip(
                            "开元",
                            { onCampusChange(CampusMapPois.CAMPUS_KAIYUAN) },
                            campus == CampusMapPois.CAMPUS_KAIYUAN,
                            icon = CCIcons.Map,
                        )
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        KpiCard(stationCount.toString(), "充电站", ink, grey, Modifier.weight(1f))
                        KpiCard(totalPorts.toString(), "总接口", ink, grey, Modifier.weight(1f))
                        KpiCard(freePorts.toString(), "空闲中", CCColor.Available, CCColor.Available, Modifier.weight(1f))
                        KpiCard(chargingPorts.toString(), "充电中", CCColor.Charging, CCColor.Charging, Modifier.weight(1f))
                    }

                    val syncAccent = if (isLocalCache) CCColor.Fault else if (isBackendStale) CCColor.Charging else CCColor.Available
                    Row(
                        Modifier.fillMaxWidth().padding(horizontal = 2.dp),
                        horizontalArrangement = Arrangement.spacedBy(7.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        FlowRow(
                            Modifier.weight(1f),
                            horizontalArrangement = Arrangement.spacedBy(5.dp),
                            itemVerticalAlignment = Alignment.CenterVertically,
                        ) {
                            ChargePulse(syncAccent)
                            Text(
                                if (isLocalCache) "本地离线缓存" else if (isBackendStale) "服务端缓存延迟" else "电桩遥测在线",
                                fontSize = 12.sp, lineHeight = 18.sp, fontWeight = FontWeight.Medium,
                                color = if (dark) CCDarkColor.Slate else CCColor.Slate,
                            )
                            if (syncClock.isNotEmpty()) Text("· 更新于 $syncClock", fontSize = 11.sp, color = grey)
                            if (!isLocalCache && ageSec != null) Text("· ${ageSec}s 前采集", fontSize = 11.sp, color = grey)
                        }
                        Text("$deviceCount 台设备", fontSize = 11.sp, color = grey)
                    }

                    ChargeSearch(query, onQueryChange)

                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        if (!onlyMode) {
                            ChargeChip(
                                "常用收藏",
                                { onFilterChange("fav") },
                                filter == "fav",
                                icon = CCIcons.Heart,
                                count = favorites?.size ?: 0,
                                favorite = true,
                            )
                        }
                        ChargeChip("全部", { onFilterChange("all") }, filter == "all")
                        ChargeChip("有空闲", { onFilterChange("free") }, filter == "free", count = freeSites)
                        PROVIDER_CODES.forEach { code ->
                            ChargeChip(
                                ChargeCore.providerLabel(code),
                                { onFilterChange(code) },
                                filter == code,
                                dot = providerDot(code),
                            )
                        }
                    }

                    Row(
                        Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text("排序", fontSize = 12.sp, color = grey)
                        CCSegmented(
                            options = listOf(
                                ChargeCore.SortMode.DISTANCE to "距离",
                                ChargeCore.SortMode.FREE to "空闲数",
                                ChargeCore.SortMode.ELAPSED to "已充时长",
                            ),
                            selected = sort,
                            onSelect = onSortChange,
                            modifier = Modifier.weight(1f),
                            size = CCSegmentSize.Sm,
                            stationaryHighlight = chargeSegmentHighlight(dark),
                        )
                        if (onLocate != null) {
                            ChargeChip(
                                label = if (locating) "定位中…" else if (userLocation != null) "已定位" else "定位测距",
                                onClick = onLocate,
                                selected = userLocation != null,
                                enabled = !locating,
                                icon = CCIcons.Pin,
                                compact = true,
                            )
                        }
                    }

                    when {
                        loading && allRows.isEmpty() -> LoadingSkeleton()
                        !onlyMode && filter == "fav" && favorites == null -> CCEmpty(
                            title = "收藏暂未同步",
                            sub = "请点击右上角刷新重试。",
                            icon = CCIcons.Heart,
                        )
                        visibleRows.isEmpty() -> CCEmpty(
                            title = "没有匹配的楼栋",
                            sub = if (allRows.isEmpty()) "当前校区暂无站点数据，可切换校区或下拉刷新。" else "换个关键词或筛选条件试试。",
                            icon = CCIcons.Bolt,
                        )
                    }
                }
            }

            items(visibleRows, key = { it.key }) { row ->
                ChargeStationCard(
                    row = row,
                    isFav = favorites?.contains(row.key) == true,
                    isSubscribed = subscriptions?.containsKey(row.key) == true,
                    favReady = favorites != null,
                    subReady = subscriptions != null,
                    notifyDisabled = notifyDisabled,
                    busy = busyKey == row.key,
                    onOpen = { onOpenStation(row) },
                    onToggleFavorite = { onToggleFavorite(row) },
                    onToggleSubscribe = { onToggleSubscribe(row) },
                )
            }

            item {
                val cacheSuffix = if (isLocalCache) "（本地离线缓存）" else if (isBackendStale) "（服务端缓存）" else ""
                val ageSuffix = if (!isLocalCache && ageSec != null) " · ${ageSec}s 前采集" else ""
                Text(
                    text = "数据来自自建充电后端$cacheSuffix$ageSuffix",
                    fontSize = 11.sp,
                    color = grey,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth().padding(top = 14.dp, bottom = 4.dp),
                )
            }
        }
        }
    }
}

// ══════════════════════════════════════════════════════════════════════════
//  列表卡片（`StationCard`）
// ══════════════════════════════════════════════════════════════════════════

@Composable
private fun ChargeStationCard(
    row: ChargeRows.Row,
    isFav: Boolean,
    isSubscribed: Boolean,
    favReady: Boolean,
    subReady: Boolean,
    notifyDisabled: Boolean,
    busy: Boolean,
    onOpen: () -> Unit,
    onToggleFavorite: () -> Unit,
    onToggleSubscribe: () -> Unit,
) {
    val dark = LocalIsDark.current
    val haptics = LocalHaptics.current
    val ink = if (dark) CCDarkColor.Ink else CCColor.Ink
    val grey = if (dark) CCDarkColor.Grey else CCColor.Grey
    val track = if (dark) CCDarkColor.ChipGround else CCColor.ChipGround
    val tone = occupancyTone(row)

    SolidCard(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickablePressable(targetScale = 0.99f) {
                        haptics.light()
                        onOpen()
                    }
                    .padding(start = 16.dp, end = 16.dp, top = 15.dp, bottom = 13.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Row(
                        modifier = Modifier.weight(1f),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        ProviderTag(row.provider)
                        Text(
                            row.name,
                            fontWeight = FontWeight(650),
                            fontSize = 15.sp,
                            lineHeight = 22.sp,
                            color = ink,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f),
                        )
                    }
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(3.dp),
                    ) {
                        Icon(CCIcons.Pin, contentDescription = null, modifier = Modifier.size(12.dp), tint = grey)
                        Text(row.distanceText, fontSize = 12.sp, color = grey)
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.Bottom,
                ) {
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            "${row.freePorts}",
                            fontSize = 26.sp,
                            lineHeight = 28.sp,
                            fontWeight = FontWeight.Bold,
                            color = if (row.totalPorts <= 0 || row.freePorts <= 0) CCColor.Offline else CCColor.Available,
                            style = TextStyle(fontFeatureSettings = "tnum"),
                            modifier = Modifier.alignByBaseline(),
                        )
                        Text(
                            "空闲 / ${row.totalPorts} 总数",
                            fontSize = 12.sp,
                            color = grey,
                            style = TextStyle(fontFeatureSettings = "tnum"),
                            modifier = Modifier.alignByBaseline(),
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        row.zoneLabel?.let { MetaPill(it) }
                        MetaPill("${row.deviceCount} 台设备")
                    }
                }

                Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                    OccTrack(
                        percent = row.occupancyPercent,
                        tone = tone,
                        track = track,
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text("充电中 ${row.chargingPorts}", fontSize = 11.sp, lineHeight = 16.sp, color = grey)
                        Text(
                            row.occupancyText, fontSize = 11.sp, lineHeight = 16.sp,
                            color = toneColor(tone), fontWeight = FontWeight(550),
                        )
                    }
                }
            }
            val footBorder = if (dark) CCDarkColor.Hairline else CCColor.Hairline
            val footBase = lerp(
                if (dark) CCDarkColor.Card else CCColor.Card,
                if (dark) CCDarkColor.Chip else CCColor.Chip,
                0.36f,
            )
            val favBg = CCColor.Charging.copy(alpha = 0.10f)
            val subBg = if (dark) CCDarkColor.IrisTint else CCColor.IrisTint
            // `.cc-station-foot`：顶部 1px hairline；底色 chip 36% 混 card；两等分按钮间 1px 分隔
            Box(Modifier.fillMaxWidth().height(1.dp).background(footBorder))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(IntrinsicSize.Min)
                    .background(footBase),
            ) {
                Box(Modifier.weight(1f).fillMaxHeight().background(if (isFav) favBg else Color.Transparent)) {
                    FootButton(
                        label = if (!favReady) "收藏未同步" else if (isFav) "已收藏" else "收藏站点",
                        active = isFav,
                        enabled = !busy && favReady,
                        icon = CCIcons.Heart,
                        modifier = Modifier.fillMaxWidth(),
                        activeColor = CCColor.Charging,
                        onClick = onToggleFavorite,
                    )
                }
                Box(Modifier.width(1.dp).fillMaxHeight().background(footBorder))
                Box(Modifier.weight(1f).fillMaxHeight().background(if (isSubscribed) subBg else Color.Transparent)) {
                    FootButton(
                        label = when {
                            notifyDisabled -> "提醒未启用"
                            !subReady -> "提醒未同步"
                            isSubscribed -> "已订阅提醒"
                            else -> "空闲了提醒我一次"
                        },
                        active = isSubscribed,
                        enabled = !busy && subReady && !notifyDisabled,
                        icon = CCIcons.Bell,
                        modifier = Modifier.fillMaxWidth(),
                        activeColor = if (dark) CCDarkColor.Iris else CCColor.Iris,
                        onClick = onToggleSubscribe,
                    )
                }
            }
        }
    }
}

// ══════════════════════════════════════════════════════════════════════════
//  站点详情（`DetailView`）
// ══════════════════════════════════════════════════════════════════════════

data class ChargeBackendDetail(
    val row: ChargeRows.Row,
    val devices: List<ChargeRows.DeviceRow>,
    val totalPorts: Int,
    val freePorts: Int,
    val chargingPorts: Int,
    val generatedAt: String?,
)

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun StationDetailScreenV2(
    row: ChargeRows.Row,
    detail: ChargeBackendDetail?,
    loading: Boolean,
    error: String,
    favorites: Set<String>?,
    subscriptions: Map<String, String>?,
    notifyDisabled: Boolean,
    busy: Boolean,
    onBack: () -> Unit,
    onRefresh: () -> Unit,
    onToggleFavorite: () -> Unit,
    onToggleSubscribe: () -> Unit,
    onOpenPort: (String, String) -> Unit,
    onTrackProviderJump: (String) -> Unit = {},
    toast: (String) -> Unit,
) {
    val context = LocalContext.current
    val dark = LocalIsDark.current
    val ink = if (dark) CCDarkColor.Ink else CCColor.Ink
    val grey = if (dark) CCDarkColor.Grey else CCColor.Grey
    val slate = if (dark) CCDarkColor.Slate else CCColor.Slate
    val devices = detail?.devices.orEmpty()
    val groups = remember(devices) { ChargeRows.deviceGroups(devices) }
    val connectors = remember(devices, detail?.freePorts, detail?.totalPorts) {
        ChargeCore.sitePorts(
            devices.map { ChargeCore.DevicePorts(it.stationId, it.zone.ifBlank { null }, it.totalPorts, it.connectors) },
            detail?.freePorts,
            detail?.totalPorts,
        )
    }
    val counts = remember(connectors.connectors) { ChargeCore.countByStatus(connectors.connectors) }
    var zoneTab by remember(row.key) { mutableStateOf("all") }
    val dual = ChargeRows.hasDualZone(groups)
    val visible = remember(groups, zoneTab, dual) {
        if (!dual) groups else ChargeRows.filterZone(groups, zoneTab)
    }
    val isFav = favorites?.contains(row.key) == true
    val isSub = subscriptions?.containsKey(row.key) == true
    val totalPorts = detail?.totalPorts?.takeIf { it > 0 } ?: row.totalPorts
    val freeTotal = detail?.freePorts ?: row.freePorts
    val chargingTotal = detail?.chargingPorts
        ?: if (connectors.connectors.isNotEmpty()) (counts["CHARGING"] ?: 0) else row.chargingPorts
    val offlineFaultTotal = if (connectors.connectors.isNotEmpty()) {
        (counts["OFFLINE"] ?: 0) + (counts["FAULT"] ?: 0) + (counts["UNKNOWN"] ?: 0)
    } else {
        maxOf(0, totalPorts - freeTotal - chargingTotal)
    }
    val jumpName = row.jumpName?.takeIf { it.isNotBlank() } ?: "对应小程序"
    val wxAppId = row.jumpAppId?.takeIf { it.isNotBlank() }.orEmpty()

    Column(modifier = Modifier.fillMaxSize()) {
        // 页头全宽出血，内部自带 16dp 横向内边距（见 CCPageHeader）
        CCPageHeader(
            title = row.name,
            subtitle = buildString {
                append(row.providerName)
                row.zoneLabel?.let { append(" · ").append(it) }
                append(" · ").append(row.distanceText)
            },
            onBack = onBack,
            onRefresh = onRefresh,
            refreshBusy = loading,
        )
        CCPullToRefresh(
            refreshing = loading,
            onRefresh = onRefresh,
            modifier = Modifier.weight(1f),
        ) {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(start = CCSpace.Side, end = CCSpace.Side, top = 6.dp, bottom = 16.dp),
                verticalArrangement = Arrangement.spacedBy(CCSpace.CardGap),
            ) {
            // ── cc-site-summary ────────────────────────────────────────
            item {
                CCCard(modifier = Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(start = 16.dp, end = 16.dp, top = 15.dp, bottom = 15.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        // `.cc-site-meta > .cc-row-head`：运营商签、快充签与距离贴左并排（ref-station-detail.jpg）
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            ProviderTag(row.provider)
                            if (row.provider == "isfdz") MetaPill("快充兼容")
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                                Icon(CCIcons.Pin, contentDescription = null, modifier = Modifier.size(12.dp), tint = grey)
                                Text(row.distanceText, fontSize = 12.sp, color = grey)
                            }
                        }
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(CCRadius.Thumb))
                                .background(if (dark) CCDarkColor.Ground else CCColor.Ground)
                                .padding(horizontal = 12.dp, vertical = 8.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text("${connectors.deviceCount.takeIf { it > 0 } ?: row.deviceCount} 台设备 · 共 $totalPorts 个充电口",
                                fontSize = 12.sp, color = slate)
                            detail?.generatedAt?.let {
                                val clock = clockOf(it)
                                if (clock.isNotEmpty()) Text("更新于 $clock", fontSize = 11.sp, color = grey)
                            }
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            SiteKpi("$freeTotal", "空闲可用", CCColor.Available,
                                CCColor.Available.copy(alpha = 0.11f), Modifier.weight(1f))
                            SiteKpi("$chargingTotal", "正在充电", CCColor.Charging,
                                CCColor.Charging.copy(alpha = 0.11f), Modifier.weight(1f))
                            SiteKpi("$offlineFaultTotal", "故障/离线", CCColor.Offline,
                                if (dark) CCDarkColor.Chip else CCColor.Chip, Modifier.weight(1f))
                        }
                    }
                }
            }
            // ── coverage / 加载提示（与 ChargersPage.tsx:840-845 一致：error 与 detail&&notice 独立展示）──
            if (error.isNotEmpty()) {
                item {
                    InfoBanner(
                        text = "$error。当前显示${if (detail != null) "上次详情" else "列表统计"}，请刷新重试。",
                    )
                }
            }
            if (detail != null && connectors.notice.isNotEmpty()) {
                item {
                    InfoBanner(text = connectors.notice)
                }
            }
            if (loading && detail == null) {
                item {
                    Text("正在获取实时插口数据…", fontSize = 11.sp, color = grey,
                        modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                        textAlign = TextAlign.Center)
                }
            }
            // ── cc-actions（必须 wrap，不能横向截断，app.css:4333；收藏楼栋为普通 chip，非橙边）──
            item {
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    ChargeChip(
                        label = when {
                            favorites == null -> "收藏未同步"
                            isFav -> "已收藏"
                            else -> "收藏楼栋"
                        },
                        onClick = onToggleFavorite,
                        selected = isFav,
                        enabled = !busy && favorites != null,
                        icon = CCIcons.Heart,
                    )
                    ChargeChip(
                        label = when {
                            notifyDisabled -> "提醒未启用"
                            subscriptions == null -> "提醒未同步"
                            isSub -> "已订阅提醒"
                            else -> "空了提醒我一次"
                        },
                        onClick = onToggleSubscribe,
                        selected = isSub,
                        enabled = !busy && subscriptions != null && !notifyDisabled,
                        icon = CCIcons.Bell,
                    )
                    ChargeChip(
                        label = "复制楼栋与设备号",
                        onClick = {
                            val text = "${row.rawName}（${row.providerName}）${row.stationIds.joinToString(" / ")}"
                            context.getSystemService(ClipboardManager::class.java)
                                .setPrimaryClip(ClipData.newPlainText("充电站点", text))
                            toast("已复制楼栋与设备号")
                        },
                        icon = CCIcons.Copy,
                    )
                    ChargeChip("高德步行导航", { navigateStation(context, row, amap = true, toast = toast) })
                    ChargeChip("百度步行导航", { navigateStation(context, row, amap = false, toast = toast) })
                }
            }
            if (connectors.connectors.isNotEmpty()) {
                // ── cc-legend（app.css:4098 border-radius: --ik-radius-picture）──
                item {
                    CCCard(modifier = Modifier.fillMaxWidth(), cornerRadius = CCRadius.Picture) {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 10.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            LegendDot(CCColor.Available, "空闲 (可扫码)")
                            LegendDot(CCColor.Charging, "占用中 · 柱高=时长")
                            LegendDot(CCColor.Offline, "故障/离线")
                        }
                    }
                }
                if (dual) {
                    item {
                        // 方位筛选：参考端 `ChargersPage.tsx:892` 的 LiquidSegmented（size=sm）
                        CCSegmented(
                            options = listOf(
                                "all" to "全部区域",
                                "north" to "北侧区",
                                "south" to "南侧区",
                            ),
                            selected = zoneTab,
                            onSelect = { zoneTab = it },
                            modifier = Modifier.fillMaxWidth(),
                            size = CCSegmentSize.Sm,
                            stationaryHighlight = chargeSegmentHighlight(dark),
                        )
                    }
                }
                items(visible, key = { "${it.stationId}:${it.connectors.firstOrNull()?.connectorId ?: ""}" }) { device ->
                    DevicePortCard(device = device, onOpenPort = onOpenPort)
                }
                item {
                    Text(
                        "共 ${connectors.connectors.size} 个插口 · 空闲 ${counts["AVAILABLE"] ?: 0} · 充电中 ${counts["CHARGING"] ?: 0} · " +
                            "故障 ${counts["FAULT"] ?: 0} · 离线 ${counts["OFFLINE"] ?: 0} · 点击任意插口查看 12 小时进度与单口提醒",
                        fontSize = 11.sp,
                        color = grey,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
            // ── cc-jump-card ───────────────────────────────────────────
            item {
                CCCard(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 15.dp).fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text("去扫码充电", fontWeight = FontWeight.SemiBold, fontSize = 14.sp, color = ink)
                            Text(
                                "在 $jumpName 小程序扫码",
                                fontSize = 11.sp,
                                color = grey,
                                modifier = Modifier.padding(top = 3.dp),
                            )
                        }
                        if (wxAppId.isNotEmpty()) {
                            ChargeSoftButton(
                                text = "打开小程序",
                                icon = CCIcons.External,
                                fullWidth = false,
                                onClick = {
                                    onTrackProviderJump(jumpName)
                                    openMiniProgram(context, wxAppId, jumpName, toast)
                                },
                            )
                        } else {
                            Text("请到 $jumpName 小程序扫码", fontSize = 11.sp, color = grey)
                        }
                    }
                }
            }
        }
        }
    }
}

/**
 * 站点步行导航 —— 与参考端 `DetailView.navigate`（`ChargersPage.tsx:744-752`）同口径：
 * 先解析 WGS-84 坐标（实测标定 → 后端纠偏兜底），再按校区全名拼深链；
 * 无坐标时走关键词搜索，绝不伪造坐标。
 */
private fun navigateStation(
    context: android.content.Context,
    row: ChargeRows.Row,
    amap: Boolean,
    toast: (String) -> Unit,
) {
    val campus = CampusMapPois.detectCampusFromText(row.rawName.ifBlank { row.name })
        ?: CampusMapPois.CAMPUS_KAIYUAN
    val center = ChargeCore.resolveStationCoord(
        row.name,
        row.lng,
        row.lat,
        CampusMapPois.ALL_CALIBRATED_CHARGER_CENTERS,
    )
    val targetName = row.name
    val appUrl = if (amap) {
        CampusMapPois.amapAppUrl(targetName, center, campus)
    } else {
        CampusMapPois.baiduAppUrl(targetName, center, campus)
    }
    val webUrl = if (amap) {
        CampusMapPois.externalNavUrl(targetName, center, campus)
    } else {
        CampusMapPois.baiduWebNavUrl(targetName, center, campus)
    }
    val pkg = if (amap) "com.autonavi.minimap" else "com.baidu.BaiduMap"
    val opened = runCatching {
        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(appUrl)).setPackage(pkg))
        true
    }.getOrDefault(false)
    if (!opened) {
        runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(webUrl))) }
            .onFailure { toast("无法打开地图，请复制楼栋名搜索") }
    }
}

/** 打开对应小程序（`ChargersPage.tsx:731-744`）：无 appId / 打不开时提示到微信内搜索扫码。 */
private fun openMiniProgram(context: android.content.Context, appId: String, jumpName: String, toast: (String) -> Unit) {
    val uri = "weixin://dl/business/?appid=$appId"
    val opened = cn.edu.haust.campusassistant.util.ExternalLinks.open(context, uri)
    if (!opened) toast("请在微信内搜索「$jumpName」并扫码")
}

/**
 * 设备卡（`PortBarGrid`）：每台设备一张，插口柱按实时状态着色，
 * 柱高 = 已充时长 / 12h（充电中），空闲/故障/离线满格或标记。
 */
@Composable
private fun DevicePortCard(device: ChargeRows.DeviceGroup, onOpenPort: (String, String) -> Unit) {
    val dark = LocalIsDark.current
    val ink = if (dark) CCDarkColor.Ink else CCColor.Ink
    val grey = if (dark) CCDarkColor.Grey else CCColor.Grey
    val track = if (dark) CCDarkColor.ChipGround else CCColor.ChipGround
    val compact = device.connectors.size < 6
    CCCard(modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(start = 14.dp, end = 14.dp, top = 14.dp, bottom = 12.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(bottom = 10.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(device.stationId, fontWeight = FontWeight.Bold, fontSize = 15.sp, color = ink,
                        maxLines = 1, overflow = TextOverflow.Ellipsis)
                    device.zone?.let { MetaPill(if (it == "north") "北侧区" else if (it == "south") "南侧区" else it) }
                }
                Surface(
                    color = if (device.free > 0) CCColor.Available.copy(alpha = 0.13f) else (if (dark) CCDarkColor.Chip else CCColor.Chip),
                    shape = RoundedCornerShape(6.dp),
                ) {
                    Text(
                        device.badge,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = if (device.free > 0) CCColor.Available else CCColor.Offline,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                    )
                }
            }
            // `.cc-port-grid`：ground 底 + 1px hairline 边框 + 圆角 13 + padding 10/8；
            // 默认 10 列（compact 5 列），gap 8px 4px。卡片位于外层 LazyColumn，不能嵌套 Lazy 网格。
            val columns = if (compact) 5 else 10
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(CCRadius.Picture))
                    .background(if (dark) CCDarkColor.Ground else CCColor.Ground)
                    .border(1.dp, if (dark) CCDarkColor.Hairline else CCColor.Hairline, RoundedCornerShape(CCRadius.Picture))
                    .padding(horizontal = 8.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                device.connectors.chunked(columns).forEach { line ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        line.forEach { c ->
                            Box(Modifier.weight(1f)) {
                                PortColumn(connector = c, track = track, onOpen = { onOpenPort(device.stationId, c.connectorId) })
                            }
                        }
                        repeat(columns - line.size) { Spacer(Modifier.weight(1f)) }
                    }
                }
            }
            Row(
                modifier = Modifier.fillMaxWidth().padding(top = 9.dp, start = 2.dp, end = 2.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    Icon(CCIcons.Clock, contentDescription = null, modifier = Modifier.size(12.dp), tint = grey)
                    Text(device.footText(), fontSize = 11.sp, color = grey, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                val rec = device.recommend()
                if (rec.isNotEmpty()) {
                    Text("推荐 $rec 号", fontSize = 11.sp, color = CCColor.Available, fontWeight = FontWeight.SemiBold)
                }
            }
        }
    }
}

@Composable
private fun PortColumn(
    connector: ChargeCore.ConnectorRef,
    track: Color,
    onOpen: () -> Unit,
) {
    val dark = LocalIsDark.current
    val haptics = LocalHaptics.current
    val springEasing = remember {
        CubicBezierEasing(CCMotion.SPRING_X1, CCMotion.SPRING_Y1, CCMotion.SPRING_X2, CCMotion.SPRING_Y2)
    }
    val status = ChargeCore.normalizeStatus(connector.status)
    val color = when (status) {
        "AVAILABLE" -> CCColor.Available
        "CHARGING" -> CCColor.Charging
        "FAULT" -> CCColor.Fault
        "OFFLINE" -> CCColor.Offline
        else -> CCColor.Offline
    }
    val fill = when (status) {
        "CHARGING" -> ChargeCore.capProgress(connector.elapsedMinutes).coerceAtLeast(10f) / 100f
        else -> 1f
    }
    val animatedFill by animateFloatAsState(
        targetValue = fill.coerceIn(0.10f, 1f),
        animationSpec = tween(durationMillis = 350, easing = springEasing),
        label = "port-col-fill",
    )
    val label = ChargeCore.pinLabel(connector.connectorId)
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(6.dp))
            .clickablePressable {
                haptics.light()
                onOpen()
            }
            .padding(vertical = 2.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Box(
            modifier = Modifier
                .widthIn(max = 18.dp)
                .fillMaxWidth()
                .height(44.dp)
                .clip(RoundedCornerShape(5.dp))
                .background(track),
            contentAlignment = Alignment.BottomCenter,
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .fillMaxHeight(animatedFill)
                    .clip(RoundedCornerShape(4.dp))
                    .background(color),
                contentAlignment = Alignment.Center,
            ) {
                if (status == "FAULT") {
                    Text("!", color = Color.White, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                } else if (status != "AVAILABLE" && status != "CHARGING") {
                    Text("×", color = Color.White, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                }
            }
        }
        Text(
            label,
            fontSize = 10.sp,
            lineHeight = 12.sp,
            fontWeight = if (status == "AVAILABLE") FontWeight.Bold else FontWeight.Normal,
            color = if (status == "AVAILABLE") CCColor.Available else (if (dark) CCDarkColor.Grey else CCColor.Grey),
            maxLines = 1,
        )
    }
}

// ══════════════════════════════════════════════════════════════════════════
//  单口详情（`PortDetailView`，ChargersPage.tsx:285-618）
// ══════════════════════════════════════════════════════════════════════════

@Composable
internal fun PortDetailScreenV2(
    row: ChargeRows.Row,
    deviceId: String,
    connector: ChargeCore.ConnectorRef,
    subscriptions: Map<String, String>?,
    notifyDisabled: Boolean,
    busy: Boolean = false,
    refreshing: Boolean = false,
    liveStatus: ChargeLiveIsland.Status,
    liveBusy: Boolean,
    onBack: () -> Unit,
    onRefresh: () -> Unit,
    onTogglePortNotify: () -> Unit,
    onToggleLive: () -> Unit,
    onOpenPromotedGuide: () -> Unit,
    onTrackProviderJump: (String) -> Unit = {},
    toast: (String) -> Unit,
) {
    val context = LocalContext.current
    val dark = LocalIsDark.current
    val ink = if (dark) CCDarkColor.Ink else CCColor.Ink
    val grey = if (dark) CCDarkColor.Grey else CCColor.Grey
    val slate = if (dark) CCDarkColor.Slate else CCColor.Slate
    val ground = if (dark) CCDarkColor.Ground else CCColor.Ground
    val chip = if (dark) CCDarkColor.Chip else CCColor.Chip
    val hairline = if (dark) CCDarkColor.Hairline else CCColor.Hairline
    val status = ChargeCore.normalizeStatus(connector.status)
    val isFree = status == "AVAILABLE"
    val isCharging = status == "CHARGING"
    val portNo = ChargeCore.pinLabel(connector.connectorId)
    // describeCharge 缺 elapsedMinutes 时回退 chargingSince（参考端 charge-core.ts:199-234）
    val charge = ChargeCore.describeCharge(
        connector.elapsedMinutes,
        chargingSinceMillis = ChargeCore.parseChargingSinceMillis(connector.chargingSince),
    )
    val sinceClock = ChargeCore.chargingSinceClock(connector.chargingSince)
    val portKey = ChargeCore.notifyPortKeyOf(row.provider, deviceId, connector.connectorId)
    val isPortSubscribed = portKey.isNotEmpty() && subscriptions?.containsKey(portKey) == true
    val isLive = liveStatus.liveActive && ChargeLiveIsland.isSameTarget(
        liveStatus.liveTarget?.key,
        appTarget(deviceId, connector.connectorId, row),
    )
    val liveSupported = liveStatus.supported
    val needPromoted = liveSupported && liveStatus.supportsPromotedCapsule && !liveStatus.promotedAllowed
    val statusLabel = ChargeCore.STATUS_LABELS[status] ?: "未知"
    val statusColor = when (status) {
        "AVAILABLE" -> CCColor.Available
        "CHARGING" -> CCColor.Charging
        "FAULT" -> CCColor.Fault
        "OFFLINE" -> CCColor.Offline
        else -> CCColor.Unknown
    }
    val jumpName = row.jumpName?.takeIf { it.isNotBlank() } ?: "对应小程序"
    val hasWxAppId = !row.jumpAppId.isNullOrBlank()

    Column(modifier = Modifier.fillMaxSize()) {
        // 页头全宽出血，内部自带 16dp 横向内边距（见 CCPageHeader）
        CCPageHeader(
            title = if (isFree) "空闲可用" else if (isCharging) "充电详情" else "插口详情",
            subtitle = "$deviceId · $portNo 号口",
            onBack = onBack,
            onRefresh = onRefresh,
            refreshBusy = refreshing,
        )
        CCPullToRefresh(
            refreshing = refreshing,
            onRefresh = onRefresh,
            modifier = Modifier.weight(1f),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = CCSpace.Side)
                    .padding(top = 6.dp, bottom = 16.dp),
                verticalArrangement = Arrangement.spacedBy(CCSpace.CardGap),
            ) {
            // ── cc-port-strip ─────────────────────────────────────────
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                ChargeStatusPill("校园充电实时同步", chip, slate, dot = CCColor.Available, pulse = true)
                val pillBg = when (status) {
                    "AVAILABLE" -> CCColor.Available.copy(alpha = 0.13f)
                    "CHARGING" -> CCColor.Charging.copy(alpha = 0.13f)
                    "FAULT" -> CCColor.Fault.copy(alpha = 0.13f)
                    else -> chip
                }
                val pillFg = when (status) {
                    "AVAILABLE", "CHARGING", "FAULT" -> statusColor
                    else -> CCColor.Offline
                }
                ChargeStatusPill(statusLabel, pillBg, pillFg, dot = statusColor)
            }

            // ── cc-port-hero：整页只有这一张 hero 卡（ChargersPage.tsx:422-609）──
            CCCard(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 18.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text("$deviceId · $portNo 号口", fontWeight = FontWeight.Bold, fontSize = 19.sp, color = ink)
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Box(Modifier.size(8.dp).clip(CircleShape).background(statusColor))
                            Text("${row.providerName} · ${row.name}", fontSize = 12.sp, color = grey)
                        }
                    }

                    // ── cc-state-box ──────────────────────────────────────
                    when {
                        isFree -> {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(CCRadius.Tile))
                                    .background(CCColor.Available.copy(alpha = 0.10f))
                                    .padding(14.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Box(
                                        Modifier.size(14.dp).background(CCColor.Available.copy(alpha = .22f), CircleShape),
                                        contentAlignment = Alignment.Center,
                                    ) { Box(Modifier.size(8.dp).background(CCColor.Available, CircleShape)) }
                                    Text("空闲可用", color = CCColor.Available, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                                }
                                MetaPill("插枪后扫码启动")
                            }
                        }
                        isCharging -> {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(CCRadius.Tile))
                                    .background(ground)
                                    .border(1.dp, hairline, RoundedCornerShape(CCRadius.Tile))
                                    .padding(14.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        Box(Modifier.size(8.dp).clip(CircleShape).background(CCColor.Charging))
                                        Text("正在充电中", color = ink, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                                    }
                                    Box(
                                        Modifier.clip(CircleShape).background(chip).padding(horizontal = 9.dp, vertical = 2.dp),
                                    ) {
                                        Text(if (charge.minutes != null) charge.elapsed else "时长未知",
                                            fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = ink)
                                    }
                                }
                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Text(
                                        if (charge.minutes != null) charge.elapsed else "时长未知",
                                        fontSize = 22.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = if (charge.overtime) CCColor.Fault else CCColor.Available,
                                        modifier = Modifier.alignByBaseline(),
                                    )
                                    Text(
                                        "/ 12 小时",
                                        fontSize = 12.sp,
                                        color = grey,
                                        modifier = Modifier.alignByBaseline(),
                                    )
                                }
                                Text(
                                    charge.sub,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = if (charge.overtime) CCColor.Fault else CCColor.Available,
                                )
                                OccTrack(
                                    fraction = ChargeCore.capProgress(charge.minutes) / 100f,
                                    tone = if (charge.overtime) "full" else "free",
                                    track = if (dark) CCDarkColor.ChipGround else CCColor.ChipGround,
                                )
                                Row(
                                    Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Text(
                                        "已走 ${charge.percent}%（按预计 12 小时算）",
                                        fontSize = 11.sp,
                                        color = grey,
                                        modifier = Modifier.weight(1f),
                                    )
                                    Text(
                                        "预计最多充 12 小时",
                                        fontSize = 11.sp,
                                        color = grey,
                                        textAlign = TextAlign.End,
                                    )
                                }
                            }
                        }
                        else -> {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(CCRadius.Tile))
                                    .background(chip)
                                    .padding(14.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Box(Modifier.size(8.dp).clip(CircleShape).background(statusColor))
                                Text("$statusLabel · 暂不可用", color = slate, fontWeight = FontWeight.SemiBold, fontSize = 15.sp)
                            }
                        }
                    }

                    // ── cc-port-notify（单口提醒）─────────────────────────
                    NotifyRow(
                        title = if (isPortSubscribed) "已盯着这个充电口" else "这个口空了提醒我一次",
                        hint = if (isPortSubscribed) "该插口变为可用时会发应用内通知" else "单口空闲监测 · 实时同步至自建后端",
                    ) {
                        val label = when {
                            notifyDisabled -> "提醒未启用"
                            subscriptions == null -> "未同步"
                            isPortSubscribed -> "取消提醒"
                            else -> "提醒我一次"
                        }
                        ChargeChip(
                            label = label,
                            onClick = onTogglePortNotify,
                            selected = isPortSubscribed,
                            enabled = !busy && !notifyDisabled && subscriptions != null && portKey.isNotEmpty(),
                            icon = CCIcons.Bell,
                        )
                    }

                    // ── cc-port-notify（灵动岛；仅设备支持时）─────────────
                    if (liveSupported) {
                        NotifyRow(
                            title = if (isLive) "灵动岛充电实况运行中" else "灵动岛实况跟踪",
                            hint = ChargeLiveIsland.liveHint(liveStatus, isLive),
                        ) {
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                                if (isLive && needPromoted) {
                                    ChargeChip("胶囊权限", onOpenPromotedGuide, enabled = !liveBusy)
                                }
                                ChargeChip(
                                    label = ChargeLiveIsland.liveToggleLabel(liveStatus, isLive, liveBusy),
                                    onClick = onToggleLive,
                                    selected = isLive,
                                    enabled = !liveBusy,
                                    icon = CCIcons.Bolt,
                                )
                            }
                        }
                    }

                    // ── cc-telemetry-grid：两张等高 metric-box ────────────
                    Row(
                        Modifier.fillMaxWidth().height(IntrinsicSize.Max),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        MetricBox(
                            title = "实时功率",
                            value = formatPowerWatts(connector.power),
                            unit = "W",
                            hint = if (connector.power != null) "平台实时回传" else "平台未提供实时功率",
                            modifier = Modifier.weight(1f).fillMaxHeight(),
                        )
                        MetricBox(
                            title = "起充参考",
                            value = sinceClock.ifEmpty { statusLabel },
                            unit = "",
                            hint = if (sinceClock.isNotEmpty()) "采集器记录起充时刻" else "以现场设备指示灯为准",
                            modifier = Modifier.weight(1f).fillMaxHeight(),
                        )
                    }

                    // ── cc-kv-list ────────────────────────────────────────
                    ChargeInset(
                        modifier = Modifier.fillMaxWidth(),
                        roundness = CCRadius.Picture,
                        color = ground,
                        padding = PaddingValues(horizontal = 12.dp, vertical = 2.dp),
                        gap = 0.dp,
                    ) {
                        KvRow("端口编号", "$portNo 号口")
                        KvDivider(hairline)
                        KvRow("所属设备", deviceId)
                        KvDivider(hairline)
                        KvRow("已充时长", if (isCharging) ChargeCore.elapsedLabel(charge.minutes) else "未在充电")
                        KvDivider(hairline)
                        KvRow("所属站点", "${row.name}（${row.providerName}）")
                    }

                    // ── cc-port-cta：全宽主按钮（仅 jumpAppId 存在）+ 全宽次按钮 ──
                    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (hasWxAppId) {
                            ChargePrimaryCta("打开「$jumpName」去扫码") {
                                val appId = row.jumpAppId.orEmpty()
                                onTrackProviderJump(jumpName)
                                openMiniProgram(context, appId, jumpName, toast)
                            }
                        }
                        ChargeSoftButton(
                            text = "复制设备与插口号",
                            icon = CCIcons.Copy,
                            onClick = {
                                val text = "${row.rawName}（${row.providerName}）设备 $deviceId · $portNo 号口"
                                context.getSystemService(ClipboardManager::class.java)
                                    .setPrimaryClip(ClipData.newPlainText("充电插口", text))
                                toast("已复制设备与插口号")
                            },
                        )
                    }
                }
            }

            // ── cc-note-card（独立卡）──────────────────────────────────
            CCCard(modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.padding(horizontal = 16.dp, vertical = 14.dp)) {
                    Text("数据与时长说明", fontWeight = FontWeight.SemiBold, fontSize = 13.sp, color = ink,
                        modifier = Modifier.padding(bottom = 6.dp))
                    Text(
                        "已充时长由后端采集器按实际占用推算。「预计最多充 12 小时」为参考上界，实际拔枪时间可能更早，超过 12 小时的记录如实展示。",
                        fontSize = 12.sp,
                        color = grey,
                        lineHeight = 20.sp,
                    )
                }
            }
        }
        }
    }
}

@Composable
private fun NotifyRow(
    title: String,
    hint: String,
    trailing: @Composable () -> Unit,
) {
    val dark = LocalIsDark.current
    val ink = if (dark) CCDarkColor.Ink else CCColor.Ink
    val grey = if (dark) CCDarkColor.Grey else CCColor.Grey
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(CCRadius.Picture))
            .background(if (dark) CCDarkColor.Ground else CCColor.Ground)
            .border(1.dp, if (dark) CCDarkColor.Hairline else CCColor.Hairline, RoundedCornerShape(CCRadius.Picture))
            .padding(12.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(title, fontWeight = FontWeight.SemiBold, fontSize = 13.sp, color = ink)
            Text(hint, fontSize = 11.sp, color = grey, lineHeight = 16.sp)
        }
        trailing()
    }
}

@Composable
private fun KvDivider(color: Color) {
    Box(Modifier.fillMaxWidth().height(1.dp).background(color))
}

/** 使用参考端 .cc-port-primary 的品牌底色，保留宽胶囊和闪电图标。 */
@Composable
private fun ChargePrimaryCta(text: String, onClick: () -> Unit) {
    val dark = LocalIsDark.current
    val haptics = LocalHaptics.current
    val shape = RoundedCornerShape(CCRadius.Full)
    val fg = if (dark) CCDarkColor.BrandInk else Color.White
    val brand = if (dark) CCDarkColor.Iris else CCColor.Iris
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(48.dp)
            .shadow(
                6.dp,
                shape,
                ambientColor = brand.copy(alpha = 0.26f),
                spotColor = brand.copy(alpha = 0.26f),
            )
            .clip(shape)
            .background(brand)
            .clickablePressable(targetScale = 0.968f) {
                haptics.light()
                onClick()
            },
        contentAlignment = Alignment.Center,
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Icon(CCIcons.Bolt, contentDescription = null, modifier = Modifier.size(16.dp), tint = fg)
            Text(text, color = fg, fontSize = 15.sp, fontWeight = FontWeight(650))
        }
    }
}

/** 当前监控目标键（`app.chargeLiveTarget` → `ChargeLiveIsland.Key`）。 */
private fun appTarget(deviceId: String, connectorId: String, row: ChargeRows.Row): ChargeLiveIsland.Key =
    ChargeLiveIsland.Key(row.provider, deviceId, connectorId)

// ══════════════════════════════════════════════════════════════════════════
//  小部件
// ══════════════════════════════════════════════════════════════════════════

private val PROVIDER_CODES = listOf("zzsx", "cdz", "leyaoyao", "isfdz")

private fun occupancyTone(row: ChargeRows.Row): String = when {
    row.totalPorts <= 0 -> "offline"
    row.full || row.freePorts <= 0 -> "full"
    row.occupancyPercent >= 90 -> "high"
    else -> "free"
}

private fun toneColor(tone: String): Color = when (tone) {
    "full" -> CCColor.Fault
    "high" -> CCColor.Charging
    "offline" -> CCColor.Offline
    else -> CCColor.Available
}

@Composable
private fun ProviderTag(provider: String) {
    val (fg, bg) = when (provider) {
        "zzsx" -> CCColor.Available to CCColor.Available.copy(alpha = 0.13f)
        "leyaoyao", "lyy" -> CCThemeColor.iris to CCThemeColor.irisTint
        "isfdz" -> CCColor.Charging to CCColor.Charging.copy(alpha = 0.14f)
        else -> CCThemeColor.slate to CCThemeColor.chip
    }
    Surface(color = bg, shape = RoundedCornerShape(6.dp)) {
        Text(
            ChargeCore.providerLabel(provider),
            color = fg,
            fontSize = 11.sp,
            lineHeight = 16.sp,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
        )
    }
}

@Composable
private fun MetaPill(text: String) {
    val dark = LocalIsDark.current
    Surface(
        color = if (dark) CCDarkColor.Chip else CCColor.Chip,
        shape = RoundedCornerShape(6.dp),
    ) {
        Text(
            text,
            color = if (dark) CCDarkColor.Slate else CCColor.Slate,
            fontSize = 11.sp,
            lineHeight = 16.sp,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
        )
    }
}

@Composable
private fun OccTrack(percent: Int, tone: String, track: Color) {
    OccTrack(fraction = percent.coerceIn(0, 100) / 100f, tone = tone, track = track)
}

@Composable
private fun OccTrack(fraction: Float, tone: String, track: Color) {
    val springEasing = remember {
        CubicBezierEasing(CCMotion.SPRING_X1, CCMotion.SPRING_Y1, CCMotion.SPRING_X2, CCMotion.SPRING_Y2)
    }
    val animatedFraction by animateFloatAsState(
        targetValue = fraction.coerceIn(0f, 1f),
        animationSpec = tween(durationMillis = 350, easing = springEasing),
        label = "occ-track",
    )
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(6.dp)
            .clip(RoundedCornerShape(CCRadius.Full))
            .background(track),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth(animatedFraction)
                .height(6.dp)
                .clip(RoundedCornerShape(CCRadius.Full))
                .background(toneColor(tone)),
        )
    }
}

internal fun formatPowerWatts(power: Double?): String {
    if (power == null || !power.isFinite()) return "—"
    val rounded = power.toLong()
    return if (power == rounded.toDouble()) rounded.toString() else power.toString()
}

@Composable
private fun FootButton(
    label: String,
    active: Boolean,
    enabled: Boolean,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    modifier: Modifier = Modifier,
    activeColor: Color = CCColor.Charging,
    onClick: () -> Unit,
) {
    val dark = LocalIsDark.current
    val haptics = LocalHaptics.current
    val color = when {
        !enabled -> (if (dark) CCDarkColor.Faint else CCColor.Faint)
        active -> activeColor
        else -> if (dark) CCDarkColor.Slate else CCColor.Slate
    }
    Row(
        modifier = modifier
            .heightIn(min = 42.dp)
            .alpha(if (enabled) 1f else 0.48f)
            .clickablePressable(enabled = enabled) {
                haptics.light()
                onClick()
            }
            .padding(horizontal = 10.dp, vertical = 10.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, contentDescription = null, modifier = Modifier.size(14.dp), tint = color)
        Spacer(Modifier.width(6.dp))
        Text(label, fontSize = 12.sp, color = color, fontWeight = if (active) FontWeight.SemiBold else FontWeight.Medium)
    }
}

@Composable
private fun KpiCard(value: String, label: String, valueColor: Color, labelColor: Color, modifier: Modifier) {
    CCCard(modifier = modifier, cornerRadius = CCRadius.Tile) {
        Column(
            modifier = Modifier.fillMaxWidth().heightIn(min = 66.dp).padding(vertical = 12.dp, horizontal = 6.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(3.dp, Alignment.CenterVertically),
        ) {
            Text(
                value,
                fontSize = 21.sp,
                lineHeight = 24.sp,
                fontWeight = FontWeight.Bold,
                color = valueColor,
                style = TextStyle(fontFeatureSettings = "tnum"),
            )
            Text(label, fontSize = 11.sp, lineHeight = 15.sp, color = labelColor)
        }
    }
}

@Composable
private fun SiteKpi(value: String, label: String, valueColor: Color, bg: Color, modifier: Modifier) {
    val slate = if (LocalIsDark.current) CCDarkColor.Slate else CCColor.Slate
    Surface(color = bg, shape = RoundedCornerShape(CCRadius.Picture), modifier = modifier) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(vertical = 11.dp, horizontal = 6.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(3.dp),
        ) {
            Text(
                value,
                fontSize = 24.sp,
                lineHeight = 26.sp,
                fontWeight = FontWeight.Bold,
                color = valueColor,
                style = TextStyle(fontFeatureSettings = "tnum"),
            )
            Text(label, fontSize = 11.sp, color = slate)
        }
    }
}

@Composable
private fun InfoBanner(text: String, tone: Color? = null) {
    val dark = LocalIsDark.current
    SolidCard(modifier = Modifier.fillMaxWidth()) {
        Text(
            text,
            modifier = Modifier.fillMaxWidth().padding(14.dp),
            fontSize = 13.sp,
            color = tone ?: if (dark) CCDarkColor.Slate else CCColor.Slate,
            lineHeight = 21.sp,
        )
    }
}

@Composable
private fun ChargePulse(color: Color) {
    Box(
        Modifier.size(14.dp).background(color.copy(alpha = .22f), CircleShape),
        contentAlignment = Alignment.Center,
    ) { Box(Modifier.size(8.dp).background(color, CircleShape)) }
}

@Composable
private fun ChargeListBanner(icon: ImageVector, title: String, text: String, tint: Color, open: () -> Unit) {
    val dark = LocalIsDark.current
    val haptics = LocalHaptics.current
    val fg = if (dark) CCDarkColor.Ink else CCColor.Ink
    val bg = androidx.compose.ui.graphics.lerp(if (dark) CCDarkColor.Card else CCColor.Card, tint, .1f)
    val shape = RoundedCornerShape(CCRadius.Card)
    Row(
        Modifier.fillMaxWidth().clip(shape).background(bg).border(1.dp, tint.copy(alpha = .24f), shape)
            .clickablePressable {
                haptics.light()
                open()
            }.padding(horizontal = 14.dp, vertical = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(30.dp).background(tint, CircleShape), contentAlignment = Alignment.Center) {
            Icon(icon, null, Modifier.size(16.dp), tint = Color.White)
        }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(title, color = fg, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
            Text(text, color = tint, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Icon(CCIcons.Arrow, null, Modifier.size(15.dp), tint = tint)
    }
}

@Composable
private fun LegendDot(color: Color, text: String) {
    val dark = LocalIsDark.current
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        Box(Modifier.size(8.dp).clip(CircleShape).background(color))
        Text(text, fontSize = 11.sp, color = if (dark) CCDarkColor.Slate else CCColor.Slate)
    }
}

/** `.cc-metric-box`（app.css:4283-4292）：ground 底 + 1px hairline 边框 + 12 padding + 13 圆角。 */
@Composable
private fun MetricBox(title: String, value: String, unit: String, hint: String, modifier: Modifier) {
    val dark = LocalIsDark.current
    val ink = if (dark) CCDarkColor.Ink else CCColor.Ink
    val grey = if (dark) CCDarkColor.Grey else CCColor.Grey
    val shape = RoundedCornerShape(CCRadius.Picture)
    Column(
        modifier = modifier
            .clip(shape)
            .background(if (dark) CCDarkColor.Ground else CCColor.Ground)
            .border(1.dp, if (dark) CCDarkColor.Hairline else CCColor.Hairline, shape)
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Text(title, fontSize = 11.sp, color = grey)
        Row(verticalAlignment = Alignment.Bottom) {
            Text(
                value,
                fontSize = 20.sp,
                fontWeight = FontWeight.Bold,
                color = ink,
                style = TextStyle(fontFeatureSettings = "tnum"),
            )
            if (unit.isNotEmpty()) Text(" $unit", fontSize = 12.sp, fontWeight = FontWeight.Medium, color = grey)
        }
        Text(hint, fontSize = 11.sp, color = grey)
    }
}

/** `.cc-kv-row`（app.css:4304-4314）：上下 10dp、左灰右墨、右值右对齐可换行。 */
@Composable
private fun KvRow(label: String, value: String) {
    val dark = LocalIsDark.current
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 10.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, fontSize = 13.sp, color = if (dark) CCDarkColor.Grey else CCColor.Grey)
        Text(
            value,
            fontSize = 13.sp,
            color = if (dark) CCDarkColor.Ink else CCColor.Ink,
            fontWeight = FontWeight.Medium,
            textAlign = TextAlign.End,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f).padding(start = 12.dp),
        )
    }
}

/**
 * 引导弹窗状态 —— 对齐参考端 `ChargeGuideModalState` 的 4 种（`ChargersPage.tsx:1307-1447`）：
 * - [BackgroundPoll]：订阅成功但后台轮询未开，带站点名插值（`stationLabel` 可空）
 * - [SubscribePort]：订阅了**正在充电的单口** → 引导同步开灵动岛（`subscribe_port`）
 * - [Permission]：缺系统通知权限（`reason` = `bg` / `live`）
 * - [Promoted]：API 36+ 未允许实况胶囊（`live_promoted`）
 */
private sealed class GuideState {
    data class BackgroundPoll(val stationLabel: String? = null) : GuideState()
    data class SubscribePort(
        val input: ChargeLiveIsland.StartInput,
        val portLabel: String,
        val stationLabel: String,
    ) : GuideState()
    data class Permission(val reason: String = "live") : GuideState()
    data object Promoted : GuideState()
}

/**
 * 引导弹窗 —— 结构对齐参考端 `Modal` + `.cc-guide-list`：
 * 标题 / 正文 / 两行键值卡（左灰标签、右粗值）/ 纵向按钮组。
 */
@Composable
private fun GuideDialog(
    state: GuideState?,
    liveStatus: ChargeLiveIsland.Status,
    liveBusy: Boolean,
    onDismiss: () -> Unit,
    onEnableBackgroundPoll: () -> Unit,
    onOpenNotificationSettings: () -> Unit,
    onOpenPromotedSettings: () -> Unit,
    onStartLiveIsland: (ChargeLiveIsland.StartInput, String) -> Unit,
) {
    if (state == null) return
    val dark = LocalIsDark.current
    val grey = if (dark) CCDarkColor.Grey else CCColor.Grey
    val notifReady = liveStatus.notificationsEnabled && liveStatus.permissionGranted
    val title = when (state) {
        is GuideState.BackgroundPoll -> "开启后台空闲提醒"
        is GuideState.SubscribePort -> "同步开启充电灵动岛？"
        is GuideState.Permission -> "需要开启系统通知权限"
        GuideState.Promoted -> "开启 Android 16 实况胶囊"
    }

    CCModal(
        title = title,
        onClose = onDismiss,
    ) { requestDismiss ->
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            when (state) {
                is GuideState.BackgroundPoll -> {
                    Text(
                        text = "已订阅" +
                            (state.stationLabel?.takeIf { it.isNotBlank() }?.let { "「$it」" } ?: "") +
                            "空闲提醒。当前仅在打开应用时每 60 秒检查，切出应用后将无法自动收到提醒。",
                        fontSize = 14.sp,
                        lineHeight = 24.sp,
                        color = grey,
                    )
                    GuideList(
                        listOf(
                            "系统通知权限" to if (notifReady) "已开启" else "待授权",
                            "后台空闲轮询" to "每 15 分钟自动检查",
                        ),
                    )
                    Text(
                        "提示：如果需要更及时（每 5 分钟）并展示状态栏进度，可点进任意充电中的插口开启「灵动岛实况」。",
                        fontSize = 12.sp,
                        lineHeight = 19.sp,
                        color = grey,
                    )
                    GuideActions {
                        GuidePrimary(
                            if (liveBusy) "正在开启…" else "立即开启后台轮询",
                            enabled = !liveBusy,
                            onClick = onEnableBackgroundPoll,
                        )
                        GuideSecondary("暂不开启", onClick = requestDismiss)
                    }
                }
                is GuideState.SubscribePort -> {
                    val bgOff = !liveStatus.backgroundPollEnabled
                    Text(
                        text = "已订阅「${state.stationLabel} · ${state.portLabel} 号口」的空闲提醒。该口当前正在充电，建议同步开启灵动岛实况：",
                        fontSize = 14.sp,
                        lineHeight = 24.sp,
                        color = grey,
                    )
                    GuideList(
                        listOf(
                            "实况展示" to if (liveStatus.supportsPromotedCapsule) "Android 16 实况胶囊 + 进度条" else "通知栏常驻进度条",
                            "检测频率" to "每 5 分钟查一次，空闲后自动提醒并关闭",
                        ),
                    )
                    GuideActions {
                        GuidePrimary(
                            if (liveBusy) "正在启动…" else "开启灵动岛实况（推荐）",
                            enabled = !liveBusy,
                            onClick = { onStartLiveIsland(state.input, state.portLabel) },
                        )
                        if (bgOff) {
                            GuideSecondary(
                                if (liveBusy) "正在开启…" else "仅开启 15 分钟后台轮询",
                                enabled = !liveBusy,
                                onClick = onEnableBackgroundPoll,
                            )
                        }
                        GuideSecondary("暂不开启", onClick = requestDismiss)
                    }
                }
                is GuideState.Permission -> {
                    Text(
                        text = if (state.reason == "bg") {
                            "后台空闲提醒需要系统通知权限，才能在发现空口时及时推送到通知栏。"
                        } else {
                            "充电灵动岛实况依赖系统通知权限在状态栏与通知栏展示实时充电进度。"
                        },
                        fontSize = 14.sp,
                        lineHeight = 24.sp,
                        color = grey,
                    )
                    Text(
                        "请在跳转后的系统设置中打开「允许通知」，返回后再次点击即可生效。",
                        fontSize = 12.sp,
                        lineHeight = 19.sp,
                        color = grey,
                    )
                    GuideActions {
                        GuidePrimary("前往系统通知设置", onClick = {
                            requestDismiss()
                            onOpenNotificationSettings()
                        })
                        GuideSecondary("稍后再说", onClick = requestDismiss)
                    }
                }
                GuideState.Promoted -> {
                    Text(
                        "充电实况已在通知栏启动。如需在切回桌面或其他应用时于顶部状态栏显示实况胶囊，请在系统设置中允许本应用的「实况通知 / 实时更新」权限。",
                        fontSize = 14.sp,
                        lineHeight = 24.sp,
                        color = grey,
                    )
                    GuideActions {
                        GuidePrimary("去开启实况胶囊权限", onClick = {
                            requestDismiss()
                            onOpenPromotedSettings()
                        })
                        GuideSecondary("知道了", onClick = requestDismiss)
                    }
                }
            }
        }
    }
}

@Composable
private fun GuideList(rows: List<Pair<String, String>>) {
    val dark = LocalIsDark.current
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(CCRadius.Picture))
            .background(if (dark) CCDarkColor.Ground else CCColor.Ground)
            .border(1.dp, if (dark) CCDarkColor.Hairline else CCColor.Hairline, RoundedCornerShape(CCRadius.Picture))
            .padding(horizontal = 12.dp, vertical = 2.dp),
    ) {
        rows.forEachIndexed { index, (label, value) ->
            if (index > 0) {
                Box(
                    Modifier
                        .fillMaxWidth()
                        .height(1.dp)
                        .background(if (dark) CCDarkColor.Hairline else CCColor.Hairline),
                )
            }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 9.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(label, fontSize = 13.sp, color = if (dark) CCDarkColor.Grey else CCColor.Grey)
                Text(
                    value,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = if (dark) CCDarkColor.Ink else CCColor.Ink,
                    textAlign = androidx.compose.ui.text.style.TextAlign.End,
                )
            }
        }
    }
}

@Composable
private fun GuideActions(content: @Composable () -> Unit) {
    Column(
        modifier = Modifier.fillMaxWidth().padding(top = 2.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) { content() }
}

@Composable
private fun GuidePrimary(text: String, enabled: Boolean = true, onClick: () -> Unit) {
    CCPrimaryButton(text = text, onClick = onClick, enabled = enabled, fullWidth = true)
}

@Composable
private fun GuideSecondary(text: String, enabled: Boolean = true, onClick: () -> Unit) {
    ChargeSoftButton(
        text = text,
        enabled = enabled,
        fullWidth = true,
        onClick = onClick,
    )
}

/** 筛选胶囊里的计数徽章（`.cc-chip-count`，`ChargersPage.tsx:1631/1655`）。 */
@Composable
private fun CountBadge(text: String, orange: Boolean) {
    val fg = if (orange) CCColor.Charging else CCThemeColor.iris
    val bg = if (orange) CCColor.Charging.copy(alpha = 0.18f) else CCThemeColor.irisTint
    Box(
        modifier = Modifier
            .height(16.dp)
            .defaultMinSize(minWidth = 16.dp)
            .clip(RoundedCornerShape(CCRadius.Full))
            .background(bg)
            .padding(horizontal = 4.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(text, fontSize = 10.sp, fontWeight = FontWeight.Bold, color = fg)
    }
}

/** 运营商圆点颜色（`.cc-chip-dot.is-*`）。 */
@Composable
private fun providerDot(code: String): Color = when (code) {
    "zzsx" -> Color(0xFF34C759)
    "cdz" -> Color(0xFF8E8E93)
    "leyaoyao", "lyy" -> CCThemeColor.iris
    "isfdz" -> Color(0xFFFF9500)
    else -> CCColor.Offline
}

private fun clockOf(iso: String): String = runCatching {
    java.time.OffsetDateTime.parse(iso)
        .toLocalTime()
        .let { String.format(Locale.US, "%02d:%02d", it.hour, it.minute) }
}.getOrElse { "" }

/** 兼容旧代码的入口（旧调用点使用 `campus()` 获取 Application）。 */
@Composable
fun campus(): Campus = LocalContext.current.applicationContext as Campus
