package cn.edu.haust.campusassistant.core.common

import org.junit.Test
import org.junit.Assert.*
class ConnectorIdPreservationTest {
    @Test fun original() {
        val ids=listOf("00","1","3","5","0008","A9")
        assertEquals(ids,ids.map(::portLabel))
    }
}
class ElapsedDurationCopyTest {
    @Test fun longSession() {
        assertEquals("已充 44 小时 42 分钟（预计最多充 12 小时）",elapsedCopy(2682))
    }
}
