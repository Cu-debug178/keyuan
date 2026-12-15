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

    @Test fun automaticRecoveryHonorsFiveMinuteCooldownAndCircuitBreaker() {
        assertTrue(CampusLoginMemory.mayRecover(null, 1000L))
        assertFalse(CampusLoginMemory.mayRecover("1000", 300999L))
        assertTrue(CampusLoginMemory.mayRecover("1000", 301000L))
        assertFalse(CampusLoginMemory.mayRecover("blocked", Long.MAX_VALUE))
    }
}
