package cn.edu.haust.campusassistant.ui.screen.home

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.changedToUpIgnoreConsumed
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import cn.edu.haust.campusassistant.core.design.component.CCSectionRow
import cn.edu.haust.campusassistant.core.design.component.clickablePressable
import cn.edu.haust.campusassistant.core.design.theme.LocalHaptics
import cn.edu.haust.campusassistant.core.design.icon.CCIcons
import cn.edu.haust.campusassistant.core.design.theme.LocalIsDark
import cn.edu.haust.campusassistant.core.design.token.CCColor
import cn.edu.haust.campusassistant.core.design.token.CCDarkColor
import cn.edu.haust.campusassistant.core.design.token.CCThemeColor
import cn.edu.haust.campusassistant.core.design.token.CCFontSize
import cn.edu.haust.campusassistant.core.design.token.CCRadius
import cn.edu.haust.campusassistant.core.design.token.CCShadow
import cn.edu.haust.campusassistant.core.design.token.CCSpace
import java.util.Locale
import kotlin.math.abs

/**
 * 校园服务区 —— 对应 `Home.tsx:1351-1584`，**唯一接我们真实数据的一段**。
 *
 * ## 组成
 * ```
 * .ik-section-row  「校园服务」
 * .power-stack     电费卡（空调 / 宿舍可切换）
 * .tiles           两列网格：
 *                    [充电桩·开元]  ← 我们的数据
 *                    [校园卡余额]   ← 二期占位
 * .notice-card.home-guide-card   横向引导卡（空闲教室 / 生存指北）
 * ```
 *
 * ## 电费卡的视觉（`app.css:170-262`，逐条照抄）
 * ```css
 * .power { padding:15px 16px 14px; border-radius: var(--ik-radius-card);
 *          background: var(--ik-card); box-shadow: var(--ik-shadow-card); }
 * .power-title { 14.5px/600 ink; svg 17px teal; gap 7px }
 * .power-room  { 13px grey，右对齐，单行省略 }
 * .power-main strong { 52px/700/−1.5px ink }
 * .power-main em     { 16px/600 grey }
 * .power-flag { padding:4px 10px; 圆角999; rgba(236,111,120,.14) 底; #c84752 字 }
 * .power-foot { 12.5px grey; gap 4px 14px }
 * .power-seg  { chip 底; padding:3px; 圆角999 }
 * .power-seg button { padding:5px 11px; 12.5px/600 grey }
 * .power-seg button.active { 白底; ink 字; 投影 0 1px 4px rgba(58,46,92,.08) }
 * .power-seg button.active svg { teal }
 * ```
 * **注意**：电费卡在 `app.css` 里是**纯白卡**，不是彩色卡。
 * 早期版本（`gallery/06-campus-services.png`）里那半屏珊瑚色大卡是旧版，已作废。
 *
 * ## 充电桩 tile（`app.css:305-317`，我们的真实数据接在这里）
 * ```css
 * .tile { padding:14px 15px; 圆角 var(--ik-radius-tile)=18px; 白底; card 投影; gap 4px }
 * .tile-icon.hue-teal { 36px; 圆角 10px; rgba(63,175,184,.14) 底; 图标 teal 18px }
 * .tile-label { margin-top:6px; 12.5px grey }
 * .tile-value strong { 26px/700/−.5px ink }
 * .tile-note { 11.5px grey }
 * .bar { height:6px; 圆角999; chip 底; margin-top:6px }
 * .bar i { 填充 var(--ik-hue-teal) }
 * ```
 * 进度条口径：`Home.tsx:1519` 的 `chargerPct` = `free / total`（**空闲占比**，不是占用率）。
 */
