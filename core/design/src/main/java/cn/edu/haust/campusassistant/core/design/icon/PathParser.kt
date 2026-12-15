package cn.edu.haust.campusassistant.core.design.icon

import androidx.compose.ui.graphics.vector.PathBuilder

/**
 * SVG path 迷你解析器 —— 只覆盖 kexiaomiao 图标实际用到的子集。
 *
 * ## 为什么要自己写
 * 39 个图标全是 **SVG path 字符串**（`icons.tsx` 的 `paths` 表）。Compose 没有
 * 「path 字符串 → ImageVector」的公开 API，而 `androidx.compose.ui.graphics.vector`
 * 的 `addPathNodes()` 在 UI 模块里是 internal / 需要 `PathParser`（未公开）。
 * 手写一个只支持必要命令的解析器，比引入 AndroidSVG 之类的依赖更可控。
 *
 * ## 支持的命令（kexiaomiao 用到的全部）
 * | 命令 | 含义 | 是否用到 |
 * |---|---|---|
 * | `M` / `m` | 移动（后续隐式变成 `L`） | ✅ |
 * | `L` / `l` | 直线 | ✅ |
 * | `H` / `h` | 水平线 | ✅ |
 * | `V` / `v` | 垂直线 | ✅ |
 * | `C` / `c` | 三次贝塞尔 | ✅（`air`、`github`） |
 * | `Q` / `q` | 二次贝塞尔 | ✅（`settings` 的 `q`、`storage`、`cap`） |
 * | `A` / `a` | 椭圆弧 | ✅（`user`、`clock`、`settings`、`cat`、`search`、`sun`） |
 * | `Z` / `z` | 闭合 | ✅ |
 * | `S` / `s`、`T` / `t` | 平滑贝塞尔 | ❌ 未用到，但实现里给出降级 |
 *
 * ## 坐标系
 * viewBox 是 `0 0 24 24`。`a`（相对弧）的终点是相对坐标；
 * `A`（绝对弧）的终点是绝对坐标。两者都要正确落到 `arcTo`。
 *
 * ## 可测试性
 * 本类**不依赖 Android 运行时**，纯 Kotlin + Compose graphics API，
 * 所以能在 `core:design` 的单元测试里直接跑（见 `PathParserTest`）。
 */
object PathParser {

    /**
     * 路径接收器 —— [parse] 的输出目标。
     *
     * ## 为什么抽这一层
     * Compose 的 `PathBuilder` 是 `ImageVector.Builder` 的内部类型，外部拿不到。
     * 如果 [parse] 直接依赖它，单元测试就没法验证「命令被正确分发」，
     * 只能验证「整条 path 能建出 ImageVector」——错误会被吞掉。
     * 抽出接口后，测试可以自己实现一个记录型 sink，逐条断言几何。
     */
    interface PathSink {
        fun moveTo(x: Float, y: Float)
        fun lineTo(x: Float, y: Float)
        fun curveTo(x1: Float, y1: Float, x2: Float, y2: Float, x3: Float, y3: Float)
        fun quadTo(x1: Float, y1: Float, x2: Float, y2: Float)
        fun arcTo(
            horizontalEllipseRadius: Float,
            verticalEllipseRadius: Float,
            theta: Float,
            isMoreThanHalf: Boolean,
            isPositiveArc: Boolean,
            x1: Float,
            y1: Float,
        )
        fun close()
    }

    /** 把 [PathSink] 接到 Compose 的 `PathBuilder` 上。 */
    fun parseIntoBuilder(data: String, builder: PathBuilder) {
        parse(data, object : PathSink {
            override fun moveTo(x: Float, y: Float) { builder.moveTo(x, y) }
            override fun lineTo(x: Float, y: Float) { builder.lineTo(x, y) }
            override fun curveTo(x1: Float, y1: Float, x2: Float, y2: Float, x3: Float, y3: Float) {
                builder.curveTo(x1, y1, x2, y2, x3, y3)
            }
            override fun quadTo(x1: Float, y1: Float, x2: Float, y2: Float) {
                builder.quadTo(x1, y1, x2, y2)
            }
            override fun arcTo(
                horizontalEllipseRadius: Float,
                verticalEllipseRadius: Float,
                theta: Float,
                isMoreThanHalf: Boolean,
                isPositiveArc: Boolean,
                x1: Float,
                y1: Float,
            ) {
                builder.arcTo(
                    horizontalEllipseRadius, verticalEllipseRadius, theta,
                    isMoreThanHalf, isPositiveArc, x1, y1,
                )
            }
            override fun close() { builder.close() }
        })
    }

