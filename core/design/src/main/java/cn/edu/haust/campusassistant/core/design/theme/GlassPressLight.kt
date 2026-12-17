package cn.edu.haust.campusassistant.core.design.theme

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.unit.IntSize
import kotlin.math.PI

/** 上游 glass-layer.tsx / glass-card / glass-dialog 的光学参数（纯数据，可单测）。 */
internal data class GlassOptics(
    val blur: Float = 0f,
    val dispersion: Float = 0.12f,
    val bendCurve: Float = 1.6f,
    val magnify: Float = 0f,
    val refraction: Float = 1f,
    val blurMix: Float = 1f,
    val frostEdge: Float = 1f,
) {
    companion object {
        /** glass-card.tsx:44-70 默认值。 */
        val Card = GlassOptics(blur = 3f, dispersion = 0f, bendCurve = 12f, magnify = 0f, blurMix = 1f, frostEdge = 1f)
        /** glass-dialog.tsx:87-107 默认值。 */
        val Dialog = GlassOptics(blur = 10.25f, dispersion = 0.12f, bendCurve = 12f, magnify = 0f, blurMix = 0.89f, frostEdge = 1.15f)
        /** clear glass-layer 默认：无霜、锐利弯折 + mip 轻模糊，saturation 1。 */
        val Clear = GlassOptics(blur = 0f, dispersion = 0.12f, bendCurve = 1.6f, magnify = 0f, refraction = 1f, blurMix = 0f, frostEdge = 1f)
    }
}


/**
 * 上游 engine.ts:329-470 GLOW / GLOW_SMALL / GLOW_BRIEF / MORPH_GLOW 参数与 flashTune 插值。
 * Android 无通用表面/菜单/形态变换玻璃引擎，保留这些纯参数供按钮/选择高光与逐项对照测试。
 */
internal data class GlassGlow(
    val amount: Float = 3.55f,
    val stack: Float = 3f,
    val select: Float = 0.45f,
    val selectReach: Float = 1.6f,
    val selectSpread: Float = 1.2f,
    val selectLeave: Float = 0.5f,
    val reach: Float = 1.65f,
    val spread: Float = 3f,
    val hold: Float = 0.2f,
    val riseSpeed: Float = 60f,
    val fadeSpeed: Float = 5.5f,
    val spreadSpeed: Float = 5f,
    val cover: Float = 0.9f,
    val coverUntil: Float = 0.1f,
    val coverFadeSpeed: Float = 10f,
) {
    /** 按 small (0=大玻璃,1=小控件) 与 brief（一次性短闪）选值（engine.ts:1983-1989）。 */
    fun tune(small: Float, brief: Boolean = false): GlassGlow {
        if (brief) return tune(small, false).copy(hold = 0.05f, riseSpeed = 90f, fadeSpeed = 11f, spreadSpeed = 10f)
        if (small <= 0f) return this
        if (small >= 1f) return SMALL
        fun lerp(a: Float, b: Float) = a + (b - a) * small
        return GlassGlow(
            amount = amount, stack = stack, select = select, selectReach = selectReach,
            selectSpread = selectSpread, selectLeave = selectLeave,
            reach = lerp(reach, SMALL.reach), spread = lerp(spread, SMALL.spread),
            hold = hold, riseSpeed = lerp(riseSpeed, SMALL.riseSpeed),
            fadeSpeed = fadeSpeed, spreadSpeed = spreadSpeed,
            cover = cover, coverUntil = coverUntil, coverFadeSpeed = coverFadeSpeed,
        )
    }
    companion object {
        val DEFAULT = GlassGlow()
        val SMALL = GlassGlow(reach = 0.7f, spread = 0.7f, riseSpeed = 24f, coverUntil = 0.5f)
        val BRIEF = GlassGlow.DEFAULT.copy(hold = 0.05f, riseSpeed = 90f, fadeSpeed = 11f, spreadSpeed = 10f)
        val MORPH = GlassGlow.DEFAULT.copy(stack = 3.5f, hold = 0.5f)
        val MORPH_SMALL = SMALL.copy(stack = 3.5f, hold = 0.5f)
    }
}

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

