package cn.edu.haust.campusassistant.feature.notices

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import cn.edu.haust.campusassistant.core.network.RefreshQueue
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
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import cn.edu.haust.campusassistant.core.database.CachedNotice
import cn.edu.haust.campusassistant.core.database.CachedNoticeBody
import cn.edu.haust.campusassistant.core.database.NoticeStore
import cn.edu.haust.campusassistant.core.network.CampusHttpClient
import cn.edu.haust.campusassistant.core.network.CampusHttpResponse
import cn.edu.haust.campusassistant.core.network.CampusPageHtml

/**
 * 按来源独立聚合的认证结果（N-07，`notices.ts:1089-1102`）：
 * 某个来源认证过期不能被其它来源的成功掩盖。
 */
data class NoticeAuthBySource(
    /** 任来源认证失败时为 true。 */
    val anyAuthRequired: Boolean = false,
    /** 仅 portal（全校通知/校园新闻）认证失败。 */
    val portalAuthRequired: Boolean = false,
    /** 认证失败的来源 id 列表（`school` / `news` / `jwc` / 学院 id）。 */
    val authFailedSources: List<String> = emptyList(),
)

data class NoticesUiState(
    val items: List<NoticeItem> = emptyList(),
    val busy: Boolean = false,
    val error: String? = null,
    val authRequired: Boolean = false,
    /** N-07：portal 单独派生的认证失效标志（页面顶部横幅用）。 */
    val portalAuthRequired: Boolean = false,
    /** N-07：认证失败的来源 id 列表。 */
    val authFailedSources: List<String> = emptyList(),
    val failedSources: List<String> = emptyList(),
    val stale: Boolean = false,
    val lastSyncedAt: Long = 0L,
    /** N-01：正文图片远程拉取器（由 app 层注入 CampusHttpClient；测试可为 null）。 */
    val imageFetcher: suspend (String, String?) -> ByteArray? = { _, _ -> null },
)

/** 原仓 notices.fetchList(engine) WebView 回退结果（api.ts:2239-2249）。 */
data class NoticeWebListResult(
    val items: List<NoticeItem>,
    val failedSources: List<String>,
    val portalAuthRequired: Boolean = false,
    val authRequired: Boolean = false,
)

/** 正文加载结果：成功时带 [NoticeBody]，失败时带机器可读原因（N-11）。 */
sealed class NoticeBodyResult {
    data class Success(val body: NoticeBody) : NoticeBodyResult()
    /** `auth` = 需登录科大 VPN；`network` = 网络失败；`parse` = 页面没有核对到正文。 */
    data class Failure(
        val failure: String,
        val message: String,
        val sourceUrl: String = "",
        val pageType: String = "unknown",
    ) : NoticeBodyResult()
}

/**
 * 校园通知仓库：
 * - Room 端侧持久化（上限 300 条元数据 + 按需缓存的正文），离线状态与切换账号后均秒开；
 * - 支持全校通知 / 校园新闻（i 科大 portal-api）、教务处（直连→WebVPN 回退）及 30 所学院按需增量抓取；
 * - N-04：正文必须通过身份校验（标题 / 文章号 / 同域）才允许落缓存；
 * - N-05：教务处正文带列表页 Referer，直连失败切 WebVPN；HTTP 失败时可由 app 层 WebView 引擎兜底；
 * - N-07：认证失效按来源独立聚合，不被其它来源成功掩盖。
 */
