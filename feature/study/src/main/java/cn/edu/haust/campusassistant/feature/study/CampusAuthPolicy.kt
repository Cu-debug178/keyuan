package cn.edu.haust.campusassistant.feature.study

import kotlinx.serialization.json.*
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull

internal enum class AuthMode(val label: String) {
    PASSWORD("密码登录"), SMS("短信登录"), QR("扫码登录"), OFFICIAL("在官方页面登录")
}

internal enum class AuthProblem(val userMessage: String, val stopRecovery: Boolean = false) {
    LOCKED("账号已锁定，请到官方页面处理。", true),
    PASSWORD("账号或密码不正确，请核对后重试。", true),
    SMS("短信验证码无效或已过期。"),
    CAPTCHA("请在官方页面完成验证码。", true),
    RATE("操作过于频繁，请稍后再试。", true),
    TIMEOUT("登录超时，请重新打开。"),
    NETWORK("登录页面连接失败，请检查网络。"),
}

internal object CampusAuthPolicy {
    private val casHosts = setOf("cas.haust.edu.cn", "cas-haust-edu-cn-s.haust.edu.cn")
    private val schoolTransit = casHosts + setOf("vpn.haust.edu.cn", "webvpn.haust.edu.cn")
    private val authPath = Regex("/(?:login|verify|captcha|auth)(?:[/._]|$)", RegexOption.IGNORE_CASE)

    fun passwordHost(url: String, chaoxing: Boolean): String? {
        val parsed = url.toHttpUrlOrNull() ?: return null
        if (parsed.scheme != "https" || parsed.port != 443 || parsed.username.isNotEmpty() || parsed.password.isNotEmpty()) return null
        return parsed.host.takeIf {
            if (chaoxing) it == "passport2.chaoxing.com" && parsed.encodedPath == "/login"
            else it in casHosts && parsed.encodedPath.trimEnd('/') == "/cas/login"
        }
    }

    fun schoolHome(url: String): Boolean {
        val u = url.toHttpUrlOrNull() ?: return false
        return u.scheme == "https" && u.host == "jwgl-haust-edu-cn-s.haust.edu.cn" &&
            u.encodedPath.startsWith("/eams/") && !authPath.containsMatchIn(u.encodedPath)
    }

    fun chaoxingHome(url: String): Boolean {
        val u = url.toHttpUrlOrNull() ?: return false
        return u.scheme == "https" && u.host.endsWith(".chaoxing.com") &&
            !u.host.startsWith("passport") && !authPath.containsMatchIn(u.encodedPath)
    }

    fun isChallengeHost(url: String): Boolean {
        val u = url.toHttpUrlOrNull() ?: return false
        return u.host in schoolTransit || u.host.startsWith("passport")
    }

    fun problem(text: String): AuthProblem? {
        val compact = text.replace(Regex("\\s+"), "")
        return when {
            Regex("(账号|账户|用户).{0,8}(锁定|锁住|冻结)").containsMatchIn(compact) -> AuthProblem.LOCKED
            Regex("(密码|凭据).{0,8}(错误|不正确|有误|不匹配)|账号不存在").containsMatchIn(compact) -> AuthProblem.PASSWORD
            Regex("短信验证码.{0,8}(错误|无效|过期)").containsMatchIn(compact) -> AuthProblem.SMS
            Regex("频繁|发送次数.{0,8}(达到|过多)|请稍后再试").containsMatchIn(compact) -> AuthProblem.RATE
            Regex("登录.{0,8}(超时|过期)").containsMatchIn(compact) -> AuthProblem.TIMEOUT
            Regex("网络.{0,8}(连接失败|异常)|网页无法打开").containsMatchIn(compact) -> AuthProblem.NETWORK
            Regex("滑块|拼图验证|请完成.{0,8}(安全|人机|图形)验证|图形验证码").containsMatchIn(compact) -> AuthProblem.CAPTCHA
            else -> null
        }
    }

