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
import androidx.compose.foundation.layout.ColumnScope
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
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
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
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.util.lerp
import com.rahat.glassalarm.data.AlarmItem
import com.rahat.glassalarm.engine.AlarmVolume
import com.rahat.glassalarm.motion.AppleMotion
import com.rahat.glassalarm.motion.LocalAppleHaptics
import com.rahat.glassalarm.motion.applePressScale
import com.rahat.glassalarm.optics.LocalAppleColors
import kotlinx.coroutines.flow.distinctUntilChanged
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

private val HOURS_12 = (1..12).map { String.format(Locale.US, "%02d", it) }
private val MINUTES_60 = (0..59).map { String.format(Locale.US, "%02d", it) }
private val PERIODS = listOf("AM", "PM")

/**
 * Add / edit alarm sheet (Apple Clock style): solid grouped content, a big
 * reliable wheel time picker, and a clear Cancel | Title | Save header.
 *
 * Defensive notes (v2.3.0 add-flow crash hardening):
 * - All initial values are coerced into valid ranges, so a corrupt stored
 *   alarm/settings value can never seed the picker or the saved item with an
 *   out-of-range hour/minute.
 * - State is keyed by the alarm id only, never by the whole [AlarmItem] or by
 *   the live hour/minute values, so recomposition cannot reset sheet state
 *   mid-scroll.
 * - A brand-new alarm id is guaranteed not to collide with an existing alarm
 *   (a collision would silently replace that alarm instead of adding one).
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AddEditAlarmSheet(
    editingAlarm: AlarmItem?,
    existingAlarms: List<AlarmItem> = emptyList(),
    onDismiss: () -> Unit,
    onSave: (AlarmItem) -> Unit,
    onDelete: ((AlarmItem) -> Unit)? = null
) {
    val colors = LocalAppleColors.current
    val haptics = LocalAppleHaptics.current
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current
    val context = LocalContext.current

    // Key state by id only: a fresh sheet composition (open/close) recreates
    // it, and an equal-but-new AlarmItem instance cannot reset it mid-edit.
    val stateKey = editingAlarm?.id
    val initHour24 = (editingAlarm?.hour24 ?: 5).coerceIn(0, 23)
    val initMinute = (editingAlarm?.minute ?: 30).coerceIn(0, 59)
    var isPm by remember(stateKey) { mutableStateOf(initHour24 >= 12) }
    var hour12 by remember(stateKey) {
        val h = initHour24 % 12
        mutableIntStateOf(if (h == 0) 12 else h)
    }
    var minute by remember(stateKey) { mutableIntStateOf(initMinute) }
    var label by remember(stateKey) { mutableStateOf(editingAlarm?.label ?: "সকালের অ্যালার্ম") }
    var repeatDays by remember(stateKey) { mutableStateOf(editingAlarm?.repeatDays ?: emptySet()) }
    var enabled by remember(stateKey) { mutableStateOf(editingAlarm?.enabled ?: true) }

    val safeHour12 = hour12.coerceIn(1, 12)
    val safeMinute = minute.coerceIn(0, 59)
    val currentHour24 = when {
        !isPm && safeHour12 == 12 -> 0
        isPm && safeHour12 != 12 -> safeHour12 + 12
        else -> safeHour12
    }
    val duplicateAlarm = existingAlarms.firstOrNull { other ->
        other.enabled &&
            other.id != editingAlarm?.id &&
            other.hour24 == currentHour24 &&
            other.minute == safeMinute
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
                editingAlarm.minute == safeMinute &&
                editingAlarm.repeatDays == repeatDays
        }
        val newId = editingAlarm?.id ?: run {
            val taken = existingAlarms.mapTo(HashSet()) { it.id }
            var candidate = ((System.currentTimeMillis() % 40_000L).toInt() + 200)
                .coerceAtLeast(200)
            while (candidate in taken) candidate++
            candidate
        }
        val item = AlarmItem(
            id = newId,
            hour24 = currentHour24.coerceIn(0, 23),
            minute = safeMinute,
            label = label.trim().ifEmpty { "অ্যালার্ম" },
            enabled = enabled,
            repeatDays = repeatDays,
            // Snooze interval, ring duration and vibration are fixed default
            // behaviour (v2.5.0): no per-alarm options in the sheet, so save
            // the defaults — null custom values fall back to the engine's
            // default snooze/duration, and vibration is on.
            customSnoozeMinutes = null,
            customRingDurationMinutes = null,
            vibrate = true,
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
                .offset {
                    val y = sheetOffsetY.value
                    IntOffset(0, if (y.isFinite()) y.roundToInt() else 0)
                }
                .shadow(
                    elevation = 28.dp,
                    shape = RoundedCornerShape(topStart = 32.dp, topEnd = 32.dp),
                    ambientColor = colors.shadowColor.copy(alpha = 0.19f),
                    spotColor = colors.shadowColor.copy(alpha = 0.14f)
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
            // Grabber + header (drag down to dismiss)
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
                                if (dragAmount.isFinite()) {
                                    val next = sheetOffsetY.value + dragAmount
                                    val resisted = if (next < 0f) next * 0.2f else next
                                    if (resisted.isFinite()) {
                                        scope.launch { sheetOffsetY.snapTo(resisted) }
                                    }
                                }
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
                    .padding(top = 8.dp, bottom = 8.dp, start = 16.dp, end = 16.dp)
            ) {
                Box(
                    modifier = Modifier
                        .align(Alignment.CenterHorizontally)
                        .width(40.dp)
                        .height(4.dp)
                        .clip(CircleShape)
                        .background(colors.divider)
                )
                Spacer(modifier = Modifier.height(8.dp))

                // Cancel | Title | Save (orange) — fixed side widths keep the
                // title truly centred and stop any text wrapping.
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .width(84.dp)
                            .heightIn(min = 44.dp)
                            .clip(CircleShape)
                            .applePressScale(onClick = onDismiss)
                            .semantics(mergeDescendants = true) {
                                role = Role.Button
                                contentDescription = "বাতিল"
                            }
                            .padding(horizontal = 8.dp),
                        contentAlignment = Alignment.CenterStart
                    ) {
                        Text(
                            text = "বাতিল",
                            color = colors.secondary,
                            fontSize = 17.sp,
                            lineHeight = 23.sp,
                            fontWeight = FontWeight.Medium,
                            maxLines = 1,
                            softWrap = false,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Text(
                        text = if (editingAlarm == null) "নতুন অ্যালার্ম" else "অ্যালার্ম এডিট",
                        color = colors.ink,
                        fontSize = 17.sp,
                        lineHeight = 23.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        softWrap = false,
                        overflow = TextOverflow.Ellipsis,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.weight(1f)
                    )
                    Box(
                        modifier = Modifier.width(84.dp),
                        contentAlignment = Alignment.CenterEnd
                    ) {
                        Box(
                            modifier = Modifier
                                .heightIn(min = 38.dp)
                                .clip(CircleShape)
                                .background(colors.accent)
                                .applePressScale(glassBulge = true, onClick = { saveAndClose() })
                                .semantics(mergeDescendants = true) {
                                    role = Role.Button
                                    contentDescription = "সেভ"
                                }
                                .padding(horizontal = 18.dp, vertical = 7.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = "সেভ",
                                color = colors.onAccent,
                                fontSize = 15.sp,
                                lineHeight = 20.sp,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                softWrap = false
                            )
                        }
                    }
                }
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp, vertical = 8.dp)
            ) {
                // Big wheel time picker (hour | minute | AM/PM)
                IosWheelTimePicker(
                    initialHour12 = safeHour12,
                    initialMinute = safeMinute,
                    initialIsPm = isPm,
                    onTimeChange = { h, m, pm ->
                        hour12 = h.coerceIn(1, 12)
                        minute = m.coerceIn(0, 59)
                        isPm = pm
                    }
                )

                if (duplicateAlarm != null) {
                    Spacer(modifier = Modifier.height(12.dp))
                    Text(
                        text = "খেয়াল করুন: একই সময়ে আরেকটি চালু অ্যালার্ম আছে (${duplicateAlarm.label})। দুটোই একসঙ্গে বাজবে।",
                        color = colors.danger,
                        fontSize = 13.sp,
                        lineHeight = 18.sp
                    )
                }

                Spacer(modifier = Modifier.height(20.dp))

                // Grouped card: enabled + label
                GroupCard {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = "অ্যালার্ম চালু থাকবে",
                            color = colors.ink,
                            fontSize = 17.sp,
                            lineHeight = 23.sp,
                            maxLines = 1,
                            softWrap = false,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        AppleCheckToggle(
                            checked = enabled,
                            onCheckedChange = { enabled = it },
                            contentDescription = "অ্যালার্ম চালু থাকবে"
                        )
                    }
                    GroupDivider()
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 52.dp)
                            .padding(horizontal = 16.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "নাম",
                            color = colors.secondary,
                            fontSize = 15.sp,
                            lineHeight = 21.sp,
                            fontWeight = FontWeight.Medium,
                            maxLines = 1,
                            softWrap = false
                        )
                        Spacer(modifier = Modifier.width(12.dp))
                        Box(modifier = Modifier.weight(1f)) {
                            if (label.isEmpty()) {
                                Text(
                                    text = "অ্যালার্মের নাম",
                                    color = colors.secondary,
                                    fontSize = 17.sp,
                                    lineHeight = 23.sp,
                                    maxLines = 1,
                                    softWrap = false,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            BasicTextField(
                                value = label,
                                onValueChange = { label = it },
                                textStyle = TextStyle(
                                    color = colors.ink,
                                    fontSize = 17.sp,
                                    lineHeight = 23.sp,
                                    textAlign = TextAlign.End
                                ),
                                cursorBrush = SolidColor(colors.accent),
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(20.dp))
                SectionTitle("কোন কোন দিন বাজবে")
                Spacer(modifier = Modifier.height(8.dp))
                GroupCard {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 14.dp),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        DAY_CHIPS.forEach { (dayConst, shortBn) ->
                            val selected = dayConst in repeatDays
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .height(42.dp)
                                    .clip(CircleShape)
                                    .background(if (selected) colors.accent else colors.chipNeutral)
                                    .applePressScale(glassBulge = true, onClick = {
                                        repeatDays =
                                            if (selected) repeatDays - dayConst
                                            else repeatDays + dayConst
                                    })
                                    .semantics(mergeDescendants = true) {
                                        role = Role.Checkbox
                                        contentDescription = shortBn
                                        stateDescription =
                                            if (selected) "বাছা আছে" else "বাছা নেই"
                                    },
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = shortBn,
                                    color = if (selected) colors.onAccent else colors.ink,
                                    fontSize = 11.5.sp,
                                    lineHeight = 15.sp,
                                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                                    maxLines = 1,
                                    softWrap = false
                                )
                            }
                        }
                    }
                }

                if (volumeIsZero && enabled) {
                    Spacer(modifier = Modifier.height(16.dp))
                    Text(
                        text = "সতর্কতা: ফোনের অ্যালার্ম ভলিউম এখন শূন্য আছে। ভলিউম না বাড়ালে অ্যালার্মের শব্দ শোনা যাবে না।",
                        color = colors.danger,
                        fontSize = 13.sp,
                        lineHeight = 18.sp
                    )
                }

                if (editingAlarm != null && onDelete != null) {
                    Spacer(modifier = Modifier.height(20.dp))
                    GroupCard {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 52.dp)
                                .applePressScale(onClick = {
                                    haptics.impactMedium()
                                    onDelete(editingAlarm)
                                })
                                .semantics(mergeDescendants = true) {
                                    role = Role.Button
                                    contentDescription = "অ্যালার্ম মুছুন"
                                }
                                .padding(horizontal = 16.dp, vertical = 12.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    GlassIcons.Trash,
                                    contentDescription = null,
                                    tint = colors.danger,
                                    modifier = Modifier.size(19.dp)
                                )
                                Text(
                                    text = "অ্যালার্ম মুছুন",
                                    color = colors.danger,
                                    fontSize = 17.sp,
                                    lineHeight = 23.sp,
                                    maxLines = 1,
                                    softWrap = false
                                )
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(24.dp))
            }
        }
    }
}

@Composable
private fun SectionTitle(text: String) {
    val colors = LocalAppleColors.current
    Text(
        text = text,
        color = colors.secondary,
        fontSize = 13.sp,
        lineHeight = 18.sp,
        fontWeight = FontWeight.SemiBold,
        maxLines = 1,
        softWrap = false,
        overflow = TextOverflow.Ellipsis,
        modifier = Modifier.padding(horizontal = 4.dp)
    )
}

/** Solid iOS-style grouped card (no glass/blur over scrolling content). */
@Composable
private fun GroupCard(content: @Composable ColumnScope.() -> Unit) {
    val colors = LocalAppleColors.current
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .background(colors.surface)
            .then(
                if (!colors.isLight) Modifier.border(0.5.dp, colors.border, RoundedCornerShape(20.dp))
                else Modifier
            ),
        content = content
    )
}

