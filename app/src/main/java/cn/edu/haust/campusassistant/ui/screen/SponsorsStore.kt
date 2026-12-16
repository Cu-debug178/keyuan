package cn.edu.haust.campusassistant.ui.screen

import java.io.IOException
import java.util.concurrent.TimeUnit
import kotlin.math.roundToLong
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.put
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import cn.edu.haust.campusassistant.core.database.Snapshots

internal data class SponsorEntry(
    val name: String,
    val amount: Double,
    val date: String? = null,
    val note: String? = null,
)

internal data class SponsorsManifest(
    val schemaVersion: Int = 1,
    val published: Boolean = true,
    val updatedAt: String? = null,
    val title: String = SponsorsStore.DEFAULT_TITLE,
    val subtitle: String = SponsorsStore.DEFAULT_SUBTITLE,
    val entries: List<SponsorEntry> = emptyList(),
)

internal data class SponsorsFetchResult(
    val ok: Boolean,
    val manifest: SponsorsManifest,
    val fromCache: Boolean,
    val sourceUrl: String? = null,
    val error: String? = null,
)

/**
 * 赞助致谢名单仓库 —— 对齐参考仓 `sponsors-remote.ts`、`sponsors.ts` 与 `sponsors.json`（v0.3.5）。
 *
 * - 只访问 GitHub 加速代理 / GitHub Raw / jsDelivr，绝不附带任何校园网或充电设备凭证；
 * - 校验并按金额降序稳定排序（`hidden=true`、空昵称、非正数金额剔除）；
 * - 支持本地持久化缓存（`Snapshots`）与内置兜底名单。
 */
internal object SponsorsStore {

    const val DEFAULT_TITLE = "感谢你的投喂喵～"
    const val DEFAULT_SUBTITLE = "未来也会持续更新优化！"
    const val CACHE_KEY = "sponsors:manifest_v1"
    private const val SPONSORS_FILE = "sponsors.json"
    private const val MAX_BYTES = 256 * 1024

    private val repoPattern = Regex("^[A-Za-z0-9_.-]+/[A-Za-z0-9_.-]+$")
    private val allowedHosts: Set<String> = (
        UpdateCenter.GITHUB_MIRROR_PREFIXES.mapNotNull { it.toHttpUrlOrNull()?.host } +
            listOf("raw.githubusercontent.com", "cdn.jsdelivr.net")
        ).toSet()

    /** 对齐参考仓 `sponsors.json` @ 2df3752 的内置兜底（已归一化排序）。 */
    val BUNDLED_MANIFEST: SponsorsManifest = SponsorsManifest(
        schemaVersion = 1,
        published = true,
        updatedAt = "2026-12-16T15:28:31Z",
        title = DEFAULT_TITLE,
        subtitle = DEFAULT_SUBTITLE,
        entries = listOf(
            SponsorEntry("匿名同学", 10.0, date = "2026-11-27", note = "软件好用捏"),
            SponsorEntry("落", 10.0, date = "2026-11-28"),
            SponsorEntry("雨与卡布奇诺", 10.0, date = "2026-12-09", note = "软件做的好耶😘"),
            SponsorEntry(": )", 10.0, date = "2026-12-16", note = "软件很好用^̳•ᴗ•^̳੭"),
            SponsorEntry("匿名同学", 5.0, date = "2026-12-06", note = "扎口扎口"),
            SponsorEntry("匿名同学", 5.0, date = "2026-12-16"),
            SponsorEntry("匿名同学", 4.0, date = "2026-12-15", note = "请大佬喝可乐 / 请老大吃辣条"),
            SponsorEntry("安逸沦也", 1.0, date = "2026-11-26"),
        ),
    )

    interface CacheStorage {
        fun load(): String?
        fun save(rawJson: String)
    }

    fun snapshotsStorage(snapshots: Snapshots): CacheStorage = object : CacheStorage {
        override fun load(): String? = snapshots.load(CACHE_KEY)
        override fun save(rawJson: String) = snapshots.save(CACHE_KEY, rawJson)
    }

