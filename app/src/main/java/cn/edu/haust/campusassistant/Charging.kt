package cn.edu.haust.campusassistant

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.withContext
import kotlinx.coroutines.Dispatchers
import cn.edu.haust.campusassistant.core.common.ChargeRows
import cn.edu.haust.campusassistant.core.common.campusPoint
import cn.edu.haust.campusassistant.core.common.distanceMeters as haversineMeters
import cn.edu.haust.campusassistant.core.datastore.UserPreferences
import cn.edu.haust.campusassistant.core.model.Connector
import cn.edu.haust.campusassistant.core.model.PortStatus
import cn.edu.haust.campusassistant.core.model.Station
import cn.edu.haust.campusassistant.core.model.favKey
import cn.edu.haust.campusassistant.feature.notices.CardInfo
import cn.edu.haust.campusassistant.feature.notices.NoticesUiState
import cn.edu.haust.campusassistant.feature.notices.NoticeRegistry
import cn.edu.haust.campusassistant.feature.study.BellSchedule
import cn.edu.haust.campusassistant.feature.study.ChaoxingParser
import cn.edu.haust.campusassistant.feature.study.StudyUiState
import cn.edu.haust.campusassistant.ui.screen.home.HomeClass
import cn.edu.haust.campusassistant.ui.screen.home.HomeClassPhase
import cn.edu.haust.campusassistant.ui.screen.home.HomeExam
import cn.edu.haust.campusassistant.ui.screen.home.HomeFocus
import cn.edu.haust.campusassistant.ui.screen.home.HomeFocusPhase
import cn.edu.haust.campusassistant.ui.screen.home.HomeNotice
import cn.edu.haust.campusassistant.ui.screen.home.HomePowerTab
import cn.edu.haust.campusassistant.ui.screen.home.HomeSession
import cn.edu.haust.campusassistant.ui.screen.home.HomeUiState
import cn.edu.haust.campusassistant.ui.screen.home.categoryOf
import cn.edu.haust.campusassistant.widget.CampusGlanceWidget
import java.time.LocalDate
import java.time.LocalTime

fun ChargeRows.DeviceRow.toStation(userLocation: Pair<Double, Double>? = null): Station {
    val statusOf = { s: String ->
        PortStatus.entries.find { it.name == s.uppercase() } ?: PortStatus.UNKNOWN
    }
    val point = if (lat != null && lng != null) campusPoint(lng!!, lat!!) else null
    return Station(
        id = stationId,
        provider = provider,
        name = rawName.ifBlank { stationId },
        areaId = areaId,
        totalPorts = totalPorts ?: connectors.size,
        freePorts = freePorts,
        chargingPorts = chargingPorts,
        maxElapsedMinutes = maxElapsedMinutes,
        distanceMeters = distanceMeters ?: if (userLocation != null && point != null) {
            haversineMeters(userLocation.first, userLocation.second, point.second, point.first)
        } else null,
        latitude = lat,
        longitude = lng,
        connectors = connectors.map { c ->
            Connector(
                connectorId = c.connectorId,
                status = statusOf(c.status),
                elapsedMinutes = c.elapsedMinutes,
                power = c.power,
            )
        },
        zone = zone,
        operator = jumpName.orEmpty(),
    )
}

val Station.key get() = favKey(provider, name.ifEmpty { id }, areaId)

/** N-08：是否为学院来源（`NoticeRegistry` 的 30 个学院之一）。 */
internal fun isCollegeNoticeSource(source: String): Boolean = NoticeRegistry.getById(source) != null

fun groupByStation(items: List<Station>) = items.groupBy { it.key }.values.map { group ->
    val points = group.filter { it.latitude != null && it.longitude != null }
    val nearest = points.minByOrNull { it.distanceMeters ?: Double.MAX_VALUE }
    fun coordinate(f: (Station) -> Double?): Double? {
        if (points.size < 3) return nearest?.let(f)
        val values = points.mapNotNull(f).sorted()
        return (values[(values.size - 1) / 2] + values[values.size / 2]) / 2
    }
    group.first().copy(
        totalPorts = group.sumOf { it.totalPorts },
        freePorts = group.sumOf { it.freePorts },
        chargingPorts = group.sumOf { it.chargingPorts },
        maxElapsedMinutes = group.mapNotNull { it.maxElapsedMinutes }.maxOrNull(),
        latitude = coordinate { it.latitude },
        longitude = coordinate { it.longitude },
        distanceMeters = group.mapNotNull { it.distanceMeters }.minOrNull(),
        // MAP-06：聚合组内设备台数（原 group.first().copy 会丢掉）
        deviceCount = group.size,
    )
}.sortedWith(compareBy({ it.freePorts == 0 }, { it.distanceMeters ?: 999999.0 }))

