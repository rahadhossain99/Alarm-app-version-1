package com.rahat.glassalarm.optics

import android.app.ActivityManager
import android.content.Context
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.RenderEffect as AndroidRenderEffect
import android.graphics.RuntimeShader
import android.graphics.Shader
import android.os.Build
import androidx.annotation.RequiresApi
import androidx.compose.runtime.Immutable

enum class GlassStylePreset(val label: String) {
    LIQUID("Liquid"),
    BLUR("Blur"),
    TRANSPARENT("Transparent")
}

enum class GlassRenderTier {
    LIQUID_AGSL,
    BLUR_RENDER_EFFECT,
    TRANSLUCENT_FALLBACK,
    OPAQUE_ACCESSIBLE
}

@Immutable
data class AppleGlassConfig(
    val style: GlassStylePreset = GlassStylePreset.LIQUID,
    // Tuned from Kyant0/AndroidLiquidGlass + kizaki-r/compose-liquid-glass
    // + conorluddy/LiquidGlassReference (chrome-only floating controls).
    val blurRadiusDp: Float = 18f,
    val scrollBlurRadiusDp: Float = 16f,
    val refractionPercent: Float = 36f,
    val saturation: Float = 1.24f,
    val dispersion: Float = 0.018f,
    val bevelPx: Float = 24f
)

fun resolveGlassRenderTier(context: Context, preset: GlassStylePreset): GlassRenderTier {
    val am = context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
    if (am?.isLowRamDevice == true) return GlassRenderTier.TRANSLUCENT_FALLBACK
    return when {
        preset == GlassStylePreset.TRANSPARENT -> GlassRenderTier.TRANSLUCENT_FALLBACK
        preset == GlassStylePreset.LIQUID && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU -> GlassRenderTier.LIQUID_AGSL
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> GlassRenderTier.BLUR_RENDER_EFFECT
        else -> GlassRenderTier.TRANSLUCENT_FALLBACK
    }
}

private const val LIQUID_GLASS_AGSL = """
uniform shader content;
uniform float2 resolution;
uniform float cornerRadius;
uniform float bevelWidth;
uniform float refractionPx;
uniform float dispersion;
uniform float isDark;

float sdRoundedBox(float2 p, float2 b, float r) {
    float2 q = abs(p) - b + r;
    return min(max(q.x, q.y), 0.0) + length(max(q, 0.0)) - r;
}

float2 calcNormal(float2 p, float2 b, float r) {
    float e = 1.0;
    float dx = sdRoundedBox(p + float2(e, 0.0), b, r) - sdRoundedBox(p - float2(e, 0.0), b, r);
    float dy = sdRoundedBox(p + float2(0.0, e), b, r) - sdRoundedBox(p - float2(0.0, e), b, r);
    float2 g = float2(dx, dy);
    float len = max(length(g), 0.0001);
    return g / len;
}

// Kyant0 circular lens profile: crisp optical curvature across the bevel band
float circleMap(float x) {
    float t = clamp(x, 0.0, 1.0);
    return 1.0 - sqrt(max(0.0, 1.0 - t * t));
}

half4 main(float2 fragCoord) {
    float2 halfSize = resolution * 0.5;
    float2 p = fragCoord - halfSize;
    float r = min(cornerRadius, min(halfSize.x, halfSize.y));
    float d = sdRoundedBox(p, halfSize, r);

    float band = max(bevelWidth, 1.0);
    float t = clamp(-d / band, 0.0, 1.0);
    float bend = circleMap(1.0 - t);

    float2 n = calcNormal(p, halfSize, r);
    float2 disp = n * (bend * refractionPx);

    // Subtle interior magnification without warping flat centers
    float2 baseUv = clamp(fragCoord - disp, float2(0.0), resolution);

    // Corner-weighted dispersion (strongest on curved corners, clean on straight edges)
    float cornerWeight = clamp(abs((p.x * p.y) / max(halfSize.x * halfSize.y, 1.0)) * 2.2, 0.0, 1.0);
    float2 dispVec = disp * (dispersion * 14.0 * cornerWeight);

    // 7-band Gaussian-weighted spectral sampling (avoids 3-channel RGB ghosting)
    half3 rgb = half3(0.0);
    rgb += content.eval(clamp(baseUv + dispVec * 1.00, float2(0.0), resolution)).rgb * half3(0.28, 0.00, 0.00);
    rgb += content.eval(clamp(baseUv + dispVec * 0.66, float2(0.0), resolution)).rgb * half3(0.36, 0.14, 0.00);
    rgb += content.eval(clamp(baseUv + dispVec * 0.33, float2(0.0), resolution)).rgb * half3(0.24, 0.36, 0.00);
    rgb += content.eval(baseUv).rgb                                                 * half3(0.12, 0.36, 0.12);
    rgb += content.eval(clamp(baseUv - dispVec * 0.33, float2(0.0), resolution)).rgb * half3(0.00, 0.14, 0.24);
    rgb += content.eval(clamp(baseUv - dispVec * 0.66, float2(0.0), resolution)).rgb * half3(0.00, 0.00, 0.36);
    rgb += content.eval(clamp(baseUv - dispVec * 1.00, float2(0.0), resolution)).rgb * half3(0.00, 0.00, 0.28);

    // kizaki-r Fresnel rim fix: gentle light-mode Fresnel (0.10) eliminates middle dark band
    float fresnelStrength = (isDark > 0.5) ? 0.22 : 0.10;
    float topBias = 0.55 + 0.45 * clamp(-p.y / max(halfSize.y, 1.0), -1.0, 1.0);
    float rim = bend * fresnelStrength * topBias + (1.0 - smoothstep(0.8, 2.5, -d)) * fresnelStrength * 0.60 * topBias;

    rgb += half3(rim);
    return half4(clamp(rgb, 0.0, 1.0), 1.0);
}
"""

