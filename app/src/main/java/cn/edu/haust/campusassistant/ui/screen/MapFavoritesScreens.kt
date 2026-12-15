package cn.edu.haust.campusassistant.ui.screen

import android.content.Intent
import android.location.LocationManager
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.Uri
import android.os.CancellationSignal
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.MyLocation
import androidx.compose.material.icons.filled.NotificationsOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.core.location.LocationManagerCompat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import cn.edu.haust.campusassistant.BuildConfig
import cn.edu.haust.campusassistant.core.common.MapSelection
import cn.edu.haust.campusassistant.core.common.campusPoint
import cn.edu.haust.campusassistant.core.common.distanceMeters
import cn.edu.haust.campusassistant.core.datastore.UserPreferences
import cn.edu.haust.campusassistant.core.design.component.SolidCard
import cn.edu.haust.campusassistant.core.design.theme.LocalIsDark
import cn.edu.haust.campusassistant.core.design.token.CCColor
import cn.edu.haust.campusassistant.core.design.token.CCThemeColor
import cn.edu.haust.campusassistant.core.design.token.CCRadius
import cn.edu.haust.campusassistant.core.design.token.CCSpace
import cn.edu.haust.campusassistant.core.model.Station
import cn.edu.haust.campusassistant.key
import cn.edu.haust.campusassistant.ui.screen.home.CampusMapData
import cn.edu.haust.campusassistant.ui.screen.home.CampusMapStyle
import cn.edu.haust.campusassistant.ui.screen.home.CampusMapView
import cn.edu.haust.campusassistant.ui.screen.home.HomeMapViewMode
import cn.edu.haust.campusassistant.ui.screen.home.JsonCampusSource
import cn.edu.haust.campusassistant.ui.screen.home.MapLibreCampusView
import cn.edu.haust.campusassistant.ui.screen.home.StationPin

interface CampusMapRenderer {
    @Composable
    fun Render(
        sites: List<Station>,
        selected: String?,
        onSelect: (String) -> Unit,
        fail: () -> Unit,
        campusId: String,
    )
}

class VectorRenderer(private val position: Pair<Double, Double>?) : CampusMapRenderer {
    @Composable
    override fun Render(
        sites: List<Station>,
        selected: String?,
        onSelect: (String) -> Unit,
        fail: () -> Unit,
        campusId: String,
    ) {
        val context = LocalContext.current
        val dark = LocalIsDark.current
        // 3D 矢量图（MapLibre）：style 生成与 2D 降级数据都在 IO 线程
        var styleJson by remember { mutableStateOf<String?>(null) }
        var campus by remember { mutableStateOf<CampusMapData.Campus?>(null) }
        var roadLabels by remember { mutableStateOf<List<cn.edu.haust.campusassistant.ui.screen.home.RoadLabelAnchor>>(emptyList()) }
        val bounds = remember(campusId) { cn.edu.haust.campusassistant.ui.screen.home.CampusGeoBounds.of(campusId) }
        LaunchedEffect(dark, campusId) {
            styleJson = null
            withContext(Dispatchers.IO) {
                val source = JsonCampusSource.loadSource(context, campusId) ?: return@withContext
                val details = cn.edu.haust.campusassistant.ui.screen.home.CampusMapDetailBuilder.build(campusId, source.rawGeo())
                roadLabels = details.roadLabels
                styleJson = CampusMapStyle.build(
                    dark = dark,
                    layers = source.rawLayers(),
                    details = details,
                )
                campus = CampusMapData.parse(source)
            }
        }
        val pins = remember(sites, campusId) {
            sites
                .filter { it.longitude != null && it.latitude != null }
                .filter { s ->
                    val detected = cn.edu.haust.campusassistant.ui.screen.home.CampusMapPois.detectCampusFromText(s.name)
                    if (campusId == "xiyuan") detected == "xiyuan" else detected != "xiyuan"
                }
                .map { StationPin(it.key, campusPoint(it.longitude!!, it.latitude!!), it.freePorts) }
        }
        if (styleJson != null) {
            MapLibreCampusView(
                styleJson = styleJson,
                viewMode = HomeMapViewMode.D25,
                resetSeq = 0,
                places = emptyList(),
                selectedId = null,
                alwaysShowLabels = false,
                showBadges = false,
                dark = dark,
                bottomInsetDp = 260,
                userLocation = position,
                locateSeq = 0,
                paused = false,
                modifier = Modifier.fillMaxSize(),
                campusId = campusId,
                bounds = bounds,
                roadLabels = roadLabels,
                onSelect = {},
                onTapEmpty = {},
                pins = pins,
                selectedPinKey = selected,
                onPin = onSelect,
            )
        } else {
            CampusMapView(
                campus = campus,
                selectedId = selected,
                viewMode = HomeMapViewMode.D2,
                dark = LocalIsDark.current,
                onSelect = { b ->
                    val nearest = pins.minByOrNull { p ->
                        distanceMeters(b.center.second, b.center.first, p.point.second, p.point.first)
                    }
                    if (nearest != null &&
                        distanceMeters(b.center.second, b.center.first, nearest.point.second, nearest.point.first) < 150
                    ) {
                        onSelect(nearest.key)
                    } else {
                        Toast.makeText(context, "${b.name} · 附近没有已定位的充电桩", Toast.LENGTH_SHORT).show()
                    }
                },
                onTapEmpty = {},
                pins = pins,
                onPin = onSelect,
                user = position,
            )
        }
    }
}

