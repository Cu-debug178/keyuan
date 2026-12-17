package cn.edu.haust.campusassistant.feature.study

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import org.jsoup.Jsoup
import java.net.URLEncoder
import java.text.Collator
import java.text.Normalizer
import java.util.Locale
import kotlin.math.ceil
import kotlin.math.roundToInt

data class ChaoxingPageResult<T>(
    val loginRequired: Boolean,
    val recognized: Boolean,
    val items: List<T>,
)

/** 学习通页面结构不符合预期（对应 `chaoxing.ts` 的 `ChaoxingParseError`）。 */
class ChaoxingParseException(message: String) : Exception(message)

/** 学习通登录态失效（对应 `ChaoxingAuthError`）。 */
class ChaoxingAuthException(message: String = "学习通登录已过期") : Exception(message)

internal class ChaoxingRiskException(status: Int) : Exception("学习通请求受限 (HTTP $status)")

/**
 * 超星学习通纯 Kotlin + Jsoup 解析器（作业、考试、课程列表、课堂活动、任务点进度、课程资料、待办优先级、剩余时间）。
 * 与 `harmony/ref-kexiaomiao/apps/web/src/android/lib/chaoxing.ts` 保持一致。
 */
/** 原仓 `localeCompare(..., 'zh-CN')`：材料/文件夹同名排序用中文 Collator，而不是按 Unicode 码位。 */
private val materialNameCollator: Collator = Collator.getInstance(Locale.SIMPLIFIED_CHINESE)

object ChaoxingParser {
    const val ORIGIN = "https://mooc1-api.chaoxing.com"
    const val MOOC1_ORIGIN = "https://mooc1.chaoxing.com"
    const val MOOC2_ORIGIN = "https://mooc2-ans.chaoxing.com"
    const val MOBILE_ORIGIN = "https://mobilelearn.chaoxing.com"
    const val STATS_ORIGIN = "https://stat2-ans.chaoxing.com"
    const val LOGIN_URL = "https://passport2.chaoxing.com/login?fid=&newversion=true&refer=https%3A%2F%2Fi.chaoxing.com"
    const val WORK_URL = "$ORIGIN/work/stu-work"
    const val EXAM_URL = "$ORIGIN/exam-ans/exam/phone/examcode"
    const val EXAM_TABLE_URL = "https://mooc1.chaoxing.com/exam-ans/exam/test/examcode/examlist?edition=1&nohead=0&fid="
    const val COURSES_JSON_URL = "$ORIGIN/mycourse/backclazzdata?view=json&rss=1"
    const val COURSES_JSON_FAST_URL = "$ORIGIN/mycourse/backclazzdata?view=json&mcode="
    const val ACTIVITY_LIST_PATH = "/v2/apis/active/student/activelist"
    const val ACTIVITY_PAGE_PATH = "/widget/pcpick/stu/index"
    const val MATERIALS_PATH = "/mooc2-ans/coursedata/stu-datalist"
    const val MATERIAL_DOWNLOAD_PATH = "/coursedata/downloadData"
    const val STAT_INDEX_PATH = "/study-data/index"
    const val STAT_JOB_PATH = "/stat2/study-data/job"

    private val LOGIN_BODY_RE = Regex("登录学习通|学习通登录|超星(?:用户)?登录|超星通行证|请先登录|登录后(?:查看|访问)|登录(?:已)?过期|请重新登录|手机号/超星号")
    private val LOGIN_PAGE_RE = Regex("请先登录|登录已过期|请重新登录|超星通行证")
    private val LOGIN_MESSAGE_RE = Regex("请先登录|登录已过期|请重新登录|未登录")
    private val EXPIRED_RE = Regex("已过期|已截止|已结束|超时|逾期|无法提交|不能提交")
    private val UNCOMMITTED_RE = Regex("未交|待提交|待完成|未完成|重做")
    private val FINISHED_EXAM_RE = Regex("已完成|待批阅|已提交|已批阅")
    private val SUBMITTED_WORK_RE = Regex("已提交|已完成|待批阅|已批阅|已互评")

    /** 活动类型码 → 中文名（`chaoxing.ts:748-762`）。 */
    val ACTIVITY_TYPES: Map<String, String> = mapOf(
        "2" to "签到",
        "4" to "抢答",
        "5" to "主题讨论",
        "11" to "选人",
        "14" to "问卷",
        "17" to "直播",
        "35" to "分组任务",
        "42" to "随堂测验",
        "43" to "投票",
        "45" to "通知",
        "48" to "资料",
        "57" to "测验",
        "77" to "练习",
    )

    private val NON_TASK_ACTIVITY_CODES = setOf("2", "4", "11", "17", "43", "45", "48")
    private val NON_TASK_ACTIVITY_LABELS = setOf("签到", "抢答", "选人", "直播", "投票", "通知", "资料")

    private fun norm(s: String?): String = s.orEmpty().replace(Regex("\\s+"), " ").trim()

    private fun field(v: Any?): String = when (v) {
        is String -> v.trim()
        is Number -> v.toString()
        else -> ""
    }

    fun isLoginUrl(url: String): Boolean {
        val parsed = url.toHttpUrlOrNull() ?: return false
        return parsed.host.equals("passport2.chaoxing.com", ignoreCase = true)
    }

    fun isLoginMessage(text: String): Boolean = LOGIN_MESSAGE_RE.containsMatchIn(text)

    private fun resolveChaoxingUrl(raw: String, base: String): Pair<String, Map<String, String>> {
        val baseUrl = base.toHttpUrlOrNull() ?: return "" to emptyMap()
        val resolved = baseUrl.resolve(raw.trim()) ?: return "" to emptyMap()
        if (!resolved.host.endsWith(".chaoxing.com", ignoreCase = true) && !resolved.host.equals("chaoxing.com", ignoreCase = true)) {
            return "" to emptyMap()
        }
        val https = resolved.newBuilder().scheme("https").build()
        val params = buildMap {
            for (i in 0 until https.querySize) {
                put(https.queryParameterName(i), https.queryParameterValue(i).orEmpty())
            }
        }
        return https.toString() to params
    }

    fun buildTodos(
        works: List<ChaoxingWork>,
        exams: List<ChaoxingExam>,
        ignoredCourses: Collection<String> = emptySet(),
        now: Long = System.currentTimeMillis(),
    ): List<ChaoxingTodo> {
        val ignored = ignoredCourses.map(::normalizeCourseName).filter { it.isNotEmpty() }
        fun isIgnored(course: String): Boolean {
            val n = normalizeCourseName(course)
            if (n.isEmpty()) return false
            return ignored.any { entry -> courseNameMatches(entry, n) }
        }

        val workTodos = works
            .filter { it.uncommitted && !isWorkExpired(it) && !isIgnored(it.course) }
            .map { w ->
                val mins = parseLeftTimeMinutes(w.leftTime)
                ChaoxingTodo(
                    key = workKey(w),
                    kind = "work",
                    title = w.title,
                    course = w.course,
                    status = w.status,
                    timeText = w.leftTime,
                    minutesLeft = mins,
                    urgent = mins != null && mins <= 24 * 60,
                    url = w.url,
                    courseId = w.courseId,
                )
            }
        val examTodos = exams
            .filter { !it.finished && !ChaoxingRules.isExamExpired(it, now) && !isIgnored(it.course) }
            .map { e ->
                var mins = parseLeftTimeMinutes(e.timeLeft)
                if (mins == null) {
                    val window = ChaoxingRules.parseExamWindow(e.timeLeft)
                    if (window != null) {
                        mins = if (now < window.startMs) {
                            ceil((window.startMs - now) / 60_000.0).toInt().coerceAtLeast(1)
                        } else if (window.endMs != null) {
                            ceil((window.endMs - now) / 60_000.0).toInt().coerceAtLeast(0)
                        } else {
                            null
                        }
                    }
                }
                ChaoxingTodo(
                    key = examKey(e),
                    kind = "exam",
                    title = e.title,
                    course = e.course,
                    status = e.status,
                    timeText = e.timeLeft,
                    minutesLeft = mins,
                    urgent = mins != null && mins <= 24 * 60,
                    url = e.url,
                    courseId = e.courseId,
                )
            }
        return (workTodos + examTodos).sortedBy { it.minutesLeft ?: Int.MAX_VALUE }
    }

