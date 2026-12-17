package cn.edu.haust.campusassistant.core.design.theme

import androidx.compose.ui.graphics.Color
import cn.edu.haust.campusassistant.core.design.token.CCColor
import cn.edu.haust.campusassistant.core.design.token.CCDarkColor
import cn.edu.haust.campusassistant.core.design.token.CCGlass
import cn.edu.haust.campusassistant.core.design.token.CCMotion
import cn.edu.haust.campusassistant.core.design.token.CCShadow

/**
 * 液态玻璃两档的渲染参数（纯函数，便于 JVM 单测）。
 *
 * ## 为什么要有这一层
 * 「液态玻璃质感」在参考端是两套真实渲染路径：
 * - `refraction` → `GlassTabs` / `GlassButton material="tinted|clear"`，WebGL 折射；
 * - `lite` → `ag-btn-css` / `.lg-lite-seg`，纯 CSS 半透明。
 *
 * Android 没有 WebGL 折射引擎，按 CONTRACT §7.3 降级：
 * - `REFRACTION`：半透明白底 + 顶部内高光 + 选中胶囊渐变 + `Modifier.blur()`
 *   光晕（API 31 以下 `blur` 自动忽略，无需版本判断）；
 * - `LITE`：近乎实心的纯色底，不加模糊与高光。
 *
 * 把数值抽到这里，组件只负责「画」，档位切换不再是死开关，也方便单测断言
 * 两档确实不同。
 *
 * ## 为什么还放 DS-03/10/12/16/17 的取值
 * 这些是「跨组件共享、按明暗切换」的纯数值，散落在各个 Composable 里会
 * 各写一遍分支。集中到这里后，本文件是唯一的事实源，单测能锁住每一对值。
 */
object GlassVisuals {

    /** 底栏 / 弹窗的玻璃底色。refraction 更透（0.72），lite 近乎实心（0.97）。 */
    fun tabBarBackground(mode: GlassMode, dark: Boolean): Color = when (mode) {
        GlassMode.REFRACTION -> if (dark) CCDarkColor.BackdropNav else CCGlass.Background
        GlassMode.LITE -> if (dark) Color(0xF7181922) else Color(0xF7FFFFFF)
    }

    /** 底栏描边：refraction 用半透明白折光边，lite 用实心浅描边。 */
    fun tabBarBorder(mode: GlassMode, dark: Boolean): Color = when (mode) {
        GlassMode.REFRACTION -> if (dark) CCDarkColor.BackdropNavBorder else CCGlass.Border
        GlassMode.LITE -> if (dark) Color(0x1FFFFFFF) else Color(0xFFEEEBF2)
    }

    /** 底栏选中滑块：refraction 走白→浅靛渐变（玻璃透镜感），lite 走实心白。 */
    fun tabIndicatorIsGradient(mode: GlassMode): Boolean = mode == GlassMode.REFRACTION

    /** 是否绘制模糊光晕（`Modifier.blur()`）。lite 档关闭，省一次离屏绘制。 */
    fun drawsGlow(mode: GlassMode): Boolean = mode == GlassMode.REFRACTION

    /** 是否绘制顶部内高光（`inset 0 1.5px 1px rgba(255,255,255,.96)`）。 */
    fun drawsInnerHighlight(mode: GlassMode): Boolean = mode == GlassMode.REFRACTION

    /**
     * 分段控件轨道底色。
     *
     * refraction：半透明白（玻璃躺在轨道上）；lite：`rgba(15,23,42,.06)` 深色薄轨
     * （`.lg-lite-seg`）。两者在同一张浅底页面上肉眼可辨。
     */
    fun segmentedTrack(mode: GlassMode, dark: Boolean): Color = when (mode) {
        // 折射档：参考端 glass-tabs.tsx:63 `bg-black/[0.05]` / `dark:bg-white/[0.08]`（兼容白底卡片与灰白画布）
        GlassMode.REFRACTION -> if (dark) Color(0x14FFFFFF) else Color(0x0D000000)
        // 轻量档：`.lg-lite-seg` 的 rgba(15,23,42,.06)
        GlassMode.LITE -> if (dark) CCDarkColor.SegTrack else CCColor.SegTrack
    }

