package cn.edu.haust.campusassistant.feature.study

import cn.edu.haust.campusassistant.core.datastore.PushPrefs
import java.time.*
import kotlin.math.ceil

object CourseTimeline {
    enum class Stage { BEFORE_CLASS, IN_CLASS, BREAK }
    data class Phase(val stage: Stage, val starts: Long, val ends: Long) {
        fun minutesLeft(now: Long) = ceil((ends - now).coerceAtLeast(0L) / 60_000.0).toInt()
        fun progress(now: Long): Int = ((now - starts) * 100.0 / (ends - starts).coerceAtLeast(1L)).toInt().coerceIn(0, 100)
    }

    fun phase(session: LiveCourseSessionItem, now: Long): Phase? {
        if (now < session.remindAt || now >= session.endAt) return null
        if (now < session.startAt) return Phase(Stage.BEFORE_CLASS, session.remindAt, session.startAt)
        val periods = session.segments.ifEmpty { listOf(session.startAt to session.endAt) }
        for ((index, segment) in periods.withIndex()) {
            if (now >= segment.first && now < segment.second) return Phase(Stage.IN_CLASS, segment.first, segment.second)
            if (now < segment.first && index > 0) return Phase(Stage.BREAK, periods[index - 1].second, segment.first)
        }
        return null
    }

    fun quiet(session: LiveCourseSessionItem, prefs: PushPrefs, now: Long): Boolean =
        prefs.enabled && (prefs.autoDnd || prefs.autoMuteMedia) &&
            now >= session.startAt - prefs.quietLeadMinutes * 60_000L &&
            now < session.endAt + prefs.quietDelayRestoreMinutes * 60_000L

    fun nextBoundary(sessions: List<LiveCourseSessionItem>, prefs: PushPrefs, now: Long): Long? =
        sessions.asSequence().flatMap { session ->
            (listOf(session.remindAt, session.startAt, session.endAt,
                session.startAt - prefs.quietLeadMinutes * 60_000L,
                session.endAt + prefs.quietDelayRestoreMinutes * 60_000L) +
                session.segments.flatMap { listOf(it.first, it.second) }).asSequence()
        }.filter { it > now }.minOrNull()

    fun nextDaily(time: String, now: Long, zone: ZoneId = ZoneId.systemDefault()): Long {
        val localTime = LocalTime.parse(time)
        val today = Instant.ofEpochMilli(now).atZone(zone).toLocalDate()
        fun at(day: LocalDate) = day.atTime(localTime).atZone(zone).toInstant().toEpochMilli()
        return at(today).takeIf { it > now } ?: at(today.plusDays(1))
    }

    fun tomorrow(sessions: List<LiveCourseSessionItem>, anchor: Long, zone: ZoneId = ZoneId.systemDefault()) =
        Instant.ofEpochMilli(anchor).atZone(zone).toLocalDate().plusDays(1).let { day ->
            sessions.filter { Instant.ofEpochMilli(it.startAt).atZone(zone).toLocalDate() == day }
                .distinctBy { it.muteKey }.sortedBy { it.startAt }
        }
}
