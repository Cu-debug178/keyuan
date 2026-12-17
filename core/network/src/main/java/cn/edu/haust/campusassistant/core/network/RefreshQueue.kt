package cn.edu.haust.campusassistant.core.network

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

/** Coalesces a matching request and serializes different requests sharing the same session. */
class RefreshQueue {
    private val serial = Mutex()
    private val pending = mutableMapOf<String, CompletableDeferred<Unit>>()

    suspend fun run(key: String, refresh: suspend () -> Unit) {
        val own = CompletableDeferred<Unit>()
        val active = synchronized(pending) { pending.getOrPut(key) { own } }
        if (active !== own) return active.await()
        try {
            serial.withLock { refresh() }
            own.complete(Unit)
        } catch (failure: Throwable) {
            own.completeExceptionally(failure)
            throw failure
        } finally {
            synchronized(pending) { pending.remove(key) }
        }
    }
}

/** 原仓 engine-queue.ts:104-149 的退役数据分步幂等迁移。 */
enum class RetirementStep { REMINDERS, CREDENTIALS, COOKIES }

/**
 * 分步幂等迁移执行器：
 * - 每步成功后立即持久化该步完成标记，部分失败时不提前标记整体完成；
 * - 下次重试只补跑未成功步骤；全部成功后写入整体 complete 标记。
 */
class RetirementMigration(
    private val storage: RetirementStorage,
) {
    suspend fun runRetirementSteps(steps: List<Pair<RetirementStep, suspend () -> Unit>>): Boolean {
        if (storage.get(RETIREMENT_COMPLETE_KEY) == "complete") return true

        val markers = LinkedHashMap<String, Boolean>()
        val raw = storage.get(RETIREMENT_STEPS_KEY)
        if (!raw.isNullOrBlank()) {
            runCatching {
                val obj = kotlinx.serialization.json.Json.parseToJsonElement(raw).jsonObject
                obj.forEach { (k, v) ->
                    val b = v.jsonPrimitive.booleanOrNull
                    if (b == true) markers[k] = true
                }
            }
        }

        var allSucceeded = true
        for ((step, run) in steps) {
            val key = step.name.lowercase()
            if (markers[key] == true) continue
            try {
                run()
                markers[key] = true
                runCatching {
                    storage.set(
                        RETIREMENT_STEPS_KEY,
                        kotlinx.serialization.json.JsonObject(
                            markers.mapValues { (_, v) -> kotlinx.serialization.json.JsonPrimitive(v) },
                        ).toString(),
                    )
                }
            } catch (_: Throwable) {
                allSucceeded = false
            }
        }

        if (allSucceeded && steps.all { markers[it.first.name.lowercase()] == true }) {
            runCatching { storage.set(RETIREMENT_COMPLETE_KEY, "complete") }
            return true
        }
        return false
    }

    interface RetirementStorage {
        fun get(key: String): String?
        fun set(key: String, value: String)
    }

    companion object {
        const val RETIREMENT_COMPLETE_KEY = "haust.storage.retirement.v1"
        const val RETIREMENT_STEPS_KEY = "haust.storage.retirement.v1.steps"
    }
}


/** 原仓 engine-queue.ts:1-102 的串行优先级队列纯 Kotlin 模型。 */
enum class EnginePriority(val rank: Int) { LOW(0), NORMAL(1), HIGH(2) }

/**
 * 单通道串行队列：同刻仅 1 个任务活动（不打断在途任务），等待队列 HIGH > NORMAL > LOW，
 * 同优先级 FIFO；错误由调用方处理，模型仅负责出队顺序/晋升/计数。
 */
class EngineQueue {
    private val queues = linkedMapOf(
        EnginePriority.HIGH to ArrayDeque<Entry>(),
        EnginePriority.NORMAL to ArrayDeque<Entry>(),
        EnginePriority.LOW to ArrayDeque<Entry>(),
    )
    private var active = false

    class Entry(val key: String?, val priority: EnginePriority)

    fun isBusy(): Boolean = active

    fun enqueue(key: String? = null, priority: EnginePriority = EnginePriority.NORMAL): Entry {
        val entry = Entry(key, priority)
        queues.getValue(priority).addLast(entry)
        return entry
    }

    /** 取下一条待执行任务并置为活动；无任务返回 null。 */
    fun takeNext(): Entry? {
        if (active) return null
        val next = queues.getValue(EnginePriority.HIGH).removeFirstOrNull()
            ?: queues.getValue(EnginePriority.NORMAL).removeFirstOrNull()
            ?: queues.getValue(EnginePriority.LOW).removeFirstOrNull()
            ?: return null
        active = true
        return next
    }

    /** 任务完成/失败后释放活动位（可由下一次 takeNext 继续出队）。 */
    fun finishCurrent() {
        active = false
    }

    /** 将等待中的 key 从低于 priority 的队列移到目标优先级尾部（同 createEngineQueue.promote）。 */
    fun promote(key: String, priority: EnginePriority): Boolean {
        for (current in listOf(EnginePriority.NORMAL, EnginePriority.LOW)) {
            if (current.rank >= priority.rank) continue
            val index = queues.getValue(current).indexOfFirst { it.key == key }
            if (index == -1) continue
            val entry = queues.getValue(current).removeAt(index)
            queues.getValue(priority).addLast(Entry(key, priority))
            return true
        }
        return false
    }

    fun pendingCount(minPriority: EnginePriority = EnginePriority.LOW): Int =
        EnginePriority.entries.filter { it.rank >= minPriority.rank }
            .sumOf { queues.getValue(it).size }

    fun hasPendingHigherThan(priority: EnginePriority): Boolean =
        EnginePriority.entries.any { it.rank > priority.rank && queues.getValue(it).isNotEmpty() }

    companion object {
        /** openInApp 是否可因忙碌窗口拒绝并发打开（原仓 canOpenInAppOverlay）。 */
        fun canOpenInAppOverlay(opening: Boolean, authOverlayBusy: Boolean): Boolean =
            !opening && !authOverlayBusy
    }
}
