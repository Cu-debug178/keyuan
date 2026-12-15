package cn.edu.haust.campusassistant.core.datastore

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.put

/**
 * 安卓原生推送偏好 —— 逐字段对齐参考端 `android/lib/native-push.ts` 的
 * `NativePushPrefs`（23 个字段，默认值一字段不差）。
 *
 * ## 为什么放在 `core:datastore`
 * 它是**纯偏好**，不依赖 Android 通知/闹钟 API；排程计算（`core:common`）、
 * 原生闹钟执行（`:app`）与设置页 UI 共用同一份数据类，避免三处各写一套默认值。
 *
 * ## 持久化
 * 整块 JSON 存在一个 DataStore 键里（`push_prefs`），与参考端
 * `localStorage['haust.settings.native-push.v1']` 的「一坨 JSON」语义一致。
 * 读取时逐字段归一化（非法值回退默认），不因一条坏字段丢掉整块偏好。
 */
data class PushPrefs(
    val enabled: Boolean = false,
    val course: Boolean = true,
    val courseLeadMinutes: Int = 15,
    val liveCourse: Boolean = true,
    /** `countdown` / `room` / `course` */
    val liveChipMode: String = CHIP_COUNTDOWN,
    val autoDnd: Boolean = false,
    val autoMuteMedia: Boolean = false,
    /** `silent` / `vibrate` */
    val soundMode: String = SOUND_SILENT,
    val quietLeadMinutes: Int = 0,
    val quietDelayRestoreMinutes: Int = 0,
    val showLiveActions: Boolean = true,
    val duringClassLive: Boolean = true,
    val breakLive: Boolean = true,
    val bedtime: Boolean = false,
    val bedtimeTime: String = "22:00",
    val exam: Boolean = true,
    val chaoxing: Boolean = true,
    val power: Boolean = true,
    val powerThresholdKwh: Int = 10,
    val digest: Boolean = true,
    val digestTime: String = "07:30",
    val noticeDigest: Boolean = true,
    val noticeDigestTime: String = "12:00",
) {
    /** 归一化：对齐参考端 `readNativePushPrefs` 的逐项校验。 */
    fun normalized(): PushPrefs = copy(
        courseLeadMinutes = courseLeadMinutes.takeIf { it in 5..60 } ?: 15,
        liveChipMode = liveChipMode.takeIf { it == CHIP_ROOM || it == CHIP_COURSE } ?: CHIP_COUNTDOWN,
        soundMode = if (soundMode == SOUND_VIBRATE) SOUND_VIBRATE else SOUND_SILENT,
        quietLeadMinutes = quietMinutes(quietLeadMinutes),
        quietDelayRestoreMinutes = quietMinutes(quietDelayRestoreMinutes),
        bedtimeTime = hmOr(bedtimeTime, "22:00"),
        powerThresholdKwh = powerThresholdKwh.takeIf { it in 1..100 } ?: 10,
        digestTime = hmOr(digestTime, "07:30"),
        noticeDigestTime = hmOr(noticeDigestTime, "12:00"),
    )

    fun toJson(): JsonObject = buildJsonObject {
        put("enabled", enabled)
        put("course", course)
        put("courseLeadMinutes", courseLeadMinutes)
        put("liveCourse", liveCourse)
        put("liveChipMode", liveChipMode)
        put("autoDnd", autoDnd)
        put("autoMuteMedia", autoMuteMedia)
        put("soundMode", soundMode)
        put("quietLeadMinutes", quietLeadMinutes)
        put("quietDelayRestoreMinutes", quietDelayRestoreMinutes)
        put("showLiveActions", showLiveActions)
        put("duringClassLive", duringClassLive)
        put("breakLive", breakLive)
        put("bedtime", bedtime)
        put("bedtimeTime", bedtimeTime)
        put("exam", exam)
        put("chaoxing", chaoxing)
        put("power", power)
        put("powerThresholdKwh", powerThresholdKwh)
        put("digest", digest)
        put("digestTime", digestTime)
        put("noticeDigest", noticeDigest)
        put("noticeDigestTime", noticeDigestTime)
    }

    companion object {
        const val CHIP_COUNTDOWN = "countdown"
        const val CHIP_ROOM = "room"
        const val CHIP_COURSE = "course"
        const val SOUND_SILENT = "silent"
        const val SOUND_VIBRATE = "vibrate"

        /** 参考端 `DEFAULT_NATIVE_PUSH_PREFS`。 */
        val DEFAULT = PushPrefs()

        private val HM_RE = Regex("^\\d{1,2}:\\d{2}$")

        private fun hmOr(raw: String, fallback: String): String {
            if (!HM_RE.matches(raw.trim())) return fallback
            val parts = raw.trim().split(":")
            val h = parts[0].toIntOrNull() ?: return fallback
            val m = parts[1].toIntOrNull() ?: return fallback
            return if (h in 0..23 && m in 0..59) raw.trim() else fallback
        }

        private fun quietMinutes(value: Int): Int = if (value == 5 || value == 10) value else 0

        /** 解析持久化 JSON；坏字段逐项回退默认，不整体丢弃。 */
        fun fromJson(raw: String?): PushPrefs {
            if (raw.isNullOrBlank()) return DEFAULT
            val obj = runCatching { Json.parseToJsonElement(raw).jsonObject }.getOrNull() ?: return DEFAULT
            fun bool(key: String, fallback: Boolean): Boolean =
                (obj[key] as? JsonPrimitive)?.booleanOrNull ?: fallback
            fun int(key: String, fallback: Int): Int =
                (obj[key] as? JsonPrimitive)?.intOrNull ?: fallback
            fun str(key: String, fallback: String): String =
                (obj[key] as? JsonPrimitive)?.contentOrNull ?: fallback
            return PushPrefs(
                enabled = bool("enabled", false),
                course = bool("course", true),
                courseLeadMinutes = int("courseLeadMinutes", 15),
                liveCourse = bool("liveCourse", true),
                liveChipMode = str("liveChipMode", CHIP_COUNTDOWN),
                autoDnd = bool("autoDnd", false),
                autoMuteMedia = bool("autoMuteMedia", false),
                soundMode = str("soundMode", SOUND_SILENT),
                quietLeadMinutes = int("quietLeadMinutes", 0),
                quietDelayRestoreMinutes = int("quietDelayRestoreMinutes", 0),
                showLiveActions = bool("showLiveActions", true),
                duringClassLive = bool("duringClassLive", true),
                breakLive = bool("breakLive", true),
                bedtime = bool("bedtime", false),
                bedtimeTime = str("bedtimeTime", "22:00"),
                exam = bool("exam", true),
                chaoxing = bool("chaoxing", true),
                power = bool("power", true),
                powerThresholdKwh = int("powerThresholdKwh", 10),
                digest = bool("digest", true),
                digestTime = str("digestTime", "07:30"),
                noticeDigest = bool("noticeDigest", true),
                noticeDigestTime = str("noticeDigestTime", "12:00"),
            ).normalized()
        }
    }
}

