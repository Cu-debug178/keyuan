package cn.edu.haust.campusassistant.ui.screen.home

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import cn.edu.haust.campusassistant.HomeSyncStage
import cn.edu.haust.campusassistant.bannerFor
import cn.edu.haust.campusassistant.feature.study.StudyUiState
import cn.edu.haust.campusassistant.Feed
import cn.edu.haust.campusassistant.core.common.ChargeCore
import cn.edu.haust.campusassistant.core.model.Station

/**
 * P0 首页增量（5f20d80）的回归测试。
 *
 * 守的四条口径：
 * 1. 充电桩 tile 的缓存提示：本地离线快照优先于服务端缓存（`Home.tsx:1725-1729`）。
 * 2. `Feed.home()` 把 `ChargeStore.State.localCache/stale` 原样带进 `HomeUiState`，
 *    且两条互斥 —— 本地缓存时不得同时点亮「服务端缓存」。
 * 3. 选中充电桩卡的直线距离 / 步行提示只在「有位置 + 非近似点 + 有坐标」时出现；
 *    近似兜底点（approximate）绝不编造距离（`Home.tsx:1019-1032`）。
 * 4. `HomePoi` 保留 `center/approximate/chargerKey`，芯片距离与「查看插口明细」才可用。
 */
class HomeP0ParityTest {

    // ── 1. 充电桩 tile 缓存提示（`Home.tsx:1725-1729`）────────────────────

    @Test
    fun `tile note prefers local cache over server stale`() {
        assertEquals("本地缓存", chargerTileNote(localCache = true, stale = true))
        assertEquals("本地缓存", chargerTileNote(localCache = true, stale = false))
        assertEquals("服务端缓存", chargerTileNote(localCache = false, stale = true))
        assertNull(chargerTileNote(localCache = false, stale = false))
    }

    // ── 2. Feed.home 传入 localCache / stale ─────────────────────────────

    private fun device(
        id: String,
        free: Int,
        total: Int,
        provider: String = "zzsx",
    ) = Station(
        id = id,
        provider = provider,
        name = "乾园8充电桩",
        totalPorts = total,
        freePorts = free,
        chargingPorts = (total - free).coerceAtLeast(0),
    )

    @Test
    fun `feed home marks local cache and suppresses server stale`() {
        val feed = Feed(
            devices = listOf(device("s1", free = 7, total = 100)),
            busy = false,
            timestamp = 1_700_000_000_000L,
            localCache = true,
            stale = true,
        )
        val home = feed.home()
        assertTrue(home.chargerLocalCache)
        // 本地缓存优先：不能同时显示「服务端缓存」
        assertFalse(home.chargerStale)
        assertEquals(7, home.chargerFree)
        assertEquals(100, home.chargerTotal)
    }

    @Test
    fun `feed home marks server stale when only backend returned stale`() {
        val feed = Feed(
            devices = listOf(device("s1", free = 7, total = 100)),
            busy = false,
            timestamp = 1_700_000_000_000L,
            localCache = false,
            stale = true,
        )
        val home = feed.home()
        assertFalse(home.chargerLocalCache)
        assertTrue(home.chargerStale)
    }

    @Test
    fun `feed home has no cache note while online and fresh`() {
        val feed = Feed(
            devices = listOf(device("s1", free = 7, total = 100)),
            busy = false,
            timestamp = 1_700_000_000_000L,
            localCache = false,
            stale = false,
        )
        val home = feed.home()
        assertFalse(home.chargerLocalCache)
        assertFalse(home.chargerStale)
    }

    @Test
    fun `feed home does not mark cache before first data`() {
        // 没有任何数据时 timestamp=0，chargerFree/Total 必须是 null（不编造 0）
        val home = Feed(
            devices = emptyList(),
            busy = true,
            timestamp = 0L,
            localCache = true,
            stale = true,
        ).home()
        assertNull(home.chargerFree)
        assertNull(home.chargerTotal)
        assertFalse(home.chargerLocalCache)
        assertFalse(home.chargerStale)
        assertTrue(home.chargerLoading)
    }

    // ── 3. 选中卡直线距离 / 步行提示（`Home.tsx:1019-1032`）─────────────

    private val userLoc = 112.4152 to 34.6032
    private val qianyuan = 112.422179 to 34.60178

