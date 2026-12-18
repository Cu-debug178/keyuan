package cn.edu.haust.campusassistant.feature.study

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import cn.edu.haust.campusassistant.core.network.RefreshQueue
import cn.edu.haust.campusassistant.core.network.CampusWebSession
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import cn.edu.haust.campusassistant.core.database.Snapshots
import cn.edu.haust.campusassistant.core.datastore.AppPrefs
import cn.edu.haust.campusassistant.core.datastore.CampusAccount
import cn.edu.haust.campusassistant.core.datastore.ChaoxingDownloadRecord
import cn.edu.haust.campusassistant.core.datastore.Vault
import cn.edu.haust.campusassistant.core.datastore.normalizeChaoxingDownloadHistory
import cn.edu.haust.campusassistant.core.network.CampusAuthDiag
import cn.edu.haust.campusassistant.core.network.CampusHttpClient
import cn.edu.haust.campusassistant.core.network.CampusHttpResponse
import cn.edu.haust.campusassistant.core.network.CampusPageHtml
import cn.edu.haust.campusassistant.core.network.EamsNavigation
import cn.edu.haust.campusassistant.core.network.SchoolHomeInfo
import cn.edu.haust.campusassistant.core.network.SchoolVerifyFailure
import cn.edu.haust.campusassistant.core.network.SchoolVerifyResult
import java.net.URLEncoder
import java.time.LocalDate
import java.time.ZoneId
import java.util.concurrent.atomic.AtomicInteger
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull

data class StudyUiState(
    val courses: CourseTableData = CourseTableData(),
    val exams: ExamTableData = ExamTableData(),
    val chaoxing: ChaoxingDashboardData = ChaoxingDashboardData(),
    /** D2：课堂活动（activelist）抓取结果；null = 尚未加载。 */
    val chaoxingActivities: ChaoxingActivitiesResult? = null,
    /** D2：课堂活动是否正在抓取。 */
    val chaoxingActivitiesBusy: Boolean = false,
    /** D2：任务点进度（study-data）抓取结果；null = 尚未加载。 */
    val chaoxingProgress: ChaoxingProgressResult? = null,
    /** D2：任务点进度是否正在抓取。 */
    val chaoxingProgressBusy: Boolean = false,
    /** 资料视图「无课程时补拉课程列表」的结果（`Dashboard.tsx:551-565`）。 */
    val chaoxingExtraCourses: List<ChaoxingCourse> = emptyList(),
    /** 资料视图补拉课程列表是否进行中。 */
    val chaoxingCoursesLoading: Boolean = false,
    /** 下载历史（`AppPrefs.chaoxingDownloadHistory` 的镜像，便于非 Compose 单测/推送读取）。 */
    val chaoxingDownloadHistory: List<ChaoxingDownloadRecord> = emptyList(),
    val classroomMeta: ClassroomMeta? = null,
    val classroomDay: ClassroomDayResult? = null,
    val eamsBusy: Boolean = false,
    val eamsCourseBusy: Boolean = false,
    val eamsExamBusy: Boolean = false,
    val eamsCourseError: String? = null,
    val eamsError: String? = null,
    val eamsAuthRequired: Boolean = false,
    val schoolSessionVerified: Boolean = false,
    val chaoxingBusy: Boolean = false,
    val chaoxingError: String? = null,
    val chaoxingAuthRequired: Boolean = false,
    val classroomBusy: Boolean = false,
    val classroomError: String? = null,
    val classroomAuthRequired: Boolean = false,
)

internal fun StudyUiState.withCourseRefreshResult(table: CourseTableData?, error: String?): StudyUiState =
    copy(
        courses = table ?: courses,
        eamsCourseBusy = false,
        eamsCourseError = if (table == null && !courses.hasTable) error?.substringBefore("，已保留上次缓存") else error,
        schoolSessionVerified = schoolSessionVerified || table != null,
        eamsAuthRequired = eamsAuthRequired && table == null,
    )

/**
 * 学习模块仓库：
 * - 全部教务/空闲教室/学习通请求直连学校与学习通官方域名（经由 [CampusHttpClient] 物理隔离，绝不触碰 `charge.qianze.top`）；
 * - 解析后的结构化 JSON 快照落盘至 Room [Snapshots]，冷启动与离线状态均可秒开。
 */
