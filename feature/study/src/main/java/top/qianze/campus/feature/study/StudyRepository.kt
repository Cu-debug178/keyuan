package top.qianze.campus.feature.study

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.withContext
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
import top.qianze.campus.core.database.Snapshots
import top.qianze.campus.core.datastore.AppPrefs
import top.qianze.campus.core.datastore.Vault
import top.qianze.campus.core.network.CampusHttpClient
import java.net.URLEncoder

data class StudyUiState(
    val courses: CourseTableData = CourseTableData(),
    val exams: ExamTableData = ExamTableData(),
    val chaoxing: ChaoxingDashboardData = ChaoxingDashboardData(),
    val classroomMeta: ClassroomMeta? = null,
    val classroomDay: ClassroomDayResult? = null,
    val eamsBusy: Boolean = false,
    val eamsError: String? = null,
    val eamsAuthRequired: Boolean = false,
    val chaoxingBusy: Boolean = false,
    val chaoxingError: String? = null,
    val chaoxingAuthRequired: Boolean = false,
    val classroomBusy: Boolean = false,
    val classroomError: String? = null,
    val classroomAuthRequired: Boolean = false,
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
) {
    private val _state = MutableStateFlow(StudyUiState())
    val state: StateFlow<StudyUiState> = _state.asStateFlow()

    /** 教室查询代次：切楼栋/日期后旧请求晚到时不覆盖新结果（C6，对齐 `Classrooms.tsx:149/167` 的 reqIdRef）。 */
    private var classroomReqSeq = 0L

    /** 切换楼栋/日期前先清空当天列表，避免闪上一栋的教室（C6）。 */
    fun clearClassroomDay() {
        classroomReqSeq += 1
        _state.update { it.copy(classroomDay = null, classroomBusy = false, classroomError = null) }
    }

    suspend fun loadCache() = withContext(Dispatchers.IO) {
        val savedCookies = vault.read(Vault.KEY_CAMPUS_COOKIES)
        if (!savedCookies.isNullOrBlank()) {
            http.cookieJar.restoreJson(savedCookies)
        }
        val courses = snapshots.load(KEY_COURSES)?.let(::decodeCourses) ?: CourseTableData()
        val exams = snapshots.load(KEY_EXAMS)?.let(::decodeExams) ?: ExamTableData()
        val cx = snapshots.load(KEY_CHAOXING)?.let(::decodeChaoxing) ?: ChaoxingDashboardData()
        val meta = snapshots.load(KEY_CLASSROOM_META)?.let(::decodeClassroomMeta)
        _state.update {
            it.copy(
                courses = courses,
                exams = exams,
                chaoxing = cx,
                classroomMeta = meta,
            )
        }
    }

    suspend fun saveClassroomToken(token: String) = withContext(Dispatchers.IO) {
        vault.write(Vault.KEY_CLASSROOM_TOKEN, token.trim())
    }

    suspend fun refreshEams() = withContext(Dispatchers.IO) {
        _state.update { it.copy(eamsBusy = true, eamsError = null, eamsAuthRequired = false) }
        try {
            val infoResp = http.get(EamsParser.COURSE_PAGE_URL)
            if (EamsParser.isLoginUrl(infoResp.finalUrl)) {
                _state.update { it.copy(eamsBusy = false, eamsAuthRequired = true, eamsError = "教务登录已失效，请重新登录") }
                return@withContext
            }
            val cookieHeader = http.cookieJar.cookieHeaderFor(EamsParser.COURSE_PAGE_URL)
            val info = EamsParser.extractPageInfo(infoResp.body, cookieHeader)
            // 教务对连续请求有反刷（「请不要过快点击」），保留 700ms 间隔
            delay(700)

            val courseQuery = buildList {
                add("ignoreHead=1")
                if (info.semesterId.isNotBlank()) add("semester.id=${enc(info.semesterId)}")
                add("setting.kind=std")
                add("startWeek=")
                if (info.ids.isNotBlank()) add("ids=${enc(info.ids)}")
            }.joinToString("&")
            var courseResp = http.get("${EamsParser.COURSE_TABLE_URL}?$courseQuery")
            if (courseResp.body.contains("请不要过快点击")) {
                delay(2200)
                courseResp = http.get("${EamsParser.COURSE_TABLE_URL}?$courseQuery")
            }
            if (EamsParser.isLoginUrl(courseResp.finalUrl)) {
                _state.update { it.copy(eamsBusy = false, eamsAuthRequired = true, eamsError = "教务登录已失效，请重新登录") }
                return@withContext
            }
            val parsedCourses = EamsParser.parseCourseTableHtml(courseResp.body)
            if (parsedCourses.loginRequired) {
                _state.update { it.copy(eamsBusy = false, eamsAuthRequired = true, eamsError = "教务登录已失效，请重新登录") }
                return@withContext
            }
            val now = System.currentTimeMillis()
            val courseData = if (parsedCourses.recognized) {
                CourseTableData(
                    term = parsedCourses.term,
                    courses = parsedCourses.courses,
                    labs = parsedCourses.labs,
                    practice = parsedCourses.practice,
                    currentWeek = parsedCourses.currentWeek,
                    fetchedAt = now,
                ).also {
                    snapshots.save(KEY_COURSES, encodeCourses(it))
                }
            } else {
                _state.value.courses
            }

            delay(700)
            val examQuery = buildList {
                add("ignoreHead=1")
                if (info.semesterId.isNotBlank()) add("semester.id=${enc(info.semesterId)}")
            }.joinToString("&")
            val examResp = http.get("${EamsParser.EXAM_TABLE_URL}?$examQuery")
            val parsedExams = EamsParser.parseExamTableHtml(examResp.body)
            val examData = if (parsedExams.recognized && !parsedExams.loginRequired) {
                ExamTableData(parsedExams.term.ifBlank { courseData.term }, parsedExams.exams, now).also {
                    snapshots.save(KEY_EXAMS, encodeExams(it))
                }
            } else {
                _state.value.exams
            }

            _state.update {
                it.copy(
                    courses = courseData,
                    exams = examData,
                    eamsBusy = false,
                    eamsError = if (!parsedCourses.recognized) "未能识别教务课表结构，已保留上次缓存" else null,
                    eamsAuthRequired = false,
                )
            }
        } catch (e: Exception) {
            _state.update {
                it.copy(
                    eamsBusy = false,
                    eamsError = "教务同步失败：${e.message ?: "请检查网络"}",
                )
            }
        }
    }

    suspend fun refreshChaoxing() = withContext(Dispatchers.IO) {
        _state.update { it.copy(chaoxingBusy = true, chaoxingError = null, chaoxingAuthRequired = false) }
        try {
            val workResp = http.get(ChaoxingParser.WORK_URL)
            val workPage = ChaoxingParser.parseWorkListHtml(workResp.body, workResp.finalUrl)
            if (workPage.loginRequired || ChaoxingParser.isLoginUrl(workResp.finalUrl)) {
                _state.update {
                    it.copy(
                        chaoxingBusy = false,
                        chaoxingAuthRequired = true,
                        chaoxingError = "请先登录学习通以同步待办作业与考试",
                    )
                }
                return@withContext
            }

            val examResp = runCatching { http.get(ChaoxingParser.EXAM_URL) }.getOrNull()
            val examPage = examResp?.let { ChaoxingParser.parseExamListHtml(it.body, it.finalUrl) }
            val coursesResp = runCatching { http.get(ChaoxingParser.COURSES_JSON_URL) }.getOrNull()
            val courses = coursesResp?.let { ChaoxingParser.parseCourseListJson(it.body) }.orEmpty()

            val courseNameById = courses.associate { it.courseId to it.courseName }
            val enrichedWorks = workPage.items.map { w ->
                if (w.course.isBlank() && w.courseId in courseNameById) w.copy(course = courseNameById[w.courseId].orEmpty()) else w
            }
            val enrichedExams = examPage?.items.orEmpty().map { ex ->
                if (ex.course.isBlank() && ex.courseId in courseNameById) ex.copy(course = courseNameById[ex.courseId].orEmpty()) else ex
            }

            val dashboard = ChaoxingDashboardData(
                loggedIn = true,
                works = enrichedWorks,
                exams = enrichedExams,
                courses = courses,
                fetchedAt = System.currentTimeMillis(),
            )
            snapshots.save(KEY_CHAOXING, encodeChaoxing(dashboard))
            _state.update {
                it.copy(
                    chaoxing = dashboard,
                    chaoxingBusy = false,
                    chaoxingAuthRequired = false,
                    chaoxingError = null,
                )
            }
        } catch (e: Exception) {
            _state.update {
                it.copy(
                    chaoxingBusy = false,
                    chaoxingError = "学习通同步失败：${e.message ?: "请检查网络"}",
                )
            }
        }
    }

    suspend fun loadClassroomMeta(requestedCampus: String = "") = withContext(Dispatchers.IO) {
        val token = vault.read(Vault.KEY_CLASSROOM_TOKEN).orEmpty()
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
            val campus = requestedCampus.takeIf { it in campuses }
                ?: campuses.firstOrNull { it.contains("开元") }
                ?: campuses.firstOrNull().orEmpty()

            var buildings = emptyList<String>()
            var weeks = emptyList<ClassroomWeek>()
            if (campus.isNotBlank()) {
                val encCampus = enc(campus)
                coroutineScope {
                    val bDef = async { http.get("${ClassroomParser.ORIGIN}/api/idleclassroom/building/$encCampus", headers) }
                    val wDef = async { http.get("${ClassroomParser.ORIGIN}/api/idleclassroom/week/$encCampus", headers) }
                    val bData = ClassroomParser.unwrapPayload(bDef.await().body).data as? JsonArray
                    val wData = ClassroomParser.unwrapPayload(wDef.await().body).data as? JsonArray
                    buildings = ClassroomParser.sortBuildings(
                        bData.orEmpty().mapNotNull { it.jsonPrimitive.contentOrNull?.trim()?.takeIf(String::isNotBlank) },
                    )
                    weeks = wData.orEmpty().mapNotNull { el ->
                        val o = el as? JsonObject ?: return@mapNotNull null
                        val wNum = o["weekOfSemester"]?.jsonPrimitive?.contentOrNull.orEmpty()
                        val sDay = ClassroomParser.normalizeApiDate(o["startDay"]?.jsonPrimitive?.contentOrNull)
                        val eDay = ClassroomParser.normalizeApiDate(o["endDay"]?.jsonPrimitive?.contentOrNull)
                        if (wNum.isNotBlank() && sDay.isNotBlank() && eDay.isNotBlank()) {
                            ClassroomWeek(wNum, sDay, eDay)
                        } else {
                            null
                        }
                    }
                }
            }

            val meta = ClassroomMeta(campus, campuses, buildings, weeks, System.currentTimeMillis())
            snapshots.save(KEY_CLASSROOM_META, encodeClassroomMeta(meta))
            _state.update {
                it.copy(classroomMeta = meta, classroomBusy = false, classroomError = null, classroomAuthRequired = false)
            }
        } catch (e: Exception) {
            _state.update {
                it.copy(classroomBusy = false, classroomError = "空闲教室字典获取失败：${e.message ?: "请检查网络"}")
            }
        }
    }

    suspend fun queryFreeClassrooms(campus: String, building: String, dateIso: String, force: Boolean = false) = withContext(Dispatchers.IO) {
        val meta = _state.value.classroomMeta ?: return@withContext
        val token = vault.read(Vault.KEY_CLASSROOM_TOKEN).orEmpty()
        if (token.isBlank()) {
            _state.update { it.copy(classroomAuthRequired = true, classroomError = "需先通过统一身份认证获取空闲教室令牌") }
            return@withContext
        }
        val cacheKey = "classroom:day:$campus|$building|$dateIso"
        if (!force) {
            snapshots.load(cacheKey)?.let(::decodeClassroomDay)?.let { cached ->
                _state.update { it.copy(classroomDay = cached) }
            }
        }
        val weekTuple = ClassroomParser.findWeekForDate(meta.weeks, dateIso) ?: return@withContext
        val (weekObj, weekday, _) = weekTuple
        val reqId = ++classroomReqSeq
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
            snapshots.save(cacheKey, encodeClassroomDay(result))
            if (reqId != classroomReqSeq) return@withContext
            _state.update { it.copy(classroomDay = result, classroomBusy = false, classroomError = null) }
        } catch (_: SecurityException) {
            if (reqId != classroomReqSeq) return@withContext
            vault.write(Vault.KEY_CLASSROOM_TOKEN, null)
            _state.update { it.copy(classroomBusy = false, classroomAuthRequired = true, classroomError = "空闲教室令牌已过期，请重新认证") }
        } catch (e: Exception) {
            if (reqId != classroomReqSeq) return@withContext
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
        snapshots.remove(KEY_CLASSROOM_META)
        _state.update {
            it.copy(
                courses = CourseTableData(),
                exams = ExamTableData(),
                chaoxing = ChaoxingDashboardData(),
                classroomMeta = null,
                classroomDay = null,
            )
        }
    }

    /**
     * 仅退出学习通：清除 `*.chaoxing.com` Cookie、学习通凭据与本地任务缓存，
     * 教务/电费登录态完整保留（参考端「退出学习通」语义）。
     */
    suspend fun logoutChaoxing() = withContext(Dispatchers.IO) {
        http.cookieJar.clearHostSuffix("chaoxing.com")
        vault.write(Vault.KEY_CX_USER, null)
        vault.write(Vault.KEY_CX_PASS, null)
        snapshots.remove(KEY_CHAOXING)
        _state.update {
            it.copy(chaoxing = ChaoxingDashboardData(), chaoxingBusy = false, chaoxingError = null)
        }
    }

    suspend fun clearAllCampusData() = withContext(Dispatchers.IO) {
        http.cookieJar.clear()
        vault.clearCampusCredentials()
        snapshots.removeCampus()
        prefs.clearManualDoneTodos()
        _state.value = StudyUiState()
    }

    private fun enc(v: String): String = URLEncoder.encode(v, "UTF-8")

    companion object {
        private const val KEY_COURSES = "school:courses"
        private const val KEY_EXAMS = "school:exams"
        private const val KEY_CHAOXING = "chaoxing:dashboard"
        private const val KEY_CLASSROOM_META = "classroom:meta"

        private fun encodeCourses(data: CourseTableData): String = buildJsonObject {
            put("term", data.term)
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

        private fun decodeCourses(raw: String): CourseTableData = runCatching {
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
            )
        }.getOrDefault(CourseTableData())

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

        private fun decodeExams(raw: String): ExamTableData = runCatching {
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
                            },
                        )
                    }
                },
            )
        }.toString()

        private fun decodeChaoxing(raw: String): ChaoxingDashboardData = runCatching {
            val o = Json.parseToJsonElement(raw).jsonObject
            ChaoxingDashboardData(
                loggedIn = o["loggedIn"]?.jsonPrimitive?.contentOrNull == "true",
                fetchedAt = o["fetchedAt"]?.jsonPrimitive?.contentOrNull?.toLongOrNull() ?: 0L,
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
    }
}
