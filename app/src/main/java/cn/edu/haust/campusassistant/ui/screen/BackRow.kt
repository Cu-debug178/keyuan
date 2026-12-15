package cn.edu.haust.campusassistant.ui.screen

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import cn.edu.haust.campusassistant.core.design.component.clickableNoRipple
import cn.edu.haust.campusassistant.core.design.theme.LocalIsDark
import cn.edu.haust.campusassistant.core.design.token.CCColor
import cn.edu.haust.campusassistant.core.design.token.CCDarkColor
import cn.edu.haust.campusassistant.core.design.token.CCRadius
import cn.edu.haust.campusassistant.core.design.token.CCShadow
import cn.edu.haust.campusassistant.core.design.token.CCSpace

/**
 * 二级页返回行。
 *
 * ## 形态对齐 kexiaomiao 的 `PageHead`（`components/ui.tsx`）
 * 它用的是 **38×38 白色圆形按钮 + 紫灰投影 + 左侧箭头图标**：
 * ```
 * .iconbtn { width: var(--ik-control-size); height: var(--ik-control-size);
 *            border-radius: 50%; background: var(--ik-card);
 *            box-shadow: var(--ik-shadow-control); }
 * .iconbtn.back { background: var(--ik-card); box-shadow: var(--ik-shadow-control); }
 * ```
 * 之前的实现是「‹ 首页」文字，那是自创样式。这里换成真实形态：
 * 圆形白钮 + 箭头，右侧跟标题。
 *
 * 注意：不实现 Predictive Back 预览动画 —— 那是系统手势层能力，
 * 由 capability 检测后决定是否启用（契约 §10）。
 */
@Composable
fun BackRow(
    label: String,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val dark = LocalIsDark.current
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = CCSpace.Side, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        // .iconbtn.back：38dp 圆形白钮，紫灰投影
        androidx.compose.foundation.layout.Box(
            modifier = Modifier
                .clip(RoundedCornerShape(CCRadius.Full))
                .then(
                    if (dark) Modifier
                    else Modifier.androidxShadow(CCRadius.Full)
                )
                .clickableNoRipple(onClick = onBack)
                .padding(horizontal = 11.dp, vertical = 6.dp),
        ) {
            Text(
                text = "‹",
                fontSize = 22.sp,
                fontWeight = FontWeight.Medium,
                color = if (dark) CCDarkColor.Ink else CCColor.Ink,
                lineHeight = 22.sp,
            )
        }
        Text(
            text = label,
            fontSize = 13.5.sp,
            color = if (dark) CCDarkColor.Grey else CCColor.Grey,
        )
    }
}

/** 内部小工具：紫灰柔光投影（白钮专用，与 SolidCard 同参数）。 */
private fun Modifier.androidxShadow(shape: androidx.compose.ui.unit.Dp): Modifier =
    this.shadow(
        elevation = CCShadow.ControlElevation,
        shape = RoundedCornerShape(shape),
        ambientColor = CCShadow.VioletGrey.copy(alpha = CCShadow.ControlAlpha),
        spotColor = CCShadow.VioletGrey.copy(alpha = CCShadow.ControlAlpha),
    )
