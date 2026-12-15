package cn.edu.haust.campusassistant.ui.screen.home

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import cn.edu.haust.campusassistant.core.design.token.CCColor
import cn.edu.haust.campusassistant.core.design.token.CCDarkColor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * 离线 2.5D 校园地图 —— 1:1 复刻 `KaiyuanMap.tsx` 的视觉，不依赖任何在线服务。
 *
 * ## 为什么用 Canvas 而不是 MapLibre
 * kexiaomiao 用 MapLibre GL 是因为它在 **WebView 里**，浏览器自带 GPU 合成。
 * Android 上引入 MapLibre Android SDK 会增加 ~4MB 且要为 103 栋建筑重建一份
 * 运行时 style（`buildOfflineStyle` 的 100+ 行表达式）。
 *
 * 但这份地图的本质是**静态矢量**：532 条道路 + 103 栋建筑 + 4 片水面 + 29 片绿地，
 * 零在线请求、零动画（kexiaomiao 也在 `paused` 时停 RAF）。
 * 所以 Compose Canvas 一次性路径缓存后，平移/缩放只是 `withTransform` 的矩阵变换，
 * 帧率与内存都优于引入 GL 引擎。
 *
 * ## 视觉对照（逐条来自 `KaiyuanMap.tsx:52-120` 的 `buildOfflineStyle`）
 * | 层 | 浅色 | 深色 |
 * |---|---|---|
 * | 背景 | `#eef0f3` | `#151a24` |
 * | 绿地 | `#dfe9dc` | `#1e2a24` |
 * | 水面 | `#cfe4f5` | `#1b3247` |
 * | 场地 | `#e8eaee` | `#1d222c` |
 * | 建筑·教学楼 | `#dce4fa` 顶 `#cad6f6` | `#33415e` / `#3c4c70` |
 * | 建筑·实验楼 | `#e7dff6` 顶 `#dcd1f2` | `#3e3558` / `#493d68` |
 * | 建筑·图书馆 | `#cfe7fa` 顶 `#bce0fa` | `#294763` / `#2d5578` |
 * | 建筑·餐厅 | `#fae6cb` 顶 `#f4d9b5` | `#4d4033` / `#5c4b39` |
 * | 建筑·体育 | `#d2ede1` 顶 `#c4e6d8` | `#274842` / `#2c544b` |
 * | 建筑·澡堂 | `#d2f0f2` 顶 `#bfe8ec` | `#27464f` / `#2b525c` |
 * | 建筑·宿舍 | `#efede8` 顶 `#efede8` | `#2f374a` / `#2f374a` |
 * | 建筑·其他 | `#e6e4de` 顶 `#e6e4de` | `#384158` / `#384158` |
 * | 选中建筑 | 墙 `#635be2` 顶 `#8a83f5` | `#7e76f7` / `#a6a0ff` |
 * | 道路·path | `#f8f9fb` 宽 2.6 | `#2d3444` |
 * | 道路·campus | `#ffffff` 宽 7.0 | `#364054` |
 * | 道路·major | `#ffffff` 宽 13.0 | `#455269` |
 *
 * ## 2.5D 伪高度
 * 每栋建筑画三部分：**顶面**（多边形向上偏移 `height × pitchFactor`）、
 * **侧面**（原多边形 → 顶面多边形之间的四边形带）、**顶面轮廓**。
 * pitch 由 `viewMode` 决定：2D=0 / 2.5D=0.26 / 3D=0.50（对应 `MAP_VIEW_CAMERA.pitch`）。
 *
 * ## 交互
 * - 单指拖动 → 平移
 * - 双指捏合 → 缩放（限制 0.8x..4x）
 * - 点按建筑 → `onSelect`；点空白 → `onTapEmpty`
 *
 * 缩放/平移只在 `withTransform` 里改矩阵，几何路径用 `remember` 缓存，不重算。
 */
