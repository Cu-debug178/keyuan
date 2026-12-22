package cn.edu.haust.campusassistant.feature.study

import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalTime
import java.time.temporal.ChronoUnit

enum class StudyTab(val label: String) {
    SCHEDULE("课表"),
    EXAMS("考试"),
    CLASSROOMS("空闲教室"),
    CHAOXING("学习通"),
}

data class CourseSlot(
    val weeks: String,
    val weekday: Int,
    val periods: List<Int>,
    val room: String,
)

data class CourseItem(
    val no: String,
    val code: String,
    val name: String,
    val teacher: String,
    val credits: String = "",
    val hours: String = "",
    val weeks: String = "",
    val category: String = "",
    val examType: String = "",
    val slots: List<CourseSlot> = emptyList(),
    val attendees: String = "",
)

data class CourseTableData(
    val term: String = "",
    val courses: List<CourseItem> = emptyList(),
    /** 实验课表格（原始「表头 → 值」行，对应参考端 `table.labs`）。 */
    val labs: List<Map<String, String>> = emptyList(),
    /** 实践安排表格（对应参考端 `table.practice`）。 */
    val practice: List<Map<String, String>> = emptyList(),
    /** 教务页面上的「第 N 教学周」（S5 校准锚点用）；0 = 未解析到。 */
    val currentWeek: Int = 0,
    val fetchedAt: Long = 0L,
    val studentName: String = "",
) {
    /** 是否真的拉到了课表（区分「真没课」与「没登录 / 没拉下来」，`App.tsx:1474-1479`）。 */
    val hasTable: Boolean
        get() = fetchedAt > 0L || courses.isNotEmpty() || labs.isNotEmpty() || practice.isNotEmpty()
}

data class ExamItem(
    val batch: String = "",
    val code: String = "",
    val name: String,
    val type: String = "",
    val date: String = "",
    val time: String = "",
    val room: String = "",
    val seat: String = "",
    val status: String = "",
    val note: String = "",
)

data class ExamTableData(
    val term: String = "",
    val exams: List<ExamItem> = emptyList(),
    val fetchedAt: Long = 0L,
)

data class ResolvedSession(
    val id: String,
    val courseName: String,
    val teacher: String,
    val room: String,
    val officialCategory: String,
    val weekday: Int,
    val startPeriod: Int,
    val endPeriod: Int,
    val startTime: String,
    val endTime: String,
    val weeks: String,
    /** 同一时段重叠的其他课程 id（双向互记，`adapters.ts:586-596`）。 */
    val conflictIds: List<String> = emptyList(),
    /** `course` / `lab` / `practice` */
    val kind: String = KIND_COURSE,
    val labCourse: String = "",
    val labProject: String = "",
    val labBatch: String = "",
    val note: String = "",
) {
    val isLab: Boolean get() = kind == KIND_LAB || kind == KIND_PRACTICE

    companion object {
        const val KIND_COURSE = "course"
        const val KIND_LAB = "lab"
        const val KIND_PRACTICE = "practice"
    }
}

/** 冲突组（`adapters.ts:623-636`），供「课程冲突」弹窗使用。 */
data class ConflictGroup(
    val day: Int,
    val start: Int,
    val end: Int,
    val items: List<ResolvedSession>,
)

/** 实验 / 实践清单项（`adapters.ts:490-520` 的 `ScheduleExtraItem`）。 */
data class ScheduleExtraItem(
    val id: String,
    val kind: String,
    val title: String,
    val courseName: String,
    val projectName: String,
    val teacher: String,
    val room: String,
    val weeks: String,
    val timeText: String,
    val batch: String,
    val note: String,
    val scheduled: Boolean,
    val activeInWeek: Boolean,
)

data class BellPeriod(
    val id: Int,
    val name: String,
    val section: String,
    val start: String,
    val end: String,
    val isBreak: Boolean = false,
)

data class BellTable(
    val key: String,
    val name: String,
    val season: String,
    val periods: List<BellPeriod>,
)

/**
 * 河南科技大学官方两套作息时间表（与 kexiaomiao `adapters.ts` 完全一致）：
 * - 第一套 夏季：05-01 ~ 09-30
 * - 第二套 冬季：10-01 ~ 04-30
 */
