package com.altis.domain

import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt

data class IngredientItem(
    val amount: Double?,
    val unit: String,
    val name: String
) {
    fun formattedQuantity(multiplier: Double): String {
        if (amount == null) return "—"
        val scaled = amount * multiplier
        val number = formatQuantity(scaled)
        return if (unit.isBlank()) number else "$number$unit"
    }
}

object IngredientScaler {
    private val linePattern = Regex(
        """^\s*(\d+\s+\d+/\d+|\d+/\d+|\d+(?:\.\d+)?)\s*(kg|mg|g|ml|l|cups?|tbsp|tsp|tablespoons?|teaspoons?|oz|lbs?|cloves?|slices?|pieces?|pcs|pinch)?\b[\s:-]*(.+)$""",
        RegexOption.IGNORE_CASE
    )

    fun parseLine(raw: String): IngredientItem {
        val cleaned = raw.trim()
        val match = linePattern.find(cleaned) ?: return IngredientItem(
            amount = null,
            unit = "",
            name = cleaned
        )
        val rawNumber = match.groupValues[1]
        val unit = normalizeUnit(match.groupValues[2])
        val name = match.groupValues[3].trim()
        return IngredientItem(
            amount = parseNumber(rawNumber),
            unit = unit,
            name = name.ifBlank { cleaned }
        )
    }

    private fun parseNumber(token: String): Double? {
        val parts = token.trim().split(Regex("\\s+"))
        var total = 0.0
        for (part in parts) {
            if (part.contains("/")) {
                val frac = part.split("/")
                val num = frac.getOrNull(0)?.toDoubleOrNull() ?: return null
                val den = frac.getOrNull(1)?.toDoubleOrNull() ?: return null
                if (den == 0.0) return null
                total += num / den
            } else {
                total += part.toDoubleOrNull() ?: return null
            }
        }
        return total
    }

    private fun normalizeUnit(raw: String): String = when (raw.lowercase(Locale.US)) {
        "tablespoon", "tablespoons" -> "tbsp"
        "teaspoon", "teaspoons" -> "tsp"
        "cups" -> "cup"
        "lbs" -> "lb"
        "pieces" -> "pcs"
        else -> raw.lowercase(Locale.US)
    }
}

private fun formatQuantity(value: Double): String {
    val rounded = (value * 100.0).roundToInt() / 100.0
    if (abs(rounded - rounded.roundToInt()) < 0.01) {
        return rounded.roundToInt().toString()
    }
    return String.format(Locale.US, "%.2f", rounded).trimEnd('0').trimEnd('.')
}

