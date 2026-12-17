package cn.edu.haust.campusassistant.core.common

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * `ChargeRows` 聚合层回归测试。
 *
 * 断言来源：`kx_ref/apps/web/tests/charge-backend-test.mjs` §1「分组聚合」，
 * 以及 `ChargersPage.tsx` 的 `PortBarGrid` / `DetailView` 设备分组口径。
 *
 * 守住的红线（CONTRACT §4.4 / §4.5）：
 * - 组内求和 / 距离取 min / 最长已充取 max（并区分 null 与 0）
 * - 3 台以下取最近一台坐标，≥3 台取中位数
 * - 插口保留所属设备 `stationId`，不拍平
 * - `totalPorts = 0` 不是满载
 */
class ChargeRowsTest {

    private fun conn(
        stationId: String,
        connectorId: String,
        status: String = "AVAILABLE",
        elapsedMinutes: Int? = null,
        power: Double? = null,
    ) = ChargeCore.ConnectorRef(stationId, connectorId, status, elapsedMinutes, power)

    private fun zzsxDry(): List<ChargeRows.DeviceRow> = listOf(
        ChargeRows.DeviceRow(
            provider = "zzsx", stationId = "A", rawName = "乾园8", areaId = "27", zone = "north",
            totalPorts = 10, freePorts = 0, chargingPorts = 10, distanceMeters = 65.0,
            lat = 34.601, lng = 112.428, maxElapsedMinutes = 258, online = true,
            connectors = listOf(conn("A", "0", "CHARGING", 258)),
        ),
        ChargeRows.DeviceRow(
            provider = "zzsx", stationId = "B", rawName = "乾园8", areaId = "27", zone = "north",
            totalPorts = 10, freePorts = 1, chargingPorts = 9, distanceMeters = 40.0,
            lat = 34.602, lng = 112.429, maxElapsedMinutes = 313, online = true,
            connectors = listOf(conn("B", "01", "AVAILABLE")),
        ),
        ChargeRows.DeviceRow(
            provider = "zzsx", stationId = "C", rawName = "乾园8", areaId = "27", zone = "north",
            totalPorts = 10, freePorts = 0, chargingPorts = 10, distanceMeters = 90.0,
            lat = 34.600, lng = 112.427, maxElapsedMinutes = null, online = true,
        ),
    )

    private fun isfdzPower(): ChargeRows.DeviceRow = ChargeRows.DeviceRow(
        provider = "isfdz", stationId = "D", rawName = "河科大大功率", areaId = "10810",
        totalPorts = 0, freePorts = 0, chargingPorts = 0,
        distanceMeters = null, lat = null, lng = null, maxElapsedMinutes = null, online = false,
    )

    @Test
    fun `groupByStation 求和聚合与 key 构造`() {
        val rows = ChargeRows.group(zzsxDry() + isfdzPower())
        val dry = rows.first { it.key == "zzsx|乾园8|27" }
        assertEquals(3, dry.deviceCount)
        assertEquals(30, dry.totalPorts)
        assertEquals(1, dry.freePorts)
        assertEquals(29, dry.chargingPorts)
        assertEquals(40.0, dry.distanceMeters!!, 0.0)
        assertEquals(313, dry.maxElapsedMinutes)
        assertEquals("北区", dry.zoneLabel)
        assertFalse(dry.full)
    }

    @Test
    fun `三台以上坐标取中位数`() {
        val dry = ChargeRows.group(zzsxDry()).first { it.key == "zzsx|乾园8|27" }
        assertEquals(34.601, dry.lat!!, 1e-9)
        assertEquals(112.428, dry.lng!!, 1e-9)
    }

    @Test
    fun `不足三台坐标取最近一台`() {
        val rows = ChargeRows.group(
            listOf(
                ChargeRows.DeviceRow(
                    provider = "cdz", stationId = "X", rawName = "保障楼后01", areaId = "",
                    totalPorts = 10, freePorts = 5, lat = 34.61, lng = 112.43, distanceMeters = 120.0,
                ),
                ChargeRows.DeviceRow(
                    provider = "cdz", stationId = "Y", rawName = "保障楼后01", areaId = "",
                    totalPorts = 10, freePorts = 5, lat = 34.62, lng = 112.44, distanceMeters = 80.0,
                ),
            ),
        )
        assertEquals(1, rows.size)
        assertEquals(34.62, rows[0].lat!!, 1e-9)
        assertEquals(112.44, rows[0].lng!!, 1e-9)
        assertEquals("cdz|保障楼后01|", rows[0].key)
    }

