package cn.edu.haust.campusassistant.ui.screen

import android.annotation.SuppressLint
import cn.edu.haust.campusassistant.core.network.CampusWebSession
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import cn.edu.haust.campusassistant.core.network.CampusCookieJar
import cn.edu.haust.campusassistant.core.network.CampusDomainGuard

/**
 * 通用应用内浏览器（N-06：通知原文 / 附件、校园卡页等校内页面）。
 *
 * 与 [cn.edu.haust.campusassistant.feature.study.ChaoxingWebViewDialog] 的区别：
 * - 本组件是**只读浏览**，不注册下载监听（通知附件下载走系统或复制链接）；
 * - 打开时注入 [CampusCookieJar] 的同域 Cookie，关闭时回写，保证复用统一身份认证登录态；
 * - 白名单之外的域名一律拦截（不静默外跳，避免把 Cookie 带到外站）。
 */
@SuppressLint("SetJavaScriptEnabled")
@Composable
fun CampusInAppWebDialog(
    url: String,
    title: String,
    cookieJar: CampusCookieJar,
    onDismiss: () -> Unit,
) {
    val realm = CampusWebSession.realm(url)
    val initialUrl = CampusDomainGuard.upgradeOfficialHttp(url) ?: url
    val allowed = CampusWebSession.allowsResource(initialUrl, true, realm)
    var loading by remember(url) { mutableStateOf(allowed) }
    var currentUrl by remember(url) { mutableStateOf(initialUrl) }
    var browser by remember(url) { mutableStateOf<WebView?>(null) }
    var hasHistory by remember(url) { mutableStateOf(false) }
    fun back() {
        val web = browser
        if (web?.canGoBack() == true) web.goBack() else onDismiss()
    }

    Dialog(
        onDismissRequest = ::back,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        BackHandler(enabled = hasHistory, onBack = ::back)
        Surface(modifier = Modifier.fillMaxSize()) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .windowInsetsPadding(WindowInsets.statusBars)
                    .windowInsetsPadding(WindowInsets.navigationBars),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (hasHistory) TextButton(onClick = ::back) { Text("‹ 返回") }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            title.ifBlank { "原文" },
                            fontWeight = FontWeight.Bold,
                            fontSize = 15.sp,
                        )
                        Text("内容由校方系统提供 · 应用内浏览", fontSize = 11.sp)
                    }
                    TextButton(onClick = onDismiss) { Text("关闭") }
                }
                if (loading) LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                if (!allowed) Text("该网页来源不受信任", modifier = Modifier.padding(16.dp))
                AndroidView(
                    modifier = Modifier.weight(1f).fillMaxWidth(),
                    onRelease = {
                        runCatching {
                            val cookies = CampusWebSession.cookiesFor(it)
                            CampusWebSession.exportRealm(cookies, cookieJar, realm, currentUrl)
                        }
                        browser = null
                        CampusWebSession.release(it, realm)
                    },
                    factory = { ctx ->
                        WebView(ctx).apply {
                            val web = this
                            browser = web
                            val webCookies = CampusWebSession.prepare(this, realm, allowLoginCompatibility = true)
                            settings.javaScriptEnabled = true
                            settings.domStorageEnabled = true
                            settings.useWideViewPort = true
                            settings.loadWithOverviewMode = true
                            settings.builtInZoomControls = true
                            settings.displayZoomControls = false
                            settings.userAgentString = null
                            webViewClient = object : WebViewClient() {
                                override fun shouldInterceptRequest(view: WebView, request: WebResourceRequest) =
                                    CampusWebSession.blockedResource(request, realm)

                                override fun shouldOverrideUrlLoading(
                                    view: WebView,
                                    request: WebResourceRequest,
                                ): Boolean {
                                    val target = request.url.toString()
                                    if (request.isForMainFrame) {
                                        val upgraded = CampusDomainGuard.upgradeOfficialHttp(target)
                                        if (upgraded != null && CampusWebSession.allowsResource(upgraded, true, realm)) {
                                            view.loadUrl(upgraded)
                                            return true
                                        }
                                    }
                                    return !CampusWebSession.allowsResource(target, request.isForMainFrame, realm)
                                }

                                override fun doUpdateVisitedHistory(view: WebView, url: String, isReload: Boolean) {
                                    if (CampusWebSession.allowsResource(url, true, realm)) currentUrl = url
                                    hasHistory = view.canGoBack()
                                }

                                override fun onPageStarted(view: WebView, url: String, favicon: android.graphics.Bitmap?) {
                                    loading = true
                                }

                                override fun onPageFinished(view: WebView, url: String) {
                                    loading = false
                                    hasHistory = view.canGoBack()
                                }
                            }
                            if (allowed) CampusWebSession.seedRealm(webCookies, cookieJar, realm, initialUrl) {
                                if (browser === web) loadUrl(initialUrl)
                            }
                        }
                    },
                )
            }
        }
    }
}
