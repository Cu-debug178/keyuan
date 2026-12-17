package cn.edu.haust.campusassistant

import java.net.URLEncoder
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.*
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import org.jsoup.Jsoup
import cn.edu.haust.campusassistant.core.database.Snapshots
import cn.edu.haust.campusassistant.core.datastore.Vault
import cn.edu.haust.campusassistant.core.network.CampusHttpClient
import cn.edu.haust.campusassistant.core.network.CampusHttpResponse
import cn.edu.haust.campusassistant.core.network.RefreshQueue

internal const val DORM_ORIGIN = "https://cwpay.haust.edu.cn"
private const val DORM_REFERER = DORM_ORIGIN + "/xysf/aAppPage/index.aspx?type=3"
private const val DORM_BINDING_KEY = "dorm_power_room"
private const val DORM_READING_CACHE = "school:dorm_power"
private const val DORM_OPTIONS_CACHE = "dorm:options_cache_v1"
internal const val DORM_OPTIONS_CACHE_TTL_MS = 7L * 24 * 60 * 60 * 1000L
private const val DORM_OPTIONS_CACHE_MAX_ENTRIES = 32

data class RoomOption(val id: String, val name: String)
data class PowerRoom(
    val area: RoomOption,
    val building: RoomOption,
    val room: RoomOption,
    /** 上游 DormRoom.displayName：查询后由 Czxm 或 area/build/room 归一化写入绑定。 */
    val displayName: String = "",
) {
    val key get() = area.id + ":" + building.id + ":" + room.id
    /** 上游 Home.tsx:1686 / DormBinding：displayName || `${areaName} ${buildName} ${roomName}`。 */
    val label get() = displayName.ifBlank {
        listOf(area.name, building.name, room.name).filter { it.isNotBlank() }.joinToString(" ")
    }
}
data class DormPowerReading(val remaining: Double, val used: Double?, val title: String, val syncedAt: Long)
data class DormPowerState(
    val room: PowerRoom? = null,
    val reading: DormPowerReading? = null,
    val refreshing: Boolean = false,
    val authNeeded: Boolean = false,
    val error: String? = null,
)

private fun JsonObject.str(key: String) = (get(key) as? JsonPrimitive)?.contentOrNull.orEmpty().trim()
private fun JsonObject.array(key: String) = (get(key) as? JsonArray).orEmpty().filterIsInstance<JsonObject>()

internal class PowerLoginRequired : Exception("请先登录统一支付平台，再查询宿舍电费")

internal object DormPowerFormat {
    private val roomId = Regex("[A-Za-z0-9._-]{1,100}")
    private val quantity = Regex("^([+-]?\\d+(?:\\.\\d+)?)\\s*(?:度|kwh|千瓦时)?$", RegexOption.IGNORE_CASE)

    fun kwh(value: String): Double? = quantity.matchEntire(value.trim())?.groupValues?.get(1)
        ?.toDoubleOrNull()?.takeIf(Double::isFinite)

    fun validId(id: String) = id != "-1" && roomId.matches(id)

    fun validRoom(room: PowerRoom): Boolean =
        listOf(room.area, room.building, room.room).all { validId(it.id) && it.name.isNotBlank() && it.name.length <= 120 }

    fun decode(body: String): JsonElement {
        val root = Json.parseToJsonElement(body)
        val value = (root as? JsonObject)?.get("d") ?: root
        return if (value is JsonPrimitive && value.isString && value.content.trim().startsWith("{")) {
            Json.parseToJsonElement(value.content)
        } else value
    }

    fun options(body: String): List<RoomOption> {
        val response = decode(body).jsonObject
        if (response.str("RetCode") == "N" || response.str("code") == "2000") throw PowerLoginRequired()
        check(response["IsSuccess"] == JsonPrimitive(true) && response["Content"] is JsonArray) {
            response.str("RetMsg").ifBlank { "宿舍选项读取失败，请重试" }
        }
        return response.array("Content").mapNotNull {
            val id = it.str("value").ifBlank { it.str("id") }
            val name = it.str("label").ifBlank { it.str("name") }
            if (validId(id) && name.isNotBlank() && name != "请选择") RoomOption(id, name) else null
        }.distinctBy { it.id }
    }

