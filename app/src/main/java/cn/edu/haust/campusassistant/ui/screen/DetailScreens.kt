package cn.edu.haust.campusassistant.ui.screen

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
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
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Navigation
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.NotificationsNone
import androidx.compose.material.icons.filled.QrCodeScanner
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.StarBorder
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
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
import cn.edu.haust.campusassistant.core.common.elapsedCopy
import cn.edu.haust.campusassistant.core.common.portLabel
import cn.edu.haust.campusassistant.core.design.theme.LocalIsDark
import cn.edu.haust.campusassistant.core.design.token.CCColor
import cn.edu.haust.campusassistant.core.design.token.CCDarkColor
import cn.edu.haust.campusassistant.core.design.token.CCThemeColor
import cn.edu.haust.campusassistant.core.design.token.CCRadius
import cn.edu.haust.campusassistant.core.design.token.CCSpace
import cn.edu.haust.campusassistant.core.model.Connector
import cn.edu.haust.campusassistant.core.model.PortStatus
import cn.edu.haust.campusassistant.core.model.Station
import cn.edu.haust.campusassistant.devicePortKey
import cn.edu.haust.campusassistant.key

fun navigateAmap(context: Context, lat: Double, lon: Double, label: String) {
    val encoded = Uri.encode(label)
    val amap = Intent(
        Intent.ACTION_VIEW,
        Uri.parse("https://uri.amap.com/navigation?to=$lon,$lat,$encoded&mode=walk&coordinate=gaode&callnative=1"),
    ).setPackage("com.autonavi.minimap")
    runCatching { context.startActivity(amap) }
        .recoverCatching {
            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("geo:$lat,$lon?q=$lat,$lon($encoded)")))
        }
        .onFailure { Toast.makeText(context, "未安装可用地图应用", Toast.LENGTH_SHORT).show() }
}

fun navigateBaidu(context: Context, lat: Double, lon: Double, label: String) {
    val encoded = Uri.encode(label)
    val baidu = Intent(
        Intent.ACTION_VIEW,
        Uri.parse("baidumap://map/direction?destination=name:$encoded|latlng:$lat,$lon&coord_type=gcj02&mode=walking"),
    ).setPackage("com.baidu.BaiduMap")
    runCatching { context.startActivity(baidu) }
        .recoverCatching {
            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("geo:$lat,$lon?q=$lat,$lon($encoded)")))
        }
        .onFailure { Toast.makeText(context, "未安装百度地图或系统地图", Toast.LENGTH_SHORT).show() }
}

fun navigate(context: Context, lat: Double, lon: Double, label: String) =
    navigateAmap(context, lat, lon, label)

/**
 * 拉起微信「扫一扫」。
 *
 * 用途：`isfdz`（大功率）这类只返回站级汇总、没有单口明细的平台，
 * 用户必须到现场扫桩上的二维码才能开充。这里直接跳到微信扫一扫，
 * 省掉「打开微信 → 发现 → 扫一扫」三步。
 *
 * 兜底：没装微信 / 跳转被拒时，退回系统相机扫码 Intent（多数 ROM 支持），
 * 再失败则提示用户手动打开微信。
 */
fun scanChargerQr(context: Context) {
    val wechat = Intent().apply {
        setClassName("com.tencent.mm", "com.tencent.mm.ui.LauncherUI")
        putExtra("LauncherUI.From.Scaner.Shortcut", true)
        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }
    runCatching { context.startActivity(wechat) }
        .recoverCatching {
            // 部分 ROM 不认 LauncherUI 的扫码 extra，改用微信的扫一扫 deeplink
            context.startActivity(
                Intent(Intent.ACTION_VIEW, Uri.parse("weixin://scanqrcode"))
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            )
        }
        .onFailure {
            Toast.makeText(context, "未安装微信，请手动打开微信扫一扫", Toast.LENGTH_SHORT).show()
        }
}

fun statusName(s: PortStatus): String = when (s) {
    PortStatus.AVAILABLE -> "空闲"
    PortStatus.CHARGING -> "充电中"
    PortStatus.OFFLINE -> "离线"
    PortStatus.FAULT -> "故障"
    else -> "未知"
}

