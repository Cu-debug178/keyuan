package cn.edu.haust.campusassistant.ui.screen.home
import cn.edu.haust.campusassistant.data.StationFixture

object HomeFixture {

    const val DAY_TEXT: String = "周三"
    const val DATE_TEXT: String = "11月25日"
    const val WEEK: Int = 12

    // ── 焦点卡 ────────────────────────────────────────────────────────────

    /**
     * 正在上课「高等数学（上）」08:00–09:40。
     * 09:10 距 09:40 还有 30 分钟；今天共 3 段课（1-2 / 5-6 / 7-8）。
     */
    val focus: HomeFocus = HomeFocus(
        phase = HomeFocusPhase.CURRENT,
        start = "08:00",
        end = "09:40",
        sessions = listOf(
            HomeSession(
                id = "demo-math-1",
                name = "高等数学（上）",
                room = "开元公教2-201",
                teacher = "张老师",
            ),
        ),
        minutesLeft = 30,
        remainingToday = 3,
    )

    // ── 考试 ──────────────────────────────────────────────────────────────

    /** 「数据结构与算法」2026-12-01 09:00-11:00 开元公教3-305，距 11/25 还有 6 天。 */
    val exam: HomeExam = HomeExam(
        name = "数据结构与算法",
        timeRange = "2026-12-01 · 09:00-11:00",
        room = "开元公教3-305",
        daysLeft = 6,
    )

    // ── 通知（3 条未读）───────────────────────────────────────────────────

    val notices: List<HomeNotice> = listOf(
        HomeNotice(
            id = "demo-jwc-1",
            title = "关于2026-2027学年第一学期期末考试安排的通知",
            source = "教务处",
            dateText = "11月25日",
            unread = true,
        ),
        HomeNotice(
            id = "demo-school-1",
            title = "关于冬季供暖与校园安全巡查的通知",
            source = "全校通知",
            dateText = "11月24日",
            unread = true,
        ),
        HomeNotice(
            id = "demo-news-1",
            title = "我校学子在全国大学生学科竞赛中喜获佳绩",
            source = "校园新闻",
            dateText = "11月23日",
            unread = true,
        ),
    )

    val unreadCount: Int = notices.count { it.unread }

    // ── 今日课表（3 段）───────────────────────────────────────────────────

    /**
     * 冬季作息（`adapters.ts:151-167` 的第二套）：
     * 1-2 节 08:00–09:40，5-6 节 14:00–15:35，7-8 节 15:55–17:35。
     *
     * 课名/教室/教师取自 `demoData.ts:37-70`；`category` 一律走 [categoryOf] 推断，
     * 与参考站 `adapters.ts:542` 的 `cat: categoryOf(c)` 一致 —— 不要手填。
     */
    val classes: List<HomeClass> = listOf(
        HomeClass(
            id = "demo-math-1",
            period = "第 1-2 节",
            name = "高等数学（上）",
            room = "开元公教2-201",
            teacher = "张老师",
            timeRange = "08:00–09:40",
            phase = HomeClassPhase.CURRENT,
            category = categoryOf("高等数学（上）", "公共基础"),
        ),
        HomeClass(
            id = "demo-code-1",
            period = "第 5-6 节",
            name = "数据结构与算法",
            room = "工科2-405",
            teacher = "李老师",
            timeRange = "14:00–15:35",
            phase = HomeClassPhase.UPCOMING,
            category = categoryOf("数据结构与算法", "专业必修"),
        ),
        HomeClass(
            id = "demo-mech-1",
            period = "第 7-8 节",
            name = "工程力学",
            room = "工科1-302",
            teacher = "陈老师",
            timeRange = "15:55–17:35",
            phase = HomeClassPhase.UPCOMING,
            category = categoryOf("工程力学", "专业必修"),
        ),
    )

    // ── 电费 / 校园卡 ─────────────────────────────────────────────────────

    /** gallery/06-campus-services.png：26.5 度 / 嘉园12号楼 318室 / 更新于 11/25 09:10。 */
    val aircon: HomePowerReading = HomePowerReading(
        label = "空调电量",
        room = "嘉园12号楼 318室",
        value = 26.5,
        unit = "度",
        syncText = "更新于 11/25 09:10",
    )

