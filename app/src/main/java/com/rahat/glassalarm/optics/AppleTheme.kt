package com.rahat.glassalarm.optics

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color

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
    val danger: Color
)

private val LightAppleColors = AppleColors(
    isLight = true,
    background = Color(0xFFFFFFFF),
    settingsBackdrop = Color(0xFFF6F8F7),
    surface = Color(0xFFFFFFFF),
    cardActiveTop = Color(0xFFF2FBF4),
    cardActiveBottom = Color(0xFFEAF6EE),
    mintSurface = Color(0xFFE6F6EC),
    chipNeutral = Color(0xFFF1F4F2),
    ink = Color(0xFF111A15),
    secondary = Color(0xFF5F6E65),
    border = Color(0x14000000),
    borderActive = Color(0x5200C853),
    divider = Color(0x12000000),
    accent = Color(0xFF00C853),
    accentTextOnTint = Color(0xFF008A3A),
    puck = Color(0xFFE6F6EC),
    sliderInactiveTrack = Color(0xFFE3ECE6),
    danger = Color(0xFFE53935)
)

private val DarkAppleColors = AppleColors(
    isLight = false,
    background = Color(0xFF0B0F0D),
    settingsBackdrop = Color(0xFF0B0F0D),
    surface = Color(0xFF141B17),
    cardActiveTop = Color(0xFF13281C),
    cardActiveBottom = Color(0xFF0F2016),
    mintSurface = Color(0xFF173322),
    chipNeutral = Color(0xFF1E2622),
    ink = Color(0xFFEEF4F0),
    secondary = Color(0xFF9CB0A3),
    border = Color(0x20FFFFFF),
    borderActive = Color(0x6600E676),
    divider = Color(0x16FFFFFF),
    accent = Color(0xFF00E676),
    accentTextOnTint = Color(0xFF69F0AE),
    puck = Color(0xFF1A3A27),
    sliderInactiveTrack = Color(0xFF2E3D35),
    danger = Color(0xFFFF5252)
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
            background = appleColors.background,
            surface = appleColors.surface,
            onPrimary = Color(0xFF00210D),
            onBackground = appleColors.ink,
            onSurface = appleColors.ink
        )
    } else {
        lightColorScheme(
            primary = appleColors.accent,
            background = appleColors.background,
            surface = appleColors.surface,
            onPrimary = Color.White,
            onBackground = appleColors.ink,
            onSurface = appleColors.ink
        )
    }

    CompositionLocalProvider(
        LocalAppleColors provides appleColors,
        LocalAppleGlassConfig provides glassConfig
    ) {
        MaterialTheme(
            colorScheme = m3Scheme,
            content = content
        )
    }
}
