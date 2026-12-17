package cn.edu.haust.campusassistant.feature.study

import cn.edu.haust.campusassistant.core.datastore.PushPrefs
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter

/** 一条待触发的本地推送排程（对应参考端 `NativePushScheduleItem`）。 */
data class PushScheduleItem(
    val id: Int,
    val triggerAt: Long,
    val channel: String,
    val title: String,
    val body: String,
    val route: String,
)

/** 一节课程实况会话（对应参考端 `LiveCourseSessionItem`，供 P3 LiveCourseController 消费）。 */
data class LiveCourseSessionItem(
    val name: String,
    val room: String,
    val timeText: String,
    val remindAt: Long,
    val startAt: Long,
    val endAt: Long,
    val muteKey: String,
    val segments: List<Pair<Long, Long>>,
)

/** 排程同步结果（对应参考端 `syncNativePushSchedules` 返回值）。 */
data class PushSyncResult(
    val scheduled: Int,
    val exact: Boolean,
    val nextItem: PushScheduleItem?,
)

/**
 * 本地推送排程纯逻辑 —— 逐条翻译参考端 `apps/web/src/android/lib/native-push.ts`
 * 的 `stablePushId`、`buildNativePushSchedules`、`buildLiveCourseSessions` 与
 * `formatNextTrigger`。
 *
 * ## 为什么放在 `feature:study`
 * 排程需要课表（`CourseTableData`/`BellSchedule`）、考试（`ExamItem`）与学习通
 * （`ChaoxingDashboardData`/`ChaoxingParser`）三类模型；它们都在本模块。放在此处
 * 可以让 JVM 单测直接构造模型断言，不必把三套模型复制到 `core:common`。
 *
 * ## 时间口径
 * 参考端 JS 用 `new Date(y, m-1, d, h, min)`（设备本地时区）。这里同样使用
 * `ZoneId.systemDefault()`，保证「07:30 早报」是用户本地时间。
 */
object PushSchedule {

    const val CHANNEL_COURSE = "haust_course"
    const val CHANNEL_EXAM = "haust_exam"
    const val CHANNEL_POWER = "haust_power"
    const val CHANNEL_DIGEST = "haust_digest"

    const val ROUTE_HOME = "home"
    const val ROUTE_SCHEDULE = "schedule"
    const val ROUTE_EXAM = "exam"
    const val ROUTE_DASHBOARD = "dashboard"
    const val ROUTE_NOTICES = "notices"
    const val ROUTE_CHARGERS = "chargers"

    private val ROUTES = setOf(
        ROUTE_HOME, ROUTE_SCHEDULE, ROUTE_EXAM, ROUTE_DASHBOARD, ROUTE_NOTICES, ROUTE_CHARGERS,
    )

    /** 通知点击路由归一化：未知值返回 null（由调用方决定兜底到首页或忽略）。 */
    fun normalizeRoute(raw: String?): String? = raw?.trim()?.takeIf { it in ROUTES }

    /** 稳定 31 位正整数哈希（FNV-1a 32bit），避免冲突且不溢出 PendingIntent requestCode。 */
    fun stablePushId(key: String): Int {
        var h = 2166136261u
        for (ch in key) {
            h = h xor ch.code.toUInt()
            h *= 16777619u
        }
        val positive = (h % 2_000_000_000u).toInt()
        return if (positive > 0) positive else 1
    }

    private val DATE_RE = Regex("(\\d{4})[-/.](\\d{1,2})[-/.](\\d{1,2})")
    private val TIME_RE = Regex("(\\d{1,2})[:：](\\d{2})")
    private val FULL_DT_RE = Regex("(\\d{4})[-/.年](\\d{1,2})[-/.月](\\d{1,2})[日\\sT]+(\\d{1,2})[:：](\\d{2})")
    private val SHORT_DT_RE = Regex("(\\d{1,2})[-/.月](\\d{1,2})[日\\s]+(\\d{1,2})[:：](\\d{2})")

    private fun zone(): ZoneId = ZoneId.systemDefault()

    private fun parseHm(raw: String): Pair<Int, Int>? {
        val m = Regex("^(\\d{1,2}):(\\d{2})$").matchEntire(raw.trim()) ?: return null
        val h = m.groupValues[1].toIntOrNull() ?: return null
        val min = m.groupValues[2].toIntOrNull() ?: return null
        if (h !in 0..23 || min !in 0..59) return null
        return h to min
    }

    private fun epochAt(date: LocalDate, h: Int, min: Int): Long =
        LocalDateTime.of(date, LocalTime.of(h, min)).atZone(zone()).toInstant().toEpochMilli()

