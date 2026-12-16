package cn.edu.haust.campusassistant.ui.screen.home

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 地图标签引擎的回归测试 —— 守 `KaiyuanMap.tsx:21-28, 205-254, 583-588` 的判定逻辑。
 *
 * 这些判定出错时**没有任何报错**：标签要么凭空消失，要么糊成一团压住工具栏。
 * 所以必须用纯函数单测锁住：
 *   1. 关键地标在默认缩放可见
 *   2. 非关键建筑要放大到 `DETAIL_ZOOM` 才出现
 *   3. 碰撞盒真的会裁掉重叠标签（但选中项永远显示）
 *   4. 顶部两块固定占位区不被标签压住
 *   5. 优先级排序：选中 > 关键地标（按名单顺序）> 其他
 */
class CampusMapLabelsTest {

    private fun label(
        id: String,
        name: String,
        x: Float = 500f,
        y: Float = 900f,
        w: Float = 120f,
        h: Float = 48f,
    ) = CampusMapLabels.LabelInput(id, name, x, y, w, h)

    // ── 常量 ──────────────────────────────────────────────────────────────

    @Test
    fun `key landmark order matches the reference 41 entries`() {
        // KaiyuanMap.tsx:24-36（v0.3.4）—— 顺序即优先级，不能改
        assertEquals(41, CampusMapLabels.KEY_LANDMARK_ORDER.size)
        assertEquals("图书馆", CampusMapLabels.KEY_LANDMARK_ORDER.first())
        // 开元核心地标段以三座校门收尾
        assertEquals("开元校区西门", CampusMapLabels.KEY_LANDMARK_ORDER[24])
        // 西苑段以「西苑南院南门」收尾
        assertEquals("西苑南院南门", CampusMapLabels.KEY_LANDMARK_ORDER.last())
        // 三座开元校门在名单里（它们是 POI 不是建筑）
        assertTrue(CampusMapLabels.KEY_LANDMARK_NAMES.contains("开元校区北门"))
        assertTrue(CampusMapLabels.KEY_LANDMARK_NAMES.contains("开元校区小北门"))
        // v0.3.4 新增的开元地标
        assertTrue(CampusMapLabels.KEY_LANDMARK_NAMES.contains("新体育馆"))
        assertTrue(CampusMapLabels.KEY_LANDMARK_NAMES.contains("龙门实验室"))
        assertTrue(CampusMapLabels.KEY_LANDMARK_NAMES.contains("嘉园17号楼"))
        // 西苑核心地标
        assertTrue(CampusMapLabels.KEY_LANDMARK_NAMES.contains("10号楼"))
        assertTrue(CampusMapLabels.KEY_LANDMARK_NAMES.contains("南九音乐厅"))
        assertTrue(CampusMapLabels.KEY_LANDMARK_NAMES.contains("中国轴承陈列馆"))
        assertTrue(CampusMapLabels.KEY_LANDMARK_NAMES.contains("南院食堂（南苑餐厅）"))
        assertEquals(16.2, CampusMapLabels.DETAIL_ZOOM, 0.0001)
    }

    @Test
    fun `estimateLabelWidth follows the css character widths`() {
        // 基数 22 + 每个中文 11：「图书馆」= 22 + 33 = 55
        assertEquals(55, CampusMapLabels.estimateLabelWidth("图书馆", null))
        // 带徽标：+12 基数，徽标中文每个 9.5 → 55 + 12 + 19 = 86
        assertEquals(86, CampusMapLabels.estimateLabelWidth("图书馆", "空闲"))
        // 西文 6.5：「abcd」= 22 + 26 = 48
        assertEquals(48, CampusMapLabels.estimateLabelWidth("abcd", null))
        // ceil：22 + 6.5 = 28.5 → 29
        assertEquals(29, CampusMapLabels.estimateLabelWidth("a", null))
    }

    // ── 优先级 ────────────────────────────────────────────────────────────

    @Test
    fun `priority ranks selection above key landmarks above the rest`() {
        assertEquals(1000, CampusMapLabels.priorityOf("随便一栋", isSelected = true))
        assertEquals(500, CampusMapLabels.priorityOf("图书馆", isSelected = false))
        assertEquals(499, CampusMapLabels.priorityOf("公教1教学楼", isSelected = false))
        assertEquals(0, CampusMapLabels.priorityOf("嘉园2号楼", isSelected = false))
    }

    // ── 可见性 ────────────────────────────────────────────────────────────

    @Test
    fun `key landmarks show at overview zoom`() {
        val placements = CampusMapLabels.layout(
            inputs = listOf(label("1", "图书馆", y = 900f)),
            viewportWidth = 1080f,
            viewportHeight = 2400f,
            bottomSafePx = 300f,
            zoom = 15.4,
            alwaysVisible = false,
            selectedId = null,
        )
        assertTrue(placements.single().visible)
    }

