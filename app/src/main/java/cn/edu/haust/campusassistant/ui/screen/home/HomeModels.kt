package cn.edu.haust.campusassistant.ui.screen.home

// ─────────────────────────────────────────────────────────────────────────────
// 课表焦点（现在 / 下一节）
// ─────────────────────────────────────────────────────────────────────────────

/**
 * 焦点卡阶段 —— 对应 `Home.tsx:71` 的 `Phase` 中会进入 focus 的两种。
 *
 * `Home.tsx:584` 的取值顺序是「先找 current，再找 upcoming」，`ended` 的课不会成为焦点，
 * 所以这里只需要两态，不照搬 `ended`。
 */
enum class HomeFocusPhase {
    /** 正在上课（`Home.tsx:749` 加 `is-live`、`:1180` 显示「正在上课」） */
    CURRENT,

    /** 下一节课（`Home.tsx:1180` 显示「下一节课」） */
    NEXT,
}

/**
 * 首页焦点卡：当前课 / 下一节课。对应 `Home.tsx:569-585` 的 `groups` / `focus` 计算。
 *
 * @property start 该段课的开始钟点，格式 `HH:mm`（如「08:00」），来自 `periodTime()`
 * @property end 该段课的结束钟点，格式 `HH:mm`（如「09:40」）
 * @property sessions 同一段次里并行的多门课（`Home.tsx:1185` 用 map 渲染，正常只有 1 门）。
 *   为空表示这一段没有任何课，此时不应构造 [HomeFocus]
 * @property minutesLeft 距下课（[HomeFocusPhase.CURRENT]）或距上课（[HomeFocusPhase.NEXT]）的分钟数。
 *   UI 用 `Home.tsx:714-733` 的 `span()` 规则显示（<60 分钟显示「N 分钟」，否则「X 小时 Y 分钟」）
 * @property remainingToday 今天还有几段课（含当前段）。对应 `Home.tsx:585` 的 `remaining`，
 *   只统计 `phase != 'ended'` 的组；大于 1 时 UI 追加「· 今天还有 N 段课」
 */
data class HomeFocus(
    val phase: HomeFocusPhase,
    val start: String,
    val end: String,
    val sessions: List<HomeSession>,
    val minutesLeft: Int,
    val remainingToday: Int,
)

/**
 * 焦点卡里的一门课。对应 `adapters.ts:10-25` 的 `Sess` 中首页真正用到的字段
 * （`Home.tsx:1185-1194` 只渲染 `name` / `room` / `teacher`）。
 *
 * @property id 稳定主键，用于 Compose `key(...)`；同一课程在不同周次的实例应可区分
 * @property room 教室名，可能为空串 —— `Home.tsx:1190` 在空值时显示「教室待定」
 * @property teacher 教师名，可能为空串 —— 空值时不渲染中间的「· 教师」
 */
data class HomeSession(
    val id: String,
    val name: String,
    val room: String,
    val teacher: String,
)

// ─────────────────────────────────────────────────────────────────────────────
// 考试倒计时
// ─────────────────────────────────────────────────────────────────────────────

/**
 * 考试倒计时。对应 `Home.tsx:1237-1261` 的 `exam` 卡片。
 *
 * 参考站把 `Exam` 拆成 `date` / `time` / `room` 三段再 `join(' · ')`（`Home.tsx:1252`）。
 * 本端直接给两段：日期时间合进 [timeRange]，考场单列，避免 UI 反复拼日期。
 *
 * @property name 考试科目名（`exam.ex.name`）
 * @property timeRange 日期 + 时段，格式「2026-12-01 · 09:00-11:00」。
 *   gallery/01-home.png 的考试卡显示为「2026-12-01 · 09:00-11:00 · 开元公教3-305」
 * @property room 考场，可能为空串（`Home.tsx:1252` 过滤空值后显示「考场待公布」）
 * @property daysLeft 距开考天数。`0` = 今天开考（`Home.tsx:1257`），负数不应出现；
 *   `<= 14` 时 UI 走「紧急」样式（`Home.tsx:1240`、`:768`）
 */
