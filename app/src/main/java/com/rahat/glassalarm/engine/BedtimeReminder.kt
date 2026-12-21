package com.rahat.glassalarm.engine

import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import com.rahat.glassalarm.MainActivity
import com.rahat.glassalarm.data.AlarmSettings
import com.rahat.glassalarm.data.AlarmStore
import java.util.Calendar

/**
 * Daily bedtime reminder: schedules one alarm for the next bedtime; when it
 * fires, [BedtimeReminderReceiver] posts a notification and reschedules the
 * following day. Call [schedule] whenever settings change and after boot.
 */
object BedtimeReminder {

    private const val REQUEST_CODE = 77001
    private const val NOTIFICATION_ID = 77002
    private const val CHANNEL_ID = "bedtime_reminder"

    fun schedule(context: Context, settings: AlarmSettings) {
        if (!settings.bedtimeReminderEnabled) {
            cancel(context)
            return
        }
        val alarmManager =
            context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
        val triggerAt = nextBedtimeMillis(settings.bedtimeHour, settings.bedtimeMinute)
        val pending = pendingIntent(context)

        val canExact = Build.VERSION.SDK_INT < Build.VERSION_CODES.S ||
            alarmManager.canScheduleExactAlarms()
        if (canExact) {
            val scheduled = runCatching {
                alarmManager.setExactAndAllowWhileIdle(
                    AlarmManager.RTC_WAKEUP,
                    triggerAt,
                    pending
                )
            }.isSuccess
            if (scheduled) return
        }
        // Inexact fallback: still fires (possibly a little late) instead of crashing.
        runCatching {
            alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAt, pending)
        }
    }

    fun cancel(context: Context) {
        val alarmManager =
            context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
        val pending = pendingIntent(context)
        runCatching { alarmManager.cancel(pending) }
        pending.cancel()
    }

    internal fun showNotification(context: Context) {
        val notificationManager =
            context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
                ?: return
        val channel = NotificationChannel(
            CHANNEL_ID,
            "ঘুমের রিমাইন্ডার",
            NotificationManager.IMPORTANCE_DEFAULT
        ).apply {
            description = "প্রতিদিন ঘুমানোর সময় মনে করিয়ে দেয়"
        }
        notificationManager.createNotificationChannel(channel)

        val openApp = PendingIntent.getActivity(
            context,
            REQUEST_CODE,
            Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_lock_idle_alarm)
            .setContentTitle("ঘুমানোর সময় হয়েছে")
            .setContentText("ফোনটা রেখে বিশ্রাম নিন। শুভ রাত্রি!")
            .setContentIntent(openApp)
            .setAutoCancel(true)
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .build()

        // Silently does nothing if the notification permission was not granted.
        if (NotificationManagerCompat.from(context).areNotificationsEnabled()) {
            runCatching { notificationManager.notify(NOTIFICATION_ID, notification) }
        }
    }

    private fun pendingIntent(context: Context): PendingIntent =
        PendingIntent.getBroadcast(
            context,
            REQUEST_CODE,
            Intent(context, BedtimeReminderReceiver::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

    private fun nextBedtimeMillis(hour: Int, minute: Int): Long {
        val now = System.currentTimeMillis()
        val calendar = Calendar.getInstance().apply {
            timeInMillis = now
            set(Calendar.HOUR_OF_DAY, hour.coerceIn(0, 23))
            set(Calendar.MINUTE, minute.coerceIn(0, 59))
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        if (calendar.timeInMillis <= now) {
            calendar.add(Calendar.DAY_OF_YEAR, 1)
        }
        return calendar.timeInMillis
    }
}

class BedtimeReminderReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        val settings = runCatching { AlarmStore.loadSettings(context) }.getOrNull() ?: return
        if (!settings.bedtimeReminderEnabled) return
        BedtimeReminder.showNotification(context)
        // Chain the next day's reminder.
        BedtimeReminder.schedule(context, settings)
    }
}
