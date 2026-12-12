package com.altis.domain

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.jsoup.Jsoup
import java.util.concurrent.TimeUnit

data class FetchedCaption(
    val caption: String,
    val imageUrl: String? = null,
    val sourceHandle: String? = null
)

object CaptionFetcher {
    private val client = OkHttpClient.Builder()
        .connectTimeout(12, TimeUnit.SECONDS)
        .readTimeout(15, TimeUnit.SECONDS)
        .followRedirects(true)
        .build()

    private val urlRegex = Regex("""https?://\S+""")
    private val youtubeIdRegex = Regex(
        """(?:youtube\.com/(?:watch\?v=|shorts/|embed/)|youtu\.be/)([A-Za-z0-9_-]{11})"""
    )
    private val instagramHandleRegex = Regex("""\(@([A-Za-z0-9._]+)\)""")
    private val instagramOnTitleRegex = Regex("""^([A-Za-z0-9._\s]+?)\s+on\s+Instagram""", RegexOption.IGNORE_CASE)

    suspend fun extractCaptionOrText(input: String): Result<String> {
        return extractCaptionWithMetadata(input).map { it.caption }
    }

    suspend fun extractCaptionWithMetadata(input: String): Result<FetchedCaption> =
        withContext(Dispatchers.IO) {
            val trimmed = input.trim()
            if (trimmed.isBlank()) {
                return@withContext Result.failure(IllegalArgumentException("Paste a recipe link or caption first."))
            }

            val url = urlRegex.find(trimmed)?.value
            if (url == null) {
                return@withContext Result.success(FetchedCaption(caption = trimmed))
            }

            runCatching {
                val request = Request.Builder()
                    .url(url)
                    .header(
                        "User-Agent",
                        "Mozilla/5.0 (Linux; Android 14; Pixel 8) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/126.0.0.0 Mobile Safari/537.36"
                    )
                    .header("Accept-Language", "en-US,en;q=0.9")
                    .build()

                val html = client.newCall(request).execute().use { response ->
                    if (!response.isSuccessful) {
                        error("Could not fetch link (HTTP ${response.code}). Try copying and pasting the caption directly.")
                    }
                    response.body?.string().orEmpty()
                }

                val doc = Jsoup.parse(html, url)

                val ogTitle = doc.selectFirst("meta[property=og:title]")?.attr("content")?.trim()
                val ogDesc = doc.selectFirst("meta[property=og:description]")?.attr("content")?.trim()
                val metaDesc = doc.selectFirst("meta[name=description]")?.attr("content")?.trim()
                val twitterDesc = doc.selectFirst("meta[name=twitter:description]")?.attr("content")?.trim()
                val ogImage = doc.selectFirst("meta[property=og:image]")?.attr("content")?.trim()
                    ?.takeIf { it.startsWith("http") }
                val twitterImage = doc.selectFirst("meta[name=twitter:image]")?.attr("content")?.trim()
                    ?.takeIf { it.startsWith("http") }

                val ytId = youtubeIdRegex.find(url)?.groupValues?.getOrNull(1)
                val resolvedImage = ogImage
                    ?: twitterImage
                    ?: ytId?.let { "https://img.youtube.com/vi/$it/hqdefault.jpg" }

                val handle = extractHandle(url, ogTitle, ogDesc)

                val candidates = listOfNotNull(ogDesc, twitterDesc, metaDesc, ogTitle)
                    .map { cleanInstagramWrapper(it) }
                    .filter { it.isNotBlank() }

                val bestCaption = candidates.maxByOrNull { it.length }
                    ?: error("No readable recipe caption found at that link. Copy the caption text and paste it here.")

                val finalText = if (!ogTitle.isNullOrBlank() &&
                    !bestCaption.contains(ogTitle.take(20), ignoreCase = true) &&
                    !ogTitle.contains("Instagram", ignoreCase = true)
                ) {
                    "$ogTitle\n$bestCaption"
                } else {
                    bestCaption
                }

                FetchedCaption(
                    caption = finalText.trim(),
                    imageUrl = resolvedImage,
                    sourceHandle = handle
                )
            }
        }

    private fun extractHandle(url: String, ogTitle: String?, ogDesc: String?): String? {
        val combined = listOfNotNull(ogTitle, ogDesc).joinToString(" ")
        instagramHandleRegex.find(combined)?.groupValues?.getOrNull(1)?.let { return it }
        ogTitle?.let { title ->
            instagramOnTitleRegex.find(title)?.groupValues?.getOrNull(1)?.trim()?.let {
                if (it.isNotBlank() && it.length <= 32) return it
            }
        }
        val host = runCatching { java.net.URI(url).host?.removePrefix("www.") }.getOrNull()
        return host?.takeIf { it.isNotBlank() }
    }

    private fun cleanInstagramWrapper(raw: String): String {
        val quoteStart = raw.indexOf(": \"")
        return if (quoteStart != -1 && raw.endsWith("\"")) {
            raw.substring(quoteStart + 3, raw.length - 1).trim()
        } else {
            raw.trim()
        }
    }
}