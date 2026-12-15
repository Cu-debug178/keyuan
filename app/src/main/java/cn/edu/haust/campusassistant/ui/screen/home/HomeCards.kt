package cn.edu.haust.campusassistant.ui.screen.home

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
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
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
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
import cn.edu.haust.campusassistant.core.design.token.CCMotion
import cn.edu.haust.campusassistant.core.design.token.CCRadius
import cn.edu.haust.campusassistant.core.design.token.CCShadow

/* ==========================================================================
 *  首页抽屉第 6–8 段：考试倒计时 / 未读通知 / 今日课表
 *
 *  逐段翻译 `harmony/ref-kexiaomiao/apps/web/src/pages/Home.tsx:1237-1349`。
 *  每个函数顶部写明「对应哪几行 TSX + 哪几个 app.css 选择器」，
 *  改样式时回那两个文件核对，不要凭印象调数值。
 *
 *  ## 视觉基准（重要，不要以为是实现偏差）
 *  考试卡按 `docs/gallery/01-home.png` 的那一版 CSS 实现：
 *  浅粉底 + 4px 红竖条 + 右侧红字大数字。仓库 HEAD 的 `app.css:1379-1414`
 *  已把这张卡简化成纯白卡（去掉 ::before 与 urgent 渐变），但：
 *    · CONTRACT §13.5.2 第 2 批的验收基准是 `gallery/` 下的全部 png；
 *    · 负责人明确要求「逐字照搬截图」。
 *  两版 CSS 的差异与全部色值都登记在 `Tokens.kt §9c`（`ExamUrgent*`）；
 *  **本文件不写任何十六进制色值。**
 * ========================================================================== */

// ══════════════════════════════════════════════════════════════════════════
//  6. 考试倒计时卡 —— Home.tsx:1237-1261
// ══════════════════════════════════════════════════════════════════════════

/**
 * 考试倒计时卡 —— 对应 `Home.tsx:1238-1259` 的 `.exam-card`。
 *
 * ## TSX（`Home.tsx:1239-1259`）
 * ```
 * <button className={`exam-card${days <= 14 ? ' urgent' : ''}`} onClick={onExam}>
 *   <span className="exam-card-copy">
 *     <span className="exam-card-tag"><Icon name="cap" />考试倒计时</span>
 *     <b>{exam.ex.name}</b>
 *     <small>{[date, time, room].filter(Boolean).join(' · ') || '考场待公布'}</small>
 *   </span>
 *   <span className="exam-card-count">
 *     <strong>{Math.max(0, days)}</strong>
 *     <small>{days <= 0 ? '今天开考' : '天后'}</small>
 *   </span>
 * </button>
 * ```
 *
 * ## CSS（gallery 版 `app.css:834-869`；HEAD 简化版见 `:1379-1414`）
 * ```css
 * .exam-card { display:flex; align-items:center; justify-content:space-between;
 *              gap:16px; padding:16px 18px 16px 20px; border-radius:22px;
 *              background: var(--card); border:1px solid var(--line);
 *              box-shadow: var(--shadow); position:relative; overflow:hidden; }
 * .exam-card::before { content:""; position:absolute; left:0; top:0; bottom:0;
 *                      width:4px; background: var(--brand); }
 * .exam-card.urgent { background: linear-gradient(135deg,#fff6f5 0%,#ffffff 70%);
 *                     border-color:#f8d4cf; }
 * .exam-card.urgent::before { background:#e5484d; }
 * .exam-card-copy      { display:grid; gap:4px; flex:1; min-width:0; }
 * .exam-card-tag       { gap:5px; font-size:11px; font-weight:700; padding:3px 9px;
 *                        border-radius:99px; background:var(--tint); color:var(--brand); }
 * .exam-card-tag svg   { width:14px; height:14px; }
 * .exam-card.urgent .exam-card-tag { background:#ffe5e3; color:#cf2e33; }
 * .exam-card-copy b    { font-size:17px; line-height:1.35; color:var(--text); }
 * .exam-card-copy small{ font-size:12px; color:var(--muted); }
 * .exam-card-count     { display:flex; flex-direction:column; align-items:center;
 *                        min-width:68px; padding:10px 14px; border-radius:16px;
 *                        background:var(--tint); color:var(--brand); }
 * .exam-card.urgent .exam-card-count { background:#ffe5e3; color:#cf2e33; }
 * .exam-card-count strong { font-size:32px; line-height:1; font-weight:750;
 *                           letter-spacing:-1px; font-variant-numeric:tabular-nums; }
 * .exam-card-count small  { margin-top:3px; font-size:11px; font-weight:650;
 *                           color:inherit; opacity:.9; }
 * ```
 *
 * ## 颜色归属（不要改成业务状态色）
 * 这套玫瑰色属 kexiaomiao 自己的 `--ik-hue-rose` 体系（`#ec6f78` / `#e5484d`），
 * 与 CONTRACT §3.0.1 的 FAULT/CHARGING 业务状态色**不是一回事**。
 *
 * @param exam 考试数据。`daysLeft <= 14` 走 urgent（`Home.tsx:1240`）；
 *   `daysLeft <= 0` 时数字仍显示 `max(0, days)`，单位文案变「今天开考」（`:1256-1257`）。
 * @param onClick 整卡点击（`Home.tsx:1241` 的 `props.onExam`）
 */
