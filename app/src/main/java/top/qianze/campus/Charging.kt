package top.qianze.campus

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import top.qianze.campus.core.common.campusPoint
import top.qianze.campus.core.common.distanceMeters
import top.qianze.campus.core.datastore.UserPreferences
import top.qianze.campus.core.model.Connector
import top.qianze.campus.core.model.PortStatus
import top.qianze.campus.core.model.Station
import top.qianze.campus.core.model.favKey
import top.qianze.campus.core.network.HttpFailure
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

fun JsonObject.str(k: String) = this[k]?.jsonPrimitive?.contentOrNull.orEmpty()
fun JsonObject.array(k: String) = (this[k] as? JsonArray).orEmpty().map { it.jsonObject }
val Station.key get() = favKey(provider, name.ifEmpty { id }, areaId)

fun decodeStations(items: List<JsonObject>) = items.map { s ->
    val id = s.str("stationId")
    require(id.isNotBlank())
    Station(
        id = id,
        provider = s.str("provider"),
        name = s.str("name").ifBlank { id },
        areaId = s.str("areaId"),
        totalPorts = s.str("totalPorts").toIntOrNull() ?: 0,
        freePorts = s.str("freePorts").toIntOrNull() ?: 0,
        chargingPorts = s.str("chargingPorts").toIntOrNull() ?: 0,
        maxElapsedMinutes = s.str("maxElapsedMinutes").toIntOrNull(),
        distanceMeters = s.str("distanceMeters").toDoubleOrNull(),
        latitude = s.str("lat").toDoubleOrNull(),
        longitude = s.str("lng").toDoubleOrNull(),
        connectors = s.array("connectors").map { c ->
            Connector(
                connectorId = c.str("connectorId"),
                status = PortStatus.entries.find { it.name == c.str("status") } ?: PortStatus.UNKNOWN,
                elapsedMinutes = c.str("elapsedMinutes").toIntOrNull(),
                power = c.str("power").toDoubleOrNull(),
            )
        },
        zone = s.str("zone"),
        operator = (s["jump"] as? JsonObject)?.str("name").orEmpty(),
    )
}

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
            ).count { it.key !in prefs.manualDoneTodos }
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
            chargerStale = error != null && timestamp > 0,
            chargerLoading = busy,
            cardBalance = null,
            cardSyncText = null,
        )
    }
}

class Charging(private val app: Campus) {
    val feed = MutableStateFlow(Feed())

    fun locate(lat: Double, lon: Double) {
        feed.update { state ->
            state.copy(
                devices = state.devices.map { s ->
                    if (s.latitude == null || s.longitude == null) {
                        s
                    } else {
                        val point = campusPoint(s.longitude!!, s.latitude!!)
                        s.copy(distanceMeters = distanceMeters(lat, lon, point.second, point.first))
                    }
                },
            )
        }
    }

    suspend fun refresh() = withContext(Dispatchers.IO) {
        if (feed.value.timestamp == 0L) {
            runCatching {
                val cache = Json.parseToJsonElement(app.db.load("stations") ?: return@runCatching).jsonObject
                feed.value = Feed(
                    devices = decodeStations(cache.array("items")),
                    busy = true,
                    error = "正在同步最新状态",
                    timestamp = cache.str("saved").toLongOrNull() ?: 0L,
                )
            }
        }
        feed.update { it.copy(busy = true) }
        try {
            val raw = app.api.call("stations")
            val time = System.currentTimeMillis()
            val devices = decodeStations(raw.array("items"))
            app.db.save("stations", JsonObject(raw + ("saved" to JsonPrimitive(time))).toString())
            feed.value = Feed(devices, false, null, time)
            CampusGlanceWidget.refreshAll(app)
        } catch (e: Exception) {
            val httpErr = e as? HttpFailure
            // 错误原因优先级（CONTRACT §5.2 的 401/429 处理要求能给出可操作信息）：
            //   1. 服务端给的 userMessage 原文（中文，最准）
            //   2. 已知机器码 → 本地中文说明
            //   3. 429 且带 Retry-After → 明确告诉用户还要等几秒
            //   4. 兜底
            val reason = when {
                httpErr?.userMessage?.isNotBlank() == true -> httpErr.userMessage
                httpErr?.status == 401 || httpErr?.code == "DEVICE_REVOKED" ->
                    "设备授权已失效，请在「我的 → 匿名设备」重新注册"
                httpErr?.status == 429 -> httpErr.retryAfterSec
                    ?.let { "请求过于频繁，请 ${it} 秒后重试" }
                    ?: "请求过于频繁，请稍后重试"
                httpErr?.code == "DEVICE_RATE_LIMITED" -> "请求过于频繁，请稍后重试"
                httpErr != null && httpErr.status >= 500 -> "服务器暂时不可用，请稍后重试"
                e is java.io.IOException -> "网络连接异常，请检查网络后重试"
                else -> "暂时无法获取充电状态"
            }
            feed.update { it.copy(busy = false, error = reason) }
        }
    }

    /**
     * 拉单个站点的明细并合并进 [feed]。
     *
     * ## 为什么不能简单 `check(fresh.isNotEmpty())`
     * 上一版：只要匹配为空就抛异常，且抛异常时**什么也不写**。问题是调用方
     * 在进入详情页时会先渲染列表里的旧 `Station`；一旦后端某次返回的
     * `name`/`provider` 有细微变化（例如多了空格、provider 大小写不同），
     * 匹配失败就抛异常 —— 用户看到的是明细页一直停在旧数据上，且错误被吞掉。
     *
     * 本版：
     * 1. 先按 key 精确匹配；
     * 2. 匹配不到时退回「按 provider + stationId」模糊匹配（应对 name 变更）；
     * 3. 仍然匹配不到，**保留原有缓存不动**，并抛出带中文原因的异常让 UI 能提示；
     * 4. 成功时只替换该站点，其余站点原样保留。
     */
    suspend fun detail(site: Station) = withContext(Dispatchers.IO) {
        val data = app.api.call("site", query = mapOf("name" to site.name, "provider" to site.provider))
        val decoded = decodeStations(data.array("devices"))
        // 1) 精确匹配
        val exact = decoded.filter { it.key == site.key }
        // 2) 容忍 name 漂移：同 provider 且同 stationId
        val relaxed = if (exact.isEmpty()) {
            decoded.filter {
                it.provider == site.provider && it.id == site.id
            }
        } else {
            emptyList()
        }
        val fresh = exact.ifEmpty { relaxed }
        if (fresh.isEmpty()) {
            // 不清空缓存：抛给调用方展示，但 devices 保持原样
            throw IllegalStateException(
                "该站点暂时没有返回明细（${site.name}），已保留上次缓存",
            )
        }
        feed.update { old ->
            old.copy(devices = old.devices.filterNot { it.key == site.key } + fresh)
        }
    }
}
