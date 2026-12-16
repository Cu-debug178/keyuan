package cn.edu.haust.campusassistant.core.design.component

import android.os.SystemClock
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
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
    var pressStartedAt by remember { mutableLongStateOf(0L) }
    val glow = remember { Animatable(0f) }

    LaunchedEffect(pressed, enabled, reduced) {
        if (!enabled || reduced) {
            glow.snapTo(0f)
            pressStartedAt = 0L
            return@LaunchedEffect
        }
        if (pressed) {
            if (pressStartedAt == 0L) pressStartedAt = SystemClock.uptimeMillis()
            glow.animateTo(1f, tween(105))
        } else {
            if (pressStartedAt != 0L) {
                val held = SystemClock.uptimeMillis() - pressStartedAt
                val remain = (200L - held).coerceAtLeast(0L)
                if (remain > 0L) delay(remain)
                pressStartedAt = 0L
            }
            glow.animateTo(0f, tween(420))
        }
    }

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
                        pressPoint = change.position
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
