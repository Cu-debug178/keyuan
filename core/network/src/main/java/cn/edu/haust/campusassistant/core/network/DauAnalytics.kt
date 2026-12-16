package cn.edu.haust.campusassistant.core.network

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import okhttp3.Call
import okhttp3.Callback
import okhttp3.CookieJar
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import java.io.IOException
import java.time.LocalDate
import java.util.concurrent.TimeUnit
import kotlin.coroutines.resume

const val UMAMI_ENDPOINT = "https://cloud.umami.is/api/send"
const val UMAMI_WEBSITE_ID = "ff2f33c4-5a34-4789-b055-b695148e5eb8"
const val UMAMI_HOSTNAME = "kexiaomiao.app"
internal const val DAU_TIMEOUT_MS = 8_000L
private const val DAILY_RETRY_MS = 60_000L
private val VERSION_TAG = Regex("[0-9][0-9A-Za-z.+-]*")

data class AppEventMeta internal constructor(val path: String, val title: String, val name: String? = null)

/** Closed allowlist from apps/web/src/lib/dau.ts at 2127f30. */
enum class AppEventName(val wireName: String, val meta: AppEventMeta) {
    TAB_HOME("tab_home", AppEventMeta("/home", "首页地图")),
    TAB_DASHBOARD("tab_dashboard", AppEventMeta("/dashboard", "学习通")),
    TAB_RESOURCES("tab_resources", AppEventMeta("/resources", "河科汇资料")),
    TAB_CHARGERS("tab_chargers", AppEventMeta("/chargers", "充电桩")),
    TAB_PROFILE("tab_profile", AppEventMeta("/profile", "我的")),
    OPEN_FASTCODE("open_fastcode", AppEventMeta("/tool/fastcode", "取件快码", "取件快码")),
    OPEN_CLASSROOMS("open_classrooms", AppEventMeta("/tool/classrooms", "空闲教室", "空闲教室")),
    OPEN_SCHEDULE("open_schedule", AppEventMeta("/tool/schedule", "课程表", "课程表")),
    OPEN_NOTICES("open_notices", AppEventMeta("/tool/notices", "校园通知", "校园通知")),
    OPEN_EXAM("open_exam", AppEventMeta("/tool/exam", "考试安排", "考试安排")),
    OPEN_CARD("open_card", AppEventMeta("/tool/card", "校园卡", "校园卡")),
    HK_PREVIEW("hk_preview", AppEventMeta("/resources/preview", "资料在线预览", "资料在线预览")),
    HK_AI("hk_ai", AppEventMeta("/resources/ai", "AI 专区", "AI 专区")),
    HK_GPA("hk_gpa", AppEventMeta("/resources/gpa", "GPA 计算器", "GPA 计算器"));

    companion object {
        private val byName = entries.associateBy(AppEventName::wireName)
        fun parse(name: String): AppEventName? = byName[name]
    }
}

/** Shared switch for both statistics channels. Starts closed until the user's preference is loaded. */
class StatisticsConsent {
    private val lock = Any()
    private var consentGeneration = 0
    private val activeCalls = mutableSetOf<Deferred<*>>()

    @Volatile
    var enabled: Boolean = false
        private set

    fun setEnabled(value: Boolean) {
        val cancelled = synchronized(lock) {
            if (enabled == value) return
            enabled = value
            consentGeneration += 1
            if (value) emptyList() else activeCalls.toList().also { activeCalls.clear() }
        }
        cancelled.forEach { it.cancel() }
    }

    fun ticket(): Int? = synchronized(lock) { consentGeneration.takeIf { enabled } }

    fun accepts(ticket: Int): Boolean = synchronized(lock) { enabled && consentGeneration == ticket }

