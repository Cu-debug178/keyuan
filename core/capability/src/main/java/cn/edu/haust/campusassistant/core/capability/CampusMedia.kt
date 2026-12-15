package cn.edu.haust.campusassistant.core.capability

import android.Manifest
import android.content.ContentValues
import android.content.Context
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.annotation.RequiresApi
import androidx.core.content.FileProvider
import java.io.File
import java.io.IOException
import java.io.InputStream

object CampusMedia {
    const val LEGACY_STORAGE_PERMISSION = Manifest.permission.WRITE_EXTERNAL_STORAGE
    private const val FILE_LIMIT = 160L * 1024 * 1024
    data class Saved(val uri: Uri, val name: String, val bytes: Long, val mime: String)

    fun needsWritePermission(context: Context): Boolean = Build.VERSION.SDK_INT < 29 &&
        context.checkSelfPermission(LEGACY_STORAGE_PERMISSION) != android.content.pm.PackageManager.PERMISSION_GRANTED

    fun saveDownload(context: Context, filename: String, subfolder: String, type: String, input: InputStream): Saved =
        save(context, filename, subfolder, type, input, picture = false)

    fun savePicture(context: Context, filename: String, type: String, input: InputStream): Saved {
        require(type in setOf("image/jpeg", "image/png", "image/webp", "image/gif")) { "不支持此图片格式" }
        return save(context, filename, "", type, input, picture = true)
    }

    private fun save(context: Context, filename: String, subfolder: String, type: String, input: InputStream, picture: Boolean): Saved {
        val name = safePart(filename).ifBlank { if (picture) "校园通知.png" else "课程资料" }
        val folder = safePart(subfolder)
        val mime = type.ifBlank { "application/octet-stream" }
        if (Build.VERSION.SDK_INT >= 29) return publish(context, name, folder, mime, input, picture)
        if (needsWritePermission(context)) throw IOException("请先允许保存文件")
        @Suppress("DEPRECATION")
        val directory = File(Environment.getExternalStoragePublicDirectory(
            if (picture) Environment.DIRECTORY_PICTURES else Environment.DIRECTORY_DOWNLOADS),
            if (folder.isEmpty()) "科小喵" else "科小喵/$folder")
        if (!directory.mkdirs() && !directory.isDirectory) throw IOException("无法创建保存目录")
        var file = File(directory, name)
        for (number in 1..999) {
            if (file.createNewFile()) {
                try {
                    val size = file.outputStream().use { copy(input, it) }
                    val uri = FileProvider.getUriForFile(context, context.packageName + ".fileprovider", file)
                    if (picture) android.media.MediaScannerConnection.scanFile(context, arrayOf(file.path), arrayOf(mime), null)
                    return Saved(uri, file.name, size, mime)
                } catch (error: Exception) {
                    file.delete()
                    throw error
                }
            }
            file = File(directory, "$number-$name")
        }
        throw IOException("目录中已有太多同名文件")
    }

    @RequiresApi(29)
    private fun publish(context: Context, name: String, folder: String, type: String, input: InputStream, picture: Boolean): Saved {
        val resolver = context.contentResolver
        val base = if (picture) Environment.DIRECTORY_PICTURES else Environment.DIRECTORY_DOWNLOADS
        val collection = if (picture) MediaStore.Images.Media.EXTERNAL_CONTENT_URI else MediaStore.Downloads.EXTERNAL_CONTENT_URI
        val values = ContentValues().apply {
            put(MediaStore.MediaColumns.DISPLAY_NAME, name)
            put(MediaStore.MediaColumns.MIME_TYPE, type)
            put(MediaStore.MediaColumns.RELATIVE_PATH, "$base/科小喵" + if (folder.isEmpty()) "" else "/$folder")
            put(MediaStore.MediaColumns.IS_PENDING, 1)
        }
        val uri = resolver.insert(collection, values) ?: throw IOException("无法创建媒体文件")
        try {
            val output = resolver.openOutputStream(uri) ?: throw IOException("无法写入文件")
            val bytes = output.use { copy(input, it) }
            resolver.update(uri, ContentValues().apply { put(MediaStore.MediaColumns.IS_PENDING, 0) }, null, null)
            return Saved(uri, name, bytes, type)
        } catch (e: Exception) {
            resolver.delete(uri, null, null)
            throw e
        }
    }

    private fun copy(input: InputStream, output: java.io.OutputStream): Long {
        val buffer = ByteArray(64 * 1024)
        var size = 0L
        while (true) {
            val read = input.read(buffer)
            if (read < 0) break
            size += read
            if (size > FILE_LIMIT) throw IOException("文件超过 160 MB")
            output.write(buffer, 0, read)
        }
        if (size == 0L) throw IOException("文件没有内容")
        return size
    }

    private fun safePart(raw: String) = raw.replace(Regex("[\\\\/:*?\"<>|\\p{Cntrl}]"), "_")
        .trim().trim('.').take(120)
}