data class HomeExam(
    val name: String,
    val timeRange: String,
    val room: String,
    val daysLeft: Int? = null,
)

// ─────────────────────────────────────────────────────────────────────────────
// 通知 / 今日课表
// ─────────────────────────────────────────────────────────────────────────────

/**
 * 未读通知条目。对应 `Home.tsx:1262-1298` 的通知卡与 `types.ts:215-223` 的 `NoticeItem`。
 *
 * 首页只渲染未读条目（`props.unreadNotices`），已读的不进这个列表 —— 所以
 * [unread] 在首页数据里恒为 `true`；保留字段是为了通知页复用同一模型。
 *
 * @property source 来源名，如「教务处」「全校通知」「校园新闻」（`NoticeItem.sourceName`）
 * @property dateText 已格式化的日期，如「11月25日」（`adapters.ts:694-699` 的 `noticeDate()`）。
 *   首页显示为 `source · dateText`（`Home.tsx:1291`）
 */
data class HomeNotice(
    val id: String,
    val title: String,
    val source: String,
    val dateText: String,
    val unread: Boolean,
)

/**
 * 今日课程三态。对应 `Home.tsx:580-583` 的 `Phase` 与 `:1321-1334` 的 `day-row` 状态。
 *
 * 任务规格给 [HomeClass] 时没有列这个字段，但 `Home.tsx` 的今日课表行确实要渲染
 * 「上课中 / 已结束」（`:1334`），且当前行有高亮样式，因此补一个带默认值的字段；
 * 追加在末尾且带默认值，不会破坏任何按位置传参的调用方。
 */
/**
 * 课程分类 —— 决定课表左色条的颜色（`app.css:296-301` 的 `--c-*` 变量）。
 *
 * 参考站用 `data-cat` 属性 + CSS 变量实现；这里映射成枚举，
 * 避免 UI 层出现裸字符串。
 */
enum class HomeClassCategory {
    MATH, MECH, ELEC, POLIT, SPORT, LAB, OTHER
}

/**
 * 课程分类推断 —— 逐字翻译 `adapters.ts:300-314` 的 `categoryOf()`。
 *
 * **必须用这个函数，不要手填 [HomeClass.category]。** 参考站的 `cat` 不是教务
 * 给的字段，而是按课名关键词推断出来的；漏掉这一步会让所有行的左色条退化成
 * 同一个颜色（看起来像「设计如此」，实际是数据缺陷）。
 *
 * 判定顺序与正则**与参考站完全一致**，不要重排：先体育、再电子、再机械、
 * 再思政、最后数学。顺序错了会误判（「大学物理实验」在物理之前先被
 * 「实验」以外的规则匹配，「毛泽东思想概论」里的「思想」必须落在 polit）。
 *
 * @param name 课名（`course.name`）
 * @param officialCategory 教务给的分类字段（`course.category`），可空。
 *   仅在课名一个都没匹配上时兜底（`adapters.ts:305-313`）
 */
fun categoryOf(name: String, officialCategory: String = ""): HomeClassCategory {
    if (SPORT_NAME.containsMatchIn(name)) return HomeClassCategory.SPORT
    if (ELEC_NAME.containsMatchIn(name)) return HomeClassCategory.ELEC
    if (MECH_NAME.containsMatchIn(name)) return HomeClassCategory.MECH
    if (POLIT_NAME.containsMatchIn(name)) return HomeClassCategory.POLIT
    if (MATH_NAME.containsMatchIn(name)) return HomeClassCategory.MATH
    if (SPORT_CAT.containsMatchIn(officialCategory)) return HomeClassCategory.SPORT
    if (POLIT_CAT.containsMatchIn(officialCategory)) return HomeClassCategory.POLIT
    if (MATH_CAT.containsMatchIn(officialCategory)) return HomeClassCategory.MATH
    return HomeClassCategory.MATH
}

