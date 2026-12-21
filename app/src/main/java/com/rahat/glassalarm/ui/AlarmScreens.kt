package com.rahat.glassalarm.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import kotlinx.coroutines.flow.distinctUntilChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.draw.drawBehind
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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.platform.LocalDensity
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
import com.rahat.glassalarm.optics.AppleGlassConfig
import com.rahat.glassalarm.optics.GlassHeaderMetrics
import com.rahat.glassalarm.optics.GlassStylePreset
import com.rahat.glassalarm.optics.LocalAppleColors
import com.rahat.glassalarm.optics.TopBarInsets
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
    onRequestExactPermission: () -> Unit,
    onToggleAlarm: (AlarmItem, Boolean) -> Unit,
    onEditAlarm: (AlarmItem) -> Unit,
    onDeleteAlarm: (AlarmItem) -> Unit,
    onTestRingNow: (AlarmItem) -> Unit,
    onQuickAddPreset: (hour24: Int, minute: Int, label: String) -> Unit
) {
    val colors = LocalAppleColors.current
    val nextEnabled = alarms
        .filter { it.enabled }
        .minByOrNull { AlarmFormatters.nextTriggerMillis(it) }
    val countdownText = nextEnabled?.let { AlarmFormatters.formatTimeUntilBn(AlarmFormatters.nextTriggerMillis(it)) }
        ?: "কোনো অ্যালার্ম চালু নেই"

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
                start = GlassHeaderMetrics.HorizontalMargin,
                end = GlassHeaderMetrics.HorizontalMargin,
                top = topInsets.contentTopPadding,
                bottom = topInsets.bottomNavPadding
            ),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // iOS 26 Large Bold Title + Animated Countdown Subtitle + Summary Chips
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
                        SummaryChip("নোটিফিকেশন: ${AlarmFormatters.formatSnoozeActionLabel(settings.primarySnoozeMinutes)}", highlighted = false)
                    }
                }
            }

            if (!canScheduleExact) {
                item(key = "exact_perm_banner") {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(20.dp))
                            .background(colors.mintSurface)
                            .border(1.dp, colors.borderActive, RoundedCornerShape(20.dp))
                            .applePressScale(onClick = onRequestExactPermission)
                            .padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            "নির্ভুল সময়ে অ্যালার্ম বাজাতে অনুমতি চালু করুন",
                            color = colors.accentTextOnTint,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Medium,
                            modifier = Modifier.weight(1f)
                        )
                        Spacer(Modifier.width(8.dp))
                        Text("অনুমতি দিন", color = colors.accent, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }

            // Alarm Cards with animateItem() placement springs & swipe-to-delete!
            items(alarms, key = { it.id }) { alarm ->
                SwipeableAlarmCard(
                    alarm = alarm,
                    settings = settings,
                    onToggle = { onToggleAlarm(alarm, it) },
                    onClick = { onEditAlarm(alarm) },
                    onDelete = { onDeleteAlarm(alarm) },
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
                            .clip(RoundedCornerShape(22.dp))
                            .background(if (colors.isLight) Color(0xFFF7FAF8) else colors.surface)
                            .border(0.75.dp, colors.border, RoundedCornerShape(22.dp))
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
private fun PresetPill(label: String, onClick: () -> Unit) {
    val colors = LocalAppleColors.current
    val haptics = LocalAppleHaptics.current
    Row(
        modifier = Modifier
            .clip(CircleShape)
            .background(colors.mintSurface)
            .border(0.8.dp, colors.borderActive, CircleShape)
            .applePressScale(glassBulge = true, onClick = {
                haptics.tick()
                onClick()
            })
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
                color = if (highlighted) colors.accentTextOnTint else colors.ink,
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
    onToggle: (Boolean) -> Unit,
    onClick: () -> Unit,
    onDelete: () -> Unit,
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

    val borderColor by animateColorAsState(
        targetValue = if (alarm.enabled) colors.borderActive else colors.border,
        animationSpec = AppleMotion.cardGlow(),
        label = "cardBorder"
    )
    val cardElevation by animateDpAsState(
        targetValue = if (alarm.enabled && colors.isLight) 6.dp else 1.dp,
        animationSpec = AppleMotion.cardGlow(),
        label = "cardElev"
    )
    val timeAlpha by animateFloatAsState(
        targetValue = if (alarm.enabled) 1f else 0.48f,
        animationSpec = AppleMotion.cardGlow(),
        label = "timeAlpha"
    )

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

        // Foreground Alarm Card
        val cardBrush = if (alarm.enabled) {
            Brush.verticalGradient(listOf(colors.cardActiveTop, colors.cardActiveBottom))
        } else {
            Brush.verticalGradient(listOf(colors.surface, colors.surface))
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .graphicsLayer { translationX = offsetX.value }
                .shadow(
                    elevation = cardElevation,
                    shape = RoundedCornerShape(22.dp),
                    ambientColor = if (alarm.enabled) colors.accent.copy(alpha = 0.14f) else Color(0x0E000000),
                    spotColor = Color(0x0A000000)
                )
                .clip(RoundedCornerShape(22.dp))
                .background(cardBrush)
                .drawBehind {
                    if (alarm.enabled && colors.isLight) {
                        drawLine(
                            color = Color.White.copy(alpha = 0.85f),
                            start = Offset(24f, 1f),
                            end = Offset(size.width - 24f, 1f),
                            strokeWidth = 1.dp.toPx()
                        )
                    }
                }
                .border(if (alarm.enabled) 1.dp else 0.75.dp, borderColor, RoundedCornerShape(22.dp))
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
                Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = timeText,
                        style = TextStyle(
                            color = colors.ink.copy(alpha = timeAlpha),
                            fontSize = 46.sp,
                            lineHeight = 50.sp,
                            fontWeight = FontWeight.Light,
                            letterSpacing = (-1.2).sp,
                            fontFeatureSettings = "tnum",
                            platformStyle = PlatformTextStyle(includeFontPadding = false)
                        )
                    )
                    Text(
                        text = period,
                        color = if (alarm.enabled) colors.accentTextOnTint else colors.secondary,
                        fontSize = 17.sp,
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
                        BreathingEmeraldDot(color = colors.accent)
                    }
                    Text(
                        text = alarm.label,
                        color = colors.ink,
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

            Spacer(Modifier.width(10.dp))
            Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(10.dp)) {
                AppleCheckToggle(checked = alarm.enabled, onCheckedChange = onToggle)
                Row(
                    modifier = Modifier
                        .height(30.dp)
                        .clip(CircleShape)
                        .background(if (alarm.enabled) colors.surface else colors.chipNeutral)
                        .border(0.8.dp, if (alarm.enabled) colors.borderActive else colors.border, CircleShape)
                        .applePressScale(glassBulge = true, onClick = {
                            haptics.impactMedium()
                            onTest()
                        })
                        .padding(horizontal = 10.dp),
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
    val haptics = LocalAppleHaptics.current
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
                start = GlassHeaderMetrics.HorizontalMargin,
                end = GlassHeaderMetrics.HorizontalMargin,
                top = topInsets.contentTopPadding,
                bottom = topInsets.bottomNavPadding
            ),
            verticalArrangement = Arrangement.spacedBy(12.dp)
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
            // Hero "বর্তমান অ্যালার্ম টোন" Glass Card with Live Animated Equalizer!
            if (activeTone != null) {
                item(key = "hero_tone") {
                    val accent = Color(activeTone.accentHex)
                    val isHeroPlaying = playingUri == activeTone.uriString
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(26.dp))
                            .background(
                                Brush.linearGradient(
                                    listOf(
                                        accent.copy(alpha = if (colors.isLight) 0.16f else 0.22f),
                                        if (colors.isLight) colors.mintSurface else colors.surface
                                    )
                                )
                            )
                            .border(
                                1.dp,
                                accent.copy(alpha = if (isHeroPlaying) 0.65f else 0.28f),
                                RoundedCornerShape(26.dp)
                            )
                            .applePressScale(glassBulge = true, onClick = {
                                haptics.impactMedium()
                                onSelectAndTogglePlay(activeTone)
                            })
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
                                        .shadow(8.dp, CircleShape, ambientColor = accent.copy(alpha = 0.35f))
                                        .clip(CircleShape)
                                        .background(accent),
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
                                    .background(if (isHeroPlaying) accent else colors.surface)
                                    .border(0.8.dp, if (isHeroPlaying) accent else colors.border, CircleShape)
                                    .padding(horizontal = 14.dp, vertical = 9.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                                    Icon(
                                        if (isHeroPlaying) GlassIcons.Stop else GlassIcons.Play,
                                        contentDescription = null,
                                        tint = if (isHeroPlaying) Color.White else colors.ink,
                                        modifier = Modifier.size(12.dp)
                                    )
                                    Text(
                                        if (isHeroPlaying) "থামান" else "শুনুন",
                                        style = TextStyle(
                                            color = if (isHeroPlaying) Color.White else colors.ink,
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
                                    .background(colors.surface.copy(alpha = 0.72f))
                                    .padding(horizontal = 10.dp, vertical = 4.dp)
                            ) {
                                Text(
                                    activeTone.category.labelBn,
                                    color = colors.ink,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                            Box(
                                modifier = Modifier
                                    .clip(CircleShape)
                                    .background(colors.surface.copy(alpha = 0.72f))
                                    .padding(horizontal = 10.dp, vertical = 4.dp)
                            ) {
                                Text(
                                    if (activeTone.isBuiltIn) "অফলাইন স্টুডিও • ${activeTone.durationLabel}" else activeTone.durationLabel,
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
                            onClick = {
                                haptics.tick()
                                selectedCategory = cat
                            }
                        )
                    }
                }
            }

            // Tone Cards with pastel mood badges & live equalizer wave!
            items(filteredTones, key = { it.uriString.ifBlank { it.title } }) { tone ->
                val isSelected = tone.uriString == selectedUri
                val isPlaying = playingUri == tone.uriString
                val accent = Color(tone.accentHex)
                val badgeBg = Color(tone.badgeBgHex)

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .animateItem(
                            fadeInSpec = tween(200),
                            placementSpec = AppleMotion.cardReorder(),
                            fadeOutSpec = tween(120)
                        )
                        .clip(RoundedCornerShape(22.dp))
                        .background(
                            if (isSelected) accent.copy(alpha = if (colors.isLight) 0.11f else 0.18f)
                            else colors.surface
                        )
                        .border(
                            width = if (isSelected) 1.2.dp else 0.75.dp,
                            color = if (isSelected) accent.copy(alpha = 0.60f) else colors.border,
                            shape = RoundedCornerShape(22.dp)
                        )
                        .applePressScale(glassBulge = true, onClick = {
                            haptics.tick()
                            onSelectAndTogglePlay(tone)
                        })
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
                                .clip(RoundedCornerShape(14.dp))
                                .background(if (isPlaying) accent else badgeBg),
                            contentAlignment = Alignment.Center
                        ) {
                            if (isPlaying) {
                                LiveEqualizerBars(color = Color.White, barCount = 3, heightDp = 16)
                            } else {
                                Icon(
                                    imageVector = if (tone.isBuiltIn) GlassIcons.Bell else GlassIcons.MusicTone,
                                    contentDescription = null,
                                    tint = accent,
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
                                            .background(badgeBg)
                                            .padding(horizontal = 6.dp, vertical = 2.dp)
                                    ) {
                                        Text(
                                            tone.category.labelBn,
                                            color = accent,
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
                            .size(38.dp)
                            .clip(CircleShape)
                            .background(if (isPlaying) accent else if (isSelected) colors.surface else colors.chipNeutral)
                            .border(0.8.dp, if (isSelected) accent.copy(alpha = 0.4f) else colors.border, CircleShape),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = if (isPlaying) GlassIcons.Stop else GlassIcons.Play,
                            contentDescription = if (isPlaying) "থামান" else "বাজান",
                            tint = if (isPlaying) Color.White else if (isSelected) accent else colors.ink,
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
    glassConfig: AppleGlassConfig,
    topInsets: TopBarInsets,
    onScrollCollapsedChange: (Boolean) -> Unit = {},
    onSettingsChange: (AlarmSettings) -> Unit,
    onGlassConfigChange: (AppleGlassConfig) -> Unit
) {
    val colors = LocalAppleColors.current
    val haptics = LocalAppleHaptics.current

    val listState = rememberLazyListState()
    LaunchedEffect(listState) {
        snapshotFlow { listState.firstVisibleItemIndex > 0 || listState.firstVisibleItemScrollOffset > 48 }
            .distinctUntilChanged()
            .collect { onScrollCollapsedChange(it) }
    }

    AppleRubberBandContainer(modifier = Modifier.fillMaxSize().background(colors.settingsBackdrop)) {
        LazyColumn(
            state = listState,
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(
                start = GlassHeaderMetrics.HorizontalMargin,
                end = GlassHeaderMetrics.HorizontalMargin,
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
            // 1. Ring duration
            item(key = "ring_duration") {
                SettingsGroupCard(title = "কত মিনিট ধরে বাজবে") {
                    Text(
                        "অ্যালার্ম বন্ধ না করলে নির্ধারিত সময় পর অটো-স্টপ হয়ে মিসড অ্যালার্ম নোটিফিকেশন দেখাবে।",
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
                                onClick = {
                                    haptics.tick()
                                    onSettingsChange(settings.copy(ringDurationMinutes = dur))
                                }
                            )
                        }
                    }
                }
            }

            // 2. ONLY the single primary notification snooze button (5 min – 2 hours)
            item(key = "primary_snooze") {
                SettingsGroupCard(title = "নোটিফিকেশন স্নুজ বাটন (৫ মি. – ২ ঘণ্টা)") {
                    Text(
                        "এখানে যা সিলেক্ট করবেন, অ্যালার্মের নোটিফিকেশনে শুধু সেই একটি বাটনটাই (${AlarmFormatters.formatSnoozeActionLabel(settings.primarySnoozeMinutes)}) দেখাবে এবং ক্লিক করলেই ঠিক অতক্ষণ পর আবার বাজবে।",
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
                                onClick = {
                                    haptics.tick()
                                    onSettingsChange(settings.copy(primarySnoozeMinutes = min))
                                }
                            )
                        }
                    }
                }
            }

            // 3. Power button & sound behavior
            item(key = "power_sound") {
                SettingsGroupCard(title = "পাওয়ার বাটন ও সাউন্ড আচরণ") {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        PowerButtonAction.entries.forEach { act ->
                            TonalSelectChip(
                                label = act.labelBn,
                                selected = settings.powerButtonAction == act,
                                onClick = {
                                    haptics.tick()
                                    onSettingsChange(settings.copy(powerButtonAction = act))
                                }
                            )
                        }
                    }
                    Spacer(Modifier.height(12.dp))
                    HorizontalDivider(color = colors.divider, thickness = 0.5.dp)
                    SettingsSwitchRow(
                        label = "ধীরে ধীরে ভলিউম বাড়বে",
                        checked = settings.gradualVolume,
                        onCheckedChange = { onSettingsChange(settings.copy(gradualVolume = it)) }
                    )
                    HorizontalDivider(color = colors.divider, thickness = 0.5.dp)
                    SettingsSwitchRow(
                        label = "ট্যাপটিক হ্যাপটিক্স",
                        checked = settings.hapticsEnabled,
                        onCheckedChange = { onSettingsChange(settings.copy(hapticsEnabled = it)) }
                    )
                }
            }

            // 4. Liquid Glass Optics Studio (with custom emerald glass sliders!)
            item(key = "glass_studio") {
                SettingsGroupCard(title = "Liquid Glass অপটিক্স স্টুডিও") {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        GlassStylePreset.entries.forEach { preset ->
                            TonalSelectChip(
                                label = preset.label,
                                selected = glassConfig.style == preset,
                                onClick = {
                                    haptics.tick()
                                    onGlassConfigChange(glassConfig.copy(style = preset))
                                }
                            )
                        }
                    }
                    Spacer(Modifier.height(14.dp))
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("ব্লার রেডিয়াস", color = colors.ink, fontSize = 13.sp, fontWeight = FontWeight.Medium)
                        Text("${AlarmFormatters.toBengaliNumber(glassConfig.blurRadiusDp.toInt())} dp", color = colors.accentTextOnTint, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                    }
                    GlassEmeraldSlider(
                        value = glassConfig.blurRadiusDp,
                        valueRange = 4f..28f,
                        onValueChange = { onGlassConfigChange(glassConfig.copy(blurRadiusDp = it, scrollBlurRadiusDp = it.coerceAtMost(22f))) }
                    )
                    Spacer(Modifier.height(8.dp))
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("লেন্স রিফ্র্যাকশন", color = colors.ink, fontSize = 13.sp, fontWeight = FontWeight.Medium)
                        Text("${AlarmFormatters.toBengaliNumber(glassConfig.refractionPercent.toInt())}%", color = colors.accentTextOnTint, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                    }
                    GlassEmeraldSlider(
                        value = glassConfig.refractionPercent,
                        valueRange = 0f..100f,
                        onValueChange = { onGlassConfigChange(glassConfig.copy(refractionPercent = it)) }
                    )
                    Spacer(Modifier.height(8.dp))
                    HorizontalDivider(color = colors.divider, thickness = 0.5.dp)
                    SettingsSwitchRow(
                        label = "ডার্ক মোড",
                        checked = settings.darkTheme,
                        onCheckedChange = { onSettingsChange(settings.copy(darkTheme = it)) }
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
            .clip(RoundedCornerShape(22.dp))
            .background(colors.surface)
            .border(0.75.dp, colors.border, RoundedCornerShape(22.dp))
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
        AppleCheckToggle(checked = checked, onCheckedChange = onCheckedChange)
    }
}

@Composable
private fun TonalSelectChip(label: String, selected: Boolean, onClick: () -> Unit) {
    val colors = LocalAppleColors.current
    Box(
        modifier = Modifier
            .clip(CircleShape)
            .background(if (selected) colors.mintSurface else colors.chipNeutral)
            .border(
                width = if (selected) 1.dp else 0.75.dp,
                color = if (selected) colors.borderActive else colors.border,
                shape = CircleShape
            )
            .applePressScale(glassBulge = true, onClick = onClick)
            .padding(horizontal = 13.dp, vertical = 7.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            style = TextStyle(
                color = if (selected) colors.accentTextOnTint else colors.ink,
                fontSize = 12.5.sp,
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                platformStyle = PlatformTextStyle(includeFontPadding = false)
            )
        )
    }
}

@Composable
private fun BreathingEmeraldDot(color: Color) {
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
