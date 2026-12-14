package top.qianze.campus.ui.screen

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import top.qianze.campus.BuildConfig
import top.qianze.campus.core.datastore.ThemeMode
import top.qianze.campus.core.datastore.UserPreferences
import top.qianze.campus.core.design.component.GroupLabel
import top.qianze.campus.core.design.component.ScreenHeader
import top.qianze.campus.core.design.component.SolidCard
import top.qianze.campus.core.design.component.clickableNoRipple
import top.qianze.campus.core.design.theme.LocalIsDark
import top.qianze.campus.core.design.token.CCColor
import top.qianze.campus.core.design.token.CCDarkColor
import top.qianze.campus.core.design.token.CCRadius
import top.qianze.campus.core.design.token.CCSpace
import top.qianze.campus.feature.study.CampusAuthTarget

@Composable
fun MineScreen(
    onOpenFavorites: () -> Unit,
    onOpenPreview: () -> Unit = {},
    onOpenAuth: (CampusAuthTarget) -> Unit = {},
) {
    val app = campus()
    val scope = rememberCoroutineScope()
    val dark = LocalIsDark.current
    val ink = if (dark) CCDarkColor.Ink else CCColor.Ink
    val grey = if (dark) CCDarkColor.Grey else CCColor.Grey
    val faint = if (dark) CCDarkColor.Faint else CCColor.Faint

    val favorites by app.reminders.favorites.collectAsState()
    val subs by app.reminders.subscriptions.collectAsState()
    val studyState by app.study.state.collectAsState()
    val prefs by app.prefs.preferences.collectAsState(initial = UserPreferences())

    var showThemeDialog by remember { mutableStateOf(false) }
    var showPrivacyDialog by remember { mutableStateOf(false) }
    var showResetDeviceConfirm by remember { mutableStateOf(false) }
    var showClearCampusConfirm by remember { mutableStateOf(false) }
    var statusNote by remember { mutableStateOf("") }

    var deviceActive by remember { mutableStateOf(false) }
    var deviceRevoked by remember { mutableStateOf(false) }
    var deviceStateLoaded by remember { mutableStateOf(false) }
    androidx.compose.runtime.LaunchedEffect(statusNote) {
        val state = runCatching { app.chargeStore.deviceState() }.getOrNull()
        deviceActive = state?.activated == true
        deviceRevoked = state?.revoked == true
        deviceStateLoaded = state != null
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = CCSpace.Side, vertical = 14.dp),
    ) {
        ScreenHeader(title = "我的", subtitle = "河南科技大学 · 开元校区")

        Spacer(Modifier.height(16.dp))

        GroupLabel("应用与匿名设备")
        SolidCard {
            Column {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(
                        modifier = Modifier
                            .size(44.dp)
                            .clip(RoundedCornerShape(CCRadius.Picture))
                            .background(if (dark) CCDarkColor.IrisTint else CCColor.IrisTint),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text("充", fontSize = 18.sp, fontWeight = FontWeight.Bold, color = CCColor.Iris)
                    }
                    Spacer(Modifier.size(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text("校园充电", fontSize = 16.sp, fontWeight = FontWeight.SemiBold, color = ink)
                        Text(
                            text = "v${BuildConfig.VERSION_NAME} · " + when {
                                deviceRevoked -> "匿名设备已吊销（可在下方重置）"
                                deviceActive -> "匿名设备已激活（Keystore 加密）"
                                deviceStateLoaded -> "匿名设备未激活"
                                else -> "正在读取匿名设备状态…"
                            },
                            fontSize = 12.sp,
                            color = grey,
                        )
                    }
                }
                DividerLine()
                SettingRow(
                    title = "刷新设备凭证",
                    value = "轮换令牌 ›",
                    onClick = {
                        scope.launch {
                            val ok = withContext(Dispatchers.IO) { runCatching { app.chargeStore.rotateDeviceToken() }.isSuccess }
                            statusNote = if (ok) "设备令牌已轮换，收藏与提醒不受影响" else "轮换失败，请检查网络连接"
                        }
                    },
                )
                DividerLine()
                SettingRow(
                    title = "注销当前设备身份",
                    value = "重置 ›",
                    onClick = { showResetDeviceConfirm = true },
                )
            }
        }

        if (statusNote.isNotEmpty()) {
            Spacer(Modifier.height(8.dp))
            Text(statusNote, fontSize = 12.5.sp, color = CCColor.Iris, modifier = Modifier.padding(horizontal = 6.dp))
        }

        GroupLabel("我的充电")
        SolidCard {
            Column {
                SettingRow(
                    title = "我的收藏与空闲提醒",
                    value = "${favorites.size} 收藏 · ${subs.size} 提醒 ›",
                    onClick = onOpenFavorites,
                )
                DividerLine()
                SettingRow(
                    title = "默认地图模式",
                    value = if (prefs.preferAmap) "高德地图（可切换）" else "离线校园矢量图",
                    onClick = {
                        scope.launch { app.prefs.setPreferAmap(!prefs.preferAmap) }
                    },
                )
            }
        }

        GroupLabel("校内服务账号（仅本机直连）")
        SolidCard {
            Column {
                SettingRow(
                    title = "教务系统 / 统一身份认证",
                    value = if (studyState.courses.courses.isNotEmpty()) "已同步 ${studyState.courses.courses.size} 门课 ›" else "未登录 ›",
                    onClick = { onOpenAuth(CampusAuthTarget.EAMS) },
                )
                DividerLine()
                SettingRow(
                    title = "超星学习通",
                    value = if (studyState.chaoxing.loggedIn) "已连接（${studyState.chaoxing.courses.size} 课） ›" else "未登录 ›",
                    onClick = { onOpenAuth(CampusAuthTarget.CHAOXING) },
                )
                DividerLine()
                SettingRow(
                    title = "清除校内账号与缓存",
                    value = "仅清空本机 ›",
                    onClick = { showClearCampusConfirm = true },
                )
            }
        }

        GroupLabel("偏好与隐私")
        SolidCard {
            Column {
                SettingRow(
                    title = "外观主题",
                    value = "${prefs.themeMode.label} ›",
                    onClick = { showThemeDialog = true },
                )
                DividerLine()
                SettingRow(
                    title = "隐私与数据隔离说明",
                    value = "查看 ›",
                    onClick = { showPrivacyDialog = true },
                )
                DividerLine()
                SettingRow(title = "设计系统预览", value = "开发用 ›", onClick = onOpenPreview)
            }
        }

        Spacer(Modifier.height(CCSpace.Section))
        Text(
            text = "隐私边界：教务系统、空闲教室、校园通知与学习通均由手机直连官方域名，账号与 Cookie 仅存本机 Android Keystore，绝不经过 charge.qianze.top。",
            fontSize = 12.sp,
            color = faint,
            lineHeight = 17.sp,
            modifier = Modifier.padding(horizontal = 6.dp),
        )
        Spacer(Modifier.height(12.dp))
    }

    if (showThemeDialog) {
        AlertDialog(
            onDismissRequest = { showThemeDialog = false },
            title = { Text("选择外观主题") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    ThemeMode.entries.forEach { mode ->
                        TextButton(
                            onClick = {
                                showThemeDialog = false
                                scope.launch { app.prefs.setThemeMode(mode) }
                            },
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text(if (prefs.themeMode == mode) "✓ ${mode.label}" else mode.label)
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showThemeDialog = false }) { Text("关闭") }
            },
        )
    }

    if (showPrivacyDialog) {
        AlertDialog(
            onDismissRequest = { showPrivacyDialog = false },
            title = { Text("隐私与数据隔离说明") },
            text = {
                Text(
                    "1. 充电桩服务（charge.qianze.top）：使用本机随机生成的匿名设备凭证（cc_dev_），仅同步充电站点收藏与空闲提醒订阅，不收集手机号、学号或微信身份。\n\n" +
                        "2. 教务 / 空闲教室 / 通知 / 学习通：全部由本机直连学校与学习通官方域名，会话 Cookie 与凭据使用 Android Keystore AES-256-GCM 加密保存在本机，随时可一键清除。\n\n" +
                        "3. 地图与定位：默认使用内置离线校园 GeoJSON 矢量图，仅在你主动授权后启用高德地图与定位排序。",
                    fontSize = 13.5.sp,
                    lineHeight = 20.sp,
                )
            },
            confirmButton = {
                TextButton(onClick = { showPrivacyDialog = false }) { Text("知道了") }
            },
        )
    }

    if (showResetDeviceConfirm) {
        AlertDialog(
            onDismissRequest = { showResetDeviceConfirm = false },
            title = { Text("注销当前匿名设备？") },
            text = { Text("将吊销服务端当前设备令牌并清空本机设备 ID，原设备下的云端收藏与提醒订阅不再关联。下次刷新将注册新的匿名设备。") },
            confirmButton = {
                TextButton(
                    onClick = {
                        showResetDeviceConfirm = false
                        scope.launch {
                            withContext(Dispatchers.IO) { runCatching { app.chargeStore.revokeDevice() } }
                            app.reminders.sync()
                            statusNote = "已注销旧匿名设备"
                        }
                    },
                ) { Text("确认注销") }
            },
            dismissButton = {
                TextButton(onClick = { showResetDeviceConfirm = false }) { Text("取消") }
            },
        )
    }

    if (showClearCampusConfirm) {
        AlertDialog(
            onDismissRequest = { showClearCampusConfirm = false },
            title = { Text("清除本机校内账号与缓存？") },
            text = { Text("将清除本机保存的教务/学习通 Cookie、课表、考试、空闲教室与学习通待办缓存（不影响充电桩收藏）。") },
            confirmButton = {
                TextButton(
                    onClick = {
                        showClearCampusConfirm = false
                        scope.launch {
                            app.study.clearAllCampusData()
                            statusNote = "已清空本机校内会话与学习缓存"
                        }
                    },
                ) { Text("确认清除") }
            },
            dismissButton = {
                TextButton(onClick = { showClearCampusConfirm = false }) { Text("取消") }
            },
        )
    }
}

@Composable
private fun SettingRow(title: String, value: String, onClick: (() -> Unit)? = null) {
    val dark = LocalIsDark.current
    val ink = if (dark) CCDarkColor.Ink else CCColor.Ink
    val grey = if (dark) CCDarkColor.Grey else CCColor.Grey
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .then(if (onClick != null) Modifier.clickableNoRipple(onClick = onClick) else Modifier)
            .padding(horizontal = 16.dp, vertical = 14.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(title, fontSize = 15.sp, color = ink)
        Text(value, fontSize = 13.sp, color = grey)
    }
}

@Composable
private fun DividerLine() {
    val dark = LocalIsDark.current
    Box(
        Modifier
            .fillMaxWidth()
            .padding(start = 16.dp)
            .height(1.dp)
            .background(if (dark) CCDarkColor.Hairline else CCColor.Hairline),
    )
}
