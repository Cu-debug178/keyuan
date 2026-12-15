package cn.edu.haust.campusassistant

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import org.junit.Assert.*
import org.junit.Test
import cn.edu.haust.campusassistant.core.network.ChargeBackend

class ChargeSnapshotTest {
    @Test
    fun `new snapshots preserve jump metadata online status and the exact connector fields`() {
        val device = ChargeJson.parse(
            """{"provider":"zzsx","stationId":"K001","name":"乾园","online":true,
                "jump":{"name":"平台小程序","appId":"testApp","path":"test/path"},
                "connectors":[{"connectorId":"00","status":"CHARGING","chargingSince":"2026-12-14T08:00:00+08:00"}]}""",
        )!!
        val list = ChargeBackend.StationList(3, null, false, null, 1, 1, 0, 1, listOf(device))
        val disk = ChargeJson.parse(ChargeJson.snapshot(list, 1000).toString())!!
        val item = (disk.getValue("items") as JsonArray).single() as JsonObject
        assertEquals(device, item)
        val restored = ChargeJson.device(item)
        assertTrue(restored.online)
        assertEquals("平台小程序", restored.jumpName)
        assertEquals("testApp", restored.jumpAppId)
        assertEquals("00", restored.connectors.single().connectorId)
        assertEquals("2026-12-14T08:00:00+08:00", restored.connectors.single().chargingSince)
    }

    @Test
    fun `older cache restores flattened jump metadata without inventing online status`() {
        val legacy = ChargeJson.parse("""{"jumpName":"平台小程序","jumpAppId":"testApp"}""")!!
        assertEquals("平台小程序", ChargeJson.device(legacy).jumpName)
        assertEquals("testApp", ChargeJson.device(legacy).jumpAppId)
        assertFalse(ChargeJson.device(legacy).online)
    }
}
