package cn.edu.haust.campusassistant.core.design.component

import androidx.compose.foundation.background
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.addOutline
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import cn.edu.haust.campusassistant.core.capability.GlassEffects
import cn.edu.haust.campusassistant.core.design.theme.LocalBackdropLayer
import cn.edu.haust.campusassistant.core.design.theme.LocalBackdropOrigin
import cn.edu.haust.campusassistant.core.design.theme.LocalInsideBackdropSource
import cn.edu.haust.campusassistant.core.design.theme.LocalReducedMotion
import cn.edu.haust.campusassistant.core.design.token.CCGlass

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
): Modifier {
    val backdropLayer = LocalBackdropLayer.current
    val defaultOrigin = LocalBackdropOrigin.current
    val resolvedOrigin = sourceWindowOrigin ?: defaultOrigin
    val insideSource = LocalInsideBackdropSource.current
    val reduced = LocalReducedMotion.current
    val density = LocalDensity.current

    if (!refraction || insideSource || backdropLayer == null || reduced) {
        return this.background(tint, shape)
    }

    var windowOffset by remember { mutableStateOf(Offset.Zero) }
    var componentSize by remember { mutableStateOf(IntSize.Zero) }
    val blurPx = with(density) { blurRadius.toPx() }
    val cornerPx = with(density) { cornerRadius.toPx() }

    val effect = remember(componentSize.width, componentSize.height, cornerPx, blurPx, dark, saturate) {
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
                    sampledLayer.record {
                        translate(left = -relX, top = -relY) {
                            drawLayer(backdropLayer)
                        }
                    }
                    drawLayer(sampledLayer)
                }
                drawRect(color = tint)
            }
        }
}