    const val inspectPage = """
        (() => {
          const visible = node => !!node && node.getClientRects().length > 0 && getComputedStyle(node).visibility !== 'hidden';
          const inputs = [...document.querySelectorAll('input')].filter(visible);
          const signals = [...document.querySelectorAll('[role=alert],#msg,#errMsg,#error,.err-tip,.error-msg,.toast')]
            .filter(visible).map(node => (node.innerText || '').trim()).join(' ');
          const body = (document.body?.innerText || '').slice(0, 5000);
          return JSON.stringify({
            password: inputs.some(i => i.type === 'password'),
            challenge: inputs.some(i => /captcha|validatecode|verifycode|短信|验证码/i.test([i.name,i.id,i.placeholder].join(' '))) ||
                       /完成安全验证|拖动滑块|拼图验证/.test(body),
            message: signals,
            title: document.title || '',
            qr: /二维码.{0,10}(失效|过期)|请刷新二维码/.test(body) ? 'expired' :
                /已扫码|扫描成功|在.{0,9}手机.{0,9}确认/.test(body) ? 'scanned' : '',
            school: /教务|课表|学籍|教学周|当前学期/.test(body) && !/统一身份认证登录|请先登录/.test(body)
          });
        })()
    """

    /** Fill one official form. The provider retains control of every CAPTCHA, SMS and QR challenge. */
    fun passwordScript(host: String, account: String, password: String) = """
        ((trusted, account, password) => {
          if (location.protocol !== 'https:' || location.host !== trusted) return 'wrong-page';
          if (!(trusted === 'passport2.chaoxing.com' ? location.pathname === '/login' :
                location.pathname.replace(/\/+$/, '') === '/cas/login')) return 'wrong-page';
          const visible = el => !!el && el.getClientRects().length > 0 && !el.disabled && !el.readOnly;
          const inputs = [...document.querySelectorAll('input')].filter(visible);
          const user = inputs.find(i => /^(username|phone|uname|account|mobile)$/i.test(i.name) ||
                                       /^(username|phone|uname|account|mobile)$/i.test(i.id) ||
                                       (i.type === 'text' && /学工号|学号|工号|账号|手机号/.test(i.placeholder || '')));
          const secret = inputs.find(i => i.type === 'password');
          if (!user || !secret) return 'missing';
          const form = secret.form || user.form;
          if (form && new URL(form.action || location.href, location.href).origin !== location.origin) return 'wrong-page';
          for (const [el, value] of [[user,account],[secret,password]]) {
             Object.getOwnPropertyDescriptor(HTMLInputElement.prototype,'value').set.call(el,value);
             el.dispatchEvent(new Event('input',{bubbles:true}));
             el.dispatchEvent(new Event('change',{bubbles:true}));
          }
          if (inputs.some(i => /captcha|validatecode|verifycode|短信|验证码/i.test([i.name,i.id,i.placeholder].join(' '))) ||
              /完成安全验证|拖动滑块|拼图验证/.test(document.body?.innerText || '')) return 'verify';
          const submit = [...(form || document).querySelectorAll('#loginBtn,#loginButton,button[type=submit],input[type=submit],button.login-btn')].find(visible) ||
              [...document.querySelectorAll('button')].find(e => visible(e) && /^(登录|统一身份认证登录|立即登录)$/.test((e.innerText || '').trim()));
          if (!submit || !visible(submit)) return 'filled';
          submit.click();
          return 'submitted';
        })(
    """.trimIndent() + JsonPrimitive(host) + "," + JsonPrimitive(account) + "," + JsonPrimitive(password) + ")"

    const val openQrTab = """
        (() => {
          if (location.protocol !== 'https:' || location.host !== 'passport2.chaoxing.com' || location.pathname !== '/login') return false;
          const candidates = [...document.querySelectorAll('#qrLogin,#qrcodeLogin,#qrTab,[title*="扫码"],[aria-label*="扫码"],button,a')];
          const target = candidates.find(e => e.getClientRects().length &&
             (/qr|ecode/i.test(e.id) || /扫码登录|二维码登录/.test(e.innerText || e.title || e.getAttribute('aria-label') || '')));
          if (!target) return false;
          target.click();
          return true;
        })()
    """
}
