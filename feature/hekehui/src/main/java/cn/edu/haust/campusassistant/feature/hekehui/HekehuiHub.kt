package cn.edu.haust.campusassistant.feature.hekehui

import android.content.Context
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import cn.edu.haust.campusassistant.core.capability.CampusMedia
import cn.edu.haust.campusassistant.core.design.component.CCEmpty
import cn.edu.haust.campusassistant.core.design.component.CCGlassIconButton
import cn.edu.haust.campusassistant.core.design.component.CCIconButton
import cn.edu.haust.campusassistant.core.design.component.CCModal
import cn.edu.haust.campusassistant.core.design.component.CCPullToRefresh
import cn.edu.haust.campusassistant.core.design.component.CCSegmentSize
import cn.edu.haust.campusassistant.core.design.component.CCSegmented
import cn.edu.haust.campusassistant.core.design.component.clickablePressable
import cn.edu.haust.campusassistant.core.design.icon.CCIcons
import cn.edu.haust.campusassistant.core.design.theme.LocalHaptics
import cn.edu.haust.campusassistant.core.design.theme.LocalIsDark
import cn.edu.haust.campusassistant.core.design.theme.LocalReducedMotion
import cn.edu.haust.campusassistant.core.design.token.CCColor
import cn.edu.haust.campusassistant.core.design.token.CCDarkColor
import cn.edu.haust.campusassistant.core.design.token.CCMotion
import cn.edu.haust.campusassistant.core.design.token.CCRadius
import cn.edu.haust.campusassistant.core.design.token.CCShadow
import cn.edu.haust.campusassistant.core.design.token.CCThemeColor
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

/**
 * 河科汇资料库主界面 —— 1:1 移植参考端 v0.3.5 `HekehuiHub.tsx`（865 行）。
 *
 * 四个分区（顶部分段）：资料 (N) / AI (N) / GPA / 资讯（仅公告或兼职非空时出现）。
 * - 资料：搜索、全部/收藏/9 学科 chips、资源卡（PDF/DOCX type pill、收藏星标、
 *   点击打开预览弹窗）、每页 24 条「加载更多」；
 * - AI 专区：5 分类 chips + 文章详情弹窗（keyPoints / content / 查看参考来源）；
 * - GPA：5.0 / 4.0 / 加权均分三统计卡 + 课程表单 + 课程行删除；
 * - 资讯：公告卡 / 兼职卡 + 详情弹窗。
 *
 * ## 与参考端的已知差异
 * - PDF 用系统 `PdfRenderer` 渲染（pdfjs 替代）；DOCX 用 `DocxPreviewParser` 抽纯文本
 *   （mammoth + DOMPurify 替代，无图片/表格样式）；
 * - 「应用内打开」用应用内 WebView（`HekehuiDocWebDialog`）打开原文档 URL 并允许下载；
 *   下载走 [CampusMedia.saveDownload]（`Download/科小喵/河科汇`），不手写 MediaStore；
 * - 埋点 `hk_ai` / `hk_gpa` / `hk_preview` 通过 [onTrack] 注入（批次 6 接 DAU）。
 */
