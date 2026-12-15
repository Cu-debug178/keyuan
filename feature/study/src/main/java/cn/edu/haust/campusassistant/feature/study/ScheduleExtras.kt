package cn.edu.haust.campusassistant.feature.study

/**
 * 实验 / 实践表格的纯解析层 —— 对齐参考端 `adapters.ts:340-530` 的
 * `parseExtraRowSlots` / `normalizeExtraRow` / `scheduleExtras`。
 *
 * 教务的「实验课表」「实践安排」是两张表头不固定的表：列名可能是
 * 「实验项目 / 实验地点 / 实验时间」也可能是「实验名称 / 实验室 / 周次」。
 * 所以这里按候选列名取字段，而不是按列下标。
 */
object ScheduleExtras {

    data class ParsedSlot(
        val weeks: String,
        val weekday: Int,
        val periods: List<Int>,
        val room: String,
    )

    data class ParsedRow(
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
        val slots: List<ParsedSlot>,
    )

    /** 按候选列名取值（先精确、再包含匹配），命中即返回。 */
    private fun pick(row: Map<String, String>, patterns: List<Regex>): String {
        for (re in patterns) {
            for ((k, v) in row) {
                val valText = v.trim()
                if (valText.isNotEmpty() && re.containsMatchIn(k.trim())) return valText
            }
        }
        return ""
    }

    fun parseWeekday(raw: String): Int {
        val s = raw.trim()
        if (s.isEmpty()) return 0
        val m = Regex("(?:星期|周|礼拜)?([一二三四五六日天1-7])").find(s) ?: return 0
        val ch = m.groupValues[1]
        ch.toIntOrNull()?.let { if (it in 1..7) return it }
        if (ch == "天") return 7
        val idx = "一二三四五六日".indexOf(ch)
        return if (idx >= 0) idx + 1 else 0
    }

    fun parsePeriodNumbers(raw: String): List<Int> {
        val cleaned = raw.trim()
            .replace(Regex("[第节\\[\\]()（）【】]"), " ")
            .replace(Regex("[~～—–至]"), "-")
            .replace(Regex("\\s*-\\s*"), "-")
        if (cleaned.isBlank()) return emptyList()
        val out = mutableListOf<Int>()
        for (part in cleaned.split(Regex("[,，、\\s]+"))) {
            if (part.isEmpty()) continue
            val range = Regex("^(\\d+)-(\\d+)$").matchEntire(part)
            if (range != null) {
                val from = range.groupValues[1].toIntOrNull() ?: continue
                val to = range.groupValues[2].toIntOrNull() ?: continue
                if (from > 0 && to >= from && to <= 20) for (i in from..to) out += i
                continue
            }
            val n = part.toIntOrNull()
            if (n != null && n in 1..20) out += n
        }
        return out
    }

    /** 从时间文本里抽「1-16周」这类内联周次（`adapters.ts:398-410`）。 */
    fun extractInlineWeeks(raw: String): String {
        val patterns = listOf(
            Regex("(?:第\\s*)?(?:[单双]\\s*)?\\d+(?:\\s*[-~～—–至,，、]\\s*\\d+)*\\s*周(?:\\s*[(\\[（【]?[单双][)\\]）】]?)?"),
            Regex("(?:第\\s*)?\\d+(?:\\s*[-~～—–至,，、]\\s*\\d+)*\\s*[(\\[（【][单双][)\\]）】]"),
            Regex("[单双]周?\\s*\\d+(?:\\s*[-~～—–至,，、]\\s*\\d+)*"),
        )
        for (re in patterns) {
            re.find(raw)?.let { return it.value.trim() }
        }
        return ""
    }

    private fun parseSlots(row: Map<String, String>): List<ParsedSlot> {
        val weeksField = pick(
            row,
            listOf(Regex("^周次$"), Regex("^实验周次$"), Regex("^上课周次$"), Regex("周次"), Regex("起止周")),
        )
        val weekdayField = pick(row, listOf(Regex("^星期$"), Regex("^上课星期$"), Regex("^实验星期$"), Regex("星期")))
        val periodField = pick(row, listOf(Regex("^节次$"), Regex("^实验节次$"), Regex("^上课节次$"), Regex("节次")))
        val timeField = pick(
            row,
            listOf(Regex("^实验时间$"), Regex("^上课时间$"), Regex("^排课时间$"), Regex("^时间$"), Regex("时间|安排")),
        )
        val roomField = pick(
            row,
            listOf(Regex("^实验地点$"), Regex("^实验室$"), Regex("^上课地点$"), Regex("^地点$"), Regex("^教室$"), Regex("地点|实验室|教室")),
        )

        val out = mutableListOf<ParsedSlot>()
        val seen = mutableSetOf<String>()
        fun push(weeks: String, weekday: Int, periods: List<Int>, room: String) {
            if (weekday == 0 || periods.isEmpty()) return
            val key = "$weeks|$weekday|${periods.joinToString(",")}|$room"
            if (!seen.add(key)) return
            out += ParsedSlot(weeks, weekday, periods, room)
        }

        // 1) 独立的「星期」「节次」两列
        if (weekdayField.isNotEmpty() && periodField.isNotEmpty()) {
            val wd = parseWeekday(weekdayField)
            val ps = parsePeriodNumbers(periodField)
            push(weeksField.ifBlank { extractInlineWeeks(timeField) }, wd, ps, roomField)
        }

        // 2) 合并的时间文本（如「星期一[1-2节]」「周四 3-4节」）
        val candidates = if (timeField.isNotEmpty()) listOf(timeField) else row.values.map { it.trim() }.filter { it.isNotEmpty() }
        val patterns = listOf(
            Regex("(?:星期|周)([一二三四五六日天1-7])[\\s,，、:：]*[\\[【(（]\\s*([^\\]】)）]+?)\\s*节?\\s*[\\]】)）]"),
            Regex("(?:星期|周)([一二三四五六日天1-7])[\\s,，、:：]*(?:第\\s*)?(\\d+(?:\\s*[-~～—–至,，、]\\s*\\d+)*)\\s*节"),
            Regex("(?:星期|周)([一二三四五六日天1-7])[\\s,，、:：]+(\\d+(?:\\s*[-~～—–至,，、]\\s*\\d+)+)(?!\\s*周)"),
        )
        for (text in candidates) {
            for (seg in text.split(Regex("[;；\\n]+"))) {
                val part = seg.trim()
                if (part.isEmpty()) continue
                val segWeeks = extractInlineWeeks(part).ifBlank { weeksField }
                var matched = false
                for (re in patterns) {
                    for (m in re.findAll(part)) {
                        val wd = parseWeekday(m.groupValues[1])
                        val ps = parsePeriodNumbers(m.groupValues[2])
                        if (wd != 0 && ps.isNotEmpty()) {
                            push(segWeeks, wd, ps, roomField)
                            matched = true
                        }
                    }
                    if (matched) break
                }
            }
        }
        return out
    }

