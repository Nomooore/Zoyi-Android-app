package com.zoyi.openosc.ui.theme

import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

@Immutable
data class ZoyiPalette(
    val amoledBg: Color,
    val surfaceDark: Color,
    val surfaceElevated: Color,
    val borderSubtle: Color,
    val ch1Yellow: Color,
    val ch2Cyan: Color,
    val triggerCoral: Color,
    val runGreen: Color,
    val stopRed: Color,
    val accentBlue: Color,
    val textPrimary: Color,
    val textMuted: Color
)

val DarkZoyiPalette = ZoyiPalette(
    amoledBg = Color(0xFF06080D),
    surfaceDark = Color(0xFF0E121B),
    surfaceElevated = Color(0xFF171D2A),
    borderSubtle = Color(0xFF252E3F),
    ch1Yellow = Color(0xFFFFCA28),
    ch2Cyan = Color(0xFF26C6DA),
    triggerCoral = Color(0xFFFF6E4A),
    runGreen = Color(0xFF00E676),
    stopRed = Color(0xFFFF5252),
    accentBlue = Color(0xFF5C8DFF),
    textPrimary = Color(0xFFF3F6FC),
    textMuted = Color(0xFF8C97AB)
)

val LightZoyiPalette = ZoyiPalette(
    amoledBg = Color(0xFFF3F5FA),
    surfaceDark = Color(0xFFFFFFFF),
    surfaceElevated = Color(0xFFE9EEF7),
    borderSubtle = Color(0xFFD2DAE8),
    ch1Yellow = Color(0xFFC67F00),
    ch2Cyan = Color(0xFF008394),
    triggerCoral = Color(0xFFD94A26),
    runGreen = Color(0xFF0B9E56),
    stopRed = Color(0xFFD93025),
    accentBlue = Color(0xFF2563EB),
    textPrimary = Color(0xFF0F172A),
    textMuted = Color(0xFF60708A)
)

val LocalZoyiPalette = staticCompositionLocalOf { DarkZoyiPalette }

object ZoyiColors {
    val AmoledBg: Color @Composable @ReadOnlyComposable get() = LocalZoyiPalette.current.amoledBg
    val SurfaceDark: Color @Composable @ReadOnlyComposable get() = LocalZoyiPalette.current.surfaceDark
    val SurfaceElevated: Color @Composable @ReadOnlyComposable get() = LocalZoyiPalette.current.surfaceElevated
    val BorderSubtle: Color @Composable @ReadOnlyComposable get() = LocalZoyiPalette.current.borderSubtle

    val Ch1Yellow: Color @Composable @ReadOnlyComposable get() = LocalZoyiPalette.current.ch1Yellow
    val Ch2Cyan: Color @Composable @ReadOnlyComposable get() = LocalZoyiPalette.current.ch2Cyan
    val TriggerCoral: Color @Composable @ReadOnlyComposable get() = LocalZoyiPalette.current.triggerCoral
    val RunGreen: Color @Composable @ReadOnlyComposable get() = LocalZoyiPalette.current.runGreen
    val StopRed: Color @Composable @ReadOnlyComposable get() = LocalZoyiPalette.current.stopRed
    val AccentBlue: Color @Composable @ReadOnlyComposable get() = LocalZoyiPalette.current.accentBlue
    val TextPrimary: Color @Composable @ReadOnlyComposable get() = LocalZoyiPalette.current.textPrimary
    val TextMuted: Color @Composable @ReadOnlyComposable get() = LocalZoyiPalette.current.textMuted
}

private val ZoyiDarkScheme = darkColorScheme(
    primary = DarkZoyiPalette.accentBlue,
    secondary = DarkZoyiPalette.ch2Cyan,
    tertiary = DarkZoyiPalette.ch1Yellow,
    background = DarkZoyiPalette.amoledBg,
    surface = DarkZoyiPalette.surfaceDark,
    surfaceVariant = DarkZoyiPalette.surfaceElevated,
    onBackground = DarkZoyiPalette.textPrimary,
    onSurface = DarkZoyiPalette.textPrimary,
    onSurfaceVariant = DarkZoyiPalette.textMuted,
    outline = DarkZoyiPalette.borderSubtle
)

private val ZoyiLightScheme = lightColorScheme(
    primary = LightZoyiPalette.accentBlue,
    secondary = LightZoyiPalette.ch2Cyan,
    tertiary = LightZoyiPalette.ch1Yellow,
    background = LightZoyiPalette.amoledBg,
    surface = LightZoyiPalette.surfaceDark,
    surfaceVariant = LightZoyiPalette.surfaceElevated,
    onBackground = LightZoyiPalette.textPrimary,
    onSurface = LightZoyiPalette.textPrimary,
    onSurfaceVariant = LightZoyiPalette.textMuted,
    outline = LightZoyiPalette.borderSubtle
)

val ZoyiTypography = Typography(
    displayLarge = TextStyle(
        fontFamily = FontFamily.Monospace,
        fontWeight = FontWeight.Bold,
        fontSize = 48.sp,
        fontFeatureSettings = "tnum"
    ),
    titleMedium = TextStyle(
        fontWeight = FontWeight.SemiBold,
        fontSize = 15.sp
    ),
    labelMedium = TextStyle(
        fontFamily = FontFamily.Monospace,
        fontWeight = FontWeight.Medium,
        fontSize = 12.sp,
        fontFeatureSettings = "tnum"
    ),
    bodySmall = TextStyle(
        fontSize = 12.sp
    )
)

@Composable
fun ZoyiOpenOscTheme(
    darkTheme: Boolean = true,
    content: @Composable () -> Unit
) {
    val palette = if (darkTheme) DarkZoyiPalette else LightZoyiPalette
    MaterialTheme(
        colorScheme = if (darkTheme) ZoyiDarkScheme else ZoyiLightScheme,
        typography = ZoyiTypography
    ) {
        CompositionLocalProvider(
            LocalZoyiPalette provides palette,
            LocalContentColor provides palette.textPrimary
        ) {
            content()
        }
    }
}
