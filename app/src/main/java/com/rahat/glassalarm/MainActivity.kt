package com.rahat.glassalarm

import android.Manifest
import android.app.NotificationManager
import android.content.Context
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
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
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
import androidx.compose.runtime.key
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.core.view.WindowCompat
import com.rahat.glassalarm.data.AlarmFormatters
import com.rahat.glassalarm.data.AlarmItem
import com.rahat.glassalarm.data.AlarmSettings
import com.rahat.glassalarm.data.AlarmStore
import com.rahat.glassalarm.data.AlarmTab
import com.rahat.glassalarm.engine.AlarmReceiver
import com.rahat.glassalarm.engine.AlarmVolume
import com.rahat.glassalarm.engine.BedtimeReminder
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
import com.rahat.glassalarm.ui.effectiveNextTriggerMillis
import com.rahat.glassalarm.ui.formatDayAndClockBn
import com.rahat.glassalarm.ui.formatDurationUntilBn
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
            val glassConfig = remember { AppleGlassConfig() }
            val alarms = remember {
                mutableStateListOf<AlarmItem>().apply { addAll(AlarmStore.loadAlarms(context)) }
            }
            val tones = remember { TonePreviewPlayer.loadAllTones(context) }
            val uiScope = rememberCoroutineScope()
            var feedbackMessage by remember { mutableStateOf<String?>(null) }
            // Deleted alarm waiting out its 5-second undo window (alarm to index).
            var pendingUndo by remember { mutableStateOf<Pair<AlarmItem, Int>?>(null) }
            var canScheduleExact by remember { mutableStateOf(AlarmScheduler.canScheduleExact(context)) }
            var notificationsGranted by remember { mutableStateOf(areNotificationsGranted(context)) }
            var canUseFullScreen by remember { mutableStateOf(canUseFullScreenIntent(context)) }
            val lifecycleOwner = LocalLifecycleOwner.current
            DisposableEffect(lifecycleOwner) {
                val observer = LifecycleEventObserver { _, event ->
                    if (event == Lifecycle.Event.ON_RESUME) {
                        canScheduleExact = AlarmScheduler.canScheduleExact(context)
                        notificationsGranted = areNotificationsGranted(context)
                        canUseFullScreen = canUseFullScreenIntent(context)
                    }
                }
                lifecycleOwner.lifecycle.addObserver(observer)
                onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
            }
            LaunchedEffect(feedbackMessage, pendingUndo) {
                if (feedbackMessage != null) {
                    val waitMs = when {
                        pendingUndo != null -> 5_000L
                        (feedbackMessage?.length ?: 0) > 45 -> 4_200L
                        else -> 2_400L
                    }
                    delay(waitMs)
                    feedbackMessage = null
                    pendingUndo = null
                }
            }

            fun showFeedback(message: String) {
                pendingUndo = null
                feedbackMessage = message
            }

            fun deleteWithUndo(target: AlarmItem) {
                val index = alarms.indexOfFirst { it.id == target.id }.coerceAtLeast(0)
                AlarmScheduler.cancelAlarm(context, target.id)
                alarms.removeAll { it.id == target.id }
                AlarmStore.saveAlarms(context, alarms)
                pendingUndo = target to index
                feedbackMessage = "অ্যালার্ম মুছে ফেলা হয়েছে"
            }
            var playingUri by remember { mutableStateOf<String?>(null) }
            var selectedTab by remember { mutableStateOf(AlarmTab.ALARMS) }
            var showEditor by remember { mutableStateOf(false) }
            var editingAlarm by remember { mutableStateOf<AlarmItem?>(null) }
            var headerCollapsed by remember { mutableStateOf(false) }
            LaunchedEffect(selectedTab) { headerCollapsed = false }

            val systemDark = isSystemInDarkTheme()
            val darkTheme = when (settings.appearanceMode) {
                "LIGHT" -> false
                "DARK" -> true
                // Legacy installs only had darkTheme; honour it until the
                // user picks an appearance explicitly in Settings.
                else -> if (settings.darkTheme) true else systemDark
            }

            // Keep status & navigation bar icon polarity in sync with the theme.
            DisposableEffect(darkTheme) {
                val style = if (darkTheme) {
                    SystemBarStyle.dark(AndroidColor.TRANSPARENT)
                } else {
                    SystemBarStyle.light(AndroidColor.TRANSPARENT, AndroidColor.TRANSPARENT)
                }
                enableEdgeToEdge(statusBarStyle = style, navigationBarStyle = style)
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    window.isNavigationBarContrastEnforced = false
                }
                WindowCompat.getInsetsController(window, window.decorView).apply {
                    isAppearanceLightStatusBars = !darkTheme
                    isAppearanceLightNavigationBars = !darkTheme
                }
                onDispose {}
            }

            DisposableEffect(Unit) {
                onDispose { TonePreviewPlayer.stop() }
            }

            GlassAlarmTheme(darkTheme = darkTheme, glassConfig = glassConfig) {
                val colors = LocalAppleColors.current
                // Haptics are fixed-on default behaviour in v2.5.0 (the
                // settings toggle is gone), regardless of any legacy value.
                val haptics = rememberAppleHaptics(enabled = true)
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
                    Box(modifier = Modifier.fillMaxSize().background(colors.shadowColor)) {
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
                                        topInsets = topInsets,
                                        onScrollCollapsedChange = { headerCollapsed = it },
                                        canScheduleExact = canScheduleExact,
                                        notificationsGranted = notificationsGranted,
                                        canUseFullScreenIntent = canUseFullScreen,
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
                                        onOpenNotificationSettings = {
                                            runCatching {
                                                startActivity(
                                                    Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).apply {
                                                        putExtra(Settings.EXTRA_APP_PACKAGE, packageName)
                                                    }
                                                )
                                            }.onFailure {
                                                runCatching {
                                                    startActivity(
                                                        Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                                                            data = Uri.parse("package:$packageName")
                                                        }
                                                    )
                                                }
                                            }
                                        },
                                        onOpenFullScreenSettings = {
                                            if (Build.VERSION.SDK_INT >= 34) {
                                                runCatching {
                                                    startActivity(
                                                        Intent(Settings.ACTION_MANAGE_APP_USE_FULL_SCREEN_INTENT).apply {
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
                                                if (enabled) {
                                                    val scheduled = AlarmScheduler.scheduleAlarm(context, updated)
                                                    when {
                                                        !scheduled -> showFeedback(
                                                            "চালু হয়েছে, কিন্তু নির্ভুল সময়ে বাজানোর অনুমতি নেই — উপরের বার্তা থেকে অনুমতি দিন"
                                                        )
                                                        AlarmVolume.isAlarmVolumeZero(context) -> showFeedback(
                                                            "চালু হয়েছে, তবে অ্যালার্মের ভলিউম শূন্য আছে — ভলিউম বাড়িয়ে নিন"
                                                        )
                                                    }
                                                } else {
                                                    AlarmScheduler.cancelAlarm(context, updated.id)
                                                }
                                            }
                                        },
                                        onEditAlarm = { item ->
                                            editingAlarm = item
                                            showEditor = true
                                        },
                                        onDeleteAlarm = { target -> deleteWithUndo(target) },
                                        onSkipNext = { item ->
                                            val idx = alarms.indexOfFirst { it.id == item.id }
                                            if (idx >= 0) {
                                                val skipped = effectiveNextTriggerMillis(item)
                                                val updated = item.copy(skipNextTriggerMillis = skipped)
                                                alarms[idx] = updated
                                                AlarmStore.saveAlarms(context, alarms)
                                                val scheduled = AlarmScheduler.scheduleAlarm(context, updated)
                                                showFeedback(
                                                    if (scheduled) {
                                                        "শুধু পরেরবার (${formatDayAndClockBn(skipped)}) বাদ যাবে • তারপর ${formatDayAndClockBn(effectiveNextTriggerMillis(updated))}-এ বাজবে"
                                                    } else {
                                                        "পরেরবার বাদ দেওয়া হয়েছে, কিন্তু নির্ভুল সময়ে বাজানোর অনুমতি নেই"
                                                    }
                                                )
                                            }
                                        },
                                        onUndoSkip = { item ->
                                            val idx = alarms.indexOfFirst { it.id == item.id }
                                            if (idx >= 0) {
                                                val updated = item.copy(skipNextTriggerMillis = null)
                                                alarms[idx] = updated
                                                AlarmStore.saveAlarms(context, alarms)
                                                val scheduled = AlarmScheduler.scheduleAlarm(context, updated)
                                                showFeedback(
                                                    if (scheduled) {
                                                        "বাদ দেওয়া ফিরিয়ে আনা হয়েছে • ${formatDayAndClockBn(effectiveNextTriggerMillis(updated))}-এ বাজবে"
                                                    } else {
                                                        "ফিরিয়ে আনা হয়েছে, কিন্তু নির্ভুল সময়ে বাজানোর অনুমতি নেই"
                                                    }
                                                )
                                            }
                                        },
                                        onAddAlarm = {
                                            editingAlarm = null
                                            showEditor = true
                                        },
                                        onTestRingNow = { item ->
                                            val (t, p) = AlarmFormatters.formatTime12h(item.hour24, item.minute)
                                            // Fixed defaults, same as a real ring.
                                            val defaults = AlarmSettings()
                                            val snooze = defaults.primarySnoozeMinutes
                                            val dur = defaults.ringDurationMinutes
                                            showFeedback("টেস্ট অ্যালার্ম চালু হচ্ছে: ${item.label}")
                                            sendBroadcast(
                                                Intent(context, AlarmReceiver::class.java).apply {
                                                    action = AlarmScheduler.ACTION_TRIGGER_ALARM
                                                    putExtra(AlarmScheduler.EXTRA_ALARM_ID, item.id)
                                                    putExtra(AlarmScheduler.EXTRA_ALARM_LABEL, item.label)
                                                    putExtra(AlarmScheduler.EXTRA_ALARM_TIME, "$t $p")
                                                    putExtra(AlarmScheduler.EXTRA_SNOOZE_MINUTES, snooze)
                                                    putExtra(AlarmScheduler.EXTRA_RING_DURATION, dur)
                                                    putExtra(AlarmScheduler.EXTRA_VIBRATE, true)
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
                                            val scheduled = AlarmScheduler.scheduleAlarm(context, created)
                                            showFeedback(
                                                if (scheduled) {
                                                    "অ্যালার্ম যোগ হয়েছে • ${formatDayAndClockBn(effectiveNextTriggerMillis(created))}-এ বাজবে"
                                                } else {
                                                    "অ্যালার্ম যোগ হয়েছে, কিন্তু নির্ভুল সময়ে বাজানোর অনুমতি নেই"
                                                }
                                            )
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
                                                if (AlarmVolume.isAlarmVolumeZero(context)) {
                                                    showFeedback("অ্যালার্মের ভলিউম শূন্য আছে — শব্দ শোনা যাবে না, ভলিউম বাড়িয়ে নিন")
                                                }
                                                playingUri = tone.uriString
                                                TonePreviewPlayer.playPreview(context, tone.uriString, uiScope) { playingUri = null }
                                            }
                                        }
                                    )

                                    AlarmTab.SETTINGS -> SettingsTab(
                                        settings = settings,
                                        topInsets = topInsets,
                                        onScrollCollapsedChange = { headerCollapsed = it },
                                        onSettingsChange = { updated ->
                                            val bedtimeChanged =
                                                updated.bedtimeReminderEnabled != settings.bedtimeReminderEnabled ||
                                                    updated.bedtimeHour != settings.bedtimeHour ||
                                                    updated.bedtimeMinute != settings.bedtimeMinute
                                            settings = updated
                                            AlarmStore.saveSettings(context, updated)
                                            if (bedtimeChanged) {
                                                if (updated.bedtimeReminderEnabled) {
                                                    BedtimeReminder.schedule(context, updated)
                                                } else {
                                                    BedtimeReminder.cancel(context)
                                                }
                                            }
                                        }
                                    )
                                }
                            }
                        }

                        // Real hardware progressive TopFadeBlur + subtle calibrated BottomFadeBlur
                        TopFadeBlur(
                            backdrop = backdrop,
                            topInsets = topInsets,
                            surfaceColor = currentSurface,
                            isDark = darkTheme,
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
                            AlarmTab.SOUNDS -> GlassIcons.MusicTone to (if (headerCollapsed) "সাউন্ড" else "গ্লাস অ্যালার্ম")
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
                                        fontSize = 15.sp,
                                        lineHeight = 20.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 1,
                                        softWrap = false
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
                                            editingAlarm = null
                                            showEditor = true
                                        })
                                        .semantics(mergeDescendants = true) {
                                            role = Role.Button
                                            contentDescription = "নতুন অ্যালার্ম যোগ করুন"
                                        }
                                        .padding(horizontal = 16.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Icon(GlassIcons.Plus, contentDescription = null, tint = colors.onAccent, modifier = Modifier.size(18.dp))
                                    Text("নতুন", color = colors.onAccent, fontSize = 15.sp, lineHeight = 20.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, softWrap = false)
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
                            Row(
                                modifier = Modifier
                                    .padding(horizontal = 20.dp)
                                    .shadow(10.dp, RoundedCornerShape(16.dp), ambientColor = colors.shadowColor.copy(alpha = 0.18f))
                                    .clip(RoundedCornerShape(16.dp))
                                    // Neutral toast: near-black pill in light theme,
                                    // white pill in dark theme (ink/background swap).
                                    .background(colors.ink)
                                    .padding(start = 16.dp, end = 8.dp, top = 8.dp, bottom = 8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = feedbackMessage ?: "",
                                    color = colors.background,
                                    fontSize = 13.sp,
                                    lineHeight = 18.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    modifier = Modifier.weight(1f, fill = false)
                                )
                                val undo = pendingUndo
                                if (undo != null) {
                                    Box(
                                        modifier = Modifier
                                            .height(44.dp)
                                            .clip(CircleShape)
                                            .clickable {
                                                val (alarm, index) = undo
                                                alarms.add(index.coerceIn(0, alarms.size), alarm)
                                                AlarmStore.saveAlarms(context, alarms)
                                                if (alarm.enabled) {
                                                    AlarmScheduler.scheduleAlarm(context, alarm)
                                                }
                                                showFeedback("অ্যালার্ম ফিরিয়ে আনা হয়েছে")
                                            }
                                            .semantics(mergeDescendants = true) {
                                                role = Role.Button
                                                contentDescription = "মুছে ফেলা অ্যালার্ম ফিরিয়ে আনুন"
                                            }
                                            .padding(horizontal = 12.dp),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text(
                                            text = "ফিরিয়ে আনুন",
                                            color = colors.accent,
                                            fontSize = 14.sp,
                                            lineHeight = 20.sp,
                                            fontWeight = FontWeight.Bold,
                                            maxLines = 1,
                                            softWrap = false
                                        )
                                    }
                                }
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
                                    .background(colors.shadowColor.copy(alpha = pageScrimAlpha))
                            )
                        }

                        // Add / Edit Alarm Modal Sheet (iOS UIModalPresentationPageSheet).
                        // Keyed by alarm id (or "new") so the sheet always starts
                        // from fresh state for the alarm being added/edited and
                        // can never inherit stale wheel/scroll state.
                        if (showEditor) {
                            key(editingAlarm?.id ?: -1) {
                                AddEditAlarmSheet(
                                    editingAlarm = editingAlarm,
                                    existingAlarms = alarms.toList(),
                                    onDismiss = { showEditor = false },
                                    onSave = { saved ->
                                        val idx = alarms.indexOfFirst { it.id == saved.id }
                                        if (idx >= 0) alarms[idx] = saved else alarms.add(0, saved)
                                        AlarmStore.saveAlarms(context, alarms)
                                        // Scheduling must never take the app down
                                        // on save; a failure is reported as
                                        // "not scheduled" in the feedback instead.
                                        val scheduled = runCatching {
                                            AlarmScheduler.scheduleAlarm(context, saved)
                                        }.getOrDefault(false)
                                        showFeedback(buildSaveFeedback(context, saved, scheduled))
                                        showEditor = false
                                    },
                                    onDelete = { target ->
                                        deleteWithUndo(target)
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
}

/** Notification permission is only a runtime permission on API 33+. */
private fun areNotificationsGranted(context: Context): Boolean {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return true
    return ContextCompat.checkSelfPermission(
        context, Manifest.permission.POST_NOTIFICATIONS
    ) == PackageManager.PERMISSION_GRANTED
}

/** Full-screen intent access can be revoked by the user on API 34+. */
private fun canUseFullScreenIntent(context: Context): Boolean {
    if (Build.VERSION.SDK_INT < 34) return true
    val manager = context.getSystemService(NotificationManager::class.java) ?: return true
    return runCatching { manager.canUseFullScreenIntent() }.getOrDefault(true)
}

/**
 * Honest save feedback: remaining time and sleep length for an enabled alarm,
 * a plain "it is off" note for a disabled one, and a clear warning when the
 * system would not let us schedule it exactly.
 */
private fun buildSaveFeedback(context: Context, saved: AlarmItem, scheduled: Boolean): String {
    if (!saved.enabled) {
        return "সেভ হয়েছে • অ্যালার্মটি বন্ধ আছে, চালু করলে বাজবে"
    }
    if (!scheduled) {
        return "সেভ হয়েছে, কিন্তু নির্ভুল সময়ে বাজানোর অনুমতি নেই — অ্যালার্ম ট্যাবের বার্তা থেকে অনুমতি দিন"
    }
    val trigger = effectiveNextTriggerMillis(saved)
    val duration = formatDurationUntilBn(trigger)
    val message = StringBuilder()
    message.append("সেভ হয়েছে • ")
    message.append(formatDayAndClockBn(trigger))
    message.append("-এ বাজবে, ")
    message.append(duration)
    message.append(" বাকি")
    // Sleep length only makes sense for a morning alarm within the next day.
    val triggerHour = Calendar.getInstance().apply { timeInMillis = trigger }
        .get(Calendar.HOUR_OF_DAY)
    val withinADay = trigger - System.currentTimeMillis() in 0..(16L * 60L * 60L * 1000L)
    if (triggerHour in 4..11 && withinADay) {
        message.append(" • এখন ঘুমালে প্রায় ")
        message.append(duration)
        message.append(" ঘুম হবে")
    }
    if (AlarmVolume.isAlarmVolumeZero(context)) {
        message.append(" • সতর্কতা: অ্যালার্মের ভলিউম শূন্য আছে")
    }
    return message.toString()
}
