package cn.edu.haust.campusassistant.core.network

import android.annotation.SuppressLint
import android.content.Context
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebView
import android.webkit.WebViewClient
import android.webkit.CookieManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import java.io.IOException
import kotlin.coroutines.resume

data class SchoolHomeInfo(val studentName: String = "", val currentWeek: Int = 0, val account: String = "")

enum class SchoolVerifyFailure {
    EXPIRED,
    TIMEOUT,
    NETWORK,
    LANDING_STUCK,
    UNKNOWN,
}

data class SchoolVerifyResult(
    val verified: Boolean,
    val info: SchoolHomeInfo = SchoolHomeInfo(),
    val failure: SchoolVerifyFailure? = null,
    val stage: String = "",
    val finalHost: String = "",
    val finalPath: String = "",
    val detail: String = "",
    /** 原仓 status.checkedAt：验活成功时刻（epoch ms），用于周次锚点按验活所在周周一计算。 */
    val checkedAt: Long = 0L,
)

class SchoolSessionVerifyException(
    val failure: SchoolVerifyFailure,
    message: String,
) : IllegalStateException(message)

data class CampusPageHtml(val url: String, val html: String)

sealed interface CampusCardPage {
    data class Balance(val value: String) : CampusCardPage
    data object LoginRequired : CampusCardPage
    data object Unavailable : CampusCardPage
}

object CampusCardBalance {
    private val patterns = listOf(
        """(?:校园卡|一卡通)[\s\S]{0,36}?余额[：:\s¥￥]*(\d+(?:\.\d+)?)\s*元?""",
        """余额[：:\s¥￥]*(\d+(?:\.\d+)?)\s*元""",
        """(?:校园卡|一卡通)[\s\S]{0,24}?[¥￥]\s*(\d+(?:\.\d+)?)""",
    )
    private val regexes = patterns.map(::Regex)
    internal val scriptPatterns = patterns.joinToString(" ||\n") { "text.match(/$it/)" }

    fun extract(text: String): String? =
        regexes.firstNotNullOfOrNull { it.find(text)?.groupValues?.get(1) }
}

enum class CampusRelogin { SUCCESS, CHALLENGE, CREDENTIALS_REJECTED, UNAVAILABLE }

/** Visible login supplies the same official page and form recognition used in the background. */
class CampusLoginPage(
    val start: String,
    val signedIn: (String, JsonObject, String) -> Boolean,
    val passwordHost: (String) -> String?,
    val passwordScript: (String, String, String) -> String,
    val inspect: String,
    val canEnterPortal: (String) -> Boolean = { false },
    val openPortal: String = "",
    val rejection: (String) -> CampusRelogin? = { null },
)

/**
 * The engine creates one unattached WebView per operation on the main thread. A mutex keeps
 * navigation and cookie export serial. The two realms use independent WebView profiles.
 */
class CampusHiddenBrowser(context: Context, private val jar: CampusCookieJar) {
    private val appContext = context.applicationContext
    private val lane = Mutex()
    private val schoolEpoch = java.util.concurrent.atomic.AtomicLong()

    fun invalidateSchoolSession() {
        schoolEpoch.incrementAndGet()
    }

    suspend fun fetchCardBalance(): CampusCardPage = browser(SCHOOL) {
        val landed = load(CARD_INDEX, 12_000L)
        if (isSchoolLogin(landed)) return@browser CampusCardPage.LoginRequired
        val page = await(8_000L, 250L) {
            json(CARD_SCRIPT)?.takeIf { it.flag("isLogin") || it.text("balance").isNotEmpty() }
        }
        when {
            page == null -> CampusCardPage.Unavailable
            page.flag("isLogin") -> CampusCardPage.LoginRequired
            else -> {
                export()
                CampusCardPage.Balance(page.text("balance"))
            }
        }
    }

    suspend fun warmupNoticePortal(): Boolean = browser(SCHOOL) {
        val url = load(CARD_INDEX, 8_000L)
        if (isSchoolLogin(url)) return@browser false
        export()
        true
    }

