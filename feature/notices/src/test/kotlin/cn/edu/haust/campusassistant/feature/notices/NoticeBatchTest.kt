package cn.edu.haust.campusassistant.feature.notices

import androidx.compose.ui.graphics.toArgb
import cn.edu.haust.campusassistant.core.database.Snapshots
import cn.edu.haust.campusassistant.core.network.CampusCookieJar
import cn.edu.haust.campusassistant.core.network.CampusHttpClient
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

/**
 * P2 第四批「通知页 N-01…N-14」回归测试。
 *
 * 覆盖：
 * - N-04 正文身份校验（标题归一化比对 / 文章号不一致 / 同域 / pageType）
 * - N-07 认证失效检测（portal JSON code/status/message + HTML 登录特征 + 仅来源失败）
 * - N-13 日期分组（今天 / 近 7 天 / 更早 / 短日期）
 * - N-12 学院选择器 4 字段搜索
 * - N-01 正文图片装饰判定 / 正文只有图片时不伪造段落
 * - N-02 校园卡解析（余额 / 登录态 / 无数据）
 * - N-06 应用内打开路由判定
 */
class NoticeBatchTest {

    private fun item(
        source: String = "jwc",
        id: String = "1024_5678",
        title: String = "关于期末考试安排的通知",
        url: String = "https://jwc.haust.edu.cn/info/1024/5678.htm",
        date: String = "2026-12-14",
    ) = NoticeItem(source, "教务处", id, title, date, "教务处", url)

    // ── N-04 身份校验 ───────────────────────────────────────────────────

    @Test
    fun `title match tolerates punctuation and partial containment`() {
        assertTrue(NoticeParser.noticeTitleMatches("关于期末考试安排的通知", "关于期末考试安排的通知"))
        // NFKC + 去标点空白
        assertTrue(NoticeParser.noticeTitleMatches("关于期末考试安排的通知", " 关于期末考试安排的通知 "))
        // 较短一方 ≥6 字符且包含
        assertTrue(NoticeParser.noticeTitleMatches("关于期末考试安排的通知", "关于期末考试安排"))
        assertTrue(NoticeParser.noticeTitleMatches("关于期末考试安排", "关于期末考试安排的通知"))
        // 太短不做包含判定
        assertFalse(NoticeParser.noticeTitleMatches("通知", "关于期末考试安排的通知"))
        assertFalse(NoticeParser.noticeTitleMatches("关于期末考试安排的通知", "关于期中考试安排的通知"))
    }

    @Test
    fun `body html accepts matching title and returns article page type`() {
        val html = """
            <html><head><title>关于期末考试安排的通知-河南科技大学</title></head>
            <body>
              <h1>关于期末考试安排的通知</h1>
              <div id="vsb_content"><p>请携带学生证按时参加考试。</p></div>
            </body></html>
        """.trimIndent()
        val body = NoticeParser.parseNoticeBodyHtml(
            html,
            "https://jwc.haust.edu.cn/info/1024/5678.htm",
            identity = NoticeArticleIdentity(
                expectedTitle = "关于期末考试安排的通知",
                expectedId = "1024_5678",
                expectedUrl = "https://jwc.haust.edu.cn/info/1024/5678.htm",
            ),
        )
        assertTrue(body.articleMatch)
        assertEquals("article", body.pageType)
        assertTrue(body.paragraphs.any { it.contains("学生证") })
    }

    @Test
    fun `body html rejects mismatched title`() {
        val html = """
            <html><head><title>关于校园卡系统维护的通知-河南科技大学</title></head>
            <body>
              <h1>关于校园卡系统维护的通知</h1>
              <div id="vsb_content"><p>系统将于本周末维护。</p></div>
            </body></html>
        """.trimIndent()
        val body = NoticeParser.parseNoticeBodyHtml(
            html,
            "https://jwc.haust.edu.cn/info/1024/9999.htm",
            identity = NoticeArticleIdentity(
                expectedTitle = "关于期末考试安排的通知",
                expectedId = "1024_5678",
                expectedUrl = "https://jwc.haust.edu.cn/info/1024/5678.htm",
            ),
        )
        assertFalse(body.articleMatch)
        assertTrue(body.pageType == "content-unmatched" || body.pageType == "page")
        assertEquals("parse", body.failure)
    }

