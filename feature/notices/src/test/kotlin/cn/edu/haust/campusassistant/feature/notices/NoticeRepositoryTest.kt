package cn.edu.haust.campusassistant.feature.notices

import java.io.IOException
import kotlinx.coroutines.runBlocking
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Request
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import cn.edu.haust.campusassistant.core.database.CachedNotice
import cn.edu.haust.campusassistant.core.database.CachedNoticeBody
import cn.edu.haust.campusassistant.core.database.NoticeStore
import cn.edu.haust.campusassistant.core.network.CampusCookieJar
import cn.edu.haust.campusassistant.core.network.CampusPageHtml
import cn.edu.haust.campusassistant.core.network.CampusHttpClient

/**
 * TC-06 通知仓库并行刷新、部分/全源/认证失败聚合、WebVPN 候选回退与缓存命中校验测试。
 */
class NoticeRepositoryTest {

    private class MemoryNoticeStore : NoticeStore {
        val notices = LinkedHashMap<String, CachedNotice>()
        val bodies = LinkedHashMap<String, CachedNoticeBody>()

        override fun listAll(): List<CachedNotice> = notices.values.sortedByDescending { it.date }
        override fun listKeys(): Set<String> = notices.keys.toSet()
        override fun upsertNotices(items: List<CachedNotice>, maxItems: Int) {
            items.forEach { notices[it.key] = it }
        }

        override fun getBody(key: String): CachedNoticeBody? = bodies[key]
        override fun saveBody(body: CachedNoticeBody) {
            bodies[body.key] = body
        }

        override fun clearAll() {
            notices.clear()
            bodies.clear()
        }
    }

    private fun htmlResp(req: Request, code: Int = 200, html: String = "", location: String? = null): Response {
        val b = Response.Builder()
            .request(req)
            .protocol(Protocol.HTTP_1_1)
            .code(code)
            .message(if (code == 200) "OK" else "HTTP $code")
            .body(html.toResponseBody("text/html; charset=utf-8".toMediaType()))
        if (location != null) b.header("Location", location)
        return b.build()
    }

    private fun jsonResp(req: Request, code: Int = 200, json: String = "{}"): Response =
        Response.Builder()
            .request(req)
            .protocol(Protocol.HTTP_1_1)
            .code(code)
            .message(if (code == 200) "OK" else "HTTP $code")
            .body(json.toResponseBody("application/json; charset=utf-8".toMediaType()))
            .build()

    @Test
    fun `refreshAll merges portal jwc and subscribed college with mirror matching`() = runBlocking {
        val store = MemoryNoticeStore()
        val portalSchoolJson = """
            {"data":{"allContents":[{"id":"88421","title":"关于期末考试安排的通知","releaseStartTime":"2026-12-10 09:00:00","releaseDeptName":"教务处","url":"https://i-haust-edu-cn-s.haust.edu.cn/content/88421"}]}}
        """.trimIndent()
        val portalNewsJson = """
            {"data":{"allContents":[{"id":"88422","title":"校园冬日音乐会预告","releaseStartTime":"2026-12-09 10:00:00","releaseDeptName":"团委","url":"https://i-haust-edu-cn-s.haust.edu.cn/content/88422"}]}}
        """.trimIndent()
        val jwcHtml = """
            <html><body><ul>
              <li><a href="/info/1024/5678.htm">关于期末考试安排的通知</a><span>2026-12-10</span></li>
            </ul></body></html>
        """.trimIndent()
        val rjHtml = """
            <html><body><main><ul>
              <li><a href="/info/1014/3456.htm">软件学院创新学分通知</a><span>2026-12-11</span></li>
            </ul></main></body></html>
        """.trimIndent()

        val client = CampusHttpClient.forTests(
            builder = OkHttpClient.Builder().addInterceptor { chain ->
                val req = chain.request()
                val url = req.url.toString()
                when {
                    url.contains("columnId=remote-1120073") && url.contains("pageNo=1") -> jsonResp(req, 200, portalSchoolJson)
                    url.contains("columnId=remote-1120074") && url.contains("pageNo=1") -> jsonResp(req, 200, portalNewsJson)
                    url.contains("portal-api") -> jsonResp(req, 200, """{"data":{"allContents":[]}}""")
                    url == NoticeParser.JWC_LIST_DIRECT -> htmlResp(req, 200, jwcHtml)
                    url.contains("rj.haust.edu.cn") -> htmlResp(req, 200, rjHtml)
                    else -> htmlResp(req, 404, "")
                }
            },
        )
        val repo = NoticeRepository(client, store)
        repo.refreshAll(listOf("rj"))

        val state = repo.state.value
        assertNull(state.error)
        assertFalse(state.authRequired)
        assertTrue(state.lastSyncedAt > 0L)
        assertEquals(4, state.items.size)
        val jwcItem = state.items.first { it.key == "jwc:1024_5678" }
        assertTrue("jwc item should pair mirrorUrl from portal", jwcItem.mirrorUrl.contains("88421"))
        assertTrue(state.items.any { it.key == "rj:1014_3456" })
    }

