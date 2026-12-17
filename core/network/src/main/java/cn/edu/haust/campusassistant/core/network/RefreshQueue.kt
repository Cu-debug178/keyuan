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