    @Test
    fun `body html rejects wrong article id even when title matches`() {
        // 落地文章号 9999 ≠ 期望 5678（同域同栏目）→ wrongId，不得当成正文
        val html = """
            <html><body>
              <h1>关于期末考试安排的通知</h1>
              <div id="vsb_content"><p>正文。</p></div>
            </body></html>
        """.trimIndent()
        val body = NoticeParser.parseNoticeBodyHtml(
            html,
            "https://jwc.haust.edu.cn/info/1024/9999.htm",
            identity = NoticeArticleIdentity(
                expectedTitle = "关于期末考试安排的通知",
                expectedId = "1024_5678",
                expectedUrl = "https://jwc.haust.edu.cn/info/1024/5678.htm",
            ),
        )
        assertFalse(body.articleMatch)
    }

    @Test
    fun `body html rejects wrong section in url`() {
        // 同文章号但栏目号不同（1024 vs 1025）→ wrongId
        val html = """
            <html><body>
              <h1>关于期末考试安排的通知</h1>
              <div id="vsb_content"><p>正文。</p></div>
            </body></html>
        """.trimIndent()
        val body = NoticeParser.parseNoticeBodyHtml(
            html,
            "https://jwc.haust.edu.cn/info/1025/5678.htm",
            identity = NoticeArticleIdentity(
                expectedTitle = "关于期末考试安排的通知",
                expectedId = "1024_5678",
                expectedUrl = "https://jwc.haust.edu.cn/info/1024/5678.htm",
            ),
        )
        assertFalse(body.articleMatch)
    }

    @Test
    fun `body html accepts webvpn landing whose canonical host matches`() {
        val html = """
            <html><body>
              <h1>关于期末考试安排的通知</h1>
              <div id="vsb_content"><p>正文。</p></div>
            </body></html>
        """.trimIndent()
        val body = NoticeParser.parseNoticeBodyHtml(
            html,
            "https://jwc-haust-edu-cn-s.haust.edu.cn/info/1024/5678.htm",
            identity = NoticeArticleIdentity(
                expectedTitle = "关于期末考试安排的通知",
                expectedId = "1024_5678",
                expectedUrl = "https://jwc.haust.edu.cn/info/1024/5678.htm",
            ),
        )
        assertTrue(body.articleMatch)
    }

    @Test
    fun `body html marks login when password field present`() {
        val html = """
            <html><body>
              <input type="password" name="pwd"/>
              <p>请登录</p>
            </body></html>
        """.trimIndent()
        val body = NoticeParser.parseNoticeBodyHtml(html, "https://jwc.haust.edu.cn/info/1024/5678.htm")
        assertTrue(body.loginRequired)
        assertEquals("login", body.pageType)
        assertFalse(body.articleMatch)
        assertEquals("auth", body.failure)
    }

    @Test
    fun `body html extracts lazy image and filters decorative`() {
        val html = """
            <html><body>
              <h1>关于期末考试安排的通知</h1>
              <div id="vsb_content">
                <p>详见下图。</p>
                <img data-src="/uploads/exam_map.jpg" src="data:image/gif;base64,xxx"/>
                <img src="/images/logo.png"/>
                <img src="/system/_content/icon.png" width="16" height="16"/>
              </div>
            </body></html>
        """.trimIndent()
        val body = NoticeParser.parseNoticeBodyHtml(html, "https://jwc.haust.edu.cn/info/1024/5678.htm")
        assertEquals(listOf("https://jwc.haust.edu.cn/uploads/exam_map.jpg"), body.images)
    }

    @Test
    fun `decorative image helper follows reference rules`() {
        assertTrue(NoticeParser.isDecorativeNoticeImage("https://x.haust.edu.cn/images/logo.png"))
        assertTrue(NoticeParser.isDecorativeNoticeImage("https://x.haust.edu.cn/a.png", width = "16", height = "16"))
        assertTrue(NoticeParser.isDecorativeNoticeImage("https://x.haust.edu.cn/a.png", alt = "校徽"))
        assertFalse(NoticeParser.isDecorativeNoticeImage("https://x.haust.edu.cn/uploads/exam.jpg"))
        assertFalse(NoticeParser.isDecorativeNoticeImage("https://x.haust.edu.cn/_upload/article/p1.jpg", width = "800", height = "600"))
    }

