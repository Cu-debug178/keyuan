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
}
