package top.qianze.campus.feature.study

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
)

data class CourseTableData(
    val term: String = "",
    val courses: List<CourseItem> = emptyList(),
    val fetchedAt: Long = 0L,
)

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

    fun mondayOf(date: LocalDate = LocalDate.now()): LocalDate =
        date.with(DayOfWeek.MONDAY)

    fun computeCurrentWeek(anchorWeek: Int, anchorMondayIso: String, today: LocalDate = LocalDate.now()): Int {
        if (anchorWeek > 0 && anchorMondayIso.isNotBlank()) {
            val base = runCatching { LocalDate.parse(anchorMondayIso) }.getOrNull()
            if (base != null) {
                val diffWeeks = ChronoUnit.WEEKS.between(base, mondayOf(today)).toInt()
                return (anchorWeek + diffWeeks).coerceIn(1, 25)
            }
        }
        return 1
    }

    /**
     * 解析教务周次表达式，如 `1-16周`、`1-15单周`、`2-16双周`、`1-4,6-10周`、`第13周`。
     */
    fun weeksInclude(expr: String, week: Int): Boolean {
        val clean = expr.trim()
        if (clean.isEmpty()) return true
        val parts = clean.split(Regex("[,，、;；\\s]+")).map { it.trim() }.filter { it.isNotEmpty() }
        if (parts.isEmpty()) return true
        var parsedAny = false
        for (part in parts) {
            val oddOnly = part.contains("单")
            val evenOnly = part.contains("双")
            val rangeMatch = Regex("(\\d+)\\s*[-~～—–至]\\s*(\\d+)").find(part)
            if (rangeMatch != null) {
                parsedAny = true
                val from = rangeMatch.groupValues[1].toInt()
                val to = rangeMatch.groupValues[2].toInt()
                if (week in from..to) {
                    if (oddOnly && week % 2 == 0) continue
                    if (evenOnly && week % 2 != 0) continue
                    return true
                }
                continue
            }
            val singleMatch = Regex("\\d+").find(part)
            if (singleMatch != null) {
                parsedAny = true
                if (singleMatch.value.toInt() == week) return true
            }
        }
        return !parsedAny
    }

    fun sessionsForWeek(
        table: CourseTableData,
        week: Int,
        dateForBell: LocalDate = LocalDate.now(),
    ): List<ResolvedSession> {
        val out = mutableListOf<ResolvedSession>()
        for (course in table.courses) {
            for ((idx, slot) in course.slots.withIndex()) {
                val weekSpec = slot.weeks.ifBlank { course.weeks }
                if (week > 0 && !weeksInclude(weekSpec, week)) continue
                if (slot.weekday !in 1..7 || slot.periods.isEmpty()) continue
                val sorted = slot.periods.distinct().sorted()
                val startP = sorted.first()
                val endP = sorted.last()
                val startT = periodTime(startP, dateForBell).first
                val endT = periodTime(endP, dateForBell).second
                out.add(
                    ResolvedSession(
                        id = "${course.code.ifBlank { course.name }}-${slot.weekday}-$startP-$endP-$idx",
                        courseName = course.name,
                        teacher = course.teacher,
                        room = slot.room,
                        officialCategory = course.category,
                        weekday = slot.weekday,
                        startPeriod = startP,
                        endPeriod = endP,
                        startTime = startT,
                        endTime = endT,
                        weeks = weekSpec,
                    ),
                )
            }
        }
        return out.sortedWith(compareBy({ it.weekday }, { it.startPeriod }, { it.courseName }))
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
)

data class ChaoxingTodo(
    val key: String,
    val kind: String, // "work" | "exam"
    val title: String,
    val course: String,
    val status: String,
    val timeText: String,
    val minutesLeft: Int?,
    val urgent: Boolean,
    val url: String,
)

data class ChaoxingDashboardData(
    val loggedIn: Boolean = false,
    val works: List<ChaoxingWork> = emptyList(),
    val exams: List<ChaoxingExam> = emptyList(),
    val courses: List<ChaoxingCourse> = emptyList(),
    val fetchedAt: Long = 0L,
)
