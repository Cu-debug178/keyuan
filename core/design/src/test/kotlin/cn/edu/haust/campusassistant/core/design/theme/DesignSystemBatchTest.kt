package cn.edu.haust.campusassistant.core.design.theme

import androidx.compose.ui.graphics.toArgb
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import cn.edu.haust.campusassistant.core.design.token.CCColor
import cn.edu.haust.campusassistant.core.design.token.CCDarkColor
import cn.edu.haust.campusassistant.core.design.token.CCShadow

/**
 * P2 第五批设计系统回归（DS-02..DS-17）。
 *
 * 每条断言都对应一个**具体缺陷**，不是「颜色不是 null」这种废话：
 * 把缺陷修回去（例如把深色焦点卡装饰层关掉、把阴影色改回旧值），
 * 对应测试就会失败。
 */
class DesignSystemBatchTest {

    // ── DS-10：阴影 token 必须精确等于 tokens.css ─────────────────────

    @Test
    fun `DS-10 wash shadow is rgba 82,79,208,0_28`() {
        // rgba(82,79,208,.28)：0.28 × 255 ≈ 71 = 0x47
        assertEquals(0x47524FD0.toInt(), CCShadow.WashColor.toArgb())
        assertEquals(0.28f, CCShadow.WashColor.alpha, 0.01f)
    }

    @Test
    fun `DS-10 iris shadow is rgba 85,72,217,0_34`() {
        assertEquals(0x575548D9.toInt(), CCShadow.IrisColor.toArgb())
        assertEquals(0.34f, CCShadow.IrisColor.alpha, 0.01f)
    }

    @Test
    fun `DS-10 focus and iris shadow switch with dark`() {
        assertEquals(CCShadow.WashColor, GlassVisuals.focusShadowColor(dark = false))
        assertEquals(CCShadow.WashDarkColor, GlassVisuals.focusShadowColor(dark = true))
        assertEquals(CCShadow.IrisColor, GlassVisuals.irisShadowColor(dark = false))
        assertEquals(CCShadow.IrisFloatColor, GlassVisuals.irisShadowColor(dark = true))
    }

    // ── DS-04：深色焦点卡 ─────────────────────────────────────────────

    @Test
    fun `DS-04 dark focus card keeps decorations and uses tokens_121_122 gradient`() {
        assertTrue("深色焦点卡必须保留装饰层（此前被 !dark 关掉）", GlassVisuals.focusCardDecorations(dark = true))
        assertTrue(GlassVisuals.focusCardDecorations(dark = false))
        assertEquals(
            listOf(CCDarkColor.WashTop, CCDarkColor.WashBottom),
            GlassVisuals.focusCardGradient(dark = true),
        )
        assertEquals(
            listOf(CCColor.WashTop, CCColor.WashBottom),
            GlassVisuals.focusCardGradient(dark = false),
        )
        // tokens.css dark: --ik-wash-top #373789 / --ik-wash-bottom #534da8
        assertEquals(0xFF373789.toInt(), CCDarkColor.WashTop.toArgb())
        assertEquals(0xFF534DA8.toInt(), CCDarkColor.WashBottom.toArgb())
    }

    // ── DS-13：开关颜色 ───────────────────────────────────────────────

    @Test
    fun `DS-13 switch track uses ag switch tokens`() {
        // 浅关 rgba(148,163,184,.34) → 0x57
        assertEquals(0x5794A3B8.toInt(), GlassVisuals.switchTrack(checked = false, dark = false).toArgb())
        // 浅开 #546fc6
        assertEquals(0xFF546FC6.toInt(), GlassVisuals.switchTrack(checked = true, dark = false).toArgb())
        // 深关 rgba(255,255,255,.16) → 0x29
        assertEquals(0x29FFFFFF.toInt(), GlassVisuals.switchTrack(checked = false, dark = true).toArgb())
        // 深开 #5b78c7
        assertEquals(0xFF5B78C7.toInt(), GlassVisuals.switchTrack(checked = true, dark = true).toArgb())
    }

    @Test
    fun `DS-13 switch glow and inner highlight only when checked`() {
        assertEquals(null, GlassVisuals.switchGlow(checked = false, dark = false))
        assertNotEquals(null, GlassVisuals.switchGlow(checked = true, dark = false))
        assertEquals(null, GlassVisuals.switchInnerHighlight(checked = false))
        assertEquals(0x3DFFFFFF.toInt(), GlassVisuals.switchInnerHighlight(checked = true)!!.toArgb())
    }

    // ── DS-12：通知圆点 ───────────────────────────────────────────────

    @Test
    fun `DS-12 notice dot geometry and read state`() {
        assertEquals(6, GlassVisuals.noticeDotSizeDp)
        assertEquals(8, GlassVisuals.noticeDotTopDp)
        assertEquals(0f, GlassVisuals.noticeDotAlpha(read = true), 0f)
        assertEquals(1f, GlassVisuals.noticeDotAlpha(read = false), 0f)
        // 浅色 #2549e5 / 深色 --brand #8f85ff
        assertEquals(0xFF2549E5.toInt(), GlassVisuals.noticeDotColor(dark = false).toArgb())
        assertEquals(0xFF8F85FF.toInt(), GlassVisuals.noticeDotColor(dark = true).toArgb())
    }

    // ── DS-11：页头字号 ───────────────────────────────────────────────

