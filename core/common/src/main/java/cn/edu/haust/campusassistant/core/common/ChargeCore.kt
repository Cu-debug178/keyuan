package cn.edu.haust.campusassistant.core.common

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.asin
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.round
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * 充电桩核心纯函数 —— 逐条翻译 `apps/web/src/android/lib/charge-core.ts`（v0.3.5）。
 *
 * ## 为什么放在 `core:common`
 * 这一层是**跨端一致性的唯一数值真源**：12 小时封顶口径、满载判定、占用率文案、
 * 距离格式化、GCJ-02 → WGS-84 纠偏。它必须能被 JVM 单测直接守住
 * （没有 Android / Compose 依赖），也必须是 UI 与后台轮询共用的同一份实现。
 *
 * ## 业务红线出处
 * - 插口原号：`campus-docs/CONTRACT.md` §4.1（**不补零、不递增**，原样展示）
 * - 12 小时：§4.2（后端不截断，文案一律「预计最多」）
 * - 满载判定：§4.3（`freePorts == 0`，`totalPorts == 0` 是离线不是满载）
 * - 主键：§4.5
 * - 坐标：§4.6（后端已 BD09 → GCJ02，客户端需 GCJ02 → WGS84）
 */
object ChargeCore {

    /** 后端不截断真实时长；前端进度条与文案按 12 小时封顶（CONTRACT §4.2）。 */
    const val CAP_MINUTES = 720

    /** 无距离时排序用的哨兵值（CONTRACT §4.4：无距离视为 999999）。 */
    const val UNKNOWN_DISTANCE = 999999.0

    // ── 平台与命名 ──────────────────────────────────────────────────────

    private val PROVIDER_LABELS = mapOf(
        "zzsx" to "双新电器",
        "cdz" to "充电桩平台",
        "leyaoyao" to "乐摇摇",
        "isfdz" to "大功率快充",
    )

    /** 后端 alertProviderDisplay 的权威中文名（internal/api/alert_handlers.go）；与原仓一致，未登记的 provider 原样展示。 */
    fun providerLabel(provider: String): String =
        PROVIDER_LABELS[provider] ?: provider.ifEmpty { "未知平台" }

    /**
     * 楼栋展示名：把后端原始名规范成用户看得懂的短名。
     *
     * 规则移植自原 `rules-chargers.ts` 的 `name_rules`（不改语义）：
     * `河科大开元校区乾园8` → `乾园8号楼`；`河科大德园1` → `德园1号楼`。
     */
    fun displayName(rawName: String): String {
        val name = rawName.trim()
        if (name.isEmpty()) return "未知点位"
        for ((re, format) in NAME_RULES) {
            val m = re.find(name) ?: continue
            return format(m)
        }
        return name
    }

    private val NAME_RULES: List<Pair<Regex, (MatchResult) -> String>> = listOf(
        Regex("^河科大开元校区(菁园|嘉园|乾园)(\\d+)$") to { m ->
            "${m.groupValues[1]}${m.groupValues[2]}号楼"
        },
        Regex("^河科大(德园)(\\d+)$") to { m -> "${m.groupValues[1]}${m.groupValues[2]}号楼" },
        Regex("^河科大(小北门)(大功率\\d+)$") to { m -> "${m.groupValues[1]}${m.groupValues[2]}" },
        Regex("^河科大开元校区(致远楼|文科\\d+号楼)(\\d*)$") to { m ->
            "${m.groupValues[1]}${m.groupValues[2]}"
        },
        Regex("^河科大(?:开元校区)?(.+)$") to { m -> m.groupValues[1] },
    )

    fun zoneLabel(zone: String?): String? = when (zone?.lowercase()) {
        "north" -> "北区"
        "south" -> "南区"
        else -> null
    }

    // ── 主键（CONTRACT §4.5）────────────────────────────────────────────

    /** `favKey = provider|name|areaId`，空串视为无效。 */
    fun favKeyOf(provider: String, name: String, areaId: String?): String {
        if (provider.isEmpty() || name.isEmpty()) return ""
        return "$provider|$name|${areaId.orEmpty()}"
    }

