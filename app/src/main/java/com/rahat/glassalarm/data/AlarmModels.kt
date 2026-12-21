package com.rahat.glassalarm.data

import android.content.Context
import androidx.compose.runtime.Immutable
import com.rahat.glassalarm.engine.AlarmToneCatalog
import com.rahat.glassalarm.engine.ToneCategory
import org.json.JSONArray
import org.json.JSONObject
import java.util.Calendar
import java.util.Locale

@Immutable
data class AlarmItem(
    val id: Int,
    val hour24: Int,
    val minute: Int,
    val label: String,
    val enabled: Boolean,
    val repeatDays: Set<Int> = emptySet(),
    val customSnoozeMinutes: Int? = null,
    val customRingDurationMinutes: Int? = null,
    val vibrate: Boolean = true,
    /** Trigger moment (epoch millis) the user chose to skip once; null = no skip pending. */
    val skipNextTriggerMillis: Long? = null
)

/**
 * Fixed ringing behaviour (v2.5.0): the primary snooze is always 5 minutes
 * (power button, volume keys, notification and the main ringing-screen
 * button; 10/20/30 minutes are offered as secondary choices on the ringing
 * screen only), gradual volume is always on, and the power button always
 * snoozes. The [primarySnoozeMinutes], [gradualVolume] and
 * [powerButtonAction] fields are kept only so existing references compile;
 * [AlarmStore.loadSettings] forces them to the fixed values, so a value
 * saved by an older version can never override the fixed behaviour.
 */
@Immutable
data class AlarmSettings(
    val ringDurationMinutes: Int = 5,
    val primarySnoozeMinutes: Int = 5,
    val gradualVolume: Boolean = true,
    val powerButtonAction: PowerButtonAction = PowerButtonAction.SNOOZE,
    val selectedRingtoneUri: String = AlarmToneCatalog.defaultTone.uriString,
    val selectedRingtoneTitle: String = AlarmToneCatalog.defaultTone.titleBn,
    val hapticsEnabled: Boolean = true,
    val darkTheme: Boolean = false,
    /** "SYSTEM", "LIGHT" or "DARK". */
    val appearanceMode: String = "SYSTEM",
    /** Maximum number of times a ringing alarm may be snoozed before snooze is refused. */
    val maxSnoozeCount: Int = 3,
    val bedtimeReminderEnabled: Boolean = false,
    val bedtimeHour: Int = 23,
    val bedtimeMinute: Int = 0
)

enum class PowerButtonAction(val labelBn: String) {
    SNOOZE("স্নুজ করুন"),
    DISMISS("বন্ধ করুন"),
    NONE("কিছুই না")
}

enum class AlarmTab(val labelBn: String) {
    ALARMS("অ্যালার্ম"),
    SOUNDS("সাউন্ড"),
    SETTINGS("সেটিংস")
}

@Immutable
data class ToneOption(
    val title: String,
    val uriString: String,
    val subtitle: String,
    val category: ToneCategory = ToneCategory.MELODY,
    val durationLabel: String = "লুপ",
    val accentHex: Long = 0xFF00C853,
    val badgeBgHex: Long = 0x2200C853,
    val isBuiltIn: Boolean = false
)

object AlarmFormatters {
    val ALLOWED_SNOOZE_MINUTES = listOf(5, 10, 15, 20, 30, 45, 60, 90, 120)
    val ALLOWED_RING_DURATIONS = listOf(1, 2, 3, 5, 10, 15)

    private val bnDigits = charArrayOf('০', '১', '২', '৩', '৪', '৫', '৬', '৭', '৮', '৯')
    private val dayLabelsShort = mapOf(
        Calendar.SATURDAY to "শনি",
        Calendar.SUNDAY to "রবি",
        Calendar.MONDAY to "সোম",
        Calendar.TUESDAY to "মঙ্গল",
        Calendar.WEDNESDAY to "বুধ",
        Calendar.THURSDAY to "বৃহঃ",
        Calendar.FRIDAY to "শুক্র"
    )
    private val orderedDays = listOf(
        Calendar.SATURDAY,
        Calendar.SUNDAY,
        Calendar.MONDAY,
        Calendar.TUESDAY,
        Calendar.WEDNESDAY,
        Calendar.THURSDAY,
        Calendar.FRIDAY
    )

    fun toBengaliNumber(value: Int): String =
        value.toString().map { ch -> if (ch in '0'..'9') bnDigits[ch - '0'] else ch }.joinToString("")

    fun formatTime12h(hour24: Int, minute: Int): Pair<String, String> {
        val period = if (hour24 < 12) "AM" else "PM"
        val h12 = when (val h = hour24 % 12) {
            0 -> 12
            else -> h
        }
        val text = String.format(Locale.US, "%02d:%02d", h12, minute)
        return text to period
    }

    /** Compact Bengali interval for chips & notification button, e.g. "৩০ মি.", "১ ঘণ্টা", "১ ঘণ্টা ৩০ মি." */
    fun formatSnoozeShortBn(minutes: Int): String {
        val safe = minutes.coerceAtLeast(1)
        val h = safe / 60
        val m = safe % 60
        return when {
            h == 0 -> "${toBengaliNumber(m)} মি."
            m == 0 -> "${toBengaliNumber(h)} ঘণ্টা"
            else -> "${toBengaliNumber(h)} ঘণ্টা ${toBengaliNumber(m)} মি."
        }
    }

