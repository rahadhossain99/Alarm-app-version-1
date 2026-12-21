package com.rahat.glassalarm.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.gestures.snapping.rememberSnapFlingBehavior
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.util.lerp
import com.rahat.glassalarm.data.AlarmFormatters
import com.rahat.glassalarm.data.AlarmItem
import com.rahat.glassalarm.data.AlarmSettings
import com.rahat.glassalarm.engine.AlarmVolume
import com.rahat.glassalarm.motion.AppleMotion
import com.rahat.glassalarm.motion.LocalAppleHaptics
import com.rahat.glassalarm.motion.applePressScale
import com.rahat.glassalarm.optics.LocalAppleColors
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.launch
import java.util.Calendar
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt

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
private val HOURS_12 = (1..12).map { String.format(Locale.US, "%02d", it) }
private val MINUTES_60 = (0..59).map { String.format(Locale.US, "%02d", it) }
private val PERIODS = listOf("AM", "PM")

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AddEditAlarmSheet(
    editingAlarm: AlarmItem?,
    globalSettings: AlarmSettings,
    existingAlarms: List<AlarmItem> = emptyList(),
    onDismiss: () -> Unit,
    onSave: (AlarmItem) -> Unit,
    onDelete: ((AlarmItem) -> Unit)? = null
) {
    val colors = LocalAppleColors.current
    val haptics = LocalAppleHaptics.current
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current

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
    var enabled by remember(editingAlarm) { mutableStateOf(editingAlarm?.enabled ?: true) }

    val context = LocalContext.current
    val currentHour24 = when {
        !isPm && hour12 == 12 -> 0
        isPm && hour12 != 12 -> hour12 + 12
        else -> hour12
    }
    val duplicateAlarm = existingAlarms.firstOrNull { other ->
        other.enabled &&
            other.id != editingAlarm?.id &&
            other.hour24 == currentHour24 &&
            other.minute == minute
    }
    val volumeIsZero = remember { AlarmVolume.isAlarmVolumeZero(context) }

    val sheetOffsetY = remember { Animatable(0f) }
    val dismissThresholdPx = with(density) { 140.dp.toPx() }

    fun saveAndClose() {
        haptics.confirm()
        // Keep a pending "skip next" only if the time/repeat did not change.
        val keepSkip = editingAlarm?.skipNextTriggerMillis?.takeIf { skip ->
            skip > System.currentTimeMillis() &&
                editingAlarm.hour24 == currentHour24 &&
                editingAlarm.minute == minute &&
                editingAlarm.repeatDays == repeatDays
        }
        val item = AlarmItem(
            id = editingAlarm?.id ?: ((System.currentTimeMillis() % 40_000L).toInt() + 200),
            hour24 = currentHour24,
            minute = minute,
            label = label.trim().ifEmpty { "অ্যালার্ম" },
            enabled = enabled,
            repeatDays = repeatDays,
            customSnoozeMinutes = snoozeMin,
            customRingDurationMinutes = durationMin,
            vibrate = editingAlarm?.vibrate ?: true,
            skipNextTriggerMillis = keepSkip
        )
        onSave(item)
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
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
                .statusBarsPadding()
                .padding(top = 42.dp)
                .offset { IntOffset(0, sheetOffsetY.value.roundToInt()) }
                .shadow(
                    elevation = 28.dp,
                    shape = RoundedCornerShape(topStart = 32.dp, topEnd = 32.dp),
                    ambientColor = Color(0x30000000),
                    spotColor = Color(0x24000000)
                )
                .clip(RoundedCornerShape(topStart = 32.dp, topEnd = 32.dp))
                .background(colors.background)
                .border(
                    width = 0.8.dp,
                    color = colors.border,
                    shape = RoundedCornerShape(topStart = 32.dp, topEnd = 32.dp)
                )
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = {}
                )
                .navigationBarsPadding()
        ) {
            // Drag-to-dismiss iOS PageSheet Grabber Header
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .pointerInput(Unit) {
                        val velocityTracker = VelocityTracker()
                        detectVerticalDragGestures(
                            onDragStart = { velocityTracker.resetTracking() },
                            onVerticalDrag = { change, dragAmount ->
                                change.consume()
                                velocityTracker.addPosition(change.uptimeMillis, change.position)
                                val next = sheetOffsetY.value + dragAmount
                                val resisted = if (next < 0f) next * 0.2f else next
                                scope.launch { sheetOffsetY.snapTo(resisted) }
                            },
                            onDragEnd = {
                                val vy = velocityTracker.calculateVelocity().y
                                if (sheetOffsetY.value > dismissThresholdPx || vy > 950f) {
                                    onDismiss()
                                } else {
                                    scope.launch {
                                        sheetOffsetY.animateTo(0f, AppleMotion.puckSnap())
                                    }
                                }
                            },
                            onDragCancel = {
                                scope.launch {
                                    sheetOffsetY.animateTo(0f, AppleMotion.puckSnap())
                                }
                            }
                        )
                    }
                    .padding(top = 10.dp, bottom = 10.dp, start = 20.dp, end = 20.dp)
            ) {
                Box(
                    modifier = Modifier
                        .align(Alignment.CenterHorizontally)
                        .width(40.dp)
                        .height(4.5.dp)
                        .clip(CircleShape)
                        .background(colors.divider)
                )
                Spacer(modifier = Modifier.height(12.dp))

                // Authentic iOS Navigation Header: Cancel | Title | Save
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .heightIn(min = 44.dp)
                            .clip(CircleShape)
                            .applePressScale(onClick = onDismiss)
                            .semantics(mergeDescendants = true) {
                                role = Role.Button
                                contentDescription = "বাতিল"
                            }
                            .padding(horizontal = 10.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "বাতিল",
                            color = colors.secondary,
                            fontSize = 15.5.sp,
                            fontWeight = FontWeight.Medium
                        )
                    }
                    Text(
                        text = if (editingAlarm == null) "নতুন অ্যালার্ম" else "অ্যালার্ম এডিট",
                        color = colors.ink,
                        fontSize = 17.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                    Box(
                        modifier = Modifier
                            .heightIn(min = 44.dp)
                            .clip(CircleShape)
                            .applePressScale(onClick = { saveAndClose() })
                            .semantics(mergeDescendants = true) {
                                role = Role.Button
                                contentDescription = "সেভ"
                            }
                            .padding(horizontal = 10.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "সেভ",
                            color = colors.accent,
                            fontSize = 15.5.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp, vertical = 6.dp)
            ) {
                // 120fps 3D Cylindrical iOS Rotary Wheel Time Picker!
                IosWheelTimePicker(
                    initialHour12 = hour12,
                    initialMinute = minute,
                    initialIsPm = isPm,
                    onTimeChange = { h, m, pm ->
                        hour12 = h
                        minute = m
                        isPm = pm
                    }
                )

                if (duplicateAlarm != null) {
                    Spacer(modifier = Modifier.height(12.dp))
                    Text(
                        text = "খেয়াল করুন: একই সময়ে আরেকটি চালু অ্যালার্ম আছে (${duplicateAlarm.label})। দুটোই একসঙ্গে বাজবে।",
                        color = colors.danger,
                        fontSize = 12.5.sp,
                        lineHeight = 17.sp
                    )
                }

                Spacer(modifier = Modifier.height(8.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        "অ্যালার্ম চালু থাকবে",
                        color = colors.ink,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Medium
                    )
                    AppleCheckToggle(
                        checked = enabled,
                        onCheckedChange = { enabled = it },
                        contentDescription = "অ্যালার্ম চালু থাকবে"
                    )
                }

                Spacer(modifier = Modifier.height(8.dp))

                // Label Input
                Text("অ্যালার্মের নাম", color = colors.secondary, fontSize = 13.sp, fontWeight = FontWeight.Medium)
                Spacer(modifier = Modifier.height(6.dp))
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .background(colors.surface)
                        .border(0.75.dp, colors.border, RoundedCornerShape(16.dp))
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

                // Repeat Days (FlowRow — zero clipping)
                Text("কোন কোন দিন বাজবে", color = colors.secondary, fontSize = 13.sp, fontWeight = FontWeight.Medium)
                Spacer(modifier = Modifier.height(8.dp))
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    DAY_CHIPS.forEach { (dayConst, shortBn) ->
                        val selected = dayConst in repeatDays
                        Box(
                            modifier = Modifier
                                .size(44.dp)
                                .clip(CircleShape)
                                .background(if (selected) colors.accent else colors.chipNeutral)
                                .applePressScale(glassBulge = true, onClick = {
                                    repeatDays = if (selected) repeatDays - dayConst else repeatDays + dayConst
                                })
                                .semantics(mergeDescendants = true) {
                                    role = Role.Checkbox
                                    contentDescription = shortBn
                                    stateDescription = if (selected) "বাছা আছে" else "বাছা নেই"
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

                // Dynamic Notification Snooze / Re-ring Interval (5m .. 2 hours, FlowRow!)
                Text(
                    text = "স্নুজ চাপলে কতক্ষণ পর আবার বাজবে",
                    color = colors.secondary,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Medium
                )
                Spacer(modifier = Modifier.height(8.dp))
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    SNOOZE_PRESETS.forEach { mins ->
                        val active = snoozeMin == mins
                        Box(
                            modifier = Modifier
                                .heightIn(min = 44.dp)
                                .clip(CircleShape)
                                .background(if (active) colors.accent else colors.chipNeutral)
                                .applePressScale(glassBulge = true, onClick = { snoozeMin = mins })
                                .semantics(mergeDescendants = true) {
                                    role = Role.RadioButton
                                    contentDescription = AlarmFormatters.formatMinutesBn(mins)
                                    stateDescription = if (active) "বাছা আছে" else "বাছা নেই"
                                }
                                .padding(horizontal = 13.dp, vertical = 8.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = AlarmFormatters.formatMinutesBn(mins),
                                style = TextStyle(
                                    color = if (active) Color.White else colors.ink,
                                    fontSize = 12.5.sp,
                                    fontWeight = FontWeight.Medium,
                                    platformStyle = PlatformTextStyle(includeFontPadding = false)
                                )
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(14.dp))

                // Ring Duration (minutes, FlowRow!)
                Text("কত মিনিট ধরে বাজবে", color = colors.secondary, fontSize = 13.sp, fontWeight = FontWeight.Medium)
                Spacer(modifier = Modifier.height(8.dp))
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    DURATION_PRESETS.forEach { mins ->
                        val active = durationMin == mins
                        Box(
                            modifier = Modifier
                                .heightIn(min = 44.dp)
                                .clip(CircleShape)
                                .background(if (active) colors.accent else colors.chipNeutral)
                                .applePressScale(glassBulge = true, onClick = { durationMin = mins })
                                .semantics(mergeDescendants = true) {
                                    role = Role.RadioButton
                                    contentDescription = AlarmFormatters.formatMinutesBn(mins)
                                    stateDescription = if (active) "বাছা আছে" else "বাছা নেই"
                                }
                                .padding(horizontal = 13.dp, vertical = 8.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = AlarmFormatters.formatMinutesBn(mins),
                                style = TextStyle(
                                    color = if (active) Color.White else colors.ink,
                                    fontSize = 12.5.sp,
                                    fontWeight = FontWeight.Medium,
                                    platformStyle = PlatformTextStyle(includeFontPadding = false)
                                )
                            )
                        }
                    }
                }

                if (volumeIsZero && enabled) {
                    Spacer(modifier = Modifier.height(16.dp))
                    Text(
                        text = "সতর্কতা: ফোনের অ্যালার্ম ভলিউম এখন শূন্য আছে। ভলিউম না বাড়ালে অ্যালার্মের শব্দ শোনা যাবে না।",
                        color = colors.danger,
                        fontSize = 12.5.sp,
                        lineHeight = 17.sp
                    )
                }

                Spacer(modifier = Modifier.height(20.dp))

                // Primary Save CTA + Optional Delete Row
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (editingAlarm != null && onDelete != null) {
                        Box(
                            modifier = Modifier
                                .size(52.dp)
                                .clip(CircleShape)
                                .background(colors.danger.copy(alpha = 0.11f))
                                .border(0.8.dp, colors.danger.copy(alpha = 0.25f), CircleShape)
                                .applePressScale(onClick = {
                                    haptics.impactMedium()
                                    onDelete(editingAlarm)
                                }),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(GlassIcons.Trash, contentDescription = "মুছুন", tint = colors.danger, modifier = Modifier.size(21.dp))
                        }
                    }
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(52.dp)
                            .shadow(10.dp, CircleShape, ambientColor = colors.accent.copy(alpha = 0.30f))
                            .clip(CircleShape)
                            .background(colors.accent)
                            .applePressScale(glassBulge = true, onClick = { saveAndClose() }),
                        contentAlignment = Alignment.Center
                    ) {
                        Text("অ্যালার্ম সেভ করুন", color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
                    }
                }
                Spacer(modifier = Modifier.height(14.dp))
            }
        }
    }
}

/**
 * 120fps 3D Cylindrical iOS Rotary Wheel Time Picker (Hour 01..12 | Minute 00..59 | AM/PM).
 * Adapts natively to GlassAlarm's iOS grouped background, white surface and orange accent.
 */
@Composable
fun IosWheelTimePicker(
    initialHour12: Int,
    initialMinute: Int,
    initialIsPm: Boolean,
    onTimeChange: (hour12: Int, minute: Int, isPm: Boolean) -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = LocalAppleColors.current
    var curHour by remember(initialHour12) { mutableIntStateOf(initialHour12.coerceIn(1, 12)) }
    var curMinute by remember(initialMinute) { mutableIntStateOf(initialMinute.coerceIn(0, 59)) }
    var curIsPm by remember(initialIsPm) { mutableStateOf(initialIsPm) }

    val rowHeight = 44.dp
    val pickerHeight = rowHeight * 5

    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(pickerHeight)
            .clip(RoundedCornerShape(16.dp))
            .background(colors.surface)
            .border(0.75.dp, colors.border, RoundedCornerShape(16.dp)),
        contentAlignment = Alignment.Center
    ) {
        // iOS Frosted Selection Lens Bar across the center row
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp)
                .height(rowHeight)
                .clip(RoundedCornerShape(13.dp))
                .background(colors.mintSurface)
                .border(0.9.dp, colors.borderActive, RoundedCornerShape(13.dp))
        )

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 18.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center
        ) {
            IosWheelColumn(
                items = HOURS_12,
                initialIndex = (curHour - 1).coerceIn(0, 11),
                infinite = true,
                rowHeight = rowHeight,
                modifier = Modifier.weight(1f),
                onIndexSelected = { idx ->
                    val h = idx + 1
                    if (h != curHour) {
                        curHour = h
                        onTimeChange(curHour, curMinute, curIsPm)
                    }
                }
            )

            Text(
                text = ":",
                color = colors.ink,
                fontSize = 26.sp,
                fontWeight = FontWeight.Medium,
                modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp)
            )

            IosWheelColumn(
                items = MINUTES_60,
                initialIndex = curMinute.coerceIn(0, 59),
                infinite = true,
                rowHeight = rowHeight,
                modifier = Modifier.weight(1f),
                onIndexSelected = { idx ->
                    if (idx != curMinute) {
                        curMinute = idx
                        onTimeChange(curHour, curMinute, curIsPm)
                    }
                }
            )

            Spacer(modifier = Modifier.width(8.dp))

            IosWheelColumn(
                items = PERIODS,
                initialIndex = if (curIsPm) 1 else 0,
                infinite = false,
                rowHeight = rowHeight,
                modifier = Modifier.weight(0.85f),
                onIndexSelected = { idx ->
                    val pm = idx == 1
                    if (pm != curIsPm) {
                        curIsPm = pm
                        onTimeChange(curHour, curMinute, curIsPm)
                    }
                }
            )
        }
    }
}

