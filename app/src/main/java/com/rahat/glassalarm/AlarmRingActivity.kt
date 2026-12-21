package com.rahat.glassalarm

import android.content.Intent
import android.graphics.Color as AndroidColor
import android.os.Build
import android.os.Bundle
import android.view.KeyEvent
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
import androidx.compose.foundation.isSystemInDarkTheme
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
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
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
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
import com.rahat.glassalarm.ui.formatBengaliDateBn
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

class AlarmRingActivity : ComponentActivity() {

    /**
     * Set in [onCreate]: snoozes for the fixed 5 minutes, or null when the
     * snooze limit is already reached (volume keys then do nothing but are
     * still consumed, so they cannot turn the alarm volume down).
     */
    private var onVolumeKeySnooze: (() -> Unit)? = null

    /**
     * Volume up/down while ringing = fixed 5-minute snooze, same as the
     * power button. The event is always consumed so the alarm volume never
     * changes; key repeats from holding the button are ignored.
     */
    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        if (event.keyCode == KeyEvent.KEYCODE_VOLUME_UP ||
            event.keyCode == KeyEvent.KEYCODE_VOLUME_DOWN
        ) {
            if (event.action == KeyEvent.ACTION_DOWN && event.repeatCount == 0) {
                onVolumeKeySnooze?.invoke()
            }
            return true
        }
        return super.dispatchKeyEvent(event)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        // A queued second alarm reuses this activity; recreate so the
        // label, time and snooze count refresh for the alarm now ringing.
        setIntent(intent)
        recreate()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        val settings = AlarmStore.loadSettings(this)
        // Ringing screen is always a dark, calm surface (like iOS lock screen),
        // so system bar icons stay light regardless of the in-app theme.
        val style = SystemBarStyle.dark(AndroidColor.TRANSPARENT)
        enableEdgeToEdge(statusBarStyle = style, navigationBarStyle = style)
        super.onCreate(savedInstanceState)

