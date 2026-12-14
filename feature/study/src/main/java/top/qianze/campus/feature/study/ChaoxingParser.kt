package top.qianze.campus.feature.study

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import org.jsoup.Jsoup
import java.text.Normalizer

data class ChaoxingPageResult<T>(
    val loginRequired: Boolean,
    val recognized: Boolean,
    val items: List<T>,
)

/**
 * 超星学习通纯 Kotlin + Jsoup 解析器（作业、考试、课程列表、待办优先级、剩余时间）。
 * 与 `harmony/ref-kexiaomiao/apps/web/src/android/lib/chaoxing.ts` 保持一致。
 */
object ChaoxingParser {
    const val ORIGIN = "https://mooc1-api.chaoxing.com"
    const val LOGIN_URL = "https://passport2.chaoxing.com/login?fid=&newversion=true&refer=https%3A%2F%2Fi.chaoxing.com"
    const val WORK_URL = "$ORIGIN/work/stu-work"
    const val EXAM_URL = "$ORIGIN/exam-ans/exam/phone/examcode"
    const val EXAM_TABLE_URL = "https://mooc1.chaoxing.com/exam-ans/exam/test/examcode/examlist?edition=1&nohead=0&fid="
    const val COURSES_JSON_URL = "$ORIGIN/mycourse/backclazzdata?view=json&rss=1"

    private val LOGIN_BODY_RE = Regex("登录学习通|学习通登录|超星(?:用户)?登录|超星通行证|请先登录|登录后(?:查看|访问)|登录(?:已)?过期|请重新登录|手机号/超星号")
    private val EXPIRED_RE = Regex("已过期|已截止|已结束|超时|逾期|无法提交|不能提交")
    private val UNCOMMITTED_RE = Regex("未交|待提交|待完成|未完成|重做")
    private val FINISHED_EXAM_RE = Regex("已完成|待批阅|已提交|已批阅")

    private fun norm(s: String?): String = s.orEmpty().replace(Regex("\\s+"), " ").trim()

    fun isLoginUrl(url: String): Boolean {
        val parsed = url.toHttpUrlOrNull() ?: return false
        return parsed.host.equals("passport2.chaoxing.com", ignoreCase = true)
    }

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

