package cn.edu.haust.campusassistant.ui.screen.home

import android.opengl.GLES30 as GL
import android.opengl.Matrix
import android.util.Log
import androidx.annotation.Keep
import kotlin.math.pow

internal object KaiyuanLayerBridge {
    init { System.loadLibrary("kaiyuan_models") }

    @Keep
    external fun createHost(renderer: KaiyuanGlRenderer): Long
}

/** Runs on MapLibre's OpenGL render thread and uses the current map framebuffer. */
@Keep
internal class KaiyuanGlRenderer(
    private val dark: Boolean,
    private val readiness: (Boolean) -> Unit,
) {
    @Volatile var models: Map<KaiyuanModel, KaiyuanGlb> = emptyMap()
    @Volatile var closed = false

    private val buffers = mutableMapOf<KaiyuanModel, Int>()
    private val scratch = IntArray(1)
    private val inverse = FloatArray(16)
    private val lights = if (dark) NIGHT_LIGHTS else DAY_LIGHTS
    private val water = linearRgb(if (dark) 0x165173 else 0x52a8ca)
    private var vao = 0
    private var program = 0
    private var failed = false
    private var ready = false
    private var mvpLocation = -1
    private var eyeLocation = -1
    private var baseLocation = -1
    private var emissionLocation = -1
    private var materialLocation = -1
    private var liftLocation = -1

    @Keep
    fun draw(matrix: FloatArray, zoom: Double) {
        if (closed || failed) return
        val snapshot = models
        if (KaiyuanModel.WATER !in snapshot || KaiyuanModel.BUILDINGS !in snapshot) return
        try {
            if (program == 0) initialize()
            GL.glUseProgram(program)
            GL.glBindVertexArray(vao)
            GL.glEnable(GL.GL_DEPTH_TEST)
            GL.glDepthMask(true)
            GL.glDepthFunc(GL.GL_LEQUAL)
            GL.glDepthRangef(0f, 1f)
            GL.glColorMask(true, true, true, true)
            GL.glDisable(GL.GL_BLEND)
            GL.glDisable(GL.GL_STENCIL_TEST)
            GL.glFrontFace(GL.GL_CCW)
            GL.glUniformMatrix4fv(mvpLocation, 1, false, matrix, 0)
            if (Matrix.invertM(inverse, 0, matrix, 0) && inverse[11] != 0f) {
                GL.glUniform3f(eyeLocation, inverse[8] / inverse[11], inverse[9] / inverse[11], inverse[10] / inverse[11])
            }

            for ((model, mesh) in snapshot) {
                if (model.visible(zoom, dark)) drawModel(model, mesh)
            }
            checkGl("draw")
            if (!ready) {
                ready = true
                readiness(true)
            }
        } catch (error: Throwable) {
            failed = true
            Log.w(TAG, "MapLibre GLB draw failed", error)
            readiness(false)
        } finally {
            runCatching { GL.glBindVertexArray(0) }
        }
    }

    @Keep
    fun release(contextActive: Boolean) {
        // CustomLayerHost文档：deinitialize/contextLost 的 GL 上下文均处于活跃状态，
        // release(true) 可直接删除；contextLost 时句柄已失效，仅遗忘并在新上下文重建。
        if (contextActive) {
            for (buffer in buffers.values) {
                scratch[0] = buffer
                GL.glDeleteBuffers(1, scratch, 0)
            }
            if (vao != 0) {
                scratch[0] = vao
                GL.glDeleteVertexArrays(1, scratch, 0)
            }
            if (program != 0) GL.glDeleteProgram(program)
        }
        buffers.clear()
        vao = 0
        program = 0
        ready = false
        failed = false
    }

    private fun initialize() {
        val vertex = compileShader(GL.GL_VERTEX_SHADER, VERTEX_SHADER)
        try {
            val fragment = compileShader(GL.GL_FRAGMENT_SHADER, FRAGMENT_SHADER)
            try {
                program = GL.glCreateProgram()
                check(program != 0)
                GL.glAttachShader(program, vertex)
                GL.glAttachShader(program, fragment)
                GL.glLinkProgram(program)
                GL.glGetProgramiv(program, GL.GL_LINK_STATUS, scratch, 0)
                check(scratch[0] != 0) { GL.glGetProgramInfoLog(program) }
            } finally {
                GL.glDeleteShader(fragment)
            }
        } finally {
            GL.glDeleteShader(vertex)
        }
        GL.glUseProgram(program)
        mvpLocation = GL.glGetUniformLocation(program, "mvp")
        eyeLocation = GL.glGetUniformLocation(program, "eye")
        baseLocation = GL.glGetUniformLocation(program, "baseColor")
        emissionLocation = GL.glGetUniformLocation(program, "emission")
        materialLocation = GL.glGetUniformLocation(program, "material")
        liftLocation = GL.glGetUniformLocation(program, "lift")
        GL.glUniform3fv(GL.glGetUniformLocation(program, "lights[0]"), 4, lights, 0)
        GL.glGenVertexArrays(1, scratch, 0)
        vao = scratch[0]
        check(vao != 0)
        checkGl("initialize")
    }

    private fun compileShader(type: Int, source: String): Int {
        val shader = GL.glCreateShader(type)
        check(shader != 0)
        GL.glShaderSource(shader, source)
        GL.glCompileShader(shader)
        GL.glGetShaderiv(shader, GL.GL_COMPILE_STATUS, scratch, 0)
        if (scratch[0] != 0) return shader
        val error = GL.glGetShaderInfoLog(shader)
        GL.glDeleteShader(shader)
        error(error)
    }

    private fun drawModel(model: KaiyuanModel, mesh: KaiyuanGlb) {
        val buffer = buffers.getOrPut(model) {
            GL.glGenBuffers(1, scratch, 0)
            val id = scratch[0]
            check(id != 0)
            GL.glBindBuffer(GL.GL_ARRAY_BUFFER, id)
            GL.glBufferData(GL.GL_ARRAY_BUFFER, mesh.data.remaining(), mesh.data, GL.GL_STATIC_DRAW)
            id
        }
        GL.glBindBuffer(GL.GL_ARRAY_BUFFER, buffer)
        GL.glBindBuffer(GL.GL_ELEMENT_ARRAY_BUFFER, buffer)
        val isWater = model == KaiyuanModel.WATER
        GL.glUniform1f(liftLocation, if (isWater) 0.04f else 0f)
        for (draw in mesh.draws) {
            attribute(0, draw.position, 0)
            attribute(1, draw.normal, 0)
            val instances = draw.instances
            if (instances == null) {
                for (index in 2..4) GL.glDisableVertexAttribArray(index)
                GL.glVertexAttrib3f(2, 0f, 0f, 0f)
                GL.glVertexAttrib4f(3, 0f, 0f, 0f, 1f)
                GL.glVertexAttrib3f(4, 1f, 1f, 1f)
            } else {
                attribute(2, instances.translation, 1)
                attribute(3, instances.rotation, 1)
                attribute(4, instances.scale, 1)
            }
            val material = draw.material
            if (material.doubleSided) GL.glDisable(GL.GL_CULL_FACE) else GL.glEnable(GL.GL_CULL_FACE)
            GL.glCullFace(GL.GL_BACK)
            GL.glUniform3fv(baseLocation, 1, if (isWater) water else material.baseColor, 0)
            GL.glUniform3fv(emissionLocation, 1, material.emission, 0)
            GL.glUniform3f(materialLocation, if (isWater) 0.05f else material.metallic,
                if (isWater) 0.45f else material.roughness, if (model == KaiyuanModel.EVENING) 1.35f else 1f)
            val count = instances?.translation?.count ?: 1
            val indices = draw.index
            if (indices == null) {
                GL.glDrawArraysInstanced(GL.GL_TRIANGLES, 0, draw.position.count, count)
            } else {
                GL.glDrawElementsInstanced(GL.GL_TRIANGLES, indices.count, GL.GL_UNSIGNED_SHORT, indices.offset, count)
            }
        }
    }

    private fun attribute(location: Int, accessor: KaiyuanGlb.Accessor, divisor: Int) {
        GL.glEnableVertexAttribArray(location)
        GL.glVertexAttribPointer(location, accessor.components, GL.GL_FLOAT, false, accessor.stride, accessor.offset)
        GL.glVertexAttribDivisor(location, divisor)
    }

    private fun checkGl(operation: String) {
        val error = GL.glGetError()
        check(error == GL.GL_NO_ERROR) { "$operation: GLES error 0x${error.toString(16)}" }
    }

    companion object {
        private const val TAG = "KaiyuanModelLayer"

        private fun linearRgb(rgb: Int, strength: Float = 1f): FloatArray =
            FloatArray(3) { channel ->
                val component = ((rgb shr ((2 - channel) * 8)) and 255) / 255f
                val linear = if (component <= 0.04045f) component / 12.92f
                    else ((component + 0.055f) / 1.055f).pow(2.4f)
                linear * strength
            }

        private val DAY_LIGHTS = linearRgb(0xf4f9ff, 1.75f) + linearRgb(0xdce6d9, 1.75f) +
            linearRgb(0xfffaf0, 1.35f) + linearRgb(0xdceaff, 0.62f)
        private val NIGHT_LIGHTS = linearRgb(0x7ca2d6, 0.85f) + linearRgb(0x1f3640, 0.85f) +
            linearRgb(0x9ec0f2, 0.65f) + linearRgb(0x43628e, 0.35f)

        private const val VERTEX_SHADER = """#version 300 es
            layout(location=0) in vec3 position;
            layout(location=1) in vec3 normal;
            layout(location=2) in vec3 translation;
            layout(location=3) in vec4 rotation;
            layout(location=4) in vec3 scale;
            uniform mat4 mvp;
            uniform float lift;
            out vec3 surfaceNormal;
            out vec3 surfacePosition;
            vec3 rotate(vec3 v) {
                return v + 2.0 * cross(rotation.xyz, cross(rotation.xyz, v) + rotation.w * v);
            }
            void main() {
                surfacePosition = rotate(position * scale) + translation + vec3(0.0, lift, 0.0);
                surfaceNormal = rotate(normal / scale);
                gl_Position = mvp * vec4(surfacePosition, 1.0);
            }"""

        private const val FRAGMENT_SHADER = """#version 300 es
            precision highp float;
            in vec3 surfaceNormal;
            in vec3 surfacePosition;
            out vec4 color;
            uniform vec3 eye;
            uniform vec3 lights[4];
            uniform vec3 baseColor;
            uniform vec3 emission;
            uniform vec3 material;
            const float pi = 3.14159265;
            vec3 directLight(vec3 n, vec3 v, vec3 l, vec3 radiance, vec3 diffuse, vec3 f0, float roughness) {
                vec3 h = normalize(v + l);
                float nl = clamp(dot(n, l), 0.0, 1.0);
                float nv = clamp(dot(n, v), 0.0, 1.0);
                float nh = clamp(dot(n, h), 0.0, 1.0);
                float vh = clamp(dot(v, h), 0.0, 1.0);
                float alpha = roughness * roughness;
                float a2 = alpha * alpha;
                float d = nh * nh * (a2 - 1.0) + 1.0;
                float distribution = a2 / (pi * d * d);
                float gv = nl * sqrt(nv * nv * (1.0 - a2) + a2);
                float gl = nv * sqrt(nl * nl * (1.0 - a2) + a2);
                float visibility = 0.5 / max(gv + gl, 1e-6);
                vec3 fresnel = mix(f0, vec3(1.0), pow(1.0 - vh, 5.0));
                return radiance * nl * (diffuse / pi + distribution * visibility * fresnel);
            }
            // Three.js r187 ACESFilmicToneMapping (ACESInputMat -> RRTAndODTFit -> ACESOutputMat)
            // with toneMappingExposure 1.18, followed by linear->sRGB output transfer.
            vec3 RRTAndODTFit(vec3 v) {
                vec3 a = v * (v + 0.0245786) - 0.000090537;
                vec3 b = v * (0.983729 * v + 0.4329510) + 0.238081;
                return a / b;
            }
            vec3 toneMap(vec3 color) {
                const mat3 ACESInputMat = mat3(
                    vec3(0.59719, 0.07600, 0.02840),
                    vec3(0.35458, 0.90834, 0.13383),
                    vec3(0.04823, 0.01566, 0.83777));
                const mat3 ACESOutputMat = mat3(
                    vec3(1.60475, -0.10208, -0.00327),
                    vec3(-0.53108, 1.10813, -0.07276),
                    vec3(-0.07367, -0.00605, 1.07602));
                color *= 1.18 / 0.6;
                color = ACESInputMat * color;
                color = RRTAndODTFit(color);
                color = ACESOutputMat * color;
                color = clamp(color, 0.0, 1.0);
                return mix(color * 12.92, 1.055 * pow(color, vec3(1.0 / 2.4)) - 0.055, step(vec3(0.0031308), color));
            }
            void main() {
                vec3 n = normalize(surfaceNormal) * (gl_FrontFacing ? 1.0 : -1.0);
                vec3 v = normalize(eye - surfacePosition);
                vec3 diffuse = baseColor * (1.0 - material.x);
                vec3 f0 = mix(vec3(0.04), baseColor, material.x);
                float roughness = max(material.y, 0.0525);
                vec3 irradiance = mix(lights[1], lights[0], 0.5 + 0.5 * n.y);
                vec3 c = irradiance * diffuse / pi + emission * material.z;
                c += directLight(n, v, normalize(vec3(-220.0, 360.0, 260.0)), lights[2], diffuse, f0, roughness);
                c += directLight(n, v, normalize(vec3(240.0, 180.0, -220.0)), lights[3], diffuse, f0, roughness);
                color = vec4(toneMap(c), 1.0);
            }"""
    }
}
