package cn.edu.haust.campusassistant.core.common

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonObjectBuilder
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import java.util.UUID

/**
 * 充电模块行为埋点客户端 —— 逐条翻译 `charge-track.ts`（v0.3.5）。
 *
 * ## 隐私红线（CONTRACT §9.2 / AGENTS §4.2）
 * - 只上报 11 个白名单事件；
 * - **绝不**采集 GPS 坐标、学号、姓名、教务 Cookie、设备硬件号、令牌；
 * - 访客 ID 是本机随机 `kxm-` 串，与校园账号完全隔离；
 * - 队列上限 80 条，20 条一批上报；后端未部署（404/405）或设备已吊销时
 *   **静默停用**，不弹错误、不重试风暴。
 */
object ChargeTrack {

    /** 11 个允许上报的事件（与后端 `analytics.go` 白名单对齐）。 */
    val ALLOWED_EVENTS: Set<String> = linkedSetOf(
        "app_launch",
        "page_view",
        "campus_switch",
        "map_view",
        "station_view",
        "pile_view",
        "search",
        "favorite_add",
        "favorite_remove",
        "provider_jump",
        "notify_subscribe",
    )

    const val VISITOR_ID_KEY = "haust.charge.visitor.v1"
    const val QUEUE_KEY = "haust.charge.track.queue.v1"

    /** 队列上限与批量大小（参考 `MAX_QUEUE` / `BATCH_SIZE`）。 */
    const val MAX_QUEUE = 80
    const val BATCH_SIZE = 20

    /** 绝对不能上报的属性键（小写比较）。 */
    private val FORBIDDEN_PROP_KEYS = setOf(
        "lat", "lng", "lon", "latitude", "longitude", "coords", "location",
        "studentid", "student_id", "username", "password", "cookie", "cookies",
        "token", "authorization",
    )

    /** 本机键值存储抽口（生产用 SharedPreferences/DataStore，测试用内存 Map）。 */
    interface Storage {
        fun get(key: String): String?
        fun put(key: String, value: String)
        fun remove(key: String)
    }

    /** 上报失败的最小分类（由网络层异常实现）。 */
    interface Failure {
        val status: Int
        val code: String
    }

    class FailureException(
        override val status: Int,
        override val code: String,
        cause: Throwable,
    ) : Exception(cause), Failure

    data class Event(
        val id: String,
        val name: String,
        val at: Long,
        val page: String? = null,
        val campus: String? = null,
        val provider: String? = null,
        val stationId: String? = null,
        val props: Map<String, Any>? = null,
    )

    /**
     * 把 `Payload` 序列化为 `/api/v1/events` 请求体。
     *
     * 放在 companion 是因为 [eventJson] 是 private 顶层方法，外部只需要通过
     * [Payload.toJson] 取 JSON。
     */
    data class Payload(
        val deviceId: String,
        val device: String,
        val source: String,
        val events: List<Event>,
    ) {
        /** 序列化为 `/api/v1/events` 的请求体。 */
        fun toJson(): JsonObject = buildJsonObject {
            put("deviceId", deviceId)
            put("device", device)
            put("source", source)
            put("events", buildJsonArray { events.forEach { add(eventJson(it)) } })
        }
    }

    /** 事件构造选项。 */
    data class Opts(
        val page: String? = null,
        val campus: String? = null,
        val provider: String? = null,
        val stationId: String? = null,
        val props: Map<String, Any?>? = null,
    )

    private fun randomHex(bytes: Int): String =
        UUID.randomUUID().toString().replace("-", "").take(bytes * 2).padEnd(bytes * 2, '0')

    fun makeEventId(nowMs: Long): String = "ev-${nowMs.toString(36)}-${randomHex(6)}"

    private val VISITOR_ID_PATTERN = Regex("^kxm-[a-z0-9_-]{8,48}$", RegexOption.IGNORE_CASE)

