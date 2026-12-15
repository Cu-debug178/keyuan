package cn.edu.haust.campusassistant.core.common

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

/**
 * 充电核心纯函数的回归测试 —— 守 `charge-core.ts`（v0.3.5）的每一处口径。
 *
 * ## 守什么（每条对应一个真实事故或契约硬约束）
 * 1. **插口编号**：`pinLabel("0") == "0"`、`"01"` 仍是 `"01"` —— 绝不补零、绝不 +1
 *    （CONTRACT §4.1；小程序曾把 05 显示成 06 导致用户白跑）
 * 2. **12 小时**：`describeCharge` 超时后照实显示真实时长并标「已超过 12 小时」，
 *    进度条按 720 封顶（CONTRACT §4.2）
 * 3. **满载**：`freePorts == 0` 才算满；`totalPorts == 0` 是离线（CONTRACT §4.3）
 * 4. **主键**：`favKey` 空分隔串无效、`portKey` / `notifyPortKey` 格式与后端一致（§4.5）
 * 5. **距离**：null 一律「距离未知」，不编造（§4.6）
 * 6. **坐标**：GCJ-02 → WGS-84 纠偏可逆性、境外原样返回
 */
class ChargeCoreTest {

    // ── 插口编号（CONTRACT §4.1）────────────────────────────────────────

    @Test
    fun `pin label keeps platform id exactly as returned`() {
        // 参考站 charge-backend-test.mjs:33-38 逐字对齐
        assertEquals("0", ChargeCore.pinLabel("0"))
        assertEquals("1", ChargeCore.pinLabel("1"))
        assertEquals("01", ChargeCore.pinLabel("01"))
        assertEquals("10", ChargeCore.pinLabel("10"))
        assertEquals("123", ChargeCore.pinLabel("123"))
        assertEquals("—", ChargeCore.pinLabel(null))
        assertEquals("—", ChargeCore.pinLabel(""))
    }

    @Test
    fun `pin label never pads or increments`() {
        // 平台给 "5" 就是 "5"，不是 "05" 也不是 "6"
        assertEquals("5", ChargeCore.pinLabel("5"))
        // 有缺号也不重排
        val list = listOf("1", "3", "4").map { ChargeCore.pinLabel(it) }
        assertEquals(listOf("1", "3", "4"), list)
    }

    // ── 时长口径（CONTRACT §4.2）────────────────────────────────────────

    @Test
    fun `describe charge normal case`() {
        val d = ChargeCore.describeCharge(90)
        assertEquals(90, d.minutes)
        assertEquals(false, d.overtime)
        assertEquals("1 小时 30 分钟", d.elapsed)
        assertEquals("10 小时 30 分钟", d.remaining)
        assertEquals("预计最多剩余 10 小时 30 分钟", d.sub)
        // 90 / 720 ≈ 12.5% → 13%
        assertEquals(13, d.percent)
    }

    @Test
    fun `describe charge overtime keeps real minutes`() {
        // 44.7 小时 = 2682 分钟（AGENTS.md 记录的最长真实记录之一）
        val d = ChargeCore.describeCharge(2682)
        assertEquals(2682, d.minutes)   // 不截断
        assertTrue(d.overtime)
        assertEquals("44 小时 42 分钟", d.elapsed)
        assertEquals("", d.remaining)
        assertEquals("已超过预计的 12 小时", d.sub)
        assertEquals(100, d.percent)    // 进度封顶
    }

    @Test
    fun `describe charge exactly twelve hours`() {
        val d = ChargeCore.describeCharge(ChargeCore.CAP_MINUTES)
        assertFalse(d.overtime)
        assertEquals(100, d.percent)
        assertEquals("预计最多剩余 0 分钟", d.sub)
    }

    @Test
    fun `describe charge unknown elapsed`() {
        val d = ChargeCore.describeCharge(null)
        assertNull(d.minutes)
        assertEquals(0, d.percent)
        assertEquals("时长未知", d.elapsed)
        assertEquals("预计最多充 12 小时", d.sub)
    }

