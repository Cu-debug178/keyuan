package cn.edu.haust.campusassistant.ui.screen.home

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import cn.edu.haust.campusassistant.Feed
import cn.edu.haust.campusassistant.core.datastore.UserPreferences
import cn.edu.haust.campusassistant.core.model.Station
import cn.edu.haust.campusassistant.feature.notices.CardInfo
import cn.edu.haust.campusassistant.feature.notices.NoticeItem
import cn.edu.haust.campusassistant.feature.notices.NoticesUiState
import cn.edu.haust.campusassistant.groupByStation
import cn.edu.haust.campusassistant.isCollegeNoticeSource

/**
 * P2 第四批「首页 map-render MAP-01/03/04/05/06/07/08/09/10/11 + N-08/N-09/N-10/N-02」回归测试。
 */
class HomeBatchMapTest {

    // ── MAP-06 设备台数 ──────────────────────────────────────────────────

    private fun station(
        id: String,
        name: String = "河科大开元校区乾园8充电桩",
        free: Int = 7,
        total: Int = 10,
        deviceCount: Int = 0,
    ) = Station(
        id = id, provider = "zzsx", name = name,
        areaId = "", totalPorts = total, freePorts = free, chargingPorts = total - free,
        deviceCount = deviceCount,
    )

    @Test
    fun `groupByStation counts distinct devices per station`() {
        // 同一站点名同 areaId 的 3 条设备记录聚合为 1 个 station，deviceCount = 3
        val sites = groupByStation(
            listOf(
                station("d1", free = 2, total = 4),
                station("d2", free = 3, total = 4),
                station("d3", free = 2, total = 4),
            ),
        )
        assertEquals(1, sites.size)
        assertEquals(3, sites.single().deviceCount)
        assertEquals(7, sites.single().freePorts)
        assertEquals(12, sites.single().totalPorts)
    }

    @Test
    fun `charger poi desc uses station deviceCount not hardcoded 1`() {
        // MAP-06：原硬编码「1 台设备」；改为读聚合后的 deviceCount
        val poi = ChargerPoiBuilder.build(listOf(station("s1", deviceCount = 5))).single()
        assertTrue("desc 应包含 5 台设备，实际：${poi.desc}", poi.desc.contains("5 台设备"))
        assertFalse(poi.desc.contains("1 台设备"))
    }

    @Test
    fun `charger poi desc falls back to 1 when deviceCount missing`() {
        // 非聚合调用方（deviceCount 默认 0）：至少 1，不显示「0 台设备」
        val poi = ChargerPoiBuilder.build(listOf(station("s1", deviceCount = 0))).single()
        assertTrue(poi.desc.contains("1 台设备"))
    }

    // ── MAP-09 充电桩 POI 名称 / 徽标口径 ────────────────────────────────

    @Test
    fun `charger poi mapName appends charger suffix and placeholder keeps area name`() {
        val real = ChargerPoiBuilder.build(listOf(station("s1", name = "河科大开元校区乾园8充电桩"))).single()
        assertEquals("乾园8号楼充电桩", real.mapName)
        assertEquals("乾园8号楼", real.label)

        val placeholders = ChargerPoiBuilder.build(emptyList())
        assertEquals(
            ChargerPoiBuilder.PLACEHOLDER_AREAS.map { "${it}充电桩区" },
            placeholders.map { it.mapName },
        )
        assertTrue(placeholders.all { it.badge == "待同步" })
    }

    @Test
    fun `map place name uses mapName and badge stays free-over-total`() {
        val poi = ChargerPoiBuilder.build(
            listOf(station("s1", free = 4, total = 10, deviceCount = 2)),
        ).single()
        val place = CampusMapPois.all(emptyList(), listOf(poi)).first { it.id == poi.id }
        assertEquals("乾园8号楼充电桩", place.name)
        assertEquals("4/10", place.badge)
        assertEquals("charger", place.category)
    }

