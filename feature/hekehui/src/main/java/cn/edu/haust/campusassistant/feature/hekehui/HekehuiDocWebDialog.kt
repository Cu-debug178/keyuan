package cn.edu.haust.campusassistant.feature.hekehui

import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import cn.edu.haust.campusassistant.core.capability.CampusMedia
import cn.edu.haust.campusassistant.core.design.component.CCGlassIconButton
import cn.edu.haust.campusassistant.core.design.icon.CCIcons
import cn.edu.haust.campusassistant.core.design.theme.LocalHaptics
import cn.edu.haust.campusassistant.core.design.theme.LocalIsDark
import cn.edu.haust.campusassistant.core.design.token.CCColor
import cn.edu.haust.campusassistant.core.design.token.CCDarkColor
import cn.edu.haust.campusassistant.core.design.token.CCThemeColor
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.ByteArrayInputStream
import java.io.IOException
import java.util.concurrent.TimeUnit

/**
 * 河科汇文档「应用内打开」—— 对应参考端 `SchoolBrowserPlugin.open({ url, title, downloadSubDir: '河科汇' })`。
 *
 * 与 [cn.edu.haust.campusassistant.ui.screen.CampusInAppWebDialog] 的区别：
 * - 只允许 `https://files.luoyangcampus.cn/`（[HekehuiPure.isAllowedDocumentUrl]）；
 * - 不注入任何校园 Cookie（文档在对象存储上，不需要凭据）；
 * - WebView 下载走 [CampusMedia.saveDownload] 存到 `Download/科小喵/河科汇`。
 */
@Composable
fun HekehuiDocWebDialog(
    url: String,
    title: String,
    onDismiss: () -> Unit,
    onToast: (String) -> Unit = {},
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val client = remember {
        OkHttpClient.Builder()
            .connectTimeout(20, TimeUnit.SECONDS)
            .readTimeout(30, TimeUnit.SECONDS)
            .followRedirects(false)
            .followSslRedirects(false)
            .build()
    }
    var loading by remember { mutableStateOf(true) }
    var downloading by remember { mutableStateOf(false) }

    fun download(target: String, suggestedName: String?, mime: String?) {
        if (downloading) return
        if (!HekehuiPure.isAllowedDocumentUrl(target)) {
            onToast("不支持的文档来源地址")
            return
        }
        downloading = true
        scope.launch {
            val name = (suggestedName ?: target.substringAfterLast('/').substringBefore('?'))
                .replace(Regex("[\\\\/:*?\"<>|]"), "_")
                .take(80)
                .ifBlank { "河科汇资料" }
            val ok = runCatching {
                withContext(Dispatchers.IO) {
                    client.newCall(Request.Builder().url(target).get().build()).execute().use { res ->
                        if (!res.isSuccessful) throw IllegalStateException("HTTP ${res.code}")
                        val body = res.body ?: throw IllegalStateException("空响应")
                        val finalName = if (name.contains('.')) name else "$name.pdf"
                        CampusMedia.saveDownload(
                            context,
                            finalName,
                            "河科汇",
                            mime ?: "application/pdf",
                            body.byteStream(),
                        )
                    }
                }
            }.isSuccess
            downloading = false
            onToast(if (ok) "已保存到 Download/科小喵/河科汇" else "下载失败，请稍后重试")
        }
    }

    val dark = LocalIsDark.current
    val haptics = LocalHaptics.current
    val ink = if (dark) CCDarkColor.Ink else CCColor.Ink
    val grey = if (dark) CCDarkColor.Grey else CCColor.Grey

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Surface(
            modifier = Modifier.fillMaxSize(),
            color = if (dark) CCDarkColor.Page else CCColor.Page,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .windowInsetsPadding(WindowInsets.statusBars)
                    .windowInsetsPadding(WindowInsets.navigationBars),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            title.ifBlank { "河科汇资料" },
                            fontWeight = FontWeight.Bold,
                            fontSize = 15.sp,
                            color = ink,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text("河科汇 · 应用内浏览", fontSize = 11.sp, color = grey)
                    }
                    Spacer(Modifier.width(10.dp))
                    CCGlassIconButton(
                        icon = CCIcons.Close,
                        contentDescription = "关闭",
                        onClick = {
                            haptics.light()
                            onDismiss()
                        },
                    )
                }
                if (loading) LinearProgressIndicator(modifier = Modifier.fillMaxWidth(), color = CCThemeColor.iris)
                AndroidView(
                    modifier = Modifier.weight(1f).fillMaxWidth(),
                    factory = { ctx ->
                        WebView(ctx).apply {
                            settings.allowFileAccess = false
                            settings.allowContentAccess = false
                            settings.useWideViewPort = true
                            settings.loadWithOverviewMode = true
                            settings.builtInZoomControls = true
                            settings.displayZoomControls = false
                            webViewClient = object : WebViewClient() {
                                override fun shouldOverrideUrlLoading(
                                    view: WebView,
                                    request: WebResourceRequest,
                                ): Boolean = !HekehuiPure.isAllowedDocumentUrl(request.url.toString())

                                override fun shouldInterceptRequest(
                                    view: WebView,
                                    request: WebResourceRequest,
                                ): WebResourceResponse = interceptDocumentRequest(client, request)

                                override fun onPageFinished(view: WebView, loadedUrl: String) {
                                    loading = false
                                }
                            }
                            setDownloadListener { downloadUrl, _, contentDisposition, mimetype, _ ->
                                val suggested = Regex("filename=\"?([^\";]+)\"?")
                                    .find(contentDisposition.orEmpty())
                                    ?.groupValues
                                    ?.getOrNull(1)
                                download(downloadUrl, suggested, mimetype)
                            }
                            if (HekehuiPure.isAllowedDocumentUrl(url)) loadUrl(url) else loading = false
                        }
                    },
                    onRelease = { it.destroy() },
                )
            }
        }
    }
}

