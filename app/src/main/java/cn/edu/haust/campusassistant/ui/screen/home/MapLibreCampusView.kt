package cn.edu.haust.campusassistant.ui.screen.home

import android.content.Context
import android.os.Bundle
import android.graphics.PointF
import android.view.MotionEvent
import android.view.ViewGroup
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.google.gson.JsonObject
import org.maplibre.android.MapLibre
import org.maplibre.android.camera.CameraPosition
import org.maplibre.android.camera.CameraUpdateFactory
import org.maplibre.android.geometry.LatLng
import org.maplibre.android.geometry.LatLngBounds
import org.maplibre.android.maps.MapLibreMap
import org.maplibre.android.maps.MapLibreMapOptions
import org.maplibre.android.maps.MapView
import org.maplibre.android.maps.Style
import org.maplibre.android.style.expressions.Expression
import org.maplibre.android.style.layers.LineLayer
import org.maplibre.android.style.sources.GeoJsonSource
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min

/**
 * 3D 校园矢量地图 —— MapLibre Native 渲染 [CampusMapStyle] 的 style，
 * 交互与标签逐条复刻 `KaiyuanMap.tsx`。
 *
 * ## 为什么用 TextureView 模式
 * `MapLibreMapOptions().textureMode(true)` 让渲染器走 `TextureView` 而不是 `SurfaceView`。
 * `SurfaceView` 在 Compose 的 `graphicsLayer` / 抽屉动画下会出现**穿透与黑边**
 * （Surface 不在 View 层级里，动画时跟不上父容器）。TextureView 是普通 View，
 * 支持 transform，才能和抽屉、玻璃底栏正确叠加。
 *
 * [CampusMapOverlayView] 绘制在地图上方。MapView 收到一次完整的点击手势后，使用
 * 投影坐标依序命中站点、标签和 3D 建筑。
 *
 * ## 生命周期
 * `MapView` 必须手动转发 `onCreate/onStart/onResume/onPause/onStop/onDestroy`，
 * 否则会出现「返回再进入地图空白」或 native 层泄漏。
 *
 * ⚠️ **不要把宿主 View 作为 `DisposableEffect` 的 key**：`AndroidView` 的 factory
 * 赋值发生在首次组合之后，第二次组合检测到 key 变化就会立刻执行 `onDispose`，
 * 把刚建好的 `MapView` 直接 `onDestroy()`。表现是地图只剩 `foregroundLoadColor`
 * 的米色遮罩、`getMapAsync` 永不回调、渲染线程 `TERMINATED`。
 * 这里改为 `DisposableEffect(Unit)`，生命周期交给 [CampusMapHost] 自己通过
 * `ViewTreeLifecycleOwner` 监听。
 *
 * ## 相机协议（`KaiyuanMap.tsx:34-50, 349-368, 528-542, 492-502`）
 * | 触发 | 行为 |
 * |---|---|
 * | style 加载完成 / [resetSeq] 变化 | 总览：`getCameraForLatLngBounds` + zoom +0.12（非 2D） |
 * | [viewMode] 变化 | 只改 tilt/bearing（400ms），保持 center/zoom |
 * | [selectedId] 变化 | flyTo 选中点（zoom ≥16.8，tilt ≥32），底部留白避让浮卡 |
 * | [locateSeq] 变化 | flyTo 定位点（zoom ≥17.0） |
 */
