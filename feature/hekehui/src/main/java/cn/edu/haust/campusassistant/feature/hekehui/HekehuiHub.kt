package cn.edu.haust.campusassistant.feature.hekehui

import android.content.Context
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import cn.edu.haust.campusassistant.core.capability.CampusMedia
import cn.edu.haust.campusassistant.core.design.component.CCGlassIconButton
import cn.edu.haust.campusassistant.core.design.component.CCSegmentSize
import cn.edu.haust.campusassistant.core.design.component.CCSegmented
import cn.edu.haust.campusassistant.core.design.component.CCEmpty
import cn.edu.haust.campusassistant.core.design.component.clickablePressable
import cn.edu.haust.campusassistant.core.design.icon.CCIcons
import cn.edu.haust.campusassistant.core.design.theme.LocalHaptics
import cn.edu.haust.campusassistant.core.design.theme.LocalIsDark
import cn.edu.haust.campusassistant.core.design.token.CCColor
import cn.edu.haust.campusassistant.core.design.token.CCDarkColor
import cn.edu.haust.campusassistant.core.design.token.CCFontSize
import cn.edu.haust.campusassistant.core.design.token.CCMotion
import cn.edu.haust.campusassistant.core.design.token.CCRadius
import cn.edu.haust.campusassistant.core.design.token.CCShadow
import cn.edu.haust.campusassistant.core.design.token.CCThemeColor
import kotlinx.coroutines.Dispatchers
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
    onOpenInApp: (String, String) -> Unit = { _, _ -> },
    /** 外层 PageHeader 刷新圆钮触发的强制刷新计数（每次 +1 触发一次 force 同步）。 */
    refreshTrigger: Int = 0,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val haptics = LocalHaptics.current
    val dark = LocalIsDark.current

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
    val gpaSummary = remember(gpaCourses) { HekehuiPure.summarizeGpa(gpaCourses) }

    val hubOptions = buildList {
        add("resources" to "资料 (${catalog.resources.size})")
        add("ai" to "AI (${catalog.aiNews.size})")
        add("gpa" to "GPA")
        if (hasCampusExtras) add("campus" to "资讯")
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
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
                    hubTab = v
                    when (v) {
                        "ai" -> onTrack("hk_ai")
                        "gpa" -> onTrack("hk_gpa")
                    }
                },
                modifier = Modifier.weight(1f),
                size = CCSegmentSize.Sm,
            )
            if (syncing) {
                Box(Modifier.size(38.dp), contentAlignment = Alignment.Center) {
                    androidx.compose.material3.CircularProgressIndicator(
                        modifier = Modifier.size(18.dp),
                        strokeWidth = 2.dp,
                        color = CCThemeColor.iris,
                    )
                }
            } else {
                CCGlassIconButton(
                    icon = CCIcons.Refresh,
                    contentDescription = "刷新河科汇目录",
                    onClick = { haptics.light(); refreshCatalog(true) },
                )
            }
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

        when (hubTab) {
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

        Spacer(Modifier.height(96.dp))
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
            onOpenInApp = { url, title -> onOpenInApp(url, title) },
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
    val dark = LocalIsDark.current
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        HkSearchBox(query = query, onQuery = onQuery)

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

        if (visibleResources.isEmpty()) {
            CCEmpty(
                title = if (discipline == "收藏") "暂无收藏资料" else "当前条件下暂无学习资料",
                sub = "可切换学科或清空关键词查看全部资料。",
                icon = CCIcons.Book,
            )
        } else {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                visibleResources.forEach { item ->
                    ResourceCard(
                        item = item,
                        favorited = item.id in favSet,
                        onToggleFavorite = { onToggleFavorite(item.id) },
                        onOpen = { onOpenPreview(item) },
                    )
                }
                if (hasMore) {
                    Box(Modifier.fillMaxWidth().padding(vertical = 6.dp), contentAlignment = Alignment.Center) {
                        HkSoftButton(
                            text = "已显示 ${visibleResources.size} / $filteredTotal 份 · 加载更多",
                            onClick = onLoadMore,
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
    val shape = RoundedCornerShape(14.dp)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(40.dp)
            .clip(shape)
            .background(if (dark) CCDarkColor.Card else CCColor.Card)
            .border(1.dp, if (dark) CCDarkColor.Hairline else CCColor.Hairline, shape)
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
            modifier = Modifier.weight(1f).semantics { contentDescription = "搜索学习资料" },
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
                    .clickable { onQuery("") }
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
    val shape = RoundedCornerShape(CCRadius.Full)
    val bg = if (active) CCThemeColor.iris else if (dark) CCDarkColor.Card else CCColor.Card
    val fg = if (active) Color.White else if (dark) CCDarkColor.Grey else CCColor.Grey
    val border = if (active) CCThemeColor.iris else if (dark) CCDarkColor.Hairline else CCColor.Hairline
    Box(
        modifier = Modifier
            .clip(shape)
            .background(bg)
            .border(1.dp, border, shape)
            .clickablePressable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 6.dp)
            .then(if (empty && !active) Modifier.alpha(0.62f) else Modifier),
    ) {
        Text(label, color = fg, fontSize = 12.sp, fontWeight = FontWeight(550), maxLines = 1)
    }
}

@Composable
private fun ResourceCard(
    item: ResourceItem,
    favorited: Boolean,
    onToggleFavorite: () -> Unit,
    onOpen: () -> Unit,
) {
    val dark = LocalIsDark.current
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
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Row(
                modifier = Modifier.weight(1f),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically,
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
                    .clickable(onClick = onToggleFavorite)
                    .semantics { contentDescription = if (favorited) "取消收藏" else "收藏资料" },
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    CCIcons.Heart,
                    contentDescription = null,
                    tint = if (favorited) CCColor.NoticesDot else if (dark) CCDarkColor.Grey else CCColor.Grey,
                    modifier = Modifier.size(17.dp),
                )
            }
        }
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clickablePressable(onClick = onOpen),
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
    val dark = LocalIsDark.current
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth().horizontalScrollCompat(),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            HekehuiConstants.AI_CATEGORIES.forEach { cat ->
                HkChip(label = cat, active = category == cat, onClick = { onCategory(cat) })
            }
        }
        if (items.isEmpty()) {
            CCEmpty(title = "当前分类暂无文章", sub = "稍后刷新同步最新 AI 学习与科研动态。", icon = CCIcons.Sparkles)
        } else {
            items.forEach { item ->
                AiCard(item = item, onClick = { onOpen(item) })
            }
        }
    }
}

