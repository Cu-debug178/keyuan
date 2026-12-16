package cn.edu.haust.campusassistant.ui.screen.home

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import cn.edu.haust.campusassistant.core.model.Station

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
    fun `pois cover all 26 reference entries`() {
        // campus-map.ts:63-340（v0.3.4）—— 原有 16 条 + 新增 10 条 = 26
        assertEquals(26, CampusMapPois.POIS.size)
        assertEquals(3, CampusMapPois.POIS.count { it.category == "bath" })
        assertEquals(5, CampusMapPois.POIS.count { it.category == "express" })
        assertEquals(3, CampusMapPois.POIS.count { it.category == "gate" })
        assertEquals(3, CampusMapPois.POIS.count { it.category == "other" && it.badge == "失物招领" })
        assertEquals(2, CampusMapPois.POIS.count { it.badge == "校园网" || it.badge == "一卡通" })
        // v0.3.4 新增 10 条
        listOf(
            "poi-deyuan-compound", "poi-jiayuan-17", "poi-jingyuan-15", "poi-jingyuan-16",
            "poi-pe-college", "poi-longmen-lab", "poi-life-science", "poi-badminton-hall",
            "poi-intl-edu", "poi-fitness-center",
        ).forEach { id -> assertTrue("缺少 v0.3.4 POI $id", CampusMapPois.POIS.any { it.id == id }) }
        assertTrue(CampusMapPois.POIS.all { it.isPoi })
    }

    @Test
    fun `xiyuan pois cover all 10 reference entries`() {
        // campus-map.ts:396-490
        assertEquals(10, CampusMapPois.XIYUAN_POIS.size)
        // 4 座校门 + 人行天桥（天桥在参考站同样归 gate）
        assertEquals(5, CampusMapPois.XIYUAN_POIS.count { it.category == "gate" })
        assertEquals(2, CampusMapPois.XIYUAN_POIS.count { it.category == "express" })
        assertEquals(1, CampusMapPois.XIYUAN_POIS.count { it.category == "bath" })
        assertEquals(1, CampusMapPois.XIYUAN_POIS.count { it.category == "charger" })
        assertTrue(CampusMapPois.XIYUAN_POIS.all { it.isPoi })
        val ids = CampusMapPois.XIYUAN_POIS.map { it.id }
        assertEquals(ids.size, ids.toSet().size)
        CampusMapPois.XIYUAN_POIS.forEach { poi ->
            val (lng, lat) = poi.center
            assertTrue("${poi.name} 经度越界：$lng", lng in 112.36..112.38)
            assertTrue("${poi.name} 纬度越界：$lat", lat in 34.65..34.67)
        }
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
            chargerKey = "zzsx|乾园8|",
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
        // 建筑不是近似点、没有 chargerKey
        assertFalse(hp.approximate)
        assertEquals("", hp.chargerKey)
    }

    @Test
    fun `toHomeMapPlace carries chargerKey and approximate from charger poi`() {
        // 5f20d80：选中充电桩卡要能「查看插口明细」直达（依赖 chargerKey），
        // 且片区兜底坐标（approximate）不得参与测距。
        val chargerPoi = ChargerPoi(
            id = "poi-charger-kaiyuan-1-X",
            chargerKey = "zzsx|乾园8|",
            label = "乾园8",
            badge = "7/100",
            provider = "zzsx",
            stationId = "X",
            center = 112.422179 to 34.60178,
            desc = desc(),
            approximate = false,
        )
        val list = CampusMapPois.all(emptyList(), listOf(chargerPoi))
        val place = list.first { it.id == "poi-charger-kaiyuan-1-X" }
        assertFalse(place.approximate)
        val hp = CampusMapPois.toHomeMapPlace(place)
        assertEquals("zzsx|乾园8|", hp.chargerKey)
        assertFalse(hp.approximate)

        // 近似兜底点：MapPlace.approximate=true → HomeMapPlace.approximate=true
        val approxPoi = chargerPoi.copy(
            id = "poi-charger-kaiyuan-2-Y",
            chargerKey = "zzsx|嘉园3|",
            approximate = true,
        )
        val approx = CampusMapPois.toHomeMapPlace(
            CampusMapPois.all(emptyList(), listOf(approxPoi)).first { it.id == "poi-charger-kaiyuan-2-Y" },
        )
        assertTrue(approx.approximate)
        assertEquals("zzsx|嘉园3|", approx.chargerKey)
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

    // ── 校区识别（`campus-map.ts:512-544`）────────────────────────────────

    @Test
    fun `detect campus from room text`() {
        assertEquals(CampusMapPois.CAMPUS_XIYUAN, CampusMapPois.detectCampusFromText("西苑北院10号楼-201"))
        assertEquals(CampusMapPois.CAMPUS_XIYUAN, CampusMapPois.detectCampusFromText("南院3号学生公寓"))
        assertEquals(CampusMapPois.CAMPUS_KAIYUAN, CampusMapPois.detectCampusFromText("开元公教2-311"))
        assertEquals(CampusMapPois.CAMPUS_KAIYUAN, CampusMapPois.detectCampusFromText("乾园8号楼"))
        assertNull(CampusMapPois.detectCampusFromText(""))
        assertNull(CampusMapPois.detectCampusFromText("   "))
        assertNull(CampusMapPois.detectCampusFromText("未知地点"))
        // NFKC + 去空白
        assertEquals(CampusMapPois.CAMPUS_KAIYUAN, CampusMapPois.detectCampusFromText(" 开元 公教 5-515 "))
    }

    @Test
    fun `detect default campus scores rooms and dorm`() {
        // 两门西苑课 → 西苑
        assertEquals(
            CampusMapPois.CAMPUS_XIYUAN,
            CampusMapPois.detectDefaultCampus(rooms = listOf("西苑北院10-201", "西苑南院2-103")),
        )
        // 一门开元课 + 嘉园宿舍 → 开元
        assertEquals(
            CampusMapPois.CAMPUS_KAIYUAN,
            CampusMapPois.detectDefaultCampus(rooms = listOf("开元公教1-101"), dormRoom = "嘉园10号楼"),
        )
        // 无信号 → 开元
        assertEquals(CampusMapPois.CAMPUS_KAIYUAN, CampusMapPois.detectDefaultCampus())
    }

    // ── 跨校区教室匹配（`matchRoomToCampusBuilding`）───────────────────────

    private fun xiyuanBuilding(id: String, name: String, center: Pair<Double, Double>) =
        CampusMapData.Building(
            id = id,
            name = name,
            category = "teaching",
            height = 20f,
            center = center,
            polygon = listOf(
                (center.first - 0.0005) to (center.second - 0.0005),
                (center.first + 0.0005) to (center.second - 0.0005),
                (center.first + 0.0005) to (center.second + 0.0005),
            ),
        )

    @Test
    fun `match room to building switches campus automatically`() {
        val xy = listOf(
            xiyuanBuilding("x10", "10号楼", 112.3668 to 34.6662),
            xiyuanBuilding("xlib", "图书馆", 112.3674 to 34.6640),
        )
        val ky = listOf(building("k1", "公教5教学楼", "teaching", center = 112.415 to 34.604))

        val m1 = CampusMapPois.matchRoomToCampusBuilding(
            "西苑北院10号楼102", CampusMapPois.CAMPUS_KAIYUAN, ky, xy,
        )
        assertEquals(CampusMapPois.CAMPUS_XIYUAN, m1?.campusId)
        assertEquals("10号楼", m1?.place?.name)

        val m2 = CampusMapPois.matchRoomToCampusBuilding("西苑图书馆", CampusMapPois.CAMPUS_KAIYUAN, ky, xy)
        assertEquals(CampusMapPois.CAMPUS_XIYUAN, m2?.campusId)
        assertEquals("图书馆", m2?.place?.name)

        // preferredCampus 是西苑，但文本明确是开元 → 仍然命中开元
        val m3 = CampusMapPois.matchRoomToCampusBuilding("开元公教5-515", CampusMapPois.CAMPUS_XIYUAN, ky, xy)
        assertEquals(CampusMapPois.CAMPUS_KAIYUAN, m3?.campusId)
        assertEquals("公教5教学楼", m3?.place?.name)
    }

    @Test
    fun `match room to building falls back to other campus when first misses`() {
        // 文本没有校区信号，preferred=西苑 但西苑楼库里没有「公教5教学楼」→ 兜底开元命中
        val ky = listOf(building("k1", "公教5教学楼", "teaching", center = 112.415 to 34.604))
        val m = CampusMapPois.matchRoomToCampusBuilding("公教5-515", CampusMapPois.CAMPUS_XIYUAN, ky, emptyList())
        assertEquals(CampusMapPois.CAMPUS_KAIYUAN, m?.campusId)
        assertEquals("公教5教学楼", m?.place?.name)
    }

    @Test
    fun `kaiyuan new landmark aliases match`() {
        val ky = listOf(
            building("lm", "龙门实验室", "lab", center = 112.41055 to 34.59795),
            building("ls", "生命科学馆", "lab", center = 112.41148 to 34.59835),
            building("pe", "体育学院", "teaching", center = 112.41635 to 34.59895),
            building("ie", "国际教育学院", "teaching", center = 112.41578 to 34.60885),
        )
        assertEquals("龙门实验室", CampusMapPois.matchKaiyuanRoomToPlace("龙门实验室", ky)?.name)
        assertEquals("生命科学馆", CampusMapPois.matchKaiyuanRoomToPlace("生命科学", ky)?.name)
        assertEquals("体育学院", CampusMapPois.matchKaiyuanRoomToPlace("体育学院", ky)?.name)
        assertEquals("国际教育学院", CampusMapPois.matchKaiyuanRoomToPlace("国际教育", ky)?.name)
    }

    @Test
    fun `kaiyuan room matching covers all 14 reference classroom cases`() {
        val ky = listOf(
            building("by", "博园", "dorm", center = 112.415 to 34.603),
            building("g5", "公教5教学楼", "teaching"),
            building("gk2", "工科2号楼", "teaching"),
            building("gk6", "工科6号楼", "teaching"),
            building("lib", "图书馆", "library"),
            building("hosp", "校医院", "service"),
            building("wk1", "文科1号楼", "teaching"),
            building("eng", "工程试验中心", "lab"),
            building("jy4", "嘉园4号楼", "dorm"),
            building("jy6", "嘉园6号楼", "dorm"),
            building("c_jy", "菁园餐厅", "dining"),
            building("c_qy", "乾元餐厅", "dining"),
            building("gym", "体育馆", "sports"),
        )
        val cases = listOf(
            "博园" to "博园",
            "开元公教5-515" to "公教5教学楼",
            "计算机基础机房1(开元公教5-515)" to "公教5教学楼",
            "开元工科6号楼工6-103多媒体" to "工科6号楼",
            "电子技术实验室(开元工科2-307)" to "工科2号楼",
            "河南科技大学图书馆" to "图书馆",
            "校医院" to "校医院",
            "文科一号楼203" to "文科1号楼",
            "工程训练中心" to "工程试验中心",
            "嘉园4号楼" to "嘉园4号楼",
            "嘉园6号楼" to "嘉园6号楼",
            "菁园餐厅" to "菁园餐厅",
            "乾元餐厅" to "乾元餐厅",
            "体育(1)" to "体育馆",
        )
        for ((input, expectedName) in cases) {
            assertEquals("input=$input", expectedName, CampusMapPois.matchKaiyuanRoomToPlace(input, ky)?.name)
        }
    }

    @Test
    fun `xiyuan institute aliases map to numbered buildings`() {
        val xy = listOf(
            xiyuanBuilding("x3", "3号楼", 112.3668 to 34.6662),
            xiyuanBuilding("x2", "2号楼", 112.3668 to 34.6660),
            xiyuanBuilding("x1", "1号楼", 112.3668 to 34.6658),
            xiyuanBuilding("x9", "9号楼", 112.3668 to 34.6656),
            xiyuanBuilding("xswim", "科大游泳馆", 112.3670 to 34.6610),
        )
        assertEquals("3号楼", CampusMapPois.matchXiyuanRoomToPlace("机电学院", xy)?.name)
        assertEquals("2号楼", CampusMapPois.matchXiyuanRoomToPlace("车辆工程", xy)?.name)
        assertEquals("1号楼", CampusMapPois.matchXiyuanRoomToPlace("农装实验室", xy)?.name)
        assertEquals("9号楼", CampusMapPois.matchXiyuanRoomToPlace("软件学院", xy)?.name)
        assertEquals("科大游泳馆", CampusMapPois.matchXiyuanRoomToPlace("游泳课", xy)?.name)
    }

    // ── 导航深链（`buildAmapAppUrl` 等带 campusId）─────────────────────────

    @Test
    fun `navigation urls carry the campus full name`() {
        val center = 112.367 to 34.666
        assertTrue(
            java.net.URLDecoder.decode(
                CampusMapPois.amapAppUrl("北院10号楼", center, CampusMapPois.CAMPUS_XIYUAN), "UTF-8",
            ).contains("西苑校区"),
        )
        assertTrue(
            java.net.URLDecoder.decode(
                CampusMapPois.baiduAppUrl("西苑图书馆", center, CampusMapPois.CAMPUS_XIYUAN), "UTF-8",
            ).contains("西苑校区"),
        )
        assertTrue(
            java.net.URLDecoder.decode(
                CampusMapPois.externalNavUrl("北院10号楼", center, CampusMapPois.CAMPUS_XIYUAN), "UTF-8",
            ).contains("西苑校区"),
        )
        assertTrue(
            java.net.URLDecoder.decode(
                CampusMapPois.baiduWebNavUrl("北院10号楼", center, CampusMapPois.CAMPUS_XIYUAN), "UTF-8",
            ).contains("西苑校区"),
        )
        // 开元
        assertTrue(
            java.net.URLDecoder.decode(
                CampusMapPois.amapAppUrl("图书馆", null, CampusMapPois.CAMPUS_KAIYUAN), "UTF-8",
            ).contains("开元校区"),
        )
    }

    // ── 导航深链 URI 构造（用户要求：未做真机验证，但至少单测覆盖）──────
    //
    // 真机是否装高德/百度无法在 JVM 单测验证，但 URI 本身必须可被对方 App
    // 正确解析：scheme、坐标顺序（lat=第二元、lng=第一元）、编码参数、降级分支。

    @Test
    fun `amap app url embeds lng lat dname and walking mode`() {
        val center = 112.4159 to 34.6101
        val url = CampusMapPois.amapAppUrl("开元校区北门", center, CampusMapPois.CAMPUS_KAIYUAN)
        assertTrue(url.startsWith("androidamap://route/plan/?"))
        assertTrue(url.contains("dlat=34.6101"))
        assertTrue(url.contains("dlon=112.4159"))
        assertTrue(url.contains("dev=1"))
        assertTrue(url.contains("t=2"))
        // dname 必须 URL 编码，且解码后含校区全名 + 目标名
        val dname = Regex("dname=([^&]+)").find(url)!!.groupValues[1]
        val decoded = java.net.URLDecoder.decode(dname, "UTF-8")
        assertEquals("河南科技大学开元校区 开元校区北门", decoded)
    }

    @Test
    fun `amap app url falls back to poi search without coordinates`() {
        val url = CampusMapPois.amapAppUrl("图书馆", null, CampusMapPois.CAMPUS_KAIYUAN)
        assertTrue(url.startsWith("androidamap://poi?"))
        assertTrue(url.contains("keywords="))
        assertFalse(url.contains("dlat="))
        // 非有限坐标同样走 poi 分支
        val nan = CampusMapPois.amapAppUrl("图书馆", Double.NaN to 34.6, CampusMapPois.CAMPUS_KAIYUAN)
        assertTrue(nan.startsWith("androidamap://poi?"))
    }

    @Test
    fun `amap web url embeds position and marker name`() {
        val url = CampusMapPois.externalNavUrl("北院10号楼", 112.3668 to 34.6662, CampusMapPois.CAMPUS_XIYUAN)
        assertTrue(url.startsWith("https://uri.amap.com/marker?"))
        assertTrue(url.contains("position=112.3668,34.6662"))
        assertTrue(url.contains("callnative=1"))
        val name = Regex("name=([^&]+)").find(url)!!.groupValues[1]
        assertEquals("河南科技大学西苑校区 北院10号楼", java.net.URLDecoder.decode(name, "UTF-8"))

        val search = CampusMapPois.externalNavUrl("北院10号楼", null, CampusMapPois.CAMPUS_XIYUAN)
        assertTrue(search.startsWith("https://uri.amap.com/search?"))
        assertTrue(search.contains("city=410300"))
    }

    @Test
    fun `baidu app url encodes latlng destination in lat lng order`() {
        val url = CampusMapPois.baiduAppUrl("西苑图书馆", 112.3674 to 34.6640, CampusMapPois.CAMPUS_XIYUAN)
        assertTrue(url.startsWith("baidumap://map/direction?"))
        assertTrue(url.contains("coord_type=wgs84"))
        assertTrue(url.contains("mode=walking"))
        val dest = Regex("destination=([^&]+)").find(url)!!.groupValues[1]
        val decoded = java.net.URLDecoder.decode(dest, "UTF-8")
        // 百度格式：latlng:纬度,经度|name:名称
        assertEquals("latlng:34.664,112.3674|name:河南科技大学西苑校区 西苑图书馆", decoded)
    }

    @Test
    fun `baidu app url falls back to place search without coordinates`() {
        val url = CampusMapPois.baiduAppUrl("西苑图书馆", null, CampusMapPois.CAMPUS_XIYUAN)
        assertTrue(url.startsWith("baidumap://map/place/search?"))
        assertTrue(url.contains("region="))
        assertFalse(url.contains("destination="))
    }

    @Test
    fun `baidu web url embeds wgs84 walking direction`() {
        val url = CampusMapPois.baiduWebNavUrl("北院10号楼", 112.3668 to 34.6662, CampusMapPois.CAMPUS_XIYUAN)
        assertTrue(url.startsWith("https://api.map.baidu.com/direction?"))
        assertTrue(url.contains("coord_type=wgs84"))
        assertTrue(url.contains("output=html"))
        val dest = Regex("destination=([^&]+)").find(url)!!.groupValues[1]
        assertTrue(java.net.URLDecoder.decode(dest, "UTF-8").startsWith("latlng:34.6662,112.3668|name:"))

        val fallback = CampusMapPois.baiduWebNavUrl("北院10号楼", null, CampusMapPois.CAMPUS_XIYUAN)
        assertTrue(fallback.startsWith("https://map.baidu.com/search/"))
    }

    // ── 按校区取表 ──────────────────────────────────────────────────────

    @Test
    fun `campus tables switch by campusId`() {
        assertEquals(CampusMapPois.POIS, CampusMapPois.pois(CampusMapPois.CAMPUS_KAIYUAN))
        assertEquals(CampusMapPois.XIYUAN_POIS, CampusMapPois.pois(CampusMapPois.CAMPUS_XIYUAN))
        assertEquals(CampusMapPois.AREA_CENTERS, CampusMapPois.areaCenters(CampusMapPois.CAMPUS_KAIYUAN))
        assertEquals(CampusMapPois.XIYUAN_AREA_CENTERS, CampusMapPois.areaCenters(CampusMapPois.CAMPUS_XIYUAN))
        assertEquals(CampusMapPois.CHARGER_CENTERS, CampusMapPois.chargerCenters(CampusMapPois.CAMPUS_KAIYUAN))
        assertTrue(CampusMapPois.chargerCenters(CampusMapPois.CAMPUS_XIYUAN).isEmpty())
    }

    @Test
    fun `all places use campus specific pois and fallback`() {
        val list = CampusMapPois.all(emptyList(), emptyList(), CampusMapPois.CAMPUS_XIYUAN)
        // 西苑没有充电占位（chargerPois 为空），但 10 条 XIYUAN_POIS 全部出现
        assertTrue(list.any { it.id == "poi-xiyuan-gate-north-south" })
        assertTrue(list.none { it.id == "poi-gate-north" })
        assertEquals(10, list.size)
    }

    // ── 坐标 → 校区判定（v0.3.5 的 `isCoordInCampus` / `detectCampusAtLocation`）──

    @Test
    fun `coord in campus checks bounds with pad`() {
        // 开元中心
        assertTrue(CampusMapPois.isCoordInCampus(112.4152 to 34.6032, CampusMapPois.CAMPUS_KAIYUAN))
        // 西苑中心
        assertTrue(CampusMapPois.isCoordInCampus(112.3674 to 34.6634, CampusMapPois.CAMPUS_XIYUAN))
        // 开元中心不在西苑
        assertFalse(CampusMapPois.isCoordInCampus(112.4152 to 34.6032, CampusMapPois.CAMPUS_XIYUAN))
        // 边界外扩 0.004 内仍算在范围内
        assertTrue(CampusMapPois.isCoordInCampus(112.403676 - 0.003 to 34.593211, CampusMapPois.CAMPUS_KAIYUAN))
        // 超出外扩 → false
        assertFalse(CampusMapPois.isCoordInCampus(112.403676 - 0.02 to 34.593211, CampusMapPois.CAMPUS_KAIYUAN))
        // null / 非有限值
        assertFalse(CampusMapPois.isCoordInCampus(null, CampusMapPois.CAMPUS_KAIYUAN))
        assertFalse(CampusMapPois.isCoordInCampus(Double.NaN to 34.6, CampusMapPois.CAMPUS_KAIYUAN))
    }

    @Test
    fun `detect campus at location returns null outside both campuses`() {
        assertEquals(CampusMapPois.CAMPUS_KAIYUAN, CampusMapPois.detectCampusAtLocation(112.4152 to 34.6032))
        assertEquals(CampusMapPois.CAMPUS_XIYUAN, CampusMapPois.detectCampusAtLocation(112.3674 to 34.6634))
        assertNull(CampusMapPois.detectCampusAtLocation(113.0 to 35.0))
        assertNull(CampusMapPois.detectCampusAtLocation(null))
    }

    @Test
    fun `all calibrated charger centers merges both campuses`() {
        assertEquals(
            CampusMapPois.CHARGER_CENTERS + CampusMapPois.XIYUAN_CHARGER_CENTERS,
            CampusMapPois.ALL_CALIBRATED_CHARGER_CENTERS,
        )
        assertTrue(CampusMapPois.ALL_CALIBRATED_CHARGER_CENTERS.containsKey("乾园8号楼"))
        assertEquals(112.411112 to 34.605456, CampusMapPois.CHARGER_CENTERS["嘉园4号楼"])
    }

    @Test
    fun `v036 map fixes update xiyuan matching and campus geojson buildings`() {
        val canteen = xiyuanBuilding("w-370032657", "南院食堂（南苑餐厅）", 112.3670 to 34.6620)
        assertEquals("南院食堂（南苑餐厅）", CampusMapPois.matchXiyuanRoomToPlace("西苑南院食堂", listOf(canteen))?.name)
        assertEquals("南院食堂（南苑餐厅）", CampusMapPois.matchXiyuanRoomToPlace("西苑大学生活动中心", listOf(canteen))?.name)

        fun assetText(name: String): String {
            val direct = java.io.File("src/main/assets/$name")
            val file = if (direct.isFile) direct else java.io.File("app/src/main/assets/$name")
            return file.readText()
        }
        val kyJson = kotlinx.serialization.json.Json.parseToJsonElement(assetText("kaiyuan-campus.json"))
        val xyJson = kotlinx.serialization.json.Json.parseToJsonElement(assetText("xiyuan-campus.json"))
        fun centerLngOf(root: kotlinx.serialization.json.JsonElement, targetName: String): Double? {
            val obj = root as kotlinx.serialization.json.JsonObject
            val feats = (obj["buildings"] as kotlinx.serialization.json.JsonObject)["features"] as kotlinx.serialization.json.JsonArray
            for (el in feats) {
                val props = (el as kotlinx.serialization.json.JsonObject)["properties"] as kotlinx.serialization.json.JsonObject
                val n = (props["name"] as? kotlinx.serialization.json.JsonPrimitive)?.content
                if (n == targetName) {
                    val c = props["center"] as kotlinx.serialization.json.JsonArray
                    return (c[0] as kotlinx.serialization.json.JsonPrimitive).content.toDouble()
                }
            }
            return null
        }
        val jy4Lng = centerLngOf(kyJson, "嘉园4号楼")
        val jy8Lng = centerLngOf(kyJson, "嘉园8号楼")
        assertNotNull(jy4Lng)
        assertNotNull(jy8Lng)
        assertTrue("v0.3.6 嘉园4号楼应在东侧、嘉园8号楼应在西侧", jy4Lng!! > jy8Lng!!)
        assertNull(centerLngOf(xyJson, "12号公寓楼"))
        assertNotNull(centerLngOf(xyJson, "南院食堂（南苑餐厅）"))
    }
}
