package cn.edu.haust.campusassistant.util

import android.content.Context
import android.content.Intent
import android.net.Uri
import cn.edu.haust.campusassistant.core.common.ExternalUrlPolicy

/**
 * Android 侧外部跳转统一入口 —— 对齐参考端 `SchoolBrowserPlugin.openExternal`
 * 与 v0.3.5 `apps/web/src/android/api.ts` 的白名单校验。
 *
 * 返回 true = 系统成功受理了这次 Intent；false = URL 不在白名单或没有可处理的应用。
 * 调用方（如 FastCodeModal 的多级深链回退）依赖 false 继续尝试下一个候选 URL。
 */
object ExternalLinks {

    fun open(context: Context, url: String?): Boolean {
        if (!ExternalUrlPolicy.isAllowedOpenExternal(url)) return false
        val safe = url ?: return false
        return runCatching {
            val intent = Intent(Intent.ACTION_VIEW, Uri.parse(safe))
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            if (ExternalUrlPolicy.isAllowedMiniProgram(safe)) {
                intent.setPackage("com.tencent.mm")
            }
            context.startActivity(intent)
            true
        }.getOrDefault(false)
    }
}
