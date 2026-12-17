package cn.edu.haust.campusassistant.ui.screen.home

import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.EaseInOutSine
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.lerp
import androidx.compose.ui.unit.sp
import cn.edu.haust.campusassistant.core.design.component.CCIconButton
import cn.edu.haust.campusassistant.core.design.component.ccGlassTouchFeedback
import cn.edu.haust.campusassistant.core.design.component.clickableNoRipple
import cn.edu.haust.campusassistant.core.design.component.clickablePressable
import cn.edu.haust.campusassistant.core.design.icon.CCIcons
import cn.edu.haust.campusassistant.core.design.theme.LocalIsDark
import cn.edu.haust.campusassistant.core.design.theme.LocalHaptics
import cn.edu.haust.campusassistant.core.design.token.CCColor
import cn.edu.haust.campusassistant.core.design.token.CCDarkColor
import cn.edu.haust.campusassistant.core.design.token.CCThemeColor
import cn.edu.haust.campusassistant.core.design.token.CCFontSize
import cn.edu.haust.campusassistant.core.design.token.CCMotion
import cn.edu.haust.campusassistant.core.design.token.CCRadius
import cn.edu.haust.campusassistant.core.design.token.CCShadow
import kotlinx.coroutines.delay

/* ==========================================================================
 *  首页顶部悬浮栏 —— 逐行翻译 `pages/Home.tsx:660-851` + `app.css`
 *  基准块：移动端 `@media (max-width: 760px)`（app.css:2985-3225、3504-3545）
 *
 *  结构（与源码一致）：
 *  ┌ home-map-topbar ──────────────────────────────────────────────┐
 *  │ .home-topbar-row: [.home-date-pill]        [.home-morph-search]│
 *  │ (searchOpen) .card.home-top-search-results: .home-search-row … │
 *  │ .home-topbar-body: [.home-left-stack]      [.home-map-actions] │
 *  └───────────────────────────────────────────────────────────────┘
 *
 *  CSS 与 Compose 的语义映射：
 *   · `.home-map-topbar { position:fixed }` → 本组件不自定位，由调用方放进悬浮层。
 *     只负责 `top: safe + 10`、`left/right: 14`、`gap: 8`、`align-items: flex-end`。
 *   · `pointer-events: none` + `> * { pointer-events: auto }`
 *     → Compose 天然如此：容器不拦截事件，只有可点击子元素拦截。
 *   · `transition/animation` 一律走 `animateFloatAsState`，`animate=false` 归零
 *     （对应 `@media (prefers-reduced-motion: reduce)`，app.css:1223）。
 * ========================================================================== */

// ── 尺寸常量（逐条来自 app.css:3007-3145 的移动端块） ───────────────────────
/** `.home-map-topbar { top: calc(safe-top + 10px); left/right: 14px; gap: 8px }` */
private val TopBarInsetTop = 10.dp
private val TopBarSide = 14.dp
private val TopBarGap = 8.dp
/** `.home-topbar-row { height: 40px }` */
private val TopBarRowHeight = 40.dp
/** `.home-date-pill { height: 38px; padding: 0 14px; gap: 7px }` */
private val DatePillHeight = 38.dp
private val DatePillPadX = 14.dp
private val DatePillGap = 7.dp
/** `.home-date-pill.is-hidden { translate3d(-10px, 0, 0) }` */
private val DatePillHideShift = 10.dp
/** `.home-morph-search { top: 1px; width/height: 38px }` */
private val MorphSize = 38.dp
private val MorphTop = 1.dp
/** `.home-morph-close { width/height: 34px; margin-right: 2px; scale(.7) }` */
private val MorphCloseSize = 34.dp
private val MorphCloseMarginEnd = 2.dp
private const val MorphCloseIdleScale = 0.7f
/** `.home-morph-icon svg { 17px }`、`.home-morph-close svg { 15px }` */
private val MorphIconGlyph = 17.dp
private val MorphCloseGlyph = 15.dp
/** `.home-topbar-body { gap: 10px }` */
private val TopBarBodyGap = 10.dp
/** `.home-left-stack { gap: 8px; max-width: calc(100% - 52px) }` */
private val LeftStackGap = 8.dp
private val LeftStackReserve = 52.dp
/** `.home-left-pill { min-height: 36px; gap: 7px; padding: 5px 11px 5px 6px }` */
private val LeftPillMinHeight = 36.dp
private val LeftPillGap = 7.dp
private val LeftPillPadStart = 6.dp
private val LeftPillPadEnd = 11.dp
private val LeftPillPadY = 5.dp
/** `.home-left-pill.is-class { radius:18px; padding: 6px 12px 6px 7px }` */
private val LeftPillClassRadius = 18.dp
private val LeftPillClassPadStart = 7.dp
private val LeftPillClassPadY = 6.dp
private val LeftPillClassPadEnd = 12.dp
/** `.home-left-pill:active { transform: scale(.96) }` */
private const val LEFT_PILL_PRESS_SCALE = 0.96f
/** `.home-map-actions { gap: 8px }` */
private val MapActionsGap = 8.dp
/** `.iconbtn { width/height: var(--ik-control-size)=38px }` */
private val IconBtnSize = 38.dp
/** `.fp-icon { 24px }` + `.fp-icon svg { 13px }` */
private val FpIconSize = 24.dp
private val FpIconGlyph = 13.dp
/** `.fp-badge { min-width:19px; height:19px; padding:0 6px }` */
private val FpBadgeHeight = 19.dp
private val FpBadgePadX = 6.dp
/** `.home-search-row { gap:10px; padding:11px 14px }` + `svg { 14px }` */
private val SearchRowGap = 10.dp
private val SearchRowPadX = 14.dp
private val SearchRowPadY = 11.dp
private val SearchRowGlyph = 14.dp
/** `.home-top-search-results { max-height: 44dvh; padding: 4px 0 }` */
private const val SEARCH_RESULTS_MAX_DVH = 0.44f
private val SearchResultsPadY = 4.dp
/** `.hlp-label { max-width: 148px }` */
private val HlpLabelMaxWidth = 148.dp
/** `.home-map-topbar.is-pushed { translate3d(0, -56px, 0) }` */
private val TopBarPushOffset = 56.dp

/** `transition: width 340ms var(--ik-spring)` 的曲线 */
private val SpringEasing = CubicBezierEasing(
    CCMotion.SPRING_X1, CCMotion.SPRING_Y1, CCMotion.SPRING_X2, CCMotion.SPRING_Y2,
)

