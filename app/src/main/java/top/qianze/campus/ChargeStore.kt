package top.qianze.campus

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.put
import top.qianze.campus.core.common.ChargeCore
import top.qianze.campus.core.common.ChargeRows
import top.qianze.campus.core.common.ChargeTrack
import top.qianze.campus.core.network.ChargeApiError
import top.qianze.campus.core.network.ChargeBackend

/**
 * JSON → [ChargeRows.DeviceRow] 解码（`/api/v1/stations` 的 `items` 与 `/api/v1/site` 的 `devices` 共用）。
 *
 * ## 为什么不转成 `core:model.Station`
 * `Station` 是早期骨架的数据类，插口与站点统计挤在同一个对象里，且 `Station.displayNo`
 * 会补零（`"5"` → `"05"`）—— 与 CONTRACT §4.1 / 参考站 `pinLabel` 的「原样展示」冲突。
 * 新充电页直接消费 [ChargeRows]（聚合纯函数层），插口编号全程保留原始字符串，
 * 不在解码阶段做任何数值化处理。
 */
object ChargeJson {

    /** 解析一个插口对象；`connectorId` 缺失返回 null（调用方会视为响应异常）。 */
    fun connector(obj: JsonObject, stationId: String = ""): ChargeCore.ConnectorRef? {
        val cid = obj["connectorId"]?.let { el ->
            val p = el as? JsonPrimitive ?: return null
            p.contentOrNull?.takeIf { it.isNotEmpty() }
        } ?: return null
        val status = (obj["status"] as? JsonPrimitive)?.contentOrNull?.trim()?.uppercase().orEmpty()
        return ChargeCore.ConnectorRef(
            stationId = stationId,
            connectorId = cid,
            status = if (status.isEmpty()) "UNKNOWN" else status,
            elapsedMinutes = (obj["elapsedMinutes"] as? JsonPrimitive)?.intOrNull,
            power = (obj["power"] as? JsonPrimitive)?.doubleOrNull,
        )
    }

    /** 解析一台设备。 */
    fun device(obj: JsonObject): ChargeRows.DeviceRow {
        val stationId = (obj["stationId"] as? JsonPrimitive)?.contentOrNull.orEmpty()
        val connectors = (obj["connectors"] as? kotlinx.serialization.json.JsonArray).orEmpty()
            .mapNotNull { (it as? JsonObject)?.let { c -> connector(c, stationId) } }
        val jump = obj["jump"] as? JsonObject
        return ChargeRows.DeviceRow(
            provider = (obj["provider"] as? JsonPrimitive)?.contentOrNull.orEmpty(),
            stationId = stationId,
            rawName = (obj["name"] as? JsonPrimitive)?.contentOrNull.orEmpty(),
            areaId = (obj["areaId"] as? JsonPrimitive)?.contentOrNull.orEmpty(),
            zone = (obj["zone"] as? JsonPrimitive)?.contentOrNull.orEmpty(),
            totalPorts = (obj["totalPorts"] as? JsonPrimitive)?.intOrNull,
            freePorts = (obj["freePorts"] as? JsonPrimitive)?.intOrNull ?: 0,
            chargingPorts = (obj["chargingPorts"] as? JsonPrimitive)?.intOrNull ?: 0,
            maxElapsedMinutes = (obj["maxElapsedMinutes"] as? JsonPrimitive)?.intOrNull,
            distanceMeters = (obj["distanceMeters"] as? JsonPrimitive)?.doubleOrNull,
            lat = (obj["lat"] as? JsonPrimitive)?.doubleOrNull,
            lng = (obj["lng"] as? JsonPrimitive)?.doubleOrNull,
            connectors = connectors,
            jumpName = (jump?.get("name") as? JsonPrimitive)?.contentOrNull,
            jumpAppId = (jump?.get("appId") as? JsonPrimitive)?.contentOrNull,
            online = (obj["online"] as? JsonPrimitive)?.contentOrNull == "true",
        )
    }

