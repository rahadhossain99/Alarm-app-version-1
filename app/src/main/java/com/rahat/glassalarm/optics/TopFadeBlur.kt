package com.rahat.glassalarm.optics

import android.os.Build
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.union
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.asComposeRenderEffect
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import kotlin.math.roundToInt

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

@Composable
fun TopFadeBlur(
    backdrop: LayerBackdropState,
    topInsets: TopBarInsets,
    surfaceColor: Color,
    isDark: Boolean,
    config: AppleGlassConfig = LocalAppleGlassConfig.current,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val density = LocalDensity.current
    val tier = remember(context, config.style) { resolveGlassRenderTier(context, config.style) }
    val blurLayer: GraphicsLayer = rememberGraphicsLayer()
    var selfPositionInWindow by remember { mutableStateOf(Offset.Zero) }

    val totalHeight = topInsets.topFadeHeight
    val statusStop = (topInsets.statusBarTop / totalHeight).coerceIn(0f, 1f)
    val pillMidStop = ((topInsets.statusBarTop + GlassHeaderMetrics.HeaderTopGap + GlassHeaderMetrics.PillHeight * 0.5f) / totalHeight)
        .coerceIn(statusStop, 1f)
    val pillBottomStop = (topInsets.headerBottom / totalHeight).coerceIn(pillMidStop, 1f)

    val statusAlpha = if (isDark) 0.94f else 0.97f
    val pillMidAlpha = if (isDark) 0.78f else 0.85f
    val pillBottomAlpha = if (isDark) 0.42f else 0.48f

    val scrimBrush = remember(surfaceColor, statusStop, pillMidStop, pillBottomStop, isDark) {
        Brush.verticalGradient(
            0.0f to surfaceColor.copy(alpha = 1.0f),
            statusStop to surfaceColor.copy(alpha = statusAlpha),
            pillMidStop to surfaceColor.copy(alpha = pillMidAlpha),
            pillBottomStop to surfaceColor.copy(alpha = pillBottomAlpha),
            1.0f to Color.Transparent
        )
    }
    val maskBrush = remember(pillBottomStop) {
        Brush.verticalGradient(
            0.0f to Color.Black,
            pillBottomStop to Color.Black.copy(alpha = 0.80f),
            1.0f to Color.Transparent
        )
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(totalHeight)
            .onGloballyPositioned { coords -> selfPositionInWindow = coords.positionInWindow() }
            .graphicsLayer(compositingStrategy = CompositingStrategy.Offscreen)
            .drawBehind {
                if (size.width <= 1f || size.height <= 1f) return@drawBehind
                val useHardwareBlur =
                    backdrop.isReady &&
                        backdrop.layer.size.width > 0 &&
                        (tier == GlassRenderTier.LIQUID_AGSL || tier == GlassRenderTier.BLUR_RENDER_EFFECT) &&
                        Build.VERSION.SDK_INT >= Build.VERSION_CODES.S

                if (useHardwareBlur && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    val intSize = IntSize(size.width.roundToInt().coerceAtLeast(1), size.height.roundToInt().coerceAtLeast(1))
                    blurLayer.renderEffect = buildScrollBlurRenderEffect(config.scrollBlurRadiusDp, density.density).asComposeRenderEffect()
                    val delta = backdrop.originInWindow - selfPositionInWindow
                    blurLayer.record(size = intSize) {
                        translate(left = delta.x, top = delta.y) {
                            drawLayer(backdrop.layer)
                        }
                    }
                    drawLayer(blurLayer)
                    drawRect(brush = scrimBrush, size = size)
                    drawRect(brush = maskBrush, size = size, blendMode = BlendMode.DstIn)
                } else {
                    drawRect(brush = scrimBrush, size = size)
                }
            }
    )
}

/**
 * Calibrated subtle fade so mint/emerald cards stay softly visible underneath FloatingGlassBottomBar
 * for genuine real-time optical refraction as the user scrolls!
 */
@Composable
fun BottomFadeBlur(
    surfaceColor: Color,
    modifier: Modifier = Modifier,
    height: Dp = 112.dp
) {
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(height)
            .drawBehind {
                drawRect(
                    brush = Brush.verticalGradient(
                        0.00f to Color.Transparent,
                        0.38f to surfaceColor.copy(alpha = 0.10f),
                        0.72f to surfaceColor.copy(alpha = 0.30f),
                        1.00f to surfaceColor.copy(alpha = 0.48f)
                    )
                )
            }
    )
}
