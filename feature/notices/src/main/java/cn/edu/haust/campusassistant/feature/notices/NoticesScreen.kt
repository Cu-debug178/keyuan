package cn.edu.haust.campusassistant.feature.notices

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AttachFile
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import kotlinx.coroutines.launch
import cn.edu.haust.campusassistant.core.datastore.AppPrefs
import cn.edu.haust.campusassistant.core.datastore.UserPreferences
import cn.edu.haust.campusassistant.core.design.component.CCGlassIconButton
import cn.edu.haust.campusassistant.core.design.component.CCModal
import cn.edu.haust.campusassistant.core.design.component.CCPageHeader
import cn.edu.haust.campusassistant.core.design.component.CCPrimaryButton
import cn.edu.haust.campusassistant.core.design.component.CCSecondaryButton
import cn.edu.haust.campusassistant.core.design.component.CCShimmerBox
import cn.edu.haust.campusassistant.core.design.component.SolidCard
import cn.edu.haust.campusassistant.core.design.component.clickablePressable
import cn.edu.haust.campusassistant.core.design.icon.CCIcons
import cn.edu.haust.campusassistant.core.design.theme.GlassVisuals
import cn.edu.haust.campusassistant.core.design.theme.LocalHaptics
import cn.edu.haust.campusassistant.core.design.theme.LocalIsDark
import cn.edu.haust.campusassistant.core.design.theme.LocalReducedMotion
import cn.edu.haust.campusassistant.core.design.token.CCColor
import cn.edu.haust.campusassistant.core.design.token.CCDarkColor
import cn.edu.haust.campusassistant.core.design.token.CCMotion
import cn.edu.haust.campusassistant.core.design.token.CCRadius
import cn.edu.haust.campusassistant.core.design.token.CCShadow
import cn.edu.haust.campusassistant.core.design.token.CCSpace
import cn.edu.haust.campusassistant.core.design.token.CCThemeColor
import java.time.LocalDate

/**
 * 校园通知页 —— 1:1 移植 `pages/Subs.tsx` 的 `NoticesPage`。
 *
 * ## 本批修复
 * - **N-13**：按「今天 / 近 7 天 / 更早」分组，每组头部含「全部已读」，日期显示「今天 / 昨天 / MM/DD」，
 *   行前缀「已读：/未读：」（`Subs.tsx:98-107, 214-258`）。
 * - **N-08**：只展示已订阅学院的通知（`Subs.tsx:1507-1511`）；取消订阅当前筛选学院时回到「全部」
 *   （`Subs.tsx:121-126`）。
 * - **N-14**：下拉刷新（`PullToRefresh.tsx`，阈值 56 / 上限 104 / 阻尼公式同参考端）。
 * - **N-12**：学院选择器按 4 字段搜索、已选摘要 + 清空、上限提示、无匹配提示、两列 fullName 卡片。
 */
@Composable
fun NoticesScreen(
    repository: NoticeRepository,
    prefs: AppPrefs,
    onRequestSchoolLogin: () -> Unit,
    /** N-09：从首页单条通知直达时的目标 key（`NoticeItem.key`）。消费后回调 [onConsumedOpenKey]。 */
    openNoticeKey: String? = null,
    onConsumedOpenKey: () -> Unit = {},
    loginEpoch: Int = 0,
    /** v0.3.5：通知从底栏移为首页子页后，页头需要返回按钮（`App.tsx:2514` 的 `onBack={() => setSub(null)}`）。 */
    onBack: (() -> Unit)? = null,
) {
    val state by repository.state.collectAsState()
    val userPrefs by prefs.preferences.collectAsState(initial = UserPreferences())
    val scope = rememberCoroutineScope()

    NoticesContent(
        state = state,
        userPrefs = userPrefs,
        openNoticeKey = openNoticeKey,
        onConsumedOpenKey = onConsumedOpenKey,
        onRequestSchoolLogin = onRequestSchoolLogin,
        loginEpoch = loginEpoch,
        onBack = onBack,
        onRefresh = { scope.launch { repository.refreshAll(userPrefs.subscribedColleges) } },
        onMarkRead = { key -> scope.launch { prefs.markNoticeRead(key) } },
        onMarkAllRead = { keys -> scope.launch { prefs.markAllNoticesRead(keys) } },
        onSaveColleges = { ids ->
            scope.launch {
                prefs.setSubscribedColleges(ids)
                repository.refreshAll(ids)
            }
        },
        loadBody = { repository.loadBodyDetailed(it) },
        loadImage = { url, referer -> repository.fetchNoticeImage(url, referer) },
    )
}

/**
 * 通知页的纯渲染层（数据与副作用全部注入）—— 生产由 [NoticesScreen] 接线，
 * debug 预览页用合成数据调同一套组件，保证截图与线上渲染路径一致。
 */
