package cn.edu.haust.campusassistant.core.design.component

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.EaseInOut
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import cn.edu.haust.campusassistant.core.design.theme.LocalHaptics
import cn.edu.haust.campusassistant.core.design.theme.LocalIsDark
import cn.edu.haust.campusassistant.core.design.theme.LocalReducedMotion
import cn.edu.haust.campusassistant.core.design.token.CCColor
import cn.edu.haust.campusassistant.core.design.token.CCDarkColor
import cn.edu.haust.campusassistant.core.design.token.CCRadius
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * 全站统一阻尼下拉刷新容器 —— 1:1 移植参考端 `PullToRefresh.tsx` + `app.css:1169-1212`。
 *
 * - 阈值 `56.dp`，最大拉动 `104.dp`，按 dp 换算阻尼公式 `min(104, (rawDp * 0.52) / (1 + rawDp / 340))`
 * - 越过阈值触感 `light`，刷新完成触感 `success`
 * - 顶部悬浮 `148×36dp` 指示胶囊（箭头 180° 旋转，就绪高亮 `--brand`，刷新中旋转加载环）
 * - 回弹动画 `260ms cubic-bezier(.22, .8, .24, 1)`，零 height/padding 变动
 */
@Composable
fun CCPullToRefresh(
    refreshing: Boolean,
    onRefresh: () -> Unit,
    modifier: Modifier = Modifier,
    disabled: Boolean = false,
    topIndicatorOffset: Dp = 10.dp,
    content: @Composable BoxScope.() -> Unit,
) {
    val dark = LocalIsDark.current
    val reduced = LocalReducedMotion.current
    val haptics = LocalHaptics.current
    val density = LocalDensity.current
    val scope = rememberCoroutineScope()

    val thresholdPx = with(density) { 56.dp.toPx() }
    val maxPullPx = with(density) { 104.dp.toPx() }
    val holdPullPx = with(density) { 48.dp.toPx() }
    val minShowPx = with(density) { 6.dp.toPx() }
    val pillOffsetOffsetPx = with(density) { 44.dp.toPx() }
    val densityVal = density.density.coerceAtLeast(1f)

    val pullPx = remember { Animatable(0f) }
    var rawAccumulatedPx by remember { mutableStateOf(0f) }
    var crossed by remember { mutableStateOf(false) }
    var isHoldingRefresh by remember { mutableStateOf(false) }

    val latestRefreshing by rememberUpdatedState(refreshing)
    val latestDisabled by rememberUpdatedState(disabled)
    val latestOnRefresh by rememberUpdatedState(onRefresh)

    val reboundEasing = androidx.compose.animation.core.CubicBezierEasing(0.22f, 0.8f, 0.24f, 1f)

    LaunchedEffect(refreshing, isHoldingRefresh) {
        if (!refreshing && isHoldingRefresh) {
            delay(260)
            if (!latestRefreshing) {
                haptics.success()
                isHoldingRefresh = false
                pullPx.animateTo(
                    targetValue = 0f,
                    animationSpec = tween(if (reduced) 0 else 260, easing = reboundEasing),
                )
            }
        }
    }

    fun dampPullPx(rawPx: Float): Float {
        if (rawPx <= 0f) return 0f
        val rawDp = rawPx / densityVal
        val dampedDp = minOf(104f, (rawDp * 0.52f) / (1f + rawDp / 340f))
        return dampedDp * densityVal
    }

    val nestedConnection = remember(thresholdPx, maxPullPx, holdPullPx, densityVal) {
        object : NestedScrollConnection {
            override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                if (latestDisabled || isHoldingRefresh || source != NestedScrollSource.UserInput) {
                    return Offset.Zero
                }
                if (rawAccumulatedPx > 0f && available.y < 0f) {
                    val prev = pullPx.value
                    rawAccumulatedPx = (rawAccumulatedPx + available.y).coerceAtLeast(0f)
                    val next = dampPullPx(rawAccumulatedPx).coerceIn(0f, maxPullPx)
                    val ready = next >= thresholdPx
                    if (ready && !crossed) {
                        crossed = true
                        haptics.light()
                    } else if (!ready && crossed) {
                        crossed = false
                    }
                    scope.launch { pullPx.snapTo(next) }
                    val consumedY = (next - prev).coerceAtMost(0f)
                    return Offset(0f, available.y.coerceAtLeast(consumedY))
                }
                return Offset.Zero
            }

            override fun onPostScroll(
                consumed: Offset,
                available: Offset,
                source: NestedScrollSource,
            ): Offset {
                if (latestDisabled || isHoldingRefresh || source != NestedScrollSource.UserInput) {
                    return Offset.Zero
                }
                if (available.y > 0f) {
                    rawAccumulatedPx += available.y
                    val next = dampPullPx(rawAccumulatedPx).coerceIn(0f, maxPullPx)
                    val ready = next >= thresholdPx
                    if (ready && !crossed) {
                        crossed = true
                        haptics.light()
                    } else if (!ready && crossed) {
                        crossed = false
                    }
                    scope.launch { pullPx.snapTo(next) }
                    return Offset(0f, available.y)
                }
                return Offset.Zero
            }

            override suspend fun onPreFling(available: Velocity): Velocity {
                if (rawAccumulatedPx <= 0f) return Velocity.Zero
                val triggered = pullPx.value >= thresholdPx && !latestDisabled && !isHoldingRefresh
                rawAccumulatedPx = 0f
                crossed = false
                if (triggered) {
                    isHoldingRefresh = true
                    pullPx.animateTo(
                        targetValue = holdPullPx,
                        animationSpec = tween(if (reduced) 0 else 260, easing = reboundEasing),
                    )
                    latestOnRefresh()
                    // 若调用方刷新瞬间完成（refreshing 未变 true），延迟回弹兜底
                    delay(750)
                    if (!latestRefreshing && isHoldingRefresh) {
                        haptics.success()
                        isHoldingRefresh = false
                        pullPx.animateTo(
                            targetValue = 0f,
                            animationSpec = tween(if (reduced) 0 else 260, easing = reboundEasing),
                        )
                    }
                } else if (!isHoldingRefresh) {
                    pullPx.animateTo(
                        targetValue = 0f,
                        animationSpec = tween(if (reduced) 0 else 260, easing = reboundEasing),
                    )
                }
                return if (triggered) available else Velocity.Zero
            }
        }
    }

    val currentPull = pullPx.value
    val ready = currentPull >= thresholdPx
    val activeSpin = isHoldingRefresh || (refreshing && currentPull > minShowPx)
    val indicatorAlpha by animateFloatAsState(
        targetValue = if (currentPull > minShowPx || activeSpin) 1f else 0f,
        animationSpec = tween(if (reduced) 0 else 180),
        label = "ptr-alpha",
    )
    val arrowRotation by animateFloatAsState(
        targetValue = if (ready) 180f else 0f,
        animationSpec = tween(if (reduced) 0 else 180),
        label = "ptr-arrow",
    )
    val brand = if (dark) CCDarkColor.Iris else CCColor.Iris
    val cardBg = if (dark) CCDarkColor.Card else CCColor.Card
    val muted = if (dark) CCDarkColor.Grey else CCColor.Grey
    val lineColor = if (dark) CCDarkColor.Hairline else CCColor.Hairline
    val shadowColor = if (dark) Color(0x66000000) else Color(0x21181E38)
    val label = when {
        activeSpin -> "正在刷新…"
        ready -> "松开立即刷新"
        else -> "下拉刷新"
    }

    val spinAngle = if (activeSpin && !reduced) {
        val transition = rememberInfiniteTransition(label = "ptr-spin")
        val a by transition.animateFloat(
            initialValue = 0f,
            targetValue = 360f,
            animationSpec = infiniteRepeatable(tween(750, easing = LinearEasing)),
            label = "ptr-angle",
        )
        a
    } else {
        0f
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .nestedScroll(nestedConnection),
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    translationY = currentPull
                },
            content = content,
        )

        if (indicatorAlpha > 0.01f) {
            val pillShape = RoundedCornerShape(CCRadius.Full)
            Row(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .statusBarsPadding()
                    .padding(top = topIndicatorOffset)
                    .graphicsLayer {
                        alpha = indicatorAlpha
                        translationY = (currentPull - pillOffsetOffsetPx).coerceAtLeast(0f)
                    }
                    .width(148.dp)
                    .height(36.dp)
                    .shadow(
                        elevation = 8.dp,
                        shape = pillShape,
                        ambientColor = shadowColor,
                        spotColor = shadowColor,
                    )
                    .clip(pillShape)
                    .background(cardBg)
                    .border(1.dp, lineColor, pillShape)
                    .padding(horizontal = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(7.dp, Alignment.CenterHorizontally),
            ) {
                Box(
                    modifier = Modifier.size(16.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    if (activeSpin) {
                        Canvas(
                            modifier = Modifier
                                .size(14.dp)
                                .graphicsLayer { rotationZ = spinAngle },
                        ) {
                            val stroke = 2.dp.toPx()
                            drawCircle(
                                color = lineColor,
                                style = Stroke(width = stroke),
                            )
                            drawArc(
                                color = brand,
                                startAngle = -90f,
                                sweepAngle = 90f,
                                useCenter = false,
                                style = Stroke(width = stroke, cap = StrokeCap.Round),
                            )
                        }
                    } else {
                        Text(
                            text = "↓",
                            color = if (ready) brand else muted,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.graphicsLayer { rotationZ = arrowRotation },
                        )
                    }
                }
                Text(
                    text = label,
                    color = if (ready || activeSpin) brand else muted,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                )
            }
        }
    }
}