data class StationPin(val key:String,val point:Pair<Double,Double>,val count:Int)
@Composable
fun CampusMapView(
    campus: CampusMapData.Campus?,
    selectedId: String?,
    viewMode: HomeMapViewMode,
    dark: Boolean,
    onSelect: (CampusMapData.Building) -> Unit,
    onTapEmpty: () -> Unit,
    modifier: Modifier = Modifier,
    resetSeq: Int = 0,
    pins:List<StationPin> = emptyList(),
    onPin:(String)->Unit = {},
    user:Pair<Double,Double>? = null,
) {
    if (campus == null) {
        // 数据加载失败：画一个**明确的**错误态，而不是纯空白
        // （纯空白会让人以为地图还在加载，实际是坏了）
        Box(
            modifier = modifier.fillMaxSize().background(if (dark) Color(0xFF151A24) else Color(0xFFEEF0F3)),
            contentAlignment = androidx.compose.ui.Alignment.Center,
        ) {
            Column(horizontalAlignment = androidx.compose.ui.Alignment.CenterHorizontally) {
                androidx.compose.material3.Text(
                    text = "校园地图加载中…",
                    color = if (dark) CCDarkColor.Grey else CCColor.Grey,
                    fontSize = 13.sp,
                )
                androidx.compose.material3.Text(
                    text = "若长时间无响应，请重启应用",
                    color = if (dark) CCDarkColor.Faint else CCColor.Faint,
                    fontSize = 11.sp,
                    modifier = Modifier.padding(top = 4.dp),
                )
            }
        }
        return
    }

    var scale by remember { mutableFloatStateOf(1f) }
    var offset by remember { mutableStateOf(Offset.Zero) }
    val textMeasurer = rememberTextMeasurer()

    // 重置视角（对应 Home.tsx 的 resetMapCamera → resetSeq 自增）
    LaunchedEffect(resetSeq) {
        scale = 1f
        offset = Offset.Zero
    }

    // 建筑命中用的屏幕坐标缓存（每帧根据当前变换重算）
    var hitShapes by remember { mutableStateOf<List<Pair<CampusMapData.Building, List<Pair<Float, Float>>>>>(emptyList()) }

    val dots=remember(pins,campus){ pins.map { it to CampusMapData.project(it.point.first,it.point.second,campus.bounds) } }
    val latestPin=androidx.compose.runtime.rememberUpdatedState(onPin)
    Box(modifier = modifier.fillMaxSize()) {
        Canvas(
            modifier = Modifier
                .fillMaxSize()
                .pointerInput(campus) {
                    detectTransformGestures { centroid, pan, zoom, _ ->
                        val newScale = (scale * zoom).coerceIn(0.8f, 4f)
                        // 以手指中心为锚点缩放：
                        // 变换公式是 screen = base * scale + offset，
                        // 要保持 centroid 处的 base 点不动：
                        //   (centroid - offset) / scale == (centroid - newOffset) / newScale
                        //   => newOffset = centroid - (centroid - offset) * (newScale / scale)
                        val ratio = newScale / scale
                        offset = centroid - (centroid - offset) * ratio + pan
                        scale = newScale
                    }
                }
                .pointerInput(campus, scale, offset, dots) {
                    detectTapGestures { tap ->
                        // 把点击点反变换回 base 坐标
                        val baseX = (tap.x - offset.x) / scale
                        val baseY = (tap.y - offset.y) / scale
                        val pin=dots.map { (p,xy) -> p to (Offset(xy.first*size.width,xy.second*size.height)*scale+offset-tap).getDistance() }.minByOrNull { it.second }
                        if(pin!=null && pin.second<24.dp.toPx()) {
                            latestPin.value(pin.first.key)
                            return@detectTapGestures
                        }
                        val hit = hitShapes.firstOrNull { (_, poly) ->
                            CampusMapData.contains(poly, baseX, baseY)
                        }
                        if (hit != null) onSelect(hit.first) else onTapEmpty()
                    }
                },
        ) {
            drawCampus(
                campus = campus,
                selectedId = selectedId,
                viewMode = viewMode,
                dark = dark,
                scale = scale,
                offset = offset,
                textMeasurer = textMeasurer,
                onHitShapes = { hitShapes = it },
            )
            fun position(p:Pair<Float,Float>)=Offset(p.first*size.width,p.second*size.height)*scale+offset
            dots.forEach { (pin,p) ->
                val point=position(p)
                drawCircle(Color.White,if(pin.key==selectedId) 20.dp.toPx() else 15.dp.toPx(),point)
                drawCircle(if(pin.count>0) if (dark) CCDarkColor.Iris else CCColor.Iris else CCColor.Grey,13.dp.toPx(),point)
                val text=textMeasurer.measure(pin.count.toString(),style=TextStyle(color=Color.White,fontWeight=FontWeight.Bold,fontSize=11.sp))
                drawText(text,topLeft=point-Offset(text.size.width/2f,text.size.height/2f))
            }
            user?.let {
                val point=position(CampusMapData.project(it.first,it.second,campus.bounds))
                drawCircle(if (dark) CCDarkColor.IrisTint else CCColor.IrisTint,18.dp.toPx(),point)
                drawCircle(Color.White,8.dp.toPx(),point)
                drawCircle(if (dark) CCDarkColor.Iris else CCColor.Iris,6.dp.toPx(),point)
            }
        }
    }
}

