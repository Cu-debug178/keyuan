package cn.edu.haust.campusassistant.widget

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import cn.edu.haust.campusassistant.feature.study.BellSchedule
import cn.edu.haust.campusassistant.feature.study.CourseItem
import cn.edu.haust.campusassistant.feature.study.CourseSlot
import cn.edu.haust.campusassistant.feature.study.CourseTableData
import java.text.SimpleDateFormat
import java.time.LocalDate
import java.time.LocalTime
import java.util.Date
import java.util.Locale

data class CampusWidgetSnapshot(
    val chargerHeadline: String,
    val chargerSubtext: String,
    val hasFreePorts: Boolean,
    val classTag: String,
    val classTitle: String,
    val classMeta: String,
)

/**
 * 纯函数聚合桌面小组件所需状态（读 Room 快照 JSON，不发起额外网络请求，支持完全离线单测）。
 */
object CampusWidgetStateBuilder {
    fun build(
        stationsJson: String?,
        coursesJson: String?,
        anchorWeek: Int = 0,
        anchorMondayIso: String = "",
        today: LocalDate = LocalDate.now(),
        now: LocalTime = LocalTime.now(),
    ): CampusWidgetSnapshot {
        val (headline, subtext, hasFree) = parseStationsSummary(stationsJson)
        val (tag, title, meta) = parseNextClass(coursesJson, anchorWeek, anchorMondayIso, today, now)
        return CampusWidgetSnapshot(
            chargerHeadline = headline,
            chargerSubtext = subtext,
            hasFreePorts = hasFree,
            classTag = tag,
            classTitle = title,
            classMeta = meta,
        )
    }

    private fun parseStationsSummary(raw: String?): Triple<String, String, Boolean> {
        if (raw.isNullOrBlank()) {
            return Triple("等待同步", "打开应用刷新充电桩", false)
        }
        return runCatching {
            val obj = Json.parseToJsonElement(raw).jsonObject
            val items = (obj["items"] as? JsonArray).orEmpty()
            var free = 0
            var total = 0
            for (el in items) {
                val s = el.jsonObject
                free += s["freePorts"]?.jsonPrimitive?.intOrNull ?: 0
                total += s["totalPorts"]?.jsonPrimitive?.intOrNull ?: 0
            }
            val saved = obj["saved"]?.jsonPrimitive?.contentOrNull?.toLongOrNull() ?: 0L
            val timeStr = if (saved > 0L) {
                "更新于 " + SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date(saved))
            } else {
                "本地快照"
            }
            if (total == 0) {
                Triple("暂无数据", timeStr, false)
            } else {
                Triple("$free / $total 空闲", timeStr, free > 0)
            }
        }.getOrElse { Triple("等待同步", "打开应用刷新充电桩", false) }
    }

    private fun parseNextClass(
        raw: String?,
        anchorWeek: Int,
        anchorMondayIso: String,
        today: LocalDate,
        now: LocalTime,
    ): Triple<String, String, String> {
        if (raw.isNullOrBlank()) {
            return Triple("课表", "尚未同步课表", "打开「学习」登录教务同步")
        }
        val table = runCatching {
            val o = Json.parseToJsonElement(raw).jsonObject
            val courses = (o["courses"] as? JsonArray).orEmpty().map { el ->
                val c = el.jsonObject
                CourseItem(
                    no = c["no"]?.jsonPrimitive?.contentOrNull.orEmpty(),
                    code = c["code"]?.jsonPrimitive?.contentOrNull.orEmpty(),
                    name = c["name"]?.jsonPrimitive?.contentOrNull.orEmpty(),
                    teacher = c["teacher"]?.jsonPrimitive?.contentOrNull.orEmpty(),
                    weeks = c["weeks"]?.jsonPrimitive?.contentOrNull.orEmpty(),
                    category = c["category"]?.jsonPrimitive?.contentOrNull.orEmpty(),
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
            CourseTableData(courses = courses)
        }.getOrNull() ?: return Triple("课表", "课表缓存异常", "打开应用重新同步")

        val week = BellSchedule.resolveCurrentWeekOrNull(anchorWeek, anchorMondayIso, today)
            ?: return Triple("周次待同步", "待同步当前教学周", "打开应用刷新教务课表")
        val todaySessions = BellSchedule.sessionsForWeek(table, week, today)
            .filter { it.weekday == today.dayOfWeek.value }
        if (todaySessions.isEmpty()) {
            return Triple("第 $week 周", "今天无课", "可查看空闲教室或充电桩")
        }
        val nowMins = BellSchedule.nowMinutes(now)
        val current = todaySessions.firstOrNull { sess ->
            val st = BellSchedule.parseMinutes(sess.startTime) ?: return@firstOrNull false
            val en = BellSchedule.parseMinutes(sess.endTime) ?: return@firstOrNull false
            nowMins in st..en
        }
        if (current != null) {
            return Triple(
                "正在上课",
                current.courseName,
                "${current.startTime}–${current.endTime} · ${current.room.ifBlank { "教室待定" }}",
            )
        }
        val next = todaySessions.firstOrNull { sess ->
            val st = BellSchedule.parseMinutes(sess.startTime) ?: return@firstOrNull false
            st > nowMins
        }
        if (next != null) {
            return Triple(
                "下一节课",
                next.courseName,
                "${next.startTime}–${next.endTime} · ${next.room.ifBlank { "教室待定" }}",
            )
        }
        return Triple("今日结束", "今天 ${todaySessions.size} 节已上完", "明天继续加油")
    }
}