    /** 归一化一行实验/实践记录（`adapters.ts:455-500`）。 */
    fun parseRow(row: Map<String, String>, kind: String, index: Int): ParsedRow {
        val rawCourse = pick(row, listOf(Regex("^课程名称$"), Regex("^实验课程$"), Regex("^所属课程$"), Regex("课程名")))
            .replace(Regex("^\\[[^\\]]+]"), "")
            .trim()
        val projectName = pick(row, listOf(Regex("^实验项目$"), Regex("^实验名称$"), Regex("^项目名称$"), Regex("项目")))
        val teacher = pick(row, listOf(Regex("^指导教师$"), Regex("^实验教师$"), Regex("^任课教师$"), Regex("教师")))
        val room = pick(
            row,
            listOf(Regex("^实验地点$"), Regex("^实验室$"), Regex("^上课地点$"), Regex("^地点$"), Regex("^教室$"), Regex("地点|实验室|教室")),
        )
        val weeks = pick(row, listOf(Regex("^周次$"), Regex("^实验周次$"), Regex("^起止周$"), Regex("周次|起止周")))
        val timeText = pick(
            row,
            listOf(Regex("^实验时间$"), Regex("^上课时间$"), Regex("^排课时间$"), Regex("^时间$"), Regex("时间|安排")),
        )
        val weekdayText = pick(row, listOf(Regex("^星期$"), Regex("星期")))
        val periodText = pick(row, listOf(Regex("^节次$"), Regex("节次")))
        val batch = pick(row, listOf(Regex("^批号$"), Regex("^实验批次$"), Regex("^批次$"), Regex("^组号$"), Regex("批|组")))
        val note = pick(row, listOf(Regex("^备注$"), Regex("^说明$"), Regex("备注|说明")))

        val title = when {
            projectName.isNotEmpty() && rawCourse.isNotEmpty() && !projectName.contains(rawCourse) -> "$rawCourse · $projectName"
            projectName.isNotEmpty() -> projectName
            rawCourse.isNotEmpty() -> rawCourse
            kind == ResolvedSession.KIND_LAB -> "实验课"
            else -> "实践课"
        }
        val combinedTime = timeText.ifBlank {
            listOf(weeks, weekdayText, periodText).filter { it.isNotEmpty() }.joinToString(" ")
        }
        val slots = parseSlots(row)
        val effectiveWeeks = weeks.ifBlank { extractInlineWeeks(combinedTime) }
        return ParsedRow(
            kind = kind,
            title = title,
            courseName = rawCourse,
            projectName = projectName,
            teacher = teacher,
            room = room,
            weeks = effectiveWeeks,
            timeText = combinedTime,
            batch = batch,
            note = note,
            slots = slots,
        )
    }

    /**
     * 实验课与实践安排清单（`adapters.ts:503-530` 的 `scheduleExtras`）：
     * 有固定节次的标 `scheduled=true`（已进网格），无固定节次的集中实践留在「其他」区。
     */
    fun build(table: CourseTableData, week: Int): List<ScheduleExtraItem> {
        val out = mutableListOf<ScheduleExtraItem>()
        fun push(rows: List<Map<String, String>>, kind: String) {
            rows.forEachIndexed { index, row ->
                val item = parseRow(row, kind, index)
                if (item.title.isEmpty() && item.room.isEmpty() && item.timeText.isEmpty()) return@forEachIndexed
                val activeInWeek = if (item.slots.isNotEmpty()) {
                    item.slots.any { BellSchedule.weeksInclude(it.weeks, week) }
                } else if (item.weeks.isNotEmpty()) {
                    BellSchedule.weeksInclude(item.weeks, week)
                } else {
                    true
                }
                out += ScheduleExtraItem(
                    id = "$kind|$index",
                    kind = kind,
                    title = item.title,
                    courseName = item.courseName,
                    projectName = item.projectName,
                    teacher = item.teacher,
                    room = item.room,
                    weeks = item.weeks,
                    timeText = item.timeText,
                    batch = item.batch,
                    note = item.note,
                    scheduled = item.slots.isNotEmpty(),
                    activeInWeek = activeInWeek,
                )
            }
        }
        push(table.labs, ResolvedSession.KIND_LAB)
        push(table.practice, ResolvedSession.KIND_PRACTICE)
        return out
    }
}