/* ==========================================================================
 *  数据模型
 *
 *  ⚠️ 本文件**不定义数据模型**。权威定义在 HomeModels.kt（含 KDoc + 单测）。
 *  并行切片时本文件曾自带一份 HomeFocus / HomeSearchResult / HomeExam，
 *  与 HomeModels.kt 冲突（Redeclaration），已删除。
 * ========================================================================== */

/* ==========================================================================
 *  1. 日期胶囊 —— Home.tsx:666-674，app.css:3039-3062
 * ========================================================================== */

/**
 * 对应 `Home.tsx:666-674`，类 `.home-date-pill` / `.home-date-pill.is-hidden`。
 *
 * ```
 * app.css:3039-3058
 * .home-date-pill { inline-flex; center; gap:7px; height:38px; padding:0 14px;
 *                   radius:999px; background:rgba(255,255,255,.95);
 *                   color:ink; shadow:var(--ik-shadow-control); font-size:13px;
 *                   transition: opacity 200ms, transform 240ms spring }
 * .home-date-pill.is-hidden { opacity:0; translate3d(-10px,0,0) }
 * .home-date-pill b    { 14px/700 }
 * .home-date-pill span { grey / 12.5px / 500 }
 * app.css:3059-3062
 * [data-theme=dark] .home-date-pill { background:rgba(28,27,34,.94) }
 * ```
 *
 * 文本组成：`<b>{dayText}</b>` + `<span>{dateText} · 第 {week} 周</span>`
 * （`Home.tsx:672-673`，字面量「· 第 … 周」不可改写）。
 */
@Composable
private fun HomeDatePill(
    dayText: String,
    dateText: String,
    week: Int,
    hidden: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val dark = LocalIsDark.current
    val showAlpha by animateFloatAsState(
        targetValue = if (hidden) 0f else 1f,
        animationSpec = tween(durationMillis = CCMotion.FAST_MS),
        label = "date-pill-alpha",
    )
    val showShift by animateFloatAsState(
        targetValue = if (hidden) 0f else 1f,
        animationSpec = tween(durationMillis = 240, easing = SpringEasing),
        label = "date-pill-shift",
    )
    Row(
        modifier = modifier
            // `is-hidden`：opacity 0 + translate3d(-10px,0,0)
            .graphicsLayer {
                alpha = showAlpha
                translationX = -DatePillHideShift.toPx() * (1f - showShift)
            }
            .height(DatePillHeight)
            .then(
                if (dark) Modifier
                else Modifier.shadow(
                    elevation = CCShadow.ControlElevation,
                    shape = RoundedCornerShape(CCRadius.Full),
                    ambientColor = CCShadow.VioletGrey.copy(alpha = CCShadow.ControlAlpha),
                    spotColor = CCShadow.VioletGrey.copy(alpha = CCShadow.ControlAlpha),
                )
            )
            .clip(RoundedCornerShape(CCRadius.Full))
            .background(if (dark) CCDarkColor.TopBarDatePillBg else CCColor.TopBarDateBg)
            .ccGlassTouchFeedback(
                shape = RoundedCornerShape(CCRadius.Full),
                dark = dark,
                strength = 0.72f,
                enabled = !hidden,
            )
            // 源码只挂 onClick，无 :active 缩放规则
            .clickableNoRipple(enabled = !hidden, onClick = onClick)
            .padding(horizontal = DatePillPadX),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(DatePillGap),
    ) {
        Text(
            text = dayText,
            color = if (dark) CCDarkColor.Ink else CCColor.Ink,
            fontSize = CCFontSize.TopBarDate,
            fontWeight = FontWeight.Bold,
        )
        Text(
            text = if (week > 0) "$dateText · 第 $week 周" else dateText,
            color = if (dark) CCDarkColor.Grey else CCColor.Grey,
            fontSize = 12.5.sp,
            fontWeight = FontWeight.Medium,
        )
    }
}

/* ==========================================================================
 *  2. 变形搜索 —— Home.tsx:676-716，app.css:3155-3225
 * ========================================================================== */

/**
 * 对应 `Home.tsx:676-716`，类 `.home-morph-search` / `.home-morph-icon` /
 * `.home-morph-input` / `.home-morph-close` 及各自的 `is-open` 覆写。
 *
 * ```
 * app.css:3155-3225
 * .home-morph-search { absolute; right:0; top:1px; 38×38; radius:999px;
 *                      background:rgba(255,255,255,.96); shadow:control;
 *                      flex; align:center; overflow:hidden; cursor:pointer;
 *                      transition: width 340ms spring, box-shadow 240ms }
 * .home-morph-search.is-open { width:100%; cursor:text;
 *                              box-shadow:0 6px 22px rgba(24,30,56,.16) }
 * .home-morph-icon { 38×38; grid center; color:ink }
 * .home-morph-search.is-open .home-morph-icon { color:grey }
 * .home-morph-icon svg { 17px; stroke-width:2 }
 * .home-morph-input { flex:1; min-width:0; border:0; background:transparent;
 *                     color:ink; font-size:14px; opacity:0; pointer-events:none;
 *                     transition: opacity 200ms ease 70ms }
 * .home-morph-search.is-open .home-morph-input { opacity:1 }
 * .home-morph-input::placeholder { color:grey }
 * .home-morph-close { 34×34; margin-right:2px; circle; grey; opacity:0;
 *                     scale(.7); transition: opacity 160ms, transform 220ms spring }
 * .home-morph-search.is-open .home-morph-close { opacity:1; scale(1) }
 * .home-morph-close svg { 15px }
 * ```
 *
 * 关闭态的行为：`onClick={!searchOpen ? openSearch : undefined}`（`Home.tsx:678`），
 * 且未打开时支持 Enter/Space（`Home.tsx:682-687`）——Compose 里由
 * `clickable` 的 role=Button 覆盖键盘用户的无障碍点击语义。
 */
