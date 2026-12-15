package cn.edu.haust.campusassistant.ui.screen.home

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import cn.edu.haust.campusassistant.core.model.Station

/**
 * 首页充电桩胶囊的回归测试。
 *
 * 守的是 Stage 1 修掉的两个真实缺陷：
 *
 * 1. **写死单条**：上一版 `HomeScreen.kt` 里是
 *    `HomePoiFilter.CHARGER to listOf(HomePoi("chargers","地图找桩",...))` ——
 *    展开后永远只有一个「地图找桩」，看不到真实校园站点，也看不到各站空闲数。
 *    参考站 `Home.tsx:998` 是 `items: chargerPois`（每站一条）。
 *
 * 2. **徽标口径错**：上一版胶囊大数字取 `pois.firstOrNull()?.badge`（单个站点的
 *    「空闲/总数」）。参考站 `Home.tsx:957` 的 `badge` 是 `chargers.free`，
 *    即**所有站点空闲口求和**。两者混用会让首页显示「7/100」这种站点级数字，
 *    而用户期望看到的是「全校还有 17 个空闲口」。
 */
class ChargerPoiBuilderTest {

    private fun station(
        id: String,
        name: String,
        free: Int,
        total: Int,
        provider: String = "zzsx",
    ) = Station(
        id = id,
        provider = provider,
        name = name,
        totalPorts = total,
        freePorts = free,
        chargingPorts = (total - free).coerceAtLeast(0),
    )

    @Test
    fun `each station becomes one poi`() {
        val sites = listOf(
            station("s1", "乾园8充电桩", free = 7, total = 100),
            station("s2", "嘉园3充电桩", free = 5, total = 40),
        )
        val pois = ChargerPoiBuilder.build(sites)
        assertEquals(2, pois.size)
        assertEquals(listOf("乾园8", "嘉园3"), pois.map { it.label })
        assertEquals(listOf("7/100", "5/40"), pois.map { it.badge })
    }

    @Test
    fun `badge is per-station free over total`() {
        val pois = ChargerPoiBuilder.build(listOf(station("s1", "菁园1充电桩", 0, 20)))
        assertEquals("0/20", pois.single().badge)
    }

    @Test
    fun `zero total ports still yields 0 over 0 badge per reference`() {
        // MAP-09：参考端 `Home.tsx:218/233/261` 的 badge 恒为 `${free}/${total}`（可为 "0/0"）
        val pois = ChargerPoiBuilder.build(listOf(station("s1", "未知站", 0, 0)))
        assertEquals("0/0", pois.single().badge)
    }

    @Test
    fun `capsule badge is the sum of all free ports`() {
        val sites = listOf(
            station("s1", "A充电桩", 7, 100),
            station("s2", "B充电桩", 5, 40),
            station("s3", "C充电桩", 5, 12),
        )
        // 对照 Home.tsx:957 的 `chargers.free` = 17
        assertEquals(17, ChargerPoiBuilder.totalFree(sites))
    }

    @Test
    fun `capsule badge is null when there are no sites`() {
        // 不能编造 0：没数据时应让 UI 不渲染徽标
        assertNull(ChargerPoiBuilder.totalFree(emptyList()))
    }

    @Test
    fun `empty feed yields placeholders with pending badge`() {
        val pois = ChargerPoiBuilder.build(emptyList())
        // 参考站 Home.tsx:150-205（5f20d80）：三个占位点名称带「充电桩区」后缀、
        // badge 恒为「待同步」（MAP-09）、approximate = true（不参与测距排序）。
        assertEquals(ChargerPoiBuilder.PLACEHOLDER_AREAS.map { "${it}充电桩区" }, pois.map { it.label })
        assertTrue(pois.all { it.badge == "待同步" })
        assertTrue(pois.all { it.stationKey.isEmpty() })
        assertTrue(pois.all { it.approximate })
    }

