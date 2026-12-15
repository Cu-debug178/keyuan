package cn.edu.haust.campusassistant.ui.screen.home

import java.util.Locale
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.round
import kotlin.math.sin

/**
 * 程序化地图细节层 —— 逐行翻译 `apps/web/src/map-details.ts`（541 行，v0.3.4 新增）。
 *
 * ## 它解决什么
 * 离线 GeoJSON 里的 `green` 图层只给出「跑道 / 球场」的**外轮廓**，放大后是一块纯色补丁。
 * 参考站为了让 2.5D 校园图达到高德地图的精细度，在客户端**按轮廓几何程序化生成**：
 *   · 4 道同心椭圆形田径跑道线 + 足球场中线/中圈/大禁区/小禁区/罚球弧
 *   · 篮球场 / 网球场 / 排球场的三分线、三秒区、中圈、球网
 *   · 西苑人行天桥（桥面 / 护栏 / 桥墩 / 四级阶梯）
 *   · 开元湖上桥梁（`roads.properties.bridge=true`）与公教悬空连廊
 * 这些不是「装饰」，是用户在放大的地图上判断「这是操场还是篮球场」的唯一依据。
 *
 * ## 为什么是纯 Kotlin + 字符串输出
 * 与 [CampusMapStyle] 同理：`org.json` 是 Android 平台类，JVM 单测不可用；
 * 而这里全是向量数学，抽成纯函数后可以在 JVM 上逐条断言（见 `CampusMapDetailsTest`）。
 * [CampusRawGeo] 是「已读好的原始几何」，由 [JsonCampusSource.rawGeo] 提供，
 * 于是 JSON 读取层与几何计算层彻底分离。
 *
 * ## 坐标系
 * 输入输出都是 **WGS-84**（与 `*-campus.json` 一致）。局部平面米坐标只在
 * [toGeo] 内部存在：`xM` 向东、`yM` 向北，`angleRad` 是「Y 轴沿长边」的旋转角。
 */
data class RawLine(
    val id: String,
    val kind: String,
    val bridge: Boolean,
    val points: List<Pair<Double, Double>>,
)

/** 一个带 `id`/`kind` 的多边形要素（只取外环 —— 校园图上没有孔洞）。 */
data class RawPolygonFeature(
    val id: String,
    val kind: String,
    val ring: List<Pair<Double, Double>>,
)

/** [CampusMapDetails] 的输入：程序化细节只需要这三类原始几何。 */
data class CampusRawGeo(
    val roads: List<RawLine> = emptyList(),
    val greens: List<RawPolygonFeature> = emptyList(),
    /** 公教连廊的外环（`buildings.id == gongjiao-corridor`），开元才有 */
    val corridor: List<Pair<Double, Double>>? = null,
)

/** 一条离线中文路名的锚点（`RoadLabelAnchor`）。 */
data class RoadLabelAnchor(
    val id: String,
    val name: String,
    /** WGS-84 `(经度, 纬度)` */
    val center: Pair<Double, Double>,
    val major: Boolean = false,
)

/**
 * 一个校区的地图细节层。
 *
 * @property sportsPadsJson `sportsPads` 的 GeoJSON（跑道 / 球场底面）
 * @property sportsLinesJson `sportsLines` 的 GeoJSON（跑道线 / 足球场线 / 球场线）
 * @property elevatedJson `elevated` 的 GeoJSON（天桥 / 桥梁 / 连廊，带 `base`/`height`）
 * @property roadLabels 离线中文路名锚点（由覆盖层按缩放画，零字体 PBF 依赖）
 */
data class CampusMapDetails(
    val sportsPadsJson: String,
    val sportsLinesJson: String,
    val elevatedJson: String,
    val roadLabels: List<RoadLabelAnchor>,
)

object CampusMapDetailBuilder {

    // ── 平面坐标换算（`map-details.ts:41-54`）───────────────────────────

    private const val DEG_LAT_M = 110540.0

    private fun degLonM(lat: Double): Double = 111320.0 * cos(Math.toRadians(lat))