    @Test
    fun `placeholder poi on map carries pending badge and area name`() {
        val placeholders = ChargerPoiBuilder.build(emptyList())
        val places = CampusMapPois.all(emptyList(), placeholders)
        // 3 个占位充电点 + 26 条开元生活 POI
        val chargers = places.filter { it.category == "charger" }
        assertEquals(3, chargers.size)
        assertTrue(chargers.all { it.badge == "待同步" })
        assertTrue(chargers.all { it.name.endsWith("充电桩区") })
        assertTrue(chargers.all { it.approximate })
    }

    // ── MAP-08 建筑自带 desc / badge 保留 ────────────────────────────────

    private fun building(
        id: String,
        name: String,
        category: String = "teaching",
        desc: String = "",
        badge: String? = null,
        center: Pair<Double, Double> = 112.415 to 34.603,
    ) = CampusMapData.Building(
        id = id, name = name, category = category, height = 20f,
        center = center, polygon = listOf(112.414 to 34.602, 112.416 to 34.602, 112.416 to 34.604),
        desc = desc, badge = badge,
    )

    @Test
    fun `building desc is preserved when no poi match and no guide tip`() {
        // 西苑 25 条 / 开元 1 条建筑自带 desc：无 POI 命中、无 guideTip 时必须原样保留
        val b = building("custom", "新建实验楼A", "lab", desc = "楼内设有 3 个开放实验室", badge = "实验中心")
        val place = CampusMapPois.all(listOf(b), emptyList()).first { it.id == "custom" }
        assertEquals("楼内设有 3 个开放实验室", place.desc)
        assertEquals("实验中心", place.badge)
    }

    @Test
    fun `poi desc overrides building desc and guide tip wins when no poi desc`() {
        // 图书馆在 POIS 里无同名条目 → guideTip 覆盖建筑自带 desc（参考端 `Home.tsx:431`）
        val lib = building("lib", "图书馆", "library", desc = "建筑自带说明")
        val libPlace = CampusMapPois.all(listOf(lib), emptyList()).first { it.id == "lib" }
        assertTrue(libPlace.desc.contains("网络信息中心服务大厅"))
        assertFalse(libPlace.desc.contains("建筑自带说明"))
        assertNull(libPlace.badge)

        // 嘉园12号楼同样走 guideTip
        val j12 = building("j12", "嘉园12号楼", "dorm", desc = "旧说明")
        val j12Place = CampusMapPois.all(listOf(j12), emptyList()).first { it.id == "j12" }
        assertTrue(j12Place.desc.contains("极兔"))
        assertFalse(j12Place.desc.contains("旧说明"))
    }

    @Test
    fun `poi badge and desc override building when same name exists`() {
        // 「网络信息中心服务大厅」在 POIS 中有同名条目（badge=校园网）→ POI 覆盖
        val hall = building("hall", "网络信息中心服务大厅", "other", desc = "建筑自带说明")
        val place = CampusMapPois.all(listOf(hall), emptyList()).first { it.id == "hall" }
        assertEquals("校园网", place.badge)
        assertTrue(place.desc.contains("图书馆二楼"))
    }

    @Test
    fun `building desc survives when poi matched but has no desc and no guide tip`() {
        // 上门：POI 命中只是 badge（无 desc），且 guideTip 为 null 时应保留建筑自带 desc
        val b = building("lib2", "图书馆分馆", "library", desc = "自带说明")
        val place = CampusMapPois.all(listOf(b), emptyList()).first { it.id == "lib2" }
        assertEquals("自带说明", place.desc)
    }

    // ── MAP-11 嘉园5号楼贴士 ─────────────────────────────────────────────

    @Test
    fun `jiayuan building 5 tip says loft bed not bunk bed`() {
        val tip = CampusMapPois.guideTip("嘉园5号楼")!!
        assertTrue("应含「上床下桌」：$tip", tip.contains("上床下桌"))
        assertFalse("不应再出现「上下铺」：$tip", tip.contains("上下铺"))
    }

