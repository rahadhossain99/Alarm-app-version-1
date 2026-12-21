package com.rahat.glassalarm.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.util.TypedValue
import android.widget.RemoteViews
import com.rahat.glassalarm.MainActivity
import com.rahat.glassalarm.R
import com.rahat.glassalarm.data.AlarmFormatters
import com.rahat.glassalarm.data.AlarmStore

/**
 * Home-screen widget showing the next enabled alarm and how long is left.
 * Refreshes every 30 minutes via updatePeriodMillis; call [updateAll] after
 * alarms change for an immediate refresh.
 */
class NextAlarmWidgetProvider : AppWidgetProvider() {

    override fun onUpdate(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetIds: IntArray
    ) {
        val views = buildViews(context)
        appWidgetIds.forEach { id -> appWidgetManager.updateAppWidget(id, views) }
    }

    companion object {
        /** Immediately refresh every placed instance of this widget. */
        fun updateAll(context: Context) {
            val manager = AppWidgetManager.getInstance(context)
            val ids = manager.getAppWidgetIds(
                ComponentName(context, NextAlarmWidgetProvider::class.java)
            )
            if (ids.isEmpty()) return
            val views = buildViews(context)
            ids.forEach { id -> manager.updateAppWidget(id, views) }
        }

        private fun buildViews(context: Context): RemoteViews {
            val views = RemoteViews(context.packageName, R.layout.widget_next_alarm)

            val now = System.currentTimeMillis()
            val next = runCatching { AlarmStore.loadAlarms(context) }
                .getOrDefault(emptyList())
                .filter { it.enabled }
                .map { alarm -> alarm to AlarmFormatters.nextTriggerMillis(alarm, now) }
                .minByOrNull { it.second }

            if (next == null) {
                views.setTextViewText(R.id.widget_time, "কোনো অ্যালার্ম চালু নেই")
                views.setTextViewTextSize(
                    R.id.widget_time,
                    TypedValue.COMPLEX_UNIT_SP,
                    17f
                )
                views.setTextViewText(R.id.widget_subtitle, "অ্যালার্ম চালু করতে ট্যাপ করুন")
            } else {
                val (alarm, triggerAt) = next
                val (timeText, period) = AlarmFormatters.formatTime12h(alarm.hour24, alarm.minute)
                views.setTextViewText(R.id.widget_time, "${toBengaliDigits(timeText)} $period")
                views.setTextViewTextSize(
                    R.id.widget_time,
                    TypedValue.COMPLEX_UNIT_SP,
                    28f
                )
                val until = AlarmFormatters.formatTimeUntilBn(triggerAt, now)
                views.setTextViewText(
                    R.id.widget_subtitle,
                    if (alarm.label.isBlank()) until else "${alarm.label} • $until"
                )
            }

            val openApp = PendingIntent.getActivity(
                context,
                0,
                Intent(context, MainActivity::class.java).apply {
                    flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
                },
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            views.setOnClickPendingIntent(R.id.widget_root, openApp)
            return views
        }

        private fun toBengaliDigits(text: String): String =
            text.map { ch ->
                if (ch in '0'..'9') AlarmFormatters.toBengaliNumber(ch - '0') else ch.toString()
            }.joinToString("")
    }
}
