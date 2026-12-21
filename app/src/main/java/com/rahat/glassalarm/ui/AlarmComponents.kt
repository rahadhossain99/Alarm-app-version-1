package com.rahat.glassalarm.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitHorizontalTouchSlopOrCancellation
import androidx.compose.foundation.gestures.horizontalDrag
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.ui.unit.sp
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.material3.Text
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import com.rahat.glassalarm.data.AlarmFormatters
import com.rahat.glassalarm.data.AlarmItem
import com.rahat.glassalarm.data.AlarmTab
import com.rahat.glassalarm.motion.AppleMotion
import com.rahat.glassalarm.motion.LocalAppleHaptics
import com.rahat.glassalarm.optics.LayerBackdropState
import com.rahat.glassalarm.optics.LocalAppleColors
import com.rahat.glassalarm.optics.LocalAppleGlassConfig
import com.rahat.glassalarm.optics.appleLiquidGlass
import kotlinx.coroutines.launch
import java.util.Calendar
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * Juicy iOS 26 spring toggle with elastic pill stretch while pressed, drag-to-toggle,
 * and bouncing SVG checkmark scale-in.
 */
@Composable
fun AppleCheckToggle(
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    contentDescription: String? = null
) {
    val colors = LocalAppleColors.current
    val haptics = LocalAppleHaptics.current
    var isPressed by remember { mutableStateOf(false) }

    val trackColor by animateColorAsState(
        targetValue = if (checked) {
            if (colors.isLight) Color(0xFF34C759) else Color(0xFF30D158)
        } else if (colors.isLight) Color(0xFFE9E9EB) else Color(0xFF39393D),
        animationSpec = AppleMotion.cardGlow(),
        label = "toggleTrack"
    )
    val thumbWidth by animateDpAsState(
        targetValue = if (isPressed) 32.dp else 26.dp,
        animationSpec = AppleMotion.togglePill(),
        label = "thumbWidth"
    )
    val thumbOffset by animateDpAsState(
        targetValue = when {
            checked && isPressed -> 16.dp
            checked -> 22.dp
            else -> 0.dp
        },
        animationSpec = AppleMotion.togglePill(),
        label = "toggleThumb"
    )
    val checkScale by animateFloatAsState(
        targetValue = if (checked) 1f else 0.35f,
        animationSpec = AppleMotion.checkmarkPop(),
        label = "checkScale"
    )
    val checkAlpha by animateFloatAsState(
        targetValue = if (checked) 1f else 0f,
        animationSpec = tween(120),
        label = "checkAlpha"
    )
    val checkRotation by animateFloatAsState(
        targetValue = if (checked) 0f else -28f,
        animationSpec = AppleMotion.checkmarkPop(),
        label = "checkRot"
    )

    // 44dp tall touch target; the visible track stays 54x32 centered inside.
    Box(
        modifier = modifier
            .size(width = 54.dp, height = 44.dp)
            .semantics(mergeDescendants = true) {
                role = Role.Switch
                stateDescription = if (checked) "চালু" else "বন্ধ"
                if (contentDescription != null) {
                    this.contentDescription = contentDescription
                }
                onClick(label = if (checked) "বন্ধ করুন" else "চালু করুন") {
                    onCheckedChange(!checked)
                    true
                }
            }
            .pointerInput(checked) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    isPressed = true
                    var flippedByDrag = false
                    while (true) {
                        val event = awaitPointerEvent()
                        val change = event.changes.firstOrNull { it.id == down.id } ?: break
                        if (!change.pressed) {
                            isPressed = false
                            if (!flippedByDrag) {
                                haptics.tick()
                                onCheckedChange(!checked)
                            }
                            break
                        }
                        val dx = change.position.x - down.position.x
                        if (!flippedByDrag && abs(dx) > size.width * 0.28f) {
                            val target = dx > 0f
                            if (target != checked) {
                                flippedByDrag = true
                                haptics.tick()
                                onCheckedChange(target)
                            }
                        }
                    }
                }
            },
        contentAlignment = Alignment.Center
    ) {
        Box(
            modifier = Modifier
                .size(width = 54.dp, height = 32.dp)
                .clip(CircleShape)
                .background(trackColor)
                .padding(3.dp)
        ) {
        Box(
            modifier = Modifier
                .offset(x = thumbOffset)
                .width(thumbWidth)
                .height(26.dp)
                .shadow(4.dp, CircleShape, ambientColor = Color(0x28000000), spotColor = Color(0x18000000))
                .clip(CircleShape)
                .background(Color.White),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = GlassIcons.Check,
                contentDescription = null,
                tint = if (colors.isLight) Color(0xFF34C759) else Color(0xFF30D158),
                modifier = Modifier
                    .size(14.dp)
                    .graphicsLayer {
                        scaleX = checkScale
                        scaleY = checkScale
                        alpha = checkAlpha
                        rotationZ = checkRotation
                    }
            )
        }
        }
    }
}

