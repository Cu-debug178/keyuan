package top.qianze.campus.ui.screen.home

/**
 * 3D 校园地图的地点数据 —— 逐条迁移 `campus-map.ts:5-260` 与 `Home.tsx:125-202`。
 *
 * ## 为什么要有 [MapPlace] 这一层
 * 地图上要画的东西有两类：
 *   1. **建筑**（来自 `kaiyuan-campus.json` 的 `buildings` 图层，有 3D 高度与轮廓）
 *   2. **POI**（浴池 / 快递 / 校门 / 失物招领 / 服务大厅 / 充电桩，只在 `campus-map.ts` 里手写）
 * 它们的共同点只有「id / 名字 / 分类 / 坐标」四样，其余属性完全不同。
 * 用 [MapPlace] 统一后，标签引擎与选中浮卡只认这一种模型。
 *
 * ## 分类是**原始字符串**不是枚举
 * 标签圆点要按 11 类着色（`app.css:2811-2820`），而 UI 枚举 [HomePlaceCategory]
 * 只有 7 类。如果这里也用枚举，`gate` / `library` / `sports` 会塌成 `OTHER`，
 * 校门就丢掉蓝色圆点。所以 [MapPlace.category] 保留 GeoJSON 的原值，
 * 只在转成选中浮卡时经 [HomeMapAdapter.categoryOf] 映射。
 */
data class MapPlace(
    val id: String,
    val name: String,
    /** GeoJSON 原始分类：teaching / library / lab / dining / sports / dorm / bath / express / charger / gate / admin / other */
    val category: String,
    /** 说明文案；空串表示没有补充说明（参考站 `desc?: string`） */
    val desc: String = "",
    /** 徽标；null 表示不渲染（参考站 `badge?: string`） */
    val badge: String? = null,
    /** **WGS84** 坐标 `(经度, 纬度)`。与 `kaiyuan-campus.json` 同一坐标系 */
    val center: Pair<Double, Double>,
    val height: Float = 10f,
    /** 是否来自 `KAIYUAN_POIS` 常量（不是建筑图层） */
    val isPoi: Boolean = false,
    /** 仅充电桩：站点的跨端主键，供选中后跳详情 */
    val stationKey: String = "",
)

object CampusMapPois {

    // ── 分类圆点色（`app.css:2804-2820`）──────────────────────────────
    private val CATEGORY_DOT_COLORS = mapOf(
        "teaching" to "#5B6CF0",
        "library" to "#0EA5E9",
        "lab" to "#9B5DE5",
        "dining" to "#F59E0B",
        "sports" to "#10B981",
        "dorm" to "#64748B",
        "bath" to "#06B6D4",
        "express" to "#EC6F78",
        "charger" to "#14B8A6",
        "gate" to "#3B82F6",
    )

    /** 分类圆点色；未知分类回退 `#64748B`（参考站默认值）。 */
    fun dotColor(category: String): String = CATEGORY_DOT_COLORS[category] ?: "#64748B"

    // ── 生活服务 POI（`campus-map.ts:63-230`，16 条逐字）──────────────