    @Test
    fun `插口保留所属设备并保持原号`() {
        val dry = ChargeRows.group(zzsxDry()).first { it.key == "zzsx|乾园8|27" }
        assertEquals(listOf("0", "01"), dry.connectors.map { it.connectorId })
        assertEquals(listOf("A", "B"), dry.connectors.map { it.stationId })
    }

    @Test
    fun `totalPorts 为零不是满载且不编造坐标`() {
        val power = ChargeRows.group(listOf(isfdzPower())).first()
        assertEquals(0, power.totalPorts)
        assertFalse(power.full)
        assertNull(power.distanceMeters)
        assertNull(power.lat)
        assertEquals("距离未知", power.distanceText)
        assertEquals("未接入插口数据", power.occupancyText)
    }

    @Test
    fun `排序 距离模式有空闲优先且无距离排最后`() {
        val rows = ChargeRows.sort(ChargeRows.group(zzsxDry() + isfdzPower()), ChargeCore.SortMode.DISTANCE)
        assertEquals("zzsx|乾园8|27", rows.first().key)
        assertEquals("isfdz|河科大大功率|10810", rows.last().key)
    }

    @Test
    fun `排序 空闲数与已充时长模式`() {
        val rows = ChargeRows.group(zzsxDry() + isfdzPower())
        assertEquals(1, ChargeRows.sort(rows, ChargeCore.SortMode.FREE).first().freePorts)
        assertEquals(313, ChargeRows.sort(rows, ChargeCore.SortMode.ELAPSED).first().maxElapsedMinutes)
    }

    @Test
    fun `maxElapsedMinutes 区分 null 与 0`() {
        val zeros = listOf(
            ChargeRows.DeviceRow(provider = "zzsx", stationId = "A", rawName = "楼", totalPorts = 4, freePorts = 0, maxElapsedMinutes = 0),
            ChargeRows.DeviceRow(provider = "zzsx", stationId = "B", rawName = "楼", totalPorts = 4, freePorts = 0, maxElapsedMinutes = null),
        )
        assertEquals(0, ChargeRows.group(zeros).first().maxElapsedMinutes)

        val unknowns = listOf(
            ChargeRows.DeviceRow(provider = "zzsx", stationId = "A", rawName = "楼", totalPorts = 4, freePorts = 4),
        )
        assertNull(ChargeRows.group(unknowns).first().maxElapsedMinutes)
    }

    @Test
    fun `满载站点文案使用真实最长已充且不编造排队`() {
        val fullDevices = zzsxDry().map { it.copy(freePorts = 0, chargingPorts = 10) }
        val full = ChargeRows.group(fullDevices).first()
        assertEquals("最久已充 5 小时 13 分钟 · 预计最多再 6 小时 47 分钟", full.occupancyText)
        assertTrue(full.full)

        val tight = ChargeRows.group(zzsxDry()).first()
        assertEquals("97% 紧张占用", tight.occupancyText)

        val justStarted = ChargeRows.group(
            listOf(
                ChargeRows.DeviceRow(
                    provider = "zzsx", stationId = "A", rawName = "楼", totalPorts = 4,
                    freePorts = 0, chargingPorts = 4, maxElapsedMinutes = 0,
                ),
            ),
        ).first()
        assertEquals("有插口刚起充 · 预计最多再 12 小时", justStarted.occupancyText)
        assertFalse(justStarted.occupancyText.contains("排队"))
    }

    @Test
    fun `设备分组保留每台设备独立插口 不拍平`() {
        val devices = listOf(
            ChargeRows.DeviceRow(
                provider = "zzsx", stationId = "A", rawName = "乾园8", zone = "north", totalPorts = 2,
                freePorts = 1,
                connectors = listOf(
                    conn("A", "0", "CHARGING", 500),
                    conn("A", "01", "AVAILABLE"),
                ),
            ),
            ChargeRows.DeviceRow(
                provider = "zzsx", stationId = "B", rawName = "乾园8", zone = "south", totalPorts = 1,
                freePorts = 0,
                connectors = listOf(conn("B", "07", "FAULT")),
            ),
            ChargeRows.DeviceRow(
                provider = "zzsx", stationId = "C", rawName = "乾园8", zone = "south", totalPorts = 4,
                freePorts = 0,
            ),
        )
        val groups = ChargeRows.deviceGroups(devices)
        assertEquals(2, groups.size)
        assertEquals(listOf("A", "B"), groups.map { it.stationId })
        assertEquals(listOf("0", "01"), groups[0].connectors.map { it.connectorId })
        assertEquals(listOf("07"), groups[1].connectors.map { it.connectorId })
        assertEquals("1/2 空闲", groups[0].badge)
        assertEquals("已满", groups[1].badge)
        assertEquals("01", groups[0].recommend())
        assertEquals("", groups[1].recommend())
        assertTrue(ChargeRows.hasConnectors(devices))
    }