/**
 * Custom iOS Glass Slider — orange accent track, ZERO Material 3 lavender/purple leakage!
 * Smooth expanding white glass capsule thumb on drag + integer-step haptic ticks.
 */
@Composable
fun GlassEmeraldSlider(
    value: Float,
    valueRange: ClosedFloatingPointRange<Float>,
    onValueChange: (Float) -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = LocalAppleColors.current
    var isDragging by remember { mutableStateOf(false) }
    var lastStep by remember { mutableIntStateOf(value.roundToInt()) }

    val span = (valueRange.endInclusive - valueRange.start).coerceAtLeast(0.001f)
    val rawFraction = ((value - valueRange.start) / span).coerceIn(0f, 1f)
    val displayFraction by animateFloatAsState(
        targetValue = rawFraction,
        animationSpec = if (isDragging) spring(dampingRatio = 0.85f, stiffness = 1400f) else AppleMotion.sliderThumb(),
        label = "sliderFrac"
    )
    val trackHeight by animateDpAsState(
        targetValue = if (isDragging) 11.dp else 8.dp,
        animationSpec = AppleMotion.sliderThumb(),
        label = "sliderTrackH"
    )
    val thumbWidth by animateDpAsState(
        targetValue = if (isDragging) 28.dp else 22.dp,
        animationSpec = AppleMotion.sliderThumb(),
        label = "sliderThumbW"
    )
    val thumbHeight by animateDpAsState(
        targetValue = if (isDragging) 24.dp else 22.dp,
        animationSpec = AppleMotion.sliderThumb(),
        label = "sliderThumbH"
    )

    BoxWithConstraints(
        modifier = modifier
            .fillMaxWidth()
            .height(54.dp)
            .pointerInput(valueRange) {
                val thumbPxHalf = 11.dp.toPx()
                fun updateAt(x: Float) {
                    val usable = (size.width.toFloat() - thumbPxHalf * 2f).coerceAtLeast(1f)
                    val frac = ((x - thumbPxHalf) / usable).coerceIn(0f, 1f)
                    val mapped = valueRange.start + frac * span
                    val step = mapped.roundToInt()
                    if (step != lastStep) {
                        lastStep = step
                    }
                    onValueChange(mapped)
                }
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    val dragStart = awaitHorizontalTouchSlopOrCancellation(down.id) { change, _ ->
                        change.consume()
                        isDragging = true
                        updateAt(change.position.x)
                    }
                    if (dragStart != null) {
                        horizontalDrag(dragStart.id) { change ->
                            change.consume()
                            updateAt(change.position.x)
                        }
                        isDragging = false
                    } else {
                        // Quick tap without vertical scroll
                        updateAt(down.position.x)
                    }
                }
            },
        contentAlignment = Alignment.CenterStart
    ) {
        val density = LocalDensity.current
        val trackHeightPx = with(density) { trackHeight.toPx() }
        val thumbWPx = with(density) { thumbWidth.toPx() }
        val totalWPx = with(density) { maxWidth.toPx() }
        val thumbCenterX = (displayFraction * (totalWPx - thumbWPx)).coerceIn(0f, (totalWPx - thumbWPx).coerceAtLeast(0f))

        // Inactive neutral track + active orange accent track
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(trackHeight)
                .clip(CircleShape)
                .background(colors.sliderInactiveTrack)
                .drawBehind {
                    val fillW = (size.width * displayFraction).coerceIn(0f, size.width)
                    if (fillW > 1f) {
                        drawRoundRect(
                            color = colors.accent,
                            topLeft = Offset.Zero,
                            size = Size(fillW, size.height),
                            cornerRadius = CornerRadius(trackHeightPx / 2f)
                        )
                    }
                }
        )

        // Tactile White Glass Capsule Thumb
        Box(
            modifier = Modifier
                .offset { IntOffset(thumbCenterX.roundToInt(), 0) }
                .size(width = thumbWidth, height = thumbHeight)
                .shadow(
                    elevation = if (isDragging) 10.dp else 5.dp,
                    shape = CircleShape,
                    ambientColor = colors.accent.copy(alpha = 0.25f),
                    spotColor = Color(0x28000000)
                )
                .clip(CircleShape)
                .background(Color.White)
                .border(
                    width = if (isDragging) 1.6.dp else 1.1.dp,
                    color = colors.accent.copy(alpha = if (isDragging) 0.85f else 0.35f),
                    shape = CircleShape
                )
        )
    }
}