    suspend fun verifySchoolSession(sessionCookies: CampusCookieJar = jar): SchoolVerifyResult =
        browser(SCHOOL, sessionCookies) {
            if (sessionCookies !== jar) {
                CampusWebSession.clearCookies(cookies, SCHOOL)
            }
            var landed = try {
                load(EAMS_HOME, 15_000L)
            } catch (err: IOException) {
                val failure = if (err.message?.contains("超时") == true) SchoolVerifyFailure.TIMEOUT else SchoolVerifyFailure.NETWORK
                val current = web.url.orEmpty()
                val (h, p) = CampusAuthDiag.sanitizeUrl(current)
                CampusAuthDiag.record("verify_school_load", current, outcome = "fail", reason = failure.name)
                return@browser SchoolVerifyResult(
                    verified = false,
                    failure = failure,
                    stage = "load_home",
                    finalHost = h,
                    finalPath = p,
                    detail = err.message.orEmpty(),
                )
            }

            if (isEamsLanding(landed)) {
                CampusAuthDiag.record("verify_school_landing", landed, outcome = "click_landing")
                var clicked = false
                landed = await(15_000L, 550L) {
                    val current = web.url.orEmpty().takeIf(::allowed) ?: return@await null
                    if (isEamsLanding(current)) {
                        if (!clicked && evaluate(LANDING_CLICK_JS) == "clicked") clicked = true
                        null
                    } else if (isSchoolLogin(current)) {
                        current.takeIf { json(LOGGED_IN_JS)?.flag("loginPrompt") == true }
                    } else {
                        current.takeIf { json(LOGGED_IN_JS)?.flag("ok") == true }
                    }
                } ?: web.url.orEmpty().ifBlank { landed }
            }

            val (landedHost, landedPath) = CampusAuthDiag.sanitizeUrl(landed)
            if (isEamsLanding(landed)) {
                CampusAuthDiag.record("verify_school", landed, outcome = "fail", reason = "LANDING_STUCK")
                return@browser SchoolVerifyResult(
                    verified = false,
                    failure = SchoolVerifyFailure.LANDING_STUCK,
                    stage = "landing_stuck",
                    finalHost = landedHost,
                    finalPath = landedPath,
                )
            }
            if (landedHost != EAMS_HOST || isSchoolLogin(landed)) {
                CampusAuthDiag.record("verify_school", landed, outcome = "fail", reason = "EXPIRED")
                return@browser SchoolVerifyResult(
                    verified = false,
                    failure = SchoolVerifyFailure.EXPIRED,
                    stage = "redirect_login",
                    finalHost = landedHost,
                    finalPath = landedPath,
                )
            }

            var lastProbe: JsonObject? = null
            val verifiedProbe = await(4_800L, 300L) {
                val curUrl = web.url.orEmpty()
                if (isSchoolLogin(curUrl)) return@await JsonObject(emptyMap())
                val probe = json(LOGGED_IN_JS)
                if (probe != null) lastProbe = probe
                val info = decodeSchoolHomeInfo(evaluate(INFO_JS))
                val isLoggedIn = probe?.flag("ok") == true ||
                    info.account.isNotBlank() || info.studentName.isNotBlank() || info.currentWeek > 0
                if (isLoggedIn) probe ?: JsonObject(emptyMap()) else null
            }
            val currentUrl = web.url.orEmpty().ifBlank { landed }
            val (finalHost, finalPath) = CampusAuthDiag.sanitizeUrl(currentUrl)
            val finalProbe = verifiedProbe?.takeIf { it.isNotEmpty() } ?: lastProbe ?: json(LOGGED_IN_JS)

            if (isSchoolLogin(currentUrl) || isEamsLanding(currentUrl) || finalProbe?.flag("loginPrompt") == true) {
                val failure = if (isEamsLanding(currentUrl)) SchoolVerifyFailure.LANDING_STUCK else SchoolVerifyFailure.EXPIRED
                CampusAuthDiag.record(
                    "verify_school",
                    currentUrl,
                    cookieHeader = cookies.getCookie(currentUrl),
                    outcome = "fail",
                    reason = failure.name,
                )
                return@browser SchoolVerifyResult(
                    verified = false,
                    failure = failure,
                    stage = "probe_login",
                    finalHost = finalHost,
                    finalPath = finalPath,
                )
            }

            var info = decodeSchoolHomeInfo(evaluate(INFO_JS))
            val probeOk = finalProbe?.flag("ok") == true ||
                info.account.isNotBlank() || info.studentName.isNotBlank() || info.currentWeek > 0
            if (!probeOk) {
                CampusAuthDiag.record(
                    "verify_school",
                    currentUrl,
                    cookieHeader = cookies.getCookie(currentUrl),
                    outcome = "fail",
                    reason = "TIMEOUT",
                )
                return@browser SchoolVerifyResult(
                    verified = false,
                    failure = SchoolVerifyFailure.TIMEOUT,
                    stage = "probe_timeout",
                    finalHost = finalHost,
                    finalPath = finalPath,
                    detail = "len=${finalProbe?.get("len")?.primitive()?.intOrNull ?: 0}",
                )
            }

            if (info.studentName.isBlank() || info.currentWeek <= 0) {
                repeat(2) {
                    delay(350L)
                    val retry = decodeSchoolHomeInfo(evaluate(INFO_JS))
                    info = SchoolHomeInfo(
                        studentName = info.studentName.ifBlank { retry.studentName },
                        currentWeek = info.currentWeek.takeIf { it > 0 } ?: retry.currentWeek,
                        account = info.account.ifBlank { retry.account },
                    )
                    if (info.studentName.isNotBlank() && info.currentWeek > 0) return@repeat
                }
            }
            export()
            CampusAuthDiag.record(
                "verify_school",
                currentUrl,
                cookieHeader = cookies.getCookie(currentUrl),
                outcome = "ok",
                reason = "week=${info.currentWeek}",
            )
            SchoolVerifyResult(
                verified = true,
                info = info,
                stage = "verified",
                finalHost = finalHost,
                finalPath = finalPath,
                checkedAt = System.currentTimeMillis(),
            )
        }

