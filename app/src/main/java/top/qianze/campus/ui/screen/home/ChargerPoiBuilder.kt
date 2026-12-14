package top.qianze.campus.ui.screen.home

import top.qianze.campus.core.common.campusPoint
import top.qianze.campus.core.model.Station
import top.qianze.campus.key
import kotlin.math.ceil

/**
 * 充电桩 POI 的构建规则 —— 逐条对照 `Home.tsx:125-205` 的 `buildChargerPois()`。
 *
 * ## 为什么单独抽出来
 * 首页底部「充电桩」胶囊要显示**每个真实校园充电站点的空闲数**（如「乾园8 7/100」），
 * 而不是一条写死的「地图找桩」。这段映射有四个容易写错的点：
 *
 * 1. **徽标口径**：站点胶囊上的 `badge` 是 `${freePorts}/${totalPorts}`（站级），
 *    而胶囊折叠态的**大数字**是全局 `chargers.free`（所有站点求和）。两者不是一回事。
 * 2. **名称裁剪**：参考站渲染 chip 时做 `item.name.replace(/快递点$|充电桩$/, '')`
 *    （`Home.tsx:1014`），所以「乾园8充电桩」在胶囊里显示为「乾园8」。
 * 3. **兜底占位**：没有数据时参考站给 3 个「待同步」占位点（嘉园/菁园/乾园），
 *    **不能编造空闲数**。
 * 4. **坐标优先级**（`Home.tsx:166-200`）：实测坐标 > 楼栋名匹配 > 园区名包含 > 开元兜底，
 *    同坐标重复时按 `0.00028 / 0.00018` 做环形偏移，否则多个站点会叠成一个点。
 *
 * ## 坐标系
 * `kaiyuan-campus.json` 是 **WGS84**；后端返回的 `lat`/`lng` 是 **GCJ-02**
 * （契约 §4.6：后端已完成 BD09 → GCJ02）。两者不能直接混用，必须经
 * [campusPoint]（GCJ-02 → WGS84）转换后再落图，与 `VectorRenderer` 的做法一致
 * （`MapFavoritesScreens.kt:101`）。`CampusMapPois.CHARGER_CENTERS` 来自参考站的
 * `campus-map.ts`，与 GeoJSON 同坐标系，无需转换。
 *
 * @property label 胶囊 chip 上显示的名称（已裁掉「充电桩」后缀）
 * @property badge 站级「空闲/总数」，无数据时为 null
 * @property center WGS84 坐标 `(经度, 纬度)`；解析不出时为 null（不落点、不编造）
 * @property desc 选中浮卡里的说明；空串表示没有补充说明
 */
data class ChargerPoi(
    val id: String,
    val stationKey: String,
    val label: String,
    val badge: String?,
    val provider: String,
    val stationId: String,
    val center: Pair<Double, Double>? = null,
    val desc: String = "",
)

object ChargerPoiBuilder {

    /** 参考站兜底：无数据时展示的三个片区（`Home.tsx:127-160`，仅开元）。 */
    val PLACEHOLDER_AREAS = listOf("嘉园", "菁园", "乾园")

