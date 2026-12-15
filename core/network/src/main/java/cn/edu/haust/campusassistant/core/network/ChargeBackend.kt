package cn.edu.haust.campusassistant.core.network

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.add
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.util.UUID
import java.util.concurrent.TimeUnit

/** 充电后端错误：`status` + 后端机器码 `code` + 中文 `userMessage`。 */
class ChargeApiError(
    message: String,
    val status: Int,
    val code: String,
    val retryAfterSec: Int? = null,
) : Exception(message)

/**
 * 自建充电后端客户端 —— 逐条翻译 `charge-backend.ts`（v0.3.5）。
 *
 * ## 与 [ChargeApi] 的分工
 * [ChargeApi] 是早期「只读列表 + 设备注册」的简版；本类补齐参考站的完整语义：
 * - **吊销终态持久化**：401/403 `DEVICE_REVOKED` 后写入 [Revoked]，重启也不自动注册新设备；
 * - **冷却**：429 读取 `Retry-After`（缺省 60s），冷却期内直接失败、不打网络；
 * - **401 换发只重试一次**：`DEVICE_TOKEN_REQUIRED` / `DEVICE_INVALID` 清令牌、换新 UID 重注册，
 *   且晚到的旧响应不能清掉新凭证；
 * - **并发去重**：多个页面同时首启只注册一次（Mutex + 单次加载）。
 *
 * ## 红线
 * - 只允许访问构造时给定的充电服务 origin（`charge.qianze.top`），
 *   设备令牌绝不附加到其他域名（CONTRACT §4 / AGENTS §6.3）；
 * - 插口号原样透传，不解析成数字、不补零、不递增（CONTRACT §4.1）；
 * - 订阅 body 字段名与 Go 结构体一致（大写 `Key`/`AreaID`/`StationIDs`），
 *   收藏 body 小写（`key`/`areaId`/`stationIds`）—— 两处 handler 不同，不能统一。
 */
