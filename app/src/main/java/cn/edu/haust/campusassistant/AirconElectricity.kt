package cn.edu.haust.campusassistant

import java.net.URLEncoder
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull
import kotlinx.serialization.json.put
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import cn.edu.haust.campusassistant.core.database.Snapshots
import cn.edu.haust.campusassistant.core.datastore.Vault
import cn.edu.haust.campusassistant.core.network.RefreshQueue

private const val AIRCON_ORIGIN = "https://h5cloud.17wanxiao.com:18443"
private const val AIRCON_PROJECT_URL = AIRCON_ORIGIN +
    "/CloudPayment/bill/selectPayProject.do?txcode=2&interurl=substituted_pay&payProId=4620&amtflag=0&payamt=100" +
    "&payproname=%E7%94%A8%E7%94%B5%E6%94%AF%E5%87%BA" +
    "&img=https://payicons.59wanmei.com/cloudpayment/images/project/img-nav_2.png&subPayProId=&fixamtlist="
private const val AIRCON_ACTIVATE_URL = AIRCON_ORIGIN + "/CloudPayment/user/checkRoomCount.do?schoolCode=1007"
private const val AIRCON_UA =
    "Mozilla/5.0 (Linux; Android 15; SM-G9900 Build/V417IR; wv) AppleWebKit/537.36 (KHTML, like Gecko) Version/4.0 Chrome/110.0.5481.154 Mobile Safari/537.36 SuperApp"
private const val AIRCON_SESSION_TTL_MS = 20 * 60_000L
private const val AIRCON_READING_CACHE = "school:aircon_power"

data class AirconRoom(
    val campus: String = "河南科技大学",
    val areaId: String = "1",
    val buildId: String = "",
    val buildName: String = "",
    val levelId: String = "",
    val roomVerify: String = "",
    val roomName: String = "",
) {
    val label: String
        get() = listOf(buildName, roomName).filter { it.isNotBlank() }.joinToString(" ").ifBlank { roomName }
}

data class AirconReading(
    val remainingKwh: Double,
    val quantityUnit: String,
    val room: AirconRoom,
    val balanceYuan: Double? = null,
    val syncedAt: Long,
)

data class AirconState(
    val room: AirconRoom? = null,
    val reading: AirconReading? = null,
    val refreshing: Boolean = false,
    val authNeeded: Boolean = false,
    val error: String? = null,
)

internal class AirconAuthRequired(message: String) : Exception(message)

/**
 * 空调电费（17wanxiao CloudPayment）纯函数解析与域隔离校验 —— 对齐
 * `aircon-electricity.ts:1-133` 与 `aircon-session.mjs:1-298`。
 */
internal object AirconFormat {
    private val ID_RE = Regex("^[a-z0-9-]{1,100}$", RegexOption.IGNORE_CASE)
    private val RSP_ERROR_RE = Regex("^RspBaseVO\\s*\\[\\s*code\\s*=\\s*ERROR\\b", RegexOption.IGNORE_CASE)
    private val RSP_MSG_RE = Regex("^RspBaseVO\\s*\\[[\\s\\S]*?[,\\[]\\s*msg\\s*=\\s*([^\\r\\n]{1,160}?)(?=,\\s*subCode\\s*=|\\]\\s*$)")
    private val VALID_UNITS = setOf("度", "kwh", "千瓦时")
    private val NUMBER_RE = Regex("^-?\\d+(?:\\.\\d+)?$")

    fun validId(id: String): Boolean = ID_RE.matches(id)

