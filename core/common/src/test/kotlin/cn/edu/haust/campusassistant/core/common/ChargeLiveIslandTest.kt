package cn.edu.haust.campusassistant.core.common

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 充电灵动岛纯函数测试 —— 对齐 `charge-live-island.ts`（v0.3.5）与
 * 原生 `ChargeLiveIslandController` 的胶囊 / 引导口径。
 */
class ChargeLiveIslandTest {

    private val target = ChargeLiveIsland.Target(
        provider = "zzsx",
        stationName = "河科大开元校区乾园8",
        displayName = "乾园8号楼",
        stationId = "A",
        connectorId = "01",
        status = "CHARGING",
        elapsedMinutes = 125,
    )

    // ── 同一性：严格区分 0 / 00、1 / 01 ─────────────────────────────────

    @Test
    fun `isSameTarget distinguishes leading zeros`() {
        val zero = ChargeLiveIsland.Key("zzsx", "A", "0")
        val doubleZero = ChargeLiveIsland.Key("zzsx", "A", "00")
        val one = ChargeLiveIsland.Key("zzsx", "A", "1")
        val zeroOne = ChargeLiveIsland.Key("zzsx", "A", "01")
        assertTrue(ChargeLiveIsland.isSameTarget(zero, zero))
        assertFalse(ChargeLiveIsland.isSameTarget(zero, doubleZero))
        assertFalse(ChargeLiveIsland.isSameTarget(one, zeroOne))
        assertFalse(ChargeLiveIsland.isSameTarget(zero, zeroOne))
        assertFalse(ChargeLiveIsland.isSameTarget(one, zero))
    }

    @Test
    fun `isSameTarget trims but rejects empty connector`() {
        assertTrue(
            ChargeLiveIsland.isSameTarget(
                ChargeLiveIsland.Key(" zzsx ", "A ", " 01 "),
                ChargeLiveIsland.Key("zzsx", "A", "01"),
            ),
        )
        assertFalse(
            ChargeLiveIsland.isSameTarget(
                ChargeLiveIsland.Key("zzsx", "A", "  "),
                ChargeLiveIsland.Key("zzsx", "A", "  "),
            ),
        )
        assertFalse(ChargeLiveIsland.isSameTarget(null, target.key))
        assertFalse(ChargeLiveIsland.isSameTarget(target.key, null))
    }

    @Test
    fun `target key reflects fields`() {
        assertEquals(ChargeLiveIsland.Key("zzsx", "A", "01"), target.key)
    }

    // ── 胶囊文案 ────────────────────────────────────────────────────────

    @Test
    fun `chip charging variants`() {
        assertEquals("充电中", ChargeLiveIsland.chip("CHARGING", null))
        assertEquals("充电中", ChargeLiveIsland.chip("charging", -5))
        assertEquals("超12h", ChargeLiveIsland.chip("CHARGING", 721))
        assertEquals("充0分", ChargeLiveIsland.chip("CHARGING", 0))
        assertEquals("充59分", ChargeLiveIsland.chip("CHARGING", 59))
        assertEquals("充1h", ChargeLiveIsland.chip("CHARGING", 60))
        assertEquals("充1h1m", ChargeLiveIsland.chip("CHARGING", 61))
        assertEquals("充2h5m", ChargeLiveIsland.chip("CHARGING", 125))
        assertEquals("充12h", ChargeLiveIsland.chip("CHARGING", 720))
        assertEquals("充10h59m", ChargeLiveIsland.chip("CHARGING", 659))
        // 11h59m 正好 7 字符（充11h59m 是 7 个字符），不触发降级
        assertEquals("充11h59m", ChargeLiveIsland.chip("CHARGING", 719))
    }

    @Test
    fun `chip non-charging statuses`() {
        assertEquals("已空闲", ChargeLiveIsland.chip("AVAILABLE", null))
        assertEquals("故障", ChargeLiveIsland.chip("fault", null))
        assertEquals("离线", ChargeLiveIsland.chip("OFFLINE", null))
        assertEquals("盯口中", ChargeLiveIsland.chip("UNKNOWN", null))
        assertEquals("盯口中", ChargeLiveIsland.chip(null, null))
        assertEquals("盯口中", ChargeLiveIsland.chip("", 12))
    }

    @Test
    fun `chip never exceeds seven chars`() {
        for (m in 0..900) {
            val text = ChargeLiveIsland.chip("CHARGING", m)
            assertTrue("m=$m text=$text", text.length <= 7)
        }
    }

    // ── 摘要 ────────────────────────────────────────────────────────────

    @Test
    fun `summary formats display name port and chip`() {
        assertEquals("乾园8号楼 · 01 号口（充2h5m）", ChargeLiveIsland.summary(target))
        assertEquals("", ChargeLiveIsland.summary(null))
    }

    // ── 已充时长随时钟走（#06 / F-6 回归）──────────────────────────────

