package cn.edu.haust.campusassistant.feature.study

import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneId
import kotlin.math.ceil

/**
 * 学习通仪表盘的纯规则函数（与 UI 解耦，便于单测）。
 *
 * 全部逐条对齐 `harmony/ref-kexiaomiao/apps/web/src/pages/Dashboard.tsx` 与
 * `android/lib/chaoxing.ts` 中的同名逻辑：
 * - 倒计时徽章：[formatCountdown]（`Dashboard.tsx:95-126`）
 * - 文件大小与保存时间：[formatFileSize] / [formatSavedTime]（`Dashboard.tsx:48-63`）
 * - 考试进行中判定：[isExamInProgress]（`chaoxing.ts:340-376`）
 * - 课堂活动转待办：[activityToTodo]（`Dashboard.tsx:514-534`）
 */
object ChaoxingRules {

    data class CountdownBadge(
        val main: String,
        val unit: String,
        val short: String,
        /** `urgent` | `soon` | `normal` */
        val level: String,
    )

    /** `formatCountdown`（`Dashboard.tsx:95-146`）。 */
    fun formatCountdown(
        minutes: Int?,
        fallbackText: String = "",
        now: Long = System.currentTimeMillis(),
    ): CountdownBadge? {
        var resolvedMinutes = minutes
        val window = parseExamWindow(fallbackText)
        if (window != null) {
            if (now < window.startMs) {
                val waitMins = ceil((window.startMs - now) / 60_000.0).toInt().coerceAtLeast(1)
                if (waitMins < 60) {
                    return CountdownBadge(waitMins.toString(), "分后开考", "${waitMins}分后开考", "soon")
                }
                if (waitMins < 24 * 60) {
                    val h = waitMins / 60
                    return CountdownBadge(h.toString(), "小时后", "${h}h 后开考", "soon")
                }
                val days = waitMins / 1440
                if (days <= 3) {
                    return CountdownBadge(days.toString(), "天后开考", "${days}天后开考", "normal")
                }
                val d = Instant.ofEpochMilli(window.startMs).atZone(ZoneId.systemDefault()).toLocalDate()
                val md = "${d.monthValue}/${d.dayOfMonth}"
                return CountdownBadge(md, "开考", "$md 开考", "normal")
            }
            if (window.endMs != null && resolvedMinutes == null) {
                resolvedMinutes = ceil((window.endMs - now) / 60_000.0).toInt().coerceAtLeast(0)
            }
        }
        if (resolvedMinutes == null) {
            val clean = fallbackText.replace(Regex("^剩余[：:]?"), "").trim()
            if (clean.isEmpty()) return null
            val compact = if (clean.length > 10) "${clean.take(9)}…" else clean
            return CountdownBadge(main = compact.take(6), unit = "", short = compact, level = "normal")
        }
        if (resolvedMinutes <= 0) return CountdownBadge(main = "即将", unit = "截止", short = "即将截止", level = "urgent")
        if (resolvedMinutes < 60) {
            return CountdownBadge(main = resolvedMinutes.toString(), unit = "分钟", short = "剩 $resolvedMinutes 分钟", level = "urgent")
        }
        if (resolvedMinutes < 24 * 60) {
            val h = resolvedMinutes / 60
            val m = resolvedMinutes % 60
            return CountdownBadge(
                main = h.toString(),
                unit = if (m >= 30) "小时+" else "小时",
                short = if (m > 0) "剩 ${h}h ${m}m" else "剩 $h 小时",
                level = "urgent",
            )
        }
        val days = resolvedMinutes / 1440
        val remH = (resolvedMinutes % 1440) / 60
        return if (days <= 3) {
            CountdownBadge(
                main = days.toString(),
                unit = "天后",
                short = if (remH > 0) "$days 天 ${remH}h" else "$days 天后",
                level = "soon",
            )
        } else {
            CountdownBadge(main = days.toString(), unit = "天后", short = "$days 天后", level = "normal")
        }
    }

    private val EXPIRED_EXAM_RE = Regex("已过期|已截止|已结束|超时|逾期|无法提交|不能提交")

    /** 检查考试是否已结束或超出作答时间窗（`chaoxing.ts:137-148`）。 */
    fun isExamExpired(exam: ChaoxingExam, now: Long = System.currentTimeMillis()): Boolean {
        if (exam.expired) return true
        val status = exam.status.trim()
        val timeLeft = exam.timeLeft.trim()
        if (EXPIRED_EXAM_RE.containsMatchIn(status) || EXPIRED_EXAM_RE.containsMatchIn(timeLeft)) return true
        val window = parseExamWindow(timeLeft)
        return window?.endMs != null && now > window.endMs
    }

