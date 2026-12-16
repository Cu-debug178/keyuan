package cn.edu.haust.campusassistant.core.design.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.unit.dp
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import cn.edu.haust.campusassistant.core.design.token.CCColor
import cn.edu.haust.campusassistant.core.design.token.CCDarkColor
import cn.edu.haust.campusassistant.core.design.token.CCFontSize

/**
 * 主题 —— 视觉真源是 `harmony/ref-kexiaomiao/apps/web/src/styles/tokens.css`。
 *
 * ## 为什么 primary 是靛蓝而不是黑
 * 早期版本把 primary 映射到主文字色（黑），那是「中性黑白灰」时期的决定。
 * 最终裁决要求 1:1 移植 kexiaomiao，其唯一主动作色是 `--ik-iris: #5548d9`。
 * 所以 primary = Iris。黑色只作为文字层级（Ink），不再承担动作色语义。
 *
 * ## 为什么不用动态取色（Material You）
 * 契约 §3.0.1 冻结了业务状态色（绿=空闲/橙=充电/红=故障），动态取色会把它们
 * 替换成壁纸色，状态语义直接失效。即使启用，也只在 `CCStatusColor` 之外生效。
 * 当前骨架阶段**默认关闭**，等 UI 验收后再作为可选开关接入。
 */
private val LightColors = lightColorScheme(
    primary = CCColor.Iris,
    onPrimary = Color.White,
    primaryContainer = CCColor.IrisTint,
    onPrimaryContainer = CCColor.Iris,
    secondary = CCColor.Slate,
    onSecondary = Color.White,
    background = CCColor.Ground,
    onBackground = CCColor.Ink,
    surface = CCColor.Card,
    onSurface = CCColor.Ink,
    surfaceVariant = CCColor.Chip,
    onSurfaceVariant = CCColor.Grey,
    outline = CCColor.Outline,
    outlineVariant = CCColor.Hairline,
    error = CCColor.Fault,
    onError = Color.White,
)

/**
 * 深色方案 —— 逐项对应 tokens.css 的 `[data-theme="dark"]`。
 *
 * 状态色保持不变：它们是业务语义，不随明暗翻转。
 * 深色下 `--ik-shadow-card: none`，所以卡片靠 `Card(#1c1b22)` 与画布的
 * 明度差拉开层次，而不是靠投影。
 */
private val DarkColors = darkColorScheme(
    primary = CCDarkColor.Iris,
    onPrimary = CCDarkColor.BrandInk,
    primaryContainer = CCDarkColor.IrisTint,
    onPrimaryContainer = CCDarkColor.IrisPale,
    secondary = CCDarkColor.Slate,
    onSecondary = CCDarkColor.BrandInk,
    background = CCDarkColor.Ground,
    onBackground = CCDarkColor.Ink,
    surface = CCDarkColor.Card,
    onSurface = CCDarkColor.Ink,
    surfaceVariant = CCDarkColor.Chip,
    onSurfaceVariant = CCDarkColor.Grey,
    outline = CCDarkColor.Outline,
    outlineVariant = CCDarkColor.Hairline,
    error = CCColor.Fault,
    onError = Color.White,
)

/**
 * 字体 —— 契约 §3.7 要求只用系统字体栈，不引入网络字体。
 * Android 的字肉由系统决定（Roboto + Noto Sans SC），这里只定字号/字重/行高。
 *
 * 字距参考 kexiaomiao：大标题 `h1 { letter-spacing: -.5px }`（桌面）/`0`（手机）。
 * 契约 §3.8 统一层级，这里取 -0.5sp 作为超大标题的收紧值。
 */
private val CCTypography = Typography(
    headlineLarge = TextStyle(
        fontSize = CCFontSize.H1,
        fontWeight = FontWeight.Bold,
        lineHeight = 41.sp,
        letterSpacing = (-0.5).sp,
    ),
    titleLarge = TextStyle(
        fontSize = CCFontSize.H2,
        fontWeight = FontWeight.Bold,
        lineHeight = 28.sp,
        letterSpacing = (-0.3).sp,
    ),
    titleMedium = TextStyle(
        fontSize = CCFontSize.H3,
        fontWeight = FontWeight.SemiBold,
        lineHeight = 22.sp,
    ),
    bodyLarge = TextStyle(
        fontSize = CCFontSize.Body,
        fontWeight = FontWeight.Normal,
        lineHeight = 21.sp,
    ),
    bodyMedium = TextStyle(
        fontSize = CCFontSize.Sm,
        fontWeight = FontWeight.Normal,
        lineHeight = 18.sp,
    ),
    labelSmall = TextStyle(
        fontSize = CCFontSize.Xs,
        fontWeight = FontWeight.Medium,
        lineHeight = 14.sp,
    ),
)