@Composable
fun MapScreen(onBack: () -> Unit, open: (String, String) -> Unit) {
    val activity = LocalContext.current
    val app = campus()
    val scope = rememberCoroutineScope()
    val prefsLoaded by app.prefs.preferences.collectAsState(initial = null)
    val prefs = prefsLoaded ?: UserPreferences()
    val feed by app.charge.feed.collectAsState()

    var state by remember { mutableStateOf(MapSelection(amap = false, selected = null, onlyFree = false)) }
    var syncedPref by remember { mutableStateOf(false) }
    LaunchedEffect(prefsLoaded) {
        val loaded = prefsLoaded ?: return@LaunchedEffect
        if (!syncedPref) {
            state = state.copy(amap = loaded.preferAmap && loaded.amapPrivacyAccepted)
            syncedPref = true
        }
    }

    var position by remember { mutableStateOf<Pair<Double, Double>?>(null) }
    var failed by remember { mutableStateOf(false) }
    var online by remember { mutableStateOf(false) }
    var consent by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf("") }

    val conn = app.getSystemService(ConnectivityManager::class.java)
    LaunchedEffect(Unit) {
        while (isActive) {
            online = conn.getNetworkCapabilities(conn.activeNetwork)
                ?.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED) == true
            delay(4000)
        }
    }

    val locator = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { result ->
        if (result.values.none { it }) {
            message = "未授权定位权限，保持当前校园图视角"
        } else {
            runCatching {
                val manager = app.getSystemService(LocationManager::class.java)
                val provider = if (manager.isProviderEnabled(LocationManager.GPS_PROVIDER) &&
                    result["android.permission.ACCESS_FINE_LOCATION"] == true
                ) {
                    LocationManager.GPS_PROVIDER
                } else {
                    LocationManager.NETWORK_PROVIDER
                }
                LocationManagerCompat.getCurrentLocation(
                    manager,
                    provider,
                    null as CancellationSignal?,
                    ContextCompat.getMainExecutor(app),
                ) { loc ->
                    if (loc == null) {
                        message = "定位超时，保持当前校园图视角"
                    } else {
                        position = loc.longitude to loc.latitude
                        app.charge.locate(loc.latitude, loc.longitude)
                        message = ""
                    }
                }
            }.onFailure { message = "定位服务暂不可用" }
        }
    }

    val ready = BuildConfig.HAS_AMAP_KEY
    val mode = state.resolve(ready, online, failed)
    // 校区跟随「我的 → 首页地图校区」偏好（`prefs.mapCampus`），空串回退开元
    val campusId = cn.edu.haust.campusassistant.ui.screen.home.CampusLayers.normalize(
        prefs.mapCampus.ifBlank { "kaiyuan" },
    )
    val campusShort = if (campusId == "xiyuan") "西苑" else "开元"
    val sites = remember(feed.sites, state.onlyFree, campusId) {
        feed.sites
            .filter { it.latitude != null && it.longitude != null && (!state.onlyFree || it.freePorts > 0) }
            .filter { s ->
                val detected = cn.edu.haust.campusassistant.ui.screen.home.CampusMapPois.detectCampusFromText(s.name)
                if (campusId == "xiyuan") detected == "xiyuan" else detected != "xiyuan"
            }
    }
    val selected = sites.find { it.key == state.selected }

    Column(modifier = Modifier.fillMaxSize()) {
        BackRow("地图找桩", onBack)
        Row(
            modifier = Modifier
                .padding(horizontal = CCSpace.Side)
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            FilterChip(
                selected = !mode.amap,
                onClick = {
                    state = state.copy(amap = false)
                    scope.launch { app.prefs.setPreferAmap(false) }
                    message = ""
                },
                label = { Text("$campusShort 3D 矢量图") },
            )
            FilterChip(
                selected = mode.amap,
                onClick = {
                    when {
                        !ready -> message = "未配置高德地图 Key，已自动使用$campusShort 3D 矢量图"
                        !online -> message = "当前离线，已自动使用$campusShort 3D 矢量图"
                        prefs.amapPrivacyAccepted -> {
                            failed = false
                            state = state.copy(amap = true)
                            scope.launch { app.prefs.setPreferAmap(true) }
                            message = ""
                        }
                        else -> consent = true
                    }
                },
                label = { Text("高德 3D 地图") },
            )
            FilterChip(
                selected = state.onlyFree,
                onClick = { state = state.copy(onlyFree = !state.onlyFree) },
                label = { Text("仅看空闲") },
            )
            TextButton(
                onClick = {
                    locator.launch(
                        arrayOf(
                            "android.permission.ACCESS_COARSE_LOCATION",
                            "android.permission.ACCESS_FINE_LOCATION",
                        ),
                    )
                },
            ) {
                Icon(Icons.Filled.MyLocation, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(4.dp))
                Text("定位")
            }
        }

        if ((state.amap && !mode.amap) || message.isNotEmpty()) {
            Box(Modifier.padding(horizontal = CCSpace.Side, vertical = 4.dp)) {
                Hint(message.ifEmpty { "高德地图加载失败，已自动降级为$campusShort 3D 矢量图（筛选与选中已保留）" })
            }
        }

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f),
        ) {
            val renderer: CampusMapRenderer = if (mode.amap) amapRenderer else VectorRenderer(position)
            renderer.Render(
                sites = sites,
                selected = state.selected,
                onSelect = { state = state.copy(selected = it) },
                fail = { failed = true },
                campusId = campusId,
            )
        }

        Box(Modifier.padding(horizontal = CCSpace.Side, vertical = 10.dp)) {
            Panel {
                if (selected == null) {
                    Hint("点选地图上的桩点或附近楼栋 · 当前有坐标站点 ${sites.size} 处")
                } else {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Heading(selected.name)
                            val meta = listOfNotNull(
                                operator(selected),
                                selected.distanceMeters?.let { "约 ${it.toInt()} 米" },
                            ).joinToString(" · ")
                            Hint(meta)
                        }
                        Surface(
                            color = if (selected.freePorts > 0) CCThemeColor.availableBg else CCThemeColor.chargingBg,
                            shape = RoundedCornerShape(CCRadius.Full),
                        ) {
                            Text(
                                text = "${selected.freePorts}/${selected.totalPorts} 空闲",
                                color = if (selected.freePorts > 0) CCThemeColor.availableText else CCThemeColor.chargingText,
                                fontSize = 12.5.sp,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                            )
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(
                            onClick = { open(selected.provider, selected.id) },
                            shape = RoundedCornerShape(CCRadius.Tile),
                        ) {
                            Text("查看插口")
                        }
                        TextButton(
                            onClick = { navigateAmap(activity, selected.latitude!!, selected.longitude!!, selected.name) },
                        ) {
                            Text("高德步行")
                        }
                        TextButton(
                            onClick = { navigateBaidu(activity, selected.latitude!!, selected.longitude!!, selected.name) },
                        ) {
                            Text("百度步行")
                        }
                    }
                }
            }
        }
    }

    if (consent) {
        AlertDialog(
            onDismissRequest = { consent = false },
            title = { Text("启用高德地图服务") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("启用高德地图后，高德 SDK 将联网加载地图瓦片并按其隐私政策处理设备与网络信息；你也可以随时切回完全离线的校园矢量图。")
                    TextButton(
                        onClick = {
                            activity.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://lbs.amap.com/pages/privacy/")))
                        },
                    ) {
                        Text("查看高德隐私政策")
                    }
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        consent = false
                        failed = false
                        state = state.copy(amap = true)
                        message = ""
                        scope.launch {
                            app.prefs.setAmapPrivacyAccepted(true)
                            app.prefs.setPreferAmap(true)
                        }
                    },
                ) {
                    Text("同意并启用")
                }
            },
            dismissButton = {
                TextButton(onClick = { consent = false }) { Text("暂不启用") }
            },
        )
    }
}

