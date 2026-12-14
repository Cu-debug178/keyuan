package top.qianze.campus.ui.screen

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.coroutines.withContext
import top.qianze.campus.BuildConfig
import top.qianze.campus.core.datastore.UpdateSettings
import top.qianze.campus.core.datastore.UserPreferences
import top.qianze.campus.core.design.component.CCSettingDivider
import top.qianze.campus.core.design.component.CCSwitch
import top.qianze.campus.core.design.component.clickableNoRipple
import top.qianze.campus.core.design.icon.CCIcons
import top.qianze.campus.core.design.token.CCColor
import top.qianze.campus.core.design.token.CCRadius
import top.qianze.campus.core.design.token.CCSpace
import top.qianze.campus.ui.screen.campus
import java.time.LocalDate

/**
 * 软件更新页 —— 1:1 移植参考端 `components/ImmersiveUpdateView.tsx`（560 行）的
 * `overview / notes / settings / history` 四步。
 *
 * ## 与参考端的实现差异（如实登记）
 * 本端没有原生 `AppUpdater` 插件（P3 范围），因此：
 * - 清单拉取改为经 `:core:network` 白名单外的**公开分发仓库静态 JSON**
 *   （`raw.githubusercontent.com / gh-proxy / jsDelivr`）读取；这些不是校园域名，
 *   严禁走 `CampusHttpClient`（它只放行官方域名）。这里用一个独立的只读 OkHttp GET，
 *   只发 GET、不携带任何凭据/Cookie。
 * - 「下载并安装 APK」在 P3 接入 `AppUpdaterPlugin` 前不提供假下载：发现新版本时展示
 *   更新说明与「在浏览器打开下载页」。
 * - 「历史发布日志」内置参考端 `changelog-snapshot.ts` 的 9 个版本作为离线兜底。
 */