@Composable
fun HekehuiHub(
    repository: HekehuiRepository,
    modifier: Modifier = Modifier,
    onToast: (String) -> Unit = {},
    onOpenExternal: (String) -> Boolean = { false },
    onTrack: (String) -> Unit = {},
    onOpenInApp: (String, String, String) -> Unit = { _, _, _ -> },
    /** 外层 PageHeader 刷新圆钮触发的强制刷新计数（每次 +1 触发一次 force 同步）。 */
    refreshTrigger: Int = 0,
    onSyncingChange: (Boolean) -> Unit = {},
) {
    val scope = rememberCoroutineScope()
    val haptics = LocalHaptics.current
    val dark = LocalIsDark.current
    val reduced = LocalReducedMotion.current

    // 首读放到 IO 线程（Room 禁止主线程访问）；加载前用空目录占位，不假造数据。
    var catalog by remember { mutableStateOf(CampusCatalog(schemaVersion = 1)) }
    var catalogLoaded by remember { mutableStateOf(false) }
    var syncing by remember { mutableStateOf(false) }
    var syncNote by remember { mutableStateOf("内置目录") }
    var hubTab by remember { mutableStateOf("resources") }

    // 资料区状态
    var query by remember { mutableStateOf("") }
    var discipline by remember { mutableStateOf("全部") }
    var visibleCount by remember { mutableStateOf(HekehuiConstants.RESOURCE_PAGE_SIZE) }
    var favorites by remember { mutableStateOf<List<String>>(emptyList()) }
    var previewItem by remember { mutableStateOf<ResourceItem?>(null) }

    // AI 区状态
    var aiCategory by remember { mutableStateOf("全部") }
    var openAiItem by remember { mutableStateOf<AiNewsItem?>(null) }

    // 公告 / 兼职
    var openNotice by remember { mutableStateOf<AnnouncementItem?>(null) }
    var openJob by remember { mutableStateOf<JobItem?>(null) }

    // GPA 状态
    var gpaCourses by remember { mutableStateOf<List<GpaCourseEntry>>(emptyList()) }
    var newCourseName by remember { mutableStateOf("") }
    var newCourseCredits by remember { mutableStateOf("3") }
    var newCourseScore by remember { mutableStateOf("85") }

    fun refreshCatalog(force: Boolean) {
        if (syncing) return
        syncing = true
        scope.launch {
            val res = withContext(Dispatchers.IO) { repository.sync(force) }
            catalog = res.catalog
            syncing = false
            when (res.source) {
                CatalogSyncResult.Source.REMOTE_UPDATED -> {
                    syncNote = "已同步最新"
                    if (force) onToast("河科汇目录已更新")
                }
                CatalogSyncResult.Source.REMOTE_NOT_MODIFIED -> {
                    syncNote = "已是最新"
                    if (force) onToast("河科汇目录已是最新")
                }
                CatalogSyncResult.Source.OFFLINE_FALLBACK -> {
                    syncNote = "离线缓存"
                    if (force) onToast("网络暂不可用，当前显示离线缓存")
                }
            }
        }
    }

    LaunchedEffect(Unit) {
        val snapshot = withContext(Dispatchers.IO) {
            Triple(repository.loadCatalog(), repository.readFavorites(), repository.readGpaCourses())
        }
        val loaded = snapshot.first
        catalog = loaded.catalog
        syncNote = if (loaded.hasLocalCache) "本地缓存" else "内置目录"
        favorites = snapshot.second
        gpaCourses = snapshot.third
        catalogLoaded = true
        if (repository.shouldAutoSync()) refreshCatalog(false)
    }
    LaunchedEffect(refreshTrigger) {
        if (catalogLoaded && refreshTrigger > 0) refreshCatalog(true)
    }
    LaunchedEffect(query, discipline, catalog) {
        visibleCount = HekehuiConstants.RESOURCE_PAGE_SIZE
    }
    LaunchedEffect(syncing) {
        onSyncingChange(syncing)
    }

    val favSet = remember(favorites) { favorites.toSet() }
    fun toggleFavorite(id: String) {
        val next = HekehuiPure.toggleFavorite(favorites, id).distinct()
        favorites = next
        scope.launch { withContext(Dispatchers.IO) { repository.writeFavorites(next) } }
    }

    val disciplineCounts = remember(catalog.resources) { HekehuiPure.disciplineCounts(catalog.resources) }
    val filteredResources = remember(catalog.resources, query, discipline, favSet) {
        HekehuiPure.filterResources(catalog.resources, query, discipline, favSet)
    }
    val visibleResources = filteredResources.take(visibleCount)
    val hasMore = visibleCount < filteredResources.size

    val filteredAi = remember(catalog.aiNews, aiCategory) {
        if (aiCategory == "全部") catalog.aiNews else catalog.aiNews.filter { it.category == aiCategory }
    }
    val hasCampusExtras = catalog.announcements.isNotEmpty() || catalog.jobs.isNotEmpty()
    LaunchedEffect(hasCampusExtras) {
        if (!hasCampusExtras && hubTab == "campus") hubTab = "resources"
    }
    val gpaSummary = remember(gpaCourses) { HekehuiPure.summarizeGpa(gpaCourses) }

    val hubOptions = buildList {
        add("resources" to "资料 (${catalog.resources.size})")
        add("ai" to "AI (${catalog.aiNews.size})")
        add("gpa" to "GPA")
        if (hasCampusExtras) add("campus" to "资讯")
    }

    val spinAngle = if (syncing && !reduced) {
        val transition = rememberInfiniteTransition(label = "hk-refresh-spin")
        val angle by transition.animateFloat(
            initialValue = 0f,
            targetValue = 360f,
            animationSpec = infiniteRepeatable(tween(durationMillis = 800, easing = LinearEasing)),
            label = "hk-refresh-angle",
        )
        angle
    } else {
        0f
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        // ── 工具列：分段 + 刷新圆钮 ────────────────────────────────────
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            CCSegmented(
                options = hubOptions,
                selected = hubTab,
                onSelect = { v ->
                    haptics.light()
                    hubTab = v
                    when (v) {
                        "ai" -> onTrack("hk_ai")
                        "gpa" -> onTrack("hk_gpa")
                    }
                },
                modifier = Modifier.weight(1f),
                size = CCSegmentSize.Sm,
            )
            CCGlassIconButton(
                icon = CCIcons.Refresh,
                contentDescription = "刷新河科汇目录",
                enabled = !syncing,
                iconModifier = Modifier.graphicsLayer { rotationZ = spinAngle },
                onClick = { haptics.light(); refreshCatalog(true) },
            )
        }

        // ── 状态行 ────────────────────────────────────────────────────
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text("河科汇 · 原生资料与工具", color = if (dark) CCDarkColor.Grey else CCColor.Grey, fontSize = 11.5.sp)
            Text(
                "$syncNote · 更新于 ${HekehuiPure.dateOnly(catalog.updatedAt)}",
                color = if (dark) CCDarkColor.Grey else CCColor.Grey,
                fontSize = 11.5.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }

        CCPullToRefresh(
            refreshing = syncing,
            onRefresh = { refreshCatalog(true) },
            modifier = Modifier.weight(1f).fillMaxWidth(),
        ) {
            AnimatedContent(
                targetState = hubTab,
                transitionSpec = {
                    val animMs = CCMotion.duration(220, reduced)
                    fadeIn(tween(animMs, easing = CCMotion.SpringEasing)) togetherWith
                        fadeOut(tween(CCMotion.duration(150, reduced)))
                },
                label = "hk-hub-tab-switch",
            ) { targetTab ->
                when (targetTab) {
                    "resources" -> ResourcesSection(
                        catalog = catalog,
                        query = query,
                        onQuery = { query = it },
                        discipline = discipline,
                        onDiscipline = { haptics.light(); discipline = it },
                        disciplineCounts = disciplineCounts,
                        favoritesCount = favorites.size,
                        favSet = favSet,
                        visibleResources = visibleResources,
                        filteredTotal = filteredResources.size,
                        hasMore = hasMore,
                        onLoadMore = {
                            visibleCount = (visibleCount + HekehuiConstants.RESOURCE_PAGE_SIZE)
                                .coerceAtMost(filteredResources.size)
                        },
                        onToggleFavorite = { haptics.light(); toggleFavorite(it) },
                        onOpenPreview = {
                            haptics.light()
                            onTrack("hk_preview")
                            previewItem = it
                        },
                    )

                    "ai" -> AiSection(
                        items = filteredAi,
                        category = aiCategory,
                        onCategory = { haptics.light(); aiCategory = it },
                        onOpen = { haptics.light(); openAiItem = it },
                    )

                    "gpa" -> GpaSection(
                        summary = gpaSummary,
                        courses = gpaCourses,
                        newName = newCourseName,
                        onNewName = { newCourseName = it },
                        newCredits = newCourseCredits,
                        onNewCredits = { newCourseCredits = it },
                        newScore = newCourseScore,
                        onNewScore = { newCourseScore = it },
                        onAdd = {
                            val credits = newCourseCredits.trim().toDoubleOrNull()
                            val score = newCourseScore.trim().toDoubleOrNull()
                            if (credits == null) {
                                onToast("请输入有效学分（0.5 ~ 20）")
                                return@GpaSection
                            }
                            if (score == null) {
                                onToast("请输入有效百分制成绩（0 ~ 100）")
                                return@GpaSection
                            }
                            val error = HekehuiPure.validateGpaInput(credits, score)
                            if (error != null) {
                                onToast(error)
                                return@GpaSection
                            }
                            haptics.light()
                            val name = HekehuiPure.resolveCourseName(newCourseName, gpaCourses.size)
                            val next = listOf(
                                GpaCourseEntry(
                                    id = "gpa-${System.currentTimeMillis()}-${(0..9999).random()}",
                                    name = name,
                                    credits = credits,
                                    score = score,
                                ),
                            ) + gpaCourses
                            gpaCourses = next
                            scope.launch { withContext(Dispatchers.IO) { repository.writeGpaCourses(next) } }
                            newCourseName = ""
                        },
                        onRemove = { id ->
                            haptics.light()
                            val next = gpaCourses.filter { it.id != id }
                            gpaCourses = next
                            scope.launch { withContext(Dispatchers.IO) { repository.writeGpaCourses(next) } }
                        },
                    )

                    "campus" -> if (hasCampusExtras) {
                        CampusSection(
                            announcements = catalog.announcements,
                            jobs = catalog.jobs,
                            onOpenNotice = { haptics.light(); openNotice = it },
                            onOpenJob = { haptics.light(); openJob = it },
                        )
                    }
                }
            }
        }
    }

    // ── 预览弹窗 ──────────────────────────────────────────────────────
    previewItem?.let { item ->
        HekehuiPreviewDialog(
            resource = item,
            repository = repository,
            isFavorited = item.id in favSet,
            onToggleFavorite = { haptics.light(); toggleFavorite(item.id) },
            onClose = { previewItem = null },
            onToast = onToast,
            onOpenExternal = onOpenExternal,
            onOpenInApp = { url, title -> onOpenInApp(url, title, item.fileType) },
        )
    }

    openAiItem?.let { item ->
        HekehuiArticleDialog(
            title = item.title,
            onClose = { openAiItem = null },
            meta = {
                HkTypePill(item.category, HkPillKind.Ai)
                Text(item.sourceName, color = if (dark) CCDarkColor.Grey else CCColor.Grey, fontSize = 12.sp)
                Text("·", color = if (dark) CCDarkColor.Grey else CCColor.Grey, fontSize = 12.sp)
                Text(item.publishedAt, color = if (dark) CCDarkColor.Grey else CCColor.Grey, fontSize = 12.sp)
            },
            keyPoints = item.keyPoints,
            paragraphs = item.content.split(Regex("\\n+")).filter { it.isNotBlank() },
            actionLabel = if (item.sourceUrl.isNotBlank()) "查看参考来源" else null,
            onAction = { onOpenExternal(item.sourceUrl) },
        )
    }

    openNotice?.let { item ->
        HekehuiArticleDialog(
            title = item.title,
            onClose = { openNotice = null },
            meta = {
                HkTypePill(item.category, HkPillKind.Pdf)
                Text(item.department, color = if (dark) CCDarkColor.Grey else CCColor.Grey, fontSize = 12.sp)
                Text("·", color = if (dark) CCDarkColor.Grey else CCColor.Grey, fontSize = 12.sp)
                Text(item.publishedAt, color = if (dark) CCDarkColor.Grey else CCColor.Grey, fontSize = 12.sp)
            },
            keyPoints = emptyList(),
            paragraphs = item.content.split(Regex("\\n+")).filter { it.isNotBlank() },
            actionLabel = if (!item.sourceUrl.isNullOrBlank()) "打开原文链接" else null,
            onAction = { item.sourceUrl?.let(onOpenExternal) },
        )
    }

    openJob?.let { item ->
        val body = buildList {
            if (item.summary.isNotBlank()) add(item.summary)
            if (item.requirements.isNotBlank()) add("要求：${item.requirements}")
            if (item.workTime.isNotBlank()) add("时间：${item.workTime}")
            if (item.contact.isNotBlank()) add("联系：${item.contact}")
        }
        HekehuiArticleDialog(
            title = item.title,
            onClose = { openJob = null },
            meta = {
                HkTypePill(item.salaryText, HkPillKind.Docx)
                Text(item.company, color = if (dark) CCDarkColor.Grey else CCColor.Grey, fontSize = 12.sp)
                Text("·", color = if (dark) CCDarkColor.Grey else CCColor.Grey, fontSize = 12.sp)
                Text(item.location, color = if (dark) CCDarkColor.Grey else CCColor.Grey, fontSize = 12.sp)
            },
            keyPoints = emptyList(),
            paragraphs = body,
            actionLabel = null,
            onAction = {},
        )
    }
}