@Composable
fun HomeExamCard(
    exam: HomeExam,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val dark = LocalIsDark.current
    // `Home.tsx:1240`：exam.days != null && exam.days <= 14 → ' urgent'
    val urgent = exam.daysLeft <= 14

    val cardShape = RoundedCornerShape(CCRadius.Card)

    // `.exam-card.urgent { background: linear-gradient(135deg, …) }`；非 urgent 是纯白卡
    val cardBrush = when {
        urgent && dark -> Brush.linearGradient(
            listOf(CCDarkColor.ExamUrgentGradientStart, CCDarkColor.Card),
        )
        urgent -> Brush.linearGradient(
            listOf(CCColor.ExamUrgentGradientStart, CCColor.Card),
        )
        dark -> Brush.linearGradient(listOf(CCDarkColor.Card, CCDarkColor.Card))
        else -> Brush.linearGradient(listOf(CCColor.Card, CCColor.Card))
    }
    // `.exam-card { border: 1px solid var(--line) }`；urgent 覆盖为 #f8d4cf
    val cardBorder = when {
        urgent && dark -> CCDarkColor.ExamUrgentBorder
        urgent -> CCColor.ExamUrgentBorder
        dark -> CCDarkColor.Hairline
        else -> CCColor.Hairline
    }
    // `.exam-card::before`：普通 = var(--brand)（iris），urgent = #e5484d
    val barColor = if (urgent) {
        if (dark) CCDarkColor.ExamUrgentBar else CCColor.ExamUrgentBar
    } else {
        CCThemeColor.iris
    }
    // `.exam-card-tag`：普通 = var(--tint)/var(--brand)；urgent = #ffe5e3/#cf2e33
    val tagBg = when {
        urgent && dark -> CCDarkColor.ExamUrgentTagBg
        urgent -> CCColor.ExamUrgentTagBg
        dark -> CCDarkColor.IrisTint
        else -> CCThemeColor.irisTint
    }
    val tagFg = when {
        urgent && dark -> CCDarkColor.ExamUrgentTagFg
        urgent -> CCColor.ExamUrgentTagFg
        dark -> CCDarkColor.Iris
        else -> CCThemeColor.iris
    }
    // `.exam-card-count`
    val countBg = when {
        urgent && dark -> CCDarkColor.ExamUrgentCountBg
        urgent -> CCColor.ExamUrgentCountBg
        dark -> CCDarkColor.IrisTint
        else -> CCThemeColor.irisTint
    }
    val countFg = when {
        urgent && dark -> CCDarkColor.ExamUrgentTagFg
        urgent -> CCColor.ExamUrgentTagFg
        dark -> CCDarkColor.Iris
        else -> CCThemeColor.iris
    }
    val ink = if (dark) CCDarkColor.Ink else CCColor.Ink
    val grey = if (dark) CCDarkColor.Grey else CCColor.Grey

    // `Home.tsx:1252`：[date, time, room].filter(Boolean).join(' · ') || '考场待公布'
    val meta = listOf(exam.timeRange, exam.room)
        .filter { it.isNotBlank() }
        .joinToString(" · ")
        .ifBlank { "考场待公布" }

    Box(
        modifier = modifier
            .fillMaxWidth()
            // CCCard 同参数：亮色紫灰柔光投影，深色无投影
            .then(
                if (dark) Modifier else Modifier.shadow(
                    elevation = CCShadow.CardElevation,
                    shape = cardShape,
                    ambientColor = CCShadow.VioletGrey.copy(alpha = CCShadow.CardAlpha),
                    spotColor = CCShadow.VioletGrey.copy(alpha = CCShadow.CardAlpha),
                )
            )
            .clip(cardShape)
            .background(cardBrush)
            .border(1.dp, cardBorder, cardShape)
            .semantics { contentDescription = "考试倒计时，${exam.name}" }
            .clickablePressable(targetScale = CCMotion.BUTTON_PRESS_SCALE, onClick = onClick),
    ) {
        // `height(IntrinsicSize.Min)` 挂在 Row 上，::before 竖条才能用 fillMaxHeight 撑满
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(IntrinsicSize.Min),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            // `.exam-card::before { left:0; width:4px; background:… }`
            Box(
                modifier = Modifier
                    .width(4.dp)
                    .fillMaxHeight()
                    .background(barColor),
            )

            // `.exam-card { padding:16px 18px 16px 20px }`，左侧 20 含 4px 竖条
            Row(
                modifier = Modifier
                    .weight(1f)
                    .padding(start = 16.dp, end = 18.dp, top = 16.dp, bottom = 16.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                // ── .exam-card-copy（gap 4） ──────────────────────────────
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    // .exam-card-tag：11px/700、padding 3/9、胶囊、gap 5、图标 14
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(CCRadius.Full))
                            .background(tagBg)
                            .padding(horizontal = 9.dp, vertical = 3.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                    ) {
                        Icon(
                            imageVector = CCIcons.Cap,
                            contentDescription = null,
                            tint = tagFg,
                            modifier = Modifier.size(14.dp),
                        )
                        Text(
                            text = "考试倒计时",
                            color = tagFg,
                            fontSize = CCFontSize.Micro,
                            fontWeight = FontWeight.Bold,
                        )
                    }
                    // .exam-card-copy b：17px / 1.35 / 650
                    Text(
                        text = exam.name,
                        color = ink,
                        fontSize = CCFontSize.HomeExamTitle,
                        fontWeight = FontWeight.SemiBold,
                        lineHeight = 23.sp,   // 17 * 1.35
                    )
                    // .exam-card-copy small：12px muted
                    Text(
                        text = meta,
                        color = grey,
                        fontSize = CCFontSize.SmallText,
                    )
                }

                // ── .exam-card-count（min-width 68 / padding 10·14 / radius 16）──
                Column(
                    modifier = Modifier
                        .widthIn(min = 68.dp)
                        .clip(RoundedCornerShape(CCRadius.ExamCount))
                        .background(countBg)
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    // strong：32px / 750 / −1 / line-height 1 / tabular-nums
                    Text(
                        text = exam.daysLeft.coerceAtLeast(0).toString(),
                        color = countFg,
                        fontSize = CCFontSize.HomeExamCount,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = (-1).sp,
                        lineHeight = 32.sp,
                    )
                    // small：margin-top 3 / 11px / 650 / opacity .9
                    Text(
                        text = if (exam.daysLeft <= 0) "今天开考" else "天后",
                        color = countFg.copy(alpha = 0.9f),
                        fontSize = CCFontSize.Micro,
                        fontWeight = FontWeight.SemiBold,
                        lineHeight = 14.sp,
                        modifier = Modifier.padding(top = 3.dp),
                    )
                }
            }
        }
    }
}