    /**
     * 把站点列表映射成首页胶囊里的 chip。
     *
     * v0.3.4 起按校区过滤（`Home.tsx:146-180` 的 `buildChargerPois`）：
     * - 西苑：只保留名称命中「西苑 / 南院 / 北院」的站点
     * - 开元：排除名称命中西苑的站点（后端目前全部是开元站）
     *
     * @param sites 已经 `groupByStation` 过的站点（每个 key 一个聚合站）
     * @param buildings **当前离线校区**的建筑库，用于「楼栋名 → 坐标」兜底；
     *   为空时只走实测坐标与园区中心，仍然可用
     * @param campusId `kaiyuan` / `xiyuan`
     * @return 每个站点一条；开元无数据时返回 3 个「待同步」占位（badge=null，不编数字），
     *   西苑无数据返回空表（参考站 `if (campusId !== 'kaiyuan') return []`）
     */
    fun build(
        sites: List<Station>,
        buildings: List<CampusMapData.Building> = emptyList(),
        campusId: String = CampusMapPois.CAMPUS_KAIYUAN,
    ): List<ChargerPoi> {
        val id = CampusLayers.normalize(campusId)
        // 按校区过滤：西苑只留西苑站，开元排除西苑站
        val filtered = sites.filter { s ->
            val detected = CampusMapPois.detectCampusFromText(s.name)
            if (id == CampusMapPois.CAMPUS_XIYUAN) {
                detected == CampusMapPois.CAMPUS_XIYUAN
            } else {
                detected != CampusMapPois.CAMPUS_XIYUAN
            }
        }
        if (filtered.isEmpty()) {
            // 只有开元有「待同步」占位 —— 西苑没有已知的智惠充电点位
            if (id != CampusMapPois.CAMPUS_KAIYUAN) return emptyList()
            val centers = CampusMapPois.areaCenters(id)
            return PLACEHOLDER_AREAS.mapIndexed { idx, area ->
                ChargerPoi(
                    id = "poi-charger-placeholder-$idx",
                    stationKey = "",
                    label = area,
                    badge = null,
                    provider = "",
                    stationId = "",
                    center = centers[area],
                    desc = "${area}各宿舍楼下电动自行车充电点，点下方「全部 ›」查看实时空闲数。",
                )
            }
        }
        // 同坐标去重偏移的计数表（参考站 `usedCoords`）
        val usedCoords = HashMap<String, Int>()
        return filtered.mapIndexed { idx, s ->
            val label = trimSuffix(s.name)
            val center = resolveCenter(s, label, buildings, usedCoords, id)
            val badge = if (s.totalPorts > 0) "${s.freePorts}/${s.totalPorts}" else null
            ChargerPoi(
                id = "poi-charger-$id-$idx-${s.id}",
                stationKey = s.key,
                label = label,
                // 站级「空闲/总数」；两个都为 0 时不显示徽标（避免「0/0」这种噪音）
                badge = badge,
                provider = s.provider,
                stationId = s.id,
                center = center,
                desc = if (badge != null) {
                    "实时空闲 ${s.freePorts} / 共 ${s.totalPorts} 口（${s.chargingPorts} 口充电中）。"
                } else {
                    "${trimSuffix(s.name)}暂未接入实时数据，稍后刷新再看空闲数。"
                },
            )
        }
    }

    /**
     * 坐标解析（`Home.tsx:166-200`）：
     *
     * 1. 站点自带经纬度（后端实测）→ GCJ-02 转 WGS84
     * 2. `KAIYUAN_CHARGER_CENTERS` 实测点位（按键归一后的名字）
     * 3. 建筑库名字匹配
     * 4. 园区名包含（按 `AREA_CENTERS` 插入顺序，首个命中即停）
     * 5. 「开元」兜底
     * 6. 与已用坐标重复时做环形偏移
     */
    private fun resolveCenter(
        station: Station,
        label: String,
        buildings: List<CampusMapData.Building>,
        usedCoords: MutableMap<String, Int>,
        campusId: String,
    ): Pair<Double, Double> {
        val lat = station.latitude
        val lon = station.longitude
        if (lat != null && lon != null) {
            // 后端是 GCJ-02，GeoJSON 是 WGS84 —— 必须转换
            return campusPoint(lon, lat)
        }

        val normalized = CampusMapPois.normalizeStationName(label)
        CampusMapPois.measuredChargerCenter(normalized, campusId)
            ?.let { return offsetIfDuplicate(it, usedCoords) }

        val centers = CampusMapPois.areaCenters(campusId)
        val fallback = centers[if (campusId == CampusMapPois.CAMPUS_XIYUAN) "西苑" else "开元"]
            ?: (112.415295 to 34.602624)
        val matched = matchBuilding(normalized, buildings)
        var base: Pair<Double, Double> = matched?.center ?: fallback
        if (matched == null) {
            for ((area, coords) in centers) {
                if (normalized.contains(area)) {
                    base = coords
                    break
                }
            }
        }
        return offsetIfDuplicate(base, usedCoords)
    }

    /**
     * 楼栋名匹配：先精确，再双向包含，排除 `context` 背景建筑与空白名。
     *
     * 参考站用 `matchRoomToBuilding` 的 10 条教务正则；充电桩名字格式简单
     * （「乾园8号楼」「嘉园4号楼」「致远楼1」），不需要那套正则。
     */
    private fun matchBuilding(
        name: String,
        buildings: List<CampusMapData.Building>,
    ): CampusMapData.Building? {
        if (name.isBlank()) return null
        val candidates = buildings.filter { it.name.isNotBlank() && !it.context }
        candidates.firstOrNull { it.name == name }?.let { return it }
        // 「乾园8」↔「乾园8号楼」：补后缀或前缀匹配
        candidates.firstOrNull { it.name == name + "号楼" }?.let { return it }
        candidates.firstOrNull { name.contains(it.name) }?.let { return it }
        candidates.firstOrNull { it.name.contains(name) }?.let { return it }
        return null
    }

