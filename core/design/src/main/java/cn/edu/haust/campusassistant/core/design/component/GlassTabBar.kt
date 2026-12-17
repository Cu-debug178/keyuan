package cn.edu.haust.campusassistant.core.design.component

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import android.graphics.BlurMaskFilter
import android.graphics.Paint
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import cn.edu.haust.campusassistant.core.design.theme.GlassLens
import cn.edu.haust.campusassistant.core.design.theme.GlassVisuals
import cn.edu.haust.campusassistant.core.design.theme.LocalBackdropOrigin
import cn.edu.haust.campusassistant.core.design.theme.LocalGlassMode
import cn.edu.haust.campusassistant.core.design.theme.LocalHaptics
import cn.edu.haust.campusassistant.core.design.theme.LocalIsDark
import cn.edu.haust.campusassistant.core.design.theme.LocalReducedMotion
import cn.edu.haust.campusassistant.core.design.token.CCColor
import cn.edu.haust.campusassistant.core.design.token.CCDarkColor
import cn.edu.haust.campusassistant.core.design.token.CCGlass
import cn.edu.haust.campusassistant.core.design.token.CCMotion
import cn.edu.haust.campusassistant.core.design.token.CCRadius
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * 玻璃胶囊底栏使用 kexiaomiao 的 `.mobile-nav`（`app.css:1233-1350`）+
 * 选中透镜 `glass-lens.tsx`（`TRAVEL_W=0.12` / `TRAVEL_H=0.35` / `HOLD=100ms`）。
 *
 * 四态：
 * - 静止：选中滑块为扁平渐变胶囊，底栏带 `ccLiquidBackdrop` 实时折射 + `ccGlassLighting` 圆边反光；
 * - 按下：按在另一项上 holding `HOLD=100ms` 后透镜在按点张开；
 * - 拖动：滑块以 `drag` 弹簧（omega=40, zeta=0.999）跟手，同时宽度 +12%、高度 +35% 膨胀；
 * - 松手：以 `slide` 弹簧（omega=14, zeta=0.75）落位，膨胀按 press 弹簧回落到 0。
 *
 * `lite` 模式下仅过渡滑块位置。减少动态效果启用时直接落位。
 */