@Composable
fun NoticesContent(
    state: NoticesUiState,
    userPrefs: UserPreferences,
    openNoticeKey: String?,
    onConsumedOpenKey: () -> Unit,
    onRequestSchoolLogin: () -> Unit,
    onRefresh: () -> Unit,
    onMarkRead: (String) -> Unit,
    onMarkAllRead: (List<String>) -> Unit,
    onSaveColleges: (List<String>) -> Unit,
    loadBody: suspend (NoticeItem) -> NoticeBodyResult,
    loadImage: suspend (String, String?) -> ByteArray?,
    loginEpoch: Int = 0,
    /** 仅 debug 预览：进入即打开学院选择器。 */
    initialShowCollegePicker: Boolean = false,
    /** v0.3.5：页头返回按钮（通知子页）。null = 不显示（旧版作为一级 tab 时）。 */
    onBack: (() -> Unit)? = null,
) {
    val dark = LocalIsDark.current
    val reduced = LocalReducedMotion.current
    val haptics = LocalHaptics.current
    val context = LocalContext.current
    val ink = if (dark) CCDarkColor.Ink else CCColor.Ink
    val grey = if (dark) CCDarkColor.Grey else CCColor.Grey

    var filter by remember { mutableStateOf("all") }
    var search by remember { mutableStateOf("") }
    var searchOpen by remember { mutableStateOf(false) }
    var showCollegePicker by remember { mutableStateOf(initialShowCollegePicker) }
    var openedNotice by remember { mutableStateOf<NoticeItem?>(null) }
    val listState = rememberLazyListState()
    val searchFocus = remember { FocusRequester() }

    LaunchedEffect(searchOpen) {
        if (searchOpen) runCatching { searchFocus.requestFocus() }
    }

    // N-09：从首页单条通知直达（先标已读，再开详情）
    LaunchedEffect(openNoticeKey, state.items) {
        val key = openNoticeKey ?: return@LaunchedEffect
        val target = state.items.firstOrNull { it.key == key } ?: return@LaunchedEffect
        onMarkRead(target.key)
        openedNotice = target
        onConsumedOpenKey()
    }

    val subscribedColleges = remember(userPrefs.subscribedColleges) {
        NoticeRegistry.subscribedSources(userPrefs.subscribedColleges)
    }
    val subscribedIds = remember(userPrefs.subscribedColleges) { userPrefs.subscribedColleges.toSet() }
    val activeFilter = if (NoticeRegistry.getById(filter) != null && filter !in subscribedIds) "all" else filter

    // N-08：取消订阅的学院不再展示
    val visibleItems = remember(state.items, subscribedIds) {
        state.items.filter { item ->
            NoticeRegistry.getById(item.source) == null || item.source in subscribedIds
        }
    }

    val unreadCount = remember(visibleItems, userPrefs.readNoticeKeys) {
        visibleItems.count { it.key !in userPrefs.readNoticeKeys }
    }
    val filtered = remember(visibleItems, activeFilter, search, userPrefs.readNoticeKeys) {
        val q = search.trim()
        visibleItems.filter { item ->
            val matchCat = when (activeFilter) {
                "all" -> true
                "unread" -> item.key !in userPrefs.readNoticeKeys
                else -> item.source == activeFilter
            }
            val matchQ = q.isEmpty() ||
                item.title.contains(q, ignoreCase = true) ||
                item.sourceName.contains(q, ignoreCase = true) ||
                item.dept.contains(q, ignoreCase = true)
            matchCat && matchQ
        }
    }

    // N-13：日期分组（今天 / 近 7 天 / 更早）
    val grouped = remember(filtered) { groupNoticesByDate(filtered, LocalDate.now()) }
    val hasFilter = search.isNotBlank() || activeFilter != "all"

    Column(modifier = Modifier.fillMaxSize()) {
        // 页头全宽出血（`.ag-header { margin: 0 -16px }`），内部自带 16dp 横向内边距。
        CCPageHeader(
            title = "校园通知",
            subtitle = if (unreadCount > 0) {
                "$unreadCount 条未读"
            } else {
                "全部已读 · 共 ${visibleItems.size} 条"
            },
            onRefresh = onRefresh,
            onBack = onBack,
            refreshBusy = state.busy,
            extra = {
                CCGlassIconButton(
                    icon = CCIcons.Search,
                    contentDescription = if (searchOpen) "收起搜索" else "搜索通知",
                    onClick = {
                        haptics.light()
                        if (searchOpen) {
                            search = ""
                            searchOpen = false
                        } else {
                            searchOpen = true
                        }
                    },
                )
                val collegePillBg = CCThemeColor.irisTint
                val collegePillShape = RoundedCornerShape(CCRadius.Full)
                Row(
                    modifier = Modifier
                        .height(36.dp)
                        .clip(collegePillShape)
                        .background(collegePillBg, collegePillShape)
                        .border(1.dp, CCThemeColor.iris.copy(alpha = 0.24f), collegePillShape)
                        .clickablePressable(targetScale = CCMotion.BUTTON_PRESS_SCALE) {
                            haptics.light()
                            showCollegePicker = true
                        }
                        .padding(horizontal = 11.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                ) {
                    if (subscribedColleges.isEmpty()) {
                        Box(
                            modifier = Modifier
                                .size(5.dp)
                                .clip(CircleShape)
                                .background(CCThemeColor.iris),
                        )
                    }
                    Text(
                        text = if (subscribedColleges.isEmpty()) "学院" else "学院(${subscribedColleges.size})",
                        fontSize = 12.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = CCThemeColor.iris,
                        maxLines = 1,
                    )
                }
            },
        )

        // 可折叠搜索胶囊栏（240ms 动画 + 取消）
        AnimatedVisibility(
            visible = searchOpen,
            enter = expandVertically(tween(CCMotion.duration(240, reduced), easing = CCMotion.SpringEasing)) +
                fadeIn(tween(CCMotion.duration(200, reduced))),
            exit = shrinkVertically(tween(CCMotion.duration(200, reduced))) +
                fadeOut(tween(CCMotion.duration(160, reduced))),
        ) {
            var focused by remember { mutableStateOf(false) }
            val borderColor by animateColorAsState(
                targetValue = if (focused) CCThemeColor.iris else CCThemeColor.hairline,
                animationSpec = tween(CCMotion.duration(160, reduced)),
                label = "notice-search-border",
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = CCSpace.Side)
                    .padding(bottom = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .height(38.dp)
                        .clip(RoundedCornerShape(CCRadius.Full))
                        .background(CCThemeColor.card, RoundedCornerShape(CCRadius.Full))
                        .border(1.dp, borderColor, RoundedCornerShape(CCRadius.Full))
                        .padding(horizontal = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Icon(CCIcons.Search, contentDescription = null, tint = grey, modifier = Modifier.size(16.dp))
                    Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
                        if (search.isEmpty()) {
                            Text("搜索标题或发布部门…", fontSize = 13.5.sp, color = grey, maxLines = 1)
                        }
                        BasicTextField(
                            value = search,
                            onValueChange = { search = it },
                            singleLine = true,
                            textStyle = TextStyle(fontSize = 13.5.sp, color = ink),
                            cursorBrush = SolidColor(CCThemeColor.iris),
                            modifier = Modifier
                                .fillMaxWidth()
                                .focusRequester(searchFocus)
                                .onFocusChanged { focused = it.isFocused },
                        )
                    }
                    if (search.isNotEmpty()) {
                        Box(
                            modifier = Modifier
                                .size(22.dp)
                                .clip(CircleShape)
                                .clickablePressable(targetScale = CCMotion.CONTROL_PRESS_SCALE) {
                                    haptics.light()
                                    search = ""
                                },
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(CCIcons.Close, contentDescription = "清除搜索", tint = grey, modifier = Modifier.size(13.dp))
                        }
                    }
                }
                Text(
                    text = "取消",
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = CCThemeColor.iris,
                    modifier = Modifier
                        .clip(RoundedCornerShape(CCRadius.Full))
                        .clickablePressable(targetScale = CCMotion.BUTTON_PRESS_SCALE) {
                            haptics.light()
                            search = ""
                            searchOpen = false
                        }
                        .padding(horizontal = 6.dp, vertical = 6.dp),
                )
            }
        }

        // 单行 36dp 频道筛选胶囊条（未读=0 隐藏「未读」；已订阅学院带 5dp 紫点）
        val channels = buildList {
            add(Triple("all", "全部", false))
            if (unreadCount > 0 || filter == "unread") add(Triple("unread", "未读 $unreadCount", false))
            add(Triple("jwc", "教务处", false))
            add(Triple("school", "全校", false))
            add(Triple("news", "新闻", false))
            subscribedColleges.forEach { col -> add(Triple(col.id, col.shortName, true)) }
        }
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(40.dp)
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = CCSpace.Side, vertical = 2.dp),
            horizontalArrangement = Arrangement.spacedBy(7.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            channels.forEach { (id, label, isCollege) ->
                val selected = activeFilter == id
                val bg by animateColorAsState(
                    targetValue = if (selected) CCThemeColor.irisTint else Color.Transparent,
                    animationSpec = tween(CCMotion.duration(160, reduced)),
                    label = "notice-ch-bg",
                )
                val fg by animateColorAsState(
                    targetValue = if (selected) CCThemeColor.iris else grey,
                    animationSpec = tween(CCMotion.duration(160, reduced)),
                    label = "notice-ch-fg",
                )
                val pillShape = RoundedCornerShape(CCRadius.Full)
                Row(
                    modifier = Modifier
                        .height(36.dp)
                        .clip(pillShape)
                        .background(bg, pillShape)
                        .clickablePressable(targetScale = CCMotion.BUTTON_PRESS_SCALE) {
                            haptics.light()
                            filter = id
                        }
                        .padding(horizontal = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    if (isCollege) {
                        Box(
                            modifier = Modifier
                                .size(5.dp)
                                .clip(CircleShape)
                                .background(CCThemeColor.iris),
                        )
                    }
                    Text(
                        text = label,
                        fontSize = 13.sp,
                        fontWeight = if (selected) FontWeight.SemiBold else FontWeight.SemiBold,
                        color = fg,
                        maxLines = 1,
                    )
                }
            }
        }

        // N-07：认证过期与离线缓存横幅（Subs.tsx:182-193）
        if (!state.busy && (state.authRequired || state.portalAuthRequired)) {
            Surface(
                color = CCThemeColor.chargingBg,
                shape = RoundedCornerShape(CCRadius.Tile),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = CCSpace.Side, vertical = 4.dp),
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "校园网认证已过期，当前显示离线缓存；已缓存正文仍可直接阅读",
                        color = CCThemeColor.chargingText,
                        fontSize = 12.5.sp,
                        modifier = Modifier.weight(1f),
                    )
                    Spacer(Modifier.width(8.dp))
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(CCRadius.Full))
                            .background(CCThemeColor.chargingText.copy(alpha = 0.14f))
                            .clickablePressable(targetScale = CCMotion.BUTTON_PRESS_SCALE) {
                                haptics.light()
                                onRequestSchoolLogin()
                            }
                            .padding(horizontal = 10.dp, vertical = 5.dp),
                    ) {
                        Text("去登录", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = CCThemeColor.chargingText)
                    }
                }
            }
        } else if (!state.busy && (state.stale || state.error != null)) {
            SolidCard(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = CCSpace.Side, vertical = 4.dp),
            ) {
                Text(
                    text = if (state.stale) "当前显示的是本地离线缓存，刚才刷新失败。" else state.error.orEmpty(),
                    color = grey,
                    fontSize = 12.sp,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                )
            }
        }

        LazyColumn(
            state = listState,
            contentPadding = PaddingValues(horizontal = CCSpace.Side, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier.weight(1f).fillMaxWidth(),
        ) {
                if (filtered.isEmpty() && state.busy) {
                    item(key = "syncing") {
                        SolidCard(modifier = Modifier.fillMaxWidth()) {
                            Column(
                                modifier = Modifier.padding(20.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                val college = NoticeRegistry.getById(activeFilter)
                                Text(
                                    if (college != null) "正在同步${college.shortName}通知…" else "正在同步校园通知…",
                                    color = ink,
                                    fontWeight = FontWeight.Bold,
                                )
                                Text("首次拉取新订阅学院通常需要 1–3 秒，请稍候。", color = grey, fontSize = 13.sp)
                            }
                        }
                    }
                } else if (filtered.isEmpty()) {
                    item {
                        SolidCard(modifier = Modifier.fillMaxWidth()) {
                            Column(
                                modifier = Modifier.padding(20.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                Text(
                                    text = when {
                                        activeFilter == "unread" && search.isBlank() -> "没有未读通知"
                                        state.items.isEmpty() -> "没有取到通知"
                                        hasFilter -> "没有匹配的通知"
                                        else -> "当前筛选下没有通知"
                                    },
                                    fontWeight = FontWeight.Bold,
                                    color = ink,
                                )
                                Text(
                                    text = if (hasFilter) {
                                        "检查网络或稍后刷新。"
                                    } else {
                                        "教务处与各学院官网支持直连抓取，全校通知需先完成统一身份认证。"
                                    },
                                    fontSize = 13.sp,
                                    color = grey,
                                )
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    CCPrimaryButton(
                                        text = "立即刷新",
                                        fullWidth = false,
                                        onClick = {
                                            haptics.light()
                                            onRefresh()
                                        },
                                    )
                                    if (hasFilter) {
                                        CCSecondaryButton(
                                            text = "清除筛选",
                                            fullWidth = false,
                                            onClick = {
                                                haptics.light()
                                                filter = "all"
                                                search = ""
                                                searchOpen = false
                                            },
                                        )
                                    } else {
                                        CCSecondaryButton(
                                            text = "统一身份认证",
                                            fullWidth = false,
                                            onClick = {
                                                haptics.light()
                                                onRequestSchoolLogin()
                                            },
                                        )
                                    }
                                }
                            }
                        }
                    }
                } else {
                    // N-13：分组渲染（今天 / 近 7 天 / 更早），每组收进同一张 .notice-group-card
                    grouped.forEachIndexed { groupIndex, group ->
                        item(key = "group-${group.label}") {
                            NoticeGroupHeader(
                                label = group.label,
                                showMarkAll = groupIndex == 0 && unreadCount > 0,
                                onMarkAll = {
                                    haptics.light()
                                    onMarkAllRead(visibleItems.map { it.key })
                                    android.widget.Toast.makeText(
                                        context, "已将全部通知标为已读", android.widget.Toast.LENGTH_SHORT,
                                    ).show()
                                },
                            )
                        }
                        item(key = "group-card-${group.label}") {
                            val groupShape = RoundedCornerShape(16.dp)
                            val cardBg = if (dark) CCDarkColor.Card else CCColor.Card
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .then(
                                        if (dark) Modifier
                                        else Modifier.shadow(
                                            elevation = CCShadow.CardElevation,
                                            shape = groupShape,
                                            ambientColor = CCShadow.VioletGrey.copy(alpha = CCShadow.CardAlpha),
                                            spotColor = CCShadow.VioletGrey.copy(alpha = CCShadow.CardAlpha),
                                        ),
                                    )
                                    .clip(groupShape)
                                    .background(cardBg, groupShape)
                                    .border(1.dp, CCThemeColor.hairline, groupShape),
                            ) {
                                group.items.forEachIndexed { idx, item ->
                                    if (idx > 0) {
                                        Box(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(start = 30.dp)
                                                .height(1.dp)
                                                .background(CCThemeColor.hairline),
                                        )
                                    }
                                    val unread = item.key !in userPrefs.readNoticeKeys
                                    NoticeRow(
                                        item = item,
                                        unread = unread,
                                        onClick = {
                                            haptics.light()
                                            openedNotice = item
                                            onMarkRead(item.key)
                                        },
                                    )
                                }
                            }
                        }
                    }
                }

                item(key = "footer-note") {
                    Text(
                        text = "正文按需拉取并自动离线缓存在本机 · 已读状态本地保存",
                        color = grey,
                        fontSize = 11.5.sp,
                        textAlign = TextAlign.Center,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 12.dp),
                    )
                }
            }
    }

    if (showCollegePicker) {
        CollegeSubscriptionDialog(
            selected = userPrefs.subscribedColleges.toSet(),
            onDismiss = { showCollegePicker = false },
            onSave = { next ->
                showCollegePicker = false
                // 保序保存（参考端 sanitizeCollegeIds 保序）；Set 仅用于对话框勾选
                val ordered = userPrefs.subscribedColleges.filter { it in next } +
                    next.filter { it !in userPrefs.subscribedColleges }
                // N-08：取消订阅当前筛选学院时回到「全部」（`Subs.tsx:121-126`）
                if (NoticeRegistry.getById(filter) != null && filter !in ordered.toSet()) filter = "all"
                onSaveColleges(ordered)
            },
        )
    }

    openedNotice?.let { notice ->
        NoticeDetailDialog(
            item = notice,
            loadBody = loadBody,
            loadImage = loadImage,
            onRequestSchoolLogin = onRequestSchoolLogin,
            onDismiss = { openedNotice = null },
            loginEpoch = loginEpoch,
        )
    }
}