/**
 * 设备级汇总面板 —— 平台只给 `freePorts` / `totalPorts` / `chargingPorts`、
 * 不给 `connectors` 时使用。
 *
 * 这是 isfdz（大功率 / 爱闪充）这类平台的真实形态：整站能算出空闲数，
 * 但拆不到单口。用户需要看到的是「这个设备还有几个空位」，而不是一句空提示。
 */
@Composable
private fun AggregatePanel(free: Int, total: Int, charging: Int) {
    val toneBg = if (free > 0) CCThemeColor.availableBg else CCThemeColor.chargingBg
    val toneFg = if (free > 0) CCThemeColor.availableText else CCThemeColor.chargingText
    Surface(
        color = toneBg,
        shape = RoundedCornerShape(CCRadius.Thumb),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Text(
                text = "该设备空闲 $free / 共 $total" +
                    if (charging > 0) "（$charging 个充电中）" else "",
                color = toneFg,
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold,
            )
            Text(
                text = "该平台暂不返回单口明细，请按现场指示灯扫码充电",
                color = toneFg,
                fontSize = 12.sp,
            )
        }
    }
}

/**
 * 「没有单口可点」时的兜底操作：步行导航 + 微信扫码。
 *
 * 两种汇总面板（设备级 / 站点级）都复用这一段，避免重复代码。
 * 没有坐标时只显示扫码按钮。
 */
@Composable
private fun ChargerFallbackActions(
    context: Context,
    name: String,
    lat: Double?,
    lon: Double?,
) {
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        if (lat != null && lon != null) {
            TextButton(onClick = { navigateAmap(context, lat, lon, name) }) {
                Icon(
                    Icons.Filled.Navigation,
                    contentDescription = null,
                    modifier = Modifier.size(16.dp),
                )
                Spacer(Modifier.width(4.dp))
                Text("步行导航到该站")
            }
        }
        TextButton(onClick = { scanChargerQr(context) }) {
            Text("微信扫码")
        }
    }
}

