package com.rahat.glassalarm.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.rahat.glassalarm.data.AlarmFormatters
import com.rahat.glassalarm.data.AlarmItem
import com.rahat.glassalarm.data.AlarmSettings
import com.rahat.glassalarm.motion.LocalAppleHaptics
import com.rahat.glassalarm.motion.applePressScale
import com.rahat.glassalarm.optics.LocalAppleColors
import java.util.Calendar
import java.util.Locale

private val DAY_CHIPS = listOf(
    Calendar.SATURDAY to "শনি",
    Calendar.SUNDAY to "রবি",
    Calendar.MONDAY to "সোম",
    Calendar.TUESDAY to "মঙ্গল",
    Calendar.WEDNESDAY to "বুধ",
    Calendar.THURSDAY to "বৃহঃ",
    Calendar.FRIDAY to "শুক্র"
)

private val SNOOZE_PRESETS = listOf(5, 10, 15, 20, 30, 45, 60, 90, 120)
private val DURATION_PRESETS = listOf(1, 2, 3, 5, 10, 15)

@Composable
fun AddEditAlarmSheet(
    editingAlarm: AlarmItem?,
    globalSettings: AlarmSettings,
    onDismiss: () -> Unit,
    onSave: (AlarmItem) -> Unit,
    onDelete: ((AlarmItem) -> Unit)? = null
) {
    val colors = LocalAppleColors.current
    val haptics = LocalAppleHaptics.current

    val initHour24 = editingAlarm?.hour24 ?: 5
    val initMinute = editingAlarm?.minute ?: 30
    var isPm by remember(editingAlarm) { mutableStateOf(initHour24 >= 12) }
    var hour12 by remember(editingAlarm) {
        val h = initHour24 % 12
        mutableIntStateOf(if (h == 0) 12 else h)
    }
    var minute by remember(editingAlarm) { mutableIntStateOf(initMinute) }
    var label by remember(editingAlarm) { mutableStateOf(editingAlarm?.label ?: "সকালের অ্যালার্ম") }
    var repeatDays by remember(editingAlarm) { mutableStateOf(editingAlarm?.repeatDays ?: emptySet()) }
    var snoozeMin by remember(editingAlarm) {
        mutableIntStateOf(editingAlarm?.customSnoozeMinutes ?: globalSettings.primarySnoozeMinutes)
    }
    var durationMin by remember(editingAlarm) {
        mutableIntStateOf(editingAlarm?.customRingDurationMinutes ?: globalSettings.ringDurationMinutes)
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.28f))
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onDismiss
            ),
        contentAlignment = Alignment.BottomCenter
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 10.dp)
                .navigationBarsPadding()
                .shadow(24.dp, RoundedCornerShape(32.dp))
                .clip(RoundedCornerShape(32.dp))
                .background(colors.surface)
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = {}
                )
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 22.dp, vertical = 18.dp)
        ) {
            Box(
                modifier = Modifier
                    .align(Alignment.CenterHorizontally)
                    .width(40.dp)
                    .height(4.dp)
                    .clip(CircleShape)
                    .background(colors.separator)
            )
            Spacer(modifier = Modifier.height(14.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = if (editingAlarm == null) "নতুন অ্যালার্ম" else "অ্যালার্ম এডিট",
                    color = colors.ink,
                    fontSize = 19.sp,
                    fontWeight = FontWeight.SemiBold
                )
                if (editingAlarm != null && onDelete != null) {
                    Box(
                        modifier = Modifier
                            .size(38.dp)
                            .clip(CircleShape)
                            .background(colors.destructive.copy(alpha = 0.10f))
                            .applePressScale(onClick = {
                                haptics.impactMedium()
                                onDelete(editingAlarm)
                            }),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(GlassIcons.Trash, contentDescription = "মুছুন", tint = colors.destructive, modifier = Modifier.size(19.dp))
                    }
                }
            }

            Spacer(modifier = Modifier.height(16.dp))

            // Crisp Time Stepper Box (Hour : Minute + AM/PM)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(24.dp))
                    .background(colors.mintSurface)
                    .padding(vertical = 16.dp, horizontal = 14.dp),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically
            ) {
                TimeStepperColumn(
                    valueText = String.format(Locale.US, "%02d", hour12),
                    label = "ঘণ্টা",
                    onPlus = { haptics.tick(); hour12 = if (hour12 == 12) 1 else hour12 + 1 },
                    onMinus = { haptics.tick(); hour12 = if (hour12 == 1) 12 else hour12 - 1 }
                )
                Text(":", color = colors.ink, fontSize = 36.sp, fontWeight = FontWeight.Light)
                TimeStepperColumn(
                    valueText = String.format(Locale.US, "%02d", minute),
                    label = "মিনিট",
                    onPlus = { haptics.tick(); minute = (minute + 1) % 60 },
                    onMinus = { haptics.tick(); minute = if (minute == 0) 59 else minute - 1 }
                )
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(false to "AM", true to "PM").forEach { (pm, text) ->
                        val active = isPm == pm
                        Box(
                            modifier = Modifier
                                .clip(CircleShape)
                                .background(if (active) colors.accent else colors.surface)
                                .clickable { haptics.tick(); isPm = pm }
                                .padding(horizontal = 16.dp, vertical = 9.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = text,
                                color = if (active) Color.White else colors.ink,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(16.dp))

            // Label Input
            Text("অ্যালার্মের নাম", color = colors.secondary, fontSize = 13.sp, fontWeight = FontWeight.Medium)
            Spacer(modifier = Modifier.height(6.dp))
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(colors.surfaceSubtle)
                    .border(0.75.dp, colors.separator, RoundedCornerShape(16.dp))
                    .padding(horizontal = 14.dp, vertical = 12.dp)
            ) {
                BasicTextField(
                    value = label,
                    onValueChange = { label = it },
                    textStyle = TextStyle(color = colors.ink, fontSize = 15.sp),
                    cursorBrush = SolidColor(colors.accent),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }

            Spacer(modifier = Modifier.height(16.dp))

            // Repeat Days
            Text("কোন কোন দিন বাজবে", color = colors.secondary, fontSize = 13.sp, fontWeight = FontWeight.Medium)
            Spacer(modifier = Modifier.height(8.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                DAY_CHIPS.forEach { (dayConst, shortBn) ->
                    val selected = dayConst in repeatDays
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .clip(CircleShape)
                            .background(if (selected) colors.accent else colors.puck)
                            .clickable {
                                haptics.tick()
                                repeatDays = if (selected) repeatDays - dayConst else repeatDays + dayConst
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = shortBn,
                            color = if (selected) Color.White else colors.ink,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Medium
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(16.dp))

            // Dynamic Notification Snooze / Re-ring Interval (5m .. 2 hours!)
            Text(
                text = "নোটিফিকেশন স্নুজ বাটন (কতক্ষণ পর আবার বাজবে)",
                color = colors.secondary,
                fontSize = 13.sp,
                fontWeight = FontWeight.Medium
            )
            Spacer(modifier = Modifier.height(8.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                SNOOZE_PRESETS.forEach { mins ->
                    val active = snoozeMin == mins
                    Box(
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(if (active) colors.accent else colors.puck)
                            .clickable { haptics.tick(); snoozeMin = mins }
                            .padding(horizontal = 14.dp, vertical = 8.dp)
                    ) {
                        Text(
                            text = AlarmFormatters.formatMinutesBn(mins),
                            color = if (active) Color.White else colors.ink,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Medium
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            // Ring Duration (minutes)
            Text("কত মিনিট ধরে বাজবে", color = colors.secondary, fontSize = 13.sp, fontWeight = FontWeight.Medium)
            Spacer(modifier = Modifier.height(8.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                DURATION_PRESETS.forEach { mins ->
                    val active = durationMin == mins
                    Box(
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(if (active) colors.accent else colors.puck)
                            .clickable { haptics.tick(); durationMin = mins }
                            .padding(horizontal = 14.dp, vertical = 8.dp)
                    ) {
                        Text(
                            text = AlarmFormatters.formatMinutesBn(mins),
                            color = if (active) Color.White else colors.ink,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Medium
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(22.dp))

            // Save Button
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp)
                    .clip(CircleShape)
                    .background(colors.accent)
                    .applePressScale(glassBulge = true, onClick = {
                        haptics.confirm()
                        val h24 = when {
                            !isPm && hour12 == 12 -> 0
                            isPm && hour12 != 12 -> hour12 + 12
                            else -> hour12
                        }
                        val item = AlarmItem(
                            id = editingAlarm?.id ?: ((System.currentTimeMillis() % 40_000L).toInt() + 200),
                            hour24 = h24,
                            minute = minute,
                            label = label.trim().ifEmpty { "অ্যালার্ম" },
                            enabled = true,
                            repeatDays = repeatDays,
                            customSnoozeMinutes = snoozeMin,
                            customRingDurationMinutes = durationMin,
                            vibrate = editingAlarm?.vibrate ?: true
                        )
                        onSave(item)
                    }),
                contentAlignment = Alignment.Center
            ) {
                Text("সেভ করুন", color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
            }
        }
    }
}

@Composable
private fun TimeStepperColumn(
    valueText: String,
    label: String,
    onPlus: () -> Unit,
    onMinus: () -> Unit
) {
    val colors = LocalAppleColors.current
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Box(
            modifier = Modifier
                .size(40.dp)
                .clip(CircleShape)
                .background(colors.surface)
                .clickable(onClick = onPlus),
            contentAlignment = Alignment.Center
        ) {
            Text("+", color = colors.ink, fontSize = 20.sp, fontWeight = FontWeight.Medium)
        }
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = valueText,
            color = colors.ink,
            fontSize = 38.sp,
            fontWeight = FontWeight.Light,
            style = TextStyle(fontFeatureSettings = "tnum")
        )
        Text(text = label, color = colors.secondary, fontSize = 11.sp)
        Spacer(modifier = Modifier.height(6.dp))
        Box(
            modifier = Modifier
                .size(40.dp)
                .clip(CircleShape)
                .background(colors.surface)
                .clickable(onClick = onMinus),
            contentAlignment = Alignment.Center
        ) {
            Text("−", color = colors.ink, fontSize = 20.sp, fontWeight = FontWeight.Medium)
        }
    }
}
