package cn.edu.haust.campusassistant.core.design.icon

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.unit.dp

/**
 * 图标库 —— 路径数据**逐字**取自 `kexiaomiao/apps/web/src/icons.tsx`。
 *
 * ## 为什么自己画而不用 Material Icons
 * 1. kexiaomiao 是**描边**图标（stroke 1.9，round cap/join），Material Icons 是**填充**图标，
 *    两者放在一起像两个时代的产品。
 * 2. 形状不一样：kexiaomiao 的 `home` 是「尖顶 + 门洞」，Material 的 Home 是「方屋顶」；
 *    `bolt` 是细长闪电，Material 是粗钝角。
 * 3. 任务要求「图标组件对齐 kexiaomiao 的 Icon 名」，所以名称也保持原名
 *    （`home` / `bolt` / `card` / `air` / `cap` …），不做「翻译成 Material 名」这一步。
 *
 * ## 规格（`icons.tsx:56-68`）
 * ```
 * viewBox="0 0 24 24"
 * fill="none" stroke="currentColor" stroke-width="1.9"
 * stroke-linecap="round" stroke-linejoin="round"
 * ```
 * 对应 Compose：`viewport 24×24`、`stroke = 1.9f`、`StrokeCap.Round`、`StrokeJoin.Round`、无填充。
 *
 * ## 用法
 * ```
 * CCIcon(CCIcons.Bolt, tint = CCColor.HueTeal, size = 18.dp)
 * ```
 * 尺寸由调用方给（kexiaomiao 各处不同：顶栏 18、tile 图标 18、列表行 19、底栏 22）。
 */
object CCIcons {
    // 每个图标都从 [CC_ICON_PATHS] 派生 —— 路径只写一次，不存在第二份常量。
    // 命名沿用 kexiaomiao 的 Icon name（`bolt` / `card` / `air` / `cap` …），不做中英映射。

    val Home: ImageVector by lazy { build("home", CC_ICON_PATHS.getValue("home")) }
    val Calendar: ImageVector by lazy { build("calendar", CC_ICON_PATHS.getValue("calendar")) }
    val Task: ImageVector by lazy { build("task", CC_ICON_PATHS.getValue("task")) }
    val User: ImageVector by lazy { build("user", CC_ICON_PATHS.getValue("user")) }
    val Bell: ImageVector by lazy { build("bell", CC_ICON_PATHS.getValue("bell")) }
    val Search: ImageVector by lazy { build("search", CC_ICON_PATHS.getValue("search")) }
    val Settings: ImageVector by lazy { build("settings", CC_ICON_PATHS.getValue("settings")) }
    val Refresh: ImageVector by lazy { build("refresh", CC_ICON_PATHS.getValue("refresh")) }
    val Arrow: ImageVector by lazy { build("arrow", CC_ICON_PATHS.getValue("arrow")) }
    val Left: ImageVector by lazy { build("left", CC_ICON_PATHS.getValue("left")) }
    val Pin: ImageVector by lazy { build("pin", CC_ICON_PATHS.getValue("pin")) }
    val Clock: ImageVector by lazy { build("clock", CC_ICON_PATHS.getValue("clock")) }
    val Check: ImageVector by lazy { build("check", CC_ICON_PATHS.getValue("check")) }
    val Close: ImageVector by lazy { build("close", CC_ICON_PATHS.getValue("close")) }
    val Bolt: ImageVector by lazy { build("bolt", CC_ICON_PATHS.getValue("bolt")) }
    val Card: ImageVector by lazy { build("card", CC_ICON_PATHS.getValue("card")) }
    val Air: ImageVector by lazy { build("air", CC_ICON_PATHS.getValue("air")) }
    val Book: ImageVector by lazy { build("book", CC_ICON_PATHS.getValue("book")) }
    val Grid: ImageVector by lazy { build("grid", CC_ICON_PATHS.getValue("grid")) }
    val Moon: ImageVector by lazy { build("moon", CC_ICON_PATHS.getValue("moon")) }
    val Sun: ImageVector by lazy { build("sun", CC_ICON_PATHS.getValue("sun")) }
    val Monitor: ImageVector by lazy { build("monitor", CC_ICON_PATHS.getValue("monitor")) }
    val Info: ImageVector by lazy { build("info", CC_ICON_PATHS.getValue("info")) }
    val Warning: ImageVector by lazy { build("warning", CC_ICON_PATHS.getValue("warning")) }
    val Sync: ImageVector by lazy { build("sync", CC_ICON_PATHS.getValue("sync")) }
    val Map: ImageVector by lazy { build("map", CC_ICON_PATHS.getValue("map")) }
    val Sparkles: ImageVector by lazy { build("sparkles", CC_ICON_PATHS.getValue("sparkles")) }
    val Heart: ImageVector by lazy { build("heart", CC_ICON_PATHS.getValue("heart")) }
    val Chat: ImageVector by lazy { build("chat", CC_ICON_PATHS.getValue("chat")) }
    val ChevronUp: ImageVector by lazy { build("chevronUp", CC_ICON_PATHS.getValue("chevronUp")) }
    val External: ImageVector by lazy { build("external", CC_ICON_PATHS.getValue("external")) }
    val Download: ImageVector by lazy { build("download", CC_ICON_PATHS.getValue("download")) }
    val Logout: ImageVector by lazy { build("logout", CC_ICON_PATHS.getValue("logout")) }
    val Shield: ImageVector by lazy { build("shield", CC_ICON_PATHS.getValue("shield")) }
    val Storage: ImageVector by lazy { build("storage", CC_ICON_PATHS.getValue("storage")) }
    val Cap: ImageVector by lazy { build("cap", CC_ICON_PATHS.getValue("cap")) }
    val Cat: ImageVector by lazy { build("cat", CC_ICON_PATHS.getValue("cat")) }
    val Copy: ImageVector by lazy { build("copy", CC_ICON_PATHS.getValue("copy")) }
    val Folder: ImageVector by lazy { build("folder", CC_ICON_PATHS.getValue("folder")) }
    val Qr: ImageVector by lazy { build("qr", CC_ICON_PATHS.getValue("qr")) }
    val Github: ImageVector by lazy { build("github", CC_ICON_PATHS.getValue("github")) }

