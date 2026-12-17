package cn.edu.haust.campusassistant.ui.screen.home

import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * 首页两态几何的回归测试。
 *
 * 守的是第 2 批已经犯过的一组错误（数值全部照 CSS 逐条核对）：
 *
 * | 元素 | 曾经的错误值 | 正确值 | CSS 依据 |
 * |---|---|---|---|
 * | 抽屉关闭位移 | `(1-progress) * height` 之外还加了 safe+28 | 恰好一屏高度 | `.home-sheet-wrap` app.css:3436 |
 * | 顶栏位移 | `-120px` | `-56px` | `.home-map-topbar.is-pushed` app.css:3022 |
 * | 底卡位移 | `+200px` | `+28px` | `.home-map-dock.is-hidden` app.css:3242 |
 *
 * 另守两条容易混淆的：
 * - **抽屉与底栏的位移公式不同**：`.mobile-nav.in-sub` 用 `100% + safe + 28px`，
 *   但那是底栏。抽屉是 `position:fixed; inset:0; height:100dvh`，`100%` 即整屏。
 * - **底卡必须让开底栏**：`.home-map-dock` 的 `bottom` 是 `calc(nav-h + safe + 14px)`，
 *   漏掉会让 POI 胶囊压在玻璃底栏上（实测出现过）。
 */
class HomeSheetGeometryTest {
    @org.junit.Test
    fun collapsedSheetOnlyTakesAnUpwardVerticalSwipe() {
        org.junit.Assert.assertTrue(HomeSheetGeometry.startsOpening(8f, -46f))
        org.junit.Assert.assertFalse(HomeSheetGeometry.startsOpening(64f, -20f))
        org.junit.Assert.assertFalse(HomeSheetGeometry.startsOpening(0f, 30f))
    }

    @Test
    fun `sheet closed translation equals one full viewport`() {
        val h = 2400f
        // progress=0 → 整块面板下移恰好一屏，完全出屏
        assertEquals(2400f, HomeSheetGeometry.sheetTranslationY(0f, h), 0.01f)
    }

    @Test
    fun `sheet open translation is zero`() {
        assertEquals(0f, HomeSheetGeometry.sheetTranslationY(1f, 2400f), 0.01f)
    }

    @Test
    fun `sheet translation is linear in progress`() {
        val h = 2000f
        assertEquals(1000f, HomeSheetGeometry.sheetTranslationY(0.5f, h), 0.01f)
        assertEquals(500f, HomeSheetGeometry.sheetTranslationY(0.75f, h), 0.01f)
    }

    @Test
    fun `topbar moves up exactly 56px when sheet opens`() {
        // `.home-map-topbar.is-pushed { transform: translate3d(0,-56px,0) }`
        assertEquals(-56f, HomeSheetGeometry.topBarTranslationY(1f), 0.01f)
        assertEquals(0f, HomeSheetGeometry.topBarTranslationY(0f), 0.01f)
        // 不得是曾经的 -120
        assertEquals(-28f, HomeSheetGeometry.topBarTranslationY(0.5f), 0.01f)
    }

    @Test
    fun `topbar fades out when sheet opens`() {
        assertEquals(1f, HomeSheetGeometry.topBarAlpha(0f), 0.001f)
        assertEquals(0f, HomeSheetGeometry.topBarAlpha(1f), 0.001f)
    }

    @Test
    fun `dock sinks exactly 28px when sheet opens`() {
        // `.home-map-dock.is-hidden { transform: translate3d(0,28px,0) }`
        assertEquals(28f, HomeSheetGeometry.dockTranslationY(1f), 0.01f)
        assertEquals(0f, HomeSheetGeometry.dockTranslationY(0f), 0.01f)
        // 不得是曾经的 +200
        assertEquals(14f, HomeSheetGeometry.dockTranslationY(0.5f), 0.01f)
    }

    @Test
    fun `dock fades out when sheet opens`() {
        assertEquals(1f, HomeSheetGeometry.dockAlpha(0f), 0.001f)
        assertEquals(0f, HomeSheetGeometry.dockAlpha(1f), 0.001f)
    }

    @Test
    fun `alpha is clamped outside 0-1`() {
        // 防御：动画过冲时不应产生负透明度
        assertEquals(0f, HomeSheetGeometry.topBarAlpha(1.4f), 0.001f)
        assertEquals(1f, HomeSheetGeometry.topBarAlpha(-0.4f), 0.001f)
        assertEquals(0f, HomeSheetGeometry.dockAlpha(2f), 0.001f)
        assertEquals(1f, HomeSheetGeometry.dockAlpha(-1f), 0.001f)
    }

    @Test
    fun `dock sits clear of the bottom tab bar`() {
        // `.home-map-dock { bottom: calc(var(--nav-h) + var(--safe-bottom) + 14px) }`
        // --nav-h=60, +14 → 74（safe 由 navigationBarsPadding 另外承担）
        assertEquals(74, HomeSheetGeometry.DOCK_BOTTOM_INSET_DP)
        // 必须大于底栏自身高度（66dp），否则 POI 胶囊会压在底栏上
        assertEquals(true, HomeSheetGeometry.DOCK_BOTTOM_INSET_DP > 66)
    }

    @Test
    fun `sheet scroll keeps room for the tab bar`() {
        // 底栏 66dp + 26 间隙 + 8 余量 = 100
        assertEquals(100, HomeSheetGeometry.SHEET_SCROLL_BOTTOM_DP)
        assertEquals(true, HomeSheetGeometry.SHEET_SCROLL_BOTTOM_DP > 66)
    }

    @Test
    fun `animation duration matches the css transition`() {
        // `.home-sheet-wrap { transition: transform 340ms var(--ik-spring) }`
        assertEquals(340, HomeSheetGeometry.SHEET_ANIM_MS)
    }

    @Test
    fun `drag close threshold is positive and reachable`() {
        assertEquals(true, HomeSheetGeometry.DRAG_CLOSE_THRESHOLD_PX > 0f)
        // 不能大到用户拖不动
        assertEquals(true, HomeSheetGeometry.DRAG_CLOSE_THRESHOLD_PX < 600f)
    }
}
