package cn.edu.haust.campusassistant.ui.screen

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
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
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import cn.edu.haust.campusassistant.core.design.component.CCPageHeader
import cn.edu.haust.campusassistant.core.design.component.clickablePressable
import cn.edu.haust.campusassistant.core.design.icon.CCIcons
import cn.edu.haust.campusassistant.core.design.theme.LocalHaptics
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

/** GlassTabs 在静止时使用白色或 neutral-700，拖动时才显示折射层。 */
internal fun chargeSegmentHighlight(dark: Boolean): Color = if (dark) Color(0xFF404040) else Color.White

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
    compact: Boolean = false,
) {
    val dark = LocalIsDark.current
    val haptics = LocalHaptics.current
    val card = if (dark) CCDarkColor.Card else CCColor.Card
    val ink = if (dark) CCDarkColor.Ink else CCColor.Ink
    val grey = if (dark) CCDarkColor.Grey else CCColor.Grey
    val iris = if (dark) CCDarkColor.Iris else CCColor.Iris
    val neutral = if (dark) CCDarkColor.Hairline else CCColor.Hairline
    val accent = if (favorite) CCColor.Charging else iris
    val selectedFg = if (favorite || !dark) Color.White else CCDarkColor.BrandInk
    val fg = if (selected) selectedFg else if (favorite) accent else grey
    val fgEnabled = fg.copy(alpha = if (enabled) 1f else .48f)
    Row(
        Modifier.clip(CircleShape)
            .background(if (selected) accent else card)
            .border(1.dp, if (selected) Color.Transparent else if (favorite) accent.copy(alpha = .28f) else neutral, CircleShape)
            .semantics { this.selected = selected }
            .clickablePressable(enabled = enabled) {
                haptics.light()
                onClick()
            }
            .defaultMinSize(minHeight = if (compact) 30.dp else 32.dp)
            .padding(
                horizontal = if (compact) 10.dp else 14.dp,
                vertical = if (compact) 5.dp else 6.dp,
            ),
        horizontalArrangement = Arrangement.spacedBy(if (compact) 4.dp else 5.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        icon?.let { Icon(it, null, Modifier.size(if (compact) 13.dp else 14.dp), tint = fgEnabled) }
        dot?.let { Box(Modifier.size(6.dp).background(it, CircleShape)) }
        Text(
            label,
            fontSize = if (compact) 12.sp else 13.sp,
            lineHeight = if (compact) 16.sp else 18.sp,
            color = fgEnabled,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
            maxLines = 1,
        )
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
    val haptics = LocalHaptics.current
    val ink = if (dark) CCDarkColor.Ink else CCColor.Ink
    val grey = if (dark) CCDarkColor.Grey else CCColor.Grey
    val chip = if (dark) CCDarkColor.Chip else CCColor.Chip
    val hairline = if (dark) CCDarkColor.Hairline else CCColor.Hairline
    var focused by remember { mutableStateOf(false) }
    val borderColor by animateColorAsState(
        targetValue = if (focused) CCThemeColor.iris else hairline,
        animationSpec = tween(durationMillis = 160),
        label = "charge-search-border",
    )
    val shape = RoundedCornerShape(CCRadius.Picture)
    BasicTextField(
        value = query,
        onValueChange = change,
        singleLine = true,
        textStyle = TextStyle(color = ink, fontSize = 13.sp, lineHeight = 19.sp),
        cursorBrush = SolidColor(CCThemeColor.iris),
        modifier = Modifier
            .fillMaxWidth()
            .height(42.dp)
            .onFocusChanged { focused = it.isFocused },
        decorationBox = { input ->
            Row(
                Modifier
                    .fillMaxSize()
                    .clip(shape)
                    .background(chip, shape)
                    .border(1.dp, borderColor, shape)
                    .padding(horizontal = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(9.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(CCIcons.Search, null, Modifier.size(15.dp), tint = if (focused) CCThemeColor.iris else grey)
                Box(Modifier.weight(1f)) {
                    if (query.isEmpty()) Text("搜索楼栋，如 乾园8 / 菁园", color = grey, fontSize = 13.sp, maxLines = 1)
                    input()
                }
                if (query.isNotEmpty()) {
                    Box(
                        modifier = Modifier
                            .size(24.dp)
                            .clip(CircleShape)
                            .clickablePressable {
                                haptics.light()
                                change("")
                            },
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(CCIcons.Close, contentDescription = "清除搜索", modifier = Modifier.size(14.dp), tint = grey)
                    }
                }
            }
        },
    )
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

/** 次级按钮 —— 对齐 `app.css:82-88` 的 `.softbtn`（42dp 高、`--ui-chip` 底、1dp 描边、胶囊）。 */
@Composable
internal fun ChargeSoftButton(
    text: String,
    icon: ImageVector? = null,
    enabled: Boolean = true,
    fullWidth: Boolean = true,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    val dark = LocalIsDark.current
    val haptics = LocalHaptics.current
    val ink = if (dark) CCDarkColor.Ink else CCColor.Ink
    val bg = if (dark) CCDarkColor.Chip else CCColor.Chip
    val stroke = if (dark) CCDarkColor.Hairline else CCColor.Hairline
    Row(
        modifier
            .then(if (fullWidth) Modifier.fillMaxWidth() else Modifier)
            .heightIn(min = 42.dp)
            .clip(CircleShape)
            .background(bg)
            .border(1.dp, stroke, CircleShape)
            .clickablePressable(enabled = enabled, targetScale = 0.965f) {
                haptics.light()
                onClick()
            }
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
            maxLines = 1,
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