    /** 保留 6 位小数（JS `+(v.toFixed(6))`：数值化后尾零会消失）。 */
    private fun r6(v: Double): Double = round(v * 1e6) / 1e6

    /** 将局部平面米坐标 `(xM, yM)` 绕原点旋转 `angleRad` 后转回经纬度。 */
    private fun toGeo(
        origin: Pair<Double, Double>,
        xM: Double,
        yM: Double,
        angleRad: Double,
    ): Pair<Double, Double> {
        val c = cos(angleRad)
        val s = sin(angleRad)
        val rx = xM * c - yM * s
        val ry = xM * s + yM * c
        return r6(origin.first + rx / degLonM(origin.second)) to
            r6(origin.second + ry / DEG_LAT_M)
    }

    private fun rectRing(
        origin: Pair<Double, Double>,
        cx: Double,
        cy: Double,
        w: Double,
        h: Double,
        angleRad: Double,
    ): List<Pair<Double, Double>> {
        val hw = w / 2
        val hh = h / 2
        return listOf(
            toGeo(origin, cx - hw, cy - hh, angleRad),
            toGeo(origin, cx + hw, cy - hh, angleRad),
            toGeo(origin, cx + hw, cy + hh, angleRad),
            toGeo(origin, cx - hw, cy + hh, angleRad),
            toGeo(origin, cx - hw, cy - hh, angleRad),
        )
    }

    private fun arcLine(
        origin: Pair<Double, Double>,
        cx: Double,
        cy: Double,
        r: Double,
        startRad: Double,
        endRad: Double,
        angleRad: Double,
        segments: Int = 20,
    ): List<Pair<Double, Double>> {
        val pts = ArrayList<Pair<Double, Double>>(segments + 1)
        for (i in 0..segments) {
            val t = startRad + (endRad - startRad) * i / segments
            pts.add(toGeo(origin, cx + cos(t) * r, cy + sin(t) * r, angleRad))
        }
        return pts
    }

    /** 椭圆形跑道环：上下两个半圆 + 两段直道（`map-details.ts:86-100`）。 */
    private fun ovalRing(
        origin: Pair<Double, Double>,
        halfW: Double,
        halfStraight: Double,
        angleRad: Double,
        segs: Int = 16,
    ): List<Pair<Double, Double>> {
        val pts = ArrayList<Pair<Double, Double>>(2 * (segs + 1) + 1)
        // 顶部半圆（y = +halfStraight）
        for (i in 0..segs) {
            val t = PI * i / segs
            pts.add(toGeo(origin, cos(t) * halfW, halfStraight + sin(t) * halfW, angleRad))
        }
        // 底部半圆（y = -halfStraight）
        for (i in 0..segs) {
            val t = PI + PI * i / segs
            pts.add(toGeo(origin, cos(t) * halfW, -halfStraight + sin(t) * halfW, angleRad))
        }
        pts.add(pts.first())
        return pts
    }

    /** `fitOrientedBox` 的结果：`widthM <= lengthM`，Y 轴沿长边。 */
    private data class OrientedBox(
        val center: Pair<Double, Double>,
        val widthM: Double,
        val lengthM: Double,
        val angleRad: Double,
    )