object BellSchedule {
    private val CN_NUM = listOf("一", "二", "三", "四", "五", "六", "七", "八", "九", "十", "十一", "十二")

    private fun p(id: Int, section: String, start: String, end: String) =
        BellPeriod(id, "第${CN_NUM.getOrElse(id - 1) { id.toString() }}节", section, start, end, false)

    val SUMMER = BellTable(
        key = "summer",
        name = "第一套",
        season = "夏季 05/01–09/30",
        periods = listOf(
            p(1, "上午", "08:00", "08:45"),
            p(2, "上午", "08:55", "09:40"),
            BellPeriod(0, "课间操", "上午", "09:40", "10:00", true),
            p(3, "上午", "10:00", "10:45"),
            p(4, "上午", "10:55", "11:40"),
            p(5, "下午", "14:30", "15:15"),
            p(6, "下午", "15:20", "16:05"),
            p(7, "下午", "16:25", "17:10"),
            p(8, "下午", "17:20", "18:05"),
            p(9, "下午", "18:10", "18:55"),
            p(10, "晚上", "19:30", "20:15"),
            p(11, "晚上", "20:20", "21:05"),
            p(12, "晚上", "21:10", "21:55"),
        ),
    )

    val WINTER = BellTable(
        key = "winter",
        name = "第二套",
        season = "冬季 10/01–04/30",
        periods = listOf(
            p(1, "上午", "08:00", "08:45"),
            p(2, "上午", "08:55", "09:40"),
            BellPeriod(0, "课间操", "上午", "09:40", "10:00", true),
            p(3, "上午", "10:00", "10:45"),
            p(4, "上午", "10:55", "11:40"),
            p(5, "下午", "14:00", "14:45"),
            p(6, "下午", "14:50", "15:35"),
            p(7, "下午", "15:55", "16:40"),
            p(8, "下午", "16:50", "17:35"),
            p(9, "下午", "17:40", "18:25"),
            p(10, "晚上", "19:00", "19:45"),
            p(11, "晚上", "19:50", "20:35"),
            p(12, "晚上", "20:40", "21:25"),
        ),
    )

    fun forDate(date: LocalDate = LocalDate.now()): BellTable {
        val md = "%02d-%02d".format(date.monthValue, date.dayOfMonth)
        return if (md in "05-01".."09-30") SUMMER else WINTER
    }

    fun periodTime(period: Int, date: LocalDate = LocalDate.now()): Pair<String, String> {
        val slots = forDate(date).periods.filterNot { it.isBreak }
        val hit = slots.getOrNull((period - 1).coerceIn(0, slots.lastIndex))
        return if (hit != null) hit.start to hit.end else "--:--" to "--:--"
    }

    /** 第 p 节所属时段（上午/下午/晚上），对应 adapters.ts periodSection。 */
    fun periodSection(period: Int, date: LocalDate = LocalDate.now()): String {
        val slots = forDate(date).periods.filterNot { it.isBreak }
        return slots.getOrNull((period - 1).coerceIn(0, slots.lastIndex))?.section.orEmpty()
    }

    /** 星期简称（一..日），对应 adapters.ts weekdayName。 */
    fun weekdayName(weekday: Int): String = when (weekday) {
        1 -> "一"; 2 -> "二"; 3 -> "三"; 4 -> "四"; 5 -> "五"; 6 -> "六"; 7 -> "日"; else -> ""
    }

    /** 考试日期展示：YYYY-MM-DD 转为 M月D日，其余原样返回（adapters.ts openAtLabel）。 */
    fun openAtLabel(examDate: String): String {
        val m = Regex("^([0-9]{4})-([0-9]{2})-([0-9]{2})$").find(examDate.trim()) ?: return examDate
        val month = m.groupValues[2].toIntOrNull() ?: return examDate
        val day = m.groupValues[3].toIntOrNull() ?: return examDate
        return month.toString() + "月" + day + "日"
    }

    /** 考试按日期时间文本升序（adapters.ts examsSorted 的 localeCompare 语义；ISO 日期/常规时刻字符串序等价）。 */
    fun examsSorted(exams: List<ExamItem>): List<ExamItem> =
        exams.sortedWith(compareBy({ it.date }, { it.time }))

