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
    amoledBg = Color(0xFF05070A),
    surfaceDark = Color(0xFF0D1117),
    surfaceElevated = Color(0xFF161B22),
    borderSubtle = Color(0xFF262C36),
    ch1Yellow = Color(0xFFFFD54F),
    ch2Cyan = Color(0xFF4FC3F7),
    triggerCoral = Color(0xFFFF7043),
    runGreen = Color(0xFF4CAF50),
    stopRed = Color(0xFFEF5350),
    accentBlue = Color(0xFF58A6FF),
    textPrimary = Color(0xFFF0F6FC),
    textMuted = Color(0xFF8B949E)
)

val LightZoyiPalette = ZoyiPalette(
    amoledBg = Color(0xFFF1F5F9),
    surfaceDark = Color(0xFFFFFFFF),
    surfaceElevated = Color(0xFFE2E8F0),
    borderSubtle = Color(0xFFCBD5E1),
    ch1Yellow = Color(0xFFD97706),
    ch2Cyan = Color(0xFF0284C7),
    triggerCoral = Color(0xFFEA580C),
    runGreen = Color(0xFF16A34A),
    stopRed = Color(0xFFDC2626),
    accentBlue = Color(0xFF2563EB),
    textPrimary = Color(0xFF0F172A),
    textMuted = Color(0xFF64748B)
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
