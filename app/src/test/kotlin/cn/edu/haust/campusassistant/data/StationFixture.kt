package cn.edu.haust.campusassistant.data

import cn.edu.haust.campusassistant.core.model.Connector
import cn.edu.haust.campusassistant.core.model.PortStatus
import cn.edu.haust.campusassistant.core.model.Station

/**
 * 假数据 —— 第一版骨架专用，**不接后端**。
 *
 * 为什么现在用假数据：后端 `/api/v1` 的写接口（设备注册/收藏/提醒）尚未实现，
 * 原生端唯一的可用通道只有只读的 `/api/v1/stations`。骨架阶段先把页面结构、
 * 设计令牌、状态覆盖做对，接真实数据时只替换这一层。
 *
 * 数据刻意覆盖契约要求的所有状态：
 *   · 正常有数据（多种空闲/充电组合）
 *   · 满载（freePorts = 0 但 totalPorts > 0）
 *   · 离线（totalPorts = 0）
 *   · 故障口、超长充电（> 12 小时，验证不截断）
 *   · 插口编号带缺号（验证不重排）
 */
object StationFixture {

    /** 正常列表 —— 6 个站点，含满载和离线 */
    val stations: List<Station> = listOf(
        Station(
            id = "SGR00000312", provider = "zzsx", name = "菁园12号楼", areaId = "jy",
            totalPorts = 10, freePorts = 4, chargingPorts = 6,
            maxElapsedMinutes = 95, distanceMeters = 120.0,
            latitude = 34.5968, longitude = 112.4208,
            connectors = listOf(
                Connector("1", PortStatus.AVAILABLE),
                Connector("2", PortStatus.CHARGING, 95),
                // 3 号口平台不返回（坏了），编号从 2 直接跳到 4 —— 不得重排
                Connector("4", PortStatus.AVAILABLE),
                Connector("5", PortStatus.CHARGING, 12),
                Connector("6", PortStatus.AVAILABLE),
                Connector("7", PortStatus.CHARGING, 2682), // 44.7 小时：验证不截断
                Connector("8", PortStatus.FAULT),
                Connector("9", PortStatus.AVAILABLE),
                Connector("10", PortStatus.CHARGING, 40),
            ),
        ),
        Station(
            id = "SGR00000319", provider = "zzsx", name = "嘉园4号楼", areaId = "jiayuan",
            totalPorts = 8, freePorts = 0, chargingPorts = 8, // 满载
            maxElapsedMinutes = 210, distanceMeters = 340.0,
            latitude = 34.5975, longitude = 112.4195,
        ),
        Station(
            id = "CDZ-001", provider = "cdz", name = "乾园7号楼", areaId = "qianyuan",
            totalPorts = 12, freePorts = 7, chargingPorts = 5,
            maxElapsedMinutes = 55, distanceMeters = 480.0,
            latitude = 34.5982, longitude = 112.4215,
        ),
        Station(
            id = "CDZ-002", provider = "cdz", name = "文科1号楼", areaId = "wenke",
            totalPorts = 0, freePorts = 0, chargingPorts = 0, // 离线/未接入
            maxElapsedMinutes = null, distanceMeters = 620.0,
        ),
        Station(
            id = "ISF-001", provider = "isfdz", name = "德园5号楼", areaId = "deyuan",
            totalPorts = 6, freePorts = 2, chargingPorts = 4,
            maxElapsedMinutes = 30, distanceMeters = 780.0,
            // 平台不给坐标 —— 距离为 null 时必须显示「未知」，不能编造
            latitude = null, longitude = null,
        ),
        Station(
            id = "LYY-001", provider = "leyaoyao", name = "西苑南院浴池", areaId = "xiyuan",
            totalPorts = 4, freePorts = 4, chargingPorts = 0,
            maxElapsedMinutes = 0, distanceMeters = 1250.0,
            latitude = 34.5991, longitude = 112.4180,
        ),
    )

    /** 空状态用（列表为空但请求成功） */
    val empty: List<Station> = emptyList()

    fun findStation(provider: String, stationId: String): Station? =
        stations.firstOrNull { it.provider == provider && it.id == stationId }
}
