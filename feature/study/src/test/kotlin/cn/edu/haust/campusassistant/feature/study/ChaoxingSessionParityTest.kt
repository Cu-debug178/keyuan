package cn.edu.haust.campusassistant.feature.study

import cn.edu.haust.campusassistant.core.network.CampusHttpResponse
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class ChaoxingSessionParityTest {
    private val course = ChaoxingCourse("100", "200", "课程", cpi = "300", enc = "student-enc")
    private val jobResult = """{"status":true,"data":{"job":3,"publishJobNum":5}}"""

    @Test
    fun validEmptyCourseListDiffersFromMalformedCourseChannelsAndExpiredSession() {
        assertEquals(emptyList<ChaoxingCourse>(), ChaoxingParser.readCourseList("""{"channelList":[]}"""))
        assertThrows(ChaoxingParseException::class.java) {
            ChaoxingParser.readCourseList("""{"channelList":[{"cataid":"100000002"}]}""")
        }
        assertThrows(ChaoxingAuthException::class.java) {
            ChaoxingParser.readCourseList("""{"message":"请重新登录"}""")
        }
    }

    @Test
    fun verificationAcceptsReadableSectionUnlessAuthFailureIsConfirmed() {
        val recognized = ChaoxingSignInPage.RECOGNIZED
        val auth = ChaoxingSignInPage.AUTH_REQUIRED
        val unavailable = ChaoxingSignInPage.UNAVAILABLE
        assertTrue(chaoxingSignInAccepted(recognized, auth, unavailable))
        assertTrue(chaoxingSignInAccepted(unavailable, auth, recognized))
        assertFalse(chaoxingSignInAccepted(recognized, auth, auth))
        assertFalse(chaoxingSignInAccepted(auth, recognized, recognized))
        assertFalse(chaoxingSignInAccepted(unavailable, unavailable, unavailable))
    }

    @Test
    fun riskRedirectAndUnexpectedOriginRemainDistinct() {
        val request = ChaoxingParser.COURSES_JSON_FAST_URL
        assertThrows(ChaoxingRiskException::class.java) {
            StudyRepository.readChaoxingText(request, CampusHttpResponse(429, request, ""))
        }
        assertThrows(ChaoxingAuthException::class.java) {
            StudyRepository.readChaoxingText(request, CampusHttpResponse(302, request, ""))
        }
        assertThrows(IllegalStateException::class.java) {
            StudyRepository.readChaoxingText(request, CampusHttpResponse(200, ChaoxingParser.EXAM_TABLE_URL, ""))
        }
    }

    @Test
    fun coursePencSkipsIndexAndPublishedUrlOmitsStudentAccessToken() = runBlocking {
        val loader = ChaoxingProgressLoader()
        val calls = mutableListOf<Pair<String, String?>>()
        val progress = loader.load(course.copy(pEnc = "course-penc")) { url, referer ->
            calls += url to referer
            jobResult
        }
        assertEquals(60, progress.percent)
        assertFalse(progress.url.contains("stuenc"))
        assertEquals(listOf(ChaoxingParser.progressJobUrl(course, "course-penc") to progress.url), calls)
    }

    @Test
    fun staleCachedPencRetriesIndexOnceButAuthFailureDoesNot() = runBlocking {
        val loader = ChaoxingProgressLoader()
        val calls = mutableListOf<String>()
        val index = ChaoxingParser.progressIndexUrl(course)
        val oldJob = ChaoxingParser.progressJobUrl(course, "old")
        val newJob = ChaoxingParser.progressJobUrl(course, "new")
        loader.load(course) { url, _ -> if (url == index) "<input name=pEnc value=old>" else jobResult }

        try {
            loader.load(course) { url, _ ->
                calls += url
                throw ChaoxingAuthException()
            }
            throw AssertionError("Expected an expired session")
        } catch (_: ChaoxingAuthException) {
            assertEquals(listOf(oldJob), calls)
        }

        calls.clear()
        loader.load(course) { url, _ ->
            calls += url
            when (url) {
                index -> "<input name=pEnc value=new>"
                oldJob -> """{"status":false}"""
                newJob -> jobResult
                else -> throw AssertionError("Unexpected URL $url")
            }
        }
        assertEquals(listOf(oldJob, index, newJob), calls)
    }

    @Test
    fun pencCacheHydratesFromPersistenceAndSkipsIndexAcrossInstances() = runBlocking {
        val saved = mutableMapOf<String, Pair<String, Long>>()
        var clock = 1_000_000L
        fun loader() = ChaoxingProgressLoader(
            now = { clock },
            loadPersisted = { saved.toMap() },
            savePersisted = { courseId, clazzId, pEnc, at -> saved["$courseId:$clazzId"] = pEnc to at },
            removePersisted = { courseId, clazzId -> saved.remove("$courseId:$clazzId") },
        )
        var calls = 0
        loader().load(course) { url, _ ->
            calls++
            if (url == ChaoxingParser.progressIndexUrl(course)) "<input name=pEnc value=persisted>" else jobResult
        }
        assertEquals("persisted", saved["100:200"]?.first)
        val callsAfterFirst = calls
        val progress = loader().load(course) { url, _ ->
            if (url == ChaoxingParser.progressJobUrl(course, "persisted")) jobResult
            else throw AssertionError("hydrated cache must skip index, got $url")
        }
        assertEquals(60, progress.percent)
        assertTrue(callsAfterFirst >= 1)
        assertTrue(callsAfterFirst == 2)
        // 超过 6 小时 TTL 后持久化值不再使用，重新读 index。
        clock += 6 * 60 * 60 * 1_000L + 1
        var rereadIndex = false
        loader().load(course) { url, _ ->
            if (url == ChaoxingParser.progressIndexUrl(course)) {
                rereadIndex = true
                "<input name=pEnc value=fresh2>"
            } else if (url == ChaoxingParser.progressJobUrl(course, "fresh2")) jobResult
            else throw AssertionError("unexpected $url")
        }
        assertTrue(rereadIndex)
    }

    @Test
    fun recoveryInfoCarriesOptionalRetryAtForCooldownBanner() {
        val r = ChaoxingRecoveryInfo(state = "retryable", message = "冷却", retryAt = 123456789L)
        assertEquals("retryable", r.state)
        assertEquals(123456789L, r.retryAt)
        assertEquals(null, ChaoxingRecoveryInfo(state = "manual_required").retryAt)
    }
}