// 正则逐字取自 `adapters.ts:301-313`。`RegexOption` 未加 IGNORE_CASE —— 参考站的
// 正则也没有 `i` 标志，中文无大小写，只有 C 语言这类含拉丁字母的条目需要精确匹配。
private val SPORT_NAME = Regex("体育|足球|篮球|排球|乒乓|羽毛|网球|游泳|田径")
private val ELEC_NAME = Regex("电工|电子|电路|编程|程序设计|C语言|计算机|软件|算法|人工智能")
private val MECH_NAME = Regex("力学|图学|制图|机械|材料|工程|测量|公差")
private val POLIT_NAME = Regex("马克思|毛泽东|思想|政治|形势|政策|历史|哲学|法治")
private val MATH_NAME = Regex("数学|代数|高数|英语|物理|化学|概率|统计|分析")
private val SPORT_CAT = Regex("体育")
private val POLIT_CAT = Regex("思政|思想")
private val MATH_CAT = Regex("基础|自然")

enum class HomeClassPhase {
    /** 还没开始（`Home.tsx:581` 的 upcoming） */
    UPCOMING,

    /** 正在上（显示「上课中」） */
    CURRENT,

    /** 已结束（显示「已结束」，且不参与 [HomeFocus.remainingToday] 计数） */
    ENDED,
}

/**
 * 今日课程条目（首页简表）。对应 `Home.tsx:1320-1335` 的 `day-row`。
 *
 * @property period 段次文案，如「第 1-2 节」。参考站首页用开始/结束钟点而不是段次，
 *   段次是课表页（gallery/02-schedule.png 右侧）的写法，这里保留给「今日课表」列表做左侧标识
 * @property timeRange 合并后的钟点区间，如「08:00–09:40」（冬季作息第二节 08:55–09:40）
 * @property phase 三态，决定右侧状态字与整行高亮（`Home.tsx:1321`、`:1334`）
 * @property teacher 教师名。参考站 `.day-item small` 是 `[room, teacher].filter(Boolean).join(' · ')`
 *   （`Home.tsx:1332`），为空时只显示教室
 * @property category 课程分类，决定左色条颜色。参考站是 `data-cat`（`Home.tsx:1326`）；
 *   **不要手填，用 [categoryOf] 从课名推断**，否则所有行的色条会退化成同一个颜色
 */
data class HomeClass(
    val id: String,
    val period: String,
    val name: String,
    val room: String,
    val timeRange: String,
    val phase: HomeClassPhase = HomeClassPhase.UPCOMING,
    val teacher: String = "",
    val category: HomeClassCategory = HomeClassCategory.OTHER,
    /** MAP-07：数字节次（`Home.tsx:1064` 的 `s.start/s.end`）。0 = 未知（不渲染节次前缀）。 */
    val startPeriod: Int = 0,
    val endPeriod: Int = 0,
) {
    /** 开始钟点，如「08:00」。参考站 `.day-time b`（`Home.tsx:1319`） */
    val start: String
        get() = timeRange.substringBefore('–').substringBefore('-').trim()

    /** 结束钟点，如「09:40」。参考站 `.day-time small`（`Home.tsx:1320`） */
    val end: String
        get() = timeRange.substringAfter('–', missingDelimiterValue = timeRange.substringAfter('-', ""))
            .trim()

    /**
     * MAP-07：楼栋卡课程小胶囊文案（`Home.tsx:1064`）：
     * `第 {start}{end > start ? "–" + end : ""} 节 · {name}（{room}）`。
     * 节次未知时退化为 `{name}（{room}）`。
     */
    val classChipText: String
        get() {
            val periodText = when {
                startPeriod <= 0 -> ""
                endPeriod > startPeriod -> "第 $startPeriod–$endPeriod 节 · "
                else -> "第 $startPeriod 节 · "
            }
            return "$periodText$name（$room）"
        }
}

