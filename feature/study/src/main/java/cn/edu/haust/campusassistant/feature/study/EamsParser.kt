package cn.edu.haust.campusassistant.feature.study

import cn.edu.haust.campusassistant.core.network.EamsNavigation
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull

import org.jsoup.Jsoup
import org.jsoup.nodes.Element

data class EamsPageInfo(
    val ids: String,
    val semesterId: String,
    val currentWeek: Int = 0,
)

data class EamsCourseParseResult(
    val loginRequired: Boolean,
    val recognized: Boolean,
    val term: String,
    val courses: List<CourseItem>,
    val labs: List<Map<String, String>> = emptyList(),
    val practice: List<Map<String, String>> = emptyList(),
    val currentWeek: Int = 0,
)

data class EamsExamParseResult(
    val loginRequired: Boolean,
    val recognized: Boolean,
    val term: String,
    val exams: List<ExamItem>,
)

/**
 * 河南科技大学教务系统（EAMS）纯 Kotlin + Jsoup HTML 解析器。
 * 规则与 `harmony/ref-kexiaomiao/apps/web/src/android/lib/eams.ts` 保持一字不差。
 */
object EamsParser {
    const val COURSE_PAGE_URL = "https://jwgl-haust-edu-cn-s.haust.edu.cn/eams/courseTableForStd.action"
    const val COURSE_TABLE_URL = "https://jwgl-haust-edu-cn-s.haust.edu.cn/eams/courseTableForStd!courseTable.action"
    const val EXAM_PAGE_URL = "https://jwgl-haust-edu-cn-s.haust.edu.cn/eams/stdExamTable.action"
    const val EXAM_TABLE_URL = "https://jwgl-haust-edu-cn-s.haust.edu.cn/eams/stdExamTable!examTable.action"
    const val CAS_LOGIN_URL = "https://jwgl-haust-edu-cn-s.haust.edu.cn/eams/homeExt.action"

    private val LOGIN_TEXT_RE = Regex("请(?:先|重新)登录|登录已(?:失效|过期)|统一身份认证")
    private val TERM_RE = Regex("20\\d\\d-20\\d\\d学年\\s*\\d\\s*学期")
    private val IDS_RE = Regex("""addInput\(\s*form\s*,\s*["']ids["']\s*,\s*["'](\d+)["']""")
    private val SEMESTER_COOKIE_RE = Regex("""(?:^|[;,\n]\s*)semester\.id=(\d+)""", RegexOption.IGNORE_CASE)
    private val EMPTY_COURSE_RE = Regex("暂无(?:课表|课程|数据)|无课程安排")
    private val EMPTY_EXAM_RE = Regex("(?:暂无|没有)(?:相关|任何)?考试(?:安排|数据)?|无考试安排")

    private fun norm(s: String?): String = s.orEmpty().replace(Regex("\\s+"), " ").trim()

    internal fun requiresSchoolLogin(status: Int, finalUrl: String, html: String): Boolean =
        status == 401 || isLoginUrl(finalUrl) || passwordInput.containsMatchIn(html)

    private val passwordInput = Regex("""<input\b[^>]*type\s*=\s*['"]?password\b""", RegexOption.IGNORE_CASE)

    fun isLoginUrl(url: String): Boolean {
        val parsed = url.toHttpUrlOrNull() ?: return false
        if (EamsNavigation.isVpnShortcut(url)) return false
        return parsed.host in setOf("cas.haust.edu.cn", "cas-haust-edu-cn-s.haust.edu.cn", "vpn.haust.edu.cn", "webvpn.haust.edu.cn") ||
            (parsed.host in setOf("jwgl-haust-edu-cn-s.haust.edu.cn", "jwgl.haust.edu.cn") &&
                parsed.encodedPath.trimEnd('/').substringAfterLast('/').contains("login", ignoreCase = true))
    }

