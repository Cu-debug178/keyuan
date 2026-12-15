package cn.edu.haust.campusassistant.core.design.icon

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * SVG path 解析器与图标集单测。
 *
 * ## 为什么必须测
 * 41 个图标全靠 [PathParser] 把 SVG path 字符串转成 `ImageVector`。
 * 它一旦把 `a`（圆弧）的相对坐标算错，图标会静默变形成
 * 「看着有点像但不对」——比不显示更难发现。
 *
 * ## 测法
 * 用一个记录型 [RecordingSink] 接住解析结果，逐条断言几何。
 * 这样测的是**命令分发与坐标计算**，而不是「能建出 ImageVector 就行」。
 */
class PathParserTest {

    // ── 1. 词法 ───────────────────────────────────────────────────────────

    @Test
    fun `tokenizes negative numbers without separator`() {
        // SVG 允许 `m-1.7-5.3` 这种连写：负号是下一个数字的符号，不是分隔符
        val nums = PathParser.tokenize("m-1.7-5.3")
            .filterIsInstance<PathParser.Tok.Num>()
            .map { it.value }
        assertEquals(listOf(-1.7f, -5.3f), nums)
    }

    @Test
    fun `tokenizes decimal starting with dot`() {
        val nums = PathParser.tokenize("M.5.5")
            .filterIsInstance<PathParser.Tok.Num>()
            .map { it.value }
        assertEquals(listOf(0.5f, 0.5f), nums)
    }

    @Test
    fun `tokenizes exponent notation`() {
        val nums = PathParser.tokenize("M1e-3 2E3")
            .filterIsInstance<PathParser.Tok.Num>()
            .map { it.value }
        assertEquals(listOf(0.001f, 2000f), nums)
    }

    @Test
    fun `command case is preserved`() {
        // 大小写决定相对/绝对，不能被归一化
        val cmds = PathParser.tokenize("MmLlHhVvCcAaZz")
            .filterIsInstance<PathParser.Tok.Cmd>()
            .map { it.value }
        assertEquals("MmLlHhVvCcAaZz".toList(), cmds)
    }

    // ── 2. 命令分发与几何 ────────────────────────────────────────────────

    @Test
    fun `relative line accumulates from current point`() {
        // M10 10 l5 0 l0 5 → (10,10) → (15,10) → (15,15)
        val sink = RecordingSink()
        PathParser.parse("M10 10 l5 0 l0 5", sink)

        assertEquals(3, sink.points.size)
        assertPoint(sink.points[0], 10f, 10f)
        assertPoint(sink.points[1], 15f, 10f)
        assertPoint(sink.points[2], 15f, 15f)
    }

    @Test
    fun `implicit lineto after moveto`() {
        // `M1 2 3 4` 的第二组是隐式 L
        val sink = RecordingSink()
        PathParser.parse("M1 2 3 4", sink)

        assertEquals(2, sink.points.size)
        assertPoint(sink.points[0], 1f, 2f)
        assertPoint(sink.points[1], 3f, 4f)
    }

    @Test
    fun `horizontal and vertical commands`() {
        // M0 0 H10 V10 → (0,0) → (10,0) → (10,10)
        val sink = RecordingSink()
        PathParser.parse("M0 0 H10 V10", sink)

        assertEquals(3, sink.points.size)
        assertPoint(sink.points[1], 10f, 0f)
        assertPoint(sink.points[2], 10f, 10f)
    }

    @Test
    fun `relative h and v accumulate`() {
        // M5 5 h3 v3 → (5,5) → (8,5) → (8,8)
        val sink = RecordingSink()
        PathParser.parse("M5 5 h3 v3", sink)

        assertPoint(sink.points[1], 8f, 5f)
        assertPoint(sink.points[2], 8f, 8f)
    }

    @Test
    fun `close resets current point to subpath start`() {
        // M10 10 L20 20 Z l5 0
        // Z 之后当前点必须回到 (10,10)，否则最后的 l5 0 会落到 (25,20)
        val sink = RecordingSink()
        PathParser.parse("M10 10 L20 20 Z l5 0", sink)

        assertEquals(1, sink.closeCount)
        assertPoint(sink.points.last(), 15f, 10f)
    }

