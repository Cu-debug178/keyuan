package cn.edu.haust.campusassistant.feature.hekehui

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.longOrNull

/**
 * 河科汇（HekehuiHub）数据模型 —— 对齐参考端 v0.3.5 `apps/web/src/lib/hekehui.ts:17-96`。
 *
 * 项目没有启用 kotlinx-serialization 编译插件（既有模块均使用 kotlinx-serialization-json
 * 的 JsonElement 手动解析），本文件沿用同一风格：字段全部给缺省值，未知字段忽略，
 * 单个条目畸形时跳过该条而不拖垮整份目录。
 */
data class FeaturedItem(
    val id: String = "",
    val tag: String = "",
    val title: String = "",
    val subtitle: String = "",
    val targetType: String = "",
    val targetId: String = "",
    val accentHint: String? = null,
    val publishedAt: String = "",
)

data class AnnouncementItem(
    val id: String = "",
    val title: String = "",
    val department: String = "",
    val category: String = "",
    val summary: String = "",
    val content: String = "",
    val pinned: Boolean = false,
    val publishedAt: String = "",
    val sourceUrl: String? = null,
)

data class ResourceItem(
    val id: String = "",
    val title: String = "",
    val discipline: String = "",
    val course: String = "",
    val materialType: String = "",
    val fileType: String = "pdf",
    val fileSizeBytes: Long = 0L,
    val year: String = "",
    val summary: String = "",
    val r2Url: String = "",
    val publishedAt: String = "",
)

data class JobItem(
    val id: String = "",
    val title: String = "",
    val company: String = "",
    val tier: String = "",
    val isVacationSpecial: Boolean = false,
    val salaryText: String = "",
    val settlement: String = "",
    val location: String = "",
    val workTime: String = "",
    val summary: String = "",
    val requirements: String = "",
    val contact: String = "",
    val licenseImageUrl: String = "",
    val auditNote: String = "",
    val publishedAt: String = "",
)

data class AiNewsItem(
    val id: String = "",
    val title: String = "",
    val category: String = "",
    val summary: String = "",
    val keyPoints: List<String> = emptyList(),
    val content: String = "",
    val sourceName: String = "",
    val sourceUrl: String = "",
    val publishedAt: String = "",
)

data class CampusCatalog(
    val schemaVersion: Int = 0,
    val updatedAt: String = "",
    val featured: List<FeaturedItem> = emptyList(),
    val announcements: List<AnnouncementItem> = emptyList(),
    val resources: List<ResourceItem> = emptyList(),
    val jobs: List<JobItem> = emptyList(),
    val aiNews: List<AiNewsItem> = emptyList(),
)

data class GpaCourseEntry(
    val id: String,
    val name: String,
    val credits: Double,
    val score: Double,
)

/** 河科汇常量 —— 逐字对齐 `lib/hekehui.ts:4-16` 与 `HekehuiHub.tsx:29-31`。 */
object HekehuiConstants {
    const val CATALOG_ENDPOINT = "https://files.luoyangcampus.cn/catalog.json"
    const val DOCUMENT_HOST = "files.luoyangcampus.cn"

    val STUDY_DISCIPLINES: List<String> = listOf(
        "高等数学与理化",
        "计算机与软件",
        "机械与车辆",
        "电子与电气",
        "外语与四六级",
        "思政与人文通识",
        "经管与法学",
        "医学与农林",
        "考研与学科竞赛",
    )

    val AI_CATEGORIES: List<String> = listOf("全部", "模型动态", "科研效率", "编程工具", "校园实践")

    const val RESOURCE_PAGE_SIZE = 24
    const val CATALOG_SYNC_COOLDOWN_MS = 5 * 60 * 1000L

    const val KEY_CATALOG_DATA = "hekehui:catalog:data:v1"
    const val KEY_CATALOG_ETAG = "hekehui:catalog:etag:v1"
    const val KEY_CATALOG_SYNCED_AT = "hekehui:catalog:syncedAt:v1"
    const val KEY_FAVORITES = "hekehui:favorites:v1"
    const val KEY_GPA_COURSES = "hekehui:gpa:courses:v1"

    const val ASSET_CATALOG = "hekehui/catalog.json"
}

/**
 * 目录 JSON 解析 —— 对应 `lib/hekehui.ts:117-129` 的 `isValidCatalogShape`。
 * 解析失败返回 null（调用方回退缓存或内置 assets 目录）。
 */
object HekehuiParser {
    private val json = Json { ignoreUnknownKeys = true; isLenient = true; coerceInputValues = true }

    fun parseCatalog(raw: String?): CampusCatalog? {
        if (raw.isNullOrBlank()) return null
        val root = runCatching { json.parseToJsonElement(raw) as? JsonObject }.getOrNull() ?: return null
        return parseRoot(root)
    }