    /** 读取或生成访客 ID（`kxm-` + 24 hex），保持稳定。 */
    fun getOrCreateVisitorId(storage: Storage?): String {
        runCatching {
            val existing = storage?.get(VISITOR_ID_KEY)?.trim()
            if (existing != null && VISITOR_ID_PATTERN.matches(existing)) return existing
        }
        val fresh = "kxm-${randomHex(12)}"
        runCatching { storage?.put(VISITOR_ID_KEY, fresh) }
        return fresh
    }

    /** 清洗属性：去敏感键、去空值、截断字符串、最多 16 项。 */
    fun sanitizeProps(props: Map<String, Any?>?): Map<String, Any>? {
        if (props == null) return null
        val clean = LinkedHashMap<String, Any>()
        for ((key, value) in props) {
            if (value == null) continue
            if (FORBIDDEN_PROP_KEYS.contains(key.lowercase())) continue
            when (value) {
                is String -> {
                    if (value.isEmpty()) continue
                    clean[key] = value.take(128)
                }
                is Int, is Long, is Double, is Float -> {
                    val d = (value as Number).toDouble()
                    if (!d.isFinite()) continue
                    clean[key] = value
                }
                is Boolean -> clean[key] = value
                else -> continue
            }
            if (clean.size >= 16) break
        }
        return clean.ifEmpty { null }
    }

    private fun readQueue(storage: Storage?): MutableList<Event> {
        val raw = runCatching { storage?.get(QUEUE_KEY) }.getOrNull() ?: return mutableListOf()
        val parsed = runCatching { Json.parseToJsonElement(raw) }.getOrNull() as? JsonArray
            ?: return mutableListOf()
        val out = ArrayList<Event>()
        for (el in parsed) {
            val obj = el as? JsonObject ?: continue
            val id = obj["id"]?.jsonPrimitive?.contentOrNull ?: continue
            val name = obj["name"]?.jsonPrimitive?.contentOrNull ?: continue
            if (name !in ALLOWED_EVENTS) continue
            val at = obj["at"]?.jsonPrimitive?.contentOrNull?.toDoubleOrNull()?.toLong() ?: continue
            val props = (obj["props"] as? JsonObject)?.let { p ->
                val map = LinkedHashMap<String, Any>()
                for ((k, v) in p) {
                    val prim = v as? JsonPrimitive ?: continue
                    val content = prim.contentOrNull ?: continue
                    when {
                        prim.isString -> map[k] = content
                        content == "true" -> map[k] = true
                        content == "false" -> map[k] = false
                        else -> content.toDoubleOrNull()?.let { n ->
                            if (n % 1.0 == 0.0) map[k] = n.toLong() else map[k] = n
                        }
                    }
                }
                map.ifEmpty { null }
            }
            out.add(
                Event(
                    id = id, name = name, at = at,
                    page = obj["page"]?.jsonPrimitive?.contentOrNull,
                    campus = obj["campus"]?.jsonPrimitive?.contentOrNull,
                    provider = obj["provider"]?.jsonPrimitive?.contentOrNull,
                    stationId = obj["stationId"]?.jsonPrimitive?.contentOrNull,
                    props = props,
                ),
            )
        }
        return out.takeLast(MAX_QUEUE).toMutableList()
    }

    private fun writeQueue(storage: Storage?, list: List<Event>) {
        runCatching {
            if (storage == null) return
            if (list.isEmpty()) {
                storage.remove(QUEUE_KEY)
                return
            }
            val json = buildJsonArray {
                for (e in list) add(eventJson(e))
            }
            storage.put(QUEUE_KEY, json.toString())
        }
    }

    private fun eventJson(e: Event): JsonObject = buildJsonObject {        put("id", e.id)
        put("name", e.name)
        put("at", e.at)
        e.page?.let { put("page", it) }
        e.campus?.let { put("campus", it) }
        e.provider?.let { put("provider", it) }
        e.stationId?.let { put("stationId", it) }
        e.props?.let { props ->
            put("props", buildJsonObject { props.forEach { (k, v) -> putValue(k, v) } })
        }
    }

    private fun JsonObjectBuilder.putValue(key: String, value: Any) {
        when (value) {
            is String -> put(key, value)
            is Int -> put(key, value)
            is Long -> put(key, value)
            is Double -> put(key, value)
            is Boolean -> put(key, value)
        }
    }

