package cn.edu.haust.campusassistant.ui.screen.home

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 校园地图数据：模型校验、投影、命中测试的单测。
 *
 * ## 为什么这些能测、JSON 读取不能测
 * `org.json` 是 Android 平台类，JVM 单测里是空壳（所有方法抛 `"not mocked"`）。
 * 所以架构上把 JSON 读取隔离到 [JsonCampusSource]，[CampusMapData.parse]
 * 变成纯函数 —— 这里用一个手写的 [FakeSource] 喂数据，
 * 覆盖「建模型 + 校验 + 投影 + 命中」全部逻辑。
 *
 * 真实 205 KB assets 的解析由设备/模拟器上的运行验证覆盖（见变更报告）。
 */
class CampusMapDataTest {

    /** 一块 0.02° × 0.02° 的假校园，中心在 (112.41, 34.60)。 */
    private fun fakeSource(
        buildings: List<CampusMapData.Building> = emptyList(),
        roads: List<CampusMapData.Road> = emptyList(),
    ) = object : CampusMapData.CampusSource {
        override val name = "开元校区"
        override val center = 112.41 to 34.60
        override val southWest = 112.40 to 34.59
        override val northEast = 112.42 to 34.61
        override val buildings = buildings
        override val roads = roads
        override val greens = emptyList<CampusMapData.Polygon>()
        override val waters = emptyList<CampusMapData.Polygon>()
        override val surfaces = emptyList<CampusMapData.Polygon>()
    }

    private fun building(
        id: String = "b1",
        name: String = "图书馆",
        category: String = "library",
        height: Float = 34f,
        polygon: List<Pair<Double, Double>> = listOf(
            112.414 to 34.608,
            112.415 to 34.608,
            112.415 to 34.609,
            112.414 to 34.609,
            112.414 to 34.608,
        ),
    ) = CampusMapData.Building(id, name, category, height, 112.4145 to 34.6085, polygon)

    // ── 模型校验 ──────────────────────────────────────────────────────────

    @Test
    fun `parse keeps all buildings and their properties`() {
        val campus = CampusMapData.parse(fakeSource(buildings = listOf(building())))

        assertEquals("开元校区", campus.name)
        val b = campus.buildings.single()
        assertEquals("b1", b.id)
        assertEquals("图书馆", b.name)
        assertEquals("library", b.category)
        assertEquals(34f, b.height, 0.01f)
        // 外环 5 个点（首尾闭合）
        assertEquals(5, b.polygon.size)
    }

    @Test
    fun `parse keeps roads including multiline flattening`() {
        // MultiLineString 在 JsonCampusSource 里已摊平成一条 line；
        // 这里验证 parse 不丢点
        val road = CampusMapData.Road(
            kind = "major",
            line = listOf(112.40 to 34.60, 112.41 to 34.60, 112.42 to 34.60),
        )
        val campus = CampusMapData.parse(fakeSource(roads = listOf(road)))
        assertEquals(1, campus.roads.size)
        assertEquals("major", campus.roads.single().kind)
        assertEquals(3, campus.roads.single().line.size)
    }

    @Test(expected = IllegalArgumentException::class)
    fun `parse rejects reversed longitude bounds`() {
        // 经度顺序颠倒会让整张图左右镜像（很难看出来但确实错了），必须炸
        val bad = object : CampusMapData.CampusSource {
            override val name = "x"
            override val center = 112.41 to 34.60
            override val southWest = 112.42 to 34.59   // 反了
            override val northEast = 112.40 to 34.61
            override val buildings = emptyList<CampusMapData.Building>()
            override val roads = emptyList<CampusMapData.Road>()
            override val greens = emptyList<CampusMapData.Polygon>()
            override val waters = emptyList<CampusMapData.Polygon>()
            override val surfaces = emptyList<CampusMapData.Polygon>()
        }
        CampusMapData.parse(bad)
    }

    @Test(expected = IllegalArgumentException::class)
    fun `parse rejects reversed latitude bounds`() {
        val bad = object : CampusMapData.CampusSource {
            override val name = "x"
            override val center = 112.41 to 34.60
            override val southWest = 112.40 to 34.61   // 反了
            override val northEast = 112.42 to 34.59
            override val buildings = emptyList<CampusMapData.Building>()
            override val roads = emptyList<CampusMapData.Road>()
            override val greens = emptyList<CampusMapData.Polygon>()
            override val waters = emptyList<CampusMapData.Polygon>()
            override val surfaces = emptyList<CampusMapData.Polygon>()
        }
        CampusMapData.parse(bad)
    }

    @Test(expected = IllegalArgumentException::class)
    fun `parse rejects building with fewer than three vertices`() {
        // 2 个点画不出多边形，会在 Canvas 上变成一条线
        CampusMapData.parse(
            fakeSource(buildings = listOf(building(polygon = listOf(112.40 to 34.60, 112.41 to 34.60))))
        )
    }

    // ── 投影 ──────────────────────────────────────────────────────────────

    @Test
    fun `project maps southwest corner to bottom left`() {
        val bounds = (112.40 to 34.59) to (112.42 to 34.61)
        val (x, y) = CampusMapData.project(112.40, 34.59, bounds)
        assertEquals("x at west edge", 0f, x, 0.001f)
        // 西南角是最南，屏幕上排在最下方 → y = 1
        assertEquals("y at south edge", 1f, y, 0.001f)
    }

