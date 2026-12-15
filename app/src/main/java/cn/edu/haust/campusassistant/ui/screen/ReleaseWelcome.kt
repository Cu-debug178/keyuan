package cn.edu.haust.campusassistant.ui.screen

import android.content.ClipData
import android.content.ClipboardManager
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import cn.edu.haust.campusassistant.core.design.icon.CCIcons
import cn.edu.haust.campusassistant.core.design.token.CCThemeColor

@Composable
internal fun ReleaseWelcome(version: String, close: () -> Unit, feedback: () -> Unit) {
    val context = LocalContext.current
    var copied by remember { mutableStateOf(false) }
    val number = "1091433495"
    Dialog(onDismissRequest = close) {
        Surface(shape = RoundedCornerShape(28.dp), color = MaterialTheme.colorScheme.surface) {
            Column(Modifier.fillMaxWidth().padding(22.dp), horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Surface(shape = RoundedCornerShape(16.dp), color = CCThemeColor.irisTint) {
                    Icon(CCIcons.Heart, null, Modifier.padding(12.dp).size(26.dp), tint = CCThemeColor.iris)
                }
                Text("欢迎更新至 v" + version, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                Text("衷心感谢每一位赞助支持科小喵的同学！你们的每一份投喂与鼓励，都是科小喵保持免费开源、无广告并持续更新优化的最大动力。")
                Surface(Modifier.fillMaxWidth(), shape = RoundedCornerShape(16.dp), color = CCThemeColor.irisTint) {
                    Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text("科小喵校园助手交流群", fontWeight = FontWeight.SemiBold)
                        Text("QQ 群 " + number, color = CCThemeColor.iris)
                        Text("遇到 Bug、想提功能建议，或赞助后想在致谢榜留名，欢迎加入交流群直接反馈。")
                    }
                }
                Button({
                    val clipboard = context.getSystemService(ClipboardManager::class.java)
                    clipboard.setPrimaryClip(ClipData.newPlainText("科小喵 QQ 群号", number))
                    copied = true
                }, Modifier.fillMaxWidth()) { Text(if (copied) "已复制群号 " + number else "复制 QQ 群号 " + number) }
                OutlinedButton(feedback, Modifier.fillMaxWidth()) { Text("查看群二维码") }
                TextButton(close) { Text("开始使用") }
            }
        }
    }
}