@Composable
fun MapLibreCampusView(
    styleJson: String?,
    viewMode: HomeMapViewMode,
    resetSeq: Int,
    places: List<MapPlace>,
    selectedId: String?,
    alwaysShowLabels: Boolean,
    showBadges: Boolean,
    dark: Boolean,
    bottomInsetDp: Int,
    userLocation: Pair<Double, Double>?,
    locateSeq: Int,
    paused: Boolean,
    modifier: Modifier = Modifier,
    /** 当前校区（`kaiyuan` / `xiyuan`）；切换时相机与可拖拽范围一起换 */
    campusId: String = CampusLayers.CAMPUS_KAIYUAN,
    /** 当前校区的边界与中心（由 `CampusLayers` 提供，避免硬编码开元） */
    bounds: CampusGeoBounds = CampusGeoBounds.kaiyuan,
    /** 离线中文路名锚点（放大到 15.1 / 16.0 后显示，不拦截点击） */
    roadLabels: List<RoadLabelAnchor> = emptyList(),
    /** 完整地点集合（跨筛选 3D 点击反查与搜索 flyTo / 选中针定位） */
    allPlaces: List<MapPlace> = places,
    onSelect: (MapPlace) -> Unit = {},
    onTapEmpty: () -> Unit = {},
    /** 「地图找桩」页的充电站点图钉（首页不传） */
    pins: List<StationPin> = emptyList(),
    selectedPinKey: String? = null,
    onPin: (String) -> Unit = {},
) {
    val context = LocalContext.current
    val density = LocalDensity.current.density
    val lifecycleOwner = LocalLifecycleOwner.current

    // 初始化必须早于任何 MapView 构造
    remember { MapLibre.getInstance(context) }

    // 用普通 holder 持有 View：它**不能**出现在 Compose 里被当作 key 触发 effect 重跑
    // （见文件顶部「生命周期」注释）。
    val hostHolder = remember { HostHolder() }
    var host by remember { mutableStateOf<CampusMapHost?>(null) }
    var map by remember { mutableStateOf<MapLibreMap?>(null) }
    var styleLoaded by remember { mutableStateOf(false) }
    var activeStyle by remember { mutableStateOf<Style?>(null) }
    var readySeq by remember { mutableIntStateOf(0) }

    // 回调用 rememberUpdatedState，避免监听器捕获旧闭包
    val latestSelect by rememberUpdatedState(onSelect)
    val latestTapEmpty by rememberUpdatedState(onTapEmpty)
    val latestPin by rememberUpdatedState(onPin)
    val latestSelectedId by rememberUpdatedState(selectedId)
    val latestPaused by rememberUpdatedState(paused)

    AndroidView(
        modifier = modifier,
        factory = { ctx ->
            CampusMapHost(ctx).also { h ->
                hostHolder.value = h
                host = h
                h.getMapAsync { m ->
                    map = m
                    m.uiSettings.apply {
                        isCompassEnabled = false
                        isLogoEnabled = false
                        isAttributionEnabled = false
                        isRotateGesturesEnabled = true
                        isTiltGesturesEnabled = true
                        isZoomGesturesEnabled = true
                        isScrollGesturesEnabled = true
                        isDoubleTapGesturesEnabled = true
                        isQuickZoomGesturesEnabled = true
                    }
                    // `minZoom: 14.2, maxZoom: 18.8, maxBounds: bounds ± 0.004`（:352-359）
                    m.setMinZoomPreference(MIN_ZOOM)
                    m.setMaxZoomPreference(MAX_ZOOM)
                    m.setLatLngBoundsForCameraTarget(maxBoundsOf(bounds))
                    h.overlay.bindMap(m)
                    m.addOnCameraMoveListener { h.overlay.onCameraChanged() }
                    m.addOnCameraIdleListener { h.overlay.onCameraChanged() }
                    m.addOnMapClickListener { latLng ->
                        if (latestPaused) return@addOnMapClickListener true
                        val point = runCatching { m.projection.toScreenLocation(latLng) }.getOrNull()
                            ?: return@addOnMapClickListener false
                        val pin = h.overlay.hitPinAt(point.x, point.y)
                        if (pin != null) {
                            latestPin(pin)
                            return@addOnMapClickListener true
                        }
                        val place = h.overlay.hitAt(point.x, point.y) ?: hitPlace(m, point, h.overlay)
                        if (place != null) {
                            latestSelect(place)
                            true
                        } else {
                            // 参考站 `onTapEmpty`：没点中建筑/标签就是点空白
                            latestTapEmpty()
                            false
                        }
                    }
                    readySeq++
                }
            }
        },
        update = { it.inputPaused = paused },
    )

    // 生命周期转发（Compose 没有内置的 MapView 生命周期绑定）
    //
    // ⚠️ key 必须是 `Unit`，不能包含 `host`。`host` 在 AndroidView factory 里才赋值，
    // 若作为 key，第二次组合会触发 DisposableEffect 重跑，onDispose 立刻把刚
    // 建好的 MapView `onDestroy()`，渲染线程终止、`getMapAsync` 永不回调。
    // 所以这里只注册一次，事件回调通过 [hostHolder] 取当前实例。
    DisposableEffect(Unit) {
        val owner = lifecycleOwner
        val observer = LifecycleEventObserver { _, event ->
            val h = hostHolder.value ?: return@LifecycleEventObserver
            when (event) {
                Lifecycle.Event.ON_START -> h.onStart()
                Lifecycle.Event.ON_RESUME -> {
                    h.onStart()
                    h.onResume()
                }
                Lifecycle.Event.ON_PAUSE -> h.onPause()
                Lifecycle.Event.ON_STOP -> h.onStop()
                else -> Unit
            }
        }
        owner.lifecycle.addObserver(observer)
        onDispose {
            owner.lifecycle.removeObserver(observer)
            hostHolder.value?.let { h ->
                h.onPause()
                h.onStop()
                h.onDestroy()
            }
            hostHolder.value = null
            host = null
            map = null
        }
    }

    // style 加载（dark 或校区切换时重建）
    LaunchedEffect(styleJson, map) {
        val m = map ?: return@LaunchedEffect
        val json = styleJson ?: return@LaunchedEffect
        styleLoaded = false
        activeStyle = null
        m.setStyle(Style.Builder().fromJson(json)) { style ->
            styleLoaded = true
            activeStyle = style
            // 校区切换：可拖拽范围也要跟着换（开元 bounds ≠ 西苑 bounds）
            runCatching { m.setLatLngBoundsForCameraTarget(maxBoundsOf(bounds)) }
            // style 重建后必须重新应用选中态（参考站 `styledata` 后 reapply）
            applySelection(style, prevId = null, nextId = latestSelectedId)
            host?.overlay?.invalidate()
        }
    }

    LaunchedEffect(activeStyle, map, campusId, viewMode, dark) {
        val nativeMap = map ?: return@LaunchedEffect
        val style = activeStyle ?: return@LaunchedEffect
        if (CampusLayers.normalize(campusId) == CampusLayers.CAMPUS_KAIYUAN && viewMode == HomeMapViewMode.D3) {
            showKaiyuanModels(context.assets, nativeMap, style, dark)
        }
    }

    // 数据 → 覆盖层
    LaunchedEffect(places, allPlaces, selectedId, alwaysShowLabels, showBadges, dark, paused, host) {
        host?.overlay?.setData(places, selectedId, alwaysShowLabels, showBadges, dark, lookupPlaces = allPlaces)
        host?.overlay?.setPaused(paused)
    }
    LaunchedEffect(bottomInsetDp, host) {
        host?.overlay?.setBottomSafe(bottomInsetDp)
    }
    LaunchedEffect(userLocation, host) {
        host?.overlay?.setUserLocation(userLocation?.let { LatLng(it.second, it.first) })
    }
    LaunchedEffect(pins, selectedPinKey, host) {
        host?.overlay?.setPins(pins, selectedPinKey)
    }
    // 离线中文路名（`KaiyuanMap.tsx:783-820` 的 `cm-road-label` marker）
    LaunchedEffect(roadLabels, dark, host) {
        host?.overlay?.setRoadLabels(roadLabels, dark)
    }

    // 选中高亮（feature state + halo/outline filter），在 style 就绪后应用
    var lastSelectedId by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(styleLoaded, selectedId, readySeq) {
        if (!styleLoaded) return@LaunchedEffect
        val m = map ?: return@LaunchedEffect
        applySelection(m.style, prevId = lastSelectedId, nextId = selectedId)
        lastSelectedId = selectedId
    }

    // 视角模式：只改 tilt/bearing，保持 center/zoom（`easeTo({pitch,bearing,duration:400})`）
    val currentMode by rememberUpdatedState(viewMode)
    var lastMode by remember { mutableStateOf<HomeMapViewMode?>(null) }
    var lastCampus by remember { mutableStateOf<String?>(null) }
    var lastResetSeq by remember { mutableIntStateOf(0) }
    LaunchedEffect(styleLoaded, currentMode, readySeq) {
        if (!styleLoaded) return@LaunchedEffect
        val m = map ?: return@LaunchedEffect
        if (lastMode == null) {
            lastMode = currentMode
            lastCampus = campusId
            lastResetSeq = resetSeq
            resetToOverview(m, currentMode, bottomInsetDp, density, campusId, bounds, animated = false)
            return@LaunchedEffect
        }
        if (lastMode == currentMode) return@LaunchedEffect
        lastMode = currentMode
        val cam = cameraOf(currentMode)
        val pos = m.cameraPosition
        m.easeCamera(
            CameraUpdateFactory.newCameraPosition(
                CameraPosition.Builder()
                    .target(pos.target)
                    .zoom(pos.zoom)
                    .tilt(cam.pitch)
                    .bearing(cam.bearing)
                    .build(),
            ),
            400,
        )
    }

    // 复位总览（resetSeq 或校区变化时）
    //
    // `KaiyuanMap.tsx:575-590`：`setStyle(buildOfflineStyle(dark, campusId))` 后
    // 若校区变了就 `setMaxBounds` + `jumpTo(overviewCamera)`，否则保持当前视角。
    LaunchedEffect(styleLoaded, resetSeq, campusId, readySeq) {
        if (!styleLoaded) return@LaunchedEffect
        val m = map ?: return@LaunchedEffect
        val resetChanged = resetSeq != lastResetSeq
        val campusChanged = lastCampus != campusId
        if (!resetChanged && !campusChanged) return@LaunchedEffect
        val animated = resetChanged && !campusChanged
        lastResetSeq = resetSeq
        lastCampus = campusId
        resetToOverview(m, currentMode, bottomInsetDp, density, campusId, bounds, animated)
    }

    // 选中 → flyTo（`KaiyuanMap.tsx:528-542`）
    val focusPlace = allPlaces.firstOrNull { it.id == selectedId }
    LaunchedEffect(styleLoaded, selectedId, focusPlace, allPlaces.size, readySeq) {
        if (!styleLoaded) return@LaunchedEffect
        val m = map ?: return@LaunchedEffect
        val place = focusPlace ?: return@LaunchedEffect
        val h = m.height.toFloat().takeIf { it > 0f } ?: 720f * density
        val safe = min(max(0f, bottomInsetDp * density), floor(h * 0.65f))
        val mode = currentMode
        val cam = cameraOf(mode)
        val pos = m.cameraPosition
        val tilt = if (mode == HomeMapViewMode.D2) 0.0 else max(cam.pitch, 32.0)
        m.animateCamera(
            CameraUpdateFactory.newCameraPosition(
                CameraPosition.Builder()
                    .target(LatLng(place.center.second, place.center.first))
                    .zoom(max(pos.zoom, 16.8))
                    .tilt(tilt)
                    .bearing(pos.bearing)
                    .padding(0.0, 48.0 * density, 0.0, safe + 24.0 * density)
                    .build(),
            ),
            560,
        )
    }

    // 定位 → flyTo（`KaiyuanMap.tsx:492-502`）
    var lastLocateSeq by remember { mutableIntStateOf(locateSeq) }
    LaunchedEffect(styleLoaded, locateSeq, userLocation, readySeq) {
        if (!styleLoaded || locateSeq <= lastLocateSeq) return@LaunchedEffect
        val m = map ?: return@LaunchedEffect
        val loc = userLocation ?: return@LaunchedEffect
        lastLocateSeq = locateSeq
        val h = m.height.toFloat().takeIf { it > 0f } ?: 720f * density
        val safe = min(max(0f, bottomInsetDp * density), floor(h * 0.55f))
        val mode = currentMode
        val cam = cameraOf(mode)
        val pos = m.cameraPosition
        m.animateCamera(
            CameraUpdateFactory.newCameraPosition(
                CameraPosition.Builder()
                    .target(LatLng(loc.second, loc.first))
                    .zoom(max(pos.zoom, 17.0))
                    .tilt(if (mode == HomeMapViewMode.D2) 0.0 else cam.pitch)
                    .bearing(pos.bearing)
                    .padding(0.0, 48.0 * density, 0.0, safe + 20.0 * density)
                    .build(),
            ),
            560,
        )
    }
}