    /** `formatFileSize`（`Dashboard.tsx:48-53`）。 */
    fun formatFileSize(bytes: Long): String {
        if (bytes <= 0L) return ""
        if (bytes < 1024L) return "$bytes B"
        if (bytes < 1024L * 1024L) return String.format("%.1f KB", bytes / 1024.0)
        return String.format("%.2f MB", bytes / (1024.0 * 1024.0))
    }

    /** `formatSavedTime`（`Dashboard.tsx:55-63`）。 */
    fun formatSavedTime(ts: Long, now: Long = System.currentTimeMillis()): String {
        if (ts <= 0L) return ""
        val diffMin = ((now - ts) / 60_000L).coerceAtLeast(0L)
        if (diffMin < 1) return "刚刚"
        if (diffMin < 60) return "$diffMin 分钟前"
        val diffH = diffMin / 60
        if (diffH < 24) return "$diffH 小时前"
        val d = Instant.ofEpochMilli(ts).atZone(ZoneId.systemDefault()).toLocalDate()
        return "${d.monthValue}/${d.dayOfMonth}"
    }

    // ── 考试进行中判定 ────────────────────────────────────────────────────────

    private val EXAM_NOT_STARTED_RE = Regex("未开始|尚未开始|待开始|未开考|距(?:离)?(?:开考|开始)")
    private val EXAM_IN_PROGRESS_RE = Regex("进行中|答题中|考试中")

    private val DATE_TIME_RE = Regex("(\\d{4}[-/]\\d{1,2}[-/]\\d{1,2})\\s+(\\d{1,2}:\\d{2}(?::\\d{2})?)")
    private val TIME_ONLY_RE = Regex("^\\s*[-~～至到]\\s*(\\d{1,2}:\\d{2}(?::\\d{2})?)")

    private fun parseLocalDateTimeMs(datePart: String, timePart: String): Long? {
        val d = Regex("^(\\d{4})[-/](\\d{1,2})[-/](\\d{1,2})$").matchEntire(datePart) ?: return null
        val t = Regex("^(\\d{1,2}):(\\d{2})(?::(\\d{2}))?$").matchEntire(timePart) ?: return null
        return runCatching {
            LocalDateTime.of(
                d.groupValues[1].toInt(),
                d.groupValues[2].toInt(),
                d.groupValues[3].toInt(),
                t.groupValues[1].toInt(),
                t.groupValues[2].toInt(),
                t.groupValues[3].ifBlank { "0" }.toInt(),
            ).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
        }.getOrNull()
    }

    data class ExamWindow(val startMs: Long, val endMs: Long?)

    /** `parseExamWindowMs`（`chaoxing.ts:323-337`）：支持完整两段与同日简写。 */
    fun parseExamWindow(text: String): ExamWindow? {
        val matches = DATE_TIME_RE.findAll(text).toList()
        if (matches.isEmpty()) return null
        val startMs = parseLocalDateTimeMs(matches[0].groupValues[1], matches[0].groupValues[2]) ?: return null
        if (matches.size >= 2) {
            return ExamWindow(startMs, parseLocalDateTimeMs(matches[1].groupValues[1], matches[1].groupValues[2]))
        }
        val after = text.substring(matches[0].range.last + 1)
        val sameDay = TIME_ONLY_RE.find(after)?.groupValues?.getOrNull(1)
        return ExamWindow(startMs, sameDay?.let { parseLocalDateTimeMs(matches[0].groupValues[1], it) })
    }

    /**
     * 仅当短窗口限时考试进入「开考前 30 分钟 ～ 考试结束」时返回 true；
     * 长达数天的开放测评/未开始考试不触发（`chaoxing.ts:340-376`）。
     */
    fun isExamInProgress(exam: ChaoxingExam, now: Long = System.currentTimeMillis()): Boolean {
        if (exam.finished || exam.expired) return false
        val status = exam.status.trim()
        val timeLeft = exam.timeLeft.trim()
        val combined = "$status $timeLeft"

        val window = parseExamWindow(timeLeft)
        if (window != null) {
            val preWindowStart = window.startMs - 30 * 60 * 1000L
            if (now < preWindowStart) return false
            val endMs = window.endMs
            if (endMs != null) {
                if (now > endMs) return false
                val durationMs = endMs - window.startMs
                val remainingMs = endMs - now
                if (durationMs > 6 * 60 * 60 * 1000L && remainingMs > 3 * 60 * 60 * 1000L) return false
            }
            return true
        }

        val untilStart = Regex("(?:距(?:离)?(?:开考|开始)(?:还有)?)\\s*([^\\s,，。]+)").find(combined)
        if (untilStart != null) {
            val mins = ChaoxingParser.parseLeftTimeMinutes(untilStart.groupValues[1])
            return mins != null && mins <= 30
        }

        if (EXAM_NOT_STARTED_RE.containsMatchIn(combined)) return false
        if (EXAM_IN_PROGRESS_RE.containsMatchIn(status) || timeLeft.contains("剩余")) {
            val leftMins = ChaoxingParser.parseLeftTimeMinutes(timeLeft)
            if (leftMins != null && leftMins > 180) return false
            return true
        }
        return false
    }

