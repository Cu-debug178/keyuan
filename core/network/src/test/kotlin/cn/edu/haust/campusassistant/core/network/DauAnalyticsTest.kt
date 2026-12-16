package cn.edu.haust.campusassistant.core.network

import java.util.concurrent.atomic.AtomicInteger
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.*
import org.junit.Test

class DauAnalyticsTest {
    private class Fixture {
        val consent = StatisticsConsent()
        var now = 0L
        var today = "2026-12-15"
        var stored: String? = null
        var succeeds = true
        val calls = mutableListOf<JsonObject>()
        val reporter = DauReporter(consent, DauTransport { body -> calls += body; succeeds },
            "0.3.5", { DauScreen(360, 800) }, { stored }, { stored = it }, { today }, { now })
    }

    @Test fun umamiSendsTheCacheHeaderOnlyWithinTheCurrentConsent() = runBlocking {
        val consent = StatisticsConsent()
        val seen = mutableListOf<String?>()
        val client = OkHttpClient.Builder().addInterceptor { chain ->
            val request = chain.request()
            assertEquals(UMAMI_ENDPOINT, request.url.toString())
            assertNull(request.header("Cookie"))
            assertNull(request.header("Authorization"))
            seen += request.header("x-umami-cache")
            val body = when (seen.size) {
                1 -> """{"cache":"opaque.signature"}"""
                2 -> """{"cache":"invalid\r\nheader"}"""
                else -> """{"cache":17}"""
            }
            Response.Builder().request(request).protocol(Protocol.HTTP_1_1)
                .code(200).message("OK").body(body.toResponseBody()).build()
        }.build()
        val transport = UmamiDauTransport(consent, client)
        val body = dauPayload(AppEventName.TAB_HOME.meta, " V0.3.5-rc.1 ", DauScreen(360, 800))
        assertEquals("v0.3.5-rc.1", body.getValue("payload").jsonObject.getValue("tag").jsonPrimitive.content)

        assertFalse(transport.send(body))
        consent.setEnabled(true)
        repeat(3) { assertTrue(transport.send(body)) }
        consent.setEnabled(false)
        transport.clearCache()
        assertFalse(transport.send(body))
        consent.setEnabled(true)
        assertTrue(transport.send(body))

        assertEquals(listOf(null, "opaque.signature", "opaque.signature", null), seen)
    }

    @Test fun offMeansNoEventsEvenAcrossDailyRetryAndDayChange() = runBlocking {
        val f = Fixture()
        assertFalse(f.reporter.reportDailyActive())
        AppEventName.entries.forEach { assertFalse(f.reporter.track(it)) }
        f.consent.setEnabled(true)
        assertTrue(f.reporter.track(AppEventName.OPEN_FASTCODE))
        f.consent.setEnabled(false)
        f.now += 86_400_000L
        f.today = "2026-12-16"
        assertFalse(f.reporter.reportDailyActive())
        assertFalse(f.reporter.track(AppEventName.TAB_CHARGERS))
        assertEquals(1, f.calls.size)
    }

    @Test fun closingConsentCancelsInFlightAndRejectsAnOldTicketAfterReenable() = runBlocking {
        val gate = StatisticsConsent().apply { setEnabled(true) }
        val started = CompletableDeferred<Unit>()
        val finished = CompletableDeferred<Unit>()
        val old = gate.ticket()!!
        val operation = async {
            gate.whileEnabled(old) {
                started.complete(Unit)
                try { awaitCancellation() } finally { finished.complete(Unit) }
            }
        }
        started.await()
        gate.setEnabled(false)
        finished.await()
        assertNull(operation.await())
        gate.setEnabled(true)
        assertNull(gate.whileEnabled(old) { error("stale operation must not run") })
        assertEquals(42, gate.whileEnabled(gate.ticket()!!) { 42 })
    }

    @Test fun dailyActiveMarksOnlySuccessAndRetriesAfterExactlyOneMinute() = runBlocking {
        val f = Fixture()
        f.consent.setEnabled(true)
        f.succeeds = false
        assertFalse(f.reporter.reportDailyActive())
        assertNull(f.stored)
        f.now = 59_999L
        assertFalse(f.reporter.reportDailyActive())
        assertEquals(1, f.calls.size)
        f.now = 60_000L
        f.succeeds = true
        assertTrue(f.reporter.reportDailyActive())
        assertEquals("2026-12-15", f.stored)
        f.now = 180_000L
        assertFalse(f.reporter.reportDailyActive())
        f.today = "2026-12-16"
        assertTrue(f.reporter.reportDailyActive())
        assertEquals(listOf("/launch", "/launch", "/launch"), f.calls.map { request ->
            request.getValue("payload").jsonObject.getValue("url").jsonPrimitive.content
        })
    }

    @Test fun concurrentDailyPingsShareTheDailyGateAndDoNotSendTwice() = runBlocking {
        val gate = StatisticsConsent().apply { setEnabled(true) }
        val entered = CompletableDeferred<Unit>()
        val release = CompletableDeferred<Unit>()
        val sent = AtomicInteger()
        var day: String? = null
        val reporter = DauReporter(gate, DauTransport {
            sent.incrementAndGet()
            entered.complete(Unit)
            release.await()
            true
        }, "0.3.5", { DauScreen(360, 800) }, { day }, { day = it }, { "2026-12-15" }, { 100L })
        val first = async { reporter.reportDailyActive() }
        entered.await()
        val other = async { reporter.reportDailyActive() }
        release.complete(Unit)
        assertTrue(first.await())
        assertFalse(other.await())
        assertEquals(1, sent.get())
    }

