package top.qianze.campus.feature.notices

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AttachFile
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DoneAll
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import kotlinx.coroutines.launch
import top.qianze.campus.core.datastore.AppPrefs
import top.qianze.campus.core.datastore.UserPreferences
import top.qianze.campus.core.design.component.CCSegmentSize
import top.qianze.campus.core.design.component.CCSegmented
import top.qianze.campus.core.design.component.ScreenHeader
import top.qianze.campus.core.design.component.SolidCard
import top.qianze.campus.core.design.theme.LocalIsDark
import top.qianze.campus.core.design.token.CCColor
import top.qianze.campus.core.design.token.CCDarkColor
import top.qianze.campus.core.design.token.CCRadius
import top.qianze.campus.core.design.token.CCSpace

@Composable
fun NoticesScreen(
    repository: NoticeRepository,
    prefs: AppPrefs,
    onRequestSchoolLogin: () -> Unit,
) {
    val state by repository.state.collectAsState()
    val userPrefs by prefs.preferences.collectAsState(initial = UserPreferences())
    val scope = rememberCoroutineScope()
    val dark = LocalIsDark.current
    val ink = if (dark) CCDarkColor.Ink else CCColor.Ink
    val grey = if (dark) CCDarkColor.Grey else CCColor.Grey

    var filter by remember { mutableStateOf("all") }
    var search by remember { mutableStateOf("") }
    var showCollegePicker by remember { mutableStateOf(false) }
    var openedNotice by remember { mutableStateOf<NoticeItem?>(null) }

    LaunchedEffect(Unit) {
        repository.loadCached()
        repository.refreshAll(userPrefs.subscribedColleges)
    }

    val subscribedColleges = remember(userPrefs.subscribedColleges) {
        NoticeRegistry.subscribedSources(userPrefs.subscribedColleges)
    }

    val unreadCount = remember(state.items, userPrefs.readNoticeKeys) {
        state.items.count { it.key !in userPrefs.readNoticeKeys }
    }

    val filtered = remember(state.items, filter, search, userPrefs.readNoticeKeys) {
        val q = search.trim()
        state.items.filter { item ->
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

    Column(modifier = Modifier.fillMaxSize()) {
        Column(modifier = Modifier.padding(horizontal = CCSpace.Side, vertical = 12.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                ScreenHeader(
                    title = "通知",
                    subtitle = if (unreadCount > 0) "共 ${state.items.size} 条 · $unreadCount 条未读" else "共 ${state.items.size} 条 · 已全部读完",
                )
                Row {
                    if (unreadCount > 0) {
                        IconButton(
                            onClick = {
                                scope.launch { prefs.markAllNoticesRead(state.items.map { it.key }) }
                            },
                        ) {
                            Icon(Icons.Filled.DoneAll, contentDescription = "全部已读", tint = ink)
                        }
                    }
                    IconButton(
                        onClick = { scope.launch { repository.refreshAll(userPrefs.subscribedColleges) } },
                        enabled = !state.busy,
                    ) {
                        Icon(Icons.Filled.Refresh, contentDescription = "刷新通知", tint = ink)
                    }
                }
            }

            Spacer(Modifier.height(10.dp))

            OutlinedTextField(
                value = search,
                onValueChange = { search = it },
                placeholder = { Text("搜索通知标题或发布部门") },
                leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                singleLine = true,
                shape = RoundedCornerShape(CCRadius.Card),
                modifier = Modifier.fillMaxWidth(),
            )

            Spacer(Modifier.height(8.dp))

            // 通知来源分组：参考端 `Subs.tsx` 的 notice-channels，用 LiquidSegmented 承载
            // 核心来源（全部 / 未读 / 教务处 / 全校 / 新闻）；订阅学院动态较多，保留 chip 行。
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
                    Text("订阅学院 (${subscribedColleges.size}/5)")
                }
            }
        }

        if (state.busy) {
            LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
        }

        LazyColumn(
            contentPadding = PaddingValues(horizontal = CCSpace.Side, vertical = 6.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            if (state.error != null) {
                item {
                    Surface(
                        color = CCColor.ChargingBg,
                        shape = RoundedCornerShape(CCRadius.Tile),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = state.error.orEmpty(),
                                color = CCColor.ChargingText,
                                fontSize = 12.5.sp,
                                modifier = Modifier.weight(1f),
                            )
                            if (state.authRequired) {
                                TextButton(onClick = onRequestSchoolLogin) { Text("去登录") }
                            }
                        }
                    }
                }
            }

            if (filtered.isEmpty() && !state.busy) {
                item {
                    SolidCard(modifier = Modifier.fillMaxWidth()) {
                        Column(
                            modifier = Modifier.padding(20.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Text(
                                text = if (state.items.isEmpty()) "暂无离线通知缓存" else "当前筛选下没有通知",
                                fontWeight = FontWeight.Bold,
                                color = ink,
                            )
                            Text(
                                text = "教务处与各学院官网支持直连抓取，全校通知需先在「学习」或「我的」完成统一身份认证。",
                                fontSize = 13.sp,
                                color = grey,
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                OutlinedButton(onClick = { scope.launch { repository.refreshAll(userPrefs.subscribedColleges) } }) {
                                    Text("立即刷新")
                                }
                                TextButton(onClick = onRequestSchoolLogin) {
                                    Text("统一身份认证")
                                }
                            }
                        }
                    }
                }
            } else {
                items(filtered, key = { it.key }) { item ->
                    val unread = item.key !in userPrefs.readNoticeKeys
                    SolidCard(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                openedNotice = item
                                scope.launch { prefs.markNoticeRead(item.key) }
                            },
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(14.dp),
                            verticalAlignment = Alignment.Top,
                        ) {
                            Box(
                                modifier = Modifier
                                    .padding(top = 6.dp)
                                    .size(8.dp)
                                    .clip(CircleShape)
                                    .background(if (unread) CCColor.Iris else CCColor.Hairline),
                            )
                            Spacer(Modifier.width(10.dp))
                            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Text(
                                    text = item.title,
                                    fontWeight = if (unread) FontWeight.Bold else FontWeight.Medium,
                                    fontSize = 15.sp,
                                    color = ink,
                                    lineHeight = 21.sp,
                                )
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                ) {
                                    Text(
                                        text = listOf(item.sourceName, item.dept)
                                            .distinct()
                                            .filter(String::isNotBlank)
                                            .joinToString(" · "),
                                        fontSize = 12.sp,
                                        color = grey,
                                    )
                                    Text(item.date.ifBlank { "日期未知" }, fontSize = 12.sp, color = grey)
                                }
                            }
                        }
                    }
                }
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
                val ordered = userPrefs.subscribedColleges.filter { it in next } + next.filter { it !in userPrefs.subscribedColleges }
                scope.launch {
                    prefs.setSubscribedColleges(ordered)
                    repository.refreshAll(ordered)
                }
            },
        )
    }

    openedNotice?.let { notice ->
        NoticeDetailDialog(
            item = notice,
            repository = repository,
            onDismiss = { openedNotice = null },
        )
    }
}