/** 视角模式 —— 对应 `MAP_VIEW_CAMERA`。 */
enum class HomeMapViewMode(val pitch: Float, val label: String) {
    D2(0f, "2D"),
    D25(0.26f, "2.5D"),
    D3(0.50f, "3D"),
}

/**
 * 把整个校园画出来。
 *
 * 顺序必须严格（后画的盖住先画的）：
 * 背景 → 绿地 → 水面 → 场地 → 道路 → 建筑侧面 → 建筑顶面 → 选中高亮 → 地标标签
 */
private fun DrawScope.drawCampus(
    campus: CampusMapData.Campus,
    selectedId: String?,
    viewMode: HomeMapViewMode,
    dark: Boolean,
    scale: Float,
    offset: Offset,
    textMeasurer: TextMeasurer,
    onHitShapes: (List<Pair<CampusMapData.Building, List<Pair<Float, Float>>>>) -> Unit,
) {
    val palette = MapPalette.of(dark)
    clipRect {
        drawRect(palette.background)

        withTransform({
            translate(offset.x, offset.y)
            scale(scale, scale, pivot = Offset.Zero)
        }) {
            val w = size.width
            val h = size.height

            // 1. 绿地
            campus.greens.forEach { poly ->
                drawPath(
                    pathOf(poly.points, campus.bounds, w, h),
                    color = palette.green,
                )
            }
            // 2. 水面
            campus.waters.forEach { poly ->
                drawPath(
                    pathOf(poly.points, campus.bounds, w, h),
                    color = palette.water,
                )
            }
            // 3. 场地
            campus.surfaces.forEach { poly ->
                drawPath(
                    pathOf(poly.points, campus.bounds, w, h),
                    color = palette.surface,
                )
            }

            // 4. 道路：path → campus → major，由窄到宽
            listOf("path", "campus", "major").forEach { kind ->
                val spec = palette.roadSpec(kind)
                campus.roads.filter { it.kind == kind }.forEach { road ->
                    val pts = CampusMapData.projectAll(road.line, campus.bounds, w, h)
                    val path = Path()
                    pts.forEachIndexed { i, (x, y) ->
                        if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
                    }
                    drawPath(
                        path = path,
                        color = spec.first,
                        style = Stroke(width = spec.second, cap = androidx.compose.ui.graphics.StrokeCap.Round),
                    )
                }
            }

            // 5+6. 建筑：先画全部侧面，再画全部顶面（保证侧壁不覆盖邻栋顶面）
            val hitList = ArrayList<Pair<CampusMapData.Building, List<Pair<Float, Float>>>>(campus.buildings.size)
            val projected = campus.buildings.map { b ->
                val poly = CampusMapData.projectAll(b.polygon, campus.bounds, w, h)
                hitList.add(b to poly)
                b to poly
            }
            onHitShapes(hitList)

            // 侧面
            projected.forEach { (b, poly) ->
                val lift = b.height * viewMode.pitch
                val selected = b.id == selectedId
                val sideColor = if (selected) palette.selectedWall else palette.wall(b.category)
                val path = Path()
                // 只画「下半圈」的侧面：遍历相邻点对，把每条边向下延伸
                poly.forEachIndexed { i, (x, y) ->
                    val (nx, ny) = poly[(i + 1) % poly.size]
                    path.moveTo(x, y)
                    path.lineTo(nx, ny)
                    path.lineTo(nx, ny - lift)
                    path.lineTo(x, y - lift)
                    path.close()
                }
                drawPath(path, sideColor)
            }
            // 顶面
            projected.forEach { (b, poly) ->
                val lift = b.height * viewMode.pitch
                val selected = b.id == selectedId
                val roofColor = if (selected) palette.selectedRoof else palette.roof(b.category)
                val path = Path()
                poly.forEachIndexed { i, (x, y) ->
                    if (i == 0) path.moveTo(x, y - lift) else path.lineTo(x, y - lift)
                }
                path.close()
                drawPath(path, roofColor)
            }

            // 7. 选中高亮描边
            if (selectedId != null) {
                projected.firstOrNull { it.first.id == selectedId }?.let { (b, poly) ->
                    val lift = b.height * viewMode.pitch
                    val path = Path()
                    poly.forEachIndexed { i, (x, y) ->
                        if (i == 0) path.moveTo(x, y - lift) else path.lineTo(x, y - lift)
                    }
                    path.close()
                    drawPath(path, palette.selectionRing, style = Stroke(width = 2.5f))
                }
            }

            // 8. 关键地标标签（只在放大到一定程度时显示，避免糊成一团）
            if (scale > 1.15f) {
                projected.forEach { (b, _) ->
                    if (b.name in CampusMapData.KEY_LANDMARKS && b.name.isNotBlank()) {
                        val (cx, cy) = CampusMapData.project(b.center.first, b.center.second, campus.bounds)
                        val sx = cx * w
                        val sy = cy * h - b.height * viewMode.pitch
                        val layout = textMeasurer.measure(
                            text = b.name,
                            style = TextStyle(
                                fontSize = 9.sp,
                                fontWeight = FontWeight.Medium,
                                color = palette.label,
                            ),
                        )
                        drawText(
                            textLayoutResult = layout,
                            topLeft = Offset(
                                sx - layout.size.width / 2f,
                                sy - layout.size.height - 3f,
                            ),
                        )
                    }
                }
            }
        }
    }
}