    @Test
    fun `selected place distance is null for approximate fallback`() {
        // 近似兜底点（片区中心）不参与测距：不得显示编造的「直线 xx m」
        val approx = HomeMapPlace(
            id = "poi-charger-嘉园",
            name = "嘉园充电桩区",
            category = HomePlaceCategory.CHARGER,
            desc = "",
            badge = "",
            center = 112.4104 to 34.6054,
            approximate = true,
            chargerKey = "",
        )
        val dist = selectedPlaceDistance(userLoc, approx)
        assertNull(dist)
        // 也不应渲染「定位测距」按钮（参考端 `:1033` 的 `!selectedPlace.approximate`）
        assertFalse(shouldShowLocatePill(userLoc, approx))
    }

    @Test
    fun `selected place distance computes straight line for real station`() {
        val real = HomeMapPlace(
            id = "poi-charger-kaiyuan-1-X",
            name = "乾园8",
            category = HomePlaceCategory.CHARGER,
            desc = "",
            badge = "7/100",
            center = qianyuan,
            approximate = false,
            chargerKey = "zzsx|乾园8|",
        )
        val dist = selectedPlaceDistance(userLoc, real)
        assertNotNull(dist)
        assertEquals(ChargeCore.haversineMeters(userLoc, qianyuan), dist)
        assertTrue(dist!! > 0)
        // 步行提示与距离同源（`walkingHint` 只在 <= 3000m 时给文案）
        val walk = ChargeCore.walkingHint(dist)
        assertTrue(walk.startsWith("步行约"))
    }

    @Test
    fun `selected place shows locate pill only without location and not approximate`() {
        val real = HomeMapPlace(
            id = "b-1",
            name = "公教2教学楼",
            category = HomePlaceCategory.TEACHING,
            desc = "",
            badge = "教学楼",
            center = 112.41418 to 34.60268,
        )
        // 无位置 + 非近似 → 显示「定位测距」按钮
        assertTrue(shouldShowLocatePill(null, real))
        // 有位置 → 显示距离 pill，不再显示按钮
        assertFalse(shouldShowLocatePill(userLoc, real))
        // 近似点 → 两种都不显示
        assertFalse(shouldShowLocatePill(null, real.copy(approximate = true)))
    }

    // ── 4. HomePoi 距离排序字段传播 ──────────────────────────────────────

    @Test
    fun `home poi keeps center approximate and chargerKey`() {
        val poi = HomePoi(
            id = "poi-charger-kaiyuan-1-X",
            name = "乾园8",
            desc = "空闲 7/100",
            badge = "7/100",
            center = qianyuan,
            approximate = false,
            chargerKey = "zzsx|乾园8|",
        )
        assertEquals(qianyuan, poi.center)
        assertFalse(poi.approximate)
        assertEquals("zzsx|乾园8|", poi.chargerKey)

        // 默认值保持向后兼容（旧构造点只传 4 个参数）
        val legacy = HomePoi("id", "名字", "描述", "徽标")
        assertNull(legacy.center)
        assertFalse(legacy.approximate)
        assertEquals("", legacy.chargerKey)
    }

    @Test
    fun `charger poi to home poi keeps approximate flag`() {
        val sites = listOf(device("s1", free = 7, total = 100))
        val pois = ChargerPoiBuilder.build(sites, campusId = CampusMapPois.CAMPUS_KAIYUAN)
        val p = pois.single()
        // 乾园8 有实测标定坐标 → 不是近似点，chargerKey 非空（= 后端 favKey）
        assertFalse(p.approximate)
        assertTrue(p.chargerKey.isNotEmpty())
        assertEquals(p.chargerKey, p.stationKey)
        assertNotNull(p.center)
    }

