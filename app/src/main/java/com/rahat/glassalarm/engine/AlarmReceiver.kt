package com.rahat.glassalarm.engine

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.PowerManager
import androidx.core.content.ContextCompat
import com.rahat.glassalarm.data.AlarmStore

class AlarmReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val pm = context.getSystemService(Context.POWER_SERVICE) as? PowerManager
        val wakeLock = pm?.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "glassalarm:receiver")
        wakeLock?.acquire(10_000L)

        try {
            val alarmId = intent.getIntExtra(AlarmScheduler.EXTRA_ALARM_ID, -1)
            val isSnooze = intent.getBooleanExtra(AlarmScheduler.EXTRA_IS_SNOOZE, false)

            // Immediately reschedule next occurrence for repeating alarms
            if (alarmId > 0 && !isSnooze) {
                val matched = AlarmStore.loadAlarms(context).firstOrNull { it.id == alarmId }
                if (matched != null && matched.enabled && matched.repeatDays.isNotEmpty()) {
                    AlarmScheduler.scheduleAlarm(context, matched)
                }
            }

            val serviceIntent = Intent(context, AlarmRingingService::class.java).apply {
                action = AlarmRingingService.ACTION_START
                putExtra(AlarmScheduler.EXTRA_ALARM_ID, alarmId)
                putExtra(AlarmScheduler.EXTRA_ALARM_LABEL, intent.getStringExtra(AlarmScheduler.EXTRA_ALARM_LABEL) ?: "অ্যালার্ম")
                putExtra(AlarmScheduler.EXTRA_ALARM_TIME, intent.getStringExtra(AlarmScheduler.EXTRA_ALARM_TIME) ?: "")
                putExtra(AlarmScheduler.EXTRA_SNOOZE_MINUTES, intent.getIntExtra(AlarmScheduler.EXTRA_SNOOZE_MINUTES, 30))
                putExtra(AlarmScheduler.EXTRA_RING_DURATION, intent.getIntExtra(AlarmScheduler.EXTRA_RING_DURATION, 5))
                putExtra(AlarmScheduler.EXTRA_VIBRATE, intent.getBooleanExtra(AlarmScheduler.EXTRA_VIBRATE, true))
            }
            ContextCompat.startForegroundService(context, serviceIntent)
        } finally {
            if (wakeLock?.isHeld == true) wakeLock.release()
        }
    }
}

class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        when (intent.action) {
            Intent.ACTION_BOOT_COMPLETED,
            Intent.ACTION_LOCKED_BOOT_COMPLETED,
            Intent.ACTION_TIME_CHANGED,
            Intent.ACTION_TIMEZONE_CHANGED,
            Intent.ACTION_MY_PACKAGE_REPLACED -> AlarmScheduler.rescheduleAll(context)
        }
    }
}
