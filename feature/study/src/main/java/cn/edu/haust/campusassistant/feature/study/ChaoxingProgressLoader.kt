package cn.edu.haust.campusassistant.feature.study

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import java.util.concurrent.ConcurrentHashMap

internal class ChaoxingProgressLoader(private val now: () -> Long = System::currentTimeMillis) {
    private data class CachedPenc(val value: String, val savedAt: Long)

    private val cache = ConcurrentHashMap<Pair<String, String>, CachedPenc>()

    fun clear() = cache.clear()

    suspend fun load(
        course: ChaoxingCourse,
        get: suspend (url: String, referer: String?) -> String,
    ): ChaoxingCourseProgress {
        val key = course.courseId to course.clazzId
        val url = ChaoxingParser.progressIndexUrl(course, includeStuenc = false)
        val cached = cache[key]?.takeIf { now() - it.savedAt < PENC_TTL_MS }

        suspend fun readPage(): ChaoxingParser.ProgressPage {
            val page = ChaoxingParser.parseProgressPage(get(ChaoxingParser.progressIndexUrl(course), null))
            if (page.pEnc.isNotEmpty()) cache[key] = CachedPenc(page.pEnc, now())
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
