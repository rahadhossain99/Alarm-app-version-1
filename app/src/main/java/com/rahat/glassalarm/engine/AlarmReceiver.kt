package com.rahat.glassalarm.engine

import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.rahat.glassalarm.data.AlarmFormatters
import com.rahat.glassalarm.data.AlarmStore

class AlarmReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val action = intent.action ?: return
        val alarmId = intent.getIntExtra(AlarmScheduler.EXTRA_ALARM_ID, 101)
        val label = intent.getStringExtra(AlarmScheduler.EXTRA_ALARM_LABEL) ?: "অ্যালার্ম"
        val timeText = intent.getStringExtra(AlarmScheduler.EXTRA_ALARM_TIME) ?: ""
        val settings = AlarmStore.loadSettings(context)
        val snoozeMin = intent.getIntExtra(AlarmScheduler.EXTRA_SNOOZE_MINUTES, settings.primarySnoozeMinutes)
        val ringDuration = intent.getIntExtra(AlarmScheduler.EXTRA_RING_DURATION, settings.ringDurationMinutes)
        val vibrate = intent.getBooleanExtra(AlarmScheduler.EXTRA_VIBRATE, true)

        when (action) {
            AlarmScheduler.ACTION_TRIGGER_ALARM -> {
                val svcIntent = Intent(context, AlarmRingingService::class.java).apply {
                    putExtra(AlarmScheduler.EXTRA_ALARM_ID, alarmId)
                    putExtra(AlarmScheduler.EXTRA_ALARM_LABEL, label)
                    putExtra(AlarmScheduler.EXTRA_ALARM_TIME, timeText)
                    putExtra(AlarmScheduler.EXTRA_SNOOZE_MINUTES, snoozeMin)
                    putExtra(AlarmScheduler.EXTRA_RING_DURATION, ringDuration)
                    putExtra(AlarmScheduler.EXTRA_VIBRATE, vibrate)
                }
                ContextCompat.startForegroundService(context, svcIntent)

                // Re-schedule repeating alarms automatically
                val allAlarms = AlarmStore.loadAlarms(context)
                val matched = allAlarms.find { it.id == alarmId }
                if (matched != null && matched.enabled) {
                    if (matched.repeatDays.isNotEmpty()) {
                        AlarmScheduler.scheduleAlarm(context, matched)
                    } else {
                        val updated = allAlarms.map { if (it.id == alarmId) it.copy(enabled = false) else it }
                        AlarmStore.saveAlarms(context, updated)
                    }
                }
            }

            AlarmScheduler.ACTION_DISMISS_ALARM -> {
                context.stopService(Intent(context, AlarmRingingService::class.java))
                context.getSystemService(NotificationManager::class.java)?.cancel(AlarmRingingService.NOTIFICATION_ID)
            }

            AlarmScheduler.ACTION_SNOOZE_PRIMARY,
            AlarmScheduler.ACTION_SNOOZE_SECONDARY -> {
                val mins = if (action == AlarmScheduler.ACTION_SNOOZE_PRIMARY) {
                    snoozeMin
                } else {
                    settings.secondarySnoozeMinutes
                }
                context.stopService(Intent(context, AlarmRingingService::class.java))
                AlarmScheduler.scheduleSnooze(
                    context = context,
                    alarmId = alarmId,
                    label = label.removeSuffix(" (স্নুজ)"),
                    snoozeMinutes = mins,
                    ringDurationMinutes = ringDuration,
                    vibrate = vibrate
                )
                postSnoozeConfirmation(context, label.removeSuffix(" (স্নুজ)"), mins)
            }
        }
    }

    private fun postSnoozeConfirmation(context: Context, label: String, mins: Int) {
        val nm = context.getSystemService(NotificationManager::class.java) ?: return
        val chId = "glass_alarm_status"
        val ch = NotificationChannel(chId, "অ্যালার্ম স্ট্যাটাস", NotificationManager.IMPORTANCE_LOW)
        nm.createNotificationChannel(ch)
        val notif = NotificationCompat.Builder(context, chId)
            .setSmallIcon(android.R.drawable.ic_lock_idle_alarm)
            .setContentTitle("স্নুজ চালু হয়েছে")
            .setContentText("$label — ${AlarmFormatters.formatMinutesBn(mins)} পর আবার বাজবে")
            .setAutoCancel(true)
            .build()
        nm.notify(AlarmRingingService.STATUS_NOTIFICATION_ID, notif)
    }
}

class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action == Intent.ACTION_BOOT_COMPLETED ||
            intent.action == Intent.ACTION_LOCKED_BOOT_COMPLETED
        ) {
            AlarmScheduler.rescheduleAll(context)
        }
    }
}
