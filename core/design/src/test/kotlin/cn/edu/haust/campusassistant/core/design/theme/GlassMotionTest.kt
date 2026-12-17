package cn.edu.haust.campusassistant.core.design.theme

import androidx.compose.ui.geometry.Offset
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 液态玻璃四态（静止 / 按下 / 拖动 / 松手）参数回归 —— 1:1 对齐参考端
 * `engine.ts` PULL / SPRINGS 与 `glass-lens.tsx` TRAVEL_W / TRAVEL_H / HOLD。
 */
class GlassMotionTest {

    @Test
    fun `held light rises with slight bounce and fades with critical damping`() {
        assertEquals(0.8f, GlassPressLight.dampingRatio(held = true), 0.0001f)
        assertEquals(1f, GlassPressLight.dampingRatio(held = false), 0.0001f)
        assertEquals(685.389f, GlassPressLight.stiffness(held = true), 0.01f)
        assertEquals(223.801f, GlassPressLight.stiffness(held = false), 0.01f)
    }

    @Test
    fun `brief lens flash fades as it spreads`() {
        val flash = GlassChoiceFlash()
        assertTrue(flash.step(0.05f))
        val peakAmount = flash.amount
        val peakReach = flash.reach
        assertTrue(peakAmount > 1.4f)
        repeat(4) { assertTrue(flash.step(0.05f)) }
        assertTrue(flash.amount < peakAmount)
        assertTrue(flash.reach > peakReach)
        repeat(20) { flash.step(0.05f) }
        assertEquals(0f, flash.amount, 0f)
        assertFalse(flash.step(0.05f))
    }

    // ── GlassPull（engine.ts:522-558）───────────────────────────────────────
    @Test
    fun `pull constants match reference engine PULL`() {
        assertEquals(72f, GlassPull.SMALL_UNTIL_PX)
        assertEquals(4f, GlassPull.SMALL_REACH_PX)
        assertEquals(0.15f, GlassPull.SMALL_REACH_PER_PX)
        assertEquals(3f, GlassPull.REACH_PX)
        assertEquals(0.04f, GlassPull.REACH_PER_PX)
        assertEquals(10f, GlassPull.REACH_MAX_PX)
        assertEquals(0.55f, GlassPull.RESISTANCE)
        assertEquals(0.18f, GlassPull.FOLLOW_SEC)
        assertEquals(0.5e-3f, GlassPull.FOLLOW_PER_PX)
        assertEquals(0.5f, GlassPull.RELEASE_SEC)
        assertEquals(0.42f, GlassPull.RELEASE_BOUNCE)
        assertEquals(0.5f, GlassPull.STRETCH)
        assertEquals(0.2f, GlassPull.SMALL_STRETCH_MAX)
        assertEquals(0.12f, GlassPull.STRETCH_MAX)
    }

    @Test
    fun `small glass allows larger pull limit than large glass`() {
        // 长边 60dp 小控件：4 + 0.15×60 = 13
        assertEquals(13f, GlassPull.limitPx(60f, 40f), 0.001f)
        // 长边 300dp 大控件：min(10, 3 + 0.04×300=15) = 10
        assertEquals(10f, GlassPull.limitPx(300f, 48f), 0.001f)
        // 长边 100dp：3 + 4 = 7
        assertEquals(7f, GlassPull.limitPx(100f, 48f), 0.001f)
    }

    @Test
    fun `rubber band damps by resistance and never reaches limit`() {
        assertEquals(0f, GlassPull.rubberBand(0f, 10f), 0.0001f)
        // 参考公式：limit*(1 - 1/(|x|*r/limit + 1))；近零斜率 = resistance(0.55)
        val near = GlassPull.rubberBand(1f, 10f)
        assertTrue("近零位移应按 resistance 阻尼跟随", near > 0.5f && near < 1f)
        // 位移越大，单位位移的跟随比例越小（单调阻尼）
        val farRatio = GlassPull.rubberBand(50f, 10f) / 50f
        val nearRatio = near / 1f
        assertTrue("长距离跟随比例应小于短距离", farRatio < nearRatio)
        // 遵循参考 rubberBand 公式：高位移时渐近 limit 且绝不越过
        val far = GlassPull.rubberBand(10000f, 10f)
        assertTrue("长距离应严格小于 limit", far < 10f && far > 9.9f)
        // 方向保持
        assertEquals(-GlassPull.rubberBand(5f, 10f), GlassPull.rubberBand(-5f, 10f), 0.0001f)
        // limit <= 0 时安全返回 0
        assertEquals(0f, GlassPull.rubberBand(5f, 0f), 0f)
    }

