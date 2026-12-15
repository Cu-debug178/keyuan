package cn.edu.haust.campusassistant.core.network

import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.BufferedReader
import java.io.Closeable
import java.io.InputStreamReader
import java.net.InetAddress
import java.net.ServerSocket
import java.net.Socket
import java.util.concurrent.CopyOnWriteArrayList
import kotlin.concurrent.thread

/**
 * `ChargeBackend` 回归测试 —— 对齐 `kx_ref/apps/web/tests/charge-backend-test.mjs`：
 * 1. 首次无令牌注册 → 持久化 → 后续复用，不重复注册
 * 2. 401 DEVICE_INVALID → 清令牌换新 UID 重注册，至多 1 次
 * 3. 401 DEVICE_REVOKED → 终态持久化，重启也不再注册、不再发请求
 * 4. 429 → 读取 Retry-After，冷却期内不打网络
 * 5. 收藏小写 body / 订阅大写 body / DELETE 中文 key URL 编码
 * 6. site 中文 name 百分号编码；connectors 缺失/null → 空数组，非数组 → 报错
 * 7. 并发首启只注册一次；请求头 X-Poll / X-Visitor / UA
 */
class ChargeBackendTest {

    private class Captured(
        val method: String,
        val path: String,
        val query: String,
        val headers: Map<String, String>,
        val body: String,
    )

    private class Reply(
        val status: Int,
        val body: String,
        val headers: Map<String, String> = emptyMap(),
    )

    private class TestServer(private val handler: (Captured) -> Reply) : Closeable {
        private val server = ServerSocket(0, 50, InetAddress.getByName("127.0.0.1"))
        val calls = CopyOnWriteArrayList<Captured>()
        private val worker = thread(isDaemon = true) {
            while (!server.isClosed) {
                val socket = runCatching { server.accept() }.getOrNull() ?: break
                thread(isDaemon = true) { runCatching { serve(socket) } }
            }
        }
        val baseUrl: String get() = "http://127.0.0.1:${server.localPort}/api/v1/"

