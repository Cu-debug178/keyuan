package cn.edu.haust.campusassistant.feature.hekehui

import android.graphics.Bitmap
import android.graphics.pdf.PdfRenderer
import android.os.ParcelFileDescriptor
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File

/**
 * 河科汇 PDF 在线预览 —— 用系统 [PdfRenderer] 逐页渲染成 Bitmap。
 *
 * 参考端用 pdfjs 以 `scale: 1.5` 渲染到 canvas；Android 没有 pdfjs，改用
 * `android.graphics.pdf.PdfRenderer`（minSdk 26 直接可用，零第三方依赖）。
 */
class PdfPreviewRenderer(private val file: File) {

    private val renderer = ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY).let { pfd ->
        try {
            PdfRenderer(pfd)
        } catch (error: Exception) {
            runCatching { pfd.close() }
            throw error
        }
    }
    private val lock = Mutex()
    private var closed = false

    val pageCount: Int = renderer.pageCount

    /** 渲染 0-based 页；`scale` = 1.5f × density（对齐 pdfjs `scale: 1.5` 的清晰度）。 */
    suspend fun renderPage(index: Int, scale: Float): Bitmap? = withContext(Dispatchers.IO) {
        lock.withLock {
            if (closed || index !in 0 until pageCount) return@withLock null
            try {
                renderer.openPage(index).use { page ->
                    val s = scale.coerceIn(0.5f, 4f).coerceAtMost(2400f / maxOf(page.width, page.height))
                    val width = (page.width * s).toInt().coerceAtLeast(1)
                    val height = (page.height * s).toInt().coerceAtLeast(1)
                    val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
                    bitmap.eraseColor(android.graphics.Color.WHITE)
                    page.render(bitmap, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                    bitmap
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                null
            }
        }
    }

    suspend fun close() = withContext(NonCancellable + Dispatchers.IO) {
        lock.withLock {
            if (closed) return@withLock
            closed = true
            try {
                renderer.close()
            } finally {
                file.delete()
            }
        }
    }
}