    suspend fun readSchoolHomeInfo(sessionCookies: CampusCookieJar = jar): SchoolHomeInfo? =
        verifySchoolSession(sessionCookies).takeIf { it.verified }?.info

    suspend fun fetchEamsTableHtml(
        infoUrl: String,
        tableUrl: String,
        isCourse: Boolean,
        recognizes: (String) -> Boolean,
    ): CampusPageHtml? = browser(SCHOOL) {
        require(infoUrl.toHttpUrlOrNull()?.host == EAMS_HOST && tableUrl.toHttpUrlOrNull()?.host == EAMS_HOST)
        val entry = load(infoUrl, 15_000L)
        if (isSchoolLogin(entry)) return@browser CampusPageHtml(entry, "")
        if (!isEamsTablePage(entry)) return@browser null
        val info = json(EAMS_PAGE_INFO)
        val ids = info?.text("ids").orEmpty().takeIf { it.all(Char::isDigit) }.orEmpty()
        val semester = info?.text("semester").orEmpty().ifBlank {
            SEMESTER.find(cookies.getCookie(infoUrl).orEmpty())?.groupValues?.getOrNull(1).orEmpty()
        }.takeIf { it.all(Char::isDigit) }.orEmpty()
        val destination = tableUrl.toHttpUrl().newBuilder().addQueryParameter("ignoreHead", "1").apply {
            if (semester.isNotBlank()) addQueryParameter("semester.id", semester)
            if (isCourse) {
                addQueryParameter("setting.kind", "std")
                addQueryParameter("startWeek", "")
                if (ids.isNotBlank()) addQueryParameter("ids", ids)
            }
        }.build().toString()

        delay(700L)
        var landed = load(destination, 15_000L)
        if (isSchoolLogin(landed)) return@browser CampusPageHtml(landed, "")
        if (!isEamsTablePage(landed)) return@browser null
        if (evaluate("document.body?.innerText || ''").contains("请不要过快点击")) {
            delay(2_500L)
            landed = load(destination, 15_000L)
            if (isSchoolLogin(landed)) return@browser CampusPageHtml(landed, "")
            if (!isEamsTablePage(landed)) return@browser null
        }
        val html = await(8_000L, 300L) {
            val body = evaluate(OUTER_HTML)
            if (isSchoolLogin(web.url.orEmpty()) || recognizes(body)) body else null
        }
        export()
        html?.let { CampusPageHtml(web.url ?: landed, it) }
    }

