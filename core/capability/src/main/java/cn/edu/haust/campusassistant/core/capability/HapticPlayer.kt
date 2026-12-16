package cn.edu.haust.campusassistant.core.capability

import android.content.Context
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager

/**
 * 触觉反馈播放器 —— 对应参考端 `haptics.ts`（DS-09）。
 *
 * ## 参考端语义
 * ```ts
 * export function haptic(style: 'light' | 'medium' | 'success' | 'error' = 'light'): void {
 *   if (!Capacitor.isNativePlatform()) return
 *   void SchoolBrowserHaptic.haptic({ style }).catch(() => {})
 * }
 * ```
 * 只在原生平台触发，失败静默；样式只影响力度。
 *
 * ## 为什么放在 :core:capability
 * `VibratorManager` 是 API 31+ 才有的系统服务，取它必须先判断版本；
 * 契约 §10 规定版本判断只允许出现在本模块。设计系统只通过
 * `HapticController` 接口调用，业务层看不到任何版本号。
 *
 * ## 与「减少动态效果」的关系
 * 触觉不是动效，系统「减少动态效果」不要求关闭它；无障碍设置里另有
 * 「触摸振动」开关，系统会在 `Vibrator.hasVibrator()` 为 false 或用户关闭
 * 触觉时静默忽略，这里无需额外判断。
 */
class HapticPlayer(
    private val context: Context,
    private val now: () -> Long = System::currentTimeMillis,
) {

    /** 全局上次触发时刻，用于 90ms 防抖（参考端 `haptics.ts:9-17`）。 */
    private var lastVibrateAt: Long = 0L

    /** 轻触反馈 —— `HapticFeedbackConstants.KEYBOARD_TAP` 等价幅度。 */
    fun light() = vibrate(VibrationEffect.EFFECT_CLICK)

    /** 中等反馈 —— 用于「确认类」动作（如提交成功）。 */
    fun medium() = vibrate(VibrationEffect.EFFECT_HEAVY_CLICK)

    /** 成功反馈：短-长两段（`EFFECT_DOUBLE_CLICK` 的两下节奏最接近）。 */
    fun success() = vibrate(VibrationEffect.EFFECT_DOUBLE_CLICK)

    /** 错误反馈：两下短振。 */
    fun error() = vibrate(VibrationEffect.EFFECT_DOUBLE_CLICK)

    private fun vibrate(effectId: Int) {
        try {
            synchronized(this) {
                val current = now()
                if (!HapticDebounce.allow(current, lastVibrateAt)) return
                lastVibrateAt = current
            }
            val vibrator = vibrator() ?: return
            if (!vibrator.hasVibrator()) return
            val effect = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                VibrationEffect.createPredefined(effectId)
            } else {
                when (effectId) {
                    VibrationEffect.EFFECT_DOUBLE_CLICK -> VibrationEffect.createWaveform(
                        longArrayOf(0L, 12L, 40L, 18L),
                        intArrayOf(0, 110, 0, 175),
                        -1,
                    )
                    VibrationEffect.EFFECT_HEAVY_CLICK -> VibrationEffect.createOneShot(20L, 175)
                    else -> VibrationEffect.createOneShot(12L, 110)
                }
            }
            vibrator.vibrate(effect)
        } catch (_: Throwable) {
            // 触觉属于「锦上添花」，任何失败都不应影响业务（参考端同样 catch 后静默）
        }
    }

    private fun vibrator(): Vibrator? =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            (context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager)
                ?.defaultVibrator
        } else {
            @Suppress("DEPRECATION")
            context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
        }
}
