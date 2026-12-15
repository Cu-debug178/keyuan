package cn.edu.haust.campusassistant.feature.notices

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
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

/**
 * 正文页身份（对应参考端 `NoticeArticleIdentity`，`notices.ts:741`）。
 *
 * 抓正文时**必须**带上这三项做核对，否则「打开 A 通知却落到站内首页/别的文章」
 * 会被当成正文缓存下来 —— 用户看到的是无关内容，且下次点开直接命中脏缓存。
 *
 * @property expectedTitle 列表页拿到的标题（归一化后比对）
 * @property expectedId 列表页主键里的文章号（如 `1024_5678` → `5678`）
 * @property expectedUrl 列表页拿到的原始链接（用于判定落点是否同域/同文章）
 * @property publicCollege 是否学院站（学院页要求落地域与请求域一致）
 */
data class NoticeArticleIdentity(
    val expectedTitle: String = "",
    val expectedId: String = "",
    val expectedUrl: String = "",
    val publicCollege: Boolean = false,
)

/**
 * 解析出的正文。
 *
 * @property pageType `article` / `login` / `content-unmatched` / `page`
 *   （`notices.ts:888-899`）：只有 `article` + [articleMatch] 才可交付并落缓存。
 * @property articleMatch 标题或文章号核对通过（`notices.ts:830-850`）。
 * @property sourceUrl 最终可打开的原文地址（可能因 WebVPN 重写而变化）。
 * @property failure `auth` / `network` / `parse`，供 UI 选择按钮文案。
 * @property mirrored 正文来自「全校通知」里同标题的转载（教务处防盗链兜底）。
 */
