package cn.edu.haust.campusassistant.ui.screen.home

import cn.edu.haust.campusassistant.core.common.ChargeCore
import cn.edu.haust.campusassistant.core.common.ChargeRows
import cn.edu.haust.campusassistant.core.model.Station
import cn.edu.haust.campusassistant.key
import kotlin.math.ceil

/**
 * 充电桩 POI 的构建规则 —— 逐条对照 `Home.tsx:150-263` 的 `buildChargerPois()`（v0.3.5）。
 *
 * ## 为什么单独抽出来
 * 首页底部「充电桩」胶囊要显示**每个真实校园充电站点的空闲数**（如「乾园8 7/100」），
 * 而不是一条写死的「地图找桩」。这段映射有五个容易写错的点：
 *
 * 1. **校区归属**（v0.3.5 新增）：先按名称识别校区；识别不出时用
 *    `resolveStationCoord` + `detectCampusAtLocation` 兜底；仍无法判断才归开元。
 * 2. **徽标口径**：站点胶囊上的 `badge` 是 `${freePorts}/${totalPorts}`（站级），
 *    而胶囊折叠态的**大数字**是全局 `chargers.free`（所有站点求和）。
 * 3. **名称裁剪**：参考站渲染 chip 时做 `item.name.replace(/快递点$|充电桩$/, '')`
 *    （`Home.tsx:1014`），所以「乾园8充电桩」在胶囊里显示为「乾园8」。
 * 4. **兜底占位**：没有数据时参考站给 3 个「待同步」占位点（嘉园/菁园/乾园），
 *    **不能编造空闲数**，且标记 `approximate = true`（不参与测距排序）。
 * 5. **坐标优先级**：实测标定坐标 > 后端真实坐标（GCJ-02→WGS84 且落在当前校区）
 *    > 楼栋名匹配 > 园区名包含 > 开元兜底；片区兜底标记 `approximate=true`。
 *    同坐标重复时按 `0.00028 / 0.00018` 做环形偏移，否则多个站点会叠成一个点。
 *
 * ## 坐标系
 * `kaiyuan-campus.json` 是 **WGS84**；后端返回的 `lat`/`lng` 是 **GCJ-02**
 * （契约 §4.6：后端已完成 BD09 → GCJ02）。两者不能直接混用，必须经
 * [ChargeCore.gcj02ToWgs84Coord] 转换后再落图。
 *
 * @property label 胶囊 chip 上显示的名称（已裁掉「充电桩」后缀）
 * @property badge 站级「空闲/总数」，无数据时为 null
 * @property center WGS84 坐标 `(经度, 纬度)`；解析不出时为 null（不落点、不编造）
 * @property desc 选中浮卡里的说明；空串表示没有补充说明
 * @property approximate 坐标来自片区兜底（而非实测/楼栋），不参与测距
 */
data class ChargerPoi(
    val id: String,
    /** 跨端主键 `provider|name|areaId`（= 后端 `favKey`），用于「查看插口明细」 */
    val chargerKey: String,
    /** chip 上显示的名称（参考端渲染时裁掉「充电桩」后缀，`Home.tsx:1214`） */
    val label: String,
    val badge: String?,
    val provider: String,
    val stationId: String,
    val center: Pair<Double, Double>? = null,
    val desc: String = "",
    val approximate: Boolean = false,
    /**
     * MAP-09：地图 POI / 选中浮卡上的名字（`Home.tsx:214` 的 `${row.name}充电桩`）。
     * 空串 = 自动用 [label] + "充电桩"；占位点（如「嘉园充电桩区」）不再追加后缀。
     */
    val mapName: String = "",
) {
    /** 兼容旧字段名（部分测试/旧页面用 `stationKey`）。 */
    val stationKey: String get() = chargerKey
}

object ChargerPoiBuilder {

    /** 参考站兜底：无数据时展示的三个片区（`Home.tsx:150-176`，仅开元）。 */
    val PLACEHOLDER_AREAS = listOf("嘉园", "菁园", "乾园")