    fun parseWorkListHtml(html: String, url: String = WORK_URL): ChaoxingPageResult<ChaoxingWork> {
        val doc = Jsoup.parse(html, ORIGIN)
        val body = norm(doc.body()?.text())
        val hasPwd = doc.selectFirst("input[type=password]") != null
        val login = LOGIN_BODY_RE.containsMatchIn(body) || (doc.title().contains("登录") && hasPwd) || isLoginUrl(url)
        val empty = Regex("(?:暂无|没有)(?:相关|待交|未完成|任何|待提交)?作业|暂无数据").containsMatchIn(body)
        val lists = doc.select("ul.nav")
        val list = lists.firstOrNull { it.selectFirst("li[data], li[data-url], [role=option], .ks_state") != null } ?: lists.firstOrNull()
        val rows = list?.children()?.filter { row ->
            row.hasAttr("data") || row.hasAttr("data-url") ||
                row.selectFirst("[role=option], .ks_state") != null ||
                (norm(row.text()).isNotEmpty() && !row.hasClass("loading") && !row.hasClass("loadmore") && !row.hasClass("placeholder") && !row.hasClass("empty") && !row.hasClass("no-data") && !row.hasClass("nodata") && !row.hasClass("zw_box") && !row.hasClass("empty-box"))
        }.orEmpty()
        val items = mutableListOf<ChaoxingWork>()

        for (row in rows) {
            val rawHref = row.attr("data").ifBlank { row.attr("data-url") }
                .ifBlank { row.selectFirst("a[href]")?.attr("href").orEmpty() }.trim()
            val (href, params) = if (rawHref.isNotBlank()) resolveChaoxingUrl(rawHref, ORIGIN) else "" to emptyMap()
            val courseId = params["courseId"].orEmpty().ifBlank { params["courseid"].orEmpty() }
            val id = params["taskrefId"].orEmpty().ifBlank { params["workId"].orEmpty() }
            val option = row.selectFirst("div[role=option]") ?: row
            val title = norm(option.selectFirst("p")?.text())
                .ifBlank { norm(option.selectFirst(".tit")?.text()) }
                .ifBlank { norm(option.selectFirst("h3")?.text()) }
            if (title.isBlank() || (rawHref.isBlank() && option === row && option.selectFirst("span") == null)) continue

            val spans = option.select("span")
            val stateEl = option.selectFirst("span.status, span[class*=status]") ?: spans.getOrNull(0)
            val statusRaw = norm(stateEl?.text())
            val cls = stateEl?.className().orEmpty()
            val course = norm(option.selectFirst("span:nth-of-type(2)")?.text())
            val leftTime = norm(option.selectFirst(".fr")?.text()).ifBlank { norm(option.selectFirst(".time")?.text()) }

            val expired = EXPIRED_RE.containsMatchIn("$statusRaw $leftTime") ||
                Regex("expired|overdue|timeout", RegexOption.IGNORE_CASE).containsMatchIn("$cls ${row.className()}")
            val uncommitted = !SUBMITTED_WORK_RE.containsMatchIn(statusRaw) &&
                (cls.contains("status") || UNCOMMITTED_RE.containsMatchIn(statusRaw))
            val clazzId = params["clazzId"].orEmpty().ifBlank { params["classId"].orEmpty() }

            items.add(
                ChaoxingWork(
                    title = title,
                    courseId = courseId,
                    workId = id,
                    clazzId = clazzId,
                    url = href.ifBlank { WORK_URL },
                    status = statusRaw.ifBlank { if (expired) "已过期" else if (uncommitted) "待提交" else "已提交" },
                    uncommitted = uncommitted,
                    expired = expired,
                    course = course,
                    leftTime = leftTime,
                ),
            )
        }
        val recognized = if (rows.isNotEmpty()) items.size == rows.size else empty
        return ChaoxingPageResult(loginRequired = login, recognized = recognized, items = items)
    }

    fun parseExamListHtml(html: String, url: String = EXAM_URL): ChaoxingPageResult<ChaoxingExam> {
        val doc = Jsoup.parse(html, ORIGIN)
        val body = norm(doc.body()?.text())
        val hasPwd = doc.selectFirst("input[type=password]") != null
        val login = LOGIN_BODY_RE.containsMatchIn(body) || (doc.title().contains("登录") && hasPwd) || isLoginUrl(url)
        val empty = Regex("(?:暂无|没有|无)(?:相关|未完成|进行中|任何)?(?:考试|记录)|暂无数据|空空如也|当前无考试").containsMatchIn(body)
        val lists = doc.select("ul.ks_list")
        val list = lists.firstOrNull { it.selectFirst("li[data], li[data-url], [role=option], .ks_state") != null } ?: lists.firstOrNull()
        val rows = list?.children()?.filter { row ->
            row.hasAttr("data") || row.hasAttr("data-url") ||
                row.selectFirst("[role=option], .ks_state") != null ||
                (norm(row.text()).isNotEmpty() && !row.hasClass("loading") && !row.hasClass("loadmore") && !row.hasClass("placeholder") && !row.hasClass("empty") && !row.hasClass("no-data") && !row.hasClass("nodata") && !row.hasClass("zw_box") && !row.hasClass("empty-box"))
        }.orEmpty()
        val items = mutableListOf<ChaoxingExam>()

        for (row in rows) {
            val rawHref = row.attr("data").ifBlank { row.attr("data-url") }
                .ifBlank { row.selectFirst("a[href]")?.attr("href").orEmpty() }.trim()
            val (href, params) = if (rawHref.isNotBlank()) resolveChaoxingUrl(rawHref, ORIGIN) else "" to emptyMap()
            val title = norm(row.selectFirst("dl > dt")?.text())
                .ifBlank { norm(row.selectFirst("p")?.text()) }
                .ifBlank { norm(row.selectFirst(".tit")?.text()) }
            if (title.isBlank() || (rawHref.isBlank() && row.selectFirst("dl, .ks_state, .status") == null)) continue

            val statusRaw = norm(row.selectFirst("span.ks_state")?.text()).ifBlank { norm(row.selectFirst(".status")?.text()) }
            val imgSrc = row.selectFirst("div.ks_pic > img")?.attr("src").orEmpty()
            val finished = FINISHED_EXAM_RE.containsMatchIn(statusRaw)
            val expired = imgSrc.contains("ks_02") || Regex("已过期|已结束").containsMatchIn(statusRaw)
            val examId = params["taskrefId"].orEmpty().ifBlank { params["examId"].orEmpty() }
            val classId = params["classId"].orEmpty().ifBlank { params["clazzId"].orEmpty() }
            val course = row.attr("data-course-name").ifBlank { norm(row.selectFirst(".course-name")?.text()) }
                .ifBlank { params["courseName"].orEmpty() }
            val timeLeft = norm(row.selectFirst("dl > dd")?.text()).ifBlank { norm(row.selectFirst(".fr")?.text()) }

            items.add(
                ChaoxingExam(
                    title = title,
                    courseId = params["courseId"].orEmpty(),
                    examId = examId,
                    classId = classId,
                    url = href.ifBlank { EXAM_URL },
                    status = statusRaw.ifBlank { if (finished) "已完成" else if (expired) "已过期" else "进行中" },
                    finished = finished,
                    expired = expired,
                    course = course,
                    timeLeft = timeLeft,
                ),
            )
        }
        val recognized = if (rows.isNotEmpty()) items.size == rows.size else (empty || list != null)
        return ChaoxingPageResult(loginRequired = login, recognized = recognized, items = items)
    }

