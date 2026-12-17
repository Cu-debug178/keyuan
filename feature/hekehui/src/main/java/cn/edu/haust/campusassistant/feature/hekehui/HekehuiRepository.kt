package cn.edu.haust.campusassistant.feature.hekehui

import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import java.io.IOException
import java.util.concurrent.TimeUnit

/** 目录同步结果（对应 `lib/hekehui.ts:196-203` 的 `HekehuiSyncResult`）。 */
data class CatalogSyncResult(
    val catalog: CampusCatalog,
    val source: Source,
    val syncedAt: String,
    val error: String? = null,
) {
    enum class Source { REMOTE_UPDATED, REMOTE_NOT_MODIFIED, OFFLINE_FALLBACK }
}

/**
 * 河科汇目录网络客户端 —— 对齐 `lib/hekehui.ts:198-267`。
 *
 * ## 安全边界
 * - **独立 OkHttpClient**：不挂 CampusCookieJar，不带 Authorization / cc_dev_ 设备令牌，
 *   不放宽 [cn.edu.haust.campusassistant.core.network.CampusDomainGuard]（该门禁只服务校园域名）；
 * - 只访问 `https://files.luoyangcampus.cn/catalog.json` 与同域文档，`followRedirects(false)`；
 * - 响应必须过 [HekehuiParser.parseRoot] 形状校验才会写入缓存。
 */
class HekehuiCatalogClient(
    private val http: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(10, TimeUnit.SECONDS)
        .followRedirects(false)
        .build(),
    private val documentHttp: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .followRedirects(false)
        .build(),
    private val nowMillis: () -> Long = { System.currentTimeMillis() },
) {
    data class CatalogFetch(
        val status: Int,
        val etag: String?,
        val catalog: CampusCatalog?,
    )

    /** 拉取 catalog.json。永不抛异常：网络失败返回 status=0。 */
    fun fetchCatalog(etag: String?, force: Boolean): CatalogFetch {
        val url = if (force) {
            val sep = if (HekehuiConstants.CATALOG_ENDPOINT.contains('?')) '&' else '?'
            "${HekehuiConstants.CATALOG_ENDPOINT}${sep}t=${nowMillis()}"
        } else {
            HekehHuiEndpoint.NORMAL
        }
        val builder = Request.Builder()
            .url(url)
            .header("Accept", "application/json")
        if (HekehuiPure.shouldSendIfNoneMatch(force, etag)) {
            builder.header("If-None-Match", etag!!)
        }
        return try {
            http.newCall(builder.build()).execute().use { res ->
                val nextEtag = res.header("ETag") ?: res.header("etag") ?: etag
                if (res.code == 304) {
                    return@use CatalogFetch(304, nextEtag, null)
                }
                if (res.code != 200) {
                    return@use CatalogFetch(res.code, nextEtag, null)
                }
                val body = res.body?.string()
                CatalogFetch(200, nextEtag, HekehuiParser.parseCatalog(body))
            }
        } catch (_: Throwable) {
            CatalogFetch(0, etag, null)
        }
    }

    /** 拉取远程文档字节（`lib/hekehui.ts:271-304` 的 `fetchDocumentArrayBuffer`）。 */
    fun fetchDocumentBytes(url: String): ByteArray {
        if (!HekehuiPure.isAllowedDocumentUrl(url)) {
            throw IllegalArgumentException("不支持的文档来源地址")
        }
        val request = Request.Builder().url(url).get().build()
        executeHekehuiDocument(documentHttp, request).use { res ->
            if (!res.isSuccessful) throw IllegalStateException("文件拉取失败（HTTP ${res.code}）")
            return res.body?.bytes() ?: throw IllegalStateException("文档数据格式异常")
        }
    }
}

/** 河科汇的文档跳转逐次校验，同域才发起下一次请求。 */
internal fun executeHekehuiDocument(client: OkHttpClient, initial: Request): Response {
    require(!client.followRedirects)
    var request = initial
    repeat(6) {
        require(HekehuiPure.isAllowedDocumentUrl(request.url.toString()))
        val response = client.newCall(request).execute()
        if (response.code !in setOf(301, 302, 303, 307, 308)) return response
        val location = response.use { it.header("Location") }
        val destination = location?.let(request.url::resolve)
            ?: throw IOException("文档跳转地址不可用")
        request = request.newBuilder().url(destination).build()
    }
    throw IOException("文档跳转次数过多")
}

/** 端点常量抽一层，避免单测拼字符串（`HekehuiCatalogClient` 可注入）。 */
internal object HekehHuiEndpoint {
    val NORMAL: String get() = HekehuiConstants.CATALOG_ENDPOINT
}

/**
 * 河科汇仓库 —— 状态与本地持久化（`lib/hekehui.ts:131-194` + `HekehuiHub.tsx:304-470`）。
 *
 * - 缓存键：`hekehui:catalog:data:v1` / `:etag:v1` / `:syncedAt:v1` / `favorites:v1` / `gpa:courses:v1`
 * - 首次读取顺序：内存 → 缓存 → assets 内置 `hekehui/catalog.json`
 * - 收藏与 GPA 只存本机，不上传任何数据；
 * - 网络与 assets 均通过注入函数提供，纯 JVM 可测。
 */
