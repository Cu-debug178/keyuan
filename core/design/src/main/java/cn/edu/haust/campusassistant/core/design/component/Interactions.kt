package cn.edu.haust.campusassistant.core.design.component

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
import androidx.compose.ui.draw.scale
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import cn.edu.haust.campusassistant.core.design.token.CCMotion

/**
 * 无涟漪点击 —— kexiaomiao 的按压反馈是 `transform: scale(.93)` + 背景变化，
 * 不是 Material 的墨水涟漪。全局替换掉 ripple 才能得到同一观感。
 *
 * `app.css` 实测：
 *   `.iconbtn:active { background: var(--ik-chip); transform: scale(.93) }`
 *   `.mobile-nav button:active { transform: scale(.93) }`
 *   `@media (prefers-reduced-motion: reduce) { button:active { transform: none } }`
 */
fun Modifier.clickableNoRipple(
    enabled: Boolean = true,
    role: Role? = Role.Button,
    onClick: () -> Unit,
): Modifier = composed {
    val interaction = remember { MutableInteractionSource() }
    clickable(
        enabled = enabled,
        interactionSource = interaction,
        indication = null,
        role = role,
        onClick = onClick,
    )
}

/**
 * 按压缩放 —— 按下时缩到 [CCMotion.TAP_SCALE]（0.97，契约 §3.6）。
 *
 * 注意：kexiaomiao 的按钮是 .93，卡片是 .97。这里取契约的 .97 作为默认，
 * 底栏按钮单独传 .93（见 [pressScale] 调用点）。
 *
 * ## 减少动态效果
 * 调用方应先问 capability（`DeviceCapabilityManager.reducedMotion()`），
 * 传 [animate] = false 即可完全关闭缩放。契约 §8.6 要求尊重系统设置。
 */
fun Modifier.pressScale(
    interaction: MutableInteractionSource,
    animate: Boolean = true,
    targetScale: Float = CCMotion.TAP_SCALE,
): Modifier = composed {
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed && animate) targetScale else 1f,
        animationSpec = tween(durationMillis = CCMotion.FAST_MS),
        label = "press-scale",
    )
    scale(scale)
}

/**
 * 带按压反馈的可点击修饰符 —— 把 [clickableNoRipple] 与 [pressScale] 合起来，
 * 返回的 Modifier 已经挂了同一个 InteractionSource，避免两处各建一个导致反馈失灵。
 */
@Composable
fun Modifier.clickablePressable(
    enabled: Boolean = true,
    animatePress: Boolean = true,
    targetScale: Float = CCMotion.TAP_SCALE,
    role: Role? = Role.Button,
    onClick: () -> Unit,
): Modifier {
    val interaction = remember { MutableInteractionSource() }
    return this
        .pressScale(interaction = interaction, animate = animatePress, targetScale = targetScale)
        .clickable(
            enabled = enabled,
            interactionSource = interaction,
            indication = null,
            role = role,
            onClick = onClick,
        )
}

/**
 * 最小触摸目标 —— Material 建议 48dp。
 *
 * kexiaomiao 的 `.iconbtn` 是 38px、底栏按钮 48px。38px 低于 48dp 建议值，
 * 那是 CSS 原型的视觉尺寸。Android 必须满足无障碍触摸目标，所以
 * 「视觉 38dp、触摸 48dp」的按钮用这个修饰符扩热区（视觉不变，命中区变大）。
 */
fun Modifier.minimumTouchTarget(minSize: Dp = 48.dp): Modifier =
    this.sizeIn(minWidth = minSize, minHeight = minSize)
