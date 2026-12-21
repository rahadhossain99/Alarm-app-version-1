package com.rahat.glassalarm.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.rahat.glassalarm.data.AlarmFormatters
import com.rahat.glassalarm.data.AlarmItem
import com.rahat.glassalarm.data.AlarmSettings
import com.rahat.glassalarm.data.PowerButtonAction
import com.rahat.glassalarm.data.ToneOption
import com.rahat.glassalarm.motion.AppleRubberBandContainer
import com.rahat.glassalarm.motion.LocalAppleHaptics
import com.rahat.glassalarm.motion.applePressScale
import com.rahat.glassalarm.optics.AppleGlassConfig
import com.rahat.glassalarm.optics.AppleSeparatorThickness
import com.rahat.glassalarm.optics.GlassStyle
import com.rahat.glassalarm.optics.LocalAppleColors

@Composable
fun AlarmsListTab(
    alarms: List<AlarmItem>,
    settings: AlarmSettings,
    canScheduleExact: Boolean,
    onRequestExactPermission: () -> Unit,
    onToggleAlarm: (AlarmItem, Boolean) -> Unit,
    onEditAlarm: (AlarmItem) -> Unit,
    onTestRingNow: (AlarmItem) -> Unit
) {
    val colors = LocalAppleColors.current
    val nextAlarm = alarms.filter { it.enabled }.minByOrNull { AlarmFormatters.nextTriggerMillis(it) }

    AppleRubberBandContainer(modifier = Modifier.fillMaxSize()) {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(top = 108.dp, bottom = 180.dp, start = 18.dp, end = 18.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            item {
                Column(modifier = Modifier.fillMaxWidth().padding(bottom = 6.dp)) {
                    Text(
                        text = if (nextAlarm != null) {
                            AlarmFormatters.formatTimeUntilBn(AlarmFormatters.nextTriggerMillis(nextAlarm))
                        } else {
                            "সব অ্যালার্ম বন্ধ আছে"
                        },
                        color = colors.ink,
                        fontSize = 24.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        StatusChip(
                            text = "বাজবে: ${AlarmFormatters.formatMinutesBn(settings.ringDurationMinutes)}",
                            bg = colors.mintSurface,
                            fg = colors.ink
                        )
                        StatusChip(
                            text = "নোটিফিকেশন: ${AlarmFormatters.formatSnoozeActionLabel(settings.primarySnoozeMinutes)}",
                            bg = colors.puck,
                            fg = colors.ink
                        )
                    }
                    if (!canScheduleExact) {
                        Spacer(modifier = Modifier.height(10.dp))
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(18.dp))
                                .background(colors.destructive.copy(alpha = 0.09f))
                                .clickable(onClick = onRequestExactPermission)
                                .padding(horizontal = 14.dp, vertical = 10.dp)
                        ) {
                            Text(
                                text = "সঠিক সময়ে অ্যালার্ম বাজাতে Exact Alarm অনুমতি চালু করুন →",
                                color = colors.destructive,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Medium
                            )
                        }
                    }
                }
            }

            items(alarms, key = { it.id }) { alarm ->
                AlarmRowCard(
                    alarm = alarm,
                    defaultSnooze = settings.primarySnoozeMinutes,
                    defaultDuration = settings.ringDurationMinutes,
                    onToggle = { onToggleAlarm(alarm, it) },
                    onClick = { onEditAlarm(alarm) },
                    onTestClick = { onTestRingNow(alarm) }
                )
            }
        }
    }
}

