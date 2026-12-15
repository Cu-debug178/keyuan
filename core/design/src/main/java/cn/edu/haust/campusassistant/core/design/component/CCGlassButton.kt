package cn.edu.haust.campusassistant.core.design.component

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch
import cn.edu.haust.campusassistant.core.design.theme.GlassVisuals
import cn.edu.haust.campusassistant.core.design.theme.LocalHaptics
import cn.edu.haust.campusassistant.core.design.theme.LocalIsDark
import cn.edu.haust.campusassistant.core.design.token.CCColor
import cn.edu.haust.campusassistant.core.design.token.CCMotion

/**
 * 全站统一液态玻璃按钮 —— 1:1 移植参考端 `AppGlassKit.tsx:31-107` 的 `<AppGlassButton>`。
 *
 * ## 六种变体（app-glass-kit.css:53-150）
 * | variant | 浅色 | 深色 |
 * |---|---|---|
 * | primary | `--ag-primary` `#5560f5` 白字 | `#6c79ff` |
 * | secondary | `rgba(148,163,184,.16)` + 边框 | `rgba(255,255,255,.08)` |
 * | clear | 玻璃底 + 内高光 + 投影 | `rgba(30,33,42,.68)` |
 * | danger | `#e5484d` 白字 | `#ff6269` |
 * | icon | 40×40 玻璃圆钮（同 clear） | 同 clear |
 * | floatingCta | `--ag-cta-bg` 渐变 + 52dp | 深色渐变 |
 *
 * ## 尺寸（三档 + 图标）
 * sm 34dp / 13sp，md 42dp / 14sp，lg 50dp / 15sp，icon 40×40 / 图标 19dp。
 *
 * ## 交互
 * - 点击先触发 `haptic('light')`（DS-09）；
 * - `onClick` 是挂起函数时自动进入 pending 防连点态（透明度 .56，忽略重复点击）；
 * - 按压 `scale(.968)`（170ms spring），禁用/等待中 opacity .56。
 */
enum class CCGlassVariant { Primary, Secondary, Clear, Danger, Icon, FloatingCta }

enum class CCGlassSize { Sm, Md, Lg }