@Composable
private fun GroupDivider() {
    val colors = LocalAppleColors.current
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 16.dp)
            .height(0.5.dp)
            .background(colors.divider)
    )
}

/**
 * Big iOS-style wheel time picker (Hour 01..12 | Minute 00..59 | AM/PM).
 *
 * The initial values are read once per composition of this picker. They are
 * deliberately NOT used as remember keys: the parent feeds the live value
 * back in on every wheel tick, and keying state on it reset the picker state
 * (and rebuilt the columns) on every tick.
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
    var curHour by remember { mutableIntStateOf(initialHour12.coerceIn(1, 12)) }
    var curMinute by remember { mutableIntStateOf(initialMinute.coerceIn(0, 59)) }
    var curIsPm by remember { mutableStateOf(initialIsPm) }
    val currentOnTimeChange by rememberUpdatedState(onTimeChange)

    val rowHeight = 46.dp
    val pickerHeight = rowHeight * 5

    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(pickerHeight)
            .clip(RoundedCornerShape(20.dp))
            .background(colors.surface)
            .then(
                if (!colors.isLight) Modifier.border(0.5.dp, colors.border, RoundedCornerShape(20.dp))
                else Modifier
            ),
        contentAlignment = Alignment.Center
    ) {
        // Authentic iOS neutral selection lens across the centre row (no orange tint/border)
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp)
                .height(rowHeight - 4.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(colors.puck)
        )

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center
        ) {
            IosWheelColumn(
                items = HOURS_12,
                initialIndex = (curHour - 1).coerceIn(0, HOURS_12.lastIndex),
                infinite = true,
                rowHeight = rowHeight,
                modifier = Modifier.weight(1f),
                onIndexSelected = { idx ->
                    val h = (idx + 1).coerceIn(1, 12)
                    if (h != curHour) {
                        curHour = h
                        currentOnTimeChange(curHour, curMinute, curIsPm)
                    }
                }
            )

            Text(
                text = ":",
                color = colors.ink,
                fontSize = 26.sp,
                lineHeight = 32.sp,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                softWrap = false,
                modifier = Modifier.padding(horizontal = 4.dp)
            )

            IosWheelColumn(
                items = MINUTES_60,
                initialIndex = curMinute.coerceIn(0, MINUTES_60.lastIndex),
                infinite = true,
                rowHeight = rowHeight,
                modifier = Modifier.weight(1f),
                onIndexSelected = { idx ->
                    val m = idx.coerceIn(0, 59)
                    if (m != curMinute) {
                        curMinute = m
                        currentOnTimeChange(curHour, curMinute, curIsPm)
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
                    val pm = idx.coerceIn(0, PERIODS.lastIndex) == 1
                    if (pm != curIsPm) {
                        curIsPm = pm
                        currentOnTimeChange(curHour, curMinute, curIsPm)
                    }
                }
            )
        }

        // Top and bottom soft fade masks (authentic UIPickerView depth, zero offscreen DstIn cost)
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(rowHeight * 1.35f)
                .align(Alignment.TopCenter)
                .background(
                    androidx.compose.ui.graphics.Brush.verticalGradient(
                        listOf(colors.surface, colors.surface.copy(alpha = 0f))
                    )
                )
        )
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(rowHeight * 1.35f)
                .align(Alignment.BottomCenter)
                .background(
                    androidx.compose.ui.graphics.Brush.verticalGradient(
                        listOf(colors.surface.copy(alpha = 0f), colors.surface)
                    )
                )
        )
    }
}

/**
 * One snap-scrolling wheel column.
 *
 * Reliability choices vs. the v2.3.0 version:
 * - No 3D rotationX/cameraDistance and no offscreen-composited DstIn fade
 *   mask over the whole LazyColumn (the heaviest, most GPU-sensitive part of
 *   the old picker); only a cheap alpha/scaleY layer effect remains.
 * - The repeated ("infinite") list is 60 cycles instead of 400, so the
 *   initial index and snap maths stay in a modest range while still giving
 *   ~30 full cycles of scroll in each direction.
 * - Every index is coerced/guarded (empty list, out-of-range initial index,
 *   null centre item), and selection is emitted only when it actually
 *   changes from the last emitted value — no drop(1) race that could fire a
 *   spurious callback/tick (or swallow the first real change) on open.
 */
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

    if (count == 0) {
        Box(modifier = modifier.height(rowHeight * 5))
        return
    }

    val safeInitialIndex = initialIndex.coerceIn(0, count - 1)
    val repeatCount = if (infinite) 60 else 1
    val totalCount = count * repeatCount
    val startListIndex = if (infinite) {
        val mid = (totalCount / 2) - ((totalCount / 2) % count)
        (mid + safeInitialIndex).coerceIn(0, totalCount - 1)
    } else {
        safeInitialIndex
    }

    val listState = rememberLazyListState(initialFirstVisibleItemIndex = startListIndex)
    val flingBehavior = rememberSnapFlingBehavior(lazyListState = listState)
    val halfPadding = rowHeight * 2
    val currentOnIndexSelected by rememberUpdatedState(onIndexSelected)

    LaunchedEffect(listState, count) {
        var lastEmitted = safeInitialIndex
        snapshotFlow {
            val info = listState.layoutInfo
            if (info.visibleItemsInfo.isEmpty()) {
                null
            } else {
                val center = (info.viewportStartOffset + info.viewportEndOffset) / 2
                info.visibleItemsInfo.minByOrNull { item ->
                    abs((item.offset + item.size / 2) - center)
                }?.index?.let { raw -> ((raw % count) + count) % count }
            }
        }
            .distinctUntilChanged()
            .collect { selected ->
                if (selected != null && selected in 0 until count && selected != lastEmitted) {
                    lastEmitted = selected
                    haptics.tick()
                    currentOnIndexSelected(selected)
                }
            }
    }

    val rowHeightPx = with(density) { rowHeight.toPx() }
        .takeIf { it.isFinite() && it > 0f } ?: 1f

    LazyColumn(
        state = listState,
        flingBehavior = flingBehavior,
        contentPadding = PaddingValues(vertical = halfPadding),
        modifier = modifier.height(rowHeight * 5),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        items(count = totalCount) { rawIdx ->
            val label = items.getOrNull(((rawIdx % count) + count) % count).orEmpty()
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(rowHeight)
                    .graphicsLayer {
                        val info = listState.layoutInfo
                        val itemInfo =
                            info.visibleItemsInfo.firstOrNull { it.index == rawIdx }
                        if (itemInfo != null) {
                            val center =
                                (info.viewportStartOffset + info.viewportEndOffset) / 2f
                            val itemCenter = itemInfo.offset + itemInfo.size / 2f
                            val norm = ((itemCenter - center) / (rowHeightPx * 2.2f))
                                .takeIf { it.isFinite() }
                                ?.coerceIn(-1f, 1f) ?: 0f
                            val absNorm = abs(norm)
                            scaleY = lerp(1f, 0.90f, absNorm).coerceIn(0.5f, 1f)
                            alpha = lerp(1f, 0.30f, absNorm).coerceIn(0.15f, 1f)
                        }
                    },
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = label,
                    style = TextStyle(
                        color = colors.ink,
                        fontSize = 25.sp,
                        lineHeight = 31.sp,
                        fontWeight = FontWeight.Medium,
                        fontFeatureSettings = "tnum",
                        platformStyle = PlatformTextStyle(includeFontPadding = false)
                    ),
                    maxLines = 1,
                    softWrap = false
                )
            }
        }
    }
}
