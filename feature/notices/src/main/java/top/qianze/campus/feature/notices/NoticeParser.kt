package top.qianze.campus.feature.notices

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import org.jsoup.Jsoup
import org.jsoup.nodes.Element
import java.text.Normalizer
import java.time.LocalDate

data class NoticeItem(
    val source: String,
    val sourceName: String,
    val id: String,
    val title: String,
    val date: String,
    val dept: String,
    val url: String,
    val mirrorUrl: String = "",
) {
    val key: String get() = "$source:$id"
}

data class NoticeAttachment(
    val name: String,
    val url: String,
)

data class NoticeBody(
    val title: String,
    val date: String,
    val dept: String,
    val paragraphs: List<String>,
    val images: List<String>,
    val attachments: List<NoticeAttachment>,
    val url: String,
    val loginRequired: Boolean = false,
)

data class IncrementalPlanResult(
    val newItems: List<NoticeItem>,
    val hitExisting: Boolean,
    val pagesProcessed: Int,
)

/**
 * 河科大校园通知纯 Kotlin + Jsoup 解析器：
 * - 双网 URL 规范化与主键归一化（剥离校内直连 / WebVPN 域名差异）；
 * - 首次 3 页建库 / 日常 1 页增量去重截断（防置顶旧公告误截断）；
 * - i 科大 portal-api JSON、教务处 HTML、30 学院 VSB HTML 及按需正文抓取解析。
 */
object NoticeParser {
    const val PORTAL_API_BASE = "https://i-haust-edu-cn-s.haust.edu.cn/portal-api/v3/cms/content/getColumncontents"
    const val JWC_LIST_DIRECT = "https://jwc.haust.edu.cn/tzgg.htm"
    const val JWC_LIST_VPN = "https://jwc-haust-edu-cn-s.haust.edu.cn/tzgg.htm"

    val PORTAL_COLUMNS = listOf(
        Triple("remote-1120073", "school", "全校通知"),
        Triple("remote-1120074", "news", "校园新闻"),
    )

    private val WEBVPN_HOST_RE = Regex("^([a-z0-9-]+)-haust-edu-cn-s\\.haust\\.edu\\.cn$", RegexOption.IGNORE_CASE)
    private val INFO_PATH_RE = Regex("/info/(\\d+)/(\\d+)\\.htm", RegexOption.IGNORE_CASE)
    private val FULL_DATE_RE = Regex("""\b(\d{4})[-/.](\d{1,2})[-/.](\d{1,2})\b|(\d{4})\s*年\s*(\d{1,2})\s*月\s*(\d{1,2})\s*日""")
    private val SHORT_DATE_RE = Regex("""(?:^|[^\d./-])(\d{1,2})-(\d{1,2})(?![\d./-])""")
    private val NAV_CHROME_RE = Regex("(?:^|[\\s_-])(?:header|nav|navbar|subnav|menu|menubar|dropdown|footer|topbar|banner|breadcrumb)(?:[\\s_-]|\\d|$)")
    private val DECORATIVE_IMG_RE = Regex("(?:logo|banner|icon|qrcode|ewm|wechat|weixin|wx|arrow|dot|spacer|blank|bg|top|bottom|foot)", RegexOption.IGNORE_CASE)
    private val ATTACH_EXT_RE = Regex("\\.(?:pdf|doc|docx|xls|xlsx|ppt|pptx|zip|rar|7z|wps|csv|txt)(?:[?#]|$)", RegexOption.IGNORE_CASE)

    private fun norm(s: String?): String = s.orEmpty().replace(Regex("\\s+"), " ").trim()

    fun compactNoticeTitle(title: String): String =
        Normalizer.normalize(title, Normalizer.Form.NFKC)
            .lowercase()
            .replace(Regex("[\\p{P}\\s\\u200b-\\u200d]"), "")

    fun isWebVpnHost(host: String): Boolean = WEBVPN_HOST_RE.matches(host.trim())

    fun toWebVpnUrl(rawUrl: String): String {
        val input = rawUrl.trim()
        if (input.isEmpty()) return ""
        val u = input.toHttpUrlOrNull() ?: return input
        val host = u.host.lowercase()
        if (isWebVpnHost(host)) return u.newBuilder().scheme("https").build().toString()
        if (!host.endsWith(".haust.edu.cn") || host == "cas.haust.edu.cn" || host == "vpn.haust.edu.cn") {
            return u.toString()
        }
        val prefix = host.replace('.', '-')
        return u.newBuilder().scheme("https").host("$prefix-s.haust.edu.cn").build().toString()
    }

