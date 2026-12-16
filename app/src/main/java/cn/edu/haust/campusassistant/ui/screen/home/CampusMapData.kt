package cn.edu.haust.campusassistant.ui.screen.home

import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min

/**
 * 开元校区离线地图数据 —— 从 `kaiyuan-campus.json` 解析出的绘制模型。
 *
 * ## 数据来源（几何未改动一字）
 * `harmony/ref-kexiaomiao/apps/web/src/data/kaiyuan-campus.json`（273 KB）
 * → 精简为 `android/app/src/main/assets/kaiyuan-campus.json`（205 KB，
 *   去掉 roofs/podiums 的冗余属性，保留 campus/water/green/roads/surfaces/buildings）
 *
 * ## 为什么是离线数据
 * kexiaomiao 的 `KaiyuanMap.tsx:52` 用 `buildOfflineStyle(dark)` 构造 MapLibre 样式，
 * **完全不请求在线瓦片**——整个校园是本地 GeoJSON。所以 Android 端也不需要
 * 高德/百度/MapLibre 的在线服务，更不需要 API Key。
 *
 * ## 为什么解析要分层（[CampusSource]）
 * Android 的 `org.json` 是**平台类**：在 JVM 单测里所有方法都抛
 * `"Method ... not mocked"`。如果解析逻辑直接吃 `JSONObject`，就只能
 * 在设备上测，或者用 `returnDefaultValues` 造一堆 null 的假通过。
 *
 * 所以这里把「读 JSON」与「建模型」拆开：
 *   · [CampusSource] —— 极薄的 JSON 读取层，只有这一个类碰 `org.json`
 *   · [parse] —— 纯 Kotlin 建模型 + 校验，可以在 JVM 上完整单测
 *
 * 这也让将来换成 kotlinx.serialization 时只需替换 `JsonCampusSource` 一个文件。
 */
object CampusMapData {

    /** 校园整体。 */
    data class Campus(
        val name: String,
        val center: Pair<Double, Double>,
        val bounds: Pair<Pair<Double, Double>, Pair<Double, Double>>,
        val buildings: List<Building>,
        val roads: List<Road>,
        val greens: List<Polygon>,
        val waters: List<Polygon>,
        val surfaces: List<Polygon>,
    )

    /**
     * 一栋建筑。字段与 GeoJSON `properties` 一一对应。
     *
     * @property context GeoJSON 的 `context: true` 标记（公教连廊、无名裙房等**背景建筑**）。
     *   参考站 `Home.tsx:77` 的 `NAMED_BUILDINGS = KAIYUAN_BUILDINGS.filter(b => b.name && !b.context)`
     *   与 `:387` 的点击过滤都依赖它 —— 连廊不是可选中地点，也不能进标签与搜索。
     */
    data class Building(
        val id: String,
        val name: String,
        val category: String,
        val height: Float,
        val center: Pair<Double, Double>,
        val polygon: List<Pair<Double, Double>>,
        val context: Boolean = false,
        /** MAP-08：建筑自带说明（GeoJSON `properties.desc`，`campus-map.ts:28`）。 */
        val desc: String = "",
        /** MAP-08：建筑自带徽标（GeoJSON `properties.badge`）。 */
        val badge: String? = null,
    )

    /** 一条道路。`kind` 取 path / campus / major，对应不同线宽与颜色。 */
    data class Road(val kind: String, val line: List<Pair<Double, Double>>)

    /** 任意多边形（绿地 / 水面 / 场地）。 */
    data class Polygon(val points: List<Pair<Double, Double>>, val kind: String)

    /**
     * JSON 读取层 —— 只有实现类碰 `org.json`。
     * 生产用 [AndroidCampusSource]，单测用假实现。
     */
    interface CampusSource {
        val name: String
        val center: Pair<Double, Double>
        /** [southWest] 与 [northEast] 各为 (lon, lat) */
        val southWest: Pair<Double, Double>
        val northEast: Pair<Double, Double>
        val buildings: List<Building>
        val roads: List<Road>
        val greens: List<Polygon>
        val waters: List<Polygon>
        val surfaces: List<Polygon>
    }

    /**
     * 纯函数：把已读好的 [CampusSource] 组装成 [Campus]，并做一致性校验。
     *
     * 校验项（都是「错了图上会静默画歪」的那类）：
     *   · bounds 必须 southwest < northeast
     *   · 建筑必须有 ≥3 个顶点（否则不是多边形）
     */
    fun parse(source: CampusSource): Campus {
        require(source.southWest.first < source.northEast.first) {
            "bounds 经度顺序颠倒：${source.southWest} → ${source.northEast}"
        }
        require(source.southWest.second < source.northEast.second) {
            "bounds 纬度顺序颠倒：${source.southWest} → ${source.northEast}"
        }
        source.buildings.forEach { b ->
            require(b.polygon.size >= 3) {
                "建筑「${b.name}」只有 ${b.polygon.size} 个顶点，无法构成多边形"
            }
        }
        return Campus(
            name = source.name,
            center = source.center,
            bounds = source.southWest to source.northEast,
            buildings = source.buildings,
            roads = source.roads,
            greens = source.greens,
            waters = source.waters,
            surfaces = source.surfaces,
        )
    }

    // ── 投影 ──────────────────────────────────────────────────────────────

