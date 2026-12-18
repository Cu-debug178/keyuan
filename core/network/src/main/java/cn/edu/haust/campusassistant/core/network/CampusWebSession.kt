package cn.edu.haust.campusassistant.core.network

import android.webkit.CookieManager
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebView
import androidx.webkit.ProfileStore
import androidx.webkit.WebSettingsCompat
import androidx.webkit.WebViewCompat
import androidx.webkit.WebViewFeature
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import java.io.ByteArrayInputStream
import kotlin.coroutines.resume

/** The native CookieJar is the durable session. Each WebView uses a separate temporary cookie store. */
object CampusWebSession {
    enum class Realm(val profile: String, val hosts: List<String>) {
        SCHOOL("campus-web-school", listOf(
            "haust.edu.cn", "vpn.haust.edu.cn", "webvpn.haust.edu.cn", "cas.haust.edu.cn",
            "cas-haust-edu-cn-s.haust.edu.cn", "jwgl.haust.edu.cn", "jwgl-haust-edu-cn-s.haust.edu.cn",
            "www-haust-edu-cn-s.haust.edu.cn", "portal.haust.edu.cn", "portal-haust-edu-cn-s.haust.edu.cn",
            "i-haust-edu-cn-s.haust.edu.cn", "jwc-haust-edu-cn-s.haust.edu.cn", "idle-classroom.haust.edu.cn",
            "cwpay.haust.edu.cn",
        )),
        CHAOXING("campus-web-chaoxing", listOf(
            "chaoxing.com", "passport2.chaoxing.com", "passport2-api.chaoxing.com",
            "i.chaoxing.com", "mooc1.chaoxing.com", "mooc2-ans.chaoxing.com",
            "mooc1-api.chaoxing.com", "notice.chaoxing.com", "mobilelearn.chaoxing.com",
            "stat2-ans.chaoxing.com", "im.chaoxing.com",
        )),
    }

    fun realm(url: String): Realm = if (url.toHttpUrlOrNull()?.host.orEmpty().let {
        it == "haust.edu.cn" || it.endsWith(".haust.edu.cn")
    }) Realm.SCHOOL else Realm.CHAOXING

    private fun isolated() = WebViewFeature.isFeatureSupported(WebViewFeature.MULTI_PROFILE)

    fun prepare(
        view: WebView,
        realm: Realm,
        allowLoginCompatibility: Boolean = false,
        isolatedProfile: String = realm.profile,
    ): CookieManager {
        val cookies = if (isolated()) {
            WebViewCompat.setProfile(view, isolatedProfile)
            WebViewCompat.getProfile(view).cookieManager
        } else CookieManager.getInstance()
        val settings = view.settings
        if (WebViewFeature.isFeatureSupported(WebViewFeature.ALGORITHMIC_DARKENING)) {
            WebSettingsCompat.setAlgorithmicDarkeningAllowed(settings, false)
        }
        settings.allowFileAccess = false
        settings.allowContentAccess = false
        settings.mixedContentMode = if (allowLoginCompatibility) {
            android.webkit.WebSettings.MIXED_CONTENT_ALWAYS_ALLOW
        } else {
            android.webkit.WebSettings.MIXED_CONTENT_NEVER_ALLOW
        }
        settings.cacheMode = android.webkit.WebSettings.LOAD_NO_CACHE
        cookies.setAcceptCookie(true)
        cookies.setAcceptThirdPartyCookies(view, allowLoginCompatibility)
        return cookies
    }

    fun cookiesFor(view: WebView): CookieManager =
        if (isolated()) WebViewCompat.getProfile(view).cookieManager else CookieManager.getInstance()

    fun seed(cookies: CookieManager, jar: CampusCookieJar, url: String, loaded: () -> Unit) {
        val realm = realm(url)
        seedRealm(cookies, jar, realm, url, loaded)
    }

    fun seedRealm(
        cookies: CookieManager,
        jar: CampusCookieJar,
        realm: Realm,
        fallbackUrl: String,
        loaded: () -> Unit,
    ) {
        if (!allowsResource(fallbackUrl, isMainFrame = true, realm = realm)) {
            loaded()
            return
        }
        val cookieItems = jar.cookiesForRealm(realm.hosts)
        if (cookieItems.isEmpty()) {
            val pairs = jar.cookieHeaderFor(fallbackUrl).split(';').map(String::trim).filter { '=' in it }
            if (pairs.isEmpty()) {
                loaded()
                return
            }
            var pending = pairs.size
            for (pair in pairs) cookies.setCookie(fallbackUrl, "$pair; Path=/; Secure") {
                if (--pending == 0) {
                    cookies.flush()
                    loaded()
                }
            }
            return
        }
        var pending = cookieItems.size
        for (c in cookieItems) {
            val cleanDomain = c.domain.trimStart('.')
            val targetUrl = "https://$cleanDomain/"
            val attr = buildString {
                append(c.name).append('=').append(c.value)
                if (!c.hostOnly) append("; Domain=").append(cleanDomain)
                append("; Path=").append(c.path.ifBlank { "/" })
                if (c.secure) append("; Secure")
                if (c.httpOnly) append("; HttpOnly")
            }
            cookies.setCookie(targetUrl, attr) {
                if (--pending == 0) {
                    cookies.flush()
                    loaded()
                }
            }
        }
    }

