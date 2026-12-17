package cn.edu.haust.campusassistant.core.design.component

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import cn.edu.haust.campusassistant.core.design.icon.CCIcons
import cn.edu.haust.campusassistant.core.design.theme.GlassLens
import cn.edu.haust.campusassistant.core.design.theme.GlassMode
import cn.edu.haust.campusassistant.core.design.theme.GlassVisuals
import cn.edu.haust.campusassistant.core.design.theme.LocalGlassMode
import cn.edu.haust.campusassistant.core.design.theme.LocalHaptics
import cn.edu.haust.campusassistant.core.design.theme.LocalIsDark
import cn.edu.haust.campusassistant.core.design.theme.LocalReducedMotion
import cn.edu.haust.campusassistant.core.design.token.CCColor
import cn.edu.haust.campusassistant.core.design.token.CCDarkColor
import cn.edu.haust.campusassistant.core.design.token.CCFontSize
import cn.edu.haust.campusassistant.core.design.token.CCGlass
import cn.edu.haust.campusassistant.core.design.token.CCMotion
import cn.edu.haust.campusassistant.core.design.token.CCRadius
import cn.edu.haust.campusassistant.core.design.token.CCShadow
import cn.edu.haust.campusassistant.core.design.token.CCSpace
import cn.edu.haust.campusassistant.core.design.token.CCTouch
import kotlinx.coroutines.delay

/* ==========================================================================
 *  基础组件库 —— 逐条翻译 kexiaomiao 的 `components/ui.tsx` + `app.css`
 *  每个组件的注释里都写明「对应哪个 CSS 选择器 + 哪几行」，
 *  这样下次有人要改数值时，能直接回去对照，而不是凭印象改。
 * ========================================================================== */

// ══════════════════════════════════════════════════════════════════════════
//  1. 卡片
// ══════════════════════════════════════════════════════════════════════════

/**
 * 普通卡片 —— 对应 `app.css:71`
 * ```css
 * .card { background: var(--ik-card); border: 0;
 *         border-radius: var(--ik-radius-card); box-shadow: var(--ik-shadow-card); }
 * ```
 * 20dp 圆角、纯白、**无边框**、紫灰柔光投影。
 * 深色下 `--ik-shadow-card: none`，卡片靠 #1c1b22 与画布的明度差拉开。
 *
 * 内边距按用途不同（DESIGN.md §4 Base Card）：
 *   · 标题引导：左右 14、上 13、下 10–12
 *   · 图片引导：四周 8
 * 所以这里**不内置 padding**，由调用方给（[CCCardPadding] 提供三档预设）。
 */
@Composable
fun CCCard(
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
    contentPadding: Dp? = null,
    cornerRadius: Dp = CCRadius.Card,
    content: @Composable () -> Unit,
) {
    val dark = LocalIsDark.current
    val shape = RoundedCornerShape(cornerRadius)
    val base = if (dark) {
        modifier
    } else {
        modifier.shadow(
            elevation = CCShadow.CardElevation,
            shape = shape,
            ambientColor = CCShadow.VioletGrey.copy(alpha = CCShadow.CardAlpha),
            spotColor = CCShadow.VioletGrey.copy(alpha = CCShadow.CardAlpha),
        )
    }
    Box(
        modifier = base
            .clip(shape)
            .background(if (dark) CCDarkColor.Card else CCColor.Card)
            .then(if (onClick != null) Modifier.clickablePressable(onClick = onClick) else Modifier)
            .then(if (contentPadding != null) Modifier.padding(contentPadding) else Modifier),
    ) {
        content()
    }
}

/** 卡片内边距预设（DESIGN.md §4 Base Card） */
object CCCardPadding {
    /** 标题引导卡：左右 14、上 13、下 12 */
    val TitleLed = androidx.compose.foundation.layout.PaddingValues(
        start = 14.dp, end = 14.dp, top = 13.dp, bottom = 12.dp,
    )
    /** 图片引导卡：四周 8 */
    val PictureLed = androidx.compose.foundation.layout.PaddingValues(8.dp)
    /** tile 卡：左右 15、上下 14（app.css `.tile { padding: 14px 15px }`） */
    val Tile = androidx.compose.foundation.layout.PaddingValues(
        start = 15.dp, end = 15.dp, top = 14.dp, bottom = 14.dp,
    )
    /** 列表卡：自身无 padding，行各自 14 侧边距 */
    val ListCard = androidx.compose.foundation.layout.PaddingValues(0.dp)
}

/**
 * 白色圆形控件按钮 —— 对应 `app.css:59-66` 的 `.iconbtn`。
 *
 * ```css
 * .iconbtn { width: 38px; height: 38px; border-radius: 50%;
 *            background: var(--ik-card); color: var(--ik-ink);
 *            box-shadow: var(--ik-shadow-control); }
 * .iconbtn:active { background: var(--ik-chip); transform: scale(.93); }
 * ```
 *
 * 触摸目标：视觉 38dp，命中区扩到 44dp（DESIGN.md §8「38pt drawn / 44pt hit」）。
 *
 * @param iris 对应 `.iconbtn.ai-trigger`（`app.css:2524`）：全屏唯一的饱和鸢尾紫圆钮，
 *             渐变 `#6a61e2 → #5548d9` + 白 22% 内描边 + iris 投影。
 */
