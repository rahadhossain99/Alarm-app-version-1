package com.rahat.glassalarm.optics

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.LineHeightStyle
import androidx.compose.ui.unit.sp

@Immutable
data class AppleColors(
    val isLight: Boolean,
    val background: Color,
    val settingsBackdrop: Color,
    val surface: Color,
    val cardActiveTop: Color,
    val cardActiveBottom: Color,
    val mintSurface: Color,
    val chipNeutral: Color,
    val ink: Color,
    val secondary: Color,
    val border: Color,
    val borderActive: Color,
    val divider: Color,
    val accent: Color,
    val accentTextOnTint: Color,
    val puck: Color,
    val sliderInactiveTrack: Color,
    val danger: Color,
    /** Text/icons sitting on the orange accent (both themes). */
    val onAccent: Color,
    /** iOS switch green; reserved for toggle-on only. */
    val toggleOn: Color,
    val toggleOff: Color,
    /** Switch/slider thumb and glass specular highlight (white both themes). */
    val thumb: Color,
    /** Base shadow/scrim colour; call sites apply their own alpha. */
    val shadowColor: Color
)

// NOTE: `mintSurface` is a legacy name — its value is the quiet orange
// accent tint (the app's single accent), not a green/pastel surface.
private val LightAppleColors = AppleColors(
    isLight = true,
    background = Color(0xFFF2F2F7),
    settingsBackdrop = Color(0xFFF2F2F7),
    surface = Color(0xFFFFFFFF),
    cardActiveTop = Color(0xFFFFFFFF),
    cardActiveBottom = Color(0xFFFFFFFF),
    mintSurface = Color(0xFFFFF4E5),
    chipNeutral = Color(0xFFE5E5EA),
    ink = Color(0xFF000000),
    secondary = Color(0x993C3C43),
    border = Color(0x0D000000),
    borderActive = Color(0x4DFF9500),
    divider = Color(0x1F3C3C43),
    accent = Color(0xFFFF9500),
    accentTextOnTint = Color(0xFFC93400),
    puck = Color(0x14000000),
    sliderInactiveTrack = Color(0xFFE5E5EA),
    danger = Color(0xFFFF3B30),
    onAccent = Color(0xFFFFFFFF),
    toggleOn = Color(0xFF34C759),
    toggleOff = Color(0xFFE9E9EB),
    thumb = Color(0xFFFFFFFF),
    shadowColor = Color(0xFF000000)
)

private val DarkAppleColors = AppleColors(
    isLight = false,
    background = Color(0xFF000000),
    settingsBackdrop = Color(0xFF000000),
    surface = Color(0xFF1C1C1E),
    cardActiveTop = Color(0xFF1C1C1E),
    cardActiveBottom = Color(0xFF1C1C1E),
    mintSurface = Color(0xFF2C2114),
    chipNeutral = Color(0xFF2C2C2E),
    ink = Color(0xFFFFFFFF),
    secondary = Color(0xA6EBEBF5),
    border = Color(0x14FFFFFF),
    borderActive = Color(0x4DFF9F0A),
    divider = Color(0x2E545458),
    accent = Color(0xFFFF9F0A),
    accentTextOnTint = Color(0xFFFFB340),
    puck = Color(0x24FFFFFF),
    sliderInactiveTrack = Color(0xFF38383A),
    danger = Color(0xFFFF453A),
    onAccent = Color(0xFFFFFFFF),
    toggleOn = Color(0xFF30D158),
    toggleOff = Color(0xFF39393D),
    thumb = Color(0xFFFFFFFF),
    shadowColor = Color(0xFF000000)
)

/**
 * Bengali-safe text token: ~1.35x line height with font padding kept and no
 * first/last-line trimming, so matra/conjunct glyphs in large titles and
 * clock times are never clipped.
 */
private fun bnTextStyle(sizeSp: Float, weight: FontWeight = FontWeight.Normal): TextStyle =
    TextStyle(
        fontSize = sizeSp.sp,
        lineHeight = (sizeSp * 1.35f).sp,
        fontWeight = weight,
        platformStyle = PlatformTextStyle(includeFontPadding = true),
        lineHeightStyle = LineHeightStyle(
            alignment = LineHeightStyle.Alignment.Center,
            trim = LineHeightStyle.Trim.None
        )
    )

private val AppleTypography = Typography(
    displayLarge = bnTextStyle(57f, FontWeight.Bold),
    displayMedium = bnTextStyle(45f, FontWeight.Bold),
    displaySmall = bnTextStyle(36f, FontWeight.Bold),
    headlineLarge = bnTextStyle(34f, FontWeight.Bold),
    headlineMedium = bnTextStyle(28f, FontWeight.Bold),
    headlineSmall = bnTextStyle(24f, FontWeight.SemiBold),
    titleLarge = bnTextStyle(22f, FontWeight.Bold),
    titleMedium = bnTextStyle(17f, FontWeight.SemiBold),
    titleSmall = bnTextStyle(14f, FontWeight.SemiBold),
    bodyLarge = bnTextStyle(17f),
    bodyMedium = bnTextStyle(15f),
    bodySmall = bnTextStyle(13f),
    labelLarge = bnTextStyle(14f, FontWeight.SemiBold),
    labelMedium = bnTextStyle(13f, FontWeight.SemiBold),
    labelSmall = bnTextStyle(12f)
)

val LocalAppleColors = staticCompositionLocalOf { LightAppleColors }
val LocalAppleGlassConfig = staticCompositionLocalOf { AppleGlassConfig() }

@Composable
fun GlassAlarmTheme(
    darkTheme: Boolean = false,
    glassConfig: AppleGlassConfig = AppleGlassConfig(),
    content: @Composable () -> Unit
) {
    val appleColors = if (darkTheme) DarkAppleColors else LightAppleColors
    val m3Scheme = if (darkTheme) {
        darkColorScheme(
            primary = appleColors.accent,
            onPrimary = appleColors.onAccent,
            primaryContainer = appleColors.mintSurface,
            onPrimaryContainer = appleColors.accentTextOnTint,
            background = appleColors.background,
            onBackground = appleColors.ink,
            surface = appleColors.surface,
            onSurface = appleColors.ink,
            surfaceVariant = appleColors.chipNeutral,
            onSurfaceVariant = appleColors.secondary,
            outline = appleColors.border,
            outlineVariant = appleColors.divider,
            error = appleColors.danger,
            onError = appleColors.onAccent,
            inverseSurface = appleColors.ink,
            inverseOnSurface = appleColors.background
        )
    } else {
        lightColorScheme(
            primary = appleColors.accent,
            onPrimary = appleColors.onAccent,
            primaryContainer = appleColors.mintSurface,
            onPrimaryContainer = appleColors.accentTextOnTint,
            background = appleColors.background,
            onBackground = appleColors.ink,
            surface = appleColors.surface,
            onSurface = appleColors.ink,
            surfaceVariant = appleColors.chipNeutral,
            onSurfaceVariant = appleColors.secondary,
            outline = appleColors.border,
            outlineVariant = appleColors.divider,
            error = appleColors.danger,
            onError = appleColors.onAccent,
            inverseSurface = appleColors.ink,
            inverseOnSurface = appleColors.background
        )
    }

    CompositionLocalProvider(
        LocalAppleColors provides appleColors,
        LocalAppleGlassConfig provides glassConfig
    ) {
        MaterialTheme(
            colorScheme = m3Scheme,
            typography = AppleTypography,
            content = content
        )
    }
}
