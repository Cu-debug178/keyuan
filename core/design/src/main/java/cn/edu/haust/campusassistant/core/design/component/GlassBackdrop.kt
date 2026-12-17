package cn.edu.haust.campusassistant.core.design.component

import androidx.compose.foundation.background
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.addOutline
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import cn.edu.haust.campusassistant.core.capability.GlassEffects
import cn.edu.haust.campusassistant.core.design.theme.LocalBackdropLayer
import cn.edu.haust.campusassistant.core.design.theme.GlassOptics
import cn.edu.haust.campusassistant.core.design.theme.LocalBackdropOrigin
import cn.edu.haust.campusassistant.core.design.theme.LocalInsideBackdropSource
import cn.edu.haust.campusassistant.core.design.token.CCGlass
import kotlin.math.ceil

/** 从 Shape 解析实际绘制的圆角半径（px）；胶囊/椭圆返回 `-1f` 让着色器取最大圆角。 */
private fun Shape.resolveCornerRadiusPx(size: Size, layoutDirection: LayoutDirection, density: Density): Float =
    when (val outline = createOutline(size, layoutDirection, density)) {
        is Outline.Rounded -> outline.roundRect.topLeftCornerRadius.x
        is Outline.Rectangle -> 0f
        else -> -1f
    }

/**
 * 圆边材质（内阴影 + 圆边反光 + 触点亮斑），可叠加在任意现有背景上。
 * 独立于屏幕采样，因此在地图（MapLibre 原生 View）上方、弹窗、卡片内都可安全使用。
 *
 * - API 33+：AGSL `RuntimeShader`，圆角按传入 [Shape] 的真实圆角计算（不再假设是正圆/全胶囊）；
 * - API < 33：同形状的渐变 + 描边 + 径向亮斑回退；
 * - `pressAmount` 为 0 时只绘制静止态材质；共鸣 `LocalReducedMotion` 由调用方控制。
 */
fun Modifier.ccGlassLighting(
    shape: Shape,
    dark: Boolean,
    strength: Float = 1f,
    pressPosition: () -> Offset = { Offset.Unspecified },
    pressAmount: () -> Float = { 0f },
): Modifier = drawWithCache {
    val cornerPx = shape.resolveCornerRadiusPx(size, layoutDirection, this)
    val light = GlassEffects.createSurfaceLight(
        widthPx = size.width,
        heightPx = size.height,
        density = density,
        dark = dark,
        strength = strength,
        cornerRadiusPx = cornerPx,
    )
    val outline = Path().apply { addOutline(shape.createOutline(size, layoutDirection, this@drawWithCache)) }
    val shade = if (dark) Color.Black else Color(0xFF575C70)
    val finish = Brush.verticalGradient(
        0f to shade.copy(alpha = 0.12f * strength),
        0.45f to shade.copy(alpha = 0.05f * strength),
        1f to Color.Transparent,
    )
    val rim = Brush.verticalGradient(
        listOf(Color.White.copy(alpha = 0.18f * strength), Color.White.copy(alpha = 0.76f * strength)),
    )
    onDrawBehind {
        val spot = pressPosition().takeIf { it != Offset.Unspecified } ?: center
        val amount = pressAmount()
        if (light != null) {
            drawRect(light(spot.x, spot.y, amount))
        } else {
            clipPath(outline) {
                drawPath(outline, finish, style = Stroke(3.dp.toPx()))
                drawPath(outline, rim, style = Stroke(2.dp.toPx()))
                if (amount > 0f) {
                    val opacity = ((if (dark) 0.16f else 0.30f) * amount).coerceIn(0f, 1f)
                    drawRect(
                        Brush.radialGradient(
                            listOf(Color.White.copy(alpha = opacity), Color.White.copy(alpha = 0f)),
                            center = spot,
                            radius = (size.maxDimension * 0.9f).coerceIn(36.dp.toPx(), 180.dp.toPx()),
                        ),
                    )
                }
            }
        }
    }
}

/**
 * 记录根画布内容到 [layer]，并同时绘制到当前节点。
 * 宿主容器必须在子树提供 `LocalInsideBackdropSource provides true`，避免子元素自引用递归。
 */
fun Modifier.ccBackdropSource(
    layer: GraphicsLayer,
    sourceOffsetState: ((Offset) -> Unit)? = null,
): Modifier = this
    .let { mod ->
        if (sourceOffsetState != null) {
            mod.onGloballyPositioned { coords -> sourceOffsetState(coords.positionInWindow()) }
        } else {
            mod
        }
    }
    .drawWithContent {
        layer.record {
            this@drawWithContent.drawContent()
        }
        drawLayer(layer)
    }