    fun normalizeRoom(room: AirconRoom): AirconRoom? {
        val campus = room.campus.trim().ifBlank { "河南科技大学" }
        val areaId = room.areaId.trim().ifBlank { "1" }
        val buildName = room.buildName.trim()
        val roomName = room.roomName.trim()
        val buildId = room.buildId.trim()
        val levelId = room.levelId.trim()
        val roomVerify = room.roomVerify.trim()
        if (buildName.isBlank() || roomName.isBlank()) return null
        if (listOf(campus, buildName, roomName).any { it.length > 100 }) return null
        val ids = listOfNotNull(
            areaId,
            buildId.takeIf { it.isNotEmpty() },
            levelId.takeIf { it.isNotEmpty() },
            roomVerify.takeIf { it.isNotEmpty() },
        )
        if (!ids.all(::validId)) return null
        return AirconRoom(
            campus = campus,
            areaId = areaId,
            buildId = buildId,
            buildName = buildName,
            levelId = levelId,
            roomVerify = roomVerify,
            roomName = roomName,
        )
    }

    // 仅允许 hub.17wanxiao.com / open.17wanxiao.com 与 h5cloud.17wanxiao.com:18443/CloudPayment/*。
    fun isAllowedAuthHop(url: HttpUrl): Boolean {
        if (url.scheme != "https" || url.username.isNotEmpty() || url.password.isNotEmpty()) return false
        return when (url.host.lowercase()) {
            "hub.17wanxiao.com", "open.17wanxiao.com" -> true
            "h5cloud.17wanxiao.com" -> url.encodedPath.startsWith("/CloudPayment/")
            else -> false
        }
    }

    fun isCloudPaymentUrl(url: HttpUrl): Boolean =
        url.scheme == "https" &&
            url.username.isEmpty() &&
            url.password.isEmpty() &&
            url.host.equals("h5cloud.17wanxiao.com", ignoreCase = true) &&
            url.encodedPath.startsWith("/CloudPayment/")

    fun buildRoomListUrl(stage: String, areaId: String = "1", buildId: String = "", levelId: String = ""): String {
        val bId = if (stage == "buildings") "0" else buildId.trim()
        val lId = if (stage == "rooms") levelId.trim() else "0"
        val aId = areaId.trim().ifBlank { "1" }
        require(listOf(aId, bId, lId).all(::validId)) { "宿舍查询参数无效" }
        val optype = when (stage) {
            "buildings" -> "2"
            "levels" -> "3"
            "rooms" -> "4"
            else -> throw IllegalArgumentException("未知查询阶段: $stage")
        }
        return "$AIRCON_ORIGIN/CloudPayment/user/getRoom.do?payProId=4620&schoolcode=1007&businesstype=2" +
            "&optype=$optype&areaid=${enc(aId)}&buildid=${enc(bId)}&unitid=0&levelid=${enc(lId)}"
    }

    fun buildRoomStateUrl(roomVerify: String): String {
        val v = roomVerify.trim()
        require(validId(v)) { "无效房间校验码" }
        return "$AIRCON_ORIGIN/CloudPayment/user/getRoomState.do?payProId=4620&schoolcode=1007&businesstype=2&roomverify=${enc(v)}"
    }

    private fun enc(v: String): String = URLEncoder.encode(v, "UTF-8")

    fun decodePayload(raw: String): JsonObject {
        val trimmed = raw.trim()
        if (trimmed.startsWith("{")) {
            val parsed = runCatching { Json.parseToJsonElement(trimmed) as? JsonObject }.getOrNull()
            if (parsed != null) return parsed
        }
        val msgMatch = RSP_MSG_RE.find(trimmed)?.groupValues?.getOrNull(1)?.trim()
        val errorCode = if (RSP_ERROR_RE.containsMatchIn(trimmed)) "ERROR" else ""
        return buildJsonObject {
            if (errorCode.isNotEmpty()) put("code", errorCode)
            put("msg", msgMatch ?: "电控服务返回了无法识别的响应")
        }
    }