internal fun resolveNoticeSourceStyle(
    source: String,
    sourceName: String,
    dark: Boolean,
): Triple<String, Color, Color> {
    val college = NoticeRegistry.getById(source)
    val coreLabel = when (source) {
        "jwc" -> "教务处"
        "school" -> "全校通知"
        "news" -> "校园新闻"
        else -> null
    }
    val label = sourceName.trim().ifBlank { college?.shortName ?: coreLabel ?: source }
    val (bg, fg) = when {
        college != null -> if (dark) Color(0xFF30273D) to Color(0xFFCCB6E5) else Color(0xFFF1EDF7) to Color(0xFF654989)
        source == "jwc" -> if (dark) Color(0xFF242E48) to Color(0xFFB3C2ED) else Color(0xFFEDF0FA) to Color(0xFF374982)
        source == "school" -> if (dark) Color(0xFF203732) to Color(0xFFA4CFC3) else Color(0xFFE9F3EF) to Color(0xFF2D6457)
        source == "news" -> if (dark) Color(0xFF362D21) to Color(0xFFE1C49C) else Color(0xFFF7F0E5) to Color(0xFF77562C)
        else -> if (dark) CCDarkColor.Chip to CCDarkColor.Grey else CCColor.Chip to CCColor.Grey
    }
    return Triple(label, bg, fg)
}