    /**
     * 经纬度 → 归一化平面坐标（0..1）。
     *
     * 用**等距圆柱 + 纬度余弦**：校园 2.3km × 2.1km，Web Mercator 与它的
     * 视觉差异 < 0.1%，没必要引入墨卡托公式。
     *
     * @return x/y 都在 0..1，y 轴向下（屏幕坐标）
     */
    fun project(
        lon: Double,
        lat: Double,
        bounds: Pair<Pair<Double, Double>, Pair<Double, Double>>,
    ): Pair<Float, Float> {
        val (sw, ne) = bounds
        val minLon = sw.first
        val maxLon = ne.first
        val minLat = sw.second
        val maxLat = ne.second
        val latMid = (minLat + maxLat) / 2.0
        // 经度按纬度余弦压缩，保证地块不被拉扁
        val cosLat = cos(Math.toRadians(latMid))
        val spanX = (maxLon - minLon) * cosLat
        val spanY = (maxLat - minLat)
        val x = ((lon - minLon) * cosLat / spanX).toFloat()
        // 屏幕 y 向下，所以纬度越大 y 越小
        val y = ((maxLat - lat) / spanY).toFloat()
        return x to y
    }

    /** 把一批经纬度投影成屏幕坐标。 */
    fun projectAll(
        points: List<Pair<Double, Double>>,
        bounds: Pair<Pair<Double, Double>, Pair<Double, Double>>,
        width: Float,
        height: Float,
    ): List<Pair<Float, Float>> = points.map { (lon, lat) ->
        val (x, y) = project(lon, lat, bounds)
        x * width to y * height
    }

    /** 计算一组点集的包围盒（屏幕坐标）：(minX, minY, maxX, maxY)。 */
    fun screenBounds(points: List<Pair<Float, Float>>): FloatArray {
        var minX = Float.MAX_VALUE
        var minY = Float.MAX_VALUE
        var maxX = -Float.MAX_VALUE
        var maxY = -Float.MAX_VALUE
        points.forEach { (x, y) ->
            minX = min(minX, x); maxX = max(maxX, x)
            minY = min(minY, y); maxY = max(maxY, y)
        }
        return floatArrayOf(minX, minY, maxX, maxY)
    }

    /** 点是否在多边形内（射线法）。用于点击选中建筑。 */
    fun contains(polygon: List<Pair<Float, Float>>, x: Float, y: Float): Boolean {
        if (polygon.size < 3) return false
        var inside = false
        var j = polygon.lastIndex
        for (i in polygon.indices) {
            val (xi, yi) = polygon[i]
            val (xj, yj) = polygon[j]
            val intersects = (yi > y) != (yj > y) &&
                x < (xj - xi) * (y - yi) / (yj - yi + 1e-9f) + xi
            if (intersects) inside = !inside
            j = i
        }
        return inside
    }

    /** 点到线段的距离平方 —— 用于道路命中测试的容差判断。 */
    fun distanceSqToSegment(
        px: Float, py: Float,
        ax: Float, ay: Float,
        bx: Float, by: Float,
    ): Float {
        val dx = bx - ax
        val dy = by - ay
        val lenSq = dx * dx + dy * dy
        if (lenSq < 1e-9f) {
            val ddx = px - ax
            val ddy = py - ay
            return ddx * ddx + ddy * ddy
        }
        var t = ((px - ax) * dx + (py - ay) * dy) / lenSq
        t = t.coerceIn(0f, 1f)
        val cx = ax + t * dx
        val cy = ay + t * dy
        val ex = px - cx
        val ey = py - cy
        return ex * ex + ey * ey
    }

    /**
     * 建筑分类 → 中文标签。对应 `campus-map.ts:33-47` 的 `BUILDING_CATEGORY_LABEL`。
     *
     * 比旧版多出 `express` / `gate` / `admin` 三类：地图搜索要能用「快递」「校门」
     * 这类分类词命中 POI（参考站 `Home.tsx:314` 就是这样搜的）。
     */
    fun categoryLabel(category: String): String = when (category) {
        "teaching" -> "教学楼"
        "lab" -> "实验 / 中心"
        "library" -> "图书馆"
        "dining" -> "食堂餐厅"
        "sports" -> "体育场馆"
        "bath" -> "澡堂 / 浴池"
        "dorm" -> "学生公寓"
        "charger" -> "充电桩"
        "express" -> "快递站点"
        "gate" -> "校门出入口"
        "admin" -> "会议 / 行政"
        "other" -> "其他设施"
        else -> "校园"
    }

    /** 是否为「关键地标」——kexiaomiao 的 `KEY_LANDMARK_ORDER` 名单。 */
    val KEY_LANDMARKS: Set<String> = setOf(
        "图书馆", "公教1教学楼", "公教3教学楼", "公教5教学楼", "博园",
        "工科2号楼", "工科1号楼", "工科6号楼", "体育馆", "开元会议中心",
        "文科1号楼", "致远楼", "农医教学楼", "工程试验中心",
        "菁园餐厅", "嘉园餐厅", "乾元餐厅", "校医院",
    )

    /** 两个屏幕点的距离。 */
    fun distance(a: Pair<Float, Float>, b: Pair<Float, Float>): Float {
        val dx = a.first - b.first
        val dy = a.second - b.second
        return kotlin.math.sqrt(dx * dx + dy * dy)
    }
}
