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
    val nutrition: NutritionInfo? = null,
    val imageUrl: String? = null,
    val sourceHandle: String? = null
)

object OfflineRecipeParser {
    private val ingredientHeaders = listOf(
        "ingredients", "you'll need", "you will need", "what you need", "for the"
    )
    private val stepHeaders = listOf(
        "directions", "instructions", "method", "steps", "preparation", "how to make", "procedure"
    )
    private val leadingNumberRegex = Regex("""^\d+\s*[.)\-:]\s*""")
    private val leadingBulletRegex = Regex("""^[-•*▪▫►➤]\s*""")
    private val quantityStartRegex = Regex("""^(\d+(?:\.\d+)?(?:\s+\d+/\d+)?|\d+/\d+|[¼½¾⅓⅔⅛])\b""")

    fun parse(
        caption: String,
        imageUrl: String? = null,
        sourceHandle: String? = null
    ): ParsedRecipe {
        val lines = caption
            .replace("\r\n", "\n")
            .split("\n")
            .map { it.trim() }
            .filter { it.isNotBlank() && !isHashtagNoise(it) }

        val title = lines.firstOrNull()
            ?.removePrefix("#")
            ?.trim()
            ?.take(80)
            ?.ifBlank { "Untitled recipe" }
            ?: "Untitled recipe"

        val body = if (lines.size > 1) lines.drop(1) else lines
        val rawIngredients = mutableListOf<String>()
        val steps = mutableListOf<String>()
        var section: String? = null

        for (line in body) {
            val lower = line.lowercase().trimEnd(':')

            if (ingredientHeaders.any { lower == it || (lower.startsWith(it) && line.length < 40) }) {
                section = "ingredients"
                continue
            }
            if (stepHeaders.any { lower == it || (lower.startsWith(it) && line.length < 40) }) {
                section = "steps"
                continue
            }

            val cleanBullet = line.replace(leadingBulletRegex, "").trim()
            val cleanNumbered = cleanBullet.replace(leadingNumberRegex, "").trim()
            val hasLeadingStepNumber = leadingNumberRegex.containsMatchIn(cleanBullet)

            when (section) {
                "ingredients" -> {
                    if (cleanBullet.isNotBlank()) rawIngredients += cleanBullet
                }
                "steps" -> {
                    if (cleanNumbered.isNotBlank()) steps += cleanNumbered
                }
                else -> {
                    when {
                        hasLeadingStepNumber && cleanNumbered.length > 15 -> steps += cleanNumbered
                        quantityStartRegex.containsMatchIn(cleanBullet) && cleanBullet.length <= 90 -> {
                            rawIngredients += cleanBullet
                        }
                        cleanBullet.length > 65 -> steps += cleanNumbered
                        cleanBullet.isNotBlank() -> rawIngredients += cleanBullet
                    }
                }
            }
        }

        val parsedIngredients = rawIngredients
            .filter { it.isNotBlank() }
            .map { IngredientScaler.parseLine(it) }

        return ParsedRecipe(
            title = title,
            ingredients = parsedIngredients,
            steps = steps.filter { it.isNotBlank() },
            rawCaption = caption.trim(),
            imageUrl = imageUrl,
            sourceHandle = sourceHandle
        )
    }

    private fun isHashtagNoise(line: String): Boolean {
        val tokens = line.split(Regex("""\s+""")).filter { it.isNotBlank() }
        if (tokens.isEmpty()) return true
        val hashtagCount = tokens.count { it.startsWith("#") }
        return hashtagCount == tokens.size || (tokens.size >= 3 && hashtagCount >= tokens.size - 1)
    }
}