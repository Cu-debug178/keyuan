package cn.edu.haust.campusassistant.ui.screen.home

/**
 * 3D 校园矢量地图的 MapLibre style —— 逐条翻译 v0.3.4
 * `apps/web/src/components/KaiyuanMap.tsx` 的 `buildOfflineStyle(dark, campusId)`。
 *
 * ## 为什么手写 JSON 而不是用 org.json
 * `org.json` 是 Android 平台类，在 JVM 单测里是空壳（所有方法抛 `"not mocked"`）。
 * 这个 style 有 30+ 个图层、大量 MapLibre 表达式，**必须能被单测守住**
 * （图层顺序错了 MapLibre 不会报错，只会静默渲染成别的东西）。
 * 所以这里用 StringBuilder 直接产 JSON 字符串 —— 纯 Kotlin，无 Android 依赖。
 *
 * ## v0.3.4 相对旧版的增量
 * - 新增数据源：`sportsPads`（跑道/球场底面）、`sportsLines`（程序化标线）、`elevated`（天桥/桥梁/连廊）
 * - 新增图层：`sports-track-pads`、`sports-court-pads`、`sports-track-lanes`、`sports-pitch-lines`、
 *   `sports-court-lines`、`roads-major-centerline`（主干道分隔虚线）、`elevated-3d`
 * - `buildings-3d` 排除 `gongjiao-corridor`（改由 `elevated-3d` 用 `base=4.2/height=8.6` 渲染真悬空连廊）
 * - 配色整体更新（深色更偏蓝、浅色更柔和），道路宽度/描边加粗
 * - `building-contact-shadow` 位移 1.6/2.2、不透明度 0.34/0.12
 *
 * ## 图层顺序（必须与参考站完全一致）
 * ```
 * bg → campus-ground → campus-outline → paved-areas → sports-track-pads → green-areas
 *    → sports-court-pads → sport-outline → sports-track-lanes → sports-pitch-lines
 *    → sports-court-lines → water-areas → shoreline
 *    → roads-{path,campus,major}-{casing,} → roads-major-centerline
 *    → bridge-decks → building-contact-shadow → building-selected-halo
 *    → building-selected-outline → buildings-3d → building-roofs → elevated-3d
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
     * @param dark 深色主题（影响 30+ 处配色，与参考站的 `dark` 参数一一对应）
     * @param layers 从 `*-campus.json` 解析出的原始 GeoJSON 字符串，
     *   键为 `campus`/`green`/`water`/`surfaces`/`roads`/`buildings`/`roofs`（可缺 `podiums`）
     * @param details 程序化细节层（`sportsPads`/`sportsLines`/`elevated`）。
     *   默认空集合 —— 单测/降级只关心基础图层时可不传，图层仍会注册（引用空 source）。
     */
    fun build(
        dark: Boolean,
        layers: Map<String, String>,
        details: CampusMapDetails? = null,
        /** `fine3D && campusId === 'kaiyuan'`：GPT/开元精细 3D 专用底图调色板（KaiyuanMap.tsx:83）。 */
        gptPalette: Boolean = false,
    ): String {
        val sb = StringBuilder(128 * 1024)

        // ── 调色板（`KaiyuanMap.tsx:57-63`）─────────────────────────────
        val contextFill = if (dark) "#202c3d" else "#e4e8ef"
        val dormFill = if (dark) "#2a384d" else "#efede8"
        val selectedWall = if (dark) "#7e76f7" else "#635be2"
        val selectedRoof = if (dark) "#a6a0ff" else "#8a83f5"

        sb.append("{\"version\":8,")

        // ── light（`KaiyuanMap.tsx:178`）───────────────────────────────
        // 3D 建筑的立体感来自这个太阳方位 + fill-extrusion-vertical-gradient。
        sb.append("\"light\":{")
        sb.append("\"anchor\":\"viewport\",")
        sb.append("\"color\":\"").append(if (dark) "#dce8ff" else "#fffaf0").append("\",")
        sb.append("\"intensity\":").append(if (dark) "0.45" else "0.5").append(',')
        sb.append("\"position\":[1.2,200,38]")
        sb.append("},")

        // ── sources（`KaiyuanMap.tsx:181-193`）─────────────────────────
        // `promoteId` 让 feature-state（选中高亮）能按 `id` 定位建筑/屋顶。
        // `podiums` 图层保留在 raw 里但不进 style —— 参考站同样只注册这 10 个 source。
        sb.append("\"sources\":{")
        val sourceOrder = listOf(
            "campus" to null,
            "green" to null,
            "water" to null,
            "surfaces" to null,
            "roads" to null,
            "sportsPads" to null,
            "sportsLines" to null,
            "elevated" to null,
            "buildings" to "id",
            "roofs" to "id",
        )
        var firstSource = true
        for ((name, promoteId) in sourceOrder) {
            val geo: String? = when (name) {
                "sportsPads" -> details?.sportsPadsJson ?: EMPTY_COLLECTION
                "sportsLines" -> details?.sportsLinesJson ?: EMPTY_COLLECTION
                "elevated" -> details?.elevatedJson ?: EMPTY_COLLECTION
                else -> layers[name]
            } ?: continue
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
        val layersOut = ArrayList<Layer>(40)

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
            "{\"paint\":{\"background-color\":\"${when { gptPalette && dark -> "#172a32"; gptPalette -> "#dbe6de"; dark -> "#111b28"; else -> "#edf2f7" }}\"}}",
        )
        // 2. campus-ground
        addLayer(
            "campus-ground", "fill",
            "{\"source\":\"campus\",\"paint\":{\"fill-color\":\"${when { gptPalette && dark -> "#243e44"; gptPalette -> "#cde0cb"; dark -> "#192738"; else -> "#f1f5f9" }}\"}}",
        )
        // 3. campus-outline
        addLayer(
            "campus-outline", "line",
            "{\"source\":\"campus\",\"paint\":{\"line-color\":\"${when { gptPalette && dark -> "#34535c"; gptPalette -> "#b2c8b4"; dark -> "#314763"; else -> "#c4d0df" }}\",\"line-width\":1.2}}",
        )
        // 4. paved-areas（surface 里 kind != bridge 的部分）
        addLayer(
            "paved-areas", "fill",
            "{\"source\":\"surfaces\"," +
                "\"filter\":[\"!=\",[\"get\",\"kind\"],\"bridge\"]," +
                "\"paint\":{\"fill-color\":${matchKind(dark, gptPalette)}," +
                "\"fill-outline-color\":\"${when { gptPalette && dark -> "#3b535e"; gptPalette -> "#d5d2c8"; dark -> "#30435c"; else -> "#d8dde6" }}\"}}",
        )
        // 5. sports-track-pads（西苑南院操场补全外圈跑道底面，置于绿地与球场下方）
        addLayer(
            "sports-track-pads", "fill",
            "{\"source\":\"sportsPads\",\"filter\":[\"==\",[\"get\",\"kind\"],\"track-pad\"]," +
                "\"paint\":{\"fill-color\":\"${if (dark) "#3d2f3a" else "#df9f92"}\"}}",
        )
        // 6. green-areas
        addLayer(
            "green-areas", "fill",
            "{\"source\":\"green\",\"paint\":{\"fill-color\":${greenColor(dark, gptPalette)}}}",
        )
        // 7. sports-court-pads（独立篮球场 / 网球排球场内场底面，高德同款青蓝底色）
        addLayer(
            "sports-court-pads", "fill",
            "{\"source\":\"sportsPads\",\"filter\":[\"==\",[\"get\",\"kind\"],\"court-pad\"]," +
                "\"paint\":{\"fill-color\":\"${if (dark) "#1a4952" else "#76b4d0"}\"," +
                "\"fill-opacity\":${if (dark) "0.92" else "0.72"}}}",
        )
        // 8. sport-outline
        addLayer(
            "sport-outline", "line",
            "{\"source\":\"green\"," +
                "\"filter\":[\"in\",[\"get\",\"kind\"],[\"literal\",[\"track\",\"pitch\",\"stadium\"]]]," +
                "\"paint\":{\"line-color\":\"${if (dark) "#4c8f99" else "#ffffff"}\"," +
                "\"line-opacity\":${if (dark) "0.45" else "0.78"},\"line-width\":0.85}}",
        )
        // 9. sports-track-lanes（4 道同心田径跑道线，minzoom 14.5）
        addLayer(
            "sports-track-lanes", "line",
            "{\"source\":\"sportsLines\",\"filter\":[\"==\",[\"get\",\"kind\"],\"track-lane\"]," +
                "\"minzoom\":14.5," +
                "\"paint\":{\"line-color\":\"${if (dark) "#649fa8" else "#ffffff"}\"," +
                "\"line-opacity\":[\"interpolate\",[\"linear\"],[\"zoom\"]," +
                "14.5,${if (dark) "0.32" else "0.48"},17,${if (dark) "0.68" else "0.82"}]," +
                "\"line-width\":[\"interpolate\",[\"linear\"],[\"zoom\"],14.5,0.55,17.5,1.1]}}",
        )
        // 10. sports-pitch-lines（足球场中线/中圈/禁区/罚球弧，minzoom 14.6）
        addLayer(
            "sports-pitch-lines", "line",
            "{\"source\":\"sportsLines\",\"filter\":[\"==\",[\"get\",\"kind\"],\"pitch-line\"]," +
                "\"minzoom\":14.6," +
                "\"paint\":{\"line-color\":\"${if (dark) "#58b8c4" else "#ffffff"}\"," +
                "\"line-opacity\":[\"interpolate\",[\"linear\"],[\"zoom\"]," +
                "14.6,${if (dark) "0.45" else "0.65"},17,${if (dark) "0.88" else "0.96"}]," +
                "\"line-width\":[\"interpolate\",[\"linear\"],[\"zoom\"],14.6,0.7,17.5,1.35]}}",
        )
        // 11. sports-court-lines（篮球/网球排球场标线，minzoom 15.0）
        addLayer(
            "sports-court-lines", "line",
            "{\"source\":\"sportsLines\",\"filter\":[\"==\",[\"get\",\"kind\"],\"court-line\"]," +
                "\"minzoom\":15.0," +
                "\"paint\":{\"line-color\":\"${if (dark) "#62c4d0" else "#ffffff"}\"," +
                "\"line-opacity\":[\"interpolate\",[\"linear\"],[\"zoom\"]," +
                "15.0,${if (dark) "0.42" else "0.62"},17.5,${if (dark) "0.9" else "0.96"}]," +
                "\"line-width\":[\"interpolate\",[\"linear\"],[\"zoom\"],15.0,0.6,18,1.2]}}",
        )
        // 12. water-areas
        addLayer(
            "water-areas", "fill",
            "{\"source\":\"water\",\"paint\":{\"fill-color\":\"${when { gptPalette && dark -> "#174969"; gptPalette -> "#55aacb"; dark -> "#113357"; else -> "#96cef7" }}\"}}",
        )
        // 13. shoreline
        addLayer(
            "shoreline", "line",
            "{\"source\":\"water\",\"paint\":{\"line-color\":\"${when { gptPalette && dark -> "#255f7e"; gptPalette -> "#b7d0cb"; dark -> "#2d5c8a"; else -> "#6db3e6" }}\",\"line-width\":1.0}}",
        )
        // 14-19. 三级道路 × 双层描边（`KaiyuanMap.tsx:126-139`）
        // 每条道路先画 casing（描边，宽一点），再画内芯（白）。
        data class RoadSpec(val kind: String, val wide: Double, val near: Double, val color: String)
        val roads = if (gptPalette) listOf(
            RoadSpec("path", 1.1, 2.8, if (dark) "#324852" else "#eceae2"),
            RoadSpec("campus", 2.3, 7.2, if (dark) "#384e58" else "#e4e6e1"),
            RoadSpec("major", 4.5, 14.0, if (dark) "#3f5662" else "#d2d8d9"),
        ) else listOf(
            RoadSpec("path", 1.0, 2.6, if (dark) "#213044" else "#f8f9fb"),
            RoadSpec("campus", 2.2, 7.2, if (dark) "#26384f" else "#ffffff"),
            RoadSpec("major", 4.5, 14.0, if (dark) "#2e435e" else "#ffffff"),
        )
        for (r in roads) {
            for (casing in listOf(true, false)) {
                val edge = if (casing) (if (gptPalette) 0.6 else 1.2) else 0.0
                val id = if (casing) "roads-${r.kind}-casing" else "roads-${r.kind}"
                val color = if (casing) (when { gptPalette && dark -> "#23363f"; gptPalette -> "#c6d1c8"; dark -> "#0d1520"; else -> "#cfd8e3" }) else r.color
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
        // 20. roads-major-centerline（主干道中央分隔虚线，高德同款路网细节）
        addLayer(
            "roads-major-centerline", "line",
            "{\"source\":\"roads\",\"filter\":[\"==\",[\"get\",\"kind\"],\"major\"]," +
                "\"minzoom\":15.0," +
                "\"layout\":{\"line-join\":\"round\",\"line-cap\":\"butt\"}," +
                "\"paint\":{\"line-color\":\"${if (dark) "#557091" else "#d4dde8"}\"," +
                "\"line-width\":[\"interpolate\",[\"linear\"],[\"zoom\"],15,0.7,18,1.3]," +
                "\"line-dasharray\":[4,4]," +
                "\"line-opacity\":${if (dark) "0.65" else "0.85"}}}",
        )
        // 21. bridge-decks
        addLayer(
            "bridge-decks", "fill",
            "{\"source\":\"surfaces\",\"filter\":[\"==\",[\"get\",\"kind\"],\"bridge\"]," +
                (if (gptPalette) "\"layout\":{\"visibility\":\"none\"}," else "") +
                "\"paint\":{\"fill-color\":\"${if (dark) "#3e5370" else "#ece4d5"}\"," +
                "\"fill-outline-color\":\"${if (dark) "#6883a8" else "#b9ac96"}\"}}",
        )
        // 22. building-contact-shadow
        addLayer(
            "building-contact-shadow", "fill",
            "{\"source\":\"buildings\",\"paint\":{" +
                "\"fill-color\":\"${when { gptPalette && dark -> "#0c1820"; gptPalette -> "#6a7c70"; dark -> "#050a12"; else -> "#6b7285" }}\"," +
                "\"fill-opacity\":${when { gptPalette && dark -> "0.3"; gptPalette -> "0.16"; dark -> "0.34"; else -> "0.12" }}," +
                "\"fill-translate\":[2.2,2.8]}}",
        )
        // 23. building-selected-halo
        addLayer(
            "building-selected-halo", "line",
            "{\"source\":\"buildings\",\"filter\":[\"==\",[\"get\",\"id\"],\"__none__\"]," +
                "\"layout\":{\"line-join\":\"round\",\"line-cap\":\"round\"}," +
                "\"paint\":{\"line-color\":\"${if (dark) "#9a92ff" else "#5548d9"}\"," +
                "\"line-width\":4.5,\"line-opacity\":0.35}}",
        )
        // 24. building-selected-outline
        addLayer(
            "building-selected-outline", "line",
            "{\"source\":\"buildings\",\"filter\":[\"==\",[\"get\",\"id\"],\"__none__\"]," +
                "\"layout\":{\"line-join\":\"round\",\"line-cap\":\"round\"}," +
                "\"paint\":{\"line-color\":\"${if (dark) "#d2ceff" else "#ffffff"}\"," +
                "\"line-width\":1.8,\"line-opacity\":0.95}}",
        )
        // 24b. buildings-hit（上游 KaiyuanMap.tsx:292-303）：常驻 style、默认隐藏的透明 3D 命中层；
        // GLB 模型就绪后挤出隐藏，仅靠它承接点屋顶/墙面的选楼。
        addLayer(
            "buildings-hit", "fill-extrusion",
            "{\"source\":\"buildings\",\"filter\":[\"!=\",[\"get\",\"id\"],\"gongjiao-corridor\"]," +
                "\"layout\":{\"visibility\":\"none\"},\"paint\":{" +
                "\"fill-extrusion-color\":\"#000000\"," +
                "\"fill-extrusion-height\":[\"number\",[\"get\",\"height\"]]," +
                "\"fill-extrusion-opacity\":0.001}}",
        )
        // 25. buildings-3d（排除 gongjiao-corridor —— 它由 elevated-3d 以悬空连廊渲染）
        addLayer(
            "buildings-3d", "fill-extrusion",
            "{\"source\":\"buildings\",\"filter\":[\"!=\",[\"get\",\"id\"],\"gongjiao-corridor\"]," +
                "\"paint\":{" +
                "\"fill-extrusion-color\":${buildingColor(dark, contextFill, dormFill, selectedWall)}," +
                "\"fill-extrusion-height\":[\"number\",[\"get\",\"height\"]]," +
                "\"fill-extrusion-vertical-gradient\":true}}",
        )
        // 26. building-roofs
        addLayer(
            "building-roofs", "fill-extrusion",
            "{\"source\":\"roofs\",\"paint\":{" +
                "\"fill-extrusion-color\":${roofColor(dark, selectedRoof)}," +
                "\"fill-extrusion-base\":[\"number\",[\"get\",\"base\"]]," +
                "\"fill-extrusion-height\":[\"number\",[\"get\",\"height\"]]," +
                "\"fill-extrusion-vertical-gradient\":true}}",
        )
        // 27. elevated-3d（西苑天桥、开元湖上桥梁与公教连廊）
        addLayer(
            "elevated-3d", "fill-extrusion",
            "{\"source\":\"elevated\",\"paint\":{" +
                "\"fill-extrusion-color\":${elevatedColor(dark)}," +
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

    private const val EMPTY_COLLECTION = "{\"type\":\"FeatureCollection\",\"features\":[]}"

    private class Layer(val id: String, val type: String, val json: String)

    /** 数字格式化：整数不带 `.0`（MapLibre 表达式里 1 和 1.0 等价，但输出更短）。 */
    private fun fmt(v: Double): String {
        val rounded = Math.round(v * 1_000_000.0) / 1_000_000.0
        return if (rounded == rounded.toLong().toDouble()) rounded.toLong().toString() else rounded.toString()
    }

    /** `['match', ['get','kind'], 'parking', …, 'residential', …, fallback]` */
    private fun matchKind(dark: Boolean, gpt: Boolean = false): String = "[\"match\",[\"get\",\"kind\"]," +
        "\"parking\",\"${when { gpt && dark -> "#2c414a"; gpt -> "#dfe2db"; dark -> "#203044"; else -> "#e4e8ee" }}\"," +
        "\"residential\",\"${when { gpt && dark -> "#283d44"; gpt -> "#e2e5de"; dark -> "#1b2839"; else -> "#eaedf2" }}\"," +
        "\"${when { gpt && dark -> "#31464f"; gpt -> "#e7e3da"; dark -> "#223146"; else -> "#e9e6df" }}\"]"

    /** `KaiyuanMap.tsx:174-183` 的 green 配色（跑道红 / 球场绿 / 看台灰 / 岛绿）。 */
    private fun greenColor(dark: Boolean, gpt: Boolean = false): String = "[\"match\",[\"get\",\"kind\"]," +
        "\"track\",\"${if (dark) "#3d2f3a" else "#df9f92"}\"," +
        "\"pitch\",\"${if (dark) "#1b474d" else "#9ed8b8"}\"," +
        "\"stadium\",\"${if (dark) "#362e3a" else "#d7e3dc"}\"," +
        "\"bleachers\",\"${if (dark) "#2c3d52" else "#dfe4ec"}\"," +
        "\"island\",\"${when { gpt && dark -> "#254444"; gpt -> "#c6dec3"; dark -> "#16453c"; else -> "#bce0b6" }}\"," +
        "\"${when { gpt && dark -> "#214242"; gpt -> "#bcd7b8"; dark -> "#113c34"; else -> "#ccead4" }}\"]"

    /** `KaiyuanMap.tsx:70-84` 的 `buildingColor`（含选中态与 context 态）。 */
    private fun buildingColor(
        dark: Boolean,
        contextFill: String,
        dormFill: String,
        selectedWall: String,
    ): String = "[\"case\"," +
        "[\"boolean\",[\"feature-state\",\"selected\"],false],\"$selectedWall\"," +
        "[\"boolean\",[\"get\",\"context\"],false],\"$contextFill\"," +
        "[\"match\",[\"get\",\"category\"]," +
        "\"teaching\",\"${if (dark) "#314463" else "#dce4fa"}\"," +
        "\"lab\",\"${if (dark) "#3e365c" else "#e7dff6"}\"," +
        "\"library\",\"${if (dark) "#264969" else "#cfe7fa"}\"," +
        "\"dining\",\"${if (dark) "#4d3f32" else "#fae6cb"}\"," +
        "\"sports\",\"${if (dark) "#244a44" else "#d2ede1"}\"," +
        "\"bath\",\"${if (dark) "#244854" else "#d2f0f2"}\"," +
        "\"dorm\",\"$dormFill\"," +
        "\"$contextFill\"]]"

    /** `KaiyuanMap.tsx:64-74` 的 `roofColor`。 */
    private fun roofColor(dark: Boolean, selectedRoof: String): String = "[\"case\"," +
        "[\"boolean\",[\"feature-state\",\"selected\"],false],\"$selectedRoof\"," +
        "[\"match\",[\"get\",\"category\"]," +
        "\"teaching\",\"${if (dark) "#3b5073" else "#cad6f6"}\"," +
        "\"lab\",\"${if (dark) "#4a4070" else "#dcd1f2"}\"," +
        "\"library\",\"${if (dark) "#2c5a80" else "#bce0fa"}\"," +
        "\"dining\",\"${if (dark) "#5e4c3a" else "#f4d9b5"}\"," +
        "\"sports\",\"${if (dark) "#2c5a50" else "#c4e6d8"}\"," +
        "\"bath\",\"${if (dark) "#2b5663" else "#bfe8ec"}\"," +
        "\"${if (dark) "#34445c" else "#e6e4de"}\"]]"

    /** `KaiyuanMap.tsx:300-315` 的 `elevated-3d` 配色。 */
    private fun elevatedColor(dark: Boolean): String = "[\"match\",[\"get\",\"kind\"]," +
        "\"overpass-deck\",\"${if (dark) "#4d678a" else "#d9e2ef"}\"," +
        "\"overpass-rail\",\"${if (dark) "#79a8d6" else "#94b3d8"}\"," +
        "\"overpass-pier\",\"${if (dark) "#32455e" else "#aeb9c7"}\"," +
        "\"overpass-stair\",\"${if (dark) "#445c7c" else "#ced8e6"}\"," +
        "\"bridge-deck\",\"${if (dark) "#425978" else "#e8dfd0"}\"," +
        "\"bridge-rail\",\"${if (dark) "#6e8bb0" else "#c7baa4"}\"," +
        "\"corridor\",\"${if (dark) "#475c82" else "#cfd9f2"}\"," +
        "\"${if (dark) "#445a78" else "#d5dee8"}\"]"
}
