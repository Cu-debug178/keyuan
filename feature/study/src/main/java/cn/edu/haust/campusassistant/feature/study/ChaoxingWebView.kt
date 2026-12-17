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
import androidx.activity.compose.BackHandler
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
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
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
import androidx.core.content.ContextCompat
import cn.edu.haust.campusassistant.core.capability.CampusMedia
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import cn.edu.haust.campusassistant.core.datastore.ChaoxingDownloadRecord
import cn.edu.haust.campusassistant.core.network.CampusCookieJar
import cn.edu.haust.campusassistant.core.network.CampusDomainGuard
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.IOException
import java.util.concurrent.TimeUnit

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
    val scope = rememberCoroutineScope()
    val latestOnDownloadSaved by rememberUpdatedState(onDownloadSaved)
    val realm = CampusWebSession.Realm.CHAOXING
    val initialUrl = upgradeChaoxingHttp(url) ?: url
    val allowed = CampusWebSession.allowsResource(initialUrl, true, realm)
    var loading by remember(url) { mutableStateOf(allowed) }
    var currentUrl by remember(url) { mutableStateOf(initialUrl) }
    var browser by remember(url) { mutableStateOf<WebView?>(null) }
    var hasHistory by remember(url) { mutableStateOf(false) }
    var notice by remember { mutableStateOf<String?>(null) }
    // 对应原仓 SchoolBrowserPlugin.updateOverlayDownloadUi：下载进度条与完成后「打开」按钮。
    var downloadPercent by remember { mutableStateOf<Float?>(null) }
    var downloadDoneName by remember { mutableStateOf<String?>(null) }
    var downloadDoneUri by remember { mutableStateOf<String?>(null) }
    var downloadDoneMime by remember { mutableStateOf<String?>(null) }

    fun back() {
        val web = browser
        if (web?.canGoBack() == true) web.goBack() else onDismiss()
    }
    // 记录本次会话发出的下载：downloadId → (fileName, subDir)
    val pending = remember { mutableMapOf<Long, Pair<String, String>>() }
    val receiver = remember {
        object : BroadcastReceiver() {
            override fun onReceive(ctx: Context, intent: Intent) {
                if (intent.action != DownloadManager.ACTION_DOWNLOAD_COMPLETE) return
                val id = intent.getLongExtra(DownloadManager.EXTRA_DOWNLOAD_ID, -1L)
                val meta = pending[id] ?: return
                val manager = ctx.getSystemService(DownloadManager::class.java) ?: return
                val query = DownloadManager.Query().setFilterById(id)
                var status = DownloadManager.STATUS_PENDING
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
                if (status != DownloadManager.STATUS_SUCCESSFUL && status != DownloadManager.STATUS_FAILED) return
                pending.remove(id)
                if (status != DownloadManager.STATUS_SUCCESSFUL) {
                    notice = "资料下载失败，请稍后重试"
                    return
                }
                val uri = manager.getUriForDownloadedFile(id)?.toString().orEmpty()
                latestOnDownloadSaved(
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
            ContextCompat.registerReceiver(context, receiver, filter, ContextCompat.RECEIVER_EXPORTED)
        }
        onDispose {
            runCatching { context.unregisterReceiver(receiver) }
        }
    }

    Dialog(
        onDismissRequest = ::back,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        BackHandler(enabled = hasHistory, onBack = ::back)
        Surface(modifier = Modifier.fillMaxSize()) {
            Column(modifier = Modifier.fillMaxSize()) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (hasHistory) TextButton(onClick = ::back) { Text("‹ 返回") }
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
                val progress = downloadPercent
                if (progress != null) {
                    LinearProgressIndicator(
                        progress = { progress.coerceIn(0f, 1f) },
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp),
                    )
                }
                downloadDoneUri?.let { uri ->
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 6.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            "已下载：${downloadDoneName.orEmpty()}",
                            modifier = Modifier.weight(1f),
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Medium,
                        )
                        TextButton(onClick = {
                            val opened = runCatching {
                                val intent = Intent(Intent.ACTION_VIEW).apply {
                                    setDataAndType(Uri.parse(uri), downloadDoneMime.orEmpty().ifBlank { "*/*" })
                                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
                                }
                                context.startActivity(Intent.createChooser(intent, "选择应用打开资料"))
                            }.isSuccess
                            if (!opened) notice = "未找到可打开此类型文件的应用"
                        }) { Text("打开") }
                    }
                }
                if (!allowed) Text("该网页来源不受信任", modifier = Modifier.padding(14.dp))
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
                            val webCookies = CampusWebSession.prepare(web, realm, allowLoginCompatibility = true)
                            settings.javaScriptEnabled = true
                            settings.domStorageEnabled = true
                            settings.useWideViewPort = true
                            settings.loadWithOverviewMode = true
                            settings.builtInZoomControls = true
                            settings.displayZoomControls = false
                            settings.userAgentString = null
                            fun startFile(downloadUrl: String, disposition: String?, mime: String?, ua: String?) {
                                val parsed = downloadUrl.toHttpUrlOrNull()
                                if (parsed == null || !CampusDomainGuard.isAllowedChaoxingDownloadUrl(parsed)) {
                                    notice = "该文件来源不受信任，已取消下载"
                                    return
                                }
                                val filename = URLUtil.guessFileName(downloadUrl, disposition, mime)
                                val folder = sanitizeSubDir(downloadSubDir.orEmpty())
                                val destination = if (folder.isEmpty()) "科小喵" else "科小喵/$folder"
                                val userAgent = ua.orEmpty().ifBlank { settings.userAgentString.orEmpty() }
                                val referer = currentUrl
                                loading = false
                                downloadDoneUri = null
                                downloadDoneName = null
                                downloadDoneMime = null
                                if (CampusWebSession.allowsResource(downloadUrl, true, realm)) {
                                    // 系统下载器无法在每次重定向前重新选择凭据。登录文件沿白名单逐跳读取。
                                    CampusWebSession.exportRealm(webCookies, cookieJar, realm, referer)
                                    scope.launch {
                                        notice = "开始下载：$filename"
                                        try {
                                            val saved = withContext(Dispatchers.IO) {
                                                downloadChaoxingFile(ctx.applicationContext, downloadUrl, filename, folder, mime, userAgent, referer, cookieJar) { done, total ->
                                                    downloadPercent = if (total > 0) done.toFloat() / total else null
                                                    notice = if (total > 0) "正在下载 $filename · ${done * 100 / total}%" else "正在下载 $filename"
                                                }
                                            }
                                            latestOnDownloadSaved(
                                                ChaoxingDownloadRecord(
                                                    id = saved.uri.toString(), fileName = saved.name,
                                                    courseName = folder, size = saved.bytes, uri = saved.uri.toString(),
                                                    mimeType = saved.mime, path = "Download/$destination/${saved.name}",
                                                    savedAt = System.currentTimeMillis(),
                                                ),
                                            )
                                            downloadPercent = null
                                            downloadDoneName = saved.name
                                            downloadDoneUri = saved.uri.toString()
                                            downloadDoneMime = saved.mime
                                            notice = "已保存到 Download/$destination/"
                                        } catch (cancelled: CancellationException) {
                                            throw cancelled
                                        } catch (_: Exception) {
                                            downloadPercent = null
                                            notice = "资料下载失败，请重试或检查存储权限"
                                        }
                                    }
                                    return
                                }
                                // 云盘签名链接由系统管理，使用不携带账号数据的请求。
                                runCatching {
                                    val manager = ctx.getSystemService(DownloadManager::class.java)
                                        ?: error("DownloadManager 不可用")
                                    val request = DownloadManager.Request(Uri.parse(downloadUrl))
                                        .setTitle(filename)
                                        .setMimeType(mime)
                                        .setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED)
                                        .setDestinationInExternalPublicDir(Environment.DIRECTORY_DOWNLOADS, "$destination/$filename")
                                    if (userAgent.isNotBlank()) request.addRequestHeader("User-Agent", userAgent)
                                    pending[manager.enqueue(request)] = filename to folder
                                    notice = "开始下载：$filename"
                                }.onFailure { notice = "无法保存到 Download 目录，请检查存储权限" }
                            }
                            webViewClient = object : WebViewClient() {
                                override fun shouldInterceptRequest(view: WebView, request: WebResourceRequest) =
                                    CampusWebSession.blockedResource(request, realm)

                                override fun shouldOverrideUrlLoading(
                                    view: WebView,
                                    request: WebResourceRequest,
                                ): Boolean {
                                    val target = request.url.toString()
                                    val upgraded = if (request.isForMainFrame) upgradeChaoxingHttp(target) else null
                                    if (upgraded != null) {
                                        currentUrl = upgraded
                                        view.loadUrl(upgraded)
                                        return true
                                    }
                                    if (request.isForMainFrame && request.method == "GET" &&
                                        !CampusWebSession.allowsResource(target, true, realm) &&
                                        target.toHttpUrlOrNull()?.let(CampusDomainGuard::isAllowedChaoxingDownloadUrl) == true
                                    ) {
                                        startFile(target, null, null, null)
                                        return true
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
                                        loading = false
                                    }
                                }

                                override fun onPageFinished(view: WebView, url: String) {
                                    loading = false
                                    hasHistory = view.canGoBack()
                                }
                            }
                            setDownloadListener(
                                DownloadListener { downloadUrl, ua, contentDisposition, mimeType, _ ->
                                    startFile(downloadUrl, contentDisposition, mimeType, ua)
                                },
                            )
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
    val upgraded = CampusDomainGuard.upgradeOfficialHttp(url) ?: return null
    return upgraded.takeIf { CampusWebSession.allowsResource(it, true, CampusWebSession.Realm.CHAOXING) }
}

