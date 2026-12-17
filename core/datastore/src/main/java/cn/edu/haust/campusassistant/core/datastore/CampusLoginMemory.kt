package cn.edu.haust.campusassistant.core.datastore

import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.json.*

enum class CampusAccount(val nameKey: String, val retryKey: String) {
    SCHOOL("eams_credentials", "eams_recovery"),
    CHAOXING("cx_credentials", "cx_recovery")
}

class CampusLoginMemory(private val vault: Vault) {
    class Credentials(val account: String, val password: String)
    private val mutex = Mutex()

    suspend fun load(realm: CampusAccount): Credentials? =
        vault.read(realm.nameKey)?.let { raw ->
            runCatching {
                val obj = Json.parseToJsonElement(raw).jsonObject
                Credentials(obj.getValue("user").jsonPrimitive.content, obj.getValue("password").jsonPrimitive.content)
            }.getOrNull()?.takeIf { it.account.isNotBlank() && it.password.isNotBlank() }
        }

    suspend fun confirmed(realm: CampusAccount, credential: Credentials?, remember: Boolean) = mutex.withLock {
        if (credential != null) vault.write(realm.nameKey, if (remember) buildJsonObject {
            put("user", credential.account)
            put("password", credential.password)
        }.toString() else null)
        vault.write(realm.retryKey, null)
        if (realm == CampusAccount.SCHOOL) vault.write(SCHOOL_LOCK_UNTIL, null)
    }

    private suspend fun schoolRecoveryBlocked(realm: CampusAccount, now: Long): Boolean =
        realm == CampusAccount.SCHOOL && isSchoolLockActive(vault.read(SCHOOL_LOCK_UNTIL), now)

    suspend fun canRecover(realm: CampusAccount, now: Long = System.currentTimeMillis()): Boolean =
        !schoolRecoveryBlocked(realm, now) && mayRecover(vault.read(realm.retryKey), now) && load(realm) != null

    /** 无感续登冷却结束的绝对时间（原仓 retryAt = lastAt + AUTO_LOGIN_COOLDOWN_MS）；无记录返回 null。 */
    suspend fun recoveryRetryAt(realm: CampusAccount): Long? =
        vault.read(realm.retryKey)?.toLongOrNull()?.let { it + AUTO_LOGIN_COOLDOWN_MS }

    suspend fun reserveRecovery(realm: CampusAccount, now: Long = System.currentTimeMillis()): Credentials? = mutex.withLock {
        val marker = vault.read(realm.retryKey)
        if (schoolRecoveryBlocked(realm, now) || !mayRecover(marker, now)) return@withLock null
        val creds = load(realm) ?: return@withLock null
        vault.write(realm.retryKey, now.toString())
        creds
    }

    companion object {
        const val AUTO_LOGIN_COOLDOWN_MS = 60_000L
        const val SCHOOL_LOCK_UNTIL = "school_cas_lock_until"
        const val SCHOOL_LOCK_MS = 5 * 60_000L

        fun isSchoolLockActive(raw: String?, now: Long): Boolean =
            raw?.toLongOrNull()?.let { now < it } == true

        fun mayRecover(marker: String?, now: Long): Boolean {
            if (marker == "blocked") return false
            val last = marker?.toLongOrNull() ?: return true
            return now - last >= AUTO_LOGIN_COOLDOWN_MS
        }
    }

    /** 手动刷新或点击重试时清掉时间冷却（锁定/密码错误熔断 `"blocked"` 保留）。 */
    suspend fun clearCooldown(realm: CampusAccount) = mutex.withLock {
        if (vault.read(realm.retryKey) != "blocked") {
            vault.write(realm.retryKey, null)
        }
    }

    suspend fun blockRecovery(realm: CampusAccount) = mutex.withLock {
        if (realm == CampusAccount.SCHOOL) {
            vault.write(SCHOOL_LOCK_UNTIL, (System.currentTimeMillis() + SCHOOL_LOCK_MS).toString())
        } else {
            vault.write(realm.retryKey, "blocked")
        }
    }
    suspend fun erase(realm: CampusAccount) = mutex.withLock {
        vault.write(realm.nameKey, null)
        vault.write(realm.retryKey, null)
        if (realm == CampusAccount.SCHOOL) vault.write(SCHOOL_LOCK_UNTIL, null)
    }
}