    /**
     * D12：考试列表表格页（`EXAM_TABLE_URL`，`chaoxing.ts:416-452` 的 `readExamTable`）。
     *
     * 9 列：`[0]序号 [1]标题 [2]剩余时间 [3]. [4]考试状态 [5]作答状态 [6]. [7]. [8]操作`；
     * 第 9 列 `onclick="go('/exam-ans/...?...')"` 里的 `refer` 参数携带着 examId/courseId/classId。
     * 只在 examlist 出现的考试往往没有进入 `EXAM_URL` 的手机版列表，故必须与主列表 `mergeExams` 合并。
     */
    fun parseExamTableHtml(html: String, url: String = EXAM_TABLE_URL): ChaoxingPageResult<ChaoxingExam> {
        val doc = Jsoup.parse(html, MOOC1_ORIGIN)
        val body = norm(doc.body()?.text())
        val hasPwd = doc.selectFirst("input[type=password]") != null
        val login = LOGIN_BODY_RE.containsMatchIn(body) || (doc.title().contains("登录") && hasPwd) || isLoginUrl(url)
        val empty = Regex("(?:暂无|没有|无)(?:相关|未完成|进行中|任何)?(?:考试|记录)|暂无数据|空空如也|当前无考试").containsMatchIn(body)
        val baseUrl = url.toHttpUrlOrNull() ?: EXAM_TABLE_URL.toHttpUrlOrNull()
        val table = doc.selectFirst("table.dataTable")
        val rawRows = table?.select("tr.dataTr").orEmpty()
        val rows = rawRows.filterNot { row ->
            val cells = row.select("td")
            cells.size == 1 && Regex("(?:暂无|没有|无)(?:相关|未完成|任何)?(?:考试|数据|记录)").containsMatchIn(norm(row.text()))
        }
        val items = mutableListOf<ChaoxingExam>()

        for (row in rows) {
            val cells = row.select("td")
            if (cells.size < 6) continue
            val title = norm(cells[1].text())
            if (title.isBlank()) continue
            val examStatus = norm(cells[4].text())
            val answerStatus = norm(cells[5].text())
            val lastCell = cells.lastOrNull() ?: continue
            val onclickEl = lastCell.selectFirst("[onclick]") ?: lastCell
            val onclick = onclickEl.attr("onclick")
            val raw = Regex("\\bgo\\(\\s*(['\"])(.*?)\\1\\s*\\)").find(onclick)?.groupValues?.getOrNull(2).orEmpty()

            var targetUrl = url
            var params: Map<String, String> = emptyMap()
            var refer: Map<String, String> = emptyMap()
            runCatching {
                val base = baseUrl!!
                val target = if (raw.isNotBlank()) base.resolve(raw) else base
                if (target != null && target.host.endsWith(".chaoxing.com", ignoreCase = true) && target.username.isEmpty() && target.password.isEmpty()) {
                    val https = target.newBuilder().scheme("https").build()
                    targetUrl = https.toString()
                    params = buildMap {
                        for (i in 0 until https.querySize) put(https.queryParameterName(i), https.queryParameterValue(i).orEmpty())
                    }
                    val referUrl = base.resolve(params["refer"].orEmpty().ifBlank { "/" })
                    if (referUrl != null) {
                        refer = buildMap {
                            for (i in 0 until referUrl.querySize) put(referUrl.queryParameterName(i), referUrl.queryParameterValue(i).orEmpty())
                        }
                    }
                }
            }
            fun param(vararg names: String): String =
                names.firstNotNullOfOrNull { name -> refer[name]?.takeIf { it.isNotBlank() } ?: params[name]?.takeIf { it.isNotBlank() } }.orEmpty()

            val finished = FINISHED_EXAM_RE.containsMatchIn(answerStatus)
            val expired = Regex("已结束|已过期").containsMatchIn(examStatus)
            items.add(
                ChaoxingExam(
                    title = title,
                    courseId = param("courseId", "courseid", "moocId"),
                    examId = param("examId"),
                    classId = param("classId", "clazzId", "clazzid"),
                    url = targetUrl,
                    status = answerStatus.ifBlank { examStatus },
                    finished = finished,
                    expired = expired,
                    course = row.attr("data-course-name").ifBlank { param("courseName") },
                    timeLeft = norm(cells[2].text()),
                ),
            )
        }
        val recognized = if (rows.isNotEmpty()) items.size == rows.size else (empty || table != null)
        return ChaoxingPageResult(loginRequired = login, recognized = recognized, items = items)
    }

    fun parseCourseListJson(rawJson: String): List<ChaoxingCourse> {
        val root = runCatching { Json.parseToJsonElement(rawJson).jsonObject }.getOrNull() ?: return emptyList()
        return parseCourseList(root)
    }

    internal fun readCourseList(rawJson: String): List<ChaoxingCourse> {
        val root = readJsonObject(rawJson) ?: throw ChaoxingParseException("无法识别学习通课程列表")
        val channels = root["channelList"] as? JsonArray ?: throw ChaoxingParseException("缺少学习通课程列表")
        val courses = parseCourseList(root)
        if (root["success"] == JsonPrimitive(false) || (courses.isEmpty() && channels.any(::isCourseChannel))) {
            throw ChaoxingParseException("无法识别学习通课程列表")
        }
        return courses
    }

    internal fun readJsonObject(rawJson: String): JsonObject? {
        return (readJson(rawJson) as? JsonObject)
    }

    private fun readJson(rawJson: String): JsonElement {
        val raw = runCatching { Json.parseToJsonElement(rawJson) }.getOrElse {
            if (LOGIN_PAGE_RE.containsMatchIn(rawJson)) throw ChaoxingAuthException()
            throw ChaoxingParseException("无法识别学习通 JSON 响应")
        }
        val root = raw as? JsonObject
        if (root != null && isLoginMessage(root.str("msg") ?: root.str("message").orEmpty())) {
            throw ChaoxingAuthException()
        }
        return raw
    }

    private fun isCourseChannel(channel: JsonElement): Boolean =
        (channel as? JsonObject)?.get("cataid") == JsonPrimitive("100000002")

    private fun parseCourseList(root: JsonObject): List<ChaoxingCourse> {
        val channels = root["channelList"] as? JsonArray ?: return emptyList()
        val out = LinkedHashMap<String, ChaoxingCourse>()
        for (ch in channels) {
            val chObj = ch as? JsonObject ?: continue
            if (!isCourseChannel(chObj)) continue
            val content = chObj["content"] as? JsonObject ?: continue
            val courseData = (content["course"] as? JsonObject)?.get("data") as? JsonArray ?: continue
            val clazz = ((content["clazz"] as? JsonObject)?.get("data") as? JsonArray)?.firstOrNull() as? JsonObject
            val clazzId = clazz?.get("id")?.jsonPrimitive?.contentOrNull
                ?: content["clazzId"]?.jsonPrimitive?.contentOrNull
                ?: content["id"]?.jsonPrimitive?.contentOrNull
                ?: chObj["key"]?.jsonPrimitive?.contentOrNull
                ?: ""
            for (el in courseData) {
                val item = el as? JsonObject ?: continue
                val courseId = item["id"]?.jsonPrimitive?.contentOrNull
                    ?: item["courseId"]?.jsonPrimitive?.contentOrNull
                    ?: ""
                val altName = item["courseName"]?.jsonPrimitive?.contentOrNull.orEmpty().trim()
                val fullName = item["fullCourseName"]?.jsonPrimitive?.contentOrNull.orEmpty().trim()
                val name = item["name"]?.jsonPrimitive?.contentOrNull.orEmpty().trim()
                    .ifBlank { altName }
                    .ifBlank { fullName }
                if (courseId.isBlank() || clazzId.isBlank() || name.isBlank()) continue
                val key = "${courseId}_$clazzId"
                if (key !in out) {
                    val alias = listOf(fullName, altName).firstOrNull { it.isNotEmpty() && it != name }.orEmpty()
                    out[key] = ChaoxingCourse(
                        courseId = courseId,
                        clazzId = clazzId,
                        courseName = name,
                        fullCourseName = alias,
                        cpi = content["cpi"]?.jsonPrimitive?.contentOrNull
                            ?: clazz?.get("cpi")?.jsonPrimitive?.contentOrNull
                            ?: item["cpi"]?.jsonPrimitive?.contentOrNull
                            ?: "",
                        teacherName = item["teacherfactor"]?.jsonPrimitive?.contentOrNull
                            ?: item["teacherName"]?.jsonPrimitive?.contentOrNull
                            ?: "",
                        enc = content["enc"]?.jsonPrimitive?.contentOrNull
                            ?: clazz?.get("enc")?.jsonPrimitive?.contentOrNull
                            ?: item["enc"]?.jsonPrimitive?.contentOrNull
                            ?: "",
                        pEnc = content["pEnc"]?.jsonPrimitive?.contentOrNull
                            ?: clazz?.get("pEnc")?.jsonPrimitive?.contentOrNull
                            ?: item["pEnc"]?.jsonPrimitive?.contentOrNull
                            ?: "",
                    )
                }
            }
        }
        return out.values.toList()
    }

