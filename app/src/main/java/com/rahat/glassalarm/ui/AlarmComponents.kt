package com.rahat.glassalarm.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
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
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.rahat.glassalarm.data.AlarmTab
import com.rahat.glassalarm.motion.AppleMotion
import com.rahat.glassalarm.motion.LocalAppleHaptics
import com.rahat.glassalarm.motion.applePressScale
import com.rahat.glassalarm.optics.LayerBackdropState
import com.rahat.glassalarm.optics.LocalAppleColors
import com.rahat.glassalarm.optics.LocalAppleGlassConfig
import com.rahat.glassalarm.optics.appleLiquidGlass

/**
 * Accessible Apple-style spring toggle switch with a crisp custom SVG checkmark inside the thumb.
 */
@Composable
fun AppleCheckToggle(
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = LocalAppleColors.current
    val haptics = LocalAppleHaptics.current
    val trackColor by animateColorAsState(
        targetValue = if (checked) colors.accent else if (colors.isLight) Color(0xFFE5E7EB) else Color(0xFF39393D),
        animationSpec = AppleMotion.smooth<Color>(),
        label = "toggleTrack"
    )
    val thumbOffset by animateDpAsState(
        targetValue = if (checked) 22.dp else 0.dp,
        animationSpec = AppleMotion.snappy<Dp>(duration = 0.28f, bounce = 0.18f),
        label = "toggleThumb"
    )

    Box(
        modifier = modifier
            .size(width = 54.dp, height = 32.dp)
            .clip(CircleShape)
            .background(trackColor)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null
            ) {
                haptics.tick()
                onCheckedChange(!checked)
            }
            .padding(3.dp)
    ) {
        Box(
            modifier = Modifier
                .offset(x = thumbOffset)
                .size(26.dp)
                .shadow(3.dp, CircleShape)
                .clip(CircleShape)
                .background(Color.White),
            contentAlignment = Alignment.Center
        ) {
            if (checked) {
                Icon(
                    imageVector = GlassIcons.Check,
                    contentDescription = null,
                    tint = colors.accent,
                    modifier = Modifier.size(14.dp)
                )
            }
        }
    }
}

/**
 * Floating Liquid Glass 3-tab bottom bar with spring sliding puck matching GlassChat aesthetic.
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
    val haptics = LocalAppleHaptics.current
    val tabs = AlarmTab.entries
    val selectedIndex = tabs.indexOf(selectedTab).coerceAtLeast(0)

    BoxWithConstraints(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 24.dp)
            .height(58.dp)
            .shadow(
                elevation = 12.dp,
                shape = CircleShape,
                ambientColor = Color(0x1C000000),
                spotColor = Color(0x14000000)
            )
            .appleLiquidGlass(
                backdrop = backdrop,
                config = glassConfig,
                shape = CircleShape
            )
            .padding(horizontal = 6.dp)
    ) {
        val tabWidth = maxWidth / tabs.size.toFloat()
        val puckWidth = (tabWidth - 8.dp).coerceAtLeast(56.dp)
        val targetOffset = tabWidth * selectedIndex + (tabWidth - puckWidth) / 2f
        val puckOffset by animateDpAsState(
            targetValue = targetOffset,
            animationSpec = AppleMotion.snappy<Dp>(duration = 0.28f, bounce = 0.16f),
            label = "alarmNavPuck"
        )

        Box(
            modifier = Modifier
                .offset(x = puckOffset)
                .align(Alignment.CenterStart)
                .width(puckWidth)
                .height(44.dp)
                .clip(CircleShape)
                .background(if (colors.isLight) colors.mintSurface else colors.puck)
        )

        Row(modifier = Modifier.fillMaxSize(), verticalAlignment = Alignment.CenterVertically) {
            tabs.forEach { tab ->
                val active = tab == selectedTab
                val tint = if (active) colors.accent else colors.secondary
                val vector = when (tab) {
                    AlarmTab.ALARMS -> GlassIcons.AlarmClock
                    AlarmTab.SOUNDS -> GlassIcons.MusicTone
                    AlarmTab.SETTINGS -> GlassIcons.SettingsGear
                }
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .applePressScale(glassBulge = true, onClick = {
                            haptics.tick()
                            onSelectTab(tab)
                        }),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = vector,
                        contentDescription = tab.labelBn,
                        tint = tint,
                        modifier = Modifier.size(23.dp)
                    )
                }
            }
        }
    }
}