    @Test
    fun `ordinary buildings stay hidden until detail zoom`() {
        val input = label("1", "嘉园2号楼", y = 900f)
        val overview = CampusMapLabels.layout(
            listOf(input), 1080f, 2400f, 300f, zoom = 15.4,
            alwaysVisible = false, selectedId = null,
        )
        assertFalse(overview.single().visible)

        val detail = CampusMapLabels.layout(
            listOf(input), 1080f, 2400f, 300f, zoom = 16.2,
            alwaysVisible = false, selectedId = null,
        )
        assertTrue(detail.single().visible)
    }

    @Test
    fun `alwaysVisible forces labels on but they still occupy space`() {
        val placements = CampusMapLabels.layout(
            inputs = listOf(
                label("1", "嘉园2号楼", x = 500f, y = 900f),
                label("2", "嘉园3号楼", x = 500f, y = 900f),   // 完全重叠
            ),
            viewportWidth = 1080f,
            viewportHeight = 2400f,
            bottomSafePx = 0f,
            zoom = 15.4,
            alwaysVisible = true,
            selectedId = null,
        )
        // 第一个占位，第二个被碰撞裁掉
        assertTrue(placements[0].visible)
        assertFalse(placements[1].visible)
    }

    @Test
    fun `selected label bypasses collision and viewport checks`() {
        // 选中项即使被别的标签压住 / 在视口外，也必须显示
        val placements = CampusMapLabels.layout(
            inputs = listOf(
                label("other", "图书馆", x = 500f, y = 900f),
                label("sel", "嘉园2号楼", x = 9999f, y = 9999f),
            ),
            viewportWidth = 1080f,
            viewportHeight = 2400f,
            bottomSafePx = 0f,
            zoom = 15.4,
            alwaysVisible = false,
            selectedId = "sel",
        )
        val sel = placements.first { it.label.id == "sel" }
        assertTrue(sel.visible)
    }

    @Test
    fun `initial occupied rects block the top right toolbar and top left pill`() {
        // 右上角工具列占位：x 在 [w-62d, w]，y 在 [0, 168d]
        val placements = CampusMapLabels.layout(
            inputs = listOf(label("1", "图书馆", x = 1040f, y = 60f)),
            viewportWidth = 1080f,
            viewportHeight = 2400f,
            bottomSafePx = 0f,
            zoom = 15.4,
            alwaysVisible = false,
            selectedId = null,
            initialOccupied = CampusMapLabels.defaultOccupied(1080f, 1f),
        )
        assertFalse(placements.single().visible)
    }

    @Test
    fun `labels below the visible bottom are hidden`() {
        // visibleBottom = max(120, h - bottomSafe - 12) = 2400-300-12 = 2088
        val placements = CampusMapLabels.layout(
            inputs = listOf(label("1", "图书馆", x = 500f, y = 2200f)),
            viewportWidth = 1080f,
            viewportHeight = 2400f,
            bottomSafePx = 300f,
            zoom = 15.4,
            alwaysVisible = false,
            selectedId = null,
        )
        assertFalse(placements.single().visible)
    }

    @Test
    fun `tiny viewport yields no visible labels`() {
        val placements = CampusMapLabels.layout(
            inputs = listOf(label("1", "图书馆")),
            viewportWidth = 0f,
            viewportHeight = 0f,
            bottomSafePx = 0f,
            zoom = 16.5,
            alwaysVisible = true,
            selectedId = null,
        )
        assertFalse(placements.single().visible)
    }

    // ── 命中 ──────────────────────────────────────────────────────────────

    @Test
    fun `hit test picks the topmost visible label`() {
        val placements = CampusMapLabels.layout(
            inputs = listOf(
                label("1", "图书馆", x = 500f, y = 900f),
                label("2", "公教1教学楼", x = 520f, y = 905f),  // 与第一块重叠
            ),
            viewportWidth = 1080f,
            viewportHeight = 2400f,
            bottomSafePx = 0f,
            zoom = 16.5,
            alwaysVisible = true,
            selectedId = null,
        )
        // 两个中只有第一个可见（第二个被碰撞裁掉），命中应指向它
        val hit = CampusMapLabels.hitTest(placements, 500f, 900f)
        assertNotNull(hit)
        assertEquals("1", hit!!.label.id)
    }

    @Test
    fun `hit test misses invisible labels and returns null`() {
        val placements = CampusMapLabels.layout(
            inputs = listOf(label("1", "嘉园2号楼", x = 500f, y = 900f)),
            viewportWidth = 1080f,
            viewportHeight = 2400f,
            bottomSafePx = 0f,
            zoom = 15.4,
            alwaysVisible = false,
            selectedId = null,
        )
        assertNull(CampusMapLabels.hitTest(placements, 500f, 900f))
        // 可见区域外
        assertNull(CampusMapLabels.hitTest(placements, 20f, 20f))
    }

    // ── 安全区 ────────────────────────────────────────────────────────────

    @Test
    fun `safe pad bottom clamps to the viewport fraction`() {
        assertEquals(0f, CampusMapLabels.safePadBottom(-10f, 2400f, 0.65f), 0.01f)
        assertEquals(220f, CampusMapLabels.safePadBottom(220f, 2400f, 0.65f), 0.01f)
        // 1560 = floor(2400 * 0.65)
        assertEquals(1560f, CampusMapLabels.safePadBottom(5000f, 2400f, 0.65f), 0.01f)
    }
}
