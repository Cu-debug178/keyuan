package cn.edu.haust.campusassistant

import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import cn.edu.haust.campusassistant.core.common.ChargeRows
import cn.edu.haust.campusassistant.core.common.ChargeTrack
import cn.edu.haust.campusassistant.core.network.ChargeBackend
import cn.edu.haust.campusassistant.ui.screen.formatPowerWatts
import java.io.Closeable
import java.net.InetAddress
import java.net.ServerSocket
import java.net.Socket
import kotlin.concurrent.thread

class ChargeStoreTest {

    private class MemoryDeviceStore(initial: ChargeBackend.StoredDevice? = null) : ChargeBackend.DeviceStore {
        var value: ChargeBackend.StoredDevice? = initial
        override suspend fun load(): ChargeBackend.StoredDevice? = value
        override suspend fun save(value: ChargeBackend.StoredDevice) { this.value = value }
        override suspend fun clear() { value = null }
    }

    private class Captured(
        val method: String,
        val path: String,
        val query: String,
        val body: String,
    )

    private class Reply(
        val status: Int,
        val body: String,
    )

    private class TestServer(private val handler: (Captured) -> Reply) : Closeable {
        private val server = ServerSocket(0, 50, InetAddress.getByName("127.0.0.1"))
        private val worker = thread(isDaemon = true) {
            while (!server.isClosed) {
                val socket = runCatching { server.accept() }.getOrNull() ?: break
                runCatching { serve(socket) }
            }
        }
        val baseUrl: String get() = "http://127.0.0.1:${server.localPort}/api/v1/"

        private fun readLine(input: java.io.InputStream): String? {
            val buf = java.io.ByteArrayOutputStream()
            while (true) {
                val b = input.read()
                if (b < 0) return if (buf.size() == 0) null else buf.toString("ISO-8859-1")
                if (b == '\n'.code) break
                if (b != '\r'.code) buf.write(b)
            }
            return buf.toString("ISO-8859-1")
        }

        private fun serve(socket: Socket) {
            socket.use { s ->
                val input = s.getInputStream()
                val requestLine = readLine(input) ?: return
                val parts = requestLine.split(' ')
                val method = parts.getOrElse(0) { "GET" }
                val target = parts.getOrElse(1) { "/" }
                val headers = LinkedHashMap<String, String>()
                while (true) {
                    val line = readLine(input) ?: break
                    if (line.isEmpty()) break
                    val idx = line.indexOf(':')
                    if (idx > 0) headers[line.substring(0, idx).trim().lowercase()] = line.substring(idx + 1).trim()
                }
                val length = headers["content-length"]?.toIntOrNull() ?: 0
                val bytes = ByteArray(length)
                var read = 0
                while (read < length) {
                    val n = input.read(bytes, read, length - read)
                    if (n < 0) break
                    read += n
                }
                val qIdx = target.indexOf('?')
                val path = if (qIdx >= 0) target.substring(0, qIdx) else target
                val query = if (qIdx >= 0) target.substring(qIdx + 1) else ""
                val reply = handler(Captured(method, path, query, String(bytes, 0, read, Charsets.UTF_8)))
                val payload = reply.body.toByteArray(Charsets.UTF_8)
                val rawHeaders = buildString {
                    append("HTTP/1.1 ${reply.status} OK\r\n")
                    append("Content-Type: application/json; charset=utf-8\r\n")
                    append("Content-Length: ${payload.size}\r\n")
                    append("Connection: close\r\n\r\n")
                }.toByteArray(Charsets.UTF_8)
                val out = s.getOutputStream()
                out.write(rawHeaders)
                out.write(payload)
                out.flush()
            }
        }

        override fun close() {
            runCatching { server.close() }
            worker.join(1000)
        }
    }

