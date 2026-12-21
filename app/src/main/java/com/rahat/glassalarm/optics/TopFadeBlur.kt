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
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asComposeRenderEffect
import androidx.compose.ui.graphics.drawscope.translate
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

private class EdgePosHolder {
    var selfPos: Offset = Offset.Zero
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
    val posHolder = remember { EdgePosHolder() }

    val totalHeight = topInsets.topFadeHeight
    val statusStop = (topInsets.statusBarTop / totalHeight).coerceIn(0f, 1f)
    val pillMidStop = ((topInsets.statusBarTop + GlassHeaderMetrics.HeaderTopGap + GlassHeaderMetrics.PillHeight * 0.5f) / totalHeight)
        .coerceIn(statusStop, 1f)
    val pillBottomStop = (topInsets.headerBottom / totalHeight).coerceIn(pillMidStop, 1f)

    // Luminous scrim calibration: opaque enough for status bar icons, translucent enough for real blur!
    val statusAlpha = if (isDark) 0.90f else 0.94f
    val pillMidAlpha = if (isDark) 0.62f else 0.70f
    val pillBottomAlpha = if (isDark) 0.26f else 0.32f

    val quantizedScrollBlur = ((config.scrollBlurRadiusDp * 2f).roundToInt() / 2f).coerceAtLeast(1f)
    val cachedBlurEffect = remember(quantizedScrollBlur, density.density) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            buildScrollBlurRenderEffect(quantizedScrollBlur, density.density).asComposeRenderEffect()
        } else null
    }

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
            .onGloballyPositioned { coords -> posHolder.selfPos = coords.positionInWindow() }
            .drawWithCache {
                onDrawBehind {
                    if (size.width <= 1f || size.height <= 1f) return@onDrawBehind
                    val useHardwareBlur =
                        backdrop.isReady &&
                            backdrop.recordedWidth > 0 &&
                            cachedBlurEffect != null &&
                            (tier == GlassRenderTier.LIQUID_AGSL || tier == GlassRenderTier.BLUR_RENDER_EFFECT) &&
                            Build.VERSION.SDK_INT >= Build.VERSION_CODES.S

                    if (useHardwareBlur) {
                        val intSize = IntSize(size.width.roundToInt().coerceAtLeast(1), size.height.roundToInt().coerceAtLeast(1))
                        blurLayer.renderEffect = cachedBlurEffect
                        val delta = backdrop.originInWindow - posHolder.selfPos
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
            }
    )
}

@Composable
fun BottomFadeBlur(
    surfaceColor: Color,
    modifier: Modifier = Modifier,
    height: Dp = 112.dp
) {
    val brush = remember(surfaceColor) {
        Brush.verticalGradient(
            0.00f to Color.Transparent,
            0.38f to surfaceColor.copy(alpha = 0.10f),
            0.72f to surfaceColor.copy(alpha = 0.30f),
            1.00f to surfaceColor.copy(alpha = 0.48f)
        )
    }
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(height)
            .drawWithCache {
                onDrawBehind { drawRect(brush = brush) }
            }
    )
}