    @Test
    fun `describe charge falls back to charging since`() {
        val now = 1_700_000_000_000L
        val since = now - 30 * 60_000L   // 30 分钟前
        val d = ChargeCore.describeCharge(null, chargingSinceMillis = since, nowMillis = now)
        assertEquals(30, d.minutes)
        assertEquals("30 分钟", d.elapsed)
    }

    @Test
    fun `parse charging since keeps offset clock`() {
        // 参考端 formatClock(Date.parse(chargingSince))：按原字符串时区取 HH:mm，不转 UTC
        val millis = ChargeCore.parseChargingSinceMillis("2026-12-14T08:00:00+08:00")
        assertEquals(1_797_206_400_000L, millis)   // 2026-12-14T00:00:00Z
        assertEquals("08:00", ChargeCore.chargingSinceClock("2026-12-14T08:00:00+08:00"))
        // 带毫秒与 Z 的 ISO 同样可解析
        assertEquals("23:59", ChargeCore.chargingSinceClock("2026-12-13T23:59:59.123Z"))
        // 空串 / 非法串不编造起充时刻
        assertNull(ChargeCore.parseChargingSinceMillis(null))
        assertNull(ChargeCore.parseChargingSinceMillis(""))
        assertNull(ChargeCore.parseChargingSinceMillis("not-a-time"))
        assertEquals("", ChargeCore.chargingSinceClock("not-a-time"))
    }

    @Test
    fun `device longest charging falls back to charging since`() {
        val now = 1_797_206_400_000L
        // elapsedMinutes 缺失时用 chargingSince 推算（参考端 charge-core.ts:241）
        val connectors = listOf(
            ChargeCore.ConnectorRef(
                "S1", "1", "CHARGING", null, null,
                chargingSince = "2026-12-14T06:00:00+08:00",   // 2 小时前
            ),
            ChargeCore.ConnectorRef("S1", "2", "CHARGING", 30, null),
        )
        val d = ChargeCore.deviceLongestCharging(connectors, nowMillis = now)!!
        assertEquals(120, d.minutes)
        assertEquals("2 小时", d.elapsed)
    }

    @Test
    fun `cap progress clamps to twelve hours`() {
        assertEquals(0f, ChargeCore.capProgress(null), 0.01f)
        assertEquals(0f, ChargeCore.capProgress(-5), 0.01f)
        assertEquals(0f, ChargeCore.capProgress(0), 0.01f)
        // 360 分钟 = 50%
        assertEquals(50f, ChargeCore.capProgress(360), 0.01f)
        // 超过 720 一律 100%
        assertEquals(100f, ChargeCore.capProgress(900), 0.01f)
        assertEquals(100f, ChargeCore.capProgress(5000), 0.01f)
    }

    @Test
    fun `elapsed label follows the contract wording`() {
        // 不得出现「单次上限」「单次安全上限」
        val normal = ChargeCore.elapsedLabel(90)
        assertEquals("已充 1 小时 30 分钟 · 预计最多充 12 小时", normal)
        assertFalse(normal.contains("上限"))
        val over = ChargeCore.elapsedLabel(2682)
        assertTrue(over.contains("已超过 12 小时"))
        assertEquals("充电时长未知", ChargeCore.elapsedLabel(null))
    }

    @Test
    fun `tc11 checks CAP_MINUTES elapsedLabel 60 and 720 zoneLabel and GCJ to WGS precision`() {
        assertEquals(720, ChargeCore.CAP_MINUTES)
        assertEquals("已充 1 小时 · 预计最多充 12 小时", ChargeCore.elapsedLabel(60))
        assertEquals("已充 12 小时 · 预计最多充 12 小时", ChargeCore.elapsedLabel(720))
        assertEquals("北区", ChargeCore.zoneLabel("north"))
        assertEquals("南区", ChargeCore.zoneLabel("SOUTH"))
        assertNull(ChargeCore.zoneLabel(null))
        assertNull(ChargeCore.zoneLabel("west"))

        // 乾园1号楼后端 GCJ-02 (112.427, 34.602028) 纠偏后应逼近实测 WGS-84 标定点 (112.42082, 34.60305)（<30m）
        val wgs = ChargeCore.gcj02ToWgs84Coord(112.427, 34.602028)!!
        val drift = ChargeCore.haversineMeters(wgs, 112.42082 to 34.60305)!!
        assertTrue("drift=$drift", drift < 30.0)
    }

