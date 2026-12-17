package cn.edu.haust.campusassistant.feature.study

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import java.util.concurrent.ConcurrentHashMap

internal class ChaoxingProgressLoader(
    private val now: () -> Long = System::currentTimeMillis,
    /** 原仓 localStorage 持久化（chaoxing.ts:963-1011）：读/写/删 pEnc 缓存。 */
    private val loadPersisted: (suspend () -> Map<String, Pair<String, Long>>)? = null,
    private val savePersisted: (suspend (String, String, String, Long) -> Unit)? = null,
    private val removePersisted: (suspend (String, String) -> Unit)? = null,
    private val clearPersisted: (suspend () -> Unit)? = null,
) {
    private data class CachedPenc(val value: String, val savedAt: Long)

    private val cache = ConcurrentHashMap<Pair<String, String>, CachedPenc>()
    private var hydrated = false

    fun clear() {
        cache.clear()
        hydrated = false
    }

    private suspend fun hydrate() {
        if (hydrated) return
        hydrated = true
        val persisted = runCatching { loadPersisted?.invoke() }.getOrNull() ?: return
        for ((key, value) in persisted) {
            val parts = key.split(':', limit = 2)
            if (parts.size == 2 && value.first.isNotEmpty()) {
                cache.putIfAbsent(parts[0] to parts[1], CachedPenc(value.first, value.second))
            }
        }
    }

    suspend fun load(
        course: ChaoxingCourse,
        get: suspend (url: String, referer: String?) -> String,
    ): ChaoxingCourseProgress {
        val key = course.courseId to course.clazzId
        val url = ChaoxingParser.progressIndexUrl(course, includeStuenc = false)
        hydrate()
        val cached = cache[key]?.takeIf { now() - it.savedAt < PENC_TTL_MS }

        suspend fun readPage(): ChaoxingParser.ProgressPage {
            val page = ChaoxingParser.parseProgressPage(get(ChaoxingParser.progressIndexUrl(course), null))
            if (page.pEnc.isNotEmpty()) {
                val stamp = now()
                cache[key] = CachedPenc(page.pEnc, stamp)
                runCatching { savePersisted?.invoke(course.courseId, course.clazzId, page.pEnc, stamp) }
            }
            return page
        }

        suspend fun readJob(pEnc: String): ChaoxingCourseProgress {
            currentCoroutineContext().ensureActive()
            val raw = get(ChaoxingParser.progressJobUrl(course, pEnc), url)
            return ChaoxingParser.normalizeProgress(course, url, ChaoxingParser.parseJobCounts(raw))
        }

        var pEnc = course.pEnc.ifEmpty { cached?.value.orEmpty() }
        if (pEnc.isEmpty()) {
            val page = readPage()
            page.counts?.let { return ChaoxingParser.normalizeProgress(course, url, it) }
            pEnc = page.pEnc.ifEmpty { throw ChaoxingParseException("缺少任务点数量或 pEnc") }
        }

        try {
            return readJob(pEnc)
        } catch (error: Exception) {
            if (course.pEnc.isNotEmpty() || cached == null || error is CancellationException ||
                error is ChaoxingAuthException || error is ChaoxingRiskException) throw error
            cache.remove(key, cached)
            runCatching { removePersisted?.invoke(course.courseId, course.clazzId) }
            currentCoroutineContext().ensureActive()
            val page = readPage()
            page.counts?.let { return ChaoxingParser.normalizeProgress(course, url, it) }
            return readJob(page.pEnc.ifEmpty { throw error })
        }
    }

    private companion object {
        const val PENC_TTL_MS = 6 * 60 * 60 * 1_000L
    }
}
