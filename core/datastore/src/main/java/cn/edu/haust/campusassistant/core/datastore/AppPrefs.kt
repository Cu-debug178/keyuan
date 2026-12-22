package cn.edu.haust.campusassistant.core.datastore

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.contentOrNull

private val Context.appPrefsStore by preferencesDataStore("campus_prefs")

internal fun mergeReadNoticeHistory(previous: List<String>, next: Collection<String>): List<String> =
    (previous + next).filter(String::isNotBlank).distinct().takeLast(600)

enum class ThemeMode(val wire: String, val label: String) {
    SYSTEM("system", "跟随系统"),
    LIGHT("light", "浅色"),
    DARK("dark", "深色");

    companion object {
        fun fromWire(value: String?): ThemeMode =
            entries.find { it.wire == value } ?: SYSTEM

        /**
         * 主题选择器的固定展示顺序 —— 参考端 `InfoModals.tsx:163-168`
         * 的 `THEME_CHOICES = [light, dark, system]`（DS-14）。
         *
         * 注意：这不是 `entries` 的声明顺序（枚举是 SYSTEM/LIGHT/DARK），
         * 界面必须按本列表渲染，不能直接用 `entries`。
         */
        val pickerOrder: List<ThemeMode> = listOf(LIGHT, DARK, SYSTEM)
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
    /**
     * 手动标记完成的学习通待办 —— **key → 完成时间戳**（D14，对齐 `chaoxing.ts:148-181`）。
     *
     * 旧版本是无时间戳的 `Set<String>`；读取时把旧值当作「刚刚完成」迁入，
     * 之后按 180 天 TTL 剪枝，跨学期不会再永久隐藏同 key 的新作业。
     */
    val manualDoneTodos: Map<String, Long> = emptyMap(),
    /** 学习通设置：进入仪表盘自动加载活动 / 进度（`Dashboard.tsx:68-85`）。 */
    val chaoxingAutoLoadActivities: Boolean = true,
    val chaoxingAutoLoadProgress: Boolean = true,
    /** 待办是否隐藏签到、通知等非任务活动（`Dashboard.tsx:469`）。 */
    val chaoxingHideNonTaskActivities: Boolean = true,
    /** 考试安全模式（`chaoxing.ts:282-303` 的 `haust:chaoxing_exam_safe_v1`）。 */
    val chaoxingExamSafeMode: Boolean = false,
    /** 学习通资料下载历史（`chaoxing.ts:211-280`，最多 50 条）。 */
    val chaoxingDownloadHistory: List<ChaoxingDownloadRecord> = emptyList(),
    /** 学习通最近一次登录账号（仅账号/手机号，不含密码，`chaoxing-auth.ts:9-19`）。 */
    val chaoxingLastAccount: String = "",
    val weekAnchorWeek: Int = 0,
    val weekAnchorMonday: String = "",
    /** 课表周末显示偏好（参考端 `haust:schedule_weekends_v1`：`auto` / `7` / `5`）。 */
    val scheduleWeekendPref: String = "auto",
    /** 课表视图偏好（参考端 `haust-kxm-sched-view`：`day` / `week`，默认 `day`）。 */
    val scheduleViewMode: String = "day",
    /**
     * 全局默认校区（`kaiyuan` / `xiyuan`）——首页地图、充电桩列表与统计共用。
     * 一律默认西苑；只有用户显式选择开元后才切换（不再按课表/宿舍自动探测）。
     */
    val mapCampus: String = "xiyuan",
    /** 首页地图视图模式（`d25` / `d3` / `d2`），跨会话保存。 */
    val homeMapMode: String = "d25",
    /** 首页 dock 展开的 POI 类别（空串 / `express` / `bath` / `charger`），跨会话保存。 */
    val homeDockPoi: String = "",
    /** 新手引导完成标记（参考端 `haust:onboarding_v2 = '1'`，`snapshot.ts:204`）。 */
    val onboardingCompleted: Boolean = false,
    val completedLegacyOnboarding: Boolean = false,
    /** 液态玻璃质感（参考端 `haust.ui.glass-mode.v1`，`glass-mode.ts`）。 */
    val glassMode: GlassMode = GlassMode.REFRACTION,
    /** 安卓原生推送偏好（23 字段，`PushPrefs`）。 */
    val pushPrefs: PushPrefs = PushPrefs.DEFAULT,
    /** 自动更新设置（`UpdateSettings`）。 */
    val updateSettings: UpdateSettings = UpdateSettings(),
    /** 更新欢迎弹窗已读版本（参考端 `haust.release.welcome.seen.v<ver>`）。 */
    val releaseWelcomeSeenVersion: String = "",
    val lastTab: String = "home",
    val demoMode: Boolean = false,
    val demoTipDismissed: Boolean = false,
    val dauEnabled: Boolean = true,
    val powerTab: String = "aircon",
)

/**
 * 非敏感用户偏好（DataStore Preferences），与 Keystore 加密的 [Vault] 隔离存储。
 */
class AppPrefs internal constructor(
    private val store: DataStore<Preferences>,
    private val validCollegeIds: Set<String> = emptySet(),
) {
    constructor(context: Context, validCollegeIds: Set<String> = emptySet()) :
        this(context.applicationContext.appPrefsStore, validCollegeIds)

    val preferences: Flow<UserPreferences> = store.data.map { p ->
        val onboarding = readOnboardingVersion(p.asMap().mapKeys { it.key.name })
        val legacyColleges = p[K_COLLEGES].orEmpty().toList()
        val ordered = p[K_COLLEGES_ORDERED]
            ?.split(',')
            ?.map { it.trim() }
            ?.filter { it.isNotEmpty() }
            .orEmpty()
        val colleges = normalizeColleges(ordered.ifEmpty { legacyColleges })
        val manualDone = p[K_DONE_TODOS_JSON]?.let { decodeChaoxingManualDone(it) }
            ?: migrateLegacyChaoxingManualDone(p[K_DONE_TODOS_LEGACY].orEmpty())
        UserPreferences(
            themeMode = ThemeMode.fromWire(p[K_THEME]),
            preferAmap = p[K_PREFER_AMAP] ?: false,
            amapPrivacyAccepted = p[K_AMAP_PRIVACY] ?: false,
            subscribedColleges = colleges,
            readNoticeKeys = readNoticeHistory(p).toSet(),
            ignoredChaoxingCourses = p[K_IGNORED_CX].orEmpty(),
            manualDoneTodos = manualDone,
            chaoxingAutoLoadActivities = p[K_CX_AUTO_ACTIVITIES] ?: true,
            chaoxingAutoLoadProgress = p[K_CX_AUTO_PROGRESS] ?: true,
            chaoxingHideNonTaskActivities = p[K_CX_HIDE_NON_TASK] ?: true,
            chaoxingExamSafeMode = p[K_CX_EXAM_SAFE] ?: false,
            chaoxingDownloadHistory = decodeChaoxingDownloadHistory(p[K_CX_DOWNLOAD_HISTORY]),
            chaoxingLastAccount = p[K_CX_LAST_ACCOUNT].orEmpty(),
            weekAnchorWeek = p[K_ANCHOR_WEEK]?.toIntOrNull() ?: 0,
            weekAnchorMonday = p[K_ANCHOR_MONDAY].orEmpty(),
            scheduleWeekendPref = when (p[K_SCHEDULE_WEEKEND]) {
                "7" -> "7"
                "5" -> "5"
                else -> "auto"
            },
            scheduleViewMode = if (p[K_SCHEDULE_VIEW] == "week") "week" else "day",
            mapCampus = if (p[K_MAP_CAMPUS] == "kaiyuan") "kaiyuan" else "xiyuan",
            homeMapMode = when (p[K_HOME_MAP_MODE]) {
                "d3" -> "d3"
                "d2" -> "d2"
                else -> "d25"
            },
            homeDockPoi = p[K_HOME_DOCK_POI].orEmpty()
                .takeIf { it == "express" || it == "bath" || it == "charger" }.orEmpty(),
            onboardingCompleted = onboarding.completed,
            completedLegacyOnboarding = onboarding.previous,
            glassMode = GlassMode.fromWire(p[K_GLASS_MODE]),
            pushPrefs = PushPrefs.fromJson(p[K_PUSH_PREFS]),
            updateSettings = UpdateSettings.fromJson(p[K_UPDATE_SETTINGS]),
            releaseWelcomeSeenVersion = p[K_RELEASE_WELCOME_SEEN].orEmpty(),
            lastTab = SavedTabPolicy.normalize(p[K_LAST_TAB]),
            demoMode = p[K_DEMO_MODE] ?: false,
            demoTipDismissed = p[K_DEMO_TIP] ?: false,
            dauEnabled = p[K_DAU_ENABLED] ?: true,
            powerTab = if (p[K_POWER_TAB] == "dorm") "dorm" else "aircon",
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
        val clean = normalizeColleges(ids)
        store.edit {
            it[K_COLLEGES_ORDERED] = clean.joinToString(",")
            it.remove(K_COLLEGES)
        }
    }

    private fun normalizeColleges(ids: Collection<String>) =
        ids.map(String::trim).filter { it in validCollegeIds }.distinct().take(5)

    private fun readNoticeHistory(prefs: Preferences): List<String> =
        prefs[K_READ_NOTICES_ORDERED]?.let { raw ->
            runCatching { Json.decodeFromString<List<String>>(raw) }.getOrNull()
        } ?: prefs[K_READ_NOTICES].orEmpty().toList()

    suspend fun markNoticeRead(key: String) = markAllNoticesRead(listOf(key))

    suspend fun markAllNoticesRead(keys: Collection<String>) {
        store.edit { prefs ->
            val next = mergeReadNoticeHistory(readNoticeHistory(prefs), keys)
            prefs[K_READ_NOTICES_ORDERED] = Json.encodeToString(next)
            prefs.remove(K_READ_NOTICES)
        }
    }

    /**
     * 勾选/取消学习通待办（D14）。
     *
     * 勾选时写入当前时间戳并顺手剪枝 180 天 TTL；取消时移除该 key。
     * 返回操作后的映射，供 UI 立即更新（DataStore 回流有延迟）。
     */
    suspend fun toggleManualDoneTodo(key: String, now: Long = System.currentTimeMillis()): Map<String, Long> {
        var result: Map<String, Long> = emptyMap()
        store.edit { prefs ->
            val current = decodeChaoxingManualDone(prefs[K_DONE_TODOS_JSON])
                .toMutableMap()
            // 兼容「旧格式还没迁移」的窗口：把 legacy set 一起并进来
            current.putAll(migrateLegacyChaoxingManualDone(prefs[K_DONE_TODOS_LEGACY].orEmpty(), now))
            if (key in current) current.remove(key) else current[key] = now
            val pruned = pruneChaoxingManualDone(current, now)
            prefs[K_DONE_TODOS_JSON] = encodeChaoxingManualDone(pruned, now)
            prefs.remove(K_DONE_TODOS_LEGACY)
            result = pruned
        }
        return result
    }

    /** 撤销一次手动完成（`Dashboard.tsx:445-460` 的 undo）。 */
    suspend fun removeManualDoneTodo(key: String) {
        store.edit { prefs ->
            val current = decodeChaoxingManualDone(prefs[K_DONE_TODOS_JSON]).toMutableMap()
            if (current.remove(key) != null) {
                prefs[K_DONE_TODOS_JSON] = encodeChaoxingManualDone(current)
            }
        }
    }

    suspend fun clearManualDoneTodos() {
        store.edit {
            it.remove(K_DONE_TODOS_JSON)
            it.remove(K_DONE_TODOS_LEGACY)
        }
    }

    suspend fun setIgnoredChaoxingCourses(courses: Set<String>) {
        store.edit { it[K_IGNORED_CX] = courses }
    }

    suspend fun setChaoxingAutoLoadActivities(enabled: Boolean) {
        store.edit { it[K_CX_AUTO_ACTIVITIES] = enabled }
    }

    suspend fun setChaoxingAutoLoadProgress(enabled: Boolean) {
        store.edit { it[K_CX_AUTO_PROGRESS] = enabled }
    }

    suspend fun setChaoxingHideNonTaskActivities(enabled: Boolean) {
        store.edit { it[K_CX_HIDE_NON_TASK] = enabled }
    }

    /** 考试安全模式（`chaoxing.ts:285-303`）。 */
    suspend fun setChaoxingExamSafeMode(enabled: Boolean) {
        store.edit { it[K_CX_EXAM_SAFE] = enabled }
    }

    /** 写入下载历史（会在写前归一化：uri 去重、按 savedAt 降序、最多 50 条）。 */
    suspend fun setChaoxingDownloadHistory(records: List<ChaoxingDownloadRecord>) {
        store.edit { it[K_CX_DOWNLOAD_HISTORY] = encodeChaoxingDownloadHistory(records) }
    }

    suspend fun clearChaoxingDownloadHistory() {
        store.edit { it.remove(K_CX_DOWNLOAD_HISTORY) }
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

    /** 固定全局默认校区（`kaiyuan` / `xiyuan`，其余值一律回落西苑）。 */
    suspend fun setMapCampus(campusId: String) {
        store.edit { it[K_MAP_CAMPUS] = if (campusId == "kaiyuan") "kaiyuan" else "xiyuan" }
    }

    /** 保存首页地图视图模式（`d25` / `d3` / `d2`）。 */
    suspend fun setHomeMapMode(mode: String) {
        store.edit {
            it[K_HOME_MAP_MODE] = when (mode) {
                "d3", "d2" -> mode
                else -> "d25"
            }
        }
    }

    /** 保存首页 dock 展开类别（空串 = 全部收起）。 */
    suspend fun setHomeDockPoi(poi: String) {
        store.edit { it[K_HOME_DOCK_POI] = poi }
    }

    suspend fun setPowerTab(tab: String) {
        store.edit { it[K_POWER_TAB] = if (tab == "dorm") "dorm" else "aircon" }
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

    suspend fun claimUpdateCheck(day: String): UpdateSettings? {
        var eligible: UpdateSettings? = null
        store.edit { stored ->
            val current = UpdateSettings.fromJson(stored[K_UPDATE_SETTINGS])
            current.claimDay(day)?.let { (prev, next) ->
                eligible = prev
                stored[K_UPDATE_SETTINGS] = next.toJson().toString()
            }
        }
        return eligible
    }

    suspend fun setLastTab(tab: String) {
        if (tab in SavedTabPolicy.TABS) store.edit { it[K_LAST_TAB] = tab }
    }

    suspend fun setDauEnabled(enabled: Boolean) {
        store.edit { it[K_DAU_ENABLED] = enabled }
    }

    suspend fun lastDauDay(): String? = store.data.first()[K_DAU_LAST_DAY]

    suspend fun markDauDay(day: String) {
        store.edit { it[K_DAU_LAST_DAY] = day }
    }

    suspend fun dismissDemoTip() { store.edit { it[K_DEMO_TIP] = true } }

    suspend fun setDemoMode(enabled: Boolean) {
        store.edit {
            it[K_DEMO_MODE] = enabled
            if (enabled) {
                it[K_ONBOARDING_DONE] = true
                it[K_LAST_TAB] = "home"
            }
        }
    }

    suspend fun setReleaseWelcomeSeenVersion(version: String) {
        store.edit { it[K_RELEASE_WELCOME_SEEN] = version }
    }

    suspend fun setChaoxingLastAccount(account: String) {
        val clean = sanitizeChaoxingAccount(account)
        if (clean.isEmpty()) return
        store.edit { it[K_CX_LAST_ACCOUNT] = clean }
    }

    /** 仅退出学习通时清掉上次账号（原仓 clearChaoxing 删除 CHAOXING_LAST_ACCOUNT_KEY）。 */
    suspend fun clearChaoxingLastAccount() {
        store.edit { it.remove(K_CX_LAST_ACCOUNT) }
    }

    /** 学习通任务点 pEnc 缓存（原仓 chaoxing.ts:963-1011 localStorage，6 小时 TTL）。 */
    suspend fun chaoxingPencEntries(): Map<String, Pair<String, Long>> {
        val raw = store.data.first()[K_CX_PENC] ?: return emptyMap()
        return runCatching {
            kotlinx.serialization.json.Json.parseToJsonElement(raw).jsonObject.mapValues { (_, v) ->
                val o = v.jsonObject
                (o["p"]?.jsonPrimitive?.contentOrNull ?: "") to
                    (o["t"]?.jsonPrimitive?.contentOrNull?.toLongOrNull() ?: 0L)
            }
        }.getOrDefault(emptyMap())
    }

    suspend fun putChaoxingPenc(courseId: String, clazzId: String, pEnc: String, now: Long = System.currentTimeMillis()) {
        val key = "$courseId:$clazzId"
        store.edit { prefs ->
            val current = prefs[K_CX_PENC]?.let { raw ->
                runCatching {
                    kotlinx.serialization.json.Json.parseToJsonElement(raw).jsonObject
                        .mapValues { (_, v) -> v.jsonObject }
                        .toMutableMap()
                }.getOrDefault(mutableMapOf())
            } ?: mutableMapOf()
            current[key] = kotlinx.serialization.json.buildJsonObject {
                put("p", kotlinx.serialization.json.JsonPrimitive(pEnc))
                put("t", kotlinx.serialization.json.JsonPrimitive(now.toString()))
            }
            prefs[K_CX_PENC] = kotlinx.serialization.json.JsonObject(current).toString()
        }
    }

    suspend fun removeChaoxingPenc(courseId: String, clazzId: String) {
        val key = "$courseId:$clazzId"
        store.edit { prefs ->
            val raw = prefs[K_CX_PENC] ?: return@edit
            val obj = runCatching { kotlinx.serialization.json.Json.parseToJsonElement(raw).jsonObject }.getOrNull() ?: return@edit
            val next = obj - key
            if (next.isEmpty()) prefs.remove(K_CX_PENC) else prefs[K_CX_PENC] = kotlinx.serialization.json.JsonObject(next).toString()
        }
    }

    suspend fun clearChaoxingPenc() {
        store.edit { it.remove(K_CX_PENC) }
    }

    /** 清空本机业务偏好（「清除登录凭据」会调用；保留引导完成标记与主题）。 */
    suspend fun clearBusinessPrefs() {
        store.edit {
            it.remove(K_READ_NOTICES)
            it.remove(K_READ_NOTICES_ORDERED)
            it.remove(K_CX_LAST_ACCOUNT)
            it.remove(K_ANCHOR_WEEK)
            it.remove(K_ANCHOR_MONDAY)
            it.remove(K_DONE_TODOS_JSON)
            it.remove(K_DONE_TODOS_LEGACY)
            it.remove(K_IGNORED_CX)
            it.remove(K_CX_DOWNLOAD_HISTORY)
            it.remove(K_CX_PENC)
        }
    }

    private companion object {
        val K_LAST_TAB = stringPreferencesKey("last_tab")
        val K_DEMO_MODE = booleanPreferencesKey("demo_mode")
        val K_DAU_ENABLED = booleanPreferencesKey("haust:dau_enabled_v1")
        val K_DAU_LAST_DAY = stringPreferencesKey("haust:dau_last_day_v2")
        val K_DEMO_TIP = booleanPreferencesKey("haust:demo_tip_v1")
        val K_THEME = stringPreferencesKey("theme_mode")
        val K_PREFER_AMAP = booleanPreferencesKey("prefer_amap")
        val K_AMAP_PRIVACY = booleanPreferencesKey("amap_privacy_accepted")
        val K_COLLEGES = stringSetPreferencesKey("subscribed_colleges")
        val K_COLLEGES_ORDERED = stringPreferencesKey("subscribed_colleges_ordered")
        val K_READ_NOTICES = stringSetPreferencesKey("read_notice_keys")
        val K_READ_NOTICES_ORDERED = stringPreferencesKey("read_notice_keys_ordered")
        val K_IGNORED_CX = stringSetPreferencesKey("ignored_chaoxing_courses")
        /** 新格式：`{key: timestamp}` JSON（D14） */
        val K_DONE_TODOS_JSON = stringPreferencesKey("manual_done_todos_v2")
        /** 旧格式：仅 key 的字符串集合，读时迁移到 [K_DONE_TODOS_JSON] */
        val K_DONE_TODOS_LEGACY = stringSetPreferencesKey("manual_done_todos")
        val K_CX_AUTO_ACTIVITIES = booleanPreferencesKey("chaoxing_auto_load_activities")
        val K_CX_AUTO_PROGRESS = booleanPreferencesKey("chaoxing_auto_load_progress")
        val K_CX_HIDE_NON_TASK = booleanPreferencesKey("chaoxing_hide_non_task_activities")
        val K_CX_EXAM_SAFE = booleanPreferencesKey("chaoxing_exam_safe_mode")
        val K_CX_DOWNLOAD_HISTORY = stringPreferencesKey("chaoxing_download_history")
        val K_CX_LAST_ACCOUNT = stringPreferencesKey("haust:chaoxing_last_account_v1")
        val K_CX_PENC = stringPreferencesKey("haust:chaoxing_penc_cache_v1")
        val K_ANCHOR_WEEK = stringPreferencesKey("week_anchor_week")
        val K_ANCHOR_MONDAY = stringPreferencesKey("week_anchor_monday")
        val K_SCHEDULE_WEEKEND = stringPreferencesKey("schedule_weekend_pref")
        val K_SCHEDULE_VIEW = stringPreferencesKey("schedule_view_mode")
        val K_MAP_CAMPUS = stringPreferencesKey("map_campus")
        val K_HOME_MAP_MODE = stringPreferencesKey("home_map_mode")
        val K_HOME_DOCK_POI = stringPreferencesKey("home_dock_poi")
        val K_ONBOARDING_DONE = booleanPreferencesKey(ONBOARDING_V3)
        val K_GLASS_MODE = stringPreferencesKey("glass_mode")
        val K_PUSH_PREFS = stringPreferencesKey("push_prefs")
        val K_UPDATE_SETTINGS = stringPreferencesKey("update_settings")
        val K_RELEASE_WELCOME_SEEN = stringPreferencesKey("release_welcome_seen_version")
        val K_POWER_TAB = stringPreferencesKey("haust_power_tab")
    }
}

fun sanitizeChaoxingAccount(raw: String): String = raw.trim().take(64)