/**
 * 全站统一水平线性扫光骨架方块 —— 1300ms EaseInOut 无限扫光，尊重无障碍减弱动效。
 */
@Composable
fun CCShimmerBox(
    modifier: Modifier = Modifier,
    shape: Shape = RoundedCornerShape(8.dp),
) {
    val dark = LocalIsDark.current
    val reduced = LocalReducedMotion.current
    val base = if (dark) Color(0xFF252432) else Color(0xFFE7E9F0)
    val highlight = if (dark) Color(0xFF333246) else Color(0xFFF5F6FA)

    if (reduced) {
        Box(
            modifier = modifier
                .clip(shape)
                .background(base),
        )
        return
    }

    val transition = rememberInfiniteTransition(label = "cc-shimmer")
    val progress by transition.animateFloat(
        initialValue = -0.5f,
        targetValue = 1.5f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1300, easing = EaseInOut),
        ),
        label = "cc-shimmer-x",
    )

    Canvas(
        modifier = modifier.clip(shape),
    ) {
        val w = size.width.coerceAtLeast(1f)
        val band = w * 0.65f
        val startX = (progress - 0.5f) * w
        drawRect(
            brush = Brush.linearGradient(
                colors = listOf(base, highlight, base),
                start = Offset(startX, 0f),
                end = Offset(startX + band, size.height * 0.25f),
            ),
        )
    }
}
