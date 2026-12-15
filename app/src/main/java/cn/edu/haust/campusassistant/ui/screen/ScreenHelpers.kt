package cn.edu.haust.campusassistant.ui.screen

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import cn.edu.haust.campusassistant.core.design.component.SolidCard
import cn.edu.haust.campusassistant.core.design.theme.LocalIsDark
import cn.edu.haust.campusassistant.core.design.token.CCColor
import cn.edu.haust.campusassistant.core.design.token.CCDarkColor
import cn.edu.haust.campusassistant.core.design.token.CCRadius
import cn.edu.haust.campusassistant.core.model.PortStatus
import cn.edu.haust.campusassistant.core.model.Station

/**
 * 旧详情页 / 地图页复用的展示辅助（`DetailScreens` / `MapFavoritesScreens`）。
 *
 * 这些函数原本定义在旧 `ChargerListScreen.kt` 里；充电列表页已重写为
 * `ChargerListScreen`（列表/站点详情/单口详情三视图），辅助函数迁到这里，
 * 保证旧页面继续可用且不会与新页面重复定义。
 */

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

/** 旧代码里使用的圆角常量别名（避免调用方直接依赖 `CCRadius`）。 */
internal val LegacyCardShape get() = RoundedCornerShape(CCRadius.Card)
