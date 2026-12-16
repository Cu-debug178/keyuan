package cn.edu.haust.campusassistant.core.capability

import android.content.Context
import android.content.pm.PackageManager
import android.os.Build

/**
 * 设备能力检测 —— 契约 §10。
 *
 * ## 铁律
 * 业务代码**只问能力，不问版本**：
 * ```
 * if (capability.liveUpdates().isAvailable) { ... }   // ✅
 * if (Build.VERSION.SDK_INT >= 36) { ... }            // ❌ 禁止
 * ```
 * 版本判断只允许出现在本文件内部。这由 `NoVersionCheckTest` 守着。
 *
 * ## 三层判定（契约 §10）
 * 1. **版本存在性** —— 系统 API 在这个 API level 上是否存在于 SDK
 * 2. **设备与用户状态** —— 系统功能是否被用户/ROM 关闭
 * 3. **权限授予** —— 运行时权限是否已给
 *
 * 只判版本号是不够的：Android 16 有 Live Updates，但国内 ROM 很多没实现；
 * 只判 `hasSystemFeature` 也不够：硬件有、权限没给照样用不了。
 */

/** 一项能力的完整声明（契约 §10 要求每项能力必须声明这五项） */
data class Capability(
    val id: String,
    /** 最低系统版本 */
    val minApi: Int,
    /** 所需运行时权限（空 = 不需要） */
    val permission: String? = null,
    /** 硬件依赖（空 = 不需要） */
    val hardware: String? = null,
    /** 厂商差异说明 */
    val vendorDiff: String = "",
    /** 不支持时的降级方案 */
    val fallback: String = "",
    /** 本机是否真的可用（版本 + 状态 + 权限三层都过） */
    val available: Boolean,
)

/**
 * 能力提供者 —— 抽成接口是为了能在 JVM 单测里伪造各 API level，
 * 不必真的跑 Robolectric 或真机。
 */
interface PlatformProbe {
    val sdkInt: Int
    fun hasSystemFeature(feature: String): Boolean
    fun hasPermission(permission: String): Boolean
    /** 系统级「减少动态效果」是否开启（无障碍） */
    fun isReducedMotion(): Boolean

    /**
     * Android 16 实况通知（promoted ongoing）是否已获用户允许。
     * 真实环境走 `NotificationManager.canPostPromotedNotifications()` 反射探测；
     * 低版本 / 厂商未实现返回 false。版本判断仍只在本模块发生。
     */
    fun canPostPromotedNotifications(): Boolean = false
}

/** 基于真实 Android 环境的探针 */
class AndroidPlatformProbe(private val context: Context) : PlatformProbe {
    override val sdkInt: Int get() = Build.VERSION.SDK_INT
    override fun hasSystemFeature(feature: String): Boolean =
        context.packageManager.hasSystemFeature(feature)
    override fun hasPermission(permission: String): Boolean =
        context.checkSelfPermission(permission) == PackageManager.PERMISSION_GRANTED
    override fun isReducedMotion(): Boolean = try {
        val scale = android.provider.Settings.Global.getFloat(
            context.contentResolver,
            android.provider.Settings.Global.ANIMATOR_DURATION_SCALE,
            1f,
        )
        scale == 0f
    } catch (e: Exception) {
        false
    }

    override fun canPostPromotedNotifications(): Boolean = try {
        val nm = context.getSystemService(android.app.NotificationManager::class.java) ?: return false
        nm.javaClass.getMethod("canPostPromotedNotifications").invoke(nm) as? Boolean ?: false
    } catch (_: Exception) {
        false
    }
}

/**
 * 设备能力管理器。
 *
 * 所有能力查询都从这里走。业务层持有它的引用，不持有 Build 或 PackageManager。
 */
class DeviceCapabilityManager(private val probe: PlatformProbe) {

    /**
     * 当前 API level —— **唯一允许向业务层暴露版本号的地方**。
     *
     * 业务层只在「向原生插件传状态」这类必须带数值的场合使用它
     * （例如 `ChargeLiveIsland.Status.sdkInt`），**不得**据此写 `if (sdkInt >= 36)` 分支：
     * 能力判断必须走本类的具体能力方法。
     */
    fun sdkInt(): Int = probe.sdkInt

