package cn.edu.haust.campusassistant.feature.study

import android.annotation.SuppressLint
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.serialization.json.*
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import cn.edu.haust.campusassistant.core.datastore.CampusAccount
import cn.edu.haust.campusassistant.core.datastore.CampusLoginMemory
import cn.edu.haust.campusassistant.core.network.CampusCookieJar
import cn.edu.haust.campusassistant.core.network.CampusDomainGuard
import cn.edu.haust.campusassistant.core.network.CampusHttpClient
import cn.edu.haust.campusassistant.core.network.CampusWebSession
import kotlin.coroutines.resume

enum class CampusAuthTarget(val title: String, val startUrl: String) {
    EAMS("教务账号登录", EamsParser.CAS_LOGIN_URL),
    CLASSROOM("空闲教室认证", ClassroomParser.H5_URL),
    CHAOXING("登录学习通", ChaoxingParser.LOGIN_URL),
    DORM_POWER("统一支付平台登录", "https://cas.haust.edu.cn/cas/login?service=https%3A%2F%2Fcwpay.haust.edu.cn%2Fxysf%2FCasLogin.aspx"),
}

private const val CX_SMS_URL = "https://passport2.chaoxing.com/login?loginType=2&newversion=true&fid=&refer=https%3A%2F%2Fi.chaoxing.com"

