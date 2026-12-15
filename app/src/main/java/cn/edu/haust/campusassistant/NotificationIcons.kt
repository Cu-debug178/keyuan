package cn.edu.haust.campusassistant

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.core.content.ContextCompat

internal fun notificationAppIcon(context: Context): Bitmap? {
    val drawable = ContextCompat.getDrawable(context, R.mipmap.ic_launcher) ?: return null
    val size = (48 * context.resources.displayMetrics.density).toInt().coerceAtLeast(1)
    return Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888).also {
        drawable.setBounds(0, 0, size, size)
        drawable.draw(Canvas(it))
    }
}