    companion object {
        // 系统 API 的引入版本。这些常量本身就是「版本存在性」的唯一事实源。
        private const val API_DYNAMIC_COLOR = 31
        private const val API_BACKDROP_BLUR = 31
        private const val API_PREDICTIVE_BACK = 33
        private const val API_AGSL_REFRACTION = 33
        private const val API_PHOTO_PICKER = 33
        private const val API_LIVE_UPDATES = 36
        private const val API_PROGRESS_STYLE = 36
        private const val API_SPECIAL_USE_FGS = 34
        private const val API_GLANCE = 26   // Glance 面向 26+，动态色在 31+
    }

    /**
     * 带 `FOREGROUND_SERVICE_TYPE_SPECIAL_USE` 的三参 `startForeground` 是否可用。
     *
     * 三参重载自 API 29 存在，但 `SPECIAL_USE` 类型常量与清单声明在 API 34 才引入；
     * API 26–28 直接引用三参重载会抛 `NoSuchMethodError`（`Error`，不是 `Exception`，
     * 外层 `catch (Exception)` 捕不到 → 进程崩溃）。API 34 以下走两参重载，
     * 与参考端 `ChargeLiveIslandService.java:61-68` 的保护口径一致。
     */
    fun typedForegroundService(): Capability = Capability(
        id = "typedForegroundService",
        minApi = API_SPECIAL_USE_FGS,
        vendorDiff = "FOREGROUND_SERVICE_TYPE_SPECIAL_USE 需 API 34+；部分国内 ROM 对前台服务类型校验更严",
        fallback = "两参 startForeground(id, notification)，不声明具体服务类型",
        available = probe.sdkInt >= API_SPECIAL_USE_FGS,
    )

    /**
     * Live Updates（Android 16 / API 36）。
     *
     * 厂商差异**很大**：国内 ROM 普遍未实现，系统版本对上不代表能用。
     * 授权以 NotificationManager 的实时判断为准。未授权时仍发普通进度通知。
     */
    fun liveUpdates(): Capability {
        return Capability(
            id = "liveUpdates",
            minApi = API_LIVE_UPDATES,
            vendorDiff = "国内 ROM（MIUI/EMUI/ColorOS）多数未实现，即使 API 36 也可能不可用",
            fallback = "普通通知 + setProgress + BigTextStyle",
            available = probe.sdkInt >= API_LIVE_UPDATES && probe.canPostPromotedNotifications(),
        )
    }

    /** Notification.ProgressStyle（API 36）。降级为 setProgress。 */
    fun progressNotification(): Capability = Capability(
        id = "progressNotification",
        minApi = API_PROGRESS_STYLE,
        vendorDiff = "同上，跟随系统通知样式实现",
        fallback = "NotificationCompat.Builder.setProgress + BigTextStyle",
        available = probe.sdkInt >= API_PROGRESS_STYLE,
    )

    /** 系统版本是否具备 Android 16 实况胶囊能力（能力收口在本类，供 UI / 引导展示用）。 */
    fun supportsPromotedCapsule(): Boolean = probe.sdkInt >= API_LIVE_UPDATES

    /** 动态取色（Material You，API 31）。降级为契约的固定中性色。 */
    fun dynamicColor(): Capability = Capability(
        id = "dynamicColor",
        minApi = API_DYNAMIC_COLOR,
        vendorDiff = "AOSP / 原生系统可用；部分国内 ROM 取不到 wallpaper colors",
        fallback = "契约 §3 的中性黑白灰固定色（状态语义色永不替换）",
        available = probe.sdkInt >= API_DYNAMIC_COLOR,
    )

    /** 实时背景毛玻璃（RenderEffect，API 31+）。降级为高不透明度半透明玻璃层。 */
    fun backdropBlur(): Capability = Capability(
        id = "backdropBlur",
        minApi = API_BACKDROP_BLUR,
        vendorDiff = "Android 12+ 硬件加速窗口支持 RenderEffect 实时采样模糊；旧系统不生效",
        fallback = "高不透明度半透明底 + 顶部内高光描边（LITE 近似）",
        available = probe.sdkInt >= API_BACKDROP_BLUR,
    )

