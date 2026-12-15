package cn.edu.haust.campusassistant

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.put
import cn.edu.haust.campusassistant.core.datastore.Vault
import cn.edu.haust.campusassistant.core.network.ChargeBackend

/**
 * 匿名设备凭据存储 —— Android Keystore AES-256-GCM（[Vault]）。
 *
 * ## 为什么存一整个 JSON 而不是两把键
 * 服务端可能返回 `DEVICE_REVOKED` 终态。它必须与「令牌已清空」**原子地**一起落盘，
 * 否则会出现「令牌没了、终态也没写」的窗口：进程重启后会被当成新设备静默注册，
 * 从而绕过服务端的封禁。所以新实现把 `{token,uid,userId,expiresAt}` 与
 * `{"revoked":true}` 统一存进 [Vault.KEY_DEVICE_CREDENTIAL]。
 *
 * 旧版本的两把键（`device` / `device_uid`）只作为迁移来源读取一次，
 * 写入新键后即可清掉；迁移不成功则视为未激活。
 */
class VaultDeviceStore(private val vault: Vault) : ChargeBackend.DeviceStore {

    override suspend fun load(): ChargeBackend.StoredDevice? {
        val raw = vault.read(Vault.KEY_DEVICE_CREDENTIAL)
        if (!raw.isNullOrBlank()) {
            parse(raw)?.let { return it }
            // 内容损坏：不要静默注册新设备，交给上层重新激活
            return null
        }
        // 旧版本迁移：两把键都存在才算有效凭据
        val token = vault.read(Vault.KEY_DEVICE_TOKEN)?.takeIf { it.isNotBlank() } ?: return null
        val uid = vault.read(Vault.KEY_DEVICE_UID)?.takeIf { it.isNotBlank() } ?: return null
        val credential = ChargeBackend.Credential(token = token, uid = uid)
        save(credential)
        return credential
    }

    override suspend fun save(value: ChargeBackend.StoredDevice) {
        val json = when (value) {
            ChargeBackend.Revoked -> buildJsonObject { put("revoked", true) }
            is ChargeBackend.Credential -> buildJsonObject {
                put("token", value.token)
                put("uid", value.uid)
                value.userId?.let { put("userId", it) }
                value.expiresAt?.let { put("expiresAt", it) }
            }
        }
        vault.write(Vault.KEY_DEVICE_CREDENTIAL, json.toString())
    }

    override suspend fun clear() {
        // 三把键一起清：避免旧键残留被下次 load 当成有效凭据迁移回来
        vault.write(Vault.KEY_DEVICE_CREDENTIAL, null)
        vault.write(Vault.KEY_DEVICE_TOKEN, null)
        vault.write(Vault.KEY_DEVICE_UID, null)
    }

    private fun parse(raw: String): ChargeBackend.StoredDevice? = runCatching {
        val obj = Json.parseToJsonElement(raw).jsonObject
        val revoked = (obj["revoked"] as? JsonPrimitive)?.contentOrNull
        if (revoked == "true") return ChargeBackend.Revoked
        val token = (obj["token"] as? JsonPrimitive)?.contentOrNull?.takeIf { it.isNotBlank() }
            ?: return null
        val uid = (obj["uid"] as? JsonPrimitive)?.contentOrNull?.takeIf { it.isNotBlank() }
            ?: return null
        ChargeBackend.Credential(
            token = token,
            uid = uid,
            userId = (obj["userId"] as? JsonPrimitive)?.contentOrNull?.toLongOrNull(),
            expiresAt = (obj["expiresAt"] as? JsonPrimitive)?.contentOrNull,
        )
    }.getOrNull()
}