// ══════════════════════════════════════════════════════════════════════════
//  7. 未读通知卡 —— Home.tsx:1262-1299
// ══════════════════════════════════════════════════════════════════════════

/**
 * 未读校园通知卡 —— 对应 `Home.tsx:1263-1298` 的 `.home-notices`。
 *
 * ## TSX
 * ```
 * <section className="home-notices card [has-unread|all-read]">
 *   <div className="home-notices-head">
 *     <button className="home-notices-title" onClick={onOpenNotices}>
 *       <span className="tile-icon hue-blue">
 *         <Icon name="bell" />
 *         {noticeUnread ? <i className="badge">{noticeUnread > 99 ? '99+' : noticeUnread}</i> : null}
 *       </span>
 *       <b>校园通知</b>
 *       <span className="home-notices-pill[ unread]">{noticeUnread ? `${N} 条未读` : '已全部已读'}</span>
 *     </button>
 *     <button className="link" onClick={onOpenNotices}>全部 <Icon name="arrow" /></button>
 *   </div>
 *   <div className="home-notices-list">
 *     {unreadNotices.map(n => (
 *       <button className="home-notice-item" onClick={() => onOpenNotice(n)}>
 *         <i className="home-notice-dot" />
 *         <span className="home-notice-body">
 *           <b>{n.title}</b>
 *           <small>{n.sourceName} · {noticeDate(n)}</small>
 *         </span>
 *         <Icon name="arrow" />
 *       </button>
 *     ))}
 *   </div>
 * </section>
 * ```
 *
 * ## CSS（`app.css:305-323` + `:1435-1457`）
 * ```css
 * .home-notices { padding:14px 16px; display:grid; gap:10px; }
 * .home-notices.all-read { padding:12px 16px; gap:0; }
 * .home-notices-head { display:flex; align-items:center; justify-content:space-between; gap:10px; }
 * .home-notices-title { display:inline-flex; align-items:center; gap:10px; min-width:0; }
 * .home-notices-title b { font-size:15.5px; font-weight:600; color: var(--ik-ink); }
 * .home-notices .link { color: var(--ik-grey); font-weight:500; }   ← .link 本体 13px/gap 2/svg 15px
 * .home-notices-pill { font-size:11.5px/600; padding:2px 9px; border-radius:999px;
 *                      background: var(--ik-chip); color: var(--ik-grey); }
 * .home-notices-pill.unread { background: rgba(236,111,120,.14); color:#c84752; }
 * .home-notices-list { display:grid; border-top:1px solid var(--ik-hairline); margin-top:2px; }
 * .home-notice-item { display:flex; align-items:center; gap:10px; width:100%; padding:11px 0; }
 * .home-notice-item + .home-notice-item { border-top:1px solid var(--ik-hairline); }
 * .home-notice-item:last-child { padding-bottom:2px; }
 * .home-notice-item > svg { width:14px; color: var(--ik-faint); }
 * .home-notice-dot { width:7px; height:7px; border-radius:50%; background: var(--ik-hue-rose); }
 * .home-notice-body { display:grid; gap:2px; flex:1; min-width:0; }
 * .home-notice-body b { font-size:14.5px/600; line-height:1.4; color: var(--ik-ink);
 *                       overflow:hidden; text-overflow:ellipsis; white-space:nowrap; }
 * .home-notice-body small { font-size:12px; color: var(--ik-grey); }
 * .tile-icon { width:36px; height:36px; border-radius: var(--ik-radius-thumb); }
 * .tile-icon.hue-blue { background: rgba(92,130,192,.14); color: var(--ik-hue-blue); }
 * .tile-icon svg { width:18px; height:18px; }
 * .badge { position:absolute; top:-5px; right:-6px; min-width:18px; height:18px;
 *          padding:0 5px; border-radius:999px; background: var(--ik-hue-rose);
 *          color:#fff; font-size:10px; font-weight:700; }
 * ```
 *
 * ## 深色
 * 参考站没有为 `.home-notices` 写专门的深色规则，全部继承 `--ik-card` /
 * `--ik-ink` / `--ik-chip` 等变量，所以这里也只换变量。
 *
 * @param unreadCount 未读总数（`Home.tsx:1269` 的 `.badge`，>99 显示「99+」）。
 *   为 0 时卡片走 `all-read` 分支：标题区变「已全部已读」，不渲染列表。
 * @param notices 首页只渲染未读明细。参考站在 `App.tsx:1119-1125` 已按日期倒序
 *   `slice(0,3)`；本函数再 `take(3)` 兜底。
 * @param onOpenAll 标题区与「全部 ›」共用（`Home.tsx:1266`、`:1276` 都是 `onOpenNotices`）
 * @param onOpenNotice 单条通知点击（`Home.tsx:1286` 的 `onOpenNotice(n)`）
 */
