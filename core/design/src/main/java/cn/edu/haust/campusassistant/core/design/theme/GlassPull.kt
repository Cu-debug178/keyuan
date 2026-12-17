package cn.edu.haust.campusassistant.core.design.theme

import androidx.compose.ui.geometry.Offset
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sign
import kotlin.math.sqrt

/**
 * 液态玻璃按钮「凝胶拉拽」参数 —— 1:1 对齐参考端 `engine.ts:522-558` 的 `PULL`。
 *
 * 按住按钮拖动时，按钮像凝胶一样被指针带着走一小段（橡皮筋阻尼），
 * 沿拖动方向拉伸、垂直方向变薄，松手后以带一次轻微过冲的弹簧回到原位。
 * 纯函数，便于 JVM 单测锁定参数与公式。
 */
object GlassPull {
    /** 长边 ≤ 72px 视为小控件：从按下点开始跟手；更大的控件只在指针越过边缘后才被拉动。 */
    const val SMALL_UNTIL_PX = 72f
    const val SMALL_REACH_PX = 4f
    const val SMALL_REACH_PER_PX = 0.15f
    const val REACH_PX = 3f
    const val REACH_PER_PX = 0.04f
    const val REACH_MAX_PX = 10f
    const val RESISTANCE = 0.55f
    /** 跟手耗时 `follow + followPerPx × 长边` 秒（无回弹）。 */
    const val FOLLOW_SEC = 0.18f
    const val FOLLOW_PER_PX = 5e-4f
    /** 松手回到静止约 `release` 秒，过冲由 `releaseBounce` 控制。 */
    const val RELEASE_SEC = 0.5f
    const val RELEASE_BOUNCE = 0.42f
    const val STRETCH = 0.5f
    const val STRETCH_PER_SPEED = 7e-5f
    const val STRETCH_PER_DRIFT = 5e-5f
    /** 页面漂移速度平滑进入/退出速率（per second，engine.ts:555-557）。 */
    const val DRIFT_IN = 12f
    const val DRIFT_OUT = 10f
    const val SMALL_STRETCH_MAX = 0.2f
    const val STRETCH_MAX = 0.12f

    fun isSmall(widthPx: Float, heightPx: Float): Boolean =
        max(widthPx, heightPx) <= SMALL_UNTIL_PX

    /** 橡皮筋：短距离近乎 1:1 跟随，长距离渐近 `limit` 永不越过。 */
    fun rubberBand(offset: Float, limit: Float, resistance: Float = RESISTANCE): Float {
        if (!(limit > 0f)) return 0f
        return sign(offset) * limit * (1f - 1f / ((abs(offset) * resistance) / limit + 1f))
    }

    /** 最大位移：小控件 `4 + 0.15 × 长边`；大控件 `min(10, 3 + 0.04 × 长边)`。 */
    fun limitPx(widthPx: Float, heightPx: Float): Float {
        val size = max(widthPx, heightPx)
        return if (isSmall(widthPx, heightPx)) {
            SMALL_REACH_PX + SMALL_REACH_PER_PX * size
        } else {
            min(REACH_MAX_PX, REACH_PX + REACH_PER_PX * size)
        }
    }

    /** 跟手弹簧角速度（rad/s），`omega = 2π / (follow + followPerPx × 长边)`。 */
    fun followOmega(widthPx: Float, heightPx: Float): Float {
        val size = max(widthPx, heightPx)
        val follow = FOLLOW_SEC + FOLLOW_PER_PX * size
        return (2.0 * PI / follow).toFloat()
    }

    /** 松手弹簧角速度：`omega = 2π / release`。 */
    fun releaseOmega(): Float = (2.0 * PI / RELEASE_SEC).toFloat()

    /** 松手阻尼比：`1 - releaseBounce = 0.58`（一次轻微过冲）。 */
    fun releaseZeta(): Float = 1f - RELEASE_BOUNCE

    /**
     * 指针当前应产生的目标位移（局部坐标）。
     * - 小控件：跟随自按下点以来的位移；
     * - 大控件：只取指针越过按钮边缘之后的那一段。
     */
    fun target(
        down: Offset,
        now: Offset,
        widthPx: Float,
        heightPx: Float,
    ): Offset {
        if (widthPx < 1f || heightPx < 1f) return Offset.Zero
        if (isSmall(widthPx, heightPx)) {
            return Offset(now.x - down.x, now.y - down.y)
        }
        val pastX = now.x - now.x.coerceIn(0f, widthPx)
        val pastY = now.y - now.y.coerceIn(0f, heightPx)
        return Offset(pastX, pastY)
    }

    /**
     * 拉拽形变：沿拉伸方向 `1 + k`，垂直方向 `1 / sqrt(1 + k)`。
     * `kx = min(most, stretch × |pullX| / w + stretchPerSpeed × |vx|)`，`most` 小控件 0.2 / 大控件 0.12。
     */
    fun stretch(
        pullX: Float,
        pullY: Float,
        vx: Float,
        vy: Float,
        widthPx: Float,
        heightPx: Float,
        driftX: Float = 0f,
        driftY: Float = 0f,
    ): Pair<Float, Float> {
        if (widthPx < 1f || heightPx < 1f) return 1f to 1f
        val most = if (isSmall(widthPx, heightPx)) SMALL_STRETCH_MAX else STRETCH_MAX
        // engine.ts:545-553：沿轴形变 = stretch*pull/size + stretchPerSpeed*|pull速度| + stretchPerDrift*|页面漂移速度|。
        val kx = min(
            most,
            (STRETCH * abs(pullX) / widthPx + STRETCH_PER_SPEED * abs(vx) + STRETCH_PER_DRIFT * abs(driftX)).coerceAtLeast(0f),
        )
        val ky = min(
            most,
            (STRETCH * abs(pullY) / heightPx + STRETCH_PER_SPEED * abs(vy) + STRETCH_PER_DRIFT * abs(driftY)).coerceAtLeast(0f),
        )
        val sx = (1f + kx) / sqrt(1f + ky)
        val sy = (1f + ky) / sqrt(1f + kx)
        return sx to sy
    }

    /**
     * 单步阻尼弹簧（与参考 `engine.ts:302-327` 的 `stepSpring` 同解）。
     * 返回新的 `(x, v)`。
     */
    fun stepSpring(
        x: Float,
        v: Float,
        target: Float,
        omega: Float,
        zeta: Float,
        dt: Float,
    ): Pair<Float, Float> {
        if (dt <= 0f) return x to v
        val d = x - target
        if (zeta > 0.9995f) {
            val b = v + omega * d
            val e = kotlin.math.exp(-omega * dt)
            return (target + (d + b * dt) * e) to ((v - omega * b * dt) * e)
        }
        val wd = omega * sqrt(1f - zeta * zeta)
        val b = (v + zeta * omega * d) / wd
        val e = kotlin.math.exp(-zeta * omega * dt)
        val cos = kotlin.math.cos(wd * dt)
        val sin = kotlin.math.sin(wd * dt)
        val offset = (d * cos + b * sin) * e
        val nextV = e * wd * (b * cos - d * sin) - zeta * omega * offset
        return (target + offset) to nextV
    }

    /** 是否已静止（与参考同阈值，避免像素弹簧拖尾）。 */
    fun settled(x: Float, v: Float, target: Float): Boolean {
        val scale = max(1f, abs(target))
        return abs(x - target) < 5e-4f * scale && abs(v) < 0.005f * scale
    }
}