@Composable
private fun noticeSourceStyle(item: NoticeItem): Triple<String, Color, Color> =
    resolveNoticeSourceStyle(item.source, item.sourceName, LocalIsDark.current)

/** N-13：一条通知行（`.notice-item-row`，置于同一分组卡内）。 */
@Composable
private fun NoticeRow(
    item: NoticeItem,
    unread: Boolean,
    onClick: () -> Unit,
) {
    val dark = LocalIsDark.current
    val reduced = LocalReducedMotion.current
    val ink = if (dark) CCDarkColor.Ink else CCColor.Ink
    val grey = if (dark) CCDarkColor.Grey else CCColor.Grey
    val (sourceName, badgeBg, badgeFg) = noticeSourceStyle(item)
    val shortDate = noticeShortDate(item.date)
    val dotAlpha by animateFloatAsState(
        targetValue = GlassVisuals.noticeDotAlpha(read = !unread),
        animationSpec = tween(CCMotion.duration(200, reduced)),
        label = "notice-unread-dot",
    )

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .semantics { contentDescription = (if (unread) "未读：" else "已读：") + item.title }
            .clickablePressable(targetScale = CCMotion.SCHEDULE_PRESS_SCALE, onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 13.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        // DS-12：6dp 圆点；已读淡出（200ms），不占用标题文字前缀
        Box(
            modifier = Modifier
                .size(GlassVisuals.noticeDotSizeDp.dp)
                .graphicsLayer { alpha = dotAlpha }
                .clip(CircleShape)
                .background(GlassVisuals.noticeDotColor(dark)),
        )
        Spacer(Modifier.width(10.dp))
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(
                text = item.title,
                fontWeight = if (unread) FontWeight.Bold else FontWeight.Medium,
                fontSize = 15.sp,
                color = if (unread) ink else grey,
                lineHeight = 21.sp,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = sourceName,
                    fontSize = 11.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = badgeFg,
                    modifier = Modifier
                        .clip(RoundedCornerShape(CCRadius.Full))
                        .background(badgeBg)
                        .padding(horizontal = 7.dp, vertical = 2.dp),
                )
                if (shortDate.isNotBlank()) {
                    Text(shortDate, fontSize = 12.sp, color = grey)
                }
            }
        }
        Spacer(Modifier.width(8.dp))
        Icon(
            imageVector = CCIcons.Arrow,
            contentDescription = null,
            tint = if (dark) CCDarkColor.Faint else CCColor.Faint,
            modifier = Modifier.size(14.dp),
        )
    }
}

/** N-13：分组头（`.notice-group-head`），首组且存在未读时右侧显示「全部已读」。 */
@Composable
private fun NoticeGroupHeader(
    label: String,
    showMarkAll: Boolean,
    onMarkAll: () -> Unit,
) {
    val dark = LocalIsDark.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 6.dp, bottom = 2.dp, start = 4.dp, end = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(
            text = label,
            fontSize = 13.sp,
            fontWeight = FontWeight.SemiBold,
            color = if (dark) CCDarkColor.Grey else CCColor.Grey,
        )
        if (showMarkAll) {
            Text(
                text = "全部已读",
                fontSize = 12.5.sp,
                fontWeight = FontWeight.SemiBold,
                color = CCThemeColor.iris,
                modifier = Modifier
                    .clip(RoundedCornerShape(CCRadius.Full))
                    .clickablePressable(targetScale = CCMotion.BUTTON_PRESS_SCALE, onClick = onMarkAll)
                    .padding(horizontal = 8.dp, vertical = 4.dp),
            )
        }
    }
}

// ─────────────────────────────────────────────────────────────────────────────
//  N-13：日期分组纯函数（可单测）
// ─────────────────────────────────────────────────────────────────────────────

/** 一个日期分组。 */
data class NoticeGroup(val label: String, val items: List<NoticeItem>)

/**
 * 按「今天 / 近 7 天 / 更早」分组（`Subs.tsx:94-107`）。
 *
 * 判定口径与参考端一致：`date == today` → 今天；`weekAgo <= date < today` → 近 7 天；
 * 其余（含未来日期、空日期）→ 更早。空组不返回。
 */
