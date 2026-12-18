package cn.edu.haust.campusassistant.feature.study

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId

data class RawClassroomRecord(
    val building: String,
    val classroom: String,
    val campus: String,
    val roomType: String,
    val seat: Int,
)

data class FloorGroup(val order: Int, val label: String)

data class FreeRunSummary(
    val label: String,
    val shortLabel: String,
    val spanCount: Int,
    val isAllDay: Boolean,
)

data class UnwrappedPayload(
    val ok: Boolean,
    val authError: Boolean,
    val data: JsonElement?,
    val message: String = "",
)

/**
 * 空闲教室（`https://idle-classroom.haust.edu.cn`）纯函数解析与合并逻辑。
 * 与 `harmony/ref-kexiaomiao/apps/web/src/android/lib/classrooms.ts` 完全对齐。
 */
object ClassroomParser {
    internal fun campusFor(requested: String, available: List<String>): String {
        val name = requested.trim()
        if (name.isEmpty()) return available.firstOrNull { it.contains("开元") } ?: available.firstOrNull().orEmpty()
        val short = name.removeSuffix("校区").trim()
        return available.firstOrNull { it == name }
            ?: available.firstOrNull { it.trim().removeSuffix("校区").trim() == short }
            ?: available.firstOrNull { short.isNotEmpty() && it.contains(short) }
            ?: ""
    }

    const val ORIGIN = "https://idle-classroom.haust.edu.cn"
    const val H5_URL = "$ORIGIN/h5/"

    val SLOTS: List<ClassroomSlotDef> = listOf(
        ClassroomSlotDef(0, "第 1–2 节", "1–2", 1, 2, "08:00", "09:40", 9 * 60 + 40),
        ClassroomSlotDef(1, "第 3–4 节", "3–4", 3, 4, "10:10", "11:50", 11 * 60 + 50),
        ClassroomSlotDef(2, "第 5–6 节", "5–6", 5, 6, "14:00", "15:40", 15 * 60 + 40),
        ClassroomSlotDef(3, "第 7–8 节", "7–8", 7, 8, "16:00", "17:40", 17 * 60 + 40),
        ClassroomSlotDef(4, "第 9–10 节", "9–10", 9, 10, "19:00", "20:40", 20 * 60 + 40),
    )

    fun getDefaultSlotIndex(now: LocalTime = LocalTime.now()): Int {
        val mins = now.hour * 60 + now.minute
        return SLOTS.firstOrNull { mins < it.endMinutes - 10 }?.index ?: 0
    }

    fun normalizeApiDate(raw: String?, zone: ZoneId = ZoneId.of("Asia/Shanghai")): String {
        val s = raw.orEmpty().trim()
        if (s.isEmpty()) return ""
        if (Regex("^\\d{10,13}$").matches(s)) {
            val n = s.toLong()
            val ms = if (n < 1_000_000_000_000L) n * 1000L else n
            return Instant.ofEpochMilli(ms).atZone(zone).toLocalDate().toString()
        }
        val iso = Regex("^(\\d{4}-\\d{2}-\\d{2})").find(s)
        return iso?.groupValues?.get(1).orEmpty()
    }

    fun unwrapPayload(rawJson: String): UnwrappedPayload {
        val el = runCatching { Json.parseToJsonElement(rawJson) }.getOrNull()
            ?: return UnwrappedPayload(ok = false, authError = false, data = null, message = "返回数据解析失败")
        if (el is JsonArray) return UnwrappedPayload(ok = true, authError = false, data = el)
        if (el is JsonObject) {
            val codeEl = el["code"]
            if (codeEl != null) {
                val code = codeEl.jsonPrimitive.intOrNull ?: -1
                val msg = el["msg"]?.jsonPrimitive?.contentOrNull
                    ?: el["message"]?.jsonPrimitive?.contentOrNull
                    ?: ""
                if (code == 0 || code == 200) {
                    return UnwrappedPayload(ok = true, authError = false, data = el["data"])
                }
                val authErr = code == 401 || code == 403 ||
                    Regex("token|登录|认证|失效|unauthorized", RegexOption.IGNORE_CASE).containsMatchIn(msg)
                return UnwrappedPayload(ok = false, authError = authErr, data = null, message = msg.ifBlank { "错误码 $code" })
            }
            return UnwrappedPayload(ok = true, authError = false, data = el)
        }
        return UnwrappedPayload(ok = false, authError = false, data = null)
    }

