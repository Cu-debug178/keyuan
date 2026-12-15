package cn.edu.haust.campusassistant.core.datastore

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.emptyPreferences
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * TC-10 更新每日节流与 F15 订阅学院过滤回归测试。
 */
class UpdateCheckThrottleTest {

    private class MemoryPreferencesDataStore : DataStore<Preferences> {
        private val state = MutableStateFlow(emptyPreferences())
        private val mutex = Mutex()
        override val data: Flow<Preferences> = state

        override suspend fun updateData(transform: suspend (t: Preferences) -> Preferences): Preferences =
            mutex.withLock {
                val next = transform(state.value)
                state.value = next
                next
            }
    }

    @Test
    fun `claimDay permits once per day skips duplicates and respects autoCheck`() {
        val initial = UpdateSettings(autoCheck = true, includeBeta = false, lastAutoCheckDay = "")
        val first = initial.claimDay("2026-12-15")
        assertNotNull(first)
        assertEquals("", first!!.first.lastAutoCheckDay)
        assertEquals("2026-12-15", first.second.lastAutoCheckDay)

        assertNull(first.second.claimDay("2026-12-15"))

        val nextDay = first.second.claimDay("2026-12-16")
        assertNotNull(nextDay)
        assertEquals("2026-12-16", nextDay!!.second.lastAutoCheckDay)

        val disabled = UpdateSettings(autoCheck = false, lastAutoCheckDay = "")
        assertNull(disabled.claimDay("2026-12-15"))
    }

    @Test
    fun `AppPrefs claimUpdateCheck persists daily gate and filters invalid colleges`() = runBlocking {
        val prefs = AppPrefs(MemoryPreferencesDataStore(), validCollegeIds = setOf("jd", "rj", "dx"))

        val first = prefs.claimUpdateCheck("2026-12-15")
        assertNotNull(first)
        assertTrue(first!!.autoCheck)
        assertNull(prefs.claimUpdateCheck("2026-12-15"))
        assertNotNull(prefs.claimUpdateCheck("2026-12-16"))

        prefs.setUpdateSettings(UpdateSettings(autoCheck = false, lastAutoCheckDay = ""))
        assertNull(prefs.claimUpdateCheck("2026-12-17"))

        prefs.setSubscribedColleges(listOf(" invalid ", "rj", "rj", "jd", "dx", "fake"))
        val current = prefs.preferences.first()
        assertEquals(listOf("rj", "jd", "dx"), current.subscribedColleges)
        assertFalse(current.updateSettings.autoCheck)
    }
}
