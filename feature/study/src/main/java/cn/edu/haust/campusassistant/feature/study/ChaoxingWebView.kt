package cn.edu.haust.campusassistant.feature.study

import android.annotation.SuppressLint
import android.app.DownloadManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.net.Uri
import android.os.Environment
import cn.edu.haust.campusassistant.core.network.CampusWebSession
import android.webkit.DownloadListener
import android.webkit.URLUtil
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import cn.edu.haust.campusassistant.core.datastore.ChaoxingDownloadRecord
import cn.edu.haust.campusassistant.core.network.CampusCookieJar
import cn.edu.haust.campusassistant.core.network.CampusDomainGuard
import cn.edu.haust.campusassistant.core.network.CampusHttpClient

/**
 * D3：应用内学习通 WebView（对应参考端 `browser.open({url,title,downloadSubDir})`
 * 与原生 `SchoolBrowserPlugin` 的 overlay 浏览器）。
 *
 * 与 [CampusWebAuthDialog] 的差别：
 * - 它是**任务页浏览器**，不是登录辅助器：白名单内任意学习通页面都可浏览、滚动、缩放；
 * - 下载走系统 [DownloadManager]，落到 `Download/科小喵/<课程名>/`（`app.css:1311` 的提示口径）；
 * - 打开前把 [CampusCookieJar] 的 Cookie 注入 WebView，关闭时把新 Cookie 回写，
 *   保证「复用学习通登录态」而不是再登一次；
 * - `examSafeMode` 由调用方拦截（参考端 `openChaoxingItem` 在安全模式下直接 toast 返回）。
 */