@RequiresApi(Build.VERSION_CODES.TIRAMISU)
fun createLiquidGlassShader(): RuntimeShader = RuntimeShader(LIQUID_GLASS_AGSL)

@RequiresApi(Build.VERSION_CODES.S)
fun buildBackdropRenderEffect(
    blurPx: Float,
    saturation: Float,
    shader: RuntimeShader?,
    widthPx: Float,
    heightPx: Float,
    cornerRadiusPx: Float,
    refractionPx: Float,
    dispersion: Float,
    bevelPx: Float,
    isDark: Boolean,
    enableRefraction: Boolean
): AndroidRenderEffect {
    // Clamp every knob so a stray config can never produce heavy saturation,
    // extreme refraction, or a NaN/Infinity render effect.
    val safeSaturation = if (saturation.isFinite()) saturation.coerceIn(0.85f, 1.30f) else 1.12f
    val safeRefractionPx = if (refractionPx.isFinite()) refractionPx.coerceIn(0f, 16f) else 0f
    val safeDispersion = if (dispersion.isFinite()) dispersion.coerceIn(0f, 0.05f) else 0f
    val safeBevelPx = if (bevelPx.isFinite()) bevelPx.coerceIn(0f, 48f) else 0f
    val satMatrix = ColorMatrix().apply { setSaturation(safeSaturation) }
    val satEffect = AndroidRenderEffect.createColorFilterEffect(ColorMatrixColorFilter(satMatrix))
    val safeBlur = if (blurPx.isFinite()) blurPx.coerceIn(1f, 64f) else 1f
    val blurEffect = AndroidRenderEffect.createBlurEffect(safeBlur, safeBlur, Shader.TileMode.CLAMP)
    // Inner first (saturation boost), outer second (CLAMP blur) keeps colours natural
    val frosted = AndroidRenderEffect.createChainEffect(blurEffect, satEffect)

    return if (enableRefraction && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
        shader != null && widthPx > 1f && heightPx > 1f && safeRefractionPx > 0.5f
    ) {
        shader.setFloatUniform("resolution", widthPx, heightPx)
        shader.setFloatUniform("cornerRadius", cornerRadiusPx)
        shader.setFloatUniform("bevelWidth", safeBevelPx)
        shader.setFloatUniform("refractionPx", safeRefractionPx)
        shader.setFloatUniform("dispersion", safeDispersion)
        shader.setFloatUniform("isDark", if (isDark) 1f else 0f)
        val refractionEffect = AndroidRenderEffect.createRuntimeShaderEffect(shader, "content")
        AndroidRenderEffect.createChainEffect(refractionEffect, frosted)
    } else {
        frosted
    }
}

@RequiresApi(Build.VERSION_CODES.S)
fun buildScrollBlurRenderEffect(radiusDp: Float, density: Float): AndroidRenderEffect {
    val r = (radiusDp * density).let { if (it.isFinite()) it.coerceIn(1f, 64f) else 1f }
    return AndroidRenderEffect.createBlurEffect(r, r, Shader.TileMode.CLAMP)
}