/**
 * 3D 建筑点击命中（`KaiyuanMap.tsx:381-409`）。
 *
 * 用 `queryRenderedFeatures(point, "buildings-3d", "building-roofs")` 查屏幕点下的要素：
 * - `buildings-3d` 的属性 `id` 就是建筑 id（与 `promoteId:"id"` 一致）
 * - `building-roofs` 的 `id` 是子构件（`xxx-cap`/`xxx-parapet`），但 `parentId` 指向建筑
 * 两种都尝试解析，能落到一个非空白名的 [MapPlace] 就返回；否则 null（视为点空白）。
 */
private fun hitPlace(map: MapLibreMap, point: PointF, overlay: CampusMapOverlayView): MapPlace? {
    val features = runCatching {
        map.queryRenderedFeatures(point, *BUILDING_LAYERS)
    }.getOrNull().orEmpty()
    if (features.isEmpty()) return null
    for (f in features) {
        val candidates = listOfNotNull(
            runCatching { f.id() }.getOrNull(),
            runCatching { f.getStringProperty("id") }.getOrNull(),
            runCatching { f.getStringProperty("parentId") }.getOrNull(),
        )
        for (id in candidates) {
            if (id.isBlank()) continue
            val place = overlay.findPlace(id) ?: continue
            if (place.name.isBlank()) continue
            return place
        }
    }
    return null
}