// ─────────────────────────────────────────────────────────────────────────────
// 地图 POI / 地点 / 搜索
// ─────────────────────────────────────────────────────────────────────────────

/**
 * 地图底栏的可展开分类。对应 `Home.tsx:72` 的 `MapPoiFilter`。
 *
 * `Home.tsx` 的枚举还包含 `'all'`（`:72`）。这里**不设 ALL**：
 * 「不限」用 `null` / 无筛选状态表达，避免把「筛选值」与「UI 状态」混在同一个枚举里
 * （`Home.tsx:317-321` 的 `mapFilter === 'all'` 分支直接用空值判断即可）。
 */
enum class HomePoiFilter {
    /** 快递点（底栏橙色胶囊，`Home.tsx:951`） */
    EXPRESS,

    /** 澡堂 / 浴池（底栏青色胶囊，`Home.tsx:952`） */
    BATH,

    /** 充电桩（底栏 teal 胶囊，带空闲数徽标，`Home.tsx:953-960`） */
    CHARGER,
}

/**
 * 底栏胶囊展开后的一个地点选项。对应 `Home.tsx:1002-1017` 的 `hpc-chip`。
 *
 * 这个类型**不带坐标**（底栏只是横向分类条）；但 5f20d80 给 chip 加了「距离小字」
 * （`Home.tsx:1198-1216` 的 `hpc-dist`），需要 [approximate] 与 [center] 才能算：
 * 近似兜底点不参与测距，绝不能显示编造的距离。
 *
 * @property name 完整名称，保留「快递点」「充电桩」后缀 —— `Home.tsx:1014` 在展示时才
 *   `replace(/快递点$|充电桩$/, '')` 去掉后缀
 * @property desc 说明文案，展示在选中详情卡里（`Home.tsx:867`）
 * @property badge 徽标，如快递公司「极兔」、澡堂营业时间「10:00-21:00」、充电桩「4/10」；
 *   空串表示没有徽标
 * @property center 地图坐标 `(经度, 纬度)`；null 表示无坐标（不算距离、不落点）
 * @property approximate 坐标来自片区兜底（不是实测/楼栋）—— 不参与测距（5f20d80 新增）
 * @property chargerKey 仅充电桩：站点跨端主键 `provider|name|areaId`，供「查看插口明细」直达
 */
data class HomePoi(
    val id: String,
    val name: String,
    val desc: String,
    val badge: String,
    val center: Pair<Double, Double>? = null,
    val approximate: Boolean = false,
    val chargerKey: String = "",
)

/**
 * 地图地点分类。对应 `campus-map.ts:5-16` 的 `BuildingCategory` 中客户端实际会展示的子集。
 *
 * ⚠️ 参考站还有 `lab` / `library` / `sports` / `admin` / `gate` 五类，
 * 契约未要求、任务规格也未列，因此统一归入 [OTHER]，避免各切片自造枚举。
 *
 * @property CANTEEN 食堂餐厅（`campus-map.ts:11` 的 `dining`）
 * @property OTHER 图书馆 / 实验楼 / 体育场馆 / 校门 / 其他设施（兜底）
 */
enum class HomePlaceCategory {
    TEACHING,
    DORM,
    CANTEEN,
    CHARGER,
    EXPRESS,
    BATH,
    OTHER,
}

