package cn.edu.haust.campusassistant.core.design.theme

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.unit.IntSize
import kotlin.math.PI

/** MIT upstream liquid-glass/engine.ts LIGHT spring parameters. */
internal object GlassPressLight {
    private const val RISE_SECONDS = 0.24f
    private const val FADE_SECONDS = 0.42f
    private const val RISE_BOUNCE = 0.2f

    fun dampingRatio(held: Boolean): Float = if (held) 1f - RISE_BOUNCE else 1f

    fun stiffness(held: Boolean): Float {
        val period = if (held) RISE_SECONDS else FADE_SECONDS
        val omega = (2.0 * PI / period).toFloat()
        return omega * omega
    }
}

/** GLOW and GLOW_SMALL from upstream liquid-glass/engine.ts (MIT). */
internal class GlassButtonFlash {
    data class Sample(val position: Offset = Offset.Unspecified, val radius: Float = 0f, val amount: Float = 0f)

    private var position = Offset.Zero
    private var height = 0f
    private var held = false
    private var holdRemaining = 0f
    private var target = 0f
    private var glow = 0f
    private var glowVelocity = 0f
    private var spread = 0f
    private var spreadVelocity = 0f
    private var small = 0f

    val sample: Sample
        get() {
            val reach = lerp(1.65f, 0.7f) + lerp(3f, 0.7f) * spread.coerceIn(0f, 1f)
            return Sample(position, height * reach, if (glow > 0.004f) glow * 3.55f else 0f)
        }

    fun press(point: Offset, size: IntSize) {
        if (size.width <= 0 || size.height <= 0) return
        if (glow < 0.08f) {
            spread = 0f
            spreadVelocity = 0f
        }
        val width = size.width.toFloat()
        height = size.height.toFloat()
        position = if (point == Offset.Unspecified) {
            Offset(width * 0.5f, height * 0.5f)
        } else {
            Offset(point.x.coerceIn(0f, width), point.y.coerceIn(0f, height))
        }
        val t = ((width / height - 2f) / 0.4f).coerceIn(0f, 1f)
        small = 1f - t * t * (3f - 2f * t)
        target = (glow.coerceAtLeast(0f) + 1f).coerceAtMost(3f)
        holdRemaining = 0.2f
        held = true
    }

    fun release() {
        held = false
    }

    fun step(dt: Float): Boolean {
        val riseTime = if (held) dt else dt.coerceAtMost(holdRemaining)
        val (rising, riseVelocity) = GlassPull.stepSpring(glow, glowVelocity, target, lerp(60f, 24f), 1f, riseTime)
        val (next, velocity) = GlassPull.stepSpring(rising, riseVelocity, 0f, 5.5f, 1f, dt - riseTime)
        val (nextSpread, nextSpreadVelocity) = GlassPull.stepSpring(spread, spreadVelocity, 1f, 5f, 1f, dt)
        glow = next
        glowVelocity = velocity
        spread = nextSpread
        spreadVelocity = nextSpreadVelocity
        holdRemaining = (holdRemaining - dt).coerceAtLeast(0f)
        return if (held) {
            !GlassPull.settled(glow, glowVelocity, target) || !GlassPull.settled(spread, spreadVelocity, 1f)
        } else {
            holdRemaining > 0f || glow > 0.004f
        }
    }

    private fun lerp(wide: Float, compact: Float): Float = wide + (compact - wide) * small
}

/**
 * GLOW_BRIEF from upstream engine.ts (MIT):
 * `light(view, { brief: true })` gives the glass a full press at its centre — level
 * `min(max(glow, 0) + 1, stack) = 1` — with hold 0.05s, riseSpeed 90, fadeSpeed 11 and
 * spreadSpeed 10. The reach comes from GLOW/GLOW_SMALL (not the select profile):
 * `reach + spread * far` with `small = 1 - smooth(2, 2.4, width / height)`.
 */
internal class GlassChoiceFlash(private val aspect: Float = 3.0f) {
    private var elapsed = 0f
    private var glow = 0f
    private var glowVelocity = 0f
    private var spread = 0f
    private var spreadVelocity = 0f

    val amount: Float get() = if (glow > 0.004f) glow * 3.55f else 0f

    /** `small = 1 - smooth(2, 2.4, w/h)`；宽胶囊偏小件（reach/spread 0.7），近方形偏大件（1.65/3）。 */
    private val small: Float
        get() {
            val t = ((aspect - 2f) / 0.4f).coerceIn(0f, 1f)
            return 1f - t * t * (3f - 2f * t)
        }

    val reach: Float
        get() {
            val k = small
            val base = 1.65f + (0.7f - 1.65f) * k
            val grow = 3f + (0.7f - 3f) * k
            return base + grow * spread.coerceIn(0f, 1f)
        }

    fun step(dt: Float): Boolean {
        val riseTime = dt.coerceAtMost((0.05f - elapsed).coerceAtLeast(0f))
        advanceGlow(riseTime, 1f, 90f)
        advanceGlow(dt - riseTime, 0f, 11f)
        elapsed += dt
        val (nextSpread, velocity) = GlassPull.stepSpring(spread, spreadVelocity, 1f, 10f, 1f, dt)
        spread = nextSpread
        spreadVelocity = velocity
        return elapsed < 0.05f || amount > 0f
    }

    private fun advanceGlow(dt: Float, target: Float, omega: Float) {
        val (next, velocity) = GlassPull.stepSpring(glow, glowVelocity, target, omega, 1f, dt)
        glow = next
        glowVelocity = velocity
    }
}