@Composable
private fun AlarmRowCard(
    alarm: AlarmItem,
    defaultSnooze: Int,
    defaultDuration: Int,
    onToggle: (Boolean) -> Unit,
    onClick: () -> Unit,
    onTestClick: () -> Unit
) {
    val colors = LocalAppleColors.current
    val haptics = LocalAppleHaptics.current
    val (timeText, period) = AlarmFormatters.formatTime12h(alarm.hour24, alarm.minute)
    val snoozeMin = alarm.customSnoozeMinutes ?: defaultSnooze
    val durationMin = alarm.customRingDurationMinutes ?: defaultDuration

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(24.dp))
            .background(if (alarm.enabled) colors.mintSurface.copy(alpha = 0.72f) else colors.surfaceSubtle)
            .border(
                width = 0.75.dp,
                color = if (alarm.enabled) colors.accent.copy(alpha = 0.25f) else colors.separator,
                shape = RoundedCornerShape(24.dp)
            )
            .applePressScale(pressedScale = 0.985f, onClick = onClick)
            .padding(horizontal = 18.dp, vertical = 16.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(verticalAlignment = Alignment.Bottom) {
                Text(
                    text = timeText,
                    color = if (alarm.enabled) colors.ink else colors.secondary,
                    fontSize = 38.sp,
                    fontWeight = FontWeight.Light,
                    style = TextStyle(fontFeatureSettings = "tnum")
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = period,
                    color = if (alarm.enabled) colors.accent else colors.secondary,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.padding(bottom = 7.dp)
                )
            }
            AppleCheckToggle(checked = alarm.enabled, onCheckedChange = onToggle)
        }

        Spacer(modifier = Modifier.height(6.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = alarm.label,
                    color = colors.ink,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = "বাজবে ${AlarmFormatters.formatMinutesBn(durationMin)} • স্নুজ ${AlarmFormatters.formatMinutesBn(snoozeMin)}",
                    color = colors.secondary,
                    fontSize = 12.sp
                )
            }

            Box(
                modifier = Modifier
                    .clip(CircleShape)
                    .background(colors.surface)
                    .border(0.6.dp, colors.separator, CircleShape)
                    .applePressScale(onClick = {
                        haptics.impactMedium()
                        onTestClick()
                    })
                    .padding(horizontal = 12.dp, vertical = 6.dp)
            ) {
                Text("টেস্ট", color = colors.ink, fontSize = 12.sp, fontWeight = FontWeight.Medium)
            }
        }
    }
}

@Composable
private fun StatusChip(text: String, bg: Color, fg: Color) {
    Box(
        modifier = Modifier
            .clip(CircleShape)
            .background(bg)
            .padding(horizontal = 12.dp, vertical = 6.dp)
    ) {
        Text(text = text, color = fg, fontSize = 12.sp, fontWeight = FontWeight.Medium)
    }
}

