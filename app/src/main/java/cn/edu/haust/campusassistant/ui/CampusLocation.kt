package cn.edu.haust.campusassistant.ui

import android.annotation.SuppressLint
import android.content.Context
import android.location.Location
import android.location.LocationManager
import android.os.CancellationSignal
import androidx.core.content.ContextCompat
import androidx.core.location.LocationManagerCompat
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.coroutines.resume

@SuppressLint("MissingPermission")
internal suspend fun currentCampusLocation(context: Context, fine: Boolean): Location? {
    val manager = context.getSystemService(LocationManager::class.java) ?: return null
    val available = manager.getProviders(true).toSet()
    val providers = listOfNotNull(
        LocationManager.FUSED_PROVIDER,
        LocationManager.NETWORK_PROVIDER,
        LocationManager.GPS_PROVIDER.takeIf { fine },
    )
    for (provider in providers.filter { it in available }) {
        val location = withTimeoutOrNull(4_000L) {
            suspendCancellableCoroutine<Location?> { waiter ->
                val cancel = CancellationSignal()
                waiter.invokeOnCancellation { cancel.cancel() }
                try {
                    LocationManagerCompat.getCurrentLocation(manager, provider, cancel,
                        ContextCompat.getMainExecutor(context),
                    ) { result -> if (waiter.isActive) waiter.resume(result) }
                } catch (_: IllegalArgumentException) {
                    if (waiter.isActive) waiter.resume(null)
                } catch (_: SecurityException) {
                    if (waiter.isActive) waiter.resume(null)
                }
            }
        }
        if (location != null) return location
    }
    return null
}