@Composable
fun CCIconButton(
    icon: ImageVector,
    contentDescription: String?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    iris: Boolean = false,
    enabled: Boolean = true,
    showDot: Boolean = false,
    tintOverride: Color? = null,
    iconModifier: Modifier = Modifier,
    /** 是否叠加液态玻璃圆边反光与触点反馈（仅 refraction 档生效，lite 自动跳过）。 */
    glassFeedback: Boolean = false,
) {
    val dark = LocalIsDark.current
    val reduced = LocalReducedMotion.current
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val tint = when {
        tintOverride != null -> tintOverride
        iris -> Color.White
        dark -> CCDarkColor.Ink
        else -> CCColor.Ink
    }
    val surfaceBg by animateColorAsState(
        targetValue = when {
            pressed && !dark -> CCColor.Chip
            pressed && dark -> CCDarkColor.Chip
            dark -> CCDarkColor.Card
            else -> CCColor.Card
        },
        animationSpec = tween(CCMotion.duration(CCMotion.FAST_MS, reduced)),
        label = "iconbtn-bg",
    )
    val pillShape = RoundedCornerShape(CCRadius.Full)
    val shadowModifier = when {
        iris -> Modifier.shadow(
            elevation = CCShadow.IrisElevation,
            shape = pillShape,
            ambientColor = GlassVisuals.irisShadowColor(dark),
            spotColor = GlassVisuals.irisShadowColor(dark),
        )
        !dark -> Modifier.shadow(
            elevation = CCShadow.ControlElevation,
            shape = pillShape,
            ambientColor = CCShadow.VioletGrey.copy(alpha = CCShadow.ControlAlpha),
            spotColor = CCShadow.VioletGrey.copy(alpha = CCShadow.ControlAlpha),
        )
        else -> Modifier
    }
    val fillModifier = if (iris) {
        Modifier.background(Brush.verticalGradient(listOf(CCColor.IrisTop, CCColor.Iris)))
    } else {
        Modifier.background(surfaceBg)
    }

    // 外层扩到 44dp 命中热区，内层绘制严格维持 38dp 视觉圆钮（DESIGN.md §8）
    Box(
        modifier = modifier
            .minimumTouchTarget(44.dp)
            .clickableNoRipple(
                enabled = enabled,
                interactionSource = interaction,
                onClick = onClick,
            ),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            modifier = Modifier
                .size(CCSpace.Control)
                .pressScale(
                    interaction = interaction,
                    animate = enabled,
                    targetScale = CCMotion.CONTROL_PRESS_SCALE,
                )
                .then(shadowModifier)
                .clip(pillShape)
                .then(fillModifier)
                .then(
                    if (glassFeedback) {
                        Modifier.ccGlassTouchFeedback(
                            shape = pillShape,
                            dark = dark,
                            strength = if (iris) 0.8f else 0.75f,
                            enabled = enabled,
                        )
                    } else Modifier,
                )
                .then(
                    if (iris) Modifier.border(
                        width = 1.dp,
                        color = CCColor.IrisInnerKeyline,
                        shape = pillShape,
                    ) else Modifier,
                ),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = icon,
                contentDescription = contentDescription,
                tint = if (enabled) tint else (if (dark) CCDarkColor.Faint else CCColor.Faint),
                modifier = iconModifier.size(18.dp),
            )
            if (showDot) {
                Box(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(top = 8.dp, end = 8.dp)
                        .shadow(
                            elevation = 3.dp,
                            shape = pillShape,
                            ambientColor = CCColor.NoticesDotShadow,
                            spotColor = CCColor.NoticesDotShadow,
                        )
                        .size(7.dp)
                        .clip(pillShape)
                        .background(CCColor.HueRose),
                )
            }
        }
    }
}

// ══════════════════════════════════════════════════════════════════════════
//  2. 胶囊
// ══════════════════════════════════════════════════════════════════════════

/**
 * 标签胶囊 —— 对应 `.focus-tag` 与通知页的 `3 条未读` 徽标。
 *
 * 三种形态（DESIGN.md §4 Chips / Segments）：
 *   · `Tag`      —— 卡内的浅色小胶囊（`#ECEAF0` 底、Grey 字）
 *   · `Accent`   —— 带色调的胶囊（`color` 底 14% + `color` 字），用于未读计数
 *   · `Iris`     —— 靛蓝浅底（`--ik-iris-tint`），用于「学院」这类可展开筛选
 */
enum class CCPillTone { Tag, Accent, Iris }