@Composable
fun SoundsTab(
    tones: List<ToneOption>,
    selectedUri: String,
    playingUri: String?,
    onSelectAndTogglePlay: (ToneOption) -> Unit
) {
    val colors = LocalAppleColors.current
    val haptics = LocalAppleHaptics.current

    AppleRubberBandContainer(modifier = Modifier.fillMaxSize()) {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(top = 108.dp, bottom = 148.dp, start = 18.dp, end = 18.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            item {
                Text(
                    text = "অ্যালার্ম সাউন্ড (Alarm Stream)",
                    color = colors.ink,
                    fontSize = 20.sp,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.padding(bottom = 4.dp)
                )
                Text(
                    text = "যেকোনো টোনে ট্যাপ করলেই সিলেক্ট ও প্রিভিউ চালু হবে; ভলিউম বাটন সরাসরি অ্যালার্ম ভলিউম নিয়ন্ত্রণ করবে।",
                    color = colors.secondary,
                    fontSize = 13.sp,
                    modifier = Modifier.padding(bottom = 8.dp)
                )
            }

            items(tones, key = { it.uriString + it.title }) { tone ->
                val isSelected = tone.uriString == selectedUri || (selectedUri.isBlank() && tones.firstOrNull() == tone)
                val isPlaying = playingUri == tone.uriString
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(20.dp))
                        .background(if (isSelected) colors.mintSurface else colors.surfaceSubtle)
                        .border(
                            0.75.dp,
                            if (isSelected) colors.accent.copy(alpha = 0.40f) else colors.separator,
                            RoundedCornerShape(20.dp)
                        )
                        .applePressScale(pressedScale = 0.985f, onClick = {
                            haptics.tick()
                            onSelectAndTogglePlay(tone)
                        })
                        .padding(horizontal = 16.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (isSelected) {
                        Icon(
                            imageVector = GlassIcons.Check,
                            contentDescription = "সিলেক্টেড",
                            tint = colors.accent,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = tone.title,
                            color = colors.ink,
                            fontSize = 15.sp,
                            fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(text = tone.subtitle, color = colors.secondary, fontSize = 12.sp)
                    }
                    Box(
                        modifier = Modifier
                            .size(38.dp)
                            .clip(CircleShape)
                            .background(if (isPlaying) colors.accent else colors.surface)
                            .border(0.6.dp, colors.separator, CircleShape),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = if (isPlaying) GlassIcons.StopSquare else GlassIcons.Play,
                            contentDescription = if (isPlaying) "থামান" else "বাজান",
                            tint = if (isPlaying) Color.White else colors.ink,
                            modifier = Modifier.size(17.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun SettingsTab(
    settings: AlarmSettings,
    glassConfig: AppleGlassConfig,
    onSettingsChange: (AlarmSettings) -> Unit,
    onGlassConfigChange: (AppleGlassConfig) -> Unit
) {
    val colors = LocalAppleColors.current
    val haptics = LocalAppleHaptics.current
    val durationOptions = listOf(1, 2, 3, 5, 10, 15)
    val snoozeOptions = listOf(5, 10, 15, 20, 30, 45, 60, 90, 120)

    AppleRubberBandContainer(modifier = Modifier.fillMaxSize()) {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(top = 108.dp, bottom = 148.dp, start = 18.dp, end = 18.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            item {
                Text("অ্যালার্ম ও নোটিফিকেশন সেটিংস", color = colors.ink, fontSize = 20.sp, fontWeight = FontWeight.SemiBold)
            }

            // 1. Ring Duration
            item {
                SettingsGroupCard(title = "কত মিনিট ধরে বাজবে") {
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        durationOptions.forEach { min ->
                            val active = settings.ringDurationMinutes == min
                            ChipPill(
                                text = AlarmFormatters.formatMinutesBn(min),
                                active = active,
                                onClick = {
                                    haptics.tick()
                                    onSettingsChange(settings.copy(ringDurationMinutes = min))
                                }
                            )
                        }
                    }
                }
            }

            // 2. Primary Notification Snooze (5 min .. 2 hours!)
            item {
                SettingsGroupCard(
                    title = "নোটিফিকেশন প্রধান স্নুজ বাটন (৫ মি. – ২ ঘণ্টা)",
                    subtitle = "এখানে যা সিলেক্ট করবেন, অ্যালার্মের নোটিফিকেশনে ঠিক সেই বাটনটাই (${AlarmFormatters.formatSnoozeActionLabel(settings.primarySnoozeMinutes)}) দেখাবে।"
                ) {
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        snoozeOptions.forEach { min ->
                            ChipPill(
                                text = AlarmFormatters.formatMinutesBn(min),
                                active = settings.primarySnoozeMinutes == min,
                                onClick = {
                                    haptics.tick()
                                    onSettingsChange(settings.copy(primarySnoozeMinutes = min))
                                }
                            )
                        }
                    }
                }
            }

            // 3. Secondary Notification Quick Snooze
            item {
                SettingsGroupCard(
                    title = "দ্বিতীয় কুইক স্নুজ বাটন",
                    subtitle = "নোটিফিকেশনে দ্বিতীয় দ্রুত অপশন হিসেবে থাকবে।"
                ) {
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        listOf(5, 10, 15, 20, 30, 60).forEach { min ->
                            ChipPill(
                                text = AlarmFormatters.formatMinutesBn(min),
                                active = settings.secondarySnoozeMinutes == min,
                                onClick = {
                                    haptics.tick()
                                    onSettingsChange(settings.copy(secondarySnoozeMinutes = min))
                                }
                            )
                        }
                    }
                }
            }

            // 4. Hardware Power Button & Audio Behavior
            item {
                SettingsGroupCard(title = "পাওয়ার বাটন ও সাউন্ড আচরণ") {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        PowerButtonAction.entries.forEach { act ->
                            ChipPill(
                                text = act.labelBn,
                                active = settings.powerButtonAction == act,
                                onClick = {
                                    haptics.tick()
                                    onSettingsChange(settings.copy(powerButtonAction = act))
                                }
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(12.dp))
                    HorizontalDivider(thickness = AppleSeparatorThickness, color = colors.separator)
                    Spacer(modifier = Modifier.height(12.dp))
                    ToggleRow("ধীরে ধীরে ভলিউম বাড়বে", settings.gradualVolume) {
                        onSettingsChange(settings.copy(gradualVolume = it))
                    }
                    Spacer(modifier = Modifier.height(10.dp))
                    ToggleRow("ট্যাপটিক হ্যাপটিক্স", settings.hapticsEnabled) {
                        onSettingsChange(settings.copy(hapticsEnabled = it))
                    }
                }
            }

            // 5. Liquid Glass Studio
            item {
                SettingsGroupCard(title = "Liquid Glass অপটিক্স স্টুডিও") {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        GlassStyle.entries.forEach { st ->
                            ChipPill(
                                text = st.name.lowercase().replaceFirstChar { it.uppercase() },
                                active = glassConfig.style == st,
                                onClick = {
                                    haptics.tick()
                                    onGlassConfigChange(glassConfig.copy(style = st))
                                }
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(10.dp))
                    Text("ব্লার রেডিয়াস: ${glassConfig.blurRadiusDp.toInt()} dp", color = colors.ink, fontSize = 13.sp)
                    Slider(
                        value = glassConfig.blurRadiusDp,
                        onValueChange = { onGlassConfigChange(glassConfig.copy(blurRadiusDp = it)) },
                        valueRange = 2f..20f,
                        colors = SliderDefaults.colors(thumbColor = colors.accent, activeTrackColor = colors.accent)
                    )
                    Text("লেন্স রিফ্র্যাকশন: ${(glassConfig.lensAmountFraction * 100).toInt()}%", color = colors.ink, fontSize = 13.sp)
                    Slider(
                        value = glassConfig.lensAmountFraction,
                        onValueChange = { onGlassConfigChange(glassConfig.copy(lensAmountFraction = it)) },
                        valueRange = 0f..1.4f,
                        colors = SliderDefaults.colors(thumbColor = colors.accent, activeTrackColor = colors.accent)
                    )
                    ToggleRow("ডার্ক মোড", settings.darkTheme) {
                        onSettingsChange(settings.copy(darkTheme = it))
                    }
                }
            }
        }
    }
}

@Composable
private fun SettingsGroupCard(
    title: String,
    subtitle: String? = null,
    content: @Composable () -> Unit
) {
    val colors = LocalAppleColors.current
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(24.dp))
            .background(colors.surfaceSubtle)
            .border(0.75.dp, colors.separator, RoundedCornerShape(24.dp))
            .padding(16.dp)
    ) {
        Text(text = title, color = colors.ink, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
        if (subtitle != null) {
            Spacer(modifier = Modifier.height(4.dp))
            Text(text = subtitle, color = colors.secondary, fontSize = 12.sp, lineHeight = 18.sp)
        }
        Spacer(modifier = Modifier.height(12.dp))
        content()
    }
}

@Composable
private fun ChipPill(text: String, active: Boolean, onClick: () -> Unit) {
    val colors = LocalAppleColors.current
    Box(
        modifier = Modifier
            .clip(CircleShape)
            .background(if (active) colors.accent else colors.surface)
            .border(0.6.dp, if (active) colors.accent else colors.separator, CircleShape)
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 8.dp)
    ) {
        Text(
            text = text,
            color = if (active) Color.White else colors.ink,
            fontSize = 13.sp,
            fontWeight = FontWeight.Medium
        )
    }
}

@Composable
private fun ToggleRow(label: String, checked: Boolean, onCheckedChange: (Boolean) -> Unit) {
    val colors = LocalAppleColors.current
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(text = label, color = colors.ink, fontSize = 14.sp)
        AppleCheckToggle(checked = checked, onCheckedChange = onCheckedChange)
    }
}
