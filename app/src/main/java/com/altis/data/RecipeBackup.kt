package com.altis.data

import com.altis.data.db.RecipeEntity
import org.json.JSONArray
import org.json.JSONObject

object RecipeBackup {
    fun toJson(recipes: List<RecipeEntity>): String {
        val root = JSONObject()
        root.put("version", 1)
        val array = JSONArray()
        recipes.forEach { r ->
            array.put(
                JSONObject().apply {
                    put("title", r.title)
                    put("ingredientsJson", r.ingredientsJson)
                    put("stepsJson", r.stepsJson)
                    put("rawCaption", r.rawCaption)
                    put("createdAt", r.createdAt)
                    put("calories", r.calories ?: JSONObject.NULL)
                    put("proteinGrams", r.proteinGrams ?: JSONObject.NULL)
                    put("carbsGrams", r.carbsGrams ?: JSONObject.NULL)
                    put("fatGrams", r.fatGrams ?: JSONObject.NULL)
                }
            )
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
                calories = if (obj.isNull("calories")) null else obj.getInt("calories"),
                proteinGrams = if (obj.isNull("proteinGrams")) null else obj.getInt("proteinGrams"),
                carbsGrams = if (obj.isNull("carbsGrams")) null else obj.getInt("carbsGrams"),
                fatGrams = if (obj.isNull("fatGrams")) null else obj.getInt("fatGrams")
            )
        }
        return list
    }
}