    fun toDirectUrl(rawUrl: String): String {
        val input = rawUrl.trim()
        if (input.isEmpty()) return ""
        val u = input.toHttpUrlOrNull() ?: return input
        val m = WEBVPN_HOST_RE.matchEntire(u.host.lowercase()) ?: return u.toString()
        val directHost = "${m.groupValues[1].replace('-', '.')}.haust.edu.cn"
        return u.newBuilder().scheme("https").host(directHost).build().toString()
    }

    fun stripWebVpnPrefix(rawUrl: String): String {
        val direct = toDirectUrl(rawUrl)
        val u = direct.toHttpUrlOrNull() ?: return direct
        return u.newBuilder().scheme("https").fragment(null).build().toString()
    }

    fun buildCandidateUrls(rawUrl: String, preferVpn: Boolean = false): List<String> {
        val vpn = toWebVpnUrl(rawUrl)
        val direct = toDirectUrl(rawUrl)
        val ordered = if (preferVpn) listOf(vpn, direct, rawUrl) else listOf(direct, vpn, rawUrl)
        return ordered.filter { it.isNotBlank() }.distinct()
    }

    fun isLoginLandingUrl(rawUrl: String): Boolean {
        val u = rawUrl.toHttpUrlOrNull() ?: return false
        val host = u.host.lowercase()
        val path = u.encodedPath.lowercase()
        return Regex("^(?:cas|sso|passport\\d*)(?:[.-]|$)").containsMatchIn(host) ||
            (host == "vpn.haust.edu.cn" && Regex("^/(?:portal(?:[/.-]|$)|$)").containsMatchIn(path)) ||
            Regex("/(?:login(?:ext)?|cas|auth\\.htm)(?:[/._-]|$)").containsMatchIn(path)
    }

    private fun stableHash(str: String): String {
        var h = 2166136261u
        for (ch in str) {
            h = h xor ch.code.toUInt()
            h *= 16777619u
        }
        return h.toString(36)
    }

    /**
     * 双网 ID 归一化：剥离直连 / WebVPN 域名差异，生成稳定主键（如 `jwc:1024_5678`、`school:88421`）。
     */
    fun normalizeNoticeKey(source: String, id: String, url: String, title: String): String {
        val src = source.ifBlank { "school" }.lowercase()
        val canonical = stripWebVpnPrefix(url)
        if (canonical.isNotBlank()) {
            val infoMatch = INFO_PATH_RE.find(canonical)
            if (infoMatch != null) {
                return "$src:${infoMatch.groupValues[1]}_${infoMatch.groupValues[2]}"
            }
            val parsed = canonical.toHttpUrlOrNull()
            if (parsed != null) {
                val treeId = parsed.queryParameter("wbtreeid").orEmpty()
                val newsId = parsed.queryParameter("wbnewsid").orEmpty()
                if (treeId.isNotBlank() && newsId.isNotBlank()) return "$src:${treeId}_$newsId"
                if (newsId.isNotBlank()) return "$src:$newsId"
            }
        }
        val rawId = id.trim()
        if (rawId.isNotBlank()) {
            val clean = rawId.replace(Regex("^https?://[^/]+", RegexOption.IGNORE_CASE), "")
                .replace(Regex("[^\\w-]"), "")
            if (clean.isNotBlank()) return "$src:$clean"
        }
        if (canonical.isNotBlank()) {
            val parsed = canonical.toHttpUrlOrNull()
            val sig = if (parsed != null) "${parsed.host}${parsed.encodedPath}${parsed.encodedQuery.orEmpty()}" else canonical
            return "$src:u_${stableHash(sig)}"
        }
        return "$src:t_${stableHash(title)}"
    }

    fun normalizeItem(item: NoticeItem): NoticeItem {
        val fullKey = normalizeNoticeKey(item.source, item.id, item.url, item.title)
        val prefix = "${item.source.ifBlank { "school" }.lowercase()}:"
        val normId = fullKey.removePrefix(prefix)
        return item.copy(id = normId)
    }

    /**
     * 增量截断合并器：
     * - 首次建库（`existingKeys` 为空）：最多处理 `maxInitialPages`（默认 3）页；
     * - 日常刷新（`existingKeys` 非空）：仅处理第 1 页；遍历完整页去重（防置顶旧公告误截断），命中任一已缓存键后停止翻页。
     */
    fun collectIncrementalPages(
        pages: List<List<NoticeItem>>,
        existingKeys: Set<String>,
        maxInitialPages: Int = 3,
    ): IncrementalPlanResult {
        val limit = if (existingKeys.isEmpty()) maxInitialPages.coerceAtLeast(1) else 1
        val seen = existingKeys.toMutableSet()
        val newItems = mutableListOf<NoticeItem>()
        var hitExisting = false
        var pagesProcessed = 0

        for (i in 0 until minOf(pages.size, limit)) {
            pagesProcessed += 1
            var pageHit = false
            for (raw in pages[i]) {
                val item = normalizeItem(raw)
                if (item.key in existingKeys) {
                    pageHit = true
                    continue
                }
                if (seen.add(item.key)) {
                    newItems.add(item)
                }
            }
            if (pageHit) {
                hitExisting = true
                break
            }
        }
        return IncrementalPlanResult(newItems, hitExisting, pagesProcessed)
    }

