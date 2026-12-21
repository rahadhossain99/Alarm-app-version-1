package com.rahat.glassalarm

import android.content.Intent
import android.graphics.Color as AndroidColor
import android.os.Build
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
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
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowCompat
import com.rahat.glassalarm.data.AlarmFormatters
import com.rahat.glassalarm.data.AlarmStore
import com.rahat.glassalarm.engine.AlarmRingingService
import com.rahat.glassalarm.engine.AlarmScheduler
import com.rahat.glassalarm.motion.AppleMotion
import com.rahat.glassalarm.motion.LocalAppleHaptics
import com.rahat.glassalarm.motion.applePressScale
import com.rahat.glassalarm.motion.rememberAppleHaptics
import com.rahat.glassalarm.optics.GlassAlarmTheme
import com.rahat.glassalarm.optics.LocalAppleColors
import com.rahat.glassalarm.ui.GlassIcons
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

class AlarmRingActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        val settings = AlarmStore.loadSettings(this)
        val style = if (settings.darkTheme) {
            SystemBarStyle.dark(AndroidColor.TRANSPARENT)
        } else {
            SystemBarStyle.light(AndroidColor.TRANSPARENT, AndroidColor.TRANSPARENT)
        }
        enableEdgeToEdge(statusBarStyle = style, navigationBarStyle = style)
        super.onCreate(savedInstanceState)

        WindowCompat.getInsetsController(window, window.decorView).apply {
            isAppearanceLightStatusBars = !settings.darkTheme
            isAppearanceLightNavigationBars = !settings.darkTheme
        }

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

        val alarmId = intent.getIntExtra(AlarmScheduler.EXTRA_ALARM_ID, 101)
        val label = intent.getStringExtra(AlarmScheduler.EXTRA_ALARM_LABEL) ?: "অ্যালার্ম"
        val timeText = intent.getStringExtra(AlarmScheduler.EXTRA_ALARM_TIME) ?: "05:30 AM"
        val primarySnooze = intent.getIntExtra(AlarmScheduler.EXTRA_SNOOZE_MINUTES, settings.primarySnoozeMinutes)
        val ringDuration = intent.getIntExtra(AlarmScheduler.EXTRA_RING_DURATION, settings.ringDurationMinutes)
        val vibrate = intent.getBooleanExtra(AlarmScheduler.EXTRA_VIBRATE, true)

        fun triggerServiceAction(serviceAction: String) {
            startService(
                Intent(this, AlarmRingingService::class.java).apply {
                    action = serviceAction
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
                val onPrimary = MaterialTheme.colorScheme.onPrimary
                val haptics = rememberAppleHaptics(enabled = settings.hapticsEnabled)
                val pulse = rememberInfiniteTransition(label = "ringPulse")
                val haloScale by pulse.animateFloat(
                    initialValue = 0.90f,
                    targetValue = 1.24f,
                    animationSpec = infiniteRepeatable(tween(1100), RepeatMode.Reverse),
                    label = "haloScale"
                )
                val haloAlpha by pulse.animateFloat(
                    initialValue = 0.65f,
                    targetValue = 0.25f,
                    animationSpec = infiniteRepeatable(tween(1100), RepeatMode.Reverse),
                    label = "haloAlpha"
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
                            Spacer(modifier = Modifier.height(42.dp))
                            Box(contentAlignment = Alignment.Center) {
                                Box(
                                    modifier = Modifier
                                        .size(144.dp)
                                        .graphicsLayer {
                                            scaleX = haloScale
                                            scaleY = haloScale
                                            alpha = haloAlpha
                                        }
                                        .clip(CircleShape)
                                        .background(
                                            Brush.radialGradient(
                                                listOf(colors.accent.copy(alpha = 0.35f), Color.Transparent)
                                            )
                                        )
                                )
                                Box(
                                    modifier = Modifier
                                        .size(80.dp)
                                        .shadow(16.dp, CircleShape, ambientColor = colors.accent.copy(alpha = 0.40f))
                                        .clip(CircleShape)
                                        .background(colors.accent),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(GlassIcons.Bell, contentDescription = null, tint = onPrimary, modifier = Modifier.size(36.dp))
                                }
                            }
                            Spacer(modifier = Modifier.height(30.dp))
                            Text(
                                text = timeText,
                                color = colors.ink,
                                fontSize = 58.sp,
                                fontWeight = FontWeight.Thin,
                                letterSpacing = (-1.6).sp,
                                style = TextStyle(fontFeatureSettings = "tnum")
                            )
                            Spacer(modifier = Modifier.height(8.dp))
                            Text(text = label, color = colors.secondary, fontSize = 18.sp, fontWeight = FontWeight.Medium)
                        }

                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(16.dp)
                        ) {
                            // Single dynamic glass snooze pill
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(58.dp)
                                    .clip(CircleShape)
                                    .background(
                                        Brush.verticalGradient(
                                            listOf(
                                                if (colors.isLight) Color.White.copy(alpha = 0.92f) else colors.mintSurface,
                                                colors.mintSurface
                                            )
                                        )
                                    )
                                    .border(
                                        1.dp,
                                        Brush.linearGradient(listOf(Color.White.copy(alpha = 0.85f), colors.borderActive)),
                                        CircleShape
                                    )
                                    .applePressScale(glassBulge = true, onClick = {
                                        haptics.impactMedium()
                                        triggerServiceAction(AlarmRingingService.ACTION_SNOOZE)
                                    }),
                                horizontalArrangement = Arrangement.Center,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(GlassIcons.SnoozeClock, contentDescription = null, tint = colors.accentTextOnTint, modifier = Modifier.size(22.dp))
                                Spacer(modifier = Modifier.size(10.dp))
                                Text(
                                    text = AlarmFormatters.formatSnoozeActionLabel(primarySnooze),
                                    color = colors.ink,
                                    fontSize = 17.sp,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }

                            // Authentic iOS Lock-Screen Slide-to-Stop Glass Slider Track
                            AppleSlideToStopTrack(
                                onDismissed = {
                                    haptics.confirm()
                                    triggerServiceAction(AlarmRingingService.ACTION_DISMISS)
                                }
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun AppleSlideToStopTrack(
    onDismissed: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = LocalAppleColors.current
    val haptics = LocalAppleHaptics.current
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current

    val trackHeight = 66.dp
    val thumbSize = 56.dp
    val trackPad = 5.dp

    val shimmer = rememberInfiniteTransition(label = "slideShimmer")
    val textAlpha by shimmer.animateFloat(
        initialValue = 0.45f,
        targetValue = 0.95f,
        animationSpec = infiniteRepeatable(tween(1350), RepeatMode.Reverse),
        label = "slideTextAlpha"
    )

    Column(
        modifier = modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxWidth()
                .height(trackHeight)
                .shadow(12.dp, CircleShape, ambientColor = colors.accent.copy(alpha = 0.24f))
                .clip(CircleShape)
                .background(
                    Brush.horizontalGradient(
                        listOf(
                            colors.accent.copy(alpha = if (colors.isLight) 0.16f else 0.24f),
                            colors.accent.copy(alpha = if (colors.isLight) 0.26f else 0.36f)
                        )
                    )
                )
                .border(1.dp, colors.accent.copy(alpha = 0.42f), CircleShape)
                .padding(trackPad),
            contentAlignment = Alignment.CenterStart
        ) {
            val maxDragPx = with(density) { (maxWidth - thumbSize).toPx() }.coerceAtLeast(1f)
            val dragOffset = remember { Animatable(0f) }
            var crossedMid by remember { mutableStateOf(false) }
            var completed by remember { mutableStateOf(false) }

            val progress = (dragOffset.value / maxDragPx).coerceIn(0f, 1f)

            Text(
                text = "স্লাইড করে বন্ধ করুন",
                color = colors.ink.copy(alpha = (textAlpha * (1f - progress * 1.4f)).coerceIn(0f, 1f)),
                fontSize = 15.5.sp,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.align(Alignment.Center)
            )

            Box(
                modifier = Modifier
                    .offset { IntOffset(dragOffset.value.roundToInt(), 0) }
                    .size(thumbSize)
                    .shadow(8.dp, CircleShape, ambientColor = colors.accent.copy(alpha = 0.40f))
                    .clip(CircleShape)
                    .background(colors.accent)
                    .pointerInput(maxDragPx) {
                        detectHorizontalDragGestures(
                            onHorizontalDrag = { change, dragAmount ->
                                if (completed) return@detectHorizontalDragGestures
                                change.consume()
                                val next = (dragOffset.value + dragAmount).coerceIn(0f, maxDragPx)
                                if (!crossedMid && next > maxDragPx * 0.5f) {
                                    crossedMid = true
                                    haptics.tick()
                                }
                                scope.launch { dragOffset.snapTo(next) }
                            },
                            onDragEnd = {
                                if (completed) return@detectHorizontalDragGestures
                                if (dragOffset.value >= maxDragPx * 0.80f) {
                                    completed = true
                                    scope.launch {
                                        dragOffset.animateTo(maxDragPx, AppleMotion.snappy())
                                        onDismissed()
                                    }
                                } else {
                                    crossedMid = false
                                    scope.launch {
                                        dragOffset.animateTo(0f, AppleMotion.puckSnap())
                                    }
                                }
                            },
                            onDragCancel = {
                                crossedMid = false
                                scope.launch { dragOffset.animateTo(0f, AppleMotion.puckSnap()) }
                            }
                        )
                    },
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = GlassIcons.ChevronRight,
                    contentDescription = "বন্ধ করুন",
                    tint = Color.White,
                    modifier = Modifier.size(26.dp)
                )
            }
        }

        // Accessibility tap-to-dismiss fallback
        Text(
            text = "অথবা এখানে ট্যাপ করে বন্ধ করুন",
            color = colors.secondary,
            fontSize = 12.sp,
            fontWeight = FontWeight.Medium,
            modifier = Modifier
                .clip(CircleShape)
                .clickable(onClick = onDismissed)
                .padding(horizontal = 12.dp, vertical = 4.dp)
        )
    }
}