/**
 * 地图上的一个地点（搜索结果行与选中浮卡共用）。对应 `campus-map.ts:19-27` 的 `CampusBuilding`。
 *
 * @property desc 说明文案；空串表示没有补充说明（`Home.tsx:867` 条件渲染）
 * @property badge 徽标；空串时 UI 回退到分类中文名（`Home.tsx:734`、`:864`）
 * @property center **地图坐标，顺序是 `(经度 longitude, 纬度 latitude)`** ——
 *   与 GeoJSON / `campus-map.ts` 的 `[lng, lat]` 一致。`null` 表示没有坐标，
 *   此时不得编造距离、不得在图上落点（契约 §4.6）
 * @property approximate 坐标来自片区兜底（不是实测/楼栋）—— 5f20d80 新增；
 *   选中卡只在 `!approximate` 时显示直线距离与「定位测距」按钮（`Home.tsx:1019-1042`）
 * @property chargerKey 仅充电桩：站点跨端主键 `provider|name|areaId`，供「查看插口明细」直达
 *   （`Home.tsx:1110-1129`）
 */
data class HomeMapPlace(
    val id: String,
    val name: String,
    val category: HomePlaceCategory,
    val desc: String,
    val badge: String,
    val center: Pair<Double, Double>?,
    val approximate: Boolean = false,
    val chargerKey: String = "",
    val categoryLabel: String = "",
)

/**
 * 地图搜索结果行。对应 `Home.tsx:719-740` 的 `home-search-row`。
 *
 * 参考站直接复用 `CampusBuilding`，本端拆成轻量结构，避免搜索列表携带
 * 用不到的 `desc` / `center`。命中后按 [id] 回 [HomeMapPlace] 取完整字段。
 *
 * @property badge 空串时 UI 回退到分类中文名（`Home.tsx:734`）
 */
data class HomeSearchResult(
    val id: String,
    val name: String,
    val badge: String,
    val category: HomePlaceCategory,
)

// ─────────────────────────────────────────────────────────────────────────────
// 电费 / 校园卡
// ─────────────────────────────────────────────────────────────────────────────

/**
 * 电费卡片实际展示的那一种。
 *
 * 参考站还有「未绑定」的分支（`Home.tsx:1467-1470`），本端用
 * [HomeUiState.aircon] / [HomeUiState.dorm] 为 `null` 表达，不再单列枚举值。
 */
enum class HomePowerTab {
    /** 空调电量（`Home.tsx:1399-1403`） */
    AIRCON,

    /** 宿舍照明电费（`Home.tsx:1404-1414`） */
    DORM,
}

/**
 * 一条电费读数。对应 `Home.tsx:587-618` 的 `reading` / `dormReading`、
 * `types/aircon-electricity.ts:26-32` 的 `AirconElectricityReading` 与
 * `types/dorm-electricity.ts:25-30` 的 `DormElectricityReading`。
 *
 * 空调与宿舍两条链路的 `.power-foot` 副行不同（`Home.tsx:1478-1487` / `:1450-1459`）：
 * ```
 * 空调：余额 ¥{balanceYuan}  ·  {electricNote}
 * 宿舍：累计已用 {usedKwh} 度  ·  {dormNote}
 * ```
 * 所以 [balanceYuan] 与 [usedKwh] 都是可空字段，**为 null 时 UI 不渲染对应那一段**，
 * 不得填 0 或编造（参考站本身就是 `!= null` 条件渲染）。
 *
 * ## 低电量阈值
 * `Home.tsx:74` 定义 `const LOW_KWH = 30`，判定是 `remainingKwh <= LOW_KWH`
 * （`Home.tsx:588`、`:604`），命中时显示「电量偏低」胶囊（`Home.tsx:1448`、`:1476`）。
 * **阈值判定属于 UI 层**，本数据类只承载读数；不要在模型里加 `isLow`，
 * 否则阈值会与 `Home.tsx` 的真实规则分叉。
 *
 * @property label 卡片标题，如「空调电量」；带分段控件时标题换成「空调 / 宿舍」（`Home.tsx:1390-1421`）
 * @property room 房间展示名，如「嘉园12号楼 318室」（`Home.tsx:1425` 的 `${buildName} ${roomName}`）
 * @property value 剩余量（`remainingKwh`），单位见 [unit]。gallery/06-campus-services.png 为 `26.5`。
 *   未绑定 / 查询中由 [HomeUiState.aircon] / [HomeUiState.dorm] 为 `null` 表达，不走这个字段
 * @property unit 计量单位，如「度」（`quantityUnit || '度'`，`Home.tsx:1447`）
 * @property syncText 新鲜度文案，如「更新于 11/25 09:10」
 *   （`Home.tsx:589` 的 `syncTime()` + 「更新于 」前缀）。空串表示还没查到。
 *   查询失败 / 无数据时这里承载的是错误文案（`Home.tsx:590-601` 的 `electricNote`）
 * @property balanceYuan 空调余额（元），对应 `AirconElectricityReading.balanceYuan`（`Home.tsx:1479`）。
 *   `null` = 上游没返回余额，UI 省略「余额 ¥…」那一段
 * @property usedKwh 累计已用电量（度），对应 `DormElectricityReading.usedKwh`（`Home.tsx:1451`）。
 *   `null` = 上游没返回，UI 省略「累计已用 …」那一段
 */
