package cn.edu.haust.campusassistant.core.datastore

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull
import kotlinx.serialization.json.put

/**
 * 学习通下载历史条目 —— 对齐参考端 `chaoxing.ts:133-142` 的 `ChaoxingDownloadRecord`。
 *
 * 放在 `:core:datastore` 而不是 `:feature:study`：下载历史要落 DataStore，
 * 而 datastore 不能反向依赖 feature。模型只是纯数据，没有副作用。
 */
data class ChaoxingDownloadRecord(
    val id: String,
    val fileName: String,
    val courseName: String = "",
    val size: Long = 0L,
    val uri: String,
    val mimeType: String = "",
    val path: String = "",
    val savedAt: Long = 0L,
) {
    fun toJson(): JsonObject = buildJsonObject {
        put("id", id)
        put("fileName", fileName)
        put("courseName", courseName)
        put("size", size)
        put("uri", uri)
        put("mimeType", mimeType)
        put("path", path)
        put("savedAt", savedAt)
    }
}

/** 下载历史上限（`chaoxing.ts:213` 的 `MAX_DOWNLOAD_HISTORY = 50`）。 */
const val CHAOXING_DOWNLOAD_HISTORY_MAX = 50

/**
 * 归一化下载历史：`fileName` 与 `uri` 必填，`id` 缺省 `${uri}:${savedAt}`，
 * 按 `uri` 去重、按 `savedAt` 降序，最多 50 条（`chaoxing.ts:215-236`）。
 */
fun normalizeChaoxingDownloadHistory(records: List<ChaoxingDownloadRecord>, now: Long = System.currentTimeMillis()): List<ChaoxingDownloadRecord> {
    val out = ArrayList<ChaoxingDownloadRecord>(records.size)
    val seenUris = HashSet<String>()
    for (r in records) {
        val fileName = r.fileName.trim()
        val uri = r.uri.trim()
        if (fileName.isEmpty() || uri.isEmpty()) continue
        if (!seenUris.add(uri)) continue
        val savedAt = if (r.savedAt > 0L) r.savedAt else now
        out.add(
            r.copy(
                id = r.id.ifBlank { "$uri:$savedAt" },
                fileName = fileName,
                uri = uri,
                size = r.size.coerceAtLeast(0L),
                savedAt = savedAt,
            ),
        )
    }
    return out.sortedByDescending { it.savedAt }.take(CHAOXING_DOWNLOAD_HISTORY_MAX)
}

/** 解析 DataStore 里的下载历史 JSON（坏数据整块丢弃，不抛出）。 */
fun decodeChaoxingDownloadHistory(raw: String?): List<ChaoxingDownloadRecord> {
    if (raw.isNullOrBlank()) return emptyList()
    return runCatching {
        val arr = Json.parseToJsonElement(raw).jsonArray
        normalizeChaoxingDownloadHistory(
            arr.mapNotNull { el ->
                val o = el as? JsonObject ?: return@mapNotNull null
                val uri = o["uri"]?.jsonPrimitive?.contentOrNull.orEmpty()
                val fileName = o["fileName"]?.jsonPrimitive?.contentOrNull.orEmpty()
                if (uri.isBlank() || fileName.isBlank()) return@mapNotNull null
                ChaoxingDownloadRecord(
                    id = o["id"]?.jsonPrimitive?.contentOrNull.orEmpty(),
                    fileName = fileName,
                    courseName = o["courseName"]?.jsonPrimitive?.contentOrNull.orEmpty(),
                    size = o["size"]?.jsonPrimitive?.longOrNull ?: 0L,
                    uri = uri,
                    mimeType = o["mimeType"]?.jsonPrimitive?.contentOrNull.orEmpty(),
                    path = o["path"]?.jsonPrimitive?.contentOrNull.orEmpty(),
                    savedAt = o["savedAt"]?.jsonPrimitive?.longOrNull ?: 0L,
                )
            },
        )
    }.getOrDefault(emptyList())
}

fun encodeChaoxingDownloadHistory(records: List<ChaoxingDownloadRecord>): String = buildJsonArray {
    normalizeChaoxingDownloadHistory(records).forEach { add(it.toJson()) }
}.toString()

/** 学习通设置视图（`types.ts:70-75`），由 [UserPreferences] 的分散字段拼出。 */
data class ChaoxingSettings(
    val ignoredCourses: Set<String> = emptySet(),
    val autoLoadActivities: Boolean = true,
    val autoLoadProgress: Boolean = true,
    val hideNonTaskActivities: Boolean = true,
)

/** 手动完成待办的 TTL：180 天（`chaoxing.ts:150`）。 */
const val CHAOXING_MANUAL_DONE_TTL_MS: Long = 180L * 24 * 60 * 60 * 1000

/**
 * 手动完成待办剪枝（`chaoxing.ts:170-181`）。
 *
 * 规则：key 非空、时间戳 > 0 且 `now - ts <= 180 天` 才保留。
 * 跨学期复用的旧 key 会在这里自然过期，不会永久隐藏同一门课的新作业。
 */
fun pruneChaoxingManualDone(
    raw: Map<String, Long>,
    now: Long = System.currentTimeMillis(),
): Map<String, Long> {
    val out = LinkedHashMap<String, Long>()
    for ((key, ts) in raw) {
        if (key.isBlank()) continue
        if (ts <= 0L) continue
        if (now - ts > CHAOXING_MANUAL_DONE_TTL_MS) continue
        out[key] = ts
    }
    return out
}

/** 解析手动完成 JSON（`{key: timestamp}`；坏数据整块丢弃）。 */
fun decodeChaoxingManualDone(raw: String?, now: Long = System.currentTimeMillis()): Map<String, Long> {
    if (raw.isNullOrBlank()) return emptyMap()
    return runCatching {
        val o = Json.parseToJsonElement(raw).jsonObject
        pruneChaoxingManualDone(
            o.mapNotNull { (k, v) -> v.jsonPrimitive.longOrNull?.let { k to it } }.toMap(),
            now,
        )
    }.getOrDefault(emptyMap())
}

fun encodeChaoxingManualDone(map: Map<String, Long>, now: Long = System.currentTimeMillis()): String {
    val cleaned = pruneChaoxingManualDone(map, now)
    return buildJsonObject { cleaned.forEach { (k, v) -> put(k, v) } }.toString()
}

/** 旧版本只用 `Set<String>` 记录 key；迁移时统一给「当前时间」，并按 TTL 保留。 */
fun migrateLegacyChaoxingManualDone(keys: Set<String>, now: Long = System.currentTimeMillis()): Map<String, Long> =
    pruneChaoxingManualDone(keys.filter { it.isNotBlank() }.associateWith { now }, now)

/** 从 JSON 数组字符串里读出字符串列表（设置页「忽略清单」旧格式兜底用）。 */
internal fun decodeStringArray(raw: String): List<String> = runCatching {
    (Json.parseToJsonElement(raw) as? JsonArray).orEmpty().mapNotNull { it.jsonPrimitive.contentOrNull }
}.getOrDefault(emptyList())
