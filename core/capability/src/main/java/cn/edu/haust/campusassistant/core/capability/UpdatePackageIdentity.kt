package cn.edu.haust.campusassistant.core.capability

import android.content.Context
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.content.pm.PackageInfoCompat
import java.io.File

object UpdatePackageIdentity {
    @Suppress("DEPRECATION")
    fun verify(context: Context, archive: File): Boolean {
        val pm = context.packageManager
        val flag = if (Build.VERSION.SDK_INT >= 28) PackageManager.GET_SIGNING_CERTIFICATES else PackageManager.GET_SIGNATURES
        return runCatching {
            val downloaded = pm.getPackageArchiveInfo(archive.absolutePath, flag) ?: return false
            val installed = pm.getPackageInfo(context.packageName, flag)
            if (downloaded.packageName != installed.packageName ||
                PackageInfoCompat.getLongVersionCode(downloaded) <= PackageInfoCompat.getLongVersionCode(installed)
            ) return false
            if (Build.VERSION.SDK_INT >= 28) {
                val current = installed.signingInfo ?: return false
                val next = downloaded.signingInfo ?: return false
                val currentSigners = current.apkContentsSigners.toSet()
                val candidateSigners = next.apkContentsSigners.toSet()
                currentSigners.isNotEmpty() && (
                    currentSigners == candidateSigners ||
                        (!current.hasMultipleSigners() && !next.hasMultipleSigners() &&
                            next.signingCertificateHistory?.toSet()?.containsAll(currentSigners) == true)
                    )
            } else signatures(installed).let { it.isNotEmpty() && it == signatures(downloaded) }
        }.getOrDefault(false)
    }

    @Suppress("DEPRECATION")
    private fun signatures(pkg: PackageInfo) = pkg.signatures.orEmpty().toSet()
}
