package cn.edu.haust.campusassistant.core.network

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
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
    fun browserAndDownloadUseSeparateDomainRules() {
        val school = CampusWebSession.Realm.SCHOOL
        val chaoxing = CampusWebSession.Realm.CHAOXING
        val cdn = "https://files.cldisk.com/video.pdf"
        assertTrue(CampusWebSession.allowsResource("https://i-haust-edu-cn-s.haust.edu.cn/main.html#/Index", true, school))
        assertFalse(CampusWebSession.allowsResource("https://passport2.chaoxing.com/login", true, school))
        assertFalse(CampusWebSession.allowsResource("https://cas.haust.edu.cn/cas/login", false, chaoxing))
        assertFalse(CampusWebSession.allowsResource("https://charge.qianze.top/api/v1/events", false, school))
        assertFalse(CampusWebSession.allowsResource("http://fonts.example.org/font.woff2", false, school))
        assertTrue(CampusWebSession.allowsResource("https://fonts.example.org/font.woff2", false, school))
        assertFalse(CampusWebSession.allowsResource(cdn, true, chaoxing))
        assertTrue(CampusDomainGuard.isAllowedChaoxingDownloadUrl(cdn.toHttpUrl()))
        assertFalse(CampusDomainGuard.isAllowedChaoxingDownloadUrl("https://cldisk.com.bad.example/file".toHttpUrl()))
        assertEquals("https://cas.haust.edu.cn/cas/login", CampusDomainGuard.upgradeOfficialHttp("http://cas.haust.edu.cn/cas/login"))
        assertEquals(null, CampusDomainGuard.upgradeOfficialHttp("http://charge.qianze.top/x"))
    }

    @Test
    fun redirectDoesNotReuseAnOldCallerCookieOnTheSameOrigin() {
        val requests = mutableListOf<okhttp3.Request>()
        val jar = CampusCookieJar()
        val campus = CampusHttpClient(jar, okhttp3.OkHttpClient.Builder().addInterceptor { chain ->
            val request = chain.request()
            requests += request
            if (requests.size == 1) jar.importHeader("https://cas.haust.edu.cn/cas/login", "sid=new")
            okhttp3.Response.Builder().request(request).protocol(okhttp3.Protocol.HTTP_1_1)
                .code(if (requests.size == 1) 302 else 200).message("OK")
                .header("Location", "/cas/home").body("ok".toResponseBody()).build()
        }, {})
        campus.get("https://cas.haust.edu.cn/cas/login", mapOf("Cookie" to "sid=old"))
        assertEquals("sid=old", requests.first().header("Cookie"))
        assertEquals(null, requests.last().header("Cookie"))
        assertEquals("sid=new", jar.cookieHeaderFor("https://cas.haust.edu.cn/cas/home"))
    }

    @Test
    fun eamsIdentityAndDormFallbackRejectUnrelatedOperations() {
        val identity = CampusHiddenBrowser.decodeSchoolHomeInfo("""{"name":"王同学","week":16,"account":"2026000011"}""")
        assertEquals(SchoolHomeInfo("王同学", 16, "2026000011"), identity)
        assertEquals(SchoolHomeInfo(), CampusHiddenBrowser.decodeSchoolHomeInfo("""{"week":999,"account":"x"}"""))
        assertTrue(CampusHiddenBrowser.isCwpayRead("https://cwpay.haust.edu.cn/xysf/api/Token/Csrf"))
        assertFalse(CampusHiddenBrowser.isCwpayRead("https://cwpay.haust.edu.cn/xysf/api/pay"))
        assertFalse(CampusHiddenBrowser.isCwpayRead("https://cwpay.haust.edu.cn.evil.example/xysf/api/Token/Csrf"))
    }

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

    @Test
    fun schoolRealmIncludesDirectJwglHostAndAuthDiagRedactsSensitiveValues() {
        assertTrue("jwgl.haust.edu.cn" in CampusWebSession.Realm.SCHOOL.hosts)
        assertTrue(CampusWebSession.allowsResource("https://jwgl.haust.edu.cn/eams/sso/login.action?ticket=secret-123", true, CampusWebSession.Realm.SCHOOL))

        CampusAuthDiag.clearForTest()
        val ev = CampusAuthDiag.record(
            stage = "verify_school",
            url = "https://jwgl.haust.edu.cn:443/eams/sso/login.action?ticket=ST-secret999&targetUrl=abc",
            httpStatus = 302,
            cookieHeader = "JSESSIONID=topsecretvalue123; semester.id=42; TGC=TGT-999",
            outcome = "redirect",
            reason = "account=20240001234 cookie=secret",
        )
        assertEquals("jwgl.haust.edu.cn", ev.host)
        assertEquals("/eams/sso/login.action", ev.pathNoQuery)
        assertEquals("count=3[JSESSIONID,TGC,semester.id]", ev.cookieSummary)
        assertFalse(ev.formatLine().contains("topsecretvalue123"))
        assertFalse(ev.formatLine().contains("ST-secret999"))
        assertFalse(ev.formatLine().contains("20240001234"))
    }
    @Test
    fun authReportRedactsSessionPathAndEmbeddedSensitiveText() {
        val ev = CampusAuthDiag.record(
            stage = "verify_school",
            url = "https://user:password@jwgl.haust.edu.cn/eams/entry;jsessionid=SESSION-EXAMPLE?ticket=QUERY-EXAMPLE",
            reason = "Authorization: Bearer header-value student@example.test 移动号码 13801234567 " +
                "重定向 https://jwgl.haust.edu.cn/eams/redirect%3Bjsessionid%3DSECOND-SESSION?token=SECOND-TOKEN",
        )
        assertEquals("/eams/entry;jsessionid=[REDACTED]", ev.pathNoQuery)
        listOf("SESSION-EXAMPLE", "QUERY-EXAMPLE", "header-value", "student@example.test",
            "13801234567", "SECOND-SESSION", "SECOND-TOKEN", "user:password").forEach {
            assertFalse(ev.formatLine().contains(it))
        }
    }

    @Test
    fun vpnShortcutIsARecoveryPageAndCancellableHttpRetainsItsFinalUrl() = runBlocking {
        val portal = "https://vpn.haust.edu.cn/portal/shortcut.html"
        val client = CampusHttpClient.forTests(builder = okhttp3.OkHttpClient.Builder().addInterceptor { chain ->
            val request = chain.request()
            val hasRedirected = request.url.toString() == portal
            okhttp3.Response.Builder().request(request).protocol(okhttp3.Protocol.HTTP_1_1)
                .code(if (hasRedirected) 200 else 302).message("OK")
                .apply { if (!hasRedirected) header("Location", portal) }
                .body("fixture".toResponseBody()).build()
        })
        val page = client.getCancellable(CampusHiddenBrowser.EAMS_HOME, timeoutMs = 1_000L)
        assertEquals(portal, page.finalUrl)
        assertTrue(EamsNavigation.isVpnShortcut(page.finalUrl))
        assertFalse(CampusHiddenBrowser.isSchoolLogin(page.finalUrl))
        assertFalse(EamsNavigation.isVpnShortcut("https://vpn.haust.edu.cn.example.test/portal/shortcut.html"))
        assertFalse(EamsNavigation.isVpnShortcut("https://vpn.haust.edu.cn:444/portal/shortcut.html"))
        assertTrue(CampusHiddenBrowser.isSchoolLogin("https://cas.haust.edu.cn/cas/login"))
    }

    @Test
    fun cancellingAcademicFetchCancelsTheInFlightCall() = runBlocking {
        val entered = CompletableDeferred<okhttp3.Call>()
        val release = java.util.concurrent.CountDownLatch(1)
        val client = CampusHttpClient.forTests(builder = okhttp3.OkHttpClient.Builder().addInterceptor { chain ->
            entered.complete(chain.call())
            release.await(5, java.util.concurrent.TimeUnit.SECONDS)
            throw IOException("fixture released")
        })
        val request = launch { client.getCancellable(CampusHiddenBrowser.EAMS_HOME, timeoutMs = 5_000L) }
        try {
            val call = withTimeout(3_000L) { entered.await() }
            request.cancelAndJoin()
            assertTrue(call.isCanceled())
        } finally {
            release.countDown()
        }
    }

}
