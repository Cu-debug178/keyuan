package cn.edu.haust.campusassistant.ui.screen.home

/**
 * 3D 校园地图的地点数据 —— 逐条迁移 `campus-map.ts`（v0.3.4，双校区）与 `Home.tsx:298-308`。
 *
 * ## 为什么要有 [MapPlace] 这一层
 * 地图上要画的东西有两类：
 *   1. **建筑**（来自 `*-campus.json` 的 `buildings` 图层，有 3D 高度与轮廓）
 *   2. **POI**（浴池 / 快递 / 校门 / 失物招领 / 服务大厅 / 新公寓 / 天桥 / 充电桩，
 *      只在 `campus-map.ts` 里手写）
 * 它们的共同点只有「id / 名字 / 分类 / 坐标」四样，其余属性完全不同。
 * 用 [MapPlace] 统一后，标签引擎与选中浮卡只认这一种模型。
 *
 * ## 分类是**原始字符串**不是枚举
 * 标签圆点要按 11 类着色（`app.css:2804-2820`），而 UI 枚举 [HomePlaceCategory]
 * 只有 7 类。如果这里也用枚举，`gate` / `library` / `sports` 会塌成 `OTHER`，
 * 校门就丢掉蓝色圆点。所以 [MapPlace.category] 保留 GeoJSON 的原值，
 * 只在转成选中浮卡时经 [HomeMapAdapter.categoryOf] 映射。
 *
 * ## 双校区（v0.3.4）
 * | 函数 | 作用 |
 * |---|---|
 * | [POIS] | 开元校区 26 条生活服务 POI（v0.3.4 新增 10 条：德园/新公寓/体育学院/龙门实验室等） |
 * | [XIYUAN_POIS] | 西苑校区 10 条生活服务 POI |
 * | [AREA_CENTERS] / [XIYUAN_AREA_CENTERS] | 园区兜底中心 |
 * | [CHARGER_CENTERS] | 智惠充电实测站点坐标（西苑为空） |
 * | [detectCampusFromText] | 从教室 / 宿舍 / 站点名判断所属校区 |
 * | [detectDefaultCampus] | 按课表与绑定宿舍自动判断默认校区 |
 * | [matchRoomToCampusBuilding] | 跨校区教室匹配（自动识别开元 / 西苑） |
 * | [amapAppUrl] / [externalNavUrl] / [baiduAppUrl] / [baiduWebNavUrl] | 带 campusId 的导航深链 |
 * | [buildings] / [pois] / [areaCenters] / [chargerCenters] | 按校区取表 |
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
    /** **WGS84** 坐标 `(经度, 纬度)`。与 `*-campus.json` 同一坐标系 */
    val center: Pair<Double, Double>,
    val height: Float = 10f,
    /** 是否来自 `*_POIS` 常量（不是建筑图层） */
    val isPoi: Boolean = false,
    /** 仅充电桩：站点的跨端主键，供选中后跳详情 */
    val stationKey: String = "",
    /** 充电桩坐标是否来自片区兜底（不是实测/后端坐标）—— 不参与测距（`Home.tsx:1019`） */
    val approximate: Boolean = false,
)

/**
 * 跨校区教室匹配结果（`matchRoomToCampusBuilding`）。
 *
 * @property campusId 命中的校区（`kaiyuan` / `xiyuan`）
 * @property place 命中的建筑或 POI
 */
data class CampusRoomMatch(
    val campusId: String,
    val place: MapPlace,
)

object CampusMapPois {

    const val CAMPUS_KAIYUAN = CampusLayers.CAMPUS_KAIYUAN
    const val CAMPUS_XIYUAN = CampusLayers.CAMPUS_XIYUAN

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

    // ── 开元生活服务 POI（`campus-map.ts:63-340`，26 条）──────────────────

