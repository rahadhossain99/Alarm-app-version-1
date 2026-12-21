package com.rahat.glassalarm.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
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
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.rahat.glassalarm.data.AlarmFormatters
import com.rahat.glassalarm.data.AlarmItem
import com.rahat.glassalarm.data.AlarmSettings
import com.rahat.glassalarm.data.ToneOption
import com.rahat.glassalarm.motion.AppleMotion
import com.rahat.glassalarm.motion.AppleRubberBandContainer
import com.rahat.glassalarm.motion.LocalAppleHaptics
import com.rahat.glassalarm.motion.applePressScale
import com.rahat.glassalarm.optics.LocalAppleColors
import com.rahat.glassalarm.optics.TopBarInsets
import kotlinx.coroutines.delay

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AlarmsListTab(
    alarms: List<AlarmItem>,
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
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            // Large title + animated countdown subtitle
            item(key = "countdown_header") {
                Column(modifier = Modifier.fillMaxWidth().padding(bottom = 4.dp)) {
                    Text(
                        text = "অ্যালার্ম",
                        style = TextStyle(
                            color = colors.ink,
                            fontSize = 34.sp,
                            lineHeight = 46.sp,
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
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            style = TextStyle(
                                color = colors.secondary,
                                fontSize = 15.sp,
                                lineHeight = 22.sp,
                                fontWeight = FontWeight.Medium,
                                platformStyle = PlatformTextStyle(includeFontPadding = false)
                            )
                        )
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
                            .border(0.5.dp, colors.borderActive, RoundedCornerShape(16.dp))
                            .padding(horizontal = 16.dp, vertical = 8.dp)
                    ) {
                        Text(
                            "অ্যালার্ম ঠিকমতো বাজাতে কয়েকটি অনুমতি দরকার",
                            color = colors.accentTextOnTint,
                            fontSize = 14.sp,
                            lineHeight = 20.sp,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.padding(top = 8.dp, bottom = 4.dp)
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
                        verticalArrangement = Arrangement.spacedBy(8.dp)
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
                            lineHeight = 23.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            "প্রথম অ্যালার্মটি যোগ করুন — সকালে ঠিক সময়ে উঠতে সাহায্য করবে।",
                            color = colors.secondary,
                            fontSize = 14.sp,
                            lineHeight = 20.sp,
                            modifier = Modifier.padding(horizontal = 24.dp)
                        )
                        Box(
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .clip(CircleShape)
                                .background(colors.accent)
                                .applePressScale(onClick = onAddAlarm)
                                .semantics(mergeDescendants = true) {
                                    role = Role.Button
                                    contentDescription = "অ্যালার্ম যোগ করুন"
                                }
                                .padding(horizontal = 20.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(GlassIcons.Plus, contentDescription = null, tint = colors.onAccent, modifier = Modifier.size(16.dp))
                                Text("অ্যালার্ম যোগ করুন", color = colors.onAccent, fontSize = 15.sp, lineHeight = 20.sp, fontWeight = FontWeight.SemiBold)
                            }
                        }
                    }
                }
            }

            // Alarm cards: tap to edit, long-press for edit/delete. No swipe,
            // so vertical/diagonal scrolling can never reveal a delete action.
            items(alarms, key = { it.id }) { alarm ->
                AlarmCard(
                    alarm = alarm,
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
                            .clip(RoundedCornerShape(16.dp))
                            .background(colors.surface)
                            .border(0.5.dp, colors.border, RoundedCornerShape(16.dp))
                            .padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Text(
                            "দ্রুত অ্যালার্ম যোগ করুন",
                            color = colors.ink,
                            fontSize = 15.sp,
                            lineHeight = 21.sp,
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
                            "টিপস: কার্ড চেপে ধরে রাখলে সম্পাদনা ও মোছার অপশন আসবে।",
                            color = colors.secondary,
                            fontSize = 13.sp,
                            lineHeight = 18.sp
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
            fontSize = 13.sp,
            lineHeight = 18.sp,
            modifier = Modifier.weight(1f)
        )
        Spacer(Modifier.width(8.dp))
        Box(
            modifier = Modifier
                .heightIn(min = 44.dp)
                .clip(CircleShape)
                .background(colors.surface)
                .applePressScale(onClick = onClick)
                .semantics(mergeDescendants = true) {
                    role = Role.Button
                    contentDescription = buttonLabel
                }
                .padding(horizontal = 16.dp),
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
            .applePressScale(onClick = onClick)
            .semantics(mergeDescendants = true) {
                role = Role.Button
                contentDescription = label
            }
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Icon(GlassIcons.Plus, contentDescription = null, tint = colors.accentTextOnTint, modifier = Modifier.size(14.dp))
        Text(
            text = label,
            style = TextStyle(
                color = colors.accentTextOnTint,
                fontSize = 13.sp,
                lineHeight = 18.sp,
                fontWeight = FontWeight.Medium,
                platformStyle = PlatformTextStyle(includeFontPadding = false)
            )
        )
    }
}

/**
 * One alarm row in the grouped list.
 *
 * Delete is deliberately NOT a swipe: a horizontal drag recognizer on every
 * card competes with the vertical list scroll, so a light or diagonal touch
 * while scrolling used to reveal the trash button. Instead, tap edits and a
 * long-press reveals an inline সম্পাদনা / মুছুন action row inside the card
 * (the edit sheet also has delete). Scrolling therefore never shows delete,
 * and the existing onDelete + undo flow in the caller is unchanged.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun AlarmCard(
    alarm: AlarmItem,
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
    var showActions by remember(alarm.id) { mutableStateOf(false) }
    val interactionSource = remember { MutableInteractionSource() }

    val (timeText, period) = AlarmFormatters.formatTime12h(alarm.hour24, alarm.minute)
    val skipActive = isSkipActive(alarm, nowMillis)
    val cardShape = RoundedCornerShape(16.dp)

    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(cardShape)
            // Calm grouped surface; skip-next state gets a quiet orange tint.
            .background(if (skipActive) colors.mintSurface else colors.surface)
            .border(0.5.dp, if (skipActive) colors.borderActive else colors.border, cardShape)
            .combinedClickable(
                interactionSource = interactionSource,
                indication = null,
                onClickLabel = "অ্যালার্ম সম্পাদনা করুন",
                onLongClickLabel = "সম্পাদনা ও মোছার অপশন দেখান",
                onLongClick = {
                    haptics.impactMedium()
                    showActions = true
                },
                onClick = {
                    if (showActions) showActions = false else onClick()
                }
            )
            .applePressScale(pressedScale = 0.985f, interactionSource = interactionSource)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Column(
                    modifier = Modifier.semantics(mergeDescendants = true) {
                        contentDescription = buildString {
                            append(alarm.label)
                            append(", ")
                            append(formatBengaliClockBn(alarm.hour24, alarm.minute))
                            append(", ")
                            append(AlarmFormatters.formatRepeatDaysBn(alarm.repeatDays))
                            append(if (alarm.enabled) ", চালু আছে" else ", বন্ধ আছে")
                            if (skipActive) append(", পরেরবার বাদ যাবে")
                        }
                    }
                ) {
                    // Time + AM/PM as ONE single-line text: the period is a
                    // smaller span of the same string, softWrap is off, and
                    // the trailing toggle column below has a fixed width, so
                    // AM/PM can never wrap under the time at large font sizes.
                    Text(
                        text = buildAnnotatedString {
                            append(timeText)
                            append("  ")
                            withStyle(
                                SpanStyle(
                                    color = colors.secondary,
                                    fontSize = 15.sp,
                                    fontWeight = FontWeight.Medium,
                                    letterSpacing = 0.sp
                                )
                            ) { append(period) }
                        },
                        style = TextStyle(
                            color = if (alarm.enabled) colors.ink else colors.secondary,
                            fontSize = 40.sp,
                            lineHeight = 52.sp,
                            fontWeight = FontWeight.Light,
                            letterSpacing = (-0.8).sp,
                            fontFeatureSettings = "tnum",
                            platformStyle = PlatformTextStyle(includeFontPadding = false)
                        ),
                        maxLines = 1,
                        softWrap = false,
                        overflow = TextOverflow.Clip
                    )
                    Spacer(Modifier.height(4.dp))
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        if (alarm.enabled) {
                            Box(
                                modifier = Modifier
                                    .size(6.dp)
                                    .clip(CircleShape)
                                    .background(colors.accent)
                            )
                        }
                        Text(
                            text = alarm.label,
                            color = if (alarm.enabled) colors.ink else colors.secondary,
                            fontSize = 15.sp,
                            lineHeight = 21.sp,
                            fontWeight = FontWeight.Medium,
                            maxLines = 1,
                            softWrap = false,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                    }
                    Spacer(Modifier.height(4.dp))
                    Box(
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(if (alarm.enabled) colors.mintSurface else colors.chipNeutral)
                            .padding(horizontal = 8.dp, vertical = 4.dp)
                    ) {
                        Text(
                            text = AlarmFormatters.formatRepeatDaysBn(alarm.repeatDays),
                            style = TextStyle(
                                color = if (alarm.enabled) colors.accentTextOnTint else colors.secondary,
                                fontSize = 12.sp,
                                lineHeight = 16.sp,
                                fontWeight = FontWeight.SemiBold,
                                platformStyle = PlatformTextStyle(includeFontPadding = false)
                            ),
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                }

                // Skip-next-occurrence state / action for repeating alarms.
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
                                    .background(colors.surface)
                                    .padding(horizontal = 8.dp, vertical = 4.dp)
                            ) {
                                Text(
                                    text = "পরেরবার বাদ যাবে",
                                    style = TextStyle(
                                        color = colors.accentTextOnTint,
                                        fontSize = 12.sp,
                                        lineHeight = 16.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        platformStyle = PlatformTextStyle(includeFontPadding = false)
                                    ),
                                    maxLines = 1,
                                    softWrap = false
                                )
                            }
                            Box(
                                modifier = Modifier
                                    .heightIn(min = 44.dp)
                                    .clip(CircleShape)
                                    .applePressScale(onClick = onUndoSkip)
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
                                    lineHeight = 17.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    softWrap = false
                                )
                            }
                        }
                    } else {
                        Box(
                            modifier = Modifier
                                .heightIn(min = 44.dp)
                                .clip(CircleShape)
                                .applePressScale(onClick = onSkipNext)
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
                                lineHeight = 17.sp,
                                fontWeight = FontWeight.Medium,
                                maxLines = 1,
                                softWrap = false
                            )
                        }
                    }
                }
            }

            Spacer(Modifier.width(12.dp))
            // Fixed-width trailing column: toggle + test always reserve the
            // same space, so the time text width is predictable.
            Column(
                modifier = Modifier.width(64.dp),
                horizontalAlignment = Alignment.End,
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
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
                        .applePressScale(onClick = {
                            haptics.impactMedium()
                            onTest()
                        })
                        .semantics(mergeDescendants = true) {
                            role = Role.Button
                            contentDescription = "টেস্ট অ্যালার্ম বাজান, ${alarm.label}"
                        }
                        .padding(horizontal = 12.dp, vertical = 8.dp),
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
                            fontSize = 12.sp,
                            lineHeight = 16.sp,
                            fontWeight = FontWeight.SemiBold,
                            platformStyle = PlatformTextStyle(includeFontPadding = false)
                        ),
                        maxLines = 1,
                        softWrap = false
                    )
                }
            }
        }

        // Long-press actions, inside the card behind a hairline separator.
        if (showActions) {
            HorizontalDivider(
                color = colors.divider,
                thickness = 0.5.dp,
                modifier = Modifier.padding(start = 16.dp)
            )
            Row(
                modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 52.dp)
                        .applePressScale(pressedScale = 0.98f, onClick = {
                            showActions = false
                            onClick()
                        })
                        .semantics(mergeDescendants = true) {
                            role = Role.Button
                            contentDescription = "সম্পাদনা করুন, ${alarm.label}"
                        },
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        "সম্পাদনা",
                        color = colors.ink,
                        fontSize = 15.sp,
                        lineHeight = 21.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        softWrap = false
                    )
                }
                Box(
                    modifier = Modifier
                        .width(0.5.dp)
                        .height(28.dp)
                        .background(colors.divider)
                )
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 52.dp)
                        .applePressScale(pressedScale = 0.98f, onClick = {
                            showActions = false
                            haptics.impactMedium()
                            onDelete()
                        })
                        .semantics(mergeDescendants = true) {
                            role = Role.Button
                            contentDescription = "মুছুন, ${alarm.label}"
                        },
                    contentAlignment = Alignment.Center
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            GlassIcons.Trash,
                            contentDescription = null,
                            tint = colors.danger,
                            modifier = Modifier.size(17.dp)
                        )
                        Text(
                            "মুছুন",
                            color = colors.danger,
                            fontSize = 15.sp,
                            lineHeight = 21.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            softWrap = false
                        )
                    }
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
    // Category pills come from the catalog itself (ALL first, then every
    // category that actually has tones, in enum order) — adding tones or a
    // category to the catalog needs no UI change here.
    val availableCategories = remember(tones) {
        val present = tones.mapTo(HashSet()) { it.category }
        com.rahat.glassalarm.engine.ToneCategory.entries.filter {
            it == com.rahat.glassalarm.engine.ToneCategory.ALL || it in present
        }
    }
    val effectiveCategory =
        if (selectedCategory in availableCategories) selectedCategory
        else com.rahat.glassalarm.engine.ToneCategory.ALL
    val filteredTones = remember(tones, effectiveCategory) {
        if (effectiveCategory == com.rahat.glassalarm.engine.ToneCategory.ALL) tones
        else tones.filter { it.category == effectiveCategory }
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
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            item(key = "sounds_large_title") {
                Text(
                    text = "সাউন্ড",
                    style = TextStyle(
                        color = colors.ink,
                        fontSize = 34.sp,
                        lineHeight = 46.sp,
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
                            .clip(RoundedCornerShape(16.dp))
                            .background(colors.surface)
                            .border(0.5.dp, colors.border, RoundedCornerShape(16.dp))
                            .applePressScale(onClick = {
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
                            .padding(16.dp)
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
                                        LiveEqualizerBars(color = colors.onAccent, barCount = 4, heightDp = 20)
                                    } else {
                                        Icon(GlassIcons.MusicTone, contentDescription = null, tint = colors.onAccent, modifier = Modifier.size(24.dp))
                                    }
                                }
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        "বর্তমান অ্যালার্ম টোন",
                                        color = colors.secondary,
                                        fontSize = 12.sp,
                                        lineHeight = 16.sp,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                    Spacer(Modifier.height(4.dp))
                                    Text(
                                        activeTone.title,
                                        color = colors.ink,
                                        fontSize = 17.sp,
                                        lineHeight = 23.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 1,
                                        softWrap = false,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        activeTone.subtitle,
                                        color = colors.secondary,
                                        fontSize = 13.sp,
                                        lineHeight = 18.sp,
                                        maxLines = 1,
                                        softWrap = false,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                            Spacer(Modifier.width(8.dp))
                            Box(
                                modifier = Modifier
                                    .clip(CircleShape)
                                    .background(if (isHeroPlaying) colors.accent else colors.mintSurface)
                                    .padding(horizontal = 12.dp, vertical = 8.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Icon(
                                        if (isHeroPlaying) GlassIcons.Stop else GlassIcons.Play,
                                        contentDescription = null,
                                        tint = if (isHeroPlaying) colors.onAccent else colors.accentTextOnTint,
                                        modifier = Modifier.size(12.dp)
                                    )
                                    Text(
                                        if (isHeroPlaying) "থামান" else "শুনুন",
                                        style = TextStyle(
                                            color = if (isHeroPlaying) colors.onAccent else colors.accentTextOnTint,
                                            fontSize = 13.sp,
                                            lineHeight = 18.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            platformStyle = PlatformTextStyle(includeFontPadding = false)
                                        )
                                    )
                                }
                            }
                        }
                        Spacer(Modifier.height(8.dp))
                        Text(
                            "${activeTone.category.labelBn} • ${activeTone.durationLabel}",
                            color = colors.secondary,
                            fontSize = 13.sp,
                            lineHeight = 18.sp,
                            maxLines = 1,
                            softWrap = false,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }

            // Smooth Category Filter Pills
            item(key = "tone_categories") {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.padding(top = 4.dp, bottom = 4.dp)
                ) {
                    availableCategories.forEach { cat ->
                        TonalSelectChip(
                            label = cat.labelBn,
                            selected = effectiveCategory == cat,
                            onClick = { selectedCategory = cat }
                        )
                    }
                }
            }

            // Tone rows: neutral surface; selected = orange check, playing = orange play button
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
                        .clip(RoundedCornerShape(16.dp))
                        .background(colors.surface)
                        .border(0.5.dp, colors.border, RoundedCornerShape(16.dp))
                        .applePressScale(onClick = {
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
                        .padding(horizontal = 16.dp, vertical = 12.dp),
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
                                .clip(RoundedCornerShape(12.dp))
                                .background(if (isPlaying) colors.accent else colors.chipNeutral),
                            contentAlignment = Alignment.Center
                        ) {
                            if (isPlaying) {
                                LiveEqualizerBars(color = colors.onAccent, barCount = 3, heightDp = 16)
                            } else {
                                Icon(
                                    imageVector = if (tone.isBuiltIn) GlassIcons.Bell else GlassIcons.MusicTone,
                                    contentDescription = null,
                                    tint = colors.secondary,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                tone.title,
                                color = colors.ink,
                                fontSize = 17.sp,
                                lineHeight = 23.sp,
                                fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium,
                                maxLines = 1,
                                softWrap = false,
                                overflow = TextOverflow.Ellipsis
                            )
                            Spacer(Modifier.height(4.dp))
                            Text(
                                "${tone.subtitle} • ${tone.durationLabel}",
                                color = colors.secondary,
                                fontSize = 13.sp,
                                lineHeight = 18.sp,
                                maxLines = 1,
                                softWrap = false,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                    if (isSelected) {
                        Spacer(Modifier.width(8.dp))
                        Icon(
                            GlassIcons.Check,
                            contentDescription = null,
                            tint = colors.accent,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                    Spacer(Modifier.width(8.dp))
                    Box(
                        modifier = Modifier
                            .size(44.dp)
                            .clip(CircleShape)
                            .background(if (isPlaying) colors.accent else colors.chipNeutral),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = if (isPlaying) GlassIcons.Stop else GlassIcons.Play,
                            contentDescription = null,
                            tint = if (isPlaying) colors.onAccent else colors.ink,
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

/**
 * Apple-style inset grouped settings: small secondary section headers above
 * one continuous surface per section, ~52dp rows, hairline separators inset
 * to the label. Deliberately minimal (v2.5.1): appearance, bedtime reminder
 * and an about row only. Snooze interval/count, gradual volume, vibration,
 * power-button action, haptics and ring duration are fixed default
 * behaviour now, so they have no settings rows; their [AlarmSettings]
 * fields are left untouched for the engine's defaults.
 */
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
            verticalArrangement = Arrangement.spacedBy(24.dp)
        ) {
            item(key = "settings_large_title") {
                Text(
                    text = "সেটিংস",
                    style = TextStyle(
                        color = colors.ink,
                        fontSize = 34.sp,
                        lineHeight = 46.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = (-0.6).sp,
                        platformStyle = PlatformTextStyle(includeFontPadding = false)
                    ),
                    maxLines = 1,
                    softWrap = false
                )
            }

            // Appearance: system / light / dark
            item(key = "appearance") {
                SettingsGroupCard(title = "চেহারা") {
                    SettingsOptionRow(
                        label = "সিস্টেম",
                        selected = settings.appearanceMode == "SYSTEM",
                        indented = false,
                        onClick = { onSettingsChange(settings.copy(appearanceMode = "SYSTEM", darkTheme = false)) }
                    )
                    SettingsSeparator()
                    SettingsOptionRow(
                        label = "হালকা",
                        selected = settings.appearanceMode == "LIGHT",
                        indented = false,
                        onClick = { onSettingsChange(settings.copy(appearanceMode = "LIGHT", darkTheme = false)) }
                    )
                    SettingsSeparator()
                    SettingsOptionRow(
                        label = "গাঢ়",
                        selected = settings.appearanceMode == "DARK",
                        indented = false,
                        onClick = { onSettingsChange(settings.copy(appearanceMode = "DARK", darkTheme = true)) }
                    )
                }
            }

            // Bedtime reminder
            item(key = "bedtime_reminder") {
                SettingsGroupCard(title = "ঘুম") {
                    SettingsSwitchRow(
                        label = "ঘুমানোর কথা মনে করিয়ে দিন",
                        checked = settings.bedtimeReminderEnabled,
                        onCheckedChange = { onSettingsChange(settings.copy(bedtimeReminderEnabled = it)) }
                    )
                    if (settings.bedtimeReminderEnabled) {
                        SettingsSeparator()
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 52.dp)
                                .padding(horizontal = 16.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                "সময়",
                                color = colors.ink,
                                fontSize = 17.sp,
                                lineHeight = 23.sp,
                                maxLines = 1,
                                softWrap = false
                            )
                            Text(
                                formatBengaliClockBn(settings.bedtimeHour, settings.bedtimeMinute),
                                color = colors.secondary,
                                fontSize = 17.sp,
                                lineHeight = 23.sp,
                                maxLines = 1,
                                softWrap = false
                            )
                        }
                        Box(modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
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
            }

            // About / version
            item(key = "about") {
                SettingsGroupCard(title = "সম্পর্কে") {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 52.dp)
                            .semantics(mergeDescendants = true) {
                                contentDescription = "GlassAlarm, সংস্করণ 2.5.1"
                            }
                            .padding(horizontal = 16.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            "GlassAlarm",
                            color = colors.ink,
                            fontSize = 17.sp,
                            lineHeight = 23.sp,
                            maxLines = 1,
                            softWrap = false,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        Spacer(Modifier.width(12.dp))
                        Text(
                            "2.5.1",
                            color = colors.secondary,
                            fontSize = 17.sp,
                            lineHeight = 23.sp,
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SettingsGroupCard(title: String, content: @Composable () -> Unit) {
    val colors = LocalAppleColors.current
    Column(modifier = Modifier.fillMaxWidth()) {
        Text(
            text = title,
            color = colors.secondary,
            fontSize = 13.sp,
            lineHeight = 18.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            softWrap = false,
            modifier = Modifier.padding(start = 4.dp, bottom = 8.dp)
        )
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(16.dp))
                .background(colors.surface)
                .border(0.5.dp, colors.border, RoundedCornerShape(16.dp))
        ) {
            content()
        }
    }
}

@Composable
private fun SettingsSeparator(indented: Boolean = false) {
    val colors = LocalAppleColors.current
    HorizontalDivider(
        color = colors.divider,
        thickness = 0.5.dp,
        modifier = Modifier.padding(start = if (indented) 32.dp else 16.dp)
    )
}

@Composable
private fun SettingsSwitchRow(label: String, checked: Boolean, onCheckedChange: (Boolean) -> Unit) {
    val colors = LocalAppleColors.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 52.dp)
            .padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            label,
            color = colors.ink,
            fontSize = 17.sp,
            lineHeight = 23.sp,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f)
        )
        Spacer(Modifier.width(12.dp))
        AppleCheckToggle(
            checked = checked,
            onCheckedChange = onCheckedChange,
            contentDescription = label
        )
    }
}

