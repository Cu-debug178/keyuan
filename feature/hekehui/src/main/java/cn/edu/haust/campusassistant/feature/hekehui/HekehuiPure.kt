package cn.edu.haust.campusassistant.feature.hekehui

import kotlin.math.roundToLong

/**
 * 河科汇纯函数 —— 逐条对齐参考端 v0.3.5 `lib/hekehui.ts:296-388` 与 `HekehuiHub.tsx:304-470`。
 *
 * 全部是纯 Kotlin（无 Android / Compose 依赖），便于 JVM 单测锁住边界值。
 */
object HekehuiPure {

    /** `formatBytes`（`lib/hekehui.ts:296-302`）。 */
    fun formatBytes(bytes: Long): String {
        if (bytes <= 0L) return "未知大小"
        if (bytes < 1024L) return "$bytes B"
        if (bytes < 1024L * 1024L) {
            return "${oneDecimal(bytes / 1024.0)} KB"
        }
        return "${twoDecimals(bytes / (1024.0 * 1024.0))} MB"
    }

    /** JS `toFixed(1)` / `toFixed(2)` 的四舍五入（用 HALF_UP 避免银行家舍入偏差）。 */
    fun oneDecimal(v: Double): String = String.format(java.util.Locale.US, "%.1f", v)
    fun twoDecimals(v: Double): String = String.format(java.util.Locale.US, "%.2f", v)
    fun threeDecimals(v: Double): String = String.format(java.util.Locale.US, "%.3f", v)

    /** 河科大 5.0 绩点换算（60 分对应 1.0，每 +1 分 +0.1，最高 5.0；不及格 0）。 */
    fun scoreToGpa5(score: Double): Double {
        if (score.isNaN() || score.isInfinite() || score < 60.0) return 0.0
        return minOf(5.0, maxOf(1.0, (score - 50.0) / 10.0))
    }

    /** 标准 4.0 绩点换算（`lib/hekehui.ts:345-356` 十档阶梯）。 */
    fun scoreToGpa4(score: Double): Double {
        if (score.isNaN() || score.isInfinite() || score < 60.0) return 0.0
        return when {
            score >= 90.0 -> 4.0
            score >= 85.0 -> 3.7
            score >= 82.0 -> 3.3
            score >= 78.0 -> 3.0
            score >= 75.0 -> 2.7
            score >= 72.0 -> 2.3
            score >= 68.0 -> 2.0
            score >= 64.0 -> 1.5
            else -> 1.0
        }
    }

    data class GpaSummary(
        val totalCredits: Double = 0.0,
        val avgScore: Double = 0.0,
        val gpa5: Double = 0.0,
        val gpa4: Double = 0.0,
    )

    /** 加权汇总（`lib/hekehui.ts:358-375`）：`credits <= 0` 跳过；无有效学分全 0。 */
    fun summarizeGpa(courses: List<GpaCourseEntry>): GpaSummary {
        var totalCredits = 0.0
        var weightedScore = 0.0
        var weightedGpa5 = 0.0
        var weightedGpa4 = 0.0
        for (c in courses) {
            if (c.credits <= 0.0) continue
            totalCredits += c.credits
            weightedScore += c.score * c.credits
            weightedGpa5 += scoreToGpa5(c.score) * c.credits
            weightedGpa4 += scoreToGpa4(c.score) * c.credits
        }
        return if (totalCredits > 0.0) {
            GpaSummary(
                totalCredits = totalCredits,
                avgScore = weightedScore / totalCredits,
                gpa5 = weightedGpa5 / totalCredits,
                gpa4 = weightedGpa4 / totalCredits,
            )
        } else {
            GpaSummary()
        }
    }

    /** 默认 3 门课程（`lib/hekehui.ts:321-325`，与 web 版一致，不取独立 app 的 4 门）。 */
    val DEFAULT_GPA_COURSES: List<GpaCourseEntry> = listOf(
        GpaCourseEntry("gpa-1", "高等数学 A", 5.5, 86.0),
        GpaCourseEntry("gpa-2", "大学英语", 3.5, 84.0),
        GpaCourseEntry("gpa-3", "程序设计基础", 3.0, 91.0),
    )