    // ── 满载与占用率（CONTRACT §4.3）────────────────────────────────────

    @Test
    fun `full station hint never invents queue minutes`() {
        // 没有排队分钟数
        assertFalse(ChargeCore.fullStationHint(30).contains("排队"))
        assertEquals("已满 · 无空闲口", ChargeCore.fullStationHint(null))
        assertEquals("有插口刚起充 · 预计最多再 12 小时", ChargeCore.fullStationHint(0))
        assertEquals("最久已充 30 分钟 · 预计最多再 11 小时 30 分钟", ChargeCore.fullStationHint(30))
        assertTrue(ChargeCore.fullStationHint(900).contains("已超过 12 小时"))
    }

    @Test
    fun `is full uses free ports not occupancy`() {
        assertTrue(ChargeCore.isFull(totalPorts = 10, freePorts = 0))
        assertFalse(ChargeCore.isFull(totalPorts = 10, freePorts = 1))
        // totalPorts = 0 是离线/未接入，不是满载
        assertFalse(ChargeCore.isFull(totalPorts = 0, freePorts = 0))
    }

    @Test
    fun `occupancy label matches the contract thresholds`() {
        assertEquals("未接入插口数据", ChargeCore.occupancyLabel(0, 0))
        assertEquals("已满 · 无空闲口", ChargeCore.occupancyLabel(10, 0))
        // 10 口中 1 空闲 → 90% → 紧张占用
        assertEquals("90% 紧张占用", ChargeCore.occupancyLabel(10, 1))
        // 10 口中 5 空闲 → 50% → 过硬充裕
        assertEquals("车位极充裕 · 推荐前往", ChargeCore.occupancyLabel(10, 5))
        // 10 口中 3 空闲 → 70% → 占用
        assertEquals("70% 占用", ChargeCore.occupancyLabel(10, 3))
    }

    @Test
    fun `occupancy percent handles offline and full`() {
        assertEquals(0, ChargeCore.occupancyPercent(0, 0))
        assertEquals(100, ChargeCore.occupancyPercent(10, 0))
        assertEquals(50, ChargeCore.occupancyPercent(10, 5))
    }

    // ── 主键（CONTRACT §4.5）────────────────────────────────────────────

    @Test
    fun `fav key format and validity`() {
        assertEquals("zzsx|乾园8号楼|1", ChargeCore.favKeyOf("zzsx", "乾园8号楼", "1"))
        assertEquals("zzsx|乾园8号楼|", ChargeCore.favKeyOf("zzsx", "乾园8号楼", null))
        // 空分隔串无效
        assertFalse(ChargeCore.isValidFavKey("||"))
        assertFalse(ChargeCore.isValidFavKey(""))
        assertFalse(ChargeCore.isValidFavKey("zzsx|乾园8号楼"))
        assertTrue(ChargeCore.isValidFavKey("zzsx|乾园8号楼|1"))
        assertTrue(ChargeCore.isValidFavKey("zzsx|乾园8号楼|"))
    }

    @Test
    fun `port key formats`() {
        assertEquals("zzsx|port|S1|05", ChargeCore.portKeyOf("zzsx", "S1", "05"))
        assertEquals("port:zzsx:S1:05", ChargeCore.notifyPortKeyOf("zzsx", "S1", "05"))
        assertEquals("", ChargeCore.portKeyOf("zzsx", "S1", ""))
        assertEquals("", ChargeCore.notifyPortKeyOf("", "S1", "05"))
    }

    // ── 距离（CONTRACT §4.6）────────────────────────────────────────────

    @Test
    fun `distance label never fabricates`() {
        assertEquals("距离未知", ChargeCore.distanceLabel(null))
        assertEquals("距离未知", ChargeCore.distanceLabel(Double.NaN))
        assertEquals("距离未知", ChargeCore.distanceLabel(-5.0))
        assertEquals("120 m", ChargeCore.distanceLabel(120.0))
        assertEquals("999 m", ChargeCore.distanceLabel(999.4))
        assertEquals("1.2 km", ChargeCore.distanceLabel(1234.0))
    }