class StudyRepository(
    private val http: CampusHttpClient,
    private val snapshots: Snapshots,
    private val vault: Vault,
    private val prefs: AppPrefs,
    private val loadEamsInBrowser: (suspend (String, String, Boolean, (String) -> Boolean) -> CampusPageHtml?)? = null,
    private val readSchoolHome: (suspend () -> SchoolHomeInfo?)? = null,
    private val verifySchoolSession: (suspend () -> SchoolVerifyResult)? = null,
    private val renewClassroomToken: (suspend () -> String?)? = null,
    /** 学习通 HTTP 未识别/为空时，由隐藏官方 WebView 加载渲染后页面的回退（原仓 fetchPage）。 */
    private val loadChaoxingPage: (suspend (String, Long) -> CampusPageHtml?)? = null,
    /** 分区鉴权失败时执行一次无感续登（原仓 silentReloginChaoxing）。 */
    private val silentRelogin: (suspend () -> cn.edu.haust.campusassistant.core.network.CampusRelogin)? = null,
) {
    val loginMemory by lazy { cn.edu.haust.campusassistant.core.datastore.CampusLoginMemory(vault) }
    private val refreshes = RefreshQueue()

    /** 写入最近一次无感续登失败/等待原因（原仓 lastChaoxingRecovery）。 */
    private fun setChaoxingRecovery(state: String, message: String, retryAt: Long? = null) {
        _state.update {
            it.copy(chaoxing = it.chaoxing.copy(recovery = ChaoxingRecoveryInfo(state, message, retryAt)))
        }
    }

    /** 旧入口 refreshChaoxing 等直接调用；返回一次恢复是否成功，并把原因映射到 recovery 文案。 */
    private suspend fun trySilentRelogin(bypassCooldown: Boolean = false): Boolean {
        if (isExamSafeMode()) {
            setChaoxingRecovery("manual_required", "考试安全模式已开启，已暂停学习通无感续登")
            return false
        }
        silentReloginBlock()?.let { block ->
            recordSilentReloginBlocked(block)
            return false
        }
        if (loginMemory.load(CampusAccount.CHAOXING) == null) {
            setChaoxingRecovery("no_credential", "当前为免密登录，会话已过期（勾选保存密码可开启自动续登）")
            return false
        }
        if (!bypassCooldown && !loginMemory.canRecover(CampusAccount.CHAOXING)) {
            val retryAt = loginMemory.recoveryRetryAt(CampusAccount.CHAOXING)
            setChaoxingRecovery("retryable", "学习通续登冷却中，当前显示上次缓存", retryAt)
            return false
        }
        val action = silentRelogin ?: return false
        val result = try {
            action()
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            cn.edu.haust.campusassistant.core.network.CampusRelogin.UNAVAILABLE
        }
        return when (result) {
            cn.edu.haust.campusassistant.core.network.CampusRelogin.SUCCESS -> {
                _state.update { it.copy(chaoxing = it.chaoxing.copy(recovery = null)) }
                true
            }
            cn.edu.haust.campusassistant.core.network.CampusRelogin.CHALLENGE -> {
                setChaoxingRecovery("risk_required", "学习通触发安全验证，请手动完成校验")
                false
            }
            cn.edu.haust.campusassistant.core.network.CampusRelogin.CREDENTIALS_REJECTED -> {
                setChaoxingRecovery("manual_required", "学习通账号凭据失效或被锁定，请重新登录")
                false
            }
            cn.edu.haust.campusassistant.core.network.CampusRelogin.UNAVAILABLE -> {
                val retryAt = loginMemory.recoveryRetryAt(CampusAccount.CHAOXING)
                    ?: (System.currentTimeMillis() + cn.edu.haust.campusassistant.core.datastore.CampusLoginMemory.AUTO_LOGIN_COOLDOWN_MS)
                setChaoxingRecovery("retryable", "学习通网络波动，当前显示上次缓存", retryAt)
                false
            }
        }
    }

    /** 通过隐藏 WebView 加载渲染后的学习通页面；不可用时返回 null。 */
    private suspend fun loadChaoxingFallback(url: String, timeoutMs: Long = 8_000L): CampusPageHtml? {
        val loader = loadChaoxingPage ?: return null
        return try {
            loader(url, timeoutMs)
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            null
        }
    }
    private var sessionRestored = false
    private val _state = MutableStateFlow(StudyUiState())
    val state: StateFlow<StudyUiState> = _state.asStateFlow()

    /** 教室查询代次：切楼栋/日期后旧请求晚到时不覆盖新结果（C6，对齐 `Classrooms.tsx:149/167` 的 reqIdRef）。 */
    private val classroomReqSeq = java.util.concurrent.atomic.AtomicLong()
    private val classroomCacheLock = Any()

    /** 切换楼栋/日期前先清空当天列表，避免闪上一栋的教室（C6）。 */
    fun clearClassroomDay() {
        classroomReqSeq.incrementAndGet()
        _state.update { it.copy(classroomDay = null, classroomBusy = false, classroomError = null) }
    }

    suspend fun loadCache() = refreshes.run("restore") {
        restoreCacheOnce()
    }

    private suspend fun restoreCacheOnce() = withContext(Dispatchers.IO) {
        if (!sessionRestored) {
            http.cookieJar.restoreJson(vault.read(Vault.KEY_CAMPUS_COOKIES))
            sessionRestored = true
        }
        val courses = snapshots.load(KEY_COURSES)?.let(::decodeCourses) ?: CourseTableData()
        val exams = snapshots.load(KEY_EXAMS)?.let(::decodeExams) ?: ExamTableData()
        val cx = snapshots.load(KEY_CHAOXING)?.let(::decodeChaoxing) ?: ChaoxingDashboardData()
        val meta = snapshots.load(KEY_CLASSROOM_META)?.let(::decodeClassroomMeta)
        val downloadHistory = prefs.preferences.first().chaoxingDownloadHistory
        _state.update {
            it.copy(
                courses = courses,
                exams = exams,
                chaoxing = cx,
                classroomMeta = meta,
                chaoxingDownloadHistory = downloadHistory,
            )
        }
    }

    suspend fun saveClassroomToken(token: String) = withContext(Dispatchers.IO) {
        if (token.isNotBlank()) {
            vault.write(Vault.KEY_CLASSROOM_TOKEN, buildJsonObject {
                put("token", token.trim())
                put("at", System.currentTimeMillis())
            }.toString())
        }
    }

    private suspend fun classroomToken(): String {
        val raw = vault.read(Vault.KEY_CLASSROOM_TOKEN)
        val token = raw?.let { runCatching { Json.parseToJsonElement(it).jsonObject }.getOrNull() }
        val savedAt = token?.get("at")?.jsonPrimitive?.contentOrNull?.toLongOrNull() ?: 0L
        val cached = token?.get("token")?.jsonPrimitive?.contentOrNull.orEmpty()
        if (fresh(savedAt, CLASSROOM_TOKEN_MS) && cached.isNotBlank()) return cached
        if (raw != null) vault.write(Vault.KEY_CLASSROOM_TOKEN, null)
        val renewed = renewClassroomToken?.invoke()?.takeIf { it.isNotBlank() && it.none(Char::isWhitespace) }.orEmpty()
        if (renewed.isNotEmpty()) saveClassroomToken(renewed)
        return renewed
    }

    private fun fresh(savedAt: Long, ttl: Long) = savedAt > 0 && System.currentTimeMillis() - savedAt in 0 until ttl

    suspend fun refreshEams(bypassCooldown: Boolean = false, courseOnly: Boolean = false) {
        val finished = withTimeoutOrNull(68_000L) {
            refreshes.run(if (courseOnly) "eams-course-retry" else "eams") {
                if (bypassCooldown) loginMemory.clearCooldown(CampusAccount.SCHOOL)
                loadEams(courseOnly)
            }
            true
        }
        if (finished != true) {
            val message = "教务同步超时，已保留上次缓存"
            _state.update {
                it.copy(
                    eamsError = message,
                    eamsCourseError = if (it.courses.hasTable) it.eamsCourseError else message,
                )
            }
        }
    }

    fun markSchoolSessionVerified() {
        _state.update { it.copy(schoolSessionVerified = true, eamsAuthRequired = false) }
    }

    private suspend fun probeSchoolSession(): SchoolVerifyResult? = tryEams {
        verifySchoolSession?.invoke() ?: readSchoolHome?.invoke()?.let { info ->
            SchoolVerifyResult(verified = true, info = info)
        }
    }

    private suspend fun loadEams(courseOnly: Boolean) = withContext(Dispatchers.IO) {
        _state.update { it.copy(eamsBusy = true, eamsCourseBusy = true, eamsCourseError = null, eamsError = null) }
        try {
            val previous = _state.value
            val courseRequest = requestEamsSection(isCourse = true)
            val coursePage = courseRequest.response
            val courseAuth = if (
                coursePage?.let { needsEamsRecovery(it) || EamsParser.parseCourseTableHtml(it.body).loginRequired } == true
            ) classifyEamsRedirect(coursePage, courseRequest.session) else courseRequest.session?.let(::classifyEamsAuthOutcome)
            val parsedCourse = coursePage?.takeIf(::usableEamsTable)?.body?.let(EamsParser::parseCourseTableHtml)
                ?.takeUnless { it.loginRequired }
            val now = System.currentTimeMillis()
            val verifyResult = if (parsedCourse?.recognized == true) {
                courseRequest.session?.takeIf { it.verified }
                    ?: withTimeoutOrNull(5_000L) { probeSchoolSession()?.takeIf { it.verified } }
            } else null
            val verifyIdentity = verifyResult?.info
            var courseData = previous.courses
            var receivedTeachingWeek = false
            if (parsedCourse?.recognized == true) {
                val week = verifyIdentity?.currentWeek?.takeIf { it in 1..30 }
                    ?: parsedCourse.currentWeek.takeIf { it in 1..30 }
                    ?: courseRequest.entryWeek.takeIf { it in 1..30 }
                    ?: 0
                val termChanged = parsedCourse.term.isNotBlank() &&
                    previous.courses.term.isNotBlank() &&
                    parsedCourse.term != previous.courses.term
                val effectiveWeek = when {
                    week in 1..30 -> week
                    termChanged -> 0
                    else -> previous.courses.currentWeek
                }
                courseData = CourseTableData(
                    term = parsedCourse.term.ifBlank { previous.courses.term },
                    courses = parsedCourse.courses,
                    labs = parsedCourse.labs,
                    practice = parsedCourse.practice,
                    currentWeek = effectiveWeek,
                    fetchedAt = now,
                    studentName = verifyIdentity?.studentName.orEmpty().ifBlank { previous.courses.studentName },
                )
                if (week in 1..30) {
                    // adapters.ts:217-227 anchorFromSession：周一取 status.checkedAt 验活时刻所在周，
                    // 不能用当前系统日（跨周加载缓存会把旧周次错绑到新周一）。
                    val observedAt = verifyResult?.checkedAt?.takeIf { verifyIdentity?.currentWeek == week } ?: now
                    syncWeekAnchor(week, observedAt)
                } else if (termChanged) {
                    prefs.setWeekAnchor(0, "")
                }
                receivedTeachingWeek = week > 0
                snapshots.save(KEY_COURSES, encodeCourses(courseData))
            }

            val hasFreshCourse = parsedCourse?.recognized == true
            val needsCalendarWeek = courseData.hasTable && !receivedTeachingWeek && !hasTeachingWeekAnchor()
            _state.update {
                if (hasFreshCourse) it.withCourseRefreshResult(courseData, null)
                else it.withCourseRefreshResult(null, courseAuth?.second ?: "未能读取教务课表，请重新读取")
            }
            CampusAuthDiag.record(
                stage = "eams_course_completed",
                outcome = if (hasFreshCourse) "ok" else "fail",
                reason = if (hasFreshCourse) "" else courseRequest.session?.failure?.name.orEmpty(),
            )

            if (courseOnly) {
                _state.update {
                    val needsAuth = courseAuth?.first == true && !hasFreshCourse
                    it.copy(
                        eamsAuthRequired = needsAuth || it.eamsAuthRequired,
                        schoolSessionVerified = !needsAuth && it.schoolSessionVerified,
                        eamsError = it.eamsCourseError,
                    )
                }
                if (needsCalendarWeek) syncWeekFromClassroomCalendar()
                return@withContext
            }

            delay(350L)
            _state.update { it.copy(eamsExamBusy = true) }
            val examRequest = requestEamsSection(
                isCourse = false,
                verifiedSession = (courseRequest.session ?: verifyResult)?.takeIf { it.verified },
            )
            val examPage = examRequest.response
            val parsedExams = examPage?.takeIf(::usableEamsTable)?.body?.let(EamsParser::parseExamTableHtml)
                ?.takeUnless { it.loginRequired }
            val examLoginPage = examPage?.let {
                needsEamsRecovery(it) || EamsParser.parseExamTableHtml(it.body).loginRequired
            } == true
            val examAuth = if (examLoginPage) classifyEamsRedirect(examPage, examRequest.session)
                else examRequest.session?.let(::classifyEamsAuthOutcome)
            val examData = if (parsedExams?.recognized == true) {
                ExamTableData(parsedExams.term.ifBlank { courseData.term }, parsedExams.exams, now)
                    .also { snapshots.save(KEY_EXAMS, encodeExams(it)) }
            } else previous.exams

            val hasFreshExam = parsedExams?.recognized == true
            _state.update {
                val needsAuth = needsEamsLogin(
                    hasFreshCourse || hasFreshExam, courseAuth?.first, examAuth?.first, it.eamsAuthRequired,
                )
                it.copy(
                    exams = examData,
                    eamsExamBusy = false,
                    eamsError = when {
                        needsAuth -> "教务登录已失效，请重新登录"
                        !hasFreshCourse && !hasFreshExam -> courseAuth?.second ?: examAuth?.second
                            ?: "未能识别教务课表，已保留上次缓存"
                        !hasFreshCourse -> "未能识别教务课表，已保留上次缓存"
                        !hasFreshExam -> "考试安排暂未更新，已保留上次缓存"
                        else -> null
                    },
                    eamsAuthRequired = needsAuth,
                    schoolSessionVerified = !needsAuth && (it.schoolSessionVerified ||
                        verifyResult?.verified == true || courseRequest.session?.verified == true ||
                        examRequest.session?.verified == true ||
                        hasFreshCourse && EamsNavigation.isEamsPage(coursePage?.finalUrl.orEmpty()) ||
                        hasFreshExam && EamsNavigation.isEamsPage(examPage?.finalUrl.orEmpty())),
                )
            }
            CampusAuthDiag.record(
                stage = "eams_exam_completed",
                outcome = if (hasFreshExam) "ok" else "fail",
                reason = "count=${examData.exams.size}",
            )
            if (needsCalendarWeek) syncWeekFromClassroomCalendar()
        } finally {
            _state.update { it.copy(eamsBusy = false, eamsCourseBusy = false, eamsExamBusy = false) }
        }
    }

    suspend fun updateSchoolIdentity(info: SchoolHomeInfo) = withContext(Dispatchers.IO) {
        vault.write(Vault.KEY_EAMS_META, null)
        syncWeekAnchor(info.currentWeek)
        _state.update { state ->
            state.copy(eamsAuthRequired = false, schoolSessionVerified = true, eamsCourseError = null, eamsError = null, courses = state.courses.copy(
                currentWeek = info.currentWeek.takeIf { it > 0 } ?: state.courses.currentWeek,
                studentName = info.studentName.ifBlank { state.courses.studentName },
            ))
        }
    }

    private suspend fun syncWeekAnchor(week: Int, checkedAtMs: Long = System.currentTimeMillis()) {
        if (week in 1..30) {
            // adapters.ts:217-227 anchorFromSession：周一必须取验活时刻 checkedAt 所在周的周一，
            // 绝不能用当前系统日期（跨周加载旧缓存会把旧周次错绑到新周一）。
            val checkedDate = java.time.Instant.ofEpochMilli(checkedAtMs)
                .atZone(java.time.ZoneId.of("Asia/Shanghai")).toLocalDate()
            prefs.setWeekAnchor(
                week,
                checkedDate.with(java.time.temporal.TemporalAdjusters.previousOrSame(java.time.DayOfWeek.MONDAY)).toString(),
            )
        }
    }

    private suspend fun hasTeachingWeekAnchor(): Boolean {
        val p = prefs.preferences.first()
        return BellSchedule.resolveCurrentWeekOrNull(p.weekAnchorWeek, p.weekAnchorMonday) != null
    }

    private suspend fun syncWeekFromClassroomCalendar() {
        val checkedAt = System.currentTimeMillis()
        val today = java.time.Instant.ofEpochMilli(checkedAt).atZone(ZoneId.of("Asia/Shanghai")).toLocalDate()
        val cachedWeeks = _state.value.classroomMeta?.weeks.orEmpty()
        val week = ClassroomParser.teachingWeekOn(cachedWeeks, today) ?: withTimeoutOrNull(12_000L) {
            tryEams {
                val token = classroomToken().takeIf(String::isNotBlank) ?: return@tryEams null
                val headers = mapOf("X-Id-Token" to token, "Accept" to "application/json")
                val origin = "${ClassroomParser.ORIGIN}/api/idleclassroom"
                val campusResult = http.getCancellable("$origin/campus", headers, 4_000L)
                if (campusResult.status !in 200..299) return@tryEams null
                val campuses = (ClassroomParser.unwrapPayload(campusResult.body).data as? JsonArray).orEmpty()
                    .mapNotNull { it.jsonPrimitive.contentOrNull }
                val campus = ClassroomParser.campusFor("", campuses).takeIf(String::isNotBlank)
                    ?: return@tryEams null
                val weeks = fetchClassroomWeeks(campus, headers)
                ClassroomParser.teachingWeekOn(weeks, today)
            }
        }
        CampusAuthDiag.record("eams_teaching_week", outcome = if (week != null) "ok" else "miss")
        if (week == null || hasTeachingWeekAnchor()) return
        syncWeekAnchor(week, checkedAt)
        val updated = _state.value.courses.copy(currentWeek = week)
        snapshots.save(KEY_COURSES, encodeCourses(updated))
        _state.update { it.copy(courses = updated) }
    }

    private suspend fun fetchClassroomWeeks(campus: String, headers: Map<String, String>): List<ClassroomWeek> {
        val endpoint = "${ClassroomParser.ORIGIN}/api/idleclassroom/week/${enc(campus)}"
        val response = http.getCancellable(endpoint, headers, 6_000L)
        if (response.status !in 200..299) return emptyList()
        return ClassroomParser.parseWeeks(ClassroomParser.unwrapPayload(response.body).data)
    }

    private suspend fun requestEamsSection(
        isCourse: Boolean,
        verifiedSession: SchoolVerifyResult? = null,
    ): EamsTableRequest = withTimeoutOrNull(24_000L) {
        requestEamsTableWithSessionRetry(isCourse, verifiedSession)
    } ?: EamsTableRequest(null, SchoolVerifyResult(false, failure = SchoolVerifyFailure.TIMEOUT))

    private fun needsEamsRecovery(response: CampusHttpResponse) =
        eamsLogin(response) || EamsNavigation.isVpnShortcut(response.finalUrl)

    private suspend fun requestEamsTableWithSessionRetry(
        isCourse: Boolean,
        verifiedSession: SchoolVerifyResult?,
    ): EamsTableRequest {
        val entry = if (isCourse) EamsParser.COURSE_PAGE_URL else EamsParser.EXAM_PAGE_URL
        val table = if (isCourse) EamsParser.COURSE_TABLE_URL else EamsParser.EXAM_TABLE_URL
        val section = if (isCourse) "course" else "exam"
        fun parsed(html: String): EamsResponseKind {
            val (recognized, requiresLogin) = if (isCourse) {
                EamsParser.parseCourseTableHtml(html).let { it.recognized to it.loginRequired }
            } else {
                EamsParser.parseExamTableHtml(html).let { it.recognized to it.loginRequired }
            }
            return when {
                requiresLogin -> EamsResponseKind.SESSION_REQUIRED
                recognized -> EamsResponseKind.TABLE
                else -> EamsResponseKind.UNUSABLE
            }
        }
        fun classify(response: CampusHttpResponse?): EamsResponseKind = when {
            response == null -> EamsResponseKind.UNUSABLE
            needsEamsRecovery(response) -> EamsResponseKind.SESSION_REQUIRED
            usableEamsTable(response) -> parsed(response.body)
            else -> EamsResponseKind.UNUSABLE
        }

        var entryWeek = 0
        val readEntryWeek = isCourse && !hasTeachingWeekAnchor()
        return loadEamsWithRecovery(
            http = {
                val response = tryEams {
                    loadEamsHttp(entry, table, isCourse, readEntryWeek) { entryWeek = it }
                }
                val kind = classify(response)
                CampusAuthDiag.record(
                    stage = "eams_${section}_http", url = response?.finalUrl ?: table,
                    httpStatus = response?.status,
                    outcome = if (kind == EamsResponseKind.TABLE) "ok" else "miss",
                    reason = kind.name,
                )
                response
            },
            browser = {
                val page = tryEams {
                    loadEamsInBrowser?.invoke(entry, table, isCourse) { parsed(it) != EamsResponseKind.UNUSABLE }
                }
                val response = page?.let { CampusHttpResponse(200, it.url, it.html) }
                val kind = classify(response)
                if (kind == EamsResponseKind.TABLE && page != null && page.eamsEntryWeek > 0) {
                    entryWeek = page.eamsEntryWeek
                }
                CampusAuthDiag.record(
                    stage = "eams_${section}_browser", url = response?.finalUrl ?: entry,
                    outcome = if (kind == EamsResponseKind.TABLE) "ok" else "miss", reason = kind.name,
                )
                response
            },
            verify = { response ->
                vault.write(Vault.KEY_EAMS_META, null)
                val session = probeSchoolSession()
                CampusAuthDiag.record(
                    stage = "eams_${section}_session", url = response.finalUrl,
                    outcome = if (session?.verified == true) "retry" else "auth_failed",
                    reason = session?.failure?.name.orEmpty(),
                )
                session
            },
            classify = ::classify,
            verifiedSession = verifiedSession,
        ).copy(entryWeek = entryWeek)
    }

    private suspend fun loadEamsHttp(
        entry: String,
        table: String,
        isCourse: Boolean,
        readEntryWeek: Boolean,
        onEntryWeek: (Int) -> Unit,
    ): CampusHttpResponse {
        val saved = vault.read(Vault.KEY_EAMS_META)?.let { raw ->
            runCatching { Json.parseToJsonElement(raw).jsonObject }.getOrNull()
        }
        val cookie = http.cookieJar.cookieHeaderFor(entry)
        if (cookie.isBlank()) return CampusHttpResponse(401, entry, "")
        var ids = saved?.get("ids")?.jsonPrimitive?.contentOrNull.orEmpty().filter(Char::isDigit)
        var semester = EamsParser.extractPageInfo("", cookie).semesterId.ifBlank {
            saved?.get("semester")?.jsonPrimitive?.contentOrNull.orEmpty().filter(Char::isDigit)
        }
        val missingTableMetadata = semester.isBlank() || (isCourse && ids.isBlank())
        if (missingTableMetadata || readEntryWeek) {
            val headers = mapOf("Referer" to entry)
            val page = if (missingTableMetadata) http.getCancellable(entry, headers, 8_000L)
                else withTimeoutOrNull(3_000L) { tryEams { http.getCancellable(entry, headers, 3_000L) } }
            if (page != null && usableEamsTable(page)) {
                val info = EamsParser.extractPageInfo(
                    page.body, http.cookieJar.cookieHeaderFor(entry),
                    page.headers.entries.firstOrNull { it.key.equals("Set-Cookie", true) }?.value.orEmpty(),
                )
                if (isCourse && info.currentWeek in 1..30) onEntryWeek(info.currentWeek)
                ids = info.ids.ifBlank { ids }
                semester = info.semesterId.ifBlank { semester }
                vault.write(Vault.KEY_EAMS_META, buildJsonObject { put("ids", ids); put("semester", semester) }.toString())
                delay(500L)
            } else if (missingTableMetadata && page != null) {
                return page
            }
        }
        val query = buildList {
            add("ignoreHead=1")
            if (semester.isNotBlank()) add("semester.id=${enc(semester)}")
            if (isCourse) {
                add("setting.kind=std")
                add("startWeek=")
                if (ids.isNotBlank()) add("ids=${enc(ids)}")
            }
        }.joinToString("&")
        val url = "$table?$query"
        val headers = mapOf("Referer" to entry)
        val response = http.getCancellable(url, headers, 10_000L)
        if (eamsLogin(response) || !response.body.contains("请不要过快点击")) return response
        delay(2_200L)
        return http.getCancellable(url, headers, 10_000L)
    }

    private fun eamsLogin(response: CampusHttpResponse): Boolean =
        EamsParser.requiresSchoolLogin(response.status, response.finalUrl, response.body)

    private suspend fun <T> tryEams(block: suspend () -> T): T? = try {
        block()
    } catch (cancelled: CancellationException) {
        throw cancelled
    } catch (_: Exception) {
        null
    }

    /** 学习通课程列表 15 秒内存缓存（`chaoxing.ts:1037-1061` 的 `createChaoxingCourseLoader`）。 */
    private var coursesCache: List<ChaoxingCourse> = emptyList()
    private var coursesCachedAt: Long = 0L
    private val progressLoader = ChaoxingProgressLoader(
        loadPersisted = { prefs.chaoxingPencEntries() },
        savePersisted = { c, cl, p, t -> prefs.putChaoxingPenc(c, cl, p, t) },
        removePersisted = { c, cl -> prefs.removeChaoxingPenc(c, cl) },
        clearPersisted = { prefs.clearChaoxingPenc() },
    )
    private var activityExcludedCourses = emptySet<String>()
    private var progressExcludedCourses = emptySet<String>()
    private var chaoxingRiskCoolUntil = 0L

    /** 最近一次「考试安全模式」读取值 —— 由 UI 切换时写入，仓库内请求前复读 AppPrefs。 */
    @Volatile
    private var examSafeModeCache: Boolean? = null

    /** 最近一次学习通总览成功同步的时间（60 秒节流用，`App.tsx:1829-1832`）。 */
    @Volatile
    private var chaoxingLastSuccessAt: Long = 0L

    suspend fun setExamSafeMode(enabled: Boolean) = withContext(Dispatchers.IO) {
        prefs.setChaoxingExamSafeMode(enabled)
        examSafeModeCache = enabled
    }

    private suspend fun isExamSafeMode(): Boolean {
        examSafeModeCache?.let { return it }
        val value = prefs.preferences.first().chaoxingExamSafeMode
        examSafeModeCache = value
        return value
    }

    /**
     * D11：进入学习页的自动刷新（60 秒节流）。
     *
     * 对齐参考端 `App.tsx:1829-1832`：距上次成功同步不足 60 秒则跳过；
     * 只有「已登录 && 非缓存兜底 && 无错误」的成功结果才推进时间戳。
     */
    suspend fun refreshChaoxingIfStale(force: Boolean = false) = withContext(Dispatchers.IO) {
        if (isExamSafeMode()) return@withContext
        val now = System.currentTimeMillis()
        if (!force && now - chaoxingLastSuccessAt < CHAOXING_REFRESH_TTL_MS) return@withContext
        refreshChaoxing(bypassCooldown = force)
        val dash = _state.value.chaoxing
        chaoxingLastSuccessAt = if (dash.loggedIn && !dash.stale && dash.error == null) {
            System.currentTimeMillis()
        } else {
            0L
        }
    }

    suspend fun silentReloginBlock(now: Long = System.currentTimeMillis()): ChaoxingRules.ExamReloginBlock? =
        withContext(Dispatchers.IO) {
            val p = prefs.preferences.first()
            examSafeModeCache = p.chaoxingExamSafeMode
            ChaoxingRules.shouldBlockChaoxingSilentRelogin(
                examSafeMode = p.chaoxingExamSafeMode,
                dash = _state.value.chaoxing,
                now = now,
                manualDone = p.manualDoneTodos,
            )
        }

    fun recordSilentReloginBlocked(block: ChaoxingRules.ExamReloginBlock) {
        val msg = when (block) {
            ChaoxingRules.ExamReloginBlock.EXAM_SAFE -> "考试安全模式已开启，已暂停学习通无感续登"
            ChaoxingRules.ExamReloginBlock.ACTIVE_EXAM -> "检测到进行中考试，已自动暂停学习通无感续登以防多端异常"
        }
        _state.update {
            it.copy(
                chaoxing = it.chaoxing.copy(
                    recovery = ChaoxingRecoveryInfo(state = "manual_required", message = msg),
                ),
            )
        }
    }

    /** 切回前台 / 联网恢复时的静默刷新（`App.tsx:1414-1457`：前台 300ms、联网 1200ms 防抖）。 */
    suspend fun refreshChaoxingOnResume(fromOnline: Boolean) = withContext(Dispatchers.IO) {
        delay(if (fromOnline) 1200L else 300L)
        silentReloginBlock()?.let {
            recordSilentReloginBlocked(it)
            return@withContext
        }
        refreshChaoxingIfStale(force = fromOnline)
    }

    /**
     * 学习通待办总览同步（D2 + D12）。
     *
     * 并发拉取的三路：作业列表（`WORK_URL`）、手机版考试列表（`EXAM_URL`）、
     * 表格版考试列表（`EXAM_TABLE_URL`）—— 后两者用 [ChaoxingParser.mergeExams] 合并去重，
     * 只在表格页出现的考试不会再被漏掉。
     * - 仅单路失败：按 `network`/`parse` 分类，并用上次缓存补回失败分区（`mergeDashboardCache`）；
     * - 双路均失败（P0-4 修复）：严禁写空缓存覆盖磁盘，保留原缓存并标 `stale=true` + `recovery`。
     */
    suspend fun refreshChaoxing(bypassCooldown: Boolean = false) {
        if (bypassCooldown) {
            loginMemory.clearCooldown(cn.edu.haust.campusassistant.core.datastore.CampusAccount.CHAOXING)
        }
        refreshes.run("chaoxing") {
            loadChaoxingDashboard()
        }
    }

    private suspend fun loadChaoxingDashboard(retriedAfterRelogin: Boolean = false): Unit = withContext(Dispatchers.IO) {
        _state.update { it.copy(chaoxingBusy = true, chaoxingError = null) }
        if (isExamSafeMode()) {
            _state.update { it.copy(chaoxingBusy = false) }
            return@withContext
        }
        try {
            val (workOutcome, examOutcome, tableOutcome) = coroutineScope {
                val work = async { runCatching { http.get(ChaoxingParser.WORK_URL) } }
                val exam = async { runCatching { http.get(ChaoxingParser.EXAM_URL) } }
                val table = async { runCatching { http.get(ChaoxingParser.EXAM_TABLE_URL) } }
                Triple(work.await(), exam.await(), table.await())
            }

            val cached = _state.value.chaoxing
            val manualDone = prefs.preferences.first().manualDoneTodos
            val hasCache = cached.fetchedAt > 0L || cached.works.isNotEmpty() || cached.exams.isNotEmpty() || cached.courses.isNotEmpty()

            val workResp = workOutcome.getOrNull()
            val examResp0 = examOutcome.getOrNull()
            val tableResp0 = tableOutcome.getOrNull()
            // 原仓 getChaoxingText 的统一分类：403/429 属风控冷却；401/3xx 属登录过期。
            // 这里先于页面识别抛出，避免把受限页/登录页误当成"页面结构未识别"。
            for (response in listOfNotNull(workResp, examResp0, tableResp0)) {
                if (response.status == 403 || response.status == 429) {
                    chaoxingRiskCoolUntil = System.currentTimeMillis() + 5 * 60_000L
                    throw ChaoxingRiskException(response.status)
                }
            }
            var workPage = workResp?.let { ChaoxingParser.parseWorkListHtml(it.body, it.finalUrl) }
            val workLogin = workPage?.loginRequired == true || (workResp != null && ChaoxingParser.isLoginUrl(workResp.finalUrl))
            if (workLogin) {
                if (!retriedAfterRelogin && trySilentRelogin()) {
                    loadChaoxingDashboard(retriedAfterRelogin = true)
                    return@withContext
                }
                val recoveryMsg = if (ChaoxingRules.hasActiveChaoxingExam(cached, manualDone = manualDone)) {
                    "检测到进行中考试，已自动暂停学习通无感续登以防多端异常"
                } else {
                    "学习通登录已过期，请重新登录"
                }
                _state.update {
                    it.copy(
                        chaoxingBusy = false,
                        chaoxingAuthRequired = true,
                        chaoxing = cached.copy(
                            authRequired = true,
                            loggedIn = false,
                            stale = hasCache,
                            recovery = ChaoxingRecoveryInfo(state = "manual_required", message = recoveryMsg),
                        ),
                        chaoxingError = "学习通登录已过期，请重新登录",
                    )
                }
                return@withContext
            }

            val examResp = examOutcome.getOrNull()
            val tableResp = tableOutcome.getOrNull()
            var primaryExams = examResp?.let { ChaoxingParser.parseExamListHtml(it.body, it.finalUrl) }
            var secondaryExams = tableResp?.let { ChaoxingParser.parseExamTableHtml(it.body, it.finalUrl) }
            val examLogin = primaryExams?.loginRequired == true || ChaoxingParser.isLoginUrl(examResp?.finalUrl.orEmpty())
            val tableLogin = secondaryExams?.loginRequired == true || ChaoxingParser.isLoginUrl(tableResp?.finalUrl.orEmpty())
            if (examLogin && tableLogin) {
                if (!retriedAfterRelogin && trySilentRelogin()) {
                    loadChaoxingDashboard(retriedAfterRelogin = true)
                    return@withContext
                }
                val recoveryMsg = if (ChaoxingRules.hasActiveChaoxingExam(cached, manualDone = manualDone)) {
                    "检测到进行中考试，已自动暂停学习通无感续登以防多端异常"
                } else {
                    "学习通登录已过期，请重新登录"
                }
                _state.update {
                    it.copy(
                        chaoxingBusy = false,
                        chaoxingAuthRequired = true,
                        chaoxing = cached.copy(
                            authRequired = true,
                            loggedIn = false,
                            stale = hasCache,
                            recovery = ChaoxingRecoveryInfo(state = "manual_required", message = recoveryMsg),
                        ),
                        chaoxingError = "学习通登录已过期，请重新登录",
                    )
                }
                return@withContext
            }

            var workHttpOk = workResp != null && workResp.status in 200..299
            var examPrimaryOk = examResp != null && examResp.status in 200..299
            var examTableOk = tableResp != null && tableResp.status in 200..299
            var workRecognized = workPage?.recognized == true
            var workOk = workHttpOk && workRecognized
            var primaryRecognized = primaryExams?.recognized == true
            var secondaryRecognized = secondaryExams?.recognized == true
            var examsOk = (examPrimaryOk && primaryRecognized) || (examTableOk && secondaryRecognized)
            var examAnyUnrecognized = (examPrimaryOk && !primaryRecognized) || (examTableOk && !secondaryRecognized)

            // 原仓 readDashboardPage：HTTP 未识别或只有空占位时，在隐藏 WebView 渲染后重读。
            // 看板首屏仅在仍未识别时逐个兜底，不改变成功路径请求数。
            if (!workOk && loadChaoxingPage != null) {
                val page = loadChaoxingFallback(ChaoxingParser.WORK_URL, 8_000L)
                if (page != null) {
                    if (ChaoxingParser.isLoginUrl(page.url)) {
                        if (!retriedAfterRelogin && trySilentRelogin()) {
                            loadChaoxingDashboard(retriedAfterRelogin = true)
                            return@withContext
                        }
                    } else {
                        val parsed = runCatching { ChaoxingParser.parseWorkListHtml(page.html, page.url) }.getOrNull()
                        if (parsed != null && parsed.recognized) {
                            workPage = parsed
                            workHttpOk = true
                            workRecognized = true
                            workOk = true
                        }
                    }
                }
            }
            if (!examsOk && loadChaoxingPage != null) {
                val primPage = loadChaoxingFallback(ChaoxingParser.EXAM_URL, 5_000L)
                if (primPage != null && !ChaoxingParser.isLoginUrl(primPage.url)) {
                    val parsed = runCatching { ChaoxingParser.parseExamListHtml(primPage.html, primPage.url) }.getOrNull()
                    if (parsed != null && parsed.recognized) {
                        primaryExams = parsed
                        examPrimaryOk = true
                        primaryRecognized = true
                    }
                }
                val tablePage = loadChaoxingFallback(ChaoxingParser.EXAM_TABLE_URL, 5_000L)
                if (tablePage != null && !ChaoxingParser.isLoginUrl(tablePage.url)) {
                    val parsed = runCatching { ChaoxingParser.parseExamTableHtml(tablePage.html, tablePage.url) }.getOrNull()
                    if (parsed != null && parsed.recognized) {
                        secondaryExams = parsed
                        examTableOk = true
                        secondaryRecognized = true
                    }
                }
                examsOk = (examPrimaryOk && primaryRecognized) || (examTableOk && secondaryRecognized)
                examAnyUnrecognized = (examPrimaryOk && !primaryRecognized) || (examTableOk && !secondaryRecognized)
            }

            val courses = if (!workOk && !examsOk) {
                cached.courses
            } else {
                runCatching { fetchChaoxingCoursesInternal() }.getOrNull()?.takeIf { it.isNotEmpty() } ?: cached.courses
            }
            val courseNameById = courses.associate { it.courseId to it.fullCourseName.ifBlank { it.courseName } }
            fun enrichCourse(name: String, courseId: String) =
                ChaoxingRules.completeCourseName(name, courseId, courseNameById)

            val works = workPage?.items.orEmpty().map { w -> w.copy(course = enrichCourse(w.course, w.courseId)) }
            val exams = ChaoxingParser.mergeExams(
                primaryExams?.items.orEmpty(),
                secondaryExams?.items.orEmpty(),
            ).map { e -> e.copy(course = enrichCourse(e.course, e.courseId)) }

            val outcome = ChaoxingParser.resolveDashboardOutcome(
                works = works,
                exams = exams,
                courses = courses,
                workOk = workOk,
                workHttpOk = workHttpOk,
                workRecognized = workRecognized,
                examsOk = examsOk,
                examAnyHttpOk = examPrimaryOk || examTableOk,
                examAnyUnrecognized = examAnyUnrecognized,
                cached = cached,
                now = System.currentTimeMillis(),
            )
            if (outcome.shouldPersist) {
                snapshots.save(KEY_CHAOXING, encodeChaoxing(outcome.data))
                if (outcome.data.loggedIn && !outcome.data.stale && outcome.data.error == null) {
                    chaoxingLastSuccessAt = System.currentTimeMillis()
                }
            }
            // 同步刷新活动数据里的课程列表（activelist 请求需要 courseId/clazzId/cpi）
            if (outcome.shouldPersist && courses.isNotEmpty()) {
                _state.update {
                    val act = it.chaoxingActivities
                    val prog = it.chaoxingProgress
                    it.copy(
                        chaoxing = outcome.data,
                        chaoxingActivities = act?.copy(courses = courses) ?: act,
                        chaoxingProgress = prog?.copy(courses = courses) ?: prog,
                        chaoxingExtraCourses = if (it.chaoxingExtraCourses.isEmpty()) courses else it.chaoxingExtraCourses,
                        chaoxingBusy = false,
                        chaoxingAuthRequired = false,
                        chaoxingError = outcome.userErrorMessage,
                    )
                }
            } else {
                _state.update {
                    it.copy(
                        chaoxing = outcome.data,
                        chaoxingBusy = false,
                        chaoxingAuthRequired = false,
                        chaoxingError = outcome.userErrorMessage,
                    )
                }
            }
        } catch (e: Exception) {
            if (e is CancellationException) {
                _state.update { it.copy(chaoxingBusy = false) }
                throw e
            }
            val cached = _state.value.chaoxing
            val hasCache = cached.fetchedAt > 0L || cached.works.isNotEmpty() || cached.exams.isNotEmpty() || cached.courses.isNotEmpty()
            if (e is ChaoxingRiskException) chaoxingRiskCoolUntil = System.currentTimeMillis() + 5 * 60_000L
            val errKind = if (e is ChaoxingParseException) "parse" else "network"
            val recovery = when {
                e is ChaoxingRiskException -> ChaoxingRecoveryInfo(state = "risk_required", message = "学习通请求受限，请稍后再试")
                errKind == "network" -> ChaoxingRecoveryInfo(state = "retryable", message = "学习通网络请求失败，当前显示上次缓存")
                else -> null
            }
            _state.update {
                it.copy(
                    chaoxingBusy = false,
                    chaoxing = if (hasCache) {
                        cached.copy(
                            failedSection = "",
                            cachedSectionAt = 0L,
                            error = errKind,
                            stale = true,
                            recovery = recovery,
                        )
                    } else {
                        ChaoxingDashboardData(error = errKind, recovery = recovery)
                    },
                    chaoxingError = "学习通同步失败：${e.message ?: "请检查网络"}",
                )
            }
        }
    }

    /**
     * D2：课堂活动抓取（`chaoxing.ts:1063-1075` 的 `fetchChaoxingActivitiesFast`）。
     *
     * 先取课程列表（15 秒内存缓存）→ 过滤忽略课程 → 并发（3 路、每批间隔 80ms）
     * 拉每门课的 `activelist`；结果缓存 60 秒（`Dashboard.tsx:65/128-132`）。
     */
    suspend fun refreshChaoxingActivities(force: Boolean = false) {
        if (force) {
            loginMemory.clearCooldown(cn.edu.haust.campusassistant.core.datastore.CampusAccount.CHAOXING)
        }
        val ignored = prefs.preferences.first().ignoredChaoxingCourses
        refreshes.run("activities:$force:$ignored") {
            loadActivities(force)
        }
    }

    private suspend fun loadActivities(force: Boolean, retriedAfterRelogin: Boolean = false): Unit = withContext(Dispatchers.IO) {
        if (isExamSafeMode()) return@withContext
        val cached = _state.value.chaoxingActivities
        val ignored = prefs.preferences.first().ignoredChaoxingCourses
        val excluded = ignored.map(ChaoxingParser::normalizeCourseName).toSet()
        if (!force && cached != null && cached.fetchedAt > 0L &&
            System.currentTimeMillis() - cached.fetchedAt < ACTIVITIES_TTL_MS &&
            excluded.containsAll(activityExcludedCourses)
        ) {
            return@withContext
        }
        _state.update { it.copy(chaoxingActivitiesBusy = true) }
        try {
            val courses = fetchChaoxingCoursesInternal()
            val selected = ChaoxingParser.filterCoursesByIgnoredCourses(courses, ignored)
            val activities = loadChaoxingCourseBatch(selected) { course ->
                val url = ChaoxingParser.activityListUrl(course, mapOf("_" to System.currentTimeMillis().toString()))
                val body = try {
                    val httpBody = getChaoxingText(url, ChaoxingParser.MOBILE_ORIGIN + "/")
                    // JSON 接口若返回登录页/空壳则由隐藏 WebView 取渲染后的 JSON。
                    if (httpBody.trim().startsWith("{") || httpBody.trim().startsWith("[")) httpBody
                    else loadChaoxingFallback(url)?.html?.takeIf { it.isNotBlank() } ?: httpBody
                } catch (auth: ChaoxingAuthException) {
                    val page = loadChaoxingFallback(url)
                    if (page == null || page.url.toHttpUrlOrNull()?.host == "passport2.chaoxing.com") throw auth
                    page.html
                }
                ChaoxingParser.parseActivityListJson(body, course)
            }.flatten()
            val result = ChaoxingActivitiesResult(
                loggedIn = true,
                courses = courses,
                activities = activities,
                fetchedAt = System.currentTimeMillis(),
            )
            activityExcludedCourses = excluded
            _state.update { it.copy(chaoxingActivities = result, chaoxingActivitiesBusy = false) }
        } catch (_: ChaoxingAuthException) {
            if (!retriedAfterRelogin && trySilentRelogin()) {
                loadActivities(force = true, retriedAfterRelogin = true)
                return@withContext
            }
            _state.update {
                it.copy(
                    chaoxingActivitiesBusy = false,
                    chaoxingAuthRequired = true,
                    chaoxing = it.chaoxing.copy(authRequired = true),
                    chaoxingActivities = ChaoxingActivitiesResult(
                        loggedIn = false,
                        authRequired = true,
                        stale = cached != null,
                        courses = cached?.courses.orEmpty(),
                        activities = cached?.activities.orEmpty(),
                        fetchedAt = cached?.fetchedAt ?: 0L,
                    ),
                )
            }
        } catch (e: Exception) {
            if (e is CancellationException) {
                _state.update { it.copy(chaoxingActivitiesBusy = false) }
                throw e
            }
            _state.update {
                it.copy(
                    chaoxingActivitiesBusy = false,
                    chaoxingActivities = ChaoxingActivitiesResult(
                        loggedIn = cached?.loggedIn ?: false,
                        stale = cached != null,
                        courses = cached?.courses.orEmpty(),
                        activities = cached?.activities.orEmpty(),
                        fetchedAt = cached?.fetchedAt ?: 0L,
                        error = if (e is ChaoxingParseException) "parse" else "network",
                    ),
                )
            }
        }
    }

    /**
     * D2：任务点进度抓取（`chaoxing.ts:1090-1129` 的 `fetchChaoxingProgressFast`）。
     *
     * 优先使用课程或缓存中的 `pEnc` 请求 `stat2/study-data/job`。没有可用的 `pEnc` 时，
     * 再读取 `study-data/index` 给出的任务点数量或新 `pEnc`。
     */
    suspend fun refreshChaoxingProgress(force: Boolean = false) {
        if (force) {
            loginMemory.clearCooldown(cn.edu.haust.campusassistant.core.datastore.CampusAccount.CHAOXING)
        }
        val ignored = prefs.preferences.first().ignoredChaoxingCourses
        refreshes.run("progress:$force:$ignored") {
            loadProgress(force)
        }
    }

    private suspend fun loadProgress(force: Boolean, retriedAfterRelogin: Boolean = false): Unit = withContext(Dispatchers.IO) {
        if (isExamSafeMode()) return@withContext
        val cached = _state.value.chaoxingProgress
        val ignored = prefs.preferences.first().ignoredChaoxingCourses
        val excluded = ignored.map(ChaoxingParser::normalizeCourseName).toSet()
        if (!force && cached != null && cached.fetchedAt > 0L &&
            System.currentTimeMillis() - cached.fetchedAt < PROGRESS_TTL_MS &&
            excluded.containsAll(progressExcludedCourses)
        ) {
            return@withContext
        }
        _state.update { it.copy(chaoxingProgressBusy = true) }
        try {
            val courses = fetchChaoxingCoursesInternal()
            val selected = ChaoxingParser.filterCoursesByIgnoredCourses(courses, ignored)
            val progress = loadChaoxingCourseBatch(selected) { course ->
                progressLoader.load(course) { url, referer ->
                    val httpText = getChaoxingText(url, referer)
                    val trimmed = httpText.trim()
                    // 进度 index 需要页面 DOM 时可读 rendered HTML；job JSON 原样返回。
                    if (trimmed.startsWith("{") || trimmed.startsWith("[")) return@load httpText
                    val fallback = loadChaoxingFallback(url)?.html
                    fallback?.takeIf { it.isNotBlank() } ?: httpText
                }
            }
            progressExcludedCourses = excluded
            _state.update {
                it.copy(
                    chaoxingProgressBusy = false,
                    chaoxingProgress = ChaoxingProgressResult(
                        loggedIn = true,
                        courses = courses,
                        progress = progress,
                        fetchedAt = System.currentTimeMillis(),
                    ),
                )
            }
        } catch (_: ChaoxingAuthException) {
            if (!retriedAfterRelogin && trySilentRelogin()) {
                loadProgress(force = true, retriedAfterRelogin = true)
                return@withContext
            }
            _state.update {
                it.copy(
                    chaoxingProgressBusy = false,
                    chaoxingAuthRequired = true,
                    chaoxing = it.chaoxing.copy(authRequired = true),
                    chaoxingProgress = ChaoxingProgressResult(
                        loggedIn = false,
                        authRequired = true,
                        stale = cached != null,
                        courses = cached?.courses.orEmpty(),
                        progress = cached?.progress.orEmpty(),
                        fetchedAt = cached?.fetchedAt ?: 0L,
                    ),
                )
            }
        } catch (e: Exception) {
            if (e is CancellationException) {
                _state.update { it.copy(chaoxingProgressBusy = false) }
                throw e
            }
            _state.update {
                it.copy(
                    chaoxingProgressBusy = false,
                    chaoxingProgress = ChaoxingProgressResult(
                        loggedIn = cached?.loggedIn ?: false,
                        stale = cached != null,
                        courses = cached?.courses.orEmpty(),
                        progress = cached?.progress.orEmpty(),
                        fetchedAt = cached?.fetchedAt ?: 0L,
                        error = if (e is ChaoxingParseException) "parse" else "network",
                    ),
                )
            }
        }
    }

    /** 资料视图在没有任何课程时补拉一次课程列表（`Dashboard.tsx:551-565`）。 */
    suspend fun loadChaoxingCourses() = refreshes.run("courses") {
        loadCourseList()
    }

    private suspend fun loadCourseList() = withContext(Dispatchers.IO) {
        if (isExamSafeMode()) return@withContext
        _state.update { it.copy(chaoxingCoursesLoading = true) }
        try {
            val courses = fetchChaoxingCoursesInternal(force = true)
            _state.update { it.copy(chaoxingExtraCourses = courses) }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: ChaoxingAuthException) {
            _state.update { it.copy(chaoxingAuthRequired = true, chaoxing = it.chaoxing.copy(authRequired = true)) }
        } catch (_: Exception) {
            // Keep the merged course list available when the refresh fails.
        } finally {
            _state.update { it.copy(chaoxingCoursesLoading = false) }
        }
    }

    private suspend fun fetchChaoxingCoursesInternal(force: Boolean = false): List<ChaoxingCourse> {
        if (!force && fresh(coursesCachedAt, COURSES_TTL_MS)) return coursesCache
        val body = getChaoxingText(ChaoxingParser.COURSES_JSON_FAST_URL, ChaoxingParser.WORK_URL)
        val courses = ChaoxingParser.readCourseList(body)
        coursesCache = courses
        coursesCachedAt = System.currentTimeMillis()
        return courses
    }

    private fun getChaoxingText(url: String, referer: String?): String {
        val headers = if (referer == null) emptyMap() else mapOf("Referer" to referer)
        val response = http.get(url, headers, 8_000L)
        return readChaoxingText(url, response)
    }

    private suspend fun <T> loadChaoxingCourseBatch(
        selected: List<ChaoxingCourse>,
        load: suspend (ChaoxingCourse) -> T,
    ): List<T> {
        val cooling = System.currentTimeMillis() < chaoxingRiskCoolUntil
        val workerCount = selected.size.coerceAtMost(if (cooling) 1 else 3)
        val nextIndex = AtomicInteger()
        return try {
            coroutineScope {
                List(workerCount) { worker ->
                    async {
                        delay(60L * worker)
                        val results = mutableListOf<IndexedValue<T>>()
                        while (true) {
                            val index = nextIndex.getAndIncrement()
                            val course = selected.getOrNull(index) ?: break
                            if (results.isNotEmpty()) delay(if (cooling) 300L else 80L)
                            results += IndexedValue(index, load(course))
                        }
                        results
                    }
                }.awaitAll().flatten().sortedBy { it.index }.map { it.value }
            }
        } catch (risk: ChaoxingRiskException) {
            chaoxingRiskCoolUntil = System.currentTimeMillis() + 5 * 60_000L
            coursesCache = emptyList()
            coursesCachedAt = 0L
            throw risk
        }
    }

    /** 刷新一次下载历史镜像（`AppPrefs` 是唯一真源；下载完成事件写回后调用）。 */
    suspend fun courseMaterials(course: ChaoxingCourse, folderId: String, folderEnc: String): ChaoxingCourseMaterialsResult =
        withContext(Dispatchers.IO) {
            if (isExamSafeMode()) return@withContext ChaoxingCourseMaterialsResult(error = "考试安全模式已开启")
            val url = ChaoxingParser.courseMaterialsUrl(course, folderId, folderEnc.ifBlank { course.enc })
            fun result(content: ChaoxingParser.MaterialsPage): ChaoxingCourseMaterialsResult =
                ChaoxingCourseMaterialsResult(
                    loggedIn = true,
                    courseId = course.courseId,
                    clazzId = course.clazzId,
                    folderId = folderId,
                    items = content.items,
                    fetchedAt = System.currentTimeMillis(),
                    error = if (content.recognized) null else "未能识别课程资料页面",
                )
            // 原仓 chaoxing.ts:1231-1490：先 HTTP，未识别/无资料时用隐藏官方 WebView 获取渲染后的页面。
            suspend fun fallback(): ChaoxingCourseMaterialsResult? {
                val page = loadChaoxingFallback(url, 8_000L) ?: return null
                if (ChaoxingParser.isLoginUrl(page.url)) return ChaoxingCourseMaterialsResult(authRequired = true)
                return runCatching { result(ChaoxingParser.parseMaterialsPage(page.html, course)) }
                    .getOrElse {
                        if (it is ChaoxingAuthException) ChaoxingCourseMaterialsResult(authRequired = true)
                        else ChaoxingCourseMaterialsResult(error = "课程资料加载失败，请检查网络后再试")
                    }
            }
            try {
                val response = http.get(url, mapOf("Referer" to ChaoxingParser.MOOC2_ORIGIN + "/"))
                if (response.status == 403 || response.status == 429) {
                    chaoxingRiskCoolUntil = System.currentTimeMillis() + 5 * 60_000L
                    throw ChaoxingRiskException(response.status)
                }
                if (response.status == 401 || ChaoxingParser.isLoginUrl(response.finalUrl)) {
                    if (trySilentRelogin()) {
                        val retry = http.get(url, mapOf("Referer" to ChaoxingParser.MOOC2_ORIGIN + "/"))
                        if (retry.status in 200..299) {
                            runCatching { result(ChaoxingParser.parseMaterialsPage(retry.body, course)) }.getOrNull()?.let { return@withContext it }
                        }
                    }
                    return@withContext ChaoxingCourseMaterialsResult(authRequired = true)
                }
                require(response.status in 200..299)
                val content = ChaoxingParser.parseMaterialsPage(response.body, course)
                if (content.recognized) return@withContext result(content)
                return@withContext fallback() ?: result(content)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (auth: ChaoxingAuthException) {
                if (trySilentRelogin()) {
                    runCatching {
                        val retry = http.get(url, mapOf("Referer" to ChaoxingParser.MOOC2_ORIGIN + "/"))
                        if (retry.status in 200..299) result(ChaoxingParser.parseMaterialsPage(retry.body, course)) else null
                    }.getOrNull()?.let { return@withContext it }
                }
                fallback()?.takeIf { !it.error.isNullOrEmpty() || it.authRequired }?.let { return@withContext it }
                ChaoxingCourseMaterialsResult(authRequired = true)
            } catch (risk: ChaoxingRiskException) {
                ChaoxingCourseMaterialsResult(error = "学习通请求受限，请稍后再试")
            } catch (_: Exception) {
                fallback() ?: ChaoxingCourseMaterialsResult(error = "课程资料加载失败，请检查网络后再试")
            }
        }

    suspend fun downloadCourseMaterial(context: android.content.Context, course: ChaoxingCourse, item: ChaoxingCourseMaterialItem):
        ChaoxingDownloadRecord = withContext(Dispatchers.IO) {
        check(!isExamSafeMode()) { "考试安全模式已开启" }
        require(item.kind == "file")
        var url = item.downloadUrl.ifBlank { ChaoxingParser.courseMaterialDownloadUrl(course, item.dataId) }
        var referer = ChaoxingParser.MOOC2_ORIGIN + "/"
        var fileName = item.name
        if (item.objectId.matches(Regex("[a-fA-F0-9]{16,40}"))) {
            runCatching {
                val response = http.get("https://mooc1-1.chaoxing.com/ananas/status/" + item.objectId + "?flag=normal",
                    mapOf("Referer" to referer))
                val meta = Json.parseToJsonElement(response.body).jsonObject
                val direct = sequenceOf("download", "pdf", "http").mapNotNull { key ->
                    meta[key]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() }
                }.firstOrNull()?.replaceFirst("http://", "https://")
                if (direct != null) {
                    val approved = cn.edu.haust.campusassistant.core.network.CampusDomainGuard.assertAllowed(direct)
                    if (approved.host.endsWith(".chaoxing.com")) {
                        url = approved.toString()
                        fileName = meta["filename"]?.jsonPrimitive?.contentOrNull?.ifBlank { item.name } ?: item.name
                        referer = "https://pan-yz.chaoxing.com/"
                    }
                }
            }
        }
        var saved: cn.edu.haust.campusassistant.core.capability.CampusMedia.Saved? = null
        http.download(url, referer) { mime, stream ->
            saved = cn.edu.haust.campusassistant.core.capability.CampusMedia.saveDownload(context, fileName, course.courseName, mime, stream)
        }
        val file = checkNotNull(saved)
        val record = ChaoxingDownloadRecord(
            id = file.uri.toString(), fileName = file.name, courseName = course.courseName,
            size = file.bytes, uri = file.uri.toString(), mimeType = file.mime, savedAt = System.currentTimeMillis(),
        )
        addChaoxingDownloadRecord(record)
        record
    }

    suspend fun reloadChaoxingDownloadHistory() = withContext(Dispatchers.IO) {
        val history = prefs.preferences.first().chaoxingDownloadHistory
        _state.update { it.copy(chaoxingDownloadHistory = history) }
    }

    suspend fun addChaoxingDownloadRecord(record: ChaoxingDownloadRecord) = withContext(Dispatchers.IO) {
        val current = prefs.preferences.first().chaoxingDownloadHistory
        val next = normalizeChaoxingDownloadHistory(listOf(record) + current)
        prefs.setChaoxingDownloadHistory(next)
        _state.update { it.copy(chaoxingDownloadHistory = next) }
    }

    suspend fun removeChaoxingDownloadRecord(id: String) = withContext(Dispatchers.IO) {
        val current = prefs.preferences.first().chaoxingDownloadHistory
        val next = current.filterNot { it.id == id }
        prefs.setChaoxingDownloadHistory(next)
        _state.update { it.copy(chaoxingDownloadHistory = next) }
    }

    suspend fun clearChaoxingDownloadHistory() = withContext(Dispatchers.IO) {
        prefs.clearChaoxingDownloadHistory()
        _state.update { it.copy(chaoxingDownloadHistory = emptyList()) }
    }

    suspend fun loadClassroomMeta(requestedCampus: String = "") = refreshes.run("classroom-meta:" + requestedCampus) {
        loadMeta(requestedCampus)
    }

    private suspend fun loadMeta(requestedCampus: String) = withContext(Dispatchers.IO) {
        val key = if (requestedCampus.isBlank()) KEY_CLASSROOM_META else KEY_CLASSROOM_META + ":" + requestedCampus
        val currentCampus = _state.value.classroomMeta?.campus.orEmpty()
        if (requestedCampus.isNotBlank() && ClassroomParser.campusFor(requestedCampus, listOf(currentCampus)) != currentCampus) {
            clearClassroomDay()
        }
        val cached = snapshots.load(key)?.let(::decodeClassroomMeta)
        if (cached != null && cached.weeks.isNotEmpty()) {
            _state.update {
                it.copy(classroomMeta = cached, classroomBusy = false, classroomError = null, classroomAuthRequired = false)
            }
            if (fresh(cached.fetchedAt, CLASSROOM_META_MS)) return@withContext
        }
        val token = classroomToken()
        if (token.isBlank()) {
            _state.update {
                it.copy(classroomBusy = false, classroomAuthRequired = true, classroomError = "需先通过统一身份认证获取空闲教室令牌")
            }
            return@withContext
        }
        _state.update { it.copy(classroomBusy = true, classroomError = null, classroomAuthRequired = false) }
        try {
            val headers = mapOf("X-Id-Token" to token, "Accept" to "application/json")
            val campusResp = http.get("${ClassroomParser.ORIGIN}/api/idleclassroom/campus", headers)
            if (campusResp.status == 401 || campusResp.status == 403) {
                vault.write(Vault.KEY_CLASSROOM_TOKEN, null)
                _state.update { it.copy(classroomBusy = false, classroomAuthRequired = true, classroomError = "空闲教室认证已过期，请重新认证") }
                return@withContext
            }
            val campusPayload = ClassroomParser.unwrapPayload(campusResp.body)
            if (campusPayload.authError) {
                vault.write(Vault.KEY_CLASSROOM_TOKEN, null)
                _state.update { it.copy(classroomBusy = false, classroomAuthRequired = true, classroomError = "空闲教室认证已过期，请重新认证") }
                return@withContext
            }
            val campuses = (campusPayload.data as? JsonArray).orEmpty()
                .mapNotNull { it.jsonPrimitive.contentOrNull?.trim()?.takeIf(String::isNotBlank) }
            val campus = ClassroomParser.campusFor(requestedCampus, campuses)
            require(campus.isNotBlank()) { "未找到所选校区，请重新加载" }

            var buildings = emptyList<String>()
            var weeks = emptyList<ClassroomWeek>()
            if (campus.isNotBlank()) {
                val encCampus = enc(campus)
                coroutineScope {
                    val bDef = async { http.get("${ClassroomParser.ORIGIN}/api/idleclassroom/building/$encCampus", headers) }
                    val wDef = async { fetchClassroomWeeks(campus, headers) }
                    val bData = ClassroomParser.unwrapPayload(bDef.await().body).data as? JsonArray
                    buildings = ClassroomParser.sortBuildings(
                        bData.orEmpty().mapNotNull { it.jsonPrimitive.contentOrNull?.trim()?.takeIf(String::isNotBlank) },
                    )
                    weeks = wDef.await()
                }
            }

            require(weeks.isNotEmpty()) { "空闲教室服务未返回教学周，请重新加载" }
            val meta = ClassroomMeta(campus, campuses, buildings, weeks, System.currentTimeMillis())
            val encoded = encodeClassroomMeta(meta)
            snapshots.save(KEY_CLASSROOM_META, encoded)
            snapshots.save(key, encoded)
            if (campus.isNotBlank()) snapshots.save(KEY_CLASSROOM_META + ":" + campus, encoded)
            _state.update {
                it.copy(classroomMeta = meta, classroomBusy = false, classroomError = null, classroomAuthRequired = false)
            }
        } catch (e: Exception) {
            if (e is CancellationException) {
                _state.update { it.copy(classroomBusy = false) }
                throw e
            }
            _state.update {
                it.copy(classroomBusy = false, classroomError = "空闲教室字典获取失败：${e.message ?: "请检查网络"}")
            }
        }
    }

    suspend fun queryFreeClassrooms(campus: String, building: String, dateIso: String, force: Boolean = false) = withContext(Dispatchers.IO) {
        val meta = _state.value.classroomMeta ?: return@withContext
        val cacheKey = "classroom:day:" + campus + "|" + building + "|" + dateIso
        val requestId = classroomReqSeq.incrementAndGet()
        if (!force) {
            val cached = snapshots.load(cacheKey)?.let(::decodeClassroomDay)
            if (cached != null && requestId == classroomReqSeq.get()) {
                _state.update { it.copy(classroomDay = cached, classroomBusy = false, classroomError = null) }
                if (fresh(cached.fetchedAt, CLASSROOM_DAY_MS)) return@withContext
            }
        }
        val token = classroomToken()
        if (requestId != classroomReqSeq.get()) return@withContext
        if (token.isBlank()) {
            _state.update { it.copy(classroomAuthRequired = true, classroomError = "需先通过统一身份认证获取空闲教室令牌") }
            return@withContext
        }
        val weekTuple = ClassroomParser.findWeekForDate(meta.weeks, dateIso) ?: return@withContext
        val (weekObj, weekday, _) = weekTuple
        _state.update { it.copy(classroomBusy = true, classroomError = null) }
        try {
            val headers = mapOf("X-Id-Token" to token, "Accept" to "application/json")
            val slotLists = coroutineScope {
                ClassroomParser.SLOTS.map { slot ->
                    async {
                        // C8：分页拉全量（`classrooms.ts:565-600` 的 fetchSlotRecordsFast）——
                        // 先拉第 1 页拿 pages，上限 6 页，剩余页并发补齐。
                        fun pageUrl(page: Int): String {
                            val qs = listOf(
                                "current=$page",
                                "size=200",
                                "campus=${enc(campus)}",
                                "building=${enc(building)}",
                                "roomType=-2",
                                "classroom=-2",
                                "seatCode=-2",
                                "weekOfSemester=${enc(weekObj.weekOfSemester)}",
                                "weekday=$weekday",
                                "startUnit=${slot.startUnit}",
                                "endUnit=${slot.endUnit}",
                                "startDateOfWeek=${enc(weekObj.startDay)}",
                                "endDateOfWeek=${enc(weekObj.endDay)}",
                            ).joinToString("&")
                            return "${ClassroomParser.ORIGIN}/api/idleclassroom/detail?$qs"
                        }
                        suspend fun fetchPage(page: Int): Pair<Int, List<RawClassroomRecord>> {
                            val resp = http.get(pageUrl(page), headers)
                            val payload = ClassroomParser.unwrapPayload(resp.body)
                            if (payload.authError || resp.status == 401 || resp.status == 403) {
                                throw SecurityException("AUTH_EXPIRED")
                            }
                            val obj = payload.data as? JsonObject
                            val records = ClassroomParser.parseRecordsArray(
                                obj?.get("records") as? JsonArray ?: JsonArray(emptyList()),
                            )
                            val pages = (obj?.get("pages")?.jsonPrimitive?.contentOrNull?.toIntOrNull() ?: 1).coerceAtLeast(1)
                            return pages to records
                        }
                        val (pages, firstRecords) = fetchPage(1)
                        val totalPages = pages.coerceAtMost(6)
                        val all = firstRecords.toMutableList()
                        if (totalPages > 1) {
                            val rest = (2..totalPages).map { p -> async { fetchPage(p).second } }.awaitAll()
                            rest.forEach { all += it }
                        }
                        all
                    }
                }.awaitAll()
            }
            val merged = ClassroomParser.mergeDaySlots(slotLists, campus, building)
            val result = ClassroomDayResult(campus, building, dateIso, merged, System.currentTimeMillis())
            synchronized(classroomCacheLock) {
                snapshots.save(cacheKey, encodeClassroomDay(result))
                snapshots.keysStartingWith("classroom:day:").sortedByDescending { key ->
                    snapshots.load(key)?.let(::decodeClassroomDay)?.fetchedAt ?: 0
                }.drop(8).forEach(snapshots::remove)
            }
            if (requestId != classroomReqSeq.get()) return@withContext
            _state.update { it.copy(classroomDay = result, classroomBusy = false, classroomError = null) }
        } catch (_: SecurityException) {
            if (requestId != classroomReqSeq.get()) return@withContext
            vault.write(Vault.KEY_CLASSROOM_TOKEN, null)
            _state.update { it.copy(classroomBusy = false, classroomAuthRequired = true, classroomError = "空闲教室令牌已过期，请重新认证") }
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            if (requestId != classroomReqSeq.get()) return@withContext
            _state.update { it.copy(classroomBusy = false, classroomError = "空闲教室查询失败：${e.message ?: "请检查网络"}") }
        }
    }

    /**
     * 清除本地业务缓存，但**保留登录凭据与绑定关系**（「缓存管理」用）。
     * 对齐参考端 `onClearCache`：清课表/考试/学习通/通知缓存，不清 Cookie。
     */
    suspend fun clearTransientCache() = withContext(Dispatchers.IO) {
        snapshots.remove(KEY_COURSES)
        snapshots.remove(KEY_EXAMS)
        snapshots.remove(KEY_CHAOXING)
        snapshots.keysStartingWith("classroom:").forEach(snapshots::remove)
        coursesCache = emptyList()
        coursesCachedAt = 0L
        progressLoader.clear()
        prefs.clearChaoxingPenc()
        _state.update {
            it.copy(
                courses = CourseTableData(),
                exams = ExamTableData(),
                chaoxing = ChaoxingDashboardData(),
                chaoxingActivities = null,
                chaoxingActivitiesBusy = false,
                chaoxingProgress = null,
                chaoxingProgressBusy = false,
                chaoxingExtraCourses = emptyList(),
                classroomMeta = null,
                classroomDay = null,
            )
        }
    }

    suspend fun clearSchoolAccountData() = refreshes.run("school-account-switch") {
        withContext(Dispatchers.IO) {
            clearClassroomDay()
            vault.write(Vault.KEY_EAMS_META, null)
            vault.write(Vault.KEY_CLASSROOM_TOKEN, null)
            snapshots.remove(KEY_COURSES)
            snapshots.remove(KEY_EXAMS)
            snapshots.keysStartingWith("classroom:").forEach(snapshots::remove)
            prefs.setWeekAnchor(0, "")
            _state.update {
                it.copy(
                    courses = CourseTableData(), exams = ExamTableData(), classroomMeta = null,
                    classroomDay = null, eamsCourseError = null, eamsError = null, eamsAuthRequired = false, schoolSessionVerified = false,
                    classroomError = null, classroomAuthRequired = false,
                )
            }
        }
    }

    /**
     * 仅退出学习通：清除 `*.chaoxing.com` Cookie、学习通凭据与本地任务缓存，
     * 教务/电费登录态完整保留（参考端「退出学习通」语义）。
     */
    suspend fun logoutChaoxing() = refreshes.run("logout-cx") {
        clearChaoxingSession()
    }

    suspend fun refreshAfterChaoxingLogin() = refreshes.run("login-cx") {
        withContext(Dispatchers.IO) {
            clearChaoxingResults()
            loadChaoxingDashboard()
        }
    }

    private suspend fun clearChaoxingSession() = withContext(Dispatchers.IO) {
        CampusWebSession.clear(CampusWebSession.Realm.CHAOXING)
        http.cookieJar.clearHostSuffix("chaoxing.com")
        http.cookieJar.clearHostSuffix("xueyinonline.com")
        vault.write(Vault.KEY_CAMPUS_COOKIES, http.cookieJar.exportJson())
        cn.edu.haust.campusassistant.core.datastore.CampusLoginMemory(vault).erase(cn.edu.haust.campusassistant.core.datastore.CampusAccount.CHAOXING)
        vault.write(Vault.KEY_CX_USER, null)
        vault.write(Vault.KEY_CX_PASS, null)
        prefs.clearChaoxingLastAccount()
        prefs.clearChaoxingPenc()
        prefs.clearManualDoneTodos()
        prefs.clearChaoxingDownloadHistory()
        clearChaoxingResults()
        _state.update { it.copy(chaoxingDownloadHistory = emptyList()) }
    }

    private suspend fun clearChaoxingResults() {
        snapshots.remove(KEY_CHAOXING)
        coursesCache = emptyList()
        coursesCachedAt = 0L
        progressLoader.clear()
        prefs.clearChaoxingPenc()
        chaoxingLastSuccessAt = 0L
        activityExcludedCourses = emptySet()
        progressExcludedCourses = emptySet()
        _state.update {
            it.copy(
                chaoxing = ChaoxingDashboardData(),
                chaoxingActivities = null,
                chaoxingActivitiesBusy = false,
                chaoxingProgress = null,
                chaoxingProgressBusy = false,
                chaoxingExtraCourses = emptyList(),
                chaoxingBusy = false,
                chaoxingError = null,
                chaoxingAuthRequired = false,
            )
        }
    }

    suspend fun clearAllCampusData() = refreshes.run("logout-all") {
        clearCampusSession()
    }

    private suspend fun clearCampusSession() = withContext(Dispatchers.IO) {
        CampusWebSession.clear(*CampusWebSession.Realm.entries.toTypedArray())
        http.cookieJar.clear()
        vault.clearCampusCredentials()
        sessionRestored = true
        coursesCache = emptyList()
        coursesCachedAt = 0L
        progressLoader.clear()
        prefs.clearChaoxingPenc()
        chaoxingLastSuccessAt = 0L
        snapshots.removeCampus()
        prefs.clearManualDoneTodos()
        _state.value = StudyUiState()
    }

    private fun enc(v: String): String = URLEncoder.encode(v, "UTF-8")

    companion object {
        internal fun readChaoxingText(requestUrl: String, response: CampusHttpResponse): String {
            if (response.status == 403 || response.status == 429) throw ChaoxingRiskException(response.status)
            if (response.status == 401 || response.status in 300..399 || ChaoxingParser.isLoginUrl(response.finalUrl)) {
                throw ChaoxingAuthException()
            }
            val request = requestUrl.toHttpUrlOrNull()
            val landed = response.finalUrl.toHttpUrlOrNull()
            val sameOrigin = request != null && landed != null && request.scheme == landed.scheme &&
                request.host == landed.host && request.port == landed.port
            check(response.status in 200..299 && (response.finalUrl.isBlank() || sameOrigin)) {
                "学习通 HTTP 请求失败 (${response.status})"
            }
            return response.body
        }
        const val KEY_COURSES = "school:courses"
        const val KEY_EXAMS = "school:exams"
        const val KEY_CHAOXING = "chaoxing:dashboard"
        private const val KEY_CLASSROOM_META = "classroom:meta"
        private const val CLASSROOM_TOKEN_MS = 6 * 60 * 60_000L
        private const val CLASSROOM_META_MS = 12 * 60 * 60_000L
        private const val CLASSROOM_DAY_MS = 15 * 60_000L

        /** 课程列表内存缓存 15 秒（`chaoxing.ts:1043`）。 */
        private const val COURSES_TTL_MS = 15_000L
        /** 课堂活动缓存 60 秒（`Dashboard.tsx:128-132`）。 */
        private const val ACTIVITIES_TTL_MS = 60_000L
        /** 任务点进度缓存 10 分钟（`Dashboard.tsx:65` 的 `COURSE_CACHE_TTL_MS`）。 */
        private const val PROGRESS_TTL_MS = 10 * 60_000L
        /** 进入学习页自动刷新的节流窗口（`App.tsx:1830`）。 */
        private const val CHAOXING_REFRESH_TTL_MS = 60_000L

        private fun encodeCourses(data: CourseTableData): String = buildJsonObject {
            put("term", data.term)
            put("studentName", data.studentName)
            put("fetchedAt", data.fetchedAt)
            put("currentWeek", data.currentWeek)
            fun rowsToJson(rows: List<Map<String, String>>) = buildJsonArray {
                rows.forEach { row ->
                    add(buildJsonObject { row.forEach { (k, v) -> put(k, v) } })
                }
            }
            put("labs", rowsToJson(data.labs))
            put("practice", rowsToJson(data.practice))
            put(
                "courses",
                buildJsonArray {
                    data.courses.forEach { c ->
                        add(
                            buildJsonObject {
                                put("no", c.no)
                                put("code", c.code)
                                put("name", c.name)
                                put("teacher", c.teacher)
                                put("credits", c.credits)
                                put("hours", c.hours)
                                put("weeks", c.weeks)
                                put("attendees", c.attendees)
                                put("category", c.category)
                                put("examType", c.examType)
                                put(
                                    "slots",
                                    buildJsonArray {
                                        c.slots.forEach { s ->
                                            add(
                                                buildJsonObject {
                                                    put("weeks", s.weeks)
                                                    put("weekday", s.weekday)
                                                    put("room", s.room)
                                                    put("periods", buildJsonArray { s.periods.forEach { add(kotlinx.serialization.json.JsonPrimitive(it)) } })
                                                },
                                            )
                                        }
                                    },
                                )
                            },
                        )
                    }
                },
            )
        }.toString()

        fun decodeCourses(raw: String): CourseTableData? = runCatching {
            val o = Json.parseToJsonElement(raw).jsonObject
            val list = (o["courses"] as? JsonArray).orEmpty().map { el ->
                val c = el.jsonObject
                CourseItem(
                    no = c["no"]?.jsonPrimitive?.contentOrNull.orEmpty(),
                    code = c["code"]?.jsonPrimitive?.contentOrNull.orEmpty(),
                    name = c["name"]?.jsonPrimitive?.contentOrNull.orEmpty(),
                    teacher = c["teacher"]?.jsonPrimitive?.contentOrNull.orEmpty(),
                    credits = c["credits"]?.jsonPrimitive?.contentOrNull.orEmpty(),
                    hours = c["hours"]?.jsonPrimitive?.contentOrNull.orEmpty(),
                    weeks = c["weeks"]?.jsonPrimitive?.contentOrNull.orEmpty(),
                    attendees = c["attendees"]?.jsonPrimitive?.contentOrNull.orEmpty(),
                    category = c["category"]?.jsonPrimitive?.contentOrNull.orEmpty(),
                    examType = c["examType"]?.jsonPrimitive?.contentOrNull.orEmpty(),
                    slots = (c["slots"] as? JsonArray).orEmpty().map { se ->
                        val s = se.jsonObject
                        CourseSlot(
                            weeks = s["weeks"]?.jsonPrimitive?.contentOrNull.orEmpty(),
                            weekday = s["weekday"]?.jsonPrimitive?.intOrNull ?: 0,
                            periods = (s["periods"] as? JsonArray).orEmpty().mapNotNull { it.jsonPrimitive.intOrNull },
                            room = s["room"]?.jsonPrimitive?.contentOrNull.orEmpty(),
                        )
                    },
                )
            }
            fun rowsFromJson(key: String): List<Map<String, String>> =
                (o[key] as? JsonArray).orEmpty().mapNotNull { el ->
                    val obj = el as? JsonObject ?: return@mapNotNull null
                    obj.mapNotNull { (k, v) ->
                        val txt = v.jsonPrimitive.contentOrNull ?: return@mapNotNull null
                        k to txt
                    }.toMap()
                }
            CourseTableData(
                term = o["term"]?.jsonPrimitive?.contentOrNull.orEmpty(),
                courses = list,
                labs = rowsFromJson("labs"),
                practice = rowsFromJson("practice"),
                currentWeek = o["currentWeek"]?.jsonPrimitive?.intOrNull ?: 0,
                fetchedAt = o["fetchedAt"]?.jsonPrimitive?.contentOrNull?.toLongOrNull() ?: 0L,
                studentName = o["studentName"]?.jsonPrimitive?.contentOrNull.orEmpty(),
            )
        }.getOrNull()

        private fun encodeExams(data: ExamTableData): String = buildJsonObject {
            put("term", data.term)
            put("fetchedAt", data.fetchedAt)
            put(
                "exams",
                buildJsonArray {
                    data.exams.forEach { e ->
                        add(
                            buildJsonObject {
                                put("batch", e.batch)
                                put("code", e.code)
                                put("name", e.name)
                                put("type", e.type)
                                put("date", e.date)
                                put("time", e.time)
                                put("room", e.room)
                                put("seat", e.seat)
                                put("status", e.status)
                                put("note", e.note)
                            },
                        )
                    }
                },
            )
        }.toString()

        fun decodeExams(raw: String): ExamTableData = runCatching {
            val o = Json.parseToJsonElement(raw).jsonObject
            ExamTableData(
                term = o["term"]?.jsonPrimitive?.contentOrNull.orEmpty(),
                fetchedAt = o["fetchedAt"]?.jsonPrimitive?.contentOrNull?.toLongOrNull() ?: 0L,
                exams = (o["exams"] as? JsonArray).orEmpty().map { el ->
                    val e = el.jsonObject
                    ExamItem(
                        batch = e["batch"]?.jsonPrimitive?.contentOrNull.orEmpty(),
                        code = e["code"]?.jsonPrimitive?.contentOrNull.orEmpty(),
                        name = e["name"]?.jsonPrimitive?.contentOrNull.orEmpty(),
                        type = e["type"]?.jsonPrimitive?.contentOrNull.orEmpty(),
                        date = e["date"]?.jsonPrimitive?.contentOrNull.orEmpty(),
                        time = e["time"]?.jsonPrimitive?.contentOrNull.orEmpty(),
                        room = e["room"]?.jsonPrimitive?.contentOrNull.orEmpty(),
                        seat = e["seat"]?.jsonPrimitive?.contentOrNull.orEmpty(),
                        status = e["status"]?.jsonPrimitive?.contentOrNull.orEmpty(),
                        note = e["note"]?.jsonPrimitive?.contentOrNull.orEmpty(),
                    )
                },
            )
        }.getOrDefault(ExamTableData())

        private fun encodeChaoxing(data: ChaoxingDashboardData): String = buildJsonObject {
            put("loggedIn", data.loggedIn)
            put("fetchedAt", data.fetchedAt)
            put("authRequired", data.authRequired)
            put("error", data.error)
            put("failedSection", data.failedSection)
            put("stale", data.stale)
            put("cachedSectionAt", data.cachedSectionAt)
            put(
                "works",
                buildJsonArray {
                    data.works.forEach { w ->
                        add(
                            buildJsonObject {
                                put("title", w.title); put("courseId", w.courseId); put("workId", w.workId)
                                put("clazzId", w.clazzId); put("url", w.url); put("status", w.status)
                                put("uncommitted", w.uncommitted); put("expired", w.expired)
                                put("course", w.course); put("leftTime", w.leftTime)
                            },
                        )
                    }
                },
            )
            put(
                "exams",
                buildJsonArray {
                    data.exams.forEach { e ->
                        add(
                            buildJsonObject {
                                put("title", e.title); put("courseId", e.courseId); put("examId", e.examId)
                                put("classId", e.classId); put("url", e.url); put("status", e.status)
                                put("finished", e.finished); put("expired", e.expired)
                                put("course", e.course); put("timeLeft", e.timeLeft)
                            },
                        )
                    }
                },
            )
            put(
                "courses",
                buildJsonArray {
                    data.courses.forEach { c ->
                        add(
                            buildJsonObject {
                                put("courseId", c.courseId); put("clazzId", c.clazzId)
                                put("courseName", c.courseName); put("fullCourseName", c.fullCourseName)
                                put("cpi", c.cpi); put("teacherName", c.teacherName)
                                put("enc", c.enc); put("pEnc", c.pEnc)
                            },
                        )
                    }
                },
            )
        }.toString()

        fun decodeChaoxing(raw: String): ChaoxingDashboardData = runCatching {
            val o = Json.parseToJsonElement(raw).jsonObject
            ChaoxingDashboardData(
                loggedIn = o["loggedIn"]?.jsonPrimitive?.contentOrNull == "true",
                fetchedAt = o["fetchedAt"]?.jsonPrimitive?.contentOrNull?.toLongOrNull() ?: 0L,
                authRequired = o["authRequired"]?.jsonPrimitive?.contentOrNull == "true",
                error = o["error"]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() },
                failedSection = o["failedSection"]?.jsonPrimitive?.contentOrNull.orEmpty(),
                stale = o["stale"]?.jsonPrimitive?.contentOrNull == "true",
                cachedSectionAt = o["cachedSectionAt"]?.jsonPrimitive?.contentOrNull?.toLongOrNull() ?: 0L,
                works = (o["works"] as? JsonArray).orEmpty().map { el ->
                    val w = el.jsonObject
                    ChaoxingWork(
                        title = w["title"]?.jsonPrimitive?.contentOrNull.orEmpty(),
                        courseId = w["courseId"]?.jsonPrimitive?.contentOrNull.orEmpty(),
                        workId = w["workId"]?.jsonPrimitive?.contentOrNull.orEmpty(),
                        clazzId = w["clazzId"]?.jsonPrimitive?.contentOrNull.orEmpty(),
                        url = w["url"]?.jsonPrimitive?.contentOrNull.orEmpty(),
                        status = w["status"]?.jsonPrimitive?.contentOrNull.orEmpty(),
                        uncommitted = w["uncommitted"]?.jsonPrimitive?.contentOrNull == "true",
                        expired = w["expired"]?.jsonPrimitive?.contentOrNull == "true",
                        course = w["course"]?.jsonPrimitive?.contentOrNull.orEmpty(),
                        leftTime = w["leftTime"]?.jsonPrimitive?.contentOrNull.orEmpty(),
                    )
                },
                exams = (o["exams"] as? JsonArray).orEmpty().map { el ->
                    val e = el.jsonObject
                    ChaoxingExam(
                        title = e["title"]?.jsonPrimitive?.contentOrNull.orEmpty(),
                        courseId = e["courseId"]?.jsonPrimitive?.contentOrNull.orEmpty(),
                        examId = e["examId"]?.jsonPrimitive?.contentOrNull.orEmpty(),
                        classId = e["classId"]?.jsonPrimitive?.contentOrNull.orEmpty(),
                        url = e["url"]?.jsonPrimitive?.contentOrNull.orEmpty(),
                        status = e["status"]?.jsonPrimitive?.contentOrNull.orEmpty(),
                        finished = e["finished"]?.jsonPrimitive?.contentOrNull == "true",
                        expired = e["expired"]?.jsonPrimitive?.contentOrNull == "true",
                        course = e["course"]?.jsonPrimitive?.contentOrNull.orEmpty(),
                        timeLeft = e["timeLeft"]?.jsonPrimitive?.contentOrNull.orEmpty(),
                    )
                },
                courses = (o["courses"] as? JsonArray).orEmpty().map { el ->
                    val c = el.jsonObject
                    ChaoxingCourse(
                        courseId = c["courseId"]?.jsonPrimitive?.contentOrNull.orEmpty(),
                        clazzId = c["clazzId"]?.jsonPrimitive?.contentOrNull.orEmpty(),
                        courseName = c["courseName"]?.jsonPrimitive?.contentOrNull.orEmpty(),
                        fullCourseName = c["fullCourseName"]?.jsonPrimitive?.contentOrNull.orEmpty(),
                        cpi = c["cpi"]?.jsonPrimitive?.contentOrNull.orEmpty(),
                        teacherName = c["teacherName"]?.jsonPrimitive?.contentOrNull.orEmpty(),
                        enc = c["enc"]?.jsonPrimitive?.contentOrNull.orEmpty(),
                        pEnc = c["pEnc"]?.jsonPrimitive?.contentOrNull.orEmpty(),
                    )
                },
            )
        }.getOrDefault(ChaoxingDashboardData())

        private fun encodeClassroomMeta(meta: ClassroomMeta): String = buildJsonObject {
            put("campus", meta.campus)
            put("fetchedAt", meta.fetchedAt)
            put("campuses", buildJsonArray { meta.campuses.forEach { add(kotlinx.serialization.json.JsonPrimitive(it)) } })
            put("buildings", buildJsonArray { meta.buildings.forEach { add(kotlinx.serialization.json.JsonPrimitive(it)) } })
            put(
                "weeks",
                buildJsonArray {
                    meta.weeks.forEach { w ->
                        add(buildJsonObject { put("w", w.weekOfSemester); put("s", w.startDay); put("e", w.endDay) })
                    }
                },
            )
        }.toString()

        private fun decodeClassroomMeta(raw: String): ClassroomMeta? = runCatching {
            val o = Json.parseToJsonElement(raw).jsonObject
            ClassroomMeta(
                campus = o["campus"]?.jsonPrimitive?.contentOrNull.orEmpty(),
                fetchedAt = o["fetchedAt"]?.jsonPrimitive?.contentOrNull?.toLongOrNull() ?: 0L,
                campuses = (o["campuses"] as? JsonArray).orEmpty().mapNotNull { it.jsonPrimitive.contentOrNull },
                buildings = (o["buildings"] as? JsonArray).orEmpty().mapNotNull { it.jsonPrimitive.contentOrNull },
                weeks = (o["weeks"] as? JsonArray).orEmpty().map { el ->
                    val w = el.jsonObject
                    ClassroomWeek(
                        weekOfSemester = w["w"]?.jsonPrimitive?.contentOrNull.orEmpty(),
                        startDay = w["s"]?.jsonPrimitive?.contentOrNull.orEmpty(),
                        endDay = w["e"]?.jsonPrimitive?.contentOrNull.orEmpty(),
                    )
                },
            )
        }.getOrNull()

        private fun encodeClassroomDay(day: ClassroomDayResult): String = buildJsonObject {
            put("campus", day.campus)
            put("building", day.building)
            put("date", day.date)
            put("fetchedAt", day.fetchedAt)
            put(
                "items",
                buildJsonArray {
                    day.items.forEach { r ->
                        add(
                            buildJsonObject {
                                put("building", r.building); put("classroom", r.classroom); put("campus", r.campus)
                                put("roomType", r.roomType); put("seat", r.seat)
                                put("slots", buildJsonArray { r.freeSlots.forEach { add(kotlinx.serialization.json.JsonPrimitive(it)) } })
                            },
                        )
                    }
                },
            )
        }.toString()

        private fun decodeClassroomDay(raw: String): ClassroomDayResult? = runCatching {
            val o = Json.parseToJsonElement(raw).jsonObject
            ClassroomDayResult(
                campus = o["campus"]?.jsonPrimitive?.contentOrNull.orEmpty(),
                building = o["building"]?.jsonPrimitive?.contentOrNull.orEmpty(),
                date = o["date"]?.jsonPrimitive?.contentOrNull.orEmpty(),
                fetchedAt = o["fetchedAt"]?.jsonPrimitive?.contentOrNull?.toLongOrNull() ?: 0L,
                items = (o["items"] as? JsonArray).orEmpty().map { el ->
                    val r = el.jsonObject
                    ClassroomSlotItem(
                        building = r["building"]?.jsonPrimitive?.contentOrNull.orEmpty(),
                        classroom = r["classroom"]?.jsonPrimitive?.contentOrNull.orEmpty(),
                        campus = r["campus"]?.jsonPrimitive?.contentOrNull.orEmpty(),
                        roomType = r["roomType"]?.jsonPrimitive?.contentOrNull.orEmpty(),
                        seat = r["seat"]?.jsonPrimitive?.intOrNull ?: 0,
                        freeSlots = (r["slots"] as? JsonArray).orEmpty().map { it.jsonPrimitive.contentOrNull == "true" },
                    )
                },
            )
        }.getOrNull()

        internal fun usableEamsTable(response: CampusHttpResponse): Boolean =
            response.status in 200..299 &&
                EamsNavigation.isEamsPage(response.finalUrl) &&
                !EamsParser.requiresSchoolLogin(response.status, response.finalUrl, response.body)

        internal fun needsEamsLogin(
            hasFreshData: Boolean,
            courseNeedsAuth: Boolean?,
            examNeedsAuth: Boolean?,
            previous: Boolean,
        ): Boolean = !hasFreshData && when {
            courseNeedsAuth == null && examNeedsAuth == null -> previous
            else -> courseNeedsAuth == true || examNeedsAuth == true
        }

        internal fun classifyEamsRedirect(response: CampusHttpResponse?, verify: SchoolVerifyResult?): Pair<Boolean, String> {
            if (EamsNavigation.isVpnShortcut(response?.finalUrl.orEmpty()) && verify?.failure != SchoolVerifyFailure.EXPIRED) {
                if (verify?.verified != true)
                    return false to "校园 VPN 未能进入教务，已保留上次缓存"
            }
            return classifyEamsAuthOutcome(verify)
        }

        internal fun classifyEamsAuthOutcome(verify: SchoolVerifyResult?): Pair<Boolean, String> = when {
            verify?.verified == true -> false to "教务验活成功，但课表请求未返回有效数据，已保留上次缓存"
            verify != null && verify.failure in setOf(SchoolVerifyFailure.TIMEOUT, SchoolVerifyFailure.NETWORK, SchoolVerifyFailure.LANDING_STUCK) ->
                false to "教务网络较慢或连接异常，已保留上次缓存"
            else -> true to "教务登录已失效，请重新登录"
        }
    }
}
