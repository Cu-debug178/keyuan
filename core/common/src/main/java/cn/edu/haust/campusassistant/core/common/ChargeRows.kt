package cn.edu.haust.campusassistant.core.common

/**
 * 充电站点行聚合 —— 逐条翻译 `charge-core.ts` 的 `groupByStation`（v0.3.5）
 * 与 `ChargersPage.tsx` 的 `PortBarGrid` 设备分组口径。
 *
 * ## 为什么单独一层
 * 列表页 / 详情页 / 首页胶囊 / 小部件四处都要「把多台设备聚合成一栋楼」，
 * 且必须**跨端一致**（CONTRACT §4.4）：
 * - `totalPorts/freePorts/chargingPorts` 组内求和
 * - `maxElapsedMinutes` 组内取 **max**（null = 不知道，0 = 刚充，必须区分）
 * - `distanceMeters` 组内取 **min**
 * - ≥3 台有坐标时经纬度分别取**中位数**，否则取最近一台
 * - 排序：有空闲的在前，再按距离升序（无距离 999999）
 *
 * 抽成纯函数后，这五条都能在 JVM 上逐条断言（见 `ChargeRowsTest`）。
 */
object ChargeRows {

    /** 单台设备（后端 `/api/v1/stations` 的一个 item，对应 `StationItem`）。 */
    data class DeviceRow(
        val provider: String,
        val stationId: String,
        /** 后端原始站点名（详情查询必须用它） */
        val rawName: String,
        val areaId: String = "",
        val zone: String = "",
        val totalPorts: Int? = null,
        val freePorts: Int = 0,
        val chargingPorts: Int = 0,
        val maxElapsedMinutes: Int? = null,
        val distanceMeters: Double? = null,
        val lat: Double? = null,
        val lng: Double? = null,
        val connectors: List<ChargeCore.ConnectorRef> = emptyList(),
        /** 第三方小程序跳转（`jump.name` / `jump.appId`） */
        val jumpName: String? = null,
        val jumpAppId: String? = null,
        val online: Boolean = false,
    )

    /** 聚合后的一栋楼（对应 `StationRow`）。 */
    data class Row(
        /** `provider|name|areaId` —— 与后端 `favKey` 完全一致 */
        val key: String,
        val provider: String,
        val providerName: String,
        /** 展示短名（`乾园8号楼`） */
        val name: String,
        /** 后端原始名（`/api/v1/site` 查询用） */
        val rawName: String,
        val areaId: String,
        val zone: String?,
        val zoneLabel: String?,
        val stationIds: List<String>,
        val deviceCount: Int,
        val totalPorts: Int,
        val freePorts: Int,
        val chargingPorts: Int,
        val maxElapsedMinutes: Int?,
        val distanceMeters: Double?,
        val lat: Double?,
        val lng: Double?,
        val connectors: List<ChargeCore.ConnectorRef>,
        val jumpName: String?,
        val jumpAppId: String?,
        val online: Boolean,
        val full: Boolean,
    ) {
        /** 占用百分比（0~100，满载按 100，total 为 0 时 0）。 */
        val occupancyPercent: Int
            get() = ChargeCore.occupancyPercent(totalPorts, freePorts)

        /** 占用率文案（`未接入插口数据` / `N% 紧张占用` / 满载真实文案）。 */
        val occupancyText: String
            get() = when {
                totalPorts <= 0 -> ChargeCore.occupancyLabel(0, 0)
                freePorts <= 0 -> ChargeCore.fullStationHint(maxElapsedMinutes)
                else -> ChargeCore.occupancyLabel(totalPorts, freePorts)
            }

        /** 距离文案（`距离未知` / `120 m` / `1.2 km`）。 */
        val distanceText: String get() = ChargeCore.distanceLabel(distanceMeters)
    }

