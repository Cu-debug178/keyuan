package cn.edu.haust.campusassistant.ui.screen.home

import kotlin.math.ceil
import kotlin.math.max
import kotlin.math.min

/**
 * 3D 地图的地标标签引擎 —— 逐条翻译 `KaiyuanMap.tsx:21-28, 205-254, 583-588`。
 *
 * ## 为什么抽成纯 Kotlin
 * 标签会不会显示，是「缩放 + 屏幕碰撞盒 + 优先级」三者共同决定的，
 * 而这个判定在 Web 端写在 RAF 回调里，**出错时完全静默**（只是标签叠在一起或凭空消失）。
 * 抽成纯函数后可以单测：给定屏幕尺寸、缩放、已占矩形，断言哪些标签可见。
 *
 * ## 判定顺序（与参考站一字不差）
 * ```
 * detail    = zoom >= 16.2                    // DETAIL_ZOOM
 * 候选显示   = 选中 || alwaysVisible || detail || 是关键地标
 * 非选中时   = 在视口内 且 不与已占矩形相交
 * 显示后     = 把自身矩形压入 occupied（连选中项也占位）
 * ```
 * 初始 `occupied` 有两块固定矩形，用来避让右上角地图工具栏与左上角日期胶囊。
 */
object CampusMapLabels {

    /** `KaiyuanMap.tsx:30` —— 超过这个缩放，所有有名字的建筑都显示标签。 */
    const val DETAIL_ZOOM: Double = 16.2

    /**
     * `KaiyuanMap.tsx:24-36` 的 `KEY_LANDMARK_ORDER`（v0.3.4：41 项），顺序即优先级。
     *
     * 前 25 项为开元校区核心地标（含三座校门 —— 它们在 `campus-map.ts` 里是 POI
     * 常量而不是建筑，但同样参与「默认缩放就可见」名单）；
     * 后 16 项为西苑校区核心地标（北院 + 南院）。
     *
     * 两个校区的名字互不重名，且标签列表只含当前校区的地点，所以共用一张表即可；
     * 排名靠前的开元地标在开元图上优先，靠后的西苑地标在开元图上根本不会出现。
     */
    val KEY_LANDMARK_ORDER: List<String> = listOf(
        // 开元校区核心地标
        "图书馆", "公教1教学楼", "公教3教学楼", "公教5教学楼", "博园",
        "工科2号楼", "工科1号楼", "工科6号楼", "体育馆", "新体育馆", "开元会议中心",
        "文科1号楼", "致远楼", "农医教学楼", "工程试验中心", "龙门实验室",
        "菁园餐厅", "嘉园餐厅", "乾元餐厅", "校医院", "嘉园17号楼", "菁园15号楼",
        "开元校区北门", "开元校区小北门", "开元校区西门",
        // 西苑校区核心地标（北院 + 南院，按平面图简洁命名）
        "3号楼", "2号楼", "1号楼", "10号楼", "9号楼", "4号楼", "5号楼",
        "南院食堂（南苑餐厅）", "北苑餐厅", "科大游泳馆", "南九音乐厅", "中国轴承陈列馆",
        "西苑澡堂", "西苑南院北门", "西苑北院南门", "西苑南院南门",
    )

    val KEY_LANDMARK_NAMES: Set<String> = KEY_LANDMARK_ORDER.toSet()

    /** 一个矩形区域（设备像素）。 */
    data class Rect(val left: Float, val top: Float, val right: Float, val bottom: Float) {
        fun overlaps(other: Rect): Boolean =
            left < other.right && right > other.left &&
                top < other.bottom && bottom > other.top
    }

    /** 一个标签的**输入**：屏幕中心点与实测宽高（设备像素）。 */
    data class LabelInput(
        val id: String,
        val name: String,
        val centerX: Float,
        val centerY: Float,
        val width: Float,
        val height: Float,
    )

    /** 一个标签的**输出**：显示与否 + 绘制矩形。 */
    data class LabelPlacement(
        val label: LabelInput,
        val visible: Boolean,
        val rect: Rect,
    )

    /**
     * `KaiyuanMap.tsx:213-224` 的 `estimateLabelWidth`。
     *
     * ⚠️ 单位是 **CSS px / dp**，不是设备像素。Android 上标签实际宽度用 `Paint.measureText`
     * 得到设备像素；这个函数保留下来是为了与参考站公式对齐、并守住字符宽度规则
     * （中文 11、西文 6.5；徽标中文 9.5、西文 6；基数 22）。
     */
    fun estimateLabelWidth(name: String, badge: String?): Int {
        var px = 22.0
        for (ch in name) px += if (ch.code > 127) 11.0 else 6.5
        if (badge != null) {
            px += 12.0
            for (ch in badge) px += if (ch.code > 127) 9.5 else 6.0
        }
        return ceil(px).toInt()
    }

