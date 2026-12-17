package cn.edu.haust.campusassistant.ui.screen.home

/**
 * 首页两态的**几何公式**（纯函数，可单测）。
 *
 * 抽出来的原因：这些数值是「照抄 CSS」的核心证据，散落在各个 `graphicsLayer { }` 里
 * 无法被测试守住。第 2 批曾把抽屉位移、顶栏位移、底卡位移全部写错（分别写成
 * 整屏下沉、120px、200px），就是因为公式不可测。
 *
 * ## 真源（`harmony/ref-kexiaomiao/apps/web/src/app.css`）
 * | 元素 | 选择器 | 关闭/隐藏态 | 行号 |
 * |---|---|---|---|
 * | 抽屉 | `.home-sheet-wrap` | `translate3d(0,100%,0)` | 3436 |
 * | 顶栏 | `.home-map-topbar.is-pushed` | `translate3d(0,-56px,0)` + `opacity:0` | 3021-3024 |
 * | 底卡 | `.home-map-dock.is-hidden` | `translate3d(0,28px,0)` + `opacity:0` | 3241-3245 |
 * | 底栏 | `.mobile-nav.in-sub` | `translate3d(0,calc(100% + safe + 28px),0)` | 1262 |
 *
 * ⚠️ **抽屉与底栏的位移公式不是同一个**。负责人 2026-12-13 的描述里把
 * `.mobile-nav.in-sub` 的 `100% + safeBottom + 28px` 当成了抽屉的位移，
 * 但 `.home-sheet-wrap` 是 `position:fixed; inset:0; height:100dvh`，
 * 它的 `100%` 就已经让整块面板完全出屏，不需要再加 safe/28。
 * 本文件按 CSS 真值实现，该差异登记在变更报告 D-05。
 *
 * ## 进度语义
 * `progress = 0` 表示**抽屉收起、地图态**；`progress = 1` 表示**抽屉展开**。
 * 首屏默认 `progress = 1`（负责人要求，参考站源码是 0）。
 */
object HomeSheetGeometry {
    internal fun startsOpening(dx: Float, dy: Float): Boolean = dy < 0f && -dy > kotlin.math.abs(dx)

    /** 抽屉纵向位移（px）。`progress=1` → 0（贴合屏幕顶部）；`progress=0` → 一屏高度。 */
    fun sheetTranslationY(progress: Float, viewportHeightPx: Float): Float =
        (1f - progress) * viewportHeightPx

    /** 顶部悬浮栏纵向位移（px）。展开时上移 56px（`app.css:3022`）。 */
    fun topBarTranslationY(progress: Float): Float = -56f * progress

    /** 顶部悬浮栏不透明度。展开时淡出。 */
    fun topBarAlpha(progress: Float): Float = (1f - progress).coerceIn(0f, 1f)

    /** 顶部悬浮栏实测像素位移（`dp * density` 修正，`-56dp * progress`）。 */
    fun topBarTranslationPx(progress: Float, density: Float): Float = -56f * density * progress

    /** 顶部悬浮栏拖动时实测不透明度（`1 - progress * 1.35`）。 */
    fun topBarAlphaLive(progress: Float): Float = (1f - progress * 1.35f).coerceIn(0f, 1f)

    /** 底部浮卡纵向位移（px）。展开时下沉 28px（`app.css:3242`）。 */
    fun dockTranslationY(progress: Float): Float = 28f * progress

    /** 底部浮卡实测像素位移（`dp * density` 修正，`28dp * progress`）。 */
    fun dockTranslationPx(progress: Float, density: Float): Float = 28f * density * progress

    /** 底部浮卡不透明度。 */
    fun dockAlpha(progress: Float): Float = (1f - progress).coerceIn(0f, 1f)

    /**
     * 松手惯性判定（`Home.tsx:594-708` 同源，按密度折算为 dp/ms）：
     * - 关闭态上拉：`v < -0.32 dp/ms || projectedY < vh * 0.72` → 展开
     * - 展开态下拉：`!(v > 0.32 dp/ms || projectedY > vh * 0.28)` → 保持展开
     */
    fun snapDecision(
        currentY: Float,
        velocityPxPerSec: Float,
        viewportHeightPx: Float,
        density: Float,
        wasOpen: Boolean,
    ): Boolean {
        if (viewportHeightPx <= 1f || density <= 0f) return wasOpen
        val velocityDpPerMs = velocityPxPerSec / (density * 1000f)
        val projectedY = currentY + velocityDpPerMs * density * 150f
        return if (!wasOpen) {
            velocityDpPerMs < -0.32f || projectedY < viewportHeightPx * 0.72f
        } else {
            velocityDpPerMs <= 0.32f && projectedY <= viewportHeightPx * 0.28f
        }
    }

    /**
     * 底部浮卡距屏幕底边的距离（dp）。
     *
     * `.home-map-dock { bottom: calc(var(--nav-h) + var(--safe-bottom) + 14px) }`
     * （`app.css:3232`）。`--nav-h=60`，safe 由 `navigationBarsPadding()` 另行承担，
     * 所以这里只返回 74。
     */
    const val DOCK_BOTTOM_INSET_DP: Int = 74

    /**
     * 抽屉滚动区底部留白（dp）。
     *
     * `.home-sheet-scroll { padding-bottom: calc(var(--nav-h) + var(--safe-bottom) + 26px) }`
     * （`app.css:3457`）。参考站 nav-h=60 → 60+26=86，加上安全区约 24 = 110。
     * 本端底栏实际占位是 66dp（BottomMargin 8 + Padding 5×2 + ButtonHeight 48），
     * 比 nav-h 的 60 多 6dp，故取 66 + 26 + 8 余量 = 100（safe 已由 navigationBarsPadding 承担）。
     */
    const val SHEET_SCROLL_BOTTOM_DP: Int = 100

    /** 抽屉升降时长（ms）。`.home-sheet-wrap { transition: transform 340ms var(--ik-spring) }`。 */
    const val SHEET_ANIM_MS: Int = 340

    /**
     * 「列表已在顶部仍继续下拉」累计多少 px 触发收起。
     *
     * 参考站用 `projectedY > vh * 0.28` + 速度判定（`Home.tsx:544-546`）；
     * 本端用固定阈值 160px（≈64dp @2.5x），配合 nestedScroll 的 available.y 累计。
     */
    const val DRAG_CLOSE_THRESHOLD_PX: Float = 160f
}