    @Test
    fun `elapsed advances from last sync anchor`() {
        val t = target.copy(elapsedMinutes = 125, lastSyncAtMs = 1_000_000L, startedWatchAtMs = 900_000L)
        assertEquals(125, ChargeLiveIsland.elapsedAt(t, 1_000_000L))
        // 10 分钟后再算：125 + 10
        assertEquals(135, ChargeLiveIsland.elapsedAt(t, 1_000_000L + 10 * 60_000L))
        // 跨过 12 小时封顶仍照实返回（胶囊负责显示「超12h」）
        assertEquals(125 + 13 * 60, ChargeLiveIsland.elapsedAt(t, 1_000_000L + 13 * 60 * 60_000L))
    }

    @Test
    fun `elapsed falls back to watch start when sync anchor missing`() {
        val t = target.copy(elapsedMinutes = 30, lastSyncAtMs = 0L, startedWatchAtMs = 500_000L)
        assertEquals(40, ChargeLiveIsland.elapsedAt(t, 500_000L + 10 * 60_000L))
    }

    @Test
    fun `elapsed never drifts for non charging or unknown duration`() {
        assertEquals(125, ChargeLiveIsland.elapsedAt(target.copy(status = "AVAILABLE"), 99_999_999L))
        assertEquals(null, ChargeLiveIsland.elapsedAt(target.copy(elapsedMinutes = null), 99_999_999L))
        assertEquals(null, ChargeLiveIsland.elapsedAt(null, 0L))
        // 时钟回拨（now < anchor）保持 base，不出现负数时长
        assertEquals(125, ChargeLiveIsland.elapsedAt(target.copy(lastSyncAtMs = 2_000_000L), 1_000_000L))
    }

    @Test
    fun `elapsed derives from RFC3339 charging start when the backend omits minutes`() {
        val start = "2026-12-14T14:00:00+08:00"
        val epoch = java.time.Instant.parse(start).toEpochMilli()
        val t = target.copy(elapsedMinutes = null, chargingSince = start)
        assertEquals(0, ChargeLiveIsland.elapsedAt(t, epoch - 60_000L))
        assertEquals(125, ChargeLiveIsland.elapsedAt(t, epoch + 125 * 60_000L))
        assertEquals(null, ChargeLiveIsland.elapsedAt(t.copy(chargingSince = "unknown"), epoch))
        assertEquals(null, ChargeLiveIsland.elapsedAt(t.copy(status = "OFFLINE"), epoch))
        assertEquals(30, ChargeLiveIsland.elapsedAt(t.copy(elapsedMinutes = 30), epoch))
    }

    @Test
    fun `summary with now keeps chip live and progress follows`() {
        val t = target.copy(elapsedMinutes = 719, lastSyncAtMs = 1_000_000L, startedWatchAtMs = 1_000_000L)
        // 719 + 2 = 721 → 超12h
        assertEquals("乾园8号楼 · 01 号口（超12h）", ChargeLiveIsland.summary(t, 1_000_000L + 2 * 60_000L))
        // 125 + 0 → 17%
        assertEquals(17, ChargeLiveIsland.notifyProgress(target.copy(lastSyncAtMs = 1_000_000L), 1_000_000L))
        // 125 + 600 分钟（10h）→ 725 分钟 → 封顶 100%
        assertEquals(100, ChargeLiveIsland.notifyProgress(target.copy(lastSyncAtMs = 1_000_000L), 1_000_000L + 600 * 60_000L))
    }

    @Test
    fun `summary falls back to stationName and pinLabel keeps raw id`() {
        val t = target.copy(displayName = "", connectorId = "0", status = "AVAILABLE", elapsedMinutes = null)
        assertEquals("河科大开元校区乾园8 · 0 号口（已空闲）", ChargeLiveIsland.summary(t))
    }

    // ── 订阅后引导 ──────────────────────────────────────────────────────

    @Test
    fun `post subscribe guide prefers live island on charging port`() {
        val status = ChargeLiveIsland.Status(supported = true)
        assertEquals(
            ChargeLiveIsland.Guide.SUBSCRIBE_PORT,
            ChargeLiveIsland.resolvePostSubscribeGuide(status, "port", "CHARGING", false),
        )
        // 已在监控该口 → 不重复引导开实况，转去看后台轮询
        assertEquals(
            ChargeLiveIsland.Guide.SUBSCRIBE_BG,
            ChargeLiveIsland.resolvePostSubscribeGuide(status, "port", "CHARGING", true),
        )
        // 非充电口 → 走后台轮询
        assertEquals(
            ChargeLiveIsland.Guide.SUBSCRIBE_BG,
            ChargeLiveIsland.resolvePostSubscribeGuide(status, "port", "AVAILABLE", false),
        )
        // 站点订阅 → 后台轮询
        assertEquals(
            ChargeLiveIsland.Guide.SUBSCRIBE_BG,
            ChargeLiveIsland.resolvePostSubscribeGuide(status, "station", null, false),
        )
    }

