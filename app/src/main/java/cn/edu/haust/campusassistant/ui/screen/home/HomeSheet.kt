package cn.edu.haust.campusassistant.ui.screen.home

import androidx.compose.animation.core.EaseInOutSine
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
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
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import cn.edu.haust.campusassistant.core.design.component.CCShimmerBox
import cn.edu.haust.campusassistant.core.design.component.FocusCard
import cn.edu.haust.campusassistant.core.design.component.FocusCardIdle
import cn.edu.haust.campusassistant.core.design.component.FocusIdleButton
import cn.edu.haust.campusassistant.core.design.component.clickablePressable
import cn.edu.haust.campusassistant.core.design.icon.CCIcons
import cn.edu.haust.campusassistant.core.design.theme.LocalHaptics
import cn.edu.haust.campusassistant.core.design.theme.LocalIsDark
import cn.edu.haust.campusassistant.core.design.theme.LocalReducedMotion
import cn.edu.haust.campusassistant.core.design.token.CCColor
import cn.edu.haust.campusassistant.core.design.token.CCDarkColor
import cn.edu.haust.campusassistant.core.design.token.CCFontSize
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
    onHandleDragStart: () -> Unit = {},
    onHandleDragDelta: (Float) -> Unit = {},
    onHandleDragEnd: (Float) -> Unit = {},
    onHandleDragCancel: () -> Unit = {},
    swrActive: Boolean = false,
    content: @Composable ColumnScope.() -> Unit,
) {
    val dark = LocalIsDark.current
    val haptics = LocalHaptics.current

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(if (dark) CCDarkColor.Ground else CCColor.Ground)
            .windowInsetsPadding(WindowInsets.statusBars),
    ) {
        if (swrActive) {
            HomeSwrBar()
        }
        // ── 拖拽手柄（位于 statusBars 下方，防止与系统状态栏重叠）────────
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(22.dp)
                .clickablePressable {
                    haptics.light()
                    onCollapse()
                }
                .pointerInput(expanded) {
                    if (!expanded) return@pointerInput
                    val velocityTracker = VelocityTracker()
                    var totalDragY = 0f
                    detectVerticalDragGestures(
                        onDragStart = {
                            velocityTracker.resetTracking()
                            totalDragY = 0f
                            onHandleDragStart()
                        },
                        onVerticalDrag = { change, dragAmount ->
                            totalDragY += dragAmount
                            velocityTracker.addPosition(change.uptimeMillis, androidx.compose.ui.geometry.Offset(0f, totalDragY))
                            change.consume()
                            onHandleDragDelta(dragAmount)
                        },
                        onDragEnd = {
                            onHandleDragEnd(velocityTracker.calculateVelocity().y)
                        },
                        onDragCancel = {
                            onHandleDragCancel()
                        },
                    )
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
    refreshingSchedule: Boolean,
    focus: HomeFocus?,
    onRefresh: () -> Unit,
    onRetrySchedule: () -> Unit,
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
    hasOfficialWeek: Boolean = true,
    courseError: String? = null,
    groupCount: Int = 0,
    syncMessage: String = "",
    onLogin: () -> Unit = {},
    beforeFocus: (@Composable () -> Unit)? = null,
    /** `Home.tsx:1412` + `App.tsx:2701-2702` 的 initialSkeleton。 */
    initialSkeleton: Boolean = false,
) {
    val dark = LocalIsDark.current
    val reduced = LocalReducedMotion.current
    val haptics = LocalHaptics.current
    val ink = if (dark) CCDarkColor.Ink else CCColor.Ink
    val grey = if (dark) CCDarkColor.Grey else CCColor.Grey

    val spinAngle = if (refreshing && !reduced) {
        val tr = rememberInfiniteTransition(label = "homeSheetRefresh")
        val deg by tr.animateFloat(
            initialValue = 0f,
            targetValue = 360f,
            animationSpec = infiniteRepeatable(tween(800, easing = LinearEasing)),
            label = "homeSheetRefreshDeg",
        )
        deg
    } else 0f

    Column(modifier = modifier.fillMaxWidth()) {
        // ── 标题行 ────────────────────────────────────────────────────
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 2.dp, end = 2.dp, top = 2.dp, bottom = 14.dp),
            verticalAlignment = Alignment.Bottom,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = if (week > 0) "$dateText · 第 $week 教学周" else dateText,
                    color = grey,
                    fontSize = CCFontSize.SubtitleAbove,
                    fontWeight = FontWeight.SemiBold,
                    lineHeight = 18.sp,
                )
                Text(
                    text = dayText,
                    color = ink,
                    fontSize = 30.sp,
                    fontWeight = FontWeight.Bold,
                    lineHeight = 35.sp,
                    letterSpacing = 0.sp,
                )
            }
            // 「地图」白胶囊 + 刷新圆钮（间距 8.dp）
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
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
                        .clickablePressable {
                            haptics.light()
                            onBackToMap()
                        }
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
                        .graphicsLayer { alpha = if (refreshing) 0.56f else 1f }
                        .clickablePressable(enabled = !refreshing) {
                            haptics.light()
                            onRefresh()
                        },
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = CCIcons.Refresh,
                        contentDescription = if (refreshing) "正在刷新" else "刷新数据",
                        tint = ink,
                        modifier = Modifier
                            .size(18.dp)
                            .graphicsLayer { rotationZ = spinAngle },
                    )
                }
            }
        }

        // ── 焦点卡 / 同步提示 / 骨架屏 ──────────────────────────────
        beforeFocus?.invoke()
        if (syncMessage.isNotBlank()) {
            HomeSyncBanner(text = syncMessage, modifier = Modifier.padding(bottom = CCSpace.CardGap))
        }
        if (initialSkeleton) {
            HomeLoadingSkeleton()
        } else if (focus != null) {
            val live = focus.phase == HomeFocusPhase.CURRENT
            val sessionPairs = focus.sessions.map { s ->
                val meta = listOf(s.room.ifBlank { "教室待定" }, s.teacher)
                    .filter { it.isNotBlank() }
                    .joinToString(" · ")
                s.name to meta.ifBlank { null }
            }
            val spanLabel = formatMinutesSpan(focus.minutesLeft)
            FocusCard(
                badge = if (live) "正在上课" else "下一节课",
                timeText = "${focus.start} – ${focus.end} · 全部课表 ›",
                title = focus.sessions.firstOrNull()?.name ?: "今天的课",
                subtitle = sessionPairs.firstOrNull()?.second,
                footer = buildString {
                    if (live) append("还有 $spanLabel 下课")
                    else append("$spanLabel 后开始")
                    if (focus.remainingToday > 1) append(" · 今天还有 ${focus.remainingToday} 段课")
                },
                showLiveDot = live,
                onClick = onOpenSchedule,
                sessions = sessionPairs,
                showPinIcon = true,
            )
        } else {
            val idle = focusIdleCopy(
                refreshing = refreshingSchedule,
                loggedIn = loggedIn,
                hasTable = hasTable,
                hasOfficialWeek = hasOfficialWeek,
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
                        { FocusIdleButton(text = "重新读取", onClick = onRetrySchedule) }
                    }
                    FocusIdleAction.NONE -> null
                },
            )
        }
    }
}

