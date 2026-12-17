package cn.edu.haust.campusassistant

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotSame
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class BannerMessagesTest {
    @Test
    fun equalTextReplacesTheMessageAndOldTimerCannotDismissIt() {
        val state = BannerMessages()
        state.show("同步完成")
        val old = checkNotNull(state.current.value)
        state.show("同步完成")
        val replacement = checkNotNull(state.current.value)
        assertNotSame(old, replacement)
        state.dismiss(old)
        assertEquals(replacement, state.current.value)
        state.dismiss(replacement)
        assertNull(state.current.value)
    }

    @Test
    fun backgroundDeliveryClaimsAnEmptyBannerWithoutOverwritingIt() {
        val state = BannerMessages()
        assertTrue(state.showIfVacant("插口 1"))
        assertFalse(state.showIfVacant("插口 2"))
        assertEquals("插口 1", state.current.value?.text)
    }
}