@Composable
fun HomeNoticeCard(
    unreadCount: Int,
    notices: List<HomeNotice>,
    onOpenAll: () -> Unit,
    onOpenNotice: (HomeNotice) -> Unit,
    modifier: Modifier = Modifier,
) {
    val dark = LocalIsDark.current
    val ink = if (dark) CCDarkColor.Ink else CCColor.Ink
    val grey = if (dark) CCDarkColor.Grey else CCColor.Grey
    val faint = if (dark) CCDarkColor.Faint else CCColor.Faint
    val hairline = if (dark) CCDarkColor.Hairline else CCColor.Hairline
    val chip = if (dark) CCDarkColor.Chip else CCColor.Chip
    // `.home-notices-pill.unread { background: rgba(236,111,120,.14); color:#c84752 }`
    // 深色覆写：background rgba(242,131,140,.18) / color var(--ik-hue-rose)
    val roseTint = if (dark) CCDarkColor.HueRoseTint else CCColor.RoseTint
    val roseText = if (dark) CCDarkColor.HueRose else CCColor.RoseInk
    val hasUnread = unreadCount > 0
    val shown = notices.take(3)

    CCCard(modifier = modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                // `.home-notices { padding:14px 16px }`；`.all-read { padding:12px 16px }`
                .padding(
                    horizontal = 16.dp,
                    vertical = if (hasUnread) 14.dp else 12.dp,
                ),
            // `.home-notices { gap:10px }`；`.all-read { gap:0 }`
            verticalArrangement = Arrangement.spacedBy(if (hasUnread) 10.dp else 0.dp),
        ) {
            // ── .home-notices-head ─────────────────────────────────────
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .clickablePressable(onClick = onOpenAll)
                        .padding(vertical = 2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    // `.tile-icon.hue-blue` + `.badge`
                    Box {
                        Box(
                            modifier = Modifier
                                .size(36.dp)
                                .clip(RoundedCornerShape(CCRadius.Thumb))
                                .background(CCThemeColor.hueBlueTint),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = CCIcons.Bell,
                                contentDescription = null,
                                tint = CCThemeColor.hueBlue,
                                modifier = Modifier.size(18.dp),
                            )
                        }
                        if (hasUnread) {
                            // `.badge { top:-5px; right:-6px; min-width:18px; height:18px;
                            //           padding:0 5px; radius 999; bg hue-rose; 10px/700 白 }`
                            Box(
                                modifier = Modifier
                                    .align(Alignment.TopEnd)
                                    .offset(x = 6.dp, y = (-5).dp)
                                    .widthIn(min = 18.dp)
                                    .heightIn(min = 18.dp)
                                    .clip(RoundedCornerShape(CCRadius.Full))
                                    .background(if (dark) CCDarkColor.HueRose else CCColor.HueRose)
                                    .padding(horizontal = 5.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(
                                    text = if (unreadCount > 99) "99+" else unreadCount.toString(),
                                    color = Color.White,
                                    fontSize = CCFontSize.HomeBadge,
                                    fontWeight = FontWeight.Bold,
                                    lineHeight = 12.sp,
                                )
                            }
                        }
                    }
                    Text(
                        text = "校园通知",
                        color = ink,
                        fontSize = CCFontSize.HomeNoticeHeading,
                        fontWeight = FontWeight.SemiBold,
                    )
                    // `.home-notices-pill`：11.5 / 600、padding 2/9、999
                    Text(
                        text = if (hasUnread) "$unreadCount 条未读" else "已全部已读",
                        color = if (hasUnread) roseText else grey,
                        fontSize = CCFontSize.MicroSmall,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier
                            .clip(RoundedCornerShape(CCRadius.Full))
                            .background(if (hasUnread) roseTint else chip)
                            .padding(horizontal = 9.dp, vertical = 2.dp),
                    )
                }

                // `.link`：13px/500 grey、gap 2、箭头 15px
                Row(
                    modifier = Modifier
                        .clickablePressable(onClick = onOpenAll)
                        .padding(horizontal = 2.dp, vertical = 2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    Text(
                        text = "全部",
                        color = grey,
                        fontSize = CCFontSize.Note,
                        fontWeight = FontWeight.Medium,
                    )
                    Icon(
                        imageVector = CCIcons.Arrow,
                        contentDescription = null,
                        tint = faint,
                        modifier = Modifier.size(15.dp),
                    )
                }
            }

            // ── .home-notices-list（grid gap 10 + margin-top 2 + border-top）──
            if (hasUnread && shown.isNotEmpty()) {
                // `.home-notices` 的 grid gap 10 已在上一行 Row 后生效（spacedBy）；
                // 这里补 `.home-notices-list { margin-top: 2px; border-top: 1px }`
                Box(
                    Modifier
                        .fillMaxWidth()
                        .padding(top = 2.dp)
                        .height(1.dp)
                        .background(hairline),
                )
                Column(modifier = Modifier.fillMaxWidth()) {
                    shown.forEachIndexed { index, notice ->
                        if (index > 0) {
                            Box(Modifier.fillMaxWidth().height(1.dp).background(hairline))
                        }
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                // `.home-notice-item { padding:11px 0 }`
                                // `.home-notice-item:last-child { padding-bottom:2px }`
                                .padding(
                                    top = 11.dp,
                                    bottom = if (index == shown.lastIndex) 2.dp else 11.dp,
                                )
                                .clickablePressable(onClick = { onOpenNotice(notice) }),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            // `.home-notice-dot` 7dp 玫瑰圆点
                            Box(
                                modifier = Modifier
                                    .size(7.dp)
                                    .clip(RoundedCornerShape(CCRadius.Full))
                                    .background(if (dark) CCDarkColor.HueRose else CCColor.HueRose),
                            )
                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(2.dp),
                            ) {
                                Text(
                                    text = notice.title,
                                    color = ink,
                                    fontSize = CCFontSize.HomeNoticeTitle,
                                    fontWeight = FontWeight.SemiBold,
                                    lineHeight = 20.sp,   // 14.5 * 1.4
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                // `Home.tsx:1291`：{n.sourceName} · {noticeDate(n)}
                                Text(
                                    text = "${notice.source} · ${notice.dateText}",
                                    color = grey,
                                    fontSize = CCFontSize.SmallText,
                                )
                            }
                            // `.home-notice-item > svg { width:14px; color: var(--ik-faint) }`
                            Icon(
                                imageVector = CCIcons.Arrow,
                                contentDescription = null,
                                tint = faint,
                                modifier = Modifier.size(14.dp),
                            )
                        }
                    }
                }
            }
        }
    }
}