    fun isValidFavKey(key: String): Boolean {
        if (key.isEmpty() || key.length > 255) return false
        val parts = key.split('|')
        if (parts.size < 3) return false
        return parts[0].isNotEmpty() && parts[1].isNotEmpty()
    }

    /** `portKey = provider|port|stationId|connectorId`（跨端端口主键）。 */
    fun portKeyOf(provider: String, stationId: String, connectorId: String): String {
        if (provider.isEmpty() || stationId.isEmpty() || connectorId.isEmpty()) return ""
        return "$provider|port|$stationId|$connectorId"
    }

    /** 后端提醒接口的端口 Key 格式：`port:provider:stationId:connectorId`。 */
    fun notifyPortKeyOf(provider: String, stationId: String, connectorId: String): String {
        if (provider.isEmpty() || stationId.isEmpty() || connectorId.isEmpty()) return ""
        return "port:$provider:$stationId:$connectorId"
    }

    /**
     * 插口编号展示 —— **原样返回，不补零、不递增**。
     *
     * 与 `charge-core.ts` 的 `pinLabel` 逐字一致：`"0"` 仍是 `"0"`，`"01"` 仍是 `"01"`，
     * `"1"` 仍是 `"1"`。`null` / 空串显示 `—`。
     */
    fun pinLabel(connectorId: String?): String =
        if (connectorId.isNullOrEmpty()) "—" else connectorId

    // ── 站点插口展开 ────────────────────────────────────────────────────

    /** 单台设备的插口展开结果。 */
    data class SitePorts(
        val connectors: List<ConnectorRef>,
        /** 缺口明细的提示文案（空串表示全部设备都有插口明细） */
        val notice: String,
        val deviceCount: Int,
        val missingDeviceCount: Int,
    )

    /** 带所属设备 id 的插口引用。 */
    data class ConnectorRef(
        val stationId: String,
        val connectorId: String,
        val status: String,
        val elapsedMinutes: Int?,
        val power: Double?,
        val chargingSince: String? = null,
    )

    /**
     * 把站点详情里的多台设备插口摊平（插口仍带自己的 `stationId`，**不丢设备归属**）。
     *
     * 对应 `sitePorts()`：缺插口明细的设备只计入 `missingDeviceCount`，
     * 并按参考站文案给出「请以现场设备指示灯为准」的说明。
     */
    fun sitePorts(
        devices: List<DevicePorts>,
        freePorts: Int?,
        totalPorts: Int?,
    ): SitePorts {
        val connectors = ArrayList<ConnectorRef>()
        var missing = 0
        for (device in devices) {
            if (device.connectors.isEmpty()) missing++
            for (c in device.connectors) {
                connectors.add(c.copy(stationId = device.stationId))
            }
        }
        val summary = "站级数据 · 空闲 ${freePorts ?: "未知"} / 总端口 ${totalPorts ?: "未知"}"
        val notice = when {
            connectors.isEmpty() ->
                "$summary。该站未提供插口明细，请以现场设备指示灯为准。"
            missing > 0 ->
                "$summary。另有 $missing 台设备未提供插口明细，请以现场设备指示灯为准。"
            else -> ""
        }
        return SitePorts(connectors, notice, devices.size, missing)
    }

    /** 单台设备的插口集合（与 `sitePorts` 的输入对齐）。 */
    data class DevicePorts(
        val stationId: String,
        val zone: String? = null,
        val totalPorts: Int? = null,
        val connectors: List<ConnectorRef> = emptyList(),
    )

    // ── 时长与进度（CONTRACT §4.2）──────────────────────────────────────

    /** 进度条宽度百分比：忽略负值，按 720 分钟封顶。 */
    fun capProgress(elapsedMinutes: Int?): Float {
        if (elapsedMinutes == null || elapsedMinutes <= 0) return 0f
        return (min(elapsedMinutes, CAP_MINUTES).toFloat() / CAP_MINUTES) * 100f
    }

    private fun durationText(minutes: Int): String {
        if (minutes < 60) return "$minutes 分钟"
        val hours = minutes / 60
        val rest = minutes % 60
        return if (rest != 0) "$hours 小时 $rest 分钟" else "$hours 小时"
    }