@Composable
private fun HomeMorphSearch(
    query: String,
    open: Boolean,
    onQueryChange: (String) -> Unit,
    onOpen: () -> Unit,
    onClose: () -> Unit,
    animateContent: Boolean,
    modifier: Modifier = Modifier,
) {
    val dark = LocalIsDark.current
    val ink = if (dark) CCDarkColor.Ink else CCColor.Ink
    val grey = if (dark) CCDarkColor.Grey else CCColor.Grey
    val focusRequester = remember { FocusRequester() }
    val keyboard = LocalSoftwareKeyboardController.current

    val widthProgress by animateFloatAsState(
        targetValue = if (open) 1f else 0f,
        animationSpec = tween(
            durationMillis = if (animateContent) CCMotion.MORPH_MS else 0,
            easing = SpringEasing,
        ),
        label = "morph-width",
    )
    val inputAlpha by animateFloatAsState(
        targetValue = if (open) 1f else 0f,
        animationSpec = tween(
            durationMillis = if (animateContent) CCMotion.FAST_MS else 0,
            delayMillis = if (animateContent && open) 70 else 0,
        ),
        label = "morph-input-alpha",
    )
    val closeAlpha by animateFloatAsState(
        targetValue = if (open) 1f else 0f,
        animationSpec = tween(
            durationMillis = if (animateContent) CCMotion.CLOSE_FADE_MS else 0,
            delayMillis = if (animateContent && open) 80 else 0,
        ),
        label = "morph-close-alpha",
    )
    val closeScaleProgress by animateFloatAsState(
        targetValue = if (open) 1f else 0f,
        animationSpec = tween(
            durationMillis = if (animateContent) 220 else 0,
            delayMillis = if (animateContent && open) 60 else 0,
            easing = SpringEasing,
        ),
        label = "morph-close-scale",
    )

    // 源码 `openSearch` 里 `setTimeout(focus, 140)`；关闭时 blur
    LaunchedEffect(open) {
        if (open) {
            delay(140)
            focusRequester.requestFocus()
            keyboard?.show()
        } else {
            keyboard?.hide()
        }
    }

    BoxWithConstraints(modifier = modifier) {
        // `.is-open { width:100% }`：以父约束为上限；无界时退回 240dp 防止 NaN
        val fullWidth = if (maxWidth == Dp.Infinity) 240.dp else maxWidth
        val width = lerp(MorphSize, fullWidth, widthProgress)

        Row(
            modifier = Modifier
                .width(width)
                .height(MorphSize)
                .then(
                    if (open) {
                        // `.is-open { box-shadow: 0 6px 22px rgba(24,30,56,.16) }`
                        Modifier.shadow(
                            elevation = 6.dp,
                            shape = RoundedCornerShape(CCRadius.Full),
                            ambientColor = if (dark) CCDarkColor.TopBarMorphOpenShadow
                            else CCColor.TopBarMorphOpenShadow,
                            spotColor = if (dark) CCDarkColor.TopBarMorphOpenShadow
                            else CCColor.TopBarMorphOpenShadow,
                        )
                    } else {
                        Modifier.shadow(
                            elevation = CCShadow.ControlElevation,
                            shape = RoundedCornerShape(CCRadius.Full),
                            ambientColor = CCShadow.VioletGrey.copy(alpha = CCShadow.ControlAlpha),
                            spotColor = CCShadow.VioletGrey.copy(alpha = CCShadow.ControlAlpha),
                        )
                    }
                )
                .clip(RoundedCornerShape(CCRadius.Full))
                .background(if (dark) CCDarkColor.TopBarPillBg else CCColor.TopBarPillBg)
                .ccGlassTouchFeedback(
                    shape = RoundedCornerShape(CCRadius.Full),
                    dark = dark,
                    strength = 0.78f,
                )
                // 关闭态整个圆钮可点；打开态交给输入框
                .then(if (open) Modifier else Modifier.clickableNoRipple(onClick = onOpen)),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            // `.home-morph-icon { 38×38; grid center; ink }`；is-open → grey
            Box(modifier = Modifier.size(MorphSize), contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = CCIcons.Search,
                    contentDescription = if (open) null else "搜索校园楼栋、快递、澡堂、充电桩",
                    tint = if (open) grey else ink,
                    modifier = Modifier.size(MorphIconGlyph),
                )
            }

            // `.home-morph-input`：flex:1；14px；ink；opacity 0→1；placeholder grey
            BasicTextField(
                value = query,
                onValueChange = onQueryChange,
                modifier = Modifier
                    .weight(1f)
                    .widthIn(min = 0.dp)
                    .graphicsLayer { alpha = inputAlpha }
                    .focusRequester(focusRequester)
                    .onPreviewKeyEvent { event ->
                        if (event.key == Key.Escape && event.type == KeyEventType.KeyDown) {
                            onClose()
                            true
                        } else {
                            false
                        }
                    },
                enabled = open,
                singleLine = true,
                textStyle = TextStyle(color = ink, fontSize = 14.sp),
                cursorBrush = SolidColor(if (dark) CCDarkColor.Iris else CCColor.Iris),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(onSearch = { keyboard?.hide() }),
                decorationBox = { inner ->
                    Box(contentAlignment = Alignment.CenterStart) {
                        if (query.isEmpty()) {
                            Text(
                                text = "查找教学楼、快递点、澡堂、充电桩…",
                                color = grey,
                                fontSize = 14.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        inner()
                    }
                },
            )

            // `.home-morph-close`：opacity 0 + scale(.7) → 1
            Box(
                modifier = Modifier
                    .padding(end = MorphCloseMarginEnd)
                    .size(MorphCloseSize)
                    .graphicsLayer {
                        alpha = closeAlpha
                        val s = lerpFloat(MorphCloseIdleScale, 1f, closeScaleProgress)
                        scaleX = s
                        scaleY = s
                    }
                    .clip(CircleShape)
                    .clickableNoRipple(enabled = open, onClick = onClose),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = CCIcons.Close,
                    contentDescription = "收起搜索",
                    tint = grey,
                    modifier = Modifier.size(MorphCloseGlyph),
                )
            }
        }
    }
}

/* ==========================================================================
 *  3. 搜索结果 —— Home.tsx:719-740，app.css:3063-3069 / 3535-3545
 * ========================================================================== */

/**
 * 对应 `Home.tsx:719-740`，外层 `section.card.home-top-search-results`。
 *
 * ```
 * app.css:3063-3069
 * .home-top-search-results { width:100%; max-height:44dvh; overflow-y:auto;
 *                            padding:4px 0; box-shadow:0 12px 32px rgba(24,30,56,.18) }
 * app.css:3535-3545
 * .home-search-row { flex; center; gap:10px; width:100%; padding:11px 14px; text-align:left }
 * .home-search-row + .home-search-row { border-top:1px solid var(--ik-hairline) }
 * .home-search-row b { flex:1; min-width:0; font-size:14.5px; color:ink }
 * .home-search-row svg { 14px; color:faint }
 * ```
 *
 * 这里没有直接用 `CCCard`：`.home-top-search-results` 用**专属覆盖阴影**
 * （0 12px 32px .18），而 CCCard 自带 shadow-card；两者叠加会变成双层阴影，
 * 源码是覆盖而非叠加。卡片圆角 20 / 白底仍沿用 `--ik-radius-card` 与 `--ik-card`。
 */
