package cn.edu.haust.campusassistant.core.design.component

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.background
import androidx.compose.material3.Text
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import cn.edu.haust.campusassistant.core.design.theme.LocalIsDark
import cn.edu.haust.campusassistant.core.design.token.CCColor
import cn.edu.haust.campusassistant.core.design.token.CCDarkColor
import cn.edu.haust.campusassistant.core.design.token.CCFontSize
import cn.edu.haust.campusassistant.core.design.token.CCRadius

/**
 * **兼容门面** —— 旧调用点（`SolidCard` / `ScreenHeader` / `GroupLabel` / `SectionRow`）
 * 全部转发到 `CCComponents.kt` 里的新实现。
 *
 * ## 为什么保留这一层
 * 上一轮已经有 8 个页面在用这些名字。直接改名会让 diff 覆盖整个 app 层，
 * 掩盖「这次到底改了什么视觉」的评审视线。保留门面后：
 *   · 视觉只有一份实现（新库）
 *   · 旧调用点继续工作，逐批迁移（批次 2–6 会逐个替换成 `CCCard` / `CCPageHeader`）
 *   · 删掉这一层时编译器会报错，不会留下「改了没生效」的暗角
 *
 * 门面里**不含任何视觉代码**，只做参数转发。
 */

/** @see CCCard */
@Composable
fun SolidCard(
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
    content: @Composable () -> Unit,
) = CCCard(modifier = modifier, onClick = onClick, content = content)

/** @see CCPageHeader */
@Composable
fun ScreenHeader(
    title: String,
    subtitle: String? = null,
    subAbove: Boolean = false,
    modifier: Modifier = Modifier,
) = CCPageHeader(
    title = title,
    subtitle = subtitle,
    subAbove = subAbove,
    modifier = modifier,
)

/** @see CCSectionRow */
@Composable
fun GroupLabel(text: String, modifier: Modifier = Modifier) {
    val dark = LocalIsDark.current
    Text(
        text = text,
        color = if (dark) CCDarkColor.Grey else CCColor.Grey,
        fontSize = CCFontSize.SectionLabel,
        fontWeight = FontWeight.SemiBold,
        modifier = modifier.padding(start = 6.dp, top = 6.dp, bottom = 6.dp),
    )
}

/** @see CCSectionRow */
@Composable
fun SectionRow(
    title: String,
    link: String? = null,
    onLink: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
) = CCSectionRow(title = title, link = link, onLink = onLink, modifier = modifier)

/**
 * 状态胶囊 —— CONTRACT §3.0.1 的业务语义色。
 *
 * 这是**唯一不属于 kexiaomiao 的组件**：kexiaomiao 明确禁止用红绿表示状态
 * （DESIGN.md §2 Semantic「No red/green for money or status」），
 * 但充电桩的空闲/充电/故障是业务事实，必须让用户一眼分辨，
 * 按 CONTRACT §3.0.1 保留。形态（胶囊 + 5dp 圆点）沿用 kexiaomiao 的胶囊语言。
 */
enum class PortStatusStyle {
    AVAILABLE, CHARGING, FAULT, OFFLINE, UNKNOWN;

    val fill: Color
        get() = when (this) {
            AVAILABLE -> CCColor.Available
            CHARGING -> CCColor.Charging
            FAULT -> CCColor.Fault
            OFFLINE -> CCColor.Offline
            UNKNOWN -> CCColor.Unknown
        }

    val softBg: Color
        get() = when (this) {
            AVAILABLE -> CCColor.AvailableBg
            CHARGING -> CCColor.ChargingBg
            FAULT -> CCColor.FaultBg
            OFFLINE -> CCColor.OfflineBg
            UNKNOWN -> CCColor.UnknownBg
        }

    val textColor: Color
        get() = when (this) {
            AVAILABLE -> CCColor.AvailableText
            CHARGING -> CCColor.ChargingText
            FAULT -> CCColor.FaultText
            OFFLINE -> CCColor.Offline
            UNKNOWN -> CCColor.Grey
        }

    val label: String
        get() = when (this) {
            AVAILABLE -> "空闲"
            CHARGING -> "充电中"
            FAULT -> "故障"
            OFFLINE -> "离线"
            UNKNOWN -> "未知"
        }
}

@Composable
fun StatusPill(style: PortStatusStyle, modifier: Modifier = Modifier) {
    Row(
        modifier = modifier
            .clip(RoundedCornerShape(CCRadius.Full))
            .background(style.softBg)
            .padding(horizontal = 8.dp, vertical = 3.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Box(
            modifier = Modifier
                .size(5.dp)
                .clip(RoundedCornerShape(CCRadius.Full))
                .background(style.fill),
        )
        Text(
            text = style.label,
            color = style.textColor,
            fontSize = 11.sp,
            fontWeight = FontWeight.Medium,
        )
    }
}
