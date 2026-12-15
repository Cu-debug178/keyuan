package cn.edu.haust.campusassistant.ui.screen.home

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

/**
 * [CampusMapData.CampusSource] 的 Android 实现 —— **全项目唯一碰 `org.json` 的地方**。
 *
 * ## 为什么要单独一层
 * `org.json` 是 Android 平台类，在 JVM 单测里是空壳（所有方法抛 `"not mocked"`）。
 * 把 JSON 读取隔离到这一个类后，[CampusMapData.parse] 变成纯函数，
 * 可以在 JVM 上完整单测（见 `CampusMapDataTest`）。
 *
 * ## 三种出口，同一份 asset
 * | 出口 | 用途 | 载体 |
 * |---|---|---|
 * | [CampusMapData.Campus] | 2D Canvas 降级渲染 | 强类型最小子集 |
 * | [rawLayers] | MapLibre style 的 GeoJSON source | 原始图层文本 |
 * | [rawGeo] | 程序化细节层（跑道线 / 天桥 / 路名） | 只读几何 |
 *
 * ## 双校区（v0.3.4）
 * `kaiyuan-campus.json` 与 `xiyuan-campus.json` 结构完全一致（`campusId` 字段区分），
 * 所以按 [CampusLayers.assetName] 选文件，解析逻辑不分叉。
 *
 * ## 加载失败的行为
 * [load] / [loadLayers] 返回 null 而不是抛异常 —— 地图加载失败不应该让首页崩溃。
 * 调用方据此显示「地图暂不可用」而不是白屏。
 *
 * ## 性能
 * 开元 274 KB / 西苑 176 KB，解析约 30–60ms。调用方必须放到 `Dispatchers.IO`。
 */
class JsonCampusSource private constructor(private val root: JSONObject) : CampusMapData.CampusSource {

    override val name: String = root.optString("name", "河南科技大学开元校区")

    val campusId: String =
        CampusLayers.normalize(root.optString("campusId", CampusLayers.CAMPUS_KAIYUAN))

    override val center: Pair<Double, Double> = root.getJSONArray("center").let {
        it.getDouble(0) to it.getDouble(1)
    }

    override val southWest: Pair<Double, Double> = root.getJSONArray("bounds")
        .getJSONArray(0).let { it.getDouble(0) to it.getDouble(1) }

    override val northEast: Pair<Double, Double> = root.getJSONArray("bounds")
        .getJSONArray(1).let { it.getDouble(0) to it.getDouble(1) }

    override val buildings: List<CampusMapData.Building> by lazy { readBuildings() }
    override val roads: List<CampusMapData.Road> by lazy { readRoads() }
    override val greens: List<CampusMapData.Polygon> by lazy { readPolygons("green") }
    override val waters: List<CampusMapData.Polygon> by lazy { readPolygons("water") }
    override val surfaces: List<CampusMapData.Polygon> by lazy { readPolygons("surfaces") }

    private fun readBuildings(): List<CampusMapData.Building> {
        val features = root.getJSONObject("buildings").getJSONArray("features")
        val out = ArrayList<CampusMapData.Building>(features.length())
        for (i in 0 until features.length()) {
            val f = features.getJSONObject(i)
            val props = f.getJSONObject("properties")
            val geom = f.getJSONObject("geometry")
            val ring = geom.getJSONArray("coordinates").getJSONArray(0)
            val polygon = ArrayList<Pair<Double, Double>>(ring.length())
            for (j in 0 until ring.length()) {
                val pt = ring.getJSONArray(j)
                polygon.add(pt.getDouble(0) to pt.getDouble(1))
            }
            if (polygon.isEmpty()) continue
            val c = props.optJSONArray("center")
            out.add(
                CampusMapData.Building(
                    id = props.optString("id"),
                    name = props.optString("name"),
                    category = props.optString("category", "other"),
                    height = props.optDouble("height", 10.0).toFloat(),
                    center = if (c != null) c.getDouble(0) to c.getDouble(1) else polygon.first(),
                    polygon = polygon,
                    context = props.optBoolean("context", false),
                    desc = props.optString("desc", ""),
                    badge = props.optString("badge", "").ifBlank { null },
                )
            )
        }
        return out
    }

