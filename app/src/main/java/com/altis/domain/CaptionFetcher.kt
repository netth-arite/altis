package com.altis.domain

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.jsoup.Jsoup
import java.util.concurrent.TimeUnit

object CaptionFetcher {
    private val client = OkHttpClient.Builder()
        .connectTimeout(12, TimeUnit.SECONDS)
        .readTimeout(15, TimeUnit.SECONDS)
        .followRedirects(true)
        .build()

    suspend fun extractCaptionOrText(input: String): Result<String> = withContext(Dispatchers.IO) {
        val trimmed = input.trim()
        if (trimmed.isEmpty()) {
            return@withContext Result.failure(IllegalArgumentException("No text or link entered"))
        }

        val url = Regex("""https?://\S+""").find(trimmed)?.value
            ?: return@withContext Result.success(trimmed)

        runCatching {
            val request = Request.Builder()
                .url(url)
                .header(
                    "User-Agent",
                    "Mozilla/5.0 (Linux; Android 14; Mobile) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/126.0.0.0 Mobile Safari/537.36"
                )
                .build()

            client.newCall(request).execute().use { response ->
                val html = response.body?.string().orEmpty()
                if (!response.isSuccessful || html.isBlank()) {
                    throw IllegalStateException("HTTP ${response.code}")
                }

                val doc = Jsoup.parse(html)
                val candidates = listOfNotNull(
                    doc.selectFirst("meta[property=og:description]")?.attr("content")?.trim(),
                    doc.selectFirst("meta[name=description]")?.attr("content")?.trim(),
                    doc.selectFirst("meta[property=og:title]")?.attr("content")?.trim()
                ).filter { it.isNotBlank() }

                candidates.maxByOrNull { it.length }
                    ?: throw IllegalStateException("No caption metadata found")
            }
        }
    }
}