    fun formatMinutesBn(minutes: Int): String {
        val safe = minutes.coerceAtLeast(1)
        val h = safe / 60
        val m = safe % 60
        return when {
            h == 0 -> "${toBengaliNumber(m)} মিনিট"
            m == 0 -> "${toBengaliNumber(h)} ঘণ্টা"
            else -> "${toBengaliNumber(h)} ঘণ্টা ${toBengaliNumber(m)} মি."
        }
    }

    /** Single dynamic notification action label, e.g. "+৩০ মি. পর আবার", "+১ ঘণ্টা পর আবার" */
    fun formatSnoozeActionLabel(minutes: Int): String = "+${formatSnoozeShortBn(minutes)} পর আবার"

    fun formatRepeatDaysBn(days: Set<Int>): String {
        if (days.isEmpty()) return "একবার"
        if (days.size == 7) return "প্রতিদিন"
        val weekdays = setOf(Calendar.SUNDAY, Calendar.MONDAY, Calendar.TUESDAY, Calendar.WEDNESDAY, Calendar.THURSDAY)
        if (days == weekdays) return "রবি–বৃহঃ"
        return orderedDays.filter { it in days }.mapNotNull { dayLabelsShort[it] }.joinToString(", ")
    }

    fun nextTriggerMillis(alarm: AlarmItem, nowMillis: Long = System.currentTimeMillis()): Long {
        val candidate = nextOccurrenceMillis(alarm, nowMillis)
        val skip = alarm.skipNextTriggerMillis ?: return candidate
        // Minute-level match: the skipped occurrence is dropped and the one
        // after it is returned instead (for a one-time alarm that is simply
        // the next day, same logic as repeating alarms).
        return if (candidate / 60_000L == skip / 60_000L) {
            nextOccurrenceMillis(alarm, candidate)
        } else {
            candidate
        }
    }

    /** First occurrence strictly after [afterMillis], ignoring any pending skip. */
    private fun nextOccurrenceMillis(alarm: AlarmItem, afterMillis: Long): Long {
        val cal = Calendar.getInstance().apply {
            timeInMillis = afterMillis
            set(Calendar.HOUR_OF_DAY, alarm.hour24)
            set(Calendar.MINUTE, alarm.minute)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        if (alarm.repeatDays.isEmpty()) {
            if (cal.timeInMillis <= afterMillis) cal.add(Calendar.DAY_OF_YEAR, 1)
            return cal.timeInMillis
        }
        for (offset in 0..7) {
            val candidate = (cal.clone() as Calendar).apply { add(Calendar.DAY_OF_YEAR, offset) }
            if (candidate.get(Calendar.DAY_OF_WEEK) in alarm.repeatDays && candidate.timeInMillis > afterMillis) {
                return candidate.timeInMillis
            }
        }
        cal.add(Calendar.DAY_OF_YEAR, 1)
        return cal.timeInMillis
    }

    fun formatTimeUntilBn(targetMillis: Long, nowMillis: Long = System.currentTimeMillis()): String {
        val diffMin = ((targetMillis - nowMillis).coerceAtLeast(0L) / 60_000L).toInt()
        val hours = diffMin / 60
        val mins = diffMin % 60
        return when {
            diffMin <= 0 -> "১ মিনিটেরও কম বাকি"
            hours == 0 -> "${toBengaliNumber(mins)} মিনিট বাকি"
            mins == 0 -> "${toBengaliNumber(hours)} ঘণ্টা বাকি"
            else -> "${toBengaliNumber(hours)} ঘণ্টা ${toBengaliNumber(mins)} মিনিট বাকি"
        }
    }
}

object AlarmStore {
    private const val PREF_NAME = "glass_alarm_store_v1"
    private const val KEY_ALARMS = "alarms_json"
    private const val KEY_SETTINGS = "settings_json"