    private fun readRoads(): List<CampusMapData.Road> {
        val features = root.getJSONObject("roads").getJSONArray("features")
        val out = ArrayList<CampusMapData.Road>(features.length())
        for (i in 0 until features.length()) {
            val f = features.getJSONObject(i)
            val props = f.getJSONObject("properties")
            val geom = f.getJSONObject("geometry")
            val line = ArrayList<Pair<Double, Double>>()
            when (geom.getString("type")) {
                "LineString" -> readLine(geom.getJSONArray("coordinates"), line)
                "MultiLineString" -> {
                    val parts = geom.getJSONArray("coordinates")
                    for (p in 0 until parts.length()) {
                        readLine(parts.getJSONArray(p), line)
                    }
                }
            }
            if (line.isNotEmpty()) {
                out.add(CampusMapData.Road(props.optString("kind", "path"), line))
            }
        }
        return out
    }

    private fun readLine(coords: JSONArray, into: MutableList<Pair<Double, Double>>) {
        for (j in 0 until coords.length()) {
            val pt = coords.getJSONArray(j)
            into.add(pt.getDouble(0) to pt.getDouble(1))
        }
    }

    /**
     * 读多边形图层。**必须同时支持 Polygon 和 MultiPolygon**。
     *
     * 教训：`surfaces` 图层混着两种类型（实测 12 个要素里两者都有）。
     * 之前只写了 `Polygon` 分支，把 MultiPolygon 的四层嵌套当成两层读，
     * 于是 `getDouble(0)` 拿到的是 JSONArray，抛
     * 「Value [[[112.4,…]]] at 0 of type JSONArray cannot be converted to double」。
     *
     * 只取每个多边形的**外环**（第一个 ring）；校园图上不需要孔洞。
     */
    private fun readPolygons(key: String): List<CampusMapData.Polygon> {
        val collection = root.optJSONObject(key) ?: return emptyList()
        val features = collection.getJSONArray("features")
        val out = ArrayList<CampusMapData.Polygon>(features.length())
        for (i in 0 until features.length()) {
            val geom = features.getJSONObject(i).getJSONObject("geometry")
            when (geom.getString("type")) {
                "Polygon" -> {
                    // coordinates = [ ring, hole, ... ] → 取 ring
                    val ring = geom.getJSONArray("coordinates").getJSONArray(0)
                    readRing(ring, key)?.let(out::add)
                }
                "MultiPolygon" -> {
                    // coordinates = [ polygon, ... ]，每个 polygon = [ ring, hole, ... ]
                    val polygons = geom.getJSONArray("coordinates")
                    for (p in 0 until polygons.length()) {
                        val ring = polygons.getJSONArray(p).getJSONArray(0)
                        readRing(ring, key)?.let(out::add)
                    }
                }
            }
        }
        return out
    }

    /** 把一圈坐标读成 Polygon；点不足 3 个时返回 null（构不成多边形）。 */
    private fun readRing(ring: JSONArray, kind: String): CampusMapData.Polygon? {
        if (ring.length() < 3) return null
        val points = ArrayList<Pair<Double, Double>>(ring.length())
        for (j in 0 until ring.length()) {
            val pt = ring.getJSONArray(j)
            points.add(pt.getDouble(0) to pt.getDouble(1))
        }
        return CampusMapData.Polygon(points, kind)
    }

    /**
     * 取原始 GeoJSON 图层字符串，供 MapLibre 的 style 直接使用。
     *
     * 为什么不让 MapLibre 复用 [CampusMapData] 的强类型：
     * style 里的 `filter` / `fill-extrusion-height` 表达式要读 **全部原始属性**
     * （`kind`、`category`、`height`、`base`、`id`、`context`），强类型模型只保留了
     * 渲染 2D Canvas 所需的最小子集。直接把原始 GeoJSON 交给 MapLibre，
     * 是让 `buildOfflineStyle` 的全部图层能一字不差搬过来的前提。
     *
     * @return 键为 `campus`/`green`/`water`/`surfaces`/`roads`/`buildings`/`roofs`/`podiums`，
     *   值为该图层的 GeoJSON 字符串；缺失的图层不会出现在 map 里。
     */
    fun rawLayers(): Map<String, String> {
        val keys = listOf(
            "campus", "green", "water", "surfaces", "roads", "buildings", "roofs", "podiums",
        )
        val out = LinkedHashMap<String, String>()
        for (k in keys) {
            val layer = root.optJSONObject(k) ?: continue
            out[k] = layer.toString()
        }
        return out
    }