    /** 单插口三段式时长口径。 */
    data class ChargeDescription(
        /** 真实已充分钟（不封顶）；未知时为 null。 */
        val minutes: Int?,
        /** 封顶 12 小时的进度百分比（0~100）。 */
        val percent: Int,
        val overtime: Boolean,
        val elapsed: String,
        /** 预计最多剩余时长；未知或超时时为空串。 */
        val remaining: String,
        /** 副文案：始终「预计最多」口径，绝不编造承诺。 */
        val sub: String,
    )

    /**
     * 解析 ISO-8601 起充时刻（`connector.chargingSince`，如 `2026-12-14T08:00:00+08:00`）。
     *
     * 对应参考端 `charge-core.ts:207-209` 的 `Date.parse(connector.chargingSince)`：
     * 解析失败或空串返回 null，**绝不编造**起充时刻。
     */
    fun parseChargingSinceMillis(iso: String?): Long? {
        val raw = iso?.trim().orEmpty()
        if (raw.isEmpty()) return null
        return runCatching { java.time.OffsetDateTime.parse(raw).toInstant().toEpochMilli() }.getOrNull()
    }

    /**
     * 起充参考的 HH:mm 文案（`PortDetailView` 的 `formatClock(connector.chargingSince)`）。
     * 无起充时刻 / 解析失败返回空串，由调用方回退显示状态名 +「以现场设备指示灯为准」。
     */
    fun chargingSinceClock(iso: String?): String {
        val raw = iso?.trim().orEmpty()
        if (raw.isEmpty()) return ""
        return runCatching {
            val t = java.time.OffsetDateTime.parse(raw).toLocalTime()
            String.format(java.util.Locale.US, "%02d:%02d", t.hour, t.minute)
        }.getOrElse { "" }
    }

    /**
     * 单插口时长口径（对齐小程序 `chargeTime.js` 与 CONTRACT §4.2）。
     *
     * @param elapsedMinutes 后端给的已充分钟；null 时回退 `chargingSince` 推算
     * @param chargingSinceMillis 起充时刻（epoch millis）；仅在 elapsedMinutes 为 null 时使用
     * @param nowMillis 当前时刻
     */
    fun describeCharge(
        elapsedMinutes: Int?,
        chargingSinceMillis: Long? = null,
        nowMillis: Long = System.currentTimeMillis(),
    ): ChargeDescription {
        val raw = when {
            elapsedMinutes != null && elapsedMinutes >= 0 -> elapsedMinutes
            chargingSinceMillis != null ->
                max(0L, (nowMillis - chargingSinceMillis) / 60_000L).toInt()
            else -> null
        }
        if (raw == null) {
            return ChargeDescription(
                minutes = null,
                percent = 0,
                overtime = false,
                elapsed = "时长未知",
                remaining = "",
                sub = "预计最多充 12 小时",
            )
        }
        val overtime = raw > CAP_MINUTES
        val remain = max(0, CAP_MINUTES - raw)
        val percent = min(100, ((min(raw, CAP_MINUTES).toFloat() / CAP_MINUTES) * 100).roundToInt())
        return ChargeDescription(
            minutes = raw,
            percent = percent,
            overtime = overtime,
            elapsed = durationText(raw),
            remaining = if (overtime) "" else durationText(remain),
            sub = if (overtime) "已超过预计的 12 小时" else "预计最多剩余 ${durationText(remain)}",
        )
    }

    /** 找出单台设备上充电最久的插口（设备卡底部「最快释放」参考）。 */
    fun deviceLongestCharging(
        connectors: List<ConnectorRef>,
        nowMillis: Long = System.currentTimeMillis(),
    ): ChargeDescription? {
        var best: ChargeDescription? = null
        for (c in connectors) {
            if (c.status != "CHARGING") continue
            // 参考端 `deviceLongestCharging` 把整个 connector 传给 describeCharge：
            // elapsedMinutes 缺失时同样回退 chargingSince（`charge-core.ts:241`）。
            val desc = describeCharge(
                c.elapsedMinutes,
                chargingSinceMillis = parseChargingSinceMillis(c.chargingSince),
                nowMillis = nowMillis,
            )
            val m = desc.minutes ?: continue
            if (m <= 0) continue
            if (best == null || m > (best.minutes ?: -1)) best = desc
        }
        return best
    }

