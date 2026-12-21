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
            // Scheduled triggers always carry EXTRA_IS_SNOOZE; the in-app
            // "test ring" broadcast does not, so a test ring never disables
            // or reschedules the real alarm.
            val isScheduledTrigger = intent.hasExtra(AlarmScheduler.EXTRA_IS_SNOOZE)

            if (alarmId > 0 && isScheduledTrigger) {
                if (isSnooze) {
                    // This snooze has fired; it is no longer pending. The
                    // underlying alarm is left exactly as it is, so snoozing
                    // a one-time alarm does not disable it twice or revive it.
                    AlarmScheduler.clearPendingSnooze(context, alarmId)
                } else {
                    onMainAlarmFired(context, alarmId)
                }
            }

            val serviceIntent = Intent(context, AlarmRingingService::class.java).apply {
                action = AlarmRingingService.ACTION_START
                putExtra(AlarmScheduler.EXTRA_ALARM_ID, alarmId)
                putExtra(
                    AlarmScheduler.EXTRA_ALARM_LABEL,
                    AlarmScheduler.stripSnoozeSuffix(
                        intent.getStringExtra(AlarmScheduler.EXTRA_ALARM_LABEL) ?: "অ্যালার্ম"
                    )
                )
                putExtra(AlarmScheduler.EXTRA_ALARM_TIME, intent.getStringExtra(AlarmScheduler.EXTRA_ALARM_TIME) ?: "")
                putExtra(
                    AlarmScheduler.EXTRA_SNOOZE_MINUTES,
                    intent.getIntExtra(
                        AlarmScheduler.EXTRA_SNOOZE_MINUTES,
                        AlarmRingingService.FIXED_SNOOZE_MINUTES
                    )
                )
                putExtra(AlarmScheduler.EXTRA_RING_DURATION, intent.getIntExtra(AlarmScheduler.EXTRA_RING_DURATION, 5))
                putExtra(AlarmScheduler.EXTRA_VIBRATE, intent.getBooleanExtra(AlarmScheduler.EXTRA_VIBRATE, true))
                putExtra(AlarmScheduler.EXTRA_IS_SNOOZE, isSnooze)
                putExtra(AlarmScheduler.EXTRA_SNOOZE_COUNT, intent.getIntExtra(AlarmScheduler.EXTRA_SNOOZE_COUNT, 0))
            }
            ContextCompat.startForegroundService(context, serviceIntent)
        } finally {
            if (wakeLock?.isHeld == true) wakeLock.release()
        }
    }

    /**
     * A real (non-snooze) trigger just fired: a one-time alarm turns itself
     * off in the store so it does not ring again tomorrow, while a repeating
     * alarm immediately schedules its next occurrence. An expired skip marker
     * is cleared either way.
     */
    private fun onMainAlarmFired(context: Context, alarmId: Int) {
        val alarms = AlarmStore.loadAlarms(context)
        val matched = alarms.firstOrNull { it.id == alarmId } ?: return
        val now = System.currentTimeMillis()
        val skipExpired = matched.skipNextTriggerMillis?.let { it <= now } == true

        if (matched.repeatDays.isEmpty()) {
            if (matched.enabled || skipExpired) {
                val updated = matched.copy(enabled = false, skipNextTriggerMillis = null)
                AlarmStore.saveAlarms(
                    context,
                    alarms.map { if (it.id == alarmId) updated else it }
                )
            }
            return
        }

        val effective = if (skipExpired) matched.copy(skipNextTriggerMillis = null) else matched
        if (skipExpired) {
            AlarmStore.saveAlarms(
                context,
                alarms.map { if (it.id == alarmId) effective else it }
            )
        }
        if (effective.enabled) {
            AlarmScheduler.scheduleAlarm(context, effective)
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
            Intent.ACTION_MY_PACKAGE_REPLACED -> {
                // rescheduleAll also restores persisted pending snoozes that
                // are still in the future and drops ones already past.
                AlarmScheduler.rescheduleAll(context)
                runCatching { BedtimeReminder.schedule(context, AlarmStore.loadSettings(context)) }
            }
        }
    }
}
