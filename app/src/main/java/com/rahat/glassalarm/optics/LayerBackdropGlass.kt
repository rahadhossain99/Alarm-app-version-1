package com.rahat.glassalarm.optics

import android.graphics.RuntimeShader
import android.os.Build
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.RenderEffect as ComposeRenderEffect
import androidx.compose.ui.graphics.asComposeRenderEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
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

/**
 * Uses plain @Volatile JVM fields so updating inside drawWithContent NEVER triggers
 * Compose snapshot invalidation / recomposition loops!
 */
class LayerBackdropState(val layer: GraphicsLayer) {
    @Volatile var originInWindow: Offset = Offset.Zero
    @Volatile var isReady: Boolean = false
    @Volatile var recordedWidth: Int = 0
    @Volatile var recordedHeight: Int = 0
}

@Composable
fun rememberLayerBackdropState(): LayerBackdropState {
    val layer = rememberGraphicsLayer()
    return remember(layer) { LayerBackdropState(layer) }
}

fun Modifier.recordBackdrop(
    state: LayerBackdropState,
    shouldRecord: () -> Boolean = { true }
): Modifier = this
    .onGloballyPositioned { coords ->
        state.originInWindow = coords.positionInWindow()
    }
    .drawWithContent {
        val w = size.width.roundToInt()
        val h = size.height.roundToInt()
        if (w > 0 && h > 0 && shouldRecord()) {
            state.layer.record(size = IntSize(w, h)) {
                this@drawWithContent.drawContent()
            }
            state.recordedWidth = w
            state.recordedHeight = h
            state.isReady = true
            drawLayer(state.layer)
        } else {
            this@drawWithContent.drawContent()
        }
    }

private class GlassCacheHolder {
    var selfPos: Offset = Offset.Zero
    var lastW: Int = -1
    var lastH: Int = -1
    var lastBlurKey: Int = -1
    var lastRefractKey: Int = -1
    var lastDark: Boolean = false
    var lastTier: GlassRenderTier? = null
    var lastConfigKey: Int = 0
    var cachedEffect: ComposeRenderEffect? = null
}

/**
 * Zero-allocation 6-layer iOS 26 Liquid Glass modifier:
 * - Caches Path, Brushes, and RenderEffect outside onDrawBehind
 * - Uses plain holder object for window position (zero recomposition)
 * - Luminous rim in BOTH light (#FFFFFF) and dark mode
 */