@Composable
fun HomeServices(
    powerTab: HomePowerTab,
    onSelectPowerTab: (HomePowerTab) -> Unit,
    hasDormSupport: Boolean,
    aircon: HomePowerReading?,
    dorm: HomePowerReading?,
    onBindRoom: () -> Unit,
    onBindDormRoom: () -> Unit,
    chargerFree: Int?,
    chargerTotal: Int?,
    chargerStale: Boolean,
    /** 本机离线快照（`Home.tsx:1725` 的 `chargers.localCache`），优先级高于 [chargerStale] */
    chargerLocalCache: Boolean = false,
    chargerLoading: Boolean,
    cardBalance: String?,
    cardSyncText: String?,
    onOpenChargers: () -> Unit,
    onOpenCard: () -> Unit,
    onOpenClassrooms: (() -> Unit)?,
    onOpenGuide: (() -> Unit)?,
    /** v0.3.5：首页「河科汇 · 学习资料库」引导卡（`Home.tsx:1822-1840`）。null = 不渲染。 */
    onOpenHekehui: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
    dormRoomLabel: String? = null,
    dormPowerHint: String? = null,
    airconRoomLabel: String? = null,
    airconPowerHint: String? = null,
) {
    Column(modifier = modifier.fillMaxWidth()) {
        CCSectionRow(title = "校园服务")
        Spacer(Modifier.height(2.dp))

        // ── 电费卡 ────────────────────────────────────────────────────
        PowerCard(
            powerTab = powerTab,
            onSelectPowerTab = onSelectPowerTab,
            hasDormSupport = hasDormSupport,
            aircon = aircon,
            dorm = dorm,
            dormRoomLabel = dormRoomLabel,
            dormPowerHint = dormPowerHint,
            airconRoomLabel = airconRoomLabel,
            airconPowerHint = airconPowerHint,
            onBind = { if (powerTab == HomePowerTab.DORM) onBindDormRoom() else onBindRoom() },
        )

        Spacer(Modifier.height(CCSpace.CardGap))

        // ── tiles 两列 ────────────────────────────────────────────────
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(CCSpace.CardGap),
        ) {
            ChargerTile(
                free = chargerFree,
                total = chargerTotal,
                stale = chargerStale,
                localCache = chargerLocalCache,
                loading = chargerLoading,
                onClick = onOpenChargers,
                modifier = Modifier.weight(1f),
            )
            CardTile(
                balance = cardBalance,
                syncText = cardSyncText,
                onClick = onOpenCard,
                modifier = Modifier.weight(1f),
            )
        }

        // ── 引导卡 ────────────────────────────────────────────────────
        if (onOpenClassrooms != null || onOpenHekehui != null || onOpenGuide != null) {
            Spacer(Modifier.height(CCSpace.CardGap))
            onOpenClassrooms?.let {
                GuideCard(
                    title = "空闲教室查询",
                    subtitle = "按教学楼与节次查自习空教室 · 支持连空筛选与地图导航",
                    icon = CCIcons.Grid,
                    tone = GuideTone.Blue,
                    onClick = it,
                )
            }
            // v0.3.5（`Home.tsx:1822-1840`）：河科汇 · 学习资料库
            onOpenHekehui?.let {
                Spacer(Modifier.height(CCSpace.CardGap))
                GuideCard(
                    title = "河科汇 · 学习资料库",
                    subtitle = "9 大学科讲义 PDF/DOCX 预览 · AI 专区 · GPA 计算",
                    icon = CCIcons.Sparkles,
                    tone = GuideTone.Indigo,
                    onClick = it,
                )
            }
            onOpenGuide?.let {
                Spacer(Modifier.height(CCSpace.CardGap))
                GuideCard(
                    title = "河科大生存指北",
                    subtitle = "报道 / 校园网 / 快递 / 澡堂 / 选课 / 体测 · HAUST-guide",
                    icon = CCIcons.Book,
                    tone = GuideTone.Teal,
                    onClick = it,
                )
            }
        }
    }
}

// ══════════════════════════════════════════════════════════════════════════
//  电费卡
// ══════════════════════════════════════════════════════════════════════════