@SuppressLint("SetJavaScriptEnabled")
@Composable
fun ChaoxingWebViewDialog(
    url: String,
    title: String,
    downloadSubDir: String?,
    cookieJar: CampusCookieJar,
    onDismiss: () -> Unit,
    onDownloadSaved: (ChaoxingDownloadRecord) -> Unit,
) {
    val context = LocalContext.current
    var loading by remember { mutableStateOf(true) }
    var currentUrl by remember { mutableStateOf(url) }
    var notice by remember { mutableStateOf<String?>(null) }

    // 记录本次会话发出的下载：downloadId → (fileName, subDir)
    val pending = remember { mutableMapOf<Long, Pair<String, String>>() }
    val receiver = remember {
        object : BroadcastReceiver() {
            override fun onReceive(ctx: Context, intent: Intent) {
                if (intent.action != DownloadManager.ACTION_DOWNLOAD_COMPLETE) return
                val id = intent.getLongExtra(DownloadManager.EXTRA_DOWNLOAD_ID, -1L)
                val meta = pending.remove(id) ?: return
                val manager = ctx.getSystemService(DownloadManager::class.java) ?: return
                val query = DownloadManager.Query().setFilterById(id)
                var status = DownloadManager.STATUS_SUCCESSFUL
                var fileName = meta.first
                var size = 0L
                var mime = ""
                runCatching {
                    manager.query(query)?.use { c ->
                        if (c.moveToFirst()) {
                            status = c.getInt(c.getColumnIndexOrThrow(DownloadManager.COLUMN_STATUS))
                            fileName = c.getString(c.getColumnIndexOrThrow(DownloadManager.COLUMN_TITLE))
                                ?: meta.first
                            size = c.getLong(c.getColumnIndexOrThrow(DownloadManager.COLUMN_TOTAL_SIZE_BYTES))
                            mime = c.getString(c.getColumnIndexOrThrow(DownloadManager.COLUMN_MEDIA_TYPE)).orEmpty()
                        }
                    }
                }
                if (status != DownloadManager.STATUS_SUCCESSFUL) {
                    notice = "资料下载失败，请稍后重试"
                    return
                }
                val uri = manager.getUriForDownloadedFile(id)?.toString().orEmpty()
                onDownloadSaved(
                    ChaoxingDownloadRecord(
                        id = "$uri:${System.currentTimeMillis()}",
                        fileName = fileName,
                        courseName = meta.second,
                        size = size,
                        uri = uri.ifBlank { "download://$id" },
                        mimeType = mime,
                        path = "Download/科小喵/${meta.second}/$fileName",
                        savedAt = System.currentTimeMillis(),
                    ),
                )
                notice = "已保存到 Download/科小喵/${meta.second}/"
            }
        }
    }

    DisposableEffect(Unit) {
        val filter = IntentFilter(DownloadManager.ACTION_DOWNLOAD_COMPLETE)
        runCatching {
            @Suppress("UnspecifiedRegisterReceiverFlag")
            context.registerReceiver(receiver, filter)
        }
        onDispose {
            runCatching { context.unregisterReceiver(receiver) }
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Surface(modifier = Modifier.fillMaxSize()) {
            Column(modifier = Modifier.fillMaxSize()) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            title.ifBlank { "学习通" },
                            fontWeight = FontWeight.Bold,
                            fontSize = 15.sp,
                            maxLines = 1,
                        )
                        Text(
                            "内容由学习通提供 · 下载自动保存到 Download/科小喵/",
                            fontSize = 11.sp,
                        )
                    }
                    TextButton(onClick = onDismiss) { Text("关闭") }
                }
                if (loading) LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                notice?.let {
                    Text(
                        it,
                        fontSize = 12.sp,
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 6.dp),
                    )
                }
                val realm = CampusWebSession.Realm.CHAOXING
                AndroidView(
                    modifier = Modifier.weight(1f).fillMaxWidth(),
                    onRelease = {
                        runCatching {
                            val cookies = CampusWebSession.cookiesFor(it)
                            cookieJar.importHeader(currentUrl, cookies.getCookie(currentUrl))
                        }
                        CampusWebSession.release(it, realm)
                    },
                    factory = { ctx ->
                        WebView(ctx).apply {
                            val webCookies = CampusWebSession.prepare(this, realm)
                            settings.javaScriptEnabled = true
                            settings.domStorageEnabled = true
                            settings.useWideViewPort = true
                            settings.loadWithOverviewMode = true
                            settings.builtInZoomControls = true
                            settings.displayZoomControls = false
                            settings.userAgentString = CampusHttpClient.DESKTOP_UA
                            webViewClient = object : WebViewClient() {
                                override fun shouldInterceptRequest(view: WebView, request: WebResourceRequest) =
                                    CampusWebSession.blockedResource(request)

                                override fun shouldOverrideUrlLoading(
                                    view: WebView,
                                    request: WebResourceRequest,
                                ): Boolean {
                                    val target = request.url.toString()
                                    val upgraded = upgradeChaoxingHttp(target)
                                    if (upgraded != null) {
                                        currentUrl = upgraded
                                        view.loadUrl(upgraded)
                                        return true
                                    }
                                    val parsed = target.toHttpUrlOrNull() ?: return true
                                    // 白名单之外的域名不外跳，也不在页内打开
                                    if (!CampusDomainGuard.isAllowedUrl(parsed)) return true
                                    currentUrl = target
                                    return false
                                }

                                override fun onReceivedError(
                                    view: WebView,
                                    request: WebResourceRequest,
                                    error: android.webkit.WebResourceError,
                                ) {
                                    if (request.isForMainFrame) {
                                        val upgraded = upgradeChaoxingHttp(request.url.toString())
                                        if (upgraded != null) {
                                            currentUrl = upgraded
                                            view.loadUrl(upgraded)
                                            return
                                        }
                                    }
                                }

                                override fun onPageFinished(view: WebView, url: String) {
                                    loading = false
                                    currentUrl = url
                                }
                            }
                            setDownloadListener(
                                DownloadListener { downloadUrl, _, contentDisposition, mimeType, _ ->
                                    val parsed = downloadUrl.toHttpUrlOrNull()
                                    if (parsed == null || !CampusDomainGuard.isAllowedUrl(parsed)) {
                                        notice = "该文件来源不受信任，已取消下载"
                                        return@DownloadListener
                                    }
                                    val fileName = URLUtil.guessFileName(downloadUrl, contentDisposition, mimeType)
                                    val subDir = sanitizeSubDir(downloadSubDir.orEmpty())
                                    val relative = if (subDir.isBlank()) {
                                        "科小喵/$fileName"
                                    } else {
                                        "科小喵/$subDir/$fileName"
                                    }
                                    runCatching {
                                        val manager = ctx.getSystemService(DownloadManager::class.java)
                                            ?: error("DownloadManager 不可用")
                                        val request = DownloadManager.Request(Uri.parse(downloadUrl))
                                            .setTitle(fileName)
                                            .setMimeType(mimeType)
                                            .setNotificationVisibility(
                                                DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED,
                                            )
                                            .setDestinationInExternalPublicDir(Environment.DIRECTORY_DOWNLOADS, relative)
                                        val id = manager.enqueue(request)
                                        pending[id] = fileName to subDir
                                        notice = "开始下载：$fileName"
                                    }.onFailure {
                                        notice = "无法保存到 Download 目录，请检查存储权限"
                                    }
                                },
                            )
                            CampusWebSession.seed(webCookies, cookieJar, url) {
                                if (parent != null) loadUrl(url) else post { if (parent != null) loadUrl(url) }
                            }
                        }
                    },
                )
            }
        }
    }
}

/** 课程名 → 安全的目录片段（去掉路径分隔符与非法字符，非法时退回空串）。 */
internal fun sanitizeSubDir(raw: String): String = raw
    .trim()
    .replace(Regex("[\\\\/:*?\"<>|]"), "")
    .replace(Regex("\\.{2,}"), "")
    .take(48)
    .trim()

/**
 * 超星登录后常 302 跳转明文 `http://i.chaoxing.com/base`，自动升级为 HTTPS，
 * 避免 Android 9+ `ERR_CLEARTEXT_NOT_PERMITTED`（对齐参考端 `SchoolBrowserPlugin.java:187-197`）。
 */
internal fun upgradeChaoxingHttp(url: String): String? {
    if (!url.startsWith("http://", ignoreCase = true)) return null
    val parsed = url.toHttpUrlOrNull() ?: return null
    val host = parsed.host.lowercase()
    return if (host == "chaoxing.com" || host.endsWith(".chaoxing.com")) {
        "https://" + url.substring(7)
    } else {
        null
    }
}