@Composable
fun FavoritesScreen(
    back: () -> Unit,
    map: () -> Unit,
    open: (String, String) -> Unit,
) {
    val reminders = campus().reminders
    val keys by reminders.favorites.collectAsState()
    val subs by reminders.subscriptions.collectAsState()
    val scope = rememberCoroutineScope()

    LaunchedEffect(Unit) { reminders.sync() }

    Column(modifier = Modifier.fillMaxSize()) {
        if (subs.isNotEmpty()) {
            Box(Modifier.padding(horizontal = CCSpace.Side, vertical = 8.dp)) {
                SolidCard(modifier = Modifier.fillMaxWidth()) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Text("进行中的空闲提醒（${subs.size}）", fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                        LazyColumn(Modifier.heightIn(max = 140.dp)) {
                            items(subs.entries.toList(), key = { it.key }) { entry ->
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Text(entry.value.trim(), fontSize = 13.sp, modifier = Modifier.weight(1f))
                                    TextButton(onClick = { scope.launch { reminders.cancel(entry.key) } }) {
                                        Icon(Icons.Filled.NotificationsOff, contentDescription = null, modifier = Modifier.size(15.dp))
                                        Spacer(Modifier.width(4.dp))
                                        Text("取消")
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
        ChargerListScreen(onBack = back, onOpenMap = map, only = keys)
    }
}