    fun devices(items: List<JsonObject>): List<ChargeRows.DeviceRow> = items.map { device(it) }

    /** 把一行聚合站点转回 `JsonObject` 兼容快照（[ChargeBackend.StationList] 原始 JSON 保存用）。 */
    fun stationRowJson(row: ChargeRows.Row): JsonObject = buildJsonObject {
        put("key", row.key)
        put("provider", row.provider)
        put("name", row.name)
        put("rawName", row.rawName)
        put("areaId", row.areaId)
        put("totalPorts", row.totalPorts)
        put("freePorts", row.freePorts)
        put("chargingPorts", row.chargingPorts)
        row.maxElapsedMinutes?.let { put("maxElapsedMinutes", it) }
        row.distanceMeters?.let { put("distanceMeters", it) }
        row.lat?.let { put("lat", it) }
        row.lng?.let { put("lng", it) }
    }

    /** 把 `ChargeBackend.Credential` 转成 Vault 存盘 JSON（`VaultDeviceStore` 使用）。 */
    fun credentialJson(c: ChargeBackend.Credential): JsonObject = buildJsonObject {
        put("token", c.token)
        put("uid", c.uid)
        c.userId?.let { put("userId", it) }
        c.expiresAt?.let { put("expiresAt", it) }
    }

    fun parse(raw: String): JsonObject? = runCatching { Json.parseToJsonElement(raw).jsonObject }.getOrNull()
}

/** 把 [ChargeBackend] 的 HTTP 错误翻译成可给用户看的中文（CONTRACT §5.2）。 */
fun ChargeApiError.userMessage(): String = message?.takeIf { it.isNotBlank() } ?: when {
    status == 401 || code == "DEVICE_REVOKED" -> "设备授权已失效，请在「我的」重新激活匿名设备"
    status == 429 -> retryAfterSec?.let { "请求过于频繁，请 $it 秒后重试" } ?: "请求过于频繁，请稍后重试"
    code == "NOTIFY_DISABLED" -> "服务端未启用空闲提醒"
    status >= 500 -> "服务器暂时不可用，请稍后重试"
    else -> "暂时无法获取充电状态"
}

/** 读 `notify/subscriptions` 响应是否表明提醒功能被服务端关闭。 */
fun ChargeApiError.isNotifyDisabled(): Boolean = code == "NOTIFY_DISABLED"

/**
 * 充电业务门面 —— 替代早期只读的 [top.qianze.campus.Charging] + `Reminders` 的旧实现。
 *
 * 职责：
 * - 维护 `stations` 列表（`ChargeRows.Row`）、`siteDetail` 详情、收藏/订阅集合、通知开关状态；
 * - 封装所有写操作（收藏、订阅、单口订阅）并做「回读确认」；
 * - 失败时按 CONTRACT §5.1 保留旧缓存并标 `stale`，不把有缓存页面切到纯错误态。
 *
 * 所有方法都是 suspend，由 Compose 生命周期 / WorkManager 调用。
 */
class ChargeStore(private val app: Campus) {

    data class State(
        val rows: List<ChargeRows.Row> = emptyList(),
        val devices: List<ChargeRows.DeviceRow> = emptyList(),
        val loading: Boolean = true,
        val error: String? = null,
        val stale: Boolean = false,
        val localCache: Boolean = false,
        val ageSec: Int? = null,
        val updatedAt: Long = 0L,
        val favorites: Set<String>? = null,
        val subscriptions: Map<String, String>? = null,
        val notifyDisabled: Boolean = false,
        val deviceRevoked: Boolean = false,
    ) {
        val freePorts: Int get() = rows.sumOf { it.freePorts }
        val totalPorts: Int get() = rows.sumOf { it.totalPorts }
        val chargingPorts: Int get() = rows.sumOf { it.chargingPorts }
    }