data class Feed(
    val devices: List<Station> = emptyList(),
    val busy: Boolean = true,
    val error: String? = null,
    val timestamp: Long = 0,
    /** 本机离线快照（`ChargeStore.State.localCache`）—— 首页 tile 显示「本地缓存」 */
    val localCache: Boolean = false,
    /** 服务端返回缓存延迟（`ChargeStore.State.stale`）—— 首页 tile 显示「服务端缓存」 */
    val stale: Boolean = false,
) {
    val sites = groupByStation(devices)

    fun home(
        study: StudyUiState = StudyUiState(),
        notices: NoticesUiState = NoticesUiState(),
        prefs: UserPreferences = UserPreferences(),
        today: LocalDate = LocalDate.now(),
        now: LocalTime = LocalTime.now(),
        card: CardInfo? = null,
    ): HomeUiState {
        val dayText = "周" + "一二三四五六日"[today.dayOfWeek.value - 1]
        val dateText = "${today.monthValue}月${today.dayOfMonth}日"
        val currentWeek = if (study.courses.courses.isNotEmpty() || prefs.weekAnchorWeek > 0) {
            BellSchedule.computeCurrentWeek(prefs.weekAnchorWeek, prefs.weekAnchorMonday, today)
        } else {
            0
        }

        val nowMins = BellSchedule.nowMinutes(now)
        val todaySessions = if (study.courses.courses.isNotEmpty()) {
            BellSchedule.sessionsForWeek(study.courses, currentWeek.coerceAtLeast(1), today)
                .filter { it.weekday == today.dayOfWeek.value }
        } else {
            emptyList()
        }

        val homeClasses = todaySessions.map { sess ->
            val st = BellSchedule.parseMinutes(sess.startTime) ?: 0
            val en = BellSchedule.parseMinutes(sess.endTime) ?: 0
            val phase = when {
                nowMins in st..en -> HomeClassPhase.CURRENT
                nowMins > en -> HomeClassPhase.ENDED
                else -> HomeClassPhase.UPCOMING
            }
            HomeClass(
                id = sess.id,
                period = "第 ${sess.startPeriod}-${sess.endPeriod} 节",
                name = sess.courseName,
                room = sess.room,
                timeRange = "${sess.startTime}–${sess.endTime}",
                phase = phase,
                teacher = sess.teacher,
                category = categoryOf(sess.courseName, sess.officialCategory),
                startPeriod = sess.startPeriod,
                endPeriod = sess.endPeriod,
            )
        }

        val activeClasses = homeClasses.filter { it.phase != HomeClassPhase.ENDED }
        val focusClass = activeClasses.firstOrNull { it.phase == HomeClassPhase.CURRENT }
            ?: activeClasses.firstOrNull { it.phase == HomeClassPhase.UPCOMING }
        val focus = focusClass?.let { fc ->
            val phase = if (fc.phase == HomeClassPhase.CURRENT) HomeFocusPhase.CURRENT else HomeFocusPhase.NEXT
            val targetMin = if (phase == HomeFocusPhase.CURRENT) {
                BellSchedule.parseMinutes(fc.end) ?: nowMins
            } else {
                BellSchedule.parseMinutes(fc.start) ?: nowMins
            }
            HomeFocus(
                phase = phase,
                start = fc.start,
                end = fc.end,
                sessions = listOf(HomeSession(fc.id, fc.name, fc.room, fc.teacher)),
                minutesLeft = (targetMin - nowMins).coerceAtLeast(1),
                remainingToday = activeClasses.size,
            )
        }

        val nearestExam = study.exams.exams
            .mapNotNull { ex ->
                val days = BellSchedule.daysUntilExam(ex.date, today)
                if (days != null && days >= 0) ex to days else null
            }
            .minByOrNull { it.second }
            ?.let { (ex, days) ->
                HomeExam(
                    name = ex.name,
                    timeRange = listOf(ex.date, ex.time).filter(String::isNotBlank).joinToString(" · "),
                    room = ex.room,
                    daysLeft = days,
                )
            }

        // N-08：首页未读只算「已订阅学院 + 核心来源」，取消订阅的学院不再计入
        val subscribedSet = prefs.subscribedColleges.toSet()
        val visibleNotices = notices.items.filter { n ->
            !isCollegeNoticeSource(n.source) || n.source in subscribedSet
        }
        val unreadNoticesAll = visibleNotices.filter { it.key !in prefs.readNoticeKeys }
        val homeNotices = unreadNoticesAll
            .sortedByDescending { it.date }
            .take(3)
            .map { n ->
            val shortDate = Regex("\\d{4}-(\\d{2})-(\\d{2})").matchEntire(n.date)?.let {
                "${it.groupValues[1].toInt()}月${it.groupValues[2].toInt()}日"
            } ?: n.date
            HomeNotice(
                id = n.key,
                title = n.title,
                source = n.sourceName,
                dateText = shortDate,
                unread = true,
            )
        }

        val todoCount = if (study.chaoxing.loggedIn || study.chaoxing.fetchedAt > 0L) {
            ChaoxingParser.buildTodos(
                works = study.chaoxing.works,
                exams = study.chaoxing.exams,
                ignoredCourses = prefs.ignoredChaoxingCourses,
            ).count { it.key !in prefs.manualDoneTodos.keys }
        } else {
            null
        }

        return HomeUiState(
            dayText = dayText,
            dateText = dateText,
            week = currentWeek,
            focus = focus,
            exam = nearestExam,
            unreadCount = unreadNoticesAll.size,
            notices = homeNotices,
            classes = homeClasses,
            todoCount = todoCount,
            powerTab = HomePowerTab.AIRCON,
            aircon = null,
            dorm = null,
            chargerFree = devices.takeIf { timestamp > 0 }?.sumOf { it.freePorts },
            chargerTotal = devices.takeIf { timestamp > 0 }?.sumOf { it.totalPorts },
            // 5f20d80（Home.tsx:1725-1729）：本地缓存与服务端缓存是两条文案，优先本地
            chargerStale = stale && !localCache && devices.isNotEmpty(),
            chargerLocalCache = localCache && devices.isNotEmpty(),
            chargerLoading = busy,
            // N-02：校园卡 tile 展示真实余额；无数据保持 null（UI 显示「待同步」，不伪造）
            cardBalance = card?.balance,
            cardSyncText = card?.let(::cardTileSyncText),
        )
    }
}