    /** 把 [data] 解析成 path，并写入 [scope]。 */
    fun parse(data: String, scope: PathSink) {
        val tokens = tokenize(data)
        var i = 0
        // 当前点
        var cx = 0f
        var cy = 0f
        // 子路径起点（Z 之后回到这里）
        var sx = 0f
        var sy = 0f
        // 上一条命令，用于隐式重复（`M 1 2 3 4` 的后一组按 L 处理）
        var lastCmd = ' '
        // 上一个控制点（S/T 的反射用；当前图标集未用到，保留以防后续加图标）
        var lastCtrlX = 0f
        var lastCtrlY = 0f
        var prevWasCubic = false
        var prevWasQuad = false

        fun num(): Float {
            while (i < tokens.size && tokens[i] is Tok.Sep) i++
            val t = tokens.getOrNull(i) as? Tok.Num ?: error("expected number at $i in: $data")
            i++
            return t.value
        }

        fun cmd(): Char {
            while (i < tokens.size && tokens[i] is Tok.Sep) i++
            val t = tokens.getOrNull(i) as? Tok.Cmd ?: error("expected command at $i in: $data")
            i++
            return t.value
        }

        fun peek(): Char? {
            var j = i
            while (j < tokens.size && tokens[j] is Tok.Sep) j++
            return (tokens.getOrNull(j) as? Tok.Cmd)?.value
        }

        fun skipSep() {
            while (i < tokens.size && tokens[i] is Tok.Sep) i++
        }

        fun hasNumNext(): Boolean {
            skipSep()
            return i < tokens.size && tokens[i] is Tok.Num
        }

        var c = cmd()
        while (true) {
            val rel = c.isLowerCase()
            when (c.uppercaseChar()) {
                'M' -> {
                    var x = num(); var y = num()
                    if (rel) { x += cx; y += cy }
                    scope.moveTo(x, y)
                    cx = x; cy = y; sx = x; sy = y
                    // 后续坐标按 L 处理
                    while (hasNumNext()) {
                        var lx = num(); var ly = num()
                        if (rel) { lx += cx; ly += cy }
                        scope.lineTo(lx, ly)
                        cx = lx; cy = ly
                    }
                    prevWasCubic = false; prevWasQuad = false
                }
                'L' -> {
                    do {
                        var x = num(); var y = num()
                        if (rel) { x += cx; y += cy }
                        scope.lineTo(x, y)
                        cx = x; cy = y
                    } while (hasNumNext())
                    prevWasCubic = false; prevWasQuad = false
                }
                'H' -> {
                    do {
                        var x = num()
                        if (rel) x += cx
                        scope.lineTo(x, cy)
                        cx = x
                    } while (hasNumNext())
                    prevWasCubic = false; prevWasQuad = false
                }
                'V' -> {
                    do {
                        var y = num()
                        if (rel) y += cy
                        scope.lineTo(cx, y)
                        cy = y
                    } while (hasNumNext())
                    prevWasCubic = false; prevWasQuad = false
                }
                'C' -> {
                    do {
                        var c1x = num(); var c1y = num()
                        var c2x = num(); var c2y = num()
                        var x = num(); var y = num()
                        if (rel) {
                            c1x += cx; c1y += cy
                            c2x += cx; c2y += cy
                            x += cx; y += cy
                        }
                        scope.curveTo(c1x, c1y, c2x, c2y, x, y)
                        lastCtrlX = c2x; lastCtrlY = c2y
                        cx = x; cy = y
                    } while (hasNumNext())
                    prevWasCubic = true; prevWasQuad = false
                }
                'S' -> {
                    // 平滑三次：第一控制点是上一个三次控制点关于当前点的反射
                    do {
                        val c1x = if (prevWasCubic) 2 * cx - lastCtrlX else cx
                        val c1y = if (prevWasCubic) 2 * cy - lastCtrlY else cy
                        var c2x = num(); var c2y = num()
                        var x = num(); var y = num()
                        if (rel) { c2x += cx; c2y += cy; x += cx; y += cy }
                        scope.curveTo(c1x, c1y, c2x, c2y, x, y)
                        lastCtrlX = c2x; lastCtrlY = c2y
                        cx = x; cy = y
                    } while (hasNumNext())
                    prevWasCubic = true; prevWasQuad = false
                }
                'Q' -> {
                    do {
                        var qx = num(); var qy = num()
                        var x = num(); var y = num()
                        if (rel) { qx += cx; qy += cy; x += cx; y += cy }
                        scope.quadTo(qx, qy, x, y)
                        lastCtrlX = qx; lastCtrlY = qy
                        cx = x; cy = y
                    } while (hasNumNext())
                    prevWasQuad = true; prevWasCubic = false
                }
                'T' -> {
                    do {
                        val qx = if (prevWasQuad) 2 * cx - lastCtrlX else cx
                        val qy = if (prevWasQuad) 2 * cy - lastCtrlY else cy
                        var x = num(); var y = num()
                        if (rel) { x += cx; y += cy }
                        scope.quadTo(qx, qy, x, y)
                        lastCtrlX = qx; lastCtrlY = qy
                        cx = x; cy = y
                    } while (hasNumNext())
                    prevWasQuad = true; prevWasCubic = false
                }
                'A' -> {
                    do {
                        val rx = num()
                        val ry = num()
                        val rot = num()
                        val largeArc = num() != 0f
                        val sweep = num() != 0f
                        var x = num(); var y = num()
                        if (rel) { x += cx; y += cy }
                        scope.arcTo(
                            horizontalEllipseRadius = rx,
                            verticalEllipseRadius = ry,
                            theta = rot,
                            isMoreThanHalf = largeArc,
                            isPositiveArc = sweep,
                            x1 = x,
                            y1 = y,
                        )
                        cx = x; cy = y
                    } while (hasNumNext())
                    prevWasCubic = false; prevWasQuad = false
                }
                'Z' -> {
                    scope.close()
                    cx = sx; cy = sy
                    prevWasCubic = false; prevWasQuad = false
                }
                else -> error("unsupported path command '$c' in: $data")
            }

            skipSep()
            if (i >= tokens.size) break
            val next = peek()
            if (next != null) {
                c = cmd()
                lastCmd = c
            } else if (hasNumNext()) {
                // 隐式重复上一条命令（例如 `M 1 2 3 4` 或 `C ... ...`）
                c = lastCmd
            } else {
                break
            }
        }
        @Suppress("UNUSED_VARIABLE") val unused = lastCmd
    }

