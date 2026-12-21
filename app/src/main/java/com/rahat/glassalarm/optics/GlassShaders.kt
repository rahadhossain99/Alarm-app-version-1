package com.rahat.glassalarm.optics

import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.RenderEffect
import android.graphics.RuntimeShader
import android.graphics.Shader
import android.os.Build
import androidx.annotation.RequiresApi

const val ROUNDED_RECT_REFRACTION_AGSL: String = """
    uniform shader content;
    uniform float2 size;
    uniform float4 cornerRadii;
    uniform float refractionHeight;
    uniform float refractionAmount;
    uniform float depthEffect;
    uniform float chromaticAberration;

    float selectCornerRadius(float2 p, float4 radii) {
        float2 topBottom = (p.y < 0.0) ? radii.xy : radii.wz;
        return (p.x < 0.0) ? topBottom.x : topBottom.y;
    }

    float sdRoundedRect(float2 p, float2 halfSize, float4 radii) {
        float r = min(selectCornerRadius(p, radii), min(halfSize.x, halfSize.y));
        float2 q = abs(p) - halfSize + r;
        return min(max(q.x, q.y), 0.0) + length(max(q, 0.0)) - r;
    }

    float2 gradSdRoundedRect(float2 p, float2 halfSize, float4 radii) {
        float r = min(selectCornerRadius(p, radii), min(halfSize.x, halfSize.y));
        float2 q = abs(p) - halfSize + r;
        float2 signP = float2(p.x < 0.0 ? -1.0 : 1.0, p.y < 0.0 ? -1.0 : 1.0);
        if (q.x > 0.0 || q.y > 0.0) {
            float2 mq = max(q, 0.0);
            float len = max(length(mq), 1e-4);
            return signP * (mq / len);
        }
        return (q.x > q.y) ? float2(signP.x, 0.0) : float2(0.0, signP.y);
    }

    float circleMap(float x) {
        float cx = clamp(x, 0.0, 1.0);
        return 1.0 - sqrt(max(0.0, 1.0 - cx * cx));
    }

    half4 sampleClamped(float2 uv, float2 bounds) {
        float2 safeUv = clamp(uv, float2(0.5), max(bounds - float2(0.5), float2(0.5)));
        return content.eval(safeUv);
    }

    half4 main(float2 coord) {
        float2 halfSize = max(size * 0.5, float2(1.0));
        float2 p = coord - halfSize;

        float sd = sdRoundedRect(p, halfSize, cornerRadii);
        if (sd > 0.0) return sampleClamped(coord, size);

        float edgeDist = -sd;
        float h = max(refractionHeight, 1.0);
        if (edgeDist >= h) return sampleClamped(coord, size);

        float normalizedEdge = clamp(1.0 - (edgeDist / h), 0.0, 1.0);
        float lensProfile = circleMap(normalizedEdge);

        float2 grad = gradSdRoundedRect(p, halfSize, cornerRadii);
        float2 normal = grad;
        if (depthEffect > 0.001) {
            float2 radial = p / halfSize;
            float rLen = max(length(radial), 1e-4);
            normal = normalize(mix(grad, radial / rLen, clamp(depthEffect, 0.0, 1.0) * 0.40));
        }

        float2 displacement = -normal * (refractionAmount * lensProfile);
        float2 baseUv = coord + displacement;

        if (chromaticAberration > 0.001) {
            float2 quad = abs(p) / halfSize;
            float cornerFactor = 0.55 + 0.85 * (quad.x * quad.y);
            float2 caOffset = displacement * (chromaticAberration * 0.18 * cornerFactor);
            half r = sampleClamped(baseUv + caOffset, size).r;
            half4 gSample = sampleClamped(baseUv, size);
            half b = sampleClamped(baseUv - caOffset, size).b;
            return half4(r, gSample.g, b, gSample.a);
        }

        return sampleClamped(baseUv, size);
    }
"""

@RequiresApi(Build.VERSION_CODES.TIRAMISU)
object RuntimeShaderCache {
    @Volatile
    private var refractionShader: RuntimeShader? = null
    private val lock = Any()

    fun obtainRefractionShader(): RuntimeShader {
        refractionShader?.let { return it }
        return synchronized(lock) {
            refractionShader ?: RuntimeShader(ROUNDED_RECT_REFRACTION_AGSL).also {
                refractionShader = it
            }
        }
    }

    inline fun <T> withRefractionShader(block: (RuntimeShader) -> T): T {
        val shader = obtainRefractionShader()
        return synchronized(this) { block(shader) }
    }
}

@RequiresApi(Build.VERSION_CODES.S)
fun buildScrollBlurRenderEffect(
    blurRadiusDp: Float,
    density: Float,
    vibrancy: Float = 1.45f
): RenderEffect {
    val cm = ColorMatrix().apply { setSaturation(vibrancy.coerceIn(0.8f, 2.5f)) }
    val colorEffect = RenderEffect.createColorFilterEffect(ColorMatrixColorFilter(cm))
    val blurPx = (blurRadiusDp * density).coerceAtLeast(1f)
    val blurEffect = RenderEffect.createBlurEffect(blurPx, blurPx, Shader.TileMode.CLAMP)
    return RenderEffect.createChainEffect(blurEffect, colorEffect)
}

@RequiresApi(Build.VERSION_CODES.S)
fun buildLiquidGlassRenderEffect(
    widthPx: Float,
    heightPx: Float,
    topLeftRadiusPx: Float,
    topRightRadiusPx: Float,
    bottomRightRadiusPx: Float,
    bottomLeftRadiusPx: Float,
    density: Float,
    config: AppleGlassConfig,
    enableRefraction: Boolean = true
): RenderEffect {
    val cm = ColorMatrix().apply { setSaturation(config.vibrancy.coerceIn(0.8f, 2.6f)) }
    var effect: RenderEffect = RenderEffect.createColorFilterEffect(ColorMatrixColorFilter(cm))

    val blurPx = (config.blurRadiusDp * density).coerceAtLeast(0f)
    if (blurPx > 0.5f) {
        val blurEffect = RenderEffect.createBlurEffect(blurPx, blurPx, Shader.TileMode.CLAMP)
        effect = RenderEffect.createChainEffect(blurEffect, effect)
    }

    if (
        enableRefraction &&
        config.style == GlassStyle.LIQUID &&
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
        widthPx > 2f &&
        heightPx > 2f
    ) {
        val halfMin = minOf(widthPx, heightPx) * 0.5f
        val refractionHeightPx = (halfMin * config.lensHeightFraction.coerceIn(0.10f, 1.0f)).coerceAtLeast(2f)
        val refractionAmountPx = refractionHeightPx * 0.45f * config.lensAmountFraction.coerceIn(0f, 1.6f)

        val refractionEffect = RuntimeShaderCache.withRefractionShader { shader ->
            shader.setFloatUniform("size", widthPx, heightPx)
            shader.setFloatUniform("cornerRadii", topLeftRadiusPx, topRightRadiusPx, bottomRightRadiusPx, bottomLeftRadiusPx)
            shader.setFloatUniform("refractionHeight", refractionHeightPx)
            shader.setFloatUniform("refractionAmount", refractionAmountPx)
            shader.setFloatUniform("depthEffect", if (config.depthEffect) 1f else 0f)
            shader.setFloatUniform("chromaticAberration", if (config.chromaticAberration) 0.45f else 0f)
            RenderEffect.createRuntimeShaderEffect(shader, "content")
        }
        effect = RenderEffect.createChainEffect(refractionEffect, effect)
    }

    return effect
}