@Composable
fun CCPill(
    text: String,
    modifier: Modifier = Modifier,
    tone: CCPillTone = CCPillTone.Tag,
    accent: Color = CCColor.HueRose,
    leadingDot: Boolean = false,
) {
    val dark = LocalIsDark.current
    val (bg, fg) = when (tone) {
        CCPillTone.Tag -> (if (dark) CCDarkColor.Chip else CCColor.Chip) to
            (if (dark) CCDarkColor.Grey else CCColor.Grey)
        CCPillTone.Accent -> accent.copy(alpha = 0.14f) to accent
        CCPillTone.Iris -> (if (dark) CCDarkColor.IrisTint else CCColor.IrisTint) to
            (if (dark) CCDarkColor.Iris else CCColor.Iris)
    }
    Row(
        modifier = modifier
            .clip(RoundedCornerShape(CCRadius.Full))
            .background(bg)
            .padding(horizontal = 10.dp, vertical = 3.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        if (leadingDot) {
            Box(
                modifier = Modifier
                    .size(5.dp)
                    .clip(RoundedCornerShape(CCRadius.Full))
                    .background(fg),
            )
        }
        Text(text = text, color = fg, fontSize = 12.5.sp, fontWeight = androidx.compose.ui.text.font.FontWeight.SemiBold)
    }
}

/**
 * 区块标题 —— 对应 `app.css:105-118` 的 `.ik-section-row` / `.ik-section-label`。
 *
 * ```css
 * .ik-section-row { display:flex; align-items:center; justify-content:space-between;
 *                   padding: 6px 6px 0; }
 * .ik-section-label { font-size: 15px; font-weight: 600; color: var(--ik-grey); }
 * .ik-section-link { font-size: 13px; font-weight: 500; color: var(--ik-grey); }
 * ```
 * **配色是 Grey 不是 Ink**：区块标题比内容标题更轻，这是 kexiaomiao 的层级逻辑。
 */
@Composable
fun CCSectionRow(
    title: String,
    modifier: Modifier = Modifier,
    link: String? = null,
    onLink: (() -> Unit)? = null,
) {
    val dark = LocalIsDark.current
    val grey = if (dark) CCDarkColor.Grey else CCColor.Grey
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(start = 6.dp, end = 6.dp, top = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(text = title, color = grey, fontSize = 15.sp, fontWeight = androidx.compose.ui.text.font.FontWeight.SemiBold)
        if (link != null && onLink != null) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(2.dp),
                modifier = Modifier.clickablePressable(onClick = onLink).padding(2.dp),
            ) {
                Text(text = link, color = grey, fontSize = 13.sp, fontWeight = androidx.compose.ui.text.font.FontWeight.Medium)
                Icon(
                    imageVector = CCIcons.Arrow,
                    contentDescription = null,
                    tint = if (dark) CCDarkColor.Faint else CCColor.Faint,
                    modifier = Modifier.size(14.dp),
                )
            }
        }
    }
}

