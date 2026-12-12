package com.altis.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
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
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

@Immutable
data class AltisPalette(
    val page: Color,
    val card: Color,
    val raised: Color,
    val hairline: Color,
    val inkPrimary: Color,
    val inkSecondary: Color,
    val inkMuted: Color,
    val accent: Color,
    val onAccent: Color,
    val negative: Color
)

val AltisLightPalette = AltisPalette(
    page = Color(0xFFF7F4EE),
    card = Color(0xFFFDFBF7),
    raised = Color(0xFFEFE9DF),
    hairline = Color(0x141F1B16),
    inkPrimary = Color(0xFF1F1B16),
    inkSecondary = Color(0xFF5E554A),
    inkMuted = Color(0xFF7B7266),
    accent = Color(0xFFB84A27),
    onAccent = Color(0xFFFDFBF7),
    negative = Color(0xFFDC2626)
)

val AltisDarkPalette = AltisPalette(
    page = Color(0xFF161513),
    card = Color(0xFF1C1A18),
    raised = Color(0xFF262421),
    hairline = Color(0x14EFE9DE),
    inkPrimary = Color(0xFFEFE9DE),
    inkSecondary = Color(0xFFAAA398),
    inkMuted = Color(0xFF8A847A),
    accent = Color(0xFFE07A52),
    onAccent = Color(0xFF12110F),
    negative = Color(0xFFE5484D)
)

val LocalAltisPalette = staticCompositionLocalOf { AltisLightPalette }

val AltisMonoFigure = TextStyle(
    fontFamily = FontFamily.Monospace,
    fontWeight = FontWeight.Normal,
    fontSize = 13.sp,
    lineHeight = 20.sp,
    fontFeatureSettings = "tnum"
)

private val AltisTypography = Typography(
    headlineSmall = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Medium,
        fontSize = 24.sp,
        lineHeight = 28.sp
    ),
    titleMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Medium,
        fontSize = 16.sp,
        lineHeight = 22.sp
    ),
    bodyMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Normal,
        fontSize = 15.sp,
        lineHeight = 22.sp
    ),
    bodySmall = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Normal,
        fontSize = 13.sp,
        lineHeight = 18.sp
    ),
    labelMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Medium,
        fontSize = 14.sp,
        lineHeight = 20.sp
    )
)

@Composable
fun AltisTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit
) {
    val palette = if (darkTheme) AltisDarkPalette else AltisLightPalette
    val materialColors = if (darkTheme) {
        darkColorScheme(
            primary = palette.accent,
            onPrimary = palette.onAccent,
            background = palette.page,
            onBackground = palette.inkPrimary,
            surface = palette.card,
            onSurface = palette.inkPrimary,
            surfaceVariant = palette.raised,
            onSurfaceVariant = palette.inkSecondary,
            outline = palette.hairline,
            error = palette.negative
        )
    } else {
        lightColorScheme(
            primary = palette.accent,
            onPrimary = palette.onAccent,
            background = palette.page,
            onBackground = palette.inkPrimary,
            surface = palette.card,
            onSurface = palette.inkPrimary,
            surfaceVariant = palette.raised,
            onSurfaceVariant = palette.inkSecondary,
            outline = palette.hairline,
            error = palette.negative
        )
    }

    CompositionLocalProvider(LocalAltisPalette provides palette) {
        MaterialTheme(
            colorScheme = materialColors,
            typography = AltisTypography,
            content = content
        )
    }
}