    @Test
    fun `small glass follows pointer from press point and large glass only past edge`() {
        // 小控件（40×60）：从按下点位移就是目标
        val small = GlassPull.target(
            down = Offset(10f, 10f),
            now = Offset(30f, 20f),
            widthPx = 40f,
            heightPx = 60f,
        )
        assertEquals(20f, small.x, 0.001f)
        assertEquals(10f, small.y, 0.001f)
        // 大控件（300×48）：指针在按钮内部（50,20）时不应产生位移
        val inside = GlassPull.target(
            down = Offset(50f, 20f),
            now = Offset(120f, 20f),
            widthPx = 300f,
            heightPx = 48f,
        )
        assertEquals(0f, inside.x, 0.001f)
        // 越过右缘 20dp：只取越过部分
        val past = GlassPull.target(
            down = Offset(50f, 20f),
            now = Offset(320f, 70f),
            widthPx = 300f,
            heightPx = 48f,
        )
        assertEquals(20f, past.x, 0.001f)
        assertEquals(22f, past.y, 0.001f)
    }

    @Test
    fun `stretch elongates along pull and thins across it within caps`() {
        // 明显横向拉拽：sx > 1、sy < 1
        val (sx, sy) = GlassPull.stretch(
            pullX = 8f, pullY = 0f, vx = 0f, vy = 0f, widthPx = 200f, heightPx = 48f,
        )
        assertTrue("沿拉拽方向应拉伸", sx > 1f)
        assertTrue("垂直方向应变薄", sy < 1f)
        assertTrue("小控件拉伸上限 0.12 → sx ≤ 1.12", sx <= 1.1201f)
        // 无拉拽时 1:1
        val (nx, ny) = GlassPull.stretch(0f, 0f, 0f, 0f, 200f, 48f)
        assertEquals(1f, nx, 0.0001f)
        assertEquals(1f, ny, 0.0001f)
    }

    @Test
    fun `release spring bounces once and settles`() {
        // 从满位移释放：阻尼比 0.58，应有一次过冲，然后回到 0
        var x = 10f
        var v = 0f
        var overshot = false
        val omega = GlassPull.releaseOmega()
        val zeta = GlassPull.releaseZeta()
        var t = 0f
        while (t < 2f) {
            val (nx, nv) = GlassPull.stepSpring(x, v, 0f, omega, zeta, 0.016f)
            if (nx < -0.01f) overshot = true
            x = nx
            v = nv
            t += 0.016f
        }
        assertTrue("释放应过冲一次（凝胶回弹）", overshot)
        assertTrue("2 秒后应回到原位", kotlin.math.abs(x) < 0.01f)
        assertTrue(GlassPull.settled(x, v, 0f))
    }

    @Test
    fun `zero dt is a no-op and settled threshold scales with target`() {
        val (x, v) = GlassPull.stepSpring(3f, 1f, 5f, 20f, 0.5f, 0f)
        assertEquals(3f, x, 0f)
        assertEquals(1f, v, 0f)
        assertTrue(GlassPull.settled(5f, 0f, 5f))
        assertFalse(GlassPull.settled(0f, 0f, 5f))
    }

    // ── GlassLens（glass-lens.tsx:42-48）────────────────────────────────────
    @Test
    fun `lens constants match reference TRAVEL_W TRAVEL_H HOLD`() {
        assertEquals(0.12f, GlassLens.TRAVEL_W)
        assertEquals(0.35f, GlassLens.TRAVEL_H)
        assertEquals(100L, GlassLens.HOLD_MS)
        assertEquals(80L, GlassLens.GRACE_MS)
        assertEquals(14f, GlassLens.SLIDE_OMEGA)
        assertEquals(0.75f, GlassLens.SLIDE_ZETA)
        assertEquals(40f, GlassLens.DRAG_OMEGA)
        assertEquals(0.999f, GlassLens.DRAG_ZETA)
        assertEquals(16f, GlassLens.PRESS_OMEGA)
        assertEquals(0.6f, GlassLens.PRESS_ZETA)
    }

    @Test
    fun `lens swell applies width plus 12 percent and height plus 35 percent`() {
        assertEquals(1f to 1f, GlassLens.swell(0f))
        val (w, h) = GlassLens.swell(1f)
        assertEquals(1.12f, w, 0.0001f)
        assertEquals(1.35f, h, 0.0001f)
        val (half, hh) = GlassLens.swell(0.5f)
        assertEquals(1.06f, half, 0.0001f)
        assertEquals(1.175f, hh, 0.0001f)
        // 超界 clamp
        assertEquals(1.12f, GlassLens.swell(2f).first, 0.0001f)
        assertEquals(1f, GlassLens.swell(-1f).first, 0.0001f)
    }

