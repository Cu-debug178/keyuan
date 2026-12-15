package cn.edu.haust.campusassistant.core.capability

import android.app.NotificationManager
import android.content.Context
import android.media.AudioManager
import android.os.Build

/** Restores settings only while their values still match what this app applied. */
object CourseAudio {
    @Synchronized
    fun apply(context: Context, dnd: Boolean, mute: Boolean, vibrate: Boolean) {
        val state = context.getSharedPreferences("course_audio_ownership", Context.MODE_PRIVATE)
        val manager = context.getSystemService(NotificationManager::class.java)
        val audio = context.getSystemService(AudioManager::class.java)
        val priority = NotificationManager.INTERRUPTION_FILTER_PRIORITY
        if (manager != null) {
            val owns = state.contains("dndBefore")
            if (dnd && !owns && manager.isNotificationPolicyAccessGranted) {
                val before = manager.currentInterruptionFilter
                if (before != NotificationManager.INTERRUPTION_FILTER_UNKNOWN &&
                    state.edit().putInt("dndBefore", before).commit()) {
                    runCatching { manager.setInterruptionFilter(priority) }
                        .onFailure { state.edit().remove("dndBefore").apply() }
                }
            } else if (!dnd && owns) {
                if (manager.isNotificationPolicyAccessGranted) runCatching {
                    if (Build.VERSION.SDK_INT >= 35) {
                        manager.setInterruptionFilter(NotificationManager.INTERRUPTION_FILTER_ALL)
                    } else if (manager.currentInterruptionFilter == priority) {
                        manager.setInterruptionFilter(state.getInt("dndBefore", NotificationManager.INTERRUPTION_FILTER_ALL))
                    }
                }
                state.edit().remove("dndBefore").apply()
            }
        }
        if (audio == null || audio.isVolumeFixed) return
        val owns = state.contains("mediaBefore")
        if (mute && !owns) {
            val ringer = if (vibrate) AudioManager.RINGER_MODE_VIBRATE else AudioManager.RINGER_MODE_SILENT
            if (!state.edit().putInt("mediaBefore", audio.getStreamVolume(AudioManager.STREAM_MUSIC))
                    .putInt("ringerBefore", audio.ringerMode).putInt("ringerApplied", ringer).commit()) return
            runCatching { audio.setStreamVolume(AudioManager.STREAM_MUSIC, 0, 0) }
                .onFailure { state.edit().remove("mediaBefore").remove("ringerBefore").remove("ringerApplied").apply(); return }
            runCatching { audio.ringerMode = ringer }.onFailure { state.edit().remove("ringerApplied").apply() }
        } else if (!mute && owns) {
            runCatching {
                if (audio.getStreamVolume(AudioManager.STREAM_MUSIC) == 0) {
                    audio.setStreamVolume(AudioManager.STREAM_MUSIC, state.getInt("mediaBefore", 0), 0)
                }
            }
            runCatching {
                if (audio.ringerMode == state.getInt("ringerApplied", -1)) {
                    audio.ringerMode = state.getInt("ringerBefore", AudioManager.RINGER_MODE_NORMAL)
                }
            }
            state.edit().remove("mediaBefore").remove("ringerBefore").remove("ringerApplied").apply()
        }
    }
}