fun groupNoticesByDate(items: List<NoticeItem>, today: LocalDate): List<NoticeGroup> {
    val todayText = today.toString()
    val weekAgoText = today.minusDays(7).toString()
    val buckets = linkedMapOf(
        "今天" to mutableListOf<NoticeItem>(),
        "近 7 天" to mutableListOf<NoticeItem>(),
        "更早" to mutableListOf<NoticeItem>(),
    )
    for (item in items) {
        val date = item.date.trim()
        when {
            date == todayText -> buckets.getValue("今天").add(item)
            date >= weekAgoText && date < todayText -> buckets.getValue("近 7 天").add(item)
            else -> buckets.getValue("更早").add(item)
        }
    }
    return buckets.entries
        .filter { it.value.isNotEmpty() }
        .map { NoticeGroup(it.key, it.value) }
}

/** 短日期：今天 / 昨天 / MM/DD（`Subs.tsx:229-231`）；非 ISO 日期回退到原日期串里的 `MM/DD`。 */
fun noticeShortDate(date: String, today: LocalDate = LocalDate.now()): String {
    val d = date.trim()
    if (d.isEmpty()) return ""
    if (d == today.toString()) return "今天"
    if (d == today.minusDays(1).toString()) return "昨天"
    if (Regex("^\\d{4}-\\d{2}-\\d{2}$").matches(d)) return d.substring(5).replace('-', '/')
    return NoticeParser.noticeDate(d).takeIf { it.length == 10 }?.substring(5)?.replace('-', '/') ?: d
}

/**
 * N-12：学院搜索匹配（`CollegePickerModal.tsx:13-16`）。
 *
 * 对 [shortName] / [fullName] / [group] / [id] 四个字段做忽略大小写的子串匹配；
 * [term] 为空（已 trim）时命中全部学院。
 */
internal fun matchColleges(term: String): List<CollegeSource> {
    val q = term.trim().lowercase()
    return NoticeRegistry.COLLEGES.filter { c ->
        listOf(c.shortName, c.fullName, c.group, c.id).any { it.lowercase().contains(q) }
    }
}

// ─────────────────────────────────────────────────────────────────────────────
//  N-12：学院订阅弹层（`CollegePickerModal.tsx`）
// ─────────────────────────────────────────────────────────────────────────────

@Composable
private fun CollegeSubscriptionDialog(
    selected: Set<String>,
    onDismiss: () -> Unit,
    onSave: (Set<String>) -> Unit,
) {
    var draft by remember(selected) { mutableStateOf(selected.toList().filter { NoticeRegistry.getById(it) != null }) }
    var query by remember { mutableStateOf("") }
    val term = query.trim().lowercase()
    // N-12：4 字段匹配（shortName / fullName / group / id）
    val matches = remember(term) { matchColleges(term) }
    val atLimit = draft.size >= NoticeRegistry.MAX_SUBSCRIBED_COLLEGES
    val dark = LocalIsDark.current
    val reduced = LocalReducedMotion.current
    val haptics = LocalHaptics.current
    val ink = if (dark) CCDarkColor.Ink else CCColor.Ink
    val grey = if (dark) CCDarkColor.Grey else CCColor.Grey

    CCModal(
        title = "订阅学院通知",
        subtitle = "最多可选 ${NoticeRegistry.MAX_SUBSCRIBED_COLLEGES} 个学院或书院",
        onClose = onDismiss,
    ) { requestDismiss ->
        var focused by remember { mutableStateOf(false) }
        val borderColor by animateColorAsState(
            targetValue = if (focused) CCThemeColor.iris else CCThemeColor.hairline,
            animationSpec = tween(CCMotion.duration(160, reduced)),
            label = "college-search-border",
        )
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(40.dp)
                .clip(RoundedCornerShape(CCRadius.Full))
                .background(CCThemeColor.chip, RoundedCornerShape(CCRadius.Full))
                .border(1.dp, borderColor, RoundedCornerShape(CCRadius.Full))
                .padding(horizontal = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Icon(CCIcons.Search, contentDescription = null, tint = grey, modifier = Modifier.size(16.dp))
            Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
                if (query.isEmpty()) {
                    Text("搜索学院或书院名称，如 计算机、软件、丽正…", fontSize = 13.sp, color = grey, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                BasicTextField(
                    value = query,
                    onValueChange = { query = it },
                    singleLine = true,
                    textStyle = TextStyle(fontSize = 13.5.sp, color = ink),
                    cursorBrush = SolidColor(CCThemeColor.iris),
                    modifier = Modifier
                        .fillMaxWidth()
                        .onFocusChanged { focused = it.isFocused },
                )
            }
            if (query.isNotEmpty()) {
                Box(
                    modifier = Modifier
                        .size(22.dp)
                        .clip(CircleShape)
                        .clickablePressable(targetScale = CCMotion.CONTROL_PRESS_SCALE) {
                            haptics.light()
                            query = ""
                        },
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(CCIcons.Close, contentDescription = "清除搜索", tint = grey, modifier = Modifier.size(13.dp))
                }
            }
        }
        Spacer(Modifier.height(10.dp))
        // 已选摘要 + 清空
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = "已选 ${draft.size} / ${NoticeRegistry.MAX_SUBSCRIBED_COLLEGES}",
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold,
                color = CCThemeColor.iris,
                modifier = Modifier
                    .clip(RoundedCornerShape(CCRadius.Full))
                    .background(CCThemeColor.irisTint)
                    .padding(horizontal = 10.dp, vertical = 3.dp),
            )
            if (draft.isNotEmpty()) {
                Text(
                    "清空",
                    fontSize = 12.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = CCThemeColor.iris,
                    modifier = Modifier
                        .clip(RoundedCornerShape(CCRadius.Full))
                        .clickablePressable(targetScale = CCMotion.BUTTON_PRESS_SCALE) {
                            haptics.light()
                            draft = emptyList()
                        }
                        .padding(horizontal = 8.dp, vertical = 4.dp),
                )
            }
        }
        if (atLimit) {
            Spacer(Modifier.height(6.dp))
            Text("已达订阅上限，取消一个选项后可继续选择。", fontSize = 12.sp, color = CCThemeColor.roseInk)
        }
        if (matches.isEmpty()) {
            Spacer(Modifier.height(10.dp))
            Text("没有匹配的学院或书院", fontSize = 13.sp, color = grey)
        }
        Spacer(Modifier.height(6.dp))
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f, fill = false)
                .verticalScroll(rememberScrollState()),
        ) {
            NoticeRegistry.COLLEGE_GROUPS.forEach { group ->
                val colleges = matches.filter { it.group == group }
                if (colleges.isEmpty()) return@forEach
                Text(
                    text = group,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    color = CCThemeColor.iris,
                    modifier = Modifier.padding(top = 8.dp, bottom = 5.dp),
                )
                // 两列网格（`college-grid` repeat(2, 1fr)、gap 7px）
                colleges.chunked(2).forEach { rowColleges ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(7.dp),
                    ) {
                        rowColleges.forEach { col ->
                            val checked = col.id in draft
                            val enabled = !atLimit || checked
                            CollegeTile(
                                label = col.fullName,
                                checked = checked,
                                enabled = enabled,
                                onClick = {
                                    haptics.light()
                                    draft = if (checked) {
                                        draft - col.id
                                    } else if (draft.size < NoticeRegistry.MAX_SUBSCRIBED_COLLEGES) {
                                        draft + col.id
                                    } else {
                                        draft
                                    }
                                },
                                modifier = Modifier.weight(1f),
                            )
                        }
                        if (rowColleges.size == 1) {
                            Spacer(Modifier.weight(1f))
                        }
                    }
                    Spacer(Modifier.height(7.dp))
                }
            }
        }
        Spacer(Modifier.height(12.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            CCSecondaryButton(
                text = "取消",
                fullWidth = false,
                modifier = Modifier.weight(1f),
                onClick = {
                    haptics.light()
                    requestDismiss()
                },
            )
            CCPrimaryButton(
                text = "保存订阅",
                fullWidth = false,
                modifier = Modifier.weight(1f),
                onClick = {
                    haptics.medium()
                    onSave(draft.toSet())
                },
            )
        }
    }
}