/** 相机参数（`MAP_VIEW_CAMERA`）。 */
private fun cameraOf(mode: HomeMapViewMode): CampusMapStyle.Camera = when (mode) {
    HomeMapViewMode.D2 -> CampusMapStyle.CAMERA_2D
    HomeMapViewMode.D25 -> CampusMapStyle.CAMERA_25D
    HomeMapViewMode.D3 -> CampusMapStyle.CAMERA_3D
}

/** `min(max(0, pad), floor(h * factor))`。 */
private fun safePadBottom(pad: Float, map: MapLibreMap, factor: Float): Double {
    val h = map.height.toFloat().takeIf { it > 0f } ?: 720f
    return min(max(0f, pad), floor(h * factor)).toDouble()
}

/**
 * 总览相机（`KaiyuanMap.tsx:34-50` 的 `overviewCamera`）：
 * `getCameraForLatLngBounds(bounds, padding=[14,56,14,safe+36], bearing, tilt)`，
 * `maxZoom` 西苑 16.3 / 开元 15.9；`fallback zoom` 西苑 15.7 / 开元 15.2；
 * zoom `+0.12`（非 2D），最终 `padding=[0,44,0,safe+24]`。
 */
private fun resetToOverview(
    map: MapLibreMap,
    mode: HomeMapViewMode,
    bottomInsetDp: Int,
    density: Float,
    campusId: String,
    bounds: CampusGeoBounds,
    animated: Boolean,
) {
    val cam = cameraOf(mode)
    val h = map.height.toFloat().takeIf { it > 0f } ?: 720f * density
    val safe = min(max(0f, bottomInsetDp * density), floor(h * 0.62f))
    val fitPadding = intArrayOf(
        (14f * density).toInt(),
        (56f * density).toInt(),
        (14f * density).toInt(),
        (safe + 36f * density).toInt(),
    )
    // MAP-10（`KaiyuanMap.tsx:59-63`）：总览 maxZoom 西苑 16.3 / 开元 15.9
    val fitMaxZoom = overviewFitMaxZoom(campusId)
    val fit = runCatching {
        map.getCameraForLatLngBounds(fitBoundsOf(bounds), fitPadding, cam.bearing, cam.pitch)
    }.getOrNull()
    val fallbackZoom = overviewFallbackZoom(campusId)
    val fittedZoom = (fit?.zoom ?: fallbackZoom).coerceAtMost(fitMaxZoom)
    val zoom = fittedZoom + if (mode != HomeMapViewMode.D2) 0.12 else 0.0
    val position = CameraPosition.Builder()
        .target(fit?.target ?: LatLng(bounds.centerLat, bounds.centerLng))
        .zoom(zoom)
        .tilt(cam.pitch)
        .bearing(cam.bearing)
        .padding(0.0, 44.0 * density, 0.0, safe + 24.0 * density)
        .build()
    if (animated) {
        map.animateCamera(CameraUpdateFactory.newCameraPosition(position), 520)
    } else {
        map.moveCamera(CameraUpdateFactory.newCameraPosition(position))
    }
}

