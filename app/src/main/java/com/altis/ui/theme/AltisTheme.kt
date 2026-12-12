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
    page = Color(0xFFF3E4CC),
    card = Color(0xFFFBF6EE),
    raised = Color(0xFFE6D3B7),
    hairline = Color(0x244E321D),
    inkPrimary = Color(0xFF3D2514),
    inkSecondary = Color(0xFF6B523F),
    inkMuted = Color(0xFF8A715D),
    accent = Color(0xFF4E321D),
    onAccent = Color(0xFFFBF6EE),
    negative = Color(0xFFB42318)
)

val AltisDarkPalette = AltisPalette(
    page = Color(0xFF1A120D),
    card = Color(0xFF251B14),
    raised = Color(0xFF33251B),
    hairline = Color(0x24F3E4CC),
    inkPrimary = Color(0xFFF5E9D6),
    inkSecondary = Color(0xFFCBB69B),
    inkMuted = Color(0xFF9C856B),
    accent = Color(0xFFD9BC95),
    onAccent = Color(0xFF23170F),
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