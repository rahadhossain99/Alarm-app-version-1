package com.rahat.glassalarm

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color as AndroidColor
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.animation.animateColorAsState
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import kotlinx.coroutines.delay
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.core.view.WindowCompat
import com.rahat.glassalarm.data.AlarmFormatters
import com.rahat.glassalarm.data.AlarmItem
import com.rahat.glassalarm.data.AlarmStore
import com.rahat.glassalarm.data.AlarmTab
import com.rahat.glassalarm.engine.AlarmReceiver
import com.rahat.glassalarm.engine.AlarmScheduler
import com.rahat.glassalarm.engine.TonePreviewPlayer
import com.rahat.glassalarm.motion.AppleMotion
import com.rahat.glassalarm.motion.LocalAppleHaptics
import com.rahat.glassalarm.motion.applePressScale
import com.rahat.glassalarm.motion.rememberAppleHaptics
import com.rahat.glassalarm.optics.AppleGlassConfig
import com.rahat.glassalarm.optics.BottomFadeBlur
import com.rahat.glassalarm.optics.GlassAlarmTheme
import com.rahat.glassalarm.optics.GlassHeaderMetrics
import com.rahat.glassalarm.optics.LocalAppleColors
import com.rahat.glassalarm.optics.TopFadeBlur
import com.rahat.glassalarm.optics.appleLiquidGlass
import com.rahat.glassalarm.optics.recordBackdrop
import com.rahat.glassalarm.optics.rememberGlassTopBarInsets
import com.rahat.glassalarm.optics.rememberLayerBackdropState
import com.rahat.glassalarm.ui.AddEditAlarmSheet
import com.rahat.glassalarm.ui.AlarmsListTab
import com.rahat.glassalarm.ui.FloatingGlassBottomBar
import com.rahat.glassalarm.ui.GlassIcons
import com.rahat.glassalarm.ui.SettingsTab
import com.rahat.glassalarm.ui.SoundsTab
import java.util.Calendar

class MainActivity : ComponentActivity() {