// ══════════════════════════════════════════════════════════════════════════
//  8. 今日课表 —— Home.tsx:1300-1349
// ══════════════════════════════════════════════════════════════════════════

/**
 * 今日课表（首页简表）—— 对应 `Home.tsx:1300-1348`。
 *
 * ## TSX
 * ```
 * <section className="block">
 *   <div className="ik-section-row">
 *     <span className="ik-section-label">今日课表</span>
 *     <button className="ik-section-link" onClick={onOpenSchedule}>
 *       全部课表 <Icon name="arrow" />
 *     </button>
 *   </div>
 *   <div className="day-list schedule-clickable" onClick={onOpenSchedule} role="button">
 *     {groups.length ? groups.map(g => (
 *       <div className={`day-row ${g.phase}`}>
 *         <div className="day-time"><b>{g.start}</b><small>{g.end}</small></div>
 *         <div className="day-items">
 *           {g.sessions.map(s => (
 *             <div className="day-item" data-cat={s.cat}>
 *               <b>{s.name}</b>
 *               <small>{[s.room, s.teacher].filter(Boolean).join(' · ') || '—'}</small>
 *             </div>
 *           ))}
 *         </div>
 *         <span className="day-state">{g.phase === 'current' ? '上课中' : g.phase === 'ended' ? '已结束' : ''}</span>
 *       </div>
 *     )) : (
 *       <p className="day-list-empty">…四种空态文案…</p>
 *     )}
 *   </div>
 * </section>
 * ```
 *
 * ## CSS（`app.css:274-301`、`:1811-1831`）
 * ```css
 * .block { display:grid; gap:8px; }
 * .ik-section-row { padding:6px 6px 0; justify-content:space-between; }
 * .ik-section-label { font-size:15px/600; color: var(--ik-grey); }
 * .ik-section-link { 13px/500, color: var(--ik-grey); svg 14px var(--ik-faint); }
 * .day-list { background: var(--ik-card); border-radius: var(--ik-radius-card);
 *             box-shadow: var(--ik-shadow-card); padding: 4px 16px; }
 * .day-row { display:grid; grid-template-columns:46px minmax(0,1fr) auto;
 *            gap:12px; padding:12px 0; align-items:start; }
 * .day-row + .day-row { border-top:1px solid var(--ik-hairline); }
 * .day-time { line-height:1.35; padding-top:2px; }
 * .day-time b { font-size:15px; color: var(--ik-ink); }
 * .day-time small { font-size:12px; color: var(--ik-grey); }
 * .day-items { display:grid; gap:8px; min-width:0; }
 * .day-item { gap:2px; padding:9px 12px; border-radius:13px;
 *             background: color-mix(in srgb, var(--cat) 10%, var(--ik-card));
 *             border-left:3px solid var(--cat); }
 * .day-item b { font-size:15px/600/1.35; color: var(--ik-ink); }
 * .day-item small { font-size:12.5px; color: var(--ik-grey); }
 * .day-state { font-size:11.5px; color: var(--ik-grey); padding-top:4px; }
 * .day-row.current .day-state { color: var(--ik-iris); font-weight:600; }
 * .day-row.current .day-time b { color: var(--ik-iris); }
 * .day-row.ended { opacity:.52; }
 * .schedule-clickable:active { transform: scale(.99); }
 * .day-list-empty { padding:14px 4px 18px; text-align:center; 13px muted; }
 * ```
 *
 * ## 结构对应说明
 * 参考站的 `groups` 把「同一 start/end 的并行课」合并成一行、行内再竖排多门课；
 * 本端 [HomeClass] 以「一门课一行」表达（`day-row` 只含一个 `day-item`），
 * 视觉与 `gallery/01-home.png` 的今日课表一致。
 *
 * ## 已知缺口（不是已实现）
 * `Home.tsx:1336-1345` 的空态文案有四种：刷新中 / 未登录 / 今天没排课 / 读取失败。
 *
 * @param classes 今日课程（`Home.tsx:1320` 的 `groups`）
 * @param onOpenSchedule 「全部课表 ›」与整卡点击共用（`Home.tsx:1304`、`:1310`）
 */