/**
 * 电费 / 空调卡 —— `.power`（`app.css:170-262`）。
 *
 * 三种状态：
 * - **有读数**：大数字 + 单位 + 可选「电量偏低」flag + 底部脚注
 * - **已绑定无读数**：`.power-state` 提示刷新重试
 * - **未绑定**：`.power-cta` 引导绑定
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun PowerCard(
    powerTab: HomePowerTab,
    onSelectPowerTab: (HomePowerTab) -> Unit,
    hasDormSupport: Boolean,
    aircon: HomePowerReading?,
    dorm: HomePowerReading?,
    dormRoomLabel: String?,
    dormPowerHint: String?,
    airconRoomLabel: String?,
    airconPowerHint: String?,
    onBind: () -> Unit,
) {
    val dark = LocalIsDark.current
    val haptics = LocalHaptics.current
    val isDorm = hasDormSupport && powerTab == HomePowerTab.DORM
    val reading = if (isDorm) dorm else aircon
    val airconLow = aircon != null && aircon.value <= 30.0
    val dormLow = dorm != null && dorm.value <= 30.0
    val low = reading != null && reading.value <= 30.0

    val ink = if (dark) CCDarkColor.Ink else CCColor.Ink
    val grey = if (dark) CCDarkColor.Grey else CCColor.Grey
    val faint = if (dark) CCDarkColor.Faint else CCColor.Faint
    val cardBg = if (dark) CCDarkColor.Card else CCColor.Card
    val cardShape = RoundedCornerShape(CCRadius.Card)

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .then(
                if (dark) Modifier else Modifier.shadow(
                    elevation = CCShadow.CardElevation,
                    shape = cardShape,
                    ambientColor = CCShadow.VioletGrey.copy(alpha = CCShadow.CardAlpha),
                    spotColor = CCShadow.VioletGrey.copy(alpha = CCShadow.CardAlpha),
                )
            )
            .clip(cardShape)
            .background(cardBg)
            .then(
                if (hasDormSupport) {
                    Modifier.pointerInput(isDorm) {
                        val minDx = 44.dp.toPx()
                        awaitEachGesture {
                            val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                            var horizontal = false
                            while (true) {
                                val event = awaitPointerEvent(PointerEventPass.Initial)
                                val change = event.changes.firstOrNull { it.id == down.id } ?: break
                                if (change.isConsumed || event.changes.count { it.pressed } > 1) break
                                val delta = change.position - down.position
                                if (!horizontal && abs(delta.x) > viewConfiguration.touchSlop && abs(delta.x) >= abs(delta.y) * 1.3f) {
                                    horizontal = true
                                }
                                if (horizontal) change.consume()
                                if (change.changedToUpIgnoreConsumed() || !change.pressed) {
                                    if (horizontal && abs(delta.x) >= minDx && abs(delta.x) >= abs(delta.y) * 1.3f) {
                                        haptics.light()
                                        onSelectPowerTab(if (isDorm) HomePowerTab.AIRCON else HomePowerTab.DORM)
                                    }
                                    break
                                }
                            }
                        }
                    }
                } else Modifier
            )
            .padding(start = 16.dp, end = 16.dp, top = 15.dp, bottom = 14.dp),
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            // ── .power-head ───────────────────────────────────────────
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                if (hasDormSupport) {
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(CCRadius.Full))
                            .background(if (dark) CCDarkColor.Chip else CCColor.Chip)
                            .padding(3.dp),
                        horizontalArrangement = Arrangement.spacedBy(2.dp),
                    ) {
                        PowerSegButton(
                            label = "空调电",
                            icon = CCIcons.Air,
                            active = !isDorm,
                            dark = dark,
                            showLowDot = isDorm && airconLow,
                            onClick = {
                                haptics.light()
                                onSelectPowerTab(HomePowerTab.AIRCON)
                            },
                        )
                        PowerSegButton(
                            label = "照明电",
                            icon = CCIcons.Bolt,
                            active = isDorm,
                            dark = dark,
                            showLowDot = !isDorm && dormLow,
                            onClick = {
                                haptics.light()
                                onSelectPowerTab(HomePowerTab.DORM)
                            },
                        )
                    }
                } else {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(7.dp),
                    ) {
                        Icon(
                            imageVector = CCIcons.Air,
                            contentDescription = null,
                            tint = CCThemeColor.hueTeal,
                            modifier = Modifier.size(17.dp),
                        )
                        Text(
                            text = "空调电量",
                            color = ink,
                            fontSize = 14.5.sp,
                            fontWeight = FontWeight.SemiBold,
                        )
                    }
                }
                Spacer(Modifier.weight(1f))
                Text(
                    text = reading?.room ?: (if (isDorm) dormRoomLabel else airconRoomLabel) ?: "未绑定宿舍",
                    color = grey,
                    fontSize = 13.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.clickablePressable {
                        haptics.light()
                        onBind()
                    },
                )
            }

            // ── .power-body-btn（整卡主体可点）──────────────────────────
            val boundPower = if (isDorm) dormRoomLabel != null else airconRoomLabel != null
            val activeHint = if (isDorm) dormPowerHint else airconPowerHint
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickablePressable {
                        haptics.light()
                        onBind()
                    },
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                if (reading != null) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.Bottom,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Text(
                            text = formatKwh(reading.value),
                            color = ink,
                            fontSize = 52.sp,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = (-1.5).sp,
                            lineHeight = 53.sp,
                            style = TextStyle(fontFeatureSettings = "tnum"),
                        )
                        Text(
                            text = reading.unit,
                            color = grey,
                            fontSize = 16.sp,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.padding(bottom = 7.dp),
                        )
                        if (low) {
                            Spacer(Modifier.weight(1f))
                            Text(
                                text = "电量偏低",
                                color = if (dark) CCDarkColor.HueRose else CCColor.HueRoseText,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier
                                    .align(Alignment.CenterVertically)
                                    .clip(RoundedCornerShape(CCRadius.Full))
                                    .background(if (dark) Color(0x2EF2838C) else Color(0x24EC6F78))
                                    .padding(horizontal = 10.dp, vertical = 4.dp),
                            )
                        }
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        FlowRow(
                            modifier = Modifier.weight(1f),
                            horizontalArrangement = Arrangement.spacedBy(14.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            Text(
                                text = if (isDorm) "照明/插座电表" else "空调专用电表",
                                color = grey,
                                fontSize = 12.5.sp,
                            )
                            reading.balanceYuan?.let { balance ->
                                Text(
                                    text = "余额 ¥${formatKwh(balance)}",
                                    color = grey,
                                    fontSize = 12.5.sp,
                                    style = TextStyle(fontFeatureSettings = "tnum"),
                                )
                            }
                            reading.usedKwh?.let { used ->
                                Text(
                                    text = "已用 ${formatKwh(used)} 度",
                                    color = grey,
                                    fontSize = 12.5.sp,
                                    style = TextStyle(fontFeatureSettings = "tnum"),
                                )
                            }
                            if (reading.syncText.isNotEmpty()) {
                                Text(
                                    text = reading.syncText,
                                    color = grey,
                                    fontSize = 12.5.sp,
                                )
                            }
                        }
                        if (hasDormSupport) {
                            PowerDots(isDorm = isDorm, ink = ink, faint = faint)
                        }
                    }
                } else if (boundPower) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.Bottom,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(2.dp),
                        ) {
                            Text(
                                text = activeHint ?: "暂无读数",
                                color = ink,
                                fontSize = 15.sp,
                                fontWeight = FontWeight.SemiBold,
                            )
                            Text(
                                text = if (isDorm) "照明/插座电表 · 刷新重试或点此检查绑定"
                                else "刷新重试，或点此检查宿舍绑定",
                                color = grey,
                                fontSize = 12.5.sp,
                            )
                        }
                        if (hasDormSupport) {
                            PowerDots(isDorm = isDorm, ink = ink, faint = faint)
                        }
                    }
                } else {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(
                            text = if (isDorm) "绑定宿舍照明/插座电表（乾园/西苑/嘉园/菁园）"
                            else "绑定空调专用电表（与照明电分开计费）",
                            color = ink,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.weight(1f),
                        )
                        Icon(
                            imageVector = CCIcons.Arrow,
                            contentDescription = null,
                            tint = faint,
                            modifier = Modifier.size(15.dp),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun PowerDots(
    isDorm: Boolean,
    ink: Color,
    faint: Color,
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        listOf(!isDorm, isDorm).forEach { active ->
            val w by animateDpAsState(
                targetValue = if (active) 12.dp else 5.dp,
                animationSpec = tween(durationMillis = 180),
                label = "power-dot-w",
            )
            val color by animateColorAsState(
                targetValue = if (active) ink.copy(alpha = 0.75f) else faint.copy(alpha = 0.55f),
                animationSpec = tween(durationMillis = 180),
                label = "power-dot-c",
            )
            Box(
                modifier = Modifier
                    .width(w)
                    .height(5.dp)
                    .clip(RoundedCornerShape(CCRadius.Full))
                    .background(color),
            )
        }
    }
}

@Composable
private fun PowerSegButton(
    label: String,
    icon: ImageVector,
    active: Boolean,
    dark: Boolean,
    showLowDot: Boolean,
    onClick: () -> Unit,
) {
    val ink = if (dark) CCDarkColor.Ink else CCColor.Ink
    val grey = if (dark) CCDarkColor.Grey else CCColor.Grey
    val card = if (dark) CCDarkColor.Card else CCColor.Card
    val bg by animateColorAsState(
        targetValue = if (active) card else Color.Transparent,
        animationSpec = tween(durationMillis = 180),
        label = "seg-bg",
    )
    val iconTint by animateColorAsState(
        targetValue = if (active) CCThemeColor.hueTeal else grey,
        animationSpec = tween(durationMillis = 180),
        label = "seg-icon",
    )
    val textColor by animateColorAsState(
        targetValue = if (active) ink else grey,
        animationSpec = tween(durationMillis = 180),
        label = "seg-text",
    )
    val shape = RoundedCornerShape(CCRadius.Full)
    Row(
        modifier = Modifier
            .then(
                if (active && !dark) {
                    Modifier.shadow(
                        elevation = 1.dp,
                        shape = shape,
                        ambientColor = CCShadow.VioletGrey.copy(alpha = 0.08f),
                        spotColor = CCShadow.VioletGrey.copy(alpha = 0.08f),
                    )
                } else Modifier
            )
            .clip(shape)
            .background(bg)
            .clickablePressable(onClick = onClick)
            .padding(horizontal = 11.dp, vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = iconTint,
            modifier = Modifier.size(13.dp),
        )
        Text(
            text = label,
            color = textColor,
            fontSize = 12.5.sp,
            fontWeight = FontWeight.SemiBold,
        )
        if (showLowDot) {
            Box(
                modifier = Modifier
                    .size(6.dp)
                    .clip(CircleShape)
                    .background(if (dark) CCDarkColor.HueRose else CCColor.HueRose),
            )
        }
    }
}

/** 数字格式化：最多保留 2 位小数并去掉末尾多余 0（26.50 → "26.5"，100.00 → "100"）。 */
private fun formatKwh(v: Double): String =
    String.format(Locale.US, "%.2f", v).trimEnd('0').trimEnd('.')

