package com.altis.domain

data class NutritionInfo(
    val calories: Int,
    val proteinGrams: Int,
    val carbsGrams: Int,
    val fatGrams: Int
)

data class ParsedRecipe(
    val title: String,
    val ingredients: List<IngredientItem>,
    val steps: List<String>,
    val rawCaption: String,
    val nutrition: NutritionInfo? = null
)

object OfflineRecipeParser {
    private val quantityLead = Regex(
        """^\s*([-•*]|\d+\s+\d+/\d+|\d+/\d+|\d+(?:\.\d+)?)\s*(g|kg|mg|ml|l|cups?|tbsp|tsp|tablespoons?|teaspoons?|oz|lbs?|pinch|cloves?|slices?|pack|packet)?\b""",
        RegexOption.IGNORE_CASE
    )
    private val stepPrefix = Regex("""^\s*(?:step\s*\d+[:.)-]?|\d+[.)])\s+""", RegexOption.IGNORE_CASE)
    private val cookingVerb = Regex(
        """\b(chop|dice|slice|mince|heat|preheat|whisk|stir|mix|fold|saute|sauté|boil|simmer|bake|roast|fry|grill|marinate|combine|add|pour|serve|season)\b""",
        RegexOption.IGNORE_CASE
    )

    fun parse(caption: String): ParsedRecipe {
        val lines = caption
            .replace("\r\n", "\n")
            .lines()
            .map { it.trim() }
            .filter { line ->
                line.isNotBlank() &&
                    !line.startsWith("#") &&
                    !line.startsWith("http://") &&
                    !line.startsWith("https://")
            }

        val title = lines.firstOrNull()?.take(80)?.ifBlank { "Untitled recipe" } ?: "Untitled recipe"
        val body = if (lines.size > 1) lines.drop(1) else lines

        val rawIngredients = mutableListOf<String>()
        val steps = mutableListOf<String>()
        var section: String? = null

        for (line in body) {
            val lower = line.lowercase()
            when {
                lower.startsWith("ingredient") -> {
                    section = "ingredients"
                    continue
                }
                lower.startsWith("step") || lower.startsWith("method") || lower.startsWith("instruction") -> {
                    section = "steps"
                    continue
                }
            }

            val clean = line.removePrefix("-").removePrefix("•").removePrefix("*").trim()
            if (clean.isBlank()) continue

            when {
                section == "ingredients" -> rawIngredients += clean
                section == "steps" -> steps += stepPrefix.replace(clean, "")
                stepPrefix.containsMatchIn(line) -> steps += stepPrefix.replace(clean, "")
                quantityLead.containsMatchIn(line) && clean.length <= 90 -> rawIngredients += clean
                cookingVerb.containsMatchIn(clean) -> steps += clean
                rawIngredients.isEmpty() && clean.length <= 70 -> rawIngredients += clean
                else -> steps += clean
            }
        }

        return ParsedRecipe(
            title = title,
            ingredients = rawIngredients.distinct().map(IngredientScaler::parseLine),
            steps = steps.distinct(),
            rawCaption = caption.trim()
        )
    }
}

