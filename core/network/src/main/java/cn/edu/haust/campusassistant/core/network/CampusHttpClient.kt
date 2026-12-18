package cn.edu.haust.campusassistant.core.network

import kotlinx.coroutines.delay
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.serialization.json.Json
import okhttp3.Call
import okhttp3.Callback
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import okhttp3.Cookie
import okhttp3.CookieJar
import okhttp3.FormBody
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.OkHttpClient
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Request
import okhttp3.Response
import java.net.ProtocolException
import java.io.InterruptedIOException
import javax.net.ssl.SSLException
import java.io.IOException
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit

data class CampusHttpResponse(
    val status: Int,
    val finalUrl: String,
    val body: String,
    val headers: Map<String, String> = emptyMap(),
)

/**
 * 校园直连网络隔离门禁：
 * 仅放行官方高校域名与学习通官方域名，严禁任何教务/学习通 Cookie 或凭据发往 `charge.qianze.top`。
 */
object CampusDomainGuard {
    fun isAllowedUrl(url: HttpUrl): Boolean {
        val host = url.host.lowercase()
        if (host == "charge.qianze.top" || host.endsWith(".qianze.top")) return false
        if (url.scheme != "https" || url.username.isNotEmpty() || url.password.isNotEmpty()) return false
        return host == "haust.edu.cn" ||
            host.endsWith(".haust.edu.cn") ||
            host == "chaoxing.com" ||
            host.endsWith(".chaoxing.com")
    }

    /** 超星资料 / 附件真实文件常由云盘 CDN `*.cldisk.com` 下发，仅对下载链路放行。 */
    fun isAllowedChaoxingDownloadUrl(url: HttpUrl): Boolean {
        val host = url.host.lowercase()
        if (host == "charge.qianze.top" || host.endsWith(".qianze.top")) return false
        if (url.scheme != "https" || url.username.isNotEmpty() || url.password.isNotEmpty()) return false
        return host == "chaoxing.com" ||
            host.endsWith(".chaoxing.com") ||
            host == "cldisk.com" ||
            host.endsWith(".cldisk.com")
    }

    fun upgradeOfficialHttp(rawUrl: String): String? {
        val parsed = rawUrl.toHttpUrlOrNull() ?: return null
        if (parsed.scheme != "http") return null
        val https = parsed.newBuilder().scheme("https")
        if (parsed.port == 80) https.port(443)
        return https.build().takeIf(::isAllowedUrl)?.toString()
    }

    fun assertAllowed(rawUrl: String): HttpUrl {
        val url = rawUrl.toHttpUrl()
        if (!isAllowedUrl(url)) {
            throw IOException("安全策略已拦截非校内/学习通域名: ${url.host}")
        }
        return url
    }
}

/**
 * 进程内 + 可序列化 CookieJar，支持与登录辅助 WebView 的 CookieManager 双向同步。
 */
