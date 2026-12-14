package top.qianze.campus.ui.screen

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Map
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch
import top.qianze.campus.Campus
import top.qianze.campus.core.design.component.SolidCard
import top.qianze.campus.core.design.theme.LocalIsDark
import top.qianze.campus.core.design.token.CCColor
import top.qianze.campus.core.design.token.CCDarkColor
import top.qianze.campus.core.design.token.CCRadius
import top.qianze.campus.core.design.token.CCSpace
import top.qianze.campus.core.model.PortStatus
import top.qianze.campus.core.model.Station
import top.qianze.campus.key
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun campus() = LocalContext.current.applicationContext as Campus

@Composable
fun Panel(content: @Composable androidx.compose.foundation.layout.ColumnScope.() -> Unit) {
    SolidCard(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
            content = content,
        )
    }
}

@Composable
fun Heading(text: String) {
    val ink = if (LocalIsDark.current) CCDarkColor.Ink else CCColor.Ink
    Text(text, fontWeight = FontWeight.Bold, fontSize = 18.sp, color = ink)
}

@Composable
fun Hint(text: String) {
    val grey = if (LocalIsDark.current) CCDarkColor.Grey else CCColor.Grey
    Text(text, color = grey, fontSize = 13.sp, lineHeight = 18.sp)
}

fun zoneLabel(zone: String): String = when (zone.trim().lowercase()) {
    "" -> ""
    "north" -> "北区"
    "south" -> "南区"
    "east" -> "东区"
    "west" -> "西区"
    "center", "central" -> "中区"
    "kaiyuan" -> "开元校区"
    "xiyuan" -> "西苑校区"
    "zhoushan" -> "周山校区"
    else -> zone.trim()
}

fun operator(s: Station): String = s.operator.ifBlank {
    when (s.provider) {
        "zzsx" -> "双新电器"
        "isfdz" -> "大功率"
        "lyy", "leyaoyao" -> "乐摇摇"
        else -> "充电桩平台"
    }
}

fun portStatusColors(status: PortStatus): Pair<Color, Color> = when (status) {
    PortStatus.AVAILABLE -> CCColor.AvailableBg to CCColor.AvailableText
    PortStatus.CHARGING -> CCColor.ChargingBg to CCColor.ChargingText
    PortStatus.FAULT -> CCColor.FaultBg to CCColor.FaultText
    PortStatus.OFFLINE -> CCColor.OfflineBg to CCColor.Offline
    PortStatus.UNKNOWN -> CCColor.UnknownBg to CCColor.Unknown
}

fun portStatusDot(status: PortStatus): Color = when (status) {
    PortStatus.AVAILABLE -> CCColor.Available
    PortStatus.CHARGING -> CCColor.Charging
    PortStatus.FAULT -> CCColor.Fault
    PortStatus.OFFLINE -> CCColor.Offline
    PortStatus.UNKNOWN -> CCColor.Unknown
}

private val PROVIDER_OPTIONS = listOf(
    "" to "全部",
    "zzsx" to "双新电器",
    "cdz" to "充电桩平台",
    "leyaoyao" to "乐摇摇",
    "isfdz" to "大功率",
)

