package cn.edu.haust.campusassistant.ui.screen.home

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.EaseInOut
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import cn.edu.haust.campusassistant.core.common.ChargeCore
import cn.edu.haust.campusassistant.core.design.component.CCIconButton
import cn.edu.haust.campusassistant.core.design.component.ccGlassTouchFeedback
import cn.edu.haust.campusassistant.core.design.component.clickablePressable
import cn.edu.haust.campusassistant.core.design.theme.LocalHaptics
import cn.edu.haust.campusassistant.core.design.icon.CCIcons
import cn.edu.haust.campusassistant.core.design.theme.GlassVisuals
import cn.edu.haust.campusassistant.core.design.theme.LocalIsDark
import cn.edu.haust.campusassistant.core.design.token.CCColor
import cn.edu.haust.campusassistant.core.design.token.CCDarkColor
import cn.edu.haust.campusassistant.core.design.token.CCMotion
import cn.edu.haust.campusassistant.core.design.token.CCRadius
import cn.edu.haust.campusassistant.core.design.token.CCShadow
import cn.edu.haust.campusassistant.core.design.token.CCSpace

/**
 * 地图态底部浮层 —— 对应 `Home.tsx:852-1069`，逐段翻译。
 *
 * ## 两种形态
 * 1. **选中了建筑**（`Home.tsx:860-938`）：一张白卡，含分类胶囊、名称、说明、
 *    今日在这栋楼的课、四个动作按钮（高德导航 / 百度导航 / 打开课表 / 查空教室）
 * 2. **未选中**（`Home.tsx:942-1066`）：右侧三枚「原位变形胶囊」——快递 / 澡堂 / 充电桩
 *
 * ## 三枚胶囊的真实行为（`Home.tsx:946-1017` + `app.css:3690-3760`）
 * ```
 * 收起态：min-width:max-content; height:40px; 圆角 999px; 白底;
 *         边框 1px rgba(15,23,42,.08);
 *         投影 0 6px 20px rgba(24,30,56,.15), 0 1.5px 4px rgba(24,30,56,.07)
 *         内容：[图标 20dp 圆底] 标签 [徽标]
 * 展开态：width:100%; height:46px; 投影加深到 0 10px 28px rgba(24,30,56,.20)
 *         内容：[← 返回] [横向滚动的选项 chip...]
 * 其他被挤开：height:0; opacity:0（`.is-away`）
 * 过渡：  width 300ms / height 260ms / opacity 200ms，曲线 var(--ik-spring)
 * ```
 */