    private val backend: ChargeBackend
        get() = app.chargeBackend

    private val _state = kotlinx.coroutines.flow.MutableStateFlow(State())
    val state: kotlinx.coroutines.flow.StateFlow<State> = _state

    private val mutex = Mutex()

    /** 进入应用 / 下拉刷新：先展示 `stations` 快照，再拉最新。 */
    suspend fun refresh() = withContext(Dispatchers.IO) {
        mutex.withLock {
            if (_state.value.rows.isEmpty()) loadSnapshot()
            _state.value = _state.value.copy(loading = true, error = null)
            try {
                val list = backend.fetchStations(slim = false)
                val devices = ChargeJson.devices(list.items)
                val rows = ChargeRows.group(devices)
                if (rows.isEmpty()) {
                    throw IllegalStateException("充电后端没有返回任何站点（接口可能变更或采集器离线）")
                }
                saveSnapshot(list, devices)
                _state.value = _state.value.copy(
                    rows = rows,
                    devices = devices,
                    loading = false,
                    error = null,
                    stale = list.stale,
                    localCache = false,
                    ageSec = list.ageSec,
                    updatedAt = System.currentTimeMillis(),
                )
            } catch (e: Exception) {
                val msg = (e as? ChargeApiError)?.userMessage() ?: e.message ?: "暂时无法获取充电状态"
                val revoked = (e as? ChargeApiError)?.code == "DEVICE_REVOKED"
                _state.value = _state.value.copy(
                    loading = false,
                    error = msg,
                    // 有缓存时保持数据并标 stale（CONTRACT §5.1：不得切到纯 error）
                    stale = _state.value.rows.isNotEmpty(),
                    deviceRevoked = revoked,
                )
            }
        }
    }

    /** 拉取站点详情；失败保留旧数据并抛错给页面展示。 */
    suspend fun fetchSiteDetail(
        rawName: String,
        provider: String,
        /** `poll=1` 触发服务端刷新（灵动岛每 5 分钟同步一次时使用）。 */
        poll: Boolean = false,
    ): ChargeBackend.SiteDetail =
        withContext(Dispatchers.IO) {
            backend.fetchSiteDetail(rawName, provider, poll = poll)
        }

    /** 把详情里刷新到的设备合并回列表（按 `stationId` 覆盖，其余保持不动）。 */
    suspend fun mergeDevices(devices: List<ChargeRows.DeviceRow>) {
        if (devices.isEmpty()) return
        mutex.withLock {
            val incoming = devices.associateBy { it.stationId }
            val merged = _state.value.devices.map { incoming[it.stationId] ?: it }
            val known = merged.map { it.stationId }.toSet()
            val extra = devices.filter { it.stationId !in known }
            val all = merged + extra
            _state.value = _state.value.copy(devices = all, rows = ChargeRows.group(all))
        }
    }

    /** 收藏/订阅同步（进入页面时调用）。 */
    suspend fun syncActions() = withContext(Dispatchers.IO) {
        mutex.withLock {
            runCatching {
                val favs = backend.listFavorites()
                val subs = backend.listNotifySubs()
                _state.value = _state.value.copy(
                    favorites = favs.mapNotNull { (it["key"] as? JsonPrimitive)?.contentOrNull }.toSet(),
                    subscriptions = subs.associate {
                        val favKey = (it["favKey"] as? JsonPrimitive)?.contentOrNull.orEmpty()
                        val name = (it["name"] as? JsonPrimitive)?.contentOrNull.orEmpty()
                        val connector = (it["connectorId"] as? JsonPrimitive)?.contentOrNull.orEmpty()
                        favKey to "$name $connector".trim()
                    },
                    notifyDisabled = false,
                )
            }.onFailure { e ->
                val err = e as? ChargeApiError
                _state.value = _state.value.copy(
                    favorites = null,
                    subscriptions = null,
                    notifyDisabled = err?.code == "NOTIFY_DISABLED",
                )
            }
        }
    }

