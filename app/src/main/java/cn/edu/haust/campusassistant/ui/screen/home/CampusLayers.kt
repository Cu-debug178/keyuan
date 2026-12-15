package cn.edu.haust.campusassistant.ui.screen.home

/**
 * 校园图层的**原始 GeoJSON** 字符串容器。
 *
 * MapLibre 的 style 里，`filter` / `fill-extrusion-height` 等表达式要读全部原始属性
 * （`id` / `kind` / `category` / `height` / `base` / `context` / `name` / `bridge`），
 * 强类型的 [CampusMapData.Campus] 只保留 2D Canvas 需要的最小子集。
 * 所以 3D 路径直接把原始 GeoJSON 文本交给 MapLibre，2D 路径走强类型解析 ——
 * 两条出口读同一份 asset。
 */
data class CampusLayers(
    /** 原始图层文本，键为 campus/green/water/surfaces/roads/buildings/roofs/podiums */
    val raw: Map<String, String>,
    val name: String,
    val campusId: String,
    val center: Pair<Double, Double>,
    val southWest: Pair<Double, Double>,
    val northEast: Pair<Double, Double>,
) {
    val bounds: Pair<Pair<Double, Double>, Pair<Double, Double>> get() = southWest to northEast
    val shortLabel: String get() = if (campusId == CAMPUS_XIYUAN) "西苑" else "开元"
    val fullName: String get() = if (campusId == CAMPUS_XIYUAN) "河南科技大学西苑校区" else "河南科技大学开元校区"

    /** 原始道路 GeoJSON 文本（程序化球场标线/天桥要读它）。 */
    val roadsJson: String? get() = raw["roads"]
    val buildingsJson: String? get() = raw["buildings"]
    val greenJson: String? get() = raw["green"]
    val waterJson: String? get() = raw["water"]

    companion object {
        const val CAMPUS_KAIYUAN = "kaiyuan"
        const val CAMPUS_XIYUAN = "xiyuan"

        /** asset 文件名（与参考站 `apps/web/src/data/<campus>-campus.json` 一致）。 */
        fun assetName(campusId: String): String =
            if (campusId == CAMPUS_XIYUAN) "xiyuan-campus.json" else "kaiyuan-campus.json"

        /** 支持在开元 / 西苑之间切换；未知 id 回退开元。 */
        fun normalize(campusId: String?): String =
            if (campusId == CAMPUS_XIYUAN) CAMPUS_XIYUAN else CAMPUS_KAIYUAN
    }
}