@Composable
fun HomeMapDock(
    selectedPlace: HomeMapPlace?,
    focusHint: String,
    todayClassesAtSelected: List<HomeClassChip>,
    poiExpanded: HomePoiFilter?,
    poisByFilter: Map<HomePoiFilter, List<HomePoi>>,
    /**
     * 充电桩胶囊折叠态右侧的大数字 —— **全局空闲口求和**。
     * 对照 `Home.tsx:957` 的 `badge: chargers ? String(chargers.free) : undefined`。
     * null = 还没有数据（不渲染徽标，也不编造 0）。
     */
    chargerBadge: String? = null,
    /** 与地图共享的实时 WGS-84 位置 `(经度, 纬度)`（`Home.tsx:290` 的 `userLocation`） */
    userLocation: Pair<Double, Double>? = null,
    /** 是否正在定位 —— 选中卡「定位测距」pill 显示「定位中…」 */
    locating: Boolean = false,
    /** 点击「定位测距」pill；null 时按钮仍渲染但不可用（与参考端不同：参考端由 App 恒传） */
    onLocateUser: (() -> Unit)? = null,
    onCloseSelected: () -> Unit,
    onExpandPoi: (HomePoiFilter) -> Unit,
    onCollapsePoi: () -> Unit,
    onSelectPoi: (HomePoi) -> Unit,
    /** 展开列表末尾的「全部 ›」（`Home.tsx:1026-1031`）。null 时不渲染该按钮。 */
    onOpenChargerList: (() -> Unit)? = null,
    /** 选中充电桩后「查看插口明细」带 `chargerKey` 直达站点详情（`Home.tsx:1116-1122`） */
    onOpenChargerDetail: ((String) -> Unit)? = null,
    onNavigateAmap: (HomeMapPlace) -> Unit,
    onNavigateBaidu: (HomeMapPlace) -> Unit,
    onOpenSchedule: () -> Unit,
    onOpenClassrooms: (String) -> Unit,
    onOpenChargers: () -> Unit,
    onRequestFullSheet: () -> Unit,
    /** MAP-04：底栏「空教室」胶囊（`Home.tsx:1274-1316`）。null = 不渲染。 */
    onOpenClassroomsCapsule: (() -> Unit)? = null,
    /** v0.3.5：底栏最前「取件」胶囊（`Home.tsx:1165-1180`），点开 [FastCodeModal]。null = 不渲染。 */
    onOpenFastCode: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
    openSheetGestures: Modifier = Modifier,
) {
    val dark = LocalIsDark.current
    val haptics = LocalHaptics.current
    val springEasing = remember {
        CubicBezierEasing(CCMotion.SPRING_X1, CCMotion.SPRING_Y1, CCMotion.SPRING_X2, CCMotion.SPRING_Y2)
    }
    var lastSelectedPlace by remember { mutableStateOf(selectedPlace) }
    if (selectedPlace != null) lastSelectedPlace = selectedPlace

    val density = LocalDensity.current
    val slideOffsetPx = with(density) { 16.dp.roundToPx() }
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(start = 14.dp, end = 14.dp, bottom = 14.dp),
        horizontalAlignment = Alignment.End,
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        AnimatedVisibility(
            visible = selectedPlace != null,
            enter = fadeIn(tween(240, easing = springEasing)) +
                slideInVertically(tween(240, easing = springEasing)) { slideOffsetPx } +
                scaleIn(tween(240, easing = springEasing), initialScale = 0.98f),
            exit = fadeOut(tween(160)) + shrinkVertically(tween(180)),
        ) {
            lastSelectedPlace?.let { place ->
                SelectedPlaceCard(
                    place = place,
                    focusHint = focusHint,
                    todayClasses = todayClassesAtSelected,
                    userLocation = userLocation,
                    locating = locating,
                    onLocateUser = onLocateUser,
                    onClose = {
                        haptics.light()
                        onCloseSelected()
                    },
                    onNavigateAmap = onNavigateAmap,
                    onNavigateBaidu = onNavigateBaidu,
                    onOpenSchedule = onOpenSchedule,
                    onOpenClassrooms = onOpenClassrooms,
                    onOpenChargers = onOpenChargers,
                    onOpenChargerDetail = onOpenChargerDetail,
                    openSheetGestures = openSheetGestures,
                )
            }
        }
        if (selectedPlace == null) {
            // v0.3.5 胶囊顺序（`Home.tsx:1165-1316`）：
            //   取件 → 快递 → 澡堂 → 空教室 → 充电桩
            //   仅当 chargerPois 为空时，「空教室」才单独落到末尾（`:1299-1316`）。
            //   快递 / 澡堂 / 充电桩 按 items.length > 0 过滤（`:1195`）。
            val expressItems = poisByFilter[HomePoiFilter.EXPRESS].orEmpty()
            val bathItems = poisByFilter[HomePoiFilter.BATH].orEmpty()
            val chargerItems = poisByFilter[HomePoiFilter.CHARGER].orEmpty()

            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.End,
                verticalArrangement = Arrangement.spacedBy(if (poiExpanded != null) 0.dp else 8.dp),
            ) {
                // 1) 取件（最前，qr 图标，apricot 底）
                if (onOpenFastCode != null) {
                    SimplePoiCapsule(
                        label = "取件",
                        icon = CCIcons.Qr,
                        tone = PoiTone.Apricot,
                        collapsedAway = poiExpanded != null,
                        onClick = onOpenFastCode,
                    )
                }

                // 2) 快递（有数据才渲染）
                if (expressItems.isNotEmpty()) {
                    PoiCapsule(
                        group = HomePoiFilter.EXPRESS,
                        label = "快递",
                        icon = CCIcons.Pin,
                        tone = PoiTone.Apricot,
                        poiItems = expressItems,
                        userLocation = userLocation,
                        badge = null,
                        expanded = poiExpanded == HomePoiFilter.EXPRESS,
                        collapsedAway = poiExpanded != null && poiExpanded != HomePoiFilter.EXPRESS,
                        onExpand = { onExpandPoi(HomePoiFilter.EXPRESS) },
                        onCollapse = onCollapsePoi,
                        onSelect = onSelectPoi,
                    )
                }

                // 3) 澡堂（有数据才渲染）
                if (bathItems.isNotEmpty()) {
                    PoiCapsule(
                        group = HomePoiFilter.BATH,
                        label = "澡堂",
                        icon = CCIcons.Sun,
                        tone = PoiTone.Cyan,
                        poiItems = bathItems,
                        userLocation = userLocation,
                        badge = null,
                        expanded = poiExpanded == HomePoiFilter.BATH,
                        collapsedAway = poiExpanded != null && poiExpanded != HomePoiFilter.BATH,
                        onExpand = { onExpandPoi(HomePoiFilter.BATH) },
                        onCollapse = onCollapsePoi,
                        onSelect = onSelectPoi,
                    )
                }

                // 4) 空教室：有充电桩时插在充电桩之前（`Home.tsx:1274-1295`）
                if (chargerItems.isNotEmpty() && onOpenClassroomsCapsule != null) {
                    SimplePoiCapsule(
                        label = "空教室",
                        icon = CCIcons.Grid,
                        tone = PoiTone.Cyan,
                        collapsedAway = poiExpanded != null,
                        onClick = onOpenClassroomsCapsule,
                    )
                }

                // 5) 充电桩（有数据才渲染）
                if (chargerItems.isNotEmpty()) {
                    PoiCapsule(
                        group = HomePoiFilter.CHARGER,
                        label = "充电桩",
                        icon = CCIcons.Bolt,
                        tone = PoiTone.Teal,
                        poiItems = chargerItems,
                        userLocation = userLocation,
                        // ⚠️ 徽标 = **全局空闲口求和**（`Home.tsx:957` 的 `chargers.free`）。
                        // 上一版取的是 `firstOrNull()?.badge`（单个站点的「空闲/总数」），
                        // 那是展开后每个 chip 的徽标口径，两者不是一回事：
                        //   胶囊大数字 = 整个校园还有多少空闲口（如 17）
                        //   chip 徽标   = 这个站点空闲/总数（如 7/100）
                        badge = chargerBadge,
                        expanded = poiExpanded == HomePoiFilter.CHARGER,
                        collapsedAway = poiExpanded != null && poiExpanded != HomePoiFilter.CHARGER,
                        onExpand = { onExpandPoi(HomePoiFilter.CHARGER) },
                        onCollapse = onCollapsePoi,
                        onSelect = onSelectPoi,
                        // 展开列表末尾的「全部 ›」（`Home.tsx:1026-1031`，仅充电桩有）
                        moreLabel = onOpenChargerList?.let { "全部 ›" },
                        onMore = onOpenChargerList,
                    )
                }

                // 6) 充电桩为空时，「空教室」单独落到末尾（`Home.tsx:1299-1316`）
                if (chargerItems.isEmpty() && onOpenClassroomsCapsule != null) {
                    SimplePoiCapsule(
                        label = "空教室",
                        icon = CCIcons.Grid,
                        tone = PoiTone.Cyan,
                        collapsedAway = poiExpanded != null,
                        onClick = onOpenClassroomsCapsule,
                    )
                }
            }

            // MAP-05：「上滑查看卡片」提示按钮（`Home.tsx:1259-1267`，展开胶囊时平滑折叠）
            AnimatedVisibility(
                visible = poiExpanded == null,
                enter = fadeIn(tween(180)) + expandVertically(tween(220, easing = springEasing)),
                exit = fadeOut(tween(180)) + shrinkVertically(tween(220, easing = springEasing)),
                modifier = Modifier.align(Alignment.CenterHorizontally),
            ) {
                val nudgeTransition = rememberInfiniteTransition(label = "sheet-up-nudge")
                val nudgeDp by nudgeTransition.animateFloat(
                    initialValue = 1f,
                    targetValue = -2f,
                    animationSpec = infiniteRepeatable(
                        animation = tween(durationMillis = 1000, easing = EaseInOut),
                        repeatMode = RepeatMode.Reverse,
                    ),
                    label = "sheet-up-arrow-y",
                )
                val irisShadowColor = if (dark) CCShadow.IrisFloatColor else CCShadow.IrisColor
                Row(
                    modifier = Modifier.then(openSheetGestures)
                        .height(38.dp)
                        .shadow(
                            elevation = 8.dp,
                            shape = RoundedCornerShape(CCRadius.Full),
                            ambientColor = irisShadowColor,
                            spotColor = irisShadowColor,
                        )
                        .clip(RoundedCornerShape(CCRadius.Full))
                        .background(
                            Brush.linearGradient(
                                if (dark) listOf(CCDarkColor.IrisTop, CCDarkColor.Iris)
                                else listOf(CCColor.IrisTop, CCColor.Iris),
                            ),
                        )
                        .clickablePressable(targetScale = 0.96f) {
                            haptics.light()
                            onRequestFullSheet()
                        }
                        .padding(horizontal = 18.dp)
                        .semantics {
                            contentDescription = "上滑或点击查看校园卡片"
                        },
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                ) {
                    Icon(
                        imageVector = CCIcons.ChevronUp,
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier
                            .size(15.dp)
                            .graphicsLayer { translationY = nudgeDp.dp.toPx() },
                    )
                    Text(
                        text = "上滑查看卡片",
                        color = Color.White,
                        fontSize = 12.5.sp,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
            }
        }
    }
}