    fun parseWorkListHtml(html: String, url: String = WORK_URL): ChaoxingPageResult<ChaoxingWork> {
        val doc = Jsoup.parse(html, ORIGIN)
        val body = norm(doc.body()?.text())
        val hasPwd = doc.selectFirst("input[type=password]") != null
        val login = LOGIN_BODY_RE.containsMatchIn(body) || (doc.title().contains("登录") && hasPwd) || isLoginUrl(url)
        val empty = Regex("(?:暂无|没有)(?:相关)?作业|暂无数据").containsMatchIn(body)
        val rows = doc.select("ul.nav > li")
        val items = mutableListOf<ChaoxingWork>()

        for (row in rows) {
            val rawHref = row.attr("data").ifBlank { row.attr("data-url") }.trim()
            val (href, params) = if (rawHref.isNotBlank()) resolveChaoxingUrl(rawHref, ORIGIN) else "" to emptyMap()
            val option = row.selectFirst("div[role=option]") ?: row
            val title = norm(option.selectFirst("p")?.text())
                .ifBlank { norm(option.selectFirst(".tit")?.text()) }
                .ifBlank { norm(option.selectFirst("h3")?.text()) }
            if (title.isBlank()) continue

            val spans = option.select("span")
            val stateEl = spans.getOrNull(0)
            val statusRaw = norm(stateEl?.text())
            val cls = stateEl?.className().orEmpty()
            val course = norm(spans.getOrNull(1)?.text())
            val leftTime = norm(option.selectFirst(".fr")?.text()).ifBlank { norm(option.selectFirst(".time")?.text()) }

            val expired = EXPIRED_RE.containsMatchIn("$statusRaw $leftTime") ||
                Regex("expired|overdue|timeout", RegexOption.IGNORE_CASE).containsMatchIn("$cls ${row.className()}")
            val uncommitted = cls.contains("status") || UNCOMMITTED_RE.containsMatchIn(statusRaw)
            val workId = params["taskrefId"].orEmpty().ifBlank { params["workId"].orEmpty() }
            val clazzId = params["clazzId"].orEmpty().ifBlank { params["classId"].orEmpty() }

            items.add(
                ChaoxingWork(
                    title = title,
                    courseId = params["courseId"].orEmpty(),
                    workId = workId,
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
        val empty = Regex("(?:暂无|没有)(?:相关)?考试|暂无数据").containsMatchIn(body)
        val rows = doc.select("ul.ks_list > li")
        val items = mutableListOf<ChaoxingExam>()

        for (row in rows) {
            val rawHref = row.attr("data").ifBlank { row.attr("data-url") }.trim()
            val (href, params) = if (rawHref.isNotBlank()) resolveChaoxingUrl(rawHref, ORIGIN) else "" to emptyMap()
            val title = norm(row.selectFirst("dl > dt")?.text())
                .ifBlank { norm(row.selectFirst("p")?.text()) }
                .ifBlank { norm(row.selectFirst(".tit")?.text()) }
            if (title.isBlank()) continue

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
        val recognized = if (rows.isNotEmpty()) items.size == rows.size else empty
        return ChaoxingPageResult(loginRequired = login, recognized = recognized, items = items)
    }

    fun parseCourseListJson(rawJson: String): List<ChaoxingCourse> {
        val root = runCatching { Json.parseToJsonElement(rawJson).jsonObject }.getOrNull() ?: return emptyList()
        val channels = root["channelList"] as? JsonArray ?: return emptyList()
        val out = LinkedHashMap<String, ChaoxingCourse>()
        for (ch in channels) {
            val chObj = ch as? JsonObject ?: continue
            if (chObj["cataid"]?.jsonPrimitive?.contentOrNull != "100000002") continue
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
                    out[key] = ChaoxingCourse(
                        courseId = courseId,
                        clazzId = clazzId,
                        courseName = name,
                        fullCourseName = fullName.takeIf { it != name }.orEmpty(),
                        cpi = content["cpi"]?.jsonPrimitive?.contentOrNull
                            ?: clazz?.get("cpi")?.jsonPrimitive?.contentOrNull
                            ?: item["cpi"]?.jsonPrimitive?.contentOrNull
                            ?: "",
                        teacherName = item["teacherfactor"]?.jsonPrimitive?.contentOrNull
                            ?: item["teacherName"]?.jsonPrimitive?.contentOrNull
                            ?: "",
                    )
                }
            }
        }
        return out.values.toList()
    }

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

    fun buildTodos(
        works: List<ChaoxingWork>,
        exams: List<ChaoxingExam>,
        ignoredCourses: Set<String> = emptySet(),
    ): List<ChaoxingTodo> {
        val normIgnored = ignoredCourses.map(::normalizeCourseName).filter { it.isNotEmpty() }
        fun isIgnored(course: String): Boolean {
            val n = normalizeCourseName(course)
            if (n.isEmpty()) return false
            return normIgnored.any { it == n }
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
                )
            }
        val examTodos = exams
            .filter { !it.finished && !it.expired && !isIgnored(it.course) }
            .map { e ->
                val mins = parseLeftTimeMinutes(e.timeLeft)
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
                )
            }
        return (workTodos + examTodos).sortedBy { it.minutesLeft ?: Int.MAX_VALUE }
    }

    private fun normalizeCourseName(name: String): String =
        Normalizer.normalize(name, Normalizer.Form.NFKC)
            .replace(Regex("[《》〈〉]"), "")
            .replace(Regex("\\s+"), " ")
            .trim()
            .lowercase()
}
