package com.altis.domain

import android.content.Context
import android.graphics.Bitmap
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.util.Base64
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.util.concurrent.TimeUnit
import kotlin.math.max

enum class AiProvider(
    val id: String,
    val label: String,
    val defaultModel: String,
    val defaultEndpoint: String,
    val supportsYouTubeUrl: Boolean,
    val capabilitySummary: String
) {
    GEMINI(
        id = "gemini",
        label = "Gemini",
        defaultModel = "gemini-2.5-flash",
        defaultEndpoint = "https://generativelanguage.googleapis.com/v1beta",
        supportsYouTubeUrl = true,
        capabilitySummary = "Supports nutrition estimates, YouTube/Shorts URLs, and full video + audio clip analysis."
    ),
    OPENAI(
        id = "openai",
        label = "OpenAI",
        defaultModel = "gpt-4o-mini",
        defaultEndpoint = "https://api.openai.com/v1/chat/completions",
        supportsYouTubeUrl = false,
        capabilitySummary = "Supports nutrition estimates and video clip analysis via on-device frame sampling."
    ),
    ANTHROPIC(
        id = "anthropic",
        label = "Claude",
        defaultModel = "claude-sonnet-4-5",
        defaultEndpoint = "https://api.anthropic.com/v1/messages",
        supportsYouTubeUrl = false,
        capabilitySummary = "Supports nutrition estimates and video clip analysis via on-device frame sampling."
    ),
    CUSTOM(
        id = "custom",
        label = "Custom",
        defaultModel = "google/gemini-2.5-flash",
        defaultEndpoint = "https://openrouter.ai/api/v1/chat/completions",
        supportsYouTubeUrl = false,
        capabilitySummary = "Works with any HTTPS OpenAI-compatible API (OpenRouter, Groq, DeepSeek, Mistral) for nutrition and sampled video frames."
    );

    companion object {
        fun fromId(id: String?): AiProvider =
            entries.firstOrNull { it.id == id } ?: GEMINI
    }
}

data class AiConfig(
    val provider: AiProvider,
    val model: String,
    val customEndpoint: String
) {
    val resolvedModel: String
        get() = model.trim().ifBlank { provider.defaultModel }

    val resolvedEndpoint: String
        get() = if (provider == AiProvider.CUSTOM) {
            customEndpoint.trim().ifBlank { provider.defaultEndpoint }
        } else {
            provider.defaultEndpoint
        }
}

object AiEnhancer {
    private const val MAX_INLINE_VIDEO_BYTES = 18 * 1024 * 1024
    private const val MAX_SAMPLED_FRAMES = 8
    private const val MAX_FRAME_DIMENSION = 768
    private const val ANTHROPIC_VERSION = "2023-06-01"

    private val jsonMediaType = "application/json; charset=utf-8".toMediaType()
    private val client = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .writeTimeout(60, TimeUnit.SECONDS)
        .readTimeout(90, TimeUnit.SECONDS)
        .build()

    fun extractYouTubeUrl(input: String): String? {
        val url = Regex("""https?://\S+""").find(input.trim())?.value ?: return null
        val lower = url.lowercase()
        val isYouTube = lower.contains("youtube.com/watch") ||
            lower.contains("youtube.com/shorts/") ||
            lower.contains("youtu.be/")
        return if (isYouTube) url else null
    }

    suspend fun estimateNutrition(
        apiKey: String,
        config: AiConfig,
        recipe: ParsedRecipe
    ): Result<NutritionInfo> = withContext(Dispatchers.IO) {
        runCatching {
            val ingredientLines = recipe.ingredients.joinToString("\n") { item ->
                val qty = item.formattedQuantity(1.0)
                if (qty == "—") item.name else "$qty${item.name}"
            }
            val prompt = """
                Estimate the nutrition for this entire recipe (1x batch as listed).
                Return ONLY a valid JSON object with integer fields:
                {"calories": 0, "proteinGrams": 0, "carbsGrams": 0, "fatGrams": 0}
                No markdown, no commentary.

                Title: ${recipe.title}
                Ingredients:
                $ingredientLines
            """.trimIndent()

            val json = executeTextRequest(apiKey, config, prompt)
            NutritionInfo(
                calories = json.optInt("calories", 0).coerceAtLeast(0),
                proteinGrams = json.optInt("proteinGrams", 0).coerceAtLeast(0),
                carbsGrams = json.optInt("carbsGrams", 0).coerceAtLeast(0),
                fatGrams = json.optInt("fatGrams", 0).coerceAtLeast(0)
            )
        }
    }

