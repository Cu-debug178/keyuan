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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import cn.edu.haust.campusassistant.core.design.theme.GlassMode
import cn.edu.haust.campusassistant.core.design.theme.GlassVisuals
import cn.edu.haust.campusassistant.core.design.theme.LocalBackdropOrigin
import cn.edu.haust.campusassistant.core.design.theme.LocalGlassMode
import cn.edu.haust.campusassistant.core.design.theme.LocalHaptics
import cn.edu.haust.campusassistant.core.design.theme.LocalIsDark
import cn.edu.haust.campusassistant.core.design.theme.LocalReducedMotion
import cn.edu.haust.campusassistant.core.design.token.CCMotion
import kotlinx.coroutines.launch

/**
 * 全站统一液态玻璃按钮 —— 1:1 移植参考端 `AppGlassKit.tsx:31-107` 的 `<AppGlassButton>`。
 */
enum class CCGlassVariant { Primary, Secondary, Clear, Danger, Icon, FloatingCta }

enum class CCGlassSize { Sm, Md, Lg }

enum class CCIconPosition { Start, End }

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
    iconPosition: CCIconPosition = CCIconPosition.Start,
    iconModifier: Modifier = Modifier,
) {
    val dark = LocalIsDark.current
    val glassMode = LocalGlassMode.current
    val reduced = LocalReducedMotion.current
    val haptics = LocalHaptics.current
    val scope = rememberCoroutineScope()
    var busy by remember { mutableStateOf(false) }
    val interaction = remember { MutableInteractionSource() }
    val isPending = pending || busy
    val active = enabled && !isPending
    val refraction = glassMode == GlassMode.REFRACTION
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

    val textColor = when (effectiveVariant) {
        CCGlassVariant.Primary, CCGlassVariant.Danger -> Color.White
        CCGlassVariant.FloatingCta -> GlassVisuals.ctaTextColor(dark)
        CCGlassVariant.Clear, CCGlassVariant.Icon, CCGlassVariant.Secondary ->
            if (dark) Color(0xFFF3F5F9) else Color(0xFF141720)
    }
    val clearTint = if (refraction) {
        if (dark) Color(0xAD1E212A) else Color(0xB8FFFFFF)
    } else {
        if (dark) Color(0xEB1E212A) else Color(0xF5FFFFFF)
    }
    val backgroundBrush: Brush? = when (effectiveVariant) {
        CCGlassVariant.Primary -> {
            val c = if (dark) Color(0xFF6C79FF) else Color(0xFF5560F5)
            Brush.verticalGradient(listOf(c, c))
        }
        CCGlassVariant.Danger -> {
            val c = if (dark) Color(0xFFFF6269) else Color(0xFFE5484D)
            Brush.verticalGradient(listOf(c, c))
        }
        CCGlassVariant.FloatingCta ->
            Brush.verticalGradient(GlassVisuals.ctaGradient(dark))
        CCGlassVariant.Secondary -> {
            val c = if (dark) Color(0x14FFFFFF) else Color(0x2994A3B8)
            Brush.verticalGradient(listOf(c, c))
        }
        CCGlassVariant.Clear, CCGlassVariant.Icon -> null
    }
    val borderColor = when (effectiveVariant) {
        CCGlassVariant.Primary -> Color(0x29FFFFFF)
        CCGlassVariant.Danger -> Color(0x24FFFFFF)
        CCGlassVariant.FloatingCta -> GlassVisuals.ctaBorder
        CCGlassVariant.Secondary -> if (dark) Color(0x11FFFFFF) else Color(0x0E0F172A)
        CCGlassVariant.Clear, CCGlassVariant.Icon ->
            if (dark) Color(0x21FFFFFF) else Color(0x170F172A)
    }
    val isGlass = effectiveVariant == CCGlassVariant.Clear || isIcon
    val shadowColor = when (effectiveVariant) {
        CCGlassVariant.Primary, CCGlassVariant.Danger -> Color(0x385560F5)
        CCGlassVariant.FloatingCta -> if (dark) Color(0x73000000) else Color(0x47181E38)
        CCGlassVariant.Clear, CCGlassVariant.Icon -> if (dark) Color(0x73000000) else Color(0x14181E38)
        CCGlassVariant.Secondary -> Color.Transparent
    }
    val hasShadow = active && (
        effectiveVariant == CCGlassVariant.Primary ||
            effectiveVariant == CCGlassVariant.Danger ||
            isFloatingCta ||
            isGlass
        )

    val sizeModifier = when {
        isIcon -> Modifier.size(40.dp)
        block -> Modifier.fillMaxWidth().height(height)
        else -> Modifier.height(height)
    }

    val surfaceModifier = if (isGlass) {
        Modifier.ccLiquidBackdrop(
            shape = shape,
            tint = clearTint,
            blurRadius = 18.dp,
            cornerRadius = if (isIcon) 20.dp else 999.dp,
            dark = dark,
            refraction = refraction,
            saturate = 1.65f,
            sourceWindowOrigin = LocalBackdropOrigin.current,
        )
    } else {
        Modifier.background(backgroundBrush!!)
    }

    val baseModifier = modifier
        .then(sizeModifier)
        .graphicsLayer { alpha = if (active) 1f else 0.56f }
        .pressScale(
            interaction = interaction,
            animate = active,
            targetScale = 0.968f,
            durationMs = 170,
            easing = CCMotion.SpringEasing,
        )
        .then(
            if (hasShadow) {
                Modifier.shadow(
                    elevation = if (isFloatingCta) 12.dp else if (isGlass) 8.dp else 6.dp,
                    shape = shape,
                    ambientColor = shadowColor,
                    spotColor = shadowColor,
                )
            } else {
                Modifier
            },
        )
        .clip(shape)
        .then(surfaceModifier)
        .border(1.dp, borderColor, shape)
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
        // 顶部单次 inset 内高光 + 底部微妙内暗影，严格对齐 `--ag-glass-highlight`
        if ((isGlass && GlassVisuals.drawsInnerHighlight(glassMode)) || isFloatingCta) {
            val insetDp = if (isIcon) 8.dp else 12.dp
            val topHighlight = if (isFloatingCta) {
                GlassVisuals.ctaInnerHighlight
            } else if (dark) {
                Color(0x38FFFFFF)
            } else {
                Color(0xD9FFFFFF)
            }
            val bottomRim = if (dark) Color(0x52000000) else Color(0x0A0F172A)
            Box(
                modifier = Modifier
                    .matchParentSize()
                    .drawWithContent {
                        drawContent()
                        val canvasSize = this.size
                        val insetPx = insetDp.toPx().coerceAtMost(canvasSize.width * 0.35f)
                        val strokePx = 1.dp.toPx()
                        drawLine(
                            color = topHighlight,
                            start = Offset(insetPx, strokePx * 0.5f),
                            end = Offset(canvasSize.width - insetPx, strokePx * 0.5f),
                            strokeWidth = strokePx,
                        )
                        if (isGlass) {
                            drawLine(
                                color = bottomRim,
                                start = Offset(insetPx, canvasSize.height - strokePx * 0.5f),
                                end = Offset(canvasSize.width - insetPx, canvasSize.height - strokePx * 0.5f),
                                strokeWidth = strokePx,
                            )
                        }
                    },
            )
        }
        if (isFloatingCta && GlassVisuals.ctaGlows(glassMode) && !reduced) {
            Box(
                modifier = Modifier
                    .matchParentSize()
                    .padding(horizontal = 24.dp, vertical = 2.dp)
                    .clip(shape)
                    .blur(10.dp)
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
            if (icon != null && iconPosition == CCIconPosition.Start) {
                Icon(
                    imageVector = icon,
                    contentDescription = iconContentDescription,
                    tint = textColor,
                    modifier = iconModifier.size(iconSize),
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
            if (icon != null && iconPosition == CCIconPosition.End) {
                if (text != null) Spacer(Modifier.width(7.dp))
                Icon(
                    imageVector = icon,
                    contentDescription = iconContentDescription,
                    tint = textColor,
                    modifier = iconModifier.size(iconSize),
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
    iconModifier: Modifier = Modifier,
) {
    CCGlassButton(
        onClick = { onClick() },
        modifier = modifier,
        variant = CCGlassVariant.Icon,
        enabled = enabled,
        icon = icon,
        iconContentDescription = contentDescription,
        iconModifier = iconModifier,
    )
}
