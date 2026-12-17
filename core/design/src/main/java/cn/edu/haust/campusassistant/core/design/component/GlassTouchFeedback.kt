package cn.edu.haust.campusassistant.core.design.component

import android.os.SystemClock
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import cn.edu.haust.campusassistant.core.design.theme.GlassMode
import cn.edu.haust.campusassistant.core.design.theme.LocalGlassMode
import cn.edu.haust.campusassistant.core.design.theme.LocalReducedMotion
import kotlinx.coroutines.delay

/**
 * 通用液态玻璃触点反馈 —— 给非 [CCGlassButton] 的悬浮玻璃控件（首页地图胶囊、工具圆钮、底栏等）
 * 统一接入「圆边反光 + 触点/按压亮斑」。
 *
 * 四态对齐参考端 `engine.ts` LIGHT / GLOW：
 * - 静止：只画 `ccGlassLighting` 的静止内阴影与圆边反光；
 * - 按下：105ms 亮起，触点处出现白色亮斑（半径 36–180px，按控件尺寸缩放）；
 * - 按住：亮斑保持在落点，至少持续 200ms；
 * - 松手：420ms 平滑淡出。
 *
 * 本修饰符**不消费**指针事件（只在 Initial 阶段旁观），因此不会影响外层 `clickable` / `clickablePressable`；
 * `lite` 模式不挂任何绘制与监听；`reducedMotion` 仅保留静止材质。
 */
@Composable
fun Modifier.ccGlassTouchFeedback(
    shape: Shape,
    dark: Boolean,
    strength: Float = 1f,
    enabled: Boolean = true,
): Modifier = composed {
    val glassMode = LocalGlassMode.current
    val reduced = LocalReducedMotion.current
    val refraction = glassMode == GlassMode.REFRACTION
    if (!refraction) return@composed this

    var pressPoint by remember { mutableStateOf(Offset.Unspecified) }
    var pressed by remember { mutableStateOf(false) }
    val glow = rememberGlassPressGlow(pressed, enabled && !reduced)

    val feedbackModifier = if (!enabled || reduced) {
        Modifier
    } else {
        Modifier.pointerInput(enabled) {
            awaitEachGesture {
                val down = awaitFirstDown(requireUnconsumed = false)
                pressPoint = down.position
                pressed = true
                try {
                    while (true) {
                        val event = awaitPointerEvent(PointerEventPass.Initial)
                        val change = event.changes.firstOrNull { it.id == down.id } ?: break
                        if (!change.pressed) break
                    }
                } finally {
                    pressed = false
                }
            }
        }
    }

    this
        .then(feedbackModifier)
        .ccGlassLighting(
            shape = shape,
            dark = dark,
            strength = strength,
            pressPosition = { pressPoint },
            pressAmount = { if (enabled && !reduced) glow.value else 0f },
        )
}

@Composable
internal fun rememberGlassPressGlow(pressed: Boolean, enabled: Boolean): State<Float> {
    val glow = remember { Animatable(0f) }
    var startedAt by remember { mutableLongStateOf(0L) }
    LaunchedEffect(pressed, enabled) {
        if (!enabled) {
            glow.snapTo(0f)
            startedAt = 0L
        } else if (pressed) {
            startedAt = SystemClock.uptimeMillis()
            glow.animateTo(1f, tween(105))
        } else if (startedAt != 0L) {
            // A quick release can interrupt the rise. Finish it before the reference hold elapses.
            val elapsed = SystemClock.uptimeMillis() - startedAt
            val remainingRise = (105L - elapsed).coerceAtLeast(0L)
            if (remainingRise > 0) glow.animateTo(1f, tween(remainingRise.toInt()))
            val remainingHold = (startedAt + 200L - SystemClock.uptimeMillis()).coerceAtLeast(0L)
            if (remainingHold > 0) delay(remainingHold)
            glow.animateTo(0f, tween(420))
            startedAt = 0L
        }
    }
    return glow.asState()
}