    @Test
    fun `trimSuffix strips charger suffix`() {
        assertEquals("乾园8", ChargerPoiBuilder.trimSuffix("乾园8充电桩"))
        assertEquals("嘉园3", ChargerPoiBuilder.trimSuffix("嘉园3充电站"))
        // 没有后缀的原样返回
        assertEquals("图书馆", ChargerPoiBuilder.trimSuffix("图书馆"))
        // 只有后缀时不要裁成空串
        assertEquals("充电桩", ChargerPoiBuilder.trimSuffix("充电桩"))
    }

    @Test
    fun `trimSuffix tolerates whitespace`() {
        assertEquals("乾园8", ChargerPoiBuilder.trimSuffix("  乾园8充电桩  "))
    }

    // ── 参考站 rules-chargers.ts:22-47 的 name_rules ────────────────────

    @Test
    fun `name rule adds building suffix for dorm areas`() {
        // 河科大开元校区菁园12 → 菁园12号楼
        assertEquals("菁园12号楼", ChargerPoiBuilder.trimSuffix("河科大开元校区菁园12"))
        assertEquals("嘉园4号楼", ChargerPoiBuilder.trimSuffix("河科大开元校区嘉园4"))
        assertEquals("乾园8号楼", ChargerPoiBuilder.trimSuffix("河科大开元校区乾园8"))
    }

    @Test
    fun `name rule handles deyuan prefix`() {
        // 河科大德园1 → 德园1号楼
        assertEquals("德园1号楼", ChargerPoiBuilder.trimSuffix("河科大德园1"))
    }

    @Test
    fun `name rule keeps high power suffix`() {
        // 河科大小北门大功率1 → 小北门大功率1
        assertEquals("小北门大功率1", ChargerPoiBuilder.trimSuffix("河科大小北门大功率1"))
    }

    @Test
    fun `name rule keeps zhiyuan and wenke numbering`() {
        // 河科大开元校区致远楼1 → 致远楼1；文科1号楼1 → 文科1号楼1
        assertEquals("致远楼1", ChargerPoiBuilder.trimSuffix("河科大开元校区致远楼1"))
        assertEquals("文科1号楼1", ChargerPoiBuilder.trimSuffix("河科大开元校区文科1号楼1"))
    }

    @Test
    fun `name rule fallback strips school prefix only`() {
        // 兜底：只去前缀，不猜后缀（避免把「工程试验中心」改成「工程试验中心号楼」）
        assertEquals("工程试验中心", ChargerPoiBuilder.trimSuffix("河科大开元校区工程试验中心"))
        assertEquals("未知站点", ChargerPoiBuilder.trimSuffix("河科大未知站点"))
    }

    @Test
    fun `charger suffix is stripped after name rules`() {
        // 后端实测值带「充电桩」后缀，先走 name_rules 再裁后缀
        assertEquals("乾园8号楼", ChargerPoiBuilder.trimSuffix("河科大开元校区乾园8充电桩"))
        assertEquals("致远楼1", ChargerPoiBuilder.trimSuffix("河科大开元校区致远楼1充电站"))
    }

    @Test
    fun `poi ids are unique across stations`() {
        val sites = listOf(
            station("s1", "A充电桩", 1, 2),
            station("s2", "A充电桩", 1, 2),   // 同名不同 id
        )
        val ids = ChargerPoiBuilder.build(sites).map { it.id }
        assertEquals(ids.size, ids.toSet().size)
    }

    // ── v0.3.4 按校区过滤（`Home.tsx:146-180`）───────────────────────────

    @Test
    fun `kaiyuan excludes xiyuan stations`() {
        val sites = listOf(
            station("s1", "河科大开元校区乾园8充电桩", 7, 10),
            station("s2", "西苑北院充电桩", 3, 6),
        )
        val pois = ChargerPoiBuilder.build(sites, campusId = "kaiyuan")
        assertEquals(1, pois.size)
        assertEquals("乾园8号楼", pois.single().label)
        // id 带校区前缀
        assertTrue(pois.single().id.startsWith("poi-charger-kaiyuan-"))
    }

