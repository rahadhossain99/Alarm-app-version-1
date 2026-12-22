package com.rahat.glassalarm.motion

import android.content.Context
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.view.HapticFeedbackConstants
import android.view.View
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.SpringSpec
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.spring
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.PressInteraction
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.Velocity
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.abs

fun <T> iosSpring(duration: Float = 0.42f, bounce: Float = 0.0f): SpringSpec<T> {
    val safeDuration = if (duration.isFinite() && duration > 0f) duration.coerceAtLeast(0.01f) else 0.42f
    val omega = (2.0 * PI) / safeDuration.toDouble()
    val stiffness = (omega * omega).toFloat().coerceAtLeast(50f)
    val damping = (1f - bounce).coerceIn(0.2f, 1.5f)
    return spring(dampingRatio = damping, stiffness = stiffness)
}

object AppleMotion {
    fun <T> tabSlide(): SpringSpec<T> = spring(dampingRatio = 0.82f, stiffness = 380f)
    fun <T> tabFadeScale(): SpringSpec<T> = spring(dampingRatio = 0.90f, stiffness = 420f)
    fun <T> puckSnap(): SpringSpec<T> = spring(dampingRatio = 0.78f, stiffness = 420f)
    fun <T> puckDeform(): SpringSpec<T> = spring(dampingRatio = 0.62f, stiffness = 280f)
    fun <T> puckDeformY(): SpringSpec<T> = spring(dampingRatio = 0.70f, stiffness = 260f)
    fun <T> sliderThumb(): SpringSpec<T> = spring(dampingRatio = 0.80f, stiffness = 700f)
    fun <T> togglePill(): SpringSpec<T> = spring(dampingRatio = 0.80f, stiffness = 620f)
    fun <T> checkmarkPop(): SpringSpec<T> = spring(dampingRatio = 0.76f, stiffness = 520f)
    fun <T> cardPress(): SpringSpec<T> = spring(dampingRatio = 0.80f, stiffness = 560f)
    fun <T> cardGlow(): SpringSpec<T> = spring(dampingRatio = 0.80f, stiffness = 340f)
    fun <T> cardReorder(): SpringSpec<T> = spring(dampingRatio = 0.72f, stiffness = 360f)
    fun <T> smooth(duration: Float = 0.42f, bounce: Float = 0.0f): SpringSpec<T> = iosSpring(duration, bounce)
    fun <T> snappy(duration: Float = 0.30f, bounce: Float = 0.14f): SpringSpec<T> = iosSpring(duration, bounce)
    fun <T> bouncy(duration: Float = 0.40f, bounce: Float = 0.26f): SpringSpec<T> = iosSpring(duration, bounce)
    fun <T> interactive(duration: Float = 0.18f, bounce: Float = 0.04f): SpringSpec<T> = iosSpring(duration, bounce)
}

fun Modifier.applePressScale(
    pressedScale: Float = 0.962f,
    glassBulge: Boolean = false,
    enabled: Boolean = true,
    interactionSource: MutableInteractionSource? = null,
    onClick: (() -> Unit)? = null
): Modifier = composed {
    val resolvedSource = interactionSource ?: remember { MutableInteractionSource() }
    val scale = remember { Animatable(1f) }
    var isPressed by remember { mutableStateOf(false) }

    LaunchedEffect(resolvedSource, enabled) {
        if (!enabled) {
            isPressed = false
            return@LaunchedEffect
        }
        try {
            resolvedSource.interactions.collect { interaction ->
                when (interaction) {
                    is PressInteraction.Press -> isPressed = true
                    is PressInteraction.Release, is PressInteraction.Cancel -> isPressed = false
                }
            }
        } catch (ce: CancellationException) {
            throw ce
        }
    }

    LaunchedEffect(isPressed, pressedScale, enabled) {
        val target = if (enabled && isPressed) pressedScale else 1f
        val spec: SpringSpec<Float> = when {
            isPressed -> AppleMotion.interactive()
            glassBulge -> AppleMotion.cardPress()
            else -> AppleMotion.snappy()
        }
        scale.animateTo(target, animationSpec = spec)
    }

    val clickMod = if (onClick != null) {
        Modifier.clickable(
            interactionSource = resolvedSource,
            indication = null,
            enabled = enabled,
            onClick = onClick
        )
    } else Modifier

    this.then(clickMod).graphicsLayer {
        if (size.width <= 0f || size.height <= 0f) return@graphicsLayer
        scaleX = scale.value
        scaleY = scale.value
    }
}

private class SpringJobHolder {
    var job: Job? = null
}

/**
 * Silky 120fps zero-coroutine iOS UIScrollView rubber-band container:
 * - Zero coroutine launches during active drag (pure mutableFloatStateOf updated synchronously)
 * - onPreScroll unwinds rubber band cleanly BEFORE scrolling inner LazyColumn
 * - graphicsLayer lambda reads visualOffsetPx in Draw phase ONLY (skips Composition & Layout)
 */
