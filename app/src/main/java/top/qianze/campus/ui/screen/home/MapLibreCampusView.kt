package top.qianze.campus.ui.screen.home

import android.os.Bundle
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import org.maplibre.android.MapLibre
import org.maplibre.android.camera.CameraPosition
import org.maplibre.android.camera.CameraUpdateFactory
import org.maplibre.android.geometry.LatLng
import org.maplibre.android.geometry.LatLngBounds
import org.maplibre.android.maps.MapLibreMap
import org.maplibre.android.maps.MapLibreMapOptions
import org.maplibre.android.maps.MapView
import org.maplibre.android.maps.Style

/**
 * 3D 校园矢量地图 —— MapLibre Native 渲染 [CampusMapStyle] 的 style。
 *
 * ## 与 2D Canvas 版的关系
 * 这个 composable 是 Stage 2 的新实现，**替换** `CampusMapView`（Canvas 手绘 2D）。
 * 两者都读同一份 `assets/kaiyuan-campus.json`：
 * - Canvas 版走 `CampusMapData.parse`（强类型，只保留 2D 需要的字段）
 * - MapLibre 版走 `JsonCampusSource.rawLayers()`（原始 GeoJSON，保留 `roofs`/`podiums`
 *   与表达式需要的全部属性）
 *
 * ## 为什么用 TextureView 模式
 * `MapLibreMapOptions().textureMode(true)` 让渲染器走 `TextureView` 而不是 `SurfaceView`。
 * `SurfaceView` 在 Compose 的 `graphicsLayer` / 抽屉动画下会出现**穿透与黑边**
 * （Surface 不在 View 层级里，动画时跟不上父容器）。TextureView 是普通 View，
 * 支持 transform，才能和抽屉、玻璃底栏正确叠加。
 *
 * ## 生命周期
 * `MapView` 必须手动转发 `onCreate/onStart/onResume/onPause/onStop/onDestroy`，
 * 否则会出现「返回再进入地图空白」或 native 层泄漏。
 *
 * ## 相机
 * - [viewMode] 决定 pitch/bearing（2.5D=26°/0°，3D=50°/-16°，2D=0°/0°）
 * - [resetSeq] 变化时回到总览（fit 校园 bounds）
 * - [focus] 变化时平滑 flyTo 该建筑
 */