    internal fun extractCurrentWeek(
        doc: org.jsoup.nodes.Document,
        rawHtml: String,
        bodyText: String = norm(doc.body()?.text()),
    ): Int {
        val textPatterns = listOf(
            Regex("""第\s*(\d{1,2})\s*教学周"""),
            Regex("""(?:当前|本周|当前学期)[为是：:\s]*第\s*(\d{1,2})\s*周"""),
            Regex("""教学周[：:\s]*第?\s*(\d{1,2})\s*周?"""),
        )
        for (re in textPatterns) {
            val w = re.find(bodyText)?.groupValues?.getOrNull(1)?.toIntOrNull()
            if (w != null && w in 1..30) return w
        }
        for (el in doc.select("[data-current-week],.week-info[data-week],#currentWeek,#curWeek,[name=currentWeek],[name=curWeek]")) {
            val candidate = el.attr("data-current-week").ifBlank { el.attr("data-week") }
                .ifBlank { el.attr("value") }.ifBlank { el.text() }
            val w = candidate.trim().toIntOrNull()
            if (w != null && w in 1..30) return w
        }
        val scriptWeek = Regex("""\b(?:currentWeek|curWeek)['"]?\s*[:=]\s*['"]?(\d{1,2})(?!\d)""")
            .find(rawHtml)?.groupValues?.getOrNull(1)?.toIntOrNull()
        if (scriptWeek != null && scriptWeek in 1..30) return scriptWeek
        return 0
    }

    fun extractPageInfo(html: String, cookieHeader: String = "", setCookie: String = ""): EamsPageInfo {
        val doc = Jsoup.parse(html)
        val ids = IDS_RE.find(html)?.groupValues?.get(1)
            ?: doc.selectFirst("input[name=ids]")?.attr("value").orEmpty().filter(Char::isDigit)
        val cookieSemester = SEMESTER_COOKIE_RE.find(setCookie)?.groupValues?.get(1)
            ?: SEMESTER_COOKIE_RE.find(cookieHeader)?.groupValues?.get(1).orEmpty()
        val semester = cookieSemester.ifBlank {
            doc.selectFirst("input[name=semester.id], select[name=semester.id] option[selected], #semesterCalendar_target")
                ?.attr("value").orEmpty().trim().takeIf { it.all(Char::isDigit) }.orEmpty()
        }.ifBlank {
            doc.selectFirst("select[name=project.id] option[selected]")?.attr("value").orEmpty().trim()
                .takeIf { it.all(Char::isDigit) }.orEmpty()
        }
        return EamsPageInfo(ids = ids, semesterId = semester, currentWeek = extractCurrentWeek(doc, html))
    }

    private fun expandedRows(table: Element): List<List<String>> {
        data class SpanningCell(val text: String, val until: Int)
        val carried = mutableMapOf<Int, SpanningCell>()
        return directRows(table).mapIndexed { rowIndex, row ->
            carried.entries.removeAll { it.value.until <= rowIndex }
            val columns = carried.mapValues { it.value.text }.toMutableMap()
            var column = 0
            for (cell in row.children().filter { it.normalName() in setOf("td", "th") }) {
                val colspan = cell.attr("colspan").toIntOrNull()?.coerceIn(1, 64) ?: 1
                val rowspan = cell.attr("rowspan").toIntOrNull()?.coerceIn(1, 256) ?: 1
                while ((column until column + colspan).any(columns::containsKey)) column++
                val value = norm(cell.text())
                repeat(colspan) {
                    columns[column] = value
                    if (rowspan > 1) carried[column] = SpanningCell(value, rowIndex + rowspan)
                    column++
                }
            }
            List((columns.keys.maxOrNull() ?: -1) + 1) { columns[it].orEmpty() }
        }
    }

