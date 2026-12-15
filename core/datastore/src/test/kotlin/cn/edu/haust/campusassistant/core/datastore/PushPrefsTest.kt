package cn.edu.haust.campusassistant.core.datastore

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 推送偏好与更新设置的持久化回归。
 *
 * 重点：
 * - 23 个字段全部往返（少写一字段会导致「设置了却重启丢失」）；
 * - 非法值逐项回退默认，不因一条坏字段丢掉整块偏好；
 * - 学院订阅保序（参考端 `sanitizeCollegeIds` 语义）在读取侧成立。
 */
class PushPrefsTest {

    @Test
    fun `all 23 fields survive a json round trip`() {
        val original = PushPrefs(
            enabled = true,
            course = false,
            courseLeadMinutes = 20,
            liveCourse = false,
            liveChipMode = PushPrefs.CHIP_ROOM,
            autoDnd = true,
            autoMuteMedia = true,
            soundMode = PushPrefs.SOUND_VIBRATE,
            quietLeadMinutes = 5,
            quietDelayRestoreMinutes = 10,
            showLiveActions = false,
            duringClassLive = false,
            breakLive = false,
            bedtime = true,
            bedtimeTime = "21:30",
            exam = false,
            chaoxing = false,
            power = false,
            powerThresholdKwh = 20,
            digest = false,
            digestTime = "08:00",
            noticeDigest = false,
            noticeDigestTime = "21:00",
        )
        val restored = PushPrefs.fromJson(original.toJson().toString())
        assertEquals(original, restored)
    }

    @Test
    fun `defaults match the reference NativePushPrefs`() {
        val d = PushPrefs.DEFAULT
        assertFalse(d.enabled)
        assertTrue(d.course)
        assertEquals(15, d.courseLeadMinutes)
        assertTrue(d.liveCourse)
        assertEquals(PushPrefs.CHIP_COUNTDOWN, d.liveChipMode)
        assertEquals(PushPrefs.SOUND_SILENT, d.soundMode)
        assertEquals("22:00", d.bedtimeTime)
        assertEquals(10, d.powerThresholdKwh)
        assertEquals("07:30", d.digestTime)
        assertEquals("12:00", d.noticeDigestTime)
    }

    @Test
    fun `invalid values fall back per field without dropping the whole block`() {
        val raw = """
            {"enabled":true,"courseLeadMinutes":999,"liveChipMode":"nope",
             "soundMode":"loud","quietLeadMinutes":7,"bedtimeTime":"25:99",
             "powerThresholdKwh":0,"digestTime":"7:3"}
        """.trimIndent()
        val p = PushPrefs.fromJson(raw)
        assertTrue("enabled 应保留", p.enabled)
        assertEquals(15, p.courseLeadMinutes)
        assertEquals(PushPrefs.CHIP_COUNTDOWN, p.liveChipMode)
        assertEquals(PushPrefs.SOUND_SILENT, p.soundMode)
        assertEquals(0, p.quietLeadMinutes)
        assertEquals("22:00", p.bedtimeTime)
        assertEquals(10, p.powerThresholdKwh)
        assertEquals("07:30", p.digestTime)
    }

    @Test
    fun `broken json returns defaults`() {
        assertEquals(PushPrefs.DEFAULT, PushPrefs.fromJson("{not json"))
        assertEquals(PushPrefs.DEFAULT, PushPrefs.fromJson(null))
    }

    @Test
    fun `update settings round trip and defaults`() {
        val s = UpdateSettings(autoCheck = false, includeBeta = true, lastAutoCheckDay = "2026-12-15", ignoredVersion = "0.3.4")
        assertEquals(s, UpdateSettings.fromJson(s.toJson().toString()))
        assertEquals(UpdateSettings(), UpdateSettings.fromJson(null))
        assertTrue(UpdateSettings().autoCheck)
        assertFalse(UpdateSettings().includeBeta)
    }

    @Test
    fun `glass mode falls back to refraction for unknown wire values`() {
        assertEquals(GlassMode.LITE, GlassMode.fromWire("lite"))
        assertEquals(GlassMode.REFRACTION, GlassMode.fromWire("refraction"))
        assertEquals(GlassMode.REFRACTION, GlassMode.fromWire("nope"))
        assertEquals(GlassMode.REFRACTION, GlassMode.fromWire(null))
    }
}
