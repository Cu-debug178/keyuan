package cn.edu.haust.campusassistant.core.design.component

import androidx.compose.animation.core.EaseInOut
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import cn.edu.haust.campusassistant.core.design.icon.CCIcons
import cn.edu.haust.campusassistant.core.design.theme.GlassVisuals
import cn.edu.haust.campusassistant.core.design.theme.LocalHaptics
import cn.edu.haust.campusassistant.core.design.theme.LocalIsDark
import cn.edu.haust.campusassistant.core.design.theme.LocalReducedMotion
import cn.edu.haust.campusassistant.core.design.token.CCColor
import cn.edu.haust.campusassistant.core.design.token.CCDarkColor
import cn.edu.haust.campusassistant.core.design.token.CCMotion
import cn.edu.haust.campusassistant.core.design.token.CCRadius
import cn.edu.haust.campusassistant.core.design.token.CCShadow
import kotlin.math.tan

/**
 * 焦点卡 —— 全页唯一一张渐变卡（契约 §7.1 L2：至多一个）。
 * 逐条对应 `app.css:127-167`。
 */
@Composable
fun FocusCard(
    badge: String,
    timeText: String,
    title: String,
    subtitle: String? = null,
    footer: String? = null,
    showLiveDot: Boolean = false,
    innerBlock: (@Composable () -> Unit)? = null,
    onClick: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
    sessions: List<Pair<String, String?>> = emptyList(),
    showPinIcon: Boolean = false,
) {
    val dark = LocalIsDark.current
    val haptics = LocalHaptics.current
    val shape = RoundedCornerShape(CCRadius.Card)
    val decorations = GlassVisuals.focusCardDecorations(dark)
    val gradient = GlassVisuals.focusCardGradient(dark)
    val shadowColor = GlassVisuals.focusShadowColor(dark)

    Box(
        modifier = modifier
            .fillMaxWidth()
            .then(
                if (onClick != null) {
                    Modifier.clickablePressable(
                        targetScale = 0.99f,
                    ) {
                        haptics.light()
                        onClick()
                    }
                } else {
                    Modifier
                },
            )
            .shadow(
                elevation = CCShadow.WashElevation,
                shape = shape,
                ambientColor = shadowColor,
                spotColor = shadowColor,
            )
            .clip(shape)
            .drawBehind {
                // 精确 170deg（由上略偏右斜向下）线性渐变，跟随真实卡片高度而非硬编码像素
                val tan10 = tan(Math.toRadians(10.0)).toFloat()
                val dx = size.height * tan10 * 0.5f
                drawRect(
                    brush = Brush.linearGradient(
                        colors = gradient,
                        start = Offset(size.width * 0.5f - dx, 0f),
                        end = Offset(size.width * 0.5f + dx, size.height),
                    ),
                )
                if (decorations) drawFocusDecorations()
            }
            .padding(start = 18.dp, end = 18.dp, top = 18.dp, bottom = 16.dp),
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            // ── .focus-top ──────────────────────────────────────────────
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(CCRadius.Full))
                        .background(CCColor.FocusTagBg)
                        .padding(horizontal = 10.dp, vertical = 3.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (showLiveDot) LiveDot()
                    Text(
                        text = badge,
                        color = Color.White,
                        fontSize = 12.5.sp,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
                Text(
                    text = timeText,
                    color = Color.White.copy(alpha = 0.88f),
                    fontSize = 13.5.sp,
                    fontWeight = FontWeight.Medium,
                )
            }

            // ── .focus-course ───────────────────────────────────────────
            if (sessions.isNotEmpty()) {
                sessions.forEachIndexed { idx, (sessionTitle, sessionMeta) ->
                    if (idx > 0) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = 6.dp, bottom = 2.dp)
                                .height(1.dp)
                                .background(Color(0x2EFFFFFF)),
                        )
                    }
                    Text(
                        text = sessionTitle,
                        color = Color.White,
                        fontSize = 21.sp,
                        fontWeight = FontWeight.Bold,
                        lineHeight = 27.sp,
                        modifier = Modifier.padding(top = if (idx == 0) 6.dp else 4.dp),
                    )
                    if (!sessionMeta.isNullOrBlank()) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp),
                        ) {
                            if (showPinIcon) {
                                Icon(
                                    imageVector = CCIcons.Pin,
                                    contentDescription = null,
                                    tint = Color.White.copy(alpha = 0.84f),
                                    modifier = Modifier.size(14.dp),
                                )
                            }
                            Text(
                                text = sessionMeta,
                                color = Color.White.copy(alpha = 0.84f),
                                fontSize = 13.sp,
                            )
                        }
                    }
                }
            } else {
                Text(
                    text = title,
                    color = Color.White,
                    fontSize = 21.sp,
                    fontWeight = FontWeight.Bold,
                    lineHeight = 27.sp,
                    modifier = Modifier.padding(top = 6.dp),
                )
                if (subtitle != null) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                    ) {
                        if (showPinIcon) {
                            Icon(
                                imageVector = CCIcons.Pin,
                                contentDescription = null,
                                tint = Color.White.copy(alpha = 0.84f),
                                modifier = Modifier.size(14.dp),
                            )
                        }
                        Text(
                            text = subtitle,
                            color = Color.White.copy(alpha = 0.84f),
                            fontSize = 13.sp,
                        )
                    }
                }
            }

            // ── .focus-exam（内嵌块）────────────────────────────────────
            if (innerBlock != null) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 8.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(CCColor.FocusInnerBg)
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                ) {
                    innerBlock()
                }
            }

            // ── .focus-count ────────────────────────────────────────────
            if (footer != null) {
                Text(
                    text = footer,
                    color = Color.White.copy(alpha = 0.88f),
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Medium,
                    modifier = Modifier.padding(top = 6.dp),
                )
            }
        }
    }
}