    private fun sampleRow(
        provider: String = "zzsx",
        rawName: String = "河科大开元校区乾园8",
        areaId: String = "27",
    ): ChargeRows.Row = ChargeRows.Row(
        key = "$provider|$rawName|$areaId",
        provider = provider,
        providerName = "双新电器",
        name = "乾园8号楼",
        rawName = rawName,
        areaId = areaId,
        zone = "north",
        zoneLabel = "北区",
        stationIds = listOf("SGR00000322"),
        deviceCount = 1,
        totalPorts = 10,
        freePorts = 1,
        chargingPorts = 9,
        maxElapsedMinutes = 120,
        distanceMeters = 65.0,
        lat = 34.6,
        lng = 112.42,
        connectors = emptyList(),
        jumpName = "中州充电",
        jumpAppId = "wx0000000000000001",
        online = true,
        full = false,
    )

    private fun newBackend(server: TestServer): ChargeBackend = ChargeBackend(
        baseUrl = server.baseUrl,
        store = MemoryDeviceStore(ChargeBackend.Credential(token = "cc_dev_test", uid = "uid-1")),
    )

    @Test
    fun `toggleFavorite confirms readback and tracks event`() = runBlocking {
        val favs = LinkedHashSet<String>()
        val events = ArrayList<Pair<String, ChargeTrack.Opts>>()
        TestServer { req ->
            when {
                req.method == "POST" && req.path == "/api/v1/favorites" -> {
                    favs.add("zzsx|河科大开元校区乾园8|27")
                    Reply(200, """{"ok":true}""")
                }
                req.method == "DELETE" && req.path == "/api/v1/favorites" -> {
                    favs.clear()
                    Reply(200, """{"ok":true}""")
                }
                req.method == "GET" && req.path == "/api/v1/favorites" -> {
                    val items = favs.joinToString(",") { """{"key":"$it"}""" }
                    Reply(200, """{"items":[$items]}""")
                }
                else -> Reply(404, """{"code":"NOT_FOUND"}""")
            }
        }.use { server ->
            val store = ChargeStore(
                backendProvider = { newBackend(server) },
                loadRawSnapshot = { null },
                saveRawSnapshot = {},
                trackEvent = { name, opts -> events.add(name to opts) },
            )
            val row = sampleRow()
            assertNull(store.toggleFavorite(row, page = "app/station", campus = "kaiyuan"))
            assertEquals(setOf(row.key), store.state.value.favorites)
            assertEquals("favorite_add", events.last().first)
            assertEquals("app/station", events.last().second.page)
            assertEquals("kaiyuan", events.last().second.campus)

            assertNull(store.toggleFavorite(row, page = "app/chargers", campus = "kaiyuan"))
            assertEquals(emptySet<String>(), store.state.value.favorites)
            assertEquals("favorite_remove", events.last().first)
        }
    }

    @Test
    fun `toggleFavorite returns sync error when readback omits key`() = runBlocking {
        TestServer { req ->
            when {
                req.method == "POST" && req.path == "/api/v1/favorites" -> Reply(200, """{"ok":true}""")
                req.method == "GET" && req.path == "/api/v1/favorites" -> Reply(200, """{"items":[]}""")
                else -> Reply(404, """{"code":"NOT_FOUND"}""")
            }
        }.use { server ->
            val store = ChargeStore({ newBackend(server) }, { null }, {}, { _, _ -> })
            val err = store.toggleFavorite(sampleRow())
            assertEquals("收藏状态未同步，请刷新确认", err)
            assertNull(store.state.value.favorites)
        }
    }