// ══════════════════════════════════════════════════════════════════════════
//  tiles
// ══════════════════════════════════════════════════════════════════════════

/**
 * 充电桩 tile —— `Home.tsx:1500-1522` + `app.css:305-317`。
 *
 * **这是全站唯一接真实业务数据的地方**：`free` / `total` 来自我们的
 * `/api/v1/stations`。
 *
 * 进度条口径：`Home.tsx:1519` 的 `chargerPct = Math.round(free / total * 100)`，
 * 是**空闲占比**，与「17 / 40 空闲」的数字同口径。
 */
@Composable
private fun ChargerTile(
    free: Int?,
    total: Int?,
    stale: Boolean,
    localCache: Boolean,
    loading: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val dark = LocalIsDark.current
    val haptics = LocalHaptics.current
    val ink = if (dark) CCDarkColor.Ink else CCColor.Ink
    val grey = if (dark) CCDarkColor.Grey else CCColor.Grey
    val tileShape = RoundedCornerShape(CCRadius.Tile)
    val animatedRatio by animateFloatAsState(
        targetValue = if (total != null && free != null && total > 0) (free.toFloat() / total).coerceIn(0f, 1f) else 0f,
        animationSpec = tween(durationMillis = 300),
        label = "charger-tile-bar",
    )

    Box(
        modifier = modifier
            .then(
                if (dark) Modifier else Modifier.shadow(
                    elevation = CCShadow.CardElevation,
                    shape = tileShape,
                    ambientColor = CCShadow.VioletGrey.copy(alpha = CCShadow.CardAlpha),
                    spotColor = CCShadow.VioletGrey.copy(alpha = CCShadow.CardAlpha),
                )
            )
            .clip(tileShape)
            .background(if (dark) CCDarkColor.Card else CCColor.Card)
            .clickablePressable {
                haptics.light()
                onClick()
            },
    ) {
        Column(modifier = Modifier.padding(horizontal = 15.dp, vertical = 14.dp)) {
            Box(
                modifier = Modifier
                    .size(36.dp)
                    .clip(RoundedCornerShape(CCRadius.Thumb))
                    .background(CCThemeColor.hueTealTint),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = CCIcons.Bolt,
                    contentDescription = null,
                    tint = CCThemeColor.hueTeal,
                    modifier = Modifier.size(18.dp),
                )
            }
            Spacer(Modifier.height(10.dp))
            Text(text = "充电桩 · 开元", color = grey, fontSize = 12.5.sp)
            Spacer(Modifier.height(4.dp))

            if (free != null && total != null) {
                Row(verticalAlignment = Alignment.Bottom) {
                    Text(
                        text = "$free",
                        color = ink,
                        fontSize = 26.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = (-0.5).sp,
                        lineHeight = 31.sp,
                        style = TextStyle(fontFeatureSettings = "tnum"),
                    )
                    Text(
                        text = " / $total 空闲",
                        color = grey,
                        fontSize = 12.sp,
                        modifier = Modifier.padding(bottom = 3.dp, start = 4.dp),
                        style = TextStyle(fontFeatureSettings = "tnum"),
                    )
                }
                Spacer(Modifier.height(6.dp))
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(6.dp)
                        .clip(RoundedCornerShape(CCRadius.Full))
                        .background(if (dark) CCDarkColor.Chip else CCColor.Chip),
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(animatedRatio)
                            .height(6.dp)
                            .clip(RoundedCornerShape(CCRadius.Full))
                            .background(CCThemeColor.hueTeal),
                    )
                }
            } else {
                Text(
                    text = if (loading) "读取中…" else "等待读取",
                    color = grey,
                    fontSize = 12.sp,
                )
            }

            val note = chargerTileNote(localCache, stale)
            if (note != null) {
                Spacer(Modifier.height(4.dp))
                Text(text = note, color = grey, fontSize = 11.5.sp)
            }
        }
    }
}