    // ── MAP-10 总览 maxZoom ──────────────────────────────────────────────

    @Test
    fun `overview fit max zoom matches reference per campus`() {
        assertEquals(15.9, overviewFitMaxZoom(CampusMapPois.CAMPUS_KAIYUAN), 0.0)
        assertEquals(16.3, overviewFitMaxZoom(CampusMapPois.CAMPUS_XIYUAN), 0.0)
        assertEquals(15.2, overviewFallbackZoom(CampusMapPois.CAMPUS_KAIYUAN), 0.0)
        assertEquals(15.7, overviewFallbackZoom(CampusMapPois.CAMPUS_XIYUAN), 0.0)
    }

    // ── MAP-07 楼栋卡课程 chip 含节次与教室 ──────────────────────────────

    @Test
    fun `class chip text includes period range and room`() {
        val c = HomeClass(
            id = "c1", period = "第 1-2 节", name = "高等数学", room = "开元公教2-201",
            timeRange = "08:00–09:40", startPeriod = 1, endPeriod = 2,
        )
        assertEquals("第 1–2 节 · 高等数学（开元公教2-201）", c.classChipText)
    }

    @Test
    fun `class chip text single period and missing period degrade`() {
        val single = HomeClass(
            id = "c2", period = "第 3 节", name = "大学英语", room = "开元公教1-101",
            timeRange = "10:00–10:45", startPeriod = 3, endPeriod = 3,
        )
        assertEquals("第 3 节 · 大学英语（开元公教1-101）", single.classChipText)

        val unknown = HomeClass(
            id = "c3", period = "", name = "体育", room = "体育馆",
            timeRange = "14:00–15:40",
        )
        assertEquals("体育（体育馆）", unknown.classChipText)
    }

    // ── MAP-01 课程胶囊选中楼栋 focusHint ────────────────────────────────

    private fun focus(phase: HomeFocusPhase, start: String = "08:00") =
        HomeFocus(
            phase = phase, start = start, end = "09:40",
            sessions = listOf(HomeSession("s1", "高等数学", "开元公教2-201", "张教授")),
            minutesLeft = 30, remainingToday = 2,
        )

    @Test
    fun `focus hint uses current phase and next phase wording`() {
        assertEquals(
            "正在上课 · 高等数学（开元公教2-201）",
            focusHintText(focus(HomeFocusPhase.CURRENT), HomeSession("s1", "高等数学", "开元公教2-201", "张教授")),
        )
        assertEquals(
            "下一节 08:00 · 高等数学（开元公教2-201）",
            focusHintText(focus(HomeFocusPhase.NEXT), HomeSession("s1", "高等数学", "开元公教2-201", "张教授")),
        )
    }

    @Test
    fun `focus hint falls back to room pending when room blank`() {
        val session = HomeSession("s1", "高等数学", "", "张教授")
        assertTrue(focusHintText(focus(HomeFocusPhase.NEXT), session).endsWith("（教室待定）"))
    }

    // ── MAP-01 课程胶囊匹配楼栋（真实链路） ─────────────────────────────

    @Test
    fun `focus class room resolves to campus building`() {
        val buildings = listOf(
            building("gj2", "公教2教学楼", "teaching", center = 112.4145 to 34.6055),
            building("gj1", "公教1教学楼", "teaching", center = 112.4160 to 34.6060),
        )
        val matched = CampusMapPois.matchRoomToCampusBuilding(
            roomText = "开元公教2-201",
            preferredCampus = CampusMapPois.CAMPUS_KAIYUAN,
            kaiyuanBuildings = buildings,
            xiyuanBuildings = emptyList(),
        )
        assertNotNull(matched)
        assertEquals("公教2教学楼", matched?.place?.name)
    }