@Composable
fun GlassTabBar(
    items: List<TabItem>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    val dark = LocalIsDark.current
    val glassMode = LocalGlassMode.current
    val reduced = LocalReducedMotion.current
    val haptics = LocalHaptics.current
    val shape = RoundedCornerShape(CCRadius.Full)
    val scope = rememberCoroutineScope()

    val screenWidth = LocalConfiguration.current.screenWidthDp.dp
    val barWidth = minOf(screenWidth - CCGlass.SideMargin * 2, CCGlass.MaxWidth)
    val count = items.size.coerceAtLeast(1)
    val innerWidth = barWidth - CCGlass.Padding * 2
    val slotWidth = innerWidth / count

    val density = LocalDensity.current
    val densityVal = density.density
    val barWidthDpFloat = barWidth.value
    val slotWidthPx = with(density) { slotWidth.toPx() }
    val padPx = with(density) { CCGlass.Padding.toPx() }

    val latestSelected by rememberUpdatedState(selectedIndex)
    val latestOnSelect by rememberUpdatedState(onSelect)

    val refraction = GlassVisuals.drawsGlow(glassMode)
    val animateLens = refraction && !reduced

    var dragPos by remember { mutableStateOf<Float?>(null) }
    var holdLensPos by remember { mutableStateOf<Float?>(null) }
    var pressedSlot by remember { mutableStateOf<Int?>(null) }
    var holdClickLanded by remember { mutableStateOf(false) }
    // glass-lens.tsx:494-505/308：apart 玻璃 leave 时按 bud 弹簧从 1 缩到 0 再移除，
    // 原选中高亮 140ms 反向恢复；期间透镜仍停驻在原按点，不提前跳回选中项。
    var leavingApartPos by remember { mutableStateOf<Float?>(null) }
    var apartLeaving by remember { mutableStateOf(false) }
    val latestForDerived by rememberUpdatedState(
        Triple(selectedIndex, dragPos, holdLensPos),
    )

    val indicatorX by animateFloatAsState(
        targetValue = holdLensPos ?: slotWidthPx * (dragPos ?: selectedIndex.toFloat()),
        animationSpec = when {
            reduced || holdLensPos != null -> snap()
            dragPos != null && animateLens -> spring(
                dampingRatio = GlassLens.DRAG_ZETA,
                stiffness = GlassLens.stiffnessOf(GlassLens.DRAG_OMEGA),
            )
            dragPos != null -> snap()
            animateLens -> spring(
                dampingRatio = GlassLens.SLIDE_ZETA,
                stiffness = GlassLens.stiffnessOf(GlassLens.SLIDE_OMEGA),
            )
            else -> tween(CCMotion.PILL_MS, easing = CubicBezierEasing(0.28f, 1.08f, 0.42f, 1f))
        },
        label = "nav-lens-position",
    )

    val isDragging = dragPos != null
    // derivedStateOf 闭包只创建一次，必须用 rememberUpdatedState 读取最新选中项，不能捕获旧值。
    val latestSlotWidthPx by rememberUpdatedState(slotWidthPx)
    // 「旅途中」= 不在拖动、不在按住，但滑块离目标仍超过槽宽 6%（glass-lens.tsx:300）。
    val traveling by remember {
        derivedStateOf {
            val (sel, drag, hold) = latestForDerived
            val target = latestSlotWidthPx * (drag ?: sel.toFloat())
            drag == null &&
                hold == null &&
                GlassLens.isTraveling(
                    distancePx = kotlin.math.abs(indicatorX - target),
                    slotWidthPx = latestSlotWidthPx,
                )
        }
    }
    val lensOpen = isDragging || pressedSlot == selectedIndex || holdLensPos != null || traveling
    // 透镜开合度：按下/拖动/移动途中张开到 1；松手后按 press 弹簧（omega=16, zeta=0.6）回落。
    val lensSwell by animateFloatAsState(
        targetValue = if (lensOpen) 1f else 0f,
        animationSpec = if (animateLens) {
            spring(
                dampingRatio = GlassLens.PRESS_ZETA,
                stiffness = GlassLens.PRESS_OMEGA * GlassLens.PRESS_OMEGA,
            )
        } else {
            snap()
        },
        label = "nav-lens-swell",
    )
    val swellScale = GlassLens.swell(if (animateLens) lensSwell else 0f)
    val lensScaleX = swellScale.first
    val lensScaleY = swellScale.second
    val leaveBud = remember { Animatable(1f) }
    LaunchedEffect(apartLeaving) {
        if (apartLeaving) {
            leaveBud.snapTo(1f)
            try {
                leaveBud.animateTo(
                    0f,
                    animationSpec = if (animateLens) {
                        spring(
                            dampingRatio = GlassLens.PRESS_ZETA,
                            stiffness = GlassLens.PRESS_OMEGA * GlassLens.PRESS_OMEGA,
                        )
                    } else {
                        snap()
                    },
                )
            } finally {
                leaveBud.snapTo(1f)
                apartLeaving = false
                leavingApartPos = null
            }
        } else {
            leaveBud.snapTo(1f)
        }
    }
    val apartHlAlpha by animateFloatAsState(
        targetValue = if (holdLensPos != null) 0f else 1f,
        animationSpec = if (animateLens) tween(durationMillis = 140) else snap(),
        label = "nav-apart-highlight-alpha",
    )

    val bg = GlassVisuals.tabBarBackground(glassMode, dark)
    val borderColor = GlassVisuals.tabBarBorder(glassMode, dark)
    val dropShadowArgb = (if (dark) Color(0x73000000) else CCGlass.ShadowColor).toArgb()
    val contactShadowArgb = (if (dark) Color(0x26000000) else Color(0x0D181E38)).toArgb()
    val dropPaint = remember { Paint(Paint.ANTI_ALIAS_FLAG) }
    val contactPaint = remember { Paint(Paint.ANTI_ALIAS_FLAG) }
    val activeIndex = dragPos?.let { Math.round(it) } ?: selectedIndex
    val topBarHighlight = if (dark) Color(0x33FFFFFF) else CCGlass.InnerHighlight

    Box(
        modifier = modifier
            .width(barWidth)
            // 纯向下偏移软阴影（对齐 CSS `0 12px 32px rgba(24,30,56,.13)`），避免四周对称阴影把底栏上方 2px 压灰。
            .drawBehind {
                val r = size.height * 0.5f
                val insetX = 2.dp.toPx()
                val dropOffsetY = 8.dp.toPx()
                val contactOffsetY = 1.dp.toPx()
                dropPaint.color = dropShadowArgb
                dropPaint.maskFilter = BlurMaskFilter(14.dp.toPx(), BlurMaskFilter.Blur.NORMAL)
                contactPaint.color = contactShadowArgb
                contactPaint.maskFilter = BlurMaskFilter(2.dp.toPx(), BlurMaskFilter.Blur.NORMAL)
                val canvas = drawContext.canvas.nativeCanvas
                canvas.drawRoundRect(
                    insetX,
                    dropOffsetY,
                    size.width - insetX,
                    size.height + dropOffsetY,
                    r,
                    r,
                    dropPaint,
                )
                canvas.drawRoundRect(
                    insetX,
                    contactOffsetY,
                    size.width - insetX,
                    size.height + contactOffsetY,
                    r,
                    r,
                    contactPaint,
                )
            }
            // 不裁剪外层：选中透镜膨胀（+12% / +35%）允许略微溢出底栏，与参考 glass-lens 一致。
            .ccLiquidBackdrop(
                shape = shape,
                tint = bg,
                blurRadius = CCGlass.BlurRadiusDp,
                cornerRadius = 999.dp,
                dark = dark,
                refraction = refraction,
                saturate = CCGlass.Saturate,
                sourceWindowOrigin = LocalBackdropOrigin.current,
            )
            .border(width = 1.dp, color = borderColor, shape = shape)
            .pointerInput(count, barWidthDpFloat, densityVal, padPx, slotWidthPx, animateLens) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                    val startIndex = latestSelected
                    val pointerSlot = ((down.position.x - padPx) / slotWidthPx)
                        .toInt()
                        .coerceIn(0, count - 1)
                    if (animateLens) pressedSlot = pointerSlot
                    val holdJob = if (animateLens && pointerSlot != startIndex) {
                        // HOLD=100ms：按在另一项上未移动时，透镜在按点张开（glass-lens.tsx:480-498）。
                        scope.launch {
                            delay(GlassLens.HOLD_MS)
                            if (pressedSlot == pointerSlot && dragPos == null) {
                                apartLeaving = false
                                leavingApartPos = null
                                holdLensPos = pointerSlot * slotWidthPx
                            }
                        }
                    } else null
                    var lastPos: Float? = null
                    var gracePending = false
                    try {
                        while (true) {
                            val event = awaitPointerEvent(PointerEventPass.Initial)
                            val change = event.changes.firstOrNull { it.id == down.id } ?: break
                            if (change.isConsumed || event.changes.count { it.pressed } > 1) break
                            val delta = (change.position - down.position) / densityVal
                            if (!change.pressed) {
                                lastPos?.let { pos ->
                                    change.consume()
                                    holdLensPos = null
                                    val target = GlassVisuals.dragTargetIndex(pos, startIndex, delta.x, count)
                                    if (target != startIndex) {
                                        haptics.light()
                                        latestOnSelect(target)
                                    }
                                }
                                // glass-lens.tsx:499-506：松手后 80ms GRACE 内若没有 click 触发选中，
                                // apart 玻璃留驻 80ms 让浏览器 click 落地，再 leave 收回原位。
                                if (lastPos == null && holdLensPos != null) gracePending = true
                                break
                            }
                            // 按住另项后横向移动 ≥4px 立即在该项张开 apart 玻璃（glass-lens.tsx:507-518）。
                            if (holdLensPos == null && pointerSlot != startIndex && kotlin.math.abs(delta.x) >= 4f) {
                                holdJob?.cancel()
                                apartLeaving = false
                                leavingApartPos = null
                                holdLensPos = pointerSlot * slotWidthPx
                            }
                            if (lastPos == null && !GlassVisuals.dragStarted(delta.x, delta.y)) continue
                            holdJob?.cancel()
                            holdLensPos = null
                            change.consume()
                            lastPos = GlassVisuals.dragPosition(
                                pointerX = change.position.x / densityVal,
                                barLeft = 0f,
                                barWidth = barWidthDpFloat,
                                count = count,
                            )
                            dragPos = lastPos
                        }
                    } finally {
                        holdJob?.cancel()
                        dragPos = null
                        pressedSlot = null
                        if (gracePending) {
                            scope.launch {
                                delay(GlassLens.GRACE_MS)
                                if (dragPos == null && pressedSlot == null) {
                                    holdLensPos?.let { leavingApartPos = it }
                                    holdLensPos = null
                                    if (leavingApartPos != null) apartLeaving = true
                                }
                            }
                        } else {
                            holdLensPos?.let { leavingApartPos = it }
                            holdLensPos = null
                            if (leavingApartPos != null) apartLeaving = true
                        }
                    }
                }
            }
            .padding(CCGlass.Padding),
    ) {
        // ---- 选中透镜（在按钮下层）----
        val indicatorBrush = when {
            !GlassVisuals.tabIndicatorIsGradient(glassMode) ->
                SolidColor(if (dark) CCDarkColor.TabPillTop else Color(0xFFF8F9FE))
            dark -> Brush.verticalGradient(
                listOf(CCDarkColor.TabPillTop, CCDarkColor.TabPillBottom),
            )
            else -> Brush.verticalGradient(
                listOf(CCColor.TabPillTop, CCColor.TabPillBottom),
            )
        }
        val pillShadowColor = if (dark) Color(0x5C000000) else Color(0x1F4F46E5)

        // apart 张开期间保留原选中高亮并淡出；独立图层使透镜本体离开时不带走它（glass-lens.tsx:494-505）。
        if (holdLensPos != null && !reduced) {
            Box(
                modifier = Modifier
                    .graphicsLayer {
                        translationX = slotWidthPx * selectedIndex
                        alpha = apartHlAlpha
                    }
                    .width(slotWidth)
                    .height(CCGlass.ButtonHeight)
                    .clip(shape)
                    .background(indicatorBrush)
                    .border(
                        width = 1.dp,
                        color = if (dark) CCDarkColor.TabPillBorder else CCColor.TabPillBorder,
                        shape = shape,
                    ),
            )
        }

        Box(
            modifier = Modifier
                .graphicsLayer {
                    translationX = holdLensPos ?: leavingApartPos ?: indicatorX
                    val bud = if (leavingApartPos != null) leaveBud.value else 1f
                    scaleX = lensScaleX * bud
                    scaleY = lensScaleY * bud
                }
                .width(slotWidth)
                .height(CCGlass.ButtonHeight)
                .shadow(
                    elevation = 4.dp,
                    shape = shape,
                    ambientColor = pillShadowColor,
                    spotColor = pillShadowColor,
                )
                .clip(shape)
                .ccGlassLensLandingLight(
                    traveling = traveling,
                    enabled = animateLens,
                    canLand = pressedSlot == null && !isDragging && holdLensPos == null,
                    aspect = slotWidth.value / CCGlass.ButtonHeight.value,
                )
                .background(indicatorBrush)
                .border(
                    width = 1.dp,
                    color = if (dark) CCDarkColor.TabPillBorder else CCColor.TabPillBorder,
                    shape = shape,
                )
                .drawWithContent {
                    drawContent()
                    if (GlassVisuals.drawsInnerHighlight(glassMode)) {
                        val inset = 1.dp.toPx()
                        val stroke = if (dark) 1.dp.toPx() else 1.5.dp.toPx()
                        val topLight = if (dark) Color(0x42FFFFFF) else Color(0xFAFFFFFF)
                        val bottomShade = if (dark) Color(0x38000000) else Color(0x0F4F46E5)
                        drawLine(
                            brush = Brush.horizontalGradient(0f to Color.Transparent, 0.2f to topLight, 0.8f to topLight, 1f to Color.Transparent),
                            start = Offset(inset, stroke * 0.5f),
                            end = Offset(size.width - inset, stroke * 0.5f),
                            strokeWidth = stroke,
                        )
                        drawLine(
                            brush = Brush.horizontalGradient(0f to Color.Transparent, 0.2f to bottomShade, 0.8f to bottomShade, 1f to Color.Transparent),
                            start = Offset(inset, size.height - stroke * 0.5f),
                            end = Offset(size.width - inset, size.height - stroke * 0.5f),
                            strokeWidth = stroke,
                        )
                    }
                },
        )

        // ---- 顶部内高光与底栏下缘微暗边（仅折射档）----
        if (GlassVisuals.drawsInnerHighlight(glassMode)) {
            Box(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .fillMaxWidth()
                    .padding(horizontal = 22.dp)
                    .height(1.5.dp)
                    .background(
                        Brush.horizontalGradient(
                            listOf(Color.Transparent, topBarHighlight, Color.Transparent),
                        ),
                    ),
            )
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            items.forEachIndexed { index, item ->
                TabBarItem(
                    item = item,
                    selected = index == activeIndex,
                    traveling = traveling && index == activeIndex,
                    dark = dark,
                    animateIcon = dragPos == null && !reduced,
                    onClick = {
                        holdLensPos = null
                        leavingApartPos = null
                        apartLeaving = false
                        if (index != latestSelected) haptics.light()
                        onSelect(index)
                    },
                    modifier = Modifier.width(slotWidth),
                )
            }
        }
    }
}

