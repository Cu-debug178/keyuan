package cn.edu.haust.campusassistant.core.capability

/** 全局触觉防抖纯函数 —— 对应参考端 `haptics.ts:9-17` 的 `HAPTIC_MIN_INTERVAL_MS = 90`。 */
internal object HapticDebounce {
    const val MIN_INTERVAL_MS: Long = 90L

    /** 给定上次触发时刻与当前时刻，判断这次触觉是否放行（间隔 < 90ms 直接吞掉）。 */
    fun allow(nowMs: Long, lastMs: Long, minMs: Long = MIN_INTERVAL_MS): Boolean =
        nowMs - lastMs >= minMs
}
