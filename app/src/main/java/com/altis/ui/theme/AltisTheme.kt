package com.altis.ui.theme

import android.app.Activity
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowCompat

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
    content: @Composable () -> Unit
) {
    val palette = AltisLightPalette
    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as? Activity)?.window ?: return@SideEffect
            val insetsController = WindowCompat.getInsetsController(window, view)
            insetsController.isAppearanceLightStatusBars = true
            insetsController.isAppearanceLightNavigationBars = true
        }
    }

    val materialColors = lightColorScheme(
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

    CompositionLocalProvider(LocalAltisPalette provides palette) {
        MaterialTheme(
            colorScheme = materialColors,
            typography = AltisTypography,
            content = content
        )
    }
}