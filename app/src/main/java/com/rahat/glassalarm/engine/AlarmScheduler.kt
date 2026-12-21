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
import com.rahat.glassalarm.widget.NextAlarmWidgetProvider
import org.json.JSONArray
import org.json.JSONObject
import java.util.Calendar

object AlarmScheduler {
    const val ACTION_TRIGGER_ALARM = "com.rahat.glassalarm.ACTION_TRIGGER_ALARM"
    const val EXTRA_ALARM_ID = "extra_alarm_id"
    const val EXTRA_ALARM_LABEL = "extra_alarm_label"
    const val EXTRA_ALARM_TIME = "extra_alarm_time"
    const val EXTRA_SNOOZE_MINUTES = "extra_snooze_minutes"
    const val EXTRA_RING_DURATION = "extra_ring_duration"
    const val EXTRA_VIBRATE = "extra_vibrate"
    const val EXTRA_IS_SNOOZE = "extra_is_snooze"
    const val EXTRA_SNOOZE_COUNT = "extra_snooze_count"

    private const val PENDING_SNOOZE_PREF_NAME = "glass_alarm_pending_snooze_v1"
    private const val KEY_PENDING_SNOOZES = "pending_snoozes_json"
    private const val SNOOZE_LABEL_SUFFIX = " (স্নুজ)"

    private fun mainRequestCode(alarmId: Int): Int = alarmId and 0x1FFFFFFF
    private fun snoozeRequestCode(alarmId: Int): Int = (alarmId and 0x1FFFFFFF) or 0x40000000
    private fun showRequestCode(alarmId: Int): Int = (alarmId and 0x1FFFFFFF) or 0x20000000

    private fun refreshWidget(context: Context) {
        runCatching { NextAlarmWidgetProvider.updateAll(context) }
    }

