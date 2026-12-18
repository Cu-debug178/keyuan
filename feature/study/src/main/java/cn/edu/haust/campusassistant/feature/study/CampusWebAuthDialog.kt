package cn.edu.haust.campusassistant.feature.study

import android.annotation.SuppressLint
import android.content.Intent
import android.graphics.BitmapFactory
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathMeasure
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.json.*
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import cn.edu.haust.campusassistant.core.capability.CampusMedia
import cn.edu.haust.campusassistant.core.datastore.CampusAccount
import cn.edu.haust.campusassistant.core.datastore.CampusLoginMemory
import cn.edu.haust.campusassistant.core.design.component.CCCard
import cn.edu.haust.campusassistant.core.design.component.CCGlassButton
import cn.edu.haust.campusassistant.core.design.component.CCGlassIconButton
import cn.edu.haust.campusassistant.core.design.component.CCGlassSize
import cn.edu.haust.campusassistant.core.design.component.CCGlassVariant
import cn.edu.haust.campusassistant.core.design.component.CCSegmentSize
import cn.edu.haust.campusassistant.core.design.component.CCSegmented
import cn.edu.haust.campusassistant.core.design.component.CCSwitch
import cn.edu.haust.campusassistant.core.design.icon.CCIcons
import cn.edu.haust.campusassistant.core.design.theme.LocalHaptics
import cn.edu.haust.campusassistant.core.design.theme.LocalIsDark
import cn.edu.haust.campusassistant.core.design.theme.LocalModalBlur
import cn.edu.haust.campusassistant.core.design.theme.LocalReducedMotion
import cn.edu.haust.campusassistant.core.design.token.CCColor
import cn.edu.haust.campusassistant.core.design.token.CCDarkColor
import cn.edu.haust.campusassistant.core.design.token.CCMotion
import cn.edu.haust.campusassistant.core.design.token.CCRadius
import cn.edu.haust.campusassistant.core.design.token.CCThemeColor
import cn.edu.haust.campusassistant.core.network.EamsNavigation
import cn.edu.haust.campusassistant.core.network.CampusAuthDiag
import cn.edu.haust.campusassistant.core.network.CampusCookieJar
import cn.edu.haust.campusassistant.core.network.CampusHiddenBrowser
import cn.edu.haust.campusassistant.core.network.CampusHttpClient
import cn.edu.haust.campusassistant.core.network.SchoolHomeInfo
import cn.edu.haust.campusassistant.core.network.SchoolSessionVerifyException
import cn.edu.haust.campusassistant.core.network.SchoolVerifyFailure
import cn.edu.haust.campusassistant.core.network.CampusWebSession
import kotlin.coroutines.resume
import kotlin.math.hypot

enum class CampusAuthTarget(val title: String, val startUrl: String) {
    EAMS("教务账号登录", EamsParser.CAS_LOGIN_URL),
    CLASSROOM("空闲教室认证", ClassroomParser.H5_URL),
    CHAOXING("登录学习通", ChaoxingParser.LOGIN_URL),
    DORM_POWER("统一支付平台登录", "https://cas.haust.edu.cn/cas/login?service=https%3A%2F%2Fcwpay.haust.edu.cn%2Fxysf%2FCasLogin.aspx"),
}

private const val CX_SMS_URL = "https://passport2.chaoxing.com/login?loginType=2&newversion=true&fid=&refer=https%3A%2F%2Fi.chaoxing.com"

private sealed interface AuthMorphState {
    data class Loading(val message: String) : AuthMorphState
    data class Success(val message: String, val leaving: Boolean = false) : AuthMorphState
    data class Error(val message: String, val leaving: Boolean = false) : AuthMorphState
}

