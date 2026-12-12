package com.altis.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.altis.domain.NutritionInfo
import com.altis.ui.theme.AltisMonoFigure
import com.altis.ui.theme.LocalAltisPalette
import kotlin.math.roundToInt

private val MacroProteinColor = Color(0xFF4E321D)
private val MacroCarbsColor = Color(0xFF9C5E35)
private val MacroFatColor = Color(0xFFC4925A)

@Composable
fun MacroBreakdownSection(
    nutrition: NutritionInfo,
    scale: Double
) {
    val palette = LocalAltisPalette.current
    val calories = (nutrition.calories * scale).roundToInt()
    val protein = (nutrition.proteinGrams * scale).roundToInt()
    val carbs = (nutrition.carbsGrams * scale).roundToInt()
    val fat = (nutrition.fatGrams * scale).roundToInt()

    val proteinKcal = (protein * 4f).coerceAtLeast(0f)
    val carbsKcal = (carbs * 4f).coerceAtLeast(0f)
    val fatKcal = (fat * 9f).coerceAtLeast(0f)
    val totalMacroKcal = (proteinKcal + carbsKcal + fatKcal).coerceAtLeast(1f)

    val proteinShare = (proteinKcal / totalMacroKcal).coerceIn(0f, 1f)
    val carbsShare = (carbsKcal / totalMacroKcal).coerceIn(0f, 1f)
    val fatShare = (fatKcal / totalMacroKcal).coerceIn(0f, 1f)
    val scaleLabel = if (scale % 1.0 == 0.0) "${scale.toInt()}x" else "${scale}x"

    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.Bottom
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = "$calories kcal",
                    style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.SemiBold),
                    color = palette.inkPrimary
                )
                Text(
                    text = "Estimated batch ($scaleLabel)",
                    style = MaterialTheme.typography.bodySmall,
                    color = palette.inkMuted
                )
            }
            Text(
                text = "AI estimate",
                style = AltisMonoFigure,
                color = palette.inkMuted
            )
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceEvenly
        ) {
            MacroRingColumn(
                label = "Protein",
                grams = "${protein}g",
                share = proteinShare,
                ringColor = MacroProteinColor
            )
            MacroRingColumn(
                label = "Carbs",
                grams = "${carbs}g",
                share = carbsShare,
                ringColor = MacroCarbsColor
            )
            MacroRingColumn(
                label = "Fat",
                grams = "${fat}g",
                share = fatShare,
                ringColor = MacroFatColor
            )
        }
    }
}

@Composable
private fun MacroRingColumn(
    label: String,
    grams: String,
    share: Float,
    ringColor: Color
) {
    val palette = LocalAltisPalette.current
    val pct = (share * 100f).roundToInt()

    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Box(
            modifier = Modifier.size(72.dp),
            contentAlignment = Alignment.Center
        ) {
            Canvas(modifier = Modifier.size(72.dp)) {
                val sw = 6.dp.toPx()
                drawArc(
                    color = palette.raised,
                    startAngle = 0f,
                    sweepAngle = 360f,
                    useCenter = false,
                    style = Stroke(width = sw, cap = StrokeCap.Round)
                )
                drawArc(
                    color = ringColor,
                    startAngle = -90f,
                    sweepAngle = (360f * share).coerceAtLeast(8f),
                    useCenter = false,
                    style = Stroke(width = sw, cap = StrokeCap.Round)
                )
            }
            Text(
                text = grams,
                style = AltisMonoFigure.copy(fontWeight = FontWeight.SemiBold),
                color = palette.inkPrimary
            )
        }
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Medium),
            color = palette.inkPrimary
        )
        Text(
            text = "$pct%",
            style = AltisMonoFigure,
            color = palette.inkMuted
        )
    }
}