    private fun epochAt(dateTime: LocalDateTime): Long =
        dateTime.atZone(zone()).toInstant().toEpochMilli()

    private fun dateOf(ms: Long): LocalDate =
        Instant.ofEpochMilli(ms).atZone(zone()).toLocalDate()

    private fun weekday1To7(date: LocalDate): Int = date.dayOfWeek.value // ISO: Monday=1..Sunday=7

    private fun formatDateKey(date: LocalDate): String =
        "%04d-%02d-%02d".format(date.year, date.monthValue, date.dayOfMonth)

    private fun formatShortTime(ms: Long): String =
        Instant.ofEpochMilli(ms).atZone(zone()).toLocalTime().format(DateTimeFormatter.ofPattern("HH:mm"))

    private fun parseExamTimestamp(exam: ExamItem): Long? {
        val m = DATE_RE.find("${exam.date} ${exam.time}") ?: return null
        val y = m.groupValues[1].toIntOrNull() ?: return null
        val mo = m.groupValues[2].toIntOrNull() ?: return null
        val d = m.groupValues[3].toIntOrNull() ?: return null
        val t = TIME_RE.find(exam.time)
        val hh = t?.groupValues?.get(1)?.toIntOrNull() ?: 9
        val mm = t?.groupValues?.get(2)?.toIntOrNull() ?: 0
        val date = runCatching { LocalDate.of(y, mo, d) }.getOrNull() ?: return null
        return epochAt(date, hh.coerceIn(0, 23), mm.coerceIn(0, 59))
    }

    /**
     * 宽松解析学习通/考试时间：完整日期时间 → 短月日（取基准年）→ ISO →
     * 相对时长（`剩余 2小时30分钟`，以 `baseMs` 为基准）。
     */
    fun parseFlexibleDateTime(raw: String?, fallbackLeft: String?, baseMs: Long): Long? {
        val text = raw.orEmpty().trim()
        if (text.isNotEmpty()) {
            FULL_DT_RE.find(text)?.let { m ->
                val y = m.groupValues[1].toIntOrNull()
                val mo = m.groupValues[2].toIntOrNull()
                val d = m.groupValues[3].toIntOrNull()
                val h = m.groupValues[4].toIntOrNull()
                val min = m.groupValues[5].toIntOrNull()
                if (y != null && mo != null && d != null && h != null && min != null) {
                    val date = runCatching { LocalDate.of(y, mo, d) }.getOrNull()
                    if (date != null) return epochAt(date, h.coerceIn(0, 23), min.coerceIn(0, 59))
                }
            }
            SHORT_DT_RE.find(text)?.let { m ->
                val mo = m.groupValues[1].toIntOrNull()
                val d = m.groupValues[2].toIntOrNull()
                val h = m.groupValues[3].toIntOrNull()
                val min = m.groupValues[4].toIntOrNull()
                if (mo != null && d != null && h != null && min != null) {
                    val baseYear = dateOf(baseMs).year
                    val date = runCatching { LocalDate.of(baseYear, mo, d) }.getOrNull()
                    if (date != null) return epochAt(date, h.coerceIn(0, 23), min.coerceIn(0, 59))
                }
            }
            val iso = text.replace('-', '/')
            runCatching {
                val parsed = LocalDateTime.parse(iso, DateTimeFormatter.ofPattern("yyyy/M/d H:mm"))
                return epochAt(parsed)
            }
            runCatching {
                val parsed = LocalDateTime.parse(iso, DateTimeFormatter.ofPattern("yyyy/M/d H:mm:ss"))
                return epochAt(parsed)
            }
        }
        val mins = ChaoxingParser.parseLeftTimeMinutes(fallbackLeft.orEmpty())
        if (mins != null && mins > 0) return baseMs + mins * 60_000L
        return null
    }