    @Test
    fun `refreshAll aggregates all-network all-auth and partial portal auth failures while keeping cache`() = runBlocking {
        val store = MemoryNoticeStore()
        store.upsertNotices(
            listOf(
                CachedNotice(
                    key = "jwc:100_1",
                    source = "jwc",
                    sourceName = "教务处",
                    id = "100_1",
                    title = "已缓存旧通知",
                    date = "2026-12-01",
                    dept = "教务处",
                    url = "https://jwc.haust.edu.cn/info/100/1.htm",
                ),
            ),
        )

        var scenario = "all_network"
        val client = CampusHttpClient.forTests(
            builder = OkHttpClient.Builder().addInterceptor { chain ->
                val req = chain.request()
                val url = req.url.toString()
                when (scenario) {
                    "all_network" -> throw IOException("offline")
                    "all_auth" -> htmlResp(req, 401, "unauthorized")
                    else -> when {
                        url.contains("portal-api") -> htmlResp(req, 401, "login")
                        url == NoticeParser.JWC_LIST_DIRECT -> htmlResp(
                            req,
                            200,
                            """<html><body><ul><li><a href="/info/1024/9999.htm">新教务通知</a><span>2026-12-15</span></li></ul></body></html>""",
                        )
                        else -> htmlResp(req, 404, "")
                    }
                }
            },
        )
        val repo = NoticeRepository(client, store)

        repo.refreshAll(listOf("rj"))
        assertEquals("暂时无法刷新校园通知，请检查网络连接", repo.state.value.error)
        assertFalse(repo.state.value.authRequired)
        assertEquals(1, repo.state.value.items.size)

        scenario = "all_auth"
        repo.refreshAll(listOf("rj"))
        assertEquals("校园网统一身份认证已过期，当前展示本地离线缓存", repo.state.value.error)
        assertTrue(repo.state.value.authRequired)

        scenario = "partial_portal_auth"
        repo.refreshAll(emptyList())
        val partial = repo.state.value
        assertTrue(partial.portalAuthRequired)
        assertEquals(listOf("school", "news"), partial.authFailedSources)
        assertEquals("全校通知需登录校园网后更新，已保留本地缓存", partial.error)
        assertTrue(partial.items.any { it.key == "jwc:1024_9999" })
    }

    @Test
    fun `auth recovery retries every failed source id and merges cached plus retried items`() = runBlocking {
        val store = MemoryNoticeStore()
        var recovered = false
        var portalAttempts = 0
        var rjAttempts = 0
        var jwcAttempts = 0
        val client = CampusHttpClient.forTests(
            builder = OkHttpClient.Builder().addInterceptor { chain ->
                val req = chain.request()
                val url = req.url.toString()
                when {
                    url.contains("columnId=remote-1120073") -> {
                        portalAttempts++
                        if (!recovered) htmlResp(req, 401, "login") else jsonResp(req, 200,
                            """{"data":{"allContents":[{"id":"91001","title":"恢复后全校通知","releaseStartTime":"2026-12-16 09:00:00","releaseDeptName":"学校办公室","url":"https://i-haust-edu-cn-s.haust.edu.cn/content/91001"}]}}""")
                    }
                    url.contains("columnId=remote-1120074") -> {
                        portalAttempts++
                        if (!recovered) htmlResp(req, 401, "login") else jsonResp(req, 200,
                            """{"data":{"allContents":[{"id":"91002","title":"恢复后校园新闻","releaseStartTime":"2026-12-16 10:00:00","releaseDeptName":"宣传部","url":"https://i-haust-edu-cn-s.haust.edu.cn/content/91002"}]}}""")
                    }
                    url.contains("portal-api") -> jsonResp(req, 200, """{"data":{"allContents":[]}}""")
                    url == NoticeParser.JWC_LIST_DIRECT -> {
                        jwcAttempts++
                        htmlResp(req, 200, """<html><body><ul><li><a href="/info/1024/5678.htm">教务通知</a><span>2026-12-16</span></li></ul></body></html>""")
                    }
                    url.contains("rj.haust.edu.cn") -> {
                        rjAttempts++
                        if (!recovered) throw IOException("tj network down")
                        htmlResp(req, 200, """<html><body><main><ul><li><a href="/info/1014/3456.htm">软件学院恢复通知</a><span>2026-12-16</span></li></ul></main></body></html>""")
                    }
                    else -> htmlResp(req, 404, "")
                }
            },
        )
        val repo = NoticeRepository(client, store).apply {
            sessionRecovery = { recovered = true; rjAttempts = 0; true }
        }
        repo.refreshAll(listOf("rj"))
        val state = repo.state.value
        assertTrue(recovered)
        // 每次 portal 抓取对 school/news 两个 column 各发一次请求；两轮共 8 次。
        assertEquals("portal attempted both columns twice", 8, portalAttempts)
        assertEquals("jwc not retried after success", 1, jwcAttempts)
        assertEquals("failed rj retried once after recovery", 1, rjAttempts)
        assertTrue(state.items.any { it.key == "school:91001" })
        assertTrue(state.items.any { it.key == "news:91002" })
        assertTrue(state.items.any { it.key == "rj:1014_3456" })
        assertTrue(state.items.any { it.key == "jwc:1024_5678" })
        assertFalse(state.authRequired)
        assertTrue(state.failedSources.isEmpty())
    }