@Composable
private fun HomeSearchResults(
    results: List<HomeSearchResult>,
    onSelect: (HomeSearchResult) -> Unit,
    modifier: Modifier = Modifier,
) {
    val dark = LocalIsDark.current
    val maxHeight = LocalConfiguration.current.screenHeightDp.dp * SEARCH_RESULTS_MAX_DVH
    Column(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(max = maxHeight)
            .shadow(
                elevation = 12.dp,
                shape = RoundedCornerShape(CCRadius.Card),
                ambientColor = CCColor.TopBarResultsShadow,
                spotColor = CCColor.TopBarResultsShadow,
            )
            .clip(RoundedCornerShape(CCRadius.Card))
            .background(if (dark) CCDarkColor.Card else CCColor.Card)
            .verticalScroll(rememberScrollState())
            .padding(vertical = SearchResultsPadY),
    ) {
        results.forEachIndexed { index, item ->
            if (index > 0) {
                // `.home-search-row + .home-search-row { border-top:1px solid hairline }`
                Spacer(
                    Modifier
                        .fillMaxWidth()
                        .height(1.dp)
                        .background(if (dark) CCDarkColor.Hairline else CCColor.Hairline),
                )
            }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    // 源码 `.home-search-row` 无 :active 规则
                    .clickableNoRipple(onClick = { onSelect(item) })
                    .padding(horizontal = SearchRowPadX, vertical = SearchRowPadY),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(SearchRowGap),
            ) {
                // `item.badge || BUILDING_CATEGORY_LABEL[item.category]`（Home.tsx:734）
                SearchCategoryPill(
                    text = item.badge.takeIf { it.isNotBlank() }
                        ?: HomeMapAdapter.badgeOf(item.category),
                )
                Text(
                    text = item.name,
                    color = if (dark) CCDarkColor.Ink else CCColor.Ink,
                    fontSize = CCFontSize.TopBarSearchRow,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.weight(1f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Icon(
                    imageVector = CCIcons.Arrow,
                    contentDescription = null,
                    tint = if (dark) CCDarkColor.Faint else CCColor.Faint,
                    modifier = Modifier.size(SearchRowGlyph),
                )
            }
        }
    }
}

/**
 * `.pill` —— 搜索结果行首分类标签（`app.css:75`）。
 *
 * ```
 * .pill { inline-flex; center; padding:3px 10px; radius:99px;
 *         background:var(--tint)=iris-tint; font-size:11px; color:var(--brand)=iris;
 *         font-weight:650 }
 * ```
 *
 * 不复用 `CCPill`：它的标签形态是 12.5sp/600 + 10dp 水平内边距，
 * 与 `.pill` 的 11sp/650 + 3×10 不同，混用会让字号偏离源码。
 */
@Composable
private fun SearchCategoryPill(text: String) {
    val dark = LocalIsDark.current
    Text(
        text = text,
        color = if (dark) CCDarkColor.Iris else CCColor.Iris,
        fontSize = CCFontSize.Micro,
        fontWeight = FontWeight.Bold,
        maxLines = 1,
        modifier = Modifier
            .clip(RoundedCornerShape(99.dp))
            .background(if (dark) CCDarkColor.IrisTint else CCColor.IrisTint)
            .padding(horizontal = 10.dp, vertical = 3.dp),
    )
}

/* ==========================================================================
 *  4. 左上角动态胶囊 —— Home.tsx:742-819，app.css:3071-3134 / 3505-3532
 * ========================================================================== */

/**
 * `.home-left-stack`（`app.css:3079-3086`）：
 * `flex column; align-items:flex-start; gap:8px; max-width: calc(100% - 52px)`。
 *
 * 子项顺序严格照 `Home.tsx:745-819`：课程 → 考试 → 未读通知 → 学习通待办，
 * 每个都是 `条件 ? <button/> : null`（无内容时整块消失）。
 */
@Composable
private fun HomeLeftStack(
    focus: HomeFocus?,
    exam: HomeExam?,
    unreadCount: Int,
    todoCount: Int?,
    onFocusClass: () -> Unit,
    onOpenExam: (() -> Unit)?,
    onOpenNotices: () -> Unit,
    onOpenDashboard: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(LeftStackGap),
        horizontalAlignment = Alignment.Start,
    ) {
        if (focus != null) {
            HomeFocusPill(focus = focus, onClick = onFocusClass)
        }
        if (exam != null && onOpenExam != null) {
            HomeExamPill(exam = exam, onClick = onOpenExam)
        }
        if (unreadCount > 0) {
            HomeCountPill(
                icon = CCIcons.Bell,
                iconBg = CCColor.FpRoseBg,
                iconTint = CCColor.FpRoseFg,
                label = "未读通知",
                // `noticeUnread > 99 ? '99+' : noticeUnread`（Home.tsx:798）
                badgeText = if (unreadCount > 99) "99+" else unreadCount.toString(),
                badgeBg = CCColor.FpBadgeRose,
                badgeFg = Color.White,
                onClick = onOpenNotices,
            )
        }
        if (todoCount != null && todoCount > 0) {
            HomeCountPill(
                icon = CCIcons.Book,
                iconBg = CCColor.FpIndigoBg,
                iconTint = CCThemeColor.iris,
                label = "学习通待办",
                badgeText = todoCount.toString(),
                badgeBg = CCThemeColor.iris,
                badgeFg = Color.White,
                onClick = onOpenDashboard,
            )
        }
    }
}

/**
 * 「上课中 / 下一节」胶囊 —— `Home.tsx:746-763`，类 `.home-left-pill.is-class` /
 * `.is-live` / `.hlp-copy` / `.fp-icon.fp-indigo`。
 *
 * ```
 * app.css:3087-3113
 * .home-left-pill { pointer:auto; inline-flex; center; gap:7px; min-height:36px;
 *                   max-width:100%; padding:5px 11px 5px 6px; radius:999px;
 *                   background:rgba(255,255,255,.96);
 *                   border:1px solid rgba(15,23,42,.07); color:ink;
 *                   font-size:12.5px; font-weight:650;
 *                   box-shadow:0 5px 18px rgba(24,30,56,.14), 0 1px 3px rgba(24,30,56,.06) }
 * .home-left-pill:active { transform: scale(.96) }
 * .home-left-pill.is-class { radius:18px; padding:6px 12px 6px 7px; text-align:left }
 * .home-left-pill.is-live  { border-color: rgba(85,72,217,.24) }
 * .hlp-copy { grid; gap:1px; min-width:0 }
 * .hlp-copy b { 13px/700; line-height:1.25; ink; nowrap ellipsis }
 * .hlp-copy small { 11px/500; grey; nowrap ellipsis }
 * ```
 *
 * 文本：`<b>{sessions[0].name}</b>`，`<small>` 由
 * `phase==='current' ? '上课中' : start` + `room ? ' · '+room : ''` 拼成（`Home.tsx:756-760`）。
 */
