package cn.edu.haust.campusassistant.ui.screen.home

import cn.edu.haust.campusassistant.data.StationFixture
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 首页演示数据的回归测试。
 *
 * 守的是两件容易静默漂移的事：
 * 1. **数字同源** —— gallery/01-home.png 与 06-campus-services.png 写死「17 / 40 空闲」，
 *    而 `HomeFixture.chargerFree/Total` 是从 `StationFixture.stations` 求和来的。
 *    一旦有人改站点假数据，首页 tile 必须跟着变；这条测试保证两者不会分叉。
 * 2. **主键对齐** —— `classChips` / `searchResults` 的 id 必须都能在 `mapPlaces` 里找到，
 *    否则地图选中浮卡会拿不到数据（对应 `Home.tsx:330-333` 的 matchRoomToBuilding 关联）。
 */
class HomeFixtureTest {

    @Test
    fun `charger totals match StationFixture sum`() {
        assertEquals(StationFixture.stations.sumOf { it.freePorts }, HomeFixture.chargerFree)
        assertEquals(StationFixture.stations.sumOf { it.totalPorts }, HomeFixture.chargerTotal)
        // gallery 里的演示值：17 / 40
        assertEquals(17, HomeFixture.chargerFree)
        assertEquals(40, HomeFixture.chargerTotal)
    }

    @Test
    fun `state aggregates fake values`() {
        val s = HomeFixture.state
        assertEquals(HomeFixture.chargerFree, s.chargerFree)
        assertEquals(HomeFixture.chargerTotal, s.chargerTotal)
        assertEquals(3, s.unreadCount)
        assertEquals(s.unreadCount, s.notices.size)
        assertNotNull(s.focus)
        assertEquals(HomeFocusPhase.CURRENT, s.focus!!.phase)
        assertEquals(30, s.focus!!.minutesLeft)
        assertEquals(3, s.focus!!.remainingToday)
        assertEquals(3, s.classes.size)
        // 09:10 时第 1-2 节正在上；后两段还没开始
        assertEquals(HomeClassPhase.CURRENT, s.classes[0].phase)
        assertEquals(HomeClassPhase.UPCOMING, s.classes[1].phase)
        assertEquals(HomeClassPhase.UPCOMING, s.classes[2].phase)
    }

    @Test
    fun `exam countdown matches gallery`() {
        assertEquals(6, HomeFixture.exam.daysLeft)
        assertEquals("开元公教3-305", HomeFixture.exam.room)
    }

    @Test
    fun `map place ids are unique and cover chips and search results`() {
        val ids = HomeFixture.mapPlaces.map { it.id }
        assertEquals(ids.size, ids.toSet().size)

        val placeIds = ids.toSet()
        HomeFixture.classChips.keys.forEach { key ->
            assertTrue("classChips 的 key「$key」在 mapPlaces 里找不到", key in placeIds)
        }
        HomeFixture.searchResults.forEach { result ->
            assertTrue("searchResults 的 id「${result.id}」在 mapPlaces 里找不到", result.id in placeIds)
        }
    }

    @Test
    fun `poi categories line up with their filter buckets`() {
        assertTrue(HomeFixture.expressPois.isNotEmpty())
        assertTrue(HomeFixture.bathPois.isNotEmpty())
        assertTrue(HomeFixture.chargerPois.isNotEmpty())

        val expressIds = HomeFixture.expressPois.map { it.id }.toSet()
        val bathIds = HomeFixture.bathPois.map { it.id }.toSet()
        val chargerIds = HomeFixture.chargerPois.map { it.id }.toSet()

        HomeFixture.mapPlaces
            .filter { it.category == HomePlaceCategory.EXPRESS }
            .forEach { assertTrue("${it.id} 不在快递胶囊里", it.id in expressIds) }
        HomeFixture.mapPlaces
            .filter { it.category == HomePlaceCategory.BATH }
            .forEach { assertTrue("${it.id} 不在澡堂胶囊里", it.id in bathIds) }
        HomeFixture.mapPlaces
            .filter { it.category == HomePlaceCategory.CHARGER }
            .forEach { assertTrue("${it.id} 不在充电桩胶囊里", it.id in chargerIds) }
    }

    @Test
    fun `map coordinates are lng lat order inside kaiyuan bounds`() {
        // campus-map.ts:262 的开元区域中心是 [112.415295, 34.602624]；
        // 这里按「经度 112.40–112.43 / 纬度 34.59–34.62」校验，防止把 (lat, lng) 写反。
        HomeFixture.mapPlaces.forEach { place ->
            val (lng, lat) = place.center ?: return@forEach
            assertTrue("${place.name} 经度越界：$lng", lng in 112.40..112.43)
            assertTrue("${place.name} 纬度越界：$lat", lat in 34.59..34.62)
        }
    }

    // ── categoryOf()：`adapters.ts:300-314` 的逐条翻译 ────────────────────────
    //
    // 守的是「课表三行色条全一样」这个已经发生过的缺陷：假数据没传 category，
    // 全部退化成 OTHER → CatMath，看起来像设计如此。任何一条规则漏翻都会让
    // 对应学科静默变成靛蓝。

    @Test
    fun `categoryOf follows reference order and keywords`() {
        // 体育优先于其它一切（`adapters.ts:302`）
        assertEquals(HomeClassCategory.SPORT, categoryOf("大学体育（篮球）"))
        // 「软件」「算法」→ elec，必须早于 mech 的「工程」
        assertEquals(HomeClassCategory.ELEC, categoryOf("数据结构与算法"))
        assertEquals(HomeClassCategory.ELEC, categoryOf("软件工程"))
        assertEquals(HomeClassCategory.MECH, categoryOf("工程力学"))
        assertEquals(HomeClassCategory.POLIT, categoryOf("毛泽东思想概论"))
        assertEquals(HomeClassCategory.MATH, categoryOf("高等数学（上）"))
        assertEquals(HomeClassCategory.MATH, categoryOf("大学物理"))
    }

    @Test
    fun `categoryOf falls back to official category then math`() {
        // 课名一个都不命中时，看教务分类（`adapters.ts:305-313`）
        assertEquals(HomeClassCategory.SPORT, categoryOf("体测", "体育"))
        assertEquals(HomeClassCategory.POLIT, categoryOf("专题课", "思政"))
        assertEquals(HomeClassCategory.MATH, categoryOf("专题课", "公共基础"))
        // 全都对不上时兜底 math（`adapters.ts:313`）
        assertEquals(HomeClassCategory.MATH, categoryOf("神秘课程"))
    }

    @Test
    fun `today classes use distinct category colors`() {
        // 三节课必须分别推断出 math / elec / mech —— 这正是不再「三行同色」的保证。
        // 参考站 demoData 的三门课：高等数学（上）/ 数据结构与算法 / 工程力学。
        assertEquals(
            listOf(
                HomeClassCategory.MATH,
                HomeClassCategory.ELEC,
                HomeClassCategory.MECH,
            ),
            HomeFixture.classes.map { it.category },
        )
        // 色条颜色必须两两不同，否则视觉上又退化了
        assertEquals(3, HomeFixture.classes.map { it.category }.toSet().size)
    }
}