/**
 * 充电桩 tile 的缓存提示文案（`Home.tsx:1725-1729`）：
 * - 本机离线快照 → 「本地缓存」（优先级最高）
 * - 服务端返回 stale → 「服务端缓存」
 * - 其余 → null（不渲染 `.tile-note`）
 *
 * 抽成纯函数是为了让「本地优先于服务端」这条口径能在 JVM 上直接断言 ——
 * 两态叠加时写反会让用户以为「服务端还有更新」，实际看到的是旧快照。
 */
internal fun chargerTileNote(localCache: Boolean, stale: Boolean): String? = when {
    localCache -> "本地缓存"
    stale -> "服务端缓存"
    else -> null
}

/**
 * 校园卡余额 tile —— `Home.tsx:1525-1533`，二期占位。
 *
 * 图标底是 `.tile-icon.hue-apricot`（`app.css:311`）。
 */
@Composable
private fun CardTile(
    balance: String?,
    syncText: String?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val dark = LocalIsDark.current
    val haptics = LocalHaptics.current
    val ink = if (dark) CCDarkColor.Ink else CCColor.Ink
    val grey = if (dark) CCDarkColor.Grey else CCColor.Grey
    val tileShape = RoundedCornerShape(CCRadius.Tile)

    Box(
        modifier = modifier
            .then(
                if (dark) Modifier else Modifier.shadow(
                    elevation = CCShadow.CardElevation,
                    shape = tileShape,
                    ambientColor = CCShadow.VioletGrey.copy(alpha = CCShadow.CardAlpha),
                    spotColor = CCShadow.VioletGrey.copy(alpha = CCShadow.CardAlpha),
                )
            )
            .clip(tileShape)
            .background(if (dark) CCDarkColor.Card else CCColor.Card)
            .clickablePressable {
                haptics.light()
                onClick()
            },
    ) {
        Column(modifier = Modifier.padding(horizontal = 15.dp, vertical = 14.dp)) {
            Box(
                modifier = Modifier
                    .size(36.dp)
                    .clip(RoundedCornerShape(CCRadius.Thumb))
                    .background(if (dark) Color(0x29F2B45A) else CCColor.HueApricotTint),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = CCIcons.Card,
                    contentDescription = null,
                    tint = CCThemeColor.hueApricot,
                    modifier = Modifier.size(18.dp),
                )
            }
            Spacer(Modifier.height(10.dp))
            Text(text = "校园卡余额", color = grey, fontSize = 12.5.sp)
            Spacer(Modifier.height(4.dp))
            if (balance != null) {
                Text(
                    text = "¥$balance",
                    color = ink,
                    fontSize = 26.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = (-0.5).sp,
                    lineHeight = 31.sp,
                    style = TextStyle(fontFeatureSettings = "tnum"),
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    text = syncText ?: "尚未同步",
                    color = grey,
                    fontSize = 11.5.sp,
                )
            } else {
                Text(text = "尚未同步", color = grey, fontSize = 12.sp)
            }
        }
    }
}