    @Test
    fun `DS-11 app header font sizes match app-glass-kit`() {
        // 1.24rem / 1.65rem / 0.78rem，根字号 16px
        assertEquals(19.8f, GlassVisuals.headerTitleSp, 0.01f)
        assertEquals(26.4f, GlassVisuals.headerTitleRootSp, 0.01f)
        assertEquals(12.5f, GlassVisuals.headerSubSp, 0.01f)
        // 必须与旧的 DESIGN.md 31sp 不同 —— 这条防止有人「顺手」改回 31
        assertNotEquals(31f, GlassVisuals.headerTitleSp, 0.01f)
    }

    // ── DS-16：CTA / ActionSheet ──────────────────────────────────────

    @Test
    fun `DS-16 cta gradient and text follow ag tokens`() {
        assertEquals(
            listOf(0xE0586CE0.toInt(), 0xEB4254C4.toInt()),
            GlassVisuals.ctaGradient(dark = false).map { it.toArgb() },
        )
        assertEquals(
            listOf(0xA3485C92.toInt(), 0xB82E3C66.toInt()),
            GlassVisuals.ctaGradient(dark = true).map { it.toArgb() },
        )
        assertEquals(0xFFFFFFFF.toInt(), GlassVisuals.ctaTextColor(dark = false).toArgb())
        assertEquals(0xFFF3F6FF.toInt(), GlassVisuals.ctaTextColor(dark = true).toArgb())
        assertEquals(0x38FFFFFF.toInt(), GlassVisuals.ctaBorder.toArgb())
        assertEquals(0x57FFFFFF.toInt(), GlassVisuals.ctaInnerHighlight.toArgb())
        assertEquals(0x75000000.toInt(), GlassVisuals.sheetScrim.toArgb())
    }

    // ── DS-17：画布渐变 ───────────────────────────────────────────────

    @Test
    fun `DS-17 canvas gradient is ground-top to ground at 44 percent`() {
        assertEquals(CCColor.GroundTop to CCColor.Ground, GlassVisuals.canvasGradient(dark = false))
        assertEquals(CCDarkColor.GroundTop to CCDarkColor.Ground, GlassVisuals.canvasGradient(dark = true))
        assertEquals(0.44f, GlassVisuals.CANVAS_GRADIENT_STOP, 0f)
    }

    // ── DS-06：底栏拖拽几何 ───────────────────────────────────────────

    @Test
    fun `DS-06 drag position maps pointer to fractional tab index`() {
        // 底栏宽 400px、4 项：中心点在 200px 处应落在 1.5 附近
        val pos = GlassVisuals.dragPosition(pointerX = 200f, barLeft = 0f, barWidth = 400f, count = 4)
        assertEquals(1.5f, pos, 0.1f)
        // 越界被 clamp
        assertEquals(0f, GlassVisuals.dragPosition(pointerX = -50f, barLeft = 0f, barWidth = 400f, count = 4), 0f)
        assertEquals(3f, GlassVisuals.dragPosition(pointerX = 500f, barLeft = 0f, barWidth = 400f, count = 4), 0f)
    }

    @Test
    fun `DS-06 drag start threshold requires 10px and horizontal dominance`() {
        assertFalse(GlassVisuals.dragStarted(dx = 8f, dy = 0f))
        assertFalse(GlassVisuals.dragStarted(dx = 20f, dy = 30f))
        assertTrue(GlassVisuals.dragStarted(dx = 20f, dy = 5f))
    }

    @Test
    fun `DS-06 drag target uses round then 24px flick`() {
        // 停在 1.4 → 1
        assertEquals(1, GlassVisuals.dragTargetIndex(lastPos = 1.4f, startIndex = 0, dx = 30f, count = 4))
        // 停在起点但位移 ≥24 → 相邻一页
        assertEquals(1, GlassVisuals.dragTargetIndex(lastPos = 0f, startIndex = 0, dx = 30f, count = 4))
        assertEquals(0, GlassVisuals.dragTargetIndex(lastPos = 0f, startIndex = 0, dx = 12f, count = 4))
        // 越界 clamp
        assertEquals(0, GlassVisuals.dragTargetIndex(lastPos = 0f, startIndex = 0, dx = -40f, count = 4))
        assertEquals(3, GlassVisuals.dragTargetIndex(lastPos = 3f, startIndex = 3, dx = 40f, count = 4))
    }

    // ── DS-03：深色状态色 ─────────────────────────────────────────────

    @Test
    fun `DS-03 dark status text colors are the bright variants`() {
        assertEquals(0xFF34C759.toInt(), CCDarkColor.AvailableText.toArgb())
        assertEquals(0xFFFF9500.toInt(), CCDarkColor.ChargingText.toArgb())
        assertEquals(0xFFFF3B30.toInt(), CCDarkColor.FaultText.toArgb())
        // 浅色档保持深一档的值（白底上用）
        assertEquals(0xFF248A3D.toInt(), CCColor.AvailableText.toArgb())
        assertEquals(0xFFC93400.toInt(), CCColor.ChargingText.toArgb())
    }

    // ── DS-15：深色胶囊 ───────────────────────────────────────────────

    @Test
    fun `DS-15 dark dock capsule tokens`() {
        // rgba(28,28,36,.78) → alpha 0.78 × 255 ≈ 199 = 0xC7
        assertEquals(0xC71C1C24.toInt(), CCDarkColor.DockCapsuleBg.toArgb())
        // border rgba(255,255,255,.18) → 0x2E
        assertEquals(0x2EFFFFFF.toInt(), CCDarkColor.DockCapsuleBorder.toArgb())
        // shadow rgba(0,0,0,.45) → 0x73
        assertEquals(0x73000000.toInt(), CCDarkColor.DockCapsuleShadow.toArgb())
        assertEquals(0x38FFFFFF.toInt(), GlassVisuals.capsuleInnerHighlight.toArgb())
    }
}