    @Test
    fun `lens stiffness is omega squared and traveling threshold is 6 percent slot width`() {
        assertEquals(196f, GlassLens.stiffnessOf(GlassLens.SLIDE_OMEGA), 0.001f)
        assertEquals(256f, GlassLens.stiffnessOf(GlassLens.PRESS_OMEGA), 0.001f)
        assertTrue(GlassLens.isTraveling(distancePx = 7f, slotWidthPx = 100f))
        assertFalse(GlassLens.isTraveling(distancePx = 5f, slotWidthPx = 100f))
        assertFalse(GlassLens.isTraveling(distancePx = 5f, slotWidthPx = 0f))
    }

    @Test
    fun `lens drag position clamps to slot centers and nearest index rounds`() {
        // 轨道 4 项，槽宽 80、间距 0、padding 4：中心分别为 44 / 124 / 204 / 284
        val start = GlassLens.dragPosition(pointerX = 0f, paddingPx = 4f, slotWidthPx = 80f, gapPx = 0f, count = 4)
        assertEquals(0f, start, 0.001f)
        val end = GlassLens.dragPosition(pointerX = 999f, paddingPx = 4f, slotWidthPx = 80f, gapPx = 0f, count = 4)
        assertEquals(3f, end, 0.001f)
        val mid = GlassLens.dragPosition(pointerX = 164f, paddingPx = 4f, slotWidthPx = 80f, gapPx = 0f, count = 4)
        assertEquals(1.5f, mid, 0.001f)
        assertEquals(2, GlassLens.nearestIndex(mid, 4))
        assertEquals(0, GlassLens.nearestIndex(0.2f, 4))
        assertEquals(3, GlassLens.nearestIndex(9f, 4))
        assertEquals(0, GlassLens.nearestIndex(2f, 1))
    }

    @Test
    fun `glass optics defaults follow upstream clear card and dialog presets`() {
        assertEquals(0f, GlassOptics.Clear.blur, 0f)
        assertEquals(0.12f, GlassOptics.Clear.dispersion, 0f)
        assertEquals(1.6f, GlassOptics.Clear.bendCurve, 0f)
        assertEquals(3f, GlassOptics.Card.blur, 0f)
        assertEquals(0f, GlassOptics.Card.dispersion, 0f)
        assertEquals(12f, GlassOptics.Card.bendCurve, 0f)
        assertEquals(10.25f, GlassOptics.Dialog.blur, 0f)
        assertEquals(0.89f, GlassOptics.Dialog.blurMix, 0f)
        assertEquals(1.15f, GlassOptics.Dialog.frostEdge, 0f)
    }

    @Test
    fun `programmatic light tracks press and surface choice independently until lit fades`() {
        val lights = GlassProgrammaticFlash()
        assertFalse(lights.lit("btn"))
        lights.light("btn")
        assertTrue(lights.lit("btn"))
        lights.light("surface")
        assertTrue(lights.lit("surface"))
        var frames = 0
        while (lights.step(0.05f) && frames < 300) frames++
        assertTrue("frames=$frames", frames > 4)
        assertFalse(lights.lit("btn"))
        assertFalse(lights.lit("surface"))
        // button press adds up to stack 3; held release first keeps it lit for at least 0.2s hold.
        lights.light("btn")
        assertTrue(lights.step(0.05f))
        assertTrue(lights.lit("btn"))
    }

    @Test
    fun glassPullStretchAddsPageDriftTermLikePullStretchPerDrift() {
        val base = GlassPull.stretch(0f, 0f, 0f, 0f, 84f, 42f, driftX = 0f, driftY = 0f)
        assertEquals(1f, base.first, 1e-6f)
        assertEquals(1f, base.second, 1e-6f)
        val drifted = GlassPull.stretch(0f, 0f, 0f, 0f, 84f, 42f, driftX = 500f, driftY = 0f)
        val expectedK = 5e-5f * 500f
        assertEquals(1f + expectedK, drifted.first, 1e-5f)
        assertEquals(1f / kotlin.math.sqrt(1f + expectedK), drifted.second, 1e-5f)
        assertEquals(12f, GlassPull.DRIFT_IN, 0f)
        assertEquals(10f, GlassPull.DRIFT_OUT, 0f)
    }


