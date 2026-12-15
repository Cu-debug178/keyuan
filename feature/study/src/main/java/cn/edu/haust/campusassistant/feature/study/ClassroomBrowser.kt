package cn.edu.haust.campusassistant.feature.study

import java.time.LocalDate

/**
 * 空闲教室页面纯逻辑 —— 逐项对齐参考端 `classrooms.ts` 与 `pages/Classrooms.tsx`。
 *
 * 这一层只做「数据 → 视图」的纯计算，不碰网络与 Compose，便于 JVM 单测锁住
 * 参考端已确认的算法（多选节次、连空段描述、楼层分组、有课教室分组）。
 */
object ClassroomBrowser {

    data class DateChoice(val date: String, val label: String, val weekdayLabel: String)

    data class FreeItem(
        val room: ClassroomSlotItem,
        val run: FreeRunSummary,
        val floor: FloorGroup,
    )

    data class BusyItem(val room: ClassroomSlotItem, val otherLabel: String)

    data class FloorGroupItems(
        val order: Int,
        val label: String,
        val items: List<FreeItem>,
    )

    data class Result(
        val floorGroups: List<FloorGroupItems>,
        val busyRooms: List<BusyItem>,
        val totalCount: Int,
    )

    private val WEEKDAY_CN = listOf("", "周一", "周二", "周三", "周四", "周五", "周六", "周日")

    fun weekdayLabel(weekday: Int): String = WEEKDAY_CN.getOrElse(weekday) { "" }

    /** 今天 / 明天 / 后天（`Classrooms.tsx:26-38` 的 `buildDateChoices`）。 */
    fun buildDateChoices(base: LocalDate = LocalDate.now()): List<DateChoice> =
        listOf("今天", "明天", "后天").mapIndexed { offset, label ->
            val dt = base.plusDays(offset.toLong())
            DateChoice(
                date = dt.toString(),
                label = label,
                weekdayLabel = weekdayLabel(dt.dayOfWeek.value),
            )
        }

    /**
     * 节次多选（`Classrooms.tsx:194-203` 的 `toggleSlot`）：
     * 已选则移除，但**至少保留一个**；新增后升序。
     */
    fun toggleSlot(prev: List<Int>, idx: Int): List<Int> =
        if (idx in prev) {
            if (prev.size > 1) prev.filter { it != idx } else prev
        } else {
            (prev + idx).sorted()
        }

    /**
     * 有课教室的右侧说明（`Classrooms.tsx:217-221`）：
     * 空闲节次 shortLabel 取前 2 个用「、」连接，超过 2 个补「等」+「 节空」；
     * 一个空节都没有 → 「今日有课」。
     */
    fun otherLabel(freeSlots: List<Boolean>): String {
        val labels = ClassroomParser.SLOTS
            .filter { freeSlots.getOrElse(it.index) { false } }
            .map { it.shortLabel }
        if (labels.isEmpty()) return "今日有课"
        val more = if (labels.size > 2) "等" else ""
        return "${labels.take(2).joinToString("、")}$more 节空"
    }

    /**
     * 汇总行（`Classrooms.tsx:326-338`）：
     * `共 N 间空闲` + 单选时 `· 08:00–09:40` / 多选时 `· 已选 N 大节`，
     * 加载中追加 `· 更新中…`。
     */
    fun summaryText(totalCount: Int, selectedSlots: List<Int>, loading: Boolean): String {
        val slotText = if (selectedSlots.size == 1) {
            ClassroomParser.SLOTS.getOrNull(selectedSlots[0])?.let { " · ${it.startTime}–${it.endTime}" }.orEmpty()
        } else {
            " · 已选 ${selectedSlots.size} 大节"
        }
        val loadingText = if (loading) " · 更新中…" else ""
        return "共 $totalCount 间空闲$slotText$loadingText"
    }

    /**
     * 楼栋名宽松匹配（`classrooms.ts:245-258` 的 `matchBuildingOption`）：
     * 先精确，再去掉「开元/西苑/景华/校区/教学楼/实验楼/楼/号」后双向包含匹配。
     */
    fun matchBuildingOption(buildings: List<String>, targetName: String): String? {
        if (targetName.isBlank() || buildings.isEmpty()) return null
        buildings.firstOrNull { it == targetName }?.let { return it }
        val clean: (String) -> String = { s ->
            s.replace(Regex("开元|西苑|景华|校区|教学楼|实验楼|楼|号"), "")
                .replace(Regex("\\s+"), "")
                .lowercase()
        }
        val tc = clean(targetName)
        if (tc.isEmpty()) return null
        return buildings.firstOrNull { b ->
            val bc = clean(b)
            bc.isNotEmpty() && (bc == tc || bc.contains(tc) || tc.contains(bc))
        }
    }

    /**
     * 教室分组（`Classrooms.tsx:206-238`）：
     * 1. `isSelectedFree = selectedSlots.every(freeSlots)`；
     * 2. `run = describeFreeRun(freeSlots, anchor)`，`anchor = selectedSlots[0]`；
     * 3. 满足所选节次且（未开连空筛选或 spanCount ≥ 2）→ 按楼层分组；
     * 4. 否则进 busyRooms，右侧显示 [otherLabel]。
     */
    fun build(
        rooms: List<ClassroomSlotItem>,
        selectedSlots: List<Int>,
        anchorSlot: Int,
        onlyLongFree: Boolean,
    ): Result {
        val slots = if (selectedSlots.isEmpty()) listOf(ClassroomParser.getDefaultSlotIndex()) else selectedSlots
        val free = mutableListOf<FreeItem>()
        val busy = mutableListOf<BusyItem>()
        for (room in rooms) {
            val selectedFree = slots.all { room.freeSlots.getOrElse(it) { false } }
            val run = ClassroomParser.describeFreeRun(room.freeSlots, anchorSlot)
            if (selectedFree && (!onlyLongFree || run.spanCount >= 2)) {
                free += FreeItem(room, run, ClassroomParser.extractFloor(room.classroom))
            } else {
                busy += BusyItem(room, otherLabel(room.freeSlots))
            }
        }
        val groups = free.groupBy { it.floor.order }
            .toSortedMap()
            .map { (order, items) ->
                FloorGroupItems(order = order, label = items.first().floor.label, items = items)
            }
        return Result(floorGroups = groups, busyRooms = busy, totalCount = free.size)
    }
}