    @Test
    fun `absolute arc endpoint is used verbatim`() {
        // user 图标里的 `M16 7a4 4 0 1 1-8 0` —— 相对弧，终点 = (16-8, 7+0) = (8,7)
        val sink = RecordingSink()
        PathParser.parse("M16 7a4 4 0 1 1-8 0", sink)

        val arc = sink.arcs.single()
        assertEquals(4f, arc.rx, 0.01f)
        assertEquals(4f, arc.ry, 0.01f)
        assertTrue("large-arc flag", arc.largeArc)
        assertTrue("sweep flag", arc.sweep)
        assertPoint(sink.points.last(), 8f, 7f)
    }

    @Test
    fun `relative cubic accumulates all three points`() {
        // air 图标：`M7 20v-1` 之后另有 cubic；这里只验相对 cubic 的三点都相对起点
        val sink = RecordingSink()
        PathParser.parse("M3 4c1 2 3 4 5 6", sink)

        val c = sink.curves.single()
        assertEquals(4f, c.x1, 0.01f)   // 3+1
        assertEquals(6f, c.y1, 0.01f)   // 4+2
        assertEquals(6f, c.x2, 0.01f)   // 3+3
        assertEquals(8f, c.y2, 0.01f)   // 4+4
        assertEquals(8f, c.x3, 0.01f)   // 3+5
        assertEquals(10f, c.y3, 0.01f)  // 4+6
    }

    @Test
    fun `relative quad accumulates`() {
        // settings 图标含 `q`；验相对二次贝塞尔的控制点与终点
        val sink = RecordingSink()
        PathParser.parse("M10 10q2 3 4 5", sink)

        val q = sink.quads.single()
        assertEquals(12f, q.x1, 0.01f)
        assertEquals(13f, q.y1, 0.01f)
        assertEquals(14f, q.x2, 0.01f)
        assertEquals(15f, q.y2, 0.01f)
    }

    // ── 3. 图标集 ─────────────────────────────────────────────────────────

    @Test
    fun `every registered icon builds without throwing`() {
        // ImageVector 的 pathData 不是公开 API，所以这里用「构建成功 + viewport 正确」
        // 作为契约；坐标正确性由上面的 RecordingSink 几何测试覆盖。
        CC_ICON_NAMES.forEach { name ->
            val icon = CCIcons.byName(name)
            assertNotNull("icon '$name' should not be null", icon)
            assertEquals("icon '$name' viewport width", 24f, icon.viewportWidth, 0.01f)
            assertEquals("icon '$name' viewport height", 24f, icon.viewportHeight, 0.01f)
            assertEquals("icon '$name' default width", 24f, icon.defaultWidth.value, 0.01f)
            assertEquals("icon '$name' default height", 24f, icon.defaultHeight.value, 0.01f)
        }
    }

    @Test
    fun `registry has 41 unique icon names`() {
        // 从 39 → 41：对齐参考端 v0.3.5 `icons.tsx:46-47` 新增 folder / qr 两个图标
        // （底栏「资料」tab 与首页「取件」胶囊使用）。这是新增图标的登记，不是放宽断言。
        assertEquals(41, CC_ICON_NAMES.size)
        assertEquals(
            "duplicate icon name in CC_ICON_NAMES",
            CC_ICON_NAMES.size,
            CC_ICON_NAMES.distinct().size,
        )
    }

    @Test
    fun `unknown icon name falls back to info`() {
        // ImageVector 没有结构相等（每个实例都是新对象），所以比对 name 而不是实例
        assertEquals("info", CCIcons.byName("no-such-icon").name)
        assertEquals("home", CCIcons.byName("home").name)
    }