@Composable
private fun AiCard(item: AiNewsItem, onClick: () -> Unit) {
    val dark = LocalIsDark.current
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
            .clickablePressable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 13.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
            HkTypePill(item.category, HkPillKind.Ai)
            HkTagPill(item.publishedAt)
        }
        Text(item.title, color = if (dark) CCDarkColor.Ink else CCColor.Ink, fontSize = 15.sp, fontWeight = FontWeight.Bold, lineHeight = 20.7.sp)
        Text(item.summary, color = if (dark) CCDarkColor.Grey else CCColor.Grey, fontSize = 12.5.sp, lineHeight = 18.75.sp)
        Row(
            modifier = Modifier.fillMaxWidth().padding(top = 6.dp),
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
    val dark = LocalIsDark.current
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        announcements.forEach { a ->
            CampusCard(
                pill = { HkTypePill(a.category, HkPillKind.Pdf) },
                tag = a.department,
                title = a.title,
                summary = a.summary,
                onClick = { onOpenNotice(a) },
            )
        }
        jobs.forEach { j ->
            CampusCard(
                pill = { HkTypePill(j.salaryText, HkPillKind.Docx) },
                tag = j.company,
                title = j.title,
                summary = j.summary,
                onClick = { onOpenJob(j) },
            )
        }
    }
    if (dark) Unit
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
    val shape = RoundedCornerShape(CCRadius.Card)
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(if (dark) CCDarkColor.Card else CCColor.Card)
            .clickablePressable(onClick = onClick)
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
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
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
                .clip(RoundedCornerShape(CCRadius.Card))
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
                        .clip(RoundedCornerShape(11.dp))
                        .background(CCThemeColor.iris)
                        .clickablePressable(onClick = onAdd)
                        .padding(horizontal = 16.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text("添加", color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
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
                            .clip(RoundedCornerShape(CCRadius.Card))
                            .background(if (dark) CCDarkColor.Card else CCColor.Card)
                            .padding(horizontal = 12.dp, vertical = 11.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                            Text(c.name, color = if (dark) CCDarkColor.Ink else CCColor.Ink, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                            Text(
                                "${trimNum(c.credits)} 学分 · ${trimNum(c.score)} 分 · 5.0 绩点 ${HekehuiPure.twoDecimals(HekehuiPure.scoreToGpa5(c.score))}",
                                color = if (dark) CCDarkColor.Grey else CCColor.Grey,
                                fontSize = 12.sp,
                            )
                        }
                        Box(
                            modifier = Modifier
                                .size(30.dp)
                                .clip(CircleShape)
                                .clickable { onRemove(c.id) }
                                .semantics { contentDescription = "删除 ${c.name}" },
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                CCIcons.Close,
                                contentDescription = null,
                                tint = if (dark) CCDarkColor.Grey else CCColor.Grey,
                                modifier = Modifier.size(16.dp),
                            )
                        }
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
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(CCRadius.Card))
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
            )
            if (suffix.isNotEmpty()) {
                Text(
                    suffix,
                    color = if (dark) CCDarkColor.Grey else CCColor.Grey,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Medium,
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
    val shape = RoundedCornerShape(11.dp)
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(38.dp)
            .clip(shape)
            .background(if (dark) CCDarkColor.Ground else CCColor.Ground)
            .border(1.dp, if (dark) CCDarkColor.Hairline else CCColor.Hairline, shape)
            .padding(horizontal = 11.dp),
        contentAlignment = Alignment.CenterStart,
    ) {
        BasicTextField(
            value = value,
            onValueChange = onValue,
            singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = keyboardType),
            modifier = Modifier.fillMaxWidth().semantics { contentDescription = contentDesc },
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
    var docxParagraphs by remember(resource.id) { mutableStateOf<List<String>>(emptyList()) }
    var pdfBitmap by remember(resource.id) { mutableStateOf<android.graphics.Bitmap?>(null) }
    var pdfPage by remember(resource.id) { mutableStateOf(1) }
    var pdfTotal by remember(resource.id) { mutableStateOf(0) }
    var pdfRenderer by remember(resource.id) { mutableStateOf<PdfPreviewRenderer?>(null) }
    var cachedBytes by remember(resource.id) { mutableStateOf<ByteArray?>(null) }
    var downloading by remember(resource.id) { mutableStateOf(false) }

    fun loadBytes(): ByteArray {
        cachedBytes?.let { return it }
        val bytes = repository.downloadDocument(resource.r2Url)
        cachedBytes = bytes
        return bytes
    }

    fun renderPdfPage(index: Int) {
        val renderer = pdfRenderer ?: return
        val bmp = renderer.renderPage(index - 1, 1.5f * density.density)
        if (bmp != null) {
            pdfBitmap = bmp
            pdfPage = index
        }
    }

    LaunchedEffect(resource.id) {
        loading = true
        errorMsg = ""
        docxParagraphs = emptyList()
        pdfBitmap = null
        pdfPage = 1
        pdfTotal = 0
        runCatching {
            withContext(Dispatchers.IO) {
                val bytes = loadBytes()
                if (resource.fileType.equals("docx", ignoreCase = true)) {
                    docxParagraphs = DocxPreviewParser.extractParagraphs(bytes)
                } else {
                    val file = File(context.cacheDir, "hekehui_${resource.id}.pdf")
                    file.writeBytes(bytes)
                    val renderer = PdfPreviewRenderer(file)
                    pdfRenderer?.close()
                    pdfRenderer = renderer
                    pdfTotal = renderer.pageCount
                    pdfBitmap = renderer.renderPage(0, 1.5f * density.density)
                    pdfPage = 1
                }
            }
            loading = false
        }.onFailure { err ->
            errorMsg = err.message ?: "在线预览加载失败，可直接下载查看"
            loading = false
        }
    }

    androidx.compose.runtime.DisposableEffect(resource.id) {
        onDispose { pdfRenderer?.close() }
    }

    Dialog(
        onDismissRequest = onClose,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Column(
            modifier = Modifier
                .padding(horizontal = 20.dp)
                .fillMaxWidth()
                .widthIn(max = 440.dp)
                .clip(RoundedCornerShape(24.dp))
                .background(if (dark) CCDarkColor.Card else CCColor.Card)
                .border(1.dp, if (dark) CCDarkColor.Hairline else CCColor.Hairline, RoundedCornerShape(24.dp))
                .padding(20.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            // 标题 + 关闭
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text(
                    resource.title,
                    modifier = Modifier.weight(1f),
                    color = if (dark) CCDarkColor.Ink else CCColor.Ink,
                    fontSize = 17.sp,
                    fontWeight = FontWeight.Bold,
                )
                CCGlassIconButton(
                    icon = CCIcons.Close,
                    contentDescription = "关闭弹窗",
                    onClick = onClose,
                )
            }

            // meta
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically,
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

            // 预览框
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
                        androidx.compose.material3.CircularProgressIndicator(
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
                            modifier = Modifier.fillMaxWidth().padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            if (docxParagraphs.isEmpty()) {
                                Text(DocxPreviewParser.EMPTY_DOC_TEXT, color = if (dark) CCDarkColor.Ink else CCColor.Ink, fontSize = 13.5.sp)
                            } else {
                                docxParagraphs.forEach { p ->
                                    Text(
                                        p,
                                        color = if (dark) CCDarkColor.Ink else CCColor.Ink,
                                        fontSize = 13.5.sp,
                                        lineHeight = 22.3.sp,
                                    )
                                }
                            }
                        }
                    }

                    pdfBitmap != null -> {
                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            Image(
                                bitmap = pdfBitmap!!.asImageBitmap(),
                                contentDescription = "${resource.title} 第 $pdfPage 页",
                                contentScale = ContentScale.FillWidth,
                                modifier = Modifier.fillMaxWidth(),
                            )
                            if (pdfTotal > 1) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 12.dp, vertical = 10.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    HkSoftButton(
                                        text = "上一页",
                                        enabled = pdfPage > 1 && !loading,
                                        onClick = {
                                            haptics.light()
                                            renderPdfPage(pdfPage - 1)
                                        },
                                    )
                                    Text(
                                        "第 $pdfPage / $pdfTotal 页",
                                        color = if (dark) CCDarkColor.Grey else CCColor.Grey,
                                        fontSize = 12.5.sp,
                                    )
                                    HkSoftButton(
                                        text = "下一页",
                                        enabled = pdfPage < pdfTotal && !loading,
                                        onClick = {
                                            haptics.light()
                                            renderPdfPage(pdfPage + 1)
                                        },
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // 动作区
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                HkSoftButton(
                    text = if (isFavorited) "已收藏" else "收藏",
                    icon = CCIcons.Heart,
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
                    text = "下载原文件",
                    icon = CCIcons.External,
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
                                withContext(Dispatchers.IO) {
                                    val bytes = loadBytes()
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
                            if (ok) onToast("已保存到 Download/科小喵/河科汇") else {
                                if (!onOpenExternal(resource.r2Url)) onToast("下载失败，请稍后重试")
                            }
                        }
                    },
                )
            }
        }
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
    enabled: Boolean = true,
    onClick: () -> Unit,
) {
    val dark = LocalIsDark.current
    val shape = RoundedCornerShape(CCRadius.Full)
    Row(
        modifier = modifier
            .defaultMinSize(minHeight = 36.dp)
            .clip(shape)
            .background(if (dark) CCDarkColor.Chip else CCColor.Chip)
            .border(1.dp, if (dark) CCDarkColor.Hairline else CCColor.Hairline, shape)
            .clickablePressable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (icon != null) {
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
    onClick: () -> Unit,
) {
    val shape = RoundedCornerShape(CCRadius.Full)
    Row(
        modifier = modifier
            .defaultMinSize(minHeight = 36.dp)
            .clip(shape)
            .background(CCThemeColor.iris)
            .clickablePressable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (icon != null) {
            Icon(icon, contentDescription = null, tint = Color.White, modifier = Modifier.size(15.dp))
            Spacer(Modifier.width(5.dp))
        }
        Text(text, color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
    }
}

/** 文章类详情弹窗（AI / 公告 / 兼职共用）。 */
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
    Dialog(
        onDismissRequest = onClose,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Column(
            modifier = Modifier
                .padding(horizontal = 20.dp)
                .fillMaxWidth()
                .widthIn(max = 440.dp)
                .clip(RoundedCornerShape(24.dp))
                .background(if (dark) CCDarkColor.Card else CCColor.Card)
                .border(1.dp, if (dark) CCDarkColor.Hairline else CCColor.Hairline, RoundedCornerShape(24.dp))
                .padding(20.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text(
                    title,
                    modifier = Modifier.weight(1f),
                    color = if (dark) CCDarkColor.Ink else CCColor.Ink,
                    fontSize = 17.sp,
                    fontWeight = FontWeight.Bold,
                )
                CCGlassIconButton(
                    icon = CCIcons.Close,
                    contentDescription = "关闭弹窗",
                    onClick = onClose,
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) { meta() }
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
            if (actionLabel != null) {
                HkPrimaryButton(
                    text = actionLabel,
                    icon = CCIcons.External,
                    modifier = Modifier.fillMaxWidth(),
                    onClick = onAction,
                )
            }
        }
    }
}

// ── 小工具 ────────────────────────────────────────────────────────────────

/** 横向滚动容器（学科 chips 行）。 */
@Composable
private fun Modifier.horizontalScrollCompat(): Modifier =
    this.horizontalScroll(rememberScrollState())
