package cn.edu.haust.campusassistant.core.design.component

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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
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
import cn.edu.haust.campusassistant.core.design.theme.GlassVisuals
import cn.edu.haust.campusassistant.core.design.theme.LocalIsDark
import cn.edu.haust.campusassistant.core.design.token.CCColor
import cn.edu.haust.campusassistant.core.design.token.CCDarkColor
import cn.edu.haust.campusassistant.core.design.token.CCMotion
import cn.edu.haust.campusassistant.core.design.token.CCRadius
import cn.edu.haust.campusassistant.core.design.token.CCShadow

/**
 * 焦点卡 —— 全页唯一一张渐变卡（契约 §7.1 L2：至多一个）。
 *
 * ## 规格来源（逐条对应 `app.css:127-167`，不是自创）
 * ```css
 * .focus {
 *   position: relative; overflow: hidden;
 *   border-radius: var(--ik-radius-card);        /* 20px */
 *   padding: 18px 18px 16px;
 *   color: #fff;
 *   background: linear-gradient(170deg, var(--ik-wash-top), var(--ik-wash-bottom));
 *   box-shadow: var(--ik-shadow-wash);           /* 0 8px 28px rgba(82,79,208,.28) */
 * }
 * .focus::after {                                /* 左上径向高光 */
 *   content: ""; position: absolute; left: -30px; top: -40px;
 *   width: 160px; height: 160px; border-radius: 50%;
 *   background: radial-gradient(circle, rgba(255,255,255,.14) 0%, transparent 70%);
 * }
 * .focus-rings { position: absolute; right: 0; bottom: 0; width: 220px; height: 140px; }
 * .focus-rings circle { fill: none; stroke: rgba(255,255,255,.11); stroke-width: 1; }
 * .focus-rings circle:nth-child(3) { stroke: rgba(255,255,255,.08); }
 * .focus-rings circle:nth-child(4) { stroke: rgba(255,255,255,.05); }
 * ```
 * 四个同心圆的几何来自 `Home.tsx:1170` 的 SVG：
 * `viewBox="0 0 260 160"`，圆心 `(236,148)`，半径 `54 / 86 / 118 / 150`。
 * 注意 viewBox 是 260×160 而容器是 220×140 —— 这里按容器宽高比换算，
 * 用「右下角为基准」的相对位置还原，避免写死像素。
 *
 * ## 内部排版（自上而下，全部真实值）
 * | 元素 | 值 |
 * |---|---|
 * | `.focus-tag` | 12.5sp/600，padding 3px 10px，圆角 999px，底 rgba(255,255,255,.2) |
 * | `.focus-time` | 13.5sp/500，opacity .88 |
 * | `.focus-course b` | 21sp/700，line-height 1.28 |
 * | `.focus-course span` | 13sp，opacity .84 |
 * | `.focus-exam` | 圆角 14px，底 rgba(0,0,0,.14)，padding 10px 12px，13sp |
 * | `.focus-count` | 13sp/500，opacity .88 |
 *
 * ## 「进行中」小绿点
 * `.focus.current .focus-tag::before { width:6px; height:6px; background:#8cf5be;
 *  margin-right:6px; animation: pulse 1.6s ease-in-out infinite }`
 * `@keyframes pulse { 50% { opacity: .35 } }`
 * 这个绿是**焦点卡内部的白底绿点**，只表示「正在进行」，不是 AVAILABLE 语义绿。
 *
 * ## 空闲态
 * `.focus.idle { background: var(--ik-card); color: var(--ik-ink);
 *                box-shadow: var(--ik-shadow-card); }` + `::after { display:none }`
 * 见 [FocusCardIdle]。
 *
 * ## 硬规则
 * **全页只允许一张焦点卡。** 列表里不得出现第二张渐变卡。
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
) {
    val dark = LocalIsDark.current
    val shape = RoundedCornerShape(CCRadius.Card)
    // DS-04：深色下不再关闭装饰层（参考端深色保留同一套白色低透明度高光/圆环）
    val decorations = GlassVisuals.focusCardDecorations(dark)
    val gradient = GlassVisuals.focusCardGradient(dark)
    val shadowColor = GlassVisuals.focusShadowColor(dark)

    Box(
        modifier = modifier
            .fillMaxWidth()
            .shadow(
                elevation = CCShadow.WashElevation,
                shape = shape,
                ambientColor = shadowColor,
                spotColor = shadowColor,
            )
            .clip(shape)
            .background(
                Brush.linearGradient(
                    colors = gradient,
                    start = Offset(0f, 0f),
                    // 170deg ≈ 从顶部略偏右往下；用画面高度作为终点即可读出方向
                    end = Offset(60f, 1000f),
                )
            )
            .drawBehind { if (decorations) drawFocusDecorations() }
            .then(if (onClick != null) Modifier.clickableNoRipple(onClick = onClick) else Modifier)
            .padding(start = 18.dp, end = 18.dp, top = 18.dp, bottom = 16.dp),
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            // ── .focus-top ──────────────────────────────────────────────
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (showLiveDot) LiveDot()
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(CCRadius.Full))
                            .background(CCColor.FocusTagBg)
                            .padding(horizontal = 10.dp, vertical = 3.dp),
                    ) {
                        Text(
                            text = badge,
                            color = Color.White,
                            fontSize = 12.5.sp,
                            fontWeight = FontWeight.SemiBold,
                        )
                    }
                }
                Text(
                    text = timeText,
                    color = Color.White.copy(alpha = 0.88f),
                    fontSize = 13.5.sp,
                    fontWeight = FontWeight.Medium,
                )
            }

            // ── .focus-course b ─────────────────────────────────────────
            Text(
                text = title,
                color = Color.White,
                fontSize = 21.sp,
                fontWeight = FontWeight.Bold,
                lineHeight = 27.sp,   // 21 * 1.28
                modifier = Modifier.padding(top = 6.dp),
            )

            // ── .focus-course span ──────────────────────────────────────
            if (subtitle != null) {
                Text(
                    text = subtitle,
                    color = Color.White.copy(alpha = 0.84f),
                    fontSize = 13.sp,
                )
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

/**
 * 左上径向高光 + 右下四道同心环。
 *
 * 用 `drawBehind` 而不是塞子元素：装饰层不参与布局，
 * 塞子元素会让 padding 计算变得难以预测。
 *
 * ## 同心环的几何换算
 * SVG: viewBox 260×160，圆心 (236,148)，半径 54/86/118/150。
 * 容器: 220×140，锚定 right:0 / bottom:0。
 * 换算：圆心距右下角 = ((260-236)/260, (160-148)/160) = (0.0923, 0.075) 的 viewBox 尺寸，
 * 即距右下 ≈ (24/260*容器宽, 12/160*容器高)，半径按同一比例缩放。
 */
private fun DrawScope.drawFocusDecorations() {
    // ::after 径向高光：left:-30 top:-40 w:160 h:160 → 圆心 (50,40)，半径 80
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

    // ── 右下同心环 ──────────────────────────────────────────────────────
    // 真实实现（Home.tsx:1170 + app.css:136-143）：
    //   <svg class="focus-rings" viewBox="0 0 260 160">  ← 元素固定 220×140px
    //     <circle cx="236" cy="148" r="54|86|118|150" />
    // 元素 `position:absolute; right:0; bottom:0`，外层 `.focus { overflow:hidden }`。
    //
    // 关键点：**半径是相对 260×160 视口的，不是相对卡片宽度。**
    // SVG 默认 preserveAspectRatio=xMidYMid meet，把 260×160 等比塞进 220×140：
    //   scale = min(220/260, 140/160) = 0.846
    // 所以缩放系数是**常量 0.846**，与卡片多宽无关。
    // 圆心 (236,148) 因此落在距右下约 (20,12)dp 处，最外圈 r≈127dp
    // 远超出卡片边界 —— 被 overflow 裁掉后只剩左上的一道弧。
    // 这就是参考图里「右下几道极淡弧线」的来源，不是四道完整的圆。
    val svgScale = 220.dp.toPx() / 260.dp.toPx()   // = 0.8462
    val viewportHeight = 160.dp.toPx() * svgScale
    val boxTopOffset = (140.dp.toPx() - viewportHeight) / 2f
    val cx = size.width - 220.dp.toPx() + 236.dp.toPx() * svgScale
    val cy = size.height - 140.dp.toPx() + 148.dp.toPx() * svgScale + boxTopOffset
    val rings = listOf(
        Triple(54.dp.toPx() * svgScale, CCColor.FocusRing1, 1.dp.toPx()),   // .11
        Triple(86.dp.toPx() * svgScale, CCColor.FocusRing1, 1.dp.toPx()),   // .11（第 2 个用默认）
        Triple(118.dp.toPx() * svgScale, CCColor.FocusRing3, 1.dp.toPx()),  // .08
        Triple(150.dp.toPx() * svgScale, CCColor.FocusRing4, 1.dp.toPx()),  // .05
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
 * 「进行中」绿点 —— 6dp，#8cf5be，pulse 1.6s（`@keyframes pulse { 50% { opacity: .35 } }`）。
 *
 * 契约 §8.6 要求尊重「减少动态效果」，所以提供 [animate] 开关：
 * 调用方先问 `DeviceCapabilityManager.reducedMotion()`，为 true 时传 false。
 */
@Composable
fun LiveDot(animate: Boolean = true) {
    val alpha = if (animate) {
        val transition = rememberInfiniteTransition(label = "livedot")
        val value by transition.animateFloat(
            initialValue = 1f,
            targetValue = 0.35f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = CCMotion.LIVE_DOT_MS),
                repeatMode = RepeatMode.Reverse,
            ),
            label = "livedot-alpha",
        )
        value
    } else 1f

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
 *
 * 规格：纯白底、深色文字、无高光无圆环、普通卡阴影。
 * 保持同样的 20dp 圆角和 18/18/16 padding，让布局不跳动。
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
    Column(
        modifier = modifier
            .fillMaxWidth()
            .then(
                if (dark) Modifier else Modifier.shadow(
                    elevation = CCShadow.CardElevation,
                    shape = RoundedCornerShape(CCRadius.Card),
                    ambientColor = CCShadow.VioletGrey.copy(alpha = CCShadow.CardAlpha),
                    spotColor = CCShadow.VioletGrey.copy(alpha = CCShadow.CardAlpha),
                )
            )
            .clip(RoundedCornerShape(CCRadius.Card))
            .background(if (dark) CCDarkColor.Card else CCColor.Card)
            .then(if (onClick != null) Modifier.clickableNoRipple(onClick = onClick) else Modifier)
            .padding(start = 18.dp, end = 18.dp, top = 18.dp, bottom = 16.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Text(
            text = title,
            color = if (dark) CCDarkColor.Ink else CCColor.Ink,
            fontSize = 19.sp,      // .focus-idle b { font-size: 19px }
            fontWeight = FontWeight.Bold,
            lineHeight = 26.sp,    // 19 * 1.35
        )
        if (subtitle != null) {
            Text(
                text = subtitle,
                color = if (dark) CCDarkColor.Grey else CCColor.Grey,
                fontSize = 13.5.sp, // .focus-idle span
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
 * `.focus-btn` —— 焦点卡空闲态里的主按钮（`app.css:166`）：
 * `padding:10px 20px; border-radius:999px; background:linear-gradient(180deg, iris-top, iris);
 *  color:#fff; font-weight:600; font-size:14px; box-shadow:var(--ik-shadow-iris)`。
 */
@Composable
fun FocusIdleButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val haptics = cn.edu.haust.campusassistant.core.design.theme.LocalHaptics.current
    Box(
        modifier = modifier
            .shadow(
                elevation = CCShadow.IrisElevation,
                shape = RoundedCornerShape(CCRadius.Full),
                ambientColor = GlassVisuals.irisShadowColor(LocalIsDark.current),
                spotColor = GlassVisuals.irisShadowColor(LocalIsDark.current),
            )
            .clip(RoundedCornerShape(CCRadius.Full))
            .background(
                Brush.verticalGradient(
                    listOf(CCColor.IrisTop, CCColor.Iris),
                ),
            )
            .clickablePressable(targetScale = CCMotion.BUTTON_PRESS_SCALE) {
                haptics.light()
                onClick()
            }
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
