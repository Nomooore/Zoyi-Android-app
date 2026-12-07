package com.zoyi.openosc.ui.theme

import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

object ZoyiColors {
    val AmoledBg = Color(0xFF05070A)
    val SurfaceDark = Color(0xFF0D1117)
    val SurfaceElevated = Color(0xFF161B22)
    val BorderSubtle = Color(0xFF262C36)

    val Ch1Yellow = Color(0xFFFFD54F)
    val Ch2Cyan = Color(0xFF4FC3F7)
    val TriggerCoral = Color(0xFFFF7043)
    val RunGreen = Color(0xFF4CAF50)
    val StopRed = Color(0xFFEF5350)
    val AccentBlue = Color(0xFF58A6FF)
    val TextPrimary = Color(0xFFF0F6FC)
    val TextMuted = Color(0xFF8B949E)
}

private val ZoyiDarkScheme = darkColorScheme(
    primary = ZoyiColors.AccentBlue,
    secondary = ZoyiColors.Ch2Cyan,
    tertiary = ZoyiColors.Ch1Yellow,
    background = ZoyiColors.AmoledBg,
    surface = ZoyiColors.SurfaceDark,
    surfaceVariant = ZoyiColors.SurfaceElevated,
    onBackground = ZoyiColors.TextPrimary,
    onSurface = ZoyiColors.TextPrimary,
    onSurfaceVariant = ZoyiColors.TextMuted,
    outline = ZoyiColors.BorderSubtle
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
        fontSize = 12.sp,
        color = ZoyiColors.TextMuted
    )
)

@Composable
fun ZoyiOpenOscTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = ZoyiDarkScheme,
        typography = ZoyiTypography
    ) {
        CompositionLocalProvider(LocalContentColor provides ZoyiColors.TextPrimary) {
            content()
        }
    }
}