data class HomePowerReading(
    val label: String,
    val room: String,
    val value: Double,
    val unit: String,
    val syncText: String,
    /** 空调余额（元）。`null` = 上游没给，UI 不渲染「余额 ¥…」 */
    val balanceYuan: Double? = null,
    /** 宿舍累计已用（度）。`null` = 上游没给，UI 不渲染「累计已用 …」 */
    val usedKwh: Double? = null,
)

// ─────────────────────────────────────────────────────────────────────────────
// 选中建筑里的课程小胶囊
// ─────────────────────────────────────────────────────────────────────────────

/**
 * 选中建筑浮卡里的课程小胶囊。对应 `Home.tsx:881-889` 的 `cm-class-chip`。
 *
 * 参考站的文案是拼好的：
 * `第 {start}{end > start ? "–" + end : ""} 节 · {name}（{room}）`
 * （`Home.tsx:885`）。所以 [text] 直接存成品，UI 不再拼接。
 *
 * @property id 课程实例 id，用于 Compose `key(...)`
 * @property text 展示文案，如「第 1-2 节 · 高等数学（上）（开元公教2-201）」
 */
data class HomeClassChip(
    val id: String,
    val text: String,
)

// ─────────────────────────────────────────────────────────────────────────────
// 首页总状态
// ─────────────────────────────────────────────────────────────────────────────

/**
 * 仅 debug 预览页使用的首页初始 UI 态（不影响线上：默认 null 走正常首屏）。
 *
 * 目的：让「课程胶囊选中楼栋 / 澡堂 chip 展开 / dock 收起态 / 选中建筑卡」这些
 * **同一套正式渲染路径**可以通过 intent 直接进入目标状态拍摄验收截图，而不是摆拍。
 *
 * @property sheetOpen 抽屉是否展开（false = 地图 + dock 可见态）
 * @property expandedPoi 展开的 dock 分类胶囊
 * @property selectedPlaceId 初始选中的地图地点 id（来自 [CampusMapPois.all]）
 * @property focusClass 进入后立刻触发一次「课程胶囊点选楼栋」链路（MAP-01）
 */
data class HomePreviewState(
    val sheetOpen: Boolean = true,
    val expandedPoi: HomePoiFilter? = null,
    val selectedPlaceId: String? = null,
    val focusClass: Boolean = false,
    val fastCodeOpen: Boolean = false,
)

/** App.tsx:2701-2702 + Home.tsx:1412 initialSkeleton 纯判定。 */
internal fun homeInitialSkeleton(
    demoMode: Boolean,
    syncMessage: String,
    refreshing: Boolean,
    loggedIn: Boolean,
    hasTable: Boolean,
    noticesEmpty: Boolean,
    chargersEmpty: Boolean,
    cardMissing: Boolean,
    airconMissing: Boolean,
): Boolean = !demoMode &&
    syncMessage.isBlank() &&
    refreshing &&
    !loggedIn &&
    !hasTable &&
    noticesEmpty &&
    chargersEmpty &&
    cardMissing &&
    airconMissing