    fun mondayOf(date: LocalDate = LocalDate.now()): LocalDate =
        date.with(DayOfWeek.MONDAY)

    /** 解析已知锚点对应的当前教学周（1..20）；未同步有效锚点时返回 null（绝不静默回退到第 1 周）。 */
    fun resolveCurrentWeekOrNull(
        anchorWeek: Int,
        anchorMondayIso: String,
        today: LocalDate = LocalDate.now(),
    ): Int? {
        if (anchorWeek !in 1..30 || anchorMondayIso.isBlank()) return null
        val base = runCatching { LocalDate.parse(anchorMondayIso) }.getOrNull() ?: return null
        val diffWeeks = ChronoUnit.WEEKS.between(base, mondayOf(today)).toInt()
        return (anchorWeek + diffWeeks).coerceIn(1, 20)
    }

    fun computeCurrentWeek(anchorWeek: Int, anchorMondayIso: String, today: LocalDate = LocalDate.now()): Int {
        return resolveCurrentWeekOrNull(anchorWeek, anchorMondayIso, today) ?: 1
    }

    /** 根据锚点周次与周一日期推导任意教学周（`targetWeek`）的周一日期。 */
    fun mondayForWeek(
        anchorWeek: Int,
        anchorMondayIso: String,
        targetWeek: Int,
        today: LocalDate = LocalDate.now(),
    ): LocalDate {
        if (anchorWeek > 0 && anchorMondayIso.isNotBlank()) {
            val base = runCatching { LocalDate.parse(anchorMondayIso) }.getOrNull()
            if (base != null) return base.plusWeeks((targetWeek - anchorWeek).toLong())
        }
        return mondayOf(today).plusWeeks((targetWeek - 1).toLong())
    }

    /**
     * 解析教务周次表达式，如 `1-16周`、`1-15单周`、`1-15周 (单)`、`2-16双周`、`1-4,6-10周`、`第13周`。
     */
    fun weeksInclude(expr: String, week: Int): Boolean {
        val normalized = java.text.Normalizer.normalize(expr, java.text.Normalizer.Form.NFKC).trim()
        if (normalized.isEmpty() || "全周" in normalized || "每周" in normalized) return true
        return normalized.split(weekSeparators).any { part ->
            val odd = "单" in part
            val even = "双" in part
            if (odd != even && ((week % 2 == 1) != odd)) return@any false

            part.replace(weekLabels, " ")
                .replace(weekRangeMarks, "-")
                .replace(weekRangeSpaces, "-")
                .trim()
                .split(weekSpaces)
                .any tokenMatches@{ token ->
                    val bounds = weekToken.matchEntire(token)?.groupValues ?: return@tokenMatches false
                    val from = bounds[1].toIntOrNull() ?: return@tokenMatches false
                    val to = bounds[2].ifEmpty { bounds[1] }.toIntOrNull() ?: return@tokenMatches false
                    from in 1..30 && to in from..30 && week in from..to
                }
        }
    }

    private val weekSeparators = Regex("[,，、;；]+")
    private val weekLabels = Regex("[第周单双\\[\\]()（）【】]")
    private val weekRangeMarks = Regex("[~～—–至]")
    private val weekRangeSpaces = Regex("\\s*-\\s*")
    private val weekSpaces = Regex("\\s+")
    private val weekToken = Regex("(\\d+)(?:-(\\d+))?")