@Composable
private fun SettingsOptionRow(
    label: String,
    selected: Boolean,
    indented: Boolean = true,
    onClick: () -> Unit
) {
    val colors = LocalAppleColors.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 52.dp)
            .applePressScale(pressedScale = 0.99f, onClick = onClick)
            .semantics(mergeDescendants = true) {
                role = Role.RadioButton
                contentDescription = label
                stateDescription = if (selected) "বাছা আছে" else "বাছা নেই"
            }
            .padding(start = if (indented) 32.dp else 16.dp, end = 16.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            label,
            color = colors.ink,
            fontSize = 17.sp,
            lineHeight = 23.sp,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f)
        )
        if (selected) {
            Spacer(Modifier.width(12.dp))
            Icon(
                GlassIcons.Check,
                contentDescription = null,
                tint = colors.accent,
                modifier = Modifier.size(18.dp)
            )
        }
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
            .applePressScale(onClick = onClick)
            .semantics(mergeDescendants = true) {
                role = Role.RadioButton
                contentDescription = label
                stateDescription = if (selected) "বাছা আছে" else "বাছা নেই"
            }
            .padding(horizontal = 12.dp, vertical = 8.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            style = TextStyle(
                color = if (selected) colors.background else colors.ink,
                fontSize = 13.sp,
                lineHeight = 18.sp,
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                platformStyle = PlatformTextStyle(includeFontPadding = false)
            ),
            maxLines = 1,
            softWrap = false
        )
    }
}
