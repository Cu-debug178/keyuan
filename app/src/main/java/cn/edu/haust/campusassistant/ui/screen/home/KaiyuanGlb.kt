package cn.edu.haust.campusassistant.ui.screen.home

import android.content.res.AssetManager
import org.json.JSONObject
import java.nio.ByteBuffer
import java.nio.ByteOrder

internal enum class KaiyuanModel(
    val asset: String,
    val minimumZoom: Double = 0.0,
) {
    WATER("water"),
    BUILDINGS("buildings"),
    LANDMARKS("landmarks"),
    SPORTS("sports"),
    SQUARE("square"),
    FACADES("facades"),
    LANDSCAPE("landscape"),
    CLOSEUP("closeup", 15.8),
    OUTDOOR("outdoor", 15.8),
    JIA("jia", 16.3),
    JING("jing", 16.3),
    QIAN("qian", 16.3),
    EVENING("evening");

    fun visible(zoom: Double, dark: Boolean): Boolean = when (this) {
        EVENING -> dark
        OUTDOOR -> dark || zoom >= minimumZoom
        else -> zoom >= minimumZoom
    }

    fun load(assets: AssetManager): KaiyuanGlb {
        val bytes = assets.open("models/kaiyuan-v12/$asset.glb").use { it.readBytes() }
        return KaiyuanGlb.parse(bytes)
    }
}

/** GLB 2.0 geometry used by the bundled V12 campus packages. */
internal class KaiyuanGlb private constructor(
    val data: ByteBuffer,
    val draws: List<Draw>,
) {
    data class Accessor(val offset: Int, val stride: Int, val count: Int, val components: Int)
    data class Instances(val translation: Accessor, val rotation: Accessor, val scale: Accessor)
    data class Material(
        val baseColor: FloatArray,
        val emission: FloatArray,
        val metallic: Float,
        val roughness: Float,
        val doubleSided: Boolean,
    )
    data class Draw(
        val position: Accessor,
        val normal: Accessor,
        val index: Accessor?,
        val material: Material,
        val instances: Instances?,
    )

    companion object {
        fun parse(bytes: ByteArray): KaiyuanGlb {
            val file = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
            require(file.int == 0x46546C67 && file.int == 2 && file.int == bytes.size)
            val jsonSize = file.int
            require(file.int == 0x4E4F534A && jsonSize in 1..(file.remaining() - 8))
            val root = JSONObject(String(bytes, file.position(), jsonSize, Charsets.UTF_8))
            file.position(file.position() + jsonSize)
            val binarySize = file.int
            require(file.int == 0x004E4942 && binarySize == file.remaining())
            val data = ByteBuffer.allocateDirect(binarySize)
            data.put(bytes, file.position(), binarySize)
            data.flip()

            val accessors = root.getJSONArray("accessors")
            val views = root.getJSONArray("bufferViews")
            val meshes = root.getJSONArray("meshes")
            val materials = root.getJSONArray("materials")
            val nodes = root.getJSONArray("nodes")
            val scene = root.getJSONArray("scenes").getJSONObject(root.optInt("scene"))
            val draws = mutableListOf<Draw>()

            fun accessor(index: Int, type: String, componentType: Int): Accessor {
                val info = accessors.getJSONObject(index)
                require(info.getString("type") == type && info.getInt("componentType") == componentType)
                require(!info.has("sparse"))
                val view = views.getJSONObject(info.getInt("bufferView"))
                require(view.getInt("buffer") == 0)
                val components = when (type) {
                    "VEC4" -> 4
                    "VEC3" -> 3
                    else -> 1
                }
                val elementSize = components * if (componentType == 5126) 4 else 2
                val offset = info.optInt("byteOffset")
                val viewOffset = view.optInt("byteOffset")
                val viewLength = view.getInt("byteLength")
                val stride = view.optInt("byteStride", elementSize)
                val count = info.getInt("count")
                require(count > 0 && stride >= elementSize && offset >= 0 && viewOffset >= 0)
                require(offset + (count - 1L) * stride + elementSize <= viewLength)
                require(viewOffset.toLong() + viewLength <= binarySize)
                return Accessor(viewOffset + offset, stride, count, components)
            }

            fun visit(nodeId: Int) {
                val node = nodes.getJSONObject(nodeId)
                require(listOf("matrix", "translation", "rotation", "scale").none(node::has))
                if (node.has("mesh")) {
                    val instanceAttrs = node.optJSONObject("extensions")
                        ?.optJSONObject("EXT_mesh_gpu_instancing")?.getJSONObject("attributes")
                    val instances = instanceAttrs?.let {
                        val translation = accessor(it.getInt("TRANSLATION"), "VEC3", 5126)
                        val rotation = accessor(it.getInt("ROTATION"), "VEC4", 5126)
                        val scale = accessor(it.getInt("SCALE"), "VEC3", 5126)
                        require(translation.count == rotation.count && rotation.count == scale.count)
                        Instances(translation, rotation, scale)
                    }
                    val primitives = meshes.getJSONObject(node.getInt("mesh")).getJSONArray("primitives")
                    for (i in 0 until primitives.length()) {
                        val primitive = primitives.getJSONObject(i)
                        require(primitive.optInt("mode", 4) == 4)
                        val attrs = primitive.getJSONObject("attributes")
                        val position = accessor(attrs.getInt("POSITION"), "VEC3", 5126)
                        val normal = accessor(attrs.getInt("NORMAL"), "VEC3", 5126)
                        require(position.count == normal.count)
                        val index = if (primitive.has("indices")) {
                            accessor(primitive.getInt("indices"), "SCALAR", 5123).also {
                                require(it.stride == 2)
                            }
                        } else null
                        require((index?.count ?: position.count) % 3 == 0)
                        val material = if (primitive.has("material")) materials.getJSONObject(primitive.getInt("material")) else null
                        val pbr = material?.optJSONObject("pbrMetallicRoughness")
                        val color = pbr?.optJSONArray("baseColorFactor")
                        val emissive = material?.optJSONArray("emissiveFactor")
                        draws += Draw(
                            position, normal, index,
                            Material(
                                FloatArray(3) { color?.optDouble(it, 1.0)?.toFloat() ?: 1f },
                                FloatArray(3) { emissive?.optDouble(it, 0.0)?.toFloat() ?: 0f },
                                pbr?.optDouble("metallicFactor", 1.0)?.toFloat() ?: 1f,
                                pbr?.optDouble("roughnessFactor", 1.0)?.toFloat() ?: 1f,
                                material?.optBoolean("doubleSided") ?: false,
                            ),
                            instances,
                        )
                    }
                }
                node.optJSONArray("children")?.let { children ->
                    for (i in 0 until children.length()) visit(children.getInt(i))
                }
            }
            val roots = scene.getJSONArray("nodes")
            for (i in 0 until roots.length()) visit(roots.getInt(i))
            require(draws.isNotEmpty())
            return KaiyuanGlb(data, draws)
        }
    }
}
