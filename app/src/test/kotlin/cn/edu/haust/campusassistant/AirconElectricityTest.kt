package cn.edu.haust.campusassistant

import java.security.KeyPairGenerator
import java.util.Base64
import javax.crypto.Cipher
import kotlinx.coroutines.runBlocking
import okhttp3.HttpUrl.Companion.toHttpUrl
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import cn.edu.haust.campusassistant.core.database.Snapshots
import cn.edu.haust.campusassistant.core.datastore.CampusLoginMemory

class AirconElectricityTest {
    private class FakeTokenVault(
        var cred: CampusLoginMemory.Credentials? = null,
    ) : TokenVault {
        val values = LinkedHashMap<String, String>()
        override suspend fun read(name: String): String? = values[name]
        override suspend fun write(name: String, value: String?) {
            if (value == null) values.remove(name) else values[name] = value
        }
        override suspend fun loadSchoolCredential(): CampusLoginMemory.Credentials? = cred
    }

    private fun fakeJwt(expSec: Long): String {
        val header = Base64.getUrlEncoder().withoutPadding().encodeToString("""{"alg":"HS256","typ":"JWT"}""".toByteArray())
        val payload = Base64.getUrlEncoder().withoutPadding().encodeToString("""{"exp":$expSec}""".toByteArray())
        return "$header.$payload.sig"
    }

    @Test
    fun casTokenCryptoRsaAndJwtExpWorkOnPureJvm() {
        val devId = CasTokenCrypto.randomDeviceId()
        assertTrue(CasTokenCrypto.isValidDeviceId(devId))
        assertFalse(CasTokenCrypto.isValidDeviceId("bad-id!"))

        val kpg = KeyPairGenerator.getInstance("RSA").apply { initialize(2048) }
        val kp = kpg.generateKeyPair()
        val pem = "-----BEGIN PUBLIC KEY-----\n" +
            Base64.getEncoder().encodeToString(kp.public.encoded) +
            "\n-----END PUBLIC KEY-----"

        val encoded = CasTokenCrypto.encryptPasswordRsa(pem, "Haust@2026")
        assertTrue(encoded.startsWith("__RSA__"))
        val cipher = Cipher.getInstance("RSA/ECB/PKCS1Padding").apply {
            init(Cipher.DECRYPT_MODE, kp.private)
        }
        val plain = cipher.doFinal(Base64.getDecoder().decode(encoded.removePrefix("__RSA__"))).decodeToString()
        assertEquals("Haust@2026", plain)
        assertEquals(1_900_000_000L, CasTokenCrypto.parseJwtExpSeconds(fakeJwt(1_900_000_000L)))
    }

