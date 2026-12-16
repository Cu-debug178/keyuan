package cn.edu.haust.campusassistant.core.common

import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 充电埋点回归测试 —— 对齐 `kx_ref/apps/web/tests/charge-track-test.mjs`：
 * 1. 访客 ID 稳定且格式为 `kxm-{24 hex}`
 * 2. 非白名单事件静默丢弃
 * 3. GPS / 学号 / 密码 / Cookie / Token 等敏感键必须被剔除
 * 4. 队列上限 80，重启后恢复，批量 20
 * 5. 404 / 405 / DEVICE_REVOKED 后静默停用且不再发请求
 * 6. 400 丢弃本批坏数据，400 以外保留队列
 */
class ChargeTrackTest {

    private class MemoryStorage : ChargeTrack.Storage {
        private val map = LinkedHashMap<String, String>()
        override fun get(key: String): String? = map[key]
        override fun put(key: String, value: String) {
            map[key] = value
        }

        override fun remove(key: String) {
            map.remove(key)
        }

        fun raw(key: String): String? = map[key]
    }

    private class TestFailure(override val status: Int, override val code: String) :
        RuntimeException("HTTP $status $code"), ChargeTrack.Failure

    @Test
    fun `visitor id is stable and matches pattern`() {
        val storage = MemoryStorage()
        val first = ChargeTrack.getOrCreateVisitorId(storage)
        assertTrue("first=$first", Regex("^kxm-[0-9a-f]{24}$").matches(first))
        assertEquals(first, ChargeTrack.getOrCreateVisitorId(storage))
        assertEquals(first, storage.raw(ChargeTrack.VISITOR_ID_KEY))
    }

    @Test
    fun `non whitelisted event is dropped silently`() {
        val tracker = ChargeTrack.Tracker(send = { }, storage = MemoryStorage())
        assertFalse(tracker.track("evil_event"))
        assertEquals(0, tracker.pendingCount())
        assertTrue(ChargeTrack.ALLOWED_EVENTS.contains("station_view"))
        assertEquals(11, ChargeTrack.ALLOWED_EVENTS.size)
    }

    @Test
    fun `sensitive props are stripped`() {
        val sent = mutableListOf<ChargeTrack.Payload>()
        val tracker = ChargeTrack.Tracker(
            send = { sent.add(it) },
            storage = MemoryStorage(),
            now = { 1_763_000_000_000L },
        )
        assertTrue(
            tracker.track(
                "station_view",
                ChargeTrack.Opts(
                    page = "app/station",
                    campus = "kaiyuan",
                    provider = "zzsx",
                    stationId = "SGR00000322",
                    props = mapOf(
                        "tab" to "devices",
                        "lat" to 34.5969,
                        "lng" to 112.4208,
                        "studentId" to "20230001",
                        "username" to "alice",
                        "password" to "secret",
                        "cookie" to "JSESSIONID=1",
                        "token" to "cc_dev_secret",
                    ),
                ),
            ),
        )
        assertEquals(1, tracker.pendingCount())
        runBlocking { tracker.flush() }
        assertEquals(0, tracker.pendingCount())
        assertEquals(1, sent.size)
        assertEquals("android", sent[0].device)
        assertEquals(1, sent[0].events.size)
        assertEquals(mapOf("tab" to "devices"), sent[0].events[0].props)
        assertEquals("app/station", sent[0].events[0].page)
        assertEquals("kaiyuan", sent[0].events[0].campus)
    }

    @Test
    fun `queue caps at 80 and restores after restart`() {
        val storage = MemoryStorage()
        val offline = ChargeTrack.Tracker(
            send = { throw TestFailure(503, "") },
            storage = storage,
            now = { 1_763_000_000_000L },
        )
        repeat(95) { i ->
            offline.track("page_view", ChargeTrack.Opts(page = "app/p-$i"))
        }
        assertEquals(80, offline.pendingCount())
        val stored = storage.raw(ChargeTrack.QUEUE_KEY)
        assertNotNull(stored)
        assertTrue(stored!!.contains("app/p-15"))
        assertTrue(stored.contains("app/p-94"))

        val batches = mutableListOf<Int>()
        val online = ChargeTrack.Tracker(
            send = { batches.add(it.events.size) },
            storage = storage,
        )
        assertEquals(80, online.pendingCount())
        runBlocking { online.flush() }
        assertEquals(listOf(20), batches)
        assertEquals(60, online.pendingCount())
        runBlocking { online.flushOnBackground() }
        assertEquals(listOf(20, 20), batches)
        assertEquals(40, online.pendingCount())
    }

    @Test
    fun `404 405 and revoked disable tracker permanently`() {
        for (failure in listOf(
            TestFailure(404, ""),
            TestFailure(405, ""),
            TestFailure(401, "DEVICE_REVOKED"),
        )) {
            val storage = MemoryStorage()
            var calls = 0
            val tracker = ChargeTrack.Tracker(
                send = {
                    calls++
                    throw failure
                },
                storage = storage,
            )
            tracker.track("page_view", ChargeTrack.Opts(page = "app/chargers"))
            runBlocking { tracker.flush() }
            assertEquals(1, calls)
            assertTrue(tracker.isDisabled())
            assertEquals(0, tracker.pendingCount())
            assertFalse(tracker.track("page_view", ChargeTrack.Opts(page = "app/station")))
            runBlocking { tracker.flush() }
            assertEquals(1, calls)
            assertNull(storage.raw(ChargeTrack.QUEUE_KEY))
        }
    }