/** MAP-10：总览相机 maxZoom（`KaiyuanMap.tsx:59-63`）：西苑 16.3 / 开元 15.9。 */
internal fun overviewFitMaxZoom(campusId: String): Double =
    if (CampusLayers.normalize(campusId) == CampusLayers.CAMPUS_XIYUAN) 16.3 else 15.9

/** MAP-10：总览相机 fallback zoom：西苑 15.7 / 开元 15.2。 */
internal fun overviewFallbackZoom(campusId: String): Double =
    if (CampusLayers.normalize(campusId) == CampusLayers.CAMPUS_XIYUAN) 15.7 else 15.2

/** 校区 bounds → MapLibre [LatLngBounds]。 */
private fun fitBoundsOf(b: CampusGeoBounds): LatLngBounds = LatLngBounds.Builder()
    .include(LatLng(b.swLat, b.swLng))
    .include(LatLng(b.neLat, b.neLng))
    .build()

/** 可拖拽范围 = bounds ± 0.004。 */
private fun maxBoundsOf(b: CampusGeoBounds): LatLngBounds = LatLngBounds.Builder()
    .include(LatLng(b.maxSwLat, b.maxSwLng))
    .include(LatLng(b.maxNeLat, b.maxNeLng))
    .build()

/**
 * 选中高亮（`KaiyuanMap.tsx:314-327`）：
 * 1. 对 `buildings`/`roofs` 两个 source 设 feature-state `selected`
 * 2. 把 `building-selected-halo` / `-outline` 两个图层的 filter 改成选中 id（否则 `__none__`）
 *
 * ⚠️ `roofs` 的 feature id 是 `xxx-cap` / `xxx-parapet`（子构件），与建筑的 id 不同。
 * `promoteId:"id"` 针对的是 source 里的 `properties.id`，所以给 `roofs` 设
 * `setFeatureState(selectedId, ...)` 不会命中任何要素 —— 这是**与参考站相同的现状**
 * （参考站同样用同一个 id 对两个 source 设置）。屋顶的选中变色因此不会生效，
 * 选中轮廓由 `building-selected-*` 两个 line 图层承担。
 */