@Composable
fun HomeTodaySchedule(
    classes: List<HomeClass>,
    onOpenSchedule: () -> Unit,
    modifier: Modifier = Modifier,
    emptyMessage: String = "今天没有排课。",
) {
    val dark = LocalIsDark.current
    val grey = if (dark) CCDarkColor.Grey else CCColor.Grey
    val hairline = if (dark) CCDarkColor.Hairline else CCColor.Hairline

    // `.block { display:grid; gap:8px }`
    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        // `.ik-section-row`（label + link）
        CCSectionRow(
            title = "今日课表",
            link = "全部课表",
            onLink = onOpenSchedule,
        )

        // `.day-list`（白卡 padding 4·16，整卡可点，role="button"）
        // 不用 CCCard 的 onClick：`.schedule-clickable:active { transform: scale(.99) }`
        // 与 CCCard 默认的 0.97 不同，这里必须走 0.99 才与参考站一致。
        val listShape = RoundedCornerShape(CCRadius.Card)
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .then(
                    if (dark) Modifier else Modifier.shadow(
                        elevation = CCShadow.CardElevation,
                        shape = listShape,
                        ambientColor = CCShadow.VioletGrey.copy(alpha = CCShadow.CardAlpha),
                        spotColor = CCShadow.VioletGrey.copy(alpha = CCShadow.CardAlpha),
                    )
                )
                .clip(listShape)
                .background(if (dark) CCDarkColor.Card else CCColor.Card)
                .clickablePressable(
                    targetScale = CCMotion.SCHEDULE_PRESS_SCALE,
                    onClick = onOpenSchedule,
                ),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 4.dp),
            ) {
                if (classes.isEmpty()) {
                    // `.day-list-empty { padding:14px 4px 18px; text-align:center; 13px }`
                    Text(
                        text = emptyMessage,
                        color = grey,
                        fontSize = CCFontSize.Note,
                        textAlign = TextAlign.Center,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 4.dp, end = 4.dp, top = 14.dp, bottom = 18.dp),
                    )
                } else {
                    classes.forEachIndexed { index, cls ->
                        if (index > 0) {
                            // `.day-row + .day-row { border-top:1px solid var(--ik-hairline) }`
                            Box(Modifier.fillMaxWidth().height(1.dp).background(hairline))
                        }
                        DayRow(cls = cls, dark = dark)
                    }
                }
            }
        }
    }
}

