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
            "cas-haust-edu-cn-s.haust.edu.cn", "jwgl-haust-edu-cn-s.haust.edu.cn",
            "www-haust-edu-cn-s.haust.edu.cn", "portal.haust.edu.cn", "portal-haust-edu-cn-s.haust.edu.cn",
            "i-haust-edu-cn-s.haust.edu.cn", "jwc-haust-edu-cn-s.haust.edu.cn", "idle-classroom.haust.edu.cn",
            "cwpay.haust.edu.cn",
        )),
        CHAOXING("campus-web-chaoxing", listOf(
            "chaoxing.com", "passport2.chaoxing.com", "i.chaoxing.com", "mooc1.chaoxing.com",
            "mooc1-api.chaoxing.com", "mooc2-ans.chaoxing.com", "mobilelearn.chaoxing.com",
            "stat2-ans.chaoxing.com",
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
    ): CookieManager {
        val cookies = if (isolated()) {
            WebViewCompat.setProfile(view, realm.profile)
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
        val pairs = jar.cookieHeaderFor(url).split(';').map(String::trim).filter { '=' in it }
        if (pairs.isEmpty()) {
            loaded()
            return
        }
        var pending = pairs.size
        for (pair in pairs) cookies.setCookie(url, "$pair; Path=/; Secure; HttpOnly") {
            if (--pending == 0) loaded()
        }
    }

    fun blockedResource(request: WebResourceRequest): WebResourceResponse? {
        val url = request.url
        if (url.scheme == "data" || url.scheme == "blob" || url.toString() == "about:blank") return null
        if (url.toString().toHttpUrlOrNull()?.let(CampusDomainGuard::isAllowedUrl) == true) return null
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

    suspend fun clear(vararg realms: Realm) = withContext(Dispatchers.Main.immediate) {
        val default = CookieManager.getInstance()
        for (realm in realms) {
            if (isolated()) {
                ProfileStore.getInstance().getProfile(realm.profile)?.let { profile ->
                    removeAll(profile.cookieManager)
                    profile.webStorage.deleteAllData()
                }
            }
        }
        if (realms.toSet().size == Realm.entries.size) {
            removeAll(default)
            android.webkit.WebStorage.getInstance().deleteAllData()
        } else for (realm in realms) expireLegacyCookies(default, realm)
    }

    private suspend fun removeAll(cookies: CookieManager) = suspendCancellableCoroutine<Unit> { wait ->
        cookies.removeAllCookies {
            cookies.flush()
            if (wait.isActive) wait.resume(Unit)
        }
    }

    // The legacy WebView does not expose cookie metadata. Expire the same names at known official scopes.
    private fun expireLegacyCookies(cookies: CookieManager, realm: Realm) {
        val paths = listOf("/", "/cas", "/eams", "/work", "/mycourse")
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
}