    @Test
    fun `walking hint only for known short distances`() {
        assertEquals("", ChargeCore.walkingHint(null))
        assertEquals("", ChargeCore.walkingHint(4000.0))
        // 300m / 75 = 4 分钟
        assertEquals("步行约 4 分钟", ChargeCore.walkingHint(300.0))
        // 极小距离至少 1 分钟
        assertEquals("步行约 1 分钟", ChargeCore.walkingHint(10.0))
    }

    @Test
    fun `haversine distance is stable`() {
        // 开元中心 → 西苑中心约 6.7 公里
        val ky = 112.4152 to 34.6032
        val xy = 112.3674 to 34.6634
        val d = ChargeCore.haversineMeters(ky, xy)!!
        assertTrue("实际 $d", d in 6_000.0..8_000.0)
        // 同点为 0
        assertEquals(0.0, ChargeCore.haversineMeters(ky, ky)!!, 0.01)
        // 无效输入
        assertNull(ChargeCore.haversineMeters(null, xy))
        assertNull(ChargeCore.haversineMeters(ky, Double.NaN to 34.6))
        assertNull(ChargeCore.haversineMeters(0.0 to 100.0, ky))
    }

    // ── 坐标纠偏（CONTRACT §4.6）───────────────────────────────────────

    @Test
    fun `gcj to wgs84 shifts the coordinate slightly southwest`() {
        // 开元校区附近 GCJ-02 (112.4152, 34.6032)
        val wgs = ChargeCore.gcj02ToWgs84Coord(112.4152, 34.6032)!!
        // 参考公式（与 charge-core.ts 逐字一致）在洛阳附近：经度变小、纬度变大
        assertTrue("wgs lng ${wgs.first}", wgs.first < 112.4152)
        assertTrue("wgs lat ${wgs.second}", wgs.second > 34.6032)
        // 偏移量在数百米内（0.01° ≈ 1km）
        assertTrue(abs(wgs.first - 112.4152) < 0.01)
        assertTrue(abs(wgs.second - 34.6032) < 0.01)
    }

    @Test
    fun `gcj to wgs84 rejects invalid coordinates`() {
        assertNull(ChargeCore.gcj02ToWgs84Coord(null, 34.6))
        assertNull(ChargeCore.gcj02ToWgs84Coord(112.4, null))
        assertNull(ChargeCore.gcj02ToWgs84Coord(0.0, 0.0))
        assertNull(ChargeCore.gcj02ToWgs84Coord(200.0, 34.6))
        assertNull(ChargeCore.gcj02ToWgs84Coord(112.4, 100.0))
        assertNull(ChargeCore.gcj02ToWgs84Coord(Double.NaN, 34.6))
    }

    @Test
    fun `gcj to wgs84 passes foreign coordinates through`() {
        // 东京（境外）不做纠偏
        val (lng, lat) = ChargeCore.gcj02ToWgs84Coord(139.6917, 35.6895)!!
        assertEquals(139.6917, lng, 1e-6)
        assertEquals(35.6895, lat, 1e-6)
    }

    @Test
    fun `resolve station coord prefers calibration`() {
        val calibrated = mapOf("乾园8号楼" to (112.422179 to 34.60178))
        val r = ChargeCore.resolveStationCoord(
            name = "乾园8号楼", lng = 112.4210, lat = 34.6020, calibrated = calibrated,
        )
        assertEquals(112.422179 to 34.60178, r)
        // 没有校准点时走 GCJ 纠偏
        val r2 = ChargeCore.resolveStationCoord("未知楼", 112.4210, 34.6020)!!
        assertTrue(r2.first < 112.4210)
        // 完全无坐标 → null
        assertNull(ChargeCore.resolveStationCoord("未知楼", null, null))
    }

    // ── 状态统计与排序 ──────────────────────────────────────────────────

