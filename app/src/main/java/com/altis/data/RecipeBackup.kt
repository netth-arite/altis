package com.altis.data

import com.altis.data.db.RecipeEntity
import org.json.JSONArray
import org.json.JSONObject

object RecipeBackup {
    fun toJson(recipes: List<RecipeEntity>): String {
        val root = JSONObject()
        root.put("version", 2)
        val array = JSONArray()
        recipes.forEach { entity ->
            val obj = JSONObject()
            obj.put("title", entity.title)
            obj.put("ingredientsJson", entity.ingredientsJson)
            obj.put("stepsJson", entity.stepsJson)
            obj.put("rawCaption", entity.rawCaption)
            obj.put("createdAt", entity.createdAt)
            entity.calories?.let { obj.put("calories", it) }
            entity.proteinGrams?.let { obj.put("proteinGrams", it) }
            entity.carbsGrams?.let { obj.put("carbsGrams", it) }
            entity.fatGrams?.let { obj.put("fatGrams", it) }
            entity.imageUrl?.let { obj.put("imageUrl", it) }
            entity.sourceHandle?.let { obj.put("sourceHandle", it) }
            array.put(obj)
        }
        root.put("recipes", array)
        return root.toString(2)
    }

    fun fromJson(json: String): List<RecipeEntity> {
        val root = JSONObject(json)
        val array = root.getJSONArray("recipes")
        val list = mutableListOf<RecipeEntity>()
        for (i in 0 until array.length()) {
            val obj = array.getJSONObject(i)
            list += RecipeEntity(
                title = obj.optString("title", "Untitled recipe"),
                ingredientsJson = obj.optString("ingredientsJson", "[]"),
                stepsJson = obj.optString("stepsJson", "[]"),
                rawCaption = obj.optString("rawCaption", ""),
                createdAt = obj.optLong("createdAt", System.currentTimeMillis()),
                calories = if (obj.has("calories") && !obj.isNull("calories")) obj.optInt("calories") else null,
                proteinGrams = if (obj.has("proteinGrams") && !obj.isNull("proteinGrams")) obj.optInt("proteinGrams") else null,
                carbsGrams = if (obj.has("carbsGrams") && !obj.isNull("carbsGrams")) obj.optInt("carbsGrams") else null,
                fatGrams = if (obj.has("fatGrams") && !obj.isNull("fatGrams")) obj.optInt("fatGrams") else null,
                imageUrl = obj.optString("imageUrl", "").ifBlank { null },
                sourceHandle = obj.optString("sourceHandle", "").ifBlank { null }
            )
        }
        return list
    }
}