    /**
     * 计算未来所有待触发的本地通知（`buildNativePushSchedules` 1:1 移植）。
     *
     * - 未来 7 天：请假/上课提醒（仅在关闭全程实况时）与每日早报
     * - 考试倒计时：教务考试 + 学习通考试（未来 30 天，24h / 1h）
     * - 学习通作业截止：未提交且未过期（未来 14 天，24h / 2h）
     */
    fun build(
        table: CourseTableData?,
        currentWeek: Int,
        exams: List<ExamItem>,
        chaoxing: ChaoxingDashboardData?,
        prefs: PushPrefs,
        nowMs: Long,
    ): List<PushScheduleItem> {
        if (!prefs.enabled) return emptyList()
        val items = ArrayList<PushScheduleItem>()
        val minTrigger = nowMs + 15_000L
        val today = dateOf(nowMs)
        val todayWeekday = weekday1To7(today)

        val upcomingExams = exams
            .mapNotNull { ex -> parseExamTimestamp(ex)?.let { ex to it } }
            .filter { it.second > nowMs }
            .sortedBy { it.second }

        val hasKnownWeek = currentWeek in 1..30
        val hasCourses = table != null && table.courses.isNotEmpty() && hasKnownWeek
        val digestHm = parseHm(prefs.digestTime) ?: (7 to 30)

        if (hasCourses || prefs.digest) {
            for (dayOffset in 0 until 7) {
                val dayDate = today.plusDays(dayOffset.toLong())
                val dayKey = formatDateKey(dayDate)
                val weekday = weekday1To7(dayDate)
                val weekDelta = (todayWeekday - 1 + dayOffset) / 7
                val weekNum = if (hasKnownWeek) (currentWeek + weekDelta).coerceIn(1, 20) else 0
                val daySessions = if (hasCourses) {
                    BellSchedule.sessionsForWeek(table!!, weekNum, dayDate)
                        .filter { it.weekday == weekday }
                        .sortedBy { it.startPeriod }
                } else {
                    emptyList()
                }

                // 开启全程实况胶囊时，上课提醒由 LiveCourseController 统一管理，避免重复
                if (prefs.course && !prefs.liveCourse && daySessions.isNotEmpty()) {
                    val seenSlot = HashSet<String>()
                    for (sess in daySessions) {
                        val slotKey = "$dayKey:${sess.startPeriod}:${sess.courseName}"
                        if (!seenSlot.add(slotKey)) continue
                        val startStr = sess.startTime
                        val hm = parseHm(startStr) ?: continue
                        val classStart = epochAt(dayDate, hm.first, hm.second)
                        val triggerAt = classStart - prefs.courseLeadMinutes * 60_000L
                        if (triggerAt <= minTrigger) continue
                        val roomLabel = if (sess.room.isNotBlank()) " · ${sess.room}" else ""
                        items.add(
                            PushScheduleItem(
                                id = stablePushId("course:$dayKey:${sess.startPeriod}:${sess.courseName}"),
                                triggerAt = triggerAt,
                                channel = CHANNEL_COURSE,
                                title = "即将上课 · ${sess.courseName}",
                                body = "$startStr 开课（第 ${sess.startPeriod}-${sess.endPeriod} 节）$roomLabel",
                                route = ROUTE_SCHEDULE,
                            ),
                        )
                    }
                }

                if (prefs.digest) {
                    val digestAt = epochAt(dayDate, digestHm.first, digestHm.second)
                    if (digestAt > minTrigger) {
                        val parts = ArrayList<String>()
                        if (daySessions.isNotEmpty()) {
                            val first = daySessions.first()
                            val room = if (first.room.isNotBlank()) "（${first.room}）" else ""
                            parts.add("今日 ${daySessions.size} 节课，首节 ${first.startTime} ${first.courseName}$room")
                        } else if (hasCourses) {
                            parts.add("今日无课，可自由安排自习或休息")
                        }
                        val nearExam = upcomingExams.firstOrNull { (_, ts) ->
                            ts - digestAt <= 7L * 86_400_000L && ts > digestAt
                        }
                        if (nearExam != null) {
                            val days = maxOf(0L, Math.ceil((nearExam.second - digestAt) / 86_400_000.0).toLong())
                            parts.add(
                                if (days <= 0) "今日考试：${nearExam.first.name}"
                                else "近期考试：${nearExam.first.name}（$days 天后）",
                            )
                        }
                        if (parts.isNotEmpty()) {
                            items.add(
                                PushScheduleItem(
                                    id = stablePushId("digest:$dayKey"),
                                    triggerAt = digestAt,
                                    channel = CHANNEL_DIGEST,
                                    title = if (weekNum > 0) "科小喵早报 · 第 $weekNum 周" else "科小喵早报",
                                    body = parts.joinToString("；"),
                                    route = ROUTE_SCHEDULE,
                                ),
                            )
                        }
                    }
                }
            }
        }

        // 2. 考试倒计时（未来 30 天）
        if (prefs.exam) {
            val horizon = nowMs + 30L * 86_400_000L
            for ((ex, ts) in upcomingExams) {
                if (ts > horizon) continue
                val place = listOfNotNull(
                    ex.room.takeIf { it.isNotBlank() },
                    ex.seat.takeIf { it.isNotBlank() }?.let { "${it}座" },
                ).joinToString(" ")
                val milestones = listOf(
                    Triple(24L * 3_600_000L, "24h", "明天即将开考"),
                    Triple(60L * 60_000L, "1h", "1 小时后开考"),
                )
                for ((leadMs, tag, label) in milestones) {
                    val triggerAt = ts - leadMs
                    if (triggerAt <= minTrigger) continue
                    val timeText = ex.time.ifBlank { formatShortTime(ts) }
                    items.add(
                        PushScheduleItem(
                            id = stablePushId("exam:${ex.name}:${ex.date}:$tag"),
                            triggerAt = triggerAt,
                            channel = CHANNEL_EXAM,
                            title = "考试提醒 · ${ex.name}",
                            body = "$label（${ex.date} $timeText）" + if (place.isNotEmpty()) " · $place" else "",
                            route = ROUTE_EXAM,
                        ),
                    )
                }
            }

            val cxFetchedAt = chaoxing?.fetchedAt?.takeIf { it > 0L } ?: nowMs
            for (ex in chaoxing?.exams.orEmpty()) {
                if (ex.finished || ex.expired) continue
                val ts = parseFlexibleDateTime("", ex.timeLeft, cxFetchedAt) ?: continue
                if (ts <= nowMs || ts > horizon) continue
                val milestones = listOf(
                    Triple(24L * 3_600_000L, "24h", "距离学习通考试截止还有 24 小时"),
                    Triple(2L * 3_600_000L, "2h", "距离学习通考试截止还有 2 小时"),
                )
                for ((leadMs, tag, label) in milestones) {
                    val triggerAt = ts - leadMs
                    if (triggerAt <= minTrigger) continue
                    items.add(
                        PushScheduleItem(
                            id = stablePushId("cx-exam:${ex.courseId}:${ex.examId.ifBlank { ex.title }}:$tag"),
                            triggerAt = triggerAt,
                            channel = CHANNEL_EXAM,
                            title = "学习通考试 · ${ex.title}",
                            body = (if (ex.course.isNotBlank()) "${ex.course} · " else "") + label,
                            route = ROUTE_DASHBOARD,
                        ),
                    )
                }
            }
        }

        // 3. 学习通作业截止提醒（未来 14 天）
        if (prefs.chaoxing && chaoxing?.loggedIn == true) {
            val horizon = nowMs + 14L * 86_400_000L
            val cxFetchedAt = chaoxing.fetchedAt.takeIf { it > 0L } ?: nowMs
            for (work in chaoxing.works) {
                if (!work.uncommitted || work.expired) continue
                val ts = parseFlexibleDateTime("", work.leftTime, cxFetchedAt) ?: continue
                if (ts <= nowMs || ts > horizon) continue
                val milestones = listOf(
                    Triple(24L * 3_600_000L, "24h", "还有 24 小时截止，记得及时提交"),
                    Triple(2L * 3_600_000L, "2h", "还有 2 小时截止，请尽快完成提交"),
                )
                for ((leadMs, tag, label) in milestones) {
                    val triggerAt = ts - leadMs
                    if (triggerAt <= minTrigger) continue
                    items.add(
                        PushScheduleItem(
                            id = stablePushId("cx-work:${work.courseId}:${work.workId.ifBlank { work.title }}:$tag"),
                            triggerAt = triggerAt,
                            channel = CHANNEL_EXAM,
                            title = "作业即将截止 · ${work.title}",
                            body = (if (work.course.isNotBlank()) "${work.course} · " else "") + label,
                            route = ROUTE_DASHBOARD,
                        ),
                    )
                }
            }
        }

        items.sortBy { it.triggerAt }
        return items.take(120)
    }

