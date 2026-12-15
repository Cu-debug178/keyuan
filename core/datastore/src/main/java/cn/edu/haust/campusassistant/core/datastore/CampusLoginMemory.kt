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
    }

    suspend fun canRecover(realm: CampusAccount, now: Long = System.currentTimeMillis()): Boolean =
        mayRecover(vault.read(realm.retryKey), now) && load(realm) != null

    suspend fun reserveRecovery(realm: CampusAccount, now: Long = System.currentTimeMillis()): Credentials? = mutex.withLock {
        val marker = vault.read(realm.retryKey)
        if (!mayRecover(marker, now)) return@withLock null
        val creds = load(realm) ?: return@withLock null
        vault.write(realm.retryKey, now.toString())
        creds
    }

    companion object {
        fun mayRecover(marker: String?, now: Long): Boolean {
            if (marker == "blocked") return false
            val last = marker?.toLongOrNull() ?: return true
            return now - last >= 5 * 60_000L
        }
    }

    suspend fun blockRecovery(realm: CampusAccount) = mutex.withLock { vault.write(realm.retryKey, "blocked") }
    suspend fun erase(realm: CampusAccount) = mutex.withLock {
        vault.write(realm.nameKey, null)
        vault.write(realm.retryKey, null)
    }
}
