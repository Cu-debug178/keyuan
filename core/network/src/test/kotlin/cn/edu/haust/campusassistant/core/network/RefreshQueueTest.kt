package cn.edu.haust.campusassistant.core.network

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.async
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.yield
import org.junit.Assert.assertEquals
import org.junit.Test

class RefreshQueueTest {
    @Test
    fun duplicateRequestsShareWorkWhileDifferentKeysWaitTheirTurn() = runBlocking {
        val refreshes = RefreshQueue()
        val release = CompletableDeferred<Unit>()
        val trace = mutableListOf<String>()
        val first = async {
            refreshes.run("eams") { trace += "start"; release.await(); trace += "end" }
        }
        yield()
        val duplicate = async { refreshes.run("eams") { trace += "duplicate" } }
        val distinct = async { refreshes.run("chaoxing") { trace += "chaoxing" } }
        yield()
        assertEquals(listOf("start"), trace)
        release.complete(Unit)
        first.await()
        duplicate.await()
        distinct.await()
        assertEquals(listOf("start", "end", "chaoxing"), trace)
    }
}