@Composable
fun UpdateScreen(
    onBack: () -> Unit,
    onToast: (String) -> Unit = {},
) {
    val app = campus()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val prefs by app.prefs.preferences.collectAsState(initial = UserPreferences())
    val settings = prefs.updateSettings

    var step by remember { mutableStateOf("overview") }
    var checking by remember { mutableStateOf(false) }
    var statusHint by remember { mutableStateOf("") }
    var available by remember { mutableStateOf<RemoteRelease?>(null) }
    var history by remember { mutableStateOf(BUNDLED_CHANGELOG) }
    var historyLoading by remember { mutableStateOf(false) }
    var historyFromCloud by remember { mutableStateOf(false) }
    var notesExpanded by remember { mutableStateOf(true) }

    fun openExternal(url: String) {
        runCatching {
            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        }
    }

    suspend fun fetchManifest(includeBeta: Boolean): Result<RemoteManifest?> = withContext(Dispatchers.IO) {
        runCatching {
            val urls = buildList {
                for (prefix in GITHUB_MIRROR_PREFIXES) add("$prefix$RAW_MANIFEST")
                add(RAW_MANIFEST)
                add("https://cdn.jsdelivr.net/gh/$UPDATE_REPO@main/$MANIFEST_FILE")
            }
            var body: String? = null
            for (u in urls) {
                val res = runCatching { httpGetText(u) }.getOrNull()
                if (res != null) {
                    body = res
                    break
                }
            }
            if (body == null) null else parseManifest(body, includeBeta)
        }
    }

    fun runCheck(silent: Boolean) {
        if (!silent) {
            checking = true
            statusHint = ""
        }
        scope.launch {
            try {
                val res = fetchManifest(settings.includeBeta)
                if (res.isFailure) {
                    if (!silent) {
                        statusHint = res.exceptionOrNull()?.message ?: "检查更新失败，请检查网络后重试"
                        onToast(statusHint)
                    }
                    return@launch
                }
                val manifest = res.getOrNull()
                val best = manifest?.best
                if (best != null) {
                    available = best
                    if (!silent) {
                        statusHint = "发现新版本 v${best.versionName}"
                    } else if (best.versionName != settings.ignoredVersion) {
                        available = best
                    }
                } else {
                    available = null
                    if (!silent) {
                        statusHint = "当前 v${BuildConfig.VERSION_NAME} 已是最新版本"
                        onToast(statusHint)
                    }
                }
                if (manifest?.changelog?.isNotEmpty() == true) {
                    history = manifest.changelog
                    historyFromCloud = true
                }
                if (silent) {
                    app.prefs.setUpdateSettings(settings.copy(lastAutoCheckDay = LocalDate.now().toString()))
                }
            } finally {
                if (!silent) checking = false
            }
        }
    }

    // 静默自动检查一次（对齐参考端 mount 后 1800ms 自动检查）
    LaunchedEffect(Unit) {
        if (!settings.autoCheck) return@LaunchedEffect
        if (settings.lastAutoCheckDay == LocalDate.now().toString()) return@LaunchedEffect
        runCheck(silent = true)
    }

    val topTitle = when (step) {
        "notes" -> "更新说明"
        "settings" -> "自动更新设置"
        "history" -> "历史发布日志"
        else -> "软件更新"
    }
    val displayVersion = available?.versionName ?: BuildConfig.VERSION_NAME

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.linearGradient(
                    listOf(Color(0xFF0B0E29), Color(0xFF1D1E56), Color(0xFF2A246D), Color(0xFF101438)),
                ),
            ),
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.statusBars)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            // 顶栏（`.pf-upd-topbar`）
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(RoundedCornerShape(CCRadius.Full))
                        .background(Color(0x1FFFFFFF))
                        .border(1.dp, Color(0x29FFFFFF), RoundedCornerShape(CCRadius.Full))
                        .clickableNoRipple {
                            when (step) {
                                "overview" -> onBack()
                                else -> step = "overview"
                            }
                        },
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(CCIcons.Left, contentDescription = "返回", tint = Color.White, modifier = Modifier.size(18.dp))
                }
                Text(topTitle, color = Color(0xFFF6F7FB), fontSize = 18.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
            }

            when (step) {
                "overview" -> {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 20.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .size(136.dp)
                                .clip(RoundedCornerShape(CCRadius.Full))
                                .background(Color(0x1AFFFFFF))
                                .border(1.dp, Color(0x24FFFFFF), RoundedCornerShape(CCRadius.Full)),
                            contentAlignment = Alignment.Center,
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(88.dp)
                                    .clip(RoundedCornerShape(22.dp))
                                    .background(Brush.verticalGradient(listOf(CCColor.IrisTop, CCColor.Iris))),
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(CCIcons.Cat, contentDescription = null, tint = Color.White, modifier = Modifier.size(44.dp))
                            }
                        }
                        Spacer(Modifier.height(6.dp))
                        Text(displayVersion, color = Color(0xFFF6F7FB), fontSize = 22.sp, fontWeight = FontWeight.Bold)
                        Text("科小喵", color = Color(0xFFF6F7FB), fontSize = 28.sp, fontWeight = FontWeight.Bold)
                        Text(
                            text = if (available != null) "正式版" else "当前 v${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})",
                            color = Color(0xB8FFFFFF),
                            fontSize = 13.sp,
                        )
                    }

                    // 玻璃状态卡（`.pf-upd-glass-card`）
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(22.dp))
                            .background(Color(0x14FFFFFF))
                            .border(1.dp, Color(0x1FFFFFFF), RoundedCornerShape(22.dp))
                            .padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    if (available != null) "发现新版本" else if (checking) "正在检查云端版本…" else "已是最新版本",
                                    color = Color(0xFFF6F7FB),
                                    fontSize = 15.5.sp,
                                    fontWeight = FontWeight.Bold,
                                )
                                if (statusHint.isNotEmpty()) {
                                    Spacer(Modifier.height(3.dp))
                                    Text(statusHint, color = Color(0xB8FFFFFF), fontSize = 12.sp)
                                }
                            }
                            if (available != null) {
                                Text("v${available!!.versionName}", color = Color(0xFFA99CF0), fontSize = 12.5.sp)
                            }
                        }
                        if (available != null) {
                            Text(
                                "查看更新说明 ›",
                                color = Color.White,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(CCRadius.Full))
                                    .background(Color(0x26FFFFFF))
                                    .clickableNoRipple { step = "notes" }
                                    .padding(vertical = 11.dp),
                                textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                            )
                        } else {
                            Text(
                                "更新通道：${if (settings.includeBeta) "正式版 + Beta" else "仅正式版"}",
                                color = Color.White,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(CCRadius.Full))
                                    .background(Color(0x26FFFFFF))
                                    .clickableNoRipple { step = "settings" }
                                    .padding(vertical = 11.dp),
                                textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                            )
                        }
                    }

                    // 主按钮（白色 CTA）
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(50.dp)
                            .clip(RoundedCornerShape(CCRadius.Full))
                            .background(Color.White.copy(alpha = if (checking) 0.6f else 1f))
                            .clickableNoRipple(enabled = !checking) {
                                if (available != null) {
                                    openExternal("https://github.com/$UPDATE_REPO/releases")
                                } else {
                                    runCheck(silent = false)
                                }
                            },
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = if (available != null) "前往下载并安装" else if (checking) "正在检查云端版本…" else "立即检查更新",
                            color = Color(0xFF101438),
                            fontSize = 16.sp,
                            fontWeight = FontWeight.SemiBold,
                        )
                    }

                    if (available != null) {
                        Text(
                            "忽略此版本提醒",
                            color = Color(0xB8FFFFFF),
                            fontSize = 13.sp,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickableNoRipple {
                                    scope.launch {
                                        app.prefs.setUpdateSettings(
                                            settings.copy(ignoredVersion = available!!.versionName),
                                        )
                                        onToast("已忽略 v${available!!.versionName} 的提醒")
                                        onBack()
                                    }
                                }
                                .padding(vertical = 10.dp),
                            textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                        )
                    }

                    // 快捷入口（菜单里也有，这里平铺方便触达）
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        UpdateLinkButton("自动更新设置", Modifier.weight(1f)) { step = "settings" }
                        UpdateLinkButton("历史发布日志", Modifier.weight(1f)) { step = "history" }
                    }
                    Spacer(Modifier.height(20.dp))
                }

                "notes" -> {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(22.dp))
                            .background(Color(0x14FFFFFF))
                            .border(1.dp, Color(0x1FFFFFFF), RoundedCornerShape(22.dp))
                            .padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text("软件版本", color = Color(0xB8FFFFFF), fontSize = 13.sp, modifier = Modifier.weight(1f))
                            Text("v$displayVersion", color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                        }
                        Box(
                            Modifier
                                .fillMaxWidth()
                                .height(0.6.dp)
                                .background(Color(0x1FFFFFFF)),
                        )
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickableNoRipple { notesExpanded = !notesExpanded },
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text("更新说明", color = Color.White, fontSize = 14.5.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                            Icon(
                                if (notesExpanded) CCIcons.ChevronUp else CCIcons.Arrow,
                                contentDescription = null,
                                tint = Color(0xB8FFFFFF),
                                modifier = Modifier.size(16.dp),
                            )
                        }
                        if (notesExpanded && available != null) {
                            available!!.notes.split('\n').filter { it.isNotBlank() }.forEach { line ->
                                Text(
                                    "• " + line.trim().removePrefix("- ").removePrefix("* "),
                                    color = Color(0xD8FFFFFF),
                                    fontSize = 13.sp,
                                    lineHeight = 20.sp,
                                )
                            }
                        }
                        if (available != null) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(48.dp)
                                    .clip(RoundedCornerShape(CCRadius.Full))
                                    .background(Color.White)
                                    .clickableNoRipple { openExternal("https://github.com/$UPDATE_REPO/releases") },
                                contentAlignment = Alignment.Center,
                            ) {
                                Text("前往下载并安装", color = Color(0xFF101438), fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                            }
                        }
                    }
                }

                "settings" -> {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(22.dp))
                            .background(Color(0x14FFFFFF))
                            .border(1.dp, Color(0x1FFFFFFF), RoundedCornerShape(22.dp))
                            .padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("自动检查更新", color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                                Spacer(Modifier.height(2.dp))
                                Text("每次打开应用时静默检查云端新版本并弹窗提醒", color = Color(0xB8FFFFFF), fontSize = 12.5.sp)
                            }
                            CCSwitch(
                                checked = settings.autoCheck,
                                onChange = { next ->
                                    scope.launch { app.prefs.setUpdateSettings(settings.copy(autoCheck = next)) }
                                },
                                label = "自动检查更新",
                            )
                        }
                        Spacer(Modifier.height(8.dp))
                        Box(Modifier.fillMaxWidth().height(0.6.dp).background(Color(0x1FFFFFFF)))
                        Spacer(Modifier.height(8.dp))
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("接收 Beta 版更新", color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                                Spacer(Modifier.height(2.dp))
                                Text("抢先体验新功能；同版本正式版发布后也会自动提示", color = Color(0xB8FFFFFF), fontSize = 12.5.sp)
                            }
                            CCSwitch(
                                checked = settings.includeBeta,
                                onChange = { next ->
                                    scope.launch {
                                        app.prefs.setUpdateSettings(settings.copy(includeBeta = next, ignoredVersion = ""))
                                        available = null
                                    }
                                },
                                label = "接收 Beta 版更新",
                            )
                        }
                        Spacer(Modifier.height(8.dp))
                        Box(Modifier.fillMaxWidth().height(0.6.dp).background(Color(0x1FFFFFFF)))
                        Spacer(Modifier.height(8.dp))
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text("当前版本", color = Color(0xB8FFFFFF), fontSize = 13.sp, modifier = Modifier.weight(1f))
                            Text(
                                "v${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})",
                                color = Color.White,
                                fontSize = 13.5.sp,
                                fontWeight = FontWeight.SemiBold,
                            )
                        }
                    }
                }

                else -> {
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(22.dp))
                                .background(Color(0x14FFFFFF))
                                .border(1.dp, Color(0x1FFFFFFF), RoundedCornerShape(22.dp))
                                .padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    "${if (settings.includeBeta) "正式版 + Beta 通道" else "正式版发布记录"} · 共 ${history.size} 个版本",
                                    color = Color(0xB8FFFFFF),
                                    fontSize = 12.5.sp,
                                    modifier = Modifier.weight(1f),
                                )
                                Text(if (historyFromCloud) "云端最新" else "本地快照", color = Color(0xFFA99CF0), fontSize = 11.5.sp)
                            }
                            history.forEachIndexed { idx, entry ->
                                Column(
                                    modifier = Modifier.padding(top = 12.dp),
                                    verticalArrangement = Arrangement.spacedBy(5.dp),
                                ) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Text("v${entry.versionName}", color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                                        if (entry.versionName == BuildConfig.VERSION_NAME) {
                                            Spacer(Modifier.width(6.dp))
                                            Text(
                                                "当前版本",
                                                color = Color(0xFFA99CF0),
                                                fontSize = 10.5.sp,
                                                fontWeight = FontWeight.SemiBold,
                                                modifier = Modifier
                                                    .clip(RoundedCornerShape(CCRadius.Full))
                                                    .background(Color(0x26A99CF0))
                                                    .padding(horizontal = 6.dp, vertical = 2.dp),
                                            )
                                        }
                                    }
                                    entry.notes.split('\n').filter { it.isNotBlank() }.forEach { line ->
                                        Text(
                                            "• " + line.trim().removePrefix("- ").removePrefix("* "),
                                            color = Color(0xCCFFFFFF),
                                            fontSize = 12.5.sp,
                                            lineHeight = 19.sp,
                                        )
                                    }
                                    if (idx < history.lastIndex) {
                                        Spacer(Modifier.height(6.dp))
                                        Box(Modifier.fillMaxWidth().height(0.6.dp).background(Color(0x1FFFFFFF)))
                                    }
                                }
                            }
                        }
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .clip(RoundedCornerShape(CCRadius.Full))
                                .background(Color(0x26FFFFFF))
                                .clickableNoRipple { openExternal("https://github.com/$UPDATE_REPO/releases") },
                            contentAlignment = Alignment.Center,
                        ) {
                            Text("在 GitHub Releases 查看归档", color = Color.White, fontSize = 14.5.sp, fontWeight = FontWeight.SemiBold)
                        }
                    }
                    Spacer(Modifier.height(20.dp))
                }
            }
        }
    }
}

