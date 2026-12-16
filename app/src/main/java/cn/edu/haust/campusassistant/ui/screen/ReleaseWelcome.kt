package cn.edu.haust.campusassistant.ui.screen

import android.content.ClipData
import android.content.ClipboardManager
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import cn.edu.haust.campusassistant.core.design.component.CCDialog
import cn.edu.haust.campusassistant.core.design.component.CCGlassButton
import cn.edu.haust.campusassistant.core.design.component.CCGlassSize
import cn.edu.haust.campusassistant.core.design.component.CCGlassVariant
import cn.edu.haust.campusassistant.core.design.icon.CCIcons
import cn.edu.haust.campusassistant.core.design.theme.LocalHaptics
import cn.edu.haust.campusassistant.core.design.theme.LocalIsDark

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun ReleaseWelcome(
    version: String,
    close: () -> Unit,
    onToast: (String) -> Unit = {},
    feedback: () -> Unit,
) {
    val context = LocalContext.current
    val dark = LocalIsDark.current
    val haptics = LocalHaptics.current
    var copied by remember { mutableStateOf(false) }
    val number = "1091433495"

    val titleColor = if (dark) Color(0xFFF3F4F8) else Color(0xFF151822)
    val secondaryColor = if (dark) Color(0xFF989DAD) else Color(0xFF687082)
    val boxBg = if (dark) Color(0xFF22242B) else Color(0xFFE7EBF2)
    val divider = if (dark) Color(0x1AFFFFFF) else Color(0x140F172A)
    val groupNumColor = if (dark) Color(0xFF93C5FD) else Color(0xFF3B63F6)

    CCDialog(onClose = close) { requestDismiss ->
        // `.rw-heart-badge`：46dp 玫瑰红圆形徽章
        Box(
            modifier = Modifier
                .padding(bottom = 2.dp)
                .size(46.dp)
                .clip(CircleShape)
                .background(Color(0x24F43F5E)),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = CCIcons.Heart,
                contentDescription = null,
                tint = Color(0xFFF43F5E),
                modifier = Modifier.size(22.dp),
            )
        }

        Text(
            text = "欢迎更新至 v$version",
            color = titleColor,
            fontSize = 17.sp,
            fontWeight = FontWeight(720),
            textAlign = TextAlign.Center,
        )

        Text(
            text = "衷心感谢每一位赞助支持科小喵的同学！你们的每一份投喂与鼓励，都是科小喵保持免费开源、无广告并持续更新优化的最大动力。",
            color = secondaryColor,
            fontSize = 14.sp,
            lineHeight = 22.sp,
        )

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(16.dp))
                .background(boxBg)
                .border(1.dp, divider, RoundedCornerShape(16.dp))
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(5.dp),
        ) {
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalArrangement = Arrangement.Center,
            ) {
                Text(
                    text = "科小喵校园助手交流群",
                    color = titleColor,
                    fontSize = 13.8.sp,
                    fontWeight = FontWeight.Bold,
                )
                Text(
                    text = "QQ 群 $number",
                    color = groupNumColor,
                    fontSize = 12.5.sp,
                    fontWeight = FontWeight(660),
                )
            }
            Text(
                text = "遇到 Bug、想提功能建议，或赞助后想在致谢榜留名，欢迎加入交流群直接反馈，作者会优先关注赞助者的建议。",
                color = secondaryColor,
                fontSize = 12.5.sp,
                lineHeight = 19.sp,
            )
        }

        Spacer(Modifier.height(2.dp))

        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            CCGlassButton(
                onClick = {
                    val clipboard = context.getSystemService(ClipboardManager::class.java)
                    clipboard.setPrimaryClip(ClipData.newPlainText("科小喵 QQ 群号", number))
                    copied = true
                    haptics.success()
                    onToast("已复制 QQ 群号 $number")
                },
                variant = CCGlassVariant.Primary,
                block = true,
                text = if (copied) "✓ 已复制群号 $number" else "复制 QQ 群号 $number",
            )
            CCGlassButton(
                onClick = { feedback() },
                variant = CCGlassVariant.Secondary,
                block = true,
                text = "查看群二维码",
            )
            CCGlassButton(
                onClick = { requestDismiss() },
                variant = CCGlassVariant.Clear,
                size = CCGlassSize.Sm,
                block = true,
                text = "开始使用",
            )
        }
    }
}