    @Test
    fun `count by status covers all five states`() {
        val connectors = listOf(
            ChargeCore.ConnectorRef("S1", "1", "AVAILABLE", null, null),
            ChargeCore.ConnectorRef("S1", "2", "CHARGING", 30, 1200.0),
            ChargeCore.ConnectorRef("S1", "3", "FAULT", null, null),
            ChargeCore.ConnectorRef("S1", "4", "OFFLINE", null, null),
            ChargeCore.ConnectorRef("S1", "5", "SOMETHING", null, null),
        )
        val counts = ChargeCore.countByStatus(connectors)
        assertEquals(1, counts["AVAILABLE"])
        assertEquals(1, counts["CHARGING"])
        assertEquals(1, counts["FAULT"])
        assertEquals(1, counts["OFFLINE"])
        // 非空但未知的状态字符串不计数（与参考站 `if (status in out)` 一致）
        assertEquals(0, counts["UNKNOWN"])
        // 缺省/空状态才计入 UNKNOWN
        val blankCounts = ChargeCore.countByStatus(
            listOf(ChargeCore.ConnectorRef("S1", "1", "", null, null)),
        )
        assertEquals(1, blankCounts["UNKNOWN"])
    }

    @Test
    fun `device longest charging picks the max`() {
        val connectors = listOf(
            ChargeCore.ConnectorRef("S1", "1", "CHARGING", 30, null),
            ChargeCore.ConnectorRef("S1", "2", "CHARGING", 120, null),
            ChargeCore.ConnectorRef("S1", "3", "AVAILABLE", null, null),
        )
        val d = ChargeCore.deviceLongestCharging(connectors)!!
        assertEquals(120, d.minutes)
        // 没有充电中的插口 → null
        assertNull(
            ChargeCore.deviceLongestCharging(
                listOf(ChargeCore.ConnectorRef("S1", "1", "AVAILABLE", null, null)),
            ),
        )
    }

    @Test
    fun `recommend port returns first available raw id`() {
        val connectors = listOf(
            ChargeCore.ConnectorRef("S1", "01", "CHARGING", 10, null),
            ChargeCore.ConnectorRef("S1", "02", "AVAILABLE", null, null),
            ChargeCore.ConnectorRef("S1", "03", "AVAILABLE", null, null),
        )
        // 原号返回，不补零
        assertEquals("02", ChargeCore.recommendPort(connectors))
        assertEquals("", ChargeCore.recommendPort(emptyList()))
    }

    @Test
    fun `sort rows puts free first then distance`() {
        data class Row(val name: String, val free: Int, val dist: Double?, val max: Int?)

        fun sort(mode: ChargeCore.SortMode) = ChargeCore.sortRows(
            rows = listOf(
                Row("远满", 0, 100.0, 500),
                Row("近满", 0, 50.0, null),
                Row("远空", 3, 900.0, 10),
                Row("近空", 1, 200.0, 30),
            ),
            mode = mode,
            freeOf = { it.free },
            distanceOf = { it.dist },
            maxElapsedOf = { it.max },
            nameOf = { it.name },
        ).map { it.name }

        assertEquals(listOf("近空", "远空", "近满", "远满"), sort(ChargeCore.SortMode.DISTANCE))
        assertEquals(listOf("远空", "近空", "近满", "远满"), sort(ChargeCore.SortMode.FREE))
        assertEquals(listOf("远满", "近空", "远空", "近满"), sort(ChargeCore.SortMode.ELAPSED))
    }

    @Test
    fun `sort rows treats null distance as 999999`() {
        data class Row(val name: String, val dist: Double?)
        val out = ChargeCore.sortRows(
            rows = listOf(Row("无距离", null), Row("有距离", 300.0)),
            mode = ChargeCore.SortMode.DISTANCE,
            freeOf = { 1 },
            distanceOf = { it.dist },
            maxElapsedOf = { null },
            nameOf = { it.name },
        ).map { it.name }
        assertEquals(listOf("有距离", "无距离"), out)
    }

    // ── 文案与状态 ──────────────────────────────────────────────────────

