package cn.edu.haust.campusassistant.ui.screen

import cn.edu.haust.campusassistant.core.network.CampusAuthDiag
import java.net.URLEncoder
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

internal object DiagnosticReport {
    private val time = DateTimeFormatter.ofPattern("MM-dd HH:mm:ss", Locale.ROOT)
    private const val ISSUES = "https://github.com/asweopqvcbmbko-cmyk/kexiaomiao/issues/new"

    fun build(
        events: List<CampusAuthDiag.Event>,
        version: String,
        os: String,
        online: Boolean,
        schoolLoggedIn: Boolean,
        chaoxingLoggedIn: Boolean,
        now: Instant = Instant.now(),
        zone: ZoneId = ZoneId.systemDefault(),
    ): String = buildString {
        val recent = events.takeLast(40)
        fun session(active: Boolean) = if (active) "已登录" else "未登录"
        appendLine("### 科小喵脱敏诊断报告")
        appendLine("- 应用版本：" + CampusAuthDiag.redactText(version).ifEmpty { "unknown" })
        appendLine("- 运行平台：android | Android " + CampusAuthDiag.redactText(os))
        appendLine("- 网络状态：online=$online")
        appendLine("- 会话状态：教务=" + session(schoolLoggedIn) + "，学习通=" + session(chaoxingLoggedIn))
        appendLine("- 生成时间：$now")
        appendLine("- 隐私声明：已自动剔除学号、手机号、密码、Cookie、Token 与 URL 参数")
        appendLine()
        appendLine("#### 最近关键日志（共 " + events.size + " 条，展示最近 " + recent.size + " 条）")
        if (recent.isEmpty()) {
            append("（暂无异常或登录日志，请先复现一次问题后再复制）")
        } else {
            appendLine("```text")
            for (event in recent) {
                val localTime = time.withZone(zone).format(Instant.ofEpochMilli(event.timestampMs))
                val level = when (event.outcome) {
                    "ok", "persisted", "SUCCESS" -> "INF"
                    else -> "WRN"
                }
                val message = CampusAuthDiag.redactText(event.copy(timestampMs = 0).formatLine().removePrefix("ts=0 "))
                appendLine("[$localTime] [$level] [auth] $message")
            }
            append("```")
        }
    }

    fun issueUrl(report: String): String {
        val compact = if (report.length > 2600) report.take(2600) + "\n...(已截断，完整日志请粘贴剪贴板)" else report
        val title = "[Bug] 教务/学习通登录或使用问题反馈"
        val body = "### 问题描述\n（请简述你做了什么操作、遇到了什么提示或现象）\n\n$compact"
        fun encode(value: String) = URLEncoder.encode(value, "UTF-8").replace("+", "%20")
        return "$ISSUES?title=" + encode(title) + "&body=" + encode(body)
    }
}

