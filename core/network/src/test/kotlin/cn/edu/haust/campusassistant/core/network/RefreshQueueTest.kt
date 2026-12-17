package cn.edu.haust.campusassistant.core.network

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.async
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.yield
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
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

    @Test
    fun retirementMigrationPersistsCompletedStepsAndRetriesOnlyUnfinished() = runBlocking {
        val store = mutableMapOf<String, String>()
        val storage = object : RetirementMigration.RetirementStorage {
            override fun get(key: String): String? = store[key]
            override fun set(key: String, value: String) { store[key] = value }
        }
        val migration = RetirementMigration(storage)
        var credentialsRuns = 0
        var cookiesRuns = 0
        val steps = listOf<Pair<RetirementStep, suspend () -> Unit>>(
            RetirementStep.REMINDERS to { /* already done marker below */ },
            RetirementStep.CREDENTIALS to { credentialsRuns++; throw IllegalStateException("temporary") },
            RetirementStep.COOKIES to { cookiesRuns++ },
        )
        // reminders marker pre-existing: must be skipped, credentials fails, cookies still runs.
        store[RetirementMigration.RETIREMENT_STEPS_KEY] = """{"reminders":true}"""
        assertEquals(false, migration.runRetirementSteps(steps))
        assertEquals(1, credentialsRuns)
        assertEquals(1, cookiesRuns)
        assertEquals(null, store[RetirementMigration.RETIREMENT_COMPLETE_KEY])

        val retry = listOf<Pair<RetirementStep, suspend () -> Unit>>(
            RetirementStep.REMINDERS to { throw AssertionError("completed step rerun") },
            RetirementStep.CREDENTIALS to { credentialsRuns++ },
            RetirementStep.COOKIES to { cookiesRuns++ },
        )
        assertEquals(true, migration.runRetirementSteps(retry))
        assertEquals("complete", store[RetirementMigration.RETIREMENT_COMPLETE_KEY])
        // Completed migration returns true without re-running any step.
        assertEquals(true, migration.runRetirementSteps(listOf(RetirementStep.COOKIES to { throw AssertionError("done rerun") })))
    }

    @Test
    fun engineQueueServesHighBeforeNormalBeforeLowPromotesKeysAndGuardsOverlay() {
        val q = EngineQueue()
        assertFalse(q.isBusy())
        assertEquals(0, q.pendingCount())
        assertTrue(EngineQueue.canOpenInAppOverlay(opening = false, authOverlayBusy = false))
        assertFalse(EngineQueue.canOpenInAppOverlay(opening = true, authOverlayBusy = false))
        assertFalse(EngineQueue.canOpenInAppOverlay(opening = false, authOverlayBusy = true))

        q.enqueue("low", EnginePriority.LOW)
        q.enqueue("normal", EnginePriority.NORMAL)
        q.enqueue("high", EnginePriority.HIGH)
        assertEquals(3, q.pendingCount())
        assertEquals(2, q.pendingCount(EnginePriority.NORMAL))
        assertTrue(q.hasPendingHigherThan(EnginePriority.NORMAL))
        assertEquals("high", q.takeNext()?.key)
        assertTrue(q.isBusy())
        assertNull(q.takeNext())
        q.finishCurrent()
        assertFalse(q.isBusy())

        // Promote waiting normal to high; promoted key served before old low.
        assertTrue(q.promote("normal", EnginePriority.HIGH))
        assertFalse(q.promote("missing", EnginePriority.HIGH))
        // Promoted entry keeps its original priority field? Upstream entry sits in high queue and is dequeued next.
        assertEquals("normal", q.takeNext()?.key)
        q.finishCurrent()
        assertEquals("low", q.takeNext()?.key)
        q.finishCurrent()
        assertNull(q.takeNext())
        assertEquals(0, q.pendingCount())
    }
}