    /**
     * 聚合（`groupByStation`）。
     *
     * @param items 后端返回的设备列表（每台设备一行）
     */
    fun group(items: List<DeviceRow>): List<Row> {
        val groups = LinkedHashMap<String, MutableGroup>()
        for (item in items) {
            if (item.provider.isEmpty()) continue
            // JS: String(item.name || item.stationId || '').trim() —— 仅空串回退，纯空白保留为空名
            val name = item.rawName.ifEmpty { item.stationId }.trim()
            val areaId = item.areaId
            val key = "${item.provider}|$name|$areaId"
            val group = groups.getOrPut(key) { MutableGroup(item.provider, name, areaId) }
            group.stationIds.add(item.stationId)
            group.totalPorts += item.totalPorts ?: 0
            group.freePorts += item.freePorts
            group.chargingPorts += item.chargingPorts
            if (item.zone.isNotBlank()) group.zones.add(item.zone)
            if (item.online) group.online = true
            if (group.jumpName.isNullOrEmpty() && group.jumpAppId.isNullOrEmpty() &&
                (!item.jumpName.isNullOrEmpty() || !item.jumpAppId.isNullOrEmpty())) {
                group.jumpName = item.jumpName
                group.jumpAppId = item.jumpAppId
            }
            item.maxElapsedMinutes?.let { elapsed ->
                group.maxElapsed = group.maxElapsed?.let { maxOf(it, elapsed) } ?: elapsed
            }
            val distance = item.distanceMeters?.takeIf { it.isFinite() }
            distance?.let {
                group.distance = group.distance?.let { minOf(it, distance) } ?: distance
            }
            val lat = item.lat?.takeIf { it.isFinite() }
            val lng = item.lng?.takeIf { it.isFinite() }
            if (lat != null && lng != null) {
                group.coords.add(Coordinate(lat, lng, distance))
            }
            for (c in item.connectors) {
                // 插口带所属设备，绝不丢设备归属（ChargersPage 按设备分组渲染）
                group.connectors.add(c.copy(stationId = item.stationId))
            }
        }

        val rows = ArrayList<Row>(groups.size)
        for (group in groups.values) {
            val (lat, lng) = resolveCoordinate(group.coords)
            val zones = group.zones
            val total = group.totalPorts
            val free = group.freePorts
            rows.add(
                Row(
                    key = "${group.provider}|${group.name}|${group.areaId}",
                    provider = group.provider,
                    providerName = ChargeCore.providerLabel(group.provider),
                    name = ChargeCore.displayName(group.name),
                    rawName = group.name,
                    areaId = group.areaId,
                    zone = if (zones.size == 1) zones.first() else null,
                    zoneLabel = if (zones.size == 1) ChargeCore.zoneLabel(zones.first()) else null,
                    stationIds = group.stationIds.toList(),
                    deviceCount = group.stationIds.size,
                    totalPorts = total,
                    freePorts = free,
                    chargingPorts = group.chargingPorts,
                    maxElapsedMinutes = group.maxElapsed,
                    distanceMeters = group.distance,
                    lat = lat?.let { round6(it) },
                    lng = lng?.let { round6(it) },
                    connectors = group.connectors.toList(),
                    jumpName = group.jumpName,
                    jumpAppId = group.jumpAppId,
                    online = group.online,
                    full = ChargeCore.isFull(total, free),
                ),
            )
        }
        return sort(rows, ChargeCore.SortMode.DISTANCE)
    }

    /**
     * 坐标解析（CONTRACT §4.4）：
     * - ≥3 台有坐标 → 经纬度分别取中位数（防单台离群点把整栋楼拉偏）
     * - 1~2 台 → 取距离最近的一台
     * - 0 台 → null（不编造）
     */
    private fun resolveCoordinate(coords: List<Coordinate>): Pair<Double?, Double?> {
        if (coords.isEmpty()) return null to null
        if (coords.size >= 3) {
            return median(coords.map { it.lat }) to median(coords.map { it.lng })
        }
        val nearest = coords.minByOrNull { it.distance ?: ChargeCore.UNKNOWN_DISTANCE }!!
        return nearest.lat to nearest.lng
    }

    private fun median(values: List<Double>): Double {
        val sorted = values.sorted()
        val mid = sorted.size / 2
        return if (sorted.size % 2 == 1) sorted[mid] else (sorted[mid - 1] + sorted[mid]) / 2
    }

    private fun round6(v: Double): Double = Math.round(v * 1e6) / 1e6

    private data class Coordinate(val lat: Double, val lng: Double, val distance: Double?)

