package top.qianze.campus.core.network

import kotlinx.serialization.json.Json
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
import okhttp3.OkHttpClient
import okhttp3.Request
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
        if (url.scheme != "https" && url.scheme != "http") return false
        return host == "haust.edu.cn" ||
            host.endsWith(".haust.edu.cn") ||
            host == "chaoxing.com" ||
            host.endsWith(".chaoxing.com") ||
            host == "xueyinonline.com" ||
            host.endsWith(".xueyinonline.com")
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
        val out = mutableListOf<Cookie>()
        val expired = mutableListOf<String>()
        for ((k, c) in store) {
            if (c.expiresAt <= now) {
                expired.add(k)
            } else if (c.matches(url)) {
                out.add(c)
            }
        }
        expired.forEach { store.remove(it) }
        return out
    }

    /** 从 Android WebView `CookieManager.getCookie(url)` 导入同域 Cookie。 */
    fun importHeader(rawUrl: String, cookieHeader: String?) {
        if (cookieHeader.isNullOrBlank()) return
        val url = runCatching { CampusDomainGuard.assertAllowed(rawUrl) }.getOrNull() ?: return
        val pairs = cookieHeader.split(';').map { it.trim() }.filter { '=' in it }
        var changed = false
        for (pair in pairs) {
            val idx = pair.indexOf('=')
            val name = pair.substring(0, idx).trim()
            val value = pair.substring(idx + 1).trim()
            if (name.isEmpty()) continue
            val cookie = Cookie.Builder()
                .name(name)
                .value(value)
                .domain(url.host)
                .path("/")
                .expiresAt(System.currentTimeMillis() + 7L * 24 * 3600 * 1000)
                .build()
            store[cookieKey(cookie)] = cookie
            changed = true
        }
        if (changed) onChanged?.invoke(exportJson())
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
class CampusHttpClient(
    val cookieJar: CampusCookieJar = CampusCookieJar(),
) {
    private val client = OkHttpClient.Builder()
        .cookieJar(cookieJar)
        .connectTimeout(12, TimeUnit.SECONDS)
        .readTimeout(20, TimeUnit.SECONDS)
        .writeTimeout(15, TimeUnit.SECONDS)
        .followRedirects(true)
        .followSslRedirects(true)
        .addInterceptor { chain ->
            val req = chain.request()
            if (!CampusDomainGuard.isAllowedUrl(req.url)) {
                throw IOException("安全策略已拦截非校内/学习通域名: ${req.url.host}")
            }
            val withUa = req.newBuilder()
                .header("User-Agent", DESKTOP_UA)
                .build()
            chain.proceed(withUa)
        }
        .build()

    fun get(
        rawUrl: String,
        headers: Map<String, String> = emptyMap(),
        timeoutMs: Long = 15_000L,
    ): CampusHttpResponse {
        val url = CampusDomainGuard.assertAllowed(rawUrl)
        val req = Request.Builder().url(url).apply {
            headers.forEach { (k, v) -> header(k, v) }
        }.get().build()
        val callClient = if (timeoutMs == 15_000L) client else {
            client.newBuilder().readTimeout(timeoutMs, TimeUnit.MILLISECONDS).build()
        }
        return callClient.newCall(req).execute().use { resp ->
            val map = resp.headers.toMultimap().mapValues { it.value.joinToString(", ") }
            CampusHttpResponse(
                status = resp.code,
                finalUrl = resp.request.url.toString(),
                body = resp.body?.string().orEmpty(),
                headers = map,
            )
        }
    }

    /**
     * 二进制 GET（N-01 通知正文图片）：与 [get] 同一台 OkHttp 客户端与同一道域名门禁，
     * 返回 `(响应头, 字节)`；只允许白名单域名，未做任何缓存落盘。
     */
    fun getBytes(
        rawUrl: String,
        headers: Map<String, String> = emptyMap(),
        timeoutMs: Long = 10_000L,
    ): Pair<CampusHttpResponse, ByteArray> {
        val url = CampusDomainGuard.assertAllowed(rawUrl)
        val req = Request.Builder().url(url).apply {
            headers.forEach { (k, v) -> header(k, v) }
        }.get().build()
        val callClient = if (timeoutMs == 15_000L) client else {
            client.newBuilder().readTimeout(timeoutMs, TimeUnit.MILLISECONDS).build()
        }
        return callClient.newCall(req).execute().use { resp ->
            val map = resp.headers.toMultimap().mapValues { it.value.joinToString(", ") }
            val meta = CampusHttpResponse(
                status = resp.code,
                finalUrl = resp.request.url.toString(),
                body = "",
                headers = map,
            )
            val body = resp.body?.bytes() ?: ByteArray(0)
            meta to body
        }
    }

    fun postForm(
        rawUrl: String,
        fields: Map<String, String>,
        headers: Map<String, String> = emptyMap(),
    ): CampusHttpResponse {
        val url = CampusDomainGuard.assertAllowed(rawUrl)
        val form = FormBody.Builder().apply {
            fields.forEach { (k, v) -> add(k, v) }
        }.build()
        val req = Request.Builder().url(url).apply {
            headers.forEach { (k, v) -> header(k, v) }
        }.post(form).build()
        return client.newCall(req).execute().use { resp ->
            val map = resp.headers.toMultimap().mapValues { it.value.joinToString(", ") }
            CampusHttpResponse(
                status = resp.code,
                finalUrl = resp.request.url.toString(),
                body = resp.body?.string().orEmpty(),
                headers = map,
            )
        }
    }

    companion object {
        const val DESKTOP_UA =
            "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36"
    }
}