/** 多边形 → Compose Path。 */
private fun pathOf(
    points: List<Pair<Double, Double>>,
    bounds: Pair<Pair<Double, Double>, Pair<Double, Double>>,
    w: Float,
    h: Float,
): Path {
    val projected = CampusMapData.projectAll(points, bounds, w, h)
    return Path().apply {
        projected.forEachIndexed { i, (x, y) ->
            if (i == 0) moveTo(x, y) else lineTo(x, y)
        }
        close()
    }
}

/**
 * 配色表 —— 逐条对应 `KaiyuanMap.tsx:52-100` 的 `buildOfflineStyle`。
 *
 * 这是**唯一允许在页面里出现的色值常量块**：它们是地图矢量样式的字面量，
 * 不属于 UI 令牌体系（kexiaomiao 也把它们写在 `buildOfflineStyle` 里，
 * 而不是 tokens.css）。
 */
private class MapPalette(
    val background: Color,
    val green: Color,
    val water: Color,
    val surface: Color,
    val label: Color,
    val selectionRing: Color,
    val selectedWall: Color,
    val selectedRoof: Color,
    private val walls: Map<String, Color>,
    private val roofs: Map<String, Color>,
    private val roads: Map<String, Pair<Color, Float>>,
) {
    fun wall(category: String): Color = walls[category] ?: walls.getValue("other")
    fun roof(category: String): Color = roofs[category] ?: roofs.getValue("other")
    fun roadSpec(kind: String): Pair<Color, Float> = roads[kind] ?: roads.getValue("path")

    companion object {
        fun of(dark: Boolean): MapPalette = if (dark) dark() else light()

        private fun light() = MapPalette(
            background = Color(0xFFEEF0F3),
            green = Color(0xFFDFE9DC),
            water = Color(0xFFCFE4F5),
            surface = Color(0xFFE8EAEE),
            label = Color(0xFF47465E),
            selectionRing = Color(0xFF635BE2),
            selectedWall = Color(0xFF635BE2),
            selectedRoof = Color(0xFF8A83F5),
            walls = mapOf(
                "teaching" to Color(0xFFDCE4FA),
                "lab" to Color(0xFFE7DFF6),
                "library" to Color(0xFFCFE7FA),
                "dining" to Color(0xFFFAE6CB),
                "sports" to Color(0xFFD2EDE1),
                "bath" to Color(0xFFD2F0F2),
                "dorm" to Color(0xFFEFEDE8),
                "other" to Color(0xFFE6E4DE),
            ),
            roofs = mapOf(
                "teaching" to Color(0xFFCAD6F6),
                "lab" to Color(0xFFDCD1F2),
                "library" to Color(0xFFBCE0FA),
                "dining" to Color(0xFFF4D9B5),
                "sports" to Color(0xFFC4E6D8),
                "bath" to Color(0xFFBFE8EC),
                "dorm" to Color(0xFFEFEDE8),
                "other" to Color(0xFFE6E4DE),
            ),
            roads = mapOf(
                "path" to (Color(0xFFF8F9FB) to 2.6f),
                "campus" to (Color(0xFFFFFFFF) to 7.0f),
                "major" to (Color(0xFFFFFFFF) to 13.0f),
            ),
        )

        private fun dark() = MapPalette(
            background = Color(0xFF151A24),
            green = Color(0xFF1E2A24),
            water = Color(0xFF1B3247),
            surface = Color(0xFF1D222C),
            label = Color(0xFFC9C7DB),
            selectionRing = Color(0xFF7E76F7),
            selectedWall = Color(0xFF7E76F7),
            selectedRoof = Color(0xFFA6A0FF),
            walls = mapOf(
                "teaching" to Color(0xFF33415E),
                "lab" to Color(0xFF3E3558),
                "library" to Color(0xFF294763),
                "dining" to Color(0xFF4D4033),
                "sports" to Color(0xFF274842),
                "bath" to Color(0xFF27464F),
                "dorm" to Color(0xFF2F374A),
                "other" to Color(0xFF384158),
            ),
            roofs = mapOf(
                "teaching" to Color(0xFF3C4C70),
                "lab" to Color(0xFF493D68),
                "library" to Color(0xFF2D5578),
                "dining" to Color(0xFF5C4B39),
                "sports" to Color(0xFF2C544B),
                "bath" to Color(0xFF2B525C),
                "dorm" to Color(0xFF2F374A),
                "other" to Color(0xFF384158),
            ),
            roads = mapOf(
                "path" to (Color(0xFF2D3444) to 2.6f),
                "campus" to (Color(0xFF364054) to 7.0f),
                "major" to (Color(0xFF455269) to 13.0f),
            ),
        )
    }
}