/**
 * Floating iOS 26 Liquid Glass Bottom Tab Bar with:
 * - True draggable & tappable Liquid Glass active puck (awaitEachGesture + VelocityTracker)
 * - Press-bulge inflation & velocity-coupled elastic squash/stretch
 * - Rubber-band edge resistance + fling velocity projection handoff
 * - Lifted translucent glass sheen & bright specular rim while dragging
 */
@Composable
fun FloatingGlassBottomBar(
    selectedTab: AlarmTab,
    backdrop: LayerBackdropState,
    onSelectTab: (AlarmTab) -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = LocalAppleColors.current
    val glassConfig = LocalAppleGlassConfig.current
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current

    val tabs = AlarmTab.entries
    val selectedIndex = tabs.indexOf(selectedTab).coerceAtLeast(0)
    val barHeight = 66.dp
    val sidePad = 6.dp
    val sidePadPx = with(density) { sidePad.toPx() }

    BoxWithConstraints(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp)
            .height(barHeight)
            .appleLiquidGlass(
                backdrop = backdrop,
                config = glassConfig,
                cornerRadius = barHeight / 2f,
                blurRadiusOverride = glassConfig.blurRadiusDp.dp.coerceAtLeast(16.dp),
                shadowElevation = 16.dp
            )
    ) {
        val totalWidthPx = with(density) { maxWidth.toPx() }.coerceAtLeast(1f)
        val innerWidthPx = (totalWidthPx - sidePadPx * 2f).coerceAtLeast(1f)
        val tabWidthPx = innerWidthPx / tabs.size.toFloat()
        val puckWidthDp = with(density) { (tabWidthPx - 6.dp.toPx()).coerceAtLeast(52f).toDp() }
        val maxOffsetPx = (tabs.lastIndex * tabWidthPx).coerceAtLeast(0f)

        val puckOffsetPx = remember { Animatable(selectedIndex * tabWidthPx) }
        val puckScaleX = remember { Animatable(1f) }
        val puckScaleY = remember { Animatable(1f) }
        var isDraggingOrPressed by remember { mutableStateOf(false) }
        var lastHapticTab by remember { mutableIntStateOf(selectedIndex) }
        var activeLift by remember { mutableFloatStateOf(0f) }

        val liftProgress by animateFloatAsState(
            targetValue = if (isDraggingOrPressed) 1f else 0f,
            animationSpec = AppleMotion.puckDeform(),
            label = "puckLift"
        )
        activeLift = liftProgress

        var lastTabWidthPx by remember { mutableFloatStateOf(tabWidthPx) }
        LaunchedEffect(selectedIndex, tabWidthPx, isDraggingOrPressed) {
            if (isDraggingOrPressed) return@LaunchedEffect
            if (lastTabWidthPx != tabWidthPx) {
                lastTabWidthPx = tabWidthPx
                puckOffsetPx.snapTo(selectedIndex * tabWidthPx)
            } else {
                puckOffsetPx.animateTo(selectedIndex * tabWidthPx, AppleMotion.puckSnap())
            }
            lastHapticTab = selectedIndex
        }

        // Gesture Host: supports BOTH crisp tap AND continuous liquid drag with fling momentum
        Box(
            modifier = Modifier
                .fillMaxSize()
                .pointerInput(tabs.size, tabWidthPx) {
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        val tracker = VelocityTracker().apply { addPosition(down.uptimeMillis, down.position) }
                        isDraggingOrPressed = true

                        scope.launch {
                            puckScaleX.animateTo(1.08f, AppleMotion.puckDeform())
                            puckScaleY.animateTo(1.16f, AppleMotion.puckDeform())
                        }

                        var isDragging = false
                        val dragStart = awaitHorizontalTouchSlopOrCancellation(down.id) { change, over ->
                            change.consume()
                            isDragging = true
                            val next = (puckOffsetPx.value + over).coerceIn(-tabWidthPx * 0.18f, maxOffsetPx + tabWidthPx * 0.18f)
                            scope.launch { puckOffsetPx.snapTo(next) }
                            tracker.addPosition(change.uptimeMillis, change.position)
                        }

                        if (dragStart != null && isDragging) {
                            horizontalDrag(dragStart.id) { change ->
                                val dx = change.positionChange().x
                                change.consume()
                                tracker.addPosition(change.uptimeMillis, change.position)

                                val raw = puckOffsetPx.value + dx
                                val next = when {
                                    raw < 0f -> raw * 0.25f
                                    raw > maxOffsetPx -> maxOffsetPx + (raw - maxOffsetPx) * 0.25f
                                    else -> raw
                                }
                                val speedRatio = (abs(dx) / 36f).coerceIn(0f, 1f)
                                scope.launch {
                                    puckOffsetPx.snapTo(next)
                                    puckScaleX.snapTo(1.10f + 0.16f * speedRatio)
                                    puckScaleY.snapTo(1.16f - 0.14f * speedRatio)
                                }

                                val nearest = (next / tabWidthPx).roundToInt().coerceIn(0, tabs.lastIndex)
                                if (nearest != lastHapticTab) {
                                    lastHapticTab = nearest
                                }
                            }

                            val vx = tracker.calculateVelocity().x
                            val projected = puckOffsetPx.value + vx * 0.11f
                            val targetIdx = (projected / tabWidthPx).roundToInt().coerceIn(0, tabs.lastIndex)
                            lastHapticTab = targetIdx
                            isDraggingOrPressed = false
                            onSelectTab(tabs[targetIdx])
                            scope.launch {
                                puckOffsetPx.animateTo(
                                    targetValue = targetIdx * tabWidthPx,
                                    animationSpec = AppleMotion.puckSnap(),
                                    initialVelocity = vx
                                )
                            }
                        } else {
                            val tappedIdx = ((down.position.x - sidePadPx) / tabWidthPx).toInt().coerceIn(0, tabs.lastIndex)
                            lastHapticTab = tappedIdx
                            isDraggingOrPressed = false
                            onSelectTab(tabs[tappedIdx])
                            scope.launch {
                                puckOffsetPx.animateTo(tappedIdx * tabWidthPx, AppleMotion.puckSnap())
                            }
                        }

                        scope.launch {
                            puckScaleX.animateTo(1f, AppleMotion.puckDeform())
                            puckScaleY.animateTo(1f, AppleMotion.puckDeform())
                        }
                    }
                }
        ) {
            // Draggable Liquid Glass Active Puck
            Box(
                modifier = Modifier
                    .align(Alignment.CenterStart)
                    .padding(start = sidePad + 3.dp)
                    .graphicsLayer {
                        translationX = puckOffsetPx.value
                        scaleX = puckScaleX.value
                        scaleY = puckScaleY.value
                    }
                    .width(puckWidthDp)
                    .height(54.dp)
                    .shadow(
                        elevation = (2f + 10f * activeLift).dp,
                        shape = CircleShape,
                        ambientColor = colors.accent.copy(alpha = 0.16f + 0.14f * activeLift),
                        spotColor = Color(0x1C000000)
                    )
                    .clip(CircleShape)
                    .drawBehind {
                        // Resting: soft orange-tint pill. Lifted/dragging: translucent glass lens with bright rim!
                        val restFill = colors.puck
                        val liftAlpha = 0.50f * activeLift
                        val baseAlpha = if (colors.isLight) 0.78f else 0.72f
                        drawRect(color = restFill.copy(alpha = (baseAlpha - 0.30f * activeLift).coerceIn(0.42f, 0.85f)))
                        if (activeLift > 0.02f) {
                            drawRect(
                                brush = Brush.verticalGradient(
                                    0.0f to Color.White.copy(alpha = 0.55f * activeLift),
                                    0.5f to colors.accent.copy(alpha = 0.08f * activeLift),
                                    1.0f to Color.White.copy(alpha = 0.30f * activeLift)
                                )
                            )
                        }
                        val rimStroke = 1.dp.toPx()
                        drawRoundRect(
                            brush = Brush.linearGradient(
                                listOf(
                                    Color.White.copy(alpha = 0.45f + 0.50f * activeLift),
                                    colors.accent.copy(alpha = 0.14f + 0.24f * activeLift),
                                    Color.White.copy(alpha = 0.35f + 0.45f * activeLift)
                                )
                            ),
                            topLeft = Offset(rimStroke / 2f, rimStroke / 2f),
                            size = Size(size.width - rimStroke, size.height - rimStroke),
                            cornerRadius = CornerRadius(size.height / 2f),
                            style = Stroke(width = rimStroke)
                        )
                    }
            )

            // Tab Icons Row
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = sidePad),
                verticalAlignment = Alignment.CenterVertically
            ) {
                tabs.forEachIndexed { idx, tab ->
                    val distance = abs((puckOffsetPx.value / tabWidthPx) - idx).coerceIn(0f, 1f)
                    val activeFactor = 1f - distance
                    val tint = if (activeFactor > 0.5f) colors.accentTextOnTint else colors.secondary
                    val iconScale = 1f + 0.10f * activeFactor
                    val vector = when (tab) {
                        AlarmTab.ALARMS -> GlassIcons.AlarmClock
                        AlarmTab.SOUNDS -> GlassIcons.MusicTone
                        AlarmTab.SETTINGS -> GlassIcons.SettingsGear
                    }
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight(),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(2.dp, Alignment.CenterVertically)
                    ) {
                        Icon(
                            imageVector = vector,
                            contentDescription = tab.labelBn,
                            tint = tint,
                            modifier = Modifier
                                .size(22.dp)
                                .graphicsLayer {
                                    scaleX = iconScale
                                    scaleY = iconScale
                                }
                        )
                        Text(
                            text = tab.labelBn,
                            maxLines = 1,
                            style = TextStyle(
                                color = tint,
                                fontSize = 10.sp,
                                lineHeight = 12.sp,
                                fontWeight = if (activeFactor > 0.5f) FontWeight.SemiBold else FontWeight.Medium,
                                platformStyle = PlatformTextStyle(includeFontPadding = false)
                            )
                        )
                    }
                }
            }
        }
    }
}