    /**
     * `KaiyuanMap.tsx:583-588` 的 `priorityOf`：选中 1000、关键地标 500-index、其他 0。
     *
     * 排序是**降序** —— 权重越大越先布局，先占位。
     */
    fun priorityOf(name: String, isSelected: Boolean): Int {
        if (isSelected) return 1000
        val idx = KEY_LANDMARK_ORDER.indexOf(name)
        return if (idx >= 0) 500 - idx else 0
    }

    /**
     * `KaiyuanMap.tsx:220-254` 的 `layoutLabels`。
     *
     * @param inputs 已按 [priorityOf] 降序排好序的标签（顺序决定谁先占位）
     * @param viewportWidth 视口宽（设备像素）
     * @param viewportHeight 视口高（设备像素）
     * @param bottomSafePx 底部浮卡避让高度（设备像素），对应参考站 `bottomPaddingPx`
     * @param zoom 当前缩放
     * @param alwaysVisible 筛选/搜索态强制显示（对应 `alwaysShowLabels`）
     * @param selectedId 当前选中 id（对应 `is-selected`）
     * @param initialOccupied 顶部悬浮栏已占矩形（设备像素），默认两块与参考站一致
     */
    fun layout(
        inputs: List<LabelInput>,
        viewportWidth: Float,
        viewportHeight: Float,
        bottomSafePx: Float,
        zoom: Double,
        alwaysVisible: Boolean,
        selectedId: String?,
        initialOccupied: List<Rect> = emptyList(),
        density: Float = 1f,
    ): List<LabelPlacement> {
        if (viewportWidth < 10f || viewportHeight < 10f) {
            return inputs.map { LabelPlacement(it, visible = false, rect = rectOf(it, density)) }
        }
        val detail = zoom >= DETAIL_ZOOM
        // `visibleBottom = Math.max(120, h - bottomSafePx - 12)`
        val visibleBottom = max(120f, viewportHeight - bottomSafePx - 12f * density)
        val occupied = ArrayList<Rect>(inputs.size + initialOccupied.size)
        occupied.addAll(initialOccupied)

        return inputs.map { label ->
            val rect = rectOf(label, density)
            val active = selectedId != null && label.id == selectedId
            var show = active || alwaysVisible || detail || KEY_LANDMARK_NAMES.contains(label.name)
            if (show) {
                val insetX = 4f * density
                val insetTop = 4f * density
                val inView = rect.left > insetX && rect.right < viewportWidth - insetX &&
                    rect.top > insetTop && rect.bottom < visibleBottom
                if (!active) {
                    show = inView && occupied.none { it.overlaps(rect) }
                }
                if (show) occupied.add(rect)
            }
            LabelPlacement(label, show, rect)
        }
    }

    /**
     * 默认占位：右上角地图工具列 + 左上角日期胶囊。
     *
     * 对照 `KaiyuanMap.tsx:229-232`：
     * `{left: w-62, right: w, top: 0, bottom: 168}`、`{left: 0, right: 210, top: 0, bottom: 64}`。
     *
     * 参考站单位是 CSS px（=dp）。本对象其余参数（标签矩形、视口）都是设备 px，
     * 所以这里必须乘 [density] 换算，否则小屏上避让区会偏小、标签会压住工具栏。
     *
     * @param viewportWidthPx 视口宽（设备像素）
     * @param density 屏幕密度
     */
    fun defaultOccupied(viewportWidthPx: Float, density: Float): List<Rect> = listOf(
        Rect(
            left = viewportWidthPx - 62f * density,
            top = 0f,
            right = viewportWidthPx,
            bottom = 168f * density,
        ),
        Rect(
            left = 0f,
            top = 0f,
            right = 210f * density,
            bottom = 64f * density,
        ),
    )

    private fun rectOf(l: LabelInput, density: Float = 1f): Rect {
        val halfW = l.width * 0.5f + 4f * density
        val halfH = l.height * 0.5f + 3f * density
        return Rect(
            left = l.centerX - halfW,
            top = l.centerY - halfH,
            right = l.centerX + halfW,
            bottom = l.centerY + halfH,
        )
    }

    /**
     * 点命中标签 —— 按绘制顺序**倒序**查找（后画的压在上面）。
     *
     * 对应参考站「标签是 `<button>` 且 `stopPropagation()`」：
     * 命中标签就**不能**再把这次点击当成「点空白」。
     */
    fun hitTest(placements: List<LabelPlacement>, x: Float, y: Float): LabelPlacement? =
        placements.asReversed().firstOrNull { p ->
            p.visible && x >= p.rect.left && x <= p.rect.right && y >= p.rect.top && y <= p.rect.bottom
        }

    /** 底部安全区：`min(max(0, pad), floor(h * factor))`（参考站 overview / selected / locate 三个系数）。 */
    fun safePadBottom(bottomPaddingPx: Float, viewportHeight: Float, factor: Float): Float =
        min(max(0f, bottomPaddingPx), kotlin.math.floor(viewportHeight * factor))
}