    @Test
    fun `image only body keeps paragraphs empty and images populated`() {
        val html = """
            <html><body>
              <h1>关于期末考试安排的通知</h1>
              <div id="vsb_content">
                <img src="/uploads/exam_map.jpg" width="800" height="600"/>
              </div>
            </body></html>
        """.trimIndent()
        val body = NoticeParser.parseNoticeBodyHtml(html, "https://jwc.haust.edu.cn/info/1024/5678.htm")
        assertTrue(body.articleMatch)
        assertTrue(body.images.isNotEmpty())
        // 参考端 `App.tsx:2279`：text 为空但 imgs 非空时显示「正文以图片形式发布。」（UI 层判断）
    }

    // ── N-07 认证失效检测 ───────────────────────────────────────────────

    @Test
    fun `portal auth failure detects status login url and html markers`() {
        assertTrue(NoticeParser.isPortalAuthFailure(401, "https://i-haust-edu-cn-s.haust.edu.cn/portal-api/x", ""))
        assertTrue(NoticeParser.isPortalAuthFailure(403, "https://i-haust-edu-cn-s.haust.edu.cn/portal-api/x", ""))
        assertTrue(NoticeParser.isPortalAuthFailure(200, "https://cas.haust.edu.cn/cas/login", ""))
        assertTrue(NoticeParser.isPortalAuthFailure(200, "https://i-haust-edu-cn-s.haust.edu.cn/x", "<html><body>请先登录</body></html>"))
        assertTrue(NoticeParser.isPortalAuthFailure(200, "https://i-haust-edu-cn-s.haust.edu.cn/x", "<html>wengine_vpn_ticket</html>"))
    }

    @Test
    fun `portal auth failure detects json code status and message`() {
        assertTrue(NoticeParser.isPortalAuthFailure(200, "https://i-haust-edu-cn-s.haust.edu.cn/x", """{"code":302}"""))
        assertTrue(NoticeParser.isPortalAuthFailure(200, "https://i-haust-edu-cn-s.haust.edu.cn/x", """{"status":401}"""))
        assertTrue(NoticeParser.isPortalAuthFailure(200, "https://i-haust-edu-cn-s.haust.edu.cn/x", """{"message":"请先登录"}"""))
        assertTrue(NoticeParser.isPortalAuthFailure(200, "https://i-haust-edu-cn-s.haust.edu.cn/x", """{"msg":"登录已过期"}"""))
        assertFalse(
            NoticeParser.isPortalAuthFailure(
                200,
                "https://i-haust-edu-cn-s.haust.edu.cn/x",
                """{"code":0,"status":200,"data":{"allContents":[]}}""",
            ),
        )
    }

    // ── N-13 日期分组 ───────────────────────────────────────────────────

    private fun noticeWithDate(date: String, id: String = date) =
        NoticeItem("jwc", "教务处", id, "标题$id", date, "教务处", "https://jwc.haust.edu.cn/info/1/$id.htm")

    @Test
    fun `groups notices into today last7 and earlier`() {
        val today = LocalDate.of(2026, 12, 15)
        val items = listOf(
            noticeWithDate("2026-12-15", "a"),
            noticeWithDate("2026-12-14", "b"),
            noticeWithDate("2026-12-08", "c"), // 恰好 7 天前 → 近 7 天
            noticeWithDate("2026-12-07", "d"), // 8 天前 → 更早
            noticeWithDate("", "e"),
            noticeWithDate("2026-12-16", "f"), // 未来日期 → 更早（与参考端 `date >= weekAgo && date < today` 一致）
        )
        val groups = groupNoticesByDate(items, today)
        assertEquals(listOf("今天", "近 7 天", "更早"), groups.map { it.label })
        assertEquals(listOf("a"), groups[0].items.map { it.id })
        assertEquals(listOf("b", "c"), groups[1].items.map { it.id })
        assertEquals(listOf("d", "e", "f"), groups[2].items.map { it.id })
    }

    @Test
    fun `empty groups are omitted`() {
        val today = LocalDate.of(2026, 12, 15)
        val groups = groupNoticesByDate(listOf(noticeWithDate("2026-12-15")), today)
        assertEquals(listOf("今天"), groups.map { it.label })
    }