@SuppressLint("SetJavaScriptEnabled")
@Composable
fun CampusWebAuthDialog(
    target: CampusAuthTarget,
    cookieJar: CampusCookieJar,
    onDismiss: () -> Unit,
    onAuthenticated: (classroomToken: String?) -> Unit,
    memory: CampusLoginMemory? = null,
    silentRecovery: Boolean = false,
) {
    val cx = target == CampusAuthTarget.CHAOXING
    val realm = if (cx) CampusWebSession.Realm.CHAOXING else CampusWebSession.Realm.SCHOOL
    val accountRealm = if (cx) CampusAccount.CHAOXING else CampusAccount.SCHOOL
    val scope = rememberCoroutineScope()
    var username by remember(target) { mutableStateOf("") }
    var password by remember(target) { mutableStateOf("") }
    var savePassword by remember(target) { mutableStateOf(false) }
    var credentials by remember(target) { mutableStateOf<CampusLoginMemory.Credentials?>(null) }
    var mode by remember(target) { mutableStateOf(if (target == CampusAuthTarget.CLASSROOM) AuthMode.OFFICIAL else AuthMode.PASSWORD) }
    var opened by remember(target) { mutableStateOf(target == CampusAuthTarget.CLASSROOM) }
    var view by remember(target) { mutableStateOf<WebView?>(null) }
    var address by remember(target) { mutableStateOf("") }
    var loading by remember(target) { mutableStateOf(false) }
    var revealed by remember(target) { mutableStateOf(!silentRecovery) }
    var finished by remember(target) { mutableStateOf(false) }
    var message by remember(target) { mutableStateOf("") }
    var attempt by remember(target) { mutableIntStateOf(0) }
    val filledHosts = remember(target, attempt) { mutableSetOf<String>() }
    var submitted by remember(target, attempt) { mutableStateOf(false) }
    var qrOpened by remember(target, attempt) { mutableStateOf(false) }

    LaunchedEffect(target, silentRecovery) {
        if (target == CampusAuthTarget.CLASSROOM) return@LaunchedEffect
        if (silentRecovery) {
            credentials = memory?.reserveRecovery(accountRealm)
            if (credentials == null) {
                onDismiss()
                return@LaunchedEffect
            }
            savePassword = true
            opened = true
        } else {
            memory?.load(accountRealm)?.let {
                username = it.account
                password = it.password
                savePassword = true
            }
        }
    }

    fun next(selected: AuthMode) {
        credentials = if (selected == AuthMode.PASSWORD && username.isNotBlank() && password.isNotEmpty()) {
            CampusLoginMemory.Credentials(username.trim(), password)
        } else null
        mode = selected
        loading = true
        message = ""
        address = ""
        attempt += 1
        opened = true
    }

    fun verified(web: WebView, classroomToken: String? = null) {
        if (finished) return
        finished = true
        val cookies = CampusWebSession.cookiesFor(web)
        val urls = buildSet {
            add(web.url.orEmpty())
            realm.hosts.forEach { add("https://$it/") }
            if (!cx) {
                add("https://jwgl-haust-edu-cn-s.haust.edu.cn/eams/")
                add("https://cas-haust-edu-cn-s.haust.edu.cn/cas/")
                add("https://cas.haust.edu.cn/cas/")
                add("https://cwpay.haust.edu.cn/xysf/")
            }
        }
        urls.filter(String::isNotBlank).forEach { url -> cookieJar.importHeader(url, cookies.getCookie(url)) }
        scope.launch {
            try {
                if (target != CampusAuthTarget.CLASSROOM) {
                    memory?.confirmed(accountRealm, credentials.takeIf { submitted }, savePassword)
                }
            } finally {
                password = ""
                credentials = null
                onAuthenticated(classroomToken)
            }
        }
    }

    LaunchedEffect(view, address, revealed, attempt) {
        val web = view ?: return@LaunchedEffect
        if (address.isBlank()) return@LaunchedEffect
        val started = android.os.SystemClock.elapsedRealtime()
        while (isActive && !finished && web.url == address) {
            val source = web.runScript(CampusAuthPolicy.inspectPage)
            val payload = runCatching {
                val decoded = Json.parseToJsonElement(source).jsonPrimitive.content
                Json.parseToJsonElement(decoded).jsonObject
            }.getOrNull()
            fun flag(key: String) = payload?.get(key)?.jsonPrimitive?.booleanOrNull == true
            fun str(key: String) = payload?.get(key)?.jsonPrimitive?.contentOrNull.orEmpty()

            if (target == CampusAuthTarget.CLASSROOM) {
                val url = address.toHttpUrlOrNull()
                if (url?.host == "idle-classroom.haust.edu.cn") {
                    val fromPage = web.runScript("(function(){return localStorage.getItem('X-Id-Token')||localStorage.getItem('userToken')||'';})()")
                    val stored = runCatching { Json.parseToJsonElement(fromPage).jsonPrimitive.contentOrNull }.getOrNull()
                    val token = url.queryParameter("idToken") ?: url.queryParameter("token") ?: stored
                    if (!token.isNullOrBlank() && token.length in 10..4096 && token.none(Char::isWhitespace)) {
                        verified(web, token)
                        return@LaunchedEffect
                    }
                }
            } else if (target == CampusAuthTarget.DORM_POWER && address.toHttpUrlOrNull()?.let {
                    it.host == "cwpay.haust.edu.cn" && it.encodedPath.startsWith("/xysf/") &&
                        !it.encodedPath.contains("login", ignoreCase = true)
                } == true && !flag("password")
            ) {
                verified(web)
                return@LaunchedEffect
            } else if (cx && CampusAuthPolicy.chaoxingHome(address) && !flag("password")) {
                val cookies = CampusWebSession.cookiesFor(web).getCookie(address).orEmpty()
                if (Regex("(?:^|;\\s*)(?:_uid|UID|uf|vc3)=").containsMatchIn(cookies)) {
                    verified(web)
                    return@LaunchedEffect
                }
            } else if (target == CampusAuthTarget.EAMS && CampusAuthPolicy.schoolHome(address) && flag("school") && !flag("password")) {
                verified(web)
                return@LaunchedEffect
            }

            val problem = CampusAuthPolicy.problem(str("message"))
            if (problem != null && CampusAuthPolicy.isChallengeHost(address)) {
                message = problem.userMessage
                if (problem.stopRecovery && silentRecovery) memory?.blockRecovery(accountRealm)
                revealed = true
            } else if (flag("challenge")) {
                message = if (mode == AuthMode.SMS) "请在官方页面获取并输入短信验证码。" else "请在官方页面完成安全验证。"
                if (silentRecovery) memory?.blockRecovery(accountRealm)
                revealed = true
            } else if (mode == AuthMode.QR) {
                when (str("qr")) {
                    "expired" -> message = "二维码已过期，请在官方页面刷新。"
                    "scanned" -> message = "已扫码，请在学习通确认登录。"
                    else -> if (!loading) message = "请用学习通扫描官方二维码。"
                }
            }

            val officialHost = CampusAuthPolicy.passwordHost(address, cx)
            val typed = credentials
            if (officialHost != null && mode == AuthMode.PASSWORD && typed != null && flag("password") &&
                (problem == null || problem == AuthProblem.CAPTCHA) && filledHosts.add(officialHost)
            ) {
                when (web.runScript(CampusAuthPolicy.passwordScript(officialHost, typed.account, typed.password)).trim('"')) {
                    "submitted" -> {
                        submitted = true
                        message = "正在验证账号…"
                    }
                    "verify", "filled" -> {
                        // The provider handles the rest of this submission.
                        submitted = true
                        revealed = true
                    }
                    else -> revealed = true
                }
            } else if (cx && mode == AuthMode.QR && officialHost != null && !qrOpened) {
                qrOpened = web.runScript(CampusAuthPolicy.openQrTab) == "true"
            }

            if (!revealed && android.os.SystemClock.elapsedRealtime() - started > 35_000L) {
                message = "自动登录未完成，请在官方页面继续。"
                revealed = true
            }
            delay(900L)
        }
    }

    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(Modifier.fillMaxSize()) {
            Column(Modifier.fillMaxSize().systemBarsPadding()) {
                Row(Modifier.fillMaxWidth().padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(target.title, Modifier.weight(1f), fontWeight = FontWeight.Bold, fontSize = 18.sp)
                    TextButton(onClick = onDismiss) { Text("取消") }
                }
                if (!opened) {
                    if (silentRecovery) {
                        LinearProgressIndicator(Modifier.fillMaxWidth())
                    } else {
                        Column(Modifier.verticalScroll(rememberScrollState()).padding(20.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            if (cx) Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                listOf(AuthMode.PASSWORD, AuthMode.SMS, AuthMode.QR).forEach { entry ->
                                    FilterChip(mode == entry, { mode = entry }, { Text(entry.label) })
                                }
                            }
                            if (mode == AuthMode.PASSWORD) {
                                OutlinedTextField(username, { username = it }, Modifier.fillMaxWidth(),
                                    label = { Text(if (cx) "手机号 / 账号" else "学号 / 工号") }, singleLine = true)
                                OutlinedTextField(password, { password = it }, Modifier.fillMaxWidth(),
                                    label = { Text("密码") }, visualTransformation = PasswordVisualTransformation(),
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password), singleLine = true)
                                if (memory != null) Row(verticalAlignment = Alignment.CenterVertically) {
                                    Checkbox(savePassword, { savePassword = it })
                                    Text("记住密码 · 仅加密保存在本机")
                                }
                            }
                            Button({ next(mode) }, Modifier.fillMaxWidth(),
                                enabled = mode != AuthMode.PASSWORD || username.isNotBlank() && password.isNotEmpty()) {
                                Text(if (mode == AuthMode.PASSWORD) "登录" else "打开" + mode.label)
                            }
                            OutlinedButton({ next(AuthMode.OFFICIAL) }, Modifier.fillMaxWidth()) { Text(AuthMode.OFFICIAL.label) }
                        }
                    }
                } else {
                    if (message.isNotBlank()) Text(message, Modifier.padding(horizontal = 16.dp, vertical = 8.dp), fontSize = 13.sp)
                    if (loading) LinearProgressIndicator(Modifier.fillMaxWidth())
                    Box(Modifier.weight(1f).fillMaxWidth()) {
                        key(target, attempt) {
                            AndroidView(
                                modifier = Modifier.fillMaxSize().alpha(if (revealed) 1f else 0f),
                                onRelease = { CampusWebSession.release(it, realm) },
                                factory = { context ->
                                    WebView(context).apply {
                                        val cookies = CampusWebSession.prepare(this, realm)
                                        settings.javaScriptEnabled = true
                                        settings.domStorageEnabled = true
                                        settings.useWideViewPort = true
                                        settings.loadWithOverviewMode = true
                                        settings.userAgentString = CampusHttpClient.DESKTOP_UA
                                        webViewClient = object : WebViewClient() {
                                            override fun shouldInterceptRequest(view: WebView, request: WebResourceRequest) =
                                                CampusWebSession.blockedResource(request)

                                            override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean {
                                                val url = request.url.toString()
                                                return url.toHttpUrlOrNull()?.let(CampusDomainGuard::isAllowedUrl) != true ||
                                                    CampusWebSession.realm(url) != realm
                                            }

                                            override fun onPageStarted(view: WebView, url: String, favicon: android.graphics.Bitmap?) {
                                                loading = true
                                            }

                                            override fun onPageFinished(view: WebView, url: String) {
                                                address = url
                                                if (CampusAuthPolicy.passwordHost(url, cx) != null) view.scrollTo(0, 0)
                                                loading = false
                                            }

                                            override fun onReceivedError(view: WebView, request: WebResourceRequest, error: WebResourceError) {
                                                if (request.isForMainFrame) {
                                                    message = AuthProblem.NETWORK.userMessage
                                                    loading = false
                                                    revealed = true
                                                }
                                            }
                                        }
                                        view = this
                                        val url = if (cx && mode == AuthMode.SMS) CX_SMS_URL else target.startUrl
                                        CampusWebSession.seed(cookies, cookieJar, url) { loadUrl(url) }
                                    }
                                },
                            )
                        }
                        if (!revealed) {
                            Column(Modifier.align(Alignment.Center), horizontalAlignment = Alignment.CenterHorizontally) {
                                CircularProgressIndicator()
                                Text("正在恢复校园登录…", Modifier.padding(12.dp))
                                TextButton({ revealed = true }) { Text("查看官方登录") }
                            }
                        }
                        if (revealed && target != CampusAuthTarget.CLASSROOM) {
                            TextButton({
                                opened = false
                                view = null
                                password = ""
                                credentials = null
                            }, Modifier.align(Alignment.TopEnd)) { Text("更换方式") }
                        }
                    }
                }
            }
        }
    }
}

private suspend fun WebView.runScript(script: String): String = suspendCancellableCoroutine { wait ->
    evaluateJavascript(script) { if (wait.isActive) wait.resume(it.orEmpty()) }
}
