package cn.edu.haust.campusassistant.feature.notices

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.horizontalScroll
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AttachFile
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DoneAll
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import kotlinx.coroutines.launch
import cn.edu.haust.campusassistant.core.datastore.AppPrefs
import cn.edu.haust.campusassistant.core.datastore.UserPreferences
import cn.edu.haust.campusassistant.core.design.component.CCSegmentSize
import cn.edu.haust.campusassistant.core.design.component.CCSegmented
import cn.edu.haust.campusassistant.core.design.component.SolidCard
import cn.edu.haust.campusassistant.core.design.icon.CCIcons
import cn.edu.haust.campusassistant.core.design.theme.GlassVisuals
import cn.edu.haust.campusassistant.core.design.theme.LocalIsDark
import cn.edu.haust.campusassistant.core.design.token.CCColor
import cn.edu.haust.campusassistant.core.design.token.CCDarkColor
import cn.edu.haust.campusassistant.core.design.token.CCThemeColor
import cn.edu.haust.campusassistant.core.design.token.CCRadius
import cn.edu.haust.campusassistant.core.design.token.CCSpace
import java.time.LocalDate

/** 通知页缩略图占位尺寸（`api.ts:257` 的 140px 高度）；正文图按原始比例展示。 */
private const val PULL_THRESHOLD_DP = 56
private const val PULL_MAX_DP = 104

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
    /** 仅 debug 预览：进入即打开学院选择器。 */
    initialShowCollegePicker: Boolean = false,
    /** v0.3.5：页头返回按钮（通知子页）。null = 不显示（旧版作为一级 tab 时）。 */
    onBack: (() -> Unit)? = null,
) {
    val dark = LocalIsDark.current
    val ink = if (dark) CCDarkColor.Ink else CCColor.Ink
    val grey = if (dark) CCDarkColor.Grey else CCColor.Grey

    var filter by remember { mutableStateOf("all") }
    var search by remember { mutableStateOf("") }
    var showCollegePicker by remember { mutableStateOf(initialShowCollegePicker) }
    var openedNotice by remember { mutableStateOf<NoticeItem?>(null) }
    // N-14：下拉位移（dp）与下拉刷新状态
    var pullPx by remember { mutableFloatStateOf(0f) }
    var refreshingByPull by remember { mutableStateOf(false) }
    val listState = rememberLazyListState()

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

    // N-08：取消订阅的学院不再展示
    val visibleItems = remember(state.items, subscribedIds) {
        state.items.filter { item ->
            NoticeRegistry.getById(item.source) == null || item.source in subscribedIds
        }
    }

    val unreadCount = remember(visibleItems, userPrefs.readNoticeKeys) {
        visibleItems.count { it.key !in userPrefs.readNoticeKeys }
    }

    val filtered = remember(visibleItems, filter, search, userPrefs.readNoticeKeys) {
        val q = search.trim()
        visibleItems.filter { item ->
            val matchCat = when (filter) {
                "all" -> true
                "unread" -> item.key !in userPrefs.readNoticeKeys
                else -> item.source == filter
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
    val hasFilter = search.isNotBlank() || filter != "all"

    Column(modifier = Modifier.fillMaxSize()) {
        // 页头全宽出血（`.ag-header { margin: 0 -16px }`），内部自带 16dp 横向内边距。
        cn.edu.haust.campusassistant.core.design.component.CCPageHeader(
            title = "校园通知",
            subtitle = if (unreadCount > 0) {
                "$unreadCount 条未读"
            } else {
                "全部已读 · 共 ${visibleItems.size} 条"
            },
            onRefresh = onRefresh,
            onBack = onBack,
            refreshBusy = state.busy,
            extra = if (unreadCount > 0) {
                {
                    cn.edu.haust.campusassistant.core.design.component.CCGlassIconButton(
                        icon = Icons.Filled.DoneAll,
                        contentDescription = "全部已读",
                        onClick = { onMarkAllRead(visibleItems.map { it.key }) },
                    )
                }
            } else {
                null
            },
        )

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = CCSpace.Side),
        ) {
            OutlinedTextField(
                value = search,
                onValueChange = { search = it },
                placeholder = { Text("搜索标题或发布部门…") },
                leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                trailingIcon = if (search.isNotEmpty()) {
                    {
                        IconButton(onClick = { search = "" }) {
                            Icon(Icons.Filled.Close, contentDescription = "清除搜索", tint = grey)
                        }
                    }
                } else {
                    null
                },
                singleLine = true,
                shape = RoundedCornerShape(CCRadius.Card),
                modifier = Modifier.fillMaxWidth(),
            )

            Spacer(Modifier.height(8.dp))

            // 通知来源分组：核心来源 + 已订阅学院
            val coreChannels = listOf(
                "all" to "全部",
                "unread" to if (unreadCount > 0) "未读 $unreadCount" else "未读",
                "jwc" to "教务处",
                "school" to "全校",
                "news" to "新闻",
            )
            val activeChannel = if (coreChannels.any { it.first == filter }) filter else "all"
            CCSegmented(
                options = coreChannels,
                selected = activeChannel,
                onSelect = { filter = it },
                modifier = Modifier.fillMaxWidth(),
                size = CCSegmentSize.Sm,
            )

            if (subscribedColleges.isNotEmpty()) {
                Spacer(Modifier.height(8.dp))
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    subscribedColleges.forEach { col ->
                        FilterChip(
                            selected = filter == col.id,
                            onClick = { filter = col.id },
                            label = { Text(col.shortName) },
                        )
                    }
                }
            }

            Spacer(Modifier.height(6.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                TextButton(onClick = { showCollegePicker = true }) {
                    Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text(
                        if (subscribedColleges.isEmpty()) "学院" else "学院(${subscribedColleges.size})",
                    )
                }
            }
        }

        // N-07：认证过期横幅（portal 与其它来源分开说明）
        if (state.error != null) {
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
                        text = state.error.orEmpty(),
                        color = CCThemeColor.chargingText,
                        fontSize = 12.5.sp,
                        modifier = Modifier.weight(1f),
                    )
                    if (state.authRequired) {
                        TextButton(onClick = onRequestSchoolLogin) { Text("去登录") }
                    }
                }
            }
        }

        // N-14：下拉刷新指示器（阈值比较同样是 px，见 pullToRefresh）
        PullRefreshIndicator(
            pullPx = pullPx,
            thresholdPx = PULL_THRESHOLD_DP * LocalDensity.current.density,
            refreshing = state.busy || refreshingByPull,
            modifier = Modifier.fillMaxWidth(),
        )

        LazyColumn(
            state = listState,
            contentPadding = PaddingValues(horizontal = CCSpace.Side, vertical = 6.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier
                .weight(1f)
                .pullToRefresh(
                    atTop = { listState.firstVisibleItemIndex == 0 && listState.firstVisibleItemScrollOffset == 0 },
                    onRefresh = {
                        refreshingByPull = true
                        onRefresh()
                        refreshingByPull = false
                    },
                    onPull = { pullPx = it },
                    enabled = !state.busy,
                ),
        ) {
            if (filtered.isEmpty() && !state.busy) {
                item {
                    SolidCard(modifier = Modifier.fillMaxWidth()) {
                        Column(
                            modifier = Modifier.padding(20.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Text(
                                text = when {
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
                                OutlinedButton(onClick = onRefresh) {
                                    Text("立即刷新")
                                }
                                if (hasFilter) {
                                    TextButton(onClick = {
                                        filter = "all"
                                        search = ""
                                    }) {
                                        Text("清除筛选")
                                    }
                                } else {
                                    TextButton(onClick = onRequestSchoolLogin) {
                                        Text("统一身份认证")
                                    }
                                }
                            }
                        }
                    }
                }
            } else {
                // N-13：分组渲染（今天 / 近 7 天 / 更早）
                grouped.forEachIndexed { groupIndex, group ->
                    item(key = "group-${group.label}") {
                        NoticeGroupHeader(
                            label = group.label,
                            showMarkAll = groupIndex == 0 && unreadCount > 0,
                            onMarkAll = { onMarkAllRead(visibleItems.map { it.key }) },
                        )
                    }
                    items(group.items, key = { it.key }) { item ->
                        val unread = item.key !in userPrefs.readNoticeKeys
                        NoticeRow(
                            item = item,
                            unread = unread,
                            onClick = {
                                openedNotice = item
                                onMarkRead(item.key)
                            },
                        )
                    }
                }
            }

            item(key = "footer-note") {
                Text(
                    text = "正文按需拉取并自动离线缓存在本机 · 已读状态本地保存",
                    color = grey,
                    fontSize = 11.5.sp,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 10.dp),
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
        )
    }
}

/** N-13：一条通知行（`Subs.tsx:222-247` 的 `.notice-item-row`）。 */
@Composable
private fun NoticeRow(
    item: NoticeItem,
    unread: Boolean,
    onClick: () -> Unit,
) {
    val dark = LocalIsDark.current
    val ink = if (dark) CCDarkColor.Ink else CCColor.Ink
    val grey = if (dark) CCDarkColor.Grey else CCColor.Grey
    val college = NoticeRegistry.getById(item.source)
    val coreLabel = when (item.source) {
        "jwc" -> "教务处"
        "school" -> "全校通知"
        "news" -> "校园新闻"
        else -> null
    }
    val sourceName = item.sourceName.trim().ifBlank { college?.shortName ?: coreLabel ?: item.source }
    val shortDate = noticeShortDate(item.date)

    SolidCard(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalAlignment = Alignment.Top,
        ) {
            // DS-12：6dp 圆点、top 8dp；已读 alpha=0 完全隐藏；深色用 #8f85ff
            Box(
                modifier = Modifier
                    .padding(top = GlassVisuals.noticeDotTopDp.dp)
                    .size(GlassVisuals.noticeDotSizeDp.dp)
                    .graphicsLayer {
                        alpha = GlassVisuals.noticeDotAlpha(read = !unread)
                    }
                    .clip(CircleShape)
                    .background(
                        if (!unread) Color.Transparent else GlassVisuals.noticeDotColor(dark),
                    ),
            )
            Spacer(Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    // N-13：行前缀「已读：/未读：」
                    text = (if (unread) "未读：" else "已读：") + item.title,
                    fontWeight = if (unread) FontWeight.Bold else FontWeight.Medium,
                    fontSize = 15.sp,
                    color = ink,
                    lineHeight = 21.sp,
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis,
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = sourceName,
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = if (college != null) CCThemeColor.hueTeal else CCThemeColor.iris,
                            modifier = Modifier
                                .clip(RoundedCornerShape(CCRadius.Full))
                                .background(
                                    if (college != null) CCThemeColor.hueTealTint else CCThemeColor.irisTint,
                                )
                                .padding(horizontal = 7.dp, vertical = 2.dp),
                        )
                        if (shortDate.isNotBlank()) {
                            Text(shortDate, fontSize = 12.sp, color = grey)
                        }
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
            .padding(top = 6.dp, bottom = 2.dp),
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
            TextButton(onClick = onMarkAll) {
                Text(
                    text = "全部已读",
                    fontSize = 12.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = CCThemeColor.iris,
                )
            }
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
    val ink = if (dark) CCDarkColor.Ink else CCColor.Ink
    val grey = if (dark) CCDarkColor.Grey else CCColor.Grey

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("订阅学院通知") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    placeholder = { Text("搜索学院或书院名称，如 计算机、软件、丽正…") },
                    leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                    trailingIcon = if (query.isNotEmpty()) {
                        { IconButton(onClick = { query = "" }) { Icon(Icons.Filled.Close, contentDescription = "清除搜索") } }
                    } else {
                        null
                    },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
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
                            .padding(horizontal = 9.dp, vertical = 3.dp),
                    )
                    if (draft.isNotEmpty()) {
                        TextButton(onClick = { draft = emptyList() }) {
                            Text("清空", fontSize = 12.5.sp, color = CCThemeColor.iris)
                        }
                    }
                }
                if (atLimit) {
                    Text("已达订阅上限，取消一个选项后可继续选择。", fontSize = 12.sp, color = CCThemeColor.roseInk)
                }
                if (matches.isEmpty()) {
                    Text("没有匹配的学院或书院", fontSize = 13.sp, color = grey)
                }
                Column(
                    modifier = Modifier
                        .height(340.dp)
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
                            modifier = Modifier.padding(top = 8.dp, bottom = 4.dp),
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
            }
        },
        confirmButton = {
            TextButton(onClick = { onSave(draft.toSet()) }) { Text("保存订阅") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("取消") }
        },
    )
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
    val ink = if (dark) CCDarkColor.Ink else CCColor.Ink
    Row(
        modifier = modifier
            .height(44.dp)
            .clip(RoundedCornerShape(CCRadius.Thumb))
            .background(
                when {
                    checked -> CCThemeColor.irisTint
                    dark -> CCDarkColor.Chip
                    else -> CCColor.Chip
                },
            )
            .then(if (enabled) Modifier.clickable(onClick = onClick) else Modifier)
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
private fun NoticeDetailDialog(
    item: NoticeItem,
    loadBody: suspend (NoticeItem) -> NoticeBodyResult,
    loadImage: suspend (String, String?) -> ByteArray?,
    onRequestSchoolLogin: () -> Unit,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    var body by remember { mutableStateOf<NoticeBody?>(null) }
    var failure by remember { mutableStateOf<NoticeBodyResult.Failure?>(null) }
    var loading by remember { mutableStateOf(true) }
    var reloadKey by remember { mutableStateOf(0) }

    val dark = LocalIsDark.current
    val ink = if (dark) CCDarkColor.Ink else CCColor.Ink
    val bodyColor = if (dark) CCDarkColor.Body else CCColor.Body
    val grey = if (dark) CCDarkColor.Grey else CCColor.Grey

    LaunchedEffect(item.key, reloadKey) {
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

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Surface(
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.statusBars)
                .windowInsetsPadding(WindowInsets.navigationBars),
            color = if (dark) CCDarkColor.Page else CCColor.Page,
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Filled.Close, contentDescription = "关闭", tint = ink)
                    }
                    Text(item.sourceName, fontWeight = FontWeight.SemiBold, fontSize = 15.sp, color = ink)
                    // N-06：优先 body.sourceUrl；haust/webvpn/jwc 域走应用内 WebView
                    IconButton(
                        onClick = {
                            val target = body?.sourceUrl?.takeIf { it.isNotBlank() } ?: item.url
                            if (target.isNotBlank()) {
                                openNoticeOriginal(context, item, target)
                            }
                        },
                    ) {
                        Icon(Icons.AutoMirrored.Filled.OpenInNew, contentDescription = "打开原文", tint = CCThemeColor.iris)
                    }
                }
                if (loading) {
                    LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                }
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = 18.dp, vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Text(
                        text = body?.title?.ifBlank { item.title } ?: item.title,
                        fontSize = 20.sp,
                        fontWeight = FontWeight.Bold,
                        color = ink,
                        lineHeight = 28.sp,
                    )
                    Text(
                        text = listOf(item.sourceName, item.dept, body?.date?.ifBlank { item.date } ?: item.date)
                            .distinct()
                            .filter(String::isNotBlank)
                            .joinToString(" · "),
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
                            item = item,
                            // 参考端 `App.tsx:2314-2320`：「登录科大 VPN 后重试」走统一认证，
                            // 「重新加载」才重跑正文抓取；认证成功后由外层回灌刷新。
                            onLogin = onRequestSchoolLogin,
                            onRetry = { reloadKey += 1 },
                            onOpenOriginal = {
                                openNoticeOriginal(context, item, body?.sourceUrl?.ifBlank { item.url } ?: item.url)
                            },
                        )
                        body == null -> Text("正在读取正文…", fontSize = 14.sp, color = grey)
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
                            // N-01：正文图片（带 Referer 拉取，失败提示可点开原文）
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
                        Spacer(Modifier.height(6.dp))
                        Text("附件", fontWeight = FontWeight.Bold, fontSize = 15.sp, color = ink)
                        attachments.forEach { att ->
                            SolidCard(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        // N-06：附件同样优先应用内打开
                                        openNoticeAttachment(context, item, att.url)
                                    },
                            ) {
                                Row(
                                    modifier = Modifier.padding(12.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    Icon(Icons.Filled.AttachFile, contentDescription = null, tint = CCThemeColor.iris)
                                    Text(att.name, fontSize = 14.sp, color = CCThemeColor.iris, modifier = Modifier.weight(1f))
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

/** N-11：详情失败态（`App.tsx:2314-2331`）。 */
@Composable
private fun NoticeFailureBlock(
    failure: NoticeBodyResult.Failure,
    item: NoticeItem,
    onLogin: () -> Unit,
    onRetry: () -> Unit,
    onOpenOriginal: () -> Unit,
) {
    Surface(
        color = CCThemeColor.chargingBg,
        shape = RoundedCornerShape(CCRadius.Tile),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(failure.message, color = CCThemeColor.chargingText, fontSize = 13.5.sp)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (failure.failure == "auth") {
                    OutlinedButton(onClick = onLogin) { Text("登录科大 VPN 后重试") }
                    OutlinedButton(onClick = onRetry) { Text("重新加载") }
                } else if (failure.failure == "parse") {
                    OutlinedButton(onClick = onOpenOriginal) { Text("在应用内打开原文") }
                } else {
                    OutlinedButton(onClick = onRetry) { Text("重新加载") }
                }
            }
        }
    }
}

/** N-01：正文图片（`App.tsx:169-283` 的 `NoticeImage`）。 */
@Composable
private fun NoticeImage(
    src: String,
    alt: String,
    referer: String?,
    loadImage: suspend (String, String?) -> ByteArray?,
) {
    val dark = LocalIsDark.current
    val grey = if (dark) CCDarkColor.Grey else CCColor.Grey
    var bitmap by remember(src) { mutableStateOf<android.graphics.Bitmap?>(null) }
    var failed by remember(src) { mutableStateOf(false) }
    var loadingImage by remember(src) { mutableStateOf(true) }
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
                "图片加载失败，可点击下方「打开原文」查看",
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
            // `api.ts:253-271` 的「正在加载图片…」占位（140 高、圆角 10、浅底）
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(140.dp)
                    .clip(RoundedCornerShape(CCRadius.Thumb))
                    .background(if (dark) CCDarkColor.Chip else CCColor.Chip),
                contentAlignment = Alignment.Center,
            ) {
                Text("正在加载图片…", fontSize = 12.sp, color = grey)
            }
        }
        else -> {
            Column {
                androidx.compose.foundation.Image(
                    bitmap = bitmap!!.asImageBitmap(),
                    contentDescription = alt,
                    contentScale = ContentScale.FillWidth,
                    modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(CCRadius.Thumb)),
                )
                TextButton({
                    if (media.needsWritePermission(context)) requestSave.launch(media.LEGACY_STORAGE_PERMISSION)
                    else saveImage()
                }, Modifier.align(Alignment.End)) { Text("保存图片") }
            }
        }
    }
}

