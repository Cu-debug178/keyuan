package cn.edu.haust.campusassistant.core.design.theme

import androidx.compose.ui.graphics.toArgb
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * DS-01 回归：液态玻璃两档必须真的影响渲染参数。
 *
 * 缺陷背景：`glassMode` 曾经只是偏好里的死开关 —— 两档存得下、界面读不到，
 * 用户切换后全站外观零变化。本测试锁住「两档的每个视觉参数都不同」，
 * 防止以后有人把分支删回单一路径。
 */
class GlassVisualsTest {

    @Test
    fun `refraction and lite produce different tab bar backgrounds`() {
        val light = GlassVisuals.tabBarBackground(GlassMode.REFRACTION, dark = false)
        val lite = GlassVisuals.tabBarBackground(GlassMode.LITE, dark = false)
        assertNotEquals(light, lite)
        // refraction 沿用 CCGlass.Background（rgba(255,255,255,.72)），lite 为近实心白
        assertNotEquals(light.alpha, lite.alpha)
    }

    @Test
    fun `dark tab bar backgrounds also differ between modes`() {
        assertNotEquals(
            GlassVisuals.tabBarBackground(GlassMode.REFRACTION, dark = true),
            GlassVisuals.tabBarBackground(GlassMode.LITE, dark = true),
        )
    }

    @Test
    fun `refraction draws glow and inner highlight while lite does not`() {
        assertTrue(GlassVisuals.drawsGlow(GlassMode.REFRACTION))
        assertTrue(GlassVisuals.drawsInnerHighlight(GlassMode.REFRACTION))
        assertFalse(GlassVisuals.drawsGlow(GlassMode.LITE))
        assertFalse(GlassVisuals.drawsInnerHighlight(GlassMode.LITE))
    }

    @Test
    fun `segmented track and border differ between modes`() {
        assertNotEquals(
            GlassVisuals.segmentedTrack(GlassMode.REFRACTION, dark = false),
            GlassVisuals.segmentedTrack(GlassMode.LITE, dark = false),
        )
        assertNotEquals(
            GlassVisuals.segmentedBorder(GlassMode.REFRACTION, dark = false),
            GlassVisuals.segmentedBorder(GlassMode.LITE, dark = false),
        )
    }

    @Test
    fun `refraction segmented indicator is a gradient and animates 340ms, lite is flat 160ms`() {
        assertTrue(GlassVisuals.segmentedIndicatorIsGradient(GlassMode.REFRACTION))
        assertFalse(GlassVisuals.segmentedIndicatorIsGradient(GlassMode.LITE))
        assertEquals(340, GlassVisuals.segmentedAnimationMs(GlassMode.REFRACTION))
        assertEquals(160, GlassVisuals.segmentedAnimationMs(GlassMode.LITE))
    }

    @Test
    fun `sheet background and floating cta glow differ between modes`() {
        assertNotEquals(
            GlassVisuals.sheetBackground(GlassMode.REFRACTION, dark = false),
            GlassVisuals.sheetBackground(GlassMode.LITE, dark = false),
        )
        assertTrue(GlassVisuals.ctaGlows(GlassMode.REFRACTION))
        assertFalse(GlassVisuals.ctaGlows(GlassMode.LITE))
    }

    @Test
    fun `DS-16 dark sheet is 92 percent dark surface not light`() {
        // 旧实现深色 sheet 写成 0xF0241A26（偏紫），参考端是 rgba(24,26,33,.92)
        assertEquals(0xEB181A21.toInt(), GlassVisuals.sheetBackground(GlassMode.REFRACTION, dark = true).toArgb())
        assertEquals(0xFA17161C.toInt(), GlassVisuals.sheetBackground(GlassMode.LITE, dark = true).toArgb())
    }
}
