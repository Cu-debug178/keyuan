package cn.edu.haust.campusassistant.ui.screen

import cn.edu.haust.campusassistant.core.network.CampusAuthDiag
import okhttp3.HttpUrl.Companion.toHttpUrl
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant
import java.time.ZoneOffset

class DiagnosticReportTest {
    @Test fun reportsOnlyTheRecentFortyEntriesAndBuildsAnEditableIssue() {
        val now = Instant.parse("2026-12-15T06:45:00Z")
        val entries = (1..42).map { index ->
            CampusAuthDiag.Event(now.toEpochMilli(), "fixture_$index", "test.example", "/fixture", outcome = "ok")
        }
        val report = DiagnosticReport.build(entries, "0.3.6", "16", true, true, false, now, ZoneOffset.UTC)
        assertTrue(report.contains("共 42 条，展示最近 40 条"))
        assertFalse(report.contains("stage=fixture_1 host="))
        assertTrue(report.contains("[12-15 06:45:00] [INF] [auth] stage=fixture_42"))
        assertTrue(report.contains("教务=已登录，学习通=未登录"))

        val issue = DiagnosticReport.issueUrl(report).toHttpUrl()
        assertEquals("github.com", issue.host)
        assertEquals("/asweopqvcbmbko-cmyk/kexiaomiao/issues/new", issue.encodedPath)
        assertTrue(issue.queryParameter("title").orEmpty().startsWith("[Bug]"))
        assertTrue(issue.queryParameter("body").orEmpty().contains("已截断"))
    }
}