    suspend fun extractRecipeFromYouTubeUrl(
        apiKey: String,
        config: AiConfig,
        youtubeUrl: String
    ): Result<ParsedRecipe> = withContext(Dispatchers.IO) {
        runCatching {
            if (!config.provider.supportsYouTubeUrl) {
                throw IllegalStateException("Direct YouTube URL analysis requires Gemini")
            }
            val parts = JSONArray()
                .put(
                    JSONObject().put(
                        "fileData",
                        JSONObject()
                            .put("mimeType", "video/*")
                            .put("fileUri", youtubeUrl)
                    )
                )
                .put(JSONObject().put("text", VIDEO_EXTRACTION_PROMPT))

            val json = callGemini(apiKey, config.resolvedModel, parts)
            parseRecipeJson(json, sourceLabel = youtubeUrl)
        }
    }

    suspend fun extractRecipeFromVideoUri(
        context: Context,
        apiKey: String,
        config: AiConfig,
        videoUri: Uri
    ): Result<ParsedRecipe> = withContext(Dispatchers.IO) {
        runCatching {
            if (config.provider == AiProvider.GEMINI) {
                val mime = context.contentResolver.getType(videoUri) ?: "video/mp4"
                val bytes = context.contentResolver.openInputStream(videoUri)?.use { it.readBytes() }
                    ?: throw IllegalStateException("Could not read selected video")
                if (bytes.isEmpty()) throw IllegalArgumentException("Selected video file is empty")
                if (bytes.size > MAX_INLINE_VIDEO_BYTES) {
                    throw IllegalArgumentException("Video must be under 18 MB for direct upload")
                }

                val encoded = Base64.encodeToString(bytes, Base64.NO_WRAP)
                val parts = JSONArray()
                    .put(
                        JSONObject().put(
                            "inlineData",
                            JSONObject()
                                .put("mimeType", mime)
                                .put("data", encoded)
                        )
                    )
                    .put(JSONObject().put("text", VIDEO_EXTRACTION_PROMPT))

                val json = callGemini(apiKey, config.resolvedModel, parts)
                parseRecipeJson(json, sourceLabel = "Analyzed from video clip")
            } else {
                val framesBase64 = extractVideoFramesBase64(context, videoUri)
                if (framesBase64.isEmpty()) {
                    throw IllegalStateException("Could not sample frames from selected video")
                }
                val json = when (config.provider) {
                    AiProvider.ANTHROPIC -> callAnthropicVision(
                        apiKey = apiKey,
                        model = config.resolvedModel,
                        prompt = FRAME_EXTRACTION_PROMPT,
                        jpegFramesBase64 = framesBase64
                    )
                    AiProvider.OPENAI, AiProvider.CUSTOM -> callOpenAiCompatibleVision(
                        apiKey = apiKey,
                        endpoint = requireHttpsEndpoint(config.resolvedEndpoint),
                        model = config.resolvedModel,
                        prompt = FRAME_EXTRACTION_PROMPT,
                        jpegFramesBase64 = framesBase64
                    )
                    AiProvider.GEMINI -> error("Unreachable")
                }
                parseRecipeJson(json, sourceLabel = "Analyzed from video frames")
            }
        }
    }