    @Test
    fun `toggleStationNotify and togglePortNotify confirm readback and disable on NOTIFY_DISABLED`() = runBlocking {
        val subs = LinkedHashMap<String, String>()
        var disableNotify = false
        TestServer { req ->
            if (req.path.startsWith("/api/v1/notify") && disableNotify) {
                return@TestServer Reply(403, """{"code":"NOTIFY_DISABLED","error":"服务端未启用空闲提醒"}""")
            }
            when {
                req.method == "POST" && req.path == "/api/v1/notify/subscriptions" -> {
                    val key = if (req.body.contains("port:zzsx:SGR00000322:0")) {
                        "port:zzsx:SGR00000322:0"
                    } else {
                        "zzsx|河科大开元校区乾园8|27"
                    }
                    subs[key] = if (key.startsWith("port:")) "0" else ""
                    Reply(200, """{"item":{"favKey":"$key"}}""")
                }
                req.method == "DELETE" && req.path == "/api/v1/notify/subscriptions" -> {
                    subs.clear()
                    Reply(200, """{"ok":true}""")
                }
                req.method == "GET" && req.path == "/api/v1/notify/subscriptions" -> {
                    val items = subs.entries.joinToString(",") { (k, c) ->
                        """{"favKey":"$k","name":"河科大开元校区乾园8","connectorId":"$c"}"""
                    }
                    Reply(200, """{"items":[$items]}""")
                }
                else -> Reply(404, """{"code":"NOT_FOUND"}""")
            }
        }.use { server ->
            val store = ChargeStore({ newBackend(server) }, { null }, {}, { _, _ -> })
            val row = sampleRow()

            assertNull(store.toggleStationNotify(row))
            assertTrue(store.state.value.subscriptions?.containsKey(row.key) == true)

            assertNull(store.togglePortNotify(row, "SGR00000322", "0"))
            assertTrue(store.state.value.subscriptions?.containsKey("port:zzsx:SGR00000322:0") == true)

            disableNotify = true
            val disabledErr = store.toggleStationNotify(row)
            assertNotNull(disabledErr)
            assertTrue(store.state.value.notifyDisabled)
        }
    }

    @Test
    fun `syncActions with NOTIFY_DISABLED preserves favorites`() = runBlocking {
        TestServer { req ->
            when (req.path) {
                "/api/v1/favorites" -> Reply(200, """{"items":[{"key":"zzsx|河科大开元校区乾园8|27"}]}""")
                "/api/v1/notify/subscriptions" -> Reply(403, """{"code":"NOTIFY_DISABLED"}""")
                else -> Reply(404, """{"code":"NOT_FOUND"}""")
            }
        }.use { server ->
            val store = ChargeStore({ newBackend(server) }, { null }, {}, { _, _ -> })
            store.syncActions()
            assertEquals(setOf("zzsx|河科大开元校区乾园8|27"), store.state.value.favorites)
            assertNull(store.state.value.subscriptions)
            assertTrue(store.state.value.notifyDisabled)
        }
    }

    @Test
    fun `refresh preserves cached rows and marks localCache and stale on network failure`() = runBlocking {
        var failNetwork = false
        var savedJson: String? = null
        TestServer { req ->
            if (failNetwork) return@TestServer Reply(503, """{"code":"DOWN","error":"网关维护中"}""")
            when (req.path) {
                "/api/v1/stations" -> Reply(
                    200,
                    """{"ageSec":5,"stale":false,"total":1,"totalPorts":10,"freePorts":2,"chargingPorts":8,
                        "items":[{"provider":"zzsx","stationId":"S1","name":"河科大开元校区乾园8","areaId":"27","totalPorts":10,"freePorts":2,"chargingPorts":8}]}""",
                )
                else -> Reply(404, """{"code":"NOT_FOUND"}""")
            }
        }.use { server ->
            val store = ChargeStore(
                backendProvider = { newBackend(server) },
                loadRawSnapshot = { savedJson },
                saveRawSnapshot = { savedJson = it },
                trackEvent = { _, _ -> },
            )
            store.refresh(poll = false)
            assertEquals(1, store.state.value.rows.size)
            assertFalse(store.state.value.localCache)
            assertFalse(store.state.value.stale)
            assertNotNull(savedJson)

            failNetwork = true
            store.refresh(poll = false)
            assertEquals(1, store.state.value.rows.size)
            assertTrue(store.state.value.localCache)
            assertTrue(store.state.value.stale)
            assertEquals("网关维护中", store.state.value.error)
        }
    }

    @Test
    fun `formatPowerWatts strips trailing dot zero and keeps decimals`() {
        assertEquals("—", formatPowerWatts(null))
        assertEquals("—", formatPowerWatts(Double.NaN))
        assertEquals("120", formatPowerWatts(120.0))
        assertEquals("120.5", formatPowerWatts(120.5))
    }
}