    @Test
    fun `home feed does not show finished 1-8w courses when current week anchor is missing or past week 8`() {
        val study = cn.edu.haust.campusassistant.feature.study.StudyUiState(
            courses = cn.edu.haust.campusassistant.feature.study.CourseTableData(
                term = "2026-2027学年1学期",
                courses = listOf(
                    cn.edu.haust.campusassistant.feature.study.CourseItem(
                        no = "1",
                        code = "CS100",
                        name = "已结课导论",
                        teacher = "李老师",
                        weeks = "1-8周",
                        slots = listOf(
                            cn.edu.haust.campusassistant.feature.study.CourseSlot(
                                weeks = "1-8周",
                                weekday = 1,
                                periods = listOf(1, 2),
                                room = "开元公教1-101",
                            ),
                        ),
                    ),
                ),
                fetchedAt = 1L,
            ),
        )
        val monday = java.time.LocalDate.of(2026, 12, 14)
        val feed = Feed(devices = emptyList(), busy = false, timestamp = 1L)

        val unknown = feed.home(
            study = study,
            prefs = cn.edu.haust.campusassistant.core.datastore.UserPreferences(weekAnchorWeek = 0, weekAnchorMonday = ""),
            today = monday,
            now = java.time.LocalTime.of(8, 30),
        )
        assertEquals(0, unknown.week)
        assertTrue(unknown.classes.isEmpty())
        assertNull(unknown.focus)

        val week9 = feed.home(
            study = study,
            prefs = cn.edu.haust.campusassistant.core.datastore.UserPreferences(weekAnchorWeek = 9, weekAnchorMonday = "2026-12-14"),
            today = monday,
            now = java.time.LocalTime.of(8, 30),
        )
        assertEquals(9, week9.week)
        assertTrue(week9.classes.isEmpty())

        val week8 = feed.home(
            study = study,
            prefs = cn.edu.haust.campusassistant.core.datastore.UserPreferences(weekAnchorWeek = 8, weekAnchorMonday = "2026-12-14"),
            today = monday,
            now = java.time.LocalTime.of(8, 30),
        )
        assertEquals(8, week8.week)
        assertEquals(1, week8.classes.size)
        assertEquals("已结课导论", week8.classes.first().name)
    }

    // ── 5. 首页首屏骨架屏条件（App.tsx:2701-2702）────────────────────────

    @Test
    fun `initial skeleton only when logged out and every data source empty`() {
        fun skeleton(
            demoMode: Boolean = false,
            syncMessage: String = "",
            refreshing: Boolean = true,
            loggedIn: Boolean = false,
            hasTable: Boolean = false,
            noticesEmpty: Boolean = true,
            chargersEmpty: Boolean = true,
            cardMissing: Boolean = true,
            airconMissing: Boolean = true,
        ) = homeInitialSkeleton(
            demoMode, syncMessage, refreshing, loggedIn, hasTable,
            noticesEmpty, chargersEmpty, cardMissing, airconMissing,
        )
        assertTrue(skeleton())
        // 登录成功后即使课表尚未同步，也不再显示骨架屏，显示「已登录，正在同步今日课表…」
        assertFalse(skeleton(loggedIn = true))
        // 已有任一数据/通知/充电桩/校园卡/空调、非刷新态或正在同步/演示时都不是 initialSkeleton
        assertFalse(skeleton(demoMode = true))
        assertFalse(skeleton(syncMessage = "正在验证校园账号登录…"))
        assertFalse(skeleton(refreshing = false))
        assertFalse(skeleton(hasTable = true))
        assertFalse(skeleton(noticesEmpty = false))
        assertFalse(skeleton(chargersEmpty = false))
        assertFalse(skeleton(cardMissing = false))
        assertFalse(skeleton(airconMissing = false))
    }
    @Test fun schoolSyncMessagesDistinguishVerificationFromVerifiedRefresh() {
        assertEquals("正在验证校园账号登录…", HomeSyncStage.LOGGING_IN.message(false))
        assertEquals("正在同步课表与考试…", HomeSyncStage.ACADEMIC.message(false))
        assertEquals("已登录（示例） · 正在同步课表与考试…", HomeSyncStage.ACADEMIC.message(true, "示例"))
        assertEquals("已登录 · 正在同步校园通知…", HomeSyncStage.NOTICES.message(true))
        assertEquals("已登录 · 正在同步校园卡与充电桩…", HomeSyncStage.SERVICES.message(true))
    }

    @Test fun academicBannerDoesNotContradictCompletedOrFailedCourseState() {
        val initial = StudyUiState(eamsBusy = true, eamsCourseBusy = true, schoolSessionVerified = true)
        val stage = HomeSyncStage.ACADEMIC
        assertEquals("已登录 · 正在同步课表与考试…", stage.bannerFor(initial))
        assertEquals("已登录 · 正在同步考试安排…", stage.bannerFor(initial.copy(eamsCourseBusy = false, eamsExamBusy = true)))
        assertEquals("", stage.bannerFor(initial.copy(eamsCourseBusy = false, eamsExamBusy = true, eamsCourseError = "课表请求失败")))
        assertEquals("", stage.bannerFor(initial.copy(eamsCourseBusy = false, eamsBusy = false)))
    }

}
