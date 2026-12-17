package cn.edu.haust.campusassistant.core.network

import android.content.Context
import android.content.SharedPreferences
import android.util.Log
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import org.json.JSONArray
import org.json.JSONObject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import java.util.ArrayDeque

/** Stores only redacted diagnostics for the local feedback report. */
object CampusAuthDiag {
    private const val TAG = "CampusAuthDiag"
    private const val MAX_EVENTS = 120
    private const val STORE_KEY = "entries"
    private val url = Regex("""(?i)https?://[^\s"'<>]+""")
    private val sensitive = Regex("""(?i)\b(password|pwd|passwd|cookie|idtoken|accesstoken|refreshtoken|token|ticket|tgc|jsessionid|sid|secret|authorization|auth|fid|uid)\s*[:=]\s*[^"'\s,;&]+""")
    private val cookieHeader = Regex("""(?i)\b(?:set-)?cookie\s*:\s*[^\r\n]+""")
    private val authorization = Regex("""(?i)\b(?:authorization\s*[:=]\s*)?(bearer|basic)\s+[^\s,;]+""")
    private val sessionPath = Regex("""(?i)(?:;|%3b)jsessionid(?:=|%3d)[^/?#;]*""")
    private val longDigits = Regex("""\d{6,}""")
    private val jwt = Regex("""\beyJ[A-Za-z0-9_-]{8,}\.[A-Za-z0-9_-]{8,}\.[A-Za-z0-9_-]{8,}\b""")
    private val email = Regex("""[A-Za-z0-9._%+-]+@[A-Za-z0-9.-]+\.[A-Za-z]{2,}""")
    private val whitespace = Regex("""\s+""")

    data class Event(
        val timestampMs: Long,
        val stage: String,
        val host: String,
        val pathNoQuery: String,
        val httpStatus: Int? = null,
        val cookieSummary: String = "",
        val outcome: String = "",
        val reason: String = "",
    ) {
        fun formatLine(): String = buildString {
            append("ts=").append(timestampMs)
            append(" stage=").append(stage)
            if (host.isNotBlank()) append(" host=").append(host)
            if (pathNoQuery.isNotBlank()) append(" path=").append(pathNoQuery)
            if (httpStatus != null) append(" status=").append(httpStatus)
            if (cookieSummary.isNotBlank()) append(" cookies=").append(cookieSummary)
            if (outcome.isNotBlank()) append(" outcome=").append(outcome)
            if (reason.isNotBlank()) append(" reason=").append(reason)
        }
    }

    private val lock = Any()
    private val events = ArrayDeque<Event>(MAX_EVENTS)
    private var storage: SharedPreferences? = null
    private val _revision = MutableStateFlow(0L)
    /** 诊断日志每次增/清/重建后递增；反馈页据此刷新计数、预览与复制内容。 */
    val revision: StateFlow<Long> = _revision

    fun initialize(context: Context) = synchronized(lock) {
        if (storage != null) return@synchronized
        val prefs = context.getSharedPreferences("campus_diagnostics", Context.MODE_PRIVATE)
        val saved = runCatching {
            val array = JSONArray(prefs.getString(STORE_KEY, null) ?: "[]")
            (maxOf(0, array.length() - MAX_EVENTS) until array.length()).mapNotNull { index ->
                array.optJSONObject(index)?.let {
                    Event(
                        it.optLong("time"), redactText(it.optString("stage")),
                        redactText(it.optString("host")), redactPath(it.optString("path")),
                        it.optInt("status").takeIf { code -> code > 0 }, redactText(it.optString("names")),
                        redactText(it.optString("outcome")), redactText(it.optString("reason")),
                    )
                }
            }
        }.getOrDefault(emptyList())
        val combined = (saved + events).takeLast(MAX_EVENTS)
        events.clear()
        events.addAll(combined)
        storage = prefs
        _revision.value += 1
    }

    private fun persistLocked() {
        val prefs = storage ?: return
        val array = JSONArray()
        events.forEach { event ->
            array.put(JSONObject()
                .put("time", event.timestampMs).put("stage", event.stage).put("host", event.host)
                .put("path", event.pathNoQuery).put("status", event.httpStatus ?: 0).put("names", event.cookieSummary)
                .put("outcome", event.outcome).put("reason", event.reason))
        }
        prefs.edit().putString(STORE_KEY, array.toString()).apply()
    }

    fun sanitizeUrl(rawUrl: String): Pair<String, String> {
        val parsed = rawUrl.toHttpUrlOrNull()
        if (parsed != null) return parsed.host to redactPath(parsed.encodedPath)
        val authorityAndPath = rawUrl.substringAfter("://").substringBefore('?').substringBefore('#').trim()
        if (authorityAndPath.isEmpty()) return "" to ""
        val host = authorityAndPath.substringBefore('/').substringAfterLast('@').substringBefore(':').lowercase()
        return redactText(host) to redactPath("/" + authorityAndPath.substringAfter('/', ""))
    }

    private fun redactPath(path: String): String = longDigits.replace(
        sessionPath.replace(path.substringBefore('?').substringBefore('#'), ";jsessionid=[REDACTED]"),
        "[ID]",
    )

    fun cookieNamesSummary(cookieHeader: String?): String =
        cookieNamesSummary(cookieHeader.orEmpty().split(';').mapNotNull { part ->
            part.substringBefore('=', "").trim().takeIf(String::isNotEmpty)
        })

    private fun cookieNamesSummary(names: Collection<String>): String {
        val safe = names.map { redactText(it).take(40) }.filter(String::isNotBlank).distinct().sorted()
        return "count=" + safe.size + "[" + safe.joinToString(",") + "]"
    }

    fun redactText(raw: String): String {
        val urlsRemoved = url.replace(raw) { match ->
            val (host, path) = sanitizeUrl(match.value)
            match.value.substringBefore(':').lowercase() + "://" + host + path
        }
        val noCookie = cookieHeader.replace(urlsRemoved, "Cookie: [REDACTED]")
        val noAuth = authorization.replace(noCookie) { it.groupValues[1] + " [REDACTED]" }
        val noJwt = jwt.replace(noAuth, "[JWT]")
        val noKv = sensitive.replace(noJwt) { it.groupValues[1] + "=[REDACTED]" }
        return whitespace.replace(email.replace(longDigits.replace(noKv, "[ID]"), "[EMAIL]"), " ")
            .trim().let { if (it.length > 260) it.take(260) + "…" else it }
    }

    fun record(
        stage: String,
        url: String = "",
        httpStatus: Int? = null,
        cookieHeader: String? = null,
        cookieNames: Collection<String>? = null,
        outcome: String = "",
        reason: String = "",
        timestampMs: Long = System.currentTimeMillis(),
    ): Event {
        val (host, path) = sanitizeUrl(url)
        val cookies = when {
            cookieNames != null -> cookieNamesSummary(cookieNames)
            cookieHeader != null -> cookieNamesSummary(cookieHeader)
            else -> ""
        }
        val event = Event(timestampMs, redactText(stage), host, path, httpStatus,
            cookies, redactText(outcome), redactText(reason))
        synchronized(lock) {
            if (events.size >= MAX_EVENTS) events.removeFirst()
            events.addLast(event)
            runCatching { persistLocked() }
            _revision.value += 1
        }
        runCatching { Log.i(TAG, event.formatLine()) }
        return event
    }

    fun snapshot(): List<Event> = synchronized(lock) { events.toList() }

    fun clear() = synchronized(lock) {
        events.clear()
        _revision.value += 1
        storage?.edit()?.remove(STORE_KEY)?.apply()
        Unit
    }

    fun clearForTest() = clear()
}