    /**
     * 拟合多边形的主轴外接矩形（`map-details.ts:102-165`）。
     *
     * 用最长边做主方向，把顶点旋转到该方向后取轴对齐包围盒，
     * 于是「斜着画的操场」也能得到正确的长宽与朝向 —— 这是跑道线不出框的前提。
     */
    private fun fitOrientedBox(ring: List<Pair<Double, Double>>): OrientedBox? {
        if (ring.size < 4) return null
        val closed = ring.first() == ring.last()
        val n = if (closed) ring.size - 1 else ring.size
        if (n < 3) return null

        var sx = 0.0
        var sy = 0.0
        for (i in 0 until n) {
            sx += ring[i].first
            sy += ring[i].second
        }
        val ref = (sx / n) to (sy / n)
        val lonM = degLonM(ref.second)

        // 找最长边确定主方向
        var bestLen = -1.0
        var bestAngle = 0.0
        for (i in 0 until n) {
            val a = ring[i]
            val b = ring[(i + 1) % n]
            val dx = (b.first - a.first) * lonM
            val dy = (b.second - a.second) * DEG_LAT_M
            val d = hypot(dx, dy)
            if (d > bestLen) {
                bestLen = d
                bestAngle = atan2(dy, dx)
            }
        }

        // 旋转坐标系使 Y 轴沿最长边方向
        val angleRad = bestAngle - PI / 2
        val c = cos(-angleRad)
        val s = sin(-angleRad)
        var minX = Double.POSITIVE_INFINITY
        var maxX = Double.NEGATIVE_INFINITY
        var minY = Double.POSITIVE_INFINITY
        var maxY = Double.NEGATIVE_INFINITY
        for (i in 0 until n) {
            val dx = (ring[i].first - ref.first) * lonM
            val dy = (ring[i].second - ref.second) * DEG_LAT_M
            val lx = dx * c - dy * s
            val ly = dx * s + dy * c
            if (lx < minX) minX = lx
            if (lx > maxX) maxX = lx
            if (ly < minY) minY = ly
            if (ly > maxY) maxY = ly
        }

        val w = maxX - minX
        val h = maxY - minY
        val center = toGeo(ref, (minX + maxX) / 2, (minY + maxY) / 2, angleRad)
        return if (w > h) {
            OrientedBox(center, widthM = h, lengthM = w, angleRad = angleRad + PI / 2)
        } else {
            OrientedBox(center, widthM = w, lengthM = h, angleRad = angleRad)
        }
    }

    // ── GeoJSON 输出 ────────────────────────────────────────────────────

    /** 数字输出：整数不带 `.0`，其余最多 6 位小数（与 JS 数值化后的 JSON 一致）。 */
    private fun num(v: Double): String {
        if (v == floor(v) && abs(v) < 1e15) return v.toLong().toString()
        return String.format(Locale.US, "%.6f", v).trimEnd('0').trimEnd('.')
    }

    private fun coordsJson(points: List<Pair<Double, Double>>): String =
        points.joinToString(",", prefix = "[", postfix = "]") { (lng, lat) ->
            "[${num(lng)},${num(lat)}]"
        }

    private fun pointJson(p: Pair<Double, Double>): String = "[${num(p.first)},${num(p.second)}]"

    private class Collector {
        val features = ArrayList<String>(256)

        fun polygon(kind: String, ring: List<Pair<Double, Double>>) {
            features.add(
                "{\"type\":\"Feature\",\"properties\":{\"kind\":\"$kind\"}," +
                    "\"geometry\":{\"type\":\"Polygon\",\"coordinates\":[${coordsJson(ring)}]}}",
            )
        }

        fun line(kind: String, points: List<Pair<Double, Double>>) {
            features.add(
                "{\"type\":\"Feature\",\"properties\":{\"kind\":\"$kind\"}," +
                    "\"geometry\":{\"type\":\"LineString\",\"coordinates\":${coordsJson(points)}}}",
            )
        }

        fun elevated(kind: String, base: Double, height: Double, ring: List<Pair<Double, Double>>) {
            features.add(
                "{\"type\":\"Feature\",\"properties\":{\"kind\":\"$kind\"," +
                    "\"base\":${num(base)},\"height\":${num(height)}}," +
                    "\"geometry\":{\"type\":\"Polygon\",\"coordinates\":[${coordsJson(ring)}]}}",
            )
        }

        fun toJson(): String =
            "{\"type\":\"FeatureCollection\",\"features\":[${features.joinToString(",")}]}"
    }

    // ── 足球场 + 田径跑道（`map-details.ts:179-240`）─────────────────────

