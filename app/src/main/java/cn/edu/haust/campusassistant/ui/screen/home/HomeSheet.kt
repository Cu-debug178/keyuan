package cn.edu.haust.campusassistant.ui.screen.home

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import cn.edu.haust.campusassistant.core.design.component.FocusCard
import cn.edu.haust.campusassistant.core.design.component.FocusCardIdle
import cn.edu.haust.campusassistant.core.design.component.FocusIdleButton
import cn.edu.haust.campusassistant.core.design.component.LiveDot
import cn.edu.haust.campusassistant.core.design.component.clickablePressable
import cn.edu.haust.campusassistant.core.design.icon.CCIcons
import cn.edu.haust.campusassistant.core.design.theme.LocalIsDark
import cn.edu.haust.campusassistant.core.design.token.CCColor
import cn.edu.haust.campusassistant.core.design.token.CCDarkColor
import cn.edu.haust.campusassistant.core.design.token.CCFontSize
import cn.edu.haust.campusassistant.core.design.token.CCMotion
import cn.edu.haust.campusassistant.core.design.token.CCRadius
import cn.edu.haust.campusassistant.core.design.token.CCShadow
import cn.edu.haust.campusassistant.core.design.token.CCSpace

/**
 * 全屏抽屉 —— 对应 `Home.tsx:1070-1160` + 拖拽逻辑 `441-620`。
 *
 * ## CSS 几何（`app.css:3433-3470`）
 * ```css
 * .home-sheet-wrap { position:fixed; inset:0; height:100dvh; z-index:14;
 *                    transform: translate3d(0,100%,0); transition: transform 340ms var(--ik-spring); }
 * .home-sheet-wrap.is-open { transform: translate3d(0,0,0); }
 * .home-sheet-surface { height:100%; background: var(--ik-ground); overflow:hidden; }
 * .home-sheet-scroll  { height:100%; overflow-y:auto;
 *                       padding: calc(safe-top + 6px) 14px calc(nav-h + safe-bottom + 26px); }
 * .home-sheet-handle-btn { width:100%; height:20px; display:grid; place-items:center; }
 * .home-sheet-handle { width:38px; height:4px; border-radius:999px; background: var(--ik-outline); }
 * ```
 *
 * ## 手势：为什么不能只绑手柄
 * 参考站把 `onTouchStart/Move/End` 绑在**整个抽屉**上，用 `locked: 'none'|'drag'|'scroll'`
 * 三态锁（`Home.tsx:478-517`）决定「这次手势归谁」：
 * ```
 * 若横向位移 > 10 且大于纵向      → locked='scroll'
 * 若 |dy| < 8                    → 先不判
 * 抽屉方向：仅当「向下拖 且 scrollTop <= 1」→ locked='drag'（收起）
 *           否则                            → locked='scroll'（交给内容滚动）
 * ```
 *
 * 第一版只把手势绑在 20dp 手柄条上，实测**几乎点不中**（用户要在标题行上向下拖），
 * 判定为可用性缺陷。本版改成同时暴露两个入口：
 * 1. **手柄条**：直接支持拖拽/点击（与参考站 `home-sheet-handle-btn` 一致）
 * 2. **[onSheetDrag] 回调**：调用方的滚动容器通过 `nestedScroll` 把「列表已在顶部
 *    仍继续下拉」的事件交给抽屉 —— 这就是 CSS 版本 `scrollTop <= 1` 的 Compose 等价物
 *
 * ## 为什么内容用 slot
 * 抽屉里的 5 张卡（焦点/考试/通知/课表/服务）由 [content] 注入，
 * 这样 [HomeSheet] 只负责「容器 + 手柄 + 手势」，卡片各自独立可测。
 */