    fun errorMessage(payload: JsonObject, fallback: String): String {
        val sub = payload["subMsg"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
        val ret = payload["returnmsg"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
        val msg = payload["msg"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
        return (sub.ifBlank { ret }.ifBlank { msg }.ifBlank { fallback }).take(160)
    }

    fun isSessionError(status: Int, body: String): Boolean {
        if (status == 401 || status == 403) return true
        val trimmed = body.trim()
        if (RSP_ERROR_RE.containsMatchIn(trimmed)) return true
        val obj = runCatching { Json.parseToJsonElement(trimmed) as? JsonObject }.getOrNull() ?: return false
        return obj["code"]?.jsonPrimitive?.contentOrNull == "ERROR" ||
            obj["returncode"]?.jsonPrimitive?.contentOrNull == "ERROR"
    }

    fun parseRoomOptions(status: Int, body: String): List<RoomOption> {
        val payload = decodePayload(body)
        val code = payload["code"]?.jsonPrimitive?.contentOrNull
        val roomList = payload["roomlist"] as? JsonArray
        check(status == 200 && code == "SUCCESS" && roomList != null) {
            errorMessage(payload, "宿舍列表读取失败（getRoom HTTP $status），请重试")
        }
        val unique = LinkedHashMap<String, RoomOption>()
        for (entry in roomList) {
            val obj = entry as? JsonObject ?: continue
            val id = obj["id"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
            val name = obj["name"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
            if (validId(id) && name.isNotBlank() && !unique.containsKey(id)) {
                unique[id] = RoomOption(id, name)
            }
        }
        check(roomList.isEmpty() || unique.isNotEmpty()) { "宿舍列表格式无法识别" }
        return unique.values.toList()
    }

    fun parseReading(status: Int, body: String, room: AirconRoom, now: Long): Pair<AirconReading, AirconRoom> {
        val payload = decodePayload(body)
        val retCode = payload["returncode"]?.jsonPrimitive?.contentOrNull
        check(status == 200 && retCode == "100") {
            errorMessage(payload, "剩余电量查询失败（getRoomState HTTP $status），请重试")
        }
        val qStr = payload["quantity"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
        val unit = payload["quantityunit"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
        val kwh = if (NUMBER_RE.matches(qStr)) qStr.toDoubleOrNull() else null
        check(kwh != null && kwh.isFinite() && unit.lowercase() in VALID_UNITS) {
            "电控服务未返回有效的电量读数"
        }
        val desc = payload["description"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
        val canonical = if (desc.isNotBlank() && desc.length <= 100 && desc != room.roomName) {
            room.copy(roomName = desc)
        } else {
            room
        }
        return AirconReading(
            remainingKwh = kwh,
            quantityUnit = unit,
            room = canonical,
            balanceYuan = null,
            syncedAt = now,
        ) to canonical
    }
}

/**
 * 空调电费仓库（独立隔离 OkHttp 客户端，仅走 `cas.haust.edu.cn` Token + `17wanxiao.com` CloudPayment 会话）。
 */
class AirconElectricityRepository(
    private val casTokenAuth: CasTokenAuth,
    private val vault: Vault,
    private val snapshots: Snapshots,
    private val now: () -> Long = System::currentTimeMillis,
) {
    private val refreshes = RefreshQueue()
    private val transportMutex = Mutex()
    private val _state = MutableStateFlow(AirconState())
    val state = _state.asStateFlow()

    private val client = OkHttpClient.Builder()
        .followRedirects(false)
        .followSslRedirects(false)
        .connectTimeout(12, TimeUnit.SECONDS)
        .readTimeout(12, TimeUnit.SECONDS)
        .callTimeout(15, TimeUnit.SECONDS)
        .build()

    // path -> CookiePair
    private val cloudCookies = LinkedHashMap<String, CloudCookie>()
    private var activatedAt: Long = 0L

    private data class CloudCookie(val name: String, val value: String, val path: String)

    private fun hasSessionCookie(): Boolean =
        cloudCookies.values.any { (it.name == "SESSION" || it.name == "JSESSIONID") && it.value.isNotBlank() }

    private fun cookieHeader(url: HttpUrl): String {
        val path = url.encodedPath
        return cloudCookies.values
            .filter { c ->
                path == c.path || path.startsWith(if (c.path.endsWith("/")) c.path else c.path + "/")
            }
            .sortedByDescending { it.path.length }
            .joinToString("; ") { "${it.name}=${it.value}" }
    }

    private fun mergeSetCookies(url: HttpUrl, headers: List<String>) {
        for (line in headers) {
            val parts = line.split(';')
            val first = parts.firstOrNull() ?: continue
            val eq = first.indexOf('=')
            if (eq < 1) continue
            val name = first.substring(0, eq).trim()
            val value = first.substring(eq + 1).trim()
            var path = url.encodedPath.substringBeforeLast('/').ifBlank { "/" }
            for (attr in parts.drop(1)) {
                val idx = attr.indexOf('=')
                if (idx > 0 && attr.substring(0, idx).trim().equals("path", ignoreCase = true)) {
                    val p = attr.substring(idx + 1).trim()
                    if (p.startsWith("/")) path = p
                }
            }
            val key = "$name\n$path"
            if (value.isEmpty()) cloudCookies.remove(key) else cloudCookies[key] = CloudCookie(name, value, path)
        }
    }

    private fun httpGet(rawUrl: String, navigation: Boolean = false): Triple<Int, String, String> {
        var current = rawUrl.toHttpUrl()
        require(AirconFormat.isCloudPaymentUrl(current)) { "非 CloudPayment 域名已拦截: ${current.host}" }
        repeat(6) {
            val builder = Request.Builder()
                .url(current)
                .header("User-Agent", AIRCON_UA)
                .header("Accept-Language", "zh-CN,zh;q=0.9")
                .header(
                    "Accept",
                    if (navigation) "text/html,application/xhtml+xml,application/xml;q=0.9,*/*;q=0.8"
                    else "application/json, text/javascript, */*; q=0.01",
                )
            if (!navigation) {
                builder.header("Referer", AIRCON_PROJECT_URL)
                builder.header("X-Requested-With", "XMLHttpRequest")
            }
            val cookie = cookieHeader(current)
            if (cookie.isNotEmpty()) builder.header("Cookie", cookie)
            client.newCall(builder.build()).execute().use { resp ->
                mergeSetCookies(current, resp.headers("Set-Cookie"))
                val status = resp.code
                val location = resp.header("Location").orEmpty()
                val body = resp.body?.string().orEmpty()
                if (status !in setOf(301, 302, 303, 307, 308)) {
                    return Triple(status, body, current.toString())
                }
                check(location.isNotBlank()) { "CloudPayment 重定向缺少 Location" }
                val resolved = current.resolve(location) ?: error("无效重定向地址")
                require(AirconFormat.isCloudPaymentUrl(resolved)) { "CloudPayment 异常跨站跳转: ${resolved.host}" }
                current = resolved
            }
        }
        error("CloudPayment 重定向次数过多")
    }

    private suspend fun restorePersistedSession(): Boolean {
        val raw = vault.read(Vault.KEY_AIRCON_SESSION) ?: return false
        val obj = runCatching { Json.parseToJsonElement(raw).jsonObject }.getOrNull() ?: return false
        val savedCookies = obj["cookies"]?.jsonPrimitive?.contentOrNull.orEmpty()
        val at = obj["activatedAt"]?.jsonPrimitive?.longOrNull ?: 0L
        val savedAccount = obj["account"]?.jsonPrimitive?.contentOrNull.orEmpty()
        val curAccount = casTokenAuth.currentAccount().orEmpty()
        if (savedCookies.isBlank() || at <= 0L || now() - at !in 0L until AIRCON_SESSION_TTL_MS) return false
        if (savedAccount.isNotBlank() && curAccount.isNotBlank() && savedAccount != curAccount) return false
        cloudCookies.clear()
        for (pair in savedCookies.split(';')) {
            val trimmed = pair.trim()
            val eq = trimmed.indexOf('=')
            if (eq < 1) continue
            val name = trimmed.substring(0, eq).trim()
            val value = trimmed.substring(eq + 1).trim()
            if (value.isNotEmpty()) cloudCookies["$name\n/CloudPayment"] = CloudCookie(name, value, "/CloudPayment")
        }
        if (!hasSessionCookie()) return false
        activatedAt = at
        return true
    }

    private suspend fun persistSession() {
        val url = AIRCON_ACTIVATE_URL.toHttpUrl()
        val header = cookieHeader(url)
        if (activatedAt > 0L && hasSessionCookie() && header.isNotBlank()) {
            val account = casTokenAuth.currentAccount().orEmpty()
            vault.write(
                Vault.KEY_AIRCON_SESSION,
                buildJsonObject {
                    put("cookies", header)
                    put("activatedAt", activatedAt)
                    put("account", account)
                }.toString(),
            )
        } else {
            vault.write(Vault.KEY_AIRCON_SESSION, null)
        }
    }

    private fun bootstrapCookiesFromToken(idToken: String): Boolean {
        var currentUrl = ("https://hub.17wanxiao.com/bsacs/light.action?flag=supwisdomapp_hnkjdxjf&ecardFunc=index&token=" +
            URLEncoder.encode(idToken, "UTF-8")).toHttpUrl()
        val hostJars = LinkedHashMap<String, LinkedHashMap<String, String>>()
        repeat(8) {
            if (!AirconFormat.isAllowedAuthHop(currentUrl)) return false
            val host = currentUrl.host.lowercase()
            val jar = hostJars.getOrPut(host) { LinkedHashMap() }
            val req = Request.Builder()
                .url(currentUrl)
                .header("User-Agent", AIRCON_UA)
                .header("Accept", "text/html,application/xhtml+xml,application/xml;q=0.9,*/*;q=0.8")
                .header("Accept-Language", "zh-CN,zh;q=0.9")
                .apply {
                    if (jar.isNotEmpty()) {
                        header("Cookie", jar.entries.joinToString("; ") { "${it.key}=${it.value}" })
                    }
                }
                .get()
                .build()
            client.newCall(req).execute().use { resp ->
                for (sc in resp.headers("Set-Cookie")) {
                    val first = sc.substringBefore(';')
                    val eq = first.indexOf('=')
                    if (eq > 0) {
                        val k = first.substring(0, eq).trim()
                        val v = first.substring(eq + 1).trim()
                        if (v.isEmpty()) jar.remove(k) else jar[k] = v
                    }
                }
                val cpJar = hostJars["h5cloud.17wanxiao.com"]
                if (AirconFormat.isCloudPaymentUrl(currentUrl) && cpJar != null &&
                    (!cpJar["SESSION"].isNullOrBlank() || !cpJar["JSESSIONID"].isNullOrBlank())
                ) {
                    cloudCookies.clear()
                    cpJar.forEach { (k, v) -> cloudCookies["$k\n/CloudPayment"] = CloudCookie(k, v, "/CloudPayment") }
                    return true
                }
                val loc = resp.header("Location").orEmpty()
                if (resp.code in setOf(301, 302, 303, 307, 308) && loc.isNotBlank()) {
                    currentUrl = currentUrl.resolve(loc) ?: return false
                } else {
                    val finalCp = hostJars["h5cloud.17wanxiao.com"]
                    if (finalCp != null && (!finalCp["SESSION"].isNullOrBlank() || !finalCp["JSESSIONID"].isNullOrBlank())) {
                        cloudCookies.clear()
                        finalCp.forEach { (k, v) -> cloudCookies["$k\n/CloudPayment"] = CloudCookie(k, v, "/CloudPayment") }
                        return true
                    }
                    return false
                }
            }
        }
        return false
    }

    private suspend fun initializeSession() {
        activatedAt = 0L
        cloudCookies.clear()
        val tokenRes = when (val tok = casTokenAuth.fetchIdToken()) {
            is CasTokenResult.Success -> tok
            is CasTokenResult.Error -> {
                if (tok.code == "NO_SAVED_CREDENTIAL" || tok.code == "CAS_TOKEN_ERROR") {
                    throw AirconAuthRequired(tok.message)
                }
                error(tok.message)
            }
        }
        val authBootstrapped = bootstrapCookiesFromToken(tokenRes.token)
        val (projStatus, projBody, _) = httpGet(AIRCON_PROJECT_URL, navigation = true)
        val projOk = projStatus in 200..299 && !AirconFormat.isSessionError(projStatus, projBody)
        check(projOk && hasSessionCookie()) {
            "云缴费入口暂不可用（selectPayProject HTTP $projStatus）"
        }
        if (!authBootstrapped) {
            val (actStatus, actBody, _) = httpGet(AIRCON_ACTIVATE_URL, navigation = false)
            check(actStatus in 200..299 && !AirconFormat.isSessionError(actStatus, actBody) && hasSessionCookie()) {
                "云缴费会话激活失败（checkRoomCount HTTP $actStatus）"
            }
        }
        activatedAt = now()
        persistSession()
    }

    private suspend fun executeCloudPayment(url: String): Pair<Int, String> = transportMutex.withLock {
        val validSession = activatedAt > 0L && now() - activatedAt in 0L until AIRCON_SESSION_TTL_MS && hasSessionCookie()
        if (!validSession && !restorePersistedSession()) {
            initializeSession()
        }
        val (status, body, _) = httpGet(url, navigation = false)
        if (!AirconFormat.isSessionError(status, body)) {
            return@withLock status to body
        }
        initializeSession()
        val (retryStatus, retryBody, _) = httpGet(url, navigation = false)
        if (AirconFormat.isSessionError(retryStatus, retryBody)) {
            activatedAt = 0L
            cloudCookies.clear()
            vault.write(Vault.KEY_AIRCON_SESSION, null)
            throw AirconAuthRequired("空调电费会话已失效，请确认教务账号与密码正确后重试")
        }
        retryStatus to retryBody
    }

    suspend fun restore() = withContext(Dispatchers.IO) {
        val room = vault.read(Vault.KEY_AIRCON_BINDING)?.let(::decodeRoom) ?: return@withContext
        val cached = runCatching {
            val obj = Json.parseToJsonElement(snapshots.load(AIRCON_READING_CACHE) ?: "").jsonObject
            if (obj["verify"]?.jsonPrimitive?.contentOrNull != room.roomVerify) null
            else AirconReading(
                remainingKwh = obj["remaining"]?.jsonPrimitive?.doubleOrNull ?: return@runCatching null,
                quantityUnit = obj["unit"]?.jsonPrimitive?.contentOrNull.orEmpty().ifBlank { "度" },
                room = room,
                balanceYuan = obj["balance"]?.jsonPrimitive?.doubleOrNull,
                syncedAt = obj["at"]?.jsonPrimitive?.longOrNull ?: 0L,
            )
        }.getOrNull()
        if (_state.value.room == null) {
            _state.value = AirconState(room = room, reading = cached)
        }
    }

    suspend fun listRooms(stage: String, areaId: String = "1", buildId: String = "", levelId: String = ""): List<RoomOption> =
        withContext(Dispatchers.IO) {
            val url = AirconFormat.buildRoomListUrl(stage, areaId, buildId, levelId)
            val (status, body) = executeCloudPayment(url)
            AirconFormat.parseRoomOptions(status, body)
        }

    suspend fun bind(room: AirconRoom) = withContext(Dispatchers.IO) {
        val clean = AirconFormat.normalizeRoom(room) ?: error("宿舍绑定参数无效")
        require(clean.buildId.isNotBlank() && clean.levelId.isNotBlank() && clean.roomVerify.isNotBlank()) { "请先完整选择楼栋、楼层与房间" }
        saveRoomBinding(clean)
        _state.value = AirconState(room = clean)
        refresh()
    }

    suspend fun unlink() = withContext(Dispatchers.IO) {
        _state.value = AirconState()
        vault.write(Vault.KEY_AIRCON_BINDING, null)
        snapshots.remove(AIRCON_READING_CACHE)
    }

    suspend fun clearSession() = withContext(Dispatchers.IO) {
        transportMutex.withLock {
            activatedAt = 0L
            cloudCookies.clear()
            vault.write(Vault.KEY_AIRCON_SESSION, null)
            casTokenAuth.clearCache()
        }
    }

    suspend fun clearAll() = withContext(Dispatchers.IO) {
        clearSession()
        unlink()
    }

    /** 清除登录凭据时仅清会话/读数缓存，保留空调房间绑定（原仓 clearAccountCache 保留绑定）。 */
    suspend fun clearCredentialsCache() = withContext(Dispatchers.IO) {
        clearSession()
        snapshots.remove(AIRCON_READING_CACHE)
        _state.value = AirconState(room = _state.value.room)
    }

    suspend fun clearReadingCache() = refreshes.run("clear-reading") {
        withContext(Dispatchers.IO) {
            snapshots.remove(AIRCON_READING_CACHE)
            _state.value = AirconState(room = _state.value.room)
        }
    }

    suspend fun refresh() = withContext(Dispatchers.IO) {
        val room = _state.value.room ?: return@withContext
        refreshes.run(room.roomVerify) {
            if (_state.value.room != room) return@run
            _state.value = _state.value.copy(refreshing = true, error = null, authNeeded = false)
            try {
                val url = AirconFormat.buildRoomStateUrl(room.roomVerify)
                val (status, body) = executeCloudPayment(url)
                val (reading, canonical) = AirconFormat.parseReading(status, body, room, now())
                if (_state.value.room == room) {
                    if (canonical != room) saveRoomBinding(canonical)
                    snapshots.save(
                        AIRCON_READING_CACHE,
                        buildJsonObject {
                            put("verify", canonical.roomVerify)
                            put("remaining", reading.remainingKwh)
                            put("unit", reading.quantityUnit)
                            reading.balanceYuan?.let { put("balance", it) }
                            put("at", reading.syncedAt)
                        }.toString(),
                    )
                    _state.value = AirconState(room = canonical, reading = reading)
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (e: Exception) {
                if (_state.value.room == room) {
                    _state.value = _state.value.copy(
                        authNeeded = e is AirconAuthRequired,
                        error = e.message ?: "空调电费查询失败",
                    )
                }
            } finally {
                if (_state.value.room == room) {
                    _state.value = _state.value.copy(refreshing = false)
                }
            }
        }
    }

    private suspend fun saveRoomBinding(room: AirconRoom) {
        vault.write(
            Vault.KEY_AIRCON_BINDING,
            buildJsonObject {
                put("campus", room.campus)
                put("areaId", room.areaId)
                put("buildId", room.buildId)
                put("buildName", room.buildName)
                put("levelId", room.levelId)
                put("roomVerify", room.roomVerify)
                put("roomName", room.roomName)
            }.toString(),
        )
    }

    private fun decodeRoom(raw: String): AirconRoom? = runCatching {
        val obj = Json.parseToJsonElement(raw).jsonObject
        val room = AirconRoom(
            campus = obj["campus"]?.jsonPrimitive?.contentOrNull ?: "河南科技大学",
            areaId = obj["areaId"]?.jsonPrimitive?.contentOrNull ?: "1",
            buildId = obj["buildId"]?.jsonPrimitive?.contentOrNull.orEmpty(),
            buildName = obj["buildName"]?.jsonPrimitive?.contentOrNull.orEmpty(),
            levelId = obj["levelId"]?.jsonPrimitive?.contentOrNull.orEmpty(),
            roomVerify = obj["roomVerify"]?.jsonPrimitive?.contentOrNull.orEmpty(),
            roomName = obj["roomName"]?.jsonPrimitive?.contentOrNull.orEmpty(),
        )
        AirconFormat.normalizeRoom(room)
    }.getOrNull()
}
