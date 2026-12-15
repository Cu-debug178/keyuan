package cn.edu.haust.campusassistant.core.network

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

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
