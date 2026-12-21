package com.rahat.glassalarm.engine

import android.content.Context
import android.media.AudioManager

/** Checks on the system alarm stream volume, so the UI can warn before an alarm rings silently. */
object AlarmVolume {

    /** True when the alarm stream volume is at zero and a ringing alarm would make no sound. */
    fun isAlarmVolumeZero(context: Context): Boolean {
        val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
            ?: return false
        return runCatching {
            audioManager.getStreamVolume(AudioManager.STREAM_ALARM) <= 0
        }.getOrDefault(false)
    }
}