    internal fun parsePeriods(raw: String): List<Int> {
        val cleaned = raw.replace(Regex("[第节]"), "")
            .replace(Regex("\\s*([-~～—–至])\\s*"), "$1")
        val out = mutableListOf<Int>()
        for (part in cleaned.split(Regex("[，,、\\s]+"))) {
            val token = part.trim()
            if (token.isEmpty()) continue
            val m = Regex("^(\\d+)[-~～—–至](\\d+)$").matchEntire(token)
            if (m != null) {
                val from = m.groupValues[1].toInt()
                val to = m.groupValues[2].toInt()
                if (from in 1..20 && to in from..20) {
                    for (i in from..to) out.add(i)
                }
            } else {
                val n = token.toIntOrNull()
                if (n != null && n in 1..20) out.add(n)
            }
        }
        return out
    }

    internal fun parseWeekday(token: String): Int {
        val t = token.trim()
        if (Regex("^[1-7]$").matches(t)) return t.toInt()
        if (t == "天") return 7
        val idx = "一二三四五六日".indexOf(t)
        return if (idx >= 0) idx + 1 else 0
    }

    private data class WhenMatch(val weekday: Int, val periods: List<Int>)

    private fun extractWhenMatches(raw: String): List<WhenMatch> {
        val patterns = listOf(
            Regex("""(?:星期|周)([一二三四五六日天1-7])[\s,，、:：]*[\[【(（]\s*([^\]】)）]+?)\s*节?\s*[\]】)）]"""),
            Regex("""(?:星期|周)([一二三四五六日天1-7])[\s,，、:：]*(?:第\s*)?(\d+(?:\s*[-~～—–至,，、]\s*\d+)*)\s*节"""),
            Regex("""(?:星期|周)([一二三四五六日天1-7])[\s,，、:：]+(\d+(?:\s*[-~～—–至,，、]\s*\d+)+)(?!\s*周)"""),
        )
        val out = mutableListOf<WhenMatch>()
        val seen = mutableSetOf<String>()
        for (re in patterns) {
            for (m in re.findAll(raw)) {
                val wd = parseWeekday(m.groupValues[1])
                val periods = parsePeriods(m.groupValues[2])
                if (wd == 0 || periods.isEmpty()) continue
                val key = "$wd|${periods.joinToString(",")}"
                if (seen.add(key)) out.add(WhenMatch(wd, periods))
            }
            if (out.isNotEmpty()) break
        }
        return out
    }

    private fun parseSlots(cells: List<String>, fallbackWeeks: String): Pair<List<CourseSlot>, String> {
        val slots = mutableListOf<CourseSlot>()
        var lastWeeks = fallbackWeeks
        var i = 0
        while (i < cells.size) {
            val c0 = cells.getOrElse(i) { "" }
            val c1 = cells.getOrElse(i + 1) { "" }
            val c2 = cells.getOrElse(i + 2) { "" }
            val m0 = extractWhenMatches(c0)
            if (m0.isNotEmpty()) {
                val nextIsWhen = i + 1 < cells.size && extractWhenMatches(c1).isNotEmpty()
                val room = if (!nextIsWhen) c1 else ""
                for (item in m0) {
                    slots.add(CourseSlot(lastWeeks, item.weekday, item.periods, room))
                }
                i += if (!nextIsWhen && i + 1 < cells.size) 2 else 1
                continue
            }
            val m1 = extractWhenMatches(c1)
            if (m1.isNotEmpty()) {
                val weeks = c0.ifBlank { lastWeeks }
                if (c0.isNotBlank()) lastWeeks = c0
                val nextIsWhen = i + 2 < cells.size && extractWhenMatches(c2).isNotEmpty()
                val room = if (!nextIsWhen) c2 else ""
                for (item in m1) {
                    slots.add(CourseSlot(weeks, item.weekday, item.periods, room))
                }
                i += if (!nextIsWhen && i + 2 < cells.size) 3 else 2
                continue
            }
            i += 1
        }
        return slots to lastWeeks
    }

    private fun directRows(table: Element): List<Element> =
        table.select("tr").filter { tr -> tr.parents().firstOrNull { it.tagName() == "table" } == table }

