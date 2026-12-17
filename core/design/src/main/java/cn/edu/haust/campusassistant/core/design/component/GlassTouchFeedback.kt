package cn.edu.haust.campusassistant.core.design.component

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.foundation.interaction.PressInteraction
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.IntSize
import cn.edu.haust.campusassistant.core.capability.GlassEffects
import cn.edu.haust.campusassistant.core.design.theme.GlassButtonFlash
import cn.edu.haust.campusassistant.core.design.theme.GlassChoiceFlash
import cn.edu.haust.campusassistant.core.design.theme.GlassMode
import cn.edu.haust.campusassistant.core.design.theme.LocalGlassMode
import cn.edu.haust.campusassistant.core.design.theme.LocalReducedMotion
import cn.edu.haust.campusassistant.core.design.theme.GlassPressLight
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.launch

/**
 * 通用液态玻璃触点反馈 —— 给非 [CCGlassButton] 的悬浮玻璃控件（首页地图胶囊、工具圆钮、底栏等）
 * 统一接入「圆边反光 + 触点/按压亮斑」。
 *
 * 白色触点光使用参考端 `engine.ts` 的 LIGHT：留在初次落点，
 * 半径按尺寸在 36–180dp 之间变化，按住亮起，松手立即开始回落。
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
    val light = rememberGlassHeldLight(pressed, enabled && !reduced)

    val feedbackModifier = if (!enabled || reduced) {
        Modifier
    } else {
        Modifier.pointerInput(enabled) {
            awaitEachGesture {
                val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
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
            pressAmount = { if (enabled && !reduced) light.value else 0f },
        )
}

@Composable
internal fun rememberGlassHeldLight(pressed: Boolean, enabled: Boolean): State<Float> = animateFloatAsState(
    targetValue = if (pressed && enabled) 1f else 0f,
    animationSpec = if (!enabled) {
        snap()
    } else {
        spring(
            dampingRatio = GlassPressLight.dampingRatio(pressed),
            stiffness = GlassPressLight.stiffness(pressed),
            visibilityThreshold = 0.0005f,
        )
    },
    label = "glass-held-light",
)

/** Apply the centred brief selection flash to the decorative lens after travel. */
@Composable
internal fun Modifier.ccGlassLensLandingLight(
    traveling: Boolean,
    enabled: Boolean,
    canLand: Boolean,
    aspect: Float = 3f,
): Modifier {
    var wasTraveling by remember { mutableStateOf(false) }
    var amount by remember { mutableFloatStateOf(0f) }
    var reach by remember { mutableFloatStateOf(0f) }
    LaunchedEffect(traveling, enabled, canLand) {
        val landed = enabled && canLand && wasTraveling && !traveling
        wasTraveling = enabled && traveling
        amount = 0f
        if (!landed) return@LaunchedEffect
        val flash = GlassChoiceFlash(aspect)
        var last = withFrameNanos { it }
        do {
            val now = withFrameNanos { it }
            val active = flash.step(((now - last) / 1_000_000_000f).coerceIn(0f, 0.05f))
            last = now
            reach = flash.reach
            amount = flash.amount
        } while (active)
    }
    return if (enabled) ccGlassFlash { height, center ->
        GlassButtonFlash.Sample(center, height * reach, amount)
    } else {
        this
    }
}

@Composable
internal fun Modifier.ccGlassFlash(sample: (height: Float, center: Offset) -> GlassButtonFlash.Sample): Modifier {
    val layer = rememberGraphicsLayer()
    val latestSample by rememberUpdatedState(sample)
    return drawWithCache {
        val applyFlash = GlassEffects.createFlashEffect()
        onDrawWithContent {
            val flash = latestSample(size.height, center)
            if (applyFlash == null || flash.amount <= 0f) {
                drawContent()
            } else {
                layer.renderEffect = applyFlash(flash.position.x, flash.position.y, flash.radius, flash.amount)
                layer.record { this@onDrawWithContent.drawContent() }
                drawLayer(layer)
            }
        }
    }
}

@Composable
internal fun rememberGlassButtonFlash(
    interaction: InteractionSource,
    enabled: Boolean,
    size: () -> IntSize,
): State<GlassButtonFlash.Sample> {
    val sample = remember { mutableStateOf(GlassButtonFlash.Sample()) }
    val latestSize by rememberUpdatedState(size)
    LaunchedEffect(interaction, enabled) {
        sample.value = GlassButtonFlash.Sample()
        if (!enabled) return@LaunchedEffect
        val flash = GlassButtonFlash()
        var last = System.nanoTime()
        var press: PressInteraction.Press? = null
        var frames: Job? = null

        fun advance(): Boolean {
            val now = System.nanoTime()
            val active = flash.step(((now - last) / 1_000_000_000f).coerceIn(0f, 0.05f))
            last = now
            sample.value = flash.sample
            return active
        }

        // Observe events directly: a quick Press/Release can both arrive before recomposition.
        interaction.interactions.collect { event ->
            when (event) {
                is PressInteraction.Press -> {
                    advance()
                    press = event
                    flash.press(event.pressPosition, latestSize())
                }
                is PressInteraction.Release -> {
                    if (press !== event.press) return@collect
                    advance()
                    press = null
                    flash.release()
                }
                is PressInteraction.Cancel -> {
                    if (press !== event.press) return@collect
                    advance()
                    press = null
                    flash.release()
                }
                else -> return@collect
            }
            if (frames?.isActive != true) {
                frames = launch {
                    do {
                        withFrameNanos { }
                    } while (advance())
                }
            }
        }
    }
    return sample
}
