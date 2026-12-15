package cn.edu.haust.campusassistant.ui.screen.home

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 地图 → UI 模型适配层的单测。
 *
 * ## 测什么
 * 1. **分类映射完整**：GeoJSON 的 category 字符串全部能落到产品枚举，不能漏
 * 2. **徽标回退**：`badge` 为空时 UI 要能拿到中文名
 * 3. **搜索**：大小写不敏感、能按分类词搜、空查询返回空、结果数量有上限
 * 4. **默认焦点**：优先图书馆，其次地标，最后第一栋
 */
class HomeMapAdapterTest {

    private fun building(
        id: String = "b1",
        name: String = "图书馆",
        category: String = "library",
    ) = CampusMapData.Building(
        id = id,
        name = name,
        category = category,
        height = 34f,
        center = 112.4145 to 34.6085,
        polygon = listOf(112.414 to 34.608, 112.415 to 34.608, 112.415 to 34.609),
    )

    // ── 分类映射 ──────────────────────────────────────────────────────────

    @Test
    fun `every geojson category maps to a product category`() {
        assertEquals(HomePlaceCategory.TEACHING, HomeMapAdapter.categoryOf("teaching"))
        assertEquals(HomePlaceCategory.DORM, HomeMapAdapter.categoryOf("dorm"))
        assertEquals(HomePlaceCategory.CANTEEN, HomeMapAdapter.categoryOf("dining"))
        assertEquals(HomePlaceCategory.CHARGER, HomeMapAdapter.categoryOf("charger"))
        assertEquals(HomePlaceCategory.EXPRESS, HomeMapAdapter.categoryOf("express"))
        assertEquals(HomePlaceCategory.BATH, HomeMapAdapter.categoryOf("bath"))
        // 参考站还有 lab/library/sports/admin/gate，统一归 OTHER
        listOf("lab", "library", "sports", "admin", "gate", "other", "unknown")
            .forEach { assertEquals(HomePlaceCategory.OTHER, HomeMapAdapter.categoryOf(it)) }
    }

    @Test
    fun `badge labels are non empty for every category`() {
        HomePlaceCategory.entries.forEach { c ->
            assertTrue(
                "category $c should have a Chinese badge",
                HomeMapAdapter.badgeOf(c).isNotBlank(),
            )
        }
    }

    // ── 模型转换 ──────────────────────────────────────────────────────────

    @Test
    fun `toPlace carries id name center and category`() {
        val b = building(id = "r-100", name = "公教1教学楼", category = "teaching")
        val place = HomeMapAdapter.toPlace(b)

        assertEquals("r-100", place.id)
        assertEquals("公教1教学楼", place.name)
        assertEquals(HomePlaceCategory.TEACHING, place.category)
        assertEquals("教学楼", place.badge)
        assertEquals(b.center, place.center)
        // desc 由调用方补，适配层留空（对应 Home.tsx:867 的条件渲染）
        assertEquals("", place.desc)
    }

    @Test
    fun `toSearchResult carries lightweight fields only`() {
        val b = building(id = "r-101", name = "菁园餐厅", category = "dining")
        val r = HomeMapAdapter.toSearchResult(b)

        assertEquals("r-101", r.id)
        assertEquals("菁园餐厅", r.name)
        assertEquals("餐厅", r.badge)
        assertEquals(HomePlaceCategory.CANTEEN, r.category)
    }

    // ── 搜索 ──────────────────────────────────────────────────────────────

    private val sample = listOf(
        building("r-1", "图书馆", "library"),
        building("r-2", "公教1教学楼", "teaching"),
        building("r-3", "菁园餐厅", "dining"),
        building("r-4", "嘉园4号楼", "dorm"),
    )

    @Test
    fun `search is case insensitive and matches substring`() {
        val results = HomeMapAdapter.search(sample, "公教")
        assertEquals(1, results.size)
        assertEquals("公教1教学楼", results.single().name)
    }

    @Test
    fun `search matches category label`() {
        // 用户可能搜「餐厅」而不是具体餐厅名
        val results = HomeMapAdapter.search(sample, "餐厅")
        assertTrue(results.any { it.name == "菁园餐厅" })
    }

    @Test
    fun `search returns empty for blank query`() {
        assertTrue(HomeMapAdapter.search(sample, "").isEmpty())
        assertTrue(HomeMapAdapter.search(sample, "   ").isEmpty())
    }

    @Test
    fun `search returns empty when nothing matches`() {
        assertTrue(HomeMapAdapter.search(sample, "不存在的东西").isEmpty())
    }

    @Test
    fun `search caps at eight results`() {
        val many = (1..30).map { building("r-$it", "教学楼$it", "teaching") }
        val results = HomeMapAdapter.search(many, "教学楼")
        assertEquals(8, results.size)
    }

    // ── 查找与默认焦点 ────────────────────────────────────────────────────

    @Test
    fun `findPlace returns matching place or null`() {
        assertNotNull(HomeMapAdapter.findPlace(sample, "r-1"))
        assertEquals("图书馆", HomeMapAdapter.findPlace(sample, "r-1")?.name)
        assertNull(HomeMapAdapter.findPlace(sample, "no-such-id"))
    }

    @Test
    fun `defaultFocus prefers library`() {
        val focus = HomeMapAdapter.defaultFocus(sample)
        assertEquals("图书馆", focus?.name)
    }

    @Test
    fun `defaultFocus falls back to first key landmark`() {
        val noLibrary = listOf(
            building("r-x", "随便一栋", "other"),
            building("r-y", "公教3教学楼", "teaching"),
        )
        val focus = HomeMapAdapter.defaultFocus(noLibrary)
        assertEquals("公教3教学楼", focus?.name)
    }

    @Test
    fun `defaultFocus falls back to first building when nothing matches`() {
        val plain = listOf(building("r-z", "无名称建筑", "other"))
        assertEquals("无名称建筑", HomeMapAdapter.defaultFocus(plain)?.name)
    }

    @Test
    fun `defaultFocus returns null for empty list`() {
        assertNull(HomeMapAdapter.defaultFocus(emptyList()))
    }
}
