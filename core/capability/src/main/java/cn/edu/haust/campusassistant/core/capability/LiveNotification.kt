package cn.edu.haust.campusassistant.core.capability

import android.app.Notification
import android.graphics.drawable.Icon
import android.os.Build
import androidx.annotation.RequiresApi

/** Applies system notification styles while callers use the same builder on Android 8+. */
object LiveNotification {
    fun applyStyle(
        builder: Notification.Builder,
        capabilities: DeviceCapabilityManager,
        progress: Int?,
        expandedText: String,
        chip: String,
        tracker: Icon,
    ) {
        if (Build.VERSION.SDK_INT >= 36 && progress != null) {
            progressStyle(builder, progress, tracker)
        } else {
            progress?.let { builder.setProgress(100, it.coerceIn(0, 100), false) }
            builder.setStyle(Notification.BigTextStyle().bigText(expandedText))
        }
        if (Build.VERSION.SDK_INT >= 36 && capabilities.liveUpdates().available) {
            promote(builder, chip)
        }
    }

    @RequiresApi(36)
    private fun progressStyle(builder: Notification.Builder, progress: Int, tracker: Icon) {
        builder.setStyle(
            Notification.ProgressStyle()
                .setProgressSegments(listOf(Notification.ProgressStyle.Segment(100)))
                .setProgressTrackerIcon(tracker)
                .setProgress(progress.coerceIn(0, 100)),
        )
    }

    @RequiresApi(36)
    private fun promote(builder: Notification.Builder, chip: String) {
        builder.setShortCriticalText(chip.take(7))
        // The method is available from 36.1. The SDK 36 path uses the platform extra.
        runCatching {
            Notification.Builder::class.java.getMethod("setRequestPromotedOngoing", Boolean::class.javaPrimitiveType)
                .invoke(builder, true)
        }.onFailure {
            builder.extras.putBoolean("android.requestPromotedOngoing", true)
        }
    }
}