private fun applySelection(style: Style?, prevId: String?, nextId: String?) {
    if (style == null) return
    // 先清掉上一次（参考站 `setFeatureState(prev, {selected:false})`）
    if (prevId != null && prevId != nextId) {
        setFeatureState(style, prevId, selected = false)
    }
    if (nextId != null) {
        setFeatureState(style, nextId, selected = true)
    }
    val filter = Expression.eq(Expression.get("id"), nextId ?: "__none__")
    for (layerId in SELECTION_LAYERS) {
        val layer = runCatching { style.getLayerAs<LineLayer>(layerId) }.getOrNull() ?: continue
        runCatching { layer.setFilter(filter) }
    }
}

private fun setFeatureState(style: Style, id: String, selected: Boolean) {
    for (sourceId in SELECTION_SOURCES) {
        val source = runCatching { style.getSourceAs<GeoJsonSource>(sourceId) }.getOrNull() ?: continue
        runCatching {
            source.setFeatureState(id, JsonObject().apply { addProperty("selected", selected) })
        }
    }
}

/**
 * 地图宿主 —— 直接就是 `MapView` 本身，标签覆盖层作为它的子 View 叠在上面。
 *
 * ## 为什么不另建一个 FrameLayout 包住 MapView
 * `MapView` 自己就是 `FrameLayout`，构造时把 renderView（TextureView）
 * `addView(renderView, 0)` 塞进自己内部。再套一层外层容器只会让
 * `AndroidView` 的 factory 多一层嵌套，没有收益。直接用 `MapView` 作为
 * `AndroidView` 的根，与已跑通的版本保持一致。
 *
 * 覆盖层作为 MapView 的最后一个子 View 绘制。MapView 处理地图手势和点击。
 */