    private fun addSoccerAndTrack(
        center: Pair<Double, Double>,
        widthM: Double,
        lengthM: Double,
        angleRad: Double,
        pads: Collector,
        lines: Collector,
        includeTrackPad: Boolean,
    ) {
        val pw = min(widthM * 0.88, 68.0)
        val pl = min(lengthM * 0.88, 105.0)
        val hw = pw / 2
        val hl = pl / 2

        // 1. 多道环形田径跑道线（4 道同心椭圆）
        val trackStraight = hl * 0.86
        if (includeTrackPad) {
            pads.polygon("track-pad", ovalRing(center, hw + 13.5, trackStraight, angleRad, 18))
        }
        for (offset in listOf(2.4, 5.4, 8.4, 11.4)) {
            lines.line("track-lane", ovalRing(center, hw + offset, trackStraight, angleRad, 18))
        }

        // 2. 标准足球场边线、中线、中圈
        lines.line("pitch-line", rectRing(center, 0.0, 0.0, pw, pl, angleRad))
        lines.line(
            "pitch-line",
            listOf(toGeo(center, -hw, 0.0, angleRad), toGeo(center, hw, 0.0, angleRad)),
        )
        lines.line(
            "pitch-line",
            arcLine(center, 0.0, 0.0, min(9.15, pw * 0.14), 0.0, PI * 2, angleRad, 24),
        )

        // 3. 南北两端大禁区、小禁区、罚球弧
        val penW = min(40.3, pw * 0.6)
        val penD = min(16.5, pl * 0.165)
        val goalW = min(18.3, pw * 0.28)
        val goalD = min(5.5, pl * 0.058)
        val arcR = min(9.15, pw * 0.13)

        for (dir in listOf(-1.0, 1.0)) {
            val goalY = dir * hl
            // 大禁区
            lines.line(
                "pitch-line",
                listOf(
                    toGeo(center, -penW / 2, goalY, angleRad),
                    toGeo(center, -penW / 2, goalY - dir * penD, angleRad),
                    toGeo(center, penW / 2, goalY - dir * penD, angleRad),
                    toGeo(center, penW / 2, goalY, angleRad),
                ),
            )
            // 小禁区
            lines.line(
                "pitch-line",
                listOf(
                    toGeo(center, -goalW / 2, goalY, angleRad),
                    toGeo(center, -goalW / 2, goalY - dir * goalD, angleRad),
                    toGeo(center, goalW / 2, goalY - dir * goalD, angleRad),
                    toGeo(center, goalW / 2, goalY, angleRad),
                ),
            )
            // 罚球弧
            val spotY = goalY - dir * (penD * 0.67)
            val startA = if (dir == 1.0) PI + 0.62 else 0.62
            val endA = if (dir == 1.0) PI * 2 - 0.62 else PI - 0.62
            lines.line("pitch-line", arcLine(center, 0.0, spotY, arcR, startA, endA, angleRad, 14))
        }
    }

    // ── 篮球场 / 网球排球场（`map-details.ts:242-304`）───────────────────

    private fun addBasketballCourt(
        origin: Pair<Double, Double>,
        cx: Double,
        cy: Double,
        w: Double,
        l: Double,
        angleRad: Double,
        pads: Collector,
        lines: Collector,
    ) {
        val hw = w / 2
        val hl = l / 2
        pads.polygon("court-pad", rectRing(origin, cx, cy, w, l, angleRad))
        // 外框 + 中线 + 中圈
        lines.line("court-line", rectRing(origin, cx, cy, w, l, angleRad))
        lines.line(
            "court-line",
            listOf(toGeo(origin, cx - hw, cy, angleRad), toGeo(origin, cx + hw, cy, angleRad)),
        )
        lines.line(
            "court-line",
            arcLine(origin, cx, cy, min(1.8, w * 0.13), 0.0, PI * 2, angleRad, 16),
        )

        // 两端三秒区 + 三分弧
        val keyW = w * 0.34
        val keyD = l * 0.21
        val threeR = min(w * 0.44, l * 0.24)
        for (dir in listOf(-1.0, 1.0)) {
            val endY = cy + dir * hl
            lines.line(
                "court-line",
                listOf(
                    toGeo(origin, cx - keyW / 2, endY, angleRad),
                    toGeo(origin, cx - keyW / 2, endY - dir * keyD, angleRad),
                    toGeo(origin, cx + keyW / 2, endY - dir * keyD, angleRad),
                    toGeo(origin, cx + keyW / 2, endY, angleRad),
                ),
            )
            val startA = if (dir == 1.0) PI + 0.18 else 0.18
            val endA = if (dir == 1.0) PI * 2 - 0.18 else PI - 0.18
            lines.line(
                "court-line",
                arcLine(origin, cx, endY - dir * (l * 0.055), threeR, startA, endA, angleRad, 14),
            )
        }
    }

