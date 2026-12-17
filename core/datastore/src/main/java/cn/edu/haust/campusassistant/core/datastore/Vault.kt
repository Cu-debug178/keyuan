package cn.edu.haust.campusassistant.core.datastore

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.first
import java.security.KeyStore
import java.util.Base64
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

private val Context.secrets by preferencesDataStore("campus_secrets")
private const val ALIAS = "campus.local.v1"

/**
 * 本地密钥保险箱（Android Keystore AES-256-GCM + DataStore Preferences）。
 *
 * 所有敏感凭据（匿名设备凭证 `device_token`/`device_uid`、教务/学习通账号密码与 Cookie）
 * 仅存于本机加密存储，绝不上传至 `charge.qianze.top`。
 */
class Vault(context: Context) {
    private val store = context.applicationContext.secrets
    private val key: SecretKey by lazy {
        val ks = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        ks.getKey(ALIAS, null) as? SecretKey ?: KeyGenerator.getInstance("AES", "AndroidKeyStore").run {
            init(
                KeyGenParameterSpec.Builder(
                    ALIAS,
                    KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT,
                )
                    .setKeySize(256)
                    .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                    .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                    .build(),
            )
            generateKey()
        }
    }

    suspend fun read(name: String): String? {
        val raw = store.data.first()[stringPreferencesKey(name)] ?: return null
        return runCatching {
            val bytes = Base64.getDecoder().decode(raw)
            if (bytes.size <= 12) return null
            Cipher.getInstance("AES/GCM/NoPadding").run {
                init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(128, bytes, 0, 12))
                updateAAD(name.toByteArray())
                doFinal(bytes, 12, bytes.size - 12).decodeToString()
            }
        }.getOrNull()
    }

    suspend fun write(name: String, value: String?) {
        val field = stringPreferencesKey(name)
        store.edit { prefs ->
            if (value == null) {
                prefs.remove(field)
            } else {
                prefs[field] = Cipher.getInstance("AES/GCM/NoPadding").run {
                    init(Cipher.ENCRYPT_MODE, key)
                    updateAAD(name.toByteArray())
                    Base64.getEncoder().encodeToString(iv + doFinal(value.toByteArray()))
                }
            }
        }
    }

    suspend fun clearCampusCredentials() {
        store.edit { prefs ->
            listOf(
                KEY_EAMS_USER,
                KEY_EAMS_PASS,
                KEY_CX_USER,
                KEY_CX_PASS,
                KEY_CAMPUS_COOKIES,
                KEY_CLASSROOM_TOKEN,
                KEY_EAMS_META,
                KEY_SCHOOL_SESSION_ACCOUNT,
                KEY_AIRCON_JWT,
                KEY_AIRCON_SESSION,
                KEY_AIRCON_FAIL_AT,
                CampusLoginMemory.SCHOOL_LOCK_UNTIL,
            ).forEach { prefs.remove(stringPreferencesKey(it)) }
            CampusAccount.entries.forEach { realm ->
                prefs.remove(stringPreferencesKey(realm.nameKey))
                prefs.remove(stringPreferencesKey(realm.retryKey))
            }
        }
    }

    suspend fun clearDeviceIdentity() {
        store.edit { prefs ->
            prefs.remove(stringPreferencesKey(KEY_DEVICE_TOKEN))
            prefs.remove(stringPreferencesKey(KEY_DEVICE_UID))
        }
    }

    companion object {
        const val KEY_DEVICE_TOKEN = "device"
        const val KEY_DEVICE_UID = "device_uid"
        /**
         * 完整的匿名设备凭据 JSON（`{token,uid,userId,expiresAt}` 或 `{"revoked":true}`）。
         *
         * 旧的两把键（[KEY_DEVICE_TOKEN] / [KEY_DEVICE_UID]）只保留作迁移来源：
         * 吊销终态必须与令牌一起原子持久化，拆成两把键会出现「令牌已清、终态没写」的窗口。
         */
        const val KEY_DEVICE_CREDENTIAL = "device_credential"
        const val KEY_EAMS_USER = "eams_user"
        const val KEY_EAMS_PASS = "eams_pass"
        const val KEY_CX_USER = "cx_user"
        const val KEY_CX_PASS = "cx_pass"
        const val KEY_CAMPUS_COOKIES = "campus_cookies"
        const val KEY_CLASSROOM_TOKEN = "classroom_token"
        const val KEY_EAMS_META = "eams_meta"
        const val KEY_SCHOOL_SESSION_ACCOUNT = "school_session_account"
        const val KEY_AIRCON_DEVICE_ID = "aircon_device_id"
        const val KEY_AIRCON_JWT = "aircon_jwt"
        const val KEY_AIRCON_SESSION = "aircon_session"
        const val KEY_AIRCON_FAIL_AT = "aircon_fail_at"
        const val KEY_AIRCON_BINDING = "aircon_room"
    }
}
