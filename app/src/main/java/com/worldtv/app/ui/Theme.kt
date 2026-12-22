package com.worldtv.app.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

object WorldColors {
    val Background = Color(0xFF070B14)
    val Surface = Color(0xFF111A2E)
    val SurfaceVariant = Color(0xFF1A2540)
    val SurfaceHigh = Color(0xFF253558)
    val Accent = Color(0xFF4F8CFF)
    val Accent2 = Color(0xFF22D3EE)
    val OnAccent = Color(0xFF04122B)
    val TextPrimary = Color(0xFFF4F7FF)
    val TextSecondary = Color(0xFF9DB0D0)
    val Success = Color(0xFF34D399)
    val Warning = Color(0xFFFBBF24)
    val Gold = Color(0xFFFBBF24)
    val Live = Color(0xFFFF4D5A)
    val Error = Color(0xFFF87171)
    val Outline = Color(0xFF2A3A5C)
}

private val WorldDarkColors = darkColorScheme(
    primary = WorldColors.Accent,
    onPrimary = WorldColors.OnAccent,
    secondary = WorldColors.Accent2,
    onSecondary = WorldColors.OnAccent,
    background = WorldColors.Background,
    onBackground = WorldColors.TextPrimary,
    surface = WorldColors.Surface,
    onSurface = WorldColors.TextPrimary,
    surfaceVariant = WorldColors.SurfaceVariant,
    onSurfaceVariant = WorldColors.TextSecondary,
    outline = WorldColors.Outline,
    error = WorldColors.Error,
)

/** Larger type than phone defaults: the viewer sits metres away from the screen. */
private val WorldTypography = Typography(
    displayLarge = TextStyle(fontSize = 38.sp, fontWeight = FontWeight.Black),
    headlineLarge = TextStyle(fontSize = 30.sp, fontWeight = FontWeight.Bold),
    headlineMedium = TextStyle(fontSize = 23.sp, fontWeight = FontWeight.SemiBold),
    titleLarge = TextStyle(fontSize = 20.sp, fontWeight = FontWeight.SemiBold),
    titleMedium = TextStyle(fontSize = 17.sp, fontWeight = FontWeight.Medium),
    bodyLarge = TextStyle(fontSize = 17.sp),
    bodyMedium = TextStyle(fontSize = 15.sp),
    bodySmall = TextStyle(fontSize = 13.sp),
    labelLarge = TextStyle(fontSize = 15.sp, fontWeight = FontWeight.SemiBold),
    labelMedium = TextStyle(fontSize = 13.sp, fontWeight = FontWeight.Medium),
)

@Composable
fun WorldTvTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = WorldDarkColors,
        typography = WorldTypography,
        content = content,
    )
}