    /** 周次表达式最小/最大周（`adapters.ts:290-298` 的 `weekRange`）；无有效段返回 null。 */
    fun weekRange(expr: String): Pair<Int, Int>? {
        val normalized = java.text.Normalizer.normalize(expr, java.text.Normalizer.Form.NFKC).trim()
        if (normalized.isEmpty()) return null
        var min = Int.MAX_VALUE
        var max = Int.MIN_VALUE
        for (rawPart in normalized.split(weekSeparators)) {
            val part = rawPart.trim()
            if (part.isEmpty()) continue
            val cleaned = part
                .replace(weekLabels, " ")
                .replace(weekRangeMarks, "-")
                .replace(weekRangeSpaces, "-")
                .trim()
            if (cleaned.isEmpty()) continue
            for (token in cleaned.split(weekSpaces)) {
                if (token.isEmpty()) continue
                val bounds = weekToken.matchEntire(token)?.groupValues ?: continue
                val from = bounds[1].toIntOrNull() ?: continue
                val to = bounds[2].ifEmpty { bounds[1] }.toIntOrNull() ?: continue
                if (from <= 0 || to < from || to > 30) continue
                min = minOf(min, from)
                max = maxOf(max, to)
            }
        }
        return if (min != Int.MAX_VALUE && max != Int.MIN_VALUE) min to max else null
    }

    /** 本地日期所在周的周一（ISO yyyy-MM-dd，`adapters.ts:204-211` localMondayString）。 */
    fun localMondayString(date: LocalDate = LocalDate.now()): String = mondayOf(date).toString()

    /** 把节次列表拆成连续段（`adapters.ts:315-331` 的 `runs`）。 */
    fun runs(periods: List<Int>): List<Pair<Int, Int>> {
        val ps = periods.filter { it > 0 }.distinct().sorted()
        if (ps.isEmpty()) return emptyList()
        val out = mutableListOf<Pair<Int, Int>>()
        var start = ps[0]
        var prev = ps[0]
        for (i in 1..ps.size) {
            val p = ps.getOrNull(i)
            if (p != null && p == prev + 1) {
                prev = p
                continue
            }
            out += start to prev
            if (p == null) break
            start = p
            prev = p
        }
        return out
    }

    /**
     * 某一周的课程安排（理论课 + 有固定节次的实验/实践），断开的节次拆成多段，
     * 并双向标注同一时段的重叠冲突（`adapters.ts:535-600`）。
     */
    fun sessionsForWeek(
        table: CourseTableData,
        week: Int,
        dateForBell: LocalDate = LocalDate.now(),
    ): List<ResolvedSession> {
        val out = mutableListOf<ResolvedSession>()

        fun addSession(
            id: String,
            name: String,
            teacher: String,
            room: String,
            category: String,
            weekday: Int,
            start: Int,
            end: Int,
            weeks: String,
            kind: String,
            labCourse: String = "",
            labProject: String = "",
            labBatch: String = "",
            note: String = "",
        ) {
            val startT = periodTime(start, dateForBell).first
            val endT = periodTime(end, dateForBell).second
            out += ResolvedSession(
                id = id,
                courseName = name,
                teacher = teacher,
                room = room,
                officialCategory = category,
                weekday = weekday,
                startPeriod = start,
                endPeriod = end,
                startTime = startT,
                endTime = endT,
                weeks = weeks,
                kind = kind,
                labCourse = labCourse,
                labProject = labProject,
                labBatch = labBatch,
                note = note,
            )
        }

        // 1) 理论课：按 runs() 拆段，id = no|weekday|start（参考端 `${c.no}|${slot.weekday}|${start}`）
        for (course in table.courses) {
            for (slot in course.slots) {
                if (slot.weekday !in 1..7) continue
                val weekSpec = slot.weeks.ifBlank { course.weeks }
                if (week > 0 && !weeksInclude(weekSpec, week)) continue
                val key = course.no.ifBlank { course.code.ifBlank { course.name } }
                for ((start, end) in runs(slot.periods)) {
                    addSession(
                        id = "$key|${slot.weekday}|$start",
                        name = course.name,
                        teacher = course.teacher,
                        room = slot.room,
                        category = course.category,
                        weekday = slot.weekday,
                        start = start,
                        end = end,
                        weeks = weekSpec,
                        kind = ResolvedSession.KIND_COURSE,
                    )
                }
            }
        }

        // 2) 实验 / 实践：只收有明确节次的行（`adapters.ts:552-582`）
        fun appendExtras(rows: List<Map<String, String>>, kind: String) {
            rows.forEachIndexed { index, row ->
                val parsed = ScheduleExtras.parseRow(row, kind, index)
                for (slot in parsed.slots) {
                    if (slot.weekday !in 1..7) continue
                    if (week > 0 && !weeksInclude(slot.weeks, week)) continue
                    for ((start, end) in runs(slot.periods)) {
                        val id = "$kind|$index|${slot.weekday}|$start"
                        if (out.any { it.id == id }) continue
                        addSession(
                            id = id,
                            name = parsed.title,
                            teacher = parsed.teacher,
                            room = slot.room.ifBlank { parsed.room },
                            category = "实验",
                            weekday = slot.weekday,
                            start = start,
                            end = end,
                            weeks = slot.weeks.ifBlank { parsed.weeks },
                            kind = kind,
                            labCourse = parsed.courseName,
                            labProject = parsed.projectName,
                            labBatch = parsed.batch,
                            note = parsed.note,
                        )
                    }
                }
            }
        }
        appendExtras(table.labs, ResolvedSession.KIND_LAB)
        appendExtras(table.practice, ResolvedSession.KIND_PRACTICE)

        // 3) 冲突互记：同日 + 不同课名 + 区间重叠（`adapters.ts:586-596`）
        val conflicts = MutableList(out.size) { mutableListOf<String>() }
        for (i in out.indices) {
            for (j in i + 1 until out.size) {
                val a = out[i]
                val b = out[j]
                if (a.weekday != b.weekday || a.courseName == b.courseName) continue
                if (a.startPeriod <= b.endPeriod && b.startPeriod <= a.endPeriod) {
                    conflicts[i] += b.id
                    conflicts[j] += a.id
                }
            }
        }
        val marked = out.mapIndexed { idx, session ->
            if (conflicts[idx].isEmpty()) session else session.copy(conflictIds = conflicts[idx])
        }
        return marked.sortedWith(compareBy({ it.weekday }, { it.startPeriod }, { it.courseName }))
    }