class ChargeBackend(
    baseUrl: String,
    private val store: DeviceStore,
    private val platform: String = "android",
    private val appVersion: String = "0.1.0",
    private val deviceModel: String = "",
    private val clientSource: String = "kexiaomiao-$platform",
    private val visitorId: () -> String? = { null },
    private val now: () -> Long = { System.currentTimeMillis() },
    private val http: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(20, TimeUnit.SECONDS)
        .followRedirects(false)
        .build(),
    private val statisticsAllowed: () -> Boolean = { true },
) {
    /** 设备凭据存储抽口（生产 = Vault，测试 = 内存）。 */
    interface DeviceStore {
        suspend fun load(): StoredDevice?
        suspend fun save(value: StoredDevice)
        suspend fun clear()
    }

    /** #10 回归：读取已持久化令牌时，区分「从未注册」与「已吊销」。 */
    sealed interface StoredToken {
        data class Active(val token: String) : StoredToken
        data object Revoked : StoredToken
        data object None : StoredToken
    }

    /**
     * 只读检查本机是否已有可用设备令牌，**绝不触发注册**（#10 / F-10）。
     *
     * 参考端 `ChargeNotifyWorker` 在 `no_token` 时直接结束本轮、`revoked` 时停轮询，
     * 都不注册新匿名设备；Kotlin 的 `ChargeStore.pollPending()` 走 `authed` 会在无令牌时
     * 静默注册新设备，违反参考语义。后台 Worker 轮询前必须先问本方法。
     */
    suspend fun peekStoredToken(): StoredToken {
        ensureLoaded()
        if (revoked) return StoredToken.Revoked
        val saved = store.load()
        return when (saved) {
            is Revoked -> StoredToken.Revoked
            is Credential -> StoredToken.Active(saved.token)
            null -> {
                val current = credential
                if (current != null) StoredToken.Active(current.token) else StoredToken.None
            }
        }
    }

    sealed interface StoredDevice

    /** 已激活设备凭证。 */
    data class Credential(
        val token: String,
        val uid: String,
        val userId: Long? = null,
        val expiresAt: String? = null,
    ) : StoredDevice

    /** 已吊销终态（重启后仍不注册）。 */
    data object Revoked : StoredDevice

    data class DeviceState(
        val activated: Boolean,
        val revoked: Boolean,
        val userId: Long?,
        val expiresAt: String?,
    )

    /** 站点列表（`items` 保持后端原始 JSON，插口号不做任何转换）。 */
    data class StationList(
        val ageSec: Int?,
        val cachedAt: String?,
        val stale: Boolean,
        val syncedAt: String?,
        val total: Int,
        val totalPorts: Int,
        val freePorts: Int,
        val chargingPorts: Int,
        val items: List<JsonObject>,
    )

    /** 站点详情。 */
    data class SiteDetail(
        val name: String,
        val provider: String,
        val totalPorts: Int,
        val freePorts: Int,
        val chargingPorts: Int,
        val generatedAt: String?,
        val devices: List<JsonObject>,
    )

    data class TrackResult(val ok: Boolean, val accepted: Int?, val skipped: Boolean)

    private val base: HttpUrl = baseUrl.toHttpUrl()
    private val mediaType = "application/json".toMediaType()

    private var credential: Credential? = null
    private var revoked = false
    private var loaded = false
    private var cooldownUntil = 0L
    private val loadMutex = Mutex()
    private val changeMutex = Mutex()

    private fun clientUa(): String {
        val label = when (platform) {
            "ios" -> "iOS"
            "harmony" -> "HarmonyOS"
            else -> "Android"
        }
        return "KeXiaoMiao/$appVersion ($label)"
    }

    private suspend fun ensureLoaded() {
        if (loaded) return
        loadMutex.withLock {
            if (loaded) return
            when (val saved = store.load()) {
                is Revoked -> revoked = true
                is Credential -> credential = saved
                null -> Unit
            }
            loaded = true
        }
    }

    private fun checkState() {
        if (revoked) throw ChargeApiError("设备授权已被吊销", 401, "DEVICE_REVOKED")
        val until = cooldownUntil
        if (until > now()) {
            val retry = maxOf(1L, ((until - now()) + 999) / 1000).toInt()
            throw ChargeApiError("请求过于频繁，请 $retry 秒后再试", 429, "DEVICE_RATE_LIMITED", retry)
        }
    }

    private enum class HttpMethod { GET, POST, DELETE }

    private data class HttpResponse(
        val status: Int,
        val headers: Map<String, String>,
        val body: JsonElement?,
    )

    private fun errorMeta(body: JsonElement?): Pair<String, String> {
        val obj = body as? JsonObject ?: return "" to ""
        val code = (obj["code"] as? JsonPrimitive)?.contentOrNull.orEmpty()
        val message = (obj["error"] as? JsonPrimitive)?.contentOrNull.orEmpty()
        return code to message
    }

    private fun readResponse(response: okhttp3.Response): HttpResponse {
        val raw = response.body?.string().orEmpty()
        val headers = LinkedHashMap<String, String>()
        for ((name, value) in response.headers) headers[name.lowercase()] = value
        return HttpResponse(
            status = response.code, headers = headers,
            body = raw.takeIf(String::isNotBlank)?.let { body ->
                runCatching { Json.parseToJsonElement(body) }.getOrNull()
            },
        )
    }

    private suspend fun awaitStatisticsResponse(call: okhttp3.Call): HttpResponse = suspendCancellableCoroutine { waiter ->
        waiter.invokeOnCancellation { call.cancel() }
        if (!statisticsAllowed()) {
            call.cancel()
            waiter.resume(HttpResponse(200, emptyMap(), buildJsonObject { put("skipped", true) }))
            return@suspendCancellableCoroutine
        }
        if (!waiter.isActive) return@suspendCancellableCoroutine
        call.enqueue(object : okhttp3.Callback {
            override fun onFailure(call: okhttp3.Call, e: java.io.IOException) {
                if (waiter.isActive) waiter.resumeWithException(e)
            }

            override fun onResponse(call: okhttp3.Call, response: okhttp3.Response) {
                response.use {
                    if (!waiter.isActive) return
                    val decoded = runCatching { readResponse(response) }
                    decoded.fold(waiter::resume, waiter::resumeWithException)
                }
            }
        })
    }

    private suspend fun request(
        method: HttpMethod,
        path: String,
        body: JsonObject? = null,
        auth: Boolean = true,
        query: Map<String, String?> = emptyMap(),
        headers: Map<String, String> = emptyMap(),
        timeoutMs: Long = 20_000,
    ): JsonElement {
        checkState()
        val sent = credential
        val urlBuilder = base.newBuilder()
        path.split('/').filter { it.isNotEmpty() }.forEach { urlBuilder.addPathSegment(it) }
        query.forEach { (k, v) -> if (!v.isNullOrEmpty()) urlBuilder.addQueryParameter(k, v) }
        val reqBuilder = Request.Builder().url(urlBuilder.build())
        reqBuilder.header("Accept", "application/json")
        reqBuilder.header("User-Agent", clientUa())
        reqBuilder.header("X-Client-Source", clientSource)
        if (statisticsAllowed()) {
            visitorId()?.trim()?.takeIf { it.isNotEmpty() }?.let { reqBuilder.header("X-Visitor", it.take(64)) }
        }
        headers.forEach { (k, v) -> if (v.isNotEmpty()) reqBuilder.header(k, v) }
        if (auth) {
            val token = sent?.token ?: throw ChargeApiError("设备尚未激活", 401, "DEVICE_TOKEN_REQUIRED")
            reqBuilder.header("Authorization", "Bearer $token")
        }
        if (body != null) reqBuilder.header("Content-Type", "application/json")
        reqBuilder.method(method.name, body?.toString()?.toRequestBody(mediaType))

        val client = if (timeoutMs == 20_000L) http else http.newBuilder()
            .readTimeout(timeoutMs, TimeUnit.MILLISECONDS)
            .build()
        val call = client.newCall(reqBuilder.build())
        val response = if (path == "/events") {
            awaitStatisticsResponse(call)
        } else withContext(Dispatchers.IO) {
            call.execute().use(::readResponse)
        }
        if (response.status in 200..299) {
            if (sent !== credential || revoked) {
                throw ChargeApiError("充电设备状态已变更，请刷新", 409, "DEVICE_STATE_CHANGED")
            }
            return response.body ?: JsonObject(emptyMap())
        }
        val (code, message) = errorMeta(response.body)
        var retryAfter: Int? = null
        if (response.status == 429) {
            val raw = response.headers["retry-after"]?.trim()?.toIntOrNull()
            retryAfter = raw?.takeIf { it > 0 } ?: 60
            cooldownUntil = now() + retryAfter * 1000L
        }
        // 轮换后，旧令牌晚到的响应不能吊销新凭证。
        if ((response.status == 401 || response.status == 403) && code == "DEVICE_REVOKED" &&
            !revoked && (credential == null || credential == sent)
        ) {
            revoked = true
            credential = null
            store.save(Revoked)
        }
        throw ChargeApiError(
            message.ifBlank { "请求失败（HTTP ${response.status}）" },
            response.status,
            code,
            retryAfter,
        )
    }

    private fun invalidResponse(label: String): Nothing =
        throw ChargeApiError("${label}数据格式异常，请稍后重试", 502, "INVALID_RESPONSE")

    private suspend fun saveCredential(uid: String, data: JsonElement) {
        val obj = data as? JsonObject ?: invalidResponse("设备凭证")
        val token = (obj["deviceToken"] as? JsonPrimitive)?.contentOrNull?.takeIf { it.isNotBlank() }
            ?: invalidResponse("设备凭证")
        val next = Credential(
            token = token,
            uid = uid,
            userId = (obj["userId"] as? JsonPrimitive)?.contentOrNull?.toLongOrNull() ?: credential?.userId,
            expiresAt = (obj["expiresAt"] as? JsonPrimitive)?.contentOrNull ?: credential?.expiresAt,
        )
        store.save(next)
        if (revoked) {
            store.save(Revoked)
            throw ChargeApiError("设备授权已被吊销", 401, "DEVICE_REVOKED")
        }
        credential = next
    }

    private suspend fun register() {
        val uid = UUID.randomUUID().toString().lowercase()
        val data = request(
            HttpMethod.POST,
            "/devices/register",
            body = buildJsonObject {
                put("deviceUid", uid)
                put("platform", platform)
                put("deviceModel", deviceModel.take(128))
                put("appVersion", appVersion.take(32))
            },
            auth = false,
        )
        saveCredential(uid, data)
    }

    private fun readList(
        root: JsonElement?,
        field: String,
        label: String,
        valid: (JsonObject) -> Boolean,
    ): List<JsonObject> {
        val array = ((root as? JsonObject)?.get(field) as? JsonArray) ?: invalidResponse(label)
        val out = ArrayList<JsonObject>(array.size)
        for (el in array) {
            val obj = el as? JsonObject ?: invalidResponse(label)
            if (!valid(obj)) invalidResponse(label)
            out.add(obj)
        }
        return out
    }

    /** 读取设备插口数组：缺省或 null 视为 `[]`，非数组（对象/字符串）视为响应异常。 */
    private fun readConnectors(device: JsonObject): List<JsonObject> {
        val value = device["connectors"] ?: return emptyList()
        if (value is JsonNull) return emptyList()
        val array = value as? JsonArray ?: invalidResponse("插口")
        val out = ArrayList<JsonObject>(array.size)
        for (el in array) {
            val obj = el as? JsonObject ?: invalidResponse("插口")
            if (obj["connectorId"] == null || obj["connectorId"] is JsonNull) invalidResponse("插口")
            out.add(obj)
        }
        return out
    }

    private fun str(obj: JsonObject, key: String): String? =
        (obj[key] as? JsonPrimitive)?.contentOrNull

    private fun int(obj: JsonObject, key: String): Int = str(obj, key)?.toIntOrNull() ?: 0

    /**
     * 统一鉴权请求：
     * 1. 确保已加载本地凭证；无凭证时串行注册（并发只注册一次）；
     * 2. 401 `DEVICE_TOKEN_REQUIRED` / `DEVICE_INVALID` → 清令牌、换新 UID 重注册，**至多 1 次**；
     * 3. 吊销 / 冷却等终态直接抛出。
     */
    private suspend fun <T> authed(retried: Boolean = false, run: suspend () -> T): T {
        ensureLoaded()
        checkState()
        if (credential == null) {
            changeMutex.withLock {
                if (!revoked && credential == null) register()
            }
        }
        val sent = credential
        try {
            return run()
        } catch (e: ChargeApiError) {
            if (retried || revoked || e.status != 401 || e.code !in REREGISTER_CODES) throw e
            // 只有当前凭证的首个 401 才能发起换发；晚到的旧 401 不能清掉新凭证。
            if (credential == sent) {
                changeMutex.withLock {
                    if (!revoked && credential == sent) {
                        credential = null
                        store.clear()
                        register()
                    }
                }
            }
            return authed(retried = true, run = run)
        }
    }

    // ── 站点 ────────────────────────────────────────────────────────────

    suspend fun fetchStations(
        slim: Boolean = false,
        onlyFree: Boolean = false,
        provider: String? = null,
        poll: Boolean = false,
    ): StationList = authed {
        val data = request(
            HttpMethod.GET,
            "/stations",
            query = linkedMapOf(
                "slim" to if (slim) "1" else null,
                "onlyFree" to if (onlyFree) "true" else null,
                "provider" to provider,
                "poll" to if (poll) "1" else null,
            ),
            headers = if (poll) mapOf("X-Poll" to "1") else emptyMap(),
        )
        val obj = data as? JsonObject ?: invalidResponse("站点")
        val items = readList(data, "items", "站点") { str(it, "stationId").orEmpty().isNotEmpty() }
        StationList(
            ageSec = str(obj, "ageSec")?.toIntOrNull(),
            cachedAt = str(obj, "cachedAt"),
            stale = booleanOf(obj["stale"]),
            syncedAt = str(obj, "syncedAt"),
            total = int(obj, "total"),
            totalPorts = int(obj, "totalPorts"),
            freePorts = int(obj, "freePorts"),
            chargingPorts = int(obj, "chargingPorts"),
            items = items,
        )
    }

    suspend fun fetchSiteDetail(
        name: String,
        provider: String,
        poll: Boolean = false,
    ): SiteDetail = authed {
        val data = request(
            HttpMethod.GET,
            "/site",
            query = linkedMapOf("name" to name, "provider" to provider, "poll" to if (poll) "1" else null),
            headers = if (poll) mapOf("X-Poll" to "1") else emptyMap(),
        )
        val obj = data as? JsonObject ?: invalidResponse("站点详情")
        val devices = readList(data, "devices", "设备") { str(it, "stationId").orEmpty().isNotEmpty() }
        val normalized = devices.map { device ->
            val connectors = readConnectors(device)
            JsonObject(device + ("connectors" to JsonArray(connectors)))
        }
        SiteDetail(
            name = str(obj, "name") ?: name,
            provider = str(obj, "provider") ?: provider,
            totalPorts = int(obj, "totalPorts"),
            freePorts = int(obj, "freePorts"),
            chargingPorts = int(obj, "chargingPorts"),
            generatedAt = str(obj, "generatedAt"),
            devices = normalized,
        )
    }

    // ── 收藏 ────────────────────────────────────────────────────────────

    suspend fun listFavorites(): List<JsonObject> = authed {
        val data = request(HttpMethod.GET, "/favorites")
        readList(data, "items", "收藏") { str(it, "key").orEmpty().isNotEmpty() }
    }

    suspend fun addFavorite(
        key: String,
        provider: String,
        name: String,
        areaId: String = "",
        providerName: String = "",
        stationIds: List<String> = emptyList(),
    ): Boolean = authed {
        val data = request(
            HttpMethod.POST,
            "/favorites",
            body = buildJsonObject {
                put("key", key)
                put("provider", provider)
                put("providerName", providerName)
                put("name", name)
                put("areaId", areaId)
                put("stationIds", buildJsonArray { stationIds.forEach { add(JsonPrimitive(it)) } })
            },
        )
        (data as? JsonObject)?.get("ok")?.let { booleanOf(it) } ?: false
    }

    suspend fun removeFavorite(favKey: String): Boolean = authed {
        val data = request(HttpMethod.DELETE, "/favorites", query = mapOf("key" to favKey))
        (data as? JsonObject)?.get("ok")?.let { booleanOf(it) } ?: false
    }

    // ── 提醒订阅 ────────────────────────────────────────────────────────

    suspend fun listNotifySubs(): List<JsonObject> = authed {
        val data = request(HttpMethod.GET, "/notify/subscriptions")
        readList(data, "items", "提醒订阅") { str(it, "favKey").orEmpty().isNotEmpty() }
    }

    /**
     * 新增提醒订阅。body 字段名必须大写 —— Go 端结构体是 `Key/Provider/Name/AreaID/...`，
     * 按小写发送会被当成零值（`addFavorite` 用小写是另一条 handler，别混用）。
     */
    suspend fun addNotifySub(
        key: String,
        provider: String,
        name: String,
        areaId: String = "",
        kind: String = "station",
        stationId: String? = null,
        connectorId: String? = null,
        stationIds: List<String> = emptyList(),
        threshold: Int = 1,
    ): JsonElement? = authed {
        val data = request(
            HttpMethod.POST,
            "/notify/subscriptions",
            body = buildJsonObject {
                put("Key", key)
                put("Provider", provider)
                put("Name", name)
                put("AreaID", areaId)
                put("Kind", kind)
                put("StationID", stationId.orEmpty())
                put("ConnectorID", connectorId.orEmpty())
                put("StationIDs", buildJsonArray { stationIds.forEach { add(JsonPrimitive(it)) } })
                put("Threshold", threshold)
            },
        )
        (data as? JsonObject)?.get("item")
    }

    suspend fun removeNotifySub(favKey: String): Boolean = authed {
        val data = request(HttpMethod.DELETE, "/notify/subscriptions", query = mapOf("key" to favKey))
        (data as? JsonObject)?.get("ok")?.let { booleanOf(it) } ?: false
    }

    suspend fun pollNotifyPending(): List<JsonObject> = authed {
        val data = request(HttpMethod.GET, "/notify/pending")
        readList(data, "items", "待处理提醒") { item ->
            val id = str(item, "id")
            val numeric = id?.toDoubleOrNull()
            numeric != null && numeric > 0 && numeric % 1.0 == 0.0
        }
    }

    /** 仅确认成功投递的事件；过滤非正数、去重、至多 100 条。 */
    suspend fun ackNotifyEvents(ids: List<Long>) {
        val clean = ids.filter { it > 0 }.distinct().take(100)
        if (clean.isEmpty()) return
        authed {
            request(
                HttpMethod.POST,
                "/notify/pending/ack",
                body = buildJsonObject { put("ids", buildJsonArray { clean.forEach { add(JsonPrimitive(it)) } }) },
            )
        }
    }

    // ── 设备身份 ────────────────────────────────────────────────────────

    suspend fun rotateDeviceToken() {
        ensureLoaded()
        changeMutex.withLock {
            checkState()
            val current = credential ?: throw ChargeApiError("设备尚未激活", 401, "DEVICE_TOKEN_REQUIRED")
            val data = request(HttpMethod.POST, "/devices/refresh", body = buildJsonObject { })
            saveCredential(current.uid, data)
        }
    }

    /** 吊销当前设备；网络失败时保留本地凭证（绝不注册其他设备再注销）。 */
    suspend fun revokeDevice() {
        ensureLoaded()
        changeMutex.withLock {
            val result = request(HttpMethod.DELETE, "/devices/current")
            // 参考语义：空响应视为成功；只有明确 ok=false 或非对象响应才失败。
            if (result !is JsonObject || (result["ok"] != null && booleanOf(result["ok"]) == false)) {
                throw ChargeApiError("设备注销失败，请稍后重试", 502, "REVOKE_FAILED")
            }
            credential = null
            revoked = true
            // 参考实现：主动注销成功后 store.clear()（重启后是「新设备」而非「已吊销」；
            // 吊销终态只用于服务端主动返回 DEVICE_REVOKED 的场景）。
            store.clear()
        }
    }

    suspend fun deviceState(): DeviceState {
        ensureLoaded()
        // 与参考一致：若有进行中的设备变更（首次注册 / 换发 / 注销），先等它结束再判断状态，
        // 否则并发首启时读到的是「注册前」的旧状态。
        changeMutex.withLock { }
        return DeviceState(
            activated = credential != null && !revoked,
            revoked = revoked,
            userId = credential?.userId,
            expiresAt = credential?.expiresAt,
        )
    }

    suspend fun appConfig(): JsonElement = authed { request(HttpMethod.GET, "/app/config") }

    suspend fun trackEvents(payload: JsonObject): TrackResult {
        if (!statisticsAllowed()) return TrackResult(ok = false, accepted = null, skipped = true)
        return authed {
            if (!statisticsAllowed()) return@authed TrackResult(ok = false, accepted = null, skipped = true)
            val data = request(HttpMethod.POST, "/events", body = payload, timeoutMs = 8_000)
            val obj = data as? JsonObject
            TrackResult(
                ok = obj?.get("ok")?.let { booleanOf(it) } ?: false,
                accepted = str(obj ?: JsonObject(emptyMap()), "accepted")?.toIntOrNull(),
                skipped = obj?.get("skipped")?.let { booleanOf(it) } ?: false,
            )
        }
    }

    /**
     * 解析 JSON 布尔值。
     *
     * 注意不能写成 `prim.booleanOrNull ?: prim.contentOrNull == "true"` ——
     * Kotlin 里 `?:` 的优先级高于 `==`，会被解析成 `(x ?: y) == "true"`，
     * 结果是 `true == "true"` → false。必须显式分支。
     */
    private fun booleanOf(el: JsonElement?): Boolean {
        val prim = el as? JsonPrimitive ?: return false
        prim.booleanOrNull?.let { return it }
        return prim.contentOrNull == "true"
    }

    companion object {
        private val REREGISTER_CODES = setOf("DEVICE_TOKEN_REQUIRED", "DEVICE_INVALID")
    }
}