    @Test
    fun glassGlowTuneMatchesGlowSmallBriefAndMorphPresets() {
        val g = GlassGlow.DEFAULT
        assertEquals(3.55f, g.amount, 0f)
        assertEquals(3f, g.stack, 0f)
        assertEquals(0.45f, g.select, 0f)
        assertEquals(1.65f, g.reach, 0f)
        assertEquals(3f, g.spread, 0f)
        assertEquals(60f, g.riseSpeed, 0f)
        assertEquals(5.5f, g.fadeSpeed, 0f)
        assertEquals(3.55f, g.tune(0.999f).amount, 0f)
        assertEquals(1.65f, g.tune(0f).reach, 0f)
        assertEquals(0.7f, g.tune(1f).reach, 0f)
        assertEquals(24f, g.tune(1.5f).riseSpeed, 0f)
        assertEquals(0.5f, g.tune(1f).coverUntil, 0f)
        assertEquals(1.65f + (0.7f - 1.65f) * 0.25f, g.tune(0.25f).reach, 1e-5f)
        assertEquals(3f + (0.7f - 3f) * 0.25f, g.tune(0.25f).spread, 1e-5f)
        val brief = g.tune(1f, brief = true)
        assertEquals(0.05f, brief.hold, 0f)
        assertEquals(90f, brief.riseSpeed, 0f)
        assertEquals(11f, brief.fadeSpeed, 0f)
        assertEquals(10f, brief.spreadSpeed, 0f)
        assertEquals(0.7f, brief.reach, 0f)
        assertEquals(3.5f, GlassGlow.MORPH.stack, 0f)
        assertEquals(0.5f, GlassGlow.MORPH.hold, 0f)
        assertEquals(3.5f, GlassGlow.MORPH_SMALL.stack, 0f)
    }


    @Test
    fun frostPassAndBackSkipMatchEngineThresholds() {
        // 小玻璃或低 sigma 不启用预模糊通道
        assertEquals(0, GlassVisuals.FrostPass.texelFor(60f, 30f, 2f, 12f, 1f))
        assertEquals(0, GlassVisuals.FrostPass.texelFor(500f, 250f, 2f, 2f, 1f))
        // sigma=12*2=24 -> floor(24/2.5)=9 -> capped 3
        assertEquals(3, GlassVisuals.FrostPass.texelFor(500f, 250f, 2f, 12f, 1f))
        // sigma=5*2=10 -> floor(10/2.5)=4 -> capped 3
        assertEquals(3, GlassVisuals.FrostPass.texelFor(500f, 250f, 2f, 5f, 1f))
        // BackSkip: smooth 10 -> floor(log2(8)-.5)=2 -> clamp 2
        assertEquals(2, GlassVisuals.backSkipOf(500f, 250f, 10f, 1f, 1f, 1f))
        assertEquals(1, GlassVisuals.backSkipOf(500f, 250f, 4f, 1f, 1f, 1f))
        assertEquals(0, GlassVisuals.backSkipOf(500f, 250f, 10f, 0.89f, 1f, 1f))
        assertEquals(0, GlassVisuals.backSkipOf(500f, 250f, 0f, 1f, 1f, 1f))
    }


    @Test
    fun glassLightAndMirrorConstantsMatchEnginePresets() {
        val l = GlassLight.Default
        assertEquals(0.3f, l.strength, 0f)
        assertEquals(0.16f, l.strengthDark, 0f)
        assertEquals(0.9f, l.size, 0f)
        assertEquals(36f, l.radiusFor(10f), 0f)
        assertEquals(90f, l.radiusFor(100f), 0f)
        assertEquals(180f, l.radiusFor(500f), 0f)
        assertEquals(0.24f, l.rise, 0f)
        assertEquals(0.2f, l.riseBounce, 0f)
        assertEquals(0.42f, l.fade, 0f)
        val m = GlassMirror.Default
        assertEquals(24f, m.reachFor(10f), 0f)
        assertEquals(55f, m.reachFor(100f), 0f)
        assertEquals(96f, m.reachFor(500f), 0f)
        val (near, mid, far) = m.seenShares()
        assertEquals(1f, near + mid + far, 1e-5f)
        assertEquals(0.25f, near, 1e-4f)
        assertEquals(0.35f, mid, 1e-4f)
        assertEquals(0.4f, far, 1e-4f)
        assertEquals(1.8f, m.gain, 0f)
        assertEquals(0.65f, m.dim, 0f)
    }

}