@Composable
private fun HomeFocusPill(focus: HomeFocus, onClick: () -> Unit) {
    val dark = LocalIsDark.current
    val live = focus.phase == HomeFocusPhase.CURRENT
    val ink = if (dark) CCDarkColor.Ink else CCColor.Ink
    val grey = if (dark) CCDarkColor.Grey else CCColor.Grey
    val session = focus.sessions.firstOrNull()

    Row(
        modifier = Modifier
            .heightIn(min = LeftPillMinHeight)
            .shadow(
                elevation = 5.dp,
                shape = RoundedCornerShape(LeftPillClassRadius),
                ambientColor = if (dark) CCDarkColor.TopBarPillShadow else CCColor.TopBarPillShadow,
                spotColor = if (dark) CCDarkColor.TopBarPillShadow else CCColor.TopBarPillShadow,
            )
            .clip(RoundedCornerShape(LeftPillClassRadius))
            .background(if (dark) CCDarkColor.TopBarPillBg else CCColor.TopBarPillBg)
            .ccGlassTouchFeedback(shape = RoundedCornerShape(LeftPillClassRadius), dark = dark, strength = 0.74f)
            .border(
                width = 1.dp,
                color = when {
                    live -> CCColor.TopBarLiveBorder
                    dark -> CCDarkColor.TopBarPillBorder
                    else -> CCColor.TopBarPillBorder
                },
                shape = RoundedCornerShape(LeftPillClassRadius),
            )
            .clickablePressable(targetScale = LEFT_PILL_PRESS_SCALE, onClick = onClick)
            .padding(
                start = LeftPillClassPadStart,
                end = LeftPillClassPadEnd,
                top = LeftPillClassPadY,
                bottom = LeftPillClassPadY,
            ),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(LeftPillGap),
    ) {
        FpIcon(
            icon = CCIcons.Pin,
            bg = CCColor.FpIndigoBg,
            tint = if (dark) CCDarkColor.Iris else CCColor.Iris,
        )
        Column(verticalArrangement = Arrangement.spacedBy(1.dp)) {
            Text(
                text = session?.name.orEmpty(),
                color = ink,
                fontSize = 13.sp,
                fontWeight = FontWeight.Bold,
                lineHeight = 16.sp,   // 13 × 1.25
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = buildString {
                    append(if (live) "上课中" else focus.start)
                    session?.room?.takeIf { it.isNotBlank() }?.let { append(" · ").append(it) }
                },
                color = grey,
                fontSize = 11.sp,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

/**
 * 考试倒计时胶囊 —— `Home.tsx:765-782`，类 `.fp-rose` / `.fp-apricot` /
 * `.fp-badge-rose` / `.fp-badge-apricot` / `.hlp-label`。
 *
 * ```
 * app.css:3514-3517
 * .fp-rose    { bg rgba(236,111,120,.16); color #d64550 }
 * .fp-apricot { bg rgba(240,162,58,.18);  color #c97a16 }
 * app.css:3720-3726
 * .fp-badge-apricot { bg rgba(240,162,58,.2); color #b56b0e }
 * .hlp-label { nowrap ellipsis; max-width:148px }
 * ```
 *
 * ⚠️ `Home.tsx:768` 给元素加了 `is-urgent` 类，但 **app.css 全文没有 `.is-urgent` 规则**
 * （已检索确认），它不产生任何视觉差异。所以本实现不伪造该样式；
 * 紧急与否只影响内层图标/徽标配色（`Home.tsx:774`/`778` 的三元表达式）。
 */
@Composable
private fun HomeExamPill(exam: HomeExam, onClick: () -> Unit) {
    val dark = LocalIsDark.current
    val days = exam.daysLeft
    val urgent = days != null && days <= 14
    Row(
        modifier = Modifier
            .heightIn(min = LeftPillMinHeight)
            .shadow(
                elevation = 5.dp,
                shape = RoundedCornerShape(CCRadius.Full),
                ambientColor = if (dark) CCDarkColor.TopBarPillShadow else CCColor.TopBarPillShadow,
                spotColor = if (dark) CCDarkColor.TopBarPillShadow else CCColor.TopBarPillShadow,
            )
            .clip(RoundedCornerShape(CCRadius.Full))
            .background(if (dark) CCDarkColor.TopBarPillBg else CCColor.TopBarPillBg)
            .ccGlassTouchFeedback(shape = RoundedCornerShape(CCRadius.Full), dark = dark, strength = 0.74f)
            .border(
                width = 1.dp,
                color = if (dark) CCDarkColor.TopBarPillBorder else CCColor.TopBarPillBorder,
                shape = RoundedCornerShape(CCRadius.Full),
            )
            .clickablePressable(targetScale = LEFT_PILL_PRESS_SCALE, onClick = onClick)
            .padding(
                start = LeftPillPadStart,
                end = LeftPillPadEnd,
                top = LeftPillPadY,
                bottom = LeftPillPadY,
            ),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(LeftPillGap),
    ) {
        FpIcon(
            icon = CCIcons.Cap,
            bg = if (urgent) CCColor.FpRoseBg else CCColor.FpApricotBg,
            tint = if (urgent) CCColor.FpRoseFg else CCColor.FpApricotFg,
        )
        Text(
            text = exam.name,
            color = if (dark) CCDarkColor.Ink else CCColor.Ink,
            fontSize = 12.5.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.widthIn(max = HlpLabelMaxWidth),
        )
        FpBadge(
            // `days == null ? '待定' : days <= 0 ? '今天' : `${days}天``（Home.tsx:779）
            text = when {
                days == null -> "待定"
                days <= 0 -> "今天"
                else -> "${days}天"
            },
            bg = if (urgent) CCColor.FpBadgeRose else CCColor.FpBadgeApricotBg,
            fg = if (urgent) Color.White else CCColor.FpBadgeApricotFg,
        )
    }
}

/**
 * 计数胶囊（未读通知 / 学习通待办）—— `Home.tsx:784-818`。
 *
 * 与考试胶囊同一套 `.home-left-pill` 骨架，中间换成 `.hlp-label` 文案。
 */
@Composable
private fun HomeCountPill(
    icon: ImageVector,
    iconBg: Color,
    iconTint: Color,
    label: String,
    badgeText: String,
    badgeBg: Color,
    badgeFg: Color,
    onClick: () -> Unit,
) {
    val dark = LocalIsDark.current
    Row(
        modifier = Modifier
            .heightIn(min = LeftPillMinHeight)
            .shadow(
                elevation = 5.dp,
                shape = RoundedCornerShape(CCRadius.Full),
                ambientColor = if (dark) CCDarkColor.TopBarPillShadow else CCColor.TopBarPillShadow,
                spotColor = if (dark) CCDarkColor.TopBarPillShadow else CCColor.TopBarPillShadow,
            )
            .clip(RoundedCornerShape(CCRadius.Full))
            .background(if (dark) CCDarkColor.TopBarPillBg else CCColor.TopBarPillBg)
            .ccGlassTouchFeedback(shape = RoundedCornerShape(CCRadius.Full), dark = dark, strength = 0.74f)
            .border(
                width = 1.dp,
                color = if (dark) CCDarkColor.TopBarPillBorder else CCColor.TopBarPillBorder,
                shape = RoundedCornerShape(CCRadius.Full),
            )
            .clickablePressable(targetScale = LEFT_PILL_PRESS_SCALE, onClick = onClick)
            .padding(
                start = LeftPillPadStart,
                end = LeftPillPadEnd,
                top = LeftPillPadY,
                bottom = LeftPillPadY,
            ),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(LeftPillGap),
    ) {
        FpIcon(icon = icon, bg = iconBg, tint = iconTint)
        Text(
            text = label,
            color = if (dark) CCDarkColor.Ink else CCColor.Ink,
            fontSize = 12.5.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
        )
        FpBadge(text = badgeText, bg = badgeBg, fg = badgeFg)
    }
}

/** `.fp-icon` —— 24dp 圆底 + 13dp 图标（`app.css:3505-3513`）。 */
@Composable
private fun FpIcon(icon: ImageVector, bg: Color, tint: Color) {
    Box(
        modifier = Modifier
            .size(FpIconSize)
            .clip(CircleShape)
            .background(bg),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = tint,
            modifier = Modifier.size(FpIconGlyph),
        )
    }
}

/** `.fp-badge` —— 19dp 高、11sp/700、等宽数字（`app.css:3519-3529`）。 */
@Composable
private fun FpBadge(text: String, bg: Color, fg: Color) {
    Box(
        modifier = Modifier
            .defaultMinSize(minWidth = FpBadgeHeight)
            .height(FpBadgeHeight)
            .clip(RoundedCornerShape(CCRadius.Full))
            .background(bg)
            .padding(horizontal = FpBadgePadX),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = text,
            color = fg,
            fontSize = CCFontSize.Micro,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            style = TextStyle(fontFeatureSettings = "tnum"),
        )
    }
}

/* ==========================================================================
 *  5. 右上角地图工具列 —— Home.tsx:821-847，app.css:59-68 / 3141-3152 / 3754
 * ========================================================================== */

/**
 * `.home-map-actions`（`app.css:3141-3147`）：`flex column; gap:8px; flex-shrink:0`。
 *
 * 三个按钮逐一对应：
 * 1. `Home.tsx:822-830` 刷新：`.iconbtn.refresh` + 刷新中 `.spin` + `disabled`
 * 2. `Home.tsx:831-838` 视角：`.iconbtn.home-view-btn`，内容是 `MAP_VIEW_CAMERA[viewMode].label`
 * 3. `Home.tsx:839-846` 定位：`.iconbtn` + 定位中 `.is-locating`
 *
 * 三个回调均为可选：地图引擎的实现方式（重置 viewMode、地理定位、触发采集）
 * 全部交给调用方，按钮本身不引入任何地图依赖。
 */
@Composable
private fun HomeMapActions(
    refreshing: Boolean,
    viewModeLabel: String?,
    locating: Boolean,
    onRefresh: (() -> Unit)?,
    onCycleViewMode: (() -> Unit)?,
    onLocate: (() -> Unit)?,
    animateContent: Boolean,
    modifier: Modifier = Modifier,
    campusLabel: String? = null,
    onCycleCampus: (() -> Unit)? = null,
    /** 未读通知数（`Home.tsx:977-989` 新增的右上铃铛按钮红点，>99 显示 99+） */
    noticeUnread: Int = 0,
    onOpenNotices: (() -> Unit)? = null,
) {
    val dark = LocalIsDark.current
    val haptics = LocalHaptics.current
    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(MapActionsGap),
        horizontalAlignment = Alignment.End,
    ) {
        // v0.3.5：`Home.tsx:977-989` 在刷新圆钮前新增通知铃铛（带未读红点）
        if (onOpenNotices != null) {
            Box {
                CCIconButton(
                    icon = CCIcons.Bell,
                    contentDescription = if (noticeUnread > 0) "校园通知，$noticeUnread 条未读" else "校园通知",
                    onClick = onOpenNotices,
                    glassFeedback = true,
                )
                if (noticeUnread > 0) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .offset(x = 4.dp, y = (-3).dp)
                            .defaultMinSize(minWidth = 17.dp, minHeight = 17.dp)
                            .shadow(
                                elevation = 3.dp,
                                shape = RoundedCornerShape(CCRadius.Full),
                                ambientColor = CCColor.NoticesDotShadow,
                                spotColor = CCColor.NoticesDotShadow,
                            )
                            .clip(RoundedCornerShape(CCRadius.Full))
                            .background(CCColor.NoticesDot)
                            .padding(horizontal = 4.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = if (noticeUnread > 99) "99+" else noticeUnread.toString(),
                            color = Color.White,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            lineHeight = 17.sp,
                        )
                    }
                }
            }
        }
        if (onRefresh != null) {
            val angle = rememberSpinAngle(active = refreshing && animateContent)
            CCIconButton(
                icon = CCIcons.Refresh,
                // `aria-label={refreshing ? '正在刷新' : '刷新校园数据'}`（Home.tsx:825）
                contentDescription = if (refreshing) "正在刷新" else "刷新校园数据",
                onClick = onRefresh,
                enabled = !refreshing,
                glassFeedback = true,
                // `.spin svg { animation: rotate .8s linear infinite }`
                iconModifier = if (refreshing) Modifier.rotate(angle) else Modifier,
            )
        }
        // 校区切换圆钮（`Home.tsx:906-912`）：内容就是校区短名
        if (campusLabel != null && onCycleCampus != null) {
            Box(
                modifier = Modifier
                    .size(IconBtnSize)
                    .then(
                        if (dark) Modifier
                        else Modifier.shadow(
                            elevation = CCShadow.ControlElevation,
                            shape = CircleShape,
                            ambientColor = CCShadow.VioletGrey.copy(alpha = CCShadow.ControlAlpha),
                            spotColor = CCShadow.VioletGrey.copy(alpha = CCShadow.ControlAlpha),
                        )
                    )
                    .clip(CircleShape)
                    .background(if (dark) CCDarkColor.Card else CCColor.Card)
                    .ccGlassTouchFeedback(shape = CircleShape, dark = dark, strength = 0.75f)
                    .semantics {
                        val next = if (campusLabel == "开元") "西苑" else "开元"
                        contentDescription = "当前" + campusLabel + "校区，点击切换至" + next + "校区"
                    }
                    .clickablePressable(targetScale = CCMotion.CONTROL_PRESS_SCALE) {
                        haptics.light()
                        onCycleCampus()
                    },
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = campusLabel,
                    color = if (dark) CCDarkColor.Ink else CCColor.Ink,
                    fontSize = CCFontSize.Micro,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                )
            }
        }
        if (viewModeLabel != null && onCycleViewMode != null) {
            HomeViewModeButton(label = viewModeLabel, onClick = onCycleViewMode)
        }
        if (onLocate != null) {
            val pulseAlpha by rememberPulseAlpha(active = locating && animateContent)
            CCIconButton(
                icon = CCIcons.Pin,
                // `aria-label={locating ? '正在定位' : '定位我的当前位置'}`（Home.tsx:842）
                contentDescription = if (locating) "正在定位" else "定位我的当前位置",
                onClick = onLocate,
                glassFeedback = true,
                // `.iconbtn.is-locating svg { color:#2563eb }`
                tintOverride = if (locating) CCColor.LocateTint else null,
                iconModifier = if (locating) Modifier.alpha(pulseAlpha) else Modifier,
            )
        }
    }
}