    /** 单台设备推荐的第一个空闲插口原号（无空闲返回空串）。 */
    fun recommendPort(connectors: List<ConnectorRef>): String {
        for (c in connectors) {
            if (c.status == "AVAILABLE") return pinLabel(c.connectorId)
        }
        return ""
    }

    /** 满载站点真实文案（对齐小程序 `occupancy.js`，绝不编造排队分钟数）。 */
    fun fullStationHint(maxElapsedMinutes: Int?): String {
        if (maxElapsedMinutes == null || maxElapsedMinutes < 0) return "已满 · 无空闲口"
        val m = maxElapsedMinutes
        if (m == 0) return "有插口刚起充 · 预计最多再 12 小时"
        if (m > CAP_MINUTES) return "最久已充 ${durationText(m)}（已超过 12 小时）"
        val remain = max(0, CAP_MINUTES - m)
        if (remain <= 0) return "有插口已充 12 小时 · 预计最多充 12 小时"
        return "最久已充 ${durationText(m)} · 预计最多再 ${durationText(remain)}"
    }

    /** 站点占用百分比（0~100）；满载按 100 计，totalPorts=0 返回 0。 */
    fun occupancyPercent(totalPorts: Int, freePorts: Int): Int {
        if (totalPorts <= 0) return 0
        if (freePorts <= 0) return 100
        return max(0, min(100, (((totalPorts - freePorts).toDouble() / totalPorts) * 100).roundToInt()))
    }

    /**
     * 充电时长文案（CONTRACT §4.2）。
     *
     * 未超过 12 小时：「已充 X · 预计最多充 12 小时」；
     * 超过 12 小时：照实显示真实时长并明确「已超过 12 小时」。
     */
    fun elapsedLabel(elapsedMinutes: Int?): String {
        if (elapsedMinutes == null || elapsedMinutes < 0) return "充电时长未知"
        return if (elapsedMinutes > CAP_MINUTES) {
            "已充 ${durationText(elapsedMinutes)}（已超过 12 小时）"
        } else {
            "已充 ${durationText(elapsedMinutes)} · 预计最多充 12 小时"
        }
    }

    /** 满载判定：空闲口数 = 0；总口数 = 0 属于离线/未接入（CONTRACT §4.3）。 */
    fun isFull(totalPorts: Int, freePorts: Int): Boolean = totalPorts > 0 && freePorts == 0

    /** 占用率文案（CONTRACT §4.3）。 */
    fun occupancyLabel(totalPorts: Int, freePorts: Int): String {
        if (totalPorts <= 0) return "未接入插口数据"
        if (freePorts == 0) return "已满 · 无空闲口"
        val occupancy = max(0, min(100, (((totalPorts - freePorts).toDouble() / totalPorts) * 100).roundToInt()))
        return when {
            occupancy >= 90 -> "$occupancy% 紧张占用"
            occupancy < 60 -> "车位极充裕 · 推荐前往"
            else -> "$occupancy% 占用"
        }
    }

    // ── 距离（CONTRACT §4.6）────────────────────────────────────────────

    /** 距离展示：null 时显示「距离未知」，禁止编造。 */
    fun distanceLabel(distanceMeters: Double?): String {
        if (distanceMeters == null || !distanceMeters.isFinite() || distanceMeters < 0) return "距离未知"
        return if (distanceMeters < 1000) {
            "${distanceMeters.roundToInt()} m"
        } else {
            String.format(java.util.Locale.US, "%.1f km", distanceMeters / 1000)
        }
    }

    /** 步行参考分钟文案（按 ~75 m/min 估算，仅 ≤3 km；无距离返回空串）。 */
    fun walkingHint(distanceMeters: Double?): String {
        if (distanceMeters == null || !distanceMeters.isFinite() || distanceMeters < 0) return ""
        if (distanceMeters > 3000) return ""
        val mins = max(1, (distanceMeters / 75).roundToInt())
        return "步行约 $mins 分钟"
    }

