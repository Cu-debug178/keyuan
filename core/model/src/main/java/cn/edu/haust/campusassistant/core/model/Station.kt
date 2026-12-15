package cn.edu.haust.campusassistant.core.model

/** 插口状态 —— 契约 §3.3 */
enum class PortStatus { AVAILABLE, CHARGING, FAULT, OFFLINE, UNKNOWN }

/**
 * 单个插口。
 *
 * ⚠️ [connectorId] **必须是平台原始 ID**（契约 §4.1）。
 * 平台返回值里可能缺号（1 号口坏了就不返回），一旦按下标重排，
 * 用户看到的「05 号空闲」实际是「06 号」—— 会白跑一趟。
 *
 * 展示时用 [displayNo]，它只补零、不改变数值。
 */
data class Connector(
    /** 平台原始插口编号，禁止 +1、禁止按下标重排 */
    val connectorId: String,
    val status: PortStatus,
    /** 已充分钟数。后端存储真实值，不做 12 小时截断（契约 §4.2） */
    val elapsedMinutes: Int? = null,
    val power: Double? = null,
) {
    /**
     * 展示用编号：两位补零。
     * 平台给 "5" 显示 "05"；给 "05" 原样显示；给 "A" 原样显示。
     * **绝不 +1**。
     */
    val displayNo: String
        get() {
            val n = connectorId.toIntOrNull() ?: return connectorId
            return n.toString().padStart(2, '0')
        }
}

/**
 * 站点（聚合后的一栋楼/一个车棚）。
 */
data class Station(
    val id: String,
    val provider: String,
    val name: String,
    val areaId: String = "",
    val totalPorts: Int,
    val freePorts: Int,
    val chargingPorts: Int,
    /** 组内最大已充分钟数。null = 不知道；0 = 刚充（必须区分） */
    val maxElapsedMinutes: Int? = null,
    val distanceMeters: Double? = null,
    val latitude: Double? = null,
    val longitude: Double? = null,
    val connectors: List<Connector> = emptyList(),
    val zone:String = "",
    val operator:String = "",
    /** MAP-06：聚合组内的设备台数（`ChargeRows.Row.deviceCount` = stationIds.size）。0 = 未知。 */
    val deviceCount: Int = 0,
) {
    /**
     * 满载判定 —— 契约 §4.3。
     *
     * 用「空闲口数 = 0」，**不是** 占用率 100%。原因：有口是 OFFLINE/FAULT 时，
     * chargingPorts/totalPorts 算不出 100%，但这些站同样一个空位都没有。
     * totalPorts = 0 是「离线/未接入」，不是满载。
     */
    val isFull: Boolean
        get() = totalPorts > 0 && freePorts == 0

    /** 离线 / 未接入 */
    val isOffline: Boolean
        get() = totalPorts == 0

    val occupancyPercent: Int
        get() = if (totalPorts <= 0) 0 else (totalPorts - freePorts) * 100 / totalPorts
}

/**
 * 跨端数据主键 —— 契约 §4.5。
 *
 * favKey = provider + '|' + name + '|' + areaId
 * 必须与后端 cc_favorite.fav_key 完全一致，否则收藏对不上。
 */
fun favKey(provider: String, name: String, areaId: String): String =
    "$provider|$name|$areaId"

/** portKey = provider + '|port|' + stationId + '|' + connectorId（平台原值） */
fun portKey(provider: String, stationId: String, connectorId: String): String =
    "$provider|port|$stationId|$connectorId"

/** favKey 为空分隔串时视为无效（契约 §4.5） */
fun isFavKeyValid(key: String): Boolean {
    if (key.isBlank()) return false
    val parts = key.split('|')
    if (parts.size < 3) return false
    // provider 和 name 都不能为空；前后都是 "||" 视为无效
    return parts[0].isNotBlank() && parts[1].isNotBlank() && key != "||"
}