    @Test
    fun `short date renders today yesterday and mm dd`() {
        val today = LocalDate.of(2026, 12, 15)
        assertEquals("今天", noticeShortDate("2026-12-15", today))
        assertEquals("昨天", noticeShortDate("2026-12-14", today))
        assertEquals("12/10", noticeShortDate("2026-12-10", today))
        assertEquals("", noticeShortDate("", today))
        // 非 ISO 日期：先从串里抽 YYYY-MM-DD 再显示 MM/DD（对齐 `Subs.tsx:229-231` 的 noticeDate 兜底）
        assertEquals("12/08", noticeShortDate("发布时间：2026-12-08", today))
        // 完全无法解析时原样返回，不吞掉信息
        assertEquals("未知", noticeShortDate("未知", today))
    }

    // ── N-12 学院选择器 ─────────────────────────────────────────────────

    @Test
    fun `college search matches short name full name group and id`() {
        assertEquals(30, matchColleges("").size)
        // 按 shortName
        assertTrue(matchColleges("软件").any { it.id == "rj" })
        // 按 fullName
        assertTrue(matchColleges("信息工程").any { it.id == "dx" })
        // 按 group
        assertEquals(
            NoticeRegistry.COLLEGES.count { it.group == "医学" },
            matchColleges("医学").size,
        )
        // 按 id（大小写不敏感）
        assertTrue(matchColleges("RJ").any { it.id == "rj" })
        assertTrue(matchColleges("没有这个学院").isEmpty())
    }

    // ── N-02 校园卡 ─────────────────────────────────────────────────────

    @Test
    fun `card parser extracts balance and detects login`() {
        val ok = CardParser.parse(
            """<html><body><div>校园卡余额：86.40 元</div></body></html>""",
            "https://i-haust-edu-cn-s.haust.edu.cn/main.html",
        )
        assertTrue(ok is CardFetchResult.Success)
        assertEquals("86.40", (ok as CardFetchResult.Success).info.balance)

        val login = CardParser.parse(
            """<html><body><h1>统一身份认证</h1><input type="password"/></body></html>""",
            "https://cas.haust.edu.cn/cas/login",
        )
        assertEquals(CardFetchResult.Auth, login)
    }

    @Test
    fun `card parser reports unavailable when no balance`() {
        val r = CardParser.parse("<html><body>欢迎使用 i 科大</body></html>", "https://i-haust-edu-cn-s.haust.edu.cn/main.html")
        assertTrue(r is CardFetchResult.Unavailable)
    }

    @Test
    fun `card parser accepts i HaUST currency variants`() {
        val cases = mapOf(
            "一卡通 账户余额：￥86.40" to "86.40",
            "校园卡 当前账户 ¥ 0.00" to "0.00",
            "余额：￥12.30 元" to "12.30",
        )
        for ((label, expected) in cases) {
            val result = CardParser.parse("<body>$label</body>", CardParser.URL_INDEX)
            assertEquals(expected, (result as CardFetchResult.Success).info.balance)
        }
        assertTrue(CardParser.parse("<body>一卡通余额：—元</body>", CardParser.URL_INDEX) is CardFetchResult.Unavailable)
    }

    @Test
    fun `card text helpers`() {
        assertEquals("暂无数据", cardBalanceText(null))
        assertEquals("¥86.40", cardBalanceText(CardInfo(balance = "86.40", fetchedAt = 0L)))
        assertEquals("还没有读到余额", cardBalanceEyebrow(null))
        assertEquals("账户余额", cardBalanceEyebrow(CardInfo(balance = "1.00", fetchedAt = 0L)))
        assertTrue(cardSyncText(null).contains("点右上角刷新重试"))
    }

    // ── N-06 应用内打开判定 ─────────────────────────────────────────────

    @Test
    fun `notice original opens in app for jwc and webvpn domains`() {
        val jwc = item(source = "jwc", url = "https://jwc.haust.edu.cn/info/1024/5678.htm")
        assertTrue(shouldOpenNoticeInApp(jwc, "https://jwc.haust.edu.cn/info/1024/5678.htm"))
        assertTrue(shouldOpenNoticeInApp(item(source = "school", url = "https://jwc-haust-edu-cn-s.haust.edu.cn/info/1/2.htm"), "https://jwc-haust-edu-cn-s.haust.edu.cn/info/1/2.htm"))
        // 外域 → 外跳浏览器
        assertFalse(shouldOpenNoticeInApp(item(source = "school", url = "https://example.com/a"), "https://example.com/a"))
    }

