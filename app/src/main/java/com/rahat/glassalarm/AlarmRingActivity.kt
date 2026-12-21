package com.rahat.glassalarm

import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.rahat.glassalarm.data.AlarmFormatters
import com.rahat.glassalarm.data.AlarmStore
import com.rahat.glassalarm.engine.AlarmReceiver
import com.rahat.glassalarm.engine.AlarmScheduler
import com.rahat.glassalarm.motion.LocalAppleHaptics
import com.rahat.glassalarm.motion.applePressScale
import com.rahat.glassalarm.motion.rememberAppleHaptics
import com.rahat.glassalarm.optics.GlassAlarmTheme
import com.rahat.glassalarm.optics.LocalAppleColors
import com.rahat.glassalarm.ui.GlassIcons

class AlarmRingActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
            setShowWhenLocked(true)
            setTurnScreenOn(true)
        } else {
            @Suppress("DEPRECATION")
            window.addFlags(
                WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED or
                    WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON
            )
        }

        val settings = AlarmStore.loadSettings(this)
        val alarmId = intent.getIntExtra(AlarmScheduler.EXTRA_ALARM_ID, 101)
        val label = intent.getStringExtra(AlarmScheduler.EXTRA_ALARM_LABEL) ?: "অ্যালার্ম"
        val timeText = intent.getStringExtra(AlarmScheduler.EXTRA_ALARM_TIME) ?: "05:30 AM"
        val primarySnooze = intent.getIntExtra(AlarmScheduler.EXTRA_SNOOZE_MINUTES, settings.primarySnoozeMinutes)
        val ringDuration = intent.getIntExtra(AlarmScheduler.EXTRA_RING_DURATION, settings.ringDurationMinutes)
        val vibrate = intent.getBooleanExtra(AlarmScheduler.EXTRA_VIBRATE, true)

        fun triggerAction(action: String) {
            sendBroadcast(
                Intent(this, AlarmReceiver::class.java).apply {
                    this.action = action
                    putExtra(AlarmScheduler.EXTRA_ALARM_ID, alarmId)
                    putExtra(AlarmScheduler.EXTRA_ALARM_LABEL, label)
                    putExtra(AlarmScheduler.EXTRA_SNOOZE_MINUTES, primarySnooze)
                    putExtra(AlarmScheduler.EXTRA_RING_DURATION, ringDuration)
                    putExtra(AlarmScheduler.EXTRA_VIBRATE, vibrate)
                }
            )
            finish()
        }

        setContent {
            GlassAlarmTheme(darkTheme = settings.darkTheme) {
                val colors = LocalAppleColors.current
                val haptics = rememberAppleHaptics(enabled = settings.hapticsEnabled)
                val pulse = rememberInfiniteTransition(label = "ringPulse")
                val haloScale by pulse.animateFloat(
                    initialValue = 0.92f,
                    targetValue = 1.16f,
                    animationSpec = infiniteRepeatable(tween(950), RepeatMode.Reverse),
                    label = "haloScale"
                )

                CompositionLocalProvider(LocalAppleHaptics provides haptics) {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(colors.background)
                            .statusBarsPadding()
                            .navigationBarsPadding()
                            .padding(horizontal = 24.dp, vertical = 32.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Spacer(modifier = Modifier.height(36.dp))
                            Box(contentAlignment = Alignment.Center) {
                                Box(
                                    modifier = Modifier
                                        .size(120.dp)
                                        .scale(haloScale)
                                        .clip(CircleShape)
                                        .background(colors.mintSurface)
                                )
                                Box(
                                    modifier = Modifier
                                        .size(76.dp)
                                        .shadow(14.dp, CircleShape, ambientColor = colors.accent.copy(alpha = 0.35f))
                                        .clip(CircleShape)
                                        .background(colors.accent),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(GlassIcons.Bell, contentDescription = null, tint = Color.White, modifier = Modifier.size(34.dp))
                                }
                            }
                            Spacer(modifier = Modifier.height(28.dp))
                            Text(
                                text = timeText,
                                color = colors.ink,
                                fontSize = 52.sp,
                                fontWeight = FontWeight.Light,
                                style = TextStyle(fontFeatureSettings = "tnum")
                            )
                            Spacer(modifier = Modifier.height(8.dp))
                            Text(text = label, color = colors.secondary, fontSize = 18.sp, fontWeight = FontWeight.Medium)
                        }

                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            // Dynamic Primary Snooze Pill (shows exact configured minutes: e.g. +৩০ মি. পর আবার)
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(58.dp)
                                    .clip(CircleShape)
                                    .background(colors.mintSurface)
                                    .border(1.dp, colors.accent.copy(alpha = 0.35f), CircleShape)
                                    .applePressScale(glassBulge = true, onClick = {
                                        haptics.impactMedium()
                                        triggerAction(AlarmScheduler.ACTION_SNOOZE_PRIMARY)
                                    }),
                                horizontalArrangement = Arrangement.Center,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(GlassIcons.SnoozeClock, contentDescription = null, tint = colors.accent, modifier = Modifier.size(22.dp))
                                Spacer(modifier = Modifier.size(10.dp))
                                Text(
                                    text = AlarmFormatters.formatSnoozeActionLabel(primarySnooze),
                                    color = colors.ink,
                                    fontSize = 17.sp,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }

                            // Dismiss Button
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(58.dp)
                                    .shadow(12.dp, CircleShape, ambientColor = colors.accent.copy(alpha = 0.35f))
                                    .clip(CircleShape)
                                    .background(colors.accent)
                                    .applePressScale(glassBulge = true, onClick = {
                                        haptics.confirm()
                                        triggerAction(AlarmScheduler.ACTION_DISMISS_ALARM)
                                    }),
                                contentAlignment = Alignment.Center
                            ) {
                                Text("অ্যালার্ম বন্ধ করুন", color = Color.White, fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
                            }
                        }
                    }
                }
            }
        }
    }
}
