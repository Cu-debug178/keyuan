package cn.edu.haust.campusassistant.ui.screen.home

/**
 * 校区的经纬度包围盒与中心点 —— 供相机 fit / maxBounds / 定位判定共用。
 *
 * 数值取自各校区 asset：
 * - `kaiyuan-campus.json`：center `[112.4152, 34.6032]`，
 *   bounds `[[112.403676, 34.593211], [112.426244, 34.612247]]`
 * - `xiyuan-campus.json`：center `[112.3674, 34.6634]`，
 *   bounds `[[112.3646, 34.6593], [112.3708, 34.6676]]`
 *
 * 之所以硬编码（而不是每次相机复位都重新读 asset）：相机复位要在 style 加载完成的
 * 回调里立即执行，那时再读 asset 会引入一次 IO 抖动。
 */
data class CampusGeoBounds(
    val swLng: Double,
    val swLat: Double,
    val neLng: Double,
    val neLat: Double,
    val centerLng: Double,
    val centerLat: Double,
) {
    /** 参考站 `maxBounds` = bounds ± 0.004。 */
    val maxSwLng: Double get() = swLng - PAD
    val maxSwLat: Double get() = swLat - PAD
    val maxNeLng: Double get() = neLng + PAD
    val maxNeLat: Double get() = neLat + PAD

    /** 用户定位是否落在该校区范围（`Home.tsx:484` 的 `inKaiyuan`）。 */
    fun contains(lng: Double, lat: Double): Boolean =
        lng in swLng..neLng && lat in swLat..neLat

    companion object {
        private const val PAD = 0.004

        val kaiyuan = CampusGeoBounds(
            swLng = 112.403676,
            swLat = 34.593211,
            neLng = 112.426244,
            neLat = 34.612247,
            centerLng = 112.4152,
            centerLat = 34.6032,
        )

        val xiyuan = CampusGeoBounds(
            swLng = 112.3646,
            swLat = 34.6593,
            neLng = 112.3708,
            neLat = 34.6676,
            centerLng = 112.3674,
            centerLat = 34.6634,
        )

        fun of(campusId: String): CampusGeoBounds =
            if (CampusLayers.normalize(campusId) == CampusLayers.CAMPUS_XIYUAN) xiyuan else kaiyuan

        fun from(layers: CampusLayers): CampusGeoBounds = CampusGeoBounds(
            swLng = layers.southWest.first,
            swLat = layers.southWest.second,
            neLng = layers.northEast.first,
            neLat = layers.northEast.second,
            centerLng = layers.center.first,
            centerLat = layers.center.second,
        )
    }
}
