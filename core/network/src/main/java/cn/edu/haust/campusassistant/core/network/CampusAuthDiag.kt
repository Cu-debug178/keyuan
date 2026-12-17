package cn.edu.haust.campusassistant.core.network

import android.util.Log
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import java.util.ArrayDeque

/**
 * 教务认证与同步的脱敏诊断记录器。
 * 仅记录时间、阶段、域名、无参路径、状态码、Cookie 名称列表（不含值）与失败类别，
 * 绝不记录学号、密码、Cookie 值或 URL 查询串。
 */
object CampusAuthDiag {
    private const val TAG = "CampusAuthDiag"
    private const val MAX_EVENTS = 80
    private val SENSITIVE_KV = Regex("""(?i)(password|pwd|passwd|cookie|token|ticket|tgc|jsessionid|sid|secret|auth)\s*[:=]\s*[^\s,;]+""")
    private val LONG_DIGITS = Regex("""\d{6,}""")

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

    fun sanitizeUrl(rawUrl: String): Pair<String, String> {
        val parsed = rawUrl.toHttpUrlOrNull()
        if (parsed != null) {
            return parsed.host.lowercase() to parsed.encodedPath.ifBlank { "/" }
        }
        val withoutQuery = rawUrl.substringBefore('?').substringBefore('#').trim()
        if (withoutQuery.isEmpty()) return "" to ""
        val schemeSplit = withoutQuery.indexOf("://")
        val afterScheme = if (schemeSplit >= 0) withoutQuery.substring(schemeSplit + 3) else withoutQuery
        val slash = afterScheme.indexOf('/')
        val host = if (slash >= 0) afterScheme.substring(0, slash) else afterScheme
        val path = if (slash >= 0) afterScheme.substring(slash) else "/"
        return redactText(host.substringBefore(':').lowercase()) to redactText(path)
    }

    fun cookieNamesSummary(cookieHeader: String?): String {
        if (cookieHeader.isNullOrBlank()) return "count=0[]"
        val names = cookieHeader.split(';')
            .mapNotNull { part ->
                val name = part.substringBefore('=', "").trim()
                name.takeIf { it.isNotEmpty() && '=' in part }
            }
            .distinct()
            .sorted()
        return "count=${names.size}[${names.joinToString(",")}]"
    }

    fun redactText(raw: String): String {
        if (raw.isBlank()) return ""
        val noKv = SENSITIVE_KV.replace(raw) { m -> "${m.groupValues[1]}=[REDACTED]" }
        return LONG_DIGITS.replace(noKv, "[ID]")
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
            cookieNames != null -> {
                val sorted = cookieNames.map { it.trim() }.filter { it.isNotEmpty() }.distinct().sorted()
                "count=${sorted.size}[${sorted.joinToString(",")}]"
            }
            cookieHeader != null -> cookieNamesSummary(cookieHeader)
            else -> ""
        }
        val event = Event(
            timestampMs = timestampMs,
            stage = redactText(stage),
            host = host,
            pathNoQuery = path,
            httpStatus = httpStatus,
            cookieSummary = cookies,
            outcome = redactText(outcome),
            reason = redactText(reason),
        )
        synchronized(lock) {
            if (events.size >= MAX_EVENTS) events.removeFirst()
            events.addLast(event)
        }
        runCatching { Log.i(TAG, event.formatLine()) }
        return event
    }

    fun snapshot(): List<Event> = synchronized(lock) { events.toList() }

    fun clearForTest() {
        synchronized(lock) { events.clear() }
    }
}
