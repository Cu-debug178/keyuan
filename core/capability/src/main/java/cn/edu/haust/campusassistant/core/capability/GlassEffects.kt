package cn.edu.haust.campusassistant.core.capability

import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.RenderEffect as AndroidRenderEffect
import android.graphics.RuntimeShader
import android.graphics.Shader
import android.os.Build
import androidx.annotation.RequiresApi
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.RenderEffect
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.asComposeRenderEffect
import kotlin.math.min

/**
 * 液态玻璃原生渲染效果工厂 —— 契约 §10 能力检测收口点（版本判断仅允许在本模块出现）。
 *
 * - API 31–32：`RenderEffect.createBlurEffect` + 饱和度增强
 * - API 33+：叠加 AGSL `RuntimeShader` 圆角 SDF 边缘折射 + 顶部 Fresnel 高光
 * - API < 31：返回 `null`，调用方自然走半透明玻璃降级渲染
 */
object GlassEffects {

    private const val SURFACE_LIGHT_AGSL = """
        uniform float2 bounds;
        uniform float cornerRadius;
        uniform float pixelsPerDp;
        uniform float dark;
        uniform float thickness;
        uniform float3 press;

        half4 main(float2 point) {
            float2 halfSize = bounds * 0.5;
            float maxRadius = min(halfSize.x, halfSize.y);
            float radius = cornerRadius < 0.0
                ? maxRadius
                : clamp(cornerRadius, 0.0, maxRadius);
            radius = max(radius, 0.5);
            float2 p = point - halfSize;
            float2 rounded = p - clamp(p, -halfSize + radius, halfSize - radius);
            float distance = length(rounded);
            float depth = radius - distance;
            if (depth <= 0.0) return half4(0.0);

            float2 normal = rounded / max(distance, 0.001);
            float up = clamp(-normal.y, 0.0, 1.0);
            float down = clamp(normal.y, 0.0, 1.0);
            float left = clamp(-normal.x, 0.0, 1.0);
            float right = clamp(normal.x, 0.0, 1.0);

            float bevel = max(min(radius, 18.0 * pixelsPerDp), 1.0);
            float innerBand = 1.0 - smoothstep(bevel * 0.024, bevel * 0.22, depth);
            float deepBand = 1.0 - smoothstep(bevel * 0.13, bevel * 0.72, depth);
            float hx = (depth - bevel * 0.42) / max(bevel * 0.26, 0.5);
            float ring = exp(-hx * hx);

            float shade = innerBand * (up * 0.11 + left * 0.07 + right * 0.035 + down * 0.018) +
                deepBand * left * 0.055 +
                ring * (right * 0.055 + up * 0.035 + left * 0.025 + down * 0.018);
            shade = clamp(shade * mix(1.0, 0.85, dark) * thickness, 0.0, 0.26);

            float edge = abs(depth - 0.95 * pixelsPerDp);
            float rim = 1.0 - smoothstep(0.15 * pixelsPerDp, 1.65 * pixelsPerDp, edge);
            float reflection = rim * (0.14 + 0.43 * down + 0.23 * right + 0.20 * left);
            float reach = clamp(max(bounds.x, bounds.y) * 0.9, 36.0 * pixelsPerDp, 180.0 * pixelsPerDp);
            float touchDistance = length(point - press.xy) / reach;
            float touch = (1.0 - smoothstep(0.0, 1.0, touchDistance)) * press.z;
            float light = clamp(reflection * mix(1.0, 0.43, dark) * thickness +
                touch * mix(0.32, 0.22, dark), 0.0, 0.94);

            float3 pigment = mix(float3(0.34, 0.36, 0.44), float3(0.02, 0.025, 0.045), dark);
            return half4(pigment * shade * (1.0 - light) + float3(light),
                shade * (1.0 - light) + light);
        }
    """

    private const val LIQUID_GLASS_AGSL = """
        uniform shader composable;
        uniform float2 iResolution;
        uniform float cornerRadius;
        uniform float refractionPx;
        uniform float isDark;

        float sdRoundedBox(float2 p, float2 b, float r) {
            float2 q = abs(p) - b + r;
            return min(max(q.x, q.y), 0.0) + length(max(q, 0.0)) - r;
        }

        half4 main(float2 fragCoord) {
            float2 halfSize = iResolution * 0.5;
            float2 p = fragCoord - halfSize;
            float r = min(cornerRadius, min(halfSize.x, halfSize.y));
            float dist = sdRoundedBox(p, halfSize, r);

            float rimBand = max(10.0, min(halfSize.x, halfSize.y) * 0.55);
            float t = clamp(1.0 - abs(dist) / rimBand, 0.0, 1.0);
            float rim = t * t;
            float2 dir = length(p) > 0.001 ? normalize(p) : float2(0.0);
            float2 sampleCoord = clamp(
                fragCoord - dir * (rim * refractionPx),
                float2(0.5),
                iResolution - float2(0.5)
            );
            half4 color = composable.eval(sampleCoord);

            float topFactor = clamp(1.0 - (fragCoord.y / max(1.0, iResolution.y)) * 1.85, 0.0, 1.0);
            float rimBoost = rim * (isDark > 0.5 ? 0.12 : 0.22) * (0.35 + 0.65 * topFactor);
            // The backdrop is premultiplied. Transparent pixels must stay transparent at the rim.
            color.rgb = min(color.rgb + half3(rimBoost) * color.a, half3(color.a));
            return color;
        }
    """