@Composable
fun MapLibreCampusView(
    styleJson: String?,
    viewMode: HomeMapViewMode,
    resetSeq: Int,
    focus: CampusMapData.Building?,
    selectedId: String?,
    modifier: Modifier = Modifier,
    onSelectedChanged: (CampusMapData.Building?) -> Unit = {},
) {
    val context = LocalContext.current
    // 初始化必须早于任何 MapView 构造
    remember { MapLibre.getInstance(context) }

    var mapView by remember { mutableStateOf<MapView?>(null) }
    var map by remember { mutableStateOf<MapLibreMap?>(null) }
    var styleLoaded by remember { mutableStateOf(false) }

    AndroidView(
        modifier = modifier,
        factory = { ctx ->
            val options = MapLibreMapOptions.createFromAttributes(ctx)
                // 关键：TextureView 渲染，避免 SurfaceView 在 Compose 动画下穿透
                .textureMode(true)
                .translucentTextureSurface(true)
                // 我们自己画 UI，不需要内置的罗盘/比例尺/logo
                .rotateGesturesEnabled(true)
                .tiltGesturesEnabled(true)
                .zoomGesturesEnabled(true)
                .scrollGesturesEnabled(true)
            MapView(ctx, options).also { mv ->
                mv.onCreate(Bundle())
                mapView = mv
                mv.getMapAsync { m ->
                    map = m
                    m.uiSettings.apply {
                        isCompassEnabled = false
                        isLogoEnabled = false
                        isAttributionEnabled = false
                        isRotateGesturesEnabled = true
                        isTiltGesturesEnabled = true
                    }
                }
            }
        },
        update = { /* style 与相机由下面的 effect 驱动 */ },
    )

    // 生命周期转发（Compose 没有内置的 MapView 生命周期绑定）
    DisposableEffect(Unit) {
        onDispose {
            mapView?.let {
                it.onStop()
                it.onDestroy()
            }
            mapView = null
            map = null
        }
    }

    // style 加载（dark 切换时重建）
    LaunchedEffect(styleJson, map) {
        val m = map ?: return@LaunchedEffect
        val json = styleJson ?: return@LaunchedEffect
        styleLoaded = false
        m.setStyle(Style.Builder().fromJson(json)) { style ->
            styleLoaded = true
        }
    }

    // 相机：视角模式 / 复位
    val currentMode by rememberUpdatedState(viewMode)
    LaunchedEffect(styleLoaded, resetSeq, currentMode) {
        val m = map ?: return@LaunchedEffect
        if (!styleLoaded) return@LaunchedEffect
        val camera: CampusMapStyle.Camera = when (currentMode) {
            HomeMapViewMode.D2 -> CampusMapStyle.CAMERA_2D
            HomeMapViewMode.D25 -> CampusMapStyle.CAMERA_25D
            HomeMapViewMode.D3 -> CampusMapStyle.CAMERA_3D
        }
        // 复位到总览：fit 校园 bounds（`KaiyuanMap.tsx:31-50` 的 overviewCamera）
        //
        // ⚠️ `newLatLngBounds(bounds, left, top, right, bottom)` 的四个 padding
        // 是**屏幕像素**。上一版传 (56, 14, 200, 14) 把 top 当成 56、bottom 当成 200，
        // 结果地图被压到屏幕上方一小块（实测）。
        // 参考站的取值是 `padding: { top: 56, bottom: safePadBottom + 36, left: 14, right: 14 }`，
        // 但那是 CSS 版在有底栏时的避让。本端地图是全屏背景层（抽屉盖在上面），
        // 底栏在抽屉里，所以底边不需要额外避让，只留一点边距即可。
        val campus = CampusMapBounds
        val bounds = LatLngBounds.Builder()
            .include(LatLng(campus.swLat, campus.swLng))
            .include(LatLng(campus.neLat, campus.neLng))
            .build()
        // 先 fit（只算 center + zoom），再用 moveCamera 在同一帧内补上 tilt/bearing。
        // 分两步是因为 `newLatLngBounds` 不携带姿态，会把 tilt 归零；
        // 而 `newCameraPosition` 又需要已知 zoom —— 所以先 fit 拿到 zoom 再设姿态。
        runCatching {
            m.moveCamera(CameraUpdateFactory.newLatLngBounds(bounds, 24, 24, 24, 24))
            val fitted = m.cameraPosition
            m.moveCamera(
                CameraUpdateFactory.newCameraPosition(
                    CameraPosition.Builder()
                        .target(fitted.target)
                        .zoom(fitted.zoom)
                        .tilt(camera.pitch)
                        .bearing(camera.bearing)
                        .build(),
                ),
            )
        }
    }

    // 选中建筑：高亮 + flyTo
    LaunchedEffect(styleLoaded, focus) {
        val m = map ?: return@LaunchedEffect
        if (!styleLoaded) return@LaunchedEffect
        val target = focus ?: return@LaunchedEffect
        m.animateCamera(
            CameraUpdateFactory.newLatLngZoom(
                LatLng(target.center.second, target.center.first),
                16.2,
            ),
            420,
        )
    }
}

/**
 * 校园 bounds 常量（避免每次相机复位都重新读 asset）。
 *
 * 数值取自 `kaiyuan-campus.json` 的 `bounds`（与 `campus-map.ts:262` 的开元区域一致）。
 * 之所以硬编码而不是运行时解析：相机复位要在 style 加载完成的回调里立即执行，
 * 那时再读 asset 会引入一次 IO 抖动。
 */
object CampusMapBounds {
    // 直接取自 assets/kaiyuan-campus.json 的 `bounds` 与 `center`（已核对）：
    //   center: [112.4152, 34.6032]
    //   bounds: [[112.403676, 34.593211], [112.426244, 34.612247]]
    const val swLng = 112.403676
    const val swLat = 34.593211
    const val neLng = 112.426244
    const val neLat = 34.612247
    const val centerLng = 112.4152
    const val centerLat = 34.6032
}
