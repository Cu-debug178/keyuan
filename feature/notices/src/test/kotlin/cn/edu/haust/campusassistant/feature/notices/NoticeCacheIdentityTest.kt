package cn.edu.haust.campusassistant.feature.notices

import org.junit.Assert.*
import org.junit.Test
import cn.edu.haust.campusassistant.core.database.CachedNoticeBody

class NoticeCacheIdentityTest {
    @Test
    fun sameNoticeKeyDoesNotOverrideTitleOrVersionChecks() {
        val title = "关于2026年工程训练开放的通知"
        val notice = NoticeItem("jwc", "教务处", "42", title, "2026-12-15", "", "https://jwc.haust.edu.cn/info/1/42.htm")
        val saved = CachedNoticeBody(notice.key, title, "", "", """["正文"]""", "[]", "[]",
            notice.url, expectedTitle = title, bodyVersion = NOTICE_BODY_VERSION)
        assertTrue(cachedBodyMatches(notice, saved))
        assertFalse(cachedBodyMatches(notice, saved.copy(bodyVersion = 1)))
        assertFalse(cachedBodyMatches(notice, saved.copy(expectedTitle = "")))
        assertFalse(cachedBodyMatches(notice.copy(title = "另一篇完全不同的公告"), saved))
        assertFalse(cachedBodyMatches(notice, saved.copy(title = "列表首页")))
    }

    @Test
    fun schoolCrestIsDecorativeButLocalAttachmentsAreKept() {
        assertTrue(NoticeParser.isDecorativeNoticeImage("https://jwc.haust.edu.cn/images/xiaohui.png"))
        assertFalse(NoticeParser.isDecorativeNoticeImage("https://jwc.haust.edu.cn/__local/42/xiaohui.png"))
    }
}
