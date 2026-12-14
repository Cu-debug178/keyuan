package top.qianze.campus.feature.notices

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import top.qianze.campus.core.database.CachedNotice
import top.qianze.campus.core.database.CachedNoticeBody
import top.qianze.campus.core.database.NoticeStore
import top.qianze.campus.core.network.CampusHttpClient

data class NoticesUiState(
    val items: List<NoticeItem> = emptyList(),
    val busy: Boolean = false,
    val error: String? = null,
    val authRequired: Boolean = false,
    val failedSources: List<String> = emptyList(),
    val lastSyncedAt: Long = 0L,
)

/**
 * 校园通知仓库：
 * - Room 端侧持久化（上限 300 条元数据 + 按需缓存的正文），离线状态与切换账号后均秒开；
 * - 支持全校通知 / 校园新闻（i 科大 portal-api）、教务处（直连→WebVPN 回退）及 30 所学院按需增量抓取。
 */
class NoticeRepository(
    private val http: CampusHttpClient,
    private val store: NoticeStore,
) {
    private val _state = MutableStateFlow(NoticesUiState())
    val state: StateFlow<NoticesUiState> = _state.asStateFlow()

    /** 清除本地通知缓存（「缓存管理」用；保留订阅学院偏好）。 */
    suspend fun clearAllCache() = withContext(Dispatchers.IO) {
        store.clearAll()
        _state.value = NoticesUiState()
    }

    suspend fun loadCached() = withContext(Dispatchers.IO) {
        val list = store.listAll().map { it.toDomain() }
        _state.update { it.copy(items = list) }
    }

    suspend fun refreshAll(collegeIds: Collection<String>) = withContext(Dispatchers.IO) {
        _state.update { it.copy(busy = true, error = null, authRequired = false) }
        val existingKeys = store.listKeys()
        val collected = mutableListOf<NoticeItem>()
        val failed = mutableListOf<String>()
        var authHit = false
        var succeeded = 0

        coroutineScope {
            val portalJob = async { fetchPortal(existingKeys) }
            val jwcJob = async { fetchJwc(existingKeys) }
            val collegeJobs = NoticeRegistry.subscribedSources(collegeIds).map { col ->
                async { col.id to fetchCollege(col, existingKeys) }
            }

            val portalRes = portalJob.await()
            if (portalRes.authRequired) authHit = true
            if (portalRes.ok) {
                succeeded++
                collected.addAll(portalRes.items)
            } else {
                failed.add("全校通知")
            }

            val jwcRes = jwcJob.await()
            if (jwcRes.authRequired) authHit = true
            if (jwcRes.ok) {
                succeeded++
                collected.addAll(jwcRes.items)
            } else {
                failed.add("教务处")
            }

            for ((id, res) in collegeJobs.awaitAll()) {
                if (res.ok) {
                    succeeded++
                    collected.addAll(res.items)
                } else {
                    failed.add(NoticeRegistry.getById(id)?.shortName ?: id)
                }
            }
        }

        if (collected.isNotEmpty()) {
            val now = System.currentTimeMillis()
            val merged = NoticeParser.sortAndMatchMirrors(collected)
            store.upsertNotices(merged.map { it.toEntity(now) }, NoticeRegistry.NOTICE_MAX_ITEMS)
        }
        val latest = store.listAll().map { it.toDomain() }
        val errMsg = when {
            succeeded == 0 && authHit -> "校园网统一身份认证已过期，当前展示本地离线缓存"
            succeeded == 0 -> "暂时无法刷新校园通知，请检查网络连接"
            failed.isNotEmpty() -> "部分栏目未更新（${failed.joinToString("、")}），已保留本地缓存"
            else -> null
        }
        _state.update {
            it.copy(
                items = latest,
                busy = false,
                error = errMsg,
                authRequired = authHit && succeeded == 0,
                failedSources = failed,
                lastSyncedAt = if (succeeded > 0) System.currentTimeMillis() else it.lastSyncedAt,
            )
        }
    }

    suspend fun loadBody(item: NoticeItem): Result<NoticeBody> = withContext(Dispatchers.IO) {
        val cached = store.getBody(item.key)
        if (cached != null) {
            return@withContext Result.success(cached.toDomain())
        }
        val candidates = buildList {
            if (item.url.isNotBlank()) addAll(NoticeParser.buildCandidateUrls(item.url, preferVpn = false))
            if (item.mirrorUrl.isNotBlank()) addAll(NoticeParser.buildCandidateUrls(item.mirrorUrl, preferVpn = true))
        }.distinct()

        var authHit = false
        for (target in candidates) {
            val resp = runCatching { http.get(target, timeoutMs = 12_000L) }.getOrNull() ?: continue
            if (resp.status !in 200..299 || resp.body.isBlank()) continue
            val parsed = NoticeParser.parseNoticeBodyHtml(resp.body, resp.finalUrl, item.title)
            if (parsed.loginRequired) {
                authHit = true
                continue
            }
            if (parsed.paragraphs.isNotEmpty() || parsed.images.isNotEmpty() || parsed.attachments.isNotEmpty()) {
                val finalBody = parsed.copy(
                    title = parsed.title.ifBlank { item.title },
                    date = parsed.date.ifBlank { item.date },
                    dept = parsed.dept.ifBlank { item.dept.ifBlank { item.sourceName } },
                )
                store.saveBody(finalBody.toEntity(item.key))
                return@withContext Result.success(finalBody)
            }
        }
        val msg = if (authHit) "该通知需登录后查看，请先完成统一身份认证" else "正文加载失败，可尝试在浏览器中打开原文"
        Result.failure(IllegalStateException(msg))
    }

    private data class SourceFetchResult(
        val ok: Boolean,
        val items: List<NoticeItem> = emptyList(),
        val authRequired: Boolean = false,
    )

    private fun fetchPortal(existingKeys: Set<String>): SourceFetchResult {
        val hasCache = existingKeys.any { it.startsWith("school:") || it.startsWith("news:") }
        val maxPages = if (hasCache) 1 else 3
        val allItems = mutableListOf<NoticeItem>()
        var okAny = false
        var authRequired = false

        for ((colId, tag, name) in NoticeParser.PORTAL_COLUMNS) {
            val pages = mutableListOf<List<NoticeItem>>()
            for (pageNo in 1..maxPages) {
                val url = "${NoticeParser.PORTAL_API_BASE}?kw=&columnId=$colId&pageNo=$pageNo&pageSize=20&loadContent=false&loadPicContents=true&sf_request_type=ajax"
                val resp = runCatching { http.get(url, timeoutMs = 12_000L) }.getOrNull() ?: break
                if (NoticeParser.isLoginLandingUrl(resp.finalUrl) || resp.status == 401 || resp.status == 403) {
                    authRequired = true
                    break
                }
                if (resp.status !in 200..299) break
                val parsed = NoticeParser.parsePortalJson(resp.body, tag, name)
                if (parsed.isEmpty()) break
                okAny = true
                pages.add(parsed)
            }
            if (pages.isNotEmpty()) {
                val plan = NoticeParser.collectIncrementalPages(pages, existingKeys, maxPages)
                allItems.addAll(plan.newItems)
            }
        }
        return SourceFetchResult(ok = okAny, items = allItems, authRequired = authRequired && !okAny)
    }

    private fun fetchJwc(existingKeys: Set<String>): SourceFetchResult {
        val hasCache = existingKeys.any { it.startsWith("jwc:") }
        val maxPages = if (hasCache) 1 else 3
        var authRequired = false

        for (entry in listOf(NoticeParser.JWC_LIST_DIRECT, NoticeParser.JWC_LIST_VPN)) {
            val pages = mutableListOf<List<NoticeItem>>()
            var nextUrl = entry
            for (pageNo in 1..maxPages) {
                val resp = runCatching { http.get(nextUrl, timeoutMs = 10_000L) }.getOrNull() ?: break
                if (NoticeParser.isLoginLandingUrl(resp.finalUrl)) {
                    authRequired = true
                    break
                }
                if (resp.status !in 200..299) break
                val list = NoticeParser.parseJwcListHtml(resp.body, resp.finalUrl)
                if (list.isEmpty()) break
                pages.add(list)
                if (pageNo >= maxPages) break
                val nxt = NoticeParser.findNextPageUrl(resp.body, resp.finalUrl)
                if (nxt.isBlank() || nxt == nextUrl) break
                nextUrl = nxt
            }
            if (pages.isNotEmpty()) {
                val plan = NoticeParser.collectIncrementalPages(pages, existingKeys, maxPages)
                return SourceFetchResult(ok = true, items = plan.newItems, authRequired = false)
            }
        }
        return SourceFetchResult(ok = false, authRequired = authRequired)
    }

    private fun fetchCollege(college: CollegeSource, existingKeys: Set<String>): SourceFetchResult {
        val hasCache = existingKeys.any { it.startsWith("${college.id}:") }
        val maxPages = if (hasCache) 1 else 3
        val pages = mutableListOf<List<NoticeItem>>()
        var nextUrl = college.listUrl
        for (pageNo in 1..maxPages) {
            val resp = runCatching { http.get(nextUrl, timeoutMs = 10_000L) }.getOrNull() ?: break
            if (NoticeParser.isLoginLandingUrl(resp.finalUrl) || resp.status !in 200..299) break
            val list = NoticeParser.parseCollegeListHtml(resp.body, resp.finalUrl, college)
            if (list.isEmpty()) break
            pages.add(list)
            if (pageNo >= maxPages) break
            val nxt = NoticeParser.findNextPageUrl(resp.body, resp.finalUrl)
            if (nxt.isBlank() || nxt == nextUrl) break
            nextUrl = nxt
        }
        if (pages.isEmpty()) return SourceFetchResult(ok = false)
        val plan = NoticeParser.collectIncrementalPages(pages, existingKeys, maxPages)
        return SourceFetchResult(ok = true, items = plan.newItems)
    }

    private fun CachedNotice.toDomain() = NoticeItem(
        source = source,
        sourceName = sourceName,
        id = id,
        title = title,
        date = date,
        dept = dept,
        url = url,
        mirrorUrl = mirrorUrl,
    )

    private fun NoticeItem.toEntity(now: Long) = CachedNotice(
        key = key,
        source = source,
        sourceName = sourceName,
        id = id,
        title = title,
        date = date,
        dept = dept,
        url = url,
        mirrorUrl = mirrorUrl,
        cachedAt = now,
    )

    private fun NoticeBody.toEntity(key: String) = CachedNoticeBody(
        key = key,
        title = title,
        date = date,
        dept = dept,
        paragraphsJson = buildJsonArray { paragraphs.forEach { add(kotlinx.serialization.json.JsonPrimitive(it)) } }.toString(),
        imagesJson = buildJsonArray { images.forEach { add(kotlinx.serialization.json.JsonPrimitive(it)) } }.toString(),
        attachmentsJson = buildJsonArray {
            attachments.forEach { a ->
                add(buildJsonObject { put("name", a.name); put("url", a.url) })
            }
        }.toString(),
        url = url,
        fetchedAt = System.currentTimeMillis(),
    )

    private fun CachedNoticeBody.toDomain(): NoticeBody {
        val paras = runCatching {
            Json.parseToJsonElement(paragraphsJson).jsonArray.mapNotNull { it.jsonPrimitive.contentOrNull }
        }.getOrDefault(emptyList())
        val imgs = runCatching {
            Json.parseToJsonElement(imagesJson).jsonArray.mapNotNull { it.jsonPrimitive.contentOrNull }
        }.getOrDefault(emptyList())
        val atts = runCatching {
            Json.parseToJsonElement(attachmentsJson).jsonArray.map { el ->
                val o = el.jsonObject
                NoticeAttachment(
                    name = o["name"]?.jsonPrimitive?.contentOrNull.orEmpty(),
                    url = o["url"]?.jsonPrimitive?.contentOrNull.orEmpty(),
                )
            }
        }.getOrDefault(emptyList())
        return NoticeBody(title, date, dept, paras, imgs, atts, url, loginRequired = false)
    }
}
