package com.rahat.glassalarm.data

import android.content.Context
import androidx.compose.runtime.Immutable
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
    val repeatDays: Set<Int> = emptySet(), // Calendar.SUNDAY(1)..Calendar.SATURDAY(7)
    val customSnoozeMinutes: Int? = null,  // null = use global primarySnoozeMinutes
    val customRingDurationMinutes: Int? = null,
    val vibrate: Boolean = true
)

@Immutable
data class AlarmSettings(
    val ringDurationMinutes: Int = 5,         // 1, 2, 3, 5, 10, 15 min
    val primarySnoozeMinutes: Int = 30,       // 5..120 min (shown dynamically in notification!)
    val secondarySnoozeMinutes: Int = 10,     // secondary quick button in notification
    val gradualVolume: Boolean = true,
    val powerButtonAction: PowerButtonAction = PowerButtonAction.SNOOZE,
    val selectedRingtoneUri: String = "",
    val selectedRingtoneTitle: String = "ডিফল্ট অ্যালার্ম টোন",
    val hapticsEnabled: Boolean = true,
    val darkTheme: Boolean = false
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
    val subtitle: String
)

object AlarmFormatters {
    private val bnDigits = charArrayOf('০', '১', '২', '৩', '৪', '৫', '৬', '৭', '৮', '৯')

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

    fun formatMinutesBn(minutes: Int): String {
        return when {
            minutes == 60 -> "১ ঘণ্টা"
            minutes == 90 -> "১ ঘণ্টা ৩০ মি."
            minutes == 120 -> "২ ঘণ্টা"
            minutes > 60 -> "${toBengaliNumber(minutes / 60)} ঘণ্টা ${toBengaliNumber(minutes % 60)} মি."
            else -> "${toBengaliNumber(minutes)} মিনিট"
        }
    }

    fun formatSnoozeActionLabel(minutes: Int): String {
        return when {
            minutes == 60 -> "+১ ঘণ্টা পর আবার"
            minutes == 90 -> "+১.৫ ঘণ্টা পর আবার"
            minutes == 120 -> "+২ ঘণ্টা পর আবার"
            else -> "+${toBengaliNumber(minutes)} মি. পর আবার"
        }
    }

    fun nextTriggerMillis(alarm: AlarmItem, nowMillis: Long = System.currentTimeMillis()): Long {
        val cal = Calendar.getInstance().apply {
            timeInMillis = nowMillis
            set(Calendar.HOUR_OF_DAY, alarm.hour24)
            set(Calendar.MINUTE, alarm.minute)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        if (alarm.repeatDays.isEmpty()) {
            if (cal.timeInMillis <= nowMillis) {
                cal.add(Calendar.DAY_OF_YEAR, 1)
            }
            return cal.timeInMillis
        }
        for (offset in 0..7) {
            val candidate = (cal.clone() as Calendar).apply {
                add(Calendar.DAY_OF_YEAR, offset)
            }
            val dow = candidate.get(Calendar.DAY_OF_WEEK)
            if (dow in alarm.repeatDays && candidate.timeInMillis > nowMillis) {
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
                            vibrate = o.optBoolean("vibrate", true)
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
            val pb = runCatching { PowerButtonAction.valueOf(o.optString("powerBtn", "SNOOZE")) }
                .getOrDefault(PowerButtonAction.SNOOZE)
            AlarmSettings(
                ringDurationMinutes = o.optInt("ringDuration", 5).coerceIn(1, 30),
                primarySnoozeMinutes = o.optInt("primarySnooze", 30).coerceIn(5, 120),
                secondarySnoozeMinutes = o.optInt("secondarySnooze", 10).coerceIn(5, 120),
                gradualVolume = o.optBoolean("gradualVolume", true),
                powerButtonAction = pb,
                selectedRingtoneUri = o.optString("ringtoneUri", ""),
                selectedRingtoneTitle = o.optString("ringtoneTitle", "ডিফল্ট অ্যালার্ম টোন"),
                hapticsEnabled = o.optBoolean("haptics", true),
                darkTheme = o.optBoolean("darkTheme", false)
            )
        }.getOrElse { AlarmSettings() }
    }

    fun saveSettings(context: Context, settings: AlarmSettings) {
        val o = JSONObject().apply {
            put("ringDuration", settings.ringDurationMinutes)
            put("primarySnooze", settings.primarySnoozeMinutes)
            put("secondarySnooze", settings.secondarySnoozeMinutes)
            put("gradualVolume", settings.gradualVolume)
            put("powerBtn", settings.powerButtonAction.name)
            put("ringtoneUri", settings.selectedRingtoneUri)
            put("ringtoneTitle", settings.selectedRingtoneTitle)
            put("haptics", settings.hapticsEnabled)
            put("darkTheme", settings.darkTheme)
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
            enabled = true,
            repeatDays = setOf(Calendar.SATURDAY, Calendar.SUNDAY, Calendar.MONDAY, Calendar.TUESDAY, Calendar.WEDNESDAY, Calendar.THURSDAY, Calendar.FRIDAY),
            customSnoozeMinutes = 30
        ),
        AlarmItem(
            id = 102,
            hour24 = 7,
            minute = 0,
            label = "পড়াশোনা ও রুটিন",
            enabled = false,
            repeatDays = setOf(Calendar.SUNDAY, Calendar.MONDAY, Calendar.TUESDAY, Calendar.WEDNESDAY, Calendar.THURSDAY),
            customSnoozeMinutes = 20
        ),
        AlarmItem(
            id = 103,
            hour24 = 14,
            minute = 0,
            label = "দুপুরের বিরতি",
            enabled = false,
            customSnoozeMinutes = 15
        ),
        AlarmItem(
            id = 104,
            hour24 = 22,
            minute = 30,
            label = "ঘুমানোর প্রস্তুতি",
            enabled = false,
            customSnoozeMinutes = 60
        )
    )
}