    fun parseRoot(root: JsonObject): CampusCatalog? {
        val schema = root.long("schemaVersion") ?: return null
        val updated = root.string("updatedAt") ?: return null
        val featured = root.array("featured") ?: return null
        val announcements = root.array("announcements") ?: return null
        val resources = root.array("resources") ?: return null
        val jobs = root.array("jobs") ?: return null
        val aiNews = root.array("aiNews") ?: return null
        return CampusCatalog(
            schemaVersion = schema.toInt(),
            updatedAt = updated,
            featured = featured.mapNotNull { it as? JsonObject }.map(::parseFeatured),
            announcements = announcements.mapNotNull { it as? JsonObject }.map(::parseAnnouncement),
            resources = resources.mapNotNull { it as? JsonObject }.map(::parseResource),
            jobs = jobs.mapNotNull { it as? JsonObject }.map(::parseJob),
            aiNews = aiNews.mapNotNull { it as? JsonObject }.map(::parseAiNews),
        )
    }

    fun parseResource(o: JsonObject): ResourceItem = ResourceItem(
        id = o.string("id").orEmpty(),
        title = o.string("title").orEmpty(),
        discipline = o.string("discipline").orEmpty(),
        course = o.string("course").orEmpty(),
        materialType = o.string("materialType").orEmpty(),
        fileType = o.string("fileType").orEmpty().ifBlank { "pdf" },
        fileSizeBytes = o.long("fileSizeBytes") ?: 0L,
        year = o.string("year").orEmpty(),
        summary = o.string("summary").orEmpty(),
        r2Url = o.string("r2Url").orEmpty(),
        publishedAt = o.string("publishedAt").orEmpty(),
    )

    fun parseFeatured(o: JsonObject): FeaturedItem = FeaturedItem(
        id = o.string("id").orEmpty(),
        tag = o.string("tag").orEmpty(),
        title = o.string("title").orEmpty(),
        subtitle = o.string("subtitle").orEmpty(),
        targetType = o.string("targetType").orEmpty(),
        targetId = o.string("targetId").orEmpty(),
        accentHint = o.string("accentHint"),
        publishedAt = o.string("publishedAt").orEmpty(),
    )

    fun parseAnnouncement(o: JsonObject): AnnouncementItem = AnnouncementItem(
        id = o.string("id").orEmpty(),
        title = o.string("title").orEmpty(),
        department = o.string("department").orEmpty(),
        category = o.string("category").orEmpty(),
        summary = o.string("summary").orEmpty(),
        content = o.string("content").orEmpty(),
        pinned = o.bool("pinned") ?: false,
        publishedAt = o.string("publishedAt").orEmpty(),
        sourceUrl = o.string("sourceUrl"),
    )

    fun parseJob(o: JsonObject): JobItem = JobItem(
        id = o.string("id").orEmpty(),
        title = o.string("title").orEmpty(),
        company = o.string("company").orEmpty(),
        tier = o.string("tier").orEmpty(),
        isVacationSpecial = o.bool("isVacationSpecial") ?: false,
        salaryText = o.string("salaryText").orEmpty(),
        settlement = o.string("settlement").orEmpty(),
        location = o.string("location").orEmpty(),
        workTime = o.string("workTime").orEmpty(),
        summary = o.string("summary").orEmpty(),
        requirements = o.string("requirements").orEmpty(),
        contact = o.string("contact").orEmpty(),
        licenseImageUrl = o.string("licenseImageUrl").orEmpty(),
        auditNote = o.string("auditNote").orEmpty(),
        publishedAt = o.string("publishedAt").orEmpty(),
    )

    fun parseAiNews(o: JsonObject): AiNewsItem = AiNewsItem(
        id = o.string("id").orEmpty(),
        title = o.string("title").orEmpty(),
        category = o.string("category").orEmpty(),
        summary = o.string("summary").orEmpty(),
        keyPoints = o.array("keyPoints")?.mapNotNull { (it as? JsonPrimitive)?.contentOrNull }.orEmpty(),
        content = o.string("content").orEmpty(),
        sourceName = o.string("sourceName").orEmpty(),
        sourceUrl = o.string("sourceUrl").orEmpty(),
        publishedAt = o.string("publishedAt").orEmpty(),
    )

    // ── JSON 取值小工具 ───────────────────────────────────────────────
    private fun JsonObject.prim(key: String): JsonPrimitive? = this[key] as? JsonPrimitive
    private fun JsonObject.string(key: String): String? = prim(key)?.contentOrNull
    private fun JsonObject.long(key: String): Long? = prim(key)?.longOrNull
        ?: prim(key)?.doubleOrNull?.toLong()
    private fun JsonObject.bool(key: String): Boolean? = prim(key)?.booleanOrNull
    private fun JsonObject.array(key: String): JsonArray? = this[key] as? JsonArray
}
