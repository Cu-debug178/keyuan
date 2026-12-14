package top.qianze.campus.ui.screen.home

/**
 * 地图数据 ↔ 首页 UI 模型的适配层。
 *
 * ## 为什么要这一层
 * `CampusMapData.Building` 是**地图渲染模型**（含多边形顶点、高度、GeoJSON 原始 category），
 * `HomeMapPlace` 是**UI 模型**（含中文 desc、badge、产品化的分类枚举）。
 * 两者字段不同、用途不同，直接合并会让地图模块被迫携带 UI 文案，
 * 也让 UI 层被迫知道 GeoJSON 的 category 字符串。
 *
 * 所以：地图只负责「画」，适配层负责「翻译成产品语言」。
 *
 * ## 分类映射（对应 `campus-map.ts:5-16` 与 `HomeModels.HomePlaceCategory` 的 KDoc）
 * | GeoJSON category | HomePlaceCategory |
 * |---|---|
 * | teaching | TEACHING |
 * | dorm | DORM |
 * | dining | CANTEEN |
 * | charger | CHARGER |
 * | express | EXPRESS |
 * | bath | BATH |
 * | lab / library / sports / admin / gate / other | OTHER |
 */
object HomeMapAdapter {

    /** GeoJSON category → 产品分类枚举。 */
    fun categoryOf(raw: String): HomePlaceCategory = when (raw) {
        "teaching" -> HomePlaceCategory.TEACHING
        "dorm" -> HomePlaceCategory.DORM
        "dining" -> HomePlaceCategory.CANTEEN
        "charger" -> HomePlaceCategory.CHARGER
        "express" -> HomePlaceCategory.EXPRESS
        "bath" -> HomePlaceCategory.BATH
        else -> HomePlaceCategory.OTHER
    }

    /** 产品分类 → 中文徽标（`HomeMapPlace.badge` 为空时的回退）。 */
    fun badgeOf(category: HomePlaceCategory): String = when (category) {
        HomePlaceCategory.TEACHING -> "教学楼"
        HomePlaceCategory.DORM -> "宿舍"
        HomePlaceCategory.CANTEEN -> "餐厅"
        HomePlaceCategory.CHARGER -> "充电桩"
        HomePlaceCategory.EXPRESS -> "快递"
        HomePlaceCategory.BATH -> "澡堂"
        HomePlaceCategory.OTHER -> "校园"
    }

    /** 地图建筑 → UI 地点。`desc` 留空（由调用方按需补充真实说明）。 */
    fun toPlace(building: CampusMapData.Building): HomeMapPlace = HomeMapPlace(
        id = building.id,
        name = building.name,
        category = categoryOf(building.category),
        desc = "",
        badge = badgeOf(categoryOf(building.category)),
        center = building.center,
    )

    /** 地图建筑 → 搜索结果行。 */
    fun toSearchResult(building: CampusMapData.Building): HomeSearchResult = HomeSearchResult(
        id = building.id,
        name = building.name,
        badge = badgeOf(categoryOf(building.category)),
        category = categoryOf(building.category),
    )

    /**
     * 按查询串过滤建筑名 —— 对应 `Home.tsx` 的 `searchResults` 过滤逻辑。
     *
     * 规则（照搬参考站）：大小写不敏感的子串匹配；空查询返回空列表。
     * 参考站还匹配 `desc` 与分类标签，本端同样做，因为用户可能搜「图书馆」这种分类词。
     */
    fun search(buildings: List<CampusMapData.Building>, query: String): List<HomeSearchResult> {
        val q = query.trim()
        if (q.isEmpty()) return emptyList()
        return buildings
            .asSequence()
            .filter { b ->
                val label = badgeOf(categoryOf(b.category))
                b.name.contains(q, ignoreCase = true) ||
                    label.contains(q, ignoreCase = true)
            }
            .take(8)   // 参考站搜索结果面板也是一屏可见的量
            .map(::toSearchResult)
            .toList()
    }

    /** 按 id 取完整地点；找不到返回 null。 */
    fun findPlace(buildings: List<CampusMapData.Building>, id: String): HomeMapPlace? =
        buildings.firstOrNull { it.id == id }?.let(::toPlace)

    /** 默认选中「图书馆」——首页首次进入时的推荐焦点（与 gallery 里地图居中的地标一致）。 */
    fun defaultFocus(buildings: List<CampusMapData.Building>): CampusMapData.Building? =
        buildings.firstOrNull { it.name == "图书馆" }
            ?: buildings.firstOrNull { it.name in CampusMapData.KEY_LANDMARKS }
            ?: buildings.firstOrNull()
}
