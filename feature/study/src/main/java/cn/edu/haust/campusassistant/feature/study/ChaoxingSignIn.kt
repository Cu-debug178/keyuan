package cn.edu.haust.campusassistant.feature.study

import cn.edu.haust.campusassistant.core.network.CampusHttpClient
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

internal suspend fun verifyChaoxingSignIn(http: CampusHttpClient): Boolean = withContext(Dispatchers.IO) {
    fun read(url: String, parse: (String, String) -> ChaoxingPageResult<*>): ChaoxingSignInPage = try {
        val response = http.get(url, timeoutMs = 8_000L)
        val html = StudyRepository.readChaoxingText(url, response)
        val result = parse(html, response.finalUrl.ifBlank { url })
        when {
            result.loginRequired -> ChaoxingSignInPage.AUTH_REQUIRED
            result.recognized -> ChaoxingSignInPage.RECOGNIZED
            else -> ChaoxingSignInPage.UNAVAILABLE
        }
    } catch (cancelled: CancellationException) {
        throw cancelled
    } catch (_: ChaoxingAuthException) {
        ChaoxingSignInPage.AUTH_REQUIRED
    } catch (_: Exception) {
        ChaoxingSignInPage.UNAVAILABLE
    }

    val work = read(ChaoxingParser.WORK_URL, ChaoxingParser::parseWorkListHtml)
    if (work == ChaoxingSignInPage.AUTH_REQUIRED) return@withContext false
    val primaryExam = read(ChaoxingParser.EXAM_URL, ChaoxingParser::parseExamListHtml)
    val tableExam = read(ChaoxingParser.EXAM_TABLE_URL, ChaoxingParser::parseExamTableHtml)
    chaoxingSignInAccepted(work, primaryExam, tableExam)
}

internal enum class ChaoxingSignInPage { RECOGNIZED, AUTH_REQUIRED, UNAVAILABLE }

internal fun chaoxingSignInAccepted(
    work: ChaoxingSignInPage,
    primaryExam: ChaoxingSignInPage,
    tableExam: ChaoxingSignInPage,
): Boolean = work != ChaoxingSignInPage.AUTH_REQUIRED &&
    !(primaryExam == ChaoxingSignInPage.AUTH_REQUIRED && tableExam == ChaoxingSignInPage.AUTH_REQUIRED) &&
    ChaoxingSignInPage.RECOGNIZED in listOf(work, primaryExam, tableExam)