        WindowCompat.getInsetsController(window, window.decorView).apply {
            isAppearanceLightStatusBars = false
            isAppearanceLightNavigationBars = false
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
        // Fixed primary snooze: always 5 minutes, whatever any extra or
        // saved setting says. 10/20/30 are secondary on-screen choices only.
        val primarySnooze = AlarmRingingService.FIXED_SNOOZE_MINUTES
        val ringDuration = intent.getIntExtra(AlarmScheduler.EXTRA_RING_DURATION, settings.ringDurationMinutes)
        val vibrate = intent.getBooleanExtra(AlarmScheduler.EXTRA_VIBRATE, true)
        // Safe defaults if the extras are absent (older intents / test rings).
        val snoozeCount = intent.getIntExtra("snoozeCount", 0).coerceAtLeast(0)
        val maxSnoozeCount = intent.getIntExtra("maxSnoozeCount", settings.maxSnoozeCount)
        val snoozesLeft = maxSnoozeCount - snoozeCount

        // One action per ringing screen: a fast double tap (or volume key
        // plus tap) must not snooze/dismiss a second, queued alarm.
        var actionSent = false
        fun triggerServiceAction(serviceAction: String, snoozeMinutes: Int = primarySnooze) {
            if (actionSent) return
            actionSent = true
            startService(
                Intent(this, AlarmRingingService::class.java).apply {
                    action = serviceAction
                    putExtra(AlarmScheduler.EXTRA_ALARM_ID, alarmId)
                    putExtra(AlarmScheduler.EXTRA_ALARM_LABEL, label)
                    putExtra(AlarmScheduler.EXTRA_SNOOZE_MINUTES, snoozeMinutes)
                    putExtra(AlarmScheduler.EXTRA_RING_DURATION, ringDuration)
                    putExtra(AlarmScheduler.EXTRA_VIBRATE, vibrate)
                    putExtra("snoozeCount", snoozeCount)
                    putExtra("maxSnoozeCount", maxSnoozeCount)
                }
            )
            finish()
        }

        // Volume keys snooze 5 minutes; at the snooze limit they are only
        // consumed (see dispatchKeyEvent) and the alarm keeps ringing.
        onVolumeKeySnooze = if (snoozesLeft > 0) {
            { triggerServiceAction(AlarmRingingService.ACTION_SNOOZE, primarySnooze) }
        } else {
            null
        }

        setContent {
            val systemDark = isSystemInDarkTheme()
            val darkTheme = when (settings.appearanceMode) {
                "LIGHT" -> false
                "DARK" -> true
                // Legacy installs only had darkTheme; honour it until the
                // user picks an appearance explicitly in Settings.
                else -> if (settings.darkTheme) true else systemDark
            }
            GlassAlarmTheme(darkTheme = darkTheme) {
                val colors = LocalAppleColors.current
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
                            .background(
                                Brush.verticalGradient(
                                    listOf(Color(0xFF1C1C1E), Color.Black)
                                )
                            )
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
                                                listOf(colors.accent.copy(alpha = 0.28f), Color.Transparent)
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
                                    Icon(GlassIcons.Bell, contentDescription = null, tint = Color.White, modifier = Modifier.size(36.dp))
                                }
                            }
                            Spacer(modifier = Modifier.height(30.dp))
                            Text(
                                text = timeText,
                                color = Color.White,
                                fontSize = 64.sp,
                                fontWeight = FontWeight.Light,
                                letterSpacing = (-1.6).sp,
                                style = TextStyle(fontFeatureSettings = "tnum")
                            )
                            Spacer(modifier = Modifier.height(8.dp))
                            Text(text = label, color = Color.White.copy(alpha = 0.60f), fontSize = 17.sp, fontWeight = FontWeight.Medium)
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                text = formatBengaliDateBn(),
                                color = Color.White.copy(alpha = 0.45f),
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Medium
                            )
                        }

                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(16.dp)
                        ) {
                            if (snoozesLeft > 0) {
                                // Translucent grey snooze button on the dark ringing surface
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(58.dp)
                                        .clip(RoundedCornerShape(20.dp))
                                        .background(Color.White.copy(alpha = 0.14f))
                                        .border(
                                            0.5.dp,
                                            Color.White.copy(alpha = 0.18f),
                                            RoundedCornerShape(20.dp)
                                        )
                                        .applePressScale(glassBulge = true, onClick = {
                                            haptics.impactMedium()
                                            triggerServiceAction(AlarmRingingService.ACTION_SNOOZE)
                                        })
                                        .semantics(mergeDescendants = true) {
                                            role = Role.Button
                                            contentDescription =
                                                "স্নুজ করুন, ${AlarmFormatters.formatSnoozeActionLabel(primarySnooze)}"
                                        },
                                    horizontalArrangement = Arrangement.Center,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(GlassIcons.SnoozeClock, contentDescription = null, tint = Color.White, modifier = Modifier.size(22.dp))
                                    Spacer(modifier = Modifier.size(10.dp))
                                    Text(
                                        text = AlarmFormatters.formatSnoozeActionLabel(primarySnooze),
                                        color = Color.White,
                                        fontSize = 17.sp,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                }
                                // Secondary, quieter snooze choices: 10 / 20 / 30 minutes
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                    listOf(10, 20, 30).forEach { minutes ->
                                        Row(
                                            modifier = Modifier
                                                .weight(1f)
                                                .heightIn(min = 44.dp)
                                                .clip(RoundedCornerShape(999.dp))
                                                .background(Color.White.copy(alpha = 0.08f))
                                                .border(
                                                    0.5.dp,
                                                    Color.White.copy(alpha = 0.14f),
                                                    RoundedCornerShape(999.dp)
                                                )
                                                .applePressScale(glassBulge = true, onClick = {
                                                    haptics.impactMedium()
                                                    triggerServiceAction(
                                                        AlarmRingingService.ACTION_SNOOZE,
                                                        minutes
                                                    )
                                                })
                                                .semantics(mergeDescendants = true) {
                                                    role = Role.Button
                                                    contentDescription =
                                                        "${AlarmFormatters.formatMinutesBn(minutes)} স্নুজ করুন"
                                                }
                                                .padding(horizontal = 16.dp, vertical = 12.dp),
                                            horizontalArrangement = Arrangement.Center,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Text(
                                                text = AlarmFormatters.formatMinutesBn(minutes),
                                                color = Color.White.copy(alpha = 0.85f),
                                                fontSize = 15.sp,
                                                fontWeight = FontWeight.Medium
                                            )
                                        }
                                    }
                                }
                                Text(
                                    text = "আর ${AlarmFormatters.toBengaliNumber(snoozesLeft)} বার স্নুজ করা যাবে",
                                    color = Color.White.copy(alpha = 0.55f),
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Medium
                                )
                            } else {
                                Text(
                                    text = "স্নুজের সীমা শেষ — এবার উঠে পড়ুন",
                                    color = Color.White.copy(alpha = 0.70f),
                                    fontSize = 15.sp,
                                    fontWeight = FontWeight.Medium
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
                .shadow(12.dp, RoundedCornerShape(20.dp), ambientColor = colors.accent.copy(alpha = 0.24f))
                .clip(RoundedCornerShape(20.dp))
                .background(
                    Brush.horizontalGradient(
                        listOf(
                            colors.accent.copy(alpha = 0.18f),
                            colors.accent.copy(alpha = 0.30f)
                        )
                    )
                )
                .border(0.5.dp, colors.accent.copy(alpha = 0.35f), RoundedCornerShape(20.dp))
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
                color = Color.White.copy(alpha = (textAlpha * (1f - progress * 1.4f)).coerceIn(0f, 1f)),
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
            color = Color.White.copy(alpha = 0.55f),
            fontSize = 12.sp,
            fontWeight = FontWeight.Medium,
            modifier = Modifier
                .heightIn(min = 44.dp)
                .clip(CircleShape)
                .clickable(onClick = onDismissed)
                .semantics(mergeDescendants = true) {
                    role = Role.Button
                    contentDescription = "ট্যাপ করে অ্যালার্ম বন্ধ করুন"
                }
                .padding(horizontal = 12.dp, vertical = 12.dp)
        )
    }
}
