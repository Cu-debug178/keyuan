package cn.edu.haust.campusassistant.feature.study

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class EamsSessionParityTest {

    @Test
    fun eamsPermissionErrorDoesNotExpireSchoolSession() {
        val target = EamsParser.EXAM_TABLE_URL
        assertFalse(EamsParser.requiresSchoolLogin(403, "$target?from=cas.haust.edu.cn", "暂无权限"))
        assertFalse(EamsParser.requiresSchoolLogin(429, target, "请不要过快点击"))
        assertTrue(EamsParser.requiresSchoolLogin(401, target, ""))
        assertTrue(EamsParser.requiresSchoolLogin(200, "https://cas.haust.edu.cn/cas/login", ""))
    }
    @Test fun errorResponsesNeverReplaceTheAcademicSnapshot() {
        val template = cn.edu.haust.campusassistant.core.network.CampusHttpResponse(
            200, EamsParser.COURSE_TABLE_URL, "fixture",
        )
        assertTrue(StudyRepository.usableEamsTable(template))
        assertFalse(StudyRepository.usableEamsTable(template.copy(status = 403)))
        assertFalse(StudyRepository.usableEamsTable(template.copy(status = 500)))
        assertFalse(StudyRepository.usableEamsTable(template.copy(finalUrl = "https://cas.haust.edu.cn/cas/login")))
    }

    @Test fun semesterIsTakenFromTheLatestCookieOrOfficialInput() {
        val html = """<input name="semester.id" value="32"><input name="ids" value="1234">"""
        assertEquals(EamsPageInfo("1234", "32"), EamsParser.extractPageInfo(html))
        assertEquals(EamsPageInfo("1234", "35"), EamsParser.extractPageInfo(html, "semester.id=30", "JSESSIONID=opaque, semester.id=35; Secure"))
    }

    @Test fun laboratoryRowsKeepCarriedColumnsAfterAHeadingBanner() {
        val html = """
            <table>
              <tr><th colspan="3">实验安排</th></tr>
              <tr><th>实验项目</th><th>实验地点</th><th>周次</th></tr>
              <tr><td rowspan="2">数字电路</td><td>实验楼101</td><td>8</td></tr>
              <tr><td>实验楼102</td><td>9</td></tr>
            </table>
        """.trimIndent()
        val labs = EamsParser.parseCourseTableHtml(html).labs
        assertEquals(listOf("数字电路", "数字电路"), labs.map { it["实验项目"] })
        assertEquals(listOf("实验楼101", "实验楼102"), labs.map { it["实验地点"] })
        assertEquals(listOf("8", "9"), labs.map { it["周次"] })
    }

    @Test fun campusShortNameSelectsTheRequestedCampus() {
        val campuses = listOf("开元校区", "西苑校区")
        assertEquals("西苑校区", ClassroomParser.campusFor("西苑", campuses))
        assertEquals("开元校区", ClassroomParser.campusFor("", campuses))
        assertEquals("", ClassroomParser.campusFor("未知", campuses))
    }

    @Test fun aFreshTableOrVerifiedTransientFailureClearsTheStaleLoginPrompt() {
        assertFalse(StudyRepository.needsEamsLogin(true, true, null, true))
        assertFalse(StudyRepository.needsEamsLogin(false, null, false, true))
        assertTrue(StudyRepository.needsEamsLogin(false, null, true, false))
        assertTrue(StudyRepository.needsEamsLogin(false, null, null, true))
    }

    @Test fun verifyTimeoutOrNetworkFailureDoesNotForceSchoolRelogin() {
        val verified = StudyRepository.classifyEamsAuthOutcome(
            cn.edu.haust.campusassistant.core.network.SchoolVerifyResult(verified = true),
        )
        assertFalse(verified.first)

        val timeout = StudyRepository.classifyEamsAuthOutcome(
            cn.edu.haust.campusassistant.core.network.SchoolVerifyResult(
                verified = false,
                failure = cn.edu.haust.campusassistant.core.network.SchoolVerifyFailure.TIMEOUT,
            ),
        )
        assertFalse(timeout.first)

        val network = StudyRepository.classifyEamsAuthOutcome(
            cn.edu.haust.campusassistant.core.network.SchoolVerifyResult(
                verified = false,
                failure = cn.edu.haust.campusassistant.core.network.SchoolVerifyFailure.NETWORK,
            ),
        )
        assertFalse(network.first)

        val expired = StudyRepository.classifyEamsAuthOutcome(
            cn.edu.haust.campusassistant.core.network.SchoolVerifyResult(
                verified = false,
                failure = cn.edu.haust.campusassistant.core.network.SchoolVerifyFailure.EXPIRED,
            ),
        )
        assertTrue(expired.first)
        assertTrue(StudyRepository.classifyEamsAuthOutcome(null).first)

        assertTrue(EamsParser.requiresSchoolLogin(302, "https://jwgl.haust.edu.cn/eams/sso/login.action", ""))
    }
}
