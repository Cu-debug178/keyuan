package cn.edu.haust.campusassistant.core.network

import okhttp3.HttpUrl.Companion.toHttpUrl
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.IOException
import okhttp3.ResponseBody.Companion.toResponseBody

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
        assertFalse(CampusDomainGuard.isAllowedUrl("https://www.xueyinonline.com/login".toHttpUrl()))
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

    @Test
    fun redirectsAreCheckedBeforeMakingTheNextRequest() {
        val calls = mutableListOf<okhttp3.Request>()
        val campus = CampusHttpClient(CampusCookieJar(), okhttp3.OkHttpClient.Builder().addInterceptor { chain ->
            val req = chain.request()
            calls += req
            okhttp3.Response.Builder().request(req).protocol(okhttp3.Protocol.HTTP_1_1)
                .code(302).message("Redirect").header("Location", "https://charge.qianze.top/")
                .body("".toResponseBody()).build()
        }, { error("Blocked redirect must not retry") })
        assertThrows(IOException::class.java) {
            campus.get("https://jwc.haust.edu.cn/info.htm", mapOf("Cookie" to "token=local"))
        }
        assertEquals(1, calls.size)
        assertFalse(CampusDomainGuard.isAllowedUrl("http://cas.haust.edu.cn/cas/login".toHttpUrl()))
    }

    @Test
    fun transientGetUsesOneRetryWithoutRepeatingFormSubmissions() {
        var calls = 0
        var pauses = 0
        val campus = CampusHttpClient(CampusCookieJar(), okhttp3.OkHttpClient.Builder().addInterceptor {
            calls++
            throw IOException("network")
        }, { pauses++ })
        assertThrows(IOException::class.java) { campus.get("https://jwc.haust.edu.cn/tzgg.htm") }
        assertEquals(2, calls)
        assertEquals(1, pauses)
        assertThrows(IOException::class.java) { campus.postForm("https://cas.haust.edu.cn/cas/login", emptyMap()) }
        assertEquals(3, calls)
        assertEquals(1, pauses)
    }

    @Test
    fun approvedCrossOriginRedirectDropsSensitiveCallerHeaders() {
        val calls = mutableListOf<okhttp3.Request>()
        val campus = CampusHttpClient(CampusCookieJar(), okhttp3.OkHttpClient.Builder().addInterceptor { chain ->
            calls += chain.request()
            okhttp3.Response.Builder().request(chain.request()).protocol(okhttp3.Protocol.HTTP_1_1)
                .code(if (calls.size == 1) 302 else 200).message("OK")
                .header("Location", "https://cas.haust.edu.cn/cas/login")
                .body("".toResponseBody()).build()
        }, {})
        val response = campus.get("https://idle-classroom.haust.edu.cn/api/idleclassroom/campus",
            mapOf("Cookie" to "token=local", "X-Id-Token" to "private", "Authorization" to "private"))
        assertEquals(200, response.status)
        assertEquals(2, calls.size)
        assertEquals(null, calls.last().header("X-Id-Token"))
        assertEquals(null, calls.last().header("Authorization"))
        assertEquals(null, calls.last().header("Cookie"))
    }

    @Test
    fun rootDomainCookieImportsShareAcrossOfficialSubdomainsWithoutLeaking() {
        val jar = CampusCookieJar()
        jar.importHeader("https://haust.edu.cn/", "wengine_vpn_ticket=ticket123")
        jar.importHeader("https://cas.haust.edu.cn/", "CASTGC=casOnly")

        assertEquals(
            "wengine_vpn_ticket=ticket123",
            jar.cookieHeaderFor("https://jwgl-haust-edu-cn-s.haust.edu.cn/eams/courseTableForStd.action"),
        )
        assertEquals(
            "wengine_vpn_ticket=ticket123",
            jar.cookieHeaderFor("https://vpn.haust.edu.cn/"),
        )
        assertTrue(jar.cookieHeaderFor("https://cas.haust.edu.cn/cas/login").contains("CASTGC=casOnly"))
        assertEquals("", jar.cookieHeaderFor("https://charge.qianze.top/api/v1/stations"))

        val restored = CampusCookieJar().apply { restoreJson(jar.exportJson()) }
        assertTrue(
            restored.cookieHeaderFor("https://jwgl-haust-edu-cn-s.haust.edu.cn/eams/")
                .contains("wengine_vpn_ticket=ticket123"),
        )
        assertFalse(
            restored.cookieHeaderFor("https://jwgl-haust-edu-cn-s.haust.edu.cn/eams/")
                .contains("CASTGC"),
        )
    }
}
