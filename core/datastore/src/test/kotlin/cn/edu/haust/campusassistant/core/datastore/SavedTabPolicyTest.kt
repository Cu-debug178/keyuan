package cn.edu.haust.campusassistant.core.datastore

import org.junit.Assert.assertEquals
import org.junit.Test

/** 四栏底栏 lastTab 兼容回归（参考端 `snapshot.ts:137-143`；资料 tab 已移除）。 */
class SavedTabPolicyTest {

    @Test
    fun `four tabs are preserved`() {
        listOf("home", "study", "chargers", "mine").forEach {
            assertEquals(it, SavedTabPolicy.normalize(it))
        }
    }

    @Test
    fun `legacy resources tab falls back to home`() {
        assertEquals("home", SavedTabPolicy.normalize("resources"))
    }

    @Test
    fun `legacy schedule maps to study and legacy notices maps to home`() {
        assertEquals("study", SavedTabPolicy.normalize("schedule"))
        assertEquals("home", SavedTabPolicy.normalize("notices"))
    }

    @Test
    fun `unknown blank and null values fall back to home`() {
        assertEquals("home", SavedTabPolicy.normalize("dashboard"))
        assertEquals("home", SavedTabPolicy.normalize("unknown"))
        assertEquals("home", SavedTabPolicy.normalize(""))
        assertEquals("home", SavedTabPolicy.normalize(null))
    }

    @Test
    fun `chaoxing last account trims and caps length`() {
        assertEquals("13800138000", sanitizeChaoxingAccount("  13800138000 \n"))
        assertEquals("", sanitizeChaoxingAccount("   "))
        assertEquals(64, sanitizeChaoxingAccount("a".repeat(80)).length)
    }
}
