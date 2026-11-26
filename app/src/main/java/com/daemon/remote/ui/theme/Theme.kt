package com.daemon.remote.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

private val DaemonColors = darkColorScheme(
    primary = MicFab,
    onPrimary = Snow,
    primaryContainer = OrbEdge,
    onPrimaryContainer = Snow,
    secondary = InkSoft,
    onSecondary = CanvasLilac,
    background = CanvasLilac,
    onBackground = InkDeep,
    surface = GlassWhite,
    onSurface = InkDeep,
    onSurfaceVariant = Mist,
    error = Danger,
    onError = Snow,
)

private val DaemonTypography = Typography(
    displayLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Bold,
        fontSize = 28.sp,
        lineHeight = 34.sp,
        letterSpacing = (-0.3).sp,
        color = InkDeep,
    ),
    headlineMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 22.sp,
        color = InkDeep,
    ),
    titleLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 17.sp,
        color = InkDeep,
    ),
    bodyLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Normal,
        fontSize = 16.sp,
        lineHeight = 22.sp,
        color = InkDeep,
    ),
    bodyMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontSize = 14.sp,
        color = Mist,
    ),
    labelLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Medium,
        fontSize = 14.sp,
        letterSpacing = 0.2.sp,
        color = InkSoft,
    ),
)

@Composable
fun DaemonTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = DaemonColors,
        typography = DaemonTypography,
        content = content,
    )
}