@Composable
private fun UpdateLinkButton(text: String, modifier: Modifier = Modifier, onClick: () -> Unit) {
    Box(
        modifier = modifier
            .height(42.dp)
            .clip(RoundedCornerShape(CCRadius.Full))
            .background(Color(0x1FFFFFFF))
            .border(1.dp, Color(0x24FFFFFF), RoundedCornerShape(CCRadius.Full))
            .clickableNoRipple(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Text(text, color = Color.White, fontSize = 13.5.sp, fontWeight = FontWeight.SemiBold)
    }
}

// ══════════════════════════════════════════════════════════════════════════
//  更新清单（纯解析 + 最小网络）
// ══════════════════════════════════════════════════════════════════════════

/** 与参考端 `update-config.ts` 一致的云端分发仓库与加速前缀。 */
private const val UPDATE_REPO = "asweopqvcbmbko-cmyk/kexiaomiao"
private const val MANIFEST_FILE = "update-manifest.json"
private const val RAW_MANIFEST = "https://raw.githubusercontent.com/$UPDATE_REPO/main/$MANIFEST_FILE"
private val GITHUB_MIRROR_PREFIXES = listOf(
    "https://edgeone.gh-proxy.com/",
    "https://gh-proxy.com/",
    "https://ghfast.top/",
)

private data class RemoteRelease(
    val versionName: String,
    val notes: String,
    val apkUrl: String = "",
    val size: Long = 0L,
    val channel: String = "stable",
)

private data class RemoteManifest(
    val best: RemoteRelease?,
    val changelog: List<ChangelogEntry>,
)

private data class ChangelogEntry(val versionName: String, val notes: String)

/** 离线兜底历史发布日志 —— 取自参考端 `changelog-snapshot.ts` 的 9 条（stable）。 */
private val BUNDLED_CHANGELOG = listOf(
    ChangelogEntry(
        "0.3.4",
        "1. 全新「西苑校区」离线 3D 校园地图上线，支持开元 / 西苑一键切换\n" +
            "2. 安卓原生推送与实时实况通知重磅升级：课前提醒、上课中实时进度条与状态栏实况胶囊、上课自动勿扰、考试倒计时、低电费提醒及每日 12:00 校园新通知汇总\n" +
            "3. 开屏体验与全站液态玻璃组件统一升级\n" +
            "4. 全模块数据查询提速",
    ),
    ChangelogEntry(
        "0.3.3",
        "1. 全新流畅液态玻璃底栏 & 深色模式修复\n" +
            "2. 新增左右滑动切换主页面\n" +
            "3. 地图建筑详情卡位置优化\n" +
            "4. 修复课表「日 / 周」切换动效",
    ),
    ChangelogEntry(
        "0.3.2",
        "1. 全新「空闲教室查询」上线并与 3D 校园地图双向联动\n" +
            "2. 液态玻璃交互与视觉全面升级，新增「液态折射 / 轻量流畅」切换\n" +
            "3. 首页 3D 地图操作布局焕新\n" +
            "4. 全模块数据刷新提速与安全加固\n" +
            "5. 新增「反馈交流」QQ 群入口与赞赏致谢升级",
    ),
    ChangelogEntry(
        "0.3.1",
        "1. 开元校区地图全面校准与流畅度升级\n" +
            "2. 课表楼栋定位新增「百度导航」与「打开课表」\n" +
            "3. 学习通体验与登录优化\n" +
            "4. 应用内直接查看历史发布日志\n" +
            "5. 自动更新与存储空间优化",
    ),
    ChangelogEntry(
        "0.3.0",
        "1. 全新首页融合「开元校区离线 2.5D / 3D 校园地图」\n" +
            "2. 校园生活设施一触即达：快递 / 澡堂 / 充电桩胶囊\n" +
            "3. 左上角动态状态胶囊 + 丝滑上滑全屏卡片\n" +
            "4. 全新轻柔视觉体系与四栏悬浮底栏\n" +
            "5. 内置《河科大生存指北》与新版 5 步互动新手引导",
    ),
    ChangelogEntry("0.2.8", "1. 修复课表跨周日期差一周的问题\n2. 打开课表默认直达本周"),
    ChangelogEntry("0.2.7", "1. 实验课正式入表\n2. 周六周日课程完整显示\n3. 实践与开放实验按周整理"),
    ChangelogEntry("0.2.6", "1. 仪表盘全新清爽改版\n2. 待办支持手动勾选完成\n3. 本学期课程资料直下手机\n4. 新增「考试安全模式」\n5. 校园通知阅读更顺畅"),
    ChangelogEntry("0.2.5", "1. 无感续登更快更稳\n2. 鸿蒙卓易通与全面屏界面精修\n3. 云端实时赞赏致谢榜\n4. 弱网体验更顺滑"),
)

/** 极简只读 GET（不带任何凭据；只用于公开分发仓库的 update-manifest.json）。 */
private fun httpGetText(url: String): String? {
    val client = okhttp3.OkHttpClient.Builder()
        .connectTimeout(6, java.util.concurrent.TimeUnit.SECONDS)
        .readTimeout(6, java.util.concurrent.TimeUnit.SECONDS)
        .followRedirects(true)
        .build()
    val req = okhttp3.Request.Builder().url(url).get().build()
    client.newCall(req).execute().use { resp ->
        if (!resp.isSuccessful) return null
        return resp.body?.string()
    }
}

/** 解析云端逐节清单并挑出优于当前版本的最佳发布（与参考端 `pickBestRelease` 同义）。 */
private fun parseManifest(body: String, includeBeta: Boolean): RemoteManifest? {
    val root = runCatching { kotlinx.serialization.json.Json.parseToJsonElement(body).jsonObject }.getOrNull()
        ?: return null
    fun obj(key: String) = root[key] as? kotlinx.serialization.json.JsonObject
    fun str(o: kotlinx.serialization.json.JsonObject?, key: String) =
        (o?.get(key) as? kotlinx.serialization.json.JsonPrimitive)?.contentOrNull.orEmpty()
    fun release(o: kotlinx.serialization.json.JsonObject?, channel: String): RemoteRelease? {
        if (o == null) return null
        val name = str(o, "versionName")
        if (name.isBlank()) return null
        return RemoteRelease(
            versionName = name,
            notes = str(o, "notes"),
            apkUrl = str(o, "apkUrl"),
            channel = channel,
        )
    }
    val stable = release(obj("stable"), "stable")
    val beta = if (includeBeta) release(obj("beta"), "beta") else null
    val candidates = listOfNotNull(stable, beta).filter { compareSemver(it.versionName, BuildConfig.VERSION_NAME) > 0 }
    val best = candidates.maxWithOrNull { a, b -> compareSemver(a.versionName, b.versionName) }
        ?: stable?.takeIf { compareSemver(it.versionName, BuildConfig.VERSION_NAME) > 0 }

    val changelog = (root["changelog"] as? kotlinx.serialization.json.JsonArray).orEmpty().mapNotNull { el ->
        val o = el as? kotlinx.serialization.json.JsonObject ?: return@mapNotNull null
        val name = str(o, "versionName")
        val notes = str(o, "notes")
        if (name.isBlank() || notes.isBlank()) return@mapNotNull null
        val isBeta = str(o, "channel") == "beta" || name.contains("beta", ignoreCase = true)
        if (isBeta && !includeBeta) return@mapNotNull null
        ChangelogEntry(name, notes)
    }.sortedByDescending { parseSemver(it.versionName)?.let { p -> p.first * 1_000_000 + p.second * 1_000 + p.third } ?: 0 }

    return RemoteManifest(best = best, changelog = changelog)
}

private fun parseSemver(version: String): Triple<Int, Int, Int>? {
    val m = Regex("^(\\d+)\\.(\\d+)\\.(\\d+)").find(version.trim().removePrefix("v")) ?: return null
    return Triple(
        m.groupValues[1].toIntOrNull() ?: 0,
        m.groupValues[2].toIntOrNull() ?: 0,
        m.groupValues[3].toIntOrNull() ?: 0,
    )
}

private fun compareSemver(a: String, b: String): Int {
    val pa = parseSemver(a) ?: return a.compareTo(b)
    val pb = parseSemver(b) ?: return a.compareTo(b)
    if (pa.first != pb.first) return pa.first - pb.first
    if (pa.second != pb.second) return pa.second - pb.second
    return pa.third - pb.third
}