    val POIS: List<MapPlace> = listOf(
        MapPlace("poi-bath-qianyuan", "乾园浴池", "bath",
            "营业 10:00–21:00（冬季 20:30 / 夏季 21:00 停止发钥匙）；需在入口圈存机圈存浴资（与嘉园不通用），有插座可带吹风机。",
            "10:00-21:00", 112.423986 to 34.602348, height = 12f, isPoi = true),
        MapPlace("poi-bath-jiayuan", "嘉园浴池", "bath",
            "营业 10:00–21:00；有锁柜需 20 元现金押金，无锁柜可自带锁；需在入口圈存机圈存浴资（与乾园不通用），可自带吹风机。",
            "10:00-21:00", 112.40935 to 34.60488, height = 12f, isPoi = true),
        MapPlace("poi-bath-jingyuan", "菁园楼内浴室", "bath",
            "菁园 1–14 号楼每栋一楼均设有浴室，使用「大白U帮」App 充值预约（最低充值 30 元，余额可退）。",
            "大白U帮", 112.4130 to 34.5975, height = 12f, isPoi = true),
        MapPlace("poi-express-jiayuan", "嘉园快递点", "express",
            "代收：极兔（全科大）。位于嘉园 12 号楼附近。",
            "极兔", 112.41085 to 34.60418, isPoi = true),
        MapPlace("poi-express-jingyuan6", "菁园6号楼快递点", "express",
            "代收：申通（地址填写菁园 / 嘉园 / 科大）。",
            "申通", 112.41297 to 34.59718, isPoi = true),
        MapPlace("poi-express-jingyuan11", "菁园11号楼快递点", "express",
            "代收：京东（地址写科大 / 菁园）、顺丰（地址写菁园）。",
            "京东/顺丰", 112.414053 to 34.596929, isPoi = true),
        MapPlace("poi-express-qianyuan-street", "乾园商业街快递点", "express",
            "代收：圆通、中通、韵达、丹鸟、邮政、京东（嘉园 / 乾园）、顺丰（科大 / 嘉园 / 菁园）。",
            "圆通/中通等", 112.42270 to 34.60305, isPoi = true),
        MapPlace("poi-express-qianyuan-cabin", "乾园小木屋快递点", "express",
            "位于乾园商业街东侧；代收：申通（地址填写科大 / 嘉园 / 乾园）。",
            "申通", 112.42365 to 34.60312, isPoi = true),
        MapPlace("poi-gate-north", "开元校区北门", "gate",
            "开元大道 263 号主校门，机动车与访客预约主出入口。",
            null, 112.415912 to 34.610098, height = 8f, isPoi = true),
        MapPlace("poi-gate-small-north", "开元校区小北门", "gate",
            "紧邻嘉园生活区，步行、骑行与外卖快捷通道。",
            null, 112.411445 to 34.607468, height = 8f, isPoi = true),
        MapPlace("poi-gate-west", "开元校区西门", "gate",
            "靠近菁园与嘉园西侧，人员快捷出入口。",
            null, 112.409011 to 34.60046, height = 8f, isPoi = true),
        MapPlace("poi-lost-jiayuan", "嘉园失物招领（学区之家）", "other",
            "位于嘉园 10 号楼二楼「学区之家」，开放时间：周一至周五 8:00–18:00。",
            "失物招领", 112.410719 to 34.604723, isPoi = true),
        MapPlace("poi-lost-jingyuan", "菁园失物招领（农科1号楼116）", "other",
            "位于农科 1 号楼 116 室，开放时间：周一至周日 8:00–18:00。",
            "失物招领", 112.414462 to 34.599767, isPoi = true),
        MapPlace("poi-lost-qianyuan", "乾园失物招领（一站式服务中心）", "other",
            "位于乾园 8 号楼一楼「一站式服务中心」，开放时间：周一至周日 7:00–22:00。",
            "失物招领", 112.422179 to 34.601926, isPoi = true),
        MapPlace("poi-hall-net", "网络信息中心服务大厅", "other",
            "位于开元校区图书馆二楼，可现场办理校园网缴费、账号与一卡通相关业务。",
            "校园网", 112.415134 to 34.608489, height = 12f, isPoi = true),
        MapPlace("poi-hall-jiayuan", "嘉园一卡通自助服务大厅", "other",
            "位于嘉园餐厅一楼，支持一卡通自助领款、补卡与挂失等服务。",
            "一卡通", 112.40935 to 34.604618, isPoi = true),
    )

    // ── 建筑指南贴士（`campus-map.ts:232-246`，19 条逐字）────────────