    /**
     * 宿舍照明电费：gallery 未展示（演示只绑了空调），所以不编读数。
     * UI 拿到 `null` + [HomePowerTab.DORM] 时按「未绑定」分支渲染（`Home.tsx:1439-1441`）。
     */
    val dorm: HomePowerReading? = null

    val cardBalance: String = "86.40"
    val cardSyncText: String = "同步于 11/25 09:10"

    // ── 充电桩（由 StationFixture 求和，保证与列表页一致）──────────────────────

    val chargerFree: Int = StationFixture.stations.sumOf { it.freePorts }
    val chargerTotal: Int = StationFixture.stations.sumOf { it.totalPorts }

    // ── 汇总状态 ──────────────────────────────────────────────────────────

    val state: HomeUiState = HomeUiState(
        dayText = DAY_TEXT,
        dateText = DATE_TEXT,
        week = WEEK,
        focus = focus,
        exam = exam,
        unreadCount = unreadCount,
        notices = notices,
        classes = classes,
        // 学习通待办：原生端没有学习通通道，按「未接入」保持 null（Home.tsx:803 不渲染）
        todoCount = null,
        powerTab = HomePowerTab.AIRCON,
        aircon = aircon,
        dorm = dorm,
        chargerFree = chargerFree,
        chargerTotal = chargerTotal,
        chargerStale = false,
        chargerLoading = false,
        cardBalance = cardBalance,
        cardSyncText = cardSyncText,
    )

    // ── 地图底栏分类胶囊（Home.tsx:949-961）──────────────────────────────

    /** 快递点。数据来自 `campus-map.ts:92-140` 的真实 POI 说明与徽标。 */
    val expressPois: List<HomePoi> = listOf(
        HomePoi(
            id = "poi-express-jiayuan",
            name = "嘉园快递点",
            desc = "代收：极兔（全科大）。位于嘉园 12 号楼附近。",
            badge = "极兔",
        ),
        HomePoi(
            id = "poi-express-jingyuan6",
            name = "菁园6号楼快递点",
            desc = "代收：申通（地址填写菁园 / 嘉园 / 科大）。",
            badge = "申通",
        ),
        HomePoi(
            id = "poi-express-jingyuan11",
            name = "菁园11号楼快递点",
            desc = "代收：京东（地址写科大 / 菁园）、顺丰（地址写菁园）。",
            badge = "京东/顺丰",
        ),
        HomePoi(
            id = "poi-express-qianyuan-street",
            name = "乾园商业街快递点",
            desc = "代收：圆通、中通、韵达、丹鸟、邮政、京东（嘉园 / 乾园）、顺丰（科大 / 嘉园 / 菁园）。",
            badge = "圆通/中通等",
        ),
        HomePoi(
            id = "poi-express-qianyuan-cabin",
            name = "乾园小木屋快递点",
            desc = "位于乾园商业街东侧；代收：申通（地址填写科大 / 嘉园 / 乾园）。",
            badge = "申通",
        ),
    )

    /** 澡堂 / 浴池。数据来自 `campus-map.ts:60-90`。 */
    val bathPois: List<HomePoi> = listOf(
        HomePoi(
            id = "poi-bath-qianyuan",
            name = "乾园浴池",
            desc = "营业 10:00–21:00（冬季 20:30 / 夏季 21:00 停止发钥匙）；需在入口圈存机圈存浴资（与嘉园不通用），有插座可带吹风机。",
            badge = "10:00-21:00",
        ),
        HomePoi(
            id = "poi-bath-jiayuan",
            name = "嘉园浴池",
            desc = "营业 10:00–21:00；有锁柜需 20 元现金押金，无锁柜可自带锁；需在入口圈存机圈存浴资（与乾园不通用），可自带吹风机。",
            badge = "10:00-21:00",
        ),
        HomePoi(
            id = "poi-bath-jingyuan",
            name = "菁园楼内浴室",
            desc = "菁园 1–14 号楼每栋一楼均设有浴室，使用「大白U帮」App 充值预约（最低充值 30 元，余额可退）。",
            badge = "大白U帮",
        ),
    )

