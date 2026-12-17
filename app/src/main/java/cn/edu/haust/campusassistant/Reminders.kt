package cn.edu.haust.campusassistant

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import cn.edu.haust.campusassistant.core.capability.AndroidPlatformProbe
import cn.edu.haust.campusassistant.core.capability.DeviceCapabilityManager
import cn.edu.haust.campusassistant.core.common.ChargeNotifyPoller
import cn.edu.haust.campusassistant.core.common.ChargeRows
import cn.edu.haust.campusassistant.core.model.Connector
import cn.edu.haust.campusassistant.core.model.Station

/**
 * 旧页面（站点详情 / 插口详情 / 收藏页）使用的提醒门面 —— 实现已切到 [ChargeStore]。
 *
 * ## 为什么保留这个类
 * `DetailScreens.kt` / `MapFavoritesScreens.kt` 等页面通过 `app.reminders` 消费
 * 收藏与订阅。本轮把网络与状态搬迁到 [ChargeStore]（新充电页的唯一数据源），
 * 旧页面通过本门面继续工作，不产生第二套收藏状态。等旧页面全部替换后可以删除。
 */
class Reminders(private val app: Campus) {
    private val banners = BannerMessages()
    internal val banner = banners.current
    internal fun showBanner(text: String) = banners.show(text)
    internal fun dismissBanner(message: BannerMessages.Message) = banners.dismiss(message)

    val favorites: StateFlow<Set<String>> = app.chargeStore.state
        .map { it.favorites ?: emptySet() }
        .stateIn(app.appScope, SharingStarted.Eagerly, emptySet())

    val subscriptions: StateFlow<Map<String, String>> = app.chargeStore.state
        .map { it.subscriptions ?: emptyMap() }
        .stateIn(app.appScope, SharingStarted.Eagerly, emptyMap())

    val permitted: cn.edu.haust.campusassistant.core.capability.Capability
        get() = DeviceCapabilityManager(AndroidPlatformProbe(app)).notifications()

    private val changes = Mutex()

    private val poller = ChargeNotifyPoller(
        poll = { app.chargeStore.pollPending().map { e ->
            ChargeNotifyPoller.Event(e.id, e.title, e.body, e.stationName, e.connectorId)
        } },
        ack = { ids -> app.chargeStore.ackPending(ids) },
        notify = { events -> deliver(events) },
        visible = { app.foreground },
        onError = { /* 通知轮询失败不打扰用户，UI 用 stale 表达 */ },
    )

    fun startForegroundPolling() = poller.start()

    fun stopForegroundPolling() = poller.stop()

    suspend fun tick() {
        poller.tick()
    }

    suspend fun sync() = withContext(Dispatchers.IO) {
        app.chargeStore.syncActions()
    }

    /** 收藏 / 站点订阅 / 单口订阅的统一入口（旧页面签名）。 */
    suspend fun toggle(site: Station, port: Connector?, notify: Boolean) = withContext(Dispatchers.IO) {
        changes.withLock {
            val rows = app.chargeStore.state.value.rows
            val row = rows.firstOrNull { it.key == site.key }
                ?: rows.firstOrNull { it.provider == site.provider && it.rawName == site.name }
                ?: return@withLock
            val error = when {
                port == null && notify -> app.chargeStore.toggleStationNotify(row)
                port == null -> app.chargeStore.toggleFavorite(row)
                else -> app.chargeStore.togglePortNotify(row, site.id, port.connectorId)
            }
            showBanner(error ?: "已同步")
        }
    }

    /** 旧收藏页的「取消」按钮（`key` 可能是站点 favKey 或 `port:` 主键）。 */
    suspend fun cancel(key: String, target: String = "notify/subscriptions") = withContext(Dispatchers.IO) {
        changes.withLock {
            val error = runCatching {
                if (target == "favorites") {
                    app.chargeStore.removeFavoriteKey(key)
                } else {
                    app.chargeStore.removeNotifyKey(key)
                }
            }.exceptionOrNull()
            showBanner(error?.message ?: "已同步")
            app.chargeStore.syncActions()
        }
    }

    /** 兼容旧调用：轮询待处理提醒。前台显示横幅，后台发系统通知。 */
    suspend fun poll(inApp: Boolean = false) = withContext(Dispatchers.IO) {
        poller.tick()
    }

    /**
     * 投递提醒；返回**真正送达**的事件 ID（未送达 → 不 ACK，事件保留给下一轮）。
     */
    private fun deliver(events: List<ChargeNotifyPoller.Event>): List<Long> {
        if (app.foreground) {
            // 前台：用应用内横幅替代系统通知（避免打断用户）。
            // 一次只能展示一条横幅，所以只确认真正展示的那条；横幅占用中不确认任何事件，
            // 其余事件留在服务端待下一轮，绝不整批 ACK 把没展示的吞掉（#09 / F3）。
            val ids = ChargeNotifyPoller.foregroundBannerAck(events, bannerBusy = false)
            if (ids.isEmpty()) return ids
            return if (banners.showIfVacant(events.first().safeBody)) ids else emptyList()
        }
        if (!app.chargeNotificationsEnabled()) return emptyList()
        val delivered = ArrayList<Long>()
        for (event in events) {
            if (postIdleAlert(app, event.notificationId, event.safeTitle, event.safeBody)) {
                delivered.add(event.id)
            }
        }
        return delivered
    }
}

internal class BannerMessages {
    class Message(val text: String)

    private val pending = MutableStateFlow<Message?>(null)
    val current = pending.asStateFlow()

    fun show(text: String) {
        pending.value = text.takeIf(String::isNotEmpty)?.let(::Message)
    }

    fun showIfVacant(text: String): Boolean = pending.compareAndSet(null, Message(text))

    fun dismiss(message: Message) {
        pending.compareAndSet(message, null)
    }

    companion object {
        const val DISPLAY_MS = 2_400L
    }
}

fun operatorName(code: String) = when (code) {
    "zzsx" -> "双新电器"
    "isfdz" -> "大功率快充"
    "lyy", "leyaoyao" -> "乐摇摇"
    else -> "充电桩平台"
}

/** 单口提醒主键（与 `ChargeCore.notifyPortKeyOf` 完全一致）。 */
fun devicePortKey(s: Station, c: Connector) = "port:" + s.provider + ":" + s.id + ":" + c.connectorId

/** 供 UI 把一行 [ChargeRows.Row] 还原为旧页面需要的 `Station`。 */
fun ChargeRows.Row.toStation(): Station = Station(
    id = stationIds.firstOrNull().orEmpty(),
    provider = provider,
    name = rawName,
    areaId = areaId,
    totalPorts = totalPorts,
    freePorts = freePorts,
    chargingPorts = chargingPorts,
    maxElapsedMinutes = maxElapsedMinutes,
    distanceMeters = distanceMeters,
    latitude = lat,
    longitude = lng,
    connectors = connectors.map { c ->
        Connector(
            connectorId = c.connectorId,
            status = cn.edu.haust.campusassistant.core.model.PortStatus.entries
                .find { it.name == c.status.uppercase() }
                ?: cn.edu.haust.campusassistant.core.model.PortStatus.UNKNOWN,
            elapsedMinutes = c.elapsedMinutes,
            power = c.power,
        )
    },
    zone = zone.orEmpty(),
    operator = jumpName.orEmpty(),
)

/** 未使用的导入占位（避免 IDE 自动清理把有意义的注释删掉）。 */