private fun interceptDocumentRequest(client: OkHttpClient, request: WebResourceRequest): WebResourceResponse {
    val url = request.url.toString()
    val method = request.method
    if (!HekehuiPure.isAllowedDocumentUrl(url) || (method != "GET" && method != "HEAD")) {
        return emptyDocumentResponse(403, "Forbidden")
    }
    return try {
        // 接管允许域的读取，让 WebView 的重定向也受同一 HTTPS 白名单约束。
        val upstream = client.newCall(
            Request.Builder().url(url).method(method, null).apply {
                request.requestHeaders.entries.firstOrNull { it.key.equals("Range", ignoreCase = true) }
                    ?.let { header("Range", it.value) }
            }.build(),
        ).execute()
        val body = upstream.body
        if (upstream.isRedirect) {
            upstream.close()
            emptyDocumentResponse(403, "Forbidden")
        } else if (body == null || !upstream.isSuccessful) {
            val code = upstream.code.takeIf { it in 400..599 } ?: 502
            upstream.close()
            emptyDocumentResponse(code, "Document unavailable")
        } else {
            val contentType = body.contentType()
            val mime = contentType?.let { it.type + "/" + it.subtype } ?: "application/octet-stream"
            val headers = listOf("Content-Disposition", "Content-Length", "Content-Range", "Accept-Ranges")
                .mapNotNull { key -> upstream.header(key)?.let { key to it } }.toMap()
            // WebView 消费完响应体后关闭该流。
            WebResourceResponse(
                mime,
                contentType?.charset()?.name(),
                upstream.code,
                upstream.message.ifBlank { "OK" },
                headers,
                body.byteStream(),
            )
        }
    } catch (_: IOException) {
        emptyDocumentResponse(502, "Document unavailable")
    } catch (_: IllegalArgumentException) {
        emptyDocumentResponse(403, "Forbidden")
    }
}

private fun emptyDocumentResponse(status: Int, reason: String) =
    WebResourceResponse("text/plain", "UTF-8", status, reason, emptyMap(), ByteArrayInputStream(byteArrayOf()))