    /** 计算两个 WGS-84 坐标 `(经度, 纬度)` 间的球面直线距离（米）；无效输入返回 null。 */
    fun haversineMeters(
        from: Pair<Double, Double>?,
        to: Pair<Double, Double>?,
    ): Double? {
        if (from == null || to == null) return null
        val (lng1, lat1) = from
        val (lng2, lat2) = to
        if (!lng1.isFinite() || !lat1.isFinite() || !lng2.isFinite() || !lat2.isFinite()) return null
        if (abs(lat1) > 90 || abs(lat2) > 90 || abs(lng1) > 180 || abs(lng2) > 180) return null
        val p1 = Math.toRadians(lat1)
        val p2 = Math.toRadians(lat2)
        val dp = Math.toRadians(lat2 - lat1)
        val dl = Math.toRadians(lng2 - lng1)
        val h = sin(dp / 2).pow(2) + cos(p1) * cos(p2) * sin(dl / 2).pow(2)
        return round(2 * 6_371_000.0 * asin(min(1.0, sqrt(h))))
    }

    // ── 坐标纠偏（GCJ-02 → WGS-84）──────────────────────────────────────

    /**
     * 将后端返回的 GCJ-02（高德/腾讯/微信）坐标转换为 WGS-84（与矢量地图和系统 GPS 一致）。
     * 越界或无效坐标返回 null，不伪造坐标。
     */
    fun gcj02ToWgs84Coord(lng: Double?, lat: Double?): Pair<Double, Double>? {
        if (lng == null || lat == null) return null
        if (!lng.isFinite() || !lat.isFinite()) return null
        if (abs(lng) < 0.001 && abs(lat) < 0.001) return null
        if (abs(lat) > 90 || abs(lng) > 180) return null
        // 境外不做 GCJ-02 纠偏，原样返回
        if (lng < 72.004 || lng > 137.8347 || lat < 0.8293 || lat > 55.8271) {
            return round6(lng) to round6(lat)
        }
        val a = 6378245.0
        val ee = 0.00669342162296594323
        val x = lng - 105.0
        val y = lat - 35.0
        var dLat = -100.0 + 2.0 * x + 3.0 * y + 0.2 * y * y + 0.1 * x * y + 0.2 * sqrt(abs(x))
        dLat += ((20.0 * sin(6.0 * x * PI) + 20.0 * sin(2.0 * x * PI)) * 2.0) / 3.0
        dLat += ((20.0 * sin(y * PI) + 40.0 * sin((y / 3.0) * PI)) * 2.0) / 3.0
        dLat += ((160.0 * sin((y / 12.0) * PI) + 320.0 * sin((y * PI) / 30.0)) * 2.0) / 3.0

        var dLng = 300.0 + x + 2.0 * y + 0.1 * x * x + 0.1 * x * y + 0.1 * sqrt(abs(x))
        dLng += ((20.0 * sin(6.0 * x * PI) + 20.0 * sin(2.0 * x * PI)) * 2.0) / 3.0
        dLng += ((20.0 * sin(x * PI) + 40.0 * sin((x / 3.0) * PI)) * 2.0) / 3.0
        dLng += ((150.0 * sin((x / 12.0) * PI) + 300.0 * sin((x / 30.0) * PI)) * 2.0) / 3.0

        val radLat = Math.toRadians(lat)
        var magic = sin(radLat)
        magic = 1 - ee * magic * magic
        val sqrtMagic = sqrt(magic)
        dLat = (dLat * 180.0) / (((a * (1 - ee)) / (magic * sqrtMagic)) * PI)
        dLng = (dLng * 180.0) / ((a / sqrtMagic) * cos(radLat) * PI)
        return round6(lng - dLng) to round6(lat - dLat)
    }