class CampusCookieJar(
    private val onChanged: ((String) -> Unit)? = null,
) : CookieJar {
    private val store = ConcurrentHashMap<String, Cookie>()

    private fun cookieKey(c: Cookie): String = "${c.domain.lowercase()}|${c.path}|${c.name}"

    override fun saveFromResponse(url: HttpUrl, cookies: List<Cookie>) {
        if (!CampusDomainGuard.isAllowedUrl(url) || cookies.isEmpty()) return
        val now = System.currentTimeMillis()
        var changed = false
        for (c in cookies) {
            val k = cookieKey(c)
            if (c.expiresAt <= now) {
                if (store.remove(k) != null) changed = true
            } else {
                store[k] = c
                changed = true
            }
        }
        if (changed) onChanged?.invoke(exportJson())
    }

    override fun loadForRequest(url: HttpUrl): List<Cookie> {
        if (!CampusDomainGuard.isAllowedUrl(url)) return emptyList()
        val now = System.currentTimeMillis()
        val matched = mutableListOf<Cookie>()
        for ((k, c) in store) {
            if (c.expiresAt <= now) {
                store.remove(k, c)
            } else if (c.matches(url)) {
                matched.add(c)
            }
        }
        // 同名 Cookie 去重：优先 hostOnly、更长 path、更具体 domain，避免重复发送 Cookie 头
        val dedup = LinkedHashMap<String, Cookie>()
        matched.sortedWith(
            compareByDescending<Cookie> { it.hostOnly }
                .thenByDescending { it.path.length }
                .thenByDescending { it.domain.length },
        ).forEach { c ->
            dedup.putIfAbsent(c.name, c)
        }
        return dedup.values.toList()
    }

    private fun normalizedPath(rawPath: String): String {
        val clean = rawPath.substringBefore('?').substringBefore('#')
        if (clean.isEmpty() || clean == "/") return "/"
        val dir = if (clean.endsWith("/")) clean.dropLast(1) else clean.substringBeforeLast('/')
        return dir.ifBlank { "/" }
    }

    /** 从 Android WebView `CookieManager.getCookie(url)` 导入同域 Cookie。 */
    fun importHeader(rawUrl: String, cookieHeader: String?) {
        if (cookieHeader.isNullOrBlank()) return
        val url = runCatching { CampusDomainGuard.assertAllowed(rawUrl) }.getOrNull() ?: return
        val pairs = cookieHeader.split(';').map { it.trim() }.filter { '=' in it }
        var changed = false
        val shareSubdomains = url.host == "haust.edu.cn" || url.host == "chaoxing.com"
        val cookiePath = if (shareSubdomains) "/" else normalizedPath(url.encodedPath)
        val now = System.currentTimeMillis()
        for (pair in pairs) {
            val idx = pair.indexOf('=')
            val name = pair.substring(0, idx).trim()
            val value = pair.substring(idx + 1).trim()
            if (name.isEmpty()) continue
            if (!shareSubdomains) {
                val coveredByParent = store.values.any { existing ->
                    existing.expiresAt > now &&
                        !existing.hostOnly &&
                        existing.name == name &&
                        existing.value == value &&
                        existing.matches(url)
                }
                if (coveredByParent) continue
            }
            val builder = Cookie.Builder()
                .name(name)
                .value(value)
                .secure()
                .path(cookiePath)
                .expiresAt(now + 7L * 24 * 3600 * 1000)
            if (shareSubdomains) {
                builder.domain(url.host)
            } else {
                builder.hostOnlyDomain(url.host)
            }
            val cookie = runCatching { builder.build() }.getOrNull() ?: continue
            val key = cookieKey(cookie)
            val previous = store[key]
            if (previous?.value != cookie.value || previous.expiresAt <= now) {
                store[key] = cookie
                changed = true
            }
        }
        if (changed) onChanged?.invoke(exportJson())
    }

    fun cookiesForRealm(hosts: List<String>): List<Cookie> {
        val now = System.currentTimeMillis()
        val hostSet = hosts.map { it.lowercase() }.toSet()
        return store.values.filter { c ->
            if (c.expiresAt <= now) return@filter false
            val domain = c.domain.lowercase().trimStart('.')
            domain in hostSet || hostSet.any { root -> domain.endsWith(".$root") } ||
                (!c.hostOnly && hostSet.any { h -> h.endsWith(".$domain") })
        }
    }

    /** Promote the just-verified browser session after clearing the previous account if needed. */
    fun mergeRealmFrom(source: CampusCookieJar, hosts: List<String>) {
        val incoming = source.cookiesForRealm(hosts)
        if (incoming.isEmpty()) return
        incoming.forEach { store[cookieKey(it)] = it }
        onChanged?.invoke(exportJson())
    }

    fun cookieHeaderFor(rawUrl: String): String {
        val url = runCatching { rawUrl.toHttpUrl() }.getOrNull() ?: return ""
        return loadForRequest(url).joinToString("; ") { "${it.name}=${it.value}" }
    }

    fun hasCookieForHost(hostSuffix: String): Boolean {
        val now = System.currentTimeMillis()
        val suffix = hostSuffix.lowercase().trimStart('.')
        return store.values.any { c ->
            c.expiresAt > now && (c.domain.lowercase() == suffix || c.domain.lowercase().endsWith(".$suffix"))
        }
    }

    fun clear() {
        store.clear()
        onChanged?.invoke("[]")
    }

    fun clearHostSuffix(hostSuffix: String) {
        val suffix = hostSuffix.lowercase().trimStart('.')
        val removed = store.entries.removeIf { (_, c) ->
            val d = c.domain.lowercase()
            d == suffix || d.endsWith(".$suffix")
        }
        if (removed) onChanged?.invoke(exportJson())
    }

    fun exportJson(): String {
        val now = System.currentTimeMillis()
        val arr: JsonArray = buildJsonArray {
            store.values.filter { it.expiresAt > now }.forEach { c ->
                add(
                    buildJsonObject {
                        put("name", c.name)
                        put("value", c.value)
                        put("domain", c.domain)
                        put("path", c.path)
                        put("expiresAt", c.expiresAt)
                        put("secure", c.secure)
                        put("httpOnly", c.httpOnly)
                        put("hostOnly", c.hostOnly)
                    },
                )
            }
        }
        return arr.toString()
    }

    fun restoreJson(raw: String?) {
        if (raw.isNullOrBlank()) return
        val now = System.currentTimeMillis()
        runCatching {
            val arr = Json.parseToJsonElement(raw).jsonArray
            for (el in arr) {
                val obj: JsonObject = el.jsonObject
                val expiresAt = obj["expiresAt"]?.jsonPrimitive?.contentOrNull?.toLongOrNull() ?: 0L
                if (expiresAt <= now) continue
                val domain = obj["domain"]?.jsonPrimitive?.contentOrNull.orEmpty()
                val name = obj["name"]?.jsonPrimitive?.contentOrNull.orEmpty()
                val value = obj["value"]?.jsonPrimitive?.contentOrNull.orEmpty()
                val path = obj["path"]?.jsonPrimitive?.contentOrNull ?: "/"
                if (domain.isBlank() || name.isBlank()) continue
                val builder = Cookie.Builder()
                    .name(name)
                    .value(value)
                    .path(path)
                    .expiresAt(expiresAt)
                if (obj["hostOnly"]?.jsonPrimitive?.contentOrNull == "true") {
                    builder.hostOnlyDomain(domain)
                } else {
                    builder.domain(domain)
                }
                if (obj["secure"]?.jsonPrimitive?.contentOrNull == "true") builder.secure()
                if (obj["httpOnly"]?.jsonPrimitive?.contentOrNull == "true") builder.httpOnly()
                val cookie = builder.build()
                store[cookieKey(cookie)] = cookie
            }
        }
    }
}