    /** Nothing can enter the dispatcher after cancellation or an opt-out. */
    suspend fun <T> whileEnabled(ticket: Int, send: suspend () -> T): T? = coroutineScope {
        val job = async(start = CoroutineStart.LAZY) {
            ensureActive()
            if (accepts(ticket)) send() else null
        }
        val registered = synchronized(lock) {
            if (!enabled || consentGeneration != ticket) false else activeCalls.add(job)
        }
        if (!registered) {
            job.cancel()
            return@coroutineScope null
        }
        try {
            job.await().takeIf { accepts(ticket) }
        } catch (cancelled: CancellationException) {
            currentCoroutineContext().ensureActive()
            if (accepts(ticket)) throw cancelled
            null
        } finally {
            synchronized(lock) { activeCalls.remove(job) }
        }
    }
}

/**
 * Coordinates the user privacy switch and onboarding visibility so neither Umami nor
 * charge statistics can emit before onboarding finishes, during replay onboarding, or
 * after opt-out. Mirrors apps/web/src/App.tsx (`onboardingOpen || !dauEnabled`).
 */
class StatisticsGate(val consent: StatisticsConsent = StatisticsConsent()) {
    private val lock = Any()
    private var preferenceEnabled = false
    private var onboardingReady = false
    private var appLaunchTracked = false

    val isActive: Boolean
        get() = consent.enabled

    val isPreferenceEnabled: Boolean
        get() = synchronized(lock) { preferenceEnabled }

    val isOnboardingReady: Boolean
        get() = synchronized(lock) { onboardingReady }

    /** Updates the privacy switch; returns true when the charge queue should be cleared. */
    fun setPreferenceEnabled(enabled: Boolean): Boolean = synchronized(lock) {
        preferenceEnabled = enabled
        consent.setEnabled(preferenceEnabled && onboardingReady)
        !enabled
    }

    /** Updates onboarding readiness (false during first onboarding or replay). Never clears queue on its own. */
    fun setOnboardingReady(ready: Boolean): Boolean = synchronized(lock) {
        onboardingReady = ready
        val active = preferenceEnabled && onboardingReady
        consent.setEnabled(active)
        active
    }

    /** Claims the single per-process app_launch event only when active and visible. */
    fun claimAppLaunch(visible: Boolean): Boolean = synchronized(lock) {
        if (!visible || !preferenceEnabled || !onboardingReady || appLaunchTracked) {
            false
        } else {
            appLaunchTracked = true
            true
        }
    }
}

data class DauScreen(val width: Int, val height: Int) {
    fun wire(): String = if (width in 1..10000 && height in 1..10000) "$width" + "x" + height else "390x844"
}

fun interface DauTransport {
    suspend fun send(body: JsonObject): Boolean
}

/** Fixed HTTPS destination with an isolated client and an in-memory Umami cache token. */
class UmamiDauTransport internal constructor(
    private val consent: StatisticsConsent,
    private val client: Call.Factory,
) : DauTransport {
    constructor(consent: StatisticsConsent) : this(
        consent,
        OkHttpClient.Builder()
            .cookieJar(CookieJar.NO_COOKIES)
            .followRedirects(false)
            .followSslRedirects(false)
            .retryOnConnectionFailure(false)
            .callTimeout(DAU_TIMEOUT_MS, TimeUnit.MILLISECONDS)
            .build(),
    )

    private val lock = Any()
    private var cache: Pair<Int, String>? = null

    fun clearCache() = synchronized(lock) { cache = null }

    override suspend fun send(body: JsonObject): Boolean = suspendCancellableCoroutine { waiting ->
        val ticket = consent.ticket()
        if (ticket == null) {
            waiting.resume(false)
            return@suspendCancellableCoroutine
        }
        val cacheToken = synchronized(lock) { cache?.takeIf { it.first == ticket }?.second }
        val request = Request.Builder().url(UMAMI_ENDPOINT)
            .header("User-Agent", MOBILE_UA)
            .post(body.toString().toRequestBody("application/json".toMediaType()))
            .apply { cacheToken?.let { header(CACHE_HEADER, it) } }
            .build()
        val call = client.newCall(request)
        waiting.invokeOnCancellation { call.cancel() }
        if (!waiting.isActive) return@suspendCancellableCoroutine
        if (!consent.accepts(ticket)) {
            waiting.resume(false)
            return@suspendCancellableCoroutine
        }
        call.enqueue(object : Callback {
            override fun onFailure(call: Call, e: IOException) {
                if (waiting.isActive) waiting.resume(false)
            }
            override fun onResponse(call: Call, response: Response) {
                response.use {
                    if (!waiting.isActive) return
                    if (it.isSuccessful) updateCache(ticket, it)
                    if (waiting.isActive) waiting.resume(it.isSuccessful && consent.accepts(ticket))
                }
            }
        })
    }

    private fun updateCache(ticket: Int, response: Response) {
        val field = runCatching {
            (Json.parseToJsonElement(response.peekBody(MAX_CACHE_BYTES).string()) as? JsonObject)
                ?.get("cache") as? JsonPrimitive
        }.getOrNull()
        val token = field?.takeIf { it.isString }?.content ?: return
        if (token.isEmpty() || token.any { it !in '!'..'~' }) return
        synchronized(lock) {
            if (consent.accepts(ticket)) cache = ticket to token
        }
    }

    private companion object {
        const val CACHE_HEADER = "x-umami-cache"
        const val MAX_CACHE_BYTES = 8_192L
        // Generic mobile agent required by the send endpoint. It contains no hardware information.
        const val MOBILE_UA =
            "Mozilla/5.0 (Linux; Android 15; Mobile) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/133.0.0.0 Mobile Safari/537.36"
    }
}

