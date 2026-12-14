package top.qianze.campus.ui.screen.home

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import top.qianze.campus.core.model.Station

/**
 * 地图 POI 数据层回归测试 —— 守 `campus-map.ts:5-260` 与 `Home.tsx:298-322`。
 *
 * 守的四个真实缺陷：
 * 1. **POI 条数不全**：旧版只有 5 快递 + 3 澡堂。参考站还有 3 座校门、3 处失物招领、
 *    2 个服务大厅，共 16 条（且全部能进搜索、能选中）。
 * 2. **校门丢了颜色**：`HomePlaceCategory` 把 gate/library/sports 塌成 OTHER，
 *    但地图标签圆点必须按 GeoJSON 原始分类着色 —— `gate` 是蓝色。
 * 3. **搜索只搜建筑**：旧 `HomeMapAdapter.search` 只吃 `CampusMapData.Building`，
 *    校门/失物招领/充电站都搜不到。
 * 4. **`context` 建筑混进地图**：公教连廊等 `context:true` 建筑不能当地点。
 */
class CampusMapPoisTest {

    private fun building(
        id: String,
        name: String,
        category: String = "teaching",
        context: Boolean = false,
        center: Pair<Double, Double> = 112.415 to 34.603,
    ) = CampusMapData.Building(
        id = id,
        name = name,
        category = category,
        height = 20f,
        center = center,
        polygon = listOf(112.414 to 34.602, 112.416 to 34.602, 112.416 to 34.604),
        context = context,
    )

    // ── POI 常量 ──────────────────────────────────────────────────────────

    @Test
    fun `pois cover all 16 reference entries`() {
        // campus-map.ts:63-230 —— 3 bath + 5 express + 3 gate + 3 lost + 2 hall = 16
        assertEquals(16, CampusMapPois.POIS.size)
        assertEquals(3, CampusMapPois.POIS.count { it.category == "bath" })
        assertEquals(5, CampusMapPois.POIS.count { it.category == "express" })
        assertEquals(3, CampusMapPois.POIS.count { it.category == "gate" })
        assertEquals(3, CampusMapPois.POIS.count { it.category == "other" && it.badge == "失物招领" })
        assertEquals(2, CampusMapPois.POIS.count { it.badge == "校园网" || it.badge == "一卡通" })
        assertTrue(CampusMapPois.POIS.all { it.isPoi })
    }

    @Test
    fun `all poi ids are unique and coordinates are inside kaiyuan bounds`() {
        val ids = CampusMapPois.POIS.map { it.id }
        assertEquals(ids.size, ids.toSet().size)
        CampusMapPois.POIS.forEach { poi ->
            val (lng, lat) = poi.center
            assertTrue("${poi.name} 经度越界：$lng", lng in 112.40..112.43)
            assertTrue("${poi.name} 纬度越界：$lat", lat in 34.59..34.62)
        }
    }

    @Test
    fun `gate pois carry name desc and no badge`() {
        val north = CampusMapPois.POIS.first { it.id == "poi-gate-north" }
        assertEquals("开元校区北门", north.name)
        assertEquals("gate", north.category)
        assertNull(north.badge)
        assertTrue(north.desc.contains("开元大道 263 号"))

        val west = CampusMapPois.POIS.first { it.id == "poi-gate-west" }
        assertTrue(west.desc.contains("菁园"))
    }

    // ── 分类圆点色 ────────────────────────────────────────────────────────

    @Test
    fun `dot colors match the css palette for all ten categories`() {
        assertEquals("#5B6CF0", CampusMapPois.dotColor("teaching"))
        assertEquals("#0EA5E9", CampusMapPois.dotColor("library"))
        assertEquals("#9B5DE5", CampusMapPois.dotColor("lab"))
        assertEquals("#F59E0B", CampusMapPois.dotColor("dining"))
        assertEquals("#10B981", CampusMapPois.dotColor("sports"))
        assertEquals("#64748B", CampusMapPois.dotColor("dorm"))
        assertEquals("#06B6D4", CampusMapPois.dotColor("bath"))
        assertEquals("#EC6F78", CampusMapPois.dotColor("express"))
        assertEquals("#14B8A6", CampusMapPois.dotColor("charger"))
        assertEquals("#3B82F6", CampusMapPois.dotColor("gate"))
    }

    @Test
    fun `unknown category dot falls back to slate grey`() {
        assertEquals("#64748B", CampusMapPois.dotColor("admin"))
        assertEquals("#64748B", CampusMapPois.dotColor("other"))
        assertEquals("#64748B", CampusMapPois.dotColor("no-such"))
    }

    // ── 指南贴士 ──────────────────────────────────────────────────────────

    @Test
    fun `building tips map covers the 19 reference entries`() {
        // 图书馆 / 公教4 / 公教5 / 校医院 / 3 餐厅 / 嘉园1-12
        assertNotNull(CampusMapPois.guideTip("图书馆"))
        assertNotNull(CampusMapPois.guideTip("公教4教学楼"))
        assertNotNull(CampusMapPois.guideTip("嘉园12号楼"))
        assertTrue(CampusMapPois.guideTip("嘉园10号楼")!!.contains("学区之家"))
        assertTrue(CampusMapPois.guideTip("嘉园12号楼")!!.contains("极兔"))
    }