private fun DrawScope.drawFocusDecorations() {
    val highlightCenter = Offset(50.dp.toPx(), 40.dp.toPx())
    val highlightRadius = 80.dp.toPx()
    drawCircle(
        brush = Brush.radialGradient(
            colors = listOf(CCColor.FocusHighlight, Color.Transparent),
            center = highlightCenter,
            radius = highlightRadius,
        ),
        radius = highlightRadius,
        center = highlightCenter,
    )

    val svgScale = 220.dp.toPx() / 260.dp.toPx()
    val viewportHeight = 160.dp.toPx() * svgScale
    val boxTopOffset = (140.dp.toPx() - viewportHeight) / 2f
    val cx = size.width - 220.dp.toPx() + 236.dp.toPx() * svgScale
    val cy = size.height - 140.dp.toPx() + 148.dp.toPx() * svgScale + boxTopOffset
    val rings = listOf(
        Triple(54.dp.toPx() * svgScale, CCColor.FocusRing1, 1.dp.toPx()),
        Triple(86.dp.toPx() * svgScale, CCColor.FocusRing1, 1.dp.toPx()),
        Triple(118.dp.toPx() * svgScale, CCColor.FocusRing3, 1.dp.toPx()),
        Triple(150.dp.toPx() * svgScale, CCColor.FocusRing4, 1.dp.toPx()),
    )
    rings.forEach { (radius, color, stroke) ->
        drawCircle(
            color = color,
            radius = radius,
            center = Offset(cx, cy),
            style = Stroke(width = stroke),
        )
    }
}

/**
 * 「进行中」绿点 —— 6dp，#8cf5be，完整周期 1.6s（半周期 800ms EaseInOut Reverse）。
 */
@Composable
fun LiveDot(animate: Boolean = true) {
    val reduced = LocalReducedMotion.current
    val alpha = if (animate && !reduced) {
        val transition = rememberInfiniteTransition(label = "livedot")
        val value by transition.animateFloat(
            initialValue = 1f,
            targetValue = 0.35f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = CCMotion.LIVE_DOT_MS / 2, easing = EaseInOut),
                repeatMode = RepeatMode.Reverse,
            ),
            label = "livedot-alpha",
        )
        value
    } else {
        1f
    }

    Box(
        modifier = Modifier
            .padding(end = 6.dp)
            .size(6.dp)
            .clip(RoundedCornerShape(CCRadius.Full))
            .background(CCColor.FocusLiveDot.copy(alpha = alpha)),
    )
}

/**
 * 焦点卡空闲态 —— `.focus.idle`。
 */
@Composable
fun FocusCardIdle(
    title: String,
    subtitle: String? = null,
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
    action: (@Composable () -> Unit)? = null,
) {
    val dark = LocalIsDark.current
    val haptics = LocalHaptics.current
    val shape = RoundedCornerShape(CCRadius.Card)
    Column(
        modifier = modifier
            .fillMaxWidth()
            .then(
                if (onClick != null) {
                    Modifier.clickablePressable(
                        targetScale = CCMotion.SCHEDULE_PRESS_SCALE,
                    ) {
                        haptics.light()
                        onClick()
                    }
                } else {
                    Modifier
                },
            )
            .then(
                if (dark) Modifier else Modifier.shadow(
                    elevation = CCShadow.CardElevation,
                    shape = shape,
                    ambientColor = CCShadow.VioletGrey.copy(alpha = CCShadow.CardAlpha),
                    spotColor = CCShadow.VioletGrey.copy(alpha = CCShadow.CardAlpha),
                ),
            )
            .clip(shape)
            .background(if (dark) CCDarkColor.Card else CCColor.Card)
            .padding(start = 18.dp, end = 18.dp, top = 18.dp, bottom = 16.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Text(
            text = title,
            color = if (dark) CCDarkColor.Ink else CCColor.Ink,
            fontSize = 19.sp,
            fontWeight = FontWeight.Bold,
            lineHeight = 26.sp,
        )
        if (subtitle != null) {
            Text(
                text = subtitle,
                color = if (dark) CCDarkColor.Grey else CCColor.Grey,
                fontSize = 13.5.sp,
            )
        }
        if (action != null) {
            Box(modifier = Modifier.padding(top = 8.dp)) {
                action()
            }
        }
    }
}

/**
 * `.focus-btn` —— 焦点卡空闲态里的主按钮。
 */
@Composable
fun FocusIdleButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val haptics = LocalHaptics.current
    val shape = RoundedCornerShape(CCRadius.Full)
    Box(
        modifier = modifier
            .clickablePressable(targetScale = CCMotion.BUTTON_PRESS_SCALE) {
                haptics.light()
                onClick()
            }
            .shadow(
                elevation = CCShadow.IrisElevation,
                shape = shape,
                ambientColor = GlassVisuals.irisShadowColor(LocalIsDark.current),
                spotColor = GlassVisuals.irisShadowColor(LocalIsDark.current),
            )
            .clip(shape)
            .background(
                Brush.verticalGradient(
                    listOf(CCColor.IrisTop, CCColor.Iris),
                ),
            )
            .padding(horizontal = 20.dp, vertical = 10.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = text,
            color = Color.White,
            fontSize = 14.sp,
            fontWeight = FontWeight.SemiBold,
        )
    }
}