/**
 * 分段控件 —— 对应参考端 `LiquidSegmented.tsx`，按 `LocalGlassMode` 走两条分支：
 *
 * - **REFRACTION（折射档）**：半透明白玻璃轨道 + 白→浅靛渐变选中胶囊 +
 *   模糊光晕（`Modifier.blur`，低版本自动忽略）+ 顶部内高光，指示器 340ms 滑动；
 * - **LITE（轻量档）**：`.lg-lite-seg` 原样 —— `rgba(15,23,42,.06)` 薄轨、
 *   实心白胶囊 + 2dp 投影，指示器 160ms 滑动。
 *
 * ```css
 * .lg-lite-seg { display:inline-flex; align-items:center; gap:4px; width:100%;
 *                padding:4px; border-radius:999px;
 *                background: rgba(15,23,42,.06); border:1px solid var(--line); }
 * .lg-lite-seg button { flex:1; border-radius:999px; background:transparent;
 *                       color: var(--muted); font-weight:620; }
 * .lg-lite-seg-sm button { height:28px; font-size:.78rem }   /* 12.5sp */
 * .lg-lite-seg-md button { height:34px; font-size:.84rem }   /* 13.4sp */
 * .lg-lite-seg-lg button { height:40px; font-size:.9rem  }   /* 14.4sp */
 * .lg-lite-seg button.is-active { background: var(--surface); color: var(--text);
 *                                 box-shadow: 0 2px 8px rgba(15,23,42,.08); }
 * ```
 */
enum class CCSegmentSize { Sm, Md, Lg }

@Composable
fun <T> CCSegmented(
    options: List<Pair<T, String>>,
    selected: T,
    onSelect: (T) -> Unit,
    modifier: Modifier = Modifier,
    size: CCSegmentSize = CCSegmentSize.Md,
    stationaryHighlight: Color? = null,
) {
    val dark = LocalIsDark.current
    val glassMode = LocalGlassMode.current
    val reduced = LocalReducedMotion.current
    val haptics = LocalHaptics.current
    val density = LocalDensity.current
    val refraction = glassMode == GlassMode.REFRACTION
    val trackBg = GlassVisuals.segmentedTrack(glassMode, dark)
    val borderColor = GlassVisuals.segmentedBorder(glassMode, dark)
    val activeBg = if (dark) CCDarkColor.Card else CCColor.Card
    val activeFg = if (dark) CCDarkColor.Ink else CCColor.Ink
    val inactiveFg = if (dark) CCDarkColor.Grey else CCColor.Grey
    val buttonHeight = when (size) {
        CCSegmentSize.Sm -> 28.dp
        CCSegmentSize.Md -> 34.dp
        CCSegmentSize.Lg -> 40.dp
    }
    val fontSize = when (size) {
        CCSegmentSize.Sm -> CCFontSize.SegSm
        CCSegmentSize.Md -> CCFontSize.SegMd
        CCSegmentSize.Lg -> CCFontSize.SegLg
    }
    val trackShape = RoundedCornerShape(CCRadius.Full)
    val index = options.indexOfFirst { it.first == selected }.coerceAtLeast(0)
    val itemGap = 4.dp
    val latestOptions by rememberUpdatedState(options)
    val latestSelected by rememberUpdatedState(selected)
    val latestOnSelect by rememberUpdatedState(onSelect)

    BoxWithConstraints(
        modifier = modifier
            .background(trackBg, trackShape)
            .border(1.dp, borderColor, trackShape)
            .padding(4.dp),
    ) {
        val count = options.size.coerceAtLeast(1)
        val innerWidth = maxWidth
        val slotWidth = if (count == 1) innerWidth else (innerWidth - itemGap * (count - 1)) / count
        val slotWidthPx = with(density) { slotWidth.toPx() }
        val stepPx = with(density) { (slotWidth + itemGap).toPx() }
        val maxOffsetPx = (stepPx * (count - 1)).coerceAtLeast(0f)

        var dragging by remember { mutableStateOf(false) }
        var dragX by remember { mutableFloatStateOf(0f) }
        var dragHoverIndex by remember { mutableIntStateOf(index) }
        var indicatorInitialized by remember { mutableStateOf(false) }
        var traveling by remember { mutableStateOf(false) }
        val pressedSources = remember(count) { List(count) { MutableInteractionSource() } }
        val pressedFlags = pressedSources.map { it.collectIsPressedAsState() }
        val activePressedIndex = pressedFlags.indexOfFirst { it.value }.takeIf { it >= 0 }
        var holdLensIndex by remember { mutableStateOf<Int?>(null) }

        LaunchedEffect(activePressedIndex) {
            if (activePressedIndex == null) {
                holdLensIndex = null
                return@LaunchedEffect
            }
            if (refraction && !reduced && activePressedIndex != index) {
                delay(GlassLens.HOLD_MS)
                // 长按另一项：透镜在按点张开（对应 glass-lens.tsx HOLD=100ms）。
                if (activePressedIndex != index) holdLensIndex = activePressedIndex
            }
        }

        val holdPx = holdLensIndex?.let { stepPx * it } ?: 0f
        val targetPx = if (dragging) dragX else if (holdLensIndex != null) holdPx else stepPx * index
        val indicatorX = remember { Animatable(targetPx) }

        LaunchedEffect(targetPx, dragging, reduced, refraction) {
            if (dragging) {
                indicatorX.snapTo(dragX)
                indicatorInitialized = true
                traveling = false
            } else if (!indicatorInitialized || reduced || !refraction) {
                indicatorX.snapTo(targetPx)
                indicatorInitialized = true
                traveling = false
            } else if (holdLensIndex != null) {
                indicatorX.snapTo(holdPx)
                indicatorInitialized = true
                traveling = false
            } else {
                traveling = GlassLens.isTraveling(
                    distancePx = kotlin.math.abs(indicatorX.value - targetPx),
                    slotWidthPx = slotWidthPx,
                )
                indicatorX.animateTo(
                    targetValue = targetPx,
                    animationSpec = spring(
                        dampingRatio = GlassLens.SLIDE_ZETA,
                        stiffness = GlassLens.SLIDE_OMEGA * GlassLens.SLIDE_OMEGA,
                    ),
                ) {
                    traveling = GlassLens.isTraveling(
                        distancePx = kotlin.math.abs(value - targetPx),
                        slotWidthPx = slotWidthPx,
                    )
                }
                traveling = false
            }
        }

        val lensOpen = refraction && !reduced &&
            (dragging || traveling || activePressedIndex == index || holdLensIndex != null)
        val drawLens = refraction && (stationaryHighlight == null || lensOpen)
        val lensAmount by animateFloatAsState(
            targetValue = if (lensOpen) 1f else 0f,
            animationSpec = if (refraction && !reduced) {
                spring(
                    dampingRatio = GlassLens.PRESS_ZETA,
                    stiffness = GlassLens.PRESS_OMEGA * GlassLens.PRESS_OMEGA,
                )
            } else {
                snap()
            },
            label = "seg-lens-swell",
        )
        val lensScale = GlassLens.swell(if (refraction && !reduced) lensAmount else 0f)
        val swellX = lensScale.first
        val swellY = lensScale.second

        val dragModifier = if (count > 1) {
            Modifier.pointerInput(count, stepPx, maxOffsetPx) {
                detectHorizontalDragGestures(
                    onDragStart = { start ->
                        dragging = true
                        val clamped = (start.x - slotWidthPx * 0.5f).coerceIn(0f, maxOffsetPx)
                        dragX = clamped
                        dragHoverIndex = (clamped / stepPx).let { kotlin.math.round(it).toInt() }
                            .coerceIn(0, count - 1)
                    },
                    onHorizontalDrag = { change, dragAmount ->
                        change.consume()
                        val next = (dragX + dragAmount).coerceIn(0f, maxOffsetPx)
                        dragX = next
                        val hovered = if (stepPx > 0f) {
                            kotlin.math.round(next / stepPx).toInt().coerceIn(0, count - 1)
                        } else {
                            0
                        }
                        if (hovered != dragHoverIndex) {
                            dragHoverIndex = hovered
                            haptics.light()
                        }
                    },
                    onDragEnd = {
                        val finalIdx = dragHoverIndex.coerceIn(0, latestOptions.lastIndex.coerceAtLeast(0))
                        dragging = false
                        val chosen = latestOptions.getOrNull(finalIdx)?.first
                        if (chosen != null && chosen != latestSelected) {
                            latestOnSelect(chosen)
                        }
                    },
                    onDragCancel = {
                        dragging = false
                    },
                )
            }
        } else {
            Modifier
        }

        Box(modifier = Modifier.fillMaxWidth().then(dragModifier)) {
            if (index in options.indices) {
                if (drawLens) {
                    Box(
                        modifier = Modifier
                            .graphicsLayer {
                                translationX = indicatorX.value
                                scaleX = swellX
                                scaleY = swellY
                            }
                            .width(slotWidth)
                            .height(buttonHeight)
                            .blur(if (dark) 10.dp else 8.dp)
                            .clip(trackShape)
                            .background(
                                Brush.verticalGradient(
                                    listOf(
                                        if (dark) CCDarkColor.TabPillTop else CCColor.TabPillTop,
                                        if (dark) CCDarkColor.TabPillBottom else CCColor.TabPillBottom,
                                    ),
                                ),
                            ),
                    )
                }
                Box(
                    modifier = Modifier
                        .graphicsLayer {
                            translationX = indicatorX.value
                            scaleX = swellX
                            scaleY = swellY
                        }
                        .width(slotWidth)
                        .height(buttonHeight)
                        .ccGlassLensLandingLight(
                            traveling = traveling,
                            enabled = refraction && !reduced,
                            canLand = activePressedIndex == null && !dragging && holdLensIndex == null,
                            aspect = slotWidth.value / buttonHeight.value,
                        )
                        .then(
                            if (drawLens) {
                                Modifier
                                    .shadow(
                                        elevation = 3.dp,
                                        shape = trackShape,
                                        ambientColor = if (dark) Color.Transparent else CCColor.SegActiveShadow,
                                        spotColor = if (dark) Color.Transparent else CCColor.SegActiveShadow,
                                    )
                                    .clip(trackShape)
                                    .background(
                                        Brush.verticalGradient(
                                            listOf(
                                                if (dark) CCDarkColor.TabPillTop else CCColor.TabPillTop,
                                                if (dark) CCDarkColor.TabPillBottom else CCColor.TabPillBottom,
                                            ),
                                        ),
                                    )
                                    .then(
                                        if (refraction && !reduced) {
                                            Modifier.ccGlassLighting(
                                                shape = trackShape,
                                                dark = dark,
                                                strength = 0.7f + 0.3f * lensAmount,
                                            )
                                        } else Modifier,
                                    )
                                    .border(
                                        1.dp,
                                        if (dark) CCDarkColor.TabPillBorder else CCColor.TabPillBorder,
                                        trackShape,
                                    )
                            } else {
                                Modifier
                                    .shadow(
                                        elevation = 2.dp,
                                        shape = trackShape,
                                        ambientColor = if (dark) Color.Transparent else CCColor.SegActiveShadow,
                                        spotColor = if (dark) Color.Transparent else CCColor.SegActiveShadow,
                                    )
                                    .clip(trackShape)
                                    .background(stationaryHighlight ?: activeBg)
                            },
                        ),
                )
            }

            // 折射档顶部内高光（refraction 专属，lite 不画；深色降透明以免刺眼）
            if (GlassVisuals.drawsInnerHighlight(glassMode) && drawLens) {
                val segHighlight = if (dark) Color(0x2EFFFFFF) else CCGlass.InnerHighlight
                Box(
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .fillMaxWidth()
                        .padding(horizontal = 18.dp)
                        .height(1.dp)
                        .background(
                            Brush.horizontalGradient(
                                listOf(Color.Transparent, segHighlight, Color.Transparent),
                            ),
                        ),
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(itemGap),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                options.forEachIndexed { idx, (value, label) ->
                    val highlighted = if (dragging) idx == dragHoverIndex else value == selected
                    val textColor by animateColorAsState(
                        targetValue = if (highlighted) activeFg else inactiveFg,
                        animationSpec = tween(CCMotion.duration(200, reduced)),
                        label = "seg-fg-$idx",
                    )
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(buttonHeight)
                            .clip(trackShape)
                            .clickablePressable(
                                interactionSource = pressedSources[idx],
                                onClick = {
                                    if (value != selected) {
                                        haptics.light()
                                        onSelect(value)
                                    }
                                },
                            ),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = label,
                            color = textColor,
                            fontSize = fontSize,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                        )
                    }
                }
            }
        }
    }
}

// ══════════════════════════════════════════════════════════════════════════
//  3. 按钮
// ══════════════════════════════════════════════════════════════════════════

/**
 * 主按钮 —— 对应 `.focus-btn` / `app.css:166` 与 DESIGN.md §4「Labelled Primary Button」。
 *
 * ```css
 * .focus-btn { padding: 10px 20px; border-radius: 999px;
 *              background: linear-gradient(180deg, var(--ik-iris-top), var(--ik-iris));
 *              color: #fff; font-weight: 600; font-size: 14px;
 *              box-shadow: var(--ik-shadow-iris); }
 * ```
 * DESIGN.md §4 补充：「full-width iris capsule 52pt tall, label 17pt 600 white」——
 * 所以全宽变体用 52dp 高；行内变体用 `.focus-btn` 的 10/20 padding 形态。
 */
@Composable
fun CCPrimaryButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    fullWidth: Boolean = true,
    enabled: Boolean = true,
) {
    val dark = LocalIsDark.current
    val interaction = remember { MutableInteractionSource() }
    val shape = RoundedCornerShape(CCRadius.Full)
    val height = if (fullWidth) 52.dp else 44.dp
    val base = if (fullWidth) modifier.fillMaxWidth() else modifier
    Box(
        modifier = base
            .height(height)
            .graphicsLayer { alpha = if (enabled) 1f else 0.45f }
            .pressScale(
                interaction = interaction,
                animate = enabled,
                targetScale = CCMotion.FLOAT_PRESS_SCALE,
            )
            .shadow(
                elevation = CCShadow.IrisElevation,
                shape = shape,
                ambientColor = GlassVisuals.irisShadowColor(dark),
                spotColor = GlassVisuals.irisShadowColor(dark),
            )
            .clip(shape)
            .background(Brush.verticalGradient(listOf(CCColor.IrisTop, CCColor.Iris)))
            .clickableNoRipple(
                enabled = enabled,
                interactionSource = interaction,
                onClick = onClick,
            )
            .padding(horizontal = 20.dp, vertical = 0.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = text,
            color = Color.White,
            fontSize = if (fullWidth) 17.sp else 14.sp,
            fontWeight = androidx.compose.ui.text.font.FontWeight.SemiBold,
        )
    }
}

/**
 * 次要按钮 —— 白胶囊 44dp 高、16dp 600 Ink（DESIGN.md §4
 * 「Secondary labelled button: the same white capsule, 44pt tall, label 16pt 600 Ink」）。
 */
@Composable
fun CCSecondaryButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    fullWidth: Boolean = true,
    leadingIcon: ImageVector? = null,
) {
    val dark = LocalIsDark.current
    val shape = RoundedCornerShape(CCRadius.Full)
    val base = if (fullWidth) modifier.fillMaxWidth() else modifier
    val ink = if (dark) CCDarkColor.Ink else CCColor.Ink
    Box(
        modifier = base
            .height(44.dp)
            .then(
                if (dark) Modifier
                else Modifier.shadow(
                    elevation = CCShadow.ControlElevation,
                    shape = shape,
                    ambientColor = CCShadow.VioletGrey.copy(alpha = CCShadow.ControlAlpha),
                    spotColor = CCShadow.VioletGrey.copy(alpha = CCShadow.ControlAlpha),
                )
            )
            .clip(shape)
            .background(if (dark) CCDarkColor.Card else CCColor.Card)
            .clickablePressable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            if (leadingIcon != null) {
                Icon(
                    imageVector = leadingIcon,
                    contentDescription = null,
                    tint = ink,
                    modifier = Modifier.size(16.dp),
                )
            }
            Text(
                text = text,
                color = ink,
                fontSize = 16.sp,
                fontWeight = androidx.compose.ui.text.font.FontWeight.SemiBold,
            )
        }
    }
}

/** 文字按钮 —— 对应 `.today-btn`：`13px, color: var(--brand), font-weight: 600, padding: 8px 4px`。 */
@Composable
fun CCTextButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Text(
        text = text,
        color = if (LocalIsDark.current) CCDarkColor.Iris else CCColor.Iris,
        fontSize = 13.sp,
        fontWeight = androidx.compose.ui.text.font.FontWeight.SemiBold,
        modifier = modifier
            .clickableNoRipple(onClick = onClick)
            .padding(horizontal = 4.dp, vertical = 8.dp),
    )
}

/**
 * 悬浮动作圆钮 —— 56dp，渐变 `#6a61e2 → #5548d9`，白 plus，iris float 投影。
 * DESIGN.md §4「Floating Action Circle」。
 */
