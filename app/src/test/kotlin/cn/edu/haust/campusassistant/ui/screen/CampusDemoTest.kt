package cn.edu.haust.campusassistant.ui.screen

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class CampusDemoTest {
    @Test
    fun `demo bundle carries official links and generic body fallback like upstream`() {
        val demo = campusDemo(today = LocalDate.of(2026, 12, 17), now = 1234L)
        val dash = demo.study.chaoxing
        assertTrue(dash.works.all { it.url == "https://mooc1-api.chaoxing.com/work/stu-work" })
        assertTrue(dash.exams.all { it.url == "https://mooc1-api.chaoxing.com/exam-ans/exam/phone/examcode" })
        val acts = demo.study.chaoxingActivities!!.activities
        assertEquals(5, acts.size)
        assertTrue(acts.all { it.url == "https://mobilelearn.chaoxing.com/" })
        assertTrue(demo.study.chaoxingProgress!!.progress.all { it.url == "https://stat2-ans.chaoxing.com/study-data/index" })
        val notices = demo.notices.items
        assertEquals("https://jwc.haust.edu.cn/tzgg.htm", notices.first { it.id == "demo-jwc-1" }.url)
        assertEquals("https://www.haust.edu.cn/", notices.first { it.id == "demo-school-1" }.url)
        assertEquals("https://cl.haust.edu.cn/", notices.first { it.id == "demo-cl-1" }.url)
        val known = demo.body(notices.first { it.id == "demo-cl-1" })
        assertTrue(known is cn.edu.haust.campusassistant.feature.notices.NoticeBodyResult.Success)
        assertEquals("这是一条演示模式的示例学院通知。", (known as cn.edu.haust.campusassistant.feature.notices.NoticeBodyResult.Success).body.paragraphs.first())
        val unknown = demo.body(notices[0].copy(id = "unknown-demo"))
        assertEquals("这是演示模式的示例通知正文。登录校园账号后即可查看学校实时通知与附件。", (unknown as cn.edu.haust.campusassistant.feature.notices.NoticeBodyResult.Success).body.paragraphs.first())
    }
}