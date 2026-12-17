package cn.edu.haust.campusassistant.core.capability

import android.app.Notification
import android.graphics.drawable.Icon
import android.os.Build
import android.os.Bundle
import org.json.JSONObject

/** Adds the HyperOS focus notification payload to the standard notification on older Xiaomi devices. */
object XiaomiFocusIsland {
    private const val PICTURE_KEY = "miui.focus.pic_app"

    fun isCompatibleDevice(): Boolean = Build.VERSION.SDK_INT < 36 &&
        listOf(Build.MANUFACTURER, Build.BRAND).any { value ->
            value != null && listOf("xiaomi", "redmi", "poco").any { value.contains(it, ignoreCase = true) }
        }

    fun attach(
        builder: Notification.Builder,
        icon: Icon,
        business: String,
        title: String,
        content: String,
        chip: String,
        progress: Int,
        accent: String,
    ) {
        if (!isCompatibleDevice()) return
        runCatching {
            val shortTitle = title.trim().take(18)
            val shortChip = chip.trim().take(6)
            val picture = JSONObject().put("type", 1).put("pic", PICTURE_KEY)
            val baseInfo = JSONObject()
                .put("type", 2)
                .put("title", shortTitle)
                .put("content", content.trim().take(32))
                .put("subContent", shortChip)
                .put("colorTitle", "#1A1A1A")
                .put("colorTitleDark", "#F5F7FA")
            val progressInfo = JSONObject()
                .put("progress", progress.coerceIn(0, 100))
                .put("colorProgress", accent)
            val imageText = JSONObject()
                .put("type", 1)
                .put("picInfo", picture)
                .put("textInfo", JSONObject().put("title", shortTitle.take(8)))
            val digits = JSONObject().put("title", shortChip).put("showHighlightColor", true)
            val island = JSONObject()
                .put("islandProperty", 1)
                .put("highlightColor", accent)
                .put("bigIslandArea", JSONObject().put("imageTextInfoLeft", imageText).put("sameWidthDigitInfo", digits))
                .put("smallIslandArea", JSONObject().put("combinePicInfo", JSONObject().put("picInfo", picture)))
            val focus = JSONObject()
                .put("business", business)
                .put("ticker", "$shortTitle · $shortChip")
                .put("tickerPic", PICTURE_KEY)
                .put("enableFloat", false)
                .put("islandFirstFloat", false)
                .put("updatable", true)
                .put("baseInfo", baseInfo)
                .put("progressInfo", progressInfo)
                .put("param_island", island)
            val pictures = Bundle().apply { putParcelable(PICTURE_KEY, icon) }
            builder.extras.putString("miui.focus.param", JSONObject().put("param_v2", focus).toString())
            builder.extras.putBundle("miui.focus.pics", pictures)
        }
    }
}
