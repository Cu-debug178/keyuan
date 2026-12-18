package cn.edu.haust.campusassistant

import java.util.concurrent.atomic.AtomicBoolean
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import cn.edu.haust.campusassistant.feature.study.StudyUiState
import cn.edu.haust.campusassistant.ui.warmUpSchoolPortal
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.*
import cn.edu.haust.campusassistant.core.datastore.CampusAccount
import cn.edu.haust.campusassistant.core.datastore.UserPreferences
import cn.edu.haust.campusassistant.core.network.RefreshQueue

/** Home state is normalized into the existing Room snapshots and notice tables. These timestamps
 * preserve per-source freshness across process death without duplicating a private timetable. */
internal data class HomeSnapshot(
    val academicAt: Long = 0,
    val noticeAt: Long = 0,
    val cardAt: Long = 0,
    val dormAt: Long = 0,
    val airconAt: Long = 0,
    val noticeSchools: String = "",
) {
    fun encode(): String = buildJsonObject {
        put("academic", academicAt); put("notices", noticeAt); put("card", cardAt); put("dorm", dormAt)
        put("aircon", airconAt)
        put("noticeSchools", noticeSchools)
    }.toString()

    fun stale(at: Long, now: Long, slow: Boolean = false): Boolean {
        val ttl = if (slow) 6 * 60 * 60_000L else 10 * 60_000L
        return at <= 0 || now - at !in 0 until ttl
    }

    companion object {
        fun decode(raw: String?): HomeSnapshot = runCatching {
            val obj = Json.parseToJsonElement(raw.orEmpty()).jsonObject
            fun at(name: String) = obj[name]?.jsonPrimitive?.longOrNull ?: 0L
            HomeSnapshot(
                at("academic"),
                at("notices"),
                at("card"),
                at("dorm"),
                at("aircon"),
                obj["noticeSchools"]?.jsonPrimitive?.contentOrNull.orEmpty(),
            )
        }.getOrDefault(HomeSnapshot())
    }
}

internal enum class HomeSyncStage {
    LOGGING_IN, ACADEMIC, NOTICES, SERVICES;

    fun message(loggedIn: Boolean, studentName: String = ""): String {
        val prefix = if (loggedIn) "已登录 · " else ""
        return when (this) {
            LOGGING_IN -> "正在验证校园账号登录…"
            ACADEMIC -> {
                val account = if (loggedIn && studentName.isNotBlank()) "已登录（$studentName） · " else prefix
                account + "正在同步课表与考试…"
            }
            NOTICES -> prefix + "正在同步校园通知…"
            SERVICES -> prefix + "正在同步校园卡与充电桩…"
        }
    }
}

internal fun HomeSyncStage?.bannerFor(study: StudyUiState): String = when {
    this == null -> ""
    this != HomeSyncStage.ACADEMIC -> message(study.schoolSessionVerified, study.courses.studentName)
    !study.eamsBusy || study.eamsCourseError != null -> ""
    study.eamsCourseBusy -> message(study.schoolSessionVerified, study.courses.studentName)
    study.eamsExamBusy -> if (study.schoolSessionVerified) "已登录 · 正在同步考试安排…" else "正在同步考试安排…"
    else -> ""
}

internal class HomeRefresh(private val app: Campus) {
    private val run = RefreshQueue()
    private val _stage = MutableStateFlow<HomeSyncStage?>(null)
    val stage = _stage.asStateFlow()
    private val restored = AtomicBoolean(false)
    private val dormPrewarmed = AtomicBoolean(false)

    suspend fun clearCache() = run.run("clear") {
        withContext(Dispatchers.IO) { app.db.remove(KEY) }
    }

    suspend fun clearBusinessCaches() = run.run("clear-business") {
        withContext(Dispatchers.IO) {
            app.notices.clearAllCache()
            app.study.clearTransientCache()
            app.card.clearCache()
            app.dormPower.clearReadingCache()
            app.aircon.clearReadingCache()
            app.db.remove(KEY)
            clearUpdateCacheFiles(java.io.File(app.cacheDir, "updates"))
        }
        // 原仓 clearWebCache 同时清 WebView 磁盘缓存（保留 Cookie 与登录凭据）。
        runCatching { cn.edu.haust.campusassistant.core.network.CampusWebSession.clearWebCache(app) }
    }


    suspend fun restore() = run.run("restore") { restoreSources() }

    private suspend fun restoreSources() {
        if (restored.get()) return
        app.study.loadCache()
        coroutineScope {
            launch { app.notices.loadCached() }
            launch { app.card.loadCached() }
            launch { app.dormPower.restore() }
            launch { app.aircon.restore() }
            launch { app.chargeStore.restoreSnapshot() }
        }
        restored.set(true)
    }

