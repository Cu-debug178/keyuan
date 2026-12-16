package cn.edu.haust.campusassistant.core.design.component

import androidx.compose.animation.core.Easing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import cn.edu.haust.campusassistant.core.design.theme.LocalReducedMotion
import cn.edu.haust.campusassistant.core.design.token.CCMotion

/**
 * 无涟漪点击 —— kexiaomiao 的按压反馈是 `transform: scale(.93)` + 背景变化，
 * 不是 Material 的墨水涟漪。全局替换掉 ripple 才能得到同一观感。
 *
 * 可传入共享的 [interactionSource]，避免与 [pressScale] 各自新建导致按压缩放不触发。
 */
fun Modifier.clickableNoRipple(
    enabled: Boolean = true,
    role: Role? = Role.Button,
    interactionSource: MutableInteractionSource? = null,
    onClick: () -> Unit,
): Modifier = composed {
    val interaction = interactionSource ?: remember { MutableInteractionSource() }
    clickable(
        enabled = enabled,
        interactionSource = interaction,
        indication = null,
        role = role,
        onClick = onClick,
    )
}

/**
 * 按压缩放 —— 使用 `tokens.css` `--press: cubic-bezier(0.2, 0.9, 0.3, 1)`，
 * 自动读取 [LocalReducedMotion] 遵守无障碍减弱动效设置（契约 §8.6）。
 */
fun Modifier.pressScale(
    interaction: MutableInteractionSource,
    animate: Boolean = true,
    targetScale: Float = CCMotion.TAP_SCALE,
    durationMs: Int = CCMotion.FAST_MS,
    easing: Easing = CCMotion.PressEasing,
): Modifier = composed {
    val reduced = LocalReducedMotion.current
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed && animate && !reduced) targetScale else 1f,
        animationSpec = tween(
            durationMillis = if (reduced) 0 else durationMs,
            easing = easing,
        ),
        label = "press-scale",
    )
    graphicsLayer {
        scaleX = scale
        scaleY = scale
    }
}

/**
 * 带按压反馈的可点击修饰符 —— 把 [clickableNoRipple] 与 [pressScale] 合起来，
 * 共享同一个 [MutableInteractionSource]，避免两处各建一个导致反馈失灵。
 */
@Composable
fun Modifier.clickablePressable(
    enabled: Boolean = true,
    animatePress: Boolean = true,
    targetScale: Float = CCMotion.TAP_SCALE,
    durationMs: Int = CCMotion.FAST_MS,
    easing: Easing = CCMotion.PressEasing,
    role: Role? = Role.Button,
    interactionSource: MutableInteractionSource? = null,
    onClick: () -> Unit,
): Modifier {
    val interaction = interactionSource ?: remember { MutableInteractionSource() }
    return this
        .pressScale(
            interaction = interaction,
            animate = animatePress,
            targetScale = targetScale,
            durationMs = durationMs,
            easing = easing,
        )
        .clickable(
            enabled = enabled,
            interactionSource = interaction,
            indication = null,
            role = role,
            onClick = onClick,
        )
}

/**
 * 最小触摸目标 —— Material 建议 48dp / DESIGN.md §8 建议 44dp。
 */
fun Modifier.minimumTouchTarget(minSize: Dp = 48.dp): Modifier =
    this.sizeIn(minWidth = minSize, minHeight = minSize)