    /**
     * 解析站点在 WGS-84 矢量地图上的真实坐标：
     * 1. 优先使用矢量图实测校准点（`calibrated[name]`）；
     * 2. 否则将后端 GCJ-02 经纬度纠偏为 WGS-84；
     * 3. 无坐标返回 null，绝不伪造。
     */
    fun resolveStationCoord(
        name: String?,
        lng: Double?,
        lat: Double?,
        calibrated: Map<String, Pair<Double, Double>> = emptyMap(),
    ): Pair<Double, Double>? {
        val key = name?.trim().orEmpty()
        if (key.isNotEmpty()) {
            calibrated[key]?.let { (lo, la) ->
                if (lo.isFinite() && la.isFinite()) return lo to la
            }
        }
        return gcj02ToWgs84Coord(lng, lat)
    }

    private fun round6(v: Double): Double = round(v * 1e6) / 1e6
    private fun roundToLong(v: Double): Long = round(v).toLong()

    // ── 状态统计与排序 ──────────────────────────────────────────────────

    /** 各状态插口计数（保持固定顺序，UI 图例需要）。 */
    fun countByStatus(connectors: List<ConnectorRef>): Map<String, Int> {
        val out = linkedMapOf(
            "AVAILABLE" to 0, "CHARGING" to 0, "OFFLINE" to 0, "FAULT" to 0, "UNKNOWN" to 0,
        )
        for (c in connectors) {
            val status = c.status.ifBlank { "UNKNOWN" }
            if (out.containsKey(status)) out[status] = (out[status] ?: 0) + 1
        }
        return out
    }

    /** 排序模式（对应 `SortMode`）。 */
    enum class SortMode { DISTANCE, FREE, ELAPSED }

    /**
     * 行排序（`sortRows`）：
     * - `FREE`：空闲口降序 → 距离升序 → 名称
     * - `ELAPSED`：最长已充降序 → 有空闲优先 → 距离升序
     * - `DISTANCE`：有空闲优先 → 距离升序 → 名称
     */
    fun <T> sortRows(
        rows: List<T>,
        mode: SortMode,
        freeOf: (T) -> Int,
        distanceOf: (T) -> Double?,
        maxElapsedOf: (T) -> Int?,
        nameOf: (T) -> String,
    ): List<T> {
        val byFreeFirst: Comparator<T> = compareByDescending { freeOf(it) > 0 }
        val byDistance: Comparator<T> =
            compareBy { distanceOf(it) ?: UNKNOWN_DISTANCE }
        val collator = java.text.Collator.getInstance()
        val byName: Comparator<T> = Comparator { a, b -> collator.compare(nameOf(a), nameOf(b)) }
        return when (mode) {
            SortMode.FREE -> rows.sortedWith(
                compareByDescending<T> { freeOf(it) }.then(byDistance).then(byName),
            )
            SortMode.ELAPSED -> rows.sortedWith(
                compareByDescending<T> { maxElapsedOf(it) ?: -1 }
                    .then(byFreeFirst)
                    .then(byDistance),
            )
            SortMode.DISTANCE -> rows.sortedWith(byFreeFirst.then(byDistance).then(byName))
        }
    }

    /** 状态色（CONTRACT §3.0.1）。 */
    val STATUS_COLORS: Map<String, String> = mapOf(
        "AVAILABLE" to "#34C759",
        "CHARGING" to "#FF9500",
        "FAULT" to "#FF3B30",
        "OFFLINE" to "#8E8E93",
        "UNKNOWN" to "#AEAEB2",
    )

    /** 状态中文名。 */
    val STATUS_LABELS: Map<String, String> = mapOf(
        "AVAILABLE" to "空闲",
        "CHARGING" to "充电中",
        "FAULT" to "故障",
        "OFFLINE" to "离线",
        "UNKNOWN" to "未知",
    )

    /** 兜底：把任意字符串映射成已知状态（未知值一律 UNKNOWN）。 */
    fun normalizeStatus(status: String?): String {
        val s = status?.uppercase().orEmpty()
        return if (STATUS_LABELS.containsKey(s)) s else "UNKNOWN"
    }

    /** 楼层/序号解析：`ClassroomParser.extractFloor` 的充电端等价物用不到，保持私有不开放。 */
    @Suppress("unused")
    private fun unusedFloor(minutes: Int): Int = floor(minutes / 60.0).toInt()
}
