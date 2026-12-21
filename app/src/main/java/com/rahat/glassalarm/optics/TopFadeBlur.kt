package com.rahat.glassalarm.optics

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.union
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

object GlassHeaderMetrics {
    val HeaderTopGap: Dp = 10.dp
    val PillHeight: Dp = 46.dp
    val ContentTopGap: Dp = 16.dp
    val BlurFadeTail: Dp = 28.dp
    val HorizontalMargin: Dp = 16.dp
    val BottomNavClearanceExtra: Dp = 108.dp
}

@Immutable
data class TopBarInsets(
    val statusBarTop: Dp,
    val headerBottom: Dp,
    val contentTopPadding: Dp,
    val topFadeHeight: Dp,
    val bottomNavPadding: Dp
)

@Composable
fun rememberGlassTopBarInsets(): TopBarInsets {
    val statusBarTop = WindowInsets.statusBars
        .union(WindowInsets.displayCutout)
        .asPaddingValues()
        .calculateTopPadding()
    val navBottom = WindowInsets.navigationBars
        .asPaddingValues()
        .calculateBottomPadding()

    val headerBottom = statusBarTop + GlassHeaderMetrics.HeaderTopGap + GlassHeaderMetrics.PillHeight
    return TopBarInsets(
        statusBarTop = statusBarTop,
        headerBottom = headerBottom,
        contentTopPadding = headerBottom + GlassHeaderMetrics.ContentTopGap,
        topFadeHeight = headerBottom + GlassHeaderMetrics.BlurFadeTail,
        bottomNavPadding = navBottom + GlassHeaderMetrics.BottomNavClearanceExtra
    )
}

/**
 * iOS-style top scrim: a plain background-colour gradient that fades content
 * out softly under the status bar and header pill. No blur mask, so there is
 * no dark band or hard edge.
 */
@Composable
fun TopFadeBlur(
    backdrop: LayerBackdropState,
    topInsets: TopBarInsets,
    surfaceColor: Color,
    isDark: Boolean,
    config: AppleGlassConfig = LocalAppleGlassConfig.current,
    modifier: Modifier = Modifier
) {
    val totalHeight = topInsets.topFadeHeight.coerceAtLeast(1.dp)
    val statusStop = (topInsets.statusBarTop / totalHeight).coerceIn(0f, 1f)
    val pillBottomStop = (topInsets.headerBottom / totalHeight).coerceIn(statusStop, 1f)
    val tailStop = (pillBottomStop + (1f - pillBottomStop) * 0.55f).coerceIn(pillBottomStop, 1f)
    // A transparent surface colour must never become a black band once an
    // alpha is forced onto it; fall back to the theme background instead.
    val baseColor = if (surfaceColor.alpha > 0f) surfaceColor
        else if (isDark) Color(0xFF000000) else Color(0xFFF2F2F7)

    val scrimBrush = remember(baseColor, statusStop, pillBottomStop, tailStop) {
        Brush.verticalGradient(
            0.0f to baseColor.copy(alpha = 0.92f),
            statusStop to baseColor.copy(alpha = 0.92f),
            pillBottomStop to baseColor.copy(alpha = 0.55f),
            tailStop to baseColor.copy(alpha = 0.24f),
            1.0f to baseColor.copy(alpha = 0f)
        )
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(totalHeight)
            .background(scrimBrush)
    )
}

@Composable
fun BottomFadeBlur(
    surfaceColor: Color,
    modifier: Modifier = Modifier,
    height: Dp = 112.dp
) {
    // Transparent input would turn into a black band; draw nothing instead.
    if (surfaceColor.alpha <= 0f) return
    val brush = remember(surfaceColor) {
        Brush.verticalGradient(
            0.00f to surfaceColor.copy(alpha = 0f),
            0.45f to surfaceColor.copy(alpha = 0.35f),
            0.75f to surfaceColor.copy(alpha = 0.70f),
            1.00f to surfaceColor.copy(alpha = 0.92f)
        )
    }
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(height)
            .background(brush)
    )
}
