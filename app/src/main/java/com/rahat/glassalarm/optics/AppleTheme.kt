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
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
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
    val danger: Color
)

private val LightAppleColors = AppleColors(
    isLight = true,
    background = Color(0xFFF2F2F7),
    settingsBackdrop = Color(0xFFF2F2F7),
    surface = Color(0xFFFFFFFF),
    cardActiveTop = Color(0xFFFFFFFF),
    cardActiveBottom = Color(0xFFFFFFFF),
    mintSurface = Color(0xFFFFF4E5),
    chipNeutral = Color(0xFFE9E9EB),
    ink = Color(0xFF000000),
    secondary = Color(0x993C3C43),
    border = Color(0x1F000000),
    borderActive = Color(0x59FF9500),
    divider = Color(0x1A000000),
    accent = Color(0xFFFF9500),
    accentTextOnTint = Color(0xFFC93400),
    puck = Color(0xFFFFE9CC),
    sliderInactiveTrack = Color(0xFFE5E5EA),
    danger = Color(0xFFFF3B30)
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
    secondary = Color(0x99EBEBF5),
    border = Color(0x2EFFFFFF),
    borderActive = Color(0x59FF9F0A),
    divider = Color(0x24FFFFFF),
    accent = Color(0xFFFF9F0A),
    accentTextOnTint = Color(0xFFFFB340),
    puck = Color(0xFF3A2A14),
    sliderInactiveTrack = Color(0xFF38383A),
    danger = Color(0xFFFF453A)
)

private val AppleTypography = Typography(
    headlineLarge = TextStyle(fontSize = 34.sp, lineHeight = 44.sp, fontWeight = FontWeight.Bold),
    titleLarge = TextStyle(fontSize = 22.sp, lineHeight = 29.sp, fontWeight = FontWeight.Bold),
    titleMedium = TextStyle(fontSize = 17.sp, lineHeight = 22.sp, fontWeight = FontWeight.SemiBold),
    bodyLarge = TextStyle(fontSize = 17.sp, lineHeight = 22.sp),
    bodyMedium = TextStyle(fontSize = 15.sp, lineHeight = 20.sp),
    labelMedium = TextStyle(fontSize = 13.sp, lineHeight = 17.sp, fontWeight = FontWeight.SemiBold),
    labelSmall = TextStyle(fontSize = 12.sp, lineHeight = 16.sp)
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
            onPrimary = Color.White,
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
            typography = AppleTypography,
            content = content
        )
    }
}