    fun loadAlarms(context: Context): List<AlarmItem> {
        val prefs = context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
        val raw = prefs.getString(KEY_ALARMS, null) ?: return defaultAlarms().also { saveAlarms(context, it) }
        return runCatching {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val o = arr.getJSONObject(i)
                    val daysArr = o.optJSONArray("repeatDays")
                    val days = mutableSetOf<Int>()
                    if (daysArr != null) {
                        for (j in 0 until daysArr.length()) days.add(daysArr.getInt(j))
                    }
                    add(
                        AlarmItem(
                            id = o.getInt("id"),
                            hour24 = o.getInt("hour24"),
                            minute = o.getInt("minute"),
                            label = o.optString("label", "অ্যালার্ম"),
                            enabled = o.optBoolean("enabled", false),
                            repeatDays = days,
                            customSnoozeMinutes = if (o.has("customSnooze") && !o.isNull("customSnooze")) o.getInt("customSnooze") else null,
                            customRingDurationMinutes = if (o.has("customDuration") && !o.isNull("customDuration")) o.getInt("customDuration") else null,
                            vibrate = o.optBoolean("vibrate", true),
                            skipNextTriggerMillis = if (o.has("skipNextTrigger") && !o.isNull("skipNextTrigger")) o.getLong("skipNextTrigger") else null
                        )
                    )
                }
            }
        }.getOrElse { defaultAlarms() }
    }

    fun saveAlarms(context: Context, alarms: List<AlarmItem>) {
        val arr = JSONArray()
        alarms.forEach { a ->
            val o = JSONObject().apply {
                put("id", a.id)
                put("hour24", a.hour24)
                put("minute", a.minute)
                put("label", a.label)
                put("enabled", a.enabled)
                put("repeatDays", JSONArray(a.repeatDays.toList()))
                if (a.customSnoozeMinutes != null) put("customSnooze", a.customSnoozeMinutes) else put("customSnooze", JSONObject.NULL)
                if (a.customRingDurationMinutes != null) put("customDuration", a.customRingDurationMinutes) else put("customDuration", JSONObject.NULL)
                put("vibrate", a.vibrate)
                if (a.skipNextTriggerMillis != null) put("skipNextTrigger", a.skipNextTriggerMillis) else put("skipNextTrigger", JSONObject.NULL)
            }
            arr.put(o)
        }
        context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_ALARMS, arr.toString())
            .apply()
    }

    fun loadSettings(context: Context): AlarmSettings {
        val prefs = context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
        val raw = prefs.getString(KEY_SETTINGS, null) ?: return AlarmSettings()
        return runCatching {
            val o = JSONObject(raw)
            // Safely ignores any legacy "secondarySnooze" key from v1.0.0 upgrades.
            // Migration to fixed behaviour: whatever an older version saved for
            // "primarySnooze", "gradualVolume" or "powerBtn" is deliberately
            // ignored — primary snooze is always 5 minutes, gradual volume is
            // always on, and the power button always snoozes.
            AlarmSettings(
                ringDurationMinutes = 5,
                primarySnoozeMinutes = 5,
                gradualVolume = true,
                powerButtonAction = PowerButtonAction.SNOOZE,
                selectedRingtoneUri = o.optString("ringtoneUri", AlarmToneCatalog.defaultTone.uriString),
                selectedRingtoneTitle = o.optString("ringtoneTitle", AlarmToneCatalog.defaultTone.titleBn),
                hapticsEnabled = true,
                darkTheme = o.optBoolean("darkTheme", false),
                appearanceMode = o.optString("appearanceMode", "SYSTEM")
                    .takeIf { it == "SYSTEM" || it == "LIGHT" || it == "DARK" } ?: "SYSTEM",
                maxSnoozeCount = 3,
                bedtimeReminderEnabled = o.optBoolean("bedtimeReminderEnabled", false),
                bedtimeHour = o.optInt("bedtimeHour", 23).coerceIn(0, 23),
                bedtimeMinute = o.optInt("bedtimeMinute", 0).coerceIn(0, 59)
            )
        }.getOrElse { AlarmSettings() }
    }

    fun saveSettings(context: Context, settings: AlarmSettings) {
        val o = JSONObject().apply {
            put("ringDuration", 5)
            // Fixed behaviour: always persist the fixed values so stored data
            // converges even if a stale settings copy is saved.
            put("primarySnooze", 5)
            put("gradualVolume", true)
            put("powerBtn", PowerButtonAction.SNOOZE.name)
            put("ringtoneUri", settings.selectedRingtoneUri)
            put("ringtoneTitle", settings.selectedRingtoneTitle)
            put("haptics", true)
            put("darkTheme", settings.darkTheme)
            put("appearanceMode", settings.appearanceMode)
            put("maxSnoozeCount", 3)
            put("bedtimeReminderEnabled", settings.bedtimeReminderEnabled)
            put("bedtimeHour", settings.bedtimeHour)
            put("bedtimeMinute", settings.bedtimeMinute)
        }
        context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_SETTINGS, o.toString())
            .apply()
    }

    private fun defaultAlarms(): List<AlarmItem> = listOf(
        AlarmItem(
            id = 101,
            hour24 = 5,
            minute = 30,
            label = "সকালের শুরু",
            enabled = false,
            repeatDays = setOf(
                Calendar.SATURDAY, Calendar.SUNDAY, Calendar.MONDAY,
                Calendar.TUESDAY, Calendar.WEDNESDAY, Calendar.THURSDAY, Calendar.FRIDAY
            )
        ),
        AlarmItem(
            id = 102,
            hour24 = 7,
            minute = 0,
            label = "পড়াশোনা ও রুটিন",
            enabled = false,
            repeatDays = setOf(Calendar.SUNDAY, Calendar.MONDAY, Calendar.TUESDAY, Calendar.WEDNESDAY, Calendar.THURSDAY)
        ),
        AlarmItem(
            id = 103,
            hour24 = 14,
            minute = 0,
            label = "দুপুরের বিরতি",
            enabled = false
        ),
        AlarmItem(
            id = 104,
            hour24 = 22,
            minute = 30,
            label = "ঘুমানোর প্রস্তুতি",
            enabled = false
        )
    )
}
