package cn.edu.haust.campusassistant

import cn.edu.haust.campusassistant.core.capability.HapticPlayer
import cn.edu.haust.campusassistant.core.design.theme.HapticController

/**
 * 把 `:core:capability` 的 [HapticPlayer] 适配成设计系统的 [HapticController]（DS-09）。
 *
 * 放在 `:app` 层是因为 `:core:design` 不依赖 `:core:capability`（依赖方向必须是
 * app → core；设计系统只认接口）。Android 侧的版本判断全部收口在 `HapticPlayer` 里，
 * 这里不含任何版本号。
 */
class HapticsAdapter(private val player: HapticPlayer) : HapticController {
    override fun light() = player.light()
    override fun medium() = player.medium()
    override fun success() = player.success()
    override fun error() = player.error()
}
