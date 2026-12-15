package cn.edu.haust.campusassistant.core.design.theme

import androidx.compose.runtime.staticCompositionLocalOf

/**
 * 触觉反馈接口 —— 设计系统只认识「点击 / 确认 / 成功 / 错误」四种语义，
 * 不关心底层是 `VibratorManager` 还是别的实现（DS-09）。
 *
 * 参考端 `haptics.ts` 的 `haptic(style)` 只在原生平台调用，失败静默；
 * 这里保持同一语义：接口方法不得抛异常，也不参与任何业务分支。
 */
interface HapticController {
    /** 轻触 —— 切换页签、拖动松手、按钮点击、开关切换、分段控件切换。 */
    fun light()

    /** 中等 —— 确认类动作（提交、订阅成功等）。 */
    fun medium()

    /** 成功 —— 操作完成。 */
    fun success()

    /** 错误 —— 操作失败。 */
    fun error()
}

/** 默认空实现：预览页、单测、没有注入真实实现的场景都不应闪退。 */
object NoopHaptics : HapticController {
    override fun light() = Unit
    override fun medium() = Unit
    override fun success() = Unit
    override fun error() = Unit
}

/**
 * 当前可用的触觉控制器。
 *
 * `:app` 在 CompositionLocalProvider 里注入 `HapticPlayer` 适配器；
 * 设计系统组件直接读它，不依赖 `:core:capability`（依赖方向保持 core → core 单向）。
 */
val LocalHaptics = staticCompositionLocalOf<HapticController> { NoopHaptics }
