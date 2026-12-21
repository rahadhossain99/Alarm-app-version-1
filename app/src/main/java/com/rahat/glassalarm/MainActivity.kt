package com.rahat.glassalarm

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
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
import com.rahat.glassalarm.data.AlarmFormatters
import com.rahat.glassalarm.data.AlarmItem
import com.rahat.glassalarm.data.AlarmStore
import com.rahat.glassalarm.data.AlarmTab
import com.rahat.glassalarm.engine.AlarmReceiver
import com.rahat.glassalarm.engine.AlarmScheduler
import com.rahat.glassalarm.engine.TonePreviewPlayer
import com.rahat.glassalarm.motion.LocalAppleHaptics
import com.rahat.glassalarm.motion.applePressScale
import com.rahat.glassalarm.motion.rememberAppleHaptics
import com.rahat.glassalarm.optics.AppleGlassConfig
import com.rahat.glassalarm.optics.BottomFadeBlur
import com.rahat.glassalarm.optics.GlassAlarmTheme
import com.rahat.glassalarm.optics.LocalAppleColors
import com.rahat.glassalarm.optics.TopFadeBlur
import com.rahat.glassalarm.optics.appleLiquidGlass
import com.rahat.glassalarm.optics.recordBackdrop
import com.rahat.glassalarm.optics.rememberLayerBackdropState
import com.rahat.glassalarm.ui.AddEditAlarmSheet
import com.rahat.glassalarm.ui.AlarmsListTab
import com.rahat.glassalarm.ui.FloatingGlassBottomBar
import com.rahat.glassalarm.ui.GlassIcons
import com.rahat.glassalarm.ui.SettingsTab
import com.rahat.glassalarm.ui.SoundsTab

class MainActivity : ComponentActivity() {

    private val notifPermLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = ContextCompat.checkSelfPermission(
                this,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted) {
                notifPermLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
        }

        setContent {
            val context = LocalContext.current
            var settings by remember { mutableStateOf(AlarmStore.loadSettings(context)) }
            var glassConfig by remember { mutableStateOf(AppleGlassConfig()) }
            val alarms = remember {
                mutableStateListOf<AlarmItem>().apply { addAll(AlarmStore.loadAlarms(context)) }
            }
            val tones = remember { TonePreviewPlayer.loadDeviceAlarmTones(context) }
            var playingUri by remember { mutableStateOf<String?>(null) }
            var selectedTab by remember { mutableStateOf(AlarmTab.ALARMS) }
            var showEditor by remember { mutableStateOf(false) }
            var editingAlarm by remember { mutableStateOf<AlarmItem?>(null) }

            DisposableEffect(Unit) {
                onDispose { TonePreviewPlayer.stop() }
            }

            GlassAlarmTheme(darkTheme = settings.darkTheme, glassConfig = glassConfig) {
                val colors = LocalAppleColors.current
                val haptics = rememberAppleHaptics(enabled = settings.hapticsEnabled)
                val backdrop = rememberLayerBackdropState()

                CompositionLocalProvider(LocalAppleHaptics provides haptics) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(colors.background)
                    ) {
                        // Recorded Content Layer
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .recordBackdrop(backdrop)
                        ) {
                            when (selectedTab) {
                                AlarmTab.ALARMS -> AlarmsListTab(
                                    alarms = alarms,
                                    settings = settings,
                                    canScheduleExact = AlarmScheduler.canScheduleExact(context),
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
                                    onTestRingNow = { item ->
                                        val (t, p) = AlarmFormatters.formatTime12h(item.hour24, item.minute)
                                        val snooze = item.customSnoozeMinutes ?: settings.primarySnoozeMinutes
                                        val dur = item.customRingDurationMinutes ?: settings.ringDurationMinutes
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
                                    }
                                )

                                AlarmTab.SOUNDS -> SoundsTab(
                                    tones = tones,
                                    selectedUri = settings.selectedRingtoneUri,
                                    playingUri = playingUri,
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
                                            TonePreviewPlayer.playPreview(context, tone.uriString) {
                                                playingUri = null
                                            }
                                        }
                                    }
                                )

                                AlarmTab.SETTINGS -> SettingsTab(
                                    settings = settings,
                                    glassConfig = glassConfig,
                                    onSettingsChange = { updated ->
                                        settings = updated
                                        AlarmStore.saveSettings(context, updated)
                                    },
                                    onGlassConfigChange = { glassConfig = it }
                                )
                            }
                        }

                        // Real hardware progressive top & bottom scroll-edge blur
                        TopFadeBlur(
                            backdrop = backdrop,
                            modifier = Modifier.align(Alignment.TopCenter),
                            height = 94.dp,
                            surfaceColor = colors.background,
                            config = glassConfig
                        )
                        BottomFadeBlur(
                            backdrop = backdrop,
                            modifier = Modifier.align(Alignment.BottomCenter),
                            height = 128.dp,
                            surfaceColor = colors.background,
                            config = glassConfig
                        )

                        // Floating Top Liquid Glass Header Pill
                        Row(
                            modifier = Modifier
                                .align(Alignment.TopCenter)
                                .fillMaxWidth()
                                .statusBarsPadding()
                                .padding(horizontal = 18.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(
                                modifier = Modifier
                                    .height(46.dp)
                                    .shadow(8.dp, CircleShape, ambientColor = Color(0x18000000), spotColor = Color(0x10000000))
                                    .appleLiquidGlass(backdrop = backdrop, config = glassConfig, shape = CircleShape)
                                    .padding(horizontal = 16.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(GlassIcons.Bell, contentDescription = null, tint = colors.accent, modifier = Modifier.size(19.dp))
                                Text(
                                    text = "গ্লাস অ্যালার্ম",
                                    color = colors.ink,
                                    fontSize = 16.sp,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }

                            if (selectedTab == AlarmTab.ALARMS) {
                                Row(
                                    modifier = Modifier
                                        .height(46.dp)
                                        .shadow(
                                            elevation = 10.dp,
                                            shape = CircleShape,
                                            ambientColor = colors.accent.copy(alpha = 0.28f),
                                            spotColor = colors.accent.copy(alpha = 0.34f)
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
                                    Icon(GlassIcons.Plus, contentDescription = "নতুন অ্যালার্ম", tint = Color.White, modifier = Modifier.size(19.dp))
                                    Text("নতুন", color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                                }
                            }
                        }

                        // Floating Bottom Liquid Glass Tab Bar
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

                        // Add / Edit Alarm Modal Sheet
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