    /**
     * 未来 7 天课程实况会话（`buildLiveCourseSessions` 1:1 移植）。
     * 供 P3 的 `LiveCourseController` 驱动「课前倒计时 → 上课中进度条 → 自动勿扰」。
     */
    fun buildLiveSessions(
        table: CourseTableData?,
        currentWeek: Int,
        prefs: PushPrefs,
        nowMs: Long,
    ): List<LiveCourseSessionItem> {
        val quietEnabled = prefs.autoDnd || prefs.autoMuteMedia
        if (!prefs.enabled) return emptyList()
        if (!((prefs.course && prefs.liveCourse) || quietEnabled || prefs.bedtime)) return emptyList()
        if (table == null || currentWeek !in 1..30) return emptyList()
        val today = dateOf(nowMs)
        val todayWeekday = weekday1To7(today)
        val out = ArrayList<LiveCourseSessionItem>()
        val restoreDelayMs = if (quietEnabled) prefs.quietDelayRestoreMinutes * 60_000L else 0L

        for (dayOffset in 0 until 7) {
            val dayDate = today.plusDays(dayOffset.toLong())
            val dayKey = formatDateKey(dayDate)
            val weekday = weekday1To7(dayDate)
            val weekDelta = (todayWeekday - 1 + dayOffset) / 7
            val weekNum = (currentWeek + weekDelta).coerceIn(1, 20)
            val daySessions = BellSchedule.sessionsForWeek(table, weekNum, dayDate)
                .filter { it.weekday == weekday }
                .sortedBy { it.startPeriod }
            val seen = HashSet<String>()
            var previousCourse = ""
            var current: LiveCourseSessionItem? = null
            for (sess in daySessions) {
                val slotKey = "$dayKey:${sess.startPeriod}:${sess.courseName}"
                if (!seen.add(slotKey)) continue
                val course = "${sess.officialCategory}|${sess.courseName}"
                for (period in sess.startPeriod..sess.endPeriod) {
                    val (startStr, endStr) = BellSchedule.periodTime(period, dayDate)
                    val startHm = parseHm(startStr) ?: continue
                    val endHm = parseHm(endStr) ?: continue
                    val startAt = epochAt(dayDate, startHm.first, startHm.second)
                    val endAt = epochAt(dayDate, endHm.first, endHm.second)
                    if (endAt <= startAt) continue
                    val segment = startAt to endAt
                    val gap = if (current != null) startAt - current.endAt else -1L
                    if (current != null && previousCourse == course && gap >= 0L && gap <= 30L * 60_000L) {
                        val merged = current
                        current = merged.copy(
                            segments = merged.segments + segment,
                            endAt = endAt,
                            timeText = "${formatShortTime(merged.startAt)}-$endStr",
                            room = merged.room.ifBlank { sess.room },
                        )
                        out[out.lastIndex] = current
                    } else {
                        current = LiveCourseSessionItem(
                            name = sess.courseName,
                            room = sess.room,
                            timeText = "$startStr-$endStr",
                            remindAt = startAt - prefs.courseLeadMinutes * 60_000L,
                            startAt = startAt,
                            endAt = endAt,
                            muteKey = "$dayKey:$period:${sess.courseName}",
                            segments = listOf(segment),
                        )
                        out.add(current)
                    }
                    previousCourse = course
                }
            }
        }
        out.sortBy { it.startAt }
        return out.filter { it.endAt + restoreDelayMs > nowMs }.take(60)
    }