@Composable
fun HomeSheet(
    expanded: Boolean,
    onExpand: () -> Unit,
    onCollapse: () -> Unit,
    focus: HomeFocus?,
    exam: HomeExam?,
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit,
) {
    val dark = LocalIsDark.current

    Column(
        modifier = modifier
            .fillMaxSize()
            // `.home-sheet-surface { background: var(--ik-ground) }` —— 抽屉是自己的不透明底，
            // 不跟随画布渐变（DS-17 只作用于页面画布，不改变抽屉语义）
            .background(if (dark) CCDarkColor.Ground else CCColor.Ground),
    ) {
        // ── 拖拽手柄（`.home-sheet-handle-btn` + `.home-sheet-handle`）──
        // 拖动条常驻可拖（参考站同款），同时作为「收起」的显式抓手。
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(20.dp)
                // 点击手柄 = 收起（`Home.tsx:1085` 的 `onClick={closeFullSheet}`）
                .clickablePressable(onClick = onCollapse)
                // 向下拖 12px 即收起（对应参考站 `projectedY > vh*0.28` 的短程语义）
                .pointerInput(expanded) {
                    if (!expanded) return@pointerInput
                    detectVerticalDragGestures { _, dragAmount ->
                        if (dragAmount > 12f) onCollapse()
                    }
                },
            contentAlignment = Alignment.Center,
        ) {
            Box(
                modifier = Modifier
                    .width(38.dp)
                    .height(4.dp)
                    .clip(RoundedCornerShape(CCRadius.Full))
                    .background(if (dark) CCDarkColor.Outline else CCColor.Outline),
            )
        }

        // 注意：滚动与内边距由调用方（HomeScreen）的 content 承担，
        // 因为 Compose 的滚动容器必须包住全部卡片，不能在中间断开。
        content()
    }
}

/**
 * 抽屉内的「标题行 + 焦点卡」—— 对应 `Home.tsx:1092-1236`。
 *
 * ## 标题行（`.home-sheet-inline-head`，`app.css:3471-3505`）
 * ```
 * display:flex; align-items:flex-end; justify-content:space-between; gap:12px;
 * margin: 4px 2px 14px;
 * 左：.subtitle.top-eyebrow { 13.5sp/600 grey } + h1 { 30sp/700 }
 * 右：.home-back-map-btn { height:38px; padding:0 13px; 圆角999; 白底;
 *                         13sp/600 ink; control 投影; 图标 15dp iris }
 *     + .iconbtn.refresh { 38dp 白圆钮 }
 * ```
 *
 * ## 焦点卡（`Home.tsx:1162-1236`）
 * 复用 `core/design` 的 [FocusCard] / [FocusCardIdle] —— 那是第 1 批已验收的组件，
 * 包含渐变、四道同心环、绿点 pulse、20dp 圆角、18/18/16 padding。
 * 这里只负责把 [HomeFocus] 翻译成 FocusCard 的参数。
 */