    private val http: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(6, TimeUnit.SECONDS)
            .readTimeout(6, TimeUnit.SECONDS)
            .followRedirects(true)
            .followSslRedirects(false)
            .build()
    }

    fun isRepoConfigured(repo: String = UpdateCenter.UPDATE_REPO): Boolean =
        repoPattern.matches(repo) && !repo.startsWith("YOUR_GITHUB_USER/")

    fun buildSponsorsUrls(
        repo: String = UpdateCenter.UPDATE_REPO,
        branch: String = "main",
        cacheBuster: Long = System.currentTimeMillis(),
    ): List<String> {
        val rawGithub = "https://raw.githubusercontent.com/$repo/$branch/$SPONSORS_FILE"
        val bustedRaw = "$rawGithub?t=$cacheBuster"
        val jsdelivr = "https://cdn.jsdelivr.net/gh/$repo@$branch/$SPONSORS_FILE"
        val out = LinkedHashSet<String>()
        UpdateCenter.GITHUB_MIRROR_PREFIXES.forEach { prefix -> out.add("$prefix$bustedRaw") }
        out.add(bustedRaw)
        out.add(jsdelivr)
        return out.toList()
    }

    /**
     * 校验并归一化赞助名单 JSON（`sponsors-remote.ts:46-101`）：
     * - 剔除 `hidden == true`、空昵称、非正数或非法金额；
     * - 金额四舍五入至分，按金额降序稳定排序；
     * - 缺失 `title`/`subtitle` 时回fallback 默认文案；`published` 仅显式 `false` 才隐藏。
     */
    fun normalizeManifest(rawJson: String): SponsorsManifest? {
        val element = runCatching { Json.parseToJsonElement(rawJson) }.getOrNull() ?: return null
        val obj = element as? JsonObject ?: return null
        val rawEntries = obj["entries"] as? JsonArray ?: return null

        val indexed = ArrayList<IndexedValue<SponsorEntry>>(rawEntries.size)
        rawEntries.forEachIndexed { index, item ->
            val rec = item as? JsonObject ?: return@forEachIndexed
            val hidden = (rec["hidden"] as? JsonPrimitive)?.booleanOrNull == true
            if (hidden) return@forEachIndexed
            val name = (rec["name"] as? JsonPrimitive)?.takeIf { it.isString }?.contentOrNull?.trim().orEmpty()
            val amountRaw = (rec["amount"] as? JsonPrimitive)?.doubleOrNull ?: return@forEachIndexed
            if (name.isEmpty() || !amountRaw.isFinite() || amountRaw <= 0.0) return@forEachIndexed

            val rounded = (amountRaw * 100.0).roundToLong() / 100.0
            val date = (rec["date"] as? JsonPrimitive)?.takeIf { it.isString }?.contentOrNull?.trim()
                ?.takeIf { it.isNotEmpty() }
            val note = (rec["note"] as? JsonPrimitive)?.takeIf { it.isString }?.contentOrNull?.trim()
                ?.takeIf { it.isNotEmpty() }
            indexed.add(IndexedValue(index, SponsorEntry(name = name, amount = rounded, date = date, note = note)))
        }

        val sorted = indexed
            .sortedWith(compareByDescending<IndexedValue<SponsorEntry>> { it.value.amount }.thenBy { it.index })
            .map { it.value }

        val title = (obj["title"] as? JsonPrimitive)?.takeIf { it.isString }?.contentOrNull?.trim()
            ?.takeIf { it.isNotEmpty() } ?: DEFAULT_TITLE
        val subtitle = (obj["subtitle"] as? JsonPrimitive)?.takeIf { it.isString }?.contentOrNull?.trim()
            ?.takeIf { it.isNotEmpty() } ?: DEFAULT_SUBTITLE
        val updatedAt = (obj["updatedAt"] as? JsonPrimitive)?.takeIf { it.isString }?.contentOrNull?.trim()
            ?.takeIf { it.isNotEmpty() }
        val schemaVersion = (obj["schemaVersion"] as? JsonPrimitive)?.intOrNull ?: 1
        val published = (obj["published"] as? JsonPrimitive)?.booleanOrNull != false

        return SponsorsManifest(
            schemaVersion = schemaVersion,
            published = published,
            updatedAt = updatedAt,
            title = title,
            subtitle = subtitle,
            entries = sorted,
        )
    }

    fun toJsonString(manifest: SponsorsManifest): String = buildJsonObject {
        put("schemaVersion", manifest.schemaVersion)
        put("published", manifest.published)
        manifest.updatedAt?.let { put("updatedAt", it) }
        put("title", manifest.title)
        put("subtitle", manifest.subtitle)
        put(
            "entries",
            buildJsonArray {
                manifest.entries.forEach { entry ->
                    add(
                        buildJsonObject {
                            put("name", entry.name)
                            put("amount", entry.amount)
                            entry.date?.let { put("date", it) }
                            entry.note?.let { put("note", it) }
                        },
                    )
                }
            },
        )
    }.toString()

    fun readCached(storage: CacheStorage?): SponsorsManifest? {
        val raw = runCatching { storage?.load() }.getOrNull() ?: return null
        return normalizeManifest(raw)
    }

    fun writeCached(manifest: SponsorsManifest, storage: CacheStorage?) {
        runCatching { storage?.save(toJsonString(manifest)) }
    }

    suspend fun fetchRemote(
        repo: String = UpdateCenter.UPDATE_REPO,
        fallback: SponsorsManifest = BUNDLED_MANIFEST,
        storage: CacheStorage? = null,
        fetcher: (suspend (List<String>) -> Pair<String, String>)? = null,
    ): SponsorsFetchResult = withContext(Dispatchers.IO) {
        val cached = readCached(storage)
        if (!isRepoConfigured(repo)) {
            return@withContext SponsorsFetchResult(
                ok = false,
                manifest = cached ?: fallback,
                fromCache = cached != null,
                error = "未配置云端仓库",
            )
        }
        val urls = buildSponsorsUrls(repo)
        try {
            val (body, sourceUrl) = fetcher?.invoke(urls) ?: defaultFetch(urls)
            val parsed = normalizeManifest(body) ?: throw IOException("赞助名单格式无效")
            writeCached(parsed, storage)
            SponsorsFetchResult(
                ok = true,
                manifest = parsed,
                fromCache = false,
                sourceUrl = sourceUrl,
            )
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (e: Exception) {
            SponsorsFetchResult(
                ok = false,
                manifest = cached ?: fallback,
                fromCache = cached != null,
                error = e.message ?: "同步失败",
            )
        }
    }

    private suspend fun defaultFetch(urls: List<String>): Pair<String, String> {
        var lastError = "网络请求失败"
        for (raw in urls) {
            currentCoroutineContext().ensureActive()
            val url = raw.toHttpUrlOrNull()
            if (url == null || url.scheme != "https" || url.host !in allowedHosts) {
                lastError = "地址不在允许范围"
                continue
            }
            val attempt = runCatching {
                val request = Request.Builder()
                    .url(url)
                    .header("Cache-Control", "no-store")
                    .get()
                    .build()
                http.newCall(request).execute().use { response ->
                    if (!response.isSuccessful) throw IOException("HTTP ${response.code}")
                    val stream = response.body?.byteStream() ?: throw IOException("响应为空")
                    val buf = ByteArray(8192)
                    val out = java.io.ByteArrayOutputStream()
                    while (out.size() <= MAX_BYTES) {
                        val n = stream.read(buf)
                        if (n < 0) break
                        out.write(buf, 0, n)
                    }
                    if (out.size() > MAX_BYTES) throw IOException("赞助名单超过限制")
                    out.toByteArray().decodeToString()
                }
            }
            attempt.onSuccess { body -> return body to raw }
            attempt.onFailure { err -> lastError = err.message ?: "网络异常" }
        }
        throw IOException(lastError)
    }
}