    /**
     * 学习通页面在隐藏 WebView 中加载并读取渲染后的 HTML（原仓 chaoxing.ts:612-666 的 WebView 兜底）。
     * 每个页面使用独立的临时 profile + 原生 CookieJar 种子；加载完成后短暂等待前端异步渲染。
     */
    suspend fun loadChaoxingHtml(url: String, timeoutMs: Long = 12_000L, settleMs: Long = 900L): CampusPageHtml? =
        browser(CHAOXING) {
            val landed = load(url, timeoutMs)
            if (settleMs > 0) kotlinx.coroutines.delay(settleMs)
            if (isChaoxingLoginUrlCompat(web.url ?: landed)) {
                return@browser CampusPageHtml(web.url ?: landed, "")
            }
            val html = evaluate("(() => { const t = (document.body?.innerText || '').trim(); const c = t.charCodeAt(0); return (c === 123 || c === 91) ? t : (document.documentElement?.outerHTML || ''); })()")
            if (html.isBlank()) return@browser null
            export()
            CampusPageHtml(web.url ?: landed, html)
        }

    private fun isChaoxingLoginUrlCompat(url: String): Boolean {
        val host = url.toHttpUrlOrNull()?.host.orEmpty()
        return host == "passport2.chaoxing.com" || url.contains("/login", ignoreCase = true)
    }

    /**
     * 原仓 notices.ts fetchList(engine) 的 WebView 回退：在官方校园网会话中打开目标 URL，
     * 返回渲染后的正文（JSON 接口返回纯文本 JSON，HTML 页返回 outerHTML）。
     */
    suspend fun loadSchoolPageHtml(url: String, timeoutMs: Long = 12_000L, settleMs: Long = 0L): CampusPageHtml? =
        browser(SCHOOL) {
            val landed = load(url, timeoutMs)
            if (settleMs > 0) kotlinx.coroutines.delay(settleMs)
            val html = evaluate("(() => { const t = (document.body?.innerText || '').trim(); const c = t.charCodeAt(0); return (c === 123 || c === 91) ? t : (document.documentElement?.outerHTML || ''); })()")
            if (html.isBlank()) null else {
                export()
                CampusPageHtml(web.url ?: landed, html)
            }
        }

    suspend fun loadNoticeHtml(url: String, timeoutMs: Long = 10_000L): CampusPageHtml? = browser(SCHOOL) {
        val landed = load(url, timeoutMs)
        if (isSchoolLogin(landed)) return@browser null
        val html = await(3_000L, 300L) {
            evaluate(NOTICE_SCRIPT).takeIf(String::isNotBlank)
        }
        export()
        html?.let { CampusPageHtml(web.url ?: landed, it) }
    }

    suspend fun ensureCwpaySession(idToken: String?): Boolean = browser(SCHOOL) {
        if (!idToken.isNullOrBlank()) {
            val login = "https://cas.haust.edu.cn/cas/login".toHttpUrl().newBuilder()
                .addQueryParameter("service", CWPAY_LOGIN).build().toString()
            val landed = load(login, 15_000L, mapOf("X-Id-Token" to idToken))
            if (isCwpayReady(landed)) {
                export()
                return@browser true
            }
        }
        val ready = isCwpayReady(load(CWPAY_REFERER, 12_000L))
        if (ready) export()
        ready
    }