    /**
     * 合并两个考试列表：主列表（手机版 `EXAM_URL`）优先，表格页（`EXAM_TABLE_URL`）补齐缺项。
     * key = `examId`，缺省 `title`；重复项合并 `course/courseId/classId`，
     * 仅当主项 url 还是默认 `EXAM_URL`（说明它没有自己的链接）时才用副项 url（`chaoxing.ts:17-31`）。
     */
    fun mergeExams(primary: List<ChaoxingExam>, secondary: List<ChaoxingExam>): List<ChaoxingExam> {
        val map = LinkedHashMap<String, ChaoxingExam>()
        for (exam in primary + secondary) {
            val key = exam.examId.ifBlank { exam.title }
            val prev = map[key]
            map[key] = if (prev == null) {
                exam
            } else {
                prev.copy(
                    course = prev.course.ifBlank { exam.course },
                    courseId = prev.courseId.ifBlank { exam.courseId },
                    classId = prev.classId.ifBlank { exam.classId },
                    url = if (prev.url == EXAM_URL) exam.url else prev.url,
                )
            }
        }
        return map.values.toList()
    }

    /** P0-4：汇总三路同步结果，单路失败用缓存补全，双路失败禁止覆盖本地缓存（`chaoxing.ts:632-648` / `api.ts:1925-1948`）。 */
    data class DashboardResolution(
        val data: ChaoxingDashboardData,
        val shouldPersist: Boolean,
        val userErrorMessage: String?,
    )

    fun resolveDashboardOutcome(
        works: List<ChaoxingWork>,
        exams: List<ChaoxingExam>,
        courses: List<ChaoxingCourse>,
        workOk: Boolean,
        workHttpOk: Boolean,
        workRecognized: Boolean,
        examsOk: Boolean,
        examAnyHttpOk: Boolean,
        examAnyUnrecognized: Boolean,
        cached: ChaoxingDashboardData,
        now: Long = System.currentTimeMillis(),
    ): DashboardResolution {
        val hasCache = cached.fetchedAt > 0L || cached.works.isNotEmpty() || cached.exams.isNotEmpty() || cached.courses.isNotEmpty()
        if (!workOk && !examsOk) {
            val parseFailure = (workHttpOk && !workRecognized) || examAnyUnrecognized
            val errKind = if (parseFailure) "parse" else "network"
            val recovery = if (errKind == "network") {
                ChaoxingRecoveryInfo(state = "retryable", message = "学习通网络请求失败，当前显示上次缓存")
            } else {
                null
            }
            val data = if (hasCache) {
                cached.copy(
                    failedSection = "",
                    cachedSectionAt = 0L,
                    loggedIn = true,
                    stale = true,
                    authRequired = false,
                    error = errKind,
                    recovery = recovery,
                )
            } else {
                ChaoxingDashboardData(
                    loggedIn = false,
                    authRequired = false,
                    error = errKind,
                    recovery = recovery,
                )
            }
            val msg = if (errKind == "network") "学习通网络请求失败，请稍后重试" else "未能识别学习通页面结构"
            return DashboardResolution(data = data, shouldPersist = false, userErrorMessage = msg)
        }
        val failedSection = when {
            !workOk -> "works"
            !examsOk -> "exams"
            else -> ""
        }
        val partialError = when (failedSection) {
            "works" -> if (workHttpOk && !workRecognized) "parse" else "network"
            "exams" -> if (examAnyHttpOk && examAnyUnrecognized) "parse" else "network"
            else -> null
        }
        val fresh = ChaoxingDashboardData(
            loggedIn = true,
            works = works,
            exams = exams,
            courses = courses.ifEmpty { cached.courses },
            fetchedAt = now,
            error = partialError,
            failedSection = failedSection,
            recovery = null,
        )
        return DashboardResolution(
            data = mergeDashboardCache(fresh, cached),
            shouldPersist = true,
            userErrorMessage = if (failedSection.isNotEmpty()) "部分待办未能更新，已显示上次缓存" else null,
        )
    }

    /** 失败分区沿用上次缓存（`chaoxing.ts:652-658` 的 `mergeDashboardCache`）。 */
    fun mergeDashboardCache(result: ChaoxingDashboardData, cached: ChaoxingDashboardData?): ChaoxingDashboardData {
        val failed = result.failedSection
        if (failed.isBlank() || cached == null) return result
        val cachedAt = if (cached.failedSection == failed) cached.cachedSectionAt else cached.fetchedAt
        if (cachedAt <= 0L) return result
        return when (failed) {
            "works" -> result.copy(works = cached.works, cachedSectionAt = cachedAt, stale = true)
            "exams" -> result.copy(exams = cached.exams, cachedSectionAt = cachedAt, stale = true)
            else -> result
        }
    }

    fun parseLeftTimeMinutes(text: String): Int? {
        val duration = text.replace(Regex("\\s+"), "").replace(Regex("^剩余[：:]?"), "")
        if (duration.isEmpty()) return null
        val m = Regex("^(?:(\\d+)天)?(?:(\\d+)(?:个?小时))?(?:(\\d+)分钟?)?$").matchEntire(duration) ?: return null
        val days = m.groupValues[1].toIntOrNull() ?: 0
        val hours = m.groupValues[2].toIntOrNull() ?: 0
        val mins = m.groupValues[3].toIntOrNull() ?: 0
        return days * 1440 + hours * 60 + mins
    }

    fun isWorkExpired(work: ChaoxingWork): Boolean {
        if (!work.uncommitted) return false
        if (work.expired) return true
        if (EXPIRED_RE.containsMatchIn("${work.status} ${work.leftTime}")) return true
        if (Regex("(?:天|小时|分钟|分)").containsMatchIn(work.leftTime)) {
            val mins = parseLeftTimeMinutes(work.leftTime)
            if (mins != null && mins <= 0) return true
        }
        return false
    }

    fun workKey(work: ChaoxingWork): String =
        "work:${work.courseId}:${work.workId.ifBlank { work.title.trim() }}"

    fun examKey(exam: ChaoxingExam): String =
        "exam:${exam.courseId}:${exam.examId.ifBlank { exam.title.trim() }}"

    fun activityKey(activity: ChaoxingActivity): String =
        "activity:${activity.courseId}:${activity.activeId.ifBlank { activity.title.trim() }}"