/** 自动更新偏好 —— 对齐参考端 `updater.ts` 的 `UpdateSettings`。 */
data class UpdateSettings(
    val autoCheck: Boolean = true,
    val includeBeta: Boolean = false,
    val lastAutoCheckDay: String = "",
    val ignoredVersion: String = "",
) {
    fun toJson(): JsonObject = buildJsonObject {
        put("autoCheck", autoCheck)
        put("includeBeta", includeBeta)
        put("lastAutoCheckDay", lastAutoCheckDay)
        put("ignoredVersion", ignoredVersion)
    }

    /** 每日至多自动检查一次更新：若允许检查且当日未检查，则返回 `(原设置, 更新日后的新设置)`；否则返回 null。 */
    fun claimDay(day: String): Pair<UpdateSettings, UpdateSettings>? =
        if (autoCheck && lastAutoCheckDay != day) this to copy(lastAutoCheckDay = day) else null

    companion object {
        fun fromJson(raw: String?): UpdateSettings {
            if (raw.isNullOrBlank()) return UpdateSettings()
            val obj = runCatching { Json.parseToJsonElement(raw).jsonObject }.getOrNull() ?: return UpdateSettings()
            fun bool(key: String, fallback: Boolean): Boolean =
                (obj[key] as? JsonPrimitive)?.booleanOrNull ?: fallback
            fun str(key: String, fallback: String): String =
                (obj[key] as? JsonPrimitive)?.contentOrNull ?: fallback
            return UpdateSettings(
                autoCheck = bool("autoCheck", true),
                includeBeta = bool("includeBeta", false),
                lastAutoCheckDay = str("lastAutoCheckDay", ""),
                ignoredVersion = str("ignoredVersion", ""),
            )
        }
    }
}

/** 液态玻璃质感 —— 参考端 `glass-mode.ts` 的 `GlassMode`。 */
enum class GlassMode(val wire: String, val label: String) {
    REFRACTION("refraction", "液态折射"),
    LITE("lite", "轻量流畅");

    companion object {
        fun fromWire(value: String?): GlassMode =
            entries.find { it.wire == value } ?: REFRACTION
    }
}

// 说明：`PushPrefs` 的字段全部是布尔/整数/字符串，不涉及浮点，故不引入 doubleOrNull。