    /**
     * 把站点列表映射成首页胶囊里的 chip。
     *
     * @param sites 已经 `groupByStation` 过的站点（每个 key 一个聚合站）
     * @param buildings **当前离线校区**的建筑库，用于「楼栋名 → 坐标」兜底；
     *   为空时只走实测坐标与园区中心，仍然可用
     * @param campusId `kaiyuan` / `xiyuan`
     * @param userLocation 可选：用户 WGS84 位置 `(经度, 纬度)`。提供时按
     *   「非 0 空闲优先 → 近似点排最后 → haversine 距离」排序（`Home.tsx:412-423`）
     */
    fun build(
        sites: List<Station>,
        buildings: List<CampusMapData.Building> = emptyList(),
        campusId: String = CampusMapPois.CAMPUS_KAIYUAN,
        userLocation: Pair<Double, Double>? = null,
    ): List<ChargerPoi> {
        val id = CampusLayers.normalize(campusId)
        // 按校区过滤（`Home.tsx:157-163`）：名称识别优先，其次坐标归属，仍无则归开元
        val filtered = sites.filter { s ->
            val detected = CampusMapPois.detectCampusFromText(s.name)
            if (detected != null) return@filter detected == id
            val wgs = ChargeCore.gcj02ToWgs84Coord(s.longitude, s.latitude)
            val byCoord = CampusMapPois.detectCampusAtLocation(wgs)
            if (byCoord != null) return@filter byCoord == id
            id == CampusMapPois.CAMPUS_KAIYUAN
        }
        if (filtered.isEmpty()) {
            // 只有开元有「待同步」占位 —— 西苑没有已知的智惠充电点位
            if (id != CampusMapPois.CAMPUS_KAIYUAN) return emptyList()
            val centers = CampusMapPois.areaCenters(id)
            return PLACEHOLDER_AREAS.mapIndexed { idx, area ->
                ChargerPoi(
                    id = "poi-charger-${area}",
                    chargerKey = "",
                    label = "${area}充电桩区",
                    // MAP-09：参考端占位 badge 恒为字符串「待同步」（`Home.tsx:177/188/199`）
                    badge = "待同步",
                    provider = "",
                    stationId = "",
                    center = centers[area],
                    desc = "${area}各宿舍楼下电动自行车充电点，点下方「查看充电桩」刷新实时空闲数。",
                    approximate = true,
                    mapName = "${area}充电桩区",
                )
            }
        }
        // 同坐标去重偏移的计数表（参考站 `usedCoords`）
        val usedCoords = HashMap<String, Int>()
        val pois = filtered.mapIndexed { idx, s ->
            val label = trimSuffix(s.name)
            val resolved = resolveCenter(s, label, buildings, usedCoords, id)
            // MAP-09：参考端 badge 恒为 "${free}/${total}"（可为 "0/0"，`Home.tsx:218/233/261`）
            val badge = "${s.freePorts}/${s.totalPorts}"
            ChargerPoi(
                id = "poi-charger-$id-$idx-${s.id}",
                chargerKey = s.key,
                label = label,
                // 站级「空闲/总数」
                badge = badge,
                provider = s.provider,
                stationId = s.id,
                center = resolved.first,
                desc = "实时空闲 ${s.freePorts} / 共 ${s.totalPorts} 桩（${s.chargingPorts} 桩充电中，${deviceCount(s)} 台设备）。",
                approximate = resolved.second,
                // MAP-09：地图 POI 名称带「充电桩」后缀（chip 仍用 label 短名）
                mapName = "${trimSuffix(s.name)}充电桩",
            )
        }
        if (userLocation == null) return pois
        // `Home.tsx:412-423`：非 0 空闲优先 → 近似点排最后 → 直线距离升序
        return pois.sortedWith(
            compareBy<ChargerPoi> { p ->
                if (p.badge == null || !p.badge.startsWith("0/")) 0 else 1
            }.thenBy { p ->
                if (p.approximate) Double.POSITIVE_INFINITY
                else ChargeCore.haversineMeters(userLocation, p.center) ?: Double.POSITIVE_INFINITY
            },
        )
    }

    /**
     * MAP-06：设备台数。改为读聚合后的 [Station.deviceCount]（`ChargeRows.Row.deviceCount`
     * = 组内 stationIds.size），不再硬编码 1。
     */
    private fun deviceCount(s: Station): Int = s.deviceCount.coerceAtLeast(1)