    @Test
    fun casTokenAuthFetchesCachesCoolsDownAndSoftFallbacks() = runBlocking {
        val kpg = KeyPairGenerator.getInstance("RSA").apply { initialize(2048) }
        val kp = kpg.generateKeyPair()
        val pem = "-----BEGIN PUBLIC KEY-----\n" +
            Base64.getEncoder().encodeToString(kp.public.encoded) +
            "\n-----END PUBLIC KEY-----"

        val vault = FakeTokenVault(cred = null)
        var clockMs = 1_700_000_000_000L
        var calls = 0
        var nextStatus = 200
        var failureMessage = "bad credentials"
        var nextJwt = fakeJwt(clockMs / 1000L + 30L * 86400L)

        val auth = CasTokenAuth(
            vault = vault,
            now = { clockMs },
            transport = object : CasTokenAuth.Transport {
                override fun getPublicKey(): String = pem
                override fun postPasswordLogin(formBody: String): Pair<Int, String> {
                    calls++
                    return if (nextStatus == 200) {
                        200 to """{"code":0,"data":{"idToken":"$nextJwt"}}"""
                    } else {
                        nextStatus to """{"code":401,"message":"$failureMessage"}"""
                    }
                }
            },
        )

        val missing = auth.fetchIdToken()
        assertTrue(missing is CasTokenResult.Error)
        assertEquals("NO_SAVED_CREDENTIAL", (missing as CasTokenResult.Error).code)

        vault.cred = CampusLoginMemory.Credentials("221401", "secret123")
        val first = auth.fetchIdToken()
        assertEquals(CasTokenResult.Success(nextJwt, "221401"), first)
        assertEquals(1, calls)

        // Cached within >24h window: no second network request
        val second = auth.fetchIdToken()
        assertEquals(first, second)
        assertEquals(1, calls)

        // Move inside <24h soft window (>60s remaining) and simulate HTTP 401 -> falls back to cached JWT
        val nearExpSec = clockMs / 1000L + 3600L
        nextJwt = fakeJwt(nearExpSec)
        auth.clearCache()
        assertEquals(CasTokenResult.Success(nextJwt, "221401"), auth.fetchIdToken())
        assertEquals(2, calls)

        nextStatus = 401
        val fallback = auth.fetchIdToken()
        assertEquals(CasTokenResult.Success(nextJwt, "221401"), fallback)
        assertEquals(3, calls)

        // Clear cache and hit 2-minute cooldown after failure -> 0 extra calls at +60s, retries after +120s and clearFailCooldown
        auth.clearCache()
        val fail1 = auth.fetchIdToken()
        assertTrue(fail1 is CasTokenResult.Error)
        assertEquals(4, calls)
        clockMs += 60_000L
        val cooledDown = auth.fetchIdToken()
        assertTrue(cooledDown is CasTokenResult.Error)
        assertEquals(4, calls)
        clockMs += 60_000L
        val retried = auth.fetchIdToken()
        assertTrue(retried is CasTokenResult.Error)
        assertEquals(5, calls)
        runBlocking { auth.clearFailCooldown() }
        val forcedRetry = auth.fetchIdToken()
        assertTrue(forcedRetry is CasTokenResult.Error)
        assertEquals(6, calls)

        // A credential rejection protects all school CAS entry points even after manual refresh.
        failureMessage = "密码错误"
        auth.clearFailCooldown()
        assertTrue(auth.fetchIdToken() is CasTokenResult.Error)
        val lockUntil = vault.read(CampusLoginMemory.SCHOOL_LOCK_UNTIL)
        assertEquals((clockMs + CampusLoginMemory.SCHOOL_LOCK_MS).toString(), lockUntil)
        assertEquals(7, calls)
        auth.clearFailCooldown()
        clockMs += 299_999L
        assertTrue(auth.fetchIdToken() is CasTokenResult.Error)
        assertEquals(7, calls)
        clockMs += 1L
        nextStatus = 200
        assertTrue(auth.fetchIdToken() is CasTokenResult.Success)
        assertEquals(8, calls)
    }

    @Test
    fun dormOptionsStoreCachesForSevenDaysAndSupportsForceBypass() = runBlocking {
        val backing = LinkedHashMap<String, String>()
        val snapshots = object : Snapshots {
            override fun load(key: String): String? = backing[key]
            override fun save(key: String, data: String) { backing[key] = data }
            override fun remove(key: String) { backing.remove(key) }
            override fun removeCampus() = backing.clear()
            override fun keysStartingWith(prefix: String): List<String> = backing.keys.filter { it.startsWith(prefix) }
        }
        val store = DormOptionsStore(snapshots)
        var remoteCalls = 0
        var nowMs = 1_700_000_000_000L

        val first = store.getOrFetch("area", "-1", "-1", force = false, now = nowMs) {
            remoteCalls++
            listOf(RoomOption("1", "开元嘉园"))
        }
        assertEquals(listOf(RoomOption("1", "开元嘉园")), first)
        assertEquals(1, remoteCalls)

        // Fresh copy simulating cold process hit via Snapshots disk persistence
        val coldStore = DormOptionsStore(snapshots)
        val cached = coldStore.getOrFetch("area", "-1", "-1", force = false, now = nowMs + 86_400_000L) {
            remoteCalls++
            listOf(RoomOption("2", "不应请求"))
        }
        assertEquals(listOf(RoomOption("1", "开元嘉园")), cached)
        assertEquals(1, remoteCalls)

        // force=true bypasses 7-day cache
        val forced = coldStore.getOrFetch("area", "-1", "-1", force = true, now = nowMs + 86_400_000L) {
            remoteCalls++
            listOf(RoomOption("1", "开元嘉园（刷新）"))
        }
        assertEquals("开元嘉园（刷新）", forced.single().name)
        assertEquals(2, remoteCalls)

        // Expired 7 days after forced write
        val expiredNow = nowMs + 86_400_000L + DORM_OPTIONS_CACHE_TTL_MS + 1000L
        val expired = coldStore.getOrFetch("area", "-1", "-1", force = false, now = expiredNow) {
            remoteCalls++
            listOf(RoomOption("1", "过期重拉"))
        }
        assertEquals("过期重拉", expired.single().name)
        assertEquals(3, remoteCalls)

        coldStore.clear()
        assertNull(coldStore.read("areas", expiredNow + 1000L))
    }

