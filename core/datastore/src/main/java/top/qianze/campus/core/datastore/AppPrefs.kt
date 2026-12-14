package top.qianze.campus.core.datastore

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.appPrefsStore by preferencesDataStore("campus_prefs")

enum class ThemeMode(val wire: String, val label: String) {
    SYSTEM("system", "跟随系统"),
    LIGHT("light", "浅色"),
    DARK("dark", "深色");

    companion object {
        fun fromWire(value: String?): ThemeMode =
            entries.find { it.wire == value } ?: SYSTEM
    }
}

data class UserPreferences(
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val preferAmap: Boolean = false,
    val amapPrivacyAccepted: Boolean = false,
    val subscribedColleges: Set<String> = emptySet(),
    val readNoticeKeys: Set<String> = emptySet(),
    val ignoredChaoxingCourses: Set<String> = emptySet(),
    val manualDoneTodos: Set<String> = emptySet(),
    val weekAnchorWeek: Int = 0,
    val weekAnchorMonday: String = "",
    /**
     * 首页地图当前校区（`kaiyuan` / `xiyuan`）。空串 = 用户尚未手动固定，
     * 首次进入按今日课表与绑定宿舍自动探测（`detectDefaultCampus`）。
     *
     * 对应参考站 `Home.tsx:85-93` 的 `haust-map-campus` localStorage 键。
     */
    val mapCampus: String = "",
)

/**
 * 非敏感用户偏好（DataStore Preferences），与 Keystore 加密的 [Vault] 隔离存储。
 */
class AppPrefs(context: Context) {
    private val store = context.applicationContext.appPrefsStore

    val preferences: Flow<UserPreferences> = store.data.map { p ->
        UserPreferences(
            themeMode = ThemeMode.fromWire(p[K_THEME]),
            preferAmap = p[K_PREFER_AMAP] ?: false,
            amapPrivacyAccepted = p[K_AMAP_PRIVACY] ?: false,
            subscribedColleges = p[K_COLLEGES].orEmpty(),
            readNoticeKeys = p[K_READ_NOTICES].orEmpty(),
            ignoredChaoxingCourses = p[K_IGNORED_CX].orEmpty(),
            manualDoneTodos = p[K_DONE_TODOS].orEmpty(),
            weekAnchorWeek = p[K_ANCHOR_WEEK]?.toIntOrNull() ?: 0,
            weekAnchorMonday = p[K_ANCHOR_MONDAY].orEmpty(),
            mapCampus = p[K_MAP_CAMPUS].orEmpty(),
        )
    }

    suspend fun setThemeMode(mode: ThemeMode) {
        store.edit { it[K_THEME] = mode.wire }
    }

    suspend fun setPreferAmap(enabled: Boolean) {
        store.edit { it[K_PREFER_AMAP] = enabled }
    }

    suspend fun setAmapPrivacyAccepted(accepted: Boolean) {
        store.edit { it[K_AMAP_PRIVACY] = accepted }
    }

    suspend fun setSubscribedColleges(ids: Set<String>) {
        store.edit { it[K_COLLEGES] = ids.take(5).toSet() }
    }

    suspend fun markNoticeRead(key: String) {
        store.edit { prefs ->
            val next = prefs[K_READ_NOTICES].orEmpty().toMutableSet()
            next.add(key)
            // 仅保留最近 600 条已读键，防止无限膨胀
            prefs[K_READ_NOTICES] = if (next.size > 600) next.drop(next.size - 600).toSet() else next
        }
    }

    suspend fun markAllNoticesRead(keys: Collection<String>) {
        store.edit { prefs ->
            val next = prefs[K_READ_NOTICES].orEmpty().toMutableSet()
            next.addAll(keys)
            prefs[K_READ_NOTICES] = if (next.size > 600) next.drop(next.size - 600).toSet() else next
        }
    }

    suspend fun toggleManualDoneTodo(key: String) {
        store.edit { prefs ->
            val next = prefs[K_DONE_TODOS].orEmpty().toMutableSet()
            if (!next.add(key)) next.remove(key)
            prefs[K_DONE_TODOS] = next
        }
    }

    suspend fun clearManualDoneTodos() {
        store.edit { it.remove(K_DONE_TODOS) }
    }

    suspend fun setIgnoredChaoxingCourses(courses: Set<String>) {
        store.edit { it[K_IGNORED_CX] = courses }
    }

    suspend fun setWeekAnchor(week: Int, mondayIso: String) {
        store.edit {
            it[K_ANCHOR_WEEK] = week.toString()
            it[K_ANCHOR_MONDAY] = mondayIso
        }
    }

    /** 固定首页地图校区（`kaiyuan` / `xiyuan`）。 */
    suspend fun setMapCampus(campusId: String) {
        store.edit { it[K_MAP_CAMPUS] = campusId }
    }

    private companion object {
        val K_THEME = stringPreferencesKey("theme_mode")
        val K_PREFER_AMAP = booleanPreferencesKey("prefer_amap")
        val K_AMAP_PRIVACY = booleanPreferencesKey("amap_privacy_accepted")
        val K_COLLEGES = stringSetPreferencesKey("subscribed_colleges")
        val K_READ_NOTICES = stringSetPreferencesKey("read_notice_keys")
        val K_IGNORED_CX = stringSetPreferencesKey("ignored_chaoxing_courses")
        val K_DONE_TODOS = stringSetPreferencesKey("manual_done_todos")
        val K_ANCHOR_WEEK = stringPreferencesKey("week_anchor_week")
        val K_ANCHOR_MONDAY = stringPreferencesKey("week_anchor_monday")
        val K_MAP_CAMPUS = stringPreferencesKey("map_campus")
    }
}