    // ── 词法 ───────────────────────────────────────────────────────────────

    sealed interface Tok {
        data class Cmd(val value: Char) : Tok
        data class Num(val value: Float) : Tok
        data object Sep : Tok
    }

    /**
     * 把 path 字符串切成 命令 / 数字 / 分隔符 三类 token。
     *
     * 数字支持：`-1.5`、`.5`、`1e-3`、`1.9`、及命令间无空格（`M4 5h16`）。
     * 负数前的 `-` 视为下一个数字的符号，不是分隔符 —— 这是 SVG 的规则。
     */
    fun tokenize(data: String): List<Tok> {
        val out = ArrayList<Tok>(data.length)
        var i = 0
        while (i < data.length) {
            val ch = data[i]
            when {
                ch.isWhitespace() || ch == ',' -> { out.add(Tok.Sep); i++ }
                ch.isLetter() -> { out.add(Tok.Cmd(ch)); i++ }
                ch == '-' || ch == '+' || ch.isDigit() || ch == '.' -> {
                    val start = i
                    if (ch == '-' || ch == '+') i++
                    var seenDot = false
                    var seenExp = false
                    while (i < data.length) {
                        val d = data[i]
                        if (d.isDigit()) { i++ }
                        else if (d == '.' && !seenDot && !seenExp) { seenDot = true; i++ }
                        else if ((d == 'e' || d == 'E') && !seenExp) { seenExp = true; i++ }
                        else if ((d == '-' || d == '+') && seenExp && (data[i - 1] == 'e' || data[i - 1] == 'E')) { i++ }
                        else break
                    }
                    val txt = data.substring(start, i)
                    out.add(Tok.Num(txt.toFloatOrNull() ?: error("bad number '$txt' in: $data")))
                }
                else -> error("unexpected char '$ch' in: $data")
            }
        }
        return out
    }
}
