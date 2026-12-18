package cn.edu.haust.campusassistant.feature.study

import cn.edu.haust.campusassistant.core.network.CampusHttpResponse
import cn.edu.haust.campusassistant.core.network.SchoolVerifyResult

internal enum class EamsResponseKind { TABLE, SESSION_REQUIRED, UNUSABLE }

internal data class EamsTableRequest(
    val response: CampusHttpResponse?,
    val session: SchoolVerifyResult? = null,
    val entryWeek: Int = 0,
)

/** Follows the reference fast-path policy. A login redirect goes to verification before the browser fallback. */
internal suspend fun loadEamsWithRecovery(
    http: suspend () -> CampusHttpResponse?,
    browser: suspend () -> CampusHttpResponse?,
    verify: suspend (CampusHttpResponse) -> SchoolVerifyResult?,
    classify: (CampusHttpResponse?) -> EamsResponseKind,
    verifiedSession: SchoolVerifyResult? = null,
): EamsTableRequest {
    var session = verifiedSession
    val direct = http()
    when (classify(direct)) {
        EamsResponseKind.TABLE -> return EamsTableRequest(direct, session)
        EamsResponseKind.SESSION_REQUIRED -> {
            session = session ?: verify(requireNotNull(direct))
            if (session?.verified != true) return EamsTableRequest(direct, session)
            val retried = http()
            if (classify(retried) == EamsResponseKind.TABLE) return EamsTableRequest(retried, session)
            return EamsTableRequest(browser() ?: retried ?: direct, session)
        }
        EamsResponseKind.UNUSABLE -> {
            val fallback = browser()
            if (classify(fallback) != EamsResponseKind.SESSION_REQUIRED) {
                return EamsTableRequest(fallback ?: direct, session)
            }
            session = session ?: verify(requireNotNull(fallback))
            return EamsTableRequest(
                if (session?.verified == true) browser() ?: fallback else fallback,
                session,
            )
        }
    }
}