@Composable
private fun IosWheelColumn(
    items: List<String>,
    initialIndex: Int,
    infinite: Boolean,
    rowHeight: Dp,
    modifier: Modifier = Modifier,
    onIndexSelected: (Int) -> Unit
) {
    val colors = LocalAppleColors.current
    val haptics = LocalAppleHaptics.current
    val density = LocalDensity.current
    val count = items.size
    val totalCount = if (infinite) count * 400 else count
    val startListIndex = if (infinite) {
        val mid = (totalCount / 2) - ((totalCount / 2) % count)
        mid + initialIndex
    } else {
        initialIndex.coerceIn(0, count - 1)
    }

    val listState = rememberLazyListState(initialFirstVisibleItemIndex = startListIndex)
    val flingBehavior = rememberSnapFlingBehavior(lazyListState = listState)
    val halfPadding = rowHeight * 2

    LaunchedEffect(listState) {
        snapshotFlow {
            val info = listState.layoutInfo
            val center = (info.viewportStartOffset + info.viewportEndOffset) / 2
            val closest = info.visibleItemsInfo.minByOrNull { item ->
                abs((item.offset + item.size / 2) - center)
            }
            closest?.index?.let { it % count }
        }
            .distinctUntilChanged()
            .drop(1)
            .collect { selected ->
                if (selected != null) {
                    haptics.tick()
                    onIndexSelected(selected)
                }
            }
    }

    val rowHeightPx = with(density) { rowHeight.toPx() }.coerceAtLeast(1f)
    val fadeBrush = remember {
        Brush.verticalGradient(
            0.00f to Color.Transparent,
            0.22f to Color.Black,
            0.78f to Color.Black,
            1.00f to Color.Transparent
        )
    }

    LazyColumn(
        state = listState,
        flingBehavior = flingBehavior,
        contentPadding = PaddingValues(vertical = halfPadding),
        modifier = modifier
            .height(rowHeight * 5)
            .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
            .drawWithContent {
                drawContent()
                drawRect(brush = fadeBrush, blendMode = BlendMode.DstIn)
            },
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        items(count = totalCount) { rawIdx ->
            val label = items[rawIdx % count]
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(rowHeight)
                    .graphicsLayer {
                        val info = listState.layoutInfo
                        val itemInfo = info.visibleItemsInfo.firstOrNull { it.index == rawIdx }
                        if (itemInfo != null) {
                            val center = (info.viewportStartOffset + info.viewportEndOffset) / 2f
                            val itemCenter = itemInfo.offset + itemInfo.size / 2f
                            val norm = ((itemCenter - center) / (rowHeightPx * 2.2f)).coerceIn(-1f, 1f)
                            val absNorm = abs(norm)
                            cameraDistance = 12f * density.density
                            rotationX = -norm * 45f
                            scaleX = lerp(1f, 0.88f, absNorm)
                            scaleY = lerp(1f, 0.78f, absNorm * absNorm)
                            alpha = lerp(1f, 0.28f, absNorm)
                        }
                    },
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = label,
                    style = TextStyle(
                        color = colors.ink,
                        fontSize = 24.sp,
                        fontWeight = FontWeight.Medium,
                        fontFeatureSettings = "tnum",
                        platformStyle = PlatformTextStyle(includeFontPadding = false)
                    )
                )
            }
        }
    }
}