    fun parseCourseTableHtml(html: String): EamsCourseParseResult {
        val doc = Jsoup.parse(html)
        val bodyText = norm(doc.body()?.text())
        val loginRequired = LOGIN_TEXT_RE.containsMatchIn(bodyText) || doc.selectFirst("input[type=password]") != null
        val term = TERM_RE.find(bodyText)?.value?.replace(Regex("\\s+"), "").orEmpty()
        val currentWeek = extractCurrentWeek(doc, html, bodyText)

        val tables = doc.select("table")
        val theoryTb = tables.firstOrNull { tb ->
            val firstRow = directRows(tb).firstOrNull() ?: return@firstOrNull false
            val head = firstRow.select("th, td").map { norm(it.text()) }
            head.any { it == "任课教师" } && head.any { it == "学分" }
        }

        val courses = mutableListOf<CourseItem>()
        var invalidRow = false
        if (theoryTb != null) {
            var currentIdx = -1
            var currentLastWeeks = ""
            for (row in directRows(theoryTb)) {
                val cells = row.select("th, td").map { norm(it.text()) }
                val joined = cells.joinToString(" ")
                if (joined.contains("任课教师")) continue
                if (joined.contains("周次") && joined.contains("节次")) continue

                if (cells.size >= 12 && Regex("^\\d+$").matches(cells[0])) {
                    val nameCell = cells[1]
                    val codeMatch = Regex("""\[([^\]]+)]""").find(nameCell)
                    val cleanName = nameCell.replace(Regex("""^\[[^\]]+]"""), "").trim()
                    val hours = listOf(cells[4], cells[5], cells[6]).filter { it.isNotBlank() && it != "0" }.joinToString("/")
                    val weeks = cells[7]
                    val (parsedSlots, lw) = parseSlots(cells.drop(11), weeks)
                    val item = CourseItem(
                        no = cells[0],
                        code = codeMatch?.groupValues?.get(1).orEmpty(),
                        name = cleanName,
                        teacher = cells[2],
                        credits = cells[3],
                        hours = hours,
                        weeks = weeks,
                        attendees = cells[8],
                        category = cells[9],
                        examType = cells[10],
                        slots = parsedSlots,
                    )
                    courses.add(item)
                    currentIdx = courses.lastIndex
                    currentLastWeeks = lw.ifBlank { weeks }
                } else if (cells.size >= 12 && cells.any { it.isNotBlank() }) {
                    invalidRow = true
                } else if (currentIdx >= 0) {
                    val cur = courses[currentIdx]
                    val (moreSlots, lw) = parseSlots(cells, currentLastWeeks.ifBlank { cur.weeks })
                    if (moreSlots.isNotEmpty()) {
                        courses[currentIdx] = cur.copy(slots = cur.slots + moreSlots)
                    }
                    if (lw.isNotBlank()) currentLastWeeks = lw
                }
            }
        }

        // 实验 / 实践表格（参考端 eams.ts:251-270 的 findTableByHeaders + rowsToObjects）
        fun rowsToObjects(table: Pair<List<List<String>>, Int>?): List<Map<String, String>> {
            val (rows, headerRow) = table ?: return emptyList()
            val head = rows[headerRow]
            val out = mutableListOf<Map<String, String>>()
            for (cells in rows.drop(headerRow + 1)) {
                if (cells.none { it.isNotBlank() }) continue
                val sameAsHead = head.indices.count { i -> head.getOrNull(i).orEmpty().isNotBlank() && cells.getOrNull(i) == head[i] }
                if (sameAsHead >= 2) continue
                val joined = cells.joinToString("")
                if (Regex("^(?:暂无|没有)(?:相关|任何)?(?:数据|记录|安排|实验|实践)").containsMatchIn(joined)) continue
                val obj = LinkedHashMap<String, String>()
                head.forEachIndexed { i, h ->
                    if (h.isBlank()) return@forEachIndexed
                    val v = cells.getOrElse(i) { "" }
                    if (obj[h].orEmpty().isNotEmpty() && v.isNotEmpty() && obj[h] != v) obj[h] = obj[h] + " " + v
                    else if (obj[h].isNullOrEmpty() && v.isNotEmpty()) obj[h] = v
                }
                if (obj.values.any { it.isNotBlank() }) out += obj
            }
            return out
        }

        fun findTable(groups: List<List<String>>): Pair<List<List<String>>, Int>? = tables.firstNotNullOfOrNull { tb ->
            if (tb == theoryTb) return@firstNotNullOfOrNull null
            val rows = expandedRows(tb)
            val row = rows.take(3).indexOfFirst { cells ->
                groups.any { needs -> needs.all { n -> cells.any { it.contains(n) } } }
            }
            if (row >= 0) rows to row else null
        }

        val labs = rowsToObjects(
            findTable(
                listOf(
                    listOf("实验项目", "实验地点"),
                    listOf("实验项目", "实验室"),
                    listOf("实验名称", "实验地点"),
                    listOf("实验名称", "实验室"),
                    listOf("实验项目", "时间"),
                    listOf("实验项目", "周次"),
                    listOf("实验课程", "实验项目"),
                ),
            ),
        )
        val practice = rowsToObjects(
            findTable(
                listOf(
                    listOf("课程代码", "起止周", "备注"),
                    listOf("实践", "起止周"),
                    listOf("课程名称", "起止周", "指导教师"),
                ),
            ),
        )

        val recognized = theoryTb != null && !invalidRow &&
            (courses.isNotEmpty() || directRows(theoryTb).size == 1 || EMPTY_COURSE_RE.containsMatchIn(norm(theoryTb.text())))

        return EamsCourseParseResult(
            loginRequired = loginRequired,
            recognized = recognized,
            term = term,
            courses = courses,
            labs = labs,
            practice = practice,
            currentWeek = currentWeek,
        )
    }