    @Test
    fun `guide tip handles qianyuan dorm regex`() {
        val q8 = CampusMapPois.guideTip("乾园8号楼")!!
        assertTrue(q8.contains("一站式服务中心"))
        // 其他乾园楼没有「一站式服务中心」前缀，但仍有通用描述
        val q3 = CampusMapPois.guideTip("乾园3号楼")!!
        assertFalse(q3.contains("一站式服务中心"))
        assertTrue(q3.contains("千兆 1000M 网口"))
    }

    @Test
    fun `guide tip handles jingyuan dorm regex with four bed exception`() {
        // 3/6/10/11 是四人间，其余六人间
        val j6 = CampusMapPois.guideTip("菁园6号楼")!!
        assertTrue(j6.startsWith("楼下有申通快递点；"))
        assertTrue(j6.contains("四人间"))
        val j11 = CampusMapPois.guideTip("菁园11号楼")!!
        assertTrue(j11.contains("京东/顺丰快递点"))
        assertTrue(j11.contains("四人间"))
        val j2 = CampusMapPois.guideTip("菁园2号楼")!!
        assertTrue(j2.contains("六人间"))
        assertTrue(j2.contains("大白U帮"))
    }

    @Test
    fun `guide tip returns null for unknown buildings`() {
        assertNull(CampusMapPois.guideTip("不存在楼"))
        assertNull(CampusMapPois.guideTip("工科1号楼"))
    }

    // ── 站点名归一 ────────────────────────────────────────────────────────

    @Test
    fun `station names normalize prefix and suffix`() {
        assertEquals("乾园8", CampusMapPois.normalizeStationName("河科大开元校区乾园8充电桩"))
        assertEquals("乾园8号楼", CampusMapPois.normalizeStationName("河科大开元校区乾园8号楼"))
        assertEquals("嘉园4号楼", CampusMapPois.normalizeStationName("嘉园4号楼充电站"))
        assertEquals("图书馆", CampusMapPois.normalizeStationName("  图书馆  "))
    }

    // ── 组装 ──────────────────────────────────────────────────────────────

    @Test
    fun `all merges buildings with poi desc and badges`() {
        val b = building("r-1", "图书馆", "library")
        val list = CampusMapPois.all(listOf(b), emptyList())

        val library = list.first { it.id == "r-1" }
        assertTrue(library.desc.contains("网络信息中心服务大厅"))
        // 图书馆在 POIS 里没有同名条目，badge 保持 null
        assertNull(library.badge)
        // 16 条 POI 里「网络信息中心服务大厅」不与建筑同名，应作为额外条目出现
        assertTrue(list.any { it.id == "poi-hall-net" })
    }

    @Test
    fun `context and unnamed buildings are excluded from map places`() {
        val list = CampusMapPois.all(
            listOf(
                building("gongjiao-corridor", "公教连廊", context = true),
                building("unnamed", "", context = false),
                building("good", "工科1号楼", "teaching"),
            ),
            emptyList(),
        )
        assertTrue(list.none { it.id == "gongjiao-corridor" })
        assertTrue(list.none { it.id == "unnamed" })
        assertTrue(list.any { it.id == "good" })
    }

    @Test
    fun `charger pois are appended with station key and area fallback`() {
        val chargerPoi = ChargerPoi(
            id = "poi-charger-1-X",
            stationKey = "zzsx|乾园8|",
            label = "乾园8",
            badge = "7/100",
            provider = "zzsx",
            stationId = "X",
            center = 112.422 to 34.602,
            desc = desc(),
        )
        val list = CampusMapPois.all(emptyList(), listOf(chargerPoi))
        val charger = list.first { it.id == "poi-charger-1-X" }
        assertEquals("charger", charger.category)
        assertEquals("7/100", charger.badge)
        assertEquals("zzsx|乾园8|", charger.stationKey)
        assertEquals(112.422 to 34.602, charger.center)
    }

    private fun desc() = "实时空闲 7 / 共 100 口（93 口充电中）。"

    // ── 可见性筛选 ────────────────────────────────────────────────────────

    private val places = listOf(
        MapPlace("b1", "图书馆", "library", center = 112.4145 to 34.6089),
        MapPlace("b2", "嘉园2号楼", "dorm", center = 112.4100 to 34.6040),
        MapPlace("e1", "嘉园快递点", "express", "极兔", center = 112.41085 to 34.60418),
        MapPlace("bath1", "嘉园浴池", "bath", "10:00-21:00", center = 112.40935 to 34.60488),
        MapPlace("c1", "乾园8", "charger", "7/100", center = 112.422179 to 34.60178),
        MapPlace("g1", "开元校区北门", "gate", center = 112.415912 to 34.610098),
    )

    @Test
    fun `filter all excludes express bath and charger`() {
        val visible = CampusMapPois.visible(places, null, "")
        assertEquals(listOf("b1", "b2", "g1"), visible.map { it.id })
    }