@Composable
fun CCFloatingAction(
    icon: ImageVector,
    contentDescription: String?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val dark = LocalIsDark.current
    val interaction = remember { MutableInteractionSource() }
    Box(
        modifier = modifier
            .size(CCSpace.Float)
            .pressScale(interaction = interaction, targetScale = CCMotion.FLOAT_PRESS_SCALE)
            .shadow(
                elevation = CCShadow.IrisElevation,
                shape = RoundedCornerShape(CCRadius.Full),
                ambientColor = GlassVisuals.irisShadowColor(dark),
                spotColor = GlassVisuals.irisShadowColor(dark),
            )
            .clip(RoundedCornerShape(CCRadius.Full))
            .background(Brush.verticalGradient(listOf(CCColor.IrisTop, CCColor.Iris)))
            .border(1.dp, CCColor.IrisInnerKeyline, RoundedCornerShape(CCRadius.Full))
            .clickableNoRipple(interactionSource = interaction, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = Color.White,
            modifier = Modifier.size(24.dp),
        )
    }
}

// ══════════════════════════════════════════════════════════════════════════
//  4. 排版组件
// ══════════════════════════════════════════════════════════════════════════

/**
 * 页面大标题 —— 1:1 移植参考端 `AppHeader`（`AppGlassKit.tsx:109-150` +
 * `app-glass-kit.css:223-245`），由 `components/ui.tsx` 的 `PageHeader` 接线。
 *
 * ## 结构（DS-08 / DS-11）
 * ```
 * 有返回：【◯ 40dp 玻璃圆钮】  副标题（12.5sp Grey）       【◯刷新】【◯动作】
 *                            标题（19.8sp / 720；根页 26.4sp）
 * 根页面（subAbove）：副标题在标题上方，右侧只有玻璃圆钮
 * ```
 * ## 参数来源
 * ```
 * .ag-header-title          1.24rem ≈ 19.8sp，font-weight 720，letter-spacing -.02em
 * .ag-header.is-root title   1.65rem ≈ 26.4sp
 * .ag-header-sub            0.78rem ≈ 12.5sp，color var(--ag-text-2)
 * .ag-btn-icon              40×40 玻璃圆钮，图标 19px
 * .ag-header                底部 74% 实色 → 透明 的渐隐蒙版
 * ```
 * ⚠️ DESIGN.md 的「31px Screen Title」是旧版桌面页头；参考端已经换成 AppHeader，
 * 按「视觉以参考实现为准」的裁决取 19.8 / 26.4。
 */