    suspend fun cwpayPost(url: String, bodyJson: String, csrf: String): CampusHttpResponse = browser(SCHOOL) {
        require(isCwpayRead(url)) { "不支持的电费查询地址" }
        val landed = load(CWPAY_REFERER, 12_000L)
        if (!isCwpayReady(landed)) return@browser CampusHttpResponse(401, landed, "")
        evaluate(
            """
            (() => {
              if (location.origin !== ${quoted(CWPAY_ORIGIN)}) return false;
              const ctrl = new AbortController();
              const timer = setTimeout(() => ctrl.abort(), 14000);
              const headers = {"Content-Type":"application/json; charset=UTF-8",
                "Accept":"application/json, text/plain, */*","X-Requested-With":"XMLHttpRequest"};
              const csrf = ${quoted(csrf)};
              if (csrf) headers["x-csrfToken"] = csrf;
              window.__campusPowerResult = null;
              fetch(${quoted(url)}, {method:"POST", credentials:"same-origin", redirect:"manual",
                headers, body:${quoted(bodyJson)}, signal:ctrl.signal})
                .then(async (r) => ({status:r.type === "opaqueredirect" ? 401 : r.status,
                  data:r.type === "opaqueredirect" ? "" : await r.text()}))
                .catch(() => ({status:0,data:""}))
                .then((result) => { window.__campusPowerResult = result; })
                .finally(() => clearTimeout(timer));
              return true;
            })()
            """.trimIndent(),
        )
        val result = await(15_000L, 150L) {
            json("(() => { const r=window.__campusPowerResult; return r ? JSON.stringify(r) : ''; })()")
        } ?: return@browser CampusHttpResponse(504, url, "")
        export()
        CampusHttpResponse(result["status"].primitive()?.intOrNull ?: 0, url, result.text("data"))
    }

    suspend fun silentReloginSchool(account: String, password: String, page: CampusLoginPage): CampusRelogin =
        silentRelogin(SCHOOL, account, password, page)

    suspend fun silentReloginChaoxing(account: String, password: String, page: CampusLoginPage): CampusRelogin =
        silentRelogin(CHAOXING, account, password, page)

    private suspend fun silentRelogin(
        realm: CampusWebSession.Realm,
        account: String,
        password: String,
        page: CampusLoginPage,
    ): CampusRelogin = browser(realm) {
        CampusAuthDiag.record("silent_relogin_start", page.start, outcome = realm.name)
        try {
            load(page.start, 15_000L)
        } catch (err: IOException) {
            CampusAuthDiag.record("silent_relogin_load", page.start, outcome = "fail", reason = "NETWORK")
            return@browser CampusRelogin.UNAVAILABLE
        }
        val submitted = mutableSetOf<String>()
        val entered = mutableSetOf<String>()
        val outcome = await(if (realm == SCHOOL) 70_000L else 45_000L, 550L) {
            val url = web.url?.takeIf { allowed(it) } ?: return@await null
            val state = json(page.inspect) ?: return@await null
            if (page.signedIn(url, state, cookies.getCookie(url).orEmpty())) {
                export()
                CampusAuthDiag.record("silent_relogin", url, cookieHeader = cookies.getCookie(url), outcome = "ok")
                return@await CampusRelogin.SUCCESS
            }
            if (state.flag("challenge") || state.flag("slide")) {
                CampusAuthDiag.record("silent_relogin", url, outcome = "fail", reason = "CHALLENGE")
                return@await CampusRelogin.CHALLENGE
            }
            page.rejection(state.text("message"))?.let { rej ->
                CampusAuthDiag.record("silent_relogin", url, outcome = "fail", reason = rej.name)
                return@await rej
            }

            if (page.canEnterPortal(url) && url !in entered) {
                if (evaluate(page.openPortal) == "clicked") entered.add(url)
            }
            val host = page.passwordHost(url)
            if (host != null && state.flag("password") && submitted.add(host)) {
                val res = evaluate(page.passwordScript(host, account, password))
                CampusAuthDiag.record("silent_relogin_submit", url, outcome = res)
                when (res) {
                    "verify", "captcha", "abort-captcha", "abort-risk" -> return@await CampusRelogin.CHALLENGE
                    "missing", "wrong-page", "" -> submitted.remove(host)
                    "submitted" -> if (realm == SCHOOL) delay(1_100L)
                }
            }
            null
        } ?: CampusRelogin.UNAVAILABLE.also {
            CampusAuthDiag.record("silent_relogin", web.url.orEmpty(), outcome = "fail", reason = "TIMEOUT")
        }
        outcome
    }