    private val notifPermLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { }

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.light(AndroidColor.TRANSPARENT, AndroidColor.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.light(AndroidColor.TRANSPARENT, AndroidColor.TRANSPARENT)
        )
        super.onCreate(savedInstanceState)

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = ContextCompat.checkSelfPermission(
                this, Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted) notifPermLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }

        setContent {
            val context = LocalContext.current
            var settings by remember { mutableStateOf(AlarmStore.loadSettings(context)) }
            var glassConfig by remember { mutableStateOf(AppleGlassConfig()) }
            val alarms = remember {
                mutableStateListOf<AlarmItem>().apply { addAll(AlarmStore.loadAlarms(context)) }
            }
            val tones = remember { TonePreviewPlayer.loadAllTones(context) }
            val uiScope = rememberCoroutineScope()
            var feedbackMessage by remember { mutableStateOf<String?>(null) }
            var canScheduleExact by remember { mutableStateOf(AlarmScheduler.canScheduleExact(context)) }
            val lifecycleOwner = LocalLifecycleOwner.current
            DisposableEffect(lifecycleOwner) {
                val observer = LifecycleEventObserver { _, event ->
                    if (event == Lifecycle.Event.ON_RESUME) {
                        canScheduleExact = AlarmScheduler.canScheduleExact(context)
                    }
                }
                lifecycleOwner.lifecycle.addObserver(observer)
                onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
            }
            LaunchedEffect(feedbackMessage) {
                if (feedbackMessage != null) {
                    delay(2200L)
                    feedbackMessage = null
                }
            }
            var playingUri by remember { mutableStateOf<String?>(null) }
            var selectedTab by remember { mutableStateOf(AlarmTab.ALARMS) }
            var showEditor by remember { mutableStateOf(false) }
            var editingAlarm by remember { mutableStateOf<AlarmItem?>(null) }
            var headerCollapsed by remember { mutableStateOf(false) }
            LaunchedEffect(selectedTab) { headerCollapsed = false }

            // Dynamically sync status & navigation bar icon polarity with in-app darkTheme!
            DisposableEffect(settings.darkTheme) {
                val style = if (settings.darkTheme) {
                    SystemBarStyle.dark(AndroidColor.TRANSPARENT)
                } else {
                    SystemBarStyle.light(AndroidColor.TRANSPARENT, AndroidColor.TRANSPARENT)
                }
                enableEdgeToEdge(statusBarStyle = style, navigationBarStyle = style)
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    window.isNavigationBarContrastEnforced = false
                }
                WindowCompat.getInsetsController(window, window.decorView).apply {
                    isAppearanceLightStatusBars = !settings.darkTheme
                    isAppearanceLightNavigationBars = !settings.darkTheme
                }
                onDispose {}
            }

            DisposableEffect(Unit) {
                onDispose { TonePreviewPlayer.stop() }
            }

            GlassAlarmTheme(darkTheme = settings.darkTheme, glassConfig = glassConfig) {
                val colors = LocalAppleColors.current
                val haptics = rememberAppleHaptics(enabled = settings.hapticsEnabled)
                val backdrop = rememberLayerBackdropState()
                val topInsets = rememberGlassTopBarInsets()
                val currentSurface by animateColorAsState(
                    targetValue = if (selectedTab == AlarmTab.SETTINGS) colors.settingsBackdrop else colors.background,
                    animationSpec = AppleMotion.cardGlow(),
                    label = "surfaceColor"
                )

                val pageScale by animateFloatAsState(
                    targetValue = if (showEditor) 0.935f else 1f,
                    animationSpec = AppleMotion.tabSlide(),
                    label = "pageSheetScale"
                )
                val pageCorner by animateDpAsState(
                    targetValue = if (showEditor) 26.dp else 0.dp,
                    animationSpec = AppleMotion.tabSlide(),
                    label = "pageSheetCorner"
                )
                val pageScrimAlpha by animateFloatAsState(
                    targetValue = if (showEditor) 0.24f else 0f,
                    animationSpec = tween(220),
                    label = "pageSheetScrim"
                )

                CompositionLocalProvider(LocalAppleHaptics provides haptics) {
                    Box(modifier = Modifier.fillMaxSize().background(Color.Black)) {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .graphicsLayer {
                                    scaleX = pageScale
                                    scaleY = pageScale
                                    translationY = if (showEditor) 10.dp.toPx() else 0f
                                }
                                .clip(RoundedCornerShape(pageCorner))
                                .background(currentSurface)
                        ) {
                        // Recorded Content Layer with Directional Spring Tab Transitions!
                        Box(modifier = Modifier.fillMaxSize().recordBackdrop(backdrop)) {
                            AnimatedContent(
                                targetState = selectedTab,
                                transitionSpec = {
                                    val dir = if (targetState.ordinal > initialState.ordinal) 1 else -1
                                    val enter = slideInHorizontally(
                                        animationSpec = AppleMotion.tabSlide(),
                                        initialOffsetX = { w -> (w * 0.28f * dir).toInt() }
                                    ) + fadeIn(tween(180)) + scaleIn(
                                        initialScale = 0.96f,
                                        animationSpec = AppleMotion.tabFadeScale()
                                    )
                                    val exit = slideOutHorizontally(
                                        animationSpec = AppleMotion.tabSlide(),
                                        targetOffsetX = { w -> (-w * 0.18f * dir).toInt() }
                                    ) + fadeOut(tween(110)) + scaleOut(
                                        targetScale = 0.98f,
                                        animationSpec = AppleMotion.tabFadeScale()
                                    )
                                    (enter togetherWith exit).using(SizeTransform(clip = false))
                                },
                                label = "tab_transition"
                            ) { tab ->
                                when (tab) {
                                    AlarmTab.ALARMS -> AlarmsListTab(
                                        alarms = alarms,
                                        settings = settings,
                                        topInsets = topInsets,
                                        onScrollCollapsedChange = { headerCollapsed = it },
                                        canScheduleExact = canScheduleExact,
                                        onRequestExactPermission = {
                                            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                                                runCatching {
                                                    startActivity(
                                                        Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM).apply {
                                                            data = Uri.parse("package:$packageName")
                                                        }
                                                    )
                                                }
                                            }
                                        },
                                        onToggleAlarm = { item, enabled ->
                                            val idx = alarms.indexOfFirst { it.id == item.id }
                                            if (idx >= 0) {
                                                val updated = item.copy(enabled = enabled)
                                                alarms[idx] = updated
                                                AlarmStore.saveAlarms(context, alarms)
                                                if (enabled) AlarmScheduler.scheduleAlarm(context, updated)
                                                else AlarmScheduler.cancelAlarm(context, updated.id)
                                            }
                                        },
                                        onEditAlarm = { item ->
                                            editingAlarm = item
                                            showEditor = true
                                        },
                                        onDeleteAlarm = { target ->
                                            AlarmScheduler.cancelAlarm(context, target.id)
                                            alarms.removeAll { it.id == target.id }
                                            AlarmStore.saveAlarms(context, alarms)
                                        },
                                        onTestRingNow = { item ->
                                            val (t, p) = AlarmFormatters.formatTime12h(item.hour24, item.minute)
                                            val snooze = item.customSnoozeMinutes ?: settings.primarySnoozeMinutes
                                            val dur = item.customRingDurationMinutes ?: settings.ringDurationMinutes
                                            feedbackMessage = "টেস্ট অ্যালার্ম চালু হচ্ছে: ${item.label}"
                                            sendBroadcast(
                                                Intent(context, AlarmReceiver::class.java).apply {
                                                    action = AlarmScheduler.ACTION_TRIGGER_ALARM
                                                    putExtra(AlarmScheduler.EXTRA_ALARM_ID, item.id)
                                                    putExtra(AlarmScheduler.EXTRA_ALARM_LABEL, item.label)
                                                    putExtra(AlarmScheduler.EXTRA_ALARM_TIME, "$t $p")
                                                    putExtra(AlarmScheduler.EXTRA_SNOOZE_MINUTES, snooze)
                                                    putExtra(AlarmScheduler.EXTRA_RING_DURATION, dur)
                                                    putExtra(AlarmScheduler.EXTRA_VIBRATE, item.vibrate)
                                                }
                                            )
                                        },
                                        onQuickAddPreset = { h24, m, label ->
                                            val newId = (alarms.maxOfOrNull { it.id } ?: 100) + 1
                                            val created = AlarmItem(
                                                id = newId,
                                                hour24 = h24,
                                                minute = m,
                                                label = label,
                                                enabled = true,
                                                repeatDays = setOf(
                                                    Calendar.SATURDAY, Calendar.SUNDAY, Calendar.MONDAY,
                                                    Calendar.TUESDAY, Calendar.WEDNESDAY, Calendar.THURSDAY, Calendar.FRIDAY
                                                )
                                            )
                                            alarms.add(0, created)
                                            AlarmStore.saveAlarms(context, alarms)
                                            AlarmScheduler.scheduleAlarm(context, created)
                                        }
                                    )

                                    AlarmTab.SOUNDS -> SoundsTab(
                                        tones = tones,
                                        selectedUri = settings.selectedRingtoneUri,
                                        playingUri = playingUri,
                                        topInsets = topInsets,
                                        onScrollCollapsedChange = { headerCollapsed = it },
                                        onSelectAndTogglePlay = { tone ->
                                            val newSettings = settings.copy(
                                                selectedRingtoneUri = tone.uriString,
                                                selectedRingtoneTitle = tone.title
                                            )
                                            settings = newSettings
                                            AlarmStore.saveSettings(context, newSettings)
                                            if (playingUri == tone.uriString) {
                                                TonePreviewPlayer.stop()
                                                playingUri = null
                                            } else {
                                                playingUri = tone.uriString
                                                TonePreviewPlayer.playPreview(context, tone.uriString, uiScope) { playingUri = null }
                                            }
                                        }
                                    )

                                    AlarmTab.SETTINGS -> SettingsTab(
                                        settings = settings,
                                        glassConfig = glassConfig,
                                        topInsets = topInsets,
                                        onScrollCollapsedChange = { headerCollapsed = it },
                                        onSettingsChange = { updated ->
                                            settings = updated
                                            AlarmStore.saveSettings(context, updated)
                                        },
                                        onGlassConfigChange = { glassConfig = it }
                                    )
                                }
                            }
                        }

                        // Real hardware progressive TopFadeBlur + subtle calibrated BottomFadeBlur
                        TopFadeBlur(
                            backdrop = backdrop,
                            topInsets = topInsets,
                            surfaceColor = currentSurface,
                            isDark = settings.darkTheme,
                            config = glassConfig,
                            modifier = Modifier.align(Alignment.TopCenter)
                        )
                        BottomFadeBlur(
                            surfaceColor = currentSurface,
                            modifier = Modifier.align(Alignment.BottomCenter)
                        )

                        // Contextual Single-Row Top Header Pill (zero overlap!)
                        val (headerIcon, headerTitle) = when (selectedTab) {
                            AlarmTab.ALARMS -> GlassIcons.Bell to (if (headerCollapsed) "অ্যালার্ম" else "গ্লাস অ্যালার্ম")
                            AlarmTab.SOUNDS -> GlassIcons.MusicTone to (if (headerCollapsed) "সাউন্ড স্টুডিও" else "গ্লাস অ্যালার্ম")
                            AlarmTab.SETTINGS -> GlassIcons.SettingsGear to (if (headerCollapsed) "সেটিংস" else "গ্লাস অ্যালার্ম")
                        }

                        Row(
                            modifier = Modifier
                                .align(Alignment.TopCenter)
                                .fillMaxWidth()
                                .padding(
                                    top = topInsets.statusBarTop + GlassHeaderMetrics.HeaderTopGap,
                                    start = GlassHeaderMetrics.HorizontalMargin,
                                    end = GlassHeaderMetrics.HorizontalMargin
                                )
                                .height(GlassHeaderMetrics.PillHeight),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(
                                modifier = Modifier
                                    .height(GlassHeaderMetrics.PillHeight)
                                    .appleLiquidGlass(
                                        backdrop = backdrop,
                                        config = glassConfig,
                                        cornerRadius = 23.dp,
                                        blurRadiusOverride = 12.dp,
                                        shadowElevation = 8.dp,
                                        sheenMultiplier = 0.92f
                                    )
                                    .padding(horizontal = 16.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(headerIcon, contentDescription = null, tint = colors.ink, modifier = Modifier.size(18.dp))
                                AnimatedContent(targetState = headerTitle, label = "headerTitle") { title ->
                                    Text(
                                        text = title,
                                        color = colors.ink,
                                        fontSize = 15.5.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 1
                                    )
                                }
                            }

                            AnimatedVisibility(
                                visible = selectedTab == AlarmTab.ALARMS,
                                enter = fadeIn(tween(150)) + scaleIn(initialScale = 0.90f, animationSpec = AppleMotion.cardPress()),
                                exit = fadeOut(tween(100)) + scaleOut(targetScale = 0.90f)
                            ) {
                                Row(
                                    modifier = Modifier
                                        .height(GlassHeaderMetrics.PillHeight)
                                        .shadow(
                                            elevation = 10.dp,
                                            shape = CircleShape,
                                            ambientColor = colors.accent.copy(alpha = 0.30f),
                                            spotColor = colors.accent.copy(alpha = 0.36f)
                                        )
                                        .clip(CircleShape)
                                        .background(colors.accent)
                                        .applePressScale(glassBulge = true, onClick = {
                                            haptics.impactMedium()
                                            editingAlarm = null
                                            showEditor = true
                                        })
                                        .padding(horizontal = 18.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Icon(GlassIcons.Plus, contentDescription = "নতুন অ্যালার্ম", tint = Color.White, modifier = Modifier.size(18.dp))
                                    Text("নতুন", color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                                }
                            }
                        }

                        // Floating neutral dark Feedback Pill (iOS toast style)
                        AnimatedVisibility(
                            visible = feedbackMessage != null,
                            enter = fadeIn(tween(180)) + scaleIn(initialScale = 0.90f, animationSpec = AppleMotion.cardPress()),
                            exit = fadeOut(tween(140)) + scaleOut(targetScale = 0.92f),
                            modifier = Modifier
                                .align(Alignment.BottomCenter)
                                .navigationBarsPadding()
                                .padding(bottom = 86.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .shadow(10.dp, CircleShape, ambientColor = Color.Black.copy(alpha = 0.18f))
                                    .clip(CircleShape)
                                    // Neutral toast: near-black pill in light theme,
                                    // white pill in dark theme (ink/background swap).
                                    .background(colors.ink)
                                    .padding(horizontal = 16.dp, vertical = 10.dp)
                            ) {
                                Text(
                                    text = feedbackMessage ?: "",
                                    color = colors.background,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                        }

                        // Floating Draggable Liquid Glass Bottom Tab Bar
                        Column(
                            modifier = Modifier
                                .align(Alignment.BottomCenter)
                                .fillMaxWidth()
                                .navigationBarsPadding()
                                .padding(bottom = 12.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            FloatingGlassBottomBar(
                                selectedTab = selectedTab,
                                backdrop = backdrop,
                                onSelectTab = { tab ->
                                    if (tab != AlarmTab.SOUNDS) {
                                        TonePreviewPlayer.stop()
                                        playingUri = null
                                    }
                                    selectedTab = tab
                                }
                            )
                        }

                        } // End scaled iOS PageSheet backdrop container

                        if (pageScrimAlpha > 0.005f) {
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .background(Color.Black.copy(alpha = pageScrimAlpha))
                            )
                        }

                        // Add / Edit Alarm Modal Sheet (iOS UIModalPresentationPageSheet)
                        if (showEditor) {
                            AddEditAlarmSheet(
                                editingAlarm = editingAlarm,
                                globalSettings = settings,
                                onDismiss = { showEditor = false },
                                onSave = { saved ->
                                    val idx = alarms.indexOfFirst { it.id == saved.id }
                                    if (idx >= 0) alarms[idx] = saved else alarms.add(0, saved)
                                    AlarmStore.saveAlarms(context, alarms)
                                    AlarmScheduler.scheduleAlarm(context, saved)
                                    feedbackMessage = "সেভ হয়েছে • ${AlarmFormatters.formatTimeUntilBn(AlarmFormatters.nextTriggerMillis(saved))}"
                                    showEditor = false
                                },
                                onDelete = { target ->
                                    AlarmScheduler.cancelAlarm(context, target.id)
                                    alarms.removeAll { it.id == target.id }
                                    AlarmStore.saveAlarms(context, alarms)
                                    showEditor = false
                                }
                            )
                        }
                    }
                }
            }
        }
    }
}
