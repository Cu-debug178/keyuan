package cn.edu.haust.campusassistant.core.common

import java.time.Instant

/**
 * 充电灵动岛（Android 16 Live Updates）纯函数层 —— 逐条翻译
 * `apps/web/src/android/lib/charge-live-island.ts`（v0.3.5）。
 *
 * ## 为什么单独成层
 * 原生侧 `ChargeLiveIslandController` 的胶囊文案、目标同一性判断、订阅后引导
 * 与权限引导必须与 UI 完全一致。放到 `core:common` 后可在 JVM 上逐条断言，
 * 也避免 UI 与原生各写一套导致「状态栏说已空闲、页面说充电中」。
 *
 * ## 红线
 * - 插口号严格区分 `'0'` 与 `'00'`、`'1'` 与 `'01'`（同 [ChargeCore.pinLabel] 原样）
 * - 胶囊文案 ≤ 7 字符，超 12 小时显示 `超12h`，绝不把真实超时时长写成承诺
 * - 所有能力状态由原生注入，本层**不做版本判断**（红线：只有 `:core:capability` 可读 SDK_INT）
 */
object ChargeLiveIsland {

    /** 原生侧上报的能力状态（对应 `ChargeLiveIslandStatus`）。 */
    data class Status(
        val supported: Boolean = false,
        /** 由原生注入的 API level；仅作诊断传递，禁止据此写版本号分支 */
        val sdkInt: Int = 0,
        /** 是否具备 Android 16 实况胶囊能力（由 `:core:capability` 注入，不以版本号判断）。 */
        val supportsPromotedCapsule: Boolean = false,
        val notificationsEnabled: Boolean = false,
        val permissionGranted: Boolean = false,
        /** Android 16 实况通知（promoted ongoing）是否已允许 */
        val promotedAllowed: Boolean = false,
        val backgroundPollEnabled: Boolean = false,
        val lastPollAt: Long = 0,
        val lastPollDelivered: Int = 0,
        val lastPollStatus: String = "",
        val liveActive: Boolean = false,
        val liveTarget: Target? = null,
    ) {
        companion object {
            /** 非原生 / 不支持时的安全降级状态（对应 `UNSUPPORTED_CHARGE_LIVE_STATUS`）。 */
            val UNSUPPORTED = Status()
        }
    }

    /** 端口同一性判断用的最小键（provider / 设备号 / 插口原号）。 */
    data class Key(
        val provider: String,
        val stationId: String,
        val connectorId: String,
    )

    /** 灵动岛当前监控目标（对应 `ChargeLiveTarget`）。 */
    data class Target(
        val provider: String,
        val stationName: String,
        val displayName: String,
        val stationId: String,
        /** 平台原始插口号，禁止补零 / 递增 */
        val connectorId: String,
        val status: String,
        val elapsedMinutes: Int? = null,
        val power: Double? = null,
        val startedWatchAtMs: Long = 0,
        val lastSyncAtMs: Long = 0,
        val chargingSince: String? = null,
    ) {
        val key: Key get() = Key(provider, stationId, connectorId)
    }

    /** 启动监控的入参（对应 `StartChargeLiveInput`）。 */
    data class StartInput(
        val provider: String,
        val stationName: String,
        val displayName: String,
        val stationId: String,
        val connectorId: String,
        val status: String,
        val elapsedMinutes: Int? = null,
        val chargingSince: String? = null,
        val power: Double? = null,
    ) {
        val key: Key get() = Key(provider, stationId, connectorId)
    }

    /** 引导类型（对应 `ChargeGuideKind`）。 */
    enum class Guide { SUBSCRIBE_BG, SUBSCRIBE_PORT, LIVE_PERMISSION, LIVE_PROMOTED }

    /**
     * 精确判断灵动岛当前监控的是否为同一插口。
     * **严格区分** `'0'` 与 `'00'`、`'1'` 与 `'01'`（`connectorId` 按原串比较）。
     */
    fun isSameTarget(active: Key?, candidate: Key?): Boolean {
        if (active == null || candidate == null) return false
        val connector = active.connectorId.trim()
        if (connector.isEmpty()) return false
        return active.provider.trim() == candidate.provider.trim() &&
            active.stationId.trim() == candidate.stationId.trim() &&
            connector == candidate.connectorId.trim()
    }

    /**
     * 短胶囊文案（与原生 `compactChip / statusChip` 一致，≤ 7 字符）：
     * - CHARGING：未知 → `充电中`；> 12h → `超12h`；< 60 分 → `充N分`；
     *   整时 → `充Nh`；否则 `充NhMm`，超过 7 字符降级 `充Nh+`
     * - AVAILABLE → `已空闲`；FAULT → `故障`；OFFLINE → `离线`；其余 → `盯口中`
     */
    fun chip(status: String?, elapsedMinutes: Int?): String {
        val st = status?.trim()?.uppercase().orEmpty()
        if (st == "CHARGING") {
            if (elapsedMinutes == null || elapsedMinutes < 0) return "充电中"
            val m = elapsedMinutes
            if (m > ChargeCore.CAP_MINUTES) return "超12h"
            if (m < 60) return "充${m}分"
            val h = m / 60
            val rest = m % 60
            if (rest == 0) return "充${h}h"
            val text = "充${h}h${rest}m"
            return if (text.length <= 7) text else "充${h}h+"
        }
        return when (st) {
            "AVAILABLE" -> "已空闲"
            "FAULT" -> "故障"
            "OFFLINE" -> "离线"
            else -> "盯口中"
        }
    }