    private fun addVolleyOrTennisCourt(
        origin: Pair<Double, Double>,
        cx: Double,
        cy: Double,
        w: Double,
        l: Double,
        angleRad: Double,
        pads: Collector,
        lines: Collector,
    ) {
        val hw = w / 2
        val hl = l / 2
        pads.polygon("court-pad", rectRing(origin, cx, cy, w, l, angleRad))
        lines.line("court-line", rectRing(origin, cx, cy, w, l, angleRad))
        // 中网线 + 两侧发球/进攻线
        lines.line(
            "court-line",
            listOf(toGeo(origin, cx - hw, cy, angleRad), toGeo(origin, cx + hw, cy, angleRad)),
        )
        lines.line(
            "court-line",
            listOf(
                toGeo(origin, cx - hw, cy - hl * 0.36, angleRad),
                toGeo(origin, cx + hw, cy - hl * 0.36, angleRad),
            ),
        )
        lines.line(
            "court-line",
            listOf(
                toGeo(origin, cx - hw, cy + hl * 0.36, angleRad),
                toGeo(origin, cx + hw, cy + hl * 0.36, angleRad),
            ),
        )
    }

    /** 按可用面积铺一组球场：优先沿更紧凑的方向排布，最多 4 列 × 3 行（`:306-345`）。 */
    private fun populateCourtCluster(
        center: Pair<Double, Double>,
        widthM: Double,
        lengthM: Double,
        angleRad: Double,
        pads: Collector,
        lines: Collector,
        tennis: Boolean,
    ) {
        val cw = if (tennis) 10.2 else 14.5
        val cl = if (tennis) 21.0 else 27.0
        val gap = 3.2
        val usableW = max(cw, widthM - 4)
        val usableL = max(cl, lengthM - 4)

        val colsA = max(1, min(4, floor((usableW + gap) / (cw + gap)).toInt()))
        val rowsA = max(1, min(3, floor((usableL + gap) / (cl + gap)).toInt()))
        val colsB = max(1, min(4, floor((usableL + gap) / (cw + gap)).toInt()))
        val rowsB = max(1, min(3, floor((usableW + gap) / (cl + gap)).toInt()))

        val rotated = colsB * rowsB > colsA * rowsA
        val cols = if (rotated) colsB else colsA
        val rows = if (rotated) rowsB else rowsA
        val effAngle = if (rotated) angleRad + PI / 2 else angleRad
        val totalW = cols * cw + (cols - 1) * gap
        val totalL = rows * cl + (rows - 1) * gap

        for (r in 0 until rows) {
            for (c in 0 until cols) {
                val cx = -totalW / 2 + cw / 2 + c * (cw + gap)
                val cy = -totalL / 2 + cl / 2 + r * (cl + gap)
                if (tennis) {
                    addVolleyOrTennisCourt(center, cx, cy, cw, cl, effAngle, pads, lines)
                } else {
                    addBasketballCourt(center, cx, cy, cw, cl, effAngle, pads, lines)
                }
            }
        }
    }

    // ── 真 3D 悬空结构（`map-details.ts:347-466`）────────────────────────