    /** 本周概览：上了几门课 + 几组冲突（同组重叠只算一次，`adapters.ts:599-617`）。 */
    fun weekSummary(sessions: List<ResolvedSession>): Pair<Int, Int> {
        val names = sessions.map { it.courseName }.toSet()
        val byId = sessions.associateBy { it.id }
        val groups = mutableSetOf<String>()
        for (s in sessions) {
            for (cid in s.conflictIds) {
                val o = byId[cid] ?: continue
                val from = minOf(s.startPeriod, o.startPeriod)
                val to = maxOf(s.endPeriod, o.endPeriod)
                groups += "${s.weekday}|$from|$to"
            }
        }
        return names.size to groups.size
    }

    /** 冲突分组（`adapters.ts:623-636`）。 */
    fun conflictGroups(sessions: List<ResolvedSession>): List<ConflictGroup> {
        data class Accum(var day: Int, var start: Int, var end: Int, val items: MutableList<ResolvedSession>)
        val out = mutableListOf<Accum>()
        for (s in sessions) {
            if (s.conflictIds.isEmpty()) continue
            val g = out.firstOrNull { it.day == s.weekday && s.startPeriod <= it.end && it.start <= s.endPeriod }
            if (g != null) {
                if (g.items.none { it.id == s.id }) g.items += s
                g.start = minOf(g.start, s.startPeriod)
                g.end = maxOf(g.end, s.endPeriod)
            } else {
                out += Accum(s.weekday, s.startPeriod, s.endPeriod, mutableListOf(s))
            }
        }
        return out.filter { it.items.size > 1 }
            .map { ConflictGroup(it.day, it.start, it.end, it.items) }
            .sortedWith(compareBy({ it.day }, { it.start }))
    }

    fun parseMinutes(hhmm: String): Int? {
        val parts = hhmm.split(":")
        if (parts.size != 2) return null
        val h = parts[0].toIntOrNull() ?: return null
        val m = parts[1].toIntOrNull() ?: return null
        return h * 60 + m
    }

    fun nowMinutes(now: LocalTime = LocalTime.now()): Int = now.hour * 60 + now.minute

    fun daysUntilExam(examDate: String, today: LocalDate = LocalDate.now()): Int? {
        val m = Regex("(\\d{4})[-/.](\\d{1,2})[-/.](\\d{1,2})").find(examDate) ?: return null
        val d = runCatching {
            LocalDate.of(m.groupValues[1].toInt(), m.groupValues[2].toInt(), m.groupValues[3].toInt())
        }.getOrNull() ?: return null
        return ChronoUnit.DAYS.between(today, d).toInt()
    }