    private val BUILDING_TIPS: Map<String, String> = mapOf(
        "图书馆" to "二楼设网络信息中心服务大厅；阅览室座位无需预约、无人即可入座，馆内校园网免费。",
        "公教4教学楼" to "考研自习室：4-301 / 4-302 / 4-305 多媒体教室（每间约 266 座）。",
        "公教5教学楼" to "考研自习室：5-502 多媒体教室（约 200 座）。",
        "校医院" to "大学生普通门诊可按规定报销，就诊请携带校园一卡通与医保凭证。",
        "嘉园餐厅" to "一楼设一卡通自助服务大厅；餐厅免费覆盖校园 Wi-Fi，支持一卡通或扫码付款。",
        "菁园餐厅" to "原第二学生食堂；餐厅免费覆盖校园 Wi-Fi，支持一卡通或二维码付款。",
        "乾元餐厅" to "餐厅免费覆盖校园 Wi-Fi，支持一卡通或二维码付款。",
        "嘉园1号楼" to "六人间 · 上床下桌；网口 100M，寝室电费在入口刷卡机充值，空调电费在「我i科大」充值。",
        "嘉园2号楼" to "六人间 · 上下铺 · 独卫；网口 100M，寝室电费入口刷卡机充值，空调电费「我i科大」充值。",
        "嘉园3号楼" to "四人间 · 上床下桌 · 独卫；网口 100M，寝室电费入口刷卡机充值，空调电费「我i科大」充值。",
        "嘉园4号楼" to "四人间 · 上床下桌 · 独卫；网口 100M，寝室电费入口刷卡机充值，空调电费「我i科大」充值。",
        "嘉园5号楼" to "六人间 · 上床下桌；网口 100M，寝室电费入口刷卡机充值，空调电费「我i科大」充值。",
        "嘉园6号楼" to "六人间 · 上下铺 · 独卫；网口 100M，寝室电费入口刷卡机充值，空调电费「我i科大」充值。",
        "嘉园7号楼" to "六人间 · 上下铺 · 独卫；网口 100M，寝室电费入口刷卡机充值，空调电费「我i科大」充值。",
        "嘉园8号楼" to "六人间 · 上下铺 · 独卫；网口 100M，寝室电费入口刷卡机充值，空调电费「我i科大」充值。",
        "嘉园9号楼" to "六人间 · 上下铺 · 独卫；网口 100M，寝室电费入口刷卡机充值，空调电费「我i科大」充值。",
        "嘉园10号楼" to "四人间 · 上床下桌 · 独卫；二楼设嘉园失物招领「学区之家」（周一至周五 8:00–18:00）。",
        "嘉园11号楼" to "四人间 · 上床下桌 · 独卫；网口 100M，寝室电费入口刷卡机充值，空调电费「我i科大」充值。",
        "嘉园12号楼" to "四人间 · 上床下桌 · 独卫；楼下附近设有嘉园极兔快递点。",
    )

    /** `campus-map.ts:247-259` 的 `getBuildingGuideTip`（含乾园/菁园正则规则）。 */
    fun guideTip(name: String): String? {
        BUILDING_TIPS[name]?.let { return it }
        if (Regex("^乾园\\d+号楼$").matches(name)) {
            val extra = if (name == "乾园8号楼") "一楼设「一站式服务中心」与失物招领（7:00–22:00）；" else ""
            return extra + "六人间 · 上下铺 · 独卫；千兆 1000M 网口，1/5 层有自动售货机，寝室与空调电费均可在「我i科大」充值。"
        }
        if (Regex("^菁园\\d+号楼$").matches(name)) {
            val fourBed = Regex("^菁园(3|6|10|11)号楼$").matches(name)
            val extra = when (name) {
                "菁园6号楼" -> "楼下有申通快递点；"
                "菁园11号楼" -> "楼下有京东/顺丰快递点；"
                else -> ""
            }
            return extra + (if (fourBed) "四人间 · 上床下桌 · 独卫" else "六人间") +
                "；每栋一楼设浴室（「大白U帮」预约），网口 100M。"
        }
        return null
    }

    // ── 园区/站点兜底中心（`campus-map.ts:262-284`）───────────────────

