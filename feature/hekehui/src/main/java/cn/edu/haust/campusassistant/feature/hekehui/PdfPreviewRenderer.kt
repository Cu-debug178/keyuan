package cn.edu.haust.campusassistant.feature.hekehui

import android.graphics.Bitmap
import android.graphics.pdf.PdfRenderer
import android.os.ParcelFileDescriptor
import java.io.Closeable
import java.io.File

/**
 * 河科汇 PDF 在线预览 —— 用系统 [PdfRenderer] 逐页渲染成 Bitmap。
 *
 * 参考端用 pdfjs 以 `scale: 1.5` 渲染到 canvas；Android 没有 pdfjs，改用
 * `android.graphics.pdf.PdfRenderer`（minSdk 26 直接可用，零第三方依赖）。
 */
class PdfPreviewRenderer(private val file: File) : Closeable {

    private val pfd = ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY)
    private val renderer = PdfRenderer(pfd)
    private var closed = false

    val pageCount: Int get() = if (closed) 0 else renderer.pageCount

    /** 渲染 0-based 页；`scale` = 1.5f × density（对齐 pdfjs `scale: 1.5` 的清晰度）。 */
    fun renderPage(index: Int, scale: Float): Bitmap? {
        if (closed || index !in 0 until pageCount) return null
        return runCatching {
            renderer.openPage(index).use { page ->
                val s = scale.coerceIn(0.5f, 4f)
                val width = (page.width * s).toInt().coerceAtLeast(1)
                val height = (page.height * s).toInt().coerceAtLeast(1)
                val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
                bitmap.eraseColor(android.graphics.Color.WHITE)
                page.render(bitmap, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                bitmap
            }
        }.getOrNull()
    }

    override fun close() {
        if (closed) return
        closed = true
        runCatching { renderer.close() }
        runCatching { pfd.close() }
    }
}