    /**
     * 西苑 3D 人行天桥：主桥沿 OSM `w-1033172216` 实测轴线，
     * 南北四条阶梯 `w-1033172217~2220` 各分 4 级逐阶下降到人行道。
     */
    private fun buildXiyuanOverpass(geo: CampusRawGeo): List<String> {
        val byId = HashMap<String, List<Pair<Double, Double>>>()
        for (road in geo.roads) {
            if (!road.id.startsWith("w-10331722")) continue
            byId[road.id] = road.points
        }
        val out = Collector()

        val deckLine = byId["w-1033172216"]
            ?: listOf(112.366441 to 34.664824, 112.366218 to 34.664295)
        if (deckLine.size < 2) return emptyList()
        val a = deckLine.first()
        val b = deckLine.last()
        val center = r6((a.first + b.first) / 2) to r6((a.second + b.second) / 2)
        val dx = (b.first - a.first) * degLonM(center.second)
        val dy = (b.second - a.second) * DEG_LAT_M
        val span = hypot(dx, dy)
        val angleRad = atan2(dy, dx) - PI / 2

        val deckW = 4.2
        fun pushPart(
            cx: Double,
            cy: Double,
            w: Double,
            h: Double,
            ang: Double,
            kind: String,
            base: Double,
            height: Double,
        ) {
            out.elevated(kind, base, height, rectRing(center, cx, cy, w, h, ang))
        }

        // 主桥悬空桥面、两侧护栏与 3 组桥墩
        pushPart(0.0, 0.0, deckW, span, angleRad, "overpass-deck", 4.6, 5.5)
        pushPart(-(deckW / 2 - 0.18), 0.0, 0.36, span, angleRad, "overpass-rail", 5.5, 6.7)
        pushPart(deckW / 2 - 0.18, 0.0, 0.36, span, angleRad, "overpass-rail", 5.5, 6.7)
        for (py in listOf(-span * 0.44, 0.0, span * 0.44)) {
            pushPart(0.0, py, 1.4, 1.4, angleRad, "overpass-pier", 0.0, 4.7)
        }

        // 南北 4 条实测阶梯匝道（每条分 4 级）
        for (stairId in listOf(
            "w-1033172217", "w-1033172218", "w-1033172219", "w-1033172220",
        )) {
            val line = byId[stairId] ?: continue
            if (line.size < 2) continue
            val s0 = line.first()
            val s1 = line.last()
            val sMid = r6((s0.first + s1.first) / 2) to r6((s0.second + s1.second) / 2)
            val sdx = (s1.first - s0.first) * degLonM(sMid.second)
            val sdy = (s1.second - s0.second) * DEG_LAT_M
            val sLen = hypot(sdx, sdy)
            if (sLen < 2) continue
            val sAng = atan2(sdy, sdx) - PI / 2
            val steps = 4
            val segLen = sLen / steps
            for (i in 0 until steps) {
                val cy = -sLen / 2 + segLen * (i + 0.5)
                val topH = 4.6 - i * (4.6 / steps)
                val baseH = max(0.0, topH - 1.25)
                out.elevated(
                    "overpass-stair", baseH, topH,
                    rectRing(sMid, 0.0, cy, 2.4, segLen + 0.15, sAng),
                )
            }
        }
        return out.features
    }

    /**
     * 开元：`roads.properties.bridge=true` 的线段自动生成湖上桥梁（桥面 + 两侧护栏），
     * 以及公教连廊的真 3D 悬空廊道。
     */
    private fun buildKaiyuanElevated(geo: CampusRawGeo): List<String> {
        val out = Collector()
        for (road in geo.roads) {
            if (!road.bridge) continue
            val coords = road.points
            if (coords.size < 2) continue
            val a = coords.first()
            val b = coords.last()
            val mid = r6((a.first + b.first) / 2) to r6((a.second + b.second) / 2)
            val dx = (b.first - a.first) * degLonM(mid.second)
            val dy = (b.second - a.second) * DEG_LAT_M
            val len = hypot(dx, dy)
            if (len < 6) continue
            val angleRad = atan2(dy, dx) - PI / 2
            val deckW = if (road.kind == "path") 4.2 else 9.2
            out.elevated(
                "bridge-deck", 1.2, 2.2,
                rectRing(mid, 0.0, 0.0, deckW, len + 2, angleRad),
            )
            for (side in listOf(-1.0, 1.0)) {
                out.elevated(
                    "bridge-rail", 2.2, 3.1,
                    rectRing(mid, side * (deckW / 2 - 0.2), 0.0, 0.4, len + 2, angleRad),
                )
            }
        }
        geo.corridor?.let { ring ->
            if (ring.size >= 3) out.elevated("corridor", 4.2, 8.6, ring)
        }
        return out.features
    }

    // ── 离线路名（`map-details.ts:468-489`）──────────────────────────────