    internal fun examRows(exams: List<ExamItem>, today: LocalDate): List<Pair<ExamItem, Int?>> =
        examsSorted(exams).map { it to daysUntilExam(it.date, today) }

    fun examStartMinute(examTime: String): Int? =
        Regex("""(?<!\d)([01]?\d|2[0-3])[:：]([0-5]\d)(?!\d)""").find(examTime)?.let {
            it.groupValues[1].toInt() * 60 + it.groupValues[2].toInt()
        }

    /** 考试结束时刻（当日分钟数）：取时间段里的第二个 HH:mm；只有单个时刻时返回 null。 */
    fun examEndMinute(examTime: String): Int? =
        Regex("""(?<!\d)([01]?\d|2[0-3])[:：]([0-5]\d)(?!\d)""").findAll(examTime).elementAtOrNull(1)?.let {
            it.groupValues[1].toInt() * 60 + it.groupValues[2].toInt()
        }

    fun daysUntilExam(examDate: String, examTime: String, today: LocalDate, now: LocalTime): Int? {
        val days = daysUntilExam(examDate, today)
        val start = examStartMinute(examTime)
        return if (days == 0 && start != null && nowMinutes(now) > start) -1 else days
    }
}

// ── 空闲教室模型 ──────────────────────────────────────────────────────────────

data class ClassroomSlotDef(
    val index: Int,
    val label: String,
    val shortLabel: String,
    val startUnit: Int,
    val endUnit: Int,
    val startTime: String,
    val endTime: String,
    val endMinutes: Int,
)

data class ClassroomWeek(
    val weekOfSemester: String,
    val startDay: String,
    val endDay: String,
)

data class ClassroomMeta(
    val campus: String,
    val campuses: List<String>,
    val buildings: List<String>,
    val weeks: List<ClassroomWeek>,
    val fetchedAt: Long = 0L,
)

data class ClassroomSlotItem(
    val building: String,
    val classroom: String,
    val campus: String,
    val roomType: String,
    val seat: Int,
    val freeSlots: List<Boolean>,
)

data class ClassroomDayResult(
    val campus: String,
    val building: String,
    val date: String,
    val items: List<ClassroomSlotItem>,
    val fetchedAt: Long = 0L,
)

// ── 学习通模型 ────────────────────────────────────────────────────────────────

data class ChaoxingWork(
    val title: String,
    val courseId: String,
    val workId: String,
    val clazzId: String,
    val url: String,
    val status: String,
    val uncommitted: Boolean,
    val expired: Boolean,
    val course: String,
    val leftTime: String,
)

data class ChaoxingExam(
    val title: String,
    val courseId: String,
    val examId: String,
    val classId: String,
    val url: String,
    val status: String,
    val finished: Boolean,
    val expired: Boolean,
    val course: String,
    val timeLeft: String,
)

data class ChaoxingCourse(
    val courseId: String,
    val clazzId: String,
    val courseName: String,
    val fullCourseName: String = "",
    val cpi: String = "",
    val teacherName: String = "",
    /** 课程资料页 `enc`（`chaoxing.ts:94`，用于 stu-datalist 的 `enc` 参数）。 */
    val enc: String = "",
    /** 任务点进度页 `pEnc`（`chaoxing.ts:95`，6 小时缓存，见 `ChaoxingParser.normalizeProgress`）。 */
    val pEnc: String = "",
)

data class ChaoxingTodo(
    val key: String,
    val kind: String, // "work" | "exam" | "activity"
    val title: String,
    val course: String,
    val status: String,
    val timeText: String,
    val minutesLeft: Int?,
    val urgent: Boolean,
    val url: String,
    val courseId: String = "",
)

/**
 * 课堂活动（`chaoxing.ts:44-57` 的 `ChaoxingActivity`）。
 *
 * `activeType` 是超星的数字活动类型（2 签到 / 4 抢答 / 43 投票 …），
 * `type` 是本地化文案；`isNonTaskActivity` 按 `activeType` 优先判定。
 */