    /**
     * 切换站点收藏；回读确认后才改状态（避免「本地已收藏、服务端没存」）。
     * @return null 表示成功，否则为中文错误消息
     */
    suspend fun toggleFavorite(row: ChargeRows.Row): String? = withContext(Dispatchers.IO) {
        mutex.withLock {
            val favKey = row.key
            if (!ChargeCore.isValidFavKey(favKey)) return@withLock "该楼栋缺少有效标识，无法收藏"
            val wasFav = _state.value.favorites?.contains(favKey) == true
            try {
                if (wasFav) {
                    backend.removeFavorite(favKey)
                } else {
                    backend.addFavorite(
                        key = favKey,
                        provider = row.provider,
                        name = row.rawName,
                        areaId = row.areaId,
                        providerName = row.providerName,
                        stationIds = row.stationIds,
                    )
                }
                val saved = backend.listFavorites().mapNotNull {
                    (it["key"] as? JsonPrimitive)?.contentOrNull
                }.toSet()
                if (saved.contains(favKey) == wasFav) {
                    return@withLock "收藏状态未同步，请刷新确认"
                }
                _state.value = _state.value.copy(favorites = saved)
                app.chargeTrack.track(
                    if (wasFav) "favorite_remove" else "favorite_add",
                    ChargeTrack.Opts(
                        page = "app/chargers",
                        provider = row.provider,
                        stationId = row.stationIds.firstOrNull() ?: row.rawName,
                    ),
                )
                null
            } catch (e: Exception) {
                (e as? ChargeApiError)?.userMessage() ?: e.message ?: "操作失败，请稍后再试"
            }
        }
    }

    /** 切换站点级空闲提醒。 */
    suspend fun toggleStationNotify(row: ChargeRows.Row): String? = withContext(Dispatchers.IO) {
        mutex.withLock {
            val favKey = row.key
            if (!ChargeCore.isValidFavKey(favKey)) return@withLock "该楼栋缺少有效标识，无法订阅提醒"
            val wasSub = _state.value.subscriptions?.containsKey(favKey) == true
            try {
                if (wasSub) {
                    backend.removeNotifySub(favKey)
                } else {
                    backend.addNotifySub(
                        key = favKey,
                        provider = row.provider,
                        name = row.rawName,
                        areaId = row.areaId,
                        kind = "station",
                        stationIds = row.stationIds,
                    )
                }
                val saved = backend.listNotifySubs()
                val keys = saved.mapNotNull { (it["favKey"] as? JsonPrimitive)?.contentOrNull }.toSet()
                if (keys.contains(favKey) == wasSub) {
                    return@withLock "提醒状态未同步，请刷新确认"
                }
                _state.value = _state.value.copy(
                    subscriptions = saved.associate {
                        val k = (it["favKey"] as? JsonPrimitive)?.contentOrNull.orEmpty()
                        val name = (it["name"] as? JsonPrimitive)?.contentOrNull.orEmpty()
                        k to name
                    },
                    notifyDisabled = false,
                )
                if (!wasSub) {
                    app.chargeTrack.track(
                        "notify_subscribe",
                        ChargeTrack.Opts(page = "app/chargers", provider = row.provider, props = mapOf("kind" to "station")),
                    )
                }
                null
            } catch (e: Exception) {
                if ((e as? ChargeApiError)?.code == "NOTIFY_DISABLED") {
                    _state.value = _state.value.copy(notifyDisabled = true)
                }
                (e as? ChargeApiError)?.userMessage() ?: e.message ?: "提醒订阅失败，请稍后再试"
            }
        }
    }

