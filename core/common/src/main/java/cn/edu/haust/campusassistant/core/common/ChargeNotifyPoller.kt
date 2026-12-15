package cn.edu.haust.campusassistant.core.common

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull

/**
 * 充电空闲提醒的前台轮询 —— 逐条翻译 `charge-notify-poller.ts`（v0.3.5）。
 *
 * 语义（CONTRACT §8）：服务端检测「忙 → 闲」边沿生成事件；客户端只负责
 * 「拉待处理 → 本地通知展示 → 回执 ack」。**绝不能**在未成功投递时 ack，
 * 否则事件被吞掉、用户永远收不到提醒。
 *
 * 纪律（与参考一致）：
 * - 只在页面可见时轮询；切后台立即停表；
 * - 回到前台立即补一次，不等下一个 60 秒；
 * - 单次最多处理 5 条（避免通知轰炸）；
 * - 只 ack「原生确认投递成功」的事件 ID，且必须属于本批。
 *
 * 纯层不持有线程与定时器：宿主在生命周期协程里调 [tick]，用 [generation]
 * 丢弃过期结果，便于 JVM 直测竞态语义。
 */
class ChargeNotifyPoller(
    private val poll: suspend () -> List<Event>,
    private val ack: suspend (List<Long>) -> Unit,
    /** 返回**实际投递成功**的事件 ID（原生通知插件确认后）。 */
    private val notify: suspend (List<Event>) -> List<Long>,
    private val visible: () -> Boolean = { true },
    private val onError: (Throwable) -> Unit = {},
    private val maxBatch: Int = MAX_BATCH,
) {
    /** 单条待处理事件（对应 `ChargeEventLike`）。 */
    data class Event(
        val id: Long,
        val title: String = "",
        val body: String = "",
        val stationName: String = "",
        val connectorId: String? = null,
    ) {
        /** 兜底标题（服务端缺省时）。 */
        val safeTitle: String get() = title.ifBlank { "有插口空出来了" }

        /** 兜底正文（服务端缺省时），不编造站名。 */
        val safeBody: String
            get() = body.ifBlank {
                (stationName.ifBlank { "充电桩" }) +
                    (connectorId?.takeIf { it.isNotBlank() }?.let { " $it 号口" } ?: "") +
                    " 现在空闲"
            }

        /** 本地通知 ID：与后台 Worker 区间一致（`2_000_000_000 + id % 100_000_000`）。 */
        val notificationId: Int
            get() = NOTIFICATION_ID_BASE + (id % NOTIFICATION_ID_MOD).toInt()
    }

    private var running = false
    private var generation = 0
    private var inFlight: Int? = null
    private var disposed = false

    /** 已启动（`start` 后、`stop` 前）为 true，用于丢弃过期回包。 */
    val currentGeneration: Int get() = generation

    fun isRunning(): Boolean = running

    fun isDisposed(): Boolean = disposed

    /**
     * 跑一轮：不可见 / 上一轮未结束 / 已释放 → 直接跳过。
     * 返回本轮实际 ack 的事件 ID（便于测试与日志）。
     */
    suspend fun tick(): List<Long> {
        if (disposed || inFlight == generation || !visible()) return emptyList()
        val current = generation
        inFlight = current
        try {
            val events = poll()
            if (current != generation || !visible()) return emptyList()
            val batch = events
                .filter { it.id > 0 }
                .take(maxBatch)
            if (batch.isEmpty()) return emptyList()
            val delivered = notify(batch)
            if (current != generation) return emptyList()
            // 只 ack 本批内且**确实投递成功**的 ID，去重
            val inBatch = batch.map { it.id }.toSet()
            val ids = delivered.distinct().filter { it in inBatch }
            if (ids.isNotEmpty()) ack(ids)
            return ids
        } catch (e: Throwable) {
            if (current == generation) onError(e)
            return emptyList()
        } finally {
            if (inFlight == current) inFlight = null
        }
    }

    /** 启动轮询（宿主负责按 [intervalMs] 反复调用 [tick]）。 */
    fun start() {
        if (running || disposed) return
        running = true
        generation++
    }

    /** 停止：作废进行中的轮询结果，后续回包一律丢弃。 */
    fun stop() {
        running = false
        generation++
    }

    fun dispose() {
        stop()
        disposed = true
    }

    companion object {
        /** 单次最多展示 5 条提醒（参考 `MAX_BATCH`）。 */
        const val MAX_BATCH = 5

        /** 通知 ID 起始值（与参考原生 Worker 共用同一段，天然去重）。 */
        const val NOTIFICATION_ID_BASE = 2_000_000_000
        const val NOTIFICATION_ID_MOD = 100_000_000

        /** 从 `/notify/pending` 的 `items` 解析事件；非法条目直接跳过。 */
        fun decodeItems(items: List<JsonObject>): List<Event> = items.mapNotNull { obj ->
            val id = (obj["id"] as? JsonPrimitive)?.contentOrNull?.toDoubleOrNull()
                ?: return@mapNotNull null
            if (id <= 0 || id % 1.0 != 0.0) return@mapNotNull null
            Event(
                id = id.toLong(),
                title = (obj["title"] as? JsonPrimitive)?.contentOrNull.orEmpty().trim(),
                body = (obj["body"] as? JsonPrimitive)?.contentOrNull.orEmpty().trim(),
                stationName = (obj["stationName"] as? JsonPrimitive)?.contentOrNull.orEmpty().trim(),
                connectorId = (obj["connectorId"] as? JsonPrimitive)?.contentOrNull?.trim()
                    ?.takeIf { it.isNotEmpty() },
            )
        }

        /** 解析整个 `/notify/pending` 响应体（`{items:[...]}`）。 */
        fun decodeResponse(root: JsonObject): List<Event> {
            val array = root["items"] as? JsonArray ?: return emptyList()
            return decodeItems(array.filterIsInstance<JsonObject>())
        }

        /**
         * 前台应用内横幅的投递决策（#09 / F3 回归）。
         *
         * 前台一次只能展示一条横幅（[Reminders.banner]），因此**只能确认（ack）
         * 真正展示的那一条**；横幅正被占用时不确认任何事件，其余事件留在服务端
         * 等待下一轮，否则它们会被静默吞掉、永远不会再推给用户。
         *
         * 返回值必须只包含「确实展示给用户」的事件 ID；空列表表示本轮未投递。
         */
        fun foregroundBannerAck(events: List<Event>, bannerBusy: Boolean): List<Long> {
            if (bannerBusy) return emptyList()
            val first = events.firstOrNull() ?: return emptyList()
            return listOf(first.id)
        }
    }
}