data class NoticeBody(
    val title: String,
    val date: String,
    val dept: String,
    val paragraphs: List<String>,
    val images: List<String>,
    val attachments: List<NoticeAttachment>,
    val url: String,
    val loginRequired: Boolean = false,
    val pageType: String = "article",
    val articleMatch: Boolean = true,
    val sourceUrl: String = "",
    val failure: String? = null,
    val mirrored: Boolean = false,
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
    const val PORTAL_URL = "https://i-haust-edu-cn-s.haust.edu.cn/main.html#/NewsCenter"
    const val PORTAL_ORIGIN = "https://i-haust-edu-cn-s.haust.edu.cn"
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
    private val DECORATIVE_LABEL_RE = Regex("logo|banner|carousel|swiper|轮播|校徽|二维码|qrcode", RegexOption.IGNORE_CASE)
    private val DECORATIVE_SIZE_RE = Regex("(?:^|[\\s_-])(?:icon|ewm|spacer)(?:[\\s_-]|$)", RegexOption.IGNORE_CASE)
    private val META_OR_GENERIC_RE = Regex(
        "^(?:发布时间|发布日期|时间[：:]|日期[：:]|来源[：:]|作者[：:]|点击[：:]|浏览[：:]|编辑[：:]|当前位置|" +
            "您当前的位置|首页\\s*(?:>|»|/|-)|系统提示|首页$|网站首页$|校园新闻$|全校通知$|通知公告$|" +
            "新闻中心$|正文$|文章详情$|河南科技大学(?:[^0-9]{0,24}(?:学院|新闻网|教务处|官网))?$)",
    )
    private val LOGIN_TEXT_RE = Regex("统一身份认证|统一认证|VPN\\s*登录|用户登录|请先登录|登录后查看|登录已过期|wengine_vpn_ticket")
    private val LOGIN_REQUIRED_TEXT_RE = Regex("统一身份认证|统一认证|VPN\\s*登录|用户登录|请先登录|登录后查看|您无权访问此页面|无权访问")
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

    /** 对应参考端 `isLoginHtml`（`notices.ts:716-720`）：
     * - 落地 URL 本身是登录页 / 路径带 login|cas；
     * - 页面含 password 输入框；
     * - 非文章页时，正文出现登录关键词（文章页不靠关键词判，避免正文里引用「统一身份认证」被误杀）。
     */
    fun isLoginHtml(url: String, doc: org.jsoup.nodes.Document, bodyText: String, article: Boolean = false): Boolean {
        if (isLoginLandingUrl(url)) return true
        val path = url.toHttpUrlOrNull()?.encodedPath.orEmpty()
        if (Regex("/(?:login|cas)(?:[/?.#]|$)", RegexOption.IGNORE_CASE).containsMatchIn(path)) return true
        if (doc.selectFirst("input[type=password]") != null) return true
        return !article && LOGIN_TEXT_RE.containsMatchIn(bodyText)
    }

    /**
     * N-07：portal（全校通知 / 校园新闻）响应是否表示认证失效。
     *
     * 对应参考端 `notices.ts:1016-1024`：
     * - HTTP 401/403 或落点登录页；
     * - HTML 登录特征（`统一身份认证|请先登录|登录已过期|wengine_vpn_ticket`）；
     * - JSON `code` / `status` 为 302 或 401，或 `message`/`msg` 含登录提示。
     */
    fun isPortalAuthFailure(status: Int, finalUrl: String, body: String): Boolean {
        if (isLoginLandingUrl(finalUrl) || status == 401 || status == 403) return true
        if (body.trimStart().startsWith("<") && LOGIN_TEXT_RE.containsMatchIn(body)) return true
        val root = runCatching { Json.parseToJsonElement(body).jsonObject }.getOrNull() ?: return false
        val code = root["code"]?.jsonPrimitive?.contentOrNull?.toDoubleOrNull()
            ?: root["code"]?.jsonPrimitive?.intOrNull?.toDouble()
        val st = root["status"]?.jsonPrimitive?.contentOrNull?.toDoubleOrNull()
            ?: root["status"]?.jsonPrimitive?.intOrNull?.toDouble()
        if (code == 302.0 || code == 401.0 || st == 302.0 || st == 401.0) return true
        val message = (root["message"]?.jsonPrimitive?.contentOrNull ?: root["msg"]?.jsonPrimitive?.contentOrNull).orEmpty()
        return Regex("请先登录|未登录|登录已过期").containsMatchIn(message)
    }

    /** 对应参考端 `noticeDate`（`notices.ts:643-648`）：从任意文本抽 `YYYY-MM-DD`，可选短日期。 */
    fun noticeDate(text: String, allowShort: Boolean = false): String {
        val full = Regex("""\b(20\d{2})(?:[-/.]|\s*年\s*)(\d{1,2})(?:[-/.]|\s*月\s*)(\d{1,2})(?!\d)""").find(text)
        if (full != null) {
            val y = full.groupValues[1]
            val m = full.groupValues[2].padStart(2, '0')
            val d = full.groupValues[3].padStart(2, '0')
            return "$y-$m-$d"
        }
        if (!allowShort) return ""
        val short = SHORT_DATE_RE.find(text) ?: return ""
        val m = short.groupValues[1].padStart(2, '0')
        val d = short.groupValues[2].padStart(2, '0')
        return "${LocalDate.now().year}-$m-$d"
    }

    /** 对应参考端 `isDecorativeNoticeImage`（`notices.ts:722-739`）：按标签/尺寸/路径判装饰图。 */
    fun isDecorativeNoticeImage(url: String, alt: String = "", className: String = "", id: String = "", title: String = "", width: String = "", height: String = ""): Boolean {
        val label = "$alt $className $id $title"
        if (DECORATIVE_LABEL_RE.containsMatchIn(label) || DECORATIVE_SIZE_RE.containsMatchIn(label)) return true
        val w = Regex("^\\s*(\\d+)(?:px)?\\s*$", RegexOption.IGNORE_CASE).find(width)?.groupValues?.get(1)?.toIntOrNull() ?: 0
        val h = Regex("^\\s*(\\d+)(?:px)?\\s*$", RegexOption.IGNORE_CASE).find(height)?.groupValues?.get(1)?.toIntOrNull() ?: 0
        if ((w in 1..2) || (h in 1..2) || (w in 1..32 && h in 1..32)) return true
        val path = url.toHttpUrlOrNull()?.encodedPath?.lowercase() ?: return true
        if (Regex("/(?:_upload|__local|system/_content|ueditor|uploads?|attachments?)/").containsMatchIn(path)) return false
        return Regex("/(?:images?|img|assets|dfiles)(?:/[^/]+)*/(?:logo|banner|top|head|foot|icon|bg|ewm|qr[-_]?code|xiaohui|pic\\d*banner|slide|carousel|nav|menu|blank|spacer|transparent|pixel)").containsMatchIn(path) ||
            Regex("/(?:logo|favicon|banner|carousel|xiaohui|qr[-_]?code|spacer|transparent|blank|pixel)(?:[-_.\\d/]|$)").containsMatchIn(path)
    }

    /** 对应参考端 `articleId`（`notices.ts:650-654`）：从 `wbnewsid` 或 `/info/<tree>/<id>.htm` 提数字 ID。 */
    fun urlId(url: String): String {
        val u = url.toHttpUrlOrNull() ?: return ""
        val fromQuery = u.queryParameter("wbnewsid").orEmpty()
        if (fromQuery.isNotEmpty() && Regex("^\\d+$").matches(fromQuery)) return fromQuery
        val fromPath = Regex("/(\\d+)\\.s?html?$", RegexOption.IGNORE_CASE).find(u.encodedPath)?.groupValues?.get(1)
            ?: return ""
        return if (Regex("^\\d+$").matches(fromPath)) fromPath else ""
    }

    /** 对应参考端 `section`（`notices.ts:831`）：`wbtreeid` 或 `/info/<tree>/` 中的栏目号。 */
    fun urlSection(url: String): String {
        val u = url.toHttpUrlOrNull() ?: return ""
        return u.queryParameter("wbtreeid").orEmpty().ifBlank {
            Regex("/info/(\\d+)/", RegexOption.IGNORE_CASE).find(u.encodedPath)?.groupValues?.get(1).orEmpty()
        }
    }

    /** 对应参考端 `canonicalHost`（`notices.ts:825-826`）：WebVPN 域名还原成直连域名再比较。 */
    fun canonicalHost(url: String): String {
        val host = url.toHttpUrlOrNull()?.host?.lowercase() ?: return ""
        val m = WEBVPN_HOST_RE.matchEntire(host) ?: return host
        return "${m.groupValues[1].replace('-', '.')}.haust.edu.cn"
    }

    /**
     * 正文身份校验（对应 `notices.ts:804-811` 的 `titleMatches`）：
     * 归一化后完全相等，或较短一方 ≥6 字符且互为包含。
     */
    fun noticeTitleMatches(expectedTitle: String, actualTitle: String): Boolean {
        val target = compactNoticeTitle(expectedTitle)
        val actual = compactNoticeTitle(actualTitle)
        if (target.isEmpty() || actual.isEmpty()) return false
        if (actual == target) return true
        val shorter = minOf(actual.length, target.length)
        return shorter >= 6 && (actual.contains(target) || target.contains(actual))
    }

    fun parseNoticeBodyHtml(
        html: String,
        url: String,
        expectedTitle: String = "",
        identity: NoticeArticleIdentity = NoticeArticleIdentity(expectedTitle = expectedTitle),
    ): NoticeBody {
        val targetTitle = identity.expectedTitle.ifBlank { expectedTitle }
        val doc = Jsoup.parse(html, url)
        val bodyEl = doc.body()
        val bodyText = norm(bodyEl?.text())
        val pageText = norm(bodyEl?.text())
        // 落地页共用的登录判定（`notices.ts:835`）：URL 登录页 / 密码框
        val login = isLoginLandingUrl(url) || doc.selectFirst("input[type=password]") != null
        if (login || isLoginHtml(url, doc, pageText, article = false)) {
            return NoticeBody(
                title = targetTitle, date = "", dept = "", paragraphs = emptyList(), images = emptyList(),
                attachments = emptyList(), url = url, loginRequired = true,
                pageType = "login", articleMatch = false, sourceUrl = url, failure = "auth",
            )
        }

        // 候选正文容器（`notices.ts:770-781`）
        val containerSelectors = listOf(
            "[id^=vsb_content]", ".v_news_content", ".article-content", ".news_con", ".wp_articlecontent",
            "article", "form[name=_newscontent_fromname]",
        )
        val candidates = mutableListOf<Element>()
        for (sel in containerSelectors) {
            candidates.addAll(doc.select(sel).filter { el -> candidates.none { it === el } })
        }
        // 只保留最内层候选（避免 form 与其中 vsb_content 重复命中）
        val containers = candidates.filter { node ->
            candidates.none { other -> other !== node && node.select("*").any { it === other } }
        }

        // 标题 & URL 身份核对（`notices.ts:812-834`）
        val landed = url
        val requested = identity.expectedUrl
        val requestedId = urlId(requested)
        val landedId = urlId(landed)
        val expectedArticleId = requestedId.ifBlank { identity.expectedId.replace(Regex("^\\d+_"), "") }
        val sameHost = requested.isBlank() || canonicalHost(requested) == canonicalHost(landed)
        val sectionReq = urlSection(requested)
        val sectionLanded = urlSection(landed)
        val wrongId = sameHost && expectedArticleId.isNotBlank() && landedId.isNotBlank() &&
            (expectedArticleId != landedId || (sectionReq.isNotBlank() && sectionLanded.isNotBlank() && sectionReq != sectionLanded))
        val idMatch = sameHost && !wrongId && landedId.isNotBlank() && landedId == expectedArticleId

        val documentTitle = norm(doc.selectFirst("title")?.text().orEmpty())
        val pageTitle = if (noticeTitleMatches(targetTitle, documentTitle)) {
            documentTitle
        } else {
            documentTitle.replace(
                Regex("\\s*[-–—_|｜]\\s*(?:河南科技大学.*|河科大.*|[^-_|｜]*新闻网|[^-_|｜]*教务处|[^-_|｜]*学院.*)$"),
                "",
            )
        }
        val bodyOut = createBodyOrNull(
            containers = containers,
            doc = doc,
            baseUrl = url,
            idMatch = idMatch,
            wrongId = wrongId,
            targetTitle = targetTitle,
            pageTitle = pageTitle,
            documentTitle = documentTitle,
            sameHost = sameHost,
            pageText = pageText,
        )
        if (bodyOut != null) return bodyOut

        // 兜底：旧选择器（无 vsb 容器但能拿到正文）
        val legacyContainer: Element = doc.selectFirst(
            ".v_news_content, #vsb_content, #vsb_content_2, .article-content, .news_conent, .content_main, article, main",
        ) ?: bodyEl ?: doc
        val title = listOf(
            doc.selectFirst("h1, h2, .article-title, .news_title, .tit, .title")?.text(),
            targetTitle,
            documentTitle,
        ).map(::norm).firstOrNull { it.length >= 4 }.orEmpty()
        val date = extractDateFromText(doc.selectFirst(".info, .meta, .date, .time, .sub-title")?.text().orEmpty())
            .ifBlank { extractDateFromText(bodyText.take(400)) }
        val paragraphs = mutableListOf<String>()
        val pNodes = legacyContainer.select("p, div.v_news_content > div, li")
        if (pNodes.isNotEmpty()) {
            for (el in pNodes) {
                if (el.select("p").size > 1) continue
                val t = norm(el.text())
                if (t.length >= 2 && (paragraphs.isEmpty() || paragraphs.last() != t)) paragraphs.add(t)
            }
        }
        if (paragraphs.isEmpty()) {
            val raw = norm(legacyContainer.text())
            if (raw.isNotBlank()) paragraphs.add(raw)
        }
        val images = legacyContainer.select("img")
            .mapNotNull { absoluteImageUrl(url, it) }
            .filter { it.startsWith("http", true) && !DECORATIVE_IMG_RE.containsMatchIn(it) }
            .distinct()
        val attachments = collectAttachments(doc, legacyContainer, url)
        val requiresLogin = LOGIN_REQUIRED_TEXT_RE.containsMatchIn(pageText)
        val hasContent = paragraphs.isNotEmpty() || images.isNotEmpty() || attachments.isNotEmpty()
        val titleOk = targetTitle.isBlank() || noticeTitleMatches(targetTitle, title)
        // 只有「同域 + 标题匹配（或无预期标题） + 无错 ID」才接受兜底正文（N-04）
        if (hasContent && !wrongId && sameHost && titleOk) {
            return NoticeBody(
                title = title.ifBlank { targetTitle },
                date = date,
                dept = "",
                paragraphs = paragraphs,
                images = images,
                attachments = attachments,
                url = url,
                loginRequired = false,
                pageType = "article",
                articleMatch = true,
                sourceUrl = url,
            )
        }
        val pageType = when {
            requiresLogin -> "login"
            containers.isNotEmpty() -> "content-unmatched"
            else -> "page"
        }
        return NoticeBody(
            title = title.ifBlank { targetTitle },
            date = date,
            dept = "",
            paragraphs = emptyList(),
            images = emptyList(),
            attachments = emptyList(),
            url = url,
            loginRequired = pageType == "login",
            pageType = pageType,
            articleMatch = false,
            sourceUrl = url,
            failure = if (pageType == "login") "auth" else "parse",
        )
    }

    /** 结构化正文提取（对齐 `notices.ts:837-892` 的 `extractNoticeBody` 主循环）。 */
    private fun createBodyOrNull(
        containers: List<Element>,
        doc: org.jsoup.nodes.Document,
        baseUrl: String,
        idMatch: Boolean,
        wrongId: Boolean,
        targetTitle: String,
        pageTitle: String,
        documentTitle: String,
        sameHost: Boolean,
        pageText: String,
    ): NoticeBody? {
        if (wrongId || !sameHost || containers.isEmpty()) return null

        fun headingText(el: Element): String = norm(el.text())

        fun headingOf(el: Element): Boolean {
            val tag = el.tagName().lowercase()
            if (tag in setOf("h1", "h2", "h3")) return true
            val cls = el.className().lowercase().split(Regex("\\s+"))
            return cls.any { it in setOf("tit", "title", "article-title", "news_title", "bt", "biaoti") }
        }

        fun relatedHeadings(content: Element): List<Element> {
            val found = mutableListOf<Element>()
            var cur: Element? = content
            var depth = 0
            while (cur != null && depth < 4) {
                val parent = cur.parent() ?: break
                val parentTag = parent.tagName().lowercase()
                if (parentTag in setOf("body", "html", "main")) break
                val idx = parent.children().indexOf(cur)
                for (i in (idx - 1) downTo 0) {
                    val sib = parent.children()[i]
                    if (sib.tagName().lowercase() == "header" && parentTag == "article") {
                        found.addAll(sib.select("*").filter(::headingOf))
                        continue
                    }
                    if (containers.any { it === sib }) break
                    found.addAll(sib.select("*").filter(::headingOf))
                }
                if (parentTag == "article" || (parentTag == "form" && parent.attr("name") == "_newscontent_fromname")) break
                cur = parent
                depth++
            }
            return found
        }

        for (content in containers) {
            val related = relatedHeadings(content)
            val local = content.select("*").filter(::headingOf)
            val pool = (related + local).filter { usableTitleCheck(targetTitle, headingText(it)) }
            val matchedNode = pool.firstOrNull { noticeTitleMatches(targetTitle, headingText(it)) }
            val headline = matchedNode ?: pool.firstOrNull()
            val headlineText = headline?.let(::headingText).orEmpty()
            val title = when {
                matchedNode != null -> headlineText
                containers.size == 1 && noticeTitleMatches(targetTitle, pageTitle) -> pageTitle
                headlineText.isNotEmpty() -> headlineText
                containers.size == 1 && usableTitleCheck(targetTitle, pageTitle) -> pageTitle
                else -> ""
            }
            val titleOk = noticeTitleMatches(targetTitle, title)
            if (!titleOk && !(containers.size == 1 && idMatch && (title.isBlank() || targetTitle.isBlank()))) continue

            // 正文段落：排除标题节点自身
            val clone = content.clone()
            clone.select("script, style, noscript").remove()
            val paragraphs = mutableListOf<String>()
            val pNodes = clone.select("p, li")
            if (pNodes.isNotEmpty()) {
                for (el in pNodes) {
                    if (el.select("p").size > 1) continue
                    if (headline != null && norm(el.text()) == headlineText) continue
                    val t = norm(el.text())
                    if (t.length >= 2 && (paragraphs.isEmpty() || paragraphs.last() != t)) paragraphs.add(t)
                }
            }
            if (paragraphs.isEmpty()) {
                val raw = norm(clone.text())
                if (raw.isNotBlank() && raw != headlineText) paragraphs.add(raw)
            }

            val images = mutableListOf<String>()
            for (img in clone.select("img")) {
                val abs = absoluteImageUrl(baseUrl, img) ?: continue
                if (!abs.startsWith("http", true)) continue
                if (isDecorativeNoticeImage(abs, alt = img.attr("alt"), className = img.className(), id = img.id(), title = img.attr("title"), width = img.attr("width"), height = img.attr("height"))) continue
                if (abs !in images) images.add(abs)
            }

            val attachments = collectAttachments(doc, content, baseUrl)
            val hasAny = paragraphs.isNotEmpty() || images.isNotEmpty() || attachments.isNotEmpty()
            if (!hasAny) continue

            val date = noticeDate(pageText) .ifBlank { extractDateFromText(pageText) }
            return NoticeBody(
                title = title.ifBlank { targetTitle.ifBlank { documentTitle } },
                date = date,
                dept = "",
                paragraphs = paragraphs,
                images = images,
                attachments = attachments,
                url = baseUrl,
                loginRequired = false,
                pageType = "article",
                articleMatch = true,
                sourceUrl = baseUrl,
            )
        }
        return null
    }

    /**
     * 懒加载图片取真实地址：依次读 `data-src` / `data-original` / `data-lazy-src` / `src`，
     * 跳过 `data:` 占位，再按页面地址解析成绝对 URL。
     */
    private fun absoluteImageUrl(baseUrl: String, img: Element): String? {
        val candidates = listOf("data-src", "data-original", "data-lazy-src", "src")
            .map { img.attr(it).trim() }
            .filter { it.isNotEmpty() && !it.startsWith("data:", true) }
        if (candidates.isEmpty()) return null
        val base = baseUrl.toHttpUrlOrNull() ?: return null
        for (raw in candidates) {
            val abs = base.resolve(raw)?.toString()
            if (abs != null && abs.startsWith("http", true)) return abs
        }
        return null
    }

    private fun usableTitleCheck(targetTitle: String, title: String): Boolean =
        compactNoticeTitle(title).isNotEmpty() &&
            (noticeTitleMatches(targetTitle, title) || !META_OR_GENERIC_RE.containsMatchIn(title))

    /** 收集附件（`notices.ts:874-885`）：扩展名或 download.jsp / attachments / _upload 路径。 */
    private fun collectAttachments(doc: org.jsoup.nodes.Document, scope: Element, baseUrl: String): List<NoticeAttachment> {
        val out = LinkedHashMap<String, NoticeAttachment>()
        val links = (scope.select("a[href]") + doc.select("a[href]")).distinctBy { it.absUrl("href") }
        for (a in links) {
            val href = a.absUrl("href").ifBlank { a.attr("href") }
            if (!href.startsWith("http", true)) continue
            val path = href.toHttpUrlOrNull()?.encodedPath.orEmpty()
            val isFile = ATTACH_EXT_RE.containsMatchIn(path)
            val isDownload = Regex("/download\\.jsp$|/(?:attachments?|_upload)/", RegexOption.IGNORE_CASE).containsMatchIn(path)
            if (!isFile && !isDownload) continue
            if (!isFile && Regex("\\.(?:png|jpe?g|gif|webp|svg|bmp|ico|avif)$", RegexOption.IGNORE_CASE).containsMatchIn(path)) continue
            if (!isFile && a.select("img").isNotEmpty()) continue
            val name = norm(a.attr("title").ifBlank { a.text() }).ifBlank { "附件下载" }
            out.putIfAbsent(href, NoticeAttachment(name, href))
        }
        return out.values.toList()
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
