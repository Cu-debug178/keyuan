package cn.edu.haust.campusassistant.ui.screen

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.core.content.FileProvider
import java.io.File
import java.io.IOException
import java.security.MessageDigest
import java.time.LocalDate
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import cn.edu.haust.campusassistant.BuildConfig
import cn.edu.haust.campusassistant.core.capability.UpdatePackageIdentity
import cn.edu.haust.campusassistant.core.datastore.AppPrefs

internal class UpdateCenter(private val context: Context, private val prefs: AppPrefs) {
    private val checkLock = Mutex()
    private val _manifest = MutableStateFlow<RemoteManifest?>(null)
    val manifest = _manifest.asStateFlow()
    private val http = OkHttpClient.Builder().connectTimeout(6, TimeUnit.SECONDS).readTimeout(10, TimeUnit.SECONDS)
        .followRedirects(false).followSslRedirects(false).build()
    private val configured = BuildConfig.UPDATE_MANIFEST_URL.toHttpUrlOrNull()

    suspend fun autoCheck() {
        val settings = prefs.claimUpdateCheck(LocalDate.now().toString()) ?: return
        try { check(settings.includeBeta) } catch (cancelled: CancellationException) { throw cancelled }
        catch (_: IOException) { /* Manual checks show the connection error. */ }
    }

    suspend fun setChannel(includeBeta: Boolean) {
        checkLock.withLock {
            val current = prefs.preferences.first().updateSettings
            if (current.includeBeta == includeBeta) return@withLock
            prefs.setUpdateSettings(current.copy(includeBeta = includeBeta, ignoredVersion = ""))
            _manifest.value = null
        }
    }

    suspend fun check(includeBeta: Boolean): RemoteManifest = withContext(Dispatchers.IO) {
        checkLock.withLock {
            // 原仓 update-config.ts:28-44 buildRepoJsonUrls：mirrors→raw(带 ?t=防缓存)→jsdelivr。
            val endpoints = if (configured != null) listOf(configured.toString()) else buildRepoJsonUrls(MANIFEST_FILE)
            for (endpoint in endpoints) {
                currentCoroutineContext().ensureActive()
                val parsed = runCatching {
                    request(endpoint, manifestRequest = true).use { response ->
                        require(response.isSuccessful)
                        val body = response.body ?: error("清单为空")
                        val bytes = body.byteStream().readNBytesCompat(MAX_MANIFEST_BYTES + 1)
                        require(bytes.size <= MAX_MANIFEST_BYTES)
                        parseManifest(bytes.decodeToString(), includeBeta)
                    }
                }.getOrNull()
                if (parsed != null) {
                    if (prefs.preferences.first().updateSettings.includeBeta == includeBeta) _manifest.value = parsed
                    return@withLock parsed
                }
            }
            throw IOException("未能读取更新清单，请检查网络后重试")
        }
    }

