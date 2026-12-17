package cn.edu.haust.campusassistant.feature.study

import cn.edu.haust.campusassistant.core.network.CampusDomainGuard
import cn.edu.haust.campusassistant.core.network.CampusHiddenBrowser
import cn.edu.haust.campusassistant.core.network.CampusLoginPage
import cn.edu.haust.campusassistant.core.network.CampusRelogin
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
    const val INFO_JS = CampusHiddenBrowser.INFO_JS
    fun upgradeCampusHttp(url: String): String? = CampusDomainGuard.upgradeOfficialHttp(url)

    private val casHosts = setOf("cas.haust.edu.cn", "cas-haust-edu-cn-s.haust.edu.cn")
    private val eamsHosts = setOf("jwgl-haust-edu-cn-s.haust.edu.cn", "jwgl.haust.edu.cn")
    private val schoolTransit = casHosts + setOf("vpn.haust.edu.cn", "webvpn.haust.edu.cn")
    private val authPath = Regex("/(?:login|verify|captcha|auth)(?:[/._]|$)", RegexOption.IGNORE_CASE)
    private val eamsLandingPath = Regex("/eams/(?:loginExt|.*login[^/]*\\.action)", RegexOption.IGNORE_CASE)

    fun passwordHost(url: String, chaoxing: Boolean): String? {
        val parsed = url.toHttpUrlOrNull() ?: return null
        if (parsed.scheme != "https" || parsed.port != 443 || parsed.username.isNotEmpty() || parsed.password.isNotEmpty()) return null
        return parsed.host.takeIf {
            if (chaoxing) it == "passport2.chaoxing.com" && parsed.encodedPath == "/login"
            else it in casHosts && parsed.encodedPath.trimEnd('/') == "/cas/login"
        }
    }

    fun isSecondCasGate(url: String): Boolean {
        val parsed = url.toHttpUrlOrNull() ?: return false
        return parsed.scheme == "https" &&
            parsed.host == "cas-haust-edu-cn-s.haust.edu.cn" &&
            parsed.encodedPath.trimEnd('/') == "/cas/login"
    }

    fun schoolHome(url: String): Boolean {
        val u = url.toHttpUrlOrNull() ?: return false
        return u.scheme == "https" && u.host == "jwgl-haust-edu-cn-s.haust.edu.cn" &&
            u.encodedPath.startsWith("/eams/") &&
            !authPath.containsMatchIn(u.encodedPath) &&
            !eamsLandingPath.containsMatchIn(u.encodedPath)
    }

    fun schoolSignedIn(url: String, hasPassword: Boolean, hasAcademicNavigation: Boolean): Boolean =
        !hasPassword && hasAcademicNavigation && schoolHome(url)

    fun isEamsLanding(url: String): Boolean {
        val u = url.toHttpUrlOrNull() ?: return false
        return u.scheme == "https" && u.host in eamsHosts &&
            !u.encodedPath.contains("/sso/", ignoreCase = true) &&
            eamsLandingPath.containsMatchIn(u.encodedPath)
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
          const slideChallenge = /完成安全验证|拖动滑块|拼图验证/.test(body) ||
            !![...document.querySelectorAll('[class*=slider],[id*=slider],[class*=captcha-drag]')].find(visible);
          const toDataUrl = (el) => {
            if (!el) return '';
            try {
              if (el.tagName === 'CANVAS') {
                const u = el.toDataURL('image/png');
                return u && u.length <= 524288 ? u : '';
              }
              if (el.tagName === 'IMG') {
                const src = el.currentSrc || el.src || '';
                if (src.startsWith('data:image/') && src.length <= 524288) return src;
                const w = el.naturalWidth || el.width || 0;
                const h = el.naturalHeight || el.height || 0;
                if (w > 16 && h > 16 && w <= 640 && h <= 640) {
                  const c = document.createElement('canvas');
                  c.width = w; c.height = h;
                  c.getContext('2d').drawImage(el, 0, 0, w, h);
                  const u = c.toDataURL('image/png');
                  return u && u.length <= 524288 ? u : '';
                }
              }
            } catch (e) {}
            return '';
          };
          const capImg = [...document.querySelectorAll('img')].find(img =>
            visible(img) && /captcha|validate|verify|kaptcha|checkcode|yzm|code/i.test([img.id,img.className,img.src,img.alt].join(' '))
          );
          const qrEl = [...document.querySelectorAll('canvas,img')].find(el => {
            if (!visible(el)) return false;
            const r = el.getBoundingClientRect();
            const minSide = Math.min(r.width, r.height);
            return minSide >= 80 && minSide <= 420 && (/qr|ecode/i.test([el.id,el.className,el.src || '',el.alt || ''].join(' ')) || !!el.closest('[id*=qr],[class*=qr]'));
          });
          return JSON.stringify({
            password: inputs.some(i => i.type === 'password'),
            challenge: inputs.some(i => /captcha|validatecode|verifycode|验证码/i.test([i.name,i.id,i.placeholder].join(' '))) || slideChallenge,
            slide: slideChallenge,
            captchaImage: capImg ? toDataUrl(capImg) : '',
            qrImage: qrEl ? toDataUrl(qrEl) : '',
            message: signals,
            title: document.title || '',
            qr: /二维码.{0,10}(失效|过期)|请刷新二维码/.test(body) ? 'expired' :
                /已扫码|扫描成功|在.{0,9}手机.{0,9}确认/.test(body) ? 'scanned' : '',
            school: /退出|个人信息|课表查询|考试安排|成绩查询|我的课程/.test(body) &&
              !/统一身份认证|用户登录|用户名|忘记密码|请先登录/.test(body)
          });
        })()
    """

    const val landingClickScript = """
        (() => {
          const norm = (s) => (s || '').replace(/\s+/g, '');
          const visible = el => !!el && el.getClientRects().length > 0;
          const cands = [...document.querySelectorAll('button, a, input[type=submit], input[type=button], .el-button, div, span, [role=button]')]
            .filter(visible)
            .filter(el => /^(?:登录|统一身份认证登录|立即登录)$/.test(norm(el.innerText || el.value || '')));
          if (!cands.length) return 'none';
          cands[0].click();
          return 'clicked';
        })()
    """

    /** Fill one official form. The provider retains control of every CAPTCHA, SMS and QR challenge. */
    fun passwordScript(host: String, account: String, password: String) = """
        ((trusted, account, password) => {
          if (location.protocol !== 'https:' || location.host !== trusted) return 'wrong-page';
          if (!(trusted === 'passport2.chaoxing.com' ? location.pathname === '/login' :
                location.pathname.replace(/\/+$/, '') === '/cas/login')) return 'wrong-page';
          const visible = el => !!el && el.getClientRects().length > 0 && !el.disabled && !el.readOnly;
          const norm = s => (s || '').replace(/\s+/g, '');
          const inputs = [...document.querySelectorAll('input')].filter(visible);
          // 原仓 auth-flow.ts:118-123,187-188：账号框按 id/name/placeholder/alt/title/className/src
          // 宽匹配，首个可见文本输入兜底（不只看 username/phone）。
          const hints = (el) => [el.id,el.name,el.placeholder,el.alt,el.title,el.className,el.getAttribute('src')].join(' ');
          const accounts = inputs.filter(i => /^(text|tel|email|number|search)$/.test(i.type || 'text'));
          const user = accounts.find(i => /user|account|phone|mobile|student|学号|手机号|工号/i.test(hints(i))) || accounts[0];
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
              [...document.querySelectorAll('input[type=button],input[name=button],.el-button,button,a,[role=button]')].find(e => visible(e) && /^(?:登录|统一身份认证登录|立即登录)$/.test(norm(e.innerText || e.value || '')));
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

    fun requestSmsCodeScript(phone: String) = """
        ((phone) => {
          if (location.origin !== 'https://passport2.chaoxing.com' || location.pathname !== '/login') return 'missing';
          const visible = el => !!el && el.getClientRects().length > 0 && !el.disabled && !el.readOnly;
          const inputs = [...document.querySelectorAll('input')].filter(visible);
          const hints = (el) => [el.id,el.name,el.placeholder,el.alt,el.title,el.className,el.getAttribute('src')].join(' ');
          const phoneEl = inputs.find(i => /phone|mobile|tel|user|account/i.test(hints(i))) ||
            inputs.find(i => /手机|账号/.test(hints(i)));
          if (!phoneEl) return 'missing';
          Object.getOwnPropertyDescriptor(HTMLInputElement.prototype,'value').set.call(phoneEl, phone);
          phoneEl.dispatchEvent(new Event('input',{bubbles:true}));
          phoneEl.dispatchEvent(new Event('change',{bubbles:true}));
          const btn = [...document.querySelectorAll('button,a,input[type=button]')].find(el =>
            el.getClientRects().length > 0 && /获取验证码|发送验证码/.test((el.innerText || el.value || '').trim())
          );
          if (!btn || btn.disabled) return 'missing';
          btn.click();
          const sent = document.querySelector('#showcountdown, .showcountdown') ||
            /短信(?:验证码)?(?:已发送|发送成功)|验证码已发送/.test(document.body?.innerText || '') ||
            [...document.querySelectorAll('button,a,input[type=button],span')].some(el => {
              const t = (el.innerText || el.value || '').replace(/\s+/g, '');
              return (el.getClientRects().length > 0) && /^(?:重新获取|重新发送|获取验证码)?[（(]?\d{1,2}[s秒][）)]?(?:后重发|后重新获取)?$/i.test(t);
            });
          return sent ? 'sent' : 'clicked';
        })(
    """.trimIndent() + JsonPrimitive(phone) + ")"

    fun submitSmsCodeScript(phone: String, code: String) = """
        ((phone, code) => {
          if (location.origin !== 'https://passport2.chaoxing.com' || location.pathname !== '/login') return 'missing';
          const visible = el => !!el && el.getClientRects().length > 0 && !el.disabled && !el.readOnly;
          const inputs = [...document.querySelectorAll('input')].filter(visible);
          const phoneEl = inputs.find(i => /phone|mobile|tel|username|uname|account/i.test([i.name,i.id,i.placeholder].join(' ')));
          const codeEl = inputs.find(i => /code|vercode|msg|短信|验证码/i.test([i.name,i.id,i.placeholder].join(' ')));
          if (!codeEl) return 'missing';
          if (phoneEl && phone) {
            Object.getOwnPropertyDescriptor(HTMLInputElement.prototype,'value').set.call(phoneEl, phone);
            phoneEl.dispatchEvent(new Event('input',{bubbles:true}));
            phoneEl.dispatchEvent(new Event('change',{bubbles:true}));
          }
          Object.getOwnPropertyDescriptor(HTMLInputElement.prototype,'value').set.call(codeEl, code);
          codeEl.dispatchEvent(new Event('input',{bubbles:true}));
          codeEl.dispatchEvent(new Event('change',{bubbles:true}));
          const submit = [...document.querySelectorAll('#loginBtn,#loginButton,button[type=submit],input[type=submit],button.login-btn')].find(visible) ||
            [...document.querySelectorAll('button,input[type=button],input[name=button],.el-button,a,[role=button]')]
              .find(e => visible(e) && /^(登录|立即登录|验证并登录)$/.test((e.innerText || e.value || '').trim()));
          if (!submit) return 'missing';
          submit.click();
          return 'submitted';
        })(
    """.trimIndent() + JsonPrimitive(phone) + "," + JsonPrimitive(code) + ")"

    fun submitCaptchaScript(answer: String) = """
        ((answer) => {
          const cas = ['https://cas.haust.edu.cn','https://cas-haust-edu-cn-s.haust.edu.cn'].includes(location.origin) &&
            location.pathname.replace(/\/+$/, '') === '/cas/login';
          const cx = location.origin === 'https://passport2.chaoxing.com' && location.pathname === '/login';
          if (!cas && !cx) return 'missing';
          const visible = el => !!el && el.getClientRects().length > 0 && !el.disabled && !el.readOnly;
          const inputs = [...document.querySelectorAll('input')].filter(visible);
          const capEl = inputs.find(i => /captcha|validatecode|verifycode|验证码/i.test([i.name,i.id,i.placeholder].join(' ')));
          if (!capEl) return 'missing';
          Object.getOwnPropertyDescriptor(HTMLInputElement.prototype,'value').set.call(capEl, answer);
          capEl.dispatchEvent(new Event('input',{bubbles:true}));
          capEl.dispatchEvent(new Event('change',{bubbles:true}));
          const form = capEl.form;
          const submit = [...(form || document).querySelectorAll('#loginBtn,#loginButton,button[type=submit],input[type=submit],button.login-btn')].find(visible) ||
            [...document.querySelectorAll('button,input[type=button],input[name=button],.el-button,a,[role=button]')]
              .find(e => visible(e) && /^(登录|确认|提交|确定|统一身份认证登录|立即登录)$/.test((e.innerText || e.value || '').trim()));
          if (!submit) return 'missing';
          submit.click();
          return 'submitted';
        })(
    """.trimIndent() + JsonPrimitive(answer) + ")"

    internal fun decodeDataUrlBytes(dataUrl: String): ByteArray? {
        if (!dataUrl.startsWith("data:image/", ignoreCase = true)) return null
        val comma = dataUrl.indexOf(',')
        if (comma <= 0 || comma >= dataUrl.length - 1) return null
        val meta = dataUrl.substring(0, comma)
        if (!meta.contains(";base64", ignoreCase = true)) return null
        return runCatching {
            java.util.Base64.getDecoder().decode(dataUrl.substring(comma + 1))
        }.getOrNull()
    }
}

/** Use the established official form selectors for remembered-password recovery. */
fun campusReloginPage(target: CampusAuthTarget): CampusLoginPage {
    require(target == CampusAuthTarget.EAMS || target == CampusAuthTarget.CHAOXING)
    val chaoxing = target == CampusAuthTarget.CHAOXING
    return CampusLoginPage(
        start = target.startUrl,
        signedIn = { url, state, cookie ->
            val hasPassword = (state["password"] as? JsonPrimitive)?.booleanOrNull == true
            if (chaoxing) {
                !hasPassword && CampusAuthPolicy.chaoxingHome(url) &&
                    Regex("(?:^|;\\s*)(?:_uid|UID|uf|vc3)=").containsMatchIn(cookie)
            } else {
                CampusAuthPolicy.schoolSignedIn(
                    url, hasPassword, (state["school"] as? JsonPrimitive)?.booleanOrNull == true,
                )
            }
        },
        passwordHost = { CampusAuthPolicy.passwordHost(it, chaoxing) },
        passwordScript = CampusAuthPolicy::passwordScript,
        inspect = CampusAuthPolicy.inspectPage,
        canEnterPortal = { !chaoxing && CampusAuthPolicy.isEamsLanding(it) },
        openPortal = CampusAuthPolicy.landingClickScript,
        rejection = { text ->
            when (CampusAuthPolicy.problem(text)) {
                AuthProblem.CAPTCHA -> CampusRelogin.CHALLENGE
                AuthProblem.LOCKED, AuthProblem.PASSWORD, AuthProblem.RATE, AuthProblem.SMS ->
                    CampusRelogin.CREDENTIALS_REJECTED
                AuthProblem.TIMEOUT, AuthProblem.NETWORK -> CampusRelogin.UNAVAILABLE
                null -> null
            }
        },
    )
}