    fun exportRealm(
        cookies: CookieManager,
        jar: CampusCookieJar,
        realm: Realm,
        currentUrl: String = "",
    ) {
        cookies.flush()
        val urls = buildList {
            if (realm == Realm.SCHOOL) {
                add("https://haust.edu.cn/")
                add("https://vpn.haust.edu.cn/portal/")
                add("https://webvpn.haust.edu.cn/portal/")
                add("https://jwgl-haust-edu-cn-s.haust.edu.cn/eams/")
                add("https://jwgl.haust.edu.cn/eams/")
                add("https://cas-haust-edu-cn-s.haust.edu.cn/cas/")
                add("https://cas.haust.edu.cn/cas/")
                add("https://cwpay.haust.edu.cn/xysf/")
            } else {
                add("https://chaoxing.com/")
                add("https://mooc1-api.chaoxing.com/work/")
                add("https://mooc1.chaoxing.com/mycourse/")
                add("https://mooc2-ans.chaoxing.com/mooc2-ans/")
            }
            if (allowsResource(currentUrl, isMainFrame = true, realm = realm)) add(currentUrl)
            realm.hosts.forEach { add("https://$it/") }
        }.distinct()
        for (target in urls) {
            jar.importHeader(target, cookies.getCookie(target))
        }
    }

    fun allowsResource(url: String, isMainFrame: Boolean, realm: Realm? = null): Boolean {
        if (!isMainFrame && (url.startsWith("data:") || url.startsWith("blob:") || url == "about:blank")) return true
        val parsed = url.toHttpUrlOrNull() ?: return false
        if (!parsed.isHttps || parsed.username.isNotEmpty() || parsed.password.isNotEmpty()) return false
        if (parsed.host == "qianze.top" || parsed.host.endsWith(".qianze.top")) return false
        val official = CampusDomainGuard.isAllowedUrl(parsed)
        if (official && realm != null && this.realm(url) != realm) return false
        // 附属 CDN 只提供 HTTPS 子资源，登录与取正文仍受当前会话域约束。
        return official || !isMainFrame
    }

    fun blockedResource(request: WebResourceRequest, realm: Realm? = null): WebResourceResponse? {
        if (allowsResource(request.url.toString(), request.isForMainFrame, realm)) return null
        return WebResourceResponse("text/plain", "UTF-8", 403, "Blocked", emptyMap(), ByteArrayInputStream(byteArrayOf()))
    }

    fun release(view: WebView, realm: Realm) {
        view.stopLoading()
        view.clearCache(true)
        if (isolated()) {
            val profile = WebViewCompat.getProfile(view)
            profile.cookieManager.removeAllCookies(null)
            profile.webStorage.deleteAllData()
        } else {
            expireLegacyCookies(CookieManager.getInstance(), realm)
        }
        view.destroy()
    }

    /**
     * 原仓 SchoolBrowserPlugin.clearWebCache：清理 WebView 磁盘缓存与残留更新包，不触碰 Cookie/登录凭据。
     * Android 无全局静态 clearCache，需在主线程临时创建 WebView 触发磁盘缓存清理后销毁。
     */
    suspend fun clearWebCache(context: android.content.Context): Boolean = withContext(Dispatchers.Main.immediate) {
        runCatching {
            val temp = WebView(context.applicationContext)
            temp.clearCache(true)
            temp.destroy()
            true
        }.getOrDefault(false)
    }

    suspend fun clear(vararg realms: Realm) = withContext(Dispatchers.Main.immediate) {
        val default = CookieManager.getInstance()
        for (realm in realms) {
            if (isolated()) {
                for (name in listOf(
                    realm.profile,
                    realm.profile + "-background",
                    realm.profile + "-signin",
                    realm.profile + "-verify-login",
                )) {
                    ProfileStore.getInstance().getProfile(name)?.let { profile ->
                        removeAll(profile.cookieManager)
                        profile.webStorage.deleteAllData()
                    }
                }
            }
        }
        if (realms.toSet().size == Realm.entries.size) {
            removeAll(default)
            android.webkit.WebStorage.getInstance().deleteAllData()
        } else for (realm in realms) expireLegacyCookies(default, realm)
    }

    suspend fun clearCookies(cookies: CookieManager, realm: Realm) {
        if (isolated()) removeAll(cookies) else expireLegacyCookies(cookies, realm)
    }
    private suspend fun removeAll(cookies: CookieManager) = suspendCancellableCoroutine<Unit> { wait ->
        cookies.removeAllCookies {
            cookies.flush()
            if (wait.isActive) wait.resume(Unit)
        }
    }

    // The legacy WebView does not expose cookie metadata. Expire the same names at known official scopes.
    private fun expireLegacyCookies(cookies: CookieManager, realm: Realm) {
        val paths = listOf("/", "/cas", "/eams", "/portal", "/work", "/mycourse")
        for (host in realm.hosts) for (cookiePath in paths) {
            val root = "https://$host"
            val names = cookies.getCookie(root + cookiePath).orEmpty().split(';')
                .map { it.substringBefore('=').trim() }
                .filter { it.isNotEmpty() }
            for (name in names) {
                val expiry = "$name=; Max-Age=0; Secure; Path=$cookiePath"
                cookies.setCookie(root, expiry)
                val domain = when {
                    host.endsWith(".haust.edu.cn") -> "haust.edu.cn"
                    host.endsWith(".chaoxing.com") -> "chaoxing.com"
                    else -> host
                }
                cookies.setCookie(root, "$expiry; Domain=$domain")
            }
        }
        cookies.flush()
    }

    fun cookieNamesSummary(header: String?): String = CampusAuthDiag.cookieNamesSummary(header)
}