    /** 收藏切换：存在则删，不存在则追加（保持原有顺序）。 */
    fun toggleFavorite(list: List<String>, id: String): List<String> =
        if (id in list) list.filter { it != id } else (list + id).distinct()

    /**
     * 资料过滤（`HekehuiHub.tsx:386-402`）：
     * - `discipline == "收藏"` 时按 favSet 过滤；
     * - 其它学科精确匹配；
     * - 关键词不区分大小写匹配 title / course / discipline / summary 任一子串。
     */
    fun filterResources(
        resources: List<ResourceItem>,
        query: String,
        discipline: String,
        favorites: Set<String>,
    ): List<ResourceItem> {
        val term = query.trim().lowercase()
        return resources.filter { item ->
            if (discipline == "收藏" && item.id !in favorites) return@filter false
            if (discipline != "全部" && discipline != "收藏" && item.discipline != discipline) return@filter false
            if (term.isEmpty()) return@filter true
            item.title.lowercase().contains(term) ||
                item.course.lowercase().contains(term) ||
                item.discipline.lowercase().contains(term) ||
                item.summary.lowercase().contains(term)
        }
    }

    /** 学科计数（`HekehuiHub.tsx:373-379`）。 */
    fun disciplineCounts(resources: List<ResourceItem>): Map<String, Int> {
        val map = LinkedHashMap<String, Int>()
        for (r in resources) map[r.discipline] = (map[r.discipline] ?: 0) + 1
        return map
    }

    /** 文档来源白名单（`lib/hekehui.ts:320` / `fetchDocumentArrayBuffer`）。 */
    private val DOC_URL = Regex("^https://files\\.luoyangcampus\\.cn/.*", RegexOption.IGNORE_CASE)

    fun isAllowedDocumentUrl(url: String?): Boolean =
        url != null && DOC_URL.matches(url)

    /**
     * GPA 新增课程输入校验（`HekehuiHub.tsx:426-440`）。
     * 返回 null = 通过；否则返回要 toast 的中文错误文案。
     */
    fun validateGpaInput(credits: Double, score: Double): String? {
        if (credits.isNaN() || credits.isInfinite() || credits <= 0.0 || credits > 20.0) {
            return "请输入有效学分（0.5 ~ 20）"
        }
        if (score.isNaN() || score.isInfinite() || score < 0.0 || score > 100.0) {
            return "请输入有效百分制成绩（0 ~ 100）"
        }
        return null
    }

    /** 空课程名回退 `课程 N`（N = 现有列表长度 + 1）。 */
    fun resolveCourseName(raw: String, existingCount: Int): String =
        raw.trim().ifBlank { "课程 ${existingCount + 1}" }

    /** 同步冷却判定（`lib/hekehui.ts:191-194` + `HekehuiHub.tsx:331-335`）。 */
    fun shouldAutoSync(lastCheckMs: Long, nowMs: Long): Boolean =
        lastCheckMs <= 0L || nowMs - lastCheckMs >= HekehuiConstants.CATALOG_SYNC_COOLDOWN_MS

    /** 非 force 且已有 etag 时才带 If-None-Match（`lib/hekehui.ts:205-206`）。 */
    fun shouldSendIfNoneMatch(force: Boolean, etag: String?): Boolean =
        !force && !etag.isNullOrBlank()

    /** ISO 时间戳前 10 位（`HekehuiHub.tsx:487` 的 `catalog.updatedAt.slice(0, 10)`）。 */
    fun dateOnly(iso: String): String = iso.take(10)

    /** 把半开区间 [0, 100] 外的值夹回，辅助输入框。 */
    fun clamp(v: Double, lo: Double, hi: Double): Double = v.coerceIn(lo, hi)

    /** JS `toFixed` 用到的近似（仅测试辅助，避免 -0.0 输出）。 */
    internal fun cleanZero(v: Double): Double = if (v == 0.0) 0.0 else v

    internal fun round2(v: Double): Double = (v * 100.0).roundToLong() / 100.0
}
