package com.altis.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.altis.domain.NutritionInfo
import com.altis.ui.theme.AltisMonoFigure
import com.altis.ui.theme.LocalAltisPalette
import kotlin.math.roundToInt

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

    val scaleLabel = if (scale == 0.5) "0.5x" else "${scale.toInt()}x"

    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.Bottom
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = "Nutrition estimate",
                    style = MaterialTheme.typography.titleMedium,
                    color = palette.inkPrimary
                )
                Text(
                    text = "Batch scale $scaleLabel",
                    style = MaterialTheme.typography.bodySmall,
                    color = palette.inkMuted
                )
            }
            Text(
                text = "$calories kcal",
                style = MaterialTheme.typography.headlineSmall.copy(
                    fontFeatureSettings = "tnum"
                ),
                color = palette.inkPrimary
            )
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(8.dp)
                .clip(RoundedCornerShape(4.dp))
                .background(palette.raised),
            horizontalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            if (proteinShare > 0.01f) {
                Box(
                    modifier = Modifier
                        .weight(proteinShare)
                        .fillMaxHeight()
                        .background(palette.accent)
                )
            }
            if (carbsShare > 0.01f) {
                Box(
                    modifier = Modifier
                        .weight(carbsShare)
                        .fillMaxHeight()
                        .background(palette.inkSecondary)
                )
            }
            if (fatShare > 0.01f) {
                Box(
                    modifier = Modifier
                        .weight(fatShare)
                        .fillMaxHeight()
                        .background(palette.inkMuted.copy(alpha = 0.5f))
                )
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            MacroColumn(
                label = "Protein",
                grams = protein,
                percent = (proteinShare * 100f).roundToInt(),
                dotColor = palette.accent
            )
            MacroColumn(
                label = "Carbs",
                grams = carbs,
                percent = (carbsShare * 100f).roundToInt(),
                dotColor = palette.inkSecondary
            )
            MacroColumn(
                label = "Fat",
                grams = fat,
                percent = (fatShare * 100f).roundToInt(),
                dotColor = palette.inkMuted.copy(alpha = 0.5f)
            )
        }
    }
}

@Composable
private fun MacroColumn(
    label: String,
    grams: Int,
    percent: Int,
    dotColor: Color
) {
    val palette = LocalAltisPalette.current
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(6.dp)
                    .clip(CircleShape)
                    .background(dotColor)
            )
            Text(
                text = label,
                style = MaterialTheme.typography.bodySmall,
                color = palette.inkSecondary
            )
        }
        Text(
            text = "${grams}g · $percent%",
            style = AltisMonoFigure,
            color = palette.inkPrimary
        )
    }
}