    /**
     * 按名称取图标 —— 对应 kexiaomiao 的 `Icon name="..."`。
     * 未知名称回退到 `info`（与 `icons.tsx` 的 `paths[name] || paths.info` 一致）。
     *
     * 数据源是 [CC_ICON_PATHS] 一张表，**不存在第二份 path 常量**，
     * 所以「加了图标忘了登记」在编译期就不可能发生。
     */
    fun byName(name: String): ImageVector {
        // 先解析真实名（未知名 → "info"），再用真实名做缓存键。
        // 否则 byName("no-such-icon") 会缓存出一个 name 叫 "no-such-icon" 的
        // info 图标，之后语义上就分不清「这是 info」还是「这是个拼错的图标」。
        val key = if (CC_ICON_PATHS.containsKey(name)) name else "info"
        return cache.getOrPut(key) { build(key, CC_ICON_PATHS.getValue(key)) }
    }

    /** 图标构建缓存：ImageVector 不可变，重复构建纯属浪费。 */
    private val cache = java.util.concurrent.ConcurrentHashMap<String, ImageVector>()
}

/**
 * 原始 SVG path 表 —— 与 `icons.tsx` 的 `paths` 对象逐条对应。
 *
 * 为什么单独暴露：单元测试要能拿到「源码里的原始字符串」，
 * 才能独立验证解析器（而不是拿解析结果自证解析器）。
 * 生产代码请用 [CCIcons.byName]，不要直接读这张表。
 */