@Composable
fun CCGlassButton(
    onClick: suspend () -> Unit,
    modifier: Modifier = Modifier,
    variant: CCGlassVariant = CCGlassVariant.Secondary,
    size: CCGlassSize = CCGlassSize.Md,
    enabled: Boolean = true,
    block: Boolean = false,
    icon: ImageVector? = null,
    iconContentDescription: String? = null,
    text: String? = null,
    pending: Boolean = false,
) {
    val dark = LocalIsDark.current
    val haptics = LocalHaptics.current
    val scope = rememberCoroutineScope()
    var busy by remember { mutableStateOf(false) }
    val interaction = remember { MutableInteractionSource() }
    val isPending = pending || busy
    val active = enabled && !isPending
    val effectiveVariant = if (text == null && icon != null && variant == CCGlassVariant.Secondary) {
        CCGlassVariant.Icon
    } else {
        variant
    }
    val isIcon = effectiveVariant == CCGlassVariant.Icon
    val isFloatingCta = effectiveVariant == CCGlassVariant.FloatingCta
    val shape = RoundedCornerShape(9999.dp)

    val height = when {
        isIcon -> 40.dp
        isFloatingCta -> 52.dp
        else -> when (size) {
            CCGlassSize.Sm -> 34.dp
            CCGlassSize.Md -> 42.dp
            CCGlassSize.Lg -> 50.dp
        }
    }
    val hPad = when (size) {
        CCGlassSize.Sm -> 14.dp
        CCGlassSize.Md -> 18.dp
        CCGlassSize.Lg -> 22.dp
    }
    val fontSize = when {
        isFloatingCta -> 15.2.sp
        size == CCGlassSize.Sm -> 13.sp
        size == CCGlassSize.Md -> 14.sp
        else -> 15.sp
    }
    val iconSize = if (isIcon) 19.dp else 16.dp

    // 颜色按变体 + 明暗取值（app-glass-kit.css:12-53）
    val textColor = when (effectiveVariant) {
        CCGlassVariant.Primary, CCGlassVariant.Danger -> Color.White
        CCGlassVariant.FloatingCta -> GlassVisuals.ctaTextColor(dark)
        CCGlassVariant.Clear, CCGlassVariant.Icon -> if (dark) Color(0xFFF3F5F9) else Color(0xFF141720)
        CCGlassVariant.Secondary -> if (dark) Color(0xFFF3F5F9) else Color(0xFF141720)
    }
    val backgroundBrush: Brush = when (effectiveVariant) {
        CCGlassVariant.Primary ->
            Brush.verticalGradient(listOf(if (dark) Color(0xFF6C79FF) else Color(0xFF5560F5), if (dark) Color(0xFF6C79FF) else Color(0xFF5560F5)))
        CCGlassVariant.Danger ->
            Brush.verticalGradient(listOf(if (dark) Color(0xFFFF6269) else Color(0xFFE5484D), if (dark) Color(0xFFFF6269) else Color(0xFFE5484D)))
        CCGlassVariant.FloatingCta ->
            Brush.verticalGradient(GlassVisuals.ctaGradient(dark))
        CCGlassVariant.Secondary ->
            Brush.verticalGradient(
                listOf(
                    if (dark) Color(0x14FFFFFF) else Color(0x2994A3B8),
                    if (dark) Color(0x14FFFFFF) else Color(0x2994A3B8),
                ),
            )
        CCGlassVariant.Clear, CCGlassVariant.Icon ->
            Brush.verticalGradient(
                listOf(
                    if (dark) Color(0xAD1E212A) else Color(0xB8FFFFFF),
                    if (dark) Color(0xAD1E212A) else Color(0xB8FFFFFF),
                ),
            )
    }
    val borderColor = when (effectiveVariant) {
        CCGlassVariant.Primary -> Color(0x29FFFFFF)
        CCGlassVariant.Danger -> Color(0x24FFFFFF)
        CCGlassVariant.FloatingCta -> GlassVisuals.ctaBorder
        CCGlassVariant.Secondary -> if (dark) Color(0x11FFFFFF) else Color(0x0E0F172A)
        CCGlassVariant.Clear, CCGlassVariant.Icon -> if (dark) Color(0x21FFFFFF) else Color(0x170F172A)
    }
    val isGlass = effectiveVariant == CCGlassVariant.Clear || isIcon
    val shadowColor = when (effectiveVariant) {
        CCGlassVariant.Primary, CCGlassVariant.Danger -> Color(0x385560F5)
        CCGlassVariant.FloatingCta -> if (dark) Color(0x73000000) else Color(0x47181E38)
        CCGlassVariant.Clear, CCGlassVariant.Icon -> if (dark) Color(0x73000000) else Color(0x14181E38)
        CCGlassVariant.Secondary -> Color.Transparent
    }

    val baseModifier = modifier
        .then(
            when {
                isIcon -> Modifier.size(40.dp)
                block -> Modifier.fillMaxWidth().height(height)
                else -> Modifier.height(height)
            },
        )
        .then(
            if (effectiveVariant == CCGlassVariant.Primary || effectiveVariant == CCGlassVariant.Danger ||
                isFloatingCta || isGlass || effectiveVariant == CCGlassVariant.Secondary
            ) {
                Modifier.shadow(
                    elevation = if (isFloatingCta) 12.dp else 6.dp,
                    shape = shape,
                    ambientColor = shadowColor,
                    spotColor = shadowColor,
                )
            } else Modifier
        )
        .clip(shape)
        .background(backgroundBrush, alpha = if (active) 1f else 0.56f)
        .border(1.dp, borderColor, shape)
        .pressScale(
            interaction = interaction,
            targetScale = 0.968f,
        )
        .clickable(
            enabled = active,
            interactionSource = interaction,
            indication = null,
            role = Role.Button,
        ) {
            haptics.light()
            scope.launch {
                busy = true
                try {
                    onClick()
                } finally {
                    busy = false
                }
            }
        }
        .padding(horizontal = if (isIcon) 0.dp else hPad)

    Box(
        modifier = baseModifier,
        contentAlignment = Alignment.Center,
    ) {
        // inset 0 1px 0 高光与 floatingCta 的湿润反光：用 matchParentSize 叠层，
        // 不参与父 Box 测量（直接 fillMaxWidth 会把圆形图标钮撑成整行宽）。
        if (isGlass || isFloatingCta) {
            Box(
                modifier = Modifier
                    .matchParentSize()
                    .padding(horizontal = if (isIcon) 7.dp else 10.dp)
                    .drawWithContent {
                        drawContent()
                        val inset = if (isIcon) 7.dp.toPx() else 10.dp.toPx()
                        drawLine(
                            color = if (isFloatingCta) GlassVisuals.ctaInnerHighlight
                            else if (dark) Color(0x38FFFFFF) else Color(0xD9FFFFFF),
                            start = androidx.compose.ui.geometry.Offset(inset, 1.dp.toPx()),
                            end = androidx.compose.ui.geometry.Offset(this.size.width - inset, 1.dp.toPx()),
                            strokeWidth = 1.dp.toPx(),
                        )
                    },
            )
        }
        if (isFloatingCta) {
            Box(
                modifier = Modifier
                    .matchParentSize()
                    .padding(horizontal = 26.dp, vertical = 2.dp)
                    .clip(shape)
                    .background(
                        Brush.verticalGradient(
                            listOf(Color(0x33FFFFFF), Color.Transparent),
                        ),
                    ),
            )
        }
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center,
        ) {
            if (icon != null) {
                Icon(
                    imageVector = icon,
                    contentDescription = iconContentDescription,
                    tint = textColor,
                    modifier = Modifier.size(iconSize),
                )
                if (text != null) Spacer(Modifier.width(7.dp))
            }
            if (text != null) {
                Text(
                    text = text,
                    color = textColor,
                    fontSize = fontSize,
                    fontWeight = FontWeight(if (isFloatingCta) 640 else 600),
                    maxLines = 1,
                )
            }
        }
    }
}

/** 40dp 玻璃圆形图标钮 —— `AppHeader` 返回 / 刷新 / 动作统一用它（DS-08）。 */
@Composable
fun CCGlassIconButton(
    icon: ImageVector,
    contentDescription: String?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    CCGlassButton(
        onClick = { onClick() },
        modifier = modifier,
        variant = CCGlassVariant.Icon,
        enabled = enabled,
        icon = icon,
        iconContentDescription = contentDescription,
    )
}
