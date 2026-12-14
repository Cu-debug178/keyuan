package top.qianze.campus.ui.screen.home

/**
 * 3D 校园矢量地图的 MapLibre style —— 逐条翻译 `KaiyuanMap.tsx:52-206` 的 `buildOfflineStyle(dark)`。
 *
 * ## 为什么手写 JSON 而不是用 org.json
 * `org.json` 是 Android 平台类，在 JVM 单测里是空壳（所有方法抛 `"not mocked"`）。
 * 这个 style 有 20 个图层、大量 MapLibre 表达式，**必须能被单测守住**
 * （图层顺序错了 MapLibre 不会报错，只会静默渲染成别的东西）。
 * 所以这里用 StringBuilder 直接产 JSON 字符串 —— 纯 Kotlin，无 Android 依赖。
 *
 * ## 图层顺序（必须与参考站完全一致）
 * ```
 * bg → campus-ground → campus-outline → paved-areas → green-areas → sport-outline
 *    → water-areas → shoreline → roads-{path,campus,major}-{casing,} → bridge-decks
 *    → building-contact-shadow → building-selected-halo → building-selected-outline
 *    → buildings-3d → building-roofs
 * ```
 * 顺序错了会互相遮挡（比如接触阴影必须在建筑体之前，否则被盖住）。
 */
object CampusMapStyle {

    /** 2.5D / 3D / 2D 的相机参数，逐字取自 `KaiyuanMap.tsx:16-20` 的 `MAP_VIEW_CAMERA`。 */
    data class Camera(val pitch: Double, val bearing: Double)

    val CAMERA_25D = Camera(pitch = 26.0, bearing = 0.0)
    val CAMERA_3D = Camera(pitch = 50.0, bearing = -16.0)
    val CAMERA_2D = Camera(pitch = 0.0, bearing = 0.0)