    @SuppressLint("SetJavaScriptEnabled")
    private suspend fun <T> browser(
        realm: CampusWebSession.Realm,
        sessionCookies: CampusCookieJar = jar,
        block: suspend Session.() -> T,
    ): T = lane.withLock {
        withContext(Dispatchers.Main.immediate) {
            val view = WebView(appContext)
            try {
                val profile = if (sessionCookies === jar) "-background" else "-verify-login"
                val cookies = CampusWebSession.prepare(view, realm, true, realm.profile + profile)
                view.settings.javaScriptEnabled = true
                view.settings.domStorageEnabled = true
                Session(view, realm, cookies, sessionCookies).block()
            } finally {
                view.stopLoading()
                view.destroy()
            }
        }
    }

    private inner class Session(
        val web: WebView,
        val realm: CampusWebSession.Realm,
        val cookies: CookieManager,
        private val sessionCookies: CampusCookieJar,
    ) {
        private val epoch = schoolEpoch.get()
        private var finished: String? = null
        private var failed = false
        private var seeded = false

        init {
            web.webViewClient = object : WebViewClient() {
                override fun shouldInterceptRequest(view: WebView, request: WebResourceRequest): WebResourceResponse? =
                    CampusWebSession.blockedResource(request, realm)

                override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean {
                    val url = request.url.toString()
                    if (request.isForMainFrame && request.method == "GET") {
                        val https = CampusDomainGuard.upgradeOfficialHttp(url)
                        if (https != null && allowed(https)) {
                            view.loadUrl(https)
                            return true
                        }
                    }
                    return !CampusWebSession.allowsResource(url, request.isForMainFrame, realm)
                }

                override fun onPageFinished(view: WebView, url: String) {
                    if (allowed(url)) finished = url
                }

                override fun onReceivedError(view: WebView, request: WebResourceRequest, error: WebResourceError) {
                    if (request.isForMainFrame && error.errorCode != ERROR_UNKNOWN) failed = true
                }
            }
        }

        fun allowed(url: String): Boolean = CampusWebSession.allowsResource(url, true, realm)

        suspend fun load(url: String, timeoutMs: Long, headers: Map<String, String> = emptyMap()): String {
            require(allowed(url))
            val landed = withTimeoutOrNull(timeoutMs) {
                if (!seeded) {
                    suspendCancellableCoroutine<Unit> { waiter ->
                        CampusWebSession.seedRealm(cookies, sessionCookies, realm, url) { if (waiter.isActive) waiter.resume(Unit) }
                    }
                    seeded = true
                }
                finished = null
                failed = false
                web.loadUrl(url, headers)
                await(timeoutMs, 125L) {
                    if (failed) throw IOException("浏览器页面加载失败")
                    val current = web.url.orEmpty()
                    current.takeIf { allowed(it) && finished?.substringBefore('#') == it.substringBefore('#') }
                }
            }
            return landed ?: throw IOException("浏览器页面加载超时")
        }

        suspend fun evaluate(source: String): String {
            val current = web.url?.takeIf { allowed(it) }?.toHttpUrlOrNull() ?: return ""
            val origin = current.scheme + "://" + current.host + if (current.port == 443) "" else ":" + current.port
            val guarded = "(() => location.origin === " + quoted(origin) + " ? (" + source + ") : null)()"
            return withTimeoutOrNull(2_000L) {
                suspendCancellableCoroutine<String> { waiter ->
                    web.evaluateJavascript(guarded) { raw ->
                        if (waiter.isActive) waiter.resume(decodeResult(raw))
                    }
                }
            }.orEmpty()
        }

        suspend fun json(source: String): JsonObject? {
            val raw = evaluate(source)
            return runCatching { Json.parseToJsonElement(raw) as? JsonObject }.getOrNull()
        }

        fun export() {
            if (realm == SCHOOL && epoch != schoolEpoch.get()) return
            CampusWebSession.exportRealm(cookies, sessionCookies, realm, web.url.orEmpty())
        }
    }

