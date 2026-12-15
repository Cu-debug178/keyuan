package cn.edu.haust.campusassistant.core.common

/**
 * 外部链接/应用跳转白名单 —— 对齐参考端 v0.3.5 `SchoolBrowserPlugin.java:2320-2343`
 * 与 `apps/web/src/android/api.ts` 的 `ALLOWED_EXTERNAL_SCHEMES`。
 *
 * 目的：只允许已知安全 scheme 唤起系统浏览器 / 地图 / 电商 App / 微信小程序，
 * 阻止被注入的不可信 URL 唤起任意 Activity（如 `javascript:` / `file:` / `intent:`）。
 *
 * 纯 Kotlin，无 Android 依赖，便于 JVM 单测。
 */
object ExternalUrlPolicy {

    val ALLOWED_EXTERNAL_SCHEMES: List<String> = listOf(
        "http://",
        "https://",
        "androidamap://",
        "baidumap://",
        "geo:",
        "taobao://",
        "tbopen://",
        "pinduoduo://",
        "openjd://",
        "openapp.jdmobile://",
        "snssdk1128://",
        "snssdk2329://",
        "kwai://",
        "ksnebula://",
        "dewuapp://",
    )

    /** 微信小程序 deep link 的严格全匹配（参考端 `url.matches(...)`）。 */
    private val WECHAT_MINI_PROGRAM = Regex("^weixin://dl/business/\\?appid=wx[a-zA-Z0-9]{16}$")

    /** 大小写不敏感前缀匹配；null/空白一律拒绝。 */
    fun isAllowedExternalUrl(url: String?): Boolean {
        if (url.isNullOrBlank()) return false
        val lower = url.lowercase()
        return ALLOWED_EXTERNAL_SCHEMES.any { lower.startsWith(it) }
    }

    fun isAllowedMiniProgram(url: String?): Boolean =
        url != null && WECHAT_MINI_PROGRAM.matches(url)

    /** `openExternal` 的统一准入：合法微信小程序 deep link 或白名单 scheme。 */
    fun isAllowedOpenExternal(url: String?): Boolean =
        isAllowedMiniProgram(url) || isAllowedExternalUrl(url)
}