    fun sortAndMatchMirrors(items: List<NoticeItem>): List<NoticeItem> {
        val sorted = items.sortedByDescending { it.date }
        val mirrors = sorted
            .filter { (it.source == "school" || it.source == "news") && it.url.isNotBlank() }
            .associate { it.title.replace(Regex("\\s+"), "") to it.url }
        return sorted.map { item ->
            if (item.source == "jwc") {
                val mirror = mirrors[item.title.replace(Regex("\\s+"), "")]
                if (!mirror.isNullOrBlank()) item.copy(mirrorUrl = mirror) else item
            } else {
                item
            }
        }
    }

    fun parsePortalJson(rawJson: String, sourceTag: String, sourceName: String): List<NoticeItem> {
        val root = runCatching { Json.parseToJsonElement(rawJson).jsonObject }.getOrNull() ?: return emptyList()
        val data = root["data"] as? JsonObject ?: return emptyList()
        val arr = data["allContents"] as? JsonArray ?: return emptyList()
        return arr.mapNotNull { el ->
            val obj = el as? JsonObject ?: return@mapNotNull null
            val title = norm(obj["title"]?.jsonPrimitive?.contentOrNull)
            if (title.isBlank()) return@mapNotNull null
            val id = obj["id"]?.jsonPrimitive?.contentOrNull.orEmpty()
            val date = (obj["releaseStartTime"]?.jsonPrimitive?.contentOrNull
                ?: obj["createTime"]?.jsonPrimitive?.contentOrNull
                ?: "").take(10)
            val dept = norm(obj["releaseDeptName"]?.jsonPrimitive?.contentOrNull).ifBlank { sourceName }
            val url = obj["url"]?.jsonPrimitive?.contentOrNull.orEmpty()
            normalizeItem(NoticeItem(sourceTag, sourceName, id, title, date, dept, url))
        }
    }

    fun parseJwcListHtml(html: String, baseUrl: String): List<NoticeItem> {
        val doc = Jsoup.parse(html, baseUrl)
        val out = mutableListOf<NoticeItem>()
        for (li in doc.select("li")) {
            val a = li.selectFirst("a[href*=wbnewsid], a[href*=/info/]") ?: continue
            val href = a.absUrl("href").ifBlank { a.attr("href") }
            val title = norm(a.attr("title").ifBlank { a.text() })
            if (title.length < 4) continue
            val idMatch = Regex("wbnewsid=(\\d+)|/info/\\d+/(\\d+)\\.htm").find(href)
            val id = idMatch?.groupValues?.drop(1)?.firstOrNull { it.isNotBlank() }.orEmpty()
            if (id.isBlank()) continue
            val date = extractDateFromText(li.text())
            out.add(normalizeItem(NoticeItem("jwc", "教务处", id, title, date, "教务处", href)))
        }
        return out.distinctBy { it.key }
    }

    fun parseCollegeListHtml(html: String, baseUrl: String, college: CollegeSource): List<NoticeItem> {
        val doc = Jsoup.parse(html, baseUrl)
        val out = mutableListOf<NoticeItem>()
        val seen = mutableSetOf<String>()
        for (a in doc.select("a[href]")) {
            if (isNavChrome(a)) continue
            val title = norm(a.attr("title").ifBlank { a.text() })
            if (title.length < 4) continue
            val absHref = a.absUrl("href").trim()
            val u = absHref.toHttpUrlOrNull() ?: continue
            val id = INFO_PATH_RE.find(u.encodedPath)?.groupValues?.get(2)
                ?: u.queryParameter("wbnewsid")
                ?: continue
            if (!Regex("^\\d+$").matches(id) || !seen.add(id)) continue
            val httpsUrl = if (u.scheme == "http" && u.host.endsWith(".haust.edu.cn", ignoreCase = true)) {
                u.newBuilder().scheme("https").build().toString()
            } else {
                u.toString()
            }
            val date = readNearbyDate(a)
            out.add(normalizeItem(NoticeItem(college.id, college.shortName, id, title, date, college.fullName, httpsUrl)))
        }
        return out
    }

    fun findNextPageUrl(html: String, baseUrl: String): String {
        val doc = Jsoup.parse(html, baseUrl)
        val next = doc.select("a[href]").firstOrNull { a ->
            Regex("^\\s*(下页|下一页|下\\s*页)\\s*$").matches(a.text().trim())
        } ?: return ""
        val href = next.attr("href").trim()
        if (href.isEmpty() || href.startsWith("javascript:", true) || href.startsWith("#")) return ""
        return next.absUrl("href")
    }