@SuppressLint("SetJavaScriptEnabled")
@Composable
fun CampusWebAuthDialog(
    target: CampusAuthTarget,
    cookieJar: CampusCookieJar,
    onDismiss: () -> Unit,
    onAuthenticated: (classroomToken: String?) -> Unit,
    memory: CampusLoginMemory? = null,
    readSchoolAccount: (suspend () -> String?)? = null,
    onSchoolSessionReady: (suspend (CampusCookieJar, SchoolHomeInfo) -> Unit)? = null,
    initialChaoxingAccount: String = "",
    onRememberChaoxingAccount: (String) -> Unit = {},
) {
    val cx = target == CampusAuthTarget.CHAOXING
    val realm = if (cx) CampusWebSession.Realm.CHAOXING else CampusWebSession.Realm.SCHOOL
    val accountRealm = if (cx) CampusAccount.CHAOXING else CampusAccount.SCHOOL
    val scope = rememberCoroutineScope()
    val dark = LocalIsDark.current
    val haptics = LocalHaptics.current
    val ground = if (dark) CCDarkColor.Ground else CCColor.Ground
    val ink = if (dark) CCDarkColor.Ink else CCColor.Ink
    val context = LocalContext.current
    val grey = if (dark) CCDarkColor.Grey else CCColor.Grey
    val hairline = if (dark) CCDarkColor.Hairline else CCColor.Hairline

    var username by remember(target) { mutableStateOf(if (cx) initialChaoxingAccount else "") }
    var password by remember(target) { mutableStateOf("") }
    var savePassword by remember(target) { mutableStateOf(false) }
    var smsPhone by remember(target) { mutableStateOf(if (cx) initialChaoxingAccount else "") }
    var smsCode by remember(target) { mutableStateOf("") }
    var attempt by remember(target) { mutableIntStateOf(0) }
    var smsSent by remember(target, attempt) { mutableStateOf(false) }
    var smsCooldownSec by remember(target, attempt) { mutableIntStateOf(0) }
    var smsSendRequested by remember(target, attempt) { mutableStateOf(false) }
    var smsSendAttempts by remember(target, attempt) { mutableIntStateOf(0) }
    var lastSmsSendAt by remember(target, attempt) { mutableLongStateOf(0L) }
    var smsSubmitting by remember(target, attempt) { mutableStateOf(false) }
    var captchaImageBytes by remember(target, attempt) { mutableStateOf<ByteArray?>(null) }
    var captchaInput by remember(target, attempt) { mutableStateOf("") }
    var captchaDismissedToOfficial by remember(target, attempt) { mutableStateOf(false) }
    var qrImageBytes by remember(target, attempt) { mutableStateOf<ByteArray?>(null) }
    var qrStatus by remember(target, attempt) { mutableStateOf("waiting") }
    var qrSaving by remember(target, attempt) { mutableStateOf(false) }
    var qrNotice by remember(target, attempt) { mutableStateOf("") }
    var credentials by remember(target) { mutableStateOf<CampusLoginMemory.Credentials?>(null) }
    var mode by remember(target) { mutableStateOf(if (target == CampusAuthTarget.CLASSROOM) AuthMode.OFFICIAL else AuthMode.PASSWORD) }
    var opened by remember(target) { mutableStateOf(target == CampusAuthTarget.CLASSROOM) }
    var view by remember(target) { mutableStateOf<WebView?>(null) }
    var address by remember(target) { mutableStateOf("") }
    var loading by remember(target) { mutableStateOf(false) }
    var revealed by remember(target) { mutableStateOf(true) }
    var finished by remember(target) { mutableStateOf(false) }
    var message by remember(target) { mutableStateOf("") }
    val filledHosts = remember(target, attempt) { mutableSetOf<String>() }
    val clickedLandingUrls = remember(target, attempt) { mutableSetOf<String>() }
    var submitted by remember(target, attempt) { mutableStateOf(false) }
    var qrOpened by remember(target, attempt) { mutableStateOf(false) }
    var morphState by remember(target) { mutableStateOf<AuthMorphState?>(null) }

    LaunchedEffect(smsCooldownSec) {
        if (smsCooldownSec <= 0) return@LaunchedEffect
        delay(1_000L)
        smsCooldownSec = (smsCooldownSec - 1).coerceAtLeast(0)
    }

    LaunchedEffect(target) {
        if (target == CampusAuthTarget.CLASSROOM) return@LaunchedEffect
        val saved = memory?.load(accountRealm)
        if (saved != null) {
            username = saved.account
            if (cx) smsPhone = saved.account
            password = saved.password
            savePassword = true
        } else if (cx && initialChaoxingAccount.isNotBlank()) {
            if (username.isBlank()) username = initialChaoxingAccount
            if (smsPhone.isBlank()) smsPhone = initialChaoxingAccount
        }
    }

    var qrPendingLaunch by remember { mutableStateOf<Boolean?>(null) }
    // NativeLogin.tsx:157-179：保存二维码并可选打开学习通（缺 App 时提示从相册扫码）。
    fun qrDoSave(launch: Boolean) {
        val bytes = qrImageBytes ?: return
        if (qrSaving || qrStatus == "expired" || qrStatus == "confirmed") return
        qrSaving = true
        qrNotice = ""
        scope.launch {
            val saved = withContext(Dispatchers.IO) {
                runCatching {
                    CampusMedia.savePicture(
                        context,
                        "学习通登录二维码-${System.currentTimeMillis()}.png",
                        "image/png",
                        java.io.ByteArrayInputStream(bytes),
                    )
                }.isSuccess
            }
            qrSaving = false
            if (!saved) {
                qrNotice = "无法保存二维码，请检查相册写入权限"
                return@launch
            }
            if (!launch) {
                qrNotice = "二维码已保存到相册"
            } else {
                val launched = context.packageManager.getLaunchIntentForPackage("com.chaoxing.mobile")?.let { intent ->
                    runCatching { context.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)); true }.getOrDefault(false)
                } ?: false
                if (!launched) qrNotice = "二维码已保存，请在学习通相册中扫码"
            }
        }
    }
    val qrPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        val launch = qrPendingLaunch
        qrPendingLaunch = null
        if (!granted) qrNotice = "无法保存二维码，请授予相册写入权限"
        else if (launch != null) qrDoSave(launch)
    }
    fun qrSave(launch: Boolean) {
        if (qrSaving || qrImageBytes == null || qrStatus == "expired" || qrStatus == "confirmed") return
        if (CampusMedia.needsWritePermission(context)) {
            qrPendingLaunch = launch
            qrPermission.launch(CampusMedia.LEGACY_STORAGE_PERMISSION)
        } else qrDoSave(launch)
    }

    fun next(selected: AuthMode) {
        credentials = if (selected == AuthMode.PASSWORD && username.isNotBlank() && password.isNotEmpty()) {
            CampusLoginMemory.Credentials(username.trim(), password)
        } else null
        mode = selected
        if (cx && selected in setOf(AuthMode.PASSWORD, AuthMode.SMS)) {
            val account = if (selected == AuthMode.SMS) smsPhone.trim() else username.trim()
            if (account.isNotEmpty()) onRememberChaoxingAccount(account)
        }
        finished = false
        loading = true
        message = ""
        address = ""
        smsCode = ""
        smsSent = false
        smsCooldownSec = 0
        smsSendRequested = false
        smsSendAttempts = 0
        lastSmsSendAt = 0L
        smsSubmitting = false
        captchaImageBytes = null
        captchaInput = ""
        captchaDismissedToOfficial = false
        qrImageBytes = null
        qrStatus = "waiting"
        qrSaving = false
        qrNotice = ""
        attempt += 1
        opened = true
        if (selected == AuthMode.PASSWORD && credentials != null || selected == AuthMode.SMS || selected == AuthMode.QR) {
            revealed = false
        } else if (selected == AuthMode.OFFICIAL) {
            revealed = true
        }
    }

    fun verified(web: WebView, classroomToken: String? = null) {
        if (finished) return
        finished = true
        if (target == CampusAuthTarget.EAMS) {
            message = "正在校验教务会话…"
            loading = true
        }
        val currentUrl = web.url.orEmpty()
        val cookies = CampusWebSession.cookiesFor(web)
        scope.launch {
            try {
                if (target == CampusAuthTarget.EAMS && onSchoolSessionReady != null) {
                    val reported = withTimeoutOrNull(1_500L) {
                        val raw = web.runScript(CampusAuthPolicy.INFO_JS)
                        val decoded = runCatching { Json.parseToJsonElement(raw).jsonPrimitive.contentOrNull }.getOrNull()
                        CampusHiddenBrowser.decodeSchoolHomeInfo(decoded.orEmpty())
                    } ?: SchoolHomeInfo()
                    check(web.url == currentUrl && CampusAuthPolicy.schoolHome(currentUrl)) { "教务页面已跳转" }
                    val submittedAccount = credentials?.account?.takeIf { submitted }.orEmpty()
                    check(reported.account.isBlank() || submittedAccount.isBlank() || reported.account == submittedAccount) {
                        "教务账号与本次登录不一致"
                    }
                    val account = reported.account.ifBlank { submittedAccount }
                    val freshCookies = CampusCookieJar()
                    CampusWebSession.exportRealm(cookies, freshCookies, realm, currentUrl)
                    CampusAuthDiag.record(
                        stage = "dialog_verified",
                        url = currentUrl,
                        cookieNames = freshCookies.cookiesForRealm(realm.hosts).map { it.name },
                        outcome = "handover",
                    )
                    onSchoolSessionReady(freshCookies, reported.copy(account = account))
                } else if (cx) {
                    val candidate = CampusCookieJar()
                    CampusWebSession.exportRealm(cookies, candidate, realm, currentUrl)
                    check(verifyChaoxingSignIn(CampusHttpClient(candidate))) { "学习通会话校验失败" }
                    check(web.url == currentUrl) { "学习通页面已跳转" }
                    for (host in realm.hosts) cookieJar.clearHostSuffix(host)
                    cookieJar.mergeRealmFrom(candidate, realm.hosts)
                } else {
                    CampusWebSession.exportRealm(cookies, cookieJar, realm, currentUrl)
                }
                if (cx && (mode != AuthMode.PASSWORD || !submitted)) {
                    val keep = mode == AuthMode.SMS && memory?.load(accountRealm)?.account == smsPhone.trim()
                    if (!keep) memory?.erase(accountRealm)
                    memory?.confirmed(accountRealm, null, false)
                } else if (target != CampusAuthTarget.CLASSROOM) {
                    memory?.confirmed(accountRealm, credentials.takeIf { submitted }, savePassword)
                }
                if (!revealed || submitted) {
                    morphState = AuthMorphState.Success("登录成功")
                    delay(460L)
                    morphState = AuthMorphState.Success("登录成功", leaving = true)
                    delay(220L)
                }
                onAuthenticated(classroomToken)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (err: Exception) {
                if (cx) CampusWebSession.clearCookies(cookies, realm)
                finished = false
                val failure = (err as? SchoolSessionVerifyException)?.failure
                CampusAuthDiag.record(
                    stage = "dialog_verify_error",
                    url = currentUrl,
                    outcome = "fail",
                    reason = failure?.name ?: err.javaClass.simpleName,
                )
                message = if (cx) "学习通会话校验失败，请重试。" else when (failure) {
                    SchoolVerifyFailure.EXPIRED -> "尚未完成教务系统认证，请在下方官方页面继续完成认证。"
                    SchoolVerifyFailure.LANDING_STUCK -> "停留在教务登录引导页，请点击页面上的「登录」继续。"
                    SchoolVerifyFailure.TIMEOUT -> "教务系统响应较慢（校验超时），请稍候重试。"
                    SchoolVerifyFailure.NETWORK -> "教务网络连接异常，请检查校园网或 VPN 后重试。"
                    else -> "登录会话未建立，请点击「更换方式」后重试，或继续使用官方页面登录。"
                }
                revealed = true
            } finally {
                loading = false
                password = ""
                credentials = null
            }
        }
    }

    LaunchedEffect(view, attempt) {
        val web = view ?: return@LaunchedEffect
        val started = android.os.SystemClock.elapsedRealtime()
        while (isActive && !finished) {
            val pageUrl = web.url.orEmpty()
            if (!CampusWebSession.allowsResource(pageUrl, true, realm)) {
                delay(250L)
                continue
            }
            val source = withTimeoutOrNull(2_000L) { web.runScript(CampusAuthPolicy.inspectPage) }.orEmpty()
            if (web.url != pageUrl) {
                delay(250L)
                continue
            }
            val payload = runCatching {
                val decoded = Json.parseToJsonElement(source).jsonPrimitive.content
                Json.parseToJsonElement(decoded).jsonObject
            }.getOrNull()
            fun flag(key: String) = payload?.get(key)?.jsonPrimitive?.booleanOrNull == true
            fun str(key: String) = payload?.get(key)?.jsonPrimitive?.contentOrNull.orEmpty()

            if (target == CampusAuthTarget.CLASSROOM) {
                val url = pageUrl.toHttpUrlOrNull()
                if (url?.host == "idle-classroom.haust.edu.cn") {
                    val fromPage = web.runScript("(function(){return localStorage.getItem('X-Id-Token')||localStorage.getItem('userToken')||'';})()")
                    val stored = runCatching { Json.parseToJsonElement(fromPage).jsonPrimitive.contentOrNull }.getOrNull()
                    val token = url.queryParameter("idToken") ?: url.queryParameter("token") ?: stored
                    if (!token.isNullOrBlank() && token.length in 10..4096 && token.none(Char::isWhitespace)) {
                        verified(web, token)
                        return@LaunchedEffect
                    }
                }
            } else if (target == CampusAuthTarget.DORM_POWER && pageUrl.toHttpUrlOrNull()?.let {
                    it.host == "cwpay.haust.edu.cn" && it.encodedPath.startsWith("/xysf/") &&
                        !it.encodedPath.contains("login", ignoreCase = true)
                } == true && !flag("password")
            ) {
                verified(web)
                return@LaunchedEffect
            } else if (cx && CampusAuthPolicy.chaoxingHome(pageUrl) && !flag("password")) {
                val cookies = CampusWebSession.cookiesFor(web).getCookie(pageUrl).orEmpty()
                if (Regex("(?:^|;\\s*)(?:_uid|UID|uf|vc3)=").containsMatchIn(cookies)) {
                    verified(web)
                    return@LaunchedEffect
                }
            } else if (target == CampusAuthTarget.EAMS && !flag("password") &&
                (CampusAuthPolicy.isEamsLanding(pageUrl) || EamsNavigation.isVpnShortcut(pageUrl))) {
                val shortcut = EamsNavigation.isVpnShortcut(pageUrl)
                val script = if (shortcut) EamsNavigation.openShortcutScript
                    else CampusAuthPolicy.landingClickScript
                if (pageUrl !in clickedLandingUrls &&
                    withTimeoutOrNull(2_000L) { web.runScript(script) }?.trim('"') == "clicked"
                ) {
                    clickedLandingUrls.add(pageUrl)
                }
            } else if (target == CampusAuthTarget.EAMS && CampusAuthPolicy.schoolSignedIn(pageUrl, flag("password"), flag("school"))) {
                verified(web)
                return@LaunchedEffect
            }

            val problem = CampusAuthPolicy.problem(str("message"))
            val slideChallenge = flag("slide")
            val capBytes = str("captchaImage").takeIf { it.isNotBlank() }?.let(CampusAuthPolicy::decodeDataUrlBytes)
            val qrBytes = str("qrImage").takeIf { it.isNotBlank() }?.let(CampusAuthPolicy::decodeDataUrlBytes)
            if (qrBytes != null) qrImageBytes = qrBytes
            if (problem != null && CampusAuthPolicy.isChallengeHost(pageUrl)) {
                message = problem.userMessage
                smsSubmitting = false
                revealed = true
            } else if (flag("challenge") && !slideChallenge && capBytes != null && !captchaDismissedToOfficial) {
                captchaImageBytes = capBytes
                smsSubmitting = false
                message = "请输入图形验证码"
            } else if (flag("challenge")) {
                message = if (mode == AuthMode.SMS) "请在官方页面完成安全验证。" else "请在官方页面完成安全验证。"
                smsSubmitting = false
                revealed = true
            } else if (target == CampusAuthTarget.EAMS && mode == AuthMode.OFFICIAL && CampusAuthPolicy.isSecondCasGate(pageUrl)) {
                if (message.isBlank() || message.startsWith("已通过校园网")) {
                    message = "已通过校园网认证（第 1/2 步），请继续完成教务统一认证（第 2/2 步）"
                }
            } else if (mode == AuthMode.QR) {
                val qrState = str("qr").ifBlank { "waiting" }
                qrStatus = qrState
                when (qrState) {
                    "expired" -> message = "二维码已过期，请刷新二维码"
                    "scanned" -> message = "已扫码，请在学习通确认"
                    else -> if (!loading) message = if (qrImageBytes != null) "等待扫码" else "请用学习通扫描官方二维码。"
                }
            } else if (cx && mode == AuthMode.SMS && !revealed && !smsSent && !loading && smsPhone.trim().isNotEmpty()) {
                val nowElapsed = android.os.SystemClock.elapsedRealtime()
                // 原仓 chaoxing-auth.ts:157-174：未收到页面「已发送」确认时最多补发 3 次，
                // 间隔 >=2600ms；确认后进入 60 秒验证码输入态。
                val canAttempt = smsSendAttempts < 3 && (lastSmsSendAt == 0L || nowElapsed - lastSmsSendAt >= 2_600L)
                if (canAttempt) {
                    val smsRes = web.runScript(CampusAuthPolicy.requestSmsCodeScript(smsPhone.trim())).trim('"')
                    smsSendAttempts += 1
                    lastSmsSendAt = nowElapsed
                    if (smsRes == "sent") {
                        smsSent = true
                        smsCooldownSec = 60
                        message = "短信验证码已发送，请查收并输入。"
                    }
                }
                if (!smsSent && android.os.SystemClock.elapsedRealtime() - started > 8_000L) {
                    revealed = true
                    message = "请在官方页面获取并输入短信验证码。"
                }
            }

            val officialHost = CampusAuthPolicy.passwordHost(pageUrl, cx)
            val typed = credentials
            if (officialHost != null && mode == AuthMode.PASSWORD && typed != null && flag("password") &&
                (problem == null || problem == AuthProblem.CAPTCHA) && officialHost !in filledHosts
            ) {
                val result = withTimeoutOrNull(2_000L) {
                    web.runScript(CampusAuthPolicy.passwordScript(officialHost, typed.account, typed.password))
                }?.trim('"')
                if (result in setOf("submitted", "verify", "filled")) filledHosts.add(officialHost)
                when (result) {
                    "submitted" -> {
                        submitted = true
                        message = "正在校验教务会话…"
                        if (target == CampusAuthTarget.EAMS) delay(1_100L)
                    }
                    "verify", "filled" -> {
                        submitted = true
                        if (capBytes != null && !slideChallenge) {
                            captchaImageBytes = capBytes
                            message = "请输入图形验证码"
                        } else {
                            revealed = true
                        }
                    }
                    "wrong-page", "missing", null -> Unit
                    else -> revealed = true
                }
            } else if (cx && mode == AuthMode.QR && officialHost != null && !qrOpened) {
                qrOpened = web.runScript(CampusAuthPolicy.openQrTab) == "true"
            }

            val holdingNativeStep = !revealed && (
                (mode == AuthMode.SMS && smsSent && !smsSubmitting) ||
                    (captchaImageBytes != null && !captchaDismissedToOfficial) ||
                    (mode == AuthMode.QR && qrImageBytes != null)
                )
            if (!revealed && !holdingNativeStep && android.os.SystemClock.elapsedRealtime() - started > 35_000L) {
                message = "自动登录未完成，请在官方页面继续。"
                revealed = true
            }
            delay(900L)
        }
    }

    val showingNativeChallenge = opened && !revealed && (
        (mode == AuthMode.SMS && smsSent && !smsSubmitting) ||
            (captchaImageBytes != null && !captchaDismissedToOfficial) ||
            (mode == AuthMode.QR && qrImageBytes != null)
        )
    val activeMorph: AuthMorphState? = when {
        morphState != null -> morphState
        showingNativeChallenge -> null
        opened && !revealed -> AuthMorphState.Loading(
            when {
                smsSubmitting -> "正在验证短信验证码…"
                mode == AuthMode.SMS && !smsSent -> "正在发送短信验证码…"
                mode == AuthMode.QR -> "正在获取学习通登录二维码…"
                submitted -> "正在验证账号…"
                else -> "正在恢复校园登录…"
            },
        )
        else -> null
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false),
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(ground),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .systemBarsPadding(),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Text(
                        text = target.title,
                        modifier = Modifier.weight(1f),
                        fontWeight = FontWeight.Bold,
                        fontSize = 18.sp,
                        color = ink,
                    )
                    CCGlassIconButton(
                        icon = CCIcons.Close,
                        contentDescription = "取消登录",
                        onClick = onDismiss,
                        modifier = Modifier.size(38.dp),
                    )
                }
                Box(Modifier.fillMaxWidth().height(1.dp).background(hairline))

                if (!opened) {
                    run {
                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .verticalScroll(rememberScrollState())
                                .padding(horizontal = 16.dp, vertical = 18.dp),
                            verticalArrangement = Arrangement.spacedBy(14.dp),
                        ) {
                            CCCard(modifier = Modifier.fillMaxWidth()) {
                                Column(
                                    modifier = Modifier.padding(18.dp),
                                    verticalArrangement = Arrangement.spacedBy(14.dp),
                                ) {
                                    if (cx) {
                                        CCSegmented(
                                            options = listOf(
                                                AuthMode.PASSWORD to AuthMode.PASSWORD.label,
                                                AuthMode.SMS to AuthMode.SMS.label,
                                                AuthMode.QR to AuthMode.QR.label,
                                            ),
                                            selected = mode,
                                            onSelect = {
                                                haptics.light()
                                                mode = it
                                            },
                                            size = CCSegmentSize.Sm,
                                            modifier = Modifier.fillMaxWidth(),
                                        )
                                    }
                                    if (mode == AuthMode.PASSWORD) {
                                        AuthInputField(
                                            value = username,
                                            onValueChange = { username = it },
                                            label = if (cx) "手机号 / 账号" else "学号 / 工号",
                                            placeholder = if (cx) "输入学习通绑定手机号或账号" else "输入河科大学号或工号",
                                            keyboardType = KeyboardType.Text,
                                            isPassword = false,
                                        )
                                        AuthInputField(
                                            value = password,
                                            onValueChange = { password = it },
                                            label = "密码",
                                            placeholder = "输入登录密码",
                                            keyboardType = KeyboardType.Password,
                                            isPassword = true,
                                        )
                                        if (memory != null) {
                                            Box(Modifier.fillMaxWidth().height(1.dp).background(hairline))
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.SpaceBetween,
                                            ) {
                                                Text(
                                                    text = "记住密码 · 仅加密保存在本机",
                                                    fontSize = 13.5.sp,
                                                    color = ink,
                                                    modifier = Modifier.weight(1f).padding(end = 12.dp),
                                                )
                                                CCSwitch(
                                                    checked = savePassword,
                                                    onChange = { savePassword = it },
                                                    label = "记住密码 · 仅加密保存在本机",
                                                )
                                            }
                                        }
                                    } else if (mode == AuthMode.SMS) {
                                        AuthInputField(
                                            value = smsPhone,
                                            onValueChange = { smsPhone = it },
                                            label = "手机号",
                                            placeholder = "输入学习通绑定手机号",
                                            keyboardType = KeyboardType.Phone,
                                            isPassword = false,
                                        )
                                        Text(
                                            text = "点击下方按钮向该手机号发送登录短信验证码；如遇图形验证将展示在本窗口内。",
                                            fontSize = 12.5.sp,
                                            color = grey,
                                            lineHeight = 18.sp,
                                        )
                                    } else {
                                        Text(
                                            text = "将自动加载官方学习通二维码，使用学习通 App 扫码确认即可。",
                                            fontSize = 13.sp,
                                            color = grey,
                                            lineHeight = 19.sp,
                                        )
                                    }
                                    Column(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalArrangement = Arrangement.spacedBy(10.dp),
                                    ) {
                                        CCGlassButton(
                                            onClick = { next(mode) },
                                            variant = CCGlassVariant.Primary,
                                            size = CCGlassSize.Lg,
                                            block = true,
                                            enabled = when (mode) {
                                                AuthMode.PASSWORD -> username.isNotBlank() && password.isNotEmpty()
                                                AuthMode.SMS -> smsPhone.trim().isNotEmpty()
                                                else -> true
                                            },
                                            text = when (mode) {
                                                AuthMode.PASSWORD -> "登录"
                                                AuthMode.SMS -> "获取验证码"
                                                AuthMode.QR -> "获取二维码"
                                                AuthMode.OFFICIAL -> "打开官方页面"
                                            },
                                        )
                                        CCGlassButton(
                                            onClick = { next(AuthMode.OFFICIAL) },
                                            variant = CCGlassVariant.Secondary,
                                            size = CCGlassSize.Md,
                                            block = true,
                                            text = AuthMode.OFFICIAL.label,
                                        )
                                    }
                                }
                            }
                        }
                    }
                } else {
                    if (message.isNotBlank()) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(CCThemeColor.irisTint)
                                .padding(horizontal = 16.dp, vertical = 9.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = message,
                                fontSize = 13.sp,
                                color = CCThemeColor.iris,
                                fontWeight = FontWeight.Medium,
                            )
                        }
                    }
                    if (loading) {
                        LinearProgressIndicator(
                            modifier = Modifier.fillMaxWidth().height(2.dp),
                            color = CCThemeColor.iris,
                            trackColor = CCThemeColor.irisTint,
                        )
                    }
                    Box(Modifier.weight(1f).fillMaxWidth()) {
                        key(target, attempt) {
                            AndroidView(
                                modifier = Modifier.fillMaxSize().alpha(if (revealed) 1f else 0f),
                                onRelease = { CampusWebSession.release(it, realm) },
                                factory = { context ->
                                    WebView(context).apply {
                                        val browser = this
                                        val cookies = CampusWebSession.prepare(
                                            browser, realm, allowLoginCompatibility = true, isolatedProfile = realm.profile + "-signin",
                                        )
                                        settings.javaScriptEnabled = true
                                        settings.domStorageEnabled = true
                                        settings.useWideViewPort = true
                                        settings.loadWithOverviewMode = true
                                        settings.userAgentString = null
                                        webViewClient = object : WebViewClient() {
                                            override fun shouldInterceptRequest(view: WebView, request: WebResourceRequest) =
                                                CampusWebSession.blockedResource(request, realm)

                                            override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean {
                                                val url = request.url.toString()
                                                val upgraded = if (request.isForMainFrame) CampusAuthPolicy.upgradeCampusHttp(url) else null
                                                if (upgraded != null && CampusWebSession.allowsResource(upgraded, true, realm)) {
                                                    view.loadUrl(upgraded)
                                                    return true
                                                }
                                                return !CampusWebSession.allowsResource(url, request.isForMainFrame, realm)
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
                                                if (request.isForMainFrame && error.errorCode != ERROR_UNKNOWN) {
                                                    val upgraded = CampusAuthPolicy.upgradeCampusHttp(request.url.toString())
                                                    if (upgraded != null && CampusWebSession.allowsResource(upgraded, true, realm)) {
                                                        view.loadUrl(upgraded)
                                                        return
                                                    }
                                                    message = AuthProblem.NETWORK.userMessage
                                                    smsSubmitting = false
                                                    loading = false
                                                    revealed = true
                                                }
                                            }
                                        }
                                        view = this
                                        val url = if (cx && mode == AuthMode.SMS) CX_SMS_URL else target.startUrl
                                        scope.launch {
                                            val candidate = credentials?.account
                                            val old = if (target == CampusAuthTarget.EAMS) readSchoolAccount?.invoke() else null
                                            val startFresh = cx || (target == CampusAuthTarget.EAMS &&
                                                candidate != null && old != null && candidate != old)
                                            CampusAuthDiag.record(
                                                stage = "dialog_open",
                                                url = url,
                                                outcome = if (startFresh) "clear_for_switch" else "seed_${mode.name}",
                                            )
                                            if (startFresh) {
                                                CampusWebSession.clearCookies(cookies, realm)
                                                if (view === browser) browser.loadUrl(url)
                                            } else {
                                                CampusWebSession.seedRealm(cookies, cookieJar, realm, url) {
                                                    if (view === browser) browser.loadUrl(url)
                                                }
                                            }
                                        }
                                    }
                                },
                            )
                        }
                        if (showingNativeChallenge) {
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .background(ground)
                                    .verticalScroll(rememberScrollState())
                                    .padding(horizontal = 16.dp, vertical = 18.dp),
                            ) {
                                CCCard(modifier = Modifier.fillMaxWidth()) {
                                    Column(
                                        modifier = Modifier.padding(18.dp),
                                        verticalArrangement = Arrangement.spacedBy(12.dp),
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                    ) {
                                        when {
                                            captchaImageBytes != null && !captchaDismissedToOfficial -> {
                                                val bytes = captchaImageBytes!!
                                                val capBitmap = remember(bytes) {
                                                    runCatching { BitmapFactory.decodeByteArray(bytes, 0, bytes.size)?.asImageBitmap() }.getOrNull()
                                                }
                                                Text("安全验证", fontWeight = FontWeight.Bold, fontSize = 16.sp, color = ink, modifier = Modifier.fillMaxWidth())
                                                if (capBitmap != null) {
                                                    Image(
                                                        bitmap = capBitmap,
                                                        contentDescription = "图形验证码",
                                                        contentScale = ContentScale.Fit,
                                                        modifier = Modifier
                                                            .fillMaxWidth()
                                                            .height(72.dp)
                                                            .clip(RoundedCornerShape(12.dp))
                                                            .background(Color.White),
                                                    )
                                                }
                                                AuthInputField(
                                                    value = captchaInput,
                                                    onValueChange = { captchaInput = it },
                                                    label = "图形验证码",
                                                    placeholder = "输入图中字符",
                                                    keyboardType = KeyboardType.Text,
                                                    isPassword = false,
                                                )
                                                CCGlassButton(
                                                    onClick = {
                                                        val answer = captchaInput.trim()
                                                        val web = view
                                                        if (web != null && answer.isNotEmpty()) {
                                                            captchaImageBytes = null
                                                            scope.launch {
                                                                val res = web.runScript(CampusAuthPolicy.submitCaptchaScript(answer)).trim('"')
                                                                if (res != "submitted") revealed = true
                                                            }
                                                        }
                                                    },
                                                    variant = CCGlassVariant.Primary,
                                                    size = CCGlassSize.Lg,
                                                    block = true,
                                                    enabled = captchaInput.trim().isNotEmpty(),
                                                    text = "提交验证",
                                                )
                                                CCGlassButton(
                                                    onClick = {
                                                        captchaDismissedToOfficial = true
                                                        revealed = true
                                                    },
                                                    variant = CCGlassVariant.Secondary,
                                                    size = CCGlassSize.Md,
                                                    block = true,
                                                    text = "在官方页面完成",
                                                )
                                            }
                                            mode == AuthMode.SMS && smsSent -> {
                                                Text("输入短信验证码", fontWeight = FontWeight.Bold, fontSize = 16.sp, color = ink, modifier = Modifier.fillMaxWidth())
                                                Text("验证码已发送至 ${smsPhone.trim()}", fontSize = 13.sp, color = grey, modifier = Modifier.fillMaxWidth())
                                                AuthInputField(
                                                    value = smsCode,
                                                    onValueChange = { smsCode = it },
                                                    label = "短信验证码",
                                                    placeholder = "输入短信验证码",
                                                    keyboardType = KeyboardType.Number,
                                                    isPassword = false,
                                                )
                                                CCGlassButton(
                                                    onClick = {
                                                        val codeVal = smsCode.trim()
                                                        val web = view
                                                        if (web != null && codeVal.isNotEmpty()) {
                                                            smsSubmitting = true
                                                            scope.launch {
                                                                val res = web.runScript(
                                                                    CampusAuthPolicy.submitSmsCodeScript(smsPhone.trim(), codeVal),
                                                                ).trim('"')
                                                                if (res != "submitted") {
                                                                    smsSubmitting = false
                                                                    revealed = true
                                                                }
                                                            }
                                                        }
                                                    },
                                                    variant = CCGlassVariant.Primary,
                                                    size = CCGlassSize.Lg,
                                                    block = true,
                                                    enabled = smsCode.trim().isNotEmpty(),
                                                    text = "确认登录",
                                                )
                                                Row(
                                                    modifier = Modifier.fillMaxWidth(),
                                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                                ) {
                                                    CCGlassButton(
                                                        onClick = {
                                                            val web = view ?: return@CCGlassButton
                                                            scope.launch {
                                                                val res = web.runScript(CampusAuthPolicy.requestSmsCodeScript(smsPhone.trim())).trim('"')
                                                                if (res == "sent") smsCooldownSec = 60
                                                            }
                                                        },
                                                        variant = CCGlassVariant.Secondary,
                                                        size = CCGlassSize.Md,
                                                        enabled = smsCooldownSec == 0,
                                                        text = if (smsCooldownSec > 0) "重新发送 (${smsCooldownSec}s)" else "重新发送",
                                                        modifier = Modifier.weight(1f),
                                                    )
                                                    CCGlassButton(
                                                        onClick = { revealed = true },
                                                        variant = CCGlassVariant.Clear,
                                                        size = CCGlassSize.Md,
                                                        text = "官方页面",
                                                        modifier = Modifier.weight(1f),
                                                    )
                                                }
                                            }
                                            mode == AuthMode.QR && qrImageBytes != null -> {
                                                val bytes = qrImageBytes!!
                                                val qrBitmap = remember(bytes) {
                                                    runCatching { BitmapFactory.decodeByteArray(bytes, 0, bytes.size)?.asImageBitmap() }.getOrNull()
                                                }
                                                val qrLabel = when (qrStatus) {
                                                    "scanned" -> "已扫码，请在学习通确认"
                                                    "expired" -> "二维码已过期"
                                                    else -> "等待扫码"
                                                }
                                                Text("扫码登录学习通", fontWeight = FontWeight.Bold, fontSize = 16.sp, color = ink, modifier = Modifier.fillMaxWidth())
                                                if (qrBitmap != null) {
                                                    Image(
                                                        bitmap = qrBitmap,
                                                        contentDescription = "学习通登录二维码",
                                                        contentScale = ContentScale.Fit,
                                                        modifier = Modifier
                                                            .size(196.dp)
                                                            .clip(RoundedCornerShape(14.dp))
                                                            .background(Color.White)
                                                            .padding(8.dp),
                                                    )
                                                }
                                                Text(qrLabel, fontSize = 13.5.sp, fontWeight = FontWeight.SemiBold, color = CCThemeColor.iris)
                                                val qrHasImage = qrImageBytes != null && qrStatus != "expired" && qrStatus != "confirmed"
                                                CCGlassButton(
                                                    onClick = { qrSave(launch = true) },
                                                    variant = CCGlassVariant.Primary,
                                                    size = CCGlassSize.Md,
                                                    block = true,
                                                    enabled = qrHasImage && !qrSaving,
                                                    text = "保存二维码并打开学习通",
                                                )
                                                CCGlassButton(
                                                    onClick = { qrSave(launch = false) },
                                                    variant = CCGlassVariant.Secondary,
                                                    size = CCGlassSize.Md,
                                                    block = true,
                                                    enabled = qrHasImage && !qrSaving,
                                                    text = "仅保存图片到相册",
                                                )
                                                if (qrNotice.isNotBlank()) {
                                                    Text(qrNotice, fontSize = 12.5.sp, color = CCThemeColor.iris)
                                                }
                                                if (qrStatus == "expired") {
                                                    CCGlassButton(
                                                        onClick = { next(AuthMode.QR) },
                                                        variant = CCGlassVariant.Primary,
                                                        size = CCGlassSize.Md,
                                                        block = true,
                                                        text = "刷新二维码",
                                                    )
                                                }
                                                CCGlassButton(
                                                    onClick = { revealed = true },
                                                    variant = CCGlassVariant.Secondary,
                                                    size = CCGlassSize.Md,
                                                    block = true,
                                                    text = "打开官方页面",
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                        if (revealed && !finished && target != CampusAuthTarget.CLASSROOM) {
                            Box(
                                modifier = Modifier
                                    .align(Alignment.TopEnd)
                                    .padding(top = 10.dp, end = 12.dp),
                            ) {
                                CCGlassButton(
                                    onClick = {
                                        opened = false
                                        revealed = true
                                        view = null
                                        password = ""
                                        credentials = null
                                    },
                                    variant = CCGlassVariant.Secondary,
                                    size = CCGlassSize.Sm,
                                    text = "更换方式",
                                )
                            }
                        }
                    }
                }
            }

            if (activeMorph != null) {
                AuthMorphOverlay(
                    state = activeMorph,
                    onCancel = onDismiss,
                    onRevealOfficial = { revealed = true },
                    onDismissError = { morphState = null },
                )
            }
        }
    }
}

@Composable
private fun AuthInputField(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    placeholder: String,
    keyboardType: KeyboardType,
    isPassword: Boolean,
) {
    val dark = LocalIsDark.current
    val ink = if (dark) CCDarkColor.Ink else CCColor.Ink
    val grey = if (dark) CCDarkColor.Grey else CCColor.Grey
    val chip = if (dark) CCDarkColor.Chip else CCColor.Chip
    val hairline = if (dark) CCDarkColor.Hairline else CCColor.Hairline
    var focused by remember { mutableStateOf(false) }
    val borderColor by animateColorAsState(
        targetValue = if (focused) CCThemeColor.iris else hairline,
        animationSpec = tween(durationMillis = 160),
        label = "auth-field-border",
    )
    val shape = RoundedCornerShape(14.dp)
    Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
        Text(label, fontSize = 12.sp, fontWeight = FontWeight.Medium, color = grey)
        BasicTextField(
            value = value,
            onValueChange = onValueChange,
            singleLine = true,
            textStyle = TextStyle(color = ink, fontSize = 14.5.sp),
            cursorBrush = SolidColor(CCThemeColor.iris),
            keyboardOptions = KeyboardOptions(keyboardType = keyboardType),
            visualTransformation = if (isPassword) PasswordVisualTransformation() else VisualTransformation.None,
            modifier = Modifier
                .fillMaxWidth()
                .height(46.dp)
                .onFocusChanged { focused = it.isFocused },
            decorationBox = { inner ->
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .clip(shape)
                        .background(chip)
                        .border(1.dp, borderColor, shape)
                        .padding(horizontal = 14.dp),
                    contentAlignment = Alignment.CenterStart,
                ) {
                    if (value.isEmpty()) {
                        Text(placeholder, fontSize = 14.sp, color = grey)
                    }
                    inner()
                }
            },
        )
    }
}