    /** 生成实时模糊（可选饱和度增强）效果；API < 31 或半径过小时返回 `null`。 */
    fun createBlurRenderEffect(
        radiusPx: Float,
        saturate: Float = 1f,
    ): RenderEffect? {
        if (radiusPx <= 0.5f) return null
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return null
        return runCatching {
            createBlurAndroidEffect(radiusPx, saturate).asComposeRenderEffect()
        }.getOrNull()
    }

    /**
     * 只绘制材质的内阴影、圆边反光与触点亮斑，可叠加在任意现有背景上。
     * 在地图或同一绘制层内部也能使用，无需采样按钮所在的画面。
     */
    fun createSurfaceLight(
        widthPx: Float,
        heightPx: Float,
        density: Float,
        dark: Boolean,
        strength: Float,
        cornerRadiusPx: Float = -1f,
    ): ((Float, Float, Float) -> Brush)? {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU || widthPx < 2f || heightPx < 2f) return null
        return runCatching {
            val shader = RuntimeShader(SURFACE_LIGHT_AGSL).apply {
                setFloatUniform("bounds", widthPx, heightPx)
                setFloatUniform("cornerRadius", cornerRadiusPx)
                setFloatUniform("pixelsPerDp", density)
                setFloatUniform("dark", if (dark) 1f else 0f)
                setFloatUniform("thickness", strength)
                setFloatUniform("press", 0f, 0f, 0f)
            }
            val brush = ShaderBrush(shader)
            val light: (Float, Float, Float) -> Brush = { x, y, amount ->
                shader.setFloatUniform("press", x, y, amount)
                brush
            }
            light
        }.getOrNull()
    }

    /** 生成完整液态玻璃效果（模糊 + 饱和度 + API 33+ AGSL 边缘折射）。 */
    fun createLiquidGlassEffect(
        widthPx: Float,
        heightPx: Float,
        cornerRadiusPx: Float,
        blurRadiusPx: Float,
        dark: Boolean,
        saturate: Float = 1.50f,
    ): RenderEffect? {
        if (blurRadiusPx <= 0.5f) return null
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return null
        return runCatching {
            val blurEffect = createBlurAndroidEffect(blurRadiusPx, saturate)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                widthPx > 2f &&
                heightPx > 2f
            ) {
                createAgslChainedEffect(
                    blurEffect = blurEffect,
                    widthPx = widthPx,
                    heightPx = heightPx,
                    cornerRadiusPx = cornerRadiusPx,
                    dark = dark,
                ).asComposeRenderEffect()
            } else {
                blurEffect.asComposeRenderEffect()
            }
        }.getOrNull()
    }

    @RequiresApi(31)
    private fun createBlurAndroidEffect(
        radiusPx: Float,
        saturate: Float,
    ): AndroidRenderEffect {
        val clampedRadius = radiusPx.coerceIn(0.6f, 80f)
        val blur = AndroidRenderEffect.createBlurEffect(
            clampedRadius,
            clampedRadius,
            Shader.TileMode.CLAMP,
        )
        if (kotlin.math.abs(saturate - 1f) < 0.01f) return blur
        val matrix = ColorMatrix().apply { setSaturation(saturate) }
        val colorFilter = AndroidRenderEffect.createColorFilterEffect(ColorMatrixColorFilter(matrix))
        return AndroidRenderEffect.createChainEffect(colorFilter, blur)
    }

    @RequiresApi(33)
    private fun createAgslChainedEffect(
        blurEffect: AndroidRenderEffect,
        widthPx: Float,
        heightPx: Float,
        cornerRadiusPx: Float,
        dark: Boolean,
    ): AndroidRenderEffect {
        val shader = RuntimeShader(LIQUID_GLASS_AGSL).apply {
            setFloatUniform("iResolution", widthPx, heightPx)
            setFloatUniform("cornerRadius", cornerRadiusPx.coerceIn(0f, min(widthPx, heightPx) * 0.5f))
            setFloatUniform("refractionPx", min(10f, min(widthPx, heightPx) * 0.14f))
            setFloatUniform("isDark", if (dark) 1f else 0f)
        }
        val agsl = AndroidRenderEffect.createRuntimeShaderEffect(shader, "composable")
        return AndroidRenderEffect.createChainEffect(agsl, blurEffect)
    }
}
