package top.qianze.campus.core.network

import okhttp3.HttpUrl.Companion.toHttpUrl
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.IOException

class CampusHttpClientTest {

    @Test
    fun domainGuardAllowsOfficialSchoolAndChaoxingOnly() {
        assertTrue(CampusDomainGuard.isAllowedUrl("https://jwgl-haust-edu-cn-s.haust.edu.cn/eams/courseTableForStd.action".toHttpUrl()))
        assertTrue(CampusDomainGuard.isAllowedUrl("https://jwc.haust.edu.cn/tzgg.htm".toHttpUrl()))
        assertTrue(CampusDomainGuard.isAllowedUrl("https://idle-classroom.haust.edu.cn/api/idleclassroom/campus".toHttpUrl()))
        assertTrue(CampusDomainGuard.isAllowedUrl("https://mooc1-api.chaoxing.com/work/stu-work".toHttpUrl()))
        assertTrue(CampusDomainGuard.isAllowedUrl("https://passport2.chaoxing.com/login".toHttpUrl()))
    }

    @Test
    fun domainGuardBlocksChargeServerAndExternalHosts() {
        assertFalse(CampusDomainGuard.isAllowedUrl("https://charge.qianze.top/api/v1/stations".toHttpUrl()))
        assertFalse(CampusDomainGuard.isAllowedUrl("https://evil.example.com/steal".toHttpUrl()))
        assertFalse(CampusDomainGuard.isAllowedUrl("https://haust.edu.cn.evil.com/phish".toHttpUrl()))
        assertThrows(IOException::class.java) {
            CampusDomainGuard.assertAllowed("https://charge.qianze.top/api/v1/favorites")
        }
    }

    @Test
    fun cookieJarExportsAndRestoresAcrossSessions() {
        val jar = CampusCookieJar()
        jar.importHeader("https://jwgl-haust-edu-cn-s.haust.edu.cn/eams/", "JSESSIONID=abc123; semester.id=42")
        assertTrue(jar.hasCookieForHost("haust.edu.cn"))
        val exported = jar.exportJson()

        val restored = CampusCookieJar()
        restored.restoreJson(exported)
        val header = restored.cookieHeaderFor("https://jwgl-haust-edu-cn-s.haust.edu.cn/eams/courseTableForStd.action")
        assertTrue(header.contains("JSESSIONID=abc123"))
        assertTrue(header.contains("semester.id=42"))

        restored.clearHostSuffix("haust.edu.cn")
        assertEquals("", restored.cookieHeaderFor("https://jwgl-haust-edu-cn-s.haust.edu.cn/eams/"))
    }
}