// ══════════════════════════════════════════════════════════════════════════
//  资料区
// ══════════════════════════════════════════════════════════════════════════

@Composable
private fun ResourcesSection(
    catalog: CampusCatalog,
    query: String,
    onQuery: (String) -> Unit,
    discipline: String,
    onDiscipline: (String) -> Unit,
    disciplineCounts: Map<String, Int>,
    favoritesCount: Int,
    favSet: Set<String>,
    visibleResources: List<ResourceItem>,
    filteredTotal: Int,
    hasMore: Boolean,
    onLoadMore: () -> Unit,
    onToggleFavorite: (String) -> Unit,
    onOpenPreview: (ResourceItem) -> Unit,
) {
    val listState = rememberLazyListState()
    val latestHasMore by rememberUpdatedState(hasMore)
    val latestOnLoadMore by rememberUpdatedState(onLoadMore)
    val haptics = LocalHaptics.current

    LaunchedEffect(listState, visibleResources.size, filteredTotal) {
        snapshotFlow {
            val info = listState.layoutInfo
            val lastVisible = info.visibleItemsInfo.lastOrNull()?.index ?: -1
            val total = info.totalItemsCount
            latestHasMore && total > 0 && lastVisible >= total - 4
        }
            .distinctUntilChanged()
            .filter { it }
            .collect { latestOnLoadMore() }
    }

    LazyColumn(
        state = listState,
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(bottom = 96.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        item(key = "res-search") {
            HkSearchBox(query = query, onQuery = onQuery)
        }
        item(key = "res-chips") {
            // 学科 chips（横向滚动）
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScrollCompat(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                HkChip(
                    label = "全部 (${catalog.resources.size})",
                    active = discipline == "全部",
                    onClick = { onDiscipline("全部") },
                )
                HkChip(
                    label = "收藏 ($favoritesCount)",
                    active = discipline == "收藏",
                    onClick = { onDiscipline("收藏") },
                )
                HekehuiConstants.STUDY_DISCIPLINES.forEach { d ->
                    val cnt = disciplineCounts[d] ?: 0
                    HkChip(
                        label = if (cnt > 0) "$d ($cnt)" else d,
                        active = discipline == d,
                        empty = cnt == 0,
                        onClick = { onDiscipline(d) },
                    )
                }
            }
        }

        if (visibleResources.isEmpty()) {
            item(key = "res-empty") {
                CCEmpty(
                    title = if (discipline == "收藏") "暂无收藏资料" else "当前条件下暂无学习资料",
                    sub = "可切换学科或清空关键词查看全部资料。",
                    icon = CCIcons.Book,
                )
            }
        } else {
            items(visibleResources, key = { it.id }) { item ->
                ResourceCard(
                    item = item,
                    favorited = item.id in favSet,
                    onToggleFavorite = { onToggleFavorite(item.id) },
                    onOpen = { onOpenPreview(item) },
                )
            }
            if (hasMore) {
                item(key = "res-more") {
                    Box(Modifier.fillMaxWidth().padding(vertical = 6.dp), contentAlignment = Alignment.Center) {
                        HkSoftButton(
                            text = "已显示 ${visibleResources.size} / $filteredTotal 份 · 加载更多",
                            onClick = {
                                haptics.light()
                                onLoadMore()
                            },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun HkSearchBox(query: String, onQuery: (String) -> Unit) {
    val dark = LocalIsDark.current
    val reduced = LocalReducedMotion.current
    val haptics = LocalHaptics.current
    var focused by remember { mutableStateOf(false) }
    val borderColor by animateColorAsState(
        targetValue = if (focused) CCThemeColor.iris else if (dark) CCDarkColor.Hairline else CCColor.Hairline,
        animationSpec = tween(CCMotion.duration(160, reduced)),
        label = "hk-search-border",
    )
    val shape = RoundedCornerShape(14.dp)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(40.dp)
            .clip(shape)
            .background(if (dark) CCDarkColor.Card else CCColor.Card)
            .border(1.dp, borderColor, shape)
            .padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Icon(
            CCIcons.Search,
            contentDescription = null,
            tint = if (dark) CCDarkColor.Grey else CCColor.Grey,
            modifier = Modifier.size(16.dp),
        )
        BasicTextField(
            value = query,
            onValueChange = onQuery,
            singleLine = true,
            modifier = Modifier
                .weight(1f)
                .onFocusChanged { focused = it.isFocused }
                .semantics { contentDescription = "搜索学习资料" },
            textStyle = TextStyle(
                color = if (dark) CCDarkColor.Ink else CCColor.Ink,
                fontSize = 13.5.sp,
            ),
            cursorBrush = SolidColor(CCThemeColor.iris),
            decorationBox = { inner ->
                Box(contentAlignment = Alignment.CenterStart) {
                    if (query.isEmpty()) {
                        Text(
                            "搜索课程讲义、四六级词汇或历年真题…",
                            color = if (dark) CCDarkColor.Grey else CCColor.Grey,
                            fontSize = 13.5.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    inner()
                }
            },
        )
        if (query.isNotEmpty()) {
            Box(
                modifier = Modifier
                    .size(24.dp)
                    .clip(CircleShape)
                    .clickablePressable(targetScale = CCMotion.CONTROL_PRESS_SCALE) {
                        haptics.light()
                        onQuery("")
                    }
                    .semantics { contentDescription = "清空搜索" },
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    CCIcons.Close,
                    contentDescription = null,
                    tint = if (dark) CCDarkColor.Grey else CCColor.Grey,
                    modifier = Modifier.size(14.dp),
                )
            }
        }
    }
}

@Composable
private fun HkChip(label: String, active: Boolean, empty: Boolean = false, onClick: () -> Unit) {
    val dark = LocalIsDark.current
    val reduced = LocalReducedMotion.current
    val haptics = LocalHaptics.current
    val shape = RoundedCornerShape(CCRadius.Full)
    val bg by animateColorAsState(
        targetValue = if (active) CCThemeColor.iris else if (dark) CCDarkColor.Card else CCColor.Card,
        animationSpec = tween(CCMotion.duration(150, reduced)),
        label = "hk-chip-bg",
    )
    val fg by animateColorAsState(
        targetValue = when {
            active && dark -> CCDarkColor.BrandInk
            active -> Color.White
            dark -> CCDarkColor.Grey
            else -> CCColor.Grey
        },
        animationSpec = tween(CCMotion.duration(150, reduced)),
        label = "hk-chip-fg",
    )
    val border by animateColorAsState(
        targetValue = if (active) CCThemeColor.iris else if (dark) CCDarkColor.Hairline else CCColor.Hairline,
        animationSpec = tween(CCMotion.duration(150, reduced)),
        label = "hk-chip-border",
    )
    Box(
        modifier = Modifier
            .clip(shape)
            .background(bg)
            .border(1.dp, border, shape)
            .clickablePressable(targetScale = CCMotion.BUTTON_PRESS_SCALE) {
                haptics.light()
                onClick()
            }
            .padding(horizontal = 12.dp, vertical = 6.dp)
            .then(if (empty && !active) Modifier.alpha(0.62f) else Modifier),
    ) {
        Text(label, color = fg, fontSize = 12.sp, fontWeight = FontWeight(550), maxLines = 1)
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ResourceCard(
    item: ResourceItem,
    favorited: Boolean,
    onToggleFavorite: () -> Unit,
    onOpen: () -> Unit,
) {
    val dark = LocalIsDark.current
    val haptics = LocalHaptics.current
    val cardShape = RoundedCornerShape(CCRadius.Card)
    val shape = cardShape
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .then(
                if (dark) Modifier else Modifier.shadow(
                    elevation = CCShadow.CardElevation,
                    shape = shape,
                    ambientColor = CCShadow.VioletGrey.copy(alpha = CCShadow.CardAlpha),
                    spotColor = CCShadow.VioletGrey.copy(alpha = CCShadow.CardAlpha),
                ),
            )
            .clip(shape)
            .background(if (dark) CCDarkColor.Card else CCColor.Card)
            .padding(horizontal = 14.dp, vertical = 13.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.Top,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            FlowRow(
                modifier = Modifier.weight(1f),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(5.dp),
            ) {
                HkTypePill(
                    text = item.fileType.uppercase(),
                    kind = if (item.fileType.equals("docx", ignoreCase = true)) HkPillKind.Docx else HkPillKind.Pdf,
                )
                HkTagPill(item.discipline)
                HkTagPill(item.materialType)
            }
            Box(
                modifier = Modifier
                    .size(30.dp)
                    .clip(CircleShape)
                    .clickablePressable(targetScale = 0.9f) {
                        haptics.light()
                        onToggleFavorite()
                    }
                    .semantics { contentDescription = if (favorited) "取消收藏" else "收藏资料" },
                contentAlignment = Alignment.Center,
            ) {
                if (favorited) {
                    FilledHeartIcon(tint = CCColor.NoticesDot, size = 17.dp)
                } else {
                    Icon(
                        CCIcons.Heart,
                        contentDescription = null,
                        tint = if (dark) CCDarkColor.Grey else CCColor.Grey,
                        modifier = Modifier.size(17.dp),
                    )
                }
            }
        }
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clickablePressable {
                    haptics.light()
                    onOpen()
                },
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Text(
                item.title,
                color = if (dark) CCDarkColor.Ink else CCColor.Ink,
                fontSize = 15.sp,
                fontWeight = FontWeight.Bold,
                lineHeight = 20.7.sp,
            )
            Text(
                item.summary,
                color = if (dark) CCDarkColor.Grey else CCColor.Grey,
                fontSize = 12.5.sp,
                lineHeight = 18.75.sp,
            )
            Box(
                Modifier
                    .fillMaxWidth()
                    .padding(top = 2.dp)
                    .height(1.dp)
                    .background(if (dark) CCDarkColor.Hairline else CCColor.Hairline),
            )
            Row(
                modifier = Modifier.fillMaxWidth().padding(top = 6.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    "${item.course} · ${item.year}",
                    color = if (dark) CCDarkColor.Grey else CCColor.Grey,
                    fontSize = 11.5.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                Text(
                    "${HekehuiPure.formatBytes(item.fileSizeBytes)} · 点击预览 ›",
                    color = if (dark) CCDarkColor.Grey else CCColor.Grey,
                    fontSize = 11.5.sp,
                    maxLines = 1,
                )
            }
        }
    }
}

// ══════════════════════════════════════════════════════════════════════════
//  AI 专区 / 资讯
// ══════════════════════════════════════════════════════════════════════════

@Composable
private fun AiSection(
    items: List<AiNewsItem>,
    category: String,
    onCategory: (String) -> Unit,
    onOpen: (AiNewsItem) -> Unit,
) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(bottom = 96.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        item(key = "ai-chips") {
            Row(
                modifier = Modifier.fillMaxWidth().horizontalScrollCompat(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                HekehuiConstants.AI_CATEGORIES.forEach { cat ->
                    HkChip(label = cat, active = category == cat, onClick = { onCategory(cat) })
                }
            }
        }
        if (items.isEmpty()) {
            item(key = "ai-empty") {
                CCEmpty(title = "当前分类暂无文章", sub = "稍后刷新同步最新 AI 学习与科研动态。", icon = CCIcons.Sparkles)
            }
        } else {
            items(items, key = { it.id }) { item ->
                AiCard(item = item, onClick = { onOpen(item) })
            }
        }
    }
}

@Composable
private fun AiCard(item: AiNewsItem, onClick: () -> Unit) {
    val dark = LocalIsDark.current
    val haptics = LocalHaptics.current
    val shape = RoundedCornerShape(CCRadius.Card)
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .then(
                if (dark) Modifier else Modifier.shadow(
                    elevation = CCShadow.CardElevation,
                    shape = shape,
                    ambientColor = CCShadow.VioletGrey.copy(alpha = CCShadow.CardAlpha),
                    spotColor = CCShadow.VioletGrey.copy(alpha = CCShadow.CardAlpha),
                ),
            )
            .clip(shape)
            .background(if (dark) CCDarkColor.Card else CCColor.Card)
            .clickablePressable {
                haptics.light()
                onClick()
            }
            .padding(horizontal = 14.dp, vertical = 13.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
            HkTypePill(item.category, HkPillKind.Ai)
            HkTagPill(item.publishedAt)
        }
        Text(item.title, color = if (dark) CCDarkColor.Ink else CCColor.Ink, fontSize = 15.sp, fontWeight = FontWeight.Bold, lineHeight = 20.7.sp)
        Text(item.summary, color = if (dark) CCDarkColor.Grey else CCColor.Grey, fontSize = 12.5.sp, lineHeight = 18.75.sp)
        Box(
            Modifier
                .fillMaxWidth()
                .padding(top = 2.dp)
                .height(1.dp)
                .background(if (dark) CCDarkColor.Hairline else CCColor.Hairline),
        )
        Row(
            modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(item.sourceName, color = if (dark) CCDarkColor.Grey else CCColor.Grey, fontSize = 11.5.sp)
            Text("阅读全文 ›", color = if (dark) CCDarkColor.Grey else CCColor.Grey, fontSize = 11.5.sp)
        }
    }
}

@Composable
private fun CampusSection(
    announcements: List<AnnouncementItem>,
    jobs: List<JobItem>,
    onOpenNotice: (AnnouncementItem) -> Unit,
    onOpenJob: (JobItem) -> Unit,
) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(bottom = 96.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        items(announcements, key = { "ann:${it.id}" }) { a ->
            CampusCard(
                pill = { HkTypePill(a.category, HkPillKind.Pdf) },
                tag = a.department,
                title = a.title,
                summary = a.summary,
                onClick = { onOpenNotice(a) },
            )
        }
        items(jobs, key = { "job:${it.id}" }) { j ->
            CampusCard(
                pill = { HkTypePill(j.salaryText, HkPillKind.Docx) },
                tag = j.company,
                title = j.title,
                summary = j.summary,
                onClick = { onOpenJob(j) },
            )
        }
    }
}

@Composable
private fun CampusCard(
    pill: @Composable () -> Unit,
    tag: String,
    title: String,
    summary: String,
    onClick: () -> Unit,
) {
    val dark = LocalIsDark.current
    val haptics = LocalHaptics.current
    val shape = RoundedCornerShape(CCRadius.Card)
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .then(
                if (dark) Modifier else Modifier.shadow(
                    elevation = CCShadow.CardElevation,
                    shape = shape,
                    ambientColor = CCShadow.VioletGrey.copy(alpha = CCShadow.CardAlpha),
                    spotColor = CCShadow.VioletGrey.copy(alpha = CCShadow.CardAlpha),
                ),
            )
            .clip(shape)
            .background(if (dark) CCDarkColor.Card else CCColor.Card)
            .clickablePressable {
                haptics.light()
                onClick()
            }
            .padding(horizontal = 14.dp, vertical = 13.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
            pill()
            HkTagPill(tag)
        }
        Text(title, color = if (dark) CCDarkColor.Ink else CCColor.Ink, fontSize = 15.sp, fontWeight = FontWeight.Bold, lineHeight = 20.7.sp)
        Text(summary, color = if (dark) CCDarkColor.Grey else CCColor.Grey, fontSize = 12.5.sp, lineHeight = 18.75.sp)
    }
}

// ══════════════════════════════════════════════════════════════════════════
//  GPA
// ══════════════════════════════════════════════════════════════════════════

@Composable
private fun GpaSection(
    summary: HekehuiPure.GpaSummary,
    courses: List<GpaCourseEntry>,
    newName: String,
    onNewName: (String) -> Unit,
    newCredits: String,
    onNewCredits: (String) -> Unit,
    newScore: String,
    onNewScore: (String) -> Unit,
    onAdd: () -> Unit,
    onRemove: (String) -> Unit,
) {
    val dark = LocalIsDark.current
    val haptics = LocalHaptics.current
    val cardShape = RoundedCornerShape(CCRadius.Card)
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(bottom = 96.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            GpaStatCard("河科大 5.0 绩点", HekehuiPure.threeDecimals(summary.gpa5), Modifier.weight(1f))
            GpaStatCard("标准 4.0 绩点", HekehuiPure.threeDecimals(summary.gpa4), Modifier.weight(1f))
            GpaStatCard(
                label = "加权均分 / 学分",
                value = HekehuiPure.oneDecimal(summary.avgScore),
                suffix = " / ${HekehuiPure.oneDecimal(summary.totalCredits)}",
                modifier = Modifier.weight(1f),
            )
        }

        // 表单卡
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .then(
                    if (dark) Modifier else Modifier.shadow(
                        elevation = CCShadow.CardElevation,
                        shape = cardShape,
                        ambientColor = CCShadow.VioletGrey.copy(alpha = CCShadow.CardAlpha),
                        spotColor = CCShadow.VioletGrey.copy(alpha = CCShadow.CardAlpha),
                    ),
                )
                .clip(cardShape)
                .background(if (dark) CCDarkColor.Card else CCColor.Card)
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            HkInput(
                value = newName,
                onValue = onNewName,
                placeholder = "课程名称（如 线性代数）",
                contentDesc = "课程名称",
                keyboardType = KeyboardType.Text,
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.Bottom,
            ) {
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text("学分", color = if (dark) CCDarkColor.Grey else CCColor.Grey, fontSize = 11.5.sp)
                    HkInput(
                        value = newCredits,
                        onValue = onNewCredits,
                        placeholder = "3",
                        contentDesc = "学分",
                        keyboardType = KeyboardType.Decimal,
                    )
                }
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text("成绩", color = if (dark) CCDarkColor.Grey else CCColor.Grey, fontSize = 11.5.sp)
                    HkInput(
                        value = newScore,
                        onValue = onNewScore,
                        placeholder = "85",
                        contentDesc = "成绩",
                        keyboardType = KeyboardType.Decimal,
                    )
                }
                Box(
                    modifier = Modifier
                        .height(38.dp)
                        .clip(RoundedCornerShape(CCRadius.Full))
                        .background(CCThemeColor.iris)
                        .clickablePressable(targetScale = CCMotion.BUTTON_PRESS_SCALE) {
                            haptics.light()
                            onAdd()
                        }
                        .padding(horizontal = 18.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        "添加",
                        color = if (dark) CCDarkColor.BrandInk else Color.White,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
            }
        }

        if (courses.isEmpty()) {
            CCEmpty(title = "还没有课程记录", sub = "在上方输入课程学分与百分制成绩即可实时试算绩点。", icon = CCIcons.Cap)
        } else {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                courses.forEach { c ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .then(
                                if (dark) Modifier else Modifier.shadow(
                                    elevation = CCShadow.CardElevation,
                                    shape = cardShape,
                                    ambientColor = CCShadow.VioletGrey.copy(alpha = CCShadow.CardAlpha),
                                    spotColor = CCShadow.VioletGrey.copy(alpha = CCShadow.CardAlpha),
                                ),
                            )
                            .clip(cardShape)
                            .background(if (dark) CCDarkColor.Card else CCColor.Card)
                            .padding(start = 14.dp, end = 8.dp, top = 10.dp, bottom = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                            Text(c.name, color = if (dark) CCDarkColor.Ink else CCColor.Ink, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                            Text(
                                "${trimNum(c.credits)} 学分 · ${trimNum(c.score)} 分 · 5.0 绩点 ${HekehuiPure.twoDecimals(HekehuiPure.scoreToGpa5(c.score))}",
                                color = if (dark) CCDarkColor.Grey else CCColor.Grey,
                                fontSize = 12.sp,
                                style = TextStyle(fontFeatureSettings = "tnum"),
                            )
                        }
                        CCIconButton(
                            icon = CCIcons.Close,
                            contentDescription = "删除 ${c.name}",
                            onClick = { onRemove(c.id) },
                        )
                    }
                }
            }
        }
    }
}

private fun trimNum(v: Double): String =
    if (v == v.toLong().toDouble()) v.toLong().toString() else v.toString()

@Composable
private fun GpaStatCard(label: String, value: String, modifier: Modifier = Modifier, suffix: String = "") {
    val dark = LocalIsDark.current
    val shape = RoundedCornerShape(CCRadius.Card)
    Column(
        modifier = modifier
            .then(
                if (dark) Modifier else Modifier.shadow(
                    elevation = CCShadow.CardElevation,
                    shape = shape,
                    ambientColor = CCShadow.VioletGrey.copy(alpha = CCShadow.CardAlpha),
                    spotColor = CCShadow.VioletGrey.copy(alpha = CCShadow.CardAlpha),
                ),
            )
            .clip(shape)
            .background(if (dark) CCDarkColor.Card else CCColor.Card)
            .padding(horizontal = 10.dp, vertical = 12.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Text(label, color = if (dark) CCDarkColor.Grey else CCColor.Grey, fontSize = 11.sp, maxLines = 1)
        Row(verticalAlignment = Alignment.Bottom) {
            Text(
                value,
                color = if (dark) CCDarkColor.Ink else CCColor.Ink,
                fontSize = 19.sp,
                fontWeight = FontWeight.ExtraBold,
                style = TextStyle(fontFeatureSettings = "tnum"),
            )
            if (suffix.isNotEmpty()) {
                Text(
                    suffix,
                    color = if (dark) CCDarkColor.Grey else CCColor.Grey,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Medium,
                    style = TextStyle(fontFeatureSettings = "tnum"),
                )
            }
        }
    }
}

@Composable
private fun HkInput(
    value: String,
    onValue: (String) -> Unit,
    placeholder: String,
    contentDesc: String,
    keyboardType: KeyboardType,
) {
    val dark = LocalIsDark.current
    val reduced = LocalReducedMotion.current
    var focused by remember { mutableStateOf(false) }
    val borderColor by animateColorAsState(
        targetValue = if (focused) CCThemeColor.iris else if (dark) CCDarkColor.Hairline else CCColor.Hairline,
        animationSpec = tween(CCMotion.duration(150, reduced)),
        label = "hk-input-border",
    )
    val shape = RoundedCornerShape(11.dp)
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(38.dp)
            .clip(shape)
            .background(if (dark) CCDarkColor.Ground else CCColor.Ground)
            .border(1.dp, borderColor, shape)
            .padding(horizontal = 11.dp),
        contentAlignment = Alignment.CenterStart,
    ) {
        BasicTextField(
            value = value,
            onValueChange = onValue,
            singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = keyboardType),
            modifier = Modifier
                .fillMaxWidth()
                .onFocusChanged { focused = it.isFocused }
                .semantics { contentDescription = contentDesc },
            textStyle = TextStyle(color = if (dark) CCDarkColor.Ink else CCColor.Ink, fontSize = 13.sp),
            cursorBrush = SolidColor(CCThemeColor.iris),
            decorationBox = { inner ->
                Box(contentAlignment = Alignment.CenterStart) {
                    if (value.isEmpty()) {
                        Text(placeholder, color = if (dark) CCDarkColor.Grey else CCColor.Grey, fontSize = 13.sp)
                    }
                    inner()
                }
            },
        )
    }
}

// ══════════════════════════════════════════════════════════════════════════
//  预览弹窗（PDF / DOCX）
// ══════════════════════════════════════════════════════════════════════════

@OptIn(ExperimentalLayoutApi::class)

@Composable
private fun DocxPreviewBlock(block: DocxPreviewParser.DocxBlock, dark: Boolean) {
    val ink = if (dark) CCDarkColor.Ink else CCColor.Ink
    if (block.kind == DocxPreviewParser.DocxBlockKind.TableRow) {
        val border = if (dark) CCDarkColor.Hairline else CCColor.Hairline
        Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min)) {
            block.cells.forEach { cell ->
                Text(
                    text = docxRuns(cell),
                    color = ink,
                    fontSize = 13.sp,
                    lineHeight = 19.sp,
                    modifier = Modifier.weight(1f).fillMaxHeight().border(1.dp, border).padding(7.dp),
                )
            }
        }
        return
    }
    val headingLevel = when (block.kind) {
        DocxPreviewParser.DocxBlockKind.Heading1 -> 1
        DocxPreviewParser.DocxBlockKind.Heading2 -> 2
        DocxPreviewParser.DocxBlockKind.Heading3 -> 3
        else -> 0
    }
    val bullet = block.kind == DocxPreviewParser.DocxBlockKind.Bullet
    Text(
        text = docxRuns(block.runs, prefix = if (bullet) "• " else ""),
        color = ink,
        fontSize = when (headingLevel) {
            1 -> 16.sp
            2 -> 14.5.sp
            else -> 13.5.sp
        },
        fontWeight = if (headingLevel > 0) FontWeight.Bold else FontWeight.Normal,
        lineHeight = when (headingLevel) {
            1 -> 23.sp
            2, 3 -> 21.sp
            else -> 22.3.sp
        },
        modifier = when {
            headingLevel > 0 -> Modifier.padding(top = if (headingLevel == 1) 4.dp else 2.dp).semantics { heading() }
            bullet -> Modifier.padding(start = 6.dp)
            else -> Modifier
        },
    )
}

