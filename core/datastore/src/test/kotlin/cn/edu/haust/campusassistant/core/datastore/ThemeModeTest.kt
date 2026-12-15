package cn.edu.haust.campusassistant.core.datastore

import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * DS-14 回归：主题选择器顺序固定为「浅色 / 深色 / 跟随系统」。
 *
 * 背景：`ThemeMode.entries` 的声明顺序是 SYSTEM/LIGHT/DARK，UI 直接遍历
 * `entries` 会让「跟随系统」排在最前，与参考端 `InfoModals.tsx:163-168`
 * 的 `THEME_CHOICES` 不一致。此处锁住 pickerOrder，防止回退。
 */
class ThemeModeTest {

    @Test
    fun `DS-14 picker order is light dark system`() {
        assertEquals(
            listOf(ThemeMode.LIGHT, ThemeMode.DARK, ThemeMode.SYSTEM),
            ThemeMode.pickerOrder,
        )
        assertEquals(listOf("浅色", "深色", "跟随系统"), ThemeMode.pickerOrder.map { it.label })
    }

    @Test
    fun `picker order contains every theme exactly once`() {
        assertEquals(ThemeMode.entries.size, ThemeMode.pickerOrder.size)
        assertEquals(ThemeMode.entries.toSet(), ThemeMode.pickerOrder.toSet())
    }
}