    /**
     * 生成完整的 style JSON。
     *
     * @param dark 深色主题（影响 20+ 处配色，与参考站的 `dark` 参数一一对应）
     * @param layers 从 `kaiyuan-campus.json` 解析出的原始 GeoJSON 字符串，
     *   键为 `campus`/`green`/`water`/`surfaces`/`roads`/`buildings`/`roofs`
     */
    fun build(dark: Boolean, layers: Map<String, String>): String {
        val sb = StringBuilder(64 * 1024)

        // ── 调色板（`KaiyuanMap.tsx:52-86`）──────────────────────────────
        val contextFill = if (dark) "#242b3b" else "#e5e7ec"
        val dormFill = if (dark) "#2f374a" else "#efede8"
        val selectedWall = if (dark) "#7e76f7" else "#635be2"
        val selectedRoof = if (dark) "#a6a0ff" else "#8a83f5"

        sb.append("{\"version\":8,")

        // ── light（`KaiyuanMap.tsx:110`）────────────────────────────────
        // 3D 建筑的立体感来自这个太阳方位 + fill-extrusion-vertical-gradient。
        sb.append("\"light\":{")
        sb.append("\"anchor\":\"viewport\",")
        sb.append("\"color\":\"").append(if (dark) "#dce5ff" else "#fffaf0").append("\",")
        sb.append("\"intensity\":").append(if (dark) "0.42" else "0.5").append(',')
        sb.append("\"position\":[1.2,200,38]")
        sb.append("},")

        // ── sources（`KaiyuanMap.tsx:111-119`）──────────────────────────
        // `promoteId` 让 feature-state（选中高亮）能按 `id` 定位建筑/屋顶。
        sb.append("\"sources\":{")
        val sourceOrder = listOf(
            "campus" to null,
            "green" to null,
            "water" to null,
            "surfaces" to null,
            "roads" to null,
            "buildings" to "id",
            "roofs" to "id",
        )
        var firstSource = true
        for ((name, promoteId) in sourceOrder) {
            val geo = layers[name] ?: continue
            if (!firstSource) sb.append(',')
            firstSource = false
            sb.append('"').append(name).append("\":{\"type\":\"geojson\",")
            if (promoteId != null) sb.append("\"promoteId\":\"").append(promoteId).append("\",")
            sb.append("\"data\":").append(geo)
            sb.append('}')
        }
        sb.append("},")

        // ── layers ───────────────────────────────────────────────────────
        sb.append("\"layers\":[")
        val layersOut = ArrayList<Layer>(20)

        /**
         * 注册一个图层。
         *
         * @param json **完整对象体**（含最外层 `{}`），如 `{"source":"campus","paint":{...}}`。
         *   拼装时会剥掉最外层花括号，再并入 `{"id":…,"type":…,<属性>}`。
         *   这样每个图层的字面量与参考站的 `LayerSpecification` 视觉上一致，便于对照。
         */
        fun addLayer(id: String, type: String, json: String) {
            val inner = json.trim().removePrefix("{").removeSuffix("}")
            layersOut.add(Layer(id, type, inner))
        }

        // 1. bg
        addLayer(
            "bg", "background",
            "{\"paint\":{\"background-color\":\"${if (dark) "#10131b" else "#f2f4f8"}\"}}",
        )
        // 2. campus-ground
        addLayer(
            "campus-ground", "fill",
            "{\"source\":\"campus\",\"paint\":{\"fill-color\":\"${if (dark) "#181e2c" else "#edf1f5"}\"}}",
        )
        // 3. campus-outline
        addLayer(
            "campus-outline", "line",
            "{\"source\":\"campus\",\"paint\":{\"line-color\":\"${if (dark) "#384660" else "#c6d0df"}\",\"line-width\":1.3}}",
        )
        // 4. paved-areas（surface 里 kind != bridge 的部分）
        addLayer(
            "paved-areas", "fill",
            "{\"source\":\"surfaces\"," +
                "\"filter\":[\"!=\",[\"get\",\"kind\"],\"bridge\"]," +
                "\"paint\":{\"fill-color\":${matchKind(dark, "#252c3c", "#2b3144", "#e4e8ee", "#e9e6df")}," +
                "\"fill-outline-color\":\"${if (dark) "#353d52" else "#d8dde6"}\"}}",
        )
        // 5. green-areas
        addLayer(
            "green-areas", "fill",
            "{\"source\":\"green\",\"paint\":{\"fill-color\":${greenColor(dark)}}}",
        )
        // 6. sport-outline
        addLayer(
            "sport-outline", "line",
            "{\"source\":\"green\"," +
                "\"filter\":[\"in\",[\"get\",\"kind\"],[\"literal\",[\"track\",\"pitch\",\"stadium\"]]]," +
                "\"paint\":{\"line-color\":\"${if (dark) "#7c9689" else "#ffffff"}\"," +
                "\"line-opacity\":0.72,\"line-width\":0.9}}",
        )
        // 7. water-areas
        addLayer(
            "water-areas", "fill",
            "{\"source\":\"water\",\"paint\":{\"fill-color\":\"${if (dark) "#133052" else "#9bd1f7"}\"}}",
        )
        // 8. shoreline
        addLayer(
            "shoreline", "line",
            "{\"source\":\"water\",\"paint\":{\"line-color\":\"${if (dark) "#305780" else "#74b7e6"}\",\"line-width\":1.1}}",
        )
        // 9-14. 三级道路 × 双层描边（`KaiyuanMap.tsx:88-108`）
        // 每条道路先画 casing（描边，宽一点），再画内芯（白）。
        data class RoadSpec(val kind: String, val wide: Double, val near: Double, val color: String)
        val roads = listOf(
            RoadSpec("path", 1.0, 2.6, if (dark) "#2d3444" else "#f8f9fb"),
            RoadSpec("campus", 2.2, 7.0, if (dark) "#364054" else "#ffffff"),
            RoadSpec("major", 4.2, 13.0, if (dark) "#455269" else "#ffffff"),
        )
        for (r in roads) {
            for (casing in listOf(true, false)) {
                val edge = if (casing) 1.0 else 0.0
                val id = if (casing) "roads-${r.kind}-casing" else "roads-${r.kind}"
                val color = if (casing) (if (dark) "#1c2230" else "#d5dce6") else r.color
                addLayer(
                    id, "line",
                    "{\"source\":\"roads\"," +
                        "\"filter\":[\"==\",[\"get\",\"kind\"],\"${r.kind}\"]," +
                        "\"layout\":{\"line-join\":\"round\",\"line-cap\":\"round\"}," +
                        "\"paint\":{\"line-color\":\"$color\"," +
                        "\"line-width\":[\"interpolate\",[\"linear\"],[\"zoom\"]," +
                        "14,${fmt(r.wide + edge)},18,${fmt(r.near + edge * 2)}]}}",
                )
            }
        }
        // 15. bridge-decks
        addLayer(
            "bridge-decks", "fill",
            "{\"source\":\"surfaces\",\"filter\":[\"==\",[\"get\",\"kind\"],\"bridge\"]," +
                "\"paint\":{\"fill-color\":\"${if (dark) "#4f5d78" else "#ece4d5"}\"," +
                "\"fill-outline-color\":\"${if (dark) "#7e8da8" else "#b9ac96"}\"}}",
        )
        // 16. building-contact-shadow
        addLayer(
            "building-contact-shadow", "fill",
            "{\"source\":\"buildings\",\"paint\":{" +
                "\"fill-color\":\"${if (dark) "#080c14" else "#6b7285"}\"," +
                "\"fill-opacity\":${if (dark) "0.28" else "0.11"}," +
                "\"fill-translate\":[1.5,2]}}",
        )
        // 17. building-selected-halo
        addLayer(
            "building-selected-halo", "line",
            "{\"source\":\"buildings\",\"filter\":[\"==\",[\"get\",\"id\"],\"__none__\"]," +
                "\"layout\":{\"line-join\":\"round\",\"line-cap\":\"round\"}," +
                "\"paint\":{\"line-color\":\"${if (dark) "#9a92ff" else "#5548d9"}\"," +
                "\"line-width\":4.5,\"line-opacity\":0.35}}",
        )
        // 18. building-selected-outline
        addLayer(
            "building-selected-outline", "line",
            "{\"source\":\"buildings\",\"filter\":[\"==\",[\"get\",\"id\"],\"__none__\"]," +
                "\"layout\":{\"line-join\":\"round\",\"line-cap\":\"round\"}," +
                "\"paint\":{\"line-color\":\"${if (dark) "#d2ceff" else "#ffffff"}\"," +
                "\"line-width\":1.8,\"line-opacity\":0.95}}",
        )
        // 19. buildings-3d
        addLayer(
            "buildings-3d", "fill-extrusion",
            "{\"source\":\"buildings\",\"paint\":{" +
                "\"fill-extrusion-color\":${buildingColor(dark, contextFill, dormFill, selectedWall)}," +
                "\"fill-extrusion-height\":[\"number\",[\"get\",\"height\"]]," +
                "\"fill-extrusion-vertical-gradient\":true}}",
        )
        // 20. building-roofs
        addLayer(
            "building-roofs", "fill-extrusion",
            "{\"source\":\"roofs\",\"paint\":{" +
                "\"fill-extrusion-color\":${roofColor(dark, selectedRoof)}," +
                "\"fill-extrusion-base\":[\"number\",[\"get\",\"base\"]]," +
                "\"fill-extrusion-height\":[\"number\",[\"get\",\"height\"]]," +
                "\"fill-extrusion-vertical-gradient\":true}}",
        )

        layersOut.forEachIndexed { idx, l ->
            if (idx > 0) sb.append(',')
            // l.json 是**属性片段**（如 `"paint":{...}`），不是完整对象，
            // 所以这里是 `{"id":..,"type":..,<片段>}` —— 没有多余的花括号。
            sb.append("{\"id\":\"").append(l.id).append("\",\"type\":\"").append(l.type).append("\",")
            sb.append(l.json).append('}')
        }
        sb.append("]}")

        return sb.toString()
    }