private val documentDownloads = OkHttpClient.Builder().followRedirects(false).followSslRedirects(false)
    .connectTimeout(12, TimeUnit.SECONDS).readTimeout(30, TimeUnit.SECONDS).build()

private fun downloadChaoxingFile(
    context: Context,
    rawUrl: String,
    name: String,
    folder: String,
    mime: String?,
    userAgent: String,
    referer: String,
    cookies: CampusCookieJar,
    onProgress: (Long, Long) -> Unit = { _, _ -> },
): CampusMedia.Saved {
    var nextUrl = rawUrl.toHttpUrlOrNull() ?: throw IOException("资料地址无效")
    val source = referer.toHttpUrlOrNull()
    repeat(8) {
        if (!CampusDomainGuard.isAllowedChaoxingDownloadUrl(nextUrl)) throw IOException("资料重定向地址不受信任")
        val request = Request.Builder().url(nextUrl).apply {
            if (userAgent.isNotBlank()) header("User-Agent", userAgent)
            if (CampusWebSession.allowsResource(nextUrl.toString(), true, CampusWebSession.Realm.CHAOXING)) {
                cookies.cookieHeaderFor(nextUrl.toString()).takeIf(String::isNotBlank)?.let { header("Cookie", it) }
                if (source?.host == nextUrl.host && source.port == nextUrl.port && source.isHttps) {
                    header("Referer", source.newBuilder().fragment(null).build().toString())
                }
            }
        }.build()
        documentDownloads.newCall(request).execute().use { response ->
            val redirect = response.header("Location")?.takeIf { response.isRedirect }?.let(nextUrl::resolve)
            if (redirect != null) {
                nextUrl = redirect
            } else {
                if (!response.isSuccessful) throw IOException("HTTP ${response.code}")
                val body = response.body ?: throw IOException("资料内容为空")
                val type = body.contentType()?.let { it.type + "/" + it.subtype }
                    ?: mime.orEmpty().ifBlank { "application/octet-stream" }
                if (type == "text/html") throw IOException("资料页面需要重新登录")
                val total = body.contentLength()
                var downloaded = 0L
                var lastEmit = 0L
                val counting = object : java.io.InputStream() {
                    private val innerSource = body.byteStream()
                    override fun read(): Int {
                        val b = innerSource.read()
                        if (b >= 0) { downloaded++; emit() }
                        return b
                    }
                    override fun read(buffer: ByteArray, offset: Int, length: Int): Int {
                        val n = innerSource.read(buffer, offset, length)
                        if (n > 0) { downloaded += n; emit() }
                        return n
                    }
                    override fun close() = innerSource.close()
                    private fun emit() {
                        val now = System.currentTimeMillis()
                        if (now - lastEmit >= 150L) {
                            lastEmit = now
                            runCatching { onProgress(downloaded, if (total > 0) total else -1L) }
                        }
                    }
                }
                return CampusMedia.saveDownload(context, name, folder, type, counting)
            }
        }
    }
    throw IOException("资料重定向次数过多")
}