    private class MutableGroup(val provider: String, val name: String, val areaId: String) {
        val zones = LinkedHashSet<String>()
        val stationIds = ArrayList<String>()
        var totalPorts = 0
        var freePorts = 0
        var chargingPorts = 0
        var maxElapsed: Int? = null
        var distance: Double? = null
        val coords = ArrayList<Coordinate>()
        val connectors = ArrayList<ChargeCore.ConnectorRef>()
        var jumpName: String? = null
        var jumpAppId: String? = null
        var online = false
    }

    /** 排序（`sortRows`），口径见 [ChargeCore.sortRows]。 */
    fun sort(rows: List<Row>, mode: ChargeCore.SortMode): List<Row> = ChargeCore.sortRows(
        rows = rows,
        mode = mode,
        freeOf = { it.freePorts },
        distanceOf = { it.distanceMeters },
        maxElapsedOf = { it.maxElapsedMinutes },
        nameOf = { it.name },
    )

    /**
     * 设备分组：详情页按「每台设备一张卡」渲染（`ChargersPage.tsx` 的 `cc-device-card`）。
     *
     * 与参考 `PortBarGrid` 一一对应：
     * - `total = device.totalPorts ?? connectors.length`
     * - `free = connectors.count { AVAILABLE }`
     * - 徽标：`free>0 → N/M 空闲`；`M>0 → 已满`；否则 `无口`
     */
    data class DeviceGroup(
        val stationId: String,
        val zone: String?,
        val totalPorts: Int,
        val connectors: List<ChargeCore.ConnectorRef>,
    ) {
        /** 该设备的空闲口数（以插口实时状态为准）。 */
        val free: Int get() = connectors.count { it.status == "AVAILABLE" }

        /** 充电中的口数。 */
        val chargingCount: Int get() = connectors.count { it.status == "CHARGING" }

        /** 设备卡右上角徽标。 */
        val badge: String
            get() = when {
                free > 0 -> "$free/$totalPorts 空闲"
                totalPorts > 0 -> "已满"
                else -> "无口"
            }

        /** 该设备最久充电口（设备卡底部「已充 X · 预计最多剩 Y」）。 */
        fun longest(nowMillis: Long = System.currentTimeMillis()): ChargeCore.ChargeDescription? =
            ChargeCore.deviceLongestCharging(connectors, nowMillis)

        /** 推荐空闲口原号（无空闲返回空串）。 */
        fun recommend(): String = ChargeCore.recommendPort(connectors)

        /** 设备卡底部时长文案（`PortBarGrid` 的 `cc-device-time`）。 */
        fun footText(nowMillis: Long = System.currentTimeMillis()): String {
            val longest = longest(nowMillis)
            return when {
                longest != null -> if (longest.overtime) {
                    "已充 ${longest.elapsed}（已超过 12 小时）"
                } else {
                    "已充 ${longest.elapsed} · 预计最多剩 ${longest.remaining}"
                }
                chargingCount > 0 -> "$chargingCount 个端口充电中"
                else -> "全部空闲"
            }
        }
    }

    /**
     * 把站点详情里的设备拆成「每台设备一个分组」（`DetailView` 的 `devicesWithPorts`）。
     * 只保留有插口明细的设备；每台设备保留自己的 `connectors`，**不拍平**。
     */
    fun deviceGroups(devices: List<DeviceRow>): List<DeviceGroup> = devices
        .filter { it.connectors.isNotEmpty() }
        .map { d ->
            DeviceGroup(
                stationId = d.stationId,
                zone = d.zone.takeIf { it.isNotBlank() },
                totalPorts = d.totalPorts ?: d.connectors.size,
                connectors = d.connectors,
            )
        }

    /** 方位筛选（`hasDualZone` 时才有「全部 / 北侧区 / 南侧区」）。 */
    fun hasDualZone(groups: List<DeviceGroup>): Boolean =
        groups.any { it.zone == "north" } && groups.any { it.zone == "south" }

    /** 与参考 `visibleDevices` 完全一致：北区包含无方位设备，南区只保留 south。 */
    fun filterZone(groups: List<DeviceGroup>, tab: String): List<DeviceGroup> = when (tab) {
        "north" -> groups.filter { it.zone == null || it.zone == "north" }
        "south" -> groups.filter { it.zone == "south" }
        else -> groups
    }

    /** 站点详情是否有任意插口明细（决定是否渲染插口网格 / 图例）。 */
    fun hasConnectors(devices: List<DeviceRow>): Boolean =
        devices.any { it.connectors.isNotEmpty() }
}