/** MAP-04：单枚图标胶囊（无展开态，点击直达目标页），样式与 [PoiCapsule] 收起态一致。 */
@Composable
private fun SimplePoiCapsule(
    label: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    tone: PoiTone,
    collapsedAway: Boolean,
    onClick: () -> Unit,
) {
    val dark = LocalIsDark.current
    val haptics = LocalHaptics.current
    val springEasing = remember {
        CubicBezierEasing(CCMotion.SPRING_X1, CCMotion.SPRING_Y1, CCMotion.SPRING_X2, CCMotion.SPRING_Y2)
    }
    AnimatedVisibility(
        visible = !collapsedAway,
        enter = fadeIn(tween(200)) + expandVertically(tween(260, easing = springEasing)),
        exit = fadeOut(tween(200)) + shrinkVertically(tween(260, easing = springEasing)),
    ) {
        val (toneBg, toneFg) = toneColors(tone, dark)
        val ink = if (dark) CCDarkColor.Ink else CCColor.Ink
        val shape = RoundedCornerShape(CCRadius.Full)
        Row(
            modifier = Modifier
                .height(40.dp)
                .then(
                    if (dark) {
                        // DS-15：深色胶囊 0 6px 20px rgba(0,0,0,.48)（app.css:3305）
                        Modifier.shadow(
                            elevation = 6.dp,
                            shape = shape,
                            ambientColor = CCDarkColor.DockCapsuleShadow,
                            spotColor = CCDarkColor.DockCapsuleShadow,
                        )
                    } else {
                        Modifier.shadow(
                            elevation = 6.dp,
                            shape = shape,
                            ambientColor = CCColor.DockCapsuleShadow,
                            spotColor = CCColor.DockCapsuleShadow,
                        )
                    }
                )
                .clip(shape)
                .background(if (dark) CCDarkColor.DockCapsuleBg else CCColor.DockCapsuleBg)
                .ccGlassTouchFeedback(shape = shape, dark = dark, strength = 0.78f)
                .border(
                    width = 1.dp,
                    color = if (dark) CCDarkColor.DockCapsuleBorder else Color(0x140F172A),
                    shape = shape,
                )
                .then(
                    // 深色胶囊顶部 inset 1px 高光 rgba(255,255,255,.22)（app.css:3722）
                    if (dark) {
                        Modifier.drawWithContent {
                            drawContent()
                            val h = 1.dp.toPx()
                            drawLine(
                                color = GlassVisuals.capsuleInnerHighlight,
                                start = Offset(14.dp.toPx(), 0.5f),
                                end = Offset(size.width - 14.dp.toPx(), 0.5f),
                                strokeWidth = h,
                            )
                        }
                    } else {
                        Modifier
                    },
                )
                .clickablePressable {
                    haptics.light()
                    onClick()
                }
                .padding(start = 6.dp, end = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(7.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(24.dp)
                    .clip(RoundedCornerShape(CCRadius.Full))
                    .background(toneBg),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = toneFg,
                    modifier = Modifier.size(13.dp),
                )
            }
            Text(
                text = label,
                color = ink,
                fontSize = 12.5.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
            )
        }
    }
}