@Composable
fun StationDetailScreen(
    provider: String,
    stationId: String,
    onBack: () -> Unit,
    onOpenPort: (String, String, String) -> Unit,
) {
    val context = LocalContext.current
    val charging = campus().charge
    val feed by charging.feed.collectAsState()
    val selected = feed.devices.find { it.provider == provider && it.id == stationId }
    val members = feed.devices.filter { it.key == selected?.key }
    var status by remember { mutableStateOf("正在拉取实时插口状态…") }
    val dark = LocalIsDark.current
    val ink = if (dark) CCDarkColor.Ink else CCColor.Ink

    LaunchedEffect(selected?.key) {
        if (selected != null) {
            status = runCatching {
                charging.detail(selected)
                "实时插口状态已刷新"
            }.getOrDefault("未能刷新最新数据 · 当前展示缓存，请以现场为准")
        }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        BackRow(selected?.name ?: "站点详情", onBack)
        LazyColumn(
            contentPadding = PaddingValues(horizontal = CCSpace.Side, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item {
                Panel {
                    if (selected != null) {
                        val freeSum = members.sumOf { it.freePorts }
                        val totalSum = members.sumOf { it.totalPorts }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Heading(selected.name)
                                Hint(
                                    listOfNotNull(
                                        operator(selected),
                                        // ⚠️ 必须走 zoneLabel()：后端 zone 是英文键（north/south/...），
                                        // 直接拼会漏出「north」这种原始键（上一版的缺陷）。
                                        zoneLabel(selected.zone).takeIf(String::isNotBlank),
                                        "${members.size} 台设备",
                                    ).joinToString(" · "),
                                )
                            }
                            val pillBg = if (freeSum > 0) CCThemeColor.availableBg else CCThemeColor.chargingBg
                            val pillFg = if (freeSum > 0) CCThemeColor.availableText else CCThemeColor.chargingText
                            Surface(color = pillBg, shape = RoundedCornerShape(CCRadius.Full)) {
                                Text(
                                    text = if (totalSum == 0) "暂无插口数据" else "$freeSum / $totalSum 空闲",
                                    color = pillFg,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                                )
                            }
                        }
                        Hint(status)
                        SubscriptionButtons(selected, null)
                        val lat = selected.latitude
                        val lon = selected.longitude
                        if (lat != null && lon != null) {
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                TextButton(onClick = { navigateAmap(context, lat, lon, selected.name) }) {
                                    Icon(Icons.Filled.Navigation, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("高德步行导航")
                                }
                                TextButton(onClick = { navigateBaidu(context, lat, lon, selected.name) }) {
                                    Text("百度导航")
                                }
                            }
                        }
                    } else {
                        Hint("未找到对应站点数据，请返回列表刷新。")
                    }
                }
            }

            items(members, key = { it.id }) { s ->
                Panel {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = listOf(s.name, zoneLabel(s.zone))
                                    .filter(String::isNotBlank)
                                    .joinToString(" "),
                                fontWeight = FontWeight.Bold,
                                fontSize = 16.sp,
                                color = ink,
                            )
                            Hint("${operator(s)} · 设备号 ${s.id}")
                        }
                        Hint("${s.freePorts}/${s.totalPorts} 空闲")
                    }
                    if (s.connectors.isEmpty()) {
                        // ── 站级汇总型平台（isfdz / 大功率）──────────────────────
                        // 实测生产数据：`isfdz` 的设备级字段全是 0（`freePorts=0`、
                        // `totalPorts=0`、`connectors=[]`），**只有站点聚合层**
                        // （顶部那张卡的 7/10）有真实数字。
                        // 上一版因此每台设备都显示「0/0 空闲 + 暂无插口明细」，
                        // 与页面顶部的「7 / 10 空闲」自相矛盾，用户完全无法理解。
                        //
                        // 本版：
                        // 1. 设备级有汇总（freePorts/totalPorts 任一 > 0）→ 展示设备汇总
                        // 2. 设备级全 0 但站点级有数 → 明确说明「该平台只提供整站汇总」，
                        //    把用户注意力引回顶部站级数字 + 引导扫码/导航
                        // 3. 两者都没有 → 才说「可能是离线或未接入」
                        val deviceHasAggregate =
                            s.freePorts > 0 || s.totalPorts > 0 || s.chargingPorts > 0
                        // ⚠️ 必须用 `members` 求和，不能用 `selected`：
                        // `selected` 是**单台设备**（feed.devices.find {...}），
                        // isfdz 的设备级字段全是 0，只有整站聚合（members）才有 7/10。
                        val siteFreeSum = members.sumOf { it.freePorts }
                        val siteTotalSum = members.sumOf { it.totalPorts }
                        val siteHasAggregate = siteTotalSum > 0 || siteFreeSum > 0
                        when {
                            deviceHasAggregate -> {
                                AggregatePanel(
                                    free = s.freePorts,
                                    total = s.totalPorts,
                                    charging = s.chargingPorts,
                                )
                                ChargerFallbackActions(context, s.name, s.latitude, s.longitude)
                            }
                            siteHasAggregate -> {
                                // 该平台不给设备级明细 —— 显示整站汇总并解释
                                Surface(
                                    color = CCColor.AvailableBg,
                                    shape = RoundedCornerShape(CCRadius.Thumb),
                                    modifier = Modifier.fillMaxWidth(),
                                ) {
                                    Column(
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                        verticalArrangement = Arrangement.spacedBy(4.dp),
                                    ) {
                                        Text(
                                            text = "该平台只提供整站汇总：空闲 $siteFreeSum / 共 $siteTotalSum",
                                            color = CCColor.AvailableText,
                                            fontSize = 13.sp,
                                            fontWeight = FontWeight.SemiBold,
                                        )
                                        Text(
                                            text = "不支持单台设备/单口明细，请按现场指示灯扫码充电",
                                            color = CCColor.AvailableText,
                                            fontSize = 12.sp,
                                        )
                                    }
                                }
                                ChargerFallbackActions(context, s.name, s.latitude, s.longitude)
                            }
                            else -> {
                                Hint("该设备暂无插口明细，也没有返回站级空闲数，可能是离线或未接入。")
                            }
                        }
                    } else {
                        s.connectors.chunked(3).forEach { row ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                row.forEach { c ->
                                    val (bg, fg) = portStatusColors(c.status)
                                    val dot = portStatusDot(c.status)
                                    Surface(
                                        onClick = { onOpenPort(s.provider, s.id, c.connectorId) },
                                        modifier = Modifier.weight(1f),
                                        shape = RoundedCornerShape(14.dp),
                                        color = bg,
                                    ) {
                                        Column(
                                            modifier = Modifier.padding(vertical = 12.dp, horizontal = 6.dp),
                                            horizontalAlignment = Alignment.CenterHorizontally,
                                            verticalArrangement = Arrangement.spacedBy(4.dp),
                                        ) {
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                                            ) {
                                                Box(Modifier.size(6.dp).clip(CircleShape).background(dot))
                                                Text(
                                                    text = "${portLabel(c.connectorId)} 号口",
                                                    fontWeight = FontWeight.Bold,
                                                    fontSize = 14.sp,
                                                    color = fg,
                                                )
                                            }
                                            val subText = if (c.status == PortStatus.CHARGING && c.elapsedMinutes != null) {
                                                val mins = c.elapsedMinutes!!
                                                "${mins / 60}h${mins % 60}m"
                                            } else {
                                                statusName(c.status)
                                            }
                                            Text(subText, fontSize = 11.5.sp, color = fg.copy(alpha = 0.85f))
                                        }
                                    }
                                }
                                repeat(3 - row.size) { Spacer(Modifier.weight(1f)) }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun PortDetailScreen(
    provider: String,
    stationId: String,
    connectorId: String,
    onBack: () -> Unit,
) {
    val context = LocalContext.current
    val feed by campus().charge.feed.collectAsState()
    val s = feed.devices.find { it.provider == provider && it.id == stationId }
    val c = s?.connectors?.find { it.connectorId == connectorId }
    val dark = LocalIsDark.current
    val ink = if (dark) CCDarkColor.Ink else CCColor.Ink
    val track = if (dark) CCDarkColor.Chip else CCColor.Chip

    Column(modifier = Modifier.fillMaxSize()) {
        BackRow("插口详情", onBack)
        if (s == null || c == null) {
            Box(Modifier.padding(16.dp)) {
                Hint("插口数据已变化，请返回刷新。")
            }
            return
        }
        val (bg, fg) = portStatusColors(c.status)
        val dot = portStatusDot(c.status)
        Column(
            modifier = Modifier
                .verticalScroll(rememberScrollState())
                .padding(horizontal = CCSpace.Side, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Panel {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Heading(listOf(s.name, zoneLabel(s.zone)).filter(String::isNotBlank).joinToString(" "))
                        Hint("${operator(s)} · 设备号 ${s.id}")
                    }
                    Surface(color = bg, shape = RoundedCornerShape(CCRadius.Full)) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp),
                        ) {
                            Box(Modifier.size(7.dp).clip(CircleShape).background(dot))
                            Text(statusName(c.status), color = fg, fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                        }
                    }
                }
                Spacer(Modifier.height(4.dp))
                Text(
                    text = "${portLabel(connectorId)} 号口",
                    fontWeight = FontWeight.Black,
                    fontSize = 34.sp,
                    color = ink,
                )
                if (c.status == PortStatus.CHARGING) {
                    c.elapsedMinutes?.let { mins ->
                        Text(elapsedCopy(mins), color = CCThemeColor.chargingText, fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                        val progress = (mins.toFloat() / 720f).coerceIn(0f, 1f)
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(8.dp)
                                .clip(RoundedCornerShape(CCRadius.Full))
                                .background(track),
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth(progress)
                                    .height(8.dp)
                                    .clip(RoundedCornerShape(CCRadius.Full))
                                    .background(CCColor.Charging),
                            )
                        }
                    }
                    if (s.provider == "cdz") {
                        c.power?.let { Hint("实时功率 ${"%.1f".format(it)} W") }
                    }
                } else if (c.status == PortStatus.AVAILABLE) {
                    Text(
                        text = "当前空闲 · 可前往核对插口号扫码充电",
                        color = CCColor.AvailableText,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 14.sp,
                    )
                } else if (c.status == PortStatus.FAULT) {
                    Text("设备上报故障，建议改选相邻空闲插口。", color = CCThemeColor.faultText, fontSize = 14.sp)
                } else {
                    Hint("插口当前离线或状态未知，请以现场指示灯为准。")
                }
            }

            Panel {
                SubscriptionButtons(s, c)
            }

            Panel {
                Heading("微信扫码充电引导")
                Text(
                    text = "1. 前往「${s.name}」找到设备号「${s.id}」\n" +
                        "2. 核对机身原始插口编号「${portLabel(connectorId)} 号口」\n" +
                        "3. 打开微信扫一扫扫描桩身二维码，在「${operator(s)}」小程序内确认启动",
                    color = if (dark) CCDarkColor.Body else CCColor.Body,
                    fontSize = 14.sp,
                    lineHeight = 22.sp,
                )
                Button(
                    onClick = {
                        val intent = context.packageManager.getLaunchIntentForPackage("com.tencent.mm")
                        if (intent == null) {
                            Toast.makeText(context, "未检测到微信，请先安装微信", Toast.LENGTH_SHORT).show()
                        } else {
                            context.startActivity(intent)
                        }
                    },
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(CCRadius.Tile),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (c.status == PortStatus.AVAILABLE) CCThemeColor.iris else CCColor.Offline,
                        contentColor = Color.White,
                    ),
                ) {
                    Icon(Icons.Filled.QrCodeScanner, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(if (c.status == PortStatus.AVAILABLE) "去微信扫码充电" else "打开微信（当前非空闲）")
                }
                OutlinedButton(
                    onClick = {
                        val text = "${s.name} ${zoneLabel(s.zone)} · ${operator(s)} 设备 ${s.id} · ${portLabel(connectorId)} 号口".trim()
                        context.getSystemService(ClipboardManager::class.java)
                            .setPrimaryClip(ClipData.newPlainText("充电站点", text))
                        Toast.makeText(context, "已复制楼栋、设备号与插口号", Toast.LENGTH_SHORT).show()
                    },
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(CCRadius.Tile),
                ) {
                    Icon(Icons.Filled.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("复制楼栋与设备号")
                }
                val lat = s.latitude
                val lon = s.longitude
                if (lat != null && lon != null) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        TextButton(onClick = { navigateAmap(context, lat, lon, s.name) }) {
                            Icon(Icons.Filled.Navigation, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("高德步行导航")
                        }
                        TextButton(onClick = { navigateBaidu(context, lat, lon, s.name) }) {
                            Text("百度导航")
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun SubscriptionButtons(site: Station, port: Connector?) {
    val reminders = campus().reminders
    val scope = rememberCoroutineScope()
    val subs by reminders.subscriptions.collectAsState()
    val favorites by reminders.favorites.collectAsState()
    val key = if (port == null) site.key else devicePortKey(site, port)
    val subscribed = key in subs
    val favorited = site.key in favorites

    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) scope.launch { reminders.toggle(site, port, true) }
        else reminders.banner.value = "未授予通知权限，无法发送空闲提醒"
    }

    Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
        if (port == null) {
            OutlinedButton(
                onClick = { scope.launch { reminders.toggle(site, null, false) } },
                modifier = Modifier.weight(1f),
                shape = RoundedCornerShape(CCRadius.Tile),
            ) {
                Icon(
                    imageVector = if (favorited) Icons.Filled.Star else Icons.Filled.StarBorder,
                    contentDescription = null,
                    modifier = Modifier.size(16.dp),
                )
                Spacer(Modifier.width(6.dp))
                Text(if (favorited) "取消收藏" else "收藏楼栋")
            }
        }
        Button(
            onClick = {
                val perm = reminders.permitted
                if (!subscribed && !perm.available && perm.permission != null) {
                    ask.launch(perm.permission!!)
                } else {
                    scope.launch { reminders.toggle(site, port, true) }
                }
            },
            modifier = Modifier.weight(1f),
            shape = RoundedCornerShape(CCRadius.Tile),
            colors = ButtonDefaults.buttonColors(
                containerColor = if (subscribed) CCThemeColor.chip else CCThemeColor.iris,
                contentColor = if (subscribed) CCThemeColor.iris else Color.White,
            ),
        ) {
            Icon(
                imageVector = if (subscribed) Icons.Filled.NotificationsActive else Icons.Filled.NotificationsNone,
                contentDescription = null,
                modifier = Modifier.size(16.dp),
            )
            Spacer(Modifier.width(6.dp))
            Text(if (subscribed) "取消空闲提醒" else "空了提醒我")
        }
    }
    Hint("后台约每 15 分钟轮询后端待发事件（WorkManager），受系统省电策略影响，非精确实时推送。")
}