/**
 * 视角切换按钮 —— `.iconbtn.home-view-btn`（`app.css:59-66` + `3148-3152`）。
 *
 * 它是「38dp 圆钮里放文字」而不是图标，所以不能直接用 `CCIconButton`：
 * ```
 * .iconbtn { 38×38; circle; background:var(--ik-card); color:ink; shadow:control }
 * .iconbtn:active { background:var(--ik-chip); transform:scale(.93) }
 * .home-view-btn { font-size:11px; font-weight:700; letter-spacing:-.3px }
 * ```
 */
@Composable
private fun HomeViewModeButton(label: String, onClick: () -> Unit) {
    val dark = LocalIsDark.current
    val haptics = LocalHaptics.current
    Box(
        modifier = Modifier
            .size(IconBtnSize)
            .semantics { contentDescription = "切换 2.5D / 3D / 2D 视角" }
            .then(
                if (dark) Modifier
                else Modifier.shadow(
                    elevation = CCShadow.ControlElevation,
                    shape = CircleShape,
                    ambientColor = CCShadow.VioletGrey.copy(alpha = CCShadow.ControlAlpha),
                    spotColor = CCShadow.VioletGrey.copy(alpha = CCShadow.ControlAlpha),
                )
            )
            .clip(CircleShape)
            .background(if (dark) CCDarkColor.Card else CCColor.Card)
            .ccGlassTouchFeedback(shape = CircleShape, dark = dark, strength = 0.75f)
            // `.iconbtn:active { scale(.93) }`
            .clickablePressable(targetScale = CCMotion.CONTROL_PRESS_SCALE) {
                haptics.light()
                onClick()
            },
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = label,
            color = if (dark) CCDarkColor.Ink else CCColor.Ink,
            fontSize = CCFontSize.Micro,
            fontWeight = FontWeight.Bold,
            letterSpacing = (-0.3).sp,
            maxLines = 1,
        )
    }
}