data class TabItem(
    val label: String,
    val icon: ImageVector,
)

@Composable
private fun TabBarItem(
    item: TabItem,
    selected: Boolean,
    dark: Boolean,
    animateIcon: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    traveling: Boolean = false,
) {
    val reduced = LocalReducedMotion.current
    val density = LocalDensity.current
    // glass-tabs.tsx:73-77：selected 的 active 文字在 data-glass-traveling 时改 neutral-500 /
    // dark:neutral-400，透镜停稳后恢复白/深色；未选中项颜色保持 neutral-500/400。
    val targetTint = when {
        selected && traveling && dark -> Color(0xFF9CA3AF)
        selected && traveling -> Color(0xFF6B7280)
        selected && dark -> Color(0xFFF5F6FB)
        selected -> CCColor.TabActive
        dark -> Color(0xFF8C92A4)
        else -> CCColor.TabInactive
    }
    val tint by animateColorAsState(
        targetValue = targetTint,
        animationSpec = tween(durationMillis = CCMotion.duration(220, reduced)),
        label = "nav-tint",
    )
    val interaction = remember { MutableInteractionSource() }

    // `.mobile-nav button.active .navicon { transform: translate3d(0,-1px,0) scale(1.04) }`
    val iconScale by animateFloatAsState(
        targetValue = if (selected) 1.04f else 1f,
        animationSpec = if (animateIcon) {
            tween(durationMillis = 260, easing = CCMotion.SpringEasing)
        } else {
            snap()
        },
        label = "navicon-scale",
    )
    val shiftPx = with(density) { (-1).dp.toPx() }
    val iconShift by animateFloatAsState(
        targetValue = if (selected) shiftPx else 0f,
        animationSpec = if (animateIcon) {
            tween(durationMillis = 260, easing = CCMotion.SpringEasing)
        } else {
            snap()
        },
        label = "navicon-shift",
    )

    Column(
        modifier = modifier
            .height(CCGlass.ButtonHeight)
            .pressScale(
                interaction = interaction,
                animate = !reduced,
                targetScale = CCMotion.CONTROL_PRESS_SCALE,
                durationMs = 180,
                easing = CCMotion.SpringEasing,
            )
            .clip(RoundedCornerShape(CCRadius.Full))
            .clickable(interactionSource = interaction, indication = null, onClick = onClick),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Box(
            modifier = Modifier
                .size(CCGlass.IconBoxWidth, CCGlass.IconBoxHeight)
                .graphicsLayer {
                    scaleX = iconScale
                    scaleY = iconScale
                    translationY = iconShift
                },
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = item.icon,
                contentDescription = item.label,
                tint = tint,
                modifier = Modifier.size(21.dp),
            )
        }
        Text(
            text = item.label,
            color = tint,
            fontSize = 10.5.sp,
            fontWeight = if (selected) FontWeight(650) else FontWeight.Medium,
            modifier = Modifier.padding(top = 2.dp),
        )
    }
}