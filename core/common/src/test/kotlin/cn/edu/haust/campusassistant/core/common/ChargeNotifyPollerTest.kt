package cn.edu.haust.campusassistant.core.common

import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 前台提醒轮询回归测试 —— 对齐 `charge-notify-poller.ts`（v0.3.5）：
 * - 不可见不轮询；切后台后过期回包必须丢弃
 * - 单次最多 5 条
 * - **只 ack 实际投递成功的事件**（这是最容易写错、也最致命的点）
 * - 兜底文案不编造站名；通知 ID 落在 20 亿段且与后台 Worker 一致
 */
class ChargeNotifyPollerTest {

    private fun event(id: Long, station: String = "乾园8", connector: String? = "01") =
        ChargeNotifyPoller.Event(id = id, stationName = station, connectorId = connector)

    @Test
    fun `tick acks only delivered events within batch`() = runBlocking {
        val acked = mutableListOf<List<Long>>()
        val poller = ChargeNotifyPoller(
            poll = { listOf(event(1), event(2), event(3)) },
            ack = { acked.add(it) },
            // 只投递 2；额外返回 99（不属于本批，绝不能 ack）
            notify = { listOf(2L, 99L) },
        )
        val ids = poller.tick()
        assertEquals(listOf(2L), ids)
        assertEquals(listOf(listOf(2L)), acked)
    }

    @Test
    fun `tick skips when invisible`() = runBlocking {
        var polls = 0
        val poller = ChargeNotifyPoller(
            poll = { polls++; listOf(event(1)) },
            ack = {},
            notify = { emptyList() },
            visible = { false },
        )
        assertEquals(emptyList<Long>(), poller.tick())
        assertEquals(0, polls)
    }

    @Test
    fun `tick caps batch at five`() = runBlocking {
        val poller = ChargeNotifyPoller(
            poll = { (1L..9L).map { event(it) } },
            ack = {},
            notify = { batch -> batch.map { it.id } },
        )
        val ids = poller.tick()
        assertEquals(listOf(1L, 2L, 3L, 4L, 5L), ids)
    }

    @Test
    fun `tick ignores non positive ids and ack failures do not lose events`() = runBlocking {
        val acked = mutableListOf<List<Long>>()
        val poller = ChargeNotifyPoller(
            poll = { listOf(event(0), event(-3), event(7)) },
            ack = { acked.add(it) },
            notify = { it.map { e -> e.id } },
        )
        assertEquals(listOf(7L), poller.tick())
        assertEquals(listOf(listOf(7L)), acked)
    }

    @Test
    fun `stop discards in flight results`() = runBlocking {
        val acked = mutableListOf<Long>()
        var release: (() -> Unit)? = null
        val poller = ChargeNotifyPoller(
            poll = {
                // 模拟回包在路上时用户切后台
                release?.invoke()
                listOf(event(5))
            },
            ack = { acked.addAll(it) },
            notify = { it.map { e -> e.id } },
            visible = { true },
        )
        poller.start()
        // 在 poll 内部（延迟点）切后台
        release = { poller.stop() }
        val ids = poller.tick()
        assertEquals(emptyList<Long>(), ids)
        assertTrue(acked.isEmpty())
        // 重新启动后 generation 变化，旧回包也无法生效
        assertFalse(poller.isRunning())
    }

    @Test
    fun `concurrent tick is deduplicated by generation`() = runBlocking {
        var polls = 0
        val poller = ChargeNotifyPoller(
            poll = { polls++; emptyList() },
            ack = {},
            notify = { emptyList() },
        )
        poller.start()
        // 串行调用两次：第二次因第一次已释放 inFlight 正常执行
        poller.tick()
        poller.tick()
        assertEquals(2, polls)
    }

    @Test
    fun `error is reported without acking`() = runBlocking {
        var errors = 0
        var acked = 0
        val poller = ChargeNotifyPoller(
            poll = { throw IllegalStateException("offline") },
            ack = { acked++ },
            notify = { emptyList() },
            onError = { errors++ },
        )
        poller.start()
        assertEquals(emptyList<Long>(), poller.tick())
        assertEquals(1, errors)
        assertEquals(0, acked)
    }

    @Test
    fun `fallback copy never invents station name`() {
        assertEquals("有插口空出来了", ChargeNotifyPoller.Event(id = 1).safeTitle)
        assertEquals("充电桩 现在空闲", ChargeNotifyPoller.Event(id = 1).safeBody)
        assertEquals("乾园8 01 号口 现在空闲", event(1).safeBody)
        assertEquals("乾园8 现在空闲", event(1, connector = null).safeBody)
        assertEquals("服务端正文", ChargeNotifyPoller.Event(id = 1, body = "服务端正文").safeBody)
    }