    // ── MAP-03 澡堂 chip 选中澡堂 ────────────────────────────────────────

    @Test
    fun `bath chip resolves to bath place from all places`() {
        val places = CampusMapPois.all(emptyList(), emptyList(), CampusMapPois.CAMPUS_KAIYUAN)
        val bath = places.first { it.category == "bath" }
        val found = CampusMapPois.find(places, bath.id)
        assertNotNull(found)
        assertEquals("bath", found?.category)
        // 不能被误路由成充电站
        assertFalse(found?.category == "charger")
    }

    // ── MAP-04 空教室胶囊 / MAP-05 上滑文案 ──────────────────────────────

    @Test
    fun `dock geometry constants support upward swipe`() {
        assertTrue(HomeSheetGeometry.DRAG_CLOSE_THRESHOLD_PX > 0f)
    }

    // ── N-08 取消订阅学院过滤 + 首页未读计数同源 ─────────────────────────

    private fun notice(source: String, id: String, date: String = "2026-12-15") =
        NoticeItem(source, source, id, "通知$id", date, "部门", "https://jwc.haust.edu.cn/info/1/$id.htm")

    @Test
    fun `college source helper recognizes registry ids only`() {
        assertTrue(isCollegeNoticeSource("rj"))
        assertTrue(isCollegeNoticeSource("dx"))
        assertFalse(isCollegeNoticeSource("jwc"))
        assertFalse(isCollegeNoticeSource("school"))
        assertFalse(isCollegeNoticeSource("news"))
    }

    @Test
    fun `home unread count excludes unsubscribed colleges`() {
        val notices = NoticesUiState(
            items = listOf(
                notice("jwc", "1"),
                notice("rj", "2"),
                notice("dx", "3"),
            ),
        )
        val feed = Feed(busy = false)
        val subscribedOnlyRj = feed.home(
            notices = notices,
            prefs = UserPreferences(subscribedColleges = listOf("rj")),
        )
        // 全校来源 jwc + 已订阅 rj（dx 被取消订阅）
        assertEquals(2, subscribedOnlyRj.unreadCount)
        assertEquals(2, subscribedOnlyRj.notices.size)
        assertTrue(subscribedOnlyRj.notices.none { it.title == "通知3" })

        val noneSubscribed = feed.home(
            notices = notices,
            prefs = UserPreferences(subscribedColleges = emptyList()),
        )
        assertEquals(1, noneSubscribed.unreadCount)
        assertEquals(listOf("通知1"), noneSubscribed.notices.map { it.title })
    }

    @Test
    fun `home unread count respects read keys`() {
        val notices = NoticesUiState(
            items = listOf(
                notice("jwc", "1"),
                notice("jwc", "2"),
                notice("jwc", "3"),
                notice("jwc", "4"),
            ),
        )
        val read = setOf("jwc:1", "jwc:2")
        val home = Feed(busy = false).home(
            notices = notices,
            prefs = UserPreferences(readNoticeKeys = read),
        )
        assertEquals(2, home.unreadCount)
        // 首页最多展示 3 条，且只展示未读
        assertEquals(2, home.notices.size)
        assertTrue(home.notices.none { it.title == "通知1" || it.title == "通知2" })
    }

    // ── N-02 校园卡 tile 文案 ────────────────────────────────────────────

    @Test
    fun `home card balance and sync text come from CardInfo`() {
        val at = java.time.LocalDateTime.of(2026, 12, 15, 9, 5)
            .atZone(java.time.ZoneId.systemDefault()).toInstant().toEpochMilli()
        val home = Feed(busy = false).home(card = CardInfo(balance = "86.40", fetchedAt = at))
        assertEquals("86.40", home.cardBalance)
        assertEquals("同步于 12/15 09:05", home.cardSyncText)

        val empty = Feed(busy = false).home(card = null)
        assertNull(empty.cardBalance)
        assertNull(empty.cardSyncText)
    }
}