    private class Layer(val id: String, val type: String, val json: String)

    /** 数字格式化：整数不带 `.0`（MapLibre 表达式里 1 和 1.0 等价，但输出更短）。 */
    private fun fmt(v: Double): String =
        if (v == v.toLong().toDouble()) v.toLong().toString() else v.toString()

    /** `['match', ['get','kind'], 'parking', …, 'residential', …, fallback]` */
    private fun matchKind(
        dark: Boolean,
        parkingDark: String,
        fallbackDark: String,
        parkingLight: String,
        fallbackLight: String,
    ): String = "[\"match\",[\"get\",\"kind\"]," +
        "\"parking\",\"${if (dark) parkingDark else parkingLight}\"," +
        "\"residential\",\"${if (dark) "#1e2534" else "#eaedf2"}\"," +
        "\"${if (dark) fallbackDark else fallbackLight}\"]"

    /** `KaiyuanMap.tsx:139-146` 的 green 配色（跑道红 / 球场绿 / 看台灰 / 岛绿）。 */
    private fun greenColor(dark: Boolean): String = "[\"match\",[\"get\",\"kind\"]," +
        "\"track\",\"${if (dark) "#4d3340" else "#e2aba0"}\"," +
        "\"pitch\",\"${if (dark) "#244c42" else "#b2dec4"}\"," +
        "\"stadium\",\"${if (dark) "#254246" else "#c8e6d5"}\"," +
        "\"bleachers\",\"${if (dark) "#34404e" else "#e2e5ea"}\"," +
        "\"island\",\"${if (dark) "#24453c" else "#c2e3ba"}\"," +
        "\"${if (dark) "#203834" else "#d2ebd6"}\"]"