    fun canScheduleExact(context: Context): Boolean {
        val am = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return false
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) am.canScheduleExactAlarms() else true
    }

    /**
     * Schedules [alarm]'s next trigger (honouring a pending skip) with setAlarmClock.
     *
     * Returns true when the system state now matches the alarm: scheduled, or
     * cancelled because the alarm is disabled. Returns false when exact-alarm
     * permission is missing or scheduling otherwise fails, so callers can tell
     * the user honestly instead of assuming the alarm will ring.
     */
    fun scheduleAlarm(context: Context, alarm: AlarmItem): Boolean {
        if (!alarm.enabled) {
            cancelAlarm(context, alarm.id)
            return true
        }
        if (!canScheduleExact(context)) return false
        val am = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return false
        val settings = AlarmStore.loadSettings(context)
        val triggerAt = AlarmFormatters.nextTriggerMillis(alarm)
        if (triggerAt <= System.currentTimeMillis()) return false
        val (timeText, period) = AlarmFormatters.formatTime12h(alarm.hour24, alarm.minute)

        val intent = Intent(context, AlarmReceiver::class.java).apply {
            action = ACTION_TRIGGER_ALARM
            putExtra(EXTRA_ALARM_ID, alarm.id)
            putExtra(EXTRA_ALARM_LABEL, alarm.label)
            putExtra(EXTRA_ALARM_TIME, "$timeText $period")
            // Fixed primary snooze (5 min); per-alarm/global snooze values
            // from older versions no longer change ringing behaviour. The
            // ringing screen additionally offers 10/20/30-minute choices.
            putExtra(EXTRA_SNOOZE_MINUTES, AlarmRingingService.FIXED_SNOOZE_MINUTES)
            putExtra(EXTRA_RING_DURATION, alarm.customRingDurationMinutes ?: settings.ringDurationMinutes)
            putExtra(EXTRA_VIBRATE, alarm.vibrate)
            putExtra(EXTRA_IS_SNOOZE, false)
            putExtra(EXTRA_SNOOZE_COUNT, 0)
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
        return try {
            am.setAlarmClock(AlarmManager.AlarmClockInfo(triggerAt, showIntent), pending)
            refreshWidget(context)
            true
        } catch (_: SecurityException) {
            false
        } catch (_: Exception) {
            false
        }
    }

    /**
     * Schedules a snooze re-ring [snoozeMinutes] from now and persists it so a
     * reboot before it fires does not lose it. The label is kept exactly as the
     * alarm's own label; no "(স্নুজ)" suffix is ever appended (any legacy suffix
     * accumulated by older versions is stripped).
     *
     * [snoozeCount] is how many times this alarm has been snoozed including
     * this one. Returns false when exact-alarm permission is missing or
     * scheduling fails; nothing is persisted in that case.
     */
    fun scheduleSnooze(
        context: Context,
        alarmId: Int,
        label: String,
        snoozeMinutes: Int,
        ringDurationMinutes: Int,
        vibrate: Boolean,
        snoozeCount: Int = 0
    ): Boolean {
        val triggerAt = System.currentTimeMillis() + snoozeMinutes.coerceIn(1, 180) * 60_000L
        val pending = PendingSnooze(
            alarmId = alarmId,
            triggerAtMillis = triggerAt,
            snoozeCount = snoozeCount.coerceAtLeast(0),
            label = stripSnoozeSuffix(label),
            snoozeMinutes = snoozeMinutes.coerceIn(1, 180),
            ringDurationMinutes = ringDurationMinutes,
            vibrate = vibrate
        )
        if (!scheduleSnoozeAt(context, pending)) return false
        savePendingSnooze(context, pending)
        return true
    }

    /** Removes trailing "(স্নুজ)" markers left over from older versions; the real label is untouched. */
    fun stripSnoozeSuffix(label: String): String {
        var cleaned = label.trim()
        while (cleaned.endsWith(SNOOZE_LABEL_SUFFIX.trim())) {
            cleaned = cleaned.removeSuffix(SNOOZE_LABEL_SUFFIX.trim()).trim()
        }
        return cleaned.ifBlank { "অ্যালার্ম" }
    }

    fun cancelAlarm(context: Context, alarmId: Int) {
        clearPendingSnooze(context, alarmId)
        refreshWidget(context)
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

    /**
     * Re-applies every alarm after boot / time change / app update: clears
     * skip markers that are already in the past, schedules enabled alarms
     * whose next trigger is in the future, and restores pending snoozes.
     */
    fun rescheduleAll(context: Context) {
        val now = System.currentTimeMillis()
        val alarms = AlarmStore.loadAlarms(context)
        val cleaned = alarms.map { alarm ->
            val skip = alarm.skipNextTriggerMillis
            if (skip != null && skip <= now) alarm.copy(skipNextTriggerMillis = null) else alarm
        }
        if (cleaned != alarms) AlarmStore.saveAlarms(context, cleaned)
        cleaned
            .filter { it.enabled && AlarmFormatters.nextTriggerMillis(it, now) > now }
            .forEach { scheduleAlarm(context, it) }
        restorePendingSnoozes(context)
        refreshWidget(context)
    }

    // ---- Pending snooze persistence (survives reboot) ----

    private data class PendingSnooze(
        val alarmId: Int,
        val triggerAtMillis: Long,
        val snoozeCount: Int,
        val label: String,
        val snoozeMinutes: Int,
        val ringDurationMinutes: Int,
        val vibrate: Boolean
    )

    /**
     * Re-schedules persisted snoozes that are still in the future (called from
     * BootReceiver via [rescheduleAll]); ones whose moment already passed are
     * dropped instead of ringing late. A future snooze that cannot be
     * scheduled right now (e.g. exact-alarm permission revoked) stays
     * persisted so a later reschedule can still restore it.
     */
    fun restorePendingSnoozes(context: Context) {
        val now = System.currentTimeMillis()
        val pending = loadPendingSnoozes(context)
        if (pending.isEmpty()) return
        val future = pending.filter { it.triggerAtMillis > now }
        future.forEach { scheduleSnoozeAt(context, it) }
        if (future.size != pending.size) savePendingSnoozes(context, future)
    }

    /** Drops any persisted snooze for [alarmId] (dismissed, fired, disabled or deleted). */
    fun clearPendingSnooze(context: Context, alarmId: Int) {
        val pending = loadPendingSnoozes(context)
        val remaining = pending.filter { it.alarmId != alarmId }
        if (remaining.size != pending.size) savePendingSnoozes(context, remaining)
    }

    private fun scheduleSnoozeAt(context: Context, pending: PendingSnooze): Boolean {
        if (!canScheduleExact(context)) return false
        val am = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return false
        if (pending.triggerAtMillis <= System.currentTimeMillis()) return false
        val cal = Calendar.getInstance().apply { timeInMillis = pending.triggerAtMillis }
        val (t, p) = AlarmFormatters.formatTime12h(
            cal.get(Calendar.HOUR_OF_DAY),
            cal.get(Calendar.MINUTE)
        )

        val intent = Intent(context, AlarmReceiver::class.java).apply {
            action = ACTION_TRIGGER_ALARM
            putExtra(EXTRA_ALARM_ID, pending.alarmId)
            putExtra(EXTRA_ALARM_LABEL, pending.label)
            putExtra(EXTRA_ALARM_TIME, "$t $p")
            putExtra(EXTRA_SNOOZE_MINUTES, pending.snoozeMinutes)
            putExtra(EXTRA_RING_DURATION, pending.ringDurationMinutes)
            putExtra(EXTRA_VIBRATE, pending.vibrate)
            putExtra(EXTRA_IS_SNOOZE, true)
            putExtra(EXTRA_SNOOZE_COUNT, pending.snoozeCount)
        }
        val pendingIntent = PendingIntent.getBroadcast(
            context,
            snoozeRequestCode(pending.alarmId),
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val showIntent = PendingIntent.getActivity(
            context,
            showRequestCode(pending.alarmId),
            Intent(context, MainActivity::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        return try {
            am.setAlarmClock(AlarmManager.AlarmClockInfo(pending.triggerAtMillis, showIntent), pendingIntent)
            true
        } catch (_: SecurityException) {
            false
        } catch (_: Exception) {
            false
        }
    }

    private fun savePendingSnooze(context: Context, pending: PendingSnooze) {
        val all = loadPendingSnoozes(context).filter { it.alarmId != pending.alarmId } + pending
        savePendingSnoozes(context, all)
    }

    private fun loadPendingSnoozes(context: Context): List<PendingSnooze> {
        val prefs = context.getSharedPreferences(PENDING_SNOOZE_PREF_NAME, Context.MODE_PRIVATE)
        val raw = prefs.getString(KEY_PENDING_SNOOZES, null) ?: return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val o = arr.getJSONObject(i)
                    add(
                        PendingSnooze(
                            alarmId = o.getInt("alarmId"),
                            triggerAtMillis = o.getLong("triggerAtMillis"),
                            snoozeCount = o.optInt("snoozeCount", 0),
                            label = o.optString("label", "অ্যালার্ম"),
                            snoozeMinutes = o.optInt("snoozeMinutes", AlarmRingingService.FIXED_SNOOZE_MINUTES),
                            ringDurationMinutes = o.optInt("ringDurationMinutes", 5),
                            vibrate = o.optBoolean("vibrate", true)
                        )
                    )
                }
            }
        }.getOrDefault(emptyList())
    }

    private fun savePendingSnoozes(context: Context, pending: List<PendingSnooze>) {
        val arr = JSONArray()
        pending.forEach { p ->
            arr.put(
                JSONObject().apply {
                    put("alarmId", p.alarmId)
                    put("triggerAtMillis", p.triggerAtMillis)
                    put("snoozeCount", p.snoozeCount)
                    put("label", p.label)
                    put("snoozeMinutes", p.snoozeMinutes)
                    put("ringDurationMinutes", p.ringDurationMinutes)
                    put("vibrate", p.vibrate)
                }
            )
        }
        context.getSharedPreferences(PENDING_SNOOZE_PREF_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_PENDING_SNOOZES, arr.toString())
            .apply()
    }
}
