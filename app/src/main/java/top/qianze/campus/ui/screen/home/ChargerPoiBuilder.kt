package top.qianze.campus.ui.screen.home

import top.qianze.campus.core.model.Station
import top.qianze.campus.key

/**
 * 充电桩 POI 的构建规则 —— 逐条对照 `Home.tsx:125-205` 的 `buildChargerPois()`。
 *
 * ## 为什么单独抽出来
 * 首页底部「充电桩」胶囊要显示**每个真实校园充电站点的空闲数**（如「乾园8 7/100」），
 * 而不是一条写死的「地图找桩」。这段映射有三个容易写错的点：
 *
 * 1. **徽标口径**：站点胶囊上的 `badge` 是 `${freePorts}/${totalPorts}`（站级），
 *    而胶囊折叠态的**大数字**是全局 `chargers.free`（所有站点求和）。两者不是一回事。
 * 2. **名称裁剪**：参考站渲染 chip 时做 `item.name.replace(/快递点$|充电桩$/, '')`
 *    （`Home.tsx:1014`），所以「乾园8充电桩」在胶囊里显示为「乾园8」。
 * 3. **兜底占位**：没有数据时参考站给 3 个「待同步」占位点（嘉园/菁园/乾园），
 *    **不能编造空闲数**。
 *
 * @property label 胶囊 chip 上显示的名称（已裁掉「充电桩」后缀）
 * @property badge 站级「空闲/总数」，无数据时为 null
 */
data class ChargerPoi(
    val id: String,
    val stationKey: String,
    val label: String,
    val badge: String?,
    val provider: String,
    val stationId: String,
)

object ChargerPoiBuilder {

    /** 参考站兜底：无数据时展示的三个片区（`Home.tsx:127-160`）。 */
    val PLACEHOLDER_AREAS = listOf("嘉园", "菁园", "乾园")

    /**
     * 把站点列表映射成首页胶囊里的 chip。
     *
     * @param sites 已经 `groupByStation` 过的站点（每个 key 一个聚合站）
     * @return 每个站点一条；为空时返回占位（badge=null，不编数字）
     */
    fun build(sites: List<Station>): List<ChargerPoi> {
        if (sites.isEmpty()) {
            return PLACEHOLDER_AREAS.mapIndexed { idx, area ->
                ChargerPoi(
                    id = "poi-charger-placeholder-$idx",
                    stationKey = "",
                    label = area,
                    badge = null,
                    provider = "",
                    stationId = "",
                )
            }
        }
        return sites.mapIndexed { idx, s ->
            ChargerPoi(
                id = "poi-charger-$idx-${s.id}",
                stationKey = s.key,
                label = trimSuffix(s.name),
                // 站级「空闲/总数」；两个都为 0 时不显示徽标（避免「0/0」这种噪音）
                badge = if (s.totalPorts > 0) "${s.freePorts}/${s.totalPorts}" else null,
                provider = s.provider,
                stationId = s.id,
            )
        }
    }

    /**
     * 裁掉名称末尾的「充电桩」/「充电站」。
     *
     * 对照 `Home.tsx:1014` 的 `item.name.replace(/快递点$|充电桩$/, '')`；
     * 本端额外兼容「充电站」后缀（后端 `name` 字段的实际取值里两种都出现过）。
     */
    fun trimSuffix(name: String): String {
        val trimmed = name.trim()
        return when {
            trimmed.endsWith("充电桩") -> trimmed.removeSuffix("充电桩").trim()
            trimmed.endsWith("充电站") -> trimmed.removeSuffix("充电站").trim()
            else -> trimmed
        }.ifBlank { trimmed }
    }

    /**
     * 折叠态胶囊右侧的大数字 = **所有站点空闲口求和**。
     *
     * 对照 `Home.tsx:957` 的 `badge: chargers ? String(chargers.free) : undefined`。
     * 注意：这是全局总数，不是某个站点的 `badge`。
     */
    fun totalFree(sites: List<Station>): Int? =
        if (sites.isEmpty()) null else sites.sumOf { it.freePorts }
}
