package top.qianze.campus.core.design.theme

import androidx.compose.ui.graphics.Color
import top.qianze.campus.core.design.token.CCColor
import top.qianze.campus.core.design.token.CCDarkColor
import top.qianze.campus.core.design.token.CCGlass
import top.qianze.campus.core.design.token.CCMotion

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
        // 折射档：半透明白玻璃轨道，透出画布形成「浮起」层次
        GlassMode.REFRACTION -> if (dark) Color(0x1FFFFFFF) else Color(0xB3FFFFFF)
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
        GlassMode.REFRACTION -> if (dark) Color(0xF0241A26) else Color(0xEBFFFFFF)
        GlassMode.LITE -> if (dark) Color(0xFA18171E) else Color(0xFAFFFFFF)
    }

    /** 悬浮 CTA 是否叠发光（refraction）；lite 仅保留品牌渐变与投影。 */
    fun ctaGlows(mode: GlassMode): Boolean = mode == GlassMode.REFRACTION
}