// ---------------------------------------------------------------------------
// Shared Bengali date/time helpers + skip-aware next-trigger calculation.
// Kept internal so MainActivity / AlarmRingActivity can reuse them.
// ---------------------------------------------------------------------------

private val BN_WEEKDAYS_FULL = mapOf(
    Calendar.SATURDAY to "শনিবার",
    Calendar.SUNDAY to "রবিবার",
    Calendar.MONDAY to "সোমবার",
    Calendar.TUESDAY to "মঙ্গলবার",
    Calendar.WEDNESDAY to "বুধবার",
    Calendar.THURSDAY to "বৃহস্পতিবার",
    Calendar.FRIDAY to "শুক্রবার"
)

private val BN_MONTHS = listOf(
    "জানুয়ারি", "ফেব্রুয়ারি", "মার্চ", "এপ্রিল", "মে", "জুন",
    "জুলাই", "আগস্ট", "সেপ্টেম্বর", "অক্টোবর", "নভেম্বর", "ডিসেম্বর"
)

/** True while a "skip next occurrence" is still in the future. */
internal fun isSkipActive(alarm: AlarmItem, nowMillis: Long = System.currentTimeMillis()): Boolean {
    val skip = alarm.skipNextTriggerMillis ?: return false
    return skip > nowMillis
}

