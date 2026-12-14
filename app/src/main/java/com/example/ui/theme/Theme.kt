package com.example.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color

@Immutable
data class GlassPalette(
    val isDark: Boolean,
    val canvas: Color,
    val mistTop: Color,
    val mistAccent: Color,
    val mistWarm: Color,
    val fill: Color,
    val fillElevated: Color,
    val fillSubtle: Color,
    val rimTop: Color,
    val rimBottom: Color,
    val innerSheenTop: Color,
    val shadow: Color,
    val divider: Color,
    val inkPrimary: Color,
    val inkSecondary: Color,
    val inkMuted: Color,
    val accent: Color,
    val accentSoft: Color,
    val success: Color,
    val danger: Color
)

private val LightGlassPalette = GlassPalette(
    isDark = false,
    canvas = SkyCanvasLight,
    mistTop = SkyMistTopLight,
    mistAccent = SkyMistAccentLight,
    mistWarm = SkyMistWarmLight,
    fill = GlassFillLight,
    fillElevated = GlassFillElevatedLight,
    fillSubtle = GlassFillSubtleLight,
    rimTop = GlassRimTopLight,
    rimBottom = GlassRimBottomLight,
    innerSheenTop = Color(0x88FFFFFF),
    shadow = GlassShadowLight,
    divider = Color(0x1F0C1524),
    inkPrimary = InkPrimaryLight,
    inkSecondary = InkSecondaryLight,
    inkMuted = InkMutedLight,
    accent = AccentBlueLight,
    accentSoft = Color(0x1C0A66E6),
    success = AccentEmeraldLight,
    danger = DangerRedLight
)

private val DarkGlassPalette = GlassPalette(
    isDark = true,
    canvas = SkyCanvasDark,
    mistTop = SkyMistTopDark,
    mistAccent = SkyMistAccentDark,
    mistWarm = SkyMistWarmDark,
    fill = GlassFillDark,
    fillElevated = GlassFillElevatedDark,
    fillSubtle = GlassFillSubtleDark,
    rimTop = GlassRimTopDark,
    rimBottom = GlassRimBottomDark,
    innerSheenTop = Color(0x28FFFFFF),
    shadow = GlassShadowDark,
    divider = Color(0x24FFFFFF),
    inkPrimary = InkPrimaryDark,
    inkSecondary = InkSecondaryDark,
    inkMuted = InkMutedDark,
    accent = AccentBlueDark,
    accentSoft = Color(0x2B54A8FF),
    success = AccentEmeraldDark,
    danger = DangerRedDark
)

val LocalGlassPalette = staticCompositionLocalOf { LightGlassPalette }

private val AeroLightColorScheme = lightColorScheme(
    primary = AccentBlueLight,
    onPrimary = Color.White,
    primaryContainer = Color(0xFFDCEBFF),
    onPrimaryContainer = Color(0xFF001C3B),
    secondary = AccentCyanLight,
    onSecondary = Color.White,
    background = SkyCanvasLight,
    onBackground = InkPrimaryLight,
    surface = Color(0xF5FFFFFF),
    onSurface = InkPrimaryLight,
    surfaceVariant = Color(0xFFE9EFF8),
    onSurfaceVariant = InkSecondaryLight,
    outline = Color(0x330C1524),
    error = DangerRedLight,
    onError = Color.White
)

private val AeroDarkColorScheme = darkColorScheme(
    primary = AccentBlueDark,
    onPrimary = Color(0xFF041428),
    primaryContainer = Color(0xFF10315C),
    onPrimaryContainer = Color(0xFFDCEBFF),
    secondary = AccentCyanDark,
    onSecondary = Color(0xFF041A29),
    background = SkyCanvasDark,
    onBackground = InkPrimaryDark,
    surface = Color(0xFF10192A),
    onSurface = InkPrimaryDark,
    surfaceVariant = Color(0xFF17243A),
    onSurfaceVariant = InkSecondaryDark,
    outline = Color(0x33FFFFFF),
    error = DangerRedDark,
    onError = Color(0xFF2B0707)
)

@Composable
fun AeroLogTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit
) {
    val colorScheme = if (darkTheme) AeroDarkColorScheme else AeroLightColorScheme
    val glassPalette = if (darkTheme) DarkGlassPalette else LightGlassPalette

    CompositionLocalProvider(LocalGlassPalette provides glassPalette) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = AeroLogTypography,
            content = content
        )
    }
}