/** `.college-tile`：两列卡片，选中时右侧显示 check。 */
@Composable
private fun CollegeTile(
    label: String,
    checked: Boolean,
    enabled: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val dark = LocalIsDark.current
    val reduced = LocalReducedMotion.current
    val ink = if (dark) CCDarkColor.Ink else CCColor.Ink
    val tileBg by animateColorAsState(
        targetValue = when {
            checked -> CCThemeColor.irisTint
            dark -> CCDarkColor.Chip
            else -> CCColor.Chip
        },
        animationSpec = tween(CCMotion.duration(150, reduced)),
        label = "college-tile-bg",
    )
    val tileBorder by animateColorAsState(
        targetValue = if (checked) CCThemeColor.iris.copy(alpha = 0.45f) else Color.Transparent,
        animationSpec = tween(CCMotion.duration(150, reduced)),
        label = "college-tile-border",
    )
    val shape = RoundedCornerShape(CCRadius.Thumb)
    Row(
        modifier = modifier
            .height(44.dp)
            .clip(shape)
            .background(tileBg, shape)
            .border(1.dp, tileBorder, shape)
            .clickablePressable(enabled = enabled, targetScale = CCMotion.BUTTON_PRESS_SCALE, onClick = onClick)
            .padding(horizontal = 11.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Text(
            text = label,
            fontSize = 12.5.sp,
            fontWeight = if (checked) FontWeight.SemiBold else FontWeight.Normal,
            color = if (enabled) ink else ink.copy(alpha = 0.4f),
            maxLines = 2,
            lineHeight = 16.sp,
            modifier = Modifier.weight(1f),
        )
        if (checked) {
            Icon(
                imageVector = CCIcons.Check,
                contentDescription = "已订阅",
                tint = CCThemeColor.iris,
                modifier = Modifier.size(15.dp),
            )
        }
    }
}

// ─────────────────────────────────────────────────────────────────────────────
//  N-11：正文详情（含 N-01 图片 / N-06 应用内打开）
// ─────────────────────────────────────────────────────────────────────────────

@Composable
fun NoticeDetailDialog(
    item: NoticeItem,
    loadBody: suspend (NoticeItem) -> NoticeBodyResult,
    loadImage: suspend (String, String?) -> ByteArray?,
    onRequestSchoolLogin: () -> Unit,
    onDismiss: () -> Unit,
    loginEpoch: Int = 0,
) {
    val context = LocalContext.current
    val haptics = LocalHaptics.current
    var body by remember { mutableStateOf<NoticeBody?>(null) }
    var failure by remember { mutableStateOf<NoticeBodyResult.Failure?>(null) }
    var loading by remember { mutableStateOf(true) }
    var reloadKey by remember { mutableStateOf(0) }

    val dark = LocalIsDark.current
    val ink = if (dark) CCDarkColor.Ink else CCColor.Ink
    val bodyColor = if (dark) CCDarkColor.Body else CCColor.Body
    val grey = if (dark) CCDarkColor.Grey else CCColor.Grey
    val (sourceName, badgeBg, badgeFg) = noticeSourceStyle(item)

    LaunchedEffect(item.key, reloadKey, loginEpoch) {
        loading = true
        failure = null
        when (val result = loadBody(item)) {
            is NoticeBodyResult.Success -> body = result.body
            is NoticeBodyResult.Failure -> {
                body = null
                failure = result
            }
        }
        loading = false
    }

    val targetUrl = failure?.sourceUrl?.takeIf(String::isNotBlank)
        ?: body?.sourceUrl?.takeIf(String::isNotBlank)
        ?: item.url
    val openOriginalLabel = if (shouldOpenNoticeInApp(item, targetUrl)) "在应用内打开原文" else "打开原文"

    CCModal(
        title = "通知正文",
        showCloseButton = true,
        onClose = onDismiss,
        maxHeightFraction = 0.90f,
    ) { _ ->
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f, fill = false)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                text = sourceName,
                fontSize = 11.5.sp,
                fontWeight = FontWeight.SemiBold,
                color = badgeFg,
                modifier = Modifier
                    .clip(RoundedCornerShape(CCRadius.Full))
                    .background(badgeBg)
                    .padding(horizontal = 8.dp, vertical = 3.dp),
            )
            Text(
                text = body?.title?.ifBlank { item.title } ?: item.title,
                fontSize = 20.sp,
                fontWeight = FontWeight.Bold,
                color = ink,
                lineHeight = 28.sp,
            )
            val dateText = body?.date?.ifBlank { item.date } ?: item.date
            Text(
                text = if (dateText.isNotBlank()) "$dateText · 已读" else "已读",
                fontSize = 13.sp,
                color = grey,
            )
            if (body?.mirrored == true) {
                Text(
                    "正文来自校园通知转载，标题已核对；原文来源：教务处。",
                    fontSize = 12.5.sp,
                    color = grey,
                )
            }

            val currentFailure = failure
            when {
                currentFailure != null -> NoticeFailureBlock(
                    failure = currentFailure,
                    openOriginalLabel = openOriginalLabel.takeIf { targetUrl.isNotBlank() },
                    onLogin = onRequestSchoolLogin,
                    onRetry = { reloadKey += 1 },
                    onOpenOriginal = {
                        openNoticeOriginal(context, item, targetUrl)
                    },
                )
                loading || body == null -> {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        CCShimmerBox(modifier = Modifier.fillMaxWidth().height(15.dp))
                        CCShimmerBox(modifier = Modifier.fillMaxWidth(0.92f).height(15.dp))
                        CCShimmerBox(modifier = Modifier.fillMaxWidth(0.78f).height(15.dp))
                        Text("正在读取正文…", fontSize = 13.sp, color = grey)
                    }
                }
                else -> {
                    val paras = body!!.paragraphs
                    // N-01：正文为空但只有图片时显示「正文以图片形式发布。」
                    if (paras.isEmpty() && body!!.images.isNotEmpty()) {
                        Text(
                            "正文以图片形式发布。",
                            fontSize = 15.5.sp,
                            color = bodyColor,
                            lineHeight = 24.sp,
                        )
                    } else if (paras.isEmpty() && body!!.attachments.isEmpty()) {
                        Text(
                            "这条通知没有返回可显示的正文。",
                            fontSize = 15.5.sp,
                            color = bodyColor,
                            lineHeight = 24.sp,
                        )
                    }
                    paras.forEach { p ->
                        Text(
                            text = p,
                            fontSize = 15.5.sp,
                            color = bodyColor,
                            lineHeight = 24.sp,
                        )
                    }
                    // N-01：正文图片（带 Referer 拉取，支持点击全屏缩放预览）
                    body!!.images.forEachIndexed { index, src ->
                        NoticeImage(
                            src = src,
                            alt = "${item.title} 正文图片 ${index + 1}",
                            referer = body!!.sourceUrl.ifBlank { item.url },
                            loadImage = loadImage,
                        )
                    }
                }
            }

            val attachments = body?.attachments.orEmpty()
            if (attachments.isNotEmpty()) {
                Spacer(Modifier.height(4.dp))
                Text("附件", fontWeight = FontWeight.Bold, fontSize = 15.sp, color = ink)
                attachments.forEach { att ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .background(CCThemeColor.chip)
                            .border(1.dp, CCThemeColor.hairline, RoundedCornerShape(14.dp))
                            .clickablePressable(targetScale = CCMotion.SCHEDULE_PRESS_SCALE) {
                                haptics.light()
                                openNoticeAttachment(context, item, att.url)
                            }
                            .padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Icon(Icons.Filled.AttachFile, contentDescription = null, tint = CCThemeColor.iris, modifier = Modifier.size(16.dp))
                        Text(att.name, fontSize = 14.sp, color = CCThemeColor.iris, modifier = Modifier.weight(1f))
                        Icon(CCIcons.Arrow, contentDescription = null, tint = grey, modifier = Modifier.size(13.dp))
                    }
                }
            }
        }
        if (failure == null && targetUrl.isNotBlank()) {
            Spacer(Modifier.height(12.dp))
            CCPrimaryButton(
                text = openOriginalLabel,
                onClick = {
                    haptics.light()
                    openNoticeOriginal(context, item, targetUrl)
                },
            )
        }
    }
}