/**
 * Next trigger that will actually ring, honouring skipNextTriggerMillis.
 * Safe whether or not AlarmFormatters.nextTriggerMillis is already skip-aware:
 * if it returns the skipped instant we step past it, otherwise we use it as-is.
 */
internal fun effectiveNextTriggerMillis(
    alarm: AlarmItem,
    nowMillis: Long = System.currentTimeMillis()
): Long {
    val next = AlarmFormatters.nextTriggerMillis(alarm, nowMillis)
    val skip = alarm.skipNextTriggerMillis ?: return next
    if (skip <= nowMillis) return next
    // Same minute as the skipped occurrence -> the ring after that one.
    return if (next / 60_000L == skip / 60_000L) {
        AlarmFormatters.nextTriggerMillis(alarm, skip + 60_000L)
    } else {
        next
    }
}

private fun bengaliPeriodWord(hour24: Int): String = when (hour24) {
    in 4..11 -> "সকাল"
    in 12..15 -> "দুপুর"
    in 16..17 -> "বিকেল"
    in 18..19 -> "সন্ধ্যা"
    else -> "রাত"
}

/** e.g. "সকাল ৬:৩০", "রাত ১০:০৫" — Bengali digits, no leading zero on the hour. */
internal fun formatBengaliClockBn(hour24: Int, minute: Int): String {
    val h12 = when (val h = hour24 % 12) {
        0 -> 12
        else -> h
    }
    val mm = minute.toString().padStart(2, '0')
    val hourBn = AlarmFormatters.toBengaliNumber(h12)
    val minuteBn = mm.map { ch ->
        if (ch in '0'..'9') AlarmFormatters.toBengaliNumber(ch - '0') else ch.toString()
    }.joinToString("")
    return "${bengaliPeriodWord(hour24)} $hourBn:$minuteBn"
}

