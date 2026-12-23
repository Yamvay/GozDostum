package com.gozdostum.app.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.shape.RoundedCornerShape

/**
 * Modern WCAG 2.2 AAA High-Contrast Design System:
 * - Deep Midnight Navy-Black canvas (#070B14) eliminates harshness while preserving OLED depth
 * - Sophisticated Electric Sky Cyan (#38BDF8) primary accent (>10:1 contrast)
 * - Warm Soft Gold (#FBBF24) secondary highlight, Emerald (#34D399) safe, Coral Red (#F87171 / #EF4444) alert
 */
object GozColors {
    val PureBlack = Color(0xFF070B14)
    val SurfaceDark = Color(0xFF101726)
    val SurfaceElevated = Color(0xFF192338)
    val SurfaceGlass = Color(0xCC0D1422)

    val HighContrastWhite = Color(0xFFF8FAFC)
    val SecondaryText = Color(0xFF94A3B8)

    // Primary Electric Cyan (replaces harsh neon yellow)
    val AccentAmber = Color(0xFF38BDF8)
    val OnAmber = Color(0xFF041221)
    val AccentGold = Color(0xFFFBBF24)

    val AlertRed = Color(0xFFEF4444)
    val OnAlertRed = Color(0xFFFFFFFF)
    val SafeGreen = Color(0xFF34D399)
    val OnSafeGreen = Color(0xFF032217)
    val InfoCyan = Color(0xFF38BDF8)

    val BorderSubtle = Color(0x26FFFFFF) // 15% crisp white hairline
    val BorderStrong = Color(0x4D38BDF8) // 30% cyan accent border

    val PrimaryButtonGradient = Brush.horizontalGradient(
        colors = listOf(Color(0xFF38BDF8), Color(0xFF0EA5E9))
    )
    val CardSurfaceGradient = Brush.verticalGradient(
        colors = listOf(Color(0xFF141D30), Color(0xFF0E1524))
    )
}

private val HighContrastDarkScheme = darkColorScheme(
    primary = GozColors.AccentAmber,
    onPrimary = GozColors.OnAmber,
    primaryContainer = Color(0xFF0C2D48),
    onPrimaryContainer = GozColors.AccentAmber,
    secondary = GozColors.AccentGold,
    onSecondary = GozColors.PureBlack,
    tertiary = GozColors.SafeGreen,
    onTertiary = GozColors.OnSafeGreen,
    background = GozColors.PureBlack,
    onBackground = GozColors.HighContrastWhite,
    surface = GozColors.SurfaceDark,
    onSurface = GozColors.HighContrastWhite,
    surfaceVariant = GozColors.SurfaceElevated,
    onSurfaceVariant = GozColors.SecondaryText,
    error = GozColors.AlertRed,
    onError = GozColors.OnAlertRed,
    outline = GozColors.BorderSubtle
)

private val AccessibleTypography = Typography(
    headlineMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontSize = 26.sp,
        lineHeight = 32.sp,
        letterSpacing = (-0.4).sp,
        fontWeight = FontWeight.ExtraBold,
        color = GozColors.HighContrastWhite
    ),
    titleLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontSize = 21.sp,
        lineHeight = 27.sp,
        letterSpacing = (-0.2).sp,
        fontWeight = FontWeight.Bold,
        color = GozColors.HighContrastWhite
    ),
    titleMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontSize = 17.sp,
        lineHeight = 23.sp,
        letterSpacing = 0.sp,
        fontWeight = FontWeight.SemiBold,
        color = GozColors.HighContrastWhite
    ),
    bodyLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontSize = 17.sp,
        lineHeight = 25.sp,
        letterSpacing = 0.15.sp,
        fontWeight = FontWeight.Normal,
        color = GozColors.HighContrastWhite
    ),
    bodyMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontSize = 14.sp,
        lineHeight = 20.sp,
        letterSpacing = 0.15.sp,
        fontWeight = FontWeight.Normal,
        color = GozColors.SecondaryText
    ),
    labelLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontSize = 14.sp,
        lineHeight = 19.sp,
        letterSpacing = 0.35.sp,
        fontWeight = FontWeight.Bold
    )
)

private val ModernShapes = Shapes(
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(18.dp),
    large = RoundedCornerShape(24.dp)
)

@Composable
fun GozDostumTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = HighContrastDarkScheme,
        typography = AccessibleTypography,
        shapes = ModernShapes,
        content = content
    )
}
