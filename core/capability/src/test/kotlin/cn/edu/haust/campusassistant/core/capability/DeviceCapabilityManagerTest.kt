package cn.edu.haust.campusassistant.core.capability

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** 可伪造的探针，用来在 JVM 上模拟各 API level */
private class FakeProbe(
    override val sdkInt: Int,
    private val features: Set<String> = emptySet(),
    private val permissions: Set<String> = emptySet(),
    private val reducedMotion: Boolean = false,
    private val promotedAllowed: Boolean = false,
) : PlatformProbe {
    override fun hasSystemFeature(feature: String) = feature in features
    override fun hasPermission(permission: String) = permission in permissions
    override fun isReducedMotion() = reducedMotion
    override fun canPostPromotedNotifications() = promotedAllowed
}

/**
 * 能力检测的三层判定回归测试（契约 §10）。
 *
 * 重点验证「版本够了但厂商没实现」这一档 —— 这是最容易写出错误乐观判断的地方。
 */
class DeviceCapabilityManagerTest {

    private fun mgr(sdk: Int, features: Set<String> = emptySet(), perms: Set<String> = emptySet()) =
        DeviceCapabilityManager(FakeProbe(sdk, features, perms))

    // ---------- Live Updates ----------
    @Test
    fun `liveUpdates unavailable on api 35`() {
        val c = mgr(35).liveUpdates()
        assertFalse(c.available)
        assertTrue(c.fallback.isNotBlank())
    }

    @Test
    fun `feature alone cannot grant promoted notifications`() {
        val c = mgr(36, features = setOf("android.software.live_updates")).liveUpdates()
        assertFalse(c.available)
        assertTrue(c.fallback.isNotBlank())
    }

    @Test
    fun `liveUpdates unavailable on api 36 when vendor lacks feature`() {
        // 这是关键用例：系统版本够了，但国内 ROM 没实现 → 必须判为不可用
        val c = mgr(36).liveUpdates()
        assertFalse("API 36 但缺 feature 时不应判为可用", c.available)
    }

    @Test
    fun `liveUpdates available on api 36 when promoted notifications are allowed`() {
        // X-1 回归：参考端用 NotificationManager.canPostPromotedNotifications() 作为真实授权态；
        // 不依赖不存在的 `android.software.live_updates` feature 字符串。
        val allowed = DeviceCapabilityManager(FakeProbe(36, promotedAllowed = true)).liveUpdates()
        assertTrue(allowed.available)
        val denied = DeviceCapabilityManager(FakeProbe(36, promotedAllowed = false)).liveUpdates()
        assertFalse(denied.available)
        assertTrue(mgr(36).supportsPromotedCapsule())
        assertFalse(mgr(35).supportsPromotedCapsule())
    }

    @Test
    fun `liveUpdates stays unavailable below api 36 even when promoted flag is set`() {
        val c = DeviceCapabilityManager(FakeProbe(35, promotedAllowed = true)).liveUpdates()
        assertFalse(c.available)
    }

    // ---------- 动态取色与毛玻璃 ----------
    @Test
    fun `dynamicColor boundary at 31`() {
        assertFalse(mgr(30).dynamicColor().available)
        assertTrue(mgr(31).dynamicColor().available)
    }

    @Test
    fun `backdropBlur boundary at 31`() {
        assertFalse(mgr(30).backdropBlur().available)
        assertTrue(mgr(31).backdropBlur().available)
    }

    @Test
    fun `agslRefraction boundary at 33`() {
        assertFalse(mgr(32).agslRefraction().available)
        assertTrue(mgr(33).agslRefraction().available)
    }

    // ---------- Predictive Back ----------
    @Test
    fun `predictiveBack boundary at 33`() {
        assertFalse(mgr(32).predictiveBack().available)
        assertTrue(mgr(33).predictiveBack().available)
    }

    // ---------- 通知权限 ----------
    @Test
    fun `notifications on api 32 need no runtime permission`() {
        // API 33 之前通知权限是安装时授予
        assertTrue(mgr(32).notifications().available)
    }

    @Test
    fun `notifications on api 33 require permission`() {
        assertFalse(mgr(33).notifications().available)
        val granted = mgr(33, perms = setOf("android.permission.POST_NOTIFICATIONS"))
        assertTrue(granted.notifications().available)
    }

    // ---------- 前台服务类型重载 ----------
    @Test
    fun `typed foreground service boundary at 34`() {
        // #05 回归：三参 startForeground + SPECIAL_USE 需要 API 34；API 26–33 必须走两参，
        // 否则 API 26–28 抛 NoSuchMethodError（catch(Exception) 捕不到 Error → 崩溃）。
        assertFalse(mgr(33).typedForegroundService().available)
        assertTrue(mgr(34).typedForegroundService().available)
        assertTrue(mgr(26).typedForegroundService().fallback.isNotBlank())
    }

    // ---------- 每项能力都必须声明五要素 ----------
    @Test
    fun `every capability declares fallback and vendorDiff`() {
        val m = mgr(36, features = setOf("android.software.live_updates"))
        val all = listOf(
            m.liveUpdates(), m.progressNotification(), m.dynamicColor(),
            m.backdropBlur(), m.agslRefraction(),
            m.predictiveBack(), m.photoPicker(), m.widgets(), m.notifications(),
            m.typedForegroundService(),
        )
        all.forEach {
            assertTrue("${it.id} 缺 fallback", it.fallback.isNotBlank())
            assertTrue("${it.id} 缺 vendorDiff", it.vendorDiff.isNotBlank())
            assertTrue("${it.id} minApi 非法", it.minApi > 0)
        }
    }

    // ---------- 无障碍 ----------
    @Test
    fun `reduced motion is reported`() {
        assertTrue(DeviceCapabilityManager(FakeProbe(33, reducedMotion = true)).reducedMotion())
        assertFalse(DeviceCapabilityManager(FakeProbe(33)).reducedMotion())
    }

    // ---------- 厂商适配 ----------
    @Test
    fun `oem adapter flags domestic roms`() {
        assertTrue(OemAdapter("Xiaomi", "Redmi").profile().aggressiveBackgroundKill)
        assertTrue(OemAdapter("HUAWEI", "HONOR").profile().aggressiveBackgroundKill)
        assertFalse(OemAdapter("Google", "Pixel").profile().aggressiveBackgroundKill)
    }
}
