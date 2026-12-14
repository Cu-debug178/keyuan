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
    /**
     * 已订阅学院（**有序**，最多 5 个）—— 对齐参考端 `sanitizeCollegeIds` 的保序语义。
     * 旧版本以无序 Set 存储，读取时自动迁移到有序键。
     */
    val subscribedColleges: List<String> = emptyList(),
    val readNoticeKeys: Set<String> = emptySet(),
    val ignoredChaoxingCourses: Set<String> = emptySet(),
    val manualDoneTodos: Set<String> = emptySet(),
    val weekAnchorWeek: Int = 0,
    val weekAnchorMonday: String = "",
    /** 课表周末显示偏好（参考端 `haust:schedule_weekends_v1`：`auto` / `7` / `5`）。 */
    val scheduleWeekendPref: String = "auto",
    /** 课表视图偏好（参考端 `haust-kxm-sched-view`：`day` / `week`，默认 `day`）。 */
    val scheduleViewMode: String = "day",
    /**
     * 首页地图当前校区（`kaiyuan` / `xiyuan`）。空串 = 用户尚未手动固定，
     * 首次进入按今日课表与绑定宿舍自动探测（`detectDefaultCampus`）。
     *
     * 对应参考站 `Home.tsx:85-93` 的 `haust-map-campus` localStorage 键。
     */
    val mapCampus: String = "",
    /** 新手引导完成标记（参考端 `haust:onboarding_v2 = '1'`，`snapshot.ts:204`）。 */
    val onboardingCompleted: Boolean = false,
    /** 液态玻璃质感（参考端 `haust.ui.glass-mode.v1`，`glass-mode.ts`）。 */
    val glassMode: GlassMode = GlassMode.REFRACTION,
    /** 安卓原生推送偏好（23 字段，`PushPrefs`）。 */
    val pushPrefs: PushPrefs = PushPrefs.DEFAULT,
    /** 自动更新设置（`UpdateSettings`）。 */
    val updateSettings: UpdateSettings = UpdateSettings(),
    /** 更新欢迎弹窗已读版本（参考端 `haust.release.welcome.seen.v<ver>`）。 */
    val releaseWelcomeSeenVersion: String = "",
)

/**
 * 非敏感用户偏好（DataStore Preferences），与 Keystore 加密的 [Vault] 隔离存储。
 */
class AppPrefs(context: Context) {
    private val store = context.applicationContext.appPrefsStore