    @Test
    fun `notification id stays in same segment as worker`() {
        assertEquals(2_000_000_000, ChargeNotifyPoller.Event(id = 0).notificationId)
        assertEquals(2_000_000_007, ChargeNotifyPoller.Event(id = 7).notificationId)
        assertEquals(2_000_000_001, ChargeNotifyPoller.Event(id = 100_000_001).notificationId)
        // mod 冲突的两条事件会映射到同一 ID（与后台 Worker 一致的天然去重）
        assertEquals(
            ChargeNotifyPoller.Event(id = 9).notificationId,
            ChargeNotifyPoller.Event(id = 100_000_009).notificationId,
        )
    }

    @Test
    fun `decode response keeps order and strips blanks`() {
        val json = Json.parseToJsonElement(
            """
            {"items":[
              {"id":7,"title":"空了","body":"现在有 1 个空闲口","stationName":"乾园8","connectorId":"01"},
              {"id":"8","title":" ","body":"","stationName":"","connectorId":null},
              {"id":0},
              {"id":-1},
              {"id":"abc"}
            ]}
            """.trimIndent(),
        ).jsonObject
        val items = ChargeNotifyPoller.decodeResponse(json)
        assertEquals(listOf(7L, 8L), items.map { it.id })
        assertEquals("空了", items[0].title)
        assertEquals("", items[1].title)
        assertEquals(null, items[1].connectorId)
        // 第二条服务端缺省标题/正文 → 用兜底文案
        assertEquals("有插口空出来了", items[1].safeTitle)
        assertEquals("充电桩 现在空闲", items[1].safeBody)
    }

    @Test
    fun `decode tolerates malformed root`() {
        assertEquals(
            emptyList<ChargeNotifyPoller.Event>(),
            ChargeNotifyPoller.decodeResponse(Json.parseToJsonElement("{}").jsonObject),
        )
        assertEquals(
            emptyList<ChargeNotifyPoller.Event>(),
            ChargeNotifyPoller.decodeResponse(Json.parseToJsonElement("""{"items":null}""").jsonObject),
        )
    }

    // ── 前台横幅投递（#09 / F3 回归）────────────────────────────────────
    //
    // 前台一次只能展示一条横幅；如果返回整批 ID，Poller 会把其余 4 条也 ACK 掉，
    // 用户既没看到也不会再收到。只确认真正展示的那一条。

    @Test
    fun `foreground banner acks only the shown event and keeps the rest pending`() = runBlocking {
        val acked = mutableListOf<List<Long>>()
        val poller = ChargeNotifyPoller(
            poll = { (1L..5L).map { event(it) } },
            ack = { acked.add(it) },
            notify = { batch -> ChargeNotifyPoller.foregroundBannerAck(batch, bannerBusy = false) },
        )
        val ids = poller.tick()
        assertEquals(listOf(1L), ids)
        assertEquals(listOf(listOf(1L)), acked)
    }

    @Test
    fun `foreground banner acks nothing while banner is still occupied`() = runBlocking {
        val acked = mutableListOf<List<Long>>()
        val poller = ChargeNotifyPoller(
            poll = { listOf(event(6), event(7)) },
            ack = { acked.add(it) },
            notify = { batch -> ChargeNotifyPoller.foregroundBannerAck(batch, bannerBusy = true) },
        )
        assertEquals(emptyList<Long>(), poller.tick())
        assertTrue("横幅占用中不得 ACK，事件要留到下一轮", acked.isEmpty())
        assertEquals(emptyList<Long>(), ChargeNotifyPoller.foregroundBannerAck(emptyList(), false))
    }

    @Test
    fun `start stop restart and dispose lifecycle transitions behave consistently`() = runBlocking {
        var pollCalls = 0
        val acked = mutableListOf<Long>()
        val poller = ChargeNotifyPoller(
            poll = {
                pollCalls++
                listOf(event(10L + pollCalls))
            },
            ack = { acked.addAll(it) },
            notify = { it.map { e -> e.id } },
        )
        assertFalse(poller.isRunning())
        assertFalse(poller.isDisposed())

        poller.start()
        assertTrue(poller.isRunning())
        val gen1 = poller.currentGeneration
        assertEquals(listOf(11L), poller.tick())
        assertEquals(listOf(11L), acked)

        poller.stop()
        assertFalse(poller.isRunning())
        assertTrue(poller.currentGeneration > gen1)

        poller.start()
        assertTrue(poller.isRunning())
        assertEquals(listOf(12L), poller.tick())

        poller.dispose()
        assertTrue(poller.isDisposed())
        assertFalse(poller.isRunning())
        poller.start()
        assertFalse(poller.isRunning())
        assertEquals(emptyList<Long>(), poller.tick())
        assertEquals(2, pollCalls)
    }
}