    suspend fun download(release: RemoteRelease, progress: (Long, Long) -> Unit): File = withContext(Dispatchers.IO) {
        if (release.packageName.isNotEmpty() && release.packageName != context.packageName) {
            throw IOException("更新包的应用标识与当前应用不同")
        }
        val expected = release.sha256.trim().lowercase()
        if (!expected.matches(Regex("[0-9a-f]{64}"))) throw IOException("发布清单未提供有效的 SHA-256")
        if (release.size > APK_LIMIT) throw IOException("APK 超过下载限制")
        val directory = File(context.cacheDir, "updates").apply { mkdirs() }
        val target = File(directory, expected + ".apk")
        if (target.isFile && apkSha256(target) == expected && UpdatePackageIdentity.verify(context, target)) return@withContext target
        // 对齐 update-config.ts buildApkDownloadUrls：先声明 mirrors，再对 GitHub 主链展开代理前缀，最后直连。
        val candidates = buildApkDownloadUrls(release.apkUrl, release.mirrors)
        if (candidates.isEmpty()) throw IOException("发布清单未提供有效的下载地址")
        for (url in candidates) {
            currentCoroutineContext().ensureActive()
            val temp = File.createTempFile("update-", ".part", directory)
            try {
                request(url, manifestRequest = false).use { response ->
                    if (!response.isSuccessful) throw IOException("APK 下载失败")
                    val incoming = response.body ?: throw IOException("APK 下载为空")
                    val expectedSize = release.size.takeIf { it > 0L } ?: incoming.contentLength()
                    if (expectedSize > APK_LIMIT) throw IOException("APK 超过下载限制")
                    incoming.byteStream().use { input ->
                        temp.outputStream().use { output ->
                            val buffer = ByteArray(64 * 1024)
                            var received = 0L
                            var lastReport = 0L
                            val startedAt = System.currentTimeMillis()
                            // AppUpdaterPlugin.java:223-239：仍有备用源时，3 秒后仍低于 150KB/s 且不足 80% 则主动熔断换源。
                            val hasFallback = url != candidates.last()
                            while (true) {
                                currentCoroutineContext().ensureActive()
                                val block = input.read(buffer)
                                if (block < 0) break
                                received += block
                                if (received > APK_LIMIT) throw IOException("APK 超过下载限制")
                                output.write(buffer, 0, block)
                                val now = System.currentTimeMillis()
                                val elapsed = (now - startedAt).coerceAtLeast(1L)
                                if (hasFallback && elapsed >= 3_000L &&
                                    received * 1000L / elapsed < 150L * 1024L &&
                                    expectedSize > 0L && received * 10L < expectedSize * 8L
                                ) {
                                    throw IOException("节点过慢，正在切换高速源")
                                }
                                if (received - lastReport >= 262_144L) {
                                    progress(received, expectedSize)
                                    lastReport = received
                                }
                            }
                            if (received == 0L || release.size > 0 && received != release.size) {
                                throw IOException("APK 大小和发布清单不一致")
                            }
                            progress(received, expectedSize)
                        }
                    }
                }
                if (apkSha256(temp) != expected) continue
                // Archive inspection expects an .apk filename.
                if (!temp.renameTo(target)) {
                    if (target.exists() && !target.delete()) throw IOException("无法替换暂存的 APK")
                    if (!temp.renameTo(target)) throw IOException("无法保存校验后的 APK")
                }
                if (!UpdatePackageIdentity.verify(context, target)) {
                    target.delete()
                    throw WrongPackage()
                }
                return@withContext target
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: WrongPackage) {
                throw IOException("发布包与当前科小喵的应用标识、签名或版本不匹配")
            } catch (_: IOException) {
                // An unavailable mirror does not invalidate another signed copy.
            } finally {
                temp.delete()
            }
        }
        throw IOException("下载失败，或所有镜像的 SHA-256 校验未通过")
    }

    suspend fun install(
        activity: Context, apk: File, release: RemoteRelease, promptForPermission: Boolean = true,
    ): Boolean {
        val verified = withContext(Dispatchers.IO) {
            apk.parentFile?.canonicalFile == File(context.cacheDir, "updates").canonicalFile &&
                apkSha256(apk) == release.sha256.trim().lowercase() && UpdatePackageIdentity.verify(context, apk)
        }
        if (!verified) throw IOException("APK 校验失败，请重新下载")
        if (!activity.packageManager.canRequestPackageInstalls()) {
            if (promptForPermission) {
                activity.startActivity(Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:" + context.packageName)))
            }
            return false
        }
        val uri = FileProvider.getUriForFile(context, context.packageName + ".fileprovider", apk)
        activity.startActivity(Intent(Intent.ACTION_VIEW).setDataAndType(uri, "application/vnd.android.package-archive")
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION))
        return true
    }

    private fun request(raw: String, manifestRequest: Boolean): Response {
        var url = raw.toHttpUrlOrNull() ?: throw IOException("分发地址无效")
        repeat(6) {
            if (!allowed(url, manifestRequest)) throw IOException("分发地址不在允许范围")
            val response = http.newCall(Request.Builder().url(url).get().build()).execute()
            val location = response.header("Location")
            if (!response.isRedirect || location == null) return response
            response.close()
            url = url.resolve(location) ?: throw IOException("分发地址无效")
        }
        throw IOException("分发请求重定向次数过多")
    }

