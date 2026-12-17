package cn.edu.haust.campusassistant.feature.study

import org.junit.Assert.*
import org.junit.Test
import cn.edu.haust.campusassistant.core.datastore.CampusLoginMemory

class CampusAuthPolicyTest {
    @Test fun passwordSubmissionRequiresExactOfficialLoginPages() {
        assertEquals("cas.haust.edu.cn", CampusAuthPolicy.passwordHost("https://cas.haust.edu.cn/cas/login", false))
        assertEquals("passport2.chaoxing.com", CampusAuthPolicy.passwordHost(ChaoxingParser.LOGIN_URL, true))
        for (url in listOf("http://cas.haust.edu.cn/cas/login", "https://cas.haust.edu.cn:445/cas/login",
            "https://cas.haust.edu.cn.fake.net/cas/login", "https://cas.haust.edu.cn/other",
            "https://cas.haust.edu.cn@charge.qianze.top/cas/login")) assertNull(CampusAuthPolicy.passwordHost(url, false))
        assertFalse(CampusAuthPolicy.chaoxingHome("https://passport2.chaoxing.com/login"))
        assertTrue(CampusAuthPolicy.schoolHome(EamsParser.CAS_LOGIN_URL))
    }

    @Test fun schoolSessionRequiresAcademicNavigationOnTheAuthenticatedOrigin() {
        val home = EamsParser.CAS_LOGIN_URL
        assertTrue(CampusAuthPolicy.schoolSignedIn(home, false, true))
        assertFalse(CampusAuthPolicy.schoolSignedIn(home, false, false))
        assertFalse(CampusAuthPolicy.schoolSignedIn(home, true, true))
        assertFalse(CampusAuthPolicy.schoolSignedIn("https://cas-haust-edu-cn-s.haust.edu.cn/cas/login", false, true))
        assertFalse(CampusAuthPolicy.schoolSignedIn("https://jwgl-haust-edu-cn-s.haust.edu.cn/eams/loginExt.action", false, true))
    }

    @Test fun providerErrorsStayDistinctAndCanStopSilentRecovery() {
        assertEquals(AuthProblem.LOCKED, CampusAuthPolicy.problem("账号已经被锁定"))
        assertEquals(AuthProblem.PASSWORD, CampusAuthPolicy.problem("账号或密码不正确"))
        assertEquals(AuthProblem.SMS, CampusAuthPolicy.problem("短信验证码无效"))
        assertEquals(AuthProblem.CAPTCHA, CampusAuthPolicy.problem("请完成图形验证码"))
        assertEquals(AuthProblem.RATE, CampusAuthPolicy.problem("发送操作太频繁"))
        assertTrue(AuthProblem.LOCKED.stopRecovery)
        assertTrue(AuthProblem.PASSWORD.stopRecovery)
        assertTrue(AuthProblem.CAPTCHA.stopRecovery)
    }

    @Test fun automaticRecoveryHonorsSixtySecondCooldownAndCircuitBreaker() {
        assertTrue(CampusLoginMemory.mayRecover(null, 1000L))
        assertFalse(CampusLoginMemory.mayRecover("1000", 60_999L))
        assertTrue(CampusLoginMemory.mayRecover("1000", 61_000L))
        assertFalse(CampusLoginMemory.mayRecover("blocked", Long.MAX_VALUE))
        assertEquals(60_000L, CampusLoginMemory.AUTO_LOGIN_COOLDOWN_MS)
    }

    @Test fun upgradeChaoxingHttpUpgradesOnlyCleartextChaoxingHosts() {
        assertEquals("https://i.chaoxing.com/base?a=1", upgradeChaoxingHttp("http://i.chaoxing.com/base?a=1"))
        assertEquals("https://chaoxing.com/login", upgradeChaoxingHttp("http://chaoxing.com/login"))
        assertNull(upgradeChaoxingHttp("https://i.chaoxing.com/base"))
        assertNull(upgradeChaoxingHttp("http://evil.chaoxing.com.attacker.net/x"))
        assertNull(upgradeChaoxingHttp("http://www.xueyinonline.com/x"))
        assertNull(upgradeChaoxingHttp(""))
    }

    @Test fun decodeDataUrlBytesAcceptsValidBase64ImageOnly() {
        val raw = CampusAuthPolicy.decodeDataUrlBytes("data:image/png;base64,aGVsbG8=")
        assertNotNull(raw)
        assertEquals("hello", raw!!.decodeToString())
        assertNull(CampusAuthPolicy.decodeDataUrlBytes("https://cas.haust.edu.cn/captcha.jpg"))
        assertNull(CampusAuthPolicy.decodeDataUrlBytes("data:text/plain;base64,aGVsbG8="))
    }

