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
    const val EXTRA_ALARM_ID = "extra_alarm_id"
    const val EXTRA_ALARM_LABEL = "extra_alarm_label"
    const val EXTRA_ALARM_TIME = "extra_alarm_time"
    const val EXTRA_SNOOZE_MINUTES = "extra_snooze_minutes"
    const val EXTRA_RING_DURATION = "extra_ring_duration"
    const val EXTRA_VIBRATE = "extra_vibrate"
    const val EXTRA_IS_SNOOZE = "extra_is_snooze"

    private fun mainRequestCode(alarmId: Int): Int = alarmId and 0x1FFFFFFF
    private fun snoozeRequestCode(alarmId: Int): Int = (alarmId and 0x1FFFFFFF) or 0x40000000
    private fun showRequestCode(alarmId: Int): Int = (alarmId and 0x1FFFFFFF) or 0x20000000

    fun canScheduleExact(context: Context): Boolean {
        val am = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return false
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) am.canScheduleExactAlarms() else true
    }

    fun scheduleAlarm(context: Context, alarm: AlarmItem) {
        if (!alarm.enabled) {
            cancelAlarm(context, alarm.id)
            return
        }
        val am = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
        val settings = AlarmStore.loadSettings(context)
        val triggerAt = AlarmFormatters.nextTriggerMillis(alarm)
        val (timeText, period) = AlarmFormatters.formatTime12h(alarm.hour24, alarm.minute)

        val intent = Intent(context, AlarmReceiver::class.java).apply {
            action = ACTION_TRIGGER_ALARM
            putExtra(EXTRA_ALARM_ID, alarm.id)
            putExtra(EXTRA_ALARM_LABEL, alarm.label)
            putExtra(EXTRA_ALARM_TIME, "$timeText $period")
            // Single primary snooze: per-alarm override if explicitly set, otherwise global primarySnoozeMinutes
            putExtra(EXTRA_SNOOZE_MINUTES, alarm.customSnoozeMinutes ?: settings.primarySnoozeMinutes)
            putExtra(EXTRA_RING_DURATION, alarm.customRingDurationMinutes ?: settings.ringDurationMinutes)
            putExtra(EXTRA_VIBRATE, alarm.vibrate)
            putExtra(EXTRA_IS_SNOOZE, false)
        }
        val pending = PendingIntent.getBroadcast(
            context,
            mainRequestCode(alarm.id),
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val showIntent = PendingIntent.getActivity(
            context,
            showRequestCode(alarm.id),
            Intent(context, MainActivity::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        runCatching {
            am.setAlarmClock(AlarmManager.AlarmClockInfo(triggerAt, showIntent), pending)
        }
    }

    fun scheduleSnooze(
        context: Context,
        alarmId: Int,
        label: String,
        snoozeMinutes: Int,
        ringDurationMinutes: Int,
        vibrate: Boolean
    ) {
        val am = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
        val triggerAt = System.currentTimeMillis() + snoozeMinutes.coerceIn(1, 180) * 60_000L
        val cal = java.util.Calendar.getInstance().apply { timeInMillis = triggerAt }
        val (t, p) = AlarmFormatters.formatTime12h(cal.get(java.util.Calendar.HOUR_OF_DAY), cal.get(java.util.Calendar.MINUTE))

        val intent = Intent(context, AlarmReceiver::class.java).apply {
            action = ACTION_TRIGGER_ALARM
            putExtra(EXTRA_ALARM_ID, alarmId)
            putExtra(EXTRA_ALARM_LABEL, "$label (স্নুজ)")
            putExtra(EXTRA_ALARM_TIME, "$t $p")
            putExtra(EXTRA_SNOOZE_MINUTES, snoozeMinutes)
            putExtra(EXTRA_RING_DURATION, ringDurationMinutes)
            putExtra(EXTRA_VIBRATE, vibrate)
            putExtra(EXTRA_IS_SNOOZE, true)
        }
        val pending = PendingIntent.getBroadcast(
            context,
            snoozeRequestCode(alarmId),
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val showIntent = PendingIntent.getActivity(
            context,
            showRequestCode(alarmId),
            Intent(context, MainActivity::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        runCatching {
            am.setAlarmClock(AlarmManager.AlarmClockInfo(triggerAt, showIntent), pending)
        }
    }

    fun cancelAlarm(context: Context, alarmId: Int) {
        val am = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
        val baseIntent = Intent(context, AlarmReceiver::class.java).apply { action = ACTION_TRIGGER_ALARM }
        listOf(mainRequestCode(alarmId), snoozeRequestCode(alarmId)).forEach { code ->
            val pending = PendingIntent.getBroadcast(
                context,
                code,
                baseIntent,
                PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE
            )
            if (pending != null) {
                am.cancel(pending)
                pending.cancel()
            }
        }
    }

    fun rescheduleAll(context: Context) {
        AlarmStore.loadAlarms(context).filter { it.enabled }.forEach { scheduleAlarm(context, it) }
    }
}