    val POIS: List<MapPlace> = listOf(
        // 原有 16 条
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
        // v0.3.4 新增 10 条
        MapPlace("poi-deyuan-compound", "科大·德园", "dorm",
            "位于开元校区东北角（西区/东区/南区），含河科大附属幼儿园、社区卫生服务站与德园充电桩。",
            "教工区", 112.42095 to 34.60855, height = 14f, isPoi = true),
        MapPlace("poi-jiayuan-17", "嘉园17号楼", "dorm",
            "嘉园新建学生公寓楼（位于贾谊路南侧、自强路与程颐路之间）。",
            "新公寓", 112.40985 to 34.60332, height = 18f, isPoi = true),
        MapPlace("poi-jingyuan-15", "菁园15号楼", "dorm",
            "菁园新建学生宿舍（中建八局菁园 15/16 号学生宿舍项目）。",
            "新宿舍", 112.41578 to 34.59738, height = 18f, isPoi = true),
        MapPlace("poi-jingyuan-16", "菁园16号楼", "dorm",
            "菁园新建学生宿舍（中建八局菁园 15/16 号学生宿舍项目）。",
            "新宿舍", 112.41598 to 34.59688, height = 18f, isPoi = true),
        MapPlace("poi-pe-college", "体育学院", "teaching",
            "位于开元南操场西侧、新体育馆旁。",
            null, 112.41635 to 34.59895, height = 16f, isPoi = true),
        MapPlace("poi-longmen-lab", "龙门实验室", "lab",
            "河南省重点科创平台，位于开元校区南部牡丹大道侧。",
            "科研平台", 112.41055 to 34.59795, height = 18f, isPoi = true),
        MapPlace("poi-life-science", "生命科学馆", "lab",
            "位于开元校区农医教学区南侧、菁园北侧。",
            null, 112.41148 to 34.59835, height = 16f, isPoi = true),
        MapPlace("poi-badminton-hall", "风雨操场 / 羽毛球馆", "sports",
            "开元校区西侧体育运动区室内场馆，紧邻嘉园田径场。",
            null, 112.40718 to 34.60302, height = 14f, isPoi = true),
        MapPlace("poi-intl-edu", "国际教育学院", "teaching",
            "位于开元校区图书馆东侧、博学路旁。",
            null, 112.41578 to 34.60885, height = 16f, isPoi = true),
        MapPlace("poi-fitness-center", "体质健康检测中心", "sports",
            "位于开元校区图书馆/会议中心南侧、博学路旁，负责学生体测相关服务。",
            null, 112.41395 to 34.60815, height = 14f, isPoi = true),
    )

    // ── 西苑生活服务 POI（`campus-map.ts:396-490`，10 条）────────────────

    val XIYUAN_POIS: List<MapPlace> = listOf(
        MapPlace("poi-xiyuan-gate-north-south", "西苑北院南门", "gate",
            "西苑路 48 号北院主校门（紧邻西苑天桥），与南院隔西苑路相对。",
            null, 112.36668 to 34.66454, height = 8f, isPoi = true),
        MapPlace("poi-xiyuan-gate-north-north", "西苑北院北门", "gate",
            "位于郑青路侧、10 号楼北侧，北院北侧出入口。",
            null, 112.36685 to 34.66732, height = 8f, isPoi = true),
        MapPlace("poi-xiyuan-gate-south-north", "西苑南院北门", "gate",
            "西苑南院沿西苑路正门（平面图标注为南门、高德标注为北门），正对国旗广场与 3 号楼。",
            null, 112.36695 to 34.66420, height = 8f, isPoi = true),
        MapPlace("poi-xiyuan-gate-south-south", "西苑南院南门", "gate",
            "位于联盟路侧、体育馆南侧，紧邻南门菜鸟驿站。",
            null, 112.36582 to 34.66018, height = 8f, isPoi = true),
        MapPlace("poi-xiyuan-overpass", "西苑人行天桥", "gate",
            "横跨西苑路连接南院（7 号楼旁）与北院（北院南门旁）的快捷步行天桥。",
            "南北院通道", 112.36633 to 34.66456, height = 8f, isPoi = true),
        MapPlace("poi-xiyuan-bath-south", "西苑澡堂", "bath",
            "位于西苑南院 4 号公寓楼北侧、3 号公寓楼南侧，支持校园一卡通或扫码洗浴。",
            "南院浴池", 112.366549 to 34.660787, height = 12f, isPoi = true),
        MapPlace("poi-xiyuan-express-south-south", "菜鸟驿站（南院南门）", "express",
            "位于西苑南院体育馆南侧、南门门卫旁（高德地图实测标注）。",
            "菜鸟驿站", 112.36605 to 34.66035, isPoi = true),
        MapPlace("poi-xiyuan-express-south-ne", "菜鸟驿站（南院东北角）", "express",
            "位于西苑南院东北角、网球场东侧，方便 2/8 号楼与东侧宿舍区取件。",
            "菜鸟驿站", 112.37025 to 34.66345, isPoi = true),
        MapPlace("poi-xiyuan-charger-north", "北院充电桩", "charger",
            "位于西苑北院 10 号楼南侧停车处东侧、北苑餐厅北侧。",
            "北院", 112.36745 to 34.66638, isPoi = true),
        MapPlace("poi-xiyuan-service-south", "南院商业服务区", "other",
            "集中分布移动营业厅、理发店、超市与开水房，位于 3 号公寓楼西侧、南院食堂南侧。",
            "超市/开水/营业厅", 112.36661 to 34.66128, isPoi = true),
    )