/**
 * 实时液态玻璃背景采样修饰符：
 * - 当当前处于 `refraction` 档、`LocalBackdropLayer` 可用且不在同一录制源内部时，
 *   始终挂载测量与绘制节点：把底层画布按组件相对位置裁剪，施加 API 31+ `RenderEffect` 模糊 +
 *   API 33+ AGSL 边缘折射；在尺寸尚未就绪时自然仅绘制 `tint` 避免黑屏。
 * - 当关闭折射或减弱动效或处于同一录制子树内时，直接退回纯 `tint` 背景。
 */
@Composable
fun Modifier.ccLiquidBackdrop(
    shape: Shape,
    tint: Color,
    blurRadius: Dp = CCGlass.BlurRadiusDp,
    cornerRadius: Dp = 999.dp,
    dark: Boolean = false,
    refraction: Boolean = true,
    saturate: Float = CCGlass.Saturate,
    sourceWindowOrigin: Offset? = null,
    dispersion: Float = GlassOptics.Clear.dispersion,
    bendCurve: Float = GlassOptics.Clear.bendCurve,
    magnify: Float = GlassOptics.Clear.magnify,
    refractionScale: Float = GlassOptics.Clear.refraction,
    mirror: Boolean = true,
    frostEdge: Float = 1f,
    frostMix: Float = 1f,
): Modifier {
    val backdropLayer = LocalBackdropLayer.current
    val defaultOrigin = LocalBackdropOrigin.current
    val resolvedOrigin = sourceWindowOrigin ?: defaultOrigin
    val insideSource = LocalInsideBackdropSource.current
    val density = LocalDensity.current

    // upstream engine.ts:13 "prefers-reduced-motion freezes every spring at its target":
    // the static shader still renders. Only the animation layers below consult LocalReducedMotion.
    if (!refraction || insideSource || backdropLayer == null) {
        return this.background(tint, shape)
    }

    var windowOffset by remember { mutableStateOf(Offset.Zero) }
    var componentSize by remember { mutableStateOf(IntSize.Zero) }
    val blurPx = with(density) { blurRadius.toPx() }
    val cornerPx = with(density) { cornerRadius.toPx() }
    // Give the blur real surroundings to read beyond the glass outline.
    // engine.ts 的采样外扩来自 bevel/放大/拉伸；这里按模糊半径与折射量估算（至少 8px）。
    val samplePadding = maxOf(8, ceil((3f * blurPx.coerceIn(0f, 80f) + 4f * refractionScale).coerceAtLeast(0f)).toInt())

    val effect = remember(componentSize, cornerPx, blurPx, dark, saturate, samplePadding, dispersion, bendCurve, magnify, refractionScale, mirror, frostEdge, frostMix) {
        if (componentSize.width <= 1 || componentSize.height <= 1) {
            null
        } else {
            GlassEffects.createLiquidGlassEffect(
                widthPx = componentSize.width.toFloat(),
                heightPx = componentSize.height.toFloat(),
                cornerRadiusPx = cornerPx,
                blurRadiusPx = blurPx,
                dark = dark,
                saturate = saturate,
                samplePaddingPx = samplePadding,
                dispersion = dispersion,
                bendCurve = bendCurve,
                magnify = magnify,
                refractionScale = refractionScale,
                mirror = mirror,
                frostEdge = frostEdge,
                frostMix = frostMix,
            )
        }
    }

    val sampledLayer = rememberGraphicsLayer()

    return this
        .onGloballyPositioned { coords ->
            windowOffset = coords.positionInWindow()
            componentSize = coords.size
        }
        .drawBehind {
            val outline = shape.createOutline(size, layoutDirection, this)
            val clip = Path().apply { addOutline(outline) }

            clipPath(clip) {
                if (effect != null && size.width > 1f && size.height > 1f) {
                    val relX = windowOffset.x - resolvedOrigin.x
                    val relY = windowOffset.y - resolvedOrigin.y
                    sampledLayer.renderEffect = effect
                    val sampleSize = IntSize(
                        componentSize.width + 2 * samplePadding,
                        componentSize.height + 2 * samplePadding,
                    )
                    sampledLayer.record(size = sampleSize) {
                        translate(left = samplePadding - relX, top = samplePadding - relY) {
                            drawLayer(backdropLayer)
                        }
                    }
                    translate(left = -samplePadding.toFloat(), top = -samplePadding.toFloat()) {
                        drawLayer(sampledLayer)
                    }
                }
                drawRect(color = tint)
            }
        }
}