    @Test
    fun `post subscribe guide returns null when everything ready or unsupported`() {
        val ready = ChargeLiveIsland.Status(
            supported = true,
            notificationsEnabled = true,
            permissionGranted = true,
            backgroundPollEnabled = true,
        )
        assertNull(ChargeLiveIsland.resolvePostSubscribeGuide(ready, "station"))
        assertNull(ChargeLiveIsland.resolvePostSubscribeGuide(ChargeLiveIsland.Status.UNSUPPORTED, "port", "CHARGING"))
        assertNull(ChargeLiveIsland.resolvePostSubscribeGuide(null, "port", "CHARGING"))
    }

    // ── 权限引导 ────────────────────────────────────────────────────────

    @Test
    fun `permission guide checks notif then promoted`() {
        val noNotif = ChargeLiveIsland.Status(supported = true, sdkInt = 36, supportsPromotedCapsule = true)
        assertEquals(
            ChargeLiveIsland.Guide.LIVE_PERMISSION,
            ChargeLiveIsland.resolvePermissionGuide(noNotif),
        )
        val noPromoted = ChargeLiveIsland.Status(
            supported = true,
            sdkInt = 36,
            supportsPromotedCapsule = true,
            notificationsEnabled = true,
            permissionGranted = true,
        )
        assertEquals(
            ChargeLiveIsland.Guide.LIVE_PROMOTED,
            ChargeLiveIsland.resolvePermissionGuide(noPromoted),
        )
        val api35 = noPromoted.copy(sdkInt = 35, supportsPromotedCapsule = false)
        assertNull(ChargeLiveIsland.resolvePermissionGuide(api35))
        assertNull(ChargeLiveIsland.resolvePermissionGuide(noPromoted.copy(promotedAllowed = true)))
        assertNull(ChargeLiveIsland.resolvePermissionGuide(ChargeLiveIsland.Status.UNSUPPORTED))
    }

    @Test
    fun `progress and label helpers`() {
        assertEquals(0, ChargeLiveIsland.notifyProgress(null))
        // 125 / 720 ≈ 17.36 → 17
        assertEquals(17, ChargeLiveIsland.notifyProgress(target))
        assertEquals(100, ChargeLiveIsland.notifyProgress(target.copy(elapsedMinutes = 2682)))
        assertTrue(ChargeLiveIsland.showsProgress(target))
        assertFalse(ChargeLiveIsland.showsProgress(target.copy(status = "AVAILABLE")))
        assertEquals("处理中…", ChargeLiveIsland.liveToggleLabel(null, false, busy = true))
        assertEquals("关闭实况", ChargeLiveIsland.liveToggleLabel(null, true))
        assertEquals("引导开启", ChargeLiveIsland.liveToggleLabel(ChargeLiveIsland.Status(supported = true), false))
        assertEquals(
            "开启实况",
            ChargeLiveIsland.liveToggleLabel(
                ChargeLiveIsland.Status(supported = true, notificationsEnabled = true, permissionGranted = true),
                false,
            ),
        )
    }

    @Test
    fun `live hint covers all branches`() {
        val unsupported = ChargeLiveIsland.Status.UNSUPPORTED
        assertEquals("当前设备不支持充电灵动岛", ChargeLiveIsland.liveHint(unsupported, false))

        val needNotif = ChargeLiveIsland.Status(supported = true)
        assertEquals(
            "需先开启系统通知权限，才能展示充电灵动岛实况",
            ChargeLiveIsland.liveHint(needNotif, false),
        )

        val needPromoted = ChargeLiveIsland.Status(
            supported = true,
            sdkInt = 36,
            supportsPromotedCapsule = true,
            notificationsEnabled = true,
            permissionGranted = true,
        )
        assertEquals(
            "支持 Android 16 实况胶囊，开启后可前往系统授权状态栏显示",
            ChargeLiveIsland.liveHint(needPromoted, false),
        )
        assertEquals(
            "通知栏实时跟踪中 · 可开启实况胶囊权限在状态栏常驻",
            ChargeLiveIsland.liveHint(needPromoted, true),
        )

        val legacy = needPromoted.copy(sdkInt = 34, supportsPromotedCapsule = false)
        assertEquals(
            "在系统通知栏常驻跟踪当前插口时长，变空闲后自动提醒",
            ChargeLiveIsland.liveHint(legacy, false),
        )
        assertEquals(
            "状态栏与通知栏实时更新时长，空闲后自动提醒并关闭",
            ChargeLiveIsland.liveHint(legacy, true),
        )

        val promoted = needPromoted.copy(promotedAllowed = true)
        assertEquals(
            "支持 Android 16 实况胶囊，每 5 分钟检查并在变空闲后提醒",
            ChargeLiveIsland.liveHint(promoted, false),
        )
    }
}