    /**
     * 任务稳定身份（`adapters.ts:65-90` taskIdentityKey）：去掉超星会变化的签名查询参数，
     * 排序剩余 query；课程 NFKC+小写+空白折叠；url 为空时退回标题。用于本地手动完成记录对账。
     */
    fun taskIdentityKey(kind: String, course: String, title: String, url: String): String {
        fun normPart(value: String): String = Normalizer.normalize(value, Normalizer.Form.NFKC)
            .trim().lowercase().replace(Regex("\\s+"), " ")
        fun stableUrl(value: String): String {
            if (value.isBlank()) return ""
            val parsed = value.toHttpUrlOrNull() ?: return value.substringBefore('#')
            val builder = parsed.newBuilder()
            val dropped = setOf("enc", "workenc", "openc", "token", "sign", "signature", "timestamp", "_t", "random")
            val kept = (0 until parsed.querySize)
                .map { index -> parsed.queryParameterName(index) to parsed.queryParameterValue(index) }
                .filter { (name, _) -> name.lowercase() !in dropped }
                .sortedBy { it.first }
            builder.query(null)
            kept.forEach { (name, value) -> builder.addQueryParameter(name, value) }
            return builder.build().toString()
        }
        val subject = stableUrl(url).ifBlank { normPart(title) }
        return "${kind}|${normPart(course)}|$subject"
    }

    /** 课程名归一化（`chaoxing.ts:33-34`）：NFKC、去书名号、空白折叠、小写。 */
    fun normalizeCourseName(name: String): String =
        Normalizer.normalize(name, Normalizer.Form.NFKC)
            .replace(Regex("[《》〈〉]"), "")
            .replace(Regex("\\s+"), " ")
            .trim()
            .lowercase()

    private fun courseNamePrefix(name: String): String = name.replace(Regex("\\.{3,}$"), "").trim()

    private fun courseNameMatches(ignored: String, name: String): Boolean {
        if (ignored == name) return true
        val ignoredPrefix = courseNamePrefix(ignored)
        val prefix = courseNamePrefix(name)
        return (ignoredPrefix.isNotEmpty() && ignoredPrefix != ignored && name.startsWith(ignoredPrefix)) ||
            (prefix.isNotEmpty() && prefix != name && ignored.startsWith(prefix))
    }

    /** 按忽略课程过滤（`chaoxing.ts:37-53`）：`getCourse` 返回单个或多个候选名。 */
    fun <T> filterByIgnoredCourses(
        items: List<T>,
        ignoredCourses: Collection<String>,
        getCourse: (T) -> List<String>,
    ): List<T> {
        val ignored = ignoredCourses.map(::normalizeCourseName).filter { it.isNotEmpty() }
        if (ignored.isEmpty()) return items
        return items.filter { item ->
            val names = getCourse(item).map(::normalizeCourseName).filter { it.isNotEmpty() }
            names.none { name -> ignored.any { entry -> courseNameMatches(entry, name) } }
        }
    }

    fun filterWorksByIgnoredCourses(items: List<ChaoxingWork>, ignoredCourses: Collection<String>): List<ChaoxingWork> =
        filterByIgnoredCourses(items, ignoredCourses) { listOf(it.course) }

    fun filterExamsByIgnoredCourses(items: List<ChaoxingExam>, ignoredCourses: Collection<String>): List<ChaoxingExam> =
        filterByIgnoredCourses(items, ignoredCourses) { listOf(it.course) }

    fun filterActivitiesByIgnoredCourses(items: List<ChaoxingActivity>, ignoredCourses: Collection<String>): List<ChaoxingActivity> =
        filterByIgnoredCourses(items, ignoredCourses) { listOf(it.courseName) }

    fun filterProgressByIgnoredCourses(items: List<ChaoxingCourseProgress>, ignoredCourses: Collection<String>): List<ChaoxingCourseProgress> =
        filterByIgnoredCourses(items, ignoredCourses) { listOf(it.courseName) }

    fun filterCoursesByIgnoredCourses(items: List<ChaoxingCourse>, ignoredCourses: Collection<String>): List<ChaoxingCourse> =
        filterByIgnoredCourses(items, ignoredCourses) { listOf(it.courseName, it.fullCourseName) }

    // ── 课堂活动（activelist JSON）───────────────────────────────────────────

    fun activityListUrl(course: ChaoxingCourse, params: Map<String, String> = emptyMap()): String = buildString {
        append(MOBILE_ORIGIN).append(ACTIVITY_LIST_PATH).append("?")
        append("fid=0&courseId=").append(enc(course.courseId))
        append("&classId=").append(enc(course.clazzId))
        append("&showNotStartedActive=0")
        for ((k, v) in params) append('&').append(enc(k)).append('=').append(enc(v))
    }

    fun activityPageUrl(course: ChaoxingCourse): String =
        "$MOBILE_ORIGIN$ACTIVITY_PAGE_PATH?courseId=${enc(course.courseId)}&jclassId=${enc(course.clazzId)}"

    /** 仅允许学习通域名、非 API 路径的 H5 活动地址；否则回退到交互活动页（`chaoxing.ts:785-807`）。 */
    fun sanitizeActivityUrl(rawUrl: String, course: ChaoxingCourse): String {
        val fallback = activityPageUrl(course)
        val candidate = rawUrl.trim()
        if (candidate.isEmpty()) return fallback
        val parsed = MOBILE_ORIGIN.toHttpUrlOrNull()?.resolve(candidate) ?: return fallback
        val hasExplicitPort = Regex("^[a-zA-Z]+://[^/?#]*:[0-9]+").containsMatchIn(candidate)
        val allowed = (parsed.scheme == "https" || parsed.scheme == "http") &&
            parsed.host.endsWith(".chaoxing.com", ignoreCase = true) &&
            !hasExplicitPort &&
            parsed.username.isEmpty() &&
            parsed.password.isEmpty() &&
            !Regex("(?:v\\d+/)?apis?(?:/|$)", RegexOption.IGNORE_CASE).containsMatchIn(parsed.encodedPath)
        if (!allowed) return fallback
        return parsed.newBuilder().scheme("https").build().toString()
    }

    fun isNonTaskActivity(activity: ChaoxingActivity): Boolean = isNonTaskActivity(activity.activeType, activity.type)

    fun isNonTaskActivity(activeType: String, type: String): Boolean {
        val code = activeType.trim()
        if (code.isNotEmpty()) return code in NON_TASK_ACTIVITY_CODES
        return type.trim() in NON_TASK_ACTIVITY_LABELS
    }

    /**
     * 解析课堂活动列表 JSON（`chaoxing.ts:809-833` 的 `readCourseActivities`）。
     * 列表查找顺序：`data.activeList → data.list → data.data → activeList → data → root`；
     * `result=false` / `success=false` / 无数组 / 条目缺 id 或 title → 抛 [ChaoxingParseException]。
     */
    fun parseActivityListJson(rawJson: String, course: ChaoxingCourse): List<ChaoxingActivity> {
        val raw = readJson(rawJson)
        val root = raw as? JsonObject
        if (root?.get("result") == JsonPrimitive(false) || root?.get("success") == JsonPrimitive(false)) {
            throw ChaoxingParseException("课堂活动拒绝返回")
        }
        val data = root?.get("data") as? JsonObject
        val activeList: JsonArray = listOfNotNull(
            data?.get("activeList") as? JsonArray,
            data?.get("list") as? JsonArray,
            data?.get("data") as? JsonArray,
            root?.get("activeList") as? JsonArray,
            root?.get("data") as? JsonArray,
            raw as? JsonArray,
        ).firstOrNull() ?: throw ChaoxingParseException("课堂活动缺少列表")
        val out = mutableListOf<ChaoxingActivity>()
        for (el in activeList) {
            val item = el as? JsonObject ?: throw ChaoxingParseException("课堂活动条目无效")
            val activeId = field(item.str("id") ?: item.str("activeId"))
            val title = field(item.str("nameOne") ?: item.str("name") ?: item.str("title"))
            if (activeId.isEmpty() || title.isEmpty()) throw ChaoxingParseException("课堂活动条目缺少 id/title")
            val statusNum = item.str("status")?.toIntOrNull() ?: 0
            val ongoing = statusNum == 1
            val finished = statusNum == 2
            val activeType = field(item.str("activeType"))
            out.add(
                ChaoxingActivity(
                    activeId = activeId,
                    activeType = activeType,
                    title = title,
                    type = ACTIVITY_TYPES[activeType] ?: "课堂活动",
                    status = when {
                        ongoing -> "进行中"
                        finished -> "已结束"
                        else -> "未开始"
                    },
                    courseName = course.courseName,
                    courseId = course.courseId,
                    clazzId = course.clazzId,
                    ongoing = ongoing,
                    finished = finished,
                    endTime = field(item.str("endTime") ?: item.str("endTimeStamp")),
                    url = sanitizeActivityUrl(field(item.str("url")), course),
                ),
            )
        }
        return out
    }

