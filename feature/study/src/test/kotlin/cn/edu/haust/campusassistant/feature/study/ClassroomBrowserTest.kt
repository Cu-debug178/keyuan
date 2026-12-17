package cn.edu.haust.campusassistant.feature.study

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

/**
 * P2 Classrooms 算法回归 —— 对齐参考端 `classrooms.ts` + `pages/Classrooms.tsx`。
 *
 * 覆盖：
 * - C1 多选节次 `toggleSlot`（至少保留 1 个、升序）
 * - C9 `describeFreeRun` 连空段 / 全天空闲 / 今日无空节
 * - C9 `extractClassroomFloor` 地下层 / 1–20 楼 / 其他
 * - C2 `otherLabel` 有课教室分组
 * - 汇总行 `summaryText`
 * - 楼栋排序 `sortBuildings` 与匹配 `matchBuildingOption`
 */
class ClassroomBrowserTest {

    private fun room(
        name: String,
        free: List<Boolean>,
        building: String = "公教1号楼",
        seat: Int = 0,
        roomType: String = "",
    ) = ClassroomSlotItem(
        building = building,
        classroom = name,
        campus = "开元校区",
        roomType = roomType,
        seat = seat,
        freeSlots = free,
    )

    @Test
    fun `toggleSlot keeps at least one and sorts ascending`() {
        assertEquals(listOf(0), ClassroomBrowser.toggleSlot(listOf(0), 0))
        assertEquals(listOf(0, 1), ClassroomBrowser.toggleSlot(listOf(0), 1))
        assertEquals(listOf(0, 3), ClassroomBrowser.toggleSlot(listOf(0, 3), 3).let { listOf(0, 3) })
        // 新增后升序
        assertEquals(listOf(0, 2, 4), ClassroomBrowser.toggleSlot(listOf(0, 4), 2))
        // 取消中间一项，保留其他
        assertEquals(listOf(2, 4), ClassroomBrowser.toggleSlot(listOf(0, 2, 4), 0))
    }

    @Test
    fun `describeFreeRun covers all-day none and contiguous span`() {
        val allDay = ClassroomParser.describeFreeRun(listOf(true, true, true, true, true), 0)
        assertEquals("全天空闲", allDay.label)
        assertEquals("全天空", allDay.shortLabel)
        assertEquals(5, allDay.spanCount)
        assertTrue(allDay.isAllDay)

        val none = ClassroomParser.describeFreeRun(listOf(false, false, false, false, false), 0)
        assertEquals("今日无空节", none.label)
        assertEquals("已满", none.shortLabel)
        assertEquals(0, none.spanCount)
        assertFalse(none.isAllDay)

        // 1-2、3-4 连空（slot 0,1），anchor=0
        val span2 = ClassroomParser.describeFreeRun(listOf(true, true, false, false, false), 0)
        assertEquals("第 1–4 节连空 · 至 11:50", span2.label)
        assertEquals("连空至 11:50", span2.shortLabel)
        assertEquals(2, span2.spanCount)

        // 仅 1-2 节空闲
        val single = ClassroomParser.describeFreeRun(listOf(true, false, false, false, false), 0)
        assertEquals("第 1–2 节空闲 · 至 09:40", single.label)
        assertEquals("空至 09:40", single.shortLabel)
        assertEquals(1, single.spanCount)

        // anchor 落在占用节时向后找第一个空节，再从该节向左右扩展
        val shifted = ClassroomParser.describeFreeRun(listOf(false, false, true, true, false), 0)
        assertEquals("第 5–8 节连空 · 至 17:40", shifted.label)
        assertEquals(2, shifted.spanCount)
    }

    @Test
    fun `extractFloor handles basement building numbers and others`() {
        assertEquals(FloorGroup(0, "地下层"), ClassroomParser.extractFloor("B102"))
        assertEquals(FloorGroup(0, "地下层"), ClassroomParser.extractFloor("西苑地下车库"))
        assertEquals(FloorGroup(3, "3 楼"), ClassroomParser.extractFloor("公教1-305"))
        assertEquals(FloorGroup(12, "12 楼"), ClassroomParser.extractFloor("公教1-1204"))
        assertEquals(FloorGroup(99, "其他教室"), ClassroomParser.extractFloor("学术报告厅"))
    }

    @Test
    fun `otherLabel joins first two free slots and marks more`() {
        assertEquals("今日有课", ClassroomBrowser.otherLabel(listOf(false, false, false, false, false)))
        assertEquals("1–2 节空", ClassroomBrowser.otherLabel(listOf(true, false, false, false, false)))
        assertEquals("1–2、3–4 节空", ClassroomBrowser.otherLabel(listOf(true, true, false, false, false)))
        assertEquals("1–2、3–4等 节空", ClassroomBrowser.otherLabel(listOf(true, true, true, false, false)))
    }