    /**
     * 充电桩 POI。对应 `Home.tsx:125-202` 的 `buildChargerPois()`。
     *
     * 直接从 [StationFixture.stations] 生成，保证首页 tile、充电桩列表页、地图胶囊三处数字同源。
     * 徽标是「空闲 / 总数」；离线站（`totalPorts == 0`）显示「未接入」，
     * 与 `Home.tsx:134` 的「待同步」同义。
     */
    val chargerPois: List<HomePoi> = StationFixture.stations.map { station ->
        val offline = station.totalPorts == 0
        HomePoi(
            id = "poi-charger-${station.provider}-${station.id}",
            name = "${station.name}充电桩",
            desc = if (offline) {
                "${station.name}暂未接入实时数据，下拉刷新后再看空闲数。"
            } else {
                "实时空闲 ${station.freePorts} / 共 ${station.totalPorts} 桩（${station.chargingPorts} 桩充电中）。"
            },
            badge = if (offline) "未接入" else "${station.freePorts}/${station.totalPorts}",
        )
    }

    // ── 地图地点（选中浮卡 + 搜索结果）──────────────────────────────────

    /**
     * 地图地点。名称与坐标来自 `data/kaiyuan-campus.json` / `campus-map.ts` 的真实开元校区数据，
     * 顺序是 `(经度, 纬度)`。
     *
     * 只放首页演示会用到的子集（4 栋教学楼、2 栋宿舍、1 个餐厅、3 个快递点、3 个澡堂、3 处充电桩）。
     * 充电桩坐标用 `campus-map.ts:272-284` 的实测点位，数字与 [StationFixture] 对应站点一致。
     */
    val mapPlaces: List<HomeMapPlace> = listOf(
        // 教学楼（badge / desc 留空：Home.tsx 会回退到分类名、并隐藏空 desc）
        HomeMapPlace("gongjiao-2", "公教2教学楼", HomePlaceCategory.TEACHING, "", "", 112.41418 to 34.60268),
        HomeMapPlace("gongjiao-3", "公教3教学楼", HomePlaceCategory.TEACHING, "", "", 112.41598 to 34.60292),
        HomeMapPlace("gongke-1", "工科1号楼", HomePlaceCategory.TEACHING, "", "", 112.420265 to 34.604896),
        HomeMapPlace("gongke-2", "工科2号楼", HomePlaceCategory.TEACHING, "", "", 112.422557 to 34.605312),

        // 宿舍
        HomeMapPlace("b-953701664", "嘉园12号楼", HomePlaceCategory.DORM, "", "", 112.41101 to 34.604189),
        HomeMapPlace("b-1572164068", "菁园12号楼", HomePlaceCategory.DORM, "", "", 112.414659 to 34.598277),

        // 餐厅
        HomeMapPlace("b-953701649", "菁园餐厅", HomePlaceCategory.CANTEEN, "", "", 112.409906 to 34.601992),

        // 快递点（与 [expressPois] 一一对应，坐标取自 campus-map.ts:92-140）
        HomeMapPlace("poi-express-jiayuan", "嘉园快递点", HomePlaceCategory.EXPRESS, "代收：极兔（全科大）。位于嘉园 12 号楼附近。", "极兔", 112.41085 to 34.60418),
        HomeMapPlace("poi-express-jingyuan6", "菁园6号楼快递点", HomePlaceCategory.EXPRESS, "代收：申通（地址填写菁园 / 嘉园 / 科大）。", "申通", 112.41297 to 34.59718),
        HomeMapPlace("poi-express-jingyuan11", "菁园11号楼快递点", HomePlaceCategory.EXPRESS, "代收：京东（地址写科大 / 菁园）、顺丰（地址写菁园）。", "京东/顺丰", 112.414053 to 34.596929),
        HomeMapPlace("poi-express-qianyuan-street", "乾园商业街快递点", HomePlaceCategory.EXPRESS, "代收：圆通、中通、韵达、丹鸟、邮政、京东（嘉园 / 乾园）、顺丰。", "圆通/中通等", 112.42270 to 34.60305),
        HomeMapPlace("poi-express-qianyuan-cabin", "乾园小木屋快递点", HomePlaceCategory.EXPRESS, "位于乾园商业街东侧；代收：申通（地址填写科大 / 嘉园 / 乾园）。", "申通", 112.42365 to 34.60312),

        // 澡堂
        HomeMapPlace("poi-bath-jiayuan", "嘉园浴池", HomePlaceCategory.BATH, "营业 10:00–21:00；有锁柜需 20 元现金押金，无锁柜可自带锁。", "10:00-21:00", 112.40935 to 34.60488),
        HomeMapPlace("poi-bath-qianyuan", "乾园浴池", HomePlaceCategory.BATH, "营业 10:00–21:00（冬季 20:30 停止发钥匙）；需在入口圈存机圈存浴资。", "10:00-21:00", 112.423986 to 34.602348),
        HomeMapPlace("poi-bath-jingyuan", "菁园楼内浴室", HomePlaceCategory.BATH, "菁园 1–14 号楼每栋一楼均设有浴室，使用「大白U帮」App 充值预约。", "大白U帮", 112.4130 to 34.5975),

        // 充电桩：**从 chargerPois 派生，不手写第二份**。
        // 手写会导致 id 与 chargerPois 的 `poi-charger-{provider}-{id}` 规则分叉，
        // 于是「地图上的充电桩点」与「胶囊里的充电桩列表」变成两批互不相认的对象
        // （这个 bug 已被 HomeFixtureTest.poi categories line up 抓到）。
        // 坐标用 KAIYUAN_CHARGER_CENTERS 的实测值（campus-map.ts:272-284）。
    ) + chargerPois.map { poi ->
        // 站点名形如「菁园12号楼充电桩」→ 反查 StationFixture 拿坐标
        val station = StationFixture.stations.firstOrNull { poi.name == "${it.name}充电桩" }
        HomeMapPlace(
            id = poi.id,
            name = poi.name,
            category = HomePlaceCategory.CHARGER,
            desc = poi.desc,
            badge = poi.badge,
            // Station 的经纬度可为空（契约 §4.6：无坐标不得编造）。
            // 两者都有才给出 Pair，否则 null —— 地图上就不落这个点。
            center = station?.let { st ->
                val lat = st.latitude
                val lon = st.longitude
                if (lat != null && lon != null) lon to lat else null
            },
        )
    }

