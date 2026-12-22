package cn.edu.haust.campusassistant.core.datastore

/**
 * 底部导航「上次停留 tab」的归一化 —— 对齐参考端 v0.3.5 `snapshot.ts:137-143`
 * 的 `readSavedTab` 兼容逻辑（四栏底栏：home / study / chargers / mine）。
 *
 * 兼容旧值：
 * - `schedule` → `study`（Android 历史值/参考端旧 tab 名）
 * - `notices`  → `home`（通知已从底栏移除，改为首页子页）
 * - `resources` → `home`（资料模块已移除）
 * - 其余不在四栏内的值 → `home`
 */
internal object SavedTabPolicy {
    val TABS: Set<String> = setOf("home", "study", "chargers", "mine")

    fun normalize(raw: String?): String = when (raw) {
        "schedule" -> "study"
        "notices" -> "home"
        else -> raw?.takeIf { it in TABS } ?: "home"
    }
}