private fun docxRuns(runs: List<DocxPreviewParser.DocxRun>, prefix: String = "") = buildAnnotatedString {
    append(prefix)
    runs.forEach { run ->
        withStyle(
            SpanStyle(
                fontWeight = if (run.bold) FontWeight.SemiBold else null,
                fontStyle = if (run.italic) FontStyle.Italic else null,
            ),
        ) {
            append(run.text)
        }
    }
}

@Composable
private fun HekehuiPreviewDialog(
    resource: ResourceItem,
    repository: HekehuiRepository,
    isFavorited: Boolean,
    onToggleFavorite: () -> Unit,
    onClose: () -> Unit,
    onToast: (String) -> Unit,
    onOpenExternal: (String) -> Boolean,
    onOpenInApp: (String, String) -> Unit,
) {
    val context = LocalContext.current
    val dark = LocalIsDark.current
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current
    val haptics = LocalHaptics.current

    var loading by remember(resource.id) { mutableStateOf(true) }
    var errorMsg by remember(resource.id) { mutableStateOf("") }
    var docxBlocks by remember(resource.id) { mutableStateOf<List<DocxPreviewParser.DocxBlock>>(emptyList()) }
    var pdfBitmap by remember(resource.id) { mutableStateOf<android.graphics.Bitmap?>(null) }
    var pdfPage by remember(resource.id) { mutableStateOf(1) }
    var pdfTotal by remember(resource.id) { mutableStateOf(0) }
    var pdfPageLoading by remember(resource.id) { mutableStateOf(false) }
    var pdfRenderer by remember(resource.id) { mutableStateOf<PdfPreviewRenderer?>(null) }
    var cachedBytes by remember(resource.id) { mutableStateOf<ByteArray?>(null) }
    var downloading by remember(resource.id) { mutableStateOf(false) }

    suspend fun loadBytes(): ByteArray {
        cachedBytes?.let { return it }
        val bytes = withContext(Dispatchers.IO) { repository.downloadDocument(resource.r2Url) }
        cachedBytes = bytes
        return bytes
    }

    fun renderPdfPage(index: Int) {
        val renderer = pdfRenderer ?: return
        if (pdfPageLoading) return
        pdfPageLoading = true
        val scale = 1.5f * density.density
        scope.launch {
            try {
                val bitmap = renderer.renderPage(index - 1, scale)
                if (bitmap != null) {
                    pdfBitmap = bitmap
                    pdfPage = index
                } else {
                    onToast("无法预览这一页，可直接下载查看")
                }
            } finally {
                pdfPageLoading = false
            }
        }
    }

    LaunchedEffect(resource.id) {
        var temporaryFile: File? = null
        var openedRenderer: PdfPreviewRenderer? = null
        try {
            val bytes = loadBytes()
            if (resource.fileType.equals("docx", ignoreCase = true)) {
                docxBlocks = withContext(Dispatchers.IO) { DocxPreviewParser.extractBlocks(bytes) }
                loading = false
            } else {
                val renderer = withContext(Dispatchers.IO) {
                    val file = File.createTempFile("hekehui_", ".pdf", context.cacheDir)
                    temporaryFile = file
                    file.writeBytes(bytes)
                    PdfPreviewRenderer(file).also { openedRenderer = it }
                }
                pdfTotal = renderer.pageCount
                pdfBitmap = renderer.renderPage(0, 1.5f * density.density)
                    ?: error("PDF 首页无法预览，可直接下载查看")
                pdfRenderer = renderer
                loading = false
                awaitCancellation()
            }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (error: Exception) {
            errorMsg = error.message ?: "在线预览加载失败，可直接下载查看"
            loading = false
        } finally {
            val renderer = openedRenderer
            if (renderer != null) renderer.close()
            else withContext(NonCancellable + Dispatchers.IO) { temporaryFile?.delete() }
        }
    }

    CCModal(
        title = resource.title,
        onClose = onClose,
        maxHeightFraction = 0.90f,
    ) { _ ->
        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            HkTypePill(
                text = resource.fileType.uppercase(),
                kind = if (resource.fileType.equals("docx", ignoreCase = true)) HkPillKind.Docx else HkPillKind.Pdf,
            )
            HkMetaText(resource.discipline)
            HkMetaText("·")
            HkMetaText(resource.course)
            HkMetaText("·")
            HkMetaText(HekehuiPure.formatBytes(resource.fileSizeBytes))
        }

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f, fill = false)
                .padding(top = 10.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            if (resource.summary.isNotBlank()) {
                Text(
                    resource.summary,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(if (dark) CCDarkColor.Chip else CCColor.Chip.copy(alpha = 0.7f))
                        .padding(horizontal = 11.dp, vertical = 9.dp),
                    color = if (dark) CCDarkColor.Grey else CCColor.Grey,
                    fontSize = 12.5.sp,
                    lineHeight = 18.75.sp,
                )
            }

            // 预览框（bordered Card 风格）
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 220.dp, max = 520.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(if (dark) CCDarkColor.Ground else CCColor.Ground)
                    .border(1.dp, if (dark) CCDarkColor.Hairline else CCColor.Hairline, RoundedCornerShape(14.dp)),
            ) {
                when {
                    loading -> Column(
                        modifier = Modifier.fillMaxSize().padding(20.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center,
                    ) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(24.dp),
                            strokeWidth = 2.5.dp,
                            color = CCThemeColor.iris,
                        )
                        Spacer(Modifier.height(8.dp))
                        Text("正在加载在线预览…", color = if (dark) CCDarkColor.Grey else CCColor.Grey, fontSize = 13.sp)
                    }

                    errorMsg.isNotEmpty() -> Column(
                        modifier = Modifier.fillMaxSize().padding(20.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center,
                    ) {
                        Icon(
                            CCIcons.Warning,
                            contentDescription = null,
                            tint = if (dark) CCDarkColor.Grey else CCColor.Grey,
                            modifier = Modifier.size(26.dp),
                        )
                        Spacer(Modifier.height(8.dp))
                        Text("暂无法加载在线预览", color = if (dark) CCDarkColor.Ink else CCColor.Ink, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                        Text(errorMsg, color = if (dark) CCDarkColor.Grey else CCColor.Grey, fontSize = 12.sp)
                    }

                    resource.fileType.equals("docx", ignoreCase = true) -> {
                        Column(
                            modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            if (docxBlocks.isEmpty()) {
                                Text(DocxPreviewParser.EMPTY_DOC_TEXT, color = if (dark) CCDarkColor.Ink else CCColor.Ink, fontSize = 13.5.sp)
                            } else {
                                docxBlocks.forEach { block ->
                                    DocxPreviewBlock(block, dark)
                                }
                            }
                        }
                    }

                    pdfBitmap != null -> {
                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            Box(modifier = Modifier.fillMaxWidth()) {
                                key(pdfPage) {
                                    Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState())) {
                                        Image(
                                            bitmap = pdfBitmap!!.asImageBitmap(),
                                            contentDescription = "${resource.title} 第 $pdfPage 页",
                                            contentScale = ContentScale.FillWidth,
                                            modifier = Modifier.fillMaxWidth(),
                                        )
                                    }
                                }
                                if (pdfPageLoading) {
                                    Box(
                                        modifier = Modifier
                                            .matchParentSize()
                                            .background(Color(0x55000000)),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        CircularProgressIndicator(
                                            modifier = Modifier.size(26.dp),
                                            strokeWidth = 2.5.dp,
                                            color = CCThemeColor.iris,
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        if (pdfBitmap != null && pdfTotal > 1) {
            val pagerShape = RoundedCornerShape(12.dp)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 8.dp)
                    .clip(pagerShape)
                    .background(if (dark) CCDarkColor.Card else CCColor.Card, pagerShape)
                    .border(1.dp, if (dark) CCDarkColor.Hairline else CCColor.Hairline, pagerShape)
                    .padding(horizontal = 10.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                HkSoftButton(
                    text = "上一页",
                    enabled = pdfPage > 1 && !loading && !pdfPageLoading,
                    onClick = {
                        haptics.light()
                        renderPdfPage(pdfPage - 1)
                    },
                )
                Text(
                    "第 $pdfPage / $pdfTotal 页",
                    color = if (dark) CCDarkColor.Grey else CCColor.Grey,
                    fontSize = 12.5.sp,
                    fontWeight = FontWeight.Medium,
                    style = TextStyle(fontFeatureSettings = "tnum"),
                )
                HkSoftButton(
                    text = "下一页",
                    enabled = pdfPage < pdfTotal && !loading && !pdfPageLoading,
                    onClick = {
                        haptics.light()
                        renderPdfPage(pdfPage + 1)
                    },
                )
            }
        }

        Spacer(Modifier.height(12.dp))
        // 动作区（FlowRow 自动适配窄屏）
        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            HkSoftButton(
                text = if (isFavorited) "已收藏" else "收藏",
                icon = if (isFavorited) null else CCIcons.Heart,
                leadingSlot = if (isFavorited) {
                    { FilledHeartIcon(tint = CCColor.NoticesDot, size = 15.dp) }
                } else null,
                modifier = Modifier.weight(1f),
                onClick = onToggleFavorite,
            )
            HkSoftButton(
                text = "应用内打开",
                modifier = Modifier.weight(1f),
                onClick = {
                    haptics.light()
                    if (!HekehuiPure.isAllowedDocumentUrl(resource.r2Url)) {
                        onToast("不支持的文档来源地址")
                    } else {
                        onOpenInApp(resource.r2Url, resource.title)
                    }
                },
            )
            HkPrimaryButton(
                text = if (downloading) "下载中…" else "下载原文件",
                icon = CCIcons.Download,
                enabled = !downloading,
                modifier = Modifier.weight(1f),
                onClick = {
                    haptics.light()
                    if (downloading) return@HkPrimaryButton
                    if (!HekehuiPure.isAllowedDocumentUrl(resource.r2Url)) {
                        onToast("不支持的文档来源地址")
                        return@HkPrimaryButton
                    }
                    downloading = true
                    scope.launch {
                        val ok = runCatching {
                            val bytes = loadBytes()
                            withContext(Dispatchers.IO) {
                                val mime = if (resource.fileType.equals("docx", ignoreCase = true)) {
                                    "application/vnd.openxmlformats-officedocument.wordprocessingml.document"
                                } else {
                                    "application/pdf"
                                }
                                val name = resource.title
                                    .replace(Regex("[\\\\/:*?\"<>|]"), "_")
                                    .take(80)
                                    .ifBlank { resource.id } + "." + resource.fileType.lowercase()
                                CampusMedia.saveDownload(
                                    context,
                                    name,
                                    "河科汇",
                                    mime,
                                    java.io.ByteArrayInputStream(bytes),
                                )
                            }
                        }.isSuccess
                        downloading = false
                        if (ok) {
                            haptics.success()
                            onToast("已保存到 Download/科小喵/河科汇")
                        } else {
                            if (!onOpenExternal(resource.r2Url)) onToast("下载失败，请稍后重试")
                        }
                    }
                },
            )
        }
    }
}

@Composable
private fun FilledHeartIcon(tint: Color, size: Dp) {
    Canvas(modifier = Modifier.size(size)) {
        val sx = this.size.width / 24f
        val sy = this.size.height / 24f
        val p = Path().apply {
            moveTo(12f * sx, 20.5f * sy)
            cubicTo(4f * sx, 15.2f * sy, 4f * sx, 12.2f * sy, 4f * sx, 9.5f * sy)
            cubicTo(4f * sx, 6.8f * sy, 6.2f * sx, 4.8f * sy, 8.8f * sx, 4.8f * sy)
            cubicTo(10.3f * sx, 4.8f * sy, 11.4f * sx, 5.6f * sy, 12f * sx, 6.8f * sy)
            cubicTo(12.6f * sx, 5.6f * sy, 13.7f * sx, 4.8f * sy, 15.2f * sx, 4.8f * sy)
            cubicTo(17.8f * sx, 4.8f * sy, 20f * sx, 6.8f * sy, 20f * sx, 9.5f * sy)
            cubicTo(20f * sx, 12.2f * sy, 20f * sx, 15.2f * sy, 12f * sx, 20.5f * sy)
            close()
        }
        drawPath(path = p, color = tint)
    }
}

// ══════════════════════════════════════════════════════════════════════════
//  通用小组件
// ══════════════════════════════════════════════════════════════════════════

private enum class HkPillKind { Pdf, Docx, Ai }

@Composable
private fun HkTypePill(text: String, kind: HkPillKind) {
    val dark = LocalIsDark.current
    val (bg, fg) = when (kind) {
        HkPillKind.Pdf -> (if (dark) CCDarkColor.HkPdfBg else CCColor.HkPdfBg) to (if (dark) CCDarkColor.HkPdfFg else CCColor.HkPdfFg)
        HkPillKind.Docx -> (if (dark) CCDarkColor.HkDocxBg else CCColor.HkDocxBg) to (if (dark) CCDarkColor.HkDocxFg else CCColor.HkDocxFg)
        HkPillKind.Ai -> (if (dark) CCDarkColor.HkAiBg else CCColor.HkAiBg) to (if (dark) CCDarkColor.HkAiFg else CCColor.HkAiFg)
    }
    Text(
        text,
        modifier = Modifier
            .clip(RoundedCornerShape(7.dp))
            .background(bg)
            .padding(horizontal = 8.dp, vertical = 2.dp),
        color = fg,
        fontSize = 11.sp,
        fontWeight = FontWeight.Bold,
        letterSpacing = 0.02.sp,
        maxLines = 1,
    )
}

@Composable
private fun HkTagPill(text: String) {
    if (text.isBlank()) return
    val dark = LocalIsDark.current
    Text(
        text,
        modifier = Modifier
            .clip(RoundedCornerShape(7.dp))
            .background(if (dark) CCDarkColor.Chip else CCColor.HkPillBg)
            .padding(horizontal = 8.dp, vertical = 2.dp),
        color = if (dark) CCDarkColor.Grey else CCColor.Grey,
        fontSize = 11.sp,
        maxLines = 1,
    )
}

@Composable
private fun HkMetaText(text: String) {
    val dark = LocalIsDark.current
    Text(text, color = if (dark) CCDarkColor.Grey else CCColor.Grey, fontSize = 12.sp, maxLines = 1)
}

@Composable
private fun HkSoftButton(
    text: String,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    leadingSlot: (@Composable () -> Unit)? = null,
    enabled: Boolean = true,
    onClick: () -> Unit,
) {
    val dark = LocalIsDark.current
    val shape = RoundedCornerShape(CCRadius.Full)
    Row(
        modifier = modifier
            .alpha(if (enabled) 1f else 0.5f)
            .defaultMinSize(minHeight = 36.dp)
            .clip(shape)
            .background(if (dark) CCDarkColor.Chip else CCColor.Chip)
            .border(1.dp, if (dark) CCDarkColor.Hairline else CCColor.Hairline, shape)
            .clickablePressable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (leadingSlot != null) {
            leadingSlot()
            Spacer(Modifier.width(5.dp))
        } else if (icon != null) {
            Icon(
                icon,
                contentDescription = null,
                tint = if (dark) CCDarkColor.Ink else CCColor.Ink,
                modifier = Modifier.size(15.dp),
            )
            Spacer(Modifier.width(5.dp))
        }
        Text(
            text,
            color = if (dark) CCDarkColor.Ink else CCColor.Ink,
            fontSize = 13.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
        )
    }
}

@Composable
private fun HkPrimaryButton(
    text: String,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    enabled: Boolean = true,
    onClick: () -> Unit,
) {
    val dark = LocalIsDark.current
    val fg = if (dark) CCDarkColor.BrandInk else Color.White
    val shape = RoundedCornerShape(CCRadius.Full)
    Row(
        modifier = modifier
            .alpha(if (enabled) 1f else 0.5f)
            .defaultMinSize(minHeight = 36.dp)
            .clip(shape)
            .background(CCThemeColor.iris)
            .clickablePressable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (icon != null) {
            Icon(icon, contentDescription = null, tint = fg, modifier = Modifier.size(15.dp))
            Spacer(Modifier.width(5.dp))
        }
        Text(text, color = fg, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
    }
}

/** 文章类详情弹窗（AI / 公告 / 兼职共用）。 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun HekehuiArticleDialog(
    title: String,
    onClose: () -> Unit,
    meta: @Composable () -> Unit,
    keyPoints: List<String>,
    paragraphs: List<String>,
    actionLabel: String?,
    onAction: () -> Unit,
) {
    val dark = LocalIsDark.current
    val haptics = LocalHaptics.current
    CCModal(
        title = title,
        onClose = onClose,
        maxHeightFraction = 0.88f,
    ) { _ ->
        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) { meta() }
        Spacer(Modifier.height(10.dp))
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f, fill = false)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            if (keyPoints.isNotEmpty()) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(if (dark) CCDarkColor.Chip else CCColor.Chip.copy(alpha = 0.7f))
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    keyPoints.forEach { pt ->
                        Text(
                            "• $pt",
                            color = if (dark) CCDarkColor.Ink else CCColor.Ink,
                            fontSize = 12.5.sp,
                            lineHeight = 19.4.sp,
                        )
                    }
                }
            }
            paragraphs.forEach { p ->
                Text(
                    p,
                    color = if (dark) CCDarkColor.Ink else CCColor.Ink,
                    fontSize = 13.5.sp,
                    lineHeight = 23.sp,
                )
            }
        }
        if (actionLabel != null) {
            Spacer(Modifier.height(12.dp))
            HkPrimaryButton(
                text = actionLabel,
                icon = CCIcons.External,
                modifier = Modifier.fillMaxWidth(),
                onClick = {
                    haptics.light()
                    onAction()
                },
            )
        }
    }
}

// ── 小工具 ────────────────────────────────────────────────────────────────

/** 横向滚动容器（学科 chips 行）。 */
@Composable
private fun Modifier.horizontalScrollCompat(): Modifier =
    this.horizontalScroll(rememberScrollState())