    private fun allowed(url: HttpUrl, manifestRequest: Boolean): Boolean {
        if (url.scheme != "https" || url.username.isNotEmpty() || url.password.isNotEmpty()) return false
        if (configured != null && url.host == configured.host && url.port == configured.port) return true
        if (url.port != 443) return false
        val known = if (manifestRequest) MANIFEST_HOSTS else APK_HOSTS
        return url.host in known
    }

    private class WrongPackage : IOException()

    companion object {
        private const val MAX_MANIFEST_BYTES = 768 * 1024
        private const val APK_LIMIT = 160L * 1024 * 1024
        const val UPDATE_REPO = "asweopqvcbmbko-cmyk/kexiaomiao"
        const val MANIFEST_FILE = "update-manifest.json"
        const val RAW_MANIFEST = "https://raw.githubusercontent.com/$UPDATE_REPO/main/$MANIFEST_FILE"
        const val MANIFEST_BRANCH = "main"

        /** 原仓 update-config.ts:28-44：mirrors(带 ?t=)→raw(带 ?t=)→jsdelivr 兜底，去重。 */
        fun buildRepoJsonUrls(
            file: String,
            repo: String = UPDATE_REPO,
            branch: String = MANIFEST_BRANCH,
            cacheBuster: Long = System.currentTimeMillis(),
        ): List<String> {
            val cleanFile = file.trimStart('/')
            val rawGithub = "https://raw.githubusercontent.com/$repo/$branch/$cleanFile"
            val bustedRaw = "$rawGithub?t=$cacheBuster"
            val jsdelivr = "https://cdn.jsdelivr.net/gh/$repo@$branch/$cleanFile"
            return LinkedHashSet<String>().apply {
                GITHUB_MIRROR_PREFIXES.forEach { prefix -> add("$prefix$bustedRaw") }
                add(bustedRaw)
                add(jsdelivr)
            }.toList()
        }

        /** 原仓 update-config.ts:64-80：外置 mirrors 原样保留，仅 GitHub 主链加代理前缀。 */
        fun buildApkDownloadUrls(apkUrl: String, extraMirrors: List<String> = emptyList()): List<String> {
            val clean = apkUrl.trim()
            if (!clean.startsWith("https://")) return emptyList()
            val urls = LinkedHashSet<String>()
            extraMirrors.forEach { m -> if (m.trim().startsWith("https://")) urls.add(m.trim()) }
            if (Regex("^https://(?:github\\.com|objects\\.githubusercontent\\.com|release-assets\\.githubusercontent\\.com)/", RegexOption.IGNORE_CASE).containsMatchIn(clean)) {
                GITHUB_MIRROR_PREFIXES.forEach { prefix -> urls.add("$prefix$clean") }
            }
            urls.add(clean)
            return urls.toList()
        }
        val GITHUB_MIRROR_PREFIXES = listOf("https://edgeone.gh-proxy.com/", "https://gh-proxy.com/", "https://ghfast.top/")
        private val mirrorHosts = GITHUB_MIRROR_PREFIXES.mapNotNull { it.toHttpUrlOrNull()?.host }
        private val MANIFEST_HOSTS = (mirrorHosts + listOf("raw.githubusercontent.com", "cdn.jsdelivr.net")).toSet()
        private val APK_HOSTS = (mirrorHosts + listOf("github.com", "release-assets.githubusercontent.com", "objects.githubusercontent.com")).toSet()
    }
}

internal fun apkSha256(file: File): String {
    val digest = MessageDigest.getInstance("SHA-256")
    file.inputStream().use { input ->
        val buffer = ByteArray(64 * 1024)
        var count = input.read(buffer)
        while (count > 0) {
            digest.update(buffer, 0, count)
            count = input.read(buffer)
        }
    }
    return digest.digest().joinToString("") { (it.toInt() and 255).toString(16).padStart(2, '0') }
}

private fun java.io.InputStream.readNBytesCompat(limit: Int): ByteArray {
    val buffer = ByteArray(8192)
    val data = java.io.ByteArrayOutputStream()
    while (data.size() < limit) {
        val n = read(buffer, 0, minOf(buffer.size, limit - data.size()))
        if (n < 0) break
        data.write(buffer, 0, n)
    }
    return data.toByteArray()
}