internal fun formatMinutesSpan(minutes: Int): String {
    val safe = minutes.coerceAtLeast(0)
    if (safe < 60) return "$safe 分钟"
    val h = safe / 60
    val m = safe % 60
    return if (m > 0) "$h 小时 $m 分钟" else "$h 小时"
}

@Composable
private fun HomeSwrBar() {
    val dark = LocalIsDark.current
    val reduced = LocalReducedMotion.current
    val iris = if (dark) CCDarkColor.Iris else CCColor.Iris
    val irisLight = if (dark) Color(0xFFB5ACFF) else CCColor.IrisTop
    val progress = if (reduced) 0.5f else {
        val tr = rememberInfiniteTransition(label = "homeSwrBar")
        val p by tr.animateFloat(
            initialValue = -0.35f,
            targetValue = 1.15f,
            animationSpec = infiniteRepeatable(tween(1150, easing = EaseInOutSine)),
            label = "homeSwrBarX",
        )
        p
    }
    Canvas(modifier = Modifier.fillMaxWidth().height(2.5.dp)) {
        val w = this.size.width
        val h = this.size.height
        val segW = w * 0.4f
        val x = progress * w
        drawRoundRect(
            brush = Brush.horizontalGradient(listOf(Color.Transparent, iris, irisLight, Color.Transparent), startX = x, endX = x + segW),
            topLeft = Offset(x, 0f),
            size = Size(segW, h),
            cornerRadius = CornerRadius(h / 2f, h / 2f),
        )
    }
}