    @Test
    fun `400 drops the batch while other failures keep it`() {
        val storage = MemoryStorage()
        var failStatus = 400
        val tracker = ChargeTrack.Tracker(
            send = {
                if (failStatus > 0) throw TestFailure(failStatus, "")
            },
            storage = storage,
        )
        repeat(3) { tracker.track("page_view", ChargeTrack.Opts(page = "app/x")) }
        runBlocking { tracker.flush() }
        assertEquals(0, tracker.pendingCount())
        assertFalse(tracker.isDisabled())

        failStatus = 500
        repeat(3) { tracker.track("page_view", ChargeTrack.Opts(page = "app/y")) }
        runBlocking { tracker.flush() }
        assertEquals(3, tracker.pendingCount())
        assertFalse(tracker.isDisabled())
    }

    @Test
    fun `mapped API failures preserve retry classification`() = runBlocking {
        val cases = listOf(
            Triple(404, "", true), Triple(405, "", true), Triple(401, "DEVICE_REVOKED", true),
            Triple(400, "INVALID_BATCH", false), Triple(429, "DEVICE_RATE_LIMITED", false),
            Triple(500, "", false),
        )
        for ((status, code, disables) in cases) {
            val tracker = ChargeTrack.Tracker(send = {
                throw ChargeTrack.FailureException(status, code, IllegalStateException("HTTP $status"))
            })
            assertTrue(tracker.track("page_view"))
            tracker.flush()
            assertEquals(disables, tracker.isDisabled())
            assertEquals(if (status == 429 || status == 500) 1 else 0, tracker.pendingCount())
        }
    }

    @Test
    fun `reaching one batch immediately triggers a flush`() = runBlocking {
        val sent = mutableListOf<ChargeTrack.Payload>()
        lateinit var tracker: ChargeTrack.Tracker
        tracker = ChargeTrack.Tracker(
            send = { sent += it },
            onThresholdReached = { runBlocking { tracker.flush() } },
        )
        repeat(19) { assertTrue(tracker.track("page_view")) }
        assertTrue(sent.isEmpty())
        assertTrue(tracker.track("page_view"))
        assertEquals(20, sent.single().events.size)
        assertEquals(0, tracker.pendingCount())
    }

    @Test
    fun `first batch is the oldest events`() {
        val captured = mutableListOf<String?>()
        val tracker = ChargeTrack.Tracker(
            send = { payload ->
                payload.events.forEach { captured.add(it.page) }
            },
            storage = MemoryStorage(),
        )
        repeat(25) { i -> tracker.track("page_view", ChargeTrack.Opts(page = "p$i")) }
        runBlocking { tracker.flush() }
        assertEquals((0 until 20).map { "p$it" }, captured)
        assertEquals(5, tracker.pendingCount())
    }

    @Test
    fun `sanitize props limits to sixteen entries and truncates strings`() {
        val props = LinkedHashMap<String, Any?>()
        repeat(20) { props["k$it"] = "v$it" }
        val clean = ChargeTrack.sanitizeProps(props)!!
        assertEquals(16, clean.size)

        val long = ChargeTrack.sanitizeProps(mapOf("note" to "x".repeat(300), "ok" to true))!!
        assertEquals(128, (long["note"] as String).length)
        assertEquals(true, long["ok"])
        assertNull(ChargeTrack.sanitizeProps(emptyMap()))
        assertNull(ChargeTrack.sanitizeProps(mapOf("token" to "secret")))
    }

    @Test
    fun `channel values are capped at documented lengths`() {
        val tracker = ChargeTrack.Tracker(send = { }, storage = MemoryStorage())
        tracker.track(
            "page_view",
            ChargeTrack.Opts(
                page = "p".repeat(400),
                campus = "c".repeat(100),
                provider = "r".repeat(100),
                stationId = "s".repeat(100),
            ),
        )
        val event = runBlocking {
            var captured: ChargeTrack.Event? = null
            val t = ChargeTrack.Tracker(
                send = { captured = it.events.first() },
                storage = MemoryStorage(),
            )
            t.track(
                "page_view",
                ChargeTrack.Opts(
                    page = "p".repeat(400),
                    campus = "c".repeat(100),
                    provider = "r".repeat(100),
                    stationId = "s".repeat(100),
                ),
            )
            t.flush()
            captured
        }
        assertEquals(255, event!!.page!!.length)
        assertEquals(64, event.campus!!.length)
        assertEquals(64, event.provider!!.length)
        assertEquals(64, event.stationId!!.length)
    }

    @Test
    fun `event ids are unique and prefixed`() {
        val ids = (0 until 20).map { ChargeTrack.makeEventId(1_763_000_000_000L) }.toSet()
        assertEquals(20, ids.size)
        assertTrue(ids.all { it.startsWith("ev-") })
    }

    @Test
    fun `payload serializes source for charge backend analytics`() = runBlocking {
        val sent = mutableListOf<ChargeTrack.Payload>()
        val tracker = ChargeTrack.Tracker(
            send = { sent.add(it) },
            storage = MemoryStorage(),
            device = "android",
            source = "kexiaomiao-android",
            now = { 1_763_000_000_000L },
        )
        assertTrue(tracker.track("page_view", ChargeTrack.Opts(page = "app/chargers")))
        tracker.flush()
        val payload = sent.single()
        assertEquals("kexiaomiao-android", payload.source)
        assertEquals("android", payload.device)
        val json = payload.toJson().toString()
        assertTrue(json.contains(""""source":"kexiaomiao-android""""))
    }
}