    companion object {
        private val SCHOOL = CampusWebSession.Realm.SCHOOL
        private val CHAOXING = CampusWebSession.Realm.CHAOXING
        private const val CARD_INDEX = "https://i-haust-edu-cn-s.haust.edu.cn/main.html#/Index"
        private const val EAMS_HOST = "jwgl-haust-edu-cn-s.haust.edu.cn"
        const val EAMS_HOME = "https://$EAMS_HOST/eams/homeExt.action"
        private const val CWPAY_ORIGIN = "https://cwpay.haust.edu.cn"
        private const val CWPAY_LOGIN = "$CWPAY_ORIGIN/xysf/CasLogin.aspx"
        private const val CWPAY_REFERER = "$CWPAY_ORIGIN/xysf/aAppPage/index.aspx?type=3"
        private const val OUTER_HTML = "document.documentElement?.outerHTML || ''"
        private val SEMESTER = Regex("(?:^|;\\s*)semester\\.id=(\\d+)")

        private val CARD_SCRIPT = """
            (() => {
              const text = document.body?.innerText || '';
              const m = ${CampusCardBalance.scriptPatterns};
              return JSON.stringify({balance:m ? m[1] : null,
                isLogin:/统一身份认证|统一认证|用户登录|忘记密码/.test(text) || /\/cas\/|loginExt|passport/i.test(location.href)});
            })()
        """

        const val INFO_JS = """
            (() => {
              if (location.hostname !== "jwgl-haust-edu-cn-s.haust.edu.cn") return "";
              const text = (document.body?.innerText || '').replace(/\s+/g, ' ');
              const n = text.match(/您好[，,\s]*([\u4e00-\u9fa5]{2,4})/) ||
                text.match(/([\u4e00-\u9fa5]{2,4})\s*[（(]\s*\d{8,}\s*[)）]/) ||
                text.match(/学生[：:\s]*([\u4e00-\u9fa5]{2,4})/);
              let weekNum = 0;
              const pickWeek = (m) => {
                const v = m && Number(m[1]);
                return Number.isInteger(v) && v >= 1 && v <= 30 ? v : 0;
              };
              const textPatterns = [
                /第\s*(\d{1,2})\s*教学周/,
                /(?:当前|本周|当前学期)[为是：:\s]*第\s*(\d{1,2})\s*周/,
                /教学周[：:\s]*第?\s*(\d{1,2})\s*周?/,
              ];
              for (const re of textPatterns) {
                const w = pickWeek(text.match(re));
                if (w > 0) { weekNum = w; break; }
              }
              if (!weekNum) {
                const nodes = document.querySelectorAll('[id*="week" i],[class*="week" i],[data-week]');
                for (const el of nodes) {
                  const raw = el.getAttribute('data-week') || el.innerText || '';
                  const w = pickWeek(String(raw).match(/(\d{1,2})/));
                  if (w > 0) { weekNum = w; break; }
                }
              }
              if (!weekNum) {
                const html = document.documentElement?.innerHTML || '';
                const hm = html.match(/(?:currentWeek|curWeek|weekIndex)\s*[:=]\s*['"]?(\d{1,2})['"]?/);
                weekNum = pickWeek(hm);
              }
              const id = text.match(/(?:学号[：:\s]*|[（(])(\d{8,20})(?!\d)/);
              return JSON.stringify({name:n ? n[1] : '', week:weekNum, account:id ? id[1] : ''});
            })()
        """

        private const val LOGGED_IN_JS = """
            (() => {
              const text = (document.body?.innerText || '').trim();
              const hasPass = !!document.querySelector('input[type="password"]');
              const loginPrompt = hasPass || /统一身份认证|用户登录|忘记密码|请(?:先|重新)登录/.test(text);
              const hit = /退出|个人信息|课表查询|考试安排|成绩查询|我的课程|教务|课表|学籍|教学周|当前学期/.test(text);
              return JSON.stringify({ ok: !loginPrompt && hit, loginPrompt: loginPrompt, len: text.length, url: location.href });
            })()
        """

        private const val LANDING_CLICK_JS = """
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

        private const val EAMS_PAGE_INFO = """
            (() => {
              const html = document.documentElement?.innerHTML || '';
              const ids = html.match(/ids\s*=\s*['"]?(\d+)/i);
              const semester = document.cookie.match(/(?:^|;\s*)semester\.id=(\d+)/) ||
                document.querySelector('[name="semester.id"]')?.value?.match(/^(\d+)$/) ||
                html.match(/semester\.id\s*=\s*['"]?(\d+)/i);
              return JSON.stringify({ids:ids ? ids[1] : '', semester:semester ? semester[1] : ''});
            })()
        """
        private const val NOTICE_SCRIPT = """
            (() => {
              const body = document.querySelector('article, .v_news_content, .wp_articlecontent, .ql-editor') || document.body;
              if (!body || document.readyState === 'loading' || document.querySelector('input[type="password"]')) return '';
              if (body.innerText.trim().length < 35) return '';
              return document.documentElement.outerHTML;
            })()
        """

        fun decodeSchoolHomeInfo(raw: String): SchoolHomeInfo {
            val value = runCatching { Json.parseToJsonElement(raw) as? JsonObject }.getOrNull()
                ?: return SchoolHomeInfo()
            return SchoolHomeInfo(
                studentName = value.text("name"),
                currentWeek = value["week"].primitive()?.intOrNull?.takeIf { it in 1..30 } ?: 0,
                account = value.text("account").takeIf { it.matches(Regex("[0-9]{8,20}")) }.orEmpty(),
            )
        }

        internal fun isCwpayRead(raw: String): Boolean {
            val url = raw.toHttpUrlOrNull() ?: return false
            return CampusDomainGuard.isAllowedUrl(url) && url.host == "cwpay.haust.edu.cn" && url.port == 443 &&
                url.encodedPath in setOf(
                    "/xysf/api/Token/Csrf",
                    "/xysf/api/user/ElecRoom/GetOption",
                    "/xysf/aAppPage/index.aspx/GetRechargeInfo",
                )
        }

        private fun isCwpayReady(raw: String): Boolean {
            val url = raw.toHttpUrlOrNull() ?: return false
            return url.host == "cwpay.haust.edu.cn" && url.encodedPath.startsWith("/xysf/") &&
                !url.encodedPath.contains("login", ignoreCase = true)
        }

        internal fun isEamsLanding(raw: String): Boolean {
            val url = raw.toHttpUrlOrNull() ?: return false
            val hostOk = url.host == EAMS_HOST || url.host == "jwgl.haust.edu.cn"
            if (!hostOk) return false
            val p = url.encodedPath
            return (p.contains("/eams/login", ignoreCase = true) || p.contains("loginExt", ignoreCase = true)) &&
                !p.contains("/sso/", ignoreCase = true)
        }

        private fun isEamsTablePage(raw: String): Boolean {
            val url = raw.toHttpUrlOrNull() ?: return false
            return url.host == EAMS_HOST && url.encodedPath.startsWith("/eams/")
        }

        internal fun isSchoolLogin(raw: String): Boolean {
            val url = raw.toHttpUrlOrNull() ?: return false
            return url.host in setOf("cas.haust.edu.cn", "cas-haust-edu-cn-s.haust.edu.cn", "vpn.haust.edu.cn", "webvpn.haust.edu.cn") ||
                url.encodedPath.contains("login", true)
        }

        private fun quoted(s: String) = JsonPrimitive(s).toString()
        private fun decodeResult(raw: String?) =
            runCatching { Json.parseToJsonElement(raw.orEmpty()).primitive()?.contentOrNull }.getOrNull().orEmpty()

        private fun Any?.primitive() = this as? JsonPrimitive
        private fun JsonObject.text(key: String) = get(key).primitive()?.contentOrNull.orEmpty()
        private fun JsonObject.flag(key: String) = get(key).primitive()?.booleanOrNull == true

        private suspend fun <T> await(timeout: Long, interval: Long, read: suspend () -> T?): T? =
            withTimeoutOrNull(timeout) {
                var result = read()
                while (result == null) {
                    delay(interval)
                    result = read()
                }
                result
            }
    }
}