// ══════════════════════════════════════════════════════════════════════════
//  引导卡
// ══════════════════════════════════════════════════════════════════════════

/** 引导卡色调 —— `.tile-icon.hue-blue` / `.hue-teal` / `.hue-indigo`。 */
private enum class GuideTone { Blue, Teal, Indigo }

/**
 * 横向引导卡 —— `.notice-card.home-guide-card`（`app.css:319-323`）。
 *
 * ```
 * .notice-card { display:flex; align-items:center; gap:12px; padding:14px 16px;
 *                background: var(--ik-card); border-radius: var(--ik-radius-tile);
 *                box-shadow: var(--ik-shadow-card); }
 * .notice-copy b { font-size:14px; }
 * .notice-copy small { 12px, grey, 单行省略 }
 * ```
 */
@Composable
private fun GuideCard(
    title: String,
    subtitle: String,
    icon: ImageVector,
    tone: GuideTone,
    onClick: () -> Unit,
) {
    val dark = LocalIsDark.current
    val haptics = LocalHaptics.current
    val ink = if (dark) CCDarkColor.Ink else CCColor.Ink
    val grey = if (dark) CCDarkColor.Grey else CCColor.Grey
    val tileShape = RoundedCornerShape(CCRadius.Tile)
    val (bg, fg) = when (tone) {
        GuideTone.Blue -> CCThemeColor.hueBlueTint to CCThemeColor.hueBlue
        GuideTone.Teal -> CCThemeColor.hueTealTint to CCThemeColor.hueTeal
        // 参考端的 hue-indigo 卡使用 .tile-icon 的默认底色和文字色。
        GuideTone.Indigo -> (if (dark) CCDarkColor.Chip else CCColor.Chip) to ink
    }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .then(
                if (dark) Modifier else Modifier.shadow(
                    elevation = CCShadow.CardElevation,
                    shape = tileShape,
                    ambientColor = CCShadow.VioletGrey.copy(alpha = CCShadow.CardAlpha),
                    spotColor = CCShadow.VioletGrey.copy(alpha = CCShadow.CardAlpha),
                )
            )
            .clip(tileShape)
            .background(if (dark) CCDarkColor.Card else CCColor.Card)
            .clickablePressable {
                haptics.light()
                onClick()
            },
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(36.dp)
                    .clip(RoundedCornerShape(CCRadius.Thumb))
                    .background(bg),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = fg,
                    modifier = Modifier.size(18.dp),
                )
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    color = ink,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.SemiBold,
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    text = subtitle,
                    color = grey,
                    fontSize = 12.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Icon(
                imageVector = CCIcons.Arrow,
                contentDescription = null,
                tint = if (dark) CCDarkColor.Faint else CCColor.Faint,
                modifier = Modifier.size(15.dp),
            )
        }
    }
}