    val preferences: Flow<UserPreferences> = store.data.map { p ->
        val legacyColleges = p[K_COLLEGES].orEmpty().toList()
        val ordered = p[K_COLLEGES_ORDERED]
            ?.split(',')
            ?.map { it.trim() }
            ?.filter { it.isNotEmpty() }
            .orEmpty()
        val colleges = (ordered.ifEmpty { legacyColleges })
            .distinct()
            .take(5)
        UserPreferences(
            themeMode = ThemeMode.fromWire(p[K_THEME]),
            preferAmap = p[K_PREFER_AMAP] ?: false,
            amapPrivacyAccepted = p[K_AMAP_PRIVACY] ?: false,
            subscribedColleges = colleges,
            readNoticeKeys = p[K_READ_NOTICES].orEmpty(),
            ignoredChaoxingCourses = p[K_IGNORED_CX].orEmpty(),
            manualDoneTodos = p[K_DONE_TODOS].orEmpty(),
            weekAnchorWeek = p[K_ANCHOR_WEEK]?.toIntOrNull() ?: 0,
            weekAnchorMonday = p[K_ANCHOR_MONDAY].orEmpty(),
            scheduleWeekendPref = when (p[K_SCHEDULE_WEEKEND]) {
                "7" -> "7"
                "5" -> "5"
                else -> "auto"
            },
            scheduleViewMode = if (p[K_SCHEDULE_VIEW] == "week") "week" else "day",
            mapCampus = p[K_MAP_CAMPUS].orEmpty(),
            onboardingCompleted = p[K_ONBOARDING_DONE] ?: false,
            glassMode = GlassMode.fromWire(p[K_GLASS_MODE]),
            pushPrefs = PushPrefs.fromJson(p[K_PUSH_PREFS]),
            updateSettings = UpdateSettings.fromJson(p[K_UPDATE_SETTINGS]),
            releaseWelcomeSeenVersion = p[K_RELEASE_WELCOME_SEEN].orEmpty(),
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

    /** 保存已订阅学院（保序、去重、最多 5 个；重复项保留首次出现的位置）。 */
    suspend fun setSubscribedColleges(ids: Collection<String>) {
        val clean = ids.map { it.trim() }.filter { it.isNotEmpty() }.distinct().take(5)
        store.edit {
            it[K_COLLEGES_ORDERED] = clean.joinToString(",")
            it.remove(K_COLLEGES)
        }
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

    /** 保存课表周末显示偏好（`auto` / `7` / `5`）。 */
    suspend fun setScheduleWeekendPref(pref: String) {
        val clean = when (pref) {
            "7", "5" -> pref
            else -> "auto"
        }
        store.edit { it[K_SCHEDULE_WEEKEND] = clean }
    }

    /** 保存课表视图偏好（`day` / `week`）。 */
    suspend fun setScheduleViewMode(mode: String) {
        store.edit { it[K_SCHEDULE_VIEW] = if (mode == "week") "week" else "day" }
    }

    /** 固定首页地图校区（`kaiyuan` / `xiyuan`）。 */
    suspend fun setMapCampus(campusId: String) {
        store.edit { it[K_MAP_CAMPUS] = campusId }
    }

    /** 标记新手引导已完成（参考端 `markOnboardingCompleted`）。 */
    suspend fun setOnboardingCompleted(completed: Boolean = true) {
        store.edit { it[K_ONBOARDING_DONE] = completed }
    }

    suspend fun setGlassMode(mode: GlassMode) {
        store.edit { it[K_GLASS_MODE] = mode.wire }
    }

    suspend fun setPushPrefs(prefs: PushPrefs) {
        store.edit { it[K_PUSH_PREFS] = prefs.normalized().toJson().toString() }
    }

    suspend fun setUpdateSettings(settings: UpdateSettings) {
        store.edit { it[K_UPDATE_SETTINGS] = settings.toJson().toString() }
    }

    suspend fun setReleaseWelcomeSeenVersion(version: String) {
        store.edit { it[K_RELEASE_WELCOME_SEEN] = version }
    }

    /** 清空本机业务偏好（「清除登录凭据」会调用；保留引导完成标记与主题）。 */
    suspend fun clearBusinessPrefs() {
        store.edit {
            it.remove(K_READ_NOTICES)
            it.remove(K_DONE_TODOS)
            it.remove(K_IGNORED_CX)
        }
    }

    private companion object {
        val K_THEME = stringPreferencesKey("theme_mode")
        val K_PREFER_AMAP = booleanPreferencesKey("prefer_amap")
        val K_AMAP_PRIVACY = booleanPreferencesKey("amap_privacy_accepted")
        val K_COLLEGES = stringSetPreferencesKey("subscribed_colleges")
        val K_COLLEGES_ORDERED = stringPreferencesKey("subscribed_colleges_ordered")
        val K_READ_NOTICES = stringSetPreferencesKey("read_notice_keys")
        val K_IGNORED_CX = stringSetPreferencesKey("ignored_chaoxing_courses")
        val K_DONE_TODOS = stringSetPreferencesKey("manual_done_todos")
        val K_ANCHOR_WEEK = stringPreferencesKey("week_anchor_week")
        val K_ANCHOR_MONDAY = stringPreferencesKey("week_anchor_monday")
        val K_SCHEDULE_WEEKEND = stringPreferencesKey("schedule_weekend_pref")
        val K_SCHEDULE_VIEW = stringPreferencesKey("schedule_view_mode")
        val K_MAP_CAMPUS = stringPreferencesKey("map_campus")
        val K_ONBOARDING_DONE = booleanPreferencesKey("onboarding_completed")
        val K_GLASS_MODE = stringPreferencesKey("glass_mode")
        val K_PUSH_PREFS = stringPreferencesKey("push_prefs")
        val K_UPDATE_SETTINGS = stringPreferencesKey("update_settings")
        val K_RELEASE_WELCOME_SEEN = stringPreferencesKey("release_welcome_seen_version")
    }
}