/** 胶囊的色调 —— `.fp-apricot` / `.fp-cyan` / `.fp-teal`（`app.css:3516-3518`）。 */
private enum class PoiTone {
    Apricot, Cyan, Teal,
}

@Composable
private fun toneColors(tone: PoiTone, dark: Boolean): Pair<Color, Color> = when (tone) {
    PoiTone.Apricot -> (CCColor.FpApricotBg to if (dark) CCColor.HueApricot else CCColor.FpApricotFg)
    PoiTone.Cyan -> (CCColor.FpCyanBg to if (dark) CCColor.HueTeal else CCColor.FpCyanFg)
    PoiTone.Teal -> (CCColor.FpTealBg to if (dark) CCDarkColor.HueTeal else CCColor.FpTealFg)
}

// ══════════════════════════════════════════════════════════════════════════
//  形态 1：选中建筑卡（Home.tsx:860-938）
// ══════════════════════════════════════════════════════════════════════════

/**
 * 选中地点详情卡 —— `.card.cm-selected-card.home-map-selected-float`。
 *
 * 结构：分类胶囊 + 名称 + 焦点提示 + 说明 + 今日课程 chip + 四个动作按钮。
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SelectedPlaceCard(
    place: HomeMapPlace,
    focusHint: String,
    todayClasses: List<HomeClassChip>,
    userLocation: Pair<Double, Double>?,
    locating: Boolean,
    onLocateUser: (() -> Unit)?,
    onClose: () -> Unit,
    onNavigateAmap: (HomeMapPlace) -> Unit,
    onNavigateBaidu: (HomeMapPlace) -> Unit,
    onOpenSchedule: () -> Unit,
    onOpenClassrooms: (String) -> Unit,
    onOpenChargers: () -> Unit,
    onOpenChargerDetail: ((String) -> Unit)?,
    openSheetGestures: Modifier = Modifier,
) {
    val dark = LocalIsDark.current
    val haptics = LocalHaptics.current
    val ink = if (dark) CCDarkColor.Ink else CCColor.Ink
    val grey = if (dark) CCDarkColor.Grey else CCColor.Grey
    val iris = if (dark) CCDarkColor.Iris else CCColor.Iris
    val irisTint = if (dark) CCDarkColor.IrisTint else CCColor.IrisTint
    val cardShape = RoundedCornerShape(CCRadius.Card)

    // 5f20d80（`Home.tsx:1019-1042`）：选中卡的直线距离 / 定位测距 pill
    // - 有用户位置且不是近似兜底点 → 「直线 120 m · 步行约 2 分钟」
    // - 否则若不是近似点 → 可点的「定位测距」按钮
    // - 近似点（片区兜底）不参与测距，两种都不显示（绝不编造距离）
    val selectedDist = selectedPlaceDistance(userLocation, place)
    val selectedWalk = ChargeCore.walkingHint(selectedDist)
    val showLocatePill = shouldShowLocatePill(userLocation, place)

    Box(
        modifier = Modifier.then(openSheetGestures)
            .fillMaxWidth()
            .then(
                if (dark) {
                    Modifier.shadow(
                        elevation = CCShadow.SelectedFloatElevation,
                        shape = cardShape,
                        ambientColor = CCDarkColor.DockCapsuleShadow,
                        spotColor = CCDarkColor.DockCapsuleShadow,
                    )
                } else {
                    Modifier.shadow(
                        elevation = CCShadow.SelectedFloatElevation,
                        shape = cardShape,
                        ambientColor = Color(0x29181E38),
                        spotColor = Color(0x29181E38),
                    )
                }
            )
            .clip(cardShape)
            .background(if (dark) CCDarkColor.Card else CCColor.Card)
            .border(1.dp, Color(0x405548D9), cardShape),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 15.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            // ── 头部：分类胶囊 + 距离/定位 pill + 名称 + 关闭按钮 ────────
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.Top,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(5.dp),
                ) {
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = place.categoryLabel.ifBlank { place.badge }.ifBlank { HomeMapAdapter.badgeOf(place.category) },
                            color = iris,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            modifier = Modifier
                                .clip(RoundedCornerShape(CCRadius.Full))
                                .background(irisTint)
                                .padding(horizontal = 10.dp, vertical = 3.dp),
                        )
                        when {
                            selectedDist != null -> Text(
                                text = "直线 ${ChargeCore.distanceLabel(selectedDist)}" +
                                    if (selectedWalk.isNotBlank()) " · $selectedWalk" else "",
                                color = iris,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(CCRadius.Full))
                                    .background(irisTint)
                                    .padding(horizontal = 10.dp, vertical = 3.dp),
                            )
                            showLocatePill -> DistPillButton(
                                locating = locating,
                                onClick = {
                                    haptics.light()
                                    onLocateUser?.invoke()
                                },
                            )
                        }
                    }
                    Text(
                        text = place.name,
                        color = ink,
                        fontSize = 17.sp,
                        fontWeight = FontWeight.SemiBold,
                    )
                    if (focusHint.isNotBlank()) {
                        Text(
                            text = focusHint,
                            color = iris,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Medium,
                        )
                    }
                    if (place.desc.isNotBlank()) {
                        Text(
                            text = place.desc,
                            color = grey,
                            fontSize = 13.sp,
                            lineHeight = 19.5.sp,
                        )
                    }
                }
                // 关闭圆钮（`.iconbtn` 38dp）
                CCIconButton(
                    icon = CCIcons.Close,
                    contentDescription = "关闭选中",
                    onClick = onClose,
                    glassFeedback = true,
                )
            }

            // ── 今日在这栋楼的课（`Home.tsx:878-889` 的 .cm-class-chip）──
            if (todayClasses.isNotEmpty()) {
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    todayClasses.forEach { chip ->
                        Text(
                            text = chip.text,
                            color = ink,
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.Medium,
                            modifier = Modifier
                                .clip(RoundedCornerShape(10.dp))
                                .background(if (dark) CCDarkColor.Chip else CCColor.Chip)
                                .padding(horizontal = 9.dp, vertical = 4.dp),
                        )
                    }
                }
            }

            // ── 动作按钮（`.cm-hero-actions` 的 .softbtn）──────────────
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                SoftButton(icon = CCIcons.External, label = "高德导航") { onNavigateAmap(place) }
                SoftButton(icon = CCIcons.External, label = "百度导航") { onNavigateBaidu(place) }
                SoftButton(icon = CCIcons.Calendar, label = "打开课表", onClick = onOpenSchedule)
                if (place.category == HomePlaceCategory.TEACHING) {
                    SoftButton(icon = CCIcons.Grid, label = "查空教室") { onOpenClassrooms(place.name) }
                }
                if (place.category == HomePlaceCategory.CHARGER) {
                    // 5f20d80（`Home.tsx:1110-1129`）：带 chargerKey 直达插口明细 + 全部充电桩
                    SoftButton(icon = CCIcons.Bolt, label = "查看插口明细") {
                        if (place.chargerKey.isNotBlank() && onOpenChargerDetail != null) {
                            onOpenChargerDetail(place.chargerKey)
                        } else {
                            onOpenChargers()
                        }
                    }
                    SoftButton(icon = CCIcons.Bolt, label = "全部充电桩", onClick = onOpenChargers)
                }
            }
        }
    }
}

/** 选中卡里的「定位测距 / 定位中…」pill（`.cm-dist-btn`，`Home.tsx:1033-1042`）。 */
@Composable
private fun DistPillButton(locating: Boolean, onClick: () -> Unit) {
    val dark = LocalIsDark.current
    Text(
        text = if (locating) "定位中…" else "定位测距",
        color = if (dark) CCDarkColor.Ink else CCColor.Ink,
        fontSize = 11.5.sp,
        fontWeight = FontWeight.SemiBold,
        modifier = Modifier
            .clip(RoundedCornerShape(CCRadius.Full))
            .background(if (dark) CCDarkColor.Chip else CCColor.Chip)
            .border(
                width = 1.dp,
                color = if (dark) CCDarkColor.Hairline else CCColor.Hairline,
                shape = RoundedCornerShape(CCRadius.Full),
            )
            .then(if (!locating) Modifier.clickablePressable(onClick = onClick) else Modifier)
            .padding(horizontal = 9.dp, vertical = 4.dp),
    )
}