    /** 分段控件轨道描边：refraction 用白色折光边，lite 用 `--line`。 */
    fun segmentedBorder(mode: GlassMode, dark: Boolean): Color = when (mode) {
        GlassMode.REFRACTION -> if (dark) Color(0x33FFFFFF) else Color(0x80FFFFFF)
        GlassMode.LITE -> if (dark) CCDarkColor.Hairline else CCColor.SegBorder
    }

    /** 分段控件的选中指示器是否用白→浅靛渐变（refraction）。 */
    fun segmentedIndicatorIsGradient(mode: GlassMode): Boolean = mode == GlassMode.REFRACTION

    /** 分段控件指示器动画时长：折射档 340ms（与底栏滑块同曲线节奏），lite 160ms。 */
    fun segmentedAnimationMs(mode: GlassMode): Int =
        if (mode == GlassMode.REFRACTION) CCMotion.PILL_MS else 160

    /** 底部抽屉 / 弹窗底色：refraction 半透明（0.92），lite 近乎实心（0.98）。 */
    fun sheetBackground(mode: GlassMode, dark: Boolean): Color = when (mode) {
        GlassMode.REFRACTION -> if (dark) Color(0xEB181A21) else Color(0xEBFFFFFF)
        GlassMode.LITE -> if (dark) Color(0xFA17161C) else Color(0xFAFFFFFF)
    }

    /** 悬浮 CTA 是否叠发光（refraction）；lite 仅保留品牌渐变与投影。 */
    fun ctaGlows(mode: GlassMode): Boolean = mode == GlassMode.REFRACTION

    // ══════════════════════════════════════════════════════════════════════
    //  DS-10：阴影 token
    // ══════════════════════════════════════════════════════════════════════

    /**
     * 焦点卡投影色：浅色 `--ik-shadow-wash`，深色 `0 8px 24px rgba(0,0,0,.36)`。
     * DS-10 要求 `WashColor` 精确等于 rgba(82,79,208,.28)。
     */
    fun focusShadowColor(dark: Boolean): Color =
        if (dark) CCShadow.WashDarkColor else CCShadow.WashColor

    /** 品牌紫投影色：浅色 `--ik-shadow-iris`，深色 rgba(94,85,214,.42)。 */
    fun irisShadowColor(dark: Boolean): Color =
        if (dark) CCShadow.IrisFloatColor else CCShadow.IrisColor

    // ══════════════════════════════════════════════════════════════════════
    //  DS-04：焦点卡深色
    // ══════════════════════════════════════════════════════════════════════

    /**
     * 焦点卡渐变：浅色 `--ik-wash-top → --ik-wash-bottom`；
     * 深色 `#373789 → #534da8`（tokens.css:121-122）。
     */
    fun focusCardGradient(dark: Boolean): List<Color> =
        if (dark) listOf(CCDarkColor.WashTop, CCDarkColor.WashBottom)
        else listOf(CCColor.WashTop, CCColor.WashBottom)

    /**
     * 焦点卡装饰层（左上径向高光 + 右下同心环）是否绘制。
     *
     * DS-04：此前深色下 `decorations = !dark` 把装饰层关掉，导致深色焦点卡变成
     * 一块纯色板。参考端深色保留了同一套白色低透明度装饰，只是渐变变深。
     */
    fun focusCardDecorations(dark: Boolean): Boolean = true

    // ══════════════════════════════════════════════════════════════════════
    //  DS-13：开关颜色（app-glass-kit.css:11-43）
    // ══════════════════════════════════════════════════════════════════════

    /** 开关轨道：浅关 rgba(148,163,184,.34) / 浅开 #546fc6 / 深关 rgba(255,255,255,.16) / 深开 #5b78c7 */
    fun switchTrack(checked: Boolean, dark: Boolean): Color = when {
        dark && checked -> Color(0xFF5B78C7)
        dark -> Color(0x29FFFFFF)
        checked -> Color(0xFF546FC6)
        else -> Color(0x5794A3B8)
    }