@Composable
fun CCPageHeader(
    title: String,
    subtitle: String?,
    modifier: Modifier = Modifier,
    subAbove: Boolean = false,
    onBack: (() -> Unit)? = null,
    onRefresh: (() -> Unit)? = null,
    onAction: (() -> Unit)? = null,
    actionIcon: ImageVector = CCIcons.Info,
    actionLabel: String? = null,
    actionDot: Boolean = false,
    refreshBusy: Boolean = false,
    extra: (@Composable RowScope.() -> Unit)? = null,
) {
    val dark = LocalIsDark.current
    val reduced = LocalReducedMotion.current
    val ink = if (dark) Color(0xFFF3F5F9) else Color(0xFF141720)
    val grey = if (dark) Color(0xFF8E95A5) else Color(0xFF646C7E)
    // 深色下与 `#121118 -> #15141D` 画布柔和衔接，消除硬黑断层
    val surface = if (dark) CCDarkColor.GroundTop else Color(0xFFF4F6FA)
    val titleSize = if (subAbove) GlassVisuals.headerTitleRootSp else GlassVisuals.headerTitleSp

    val spinAngle = if (refreshBusy && !reduced) {
        val transition = rememberInfiniteTransition(label = "header-refresh-spin")
        val angle by transition.animateFloat(
            initialValue = 0f,
            targetValue = 360f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 800, easing = LinearEasing),
            ),
            label = "header-refresh-angle",
        )
        angle
    } else {
        0f
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            // `.ag-header { margin: 0 -16px; padding: 6px 16px 12px; }`
            // 渐变底必须铺满整屏宽（出血），内容再内缩 16dp。
            // 若调用方在带水平 padding 的容器里使用，深色 #000000 会只在内容列宽内
            // 画成一个硬边矩形（DS 第五批截图暴露的缺陷）。
            .background(
                Brush.verticalGradient(
                    colorStops = arrayOf(
                        0f to surface,
                        0.74f to surface,
                        1f to Color.Transparent,
                    ),
                ),
            )
            .padding(horizontal = CCSpace.Side)
            .padding(top = 20.dp, bottom = 12.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (onBack != null) {
                CCGlassIconButton(
                    icon = CCIcons.Left,
                    contentDescription = "返回",
                    onClick = onBack,
                )
            }
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                if (subAbove && subtitle != null) {
                    Text(
                        text = subtitle,
                        color = grey,
                        fontSize = GlassVisuals.headerSubSp.sp,
                        fontWeight = androidx.compose.ui.text.font.FontWeight.Medium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Text(
                    text = title,
                    color = ink,
                    fontSize = titleSize.sp,
                    fontWeight = androidx.compose.ui.text.font.FontWeight(720),
                    // 中文标题不加负字距（DESIGN.md §3）
                    letterSpacing = 0.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (!subAbove && subtitle != null) {
                    Text(
                        text = subtitle,
                        color = grey,
                        fontSize = GlassVisuals.headerSubSp.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                extra?.invoke(this)
                if (onRefresh != null) {
                    CCGlassIconButton(
                        icon = CCIcons.Refresh,
                        contentDescription = if (refreshBusy) "正在刷新" else "刷新数据",
                        onClick = onRefresh,
                        enabled = !refreshBusy,
                        iconModifier = if (refreshBusy && !reduced) {
                            Modifier.graphicsLayer { rotationZ = spinAngle }
                        } else {
                            Modifier
                        },
                    )
                }
                if (onAction != null) {
                    Box {
                        CCGlassIconButton(
                            icon = actionIcon,
                            contentDescription = actionLabel,
                            onClick = onAction,
                        )
                        if (actionDot) {
                            Box(
                                modifier = Modifier
                                    .align(Alignment.TopEnd)
                                    .padding(top = 7.dp, end = 7.dp)
                                    .shadow(
                                        elevation = 3.dp,
                                        shape = RoundedCornerShape(CCRadius.Full),
                                        ambientColor = CCColor.NoticesDotShadow,
                                        spotColor = CCColor.NoticesDotShadow,
                                    )
                                    .size(7.dp)
                                    .clip(RoundedCornerShape(CCRadius.Full))
                                    .background(CCColor.HueRose),
                            )
                        }
                    }
                }
            }
        }
    }
}

/**
 * 列表行 —— 对应 `DESIGN.md §4 List Card`。
 *
 * ```
 * 52pt 高、14pt 侧边距、19pt 填充图标（自己的内容色）居中于 30pt 槽位、
 * 12pt 间距、标签 16.5pt/400 Ink、尾随计数 16pt Grey、
 * 然后 chevron.right 12pt/600 Faint。
 * 行间 1pt #E9E7EC 分隔线，从标签边缘（56pt 处）到卡片右缘。
 * ```
 */
@Composable
fun CCListRow(
    label: String,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    iconTint: Color = CCColor.Ink,
    value: String? = null,
    showChevron: Boolean = true,
    onClick: (() -> Unit)? = null,
) {
    val dark = LocalIsDark.current
    val ink = if (dark) CCDarkColor.Ink else CCColor.Ink
    val grey = if (dark) CCDarkColor.Grey else CCColor.Grey
    val faint = if (dark) CCDarkColor.Faint else CCColor.Faint
    Row(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = CCTouch.ListRow)
            .then(if (onClick != null) Modifier.clickablePressable(onClick = onClick) else Modifier)
            .padding(horizontal = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        if (icon != null) {
            Box(
                modifier = Modifier.width(30.dp),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = iconTint,
                    modifier = Modifier.size(19.dp),
                )
            }
        }
        Text(
            text = label,
            color = ink,
            fontSize = CCFontSize.RowLabel,
            fontWeight = androidx.compose.ui.text.font.FontWeight.Normal,
            modifier = Modifier.weight(1f),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        if (value != null) {
            Text(
                text = value,
                color = grey,
                fontSize = CCFontSize.RowValue,
                maxLines = 1,
            )
        }
        if (showChevron) {
            Icon(
                imageVector = CCIcons.Arrow,
                contentDescription = null,
                tint = faint,
                modifier = Modifier.size(12.dp),
            )
        }
    }
}

/** 行间分隔线：1pt `#E9E7EC`，从标签边缘（56dp）到右缘。 */
@Composable
fun CCHairline(modifier: Modifier = Modifier, startInset: Dp = 56.dp) {
    val dark = LocalIsDark.current
    Box(
        modifier = modifier
            .fillMaxWidth()
            .padding(start = startInset)
            .height(1.dp)
            .background(if (dark) CCDarkColor.Hairline else CCColor.Hairline),
    )
}

/**
 * 状态行 —— 对应 `DESIGN.md §4 Status Line`：
 * 「sparkle 11pt Pale Iris + a 13pt Grey sentence」，位于最后一张卡下方。
 */
@Composable
fun CCStatusLine(
    text: String,
    modifier: Modifier = Modifier,
) {
    val dark = LocalIsDark.current
    Row(
        modifier = modifier.padding(horizontal = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Icon(
            imageVector = CCIcons.Sparkles,
            contentDescription = null,
            tint = if (dark) CCDarkColor.IrisPale else CCColor.IrisPale,
            modifier = Modifier.size(11.dp),
        )
        Text(
            text = text,
            color = if (dark) CCDarkColor.Grey else CCColor.Grey,
            fontSize = 13.sp,
        )
    }
}

/** 空状态 —— 对应 `ui.tsx` 的 `Empty`（`.card.empty`）。 */
@Composable
fun CCEmpty(
    title: String,
    modifier: Modifier = Modifier,
    sub: String? = null,
    icon: ImageVector = CCIcons.Sun,
) {
    val dark = LocalIsDark.current
    CCCard(modifier = modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 28.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = if (dark) CCDarkColor.Faint else CCColor.Faint,
                modifier = Modifier.size(26.dp),
            )
            Spacer(Modifier.height(10.dp))
            Text(
                text = title,
                color = if (dark) CCDarkColor.Ink else CCColor.Ink,
                fontSize = 15.sp,
                fontWeight = androidx.compose.ui.text.font.FontWeight.Medium,
            )
            if (sub != null) {
                Spacer(Modifier.height(4.dp))
                Text(
                    text = sub,
                    color = if (dark) CCDarkColor.Grey else CCColor.Grey,
                    fontSize = 12.sp,
                    lineHeight = 17.sp,
                )
            }
        }
    }
}
