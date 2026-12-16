package cn.edu.haust.campusassistant.core.design.theme

import kotlin.math.PI

/**
 * 液态玻璃选中透镜（底栏滑块 / 分段控件）参数 —— 对齐参考端 `glass-lens.tsx:42-48` 与 `engine.ts:505-508`。
 *
 * - 静止：扁平选中胶囊；
 * - 按下 / 拖动 / 切栏途中：透镜膨胀为宽 +12%、高 +35%，带边缘高光；
 * - 松手 / 落位：按 `slide` 弹簧阻尼回到目标槽位。
 */
object GlassLens {
    /** 透镜移动时宽度膨胀 +12%。 */
    const val TRAVEL_W = 0.12f
    /** 透镜移动时高度膨胀 +35%。 */
    const val TRAVEL_H = 0.35f
    /** 按在另一选项上，玻璃透镜出现前的保持时长（ms）。 */
    const val HOLD_MS = 100L
    /** 松手后等待点击事件的宽限（ms）。 */
    const val GRACE_MS = 80L
    /** 选中滑块滑移弹簧：omega=14, zeta=0.75（轻微过冲）。 */
    const val SLIDE_OMEGA = 14f
    const val SLIDE_ZETA = 0.75f
    /** 拖动中跟手弹簧：omega=40, zeta=0.999（几乎无回弹）。 */
    const val DRAG_OMEGA = 40f
    const val DRAG_ZETA = 0.999f
    /** 按压膨胀弹簧：omega=16, zeta=0.6（与按钮一致）。 */
    const val PRESS_OMEGA = 16f
    const val PRESS_ZETA = 0.6f

    /** 膨胀比例：`p` 为 0..1 的透镜开合度。 */
    fun swell(p: Float): Pair<Float, Float> {
        val clamped = p.coerceIn(0f, 1f)
        return (1f + TRAVEL_W * clamped) to (1f + TRAVEL_H * clamped)
    }

    /** 透镜角速度（rad/s）→ Compose 弹簧刚度 `omega²`。 */
    fun stiffnessOf(omega: Float): Float = omega * omega

    /** 参考端 `stepSpring` 使用的角速度：把滑移 / 拖动参数换算成 rad/s。 */
    fun omegaOf(spec: LensSpring): Float = when (spec) {
        LensSpring.Slide -> SLIDE_OMEGA
        LensSpring.Drag -> DRAG_OMEGA
        LensSpring.Press -> PRESS_OMEGA
    }

    /** 滑动路径上「仍在旅途中」的判定阈值：距目标超过槽宽的 6%。 */
    fun isTraveling(distancePx: Float, slotWidthPx: Float): Boolean =
        slotWidthPx > 0f && distancePx > slotWidthPx * 0.06f

    /** 跟手位置：指针相对轨道左缘的 x 限制在首尾槽位中心之间。 */
    fun dragPosition(pointerX: Float, paddingPx: Float, slotWidthPx: Float, gapPx: Float, count: Int): Float {
        if (count <= 1) return 0f
        val step = slotWidthPx + gapPx
        if (step <= 0f) return 0f
        val raw = (pointerX - paddingPx - slotWidthPx * 0.5f) / step
        return raw.coerceIn(0f, (count - 1).toFloat())
    }

    /** 跟手位置 → 最近槽位索引。 */
    fun nearestIndex(position: Float, count: Int): Int {
        if (count <= 1) return 0
        return kotlin.math.round(position).toInt().coerceIn(0, count - 1)
    }

    /** 一个弹簧周期的近似时长（秒），用于测试与降级判断。 */
    fun periodSeconds(omega: Float): Float = (2.0 * PI / omega).toFloat()
}

enum class LensSpring { Slide, Drag, Press }
