package cn.edu.haust.campusassistant.ui.screen.home

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Typeface
import android.view.MotionEvent
import android.view.View
import android.view.animation.PathInterpolator
import org.maplibre.android.geometry.LatLng
import org.maplibre.android.maps.MapLibreMap

/**
 * 3D 地图的标签 / 选中针 / 蓝点覆盖层 —— 逐条复刻
 * `KaiyuanMap.tsx:205-300, 546-656` 与 `app.css:2780-2840, 2948-2982, 3729-3753`。
 *
 * ## 为什么是自定义 View 而不是 MapLibre Marker
 * 参考站每个标签是一个 DOM `<button>`，由浏览器排版、`map.project()` 定位、DOM 碰撞盒裁剪。
 * MapLibre Native 的 `Marker` 只接受 `Icon`（位图），既画不出「圆点 + 文字 + 徽标胶囊」的
 * 变宽布局，也做不了逐帧碰撞裁剪。
 *
 * 所以这里用**一个覆盖在 MapView 之上的 View**：
 * - 每帧用 `Projection.toScreenLocation` 把经纬度换成屏幕点
 * - [CampusMapLabels.layout] 决定哪些标签可见（纯函数，可单测）
 * - `drawText` / `drawRoundRect` 逐标签绘制
 * - 触摸时先做标签命中测试，命中就选中并**吞掉事件**；否则返回 false 交给 MapView 拖拽
 *
 * 这与参考站的执行模型一致：标签在浏览器里是独立的可点元素，点它不会拖动地图。
 *
 * ## 坐标系
 * 所有坐标为**设备像素（px）**。dp 常量在构造时乘 `density` 换算，
 * 与参考站的 CSS px 一一对应（1 CSS px = 1 dp）。
 */
class CampusMapOverlayView(context: Context) : View(context) {

    // ── 输入（由 Compose 侧设置）──────────────────────────────────────────
    private var map: MapLibreMap? = null
    private var places: List<MapPlace> = emptyList()
    private var selectedId: String? = null
    private var alwaysVisible: Boolean = false
    private var showBadges: Boolean = false
    private var bottomSafePx: Float = 120f * resources.displayMetrics.density
    private var paused: Boolean = false
    private var dark: Boolean = false
    private var userLocation: LatLng? = null
    private var onSelect: (MapPlace) -> Unit = {}
    private var onTapEmpty: () -> Unit = {}

    // 充电站点图钉（「地图找桩」页面用，首页为空）
    private var pins: List<StationPin> = emptyList()
    private var selectedPinKey: String? = null
    private var onPin: (String) -> Unit = {}
    private var activePinKey: String? = null

    /** 离线中文路名（`cm-road-label`）：放大到 15.1 / 16.0 后显示，不拦截点击。 */
    private var roadLabels: List<RoadLabelAnchor> = emptyList()

    /** 标签命中后按 id 找回地点（当前可见集）。 */
    private val byId: MutableMap<String, MapPlace> = HashMap()

    /** 全量地点/建筑索引（3D 建筑点击与跨筛选选中针不因筛选丢失）。 */
    private val lookupById: MutableMap<String, MapPlace> = HashMap()

    // ── 尺寸（dp = CSS px → px）──────────────────────────────────────────
    private val d = resources.displayMetrics.density
    private val labelHeight = 24f * d
    private val labelRadius = 999f * d
    private val padStart = 6f * d
    private val padEnd = 8f * d
    private val dotSize = 6f * d
    private val gap = 5f * d
    private val badgePadH = 5f * d
    private val badgePadV = 1f * d