/**
 * 选中地点的直线距离（`Home.tsx:1019-1021`）：
 * 有用户位置、且不是近似兜底点、且有坐标时才计算；否则返回 null（不显示距离）。
 * 近似点（片区兜底中心）不参与测距，绝不编造距离。
 */
internal fun selectedPlaceDistance(
    userLocation: Pair<Double, Double>?,
    place: HomeMapPlace,
): Double? {
    if (userLocation == null || place.approximate || place.center == null) return null
    return ChargeCore.haversineMeters(userLocation, place.center)
}

/**
 * 选中卡是否渲染「定位测距」pill（`Home.tsx:1033-1042`）：
 * 无位置、非近似点、且有坐标时才出现；有位置时显示距离 pill，近似点两种都不显示。
 */
internal fun shouldShowLocatePill(
    userLocation: Pair<Double, Double>?,
    place: HomeMapPlace,
): Boolean = userLocation == null && !place.approximate && place.center != null

/** `.softbtn`：白胶囊内的小动作按钮。 */
@Composable
private fun SoftButton(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    onClick: () -> Unit,
) {
    val dark = LocalIsDark.current
    val haptics = LocalHaptics.current
    Row(
        modifier = Modifier
            .heightIn(min = 42.dp)
            .clip(RoundedCornerShape(CCRadius.Full))
            .background(if (dark) CCDarkColor.Chip else CCColor.Chip)
            .border(
                width = 1.dp,
                color = if (dark) CCDarkColor.Hairline else CCColor.Hairline,
                shape = RoundedCornerShape(CCRadius.Full),
            )
            .clickablePressable(targetScale = 0.965f) {
                haptics.light()
                onClick()
            }
            .padding(horizontal = 16.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = if (dark) CCDarkColor.Ink else CCColor.Ink,
            modifier = Modifier.size(16.dp),
        )
        Text(
            text = label,
            color = if (dark) CCDarkColor.Ink else CCColor.Ink,
            fontSize = 13.sp,
            fontWeight = FontWeight.SemiBold,
        )
    }
}

