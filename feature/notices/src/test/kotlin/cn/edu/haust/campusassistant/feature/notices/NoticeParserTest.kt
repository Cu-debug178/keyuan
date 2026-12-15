package cn.edu.haust.campusassistant.feature.notices

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class NoticeParserTest {

    @Test
    fun registryContainsAll30HaustCollegesAndCapsAt5() {
        assertEquals(30, NoticeRegistry.COLLEGES.size)
        val picked = NoticeRegistry.subscribedSources(listOf("rj", "dx", "jd", "cl", "cd", "sxy", "rj"))
        assertEquals(5, picked.size)
    }

    @Test
    fun dualNetNormalizationMatchesDirectAndWebVpnKeys() {
        assertEquals(
            "https://jwc-haust-edu-cn-s.haust.edu.cn/tzgg.htm",
            NoticeParser.toWebVpnUrl("https://jwc.haust.edu.cn/tzgg.htm"),
        )
        assertEquals(
            "https://jwc.haust.edu.cn/tzgg.htm",
            NoticeParser.toDirectUrl("https://jwc-haust-edu-cn-s.haust.edu.cn/tzgg.htm"),
        )
        val k1 = NoticeParser.normalizeNoticeKey("jwc", "", "https://jwc-haust-edu-cn-s.haust.edu.cn/info/1024/5678.htm", "通知")
        val k2 = NoticeParser.normalizeNoticeKey("jwc", "", "https://jwc.haust.edu.cn/content.jsp?wbtreeid=1024&wbnewsid=5678", "通知")
        assertEquals("jwc:1024_5678", k1)
        assertEquals(k1, k2)
    }

    @Test
    fun incrementalPlanHandlesInitialAndDailyWithPinnedOldNotice() {
        fun item(id: String) = NoticeItem("jwc", "教务处", id, "标题$id", "2026-12-14", "教务处", "https://jwc.haust.edu.cn/info/1/$id.htm")

        // 首次建库：最多抓 3 页
        val init = NoticeParser.collectIncrementalPages(
            pages = listOf(listOf(item("1"), item("2")), listOf(item("3")), listOf(item("4")), listOf(item("5"))),
            existingKeys = emptySet(),
            maxInitialPages = 3,
        )
        assertEquals(3, init.pagesProcessed)
        assertEquals(listOf("1_1", "1_2", "1_3", "1_4"), init.newItems.map { it.id })

        // 日常刷新：第 1 条是历史置顶旧公告，第 2 条是新公告，不能因为第 1 条命中缓存就漏掉第 2 条
        val daily = NoticeParser.collectIncrementalPages(
            pages = listOf(listOf(item("1"), item("9")), listOf(item("10"))),
            existingKeys = setOf("jwc:1_1", "jwc:1_2"),
            maxInitialPages = 3,
        )
        assertEquals(1, daily.pagesProcessed)
        assertTrue(daily.hitExisting)
        assertEquals(listOf("1_9"), daily.newItems.map { it.id })
    }

    @Test
    fun parsesPortalJsonJwcCollegeAndBodyHtml() {
        val portalJson = """
            {"data":{"allContents":[{"id":"88421","title":"关于期末考试安排的通知","releaseStartTime":"2026-12-10 09:00:00","releaseDeptName":"教务处","url":"https://i-haust-edu-cn-s.haust.edu.cn/content/88421"}]}}
        """.trimIndent()
        val portal = NoticeParser.parsePortalJson(portalJson, "school", "全校通知")
        assertEquals(1, portal.size)
        assertEquals("school:88421", portal[0].key)
        assertEquals("2026-12-10", portal[0].date)

        val jwcHtml = """
            <html><body><ul>
              <li><a href="content.jsp?wbtreeid=1024&wbnewsid=5678">2026-2027学年选课通知</a><span>2026年12月12日</span></li>
            </ul><a href="tzgg/2.htm">下一页</a></body></html>
        """.trimIndent()
        val jwc = NoticeParser.parseJwcListHtml(jwcHtml, "https://jwc.haust.edu.cn/tzgg.htm")
        assertEquals(1, jwc.size)
        assertEquals("jwc:1024_5678", jwc[0].key)
        assertEquals("2026-12-12", jwc[0].date)
        assertEquals("https://jwc.haust.edu.cn/tzgg/2.htm", NoticeParser.findNextPageUrl(jwcHtml, "https://jwc.haust.edu.cn/tzgg.htm"))

        val college = NoticeRegistry.getById("rj")!!
        val collegeHtml = """
            <html><body>
              <nav><a href="/info/1001/9999.htm">导航链接不应抓取</a></nav>
              <main><ul>
                <li><a href="/info/1014/3456.htm">软件学院关于创新学分申报的通知</a><span>2026-12-11</span></li>
              </ul></main>
            </body></html>
        """.trimIndent()
        val colItems = NoticeParser.parseCollegeListHtml(collegeHtml, college.listUrl, college)
        assertEquals(1, colItems.size)
        assertEquals("rj:1014_3456", colItems[0].key)

        val bodyHtml = """
            <html><body>
              <h1>关于期末考试安排的通知</h1>
              <div class="v_news_content">
                <p>请各位同学按时携带学生证参加期末考试。</p>
                <img src="/images/logo.png"/>
                <img src="/uploads/exam_map.jpg"/>
                <a href="/files/schedule.pdf">附件1：考场安排表.pdf</a>
              </div>
            </body></html>
        """.trimIndent()
        val body = NoticeParser.parseNoticeBodyHtml(bodyHtml, "https://jwc.haust.edu.cn/info/1024/5678.htm")
        assertFalse(body.loginRequired)
        assertTrue(body.paragraphs.any { it.contains("学生证") })
        assertEquals(listOf("https://jwc.haust.edu.cn/uploads/exam_map.jpg"), body.images)
        assertEquals(1, body.attachments.size)
        assertEquals("附件1：考场安排表.pdf", body.attachments[0].name)
    }
}
