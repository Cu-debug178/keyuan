package cn.edu.haust.campusassistant

import java.net.URLEncoder
import java.security.KeyFactory
import java.security.SecureRandom
import java.security.spec.X509EncodedKeySpec
import java.util.Base64
import java.util.concurrent.TimeUnit
import javax.crypto.Cipher
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull
import kotlinx.serialization.json.put
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.MediaType.Companion.toMediaType
import cn.edu.haust.campusassistant.core.datastore.CampusAccount
import cn.edu.haust.campusassistant.core.datastore.CampusLoginMemory
import cn.edu.haust.campusassistant.core.datastore.Vault

/** CAS JWT 换取结果（对齐 `api.ts:1115-1168` 与 `SchoolBrowserPlugin.java:1672-1756`）。 */
sealed class CasTokenResult {
    data class Success(val token: String, val username: String) : CasTokenResult()
    data class Error(val code: String, val message: String) : CasTokenResult()
}

interface TokenVault {
    suspend fun read(name: String): String?
    suspend fun write(name: String, value: String?)
    suspend fun loadSchoolCredential(): CampusLoginMemory.Credentials?
}

internal object CasTokenCrypto {
    private const val DEVICE_ALPHABET = "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789"
    private val random = SecureRandom()

    fun randomDeviceId(length: Int = 24): String = buildString(length) {
        repeat(length) { append(DEVICE_ALPHABET[random.nextInt(DEVICE_ALPHABET.length)]) }
    }

    fun isValidDeviceId(id: String?): Boolean =
        id != null && Regex("^[A-Za-z0-9]{16,32}$").matches(id)

    fun encryptPasswordRsa(pemPublicKey: String, password: String): String {
        val base64Key = pemPublicKey
            .replace("-----BEGIN PUBLIC KEY-----", "")
            .replace("-----END PUBLIC KEY-----", "")
            .replace(Regex("\\s+"), "")
        val keyBytes = Base64.getDecoder().decode(base64Key)
        val pubKey = KeyFactory.getInstance("RSA").generatePublic(X509EncodedKeySpec(keyBytes))
        val cipher = Cipher.getInstance("RSA/ECB/PKCS1Padding")
        cipher.init(Cipher.ENCRYPT_MODE, pubKey)
        val encrypted = cipher.doFinal(password.toByteArray(Charsets.UTF_8))
        return "__RSA__" + Base64.getEncoder().encodeToString(encrypted)
    }

    fun parseJwtExpSeconds(jwt: String): Long {
        return runCatching {
            val part = jwt.split('.').getOrNull(1) ?: return 0L
            val padded = part.replace('-', '+').replace('_', '/')
                .let { s -> s + "=".repeat((4 - s.length % 4) % 4) }
            val json = Json.parseToJsonElement(Base64.getDecoder().decode(padded).decodeToString()).jsonObject
            json["exp"]?.jsonPrimitive?.longOrNull ?: 0L
        }.getOrDefault(0L)
    }

    fun buildPasswordLoginForm(username: String, encodedPassword: String, deviceId: String): String =
        "username=" + URLEncoder.encode(username, "UTF-8") +
            "&password=" + URLEncoder.encode(encodedPassword, "UTF-8") +
            "&appId=" + URLEncoder.encode("com.lantu.MobileCampus.haust", "UTF-8") +
            "&geo=" +
            "&deviceId=" + URLEncoder.encode(deviceId, "UTF-8") +
            "&osType=android" +
            "&clientId="
}

/**
 * 复用本机 Keystore 教务凭据，向 `cas.haust.edu.cn` 申请 30 天 `idToken`：
 * - 单飞互斥 + 10 分钟失败冷却（防锁号保护）；
 * - `idToken` 距离过期 > 24h 时直接命中缓存，> 60s 时作为失败兜底；
 * - 仅直连 `cas.haust.edu.cn` 公开公钥与令牌登录接口，不触碰充电后端或校园 Cookie。
 */
