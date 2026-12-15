package top.qianze.campus.ui.screen

import android.annotation.SuppressLint
import android.webkit.CookieManager
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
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
import androidx.compose.runtime.DisposableEffect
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
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import top.qianze.campus.core.network.CampusCookieJar
import top.qianze.campus.core.network.CampusDomainGuard
import top.qianze.campus.core.network.CampusHttpClient

/**
 * 通用应用内浏览器（N-06：通知原文 / 附件、校园卡页等校内页面）。
 *
 * 与 [top.qianze.campus.feature.study.ChaoxingWebViewDialog] 的区别：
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
    var loading by remember { mutableStateOf(true) }
    var currentUrl by remember { mutableStateOf(url) }

    DisposableEffect(Unit) {
        onDispose {
            // 关闭时把 WebView 中可能刷新过的 Cookie 回写本机加密存储
            runCatching {
                val cm = CookieManager.getInstance()
                cm.flush()
                val host = currentUrl.toHttpUrlOrNull() ?: return@runCatching
                cookieJar.importHeader(
                    currentUrl,
                    cm.getCookie(host.newBuilder().scheme("https").build().toString()),
                )
            }
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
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
                AndroidView(
                    modifier = Modifier.weight(1f).fillMaxWidth(),
                    factory = { ctx ->
                        WebView(ctx).apply {
                            settings.javaScriptEnabled = true
                            settings.domStorageEnabled = true
                            settings.useWideViewPort = true
                            settings.loadWithOverviewMode = true
                            settings.builtInZoomControls = true
                            settings.displayZoomControls = false
                            settings.userAgentString = CampusHttpClient.DESKTOP_UA
                            CookieManager.getInstance().setAcceptCookie(true)
                            CookieManager.getInstance().setAcceptThirdPartyCookies(this, true)
                            // 注入本机保存的同域 Cookie（复用统一身份认证登录态）
                            runCatching {
                                val cm = CookieManager.getInstance()
                                val pairs = cookieJar.cookieHeaderFor(url)
                                if (pairs.isNotBlank()) {
                                    pairs.split(';').map { it.trim() }.filter { '=' in it }.forEach { pair ->
                                        cm.setCookie(url, pair)
                                    }
                                }
                            }
                            webViewClient = object : WebViewClient() {
                                override fun shouldOverrideUrlLoading(
                                    view: WebView,
                                    request: WebResourceRequest,
                                ): Boolean {
                                    val target = request.url.toString()
                                    val parsed = target.toHttpUrlOrNull() ?: return true
                                    if (!CampusDomainGuard.isAllowedUrl(parsed)) return true
                                    currentUrl = target
                                    return false
                                }

                                override fun onPageFinished(view: WebView, url: String) {
                                    loading = false
                                    currentUrl = url
                                }
                            }
                            loadUrl(url)
                        }
                    },
                )
            }
        }
    }
}