    /** 切换单口提醒（`port:` 主键）。 */
    suspend fun togglePortNotify(
        row: ChargeRows.Row,
        deviceStationId: String,
        connectorId: String,
    ): String? = withContext(Dispatchers.IO) {
        mutex.withLock {
            val portKey = ChargeCore.notifyPortKeyOf(row.provider, deviceStationId, connectorId)
            if (portKey.isEmpty()) return@withLock "该插口缺少有效标识，无法订阅提醒"
            val wasSub = _state.value.subscriptions?.containsKey(portKey) == true
            try {
                if (wasSub) {
                    backend.removeNotifySub(portKey)
                } else {
                    backend.addNotifySub(
                        key = portKey,
                        provider = row.provider,
                        name = row.rawName,
                        areaId = row.areaId,
                        kind = "port",
                        stationId = deviceStationId,
                        connectorId = connectorId,
                        stationIds = row.stationIds,
                    )
                }
                val saved = backend.listNotifySubs()
                val keys = saved.mapNotNull { (it["favKey"] as? JsonPrimitive)?.contentOrNull }.toSet()
                if (keys.contains(portKey) == wasSub) {
                    return@withLock "插口提醒状态未同步，请刷新确认"
                }
                _state.value = _state.value.copy(
                    subscriptions = saved.associate {
                        val k = (it["favKey"] as? JsonPrimitive)?.contentOrNull.orEmpty()
                        val name = (it["name"] as? JsonPrimitive)?.contentOrNull.orEmpty()
                        k to name
                    },
                    notifyDisabled = false,
                )
                null
            } catch (e: Exception) {
                if ((e as? ChargeApiError)?.code == "NOTIFY_DISABLED") {
                    _state.value = _state.value.copy(notifyDisabled = true)
                }
                (e as? ChargeApiError)?.userMessage() ?: e.message ?: "插口提醒操作失败，请稍后再试"
            }
        }
    }

    /** 旧收藏页的「取消」按钮：按 favKey 删除收藏。 */
    suspend fun removeFavoriteKey(favKey: String): String? = withContext(Dispatchers.IO) {
        mutex.withLock {
            try {
                backend.removeFavorite(favKey)
                val saved = backend.listFavorites().mapNotNull {
                    (it["key"] as? JsonPrimitive)?.contentOrNull
                }.toSet()
                _state.value = _state.value.copy(favorites = saved)
                null
            } catch (e: Exception) {
                (e as? ChargeApiError)?.userMessage() ?: e.message ?: "取消收藏失败，请稍后再试"
            }
        }
    }

    /** 旧收藏页的「取消」按钮：按 favKey / `port:` 主键删除提醒订阅。 */
    suspend fun removeNotifyKey(favKey: String): String? = withContext(Dispatchers.IO) {
        mutex.withLock {
            try {
                backend.removeNotifySub(favKey)
                val saved = backend.listNotifySubs()
                _state.value = _state.value.copy(
                    subscriptions = saved.associate {
                        val k = (it["favKey"] as? JsonPrimitive)?.contentOrNull.orEmpty()
                        val name = (it["name"] as? JsonPrimitive)?.contentOrNull.orEmpty()
                        k to name
                    },
                )
                null
            } catch (e: Exception) {
                (e as? ChargeApiError)?.userMessage() ?: e.message ?: "取消提醒失败，请稍后再试"
            }
        }
    }

    /** 拉待处理提醒事件（前台 60 秒轮询 & 后台 Worker 共用）。 */
    suspend fun pollPending(): List<ChargeNotifyEvent> = withContext(Dispatchers.IO) {
        val items = backend.pollNotifyPending()
        items.mapNotNull { obj ->
            val id = (obj["id"] as? JsonPrimitive)?.contentOrNull?.toDoubleOrNull()?.toLong()
                ?: return@mapNotNull null
            if (id <= 0) return@mapNotNull null
            ChargeNotifyEvent(
                id = id,
                title = (obj["title"] as? JsonPrimitive)?.contentOrNull.orEmpty().trim(),
                body = (obj["body"] as? JsonPrimitive)?.contentOrNull.orEmpty().trim(),
                stationName = (obj["stationName"] as? JsonPrimitive)?.contentOrNull.orEmpty().trim(),
                connectorId = (obj["connectorId"] as? JsonPrimitive)?.contentOrNull?.trim()
                    ?.takeIf { it.isNotEmpty() },
            )
        }
    }