    /**
     * 同坐标重复偏移（`Home.tsx:189-197`）。
     *
     * 第 n 次重复：经度偏移 `±ceil(n/2)×0.00028`（奇正偶负），
     * 纬度偏移 `±0.00018`（n 是 3 的倍数时取负）。
     */
    private fun offsetIfDuplicate(
        base: Pair<Double, Double>,
        usedCoords: MutableMap<String, Int>,
    ): Pair<Double, Double> {
        val key = "%.4f,%.4f".format(base.first, base.second)
        val dup = usedCoords[key] ?: 0
        usedCoords[key] = dup + 1
        if (dup == 0) return base
        val offsetLng = (if (dup % 2 == 1) 1 else -1) * ceil(dup / 2.0) * 0.00028
        val offsetLat = (if (dup % 3 == 0) -1 else 1) * 0.00018
        return (base.first + offsetLng) to (base.second + offsetLat)
    }

    /**
     * 站点名归一 —— 裁掉后端前缀/充电桩后缀，并按参考站 `rules-chargers.ts:22-47`
     * 的 `name_rules` 补齐「号楼」。
     *
     * 后端返回值带「河科大开元校区」前缀（如「河科大开元校区乾园8」），
     * 直接上图会让标签长达 11 个字、和参考站的「乾园8号楼」明显不一致。
     * 参考站把这层转换放在采集配置里（`rules-chargers.ts` 的 `name_rules`），
     * 本端没有采集侧，所以必须在展示层补上。
     *
     * 规则（按顺序，首个命中即返回）：
     * | 原始 | 结果 |
     * |---|---|
     * | `河科大开元校区(菁园\|嘉园\|乾园)\d+` | `{园区}{号}号楼` |
     * | `河科大(德园)\d+` | `德园{n}号楼` |
     * | `河科大(小北门)(大功率\d+)` | `小北门{大功率n}` |
     * | `河科大开元校区(致远楼\|文科\d+号楼)\d*` | `{楼}{n}` |
     * | `河科大(?:开元校区)?(.+)`（兜底） | `{1}` |
     *
     * 最后再兜底裁掉「充电桩 / 充电站 / 充电点」后缀 —— 参考站渲染 chip 时
     * 另有 `item.name.replace(/快递点$|充电桩$/, '')`（`Home.tsx:1014`），
     * 本端在构建阶段一次做完。
     */
    fun trimSuffix(name: String): String {
        val trimmed = name.trim()
        // 先裁掉「充电桩 / 充电站 / 充电点」后缀 —— 后端实际值带这个尾巴，
        // 而参考站的 name_rules 正则是 `$` 锚定的，必须先裁再接规则，否则一条都匹配不上。
        val withoutSuffix = when {
            trimmed.endsWith("充电桩") -> trimmed.removeSuffix("充电桩").trim()
            trimmed.endsWith("充电站") -> trimmed.removeSuffix("充电站").trim()
            trimmed.endsWith("充电点") -> trimmed.removeSuffix("充电点").trim()
            else -> trimmed
        }
        // 再按参考站 `rules-chargers.ts:22-47` 的 name_rules 归一（首个命中即返回）
        val named = NAME_RULES.firstOrNull { it.first.matches(withoutSuffix) }
            ?.let { (regex, format) -> regex.find(withoutSuffix)?.let { format(it) } }
        return (named ?: withoutSuffix).ifBlank { trimmed }
    }

    /**
     * 参考站 `rules-chargers.ts:22-47` 的 `name_rules` 逐条翻译。
     *
     * 每一项是 `正则 to 格式化函数`。格式化函数按 `MatchResult.groupValues`
     * 拼装，对应参考站 `format` 模板里的 `{1}` / `{2}` 占位。
     */
    private val NAME_RULES: List<Pair<Regex, (MatchResult) -> String>> = listOf(
        Regex("^河科大开元校区(菁园|嘉园|乾园)(\\d+)$") to { m -> "${m.groupValues[1]}${m.groupValues[2]}号楼" },
        Regex("^河科大(德园)(\\d+)$") to { m -> "${m.groupValues[1]}${m.groupValues[2]}号楼" },
        Regex("^河科大(小北门)(大功率\\d+)$") to { m -> "${m.groupValues[1]}${m.groupValues[2]}" },
        Regex("^河科大开元校区(致远楼|文科\\d+号楼)(\\d*)$") to { m -> "${m.groupValues[1]}${m.groupValues[2]}" },
        // 兜底：去掉学校前缀，避免新增点位直接露出「河科大开元校区xxx」
        Regex("^河科大(?:开元校区)?(.+)$") to { m -> m.groupValues[1] },
    )

    /**
     * 折叠态胶囊右侧的大数字 = **所有站点空闲口求和**。
     *
     * 对照 `Home.tsx:957` 的 `badge: chargers ? String(chargers.free) : undefined`。
     * 注意：这是全局总数，不是某个站点的 `badge`。
     */
    fun totalFree(sites: List<Station>): Int? =
        if (sites.isEmpty()) null else sites.sumOf { it.freePorts }
}