    @Test fun sameEventDeduplicatesForThreeSecondsWithoutAffectingOtherFeatures() = runBlocking {
        val f = Fixture()
        f.consent.setEnabled(true)
        assertTrue(f.reporter.track(AppEventName.HK_PREVIEW))
        f.now = 2_999L
        assertFalse(f.reporter.track(AppEventName.HK_PREVIEW))
        assertTrue(f.reporter.track(AppEventName.OPEN_FASTCODE))
        f.now = 3_000L
        assertTrue(f.reporter.track(AppEventName.HK_PREVIEW))
        assertEquals(3, f.calls.size)
    }

    @Test fun payloadHasOnlyTheAllowedFieldsAndAllEventPathsArePinned() {
        val catalog = mapOf(
            "tab_home" to "/home", "tab_dashboard" to "/dashboard", "tab_resources" to "/resources",
            "tab_chargers" to "/chargers", "tab_profile" to "/profile",
            "open_fastcode" to "/tool/fastcode", "open_classrooms" to "/tool/classrooms", "open_schedule" to "/tool/schedule",
            "open_notices" to "/tool/notices", "open_exam" to "/tool/exam", "open_card" to "/tool/card",
            "hk_preview" to "/resources/preview", "hk_ai" to "/resources/ai", "hk_gpa" to "/resources/gpa",
        )
        assertEquals(catalog, AppEventName.entries.associate { it.wireName to it.meta.path })
        assertNull(AppEventName.parse("login_account"))
        assertEquals("https://cloud.umami.is/api/send", UMAMI_ENDPOINT)
        assertEquals(8000L, DAU_TIMEOUT_MS)
        val raw = dauPayload(AppEventName.HK_AI.meta, "v0.3.5", DauScreen(411, 914))
        assertEquals(setOf("type", "payload"), raw.keys)
        val payload = raw.getValue("payload").jsonObject
        assertEquals(setOf("website", "hostname", "language", "screen", "url", "title", "tag", "name"), payload.keys)
        assertEquals("v0.3.5", payload.getValue("tag").jsonPrimitive.content)
        assertEquals("411x914", payload.getValue("screen").jsonPrimitive.content)
        assertEquals("AI 专区", payload.getValue("name").jsonPrimitive.content)
        val page = dauPayload(AppEventName.TAB_HOME.meta, "unsafe?account=123", DauScreen(0, 0)).getValue("payload").jsonObject
        assertFalse(page.containsKey("name"))
        assertEquals("vunknown", page.getValue("tag").jsonPrimitive.content)
    }

    @Test fun onboardingGateBlocksFirstRunAndReplayWithoutClearingQueueOrDuplicatingLaunch() = runBlocking {
        val gate = StatisticsGate()
        val calls = mutableListOf<JsonObject>()
        var stored: String? = null
        val reporter = DauReporter(
            consent = gate.consent,
            transport = DauTransport { body -> calls += body; true },
            version = "0.3.5",
            screen = { DauScreen(390, 844) },
            lastSentDay = { stored },
            rememberDay = { stored = it },
            today = { "2026-12-15" },
            now = { 1_000L },
        )

        // Preference defaults to enabled on boot, but onboarding has not completed yet.
        assertFalse(gate.setPreferenceEnabled(true))
        assertFalse(gate.isActive)
        assertFalse(gate.claimAppLaunch(visible = true))
        assertFalse(reporter.reportDailyActive())
        assertFalse(reporter.track(AppEventName.TAB_HOME))
        assertTrue(calls.isEmpty())

        // Finishing first onboarding unlocks statistics and claims app_launch once.
        assertTrue(gate.setOnboardingReady(true))
        assertTrue(gate.isActive)
        assertTrue(gate.claimAppLaunch(visible = true))
        assertFalse(gate.claimAppLaunch(visible = true))
        assertTrue(reporter.reportDailyActive())
        assertTrue(reporter.track(AppEventName.TAB_HOME))
        assertEquals(2, calls.size)

        // Replaying onboarding pauses sending without instructing queue clear.
        assertFalse(gate.setOnboardingReady(false))
        assertFalse(gate.isActive)
        assertTrue(gate.isPreferenceEnabled)
        assertFalse(reporter.track(AppEventName.OPEN_FASTCODE))
        assertEquals(2, calls.size)

        // Exiting replay onboarding resumes without duplicating app_launch or same-day DAU.
        assertTrue(gate.setOnboardingReady(true))
        assertFalse(gate.claimAppLaunch(visible = true))
        assertFalse(reporter.reportDailyActive())
        assertTrue(reporter.track(AppEventName.OPEN_FASTCODE))
        assertEquals(3, calls.size)

        // Disabling privacy switch requests queue clear and blocks all future sends.
        assertTrue(gate.setPreferenceEnabled(false))
        assertFalse(gate.isActive)
        assertFalse(reporter.track(AppEventName.TAB_CHARGERS))
        assertFalse(gate.setOnboardingReady(true))
        assertEquals(3, calls.size)
    }

    @Test fun replayOnboardingCancelsInFlightUmamiSend() = runBlocking {
        val gate = StatisticsGate()
        gate.setPreferenceEnabled(true)
        gate.setOnboardingReady(true)
        val started = CompletableDeferred<Unit>()
        val cancelled = CompletableDeferred<Unit>()
        var stored: String? = null
        val reporter = DauReporter(
            consent = gate.consent,
            transport = DauTransport {
                started.complete(Unit)
                try {
                    awaitCancellation()
                } finally {
                    cancelled.complete(Unit)
                }
            },
            version = "0.3.5",
            screen = { DauScreen(390, 844) },
            lastSentDay = { stored },
            rememberDay = { stored = it },
            today = { "2026-12-15" },
            now = { 1_000L },
        )
        val job = async { reporter.reportDailyActive() }
        started.await()
        gate.setOnboardingReady(false)
        cancelled.await()
        assertFalse(job.await())
        assertNull(stored)
    }
}
