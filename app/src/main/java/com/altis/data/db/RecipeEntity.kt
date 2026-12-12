package com.altis.data.db

import androidx.room.Entity
import androidx.room.PrimaryKey
import com.altis.domain.IngredientItem
import com.altis.domain.NutritionInfo
import com.altis.domain.ParsedRecipe
import org.json.JSONArray
import org.json.JSONObject

@Entity(tableName = "recipes")
data class RecipeEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val title: String,
    val ingredientsJson: String,
    val stepsJson: String,
    val rawCaption: String,
    val createdAt: Long = System.currentTimeMillis(),
    val calories: Int? = null,
    val proteinGrams: Int? = null,
    val carbsGrams: Int? = null,
    val fatGrams: Int? = null,
    val imageUrl: String? = null,
    val sourceHandle: String? = null
)

fun ParsedRecipe.toEntity(
    id: Long = 0L,
    createdAt: Long = System.currentTimeMillis()
): RecipeEntity {
    val ingArray = JSONArray()
    ingredients.forEach { item ->
        val obj = JSONObject()
        if (item.amount != null) obj.put("amount", item.amount)
        obj.put("unit", item.unit)
        obj.put("name", item.name)
        ingArray.put(obj)
    }
    val stepsArray = JSONArray(steps)
    return RecipeEntity(
        id = id,
        title = title,
        ingredientsJson = ingArray.toString(),
        stepsJson = stepsArray.toString(),
        rawCaption = rawCaption,
        createdAt = createdAt,
        calories = nutrition?.calories,
        proteinGrams = nutrition?.proteinGrams,
        carbsGrams = nutrition?.carbsGrams,
        fatGrams = nutrition?.fatGrams,
        imageUrl = imageUrl,
        sourceHandle = sourceHandle
    )
}

fun RecipeEntity.toParsedRecipe(): ParsedRecipe {
    val ingList = mutableListOf<IngredientItem>()
    val ingArray = runCatching { JSONArray(ingredientsJson) }.getOrDefault(JSONArray())
    for (i in 0 until ingArray.length()) {
        val obj = ingArray.optJSONObject(i) ?: continue
        val amount = if (obj.has("amount") && !obj.isNull("amount")) obj.optDouble("amount") else null
        ingList += IngredientItem(
            amount = amount,
            unit = obj.optString("unit", ""),
            name = obj.optString("name", "")
        )
    }

    val stepsList = mutableListOf<String>()
    val stepsArray = runCatching { JSONArray(stepsJson) }.getOrDefault(JSONArray())
    for (i in 0 until stepsArray.length()) {
        val step = stepsArray.optString(i).trim()
        if (step.isNotBlank()) stepsList += step
    }

    val nutritionInfo = if (
        calories != null && proteinGrams != null && carbsGrams != null && fatGrams != null
    ) {
        NutritionInfo(
            calories = calories,
            proteinGrams = proteinGrams,
            carbsGrams = carbsGrams,
            fatGrams = fatGrams
        )
    } else {
        null
    }

    return ParsedRecipe(
        title = title,
        ingredients = ingList,
        steps = stepsList,
        rawCaption = rawCaption,
        nutrition = nutritionInfo,
        imageUrl = imageUrl,
        sourceHandle = sourceHandle
    )
}