    fun parseExamTableHtml(html: String): EamsExamParseResult {
        val doc = Jsoup.parse(html)
        val bodyText = norm(doc.body()?.text())
        val loginRequired = LOGIN_TEXT_RE.containsMatchIn(bodyText) || doc.selectFirst("input[type=password]") != null
        val term = TERM_RE.find(bodyText)?.value?.replace(Regex("\\s+"), "").orEmpty()

        val tb = doc.select("table").firstOrNull { t ->
            val head = directRows(t).firstOrNull()?.text()?.let(::norm).orEmpty()
            head.contains("考试批次") && head.contains("课程名称")
        }

        val exams = mutableListOf<ExamItem>()
        var invalidRow = false
        if (tb != null) {
            val rows = directRows(tb)
            val head = rows.firstOrNull()?.select("th, td")?.map { norm(it.text()) }.orEmpty()
            for (row in rows.drop(1)) {
                val cells = row.select("th, td").map { norm(it.text()) }
                if (cells.none { it.isNotBlank() }) continue
                val rowText = cells.joinToString("")
                if (rowText.contains("考试批次") || EMPTY_EXAM_RE.containsMatchIn(rowText) ||
                    Regex("^(?:暂无数据|没有数据)$").matches(rowText)
                ) {
                    continue
                }
                val map = head.mapIndexed { idx, h -> h to cells.getOrElse(idx) { "" } }.toMap()
                val name = map["课程名称"].orEmpty()
                if (cells.size != head.size || name.isBlank()) {
                    invalidRow = true
                    continue
                }
                exams.add(
                    ExamItem(
                        batch = map["考试批次"].orEmpty(),
                        code = map["课程序号"].orEmpty(),
                        name = name,
                        type = map["考试类别"].orEmpty(),
                        date = map["考试日期"].orEmpty(),
                        time = map["考试安排"].orEmpty(),
                        room = map["考试地点"].orEmpty(),
                        seat = map["考场座位号"].orEmpty(),
                        status = map["考试情况"].orEmpty(),
                        note = map["其它说明"].orEmpty(),
                    ),
                )
            }
        }

        val recognized = if (tb != null) !invalidRow else EMPTY_EXAM_RE.containsMatchIn(bodyText)
        return EamsExamParseResult(
            loginRequired = loginRequired,
            recognized = recognized,
            term = term,
            exams = exams,
        )
    }
}