    @Test
    fun `filter by category keeps only that category`() {
        assertEquals(listOf("e1"), CampusMapPois.visible(places, HomePoiFilter.EXPRESS, "").map { it.id })
        assertEquals(listOf("bath1"), CampusMapPois.visible(places, HomePoiFilter.BATH, "").map { it.id })
        assertEquals(listOf("c1"), CampusMapPois.visible(places, HomePoiFilter.CHARGER, "").map { it.id })
    }

    @Test
    fun `query overrides filter and matches name category badge desc`() {
        // 搜索优先于筛选：filter=EXPRESS 时搜「图书馆」仍能搜到
        val r1 = CampusMapPois.visible(places, HomePoiFilter.EXPRESS, "图书馆")
        assertEquals(listOf("b1"), r1.map { it.id })
        // 按分类中文词搜
        assertEquals(listOf("g1"), CampusMapPois.visible(places, null, "校门").map { it.id })
        // 按徽标搜
        assertEquals(listOf("c1"), CampusMapPois.visible(places, null, "7/100").map { it.id })
    }

    @Test
    fun `search returns lightweight rows capped at eight`() {
        val many = (1..30).map { MapPlace("id$it", "教学楼$it", "teaching", center = 112.415 to 34.603) }
        val rows = CampusMapPois.search(many, "教学楼")
        assertEquals(8, rows.size)
        assertTrue(CampusMapPois.search(places, "   ").isEmpty())
    }

    @Test
    fun `search rows fill badge fallback from category label`() {
        val rows = CampusMapPois.search(places, "图书馆")
        assertEquals(1, rows.size)
        assertEquals("图书馆", rows[0].badge)   // 分类中文标签，不是「校园」
    }

    @Test
    fun `find locates added places by id`() {
        assertNotNull(CampusMapPois.find(places, "g1"))
        assertNull(CampusMapPois.find(places, "nope"))
    }

    // ── 转 HomeMapPlace ───────────────────────────────────────────────────

    @Test
    fun `toHomeMapPlace maps category and keeps desc and badge`() {
        val p = MapPlace("g1", "开元校区北门", "gate", "主校门", null, 112.4159 to 34.6101)
        val hp = CampusMapPois.toHomeMapPlace(p)
        assertEquals("g1", hp.id)
        assertEquals(HomePlaceCategory.OTHER, hp.category)   // gate 归 OTHER
        assertEquals("主校门", hp.desc)
        // `Home.tsx:864` 的 pill 回退到 `BUILDING_CATEGORY_LABEL`，不是 7 类枚举
        assertEquals("校门出入口", hp.badge)
        assertEquals(112.4159 to 34.6101, hp.center)
    }

    // ── 充电桩坐标解析 ────────────────────────────────────────────────────

    @Test
    fun `charger pois prefer backend coordinates converted to wgs84`() {
        // 后端 GCJ-02 (112.4210, 34.6020) 必须经 campusPoint 转 WGS84，不能原样落图
        val s = Station(
            id = "S1", provider = "zzsx", name = "河科大开元校区乾园8充电桩",
            totalPorts = 10, freePorts = 7, chargingPorts = 3,
            latitude = 34.6020, longitude = 112.4210,
        )
        val poi = ChargerPoiBuilder.build(listOf(s)).single()
        assertNotNull(poi.center)
        // 与 GeoJSON 同坐标系：转换后应仍在开元范围内
        val (lng, lat) = poi.center!!
        assertTrue(lng in 112.40..112.43)
        assertTrue(lat in 34.59..34.62)
    }

    @Test
    fun `charger pois fall back to measured centers when backend has no coords`() {
        val s = Station(
            id = "S2", provider = "zzsx", name = "河科大开元校区乾园8充电桩",
            totalPorts = 10, freePorts = 7, chargingPorts = 3,
            latitude = null, longitude = null,
        )
        val poi = ChargerPoiBuilder.build(listOf(s)).single()
        // 实测点位：乾园8号楼 [112.422179, 34.60178]
        assertEquals(112.422179 to 34.60178, poi.center)
    }

    @Test
    fun `charger pois match building center when no measured center`() {
        val b = building("q9", "乾园9号楼", "dorm", center = 112.421 to 34.6017)
        val s = Station(
            id = "S3", provider = "zzsx", name = "河科大开元校区乾园9号楼充电桩",
            totalPorts = 4, freePorts = 4, chargingPorts = 0,
            latitude = null, longitude = null,
        )
        val poi = ChargerPoiBuilder.build(listOf(s), listOf(b)).single()
        assertEquals(112.421 to 34.6017, poi.center)
    }

    @Test
    fun `duplicate centers are offset so markers do not stack`() {
        val sites = listOf(
            Station(id = "S1", provider = "p", name = "嘉园快递充电桩", totalPorts = 1, freePorts = 1, chargingPorts = 0),
            Station(id = "S2", provider = "p", name = "嘉园快递充电桩2", totalPorts = 1, freePorts = 1, chargingPorts = 0),
        )
        val pois = ChargerPoiBuilder.build(sites)
        assertNotNull(pois[0].center)
        assertNotNull(pois[1].center)
        assertTrue("同坐标未偏移", pois[0].center != pois[1].center)
    }
}