val CC_ICON_PATHS: Map<String, String> = linkedMapOf(
    "home" to "m3 10 9-7 9 7v10h-6v-6H9v6H3z",
    "calendar" to "M4 5h16v16H4zM4 10h16M8 3v4M16 3v4M9 10v11M15 10v11",
    "task" to "m4 6 2 2 4-4M13 6h7M4 13h5M13 13h7M4 20h5M13 20h7",
    "user" to "M16 7a4 4 0 1 1-8 0 4 4 0 0 1 8 0ZM4 21v-2a8 8 0 0 1 16 0v2",
    "bell" to "M18 8a6 6 0 0 0-12 0c0 7-3 7-3 9h18c0-2-3-2-3-9M10 21h4",
    "search" to "M10.5 17.5a7 7 0 1 0 0-14 7 7 0 0 0 0 14zM20.5 20.5l-5-5",
    "settings" to "M9.4 3.2h5.2l.6 2.5 2 .9 2.3-1 2.6 4.5-1.9 1.7v.4l1.9 1.7-2.6 4.5-2.3-1-2 .9-.6 2.5H9.4l-.6-2.5-2-.9-2.3 1-2.6-4.5 1.9-1.7v-.4l-1.9-1.7 2.6-4.5 2.3 1 2-.9zM15 12a3 3 0 1 1-6 0 3 3 0 0 1 6 0Z",
    "github" to "M9 19c-4 1.3-4-2-6-2.5m12 5v-3.4a3 3 0 0 0-.8-2.3c2.7-.3 5.5-1.3 5.5-6a4.7 4.7 0 0 0-1.3-3.3 4.4 4.4 0 0 0-.1-3.3s-1-.3-3.4 1.3a13 13 0 0 0-6.4 0C6.1 2.9 5 3.2 5 3.2a4.4 4.4 0 0 0-.1 3.3 4.7 4.7 0 0 0-1.3 3.3c0 4.7 2.8 5.7 5.5 6a3 3 0 0 0-.8 2.3v3.4",
    "shield" to "M12 22s8-4 8-11V5l-8-3-8 3v6c0 7 8 11 8 11Zm-3-10 2 2 4-4",
    "external" to "M8 16 18 6M10 6h8v8",
    "download" to "M12 3v12m0 0-4-4m4 4 4-4M4 17v2a2 2 0 0 0 2 2h12a2 2 0 0 0 2-2v-2",
    "logout" to "M11 4H5v16h6m3-12 4 4-4 4m-5-4h10",
    "refresh" to "M20 7v-4l-3 3a8 8 0 1 0 3 8M20 7h-5",
    "arrow" to "m9 5 7 7-7 7",
    "left" to "m15 5-7 7 7 7",
    "pin" to "M19 9c0 5-7 12-7 12S5 14 5 9a7 7 0 0 1 14 0ZM14 9a2 2 0 1 1-4 0 2 2 0 0 1 4 0Z",
    "clock" to "M22 12a10 10 0 1 1-20 0 10 10 0 0 1 20 0ZM12 6v6l4 2",
    "check" to "m4.5 13.5 4 4L19.5 6.5",
    "close" to "m6 6 12 12M6 18 18 6",
    "bolt" to "m13 2-9 12h7l-1 8 10-13h-7z",
    "card" to "M3 5h18v14H3zM3 10h18M6 15h4",
    "air" to "M3 4h18v12H3zM7 20v-1M12 22v-3M17 20v-1M6 12h12",
    "book" to "M3 4h7l2 2 2-2h7v16h-7l-2 2-2-2H3zM12 6v16",
    "grid" to "M3 3h7v7H3zM14 3h7v7h-7zM3 14h7v7H3zM14 14h7v7h-7z",
    "moon" to "M21 13a9 9 0 0 1-10-10A9 9 0 1 0 21 13Z",
    "sun" to "M16 12a4 4 0 1 1-8 0 4 4 0 0 1 8 0ZM12 2v2M12 20v2M2 12h2M20 12h2M5 5l1 1M18 18l1 1M5 19l1-1M18 6l1-1",
    "monitor" to "M3 3h18v14H3zM8 21h8M12 17v4",
    "info" to "M22 12a10 10 0 1 1-20 0 10 10 0 0 1 20 0ZM12 11v6M12 7v1",
    "storage" to "M3 6c0-5 18-5 18 0s-18 5-18 0Zm0 0v12c0 5 18 5 18 0V6M3 12c0 5 18 5 18 0",
    "cap" to "m2 9 10-6 10 6-10 6zM6 12v6q6 5 12 0v-6M22 9v8",
    "warning" to "m12 3 10 18H2zM12 9v5M12 17v1",
    "cat" to "M4 9 3 3l6 3h6l6-3-1 6q5 12-8 12T4 9ZM8 12v1M16 12v1m-6 3 2 1 2-1",
    "sync" to "m4 8 4-4M4 8h5M4 8a8 8 0 0 1 15-2m1 10-4 4m4-4h-5m5 0a8 8 0 0 1-15 2",
    "map" to "M3 6.5 9 4l6 2.5L21 4v13.5L15 20l-6-2.5L3 20zM9 4v13.5M15 6.5V20",
    "sparkles" to "M12 3l1.7 5.3L19 10l-5.3 1.7L12 17l-1.7-5.3L5 10l5.3-1.7zM18.5 16l.8 2.2 2.2.8-2.2.8-.8 2.2-.8-2.2-2.2-.8 2.2-.8z",
    "heart" to "M12 20.5S4 15.2 4 9.5A4.5 4.5 0 0 1 12 6.8 4.5 4.5 0 0 1 20 9.5c0 5.7-8 11-8 11Z",
    "chat" to "M21 11.5a8.4 8.4 0 0 1-.9 3.8 8.5 8.5 0 0 1-7.6 4.7 8.4 8.4 0 0 1-3.8-.9L3 21l1.9-5.7a8.4 8.4 0 0 1-.9-3.8 8.5 8.5 0 0 1 4.7-7.6 8.4 8.4 0 0 1 3.8-.9h.5a8.5 8.5 0 0 1 8 8v.5Z",
    "copy" to "M9 9h10a2 2 0 0 1 2 2v8a2 2 0 0 1-2 2H9a2 2 0 0 1-2-2v-8a2 2 0 0 1 2-2ZM5 15H4a2 2 0 0 1-2-2V5a2 2 0 0 1 2-2h8a2 2 0 0 1 2 2v1",
    "folder" to "M3 7a2 2 0 0 1 2-2h4.5l2 2H19a2 2 0 0 1 2 2v8a2 2 0 0 1-2 2H5a2 2 0 0 1-2-2z",
    "qr" to "M4 4h6v6H4zM14 4h6v6h-6zM4 14h6v6H4zM14 14h2v2h-2zM18 14h2v6h-6v-2h4z",
    "chevronUp" to "m6 15 6-6 6 6",
)