    fun parseNoticeBodyHtml(html: String, url: String, expectedTitle: String = ""): NoticeBody {
        if (isLoginLandingUrl(url)) {
            return NoticeBody(expectedTitle, "", "", emptyList(), emptyList(), emptyList(), url, loginRequired = true)
        }
        val doc = Jsoup.parse(html, url)
        val bodyText = norm(doc.body()?.text())
        if (doc.selectFirst("input[type=password]") != null &&
            Regex("统一身份认证|请先登录|登录已过期").containsMatchIn(bodyText)
        ) {
            return NoticeBody(expectedTitle, "", "", emptyList(), emptyList(), emptyList(), url, loginRequired = true)
        }

        // 常见 VSB / 门户正文容器优先定位
        val container: Element = doc.selectFirst(
            ".v_news_content, #vsb_content, #vsb_content_2, .article-content, .news_conent, .content_main, article, main",
        ) ?: doc.body()

        val title = listOf(
            doc.selectFirst("h1, h2, .article-title, .news_title, .tit, .title")?.text(),
            expectedTitle,
            doc.title(),
        ).map(::norm).firstOrNull { it.length >= 4 }.orEmpty()

        val date = extractDateFromText(doc.selectFirst(".info, .meta, .date, .time, .sub-title")?.text().orEmpty())
            .ifBlank { extractDateFromText(bodyText.take(400)) }

        val paragraphs = mutableListOf<String>()
        val pNodes = container.select("p, div.v_news_content > div, li")
        if (pNodes.isNotEmpty()) {
            for (el in pNodes) {
                if (el.select("p").size > 1) continue
                val t = norm(el.text())
                if (t.length >= 2 && (paragraphs.isEmpty() || paragraphs.last() != t)) {
                    paragraphs.add(t)
                }
            }
        }
        if (paragraphs.isEmpty()) {
            val raw = norm(container.text())
            if (raw.isNotBlank()) paragraphs.add(raw)
        }

        val images = container.select("img[src]")
            .map { it.absUrl("src") }
            .filter { it.startsWith("http", true) && !DECORATIVE_IMG_RE.containsMatchIn(it) }
            .distinct()

        val attachments = doc.select("a[href]")
            .mapNotNull { a ->
                val href = a.absUrl("href")
                if (!href.startsWith("http", true)) return@mapNotNull null
                val isAttach = ATTACH_EXT_RE.containsMatchIn(href) ||
                    href.contains("download", ignoreCase = true) ||
                    a.attr("download").isNotBlank()
                if (!isAttach) return@mapNotNull null
                val name = norm(a.attr("title").ifBlank { a.text() }).ifBlank { "附件下载" }
                NoticeAttachment(name, href)
            }
            .distinctBy { it.url }

        return NoticeBody(
            title = title,
            date = date,
            dept = "",
            paragraphs = paragraphs,
            images = images,
            attachments = attachments,
            url = url,
            loginRequired = false,
        )
    }

    private fun isNavChrome(el: Element): Boolean {
        var node: Element? = el
        while (node != null && node.tagName().lowercase() !in setOf("body", "html")) {
            val tag = node.tagName().lowercase()
            if (tag in setOf("header", "nav", "footer", "aside")) return true
            val sig = "${node.id()} ${node.className()}".lowercase()
            if (NAV_CHROME_RE.containsMatchIn(sig)) return true
            node = node.parent()
        }
        return false
    }

    private fun readNearbyDate(a: Element): String {
        val row = a.parents().firstOrNull { it.tagName().lowercase() in setOf("li", "tr") }
        var node: Element? = a.parent()
        var depth = 0
        var shortFallback = ""
        while (node != null && depth < 4) {
            if (node.tagName().lowercase() in setOf("body", "main", "html")) break
            val txt = node.text()
            val full = extractDateFromText(txt)
            if (full.isNotBlank()) return full
            if (shortFallback.isEmpty()) {
                val sm = SHORT_DATE_RE.find(txt)
                if (sm != null) {
                    val m = sm.groupValues[1].padStart(2, '0')
                    val d = sm.groupValues[2].padStart(2, '0')
                    shortFallback = "${LocalDate.now().year}-$m-$d"
                }
            }
            if (node == row) break
            node = node.parent()
            depth++
        }
        return shortFallback
    }

    private fun extractDateFromText(text: String): String {
        val m = FULL_DATE_RE.find(text) ?: return ""
        val y = m.groupValues[1].ifBlank { m.groupValues[4] }
        val mo = m.groupValues[2].ifBlank { m.groupValues[5] }.padStart(2, '0')
        val d = m.groupValues[3].ifBlank { m.groupValues[6] }.padStart(2, '0')
        return "$y-$mo-$d"
    }
}