class DauReporter(
    private val consent: StatisticsConsent,
    private val transport: DauTransport,
    private val version: String,
    private val screen: () -> DauScreen,
    private val lastSentDay: suspend () -> String?,
    private val rememberDay: suspend (String) -> Unit,
    private val today: () -> String = { LocalDate.now().toString() },
    private val now: () -> Long = { System.nanoTime() / 1_000_000 },
) {
    private val daily = Mutex()
    private var lastAttempt: Long? = null
    private var trackedEventsDay = ""
    private val trackedEventsInSession = mutableSetOf<AppEventName>()

    suspend fun track(name: AppEventName): Boolean {
        val ticket = consent.ticket() ?: return false
        val day = today()
        val allowed = synchronized(trackedEventsInSession) {
            if (trackedEventsDay != day) {
                trackedEventsDay = day
                trackedEventsInSession.clear()
            }
            trackedEventsInSession.add(name)
        }
        if (!allowed) return false
        return send(ticket, name.meta)
    }

    suspend fun reportDailyActive(): Boolean {
        val ticket = consent.ticket() ?: return false
        return daily.withLock {
            if (!consent.accepts(ticket)) return@withLock false
            val day = today()
            if (lastSentDay() == day) return@withLock false
            val at = now()
            val previous = lastAttempt
            if (previous != null && at - previous < DAILY_RETRY_MS) return@withLock false
            lastAttempt = at
            val ok = send(ticket, AppEventMeta("/launch", "应用启动", "应用启动"))
            if (ok && consent.accepts(ticket)) rememberDay(day)
            ok
        }
    }

    private suspend fun send(ticket: Int, event: AppEventMeta): Boolean =
        consent.whileEnabled(ticket) {
            transport.send(dauPayload(event, version, screen()))
        } == true
}

internal fun dauPayload(event: AppEventMeta, version: String, screen: DauScreen) = buildJsonObject {
    val trimmed = version.trim()
    val unprefixed = if (trimmed.startsWith("v", ignoreCase = true)) trimmed.drop(1) else trimmed
    val cleanVersion = unprefixed.takeIf(VERSION_TAG::matches)?.take(20) ?: "unknown"
    put("type", "event")
    put("payload", buildJsonObject {
        put("website", UMAMI_WEBSITE_ID)
        put("hostname", UMAMI_HOSTNAME)
        put("language", "zh-CN")
        put("screen", screen.wire())
        put("url", event.path)
        put("title", event.title)
        put("tag", "v" + cleanVersion)
        event.name?.let { put("name", it) }
    })
}