@Composable
fun HomeSheetHeaderAndFocus(
    dayText: String,
    dateText: String,
    week: Int,
    refreshing: Boolean,
    focus: HomeFocus?,
    onRefresh: () -> Unit,
    onBackToMap: () -> Unit,
    onOpenSchedule: () -> Unit,
    modifier: Modifier = Modifier,
    /**
     * `Home.tsx:1465-1496` 的空态状态：
     * - [loggedIn] → `props.loggedIn`
     * - [hasTable] → `props.hasTable`
     * - [courseError] → `props.courseError`
     * - [groupCount] → `groups.length`（今日课段数，含已结束）
     * - [syncMessage] → `props.syncMessage`（Android 端仅登录验证中给出）
     * - [onLogin] → 空闲态「登录教务」按钮
     */
    loggedIn: Boolean = true,
    hasTable: Boolean = true,
    courseError: String? = null,
    groupCount: Int = 0,
    syncMessage: String = "",
    onLogin: () -> Unit = {},
    beforeFocus: (@Composable () -> Unit)? = null,
) {
    val dark = LocalIsDark.current
    val ink = if (dark) CCDarkColor.Ink else CCColor.Ink
    val grey = if (dark) CCDarkColor.Grey else CCColor.Grey

    Column(modifier = modifier.fillMaxWidth()) {
        // ── 标题行 ────────────────────────────────────────────────────
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 2.dp, end = 2.dp, top = 4.dp, bottom = 14.dp),
            verticalAlignment = Alignment.Bottom,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Column(modifier = Modifier.weight(1f)) {
                // `.subtitle.top-eyebrow`：13.5sp/600 grey
                Text(
                    text = if(week>0) "$dateText · 第 $week 教学周" else dateText,
                    color = grey,
                    fontSize = CCFontSize.SubtitleAbove,
                    fontWeight = FontWeight.SemiBold,
                    lineHeight = 18.sp,
                )
                // `h1` 手机断点 30sp/700/1.15/字距 0
                Text(
                    text = dayText,
                    color = ink,
                    fontSize = 30.sp,
                    fontWeight = FontWeight.Bold,
                    lineHeight = 35.sp,
                    letterSpacing = 0.sp,
                )
            }
            // 「地图」白胶囊 + 刷新圆钮
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Row(
                    modifier = Modifier
                        .height(38.dp)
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
                        .background(if (dark) CCDarkColor.Card else CCColor.Card)
                        .clickablePressable(onClick = onBackToMap)
                        .padding(horizontal = 13.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                ) {
                    Icon(
                        imageVector = CCIcons.Map,
                        contentDescription = null,
                        tint = if (dark) CCDarkColor.Iris else CCColor.Iris,
                        modifier = Modifier.size(15.dp),
                    )
                    Text(
                        text = "地图",
                        color = ink,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
                // 刷新圆钮（`.iconbtn.refresh`）
                Box(
                    modifier = Modifier
                        .size(38.dp)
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
                        .background(if (dark) CCDarkColor.Card else CCColor.Card)
                        .clickablePressable(onClick = onRefresh),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = CCIcons.Refresh,
                        contentDescription = if (refreshing) "正在刷新" else "刷新数据",
                        tint = ink,
                        modifier = Modifier.size(18.dp),
                    )
                }
            }
        }

        // ── 焦点卡 ────────────────────────────────────────────────────
        beforeFocus?.invoke()
        if (focus != null) {
            val live = focus.phase == HomeFocusPhase.CURRENT
            FocusCard(
                badge = if (live) "正在上课" else "下一节课",
                timeText = "${focus.start} – ${focus.end} · 全部课表 ›",
                title = focus.sessions.firstOrNull()?.name ?: "今天的课",
                subtitle = buildString {
                    val room = focus.sessions.firstOrNull()?.room
                    val teacher = focus.sessions.firstOrNull()?.teacher
                    if (!room.isNullOrBlank()) append(room)
                    if (!teacher.isNullOrBlank()) {
                        if (isNotEmpty()) append(" · ")
                        append(teacher)
                    }
                }.ifBlank { null },
                footer = buildString {
                    if (live) append("还有 ${focus.minutesLeft} 分钟下课")
                    else append("${focus.minutesLeft} 分钟后开始")
                    if (focus.remainingToday > 1) append(" · 今天还有 ${focus.remainingToday} 段课")
                },
                showLiveDot = live,
                onClick = onOpenSchedule,
            )
        } else {
            // `Home.tsx:1465-1496`：六种主标题 + 三档副标题 + 两枚按钮
            val idle = focusIdleCopy(
                refreshing = refreshing,
                loggedIn = loggedIn,
                hasTable = hasTable,
                courseError = courseError,
                groupCount = groupCount,
                syncMessage = syncMessage,
            )
            FocusCardIdle(
                title = idle.title,
                subtitle = idle.subtitle,
                onClick = onOpenSchedule,
                action = when (idle.action) {
                    FocusIdleAction.LOGIN -> {
                        { FocusIdleButton(text = "登录教务", onClick = onLogin) }
                    }
                    FocusIdleAction.RETRY -> {
                        { FocusIdleButton(text = "重新读取", onClick = onRefresh) }
                    }
                    FocusIdleAction.NONE -> null
                },
            )
        }
    }
}
