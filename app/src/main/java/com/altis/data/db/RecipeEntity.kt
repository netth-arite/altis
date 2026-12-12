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
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val title: String,
    val ingredientsJson: String,
    val stepsJson: String,
    val rawCaption: String,
    val createdAt: Long = System.currentTimeMillis(),
    val calories: Int? = null,
    val proteinGrams: Int? = null,
    val carbsGrams: Int? = null,
    val fatGrams: Int? = null
)

fun ParsedRecipe.toEntity(id: Long = 0L, createdAt: Long = System.currentTimeMillis()): RecipeEntity {
    val ingArray = JSONArray()
    ingredients.forEach { item ->
        ingArray.put(
            JSONObject().apply {
                put("amount", item.amount ?: JSONObject.NULL)
                put("unit", item.unit)
                put("name", item.name)
            }
        )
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
        fatGrams = nutrition?.fatGrams
    )
}

fun RecipeEntity.toParsedRecipe(): ParsedRecipe {
    val ingList = mutableListOf<IngredientItem>()
    val ingArray = JSONArray(ingredientsJson)
    for (i in 0 until ingArray.length()) {
        val obj = ingArray.getJSONObject(i)
        ingList += IngredientItem(
            amount = if (obj.isNull("amount")) null else obj.getDouble("amount"),
            unit = obj.optString("unit", ""),
            name = obj.optString("name", "")
        )
    }

    val stepsList = mutableListOf<String>()
    val stepsArray = JSONArray(stepsJson)
    for (i in 0 until stepsArray.length()) {
        stepsList += stepsArray.getString(i)
    }

    val nutritionInfo = if (
        calories != null &&
        proteinGrams != null &&
        carbsGrams != null &&
        fatGrams != null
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
        nutrition = nutritionInfo
    )
}