// ══════════════════════════════════════════════════════════════════════════
//  形态 2：原位变形胶囊（Home.tsx:948-1050）
// ══════════════════════════════════════════════════════════════════════════

/**
 * 一枚「原位变形胶囊」。
 *
 * 收起：40dp 高、按内容宽度、白底、圆角 999、带徽标
 * 展开：46dp 高、占满宽、投影加深，内部变成「← + 横向滚动 chip 列表」
 * 被挤开：高度 0、透明
 *
 * 高度/透明度都用 `animateDpAsState` / `graphicsLayer` 做补间，
 * 曲线取 `CCMotion.PILL_MS`（340ms）与 `base`（280ms）的组合，
 * 对应 CSS 的 `height 260ms var(--ik-spring)`。
 */
@Composable
private fun PoiCapsule(
    group: HomePoiFilter,
    label: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    tone: PoiTone,
    poiItems: List<HomePoi>,
    userLocation: Pair<Double, Double>? = null,
    badge: String?,
    expanded: Boolean,
    collapsedAway: Boolean,
    onExpand: () -> Unit,
    onCollapse: () -> Unit,
    onSelect: (HomePoi) -> Unit,
    /** 展开列表末尾的「全部 ›」文案；null = 不渲染（快递/澡堂没有） */
    moreLabel: String? = null,
    onMore: (() -> Unit)? = null,
) {
    val dark = LocalIsDark.current
    val haptics = LocalHaptics.current
    val (toneBg, toneFg) = toneColors(tone, dark)
    val springEasing = remember {
        CubicBezierEasing(CCMotion.SPRING_X1, CCMotion.SPRING_Y1, CCMotion.SPRING_X2, CCMotion.SPRING_Y2)
    }

    AnimatedVisibility(
        visible = !collapsedAway,
        enter = fadeIn(tween(200)) + expandVertically(tween(260, easing = springEasing)),
        exit = fadeOut(tween(200)) + shrinkVertically(tween(260, easing = springEasing)),
    ) {
        val height by animateDpAsState(
            targetValue = if (expanded) 46.dp else 40.dp,
            animationSpec = tween(durationMillis = 260, easing = springEasing),
            label = "capsule-height-$group",
        )
        val triggerAlpha by animateFloatAsState(
            targetValue = if (expanded) 0f else 1f,
            animationSpec = tween(durationMillis = 150),
            label = "capsule-trigger-alpha-$group",
        )
        val triggerShift by animateFloatAsState(
            targetValue = if (expanded) 1f else 0f,
            animationSpec = tween(durationMillis = 220, easing = springEasing),
            label = "capsule-trigger-shift-$group",
        )
        val optionsAlpha by animateFloatAsState(
            targetValue = if (expanded) 1f else 0f,
            animationSpec = tween(durationMillis = 200, delayMillis = if (expanded) 80 else 0),
            label = "capsule-options-alpha-$group",
        )
        val optionsShift by animateFloatAsState(
            targetValue = if (expanded) 0f else 1f,
            animationSpec = tween(durationMillis = 280, delayMillis = if (expanded) 40 else 0, easing = springEasing),
            label = "capsule-options-shift-$group",
        )

        val ink = if (dark) CCDarkColor.Ink else CCColor.Ink
        val grey = if (dark) CCDarkColor.Grey else CCColor.Grey
        val iris = if (dark) CCDarkColor.Iris else CCColor.Iris
        val chipBg = if (dark) CCDarkColor.Chip else CCColor.Chip
        val shape = RoundedCornerShape(CCRadius.Full)
        val density = LocalDensity.current

        Box(
            modifier = (if (expanded) Modifier.fillMaxWidth() else Modifier)
                .animateContentSize(animationSpec = tween(durationMillis = 300, easing = springEasing))
                .height(height)
                .then(
                    if (dark) {
                        Modifier.shadow(
                            elevation = if (expanded) 10.dp else 6.dp,
                            shape = shape,
                            ambientColor = CCDarkColor.DockCapsuleShadow,
                            spotColor = CCDarkColor.DockCapsuleShadow,
                        )
                    } else {
                        Modifier.shadow(
                            elevation = if (expanded) CCShadow.DockCapsuleOpenElevation else CCShadow.DockCapsuleElevation,
                            shape = shape,
                            ambientColor = if (expanded) CCColor.DockCapsuleOpenShadow else CCColor.DockCapsuleShadow,
                            spotColor = if (expanded) CCColor.DockCapsuleOpenShadow else CCColor.DockCapsuleShadow,
                        )
                    }
                )
                .clip(shape)
                .background(if (dark) CCDarkColor.DockCapsuleBg else CCColor.DockCapsuleBg)
                .ccGlassTouchFeedback(shape = shape, dark = dark, strength = 0.78f)
                .border(
                    width = 1.dp,
                    color = if (dark) CCDarkColor.DockCapsuleBorder else Color(0x140F172A),
                    shape = shape,
                )
                .then(
                    if (dark) {
                        Modifier.drawWithContent {
                            drawContent()
                            val h = 1.dp.toPx()
                            drawLine(
                                color = GlassVisuals.capsuleInnerHighlight,
                                start = Offset(14.dp.toPx(), 0.5f),
                                end = Offset(size.width - 14.dp.toPx(), 0.5f),
                                strokeWidth = h,
                            )
                        }
                    } else {
                        Modifier
                    },
                )
                .then(
                    if (!expanded) Modifier.clickablePressable {
                        haptics.light()
                        onExpand()
                    } else Modifier,
                ),
            contentAlignment = Alignment.CenterStart,
        ) {
            if (!expanded || triggerAlpha > 0.01f) {
                // 收起态：.hpc-trigger
                Row(
                    modifier = Modifier
                        .height(40.dp)
                        .graphicsLayer {
                            alpha = triggerAlpha
                            translationX = with(density) { (-10.dp).toPx() } * triggerShift
                        }
                        .padding(start = 6.dp, end = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(7.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .size(24.dp)
                            .clip(RoundedCornerShape(CCRadius.Full))
                            .background(toneBg),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = icon,
                            contentDescription = null,
                            tint = toneFg,
                            modifier = Modifier.size(13.dp),
                        )
                    }
                    Text(
                        text = label,
                        color = ink,
                        fontSize = 12.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Visible,
                    )
                    if (!badge.isNullOrBlank()) {
                        Text(
                            text = badge,
                            color = toneFg,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier
                                .clip(RoundedCornerShape(CCRadius.Full))
                                .background(toneBg)
                                .padding(horizontal = 6.dp, vertical = 2.dp),
                        )
                    }
                }
            }
            if (expanded) {
                // 展开：← 返回 + 横向滚动（scroll-fade-x）
                val scrollState = rememberScrollState()
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(46.dp)
                        .graphicsLayer {
                            alpha = optionsAlpha
                            translationX = with(density) { 14.dp.toPx() } * optionsShift
                        }
                        .padding(start = 8.dp, end = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .size(34.dp)
                            .clip(RoundedCornerShape(CCRadius.Full))
                            .background(chipBg)
                            .clickablePressable {
                                haptics.light()
                                onCollapse()
                            },
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = CCIcons.Left,
                            contentDescription = "返回分类胶囊",
                            tint = ink,
                            modifier = Modifier.size(16.dp),
                        )
                    }
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .graphicsLayer(compositingStrategy = CompositingStrategy.Offscreen)
                            .drawWithContent {
                                drawContent()
                                val fadeW = 24.dp.toPx().coerceAtMost(size.width * 0.25f)
                                val fadeLeft = scrollState.value > 2
                                val fadeRight = scrollState.value < scrollState.maxValue - 2
                                if (fadeLeft && fadeW > 0f) {
                                    drawRect(
                                        brush = Brush.horizontalGradient(
                                            colors = listOf(Color.Transparent, Color.Black),
                                            startX = 0f,
                                            endX = fadeW,
                                        ),
                                        topLeft = Offset.Zero,
                                        size = Size(fadeW, size.height),
                                        blendMode = BlendMode.DstIn,
                                    )
                                }
                                if (fadeRight && fadeW > 0f) {
                                    drawRect(
                                        brush = Brush.horizontalGradient(
                                            colors = listOf(Color.Black, Color.Transparent),
                                            startX = size.width - fadeW,
                                            endX = size.width,
                                        ),
                                        topLeft = Offset(size.width - fadeW, 0f),
                                        size = Size(fadeW, size.height),
                                        blendMode = BlendMode.DstIn,
                                    )
                                }
                            },
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(scrollState),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            poiItems.forEach { poi ->
                                val chipDist = if (userLocation != null && !poi.approximate && poi.center != null) {
                                    ChargeCore.haversineMeters(userLocation, poi.center)
                                } else {
                                    null
                                }
                                Row(
                                    modifier = Modifier
                                        .height(34.dp)
                                        .clip(RoundedCornerShape(CCRadius.Full))
                                        .background(chipBg)
                                        .clickablePressable {
                                            haptics.light()
                                            onSelect(poi)
                                        }
                                        .padding(horizontal = 11.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                                ) {
                                    Text(
                                        text = poi.name
                                            .removeSuffix("充电桩")
                                            .removeSuffix("快递点"),
                                        color = ink,
                                        fontSize = 12.5.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 1,
                                    )
                                    if (chipDist != null) {
                                        Text(
                                            text = ChargeCore.distanceLabel(chipDist),
                                            color = grey,
                                            fontSize = 10.5.sp,
                                            maxLines = 1,
                                        )
                                    }
                                    if (poi.badge.isNotBlank()) {
                                        Text(
                                            text = poi.badge,
                                            color = iris,
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.Bold,
                                            maxLines = 1,
                                        )
                                    }
                                }
                            }
                            if (moreLabel != null && onMore != null) {
                                Row(
                                    modifier = Modifier
                                        .height(34.dp)
                                        .clip(RoundedCornerShape(CCRadius.Full))
                                        .background(chipBg)
                                        .clickablePressable {
                                            haptics.light()
                                            onMore()
                                        }
                                        .padding(horizontal = 11.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Text(
                                        text = moreLabel,
                                        color = grey,
                                        fontSize = 12.5.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 1,
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