    /**
     * 合并「普通排程」与「下一条实况课程」得到最早一条与总条数
     * （对应参考端 `syncNativePushSchedules` 的 `earliest` 计算）。
     */
    fun earliest(
        items: List<PushScheduleItem>,
        liveSessions: List<LiveCourseSessionItem>,
        prefs: PushPrefs,
        nowMs: Long,
    ): PushScheduleItem? {
        val nextSession = if (prefs.course && prefs.liveCourse) {
            liveSessions.firstOrNull { it.endAt > nowMs }
        } else {
            null
        }
        val nextLive = nextSession?.let {
            PushScheduleItem(
                id = stablePushId("live:${it.muteKey}"),
                triggerAt = maxOf(nowMs, it.remindAt),
                channel = CHANNEL_COURSE,
                title = "实况课程 · ${it.name}",
                body = it.timeText + if (it.room.isNotBlank()) " · ${it.room}" else "",
                route = ROUTE_SCHEDULE,
            )
        }
        return (listOfNotNull(items.firstOrNull(), nextLive)).minByOrNull { it.triggerAt }
    }

    /**
     * 下一条触发时间文案 —— 对应参考端 `formatNextTrigger`：
     * 同日 `今天 HH:mm` / 次日 `明天 HH:mm` / 其余 `M月D日 HH:mm`。
     */
    fun formatNextTrigger(ts: Long, nowMs: Long): String {
        val z = zone()
        val dt = Instant.ofEpochMilli(ts).atZone(z)
        val now = Instant.ofEpochMilli(nowMs).atZone(z)
        val hm = "%02d:%02d".format(dt.hour, dt.minute)
        val today = now.toLocalDate()
        val day = dt.toLocalDate()
        return when (day) {
            today -> "今天 $hm"
            today.plusDays(1) -> "明天 $hm"
            else -> "${day.monthValue}月${day.dayOfMonth}日 $hm"
        }
    }
}
