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

    private const val FLASH_AGSL = """
        uniform shader surface;
        uniform float2 center;
        uniform float reach;
        uniform float amount;

        half4 main(float2 point) {
            half4 color = surface.eval(point);
            if (color.a <= 0.0) return color;
            float3 glass = float3(color.rgb) / float(color.a);
            float2 delta = (point - center) / max(reach, 1.0);
            float glow = amount * exp(-dot(delta, delta));
            float luma = max(dot(glass, float3(0.2126, 0.7152, 0.0722)), 0.0001);
            glass *= pow(luma, 1.0 / (1.0 + glow)) / luma;
            return half4(clamp(glass, 0.0, 1.0) * color.a, color.a);
        }
    """

    /** 在现有材质上应用 MIT 上游 engine.ts 的 GLOW 亮度变化。 */
    fun createFlashEffect(): ((Float, Float, Float, Float) -> RenderEffect)? {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return null
        return runCatching {
            val shader = RuntimeShader(FLASH_AGSL)
            val effect: (Float, Float, Float, Float) -> RenderEffect = { x, y, reach, amount ->
                shader.setFloatUniform("center", x, y)
                shader.setFloatUniform("reach", reach)
                shader.setFloatUniform("amount", amount)
                AndroidRenderEffect.createRuntimeShaderEffect(shader, "surface").asComposeRenderEffect()
            }
            effect
        }.getOrNull()
    }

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
            float touch = max(1.0 - touchDistance, 0.0) * press.z;
            float rimLight = clamp(reflection * mix(1.0, 0.43, dark) * thickness, 0.0, 0.94);
            float touchLight = clamp(touch * mix(0.30, 0.16, dark), 0.0, 1.0);

            float3 pigment = mix(float3(0.34, 0.36, 0.44), float3(0.02, 0.025, 0.045), dark);
            // Rim is the glass's own reflection; LIGHT is then laid over the finished glass as
            // white, exactly as engine.ts:1573-1577 (`mix(glass, vec3(1), min(white, 1))`).
            float3 glass = pigment * shade * (1.0 - rimLight) + float3(rimLight);
            float alpha = shade * (1.0 - rimLight) + rimLight;
            float mixWhite = clamp(touchLight, 0.0, 1.0);
            glass = mix(glass, float3(1.0), mixWhite);
            alpha = mix(alpha, 1.0, mixWhite);
            return half4(glass, alpha);
        }
    """

    private const val LIQUID_GLASS_AGSL = """
        uniform shader composable;
        uniform float2 iResolution;
        uniform float samplePadding;
        uniform float cornerRadius;
        uniform float refractionPx;
        uniform float isDark;
        uniform float colorSplit;
        uniform float bendCurve;
        uniform float magnify;
        // MIRROR (engine.ts:402-443,1519-1562)：边缘环境反射
        uniform float mirrorOn;
        uniform float mirrorBand;
        uniform float mirrorDepth;
        uniform float mirrorGain;
        uniform float mirrorDim;
        uniform float mirrorFall;
        uniform float mirrorReach;
        // FROST (engine.ts:1385-1428,2570-2636)：边缘更深的磨砂 + 锐利弯折按 blurMix 混入
        uniform float frostBlur;
        uniform float frostEdge;
        uniform float frostMix;

        float sdRoundedBox(float2 p, float2 b, float r) {
            float2 q = abs(p) - b + r;
            return min(max(q.x, q.y), 0.0) + length(max(q, 0.0)) - r;
        }

        half4 sampleBackdrop(float2 point) {
            float2 sampleSize = iResolution + 2.0 * samplePadding;
            return composable.eval(clamp(point, float2(0.5), sampleSize - 0.5));
        }

        float3 unpremul(half4 c) {
            return c.a > 0.0001 ? float3(c.rgb) / float(c.a) : float3(0.0);
        }

        half4 main(float2 fragCoord) {
            float2 point = fragCoord - samplePadding;
            float2 halfSize = iResolution * 0.5;
            float2 p = point - halfSize;
            float r = min(cornerRadius, min(halfSize.x, halfSize.y));
            float dist = sdRoundedBox(p, halfSize, r);

            float rimBand = max(10.0, min(halfSize.x, halfSize.y) * 0.55);
            float t = clamp(1.0 - abs(dist) / rimBand, 0.0, 1.0);
            float rim = pow(t, max(bendCurve, 0.05));
            // engine.ts:1329：dir 是圆角矩形 SDF 的梯度（shape(local+e)-dist），不是中心放射，
            // 圆角处折射方向才正确。
            float edgeProbe = 1.0;
            float2 sdfGrad = float2(
                sdRoundedBox(p + float2(edgeProbe, 0.0), halfSize, r) - dist,
                sdRoundedBox(p + float2(0.0, edgeProbe), halfSize, r) - dist);
            float2 dir = length(sdfGrad) > 0.0001 ? normalize(sdfGrad) : float2(0.0);
            // engine.ts:1410-1411: magnify pulls samples towards the centre; bend follows pow(edge, bendCurve).
            float2 samplePoint = fragCoord + p * magnify;
            float2 bend = -dir * (rim * refractionPx);
            // engine.ts:1005-1010 / 1363-1376 bent()：沿弯折方向 7 次采样，R 偏远端、G 居中、B 偏近端，
            // 各通道按 1 / 0.6667 / 0.3333 权重线性混合；透明源按 alpha 反预乘后沿用中心 alpha。
            half4 color = sampleBackdrop(samplePoint + bend);
            if (colorSplit > 0.0 && rim > 0.0) {
                float split = colorSplit;
                float3 a = unpremul(sampleBackdrop(samplePoint + bend * (1.0 + split)));
                float3 b = unpremul(sampleBackdrop(samplePoint + bend * (1.0 + split * 0.6667)));
                float3 c = unpremul(sampleBackdrop(samplePoint + bend * (1.0 + split * 0.3333)));
                float3 d = unpremul(sampleBackdrop(samplePoint + bend));
                float3 f = unpremul(sampleBackdrop(samplePoint + bend * (1.0 - split * 0.3333)));
                float3 g = unpremul(sampleBackdrop(samplePoint + bend * (1.0 - split * 0.6667)));
                float3 k = unpremul(sampleBackdrop(samplePoint + bend * (1.0 - split)));
                float3 bentRgb = float3(
                    (a.r + b.r * 0.6667 + c.r * 0.3333) * 0.5,
                    (b.g * 0.3333 + c.g * 0.6667 + d.g + f.g * 0.6667 + g.g * 0.3333) / 3.0,
                    (f.b * 0.3333 + g.b * 0.6667 + k.b) * 0.5);
                color = half4(clamp(bentRgb, 0.0, 1.0) * float(color.a), color.a);
            }
            // 磨砂（engine.ts:1385-1428）：只在玻璃内部生效（dist<0）；
            // 边缘 sigma 按 frostEdge * rim^1.3 加深；13 抽头高斯核近似 frosted() 的 patch 采样。
            // 锐利弯折结果与磨砂按 frostMix 混合（1=纯磨砂，<1 保留锐利色散）。
            if (frostBlur > 0.01 && dist < 0.0) {
                float edgeAmt = clamp(rim, 0.0, 1.0);
                float sigma = max(frostBlur * mix(1.0, frostEdge, pow(edgeAmt, 1.3)), 0.001);
                float2 centerPoint = samplePoint + bend;
                // engine.ts:987-1003 frosted()：32 抽头黄金角螺旋（半径到 2.5σ），
                // 与上游高斯权重 exp(-0.5*r^2/σ^2) 完全一致。
                half4 frost = half4(0.0);
                float total = 0.0;
                float invSigma2 = 1.0 / (sigma * sigma);
                for (int i = 0; i < 32; i++) {
                    float f = float(i) + 0.5;
                    float radius = sqrt(f / 32.0) * 2.5 * sigma;
                    float angle = f * 2.39996323;
                    float weight = exp(-0.5 * radius * radius * invSigma2);
                    frost += sampleBackdrop(centerPoint + radius * float2(cos(angle), sin(angle))) * weight;
                    total += weight;
                }
                frost = frost / max(total, 0.0001);
                color = mix(color, frost, clamp(frostMix, 0.0, 1.0));
            }

            // 边缘环境反射 MIRROR（engine.ts:1508-1562）：只在玻璃内部（dist<0）从玻璃轮廓
            // rimAt = point - dir*dist 向外看 3×3 软补丁；下方按相反方向取同权重样本作为本底，
            // 再以 (seen-under)*gain 求边缘着色与提亮，避免把玻璃自身透出的颜色误当邻居。
            if (mirrorOn > 0.5 && dist < 0.0 && color.a > 0.0) {
                float insideEdge = -dist;
                float depthPx = max(1.0, mirrorDepth * min(halfSize.x, halfSize.y));
                float into = clamp(insideEdge / depthPx, 0.0, 1.0);
                float look = mirrorReach * (1.0 - into);
                float2 rimAt = point - dir * dist;
                float2 across = float2(-dir.y, dir.x) * 2.0;
                float inside = min(halfSize.x, halfSize.y);
                float3 baseUnder = unpremul(color);
                float3 seen = float3(0.0);
                float3 beneath = float3(0.0);
                for (int i = 0; i < 3; i++) {
                    float share = i == 0 ? 0.25 : (i == 1 ? 0.35 : 0.4);
                    float ahead = look * (0.4 + 0.3 * float(i));
                    float2 outward = rimAt + dir * ahead;
                    half4 s1 = sampleBackdrop(outward);
                    half4 s2 = sampleBackdrop(outward + across);
                    half4 s3 = sampleBackdrop(outward - across);
                    float3 se = unpremul(s1);
                    float3 sa = s2.a > 0.0 ? unpremul(s2) : se;
                    float3 sb = s3.a > 0.0 ? unpremul(s3) : se;
                    seen += (se * 0.4 + sa * 0.3 + sb * 0.3) * share;
                    float2 inward = rimAt - dir * min(ahead, inside);
                    half4 u1 = sampleBackdrop(inward);
                    half4 u2 = sampleBackdrop(inward + across);
                    half4 u3 = sampleBackdrop(inward - across);
                    float3 ue = unpremul(u1);
                    float3 ua = u2.a > 0.0 ? unpremul(u2) : ue;
                    float3 ub = u3.a > 0.0 ? unpremul(u3) : ue;
                    beneath += (ue * 0.4 + ua * 0.3 + ub * 0.3) * share;
                }
                float3 lies = abs(beneath - baseUnder);
                float lieMax = max(max(lies.r, lies.g), lies.b);
                float3 under = mix(baseUnder, beneath, smoothstep(0.08, 0.24, lieMax));
                float3 differs = (seen - under) * mirrorGain;
                float muchRaw = max(max(abs(differs.r), abs(differs.g)), abs(differs.b));
                float3 hue = differs / max(muchRaw, 1e-4);
                float much = min(muchRaw, 1.0);
                float band = pow(1.0 - into, mirrorFall) * mirrorBand * smoothstep(0.0, 7.0, insideEdge);
                float mirror = clamp(band, 0.0, 1.0) * much;
                float3 glassNow = unpremul(color);
                glassNow *= 1.0 - max(-hue, 0.0) * mirror * mirrorDim;
                glassNow += max(clamp(under + hue, 0.0, 1.0) - glassNow, 0.0) * mirror;
                color.rgb = half3(clamp(glassNow, 0.0, 1.0)) * color.a;
            }

            float topFactor = clamp(1.0 - (point.y / max(1.0, iResolution.y)) * 1.85, 0.0, 1.0);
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
        samplePaddingPx: Int = 0,
        dispersion: Float = 0.12f,
        bendCurve: Float = 1.6f,
        magnify: Float = 0f,
        refractionScale: Float = 1f,
        mirror: Boolean = true,
        frostEdge: Float = 1f,
        frostMix: Float = 1f,
    ): RenderEffect? {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return null
        if (blurRadiusPx <= 0.5f) {
            // engine.ts clear glass: sharp bend with no system blur; still build AGSL when available.
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU || widthPx <= 2f || heightPx <= 2f) return null
            return runCatching {
                createAgslDirect(
                    widthPx = widthPx,
                    heightPx = heightPx,
                    cornerRadiusPx = cornerRadiusPx,
                    dark = dark,
                    samplePaddingPx = samplePaddingPx,
                    colorSplit = dispersion.coerceAtLeast(0f) * 0.35f,
                    bendCurve = bendCurve,
                    magnify = magnify,
                    refractionScale = refractionScale,
                    mirror = mirror,
                    frostBlurPx = 0f,
                    frostEdge = frostEdge,
                    frostMix = frostMix,
                ).asComposeRenderEffect()
            }.getOrNull()
        }
        // engine.ts:2570-2730：frostEdge 决定磨砂边缘加深系数与预模糊 mip 强度。
        val effectiveFrostEdge = frostEdge.coerceIn(0.05f, 2f)
        val effectiveBlur = blurRadiusPx * minOf(1f, effectiveFrostEdge)
        val blurEffect = runCatching { createBlurAndroidEffect(effectiveBlur, saturate) }
            .getOrNull() ?: return null
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && widthPx > 2f && heightPx > 2f) {
            val refraction = runCatching {
                createAgslChainedEffect(
                    blurEffect = blurEffect,
                    widthPx = widthPx,
                    heightPx = heightPx,
                    cornerRadiusPx = cornerRadiusPx,
                    dark = dark,
                    samplePaddingPx = samplePaddingPx,
                    colorSplit = dispersion.coerceAtLeast(0f) * 0.35f,
                    bendCurve = bendCurve,
                    magnify = magnify,
                    refractionScale = refractionScale,
                    mirror = mirror,
                    frostBlurPx = effectiveBlur,
                    frostEdge = effectiveFrostEdge,
                    frostMix = frostMix,
                )
            }.getOrNull()
            if (refraction != null) return refraction.asComposeRenderEffect()
        }
        return blurEffect.asComposeRenderEffect()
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
    private fun createAgslDirect(
        widthPx: Float,
        heightPx: Float,
        cornerRadiusPx: Float,
        dark: Boolean,
        samplePaddingPx: Int,
        colorSplit: Float,
        bendCurve: Float = 1.6f,
        magnify: Float = 0f,
        refractionScale: Float = 1f,
        mirror: Boolean = true,
        frostBlurPx: Float = 0f,
        frostEdge: Float = 1f,
        frostMix: Float = 1f,
    ): AndroidRenderEffect {
        val shader = RuntimeShader(LIQUID_GLASS_AGSL).apply {
            setFloatUniform("iResolution", widthPx, heightPx)
            setFloatUniform("samplePadding", samplePaddingPx.toFloat())
            setFloatUniform("cornerRadius", cornerRadiusPx.coerceIn(0f, min(widthPx, heightPx) * 0.5f))
            setFloatUniform("refractionPx", min(14f, min(widthPx, heightPx) * 0.14f) * refractionScale.coerceIn(0f, 3.7f))
            setFloatUniform("isDark", if (dark) 1f else 0f)
            setFloatUniform("colorSplit", colorSplit)
            setFloatUniform("bendCurve", bendCurve.coerceIn(0.05f, 20f))
            setFloatUniform("magnify", magnify.coerceIn(-0.5f, 0.5f))
            applyMirrorUniforms(mirror, widthPx, heightPx)
            applyFrostUniforms(frostBlurPx, frostEdge, frostMix)
        }
        return AndroidRenderEffect.createRuntimeShaderEffect(shader, "composable")
    }

    @RequiresApi(33)
    private fun RuntimeShader.applyFrostUniforms(frostBlurPx: Float, frostEdge: Float, frostMix: Float) {
        setFloatUniform("frostBlur", frostBlurPx)
        setFloatUniform("frostEdge", frostEdge)
        setFloatUniform("frostMix", frostMix)
    }

    @RequiresApi(33)
    private fun RuntimeShader.applyMirrorUniforms(mirror: Boolean, widthPx: Float, heightPx: Float) {
        setFloatUniform("mirrorOn", if (mirror) 1f else 0f)
        setFloatUniform("mirrorBand", 0.7f)
        setFloatUniform("mirrorDepth", 0.58f)
        setFloatUniform("mirrorGain", 1.8f)
        setFloatUniform("mirrorDim", 0.65f)
        setFloatUniform("mirrorFall", 1f)
        setFloatUniform("mirrorReach", maxOf(24f, minOf(96f, 0.55f * maxOf(widthPx, heightPx))))
    }

    @RequiresApi(33)
    private fun createAgslChainedEffect(
        blurEffect: AndroidRenderEffect,
        widthPx: Float,
        heightPx: Float,
        cornerRadiusPx: Float,
        dark: Boolean,
        samplePaddingPx: Int,
        colorSplit: Float,
        bendCurve: Float = 1.6f,
        magnify: Float = 0f,
        refractionScale: Float = 1f,
        mirror: Boolean = true,
        frostBlurPx: Float = 0f,
        frostEdge: Float = 1f,
        frostMix: Float = 1f,
    ): AndroidRenderEffect {
        val shader = RuntimeShader(LIQUID_GLASS_AGSL).apply {
            setFloatUniform("iResolution", widthPx, heightPx)
            setFloatUniform("samplePadding", samplePaddingPx.toFloat())
            setFloatUniform("cornerRadius", cornerRadiusPx.coerceIn(0f, min(widthPx, heightPx) * 0.5f))
            setFloatUniform("refractionPx", min(10f, min(widthPx, heightPx) * 0.14f) * refractionScale.coerceIn(0f, 3.7f))
            setFloatUniform("isDark", if (dark) 1f else 0f)
            setFloatUniform("colorSplit", colorSplit)
            setFloatUniform("bendCurve", bendCurve.coerceIn(0.05f, 20f))
            setFloatUniform("magnify", magnify.coerceIn(-0.5f, 0.5f))
            applyMirrorUniforms(mirror, widthPx, heightPx)
            applyFrostUniforms(frostBlurPx, frostEdge, frostMix)
        }
        val agsl = AndroidRenderEffect.createRuntimeShaderEffect(shader, "composable")
        return AndroidRenderEffect.createChainEffect(agsl, blurEffect)
    }
}