/**
 * 能力检测注入点。
 *
 * 业务层只通过 LocalCapability 问「这个能力有没有」，禁止写 Build.VERSION 分支
 * （CONTRACT §10）。
 */
val LocalCapability = staticCompositionLocalOf<Any?> { null }

/** 当前是否深色 —— 供需要按主题取色的组件（如玻璃底栏）读取，避免各自调 isSystemInDarkTheme。 */
val LocalIsDark = staticCompositionLocalOf { false }

/**
 * 液态玻璃质感两档 —— 对应参考端 `glass-mode.ts` 的 `GlassMode`
 * （`refraction` / `lite`）。
 *
 * - `REFRACTION`：折射档。玻璃组件用半透明白底 + 顶部内高光 + 选中胶囊渐变/
 *   模糊光晕，观感更「湿」；
 * - `LITE`：轻量档。同一批组件改为近乎实心的纯色（不加模糊、不加高光），
 *   省电且低配机更稳。
 *
 * 为什么枚举定义在 `:core:design` 而不是复用 `:core:datastore.GlassMode`：
 * 设计模块不依赖 datastore（依赖方向只能是 app → core）。两个枚举的 wire 值
 * 一一对应，由 `MainActivity` 在注入时做映射。
 */
enum class GlassMode { REFRACTION, LITE }

/** 当前系统「减少动态效果」无障碍开关（CONTRACT §8.6）。 */
val LocalReducedMotion = staticCompositionLocalOf { false }

/** 根画布实时捕捉图层，供浮动玻璃控件（如底栏）读取底层内容并执行实时 RenderEffect 折射模糊。 */
val LocalBackdropLayer = staticCompositionLocalOf<GraphicsLayer?> { null }

/** 根画布实时捕捉图层在窗口中的原点坐标，供跨容器采样对齐。 */
val LocalBackdropOrigin = staticCompositionLocalOf { Offset.Zero }

/** 浮动底栏占用的底部视觉留白（不包含系统导航栏高度），供各一级页内滚动底间距使用。 */
val LocalTabBarInset = staticCompositionLocalOf { 0.dp }

/** 标记当前子树正处于 `ccBackdropSource` 内部，防止自引用递归绘制。 */
val LocalInsideBackdropSource = staticCompositionLocalOf { false }

/** 全站弹窗背景实时模糊引用计数控制器 —— 任何 Modal/Dialog/ActionSheet 打开时自动模糊底层内容。 */
class ModalBlurController {
    private var count by mutableIntStateOf(0)
    val active: Boolean get() = count > 0
    fun acquire() {
        count += 1
    }
    fun release() {
        if (count > 0) count -= 1
    }
}

val LocalModalBlur = staticCompositionLocalOf<ModalBlurController?> { null }

/**
 * 当前玻璃质感档位。
 *
 * 这是让「外观与主题 → 液态玻璃质感」真正生效的唯一入口：所有玻璃组件
 * （底栏 / 分段控件 / 底部抽屉 / 悬浮 CTA / 弹窗）都读它决定渲染分支。
 * 默认折射档，与参考端 `glass-mode.ts` 的 DEFAULT_MODE 一致。
 */
val LocalGlassMode = staticCompositionLocalOf { GlassMode.REFRACTION }

@Composable
fun CampusChargeTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    glassMode: GlassMode = GlassMode.REFRACTION,
    reducedMotion: Boolean = false,
    content: @Composable () -> Unit,
) {
    CompositionLocalProvider(
        LocalIsDark provides darkTheme,
        LocalGlassMode provides glassMode,
        LocalReducedMotion provides reducedMotion,
    ) {
        MaterialTheme(
            colorScheme = if (darkTheme) DarkColors else LightColors,
            typography = CCTypography,
            content = content,
        )
    }
}