@Composable
fun AppleRubberBandContainer(
    modifier: Modifier = Modifier,
    resistance: Float = 0.55f,
    content: @Composable BoxScope.() -> Unit
) {
    val scope = rememberCoroutineScope()
    val springHolder = remember { SpringJobHolder() }
    var rawOverscroll by remember { mutableFloatStateOf(0f) }
    var visualOffsetPx by remember { mutableFloatStateOf(0f) }
    var viewportHeight by remember { mutableFloatStateOf(420f) }

    fun damp(raw: Float): Float {
        if (raw == 0f || viewportHeight <= 0f) return 0f
        val absRaw = abs(raw)
        val damped = (1f - 1f / (absRaw * resistance / viewportHeight + 1f)) * viewportHeight
        return if (raw > 0f) damped else -damped
    }

    fun applyRaw(newRaw: Float) {
        rawOverscroll = newRaw
        visualOffsetPx = damp(newRaw)
    }

    fun cancelSpring() {
        springHolder.job?.cancel()
        springHolder.job = null
    }

    fun launchSpringBack(initialVelocity: Float) {
        if (visualOffsetPx == 0f && rawOverscroll == 0f) return
        cancelSpring()
        val start = visualOffsetPx
        springHolder.job = scope.launch {
            animate(
                initialValue = start,
                targetValue = 0f,
                initialVelocity = initialVelocity,
                animationSpec = spring(
                    dampingRatio = 0.85f,
                    stiffness = 380f,
                    visibilityThreshold = 0.5f
                )
            ) { value, _ ->
                visualOffsetPx = value
                rawOverscroll = 0f
            }
            rawOverscroll = 0f
            visualOffsetPx = 0f
            springHolder.job = null
        }
    }

    val connection = remember(resistance) {
        object : NestedScrollConnection {
            override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                if (source != NestedScrollSource.UserInput) return Offset.Zero
                val dy = available.y
                if (dy == 0f) return Offset.Zero
                if (rawOverscroll > 0f && dy < 0f) {
                    cancelSpring()
                    val consumed = dy.coerceAtLeast(-rawOverscroll)
                    applyRaw(rawOverscroll + consumed)
                    return Offset(0f, consumed)
                }
                if (rawOverscroll < 0f && dy > 0f) {
                    cancelSpring()
                    val consumed = dy.coerceAtMost(-rawOverscroll)
                    applyRaw(rawOverscroll + consumed)
                    return Offset(0f, consumed)
                }
                return Offset.Zero
            }

            override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset {
                if (source != NestedScrollSource.UserInput) return Offset.Zero
                val dy = available.y
                if (dy == 0f) return Offset.Zero
                cancelSpring()
                applyRaw(rawOverscroll + dy)
                return Offset(0f, dy)
            }

            override suspend fun onPreFling(available: Velocity): Velocity {
                if (visualOffsetPx != 0f || rawOverscroll != 0f) {
                    launchSpringBack(available.y * 0.22f)
                    return available
                }
                return Velocity.Zero
            }

            override suspend fun onPostFling(consumed: Velocity, available: Velocity): Velocity {
                if (visualOffsetPx != 0f || rawOverscroll != 0f) {
                    launchSpringBack(available.y * 0.18f)
                }
                return Velocity.Zero
            }
        }
    }

    Box(
        modifier = modifier
            .onSizeChanged { viewportHeight = it.height.toFloat().coerceAtLeast(1f) }
            .nestedScroll(connection)
            .graphicsLayer { translationY = visualOffsetPx },
        content = content
    )
}

@Stable
class AppleHaptics(
    private val view: View,
    context: Context,
    enabled: Boolean = true
) {
    var enabled: Boolean by mutableStateOf(enabled)
    private val vibrator: Vibrator? = runCatching {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            context.getSystemService(VibratorManager::class.java)?.defaultVibrator
        } else {
            @Suppress("DEPRECATION")
            context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
        }
    }.getOrNull()

    fun tick() {
        if (!enabled) return
        if (tryPrimitive(VibrationEffect.Composition.PRIMITIVE_TICK, 0.42f)) return
        val c = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            HapticFeedbackConstants.SEGMENT_FREQUENT_TICK
        } else HapticFeedbackConstants.CLOCK_TICK
        view.performHapticFeedback(c)
    }

    fun impactMedium() {
        if (!enabled) return
        if (tryPrimitive(VibrationEffect.Composition.PRIMITIVE_CLICK, 0.72f)) return
        view.performHapticFeedback(HapticFeedbackConstants.CONTEXT_CLICK)
    }

    fun confirm() {
        if (!enabled) return
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            view.performHapticFeedback(HapticFeedbackConstants.CONFIRM)
        } else view.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY)
    }

    private fun tryPrimitive(primitiveId: Int, scale: Float): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) return false
        val vib = vibrator ?: return false
        if (!vib.hasVibrator()) return false
        return runCatching {
            if (!vib.areAllPrimitivesSupported(primitiveId)) return false
            vib.vibrate(VibrationEffect.startComposition().addPrimitive(primitiveId, scale).compose())
            true
        }.getOrDefault(false)
    }
}

val LocalAppleHaptics = staticCompositionLocalOf<AppleHaptics> {
    error("LocalAppleHaptics not provided")
}

@Composable
fun rememberAppleHaptics(enabled: Boolean = true): AppleHaptics {
    val view = LocalView.current
    val context = LocalContext.current
    return remember(view, context) { AppleHaptics(view, context, enabled) }.also {
        it.enabled = enabled
    }
}
