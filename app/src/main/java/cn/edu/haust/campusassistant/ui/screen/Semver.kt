package cn.edu.haust.campusassistant.ui.screen

/**
 * 版本号解析与比较 —— 逐行对齐参考端 `apps/web/src/updater.ts:168-208`
 * （`parseSemver` / `compareSemver`）。
 *
 * 旧实现只取 `major.minor.patch`，把 `-beta.N` 预发布后缀整段丢弃，
 * 导致 `0.2.0-beta.2` 与 `0.2.0-beta.1` 被判定相等、`0.2.0-beta.2` 被判定
 * 不低于正式版 `0.2.0`，Beta 渠道更新选择与更新日志排序全错（TC-10）。
 *
 * 新规则（SemVer 2.0）：
 * - 先去掉首尾空白与开头 `v`/`V`；
 * - 主/次/修订号逐级比；
 * - 同版本号时：两者都无预发布 → 相等；正式版 > 有预发布的版本；
 * - 预发布按 `.` 分段从左到右比：
 *   - 一段缺失视为更小（`1.0.0-alpha < 1.0.0-alpha.1`）；
 *   - 都是数字按数值比（`beta.10 > beta.2`）；
 *   - 数字段 < 字母段（SemVer §11.4.4）；
 *   - 都是字母按字典序（ASCII，先小写归一）；
 * - 任一版本解析失败时回退到字符串比较（与参考端 `a.localeCompare(b)` 的
 *   确定性回退等价，Kotlin 用 `compareTo`）。
 */
internal data class ParsedSemver(
    val major: Int,
    val minor: Int,
    val patch: Int,
    /** 预发布段；数字段存为 Int，字母段存为小写 String。空表示正式版。 */
    val pre: List<Any>,
)

internal object Semver {

    private val VERSION_RE = Regex("^(\\d+)\\.(\\d+)\\.(\\d+)(?:-([0-9A-Za-z.-]+))?")

    fun parse(version: String): ParsedSemver? {
        val clean = version.trim().removePrefix("v").removePrefix("V")
        val m = VERSION_RE.find(clean) ?: return null
        val pre = m.groupValues[4]
            .takeIf { it.isNotEmpty() }
            ?.split('.')
            ?.map { part -> part.toIntOrNull()?.let { it as Any } ?: part.lowercase() }
            ?: emptyList()
        return ParsedSemver(
            major = m.groupValues[1].toIntOrNull() ?: return null,
            minor = m.groupValues[2].toIntOrNull() ?: return null,
            patch = m.groupValues[3].toIntOrNull() ?: return null,
            pre = pre,
        )
    }

    /** 返回 >0 表示 a 比 b 新，<0 表示 a 比 b 旧，0 表示相等。 */
    fun compare(a: String, b: String): Int {
        val pa = parse(a) ?: return a.compareTo(b)
        val pb = parse(b) ?: return a.compareTo(b)
        if (pa.major != pb.major) return pa.major.compareTo(pb.major)
        if (pa.minor != pb.minor) return pa.minor.compareTo(pb.minor)
        if (pa.patch != pb.patch) return pa.patch.compareTo(pb.patch)
        if (pa.pre.isEmpty() && pb.pre.isEmpty()) return 0
        // 正式版 > 同版本号的预发布版
        if (pa.pre.isEmpty()) return 1
        if (pb.pre.isEmpty()) return -1
        val len = maxOf(pa.pre.size, pb.pre.size)
        for (i in 0 until len) {
            val xa = pa.pre.getOrNull(i) ?: return -1
            val xb = pb.pre.getOrNull(i) ?: return 1
            if (xa == xb) continue
            if (xa is Int && xb is Int) return xa.compareTo(xb)
            // 数字段 < 字母段
            if (xa is Int) return -1
            if (xb is Int) return 1
            return (xa as String).compareTo(xb as String).let { if (it < 0) -1 else 1 }
        }
        return 0
    }
}
