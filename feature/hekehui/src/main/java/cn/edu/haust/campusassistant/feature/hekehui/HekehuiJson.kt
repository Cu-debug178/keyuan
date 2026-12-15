package cn.edu.haust.campusassistant.feature.hekehui

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.put

/**
 * 河科汇本地缓存编解码（JSON 文本 ↔ 模型）。
 *
 * 对应参考端 `localStorage` 的 `JSON.stringify` / `JSON.parse` 语义：
 * 收藏是 `string[]`；GPA 是 `GpaCourseEntry[]`；目录保持与远端相同的字段名。
 */
object HekehuiJson {
    private val json = Json { ignoreUnknownKeys = true; isLenient = true }

    fun encodeCatalog(catalog: CampusCatalog): String = buildJsonObject {
        put("schemaVersion", catalog.schemaVersion)
        put("updatedAt", catalog.updatedAt)
        put("featured", buildJsonArray {
            catalog.featured.forEach { f ->
                add(buildJsonObject {
                    put("id", f.id); put("tag", f.tag); put("title", f.title)
                    put("subtitle", f.subtitle); put("targetType", f.targetType)
                    put("targetId", f.targetId); put("accentHint", f.accentHint)
                    put("publishedAt", f.publishedAt)
                })
            }
        })
        put("announcements", buildJsonArray {
            catalog.announcements.forEach { a ->
                add(buildJsonObject {
                    put("id", a.id); put("title", a.title); put("department", a.department)
                    put("category", a.category); put("summary", a.summary)
                    put("content", a.content); put("pinned", a.pinned)
                    put("publishedAt", a.publishedAt); put("sourceUrl", a.sourceUrl)
                })
            }
        })
        put("resources", buildJsonArray {
            catalog.resources.forEach { r ->
                add(buildJsonObject {
                    put("id", r.id); put("title", r.title); put("discipline", r.discipline)
                    put("course", r.course); put("materialType", r.materialType)
                    put("fileType", r.fileType); put("fileSizeBytes", r.fileSizeBytes)
                    put("year", r.year); put("summary", r.summary)
                    put("r2Url", r.r2Url); put("publishedAt", r.publishedAt)
                })
            }
        })
        put("jobs", buildJsonArray {
            catalog.jobs.forEach { j ->
                add(buildJsonObject {
                    put("id", j.id); put("title", j.title); put("company", j.company)
                    put("tier", j.tier); put("isVacationSpecial", j.isVacationSpecial)
                    put("salaryText", j.salaryText); put("settlement", j.settlement)
                    put("location", j.location); put("workTime", j.workTime)
                    put("summary", j.summary); put("requirements", j.requirements)
                    put("contact", j.contact); put("licenseImageUrl", j.licenseImageUrl)
                    put("auditNote", j.auditNote); put("publishedAt", j.publishedAt)
                })
            }
        })
        put("aiNews", buildJsonArray {
            catalog.aiNews.forEach { n ->
                add(buildJsonObject {
                    put("id", n.id); put("title", n.title); put("category", n.category)
                    put("summary", n.summary)
                    put("keyPoints", buildJsonArray { n.keyPoints.forEach { add(JsonPrimitive(it)) } })
                    put("content", n.content); put("sourceName", n.sourceName)
                    put("sourceUrl", n.sourceUrl); put("publishedAt", n.publishedAt)
                })
            }
        })
    }.toString()

    fun encodeStringList(list: List<String>): String =
        buildJsonArray { list.forEach { add(JsonPrimitive(it)) } }.toString()

    fun decodeStringList(raw: String?): List<String> {
        if (raw.isNullOrBlank()) return emptyList()
        val arr = runCatching { json.parseToJsonElement(raw) as? JsonArray }.getOrNull() ?: return emptyList()
        return arr.mapNotNull { (it as? JsonPrimitive)?.takeIf { p -> p.isString }?.content }
    }

    fun encodeGpaCourses(list: List<GpaCourseEntry>): String = buildJsonArray {
        list.forEach { c ->
            add(buildJsonObject {
                put("id", c.id); put("name", c.name)
                put("credits", c.credits); put("score", c.score)
            })
        }
    }.toString()

    /** 解码失败/非数组返回 null（调用方回退默认 3 门课程）。 */
    fun decodeGpaCourses(raw: String?): List<GpaCourseEntry>? {
        if (raw.isNullOrBlank()) return null
        val arr = runCatching { json.parseToJsonElement(raw) as? JsonArray }.getOrNull() ?: return null
        return arr.mapNotNull { el ->
            val o = el as? JsonObject ?: return@mapNotNull null
            val id = (o["id"] as? JsonPrimitive)?.content ?: return@mapNotNull null
            val name = (o["name"] as? JsonPrimitive)?.content ?: return@mapNotNull null
            val credits = (o["credits"] as? JsonPrimitive)?.doubleOrNull ?: return@mapNotNull null
            val score = (o["score"] as? JsonPrimitive)?.doubleOrNull ?: return@mapNotNull null
            GpaCourseEntry(id, name, credits, score)
        }
    }
}