    /** 设置页展示的当前监控摘要：`{楼栋} · {插口} 号口（{胶囊}）`。 */
    fun summary(target: Target?, nowMs: Long = 0L): String {
        if (target == null) return ""
        val port = ChargeCore.pinLabel(target.connectorId)
        val label = target.displayName.ifBlank { target.stationName }
        val elapsed = if (nowMs > 0L) elapsedAt(target, nowMs) else target.elapsedMinutes
        return "$label · $port 号口（${chip(target.status, elapsed)}）"
    }

    /**
     * 实时已充分钟数（#06 / F-6 回归）。
     *
     * 参考端 `ChargeLiveIslandController.LiveTarget.computeElapsedMinutes`：
     * `baseElapsedMinutes + (now - anchorAtMs) / 60_000`。Kotlin 侧曾把开启时刻的
     * `elapsedMinutes` 原样重算，导致通知栏「已充时长」不随时钟走。
     *
     * 锚点取 `lastSyncAtMs`（后端返回该 elapsedMinutes 的时刻）；缺失时退回 `startedWatchAtMs`。
     * 非充电中 / 时长未知返回原值（UI 不显示假时长）。
     */
    fun elapsedAt(target: Target?, nowMs: Long): Int? {
        if (target == null) return null
        if (ChargeCore.normalizeStatus(target.status) != "CHARGING") return target.elapsedMinutes
        val base = target.elapsedMinutes ?: return target.chargingSince?.let { start ->
            val startMs = runCatching { Instant.parse(start.trim()).toEpochMilli() }.getOrNull()
                ?: return@let null
            ((nowMs - startMs).coerceAtLeast(0L) / 60_000L).coerceAtMost(Int.MAX_VALUE.toLong()).toInt()
        }
        val anchor = target.lastSyncAtMs.takeIf { it > 0L } ?: target.startedWatchAtMs
        if (anchor <= 0L || nowMs <= anchor) return base
        val delta = (nowMs - anchor) / 60_000L
        val total = base.toLong() + delta
        return if (total > Int.MAX_VALUE) Int.MAX_VALUE else total.toInt()
    }

    /**
     * 订阅空闲提醒成功后的引导决策：
     * - 非原生端 → null（不打扰桌面 / Web 用户）
     * - 订阅的是**正在充电的单口**且该口尚未开启灵动岛 → 优先引导开实况
     * - 后台 15 分钟轮询未开 / 通知未启用 / 未授权 → 引导开后台轮询
     * - 全部就绪 → null
     */
    fun resolvePostSubscribeGuide(
        status: Status?,
        kind: String,
        portStatus: String? = null,
        isAlreadyLiveOnPort: Boolean = false,
    ): Guide? {
        if (status == null || !status.supported) return null
        val isChargingPort = kind == "port" && portStatus?.trim()?.uppercase() == "CHARGING"
        if (isChargingPort && !isAlreadyLiveOnPort) return Guide.SUBSCRIBE_PORT
        if (!status.backgroundPollEnabled || !status.notificationsEnabled || !status.permissionGranted) {
            return Guide.SUBSCRIBE_BG
        }
        return null
    }

    /**
     * 启动灵动岛前 / 后的权限引导：
     * - 缺通知权限 → `LIVE_PERMISSION`
     * - API 36+ 未允许实况通知 → `LIVE_PROMOTED`
     * - 就绪 → null
     */
    fun resolvePermissionGuide(status: Status?): Guide? {
        if (status == null || !status.supported) return null
        if (!status.notificationsEnabled || !status.permissionGranted) return Guide.LIVE_PERMISSION
        if (status.supportsPromotedCapsule && !status.promotedAllowed) return Guide.LIVE_PROMOTED
        return null
    }

    /** 状态栏胶囊是否需要常驻进度条（充电中才画进度）。 */
    fun showsProgress(target: Target?): Boolean =
        target != null && target.status.trim().uppercase() == "CHARGING"

    /**
     * 通知栏进度百分比（按 12 小时封顶，Android 进度条要求 0..100）。
     * 与 [ChargeCore.capProgress] 同一口径，避免两处算错。
     */
    fun notifyProgress(target: Target?, nowMs: Long = 0L): Int =
        ChargeCore.capProgress(
            if (nowMs > 0L) elapsedAt(target, nowMs) else target?.elapsedMinutes,
        ).toInt()

    /** 灵动岛开关按钮文案。 */
    fun liveToggleLabel(status: Status?, isLiveTarget: Boolean, busy: Boolean = false): String = when {
        busy -> "处理中…"
        isLiveTarget -> "关闭实况"
        status != null && (!status.notificationsEnabled || !status.permissionGranted) -> "引导开启"
        else -> "开启实况"
    }

    /** 灵动岛说明文案（对应 `PortDetailView` 的 `small`）。 */
    fun liveHint(status: Status?, isLiveTarget: Boolean): String {
        if (status == null || !status.supported) return "当前设备不支持充电灵动岛"
        val needNotif = !status.notificationsEnabled || !status.permissionGranted
        val needPromoted = status.supportsPromotedCapsule && !status.promotedAllowed
        return when {
            isLiveTarget && needPromoted ->
                "通知栏实时跟踪中 · 可开启实况胶囊权限在状态栏常驻"
            isLiveTarget -> "状态栏与通知栏实时更新时长，空闲后自动提醒并关闭"
            needNotif -> "需先开启系统通知权限，才能展示充电灵动岛实况"
            needPromoted -> "支持 Android 16 实况胶囊，开启后可前往系统授权状态栏显示"
            status.promotedAllowed -> "支持 Android 16 实况胶囊，每 5 分钟检查并在变空闲后提醒"
            else -> "在系统通知栏常驻跟踪当前插口时长，变空闲后自动提醒"
        }
    }
}