class CampusMapHost(context: Context) : MapView(context, buildOptions(context)) {

    val overlay: CampusMapOverlayView
    var inputPaused = false

    override fun dispatchTouchEvent(event: MotionEvent): Boolean =
        if (inputPaused) true else super.dispatchTouchEvent(event)

    init {
        overlay = CampusMapOverlayView(context)
        addView(
            overlay,
            LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT),
        )
        clipChildren = false
        clipToPadding = false
        onCreate(Bundle())
        // `MapView` 的 TextureView 渲染线程在 `onStart()` 里才 `paused = false`，
        // 而 Compose 的 LifecycleObserver 在页面已 RESUMED 时注册不到 ON_RESUME。
        // 所以构造后立即 onStart/onResume 一次，让 surface 尽早创建。
        onStart()
        onResume()
    }

    companion object {
        private fun buildOptions(context: Context): MapLibreMapOptions =
            MapLibreMapOptions.createFromAttributes(context)
                // 关键：TextureView 渲染，避免 SurfaceView 在 Compose 动画下穿透
                .textureMode(true)
                .translucentTextureSurface(true)
                .rotateGesturesEnabled(true)
                .tiltGesturesEnabled(true)
                .zoomGesturesEnabled(true)
                .scrollGesturesEnabled(true)
                .logoEnabled(false)
                .attributionEnabled(false)
    }
}

/**
 * 跨组合持有 [CampusMapHost] 的普通容器。
 *
 * 为什么不用 `mutableStateOf`：`AndroidView` 的 factory 在首次组合**之后**才执行，
 * 若把赋值目标声明成 Compose state，它从 null 变非空会触发一次重组，
 * 任何以它为 key 的 effect 都会被销毁重跑（这正是地图被 `onDestroy()` 的原因）。
 */
private class HostHolder {
    var value: CampusMapHost? = null
}

/**
 * 校园 bounds 常量 —— 仅供已废弃的 [CampusMapBounds] 兼容保留；新代码用 [CampusGeoBounds]。
 *
 * 数值取自 `kaiyuan-campus.json` 的 `bounds` 与 `center`（已核对）：
 *   center: [112.4152, 34.6032]
 *   bounds: [[112.403676, 34.593211], [112.426244, 34.612247]]
 */
@Deprecated("用 CampusGeoBounds.of(campusId) 取代")
object CampusMapBounds {
    const val swLng = 112.403676
    const val swLat = 34.593211
    const val neLng = 112.426244
    const val neLat = 34.612247
    const val centerLng = 112.4152
    const val centerLat = 34.6032

    /** 参考站 `maxBounds` = bounds ± 0.004（`:356-359`）。 */
    const val pad = 0.004
}

private const val MIN_ZOOM = 14.2
private const val MAX_ZOOM = 18.8

private val BUILDING_LAYERS = arrayOf("buildings-3d", "building-roofs", MODEL_BUILDING_HIT_ID)

/** 同步高亮用的两个 source（参考站 `['buildings','roofs']`）。 */
private val SELECTION_SOURCES = listOf("buildings", "roofs")

/** 两个选中修饰图层（参考站 `building-selected-halo/outline`）。 */
private val SELECTION_LAYERS = listOf("building-selected-halo", "building-selected-outline")

/** 防止 `FrameLayout` 子 View 被裁剪掉阴影。 */
@Suppress("unused")
private fun ViewGroup.enableClipChildrenOff() {
    clipChildren = false
    clipToPadding = false
}