/**
 * 首页全部状态容器 —— 供 `HomeScreen` 一处持有，避免十个 `remember` 各管一段。
 *
 * 对应 `Home.tsx:25-68` 的 `HomeProps`（只取首页自用的部分，回调函数不放这里）。
 * 三态语义按契约 §5：`null` 表示「还没有数据」，是否改写为 `loading` / `stale`
 * 由调用方的 [cn.edu.haust.campusassistant.ui.state.UiState] 决定，本类不做状态机。
 *
 * @property dayText 星期，如「周三」（`Home.tsx:672`、`:1096`）
 * @property dateText 日期，如「11月25日」（`Home.tsx:673`、`:1095`）
 * @property week 教学周序号，如 `12`。UI 显示为「第 12 教学周」（`Home.tsx:1095`）
 * @property focus 当前/下一节课；`null` 表示今天没课或课表未读到，走 idle 卡（`Home.tsx:1202-1234`）
 * @property exam 最近的考试；`null` 时整个考试卡不渲染（`Home.tsx:1238`）
 * @property unreadCount 未读通知数。UI 超过 99 显示「99+」（`Home.tsx:798`、`:1269`）
 * @property notices 未读通知明细；`unreadCount` 是总数，`notices` 是首页展示的前几条
 * @property classes 今日课表；空列表时 UI 按登录/同步状态显示不同空文案（`Home.tsx:1336-1345`）
 * @property todoCount 学习通待办数；`null` = 未接入/未登录，UI 不渲染该胶囊（`Home.tsx:803`）
 * @property powerTab 电费卡片当前选中的页签
 * @property aircon 空调电费读数；`null` 表示未绑定或查询中（`Home.tsx:1467`、`:1490`）
 * @property dorm 宿舍电费读数；`null` 含义同上
 * @property chargerFree 充电桩空闲口数。`null` = 还没读到（tile 显示「等待读取」，`Home.tsx:1514`）
 * @property chargerTotal 充电桩总口数
 * @property chargerStale 有缓存但本次刷新失败 —— **叠加态**，tile 显示提示。
 *   5f20d80 把它拆成两种文案：本机离线缓存「本地缓存」/ 服务端缓存「服务端缓存」
 *   （`Home.tsx:1725-1729`）。此处保留 `chargerStale` 含义为「服务端缓存」，
 *   [chargerLocalCache] 表示「本机离线缓存」
 * @property chargerLocalCache 当前数据来自本机离线快照（`chargerKey.localCache`）；
 *   优先级高于 [chargerStale]，两者同时为 true 时显示「本地缓存」
 * @property chargerLoading 是否正在刷新（骨架/扫光用）
 * @property cardBalance 校园卡余额，如「86.40」；UI 渲染为「¥86.40」。`null` = 待同步
 * @property cardSyncText 校园卡同步文案，如「同步于 11/25 09:10」；`null` = 尚未同步
 */
data class HomeUiState(
    val dayText: String,
    val dateText: String,
    val week: Int,
    val focus: HomeFocus?,
    val exam: HomeExam?,
    val unreadCount: Int,
    val notices: List<HomeNotice>,
    val classes: List<HomeClass>,
    val todoCount: Int?,
    val powerTab: HomePowerTab,
    val aircon: HomePowerReading?,
    val dorm: HomePowerReading?,
    val chargerFree: Int?,
    val chargerTotal: Int?,
    val chargerStale: Boolean,
    val chargerLocalCache: Boolean = false,
    val chargerLoading: Boolean,
    val cardBalance: String?,
    val cardSyncText: String?,
    val refreshingSchedule: Boolean = false,
    val schoolLoggedIn: Boolean = true,
    val hasSchedule: Boolean = true,
    val courseError: String? = null,
)

// ─────────────────────────────────────────────────────────────────────────────