    /**
     * 埋点实例。
     *
     * 宿主定时调用 [flush]，也可监听满一批的回调立即发送。
     */
    class Tracker(
        private val send: suspend (Payload) -> Unit,
        private val storage: Storage? = null,
        val visitorId: String = getOrCreateVisitorId(storage),
        val device: String = "android",
        val source: String = "kexiaomiao-$device",
        private val now: () -> Long = { System.currentTimeMillis() },
        private val statisticsAllowed: () -> Boolean = { true },
        private val onThresholdReached: () -> Unit = {},
    ) {
        private val lock = Any()
        private var queue: MutableList<Event> = readQueue(storage)
        private var flushing = false

        @Volatile
        private var disabled = false

        @Volatile
        private var disposed = false

        fun pendingCount(): Int = synchronized(lock) { queue.size }

        fun isDisabled(): Boolean = disabled

        /** 入队；非白名单 / 已停用 / 已释放返回 false。 */
        fun track(name: String, opts: Opts = Opts()): Boolean {
            if (disabled || disposed || !statisticsAllowed() || name !in ALLOWED_EVENTS) return false
            val event = Event(
                id = makeEventId(now()),
                name = name,
                at = now(),
                page = opts.page?.take(255),
                campus = opts.campus?.take(64),
                provider = opts.provider?.take(64),
                stationId = opts.stationId?.take(64),
                props = sanitizeProps(opts.props),
            )
            val reachedThreshold = synchronized(lock) {
                if (disabled || disposed || !statisticsAllowed()) return false
                queue.add(event)
                if (queue.size > MAX_QUEUE) queue = queue.takeLast(MAX_QUEUE).toMutableList()
                writeQueue(storage, queue)
                queue.size == BATCH_SIZE
            }
            if (reachedThreshold) onThresholdReached()
            return true
        }

        /** 队列是否已达到立即上报阈值（20 条）。 */
        fun shouldFlushNow(): Boolean = synchronized(lock) { queue.size >= BATCH_SIZE }

        /** 上报一批；失败按参考语义处理。 */
        suspend fun flush() {
            if (disabled || disposed || !statisticsAllowed()) return
            val batch: List<Event>
            synchronized(lock) {
                if (disabled || disposed || flushing || queue.isEmpty() || !statisticsAllowed()) return
                flushing = true
                batch = queue.take(BATCH_SIZE)
            }
            try {
                if (!statisticsAllowed()) return
                send(Payload(visitorId, device, source, batch))
                synchronized(lock) {
                    if (!statisticsAllowed()) return
                    val sentIds = batch.map { it.id }.toSet()
                    queue = queue.filterNot { it.id in sentIds }.toMutableList()
                    writeQueue(storage, queue)
                }
            } catch (cancelled: java.util.concurrent.CancellationException) {
                throw cancelled
            } catch (e: Throwable) {
                val status = (e as? Failure)?.status ?: 0
                val code = (e as? Failure)?.code.orEmpty()
                if (status == 404 || status == 405 || code == "DEVICE_REVOKED") {
                    // 后端未上线 / 设备吊销：静默停用并清空待发队列，避免重试风暴
                    synchronized(lock) {
                        disabled = true
                        queue = mutableListOf()
                        writeQueue(storage, queue)
                    }
                } else if (status == 400) {
                    // 请求体异常：丢弃这批坏数据，避免永久阻塞后续事件
                    synchronized(lock) {
                        val drop = batch.map { it.id }.toSet()
                        queue = queue.filterNot { it.id in drop }.toMutableList()
                        writeQueue(storage, queue)
                    }
                }
                // 网络抖动 / 429 / 5xx：保留队列，等下次触发
            } finally {
                synchronized(lock) { flushing = false }
            }
        }

        /** 切后台时调用一次。 */
        suspend fun flushOnBackground() = flush()

        fun clear() {
            synchronized(lock) {
                queue = mutableListOf()
                writeQueue(storage, queue)
            }
        }

        fun dispose() {
            disposed = true
        }
    }
}