/** N-11：详情失败态（`App.tsx:2314-2331`）。 */
@Composable
private fun NoticeFailureBlock(
    failure: NoticeBodyResult.Failure,
    openOriginalLabel: String?,
    onLogin: () -> Unit,
    onRetry: () -> Unit,
    onOpenOriginal: () -> Unit,
) {
    val haptics = LocalHaptics.current
    Surface(
        color = CCThemeColor.chargingBg,
        shape = RoundedCornerShape(CCRadius.Tile),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(failure.message, color = CCThemeColor.chargingText, fontSize = 13.5.sp)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (failure.failure == "auth") {
                    CCPrimaryButton(
                        text = "登录科大 VPN 后重试",
                        fullWidth = false,
                        onClick = {
                            haptics.light()
                            onLogin()
                        },
                    )
                    CCSecondaryButton(
                        text = "重新加载",
                        fullWidth = false,
                        onClick = {
                            haptics.light()
                            onRetry()
                        },
                    )
                } else if (failure.failure == "parse" && openOriginalLabel != null) {
                    CCPrimaryButton(
                        text = openOriginalLabel,
                        fullWidth = false,
                        onClick = {
                            haptics.light()
                            onOpenOriginal()
                        },
                    )
                } else {
                    CCPrimaryButton(
                        text = "重新加载",
                        fullWidth = false,
                        onClick = {
                            haptics.light()
                            onRetry()
                        },
                    )
                }
            }
        }
    }
}

/** N-01：正文图片（`App.tsx:169-283` 的 `NoticeImage`），支持点击放大全屏预览与保存相册。 */
@Composable
private fun NoticeImage(
    src: String,
    alt: String,
    referer: String?,
    loadImage: suspend (String, String?) -> ByteArray?,
) {
    val dark = LocalIsDark.current
    val haptics = LocalHaptics.current
    val grey = if (dark) CCDarkColor.Grey else CCColor.Grey
    var bitmap by remember(src) { mutableStateOf<android.graphics.Bitmap?>(null) }
    var failed by remember(src) { mutableStateOf(false) }
    var loadingImage by remember(src) { mutableStateOf(true) }
    var lightboxOpen by remember(src) { mutableStateOf(false) }
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val media = cn.edu.haust.campusassistant.core.capability.CampusMedia
    fun saveImage() {
        val image = bitmap ?: return
        scope.launch {
            val saved = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                runCatching {
                    val png = java.io.ByteArrayOutputStream()
                    check(image.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, png))
                    png.toByteArray().inputStream().use {
                        media.savePicture(context, "校园通知-" + src.hashCode().toUInt() + ".png", "image/png", it)
                    }
                }.isSuccess
            }
            if (saved) haptics.success() else haptics.error()
            android.widget.Toast.makeText(context, if (saved) "已保存至相册" else "图片保存失败", android.widget.Toast.LENGTH_SHORT).show()
        }
    }
    val requestSave = androidx.activity.compose.rememberLauncherForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts.RequestPermission(),
    ) { allowed -> if (allowed) saveImage() }

    LaunchedEffect(src, referer) {
        loadingImage = true
        failed = false
        val bytes = loadImage(src, referer)
        if (bytes == null) {
            failed = true
        } else {
            bitmap = runCatching {
                android.graphics.BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
            }.getOrNull()
            if (bitmap == null) failed = true
        }
        loadingImage = false
    }

    when {
        failed -> {
            Text(
                "图片加载失败，可点击下方「打开原文网页」查看",
                fontSize = 12.sp,
                color = grey,
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(CCRadius.Thumb))
                    .background(if (dark) CCDarkColor.Chip else CCColor.Chip)
                    .padding(horizontal = 12.dp, vertical = 10.dp),
            )
        }
        loadingImage || bitmap == null -> {
            CCShimmerBox(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(140.dp),
                shape = RoundedCornerShape(CCRadius.Thumb),
            )
        }
        else -> {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(CCRadius.Thumb))
                        .clickablePressable(targetScale = 0.985f) {
                            haptics.light()
                            lightboxOpen = true
                        },
                ) {
                    androidx.compose.foundation.Image(
                        bitmap = bitmap!!.asImageBitmap(),
                        contentDescription = alt,
                        contentScale = ContentScale.FillWidth,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "点击放大",
                        fontSize = 12.sp,
                        color = grey,
                        modifier = Modifier.weight(1f),
                    )
                    Text(
                        text = "保存图片",
                        fontSize = 12.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = CCThemeColor.iris,
                        modifier = Modifier
                            .clip(RoundedCornerShape(CCRadius.Full))
                            .clickablePressable(targetScale = CCMotion.BUTTON_PRESS_SCALE) {
                                haptics.light()
                                if (media.needsWritePermission(context)) requestSave.launch(media.LEGACY_STORAGE_PERMISSION)
                                else saveImage()
                            }
                            .padding(horizontal = 10.dp, vertical = 4.dp),
                    )
                }
            }
            if (lightboxOpen) {
                ZoomableNoticeImageDialog(
                    bitmap = bitmap!!,
                    alt = alt,
                    onDismiss = { lightboxOpen = false },
                )
            }
        }
    }
}