/** e.g. "আজ রাত ১০:৩০", "আগামীকাল সকাল ৬:৩০", "শুক্রবার সকাল ৬:৩০". */
internal fun formatDayAndClockBn(
    triggerMillis: Long,
    nowMillis: Long = System.currentTimeMillis()
): String {
    val cal = Calendar.getInstance().apply { timeInMillis = triggerMillis }
    val nowCal = Calendar.getInstance().apply { timeInMillis = nowMillis }
    val tomorrowCal = (nowCal.clone() as Calendar).apply { add(Calendar.DAY_OF_YEAR, 1) }

    fun sameDay(a: Calendar, b: Calendar): Boolean =
        a.get(Calendar.YEAR) == b.get(Calendar.YEAR) &&
            a.get(Calendar.DAY_OF_YEAR) == b.get(Calendar.DAY_OF_YEAR)

    val dayWord = when {
        sameDay(cal, nowCal) -> "আজ"
        sameDay(cal, tomorrowCal) -> "আগামীকাল"
        else -> BN_WEEKDAYS_FULL[cal.get(Calendar.DAY_OF_WEEK)] ?: ""
    }
    val clock = formatBengaliClockBn(cal.get(Calendar.HOUR_OF_DAY), cal.get(Calendar.MINUTE))
    return if (dayWord.isEmpty()) clock else "$dayWord $clock"
}

/** e.g. "শুক্রবার, ২১ ডিসেম্বর" for the ringing screen. */
internal fun formatBengaliDateBn(millis: Long = System.currentTimeMillis()): String {
    val cal = Calendar.getInstance().apply { timeInMillis = millis }
    val weekday = BN_WEEKDAYS_FULL[cal.get(Calendar.DAY_OF_WEEK)] ?: ""
    val day = AlarmFormatters.toBengaliNumber(cal.get(Calendar.DAY_OF_MONTH))
    val month = BN_MONTHS.getOrElse(cal.get(Calendar.MONTH)) { "" }
    return "$weekday, $day $month"
}

/** Plain duration in Bengali digits, e.g. "৭ ঘণ্টা ২০ মিনিট", "২০ মিনিট", "১ মিনিটেরও কম". */
internal fun formatDurationUntilBn(
    targetMillis: Long,
    nowMillis: Long = System.currentTimeMillis()
): String {
    val diffMin = ((targetMillis - nowMillis).coerceAtLeast(0L) / 60_000L).toInt()
    if (diffMin <= 0) return "১ মিনিটেরও কম"
    val hours = diffMin / 60
    val mins = diffMin % 60
    return when {
        hours == 0 -> "${AlarmFormatters.toBengaliNumber(mins)} মিনিট"
        mins == 0 -> "${AlarmFormatters.toBengaliNumber(hours)} ঘণ্টা"
        else -> "${AlarmFormatters.toBengaliNumber(hours)} ঘণ্টা ${AlarmFormatters.toBengaliNumber(mins)} মিনিট"
    }
}