    /** 开关选中态的微光投影 rgba(91,120,199,.34)；关闭时不画。 */
    fun switchGlow(checked: Boolean, dark: Boolean): Color? = when {
        !checked -> null
        dark -> Color(0x575B78C7)
        else -> Color(0x575B78C7)
    }

    /** 开关顶部的 inset 高光 rgba(255,255,255,.24)（仅选中态）。 */
    fun switchInnerHighlight(checked: Boolean): Color? =
        if (checked) Color(0x3DFFFFFF) else null

    // ══════════════════════════════════════════════════════════════════════
    //  DS-12：通知未读圆点
    // ══════════════════════════════════════════════════════════════════════

    /** 圆点尺寸 6dp / 上边距 8dp（`.notice-item-dot`）。 */
    val noticeDotSizeDp = 6
    val noticeDotTopDp = 8

    /** 未读圆点颜色：浅色 #2549e5，深色 `--brand` = #8f85ff。 */
    fun noticeDotColor(dark: Boolean): Color =
        if (dark) CCDarkColor.Iris else CCColor.NoticeDot

    /** 已读圆点完全隐藏（`opacity: 0`），不是灰点。 */
    fun noticeDotAlpha(read: Boolean): Float = if (read) 0f else 1f

    // ══════════════════════════════════════════════════════════════════════
    //  DS-16：底部 CTA / ActionSheet
    // ══════════════════════════════════════════════════════════════════════

    /**
     * `--ag-cta-bg`：浅色 `rgba(88,108,224,.88) → rgba(66,84,196,.92)`；
     * 深色 `rgba(72,92,146,.64) → rgba(46,60,102,.72)`。
     */
    fun ctaGradient(dark: Boolean): List<Color> =
        if (dark) listOf(Color(0xA3485C92), Color(0xB82E3C66))
        else listOf(Color(0xE0586CE0), Color(0xEB4254C4))

    /** `--ag-cta-text`：浅色纯白，深色 #f3f6ff。 */
    fun ctaTextColor(dark: Boolean): Color =
        if (dark) Color(0xFFF3F6FF) else Color.White

    /** CTA 描边 rgba(255,255,255,.22) 与顶部 inset 高光 rgba(255,255,255,.34)。 */
    val ctaBorder: Color = Color(0x38FFFFFF)
    val ctaInnerHighlight: Color = Color(0x57FFFFFF)

    /** ActionSheet 遮罩 rgba(0,0,0,.46)，对应 CSS 的 backdrop-filter blur(8px)。 */
    val sheetScrim: Color = Color(0x75000000)

    /** ActionSheet 背后近似 `blur(28px)` 的白色/黑色薄雾。 */
    fun sheetBlurTint(dark: Boolean): Color =
        if (dark) Color(0x66FFFFFF) else Color(0x99FFFFFF)

    // ══════════════════════════════════════════════════════════════════════
    //  DS-17：画布渐变
    // ══════════════════════════════════════════════════════════════════════

    /**
     * `body { background: linear-gradient(180deg, var(--ik-ground-top) 0%, var(--ik-ground) 44%) }`。
     * 返回 `(顶部色, 44% 处色)`；44% 之后保持 ground。
     */
    fun canvasGradient(dark: Boolean): Pair<Color, Color> =
        if (dark) CCDarkColor.GroundTop to CCDarkColor.Ground
        else CCColor.GroundTop to CCColor.Ground

    /** 渐变停靠点 0.44（CSS 44%）。 */
    const val CANVAS_GRADIENT_STOP = 0.44f

    // ══════════════════════════════════════════════════════════════════════
    //  DS-11：AppHeader 字号（app-glass-kit.css:223-245）
    // ══════════════════════════════════════════════════════════════════════

    /** `.ag-header-title` 1.24rem ≈ 19.84px（root 16px 基准）。 */
    const val headerTitleSp = 19.8f
    /** `.ag-header.is-root .ag-header-title` 1.65rem ≈ 26.4px。 */
    const val headerTitleRootSp = 26.4f
    /** `.ag-header-sub` 0.78rem ≈ 12.48px。 */
    const val headerSubSp = 12.5f

