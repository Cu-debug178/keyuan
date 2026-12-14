package top.qianze.campus

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.withContext
import kotlinx.coroutines.Dispatchers
import top.qianze.campus.core.common.ChargeRows
import top.qianze.campus.core.common.campusPoint
import top.qianze.campus.core.common.distanceMeters as haversineMeters
import top.qianze.campus.core.datastore.UserPreferences
import top.qianze.campus.core.model.Connector
import top.qianze.campus.core.model.PortStatus
import top.qianze.campus.core.model.Station
import top.qianze.campus.core.model.favKey
import top.qianze.campus.feature.notices.NoticesUiState
import top.qianze.campus.feature.study.BellSchedule
import top.qianze.campus.feature.study.ChaoxingParser
import top.qianze.campus.feature.study.StudyUiState
import top.qianze.campus.ui.screen.home.HomeClass
import top.qianze.campus.ui.screen.home.HomeClassPhase
import top.qianze.campus.ui.screen.home.HomeExam
import top.qianze.campus.ui.screen.home.HomeFocus
import top.qianze.campus.ui.screen.home.HomeFocusPhase
import top.qianze.campus.ui.screen.home.HomeNotice
import top.qianze.campus.ui.screen.home.HomePowerTab
import top.qianze.campus.ui.screen.home.HomeSession
import top.qianze.campus.ui.screen.home.HomeUiState
import top.qianze.campus.ui.screen.home.categoryOf
import top.qianze.campus.widget.CampusGlanceWidget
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

        val unreadNoticesAll = notices.items.filter { it.key !in prefs.readNoticeKeys }
        val homeNotices = unreadNoticesAll.take(3).map { n ->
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
            cardBalance = null,
            cardSyncText = null,
        )
    }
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

    suspend fun refresh() {
        app.chargeStore.refresh()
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