    /**
     * 程序化细节层的输入几何（跑道 / 球场轮廓、桥梁道路、公教连廊）。
     *
     * 只取外环 + `kind`/`bridge`/`id` 三个属性 —— 与 `map-details.ts` 的读取范围一致。
     */
    fun rawGeo(): CampusRawGeo {
        val roads = ArrayList<RawLine>()
        root.optJSONObject("roads")?.optJSONArray("features")?.let { features ->
            for (i in 0 until features.length()) {
                val f = features.getJSONObject(i)
                val props = f.getJSONObject("properties")
                val geom = f.getJSONObject("geometry")
                if (geom.getString("type") != "LineString") continue
                val pts = ArrayList<Pair<Double, Double>>()
                readLine(geom.getJSONArray("coordinates"), pts)
                if (pts.size < 2) continue
                roads.add(
                    RawLine(
                        id = props.optString("id", ""),
                        kind = props.optString("kind", "path"),
                        bridge = props.optBoolean("bridge", false),
                        points = pts,
                    )
                )
            }
        }

        val greens = ArrayList<RawPolygonFeature>()
        root.optJSONObject("green")?.optJSONArray("features")?.let { features ->
            for (i in 0 until features.length()) {
                val f = features.getJSONObject(i)
                val props = f.getJSONObject("properties")
                val geom = f.getJSONObject("geometry")
                val kind = props.optString("kind", "")
                if (kind != "pitch" && kind != "stadium") continue
                if (geom.getString("type") != "Polygon") continue
                val ring = ArrayList<Pair<Double, Double>>()
                readLine(geom.getJSONArray("coordinates").getJSONArray(0), ring)
                if (ring.size < 4) continue
                greens.add(
                    RawPolygonFeature(
                        id = props.optString("id", ""),
                        kind = kind,
                        ring = ring,
                    )
                )
            }
        }

        var corridor: List<Pair<Double, Double>>? = null
        root.optJSONObject("buildings")?.optJSONArray("features")?.let { features ->
            for (i in 0 until features.length()) {
                val f = features.getJSONObject(i)
                val props = f.getJSONObject("properties")
                if (props.optString("id") != "gongjiao-corridor") continue
                val geom = f.getJSONObject("geometry")
                if (geom.getString("type") != "Polygon") continue
                val ring = ArrayList<Pair<Double, Double>>()
                readLine(geom.getJSONArray("coordinates").getJSONArray(0), ring)
                corridor = ring
                break
            }
        }

        return CampusRawGeo(roads = roads, greens = greens, corridor = corridor)
    }

    /** 校园边界 `[[swLng, swLat], [neLng, neLat]]`，供相机 fit 用。 */
    fun bounds(): Pair<Pair<Double, Double>, Pair<Double, Double>> = southWest to northEast

    /** 转成 [CampusLayers]：原始文本 + 元信息，供 style 构建与相机使用。 */
    fun toLayers(): CampusLayers = CampusLayers(
        raw = rawLayers(),
        name = name,
        campusId = campusId,
        center = center,
        southWest = southWest,
        northEast = northEast,
    )

    companion object {
        /**
         * 从 assets 加载并解析成 2D 渲染模型。失败返回 null（不抛），由调用方显示错误态。
         *
         * **必须在 IO 线程调用。**
         */
        fun load(context: Context, campusId: String = CampusLayers.CAMPUS_KAIYUAN): CampusMapData.Campus? =
            try {
                loadSource(context, campusId)?.let { CampusMapData.parse(it) }
            } catch (e: Throwable) {
                android.util.Log.e("CampusMap", "加载 ${CampusLayers.assetName(campusId)} 失败", e)
                null
            }

        /**
         * 加载**未裁剪**的原始数据源（含 `roofs`/`podiums` 等 2D 渲染不需要的图层）。
         *
         * 3D 地图（MapLibre）需要原始 GeoJSON，2D Canvas 需要强类型 —— 两者共用同一份文件，
         * 但走不同的出口。失败返回 null（不抛）。
         */
        fun loadSource(context: Context, campusId: String = CampusLayers.CAMPUS_KAIYUAN): JsonCampusSource? = try {
            val text = context.assets.open(CampusLayers.assetName(campusId))
                .bufferedReader()
                .use { it.readText() }
            JsonCampusSource(JSONObject(text))
        } catch (e: Throwable) {
            android.util.Log.e("CampusMap", "读取 ${CampusLayers.assetName(campusId)} 失败", e)
            null
        }

        /**
         * 一次性拿到原始图层 + 元信息（style 构建路径）。
         *
         * @return null 表示 asset 缺失或解析失败，调用方应回退到 2D Canvas
         */
        fun loadLayers(context: Context, campusId: String = CampusLayers.CAMPUS_KAIYUAN): CampusLayers? =
            try {
                loadSource(context, campusId)?.toLayers()
            } catch (e: Throwable) {
                android.util.Log.e("CampusMap", "构建 ${CampusLayers.assetName(campusId)} 图层失败", e)
                null
            }

        /** 供单测/工具使用：从已有 JSONObject 构造。 */
        fun fromJson(root: JSONObject): CampusMapData.CampusSource = JsonCampusSource(root)
    }
}