@Composable
private fun CollegeSubscriptionDialog(
    selected: Set<String>,
    onDismiss: () -> Unit,
    onSave: (Set<String>) -> Unit,
) {
    var draft by remember(selected) { mutableStateOf(selected) }
    var query by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("订阅学院通知（${draft.size}/${NoticeRegistry.MAX_SUBSCRIBED_COLLEGES}）") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    placeholder = { Text("搜索学院名称") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                Column(
                    modifier = Modifier
                        .height(320.dp)
                        .verticalScroll(rememberScrollState()),
                ) {
                    NoticeRegistry.COLLEGE_GROUPS.forEach { group ->
                        val items = NoticeRegistry.COLLEGES.filter { c ->
                            c.group == group &&
                                (query.isBlank() || c.shortName.contains(query, true) || c.fullName.contains(query, true))
                        }
                        if (items.isNotEmpty()) {
                            Text(
                                text = group,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                color = CCColor.Iris,
                                modifier = Modifier.padding(top = 8.dp, bottom = 4.dp),
                            )
                            items.forEach { col ->
                                val checked = col.id in draft
                                val canAdd = checked || draft.size < NoticeRegistry.MAX_SUBSCRIBED_COLLEGES
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable(enabled = canAdd) {
                                            draft = if (checked) draft - col.id else draft + col.id
                                        }
                                        .padding(vertical = 4.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Checkbox(
                                        checked = checked,
                                        enabled = canAdd,
                                        onCheckedChange = {
                                            draft = if (checked) draft - col.id else draft + col.id
                                        },
                                    )
                                    Column {
                                        Text(col.shortName, fontSize = 14.sp, fontWeight = FontWeight.Medium)
                                        Text(col.fullName, fontSize = 11.5.sp, color = CCColor.Grey)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = { onSave(draft) }) { Text("保存并同步") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("取消") }
        },
    )
}

@Composable
private fun NoticeDetailDialog(
    item: NoticeItem,
    repository: NoticeRepository,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    var body by remember { mutableStateOf<NoticeBody?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    var loading by remember { mutableStateOf(true) }
    val dark = LocalIsDark.current
    val ink = if (dark) CCDarkColor.Ink else CCColor.Ink
    val bodyColor = if (dark) CCDarkColor.Body else CCColor.Body
    val grey = if (dark) CCDarkColor.Grey else CCColor.Grey

    LaunchedEffect(item.key) {
        loading = true
        error = null
        repository.loadBody(item)
            .onSuccess { body = it }
            .onFailure { error = it.message ?: "正文加载失败" }
        loading = false
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Surface(
            modifier = Modifier.fillMaxSize(),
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
                    IconButton(
                        onClick = {
                            if (item.url.isNotBlank()) {
                                runCatching {
                                    context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(item.url)))
                                }
                            }
                        },
                    ) {
                        Icon(Icons.AutoMirrored.Filled.OpenInNew, contentDescription = "打开原文", tint = CCColor.Iris)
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
                    if (error != null) {
                        Surface(
                            color = CCColor.ChargingBg,
                            shape = RoundedCornerShape(CCRadius.Tile),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text(error.orEmpty(), color = CCColor.ChargingText, fontSize = 13.5.sp)
                                if (item.url.isNotBlank()) {
                                    OutlinedButton(
                                        onClick = {
                                            runCatching {
                                                context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(item.url)))
                                            }
                                        },
                                    ) { Text("在浏览器打开原文") }
                                }
                            }
                        }
                    } else {
                        body?.paragraphs?.forEach { p ->
                            Text(
                                text = p,
                                fontSize = 15.5.sp,
                                color = bodyColor,
                                lineHeight = 24.sp,
                            )
                        }
                        if (!body?.attachments.isNullOrEmpty()) {
                            Spacer(Modifier.height(6.dp))
                            Text("附件", fontWeight = FontWeight.Bold, fontSize = 15.sp, color = ink)
                            body!!.attachments.forEach { att ->
                                SolidCard(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable {
                                            runCatching {
                                                context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(att.url)))
                                            }
                                        },
                                ) {
                                    Row(
                                        modifier = Modifier.padding(12.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    ) {
                                        Icon(Icons.Filled.AttachFile, contentDescription = null, tint = CCColor.Iris)
                                        Text(att.name, fontSize = 14.sp, color = CCColor.Iris, modifier = Modifier.weight(1f))
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
