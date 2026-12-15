package cn.edu.haust.campusassistant.core.network

import android.os.Build
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.Interceptor
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import java.io.IOException
import java.util.UUID
import java.util.concurrent.TimeUnit

class HttpFailure(
    val status: Int,
    val code: String,
    val userMessage: String = "",
    val retryAfterSec: Int? = null,
) : IOException(if (userMessage.isNotBlank()) userMessage else "HTTP $status $code")

private val jsonType = "application/json".toMediaType()
private val tokenPattern = Regex("cc_dev_[A-Za-z0-9_-]{43}")

private data class ErrorMeta(val code: String, val message: String)

private fun Response.parseErrorMeta(): ErrorMeta = runCatching {
    val obj = Json.parseToJsonElement(peekBody(4096).string()).jsonObject
    ErrorMeta(
        code = obj["code"]?.jsonPrimitive?.contentOrNull.orEmpty(),
        message = obj["error"]?.jsonPrimitive?.contentOrNull.orEmpty(),
    )
}.getOrElse { ErrorMeta("", "") }

private fun safeDeviceModel(): String = runCatching {
    Build.MODEL.orEmpty().trim().take(128)
}.getOrDefault("")

/**
 * 匿名设备身份拦截器（ADR-005 / ADR-006）：
 * - 首次调用自动生成并持久化 UUIDv4 `device_uid`，向 `/api/v1/devices/register` 注册并保存 `cc_dev_` 令牌；
 * - 遇到 `401 DEVICE_INVALID` / `DEVICE_TOKEN_REQUIRED` 时重注册并至多重试 1 次；
 * - 遇到 `401 DEVICE_REVOKED` 视为终态，不自动重试、不静默生成新设备绕过封禁；
 * - 严禁向非 `charge.qianze.top`（或指定充电服务 base）附加 `cc_dev_` 令牌。
 */
class DeviceAuthInterceptor(
    private val base: HttpUrl,
    private val read: () -> String?,
    private val save: (String?) -> Unit,
    private val readUid: () -> String? = { null },
    private val saveUid: (String?) -> Unit = {},
    private val appVersion: String = "0.1.0",
) : Interceptor {
    private val registration = OkHttpClient.Builder()
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(15, TimeUnit.SECONDS)
        .followRedirects(false)
        .build()

    @Synchronized
    private fun ensureUid(forceNew: Boolean): String {
        val current = readUid()?.takeIf { it.isNotBlank() }
        if (current != null && !forceNew) return current
        val fresh = UUID.randomUUID().toString().lowercase()
        saveUid(fresh)
        return fresh
    }

    @Synchronized
    private fun credential(invalid: String? = null): String {
        val old = read()
        if (old != null && old != invalid) return old
        val rotatedAfterFailure = invalid != null
        if (rotatedAfterFailure) {
            save(null)
        }
        val uid = ensureUid(forceNew = rotatedAfterFailure)
        val body = buildJsonObject {
            put("platform", "android")
            put("deviceUid", uid)
            put("appVersion", appVersion)
            val model = safeDeviceModel()
            if (model.isNotBlank()) put("deviceModel", model)
        }
        val request = Request.Builder()
            .url(base.resolve("devices/register")!!)
            .post(body.toString().toRequestBody(jsonType))
            .build()
        return registration.newCall(request).execute().use { response ->
            if (!response.isSuccessful) {
                val meta = response.parseErrorMeta()
                throw HttpFailure(
                    status = response.code,
                    code = meta.code,
                    userMessage = meta.message,
                    retryAfterSec = response.header("Retry-After")?.toIntOrNull(),
                )
            }
            val token = Json.parseToJsonElement(response.body!!.string())
                .jsonObject["deviceToken"]?.jsonPrimitive?.contentOrNull
            if (token == null || !tokenPattern.matches(token)) {
                throw IOException("设备注册响应无效")
            }
            save(token)
            token
        }
    }

    override fun intercept(chain: Interceptor.Chain): Response {
        val request = chain.request()
        val url = request.url
        if (url.scheme != base.scheme || url.host != base.host || url.port != base.port ||
            !url.encodedPath.startsWith(base.encodedPath)
        ) {
            throw IOException("非充电服务地址")
        }
        fun attempt(token: String) =
            chain.proceed(request.newBuilder().header("Authorization", "Bearer $token").build())

        val token = credential()
        val first = attempt(token)
        if (first.code != 401) return first
        val meta = first.parseErrorMeta()
        if (meta.code !in setOf("DEVICE_INVALID", "DEVICE_TOKEN_REQUIRED")) return first
        first.close()
        return attempt(credential(token))
    }
}

class ChargeApi(
    url: String,
    private val read: () -> String?,
    private val save: (String?) -> Unit,
    readUid: () -> String? = { null },
    private val saveUid: (String?) -> Unit = {},
    appVersion: String = "0.1.0",
) {
    private val base = url.toHttpUrl()
    private val http = OkHttpClient.Builder()
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(20, TimeUnit.SECONDS)
        .followRedirects(false)
        .addInterceptor(DeviceAuthInterceptor(base, read, save, readUid, saveUid, appVersion))
        .build()

    fun call(
        path: String,
        method: String = "GET",
        body: JsonObject? = null,
        query: Map<String, String> = emptyMap(),
    ): JsonObject {
        val url = base.newBuilder().apply {
            path.split('/').filter { it.isNotEmpty() }.forEach { addPathSegment(it) }
            query.forEach { (k, v) -> addQueryParameter(k, v) }
        }.build()
        val reqBody = when {
            body != null -> body.toString().toRequestBody(jsonType)
            method == "POST" || method == "PUT" -> "{}".toRequestBody(jsonType)
            else -> null
        }
        val req = Request.Builder().url(url).method(method, reqBody).build()
        return http.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) {
                val meta = resp.parseErrorMeta()
                throw HttpFailure(
                    status = resp.code,
                    code = meta.code,
                    userMessage = meta.message,
                    retryAfterSec = resp.header("Retry-After")?.toIntOrNull(),
                )
            }
            val raw = resp.body?.string().orEmpty().ifBlank { "{}" }
            Json.parseToJsonElement(raw).jsonObject
        }
    }

    fun fetchConfig(): JsonObject = call("app/config")

    /** 主动轮换设备令牌（不更换 device_uid）。 */
    fun rotateToken(): String {
        val resp = call("devices/refresh", "POST", buildJsonObject {})
        val next = resp["deviceToken"]?.jsonPrimitive?.contentOrNull
            ?: throw IOException("刷新令牌响应无效")
        if (!tokenPattern.matches(next)) throw IOException("刷新令牌格式无效")
        save(next)
        return next
    }

    /** 主动吊销当前匿名设备并清理本地凭据。 */
    fun revokeCurrent() {
        runCatching { call("devices/current", "DELETE") }
        save(null)
        saveUid(null)
    }

    fun hasDeviceToken(): Boolean = !read().isNullOrBlank()
}