/**
 * 课表的一行 —— `.day-row`（`app.css:279-295`）。
 *
 * - [HomeClassPhase.CURRENT]：`.day-time b` 与 `.day-state` 变 iris + 600，状态字「上课中」
 * - [HomeClassPhase.ENDED]：整行 `opacity: .52`，状态字「已结束」
 * - [HomeClassPhase.UPCOMING]：正常，状态字为空（不占位）
 */
@Composable
private fun DayRow(
    cls: HomeClass,
    dark: Boolean,
) {
    val ink = if (dark) CCDarkColor.Ink else CCColor.Ink
    val grey = if (dark) CCDarkColor.Grey else CCColor.Grey
    val iris = CCThemeColor.iris

    val isCurrent = cls.phase == HomeClassPhase.CURRENT
    val isEnded = cls.phase == HomeClassPhase.ENDED

    // `.day-row.ended { opacity: .52 }`
    val rowModifier = if (isEnded) {
        Modifier.graphicsLayer { alpha = 0.52f }
    } else {
        Modifier
    }

    Row(
        modifier = rowModifier
            .fillMaxWidth()
            // `.day-row { gap:12px; padding:12px 0; align-items:start }`
            .padding(vertical = 12.dp),
        verticalAlignment = Alignment.Top,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        // `.day-time`：46px 列，line-height 1.35，padding-top 2
        Column(
            modifier = Modifier
                .width(46.dp)
                .padding(top = 2.dp),
        ) {
            Text(
                text = cls.start,
                color = if (isCurrent) iris else ink,
                fontSize = CCFontSize.CardBody,
                fontWeight = if (isCurrent) FontWeight.SemiBold else FontWeight.Normal,
                lineHeight = 20.sp,   // 15 * 1.35
            )
            Text(
                text = cls.end,
                color = grey,
                fontSize = CCFontSize.SmallText,
                lineHeight = 16.sp,   // 12 * 1.35
            )
        }

        // `.day-items > .day-item`：13 圆角、3px 左色条、分类色 10% 浅底
        DayItem(
            cls = cls,
            dark = dark,
            ink = ink,
            grey = grey,
            modifier = Modifier.weight(1f),
        )

        // `.day-state`：11.5px、padding-top 4、current 变 iris 600
        val stateText = when (cls.phase) {
            HomeClassPhase.CURRENT -> "上课中"
            HomeClassPhase.ENDED -> "已结束"
            HomeClassPhase.UPCOMING -> ""
        }
        if (stateText.isNotEmpty()) {
            Text(
                text = stateText,
                color = if (isCurrent) iris else grey,
                fontSize = CCFontSize.MicroSmall,
                fontWeight = if (isCurrent) FontWeight.SemiBold else FontWeight.Normal,
                modifier = Modifier.padding(top = 4.dp),
            )
        }
    }
}