class NoticeRepository(
    private val http: CampusHttpClient,
    private val store: NoticeStore,
    /** 认证失败时由 app 层尝试恢复校园会话；返回 true 后仅重试失败来源并合并。 */
    var sessionRecovery: (suspend () -> Boolean)? = null,
) {
    private val refreshes = RefreshQueue()
    private val _state = MutableStateFlow(NoticesUiState())

    // api.ts:928-970：通知路由偏好 10 分钟内有效；成功读取后记 direct/webvpn，
    // 下次先走偏好路由，初测无结果时才走另一条。
    private var preferredNoticeRoute: String? = null
    private var preferredNoticeRouteAt: Long = 0L

    private fun currentNoticeRoute(now: Long = System.currentTimeMillis()): String? {
        val kind = preferredNoticeRoute ?: return null
        if (now - preferredNoticeRouteAt > NOTICE_ROUTE_TTL_MS) {
            preferredNoticeRoute = null
            return null
        }
        return kind
    }

    private fun recordNoticeRoute(kind: String, now: Long = System.currentTimeMillis()) {
        preferredNoticeRoute = kind
        preferredNoticeRouteAt = now
    }
    val state: StateFlow<NoticesUiState> = _state.asStateFlow()

    /** 清除本地通知缓存（「缓存管理」用；保留订阅学院偏好）。 */
    suspend fun clearAllCache() = refreshes.run("clear") {
        withContext(Dispatchers.IO) {
            store.clearAll()
            _state.value = NoticesUiState(imageFetcher = _state.value.imageFetcher)
        }
    }

    suspend fun loadCached() = withContext(Dispatchers.IO) {
        val list = store.listAll().map { it.toDomain() }
        _state.update { it.copy(items = list) }
    }

    suspend fun refreshAll(collegeIds: Collection<String>) {
        val ids = NoticeRegistry.subscribedSources(collegeIds).map { it.id }
        refreshes.run(ids.sorted().joinToString(",")) {
            try {
                fetchAll(ids)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                _state.update {
                    it.copy(
                        stale = it.items.isNotEmpty(),
                        error = "暂时无法刷新校园通知，请检查网络连接",
                    )
                }
            } finally {
                _state.update { it.copy(busy = false) }
            }
        }
    }

    private suspend fun fetchAll(
        collegeIds: Collection<String>,
        onlySources: Set<String>? = null,
        retryAfterRecovery: Boolean = true,
        recoveredOnce: Boolean = false,
    ): Unit = withContext(Dispatchers.IO) {
        _state.update {
            it.copy(
                busy = true,
                error = null,
                authRequired = false,
                portalAuthRequired = false,
                authFailedSources = emptyList(),
            )
        }
        val existingKeys = store.listKeys()
        val collected = mutableListOf<NoticeItem>()
        val failed = mutableListOf<String>()
        // 原仓 notices.fetchListFast 的 failedSources：注意是 source id 列表（school/news/portal/jwc/院校 id），
        // 不是展示用中文栏目名；认证恢复成功后按它只重试失败来源（api.ts:2231-2238）。
        val failedIds = mutableListOf<String>()
        val authFailed = mutableListOf<String>()
        var portalAuth = false
        var succeeded = 0

        coroutineScope {
            val wantPortal = onlySources == null || onlySources.any { it == "school" || it == "news" || it == "portal" }
            val wantJwc = onlySources == null || "jwc" in onlySources
            val portalJob = async { if (wantPortal) fetchPortal(existingKeys) else SourceFetchResult(ok = false) }
            val jwcJob = async { if (wantJwc) fetchJwc(existingKeys) else SourceFetchResult(ok = false) }
            val collegeJobs = NoticeRegistry.subscribedSources(collegeIds)
                .filter { onlySources == null || it.id in onlySources }
                .map { col ->
                    async { col.id to fetchCollege(col, existingKeys) }
                }

            val portalRes = portalJob.await()
            if (wantPortal) {
                if (portalRes.ok) {
                    succeeded++
                    collected.addAll(portalRes.items)
                }
                // 按 source id 归因：portal 两个栏目独立，认证/失败只标记真正失败的那一列。
                val failedPortal = portalRes.failedIds
                if (failedPortal.isNotEmpty()) {
                    failed.add("全校通知")
                    failedIds.addAll(failedPortal)
                }
                val authPortal = portalRes.authIds
                if (authPortal.isNotEmpty()) {
                    authFailed.addAll(authPortal)
                    portalAuth = true
                }
            }

            val jwcRes = jwcJob.await()
            if (wantJwc) {
                authFailed.addAll(jwcRes.authIds)
                if (jwcRes.ok) {
                    succeeded++
                    collected.addAll(jwcRes.items)
                } else {
                    failed.add("教务处")
                    failedIds.addAll(jwcRes.failedIds.ifEmpty { listOf("jwc") })
                }
            }

            for ((id, res) in collegeJobs.awaitAll()) {
                authFailed.addAll(res.authIds)
                if (res.ok) {
                    succeeded++
                    collected.addAll(res.items)
                } else {
                    failed.add(NoticeRegistry.getById(id)?.shortName ?: id)
                    failedIds.addAll(res.failedIds.ifEmpty { listOf(id) })
                }
            }
        }

        if (collected.isNotEmpty()) {
            val now = System.currentTimeMillis()
            val merged = NoticeParser.sortAndMatchMirrors(collected)
            store.upsertNotices(merged.map { it.toEntity(now) }, NoticeRegistry.NOTICE_MAX_ITEMS)
        }
        val latest = store.listAll().map { it.toDomain() }
        val anyAuth = authFailed.isNotEmpty()
        val errMsg = when {
            succeeded == 0 && anyAuth -> "校园网统一身份认证已过期，当前展示本地离线缓存"
            succeeded == 0 -> "暂时无法刷新校园通知，请检查网络连接"
            portalAuth -> "全校通知需登录校园网后更新，已保留本地缓存"
            anyAuth -> "部分来源需重新登录校园网（${authFailed.joinToString("、")}），已保留本地缓存"
            failed.isNotEmpty() -> "部分栏目未更新（${failed.joinToString("、")}），已保留本地缓存"
            else -> null
        }
        _state.update {
            it.copy(
                items = latest,
                busy = false,
                error = errMsg,
                authRequired = anyAuth,
                portalAuthRequired = portalAuth,
                authFailedSources = authFailed.distinct(),
                failedSources = failed,
                stale = latest.isNotEmpty() && (succeeded == 0 || failed.isNotEmpty() || anyAuth),
                lastSyncedAt = if (succeeded > 0) System.currentTimeMillis() else it.lastSyncedAt,
            )
        }
        // 原仓 api.ts:2239-2249：HTTP 全部源失败时，改用隐藏官方 WebView 渲染后的页面
        // （fetchList(engine)）兜底；成功源的结果写入缓存。
        val allSourcesFailed = succeeded == 0 && failedIds.isNotEmpty()
        if (allSourcesFailed && onlySources == null && !recoveredOnce) {
            val fallback = runCatching { fetchListViaWebView(collegeIds) }.getOrNull()
            if (fallback != null && fallback.items.isNotEmpty()) {
                val now = System.currentTimeMillis()
                val merged = NoticeParser.sortAndMatchMirrors(fallback.items)
                store.upsertNotices(merged.map { it.toEntity(now) }, NoticeRegistry.NOTICE_MAX_ITEMS)
                val latestFallback = store.listAll().map { it.toDomain() }
                _state.update {
                    it.copy(
                        items = latestFallback,
                        busy = false,
                        error = when {
                            fallback.authRequired -> "校园网统一身份认证已过期，当前展示本地离线缓存"
                            fallback.failedSources.isNotEmpty() -> "部分栏目未更新（" + fallback.failedSources.joinToString("、") + "），已保留本地缓存"
                            else -> null
                        },
                        authRequired = fallback.authRequired,
                        portalAuthRequired = fallback.portalAuthRequired,
                        authFailedSources = if (fallback.authRequired) fallback.failedSources else emptyList(),
                        failedSources = fallback.failedSources,
                        stale = fallback.failedSources.isNotEmpty() || fallback.authRequired,
                        lastSyncedAt = now,
                    )
                }
                return@withContext
            }
        }
        // 原仓 api.ts:2231-2238：认证失败时尝试无感恢复，成功后仅重试失败来源并合并去重。
        if (anyAuth && retryAfterRecovery && !recoveredOnce) {
            val recover = sessionRecovery
            if (recover != null && runCatching { recover() }.getOrDefault(false)) {
                // api.ts:2233 runFast(data.failedSources)：重试本轮全部失败来源（含并发网络失败项），
                // 不只 authFailed；portal 失败映射 school/news，院校用原始 id。
                val only = failedIds.toSet().ifEmpty { authFailed.toSet() }
                fetchAll(collegeIds, onlySources = only, retryAfterRecovery = false, recoveredOnce = true)
            }
        }
    }

    /** 保留旧签名（旧调用方/测试用）。 */
    suspend fun loadBody(item: NoticeItem): Result<NoticeBody> =
        when (val result = loadBodyDetailed(item)) {
            is NoticeBodyResult.Success -> Result.success(result.body)
            is NoticeBodyResult.Failure -> Result.failure(IllegalStateException(result.message))
        }

    /** N-04 / N-05 / N-11：带身份校验与失败原因分类的正文加载。 */
    suspend fun loadBodyDetailed(item: NoticeItem): NoticeBodyResult = withContext(Dispatchers.IO) {
        val cached = store.getBody(item.key)
        if (cached != null) {
            val domain = cached.toDomain()
            if (cachedBodyMatches(item, cached) && domain.articleOk()) return@withContext NoticeBodyResult.Success(domain)
        }
        val publicCollege = NoticeRegistry.getById(item.source) != null
        val directCandidate = NoticeParser.toDirectUrl(item.url)
        val vpnCandidate = NoticeParser.toWebVpnUrl(item.url)
        val directValid = directCandidate.takeIf { it.startsWith("https://") } ?: ""
        val vpnValid = vpnCandidate.takeIf { it.startsWith("https://") } ?: ""

        // 学院站优先直连；教务处/WebVPN 依赖的源优先 VPN；全校/新闻也先 VPN
        val preferDirect = publicCollege
        val primary = if (preferDirect) directValid.ifBlank { vpnValid } else vpnValid.ifBlank { directValid }
        val secondary = if (preferDirect) {
            if (vpnValid != primary) vpnValid else ""
        } else {
            if (directValid != primary) directValid else ""
        }
        val sourceUrl = primary.ifBlank { item.url }
        if (sourceUrl.isBlank()) {
            return@withContext NoticeBodyResult.Failure("parse", "通知链接不可用。")
        }
        val mirrorVpn = if (item.source == "jwc" && item.mirrorUrl.isNotBlank()) {
            NoticeParser.toWebVpnUrl(item.mirrorUrl).takeIf { it.isNotBlank() && it != primary && it != secondary }
        } else {
            null
        }

        val candidates = listOfNotNull(primary.takeIf { it.isNotBlank() }, secondary.takeIf { it.isNotBlank() }, mirrorVpn)
        var authHit: NoticeBodyResult.Failure? = null
        var parseHit: NoticeBodyResult.Failure? = null
        var networkHit: NoticeBodyResult.Failure? = null

        for (target in candidates) {
            val mirrored = target == mirrorVpn
            val viaVpn = NoticeParser.isWebVpnHost(target.toHttpUrlOrNull()?.host.orEmpty())
            val referer = when {
                mirrored -> ""
                item.source == "jwc" -> if (viaVpn) NoticeParser.JWC_LIST_VPN else NoticeParser.JWC_LIST_DIRECT
                publicCollege -> ""
                else -> NoticeParser.PORTAL_URL
            }
            val headers = if (referer.isNotBlank()) mapOf("Referer" to referer) else emptyMap()
            val timeout = if (viaVpn) 6_000L else 4_500L
            val resp = runCatching { http.get(target, headers = headers, timeoutMs = timeout) }.getOrNull()
            if (resp == null) {
                networkHit = networkHit ?: NoticeBodyResult.Failure("network", "网页加载失败，请检查网络后重试。", sourceUrl = target)
                continue
            }
            if (isAuthResponse(resp)) {
                authHit = NoticeBodyResult.Failure("auth", "请先登录科大 VPN 后查看这条通知。", sourceUrl = target, pageType = "login")
                continue
            }
            if (resp.status !in 200..299) {
                networkHit = networkHit ?: NoticeBodyResult.Failure("network", "网页加载失败，请检查网络后重试。", sourceUrl = target)
                continue
            }
            val landed = resp.finalUrl.ifBlank { target }
            // 学院站：落点必须仍是同域（或 WebVPN 代理域），否则视为被重定向到了登录/首页
            if (publicCollege) {
                val landedHost = landed.toHttpUrlOrNull()?.host.orEmpty()
                val reqHost = target.toHttpUrlOrNull()?.host.orEmpty()
                if (landedHost.isNotBlank() && reqHost.isNotBlank() &&
                    landedHost != reqHost && !NoticeParser.isWebVpnHost(landedHost) &&
                    NoticeParser.canonicalHost(landed) != NoticeParser.canonicalHost(target)
                ) {
                    parseHit = parseHit ?: NoticeBodyResult.Failure("parse", "未能识别正文。可打开原文查看。", sourceUrl = target, pageType = "content-unmatched")
                    continue
                }
            }
            val body = NoticeParser.parseNoticeBodyHtml(
                resp.body,
                landed,
                identity = NoticeArticleIdentity(
                    expectedTitle = item.title,
                    expectedId = item.id,
                    expectedUrl = if (mirrored) "" else item.url,
                    publicCollege = publicCollege,
                ),
            )
            if (body.pageType == "login") {
                authHit = NoticeBodyResult.Failure("auth", "请先登录科大 VPN 后查看这条通知。", sourceUrl = target, pageType = "login")
                continue
            }
            if (body.articleMatch && body.pageType == "article") {
                val finalBody = body.copy(
                    title = body.title.ifBlank { item.title },
                    date = body.date.ifBlank { item.date },
                    dept = body.dept.ifBlank { item.dept.ifBlank { item.sourceName } },
                    sourceUrl = target,
                    mirrored = mirrored,
                )
                // 只有身份核对通过才允许落缓存（N-04）
                store.saveBody(finalBody.toEntity(item))
                // api.ts:1168：非学院公共页正文成功也记录路由偏好（direct/webvpn 10 分钟）。
                if (!publicCollege) recordNoticeRoute(if (viaVpn) "webvpn" else "direct")
                return@withContext NoticeBodyResult.Success(finalBody)
            }
            parseHit = parseHit ?: NoticeBodyResult.Failure("parse", "未能识别正文。可打开原文查看。", sourceUrl = target, pageType = body.pageType)
        }

        val webview = webviewBodyLoader
        if (webview != null) {
            for (target in candidates) {
                if (target == mirrorVpn) continue
                val loaded = try {
                    webview(target, item.title)
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (_: Exception) {
                    null
                }
                if (loaded != null && loaded.articleOk() && NoticeParser.noticeTitleMatches(item.title, loaded.title)) {
                    val body = loaded.copy(
                        date = loaded.date.ifBlank { item.date },
                        dept = loaded.dept.ifBlank { item.dept.ifBlank { item.sourceName } },
                        sourceUrl = target,
                    )
                    store.saveBody(body.toEntity(item))
                    return@withContext NoticeBodyResult.Success(body)
                }
            }
        }

        val result: NoticeBodyResult = authHit ?: parseHit ?: networkHit
            ?: NoticeBodyResult.Failure("network", "网络连接失败，请重新加载。", sourceUrl = sourceUrl)
        if (result is NoticeBodyResult.Failure && result.failure == "auth") {
            _state.update { it.copy(authRequired = true) }
        }
        result
    }

    /** 由 app 层注入的 WebView 正文抓取器（N-05 回退）：参数为 URL 与期望标题。 */
    @Volatile
    var webviewBodyLoader: (suspend (String, String) -> NoticeBody?)? = null

    /** 由 app 层注入的官方 WebView 页面加载器（CampusHiddenBrowser.loadSchoolPageHtml）。 */
    @Volatile
    var webviewPageLoader: (suspend (url: String, timeoutMs: Long) -> CampusPageHtml?)? = null

    /**
     * N-01：正文图片远程拉取（对应 `api.ts:121-164` 的 `fetchNoticeImageDataUrl`）。
     *
     * 手写 WebVPN/直连两条候选，带列表页 Referer 与 Cookie；只接受 image 类型与 ≤4.2MB 的响应。
     * 失败返回 null（UI 显示「图片加载失败，可点击下方「打开原文」查看」，不伪造占位图）。
     */
    suspend fun fetchNoticeImage(url: String, referer: String?): ByteArray? = withContext(Dispatchers.IO) {
        val input = url.trim()
        if (input.isEmpty()) return@withContext null
        val parsed = input.toHttpUrlOrNull() ?: return@withContext null
        if (parsed.scheme != "https" || !parsed.host.endsWith(".haust.edu.cn")) return@withContext null
        val alt = if (NoticeParser.isWebVpnHost(parsed.host)) {
            NoticeParser.toDirectUrl(input)
        } else {
            NoticeParser.toWebVpnUrl(input)
        }
        val candidates = listOf(input, alt).filter { it.isNotBlank() }.distinct()
        for (target in candidates) {
            val headers = buildMap {
                put("Accept", "image/*,*/*;q=0.8")
                if (!referer.isNullOrBlank() && referer.startsWith("https://")) put("Referer", referer)
                val cookie = http.cookieJar.cookieHeaderFor(target)
                if (cookie.isNotBlank()) put("Cookie", cookie)
            }
            val pair = runCatching { http.getBytes(target, headers = headers, timeoutMs = 10_000L) }.getOrNull() ?: continue
            val (resp, bytes) = pair
            if (resp.status !in 200..299) continue
            val contentType = resp.headers.entries.firstOrNull { it.key.equals("Content-Type", ignoreCase = true) }
                ?.value?.substringBefore(';')?.trim()?.lowercase().orEmpty()
            if (!contentType.startsWith("image/")) continue
            if (bytes.isEmpty() || bytes.size > MAX_NOTICE_IMAGE_BYTES) continue
            return@withContext bytes
        }
        null
    }

    private fun NoticeBody.articleOk(): Boolean =
        articleMatch && pageType == "article" &&
            (paragraphs.isNotEmpty() || images.isNotEmpty() || attachments.isNotEmpty())

    companion object {
        /** `api.ts:119` 的 `MAX_NOTICE_IMAGE_BASE64_LEN = 5_600_000`（≈4.2MB 二进制）。 */
        const val MAX_NOTICE_IMAGE_BYTES = 4_200_000
        /** `api.ts:928` 的通知路由偏好有效期 10 分钟。 */
        const val NOTICE_ROUTE_TTL_MS = 10 * 60_000L
    }

    private fun isAuthResponse(resp: CampusHttpResponse): Boolean {
        if (resp.status == 401 || NoticeParser.isLoginLandingUrl(resp.finalUrl)) return true
        if (resp.status in 300..399) {
            val loc = resp.headers.entries.firstOrNull { it.key.equals("Location", ignoreCase = true) }?.value.orEmpty()
            if (loc.isNotBlank()) return NoticeParser.isLoginLandingUrl(loc)
            val host = resp.finalUrl.toHttpUrlOrNull()?.host.orEmpty()
            return NoticeParser.isWebVpnHost(host)
        }
        return false
    }

    private data class SourceFetchResult(
        val ok: Boolean,
        val items: List<NoticeItem> = emptyList(),
        val authRequired: Boolean = false,
        /** 失败/认证失败的原仓 source id（school/news/jwc/院校 id），用于 failedSources 重试。 */
        val failedIds: List<String> = emptyList(),
        val authIds: List<String> = emptyList(),
    )

    /**
     * 原仓 notices.ts:288-424 fetchList(engine) 的 WebView 回退：按 portal 两列、教务（直连/WebVPN）、
     * 订阅学院顺序在官方隐藏 WebView 中打开 URL 并解析渲染后的 JSON/HTML。返回成功项与仍失败的 source id。
     */
    private suspend fun fetchListViaWebView(collegeIds: Collection<String>): NoticeWebListResult? {
        val loader = webviewPageLoader ?: return null
        val existingKeys = store.listKeys()
        val maxPages = 3
        val items = mutableListOf<NoticeItem>()
        val failed = linkedSetOf<String>()
        var authRedirectCount = 0
        var portalAuth = false
        var succeeded = 0

        // 1) portal 两列
        val portalCache = existingKeys.any { it.startsWith("school:") || it.startsWith("news:") }
        val portalLimit = if (portalCache) 1 else maxPages
        val portalOkTags = linkedSetOf<String>()
        for ((colId, tag, name) in NoticeParser.PORTAL_COLUMNS) {
            var colOk = false
            for (pageNo in 1..portalLimit) {
                val url = NoticeParser.PORTAL_API_BASE + "?kw=&columnId=" + colId + "&pageNo=" + pageNo +
                    "&pageSize=20&loadContent=false&loadPicContents=true&sf_request_type=ajax"
                val page = runCatching { loader(url, 15_000L) }.getOrNull() ?: break
                if (NoticeParser.isLoginLandingUrl(page.url)) {
                    portalAuth = true
                    authRedirectCount++
                    break
                }
                val parsed = runCatching { NoticeParser.parsePortalJson(page.html, tag, name) }.getOrDefault(emptyList())
                if (parsed.isEmpty()) break
                colOk = true
                items.addAll(parsed)
            }
            if (colOk) {
                portalOkTags.add(tag)
                succeeded++
            }
        }
        for ((_, tag, _) in NoticeParser.PORTAL_COLUMNS) {
            if (tag !in portalOkTags) failed.add(tag)
        }

        // 2) 教务处（直连失败再 WebVPN）
        var jwcOk = false
        val jwcRoutes = listOf(NoticeParser.JWC_LIST_DIRECT, NoticeParser.JWC_LIST_VPN)
        for (start in jwcRoutes) {
            var nextUrl = start
            val visited = HashSet<String>()
            for (pageNo in 1..maxPages) {
                if (nextUrl in visited) break
                visited.add(nextUrl)
                val page = runCatching { loader(nextUrl, if (start == NoticeParser.JWC_LIST_DIRECT) 10_000L else 20_000L) }.getOrNull() ?: break
                if (NoticeParser.isLoginLandingUrl(page.url)) { authRedirectCount++; break }
                val list = runCatching { NoticeParser.parseJwcListHtml(page.html, page.url) }.getOrDefault(emptyList())
                if (list.isEmpty()) break
                jwcOk = true
                items.addAll(list)
                val nxt = NoticeParser.findNextPageUrl(page.html, page.url)
                if (nxt.isBlank() || nxt == nextUrl) break
                nextUrl = nxt
            }
            if (jwcOk) break
        }
        if (jwcOk) { succeeded++; failed.remove("jwc") } else failed.add("jwc")

        // 3) 订阅学院
        for (college in NoticeRegistry.subscribedSources(collegeIds)) {
            var collegeOk = false
            var nextUrl = college.listUrl
            val visited = HashSet<String>()
            for (pageNo in 1..maxPages) {
                if (nextUrl in visited) break
                visited.add(nextUrl)
                val page = runCatching { loader(nextUrl, 10_000L) }.getOrNull() ?: break
                if (NoticeParser.isLoginLandingUrl(page.url)) { authRedirectCount++; break }
                val landedHost = page.url.toHttpUrlOrNull()?.host.orEmpty()
                if (landedHost.isNotBlank() && landedHost != college.host && !NoticeParser.isWebVpnHost(landedHost)) break
                val list = runCatching { NoticeParser.parseCollegeListHtml(page.html, page.url, college) }.getOrDefault(emptyList())
                if (list.isEmpty()) break
                if (!collegeOk) { collegeOk = true; succeeded++; failed.remove(college.id) }
                items.addAll(list)
                val nxt = NoticeParser.findNextPageUrl(page.html, page.url)
                if (nxt.isBlank() || nxt == nextUrl) break
                nextUrl = nxt
            }
            if (!collegeOk) failed.add(college.id)
        }
        return NoticeWebListResult(
            items = NoticeParser.sortAndMatchMirrors(items),
            failedSources = failed.toList(),
            portalAuthRequired = portalAuth,
            authRequired = authRedirectCount > 0 || portalAuth,
        )
    }

    private suspend fun fetchPortal(existingKeys: Set<String>): SourceFetchResult {
        val hasCache = existingKeys.any { it.startsWith("school:") || it.startsWith("news:") }
        val maxPages = if (hasCache) 1 else 3
        // api.ts:1003-1042：两个 portal 栏目共享一次 cookie 读取、各自独立并发拉取；
        // 单个栏目认证/网络失败只标记该 source id（school / news），不掩盖另一栏目。
        val cookie = http.cookieJar.cookieHeaderFor(NoticeParser.PORTAL_ORIGIN + "/")
        val headers = buildMap {
            if (cookie.isNotBlank()) put("Cookie", cookie)
            put("Referer", NoticeParser.PORTAL_URL)
            put("Accept", "application/json")
        }
        data class ColumnOutcome(val tag: String, val ok: Boolean, val auth: Boolean, val items: List<NoticeItem>)

        val outcomes = coroutineScope {
            NoticeParser.PORTAL_COLUMNS.map { (colId, tag, name) ->
                async(Dispatchers.IO) {
                    val pages = mutableListOf<List<NoticeItem>>()
                    var auth = false
                    for (pageNo in 1..maxPages) {
                        val url = "${NoticeParser.PORTAL_API_BASE}?kw=&columnId=$colId&pageNo=$pageNo&pageSize=20&loadContent=false&loadPicContents=true&sf_request_type=ajax"
                        val resp = runCatching { http.get(url, headers = headers, timeoutMs = 8_000L) }.getOrNull() ?: break
                        // N-07：portal 响应需同时检查状态、跳转、JSON code/status/message 与 HTML 登录特征
                        if (isPortalAuthFailure(resp)) {
                            auth = true
                            break
                        }
                        if (resp.status !in 200..299) break
                        val parsed = NoticeParser.parsePortalJson(resp.body, tag, name)
                        if (parsed.isEmpty()) break
                        pages.add(parsed)
                    }
                    val items = if (pages.isNotEmpty()) {
                        NoticeParser.collectIncrementalPages(pages, existingKeys, maxPages).newItems
                    } else emptyList()
                    ColumnOutcome(tag, pages.isNotEmpty(), auth, items)
                }
            }.awaitAll()
        }
        val allItems = outcomes.flatMap { it.items }
        val failedIds = outcomes.filter { !it.ok }.map { it.tag }
        val authIds = outcomes.filter { it.auth }.map { it.tag }
        return SourceFetchResult(
            ok = outcomes.any { it.ok },
            items = allItems,
            authRequired = authIds.isNotEmpty(),
            failedIds = failedIds,
            authIds = authIds,
        )
    }

    /** N-07：portal 认证失效判定，委托 [NoticeParser.isPortalAuthFailure] 以便单测。 */
    private fun isPortalAuthFailure(resp: CampusHttpResponse): Boolean =
        NoticeParser.isPortalAuthFailure(resp.status, resp.finalUrl, resp.body)

    private fun fetchJwc(existingKeys: Set<String>): SourceFetchResult {
        val hasCache = existingKeys.any { it.startsWith("jwc:") }
        val maxPages = if (hasCache) 1 else 3
        var authRequired = false

        val routes = if (currentNoticeRoute() == "webvpn") {
            listOf(NoticeParser.JWC_LIST_VPN to "webvpn", NoticeParser.JWC_LIST_DIRECT to "direct")
        } else {
            listOf(NoticeParser.JWC_LIST_DIRECT to "direct", NoticeParser.JWC_LIST_VPN to "webvpn")
        }
        for ((entry, routeKind) in routes) {
            val pages = mutableListOf<List<NoticeItem>>()
            var nextUrl = entry
            for (pageNo in 1..maxPages) {
                val resp = runCatching { http.get(nextUrl, timeoutMs = 10_000L) }.getOrNull() ?: break
                if (NoticeParser.isLoginLandingUrl(resp.finalUrl) || resp.status == 401) {
                    authRequired = true
                    break
                }
                if (resp.status !in 200..299) break
                val list = NoticeParser.parseJwcListHtml(resp.body, resp.finalUrl)
                if (list.isEmpty()) {
                    // N-07：HTML 登录特征也要识别（列表页被替换成登录表单时不再静默返回空）
                    if (RegexWriter.LOGIN_HTML_RE.containsMatchIn(resp.body)) authRequired = true
                    break
                }
                pages.add(list)
                if (pageNo >= maxPages) break
                val nxt = NoticeParser.findNextPageUrl(resp.body, resp.finalUrl)
                if (nxt.isBlank() || nxt == nextUrl) break
                nextUrl = nxt
            }
            if (pages.isNotEmpty()) {
                // api.ts:1071-1073：命中路由后记录偏好（10 分钟）；下次先走该路由。
                recordNoticeRoute(routeKind)
                val plan = NoticeParser.collectIncrementalPages(pages, existingKeys, maxPages)
                return SourceFetchResult(ok = true, items = plan.newItems, authRequired = false)
            }
        }
        return SourceFetchResult(
            ok = false,
            authRequired = authRequired,
            failedIds = listOf("jwc"),
            authIds = if (authRequired) listOf("jwc") else emptyList(),
        )
    }

    private fun fetchCollege(college: CollegeSource, existingKeys: Set<String>): SourceFetchResult {
        val hasCache = existingKeys.any { it.startsWith("${college.id}:") }
        val maxPages = if (hasCache) 1 else 3
        val pages = mutableListOf<List<NoticeItem>>()
        var nextUrl = college.listUrl
        var authRequired = false
        for (pageNo in 1..maxPages) {
            val resp = runCatching { http.get(nextUrl, timeoutMs = 10_000L) }.getOrNull() ?: break
            if (NoticeParser.isLoginLandingUrl(resp.finalUrl) || resp.status == 401) {
                authRequired = true
                break
            }
            if (resp.status !in 200..299) break
            val list = NoticeParser.parseCollegeListHtml(resp.body, resp.finalUrl, college)
            if (list.isEmpty()) {
                if (RegexWriter.LOGIN_HTML_RE.containsMatchIn(resp.body)) authRequired = true
                break
            }
            pages.add(list)
            if (pageNo >= maxPages) break
            val nxt = NoticeParser.findNextPageUrl(resp.body, resp.finalUrl)
            if (nxt.isBlank() || nxt == nextUrl) break
            nextUrl = nxt
        }
        if (pages.isEmpty()) {
            return SourceFetchResult(
                ok = false,
                authRequired = authRequired,
                failedIds = listOf(college.id),
                authIds = if (authRequired) listOf(college.id) else emptyList(),
            )
        }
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

    private fun NoticeBody.toEntity(item: NoticeItem) = CachedNoticeBody(
        key = item.key,
        expectedTitle = item.title,
        bodyVersion = NOTICE_BODY_VERSION,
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

/** Stored bodies pre-dating the title/version check are fetched and validated again. */
internal const val NOTICE_BODY_VERSION = 2

internal fun cachedBodyMatches(item: NoticeItem, cached: CachedNoticeBody): Boolean =
    cached.key == item.key && cached.bodyVersion == NOTICE_BODY_VERSION &&
        NoticeParser.noticeTitleMatches(item.title, cached.expectedTitle) &&
        NoticeParser.noticeTitleMatches(item.title, cached.title) &&
        NoticeParser.noticeTitleMatches(cached.expectedTitle, cached.title)

/** 共享正则（避免每个方法重复编译）。 */
private object RegexWriter {
    val LOGIN_HTML_RE = Regex("统一身份认证|请先登录|登录已过期|wengine_vpn_ticket")
}

/** 供 UI 层判断是否走应用内 WebView（N-06，`App.tsx:2252-2254`）。 */
fun shouldOpenNoticeInApp(item: NoticeItem, sourceUrl: String): Boolean {
    val target = sourceUrl.ifBlank { item.url }
    return item.source == "jwc" ||
        Regex("(?:-haust-edu-cn-s|webvpn|jwc)\\.haust\\.edu\\.cn", RegexOption.IGNORE_CASE).containsMatchIn(target)
}

/** 供 UI 层判断附件是否走应用内（`App.tsx:2299`）。 */
fun shouldOpenAttachmentInApp(item: NoticeItem, attachmentUrl: String): Boolean {
    val inAppSource = item.source == "jwc" ||
        Regex("(?:-haust-edu-cn-s|webvpn|jwc)\\.haust\\.edu\\.cn", RegexOption.IGNORE_CASE).containsMatchIn(attachmentUrl)
    return inAppSource || attachmentUrl.toHttpUrlOrNull()?.host.orEmpty().endsWith(".haust.edu.cn", ignoreCase = true)
}
