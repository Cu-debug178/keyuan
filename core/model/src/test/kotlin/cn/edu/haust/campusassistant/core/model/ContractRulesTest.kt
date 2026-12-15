package cn.edu.haust.campusassistant.core.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 契约 §4 核心业务规则的回归测试。
 *
 * 这些规则是「跨端必须一致」的硬约束 —— 每条都对应过真实事故
 * （插口 +1 让人白跑、满载误判、favKey 对不上导致收藏丢失）。
 */
class ContractRulesTest {

    // ---------- §4.1 插口编号必须用平台原始 ID ----------
    @Test
    fun `connectorId keeps platform value without increment`() {
        val c = Connector(connectorId = "5", status = PortStatus.AVAILABLE)
        // 平台给 5，展示必须还是 5（补零成 05），绝不能变成 06
        assertEquals("05", c.displayNo)
    }

    @Test
    fun `connectorId with gap is not renumbered`() {
        // 平台跳过 2 号（坏了不返回），列表里是 1,3,4
        val list = listOf("1", "3", "4").map {
            Connector(connectorId = it, status = PortStatus.AVAILABLE)
        }
        assertEquals(listOf("01", "03", "04"), list.map { it.displayNo })
    }

    @Test
    fun `non numeric connector id passes through unchanged`() {
        val c = Connector(connectorId = "A1", status = PortStatus.UNKNOWN)
        assertEquals("A1", c.displayNo)
    }

    // ---------- §4.3 满载判定用 freePorts == 0 ----------
    @Test
    fun `station with zero free ports is full`() {
        val s = Station(
            id = "1", provider = "zzsx", name = "菁园1",
            totalPorts = 10, freePorts = 0, chargingPorts = 7, // 3 个故障/离线
        )
        // 占用率 = 非空闲占比 = (10-0)/10 = 100%。
        // 曾写错成 70（把 chargingPorts/totalPorts 当成占用率）——
        // 契约 §4.3 的「N% 占用」口径是非空闲占比，故障口也计入占用。
        // 关键结论不变：占用率 100% 只说明没有空位，
        // 而「满载」的判定必须用 freePorts == 0（totalPorts 为 0 时是离线）。
        assertEquals(100, s.occupancyPercent)
        assertTrue(s.isFull)
    }

    @Test
    fun `station with zero total ports is offline not full`() {
        val s = Station(
            id = "2", provider = "zzsx", name = "空站",
            totalPorts = 0, freePorts = 0, chargingPorts = 0,
        )
        // 契约明确：totalPorts === 0 → 离线/未接入，不是满载
        assertFalse(s.isFull)
        assertTrue(s.isOffline)
    }

    @Test
    fun `station with free ports is not full`() {
        val s = Station(
            id = "3", provider = "cdz", name = "乾园7",
            totalPorts = 8, freePorts = 1, chargingPorts = 7,
        )
        assertFalse(s.isFull)
        assertFalse(s.isOffline)
    }

    // ---------- §4.2 充电时长不截断 ----------
    @Test
    fun `long elapsed minutes are preserved not truncated`() {
        // 真实数据里最长 44.7 小时 = 2682 分钟，后端不得截到 720
        val c = Connector(connectorId = "1", status = PortStatus.CHARGING, elapsedMinutes = 2682)
        assertEquals(2682, c.elapsedMinutes)
        assertTrue(c.elapsedMinutes!! > 720)
    }

    // ---------- §4.5 跨端主键 ----------
    @Test
    fun `favKey format matches backend`() {
        assertEquals("zzsx|菁园1|jy1", favKey("zzsx", "菁园1", "jy1"))
    }

    @Test
    fun `portKey keeps platform connector id`() {
        assertEquals("zzsx|port|SGR00000312|5", portKey("zzsx", "SGR00000312", "5"))
    }

    @Test
    fun `empty favKey is invalid`() {
        assertFalse(isFavKeyValid(""))
        assertFalse(isFavKeyValid("||"))
        assertFalse(isFavKeyValid("zzsx||jy1"))
        assertTrue(isFavKeyValid("zzsx|菁园1|jy1"))
    }
}