    // ══════════════════════════════════════════════════════════════════════
    //  DS-15：深色胶囊
    // ══════════════════════════════════════════════════════════════════════

    /** 深色胶囊顶部 inset 高光 `inset 0 1px 1px rgba(255,255,255,.22)`。 */
    val capsuleInnerHighlight: Color = Color(0x38FFFFFF)

    // ══════════════════════════════════════════════════════════════════════
    //  engine.ts:1752-1758 / 1808 / 2730：FROST_PASS 预模糊与 BackSkip
    // ══════════════════════════════════════════════════════════════════════

    /** FROST_PASS 常量：大玻璃磨砂预生成低分辨率纹理的阈值与倍率（engine.ts:1808）。 */
    object FrostPass {
        const val AREA = 150_000f
        const val SIGMA = 5f
        const val TEXEL = 2.5f
        const val MOST = 3
        /** 磨砂预通道纹理倍率（0 = 不启用）：sigma>=5 且面积>=150000 设备px²（engine.ts:2730）。 */
        fun texelFor(halfWidthPx: Float, halfHeightPx: Float, dpr: Float, frostBlur: Float, frostEdge: Float): Int {
            val sigma = maxOf(0f, frostBlur) * minOf(1f, maxOf(0.05f, frostEdge)) * dpr
            val area = 4f * halfWidthPx * halfHeightPx * dpr * dpr
            if (sigma < SIGMA || area < AREA) return 0
            return minOf(MOST, kotlin.math.floor(sigma / TEXEL).toInt())
        }
    }

    /** BackSkip（engine.ts:1752-1758）：全磨砂且 blurMix==1 时按磨砂软化程度跳过 mip 层（0..2）。 */
    fun backSkipOf(halfWidthPx: Float, halfHeightPx: Float, blurPx: Float, blurMix: Float, frostEdge: Float, dpr: Float): Int {
        if (blurMix < 1f) return 0
        val soft = maxOf(0f, blurPx) * minOf(1f, maxOf(0.05f, frostEdge)) * dpr
        if (soft <= 0f) return 0
        val level = kotlin.math.floor(kotlin.math.log2(soft * 0.8f) - 0.5f).toInt()
        return level.coerceIn(0, 2)
    }

    // ══════════════════════════════════════════════════════════════════════
    //  DS-06：底栏拖拽几何（与参考端 App.tsx:1696-1748 同一公式）
    // ══════════════════════════════════════════════════════════════════════

    /**
     * 手指横向坐标 → 浮动滑块位置（单位：项索引，可小数）。
     *
     * `raw = ((x - left - padding) / (width - 2*padding)) * count - 0.5`，
     * 再 clamp 到 `[0, count-1]`。与参考端完全一致，`padding` 固定 5px。
     */
    fun dragPosition(pointerX: Float, barLeft: Float, barWidth: Float, count: Int): Float {
        if (count <= 1) return 0f
        val innerW = (barWidth - 10f).coerceAtLeast(1f)
        val raw = ((pointerX - barLeft - 5f) / innerW) * count - 0.5f
        return raw.coerceIn(0f, (count - 1).toFloat())
    }

    /**
     * 松手时的目标页签。
     *
     * 先用 `round(lastPos)`；若与起点相同但水平位移 ≥ 24px，则按方向 ±1。
     */
    fun dragTargetIndex(lastPos: Float, startIndex: Int, dx: Float, count: Int): Int {
        var target = Math.round(lastPos)
        if (target == startIndex && kotlin.math.abs(dx) >= 24f) {
            target = startIndex + if (dx > 0) 1 else -1
        }
        return target.coerceIn(0, (count - 1).coerceAtLeast(0))
    }

    /**
     * 是否已越过「横向拖拽」启动阈值：水平位移 ≥10px 且大于垂直位移的 1.1 倍。
     */
    fun dragStarted(dx: Float, dy: Float): Boolean {
        val adx = kotlin.math.abs(dx)
        return adx >= 10f && adx > kotlin.math.abs(dy) * 1.1f
    }
}