    @Test
    fun airconFormatValidatesHostsRoomsPayloadsAndSessionErrors() {
        val valid = AirconFormat.normalizeRoom(
            AirconRoom(
                campus = "开元",
                areaId = "1",
                buildId = "102",
                buildName = "嘉园8号楼",
                levelId = "3",
                roomVerify = "room-305",
                roomName = "305室",
            ),
        )
        assertNotNull(valid)
        assertNull(
            AirconFormat.normalizeRoom(
                AirconRoom(buildId = "../bad", buildName = "嘉园8号楼", roomName = "305室"),
            ),
        )

        assertTrue(AirconFormat.isAllowedAuthHop("https://hub.17wanxiao.com/cas".toHttpUrl()))
        assertTrue(AirconFormat.isAllowedAuthHop("https://open.17wanxiao.com/auth".toHttpUrl()))
        assertTrue(AirconFormat.isAllowedAuthHop("https://h5cloud.17wanxiao.com:18443/CloudPayment/user/getRoom.do".toHttpUrl()))
        assertFalse(AirconFormat.isAllowedAuthHop("http://h5cloud.17wanxiao.com/CloudPayment/user/getRoom.do".toHttpUrl()))
        assertFalse(AirconFormat.isAllowedAuthHop("https://h5cloud.17wanxiao.com/other/path".toHttpUrl()))
        assertFalse(AirconFormat.isAllowedAuthHop("https://evil.example.com/CloudPayment/".toHttpUrl()))
        assertTrue(AirconFormat.isCloudPaymentUrl("https://h5cloud.17wanxiao.com:18443/CloudPayment/user/getRoomState.do".toHttpUrl()))
        assertFalse(AirconFormat.isCloudPaymentUrl("https://hub.17wanxiao.com/a".toHttpUrl()))

        assertTrue(AirconFormat.isSessionError(401, ""))
        assertTrue(AirconFormat.isSessionError(200, "RspBaseVO[code=ERROR, msg=登录失效, subCode=401]"))
        assertTrue(AirconFormat.isSessionError(200, """{"code":"ERROR","msg":"timeout"}"""))
        assertTrue(AirconFormat.isSessionError(200, """{"returncode":"ERROR"}"""))
        assertFalse(AirconFormat.isSessionError(200, """{"returncode":"100"}"""))

        val rsp = AirconFormat.decodePayload("RspBaseVO[code=ERROR, msg=请重新登录, subCode=ERR]")
        assertEquals("请重新登录", AirconFormat.errorMessage(rsp, "fallback"))

        val opts = AirconFormat.parseRoomOptions(
            200,
            """{"code":"SUCCESS","roomlist":[{"id":"101","name":"101室"},{"id":"101","name":"重复"},{"id":"../x","name":"bad"}]}""",
        )
        assertEquals(listOf(RoomOption("101", "101室")), opts)

        val (reading, canonical) = AirconFormat.parseReading(
            200,
            """{"returncode":"100","quantity":"42.5","quantityunit":"度","description":"嘉园8号楼-305"}""",
            valid!!,
            1_700_000_000_000L,
        )
        assertEquals(42.5, reading.remainingKwh, 0.001)
        assertEquals("度", reading.quantityUnit)
        assertEquals("嘉园8号楼-305", canonical.roomName)
    }

    @Test
    fun dormPowerFormatRejectsCode2000AsSessionExpired() {
        val room = PowerRoom(RoomOption("1", "开元"), RoomOption("2", "8号楼"), RoomOption("3", "305"))
        assertThrows(PowerLoginRequired::class.java) {
            DormPowerFormat.options("""{"code":"2000","IsSuccess":false}""")
        }
        assertThrows(PowerLoginRequired::class.java) {
            DormPowerFormat.reading("""{"code":"2000","RetCode":"F"}""", room, 1_000L)
        }
    }
}