    private fun executeTextRequest(
        apiKey: String,
        config: AiConfig,
        prompt: String
    ): JSONObject = when (config.provider) {
        AiProvider.GEMINI -> {
            val parts = JSONArray().put(JSONObject().put("text", prompt))
            callGemini(apiKey, config.resolvedModel, parts)
        }
        AiProvider.ANTHROPIC -> {
            callAnthropicText(apiKey, config.resolvedModel, prompt)
        }
        AiProvider.OPENAI, AiProvider.CUSTOM -> {
            callOpenAiCompatibleText(
                apiKey = apiKey,
                endpoint = requireHttpsEndpoint(config.resolvedEndpoint),
                model = config.resolvedModel,
                prompt = prompt
            )
        }
    }

    private fun callGemini(
        apiKey: String,
        model: String,
        parts: JSONArray
    ): JSONObject {
        val cleanModel = model.trim().removePrefix("models/")
        val url = "https://generativelanguage.googleapis.com/v1beta/models/$cleanModel:generateContent"
        val payload = JSONObject()
            .put(
                "contents",
                JSONArray().put(
                    JSONObject()
                        .put("role", "user")
                        .put("parts", parts)
                )
            )
            .put(
                "generationConfig",
                JSONObject()
                    .put("responseMimeType", "application/json")
                    .put("temperature", 0.2)
            )

        val request = Request.Builder()
            .url(url)
            .header("x-goog-api-key", apiKey)
            .header("Content-Type", "application/json")
            .post(payload.toString().toRequestBody(jsonMediaType))
            .build()

        val root = executeRequest(request)
        val text = root
            .getJSONArray("candidates")
            .getJSONObject(0)
            .getJSONObject("content")
            .getJSONArray("parts")
            .getJSONObject(0)
            .getString("text")
        return extractJsonObject(text)
    }

    private fun callOpenAiCompatibleText(
        apiKey: String,
        endpoint: String,
        model: String,
        prompt: String
    ): JSONObject {
        val payload = JSONObject()
            .put("model", model)
            .put("temperature", 0.2)
            .put(
                "messages",
                JSONArray().put(
                    JSONObject()
                        .put("role", "user")
                        .put("content", prompt)
                )
            )

        val request = Request.Builder()
            .url(endpoint)
            .header("Authorization", "Bearer $apiKey")
            .header("Content-Type", "application/json")
            .post(payload.toString().toRequestBody(jsonMediaType))
            .build()

        val root = executeRequest(request)
        val text = root
            .getJSONArray("choices")
            .getJSONObject(0)
            .getJSONObject("message")
            .getString("content")
        return extractJsonObject(text)
    }

    private fun callOpenAiCompatibleVision(
        apiKey: String,
        endpoint: String,
        model: String,
        prompt: String,
        jpegFramesBase64: List<String>
    ): JSONObject {
        val content = JSONArray()
            .put(JSONObject().put("type", "text").put("text", prompt))
        jpegFramesBase64.forEach { base64 ->
            content.put(
                JSONObject()
                    .put("type", "image_url")
                    .put(
                        "image_url",
                        JSONObject().put("url", "data:image/jpeg;base64,$base64")
                    )
            )
        }

        val payload = JSONObject()
            .put("model", model)
            .put("temperature", 0.2)
            .put(
                "messages",
                JSONArray().put(
                    JSONObject()
                        .put("role", "user")
                        .put("content", content)
                )
            )

        val request = Request.Builder()
            .url(endpoint)
            .header("Authorization", "Bearer $apiKey")
            .header("Content-Type", "application/json")
            .post(payload.toString().toRequestBody(jsonMediaType))
            .build()

        val root = executeRequest(request)
        val text = root
            .getJSONArray("choices")
            .getJSONObject(0)
            .getJSONObject("message")
            .getString("content")
        return extractJsonObject(text)
    }

    private fun callAnthropicText(
        apiKey: String,
        model: String,
        prompt: String
    ): JSONObject {
        val payload = JSONObject()
            .put("model", model)
            .put("max_tokens", 1024)
            .put("temperature", 0.2)
            .put(
                "messages",
                JSONArray().put(
                    JSONObject()
                        .put("role", "user")
                        .put("content", prompt)
                )
            )

        val request = Request.Builder()
            .url(AiProvider.ANTHROPIC.defaultEndpoint)
            .header("x-api-key", apiKey)
            .header("anthropic-version", ANTHROPIC_VERSION)
            .header("Content-Type", "application/json")
            .post(payload.toString().toRequestBody(jsonMediaType))
            .build()

        val root = executeRequest(request)
        return extractJsonObject(extractAnthropicText(root))
    }

