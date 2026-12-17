package cn.edu.haust.campusassistant.ui.screen.home

import android.content.res.AssetManager
import android.os.Handler
import android.os.Looper
import android.util.Log
import android.util.LruCache
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import org.maplibre.android.maps.MapLibreMap
import org.maplibre.android.maps.Style
import org.maplibre.android.style.expressions.Expression
import org.maplibre.android.style.layers.CustomLayer
import org.maplibre.android.style.layers.FillExtrusionLayer
import org.maplibre.android.style.layers.Property
import org.maplibre.android.style.layers.PropertyFactory

private const val MODEL_LAYER_ID = "kaiyuan-v12-3d-models"
internal const val MODEL_BUILDING_HIT_ID = "buildings-hit"
private const val TAG = "KaiyuanModelLayer"
private val EXTRUSIONS = listOf("buildings-3d", "building-roofs", "elevated-3d")
private val CORE = listOf(KaiyuanModel.WATER, KaiyuanModel.BUILDINGS)
private val OVERVIEW = listOf(
    KaiyuanModel.LANDMARKS, KaiyuanModel.SPORTS, KaiyuanModel.SQUARE,
    KaiyuanModel.FACADES, KaiyuanModel.LANDSCAPE,
)
private val DETAILS = listOf(
    KaiyuanModel.CLOSEUP, KaiyuanModel.OUTDOOR, KaiyuanModel.JIA,
    KaiyuanModel.JING, KaiyuanModel.QIAN, KaiyuanModel.EVENING,
)
private val parsedModels = object : LruCache<KaiyuanModel, KaiyuanGlb>(16 * 1024 * 1024) {
    override fun sizeOf(key: KaiyuanModel, value: KaiyuanGlb): Int = value.data.capacity()
}

internal suspend fun showKaiyuanModels(
    assets: AssetManager,
    map: MapLibreMap,
    style: Style,
    dark: Boolean,
) {
    val handler = Handler(Looper.getMainLooper())
    val zoomChanges = Channel<Double>(Channel.CONFLATED)
    val onCameraIdle = MapLibreMap.OnCameraIdleListener { zoomChanges.trySend(map.cameraPosition.zoom) }
    // buildings-hit 由样式持久持有（默认 NONE，见 CampusMapStyle）；这里只切换可见性。
    if (style.getLayer(MODEL_BUILDING_HIT_ID) == null) {
        style.addLayer(
            FillExtrusionLayer(MODEL_BUILDING_HIT_ID, "buildings")
                .withFilter(Expression.neq(Expression.get("id"), "gongjiao-corridor"))
                .withProperties(
                    PropertyFactory.fillExtrusionColor("#000000"),
                    PropertyFactory.fillExtrusionOpacity(0.001f),
                    PropertyFactory.fillExtrusionHeight(Expression.toNumber(Expression.get("height"))),
                    PropertyFactory.visibility(Property.NONE),
                ),
        )
    }

    fun setExtrusions(extrusionsVisible: Boolean) {
        val visibility = if (extrusionsVisible) Property.VISIBLE else Property.NONE
        for (id in EXTRUSIONS) style.getLayer(id)?.setProperties(PropertyFactory.visibility(visibility))
        val hitVisibility = if (extrusionsVisible) Property.NONE else Property.VISIBLE
        style.getLayer(MODEL_BUILDING_HIT_ID)?.setProperties(PropertyFactory.visibility(hitVisibility))
    }

    var finished = false
    var renderFailed = false
    val renderer = KaiyuanGlRenderer(dark) { ready ->
        handler.post {
            if (!finished && map.style === style) {
                setExtrusions(extrusionsVisible = !ready)
                if (!ready) {
                    renderFailed = true
                    zoomChanges.close()
                }
            }
        }
    }
    val loaded = linkedMapOf<KaiyuanModel, KaiyuanGlb>()
    val attempted = mutableSetOf<KaiyuanModel>()

    suspend fun load(model: KaiyuanModel): KaiyuanGlb =
        parsedModels.get(model) ?: withContext(Dispatchers.IO) {
            model.load(assets).also { parsedModels.put(model, it) }
        }

    fun publish() {
        renderer.models = loaded.toMap()
        map.triggerRepaint()
    }

    suspend fun loadOptional(model: KaiyuanModel) {
        if (renderFailed || !attempted.add(model)) return
        try {
            loaded[model] = load(model)
            publish()
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (error: Throwable) {
            Log.w(TAG, "Could not load model ${model.asset}", error)
        }
    }

    try {
        val host = KaiyuanLayerBridge.createHost(renderer)
        check(host != 0L)
        val layer = CustomLayer(MODEL_LAYER_ID, host)
        style.addLayerBelow(layer, MODEL_BUILDING_HIT_ID)
        map.addOnCameraIdleListener(onCameraIdle)
        val core = kotlinx.coroutines.coroutineScope {
            CORE.map { model -> async { model to load(model) } }.awaitAll()
        }
        for ((model, mesh) in core) loaded[model] = mesh
        publish()
        for (model in OVERVIEW) loadOptional(model)
        zoomChanges.trySend(map.cameraPosition.zoom)
        for (zoom in zoomChanges) {
            for (model in DETAILS) if (model.visible(zoom, dark)) loadOptional(model)
        }
    } catch (cancelled: CancellationException) {
        throw cancelled
    } catch (error: Throwable) {
        Log.w(TAG, "Model layer unavailable, showing extrusions", error)
    } finally {
        finished = true
        renderer.closed = true
        renderer.models = emptyMap()
        map.removeOnCameraIdleListener(onCameraIdle)
        zoomChanges.close()
        if (map.style === style) {
            setExtrusions(extrusionsVisible = true)
            runCatching { if (style.getLayer(MODEL_LAYER_ID) != null) style.removeLayer(MODEL_LAYER_ID) }
        }
    }
}