    /** 搜索演示结果（`Home.tsx:324-328` 正常是从 `mapPlaces` 按关键词过滤，这里给一组示例）。 */
    val searchResults: List<HomeSearchResult> = listOf(
        HomeSearchResult("gongjiao-2", "公教2教学楼", "", HomePlaceCategory.TEACHING),
        HomeSearchResult("gongke-2", "工科2号楼", "", HomePlaceCategory.TEACHING),
        HomeSearchResult("b-953701664", "嘉园12号楼", "", HomePlaceCategory.DORM),
        HomeSearchResult("poi-express-jiayuan", "嘉园快递点", "极兔", HomePlaceCategory.EXPRESS),
        HomeSearchResult("poi-bath-jiayuan", "嘉园浴池", "10:00-21:00", HomePlaceCategory.BATH),
    ) + mapPlaces.filter { it.category == HomePlaceCategory.CHARGER }.map { p ->
        // 充电桩的搜索行也从 mapPlaces 派生，避免 id 规则再次分叉
        HomeSearchResult(p.id, p.name, p.badge, p.category)
    }

    // ── 选中建筑里的课程小胶囊（Home.tsx:330-333、881-889）───────────────

    /**
     * key = [HomeMapPlace.id]，value = 该建筑今天的课。
     * 文案按 `Home.tsx:885` 的格式预先拼好。
     */
    val classChips: Map<String, List<HomeClassChip>> = mapOf(
        "gongjiao-2" to listOf(
            HomeClassChip("demo-math-1", "第 1-2 节 · 高等数学（上）（开元公教2-201）"),
        ),
        "gongke-2" to listOf(
            HomeClassChip("demo-code-1", "第 5-6 节 · 数据结构与算法（工科2-405）"),
        ),
        "gongke-1" to listOf(
            HomeClassChip("demo-mech-1", "第 7-8 节 · 工程力学（工科1-302）"),
        ),
    )
}