    fun reading(body: String, room: PowerRoom, now: Long): DormPowerReading {
        val response = decode(body).jsonObject
        if (response.str("RetCode") == "N" || response.str("code") == "2000") throw PowerLoginRequired()
        check(response.str("RetCode") == "T") {
            response.str("RetMsg").ifBlank { "宿舍电费查询失败，请重试" }
        }
        val content = response["Content"] as? JsonObject
        check(content != null && content["Succ"] != JsonPrimitive(false)) {
            val message = content?.str("Info").orEmpty().ifBlank { content?.str("PayInfo").orEmpty() }
                .ifBlank { response.str("RetMsg") }
            Jsoup.parseBodyFragment(message).text().ifBlank { "暂未查询到该房间的电费读数" }
        }
        val fields = content["CzThirdInfo"] as? JsonObject
            ?: error("电控系统未返回有效的剩余电量读数")
        val remaining = kwh(fields.str("DepName")) ?: error("电控系统未返回有效的剩余电量读数")
        val title = fields.str("Czxm").ifBlank { listOf(room.area, room.building, room.room).joinToString("/") { it.name } }
        return DormPowerReading(remaining, kwh(fields.str("State")), title, now)
    }
}

internal class DormOptionsStore(private val snapshots: Snapshots) {
    private data class CachedDormOptions(val at: Long, val options: List<RoomOption>)
    private val lock = Any()
    private val mem = LinkedHashMap<String, CachedDormOptions>()

    fun cacheKey(key: String, areaId: String, buildingId: String): String = when (key) {
        "area" -> "areas"
        "build" -> "buildings:$areaId"
        else -> "rooms:$areaId:$buildingId"
    }

    fun read(cacheKey: String, now: Long): List<RoomOption>? = synchronized(lock) {
        mem[cacheKey]?.let { entry ->
            if (now - entry.at in 0L until DORM_OPTIONS_CACHE_TTL_MS && entry.options.isNotEmpty()) {
                return@synchronized entry.options
            }
        }
        val raw = snapshots.load(DORM_OPTIONS_CACHE) ?: return@synchronized null
        val obj = runCatching { Json.parseToJsonElement(raw) as? JsonObject }.getOrNull() ?: return@synchronized null
        val entryObj = obj[cacheKey] as? JsonObject ?: return@synchronized null
        val at = entryObj["at"]?.jsonPrimitive?.longOrNull ?: return@synchronized null
        if (now - at !in 0L until DORM_OPTIONS_CACHE_TTL_MS) return@synchronized null
        val opts = (entryObj["options"] as? JsonArray).orEmpty().mapNotNull { el ->
            val o = el as? JsonObject ?: return@mapNotNull null
            val id = o.str("id")
            val name = o.str("name").trim()
            if (DormPowerFormat.validId(id) && name.isNotBlank()) RoomOption(id, name) else null
        }
        if (opts.isEmpty()) return@synchronized null
        mem[cacheKey] = CachedDormOptions(at, opts)
        opts
    }

