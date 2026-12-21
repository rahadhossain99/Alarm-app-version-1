package com.rahat.glassalarm.engine

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import com.rahat.glassalarm.MainActivity
import com.rahat.glassalarm.data.AlarmFormatters
import com.rahat.glassalarm.data.AlarmItem
import com.rahat.glassalarm.data.AlarmStore

object AlarmScheduler {

    const val ACTION_TRIGGER_ALARM = "com.rahat.glassalarm.ACTION_TRIGGER_ALARM"
    const val ACTION_DISMISS_ALARM = "com.rahat.glassalarm.ACTION_DISMISS_ALARM"
    const val ACTION_SNOOZE_PRIMARY = "com.rahat.glassalarm.ACTION_SNOOZE_PRIMARY"
    const val ACTION_SNOOZE_SECONDARY = "com.rahat.glassalarm.ACTION_SNOOZE_SECONDARY"

    const val EXTRA_ALARM_ID = "extra_alarm_id"
    const val EXTRA_ALARM_LABEL = "extra_alarm_label"
    const val EXTRA_ALARM_TIME = "extra_alarm_time"
    const val EXTRA_SNOOZE_MINUTES = "extra_snooze_minutes"
    const val EXTRA_RING_DURATION = "extra_ring_duration"
    const val EXTRA_VIBRATE = "extra_vibrate"

    fun canScheduleExact(context: Context): Boolean {
        val am = context.getSystemService(AlarmManager::class.java) ?: return false
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) am.canScheduleExactAlarms() else true
    }

    fun scheduleAlarm(context: Context, alarm: AlarmItem): Long {
        val am = context.getSystemService(AlarmManager::class.java) ?: return 0L
        val settings = AlarmStore.loadSettings(context)
        val triggerAt = AlarmFormatters.nextTriggerMillis(alarm)
        val (timeText, period) = AlarmFormatters.formatTime12h(alarm.hour24, alarm.minute)
        val snoozeMin = alarm.customSnoozeMinutes ?: settings.primarySnoozeMinutes
        val durationMin = alarm.customRingDurationMinutes ?: settings.ringDurationMinutes

        val triggerIntent = Intent(context, AlarmReceiver::class.java).apply {
            action = ACTION_TRIGGER_ALARM
            putExtra(EXTRA_ALARM_ID, alarm.id)
            putExtra(EXTRA_ALARM_LABEL, alarm.label)
            putExtra(EXTRA_ALARM_TIME, "$timeText $period")
            putExtra(EXTRA_SNOOZE_MINUTES, snoozeMin)
            putExtra(EXTRA_RING_DURATION, durationMin)
            putExtra(EXTRA_VIBRATE, alarm.vibrate)
        }

        val pi = PendingIntent.getBroadcast(
            context,
            alarm.id,
            triggerIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val showIntent = PendingIntent.getActivity(
            context,
            alarm.id,
            Intent(context, MainActivity::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        runCatching {
            if (canScheduleExact(context)) {
                val info = AlarmManager.AlarmClockInfo(triggerAt, showIntent)
                am.setAlarmClock(info, pi)
            } else {
                am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAt, pi)
            }
        }
        return triggerAt
    }

    fun scheduleSnooze(
        context: Context,
        alarmId: Int,
        label: String,
        snoozeMinutes: Int,
        ringDurationMinutes: Int,
        vibrate: Boolean
    ): Long {
        val am = context.getSystemService(AlarmManager::class.java) ?: return 0L
        val triggerAt = System.currentTimeMillis() + snoozeMinutes.coerceIn(1, 180) * 60_000L
        val cal = java.util.Calendar.getInstance().apply { timeInMillis = triggerAt }
        val (timeText, period) = AlarmFormatters.formatTime12h(
            cal.get(java.util.Calendar.HOUR_OF_DAY),
            cal.get(java.util.Calendar.MINUTE)
        )

        val triggerIntent = Intent(context, AlarmReceiver::class.java).apply {
            action = ACTION_TRIGGER_ALARM
            putExtra(EXTRA_ALARM_ID, alarmId)
            putExtra(EXTRA_ALARM_LABEL, "$label (স্নুজ)")
            putExtra(EXTRA_ALARM_TIME, "$timeText $period")
            putExtra(EXTRA_SNOOZE_MINUTES, snoozeMinutes)
            putExtra(EXTRA_RING_DURATION, ringDurationMinutes)
            putExtra(EXTRA_VIBRATE, vibrate)
        }

        val pi = PendingIntent.getBroadcast(
            context,
            alarmId + 50_000,
            triggerIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val showIntent = PendingIntent.getActivity(
            context,
            alarmId + 50_000,
            Intent(context, MainActivity::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        runCatching {
            if (canScheduleExact(context)) {
                am.setAlarmClock(AlarmManager.AlarmClockInfo(triggerAt, showIntent), pi)
            } else {
                am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAt, pi)
            }
        }
        return triggerAt
    }

    fun cancelAlarm(context: Context, alarmId: Int) {
        val am = context.getSystemService(AlarmManager::class.java) ?: return
        listOf(alarmId, alarmId + 50_000).forEach { reqCode ->
            val intent = Intent(context, AlarmReceiver::class.java).apply {
                action = ACTION_TRIGGER_ALARM
            }
            val pi = PendingIntent.getBroadcast(
                context,
                reqCode,
                intent,
                PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE
            )
            if (pi != null) {
                am.cancel(pi)
                pi.cancel()
            }
        }
    }

    fun rescheduleAll(context: Context) {
        AlarmStore.loadAlarms(context)
            .filter { it.enabled }
            .forEach { scheduleAlarm(context, it) }
    }
}