    private fun callAnthropicVision(
        apiKey: String,
        model: String,
        prompt: String,
        jpegFramesBase64: List<String>
    ): JSONObject {
        val content = JSONArray()
        jpegFramesBase64.forEach { base64 ->
            content.put(
                JSONObject()
                    .put("type", "image")
                    .put(
                        "source",
                        JSONObject()
                            .put("type", "base64")
                            .put("media_type", "image/jpeg")
                            .put("data", base64)
                    )
            )
        }
        content.put(JSONObject().put("type", "text").put("text", prompt))

        val payload = JSONObject()
            .put("model", model)
            .put("max_tokens", 1536)
            .put("temperature", 0.2)
            .put(
                "messages",
                JSONArray().put(
                    JSONObject()
                        .put("role", "user")
                        .put("content", content)
                )
            )

        val request = Request.Builder()
            .url(AiProvider.ANTHROPIC.defaultEndpoint)
            .header("x-api-key", apiKey)
            .header("anthropic-version", ANTHROPIC_VERSION)
            .header("Content-Type", "application/json")
            .post(payload.toString().toRequestBody(jsonMediaType))
            .build()

        val root = executeRequest(request)
        return extractJsonObject(extractAnthropicText(root))
    }

    private fun extractAnthropicText(root: JSONObject): String {
        val blocks = root.getJSONArray("content")
        for (i in 0 until blocks.length()) {
            val block = blocks.getJSONObject(i)
            if (block.optString("type") == "text") {
                return block.getString("text")
            }
        }
        throw IllegalStateException("No text block returned by API")
    }

    private fun executeRequest(request: Request): JSONObject {
        client.newCall(request).execute().use { response ->
            val rawBody = response.body?.string().orEmpty()
            if (!response.isSuccessful) {
                val apiMsg = runCatching {
                    val errObj = JSONObject(rawBody).optJSONObject("error")
                    errObj?.optString("message")?.takeIf { it.isNotBlank() }
                        ?: JSONObject(rawBody).optString("message").takeIf { it.isNotBlank() }
                }.getOrNull()
                throw IllegalStateException(
                    apiMsg ?: "API request failed (${response.code})"
                )
            }
            return JSONObject(rawBody)
        }
    }

    private fun requireHttpsEndpoint(rawUrl: String): String {
        val trimmed = rawUrl.trim()
        if (!trimmed.startsWith("https://", ignoreCase = true)) {
            throw IllegalArgumentException("Custom endpoint must start with https://")
        }
        return trimmed
    }

    private fun extractJsonObject(rawText: String): JSONObject {
        val cleaned = rawText
            .trim()
            .removePrefix("```json")
            .removePrefix("```")
            .removeSuffix("```")
            .trim()
        val start = cleaned.indexOf('{')
        val end = cleaned.lastIndexOf('}')
        if (start == -1 || end <= start) {
            throw IllegalStateException("Model did not return valid JSON")
        }
        return JSONObject(cleaned.substring(start, end + 1))
    }