/**
 * 首页校园卡 tile 的同步文案（`Home.tsx:1737-1739` 的 `syncTime()`）。
 *
 * 有 `fetchedAt` 时显示「同步于 M/d HH:mm」，缺失时返回 null（UI 显示「尚未同步」）。
 */
internal fun cardTileSyncText(info: CardInfo): String? {
    if (info.fetchedAt <= 0L) return null
    val time = java.time.Instant.ofEpochMilli(info.fetchedAt)
        .atZone(java.time.ZoneId.systemDefault())
    return "同步于 ${time.monthValue}/${time.dayOfMonth} %02d:%02d".format(time.hour, time.minute)
}

/**
 * 旧页面（首页 / 地图 / 收藏）消费的 `Feed` 视图 —— **数据源已切到 [ChargeStore]**。
 *
 * 只是把 `ChargeStore.State` 翻译成旧的 `Feed` 形状，不再自己发网络请求。
 * 新充电页直接读 [ChargeStore.state]，不走这层兼容视图。
 */
class Charging(private val app: Campus) {
    private val location = MutableStateFlow<Pair<Double, Double>?>(null)

    val feed: StateFlow<Feed> = combine(app.chargeStore.state, location) { state, loc ->
        Feed(
            devices = state.devices.map { it.toStation(loc) },
            busy = state.loading,
            error = state.error,
            timestamp = state.updatedAt,
            localCache = state.localCache,
            stale = state.stale,
        )
    }.stateIn(app.appScope, SharingStarted.Eagerly, Feed())

    fun locate(lat: Double, lon: Double) {
        location.value = lat to lon
    }

    suspend fun refresh(poll: Boolean = false) {
        app.chargeStore.refresh(poll)
        CampusGlanceWidget.refreshAll(app)
    }

    suspend fun detail(site: Station) = withContext(Dispatchers.IO) {
        val data = app.chargeStore.fetchSiteDetail(site.name, site.provider)
        val devices = ChargeJson.devices(data.devices)
        if (devices.isEmpty()) {
            throw IllegalStateException("该站点暂时没有返回明细（${site.name}），已保留上次缓存")
        }
        app.chargeStore.mergeDevices(devices)
    }
}