    @Test
    fun `all HTTP sources failing falls back to rendered WebView list pages`() = runBlocking {
        val store = MemoryNoticeStore()
        val client = CampusHttpClient.forTests(
            builder = OkHttpClient.Builder().addInterceptor { _ -> throw IOException("http down") },
        )
        val repo = NoticeRepository(client, store).apply {
            webviewPageLoader = { url, _ ->
                when {
                    url.contains("columnId=remote-1120073") -> CampusPageHtml(
                        url,
                        """{"data":{"allContents":[{"id":"81001","title":"WebView全校通知","releaseStartTime":"2026-12-16 09:00:00","releaseDeptName":"学校办公室","url":"https://i-haust-edu-cn-s.haust.edu.cn/content/81001"}]}}""",
                    )
                    url.contains("columnId=remote-1120074") -> CampusPageHtml(
                        url,
                        """{"data":{"allContents":[{"id":"81002","title":"WebView校园新闻","releaseStartTime":"2026-12-16 10:00:00","releaseDeptName":"宣传部","url":"https://i-haust-edu-cn-s.haust.edu.cn/content/81002"}]}}""",
                    )
                    url == NoticeParser.JWC_LIST_DIRECT || url == NoticeParser.JWC_LIST_VPN -> CampusPageHtml(
                        url,
                        """<html><body><ul><li><a href="/info/1024/5678.htm">WebView教务通知</a><span>2026-12-16</span></li></ul></body></html>""",
                    )
                    else -> null
                }
            }
        }
        repo.refreshAll(emptyList())
        val state = repo.state.value
        assertTrue(state.items.any { it.key == "school:81001" })
        assertTrue(state.items.any { it.key == "news:81002" })
        assertTrue(state.items.any { it.key == "jwc:1024_5678" })
        assertTrue(state.failedSources.isEmpty())
        assertFalse(state.authRequired)
        assertNull(state.error)
        assertEquals(true, state.lastSyncedAt > 0L)
    }

    @Test
    fun `portal column failure is attributed to its own source without losing other column`() = runBlocking {
        val store = MemoryNoticeStore()
        val client = CampusHttpClient.forTests(
            builder = OkHttpClient.Builder().addInterceptor { chain ->
                val req = chain.request()
                val url = req.url.toString()
                when {
                    url.contains("columnId=remote-1120073") -> jsonResp(req, 200,
                        """{"data":{"allContents":[{"id":"71001","title":"成功栏目通知","releaseStartTime":"2026-12-16 09:00:00","releaseDeptName":"学校办公室","url":"https://i-haust-edu-cn-s.haust.edu.cn/content/71001"}]}}""")
                    url.contains("columnId=remote-1120074") -> htmlResp(req, 401, "login")
                    url.contains("portal-api") -> jsonResp(req, 200, """{"data":{"allContents":[]}}""")
                    url == NoticeParser.JWC_LIST_DIRECT -> htmlResp(req, 200, """<html><body><ul><li><a href="/info/1024/5678.htm">教务通知</a><span>2026-12-16</span></li></ul></body></html>""")
                    else -> htmlResp(req, 404, "")
                }
            },
        )
        val repo = NoticeRepository(client, store)
        repo.refreshAll(emptyList())
        val state = repo.state.value
        assertTrue(state.items.any { it.key == "school:71001" })
        assertEquals(listOf("news"), state.authFailedSources)
        assertTrue(state.portalAuthRequired)
        assertTrue(state.authRequired)
        assertEquals("全校通知需登录校园网后更新，已保留本地缓存", state.error)
        assertTrue(state.items.any { it.key == "jwc:1024_5678" })
    }