    @Test
    fun `project maps northeast corner to top right`() {
        val bounds = (112.40 to 34.59) to (112.42 to 34.61)
        val (x, y) = CampusMapData.project(112.42, 34.61, bounds)
        assertEquals("x at east edge", 1f, x, 0.001f)
        assertEquals("y at north edge", 0f, y, 0.001f)
    }

    @Test
    fun `project center lands in the middle`() {
        val bounds = (112.40 to 34.59) to (112.42 to 34.61)
        val (x, y) = CampusMapData.project(112.41, 34.60, bounds)
        assertEquals(0.5f, x, 0.001f)
        assertEquals(0.5f, y, 0.001f)
    }

    @Test
    fun `latitude increases means y decreases`() {
        // 屏幕 y 向下：纬度越高（越北）越靠上
        val bounds = (112.40 to 34.59) to (112.42 to 34.61)
        val (_, yNorth) = CampusMapData.project(112.41, 34.605, bounds)
        val (_, ySouth) = CampusMapData.project(112.41, 34.595, bounds)
        assertTrue("north should be above south", yNorth < ySouth)
    }

    @Test
    fun `projectAll scales to canvas size`() {
        val bounds = (112.40 to 34.59) to (112.42 to 34.61)
        val pts = CampusMapData.projectAll(
            listOf(112.40 to 34.59, 112.42 to 34.61),
            bounds, width = 1000f, height = 800f,
        )
        assertEquals(0f, pts[0].first, 0.01f)
        assertEquals(800f, pts[0].second, 0.01f)
        assertEquals(1000f, pts[1].first, 0.01f)
        assertEquals(0f, pts[1].second, 0.01f)
    }

    // ── 多边形命中 ────────────────────────────────────────────────────────

    @Test
    fun `contains returns true for interior point`() {
        val square = listOf(0f to 0f, 10f to 0f, 10f to 10f, 0f to 10f)
        assertTrue(CampusMapData.contains(square, 5f, 5f))
    }

    @Test
    fun `contains returns false for exterior point`() {
        val square = listOf(0f to 0f, 10f to 0f, 10f to 10f, 0f to 10f)
        assertFalse(CampusMapData.contains(square, 15f, 5f))
        assertFalse(CampusMapData.contains(square, 5f, 15f))
        assertFalse(CampusMapData.contains(square, -1f, -1f))
    }

    @Test
    fun `contains handles concave polygon`() {
        // L 形：右下角挖空
        val l = listOf(
            0f to 0f, 10f to 0f, 10f to 4f, 4f to 4f, 4f to 10f, 0f to 10f,
        )
        assertTrue("inside the vertical bar", CampusMapData.contains(l, 2f, 8f))
        assertTrue("inside the horizontal bar", CampusMapData.contains(l, 8f, 2f))
        assertFalse("inside the notch", CampusMapData.contains(l, 8f, 8f))
    }

    @Test
    fun `contains returns false for degenerate polygon`() {
        assertFalse(CampusMapData.contains(emptyList(), 1f, 1f))
        assertFalse(CampusMapData.contains(listOf(0f to 0f, 1f to 1f), 0.5f, 0.5f))
    }

    // ── 分类标签 ──────────────────────────────────────────────────────────

    @Test
    fun `category labels cover every known category`() {
        listOf("teaching", "lab", "library", "dining", "sports", "bath", "dorm", "charger")
            .forEach { c ->
                assertTrue(
                    "category '$c' should have a Chinese label",
                    CampusMapData.categoryLabel(c) != "校园",
                )
            }
    }

    @Test
    fun `unknown category label falls back to campus`() {
        assertEquals("校园", CampusMapData.categoryLabel("no-such-category"))
    }

    @Test
    fun `key landmark list is non empty and contains library`() {
        assertTrue(CampusMapData.KEY_LANDMARKS.size >= 10)
        assertTrue(CampusMapData.KEY_LANDMARKS.contains("图书馆"))
    }

    // ── 距离 ──────────────────────────────────────────────────────────────

    @Test
    fun `distanceSqToSegment measures perpendicular distance`() {
        // 点 (5,5) 到线段 (0,0)-(10,0) 的垂距 = 5，平方 = 25
        val d = CampusMapData.distanceSqToSegment(5f, 5f, 0f, 0f, 10f, 0f)
        assertEquals(25f, d, 0.01f)
    }

    @Test
    fun `distanceSqToSegment clamps to endpoints`() {
        // 点 (-5,0) 到线段 (0,0)-(10,0)：最近点是端点，距离 5
        val d = CampusMapData.distanceSqToSegment(-5f, 0f, 0f, 0f, 10f, 0f)
        assertEquals(25f, d, 0.01f)
    }

    @Test
    fun `distanceSqToSegment handles degenerate segment`() {
        val d = CampusMapData.distanceSqToSegment(3f, 4f, 0f, 0f, 0f, 0f)
        assertEquals(25f, d, 0.01f)
    }

    @Test
    fun `screenBounds returns tight box`() {
        val box = CampusMapData.screenBounds(listOf(1f to 2f, 5f to 0f, 3f to 8f))
        assertEquals(1f, box[0], 0.01f)   // minX
        assertEquals(0f, box[1], 0.01f)   // minY
        assertEquals(5f, box[2], 0.01f)   // maxX
        assertEquals(8f, box[3], 0.01f)   // maxY
    }
}