    // ── 建筑指南贴士（`campus-map.ts:344-360`，19 条 + 正则）─────────────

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

    /** `campus-map.ts:360-372` 的 `getBuildingGuideTip`（含乾园/菁园正则规则）。 */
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

    // ── 园区/站点兜底中心（`campus-map.ts:374-394`）───────────────────

    /** 开元园区中心；`LinkedHashMap` 保持插入顺序（参考站「首个包含的园区名命中即停」依赖此顺序）。 */
    val AREA_CENTERS: Map<String, Pair<Double, Double>> = linkedMapOf(
        "小北门" to (112.411539 to 34.607693),
        "德园" to (112.420378 to 34.61027),
        "嘉园" to (112.4104 to 34.6054),
        "菁园" to (112.413342 to 34.597393),
        "乾园" to (112.4218 to 34.6024),
        "开元" to (112.415295 to 34.602624),
    )

    /** 西苑园区中心（`campus-map.ts:460-466` 的 `XIYUAN_AREA_CENTERS`）。 */
    val XIYUAN_AREA_CENTERS: Map<String, Pair<Double, Double>> = linkedMapOf(
        "西苑北院" to (112.3666 to 34.6660),
        "北院" to (112.3666 to 34.6660),
        "西苑南院" to (112.3676 to 34.6620),
        "南院" to (112.3676 to 34.6620),
        "西苑" to (112.3674 to 34.6634),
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
        "嘉园4号楼" to (112.411112 to 34.605456),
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

    /** 西苑校区充电桩实测坐标（`XIYUAN_CHARGER_CENTERS = {}`，参考站当前为空）。 */
    val XIYUAN_CHARGER_CENTERS: Map<String, Pair<Double, Double>> = emptyMap()

    /** 两校区实测充电坐标合集（`ALL_CALIBRATED_CHARGER_CENTERS`，v0.3.5 新增）。 */
    val ALL_CALIBRATED_CHARGER_CENTERS: Map<String, Pair<Double, Double>> =
        CHARGER_CENTERS + XIYUAN_CHARGER_CENTERS

    // ── 坐标 → 校区判定（`isCoordInCampus` / `detectCampusAtLocation`，v0.3.5 新增）──

    /**
     * WGS-84 坐标是否落在指定校区矢量图边界内（与 `KaiyuanMap` 的 `maxBounds` 一致）。
     *
     * @param coord `(经度, 纬度)`；null / 非有限值一律 false
     * @param pad 边界外扩（默认 0.004，与 maxBounds 相同）
     */
    fun isCoordInCampus(
        coord: Pair<Double, Double>?,
        campusId: String,
        pad: Double = 0.004,
    ): Boolean {
        if (coord == null) return false
        val (lng, lat) = coord
        if (!lng.isFinite() || !lat.isFinite()) return false
        val b = CampusGeoBounds.of(campusId)
        return lng >= b.swLng - pad && lng <= b.neLng + pad &&
            lat >= b.swLat - pad && lat <= b.neLat + pad
    }

    /** WGS-84 坐标落在开元还是西苑；都不在返回 null（`detectCampusAtLocation`）。 */
    fun detectCampusAtLocation(coord: Pair<Double, Double>?, pad: Double = 0.004): String? {
        if (isCoordInCampus(coord, CAMPUS_KAIYUAN, pad)) return CAMPUS_KAIYUAN
        if (isCoordInCampus(coord, CAMPUS_XIYUAN, pad)) return CAMPUS_XIYUAN
        return null
    }

    // ── 按校区取表（`campus-map.ts:493-510`）────────────────────────────

    fun areaCenters(campusId: String): Map<String, Pair<Double, Double>> =
        if (CampusLayers.normalize(campusId) == CAMPUS_XIYUAN) XIYUAN_AREA_CENTERS else AREA_CENTERS

    fun chargerCenters(campusId: String): Map<String, Pair<Double, Double>> =
        if (CampusLayers.normalize(campusId) == CAMPUS_XIYUAN) XIYUAN_CHARGER_CENTERS else CHARGER_CENTERS

    fun pois(campusId: String): List<MapPlace> =
        if (CampusLayers.normalize(campusId) == CAMPUS_XIYUAN) XIYUAN_POIS else POIS

    /** 按校区取建筑清单（来自 `CampusMapData`，与 `getCampusBuildings` 等价）。 */
    fun buildings(campus: CampusMapData.Campus?): List<CampusMapData.Building> =
        campus?.buildings.orEmpty()

    // ── 校区识别（`campus-map.ts:512-544`）──────────────────────────────

    /** Unicode NFKC + 去空白（JS `String.normalize('NFKC').replace(/\s+/g, '')`）。 */
    private fun normalizeText(raw: String): String =
        java.text.Normalizer.normalize(raw, java.text.Normalizer.Form.NFKC)
            .replace(Regex("\\s+"), "")

    private val XIYUAN_RE = Regex("西苑|南院|北院")
    private val KAIYUAN_RE = Regex(
        "开元|嘉园|菁园|乾园|乾元|德园|公教|博园|致远|农医|小北门|工科[1-6一二三四五六]|文科[1-6一二三四五六]",
    )

    /**
     * 从教室名 / 宿舍名 / 站点名判断所属校区（`detectCampusFromText`）。
     *
     * 顺序不能换：先判西苑（`南院` / `北院` / `西苑`），再判开元。
     * 返回 null 表示文本里没有足够的校区信号。
     */
    fun detectCampusFromText(text: String): String? {
        val s = normalizeText(text)
        if (s.isEmpty()) return null
        if (XIYUAN_RE.containsMatchIn(s)) return CAMPUS_XIYUAN
        if (KAIYUAN_RE.containsMatchIn(s)) return CAMPUS_KAIYUAN
        return null
    }

    /**
     * 按今日课表教室 + 绑定宿舍自动判断默认校区（`detectDefaultCampus`）。
     *
     * 每门课 ±2 分，绑定宿舍 ±3 分；`xiyuanScore > kaiyuanScore` 才选西苑，否则开元。
     */
    fun detectDefaultCampus(rooms: List<String> = emptyList(), dormRoom: String = ""): String {
        var kaiyuanScore = 0
        var xiyuanScore = 0
        for (room in rooms) {
            when (detectCampusFromText(room)) {
                CAMPUS_XIYUAN -> xiyuanScore += 2
                CAMPUS_KAIYUAN -> kaiyuanScore += 2
            }
        }
        if (dormRoom.isNotBlank()) {
            when (detectCampusFromText(dormRoom)) {
                CAMPUS_XIYUAN -> xiyuanScore += 3
                CAMPUS_KAIYUAN -> kaiyuanScore += 3
            }
        }
        return if (xiyuanScore > kaiyuanScore) CAMPUS_XIYUAN else CAMPUS_KAIYUAN
    }

    // ── 教室 → 建筑匹配（`campus-map.ts:546-676`）────────────────────────

    private const val CHINESE_NUMBERS = "一二三四五六七八九十"

    private fun toNumber(digit: String): String =
        if (digit.length == 1 && CHINESE_NUMBERS.contains(digit)) {
            (CHINESE_NUMBERS.indexOf(digit) + 1).toString()
        } else {
            digit
        }

    /**
     * 开元教室匹配（`matchRoomToBuilding`，v0.3.4 增补龙门实验室 / 生命科学馆 /
     * 体育学院 / 新体育馆 / 国际教育学院 / 体测 / 羽毛球馆 等规则）。
     */
    fun matchKaiyuanRoomToPlace(
        roomText: String,
        buildings: List<CampusMapData.Building>,
    ): MapPlace? {
        val text = normalizeText(roomText)
        if (text.isEmpty()) return null
        val named = buildings.filter { it.name.isNotBlank() && !it.context }
        val pois = POIS.filter { p -> named.none { it.name == p.name } }
        val all: List<MapPlace> = named.map { b ->
            MapPlace(b.id, b.name, b.category, center = b.center, height = b.height)
        } + pois
        fun findByName(regex: Regex): MapPlace? = all.firstOrNull { regex.containsMatchIn(it.name) }

        if (Regex("博园").containsMatchIn(text)) return findByName(Regex("^博园$"))
        if (Regex("公教|公共教学").containsMatchIn(text)) {
            val gjNum = Regex("(?:公教|公共教学楼?)([1-5一二三四五])(?!\\d)").find(text)
            if (gjNum != null) {
                val num = toNumber(gjNum.groupValues[1])
                findByName(Regex("^公教${num}教学楼$"))?.let { return it }
            }
            return findByName(Regex("^公教楼群$"))
                ?: findByName(Regex("^公教1教学楼$"))
                ?: findByName(Regex("^博园$"))
        }
        if (Regex("图书馆").containsMatchIn(text)) return findByName(Regex("^图书馆$"))
        if (Regex("校医院").containsMatchIn(text)) return findByName(Regex("^校医院$"))

        val numbered = Regex("(工|文)科?([1-6一二三四五六])(?!\\d)").find(text)
        if (numbered != null) {
            val section = numbered.groupValues[1]
            val num = toNumber(numbered.groupValues[2])
            return findByName(Regex("^${section}科${num}号楼$"))
        }

        // 4) 农医 / 农林动科 / 医学院 / 致远楼 / 工程试验中心 / 龙门实验室 / 生命科学馆 /
        //    体育馆 / 新体育馆 / 体育学院 / 国际教育学院 / 体测 / 羽毛球馆 / 会议中心
        if (Regex("农医").containsMatchIn(text)) return findByName(Regex("农医"))
        if (Regex("农.*林|动科").containsMatchIn(text)) return findByName(Regex("农、林|动科"))
        if (Regex("医学").containsMatchIn(text)) return findByName(Regex("医学院"))
        if (Regex("致远").containsMatchIn(text)) return findByName(Regex("致远"))
        if (Regex("龙门").containsMatchIn(text)) return findByName(Regex("龙门实验室"))
        if (Regex("生命科学").containsMatchIn(text)) return findByName(Regex("生命科学馆"))
        if (Regex("体育学院").containsMatchIn(text)) return findByName(Regex("体育学院"))
        if (Regex("新体育馆").containsMatchIn(text)) return findByName(Regex("新体育馆"))
        if (Regex("国际教育").containsMatchIn(text)) return findByName(Regex("国际教育学院"))
        if (Regex("体测|体质健康").containsMatchIn(text)) return findByName(Regex("体质健康检测中心"))
        if (Regex("羽毛球|风雨操场").containsMatchIn(text)) return findByName(Regex("风雨操场|羽毛球馆"))
        if (Regex("工程试|工程训|实验中心|试验中心").containsMatchIn(text)) return findByName(Regex("工程试验中心"))
        if (Regex("体育|操场|田径|球场|篮球|足球|排球|乒乓|网球|游泳").containsMatchIn(text)) {
            return findByName(Regex("体育馆"))
        }
        if (Regex("会议").containsMatchIn(text)) return findByName(Regex("会议中心"))

        // 5) 公寓 / 食堂精确匹配（嘉园 / 菁园 / 乾园）
        val dormMatch = Regex("(嘉园|菁园|乾园)(\\d{1,2})(?!\\d)").find(text)
        if (dormMatch != null) {
            return findByName(Regex("^${dormMatch.groupValues[1]}${dormMatch.groupValues[2]}号楼$"))
        }
        if (Regex("嘉园餐厅").containsMatchIn(text)) return findByName(Regex("嘉园餐厅"))
        if (Regex("菁园餐厅|二食|第二.*食堂").containsMatchIn(text)) {
            return findByName(Regex("菁园餐厅|第二学生食堂"))
        }
        if (Regex("乾元餐厅|乾园.*食堂|乾园.*餐厅").containsMatchIn(text)) {
            return findByName(Regex("乾元餐厅"))
        }
        all.firstOrNull { it.name == text || "开元${it.name}" == text }?.let { return it }
        if (Regex("食堂|餐厅").containsMatchIn(text)) return findByName(Regex("食堂|餐厅"))
        return all.firstOrNull { text.contains(it.name) }
    }

    /**
     * 西苑教室匹配（`matchXiyuanRoomToBuilding`）。
     *
     * 西苑的楼名是「1号楼 / 2号楼 … 10号楼」这类纯数字名，不能直接套用
     * 开元那套「公教 N 教学楼」规则，所以单独一张规则表（学院别名、公寓编号、
     * 北院/南院方位词都映射到具体楼栋）。
     */
    fun matchXiyuanRoomToPlace(
        roomText: String,
        buildings: List<CampusMapData.Building>,
    ): MapPlace? {
        val text = normalizeText(roomText)
        if (text.isEmpty()) return null
        val named = buildings.filter { it.name.isNotBlank() && !it.context }
        val pois = XIYUAN_POIS.filter { p -> named.none { it.name == p.name } }
        val all: List<MapPlace> = named.map { b ->
            MapPlace(b.id, b.name, b.category, center = b.center, height = b.height)
        } + pois
        fun findByName(regex: Regex): MapPlace? = all.firstOrNull { regex.containsMatchIn(it.name) }

        if (Regex("图书馆").containsMatchIn(text)) return findByName(Regex("^图书馆$"))
        if (Regex("档案馆").containsMatchIn(text)) return findByName(Regex("档案馆"))
        if (Regex("轴承陈列|陈列馆").containsMatchIn(text)) return findByName(Regex("中国轴承陈列馆"))
        if (Regex("高端轴承|协同创新").containsMatchIn(text)) return findByName(Regex("高端轴承"))
        if (Regex("齿轮").containsMatchIn(text)) return findByName(Regex("齿轮制造"))
        if (Regex("音乐厅|南九").containsMatchIn(text)) return findByName(Regex("南九音乐厅"))
        if (Regex("游泳").containsMatchIn(text)) return findByName(Regex("科大游泳馆"))
        if (Regex("体育|操场|田径|球场|篮球|足球|排球|羽毛球|乒乓").containsMatchIn(text)) {
            return findByName(Regex("^体育馆$"))
        }
        if (Regex("大学生活动|学生活动").containsMatchIn(text)) {
            return findByName(Regex("南院食堂|南苑餐厅|大学生活动中心"))
        }
        if (Regex("宾馆").containsMatchIn(text)) return findByName(Regex("科大宾馆"))
        if (Regex("澡堂|浴池").containsMatchIn(text)) return findByName(Regex("西苑澡堂"))

        // 学院别名直达（高德实测学院所在楼栋）
        if (Regex("机电").containsMatchIn(text)) return findByName(Regex("^3号楼$"))
        if (Regex("车辆|交通").containsMatchIn(text)) return findByName(Regex("^2号楼$"))
        if (Regex("农装|农业装备").containsMatchIn(text)) return findByName(Regex("^1号楼$"))
        if (Regex("软件").containsMatchIn(text)) return findByName(Regex("^9号楼$"))

        val isNorth = Regex("北院").containsMatchIn(text)
        if (Regex("食堂|餐厅").containsMatchIn(text)) {
            if (isNorth) return findByName(Regex("北苑餐厅"))
            return findByName(Regex("南院食堂|南苑餐厅")) ?: findByName(Regex("餐厅"))
        }

        // 公寓匹配：西苑1号公寓 / 南院4号公寓楼 / 北院11号宿舍 / 12号公寓楼
        val dormNum = Regex("(?:西苑|南院|北院)?(1[0-2]|[1-9])号?(?:学生)?(?:公寓|宿舍)").find(text)
        if (dormNum != null) {
            return findByName(Regex("^${dormNum.groupValues[1]}号公寓楼$"))
        }

        // 教学楼编号：西苑北院10号楼 / 西苑3-201 / 南院4号楼 / 西苑教6-102
        val bldMatch = Regex("(?:西苑|北院|南院|教|教学楼|主楼|楼)[^0-9]*?(1[0-1]|[1-9])(?:\\s*号|\\s*[-－—]|教学楼|楼|$)")
            .find(text)
        if (bldMatch != null) {
            return findByName(Regex("^${bldMatch.groupValues[1]}号楼$"))
        }

        if (Regex("实验").containsMatchIn(text)) {
            return if (isNorth) findByName(Regex("齿轮制造|高端轴承")) else findByName(Regex("^2号楼$"))
        }
        if (Regex("主楼|教学").containsMatchIn(text)) {
            return if (isNorth) findByName(Regex("^1号楼$")) else findByName(Regex("^3号楼$"))
        }

        all.firstOrNull { it.name == text || "西苑${it.name}" == text }?.let { return it }
        return all.firstOrNull { text.contains(it.name) }
    }

    /**
     * 跨校区教室匹配（`matchRoomToCampusBuilding`）：自动识别开元或西苑。
     *
     * 1. 先按文本判断校区（西苑优先）；识别不出时用 [preferredCampus] 打头
     * 2. 按「命中校区 → 另一校区」顺序尝试；命中即返回 `{campusId, building}`
     */
    fun matchRoomToCampusBuilding(
        roomText: String,
        preferredCampus: String = CAMPUS_KAIYUAN,
        kaiyuanBuildings: List<CampusMapData.Building> = emptyList(),
        xiyuanBuildings: List<CampusMapData.Building> = emptyList(),
    ): CampusRoomMatch? {
        val text = normalizeText(roomText)
        if (text.isEmpty()) return null
        val detected = detectCampusFromText(text)
        val preferred = CampusLayers.normalize(preferredCampus)
        val order = if (detected != null) {
            listOf(detected, if (detected == CAMPUS_XIYUAN) CAMPUS_KAIYUAN else CAMPUS_XIYUAN)
        } else {
            listOf(preferred, if (preferred == CAMPUS_XIYUAN) CAMPUS_KAIYUAN else CAMPUS_XIYUAN)
        }
        for (campusId in order) {
            val matched: MapPlace? = if (campusId == CAMPUS_XIYUAN) {
                matchXiyuanRoomToPlace(text, xiyuanBuildings)
            } else {
                matchKaiyuanRoomToPlace(text, kaiyuanBuildings)
            }
            if (matched != null) return CampusRoomMatch(campusId, matched)
        }
        return null
    }

    // ── 站点名归一与实测坐标 ────────────────────────────────────────────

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
    fun measuredChargerCenter(name: String, campusId: String = CAMPUS_KAIYUAN): Pair<Double, Double>? {
        val n = normalizeStationName(name)
        if (n.isEmpty()) return null
        val table = chargerCenters(campusId)
        table[n]?.let { return it }
        table[n + "号楼"]?.let { return it }
        return table.entries
            .firstOrNull { (k, _) -> k.startsWith(n) || n.startsWith(k) }
            ?.value
    }

    // ── 组装 ──────────────────────────────────────────────────────────

    private fun MapPlace.toBuildingLike(): CampusMapData.Building = CampusMapData.Building(
        id = id,
        name = name,
        category = category,
        height = height,
        center = center,
        polygon = listOf(
            center,
            (center.first + 0.0005) to center.second,
            (center.first + 0.0005) to (center.second + 0.0005),
        ),
    )

    /**
     * 把建筑 + 生活 POI + 充电站点拼成地图地点全集（`Home.tsx:298-308`）。
     *
     * @param buildings 来自当前校区 `*-campus.json` 的建筑（未命名/context 的会被排除）
     * @param chargerPois 已带坐标的充电站点（[ChargerPoiBuilder.build] 的产物）
     * @param campusId `kaiyuan` / `xiyuan` —— 决定使用哪套生活 POI 与兜底中心
     */
    fun all(
        buildings: List<CampusMapData.Building>,
        chargerPois: List<ChargerPoi>,
        campusId: String = CAMPUS_KAIYUAN,
    ): List<MapPlace> {
        val id = CampusLayers.normalize(campusId)
        val campusPois = pois(id)
        val named = buildings.filter { it.name.isNotBlank() && !it.context }
        val names = named.map { it.name }.toSet()
        val merged = named.map { b ->
            val poi = campusPois.firstOrNull { it.name == b.name }
            // MAP-08（`Home.tsx:429-432`）：
            // tip = poi?.desc || guideTip(b.name)；只有 tip 或 poi.badge 为真时才覆盖，
            // 否则原样保留建筑自带的 desc / badge（西苑 25 条、开元 1 条）。
            val tip = poi?.desc?.takeIf { it.isNotBlank() } ?: guideTip(b.name)
            if (!tip.isNullOrBlank() || poi?.badge != null) {
                MapPlace(
                    id = b.id,
                    name = b.name,
                    category = b.category,
                    desc = tip.orEmpty(),
                    badge = poi?.badge,
                    center = b.center,
                    height = b.height,
                )
            } else {
                MapPlace(
                    id = b.id,
                    name = b.name,
                    category = b.category,
                    desc = b.desc,
                    badge = b.badge,
                    center = b.center,
                    height = b.height,
                )
            }
        }
        val extras = campusPois.filter { it.name !in names }
        val fallback = areaCenters(id)[if (id == CAMPUS_XIYUAN) "西苑" else "开元"]
            ?: (112.415295 to 34.602624)
        val chargers = chargerPois.map { p ->
            MapPlace(
                id = p.id,
                // MAP-09：地图 POI 名称带「充电桩」后缀（`Home.tsx:214/229/257`）
                name = p.mapName.ifBlank { p.label },
                category = "charger",
                desc = p.desc,
                badge = p.badge,
                center = p.center ?: fallback,
                isPoi = true,
                stationKey = p.stationKey,
                approximate = p.approximate,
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
                    p.badge.orEmpty().contains(q, ignoreCase = true) ||
                    p.desc.contains(q, ignoreCase = true)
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
            approximate = place.approximate,
            chargerKey = place.stationKey,
            categoryLabel = CampusMapData.categoryLabel(place.category),
        )
    }

    // ── 导航深链（`campus-map.ts:720-755`，带 campusId）─────────────────

    fun fullName(campusId: String): String =
        if (CampusLayers.normalize(campusId) == CAMPUS_XIYUAN) {
            "河南科技大学西苑校区"
        } else {
            "河南科技大学开元校区"
        }

    /** 高德 App 步行导航深链（`dev=1` 自动 WGS84 → GCJ02，`t=2` 步行）。 */
    fun amapAppUrl(targetName: String, center: Pair<Double, Double>?, campusId: String): String {
        val q = java.net.URLEncoder.encode("${fullName(campusId)} $targetName", "UTF-8")
        return if (center != null && center.first.isFinite() && center.second.isFinite()) {
            "androidamap://route/plan/?sourceApplication=kexiaomiao" +
                "&dlat=${center.second}&dlon=${center.first}&dname=$q&dev=1&t=2"
        } else {
            "androidamap://poi?sourceApplication=kexiaomiao&keywords=$q&dev=1"
        }
    }

    /** 零 Key 高德网页兜底导航链接。 */
    fun externalNavUrl(targetName: String, center: Pair<Double, Double>?, campusId: String): String {
        val q = java.net.URLEncoder.encode("${fullName(campusId)} $targetName", "UTF-8")
        return if (center != null && center.first.isFinite() && center.second.isFinite()) {
            "https://uri.amap.com/marker?position=${center.first},${center.second}&name=$q&src=kexiaomiao&callnative=1"
        } else {
            "https://uri.amap.com/search?keyword=$q&city=410300&callnative=1"
        }
    }

    /** 百度 App 步行导航深链（`coord_type=wgs84` 自动纠偏）。 */
    fun baiduAppUrl(targetName: String, center: Pair<Double, Double>?, campusId: String): String {
        val name = "${fullName(campusId)} $targetName"
        return if (center != null && center.first.isFinite() && center.second.isFinite()) {
            val dest = java.net.URLEncoder.encode("latlng:${center.second},${center.first}|name:$name", "UTF-8")
            "baidumap://map/direction?destination=$dest&coord_type=wgs84&mode=walking&src=andr.haust.kexiaomiao"
        } else {
            "baidumap://map/place/search?query=${java.net.URLEncoder.encode(name, "UTF-8")}" +
                "&region=${java.net.URLEncoder.encode("洛阳市", "UTF-8")}&src=andr.haust.kexiaomiao"
        }
    }

    /** 零 Key 百度网页兜底导航链接。 */
    fun baiduWebNavUrl(targetName: String, center: Pair<Double, Double>?, campusId: String): String {
        val name = "${fullName(campusId)} $targetName"
        return if (center != null && center.first.isFinite() && center.second.isFinite()) {
            val dest = java.net.URLEncoder.encode("latlng:${center.second},${center.first}|name:$name", "UTF-8")
            "https://api.map.baidu.com/direction?destination=$dest&coord_type=wgs84&mode=walking&output=html&src=webapp.haust.kexiaomiao"
        } else {
            "https://map.baidu.com/search/${java.net.URLEncoder.encode(name, "UTF-8")}/"
        }
    }
}