    suspend fun refresh(
        settings: UserPreferences,
        force: Boolean,
        fromOnline: Boolean = false,
        dashboardVisible: Boolean = false,
        afterSchoolLogin: Boolean = false,
    ) {
        run.run(if (afterSchoolLogin) "after-school-login" else if (force) "manual" else "automatic") {
            try {
                withContext(Dispatchers.IO) { refreshSources(settings, force, fromOnline, dashboardVisible, afterSchoolLogin) }
            } finally {
                if (force) _stage.value = null
            }
        }
    }

    private suspend fun refreshSources(
        settings: UserPreferences,
        force: Boolean,
        fromOnline: Boolean,
        dashboardVisible: Boolean,
        afterSchoolLogin: Boolean,
    ) {
        restoreSources()
        val state = HomeSnapshot.decode(app.db.load(KEY))
        val now = System.currentTimeMillis()
        val selected = settings.subscribedColleges.sorted().joinToString(",")
        val school = afterSchoolLogin || app.campusCookies.hasCookieForHost("haust.edu.cn") ||
            app.campusLogin.load(CampusAccount.SCHOOL) != null
        val manualRefresh = force && !afterSchoolLogin
        if (manualRefresh) {
            app.campusLogin.clearCooldown(CampusAccount.SCHOOL)
            app.campusLogin.clearCooldown(CampusAccount.CHAOXING)
            app.casTokenAuth.clearFailCooldown()
        }
        coroutineScope {
            val needAcademic = school && (force || state.stale(state.academicAt, now, slow = true))
            val needNotices = force || state.stale(state.noticeAt, now) || selected != state.noticeSchools
            val academic = if (needAcademic) async { app.study.refreshEams(bypassCooldown = manualRefresh) } else null
            val portal = if (afterSchoolLogin) async { warmUpSchoolPortal(app) } else null
            val notices = if (needNotices) async {
                portal?.await()
                app.notices.refreshAll(settings.subscribedColleges)
            } else null
            val services = async {
                if (force) launch { app.charge.refresh() }
                if (school && (force || state.stale(state.cardAt, now))) launch {
                    portal?.await()
                    app.card.refresh()
                }
                if (force || fromOnline || state.stale(state.dormAt, now)) launch { app.dormPower.refresh() }
                if (school && (force || fromOnline || state.stale(state.airconAt, now))) launch { app.aircon.refresh() }
                val dash = app.study.state.value.chaoxing
                val needsDashboard = dashboardVisible || dash.error != null ||
                    dash.recovery?.state == "retryable" || (fromOnline && dash.authRequired)
                if (!settings.demoMode && !afterSchoolLogin && (force || needsDashboard)) {
                    launch { app.study.refreshChaoxingIfStale(force = force || fromOnline) }
                }
            }
            if (force) {
                if (academic?.isCompleted == false) _stage.value = HomeSyncStage.ACADEMIC
                academic?.await()
                if (notices?.isCompleted == false) _stage.value = HomeSyncStage.NOTICES
                notices?.await()
                if (!services.isCompleted) _stage.value = HomeSyncStage.SERVICES
                services.await()
            }
        }
        if (!settings.demoMode && school && app.dormPower.state.value.room == null &&
            dormPrewarmed.compareAndSet(false, true)
        ) {
            app.appScope.launch {
                delay(1500L)
                app.dormPower.prewarmAreas()
            }
        }
        val study = app.study.state.value
        val notices = app.notices.state.value
        val card = app.card.state.value.info
        val dorm = app.dormPower.state.value.reading
        val aircon = app.aircon.state.value.reading
        app.db.save(KEY, HomeSnapshot(
            academicAt = minOf(study.courses.fetchedAt, study.exams.fetchedAt).coerceAtLeast(state.academicAt),
            noticeAt = maxOf(notices.lastSyncedAt, state.noticeAt),
            cardAt = card?.fetchedAt ?: 0L,
            dormAt = dorm?.syncedAt ?: 0L,
            airconAt = aircon?.syncedAt ?: 0L,
            noticeSchools = if (notices.lastSyncedAt > state.noticeAt) selected else state.noticeSchools,
        ).encode())
    }
    private companion object { const val KEY = "school:home_refresh" }
}
/** 清除更新下载残留文件（只删文件，保留目录），与 SchoolBrowserPlugin.clearWebCache 对齐。 */
internal fun clearUpdateCacheFiles(dir: java.io.File): Int {
    var removed = 0
    dir.listFiles()?.forEach { f ->
        if (f.isFile && runCatching { f.delete() }.getOrDefault(false)) removed++
    }
    return removed
}