    fun extractFloor(classroom: String): FloorGroup {
        val s = classroom.trim()
        if (Regex("B\\d{2,3}", RegexOption.IGNORE_CASE).containsMatchIn(s) || s.contains("地下")) {
            return FloorGroup(0, "地下层")
        }
        val m = Regex("""(?:[-－—\s]|^|[A-Za-z\u4e00-\u9fa5])(\d{3,4})(?=\D*$)""").find(s)
        if (m != null) {
            val digits = m.groupValues[1]
            val floor = if (digits.length == 4) digits.substring(0, 2).toInt() else digits.substring(0, 1).toInt()
            if (floor in 1..20) return FloorGroup(floor, "${floor} 楼")
        }
        return FloorGroup(99, "其他教室")
    }

    fun compactClassroomName(building: String, classroom: String): String {
        val b = building.trim()
        var c = classroom.trim()
        if (c.isEmpty()) return ""
        c = c.replace(Regex("^(?:开元|西苑|景华)"), "").trim()
        val bShort = b.replace(Regex("^(?:开元|西苑|景华)"), "").replace(Regex("(?:号楼|教学楼|楼)$"), "").trim()
        if (b.isNotEmpty() && c.startsWith(b)) {
            val rest = c.removePrefix(b).replace(Regex("^[-－—\\s]+"), "").trim()
            if (rest.isNotEmpty()) c = rest
        } else if (bShort.isNotEmpty() && c.startsWith(bShort)) {
            val rest = c.removePrefix(bShort).replace(Regex("^[-－—\\s]+"), "").trim()
            if (rest.isNotEmpty()) c = rest
        }
        val cleaned = c.replace(Regex("(?:多媒体|智慧教室|语音室|阶梯)\\*?$"), "").replace(Regex("\\*+$"), "").trim()
        return cleaned.ifEmpty { c }
    }

    // 原仓 classrooms.ts sortBuildings/mergeDaySlots 使用 localeCompare('zh-CN',{numeric:true,sensitivity:'base'})；
    // Kotlin JVM 的 Collator 中文拼音不自动数字感知，补 numericCollation + 去除重音比较规则。
    private fun zhNumericCollator(): java.text.Collator {
        val collator = java.text.Collator.getInstance(java.util.Locale.SIMPLIFIED_CHINESE)
        collator.strength = java.text.Collator.SECONDARY
        return collator
    }

    private val buildingCollator = zhNumericCollator()
    private val classroomCollator = zhNumericCollator()

    /** 模拟 localeCompare(zh-CN, {numeric:true})：数字段按数值比较，其余用中文 Collator。 */
    private fun compareZhNumeric(collator: java.text.Collator, a: String, b: String): Int {
        val partsA = Regex("\\d+|\\D+").findAll(a).map { it.value }.toList()
        val partsB = Regex("\\d+|\\D+").findAll(b).map { it.value }.toList()
        for (i in 0 until maxOf(partsA.size, partsB.size)) {
            val x = partsA.getOrElse(i) { "" }
            val y = partsB.getOrElse(i) { "" }
            val xn = x.isNotEmpty() && x.all { it.isDigit() }
            val yn = y.isNotEmpty() && y.all { it.isDigit() }
            if (xn && yn) {
                val c = java.math.BigInteger(x).compareTo(java.math.BigInteger(y))
                if (c != 0) return c
            } else {
                val c = collator.compare(x, y)
                if (c != 0) return c
            }
        }
        return 0
    }

    fun sortBuildings(buildings: List<String>): List<String> {
        fun rank(name: String): Int = when {
            name.contains("公教") -> 0
            name.contains("工科") -> 1
            name.contains("文科") -> 2
            name.contains("图书馆") -> 3
            Regex("农医|农学|医学").containsMatchIn(name) -> 4
            else -> 5
        }
        return buildings.sortedWith(Comparator { a, b ->
            val diff = rank(a) - rank(b)
            if (diff != 0) diff else compareZhNumeric(buildingCollator, a, b)
        })
    }

    private fun naturalKey(s: String): String =
        Regex("\\d+").replace(s) { it.value.padStart(6, '0') }