// ─────────────────────────────────────────────────────────────────────────────
//  N-14：下拉刷新（`PullToRefresh.tsx` 的 Compose 等价物）
// ─────────────────────────────────────────────────────────────────────────────

/**
 * 下拉刷新手势修饰符（对齐 `PullToRefresh.tsx:4-110`）：
 * - 阈值 56dp、上限 104dp、阻尼 `min(104, dy*0.52/(1+dy/340))`；
 * - 仅在列表滚动到顶部（[atTop]）时生效，正常向上滚动不受影响；
 * - 松手且超过阈值时才触发 [onRefresh]；否则回弹。
 */
private fun Modifier.pullToRefresh(
    atTop: () -> Boolean,
    onRefresh: () -> Unit,
    onPull: (Float) -> Unit,
    enabled: Boolean,
): Modifier = this.then(
    Modifier.pointerInput(enabled) {
        if (!enabled) return@pointerInput
        val thresholdPx = PULL_THRESHOLD_DP * density
        val maxPx = PULL_MAX_DP * density
        var total = 0f
        detectVerticalDragGestures(
            onDragStart = {
                total = 0f
                onPull(0f)
            },
            onVerticalDrag = { change, dy ->
                if (!atTop()) {
                    if (total > 0f) {
                        total = 0f
                        onPull(0f)
                    }
                    return@detectVerticalDragGestures
                }
                total += dy
                if (total < 0f) total = 0f
                onPull(dampPull(total, maxPx))
                change.consume()
            },
            onDragEnd = {
                val pull = dampPull(total, maxPx)
                total = 0f
                onPull(0f)
                if (pull >= thresholdPx) onRefresh()
            },
            onDragCancel = {
                total = 0f
                onPull(0f)
            },
        )
    },
)

/** 阻尼公式（`PullToRefresh.tsx:7-10`）。 */
internal fun dampPull(dy: Float, maxPx: Float): Float {
    if (dy <= 0f) return 0f
    return minOf(maxPx, (dy * 0.52f) / (1f + dy / 340f))
}

/** 下拉指示器（`PullToRefresh.tsx:112-131` 的 `ptr-indicator`）。 */
@Composable
private fun PullRefreshIndicator(
    pullPx: Float,
    thresholdPx: Float,
    refreshing: Boolean,
    modifier: Modifier = Modifier,
) {
    val dark = LocalIsDark.current
    val grey = if (dark) CCDarkColor.Grey else CCColor.Grey
    if (pullPx <= 6f && !refreshing) return
    Row(
        modifier = modifier
            .height(34.dp)
            .padding(top = 2.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (refreshing) {
            CircularProgressIndicator(
                modifier = Modifier.size(14.dp),
                strokeWidth = 2.dp,
                color = CCThemeColor.iris,
            )
            Spacer(Modifier.width(6.dp))
            Text("正在刷新…", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = CCThemeColor.iris)
        } else {
            Text(
                text = if (pullPx >= thresholdPx) "松开立即刷新" else "下拉刷新",
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold,
                color = grey,
            )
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