@Composable
internal fun HomeSyncBanner(text: String, modifier: Modifier = Modifier) {
    val dark = LocalIsDark.current
    val reduced = LocalReducedMotion.current
    val iris = if (dark) CCDarkColor.Iris else CCColor.Iris
    val cardBg = if (dark) CCDarkColor.Card else CCColor.Card
    val dotAlpha = if (reduced) 0.85f else {
        val tr = rememberInfiniteTransition(label = "syncDot")
        val a by tr.animateFloat(
            initialValue = 1f,
            targetValue = 0.35f,
            animationSpec = infiniteRepeatable(tween(1200, easing = EaseInOutSine), RepeatMode.Reverse),
            label = "syncDotA",
        )
        a
    }
    val trackPos = if (reduced) 0.3f else {
        val tr = rememberInfiniteTransition(label = "syncTrack")
        val p by tr.animateFloat(
            initialValue = -0.8f,
            targetValue = 1.8f,
            animationSpec = infiniteRepeatable(tween(1100, easing = EaseInOutSine)),
            label = "syncTrackX",
        )
        p
    }
    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(cardBg)
            .border(1.dp, if (dark) CCDarkColor.Hairline else CCColor.Hairline, RoundedCornerShape(16.dp)),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(9.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(8.dp)
                    .graphicsLayer { alpha = dotAlpha }
                    .clip(CircleShape)
                    .background(iris),
            )
            Text(
                text = text,
                color = if (dark) CCDarkColor.Grey else CCColor.Grey,
                fontSize = 12.5.sp,
                fontWeight = FontWeight.Medium,
            )
        }
        Canvas(modifier = Modifier.fillMaxWidth().height(2.5.dp)) {
            val w = this.size.width
            val h = this.size.height
            val segW = w * 0.45f
            val x = trackPos * w
            drawRect(
                brush = Brush.horizontalGradient(listOf(Color.Transparent, iris, Color.Transparent), startX = x, endX = x + segW),
                topLeft = Offset(x, 0f),
                size = Size(segW, h),
            )
        }
    }
}

@Composable
internal fun HomeLoadingSkeleton() {
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(CCSpace.CardGap),
    ) {
        CCShimmerBox(modifier = Modifier.fillMaxWidth().height(152.dp), shape = RoundedCornerShape(24.dp))
        CCShimmerBox(modifier = Modifier.fillMaxWidth().height(118.dp), shape = RoundedCornerShape(20.dp))
        CCShimmerBox(modifier = Modifier.fillMaxWidth().height(136.dp), shape = RoundedCornerShape(20.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            CCShimmerBox(modifier = Modifier.weight(1f).height(116.dp), shape = RoundedCornerShape(18.dp))
            CCShimmerBox(modifier = Modifier.weight(1f).height(116.dp), shape = RoundedCornerShape(18.dp))
        }
    }
}