    private fun JsonObject.str(key: String): String? = runCatching {
        val el = this[key] ?: return null
        el.jsonPrimitive.contentOrNull
    }.getOrNull()

    private fun enc(v: String): String = URLEncoder.encode(v, "UTF-8")

    // ── 任务点进度（study-data）──────────────────────────────────────────────

    data class ProgressPage(
        val counts: Pair<Int, Int>? = null,
        val pEnc: String = "",
    )

    fun progressIndexUrl(course: ChaoxingCourse, includeStuenc: Boolean = true): String {
        val base = "$STATS_ORIGIN$STAT_INDEX_PATH?courseid=${enc(course.courseId)}&clazzid=${enc(course.clazzId)}&cpi=${enc(course.cpi)}&ut=s"
        return if (includeStuenc && course.enc.isNotBlank()) "$base&stuenc=${enc(course.enc)}" else base
    }

    fun progressJobUrl(course: ChaoxingCourse, pEnc: String): String =
        "$STATS_ORIGIN$STAT_JOB_PATH?courseid=${enc(course.courseId)}&clazzid=${enc(course.clazzId)}&cpi=${enc(course.cpi)}&ut=s&pEnc=${enc(pEnc)}"

    /**
     * 解析进度页（`chaoxing.ts:1077-1088` 的 `readProgressPage`）：
     * 先去 script/style 与标签，再匹配「已完成 M / N」或 `pEnc`（input value 优先，其次赋值）。
     */
    fun parseProgressPage(html: String): ProgressPage {
        val text = html
            .replace(Regex("<(script|style)\\b[^>]*>[\\s\\S]*?</\\1>", RegexOption.IGNORE_CASE), "")
            .replace(Regex("<[^>]+>"), "")
            .replace(Regex("&nbsp;|&#160;", RegexOption.IGNORE_CASE), " ")
        if (LOGIN_PAGE_RE.containsMatchIn(text)) throw ChaoxingAuthException()
        val counts = Regex("(?:已完成|任务点完成数)\\s*[：:]?\\s*(\\d+)\\s*(?:个)?\\s*[/／]\\s*(\\d+)").find(text)
        if (counts != null) {
            val a = counts.groupValues[1].toIntOrNull()
            val b = counts.groupValues[2].toIntOrNull()
            if (a != null && b != null) return ProgressPage(counts = a to b)
        }
        val input = Regex(
            "<input\\b(?=[^>]*\\s(?:id|name)\\s*=\\s*(?:\"pEnc\"|'pEnc'|pEnc(?=[\\s>])))[^>]*>",
            RegexOption.IGNORE_CASE,
        ).find(html)?.value.orEmpty()
        val value = Regex("\\svalue\\s*=\\s*(?:\"([^\"]*)\"|'([^']*)'|([^\\s>]+))", RegexOption.IGNORE_CASE).find(input)
        val fromInput = value?.groupValues?.drop(1)?.firstOrNull { it.isNotEmpty() }.orEmpty()
        val assignment = Regex("\\bpEnc['\"]?\\s*[:=]\\s*['\"]([^'\"]+)['\"]").find(html)?.groupValues?.getOrNull(1)
        return ProgressPage(pEnc = fromInput.trim().ifBlank { assignment.orEmpty().trim() })
    }

    /** 解析 `stat2/study-data/job` JSON，仅当 `status` 真且 `data` 存在时返回 `[job, publishJobNum]`。 */
    fun parseJobCounts(rawJson: String): Pair<Int, Int>? {
        val root = readJsonObject(rawJson) ?: return null
        val status = root["status"]
        if (status == null || status == JsonNull ||
            status == JsonPrimitive(false) || status == JsonPrimitive(0) || status == JsonPrimitive("")) return null
        val data = root["data"] as? JsonObject ?: return null
        val job = data["job"]?.jsonPrimitive?.contentOrNull?.toIntOrNull() ?: return null
        val publish = data["publishJobNum"]?.jsonPrimitive?.contentOrNull?.toIntOrNull() ?: return null
        return job to publish
    }

    /** `normalizeProgress`（`chaoxing.ts:889-901`）：数量必须非负且 completed ≤ total。 */
    fun normalizeProgress(course: ChaoxingCourse, url: String, counts: Pair<Int, Int>?): ChaoxingCourseProgress {
        val (completed, total) = counts ?: throw ChaoxingParseException("缺少任务点计数")
        if (completed < 0 || total < 0 || completed > total) throw ChaoxingParseException("任务点计数无效")
        val percent = if (total > 0) (completed * 100.0 / total).roundToInt() else null
        return ChaoxingCourseProgress(
            courseId = course.courseId,
            clazzId = course.clazzId,
            courseName = course.courseName,
            teacherName = course.teacherName,
            completedTasks = completed,
            totalTasks = total,
            percent = percent,
            url = url,
        )
    }

    // ── 课程资料（stu-datalist）───────────────────────────────────────────────

    fun courseMaterialsUrl(course: ChaoxingCourse, folderId: String = "", folderEnc: String = ""): String = buildString {
        append(MOOC2_ORIGIN).append(MATERIALS_PATH).append("?")
        append("courseid=").append(enc(course.courseId))
        append("&clazzid=").append(enc(course.clazzId))
        append("&cpi=").append(enc(course.cpi))
        append("&ut=s")
        if (folderId.isNotBlank()) append("&dataId=").append(enc(folderId))
        if (folderEnc.isNotBlank()) append("&enc=").append(enc(folderEnc))
    }

    fun courseMaterialDownloadUrl(course: ChaoxingCourse, dataId: String): String =
        "$MOOC1_ORIGIN$MATERIAL_DOWNLOAD_PATH?dataId=${enc(dataId)}&classId=${enc(course.clazzId)}&cpi=${enc(course.cpi)}&courseId=${enc(course.courseId)}&ut=s"

    /** 归一化「学习通课程名 ↔ 教务课表课程名」用的装饰词（`chaoxing.ts:1133-1143`）。 */
    fun stripCourseTermDecorations(name: String): String =
        Normalizer.normalize(name, Normalizer.Form.NFKC)
            .replace(Regex("[《》〈〉【】\\[\\]()（）]"), " ")
            .replace(Regex("\\b20\\d{2}\\s*[-—~]\\s*20\\d{2}\\s*[-—]?\\s*[12]\\b"), " ")
            .replace(Regex("\\b20\\d{2}级\\b"), " ")
            .replace(Regex("(?:第?[一二三四1234]学期|上学期|下学期|秋季|春季)"), " ")
            .replace(Regex("[\\s·\\-_—]+"), "")
            .trim()
            .lowercase()

    fun matchCourseToTimetable(chaoxingName: String, timetableNames: List<String>): Boolean {
        val target = stripCourseTermDecorations(chaoxingName)
        if (target.length < 2) return false
        for (raw in timetableNames) {
            val candidate = stripCourseTermDecorations(raw)
            if (candidate.length < 2) continue
            if (target == candidate) return true
            if (target.length >= 3 && candidate.length >= 3 && (target.contains(candidate) || candidate.contains(target))) {
                return true
            }
        }
        return false
    }

    data class MaterialsPage(
        val items: List<ChaoxingCourseMaterialItem>,
        val recognized: Boolean,
    )

    private fun decodeBasicHtml(text: String): String = text
        .replace(Regex("&nbsp;|&#160;", RegexOption.IGNORE_CASE), " ")
        .replace(Regex("&amp;", RegexOption.IGNORE_CASE), "&")
        .replace(Regex("&lt;", RegexOption.IGNORE_CASE), "<")
        .replace(Regex("&gt;", RegexOption.IGNORE_CASE), ">")
        .replace(Regex("&quot;", RegexOption.IGNORE_CASE), "\"")
        .replace(Regex("&#39;", RegexOption.IGNORE_CASE), "'")
        .replace(Regex("\\s+"), " ")
        .trim()

