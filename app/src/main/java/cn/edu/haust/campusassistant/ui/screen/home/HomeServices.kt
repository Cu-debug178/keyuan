package cn.edu.haust.campusassistant.ui.screen.home

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import cn.edu.haust.campusassistant.core.design.component.CCCard
import cn.edu.haust.campusassistant.core.design.component.CCSectionRow
import cn.edu.haust.campusassistant.core.design.component.clickablePressable
import cn.edu.haust.campusassistant.core.design.icon.CCIcons
import cn.edu.haust.campusassistant.core.design.theme.LocalIsDark
import cn.edu.haust.campusassistant.core.design.token.CCColor
import cn.edu.haust.campusassistant.core.design.token.CCDarkColor
import cn.edu.haust.campusassistant.core.design.token.CCThemeColor
import cn.edu.haust.campusassistant.core.design.token.CCFontSize
import cn.edu.haust.campusassistant.core.design.token.CCRadius
import cn.edu.haust.campusassistant.core.design.token.CCShadow
import cn.edu.haust.campusassistant.core.design.token.CCSpace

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
@Composable
private fun PowerCard(
    powerTab: HomePowerTab,
    onSelectPowerTab: (HomePowerTab) -> Unit,
    hasDormSupport: Boolean,
    aircon: HomePowerReading?,
    dorm: HomePowerReading?,
    dormRoomLabel: String?,
    dormPowerHint: String?,
    onBind: () -> Unit,
) {
    val dark = LocalIsDark.current
    val isDorm = powerTab == HomePowerTab.DORM
    val reading = if (isDorm) dorm else aircon
    // 低电量阈值 30 度（`Home.tsx:74` 的 `LOW_KWH`，`remainingKwh <= 30`）
    val low = reading != null && reading.value <= 30.0

    // ── `.power.low` 的整卡配色（`1f4291d:app.css:198-214`）────────────────
    // gallery/06-campus-services.png 里空调卡（26.5 度 <= 30）就是这张橙红渐变卡：
    //   background: linear-gradient(140deg, var(--warn-from), var(--warn-to))
    //   color: #fff（继承到 .power-title / .power-main / .power-foot）
    //   .power-flag { background: rgba(0,0,0,.2) }
    // HEAD 的 `app.css:185` 把 `.power.low` 简化成白卡了；验收基准是 gallery，
    // 所以这里按 1f4291d 那一版实现，令牌登记在 Tokens.kt §9d。
    val isGradient = low
    val onCard = if (isGradient) Color.White else if (dark) CCDarkColor.Ink else CCColor.Ink
    val onCardSecondary = if (isGradient) {
        Color.White.copy(alpha = 0.92f)
    } else if (dark) CCDarkColor.Grey else CCColor.Grey

    val cardShape = RoundedCornerShape(CCRadius.Card)
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .then(
                if (isGradient) {
                    // `box-shadow: 0 10px 28px color-mix(in srgb, var(--warn-from) 28%, transparent)`
                    Modifier.shadow(
                        elevation = 10.dp,
                        shape = cardShape,
                        ambientColor = CCColor.WarnTint.copy(alpha = 0.28f),
                        spotColor = CCColor.WarnTint.copy(alpha = 0.28f),
                    )
                } else if (dark) {
                    Modifier
                } else {
                    Modifier.shadow(
                        elevation = CCShadow.CardElevation,
                        shape = cardShape,
                        ambientColor = CCShadow.VioletGrey.copy(alpha = CCShadow.CardAlpha),
                        spotColor = CCShadow.VioletGrey.copy(alpha = CCShadow.CardAlpha),
                    )
                }
            )
            .clip(cardShape)
            .background(
                if (isGradient) {
                    // `linear-gradient(140deg, var(--warn-from), var(--warn-to))`
                    // 140deg 在 CSS 里约等于「左上 → 右下偏下」；Compose 用默认的
                    // 从上到下的线性渐变再叠加 30° 的横向偏移已经很接近，这里直接用
                    // 对角端点（0,0）→（1,1），与 CSS 的视觉走向一致。
                    Brush.linearGradient(
                        colors = listOf(CCColor.WarnFrom, CCColor.WarnTo),
                    )
                } else if (dark) {
                    Brush.linearGradient(listOf(CCDarkColor.Card, CCDarkColor.Card))
                } else {
                    Brush.linearGradient(listOf(CCColor.Card, CCColor.Card))
                }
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
                    // `.power-seg`：chip 底胶囊，选中项白底（渐变卡上的取值见
                    // `1f4291d:app.css:270-282`：底 rgba(255,255,255,.18)，选中白底 + ink 字）
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(CCRadius.Full))
                            .background(
                                if (isGradient) Color.White.copy(alpha = 0.18f)
                                else if (dark) CCDarkColor.Chip else CCColor.Chip
                            )
                            .padding(3.dp),
                        horizontalArrangement = Arrangement.spacedBy(2.dp),
                    ) {
                        PowerSegButton(
                            label = "空调",
                            icon = CCIcons.Air,
                            active = !isDorm,
                            dark = dark,
                            onGradient = isGradient,
                            onClick = { onSelectPowerTab(HomePowerTab.AIRCON) },
                        )
                        PowerSegButton(
                            label = "宿舍",
                            icon = CCIcons.Bolt,
                            active = isDorm,
                            dark = dark,
                            onGradient = isGradient,
                            onClick = { onSelectPowerTab(HomePowerTab.DORM) },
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
                            tint = if (isGradient) Color.White else CCThemeColor.hueTeal,
                            modifier = Modifier.size(17.dp),
                        )
                        Text(
                            text = "空调电量",
                            color = onCard,
                            fontSize = 14.5.sp,
                            fontWeight = FontWeight.SemiBold,
                        )
                    }
                }
                Spacer(Modifier.weight(1f))
                // `.power-room`：13sp，渐变卡上 opacity .92
                Text(
                    text = reading?.room ?: (if (isDorm) dormRoomLabel else null) ?: "未绑定宿舍",
                    color = onCardSecondary,
                    fontSize = 13.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.clickablePressable(onClick = onBind),
                )
            }

            // ── .power-body ───────────────────────────────────────────
            if (reading == null) {
                // `.power-cta`：15sp/600 ink，右箭头 faint
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickablePressable(onClick = onBind)
                        .padding(vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        text = when {
                            !isDorm -> "在「我i科大」查看空调电量"
                            dormRoomLabel == null -> "绑定宿舍，随时查看剩余照明电量"
                            else -> dormPowerHint ?: "已绑定宿舍 · 刷新电量"
                        },
                        color = onCard,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.weight(1f),
                    )
                    Icon(
                        imageVector = CCIcons.Arrow,
                        contentDescription = null,
                        tint = onCardSecondary,
                        modifier = Modifier.size(15.dp),
                    )
                }
            } else {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    // `.power-main`：gallery 版 64sp/700/−2px 大数字 + 18sp 单位 + 可选 flag
                    // （`1f4291d:app.css:224-226`；HEAD 已缩到 52/16，按 gallery 还原）
                    Row(
                        verticalAlignment = Alignment.Bottom,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Text(
                            text = formatKwh(reading.value),
                            color = onCard,
                            fontSize = 64.sp,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = (-2).sp,
                            lineHeight = 65.sp,
                        )
                        Text(
                            text = reading.unit,
                            color = onCardSecondary,
                            fontSize = 18.sp,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.padding(bottom = 8.dp),
                        )
                        if (low) {
                            Spacer(Modifier.weight(1f))
                            // `.power-flag { background: rgba(0,0,0,.2); color: inherit }`
                            // —— 渐变卡上是**黑半透明**胶囊 + 白字，不是玫瑰浅底
                            Text(
                                text = "电量偏低",
                                color = onCard,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier
                                    .align(Alignment.CenterVertically)
                                    .clip(RoundedCornerShape(CCRadius.Full))
                                    .background(
                                        if (isGradient) CCColor.FpBadgeInk
                                        else if (dark) CCDarkColor.Chip else CCColor.RoseTint
                                    )
                                    .padding(horizontal = 10.dp, vertical = 4.dp),
                            )
                        }
                    }
                    // `.power-foot`：12.5sp grey，**同一行多个 span**（`Home.tsx:1450-1462`）
                    //   空调：余额 ¥{balanceYuan} · {electricNote}
                    //   宿舍：累计已用 {usedKwh} 度 · {dormNote}
                    // 两个 span 都是 `!= null` / 非空才渲染，缺一个时另一个顶上来。
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        // 空调余额（`Home.tsx:1479`）—— null 时不渲染
                        reading.balanceYuan?.let { balance ->
                            Text(
                                text = "余额 ¥${formatKwh(balance)}",
                                color = onCardSecondary,
                                fontSize = 12.5.sp,
                            )
                        }
                        // 宿舍累计已用（`Home.tsx:1451`）—— null 时不渲染
                        reading.usedKwh?.let { used ->
                            Text(
                                text = "累计已用 ${formatKwh(used)} 度",
                                color = onCardSecondary,
                                fontSize = 12.5.sp,
                            )
                        }
                        // 新鲜度 / 失败文案（`electricNote` / `dormNote`）—— 空串时不渲染
                        if (reading.syncText.isNotEmpty()) {
                            Text(
                                text = reading.syncText,
                                color = onCardSecondary,
                                fontSize = 12.5.sp,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PowerSegButton(
    label: String,
    icon: ImageVector,
    active: Boolean,
    dark: Boolean,
    onGradient: Boolean,
    onClick: () -> Unit,
) {
    val ink = if (dark) CCDarkColor.Ink else CCColor.Ink
    val grey = if (dark) CCDarkColor.Grey else CCColor.Grey
    // 渐变卡上的分段（`1f4291d:app.css:270-282`）：
    //   底 rgba(255,255,255,.18)，未选中项继承白色，选中项白底 + `--ik-ink` 字
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(CCRadius.Full))
            .then(
                if (active) {
                    Modifier.background(
                        if (onGradient) Color.White
                        else if (dark) CCDarkColor.Card else CCColor.Card
                    )
                } else Modifier
            )
            .clickablePressable(onClick = onClick)
            .padding(horizontal = 11.dp, vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = when {
                onGradient && active -> CCColor.Ink      // 白底胶囊上必须用深色图标
                onGradient -> Color.White
                active -> CCThemeColor.hueTeal
                else -> grey
            },
            modifier = Modifier.size(13.dp),
        )
        Text(
            text = label,
            color = when {
                onGradient && active -> CCColor.Ink
                onGradient -> Color.White
                active -> ink
                else -> grey
            },
            fontSize = 12.5.sp,
            fontWeight = FontWeight.SemiBold,
        )
    }
}

/** 数字格式化：整数不显示小数点，26.5 → "26.5"，100.0 → "100"。 */
private fun formatKwh(v: Double): String =
    if (v == v.toLong().toDouble()) v.toLong().toString() else String.format("%.1f", v)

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
    val ink = if (dark) CCDarkColor.Ink else CCColor.Ink
    val grey = if (dark) CCDarkColor.Grey else CCColor.Grey

    CCCard(modifier = modifier, onClick = onClick) {
        Column(modifier = Modifier.padding(horizontal = 15.dp, vertical = 14.dp)) {
            // gallery/06-campus-services.png：充电桩图标是**靛蓝浅底 + 靛蓝闪电**。
            // 参考站 HEAD（Home.tsx:1503）已改成 hue-teal，但 CONTRACT §13.5.2 的
            // 验收基准是截图，故按截图取值（差异见变更报告 D-04）。
            Box(
                modifier = Modifier
                    .size(36.dp)
                    .clip(RoundedCornerShape(CCRadius.Thumb))
                    .background(CCColor.HueIrisPale),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = CCIcons.Bolt,
                    contentDescription = null,
                    tint = CCColor.HueIrisIcon,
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
                    )
                    Text(
                        text = " / $total 空闲",
                        color = grey,
                        fontSize = 12.sp,
                        modifier = Modifier.padding(bottom = 3.dp, start = 4.dp),
                    )
                }
                Spacer(Modifier.height(6.dp))
                // `.bar`：6dp，chip 底，**绿色**填充（gallery 截图），宽度 = free/total
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(6.dp)
                        .clip(RoundedCornerShape(CCRadius.Full))
                        .background(if (dark) CCDarkColor.Chip else CCColor.Chip),
                ) {
                    val ratio = if (total > 0) free.toFloat() / total else 0f
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(ratio.coerceIn(0f, 1f))
                            .height(6.dp)
                            .clip(RoundedCornerShape(CCRadius.Full))
                            .background(CCColor.ChargerBarGreen),
                    )
                }
            } else {
                Text(
                    text = if (loading) "读取中…" else "等待读取",
                    color = grey,
                    fontSize = 12.sp,
                )
            }

            // `.tile-note`：缓存提示（叠加态，不是错误）。
            // 5f20d80（`Home.tsx:1725-1729`）区分两种来源，本地缓存优先。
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
    val ink = if (dark) CCDarkColor.Ink else CCColor.Ink
    val grey = if (dark) CCDarkColor.Grey else CCColor.Grey

    CCCard(modifier = modifier, onClick = onClick) {
        Column(modifier = Modifier.padding(horizontal = 15.dp, vertical = 14.dp)) {
            // gallery/06-campus-services.png：校园卡图标同样是**靛蓝浅底 + 靛蓝卡形**。
            // 参考站 HEAD（Home.tsx:1526）是 `tile-icon hue-apricot`（橙黄），与截图不符；
            // 按 CONTRACT §13.5.2「以 gallery 截图为准」取靛蓝（差异见变更报告 D-04）。
            Box(
                modifier = Modifier
                    .size(36.dp)
                    .clip(RoundedCornerShape(CCRadius.Thumb))
                    .background(CCColor.HueIrisPale),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = CCIcons.Card,
                    contentDescription = null,
                    tint = CCColor.HueIrisIcon,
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
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    // cardSyncText 在模型里已含「同步于」前缀（见 HomeModels 的 KDoc），这里不再重复拼
                    text = syncText ?: "尚未同步",
                    color = grey,
                    fontSize = 11.5.sp,
                )
            } else {
                Text(text = "待同步", color = grey, fontSize = 12.sp)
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
    val ink = if (dark) CCDarkColor.Ink else CCColor.Ink
    val grey = if (dark) CCDarkColor.Grey else CCColor.Grey
    val (bg, fg) = when (tone) {
        GuideTone.Blue -> CCThemeColor.hueBlueTint to CCThemeColor.hueBlue
        GuideTone.Teal -> CCThemeColor.hueTealTint to CCThemeColor.hueTeal
        // 参考端 `Home.tsx:1831` 用了 `hue-indigo`，但 app.css 未定义该 class；
        // 按设计令牌的靛蓝（iris）实现（差异登记 D-06）。
        GuideTone.Indigo -> CCThemeColor.irisTint to CCThemeColor.iris
    }

    CCCard(modifier = Modifier.fillMaxWidth(), onClick = onClick) {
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