    // ── 画笔 ─────────────────────────────────────────────────────────────
    // CSS 字体单位是 px（=dp）。这里用 density 而不是 scaledDensity，
    // 保证标签尺寸与参考站截图一致（地图标签不属于正文阅读文本）。
    private val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textSize = 10.5f * d
        // CSS font-weight:650；Android 只有整百权重，取 BOLD（700）最接近
        typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
    }
    private val badgePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textSize = 9.5f * d
        typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
    }
    private val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
    private val dotPaint = Paint(Paint.ANTI_ALIAS_FLAG)

    // 路名标签画笔（`.cm-road-label` / `.is-major`，`app.css:2841-2870`）
    private val roadTextPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textSize = 10f * d
        typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        letterSpacing = 0.04f
    }
    private val roadTextMajorPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textSize = 11f * d
        typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        letterSpacing = 0.04f
    }
    private val roadBgPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val roadRect = RectF()

    private val rect = RectF()
    private val badgeRect = RectF()

    // ── 选中针 / 脉冲动画 ─────────────────────────────────────────────────
    private var pinScale = 1f
    private var pinAlpha = 1f
    private var pulsePhase = 0f
    private var pinAnimator: ValueAnimator? = null
    private var lastSelectedForPin: String? = null

    private val pulseAnimator: ValueAnimator = ValueAnimator.ofFloat(0f, 1f).apply {
        duration = 2000
        repeatCount = ValueAnimator.INFINITE
        interpolator = PathInterpolator(0.22f, 1f, 0.36f, 1f)
        addUpdateListener {
            pulsePhase = it.animatedValue as Float
            if (!paused && (selectedId != null || userLocation != null)) invalidate()
        }
        start()
    }

    init {
        // 按下点不在标签上时必须放行给 MapView 拖拽
        isClickable = false
    }

    // ── 对外 API ─────────────────────────────────────────────────────────

    fun bindMap(m: MapLibreMap?) {
        map = m
        invalidate()
    }

    fun setData(
        places: List<MapPlace>,
        selectedId: String?,
        alwaysVisible: Boolean,
        showBadges: Boolean,
        dark: Boolean,
        lookupPlaces: List<MapPlace> = places,
    ) {
        // 参考站 `ordered = [...places].sort((a,b) => priorityOf(b) - priorityOf(a))`
        this.places = places.sortedByDescending { CampusMapLabels.priorityOf(it.name, it.id == selectedId) }
        this.selectedId = selectedId
        this.alwaysVisible = alwaysVisible
        this.showBadges = showBadges
        this.dark = dark
        byId.clear()
        this.places.forEach { byId[it.id] = it }
        lookupById.clear()
        lookupPlaces.forEach { lookupById[it.id] = it }
        this.places.forEach { lookupById[it.id] = it }
        restartPinIfSelectionChanged(selectedId)
        invalidate()
    }

    fun setSelected(selectedId: String?) {
        if (this.selectedId == selectedId) return
        this.selectedId = selectedId
        // 选中项提到最前（参考站每次都按 priorityOf 重排）
        this.places = places.sortedByDescending { CampusMapLabels.priorityOf(it.name, it.id == selectedId) }
        restartPinIfSelectionChanged(selectedId)
        invalidate()
    }

    fun setPaused(paused: Boolean) {
        if (this.paused == paused) return
        this.paused = paused
        if (paused) {
            pulseAnimator.pause()
        } else {
            if (!pulseAnimator.isStarted) pulseAnimator.start() else pulseAnimator.resume()
        }
        invalidate()
    }

    fun setBottomSafe(dp: Int) {
        bottomSafePx = dp * d
        invalidate()
    }

    fun setUserLocation(loc: LatLng?) {
        userLocation = loc
        invalidate()
    }

    fun setCallbacks(onSelect: (MapPlace) -> Unit, onTapEmpty: () -> Unit) {
        this.onSelect = onSelect
        this.onTapEmpty = onTapEmpty
    }

    /**
     * 充电站点图钉（`MapFavoritesScreens` 的「地图找桩」页）。
     *
     * @param pins WGS84 坐标的站点（`StationPin.point = (lng, lat)`）
     * @param selectedKey 当前选中的站点 key（`Station.key`）
     */
    fun setPins(pins: List<StationPin>, selectedKey: String?, onPin: (String) -> Unit) {
        this.pins = pins
        this.selectedPinKey = selectedKey
        this.onPin = onPin
        invalidate()
    }

    /** 设置离线中文路名（`KaiyuanMap.tsx:783-820`）。 */
    fun setRoadLabels(labels: List<RoadLabelAnchor>, dark: Boolean) {
        this.roadLabels = labels
        this.dark = dark
        invalidate()
    }

    /** 供 MapLibre 点击命中使用：按 id 找回地点（建筑 / roofs 的 parentId 都走这里）。 */
    fun findPlace(id: String): MapPlace? = lookupById[id] ?: byId[id]

    fun onCameraChanged() {
        if (!paused) postInvalidateOnAnimation()
    }

    private fun restartPinIfSelectionChanged(next: String?) {
        if (next == lastSelectedForPin) return
        lastSelectedForPin = next
        pinAnimator?.cancel()
        if (next == null) {
            pinAlpha = 1f
            pinScale = 1f
            return
        }
        // `km-pin-drop 360ms cubic-bezier(0.22,1,0.36,1) both`
        pinAnimator = ValueAnimator.ofFloat(0f, 1f).apply {
            duration = 360
            interpolator = PathInterpolator(0.22f, 1f, 0.36f, 1f)
            addUpdateListener {
                val t = it.animatedValue as Float
                pinAlpha = t
                pinScale = 0.76f + 0.24f * t
                invalidate()
            }
            start()
        }
    }

    // ── 触摸：先命中标签，未命中放行给 MapView ───────────────────────────

    private var downX = 0f
    private var downY = 0f
    private var touchClaimed = false

    override fun onTouchEvent(event: MotionEvent): Boolean {
        if (map == null || paused) return false
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                downX = event.x
                downY = event.y
                // 图钉命中直接消费（它没有 MapPlace 对应）
                if (hitPinAt(event.x, event.y) != null) {
                    touchClaimed = true
                    pinTouched = true
                    return true
                }
                pinTouched = false
                touchClaimed = hitAt(event.x, event.y) != null
                return touchClaimed
            }
            MotionEvent.ACTION_MOVE -> {
                val slop = 12f * d
                val dx = event.x - downX
                val dy = event.y - downY
                if (touchClaimed && dx * dx + dy * dy > slop * slop) {
                    // 手指滑开 = 取消点击（与浏览器 click 判定一致）
                    touchClaimed = false
                    pinTouched = false
                }
                return touchClaimed
            }
            MotionEvent.ACTION_UP -> {
                if (touchClaimed) {
                    if (pinTouched) {
                        hitPinAt(event.x, event.y)?.let(onPin)
                    } else {
                        hitAt(event.x, event.y)?.let(onSelect)
                    }
                    touchClaimed = false
                    pinTouched = false
                    performClick()
                    return true
                }
                return false
            }
            MotionEvent.ACTION_CANCEL -> {
                touchClaimed = false
                pinTouched = false
                return false
            }
        }
        return false
    }

    private var pinTouched = false

    override fun performClick(): Boolean {
        super.performClick()
        return true
    }

    private fun hitAt(x: Float, y: Float): MapPlace? {
        val placements = computePlacements() ?: return null
        val hit = CampusMapLabels.hitTest(placements, x, y) ?: return null
        return byId[hit.label.id]
    }

    /** 桩点命中（半径 24dp，与参考站 `CampusMapView` 的 `24.dp.toPx()` 一致）。 */
    private fun hitPinAt(x: Float, y: Float): String? {
        if (pins.isEmpty()) return null
        val m = map ?: return null
        val projection = runCatching { m.projection }.getOrNull() ?: return null
        val r = 24f * d
        var best: String? = null
        var bestDist = r * r
        for (pin in pins) {
            val pt = runCatching {
                projection.toScreenLocation(LatLng(pin.point.second, pin.point.first))
            }.getOrNull() ?: continue
            val dx = pt.x - x
            val dy = pt.y - y
            val dist = dx * dx + dy * dy
            if (dist <= bestDist) {
                bestDist = dist
                best = pin.key
            }
        }
        return best
    }

    // ── 布局 ─────────────────────────────────────────────────────────────

    private fun computePlacements(): List<CampusMapLabels.LabelPlacement>? {
        val m = map ?: return null
        if (width < 10 || height < 10) return null
        val projection = runCatching { m.projection }.getOrNull() ?: return null
        val zoom = runCatching { m.zoom }.getOrDefault(15.4)

        val inputs = ArrayList<CampusMapLabels.LabelInput>(places.size)
        for (p in places) {
            val pt = runCatching {
                projection.toScreenLocation(LatLng(p.center.second, p.center.first))
            }.getOrNull() ?: continue
            val badge = badgeFor(p)
            val w = measureWidth(p.name, badge)
            inputs.add(
                CampusMapLabels.LabelInput(
                    id = p.id,
                    name = p.name,
                    centerX = pt.x,
                    centerY = pt.y,
                    width = w,
                    height = labelHeight,
                ),
            )
        }
        return CampusMapLabels.layout(
            inputs = inputs,
            viewportWidth = width.toFloat(),
            viewportHeight = height.toFloat(),
            bottomSafePx = bottomSafePx,
            zoom = zoom,
            alwaysVisible = alwaysVisible,
            selectedId = selectedId,
            initialOccupied = CampusMapLabels.defaultOccupied(width.toFloat(), d),
            density = d,
        )
    }

    /** 徽标渲染条件（`KaiyuanMap.tsx:609`）：`showBadges || category in {charger, express}`。 */
    private fun badgeFor(p: MapPlace): String? {
        val b = p.badge
        if (b.isNullOrBlank()) return null
        return if (showBadges || p.category == "charger" || p.category == "express") b else null
    }

    private fun measureWidth(name: String, badge: String?): Float {
        var w = padStart + dotSize + gap + textPaint.measureText(name) + padEnd
        if (badge != null) {
            w += gap + badgePadH * 2 + badgePaint.measureText(badge)
        }
        return w
    }

    // ── 绘制 ─────────────────────────────────────────────────────────────

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        if (paused) return
        val m = map ?: return
        val projection = runCatching { m.projection }.getOrNull() ?: return
        val placements = computePlacements() ?: return

        // 1. 离线中文路名（`cm-road-label`）：major 在 zoom≥15.1 显示，其余 zoom≥16.0
        if (roadLabels.isNotEmpty()) {
            val zoom = runCatching { m.zoom }.getOrDefault(15.4)
            for (r in roadLabels) {
                val visible = if (r.major) zoom >= 15.1 else zoom >= 16.0
                if (!visible) continue
                val pt = runCatching {
                    projection.toScreenLocation(LatLng(r.center.second, r.center.first))
                }.getOrNull() ?: continue
                drawRoadLabel(canvas, r, pt.x, pt.y)
            }
        }

        // 2. 用户蓝点
        userLocation?.let { loc ->
            val pt = runCatching { projection.toScreenLocation(loc) }.getOrNull()
            if (pt != null) drawUserDot(canvas, pt.x, pt.y)
        }

        // 3. 充电站点图钉（「地图找桩」页；首页 pins 为空）
        if (pins.isNotEmpty()) {
            val pinTextPaint = textPaint
            for (pin in pins) {
                val pt = runCatching {
                    projection.toScreenLocation(LatLng(pin.point.second, pin.point.first))
                }.getOrNull() ?: continue
                drawStationPin(canvas, pin, pt.x, pt.y, selectedPinKey == pin.key, pinTextPaint)
            }
        }

        // 4. 标签（按优先级顺序，后画在上）
        for (pl in placements) {
            if (!pl.visible) continue
            val p = byId[pl.label.id] ?: continue
            drawLabel(canvas, p, pl.rect)
        }

        // 5. 选中针（浮在标签之上，对应 km-focus-pin z-index）
        selectedId?.let { id ->
            val p = lookupById[id] ?: byId[id]
            if (p != null) {
                val pt = runCatching {
                    projection.toScreenLocation(LatLng(p.center.second, p.center.first))
                }.getOrNull()
                if (pt != null) drawFocusPin(canvas, pt.x, pt.y)
            }
        }
    }

    /**
     * 充电站点图钉 —— 旧 [CampusMapView] 的视觉：白圈 + 有若干空闲口时靛蓝 / 否则灰 + 数字。
     *
     * 数字是**该站空闲口数**（不是插口号），不参与 CONTRACT §4.1 的编号规则。
     */
    private fun drawStationPin(
        canvas: Canvas,
        pin: StationPin,
        x: Float,
        y: Float,
        selected: Boolean,
        labelPaint: Paint,
    ) {
        val outer = if (selected) 20f * d else 15f * d
        stationPinRing.color = Color.WHITE
        canvas.drawCircle(x, y, outer, stationPinRing)
        stationPinFill.color = if (pin.count > 0) 0xFF5548D9.toInt() else 0xFF8A8A92.toInt()
        canvas.drawCircle(x, y, 13f * d, stationPinFill)

        val text = pin.count.toString()
        val tw = labelPaint.measureText(text)
        labelPaint.color = Color.WHITE
        val baseline = y - (labelPaint.descent() + labelPaint.ascent()) / 2f
        canvas.drawText(text, x - tw / 2f, baseline, labelPaint)
    }

    private fun drawLabel(canvas: Canvas, place: MapPlace, bounds: CampusMapLabels.Rect) {
        val selected = place.id == selectedId
        rect.set(bounds.left, bounds.top, bounds.right, bounds.bottom)

        // 背景（`app.css:2786-2792` / 深色 `2821-2826` / 选中 `2827-2832`）
        bgPaint.color = when {
            selected && dark -> 0xFF8F85FF.toInt()
            selected -> 0xFF5548D9.toInt()
            dark -> 0xF01C1B22.toInt()          // rgba(28,27,34,0.94)
            else -> 0xF2FFFFFF.toInt()          // rgba(255,255,255,0.95)
        }
        bgPaint.setShadowLayer(
            if (dark) 8f * d / 2f else 6f * d / 2f,
            0f,
            2f * d,
            if (dark) 0x59000000 else 0x1F0F172A,
        )
        canvas.drawRoundRect(rect, labelRadius, labelRadius, bgPaint)
        bgPaint.clearShadowLayer()

        // 边框
        borderPaint.strokeWidth = 1f * d
        borderPaint.color = when {
            selected -> Color.TRANSPARENT
            dark -> 0x1FFFFFFF
            else -> 0x140F172A
        }
        canvas.drawRoundRect(rect, labelRadius, labelRadius, borderPaint)

        // 圆点（`2804-2820`）
        dotPaint.color = if (selected) Color.WHITE else Color.parseColor(CampusMapPois.dotColor(place.category))
        val dotCx = bounds.left + padStart + dotSize / 2f
        val dotCy = (bounds.top + bounds.bottom) / 2f
        canvas.drawCircle(dotCx, dotCy, dotSize / 2f, dotPaint)

        // 文字（`2791-2792`）
        textPaint.color = when {
            selected -> Color.WHITE
            dark -> 0xFFF4F3F7.toInt()
            else -> 0xFF1C2230.toInt()
        }
        val textX = dotCx + dotSize / 2f + gap
        val baseline = dotCy - (textPaint.descent() + textPaint.ascent()) / 2f
        canvas.drawText(place.name, textX, baseline, textPaint)

        // 徽标（`2795-2803`，选中态 `2834-2837`）
        val badge = badgeFor(place) ?: return
        val badgeW = badgePadH * 2 + badgePaint.measureText(badge)
        val badgeH = 9.5f * d + badgePadV * 2
        val badgeLeft = bounds.right - padEnd - badgeW
        val badgeTop = dotCy - badgeH / 2f
        badgeRect.set(badgeLeft, badgeTop, badgeLeft + badgeW, badgeTop + badgeH)

        badgePaint.color = if (selected) 0x3855FF_FF.toInt() else 0x1A5548D9
        // ↑ selected: rgba(255,255,255,0.22) = 0x38FFFFFF
        if (selected) badgePaint.color = 0x38FFFFFF
        canvas.drawRoundRect(badgeRect, labelRadius, labelRadius, badgePaint)

        badgePaint.color = if (selected) Color.WHITE else 0xFF5548D9.toInt()
        val bBaseline = badgeRect.centerY() - (badgePaint.descent() + badgePaint.ascent()) / 2f
        canvas.drawText(badge, badgeRect.left + badgePadH, bBaseline, badgePaint)
    }

    /**
     * 路名标签（`.cm-road-label`，`app.css:2841-2870`）。
     *
     * ```
     * 浅色：color rgba(51,65,85,.86) / bg rgba(255,255,255,.72) / radius 6 / padding 1px 6px
     * 深色：color rgba(186,212,238,.84) / bg rgba(17,27,40,.72)
     * major：字号 11 / 700 / color rgba(30,41,59,.92)
     * ```
     */
    private fun drawRoadLabel(canvas: Canvas, r: RoadLabelAnchor, x: Float, y: Float) {
        val paint = if (r.major) roadTextMajorPaint else roadTextPaint
        val padH = 6f * d
        val padV = 1f * d
        val tw = paint.measureText(r.name)
        val th = paint.descent() - paint.ascent()
        val w = tw + padH * 2
        val h = th + padV * 2
        roadRect.set(x - w / 2f, y - h / 2f, x + w / 2f, y + h / 2f)

        roadBgPaint.color = if (dark) 0xB8111B28.toInt() else 0xB8FFFFFF.toInt()
        canvas.drawRoundRect(roadRect, 6f * d, 6f * d, roadBgPaint)

        paint.color = when {
            dark && r.major -> 0xEBD9EAFE.toInt()
            dark -> 0xD6BAD4EE.toInt()
            r.major -> 0xEB1E293B.toInt()
            else -> 0xDB334155.toInt()
        }
        canvas.drawText(r.name, roadRect.left + padH, roadRect.centerY() - (paint.descent() + paint.ascent()) / 2f, paint)
    }

    // ── 选中水滴针（`km-focus-pin`，`KaiyuanMap.tsx:262-265` + `app.css:2948-2982`）──
    private val pinPath = Path().apply {
        // <path d="M16 1C8.3 1 2 7.3 2 15c0 9.6 12.1 22.1 13.1 23.1.5.5 1.3.5 1.8 0C17.9 37.1 30 24.6 30 15 30 7.3 23.7 1 16 1z"/>
        moveTo(16f, 1f)
        cubicTo(8.3f, 1f, 2f, 7.3f, 2f, 15f)
        cubicTo(2f, 24.6f, 14.1f, 37.1f, 15.1f, 38.1f)
        cubicTo(15.6f, 38.6f, 16.4f, 38.6f, 16.9f, 38.1f)
        cubicTo(17.9f, 37.1f, 30f, 24.6f, 30f, 15f)
        cubicTo(30f, 7.3f, 23.7f, 1f, 16f, 1f)
        close()
    }
    private val pinFill = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFF5548D9.toInt() }
    private val pinStroke = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.WHITE
        style = Paint.Style.STROKE
        // SVG stroke-width=2.2，viewBox 单位
        strokeWidth = 2.2f
    }
    private val pinHole = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE }
    private val pulsePaint = Paint(Paint.ANTI_ALIAS_FLAG)

    private fun drawFocusPin(canvas: Canvas, x: Float, y: Float) {
        val alpha = (pinAlpha * 255f).toInt().coerceIn(0, 255)
        val s = d * pinScale
        val w = 30f * s
        val h = 38f * s
        val left = x - w / 2f
        val top = y - h

        // 脉冲环：0%..75% 扩至 2.4x 并淡出，75%..100% 停顿保持 0
        val activeT = (pulsePhase / 0.75f).coerceIn(0f, 1f)
        val ringBaseR = 9f * d
        val ringScale = 0.75f + (2.4f - 0.75f) * activeT
        val ringCy = y + 4f * d - 9f * d
        pulsePaint.color = 0x575548D9
        pulsePaint.alpha = (0.34f * 0.65f * (1f - activeT) * 255f).toInt().coerceIn(0, 255)
        canvas.drawCircle(x, ringCy, ringBaseR * ringScale, pulsePaint)

        canvas.save()
        canvas.translate(left, top - 14f * d * (1f - pinAlpha))
        // SVG: width 30 height 38, viewBox 0 0 32 40
        canvas.scale(w / 32f, h / 40f)
        pinFill.alpha = alpha
        pinStroke.alpha = alpha
        pinHole.alpha = alpha
        // `filter: drop-shadow(0 4px 10px rgba(85,72,217,0.42))`
        pinFill.setShadowLayer(10f, 0f, 4f, 0x6B5548D9)
        canvas.drawPath(pinPath, pinFill)
        pinFill.clearShadowLayer()
        canvas.drawPath(pinPath, pinStroke)
        canvas.drawCircle(16f, 14.5f, 5f, pinHole)
        canvas.restore()
    }

    // ── 用户蓝点（`km-user-dot`，`app.css:3729-3753`）────────────────────
    private val userCore = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFF2563EB.toInt() }
    private val userRing = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE }
    private val userPulse = Paint(Paint.ANTI_ALIAS_FLAG)

    // 站点图钉
    private val stationPinRing = Paint(Paint.ANTI_ALIAS_FLAG)
    private val stationPinFill = Paint(Paint.ANTI_ALIAS_FLAG)

    private fun drawUserDot(canvas: Canvas, x: Float, y: Float) {
        // 脉冲：22×22，`km-pulse-ring`（0%..75% 扩散，75%..100% 停顿）
        val activeT = (pulsePhase / 0.75f).coerceIn(0f, 1f)
        val ringScale = 0.75f + (2.4f - 0.75f) * activeT
        userPulse.color = 0x522563EB
        userPulse.alpha = (0.32f * 0.65f * (1f - activeT) * 255f).toInt().coerceIn(0, 255)
        canvas.drawCircle(x, y, 11f * d * ringScale, userPulse)

        // 核心：14×14 + 2.5dp 白边
        canvas.drawCircle(x, y, 7f * d + 2.5f * d, userRing)
        userCore.color = 0xFF2563EB.toInt()
        userCore.setShadowLayer(8f * d / 2f, 0f, 2f * d, 0x802563EB.toInt())
        canvas.drawCircle(x, y, 7f * d, userCore)
        userCore.clearShadowLayer()
    }

    override fun onDetachedFromWindow() {
        pulseAnimator.cancel()
        pinAnimator?.cancel()
        super.onDetachedFromWindow()
    }

    companion object {
        /** 初始占位矩形（px）。见 [CampusMapLabels.defaultOccupied]。 */
        fun initialOccupied(widthPx: Float, density: Float): List<CampusMapLabels.Rect> =
            CampusMapLabels.defaultOccupied(widthPx, density)
    }
}