class HekehuiRepository(
    private val storage: Storage,
    private val bundledCatalogJson: () -> String?,
    private val client: HekehuiCatalogClient = HekehuiCatalogClient(),
    private val nowMillis: () -> Long = { System.currentTimeMillis() },
    private val isoNow: () -> String = { java.time.Instant.now().toString() },
) {
    /** 存储抽象（生产 = Room Snapshots，测试 = 内存 Map）。 */
    interface Storage {
        fun load(key: String): String?
        fun save(key: String, value: String)
    }

    private var memoryCatalog: CampusCatalog? = null
    private var memoryEtag: String? = null
    private var memorySyncedAt: String? = null
    private var memoryFromCache = false
    private var lastCheckMs: Long = 0L

    data class Loaded(
        val catalog: CampusCatalog,
        val etag: String?,
        val syncedAt: String?,
        val hasLocalCache: Boolean,
    )

    /** 读取当前目录：内存 → 缓存（校验形状）→ 内置 assets。必须在 IO 线程调用（Room）。 */
    fun loadCatalog(): Loaded {
        memoryCatalog?.let {
            return Loaded(it, memoryEtag, memorySyncedAt, memoryFromCache)
        }
        val cached = storage.load(HekehuiConstants.KEY_CATALOG_DATA)
        val parsed = HekehuiParser.parseCatalog(cached)
        val etag = storage.load(HekehuiConstants.KEY_CATALOG_ETAG)
        val syncedAt = storage.load(HekehuiConstants.KEY_CATALOG_SYNCED_AT)
        if (parsed != null) {
            memoryCatalog = parsed
            memoryEtag = etag
            memorySyncedAt = syncedAt
            memoryFromCache = true
            return Loaded(parsed, etag, syncedAt, true)
        }
        val fallback = HekehuiParser.parseCatalog(bundledCatalogJson()) ?: CampusCatalog(
            schemaVersion = 1,
            updatedAt = "",
        )
        memoryCatalog = fallback
        memoryEtag = null
        memorySyncedAt = null
        memoryFromCache = false
        return Loaded(fallback, null, null, false)
    }

    fun shouldAutoSync(): Boolean = HekehuiPure.shouldAutoSync(lastCheckMs, nowMillis())

    /**
     * 同步远端目录（`lib/hekehui.ts:198-267`）。
     * - 304 → 保留现有目录，刷新 syncedAt（`REMOTE_NOT_MODIFIED`）
     * - 200 + 形状合法 → 写入缓存 + etag + syncedAt（`REMOTE_UPDATED`）
     * - 其它 → 返回缓存目录（`OFFLINE_FALLBACK`）
     */
    fun sync(force: Boolean): CatalogSyncResult {
        val cached = loadCatalog()
        val nowIso = isoNow()
        val fetched = client.fetchCatalog(cached.etag, force)
        lastCheckMs = nowMillis()
        if (fetched.status == 304) {
            saveCache(cached.catalog, fetched.etag, nowIso)
            return CatalogSyncResult(cached.catalog, CatalogSyncResult.Source.REMOTE_NOT_MODIFIED, nowIso)
        }
        if (fetched.status == 200 && fetched.catalog != null) {
            saveCache(fetched.catalog!!, fetched.etag, nowIso)
            return CatalogSyncResult(fetched.catalog!!, CatalogSyncResult.Source.REMOTE_UPDATED, nowIso)
        }
        return CatalogSyncResult(
            catalog = cached.catalog,
            source = CatalogSyncResult.Source.OFFLINE_FALLBACK,
            syncedAt = cached.syncedAt ?: nowIso,
            error = if (fetched.status == 200) "远端 catalog.json 格式校验未通过" else "HTTP ${if (fetched.status == 0) "ERR" else fetched.status.toString()}",
        )
    }

    private fun saveCache(catalog: CampusCatalog, etag: String?, syncedAt: String) {
        memoryCatalog = catalog
        memoryEtag = etag
        memorySyncedAt = syncedAt
        memoryFromCache = true
        storage.save(HekehuiConstants.KEY_CATALOG_DATA, HekehuiJson.encodeCatalog(catalog))
        storage.save(HekehuiConstants.KEY_CATALOG_SYNCED_AT, syncedAt)
        if (!etag.isNullOrBlank()) storage.save(HekehuiConstants.KEY_CATALOG_ETAG, etag)
    }

    /** 拉取远程文档字节（`lib/hekehui.ts:271-304` 的 `fetchDocumentArrayBuffer`）。 */
    fun downloadDocument(url: String): ByteArray = client.fetchDocumentBytes(url)

    // ── 收藏（string[]，与 web 版一致） ───────────────────────────────
    fun readFavorites(): List<String> = HekehuiJson.decodeStringList(storage.load(HekehuiConstants.KEY_FAVORITES))

    fun writeFavorites(ids: List<String>): List<String> {
        val unique = ids.distinct()
        storage.save(HekehuiConstants.KEY_FAVORITES, HekehuiJson.encodeStringList(unique))
        return unique
    }

    // ── GPA 课程 ─────────────────────────────────────────────────────
    fun readGpaCourses(): List<GpaCourseEntry> {
        val raw = storage.load(HekehuiConstants.KEY_GPA_COURSES)
        if (raw == null) return HekehuiPure.DEFAULT_GPA_COURSES
        val parsed = HekehuiJson.decodeGpaCourses(raw)
        return parsed ?: HekehuiPure.DEFAULT_GPA_COURSES
    }

    fun writeGpaCourses(list: List<GpaCourseEntry>) {
        storage.save(HekehuiConstants.KEY_GPA_COURSES, HekehuiJson.encodeGpaCourses(list))
    }
}
