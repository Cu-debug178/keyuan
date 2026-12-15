package cn.edu.haust.campusassistant.ui.screen

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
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
import cn.edu.haust.campusassistant.core.design.component.CCIconButton
import cn.edu.haust.campusassistant.core.design.component.CCEmpty
import cn.edu.haust.campusassistant.core.design.component.CCPageHeader
import cn.edu.haust.campusassistant.core.design.component.CCPrimaryButton
import cn.edu.haust.campusassistant.core.design.component.CCSegmentSize
import cn.edu.haust.campusassistant.core.design.component.CCSegmented
import cn.edu.haust.campusassistant.core.design.component.SolidCard
import cn.edu.haust.campusassistant.core.design.component.clickableNoRipple
import cn.edu.haust.campusassistant.core.design.icon.CCIcons
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Navigation
import cn.edu.haust.campusassistant.core.design.theme.LocalIsDark
import cn.edu.haust.campusassistant.core.design.token.CCColor
import cn.edu.haust.campusassistant.core.design.token.CCDarkColor
import cn.edu.haust.campusassistant.core.design.token.CCThemeColor
import cn.edu.haust.campusassistant.core.design.token.CCFontSize
import cn.edu.haust.campusassistant.core.design.token.CCRadius
import cn.edu.haust.campusassistant.core.design.token.CCSpace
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
@Composable
fun ChargerListScreen(
    onBack: () -> Unit,
    onOpenMap: () -> Unit,
    only: Set<String>? = null,
    openKey: String? = null,
    onOpenKey: (String?) -> Unit = {},
    /** 与首页地图共享的实时 WGS-84 位置 `(经度, 纬度)`（`App.tsx:2578` 的 `userLocation`）。 */
    userLocation: Pair<Double, Double>? = null,
    /** 正在定位（按钮显示「定位中…」）。 */
    locating: Boolean = false,
    /** 点击「定位测距」；为 null 时不渲染该按钮（参考端 `{props.onLocate ? ... : null}`）。 */
    onLocate: (() -> Unit)? = null,
) {
    val app = campus()
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    val storeState by app.chargeStore.state.collectAsState()
    val liveStatus by app.chargeLive.statusFlow.collectAsState()
    val dark = LocalIsDark.current
    val ink = if (dark) CCDarkColor.Ink else CCColor.Ink
    val grey = if (dark) CCDarkColor.Grey else CCColor.Grey

    var filter by remember { mutableStateOf(if (only != null) "fav" else "all") }
    var sort by remember { mutableStateOf(ChargeCore.SortMode.DISTANCE) }
    var query by remember { mutableStateOf("") }
    var busyKey by remember { mutableStateOf<String?>(null) }
    var detail by remember { mutableStateOf<ChargeBackendDetail?>(null) }
    var detailLoading by remember { mutableStateOf(false) }
    var detailError by remember { mutableStateOf("") }
    var selectedPort by remember { mutableStateOf<Pair<String, String>?>(null) }
    var toast by remember { mutableStateOf("") }
    var guide by remember { mutableStateOf<GuideState?>(null) }
    var liveBusy by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        if (storeState.rows.isEmpty()) app.chargeStore.refresh()
        app.chargeStore.syncActions()
        app.chargeLive.refreshStatus()
    }
    LaunchedEffect(toast) {
        if (toast.isNotEmpty()) {
            Toast.makeText(context, toast, Toast.LENGTH_SHORT).show()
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
    val rows = remember(resolvedRows, filter, sort, query, favorites, only) {
        val keyword = query.trim().lowercase()
        val base = resolvedRows.filter { row ->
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
    val activePort = selectedPort?.let { (deviceId, cid) ->
        detail?.devices?.firstOrNull { it.stationId == deviceId }
            ?.connectors?.firstOrNull { it.connectorId == cid }
            ?.let { deviceId to it }
    }

    // 打开详情时拉一次实时插口明细
    LaunchedEffect(openedRow?.key) {
        val row = openedRow ?: return@LaunchedEffect
        detailLoading = true
        detailError = ""
        runCatching { app.chargeStore.fetchSiteDetail(row.rawName, row.provider) }
            .onSuccess { site ->
                detail = ChargeBackendDetail(
                    row = row,
                    devices = ChargeJson.devices(site.devices),
                    totalPorts = site.totalPorts,
                    freePorts = site.freePorts,
                    chargingPorts = site.chargingPorts,
                    generatedAt = site.generatedAt,
                )
            }
            .onFailure { e ->
                detailError = (e as? cn.edu.haust.campusassistant.core.network.ChargeApiError)?.userMessage()
                    ?: e.message ?: "实时插口数据加载失败"
            }
        detailLoading = false
        app.chargeTrack.track(
            "station_view",
            ChargeTrack.Opts(page = "app/station", provider = row.provider, stationId = row.stationIds.firstOrNull()),
        )
    }

    // ── 单口详情 ──────────────────────────────────────────────────────────
    if (openedRow != null && activePort != null) {
        val (deviceId, connector) = activePort
        val portLabel = ChargeCore.pinLabel(connector.connectorId)
        val portInput = ChargeLiveIsland.StartInput(
            provider = openedRow.provider,
            stationName = openedRow.rawName,
            displayName = openedRow.name,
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
            row = openedRow,
            deviceId = deviceId,
            connector = connector,
            subscriptions = subscriptions,
            notifyDisabled = storeState.notifyDisabled,
            liveStatus = liveStatus,
            liveBusy = liveBusy,
            onBack = { selectedPort = null },
            onRefresh = {
                scope.launch {
                    runCatching { app.chargeStore.fetchSiteDetail(openedRow.rawName, openedRow.provider) }
                        .onSuccess { site ->
                            detail = detail?.copy(
                                devices = ChargeJson.devices(site.devices),
                                totalPorts = site.totalPorts,
                                freePorts = site.freePorts,
                                chargingPorts = site.chargingPorts,
                            )
                        }
                }
            },
            onTogglePortNotify = {
                scope.launch {
                    busyKey = openedRow.key
                    val portKey = ChargeCore.notifyPortKeyOf(openedRow.provider, deviceId, connector.connectorId)
                    val wasSub = subscriptions?.containsKey(portKey) == true
                    val err = app.chargeStore.togglePortNotify(openedRow, deviceId, connector.connectorId)
                    if (err != null) {
                        toast = err
                    } else {
                        toast = if (wasSub) "已取消 $portLabel 号口提醒" else "已订阅 $portLabel 号口空闲提醒"
                        if (!wasSub) {
                            app.chargeTrack.track(
                                "notify_subscribe",
                                ChargeTrack.Opts(
                                    page = "app/port",
                                    provider = openedRow.provider,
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
            toast = { toast = it },
        )
        GuideDialog(
            state = guide,
            liveStatus = liveStatus,
            liveBusy = liveBusy,
            onDismiss = { guide = null },
            onEnableBackgroundPoll = { enableBackgroundPoll() },
            onOpenNotificationSettings = { app.chargeLive.openNotificationSettings() },
            onOpenPromotedSettings = { app.chargeLive.openPromotedSettings() },
            onStartLiveIsland = { input, label -> startLiveIsland(input, label, alsoEnableBgPoll = true) },
        )
        return
    }

    // ── 站点详情 ──────────────────────────────────────────────────────────
    if (openedRow != null) {
        StationDetailScreenV2(
            row = openedRow,
            detail = detail,
            loading = detailLoading,
            error = detailError,
            favorites = favorites,
            subscriptions = subscriptions,
            notifyDisabled = storeState.notifyDisabled,
            busy = busyKey == openedRow.key,
            onBack = { onOpenKey(null); selectedPort = null },
            onRefresh = {
                scope.launch {
                    detailLoading = true
                    runCatching { app.chargeStore.fetchSiteDetail(openedRow.rawName, openedRow.provider) }
                        .onSuccess { site ->
                            detail = ChargeBackendDetail(
                                row = openedRow,
                                devices = ChargeJson.devices(site.devices),
                                totalPorts = site.totalPorts,
                                freePorts = site.freePorts,
                                chargingPorts = site.chargingPorts,
                                generatedAt = site.generatedAt,
                            )
                        }
                        .onFailure { e ->
                            detailError = (e as? cn.edu.haust.campusassistant.core.network.ChargeApiError)?.userMessage()
                                ?: e.message ?: "实时插口数据加载失败"
                        }
                    detailLoading = false
                }
            },
            onToggleFavorite = {
                scope.launch {
                    busyKey = openedRow.key
                    val err = app.chargeStore.toggleFavorite(openedRow)
                    if (err != null) toast = err else toast = if (favorites?.contains(openedRow.key) == true) "已取消收藏" else "已收藏该站点"
                    busyKey = null
                }
            },
            onToggleSubscribe = {
                scope.launch {
                    busyKey = openedRow.key
                    val wasSub = subscriptions?.containsKey(openedRow.key) == true
                    val err = app.chargeStore.toggleStationNotify(openedRow)
                    if (err != null) {
                        toast = err
                    } else {
                        toast = if (wasSub) "已关闭该站点提醒" else "已订阅「空闲了提醒我一次」"
                        if (!wasSub) {
                            val st = app.chargeLive.refreshStatus()
                            if (ChargeLiveIsland.resolvePostSubscribeGuide(st, "station") == ChargeLiveIsland.Guide.SUBSCRIBE_BG) {
                                guide = GuideState.BackgroundPoll(openedRow.name)
                            }
                        }
                    }
                    busyKey = null
                }
            },
            onOpenPort = { deviceId, connectorId ->
                app.chargeTrack.track(
                    "pile_view",
                    ChargeTrack.Opts(
                        page = "app/port",
                        provider = openedRow.provider,
                        stationId = deviceId,
                        props = mapOf("connectorId" to connectorId),
                    ),
                )
                selectedPort = deviceId to connectorId
            },
            toast = { toast = it },
        )
        GuideDialog(
            state = guide,
            liveStatus = liveStatus,
            liveBusy = liveBusy,
            onDismiss = { guide = null },
            onEnableBackgroundPoll = { enableBackgroundPoll() },
            onOpenNotificationSettings = { app.chargeLive.openNotificationSettings() },
            onOpenPromotedSettings = { app.chargeLive.openPromotedSettings() },
            onStartLiveIsland = { input, label -> startLiveIsland(input, label, alsoEnableBgPoll = true) },
        )
        return
    }

    // ── 列表 ──────────────────────────────────────────────────────────────
    val fmt = SimpleDateFormat("HH:mm", Locale.getDefault())
    val syncClock = if (storeState.updatedAt > 0) fmt.format(Date(storeState.updatedAt)) else ""
    val isLocalCache = storeState.localCache
    val isBackendStale = storeState.stale && !storeState.localCache
    val freeSites = storeState.rows.count { it.freePorts > 0 }

    Column(modifier = Modifier.fillMaxSize()) {
        BackRow(if (only != null) "我的收藏" else "充电桩", onBack)
        LazyColumn(
            contentPadding = PaddingValues(horizontal = CCSpace.Side, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(CCSpace.CardGap),
        ) {
            item {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    // 缓存/过期提示（`ChargersPage.tsx` 的 cc-coverage）
                    if (isLocalCache) {
                        InfoBanner(
                            text = "${storeState.error ?: "网络刷新失败"}，当前显示本机离线缓存。",
                            tone = CCColor.Charging,
                        )
                    } else if (isBackendStale) {
                        InfoBanner(
                            text = "后端部分平台采集延迟，当前显示服务端上次同步数据。",
                            tone = CCColor.Charging,
                        )
                    } else if (storeState.error != null) {
                        InfoBanner(text = storeState.error!!, tone = CCColor.Fault)
                    }

                    // 4 项概览（cc-kpi-grid）
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        KpiCard("${storeState.rows.size}", "充电站", ink, grey, Modifier.weight(1f))
                        KpiCard("${storeState.totalPorts}", "总接口", ink, grey, Modifier.weight(1f))
                        KpiCard("${storeState.freePorts}", "空闲中", CCColor.Available, grey, Modifier.weight(1f))
                        KpiCard("${storeState.chargingPorts}", "充电中", CCColor.Charging, grey, Modifier.weight(1f))
                    }

                    // 遥测条（cc-telemetry）
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Box(
                                Modifier
                                    .size(7.dp)
                                    .clip(CircleShape)
                                    .background(
                                        if (isLocalCache) CCColor.Fault
                                        else if (isBackendStale) CCColor.Charging
                                        else CCColor.Available,
                                    ),
                            )
                            Text(
                                text = if (isLocalCache) "本地离线缓存" else if (isBackendStale) "服务端缓存延迟" else "电桩遥测在线",
                                fontSize = 12.sp,
                                color = ink,
                            )
                            if (syncClock.isNotEmpty()) {
                                Text("· 更新于 $syncClock", fontSize = 11.sp, color = grey)
                            }
                            // 「N 秒前采集」（`ChargersPage.tsx:1603`）：仅服务端在线时展示，本地缓存没有 ageSec 语义
                            if (!isLocalCache && storeState.ageSec != null) {
                                Text("· ${storeState.ageSec}s 前采集", fontSize = 11.sp, color = grey)
                            }
                        }
                        Text("${storeState.devices.size} 台设备", fontSize = 11.sp, color = grey)
                    }

                    OutlinedTextField(
                        value = query,
                        onValueChange = { query = it },
                        placeholder = { Text("搜索楼栋，如 乾园8 / 菁园") },
                        leadingIcon = { Icon(CCIcons.Search, contentDescription = null, modifier = Modifier.size(16.dp)) },
                        singleLine = true,
                        shape = RoundedCornerShape(CCRadius.Card),
                        modifier = Modifier.fillMaxWidth(),
                    )

                    // 筛选：收藏 / 全部 / 有空闲 / 四个运营商
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        if (only == null) {
                            FilterChip(
                                selected = filter == "fav",
                                onClick = { filter = "fav" },
                                // 计数徽章只在 >0 时出现（`ChargersPage.tsx:1631`），不显示「常用收藏 0」
                                label = {
                                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
                                        Text("常用收藏")
                                        val favCount = favorites?.size ?: 0
                                        if (favCount > 0) CountBadge("$favCount", orange = false)
                                    }
                                },
                                leadingIcon = { Icon(CCIcons.Heart, contentDescription = null, modifier = Modifier.size(13.dp)) },
                            )
                        }
                        FilterChip(
                            selected = filter == "all",
                            onClick = { filter = "all" },
                            label = { Text("全部") },
                        )
                        FilterChip(
                            selected = filter == "free",
                            onClick = { filter = "free" },
                            // 只在 >0 时显示橙色计数（`ChargersPage.tsx:1655`）
                            label = {
                                Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
                                    Text("有空闲")
                                    if (freeSites > 0) CountBadge("$freeSites", orange = true)
                                }
                            },
                        )
                        PROVIDER_CODES.forEach { code ->
                            FilterChip(
                                selected = filter == code,
                                onClick = { filter = code },
                                // 每个运营商带自己的语义圆点（`ChargersPage.tsx:1669`）
                                label = {
                                    Row(horizontalArrangement = Arrangement.spacedBy(5.dp), verticalAlignment = Alignment.CenterVertically) {
                                        Box(
                                            Modifier
                                                .size(6.dp)
                                                .clip(CircleShape)
                                                .background(providerDot(code)),
                                        )
                                        Text(ChargeCore.providerLabel(code))
                                    }
                                },
                            )
                        }
                    }

                    // 排序（`cc-sort-row`）：排序段 + 定位测距 + 地图找桩 + 刷新
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text("排序", fontSize = 12.sp, color = grey)
                        // 排序方式：参考端 `ChargersPage.tsx:1678` 的 LiquidSegmented（size=sm）
                        CCSegmented(
                            options = listOf(
                                ChargeCore.SortMode.DISTANCE to "距离",
                                ChargeCore.SortMode.FREE to "空闲数",
                                ChargeCore.SortMode.ELAPSED to "已充时长",
                            ),
                            selected = sort,
                            onSelect = { sort = it },
                            modifier = Modifier.width(204.dp),
                            size = CCSegmentSize.Sm,
                        )
                        // 「定位测距」按钮（`ChargersPage.tsx:1685-1698`）：调用方未提供时整块不渲染
                        if (onLocate != null) {
                            FilterChip(
                                selected = userLocation != null,
                                onClick = onLocate,
                                enabled = !locating,
                                label = {
                                    Text(
                                        when {
                                            locating -> "定位中…"
                                            userLocation != null -> "已定位"
                                            else -> "定位测距"
                                        },
                                    )
                                },
                                leadingIcon = { Icon(CCIcons.Pin, contentDescription = null, modifier = Modifier.size(13.dp)) },
                            )
                        }
                        TextButton(onClick = onOpenMap) {
                            Icon(CCIcons.Map, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("地图找桩")
                        }
                        TextButton(
                            onClick = { scope.launch { app.chargeStore.refresh(); app.chargeStore.syncActions() } },
                            enabled = !storeState.loading,
                        ) {
                            Icon(CCIcons.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text(if (storeState.loading) "刷新中" else "刷新")
                        }
                    }

                    when {
                        storeState.loading && storeState.rows.isEmpty() -> LoadingSkeleton()
                        storeState.rows.isEmpty() -> CCEmpty(
                            title = if (only != null) "还没有收藏充电楼栋" else "没有匹配的楼栋",
                            sub = if (only != null) "进入任意楼栋详情点击「收藏站点」，方便下次一键查看。" else "换个关键词或筛选条件试试。",
                            icon = CCIcons.Bolt,
                        )
                        rows.isEmpty() -> CCEmpty(
                            title = "没有匹配的楼栋",
                            sub = "换个关键词或筛选条件试试。",
                            icon = CCIcons.Bolt,
                        )
                    }
                }
            }

            items(rows, key = { it.key }) { row ->
                ChargeStationCard(
                    row = row,
                    isFav = favorites?.contains(row.key) == true,
                    isSubscribed = subscriptions?.containsKey(row.key) == true,
                    favReady = favorites != null,
                    subReady = subscriptions != null,
                    notifyDisabled = storeState.notifyDisabled,
                    busy = busyKey == row.key,
                    onOpen = {
                        if (row.key.isBlank()) return@ChargeStationCard
                        app.chargeTrack.track(
                            "page_view",
                            ChargeTrack.Opts(page = "app/chargers", provider = row.provider),
                        )
                        onOpenKey(row.key)
                    },
                    onToggleFavorite = {
                        scope.launch {
                            busyKey = row.key
                            val wasFav = favorites?.contains(row.key) == true
                            val err = app.chargeStore.toggleFavorite(row)
                            toast = err ?: if (wasFav) "已取消收藏" else "已收藏该站点"
                            busyKey = null
                        }
                    },
                    onToggleSubscribe = {
                        scope.launch {
                            busyKey = row.key
                            val wasSub = subscriptions?.containsKey(row.key) == true
                            val err = app.chargeStore.toggleStationNotify(row)
                            toast = err ?: if (wasSub) "已关闭该站点提醒" else "已订阅「空闲了提醒我一次」"
                            if (err == null && !wasSub) {
                                // 与参考端一致：先用 `resolvePostSubscribeGuide` 决定是否弹后台轮询引导（`ChargersPage.tsx:1204-1216`）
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

            item {
                val cacheSuffix = if (isLocalCache) "（本地离线缓存）" else if (isBackendStale) "（服务端缓存）" else ""
                val ageSuffix = if (!isLocalCache && storeState.ageSec != null) " · ${storeState.ageSec}s 前采集" else ""
                Text(
                    text = "数据来自自建充电后端$cacheSuffix$ageSuffix",
                    fontSize = 11.sp,
                    color = grey,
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
    val ink = if (dark) CCDarkColor.Ink else CCColor.Ink
    val grey = if (dark) CCDarkColor.Grey else CCColor.Grey
    val track = if (dark) CCDarkColor.Chip else CCColor.Chip
    val tone = occupancyTone(row)

    SolidCard(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickableNoRipple(enabled = true, onClick = onOpen)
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
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 15.sp,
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
                        Text(row.distanceText, fontSize = 11.sp, color = grey)
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.Bottom,
                ) {
                    Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            "${row.freePorts}",
                            fontSize = 26.sp,
                            fontWeight = FontWeight.Bold,
                            color = if (row.totalPorts <= 0 || row.freePorts <= 0) CCColor.Offline else CCColor.Available,
                        )
                        Text("空闲 / ${row.totalPorts} 总数", fontSize = 12.sp, color = grey)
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
                        Text("充电中 ${row.chargingPorts}", fontSize = 11.sp, color = grey)
                        Text(row.occupancyText, fontSize = 11.sp, color = toneColor(tone), fontWeight = FontWeight.Medium)
                    }
                }
            }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .border(width = 0.dp, color = Color.Transparent)
                    .background(if (dark) CCDarkColor.ChipGround.copy(alpha = 0.4f) else CCColor.Chip.copy(alpha = 0.35f)),
            ) {
                FootButton(
                    label = if (!favReady) "收藏未同步" else if (isFav) "已收藏" else "收藏站点",
                    active = isFav,
                    enabled = !busy && favReady,
                    icon = CCIcons.Heart,
                    modifier = Modifier.weight(1f),
                    onClick = onToggleFavorite,
                )
                Box(Modifier.width(1.dp).height(40.dp).background(if (dark) CCDarkColor.Hairline else CCColor.Hairline))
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
                    modifier = Modifier.weight(1f),
                    onClick = onToggleSubscribe,
                )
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

@Composable
private fun StationDetailScreenV2(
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
    toast: (String) -> Unit,
) {
    val context = LocalContext.current
    val dark = LocalIsDark.current
    val ink = if (dark) CCDarkColor.Ink else CCColor.Ink
    val grey = if (dark) CCDarkColor.Grey else CCColor.Grey
    val devices = detail?.devices.orEmpty()
    val groups = remember(devices) { ChargeRows.deviceGroups(devices) }
    val connectors = remember(devices) {
        ChargeCore.sitePorts(
            devices.map { ChargeCore.DevicePorts(it.stationId, it.zone.ifBlank { null }, it.totalPorts, it.connectors) },
            detail?.freePorts,
            detail?.totalPorts,
        )
    }
    val counts = remember(connectors.connectors) { ChargeCore.countByStatus(connectors.connectors) }
    var zoneTab by remember { mutableStateOf("all") }
    val dual = ChargeRows.hasDualZone(groups)
    val visible = remember(groups, zoneTab, dual) {
        if (!dual) groups else ChargeRows.filterZone(groups, zoneTab)
    }
    val isFav = favorites?.contains(row.key) == true
    val isSub = subscriptions?.containsKey(row.key) == true
    val totalPorts = detail?.totalPorts?.takeIf { it > 0 } ?: row.totalPorts
    val freeTotal = detail?.freePorts ?: row.freePorts
    val chargingTotal = detail?.chargingPorts ?: row.chargingPorts
    val offlineFaultTotal = if (connectors.connectors.isNotEmpty()) {
        (counts["OFFLINE"] ?: 0) + (counts["FAULT"] ?: 0) + (counts["UNKNOWN"] ?: 0)
    } else {
        maxOf(0, totalPorts - freeTotal - chargingTotal)
    }

    Column(modifier = Modifier.fillMaxSize()) {
        // 页头全宽出血，内部自带 16dp 横向内边距（见 CCPageHeader）
        CCPageHeader(
            title = row.name,
            subtitle = "${row.providerName} · ${row.distanceText}",
            onBack = onBack,
            onRefresh = onRefresh,
        )
        LazyColumn(
            contentPadding = PaddingValues(horizontal = CCSpace.Side, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(CCSpace.CardGap),
        ) {
            item {
                SolidCard(modifier = Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                                ProviderTag(row.provider)
                                if (row.provider == "isfdz") MetaPill("快充兼容")
                            }
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                                Icon(CCIcons.Pin, contentDescription = null, modifier = Modifier.size(12.dp), tint = grey)
                                Text(row.distanceText, fontSize = 11.sp, color = grey)
                            }
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Text("${groups.size} 台设备 · 共 $totalPorts 个充电口", fontSize = 12.sp, color = grey)
                            detail?.generatedAt?.let { Text("更新于 ${clockOf(it)}", fontSize = 11.sp, color = grey) }
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            SiteKpi("$freeTotal", "空闲可用", CCColor.Available, CCColor.Available.copy(alpha = 0.11f), Modifier.weight(1f))
                            SiteKpi("$chargingTotal", "正在充电", CCColor.Charging, CCColor.Charging.copy(alpha = 0.11f), Modifier.weight(1f))
                            SiteKpi("$offlineFaultTotal", "故障/离线", CCColor.Offline, if (dark) CCDarkColor.Chip else CCColor.Chip, Modifier.weight(1f))
                        }
                    }
                }
            }
            item {
                if (error.isNotEmpty()) {
                    InfoBanner(text = error, tone = CCColor.Fault)
                } else if (loading && detail == null) {
                    InfoBanner(text = "正在获取实时插口数据…", tone = CCThemeColor.iris)
                } else if (connectors.notice.isNotEmpty()) {
                    InfoBanner(text = connectors.notice, tone = CCThemeColor.iris)
                }
            }
            item {
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    FilterChip(
                        selected = isFav,
                        onClick = onToggleFavorite,
                        enabled = !busy && favorites != null,
                        label = { Text(if (!isFav) "收藏楼栋" else "已收藏") },
                        leadingIcon = { Icon(CCIcons.Heart, contentDescription = null, modifier = Modifier.size(13.dp)) },
                    )
                    FilterChip(
                        selected = isSub,
                        onClick = onToggleSubscribe,
                        enabled = !busy && subscriptions != null && !notifyDisabled,
                        label = {
                            Text(
                                when {
                                    notifyDisabled -> "提醒未启用"
                                    subscriptions == null -> "提醒未同步"
                                    isSub -> "已订阅提醒"
                                    else -> "空了提醒我一次"
                                },
                            )
                        },
                        leadingIcon = { Icon(CCIcons.Bell, contentDescription = null, modifier = Modifier.size(13.dp)) },
                    )
                    TextButton(onClick = {
                        val text = "${row.rawName}（${row.providerName}）${row.stationIds.joinToString(" / ")}"
                        context.getSystemService(ClipboardManager::class.java)
                            .setPrimaryClip(ClipData.newPlainText("充电站点", text))
                        toast("已复制楼栋与设备号")
                    }) {
                        Icon(CCIcons.Copy, contentDescription = null, modifier = Modifier.size(14.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("复制楼栋与设备号")
                    }
                    // 导航按钮无条件渲染（`ChargersPage.tsx:867-868`）：无坐标时内部走关键词搜索兜底
                    TextButton(onClick = { navigateStation(context, row, amap = true) }) {
                        Icon(Icons.Filled.Navigation, contentDescription = null, modifier = Modifier.size(14.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("高德步行导航")
                    }
                    TextButton(onClick = { navigateStation(context, row, amap = false) }) { Text("百度步行导航") }
                }
            }
            if (connectors.connectors.isNotEmpty()) {
                item {
                    SolidCard(modifier = Modifier.fillMaxWidth()) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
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
                    )
                }
            }
            item {
                SolidCard(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier.padding(14.dp).fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text("去扫码充电", fontWeight = FontWeight.SemiBold, fontSize = 14.sp, color = ink)
                            Text(
                                // 参考端无引号（`ChargersPage.tsx:928`）
                                "在 ${row.jumpName ?: "对应小程序"} 小程序扫码",
                                fontSize = 11.sp,
                                color = grey,
                                modifier = Modifier.padding(top = 3.dp),
                            )
                        }
                        row.jumpAppId?.takeIf { it.isNotBlank() }?.let { appId ->
                            TextButton(onClick = {
                                val uri = android.net.Uri.parse("weixin://dl/business/?appid=$appId")
                                runCatching {
                                    context.startActivity(android.content.Intent(android.content.Intent.ACTION_VIEW, uri))
                                }.onFailure { toast("请在微信内搜索「${row.jumpName ?: "对应小程序"}」并扫码") }
                            }) {
                                Icon(CCIcons.External, contentDescription = null, modifier = Modifier.size(14.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("打开小程序")
                            }
                        } ?: Text(
                            // 兜底也要显示真实小程序名（`ChargersPage.tsx:934`）
                            "请到 ${row.jumpName ?: "对应小程序"} 小程序扫码",
                            fontSize = 11.sp,
                            color = grey,
                        )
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
private fun navigateStation(context: android.content.Context, row: ChargeRows.Row, amap: Boolean) {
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
            .onFailure { Toast.makeText(context, "无法打开地图，请复制楼栋名搜索", Toast.LENGTH_SHORT).show() }
    }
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
    val track = if (dark) CCDarkColor.Chip else CCColor.Chip
    val compact = device.connectors.size < 6
    SolidCard(modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(start = 14.dp, end = 14.dp, top = 14.dp, bottom = 12.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(device.stationId, fontWeight = FontWeight.Bold, fontSize = 15.sp, color = ink)
                    device.zone?.let { MetaPill(if (it == "north") "北侧区" else if (it == "south") "南侧区" else it) }
                }
                Surface(
                    color = if (device.free > 0) CCColor.Available.copy(alpha = 0.13f) else track,
                    shape = RoundedCornerShape(CCRadius.Full),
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
            Spacer(Modifier.height(10.dp))
            // 固定 5/6 列网格：用普通 Row 分行而不是 `LazyVerticalGrid`。
            // 卡片本身位于外层 `LazyColumn` 的 item 内，嵌套 Lazy 组件会收到
            // 无限高度约束并抛 `IllegalStateException`（实测 API 37 必崩）。
            // 行数固定、每行 ≤6 个，`chunked` 的开销可以忽略。
            val columns = if (compact) 5 else 6
            device.connectors.chunked(columns).forEach { line ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    line.forEach { c ->
                        Box(Modifier.weight(1f)) {
                            PortColumn(
                                connector = c,
                                track = track,
                                onOpen = { onOpenPort(device.stationId, c.connectorId) },
                            )
                        }
                    }
                    // 末行不足一列时补空位，保证列宽一致
                    repeat(columns - line.size) { Spacer(Modifier.weight(1f)) }
                }
                Spacer(Modifier.height(8.dp))
            }
            Spacer(Modifier.height(2.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    Icon(CCIcons.Clock, contentDescription = null, modifier = Modifier.size(12.dp), tint = grey)
                    Text(device.footText(), fontSize = 11.sp, color = grey)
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
    val status = ChargeCore.normalizeStatus(connector.status)
    val color = when (status) {
        "AVAILABLE" -> CCColor.Available
        "CHARGING" -> CCColor.Charging
        "FAULT" -> CCColor.Fault
        "OFFLINE" -> CCColor.Offline
        else -> CCColor.Unknown
    }
    val fill = when (status) {
        "CHARGING" -> ChargeCore.capProgress(connector.elapsedMinutes).coerceAtLeast(10f) / 100f
        else -> 1f
    }
    val label = ChargeCore.pinLabel(connector.connectorId)
    androidx.compose.foundation.layout.Column(
        modifier = Modifier
            .clip(RoundedCornerShape(8.dp))
            .clickableNoRipple(onClick = onOpen)
            .padding(vertical = 2.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Box(
            modifier = Modifier
                .width(26.dp)
                .height(44.dp)
                .clip(RoundedCornerShape(6.dp))
                .background(track),
            contentAlignment = Alignment.BottomCenter,
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .fillMaxHeight(fill.coerceIn(0.08f, 1f))
                    .clip(RoundedCornerShape(6.dp))
                    .background(color),
            )
            if (status == "FAULT") {
                Text("!", color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Bold)
            } else if (status == "OFFLINE") {
                Text("×", color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Bold)
            }
        }
        Text(
            label,
            fontSize = 11.sp,
            fontWeight = if (status == "AVAILABLE") FontWeight.Bold else FontWeight.Medium,
            color = if (status == "AVAILABLE") CCColor.Available else if (status == "CHARGING") CCColor.Charging else CCColor.Grey,
        )
    }
}

// ══════════════════════════════════════════════════════════════════════════
//  单口详情（`PortDetailView`）
// ══════════════════════════════════════════════════════════════════════════

@Composable
private fun PortDetailScreenV2(
    row: ChargeRows.Row,
    deviceId: String,
    connector: ChargeCore.ConnectorRef,
    subscriptions: Map<String, String>?,
    notifyDisabled: Boolean,
    liveStatus: ChargeLiveIsland.Status,
    liveBusy: Boolean,
    onBack: () -> Unit,
    onRefresh: () -> Unit,
    onTogglePortNotify: () -> Unit,
    onToggleLive: () -> Unit,
    onOpenPromotedGuide: () -> Unit,
    toast: (String) -> Unit,
) {
    val context = LocalContext.current
    val dark = LocalIsDark.current
    val ink = if (dark) CCDarkColor.Ink else CCColor.Ink
    val grey = if (dark) CCDarkColor.Grey else CCColor.Grey
    val track = if (dark) CCDarkColor.Chip else CCColor.Chip
    val status = ChargeCore.normalizeStatus(connector.status)
    val portNo = ChargeCore.pinLabel(connector.connectorId)
    val charge = ChargeCore.describeCharge(connector.elapsedMinutes)
    val portKey = ChargeCore.notifyPortKeyOf(row.provider, deviceId, connector.connectorId)
    val isPortSubscribed = portKey.isNotEmpty() && subscriptions?.containsKey(portKey) == true
    val isLive = liveStatus.liveActive && ChargeLiveIsland.isSameTarget(
        liveStatus.liveTarget?.key,
        appTarget(deviceId, connector.connectorId, row),
    )
    val liveSupported = liveStatus.supported
    val needNotif = liveStatus.supported && (!liveStatus.notificationsEnabled || !liveStatus.permissionGranted)
    val needPromoted = liveStatus.supported && liveStatus.sdkInt >= 36 && !liveStatus.promotedAllowed
    val color = when (status) {
        "AVAILABLE" -> CCColor.Available
        "CHARGING" -> CCColor.Charging
        "FAULT" -> CCColor.Fault
        "OFFLINE" -> CCColor.Offline
        else -> CCColor.Unknown
    }

    Column(modifier = Modifier.fillMaxSize()) {
        // 页头全宽出血，内部自带 16dp 横向内边距（见 CCPageHeader）
        CCPageHeader(
            title = if (status == "AVAILABLE") "空闲可用" else if (status == "CHARGING") "充电详情" else "插口详情",
            subtitle = "$deviceId · $portNo 号口",
            onBack = onBack,
            onRefresh = onRefresh,
        )
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = CCSpace.Side, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(CCSpace.CardGap),
        ) {
            SolidCard(modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text("$deviceId · $portNo 号口", fontWeight = FontWeight.Bold, fontSize = 18.sp, color = ink)
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                                Box(Modifier.size(6.dp).clip(CircleShape).background(color))
                                Text("${row.providerName} · ${row.name}", fontSize = 12.sp, color = grey)
                            }
                        }
                        Surface(color = color.copy(alpha = 0.12f), shape = RoundedCornerShape(CCRadius.Full)) {
                            Row(
                                Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp),
                            ) {
                                Box(Modifier.size(7.dp).clip(CircleShape).background(color))
                                Text(ChargeCore.STATUS_LABELS[status] ?: "未知", fontSize = 13.sp, color = color, fontWeight = FontWeight.SemiBold)
                            }
                        }
                    }

                    if (status == "AVAILABLE") {
                        Surface(
                            color = CCColor.Available.copy(alpha = 0.12f),
                            shape = RoundedCornerShape(CCRadius.Thumb),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text("空闲可用", color = CCThemeColor.availableText, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                                Text("插枪后扫码启动", color = CCThemeColor.availableText, fontSize = 12.sp)
                            }
                        }
                    } else if (status == "CHARGING") {
                        Surface(
                            color = CCColor.Charging.copy(alpha = 0.12f),
                            shape = RoundedCornerShape(CCRadius.Thumb),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Text("正在充电中", color = CCThemeColor.chargingText, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                                    Text(charge.elapsed, color = CCThemeColor.chargingText, fontSize = 12.sp)
                                }
                                Row(verticalAlignment = Alignment.Bottom) {
                                    Text(
                                        charge.elapsed,
                                        fontSize = 34.sp,
                                        fontWeight = FontWeight.Black,
                                        color = if (charge.overtime) CCThemeColor.faultText else ink,
                                    )
                                    Text(" / 12 小时", fontSize = 13.sp, color = grey)
                                }
                                Text(
                                    charge.sub,
                                    fontSize = 12.sp,
                                    color = if (charge.overtime) CCThemeColor.faultText else CCThemeColor.chargingText,
                                )
                                OccTrack(percent = ChargeCore.capProgress(connector.elapsedMinutes).toInt(), tone = if (charge.overtime) "full" else "charging", track = track)
                                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                    Text("已走 ${charge.percent}%（按预计 12 小时算）", fontSize = 11.sp, color = grey)
                                    Text("预计最多充 12 小时", fontSize = 11.sp, color = grey)
                                }
                            }
                        }
                    } else {
                        Surface(
                            color = color.copy(alpha = 0.12f),
                            shape = RoundedCornerShape(CCRadius.Thumb),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text(
                                "${ChargeCore.STATUS_LABELS[status] ?: "未知"} · 暂不可用",
                                color = color,
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 14.sp,
                                modifier = Modifier.padding(12.dp),
                            )
                        }
                    }
                }
            }

            SolidCard(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier.padding(14.dp).fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(
                            if (isPortSubscribed) "已盯着这个充电口" else "这个口空了提醒我一次",
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 14.sp,
                            color = ink,
                        )
                        Text(
                            if (isPortSubscribed) "该插口变为可用时会发应用内通知" else "单口空闲监测 · 实时同步至自建后端",
                            fontSize = 11.sp,
                            color = grey,
                        )
                    }
                    FilterChip(
                        selected = isPortSubscribed,
                        onClick = onTogglePortNotify,
                        enabled = !notifyDisabled && subscriptions != null && portKey.isNotEmpty(),
                        label = {
                            Text(
                                when {
                                    notifyDisabled -> "提醒未启用"
                                    subscriptions == null -> "未同步"
                                    isPortSubscribed -> "取消提醒"
                                    else -> "提醒我一次"
                                },
                            )
                        },
                        leadingIcon = { Icon(CCIcons.Bell, contentDescription = null, modifier = Modifier.size(13.dp)) },
                    )
                }
            }

            if (liveSupported) {
                SolidCard(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier.padding(14.dp).fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text(
                                if (isLive) "灵动岛充电实况运行中" else "灵动岛实况跟踪",
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 14.sp,
                                color = ink,
                            )
                            Text(ChargeLiveIsland.liveHint(liveStatus, isLive), fontSize = 11.sp, color = grey)
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            if (isLive && needPromoted) {
                                // 接上父级的「胶囊权限」引导（`ChargersPage.tsx:545-553`）
                                TextButton(onClick = onOpenPromotedGuide, enabled = !liveBusy) { Text("胶囊权限", fontSize = 12.sp) }
                            }
                            FilterChip(
                                selected = isLive,
                                enabled = !liveBusy,
                                onClick = onToggleLive,
                                label = { Text(ChargeLiveIsland.liveToggleLabel(liveStatus, isLive, liveBusy)) },
                                leadingIcon = { Icon(CCIcons.Bolt, contentDescription = null, modifier = Modifier.size(13.dp)) },
                            )
                        }
                    }
                }
            }

            SolidCard(modifier = Modifier.fillMaxWidth()) {
                Row(Modifier.padding(14.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    MetricBox(
                        title = "实时功率",
                        value = connector.power?.let { "${it.toInt()}" } ?: "—",
                        unit = "W",
                        hint = if (connector.power != null) "平台实时回传" else "平台未提供实时功率",
                        modifier = Modifier.weight(1f),
                    )
                    MetricBox(
                        title = "起充参考",
                        value = if (status == "CHARGING") (ChargeCore.STATUS_LABELS[status] ?: "充电中") else (ChargeCore.STATUS_LABELS[status] ?: "未知"),
                        unit = "",
                        hint = "以现场设备指示灯为准",
                        modifier = Modifier.weight(1f),
                    )
                }
            }

            SolidCard(modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.padding(horizontal = 14.dp, vertical = 10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    KvRow("端口编号", "$portNo 号口")
                    KvRow("所属设备", deviceId)
                    KvRow("已充时长", if (status == "CHARGING") ChargeCore.elapsedLabel(connector.elapsedMinutes) else "未在充电")
                    KvRow("所属站点", "${row.name}（${row.providerName}）")
                }
            }

            SolidCard(modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("数据与时长说明", fontWeight = FontWeight.SemiBold, fontSize = 14.sp, color = ink)
                    Text(
                        "已充时长由后端采集器按实际占用推算。「预计最多充 12 小时」为参考上界，实际拔枪时间可能更早，超过 12 小时的记录如实展示。",
                        fontSize = 12.sp,
                        color = grey,
                        lineHeight = 18.sp,
                    )
                }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                TextButton(onClick = {
                    val text = "${row.rawName}（${row.providerName}）设备 $deviceId · $portNo 号口"
                    context.getSystemService(ClipboardManager::class.java)
                        .setPrimaryClip(ClipData.newPlainText("充电插口", text))
                    toast("已复制设备与插口号")
                }) {
                    Icon(CCIcons.Copy, contentDescription = null, modifier = Modifier.size(14.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("复制设备与插口号")
                }
                // 导航按钮无条件渲染（`ChargersPage.tsx:867-868`）：无坐标时内部走关键词搜索兜底
                TextButton(onClick = { navigateStation(context, row, amap = true) }) { Text("高德步行导航") }
                TextButton(onClick = { navigateStation(context, row, amap = false) }) { Text("百度步行导航") }
                TextButton(onClick = { scanChargerQr(context) }) { Text("微信扫码") }
            }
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
    Surface(color = bg, shape = RoundedCornerShape(CCRadius.Full)) {
        Text(
            ChargeCore.providerLabel(provider),
            color = fg,
            fontSize = 10.sp,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp),
        )
    }
}

@Composable
private fun MetaPill(text: String) {
    val dark = LocalIsDark.current
    Surface(
        color = if (dark) CCDarkColor.Chip else CCColor.Chip,
        shape = RoundedCornerShape(CCRadius.Full),
    ) {
        Text(
            text,
            color = if (dark) CCDarkColor.Grey else CCColor.Grey,
            fontSize = 10.sp,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
        )
    }
}

@Composable
private fun OccTrack(percent: Int, tone: String, track: Color) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(6.dp)
            .clip(RoundedCornerShape(CCRadius.Full))
            .background(track),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth(percent.coerceIn(0, 100) / 100f)
                .height(6.dp)
                .clip(RoundedCornerShape(CCRadius.Full))
                .background(toneColor(tone)),
        )
    }
}

@Composable
private fun FootButton(
    label: String,
    active: Boolean,
    enabled: Boolean,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    val dark = LocalIsDark.current
    val color = when {
        !enabled -> (if (dark) CCDarkColor.Faint else CCColor.Faint)
        active -> CCColor.Charging
        else -> if (dark) CCDarkColor.Ink else CCColor.Ink
    }
    Row(
        modifier = modifier
            .clickableNoRipple(enabled = enabled, onClick = onClick)
            .padding(vertical = 10.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, contentDescription = null, modifier = Modifier.size(14.dp), tint = color)
        Spacer(Modifier.width(5.dp))
        Text(label, fontSize = 12.5.sp, color = color, fontWeight = if (active) FontWeight.SemiBold else FontWeight.Normal)
    }
}

@Composable
private fun KpiCard(value: String, label: String, valueColor: Color, labelColor: Color, modifier: Modifier) {
    SolidCard(modifier = modifier) {
        Column(
            modifier = Modifier.padding(vertical = 10.dp, horizontal = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(value, fontSize = 20.sp, fontWeight = FontWeight.Bold, color = valueColor)
            Text(label, fontSize = 11.sp, color = labelColor)
        }
    }
}

@Composable
private fun SiteKpi(value: String, label: String, valueColor: Color, bg: Color, modifier: Modifier) {
    Surface(color = bg, shape = RoundedCornerShape(CCRadius.Thumb), modifier = modifier) {
        Column(
            modifier = Modifier.padding(vertical = 8.dp, horizontal = 6.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(value, fontSize = 24.sp, fontWeight = FontWeight.Bold, color = valueColor)
            Text(label, fontSize = 11.sp, color = CCColor.Slate)
        }
    }
}

@Composable
private fun InfoBanner(text: String, tone: Color) {
    val dark = LocalIsDark.current
    SolidCard(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Box(Modifier.size(6.dp).clip(CircleShape).background(tone))
            Text(
                text,
                fontSize = 12.sp,
                color = if (dark) CCDarkColor.Body else CCColor.Body,
                lineHeight = 18.sp,
            )
        }
    }
}

@Composable
private fun LegendDot(color: Color, text: String) {
    val dark = LocalIsDark.current
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
        Box(Modifier.size(6.dp).clip(CircleShape).background(color))
        Text(text, fontSize = 10.5.sp, color = if (dark) CCDarkColor.Slate else CCColor.Slate)
    }
}

@Composable
private fun MetricBox(title: String, value: String, unit: String, hint: String, modifier: Modifier) {
    val dark = LocalIsDark.current
    val ink = if (dark) CCDarkColor.Ink else CCColor.Ink
    val grey = if (dark) CCDarkColor.Grey else CCColor.Grey
    Surface(
        color = if (dark) CCDarkColor.ChipGround.copy(alpha = 0.5f) else CCColor.Chip.copy(alpha = 0.5f),
        shape = RoundedCornerShape(CCRadius.Thumb),
        modifier = modifier,
    ) {
        Column(Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(title, fontSize = 10.5.sp, color = grey)
            Row(verticalAlignment = Alignment.Bottom) {
                Text(value, fontSize = 20.sp, fontWeight = FontWeight.Bold, color = ink)
                if (unit.isNotEmpty()) Text(" $unit", fontSize = 12.sp, color = grey)
            }
            Text(hint, fontSize = 10.sp, color = grey)
        }
    }
}

@Composable
private fun KvRow(label: String, value: String) {
    val dark = LocalIsDark.current
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, fontSize = 13.sp, color = if (dark) CCDarkColor.Grey else CCColor.Grey)
        Text(
            value,
            fontSize = 13.sp,
            color = if (dark) CCDarkColor.Ink else CCColor.Ink,
            fontWeight = FontWeight.Medium,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(start = 12.dp),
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
    val ink = if (dark) CCDarkColor.Ink else CCColor.Ink
    val grey = if (dark) CCDarkColor.Grey else CCColor.Grey
    val notifReady = liveStatus.notificationsEnabled && liveStatus.permissionGranted

    Dialog(onDismissRequest = onDismiss) {
        Surface(
            color = if (dark) CCDarkColor.Card else CCColor.Card,
            shape = RoundedCornerShape(28.dp),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(
                modifier = Modifier.padding(22.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = when (state) {
                            is GuideState.BackgroundPoll -> "开启后台空闲提醒"
                            is GuideState.SubscribePort -> "同步开启充电灵动岛？"
                            is GuideState.Permission -> "需要开启系统通知权限"
                            GuideState.Promoted -> "开启 Android 16 实况胶囊"
                        },
                        fontSize = 19.sp,
                        fontWeight = FontWeight.Bold,
                        color = ink,
                        modifier = Modifier.weight(1f),
                    )
                    DialogCloseIcon(onClick = onDismiss)
                }

                when (state) {
                    is GuideState.BackgroundPoll -> {
                        Text(
                            // 站点名插值（`ChargersPage.tsx:1314`）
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
                            GuidePrimary("立即开启后台轮询", enabled = !liveBusy, onClick = onEnableBackgroundPoll)
                            GuideSecondary("暂不开启", onClick = onDismiss)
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
                                "实况展示" to if (liveStatus.sdkInt >= 36) "Android 16 实况胶囊 + 进度条" else "通知栏常驻进度条",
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
                                    "仅开启 15 分钟后台轮询",
                                    enabled = !liveBusy,
                                    onClick = onEnableBackgroundPoll,
                                )
                            }
                            GuideSecondary("暂不开启", onClick = onDismiss)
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
                                onDismiss()
                                onOpenNotificationSettings()
                            })
                            GuideSecondary("稍后再说", onClick = onDismiss)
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
                                onDismiss()
                                onOpenPromotedSettings()
                            })
                            GuideSecondary("知道了", onClick = onDismiss)
                        }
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
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(44.dp)
            .clip(RoundedCornerShape(CCRadius.Full))
            .then(
                if (enabled) Modifier.clickableNoRipple(onClick = onClick) else Modifier,
            ),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text,
            fontSize = 14.sp,
            fontWeight = FontWeight.SemiBold,
            color = if (LocalIsDark.current) {
                if (enabled) CCDarkColor.Ink else CCDarkColor.Faint
            } else {
                if (enabled) CCColor.Ink else CCColor.Faint
            },
        )
    }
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

/** 弹窗标题右侧关闭图标（无障碍标签「关闭弹窗」）。 */
@Composable
private fun DialogCloseIcon(onClick: () -> Unit) {
    CCIconButton(
        icon = CCIcons.Close,
        contentDescription = "关闭弹窗",
        onClick = onClick,
        modifier = Modifier.size(32.dp),
    )
}

private fun clockOf(iso: String): String = runCatching {
    java.time.OffsetDateTime.parse(iso)
        .toLocalTime()
        .let { String.format(Locale.US, "%02d:%02d", it.hour, it.minute) }
}.getOrElse { "" }

/** 兼容旧代码的入口（旧调用点使用 `campus()` 获取 Application）。 */
@Composable
fun campus(): Campus = LocalContext.current.applicationContext as Campus