    @Test
    fun `provider labels match the backend`() {
        assertEquals("双新电器", ChargeCore.providerLabel("zzsx"))
        assertEquals("充电桩平台", ChargeCore.providerLabel("cdz"))
        assertEquals("乐摇摇", ChargeCore.providerLabel("leyaoyao"))
        assertEquals("大功率快充", ChargeCore.providerLabel("isfdz"))
        assertEquals("未知平台", ChargeCore.providerLabel(""))
        assertEquals("自定义", ChargeCore.providerLabel("自定义"))
    }

    @Test
    fun `display name normalizes backend station names`() {
        assertEquals("乾园8号楼", ChargeCore.displayName("河科大开元校区乾园8"))
        assertEquals("德园1号楼", ChargeCore.displayName("河科大德园1"))
        assertEquals("小北门大功率1", ChargeCore.displayName("河科大小北门大功率1"))
        assertEquals("致远楼1", ChargeCore.displayName("河科大开元校区致远楼1"))
        // 兜底只去前缀
        assertEquals("工程试验中心", ChargeCore.displayName("河科大开元校区工程试验中心"))
        assertEquals("未知点位", ChargeCore.displayName("  "))
        // 无前缀原样
        assertEquals("图书馆", ChargeCore.displayName("图书馆"))
    }

    @Test
    fun `status labels and colors cover the contract`() {
        assertEquals("空闲", ChargeCore.STATUS_LABELS["AVAILABLE"])
        assertEquals("充电中", ChargeCore.STATUS_LABELS["CHARGING"])
        assertEquals("故障", ChargeCore.STATUS_LABELS["FAULT"])
        assertEquals("离线", ChargeCore.STATUS_LABELS["OFFLINE"])
        assertEquals("未知", ChargeCore.STATUS_LABELS["UNKNOWN"])
        assertEquals("#34C759", ChargeCore.STATUS_COLORS["AVAILABLE"])
        assertEquals("UNKNOWN", ChargeCore.normalizeStatus("bogus"))
        assertEquals("AVAILABLE", ChargeCore.normalizeStatus("available"))
    }

    // ── 站点插口展开 ────────────────────────────────────────────────────

    @Test
    fun `site ports keeps device ownership`() {
        val devices = listOf(
            ChargeCore.DevicePorts(
                stationId = "S1",
                connectors = listOf(
                    ChargeCore.ConnectorRef("", "01", "AVAILABLE", null, null),
                    ChargeCore.ConnectorRef("", "02", "CHARGING", 60, null),
                ),
            ),
            ChargeCore.DevicePorts(
                stationId = "S2",
                connectors = listOf(ChargeCore.ConnectorRef("", "01", "AVAILABLE", null, null)),
            ),
        )
        val ports = ChargeCore.sitePorts(devices, freePorts = 2, totalPorts = 3)
        assertEquals(3, ports.connectors.size)
        // 每台设备的插口都带上自己的 stationId
        assertEquals(listOf("S1", "S1", "S2"), ports.connectors.map { it.stationId })
        assertEquals("", ports.notice)
        assertEquals(2, ports.deviceCount)
        assertEquals(0, ports.missingDeviceCount)
    }

    @Test
    fun `site ports reports missing device details`() {
        val devices = listOf(
            ChargeCore.DevicePorts(stationId = "S1", connectors = emptyList()),
            ChargeCore.DevicePorts(
                stationId = "S2",
                connectors = listOf(ChargeCore.ConnectorRef("", "1", "AVAILABLE", null, null)),
            ),
        )
        val ports = ChargeCore.sitePorts(devices, freePorts = 5, totalPorts = 10)
        assertEquals(1, ports.missingDeviceCount)
        assertTrue(ports.notice.contains("另有 1 台设备未提供插口明细"))
        assertTrue(ports.notice.contains("空闲 5 / 总端口 10"))
    }

    @Test
    fun `site ports without connectors explains station summary`() {
        val ports = ChargeCore.sitePorts(emptyList(), freePorts = null, totalPorts = null)
        assertEquals(0, ports.connectors.size)
        assertTrue(ports.notice.contains("该站未提供插口明细"))
        assertTrue(ports.notice.contains("未知"))
    }
}