/** LIGHT（engine.ts:475-490）：按压在玻璃内部白光的强度/尺寸/弹簧参数。 */
internal data class GlassLight(
    val strength: Float = 0.3f,
    val strengthDark: Float = 0.16f,
    val press: Float = 1f,
    val size: Float = 0.9f,
    val sizeMin: Float = 36f,
    val sizeMax: Float = 180f,
    val rise: Float = 0.24f,
    val riseBounce: Float = 0.2f,
    val fade: Float = 0.42f,
) {
    /** 白光半径：glass 长边 × size，夹在 sizeMin..sizeMax（engine.ts:482-485）。 */
    fun radiusFor(longerSidePx: Float): Float = (longerSidePx * size).coerceIn(sizeMin, sizeMax)
    companion object { val Default = GlassLight() }
}

/** MIRROR（engine.ts:402-443）：边缘环境镜像的颜色混合与视差参数。 */
internal data class GlassMirror(
    val line: Float = 1f,
    val band: Float = 0.7f,
    val depth: Float = 0.58f,
    val fall: Float = 1f,
    val soft: Float = 1f,
    val gain: Float = 1.8f,
    val dim: Float = 0.65f,
    val under: Float = 0.08f,
    val underFull: Float = 0.24f,
    val reach: Float = 0.55f,
    val reachMin: Float = 24f,
    val reachMax: Float = 96f,
    val near: Float = 0.25f,
    val mid: Float = 0.35f,
    val far: Float = 0.4f,
    val bounce: Float = 0.6f,
    val tint: Float = 1f,
) {
    /** 周边图像取景距离：glass 高度 × reach，夹在 reachMin..reachMax。 */
    fun reachFor(heightPx: Float): Float = (heightPx * reach).coerceIn(reachMin, reachMax)
    /** 三个采样半径份额归一化（engine.ts:2627-2628）。 */
    fun seenShares(): Triple<Float, Float, Float> {
        val shares = maxOf(near + mid + far, 1e-3f)
        return Triple(near / shares, mid / shares, far / shares)
    }
    companion object { val Default = GlassMirror() }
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

/**
 * engine.ts:3172-3177 的编程触发高光簿记（`engine.light(view,{press,brief})` + `lit(view)`）。
 * 每个 view key 独立保存 flash：按钮/ press=true 走 GLOW（含叠光），表面走 choice/brief。
 */
internal class GlassProgrammaticFlash {
    private val flashes = LinkedHashMap<String, GlassButtonFlash>()
    private val choices = LinkedHashMap<String, GlassChoiceFlash>()

    fun light(key: String, press: Boolean = false, brief: Boolean = false, aspect: Float = 3f): Unit {
        if (press) {
            choices.remove(key)
            val f = flashes.getOrPut(key) { GlassButtonFlash() }
            f.press(androidx.compose.ui.geometry.Offset.Unspecified, androidx.compose.ui.unit.IntSize(100, 40))
            // engine.light(view) 是编程脉冲：不是按住（by=-1/key=false），先置 level/hold 再立刻松手。
            f.release()
        } else {
            flashes.remove(key)
            val c = GlassChoiceFlash(aspect)
            choices[key] = c
            // brief and surface-choice share GLOW_BRIEF timing; choice uses select values upstream.
            c.step(0.05f)
        }
    }

    /** 所有活动高光推进一帧；返回是否仍有变化。 */
    fun step(dt: Float): Boolean {
        var active = false
        val fit = flashes.entries.iterator()
        while (fit.hasNext()) {
            val f = fit.next().value
            val moving = f.step(dt)
            if (moving) active = true
            if (!moving && f.sample.amount <= 0f) fit.remove()
        }
        val cit = choices.entries.iterator()
        while (cit.hasNext()) {
            val c = cit.next().value
            val moving = c.step(dt)
            if (moving) active = true
            if (!moving && c.amount <= 0f) cit.remove()
        }
        return active
    }

    fun lit(key: String): Boolean =
        (flashes[key]?.sample?.amount ?: 0f) > 0.004f || (choices[key]?.amount ?: 0f) > 0.004f
}