    private fun stripTags(html: String): String = decodeBasicHtml(
        html
            .replace(Regex("<(script|style)\\b[^>]*>[\\s\\S]*?</\\1>", RegexOption.IGNORE_CASE), "")
            .replace(Regex("<[^>]+>"), " "),
    )

    private fun extractFileExt(name: String): String =
        Regex("\\.([a-z0-9]{1,8})$", RegexOption.IGNORE_CASE).find(name.trim())?.groupValues?.getOrNull(1)?.lowercase().orEmpty()

    private fun attrVal(tag: String, attr: String): String {
        val m = Regex("\\b${Regex.escape(attr)}\\s*=\\s*(?:\"([^\"]*)\"|'([^']*)'|([^\\s>]+))", RegexOption.IGNORE_CASE).find(tag)
        return decodeBasicHtml(m?.groupValues?.drop(1)?.firstOrNull { it.isNotEmpty() }.orEmpty())
    }

    private fun extractBalancedBlock(html: String, openIndex: Int, tagName: String): String {
        val tagRe = Regex("<(/?)${Regex.escape(tagName)}\\b[^>]*>", RegexOption.IGNORE_CASE)
        var depth = 0
        var m = tagRe.find(html, openIndex)
        while (m != null) {
            if (m.groupValues[1] == "/") {
                depth -= 1
                if (depth <= 0) return html.substring(openIndex, m.range.last + 1)
            } else if (!m.value.endsWith("/>")) {
                depth += 1
            }
            if (m.range.first - openIndex > 20000) break
            m = tagRe.find(html, m.range.last + 1)
        }
        return html.substring(openIndex, minOf(html.length, openIndex + 4000))
    }

    /**
     * 解析课程资料页（`chaoxing.ts:1231-1423` 的 `parseChaoxingMaterialsPage`）：
     * ① JSON 直返兼容；② 通道 1：带 `dataBody_td` / `dataid` / `objectid` / `id="data_*"` 的行容器；
     * ③ 通道 2：通用扫描 `toOpen(...)` / `openFolder(...)` / `downloadData` / `objectid=` 交互元素。
     */
    fun parseMaterialsPage(
        html: String,
        course: ChaoxingCourse,
    ): MaterialsPage {
        val trimmed = html.trim()
        if (trimmed.startsWith("{") || trimmed.startsWith("[")) {
            runCatching { parseMaterialsJson(trimmed, course) }.getOrNull()?.let {
                return MaterialsPage(it, recognized = true)
            }
        }
        val plain = stripTags(html)
        if (LOGIN_PAGE_RE.containsMatchIn(plain) && !Regex("dataid|stu-datalist|coursedata|dataBody|toOpen", RegexOption.IGNORE_CASE).containsMatchIn(html)) {
            throw ChaoxingAuthException()
        }
        val items = mutableListOf<ChaoxingCourseMaterialItem>()
        val seen = HashSet<String>()
        fun push(item: ChaoxingCourseMaterialItem) {
            val key = "${if (item.kind == "folder") "d" else "f"}:${item.dataId}:${item.name}"
            if (seen.add(key)) items.add(item)
        }

        // 通道 1
        val rowOpenRe = Regex(
            "<(div|tr|li)\\b([^>]*(?:\\bdataBody_td\\b|\\b(?:dataid|data-id|objectid|data-objectid)\\s*=|\\bid\\s*=\\s*[\"']data_?\\d+)[^>]*)>",
            RegexOption.IGNORE_CASE,
        )
        for (match in rowOpenRe.findAll(html)) {
            val tagName = match.groupValues[1].lowercase()
            val attrs = match.groupValues[2]
            val block = extractBalancedBlock(html, match.range.first, tagName)
            val inner = block.removePrefix(match.value)
            val dataId = attrVal(attrs, "dataid")
                .ifBlank { attrVal(attrs, "data-id") }
                .ifBlank { attrVal(attrs, "id").replace(Regex("^data_?", RegexOption.IGNORE_CASE), "") }
                .ifBlank { Regex("\\b(?:dataid|data-id)\\s*=\\s*['\"]?([0-9a-zA-Z_-]{3,})").find(inner)?.groupValues?.getOrNull(1).orEmpty() }
                .ifBlank { Regex("\\b(?:toOpen|downloadData|openFolder|toFolder)\\s*\\(\\s*['\"]?([0-9a-zA-Z_-]{3,})").find(inner)?.groupValues?.getOrNull(1).orEmpty() }
            val objectId = attrVal(attrs, "objectid")
                .ifBlank { attrVal(attrs, "data-objectid") }
                .ifBlank { Regex("\\bobjectid\\s*=\\s*['\"]?([a-f0-9]{16,40})", RegexOption.IGNORE_CASE).find(inner)?.groupValues?.getOrNull(1).orEmpty() }
            val rawType = attrVal(attrs, "type")
                .ifBlank { attrVal(attrs, "data-type") }
                .ifBlank { attrVal(attrs, "datatype") }
                .ifBlank { Regex("\\btype\\s*=\\s*['\"]?(afolder|folder|file)", RegexOption.IGNORE_CASE).find(inner)?.groupValues?.getOrNull(1).orEmpty() }
                .lowercase()
            val isFolder = rawType == "afolder" || rawType == "folder" || rawType == "1" ||
                Regex("icon_folder|folder_icon|openFolder|toFolder|folderName|icon-wjj|wjj\\.png|folder\\.png", RegexOption.IGNORE_CASE)
                    .containsMatchIn("$attrs $inner")
            val nameAttr = attrVal(attrs, "dataname")
                .ifBlank { attrVal(attrs, "data-name") }
                .ifBlank { attrVal(attrs, "title") }
                .ifBlank { Regex("\\b(?:dataname|data-name)\\s*=\\s*[\"']([^\"']+)[\"']", RegexOption.IGNORE_CASE).find(inner)?.groupValues?.getOrNull(1).orEmpty() }
            val titleMatch = Regex(
                "<(?:a|span|p|div)\\b[^>]*class=\"[^\"]*(?:dataName|fileName|name|title|folder|overHidden)[^\"]*\"[^>]*>([\\s\\S]*?)</(?:a|span|p|div)>",
                RegexOption.IGNORE_CASE,
            ).find(inner) ?: Regex("<a\\b[^>]*>([\\s\\S]*?)</a>", RegexOption.IGNORE_CASE).find(inner)
            val name = decodeBasicHtml(nameAttr.ifBlank { titleMatch?.groupValues?.getOrNull(1)?.let(::stripTags).orEmpty() })
            if (name.isEmpty() || (dataId.isEmpty() && objectId.isEmpty())) continue
            val innerPlain = stripTags(inner)
            val sizeMatch = Regex("\\b(\\d+(?:\\.\\d+)?\\s*(?:B|KB|MB|GB|K|M|G))\\b", RegexOption.IGNORE_CASE).find(innerPlain)?.value
            val dateMatch = Regex("\\b(20\\d{2}[-/]\\d{1,2}[-/]\\d{1,2}(?:\\s+\\d{1,2}:\\d{2})?)\\b").find(innerPlain)?.value
            val folderEnc = attrVal(attrs, "enc")
                .ifBlank { attrVal(attrs, "data-enc") }
                .ifBlank { Regex("[?&]enc=([a-z0-9]+)", RegexOption.IGNORE_CASE).find(inner)?.groupValues?.getOrNull(1).orEmpty() }
            val hrefMatch = Regex("href\\s*=\\s*[\"']([^\"']+)[\"']", RegexOption.IGNORE_CASE).find(inner)?.groupValues?.getOrNull(1)
            var previewUrl = ""
            if (!hrefMatch.isNullOrBlank() && !hrefMatch.startsWith("javascript:", ignoreCase = true)) {
                val u = MOOC2_ORIGIN.toHttpUrlOrNull()?.resolve(hrefMatch)
                if (u != null && (u.scheme == "https" || u.scheme == "http") && u.host.endsWith(".chaoxing.com", ignoreCase = true)) {
                    previewUrl = u.newBuilder().scheme("https").build().toString()
                }
            }
            if (previewUrl.isEmpty()) {
                previewUrl = if (isFolder) courseMaterialsUrl(course, dataId, folderEnc) else courseMaterialsUrl(course)
            }
            push(
                ChaoxingCourseMaterialItem(
                    dataId = dataId.ifBlank { objectId },
                    objectId = objectId,
                    name = name,
                    kind = if (isFolder) "folder" else "file",
                    ext = if (isFolder) "" else extractFileExt(name),
                    sizeText = sizeMatch.orEmpty(),
                    dateText = dateMatch.orEmpty(),
                    folderEnc = folderEnc,
                    previewUrl = previewUrl,
                    downloadUrl = if (isFolder || dataId.isEmpty()) "" else courseMaterialDownloadUrl(course, dataId),
                ),
            )
        }

        // 通道 2
        if (items.isEmpty()) {
            val actionRe = Regex(
                "<(a|div|span|li|tr)\\b([^>]*(?:toOpen\\s*\\(|openFolder\\s*\\(|toFolder\\s*\\(|downloadData|stu-datalist[^\"']*dataId=|objectid=)[^>]*)>([\\s\\S]*?)</\\1>",
                RegexOption.IGNORE_CASE,
            )
            for (match in actionRe.findAll(html)) {
                val attrs = match.groupValues[2]
                val inner = match.groupValues[3]
                val onclick = attrVal(attrs, "onclick")
                val href = attrVal(attrs, "href")
                val combined = "$attrs $onclick $href"
                val fnMatch = Regex("\\b(?:toOpen|openFolder|toFolder|downloadData|download)\\s*\\(([^)]*)\\)", RegexOption.IGNORE_CASE).find(combined)
                val fnArgs = fnMatch?.groupValues?.getOrNull(1)
                    ?.split(",")
                    ?.map { it.trim().trim('"', '\'') }
                    .orEmpty()
                val dataId = attrVal(attrs, "dataid")
                    .ifBlank { attrVal(attrs, "data-id") }
                    .ifBlank { Regex("[?&]dataId=([0-9a-zA-Z_-]+)", RegexOption.IGNORE_CASE).find(combined)?.groupValues?.getOrNull(1).orEmpty() }
                    .ifBlank { fnArgs.firstOrNull { Regex("^\\d{4,}$").matches(it) }.orEmpty() }
                val objectId = attrVal(attrs, "objectid")
                    .ifBlank { attrVal(attrs, "data-objectid") }
                    .ifBlank { Regex("[?&]objectid=([a-f0-9]{16,40})", RegexOption.IGNORE_CASE).find(combined)?.groupValues?.getOrNull(1).orEmpty() }
                    .ifBlank { fnArgs.firstOrNull { Regex("^[a-f0-9]{16,40}$", RegexOption.IGNORE_CASE).matches(it) }.orEmpty() }
                val rawName = attrVal(attrs, "title").ifBlank { attrVal(attrs, "dataname") }.ifBlank { stripTags(inner) }
                val name = decodeBasicHtml(rawName)
                if (name.isEmpty() || name.length > 160 || Regex("^(?:下载|预览|打开|查看|删除|更多|返回|根目录)$").matches(name)) continue
                if (dataId.isEmpty() && objectId.isEmpty()) continue
                val isFolder = Regex("openFolder|toFolder|afolder|folder|stu-datalist", RegexOption.IGNORE_CASE).containsMatchIn(combined) ||
                    fnArgs.any { Regex("^(?:afolder|folder|1)$", RegexOption.IGNORE_CASE).matches(it) }
                val folderEnc = Regex("[?&]enc=([a-z0-9]+)", RegexOption.IGNORE_CASE).find(combined)?.groupValues?.getOrNull(1).orEmpty()
                var previewUrl = if (isFolder) courseMaterialsUrl(course, dataId, folderEnc) else courseMaterialsUrl(course)
                if (href.isNotBlank() && !href.startsWith("javascript:", ignoreCase = true)) {
                    val u = MOOC2_ORIGIN.toHttpUrlOrNull()?.resolve(href)
                    if (u != null && (u.scheme == "https" || u.scheme == "http") && u.host.endsWith(".chaoxing.com", ignoreCase = true)) {
                        previewUrl = u.newBuilder().scheme("https").build().toString()
                    }
                }
                push(
                    ChaoxingCourseMaterialItem(
                        dataId = dataId.ifBlank { objectId },
                        objectId = objectId,
                        name = name,
                        kind = if (isFolder) "folder" else "file",
                        ext = if (isFolder) "" else extractFileExt(name),
                        folderEnc = folderEnc,
                        previewUrl = previewUrl,
                        downloadUrl = if (isFolder || dataId.isEmpty()) "" else courseMaterialDownloadUrl(course, dataId),
                    ),
                )
            }
        }

        val sorted = items.sortedWith(compareBy<ChaoxingCourseMaterialItem> { if (it.kind == "folder") 0 else 1 }
            .then { a, b -> materialNameCollator.compare(a.name, b.name) })
        val recognized = sorted.isNotEmpty() ||
            Regex("dataBody|stu-datalist|emptyData|暂无资料|暂无数据|课程资料|downloadData|toOpen", RegexOption.IGNORE_CASE).containsMatchIn(html)
        return MaterialsPage(sorted, recognized)
    }