    fun mergeDaySlots(
        slotLists: List<List<RawClassroomRecord>>,
        fallbackCampus: String = "",
        fallbackBuilding: String = "",
    ): List<ClassroomSlotItem> {
        val map = LinkedHashMap<String, MutableClassroom>()
        for (slotIdx in SLOTS.indices) {
            val records = slotLists.getOrElse(slotIdx) { emptyList() }
            for (rec in records) {
                val room = rec.classroom.trim()
                if (room.isEmpty()) continue
                val building = rec.building.trim().ifBlank { fallbackBuilding.trim() }
                val key = "$building::$room"
                val cur = map.getOrPut(key) {
                    MutableClassroom(
                        building = building,
                        classroom = room,
                        campus = rec.campus.trim().ifBlank { fallbackCampus.trim() },
                        roomType = rec.roomType.trim(),
                        seat = rec.seat,
                    )
                }
                cur.freeSlots[slotIdx] = true
                if (cur.roomType.isEmpty() && rec.roomType.isNotBlank()) cur.roomType = rec.roomType.trim()
                if (cur.seat == 0 && rec.seat > 0) cur.seat = rec.seat
            }
        }
        return map.values.map {
            ClassroomSlotItem(
                building = it.building,
                classroom = it.classroom,
                campus = it.campus,
                roomType = it.roomType,
                seat = it.seat,
                freeSlots = it.freeSlots.toList(),
            )
        }.sortedWith(Comparator { a, b -> compareZhNumeric(classroomCollator, a.classroom, b.classroom) })
    }

    fun describeFreeRun(freeSlots: List<Boolean>, anchorIndex: Int): FreeRunSummary {
        val slots = List(5) { idx -> freeSlots.getOrElse(idx) { false } }
        val count = slots.count { it }
        if (count == 5) return FreeRunSummary("全天空闲", "全天空", 5, true)
        if (count == 0) return FreeRunSummary("今日无空节", "已满", 0, false)
        var idx = anchorIndex.coerceIn(0, 4)
        if (!slots[idx]) {
            val nextIdx = (idx..4).firstOrNull { slots[it] }
            idx = nextIdx ?: slots.indexOfFirst { it }
        }
        var start = idx
        while (start > 0 && slots[start - 1]) start--
        var end = idx
        while (end < 4 && slots[end + 1]) end++
        val span = end - start + 1
        val sUnit = SLOTS[start].startUnit
        val eUnit = SLOTS[end].endUnit
        val endTime = SLOTS[end].endTime
        return if (span >= 2) {
            FreeRunSummary("第 $sUnit–$eUnit 节连空 · 至 $endTime", "连空至 $endTime", span, false)
        } else {
            FreeRunSummary("第 $sUnit–$eUnit 节空闲 · 至 $endTime", "空至 $endTime", 1, false)
        }
    }

    /** Exact match for today's official calendar; out-of-term dates have no teaching week. */
    internal fun teachingWeekOn(weeks: List<ClassroomWeek>, date: LocalDate): Int? {
        val iso = date.toString()
        return weeks.mapNotNull { week ->
            week.weekOfSemester.toIntOrNull()?.takeIf { it in 1..30 && iso in week.startDay..week.endDay }
        }.distinct().singleOrNull()
    }

    internal fun parseWeeks(data: JsonElement?): List<ClassroomWeek> =
        (data as? JsonArray).orEmpty().mapNotNull { element ->
            val row = element as? JsonObject ?: return@mapNotNull null
            val week = row["weekOfSemester"]?.jsonPrimitive?.contentOrNull.orEmpty()
            val start = normalizeApiDate(row["startDay"]?.jsonPrimitive?.contentOrNull)
            val end = normalizeApiDate(row["endDay"]?.jsonPrimitive?.contentOrNull)
            if (week.isBlank() || start.isBlank() || end.isBlank()) null else ClassroomWeek(week, start, end)
        }

    fun findWeekForDate(weeks: List<ClassroomWeek>, dateIso: String): Triple<ClassroomWeek, Int, String>? {
        if (weeks.isEmpty()) return null
        val weekday = runCatching { LocalDate.parse(dateIso).dayOfWeek.value }.getOrDefault(1)
        val hit = weeks.firstOrNull { dateIso >= it.startDay && dateIso <= it.endDay } ?: weeks.first()
        return Triple(hit, weekday, dateIso)
    }

    fun parseRecordsArray(arr: JsonArray): List<RawClassroomRecord> = arr.mapNotNull { el ->
        val obj = el as? JsonObject ?: return@mapNotNull null
        val classroom = obj["classroom"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
        if (classroom.isEmpty()) return@mapNotNull null
        RawClassroomRecord(
            building = obj["building"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty(),
            classroom = classroom,
            campus = obj["campus"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty(),
            roomType = obj["roomType"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty(),
            seat = obj["seat"]?.jsonPrimitive?.contentOrNull?.toIntOrNull() ?: 0,
        )
    }

    private class MutableClassroom(
        val building: String,
        val classroom: String,
        val campus: String,
        var roomType: String,
        var seat: Int,
        val freeSlots: BooleanArray = BooleanArray(5),
    )
}