    /** 园区中心；`LinkedHashMap` 保持插入顺序（参考站「首个包含的园区名命中即停」依赖此顺序）。 */
    val AREA_CENTERS: Map<String, Pair<Double, Double>> = linkedMapOf(
        "小北门" to (112.411539 to 34.607693),
        "德园" to (112.420378 to 34.61027),
        "嘉园" to (112.4104 to 34.6054),
        "菁园" to (112.413342 to 34.597393),
        "乾园" to (112.4218 to 34.6024),
        "开元" to (112.415295 to 34.602624),
    )

    /**
     * 智惠充电实测站点坐标（`campus-map.ts:272-284`）。
     *
     * 键是参考站后台的 `name`（如「乾园8号楼」）。本端后端返回的名字带
     * 「河科大开元校区」前缀，所以查找前先经 [normalizeStationName] 归一。
     */
    val CHARGER_CENTERS: Map<String, Pair<Double, Double>> = linkedMapOf(
        "乾园1号楼" to (112.42082 to 34.60305),
        "乾园8号楼" to (112.422179 to 34.60178),
        "嘉园4号楼" to (112.409512 to 34.60618),
        "菁园1号楼" to (112.411856 to 34.597912),
        "菁园12号楼" to (112.414658 to 34.598374),
        "德园1号楼" to (112.420791 to 34.611819),
        "德园2号楼" to (112.420031 to 34.611343),
        "致远楼1" to (112.41195 to 34.60162),
        "致远楼2" to (112.41230 to 34.60162),
        "小北门大功率1" to (112.410467 to 34.607294),
        "小北门大功率2" to (112.410655 to 34.607429),
        "小北门大功率3" to (112.410835 to 34.607584),
    )

    /**
     * 站点名归一：去掉后端前缀与「充电桩/充电站/充电点」后缀。
     *
     * 例：`河科大开元校区乾园8充电桩` → `乾园8`；`河科大开元校区乾园8号楼` → `乾园8号楼`。
     */
    fun normalizeStationName(raw: String): String {
        var s = raw.trim()
        listOf("河科大开元校区", "河南科技大学开元校区", "开元校区").forEach {
            if (s.startsWith(it)) s = s.removePrefix(it)
        }
        listOf("充电桩", "充电站", "充电点").forEach {
            if (s.endsWith(it)) s = s.removeSuffix(it)
        }
        return s.trim()
    }

    /**
     * 按站点名查实测坐标（`campus-map.ts:272-284` 的 `KAIYUAN_CHARGER_CENTERS`）。
     *
     * 匹配顺序：归一后精确 → 补「号楼」→ 双向前缀。
     * 例：`河科大开元校区乾园8充电桩` → 归一 `乾园8` → 补 `乾园8号楼` → 命中实测点。
     */
    fun measuredChargerCenter(name: String): Pair<Double, Double>? {
        val n = normalizeStationName(name)
        if (n.isEmpty()) return null
        CHARGER_CENTERS[n]?.let { return it }
        CHARGER_CENTERS[n + "号楼"]?.let { return it }
        return CHARGER_CENTERS.entries
            .firstOrNull { (k, _) -> k.startsWith(n) || n.startsWith(k) }
            ?.value
    }

    // ── 组装 ──────────────────────────────────────────────────────────

    /**
     * 把建筑 + 生活 POI + 充电站点拼成地图地点全集（`Home.tsx:298-308`）。
     *
     * @param buildings 来自 `kaiyuan-campus.json` 的建筑（未命名/context 的会被排除）
     * @param chargerPois 已带坐标的充电站点（[ChargerPoiBuilder.build] 的产物）
     */
    fun all(buildings: List<CampusMapData.Building>, chargerPois: List<ChargerPoi>): List<MapPlace> {
        val named = buildings.filter { it.name.isNotBlank() && !it.context }
        val names = named.map { it.name }.toSet()
        val merged = named.map { b ->
            val poi = POIS.firstOrNull { it.name == b.name }
            MapPlace(
                id = b.id,
                name = b.name,
                category = b.category,
                desc = poi?.desc ?: guideTip(b.name).orEmpty(),
                badge = poi?.badge,
                center = b.center,
                height = b.height,
            )
        }
        val extras = POIS.filter { it.name !in names }
        val chargers = chargerPois.map { p ->
            MapPlace(
                id = p.id,
                name = p.label,
                category = "charger",
                desc = p.desc,
                badge = p.badge,
                center = p.center ?: AREA_CENTERS.getValue("开元"),
                isPoi = true,
                stationKey = p.stationKey,
            )
        }
        return merged + extras + chargers
    }