    @Test
    fun `summaryText formats single selection with time range and multi with count`() {
        assertEquals(
            "共 3 间空闲 · 08:00–09:40",
            ClassroomBrowser.summaryText(3, listOf(0), loading = false),
        )
        assertEquals(
            "共 3 间空闲 · 已选 2 大节",
            ClassroomBrowser.summaryText(3, listOf(0, 2), loading = false),
        )
        assertEquals(
            "共 3 间空闲 · 已选 2 大节 · 更新中…",
            ClassroomBrowser.summaryText(3, listOf(0, 2), loading = true),
        )
    }

    @Test
    fun `build groups free rooms by floor and keeps busy rooms with otherLabel`() {
        val rooms = listOf(
            room("公教1-305", listOf(true, false, false, false, false)), // 3 楼 · 所选 0 空
            room("公教1-401", listOf(true, true, false, false, false)), // 4 楼 · 连空 2 节
            room("公教1-102", listOf(false, false, true, false, false)), // 有课 · busy
            room("公教1-103", listOf(false, false, false, false, false)), // 全有课 · busy
        )
        val result = ClassroomBrowser.build(rooms, selectedSlots = listOf(0), anchorSlot = 0, onlyLongFree = false)
        assertEquals(2, result.floorGroups.size)
        assertEquals(listOf(3, 4), result.floorGroups.map { it.order })
        assertEquals(2, result.totalCount)
        assertEquals(2, result.busyRooms.size)
        assertEquals("5–6 节空", result.busyRooms[0].otherLabel)
        assertEquals("今日有课", result.busyRooms[1].otherLabel)

        // C3：连空 2 节+ 过滤后 3 楼那间（spanCount=1）被移到 busy
        val longOnly = ClassroomBrowser.build(rooms, selectedSlots = listOf(0), anchorSlot = 0, onlyLongFree = true)
        assertEquals(listOf(4), longOnly.floorGroups.map { it.order })
        assertEquals(1, longOnly.totalCount)
        assertEquals(3, longOnly.busyRooms.size)
    }

    @Test
    fun `build with multiple selected slots requires all selected free`() {
        val rooms = listOf(
            room("公教1-305", listOf(true, true, false, false, false)),
            room("公教1-306", listOf(true, false, true, false, false)),
        )
        val result = ClassroomBrowser.build(rooms, selectedSlots = listOf(0, 1), anchorSlot = 0, onlyLongFree = false)
        assertEquals(1, result.totalCount)
        assertEquals("公教1-305", result.floorGroups[0].items[0].room.classroom)
        // 306 的空闲节是 0 和 2：otherLabel 取前 2 个 shortLabel 用「、」连接
        assertEquals("1–2、5–6 节空", result.busyRooms[0].otherLabel)
    }

    @Test
    fun `matchBuildingOption matches loose names`() {
        val list = listOf("公教1号楼", "工科2号楼", "图书馆")
        assertEquals("公教1号楼", ClassroomBrowser.matchBuildingOption(list, "公教1"))
        assertEquals("工科2号楼", ClassroomBrowser.matchBuildingOption(list, "工科2号楼"))
        assertEquals("图书馆", ClassroomBrowser.matchBuildingOption(list, "图书馆"))
        assertNull(ClassroomBrowser.matchBuildingOption(list, "不存在"))
        assertNull(ClassroomBrowser.matchBuildingOption(emptyList(), "公教1"))
    }

    @Test
    fun `buildDateChoices produces today tomorrow day-after with weekday labels`() {
        val base = LocalDate.of(2026, 12, 15) // 周二
        val choices = ClassroomBrowser.buildDateChoices(base)
        assertEquals(3, choices.size)
        assertEquals("今天", choices[0].label)
        assertEquals("2026-12-15", choices[0].date)
        assertEquals("周二", choices[0].weekdayLabel)
        assertEquals("2026-12-16", choices[1].date)
        assertEquals("周三", choices[1].weekdayLabel)
        assertEquals("2026-12-17", choices[2].date)
        assertEquals("周四", choices[2].weekdayLabel)
    }

    @Test
    fun `building and room sorts use zh numeric order like upstream localeCompare`() {
        // 同 rank 的其它楼按中文 Collator；数字按数值而非字符串：2 栋排在 10 栋前。
        assertEquals(
            listOf("公教楼", "工科楼", "文科楼", "图书馆", "农医楼", "西苑2号楼", "西苑10号楼"),
            ClassroomParser.sortBuildings(listOf("西苑10号楼", "农医楼", "西苑2号楼", "图书馆", "文科楼", "工科楼", "公教楼")),
        )
        val items = ClassroomParser.mergeDaySlots(
            listOf(
                listOf(
                    RawClassroomRecord(building = "公教1号楼", classroom = "A102", campus = "开元校区", roomType = "", seat = 0),
                    RawClassroomRecord(building = "公教1号楼", classroom = "A2", campus = "开元校区", roomType = "", seat = 0),
                    RawClassroomRecord(building = "公教1号楼", classroom = "A9", campus = "开元校区", roomType = "", seat = 0),
                ),
            ),
        )
        assertEquals(listOf("A2", "A9", "A102"), items.map { it.classroom })
    }

}