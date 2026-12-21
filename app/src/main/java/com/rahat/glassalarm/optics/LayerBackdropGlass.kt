package com.rahat.glassalarm.optics

import android.graphics.RuntimeShader
import android.os.Build
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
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

@Stable
class LayerBackdropState(val layer: GraphicsLayer) {
    var originInWindow: Offset by mutableStateOf(Offset.Zero)
    var isReady: Boolean by mutableStateOf(false)
}

@Composable
fun rememberLayerBackdropState(): LayerBackdropState {
    val layer = rememberGraphicsLayer()
    return remember(layer) { LayerBackdropState(layer) }
}

/**
 * Attach ONLY to the sibling content container BEHIND floating glass overlays.
 */
fun Modifier.recordBackdrop(state: LayerBackdropState): Modifier = this
    .onGloballyPositioned { coords ->
        state.originInWindow = coords.positionInWindow()
    }
    .drawWithContent {
        val w = size.width.roundToInt()
        val h = size.height.roundToInt()
        if (w > 0 && h > 0) {
            state.layer.record(size = IntSize(w, h)) {
                this@drawWithContent.drawContent()
            }
            state.isReady = true
            drawLayer(state.layer)
        } else {
            this@drawWithContent.drawContent()
        }
    }

/**
 * True 6-layer iOS 26 Liquid Glass modifier:
 * 1. Soft emerald-neutral ambient contact shadow
 * 2. Frosted + saturation-boosted + SDF-refracted backdrop sample (API 31+/33+)
 * 3. Directional vertical glass sheen gradient (never flat washed-out white!)
 * 4. API 26–30 frosted body fallback
 * 5. Hairline inner refraction groove
 * 6. Directional top-left / bottom-right crisp specular highlight rim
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
    var selfPosInWindow by remember { mutableStateOf(Offset.Zero) }
    val runtimeShader: RuntimeShader? = remember {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            runCatching { createLiquidGlassShader() }.getOrNull()
        } else null
    }

    val blurPx = with(density) { (blurRadiusOverride ?: config.blurRadiusDp.dp).toPx() }
    val cornerPx = with(density) { cornerRadius.toPx() }
    val elevationPx = with(density) { shadowElevation.toPx() }
    val refractionPx = (config.refractionPercent / 100f) * 20f

    this
        .onGloballyPositioned { coords ->
            selfPosInWindow = coords.positionInWindow()
        }
        .graphicsLayer {
            shape = RoundedCornerShape(cornerRadius)
            clip = false
            this.shadowElevation = elevationPx
            ambientShadowColor = if (colors.isLight) Color(0xFF0A2E1A).copy(alpha = 0.14f) else Color.Black.copy(alpha = 0.50f)
            spotShadowColor = if (colors.isLight) Color(0xFF102A1E).copy(alpha = 0.18f) else Color.Black.copy(alpha = 0.62f)
        }
        .drawBehind {
            if (size.width <= 1f || size.height <= 1f) return@drawBehind
            val r = cornerPx.coerceAtMost(size.minDimension / 2f)
            val clipPath = Path().apply {
                addRoundRect(RoundRect(0f, 0f, size.width, size.height, CornerRadius(r, r)))
            }

            clipPath(clipPath) {
                val canUseHardware = backdrop.isReady &&
                    backdrop.layer.size.width > 0 &&
                    backdrop.layer.size.height > 0 &&
                    (tier == GlassRenderTier.LIQUID_AGSL || tier == GlassRenderTier.BLUR_RENDER_EFFECT) &&
                    Build.VERSION.SDK_INT >= Build.VERSION_CODES.S

                if (canUseHardware && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    val intSize = IntSize(size.width.roundToInt().coerceAtLeast(1), size.height.roundToInt().coerceAtLeast(1))
                    val relX = backdrop.originInWindow.x - selfPosInWindow.x
                    val relY = backdrop.originInWindow.y - selfPosInWindow.y
                    samplerLayer.renderEffect = buildBackdropRenderEffect(
                        blurPx = blurPx,
                        saturation = config.saturation,
                        shader = runtimeShader,
                        widthPx = size.width,
                        heightPx = size.height,
                        cornerRadiusPx = r,
                        refractionPx = refractionPx,
                        dispersion = config.dispersion,
                        bevelPx = config.bevelPx,
                        isDark = !colors.isLight,
                        enableRefraction = (tier == GlassRenderTier.LIQUID_AGSL)
                    ).asComposeRenderEffect()
                    samplerLayer.record(size = intSize) {
                        translate(left = relX, top = relY) {
                            drawLayer(backdrop.layer)
                        }
                    }
                    drawLayer(samplerLayer)
                } else {
                    drawRect(
                        color = if (colors.isLight) Color.White.copy(alpha = 0.78f)
                        else Color(0xFF141C18).copy(alpha = 0.80f)
                    )
                }

                // Layer 3: Subtle vertical glass sheen (never flat white washout)
                val sheenBrush = if (colors.isLight) {
                    Brush.verticalGradient(
                        0.00f to Color.White.copy(alpha = 0.54f * sheenMultiplier),
                        0.38f to Color.White.copy(alpha = 0.18f * sheenMultiplier),
                        0.72f to Color(0xFFEFF7F0).copy(alpha = 0.16f * sheenMultiplier),
                        1.00f to Color.White.copy(alpha = 0.36f * sheenMultiplier)
                    )
                } else {
                    Brush.verticalGradient(
                        0.00f to Color.White.copy(alpha = 0.22f * sheenMultiplier),
                        0.45f to Color.White.copy(alpha = 0.08f * sheenMultiplier),
                        1.00f to Color(0xFF0A1410).copy(alpha = 0.30f * sheenMultiplier)
                    )
                }
                drawRect(brush = sheenBrush)

                // Layer 5: Hairline inner refraction groove
                val innerInset = 1.dp.toPx()
                drawRoundRect(
                    brush = Brush.verticalGradient(
                        0.0f to Color.White.copy(alpha = if (colors.isLight) 0.78f else 0.26f),
                        0.5f to Color.Transparent,
                        1.0f to colors.accent.copy(alpha = if (colors.isLight) 0.10f else 0.12f)
                    ),
                    topLeft = Offset(innerInset, innerInset),
                    size = Size(size.width - innerInset * 2f, size.height - innerInset * 2f),
                    cornerRadius = CornerRadius((r - innerInset).coerceAtLeast(0f)),
                    style = Stroke(width = 0.8.dp.toPx())
                )
            }

            // Layer 6: Directional top-left / bottom-right crisp specular highlight rim
            val rimStroke = 1.15.dp.toPx()
            val rimBrush = Brush.linearGradient(
                0.00f to Color.White.copy(alpha = (if (colors.isLight) 0.96f else 0.65f) * rimMultiplier),
                0.28f to Color.White.copy(alpha = (if (colors.isLight) 0.36f else 0.18f) * rimMultiplier),
                0.55f to (if (colors.isLight) Color(0xFF1B3B2B) else Color.Black).copy(alpha = 0.12f * rimMultiplier),
                0.82f to Color.White.copy(alpha = (if (colors.isLight) 0.44f else 0.20f) * rimMultiplier),
                1.00f to Color.White.copy(alpha = (if (colors.isLight) 0.86f else 0.52f) * rimMultiplier),
                start = Offset(0f, 0f),
                end = Offset(size.width, size.height)
            )
            drawRoundRect(
                brush = rimBrush,
                topLeft = Offset(rimStroke / 2f, rimStroke / 2f),
                size = Size(size.width - rimStroke, size.height - rimStroke),
                cornerRadius = CornerRadius(r),
                style = Stroke(width = rimStroke)
            )
        }
}