@Composable
private fun ZoomableNoticeImageDialog(
    bitmap: android.graphics.Bitmap,
    alt: String,
    onDismiss: () -> Unit,
) {
    val haptics = LocalHaptics.current
    var scale by remember { mutableFloatStateOf(1f) }
    var offsetX by remember { mutableFloatStateOf(0f) }
    var offsetY by remember { mutableFloatStateOf(0f) }
    var imageSize by remember { mutableStateOf(IntSize.Zero) }

    fun imageBounds(viewport: IntSize): Rect {
        if (imageSize == IntSize.Zero) return Rect.Zero
        val fit = minOf(imageSize.width.toFloat() / bitmap.width, imageSize.height.toFloat() / bitmap.height)
        val width = bitmap.width * fit * scale
        val height = bitmap.height * fit * scale
        val left = (viewport.width - width) / 2 + offsetX
        val top = (viewport.height - height) / 2 + offsetY
        return Rect(left, top, left + width, top + height)
    }

    fun panWithin(viewport: IntSize, position: Offset) {
        val bounds = imageBounds(viewport)
        val limitX = ((bounds.width - viewport.width) / 2).coerceAtLeast(0f)
        val limitY = ((bounds.height - viewport.height) / 2).coerceAtLeast(0f)
        offsetX = position.x.coerceIn(-limitX, limitX)
        offsetY = position.y.coerceIn(-limitY, limitY)
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false),
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color(0xEB07080D))
                .pointerInput(bitmap) {
                    detectTransformGestures { centroid, pan, zoom, _ ->
                        val nextScale = (scale * zoom).coerceIn(1f, 4f)
                        val center = Offset(size.width / 2f, size.height / 2f)
                        val offset = Offset(offsetX, offsetY)
                        val adjusted = offset + pan + (offset + center - centroid) * (nextScale / scale - 1f)
                        scale = nextScale
                        panWithin(size, adjusted)
                    }
                }
                .pointerInput(bitmap, onDismiss) {
                    detectTapGestures(
                        onTap = { point ->
                            if (scale <= 1.01f && !imageBounds(size).contains(point)) onDismiss()
                        },
                        onDoubleTap = { point ->
                            if (scale > 1.1f) {
                                scale = 1f
                                panWithin(size, Offset.Zero)
                            } else if (imageBounds(size).contains(point)) {
                                scale = 2.2f
                                val center = Offset(size.width / 2f, size.height / 2f)
                                panWithin(size, (center - point) * 1.2f)
                            }
                        },
                    )
                },
            contentAlignment = Alignment.Center,
        ) {
            androidx.compose.foundation.Image(
                bitmap = bitmap.asImageBitmap(),
                contentDescription = alt,
                contentScale = ContentScale.Fit,
                modifier = Modifier
                    .fillMaxWidth()
                    .onSizeChanged { imageSize = it }
                    .graphicsLayer {
                        scaleX = scale
                        scaleY = scale
                        translationX = offsetX
                        translationY = offsetY
                    },
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .align(Alignment.TopCenter)
                    .windowInsetsPadding(WindowInsets.statusBars)
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                horizontalArrangement = Arrangement.End,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    modifier = Modifier
                        .size(36.dp)
                        .clip(CircleShape)
                        .background(Color(0x24FFFFFF))
                        .border(1.dp, Color(0x38FFFFFF), CircleShape)
                        .clickablePressable(targetScale = CCMotion.CONTROL_PRESS_SCALE) {
                            haptics.light()
                            onDismiss()
                        },
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(CCIcons.Close, contentDescription = "关闭预览", tint = Color.White, modifier = Modifier.size(18.dp))
                }
            }
            Box(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .windowInsetsPadding(WindowInsets.navigationBars)
                    .padding(bottom = 16.dp)
                    .clip(RoundedCornerShape(CCRadius.Full))
                    .background(Color(0x1FFFFFFF))
                    .padding(horizontal = 12.dp, vertical = 5.dp),
            ) {
                Text(
                    text = "双指捏合或双击放大 · 点击空白处关闭",
                    fontSize = 12.sp,
                    color = Color(0xD9FFFFFF),
                )
            }
        }
    }
}

// ─────────────────────────────────────────────────────────────────────────────
//  N-06：应用内打开（WebView）与外部打开
// ─────────────────────────────────────────────────────────────────────────────

/** 打开通知原文：`jwc` / `-haust-edu-cn-s` / `webvpn` / 学院域 → 应用内 WebView，其余外跳浏览器。 */
internal fun openNoticeOriginal(context: android.content.Context, item: NoticeItem, url: String) {
    val target = url.ifBlank { item.url }
    if (target.isBlank()) return
    if (shouldOpenNoticeInApp(item, target)) {
        openInAppWebView(context, target, if (item.source == "jwc") "教务处通知原文" else "通知原文")
        return
    }
    runCatching {
        context.startActivity(android.content.Intent(android.content.Intent.ACTION_VIEW, android.net.Uri.parse(target)))
    }
}

/** 打开附件：校内域走应用内，其余外跳浏览器（`App.tsx:2299-2306`）。 */
internal fun openNoticeAttachment(context: android.content.Context, item: NoticeItem, url: String) {
    if (url.isBlank()) return
    if (shouldOpenAttachmentInApp(item, url)) {
        openInAppWebView(context, url, "通知附件")
    } else {
        runCatching {
            context.startActivity(android.content.Intent(android.content.Intent.ACTION_VIEW, android.net.Uri.parse(url)))
        }
    }
}

/**
 * App 层可注入的应用内浏览器实现（`feature:notices` 不依赖 `feature:study` 的 WebView）。
 *
 * 由 app 层在 `CampusChargeApp` 启动时设置：`noticesBrowserLauncher = { url, title -> ... }`。
 * 默认回退到系统浏览器，保证模块可独立编译与测试。
 */
@Volatile
var noticesBrowserLauncher: ((String, String) -> Unit)? = null

private fun openInAppWebView(context: android.content.Context, url: String, title: String) {
    val launcher = noticesBrowserLauncher
    if (launcher != null) {
        launcher(url, title)
        return
    }
    runCatching {
        context.startActivity(
            android.content.Intent(android.content.Intent.ACTION_VIEW, android.net.Uri.parse(url))
                .addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK),
        )
    }
}