    fun write(cacheKey: String, options: List<RoomOption>, now: Long) {
        if (options.isEmpty()) return
        synchronized(lock) {
            mem[cacheKey] = CachedDormOptions(now, options)
            val prev = snapshots.load(DORM_OPTIONS_CACHE)?.let { raw ->
                runCatching { Json.parseToJsonElement(raw) as? JsonObject }.getOrNull()
            }
            val map = LinkedHashMap<String, CachedDormOptions>()
            prev?.forEach { (k, v) ->
                val entryObj = v as? JsonObject ?: return@forEach
                val at = entryObj["at"]?.jsonPrimitive?.longOrNull ?: return@forEach
                val opts = (entryObj["options"] as? JsonArray).orEmpty().mapNotNull { el ->
                    val o = el as? JsonObject ?: return@mapNotNull null
                    val id = o.str("id")
                    val name = o.str("name").trim()
                    if (id.isNotBlank() && name.isNotBlank()) RoomOption(id, name) else null
                }
                if (opts.isNotEmpty()) map[k] = CachedDormOptions(at, opts)
            }
            map[cacheKey] = CachedDormOptions(now, options)
            if (map.size > DORM_OPTIONS_CACHE_MAX_ENTRIES) {
                map.entries.sortedBy { it.value.at }
                    .take(map.size - DORM_OPTIONS_CACHE_MAX_ENTRIES)
                    .forEach { old ->
                        map.remove(old.key)
                        mem.remove(old.key)
                    }
            }
            val encoded = buildJsonObject {
                map.forEach { (k, entry) ->
                    putJsonObject(k) {
                        put("at", entry.at)
                        putJsonArray("options") {
                            entry.options.forEach { opt ->
                                add(buildJsonObject { put("id", opt.id); put("name", opt.name) })
                            }
                        }
                    }
                }
            }.toString()
            snapshots.save(DORM_OPTIONS_CACHE, encoded)
        }
    }

    suspend fun getOrFetch(
        key: String,
        areaId: String,
        buildingId: String,
        force: Boolean,
        now: Long,
        fetchRemote: suspend () -> List<RoomOption>,
    ): List<RoomOption> {
        val k = cacheKey(key, areaId, buildingId)
        if (!force) {
            read(k, now)?.let { return it }
        }
        val parsed = fetchRemote()
        write(k, parsed, now)
        return parsed
    }

    fun clear() {
        synchronized(lock) { mem.clear() }
        snapshots.remove(DORM_OPTIONS_CACHE)
    }
}