    suspend fun ackPending(ids: List<Long>) {
        withContext(Dispatchers.IO) { backend.ackNotifyEvents(ids) }
    }

    /**
     * #10 回归：后台 Worker 轮询前只读检查本机是否已有设备令牌，**绝不触发注册**。
     * 返回 `None` 时 Worker 应记录 `no_token` 并结束本轮，而不是静默注册新匿名设备。
     */
    suspend fun peekStoredToken(): ChargeBackend.StoredToken =
        withContext(Dispatchers.IO) { backend.peekStoredToken() }

    suspend fun deviceState(): ChargeBackend.DeviceState = backend.deviceState()

    suspend fun rotateDeviceToken() {
        withContext(Dispatchers.IO) { backend.rotateDeviceToken() }
    }

    suspend fun revokeDevice() {
        withContext(Dispatchers.IO) { backend.revokeDevice() }
    }

    private fun loadSnapshot() {
        val raw = app.db.load(KEY_STATIONS) ?: return
        val obj = ChargeJson.parse(raw) ?: return
        val items = (obj["items"] as? kotlinx.serialization.json.JsonArray).orEmpty()
            .mapNotNull { it as? JsonObject }
        val devices = ChargeJson.devices(items)
        if (devices.isEmpty()) return
        _state.value = _state.value.copy(
            devices = devices,
            rows = ChargeRows.group(devices),
            updatedAt = (obj["saved"] as? JsonPrimitive)?.contentOrNull?.toLongOrNull() ?: 0L,
            localCache = true,
            stale = true,
            loading = true,
            error = "正在同步最新状态",
        )
    }

    private fun saveSnapshot(list: ChargeBackend.StationList, devices: List<ChargeRows.DeviceRow>) {
        val json = buildJsonObject {
            put("saved", System.currentTimeMillis())
            put("ageSec", list.ageSec ?: 0)
            // `items` 必须保留设备级字段（freePorts/totalPorts），桌面小组件与离线首屏都读它
            put("items", buildJsonArray {
                devices.forEach { d ->
                    add(
                        buildJsonObject {
                            put("provider", d.provider)
                            put("stationId", d.stationId)
                            put("name", d.rawName)
                            put("areaId", d.areaId)
                            put("zone", d.zone)
                            d.totalPorts?.let { put("totalPorts", it) }
                            put("freePorts", d.freePorts)
                            put("chargingPorts", d.chargingPorts)
                            d.maxElapsedMinutes?.let { put("maxElapsedMinutes", it) }
                            d.distanceMeters?.let { put("distanceMeters", it) }
                            d.lat?.let { put("lat", it) }
                            d.lng?.let { put("lng", it) }
                            put("connectors", buildJsonArray {
                                d.connectors.forEach { c ->
                                    add(
                                        buildJsonObject {
                                            put("connectorId", c.connectorId)
                                            put("status", c.status)
                                            c.elapsedMinutes?.let { put("elapsedMinutes", it) }
                                            c.power?.let { put("power", it) }
                                        },
                                    )
                                }
                            })
                            d.jumpName?.let { put("jumpName", it) }
                            d.jumpAppId?.let { put("jumpAppId", it) }
                        },
                    )
                }
            })
        }
        app.db.save(KEY_STATIONS, json.toString())
    }

    companion object {
        const val KEY_STATIONS = "stations"
    }
}

/** 待处理提醒事件（与 `ChargeNotifyPoller.Event` 同形，业务层用）。 */
data class ChargeNotifyEvent(
    val id: Long,
    val title: String,
    val body: String,
    val stationName: String,
    val connectorId: String?,
)
