package cn.edu.haust.campusassistant.ui.screen

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import cn.edu.haust.campusassistant.core.design.component.CCPageHeader
import cn.edu.haust.campusassistant.core.design.component.clickableNoRipple
import cn.edu.haust.campusassistant.core.design.icon.CCIcons
import cn.edu.haust.campusassistant.core.design.theme.LocalIsDark
import cn.edu.haust.campusassistant.core.design.token.*

/**
 * 充电三视图共用页头 —— 对齐参考端 `PageHeader`（`ui.tsx:16-56` + `AppGlassKit.tsx:116-152`）。
 * 背景与画布同色（`.ag-surface` #F4F6FA / 深色 #000000），向下渐隐，无硬边。
 */
@Composable
internal fun ChargeHeader(
    title: String,
    subtitle: String,
    onBack: (() -> Unit)? = null,
    onRefresh: () -> Unit,
    busy: Boolean = false,
) {
    CCPageHeader(
        title = title,
        subtitle = subtitle,
        onBack = onBack,
        onRefresh = onRefresh,
        refreshBusy = busy,
    )
}

@Composable
internal fun ChargeChip(
    label: String,
    onClick: () -> Unit,
    selected: Boolean = false,
    enabled: Boolean = true,
    icon: ImageVector? = null,
    dot: Color? = null,
    count: Int = 0,
    favorite: Boolean = false,
) {
    val dark = LocalIsDark.current
    val card = if (dark) CCDarkColor.Card else CCColor.Card
    val ink = if (dark) CCDarkColor.Ink else CCColor.Ink
    val grey = if (dark) CCDarkColor.Grey else CCColor.Grey
    val iris = if (dark) CCDarkColor.Iris else CCColor.Iris
    val neutral = if (dark) CCDarkColor.Hairline else CCColor.Hairline
    val accent = if (favorite) CCColor.Charging else iris
    val fg = if (selected) Color.White else if (favorite) accent else grey
    val fgEnabled = fg.copy(alpha = if (enabled) 1f else .48f)
    Row(
        Modifier.clip(CircleShape)
            .background(if (selected) accent else card)
            .border(1.dp, if (selected) Color.Transparent else if (favorite) accent.copy(alpha = .28f) else neutral, CircleShape)
            .semantics { this.selected = selected }
            .clickableNoRipple(enabled = enabled, onClick = onClick)
            .defaultMinSize(minHeight = 32.dp)
            .padding(horizontal = 14.dp, vertical = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(5.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        icon?.let { Icon(it, null, Modifier.size(14.dp), tint = fgEnabled) }
        dot?.let { Box(Modifier.size(6.dp).background(it, CircleShape)) }
        Text(label, fontSize = 13.sp, lineHeight = 18.sp, color = fgEnabled,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal, maxLines = 1)
        if (count > 0) {
            Box(
                Modifier.defaultMinSize(minWidth = 16.dp, minHeight = 16.dp)
                    .background(if (selected) card else CCColor.Charging.copy(alpha = .18f), CircleShape)
                    .padding(horizontal = 4.dp), contentAlignment = Alignment.Center,
            ) {
                Text(count.toString(), color = if (selected) ink else CCColor.Charging,
                    fontSize = 10.sp, lineHeight = 13.sp, fontWeight = FontWeight.Bold)
            }
        }
    }
}

@Composable
internal fun ChargeSearch(query: String, change: (String) -> Unit) {
    val dark = LocalIsDark.current
    val ink = if (dark) CCDarkColor.Ink else CCColor.Ink
    val grey = if (dark) CCDarkColor.Grey else CCColor.Grey
    val chip = if (dark) CCDarkColor.Chip else CCColor.Chip
    BasicTextField(
        value = query, onValueChange = change, singleLine = true,
        textStyle = TextStyle(color = ink, fontSize = 13.sp, lineHeight = 19.sp),
        cursorBrush = SolidColor(CCThemeColor.iris),
        modifier = Modifier.fillMaxWidth().height(42.dp),
        decorationBox = { input ->
            Row(
                Modifier.fillMaxSize().background(chip, RoundedCornerShape(14.dp)).padding(horizontal = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(9.dp), verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(CCIcons.Search, null, Modifier.size(15.dp), tint = grey)
                Box(Modifier.weight(1f)) {
                    if (query.isEmpty()) Text("搜索楼栋，如 乾园8 / 菁园", color = grey, fontSize = 13.sp, maxLines = 1)
                    input()
                }
            }
        },
    )
}

@Composable
internal fun <T> ChargeSegments(
    options: List<Pair<T, String>>,
    current: T,
    onChange: (T) -> Unit,
    modifier: Modifier = Modifier,
) {
    val dark = LocalIsDark.current
    val ink = if (dark) CCDarkColor.Ink else CCColor.Ink
    val track = if (dark) CCDarkColor.ChipGround else CCColor.ChipGround
    val thumb = if (dark) CCDarkColor.Card else Color.White
    Row(modifier.background(track, CircleShape).padding(4.dp), verticalAlignment = Alignment.CenterVertically) {
        for ((key, label) in options) {
            val active = key == current
            Box(
                Modifier.weight(1f).defaultMinSize(minHeight = 28.dp).clip(CircleShape)
                    .background(if (active) thumb else Color.Transparent)
                    .semantics { selected = active }.clickableNoRipple { onChange(key) },
                contentAlignment = Alignment.Center,
            ) {
                Text(label, color = ink, fontSize = 13.sp, lineHeight = 19.sp, maxLines = 1,
                    overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

@Composable
internal fun ChargeInset(
    modifier: Modifier = Modifier,
    roundness: androidx.compose.ui.unit.Dp = CCRadius.Picture,
    color: Color = if (LocalIsDark.current) CCDarkColor.Ground else CCColor.Ground,
    padding: PaddingValues = PaddingValues(12.dp),
    gap: androidx.compose.ui.unit.Dp = 4.dp,
    content: @Composable ColumnScope.() -> Unit,
) {
    val stroke = if (LocalIsDark.current) CCDarkColor.Hairline else CCColor.Hairline
    val shape = RoundedCornerShape(roundness)
    Column(
        modifier.background(color, shape).border(1.dp, stroke, shape).padding(padding),
        verticalArrangement = Arrangement.spacedBy(gap), content = content,
    )
}

/** 全宽次级按钮 —— 对齐 `app.css:82-88` 的 `.softbtn`（42dp 高、`--ui-chip` 底、1dp 描边、胶囊）。 */
@Composable
internal fun ChargeSoftButton(
    text: String,
    icon: ImageVector? = null,
    enabled: Boolean = true,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    val dark = LocalIsDark.current
    val ink = if (dark) CCDarkColor.Ink else CCColor.Ink
    val bg = if (dark) CCDarkColor.Chip else CCColor.Chip
    val stroke = if (dark) CCDarkColor.Hairline else CCColor.Hairline
    Row(
        modifier
            .fillMaxWidth()
            .heightIn(min = 42.dp)
            .clip(CircleShape)
            .background(bg)
            .border(1.dp, stroke, CircleShape)
            .clickableNoRipple(enabled = enabled, onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 9.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (icon != null) {
            Icon(icon, contentDescription = null, modifier = Modifier.size(16.dp), tint = ink.copy(alpha = if (enabled) 1f else .5f))
            Spacer(Modifier.width(6.dp))
        }
        Text(
            text,
            color = ink.copy(alpha = if (enabled) 1f else .5f),
            fontSize = 13.sp,
            fontWeight = FontWeight.SemiBold,
        )
    }
}

/** 状态/遥测胶囊 —— 对齐 `app.css:4195-4209` 的 `.cc-telemetry-pill` / `.cc-status-pill`。 */
@Composable
internal fun ChargeStatusPill(
    text: String,
    bg: Color,
    fg: Color,
    dot: Color? = null,
    pulse: Boolean = false,
) {
    Row(
        Modifier.clip(CircleShape).background(bg).padding(horizontal = 11.dp, vertical = 5.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (dot != null) {
            if (pulse) {
                Box(Modifier.size(14.dp).background(dot.copy(alpha = .22f), CircleShape), contentAlignment = Alignment.Center) {
                    Box(Modifier.size(8.dp).background(dot, CircleShape))
                }
            } else {
                Box(Modifier.size(8.dp).background(dot, CircleShape))
            }
        }
        Text(text, color = fg, fontSize = 12.sp, fontWeight = FontWeight.Medium, lineHeight = 16.sp)
    }
}