    @Test fun resolveDaySwipeDeltaRequiresThresholdAndHorizontalDominance() {
        assertEquals(1, resolveDaySwipeDelta(dx = -80f, dy = 20f, thresholdPx = 60f))
        assertEquals(-1, resolveDaySwipeDelta(dx = 80f, dy = -20f, thresholdPx = 60f))
        assertEquals(0, resolveDaySwipeDelta(dx = 80f, dy = 70f, thresholdPx = 60f))
        assertEquals(0, resolveDaySwipeDelta(dx = 45f, dy = 0f, thresholdPx = 60f))
    }

    @Test fun eamsLandingDetectsLoginPagesWithoutConfusingHomeOrCas() {
        assertTrue(CampusAuthPolicy.isEamsLanding("https://jwgl-haust-edu-cn-s.haust.edu.cn/eams/loginExt.action"))
        assertTrue(CampusAuthPolicy.isEamsLanding("https://jwgl-haust-edu-cn-s.haust.edu.cn/eams/login.action?foo=1"))
        assertFalse(CampusAuthPolicy.schoolHome("https://jwgl-haust-edu-cn-s.haust.edu.cn/eams/loginExt.action"))
        assertFalse(CampusAuthPolicy.isEamsLanding(EamsParser.CAS_LOGIN_URL))
        assertTrue(CampusAuthPolicy.schoolHome(EamsParser.CAS_LOGIN_URL))
        assertFalse(CampusAuthPolicy.isEamsLanding("https://cas.haust.edu.cn/cas/login"))
        assertFalse(CampusAuthPolicy.isEamsLanding("http://jwgl-haust-edu-cn-s.haust.edu.cn/eams/loginExt.action"))
    }

    @Test fun passwordAndLandingScriptsSupportMobileCasButtonsAndLoggedInCheck() {
        val script = CampusAuthPolicy.passwordScript("cas.haust.edu.cn", "20240001", "secret")
        assertTrue(script.contains("input[type=button]"))
        assertTrue(script.contains("input[name=button]"))
        assertTrue(script.contains(".el-button"))
        assertTrue(script.contains("e.value"))
        assertTrue(CampusAuthPolicy.landingClickScript.contains("立即登录"))
        assertTrue(CampusAuthPolicy.landingClickScript.contains("click()"))
        assertTrue(CampusAuthPolicy.inspectPage.contains("退出|个人信息|课表查询|考试安排|成绩查询|我的课程"))
        assertTrue(CampusAuthPolicy.inspectPage.contains("统一身份认证|用户登录|用户名|忘记密码|请先登录"))
    }

    @Test fun twoHopCasTraceUrlsClassifyGatesLandingAndHomeAccurately() {
        val gate1 = "https://cas.haust.edu.cn/cas/login?service=https://vpn.haust.edu.cn:443/passport/v1/auth/cas?sfDomain=xkp"
        val gate2 = "https://cas-haust-edu-cn-s.haust.edu.cn/cas/login?service=https%3A%2F%2Fjwgl.haust.edu.cn%3A443%2Feams%2Fsso%2Flogin.action%3FtargetUrl%3DaHR0cHM6Ly9qd2ds"
        val ssoHop = "https://jwgl.haust.edu.cn:443/eams/sso/login.action?ticket=ST-1&targetUrl=abc"
        val landingVpn = "https://jwgl-haust-edu-cn-s.haust.edu.cn/eams/loginExt.action"
        val landingDirect = "https://jwgl.haust.edu.cn/eams/loginExt.action"

        assertEquals("cas.haust.edu.cn", CampusAuthPolicy.passwordHost(gate1, false))
        assertEquals("cas-haust-edu-cn-s.haust.edu.cn", CampusAuthPolicy.passwordHost(gate2, false))
        assertFalse(CampusAuthPolicy.isSecondCasGate(gate1))
        assertTrue(CampusAuthPolicy.isSecondCasGate(gate2))

        assertTrue(CampusAuthPolicy.isEamsLanding(landingVpn))
        assertTrue(CampusAuthPolicy.isEamsLanding(landingDirect))
        assertFalse(CampusAuthPolicy.isEamsLanding(ssoHop))
        assertFalse(CampusAuthPolicy.schoolHome(ssoHop))
        assertFalse(CampusAuthPolicy.schoolHome(landingVpn))
        assertTrue(CampusAuthPolicy.schoolHome("https://jwgl-haust-edu-cn-s.haust.edu.cn/eams/homeExt.action"))

        // silentRelogin matches on "missing", so confirm passwordScript references 'missing' (never 'absent').
        val script = CampusAuthPolicy.passwordScript("cas-haust-edu-cn-s.haust.edu.cn", "20240001", "pw")
        assertTrue(script.contains("'missing'"))
        assertFalse(script.contains("'absent'"))
    }
}