data class ChaoxingActivity(
    val activeId: String,
    val activeType: String = "",
    val title: String,
    val type: String,
    val status: String,
    val courseName: String,
    val courseId: String,
    val clazzId: String,
    val ongoing: Boolean,
    val finished: Boolean,
    val endTime: String = "",
    val url: String,
)

/** 课程任务点进度（`chaoxing.ts:59-68` 的 `ChaoxingCourseProgress`）。 */
data class ChaoxingCourseProgress(
    val courseId: String,
    val clazzId: String,
    val courseName: String,
    val teacherName: String,
    val completedTasks: Int,
    val totalTasks: Int,
    /** `null` = 无任务点（0/0），UI 显示「—」。 */
    val percent: Int?,
    val url: String,
)

/** 资料条目（`chaoxing.ts:97-108` 的 `ChaoxingCourseMaterialItem`）。 */
data class ChaoxingCourseMaterialItem(
    val dataId: String,
    val objectId: String = "",
    val name: String,
    /** `folder` | `file` */
    val kind: String,
    val ext: String = "",
    val sizeText: String = "",
    val dateText: String = "",
    val folderEnc: String = "",
    val previewUrl: String = "",
    val downloadUrl: String = "",
)

data class ChaoxingCourseMaterialsResult(
    val loggedIn: Boolean = false,
    val authRequired: Boolean = false,
    val courseId: String = "",
    val clazzId: String = "",
    val folderId: String = "",
    val items: List<ChaoxingCourseMaterialItem> = emptyList(),
    val fetchedAt: Long = 0L,
    val error: String? = null, // "network" | "parse"
)

/** 课堂活动抓取结果（`types.ts:94` 的 `ChaoxingActivitiesResult`）。 */
data class ChaoxingActivitiesResult(
    val loggedIn: Boolean = false,
    val authRequired: Boolean = false,
    val stale: Boolean = false,
    val courses: List<ChaoxingCourse> = emptyList(),
    val activities: List<ChaoxingActivity> = emptyList(),
    val fetchedAt: Long = 0L,
    val error: String? = null, // "network" | "parse"
)

/** 任务点进度抓取结果（`types.ts:95` 的 `ChaoxingProgressResult`）。 */
data class ChaoxingProgressResult(
    val loggedIn: Boolean = false,
    val authRequired: Boolean = false,
    val stale: Boolean = false,
    val courses: List<ChaoxingCourse> = emptyList(),
    val progress: List<ChaoxingCourseProgress> = emptyList(),
    val fetchedAt: Long = 0L,
    val error: String? = null, // "network" | "parse"
)

/** 学习通恢复状态提示（`types.ts:138-142` 的 `ChaoxingRecoveryInfo`）。 */
data class ChaoxingRecoveryInfo(
    /** `recovering` | `retryable` | `no_credential` | `risk_required` | `manual_required` */
    val state: String,
    val message: String = "",
    /** 原仓 retryable 状态的 `retryAt` 时间戳（毫秒，可选，用于诊断/展示）。 */
    val retryAt: Long? = null,
)

/**
 * 学习通待办总览（`types.ts:144-155` 的 `ChaoxingDashboard`）。
 *
 * `error` / `failedSection` / `stale` / `cachedSectionAt` / `recovery` 用于 D1 的错误横幅：
 * 只失败一半时保留另一半的真实数据，并把失败部分换成上次缓存；双路失败时保留全量缓存并标 `stale=true`。
 */
data class ChaoxingDashboardData(
    val loggedIn: Boolean = false,
    val works: List<ChaoxingWork> = emptyList(),
    val exams: List<ChaoxingExam> = emptyList(),
    val courses: List<ChaoxingCourse> = emptyList(),
    val fetchedAt: Long = 0L,
    val authRequired: Boolean = false,
    /** `network` | `parse`；null = 本次同步全部成功。 */
    val error: String? = null,
    /** `works` | `exams`；空串 = 无失败分区。 */
    val failedSection: String = "",
    val stale: Boolean = false,
    val cachedSectionAt: Long = 0L,
    val recovery: ChaoxingRecoveryInfo? = null,
)