    /** `KaiyuanMap.tsx:65-81` 的 `buildingColor`（含选中态与 context 态）。 */
    private fun buildingColor(
        dark: Boolean,
        contextFill: String,
        dormFill: String,
        selectedWall: String,
    ): String = "[\"case\"," +
        "[\"boolean\",[\"feature-state\",\"selected\"],false],\"$selectedWall\"," +
        "[\"boolean\",[\"get\",\"context\"],false],\"$contextFill\"," +
        "[\"match\",[\"get\",\"category\"]," +
        "\"teaching\",\"${if (dark) "#33415e" else "#dce4fa"}\"," +
        "\"lab\",\"${if (dark) "#3e3558" else "#e7dff6"}\"," +
        "\"library\",\"${if (dark) "#294763" else "#cfe7fa"}\"," +
        "\"dining\",\"${if (dark) "#4d4033" else "#fae6cb"}\"," +
        "\"sports\",\"${if (dark) "#274842" else "#d2ede1"}\"," +
        "\"bath\",\"${if (dark) "#27464f" else "#d2f0f2"}\"," +
        "\"dorm\",\"$dormFill\"," +
        "\"$contextFill\"]]"

    /** `KaiyuanMap.tsx:60-74` 的 `roofColor`。 */
    private fun roofColor(dark: Boolean, selectedRoof: String): String = "[\"case\"," +
        "[\"boolean\",[\"feature-state\",\"selected\"],false],\"$selectedRoof\"," +
        "[\"match\",[\"get\",\"category\"]," +
        "\"teaching\",\"${if (dark) "#3c4c70" else "#cad6f6"}\"," +
        "\"lab\",\"${if (dark) "#493d68" else "#dcd1f2"}\"," +
        "\"library\",\"${if (dark) "#2d5578" else "#bce0fa"}\"," +
        "\"dining\",\"${if (dark) "#5c4b39" else "#f4d9b5"}\"," +
        "\"sports\",\"${if (dark) "#2c544b" else "#c4e6d8"}\"," +
        "\"bath\",\"${if (dark) "#2b525c" else "#bfe8ec"}\"," +
        "\"${if (dark) "#384158" else "#e6e4de"}\"]]"
}
