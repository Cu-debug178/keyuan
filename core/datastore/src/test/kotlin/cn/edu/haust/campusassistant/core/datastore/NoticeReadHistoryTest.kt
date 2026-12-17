package cn.edu.haust.campusassistant.core.datastore

import org.junit.Assert.assertEquals
import org.junit.Test

class NoticeReadHistoryTest {
    @Test
    fun noticeHistoryDropsOnlyTheOldestReadKeys() {
        val keys = (1..600).map { "school:$it" }
        val updated = mergeReadNoticeHistory(keys, listOf("school:1", "", "school:601", "jwc:1", "school:601"))
        assertEquals(keys.drop(2) + listOf("school:601", "jwc:1"), updated)
    }
}
