package cn.edu.haust.campusassistant.core.capability

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** 触觉 90ms 全局防抖回归（参考端 `haptics.ts:9-17`，v0.3.5 新增）。 */
class HapticDebounceTest {

    @Test
    fun `first haptic always passes`() {
        assertTrue(HapticDebounce.allow(nowMs = 1_000L, lastMs = 0L))
    }

    @Test
    fun `interval below 90ms is swallowed and exactly 90ms passes`() {
        assertFalse(HapticDebounce.allow(nowMs = 1_089L, lastMs = 1_000L))
        assertTrue(HapticDebounce.allow(nowMs = 1_090L, lastMs = 1_000L))
    }

    @Test
    fun `rapid repeated taps only vibrate once within 90ms window`() {
        var last = 0L
        var fired = 0
        listOf(100L, 110L, 130L, 160L, 189L, 190L).forEach { now ->
            if (HapticDebounce.allow(now, last)) {
                fired += 1
                last = now
            }
        }
        // 100 放行；110/130/160/189 均 <90ms 被吞；190 = 100+90 放行
        assertTrue(fired == 2)
    }

    @Test
    fun `custom min interval is honoured`() {
        assertFalse(HapticDebounce.allow(nowMs = 200L, lastMs = 0L, minMs = 500L))
        assertTrue(HapticDebounce.allow(nowMs = 500L, lastMs = 0L, minMs = 500L))
    }
}
