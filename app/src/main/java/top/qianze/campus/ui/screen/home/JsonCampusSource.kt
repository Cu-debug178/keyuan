package top.qianze.campus.ui.screen.home

import android.content.Context
import org.json.JSONObject

/**
 * [CampusMapData.CampusSource] 的 Android 实现 —— **全项目唯一碰 `org.json` 的地方**。
 *
 * ## 为什么要单独一层
 * `org.json` 是 Android 平台类，在 JVM 单测里是空壳（所有方法抛 `"not mocked"`）。
 * 把 JSON 读取隔离到这一个类后，[CampusMapData.parse] 变成纯函数，
 * 可以在 JVM 上完整单测（见 `CampusMapDataTest`）。
 *
 * ## 加载失败的行为
 * [load] 返回 null 而不是抛异常 —— 地图加载失败不应该让首页崩溃。
 * 调用方（`HomeScreen`）据此显示「地图暂不可用」而不是白屏。
 *
 * ## 性能
 * 205 KB + 1000+ 几何点，解析约 30–60ms。调用方必须放到 `Dispatchers.IO`，
 * 在主线程解析会掉帧。
 */
class JsonCampusSource private constructor(private val root: JSONObject) : CampusMapData.CampusSource {

    override val name: String = root.optString("name", "开元校区")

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

    private fun readLine(coords: org.json.JSONArray, into: MutableList<Pair<Double, Double>>) {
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
    private fun readRing(ring: org.json.JSONArray, kind: String): CampusMapData.Polygon? {
        if (ring.length() < 3) return null
        val points = ArrayList<Pair<Double, Double>>(ring.length())
        for (j in 0 until ring.length()) {
            val pt = ring.getJSONArray(j)
            points.add(pt.getDouble(0) to pt.getDouble(1))
        }
        return CampusMapData.Polygon(points, kind)
    }

    companion object {
        /**
         * 从 assets 加载并解析。失败返回 null（不抛），由调用方显示错误态。
         *
         * **必须在 IO 线程调用。**
         */
        fun load(context: Context): CampusMapData.Campus? = try {
            val text = context.assets.open("kaiyuan-campus.json")
                .bufferedReader()
                .use { it.readText() }
            CampusMapData.parse(fromJson(JSONObject(text)))
        } catch (e: Throwable) {
            // 不要让异常静默消失：地图空了但没人知道为什么。
            // 用 Android Log 记录，便于 adb logcat 排查；同时返回 null 让 UI 显示错误态。
            android.util.Log.e("CampusMap", "加载 kaiyuan-campus.json 失败", e)
            null
        }

        /** 供单测/工具使用：从已有 JSONObject 构造。 */
        fun fromJson(root: JSONObject): CampusMapData.CampusSource = JsonCampusSource(root)
    }
}
