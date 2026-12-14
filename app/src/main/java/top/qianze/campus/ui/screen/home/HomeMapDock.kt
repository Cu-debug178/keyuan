package top.qianze.campus.ui.screen.home

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import top.qianze.campus.core.design.component.CCCard
import top.qianze.campus.core.design.component.CCPill
import top.qianze.campus.core.design.component.CCPillTone
import top.qianze.campus.core.design.component.CCTextButton
import top.qianze.campus.core.design.component.clickablePressable
import top.qianze.campus.core.design.icon.CCIcons
import top.qianze.campus.core.design.theme.LocalIsDark
import top.qianze.campus.core.design.token.CCColor
import top.qianze.campus.core.design.token.CCDarkColor
import top.qianze.campus.core.design.token.CCMotion
import top.qianze.campus.core.design.token.CCRadius
import top.qianze.campus.core.design.token.CCShadow
import top.qianze.campus.core.design.token.CCSpace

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
    onCloseSelected: () -> Unit,
    onExpandPoi: (HomePoiFilter) -> Unit,
    onCollapsePoi: () -> Unit,
    onSelectPoi: (HomePoi) -> Unit,
    onNavigateAmap: (HomeMapPlace) -> Unit,
    onNavigateBaidu: (HomeMapPlace) -> Unit,
    onOpenSchedule: () -> Unit,
    onOpenClassrooms: (String) -> Unit,
    onOpenChargers: () -> Unit,
    onRequestFullSheet: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = CCSpace.Side, vertical = 8.dp),
        horizontalAlignment = Alignment.End,
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        if (selectedPlace != null) {
            SelectedPlaceCard(
                place = selectedPlace,
                focusHint = focusHint,
                todayClasses = todayClassesAtSelected,
                onClose = onCloseSelected,
                onNavigateAmap = onNavigateAmap,
                onNavigateBaidu = onNavigateBaidu,
                onOpenSchedule = onOpenSchedule,
                onOpenClassrooms = onOpenClassrooms,
                onOpenChargers = onOpenChargers,
            )
        } else {
            // 三枚胶囊，顺序固定：快递 → 澡堂 → 充电桩（`Home.tsx:948-960`）
            PoiCapsule(
                group = HomePoiFilter.EXPRESS,
                label = "快递",
                icon = CCIcons.Pin,
                tone = PoiTone.Apricot,
                items = poisByFilter[HomePoiFilter.EXPRESS].orEmpty(),
                badge = null,
                expanded = poiExpanded == HomePoiFilter.EXPRESS,
                collapsedAway = poiExpanded != null && poiExpanded != HomePoiFilter.EXPRESS,
                onExpand = { onExpandPoi(HomePoiFilter.EXPRESS) },
                onCollapse = onCollapsePoi,
                onSelect = onSelectPoi,
            )
            PoiCapsule(
                group = HomePoiFilter.BATH,
                label = "澡堂",
                icon = CCIcons.Sun,
                tone = PoiTone.Cyan,
                items = poisByFilter[HomePoiFilter.BATH].orEmpty(),
                badge = null,
                expanded = poiExpanded == HomePoiFilter.BATH,
                collapsedAway = poiExpanded != null && poiExpanded != HomePoiFilter.BATH,
                onExpand = { onExpandPoi(HomePoiFilter.BATH) },
                onCollapse = onCollapsePoi,
                onSelect = onSelectPoi,
            )
            PoiCapsule(
                group = HomePoiFilter.CHARGER,
                label = "充电桩",
                icon = CCIcons.Bolt,
                tone = PoiTone.Teal,
                items = poisByFilter[HomePoiFilter.CHARGER].orEmpty(),
                // 徽标显示充电桩空闲数（`Home.tsx:957`）
                badge = poisByFilter[HomePoiFilter.CHARGER]?.firstOrNull()?.badge,
                expanded = poiExpanded == HomePoiFilter.CHARGER,
                collapsedAway = poiExpanded != null && poiExpanded != HomePoiFilter.CHARGER,
                onExpand = { onExpandPoi(HomePoiFilter.CHARGER) },
                onCollapse = onCollapsePoi,
                onSelect = onSelectPoi,
            )

            // 上滑手柄：拖起打开抽屉（`Home.tsx:1060-1065`）
            Spacer(Modifier.height(2.dp))
            Box(
                modifier = Modifier
                    .align(Alignment.CenterHorizontally)
                    .clickablePressable(onClick = onRequestFullSheet)
                    .padding(vertical = 6.dp),
                contentAlignment = Alignment.Center,
            ) {
                Box(
                    modifier = Modifier
                        .width(38.dp)
                        .height(4.dp)
                        .clip(RoundedCornerShape(CCRadius.Full))
                        .background(if (LocalIsDark.current) CCDarkColor.Outline else CCColor.Outline),
                )
            }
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
@Composable
private fun SelectedPlaceCard(
    place: HomeMapPlace,
    focusHint: String,
    todayClasses: List<HomeClassChip>,
    onClose: () -> Unit,
    onNavigateAmap: (HomeMapPlace) -> Unit,
    onNavigateBaidu: (HomeMapPlace) -> Unit,
    onOpenSchedule: () -> Unit,
    onOpenClassrooms: (String) -> Unit,
    onOpenChargers: () -> Unit,
) {
    val dark = LocalIsDark.current
    val ink = if (dark) CCDarkColor.Ink else CCColor.Ink
    val grey = if (dark) CCDarkColor.Grey else CCColor.Grey

    CCCard(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            // ── 头部：分类胶囊 + 名称 + 关闭按钮 ────────────────────────
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.Top,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(5.dp),
                ) {
                    CCPill(
                        text = place.badge.ifBlank { HomeMapAdapter.badgeOf(place.category) },
                        tone = CCPillTone.Tag,
                    )
                    Text(
                        text = place.name,
                        color = ink,
                        fontSize = 17.sp,
                        fontWeight = FontWeight.SemiBold,
                    )
                    if (focusHint.isNotBlank()) {
                        Text(text = focusHint, color = grey, fontSize = 12.sp)
                    }
                    if (place.desc.isNotBlank()) {
                        Text(
                            text = place.desc,
                            color = grey,
                            fontSize = 13.sp,
                            lineHeight = 19.sp,
                        )
                    }
                }
                // 关闭圆钮（`.iconbtn`）
                Box(
                    modifier = Modifier
                        .size(30.dp)
                        .clip(RoundedCornerShape(CCRadius.Full))
                        .background(if (dark) CCDarkColor.Chip else CCColor.Chip)
                        .clickablePressable(onClick = onClose),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = CCIcons.Close,
                        contentDescription = "关闭选中",
                        tint = grey,
                        modifier = Modifier.size(14.dp),
                    )
                }
            }

            // ── 今日在这栋楼的课（`Home.tsx:878-889` 的 .cm-class-chip）──
            if (todayClasses.isNotEmpty()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    todayClasses.forEach { chip ->
                        Text(
                            text = chip.text,
                            color = if (dark) CCDarkColor.Slate else CCColor.Slate,
                            fontSize = 11.5.sp,
                            modifier = Modifier
                                .clip(RoundedCornerShape(CCRadius.Full))
                                .background(if (dark) CCDarkColor.Chip else CCColor.Chip)
                                .padding(horizontal = 9.dp, vertical = 4.dp),
                        )
                    }
                }
            }

            // ── 动作按钮（`.cm-hero-actions` 的 .softbtn）──────────────
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                SoftButton(icon = CCIcons.External, label = "高德导航") { onNavigateAmap(place) }
                SoftButton(icon = CCIcons.External, label = "百度导航") { onNavigateBaidu(place) }
                SoftButton(icon = CCIcons.Calendar, label = "打开课表", onClick = onOpenSchedule)
                if (place.category == HomePlaceCategory.TEACHING) {
                    SoftButton(icon = CCIcons.Grid, label = "查空教室") { onOpenClassrooms(place.name) }
                }
                if (place.category == HomePlaceCategory.CHARGER) {
                    SoftButton(icon = CCIcons.Bolt, label = "全部充电桩", onClick = onOpenChargers)
                }
            }
        }
    }
}