class DormPowerRepository(
    private val http: CampusHttpClient,
    private val vault: Vault,
    private val snapshots: Snapshots,
    private val casTokenAuth: CasTokenAuth? = null,
    private val browserSession: (suspend (String?) -> Boolean)? = null,
    private val browserPost: (suspend (String, String, String) -> CampusHttpResponse)? = null,
) {
    private val refreshes = RefreshQueue()
    private val transport = Mutex()
    private val _state = MutableStateFlow(DormPowerState())
    val state = _state.asStateFlow()
    private var csrf = ""
    private val optionsStore = DormOptionsStore(snapshots)

    suspend fun restore() = withContext(Dispatchers.IO) {
        val room = vault.read(DORM_BINDING_KEY)?.let(::decodeRoom) ?: return@withContext
        val cached = runCatching {
            val obj = Json.parseToJsonElement(snapshots.load(DORM_READING_CACHE) ?: "").jsonObject
            if (obj.str("room") != room.key) null else DormPowerReading(
                obj.str("remaining").toDouble(), obj.str("used").toDoubleOrNull(), obj.str("title"), obj.str("at").toLong(),
            )
        }.getOrNull()
        if (_state.value.room == null) _state.value = DormPowerState(room, cached)
    }

    suspend fun list(
        key: String,
        areaId: String = "-1",
        buildingId: String = "-1",
        force: Boolean = false,
        now: Long = System.currentTimeMillis(),
    ): List<RoomOption> = withContext(Dispatchers.IO) {
        require(key in setOf("area", "build", "room"))
        require(listOf(areaId, buildingId).all { it == "-1" || DormPowerFormat.validId(it) })
        optionsStore.getOrFetch(key, areaId, buildingId, force, now) {
            val json = buildJsonObject {
                put("key", key)
                put("option", selection(areaId, buildingId, "-1"))
            }
            DormPowerFormat.options(post("/xysf/api/user/ElecRoom/GetOption", json))
        }
    }

    /** 首次未绑定宿舍时后台静默预热校区列表（v0.3.6）。 */
    suspend fun prewarmAreas() = runCatching { list("area", force = false) }

    suspend fun bind(room: PowerRoom) = withContext(Dispatchers.IO) {
        require(DormPowerFormat.validRoom(room))
        vault.write(DORM_BINDING_KEY, encodeRoom(room))
        _state.value = DormPowerState(room)
        refresh()
    }

    suspend fun unlink() = withContext(Dispatchers.IO) {
        _state.value = DormPowerState()
        vault.write(DORM_BINDING_KEY, null)
        snapshots.remove(DORM_READING_CACHE)
    }

    suspend fun sessionChanged(refreshReading: Boolean = true) {
        transport.withLock { csrf = "" }
        if (refreshReading) refresh()
    }

    suspend fun clearReadingCache() = refreshes.run("clear-reading") {
        withContext(Dispatchers.IO) {
            snapshots.remove(DORM_READING_CACHE)
            _state.value = DormPowerState(room = _state.value.room)
        }
    }

    suspend fun clearCache() = withContext(Dispatchers.IO) {
        transport.withLock { csrf = "" }
        optionsStore.clear()
        snapshots.remove(DORM_READING_CACHE)
        val room = _state.value.room
        _state.value = if (room != null) DormPowerState(room = room) else DormPowerState()
    }

    /** 清除登录凭据时仅清会话/读数缓存，保留房间绑定（原仓 clearAccountCache 保留 DORM_ROOM_KEY）。 */
    suspend fun clearCredentialsCache() = clearCache()

    suspend fun clearAll() = withContext(Dispatchers.IO) {
        transport.withLock { csrf = "" }
        unlink()
    }

    suspend fun refresh() = withContext(Dispatchers.IO) {
        val room = _state.value.room ?: return@withContext
        refreshes.run(room.key) {
            if (_state.value.room != room) return@run
            _state.value = _state.value.copy(refreshing = true, error = null, authNeeded = false)
            try {
                val data = buildJsonObject {
                    put("rybh", selection(room.area.id, room.building.id, room.room.id).toString())
                    put("category", "ElecRoom")
                }
                val reading = DormPowerFormat.reading(
                    post("/xysf/aAppPage/index.aspx/GetRechargeInfo", data), room, System.currentTimeMillis(),
                )
                // 原仓 dorm-electricity.ts:375-382：查询成功把 displayName(Czxm) 归一回绑定并持久化。
                val canonical = if (reading.title.isNotBlank() && reading.title != room.displayName) {
                    room.copy(displayName = reading.title)
                } else room
                if (canonical != room) vault.write(DORM_BINDING_KEY, encodeRoom(canonical))
                if (_state.value.room == room) {
                    snapshots.save(DORM_READING_CACHE, buildJsonObject {
                        put("room", room.key); put("remaining", reading.remaining)
                        reading.used?.let { put("used", it) }
                        put("title", reading.title); put("at", reading.syncedAt)
                    }.toString())
                    _state.value = DormPowerState(canonical, reading)
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (e: Exception) {
                if (_state.value.room == room) _state.value = _state.value.copy(
                    authNeeded = e is PowerLoginRequired, error = e.message ?: "宿舍电费查询失败",
                )
            } finally {
                if (_state.value.room == room) _state.value = _state.value.copy(refreshing = false)
            }
        }
    }

    private suspend fun post(path: String, body: JsonObject): String = transport.withLock {
        fun isCwpayReady(response: CampusHttpResponse): Boolean {
            val url = response.finalUrl.toHttpUrlOrNull() ?: return false
            return url.host == "cwpay.haust.edu.cn" &&
                response.status in 200..299 &&
                !url.encodedPath.contains("CasLogin", true) &&
                !url.encodedPath.contains("login", true) &&
                !(response.body.trimStart().startsWith("<") && response.body.contains("统一身份认证"))
        }
        fun requireSession(response: CampusHttpResponse) {
            val url = response.finalUrl.toHttpUrlOrNull()
            if (url?.host != "cwpay.haust.edu.cn" || response.status in setOf(401, 403) ||
                url.encodedPath.contains("CasLogin", true) ||
                (response.body.trimStart().startsWith("<") && response.body.contains("统一身份认证"))
            ) throw PowerLoginRequired()
            check(response.status in 200..299) { "电费服务暂不可用（HTTP " + response.status + "）" }
        }
        suspend fun request(path: String, json: String, token: String, useBrowser: Boolean): CampusHttpResponse {
            val url = DORM_ORIGIN + path
            if (useBrowser) return browserPost?.invoke(url, json, token) ?: throw PowerLoginRequired()
            val headers = buildMap {
                put("Referer", DORM_REFERER)
                put("Origin", DORM_ORIGIN)
                put("X-Requested-With", "XMLHttpRequest")
                if (token.isNotBlank()) put("x-csrfToken", token)
            }
            return http.postJson(url, json, headers)
        }
        suspend fun callOnce(useBrowser: Boolean = false): String {
            if (csrf.isBlank()) {
                val handshake = request("/xysf/api/Token/Csrf", "{}", "", useBrowser)
                requireSession(handshake)
                val token = (runCatching { DormPowerFormat.decode(handshake.body) as? JsonPrimitive }.getOrNull()?.contentOrNull
                    ?: handshake.body.trim().trim('"')).takeIf { it.length in 1..256 && '<' !in it }
                csrf = token ?: throw PowerLoginRequired()
            }
            val response = request(path, body.toString(), csrf, useBrowser)
            requireSession(response)
            val portal = runCatching { DormPowerFormat.decode(response.body) as? JsonObject }.getOrNull()
            if (portal?.str("RetCode") == "N" || portal?.str("code") == "2000") throw PowerLoginRequired()
            return response.body
        }
        fun ensureCwpaySession(token: String?): Boolean {
            val direct = runCatching { http.get(DORM_REFERER) }.getOrNull()
            if (direct != null && isCwpayReady(direct)) return true
            if (token.isNullOrBlank()) return false
            val serviceUrl = URLEncoder.encode("$DORM_ORIGIN/xysf/CasLogin.aspx", "UTF-8")
            val ssoUrl = "https://cas.haust.edu.cn/cas/login?service=$serviceUrl"
            val ssoResp = runCatching { http.get(ssoUrl, mapOf("X-Id-Token" to token), timeoutMs = 15_000L) }.getOrNull()
            if (ssoResp != null && isCwpayReady(ssoResp)) return true
            val verify = runCatching { http.get(DORM_REFERER) }.getOrNull()
            return verify != null && isCwpayReady(verify)
        }
        try {
            callOnce()
        } catch (_: PowerLoginRequired) {
            csrf = ""
            val token = (casTokenAuth?.fetchIdToken() as? CasTokenResult.Success)?.token
            if (ensureCwpaySession(token)) {
                try {
                    return@withLock callOnce()
                } catch (_: PowerLoginRequired) {
                    csrf = ""
                }
            }
            if (browserSession?.invoke(token) != true) throw PowerLoginRequired()
            callOnce(useBrowser = true)
        }
    }

    private fun selection(areaId: String, buildingId: String, roomId: String) = buildJsonObject {
        put("areaid", areaId); put("buildid", buildingId); put("roomid", roomId)
        put("IsLxr", false); put("IsDefault", false); put("IsFirst", false)
    }

    private fun encodeRoom(room: PowerRoom): String = buildJsonObject {
        for ((key, option) in listOf("area" to room.area, "building" to room.building, "room" to room.room)) {
            putJsonObject(key) { put("id", option.id); put("name", option.name) }
        }
        if (room.displayName.isNotBlank()) put("displayName", room.displayName)
    }.toString()

    private fun decodeRoom(raw: String): PowerRoom? = runCatching {
        val obj = Json.parseToJsonElement(raw).jsonObject
        fun option(key: String): RoomOption {
            val saved = obj.getValue(key).jsonObject
            return RoomOption(saved.str("id"), saved.str("name"))
        }
        PowerRoom(
            option("area"), option("building"), option("room"),
            obj["displayName"]?.jsonPrimitive?.contentOrNull.orEmpty().trim(),
        ).takeIf(DormPowerFormat::validRoom)
    }.getOrNull()
}