    @Test
    fun `xiyuan keeps only xiyuan stations`() {
        val sites = listOf(
            station("s1", "河科大开元校区乾园8充电桩", 7, 10),
            station("s2", "西苑北院充电桩", 3, 6),
        )
        val pois = ChargerPoiBuilder.build(sites, campusId = "xiyuan")
        assertEquals(1, pois.size)
        assertEquals("西苑北院", pois.single().label)
        assertTrue(pois.single().id.startsWith("poi-charger-xiyuan-"))
    }

    @Test
    fun `xiyuan empty feed yields no placeholders`() {
        // 参考站 `if (campusId !== 'kaiyuan') return []` —— 西苑没有已知智惠点位
        assertTrue(ChargerPoiBuilder.build(emptyList(), campusId = "xiyuan").isEmpty())
    }

    @Test
    fun `kaiyuan empty feed still yields three placeholders`() {
        val pois = ChargerPoiBuilder.build(emptyList(), campusId = "kaiyuan")
        assertEquals(ChargerPoiBuilder.PLACEHOLDER_AREAS.map { "${it}充电桩区" }, pois.map { it.label })
        assertTrue(pois.all { it.badge == "待同步" })
    }
}

/**
 * 生活 POI 常量的回归测试。
 *
 * 守的是 Stage 1 验证时发现的缺陷：上一版首页用
 * `buildings.filter { it.category=="express" }` 取快递点，但 GeoJSON 的
 * buildings 图层里**没有** express/bath 分类，过滤结果恒为空
 * （实测 logcat `group=EXPRESS size=0`），快递胶囊展开后一片空白。
 *
 * 参考站 `campus-map.ts:63-145` 把这些 POI 作为独立常量维护，本端照搬。
 */
class LifePoisTest {

    @Test
    fun `express Pois match the reference count`() {
        // campus-map.ts:96-140 共 5 条
        assertEquals(5, HomeMapAdapter.LifePois.EXPRESS.size)
    }

    @Test
    fun `bath Pois match the reference count`() {
        // campus-map.ts:64-94 共 3 条
        assertEquals(3, HomeMapAdapter.LifePois.BATH.size)
    }

    @Test
    fun `poi coordinates are lng lat order inside kaiyuan bounds`() {
        // 开元校区大致范围：经度 112.40–112.43 / 纬度 34.59–34.62
        // 写反成 (lat, lng) 会让经纬度越界，这条测试就是防这个。
        (HomeMapAdapter.LifePois.EXPRESS + HomeMapAdapter.LifePois.BATH).forEach { poi ->
            val (lng, lat) = poi.center ?: error("${poi.name} 缺坐标")
            assertTrue("${poi.name} 经度越界：$lng", lng in 112.40..112.43)
            assertTrue("${poi.name} 纬度越界：$lat", lat in 34.59..34.62)
        }
    }

    @Test
    fun `point ids are unique and findable by findPlace`() {
        val all = HomeMapAdapter.LifePois.EXPRESS + HomeMapAdapter.LifePois.BATH
        val ids = all.map { it.id }
        assertEquals(ids.size, ids.toSet().size)
        // findPlace 必须能查到生活 POI（否则点 chip 静默无响应）
        all.forEach { poi ->
            val found = HomeMapAdapter.findPlace(emptyList(), poi.id)
            assertEquals(poi.id, found?.id)
        }
    }

    @Test
    fun `express Pois carry their courier badges`() {
        val byName = HomeMapAdapter.LifePois.EXPRESS.associateBy { it.name }
        assertEquals("极兔", byName["嘉园快递点"]?.badge)
        assertEquals("申通", byName["菁园6号楼快递点"]?.badge)
        assertEquals("京东/顺丰", byName["菁园11号楼快递点"]?.badge)
    }
}