@Composable
fun ChargerListScreen(
    onBack: () -> Unit,
    onOpenMap: () -> Unit,
    onOpenStation: (String, String) -> Unit,
    only: Set<String>? = null,
) {
    val charging = campus().charge
    val feed by charging.feed.collectAsState()
    var search by remember { mutableStateOf("") }
    var freeOnly by remember { mutableStateOf(false) }
    var sortByFree by remember { mutableStateOf(false) }
    var providerFilter by remember { mutableStateOf("") }
    val scope = rememberCoroutineScope()
    val dark = LocalIsDark.current
    val ink = if (dark) CCDarkColor.Ink else CCColor.Ink
    val grey = if (dark) CCDarkColor.Grey else CCColor.Grey
    val track = if (dark) CCDarkColor.Chip else CCColor.Chip

    // ── 进入页面自动拉一次 ──────────────────────────────────────────────
    // 根因：上一版只在用户手点「刷新」时才请求，冷启动进到本页会停在
    // `Feed(devices=emptyList, busy=true, timestamp=0)` 的空壳上，
    // 表现为「点进充电桩没信息」的白页。
    // 这里只在「真的没数据且不在请求中」时触发一次，避免与正在进行的请求打重复。
    LaunchedEffect(Unit) {
        if (feed.devices.isEmpty() && !feed.busy) {
            charging.refresh()
        }
    }

    val sites = remember(feed.sites, only, freeOnly, sortByFree, providerFilter, search) {
        val q = search.trim()
        feed.sites.filter { s ->
            (only == null || s.key in only) &&
                (!freeOnly || s.freePorts > 0) &&
                (providerFilter.isEmpty() || s.provider == providerFilter || (providerFilter == "leyaoyao" && s.provider == "lyy")) &&
                (q.isEmpty() || (s.name + operator(s) + s.zone + zoneLabel(s.zone) + s.id).contains(q, ignoreCase = true))
        }.let { list ->
            if (sortByFree) list.sortedByDescending { it.freePorts } else list
        }
    }

    val totalFree = remember(sites) { sites.sumOf { it.freePorts } }
    val totalPorts = remember(sites) { sites.sumOf { it.totalPorts } }

    Column(modifier = Modifier.fillMaxSize()) {
        BackRow(if (only == null) "校园充电" else "我的收藏", onBack)
        LazyColumn(
            contentPadding = PaddingValues(horizontal = CCSpace.Side, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = search,
                        onValueChange = { search = it },
                        placeholder = { Text("搜索楼栋、区域或运营商") },
                        leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                        singleLine = true,
                        shape = RoundedCornerShape(CCRadius.Card),
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        FilterChip(
                            selected = freeOnly,
                            onClick = { freeOnly = !freeOnly },
                            label = { Text("仅看空闲") },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = CCColor.AvailableBg,
                                selectedLabelColor = CCColor.AvailableText,
                            ),
                        )
                        FilterChip(
                            selected = sortByFree,
                            onClick = { sortByFree = !sortByFree },
                            label = { Text("空闲最多") },
                        )
                        if (only == null) {
                            PROVIDER_OPTIONS.forEach { (code, label) ->
                                FilterChip(
                                    selected = providerFilter == code,
                                    onClick = { providerFilter = code },
                                    label = { Text(label) },
                                )
                            }
                        }
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        val summary = if (feed.timestamp > 0) {
                            val fmt = SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date(feed.timestamp))
                            "当前 $totalFree / $totalPorts 空闲 · 更新于 $fmt"
                        } else {
                            "正在连接实时充电数据…"
                        }
                        Text(summary, fontSize = 12.5.sp, color = grey)
                        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            TextButton(onClick = onOpenMap) {
                                Icon(Icons.Filled.Map, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("地图")
                            }
                            TextButton(
                                onClick = { scope.launch { charging.refresh() } },
                                enabled = !feed.busy,
                            ) {
                                Icon(Icons.Filled.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text(if (feed.busy) "刷新中" else "刷新")
                            }
                        }
                    }

                    // 过期缓存叠加提示（CONTRACT §5.1：有缓存但本次刷新失败）
                    if (feed.error != null && feed.timestamp > 0) {
                        Surface(
                            color = CCColor.ChargingBg,
                            shape = RoundedCornerShape(CCRadius.Thumb),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text(
                                text = "${feed.error} · 当前展示上次缓存，状态请以现场为准",
                                color = CCColor.ChargingText,
                                fontSize = 12.5.sp,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                            )
                        }
                    }

                    // 三态严格区分（Loading / Error / Empty）
                    when {
                        feed.busy && sites.isEmpty() -> LoadingSkeleton()
                        feed.error != null && sites.isEmpty() -> {
                            SolidCard(modifier = Modifier.fillMaxWidth()) {
                                Column(
                                    modifier = Modifier.padding(20.dp),
                                    verticalArrangement = Arrangement.spacedBy(10.dp),
                                ) {
                                    Text(feed.error ?: "暂时无法获取充电状态", fontWeight = FontWeight.SemiBold, color = ink)
                                    Hint("请检查网络连接后重试。")
                                    OutlinedButton(onClick = { scope.launch { charging.refresh() } }) {
                                        Text("重新加载")
                                    }
                                }
                            }
                        }
                        sites.isEmpty() -> {
                            SolidCard(modifier = Modifier.fillMaxWidth()) {
                                Column(
                                    modifier = Modifier.padding(20.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    Text(
                                        text = if (only != null) "还没有收藏充电楼栋" else "没有符合条件的充电站点",
                                        fontWeight = FontWeight.SemiBold,
                                        color = ink,
                                    )
                                    Hint(
                                        if (only != null) "进入任意楼栋详情点击「收藏楼栋」，方便下次一键查看。"
                                        else "尝试清空搜索词或取消「仅看空闲」筛选。",
                                    )
                                }
                            }
                        }
                    }
                }
            }

            items(sites, key = { it.key }) { s ->
                val badgeBg = when {
                    s.isOffline -> CCColor.OfflineBg
                    s.isFull -> CCColor.ChargingBg
                    else -> CCColor.AvailableBg
                }
                val badgeFg = when {
                    s.isOffline -> CCColor.Offline
                    s.isFull -> CCColor.ChargingText
                    else -> CCColor.AvailableText
                }
                val badgeText = when {
                    s.isOffline -> "暂无插口数据"
                    s.isFull -> "满载 · 0/${s.totalPorts}"
                    else -> "${s.freePorts} / ${s.totalPorts} 空闲"
                }
                val barColor = when {
                    s.isOffline -> CCColor.Offline
                    s.isFull -> CCColor.Charging
                    else -> CCColor.Available
                }
                SolidCard(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onOpenStation(s.provider, s.id) },
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = s.name,
                                fontWeight = FontWeight.Bold,
                                fontSize = 17.sp,
                                color = ink,
                                modifier = Modifier.weight(1f),
                            )
                            Spacer(Modifier.width(8.dp))
                            Surface(color = badgeBg, shape = RoundedCornerShape(CCRadius.Full)) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                                ) {
                                    Box(
                                        Modifier
                                            .size(6.dp)
                                            .clip(CircleShape)
                                            .background(barColor),
                                    )
                                    Text(
                                        text = badgeText,
                                        color = badgeFg,
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.SemiBold,
                                    )
                                }
                            }
                        }
                        val meta = listOfNotNull(
                            operator(s),
                            zoneLabel(s.zone).takeIf(String::isNotBlank),
                            s.distanceMeters?.let { "约 ${it.toInt()} 米" },
                            s.maxElapsedMinutes?.takeIf { it > 0 }?.let { "最长已充 ${it / 60}h${it % 60}m" },
                        ).joinToString(" · ")
                        Hint(meta)
                        if (s.totalPorts > 0) {
                            val ratio = (s.freePorts.toFloat() / s.totalPorts.toFloat()).coerceIn(0f, 1f)
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(6.dp)
                                    .clip(RoundedCornerShape(CCRadius.Full))
                                    .background(track),
                            ) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth(if (s.isFull) 1f else ratio)
                                        .height(6.dp)
                                        .clip(RoundedCornerShape(CCRadius.Full))
                                        .background(if (s.isFull) CCColor.Charging.copy(alpha = 0.45f) else barColor),
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