    /** AGSL 液态折射着色器（RuntimeShader + RenderEffect，API 33+）。 */
    fun agslRefraction(): Capability = Capability(
        id = "agslRefraction",
        minApi = API_AGSL_REFRACTION,
        vendorDiff = "Android 13+ 支持 RuntimeShader；Android 12 退回纯模糊 RenderEffect",
        fallback = "API 31–32 纯模糊+饱和度增强；API 26–30 半透明静态玻璃",
        available = probe.sdkInt >= API_AGSL_REFRACTION,
    )

    /** Predictive Back（API 33）。 */
    fun predictiveBack(): Capability = Capability(
        id = "predictiveBack",
        minApi = API_PREDICTIVE_BACK,
        vendorDiff = "需要手势导航；三键导航下无效果但不影响功能",
        fallback = "传统返回动画",
        available = probe.sdkInt >= API_PREDICTIVE_BACK,
    )

    /**
     * Photo Picker（API 33）。
     *
     * 注意：即使版本不够，androidx.activity 的 PickVisualMedia 也能在
     * 旧版本上走一个兼容实现，所以这里的 available 只表示「系统原生」。
     */
    fun photoPicker(): Capability = Capability(
        id = "photoPicker",
        minApi = API_PHOTO_PICKER,
        vendorDiff = "国产 ROM 大多替换了系统选择器，行为可能有差异",
        fallback = "PickVisualMedia 的兼容实现 / 系统文件选择",
        available = probe.sdkInt >= API_PHOTO_PICKER,
    )

    /** Glance 小组件（库要求 26+，动态色 31+）。 */
    fun widgets(): Capability = Capability(
        id = "widgets",
        minApi = API_GLANCE,
        vendorDiff = "桌面启动器需支持 AppWidget；部分国内 ROM 会限制后台刷新",
        fallback = "静态色组件（不使用动态取色）",
        available = probe.sdkInt >= API_GLANCE,
    )

    /** 通知权限（Android 13 / API 33 起是运行时权限）。 */
    fun notifications(): Capability {
        val perm = "android.permission.POST_NOTIFICATIONS"
        // API 33 以下通知权限在安装时授予，不需要运行时申请
        val needsRuntime = probe.sdkInt >= 33
        return Capability(
            id = "notifications",
            minApi = 26, // 通知渠道 API 从 26 开始
            permission = if (needsRuntime) perm else null,
            vendorDiff = "国内 ROM 常默认关闭通知，需引导用户去设置页打开",
            fallback = "App 内红点 / 角标，不发系统通知",
            available = !needsRuntime || probe.hasPermission(perm),
        )
    }

    /**
     * 减少动态效果（无障碍，契约 §8.6）。
     *
     * 不是「能力」而是「用户偏好」，但走同一条查询路径，
     * 这样业务层不需要另记一套 API。
     */
    fun reducedMotion(): Boolean = probe.isReducedMotion()
}

/**
 * 厂商适配器 —— 隔离 Build.MANUFACTURER 判断。
 *
 * 契约 §4.1（CLAUDE.md）：厂商逻辑不得污染业务代码。
 * 这里只输出「这个 ROM 有什么已知怪癖」，业务层据此调整提示文案，
 * **不会**因此改变核心功能行为。
 */
data class OemProfile(
    val manufacturer: String,
    /** 已知会激进杀后台，需要在引导里提示加白名单 */
    val aggressiveBackgroundKill: Boolean,
    /** 通知默认被关闭的概率高 */
    val notificationsOftenDisabled: Boolean,
)

class OemAdapter(private val manufacturer: String, private val brand: String) {
    fun profile(): OemProfile {
        val m = "$manufacturer $brand".lowercase()
        val aggressive = listOf("xiaomi", "redmi", "huawei", "honor", "oppo", "vivo", "meizu")
            .any { m.contains(it) }
        return OemProfile(
            manufacturer = manufacturer,
            aggressiveBackgroundKill = aggressive,
            notificationsOftenDisabled = aggressive,
        )
    }
}