    private val ROAD_LABELS: Map<String, List<RoadLabelAnchor>> = mapOf(
        CampusLayers.CAMPUS_KAIYUAN to listOf(
            RoadLabelAnchor("rl-ky-kaiyuan", "开元大道", 112.4152 to 34.6114, major = true),
            RoadLabelAnchor("rl-ky-mudan", "牡丹大道", 112.4235 to 34.6089, major = true),
            RoadLabelAnchor("rl-ky-zhoushan", "周山大道", 112.4063 to 34.6022, major = true),
            RoadLabelAnchor("rl-ky-guanlin", "关林路", 112.4162 to 34.5958, major = true),
            RoadLabelAnchor("rl-ky-boxue", "博学路", 112.4153 to 34.6077),
            RoadLabelAnchor("rl-ky-mingde", "明德路", 112.4198 to 34.6042),
            RoadLabelAnchor("rl-ky-rixin", "日新路", 112.4139 to 34.5984),
            RoadLabelAnchor("rl-ky-ziqiang", "自强路", 112.4083 to 34.6041),
        ),
        CampusLayers.CAMPUS_XIYUAN to listOf(
            RoadLabelAnchor("rl-xy-xiyuan", "西苑路", 112.3676 to 34.66435, major = true),
            RoadLabelAnchor("rl-xy-lianmeng", "联盟路", 112.3672 to 34.65945, major = true),
            RoadLabelAnchor("rl-xy-zhengzhou", "郑州路", 112.36475 to 34.6656, major = true),
            RoadLabelAnchor("rl-xy-zhengqing", "郑青路", 112.3669 to 34.66745),
            RoadLabelAnchor("rl-xy-qingdian", "青滇路", 112.36845 to 34.6658),
            RoadLabelAnchor("rl-xy-qiushi", "求是路", 112.36655 to 34.66235),
            RoadLabelAnchor("rl-xy-zhishan", "至善路", 112.36835 to 34.6623),
            RoadLabelAnchor("rl-xy-yulan", "玉兰路", 112.3681 to 34.66325),
        ),
    )

    fun roadLabels(campusId: String): List<RoadLabelAnchor> =
        ROAD_LABELS[CampusLayers.normalize(campusId)].orEmpty()

    // ── 入口 ────────────────────────────────────────────────────────────

    /**
     * 为指定校区生成程序化细节层（`getCampusMapDetails`）。
     *
     * @param campusId `kaiyuan` / `xiyuan`
     * @param geo 从该校区的 `*-campus.json` 解析出的原始几何
     */
    fun build(campusId: String, geo: CampusRawGeo): CampusMapDetails {
        val id = CampusLayers.normalize(campusId)
        val pads = Collector()
        val lines = Collector()

        for (feature in geo.greens) {
            val kind = feature.kind
            if (kind != "pitch" && kind != "stadium") continue
            val box = fitOrientedBox(feature.ring) ?: continue

            if (kind == "pitch" && box.lengthM >= 80 && box.widthM >= 50) {
                // 标准足球场 + 环形跑道（西苑南院操场补全外圈跑道底面）
                val needsTrackPad = id == CampusLayers.CAMPUS_XIYUAN && feature.id == "w-370032529"
                addSoccerAndTrack(
                    box.center, box.widthM, box.lengthM, box.angleRad,
                    pads, lines, needsTrackPad,
                )
            } else if (box.lengthM >= 22 && box.widthM >= 14) {
                val tennis = feature.id == "w-1572173721" || feature.id == "w-367038570"
                populateCourtCluster(
                    box.center, box.widthM, box.lengthM, box.angleRad,
                    pads, lines, tennis,
                )
            }
        }

        val elevated = if (id == CampusLayers.CAMPUS_XIYUAN) {
            buildXiyuanOverpass(geo)
        } else {
            buildKaiyuanElevated(geo)
        }

        val elevatedJson =
            "{\"type\":\"FeatureCollection\",\"features\":[${elevated.joinToString(",")}]}"

        return CampusMapDetails(
            sportsPadsJson = pads.toJson(),
            sportsLinesJson = lines.toJson(),
            elevatedJson = elevatedJson,
            roadLabels = roadLabels(id),
        )
    }
}
