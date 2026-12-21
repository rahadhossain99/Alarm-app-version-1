package com.rahat.glassalarm.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitHorizontalTouchSlopOrCancellation
import androidx.compose.foundation.gestures.horizontalDrag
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import kotlinx.coroutines.flow.distinctUntilChanged
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.animation.core.animateFloat
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.PlatformTextStyle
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
import com.rahat.glassalarm.motion.AppleMotion
import com.rahat.glassalarm.motion.AppleRubberBandContainer
import com.rahat.glassalarm.motion.LocalAppleHaptics
import com.rahat.glassalarm.motion.applePressScale
import com.rahat.glassalarm.optics.LocalAppleColors
import com.rahat.glassalarm.optics.TopBarInsets
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.abs

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AlarmsListTab(
    alarms: List<AlarmItem>,
    settings: AlarmSettings,
    topInsets: TopBarInsets,
    onScrollCollapsedChange: (Boolean) -> Unit = {},
    canScheduleExact: Boolean,
    notificationsGranted: Boolean,
    canUseFullScreenIntent: Boolean,
    onRequestExactPermission: () -> Unit,
    onOpenNotificationSettings: () -> Unit,
    onOpenFullScreenSettings: () -> Unit,
    onToggleAlarm: (AlarmItem, Boolean) -> Unit,
    onEditAlarm: (AlarmItem) -> Unit,
    onDeleteAlarm: (AlarmItem) -> Unit,
    onSkipNext: (AlarmItem) -> Unit,
    onUndoSkip: (AlarmItem) -> Unit,
    onAddAlarm: () -> Unit,
    onTestRingNow: (AlarmItem) -> Unit,
    onQuickAddPreset: (hour24: Int, minute: Int, label: String) -> Unit
) {
    val colors = LocalAppleColors.current

    // Keep the countdown honest while the tab stays open.
    var nowMillis by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) {
        while (true) {
            delay(30_000L)
            nowMillis = System.currentTimeMillis()
        }
    }

    val nextTrigger = alarms
        .filter { it.enabled }
        .minOfOrNull { effectiveNextTriggerMillis(it, nowMillis) }
    val countdownText = nextTrigger?.let { trigger ->
        "পরবর্তী অ্যালার্ম: ${formatDayAndClockBn(trigger, nowMillis)} · ${formatDurationUntilBn(trigger, nowMillis)} পর"
    } ?: "কোনো অ্যালার্ম চালু নেই"

    val listState = rememberLazyListState()
    LaunchedEffect(listState) {
        snapshotFlow { listState.firstVisibleItemIndex > 0 || listState.firstVisibleItemScrollOffset > 48 }
            .distinctUntilChanged()
            .collect { onScrollCollapsedChange(it) }
    }

    AppleRubberBandContainer(modifier = Modifier.fillMaxSize().background(colors.background)) {
        LazyColumn(
            state = listState,
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(
                start = 16.dp,
                end = 16.dp,
                top = topInsets.contentTopPadding,
                bottom = topInsets.bottomNavPadding
            ),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // iOS Large Bold Title + Animated Countdown Subtitle + Summary Chips
            item(key = "countdown_header") {
                Column(modifier = Modifier.fillMaxWidth().padding(bottom = 4.dp)) {
                    Text(
                        text = "অ্যালার্ম",
                        style = TextStyle(
                            color = colors.ink,
                            fontSize = 34.sp,
                            lineHeight = 40.sp,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = (-0.6).sp,
                            platformStyle = PlatformTextStyle(includeFontPadding = false)
                        )
                    )
                    Spacer(Modifier.height(4.dp))
                    AnimatedContent(
                        targetState = countdownText,
                        transitionSpec = {
                            (slideInVertically(AppleMotion.tabSlide()) { 18 } + fadeIn(tween(180))) togetherWith
                                (slideOutVertically(AppleMotion.tabSlide()) { -18 } + fadeOut(tween(110)))
                        },
                        label = "countdownAnim"
                    ) { text ->
                        Text(
                            text = text,
                            style = TextStyle(
                                color = colors.secondary,
                                fontSize = 15.5.sp,
                                lineHeight = 22.sp,
                                fontWeight = FontWeight.Medium,
                                platformStyle = PlatformTextStyle(includeFontPadding = false)
                            )
                        )
                    }
                    Spacer(Modifier.height(10.dp))
                    FlowRow(
                        modifier = Modifier.animateContentSize(AppleMotion.cardGlow()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        SummaryChip("বাজবে: ${AlarmFormatters.formatMinutesBn(settings.ringDurationMinutes)}", highlighted = true)
                        SummaryChip("স্নুজ: ${AlarmFormatters.formatSnoozeActionLabel(settings.primarySnoozeMinutes)}", highlighted = false)
                    }
                }
            }

            // Permission health: only shown while something needed is off.
            if (!canScheduleExact || !notificationsGranted || !canUseFullScreenIntent) {
                item(key = "permission_health_banner") {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(16.dp))
                            .background(colors.mintSurface)
                            .padding(horizontal = 14.dp, vertical = 6.dp)
                    ) {
                        Text(
                            "অ্যালার্ম ঠিকমতো বাজাতে কয়েকটি অনুমতি দরকার",
                            color = colors.accentTextOnTint,
                            fontSize = 13.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.padding(top = 8.dp, bottom = 2.dp)
                        )
                        if (!canScheduleExact) {
                            PermissionIssueRow(
                                text = "নির্ভুল সময়ে বাজানোর অনুমতি বন্ধ আছে — অ্যালার্ম দেরি করে বাজতে পারে।",
                                buttonLabel = "অনুমতি দিন",
                                onClick = onRequestExactPermission
                            )
                        }
                        if (!notificationsGranted) {
                            PermissionIssueRow(
                                text = "নোটিফিকেশনের অনুমতি বন্ধ আছে — বাজলে পর্দায় কিছু দেখা যাবে না।",
                                buttonLabel = "চালু করুন",
                                onClick = onOpenNotificationSettings
                            )
                        }
                        if (!canUseFullScreenIntent) {
                            PermissionIssueRow(
                                text = "লক করা পর্দায় পুরো স্ক্রিনে অ্যালার্ম দেখানোর অনুমতি বন্ধ আছে।",
                                buttonLabel = "চালু করুন",
                                onClick = onOpenFullScreenSettings
                            )
                        }
                    }
                }
            }

            // Calm empty state when there is nothing yet.
            if (alarms.isEmpty()) {
                item(key = "empty_state") {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 24.dp, bottom = 8.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            GlassIcons.AlarmClock,
                            contentDescription = null,
                            tint = colors.secondary,
                            modifier = Modifier.size(44.dp)
                        )
                        Text(
                            "এখনো কোনো অ্যালার্ম নেই",
                            color = colors.ink,
                            fontSize = 17.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            "প্রথম অ্যালার্মটি যোগ করুন — সকালে ঠিক সময়ে উঠতে সাহায্য করবে।",
                            color = colors.secondary,
                            fontSize = 13.5.sp,
                            lineHeight = 19.sp,
                            modifier = Modifier.padding(horizontal = 24.dp)
                        )
                        Box(
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .clip(CircleShape)
                                .background(colors.accent)
                                .applePressScale(glassBulge = true, onClick = onAddAlarm)
                                .semantics(mergeDescendants = true) {
                                    role = Role.Button
                                    contentDescription = "অ্যালার্ম যোগ করুন"
                                }
                                .padding(horizontal = 22.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(GlassIcons.Plus, contentDescription = null, tint = Color.White, modifier = Modifier.size(16.dp))
                                Text("অ্যালার্ম যোগ করুন", color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                            }
                        }
                    }
                }
            }

            // Alarm Cards with animateItem() placement springs & swipe-to-delete!
            items(alarms, key = { it.id }) { alarm ->
                SwipeableAlarmCard(
                    alarm = alarm,
                    settings = settings,
                    nowMillis = nowMillis,
                    onToggle = { onToggleAlarm(alarm, it) },
                    onClick = { onEditAlarm(alarm) },
                    onDelete = { onDeleteAlarm(alarm) },
                    onSkipNext = { onSkipNext(alarm) },
                    onUndoSkip = { onUndoSkip(alarm) },
                    onTest = { onTestRingNow(alarm) },
                    modifier = Modifier.animateItem(
                        fadeInSpec = tween(220),
                        placementSpec = AppleMotion.cardReorder(),
                        fadeOutSpec = tween(140)
                    )
                )
            }

            // Balanced quick-add presets when list has 0 or 1 alarm so screen never feels empty!
            if (alarms.size <= 1) {
                item(key = "quick_add_presets") {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 12.dp)
                            .shadow(2.dp, RoundedCornerShape(16.dp), ambientColor = Color.Black.copy(alpha = 0.06f), spotColor = Color.Black.copy(alpha = 0.06f))
                            .clip(RoundedCornerShape(16.dp))
                            .background(colors.surface)
                            .border(0.75.dp, colors.border, RoundedCornerShape(16.dp))
                            .padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Text(
                            "দ্রুত অ্যালার্ম যোগ করুন",
                            color = colors.ink,
                            fontSize = 14.5.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            PresetPill("ফজর • ০৫:১৫") { onQuickAddPreset(5, 15, "ফজরের নামাজ") }
                            PresetPill("ব্যায়াম • ০৬:৩০") { onQuickAddPreset(6, 30, "সকালের ব্যায়াম") }
                            PresetPill("পাওয়ার ন্যাপ • ১৫:০০") { onQuickAddPreset(15, 0, "পাওয়ার ন্যাপ") }
                        }
                        Text(
                            "টিপস: যেকোনো অ্যালার্ম বাম দিকে টেনে সহজেই মুছতে পারবেন।",
                            color = colors.secondary,
                            fontSize = 12.sp
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun PermissionIssueRow(text: String, buttonLabel: String, onClick: () -> Unit) {
    val colors = LocalAppleColors.current
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(
            text,
            color = colors.accentTextOnTint,
            fontSize = 12.5.sp,
            lineHeight = 17.sp,
            modifier = Modifier.weight(1f)
        )
        Spacer(Modifier.width(10.dp))
        Box(
            modifier = Modifier
                .heightIn(min = 44.dp)
                .clip(CircleShape)
                .background(colors.surface)
                .applePressScale(glassBulge = true, onClick = onClick)
                .semantics(mergeDescendants = true) {
                    role = Role.Button
                    contentDescription = buttonLabel
                }
                .padding(horizontal = 14.dp),
            contentAlignment = Alignment.Center
        ) {
            Text(buttonLabel, color = colors.accentTextOnTint, fontSize = 13.sp, fontWeight = FontWeight.Bold)
        }
    }
}

@Composable
private fun PresetPill(label: String, onClick: () -> Unit) {
    val colors = LocalAppleColors.current
    Row(
        modifier = Modifier
            .heightIn(min = 44.dp)
            .clip(CircleShape)
            .background(colors.mintSurface)
            .applePressScale(glassBulge = true, onClick = onClick)
            .semantics(mergeDescendants = true) {
                role = Role.Button
                contentDescription = label
            }
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        Icon(GlassIcons.Plus, contentDescription = null, tint = colors.accentTextOnTint, modifier = Modifier.size(14.dp))
        Text(
            text = label,
            style = TextStyle(
                color = colors.accentTextOnTint,
                fontSize = 12.5.sp,
                fontWeight = FontWeight.Medium,
                platformStyle = PlatformTextStyle(includeFontPadding = false)
            )
        )
    }
}

@Composable
private fun SummaryChip(text: String, highlighted: Boolean) {
    val colors = LocalAppleColors.current
    Box(
        modifier = Modifier
            .clip(CircleShape)
            .background(if (highlighted) colors.mintSurface else colors.chipNeutral)
            .padding(horizontal = 12.dp, vertical = 7.dp)
    ) {
        Text(
            text = text,
            style = TextStyle(
                color = if (highlighted) colors.accentTextOnTint else colors.secondary,
                fontSize = 12.5.sp,
                fontWeight = FontWeight.Medium,
                platformStyle = PlatformTextStyle(includeFontPadding = false)
            )
        )
    }
}

@Composable
private fun SwipeableAlarmCard(
    alarm: AlarmItem,
    settings: AlarmSettings,
    nowMillis: Long,
    onToggle: (Boolean) -> Unit,
    onClick: () -> Unit,
    onDelete: () -> Unit,
    onSkipNext: () -> Unit,
    onUndoSkip: () -> Unit,
    onTest: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = LocalAppleColors.current
    val haptics = LocalAppleHaptics.current
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current
    val maxRevealPx = with(density) { 78.dp.toPx() }
    val offsetX = remember { Animatable(0f) }

    val (timeText, period) = AlarmFormatters.formatTime12h(alarm.hour24, alarm.minute)
    val effectiveSnooze = alarm.customSnoozeMinutes ?: settings.primarySnoozeMinutes
    val effectiveDur = alarm.customRingDurationMinutes ?: settings.ringDurationMinutes

    Box(modifier = modifier.fillMaxWidth()) {
        // Revealed Delete Action Pill on left swipe
        val showDelete by remember(maxRevealPx) { derivedStateOf { (-offsetX.value / maxRevealPx) > 0.05f } }
        if (showDelete) {
            Box(
                modifier = Modifier
                    .align(Alignment.CenterEnd)
                    .padding(end = 6.dp)
                    .graphicsLayer {
                        val p = (-offsetX.value / maxRevealPx).coerceIn(0f, 1f)
                        scaleX = 0.65f + 0.35f * p
                        scaleY = 0.65f + 0.35f * p
                        alpha = p
                    }
                    .size(56.dp)
                    .clip(CircleShape)
                    .background(colors.danger)
                    .applePressScale(onClick = {
                        haptics.impactMedium()
                        onDelete()
                    }),
                contentAlignment = Alignment.Center
            ) {
                Icon(GlassIcons.Trash, contentDescription = "মুছুন", tint = Color.White, modifier = Modifier.size(22.dp))
            }
        }

        // Foreground alarm card: flat white grouped surface
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .graphicsLayer { translationX = offsetX.value }
                .shadow(
                    elevation = 2.dp,
                    shape = RoundedCornerShape(16.dp),
                    ambientColor = Color.Black.copy(alpha = 0.06f),
                    spotColor = Color.Black.copy(alpha = 0.06f)
                )
                .clip(RoundedCornerShape(16.dp))
                .background(colors.surface)
                .border(0.75.dp, colors.border, RoundedCornerShape(16.dp))
                .pointerInput(alarm.id) {
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        val dragStart = awaitHorizontalTouchSlopOrCancellation(down.id) { change, over ->
                            if (over < 0f || offsetX.value < 0f) {
                                change.consume()
                                scope.launch {
                                    offsetX.snapTo((offsetX.value + over).coerceIn(-maxRevealPx * 1.15f, 0f))
                                }
                            }
                        }
                        if (dragStart != null) {
                            horizontalDrag(dragStart.id) { change ->
                                val dx = change.positionChange().x
                                change.consume()
                                scope.launch {
                                    offsetX.snapTo((offsetX.value + dx).coerceIn(-maxRevealPx * 1.15f, 0f))
                                }
                            }
                            val shouldOpen = offsetX.value < -maxRevealPx * 0.45f
                            scope.launch {
                                offsetX.animateTo(
                                    if (shouldOpen) -maxRevealPx else 0f,
                                    AppleMotion.puckSnap()
                                )
                            }
                        }
                    }
                }
                .applePressScale(pressedScale = 0.975f, glassBulge = true, onClick = {
                    if (abs(offsetX.value) > 4f) {
                        scope.launch { offsetX.animateTo(0f, AppleMotion.puckSnap()) }
                    } else onClick()
                })
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f)) {
            Column(
                modifier = Modifier
                    .semantics(mergeDescendants = true) {
                        contentDescription = buildString {
                            append(alarm.label)
                            append(", ")
                            append(formatBengaliClockBn(alarm.hour24, alarm.minute))
                            append(", ")
                            append(AlarmFormatters.formatRepeatDaysBn(alarm.repeatDays))
                            append(if (alarm.enabled) ", চালু আছে" else ", বন্ধ আছে")
                            if (isSkipActive(alarm, nowMillis)) append(", পরেরবার বাদ যাবে")
                        }
                    }
            ) {
                Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = timeText,
                        style = TextStyle(
                            color = if (alarm.enabled) colors.ink else colors.secondary,
                            fontSize = 44.sp,
                            lineHeight = 48.sp,
                            fontWeight = FontWeight.Light,
                            letterSpacing = (-1.0).sp,
                            fontFeatureSettings = "tnum",
                            platformStyle = PlatformTextStyle(includeFontPadding = false)
                        )
                    )
                    Text(
                        text = period,
                        color = colors.secondary,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Medium,
                        modifier = Modifier.padding(bottom = 6.dp)
                    )
                }
                Spacer(Modifier.height(3.dp))
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(7.dp)
                ) {
                    if (alarm.enabled) {
                        BreathingAccentDot(color = colors.accent)
                    }
                    Text(
                        text = alarm.label,
                        color = if (alarm.enabled) colors.ink else colors.secondary,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Medium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Spacer(Modifier.height(6.dp))
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(if (alarm.enabled) colors.mintSurface else colors.chipNeutral)
                            .padding(horizontal = 8.dp, vertical = 3.dp)
                    ) {
                        Text(
                            text = AlarmFormatters.formatRepeatDaysBn(alarm.repeatDays),
                            style = TextStyle(
                                color = if (alarm.enabled) colors.accentTextOnTint else colors.secondary,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold,
                                platformStyle = PlatformTextStyle(includeFontPadding = false)
                            )
                        )
                    }
                    Text(
                        text = "বাজবে ${AlarmFormatters.formatMinutesBn(effectiveDur)} • স্নুজ ${AlarmFormatters.formatSnoozeShortBn(effectiveSnooze)}",
                        color = colors.secondary,
                        fontSize = 11.5.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            // Skip-next-occurrence state / action for repeating alarms.
            val skipActive = isSkipActive(alarm, nowMillis)
            if (alarm.enabled && alarm.repeatDays.isNotEmpty()) {
                Spacer(Modifier.height(4.dp))
                if (skipActive) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .clip(CircleShape)
                                .background(colors.chipNeutral)
                                .padding(horizontal = 8.dp, vertical = 3.dp)
                        ) {
                            Text(
                                text = "পরেরবার বাদ যাবে",
                                style = TextStyle(
                                    color = colors.secondary,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    platformStyle = PlatformTextStyle(includeFontPadding = false)
                                )
                            )
                        }
                        Box(
                            modifier = Modifier
                                .heightIn(min = 44.dp)
                                .clip(CircleShape)
                                .applePressScale(glassBulge = true, onClick = onUndoSkip)
                                .semantics(mergeDescendants = true) {
                                    role = Role.Button
                                    contentDescription = "বাদ দেওয়া ফিরিয়ে আনুন, ${alarm.label}"
                                }
                                .padding(horizontal = 8.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                "ফিরিয়ে আনুন",
                                color = colors.accentTextOnTint,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }
                } else {
                    Box(
                        modifier = Modifier
                            .heightIn(min = 44.dp)
                            .clip(CircleShape)
                            .applePressScale(glassBulge = true, onClick = onSkipNext)
                            .semantics(mergeDescendants = true) {
                                role = Role.Button
                                contentDescription = "শুধু পরেরবার বাদ দিন, ${alarm.label}"
                            }
                            .padding(horizontal = 4.dp),
                        contentAlignment = Alignment.CenterStart
                    ) {
                        Text(
                            "শুধু পরেরবার বাদ দিন",
                            color = colors.secondary,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Medium
                        )
                    }
                }
            }
            }

            Spacer(Modifier.width(10.dp))
            Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(10.dp)) {
                AppleCheckToggle(
                    checked = alarm.enabled,
                    onCheckedChange = onToggle,
                    contentDescription = "${alarm.label} অ্যালার্ম"
                )
                Row(
                    modifier = Modifier
                        .heightIn(min = 44.dp)
                        .clip(CircleShape)
                        .background(if (alarm.enabled) colors.mintSurface else colors.chipNeutral)
                        .applePressScale(glassBulge = true, onClick = {
                            haptics.impactMedium()
                            onTest()
                        })
                        .semantics(mergeDescendants = true) {
                            role = Role.Button
                            contentDescription = "টেস্ট অ্যালার্ম বাজান, ${alarm.label}"
                        }
                        .padding(horizontal = 10.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Icon(
                        GlassIcons.Play,
                        contentDescription = null,
                        tint = if (alarm.enabled) colors.accentTextOnTint else colors.ink,
                        modifier = Modifier.size(11.dp)
                    )
                    Text(
                        "টেস্ট",
                        style = TextStyle(
                            color = if (alarm.enabled) colors.accentTextOnTint else colors.ink,
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            platformStyle = PlatformTextStyle(includeFontPadding = false)
                        )
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SoundsTab(
    tones: List<ToneOption>,
    selectedUri: String,
    playingUri: String?,
    topInsets: TopBarInsets,
    onScrollCollapsedChange: (Boolean) -> Unit = {},
    onSelectAndTogglePlay: (ToneOption) -> Unit
) {
    val colors = LocalAppleColors.current
    var selectedCategory by remember { mutableStateOf(com.rahat.glassalarm.engine.ToneCategory.ALL) }

    val activeTone = remember(tones, selectedUri) {
        tones.firstOrNull { it.uriString == selectedUri } ?: tones.firstOrNull()
    }
    val filteredTones = remember(tones, selectedCategory) {
        if (selectedCategory == com.rahat.glassalarm.engine.ToneCategory.ALL) tones
        else tones.filter { it.category == selectedCategory }
    }

    val listState = rememberLazyListState()
    LaunchedEffect(listState) {
        snapshotFlow { listState.firstVisibleItemIndex > 0 || listState.firstVisibleItemScrollOffset > 48 }
            .distinctUntilChanged()
            .collect { onScrollCollapsedChange(it) }
    }

    AppleRubberBandContainer(modifier = Modifier.fillMaxSize().background(colors.background)) {
        LazyColumn(
            state = listState,
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(
                start = 16.dp,
                end = 16.dp,
                top = topInsets.contentTopPadding,
                bottom = topInsets.bottomNavPadding
            ),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            item(key = "sounds_large_title") {
                Text(
                    text = "সাউন্ড",
                    style = TextStyle(
                        color = colors.ink,
                        fontSize = 34.sp,
                        lineHeight = 40.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = (-0.6).sp,
                        platformStyle = PlatformTextStyle(includeFontPadding = false)
                    ),
                    modifier = Modifier.padding(bottom = 2.dp)
                )
            }
            // Hero "বর্তমান অ্যালার্ম টোন" card with live animated equalizer
            if (activeTone != null) {
                item(key = "hero_tone") {
                    val isHeroPlaying = playingUri == activeTone.uriString
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .shadow(2.dp, RoundedCornerShape(20.dp), ambientColor = Color.Black.copy(alpha = 0.06f), spotColor = Color.Black.copy(alpha = 0.06f))
                            .clip(RoundedCornerShape(20.dp))
                            .background(colors.surface)
                            .border(0.75.dp, colors.border, RoundedCornerShape(20.dp))
                            .applePressScale(glassBulge = true, onClick = {
                                onSelectAndTogglePlay(activeTone)
                            })
                            .semantics(mergeDescendants = true) {
                                role = Role.Button
                                contentDescription = if (isHeroPlaying) {
                                    "বর্তমান টোন ${activeTone.title} বাজছে, থামাতে ট্যাপ করুন"
                                } else {
                                    "বর্তমান টোন ${activeTone.title}, শুনতে ট্যাপ করুন"
                                }
                            }
                            .padding(18.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                                modifier = Modifier.weight(1f)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(52.dp)
                                        .clip(CircleShape)
                                        .background(colors.accent),
                                    contentAlignment = Alignment.Center
                                ) {
                                    if (isHeroPlaying) {
                                        LiveEqualizerBars(color = Color.White, barCount = 4, heightDp = 20)
                                    } else {
                                        Icon(GlassIcons.MusicTone, contentDescription = null, tint = Color.White, modifier = Modifier.size(24.dp))
                                    }
                                }
                                Column {
                                    Text(
                                        "বর্তমান অ্যালার্ম টোন",
                                        color = colors.secondary,
                                        fontSize = 11.5.sp,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                    Spacer(Modifier.height(2.dp))
                                    Text(
                                        activeTone.title,
                                        color = colors.ink,
                                        fontSize = 18.sp,
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        activeTone.subtitle,
                                        color = colors.secondary,
                                        fontSize = 12.sp,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                            Spacer(Modifier.width(8.dp))
                            Box(
                                modifier = Modifier
                                    .clip(CircleShape)
                                    .background(if (isHeroPlaying) colors.accent else colors.mintSurface)
                                    .padding(horizontal = 14.dp, vertical = 9.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                                    Icon(
                                        if (isHeroPlaying) GlassIcons.Stop else GlassIcons.Play,
                                        contentDescription = null,
                                        tint = if (isHeroPlaying) Color.White else colors.accentTextOnTint,
                                        modifier = Modifier.size(12.dp)
                                    )
                                    Text(
                                        if (isHeroPlaying) "থামান" else "শুনুন",
                                        style = TextStyle(
                                            color = if (isHeroPlaying) Color.White else colors.accentTextOnTint,
                                            fontSize = 12.5.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            platformStyle = PlatformTextStyle(includeFontPadding = false)
                                        )
                                    )
                                }
                            }
                        }
                        Spacer(Modifier.height(12.dp))
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .clip(CircleShape)
                                    .background(colors.chipNeutral)
                                    .padding(horizontal = 10.dp, vertical = 4.dp)
                            ) {
                                Text(
                                    activeTone.category.labelBn,
                                    color = colors.secondary,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                            Box(
                                modifier = Modifier
                                    .clip(CircleShape)
                                    .background(colors.chipNeutral)
                                    .padding(horizontal = 10.dp, vertical = 4.dp)
                            ) {
                                Text(
                                    activeTone.durationLabel,
                                    color = colors.secondary,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Medium
                                )
                            }
                        }
                    }
                }
            }

            // Smooth Category Filter Pills
            item(key = "tone_categories") {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.padding(top = 2.dp, bottom = 2.dp)
                ) {
                    com.rahat.glassalarm.engine.ToneCategory.entries.forEach { cat ->
                        TonalSelectChip(
                            label = cat.labelBn,
                            selected = selectedCategory == cat,
                            onClick = { selectedCategory = cat }
                        )
                    }
                }
            }

            // Tone cards with neutral badges & live equalizer wave
            items(filteredTones, key = { it.uriString.ifBlank { it.title } }) { tone ->
                val isSelected = tone.uriString == selectedUri
                val isPlaying = playingUri == tone.uriString

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .animateItem(
                            fadeInSpec = tween(200),
                            placementSpec = AppleMotion.cardReorder(),
                            fadeOutSpec = tween(120)
                        )
                        .shadow(2.dp, RoundedCornerShape(16.dp), ambientColor = Color.Black.copy(alpha = 0.06f), spotColor = Color.Black.copy(alpha = 0.06f))
                        .clip(RoundedCornerShape(16.dp))
                        .background(colors.surface)
                        .border(0.75.dp, colors.border, RoundedCornerShape(16.dp))
                        .applePressScale(glassBulge = true, onClick = {
                            onSelectAndTogglePlay(tone)
                        })
                        .semantics(mergeDescendants = true) {
                            role = Role.Button
                            contentDescription = buildString {
                                append(tone.title)
                                if (isSelected) append(", বর্তমান টোন")
                                append(if (isPlaying) ", বাজছে, থামাতে ট্যাপ করুন" else ", শুনতে ট্যাপ করুন")
                            }
                        }
                        .padding(horizontal = 14.dp, vertical = 13.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(44.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(
                                    when {
                                        isPlaying -> colors.accent
                                        isSelected -> colors.mintSurface
                                        else -> colors.chipNeutral
                                    }
                                ),
                            contentAlignment = Alignment.Center
                        ) {
                            if (isPlaying) {
                                LiveEqualizerBars(color = Color.White, barCount = 3, heightDp = 16)
                            } else {
                                Icon(
                                    imageVector = if (tone.isBuiltIn) GlassIcons.Bell else GlassIcons.MusicTone,
                                    contentDescription = null,
                                    tint = if (isSelected) colors.accentTextOnTint else colors.secondary,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Text(
                                    tone.title,
                                    color = colors.ink,
                                    fontSize = 15.sp,
                                    fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                if (tone.isBuiltIn) {
                                    Box(
                                        modifier = Modifier
                                            .clip(CircleShape)
                                            .background(colors.chipNeutral)
                                            .padding(horizontal = 6.dp, vertical = 2.dp)
                                    ) {
                                        Text(
                                            tone.category.labelBn,
                                            color = colors.secondary,
                                            fontSize = 10.sp,
                                            fontWeight = FontWeight.Bold
                                        )
                                    }
                                }
                            }
                            Spacer(Modifier.height(2.dp))
                            Text(
                                "${tone.subtitle} • ${tone.durationLabel}",
                                color = colors.secondary,
                                fontSize = 12.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                    Spacer(Modifier.width(8.dp))
                    Box(
                        modifier = Modifier
                            .size(44.dp)
                            .clip(CircleShape)
                            .background(if (isPlaying) colors.accent else if (isSelected) colors.mintSurface else colors.chipNeutral),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = if (isPlaying) GlassIcons.Stop else GlassIcons.Play,
                            contentDescription = null,
                            tint = if (isPlaying) Color.White else if (isSelected) colors.accentTextOnTint else colors.ink,
                            modifier = Modifier.size(14.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun LiveEqualizerBars(color: Color, barCount: Int = 3, heightDp: Int = 18) {
    val inf = androidx.compose.animation.core.rememberInfiniteTransition(label = "eq")
    val factors = (0 until barCount).map { idx ->
        inf.animateFloat(
            initialValue = 0.25f,
            targetValue = 1.0f,
            animationSpec = androidx.compose.animation.core.infiniteRepeatable(
                animation = tween(durationMillis = 360 + idx * 110),
                repeatMode = androidx.compose.animation.core.RepeatMode.Reverse
            ),
            label = "bar$idx"
        )
    }
    Row(
        horizontalArrangement = Arrangement.spacedBy(2.5.dp),
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.height(heightDp.dp)
    ) {
        factors.forEach { f ->
            Box(
                modifier = Modifier
                    .width(3.dp)
                    .height(heightDp.dp)
                    .graphicsLayer { scaleY = f.value }
                    .clip(CircleShape)
                    .background(color)
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SettingsTab(
    settings: AlarmSettings,
    topInsets: TopBarInsets,
    onScrollCollapsedChange: (Boolean) -> Unit = {},
    onSettingsChange: (AlarmSettings) -> Unit
) {
    val colors = LocalAppleColors.current

    val listState = rememberLazyListState()
    LaunchedEffect(listState) {
        snapshotFlow { listState.firstVisibleItemIndex > 0 || listState.firstVisibleItemScrollOffset > 48 }
            .distinctUntilChanged()
            .collect { onScrollCollapsedChange(it) }
    }

    AppleRubberBandContainer(modifier = Modifier.fillMaxSize().background(colors.background)) {
        LazyColumn(
            state = listState,
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(
                start = 16.dp,
                end = 16.dp,
                top = topInsets.contentTopPadding,
                bottom = topInsets.bottomNavPadding
            ),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            item(key = "settings_large_title") {
                Text(
                    text = "সেটিংস",
                    style = TextStyle(
                        color = colors.ink,
                        fontSize = 34.sp,
                        lineHeight = 40.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = (-0.6).sp,
                        platformStyle = PlatformTextStyle(includeFontPadding = false)
                    ),
                    modifier = Modifier.padding(bottom = 2.dp)
                )
            }

            // 1. Appearance: system / light / dark
            item(key = "appearance") {
                SettingsGroupCard(title = "চেহারা") {
                    Text(
                        "সিস্টেম বেছে নিলে ফোনের হালকা/গাঢ় সেটিং অনুযায়ী অ্যাপ বদলাবে।",
                        color = colors.secondary,
                        fontSize = 12.5.sp,
                        lineHeight = 18.sp
                    )
                    Spacer(Modifier.height(10.dp))
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        TonalSelectChip(
                            label = "সিস্টেম",
                            selected = settings.appearanceMode == "SYSTEM",
                            onClick = { onSettingsChange(settings.copy(appearanceMode = "SYSTEM", darkTheme = false)) }
                        )
                        TonalSelectChip(
                            label = "হালকা",
                            selected = settings.appearanceMode == "LIGHT",
                            onClick = { onSettingsChange(settings.copy(appearanceMode = "LIGHT", darkTheme = false)) }
                        )
                        TonalSelectChip(
                            label = "গাঢ়",
                            selected = settings.appearanceMode == "DARK",
                            onClick = { onSettingsChange(settings.copy(appearanceMode = "DARK", darkTheme = true)) }
                        )
                    }
                }
            }

            // 2. Ring duration
            item(key = "ring_duration") {
                SettingsGroupCard(title = "কতক্ষণ ধরে বাজবে") {
                    Text(
                        "বন্ধ না করলে এই সময় পর অ্যালার্ম নিজে থেকে থেমে যাবে।",
                        color = colors.secondary,
                        fontSize = 12.5.sp,
                        lineHeight = 18.sp
                    )
                    Spacer(Modifier.height(10.dp))
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        AlarmFormatters.ALLOWED_RING_DURATIONS.forEach { dur ->
                            TonalSelectChip(
                                label = AlarmFormatters.formatMinutesBn(dur),
                                selected = settings.ringDurationMinutes == dur,
                                onClick = { onSettingsChange(settings.copy(ringDurationMinutes = dur)) }
                            )
                        }
                    }
                }
            }

            // 3. Snooze interval + how many times snoozing is allowed
            item(key = "primary_snooze") {
                SettingsGroupCard(title = "স্নুজ") {
                    Text(
                        "স্নুজ চাপলে কতক্ষণ পর আবার বাজবে, সেটা বেছে নিন। এখন বাছা আছে ${AlarmFormatters.formatSnoozeActionLabel(settings.primarySnoozeMinutes)}।",
                        color = colors.secondary,
                        fontSize = 12.5.sp,
                        lineHeight = 18.5.sp
                    )
                    Spacer(Modifier.height(10.dp))
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        AlarmFormatters.ALLOWED_SNOOZE_MINUTES.forEach { min ->
                            TonalSelectChip(
                                label = AlarmFormatters.formatMinutesBn(min),
                                selected = settings.primarySnoozeMinutes == min,
                                onClick = { onSettingsChange(settings.copy(primarySnoozeMinutes = min)) }
                            )
                        }
                    }
                    Spacer(Modifier.height(14.dp))
                    HorizontalDivider(color = colors.divider, thickness = 0.5.dp)
                    Spacer(Modifier.height(12.dp))
                    Text(
                        "একবারে সর্বোচ্চ কতবার স্নুজ করা যাবে",
                        color = colors.ink,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Medium
                    )
                    Spacer(Modifier.height(8.dp))
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        listOf(1, 2, 3, 5).forEach { count ->
                            TonalSelectChip(
                                label = "${AlarmFormatters.toBengaliNumber(count)} বার",
                                selected = settings.maxSnoozeCount == count,
                                onClick = { onSettingsChange(settings.copy(maxSnoozeCount = count)) }
                            )
                        }
                    }
                }
            }

            // 4. Bedtime reminder
            item(key = "bedtime_reminder") {
                SettingsGroupCard(title = "ঘুমানোর কথা মনে করিয়ে দিন") {
                    Text(
                        "প্রতিদিন এই সময়ে ঘুমাতে যাওয়ার একটি ভদ্র মনে-করিয়ে-দেওয়া বার্তা পাবেন।",
                        color = colors.secondary,
                        fontSize = 12.5.sp,
                        lineHeight = 18.sp
                    )
                    SettingsSwitchRow(
                        label = "মনে করিয়ে দিন",
                        checked = settings.bedtimeReminderEnabled,
                        onCheckedChange = { onSettingsChange(settings.copy(bedtimeReminderEnabled = it)) }
                    )
                    if (settings.bedtimeReminderEnabled) {
                        Text(
                            "সময়: ${formatBengaliClockBn(settings.bedtimeHour, settings.bedtimeMinute)}",
                            color = colors.ink,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Medium
                        )
                        Spacer(Modifier.height(8.dp))
                        IosWheelTimePicker(
                            initialHour12 = when (val h = settings.bedtimeHour % 12) {
                                0 -> 12
                                else -> h
                            },
                            initialMinute = settings.bedtimeMinute,
                            initialIsPm = settings.bedtimeHour >= 12,
                            onTimeChange = { h12, minute, isPm ->
                                val h24 = when {
                                    !isPm && h12 == 12 -> 0
                                    isPm && h12 != 12 -> h12 + 12
                                    else -> h12
                                }
                                if (h24 != settings.bedtimeHour || minute != settings.bedtimeMinute) {
                                    onSettingsChange(
                                        settings.copy(bedtimeHour = h24, bedtimeMinute = minute)
                                    )
                                }
                            }
                        )
                    }
                }
            }

            // 5. Power button & sound behaviour
            item(key = "power_sound") {
                SettingsGroupCard(title = "পাওয়ার বাটন ও শব্দ") {
                    Text(
                        "অ্যালার্ম বাজার সময় পাওয়ার বাটন চাপলে কী হবে",
                        color = colors.secondary,
                        fontSize = 12.5.sp,
                        lineHeight = 18.sp
                    )
                    Spacer(Modifier.height(10.dp))
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        PowerButtonAction.entries.forEach { act ->
                            TonalSelectChip(
                                label = act.labelBn,
                                selected = settings.powerButtonAction == act,
                                onClick = { onSettingsChange(settings.copy(powerButtonAction = act)) }
                            )
                        }
                    }
                    Spacer(Modifier.height(12.dp))
                    HorizontalDivider(color = colors.divider, thickness = 0.5.dp)
                    SettingsSwitchRow(
                        label = "ধীরে ধীরে শব্দ বাড়বে",
                        checked = settings.gradualVolume,
                        onCheckedChange = { onSettingsChange(settings.copy(gradualVolume = it)) }
                    )
                    HorizontalDivider(color = colors.divider, thickness = 0.5.dp)
                    SettingsSwitchRow(
                        label = "স্পর্শে হালকা কম্পন",
                        checked = settings.hapticsEnabled,
                        onCheckedChange = { onSettingsChange(settings.copy(hapticsEnabled = it)) }
                    )
                }
            }
        }
    }
}

@Composable
private fun SettingsGroupCard(title: String, content: @Composable () -> Unit) {
    val colors = LocalAppleColors.current
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .shadow(2.dp, RoundedCornerShape(16.dp), ambientColor = Color.Black.copy(alpha = 0.06f), spotColor = Color.Black.copy(alpha = 0.06f))
            .clip(RoundedCornerShape(16.dp))
            .background(colors.surface)
            .border(0.75.dp, colors.border, RoundedCornerShape(16.dp))
            .padding(16.dp)
    ) {
        Text(title, color = colors.ink, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
        Spacer(Modifier.height(8.dp))
        content()
    }
}

@Composable
private fun SettingsSwitchRow(label: String, checked: Boolean, onCheckedChange: (Boolean) -> Unit) {
    val colors = LocalAppleColors.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(label, color = colors.ink, fontSize = 14.sp, fontWeight = FontWeight.Medium)
        AppleCheckToggle(
            checked = checked,
            onCheckedChange = onCheckedChange,
            contentDescription = label
        )
    }
}

@Composable
private fun TonalSelectChip(label: String, selected: Boolean, onClick: () -> Unit) {
    val colors = LocalAppleColors.current
    Box(
        modifier = Modifier
            .heightIn(min = 44.dp)
            .clip(CircleShape)
            .background(if (selected) colors.ink else colors.chipNeutral)
            .applePressScale(glassBulge = true, onClick = onClick)
            .semantics(mergeDescendants = true) {
                role = Role.RadioButton
                contentDescription = label
                stateDescription = if (selected) "বাছা আছে" else "বাছা নেই"
            }
            .padding(horizontal = 13.dp, vertical = 7.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            style = TextStyle(
                color = if (selected) colors.background else colors.ink,
                fontSize = 12.5.sp,
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                platformStyle = PlatformTextStyle(includeFontPadding = false)
            )
        )
    }
}

@Composable
private fun BreathingAccentDot(color: Color) {
    val inf = androidx.compose.animation.core.rememberInfiniteTransition(label = "breathDot")
    val haloScale by inf.animateFloat(
        initialValue = 1.0f,
        targetValue = 2.1f,
        animationSpec = androidx.compose.animation.core.infiniteRepeatable(
            animation = tween(1400),
            repeatMode = androidx.compose.animation.core.RepeatMode.Restart
        ),
        label = "haloScale"
    )
    val haloAlpha by inf.animateFloat(
        initialValue = 0.45f,
        targetValue = 0.0f,
        animationSpec = androidx.compose.animation.core.infiniteRepeatable(
            animation = tween(1400),
            repeatMode = androidx.compose.animation.core.RepeatMode.Restart
        ),
        label = "haloAlpha"
    )
    Box(modifier = Modifier.size(12.dp), contentAlignment = Alignment.Center) {
        Box(
            modifier = Modifier
                .size(6.dp)
                .graphicsLayer {
                    scaleX = haloScale
                    scaleY = haloScale
                    alpha = haloAlpha
                }
                .clip(CircleShape)
                .background(color)
        )
        Box(
            modifier = Modifier
                .size(6.dp)
                .clip(CircleShape)
                .background(color)
        )
    }
}