    /**
     * 坐标解析（`Home.tsx:211-261`），返回 `(坐标, 是否近似兜底)`：
     *
     * 1. 实测标定坐标（按键归一后的名字）
     * 2. 后端真实坐标（GCJ-02 → WGS84）且落在当前校区内 → 直接落点
     * 3. 楼栋名匹配 → 楼栋中心
     * 4. 片区名包含（按 `areaCenters` 插入顺序）→ 片区中心
     * 5. 校区中心兜底；3/4/5 都标记 `approximate = true`（不参与测距）
     * 6. 与已用坐标重复时做环形偏移（仅对近似点）
     */
    private fun resolveCenter(
        station: Station,
        label: String,
        buildings: List<CampusMapData.Building>,
        usedCoords: MutableMap<String, Int>,
        campusId: String,
    ): Pair<Pair<Double, Double>, Boolean> {
        val normalized = CampusMapPois.normalizeStationName(label)
        // 1) 实测标定坐标（与参考站 `chargerCenters[row.name]` 一致）
        CampusMapPois.measuredChargerCenter(normalized, campusId)?.let { return it to false }

        // 2) 后端真实坐标（GCJ-02 → WGS84）且落在当前校区内
        val lat = station.latitude
        val lon = station.longitude
        if (lat != null && lon != null) {
            val backendCenter = ChargeCore.gcj02ToWgs84Coord(lon, lat)
            if (backendCenter != null && CampusMapPois.isCoordInCampus(backendCenter, campusId)) {
                return backendCenter to false
            }
        }

        // 3) 楼栋名匹配
        val matched = matchBuilding(normalized, buildings)
        val centers = CampusMapPois.areaCenters(campusId)
        var base: Pair<Double, Double> = matched?.center
            ?: centers[if (campusId == CampusMapPois.CAMPUS_XIYUAN) "西苑" else "开元"]
            ?: (112.415295 to 34.602624)
        // 4) 片区名包含
        if (matched == null) {
            for ((area, coords) in centers) {
                if (normalized.contains(area)) {
                    base = coords
                    break
                }
            }
        }
        // 5) 同坐标去重偏移（仅近似点；实测/后端坐标不偏移）
        return offsetIfDuplicate(base, usedCoords) to (matched == null)
    }

    /**
     * 楼栋名匹配：先精确，再双向包含，排除 `context` 背景建筑与空白名。
     */
    private fun matchBuilding(
        name: String,
        buildings: List<CampusMapData.Building>,
    ): CampusMapData.Building? {
        if (name.isBlank()) return null
        val candidates = buildings.filter { it.name.isNotBlank() && !it.context }
        candidates.firstOrNull { it.name == name }?.let { return it }
        candidates.firstOrNull { it.name == name + "号楼" }?.let { return it }
        candidates.firstOrNull { name.contains(it.name) }?.let { return it }
        candidates.firstOrNull { it.name.contains(name) }?.let { return it }
        return null
    }

    /**
     * 同坐标重复偏移（`Home.tsx:249-255`）：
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
     * 站点名归一（参考站 `charge-core.ts` 的 `displayName` 规则）：
     *
     * 先裁掉「充电桩 / 充电站 / 充电点」后缀，再按 `NAME_RULES` 归一（首个命中即返回）。
     * 例：`河科大开元校区乾园8充电桩` → `乾园8`；`河科大德园1` → `德园1`。
     */
    fun trimSuffix(name: String): String {
        val trimmed = name.trim()
        val withoutSuffix = when {
            trimmed.endsWith("充电桩") -> trimmed.removeSuffix("充电桩").trim()
            trimmed.endsWith("充电站") -> trimmed.removeSuffix("充电站").trim()
            trimmed.endsWith("充电点") -> trimmed.removeSuffix("充电点").trim()
            else -> trimmed
        }
        val named = NAME_RULES.firstOrNull { it.first.matches(withoutSuffix) }
            ?.let { (regex, format) -> regex.find(withoutSuffix)?.let { format(it) } }
        return (named ?: withoutSuffix).ifBlank { trimmed }
    }

    private val NAME_RULES: List<Pair<Regex, (MatchResult) -> String>> = listOf(
        Regex("^河科大开元校区(菁园|嘉园|乾园)(\\d+)$") to { m -> "${m.groupValues[1]}${m.groupValues[2]}号楼" },
        Regex("^河科大(德园)(\\d+)$") to { m -> "${m.groupValues[1]}${m.groupValues[2]}号楼" },
        Regex("^河科大(小北门)(大功率\\d+)$") to { m -> "${m.groupValues[1]}${m.groupValues[2]}" },
        Regex("^河科大开元校区(致远楼|文科\\d+号楼)(\\d*)$") to { m -> "${m.groupValues[1]}${m.groupValues[2]}" },
        Regex("^河科大(?:开元校区)?(.+)$") to { m -> m.groupValues[1] },
    )

    /**
     * 折叠态胶囊右侧的大数字 = **所有站点空闲口求和**。
     * 对照 `Home.tsx:957` 的 `badge: chargers ? String(chargers.free) : undefined`。
     */
    fun totalFree(sites: List<Station>): Int? =
        if (sites.isEmpty()) null else sites.sumOf { it.freePorts }
}