class CasTokenAuth(
    private val vault: TokenVault,
    private val now: () -> Long = System::currentTimeMillis,
    private val transport: Transport = OkHttpTransport(),
) {
    constructor(
        vault: Vault,
        loginMemory: CampusLoginMemory,
        now: () -> Long = System::currentTimeMillis,
        transport: Transport = OkHttpTransport(),
    ) : this(
        vault = object : TokenVault {
            override suspend fun read(name: String): String? = vault.read(name)
            override suspend fun write(name: String, value: String?) = vault.write(name, value)
            override suspend fun loadSchoolCredential(): CampusLoginMemory.Credentials? =
                loginMemory.load(CampusAccount.SCHOOL)
        },
        now = now,
        transport = transport,
    )
    interface Transport {
        fun getPublicKey(): String
        fun postPasswordLogin(formBody: String): Pair<Int, String>
    }

    class OkHttpTransport : Transport {
        private val client = OkHttpClient.Builder()
            .followRedirects(false)
            .followSslRedirects(false)
            .connectTimeout(12, TimeUnit.SECONDS)
            .readTimeout(12, TimeUnit.SECONDS)
            .callTimeout(15, TimeUnit.SECONDS)
            .build()

        override fun getPublicKey(): String {
            val req = Request.Builder().url(CAS_PUBLIC_KEY_URL).get().build()
            client.newCall(req).execute().use { resp ->
                check(resp.code in 200..299) { "publicKey HTTP ${resp.code}" }
                return resp.body?.string().orEmpty()
            }
        }

        override fun postPasswordLogin(formBody: String): Pair<Int, String> {
            val req = Request.Builder()
                .url(CAS_TOKEN_LOGIN_URL)
                .header("Accept", "application/json")
                .post(formBody.toRequestBody("application/x-www-form-urlencoded; charset=UTF-8".toMediaType()))
                .build()
            client.newCall(req).execute().use { resp ->
                return resp.code to resp.body?.string().orEmpty()
            }
        }
    }

    private val CAS_CREDENTIAL_REJECTED = Regex("被锁住|已锁定|账户锁定|密码错误|用户名或密码|账号或密码")

    private val tokenLock = Mutex()

    suspend fun currentAccount(): String? = vault.loadSchoolCredential()?.account

    suspend fun fetchIdToken(): CasTokenResult = withContext(Dispatchers.IO) {
        val cred = vault.loadSchoolCredential()
            ?: run {
                cn.edu.haust.campusassistant.core.network.CampusAuthDiag.record(stage = "cas_token_no_credential", outcome = "fail")
                return@withContext CasTokenResult.Error("NO_SAVED_CREDENTIAL", "请先登录教务并勾选“保存密码”，再查询电费")
            }

        val cached = readCachedJwt()
        val nowMs = now()
        val cachedValid = cached != null && cached.username == cred.account &&
            cached.expSec * 1000L - nowMs > 60_000L
        if (cachedValid && cached!!.expSec * 1000L - nowMs > 24 * 3600_000L) {
            cn.edu.haust.campusassistant.core.network.CampusAuthDiag.record(stage = "cas_token_cache_hit", outcome = "ok")
            return@withContext CasTokenResult.Success(cached.token, cred.account)
        }

        tokenLock.withLock {
            val latestCred = vault.loadSchoolCredential()
                ?: return@withLock CasTokenResult.Error("NO_SAVED_CREDENTIAL", "请先登录教务并勾选“保存密码”，再查询电费")
            val rechecked = readCachedJwt()
            val curNow = now()
            val reValid = rechecked != null && rechecked.username == latestCred.account &&
                rechecked.expSec * 1000L - curNow > 60_000L
            if (reValid && rechecked!!.expSec * 1000L - curNow > 24 * 3600_000L) {
                return@withLock CasTokenResult.Success(rechecked.token, latestCred.account)
            }

            if (CampusLoginMemory.isSchoolLockActive(vault.read(CampusLoginMemory.SCHOOL_LOCK_UNTIL), curNow)) {
                if (reValid) return@withLock CasTokenResult.Success(rechecked!!.token, latestCred.account)
                cn.edu.haust.campusassistant.core.network.CampusAuthDiag.record(stage = "cas_token_lock_active", outcome = "blocked", reason = "school_lock")
                return@withLock CasTokenResult.Error("CAS_TOKEN_ERROR", "统一身份认证防锁号保护中，请 5 分钟后再试")
            }

            val lastFail = vault.read(Vault.KEY_AIRCON_FAIL_AT)?.toLongOrNull() ?: 0L
            if (lastFail > 0L && curNow - lastFail in 0L until FAIL_COOLDOWN_MS) {
                if (reValid) return@withLock CasTokenResult.Success(rechecked!!.token, latestCred.account)
                cn.edu.haust.campusassistant.core.network.CampusAuthDiag.record(stage = "cas_token_cooldown", outcome = "blocked", reason = "fail_cooldown")
                return@withLock CasTokenResult.Error(
                    "CAS_TOKEN_ERROR",
                    "电费认证冷却中（防锁号保护），请稍后重试",
                )
            }

            try {
                val deviceId = getOrCreateDeviceId()
                val pem = transport.getPublicKey()
                val encodedPw = CasTokenCrypto.encryptPasswordRsa(pem, latestCred.password)
                val form = CasTokenCrypto.buildPasswordLoginForm(latestCred.account, encodedPw, deviceId)
                val (status, body) = transport.postPasswordLogin(form)
                val obj = runCatching { Json.parseToJsonElement(body).jsonObject }.getOrNull()
                val token = (obj?.get("data") as? JsonObject)?.get("idToken")?.jsonPrimitive?.contentOrNull
                    ?: obj?.get("idToken")?.jsonPrimitive?.contentOrNull
                    ?: ""
                if (status == 200 && token.isNotBlank()) {
                    val exp = CasTokenCrypto.parseJwtExpSeconds(token).takeIf { it > 0L }
                        ?: (curNow / 1000L + 25L * 86400L)
                    saveCachedJwt(token, exp, latestCred.account)
                    vault.write(Vault.KEY_AIRCON_FAIL_AT, null)
                    return@withLock CasTokenResult.Success(token, latestCred.account)
                }
                vault.write(Vault.KEY_AIRCON_FAIL_AT, curNow.toString())
                val msg = obj?.get("message")?.jsonPrimitive?.contentOrNull
                    ?: obj?.get("msg")?.jsonPrimitive?.contentOrNull
                    ?: "HTTP $status"
                val rejected = CAS_CREDENTIAL_REJECTED.containsMatchIn(msg)
                if (rejected) {
                    vault.write(CampusLoginMemory.SCHOOL_LOCK_UNTIL, (now() + CampusLoginMemory.SCHOOL_LOCK_MS).toString())
                }
                cn.edu.haust.campusassistant.core.network.CampusAuthDiag.record(
                    stage = if (rejected) "cas_credential_rejected" else "cas_token_failed",
                    httpStatus = status, outcome = "fail", reason = if (rejected) "credentials" else "no_token",
                )
                if (reValid) return@withLock CasTokenResult.Success(rechecked!!.token, latestCred.account)
                return@withLock CasTokenResult.Error("CAS_TOKEN_ERROR", "统一身份认证换取电费令牌失败（$msg）")
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (e: Exception) {
                vault.write(Vault.KEY_AIRCON_FAIL_AT, now().toString())
                cn.edu.haust.campusassistant.core.network.CampusAuthDiag.record(stage = "cas_token_network", outcome = "fail", reason = e.javaClass.simpleName)
                if (reValid) return@withLock CasTokenResult.Success(rechecked!!.token, latestCred.account)
                return@withLock CasTokenResult.Error(
                    "CAS_TOKEN_NETWORK",
                    "统一身份认证网络异常（${e.message ?: "network"}）",
                )
            }
        }
    }

    suspend fun clearCache() = tokenLock.withLock {
        vault.write(Vault.KEY_AIRCON_JWT, null)
        vault.write(Vault.KEY_AIRCON_FAIL_AT, null)
    }

    suspend fun clearFailCooldown() = tokenLock.withLock {
        vault.write(Vault.KEY_AIRCON_FAIL_AT, null)
    }

    private suspend fun getOrCreateDeviceId(): String {
        val saved = vault.read(Vault.KEY_AIRCON_DEVICE_ID)
        if (CasTokenCrypto.isValidDeviceId(saved)) return saved!!
        val created = CasTokenCrypto.randomDeviceId()
        vault.write(Vault.KEY_AIRCON_DEVICE_ID, created)
        return created
    }

    private data class CachedJwt(val token: String, val expSec: Long, val username: String)

    private suspend fun readCachedJwt(): CachedJwt? {
        val raw = vault.read(Vault.KEY_AIRCON_JWT) ?: return null
        return runCatching {
            val obj = Json.parseToJsonElement(raw).jsonObject
            val token = obj["token"]?.jsonPrimitive?.contentOrNull.orEmpty()
            val exp = obj["exp"]?.jsonPrimitive?.longOrNull ?: 0L
            val username = obj["username"]?.jsonPrimitive?.contentOrNull.orEmpty()
            if (token.isBlank() || exp <= 0L || username.isBlank()) null else CachedJwt(token, exp, username)
        }.getOrNull()
    }

    private suspend fun saveCachedJwt(token: String, expSec: Long, username: String) {
        vault.write(
            Vault.KEY_AIRCON_JWT,
            buildJsonObject {
                put("token", token)
                put("exp", expSec)
                put("username", username)
            }.toString(),
        )
    }

    companion object {
        const val CAS_PUBLIC_KEY_URL = "https://cas.haust.edu.cn/cas/jwt/publicKey"
        const val CAS_TOKEN_LOGIN_URL = "https://cas.haust.edu.cn/token/password/passwordLogin"
        const val FAIL_COOLDOWN_MS = 2 * 60_000L
    }
}