    private fun extractVideoFramesBase64(context: Context, uri: Uri): List<String> {
        val retriever = MediaMetadataRetriever()
        val frames = mutableListOf<String>()
        try {
            retriever.setDataSource(context, uri)
            val durationMs = retriever
                .extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)
                ?.toLongOrNull()
                ?.coerceAtLeast(1000L)
                ?: 10_000L

            val stepUs = (durationMs * 1000L) / (MAX_SAMPLED_FRAMES + 1)
            for (i in 1..MAX_SAMPLED_FRAMES) {
                val timeUs = stepUs * i
                val rawBitmap = retriever.getFrameAtTime(
                    timeUs,
                    MediaMetadataRetriever.OPTION_CLOSEST_SYNC
                ) ?: continue

                val scaled = scaleBitmapDown(rawBitmap, MAX_FRAME_DIMENSION)
                if (scaled !== rawBitmap) {
                    rawBitmap.recycle()
                }
                val out = ByteArrayOutputStream()
                scaled.compress(Bitmap.CompressFormat.JPEG, 75, out)
                scaled.recycle()
                frames += Base64.encodeToString(out.toByteArray(), Base64.NO_WRAP)
            }
        } finally {
            retriever.release()
        }
        return frames
    }

    private fun scaleBitmapDown(bitmap: Bitmap, maxDim: Int): Bitmap {
        val width = bitmap.width
        val height = bitmap.height
        val largest = max(width, height)
        if (largest <= maxDim) return bitmap
        val ratio = maxDim.toFloat() / largest.toFloat()
        val targetW = (width * ratio).toInt().coerceAtLeast(1)
        val targetH = (height * ratio).toInt().coerceAtLeast(1)
        return Bitmap.createScaledBitmap(bitmap, targetW, targetH, true)
    }

    private fun parseRecipeJson(json: JSONObject, sourceLabel: String): ParsedRecipe {
        val title = json.optString("title", "Untitled recipe").ifBlank { "Untitled recipe" }

        val ingArray = json.optJSONArray("ingredients") ?: JSONArray()
        val ingredients = mutableListOf<IngredientItem>()
        for (i in 0 until ingArray.length()) {
            val line = ingArray.optString(i).trim()
            if (line.isNotEmpty()) {
                ingredients += IngredientScaler.parseLine(line)
            }
        }

        val stepsArray = json.optJSONArray("steps") ?: JSONArray()
        val steps = mutableListOf<String>()
        for (i in 0 until stepsArray.length()) {
            val step = stepsArray.optString(i).trim()
            if (step.isNotEmpty()) {
                steps += step
            }
        }

        val calories = json.optInt("calories", -1)
        val protein = json.optInt("proteinGrams", -1)
        val carbs = json.optInt("carbsGrams", -1)
        val fat = json.optInt("fatGrams", -1)
        val nutrition = if (calories >= 0 && protein >= 0 && carbs >= 0 && fat >= 0) {
            NutritionInfo(
                calories = calories,
                proteinGrams = protein,
                carbsGrams = carbs,
                fatGrams = fat
            )
        } else {
            null
        }

        return ParsedRecipe(
            title = title,
            ingredients = ingredients,
            steps = steps,
            rawCaption = sourceLabel,
            nutrition = nutrition
        )
    }

    private val VIDEO_EXTRACTION_PROMPT = """
        Watch and listen carefully to this cooking video, including any on-screen text overlays.
        Extract the full recipe and estimate total batch nutrition.
        Return ONLY a valid JSON object matching this exact schema:
        {
          "title": "Short plain dish name",
          "ingredients": ["200 g paneer", "1 tbsp olive oil"],
          "steps": ["Cut the paneer into cubes", "Sear on medium heat for 4 minutes"],
          "calories": 0,
          "proteinGrams": 0,
          "carbsGrams": 0,
          "fatGrams": 0
        }
        Use concise quantities at the start of each ingredient string. No markdown, no emojis.
    """.trimIndent()

    private val FRAME_EXTRACTION_PROMPT = """
        These are chronological frames sampled from a short cooking video.
        Read any on-screen ingredient lists, text overlays, and visible cooking steps to reconstruct the recipe and estimate total batch nutrition.
        Return ONLY a valid JSON object matching this exact schema:
        {
          "title": "Short plain dish name",
          "ingredients": ["200 g paneer", "1 tbsp olive oil"],
          "steps": ["Cut the paneer into cubes", "Sear on medium heat for 4 minutes"],
          "calories": 0,
          "proteinGrams": 0,
          "carbsGrams": 0,
          "fatGrams": 0
        }
        Use concise quantities at the start of each ingredient string. No markdown, no emojis.
    """.trimIndent()
}

