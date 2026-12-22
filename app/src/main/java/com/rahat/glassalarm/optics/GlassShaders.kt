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
    // Liquid glass is chrome-only (tab bar / header pill / floating controls);
    // tuned to iOS 26 material vibrancy with subtle specular edge lensing.
    val blurRadiusDp: Float = 20f,
    val scrollBlurRadiusDp: Float = 16f,
    val refractionPercent: Float = 32f,
    val saturation: Float = 1.18f,
    val dispersion: Float = 0.015f,
    val bevelPx: Float = 22f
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
    float e = 1.5;
    float dx = sdRoundedBox(p + float2(e, 0.0), b, r) - sdRoundedBox(p - float2(e, 0.0), b, r);
    float dy = sdRoundedBox(p + float2(0.0, e), b, r) - sdRoundedBox(p - float2(0.0, e), b, r);
    float2 g = float2(dx, dy);
    float len = max(length(g), 0.0001);
    return g / len;
}

half4 main(float2 fragCoord) {
    float2 halfSize = resolution * 0.5;
    float2 p = fragCoord - halfSize;
    float r = min(cornerRadius, min(halfSize.x, halfSize.y));
    float d = sdRoundedBox(p, halfSize, r);

    float edgeMask = smoothstep(-bevelWidth, 0.0, d);
    float lens = edgeMask * edgeMask;

    float2 n = calcNormal(p, halfSize, r);
    float2 offset = n * (lens * refractionPx);

    float2 zoomed = halfSize + p * (1.0 - 0.020 * (1.0 - edgeMask));
    float2 baseUv = clamp(zoomed - offset, float2(0.0), resolution);

    float2 dispVec = n * (lens * refractionPx * dispersion);
    half4 colR = content.eval(clamp(baseUv - dispVec, float2(0.0), resolution));
    half4 colG = content.eval(baseUv);
    half4 colB = content.eval(clamp(baseUv + dispVec, float2(0.0), resolution));
    half3 rgb = half3(colR.r, colG.g, colB.b);

    float2 lightDir = normalize(float2(-0.65, -0.76));
    float specTop = pow(max(dot(n, lightDir), 0.0), 3.0) * edgeMask;
    float specBot = pow(max(dot(n, -lightDir), 0.0), 5.0) * edgeMask * 0.55;
    float rimGlow = (specTop * 0.34 + specBot * 0.22) * (isDark > 0.5 ? 1.15 : 0.90);

    float botShade = (isDark < 0.5) ? (pow(max(dot(n, -lightDir), 0.0), 2.5) * edgeMask * 0.055) : 0.0;
    rgb += half3(rimGlow - botShade);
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