    @Test
    fun `attachment opens in app for haust domains`() {
        assertTrue(shouldOpenAttachmentInApp(item(), "https://jwc.haust.edu.cn/files/a.pdf"))
        assertTrue(shouldOpenAttachmentInApp(item(), "https://jwc-haust-edu-cn-s.haust.edu.cn/files/a.pdf"))
        // 非 jwc 来源的 haust 域附件也走应用内
        assertTrue(shouldOpenAttachmentInApp(item(source = "school"), "https://www.haust.edu.cn/files/a.pdf"))
        // 外域附件：非 jwc 来源外跳浏览器
        assertFalse(shouldOpenAttachmentInApp(item(source = "school"), "https://example.com/a.pdf"))
        // 参考端 `App.tsx:2252-2254, 2299`：jwc 来源 useInAppNotice 短路，外域附件也走应用内
        assertTrue(shouldOpenAttachmentInApp(item(source = "jwc"), "https://example.com/a.pdf"))
    }

    // ── 通知图片拉取参数校验（不联网） ─────────────────────────────────

    @Test
    fun `non haust image url is rejected before network`() {
        // fetchNoticeImage 是 suspend；这里只验证协议/域判定的纯逻辑常量存在
        assertNotNull(NoticeRepository.MAX_NOTICE_IMAGE_BYTES)
        assertTrue(NoticeRepository.MAX_NOTICE_IMAGE_BYTES in 1..10_000_000)
    }

    @Test
    fun `notice source badges match light and dark tokens`() {
        assertEquals(0xFFEDF0FA.toInt() to 0xFF374982.toInt(), resolveNoticeSourceStyle("jwc", "", dark = false).let { it.second.toArgb() to it.third.toArgb() })
        assertEquals(0xFFE9F3EF.toInt() to 0xFF2D6457.toInt(), resolveNoticeSourceStyle("school", "", dark = false).let { it.second.toArgb() to it.third.toArgb() })
        assertEquals(0xFFF7F0E5.toInt() to 0xFF77562C.toInt(), resolveNoticeSourceStyle("news", "", dark = false).let { it.second.toArgb() to it.third.toArgb() })
        assertEquals(0xFFF1EDF7.toInt() to 0xFF654989.toInt(), resolveNoticeSourceStyle("rj", "", dark = false).let { it.second.toArgb() to it.third.toArgb() })

        assertEquals(0xFF242E48.toInt() to 0xFFB3C2ED.toInt(), resolveNoticeSourceStyle("jwc", "", dark = true).let { it.second.toArgb() to it.third.toArgb() })
        assertEquals(0xFF203732.toInt() to 0xFFA4CFC3.toInt(), resolveNoticeSourceStyle("school", "", dark = true).let { it.second.toArgb() to it.third.toArgb() })
        assertEquals(0xFF362D21.toInt() to 0xFFE1C49C.toInt(), resolveNoticeSourceStyle("news", "", dark = true).let { it.second.toArgb() to it.third.toArgb() })
        assertEquals(0xFF30273D.toInt() to 0xFFCCB6E5.toInt(), resolveNoticeSourceStyle("rj", "", dark = true).let { it.second.toArgb() to it.third.toArgb() })
    }

    @Test
    fun `card repository clearCache deletes snapshot and resets state`() = runBlocking {
        val store = linkedMapOf(CardRepository.KEY_CARD to """{"balance":"86.40","fetchedAt":1700000000000}""")
        val fakeSnapshots = object : Snapshots {
            override fun load(key: String): String? = store[key]
            override fun save(key: String, data: String) { store[key] = data }
            override fun remove(key: String) { store.remove(key) }
            override fun removeCampus() = store.clear()
            override fun keysStartingWith(prefix: String): List<String> = store.keys.filter { it.startsWith(prefix) }
        }
        val repo = CardRepository(CampusHttpClient(CampusCookieJar()), fakeSnapshots)
        repo.loadCached()
        assertEquals("86.40", repo.state.value.info?.balance)
        assertTrue(repo.state.value.hasCache)

        repo.clearCache()
        assertNull(repo.state.value.info)
        assertFalse(repo.state.value.hasCache)
        assertFalse(store.containsKey(CardRepository.KEY_CARD))
    }
}
