package cn.edu.haust.campusassistant

import org.junit.Assert.*
import org.junit.Test

class DormPowerFormatTest {
    private val room = PowerRoom(RoomOption("1", "开元"), RoomOption("4", "乾园4号楼"), RoomOption("100", "001"))

    @Test fun officialOptionEnvelopeFiltersPlaceholdersAndKeepsOrder() {
        val body = """{"IsSuccess":true,"Content":[{"value":"-1","label":"请选择"},{"value":"4","label":"乾园4号楼"},{"value":"4","label":"重复"},{"value":8,"label":"乾园8号楼"}]}"""
        assertEquals(listOf(RoomOption("4", "乾园4号楼"), RoomOption("8", "乾园8号楼")), DormPowerFormat.options(body))
        assertThrows(PowerLoginRequired::class.java) { DormPowerFormat.options("""{"RetCode":"N"}""") }
    }

    @Test fun parsesRemainingAndUsedElectricityWithoutGuessingUnits() {
        val envelope = """{"d":{"RetCode":"T","Content":{"Succ":true,"CzThirdInfo":{"DepName":"-2.5 度","State":"6.3 kWh","Czxm":"开元-乾园4号楼001"}}}}"""
        assertEquals(DormPowerReading(-2.5, 6.3, "开元-乾园4号楼001", 1000L), DormPowerFormat.reading(envelope, room, 1000L))
        assertNull(DormPowerFormat.kwh("25 元"))
        assertNull(DormPowerFormat.kwh("NaN"))
    }

    @Test fun listAndReadingKeepUpstreamStatusAndIdentity() {
        val options = """{"IsSuccess":true,"Content":[{"value":" 4 ","label":" 乾园4号楼 "}]}"""
        assertEquals(listOf(RoomOption("4", "乾园4号楼")), DormPowerFormat.options(options))
        val malformed = """{"IsSuccess":true,"RetMsg":"电控系统维护中","Content":{}}"""
        val listError = assertThrows(IllegalStateException::class.java) { DormPowerFormat.options(malformed) }
        assertEquals("电控系统维护中", listError.message)
        val unavailable = """{"RetCode":"T","Content":{"Succ":false,"Info":"<b>暂时停电</b>&nbsp;请稍后查询"}}"""
        val readError = assertThrows(IllegalStateException::class.java) { DormPowerFormat.reading(unavailable, room, 1000L) }
        assertEquals("暂时停电 请稍后查询", readError.message)
        val reading = """{"RetCode":"T","Content":{"CzThirdInfo":{"DepName":12.5}}}"""
        assertEquals("开元/乾园4号楼/001", DormPowerFormat.reading(reading, room, 1000L).title)
    }

    @Test fun roomLabelUsesDisplayNameOrAreaBuildingRoomLikeUpstream() {
        assertEquals("开元 乾园4号楼 001", room.label)
        assertEquals("开元-乾园4号楼001", room.copy(displayName = "开元-乾园4号楼001").label)
    }

}