/** `.spin svg { animation: rotate .8s linear infinite }`（app.css:68 + 1215）。 */
@Composable
private fun rememberSpinAngle(active: Boolean): Float {
    if (!active) return 0f
    val transition = rememberInfiniteTransition(label = "spin")
    val angle by transition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 800, easing = LinearEasing),
        ),
        label = "spin-angle",
    )
    return angle
}

/** `.is-locating svg { animation: pulse .9s }`，`@keyframes pulse { 50% { opacity:.35 } }`。 */
@Composable
private fun rememberPulseAlpha(active: Boolean): State<Float> {
    if (!active) return remember { mutableFloatStateOf(1f) }
    val transition = rememberInfiniteTransition(label = "locate-pulse")
    return transition.animateFloat(
        initialValue = 1f,
        targetValue = 0.35f,
        animationSpec = infiniteRepeatable(
            // 0.9s 完整往返 = 单向 450ms
            animation = tween(durationMillis = 450, easing = EaseInOutSine),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "locate-alpha",
    )
}

/* ==========================================================================
 *  入口 —— Home.tsx:660-851
 * ========================================================================== */

/**
 * 首页顶部悬浮栏，逐行对应 `pages/Home.tsx:660-851`。
 *
 * ## 结构（与源码一一对应）
 * ```
 * Column(gap 8, align End)                          // app.css:3007-3020 .home-map-topbar
 *  ├ Box(h 40)                                      // 3025-3034 .home-topbar-row
 *  │   ├ HomeDatePill        align Start            // 666-674
 *  │   └ HomeMorphSearch     align TopEnd           // 676-716
 *  ├ HomeSearchResults     (searchOpen && 非空)      // 719-740
 *  └ BoxWithConstraints    (!searchOpen)            // 3071-3078 .home-topbar-body
 *      Row(spaceBetween, gap 10)
 *       ├ HomeLeftStack                             // 745-819
 *       └ HomeMapActions                            // 821-847
 * ```
 *
 * ## 与任务给定签名的关系
 * 给定参数全部保留、顺序不变、语义不变；以下参数以**默认值**追加 ——
 * 它们对应的 UI 存在于 `Home.tsx` 顶栏，但给定签名没列：
 * - `exam` / `onOpenExam`：考试胶囊（766-782）
 * - `refreshing` / `onRefresh`：刷新圆钮（822-830）
 * - `viewModeLabel` / `onCycleViewMode`：视角圆钮（831-838）
 * - `locating` / `onLocate`：定位圆钮（839-846）
 * - `pushed`：`.home-map-topbar.is-pushed`（3021-3024，抽屉上滑时整体上移淡出）
 * - `animate`：`prefers-reduced-motion`（1223）
 *
 * 只传必选参数即可编译，且渲染结果与源码一致（可选项默认不显示，
 * 因为在源码里它们也依赖 `props.exam` / `props.refreshing` 等条件）。
 *
 * ## 调用方职责（源码里由 Home.tsx 内联函数完成）
 * - `onResetCamera`：清选中、清 focusHint、恢复筛选、收起 POI、resetSeq+1（389-396）
 * - `onSelectPlace`：haptic、选中、清查询、关搜索、清 focusHint（726-732）
 * - `onFocusClass`：匹配教室→选中建筑，否则跳课表（368-381）
 * - `onOpenSearch` / `onCloseSearch`：对应 `openSearch`(427) / `closeSearch`(434)
 *
 * @param dayText "周三"
 * @param dateText "11月25日"
 * @param week 第几教学周
 * @param focus 当前/下一节课；null 时整块隐藏
 * @param unreadCount 未读通知数；0 时隐藏
 * @param todoCount 学习通待办数；null = 未接入；0 也隐藏
 * @param mapQuery 搜索框内容
 * @param searchOpen 是否搜索态
 * @param searchResults 搜索结果（源码取前 8 条，见 `Home.tsx:327`）
 */
@Composable
fun HomeTopBar(
    dayText: String,
    dateText: String,
    week: Int,
    focus: HomeFocus?,
    unreadCount: Int,
    todoCount: Int?,
    mapQuery: String,
    searchOpen: Boolean,
    searchResults: List<HomeSearchResult>,
    onResetCamera: () -> Unit,
    onQueryChange: (String) -> Unit,
    onOpenSearch: () -> Unit,
    onCloseSearch: () -> Unit,
    onSelectPlace: (HomeSearchResult) -> Unit,
    onFocusClass: () -> Unit,
    onOpenNotices: () -> Unit,
    onOpenDashboard: () -> Unit,
    modifier: Modifier = Modifier,
    exam: HomeExam? = null,
    onOpenExam: (() -> Unit)? = null,
    refreshing: Boolean = false,
    onRefresh: (() -> Unit)? = null,
    viewModeLabel: String? = null,
    onCycleViewMode: (() -> Unit)? = null,
    locating: Boolean = false,
    onLocate: (() -> Unit)? = null,
    /** 当前校区短名（「开元」/「西苑」）；非 null 且给了回调时渲染切换圆钮 */
    campusLabel: String? = null,
    onCycleCampus: (() -> Unit)? = null,
    pushed: Boolean = false,
    animate: Boolean = true,
) {
    val pushProgress by animateFloatAsState(
        targetValue = if (pushed) 0f else 1f,
        animationSpec = tween(
            durationMillis = if (animate) CCMotion.TOPBAR_FADE_MS else 0,
        ),
        label = "topbar-pushed",
    )

    Column(
        modifier = modifier
            // `top: calc(var(--safe-top) + 10px)`；`left/right: 14px`
            .windowInsetsPadding(WindowInsets.statusBars)
            .padding(top = TopBarInsetTop, start = TopBarSide, end = TopBarSide)
            // `.is-pushed { transform: translate3d(0,-56px,0); opacity:0 }`
            .graphicsLayer {
                alpha = pushProgress
                translationY = -TopBarPushOffset.toPx() * (1f - pushProgress)
            },
        verticalArrangement = Arrangement.spacedBy(TopBarGap),
        horizontalAlignment = Alignment.End,
    ) {
        // ── .home-topbar-row ────────────────────────────────────────────────
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(TopBarRowHeight),
        ) {
            HomeDatePill(
                dayText = dayText,
                dateText = dateText,
                week = week,
                // `${searchOpen ? ' is-hidden' : ''}`（Home.tsx:668）
                hidden = searchOpen,
                onClick = onResetCamera,
                modifier = Modifier.align(Alignment.CenterStart),
            )
            HomeMorphSearch(
                query = mapQuery,
                open = searchOpen,
                onQueryChange = onQueryChange,
                onOpen = onOpenSearch,
                onClose = onCloseSearch,
                animateContent = animate,
                // `.home-morph-search { absolute; right:0; top:1px }`
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(top = MorphTop),
            )
        }

        // ── `searchOpen && searchResults.length > 0`（Home.tsx:719）──────────
        if (searchOpen && searchResults.isNotEmpty()) {
            HomeSearchResults(results = searchResults, onSelect = onSelectPlace)
        }

        // ── `!searchOpen`（Home.tsx:742）─────────────────────────────────────
        if (!searchOpen) {
            BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
                // 先取到局部变量：Compose 的隐式接收者（BoxWithConstraintsScope）
                // 在嵌套 Modifier lambda 里不可见，直接写 maxWidth 会报
                // "'val maxWidth: Dp' cannot be called in this context"
                val availableWidth = maxWidth
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.Top,
                    horizontalArrangement = Arrangement.spacedBy(TopBarBodyGap),
                ) {
                    HomeLeftStack(
                        focus = focus,
                        exam = exam,
                        unreadCount = unreadCount,
                        todoCount = todoCount,
                        onFocusClass = onFocusClass,
                        onOpenExam = onOpenExam,
                        onOpenNotices = onOpenNotices,
                        onOpenDashboard = onOpenDashboard,
                        // `.home-left-stack { max-width: calc(100% - 52px) }`
                        modifier = Modifier.widthIn(max = availableWidth - LeftStackReserve),
                    )
                    Spacer(Modifier.weight(1f))
                    HomeMapActions(
                        refreshing = refreshing,
                        viewModeLabel = viewModeLabel,
                        locating = locating,
                        onRefresh = onRefresh,
                        onCycleViewMode = onCycleViewMode,
                        onLocate = onLocate,
                        animateContent = animate,
                        campusLabel = campusLabel,
                        onCycleCampus = onCycleCampus,
                        noticeUnread = unreadCount,
                        onOpenNotices = onOpenNotices,
                    )
                }
            }
        }
    }
}

/** 浮点插值（避免为一次缩放多引一个 easing 依赖）。 */
private fun lerpFloat(start: Float, stop: Float, fraction: Float): Float =
    start + (stop - start) * fraction
