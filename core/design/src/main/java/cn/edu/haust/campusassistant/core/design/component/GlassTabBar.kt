package cn.edu.haust.campusassistant.core.design.component

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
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
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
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
import kotlin.math.abs

/**
 * 玻璃胶囊底栏 —— 1:1 移植 kexiaomiao 的 `.mobile-nav`（`app.css:1233-1350`）。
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

    val screenWidth = LocalConfiguration.current.screenWidthDp.dp
    val barWidth = minOf(screenWidth - CCGlass.SideMargin * 2, CCGlass.MaxWidth)
    val count = items.size.coerceAtLeast(1)
    val innerWidth = barWidth - CCGlass.Padding * 2
    val slotWidth = innerWidth / count

    val density = LocalDensity.current
    val densityVal = density.density.coerceAtLeast(1f)
    val barWidthDpFloat = barWidth.value
    val slotWidthPx = with(density) { slotWidth.toPx() }

    val latestSelected by rememberUpdatedState(selectedIndex)
    val latestOnSelect by rememberUpdatedState(onSelect)

    var dragPos by remember { mutableStateOf<Float?>(null) }
    var dragStartIndex by remember { mutableIntStateOf(selectedIndex) }
    var lastPos by remember { mutableFloatStateOf(selectedIndex.toFloat()) }
    var dxTotalPx by remember { mutableFloatStateOf(0f) }
    var dyTotalPx by remember { mutableFloatStateOf(0f) }
    var moved by remember { mutableStateOf(false) }

    val targetOffsetPx = slotWidthPx * (dragPos ?: selectedIndex.toFloat())
    val indicatorX = remember { Animatable(targetOffsetPx) }
    var offsetInitialized by remember { mutableStateOf(false) }

    LaunchedEffect(targetOffsetPx, dragPos != null, reduced) {
        if (!offsetInitialized || dragPos != null || reduced) {
            indicatorX.snapTo(targetOffsetPx)
            offsetInitialized = true
        } else {
            indicatorX.animateTo(
                targetValue = targetOffsetPx,
                animationSpec = spring(
                    dampingRatio = 0.78f,
                    stiffness = Spring.StiffnessMediumLow,
                ),
            )
        }
    }

    val isDragging = dragPos != null
    val stretchX by animateFloatAsState(
        targetValue = if (isDragging && !reduced) 1.06f else 1f,
        animationSpec = tween(CCMotion.duration(160, reduced)),
        label = "pill-stretch-x",
    )
    val stretchY by animateFloatAsState(
        targetValue = if (isDragging && !reduced) 0.95f else 1f,
        animationSpec = tween(CCMotion.duration(160, reduced)),
        label = "pill-stretch-y",
    )

    val bg = GlassVisuals.tabBarBackground(glassMode, dark)
    val borderColor = GlassVisuals.tabBarBorder(glassMode, dark)
    val shadowColor = if (dark) CCDarkColor.BackdropNavShadow else CCGlass.ShadowColor
    val refraction = GlassVisuals.drawsGlow(glassMode)
    val activeIndex = dragPos?.let { Math.round(it) } ?: selectedIndex
    val topBarHighlight = if (dark) Color(0x33FFFFFF) else CCGlass.InnerHighlight

    Box(
        modifier = modifier
            .width(barWidth)
            .shadow(
                elevation = CCGlass.ShadowElevation,
                shape = shape,
                ambientColor = shadowColor,
                spotColor = shadowColor,
            )
            .clip(shape)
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
            .pointerInput(count, barWidthDpFloat) {
                detectHorizontalDragGestures(
                    onDragStart = {
                        dragStartIndex = latestSelected
                        lastPos = latestSelected.toFloat()
                        dxTotalPx = 0f
                        dyTotalPx = 0f
                        moved = false
                        dragPos = null
                    },
                    onHorizontalDrag = { change, dragAmountPx ->
                        dxTotalPx += dragAmountPx
                        dyTotalPx += abs(change.position.y - change.previousPosition.y)
                        val dxDp = dxTotalPx / densityVal
                        val dyDp = dyTotalPx / densityVal
                        if (!moved) {
                            if (!GlassVisuals.dragStarted(dxDp, dyDp)) return@detectHorizontalDragGestures
                            moved = true
                        }
                        change.consume()
                        val pointerDp = change.position.x / densityVal
                        val pos = GlassVisuals.dragPosition(
                            pointerX = pointerDp,
                            barLeft = 0f,
                            barWidth = barWidthDpFloat,
                            count = count,
                        )
                        lastPos = pos
                        dragPos = pos
                    },
                    onDragEnd = {
                        val pos = dragPos
                        if (pos != null && moved) {
                            val target = GlassVisuals.dragTargetIndex(
                                lastPos = lastPos,
                                startIndex = dragStartIndex,
                                dx = dxTotalPx / densityVal,
                                count = count,
                            )
                            if (target != dragStartIndex) {
                                haptics.light()
                                latestOnSelect(target)
                            }
                        }
                        dragPos = null
                        moved = false
                    },
                    onDragCancel = {
                        dragPos = null
                        moved = false
                    },
                )
            }
            .padding(CCGlass.Padding),
    ) {
        // ---- 选中滑块（在按钮下层）----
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

        if (refraction) {
            Box(
                modifier = Modifier
                    .graphicsLayer {
                        translationX = indicatorX.value
                        scaleX = stretchX
                        scaleY = stretchY
                    }
                    .width(slotWidth)
                    .height(CCGlass.ButtonHeight)
                    .blur(8.dp)
                    .clip(shape)
                    .background(indicatorBrush),
            )
        }

        Box(
            modifier = Modifier
                .graphicsLayer {
                    translationX = indicatorX.value
                    scaleX = stretchX
                    scaleY = stretchY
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
                .background(indicatorBrush)
                .border(
                    width = 1.dp,
                    color = if (dark) CCDarkColor.TabPillBorder else CCColor.TabPillBorder,
                    shape = shape,
                )
                .drawWithContent {
                    drawContent()
                    if (GlassVisuals.drawsInnerHighlight(glassMode)) {
                        val inset = 12.dp.toPx().coerceAtMost(size.width * 0.3f)
                        val stroke = 1.2.dp.toPx()
                        drawLine(
                            color = if (dark) Color(0x42FFFFFF) else Color(0xFAFFFFFF),
                            start = Offset(inset, stroke * 0.5f),
                            end = Offset(size.width - inset, stroke * 0.5f),
                            strokeWidth = stroke,
                        )
                        drawLine(
                            color = if (dark) Color(0x38000000) else Color(0x0F4F46E5),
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
                    dark = dark,
                    animateIcon = dragPos == null && !reduced,
                    onClick = {
                        haptics.light()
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
) {
    val reduced = LocalReducedMotion.current
    val density = LocalDensity.current
    val targetTint = when {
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
