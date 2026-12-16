package cn.edu.haust.campusassistant

import android.content.Context
import android.os.Handler
import android.os.Looper
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import cn.edu.haust.campusassistant.core.network.CampusCookieJar
import cn.edu.haust.campusassistant.core.network.CampusDomainGuard
import cn.edu.haust.campusassistant.core.network.CampusHttpClient
import cn.edu.haust.campusassistant.core.network.CampusWebSession
import cn.edu.haust.campusassistant.feature.notices.NoticeBody
import cn.edu.haust.campusassistant.feature.notices.NoticeParser
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import kotlin.coroutines.resume

/**
 * 纯前端渲染通知页面（如 i 科大 portal）的隐藏 WebView 正文抓取器，
 * 对齐参考端 `api.ts:2093-2097`（只允许校内白名单域、加载完成后序列化 DOM 交给 [NoticeParser] 核对解析）。
 */
internal suspend fun loadNoticeBodyWithWebView(
    context: Context,
    cookieJar: CampusCookieJar,
    url: String,
    expectedTitle: String,
): NoticeBody? {
    val parsed = url.toHttpUrlOrNull() ?: return null
    if (!CampusDomainGuard.isAllowedUrl(parsed) || CampusWebSession.realm(url) != CampusWebSession.Realm.SCHOOL) {
        return null
    }
    val snapshot = withTimeoutOrNull(10_000L) {
        withContext(Dispatchers.Main.immediate) {
            suspendCancellableCoroutine<Pair<String, String>?> { cont ->
                val handler = Handler(Looper.getMainLooper())
                var settled = false
                var webView: WebView? = null
                var delayedExtract: Runnable? = null

                fun finish(result: Pair<String, String>?) {
                    if (settled) return
                    settled = true
                    delayedExtract?.let { handler.removeCallbacks(it) }
                    val wv = webView
                    webView = null
                    runCatching {
                        wv?.stopLoading()
                        wv?.destroy()
                    }
                    if (cont.isActive) cont.resume(result)
                }

                cont.invokeOnCancellation {
                    handler.post { finish(null) }
                }

                runCatching {
                    val wv = WebView(context.applicationContext)
                    webView = wv
                    val cookies = CampusWebSession.prepare(wv, CampusWebSession.Realm.SCHOOL)
                    wv.settings.javaScriptEnabled = true
                    wv.settings.domStorageEnabled = true
                    wv.settings.userAgentString = CampusHttpClient.DESKTOP_UA
                    wv.webViewClient = object : WebViewClient() {
                        override fun shouldInterceptRequest(view: WebView, request: WebResourceRequest) =
                            CampusWebSession.blockedResource(request)

                        override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean {
                            val target = request.url.toString()
                            val targetUrl = target.toHttpUrlOrNull() ?: return true
                            return !CampusDomainGuard.isAllowedUrl(targetUrl) ||
                                CampusWebSession.realm(target) != CampusWebSession.Realm.SCHOOL
                        }

                        override fun onPageFinished(view: WebView, loadedUrl: String) {
                            delayedExtract?.let { handler.removeCallbacks(it) }
                            val task = Runnable {
                                if (settled) return@Runnable
                                val currentUrl = view.url ?: loadedUrl
                                view.evaluateJavascript(
                                    "(function(){return document.documentElement?document.documentElement.outerHTML:'';})()",
                                ) { raw ->
                                    val html = decodeJsString(raw)
                                    finish(if (html.isBlank()) null else currentUrl to html)
                                }
                            }
                            delayedExtract = task
                            handler.postDelayed(task, 700L)
                        }

                        override fun onReceivedError(
                            view: WebView,
                            request: WebResourceRequest,
                            error: WebResourceError,
                        ) {
                            if (request.isForMainFrame) finish(null)
                        }
                    }
                    CampusWebSession.seed(cookies, cookieJar, url) {
                        if (!settled) wv.loadUrl(url)
                    }
                }.onFailure {
                    finish(null)
                }
            }
        }
    } ?: return null

    return withContext(Dispatchers.Default) {
        NoticeParser.parseNoticeBodyHtml(
            html = snapshot.second,
            url = snapshot.first,
            expectedTitle = expectedTitle,
        )
    }
}

private fun decodeJsString(raw: String?): String {
    if (raw.isNullOrBlank() || raw == "null") return ""
    return runCatching {
        org.json.JSONTokener(raw).nextValue() as? String ?: ""
    }.getOrDefault("")
}
