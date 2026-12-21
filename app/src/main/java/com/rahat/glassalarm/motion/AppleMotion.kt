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

/**
 * Verified physics presets tuned for iOS 26 tactile feel.
 */
object AppleMotion {
    fun <T> tabSlide(): SpringSpec<T> = spring(dampingRatio = 0.82f, stiffness = 380f)
    fun <T> tabFadeScale(): SpringSpec<T> = spring(dampingRatio = 0.90f, stiffness = 420f)
    fun <T> puckSnap(): SpringSpec<T> = spring(dampingRatio = 0.62f, stiffness = 460f)
    fun <T> puckDeform(): SpringSpec<T> = spring(dampingRatio = 0.52f, stiffness = 650f)
    fun <T> sliderThumb(): SpringSpec<T> = spring(dampingRatio = 0.58f, stiffness = 700f)
    fun <T> togglePill(): SpringSpec<T> = spring(dampingRatio = 0.55f, stiffness = 620f)
    fun <T> checkmarkPop(): SpringSpec<T> = spring(dampingRatio = 0.48f, stiffness = 520f)
    fun <T> cardPress(): SpringSpec<T> = spring(dampingRatio = 0.50f, stiffness = 560f)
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

@Composable
fun AppleRubberBandContainer(
    modifier: Modifier = Modifier,
    resistance: Float = 0.55f,
    content: @Composable BoxScope.() -> Unit
) {
    val scope = rememberCoroutineScope()
    val visualOffset = remember { Animatable(0f) }
    var viewportHeight by remember { mutableFloatStateOf(0f) }

    val connection = remember(resistance) {
        object : NestedScrollConnection {
            override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset {
                if (source == NestedScrollSource.UserInput && available.y != 0f && viewportHeight > 0f) {
                    val x = visualOffset.value + available.y
                    val absX = abs(x)
                    val dampedMag = (absX * viewportHeight * resistance) / (viewportHeight + resistance * absX)
                    val damped = if (x < 0f) -dampedMag else dampedMag
                    scope.launch { visualOffset.snapTo(damped) }
                    return Offset(0f, available.y)
                }
                return Offset.Zero
            }

            override suspend fun onPostFling(consumed: Velocity, available: Velocity): Velocity {
                visualOffset.animateTo(0f, animationSpec = AppleMotion.puckSnap())
                return Velocity.Zero
            }
        }
    }

    Box(
        modifier = modifier
            .onSizeChanged { viewportHeight = it.height.toFloat().coerceAtLeast(1f) }
            .nestedScroll(connection)
            .graphicsLayer { translationY = visualOffset.value },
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