/** `.softbtn`：白胶囊内的小动作按钮。 */
@Composable
private fun SoftButton(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    onClick: () -> Unit,
) {
    val dark = LocalIsDark.current
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(CCRadius.Full))
            .background(if (dark) CCDarkColor.Chip else CCColor.Chip)
            .clickablePressable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = if (dark) CCDarkColor.Ink else CCColor.Ink,
            modifier = Modifier.size(13.dp),
        )
        Text(
            text = label,
            color = if (dark) CCDarkColor.Ink else CCColor.Ink,
            fontSize = 12.5.sp,
            fontWeight = FontWeight.Medium,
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
    items: List<HomePoi>,
    badge: String?,
    expanded: Boolean,
    collapsedAway: Boolean,
    onExpand: () -> Unit,
    onCollapse: () -> Unit,
    onSelect: (HomePoi) -> Unit,
) {
    val dark = LocalIsDark.current
    val (toneBg, toneFg) = toneColors(tone, dark)

    val height by animateDpAsState(
        targetValue = when {
            collapsedAway -> 0.dp
            expanded -> 46.dp
            else -> 40.dp
        },
        animationSpec = tween(durationMillis = 260),
        label = "capsule-height-$group",
    )

    if (height <= 0.5.dp) return

    val ink = if (dark) CCDarkColor.Ink else CCColor.Ink
    val shape = RoundedCornerShape(CCRadius.Full)
    val base = if (expanded) Modifier.fillMaxWidth() else Modifier

    Box(
        modifier = base
            .height(height)
            .then(
                if (dark) Modifier
                else Modifier.shadow(
                    elevation = if (expanded) 10.dp else 6.dp,
                    shape = shape,
                    ambientColor = CCShadow.VioletGrey.copy(alpha = if (expanded) 0.20f else 0.15f),
                    spotColor = CCShadow.VioletGrey.copy(alpha = if (expanded) 0.20f else 0.15f),
                )
            )
            .clip(shape)
            .background(if (dark) CCDarkColor.CapsuleBg else CCColor.CapsuleBg)
            .border(
                width = 1.dp,
                color = if (dark) CCDarkColor.CapsuleBorder else CCColor.CapsuleBorder,
                shape = shape,
            )
            .then(if (!expanded) Modifier.clickablePressable(onClick = onExpand) else Modifier),
    ) {
        if (expanded) {
            // 展开：← 返回 + 横向 chip
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(32.dp)
                        .clip(RoundedCornerShape(CCRadius.Full))
                        .clickablePressable(onClick = onCollapse),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = CCIcons.Left,
                        contentDescription = "返回分类胶囊",
                        tint = ink,
                        modifier = Modifier.size(16.dp),
                    )
                }
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .horizontalScroll(rememberScrollState()),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    items.forEach { poi ->
                        Row(
                            modifier = Modifier
                                .clip(RoundedCornerShape(CCRadius.Full))
                                .background(if (dark) CCDarkColor.Chip else CCColor.Chip)
                                .clickablePressable(onClick = { onSelect(poi) })
                                .padding(horizontal = 12.dp, vertical = 7.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp),
                        ) {
                            Text(
                                // `Home.tsx:1014`：展示时去掉「快递点」「充电桩」后缀
                                text = poi.name
                                    .removeSuffix("充电桩")
                                    .removeSuffix("快递点"),
                                color = ink,
                                fontSize = 12.5.sp,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                            )
                            if (poi.badge.isNotBlank()) {
                                Text(
                                    text = poi.badge,
                                    color = toneFg,
                                    fontSize = 11.sp,
                                    maxLines = 1,
                                )
                            }
                        }
                    }
                }
            }
        } else {
            // 收起：[图标] 标签 [徽标]
            Row(
                modifier = Modifier.height(40.dp).padding(start = 6.dp, end = 12.dp),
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
    }
}
