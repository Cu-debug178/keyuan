package cn.edu.haust.campusassistant

import org.junit.Assert.*
import org.junit.Test
import cn.edu.haust.campusassistant.feature.notices.NoticeItem
import java.time.LocalDate

class CampusDailyPushTest {
    private fun notice(id: String, day: String) = NoticeItem("jwc", "教务处", id, "公告 " + id, day, "", "https://jwc.haust.edu.cn/info/1/" + id + ".htm")
    @Test fun digestFiltersOldAndPreviouslyDeliveredNotices() {
        val pinned = notice("1", "2026-12-14")
        val fresh = notice("2", "2026-12-15")
        assertEquals(listOf(fresh), CampusDailyPush.candidates(
            listOf(pinned, fresh, fresh, notice("3", "2026-12-13")), LocalDate.of(2026, 12, 15), setOf(pinned.key),
        ))
    }
    @Test fun lowPowerRepeatsOnlyAfter24HoursBelowPreference() {
        assertFalse(CampusDailyPush.shouldNotifyPower(10.0, 10, 2_000, 0))
        assertTrue(CampusDailyPush.shouldNotifyPower(9.5, 10, 2_000, 0))
        assertFalse(CampusDailyPush.shouldNotifyPower(9.5, 10, 86_400_999, 1000))
        assertTrue(CampusDailyPush.shouldNotifyPower(9.5, 10, 86_401_000, 1000))
    }
}