        /** 按字节读一行（HTTP 头是 ASCII；请求体必须按 Content-Length 字节读，不能按字符读）。 */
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
                val headerMap = LinkedHashMap<String, String>()
                while (true) {
                    val line = readLine(input) ?: break
                    if (line.isEmpty()) break
                    val idx = line.indexOf(':')
                    if (idx > 0) headerMap[line.substring(0, idx).trim().lowercase()] = line.substring(idx + 1).trim()
                }
                val length = headerMap["content-length"]?.toIntOrNull() ?: 0
                val bodyBytes = ByteArray(length)
                var read = 0
                while (read < length) {
                    val n = input.read(bodyBytes, read, length - read)
                    if (n < 0) break
                    read += n
                }
                val body = String(bodyBytes, 0, read, Charsets.UTF_8)
                val qIdx = target.indexOf('?')
                val path = if (qIdx >= 0) target.substring(0, qIdx) else target
                val query = if (qIdx >= 0) target.substring(qIdx + 1) else ""
                val captured = Captured(method, path, query, headerMap, body)
                calls.add(captured)
                val reply = handler(captured)
                val payload = reply.body.toByteArray(Charsets.UTF_8)
                val headers = buildString {
                    append("HTTP/1.1 ${reply.status} OK\r\n")
                    append("Content-Type: application/json; charset=utf-8\r\n")
                    append("Content-Length: ${payload.size}\r\n")
                    append("Connection: close\r\n")
                    reply.headers.forEach { (k, v) -> append("$k: $v\r\n") }
                    append("\r\n")
                }.toByteArray(Charsets.UTF_8)
                val out = s.getOutputStream()
                out.write(headers)
                out.write(payload)
                out.flush()
            }
        }

        override fun close() {
            runCatching { server.close() }
            worker.join(500)
        }
    }

    private class MemoryStore(initial: ChargeBackend.StoredDevice? = null) : ChargeBackend.DeviceStore {
        var value: ChargeBackend.StoredDevice? = initial
        var loads = 0
        override suspend fun load(): ChargeBackend.StoredDevice? {
            loads++
            return value
        }

        override suspend fun save(value: ChargeBackend.StoredDevice) {
            this.value = value
        }

        override suspend fun clear() {
            value = null
        }
    }

    private val tokenX = "cc_dev_" + "x".repeat(43)
    private val tokenY = "cc_dev_" + "y".repeat(43)
    private val tokenZ = "cc_dev_" + "z".repeat(43)

    private fun backend(
        server: TestServer,
        store: MemoryStore,
        now: () -> Long = { 1_000_000L },
    ) = ChargeBackend(
        baseUrl = server.baseUrl,
        store = store,
        appVersion = "0.3.5",
        deviceModel = "Pixel",
        visitorId = { "kxm-0123456789abcdef01234567" },
        now = now,
    )

    @Test
    fun `first call registers then reuses token`() = runBlocking {
        val server = TestServer { req ->
            when {
                req.path.endsWith("/devices/register") -> Reply(
                    200,
                    """{"deviceToken":"$tokenX","userId":199,"expiresAt":"2027-06-12T14:39:01+08:00"}""",
                )
                req.path.endsWith("/stations") -> Reply(200, """{"ageSec":12,"items":[{"provider":"zzsx","stationId":"A","name":"乾园8"}],"total":1}""")
                else -> Reply(500, """{"error":"unexpected"}""")
            }
        }
        server.use {
            val store = MemoryStore()
            val client = backend(server, store)

            val list = client.fetchStations()
            assertEquals(1, list.items.size)
            assertEquals(12, list.ageSec)
            assertEquals("zzsx", list.items[0]["provider"]?.jsonPrimitive?.content)

            val register = server.calls.first { it.path.endsWith("/devices/register") }
            assertNull(register.headers["authorization"])
            val registerBody = register.body
            assertTrue(registerBody.contains("\"platform\":\"android\""))
            assertTrue(registerBody.contains("\"deviceUid\""))
            assertEquals("KeXiaoMiao/0.3.5 (Android)", register.headers["user-agent"])
            assertEquals("kexiaomiao-android", register.headers["x-client-source"])
            assertEquals("kxm-0123456789abcdef01234567", register.headers["x-visitor"])

            val stations = server.calls.first { it.path.endsWith("/stations") }
            assertEquals("Bearer $tokenX", stations.headers["authorization"])
            val saved = store.value as ChargeBackend.Credential
            assertEquals(tokenX, saved.token)
            assertEquals(199L, saved.userId)
            assertEquals("2027-06-12T14:39:01+08:00", saved.expiresAt)

            client.fetchStations(slim = true)
            assertEquals(1, server.calls.count { it.path.endsWith("/devices/register") })
            assertEquals(2, server.calls.count { it.path.endsWith("/stations") })
            val slim = server.calls.last { it.path.endsWith("/stations") }
            assertTrue(slim.query.contains("slim=1"))
        }
    }

    @Test
    fun `401 device invalid re-registers once and retries`() = runBlocking {
        var stationHits = 0
        val server = TestServer { req ->
            when {
                req.path.endsWith("/devices/register") ->
                    Reply(200, """{"deviceToken":"$tokenY","userId":200}""")
                req.path.endsWith("/stations") -> {
                    stationHits++
                    if (stationHits == 1) {
                        Reply(401, """{"code":"DEVICE_INVALID","error":"设备凭证无效或已过期，请重新注册"}""")
                    } else {
                        Reply(200, """{"items":[{"provider":"zzsx","stationId":"A","name":"乾园8"}]}""")
                    }
                }
                else -> Reply(500, """{"error":"unexpected"}""")
            }
        }
        server.use {
            val store = MemoryStore()
            val client = backend(server, store)
            val result = client.fetchStations()
            assertEquals(1, result.items.size)
            assertEquals(2, stationHits)
            assertEquals(2, server.calls.count { it.path.endsWith("/devices/register") })
            // 第一次注册是空 auth；第二次 401 换发也必须是空 auth（不能带旧令牌）
            val registers = server.calls.filter { it.path.endsWith("/devices/register") }
            assertNull(registers[0].headers["authorization"])
            assertNull(registers[1].headers["authorization"])
            // 两个注册的 deviceUid 必须不同（换新 UID）
            val uidPattern = Regex("\"deviceUid\":\"([0-9a-f-]{36})\"")
            val uid1 = uidPattern.find(registers[0].body)?.groupValues?.get(1)
            val uid2 = uidPattern.find(registers[1].body)?.groupValues?.get(1)
            assertNotNull(uid1)
            assertNotNull(uid2)
            assertTrue(uid1 != uid2)
            assertEquals(tokenY, (store.value as ChargeBackend.Credential).token)
        }
    }

    @Test
    fun `401 device revoked is terminal and persists across restart`() = runBlocking {
        val server = TestServer {
            Reply(401, """{"code":"DEVICE_REVOKED","error":"设备授权已被吊销"}""")
        }
        server.use {
            val store = MemoryStore(
                ChargeBackend.Credential(tokenZ, "11111111-1111-4111-8111-111111111111", 201),
            )
            val client = backend(server, store)
            val error = runCatching { client.fetchStations() }.exceptionOrNull()
            assertTrue(error is ChargeApiError)
            assertEquals("DEVICE_REVOKED", (error as ChargeApiError).code)
            assertEquals(0, server.calls.count { it.path.endsWith("/devices/register") })
            assertEquals(ChargeBackend.Revoked, store.value)

            val state = client.deviceState()
            assertTrue(state.revoked)
            assertFalse(state.activated)

            val before = server.calls.size
            val again = runCatching { client.fetchStations() }.exceptionOrNull()
            assertEquals("DEVICE_REVOKED", (again as ChargeApiError).code)
            assertEquals(before, server.calls.size)

            // 重启：同一 store 新建实例，仍保持吊销终态，不发网络
            val restarted = backend(server, store)
            val afterRestart = runCatching { restarted.pollNotifyPending() }.exceptionOrNull()
            assertEquals("DEVICE_REVOKED", (afterRestart as ChargeApiError).code)
            assertEquals(before, server.calls.size)
        }
    }

    @Test
    fun `429 sets cooldown and skips network within window`() = runBlocking {
        var clock = 50_000L
        val server = TestServer {
            Reply(429, """{"code":"DEVICE_RATE_LIMITED","error":"请求过于频繁，请稍后再试"}""", mapOf("Retry-After" to "60"))
        }
        server.use {
            val store = MemoryStore(
                ChargeBackend.Credential(tokenX, "22222222-2222-4222-8222-222222222222", 202),
            )
            val client = backend(server, store, now = { clock })
            val first = runCatching { client.fetchStations() }.exceptionOrNull() as ChargeApiError
            assertEquals(429, first.status)
            assertEquals(60, first.retryAfterSec)
            assertTrue(first.message!!.contains("请求过于频繁"))
            val hits = server.calls.size

            clock += 10_000
            val second = runCatching { client.fetchStations() }.exceptionOrNull() as ChargeApiError
            assertEquals(429, second.status)
            assertEquals("DEVICE_RATE_LIMITED", second.code)
            assertTrue(second.message!!.contains("秒后再试"))
            assertEquals(hits, server.calls.size)

            clock += 60_000
            runCatching { client.fetchStations() }
            assertTrue(server.calls.size > hits)
        }
    }

    @Test
    fun `favorites use lowercase body and notify subs use uppercase body`() = runBlocking {
        val server = TestServer { req ->
            when {
                req.path.endsWith("/favorites") && req.method == "POST" -> Reply(200, """{"ok":true}""")
                req.path.endsWith("/favorites") && req.method == "DELETE" -> Reply(200, """{"ok":true}""")
                req.path.endsWith("/notify/subscriptions") && req.method == "POST" ->
                    Reply(200, """{"item":{"id":1,"favKey":"zzsx|乾园8|27","provider":"zzsx","name":"乾园8","kind":"station","threshold":1,"status":"pending"}}""")
                req.path.endsWith("/notify/subscriptions") && req.method == "DELETE" -> Reply(200, """{"ok":true}""")
                req.path.endsWith("/notify/pending") -> Reply(200, """{"items":[{"id":7,"favKey":"zzsx|乾园8|27","title":"空了","body":"现在有 1 个空闲口"}]}""")
                req.path.endsWith("/notify/pending/ack") -> Reply(200, """{"ok":true}""")
                else -> Reply(500, """{"error":"unexpected"}""")
            }
        }
        server.use {
            val store = MemoryStore(
                ChargeBackend.Credential(tokenX, "33333333-3333-4333-8333-333333333333", 203),
            )
            val client = backend(server, store)

            assertTrue(client.addFavorite("zzsx|乾园8|27", "zzsx", "乾园8", "27", "", listOf("A")))
            val favPost = server.calls.first { it.path.endsWith("/favorites") && it.method == "POST" }
            val favJson = kotlinx.serialization.json.Json.parseToJsonElement(favPost.body).jsonObject
            assertEquals("zzsx|乾园8|27", favJson["key"]?.jsonPrimitive?.content)
            assertEquals("", favJson["providerName"]?.jsonPrimitive?.content)
            assertEquals("27", favJson["areaId"]?.jsonPrimitive?.content)
            assertTrue(favJson["stationIds"]!!.toString().contains("\"A\""))
            assertNull(favJson["Key"])

            assertTrue(client.removeFavorite("zzsx|乾园8|27"))
            val favDel = server.calls.first { it.path.endsWith("/favorites") && it.method == "DELETE" }
            // query 已由服务端收到百分号编码后的原始串（UTF-8）
            val favDeleteUrl = "http://x/favorites?${favDel.query}"
            assertTrue(java.net.URLDecoder.decode(favDel.query, "UTF-8").contains("key=zzsx|乾园8|27"))
            assertFalse(favDeleteUrl.contains("乾园8"))

            val item = client.addNotifySub(
                key = "zzsx|乾园8|27", provider = "zzsx", name = "乾园8", areaId = "27", stationIds = listOf("A"),
            )
            assertNotNull(item)
            val subPost = server.calls.first { it.path.endsWith("/notify/subscriptions") && it.method == "POST" }
            val subJson = kotlinx.serialization.json.Json.parseToJsonElement(subPost.body).jsonObject
            assertEquals("zzsx|乾园8|27", subJson["Key"]?.jsonPrimitive?.content)
            assertEquals("zzsx", subJson["Provider"]?.jsonPrimitive?.content)
            assertEquals("乾园8", subJson["Name"]?.jsonPrimitive?.content)
            assertEquals("27", subJson["AreaID"]?.jsonPrimitive?.content)
            assertEquals("station", subJson["Kind"]?.jsonPrimitive?.content)
            assertEquals("", subJson["StationID"]?.jsonPrimitive?.content)
            assertEquals("", subJson["ConnectorID"]?.jsonPrimitive?.content)
            assertEquals("1", subJson["Threshold"]?.jsonPrimitive?.content)
            assertNull(subJson["key"])

            val pending = client.pollNotifyPending()
            assertEquals(1, pending.size)
            assertEquals("7", pending[0]["id"]?.jsonPrimitive?.content)

            client.ackNotifyEvents(listOf(7, 0, -1, 7))
            val ack = server.calls.first { it.path.endsWith("/notify/pending/ack") }
            assertEquals("""{"ids":[7]}""", ack.body)

            assertTrue(client.removeNotifySub("zzsx|乾园8|27"))
            val subDel = server.calls.first { it.path.endsWith("/notify/subscriptions") && it.method == "DELETE" }
            assertTrue(java.net.URLDecoder.decode(subDel.query, "UTF-8").contains("key=zzsx|乾园8|27"))
        }
    }

    @Test
    fun `site detail encodes chinese name and tolerates empty connectors`() = runBlocking {
        var response = """{"name":"乾园8","provider":"zzsx","totalPorts":100,"freePorts":1,"generatedAt":"2026-12-14T15:00:00+08:00","devices":[{"provider":"zzsx","stationId":"A","name":"乾园8","connectors":[{"connectorId":"0","status":"CHARGING"}]}]}"""
        val server = TestServer { Reply(200, response) }
        server.use {
            val store = MemoryStore(
                ChargeBackend.Credential(tokenX, "44444444-4444-4444-8444-444444444444", 204),
            )
            val client = backend(server, store)
            val site = client.fetchSiteDetail("河科大开元校区乾园8", "zzsx")
            val query = server.calls.last().query
            assertTrue(query.contains("name=%E6%B2%B3%E7%A7%91%E5%A4%A7%E5%BC%80%E5%85%83%E6%A0%A1%E5%8C%BA%E4%B9%BE%E5%9B%AD8"))
            assertFalse(Regex("[\\u4e00-\\u9fa5]").containsMatchIn(query))
            assertEquals(1, site.devices.size)
            val connector = (site.devices[0]["connectors"] as kotlinx.serialization.json.JsonArray)[0].jsonObject
            assertEquals("0", connector["connectorId"]?.jsonPrimitive?.content)
            assertEquals("2026-12-14T15:00:00+08:00", site.generatedAt)

            // isfdz 无 connectors 字段 → 空数组，不崩溃
            response = """{"name":"河科大大功率","provider":"isfdz","totalPorts":0,"freePorts":0,"devices":[{"provider":"isfdz","stationId":"D","name":"河科大大功率","totalPorts":0,"freePorts":0}]}"""
            val empty = client.fetchSiteDetail("河科大大功率", "isfdz")
            assertEquals(0, (empty.devices[0]["connectors"] as kotlinx.serialization.json.JsonArray).size)

            // connectors 是对象而非数组 → 明确报响应异常，不伪装成空网格
            response = """{"name":"x","provider":"isfdz","devices":[{"provider":"isfdz","stationId":"D","name":"x","connectors":{"0":"bad"}}]}"""
            val error = runCatching { client.fetchSiteDetail("x", "isfdz") }.exceptionOrNull() as ChargeApiError
            assertEquals("INVALID_RESPONSE", error.code)
        }
    }

    @Test
    fun `poll flag sends header and query`() = runBlocking {
        val server = TestServer { Reply(200, """{"items":[]}""") }
        server.use {
            val store = MemoryStore(
                ChargeBackend.Credential(tokenX, "55555555-5555-4555-8555-555555555555", 205),
            )
            val client = backend(server, store)
            client.fetchStations(poll = true)
            val req = server.calls.last()
            assertEquals("1", req.headers["x-poll"])
            assertTrue(req.query.contains("poll=1"))
        }
    }

    @Test
    fun `disabled statistics never post events or attach visitor id to business requests`() = runBlocking {
        TestServer { req ->
            when (req.path) {
                "/api/v1/stations" -> Reply(200, """{"items":[]}""")
                "/api/v1/events" -> Reply(200, """{"ok":true,"accepted":1}""")
                else -> Reply(500, """{"error":"unexpected"}""")
            }
        }.use { server ->
            var allowed = false
            val store = MemoryStore(ChargeBackend.Credential(tokenX, "55555555-5555-4555-8555-555555555555", 205))
            val api = ChargeBackend(server.baseUrl, store,
                visitorId = { "anonymous-local-visitor" }, statisticsAllowed = { allowed })
            val payload = kotlinx.serialization.json.Json.parseToJsonElement(
                """{"source":"kexiaomiao-android","events":[{"name":"page_view","page":"app/chargers"}]}""",
            ) as kotlinx.serialization.json.JsonObject
            assertTrue(api.trackEvents(payload).skipped)
            assertEquals(0, store.loads)
            assertTrue(server.calls.isEmpty())
            api.fetchStations()
            assertNull(server.calls.single().headers["x-visitor"])
            assertEquals("Bearer $tokenX", server.calls.single().headers["authorization"])
            allowed = true
            assertTrue(api.trackEvents(payload).ok)
            val report = server.calls.last()
            assertEquals("POST", report.method)
            assertEquals("/api/v1/events", report.path)
            assertEquals("anonymous-local-visitor", report.headers["x-visitor"])
            assertEquals(payload.toString(), report.body)
            allowed = false
            assertTrue(api.trackEvents(payload).skipped)
            assertEquals(2, server.calls.size)
        }
    }

    @Test
    fun `cancelling statistics consent aborts in-flight events post while stations stay healthy`() = runBlocking {
        val entered = java.util.concurrent.CountDownLatch(1)
        val release = java.util.concurrent.CountDownLatch(1)
        TestServer { req ->
            when (req.path) {
                "/api/v1/events" -> {
                    entered.countDown()
                    release.await(3, java.util.concurrent.TimeUnit.SECONDS)
                    Reply(200, """{"ok":true,"accepted":1}""")
                }
                "/api/v1/stations" -> Reply(200, """{"items":[]}""")
                else -> Reply(500, """{"error":"unexpected"}""")
            }
        }.use { server ->
            val gate = StatisticsGate().apply {
                setPreferenceEnabled(true)
                setOnboardingReady(true)
            }
            val store = MemoryStore(ChargeBackend.Credential(tokenX, "55555555-5555-4555-8555-555555555555", 205))
            val api = ChargeBackend(
                server.baseUrl,
                store,
                visitorId = { "anonymous-local-visitor".takeIf { gate.isActive } },
                statisticsAllowed = { gate.isActive },
            )
            val payload = kotlinx.serialization.json.Json.parseToJsonElement(
                """{"source":"kexiaomiao-android","events":[{"name":"app_launch","page":"app"}]}""",
            ) as kotlinx.serialization.json.JsonObject
            val ticket = gate.consent.ticket()!!
            val posting = async(kotlinx.coroutines.Dispatchers.IO) {
                gate.consent.whileEnabled(ticket) { api.trackEvents(payload) }
            }
            assertTrue(entered.await(2, java.util.concurrent.TimeUnit.SECONDS))
            gate.setPreferenceEnabled(false)
            assertNull(posting.await())
            release.countDown()

            // Normal charging API keeps working after statistics opt-out, without X-Visitor header.
            val stations = api.fetchStations()
            assertTrue(stations.items.isEmpty())
            val last = server.calls.last()
            assertEquals("/api/v1/stations", last.path)
            assertNull(last.headers["x-visitor"])
        }
    }

    @Test
    fun `deviceState reports active credential`() = runBlocking {
        val server = TestServer { Reply(200, """{"ok":true}""") }
        server.use {
            val store = MemoryStore(
                ChargeBackend.Credential(tokenX, "66666666-6666-4666-8666-666666666666", 206, "2027-01-01T00:00:00+08:00"),
            )
            val client = backend(server, store)
            val state = client.deviceState()
            assertTrue(state.activated)
            assertFalse(state.revoked)
            assertEquals(206L, state.userId)
            assertEquals("2027-01-01T00:00:00+08:00", state.expiresAt)

            // 注销成功 → 清凭证并置 revoked；重启新实例仍然 revoked
            client.revokeDevice()
            assertEquals("DELETE", server.calls.last().method)
            assertNull(store.value)
            val after = client.deviceState()
            assertFalse(after.activated)
            assertTrue(after.revoked)
            // 主动注销后本地凭据清空；重启实例等同于新设备（未激活、未吊销，可重新注册）
            val restarted = backend(server, store)
            val restartedState = restarted.deviceState()
            assertFalse(restartedState.activated)
            assertFalse(restartedState.revoked)
        }
    }

    @Test
    fun `revoke failure keeps local credential`() = runBlocking {
        val server = TestServer { Reply(503, """{"error":"稍后重试"}""") }
        server.use {
            val store = MemoryStore(
                ChargeBackend.Credential(tokenX, "77777777-7777-4777-8777-777777777777", 207),
            )
            val client = backend(server, store)
            val error = runCatching { client.revokeDevice() }.exceptionOrNull()
            assertTrue(error is ChargeApiError)
            assertEquals("稍后重试", error!!.message)
            val state = client.deviceState()
            assertTrue(state.activated)
            assertEquals(207L, (store.value as ChargeBackend.Credential).userId)
        }
    }

    @Test
    fun `concurrent startup registers only once`() = runBlocking {
        val server = TestServer { req ->
            when {
                req.path.endsWith("/devices/register") -> Reply(200, """{"deviceToken":"$tokenX","userId":199}""")
                else -> Reply(200, """{"items":[]}""")
            }
        }
        server.use {
            val store = MemoryStore()
            val client = backend(server, store)
            val results = listOf(
                async { client.fetchStations() },
                async { client.pollNotifyPending() },
            ).awaitAll()
            assertEquals(1, server.calls.count { it.path.endsWith("/devices/register") })
            assertEquals(1, store.loads)
            assertEquals(0, (results[1] as List<*>).size)
            // 并发业务请求完成后，设备状态必须是「已激活」（读的是同一次注册结果）
            val state = client.deviceState()
            assertTrue(state.activated)
            assertFalse(state.revoked)
            assertEquals(199L, state.userId)
        }
    }

    @Test
    fun `rotate device token swaps credential and persists`() = runBlocking {
        val server = TestServer { req ->
            if (req.path.endsWith("/devices/refresh")) {
                Reply(200, """{"deviceToken":"$tokenY"}""")
            } else {
                Reply(200, """{"ok":true}""")
            }
        }
        server.use {
            val store = MemoryStore(
                ChargeBackend.Credential(tokenX, "88888888-8888-4888-8888-888888888888", 208),
            )
            val client = backend(server, store)
            client.rotateDeviceToken()
            val saved = store.value as ChargeBackend.Credential
            assertEquals(tokenY, saved.token)
            assertEquals("88888888-8888-4888-8888-888888888888", saved.uid)
            assertEquals(208L, saved.userId)
            // 轮换请求本身带旧令牌
            assertEquals("Bearer $tokenX", server.calls.last().headers["authorization"])
        }
    }

    // ── #10 / F-10 回归：Worker 轮询前只读查令牌，绝不静默注册新设备 ──

    @Test
    fun `peek stored token is read only and never registers`() = runBlocking {
        val server = TestServer { Reply(500, """{"error":"should not be called"}""") }
        server.use {
            val empty = MemoryStore()
            val client = backend(server, empty)
            assertEquals(ChargeBackend.StoredToken.None, client.peekStoredToken())
            assertTrue("无令牌时不得发注册请求", server.calls.isEmpty())
            assertNull(empty.value)
        }
        server.use {
            val revokedStore = MemoryStore(ChargeBackend.Revoked)
            val client = backend(server, revokedStore)
            assertEquals(ChargeBackend.StoredToken.Revoked, client.peekStoredToken())
            assertTrue(server.calls.isEmpty())
        }
        server.use {
            val active = MemoryStore(
                ChargeBackend.Credential(tokenZ, "77777777-7777-4777-8777-777777777777", 301),
            )
            val client = backend(server, active)
            assertEquals(ChargeBackend.StoredToken.Active(tokenZ), client.peekStoredToken())
            assertTrue("已有令牌时也不应触发任何网络请求", server.calls.isEmpty())
        }
    }

    // ── TC-01 / TC-04 / TC-14 补全 ─────────────────────────────────────────

    @Test
    fun `register sends lowercase UUIDv4 deviceUid`() = runBlocking {
        val server = TestServer { req ->
            if (req.path.endsWith("/devices/register")) Reply(200, """{"deviceToken":"$tokenX","userId":1}""")
            else Reply(200, """{"items":[]}""")
        }
        server.use {
            val client = backend(server, MemoryStore())
            client.fetchStations()
            val reg = server.calls.first { it.path.endsWith("/devices/register") }
            val uid = kotlinx.serialization.json.Json.parseToJsonElement(reg.body)
                .jsonObject["deviceUid"]?.jsonPrimitive?.content.orEmpty()
            assertTrue(
                "uid=$uid",
                Regex("^[0-9a-f]{8}-[0-9a-f]{4}-4[0-9a-f]{3}-[89ab][0-9a-f]{3}-[0-9a-f]{12}$").matches(uid),
            )
        }
    }

    @Test
    fun `403 DEVICE_REVOKED is terminal and stale revoked response never overwrites rotated token`() = runBlocking {
        val store = MemoryStore(ChargeBackend.Credential(tokenX, "11111111-1111-4111-8111-111111111111", 10))
        val gate = kotlinx.coroutines.CompletableDeferred<Unit>()
        val started = kotlinx.coroutines.CompletableDeferred<Unit>()
        val server = TestServer { req ->
            when {
                req.path.endsWith("/devices/refresh") -> Reply(200, """{"deviceToken":"$tokenY"}""")
                req.path.endsWith("/stations") -> {
                    started.complete(Unit)
                    runBlocking { gate.await() }
                    Reply(403, """{"code":"DEVICE_REVOKED","error":"old token revoked"}""")
                }
                else -> Reply(200, """{"items":[]}""")
            }
        }
        server.use {
            val client = backend(server, store)
            val staleJob = async { runCatching { client.fetchStations() }.exceptionOrNull() }
            started.await()
            client.rotateDeviceToken()
            gate.complete(Unit)
            val err = staleJob.await() as ChargeApiError
            assertEquals(403, err.status)
            assertEquals("DEVICE_REVOKED", err.code)
            val state = client.deviceState()
            assertTrue(state.activated)
            assertFalse("旧令牌晚到的 403 revoked 不应吊销已轮换的新凭证", state.revoked)
            assertEquals(tokenY, (store.value as ChargeBackend.Credential).token)
        }

        val store403 = MemoryStore(ChargeBackend.Credential(tokenX, "22222222-2222-4222-8222-222222222222", 20))
        val server403 = TestServer { Reply(403, """{"code":"DEVICE_REVOKED","error":"banned"}""") }
        server403.use {
            val client = backend(server403, store403)
            val err = runCatching { client.fetchStations() }.exceptionOrNull() as ChargeApiError
            assertEquals(403, err.status)
            assertEquals("DEVICE_REVOKED", err.code)
            assertTrue(store403.value is ChargeBackend.Revoked)
            val err2 = runCatching { client.fetchStations() }.exceptionOrNull() as ChargeApiError
            assertEquals("DEVICE_REVOKED", err2.code)
            assertEquals(1, server403.calls.size)
        }
    }

    @Test
    fun `in-flight credential swap throws 409 DEVICE_STATE_CHANGED`() = runBlocking {
        val store = MemoryStore(ChargeBackend.Credential(tokenX, "33333333-3333-4333-8333-333333333333", 30))
        val entered = kotlinx.coroutines.CompletableDeferred<Unit>()
        val proceed = kotlinx.coroutines.CompletableDeferred<Unit>()
        val server = TestServer { req ->
            when {
                req.path.endsWith("/devices/refresh") -> Reply(200, """{"deviceToken":"$tokenY"}""")
                req.path.endsWith("/stations") -> {
                    entered.complete(Unit)
                    runBlocking { proceed.await() }
                    Reply(200, """{"items":[]}""")
                }
                else -> Reply(200, """{"ok":true}""")
            }
        }
        server.use {
            val client = backend(server, store)
            val reqJob = async { runCatching { client.fetchStations() }.exceptionOrNull() }
            entered.await()
            client.rotateDeviceToken()
            proceed.complete(Unit)
            val err = reqJob.await() as ChargeApiError
            assertEquals(409, err.status)
            assertEquals("DEVICE_STATE_CHANGED", err.code)
        }
    }

    @Test
    fun `concurrent 401 DEVICE_INVALID re-registers only once`() = runBlocking {
        val store = MemoryStore(ChargeBackend.Credential(tokenX, "44444444-4444-4444-8444-444444444444", 40))
        val firstBatchReady = kotlinx.coroutines.CompletableDeferred<Unit>()
        val firstCalls = java.util.concurrent.atomic.AtomicInteger(0)
        val server = TestServer { req ->
            when {
                req.path.endsWith("/devices/register") -> Reply(200, """{"deviceToken":"$tokenY","userId":41}""")
                req.headers["authorization"] == "Bearer $tokenX" -> {
                    if (firstCalls.incrementAndGet() >= 2) firstBatchReady.complete(Unit)
                    runBlocking { firstBatchReady.await() }
                    Reply(401, """{"code":"DEVICE_INVALID"}""")
                }
                req.path.endsWith("/stations") -> Reply(200, """{"items":[]}""")
                else -> Reply(200, """{"items":[]}""")
            }
        }
        server.use {
            val client = backend(server, store)
            val results = listOf(
                async { client.fetchStations() },
                async { client.listFavorites() },
            ).awaitAll()
            assertEquals(1, server.calls.count { it.path.endsWith("/devices/register") })
            assertEquals(0, (results[0] as ChargeBackend.StationList).items.size)
            assertEquals(0, (results[1] as List<*>).size)
        }
    }

    @Test
    fun `invalid favorites or subscriptions payload throws INVALID_RESPONSE`() = runBlocking {
        var mode = 0
        val server = TestServer {
            when (mode) {
                0 -> Reply(200, """{"unexpected":true}""")
                1 -> Reply(200, """{"items":[{"provider":"zzsx"}]}""")
                else -> Reply(200, """{"items":[{"stationId":"S1"}]}""")
            }
        }
        server.use {
            val store = MemoryStore(ChargeBackend.Credential(tokenX, "55555555-5555-4555-8555-555555555555", 50))
            val client = backend(server, store)
            val e1 = runCatching { client.listFavorites() }.exceptionOrNull() as ChargeApiError
            assertEquals("INVALID_RESPONSE", e1.code)
            mode = 1
            val e2 = runCatching { client.listFavorites() }.exceptionOrNull() as ChargeApiError
            assertEquals("INVALID_RESPONSE", e2.code)
            mode = 2
            val e3 = runCatching { client.listNotifySubs() }.exceptionOrNull() as ChargeApiError
            assertEquals("INVALID_RESPONSE", e3.code)
        }
    }

    @Test
    fun `poll false omits poll flags while site detail poll true and trackEvents send expected headers`() = runBlocking {
        val server = TestServer { req ->
            when {
                req.path.endsWith("/site") -> Reply(200, """{"name":"乾园8","provider":"zzsx","devices":[]}""")
                req.path.endsWith("/events") -> Reply(200, """{"ok":true,"accepted":1}""")
                else -> Reply(200, """{"items":[]}""")
            }
        }
        server.use {
            val store = MemoryStore(ChargeBackend.Credential(tokenX, "66666666-6666-4666-8666-666666666666", 60))
            val client = backend(server, store)

            client.fetchStations(poll = false)
            val stReq = server.calls.last()
            assertNull(stReq.headers["x-poll"])
            assertFalse(stReq.query.contains("poll="))

            client.fetchSiteDetail("乾园8", "zzsx", poll = false)
            val siteNoPoll = server.calls.last()
            assertNull(siteNoPoll.headers["x-poll"])
            assertFalse(siteNoPoll.query.contains("poll="))

            client.fetchSiteDetail("乾园8", "zzsx", poll = true)
            val sitePoll = server.calls.last()
            assertEquals("1", sitePoll.headers["x-poll"])
            assertTrue(sitePoll.query.contains("poll=1"))

            val payload = kotlinx.serialization.json.Json.parseToJsonElement(
                """{"device":"android","source":"kexiaomiao-android","events":[{"id":"ev-1","name":"station_view","at":"2026-12-15T10:00:00Z"}]}""",
            ) as JsonObject
            assertTrue(client.trackEvents(payload).ok)
            val evReq = server.calls.last()
            assertEquals("kexiaomiao-android", evReq.headers["x-client-source"])
            assertTrue(evReq.body.contains(""""source":"kexiaomiao-android""""))
        }
    }
}