    /** 暂停学习通无感续登的命中原因（`chaoxing.ts:389-398`）。 */
    enum class ExamReloginBlock { EXAM_SAFE, ACTIVE_EXAM }

    /** 是否存在正在进行或距开考不足 30 分钟且未手动勾选完成的考试（`chaoxing.ts:378-387`）。 */
    fun hasActiveChaoxingExam(
        dash: ChaoxingDashboardData?,
        now: Long = System.currentTimeMillis(),
        manualDone: Map<String, Long> = emptyMap(),
    ): Boolean {
        val exams = dash?.exams.orEmpty()
        if (exams.isEmpty()) return false
        return exams.any { exam ->
            if (manualDone.containsKey(ChaoxingParser.examKey(exam))) return@any false
            isExamInProgress(exam, now)
        }
    }

    /** 检查是否应阻止学习通无感续登（`chaoxing.ts:389-398` 的 `shouldBlockChaoxingSilentRelogin`）。 */
    fun shouldBlockChaoxingSilentRelogin(
        examSafeMode: Boolean,
        dash: ChaoxingDashboardData?,
        now: Long = System.currentTimeMillis(),
        manualDone: Map<String, Long> = emptyMap(),
    ): ExamReloginBlock? = when {
        examSafeMode -> ExamReloginBlock.EXAM_SAFE
        hasActiveChaoxingExam(dash, now, manualDone) -> ExamReloginBlock.ACTIVE_EXAM
        else -> null
    }

    // ── 课堂活动 → 待办 ──────────────────────────────────────────────────────

    /**
     * 进行中的课堂活动转成待办项（`Dashboard.tsx:514-534`）。
     *
     * `endTime` 为 10–13 位纯数字时按秒/毫秒解析，否则按 `yyyy-MM-dd HH:mm` 解析；
     * 解析失败时 `minutes = null`（显示「进行中」而不是编造倒计时）。
     */
    fun activityToTodo(activity: ChaoxingActivity, now: Long = System.currentTimeMillis()): ChaoxingTodo? {
        if (!activity.ongoing) return null
        val end = activity.endTime.trim()
        val timestamp: Long? = when {
            Regex("^\\d{10,13}$").matches(end) ->
                end.toLongOrNull()?.let { if (end.length == 10) it * 1000L else it }
            end.isNotEmpty() -> parseEndTime(end)
            else -> null
        }
        val minutes = timestamp?.let { ceil((it - now) / 60_000.0).toInt().coerceAtLeast(0) }
        return ChaoxingTodo(
            key = ChaoxingParser.activityKey(activity),
            kind = "activity",
            title = activity.title,
            course = activity.courseName,
            status = activity.status,
            timeText = activity.status,
            minutesLeft = minutes,
            urgent = minutes != null && minutes <= 1440,
            url = activity.url,
            courseId = activity.courseId,
        )
    }

    internal fun completeCourseName(name: String, courseId: String, namesById: Map<String, String>): String {
        val trimmed = name.trim()
        if (trimmed.isNotEmpty() && !trimmed.endsWith("...") && !trimmed.endsWith("…")) return name
        return namesById[courseId].orEmpty().ifBlank { name }
    }

    private fun parseEndTime(raw: String): Long? {
        val normalized = raw.replace('/', '-').replace('～', '~').trim()
        val candidates = listOf(
            Regex("^(\\d{4}-\\d{1,2}-\\d{1,2})\\s+(\\d{1,2}:\\d{2}(?::\\d{2})?)$"),
            Regex("^(\\d{4}-\\d{1,2}-\\d{1,2})T(\\d{1,2}:\\d{2}(?::\\d{2})?)$"),
        )
        for (re in candidates) {
            val m = re.matchEntire(normalized) ?: continue
            parseLocalDateTimeMs(m.groupValues[1], m.groupValues[2])?.let { return it }
        }
        return parseLocalDateTimeMs(normalized, "00:00")
    }
}