/**
 * `.day-item` —— 课程块。
 *
 * ```css
 * .day-item { display:grid; gap:2px; padding:9px 12px; border-radius:13px;
 *             background: color-mix(in srgb, var(--cat) 10%, var(--ik-card));
 *             border-left: 3px solid var(--cat); }
 * ```
 *
 * Compose 没有 `color-mix`；用分类色 10% alpha 叠在卡面上，
 * 与 sRGB 下的 `color-mix(… 10%, card)` 等价（卡面不透明）。
 * 左色条用独立的 3dp Box，**不是** `Modifier.border(3.dp… )` —— 后者四边描边。
 */
@Composable
private fun DayItem(
    cls: HomeClass,
    dark: Boolean,
    ink: Color,
    grey: Color,
    modifier: Modifier = Modifier,
) {
    val cat = categoryColor(cls.category, dark)
    val shape = RoundedCornerShape(CCRadius.Picture)

    Row(
        modifier = modifier
            .height(IntrinsicSize.Min)
            .clip(shape)
            .background(cat.copy(alpha = 0.10f)),
    ) {
        // `border-left: 3px solid var(--cat)`
        Box(
            modifier = Modifier
                .width(3.dp)
                .fillMaxHeight()
                .background(cat),
        )
        Column(
            modifier = Modifier
                .weight(1f)
                .padding(start = 12.dp, end = 12.dp, top = 9.dp, bottom = 9.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Text(
                text = cls.name,
                color = ink,
                fontSize = CCFontSize.CardBody,
                fontWeight = FontWeight.SemiBold,
                lineHeight = 20.sp,   // 15 * 1.35
            )
            // `Home.tsx:1332`：[room, teacher].filter(Boolean).join(' · ') || '—'
            val detail = listOf(cls.room, cls.teacher)
                .filter { it.isNotBlank() }
                .joinToString(" · ")
                .ifBlank { "—" }
            Text(
                text = detail,
                color = grey,
                fontSize = CCFontSize.NoteSmall,
            )
        }
    }
}

/**
 * 课程分类色 —— `tokens.css:101-106` 的 `--c-*`（深色见 `:173-178`）。
 *
 * `Home.tsx:1328` 用 `data-cat={s.cat}` 切 CSS 变量；本端映射成枚举后查表。
 * 未知分类回退 `--c-math`（与 CSS 的 `var(--cat, var(--c-math))` 一致）。
 */
private fun categoryColor(category: HomeClassCategory, dark: Boolean): Color = when (category) {
    HomeClassCategory.MATH -> if (dark) CCDarkColor.CatMath else CCColor.CatMath
    HomeClassCategory.MECH -> if (dark) CCDarkColor.CatMech else CCColor.CatMech
    HomeClassCategory.ELEC -> if (dark) CCDarkColor.CatElec else CCColor.CatElec
    HomeClassCategory.POLIT -> if (dark) CCDarkColor.CatPolit else CCColor.CatPolit
    HomeClassCategory.SPORT -> if (dark) CCDarkColor.CatSport else CCColor.CatSport
    HomeClassCategory.LAB -> if (dark) CCDarkColor.CatLab else CCColor.CatLab
    HomeClassCategory.OTHER -> if (dark) CCDarkColor.CatMath else CCColor.CatMath
}