    /**
     * 可见地点筛选（`Home.tsx:310-322`）—— 搜索优先于分类筛选。
     *
     * @param filter 非 null 时只保留该分类；null = 「全部」，排除快递/澡堂/充电桩
     * @param query 搜索串；非空时忽略 [filter]，按名称/分类标签/徽标/说明做子串匹配
     */
    fun visible(
        places: List<MapPlace>,
        filter: HomePoiFilter?,
        query: String,
    ): List<MapPlace> {
        val q = query.trim()
        if (q.isNotEmpty()) {
            return places.filter { p ->
                val hay = "${p.name} ${CampusMapData.categoryLabel(p.category)} ${p.badge.orEmpty()} ${p.desc}"
                hay.contains(q, ignoreCase = true)
            }
        }
        val raw = when (filter) {
            HomePoiFilter.EXPRESS -> "express"
            HomePoiFilter.BATH -> "bath"
            HomePoiFilter.CHARGER -> "charger"
            null -> return places.filter { it.category !in EXCLUDED_WHEN_ALL }
        }
        return places.filter { it.category == raw }
    }

    /** 「全部」态下不画的三类（由底部胶囊按需展开时才上图）。 */
    private val EXCLUDED_WHEN_ALL = setOf("express", "charger", "bath")

    /** 按 id 找地点（搜索结果 / 胶囊 chip 选中都走这里）。 */
    fun find(places: List<MapPlace>, id: String): MapPlace? = places.firstOrNull { it.id == id }

    /**
     * 搜索结果（`Home.tsx:324-328`）：可见地点前 8 条，转成轻量行。
     *
     * 注意与旧 [HomeMapAdapter.search] 的差异：旧实现只搜建筑图层，
     * 校门/失物招领/充电站都搜不到。这里搜的是地图上的**全部**地点。
     */
    fun search(places: List<MapPlace>, query: String): List<HomeSearchResult> {
        val q = query.trim()
        if (q.isEmpty()) return emptyList()
        return places.asSequence()
            .filter { p ->
                val label = CampusMapData.categoryLabel(p.category)
                p.name.contains(q, ignoreCase = true) ||
                    label.contains(q, ignoreCase = true) ||
                    p.badge.orEmpty().contains(q, ignoreCase = true)
            }
            .take(8)
            .map { p ->
                HomeSearchResult(
                    id = p.id,
                    name = p.name,
                    // `Home.tsx:734` 是 `item.badge || BUILDING_CATEGORY_LABEL[item.category]`，
                    // 所以回退值是**精确分类中文名**（图书馆 / 校门出入口 …），不是 7 类枚举的粗分类。
                    badge = p.badge.orEmpty().ifBlank { CampusMapData.categoryLabel(p.category) },
                    category = HomeMapAdapter.categoryOf(p.category),
                )
            }
            .toList()
    }

    /** 把地图地点转成选中浮卡模型。 */
    fun toHomeMapPlace(place: MapPlace): HomeMapPlace {
        val category = HomeMapAdapter.categoryOf(place.category)
        return HomeMapPlace(
            id = place.id,
            name = place.name,
            category = category,
            desc = place.desc,
            // `Home.tsx:864` 的 `pill` 用 `BUILDING_CATEGORY_LABEL`，不是 7 类枚举
            badge = place.badge.orEmpty().ifBlank { CampusMapData.categoryLabel(place.category) },
            center = place.center,
        )
    }
}