    @Test
    fun `successful WebVPN jwc list becomes preferred route for next refresh`() = runBlocking {
        val store = MemoryNoticeStore()
        val requestedUrls = mutableListOf<String>()
        var directAttempts = 0
        var vpnAttempts = 0
        val client = CampusHttpClient.forTests(
            builder = OkHttpClient.Builder().addInterceptor { chain ->
                val req = chain.request()
                val url = req.url.toString()
                if (url == NoticeParser.JWC_LIST_DIRECT) {
                    requestedUrls += url
                    directAttempts++
                    htmlResp(req, 500, "down")
                } else if (url == NoticeParser.JWC_LIST_VPN) {
                    requestedUrls += url
                    vpnAttempts++
                    htmlResp(req, 200, """<html><body><ul><li><a href="/info/1024/5678.htm">教务通知</a><span>2026-12-16</span></li></ul></body></html>""")
                } else if (url.contains("portal-api")) {
                    jsonResp(req, 200, """{"data":{"allContents":[]}}""")
                } else {
                    htmlResp(req, 200, """<html><body></body></html>""")
                }
            },
        )
        val repo = NoticeRepository(client, store)
        repo.refreshAll(emptyList())
        assertTrue(repo.state.value.items.any { it.key == "jwc:1024_5678" })
        assertEquals(1, directAttempts)
        assertEquals(1, vpnAttempts)
        // 第二次刷新应优先 WebVPN，直接路由不应再被先请求。
        directAttempts = 0
        vpnAttempts = 0
        repo.refreshAll(emptyList())
        assertEquals(0, directAttempts)
        assertEquals(1, vpnAttempts)
        assertTrue(requestedUrls.size >= 2)
    }

    @Test
    fun `loadBodyDetailed falls back to WebVPN detects CAS login and caches validated articles only`() = runBlocking {
        val store = MemoryNoticeStore()
        val seenHosts = mutableListOf<String>()
        val collegeItem = NoticeItem(
            source = "rj",
            sourceName = "软件学院",
            id = "1014_3456",
            title = "软件学院创新学分通知",
            date = "2026-12-11",
            dept = "软件学院",
            url = "https://rj.haust.edu.cn/info/1014/3456.htm",
        )
        val loginItem = NoticeItem(
            source = "rj",
            sourceName = "软件学院",
            id = "1014_9999",
            title = "需要登录的通知",
            date = "2026-12-12",
            dept = "软件学院",
            url = "https://rj.haust.edu.cn/info/1014/9999.htm",
        )

        val validBodyHtml = """
            <html><body>
              <h1>软件学院创新学分通知</h1>
              <div class="v_news_content"><p>请于本周五前提交材料。</p></div>
            </body></html>
        """.trimIndent()

        val client = CampusHttpClient.forTests(
            builder = OkHttpClient.Builder().addInterceptor { chain ->
                val req = chain.request()
                val host = req.url.host
                val path = req.url.encodedPath
                seenHosts += host
                when {
                    path.contains("3456") && host == "rj.haust.edu.cn" -> htmlResp(req, 500, "err")
                    path.contains("3456") && host == "rj-haust-edu-cn-s.haust.edu.cn" -> htmlResp(req, 200, validBodyHtml)
                    path.contains("9999") -> htmlResp(req, 302, "", location = "https://cas.haust.edu.cn/cas/login?service=x")
                    host == "cas.haust.edu.cn" -> htmlResp(req, 200, """<html><body><input type="password"/>统一身份认证</body></html>""")
                    else -> htmlResp(req, 404, "")
                }
            },
        )
        val repo = NoticeRepository(client, store)

        val res = repo.loadBodyDetailed(collegeItem)
        assertTrue(res is NoticeBodyResult.Success)
        val body = (res as NoticeBodyResult.Success).body
        assertTrue(body.sourceUrl.contains("rj-haust-edu-cn-s.haust.edu.cn"))
        assertEquals(listOf("rj.haust.edu.cn", "rj-haust-edu-cn-s.haust.edu.cn"), seenHosts)
        assertTrue(store.getBody(collegeItem.key) != null)

        val callsBeforeCache = seenHosts.size
        val cachedRes = repo.loadBodyDetailed(collegeItem)
        assertTrue(cachedRes is NoticeBodyResult.Success)
        assertEquals(callsBeforeCache, seenHosts.size)

        val authRes = repo.loadBodyDetailed(loginItem)
        assertTrue(authRes is NoticeBodyResult.Failure)
        assertEquals("auth", (authRes as NoticeBodyResult.Failure).failure)
        assertEquals("login", authRes.pageType)
        assertNull(store.getBody(loginItem.key))
    }
}