fun Modifier.appleLiquidGlass(
    backdrop: LayerBackdropState,
    config: AppleGlassConfig = AppleGlassConfig(),
    cornerRadius: Dp = 32.dp,
    blurRadiusOverride: Dp? = null,
    shadowElevation: Dp = 14.dp,
    sheenMultiplier: Float = 1f,
    rimMultiplier: Float = 1f
): Modifier = composed {
    val context = LocalContext.current
    val colors = LocalAppleColors.current
    val density = LocalDensity.current
    val tier = remember(context, config.style) { resolveGlassRenderTier(context, config.style) }
    val samplerLayer = rememberGraphicsLayer()
    val holder = remember { GlassCacheHolder() }
    val runtimeShader: RuntimeShader? = remember {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            runCatching { createLiquidGlassShader() }.getOrNull()
        } else null
    }

    val blurPx = with(density) { (blurRadiusOverride ?: config.blurRadiusDp.dp).toPx() }
    val quantizedBlur = if (blurPx.isFinite()) {
        ((blurPx * 2f).roundToInt() / 2f).coerceIn(1f, 64f)
    } else 1f
    val cornerPx = with(density) { cornerRadius.toPx() }.coerceAtLeast(0f)
    val elevationPx = with(density) { shadowElevation.toPx() }.coerceIn(0f, 72f)
    val refractionPx = if (config.refractionPercent.isFinite()) {
        ((config.refractionPercent / 100f) * 20f).coerceIn(0f, 16f)
    } else 0f
    val safeSheen = if (sheenMultiplier.isFinite()) sheenMultiplier.coerceIn(0f, 1f) else 1f
    val safeRim = if (rimMultiplier.isFinite()) rimMultiplier.coerceIn(0f, 1f) else 1f
    val isDark = !colors.isLight

    this
        .onGloballyPositioned { coords ->
            holder.selfPos = coords.positionInWindow()
        }
        .graphicsLayer {
            shape = RoundedCornerShape(cornerRadius)
            clip = false
            this.shadowElevation = elevationPx
            ambientShadowColor = Color.Black.copy(alpha = if (colors.isLight) 0.10f else 0.45f)
            spotShadowColor = if (colors.isLight) Color.Black.copy(alpha = 0.14f)
                else Color.Black.copy(alpha = 0.65f)
        }
        .drawWithCache {
            val w = size.width
            val h = size.height
            val r = cornerPx.coerceAtMost(size.minDimension / 2f)
            val clipPath = Path().apply {
                addRoundRect(RoundRect(0f, 0f, w, h, CornerRadius(r, r)))
            }
            val sheenBrush = if (colors.isLight) {
                Brush.verticalGradient(
                    0.00f to Color.White.copy(alpha = 0.52f * safeSheen),
                    0.35f to Color.White.copy(alpha = 0.28f * safeSheen),
                    0.75f to Color.White.copy(alpha = 0.20f * safeSheen),
                    1.00f to Color.White.copy(alpha = 0.34f * safeSheen)
                )
            } else {
                Brush.verticalGradient(
                    0.00f to Color.White.copy(alpha = 0.14f * safeSheen),
                    0.45f to Color(0xFF1C1C1E).copy(alpha = 0.38f * safeSheen),
                    1.00f to Color.Black.copy(alpha = 0.32f * safeSheen)
                )
            }
            val innerInset = 0.75.dp.toPx()
            val innerSize = Size((w - innerInset * 2f).coerceAtLeast(0f), (h - innerInset * 2f).coerceAtLeast(0f))
            val innerCorner = CornerRadius((r - innerInset).coerceAtLeast(0f))
            val innerStroke = Stroke(width = 0.75.dp.toPx())
            val innerBrush = Brush.verticalGradient(
                0.0f to Color.White.copy(alpha = if (colors.isLight) 0.75f else 0.26f),
                0.45f to Color.Transparent,
                1.0f to Color.White.copy(alpha = if (colors.isLight) 0.28f else 0.12f)
            )
            val rimStrokeWidth = 0.9.dp.toPx()
            val rimStroke = Stroke(width = rimStrokeWidth)
            val rimSize = Size((w - rimStrokeWidth).coerceAtLeast(0f), (h - rimStrokeWidth).coerceAtLeast(0f))
            val rimBrush = Brush.linearGradient(
                0.00f to Color.White.copy(alpha = (if (colors.isLight) 0.92f else 0.54f) * safeRim),
                0.30f to Color.White.copy(alpha = (if (colors.isLight) 0.42f else 0.20f) * safeRim),
                0.55f to (if (colors.isLight) Color.Black.copy(alpha = 0.06f * safeRim) else Color.White.copy(alpha = 0.06f * safeRim)),
                0.82f to Color.White.copy(alpha = (if (colors.isLight) 0.46f else 0.22f) * safeRim),
                1.00f to Color.White.copy(alpha = (if (colors.isLight) 0.78f else 0.44f) * safeRim),
                start = Offset(0f, 0f),
                end = Offset(w, h)
            )
            val fallbackColor = if (colors.isLight) Color.White.copy(alpha = 0.88f) else Color(0xFF1C1C1E).copy(alpha = 0.86f)

            onDrawBehind {
                if (w <= 1f || h <= 1f) return@onDrawBehind
                val intW = w.roundToInt().coerceAtLeast(1)
                val intH = h.roundToInt().coerceAtLeast(1)

                clipPath(clipPath) {
                    val canUseHardware = backdrop.isReady &&
                        backdrop.recordedWidth > 0 &&
                        backdrop.recordedHeight > 0 &&
                        (tier == GlassRenderTier.LIQUID_AGSL || tier == GlassRenderTier.BLUR_RENDER_EFFECT) &&
                        Build.VERSION.SDK_INT >= Build.VERSION_CODES.S

                    if (canUseHardware && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                        val blurKey = (quantizedBlur * 10f).roundToInt()
                        val refractKey = (refractionPx * 10f).roundToInt()
                        val configKey = 31 * config.hashCode() + cornerPx.roundToInt()
                        if (holder.cachedEffect == null || holder.lastW != intW || holder.lastH != intH ||
                            holder.lastBlurKey != blurKey || holder.lastRefractKey != refractKey ||
                            holder.lastDark != isDark || holder.lastTier != tier ||
                            holder.lastConfigKey != configKey
                        ) {
                            holder.cachedEffect = buildBackdropRenderEffect(
                                blurPx = quantizedBlur,
                                saturation = config.saturation,
                                shader = runtimeShader,
                                widthPx = w,
                                heightPx = h,
                                cornerRadiusPx = r,
                                refractionPx = refractionPx,
                                dispersion = config.dispersion,
                                bevelPx = config.bevelPx,
                                isDark = isDark,
                                enableRefraction = (tier == GlassRenderTier.LIQUID_AGSL)
                            ).asComposeRenderEffect()
                            holder.lastW = intW
                            holder.lastH = intH
                            holder.lastBlurKey = blurKey
                            holder.lastRefractKey = refractKey
                            holder.lastDark = isDark
                            holder.lastTier = tier
                            holder.lastConfigKey = configKey
                        }
                        samplerLayer.renderEffect = holder.cachedEffect
                        val relX = backdrop.originInWindow.x - holder.selfPos.x
                        val relY = backdrop.originInWindow.y - holder.selfPos.y
                        samplerLayer.record(size = IntSize(intW, intH)) {
                            translate(left = relX, top = relY) {
                                drawLayer(backdrop.layer)
                            }
                        }
                        drawLayer(samplerLayer)
                    } else {
                        drawRect(color = fallbackColor)
                    }

                    drawRect(brush = sheenBrush)
                    drawRoundRect(
                        brush = innerBrush,
                        topLeft = Offset(innerInset, innerInset),
                        size = innerSize,
                        cornerRadius = innerCorner,
                        style = innerStroke
                    )
                }

                drawRoundRect(
                    brush = rimBrush,
                    topLeft = Offset(rimStrokeWidth / 2f, rimStrokeWidth / 2f),
                    size = rimSize,
                    cornerRadius = CornerRadius(r),
                    style = rimStroke
                )
            }
        }
}