/**
 * 校园教务 / 通知 / 学习通直连 HTTP 客户端。
 * 与 [ChargeApi] 物理隔离，使用独立 OkHttpClient 与 CookieJar，绝不附加 `cc_dev_` 令牌。
 */
class CampusHttpClient internal constructor(
    val cookieJar: CampusCookieJar,
    builder: OkHttpClient.Builder,
    private val pauseBeforeRetry: () -> Unit,
) {
    constructor(cookieJar: CampusCookieJar = CampusCookieJar()) :
        this(cookieJar, OkHttpClient.Builder(), { Thread.sleep(600L) })

    private val client = builder
        .cookieJar(cookieJar)
        .connectTimeout(12, TimeUnit.SECONDS)
        .readTimeout(15, TimeUnit.SECONDS)
        .writeTimeout(15, TimeUnit.SECONDS)
        .followRedirects(false)
        .followSslRedirects(false)
        .retryOnConnectionFailure(false)
        .build()

    fun get(
        rawUrl: String,
        headers: Map<String, String> = emptyMap(),
        timeoutMs: Long = 15_000L,
    ): CampusHttpResponse {
        val request = request(rawUrl, headers).get().build()
        return executeGet(request, timeoutMs) { it.metadata(it.body?.string().orEmpty()) }
    }

    /** Keeps the EAMS deadline cancellable across redirects and response reads. */
    suspend fun getCancellable(
        rawUrl: String,
        headers: Map<String, String> = emptyMap(),
        timeoutMs: Long,
    ): CampusHttpResponse {
        val initial = request(rawUrl, headers).get().build()
        val timed = client.newBuilder().callTimeout(timeoutMs, TimeUnit.MILLISECONDS).build()
        suspend fun fetch(): CampusHttpResponse {
            var current = initial
            repeat(10) {
                val response = timed.newCall(current).awaitText()
                val location = response.headers.entries.firstOrNull { it.key.equals("Location", true) }?.value
                if (response.status !in REDIRECT_CODES || location == null) return response
                current = nextRequest(current, response.status, location)
            }
            throw ProtocolException("校园服务重定向次数过多")
        }
        try {
            return fetch()
        } catch (error: IOException) {
            if (!canRetry(error)) throw error
        }
        delay(600L)
        return fetch()
    }

    private suspend fun Call.awaitText(): CampusHttpResponse = suspendCancellableCoroutine { waiting ->
        waiting.invokeOnCancellation { cancel() }
        enqueue(object : Callback {
            override fun onFailure(call: Call, e: IOException) {
                waiting.resumeWithException(e)
            }

            override fun onResponse(call: Call, response: Response) {
                val result = runCatching {
                    response.use {
                        val body = if (it.isRedirect && it.header("Location") != null) "" else it.body?.string().orEmpty()
                        it.metadata(body)
                    }
                }
                waiting.resumeWith(result)
            }
        })
    }

    fun getBytes(
        rawUrl: String,
        headers: Map<String, String> = emptyMap(),
        timeoutMs: Long = 10_000L,
    ): Pair<CampusHttpResponse, ByteArray> {
        val request = request(rawUrl, headers).get().build()
        return executeGet(request, timeoutMs) { response ->
            response.metadata("") to (response.body?.bytes() ?: ByteArray(0))
        }
    }

    fun download(
        rawUrl: String,
        referer: String? = null,
        write: (mime: String, stream: java.io.InputStream) -> Unit,
    ) {
        val headers = if (referer.isNullOrBlank()) emptyMap() else mapOf("Referer" to referer)
        val req = request(rawUrl, headers).get().build()
        follow(req, client).use { response ->
            val mime = response.header("Content-Type").orEmpty().substringBefore(';').lowercase()
            if (!response.isSuccessful || mime.startsWith("text/html") || response.body == null) {
                throw IOException("该文件需要登录或无法下载")
            }
            response.body!!.byteStream().use { stream -> write(mime, stream) }
        }
    }

    fun postJson(rawUrl: String, json: String, headers: Map<String, String> = emptyMap()): CampusHttpResponse {
        val request = request(rawUrl, headers).post(json.toRequestBody("application/json".toMediaType())).build()
        return follow(request, client).use { it.metadata(it.body?.string().orEmpty()) }
    }

    fun postForm(
        rawUrl: String,
        fields: Map<String, String>,
        headers: Map<String, String> = emptyMap(),
    ): CampusHttpResponse {
        val form = FormBody.Builder().apply { fields.forEach { (k, v) -> add(k, v) } }.build()
        val request = request(rawUrl, headers).post(form).build()
        return follow(request, client).use { it.metadata(it.body?.string().orEmpty()) }
    }

    private fun request(rawUrl: String, headers: Map<String, String>) =
        Request.Builder().url(CampusDomainGuard.assertAllowed(rawUrl)).apply {
            header("User-Agent", DESKTOP_UA)
            // 原仓 http.ts:50-57 默认请求头；调用方 headers 可覆盖同名项。
            header("Accept", "text/html,application/xhtml+xml,application/json;q=0.9,*/*;q=0.8")
            header("Accept-Language", "zh-CN,zh;q=0.9")
            headers.forEach { (name, value) -> header(name, value) }
        }

    private fun <T> executeGet(request: Request, timeoutMs: Long, decode: (Response) -> T): T {
        val timedClient = if (timeoutMs == 15_000L) client else
            client.newBuilder().readTimeout(timeoutMs, TimeUnit.MILLISECONDS).build()
        try {
            return follow(request, timedClient).use(decode)
        } catch (e: IOException) {
            if (!canRetry(e)) throw e
        }
        pauseBeforeRetry()
        return follow(request, timedClient).use(decode)
    }

    private fun follow(first: Request, timedClient: OkHttpClient): Response {
        var current = first
        for (hop in 0..9) {
            val response = timedClient.newCall(current).execute()
            val location = response.header("Location")
            if (!response.isRedirect || location == null) return response
            val responseCode = response.code
            response.close()
            current = nextRequest(current, responseCode, location)
        }
        throw ProtocolException("校园服务重定向次数过多")
    }

    private fun canRetry(error: IOException): Boolean =
        error !is BlockedCampusRedirect && error !is SSLException && error !is ProtocolException &&
            (error !is InterruptedIOException || error is java.net.SocketTimeoutException) &&
            !error.message.equals("Canceled", ignoreCase = true)

    private fun nextRequest(current: Request, responseCode: Int, location: String): Request {
        val destination = current.url.resolve(location)
            ?: throw ProtocolException("校园服务返回无效重定向")
        if (!CampusDomainGuard.isAllowedUrl(destination)) {
            throw BlockedCampusRedirect()
        }
        val sameOrigin = current.url.host == destination.host && current.url.port == destination.port &&
            current.url.scheme == destination.scheme
        val preserveMethod = responseCode == 307 || responseCode == 308
        if (preserveMethod && current.body != null && !sameOrigin) {
            throw BlockedCampusRedirect()
        }
        val next = if (sameOrigin) {
            current.newBuilder().removeHeader("Cookie")
        } else {
            Request.Builder()
                .header("User-Agent", DESKTOP_UA)
                .also { builder -> current.header("Accept")?.let { builder.header("Accept", it) } }
        }
        next.url(destination).removeHeader("Referer")
        if (!preserveMethod && current.method !in setOf("GET", "HEAD")) {
            next.get().removeHeader("Content-Type").removeHeader("Content-Length")
        }
        return next.build()
    }

    private fun Response.metadata(text: String) = CampusHttpResponse(
        status = code,
        finalUrl = request.url.toString(),
        body = text,
        headers = headers.toMultimap().mapValues { it.value.joinToString(", ") },
    )

    private class BlockedCampusRedirect : IOException("安全策略已拦截不受信任的校园服务跳转")

    companion object {
        private val REDIRECT_CODES = setOf(300, 301, 302, 303, 307, 308)
        const val DESKTOP_UA =
            "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/133.0.0.0 Safari/537.36"

        fun forTests(
            cookieJar: CampusCookieJar = CampusCookieJar(),
            builder: OkHttpClient.Builder,
            pauseBeforeRetry: () -> Unit = {},
        ): CampusHttpClient = CampusHttpClient(cookieJar, builder, pauseBeforeRetry)
    }
}
