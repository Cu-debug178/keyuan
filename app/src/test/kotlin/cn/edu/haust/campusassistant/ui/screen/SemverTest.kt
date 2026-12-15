package cn.edu.haust.campusassistant.ui.screen

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * TC-10 回归：SemVer 预发布比较（对齐参考端 `updater.ts:168-208`）。
 *
 * 旧实现用 `Regex("^(\\d+)\\.(\\d+)\\.(\\d+)")` 只取前三段，把 `-beta.N` 丢掉，
 * 于是 `0.2.0-beta.2` 被当成正式版 `0.2.0`（更新提示误报）、
 * `beta.2` 与 `beta.1` 被判相等（Beta 渠道排序错乱）。
 */
class SemverTest {

    @Test
    fun `stable release beats same-version prerelease`() {
        assertTrue(Semver.compare("0.2.0", "0.2.0-beta.2") > 0)
        assertTrue(Semver.compare("0.2.0-beta.2", "0.2.0") < 0)
    }

    @Test
    fun `prerelease numeric segments compare numerically`() {
        assertTrue(Semver.compare("0.2.0-beta.2", "0.2.0-beta.1") > 0)
        assertTrue(Semver.compare("0.2.0-beta.10", "0.2.0-beta.2") > 0)
    }

    @Test
    fun `shorter prerelease is smaller`() {
        assertTrue(Semver.compare("1.0.0-alpha", "1.0.0-alpha.1") < 0)
        assertTrue(Semver.compare("1.0.0-alpha.1", "1.0.0-alpha") > 0)
    }

    @Test
    fun `numeric segment sorts below alphabetic segment`() {
        // SemVer §11.4.4：数字标识符优先级低于字母标识符
        assertTrue(Semver.compare("1.0.0-1", "1.0.0-alpha") < 0)
        assertTrue(Semver.compare("1.0.0-alpha", "1.0.0-1") > 0)
    }

    @Test
    fun `major minor patch ordered first`() {
        assertTrue(Semver.compare("1.0.0", "0.9.9") > 0)
        assertTrue(Semver.compare("0.3.4", "0.3.3") > 0)
        assertTrue(Semver.compare("0.3.4", "0.3.4") == 0)
    }

    @Test
    fun `v prefix is tolerated in both cases`() {
        assertTrue(Semver.compare("v0.3.5", "0.3.4") > 0)
        assertTrue(Semver.compare("V0.3.5", "0.3.4") > 0)
        assertEquals(0, Semver.compare("  v0.3.4  ", "0.3.4"))
    }

    @Test
    fun `unparseable versions fall back to deterministic string comparison`() {
        assertEquals("abc".compareTo("abd"), Semver.compare("abc", "abd"))
        assertNull(Semver.parse("abc"))
        assertNull(Semver.parse("1.2"))
    }

    @Test
    fun `parse keeps prerelease segments typed`() {
        val beta = Semver.parse("0.2.0-beta.10")
        assertEquals(listOf<Any>("beta", 10), beta?.pre)
        val plain = Semver.parse("0.2.0")
        assertEquals(emptyList<Any>(), plain?.pre)
    }
}