    @Suppress("UNUSED_PARAMETER")
    private fun parseMaterialsJson(raw: String, course: ChaoxingCourse): List<ChaoxingCourseMaterialItem>? {
        val root = runCatching { Json.parseToJsonElement(raw) }.getOrNull() ?: return null
        val list: JsonArray = listOfNotNull(
            ((root as? JsonObject)?.get("data") as? JsonObject)?.get("list") as? JsonArray,
            ((root as? JsonObject)?.get("data") as? JsonObject)?.get("dataList") as? JsonArray,
            (root as? JsonObject)?.get("data") as? JsonArray,
            (root as? JsonObject)?.get("list") as? JsonArray,
            root as? JsonArray,
        ).firstOrNull() ?: return null
        val items = mutableListOf<ChaoxingCourseMaterialItem>()
        for (el in list) {
            val row = el as? JsonObject ?: continue
            val dataId = field(row.str("id") ?: row.str("dataId") ?: row.str("fileId"))
            val objectId = field(row.str("objectId") ?: row.str("objectid"))
            val name = field(row.str("name") ?: row.str("dataName") ?: row.str("fileName") ?: row.str("title"))
            if (name.isEmpty() || (dataId.isEmpty() && objectId.isEmpty())) continue
            val rawType = field(row.str("type")).lowercase()
            val isFolder = row["isFolder"]?.jsonPrimitive?.contentOrNull == "true" || rawType == "afolder" || rawType == "1"
            items.add(
                ChaoxingCourseMaterialItem(
                    dataId = dataId.ifBlank { objectId },
                    objectId = objectId,
                    name = name,
                    kind = if (isFolder) "folder" else "file",
                    ext = if (isFolder) "" else extractFileExt(name),
                    sizeText = field(row.str("size") ?: row.str("fileSize")),
                    dateText = field(row.str("createTime") ?: row.str("uploadTime") ?: row.str("date")),
                    previewUrl = if (isFolder) courseMaterialsUrl(course, dataId) else courseMaterialsUrl(course),
                    downloadUrl = if (isFolder || dataId.isEmpty()) "" else courseMaterialDownloadUrl(course, dataId),
                ),
            )
        }
        return items.sortedWith(compareBy<ChaoxingCourseMaterialItem> { if (it.kind == "folder") 0 else 1 }
            .then { a, b -> materialNameCollator.compare(a.name, b.name) })
    }
}