/** 取某条图标的原始 path 字符串；未登记则返回 info 的路径（与渲染行为一致）。 */
fun rawPathOf(name: String): String = CC_ICON_PATHS[name] ?: CC_ICON_PATHS.getValue("info")

/** 全部图标名 —— 供组件预览页遍历，防止「加了图标忘了登记」。 */
val CC_ICON_NAMES: List<String> = listOf(
    "home", "calendar", "task", "user", "bell", "search", "settings", "refresh",
    "arrow", "left", "pin", "clock", "check", "close", "bolt", "card", "air", "book",
    "grid", "moon", "sun", "monitor", "info", "warning", "sync", "map", "sparkles",
    "heart", "chat", "chevronUp", "external", "download", "logout", "shield",
    "storage", "cap", "cat", "copy", "folder", "qr", "github",
)

/**
 * 把 SVG path 字符串转成 ImageVector。
 *
 * 只支持 kexiaomiao 图标用到的子集：M/m/L/l/H/h/V/v/C/c/Q/q/A/a/Z/z。
 * 解析器在 [PathParser] 里，单独可测。
 */
private fun build(name: String, pathData: String): ImageVector =
    ImageVector.Builder(
        name = name,
        defaultWidth = 24.dp,
        defaultHeight = 24.dp,
        viewportWidth = 24f,
        viewportHeight = 24f,
    ).apply {
        path(
            stroke = SolidColor(Color.Black),
            strokeLineWidth = 1.9f,
            strokeLineCap = StrokeCap.Round,
            strokeLineJoin = StrokeJoin.Round,
            fill = null,
        ) {
            PathParser.parseIntoBuilder(pathData, this)
        }
    }.build()