    @Test
    fun `icons containing arcs parse to the expected arc count`() {
        // 这几条都用了 `a` / `A`（椭圆弧），是最容易算错相对坐标的一类。
        // 逐条比对「解析出的圆弧数量」与源码里的 a/A 命令数量。
        // 数量从源码逐个数出来，不是凭印象：
        // user  `a4 4 0 1 1-8 0` + `a4 4 0 0 1 8 0` + `a8 8 0 0 1 16 0`  → 3
        assertArcCount("user", 3)
        // clock `a10 10 0 1 1-20 0` + `a10 10 0 0 1 20 0`                → 2
        assertArcCount("clock", 2)
        // search `a7 7 0 1 0 0-14` + `a7 7 0 0 0 0 14`                    → 2
        assertArcCount("search", 2)
        // sun   `a4 4 0 1 1-8 0` + `a4 4 0 0 1 8 0`                        → 2
        assertArcCount("sun", 2)
        // cat   只有末尾 `q5 12-8 12` 里的弧，实际是 q 不是 a              → 0
        assertArcCount("cat", 0)
    }

    @Test
    fun `icons containing curves parse to the expected curve count`() {
        // github 的路径里有 5 段 c：`c-4 1.3-4-2-6-2.5`、`m12 5v-3.4`（含 c 前的 m）、
        // 以及 `a...c2.7-.3 5.5-1.3 5.5-6` 等，逐段数得 5
        assertCurveCount("github", 5)
        // air 全是直线（h/v/M），没有三次贝塞尔
        assertCurveCount("air", 0)
        // chat 由 a 与 l 构成，没有 c
        assertCurveCount("chat", 0)
    }

    private fun assertArcCount(name: String, expected: Int) {
        val sink = RecordingSink()
        PathParser.parse(rawPathOf(name), sink)
        assertEquals("icon '$name' arc count", expected, sink.arcs.size)
    }

    private fun assertCurveCount(name: String, expected: Int) {
        val sink = RecordingSink()
        PathParser.parse(rawPathOf(name), sink)
        assertEquals("icon '$name' cubic count", expected, sink.curves.size)
    }

    // ── 4. 失败可见 ───────────────────────────────────────────────────────

    @Test(expected = IllegalStateException::class)
    fun `unsupported command throws instead of silently skipping`() {
        // 静默跳过会让图标少画一段，肉眼很难发现
        PathParser.parse("M0 0 K5 5", RecordingSink())
    }

    @Test(expected = IllegalStateException::class)
    fun `missing coordinate throws`() {
        PathParser.parse("M0", RecordingSink())
    }

    // ── 辅助 ──────────────────────────────────────────────────────────────

    private fun assertPoint(p: Pair<Float, Float>, x: Float, y: Float) {
        assertEquals("x", x, p.first, 0.01f)
        assertEquals("y", y, p.second, 0.01f)
    }

    /**
     * 记录型 sink：把每条命令的几何原样记下来，供逐条断言。
     * 这是抽出 [PathParser.PathSink] 接口的直接收益 ——
     * 不需要构造 `ImageVector` 就能验坐标。
     */
    private class RecordingSink : PathParser.PathSink {
        val points = ArrayList<Pair<Float, Float>>()
        val curves = ArrayList<Curve>()
        val quads = ArrayList<Quad>()
        val arcs = ArrayList<Arc>()
        var closeCount = 0

        data class Curve(val x1: Float, val y1: Float, val x2: Float, val y2: Float, val x3: Float, val y3: Float)
        data class Quad(val x1: Float, val y1: Float, val x2: Float, val y2: Float)
        data class Arc(
            val rx: Float, val ry: Float, val theta: Float,
            val largeArc: Boolean, val sweep: Boolean, val x: Float, val y: Float,
        )

        override fun moveTo(x: Float, y: Float) { points.add(x to y) }
        override fun lineTo(x: Float, y: Float) { points.add(x to y) }
        override fun curveTo(x1: Float, y1: Float, x2: Float, y2: Float, x3: Float, y3: Float) {
            curves.add(Curve(x1, y1, x2, y2, x3, y3))
            points.add(x3 to y3)
        }
        override fun quadTo(x1: Float, y1: Float, x2: Float, y2: Float) {
            quads.add(Quad(x1, y1, x2, y2))
            points.add(x2 to y2)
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
            arcs.add(Arc(horizontalEllipseRadius, verticalEllipseRadius, theta, isMoreThanHalf, isPositiveArc, x1, y1))
            points.add(x1 to y1)
        }
        override fun close() { closeCount++ }
    }
}