/**
 * 登录形态遮罩 —— 对应 `AuthMorphOverlay.tsx` + `app.css:905-1035`。
 */
@Composable
private fun AuthMorphOverlay(
    state: AuthMorphState,
    onCancel: () -> Unit,
    onRevealOfficial: () -> Unit,
    onDismissError: () -> Unit,
) {
    val dark = LocalIsDark.current
    val reduced = LocalReducedMotion.current
    val modalBlur = LocalModalBlur.current
    val density = LocalDensity.current
    val ground = if (dark) CCDarkColor.Ground else CCColor.Ground
    val cardBg = if (dark) CCDarkColor.Card else CCColor.Card
    val ink = if (dark) CCDarkColor.Ink else CCColor.Ink
    val hairline = if (dark) CCDarkColor.Hairline else CCColor.Hairline
    val iris = CCThemeColor.iris
    val irisTint = CCThemeColor.irisTint

    val isResult = state is AuthMorphState.Success || state is AuthMorphState.Error
    val isLeaving = (state as? AuthMorphState.Success)?.leaving == true ||
        (state as? AuthMorphState.Error)?.leaving == true
    val isLoading = state is AuthMorphState.Loading

    DisposableEffect(modalBlur) {
        modalBlur?.acquire()
        onDispose { modalBlur?.release() }
    }

    val enterAlpha by animateFloatAsState(
        targetValue = if (isLeaving) 0f else 1f,
        animationSpec = tween(durationMillis = if (reduced) 0 else if (isLeaving) 240 else 200),
        label = "auth-morph-alpha",
    )

    val contractEasing = remember { CubicBezierEasing(0.22f, 0.9f, 0.28f, 1f) }
    val contractProgress = remember { Animatable(if (reduced || !isResult) 0f else 0f) }
    val drawProgress = remember { Animatable(0f) }
    val labelProgress = remember { Animatable(0f) }
    val shakeProgress = remember { Animatable(0f) }

    LaunchedEffect(state is AuthMorphState.Success, state is AuthMorphState.Error, reduced) {
        if (!isResult) {
            contractProgress.snapTo(0f)
            drawProgress.snapTo(0f)
            labelProgress.snapTo(0f)
            shakeProgress.snapTo(0f)
        } else if (reduced) {
            contractProgress.snapTo(1f)
            drawProgress.snapTo(1f)
            labelProgress.snapTo(1f)
        } else {
            launch {
                contractProgress.animateTo(1f, tween(340, easing = contractEasing))
            }
            launch {
                delay(200L)
                drawProgress.animateTo(1f, tween(300, easing = CubicBezierEasing(0.2f, 0.8f, 0.2f, 1f)))
            }
            launch {
                delay(200L)
                labelProgress.animateTo(1f, tween(240, easing = CubicBezierEasing(0.22f, 0.8f, 0.24f, 1f)))
            }
            if (state is AuthMorphState.Error) {
                launch {
                    delay(260L)
                    shakeProgress.animateTo(1f, tween(340))
                }
            }
        }
    }

    val spinTransition = rememberInfiniteTransition(label = "auth-glow-spin")
    val spinAngle by spinTransition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(tween(900, easing = LinearEasing), RepeatMode.Restart),
        label = "auth-glow-angle",
    )

    val resultColor = when (state) {
        is AuthMorphState.Success -> Color(0xFF0D9468)
        is AuthMorphState.Error -> Color(0xFFDC2646)
        else -> iris
    }

    val leaveScale by animateFloatAsState(
        targetValue = if (isLeaving) 0.78f else 1f,
        animationSpec = tween(durationMillis = if (reduced) 0 else 240),
        label = "auth-leave-scale",
    )

    Box(
        modifier = Modifier
            .fillMaxSize()
            .graphicsLayer { alpha = enterAlpha }
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
            ) {
                if (state is AuthMorphState.Error) onDismissError()
            },
        contentAlignment = Alignment.Center,
    ) {
        // `.auth-backdrop`
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(ground.copy(alpha = 0.86f)),
        )

        // `.auth-morph-disc`：从径向光晕收缩为 52dp 实色圆徽章
        Canvas(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    scaleX = leaveScale
                    scaleY = leaveScale
                },
        ) {
            val center = Offset(size.width * 0.5f, size.height * 0.5f)
            val fullRadius = hypot(size.width.toDouble(), size.height.toDouble()).toFloat() * 0.65f
            val targetRadius = 52.dp.toPx()
            val radius = if (isResult) {
                fullRadius + (targetRadius - fullRadius) * contractProgress.value
            } else {
                fullRadius
            }
            if (isResult) {
                val fill = androidx.compose.ui.graphics.lerp(
                    iris.copy(alpha = 0.32f),
                    resultColor,
                    contractProgress.value,
                )
                drawCircle(color = fill, radius = radius, center = center)
            } else {
                drawRect(
                    brush = Brush.radialGradient(
                        colors = listOf(iris.copy(alpha = 0.22f), irisTint.copy(alpha = 0.72f)),
                        center = Offset(size.width * 0.5f, size.height * 0.45f),
                        radius = fullRadius * 0.75f,
                    ),
                )
            }
        }

        // 加载态：76dp 旋转环 + 文案 + 取消/查看按钮
        if (isLoading) {
            Column(
                modifier = Modifier.padding(horizontal = 24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                Box(
                    modifier = Modifier.size(76.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Canvas(
                        modifier = Modifier
                            .fillMaxSize()
                            .graphicsLayer { rotationZ = if (reduced) 0f else spinAngle },
                    ) {
                        val strokeW = 2.5.dp.toPx()
                        drawCircle(
                            color = iris.copy(alpha = 0.24f),
                            style = Stroke(width = strokeW),
                        )
                        drawArc(
                            color = iris,
                            startAngle = -90f,
                            sweepAngle = 95f,
                            useCenter = false,
                            style = Stroke(width = strokeW, cap = StrokeCap.Round),
                        )
                    }
                }
                Text(
                    text = state.message,
                    color = ink,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.SemiBold,
                    textAlign = TextAlign.Center,
                )
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    CCGlassButton(
                        onClick = onCancel,
                        variant = CCGlassVariant.Secondary,
                        size = CCGlassSize.Sm,
                        text = "取消登录",
                    )
                    CCGlassButton(
                        onClick = onRevealOfficial,
                        variant = CCGlassVariant.Clear,
                        size = CCGlassSize.Sm,
                        text = "查看官方登录",
                    )
                }
            }
        }

        // 结果态：中央 SVG 对勾/叉号描边 + 下方状态胶囊
        if (isResult) {
            val shakeOffset = if (state is AuthMorphState.Error && shakeProgress.value > 0f && shakeProgress.value < 1f) {
                val t = shakeProgress.value
                val sign = when {
                    t < 0.25f -> -1f
                    t < 0.5f -> 1f
                    t < 0.75f -> -1f
                    else -> 1f
                }
                with(density) { (5.dp * sign * (1f - t)).toPx() }
            } else 0f

            Canvas(
                modifier = Modifier
                    .size(48.dp)
                    .graphicsLayer {
                        scaleX = leaveScale
                        scaleY = leaveScale
                        translationX = shakeOffset
                    },
            ) {
                val sw = 3.5.dp.toPx()
                val scale = size.width / 48f
                if (state is AuthMorphState.Success) {
                    val fullPath = Path().apply {
                        moveTo(11f * scale, 25f * scale)
                        lineTo(20f * scale, 34f * scale)
                        lineTo(37f * scale, 14f * scale)
                    }
                    val pm = PathMeasure()
                    pm.setPath(fullPath, false)
                    val partial = Path()
                    pm.getSegment(0f, pm.length * drawProgress.value, partial, true)
                    drawPath(
                        path = partial,
                        color = Color.White,
                        style = Stroke(width = sw, cap = StrokeCap.Round, join = StrokeJoin.Round),
                    )
                } else {
                    val leg1 = Path().apply {
                        moveTo(15f * scale, 15f * scale)
                        lineTo(33f * scale, 33f * scale)
                    }
                    val leg2 = Path().apply {
                        moveTo(33f * scale, 15f * scale)
                        lineTo(15f * scale, 33f * scale)
                    }
                    val p = drawProgress.value
                    val p1 = (p * 2f).coerceIn(0f, 1f)
                    val p2 = ((p - 0.5f) * 2f).coerceIn(0f, 1f)
                    val out1 = Path()
                    val pm1 = PathMeasure()
                    pm1.setPath(leg1, false)
                    pm1.getSegment(0f, pm1.length * p1, out1, true)
                    drawPath(out1, Color.White, style = Stroke(width = sw, cap = StrokeCap.Round))
                    if (p2 > 0f) {
                        val out2 = Path()
                        val pm2 = PathMeasure()
                        pm2.setPath(leg2, false)
                        pm2.getSegment(0f, pm2.length * p2, out2, true)
                        drawPath(out2, Color.White, style = Stroke(width = sw, cap = StrokeCap.Round))
                    }
                }
            }

            val labelText = when (state) {
                is AuthMorphState.Success -> state.message
                is AuthMorphState.Error -> state.message
                else -> ""
            }
            val labelShape = RoundedCornerShape(CCRadius.Full)
            Box(
                modifier = Modifier
                    .align(Alignment.Center)
                    .padding(top = 144.dp)
                    .widthIn(max = 340.dp)
                    .graphicsLayer {
                        alpha = labelProgress.value * enterAlpha
                        translationY = with(density) { (8.dp * (1f - labelProgress.value)).toPx() }
                    }
                    .shadow(
                        elevation = 6.dp,
                        shape = labelShape,
                        ambientColor = CCColor.DockCapsuleShadow,
                        spotColor = CCColor.DockCapsuleShadow,
                    )
                    .clip(labelShape)
                    .background(cardBg)
                    .border(1.dp, hairline, labelShape)
                    .padding(horizontal = 18.dp, vertical = 10.dp),
            ) {
                Text(
                    text = labelText,
                    color = ink,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.SemiBold,
                    textAlign = TextAlign.Center,
                )
            }
        }
    }
}

private suspend fun WebView.runScript(script: String): String = suspendCancellableCoroutine { wait ->
    evaluateJavascript(script) { if (wait.isActive) wait.resume(it.orEmpty()) }
}
