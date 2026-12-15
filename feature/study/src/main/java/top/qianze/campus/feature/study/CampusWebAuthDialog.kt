package top.qianze.campus.feature.study

import android.annotation.SuppressLint
import android.webkit.CookieManager
import top.qianze.campus.core.network.CampusWebSession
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

enum class CampusAuthTarget(
    val title: String,
    val startUrl: String,
    val hint: String,
) {
    EAMS(
        title = "统一身份认证（教务与校内通知）",
        startUrl = EamsParser.CAS_LOGIN_URL,
        hint = "登录成功后将自动同步会话 Cookie 至本机加密存储，不会上传任何凭据。",
    ),
    CLASSROOM(
        title = "空闲教室认证",
        startUrl = ClassroomParser.H5_URL,
        hint = "完成统一身份认证后自动获取 X-Id-Token。",
    ),
    CHAOXING(
        title = "超星学习通登录",
        startUrl = ChaoxingParser.LOGIN_URL,
        hint = "支持验证码或扫码登录，登录成功后自动回写本机 Cookie 并同步待办。",
    ),
}

/**
 * 最小化隔离 WebView 登录辅助器（按设计蓝图 §1 仅处理 CAS / 学习通验证码与扫码风险）。
 *
 * 严格白名单拦截非校内/学习通域名；登录完成后立即把 Cookie 同步进 [CampusCookieJar] 并关闭，
 * 后续所有课表/考试/通知/空闲教室/学习通抓取全部由 Kotlin 原生 OkHttp + Jsoup 执行。
 */
@SuppressLint("SetJavaScriptEnabled")
@Composable
fun CampusWebAuthDialog(
    target: CampusAuthTarget,
    cookieJar: CampusCookieJar,
    onDismiss: () -> Unit,
    onAuthenticated: (classroomToken: String?) -> Unit,
) {
    var loading by remember { mutableStateOf(true) }
    var completed by remember { mutableStateOf(false) }
    var webSession by remember { mutableStateOf<CookieManager?>(null) }

    fun syncCookiesFor(urls: List<String>) {
        val cm = webSession ?: return
        urls.forEach { u ->
            cookieJar.importHeader(u, cm.getCookie(u))
        }
    }

    fun finishSuccess(classroomToken: String? = null) {
        if (completed) return
        completed = true
        when (target) {
            CampusAuthTarget.EAMS -> syncCookiesFor(
                listOf(
                    "https://jwgl-haust-edu-cn-s.haust.edu.cn/eams/",
                    "https://i-haust-edu-cn-s.haust.edu.cn/",
                    "https://jwc-haust-edu-cn-s.haust.edu.cn/",
                    "https://cas-haust-edu-cn-s.haust.edu.cn/cas/",
                ),
            )
            CampusAuthTarget.CLASSROOM -> syncCookiesFor(
                listOf(
                    "https://idle-classroom.haust.edu.cn/",
                    "https://cas.haust.edu.cn/cas/",
                ),
            )
            CampusAuthTarget.CHAOXING -> syncCookiesFor(
                listOf(
                    "https://mooc1-api.chaoxing.com/",
                    "https://mooc1.chaoxing.com/",
                    "https://i.chaoxing.com/",
                    "https://passport2.chaoxing.com/",
                ),
            )
        }
        onAuthenticated(classroomToken)
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Surface(modifier = Modifier.fillMaxSize()) {
            Column(modifier = Modifier.fillMaxSize()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(target.title, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                        Text(target.hint, fontSize = 11.5.sp)
                    }
                    TextButton(onClick = { finishSuccess(null) }) { Text("已完成") }
                    TextButton(onClick = onDismiss) { Text("取消") }
                }
                if (loading) {
                    LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                }
                val realm = if (target == CampusAuthTarget.CHAOXING) CampusWebSession.Realm.CHAOXING else CampusWebSession.Realm.SCHOOL
                AndroidView(
                    modifier = Modifier.weight(1f).fillMaxWidth(),
                    onRelease = { CampusWebSession.release(it, realm) },
                    factory = { context ->
                        WebView(context).apply {
                            webSession = CampusWebSession.prepare(this, realm)
                            settings.javaScriptEnabled = true
                            settings.domStorageEnabled = true
                            settings.userAgentString = CampusHttpClient.DESKTOP_UA
                            webViewClient = object : WebViewClient() {
                                override fun shouldInterceptRequest(view: WebView, request: WebResourceRequest) =
                                    CampusWebSession.blockedResource(request)

                                override fun shouldOverrideUrlLoading(
                                    view: WebView,
                                    request: WebResourceRequest,
                                ): Boolean {
                                    val url = request.url.toString().toHttpUrlOrNull() ?: return true
                                    return !CampusDomainGuard.isAllowedUrl(url)
                                }

                                override fun onPageFinished(view: WebView, url: String) {
                                    loading = false
                                    if (completed) return
                                    when (target) {
                                        CampusAuthTarget.EAMS -> {
                                            if (url.contains("jwgl-haust-edu-cn-s.haust.edu.cn/eams/") && !EamsParser.isLoginUrl(url)) {
                                                finishSuccess(null)
                                            }
                                        }
                                        CampusAuthTarget.CHAOXING -> {
                                            val parsed = url.toHttpUrlOrNull()
                                            if (parsed != null &&
                                                parsed.host.endsWith(".chaoxing.com") &&
                                                !ChaoxingParser.isLoginUrl(url)
                                            ) {
                                                finishSuccess(null)
                                            }
                                        }
                                        CampusAuthTarget.CLASSROOM -> {
                                            val parsed = url.toHttpUrlOrNull()
                                            if (parsed != null && parsed.host == "idle-classroom.haust.edu.cn") {
                                                val qToken = parsed.queryParameter("token")
                                                    ?: parsed.queryParameter("idToken")
                                                if (!qToken.isNullOrBlank()) {
                                                    finishSuccess(qToken)
                                                } else {
                                                    view.evaluateJavascript(
                                                        "(function(){return localStorage.getItem('X-Id-Token')||localStorage.getItem('userToken')||'';})()",
                                                    ) { raw ->
                                                        val tok = raw?.trim()?.trim('"').orEmpty()
                                                        if (tok.isNotBlank() && tok != "null") {
                                                            finishSuccess(tok)
                                                        }
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                            loadUrl(target.startUrl)
                        }
                    },
                )
            }
        }
    }
}