    @Test
    fun `设备分组底部文案 12 小时口径`() {
        val normal = ChargeRows.DeviceGroup(
            stationId = "A", zone = null, totalPorts = 2,
            connectors = listOf(conn("A", "0", "CHARGING", 585), conn("A", "1", "AVAILABLE")),
        )
        assertEquals("已充 9 小时 45 分钟 · 预计最多剩 2 小时 15 分钟", normal.footText())
        assertFalse(normal.footText().contains("上限"))

        val overtime = ChargeRows.DeviceGroup(
            stationId = "A", zone = null, totalPorts = 2,
            connectors = listOf(conn("A", "0", "CHARGING", 900)),
        )
        assertEquals("已充 15 小时（已超过 12 小时）", overtime.footText())

        val chargingOnly = ChargeRows.DeviceGroup(
            stationId = "A", zone = null, totalPorts = 2,
            connectors = listOf(conn("A", "0", "CHARGING", null), conn("A", "1", "FAULT")),
        )
        assertEquals("1 个端口充电中", chargingOnly.footText())

        val allFree = ChargeRows.DeviceGroup(
            stationId = "A", zone = null, totalPorts = 1,
            connectors = listOf(conn("A", "0", "AVAILABLE")),
        )
        assertEquals("全部空闲", allFree.footText())
    }

    @Test
    fun `双区筛选 北区包含无方位设备`() {
        val groups = listOf(
            ChargeRows.DeviceGroup("A", "north", 1, listOf(conn("A", "0"))),
            ChargeRows.DeviceGroup("B", null, 1, listOf(conn("B", "0"))),
            ChargeRows.DeviceGroup("C", "south", 1, listOf(conn("C", "0"))),
        )
        assertTrue(ChargeRows.hasDualZone(groups))
        assertEquals(listOf("A", "B"), ChargeRows.filterZone(groups, "north").map { it.stationId })
        assertEquals(listOf("C"), ChargeRows.filterZone(groups, "south").map { it.stationId })
        assertEquals(3, ChargeRows.filterZone(groups, "all").size)
        assertFalse(ChargeRows.hasDualZone(groups.take(2)))
    }

    @Test
    fun `空 provider 设备被忽略 空名回退 stationId 纯空白保留空名`() {
        val rows = ChargeRows.group(
            listOf(
                ChargeRows.DeviceRow(provider = "", stationId = "X", rawName = "楼", totalPorts = 1),
                ChargeRows.DeviceRow(provider = "zzsx", stationId = "A", rawName = "  ", totalPorts = 2, freePorts = 2),
                ChargeRows.DeviceRow(provider = "zzsx", stationId = "B", rawName = "", totalPorts = 1, freePorts = 1),
            ),
        )
        assertEquals(2, rows.size)
        // 对应原仓 charge-core.ts:381："  " 非空，trim 后成为 ""，不再回退 stationId。
        // 排序按 displayName.localeCompare："B" 排在「未知点位」之前。
        assertEquals("zzsx|B|", rows[0].key)
        assertEquals("zzsx||", rows[1].key)
        assertEquals("B", rows[0].rawName)
        assertEquals("", rows[1].rawName)
        assertEquals("未知点位", rows[1].name)
    }

    @Test
    fun `设备跳转字段只取第一台非空`() {
        val rows = ChargeRows.group(
            listOf(
                ChargeRows.DeviceRow(provider = "zzsx", stationId = "A", rawName = "楼", totalPorts = 1),
                ChargeRows.DeviceRow(
                    provider = "zzsx", stationId = "B", rawName = "楼", totalPorts = 1,
                    jumpName = "双新电器", jumpAppId = "wx123",
                ),
            ),
        ).first()
        assertNotNull(rows.jumpName)
        assertEquals("双新电器", rows.jumpName)
        assertEquals("wx123", rows.jumpAppId)
    }
    @Test fun stationKeepsFirstValidAppIdWithoutDisplayNameAndUnknownDistance() {
        val first = ChargeRows.DeviceRow(
            "zzsx", "first", "乾园", jumpAppId = "fixture-app",
            lat = 34.6, lng = 112.41, distanceMeters = Double.NaN,
        )
        val next = first.copy(
            stationId = "second", jumpName = "后来名称", jumpAppId = "fixture-second",
            lat = 34.65, lng = 112.45, distanceMeters = 50.0,
        )
        val row = ChargeRows.group(listOf(first, next)).single()
        assertEquals("fixture-app", row.jumpAppId)
        assertEquals(null, row.jumpName)
        assertEquals(34.65, row.lat)
        assertEquals(50.0, row.distanceMeters)
    }

}
